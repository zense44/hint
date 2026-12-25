package com.jinwoo.rokidhint.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jinwoo.rokidhint.core.Cue
import com.jinwoo.rokidhint.core.CueRecord
import com.jinwoo.rokidhint.core.Formatters
import com.jinwoo.rokidhint.core.SessionRecord
import com.jinwoo.rokidhint.core.SessionShareText
import com.jinwoo.rokidhint.ui.components.ActionButton
import com.jinwoo.rokidhint.ui.components.AppIcons
import com.jinwoo.rokidhint.ui.components.BulletList
import com.jinwoo.rokidhint.ui.components.CategoryBadge
import com.jinwoo.rokidhint.ui.components.ConfirmActionButton
import com.jinwoo.rokidhint.ui.components.EmptyStateCard
import com.jinwoo.rokidhint.ui.components.IconButtonRound
import com.jinwoo.rokidhint.ui.components.Pill
import com.jinwoo.rokidhint.ui.components.ScreenTopBar
import com.jinwoo.rokidhint.ui.components.SectionCard
import com.jinwoo.rokidhint.ui.theme.RokidTheme
import com.jinwoo.rokidhint.ui.theme.cueCategoryColor
import com.jinwoo.rokidhint.util.shareText

@Composable
fun RecordsTab(
    sessions: List<SessionRecord>,
    onOpenDetail: (String) -> Unit,
) {
    val palette = RokidTheme.colors
    Column(modifier = Modifier.fillMaxSize()) {
        TabHeader(
            title = "기록",
            subtitle = "저장된 대화 ${sessions.size}개 · 날짜·제목·사전 노트·자막·힌트·리캡을 이 기기에 보관해요.",
        )
        Spacer(Modifier.height(10.dp))
        if (sessions.isEmpty()) {
            EmptyStateCard(
                icon = AppIcons.Clock,
                title = "저장된 대화 기록이 없어요",
                description = "대화를 끝내면 자동 리캡과 함께 여기에 저장돼요. '대화' 탭의 샘플 대화 시뮬레이션으로 먼저 체험해 볼 수 있어요.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 18.dp),
            ) {
                items(sessions, key = { it.id }) { session ->
                    SessionCard(session = session, onClick = { onOpenDetail(session.id) })
                }
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: SessionRecord,
    onClick: () -> Unit,
) {
    val palette = RokidTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = Formatters.dateTime(session.endedAtMs),
                color = palette.textTertiary,
                fontSize = 10.5.sp,
                modifier = Modifier.weight(1f),
            )
            Pill(text = Formatters.duration(session.endedAtMs - session.startedAtMs), color = palette.textSecondary)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = session.title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = "열기",
                tint = palette.textTertiary,
                modifier = Modifier.size(17.dp),
            )
        }
        if (session.prepNoteTitle.isNotBlank()) {
            Spacer(Modifier.height(5.dp))
            Pill(text = "사전 노트 · ${session.prepNoteTitle}", color = palette.accent)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = session.recap.oneLine.ifBlank { "(요약 없음)" },
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(text = "자막 ${session.transcript.size}줄", color = palette.textSecondary)
            Pill(text = "힌트 ${session.cues.size}개", color = palette.success)
            if (session.recap.fallback) Pill(text = "자동 리캡 아님", color = palette.warning)
        }
    }
}

