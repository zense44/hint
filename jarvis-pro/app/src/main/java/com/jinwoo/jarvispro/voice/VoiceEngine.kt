package com.jinwoo.jarvispro.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import com.jinwoo.jarvispro.core.ChatTurn
import com.jinwoo.jarvispro.core.HistoryPolicy
import com.jinwoo.jarvispro.core.ImageCapturePolicy
import com.jinwoo.jarvispro.core.ImageDecision
import com.jinwoo.jarvispro.core.SettingsPolicy
import com.jinwoo.jarvispro.core.VoiceCommand
import com.jinwoo.jarvispro.core.VoiceCommandRouter
import com.jinwoo.jarvispro.core.VoicePrompts
import com.jinwoo.jarvispro.core.WakeAckFlow
import com.jinwoo.jarvispro.core.WakeWordMatcher
import com.jinwoo.jarvispro.data.DiagLog
import com.jinwoo.jarvispro.data.SettingsStore
import com.jinwoo.jarvispro.net.GeminiClient
import com.jinwoo.jarvispro.net.GeminiOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 자비스 음성 대화 엔진 (싱글턴 [com.jinwoo.jarvispro.JarvisRuntime]이 소유).
 *
 * 흐름:
 *  - 호출어("자비스" / "헤이 자비스") 감지 → 녹음 응답 "네! 자비스 준비되었습니다!"(res/raw/jarvis_ready.mp3)를
 *    MediaPlayer로 먼저 재생하고, 실패하면 TTS "네, 자비스 준비되었습니다."로 폴백하며 HUD에도 같은 문구를 띄운다.
 *    응답이 끝나면 뒤에 붙은 질문/명령을 처리하거나(있으면) 8초 듣기 창을 연다.
 *  - 호출어 없는 말은 설정이 켜져 있으면 라우터(flash-lite, thinkingBudget 0)로 2단 판별.
 *  - 대화 DND가 켜져 있으면 15초 조용해진 뒤에 답한다(보류 질문은 "밀린 알림 확인"으로 즉시 답변).
 *  - 카메라/수평계/절전/종료 같은 말은 [VoiceCommandRouter]가 [VisualCommandSink]로 넘긴다.
 *
 * 모든 public 메서드는 메인 스레드에서 호출한다.
 */
