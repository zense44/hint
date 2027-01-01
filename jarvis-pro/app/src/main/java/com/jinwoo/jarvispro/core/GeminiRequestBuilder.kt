package com.jinwoo.jarvispro.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/** 대화 한 턴. role은 Gemini 규칙대로 "user" 또는 "model". */
data class ChatTurn(
    val role: String,
    val text: String,
) {
    companion object {
        const val USER = "user"
        const val MODEL = "model"
    }
}

/**
 * Gemini `generateContent` 요청 본문을 만든다 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * v5.2 버그 수정:
 *  - 본답변 `maxOutputTokens` 512 → **2048** (thinking 토큰이 출력 한도를 먹어 빈 응답이 나오던 문제).
 *  - 연결 테스트 `maxOutputTokens` 80 → **256**.
 *  - 라우터는 `thinkingConfig.thinkingBudget = 0`, `maxOutputTokens = 8`.
 *  - temperature 0.3 → **1.0** (thinking 모델 권장값).
 */
object GeminiRequestBuilder {
    const val MAX_OUTPUT_TOKENS = 2048
    const val TEST_MAX_OUTPUT_TOKENS = 256
    const val ROUTER_MAX_OUTPUT_TOKENS = 8
    const val MAIN_TEMPERATURE = 1.0
    const val TEST_TEMPERATURE = 0.0
    const val ROUTER_TEMPERATURE = 0.0

    const val SYSTEM_PROMPT =
        "너는 스마트 안경 음성 비서 '자비스'다. " +
            "항상 한국어로, 귀로 들었을 때 바로 이해되도록 짧고 자연스럽게 2~3문장으로 답한다. " +
            "마크다운 기호(*, #, -, 표)와 이모지, URL 나열은 쓰지 않는다. " +
            "숫자와 단위는 읽기 쉽게 말로 풀어 쓴다. " +
            "확실하지 않으면 솔직하게 모른다고 말한다. " +
            "사진이 함께 오면 사진에서 실제로 보이는 것만 근거로 답한다."

    const val ROUTER_PROMPT_PREFIX =
        "You are a strict binary router for a smart-glasses AI assistant named Jarvis.\nUtterance: \""

    const val ROUTER_PROMPT_SUFFIX =
        "\"\nDoes this utterance ask a question, request information, or give a command intended for an AI assistant " +
            "(rather than casual ambient chatter, talking to another person, or filler)?\nReply with ONLY one word: YES or NO."

    const val TEST_PROMPT = "연결 테스트입니다. '연결 성공'이라고만 짧게 답하세요."

    fun routerPrompt(utterance: String): String = ROUTER_PROMPT_PREFIX + utterance + ROUTER_PROMPT_SUFFIX

    /** 본답변 요청. thinkingConfig는 넣지 않아 모델의 기본 thinking을 그대로 허용한다. */
    fun buildMainBody(
        userText: String,
        history: List<ChatTurn> = emptyList(),
        imageJpegBase64: String? = null,
        systemPrompt: String = SYSTEM_PROMPT,
        maxOutputTokens: Int = MAX_OUTPUT_TOKENS,
        temperature: Double = MAIN_TEMPERATURE,
    ): String {
        val root = JsonObject()

        // systemInstruction
        root.add("systemInstruction", JsonObject().apply {
            add("parts", JsonArray().apply { add(JsonObject().apply { addProperty("text", systemPrompt) }) })
        })

        // contents: 히스토리(최대 8턴) + 현재 질문(사진이 있으면 inlineData 파트를 먼저)
        val contents = JsonArray()
        for (turn in HistoryPolicy.trim(history)) {
            contents.add(JsonObject().apply {
                addProperty("role", if (turn.role == ChatTurn.MODEL) ChatTurn.MODEL else ChatTurn.USER)
                add("parts", JsonArray().apply { add(JsonObject().apply { addProperty("text", turn.text) }) })
            })
        }
        contents.add(JsonObject().apply {
            addProperty("role", ChatTurn.USER)
            add("parts", JsonArray().apply {
                if (!imageJpegBase64.isNullOrEmpty()) {
                    add(JsonObject().apply {
                        add("inlineData", JsonObject().apply {
                            addProperty("mimeType", "image/jpeg")
                            addProperty("data", imageJpegBase64)
                        })
                    })
                }
                add(JsonObject().apply { addProperty("text", userText) })
            })
        })
        root.add("contents", contents)

        // generationConfig
        root.add("generationConfig", JsonObject().apply {
            addProperty("temperature", temperature)
            addProperty("maxOutputTokens", maxOutputTokens)
        })
        return root.toString()
    }

    /** 호출어 없이 2단 판별용 라우터 요청: thinkingBudget=0, 최대 8토큰. */
    fun buildRouterBody(utterance: String): String {
        val root = JsonObject()
        val contents = JsonArray()
        contents.add(JsonObject().apply {
            addProperty("role", ChatTurn.USER)
            add("parts", JsonArray().apply { add(JsonObject().apply { addProperty("text", routerPrompt(utterance)) }) })
        })
        root.add("contents", contents)
        root.add("generationConfig", JsonObject().apply {
            addProperty("temperature", ROUTER_TEMPERATURE)
            addProperty("maxOutputTokens", ROUTER_MAX_OUTPUT_TOKENS)
            add("thinkingConfig", JsonObject().apply { addProperty("thinkingBudget", 0) })
        })
        return root.toString()
    }

    /** API 연결 테스트 요청: thinkingBudget=0, 최대 256토큰. */
    fun buildTestBody(): String {
        val root = JsonObject()
        val contents = JsonArray()
        contents.add(JsonObject().apply {
            addProperty("role", ChatTurn.USER)
            add("parts", JsonArray().apply { add(JsonObject().apply { addProperty("text", TEST_PROMPT) }) })
        })
        root.add("contents", contents)
        root.add("generationConfig", JsonObject().apply {
            addProperty("temperature", TEST_TEMPERATURE)
            addProperty("maxOutputTokens", TEST_MAX_OUTPUT_TOKENS)
            add("thinkingConfig", JsonObject().apply { addProperty("thinkingBudget", 0) })
        })
        return root.toString()
    }
}

/** 대화 히스토리 정책: 최근 8턴(질문 4 + 답변 4)만 유지한다. */
object HistoryPolicy {
    const val MAX_TURNS = 8

    fun trim(history: List<ChatTurn>): List<ChatTurn> {
        if (history.isEmpty()) return emptyList()
        val tail = history.takeLast(MAX_TURNS)
        // 첫 턴은 반드시 user 여야 한다(model으로 시작하면 잘라낸다).
        val firstUser = tail.indexOfFirst { it.role == ChatTurn.USER }
        return if (firstUser < 0) emptyList() else tail.drop(firstUser)
    }

    fun append(history: List<ChatTurn>, userText: String, modelText: String): List<ChatTurn> =
        trim(history + ChatTurn(ChatTurn.USER, userText) + ChatTurn(ChatTurn.MODEL, modelText))
}
