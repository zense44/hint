package com.jinwoo.rokidhint.core

/** Gemini 대화 한 줄. */
data class ChatTurn(
    val role: String,
    val text: String,
) {
    val isUser: Boolean get() = role == ROLE_USER

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"

        fun user(text: String) = ChatTurn(ROLE_USER, text)
        fun model(text: String) = ChatTurn(ROLE_MODEL, text)
    }
}

/**
 * Gemini REST 요청 본문 빌더 (순수 Kotlin, 단위 테스트 대상).
 * POST /v1beta/models/{model}:generateContent
 */
object ApiPayloads {
    const val DEFAULT_MAX_OUTPUT_TOKENS = HudSpec.MAX_OUTPUT_TOKENS
    const val TEST_MAX_OUTPUT_TOKENS = HudSpec.TEST_MAX_OUTPUT_TOKENS
    const val DEFAULT_TEMPERATURE = 0.6
    const val TEST_PROMPT = "연결 테스트입니다. '연결됨'이라고만 짧게 답하세요."

    fun normalizeTurns(turns: List<ChatTurn>): List<ChatTurn> {
        val out = ArrayList<ChatTurn>()
        for (turn in turns) {
            if (turn.text.isBlank()) continue
            val role = if (turn.isUser) ChatTurn.ROLE_USER else ChatTurn.ROLE_MODEL
            val last = out.lastOrNull()
            if (last != null && last.role == role) {
                out[out.size - 1] = ChatTurn(role, last.text + "\n\n" + turn.text)
            } else {
                out.add(ChatTurn(role, turn.text))
            }
        }
        return out
    }

    fun geminiBody(
        turns: List<ChatTurn>,
        systemPrompt: String? = null,
        maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
        temperature: Double = DEFAULT_TEMPERATURE,
        jsonMode: Boolean = true,
    ): String {
        val contents = normalizeTurns(turns).map { turn ->
            linkedMapOf<String, Any?>(
                "role" to if (turn.isUser) "user" else "model",
                "parts" to listOf(mapOf("text" to turn.text)),
            )
        }
        val root = linkedMapOf<String, Any?>()
        root["contents"] = contents
        val sys = systemPrompt?.trim().orEmpty()
        if (sys.isNotEmpty()) {
            root["systemInstruction"] = linkedMapOf<String, Any?>(
                "parts" to listOf(mapOf("text" to sys)),
            )
        }
        // JSON 잘림을 막기 위해 최소 1024 토큰을 보장한다.
        val tokens = maxOutputTokens.coerceAtLeast(1024)
        val generationConfig = linkedMapOf<String, Any?>(
            "temperature" to temperature.coerceIn(0.0, 1.0),
            "maxOutputTokens" to tokens,
        )
        // 실시간 힌트·리캡은 JSON 응답을 강제해 파싱 실패를 줄인다.
        if (jsonMode) generationConfig["responseMimeType"] = "application/json"
        root["generationConfig"] = generationConfig
        return MiniJson.stringify(root)
    }
}