class VoiceEngine(
    context: Context,
    private val settings: SettingsStore,
    private val diag: DiagLog,
    private val client: GeminiClient,
) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val wakeAckPlayer = WakeAckPlayer(appContext)

    val tts = TtsEngine(appContext)
    private val stt = SttEngine(appContext)

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val sessionState: StateFlow<SessionState> = _state

    private val _lastAnswer = MutableStateFlow<String?>(null)
    val lastAnswer: StateFlow<String?> = _lastAnswer

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val owners = mutableSetOf<String>()
    private val history = mutableListOf<ChatTurn>()

    private var busy = false
    private var paused = false
    private var capturing = false
    private var forceQueryMode = false
    private var sttReady = false
    private var destroyed = false

    private var restartJob: Job? = null
    private var dndJob: Job? = null
    private var captureWatchdog: Job? = null
    private var speakWatchdog: Job? = null
    private var errorClearJob: Job? = null

    private var wakeWindowUntil = 0L
    private var wakeAckSeq = 0
    private var pendingDndQuery: String? = null
    private var pendingWakeAction: (() -> Unit)? = null

    var visualSink: VisualCommandSink? = null

    init {
        tts.init()
        scope.launch {
            settings.snapshot.collect { s ->
                if (tts.isReady()) tts.applySettings(s.ttsVoice, s.ttsSpeed, s.ttsPitch)
            }
        }
    }

    // ------------------------------------------------------------------ 청취 제어

    fun requestListening(owner: String) {
        if (destroyed) return
        owners.add(owner)
        startListeningIfPossible()
    }

    fun releaseListening(owner: String) {
        owners.remove(owner)
        if (owner == OWNER_ONCE) forceQueryMode = false
        if (owners.isEmpty()) {
            cancelRestart()
            wakeWindowUntil = 0L
            if (!busy) {
                stt.cancel()
                if (_state.value !is SessionState.Paused) _state.value = SessionState.Idle
            }
        }
        updateListeningFlag()
    }

    /** 휴대폰 화면의 "한 번 물어보기": 다음에 들린 말 하나를 질문으로 받는다. */
    fun askOnce() {
        if (destroyed || busy) return
        paused = false
        cancelRestart()
        errorClearJob?.cancel()
        forceQueryMode = true
        owners.add(OWNER_ONCE)
        _state.value = SessionState.Listening(VoicePrompts.LISTENING_HINT)
        startListeningIfPossible()
    }

    fun pause() {
        paused = true
        cancelRestart()
        dndJob?.cancel()
        speakWatchdog?.cancel()
        speakWatchdog = null
        captureWatchdog?.cancel()
        captureWatchdog = null
        wakeAckSeq++
        pendingWakeAction = null
        wakeAckPlayer.release()
        tts.stop()
        stt.cancel()
        busy = false
        capturing = false
        wakeWindowUntil = 0L
        if (forceQueryMode) {
            forceQueryMode = false
            owners.remove(OWNER_ONCE)
        }
        _state.value = SessionState.Paused
        updateListeningFlag()
    }

    fun resume() {
        if (!paused) return
        paused = false
        if (owners.isEmpty()) {
            _state.value = SessionState.Idle
            updateListeningFlag()
            return
        }
        if (forceQueryMode) _state.value = SessionState.Listening(VoicePrompts.LISTENING_HINT)
        else _state.value = SessionState.Standby
        startListeningIfPossible()
    }

    /** 서비스가 끝날 때 등 완전 정리. */
    fun shutdown() {
        destroyed = true
        owners.clear()
        cancelRestart()
        dndJob?.cancel()
        captureWatchdog?.cancel()
        speakWatchdog?.cancel()
        wakeAckPlayer.release()
        tts.shutdown()
        stt.destroy()
        scope.cancel()
    }

    /** 설정 화면에서 음성/속도/높낮이를 바꿨을 때 즉시 반영. */
    fun applyTtsSettingsNow() {
        val s = settings.snapshot.value
        tts.applySettings(s.ttsVoice, s.ttsSpeed, s.ttsPitch)
    }

    /** 설정 화면 "미리 듣기". 대화 상태는 건드리지 않는다. */
    fun previewTts(text: String) {
        applyTtsSettingsNow()
        tts.speak(text, onDone = {}, onError = { reason -> diag.log("TTS", "미리 듣기 실패: $reason") })
    }

    fun setupWakeAckPreview() {
        // 설정 화면에서 호출어 응답 파일을 미리 들어보는 용도.
        wakeAckPlayer.play(onDone = {}, onFallback = { previewTts(VoicePrompts.WAKE_ACK) })
    }

    // ------------------------------------------------------------------ STT 콜백

    private val sttListener = object : SttEngine.Listener {
        override fun onPartial(text: String) {
            // 부분 결과는 상태 표시용으로만 쓴다(중복 처리 방지).
            if (!busy && _state.value is SessionState.Standby && WakeWordMatcher.hasWakeWord(text)) {
                _state.value = SessionState.Listening(VoicePrompts.LISTENING_HINT)
            }
        }

        override fun onFinal(text: String) = handleFinal(text)

        override fun onError(kind: SttErrorKind, message: String) = handleSttError(kind, message)

        override fun onRms(level: Float) = Unit
    }

    private fun handleFinal(rawText: String) {
        updateListeningFlag()
        val text = rawText.trim()
        if (text.isEmpty() || busy || destroyed) {
            scheduleRestart(150)
            return
        }
        diag.log("STT", "인식됨 · ${text.length}자")
        val now = SystemClock.uptimeMillis()
        val wake = WakeWordMatcher.match(text)
        val inWakeWindow = wakeWindowUntil > 0L && now <= wakeWindowUntil

        if (forceQueryMode) {
            wakeWindowUntil = 0L
            val query = wake?.remainder?.takeIf { it.isNotEmpty() } ?: text
            val command = VoiceCommandRouter.route(query)
            if (command != null) {
                handleCommand(command)
            } else {
                ask(query)
            }
            return
        }

        if (wake != null) {
            // 호출어가 잡히면(뒤에 질문이 붙어 있어도) 먼저 "네! 자비스 준비되었습니다!"로 응답한다.
            wakeWindowUntil = 0L
            onWakeWordDetected(wake.remainder)
            return
        }
        if (inWakeWindow) {
            // 호출어 응답 뒤 듣기 창 안에서 이어서 한 말
            wakeWindowUntil = 0L
            val command = VoiceCommandRouter.route(text)
            if (command != null) handleCommand(command) else ask(text)
            return
        }

        // 호출어 없이 들린 말
        if (!settings.snapshot.value.noWakeRouter) {
            scheduleRestart(200)
            return
        }
        if (VoiceCommandRouter.compact(text).length < MIN_ROUTER_CHARS) {
            scheduleRestart(200)
            return
        }
        classifyInBackground(text)
    }

    private fun handleSttError(kind: SttErrorKind, message: String) {
        updateListeningFlag()
        if (busy || destroyed) return
        if (kind == SttErrorKind.PERMISSION) {
            _state.value = SessionState.Error(message)
            return
        }
        if (kind == SttErrorKind.UNAVAILABLE) {
            _state.value = SessionState.Error(message)
            return
        }
        if (paused || owners.isEmpty()) return
        expireWakeWindowIfNeeded()
        if (_state.value is SessionState.Listening && !forceQueryMode && wakeWindowUntil <= 0L) {
            _state.value = SessionState.Standby
        }
        scheduleRestart(if (kind == SttErrorKind.NO_MATCH || kind == SttErrorKind.SPEECH_TIMEOUT) 250 else 700)
    }

    // ------------------------------------------------------------------ 호출어

    private fun onWakeWordDetected(followUp: String) {
        cancelRestart()
        errorClearJob?.cancel()
        expireWakeWindowIfNeeded()
        busy = true
        capturing = false
        stt.cancel()
        _state.value = SessionState.Speaking(VoicePrompts.WAKE_ACK)
        updateListeningFlag()
        diag.log("WAKE", "호출어 감지 → \"${VoicePrompts.WAKE_ACK}\" 응답")
        // 호출어 뒤에 질문/명령이 붙어 있으면 응답 재생이 끝난 직후 처리한다.
        pendingWakeAction = when (val next = WakeAckFlow.planAfterAck(followUp)) {
            WakeAckFlow.Next.ListenWindow -> null
            is WakeAckFlow.Next.Command -> ({ handleCommand(next.command) })
            is WakeAckFlow.Next.Ask -> ({ ask(next.query) })
        }
        val seq = ++wakeAckSeq
        wakeAckPlayer.play(
            onDone = { main.post { completeWakeAck(seq) } },
            onFallback = {
                main.post {
                    if (seq != wakeAckSeq) return@post
                    diag.log("WAKE", "녹음 응답 재생 실패 → TTS 폴백")
                    tts.speak(
                        VoicePrompts.WAKE_ACK,
                        onDone = { main.post { completeWakeAck(seq) } },
                        onError = { reason ->
                            diag.log("WAKE", "TTS 폴백도 실패: $reason")
                            main.post { completeWakeAck(seq) }
                        },
                    )
                }
            },
        )
        // 어떤 이유로든 응답 재생 콜백이 오지 않으면 6초 뒤 다음 단계로 넘어간다.
        speakWatchdog?.cancel()
        speakWatchdog = scope.launch {
            delay(WAKE_ACK_WATCHDOG_MS)
            if (busy && seq == wakeAckSeq) {
                diag.log("WAKE", "호출어 응답 워치독 종료")
                completeWakeAck(seq)
            }
        }
    }

    /** 호출어 응답 재생이 끝난 뒤: 붙어 있던 질문/명령을 처리하거나 듣기 창을 연다. */
    private fun completeWakeAck(seq: Int) {
        if (seq != wakeAckSeq) return
        wakeAckSeq++ // 같은 응답에 대한 늦은 콜백(중복 onDone 등)은 무시한다.
        speakWatchdog?.cancel()
        speakWatchdog = null
        val action = pendingWakeAction
        pendingWakeAction = null
        busy = false
        if (paused) {
            _state.value = SessionState.Paused
            updateListeningFlag()
            return
        }
        if (action != null) {
            action()
            return
        }
        // 호출어만 불렀다 → 8초 동안 이어서 하는 말을 질문으로 받는다.
        wakeWindowUntil = SystemClock.uptimeMillis() + WAKE_WINDOW_MS
        if (owners.isEmpty()) {
            _state.value = SessionState.Idle
            updateListeningFlag()
            return
        }
        _state.value = SessionState.Listening(VoicePrompts.LISTENING_HINT)
        startListeningIfPossible()
    }

    // ------------------------------------------------------------------ 2단 판별 (호출어 없음)

    private fun classifyInBackground(text: String) {
        cancelRestart()
        busy = true
        stt.cancel()
        updateListeningFlag()
        scope.launch {
            val decision = client.classifyShouldRespond(settings.apiKey(), text)
            busy = false
            if (destroyed) return@launch
            when (decision) {
                true -> {
                    if (settings.snapshot.value.conversationDnd) {
                        holdForSilence(text)
                        scheduleRestart(200)
                    } else {
                        ask(text)
                    }
                }
                false, null -> scheduleRestart(150)
            }
        }
    }

    private fun holdForSilence(text: String) {
        pendingDndQuery = text
        dndJob?.cancel()
        diag.log("DND", "대화 감지 → 15초 조용해지면 답변")
        _state.value = SessionState.Standby
        dndJob = scope.launch {
            delay(DND_SILENCE_MS)
            val pending = pendingDndQuery
            pendingDndQuery = null
            if (pending != null && !destroyed) {
                diag.log("DND", "15초 침묵 → 보류 질문 답변")
                ask(pending)
            }
        }
    }

    // ------------------------------------------------------------------ 질문/답변

    fun ask(query: String) {
        if (destroyed) return
        val q = query.trim()
        if (q.isEmpty()) return
        startAsk(q, imageJpeg = null)
    }

    private fun startAsk(q: String, imageJpeg: ByteArray?) {
        cancelRestart()
        errorClearJob?.cancel()
        dndJob?.cancel()
        pendingDndQuery = null
        wakeWindowUntil = 0L
        busy = true
        capturing = false
        stt.cancel()
        _state.value = SessionState.Thinking(q, visual = imageJpeg != null)
        updateListeningFlag()
        scope.launch { runAsk(q, imageJpeg) }
    }

    private suspend fun runAsk(query: String, imageJpeg: ByteArray?) {
        val imageBase64 = imageJpeg?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
        val outcome = client.ask(settings.apiKey(), settings.model, query, history.toList(), imageBase64)
        when (outcome) {
            is GeminiOutcome.Success -> {
                val answer = outcome.text
                val next = HistoryPolicy.append(history.toList(), query, answer)
                history.clear()
                history.addAll(next)
                _lastAnswer.value = answer
                diag.logQa(query, answer)
                diag.log(
                    "API",
                    "성공 · 모델 ${outcome.modelUsed}${if (outcome.fallbackUsed) " (폴백)" else ""} · ${outcome.elapsedMs}ms",
                )
                _state.value = SessionState.Speaking(answer)
                speakAndFinish(answer)
            }
            is GeminiOutcome.Failure -> {
                diag.log("API", "실패 · ${outcome.kind}${outcome.httpCode?.let { " HTTP $it" } ?: ""}")
                _state.value = SessionState.Error(outcome.userMessage)
                speakAndFinish(outcome.userMessage)
            }
        }
    }

    /** 사진 촬영이 끝난 뒤 HUD 쪽에서 호출한다. 무압축 정책을 여기서 적용한다. */
    fun askWithPhoto(query: String, jpegBytes: ByteArray, width: Int, height: Int) {
        if (destroyed) return
        if (busy && !capturing) return
        capturing = false
        captureWatchdog?.cancel()
        val q = query.ifBlank { VoiceCommandRouter.DEFAULT_VISUAL_QUERY }
        val lossless = settings.snapshot.value.losslessOriginal
        when (val decision = ImageCapturePolicy.decide(lossless, jpegBytes.size, width, height, ImageCapturePolicy.isJpeg(jpegBytes))) {
            is ImageDecision.SendOriginal -> {
                diag.log("IMG", "원본 JPEG 그대로 전송 · ${SettingsPolicy.formatMegabytes(jpegBytes.size.toLong())} (재인코딩 없음)")
                startAsk(q, jpegBytes)
            }
            is ImageDecision.Compress -> {
                val compressed = ImageCompressor.compress(jpegBytes, decision)
                if (compressed == null) {
                    reportVisualError("사진을 압축하지 못했습니다. 다시 시도해 주세요.")
                    return
                }
                diag.log(
                    "IMG",
                    "압축 전송 · ${decision.sampleSize}배 샘플 · ${decision.targetWidth}x${decision.targetHeight} · 품질 ${decision.jpegQuality} · ${SettingsPolicy.formatMegabytes(compressed.size.toLong())}",
                )
                startAsk(q, compressed)
            }
            is ImageDecision.Rejected -> reportVisualError(decision.reason)
        }
    }

    /** HUD 쪽 카메라 촬영이 실패했거나 권한이 없을 때. */
    fun onPhotoCaptureFailed(message: String) {
        if (destroyed) return
        if (!capturing) return
        capturing = false
        captureWatchdog?.cancel()
        reportVisualError(message)
    }

    private fun reportVisualError(message: String) {
        cancelRestart()
        dndJob?.cancel()
        pendingDndQuery = null
        busy = true
        capturing = false
        stt.cancel()
        _state.value = SessionState.Error(message)
        updateListeningFlag()
        speakAndFinish(message)
    }

    private fun speakAndFinish(text: String) {
        speakWatchdog?.cancel()
        tts.speak(
            text,
            onDone = { main.post { finishTurn() } },
            onError = { reason ->
                main.post {
                    diag.log("TTS", "재생 실패: $reason")
                    finishTurn()
                }
            },
        )
        val timeout = (text.length * 200L + 5000L).coerceIn(6000L, 90_000L)
        speakWatchdog = scope.launch {
            delay(timeout)
            if (busy) {
                diag.log("TTS", "응답 재생 워치독 종료")
                finishTurn()
            }
        }
    }

    private fun finishTurn() {
        if (!busy) return
        speakWatchdog?.cancel()
        speakWatchdog = null
        busy = false
        if (forceQueryMode) {
            forceQueryMode = false
            owners.remove(OWNER_ONCE)
        }
        if (paused) {
            _state.value = SessionState.Paused
            updateListeningFlag()
            return
        }
        if (owners.isEmpty()) {
            _state.value = SessionState.Idle
            updateListeningFlag()
            return
        }
        val wasError = _state.value is SessionState.Error
        if (!wasError) _state.value = SessionState.Standby
        startListeningIfPossible()
        if (wasError) {
            errorClearJob?.cancel()
            errorClearJob = scope.launch {
                delay(ERROR_VISIBLE_MS)
                if (!busy && _state.value is SessionState.Error) _state.value = SessionState.Standby
            }
        }
    }

    // ------------------------------------------------------------------ 음성 명령

    private fun handleCommand(command: VoiceCommand) {
        val sink = visualSink
        when (command) {
            is VoiceCommand.VisualAsk -> {
                if (sink == null) {
                    speakInfo(VoicePrompts.NO_CAMERA)
                    return
                }
                cancelRestart()
                busy = true
                capturing = true
                stt.cancel()
                _state.value = SessionState.Thinking("사진 찍는 중…", visual = true)
                updateListeningFlag()
                captureWatchdog?.cancel()
                captureWatchdog = scope.launch {
                    delay(CAPTURE_TIMEOUT_MS)
                    if (capturing) {
                        capturing = false
                        reportVisualError(VoicePrompts.CAPTURE_TIMEOUT)
                    }
                }
                sink.onCameraCommand(command.query ?: VoiceCommandRouter.DEFAULT_VISUAL_QUERY)
            }
            VoiceCommand.CameraOff -> {
                if (sink == null) speakInfo(VoicePrompts.NO_CAMERA) else {
                    sink.onCameraOff()
                    scheduleRestart(150)
                }
            }
            VoiceCommand.LevelOn -> {
                if (sink == null) speakInfo(VoicePrompts.GLASSES_ONLY) else {
                    sink.onLevel(true)
                    scheduleRestart(150)
                }
            }
            VoiceCommand.LevelOff -> {
                if (sink == null) speakInfo(VoicePrompts.GLASSES_ONLY) else {
                    sink.onLevel(false)
                    scheduleRestart(150)
                }
            }
            VoiceCommand.LevelZero -> {
                if (sink == null) speakInfo(VoicePrompts.GLASSES_ONLY) else {
                    sink.onLevelZero()
                    scheduleRestart(150)
                }
            }
            VoiceCommand.AudioOnlyOn -> {
                if (sink == null) speakInfo(VoicePrompts.GLASSES_ONLY) else {
                    sink.onAudioOnly(true)
                    scheduleRestart(150)
                }
            }
            VoiceCommand.AudioOnlyOff -> {
                if (sink == null) speakInfo(VoicePrompts.GLASSES_ONLY) else {
                    sink.onAudioOnly(false)
                    scheduleRestart(150)
                }
            }
            VoiceCommand.PendingAlerts -> {
                val pending = pendingDndQuery
                if (pending == null) {
                    speakInfo(VoicePrompts.NO_PENDING)
                } else {
                    dndJob?.cancel()
                    pendingDndQuery = null
                    diag.log("DND", "사용자 요청으로 보류 질문 즉시 답변")
                    ask(pending)
                }
            }
            VoiceCommand.StopListening -> pause()
            VoiceCommand.Exit -> {
                if (sink != null) sink.onExit() else pause()
            }
            VoiceCommand.Help -> speakInfo(VoicePrompts.HELP)
        }
    }

    private fun speakInfo(text: String) {
        cancelRestart()
        dndJob?.cancel()
        busy = true
        stt.cancel()
        _state.value = SessionState.Speaking(text)
        updateListeningFlag()
        speakAndFinish(text)
    }

    // ------------------------------------------------------------------ 청취 루프 내부

    private fun startListeningIfPossible() {
        if (destroyed || busy || paused || owners.isEmpty()) {
            updateListeningFlag()
            return
        }
        if (!sttReady) sttReady = stt.create(sttListener)
        if (!sttReady) {
            _state.value = SessionState.Error("이 기기에서 음성 인식을 쓸 수 없습니다. 음성 인식 서비스를 확인해 주세요.")
            updateListeningFlag()
            return
        }
        if (stt.isListening) {
            updateListeningFlag()
            return
        }
        cancelRestart()
        expireWakeWindowIfNeeded()
        if (forceQueryMode) {
            _state.value = SessionState.Listening(VoicePrompts.LISTENING_HINT)
        } else if (_state.value is SessionState.Idle) {
            _state.value = SessionState.Standby
        }
        val started = stt.start()
        if (!started) scheduleRestart(800)
        updateListeningFlag()
    }

    private fun scheduleRestart(delayMs: Long) {
        cancelRestart()
        restartJob = scope.launch {
            delay(delayMs)
            if (!destroyed && !busy && !paused && owners.isNotEmpty()) startListeningIfPossible()
        }
    }

    private fun cancelRestart() {
        restartJob?.cancel()
        restartJob = null
    }

    private fun expireWakeWindowIfNeeded() {
        if (wakeWindowUntil > 0L && SystemClock.uptimeMillis() > wakeWindowUntil) {
            wakeWindowUntil = 0L
            if (!forceQueryMode && _state.value is SessionState.Listening && !busy) {
                _state.value = SessionState.Standby
            }
        }
    }

    private fun updateListeningFlag() {
        _isListening.value = stt.isListening && owners.isNotEmpty() && !busy && !paused
    }

    companion object {
        const val OWNER_ONCE = "once"
        const val OWNER_UI = "ui"
        const val OWNER_SERVICE = "service"
        const val WAKE_WINDOW_MS = 8000L
        const val WAKE_ACK_WATCHDOG_MS = 6500L
        const val DND_SILENCE_MS = 15_000L
        const val CAPTURE_TIMEOUT_MS = 15_000L
        const val ERROR_VISIBLE_MS = 4000L
        const val MIN_ROUTER_CHARS = 4
    }
}
