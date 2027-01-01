package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiResponseParserTest {

    private fun success(json: String): ParsedReply {
        val result = GeminiResponseParser.parse(json)
        assertTrue("성공이어야 하는데: $result", result is GeminiParseResult.Success)
        return (result as GeminiParseResult.Success).reply
    }

    private fun failure(json: String?): GeminiParseResult.Failure {
        val result = GeminiResponseParser.parse(json)
        assertTrue("실패여야 하는데: $result", result is GeminiParseResult.Failure)
        return result as GeminiParseResult.Failure
    }

    @Test
    fun plainTextAnswerIsReturned() {
        val json = """{"candidates":[{"content":{"parts":[{"text":"서울은 맑음입니다."}]},"finishReason":"STOP"}]}"""
        val reply = success(json)
        assertEquals("서울은 맑음입니다.", reply.text)
        assertEquals("STOP", reply.finishReason)
        assertEquals(0, reply.thoughtPartsSkipped)
    }

    @Test
    fun thoughtPartsAreSkippedAndNeverSpoken() {
        val json = """
            {"candidates":[{"content":{"parts":[
              {"text":"사용자가 날씨를 묻네. 먼저 서울 날씨를 떠올리자.","thought":true},
              {"text":"오늘 서울은 맑고 3도입니다."}
            ]},"finishReason":"STOP"}]}
        """.trimIndent()
        val reply = success(json)
        assertEquals("오늘 서울은 맑고 3도입니다.", reply.text)
        assertEquals(1, reply.thoughtPartsSkipped)
        assertTrue(!reply.text.contains("사용자가"))
    }

    @Test
    fun multipleThoughtPartsAndMultipleTextParts() {
        val json = """
            {"candidates":[{"content":{"parts":[
              {"text":"생각1","thought":true},
              {"text":"생각2","thought":true},
              {"text":"첫 문장. "},
              {"text":"둘째 문장.","thought":false}
            ]}}]}
        """.trimIndent()
        val reply = success(json)
        assertEquals("첫 문장. 둘째 문장.", reply.text)
        assertEquals(2, reply.thoughtPartsSkipped)
    }

    @Test
    fun thoughtOnlyResponseIsClearEmptyFailure() {
        val json = """{"candidates":[{"content":{"parts":[{"text":"속으로만 생각함","thought":true}]},"finishReason":"STOP"}]}"""
        val f = failure(json)
        assertEquals(ParseFailureKind.EMPTY_RESPONSE, f.kind)
        assertTrue(f.userMessage.contains("생각 과정만"))
    }

    @Test
    fun maxTokensEmptyGivesTokenMessage() {
        val json = """{"candidates":[{"content":{"parts":[{"text":"","thought":true}]},"finishReason":"MAX_TOKENS"}]}"""
        val f = failure(json)
        assertEquals(ParseFailureKind.MAX_TOKENS_EMPTY, f.kind)
        assertEquals("MAX_TOKENS", f.finishReason)
        assertTrue(f.userMessage.contains("토큰 한도"))
    }

    @Test
    fun safetyFinishReasonGivesSafetyMessage() {
        val json = """{"candidates":[{"content":{"parts":[]},"finishReason":"SAFETY"}]}"""
        val f = failure(json)
        assertEquals(ParseFailureKind.SAFETY_BLOCKED, f.kind)
        assertEquals("SAFETY", f.finishReason)
        assertTrue(f.userMessage.contains("안전 정책"))
    }

    @Test
    fun recitationFinishReasonIsHandled() {
        val json = """{"candidates":[{"finishReason":"RECITATION"}]}"""
        val f = failure(json)
        assertEquals(ParseFailureKind.RECITATION_BLOCKED, f.kind)
        assertTrue(f.userMessage.contains("저작권"))
    }

    @Test
    fun promptFeedbackBlockReasonIsReported() {
        val json = """{"promptFeedback":{"blockReason":"PROHIBITED_CONTENT"}}"""
        val f = failure(json)
        assertEquals(ParseFailureKind.BLOCKED_PROMPT, f.kind)
        assertEquals("PROHIBITED_CONTENT", f.blockReason)
        assertTrue(f.userMessage.contains("PROHIBITED_CONTENT"))
    }

    @Test
    fun noCandidatesGivesNoCandidateFailure() {
        val f = failure("""{"usageMetadata":{"totalTokenCount":3}}""")
        assertEquals(ParseFailureKind.NO_CANDIDATE, f.kind)
    }

    @Test
    fun invalidJsonGivesInvalidJsonFailure() {
        assertEquals(ParseFailureKind.INVALID_JSON, failure("<html>502</html>").kind)
        assertEquals(ParseFailureKind.INVALID_JSON, failure("").kind)
        assertEquals(ParseFailureKind.INVALID_JSON, failure(null).kind)
    }

    @Test
    fun stopWithBlankTextGivesEmptyResponseMessage() {
        val json = """{"candidates":[{"content":{"parts":[{"text":"   "}]},"finishReason":"STOP"}]}"""
        val f = failure(json)
        assertEquals(ParseFailureKind.EMPTY_RESPONSE, f.kind)
        assertTrue(f.userMessage.contains("빈 응답"))
    }

    @Test
    fun unknownFinishReasonIsMentionedInMessage() {
        val json = """{"candidates":[{"content":{"parts":[]},"finishReason":"OTHER"}]}"""
        val f = failure(json)
        assertEquals(ParseFailureKind.EMPTY_RESPONSE, f.kind)
        assertTrue(f.userMessage.contains("OTHER"))
    }

    @Test
    fun answerIsTrimmed() {
        val json = """{"candidates":[{"content":{"parts":[{"text":"  네.  "}]}}]}"""
        assertEquals("네.", success(json).text)
    }
}
