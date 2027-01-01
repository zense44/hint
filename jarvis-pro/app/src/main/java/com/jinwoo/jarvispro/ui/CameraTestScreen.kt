package com.jinwoo.jarvispro.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.camera.view.PreviewView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jinwoo.jarvispro.JarvisRuntime
import com.jinwoo.jarvispro.readPermissionState
import com.jinwoo.jarvispro.camera.CameraPreviewController
import com.jinwoo.jarvispro.camera.CaptureResult
import com.jinwoo.jarvispro.camera.CapturedPhoto
import com.jinwoo.jarvispro.core.ImageCapturePolicy
import com.jinwoo.jarvispro.core.ImageDecision
import com.jinwoo.jarvispro.core.SettingsPolicy
import com.jinwoo.jarvispro.ui.components.JarvisCard
import com.jinwoo.jarvispro.ui.components.KeyValueRow
import com.jinwoo.jarvispro.ui.components.PrimaryButton
import com.jinwoo.jarvispro.ui.components.SecondaryButton
import com.jinwoo.jarvispro.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.launch

/**
 * 카메라 테스트: CameraX 미리보기로 실제로 촬영해 보고, 현재 설정(무압축 원본/압축)이
 * 이 사진을 어떻게 보낼지 그대로 보여준다. "이 사진으로 자비스에게 묻기"를 누르면
 * 촬영한 사진을 실제 비전 질문 흐름(히스토리 포함)으로 보낸다.
 */
@Composable
fun CameraTestScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    banner: String?,
    onBanner: (String?) -> Unit,
) {
    val p = LocalJarvisPalette.current
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember { CameraPreviewController(context) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var status by remember { mutableStateOf("카메라를 준비하고 있어요…") }
    var photo by remember { mutableStateOf<CapturedPhoto?>(null) }
    var capturing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    DisposableEffect(owner) {
        onDispose { controller.release() }
    }

    LaunchedEffect(previewView) {
        val pv = previewView ?: return@LaunchedEffect
        val perms = readPermissionState(context)
        if (!perms.camera) {
            status = "카메라 권한이 없어요. 홈의 ‘권한 한 번에 허용’을 눌러 주세요."
            return@LaunchedEffect
        }
        val result = controller.bind(owner, pv)
        status = result.fold(
            onSuccess = { "미리보기 준비됨 · $it" },
            onFailure = { "카메라를 열지 못했어요: ${it.message ?: "알 수 없는 오류"}" },
        )
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("카메라 테스트", color = Color(p.text), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            SecondaryButton("뒤로", onBack)
        }
        Spacer(Modifier.height(8.dp))

        if (!banner.isNullOrBlank()) {
            JarvisCard(modifier = Modifier.padding(bottom = 10.dp)) {
                Text(banner, color = Color(p.accentStrong), style = MaterialTheme.typography.bodyMedium)
            }
        }

        AndroidView(
            factory = { ctx -> PreviewView(ctx).also { previewView = it } },
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(p.surface)),
        )
        Spacer(Modifier.height(8.dp))
        Text(status, color = Color(p.textDim), style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.height(10.dp))
        PrimaryButton(
            text = if (capturing) "촬영 중…" else "촬영하기",
            onClick = {
                if (capturing) return@PrimaryButton
                capturing = true
                scope.launch {
                    when (val result = controller.capture()) {
                        is CaptureResult.Ok -> {
                            photo = result.photo
                            status = "촬영 성공 · ${result.photo.cameraLabel} · ${result.photo.width}×${result.photo.height}"
                        }
                        is CaptureResult.Failed -> status = result.message
                    }
                    capturing = false
                }
            },
            enabled = !capturing,
            modifier = Modifier.fillMaxWidth(),
        )

        val captured = photo
        if (captured != null) {
            Spacer(Modifier.height(10.dp))
            JarvisCard {
                Text("촬영 결과", color = Color(p.accent), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                KeyValueRow("카메라", captured.cameraLabel)
                KeyValueRow("해상도", "${captured.width}×${captured.height}")
                KeyValueRow("파일 크기", SettingsPolicy.formatMegabytes(captured.bytes.size.toLong()))
                KeyValueRow("JPEG 형식", if (ImageCapturePolicy.isJpeg(captured.bytes)) "맞음" else "아님 (전송 불가)")
                val lossless = JarvisRuntime.settings.snapshot.value.losslessOriginal
                val decision = ImageCapturePolicy.decide(lossless, captured.bytes.size, captured.width, captured.height, ImageCapturePolicy.isJpeg(captured.bytes))
                val decisionText = when (decision) {
                    is ImageDecision.SendOriginal -> "원본 JPEG 그대로 전송 (재인코딩 없음)"
                    is ImageDecision.Compress -> "압축 예정 · ${decision.sampleSize}배 샘플 → ${decision.targetWidth}×${decision.targetHeight} · 품질 ${decision.jpegQuality}"
                    is ImageDecision.Rejected -> "전송 불가 · ${decision.reason}"
                }
                KeyValueRow("현재 설정(${if (lossless) "무압축 원본" else "절전 압축"})", decisionText, if (decision is ImageDecision.Rejected) Color(p.danger) else Color(p.text))
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    text = "이 사진으로 자비스에게 묻기",
                    onClick = {
                        JarvisRuntime.engine.askWithPhoto("이 사진에 뭐가 보여?", captured.bytes, captured.width, captured.height)
                        onBanner("사진을 자비스에게 보냈어요. 홈 화면의 ‘최근 답변’에서 답을 확인하세요.")
                        Toast.makeText(context, "자비스에게 사진을 보냈어요", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
