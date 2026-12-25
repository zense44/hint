package com.jinwoo.rokidhint.speech

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * '조용한 이어폰 TTS 힌트' — 새 힌트 요약을 한국어 TTS 로 읽어 준다.
 * 이어폰이 연결되어 있으면 기본 미디어 스트림이 이어폰으로 나가고, 접근성(Accessibility) 용도로 낮춰 둔다.
 */
class TtsSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready: Boolean = false
    private var pending: String? = null

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts
                    if (engine != null) {
                        runCatching {
                            engine.language = Locale.KOREAN
                            engine.setSpeechRate(1.02f)
                            engine.setPitch(1.0f)
                            engine.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .build()
                            )
                        }
                        ready = true
                        pending?.let { speak(it) }
                        pending = null
                    }
                }
            }
        }
    }

    /** 새 힌트를 읽는다. 이전 발화는 끊고 최신 힌트만 읽는다. */
    fun speak(text: String) {
        val clean = text.replace(Regex("\\s+"), " ").trim().take(180)
        if (clean.isEmpty()) return
        val engine = tts ?: return
        if (!ready) {
            pending = clean
            return
        }
        runCatching { engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "rokid_hint_cue") }
    }

    fun stop() {
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
