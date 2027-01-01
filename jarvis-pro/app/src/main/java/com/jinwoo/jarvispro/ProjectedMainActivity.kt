package com.jinwoo.jarvispro

import android.Manifest
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.xr.projected.ProjectedActivityCompat
import androidx.xr.projected.ProjectedContext
import androidx.xr.projected.experimental.ExperimentalProjectedApi
import com.jinwoo.jarvispro.camera.CaptureResult
import com.jinwoo.jarvispro.camera.PhotoCapturer
import com.jinwoo.jarvispro.core.TiltReading
import com.jinwoo.jarvispro.core.VoiceCommandRouter
import com.jinwoo.jarvispro.sensor.LevelSensor
import com.jinwoo.jarvispro.ui.GlassesLauncher
import com.jinwoo.jarvispro.ui.glasses.GlassesHud
import com.jinwoo.jarvispro.ui.theme.JarvisTheme
import com.jinwoo.jarvispro.voice.JarvisVoiceService
import com.jinwoo.jarvispro.voice.SessionState
import com.jinwoo.jarvispro.voice.VoiceEngine
import com.jinwoo.jarvispro.voice.VisualCommandSink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 안경(Android XR Projected 디스플레이)용 자비스 HUD.
 *
 * - 매니페스트에 `requiredDisplayCategory="android.hardware.display.category.XR_PROJECTED"`와
 *   `XR_PROJECTED_LAUNCHER` 카테고리를 선언해 안경 화면에서 실행된다.
 * - 안경이 연결돼 있지 않으면 같은 화면을 휴대폰에서 미리 볼 수 있다(동일 동작 폴백).
 *
 * 상태 HUD, 수평계 오버레이, 음성 명령(카메라/수평계/절전/종료), WakeLock,
 * FLAG_KEEP_SCREEN_ON(절전 모드에서는 해제)을 담당한다.
 */
@OptIn(ExperimentalProjectedApi::class)
class ProjectedMainActivity : ComponentActivity(), VisualCommandSink {

    private val main = Handler(Looper.getMainLooper())
    private lateinit var levelSensor: LevelSensor

    private var wakeLock: PowerManager.WakeLock? = null
    private var projectedJob: Job? = null

    private var levelOn by mutableStateOf(false)
    private var levelReading by mutableStateOf(TiltReading(0f, 0f))
    private var zeroRoll by mutableFloatStateOf(0f)
    private var zeroPitch by mutableFloatStateOf(0f)
    private var audioOnly by mutableStateOf(false)
    private var projectedConnected by mutableStateOf(false)
    private var deviceName by mutableStateOf<String?>(null)
    private var message by mutableStateOf<String?>(null)

