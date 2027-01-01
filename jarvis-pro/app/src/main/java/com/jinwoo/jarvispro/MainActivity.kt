package com.jinwoo.jarvispro

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jinwoo.jarvispro.ui.CameraTestScreen
import com.jinwoo.jarvispro.ui.DiagScreen
import com.jinwoo.jarvispro.ui.EdgeSwipeBackContainer
import com.jinwoo.jarvispro.ui.GlassesLauncher
import com.jinwoo.jarvispro.ui.SettingsScreen
import com.jinwoo.jarvispro.ui.components.JarvisCard
import com.jinwoo.jarvispro.ui.components.KeyValueRow
import com.jinwoo.jarvispro.ui.components.PrimaryButton
import com.jinwoo.jarvispro.ui.components.SecondaryButton
import com.jinwoo.jarvispro.ui.components.SettingSwitch
import com.jinwoo.jarvispro.ui.components.StatusDot
import com.jinwoo.jarvispro.ui.theme.JarvisTheme
import com.jinwoo.jarvispro.ui.theme.LocalJarvisPalette
import com.jinwoo.jarvispro.voice.JarvisVoiceService
import com.jinwoo.jarvispro.voice.SessionState
import com.jinwoo.jarvispro.voice.TtsStatus

const val APP_VERSION_NAME = "6.0.1"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        JarvisRuntime.init(applicationContext)
        setContent {
            val snapshot by JarvisRuntime.settings.snapshot.collectAsStateWithLifecycle()
            JarvisTheme(palette = snapshot.palette) {
                JarvisAppRoot()
            }
        }
    }
}

data class PermissionState(val mic: Boolean, val camera: Boolean, val notifications: Boolean) {
    val allGranted: Boolean get() = mic && camera && notifications
}

fun readPermissionState(context: Context): PermissionState = PermissionState(
    mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
    camera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
    notifications = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
)

fun permissionLabel(permission: String): String = when (permission) {
    Manifest.permission.RECORD_AUDIO -> "마이크"
    Manifest.permission.CAMERA -> "카메라"
    Manifest.permission.POST_NOTIFICATIONS -> "알림"
    else -> permission
}

