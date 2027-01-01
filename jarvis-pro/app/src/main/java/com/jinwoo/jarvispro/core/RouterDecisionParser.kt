package com.jinwoo.jarvispro.core

/** 호출어 없이 주변 대화가 "나에게 하는 질문/명령"인지 라우터가 답한 결과. */
enum class RouterDecision { YES, NO, UNKNOWN }

/**
 * 라우터 응답 파싱 (순수 Kotlin · JVM 단위 테스트 대상).
 * 첫 단어만 본다: YES/예 ↔ NO/아니오, 그 밖에는 UNKNOWN(무시).
 */
object RouterDecisionParser {
    private val YES_TOKENS = setOf("YES", "Y", "예", "네", "맞아", "맞아요", "맞습니다")
    private val NO_TOKENS = setOf("NO", "N", "아니오", "아니요", "아니", "아니야", "아니에요", "아닙니다")

    fun parse(reply: String?): RouterDecision {
        val cleaned = reply?.trim()?.uppercase()?.trim('"', '\'', '.', '!', '?', ' ', '\n', '\r', '*')
        if (cleaned.isNullOrEmpty()) return RouterDecision.UNKNOWN
        val first = cleaned.split(Regex("[\\s,.:;!?]+")).firstOrNull()?.trim().orEmpty()
        if (first.isEmpty()) return RouterDecision.UNKNOWN
        return when (first) {
            in YES_TOKENS -> RouterDecision.YES
            in NO_TOKENS -> RouterDecision.NO
            else -> RouterDecision.UNKNOWN
        }
    }
}
