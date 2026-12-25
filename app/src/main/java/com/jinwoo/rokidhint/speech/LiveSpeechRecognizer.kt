package com.jinwoo.rokidhint.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.jinwoo.rokidhint.core.InputDevice
import kotlin.math.min

/** 음성 인식 상태 콜백. 모두 메인 스레드에서 불린다. */
interface SpeechListener {
    fun onListeningChanged(listening: Boolean)
    fun onPartial(text: String)
    fun onFinal(text: String)
    fun onError(message: String, fatal: Boolean)
    fun onInputRoute(note: String)
}

/**
 * Android [SpeechRecognizer] 기반 연속 음성 인식.
 *
 * - 한국어(ko-KR) 기본 · 영어(en-US) 전환.
 * - onResults / 일시적 오류(NO_MATCH·SPEECH_TIMEOUT·네트워크 등) 뒤에는 짧은 백오프로 자동 재시작.
 * - 권한 없음 · 마이크 오류(ERROR_AUDIO) · 지원하지 않는 언어는 명확한 한국어 안내와 함께 중지.
 * - 입력 장치: 폰 마이크 / 블루투스(안경) 마이크(SCO · Android 12+ CommunicationDevice 라우팅 시도 + 안내).
 */
class LiveSpeechRecognizer(private val context: Context) {
    private val appContext: Context = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var listener: SpeechListener? = null

    /** 사용자가 듣기를 원하는 상태. false 이면 자동 재시작하지 않는다. */
    private var wantListening: Boolean = false
    private var languageTag: String = "ko-KR"
    private var inputDevice: InputDevice = InputDevice.PHONE
    private var restartAttempts: Int = 0
    private var routedToBluetooth: Boolean = false
    private var lastRouteNote: String = ""

    private val restartRunnable = Runnable {
        if (wantListening) startListeningInternal()
    }

    val isListening: Boolean get() = wantListening

    fun setListener(listener: SpeechListener?) {
        this.listener = listener
    }

