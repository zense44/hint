package com.jinwoo.rokidhint.api

import com.jinwoo.rokidhint.core.ApiErrors
import com.jinwoo.rokidhint.core.ApiPayloads
import com.jinwoo.rokidhint.core.ApiResponseParser
import com.jinwoo.rokidhint.core.ChatTurn
import com.jinwoo.rokidhint.core.HudSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import kotlin.math.max

/** Gemini 호출 결과. 실패해도 예외 대신 이 값으로 돌려준다. */
data class GeminiResult(
    val ok: Boolean,
    val text: String = "",
    val latencyMs: Long = 0L,
    val totalTokens: Int? = null,
    val finishReason: String? = null,
    val httpCode: Int? = null,
    val errorMessage: String? = null,
    val keyMissing: Boolean = false,
) {
    val charCount: Int get() = text.length
}

/**
 * Gemini REST 클라이언트 (generateContent).
 * - 키가 없으면 네트워크를 타지 않고 keyMissing 결과를 돌려준다.
 * - 실패하면 [ApiErrors] 의 한국어 안내 문장을 errorMessage 에 담는다. 키는 절대 문장에 넣지 않는다.
 */
class GeminiClient(private val client: OkHttpClient = defaultClient()) {

    suspend fun send(
        model: String,
        apiKey: String,
        turns: List<ChatTurn>,
        systemPrompt: String? = null,
        maxOutputTokens: Int = ApiPayloads.DEFAULT_MAX_OUTPUT_TOKENS,
        temperature: Double = ApiPayloads.DEFAULT_TEMPERATURE,
        jsonMode: Boolean = true,
    ): GeminiResult = withContext(Dispatchers.IO) {
        val cleanModel = model.trim().ifBlank { HudSpec.DEFAULT_MODEL }
        val key = apiKey.trim()
        if (key.isBlank()) {
            return@withContext GeminiResult(
                ok = false,
                keyMissing = true,
                errorMessage = "Gemini API 키가 등록되지 않았어요. 설정 탭에서 키를 입력하거나 샘플 대화 시뮬레이션을 사용해 주세요.",
            )
        }
        if (turns.none { it.text.isNotBlank() }) {
            return@withContext GeminiResult(ok = false, errorMessage = "보낼 내용이 비어 있어요.")
        }
        val started = System.nanoTime()
        try {
            val body = ApiPayloads.geminiBody(
                turns = turns,
                systemPrompt = systemPrompt,
                maxOutputTokens = maxOutputTokens,
                temperature = temperature,
                jsonMode = jsonMode,
            )
            val request = Request.Builder()
                .url("$GEMINI_BASE/models/$cleanModel:generateContent")
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", key)
                .post(body.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(request).execute().use { response ->
                val latency = elapsedMs(started)
                val raw = runCatching { response.body?.string() }.getOrNull().orEmpty()
                if (!response.isSuccessful) {
                    GeminiResult(
                        ok = false,
                        latencyMs = latency,
                        httpCode = response.code,
                        errorMessage = ApiErrors.message(response.code, raw),
                    )
                } else {
                    val parsed = ApiResponseParser.parseGemini(raw)
                    val text = parsed?.text.orEmpty()
                    if (text.isBlank()) {
                        val reason = ApiResponseParser.finishReasonLabel(parsed?.finishReason)
                        GeminiResult(
                            ok = false,
                            latencyMs = latency,
                            totalTokens = parsed?.totalTokens,
                            finishReason = parsed?.finishReason,
                            httpCode = response.code,
                            errorMessage = if (reason != null) {
                                "Gemini가 빈 응답을 돌려줬어요 ($reason)."
                            } else {
                                "Gemini 응답을 읽지 못했어요."
                            },
                        )
                    } else {
                        GeminiResult(
                            ok = true,
                            text = text,
                            latencyMs = latency,
                            totalTokens = parsed?.totalTokens,
                            finishReason = parsed?.finishReason,
                            httpCode = response.code,
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            GeminiResult(
                ok = false,
                latencyMs = elapsedMs(started),
                errorMessage = ApiErrors.message(
                    httpCode = null,
                    rawBody = null,
                    networkDetail = t.message ?: t.javaClass.simpleName,
                ),
            )
        }
    }

    /** 설정 탭의 '연결 테스트' — 아주 짧은 요청 한 번으로 키·모델·네트워크를 함께 확인한다. */
    suspend fun testConnection(model: String, apiKey: String): GeminiResult =
        send(
            model = model,
            apiKey = apiKey,
            turns = listOf(ChatTurn.user(ApiPayloads.TEST_PROMPT)),
            systemPrompt = null,
            maxOutputTokens = ApiPayloads.TEST_MAX_OUTPUT_TOKENS,
            temperature = 0.0,
            jsonMode = false,
        )

    /** 실시간 힌트 요청. maxOutputTokens 는 JSON 잘림을 막기 위해 1024 이상. */
    suspend fun liveCues(
        model: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
    ): GeminiResult = send(
        model = model,
        apiKey = apiKey,
        turns = listOf(ChatTurn.user(userPrompt)),
        systemPrompt = systemPrompt,
        maxOutputTokens = HudSpec.MAX_OUTPUT_TOKENS.coerceAtLeast(1024),
        temperature = 0.55,
        jsonMode = true,
    )

    /** 대화 종료 리캡 요청. */
    suspend fun recap(
        model: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
    ): GeminiResult = send(
        model = model,
        apiKey = apiKey,
        turns = listOf(ChatTurn.user(userPrompt)),
        systemPrompt = systemPrompt,
        maxOutputTokens = HudSpec.MAX_OUTPUT_TOKENS.coerceAtLeast(1024),
        temperature = 0.3,
        jsonMode = true,
    )

    private fun elapsedMs(startedNanos: Long): Long = max(0L, (System.nanoTime() - startedNanos) / 1_000_000L)

    companion object {
        private const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
