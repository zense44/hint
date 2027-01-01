package com.jinwoo.jarvispro.core

/**
 * 호출어 감지 → "네, 자비스 준비되었습니다." 응답 **다음에** 무엇을 할지 정하는 순수 정책
 * (JVM 단위 테스트 대상).
 *
 * - 호출어만 불렀다 ("자비스", "헤이 자비스") → 응답 재생 후 8초 듣기 창을 연다.
 * - 호출어 뒤에 질문이 붙었다 ("자비스 오늘 날씨 어때") → 응답 재생 후 그 질문을 바로 묻는다.
 * - 호출어 뒤에 명령이 붙었다 ("자비스 카메라", "헤이 자비스 수평계") → 응답 재생 후 명령을 실행한다.
 */
object WakeAckFlow {
    sealed interface Next {
        data object ListenWindow : Next
        data class Ask(val query: String) : Next
        data class Command(val command: VoiceCommand) : Next
    }

    /** 호출어를 뗀 나머지 말(또는 호출어 없는 발화)에 대한 다음 동작. */
    fun planAfterAck(followUpText: String?): Next {
        val text = followUpText?.trim().orEmpty()
        if (text.isEmpty()) return Next.ListenWindow
        val command = VoiceCommandRouter.route(text)
        return if (command != null) Next.Command(command) else Next.Ask(text)
    }

    /** 발화 전체에서 호출어를 찾아 다음 동작을 정한다. 호출어가 없으면 듣기 창(방어적 기본값). */
    fun plan(utterance: String?): Next {
        val match = WakeWordMatcher.match(utterance) ?: return Next.ListenWindow
        return planAfterAck(match.remainder)
    }
}
