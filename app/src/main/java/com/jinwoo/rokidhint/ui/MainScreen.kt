package com.jinwoo.rokidhint.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jinwoo.rokidhint.core.HudSpec
import com.jinwoo.rokidhint.ui.components.AppIcons
import com.jinwoo.rokidhint.ui.components.EdgeSwipeBackContainer
import com.jinwoo.rokidhint.ui.components.NoticeBar
import com.jinwoo.rokidhint.ui.theme.RokidHintTheme
import com.jinwoo.rokidhint.ui.theme.RokidTheme
import kotlinx.coroutines.delay

/** 하단 5탭: 대화 / 사전 노트 / 기록 / HUD / 설정. */
enum class AppTab(
    val label: String,
    val icon: ImageVector,
) {
    CONVERSATION("대화", AppIcons.Chat),
    PREP("사전 노트", AppIcons.Template),
    RECORDS("기록", AppIcons.Clock),
    HUD("HUD", AppIcons.Glasses),
    SETTINGS("설정", AppIcons.Sliders),
}

/** 탭 위에 쌓이는 하위 화면 — 모두 왼쪽 끝 스와이프 뒤로가기 적용 대상. */
sealed interface AppScreen {
    val id: String

    data class PrepEditor(val noteId: String?) : AppScreen {
        override val id: String get() = "prep-edit-${noteId ?: "new"}"
    }

    data class SessionDetail(val sessionId: String) : AppScreen {
        override val id: String get() = "session-$sessionId"
    }

    data object FullScreenHud : AppScreen {
        override val id: String get() = "fullscreen-hud"
    }
}

@Composable
fun MainScreen(viewModel: RokidHintViewModel = viewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val live by viewModel.live.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val testingKey by viewModel.testingKey.collectAsStateWithLifecycle()

    var tab by remember { mutableStateOf(AppTab.CONVERSATION) }
    val backStack = remember { mutableStateListOf<AppScreen>() }
    val context = LocalContext.current

    // 안내 문구는 4.5초 뒤 자동으로 사라진다.
    LaunchedEffect(notice?.id) {
        if (notice != null) {
            delay(4500L)
            viewModel.dismissNotice()
        }
    }

    // 대화 종료 → 저장된 기록 상세 화면으로 이동.
    LaunchedEffect(live.endedSessionId) {
        val id = viewModel.consumeEndedSessionId()
        if (id != null) {
            backStack.add(AppScreen.SessionDetail(id))
        }
    }

    // 힌트 표시 유지 시간이 지나면 자동 페이드아웃(카드 내리기).
    LaunchedEffect(live.currentCueEpoch, settings.cueDurationSec) {
        if (live.currentCue != null) {
            delay(settings.cueDurationSec * 1000L)
            viewModel.clearCurrentCue(live.currentCueEpoch)
        }
    }

    // 대화 중에는 화면을 꺼지지 않게.
    DisposableEffect(live.sessionActive) {
        val activity = context.findActivity()
        if (live.sessionActive) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (live.sessionActive) {
                activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    RokidHintTheme(theme = settings.theme) {
        val palette = RokidTheme.colors
        val pop: () -> Unit = { if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) }
        val open: (AppScreen) -> Unit = { backStack.add(it) }

        BackHandler(enabled = backStack.isNotEmpty()) { pop() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.background),
        ) {
            val screen = backStack.lastOrNull()
            if (screen == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp),
                ) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        when (tab) {
                            AppTab.CONVERSATION -> ConversationTab(
                                viewModel = viewModel,
                                live = live,
                                settings = settings,
                                notes = notes,
                                onOpenSettings = { tab = AppTab.SETTINGS },
                            )
                            AppTab.PREP -> PrepNotesTab(
                                viewModel = viewModel,
                                notes = notes,
                                onOpenEditor = { noteId -> open(AppScreen.PrepEditor(noteId)) },
                                onOpenConversation = { tab = AppTab.CONVERSATION },
                            )
                            AppTab.RECORDS -> RecordsTab(
                                sessions = sessions,
                                onOpenDetail = { sessionId -> open(AppScreen.SessionDetail(sessionId)) },
                            )
                            AppTab.HUD -> HudTab(
                                viewModel = viewModel,
                                live = live,
                                settings = settings,
                                onOpenFullscreen = { open(AppScreen.FullScreenHud) },
                            )
                            AppTab.SETTINGS -> SettingsTab(
                                viewModel = viewModel,
                                settings = settings,
                                testingKey = testingKey,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    BottomNav(current = tab, onSelect = { tab = it })
                    Spacer(Modifier.height(6.dp))
                }
            } else {
                // 하위 화면: 왼쪽 끝 0~28dp 스와이프로 뒤로 한 칸 (전체화면 HUD 포함).
                EdgeSwipeBackContainer(
                    enabled = settings.edgeSwipeBack,
                    onBack = pop,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when (screen) {
                        AppScreen.FullScreenHud -> FullScreenHudScreen(
                            viewModel = viewModel,
                            live = live,
                            settings = settings,
                            onBack = pop,
                        )
                        is AppScreen.PrepEditor -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.background)
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp),
                        ) {
                            PrepNoteEditorScreen(
                                viewModel = viewModel,
                                noteId = screen.noteId,
                                onBack = pop,
                                onDeleted = pop,
                                onUseForConversation = {
                                    backStack.clear()
                                    tab = AppTab.CONVERSATION
                                },
                            )
                        }
                        is AppScreen.SessionDetail -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.background)
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp),
                        ) {
                            SessionDetailScreen(
                                viewModel = viewModel,
                                sessionId = screen.sessionId,
                                onBack = pop,
                                onDeleted = pop,
                            )
                        }
                    }
                }
            }

            // 상단 알림 배너 (탭·하위 화면 위에 공통으로)
            val currentNotice = notice
            if (currentNotice != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    NoticeBar(notice = currentNotice, onDismiss = viewModel::dismissNotice)
                }
            }
        }
    }
}

@Composable
private fun BottomNav(
    current: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    val palette = RokidTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AppTab.entries.forEach { item ->
            val selected = item == current
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) palette.accentSoft else Color.Transparent)
                    .clickable { onSelect(item) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = if (selected) palette.accent else palette.textTertiary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.label,
                    color = if (selected) palette.accent else palette.textTertiary,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 탭 화면 공용 제목 줄. */
@Composable
internal fun TabHeader(
    title: String,
    subtitle: String,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val palette = RokidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
        }
        trailing()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
