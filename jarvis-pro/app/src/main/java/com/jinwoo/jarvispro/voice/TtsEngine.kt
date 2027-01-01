package com.jinwoo.jarvispro.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

data class TtsVoiceInfo(
    val name: String,
    val localeTag: String,
    val needsNetwork: Boolean,
)

sealed interface TtsStatus {
    data object Initializing : TtsStatus
    data class Ready(val voiceName: String?, val language: String) : TtsStatus
    data class Failed(val reason: String) : TtsStatus

    val label: String
        get() = when (this) {
            Initializing -> "초기화 중…"
            is Ready -> "준비됨 · " + (voiceName ?: language)
            is Failed -> "실패 · $reason"
        }
}

/**
 * Android TextToSpeech 래퍼.
 *
 * v5.2 버그: init 결과를 확인하지 않고 준비된 척했다 → v6.0은 onInit의 SUCCESS/FAILURE와
 * 한국어 언어 지원 결과를 실제로 [status]에 반영하고, 화면에 그대로 보여준다.
 */
class TtsEngine(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private val _status = MutableStateFlow<TtsStatus>(TtsStatus.Initializing)
    val status: StateFlow<TtsStatus> = _status

    private var tts: TextToSpeech? = null
    private var ready = false
    private var started = false

    /** 메인 스레드에서 호출해야 한다. */
    fun init() {
        if (started) return
        started = true
        _status.value = TtsStatus.Initializing
        try {
            tts = TextToSpeech(appContext) { code -> main.post { handleInit(code) } }
        } catch (e: Exception) {
            _status.value = TtsStatus.Failed("TTS를 만들지 못했습니다: ${e.message}")
        }
    }

    private fun handleInit(code: Int) {
        val engine = tts
        if (code != TextToSpeech.SUCCESS || engine == null) {
            ready = false
            _status.value = TtsStatus.Failed("초기화 실패 (status=$code)")
            return
        }
        val langResult = try {
            engine.setLanguage(Locale.KOREAN)
        } catch (e: Exception) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            ready = false
            _status.value = TtsStatus.Failed("한국어 음성 데이터가 없습니다 (code=$langResult)")
            return
        }
        ready = true
        _status.value = TtsStatus.Ready(currentVoiceName(), "ko-KR")
    }

    fun isReady(): Boolean = ready

    fun koreanVoices(): List<TtsVoiceInfo> = try {
        tts?.voices
            ?.filter { it.locale?.language == "ko" }
            ?.map { TtsVoiceInfo(it.name, it.locale.toLanguageTag(), it.isNetworkConnectionRequired) }
            ?.sortedBy { it.name }
            ?: emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    fun currentVoiceName(): String? = try {
        tts?.voice?.name
    } catch (e: Exception) {
        null
    }

    fun applySettings(voiceName: String?, speed: Float, pitch: Float) {
        val engine = tts ?: return
        if (!ready) return
        try {
            var changed = false
            if (!voiceName.isNullOrEmpty() && engine.voice?.name != voiceName) {
                val target: Voice? = engine.voices?.firstOrNull { it.name == voiceName }
                if (target != null) {
                    engine.setVoice(target)
                    changed = true
                }
            }
            engine.setSpeechRate(speed.coerceIn(0.5f, 2.0f))
            engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
            if (changed) _status.value = TtsStatus.Ready(currentVoiceName(), "ko-KR")
        } catch (e: Exception) {
            // 설정 적용 실패는 치명적이지 않다: 기본 음성으로 계속 말한다.
        }
    }

    fun speak(text: String, onDone: () -> Unit, onError: (String) -> Unit) {
        val engine = tts
        if (engine == null || !ready) {
            val reason = when (val s = _status.value) {
                is TtsStatus.Failed -> s.reason
                else -> "TTS가 아직 준비되지 않았습니다."
            }
            onError(reason)
            return
        }
        try {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    main.post { onDone() }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    main.post { onError("음성 재생 오류 (TTS)") }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    main.post { onError("음성 재생 오류 (code=$errorCode)") }
                }
            })
            val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis-${System.nanoTime()}")
            if (result != TextToSpeech.SUCCESS) onError("음성 재생을 시작하지 못했습니다.")
        } catch (e: Exception) {
            onError("음성 재생 예외: ${e.message}")
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            // ignore
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            // ignore
        }
        tts = null
        ready = false
        started = false
        _status.value = TtsStatus.Initializing
    }
}
