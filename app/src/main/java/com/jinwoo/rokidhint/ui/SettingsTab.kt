package com.jinwoo.rokidhint.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jinwoo.rokidhint.core.AppInfo
import com.jinwoo.rokidhint.core.AppTheme
import com.jinwoo.rokidhint.core.CueCategory
import com.jinwoo.rokidhint.core.Formatters
import com.jinwoo.rokidhint.core.HudSpec
import com.jinwoo.rokidhint.core.InputDevice
import com.jinwoo.rokidhint.core.SpeechLanguage
import com.jinwoo.rokidhint.data.AppSettings
import com.jinwoo.rokidhint.ui.components.ActionButton
import com.jinwoo.rokidhint.ui.components.AppIcons
import com.jinwoo.rokidhint.ui.components.CategoryBadge
import com.jinwoo.rokidhint.ui.components.ChoiceChip
import com.jinwoo.rokidhint.ui.components.ConfirmActionButton
import com.jinwoo.rokidhint.ui.components.IconButtonRound
import com.jinwoo.rokidhint.ui.components.Pill
import com.jinwoo.rokidhint.ui.components.RokidField
import com.jinwoo.rokidhint.ui.components.RokidSwitch
import com.jinwoo.rokidhint.ui.components.SectionCard
import com.jinwoo.rokidhint.ui.components.ToggleRow
import com.jinwoo.rokidhint.ui.theme.RokidTheme
import com.jinwoo.rokidhint.ui.theme.cueCategoryColor
import com.jinwoo.rokidhint.ui.theme.paletteFor
import com.jinwoo.rokidhint.util.documentDisplayName
import com.jinwoo.rokidhint.util.readUriBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    viewModel: RokidHintViewModel,
    settings: AppSettings,
    testingKey: Boolean,
) {
    val palette = RokidTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ── 상태 입력값
    var keyInput by remember { mutableStateOf("") }
    var keyVisible by remember { mutableStateOf(false) }
    var modelInput by remember(settings.model) { mutableStateOf(if (settings.isCustomModel) settings.model else "") }
    var secretInput by remember { mutableStateOf("") }
    var secretVisible by remember { mutableStateOf(false) }
    var macInput by remember(settings.deviceMac) { mutableStateOf(settings.deviceMac) }

    // ── 권한 요청 런처
    val recordLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refreshTick++
        if (granted) viewModel.showNotice("마이크(RECORD_AUDIO) 권한이 허용됐어요.")
        else viewModel.showNotice("마이크 권한이 거부됐어요. 다시 요청하거나 아래 '앱 설정 열기'에서 허용해 주세요.", isError = true)
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refreshTick++
        if (granted) viewModel.showNotice("알림(POST_NOTIFICATIONS) 권한이 허용됐어요.")
        else viewModel.showNotice("알림 권한이 거부됐어요. 아래 '앱 설정 열기'에서 허용할 수 있어요.", isError = true)
    }
    val bluetoothLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refreshTick++
        if (granted) viewModel.showNotice("블루투스(BLUETOOTH_CONNECT) 권한이 허용됐어요.")
        else viewModel.showNotice("블루투스 권한이 거부됐어요. 안경 마이크를 쓰려면 아래 '앱 설정 열기'에서 허용해 주세요.", isError = true)
    }
    val overlayLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshTick++
        if (SystemSettings.canDrawOverlays(context)) viewModel.showNotice("오버레이(SYSTEM_ALERT_WINDOW) 권한이 허용됐어요.")
        else viewModel.showNotice("오버레이 권한은 선택 사항이에요. 허용하지 않아도 앱의 모든 기능을 쓸 수 있어요.")
    }

    val snLcLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = readUriBytes(context, uri, 512 * 1024)
            if (bytes == null || bytes.isEmpty()) {
                viewModel.showNotice("sn.lc 파일을 읽지 못했거나 비어 있어요.", isError = true)
            } else {
                val name = documentDisplayName(context, uri) ?: "sn.lc"
                viewModel.importSnLc(name, bytes)
            }
        }
    }

    val cxrStatus = viewModel.cxrStatus()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TabHeader(
            title = "설정",
            subtitle = "테마 · Gemini · AI Cues · 자막 · CXR-M 인증 · 앱 권한 · 스와이프 뒤로가기",
        )

        // ────────────────────────────────────────────── 테마
        SectionCard(title = "테마", subtitle = "설정 스위치로 프리미엄 다크 ↔ 파스텔 핑크 다크(동동 감성)") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemeOption(
                    theme = AppTheme.PREMIUM_DARK,
                    selected = settings.theme == AppTheme.PREMIUM_DARK,
                    onClick = { viewModel.setTheme(AppTheme.PREMIUM_DARK) },
                    modifier = Modifier.weight(1f),
                )
                ThemeOption(
                    theme = AppTheme.PASTEL_PINK_DARK,
                    selected = settings.theme == AppTheme.PASTEL_PINK_DARK,
                    onClick = { viewModel.setTheme(AppTheme.PASTEL_PINK_DARK) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // ────────────────────────────────────────────── Gemini API
        SectionCard(
            title = "Gemini API",
            subtitle = "실시간 힌트와 대화 리캡은 Gemini 로 만들어요. 키는 이 기기에만 암호화 저장돼요.",
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(
                    text = if (settings.hasGeminiKey) "키 저장됨 · ${settings.maskedGeminiKey}" else "키 없음",
                    color = if (settings.hasGeminiKey) palette.success else palette.warning,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "현재 모델 ${settings.model}",
                    color = palette.textTertiary,
                    fontSize = 10.5.sp,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RokidField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    placeholder = if (settings.hasGeminiKey) "새 키를 입력하면 덮어써요" else "Gemini API 키 입력 (AI Studio)",
                    modifier = Modifier.weight(1f),
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardType = KeyboardType.Password,
                )
                Spacer(Modifier.width(6.dp))
                IconButtonRound(
                    icon = if (keyVisible) AppIcons.EyeOff else AppIcons.Eye,
                    contentDescription = if (keyVisible) "키 숨기기" else "키 보기",
                    onClick = { keyVisible = !keyVisible },
                    size = 40.dp,
                    iconSize = 18.dp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(
                    text = "키 저장",
                    onClick = {
                        viewModel.saveGeminiKey(keyInput)
                        keyInput = ""
                        keyVisible = false
                    },
                    icon = AppIcons.Check,
                    filled = true,
                    enabled = keyInput.isNotBlank() || settings.hasGeminiKey,
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    text = if (testingKey) "연결 확인 중…" else "연결 테스트",
                    onClick = { viewModel.testGeminiConnection() },
                    icon = AppIcons.Refresh,
                    enabled = !testingKey,
                    modifier = Modifier.weight(1f),
                )
            }
            if (settings.hasGeminiKey) {
                Spacer(Modifier.height(6.dp))
                ConfirmActionButton(
                    text = "저장된 키 삭제",
                    confirmText = "정말 삭제할까요?",
                    accent = palette.danger,
                    onConfirm = { viewModel.clearGeminiKey() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "모델 선택 (기본 ${HudSpec.DEFAULT_MODEL})",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HudSpec.MODEL_CHIPS.forEach { chip ->
                    ChoiceChip(
                        text = chip,
                        selected = settings.model == chip,
                        onClick = { viewModel.setModel(chip) },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RokidField(
                    value = modelInput,
                    onValueChange = { modelInput = it.take(80) },
                    placeholder = "직접 입력 (예: gemini-3.8-flash)",
                    modifier = Modifier.weight(1f),
                    imeAction = ImeAction.Done,
                    onImeAction = { viewModel.setModel(modelInput) },
                )
                Spacer(Modifier.width(6.dp))
                ActionButton(
                    text = "적용",
                    onClick = { viewModel.setModel(modelInput) },
                    enabled = modelInput.isNotBlank(),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "요청은 maxOutputTokens 2,048(최소 1,024) · JSON 응답 모드로 보내 JSON 잘림을 막아요. API 키는 Android Keystore AES-256-GCM 으로 암호화해 SharedPreferences 에 저장하고, allowBackup=false · dataExtractionRules 로 백업·기기 이전에서 제외해요.",
                color = palette.textTertiary,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }

        // ────────────────────────────────────────────── AI Cues
        SectionCard(
            title = "AI Cues — 실시간 힌트",
            subtitle = "7대 카테고리 힌트의 자동 팝업 · 유지 시간 · 카테고리별 켜기/끄기",
        ) {
            ToggleRow(
                title = "자동 팝업",
                description = "새 힌트가 나오면 화면 카드와 HUD에 자동으로 띄워요. 끄면 이번 대화 힌트 목록에만 쌓여요.",
                checked = settings.autoPopup,
                onCheckedChange = { viewModel.setAutoPopup(it) },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "힌트 표시 유지 시간",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudSpec.DURATION_OPTIONS.forEach { sec ->
                    ChoiceChip(
                        text = "${sec}초",
                        selected = settings.cueDurationSec == sec,
                        onClick = { viewModel.setCueDuration(sec) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "카테고리별 켜기/끄기",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    text = "모두 켜기",
                    onClick = { viewModel.setAllCategories(true) },
                    fontSizeSp = 11.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            CueCategory.entries.forEach { category ->
                val enabled = category in settings.enabledCategories
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryBadge(category = category, size = 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${category.label} · ${category.description}",
                            color = if (enabled) palette.textPrimary else palette.textTertiary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${category.english} (${category.id})",
                            color = palette.textTertiary,
                            fontSize = 10.sp,
                        )
                    }
                    RokidSwitch(
                        checked = enabled,
                        onCheckedChange = { viewModel.setCategoryEnabled(category, it) },
                    )
                }
            }
        }

        // ────────────────────────────────────────────── 실시간 자막
        SectionCard(
            title = "실시간 자막 · 입력 장치",
            subtitle = "Android SpeechRecognizer 연속 인식 · 오류·종료 시 자동 재시작",
        ) {
            Text(text = "인식 언어", color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SpeechLanguage.entries.forEach { lang ->
                    ChoiceChip(
                        text = "${lang.label} (${lang.tag})",
                        selected = settings.language == lang,
                        onClick = { viewModel.setSpeechLanguage(lang) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(text = "입력 장치", color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InputDevice.entries.forEach { device ->
                    ChoiceChip(
                        text = device.label,
                        selected = settings.inputDevice == device,
                        onClick = { viewModel.setInputDevice(device) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "블루투스(안경) 마이크를 고르면 SCO/통신 오디오 라우팅을 시도해요. 안경 펌웨어·폰 기기에 따라 폰 마이크로 들릴 수 있고, 그때는 대화 화면에 안내가 떠요. 안경을 폰에 블루투스로 페어링한 뒤 선택해 주세요.",
                color = palette.textTertiary,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(10.dp))
            ToggleRow(
                title = "자막 보이기",
                description = "대화 화면에 실시간 자막을 표시해요. 대화 중에도 자막 카드의 눈 아이콘으로 바로 숨기고 보일 수 있어요.",
                checked = settings.showTranscript,
                onCheckedChange = { viewModel.setShowTranscript(it) },
            )
        }

        // ────────────────────────────────────────────── CXR-M 연동
        SectionCard(
            title = "CXR-M 연동 (로키드 안경 HUD)",
            subtitle = "공식 CXR-M 직결에 필요한 개발자 인증 입력란 · 미입력 시 항상 '미연결 · 폰/HUD 미리보기 모드'",
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(
                    text = cxrStatus.label,
                    color = if (cxrStatus.connected) palette.success else palette.warning,
                    fontSizeSp = 11.5.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = cxrStatus.detail,
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "sn.lc 인증 파일", color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (settings.hasSnLc) {
                            "${settings.snLcName} · ${Formatters.charCount(settings.snLcSizeBytes.toInt())} bytes"
                        } else {
                            "미입력 · Rokid 개발자 콘솔에서 기기 SN 인증 파일을 받으세요"
                        },
                        color = if (settings.hasSnLc) palette.textPrimary else palette.textTertiary,
                        fontSize = 11.5.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                ActionButton(
                    text = "가져오기",
                    onClick = { snLcLauncher.launch(arrayOf("*/*")) },
                    icon = AppIcons.FileImport,
                )
            }
            if (settings.hasSnLc) {
                Spacer(Modifier.height(6.dp))
                ConfirmActionButton(
                    text = "sn.lc 삭제",
                    confirmText = "정말 삭제할까요?",
                    accent = palette.danger,
                    onConfirm = { viewModel.removeSnLc() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (settings.clientSecretConfigured) "CLIENT_SECRET 저장됨 · ${settings.maskedClientSecret}" else "CLIENT_SECRET 미입력",
                    color = if (settings.clientSecretConfigured) palette.textPrimary else palette.textTertiary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RokidField(
                    value = secretInput,
                    onValueChange = { secretInput = it },
                    placeholder = if (settings.clientSecretConfigured) "새 CLIENT_SECRET을 입력하면 덮어써요" else "Rokid 개발자 콘솔의 CLIENT_SECRET",
                    modifier = Modifier.weight(1f),
                    visualTransformation = if (secretVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardType = KeyboardType.Password,
                )
                Spacer(Modifier.width(6.dp))
                IconButtonRound(
                    icon = if (secretVisible) AppIcons.EyeOff else AppIcons.Eye,
                    contentDescription = if (secretVisible) "시크릿 숨기기" else "시크릿 보기",
                    onClick = { secretVisible = !secretVisible },
                    size = 40.dp,
                    iconSize = 18.dp,
                )
                Spacer(Modifier.width(6.dp))
                ActionButton(
                    text = "저장",
                    onClick = {
                        viewModel.saveClientSecret(secretInput)
                        secretInput = ""
                        secretVisible = false
                    },
                    icon = AppIcons.Check,
                    filled = true,
                    enabled = secretInput.isNotBlank(),
                )
            }
            if (settings.clientSecretConfigured) {
                Spacer(Modifier.height(6.dp))
                ConfirmActionButton(
                    text = "CLIENT_SECRET 삭제",
                    confirmText = "정말 삭제할까요?",
                    accent = palette.danger,
                    onConfirm = { viewModel.clearClientSecret() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(text = "안경 MAC 주소 (선택)", color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RokidField(
                    value = macInput,
                    onValueChange = { macInput = it.take(32) },
                    placeholder = "예: AA:BB:CC:DD:EE:FF",
                    modifier = Modifier.weight(1f),
                    imeAction = ImeAction.Done,
                    onImeAction = { viewModel.saveDeviceMac(macInput) },
                )
                Spacer(Modifier.width(6.dp))
                ActionButton(text = "저장", onClick = { viewModel.saveDeviceMac(macInput) })
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "정직한 한계 안내: 이 APK에는 CXR-M SDK(com.rokid.cxr:client-m) 바이너리가 포함되어 있지 않아요. sn.lc 와 CLIENT_SECRET 을 모두 입력해도 SDK·안경 연결이 없으면 실제 전송은 꺼져 있고 항상 '미연결 · 폰/HUD 미리보기 모드'로만 표시돼요. sn.lc 는 앱 전용 저장소(filesDir/cxr/sn.lc)에, CLIENT_SECRET 은 Keystore 암호화로만 보관하며 백업되지 않아요. 실제 직결을 켜는 .aar·res/raw/sn.lc 추가 지점은 README 와 CxrSdkIntegration 주석에 정리해 두었어요.",
                color = palette.textTertiary,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }

        // ────────────────────────────────────────────── 앱 권한 관리
        SectionCard(
            title = "앱 권한 관리",
            subtitle = "외부 설정으로 떠넘기지 않고 여기서 바로 상태를 확인하고 요청해요.",
        ) {
            val audioGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            PermissionRow(
                title = "마이크 (RECORD_AUDIO)",
                description = "실시간 자막(SpeechRecognizer)에 필요해요.",
                granted = audioGranted,
                statusText = if (audioGranted) "허용됨" else "미허용",
                optional = false,
                requestLabel = "마이크 권한 요청",
                onRequest = { recordLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            )
            Spacer(Modifier.height(10.dp))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val notifGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                PermissionRow(
                    title = "알림 (POST_NOTIFICATIONS)",
                    description = "Android 13+ 알림 표시 권한이에요.",
                    granted = notifGranted,
                    statusText = if (notifGranted) "허용됨" else "미허용",
                    optional = false,
                    requestLabel = "알림 권한 요청",
                    onRequest = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                )
            } else {
                PermissionRow(
                    title = "알림 (POST_NOTIFICATIONS)",
                    description = "Android 13 미만에서는 별도 권한이 필요 없어요.",
                    granted = true,
                    statusText = "필요 없음",
                    optional = false,
                    requestLabel = null,
                    onRequest = null,
                )
            }
            Spacer(Modifier.height(10.dp))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val btGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
                PermissionRow(
                    title = "블루투스 (BLUETOOTH_CONNECT)",
                    description = "Android 12+ · 블루투스(안경) 마이크 라우팅에 필요해요.",
                    granted = btGranted,
                    statusText = if (btGranted) "허용됨" else "미허용",
                    optional = false,
                    requestLabel = "블루투스 권한 요청",
                    onRequest = { bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                )
            } else {
                PermissionRow(
                    title = "블루투스 (BLUETOOTH_CONNECT)",
                    description = "Android 11 이하에서는 BLUETOOTH 권한으로 SCO 라우팅을 시도해요.",
                    granted = true,
                    statusText = "자동 처리",
                    optional = false,
                    requestLabel = null,
                    onRequest = null,
                )
            }
            Spacer(Modifier.height(10.dp))

            val overlayGranted = SystemSettings.canDrawOverlays(context)
            PermissionRow(
                title = "오버레이 (SYSTEM_ALERT_WINDOW · 선택)",
                description = "HUD 플로팅 보조용 선택 권한이에요. 없어도 앱의 모든 기능이 동작해요.",
                granted = overlayGranted,
                statusText = if (overlayGranted) "허용됨" else "미허용 (선택)",
                optional = true,
                requestLabel = "선택 권한 요청",
                onRequest = {
                    runCatching {
                        val intent = Intent(
                            SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}"),
                        )
                        overlayLauncher.launch(intent)
                    }.onFailure {
                        viewModel.showNotice("오버레이 설정 화면을 열지 못했어요 · 앱 설정에서 '다른 앱 위에 표시'를 켤 수 있어요.", isError = true)
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "권한이 거부됐을 때 시스템이 다시 묻지 않으면 '앱 설정 열기'로 해당 항목을 켤 수 있어요. 앱이 요청하는 권한은 마이크 · 알림 · 블루투스 · 선택 오버레이뿐이고, 인터넷은 Gemini 호출에만 써요.",
                color = palette.textTertiary,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
            Spacer(Modifier.height(8.dp))
            ActionButton(
                text = "앱 설정 열기",
                onClick = { openAppSettings(context) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // ────────────────────────────────────────────── 제스처
        SectionCard(title = "제스처") {
            ToggleRow(
                title = "왼쪽 끝 스와이프 뒤로가기",
                description = "화면 왼쪽 끝 0~28dp 에서 오른쪽으로 밀면 뒤로 한 칸(아이폰 스타일). 사전 노트 편집 · 대화 기록 상세 · 전체화면 HUD 등 모든 하위 화면에 적용돼요.",
                checked = settings.edgeSwipeBack,
                onCheckedChange = { viewModel.setEdgeSwipeBack(it) },
            )
        }

        // ────────────────────────────────────────────── 정보
        SectionCard(title = "정보") {
            Text(
                text = "${AppInfo.APP_NAME} v${AppInfo.VERSION_NAME} (versionCode ${AppInfo.VERSION_CODE})",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${AppInfo.PACKAGE_NAME} · Rokid Glasses 2 (RV301) 전용 독립 앱",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "기능: 7대 카테고리 실시간 AI 힌트 · 연속 음성 자막(ko-KR/en-US) · 사전 노트(5,000자·TXT 가져오기) · 대화 종료 자동 리캡 · 로컬 기록 · 480×640 초록 HUD 미리보기·전체화면 HUD · CXR-M 커스텀 뷰 JSON 어댑터 · 앱 내 권한 관리 · 프리미엄 다크 ↔ 파스텔 핑크 다크 · 왼쪽 스와이프 뒤로가기.",
                color = palette.textTertiary,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }
    }
}

@Composable
private fun ThemeOption(
    theme: AppTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = RokidTheme.colors
    val preview = paletteFor(theme)
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(preview.background)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) current.accent else current.border,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(preview.background).border(1.dp, preview.borderStrong, CircleShape))
            Box(Modifier.size(14.dp).clip(CircleShape).background(preview.card))
            Box(Modifier.size(14.dp).clip(CircleShape).background(preview.accent))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = theme.label + if (theme == AppTheme.PASTEL_PINK_DARK) " (동동 감성)" else "",
            color = preview.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (theme == AppTheme.PREMIUM_DARK) "딥 그라파이트 · 아이스 블루" else "로즈 핑크 · 파스텔 다크",
            color = preview.textSecondary,
            fontSize = 10.sp,
        )
        if (selected) {
            Spacer(Modifier.height(6.dp))
            Pill(text = "사용 중", color = current.accent, fontSizeSp = 10.sp)
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    statusText: String,
    optional: Boolean,
    requestLabel: String?,
    onRequest: (() -> Unit)?,
) {
    val palette = RokidTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardRaised)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    color = palette.textSecondary,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            Pill(
                text = statusText,
                color = when {
                    granted && !optional -> palette.success
                    granted -> palette.accent
                    else -> palette.warning
                },
            )
        }
        if (!granted && requestLabel != null && onRequest != null) {
            Spacer(Modifier.height(8.dp))
            ActionButton(
                text = requestLabel,
                onClick = onRequest,
                filled = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun openAppSettings(context: Context) {
    runCatching {
        val intent = Intent(
            SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )
        context.startActivity(intent)
    }
}
