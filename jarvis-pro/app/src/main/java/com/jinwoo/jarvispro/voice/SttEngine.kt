package com.jinwoo.jarvispro.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

enum class SttErrorKind { NO_MATCH, SPEECH_TIMEOUT, NETWORK, PERMISSION, BUSY, UNAVAILABLE, CLIENT, SERVER, AUDIO, OTHER }

/**
 * Android SpeechRecognizer 래퍼. 반드시 메인 스레드에서 부른다.
 * 부분 결과(partial)는 호출어 조기 감지용으로, 최종 결과(final)는 질문 처리용으로 넘긴다.
 */
class SttEngine(private val context: Context) {

    interface Listener {
        fun onPartial(text: String)
        fun onFinal(text: String)
        fun onError(kind: SttErrorKind, message: String)
        fun onRms(level: Float)
    }

    private var recognizer: SpeechRecognizer? = null
    private var listener: Listener? = null

    var isListening: Boolean = false
        private set

    fun create(listener: Listener): Boolean {
        this.listener = listener
        recognizer?.let { return true }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return false
        return try {
            val r = SpeechRecognizer.createSpeechRecognizer(context)
            r.setRecognitionListener(bridge)
            recognizer = r
            true
        } catch (e: Exception) {
            false
        }
    }

    fun start(languageTag: String = "ko-KR"): Boolean {
        val r = recognizer ?: return false
        if (isListening) return true
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 800)
        }
        return try {
            r.startListening(intent)
            isListening = true
            true
        } catch (e: Exception) {
            isListening = false
            false
        }
    }

    fun stop() {
        val r = recognizer ?: return
        if (!isListening) return
        try {
            r.stopListening()
        } catch (e: Exception) {
            // ignore
        }
    }

    fun cancel() {
        val r = recognizer ?: return
        try {
            r.cancel()
        } catch (e: Exception) {
            // ignore
        }
        isListening = false
    }

    fun destroy() {
        try {
            recognizer?.destroy()
        } catch (e: Exception) {
            // ignore
        }
        recognizer = null
        isListening = false
    }

    private val bridge = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) {
            listener?.onRms(rmsdB)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            isListening = false
            val (kind, message) = mapError(error)
            listener?.onError(kind, message)
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (text.isBlank()) listener?.onError(SttErrorKind.NO_MATCH, "잘 듣지 못했어요.")
            else listener?.onFinal(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (text.isNotBlank()) listener?.onPartial(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        fun mapError(error: Int): Pair<SttErrorKind, String> = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH -> SttErrorKind.NO_MATCH to "잘 듣지 못했어요."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SttErrorKind.SPEECH_TIMEOUT to "말소리를 듣지 못했어요."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                SttErrorKind.NETWORK to "음성 인식 네트워크 오류입니다."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                SttErrorKind.PERMISSION to "마이크 권한이 없습니다. 설정에서 마이크를 허용해 주세요."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> SttErrorKind.BUSY to "음성 인식기가 바빠요."
            SpeechRecognizer.ERROR_AUDIO -> SttErrorKind.AUDIO to "마이크 입력 오류입니다."
            SpeechRecognizer.ERROR_CLIENT -> SttErrorKind.CLIENT to "음성 인식 클라이언트 오류입니다."
            SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                SttErrorKind.SERVER to "음성 인식 서버 오류입니다."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                SttErrorKind.UNAVAILABLE to "이 기기에서 한국어 음성 인식을 지원하지 않습니다."
            else -> SttErrorKind.OTHER to "음성 인식 오류 (code=$error)"
        }
    }
}
