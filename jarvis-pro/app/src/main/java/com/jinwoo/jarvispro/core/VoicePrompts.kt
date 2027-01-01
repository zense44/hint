package com.jinwoo.jarvispro.core

/**
 * 자비스가 직접 말하는 짧은 안내 문구 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * 진우님 요청(2027-01-02): 호출어("자비스" / "헤이 자비스")가 잡히면
 * TTS와 화면 HUD 모두 **"네, 자비스 준비되었습니다."** 로 바로 응답한다.
 */
object VoicePrompts {
    const val WAKE_ACK = "네, 자비스 준비되었습니다."

    const val LISTENING_HINT = "말씀하세요"
    const val HELP = "호출어는 자비스예요. 카메라, 수평계, 절전 모드, 그만 듣기, 종료라고 말하면 돼요."
    const val NO_PENDING = "밀린 질문은 없어요."
    const val NO_CAMERA = "지금은 카메라를 쓸 수 있는 안경 화면이 아니에요."
    const val GLASSES_ONLY = "그 기능은 안경 화면에서만 쓸 수 있어요."
    const val CAPTURE_TIMEOUT = "카메라 촬영 시간이 초과됐어요. 다시 시도해 주세요."
}
