package com.jinwoo.jarvispro.core

/**
 * 진단 로그 규칙 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * v5.2는 질문·답변 원문을 평문으로 저장했다. v6.0은 "민감 원문 저장 제외"가 켜져 있으면
 * 질문/답변 원문을 파일에 남기지 않고 길이만 기록한다. 로그는 최근 50줄만 유지한다.
 */
object DiagPolicy {
    const val MAX_LINES = 50

    fun append(existing: List<String>, line: String, maxLines: Int = MAX_LINES): List<String> {
        val safeMax = if (maxLines < 1) 1 else maxLines
        return (existing + line).takeLast(safeMax)
    }

    fun redactSensitive(text: String?): String {
        val length = text?.length ?: 0
        return "(원문 비저장 · ${length}자)"
    }

    /** 설정 화면에 보여줄 최근 질문/답변 요약 한 줄. */
    fun summarize(query: String, answer: String, excludeSensitive: Boolean): String =
        if (excludeSensitive) {
            "질문 ${query.length}자 · 답변 ${answer.length}자 (원문 저장 안 함)"
        } else {
            "Q: ${query.take(120)}\nA: ${answer.take(160)}"
        }

    fun formatLine(timeLabel: String, tag: String, message: String): String =
        "[$timeLabel] [$tag] $message"
}
