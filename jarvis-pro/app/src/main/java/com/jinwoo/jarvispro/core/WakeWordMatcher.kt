package com.jinwoo.jarvispro.core

/** 호출어가 잡힌 결과: 어떤 호출어였고 그 뒤에 남은 말이 무엇인지. */
data class WakeMatch(
    val wakeWord: String,
    val remainder: String,
)

/**
 * 호출어 판별 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * "자비스", "자비스야", "헤이 자비스", "야 자비스" 같은 변형을 인식한다.
 * 발음 사이에 공백이 끼어도("자 비스") 호출어로 본다.
 */
object WakeWordMatcher {
    // 긴 변형부터 검사해야 "자비스야"가 "자비스" + "야"로 쪼개지지 않는다.
    private val VARIANTS = listOf(
        "헤이 자비스",
        "헤이자비스",
        "야 자비스",
        "자비스야",
        "자비스",
    )

    private val PATTERNS: List<Pair<String, Regex>> = VARIANTS.map { variant ->
        val compact = variant.replace(" ", "")
        val body = compact.toCharArray().joinToString("\\s*")
        // 단어 시작에서만, 뒤에 한글이 바로 붙지 않을 때(자비스가→호출어 아님? "자비스가"는 "자비스"+"가"라 가능)
        variant to Regex("^\\s*" + body + "(?=\\s|[,.!?~·'\"”’]|$)", RegexOption.IGNORE_CASE)
    }

    fun match(utterance: String?): WakeMatch? {
        val text = utterance?.trim().orEmpty()
        if (text.isEmpty()) return null
        for ((variant, regex) in PATTERNS) {
            val m = regex.find(text) ?: continue
            val rest = text.substring(m.range.last + 1).trim().trimStart(',', '.', '!', '?', '~', '·').trim()
            return WakeMatch(variant, rest)
        }
        return null
    }

    fun hasWakeWord(utterance: String?): Boolean = match(utterance) != null

    /** 호출어만 말하고 끝난 게 맞는가 (뒤에 질문이 없음). */
    fun isBareWake(utterance: String?): Boolean = match(utterance)?.remainder.isNullOrEmpty()
}
