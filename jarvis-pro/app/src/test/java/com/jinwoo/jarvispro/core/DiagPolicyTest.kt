package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagPolicyTest {

    @Test
    fun appendKeepsOnlyLastLinesWithinLimit() {
        var lines = emptyList<String>()
        for (i in 1..60) lines = DiagPolicy.append(lines, "line$i", 50)
        assertEquals(DiagPolicy.MAX_LINES, lines.size)
        assertEquals("line11", lines.first())
        assertEquals("line60", lines.last())
    }

    @Test
    fun appendWithZeroOrNegativeLimitStillKeepsLatestLine() {
        var lines = listOf("old")
        lines = DiagPolicy.append(lines, "new", 0)
        assertEquals(listOf("new"), lines)
        lines = DiagPolicy.append(lines, "newer", -3)
        assertEquals(listOf("newer"), lines)
    }

    @Test
    fun redactSensitiveHidesOriginalText() {
        val redacted = DiagPolicy.redactSensitive("비밀번호 알려줘")
        assertFalse(redacted.contains("비밀번호"))
        assertTrue(redacted.contains("8자"))
        assertTrue(DiagPolicy.redactSensitive(null).contains("0자"))
    }

    @Test
    fun summarizeWithExcludeNeverContainsOriginalText() {
        val summary = DiagPolicy.summarize("내 주민번호는 123456", "죄송하지만 알려드릴 수 없습니다", excludeSensitive = true)
        assertFalse(summary.contains("주민번호"))
        assertFalse(summary.contains("죄송"))
        assertTrue(summary.contains("원문 저장 안 함"))
        assertTrue(summary.contains("질문"))
    }

    @Test
    fun summarizeWithoutExcludeIncludesTruncatedText() {
        val query = "질문".repeat(100)
        val answer = "답변".repeat(200)
        val summary = DiagPolicy.summarize(query, answer, excludeSensitive = false)
        assertTrue(summary.startsWith("Q: "))
        assertTrue(summary.contains("A: "))
        assertTrue(summary.length < query.length + answer.length)
    }

    @Test
    fun formatLineLayout() {
        assertEquals("[12:34:56] [STT] 인식됨", DiagPolicy.formatLine("12:34:56", "STT", "인식됨"))
    }
}