@Composable
fun JarvisAppRoot() {
    val context = LocalContext.current
    val palette = LocalJarvisPalette.current
    val settings = JarvisRuntime.settings
    val snapshot by settings.snapshot.collectAsStateWithLifecycle()
    val session by JarvisRuntime.engine.sessionState.collectAsStateWithLifecycle()
    val lastAnswer by JarvisRuntime.engine.lastAnswer.collectAsStateWithLifecycle()
    val isListening by JarvisRuntime.engine.isListening.collectAsStateWithLifecycle()
    val ttsStatus by JarvisRuntime.engine.tts.status.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showCameraTest by rememberSaveable { mutableStateOf(false) }
    var banner by remember { mutableStateOf<String?>(null) }
    var resumeTick by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                JarvisRuntime.settings.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val denied = result.filterValues { !it }.keys
        banner = if (denied.isEmpty()) "권한을 모두 허용했어요."
        else "거부된 권한: " + denied.joinToString(", ") { permissionLabel(it) }
    }
    val requestAllPermissions = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CAMERA,
                Manifest.permission.POST_NOTIFICATIONS,
            ),
        )
    }

    val perms = readPermissionState(context)
    // resumeTick은 화면에 돌아올 때 권한 상태를 다시 읽게 하는 트리거다.
    val permissionSnapshot = remember(resumeTick, banner, tab, showCameraTest) { perms }

    val startService = start@{
        if (!permissionSnapshot.mic) {
            banner = "마이크 권한을 먼저 허용해 주세요. ‘권한 한 번에 허용’을 눌러 주세요."
            return@start
        }
        val ok = JarvisVoiceService.start(context)
        settings.setAlwaysOnService(ok)
        banner = if (ok) {
            if (permissionSnapshot.notifications) "상시 대기를 켰어요. 알림에서 바로 일시정지·종료할 수 있어요."
            else "상시 대기를 켰어요. 알림 권한을 허용하면 알림에서 바로 일시정지할 수 있어요."
        } else {
            "상시 대기를 시작하지 못했어요."
        }
    }
    val stopService = {
        JarvisVoiceService.stop(context)
        settings.setAlwaysOnService(false)
        banner = "상시 대기를 껐어요."
    }

    BackHandler(enabled = showCameraTest || tab != 0) {
        if (showCameraTest) showCameraTest = false else tab = 0
    }

    EdgeSwipeBackContainer(
        onBack = {
            when {
                showCameraTest -> showCameraTest = false
                tab != 0 -> tab = 0
                else -> (context as? Activity)?.finish()
            }
        },
    ) {
        Box(Modifier.fillMaxSize().background(Color(palette.ground))) {
            if (showCameraTest) {
                CameraTestScreen(
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                    onBack = { showCameraTest = false },
                    banner = banner,
                    onBanner = { banner = it },
                )
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (tab) {
                            0 -> HomeScreen(
                                snapshot = snapshot,
                                session = session,
                                ttsStatus = ttsStatus,
                                lastAnswer = lastAnswer,
                                isListening = isListening,
                                banner = banner,
                                perms = permissionSnapshot,
                                onAskOnce = {
                                    if (!permissionSnapshot.mic) {
                                        banner = "마이크 권한을 먼저 허용해 주세요."
                                    } else {
                                        JarvisRuntime.engine.askOnce()
                                        banner = "말씀하세요. 한 번 듣고 답할게요."
                                    }
                                },
                                onTogglePause = {
                                    if (session is SessionState.Paused) {
                                        JarvisRuntime.engine.resume()
                                        banner = "다시 듣기 시작했어요."
                                    } else {
                                        JarvisRuntime.engine.pause()
                                        banner = "잠시 멈췄어요. ‘계속 듣기’로 다시 들을 수 있어요."
                                    }
                                },
                                onOpenGlasses = { banner = GlassesLauncher.open(context) },
                                onServiceToggle = { on -> if (on) startService() else stopService() },
                                onRequestPermissions = requestAllPermissions,
                                onOpenAppSettings = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                    banner = "앱 설정을 열었어요. 권한을 허용해 주세요."
                                },
                                onOpenCameraTest = { showCameraTest = true },
                                onOpenSettings = { tab = 1 },
                            )
                            1 -> SettingsScreen(
                                snapshot = snapshot,
                                ttsStatus = ttsStatus,
                                banner = banner,
                                onBanner = { banner = it },
                                onOpenCameraTest = { showCameraTest = true },
                                onOpenGlasses = { banner = GlassesLauncher.open(context) },
                                onRequestPermissions = requestAllPermissions,
                                perms = permissionSnapshot,
                            )
                            else -> DiagScreen(banner = banner, onBanner = { banner = it })
                        }
                    }
                    BottomTabs(current = tab, onSelect = { tab = it })
                }
            }
        }
    }
}

