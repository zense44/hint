package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun bareJarvisIsWakeOnly() {
        val match = WakeWordMatcher.match("자비스")
        assertNotNull(match)
        assertEquals("자비스", match!!.wakeWord)
        assertEquals("", match.remainder)
        assertTrue(WakeWordMatcher.isBareWake("자비스"))
    }

    @Test
    fun heyJarvisVariantsAreRecognized() {
        assertEquals("", WakeWordMatcher.match("헤이 자비스")!!.remainder)
        assertEquals("", WakeWordMatcher.match("헤이자비스")!!.remainder)
        assertEquals("", WakeWordMatcher.match("야 자비스")!!.remainder)
        assertEquals("", WakeWordMatcher.match("자비스야")!!.remainder)
        assertTrue(WakeWordMatcher.isBareWake("헤이 자비스!"))
        assertTrue(WakeWordMatcher.isBareWake("자비스야~"))
    }

    @Test
    fun questionAfterWakeIsReturnedAsRemainder() {
        assertEquals("오늘 날씨 어때?", WakeWordMatcher.match("자비스 오늘 날씨 어때?")!!.remainder)
        assertEquals("지금 몇 시야", WakeWordMatcher.match("헤이 자비스, 지금 몇 시야")!!.remainder)
        assertEquals("지금 몇 시야", WakeWordMatcher.match("야 자비스 지금 몇 시야")!!.remainder)
        assertEquals("라면 끓이는 법 알려줘", WakeWordMatcher.match("자비스야 라면 끓이는 법 알려줘")!!.remainder)
        assertFalse(WakeWordMatcher.isBareWake("자비스 오늘 날씨 어때?"))
    }

    @Test
    fun wakeWithSpaceBetweenSyllablesStillMatches() {
        val match = WakeWordMatcher.match("자 비스 오늘 뭐 해")
        assertNotNull(match)
        assertEquals("오늘 뭐 해", match!!.remainder)
    }

    @Test
    fun normalSpeechWithoutWakeReturnsNull() {
        assertNull(WakeWordMatcher.match("오늘 날씨 어때?"))
        assertNull(WakeWordMatcher.match("내일 자비스 만나기로 했어"))
        assertNull(WakeWordMatcher.match(""))
        assertNull(WakeWordMatcher.match("   "))
        assertNull(WakeWordMatcher.match(null))
    }

    @Test
    fun hasWakeWordChecksPresence() {
        assertTrue(WakeWordMatcher.hasWakeWord("자비스야 뭐해"))
        assertFalse(WakeWordMatcher.hasWakeWord("뭐해"))
    }

    @Test
    fun wakeAckTextIsTheRequestedPhrase() {
        assertEquals("네, 자비스 준비되었습니다.", VoicePrompts.WAKE_ACK)
        assertEquals(VoicePrompts.WAKE_ACK, WakeAckPolicy.TTS_FALLBACK_TEXT)
    }

    @Test
    fun wakeAckPolicyPrefersRecordedClipThenTtsFallback() {
        assertEquals(WakeAckSource.RECORDED_CLIP, WakeAckPolicy.choose(recordedClipPlayable = true))
        assertEquals(WakeAckSource.TTS_FALLBACK, WakeAckPolicy.choose(recordedClipPlayable = false))
        assertEquals("jarvis_ready", WakeAckPolicy.RAW_RESOURCE_NAME)
    }

    @Test
    fun wakeAckFlowPlansNextStepAfterAcknowledgment() {
        assertEquals(WakeAckFlow.Next.ListenWindow, WakeAckFlow.plan("자비스"))
        assertEquals(WakeAckFlow.Next.ListenWindow, WakeAckFlow.plan("헤이 자비스!"))
        assertEquals(WakeAckFlow.Next.Ask("오늘 날씨 어때?"), WakeAckFlow.plan("자비스 오늘 날씨 어때?"))
        assertEquals(WakeAckFlow.Next.Ask("지금 몇 시야"), WakeAckFlow.plan("헤이 자비스, 지금 몇 시야"))
        assertEquals(WakeAckFlow.Next.Command(VoiceCommand.VisualAsk(null)), WakeAckFlow.plan("자비스 카메라"))
        assertEquals(WakeAckFlow.Next.Command(VoiceCommand.LevelOn), WakeAckFlow.plan("헤이 자비스 수평계"))
        assertEquals(WakeAckFlow.Next.Command(VoiceCommand.StopListening), WakeAckFlow.plan("자비스 그만 듣기"))
        assertEquals(WakeAckFlow.Next.ListenWindow, WakeAckFlow.planAfterAck("   "))
    }

    @Test
    fun listeningHintIsKorean() {
        assertEquals("말씀하세요", VoicePrompts.LISTENING_HINT)
        assertTrue(VoicePrompts.HELP.contains("카메라"))
    }
}
