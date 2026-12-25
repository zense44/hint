package com.jinwoo.rokidhint.data

import android.content.Context
import com.jinwoo.rokidhint.core.SessionCodec
import com.jinwoo.rokidhint.core.SessionRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * 대화 기록 저장소 — filesDir/sessions.json.
 * 날짜 · 제목 · 사전 노트명 · 전체 자막 · 힌트 목록 · 리캡을 한 세션 단위로 보관한다.
 */
class SessionStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)

    private val _sessions = MutableStateFlow(load())
    val sessions: StateFlow<List<SessionRecord>> = _sessions.asStateFlow()

    private fun load(): List<SessionRecord> =
        runCatching { SessionCodec.decode(file.takeIf { it.exists() }?.readText(Charsets.UTF_8)) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.endedAtMs }

    @Synchronized
    private fun persist(list: List<SessionRecord>) {
        val sorted = list.sortedByDescending { it.endedAtMs }
        runCatching {
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(SessionCodec.encode(sorted), Charsets.UTF_8)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
        _sessions.value = sorted
    }

    fun get(id: String?): SessionRecord? = if (id == null) null else _sessions.value.firstOrNull { it.id == id }

    fun save(record: SessionRecord) {
        val next = _sessions.value.filterNot { it.id == record.id } + record
        persist(next.take(MAX_SESSIONS))
    }

    fun delete(id: String) {
        persist(_sessions.value.filterNot { it.id == id })
    }

    companion object {
        const val FILE_NAME = "sessions.json"
        const val MAX_SESSIONS = 200
    }
}
