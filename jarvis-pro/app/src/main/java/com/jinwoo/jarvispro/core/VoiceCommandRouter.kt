package com.jinwoo.jarvispro.core

/** 안경 HUD에서 말로 시키는 동작들. */
sealed interface VoiceCommand {
    /** 카메라로 사진을 찍어 [query]를 묻는다. query가 null이면 기본 질문을 쓴다. */
    data class VisualAsk(val query: String?) : VoiceCommand
    data object CameraOff : VoiceCommand
    data object LevelOn : VoiceCommand
    data object LevelOff : VoiceCommand
    data object LevelZero : VoiceCommand
    data object AudioOnlyOn : VoiceCommand
    data object AudioOnlyOff : VoiceCommand
    data object PendingAlerts : VoiceCommand
    data object StopListening : VoiceCommand
    data object Exit : VoiceCommand
    data object Help : VoiceCommand
}

/**
 * 음성 명령 라우터 (순수 Kotlin · JVM 단위 테스트 대상).
 *
 * 호출어를 뗀 나머지 말(또는 호출어 없이 잡힌 말)을 보고 UI 동작 명령인지 판정한다.
 * 명령이 아니면 null → Gemini 질문으로 보낸다.
 */
object VoiceCommandRouter {
    const val DEFAULT_VISUAL_QUERY = "지금 카메라에 보이는 것을 짧게 설명해 주세요."

    private val STOP = setOf("그만듣기", "듣지마", "그만", "그만해", "조용히해", "잠시멈춰", "일시정지", "조용")
    private val EXIT = setOf("종료", "끝내", "끝내줘", "자비스종료", "앱종료", "꺼줘", "완전종료")
    private val HELP = setOf("도움말", "뭐할수있어", "뭐할수있지", "명령어", "명령어뭐있어", "기능")
    private val LEVEL_OFF = setOf("수평계꺼", "수평계꺼줘", "수평계끄기", "수평계끄기", "수평계종료", "수평계숨겨")
    private val LEVEL_ZERO = setOf("수평계영점", "수평계영점조정", "수평계초기화", "영점", "영점조정", "영점보정")
    private val LEVEL_ON = setOf("수평계", "수평계켜", "수평계켜줘", "수평계보여줘", "수평계보기", "수평계시작")
    private val CAMERA_OFF = setOf("카메라꺼", "카메라꺼줘", "카메라끄기", "카메라종료")
    private val VISUAL_EXACT = setOf(
        "카메라", "카메라켜", "카메라켜줘", "카메라찍어", "사진", "사진찍어", "사진찍어줘", "찍어", "찍어줘",
        "이거뭐야", "이게뭐야", "이건뭐야", "뭐가보여", "뭐보여", "뭐가보이지", "이거봐봐", "카메라로봐줘",
    )
    private val AUDIO_ONLY_ON = setOf("오디오전용", "오디오전용모드", "오디오만", "절전모드", "오디오절전", "화면꺼", "화면꺼줘", "화면끄기")
    private val AUDIO_ONLY_OFF = setOf("화면켜", "화면켜줘", "화면켜기", "절전모드꺼", "오디오전용꺼", "오디오전용해제")
    private val PENDING = setOf("밀린알림확인", "밀린알림", "보류된알림", "알림확인", "아까뭐랬어", "아까뭐라고했어", "밀린거알려줘")

    fun route(utterance: String?): VoiceCommand? {
        val original = utterance?.trim().orEmpty()
        if (original.isEmpty()) return null
        val compact = compact(original)

        // 1) 세션 제어 명령 (가장 먼저)
        if (compact in STOP) return VoiceCommand.StopListening
        if (compact in EXIT) return VoiceCommand.Exit
        if (compact in HELP) return VoiceCommand.Help
        if (compact in PENDING) return VoiceCommand.PendingAlerts

        // 2) 수평계
        if (compact in LEVEL_OFF || compact.startsWith("수평계끄") || compact.startsWith("수평계꺼")) return VoiceCommand.LevelOff
        if (compact in LEVEL_ZERO || compact.startsWith("수평계영점")) return VoiceCommand.LevelZero
        if (compact in LEVEL_ON || compact.startsWith("수평계켜")) return VoiceCommand.LevelOn

        // 3) 카메라 / 시각 질문
        if (compact in CAMERA_OFF || compact.startsWith("카메라끄") || compact.startsWith("카메라꺼")) return VoiceCommand.CameraOff
        if (compact in VISUAL_EXACT) return VoiceCommand.VisualAsk(null)
        if (compact.startsWith("카메라") && compact.length > 3) {
            val rest = remainderAfter(original, "카메라".length)
            if (rest.isNotEmpty()) return VoiceCommand.VisualAsk(rest)
        }
        if (compact.startsWith("사진찍고") && compact.length > 4) {
            val rest = remainderAfter(original, 4)
            if (rest.isNotEmpty()) return VoiceCommand.VisualAsk(rest)
        }
        if (compact.startsWith("화면보고") && compact.length > 4) {
            val rest = remainderAfter(original, 4)
            if (rest.isNotEmpty()) return VoiceCommand.VisualAsk(rest)
        }

        // 4) 오디오 전용 절전(화면 끄기)
        if (compact in AUDIO_ONLY_OFF || compact.startsWith("화면켜")) return VoiceCommand.AudioOnlyOff
        if (compact in AUDIO_ONLY_ON || compact.startsWith("화면꺼") || compact.startsWith("오디오전용")) return VoiceCommand.AudioOnlyOn

        return null
    }

    /** 공백·문장부호를 지우고 소문자로 만든 비교용 문자열. */
    fun compact(text: String): String = text.lowercase().replace(Regex("[\\s.,!?~·'\"“”‘’]+"), "")

    /** 원문에서 앞 [prefixChars]개의 의미 있는 글자(공백·문장부호 제외)를 건너뛴 나머지. */
    private fun remainderAfter(original: String, prefixChars: Int): String {
        var count = 0
        var index = 0
        while (index < original.length && count < prefixChars) {
            if (compact(original[index].toString()).isNotEmpty()) count++
            index++
        }
        return original.substring(index).trim().trimStart(',', '.', '!', '?', '~', '·').trim()
    }
}
