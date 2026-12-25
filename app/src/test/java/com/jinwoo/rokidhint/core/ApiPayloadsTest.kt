package com.jinwoo.rokidhint.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiPayloadsTest {

    @Test
    fun geminiBodyFloorsMaxOutputTokensAt1024() {
        val body = ApiPayloads.geminiBody(
            turns = listOf(ChatTurn.user("안녕")),
            maxOutputTokens = 128,
        )
        val root = MiniJson.parse(body) as Map<*, *>
        val config = root.jsonObject("generationConfig")
        assertNotNull(config)
        assertEquals(1024, config!!.jsonInt("maxOutputTokens"))
    }

    @Test
    fun geminiBodyKeepsLargerMaxOutputTokens() {
        val body = ApiPayloads.geminiBody(
            turns = listOf(ChatTurn.user("힌트")),
            maxOutputTokens = 2048,
        )
        val root = MiniJson.parse(body) as Map<*, *>
        assertEquals(2048, root.jsonObject("generationConfig")!!.jsonInt("maxOutputTokens"))
    }

    @Test
    fun geminiBodyJsonModeSetsResponseMimeType() {
        val withJson = MiniJson.parse(
            ApiPayloads.geminiBody(listOf(ChatTurn.user("힌트")), jsonMode = true)
        ) as Map<*, *>
        assertEquals("application/json", withJson.jsonObject("generationConfig")!!.jsonString("responseMimeType"))

        val withoutJson = MiniJson.parse(
            ApiPayloads.geminiBody(listOf(ChatTurn.user("연결 테스트")), jsonMode = false)
        ) as Map<*, *>
        assertNull(withoutJson.jsonObject("generationConfig")!!["responseMimeType"])
    }

    @Test
    fun geminiBodyIncludesSystemInstructionWhenPresent() {
        val root = MiniJson.parse(
            ApiPayloads.geminiBody(
                turns = listOf(ChatTurn.user("질문")),
                systemPrompt = "시스템 프롬프트",
            )
        ) as Map<*, *>
        val sys = root.jsonObject("systemInstruction")
        assertNotNull(sys)
        val parts = sys!!.jsonArray("parts")!!
        assertEquals("시스템 프롬프트", (parts[0] as Map<*, *>).jsonString("text"))
    }

    @Test
    fun geminiBodyOmitsBlankSystemInstruction() {
        val root = MiniJson.parse(
            ApiPayloads.geminiBody(listOf(ChatTurn.user("질문")), systemPrompt = "   ")
        ) as Map<*, *>
        assertNull(root["systemInstruction"])
    }

    @Test
    fun geminiBodyMapsRolesToUserAndModel() {
        val root = MiniJson.parse(
            ApiPayloads.geminiBody(
                turns = listOf(ChatTurn.user("첫 질문"), ChatTurn.model("첫 답"), ChatTurn.user("둘째 질문")),
            )
        ) as Map<*, *>
        val contents = root.jsonArray("contents")!!
        assertEquals(3, contents.size)
        assertEquals("user", (contents[0] as Map<*, *>).jsonString("role"))
        assertEquals("model", (contents[1] as Map<*, *>).jsonString("role"))
        assertEquals("user", (contents[2] as Map<*, *>).jsonString("role"))
        val firstParts = (contents[0] as Map<*, *>).jsonArray("parts")!!
        assertEquals("첫 질문", (firstParts[0] as Map<*, *>).jsonString("text"))
    }

    @Test
    fun normalizeTurnsMergesConsecutiveSameRoleAndSkipsBlank() {
        val turns = listOf(
            ChatTurn.user("하나"),
            ChatTurn.user("둘"),
            ChatTurn.model(" "),
            ChatTurn.model("답"),
            ChatTurn.user("셋"),
        )
        val normalized = ApiPayloads.normalizeTurns(turns)
        assertEquals(3, normalized.size)
        assertEquals("하나\n\n둘", normalized[0].text)
        assertEquals("답", normalized[1].text)
    }

    @Test
    fun geminiBodyClampsTemperature() {
        val high = MiniJson.parse(
            ApiPayloads.geminiBody(listOf(ChatTurn.user("a")), temperature = 5.0)
        ) as Map<*, *>
        assertEquals(1.0, (high.jsonObject("generationConfig")!!["temperature"] as Number).toDouble(), 0.0001)
        val low = MiniJson.parse(
            ApiPayloads.geminiBody(listOf(ChatTurn.user("a")), temperature = -2.0)
        ) as Map<*, *>
        assertEquals(0.0, (low.jsonObject("generationConfig")!!["temperature"] as Number).toDouble(), 0.0001)
    }

    @Test
    fun parseGeminiResponseJoinsPartsAndReadsUsage() {
        val raw = """
            {
              "candidates": [{
                "content": {"role": "model", "parts": [{"text": "{\"topic\":\"주제\","}, {"text": "\"cues\":[]}"}]},
                "finishReason": "STOP"
              }],
              "usageMetadata": {"promptTokenCount": 12, "candidatesTokenCount": 34, "totalTokenCount": 46}
            }
        """.trimIndent()
        val parsed = ApiResponseParser.parseGemini(raw)
        assertNotNull(parsed)
        assertEquals("{\"topic\":\"주제\",\"cues\":[]}", parsed!!.text)
        assertEquals(46, parsed.totalTokens)
        assertEquals(12, parsed.promptTokens)
        assertEquals(34, parsed.outputTokens)
        assertEquals("STOP", parsed.finishReason)
    }

    @Test
    fun parseGeminiBlockedResponseReturnsBlockReason() {
        val parsed = ApiResponseParser.parseGemini("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        assertNotNull(parsed)
        assertEquals("", parsed!!.text)
        assertEquals("SAFETY", parsed.finishReason)
        assertEquals("안전 필터 차단", ApiResponseParser.finishReasonLabel("SAFETY"))
    }

    @Test
    fun parseGeminiHandlesInvalidAndEmptyInput() {
        assertNull(ApiResponseParser.parseGemini(null))
        assertNull(ApiResponseParser.parseGemini(""))
        assertNull(ApiResponseParser.parseGemini("not-json"))
        assertNull(ApiResponseParser.extractErrorMessage(null))
    }

    @Test
    fun errorMessageMappingIsKoreanAndNeverNeedsKey() {
        assertTrue(ApiErrors.message(400, null).contains("HTTP 400"))
        assertTrue(ApiErrors.message(401).contains("API 키"))
        assertTrue(ApiErrors.message(404).contains("모델"))
        assertTrue(ApiErrors.message(429).contains("사용 한도"))
        assertTrue(ApiErrors.message(503).contains("서버 오류"))
        assertTrue(ApiErrors.message(null, networkDetail = "timeout").contains("제한 시간"))
        assertTrue(ApiErrors.message(null, networkDetail = "Unable to resolve host").contains("인터넷"))
        assertTrue(ApiErrors.message(null, networkDetail = "boom").contains("연결하지 못했어요"))
        val withDetail = ApiErrors.message(400, """{"error":{"message":"API key not valid"}}""")
        assertTrue(withDetail.contains("API key not valid"))
        assertFalse(ApiErrors.message(401).contains("secret"))
    }
}