@Composable
fun SessionDetailScreen(
    viewModel: RokidHintViewModel,
    sessionId: String,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val palette = RokidTheme.colors
    val context = LocalContext.current
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val session = sessions.firstOrNull { it.id == sessionId }
    var detailCue by remember { mutableStateOf<Cue?>(null) }

    if (session == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            ScreenTopBar(title = "대화 기록", subtitle = "삭제됐거나 찾을 수 없는 기록", onBack = onBack)
            SectionCard(title = "기록을 찾을 수 없어요") {
                Text(
                    text = "이미 삭제됐거나 저장되지 않은 기록이에요.",
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                )
                Spacer(Modifier.height(12.dp))
                ActionButton(text = "뒤로", onClick = onBack, modifier = Modifier.fillMaxWidth())
            }
        }
        return
    }

    val share = {
        shareText(
            context = context,
            text = SessionShareText.build(session),
            subject = "로키드 힌트 · ${session.title}",
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTopBar(
            title = session.title,
            subtitle = Formatters.dateTime(session.endedAtMs),
            onBack = onBack,
            actions = {
                IconButtonRound(
                    icon = AppIcons.Share,
                    contentDescription = "공유",
                    onClick = share,
                    tint = palette.accent,
                    background = palette.card,
                    size = 38.dp,
                    iconSize = 18.dp,
                )
            },
        )

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(text = Formatters.duration(session.endedAtMs - session.startedAtMs), color = palette.accent)
                Spacer(Modifier.width(6.dp))
                Pill(text = "자막 ${session.transcript.size}줄", color = palette.textSecondary)
                Spacer(Modifier.width(6.dp))
                Pill(text = "힌트 ${session.cues.size}개", color = palette.success)
            }
            Spacer(Modifier.height(10.dp))
            InfoLine("시작", Formatters.dateTime(session.startedAtMs))
            InfoLine("사전 노트", session.prepNoteTitle.ifBlank { "없음" })
            InfoLine("모델", session.model.ifBlank { "기록 없음" })
        }

        SectionCard(
            title = "한 줄 요약",
            subtitle = if (session.recap.fallback) "자동 리캡 대신 자막을 정리해 둔 기록이에요." else null,
        ) {
            if (session.recap.fallback) {
                Pill(text = "자동 리캡 아님", color = palette.warning)
                Spacer(Modifier.height(8.dp))
            }
            Text(
                text = session.recap.oneLine.ifBlank { "(요약 없음)" },
                color = palette.textPrimary,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        SectionCard(title = "핵심 결론") {
            BulletList(items = session.recap.conclusions, accent = palette.success)
        }

        SectionCard(title = "상세 논의") {
            BulletList(items = session.recap.discussion, accent = palette.accent)
        }

        SectionCard(title = "할 일 (액션 아이템)") {
            BulletList(items = session.recap.actionItems, emptyText = "없음", accent = palette.warning)
        }

        SectionCard(title = "인사이트", subtitle = "대화 목적 달성 여부 · 다음 질문 제안") {
            BulletList(items = session.recap.insights, accent = palette.textSecondary)
        }

        SectionCard(
            title = "생성된 힌트 (Cue List)",
            subtitle = "총 ${session.cues.size}개 · 탭하면 자세히 볼 수 있어요",
        ) {
            if (session.cues.isEmpty()) {
                Text(text = "이 대화에서 생성된 힌트가 없어요.", color = palette.textTertiary, fontSize = 12.sp)
            } else {
                session.cues.forEach { cue ->
                    SavedCueRow(
                        cue = cue,
                        onClick = {
                            detailCue = Cue(
                                id = "saved_${cue.timestampMs}",
                                category = cue.category,
                                summary = cue.summary,
                                detail = cue.detail,
                                timestampMs = cue.timestampMs,
                            )
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
        }

        SectionCard(title = "전체 자막", subtitle = "${session.transcript.size}줄") {
            if (session.transcript.isEmpty()) {
                Text(text = "저장된 자막이 없어요.", color = palette.textTertiary, fontSize = 12.sp)
            } else {
                session.transcript.forEach { line ->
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
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ConfirmActionButton(
                text = "기록 삭제",
                confirmText = "정말 삭제할까요?",
                accent = palette.danger,
                onConfirm = {
                    viewModel.deleteSession(session.id)
                    onDeleted()
                },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                text = "공유하기",
                onClick = share,
                icon = AppIcons.Share,
                filled = true,
                modifier = Modifier.weight(1f),
            )
        }
    }

    detailCue?.let { cue ->
        CueDetailDialog(
            cue = cue,
            autoPopup = true,
            onShowOnHud = null,
            onDismiss = { detailCue = null },
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val palette = RokidTheme.colors
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(text = label, color = palette.textTertiary, fontSize = 11.5.sp, modifier = Modifier.width(64.dp))
        Text(
            text = value,
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SavedCueRow(cue: CueRecord, onClick: () -> Unit) {
    val palette = RokidTheme.colors
    val tint = cueCategoryColor(cue.category)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CategoryBadge(category = cue.category, size = 26.dp)
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = cue.category.label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
            )
            if (cue.detail.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = cue.detail,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
