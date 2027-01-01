package com.jinwoo.jarvispro.net

import com.jinwoo.jarvispro.core.ChatTurn
import com.jinwoo.jarvispro.core.GeminiModels
import com.jinwoo.jarvispro.core.GeminiParseResult
import com.jinwoo.jarvispro.core.GeminiRequestBuilder
import com.jinwoo.jarvispro.core.GeminiResponseParser
import com.jinwoo.jarvispro.core.ParsedReply
import com.jinwoo.jarvispro.core.RouterDecision
import com.jinwoo.jarvispro.core.RouterDecisionParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

enum class GeminiFailureKind {
    MISSING_KEY, INVALID_MODEL, AUTH, RATE_LIMITED, SERVER, MODEL_NOT_FOUND, BAD_REQUEST,
    NETWORK, TIMEOUT, BLOCKED, EMPTY, UNKNOWN,
}

sealed interface GeminiOutcome {
    data class Success(
        val text: String,
        val modelUsed: String,
        val fallbackUsed: Boolean,
        val elapsedMs: Long,
        val finishReason: String?,
    ) : GeminiOutcome

    data class Failure(
        val kind: GeminiFailureKind,
        val userMessage: String,
        val httpCode: Int? = null,
    ) : GeminiOutcome
}

sealed interface TestOutcome {
    data class Ok(val message: String, val modelUsed: String, val elapsedMs: Long, val reply: String) : TestOutcome
    data class Failed(val message: String) : TestOutcome
}

private sealed interface CallOutcome {
    data class Ok(val reply: ParsedReply) : CallOutcome
    data class Err(val kind: GeminiFailureKind, val message: String, val httpCode: Int? = null) : CallOutcome
}

/**
 * Gemini REST 클라이언트.
 *
 * - 엔드포인트: https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent
 * - 키는 `x-goog-api-key` 헤더로만 보낸다(URL 쿼리 금지, 하드코딩 키 없음).
 * - v5.2 버그 수정: 401/403 즉시 중단, 404/400(모델 미지원)만 폴백 모델로 넘어가고,
 *   429/5xx는 같은 모델을 짧게 한 번 재시도한 뒤 폴백 1회만 시도한다. 지연·타임아웃 최소화.
 */
class GeminiClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val routerHttp: OkHttpClient = http.newBuilder()
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    /** 본답변: 히스토리(최대 8턴)와 선택적 사진(원본 JPEG base64)을 보내고 답을 받는다. */
    suspend fun ask(
        apiKey: String?,
        preferredModel: String,
        userText: String,
        history: List<ChatTurn>,
        imageJpegBase64: String? = null,
    ): GeminiOutcome = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        if (key.isEmpty()) {
            return@withContext GeminiOutcome.Failure(
                GeminiFailureKind.MISSING_KEY,
                "Gemini API 키가 설정되지 않았습니다. 휴대폰의 자비스 앱 설정에서 입력해 주세요.",
            )
        }
        val primary = GeminiModels.orDefault(preferredModel)
        val chain = listOf(primary, GeminiModels.FALLBACK_MODEL).distinct()
        val start = System.currentTimeMillis()
        val body = GeminiRequestBuilder.buildMainBody(
            userText = userText,
            history = history,
            imageJpegBase64 = imageJpegBase64,
        )
        var lastFailure: GeminiOutcome.Failure? = null

        for ((index, model) in chain.withIndex()) {
            var retried = false
            while (true) {
                when (val out = execute(http, key, model, body)) {
                    is CallOutcome.Ok -> return@withContext GeminiOutcome.Success(
                        text = out.reply.text,
                        modelUsed = model,
                        fallbackUsed = index > 0,
                        elapsedMs = System.currentTimeMillis() - start,
                        finishReason = out.reply.finishReason,
                    )
                    is CallOutcome.Err -> {
                        val failure = GeminiOutcome.Failure(out.kind, out.message, out.httpCode)
                        lastFailure = failure
                        when (out.kind) {
                            GeminiFailureKind.AUTH,
                            GeminiFailureKind.MISSING_KEY,
                            GeminiFailureKind.TIMEOUT,
                            GeminiFailureKind.NETWORK,
                            GeminiFailureKind.BLOCKED,
                            GeminiFailureKind.EMPTY,
                            GeminiFailureKind.INVALID_MODEL,
                            GeminiFailureKind.UNKNOWN,
                            -> return@withContext failure

                            GeminiFailureKind.RATE_LIMITED, GeminiFailureKind.SERVER -> {
                                if (!retried) {
                                    retried = true
                                    delay(if (out.kind == GeminiFailureKind.RATE_LIMITED) 1500L else 700L)
                                    continue // 같은 모델 한 번만 재시도
                                }
                                break // 재시도도 실패 → 다음 폴백 모델로
                            }

                            GeminiFailureKind.MODEL_NOT_FOUND, GeminiFailureKind.BAD_REQUEST -> break // 폴백 모델로
                        }
                    }
                }
            }
        }
        lastFailure ?: GeminiOutcome.Failure(GeminiFailureKind.UNKNOWN, "Gemini 응답을 받지 못했습니다.")
    }

    /** 설정 화면의 "API 연결 테스트": 최대 256토큰, thinkingBudget 0. */
    suspend fun testConnection(apiKey: String?, model: String): TestOutcome = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        if (key.isEmpty()) return@withContext TestOutcome.Failed("Gemini API 키가 비어 있습니다. 먼저 키를 저장해 주세요.")
        val m = GeminiModels.orDefault(model)
        val start = System.currentTimeMillis()
        val out = execute(http, key, m, GeminiRequestBuilder.buildTestBody())
        val elapsed = System.currentTimeMillis() - start
        when (out) {
            is CallOutcome.Ok -> TestOutcome.Ok(
                message = "연결 성공 · 모델 $m · ${"%.1f".format(elapsed / 1000.0)}초 · 응답: ${out.reply.text.take(40)}",
                modelUsed = m,
                elapsedMs = elapsed,
                reply = out.reply.text,
            )
            is CallOutcome.Err -> TestOutcome.Failed(out.message)
        }
    }

    /**
     * 호출어 없이 2단 판별: 짧은 라우터 모델(gemini-3.5-flash-lite, thinkingBudget 0, 8토큰)에게
     * "나에게 하는 질문/명령인가?"를 YES/NO로 묻는다. YES=true, NO=false, 판정 불가=null.
     */
    suspend fun classifyShouldRespond(apiKey: String?, utterance: String): Boolean? = withContext(Dispatchers.IO) {
        val key = apiKey?.trim().orEmpty()
        if (key.isEmpty()) return@withContext null
        val out = execute(routerHttp, key, GeminiModels.ROUTER_MODEL, GeminiRequestBuilder.buildRouterBody(utterance))
        when (out) {
            is CallOutcome.Ok -> when (RouterDecisionParser.parse(out.reply.text)) {
                RouterDecision.YES -> true
                RouterDecision.NO -> false
                RouterDecision.UNKNOWN -> null
            }
            is CallOutcome.Err -> null
        }
    }

    private fun execute(client: OkHttpClient, apiKey: String, model: String, body: String): CallOutcome {
        if (!GeminiModels.isValid(model)) {
            return CallOutcome.Err(GeminiFailureKind.INVALID_MODEL, "모델 이름이 올바르지 않습니다. 설정에서 모델을 다시 선택해 주세요.")
        }
        val request = try {
            Request.Builder()
                .url(GeminiModels.endpoint(model))
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json; charset=utf-8")
                .post(body.toRequestBody(jsonMediaType))
                .build()
        } catch (e: Exception) {
            return CallOutcome.Err(GeminiFailureKind.INVALID_MODEL, "요청 주소를 만들지 못했습니다. 모델 이름을 확인해 주세요.")
        }
        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    when (val parsed = GeminiResponseParser.parse(text)) {
                        is GeminiParseResult.Success -> CallOutcome.Ok(parsed.reply)
                        is GeminiParseResult.Failure -> CallOutcome.Err(
                            kind = when (parsed.kind) {
                                com.jinwoo.jarvispro.core.ParseFailureKind.BLOCKED_PROMPT,
                                com.jinwoo.jarvispro.core.ParseFailureKind.SAFETY_BLOCKED,
                                com.jinwoo.jarvispro.core.ParseFailureKind.RECITATION_BLOCKED,
                                -> GeminiFailureKind.BLOCKED
                                else -> GeminiFailureKind.EMPTY
                            },
                            message = parsed.userMessage,
                        )
                    }
                } else {
                    classifyHttp(response.code, text)
                }
            }
        } catch (e: SocketTimeoutException) {
            CallOutcome.Err(GeminiFailureKind.TIMEOUT, "응답 시간이 초과됐습니다. 네트워크를 확인하거나 다시 시도해 주세요.")
        } catch (e: IOException) {
            CallOutcome.Err(GeminiFailureKind.NETWORK, "네트워크에 연결하지 못했습니다. 인터넷 연결을 확인해 주세요.")
        } catch (e: Exception) {
            CallOutcome.Err(GeminiFailureKind.UNKNOWN, "요청을 보내지 못했습니다: ${e.message ?: "알 수 없는 오류"}")
        }
    }

    private fun classifyHttp(code: Int, body: String): CallOutcome.Err {
        return when {
            code == 400 && (body.contains("API key not valid", true) || body.contains("API_KEY_INVALID", true)) ->
                CallOutcome.Err(GeminiFailureKind.AUTH, "API 키가 유효하지 않습니다(HTTP $code). 설정에서 키를 다시 확인해 주세요.", code)
            code == 400 ->
                CallOutcome.Err(GeminiFailureKind.BAD_REQUEST, "요청이 거부되었습니다(HTTP 400). 모델 이름이나 사진 크기를 확인해 주세요.", code)
            code == 401 || code == 403 ->
                CallOutcome.Err(GeminiFailureKind.AUTH, "API 키가 유효하지 않습니다(HTTP $code). 설정에서 키를 다시 확인해 주세요.", code)
            code == 404 ->
                CallOutcome.Err(GeminiFailureKind.MODEL_NOT_FOUND, "모델을 찾을 수 없습니다(HTTP 404). 설정에서 모델 이름을 확인해 주세요.", code)
            code == 429 ->
                CallOutcome.Err(GeminiFailureKind.RATE_LIMITED, "요청이 너무 많습니다(HTTP 429). 잠시 뒤 다시 시도해 주세요.", code)
            code in 500..599 ->
                CallOutcome.Err(GeminiFailureKind.SERVER, "Gemini 서버 오류(HTTP $code). 잠시 뒤 다시 시도해 주세요.", code)
            else ->
                CallOutcome.Err(GeminiFailureKind.UNKNOWN, "Gemini 오류(HTTP $code). 잠시 뒤 다시 시도해 주세요.", code)
        }
    }
}