@Composable
private fun BottomTabs(current: Int, onSelect: (Int) -> Unit) {
    val p = LocalJarvisPalette.current
    val items = listOf("홈", "설정", "진단")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(p.elevated))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, label ->
            val selected = current == index
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = label,
                    color = if (selected) Color(p.accent) else Color(p.textDim),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .size(width = 26.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (selected) Color(p.accent) else Color(p.elevated)),
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    snapshot: com.jinwoo.jarvispro.data.SettingsSnapshot,
    session: SessionState,
    ttsStatus: TtsStatus,
    lastAnswer: String?,
    isListening: Boolean,
    banner: String?,
    perms: PermissionState,
    onAskOnce: () -> Unit,
    onTogglePause: () -> Unit,
    onOpenGlasses: () -> Unit,
    onServiceToggle: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenCameraTest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val p = LocalJarvisPalette.current
    val scroll = rememberScrollState()
    val stateColor = when (session) {
        is SessionState.Standby -> Color(p.accent)
        is SessionState.Listening -> Color(p.success)
        is SessionState.Thinking -> Color(p.warning)
        is SessionState.Speaking -> Color(p.accentStrong)
        is SessionState.Error -> Color(p.danger)
        SessionState.Paused, SessionState.Idle -> Color(p.textMuted)
    }
    val stateDetail = when (session) {
        SessionState.Idle -> "아직 듣고 있지 않아요. 상시 대기를 켜거나 ‘한 번 물어보기’를 눌러 주세요."
        SessionState.Paused -> "잠시 멈춘 상태예요. ‘계속 듣기’를 누르면 다시 들어요."
        SessionState.Standby -> "‘자비스’ 또는 ‘헤이 자비스’라고 불러 보세요."
        is SessionState.Listening -> session.hint
        is SessionState.Thinking -> session.query
        is SessionState.Speaking -> "답변을 말하고 있어요."
        is SessionState.Error -> session.message
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("자비스", color = Color(p.text), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.width(10.dp))
            Text("v$APP_VERSION_NAME", color = Color(p.accent), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            Text(
                if (isListening) "마이크 켜짐" else "마이크 꺼짐",
                color = if (isListening) Color(p.success) else Color(p.textMuted),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Text("스마트 안경 음성 비서 · Gemini", color = Color(p.textDim), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))

        if (!banner.isNullOrBlank()) {
            JarvisCard(modifier = Modifier.padding(bottom = 10.dp)) {
                Text(banner, color = Color(p.accentStrong), style = MaterialTheme.typography.bodyMedium)
            }
        }

        JarvisCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(stateColor)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(session.label, color = Color(p.text), style = MaterialTheme.typography.titleMedium)
                    Text(stateDetail, color = Color(p.textDim), style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(10.dp))
            KeyValueRow("TTS", ttsStatus.label, if (ttsStatus is TtsStatus.Failed) Color(p.danger) else Color(p.text))
            KeyValueRow("모델", snapshot.model)
            KeyValueRow(
                "API 키",
                when {
                    !snapshot.hasApiKey -> "없음 · 설정에서 입력"
                    snapshot.apiKeyEncrypted -> "${snapshot.apiKeyMasked} · 암호화 저장됨"
                    else -> "${snapshot.apiKeyMasked} · 평문 저장됨(주의)"
                },
                when {
                    !snapshot.hasApiKey -> Color(p.danger)
                    snapshot.apiKeyEncrypted -> Color(p.success)
                    else -> Color(p.warning)
                },
            )
            KeyValueRow("수평계 기본 표시", if (snapshot.levelDefaultOn) "켜짐" else "꺼짐")
            KeyValueRow("테마", snapshot.palette.label)
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(
                text = "한 번 물어보기",
                onClick = onAskOnce,
                modifier = Modifier.weight(1f),
                enabled = session !is SessionState.Thinking && session !is SessionState.Speaking,
            )
            SecondaryButton(
                text = if (session is SessionState.Paused) "계속 듣기" else "잠시 멈추기",
                onClick = onTogglePause,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        SecondaryButton(
            text = "안경용 자비스 열기",
            onClick = onOpenGlasses,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(12.dp))
        JarvisCard {
            SettingSwitch(
                title = "상시 대기 서비스",
                subtitle = "화면을 내리거나 다른 앱을 써도 ‘자비스’를 들어요. 알림에서 바로 일시정지·종료할 수 있어요.",
                checked = snapshot.alwaysOnService,
                onCheckedChange = onServiceToggle,
            )
        }

        if (!lastAnswer.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            JarvisCard {
                Text("최근 답변", color = Color(p.accent), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Text(lastAnswer, color = Color(p.text), style = MaterialTheme.typography.bodyMedium)
            }
        }

        Spacer(Modifier.height(12.dp))
        JarvisCard {
            Text("권한", color = Color(p.accent), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            KeyValueRow("마이크 (필수)", if (perms.mic) "허용됨" else "필요함", if (perms.mic) Color(p.success) else Color(p.danger))
            KeyValueRow("카메라 (선택)", if (perms.camera) "허용됨" else "허용 안 됨", if (perms.camera) Color(p.success) else Color(p.textDim))
            KeyValueRow("알림 (상시 대기 알림)", if (perms.notifications) "허용됨" else "허용 안 됨", if (perms.notifications) Color(p.success) else Color(p.textDim))
            Spacer(Modifier.height(8.dp))
            if (!perms.allGranted) {
                SecondaryButton("권한 한 번에 허용", onRequestPermissions, Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
            }
            SecondaryButton("앱 설정 열기", onOpenAppSettings, Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("카메라 테스트", onOpenCameraTest, Modifier.weight(1f))
            SecondaryButton("설정 열기", onOpenSettings, Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
    }
}
