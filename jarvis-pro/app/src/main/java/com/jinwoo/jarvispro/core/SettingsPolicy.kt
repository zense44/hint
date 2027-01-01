package com.jinwoo.jarvispro.core

/** API 키 입력칸에 넣은 값을 어떻게 처리할지. */
sealed interface ApiKeyAction {
    /** 빈칸 → 기존 키를 그대로 유지한다(v5.2의 좋은 동작 유지). */
    data object KeepExisting : ApiKeyAction
    data class Save(val key: String) : ApiKeyAction
    data class Reject(val reason: String) : ApiKeyAction
}

/** 설정값 처리 순수 규칙 (JVM 단위 테스트 대상). */
object SettingsPolicy {
    const val MAX_KEY_LENGTH = 200

    fun resolveApiKeyInput(existingKey: String?, rawInput: String?): ApiKeyAction {
        val input = rawInput?.trim().orEmpty()
        if (input.isEmpty()) return ApiKeyAction.KeepExisting
        if (input.length > MAX_KEY_LENGTH) return ApiKeyAction.Reject("API 키가 너무 깁니다. 다시 확인해 주세요.")
        if (input.any { it.isWhitespace() }) return ApiKeyAction.Reject("API 키에 공백이 있습니다. 다시 확인해 주세요.")
        return ApiKeyAction.Save(input)
    }

    /** "••••1234" — 키 원문은 화면에 다시 보여주지 않는다. */
    fun maskKey(key: String?): String {
        val k = key?.trim().orEmpty()
        if (k.isEmpty()) return "없음"
        return if (k.length <= 4) "••••" else "••••" + k.takeLast(4)
    }

    fun looksLikeGoogleApiKey(key: String): Boolean = key.startsWith("AIza")

    fun formatMegabytes(bytes: Long): String = "%.2fMB".format(bytes / (1024.0 * 1024.0))
}
