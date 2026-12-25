package com.jinwoo.rokidhint.data

import android.content.Context
import com.jinwoo.rokidhint.core.Ids
import com.jinwoo.rokidhint.core.PrepNote
import com.jinwoo.rokidhint.core.PrepNoteCodec
import com.jinwoo.rokidhint.core.PrepNotes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * 사전 노트 로컬 저장소 — filesDir/prep_notes.json (가볍고 안정적인 JSON 파일).
 * 모든 쓰기는 UTF-8 · 원자적 임시 파일 교체로 한다.
 */
class PrepNoteStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)

    private val _notes = MutableStateFlow(load())
    val notes: StateFlow<List<PrepNote>> = _notes.asStateFlow()

    private fun load(): List<PrepNote> =
        runCatching { PrepNoteCodec.decode(file.takeIf { it.exists() }?.readText(Charsets.UTF_8)) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.updatedAtMs }

    @Synchronized
    private fun persist(list: List<PrepNote>) {
        val sorted = list.sortedByDescending { it.updatedAtMs }
        runCatching {
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(PrepNoteCodec.encode(sorted), Charsets.UTF_8)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
        _notes.value = sorted
    }

    fun get(id: String?): PrepNote? = if (id == null) null else _notes.value.firstOrNull { it.id == id }

    /** 새 노트를 만들거나 기존 노트를 고친다. 내용은 5,000자로 제한한다. */
    fun save(
        id: String?,
        title: String,
        content: String,
        nowMs: Long = System.currentTimeMillis(),
    ): PrepNote {
        val cleanTitle = PrepNotes.cleanTitle(title)
        val cleanContent = PrepNotes.limit(content)
        val existing = get(id)
        val note = if (existing != null) {
            existing.copy(title = cleanTitle, content = cleanContent, updatedAtMs = nowMs)
        } else {
            PrepNote(
                id = id ?: Ids.newId("note"),
                title = cleanTitle,
                content = cleanContent,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        }
        val next = _notes.value.filterNot { it.id == note.id } + note
        persist(next.take(MAX_NOTES))
        return note
    }

    fun delete(id: String) {
        persist(_notes.value.filterNot { it.id == id })
    }

    fun importText(fileName: String?, text: String, nowMs: Long = System.currentTimeMillis()): PrepNote {
        val title = PrepNotes.titleFromFileName(fileName)
        return save(id = null, title = title, content = text, nowMs = nowMs)
    }

    companion object {
        const val FILE_NAME = "prep_notes.json"
        const val MAX_NOTES = 100
        const val MAX_IMPORT_BYTES = 256 * 1024
    }
}
