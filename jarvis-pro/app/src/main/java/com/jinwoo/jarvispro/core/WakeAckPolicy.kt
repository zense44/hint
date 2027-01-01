package com.jinwoo.jarvispro.core

/** 호출어 응답을 무엇으로 들려줄지. */
enum class WakeAckSource { RECORDED_CLIP, TTS_FALLBACK }

/**
 * 호출어 응답 정책 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * 진우님이 고른 음성 파일("네! 자비스 준비되었습니다!", res/raw/jarvis_ready.mp3)을
 * 기본으로 재생하고, 재생에 실패하면 TTS "네, 자비스 준비되었습니다."로 폴백한다.
 */
object WakeAckPolicy {
    const val RAW_RESOURCE_NAME = "jarvis_ready"
    const val TTS_FALLBACK_TEXT = VoicePrompts.WAKE_ACK

    fun choose(recordedClipPlayable: Boolean): WakeAckSource =
        if (recordedClipPlayable) WakeAckSource.RECORDED_CLIP else WakeAckSource.TTS_FALLBACK
}
