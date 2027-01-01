package com.jinwoo.jarvispro.core

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiRequestBuilderTest {

    private fun obj(json: String) = JsonParser.parseString(json).asJsonObject

    @Test
    fun mainBodyUses2048OutputTokensAndTemperatureOne() {
        val root = obj(GeminiRequestBuilder.buildMainBody(userText = "오늘 날씨 어때?"))
        val config = root.getAsJsonObject("generationConfig")
        assertEquals(2048, config.get("maxOutputTokens").asInt)
        assertEquals(GeminiRequestBuilder.MAX_OUTPUT_TOKENS, 2048)
        assertEquals(1.0, config.get("temperature").asDouble, 0.0001)
        // 본답변은 thinking을 막지 않는다(thinkingConfig 없음 = 모델 기본 허용).
        assertFalse(config.has("thinkingConfig"))
    }

    @Test
    fun mainBodyHasSystemInstructionAndUserTurn() {
        val root = obj(GeminiRequestBuilder.buildMainBody(userText = "안녕"))
        val system = root.getAsJsonObject("systemInstruction").getAsJsonArray("parts")[0].asJsonObject
        assertTrue(system.get("text").asString.contains("자비스"))
        val contents = root.getAsJsonArray("contents")
        assertEquals(1, contents.size())
        val user = contents[0].asJsonObject
        assertEquals("user", user.get("role").asString)
        val parts = user.getAsJsonArray("parts")
        assertEquals(1, parts.size())
        assertEquals("안녕", parts[0].asJsonObject.get("text").asString)
    }

    @Test
    fun imageIsSentAsInlineDataJpegBeforeText() {
        val root = obj(GeminiRequestBuilder.buildMainBody(userText = "이게 뭐야?", imageJpegBase64 = "QUJD"))
        val parts = root.getAsJsonArray("contents").last().asJsonObject.getAsJsonArray("parts")
        assertEquals(2, parts.size())
        val inline = parts[0].asJsonObject.getAsJsonObject("inlineData")
        assertEquals("image/jpeg", inline.get("mimeType").asString)
        assertEquals("QUJD", inline.get("data").asString)
        assertEquals("이게 뭐야?", parts[1].asJsonObject.get("text").asString)
    }

    @Test
    fun historyIsIncludedAndTrimmedToEightTurns() {
        val history = ArrayList<ChatTurn>()
        for (i in 1..6) {
            history.add(ChatTurn(ChatTurn.USER, "질문$i"))
            history.add(ChatTurn(ChatTurn.MODEL, "답변$i"))
        }
        val root = obj(GeminiRequestBuilder.buildMainBody(userText = "새 질문", history = history))
        val contents = root.getAsJsonArray("contents")
        // 최근 8턴 + 현재 질문 1 = 9
        assertEquals(9, contents.size())
        assertEquals("질문3", contents[0].asJsonObject.getAsJsonArray("parts")[0].asJsonObject.get("text").asString)
        assertEquals("새 질문", contents[8].asJsonObject.getAsJsonArray("parts")[0].asJsonObject.get("text").asString)
    }

    @Test
    fun routerBodyUsesThinkingBudgetZeroAndEightTokens() {
        val root = obj(GeminiRequestBuilder.buildRouterBody("오늘 날씨 어때?"))
        val config = root.getAsJsonObject("generationConfig")
        assertEquals(8, config.get("maxOutputTokens").asInt)
        assertEquals(0, config.getAsJsonObject("thinkingConfig").get("thinkingBudget").asInt)
        assertEquals(0.0, config.get("temperature").asDouble, 0.0001)
        val prompt = root.getAsJsonArray("contents")[0].asJsonObject.getAsJsonArray("parts")[0].asJsonObject.get("text").asString
        assertTrue(prompt.contains("오늘 날씨 어때?"))
        assertTrue(prompt.contains("YES or NO"))
        assertEquals(1, root.getAsJsonArray("contents").size())
    }

    @Test
    fun testBodyUses256TokensAndThinkingBudgetZero() {
        val root = obj(GeminiRequestBuilder.buildTestBody())
        val config = root.getAsJsonObject("generationConfig")
        assertEquals(256, config.get("maxOutputTokens").asInt)
        assertEquals(GeminiRequestBuilder.TEST_MAX_OUTPUT_TOKENS, 256)
        assertEquals(0, config.getAsJsonObject("thinkingConfig").get("thinkingBudget").asInt)
        val text = root.getAsJsonArray("contents")[0].asJsonObject.getAsJsonArray("parts")[0].asJsonObject.get("text").asString
        assertNotNull(text)
        assertTrue(text.contains("연결"))
    }

    @Test
    fun historyPolicyAppendKeepsLastEightTurns() {
        var history = emptyList<ChatTurn>()
        for (i in 1..5) {
            history = HistoryPolicy.append(history, "Q$i", "A$i")
        }
        assertEquals(8, history.size)
        assertEquals("Q2", history.first().text)
        assertEquals(ChatTurn.USER, history.first().role)
        assertEquals("A5", history.last().text)
        assertEquals(ChatTurn.MODEL, history.last().role)
    }

    @Test
    fun historyPolicyTrimDropsLeadingModelTurn() {
        val turns = listOf(
            ChatTurn(ChatTurn.MODEL, "남은 답"),
            ChatTurn(ChatTurn.USER, "질문"),
            ChatTurn(ChatTurn.MODEL, "답"),
        )
        val trimmed = HistoryPolicy.trim(turns)
        assertEquals(2, trimmed.size)
        assertEquals(ChatTurn.USER, trimmed.first().role)
        assertTrue(HistoryPolicy.trim(emptyList<ChatTurn>()).isEmpty())
        assertTrue(HistoryPolicy.trim(listOf(ChatTurn(ChatTurn.MODEL, "a"), ChatTurn(ChatTurn.MODEL, "b"))).isEmpty())
    }

    @Test
    fun historyPolicyTrimsToEightFromLongerList() {
        val long = (1..20).flatMap { listOf(ChatTurn(ChatTurn.USER, "Q$it"), ChatTurn(ChatTurn.MODEL, "A$it")) }
        val trimmed = HistoryPolicy.trim(long)
        assertEquals(8, trimmed.size)
        assertEquals("Q17", trimmed.first().text)
        assertEquals("A20", trimmed.last().text)
    }

    @Test
    fun mainBodyTemperatureIsOne() {
        val config = obj(GeminiRequestBuilder.buildMainBody("x")).getAsJsonObject("generationConfig")
        assertEquals(1.0, config.get("temperature").asDouble, 0.0001)
    }
}
