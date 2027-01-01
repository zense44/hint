package com.jinwoo.jarvispro.voice

/** 자비스 대화 세션 상태. HUD·휴대폰 화면·알림이 같은 상태를 본다. */
sealed interface SessionState {
    data object Idle : SessionState
    data object Paused : SessionState
    data object Standby : SessionState
    data class Listening(val hint: String = "말씀하세요") : SessionState
    data class Thinking(val query: String, val visual: Boolean = false) : SessionState
    data class Speaking(val text: String) : SessionState
    data class Error(val message: String) : SessionState

    val label: String
        get() = when (this) {
            Idle -> "대기 중"
            Paused -> "일시정지"
            Standby -> "호출어 대기 중"
            is Listening -> "듣고 있어요"
            is Thinking -> if (visual) "사진 보고 생각 중" else "생각 중"
            is Speaking -> "답하는 중"
            is Error -> "오류"
        }
}

/** 안경 HUD 화면에서만 할 수 있는 동작을 VoiceEngine이 화면 쪽으로 넘기는 통로. */
interface VisualCommandSink {
    fun onCameraCommand(query: String)
    fun onCameraOff()
    fun onLevel(on: Boolean)
    fun onLevelZero()
    fun onAudioOnly(on: Boolean)
    fun onExit()
}
