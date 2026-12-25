package com.jinwoo.rokidhint.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jinwoo.rokidhint.core.Cue
import com.jinwoo.rokidhint.core.Formatters
import com.jinwoo.rokidhint.core.InputDevice
import com.jinwoo.rokidhint.core.PrepNote
import com.jinwoo.rokidhint.core.SpeechLanguage
import com.jinwoo.rokidhint.data.AppSettings as SettingsModel
import com.jinwoo.rokidhint.ui.components.ActionButton
import com.jinwoo.rokidhint.ui.components.AppIcons
import com.jinwoo.rokidhint.ui.components.CategoryBadge
import com.jinwoo.rokidhint.ui.components.ChoiceChip
import com.jinwoo.rokidhint.ui.components.IconButtonRound
import com.jinwoo.rokidhint.ui.components.Pill
import com.jinwoo.rokidhint.ui.components.RokidField
import com.jinwoo.rokidhint.ui.components.SectionCard
import com.jinwoo.rokidhint.ui.theme.RokidTheme
import com.jinwoo.rokidhint.ui.theme.cueCategoryColor

@Composable
fun ConversationTab(
    viewModel: RokidHintViewModel,
    live: LiveState,
    settings: SettingsModel,
    notes: List<PrepNote>,
    onOpenSettings: () -> Unit,
) {
    val palette = RokidTheme.colors
    var cueDetail by remember { mutableStateOf<Cue?>(null) }
    var showPrepPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TabHeader(
            title = "대화",
            subtitle = if (live.sessionActive) {
                if (live.sampleMode) "샘플 대화 시뮬레이션 진행 중"
                else "실시간 자막과 7대 카테고리 AI 힌트"
            } else {
                "대화를 듣고 지금 필요한 힌트를 HUD에 띄워요"
            },
        )

        if (!live.sessionActive) {
            IdleSessionCard(
                viewModel = viewModel,
                settings = settings,
                notes = notes,
                activePrepNoteId = live.activePrepNoteId,
                onPickPrep = { showPrepPicker = true },
                onOpenSettings = onOpenSettings,
            )
            HintGuideCard(settings = settings)
        } else {
            ActiveSessionCard(
                viewModel = viewModel,
                live = live,
                settings = settings,
                notes = notes,
                onPickPrep = { showPrepPicker = true },
                onOpenCue = { cueDetail = it },
            )

            if (live.topic.isNotBlank() || live.aiSummary.isNotBlank() || live.isRequestingCue) {
                SectionCard(title = "AI 흐름") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill(text = "현재 주제", color = palette.accent)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = live.topic.ifBlank { "파악 중…" },
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (live.isRequestingCue) {
                            Spacer(Modifier.width(8.dp))
                            CircularProgressIndicator(
                                color = palette.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    if (live.aiSummary.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = live.aiSummary,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            }

            live.currentCue?.let { cue ->
                CurrentCueCard(
                    cue = cue,
                    autoPopup = settings.autoPopup,
                    onClick = { cueDetail = cue },
                    onShowOnHud = { viewModel.showCueOnHud(cue) },
                )
            }

            if (live.cues.isNotEmpty()) {
                SectionCard(title = "이번 대화 힌트", subtitle = "총 ${live.cues.size}개 · 탭하면 자세히 볼 수 있어요") {
                    live.cues.reversed().forEach { cue ->
                        CueRow(cue = cue, onClick = { cueDetail = cue })
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

            TranscriptCard(viewModel = viewModel, live = live, settings = settings)

            if (live.isRecapping) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "대화를 정리하는 중… 한 줄 요약·결론·할 일·인사이트를 만들고 있어요.",
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                        )
                    }
                }
            }
        }
    }

    if (showPrepPicker) {
        PrepNotePickerDialog(
            notes = notes,
            selectedId = live.activePrepNoteId,
            onSelect = {
                viewModel.selectPrepNote(it)
                showPrepPicker = false
            },
            onDismiss = { showPrepPicker = false },
        )
    }

    cueDetail?.let { cue ->
        CueDetailDialog(
            cue = cue,
            autoPopup = settings.autoPopup,
            onShowOnHud = {
                viewModel.showCueOnHud(cue)
                cueDetail = null
            },
            onDismiss = { cueDetail = null },
        )
    }
}

// ------------------------------------------------------------------ 시작 전

@Composable
private fun IdleSessionCard(
    viewModel: RokidHintViewModel,
    settings: SettingsModel,
    notes: List<PrepNote>,
    activePrepNoteId: String?,
    onPickPrep: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val palette = RokidTheme.colors
    val selectedNote = notes.firstOrNull { it.id == activePrepNoteId }
    SectionCard(
        title = "대화 시작",
        subtitle = "마이크로 대화를 듣고 Gemini가 7가지 카테고리 힌트를 실시간으로 띄워요.",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill(text = "대기 중", color = palette.textSecondary)
            Spacer(Modifier.width(6.dp))
            if (settings.hasGeminiKey) {
                Pill(text = "Gemini 키 저장됨", color = palette.success)
            } else {
                Pill(text = "API 키 없음 · 샘플 가능", color = palette.warning)
            }
        }
        Spacer(Modifier.height(12.dp))

        // 사전 노트 선택
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.cardRaised)
                .clickable(onClick = onPickPrep)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "사전 노트", color = palette.textTertiary, fontSize = 10.5.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = selectedNote?.let { "${it.title} · ${Formatters.charCount(it.charCount)}자" }
                        ?: "선택 없음 (배경 정보 없이 시작)",
                    color = if (selectedNote != null) palette.textPrimary else palette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (selectedNote != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = "사전 노트 선택",
                tint = palette.textTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                text = "대화 시작",
                onClick = { viewModel.startSession() },
                icon = AppIcons.Play,
                filled = true,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                text = "샘플 대화 시뮬레이션",
                onClick = { viewModel.startSampleSimulation() },
                icon = AppIcons.Sparkles,
                modifier = Modifier.weight(1f),
            )
        }
        if (!settings.hasGeminiKey) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Gemini API 키가 없어도 '샘플 대화 시뮬레이션'으로 7대 카테고리 힌트와 자동 리캡을 바로 체험할 수 있어요. 실제 힌트 생성은 설정 탭에서 키를 입력하면 켜져요.",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(8.dp))
            ActionButton(
                text = "설정에서 Gemini 키 입력",
                onClick = onOpenSettings,
                icon = AppIcons.Key,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "듣기 설정 · ${settings.inputDevice.label} · ${settings.language.label} · " +
                "자동 팝업 ${if (settings.autoPopup) "ON" else "OFF"} · 힌트 ${settings.cueDurationSec}초 유지",
            color = palette.textTertiary,
            fontSize = 11.sp,
            lineHeight = 15.sp,
        )
    }
}