    /** 듣기 시작. 권한/서비스가 없으면 false 와 함께 onError 를 보낸다. */
    fun start(languageTag: String, inputDevice: InputDevice): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { start(languageTag, inputDevice) }
            return true
        }
        this.languageTag = languageTag.ifBlank { "ko-KR" }
        this.inputDevice = inputDevice
        if (!hasRecordPermission()) {
            listener?.onError(
                "마이크 권한(RECORD_AUDIO)이 없어요. 설정 → 앱 권한 관리에서 마이크를 허용해 주세요.",
                fatal = true,
            )
            return false
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            listener?.onError(
                "이 기기에 음성 인식 서비스가 없어요. Google 앱의 음성 인식을 켜 주세요.",
                fatal = true,
            )
            return false
        }
        wantListening = true
        restartAttempts = 0
        ensureRecognizer()
        val routed = configureRoute()
        listener?.onListeningChanged(true)
        main.removeCallbacks(restartRunnable)
        // 블루투스 SCO 는 연결에 잠깐 시간이 걸려서 조금 기다렸다가 시작한다.
        val delay = if (routed) SCO_WARMUP_MS else 0L
        main.postDelayed({ if (wantListening) startListeningInternal() }, delay)
        return true
    }

    /** 사용자가 직접 중지. */
    fun stop() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { stop() }
            return
        }
        val wasListening = wantListening
        wantListening = false
        main.removeCallbacks(restartRunnable)
        val rec = recognizer
        recognizer = null
        runCatching { rec?.stopListening() }
        runCatching { rec?.cancel() }
        runCatching { rec?.destroy() }
        resetRoute()
        if (wasListening) listener?.onListeningChanged(false)
    }

    /** 언어·입력 장치를 바꾸며 다시 시작 (듣는 중일 때만). */
    fun reconfigure(languageTag: String, inputDevice: InputDevice) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { reconfigure(languageTag, inputDevice) }
            return
        }
        val active = wantListening
        stop()
        if (active) start(languageTag, inputDevice)
    }

    fun destroy() {
        stop()
        listener = null
    }

    fun lastRouteNote(): String = lastRouteNote

    // ------------------------------------------------------------------ 내부

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) return null
        val created = runCatching { SpeechRecognizer.createSpeechRecognizer(appContext) }.getOrNull() ?: return null
        created.setRecognitionListener(recognitionListener)
        recognizer = created
        return created
    }

    private fun startListeningInternal() {
        if (!wantListening) return
        val rec = ensureRecognizer() ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        }
        runCatching { rec.startListening(intent) }.onFailure { error ->
            handleError(ERROR_CLIENT, "음성 인식을 시작하지 못했어요: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            restartAttempts = 0
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onPartialResults(partialResults: Bundle?) {
            val text = bestResult(partialResults)
            if (text.isNotEmpty() && wantListening) listener?.onPartial(text)
        }

        override fun onResults(results: Bundle?) {
            val text = bestResult(results)
            if (text.isNotEmpty() && wantListening) listener?.onFinal(text)
            scheduleRestart(120L)
        }

        override fun onError(error: Int) {
            handleError(error, null)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun handleError(error: Int, detail: String?) {
        if (!wantListening) return
        val note = detail?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        when (error) {
            ERROR_INSUFFICIENT_PERMISSIONS -> {
                stopFatal("마이크 권한(RECORD_AUDIO)이 없어요. 설정 → 앱 권한 관리에서 마이크를 허용해 주세요.")
            }
            ERROR_AUDIO -> {
                stopFatal(
                    "마이크를 열지 못했어요(오디오 오류)$note. 다른 앱이 마이크를 쓰고 있거나 " +
                        "블루투스(안경) 마이크가 응답하지 않을 수 있어요. 입력 장치를 폰 마이크로 바꿔 보세요."
                )
            }
            ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE -> {
                stopFatal(
                    "선택한 언어($languageTag)를 이 기기 음성 인식이 지원하지 않아요. 언어를 한국어/English 중에서 바꿔 보세요."
                )
            }
            ERROR_RECOGNIZER_BUSY -> {
                listener?.onError("음성 인식기가 바빠요. 잠시 뒤 자동으로 다시 시작합니다.", fatal = false)
                // BUSY 는 기존 recognizer 를 재사용하면 계속 실패하므로 새로 만든다.
                val old = recognizer
                recognizer = null
                runCatching { old?.cancel() }
                runCatching { old?.destroy() }
                scheduleRestart(backoffMs())
            }
            ERROR_NETWORK_TIMEOUT, ERROR_NETWORK, ERROR_SERVER, ERROR_SERVER_DISCONNECTED, ERROR_TOO_MANY_REQUESTS -> {
                listener?.onError(
                    transientMessage(error),
                    fatal = false,
                )
                scheduleRestart(backoffMs())
            }
            ERROR_CLIENT -> {
                if (restartAttempts >= 2) {
                    stopFatal("음성 인식에 문제가 생겨 멈췄어요$note. 듣기 버튼을 다시 눌러 주세요.")
                } else {
                    scheduleRestart(backoffMs())
                }
            }
            ERROR_NO_MATCH, ERROR_SPEECH_TIMEOUT -> {
                // 말이 없거나 인식이 안 걸린 평범한 경우 → 조용히 다시 듣는다.
                scheduleRestart(180L)
            }
            else -> {
                listener?.onError("음성 인식 오류($error)$note. 다시 시도합니다.", fatal = false)
                scheduleRestart(backoffMs())
            }
        }
    }

    private fun transientMessage(error: Int): String = when (error) {
        ERROR_NETWORK_TIMEOUT -> "음성 인식 네트워크 시간이 초과됐어요. 자동으로 다시 시작합니다."
        ERROR_NETWORK -> "음성 인식 네트워크 오류예요. 연결을 확인해 주세요. 자동으로 다시 시작합니다."
        ERROR_SERVER -> "음성 인식 서버에 문제가 있어요. 자동으로 다시 시작합니다."
        ERROR_SERVER_DISCONNECTED -> "음성 인식 서버와 끊겼어요. 자동으로 다시 시작합니다."
        ERROR_TOO_MANY_REQUESTS -> "음성 인식 요청이 많아요. 잠시 뒤 자동으로 다시 시작합니다."
        else -> "음성 인식 중 오류가 있었어요. 자동으로 다시 시작합니다."
    }

    private fun stopFatal(message: String) {
        stop()
        listener?.onError(message, fatal = true)
    }

    private fun backoffMs(): Long {
        val delay = 400L * (1 + restartAttempts)
        restartAttempts += 1
        return min(delay, 2500L)
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!wantListening) return
        main.removeCallbacks(restartRunnable)
        main.postDelayed(restartRunnable, delayMs)
    }

    private fun bestResult(bundle: Bundle?): String =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            .orEmpty()

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasBluetoothPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * 입력 장치 라우팅. 블루투스(안경)를 고르면 SCO(통화 오디오)로 보내려고 시도한다.
     * @return 블루투스로 라우팅을 시도했으면 true
     */
    private fun configureRoute(): Boolean {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        if (inputDevice != InputDevice.BLUETOOTH) {
            resetRoute()
            lastRouteNote = "폰 마이크로 듣고 있어요."
            listener?.onInputRoute(lastRouteNote)
            return false
        }
        if (!hasBluetoothPermission()) {
            lastRouteNote = "블루투스 권한(BLUETOOTH_CONNECT)이 없어 폰 마이크로 들을게요. 설정 → 앱 권한 관리에서 허용해 주세요."
            listener?.onInputRoute(lastRouteNote)
            return false
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sco = am.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                if (sco != null) {
                    val ok = am.setCommunicationDevice(sco)
                    routedToBluetooth = ok
                    lastRouteNote = if (ok) {
                        "블루투스(안경) 마이크로 라우팅했어요(SCO). 안경 펌웨어·연결 상태에 따라 폰 마이크로 들릴 수 있어요."
                    } else {
                        "블루투스 라우팅이 거부됐어요. 폰 마이크로 들을게요. 안경을 블루투스로 연결·페어링해 주세요."
                    }
                    ok
                } else {
                    routedToBluetooth = false
                    lastRouteNote = "연결된 블루투스 통화(SCO) 장치를 찾지 못했어요. 안경을 폰에 페어링한 뒤 다시 시도해 주세요 · 폰 마이크로 들을게요."
                    false
                }
            } else {
                @Suppress("DEPRECATION")
                am.startBluetoothSco()
                @Suppress("DEPRECATION")
                am.isBluetoothScoOn = true
                routedToBluetooth = true
                lastRouteNote = "블루투스(안경) SCO 라우팅을 시도했어요. 연결이 늦으면 폰 마이크로 들릴 수 있어요."
                true
            }
        }.getOrElse { error ->
            routedToBluetooth = false
            lastRouteNote = "블루투스 라우팅에 실패했어요(${error.javaClass.simpleName}) · 폰 마이크로 들을게요."
            false
        }.also { listener?.onInputRoute(lastRouteNote) }
    }

    private fun resetRoute() {
        if (!routedToBluetooth) return
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            if (am != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    am.stopBluetoothSco()
                    @Suppress("DEPRECATION")
                    am.isBluetoothScoOn = false
                }
            }
        }
        routedToBluetooth = false
    }

    companion object {
        // SpeechRecognizer 오류 코드 (API 33 상수와 같은 값 · minSdk 26 에서도 쓸 수 있게 직접 둔다)
        const val ERROR_NETWORK_TIMEOUT = 1
        const val ERROR_NETWORK = 2
        const val ERROR_AUDIO = 3
        const val ERROR_SERVER = 4
        const val ERROR_CLIENT = 5
        const val ERROR_SPEECH_TIMEOUT = 6
        const val ERROR_NO_MATCH = 7
        const val ERROR_RECOGNIZER_BUSY = 8
        const val ERROR_INSUFFICIENT_PERMISSIONS = 9
        const val ERROR_TOO_MANY_REQUESTS = 10
        const val ERROR_SERVER_DISCONNECTED = 11
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13

        private const val SCO_WARMUP_MS = 450L
    }
}
