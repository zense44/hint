package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandRouterTest {

    @Test
    fun cameraCommands() {
        assertEquals(VoiceCommand.VisualAsk(null), VoiceCommandRouter.route("카메라"))
        assertEquals(VoiceCommand.VisualAsk(null), VoiceCommandRouter.route("사진 찍어"))
        assertEquals(VoiceCommand.VisualAsk(null), VoiceCommandRouter.route("이거 뭐야?"))
        assertEquals(VoiceCommand.VisualAsk(null), VoiceCommandRouter.route("뭐가 보여"))
        assertEquals(VoiceCommand.VisualAsk("이게 뭐야"), VoiceCommandRouter.route("카메라 이게 뭐야"))
        assertEquals(VoiceCommand.VisualAsk("뭐가 문제야"), VoiceCommandRouter.route("사진 찍고 뭐가 문제야"))
        assertEquals(VoiceCommand.CameraOff, VoiceCommandRouter.route("카메라 꺼"))
        assertEquals(VoiceCommand.CameraOff, VoiceCommandRouter.route("카메라 꺼줘"))
    }

    @Test
    fun levelCommands() {
        assertEquals(VoiceCommand.LevelOn, VoiceCommandRouter.route("수평계"))
        assertEquals(VoiceCommand.LevelOn, VoiceCommandRouter.route("수평계 켜"))
        assertEquals(VoiceCommand.LevelOn, VoiceCommandRouter.route("수평계 보여줘"))
        assertEquals(VoiceCommand.LevelOff, VoiceCommandRouter.route("수평계 꺼"))
        assertEquals(VoiceCommand.LevelZero, VoiceCommandRouter.route("수평계 영점"))
        assertEquals(VoiceCommand.LevelZero, VoiceCommandRouter.route("영점"))
        assertEquals(VoiceCommand.LevelZero, VoiceCommandRouter.route("영점 조정"))
    }

    @Test
    fun audioOnlyAndScreenCommands() {
        assertEquals(VoiceCommand.AudioOnlyOn, VoiceCommandRouter.route("오디오 전용 모드"))
        assertEquals(VoiceCommand.AudioOnlyOn, VoiceCommandRouter.route("절전 모드"))
        assertEquals(VoiceCommand.AudioOnlyOn, VoiceCommandRouter.route("화면 꺼"))
        assertEquals(VoiceCommand.AudioOnlyOn, VoiceCommandRouter.route("화면 꺼줘"))
        assertEquals(VoiceCommand.AudioOnlyOff, VoiceCommandRouter.route("화면 켜"))
        assertEquals(VoiceCommand.AudioOnlyOff, VoiceCommandRouter.route("화면 켜줘"))
        assertEquals(VoiceCommand.AudioOnlyOff, VoiceCommandRouter.route("절전 모드 꺼"))
    }

    @Test
    fun pendingAlertsCommands() {
        assertEquals(VoiceCommand.PendingAlerts, VoiceCommandRouter.route("밀린 알림 확인"))
        assertEquals(VoiceCommand.PendingAlerts, VoiceCommandRouter.route("밀린 알림"))
        assertEquals(VoiceCommand.PendingAlerts, VoiceCommandRouter.route("아까 뭐랬어"))
    }

    @Test
    fun stopExitHelp() {
        assertEquals(VoiceCommand.StopListening, VoiceCommandRouter.route("그만 듣기"))
        assertEquals(VoiceCommand.StopListening, VoiceCommandRouter.route("그만"))
        assertEquals(VoiceCommand.StopListening, VoiceCommandRouter.route("조용히 해"))
        assertEquals(VoiceCommand.Exit, VoiceCommandRouter.route("종료"))
        assertEquals(VoiceCommand.Exit, VoiceCommandRouter.route("자비스 종료"))
        assertEquals(VoiceCommand.Exit, VoiceCommandRouter.route("끝내줘"))
        assertEquals(VoiceCommand.Help, VoiceCommandRouter.route("도움말"))
        assertEquals(VoiceCommand.Help, VoiceCommandRouter.route("뭐 할 수 있어"))
    }

    @Test
    fun ordinaryQuestionsAreNotCommands() {
        assertNull(VoiceCommandRouter.route("오늘 날씨 어때"))
        assertNull(VoiceCommandRouter.route("서울 맛집 알려줘"))
        assertNull(VoiceCommandRouter.route(""))
        assertNull(VoiceCommandRouter.route("   "))
        assertNull(VoiceCommandRouter.route(null))
    }

    @Test
    fun compactRemovesSpacesAndPunctuation() {
        assertEquals("자비스오늘", VoiceCommandRouter.compact("자비스, 오늘!"))
        assertEquals("화면켜", VoiceCommandRouter.compact(" 화면 켜~ "))
    }

    @Test
    fun defaultVisualQueryIsKorean() {
        assertTrue(VoiceCommandRouter.DEFAULT_VISUAL_QUERY.contains("카메라"))
    }
}
