package com.jinwoo.jarvispro.core

/** Gemini 모델 선택 목록의 한 항목. */
data class ModelChoice(
    val id: String,
    val label: String,
    val description: String,
)

/** 모델 이름 입력 검증 결과. */
sealed interface ModelValidation {
    data class Valid(val model: String) : ModelValidation
    data object Blank : ModelValidation
    data class Invalid(val message: String) : ModelValidation
}

/**
 * Gemini REST 엔드포인트와 모델명 정책 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * v5.2 버그: 커스텀 모델 입력을 trim만 하고 URL 경로에 그대로 넣어 `/`·`?`·공백으로
 * 경로 인젝션이 가능했다. v6.0은 `[A-Za-z0-9._-]`만 허용하고 실패 시 저장/요청하지 않는다.
 */
object GeminiModels {
    const val DEFAULT_MODEL = "gemini-2.5-flash"
    const val ROUTER_MODEL = "gemini-2.5-flash-lite"
    const val FALLBACK_MODEL = "gemini-2.5-flash-lite"

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/"

    /** 경로에 들어가는 모델명은 영문/숫자/`.`/`_`/`-` 1~128자만 허용한다. */
    val VALID_MODEL: Regex = Regex("^[A-Za-z0-9._-]{1,128}$")

    val CHOICES: List<ModelChoice> = listOf(
        ModelChoice("gemini-2.5-flash", "Gemini 2.5 Flash", "기본 추천 · 빠르고 균형 잡힘"),
        ModelChoice("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite", "가장 빠름 · 짧은 질문에 적합"),
        ModelChoice("gemini-2.5-pro", "Gemini 2.5 Pro", "고성능 · 어려운 질문·긴 추론"),
    )

    fun isValid(model: String?): Boolean = model != null && VALID_MODEL.matches(model)

    fun normalize(model: String?): String? = model?.trim()?.takeIf { isValid(it) }

    fun orDefault(model: String?): String = normalize(model) ?: DEFAULT_MODEL

    /** 직접 입력칸 검증: 비면 "기본 모델 사용", 형식이 틀리면 이유를 돌려준다. */
    fun validateInput(raw: String?): ModelValidation {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ModelValidation.Blank
        if (trimmed.length > 128) {
            return ModelValidation.Invalid("모델 이름은 128자 이하여야 합니다.")
        }
        if (!VALID_MODEL.matches(trimmed)) {
            return ModelValidation.Invalid("모델 이름에는 영문·숫자·. _ - 만 쓸 수 있습니다.")
        }
        return ModelValidation.Valid(trimmed)
    }

    fun endpoint(model: String): String {
        require(isValid(model)) { "잘못된 모델 이름: $model" }
        return "$BASE_URL$model:generateContent"
    }
}
