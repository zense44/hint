package com.jinwoo.jarvispro.data

import android.content.Context
import com.jinwoo.jarvispro.core.DiagPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 진단 로그: 최근 50줄 링버퍼를 앱 내부 파일(`filesDir/jarvis_diag.log`)에 보관한다.
 *
 * - "민감 원문 저장 제외"가 켜져 있으면 질문·답변 원문은 파일에 남기지 않고 길이만 남긴다.
 * - 마지막 질문/답변 요약은 메모리에만 두고 저장하지 않는다(앱 종료 시 사라짐).
 */
class DiagLog(
    context: Context,
    private val excludeSensitiveProvider: () -> Boolean,
) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val lock = Any()
    private val lines = ArrayDeque<String>()

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    private val _lastSummary = MutableStateFlow<String?>(null)
    val lastSummary: StateFlow<String?> = _lastSummary

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            runCatching {
                if (file.exists()) {
                    file.readLines().filter { it.isNotBlank() }.takeLast(DiagPolicy.MAX_LINES).forEach { lines.addLast(it) }
                }
            }
            _version.value++
        }
    }

    fun log(tag: String, message: String) {
        val line = DiagPolicy.formatLine(timeLabel(), tag, message)
        synchronized(lock) {
            while (lines.size >= DiagPolicy.MAX_LINES) lines.removeFirst()
            lines.addLast(line)
            runCatching { file.writeText(lines.joinToString("\n")) }
        }
        _version.value++
    }

    /** 질문/답변 요약. excludeSensitive가 켜져 있으면 원문은 남기지 않는다. */
    fun logQa(query: String, answer: String) {
        val exclude = excludeSensitiveProvider()
        val summary = DiagPolicy.summarize(query, answer, exclude)
        _lastSummary.value = summary
        log("대화", summary.replace("\n", " · "))
    }

    fun lines(): List<String> = synchronized(lock) { lines.toList() }

    fun clear() {
        synchronized(lock) {
            lines.clear()
            runCatching { file.delete() }
        }
        _lastSummary.value = null
        _version.value++
    }

    private fun timeLabel(): String = SimpleDateFormat("HH:mm:ss", Locale.KOREA).format(Date())

    companion object {
        const val FILE_NAME = "jarvis_diag.log"
    }
}
