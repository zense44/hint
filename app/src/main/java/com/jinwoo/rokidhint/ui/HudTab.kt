package com.jinwoo.rokidhint.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jinwoo.rokidhint.core.Formatters
import com.jinwoo.rokidhint.core.HudFontScale
import com.jinwoo.rokidhint.data.AppSettings
import com.jinwoo.rokidhint.ui.components.ActionButton
import com.jinwoo.rokidhint.ui.components.AppIcons
import com.jinwoo.rokidhint.ui.components.ChoiceChip
import com.jinwoo.rokidhint.ui.components.IconButtonRound
import com.jinwoo.rokidhint.ui.components.Pill
import com.jinwoo.rokidhint.ui.components.SectionCard
import com.jinwoo.rokidhint.ui.components.ToggleRow
import com.jinwoo.rokidhint.ui.theme.RokidTheme

@Composable
fun HudTab(
    viewModel: RokidHintViewModel,
    live: LiveState,
    settings: AppSettings,
    onOpenFullscreen: () -> Unit,
) {
    val palette = RokidTheme.colors
    val renderState = viewModel.hudRenderState(live)
    val cxrStatus = viewModel.cxrStatus()

    LaunchedEffect(renderState) {
        viewModel.syncCxrIfOpen(renderState)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TabHeader(
            title = "HUD",
            subtitle = "로키드 마이크로 LED(480×640) 초록 HUD 미리보기 · CXR-M 연동 상태를 정직하게 보여 줘요",
        )

        // ── CXR-M 연결 상태
        SectionCard(
            title = "CXR-M 연결 상태",
            subtitle = "sn.lc · CLIENT_SECRET 인증과 CXR-M SDK · 안경 연결이 모두 있어야 실제 전송이 켜져요.",
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(
                    text = cxrStatus.label,
                    color = if (cxrStatus.connected) palette.success else palette.warning,
                    fontSizeSp = 11.5.sp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = cxrStatus.detail,
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(10.dp))
            AuthRow(
                label = "sn.lc 파일",
                value = if (settings.hasSnLc) {
                    "${settings.snLcName} (${Formatters.charCount(settings.snLcSizeBytes.toInt())} bytes)"
                } else {
                    "미입력"
                },
                ok = settings.hasSnLc,
            )
            AuthRow(
                label = "CLIENT_SECRET",
                value = if (settings.clientSecretConfigured) settings.maskedClientSecret else "미입력",
                ok = settings.clientSecretConfigured,
            )
            AuthRow(
                label = "CXR-M SDK",
                value = if (cxrStatus.sdkIncluded) "포함됨" else "미포함 (com.rokid.cxr:client-m)",
                ok = cxrStatus.sdkIncluded,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(
                    text = "HUD 열기",
                    onClick = { viewModel.cxrOpenHud() },
                    icon = AppIcons.Glasses,
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    text = "갱신",
                    onClick = { viewModel.cxrUpdateHud() },
                    icon = AppIcons.Refresh,
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    text = "닫기",
                    onClick = { viewModel.cxrCloseHud() },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "미연결 상태에서는 위 버튼이 실제로 아무것도 보내지 않고, 폰/HUD 미리보기 모드임을 안내만 해요. 인증·SDK는 설정 → CXR-M 연동에서 준비할 수 있어요.",
                color = palette.textTertiary,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            )
        }

        // ── 480×640 HUD 미리보기
        SectionCard(
            title = "HUD 미리보기",
            subtitle = "배경 #000000 · 포인트 #00FF66 · 상단 주제/요약, 중앙 힌트 카드(자동 페이드아웃), 하단 실시간 자막",
        ) {
            RokidHudPreview(
                state = renderState,
                fontScale = settings.hudFontScale,
                brightness = settings.hudBrightness,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            ActionButton(
                text = "전체화면 HUD로 보기",
                onClick = onOpenFullscreen,
                icon = AppIcons.Expand,
                filled = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "전체화면 HUD에서도 왼쪽 끝(0~28dp)에서 옆으로 밀면 뒤로 나와요.",
                color = palette.textTertiary,
                fontSize = 10.5.sp,
            )
        }

        // ── 글자 크기 · 밝기 · TTS
        SectionCard(title = "HUD 표시 설정") {
            Text(text = "글자 크기", color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HudFontScale.entries.forEach { scale ->
                    ChoiceChip(
                        text = scale.label,
                        selected = settings.hudFontScale == scale,
                        onClick = { viewModel.setHudFontScale(scale) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "밝기",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(settings.hudBrightness * 100).toInt()}%",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                )
            }
            Slider(
                value = settings.hudBrightness,
                onValueChange = { viewModel.setHudBrightness(it) },
                valueRange = 0.25f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = palette.cardRaised,
                ),
            )
            Spacer(Modifier.height(6.dp))
            ToggleRow(
                title = "조용한 이어폰 TTS 힌트",
                description = "새 힌트 요약을 한국어 TTS로 조용히 읽어요. 이어폰이 연결돼 있으면 이어폰으로 나가요. (로키드 안경 스피커로는 아직 직접 보내지 않아요)",
                checked = settings.ttsEnabled,
                onCheckedChange = { viewModel.setTtsEnabled(it) },
            )
            Spacer(Modifier.height(8.dp))
            ActionButton(
                text = "TTS 미리 듣기",
                onClick = { viewModel.previewTts() },
                icon = AppIcons.Volume,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // ── HUD 미러링 · 플로팅 안내
        SectionCard(title = "HUD 미러링 · 플로팅 안내") {
            GuideLine(
                "① 폰 화면 HUD 미리보기 (지금 동작)",
                "이 화면의 미리보기와 전체화면 HUD가 대화 주제·힌트·자막을 480×640 비율로 그대로 보여 줘요. 안경 없이도 대화 흐름을 확인할 수 있어요.",
            )
            Spacer(Modifier.height(8.dp))
            GuideLine(
                "② 로키드 안경 HUD (CXR-M Custom View)",
                "sn.lc · CLIENT_SECRET 인증, CXR-M SDK(com.rokid.cxr:client-m .aar) 포함, 안경 블루투스 연결이 모두 있을 때만 실제 전송이 켜져요. 지금 상태: ${cxrStatus.label}.",
            )
            Spacer(Modifier.height(8.dp))
            GuideLine(
                "③ 화면 미러링 · 플로팅",
                "안경 공식 앱의 화면 미러링이나 Android 화면 미러링을 쓰면 폰의 전체화면 HUD를 그대로 안경에 띄울 수 있어요. 기기·펌웨어 지원 여부에 따라 달라요. SYSTEM_ALERT_WINDOW 권한은 플로팅 보조용이며 필수는 아니에요.",
            )
        }
    }
}

@Composable
private fun AuthRow(label: String, value: String, ok: Boolean) {
    val palette = RokidTheme.colors
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = palette.textTertiary, fontSize = 11.5.sp, modifier = Modifier.width(108.dp))
        Text(
            text = value,
            color = if (ok) palette.textPrimary else palette.textTertiary,
            fontSize = 11.5.sp,
            modifier = Modifier.weight(1f),
        )
        Pill(
            text = if (ok) "입력됨" else "미입력",
            color = if (ok) palette.success else palette.textTertiary,
            fontSizeSp = 10.sp,
        )
    }
}

@Composable
private fun GuideLine(title: String, body: String) {
    val palette = RokidTheme.colors
    Column {
        Text(text = title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(text = body, color = palette.textSecondary, fontSize = 11.5.sp, lineHeight = 16.sp)
    }
}

/** 전체화면 HUD — 검은 배경에 480×640 미리보기만 띄운다. 왼쪽 끝 스와이프로 뒤로. */
@Composable
fun FullScreenHudScreen(
    viewModel: RokidHintViewModel,
    live: LiveState,
    settings: AppSettings,
    onBack: () -> Unit,
) {
    val renderState = viewModel.hudRenderState(live)
    var chromeVisible by remember { mutableStateOf(true) }

    LaunchedEffect(renderState) {
        viewModel.syncCxrIfOpen(renderState)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { chromeVisible = !chromeVisible },
            ),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RokidHudPreview(
                state = renderState,
                fontScale = settings.hudFontScale,
                brightness = settings.hudBrightness,
                modifier = Modifier.fillMaxWidth(),
                showFrame = false,
                showIdleHint = true,
            )
        }

        if (chromeVisible) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButtonRound(
                    icon = AppIcons.Back,
                    contentDescription = "뒤로",
                    onClick = onBack,
                    tint = Color.White,
                    background = Color(0x66000000),
                    size = 38.dp,
                    iconSize = 20.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "전체화면 HUD · 왼쪽 끝에서 밀면 뒤로",
                    color = Color(0xB300FF66),
                    fontSize = 11.sp,
                )
            }
            Text(
                text = "탭하면 이 안내가 숨겨져요 · 480×640 · 탭으로 다시 보이기",
                color = Color(0x8000FF66),
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
            )
        }
    }
}