    private val wakeRenew = object : Runnable {
        override fun run() {
            acquireWakeLock()
            main.postDelayed(this, WAKE_RENEW_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        JarvisRuntime.init(applicationContext)
        levelSensor = LevelSensor(this)
        val snapshot = JarvisRuntime.settings.snapshot.value
        levelOn = snapshot.levelDefaultOn
        audioOnly = snapshot.audioOnlyPowerSave
        applyScreenFlags()
        if (levelOn) startLevel()

        setContent {
            val settings by JarvisRuntime.settings.snapshot.collectAsStateWithLifecycle()
            JarvisTheme(palette = settings.palette) {
                val state by JarvisRuntime.engine.sessionState.collectAsStateWithLifecycle()
                val lastAnswer by JarvisRuntime.engine.lastAnswer.collectAsStateWithLifecycle()
                val listening by JarvisRuntime.engine.isListening.collectAsStateWithLifecycle()
                GlassesHud(
                    state = state,
                    lastAnswer = lastAnswer,
                    levelOn = levelOn,
                    levelReading = levelReading,
                    zeroRoll = zeroRoll,
                    zeroPitch = zeroPitch,
                    audioOnly = audioOnly,
                    projectedConnected = projectedConnected,
                    deviceName = deviceName,
                    listening = listening,
                    message = message,
                    onCamera = {
                        if (JarvisRuntime.engine.sessionState.value is SessionState.Thinking) {
                            return@GlassesHud
                        }
                        JarvisRuntime.engine.requestListening(VoiceEngine.OWNER_UI)
                        handleCameraRequest(VoiceCommandRouter.DEFAULT_VISUAL_QUERY, fromTap = true)
                    },
                    onToggleLevel = { setLevel(!levelOn) },
                    onLevelZero = { zeroLevel() },
                    onToggleAudioOnly = { applyAudioOnly(!audioOnly) },
                    onExit = { finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        JarvisRuntime.engine.visualSink = this
        if (levelOn) startLevel()
        acquireWakeLock()
        main.removeCallbacks(wakeRenew)
        main.postDelayed(wakeRenew, WAKE_RENEW_MS)
        observeProjectedDevice()
        ensurePermissionsAndListen()
    }

    override fun onPause() {
        JarvisRuntime.engine.releaseListening(VoiceEngine.OWNER_UI)
        if (JarvisRuntime.engine.visualSink === this) JarvisRuntime.engine.visualSink = null
        levelSensor.stop()
        main.removeCallbacks(wakeRenew)
        releaseWakeLock()
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacks(wakeRenew)
        releaseWakeLock()
        levelSensor.stop()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ 권한 / 청취

    private fun ensurePermissionsAndListen() {
        val perms = readPermissionState(this)
        if (!perms.mic) {
            showMessage("마이크 권한을 허용해 주세요.")
            requestRuntimePermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
            return
        }
        val settings = JarvisRuntime.settings.snapshot.value
        if (settings.alwaysOnService) {
            // 상시 대기 서비스가 켜져 있으면 화면을 내려도 계속 듣는다. (실패해도 화면이 보이는 동안은 직접 듣는다)
            JarvisVoiceService.start(this)
        }
        JarvisRuntime.engine.requestListening(VoiceEngine.OWNER_UI)
    }

    private fun requestRuntimePermissions(permissions: Array<String>) {
        val projected = runCatching {
            ProjectedActivityCompat.requestPermissions(this, permissions, REQUEST_CODE)
            true
        }.getOrDefault(false)
        if (!projected) {
            runCatching { ActivityCompat.requestPermissions(this, permissions, REQUEST_CODE) }
        }
    }

    private fun observeProjectedDevice() {
        if (projectedJob?.isActive == true) return
        projectedJob = lifecycleScope.launch {
            runCatching {
                ProjectedContext.isProjectedDeviceConnected(applicationContext, Dispatchers.Default).collect { connected ->
                    projectedConnected = connected
                    if (connected) {
                        deviceName = runCatching {
                            val deviceContext = ProjectedContext.createProjectedDeviceContext(applicationContext)
                            ProjectedContext.getProjectedDeviceName(deviceContext)
                        }.getOrNull()
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ 화면 유지

    private fun applyScreenFlags() {
        if (audioOnly) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jarvis:projected-hud").apply {
                    setReferenceCounted(false)
                }
            }
            val lock = wakeLock ?: return
            if (lock.isHeld) lock.release()
            lock.acquire(WAKE_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
    }

    // ------------------------------------------------------------------ 수평계 / 절전

    private fun startLevel() {
        val ok = levelSensor.start { reading -> levelReading = reading }
        if (!ok) showMessage("이 기기에는 기울기 센서가 없어요.")
    }

    private fun setLevel(on: Boolean) {
        levelOn = on
        if (on) startLevel() else levelSensor.stop()
        showMessage(if (on) "수평계를 켰어요" else "수평계를 껐어요")
    }

    private fun zeroLevel() {
        zeroRoll = levelReading.rollDeg
        zeroPitch = levelReading.pitchDeg
        showMessage("수평계 영점을 맞췄어요")
    }

    private fun applyAudioOnly(on: Boolean) {
        audioOnly = on
        applyScreenFlags()
        showMessage(if (on) "오디오 전용 절전 — ‘화면 켜’라고 하면 돌아와요" else "화면을 켰어요")
    }

    private fun showMessage(text: String) {
        message = text
        main.postDelayed({ if (message == text) message = null }, 3500)
    }

    // ------------------------------------------------------------------ 카메라

    private fun handleCameraRequest(query: String, fromTap: Boolean) {
        if (!readPermissionState(this).camera) {
            if (fromTap) {
                showMessage("카메라 권한을 허용해 주세요.")
                requestRuntimePermissions(arrayOf(Manifest.permission.CAMERA))
            } else {
                JarvisRuntime.engine.onPhotoCaptureFailed("카메라 권한이 없습니다. 휴대폰의 자비스 앱에서 카메라를 허용해 주세요.")
            }
            return
        }
        lifecycleScope.launch {
            when (val result = PhotoCapturer.capture(this@ProjectedMainActivity, this@ProjectedMainActivity)) {
                is CaptureResult.Ok -> JarvisRuntime.engine.askWithPhoto(query, result.photo.bytes, result.photo.width, result.photo.height)
                is CaptureResult.Failed -> {
                    showMessage(result.message)
                    JarvisRuntime.engine.onPhotoCaptureFailed(result.message)
                }
            }
        }
    }

    // ------------------------------------------------------------------ VisualCommandSink

    override fun onCameraCommand(query: String) {
        handleCameraRequest(query, fromTap = false)
    }

    override fun onCameraOff() {
        showMessage("카메라 꺼짐")
    }

    override fun onLevel(on: Boolean) = setLevel(on)

    override fun onLevelZero() = zeroLevel()

    override fun onAudioOnly(on: Boolean) = applyAudioOnly(on)

    override fun onExit() {
        finish()
    }

    companion object {
        const val REQUEST_CODE = 5001
        const val WAKE_TIMEOUT_MS = 60L * 60L * 1000L
        const val WAKE_RENEW_MS = 30L * 60L * 1000L

        /** 휴대폰에서 "안경용 자비스 열기"가 실패했을 때 호출자가 안내에 쓴다. */
        fun launchStatus(context: Context): String = GlassesLauncher.open(context)
    }
}
