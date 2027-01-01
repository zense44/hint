package com.jinwoo.jarvispro.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Gemini 답변 파트에서 뽑아낸 결과. */
data class ParsedReply(
    val text: String,
    val finishReason: String?,
    val thoughtPartsSkipped: Int,
)

/** 왜 답을 만들지 못했는지 분류. 사용자 문구는 모두 한국어다. */
enum class ParseFailureKind {
    INVALID_JSON,
    BLOCKED_PROMPT,
    NO_CANDIDATE,
    SAFETY_BLOCKED,
    RECITATION_BLOCKED,
    MAX_TOKENS_EMPTY,
    EMPTY_RESPONSE,
}

sealed interface GeminiParseResult {
    data class Success(val reply: ParsedReply) : GeminiParseResult
    data class Failure(
        val kind: ParseFailureKind,
        val userMessage: String,
        val finishReason: String? = null,
        val blockReason: String? = null,
    ) : GeminiParseResult
}

/**
 * `generateContent` 응답 파서 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * v5.2 버그 수정:
 *  - `"thought": true` 파트를 완전히 버린다(혼잣말이 TTS로 낭독되는 문제).
 *  - `finishReason`/`promptFeedback.blockReason`을 확인해 차단·토큰 소진·빈 응답의
 *    실제 사유를 한국어로 알려준다.
 */
object GeminiResponseParser {

    fun parse(json: String?): GeminiParseResult {
        if (json.isNullOrBlank()) {
            return GeminiParseResult.Failure(ParseFailureKind.INVALID_JSON, "응답이 비어 있습니다.")
        }
        val root: JsonObject = try {
            JsonParser.parseString(json).asJsonObject
        } catch (e: Exception) {
            return GeminiParseResult.Failure(ParseFailureKind.INVALID_JSON, "응답을 해석하지 못했습니다.")
        }

        // 1) 요청 자체가 차단된 경우 (promptFeedback.blockReason)
        val blockReason = root.obj("promptFeedback")?.str("blockReason")
        if (!blockReason.isNullOrBlank()) {
            return GeminiParseResult.Failure(
                kind = ParseFailureKind.BLOCKED_PROMPT,
                userMessage = "요청이 안전 정책으로 차단되었습니다. (사유: $blockReason)",
                blockReason = blockReason,
            )
        }

        // 2) 후보(candidates)
        val candidates = root.getAsJsonArrayOrNull("candidates")
        if (candidates == null || candidates.size() == 0) {
            return GeminiParseResult.Failure(
                ParseFailureKind.NO_CANDIDATE,
                "응답 후보가 없습니다. 잠시 뒤 다시 시도해 주세요.",
            )
        }
        val candidate = try {
            candidates[0].asJsonObject
        } catch (e: Exception) {
            return GeminiParseResult.Failure(ParseFailureKind.NO_CANDIDATE, "응답 후보를 읽지 못했습니다.")
        }
        val finishReason = candidate.str("finishReason")

        // 3) 파트: thought == true 는 버리고 text만 이어 붙인다.
        val parts = candidate.obj("content")?.getAsJsonArrayOrNull("parts")
        val builder = StringBuilder()
        var thoughtSkipped = 0
        if (parts != null) {
            for (element in parts) {
                val part = try {
                    element.asJsonObject
                } catch (e: Exception) {
                    continue
                }
                val isThought = part.get("thought")?.let { !it.isJsonNull && it.asJsonPrimitive.isBoolean && it.asBoolean } ?: false
                if (isThought) {
                    thoughtSkipped++
                    continue
                }
                val text = part.str("text") ?: continue
                builder.append(text)
            }
        }
        val answer = builder.toString().trim()

        if (answer.isEmpty()) {
            if (thoughtSkipped > 0 && (finishReason.isNullOrEmpty() || finishReason == "STOP")) {
                return GeminiParseResult.Failure(
                    ParseFailureKind.EMPTY_RESPONSE,
                    "생각 과정만 있고 답변이 비어 있습니다. 다시 시도해 주세요.",
                    finishReason = finishReason,
                )
            }
            return when (finishReason) {
                "SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII" -> GeminiParseResult.Failure(
                    ParseFailureKind.SAFETY_BLOCKED,
                    "안전 정책으로 답변이 차단되었습니다. (사유: $finishReason)",
                    finishReason = finishReason,
                )
                "RECITATION" -> GeminiParseResult.Failure(
                    ParseFailureKind.RECITATION_BLOCKED,
                    "저작권 보호 내용으로 답변이 차단되었습니다. (사유: $finishReason)",
                    finishReason = finishReason,
                )
                "MAX_TOKENS" -> GeminiParseResult.Failure(
                    ParseFailureKind.MAX_TOKENS_EMPTY,
                    "토큰 한도에 걸려 답변이 비어 있습니다. 질문을 짧게 하거나 모델을 바꿔 주세요.",
                    finishReason = finishReason,
                )
                null, "" -> GeminiParseResult.Failure(
                    ParseFailureKind.EMPTY_RESPONSE,
                    "빈 응답을 받았습니다. 다시 시도해 주세요.",
                    finishReason = finishReason,
                )
                else -> GeminiParseResult.Failure(
                    ParseFailureKind.EMPTY_RESPONSE,
                    "빈 응답을 받았습니다. (finishReason: $finishReason)",
                    finishReason = finishReason,
                )
            }
        }

        return GeminiParseResult.Success(
            ParsedReply(text = answer, finishReason = finishReason, thoughtPartsSkipped = thoughtSkipped),
        )
    }

    private fun JsonObject.obj(name: String): JsonObject? = try {
        get(name)?.takeIf { it.isJsonObject }?.asJsonObject
    } catch (e: Exception) {
        null
    }

    private fun JsonObject.str(name: String): String? = try {
        val e = get(name)
        if (e == null || e.isJsonNull) null else e.asString
    } catch (e: Exception) {
        null
    }

    private fun JsonObject.getAsJsonArrayOrNull(name: String) = try {
        get(name)?.takeIf { it.isJsonArray }?.asJsonArray
    } catch (e: Exception) {
        null
    }
}