@Composable
private fun HintGuideCard(settings: SettingsModel) {
    val palette = RokidTheme.colors
    SectionCard(title = "지금 켜진 힌트 카테고리") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val enabled = com.jinwoo.rokidhint.core.CueCategory.entries.filter { it in settings.enabledCategories }
            if (enabled.isEmpty()) {
                Text(
                    text = "모든 카테고리가 꺼져 있어요. 설정 → AI Cues에서 켜 주세요.",
                    color = palette.warning,
                    fontSize = 11.5.sp,
                )
            } else {
                enabled.take(4).forEach { c ->
                    Pill(text = c.label, color = cueCategoryColor(c))
                }
                if (enabled.size > 4) {
                    Pill(text = "+${enabled.size - 4}", color = palette.textSecondary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "지식 · 표현 · 검증 · 이해 · 기억 · 계산 · 실행 — 대화 흐름에 맞는 힌트가 HUD와 화면 카드에 떠요. 카드를 탭하면 자세한 설명을 볼 수 있어요.",
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
        )
    }
}

// ------------------------------------------------------------------ 진행 중

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveSessionCard(
    viewModel: RokidHintViewModel,
    live: LiveState,
    settings: SettingsModel,
    notes: List<PrepNote>,
    onPickPrep: () -> Unit,
    onOpenCue: (Cue) -> Unit,
) {
    val palette = RokidTheme.colors
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            live.isRecapping -> palette.warning
                            live.listening -> palette.success
                            live.sampleMode -> palette.accent
                            else -> palette.textTertiary
                        }
                    )
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = when {
                    live.isRecapping -> "리캡 정리 중"
                    live.sampleMode -> "샘플 시뮬레이션"
                    live.listening -> "듣는 중 · 실시간 자막"
                    else -> "일시정지 · 듣기를 다시 시작할 수 있어요"
                },
                color = palette.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "시작 ${Formatters.clock(live.sessionStartedAtMs)}",
                color = palette.textTertiary,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(10.dp))

        RokidField(
            value = live.sessionTitle,
            onValueChange = viewModel::setSessionTitle,
            placeholder = "대화 제목",
            modifier = Modifier.fillMaxWidth(),
            enabled = !live.isRecapping,
        )
        Spacer(Modifier.height(10.dp))

        if (!live.sampleMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !live.isRecapping, onClick = onPickPrep)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val note = notes.firstOrNull { it.id == live.activePrepNoteId }
                Text(
                    text = "사전 노트 · ${note?.title ?: "없음"}",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = "변경", color = palette.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!live.sampleMode) {
                ActionButton(
                    text = if (live.listening) "듣기 일시정지" else "듣기 다시 시작",
                    onClick = { viewModel.toggleListening() },
                    icon = if (live.listening) AppIcons.MicOff else AppIcons.Mic,
                    filled = !live.listening,
                    enabled = !live.isRecapping,
                    modifier = Modifier.weight(1f),
                )
            }
            ActionButton(
                text = "대화 종료 · 자동 리캡",
                onClick = { viewModel.endSession() },
                icon = AppIcons.Stop,
                accent = palette.danger,
                enabled = !live.isRecapping,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))

        if (!live.sampleMode) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ChoiceChip(
                    text = "폰 마이크",
                    selected = settings.inputDevice == InputDevice.PHONE,
                    onClick = { viewModel.setInputDevice(InputDevice.PHONE) },
                    enabled = !live.isRecapping,
                )
                ChoiceChip(
                    text = "블루투스(안경)",
                    selected = settings.inputDevice == InputDevice.BLUETOOTH,
                    onClick = { viewModel.setInputDevice(InputDevice.BLUETOOTH) },
                    enabled = !live.isRecapping,
                )
                ChoiceChip(
                    text = "한국어",
                    selected = settings.language == SpeechLanguage.KOREAN,
                    onClick = { viewModel.setSpeechLanguage(SpeechLanguage.KOREAN) },
                    enabled = !live.isRecapping,
                )
                ChoiceChip(
                    text = "English",
                    selected = settings.language == SpeechLanguage.ENGLISH,
                    onClick = { viewModel.setSpeechLanguage(SpeechLanguage.ENGLISH) },
                    enabled = !live.isRecapping,
                )
            }
            if (live.routeNote.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = live.routeNote,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
            if (live.speechError != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = live.speechError,
                    color = palette.danger,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}

@Composable
private fun CurrentCueCard(
    cue: Cue,
    autoPopup: Boolean,
    onClick: () -> Unit,
    onShowOnHud: () -> Unit,
) {
    val palette = RokidTheme.colors
    val tint = cueCategoryColor(cue.category)
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, tint.copy(alpha = 0.45f), shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(category = cue.category, size = 28.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${cue.category.label} · ${cue.category.description}",
                color = tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = Formatters.timeWithSeconds(cue.timestampMs),
                color = palette.textTertiary,
                fontSize = 10.5.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = cue.summary,
            color = palette.textPrimary,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        if (cue.detail.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = cue.detail,
                color = palette.textSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "탭해서 상세 보기",
                color = palette.textTertiary,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f),
            )
            if (!autoPopup) {
                ActionButton(
                    text = "HUD에 띄우기",
                    onClick = onShowOnHud,
                    icon = AppIcons.Glasses,
                    fontSizeSp = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun CueRow(cue: Cue, onClick: () -> Unit) {
    val palette = RokidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CategoryBadge(category = cue.category, size = 26.dp)
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = cue.category.label,
                    color = cueCategoryColor(cue.category),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = Formatters.timeWithSeconds(cue.timestampMs),
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = cue.summary,
                color = palette.textPrimary,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = "자세히",
            tint = palette.textTertiary,
            modifier = Modifier
                .padding(top = 4.dp)
                .size(16.dp),
        )
    }
}

@Composable
private fun TranscriptCard(
    viewModel: RokidHintViewModel,
    live: LiveState,
    settings: SettingsModel,
) {
    val palette = RokidTheme.colors
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "실시간 자막",
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${live.lines.size}줄",
                color = palette.textTertiary,
                fontSize = 11.sp,
            )
            Spacer(Modifier.width(6.dp))
            IconButtonRound(
                icon = if (settings.showTranscript) AppIcons.Eye else AppIcons.EyeOff,
                contentDescription = if (settings.showTranscript) "자막 숨기기" else "자막 보이기",
                onClick = { viewModel.setShowTranscript(!settings.showTranscript) },
                tint = palette.accent,
                background = palette.cardRaised,
                size = 30.dp,
                iconSize = 15.dp,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (!settings.showTranscript) {
            Text(
                text = "자막이 숨겨져 있어요. 오른쪽 눈 아이콘을 누르면 다시 보여요.",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
            )
            return@SectionCard
        }
        if (live.lines.isEmpty() && live.partialText.isBlank()) {
            Text(
                text = if (live.sampleMode) "샘플 대사가 곧 시작돼요…" else "아직 자막이 없어요. 듣기를 시작하거나 아래에 텍스트를 입력해 테스트해 보세요.",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
        }
        live.lines.forEach { line ->
            Row(modifier = Modifier.padding(vertical = 3.dp)) {
                Text(
                    text = Formatters.timeWithSeconds(line.timestampMs),
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                    modifier = Modifier.width(58.dp),
                )
                Text(
                    text = line.text,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (live.partialText.isNotBlank()) {
            Row(modifier = Modifier.padding(vertical = 3.dp)) {
                Text(
                    text = "듣는 중",
                    color = palette.accent,
                    fontSize = 10.sp,
                    modifier = Modifier.width(58.dp),
                )
                Text(
                    text = live.partialText,
                    color = palette.accent,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RokidField(
                value = live.typingText,
                onValueChange = viewModel::setTypingText,
                placeholder = "대화 텍스트 직접 입력(타이핑 테스트)",
                modifier = Modifier.weight(1f),
                imeAction = ImeAction.Send,
                onImeAction = { viewModel.addTypedLine() },
                enabled = !live.isRecapping,
            )
            Spacer(Modifier.width(8.dp))
            IconButtonRound(
                icon = AppIcons.Send,
                contentDescription = "텍스트 추가",
                onClick = { viewModel.addTypedLine() },
                tint = palette.accent,
                background = palette.cardRaised,
                size = 40.dp,
                iconSize = 18.dp,
                enabled = !live.isRecapping,
            )
        }
    }
}

// ------------------------------------------------------------------ 다이얼로그

@Composable
fun CueDetailDialog(
    cue: Cue,
    autoPopup: Boolean,
    onShowOnHud: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val palette = RokidTheme.colors
    val tint = cueCategoryColor(cue.category)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(palette.card)
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(category = cue.category, size = 30.dp, showLabel = true)
                Spacer(Modifier.weight(1f))
                Text(
                    text = Formatters.timeWithSeconds(cue.timestampMs),
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${cue.category.description} · ${cue.category.english}",
                color = tint,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = cue.summary,
                color = palette.textPrimary,
                fontSize = 17.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Bold,
            )
            if (cue.detail.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = cue.detail,
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(
                    text = "닫기",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                if (onShowOnHud != null) {
                    ActionButton(
                        text = if (autoPopup) "HUD에 다시 띄우기" else "HUD에 띄우기",
                        onClick = onShowOnHud,
                        icon = AppIcons.Glasses,
                        filled = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun PrepNotePickerDialog(
    notes: List<PrepNote>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = RokidTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(palette.card)
                .padding(18.dp),
        ) {
            Text(
                text = "사전 노트 선택",
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "대화를 시작할 때 이 노트를 배경 정보로 Gemini 프롬프트에 함께 넣어요.",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                PickerRow(
                    title = "선택 없음",
                    subtitle = "배경 정보 없이 시작",
                    selected = selectedId == null,
                    onClick = { onSelect(null) },
                )
                notes.forEach { note ->
                    PickerRow(
                        title = note.title,
                        subtitle = "${Formatters.charCount(note.charCount)}자 · ${note.preview(60)}",
                        selected = selectedId == note.id,
                        onClick = { onSelect(note.id) },
                    )
                }
                if (notes.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "사전 노트가 없어요. '사전 노트' 탭에서 새 노트를 만들거나 TXT를 가져와 보세요.",
                        color = palette.textTertiary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            ActionButton(
                text = "닫기",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PickerRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = RokidTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(shape)
            .background(if (selected) palette.accentSoft else palette.cardRaised)
            .border(1.dp, if (selected) palette.accentBorder else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (selected) palette.accent else palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = "선택됨",
                tint = palette.accent,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

