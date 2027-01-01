package com.jinwoo.jarvispro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jinwoo.jarvispro.JarvisRuntime
import com.jinwoo.jarvispro.PermissionState
import com.jinwoo.jarvispro.core.GeminiModels
import com.jinwoo.jarvispro.core.ImageCapturePolicy
import com.jinwoo.jarvispro.core.ModelValidation
import com.jinwoo.jarvispro.data.ApiKeySaveResult
import com.jinwoo.jarvispro.data.SettingsSnapshot
import com.jinwoo.jarvispro.net.TestOutcome
import com.jinwoo.jarvispro.ui.components.ChoicePill
import com.jinwoo.jarvispro.ui.components.JarvisCard
import com.jinwoo.jarvispro.ui.components.LabeledSlider
import com.jinwoo.jarvispro.ui.components.PrimaryButton
import com.jinwoo.jarvispro.ui.components.SecondaryButton
import com.jinwoo.jarvispro.ui.components.SectionTitle
import com.jinwoo.jarvispro.ui.components.SettingSwitch
import com.jinwoo.jarvispro.ui.theme.LocalJarvisPalette
import com.jinwoo.jarvispro.voice.TtsStatus
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    snapshot: SettingsSnapshot,
    ttsStatus: TtsStatus,
    banner: String?,
    onBanner: (String?) -> Unit,
    onOpenCameraTest: () -> Unit,
    onOpenGlasses: () -> Unit,
    onRequestPermissions: () -> Unit,
    perms: PermissionState,
) {
    val p = LocalJarvisPalette.current
    val settings = JarvisRuntime.settings
    val engine = JarvisRuntime.engine
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    var keyInput by rememberSaveable { mutableStateOf("") }
    var testBusy by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val choiceIds = remember { GeminiModels.CHOICES.map { it.id } }
    var customMode by remember(snapshot.model) { mutableStateOf(snapshot.model !in choiceIds) }
    var customInput by remember { mutableStateOf(if (snapshot.model !in choiceIds) snapshot.model else "") }
    val voices = remember(ttsStatus) {
        if (ttsStatus is TtsStatus.Ready) engine.tts.koreanVoices() else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .imePadding()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text("설정", color = Color(p.text), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))

        if (!banner.isNullOrBlank()) {
            JarvisCard(modifier = Modifier.padding(bottom = 10.dp)) {
                Text(banner, color = Color(p.accentStrong), style = MaterialTheme.typography.bodyMedium)
            }
        }

        // ---------------- Gemini API ----------------
        SectionTitle("Gemini API")
        JarvisCard {
            Text(
                if (snapshot.hasApiKey) "저장된 키: ${snapshot.apiKeyMasked}"
                else "저장된 키가 없어요. Google AI Studio에서 발급받은 Gemini API 키를 넣어 주세요.",
                color = Color(p.text),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    !snapshot.hasApiKey -> "키는 x-goog-api-key 헤더로만 전송되고 앱에 하드코딩되지 않습니다."
                    snapshot.apiKeyEncrypted -> "Android Keystore(AES-256-GCM)로 암호화해 저장 중입니다."
                    else -> "주의: 이 기기에서는 Keystore를 쓸 수 없어 키가 평문으로 저장돼 있습니다."
                },
                color = if (snapshot.hasApiKey && !snapshot.apiKeyEncrypted) Color(p.warning) else Color(p.textDim),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text("새 API 키 (빈칸 저장 시 기존 키 유지)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(
                    text = "키 저장",
                    onClick = {
                        when (val result = settings.saveApiKey(keyInput)) {
                            is ApiKeySaveResult.Saved -> {
                                keyInput = ""
                                onBanner(
                                    if (result.encrypted) "API 키를 암호화해서 저장했어요."
                                    else "API 키를 저장했어요. 다만 이 기기에서는 평문으로 저장됐어요.",
                                )
                            }
                            ApiKeySaveResult.KeptExisting -> onBanner("빈칸이라 기존 키를 그대로 유지했어요.")
                            is ApiKeySaveResult.Rejected -> onBanner(result.reason)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = "키 삭제",
                    onClick = {
                        settings.clearApiKey()
                        onBanner("저장된 API 키를 삭제했어요.")
                    },
                    enabled = snapshot.hasApiKey,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = if (testBusy) "연결 테스트 중…" else "API 연결 테스트",
                onClick = {
                    if (testBusy) return@SecondaryButton
                    testBusy = true
                    testResult = "Gemini API 연결 테스트 중…"
                    scope.launch {
                        val outcome = JarvisRuntime.client.testConnection(settings.apiKey(), settings.model)
                        testResult = when (outcome) {
                            is TestOutcome.Ok -> outcome.message
                            is TestOutcome.Failed -> "연결 실패 · ${outcome.message}"
                        }
                        testBusy = false
                    }
                },
                enabled = !testBusy,
                modifier = Modifier.fillMaxWidth(),
            )
            val resultText = testResult
            if (!resultText.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    resultText,
                    color = if (resultText.startsWith("연결 성공")) Color(p.success) else Color(p.warning),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text("모델", color = Color(p.text), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GeminiModels.CHOICES.forEach { choice ->
                    val selected = snapshot.model == choice.id && !customMode
                    ChoicePill(
                        text = "${choice.label} · ${choice.description}",
                        selected = selected,
                        onClick = {
                            customMode = false
                            settings.model = choice.id
                            onBanner("모델을 ${choice.id}(으)로 바꿨어요.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ChoicePill(
                    text = "직접 입력 · 기존 모델 이름도 여기서",
                    selected = customMode,
                    onClick = { customMode = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (customMode) {
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { customInput = it },
                    label = { Text("모델 이름 (영문·숫자·. _ -)") },
                    singleLine = true,
                    isError = customInput.isNotBlank() && GeminiModels.validateInput(customInput) is ModelValidation.Invalid,
                    modifier = Modifier.fillMaxWidth(),
                )
                val validation = GeminiModels.validateInput(customInput)
                if (validation is ModelValidation.Invalid) {
                    Text(validation.message, color = Color(p.danger), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                PrimaryButton(
                    text = "이 모델로 적용",
                    onClick = {
                        when (val v = GeminiModels.validateInput(customInput)) {
                            ModelValidation.Blank -> onBanner("모델 이름을 입력해 주세요.")
                            is ModelValidation.Invalid -> onBanner(v.message)
                            is ModelValidation.Valid -> {
                                settings.model = v.model
                                customMode = false
                                onBanner("모델을 ${v.model}(으)로 바꿨어요.")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // ---------------- 음성 (TTS) ----------------
        SectionTitle("음성 (TTS)")
        JarvisCard {
            Text("TTS 상태: ${ttsStatus.label}", color = if (ttsStatus is TtsStatus.Failed) Color(p.danger) else Color(p.text), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "한국어 목소리를 고르고 속도·높낮이를 맞춘 뒤 ‘미리 듣기’로 확인해 보세요.",
                color = Color(p.textDim),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            if (voices.isEmpty()) {
                Text(
                    if (ttsStatus is TtsStatus.Ready) "이 기기에 설치된 한국어 TTS 목소리가 없어 기본 음성으로 말해요."
                    else "TTS가 준비되면 한국어 목소리 목록이 나타나요.",
                    color = Color(p.textMuted),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ChoicePill(
                        text = "기본 음성 (자동)",
                        selected = snapshot.ttsVoice == null,
                        onClick = {
                            settings.setTtsVoice(null)
                            engine.applyTtsSettingsNow()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    voices.forEach { voice ->
                        ChoicePill(
                            text = voice.name + if (voice.needsNetwork) " · 네트워크 필요" else "",
                            selected = snapshot.ttsVoice == voice.name,
                            onClick = {
                                settings.setTtsVoice(voice.name)
                                engine.applyTtsSettingsNow()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            LabeledSlider(
                label = "말하기 속도",
                value = snapshot.ttsSpeed,
                range = 0.6f..1.6f,
                valueText = "%.2fx".format(snapshot.ttsSpeed),
                onChange = {
                    settings.setTtsSpeed(it)
                    engine.applyTtsSettingsNow()
                },
            )
            LabeledSlider(
                label = "목소리 높낮이",
                value = snapshot.ttsPitch,
                range = 0.6f..1.6f,
                valueText = "%.2fx".format(snapshot.ttsPitch),
                onChange = {
                    settings.setTtsPitch(it)
                    engine.applyTtsSettingsNow()
                },
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    text = "미리 듣기",
                    onClick = { engine.previewTts("안녕하세요, 저는 자비스입니다.") },
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = "호출어 응답 듣기",
                    onClick = { engine.setupWakeAckPreview() },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "호출어를 부르면 녹음된 “네! 자비스 준비되었습니다!”가 먼저 나오고, 재생에 실패하면 TTS로 대신 말해요.",
                color = Color(p.textDim),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // ---------------- 사진 ----------------
        SectionTitle("사진 전송")
        JarvisCard {
            SettingSwitch(
                title = "초고화질 무압축 원본",
                subtitle = ImageCapturePolicy.describe(snapshot.losslessOriginal),
                checked = snapshot.losslessOriginal,
                onCheckedChange = { settings.setLosslessOriginal(it) },
            )
            Text(
                "켜면 카메라가 찍은 12MP JPEG 파일 바이트를 다시 압축하거나 줄이지 않고 그대로 보내요. 끄면 2048px 이내·품질 88로 압축해 더 빠르게 답해요.",
                color = Color(p.textMuted),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // ---------------- 대화 ----------------
        SectionTitle("대화")
        JarvisCard {
            SettingSwitch(
                title = "호출어 없이 2단 판별",
                subtitle = "호출어 없이 들린 말도 가벼운 라우터(gemini-3.5-flash-lite, thinking 끔)로 내 질문인지 먼저 판별해요.",
                checked = snapshot.noWakeRouter,
                onCheckedChange = { settings.setNoWakeRouter(it) },
            )
            SettingSwitch(
                title = "대화 DND",
                subtitle = "주변 대화가 들릴 때 바로 끼어들지 않고 15초 조용해진 뒤에 답해요. ‘밀린 알림 확인’이라고 하면 바로 답해요.",
                checked = snapshot.conversationDnd,
                onCheckedChange = { settings.setConversationDnd(it) },
            )
            SettingSwitch(
                title = "오디오 전용 절전",
                subtitle = "안경 화면 HUD를 검게 끄고 소리로만 듣고 답해요. ‘화면 켜’라고 하면 돌아와요.",
                checked = snapshot.audioOnlyPowerSave,
                onCheckedChange = { settings.setAudioOnlyPowerSave(it) },
            )
            SettingSwitch(
                title = "수평계 기본 표시",
                subtitle = "안경 HUD를 열면 수평계를 바로 보여줘요.",
                checked = snapshot.levelDefaultOn,
                onCheckedChange = { settings.setLevelDefaultOn(it) },
            )
        }

        // ---------------- 화면 ----------------
        SectionTitle("화면")
        JarvisCard {
            SettingSwitch(
                title = "모노크롬 다크",
                subtitle = if (snapshot.monochromeTheme) "지금은 모노크롬 다크 테마예요. 끄면 파스텔 핑크 다크로 돌아가요."
                else "지금은 파스텔 핑크 다크(기본) 테마예요. 켜면 모노크롬 다크로 바뀌어요.",
                checked = snapshot.monochromeTheme,
                onCheckedChange = { settings.setMonochromeTheme(it) },
            )
            Text(
                "왼쪽 끝에서 오른쪽으로 밀면 뒤로 가요(아이폰식 스와이프 백).",
                color = Color(p.textMuted),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // ---------------- 안경 / 권한 ----------------
        SectionTitle("안경 · 권한")
        JarvisCard {
            SecondaryButton("안경용 자비스 열기", onOpenGlasses, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            SecondaryButton("카메라 테스트", onOpenCameraTest, Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Text(
                "마이크 " + (if (perms.mic) "허용됨" else "필요함") +
                    " · 카메라 " + (if (perms.camera) "허용됨" else "허용 안 됨") +
                    " · 알림 " + (if (perms.notifications) "허용됨" else "허용 안 됨"),
                color = Color(p.textDim),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton("권한 한 번에 허용", onRequestPermissions, Modifier.fillMaxWidth())
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "자비스 v6.0.1 · 블루투스 권한은 쓰지 않아요",
            color = Color(p.textMuted),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Normal,
        )
        Spacer(Modifier.height(24.dp))
    }
}
