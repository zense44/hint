@file:OptIn(androidx.xr.projected.experimental.ExperimentalProjectedApi::class)

package com.jinwoo.jarvispro.camera

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.xr.projected.ProjectedContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CapturedPhoto(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val cameraLabel: String,
)

sealed interface CaptureResult {
    data class Ok(val photo: CapturedPhoto) : CaptureResult
    data class Failed(val message: String) : CaptureResult
}

/**
 * CameraX 촬영 도우미.
 *
 * 안경(Android XR Projected)이 연결돼 있으면 안경 카메라 컨텍스트를 먼저 시도하고,
 * 실패하면 휴대폰 카메라로 폴백한다. 촬영 결과는 **JPEG 바이트 원본** 그대로 돌려주며
 * (ImageCapture가 뽑아 준 JPEG 버퍼), 압축 여부는 [com.jinwoo.jarvispro.core.ImageCapturePolicy]가
 * 설정에 따라 결정한다.
 */
object PhotoCapturer {

    suspend fun capture(context: Context, lifecycleOwner: LifecycleOwner): CaptureResult {
        val app = context.applicationContext
        val candidates = ArrayList<Pair<String, Context>>()
        runCatching { ProjectedContext.createProjectedDeviceContext(app) }.getOrNull()?.let {
            candidates.add("안경 카메라" to it)
        }
        candidates.add("휴대폰 카메라" to app)

        var lastError = "카메라를 쓸 수 없습니다."
        for ((label, ctx) in candidates) {
            val result = try {
                captureWith(ctx, lifecycleOwner, label)
            } catch (e: Exception) {
                CaptureResult.Failed("촬영 실패: ${e.message ?: "알 수 없는 오류"}")
            }
            if (result is CaptureResult.Ok) return result
            if (result is CaptureResult.Failed) lastError = result.message
        }
        return CaptureResult.Failed(lastError)
    }

    private suspend fun captureWith(ctx: Context, owner: LifecycleOwner, label: String): CaptureResult {
        val provider = awaitProvider(ctx)
        val selector = pickSelector(provider)
            ?: return CaptureResult.Failed("사용할 수 있는 카메라가 없습니다.")
        val imageCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
        withContext(Dispatchers.Main.immediate) {
            provider.bindToLifecycle(owner, selector, imageCapture)
        }
        val result = try {
            suspendCancellableCoroutine<CaptureResult> { cont ->
                val executor: Executor = ContextCompat.getMainExecutor(ctx)
                imageCapture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val photo = runCatching {
                            val buffer = image.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            CapturedPhoto(bytes = bytes, width = image.width, height = image.height, cameraLabel = label)
                        }.getOrNull()
                        image.close()
                        if (cont.isActive) {
                            cont.resume(
                                if (photo != null) CaptureResult.Ok(photo)
                                else CaptureResult.Failed("사진 데이터를 읽지 못했습니다."),
                            )
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        if (cont.isActive) {
                            cont.resume(CaptureResult.Failed("촬영 실패: ${exception.message ?: "알 수 없는 오류"}"))
                        }
                    }
                })
            }
        } finally {
            runCatching { withContext(Dispatchers.Main.immediate) { provider.unbind(imageCapture) } }
        }
        return result
    }

    private fun pickSelector(provider: ProcessCameraProvider): CameraSelector? = when {
        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
        else -> null
    }

    suspend fun awaitProvider(context: Context): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                cont.resume(future.get())
            } catch (e: Exception) {
                cont.resumeWithException(e)
            }
        }, ContextCompat.getMainExecutor(context))
    }
}

/**
 * 휴대폰 설정 화면의 "카메라 테스트"용 미리보기 + 촬영 컨트롤러.
 */
class CameraPreviewController(private val context: Context) {
    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var preview: Preview? = null

    /** 메인 스레드에서 호출. */
    suspend fun bind(owner: LifecycleOwner, previewView: PreviewView): Result<String> = runCatching {
        val p = PhotoCapturer.awaitProvider(context.applicationContext)
        val selector = when {
            p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
            p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
            else -> error("사용할 수 있는 카메라가 없습니다.")
        }
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
        val prev = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        withContext(Dispatchers.Main.immediate) {
            p.bindToLifecycle(owner, selector, prev, capture)
        }
        provider = p
        imageCapture = capture
        preview = prev
        if (selector == CameraSelector.DEFAULT_BACK_CAMERA) "후면 카메라" else "전면 카메라"
    }

    suspend fun capture(): CaptureResult {
        val capture = imageCapture ?: return CaptureResult.Failed("카메라가 아직 준비되지 않았습니다.")
        val ctx = context.applicationContext
        return suspendCancellableCoroutine { cont ->
            capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val photo = runCatching {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        CapturedPhoto(bytes, image.width, image.height, "휴대폰 카메라")
                    }.getOrNull()
                    image.close()
                    if (cont.isActive) {
                        cont.resume(if (photo != null) CaptureResult.Ok(photo) else CaptureResult.Failed("사진 데이터를 읽지 못했습니다."))
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    if (cont.isActive) cont.resume(CaptureResult.Failed("촬영 실패: ${exception.message ?: "알 수 없는 오류"}"))
                }
            })
        }
    }

    fun release() {
        runCatching { provider?.unbind(preview, imageCapture) }
        provider = null
        preview = null
        imageCapture = null
    }
}
