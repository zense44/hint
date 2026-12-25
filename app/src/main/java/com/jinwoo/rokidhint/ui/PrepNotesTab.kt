package com.jinwoo.rokidhint.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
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
import com.jinwoo.rokidhint.core.Formatters
import com.jinwoo.rokidhint.core.PrepNote
import com.jinwoo.rokidhint.core.PrepNotes
import com.jinwoo.rokidhint.data.PrepNoteStore
import com.jinwoo.rokidhint.ui.components.ActionButton
import com.jinwoo.rokidhint.ui.components.AppIcons
import com.jinwoo.rokidhint.ui.components.ConfirmActionButton
import com.jinwoo.rokidhint.ui.components.EmptyStateCard
import com.jinwoo.rokidhint.ui.components.Pill
import com.jinwoo.rokidhint.ui.components.RokidField
import com.jinwoo.rokidhint.ui.components.ScreenTopBar
import com.jinwoo.rokidhint.ui.components.SectionCard
import com.jinwoo.rokidhint.ui.theme.RokidTheme
import com.jinwoo.rokidhint.util.documentDisplayName
import com.jinwoo.rokidhint.util.readUriText

@Composable
fun PrepNotesTab(
    viewModel: RokidHintViewModel,
    notes: List<PrepNote>,
    onOpenEditor: (String?) -> Unit,
    onOpenConversation: () -> Unit,
) {
    val context = LocalContext.current
    val palette = RokidTheme.colors
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = readUriText(context, uri, PrepNoteStore.MAX_IMPORT_BYTES)
            if (text == null) {
                viewModel.showNotice("TXT 파일을 읽지 못했어요. 파일 접근 권한을 확인해 주세요.", isError = true)
            } else {
                val name = documentDisplayName(context, uri)
                viewModel.importPrepNoteFile(name, text)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabHeader(
            title = "사전 노트",
            subtitle = "대화 전 배경·상대방·내 입장·핵심 질문을 적어 두면 Gemini 힌트가 더 정확해져요. (최대 5,000자)",
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(
                text = "새 노트",
                onClick = { onOpenEditor(null) },
                icon = AppIcons.Plus,
                filled = true,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                text = "TXT 가져오기",
                onClick = { importLauncher.launch(arrayOf("text/plain", "text/*")) },
                icon = AppIcons.FileImport,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))

        if (notes.isEmpty()) {
            EmptyStateCard(
                icon = AppIcons.Template,
                title = "사전 노트가 없어요",
                description = "첫 대화 전에 상대방·내 입장·핵심 질문을 적어 두세요. .txt 메모가 있으면 그대로 가져올 수 있어요.",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(
                        text = "새 노트 만들기",
                        onClick = { onOpenEditor(null) },
                        icon = AppIcons.Plus,
                        filled = true,
                    )
                    ActionButton(
                        text = "TXT 가져오기",
                        onClick = { importLauncher.launch(arrayOf("text/plain", "text/*")) },
                        icon = AppIcons.FileImport,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 18.dp),
            ) {
                items(notes, key = { it.id }) { note ->
                    PrepNoteCard(
                        note = note,
                        onOpen = { onOpenEditor(note.id) },
                        onUseForConversation = {
                            viewModel.selectPrepNote(note.id)
                            onOpenConversation()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PrepNoteCard(
    note: PrepNote,
    onOpen: () -> Unit,
    onUseForConversation: () -> Unit,
) {
    val palette = RokidTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .clickable(onClick = onOpen)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = note.title,
                color = palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Pill(text = PrepNotes.countLabel(note.content), color = palette.textSecondary)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = note.preview(140).ifBlank { "(내용 없음)" },
            color = palette.textSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "수정 ${Formatters.dateTime(note.updatedAtMs)}",
                color = palette.textTertiary,
                fontSize = 10.5.sp,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                text = "이 노트로 대화",
                onClick = onUseForConversation,
                icon = AppIcons.Play,
                fontSizeSp = 11.sp,
            )
        }
    }
}

@Composable
fun PrepNoteEditorScreen(
    viewModel: RokidHintViewModel,
    noteId: String?,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    onUseForConversation: (String) -> Unit,
) {
    val palette = RokidTheme.colors
    val context = LocalContext.current
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val existing = notes.firstOrNull { it.id == noteId }

    var title by remember(noteId, existing?.updatedAtMs) { mutableStateOf(existing?.title.orEmpty()) }
    var content by remember(noteId, existing?.updatedAtMs) { mutableStateOf(existing?.content.orEmpty()) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = readUriText(context, uri, PrepNoteStore.MAX_IMPORT_BYTES)
            if (text == null) {
                viewModel.showNotice("TXT 파일을 읽지 못했어요.", isError = true)
            } else {
                content = PrepNotes.limit(text)
                if (title.isBlank()) title = PrepNotes.titleFromFileName(documentDisplayName(context, uri))
                if (PrepNotes.wasTruncated(text)) {
                    viewModel.showNotice("TXT 내용을 불러왔어요 · 5,000자를 넘는 부분은 잘라냈어요.")
                } else {
                    viewModel.showNotice("TXT 내용을 편집기에 불러왔어요.")
                }
            }
        }
    }

    val saveCurrent: () -> PrepNote? = {
        if (title.isBlank() && content.isBlank()) {
            viewModel.showNotice("제목이나 내용을 입력해 주세요.", isError = true)
            null
        } else {
            val saved = viewModel.savePrepNote(noteId, title, content)
            viewModel.showNotice("사전 노트 '${saved.title}'를 저장했어요.")
            saved
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTopBar(
            title = if (existing == null) "새 사전 노트" else "사전 노트 편집",
            subtitle = PrepNotes.countLabel(content),
            onBack = onBack,
        )

        SectionCard {
            Text(text = "제목", color = palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            RokidField(
                value = title,
                onValueChange = { title = it.take(PrepNotes.MAX_TITLE_CHARS) },
                placeholder = "예: 오사카 여행 상담 · 12월 25일",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "내용",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = PrepNotes.countLabel(content),
                    color = if (content.length >= PrepNotes.MAX_CHARS) palette.warning else palette.textTertiary,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            RokidField(
                value = content,
                onValueChange = { content = PrepNotes.limit(it) },
                placeholder = "배경 정보 · 상대방 · 내 입장 · 핵심 질문 · 참고 자료를 자유롭게 적어 두세요.\n대화를 시작하면 이 노트가 Gemini 프롬프트에 배경 정보로 함께 들어가요.",
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                maxLines = 20,
                minHeight = 240.dp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(
                    text = "TXT로 불러오기",
                    onClick = { importLauncher.launch(arrayOf("text/plain", "text/*")) },
                    icon = AppIcons.FileImport,
                    modifier = Modifier.weight(1f),
                )
                if (content.length >= PrepNotes.MAX_CHARS) {
                    Pill(text = "5,000자 제한 도달", color = palette.warning)
                }
            }
        }

        ActionButton(
            text = "저장",
            onClick = { saveCurrent()?.let { onBack() } },
            icon = AppIcons.Check,
            filled = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (existing != null) {
                ConfirmActionButton(
                    text = "삭제",
                    confirmText = "정말 삭제할까요?",
                    accent = palette.danger,
                    onConfirm = {
                        viewModel.deletePrepNote(existing.id)
                        onDeleted()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            ActionButton(
                text = "저장하고 대화에 사용",
                onClick = {
                    val saved = saveCurrent() ?: return@ActionButton
                    viewModel.selectPrepNote(saved.id)
                    onUseForConversation(saved.id)
                },
                icon = AppIcons.Chat,
                modifier = Modifier.weight(1f),
            )
        }

        Text(
            text = "사전 노트는 이 기기 안(filesDir/prep_notes.json)에만 저장돼요. 대화를 시작할 때 노트 내용이 Gemini 프롬프트에 배경 정보로 포함되며, API 키는 로컬 Keystore로 암호화해 보관해요.",
            color = palette.textTertiary,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
        )
    }
}

