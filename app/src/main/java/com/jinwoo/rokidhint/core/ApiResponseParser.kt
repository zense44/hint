package com.jinwoo.rokidhint.core

/** Gemini 응답에서 뽑아낸 본문과 사용량. */
data class ParsedResponse(
    val text: String,
    val totalTokens: Int? = null,
    val promptTokens: Int? = null,
    val outputTokens: Int? = null,
    val finishReason: String? = null,
)

/**
 * Gemini 응답 JSON 파서.
 * Android `org.json` 대신 [MiniJson] 을 써서 로컬 JVM 단위 테스트에서 그대로 돈다.
 */
object ApiResponseParser {

    fun parseGemini(raw: String?): ParsedResponse? {
        if (raw.isNullOrBlank()) return null
        val root = MiniJson.parseOrNull(raw) as? Map<*, *> ?: return null
        val usage = root.jsonObject("usageMetadata")
        val promptTokens = (usage?.get("promptTokenCount") as? Number)?.toInt()
        val outTokens = (usage?.get("candidatesTokenCount") as? Number)?.toInt()
        val total = (usage?.get("totalTokenCount") as? Number)?.toInt()

        val candidates = root.jsonArray("candidates")
        val first = candidates?.firstOrNull() as? Map<*, *>
        if (first == null) {
            val blockReason = root.jsonObject("promptFeedback")?.jsonString("blockReason").orEmpty().ifBlank { null }
            return ParsedResponse(text = "", total, promptTokens, outTokens, blockReason)
        }
        val parts = first.jsonObject("content")?.jsonArray("parts").orEmpty()
        val text = buildString {
            for (part in parts) {
                val partText = (part as? Map<*, *>)?.jsonString("text")
                if (!partText.isNullOrEmpty()) append(partText)
            }
        }
        val finish = first.jsonString("finishReason").ifBlank { null }
        return ParsedResponse(
            text = text.trim(),
            totalTokens = total,
            promptTokens = promptTokens,
            outputTokens = outTokens,
            finishReason = finish,
        )
    }

    /** 오류 응답에서 한국어 안내에 곁들일 짧은 원인을 꺼낸다. (error.message 형태) */
    fun extractErrorMessage(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val root = MiniJson.parseOrNull(raw) as? Map<*, *> ?: return null
        val error = root.jsonObject("error") ?: return null
        val message = error.jsonString("message").trim()
        if (message.isNotEmpty()) return message
        return error.jsonString("status").trim().ifBlank { null }
    }

    /** 빈 응답의 finishReason 을 사람이 읽을 한국어로. */
    fun finishReasonLabel(reason: String?): String? {
        val r = reason?.trim().orEmpty()
        if (r.isEmpty()) return null
        return when (r.uppercase()) {
            "STOP" -> "정상 종료"
            "MAX_TOKENS" -> "출력 한도 도달"
            "SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "CONTENT_FILTER", "REFUSAL" ->
                "안전 필터 차단"
            else -> r
        }
    }
}
