package com.jinwoo.rokidhint.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jinwoo.rokidhint.RokidHintApp
import com.jinwoo.rokidhint.core.AppTheme
import com.jinwoo.rokidhint.core.Cue
import com.jinwoo.rokidhint.core.CueBatch
import com.jinwoo.rokidhint.core.CueCategory
import com.jinwoo.rokidhint.core.CueParser
import com.jinwoo.rokidhint.core.CueRecord
import com.jinwoo.rokidhint.core.CxrAuthConfig
import com.jinwoo.rokidhint.core.CxrStatus
import com.jinwoo.rokidhint.core.Formatters
import com.jinwoo.rokidhint.core.HudFontScale
import com.jinwoo.rokidhint.core.HudRenderState
import com.jinwoo.rokidhint.core.Ids
import com.jinwoo.rokidhint.core.InputDevice
import com.jinwoo.rokidhint.core.PrepNote
import com.jinwoo.rokidhint.core.PrepNotes
import com.jinwoo.rokidhint.core.PromptTemplates
import com.jinwoo.rokidhint.core.Recap
import com.jinwoo.rokidhint.core.SampleSimulation
import com.jinwoo.rokidhint.core.SessionRecord
import com.jinwoo.rokidhint.core.SpeechLanguage
import com.jinwoo.rokidhint.core.TranscriptLine
import com.jinwoo.rokidhint.speech.LiveSpeechRecognizer
import com.jinwoo.rokidhint.speech.SpeechListener
import com.jinwoo.rokidhint.speech.TtsSpeaker
import com.jinwoo.rokidhint.ui.components.Notice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max

/** 대화 진행 화면의 상태 전부. */
data class LiveState(
    val sessionActive: Boolean = false,
    val sessionToken: Long = 0L,
    val sessionStartedAtMs: Long = 0L,
    val sessionTitle: String = "",
    val listening: Boolean = false,
    val speechError: String? = null,
    val routeNote: String = "",
    val partialText: String = "",
    val lines: List<TranscriptLine> = emptyList(),
    val cues: List<Cue> = emptyList(),
    val currentCue: Cue? = null,
    val currentCueEpoch: Long = 0L,
    val topic: String = "",
    val aiSummary: String = "",
    val isRequestingCue: Boolean = false,
    val isRecapping: Boolean = false,
    val sampleMode: Boolean = false,
    val sampleStep: Int = 0,
    val activePrepNoteId: String? = null,
    val typingText: String = "",
    val endedSessionId: String? = null,
)

class RokidHintViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as RokidHintApp).container
    private val settingsRepository = container.settingsRepository
    private val prepNoteStore = container.prepNoteStore
    private val sessionStore = container.sessionStore
    private val geminiClient = container.geminiClient
    private val cxrAdapter = container.cxrAdapter
    private val speech = LiveSpeechRecognizer(application)
    private val tts = TtsSpeaker(application)

    val settings = settingsRepository.settings
    val notes: StateFlow<List<PrepNote>> = prepNoteStore.notes
    val sessions: StateFlow<List<SessionRecord>> = sessionStore.sessions

    private val _live = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = _live.asStateFlow()

    private val _notice = MutableStateFlow<Notice?>(null)
    val notice: StateFlow<Notice?> = _notice.asStateFlow()

    private val _testingKey = MutableStateFlow(false)
    val testingKey: StateFlow<Boolean> = _testingKey.asStateFlow()

    private var cueJob: Job? = null
    private var sampleJob: Job? = null
    private var lastCueRequestAt: Long = 0L
    private var lastCueErrorAt: Long = 0L
    private var lastCxrErrorAt: Long = 0L
    private var cxrPrevState: HudRenderState? = null

    init {
        speech.setListener(object : SpeechListener {
            override fun onListeningChanged(listening: Boolean) {
                _live.update { it.copy(listening = listening) }
            }

            override fun onPartial(text: String) {
                if (!_live.value.sessionActive) return
                _live.update { it.copy(partialText = text) }
            }

            override fun onFinal(text: String) {
                val s = _live.value
                if (!s.sessionActive) return
                addLine(text)
            }

            override fun onError(message: String, fatal: Boolean) {
                _live.update { it.copy(speechError = message, listening = if (fatal) false else it.listening) }
                showNotice(message, isError = true)
            }

            override fun onInputRoute(note: String) {
                _live.update { it.copy(routeNote = note) }
            }
        })
    }

    // ---------------------------------------------------------------- 공용

    fun dismissNotice() {
        _notice.value = null
    }

    fun showNotice(text: String, isError: Boolean = false) {
        _notice.value = Notice(text = text, isError = isError)
    }

    fun cxrAuthConfig(): CxrAuthConfig = CxrAuthConfig.fromSettings(
        snLcName = settings.value.snLcName,
        clientSecret = settingsRepository.clientSecret(),
        deviceMac = settings.value.deviceMac,
    )

    fun cxrStatus(): CxrStatus = cxrAdapter.status(cxrAuthConfig())

    // ---------------------------------------------------------------- 설정 위임

    fun setTheme(theme: AppTheme) = settingsRepository.setTheme(theme)
    fun setEdgeSwipeBack(enabled: Boolean) = settingsRepository.setEdgeSwipeBack(enabled)
    fun setAutoPopup(enabled: Boolean) = settingsRepository.setAutoPopup(enabled)
    fun setCueDuration(seconds: Int) = settingsRepository.setCueDuration(seconds)
    fun setCategoryEnabled(category: CueCategory, enabled: Boolean) =
        settingsRepository.setCategoryEnabled(category, enabled)

    fun setAllCategories(enabled: Boolean) {
        settingsRepository.setEnabledCategories(
            if (enabled) CueCategory.entries.toSet() else emptySet()
        )
        showNotice(if (enabled) "모든 힌트 카테고리를 켰어요." else "모든 힌트 카테고리를 껐어요.")
    }
    fun setHudFontScale(scale: HudFontScale) = settingsRepository.setHudFontScale(scale)
    fun setHudBrightness(value: Float) = settingsRepository.setHudBrightness(value)
    fun setShowTranscript(show: Boolean) = settingsRepository.setShowTranscript(show)

    fun setTtsEnabled(enabled: Boolean) {
        settingsRepository.setTtsEnabled(enabled)
        if (!enabled) tts.stop()
    }

    fun previewTts() {
        tts.speak("로키드 힌트 음성 안내입니다. 지금 필요한 힌트를 조용히 읽어 드려요.")
        showNotice("TTS 미리 듣기를 재생했어요. 소리는 이어폰이나 미디어 음량으로 나가요.")
    }

    fun setSpeechLanguage(language: SpeechLanguage) {
        settingsRepository.setLanguage(language)
        if (_live.value.listening) {
            speech.reconfigure(language.tag, settings.value.inputDevice)
        }
    }

    fun setInputDevice(device: InputDevice) {
        settingsRepository.setInputDevice(device)
        if (_live.value.listening) {
            speech.reconfigure(settings.value.language.tag, device)
        }
    }

    fun setModel(rawModel: String) {
        settingsRepository.setModel(rawModel)
        val model = settings.value.model
        showNotice("모델을 $model 로 저장했어요.")
    }

    fun saveGeminiKey(rawKey: String) {
        settingsRepository.setGeminiKey(rawKey)
        if (rawKey.isBlank()) showNotice("Gemini API 키를 삭제했어요.")
        else showNotice("Gemini API 키를 저장했어요. 로컬(Keystore 암호화)에만 보관해요.")
    }

    fun clearGeminiKey() = saveGeminiKey("")

    fun testGeminiConnection() {
        if (_testingKey.value) return
        val key = settingsRepository.apiKey()
        if (key.isBlank()) {
            showNotice("먼저 Gemini API 키를 입력하고 저장해 주세요.", isError = true)
            return
        }
        val model = settings.value.model
        viewModelScope.launch {
            _testingKey.value = true
            val result = geminiClient.testConnection(model, key)
            _testingKey.value = false
            if (result.ok) {
                val short = result.text.replace(Regex("\\s+"), " ").take(40)
                showNotice("연결 성공 · $model · ${result.latencyMs}ms · $short")
            } else {
                showNotice("연결 실패 · ${result.errorMessage ?: "알 수 없는 오류"}", isError = true)
            }
        }
    }

    // ---------------------------------------------------------------- 사전 노트

    fun savePrepNote(id: String?, title: String, content: String): PrepNote =
        prepNoteStore.save(id, title, content)

    fun deletePrepNote(id: String) {
        prepNoteStore.delete(id)
        if (_live.value.activePrepNoteId == id) {
            _live.update { it.copy(activePrepNoteId = null) }
        }
        showNotice("사전 노트를 삭제했어요.")
    }

    fun importPrepNoteFile(fileName: String?, text: String) {
        val trimmed = PrepNotes.limit(text)
        val note = prepNoteStore.importText(fileName, trimmed)
        if (PrepNotes.wasTruncated(text)) {
            showNotice("TXT에서 '${note.title}' 노트를 가져왔어요 · 5,000자를 넘는 부분은 잘라냈어요.")
        } else {
            showNotice("TXT에서 '${note.title}' 노트를 가져왔어요.")
        }
    }

    fun selectPrepNote(id: String?) {
        _live.update { it.copy(activePrepNoteId = id) }
    }

    // ---------------------------------------------------------------- 대화 세션

    fun setSessionTitle(title: String) {
        _live.update { it.copy(sessionTitle = title.take(80)) }
    }

    fun setTypingText(text: String) {
        _live.update { it.copy(typingText = text.take(1000)) }
    }

    private fun newSession(title: String, prepNoteId: String?, sampleMode: Boolean): LiveState {
        val now = System.currentTimeMillis()
        return LiveState(
            sessionActive = true,
            sessionToken = now,
            sessionStartedAtMs = now,
            sessionTitle = title.take(80),
            sampleMode = sampleMode,
            activePrepNoteId = if (sampleMode) null else prepNoteId,
        )
    }

    /** 대화 시작: 사전 노트(선택)를 불러오고 음성 인식을 시작한다(권한이 없으면 자막 없이 진행). */
    fun startSession() {
        if (_live.value.sessionActive) {
            showNotice("이미 대화가 진행 중이에요.")
            return
        }
        val note = prepNoteStore.get(_live.value.activePrepNoteId)
        val noteId = note?.id
        val title = Formatters.defaultSessionTitle(System.currentTimeMillis(), note?.title)
        sampleJob?.cancel()
        cueJob?.cancel()
        lastCueRequestAt = 0L
        lastCueErrorAt = 0L
        _live.value = newSession(title, noteId, sampleMode = false)
        if (note != null) showNotice("사전 노트 '${note.title}'를 불러와 대화를 시작해요.")
        startListening()
    }

    /** API 키가 없어도 바로 체험하는 샘플 대화 시뮬레이션. */
    fun startSampleSimulation() {
        if (_live.value.sessionActive) {
            showNotice("이미 대화 중이에요. 먼저 '대화 종료'를 눌러 주세요.", isError = true)
            return
        }
        speech.stop()
        cueJob?.cancel()
        lastCueRequestAt = 0L
        lastCueErrorAt = 0L
        _live.value = newSession(SampleSimulation.PREP_TITLE, null, sampleMode = true)
        sampleJob?.cancel()
        sampleJob = viewModelScope.launch {
            delay(450L)
            for (step in SampleSimulation.turns.indices) {
                val current = _live.value
                if (!current.sessionActive || !current.sampleMode) break
                val token = current.sessionToken
                val turn = SampleSimulation.turnAt(step)
                val line = TranscriptLine(Ids.newId("line"), turn.line, System.currentTimeMillis())
                _live.update { it.copy(lines = it.lines + line, sampleStep = step, partialText = "") }
                applyCueBatch(
                    SampleSimulation.batchForStep(
                        step = step,
                        nowMs = System.currentTimeMillis(),
                        idPrefix = "sample_${token}_$step",
                    )
                )
                if (step < SampleSimulation.turns.lastIndex) delay(SAMPLE_TURN_INTERVAL_MS)
            }
            if (_live.value.sessionActive && _live.value.sampleMode) {
                showNotice("샘플 대화가 끝났어요. '대화 종료 · 자동 리캡'을 누르면 샘플 리캡이 저장돼요.")
            }
        }
        showNotice("샘플 대화 시뮬레이션을 시작했어요. 7대 카테고리 힌트가 차례로 떠요.")
    }

    fun startListening() {
        val s = _live.value
        if (!s.sessionActive) {
            showNotice("먼저 대화를 시작해 주세요.")
            return
        }
        if (s.sampleMode) {
            showNotice("샘플 시뮬레이션은 타이핑 입력만 받아요. 실제 마이크는 대화 시작에서 켜져요.")
            return
        }
        if (s.listening) return
        _live.update { it.copy(speechError = null) }
        speech.start(settings.value.language.tag, settings.value.inputDevice)
    }

    fun stopListening() {
        speech.stop()
        _live.update { it.copy(listening = false, partialText = "") }
    }

    fun toggleListening() {
        if (_live.value.listening) stopListening() else startListening()
    }

    /** 타이핑 테스트 입력 줄 추가. */
    fun addTypedLine() {
        val s = _live.value
        if (!s.sessionActive) {
            showNotice("대화를 시작한 뒤 텍스트를 추가할 수 있어요.", isError = true)
            return
        }
        val text = s.typingText.trim()
        if (text.isEmpty()) return
        _live.update { it.copy(typingText = "") }
        addLine(text)
    }

    private fun addLine(rawText: String) {
        val text = rawText.replace(Regex("\\s+"), " ").trim()
        if (text.isEmpty()) return
        val s = _live.value
        if (!s.sessionActive) return
        val line = TranscriptLine(Ids.newId("line"), text, System.currentTimeMillis())
        _live.update { it.copy(lines = it.lines + line, partialText = "") }
        if (!s.sampleMode) scheduleCueRequest()
    }

    private fun scheduleCueRequest() {
        val state = _live.value
        if (!state.sessionActive || state.sampleMode) return
        if (settingsRepository.apiKey().isBlank()) return
        val since = System.currentTimeMillis() - lastCueRequestAt
        val wait = max(0L, MIN_CUE_INTERVAL_MS - since)
        val token = state.sessionToken
        cueJob?.cancel()
        cueJob = viewModelScope.launch {
            if (wait > 0) delay(wait)
            val snapshot = _live.value
            if (!snapshot.sessionActive || snapshot.sampleMode || snapshot.sessionToken != token) return@launch
            lastCueRequestAt = System.currentTimeMillis()
            runCueRequest(snapshot)
        }
    }

    private suspend fun runCueRequest(snapshot: LiveState) {
        val settingsNow = settings.value
        val key = settingsRepository.apiKey()
        val note = prepNoteStore.get(snapshot.activePrepNoteId)
        _live.update { if (it.sessionToken == snapshot.sessionToken) it.copy(isRequestingCue = true) else it }
        try {
            val systemPrompt = PromptTemplates.liveCueSystemPrompt(settingsNow.enabledCategories)
            val userPrompt = PromptTemplates.liveCueUserPrompt(
                prepNote = note,
                lines = snapshot.lines,
                recentCues = snapshot.cues,
                languageTag = settingsNow.language.tag,
            )
            val result = geminiClient.liveCues(settingsNow.model, key, systemPrompt, userPrompt)
            val current = _live.value
            if (!current.sessionActive || current.sessionToken != snapshot.sessionToken) return
            if (result.ok) {
                val batch = CueParser.parse(
                    raw = result.text,
                    enabled = settingsNow.enabledCategories,
                    nowMs = System.currentTimeMillis(),
                    idPrefix = "cue",
                )
                applyCueBatch(batch)
            } else {
                val now = System.currentTimeMillis()
                if (now - lastCueErrorAt > CUE_ERROR_COOLDOWN_MS) {
                    lastCueErrorAt = now
                    showNotice("힌트를 가져오지 못했어요 · ${result.errorMessage ?: "알 수 없는 오류"}", isError = true)
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            showNotice("힌트 요청 중 오류가 났어요 · ${t.message ?: t.javaClass.simpleName}", isError = true)
        } finally {
            _live.update {
                if (it.sessionToken == snapshot.sessionToken) it.copy(isRequestingCue = false) else it
            }
        }
    }

    private fun applyCueBatch(batch: CueBatch) {
        val s = _live.value
        if (!s.sessionActive) return
        val popped = batch.cues.firstOrNull()
        val auto = settings.value.autoPopup
        val showNow = popped != null && auto
        _live.update { st ->
            st.copy(
                topic = batch.topic.ifBlank { st.topic },
                aiSummary = batch.summary.ifBlank { st.aiSummary },
                cues = st.cues + batch.cues,
                currentCue = if (showNow) popped else st.currentCue,
                currentCueEpoch = if (showNow) st.currentCueEpoch + 1 else st.currentCueEpoch,
            )
        }
        if (showNow && settings.value.ttsEnabled && popped != null) {
            tts.speak(popped.summary)
        }
    }

    /** 유지 시간이 지나면 현재 힌트를 내린다. (새 힌트가 떴으면 epoch 가 달라 무시) */
    fun clearCurrentCue(epoch: Long) {
        _live.update { if (it.currentCueEpoch == epoch) it.copy(currentCue = null) else it }
    }

    /** 자동 팝업이 꺼져 있을 때 수동으로 HUD에 띄우기. */
    fun showCueOnHud(cue: Cue) {
        _live.update { it.copy(currentCue = cue, currentCueEpoch = it.currentCueEpoch + 1) }
    }

    /** 대화 종료 → 자동 리캡 → 기록 저장. */
    fun endSession() {
        val snapshot = _live.value
        if (!snapshot.sessionActive || snapshot.isRecapping) return
        speech.stop()
        sampleJob?.cancel()
        cueJob?.cancel()
        tts.stop()
        _live.update { it.copy(listening = false, partialText = "", isRecapping = true) }

        if (snapshot.lines.isEmpty()) {
            _live.value = LiveState(activePrepNoteId = snapshot.activePrepNoteId)
            showNotice("자막이 없어 기록을 저장하지 않았어요.")
            return
        }

        val startedAt = snapshot.sessionStartedAtMs
        val token = snapshot.sessionToken
        viewModelScope.launch {
            val recap = buildRecap(snapshot)
            val endedAt = System.currentTimeMillis()
            val prepTitle = when {
                snapshot.sampleMode -> SampleSimulation.PREP_TITLE
                else -> prepNoteStore.get(snapshot.activePrepNoteId)?.title.orEmpty()
            }
            val modelLabel = if (snapshot.sampleMode) "샘플 시뮬레이션" else settings.value.model
            val record = SessionRecord(
                id = Ids.newId("session"),
                title = snapshot.sessionTitle.trim().ifBlank { Formatters.defaultSessionTitle(endedAt, prepTitle) },
                startedAtMs = startedAt,
                endedAtMs = endedAt,
                prepNoteId = if (snapshot.sampleMode) null else snapshot.activePrepNoteId,
                prepNoteTitle = prepTitle,
                model = modelLabel,
                transcript = snapshot.lines,
                cues = snapshot.cues.map { CueRecord.from(it) },
                recap = recap,
            )
            sessionStore.save(record)
            // 세션이 바뀌지 않았을 때만 초기화한다.
            if (_live.value.sessionToken == token || _live.value.isRecapping) {
                _live.value = LiveState(
                    endedSessionId = record.id,
                    activePrepNoteId = snapshot.activePrepNoteId,
                )
            }
            if (recap.fallback) {
                showNotice("자막과 힌트는 저장했어요 · 자동 리캡 대신 자막을 정리해 두었어요.")
            } else {
                showNotice("대화 기록을 저장했어요 · 리캡 완료")
            }
        }
    }

    private suspend fun buildRecap(snapshot: LiveState): Recap {
        if (snapshot.sampleMode) return SampleSimulation.recap
        val plain = snapshot.lines.map { it.text }
        val key = settingsRepository.apiKey()
        if (key.isBlank()) {
            return CueParser.fallbackRecap(plain, "Gemini API 키가 없어 자동 리캡 없이 저장했어요.")
        }
        val s = settings.value
        val note = prepNoteStore.get(snapshot.activePrepNoteId)
        val systemPrompt = PromptTemplates.recapSystemPrompt()
        val userPrompt = PromptTemplates.recapUserPrompt(note, snapshot.lines, snapshot.cues, s.language.tag)
        return try {
            val result = geminiClient.recap(s.model, key, systemPrompt, userPrompt)
            if (result.ok) {
                val parsed = CueParser.parseRecap(result.text, plain)
                if (!parsed.isEmpty) parsed
                else CueParser.fallbackRecap(plain, "리캡 응답이 비어 있었어요.")
            } else {
                CueParser.fallbackRecap(plain, result.errorMessage ?: "리캡 요청에 실패했어요.")
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            CueParser.fallbackRecap(plain, t.message ?: "리캡 요청 중 오류가 났어요.")
        }
    }

    fun consumeEndedSessionId(): String? {
        val id = _live.value.endedSessionId ?: return null
        _live.update { it.copy(endedSessionId = null) }
        return id
    }

    fun deleteSession(id: String) {
        sessionStore.delete(id)
        showNotice("대화 기록을 삭제했어요.")
    }

    // ---------------------------------------------------------------- HUD · CXR-M

    /** 지금 대화 상태를 480×640 HUD 미리보기·CXR-M 전송에 쓸 형태로 만든다. */
    fun hudRenderState(state: LiveState = _live.value): HudRenderState {
        val tail = state.lines.takeLast(2).joinToString(" ") { it.text }
        val subtitle = buildString {
            if (tail.isNotBlank()) append(tail)
            if (state.partialText.isNotBlank()) {
                if (isNotEmpty()) append(' ')
                append(state.partialText)
            }
        }.trim()
        val cue = state.currentCue
        val footer = when {
            state.isRecapping -> "리캡 정리 중…"
            state.sampleMode && state.sessionActive -> "샘플 시뮬레이션"
            state.listening -> "● LIVE · 로키드 힌트"
            state.sessionActive -> "일시정지 · 로키드 힌트"
            else -> "로키드 힌트 · 대기 중"
        }
        return HudRenderState(
            live = state.sessionActive && state.listening,
            topic = if (state.sessionActive) {
                state.topic.ifBlank { state.sessionTitle.ifBlank { "대화 준비 중" } }
            } else {
                "대화 대기 중"
            },
            summary = state.aiSummary,
            cueCategory = cue?.category?.label.orEmpty(),
            cueText = cue?.summary.orEmpty(),
            cueDetail = cue?.detail.orEmpty(),
            subtitle = subtitle,
            cueVisible = cue != null,
            footer = footer,
        )
    }

    fun cxrOpenHud() {
        val config = cxrAuthConfig()
        val state = hudRenderState()
        val result = cxrAdapter.openHud(config, state, settings.value.hudFontScale)
        if (result.ok) {
            cxrPrevState = state
            showNotice("CXR-M HUD를 로키드 안경으로 보냈어요.")
        } else {
            showNotice(result.message, isError = true)
        }
    }

    fun cxrUpdateHud() {
        val config = cxrAuthConfig()
        val state = hudRenderState()
        val result = cxrAdapter.updateHud(config, cxrPrevState, state, settings.value.hudFontScale)
        if (result.ok) {
            cxrPrevState = state
            showNotice(result.message)
        } else {
            showNotice(result.message, isError = true)
        }
    }

    fun cxrCloseHud() {
        val config = cxrAuthConfig()
        val wasOpen = cxrAdapter.isHudOpen
        val status = cxrAdapter.closeHud(config)
        cxrPrevState = null
        if (wasOpen && status.connected) showNotice("CXR-M HUD를 닫았어요.")
        else showNotice("미연결 상태예요 · 닫을 CXR-M HUD가 없어요. 폰/HUD 미리보기만 동작합니다.")
    }

    /** HUD 화면이 열려 있고 실제로 연결된 경우에만 조용히 갱신한다. */
    fun syncCxrIfOpen(next: HudRenderState) {
        val config = cxrAuthConfig()
        if (!cxrAdapter.status(config).connected || !cxrAdapter.isHudOpen) return
        val prev = cxrPrevState
        val result = cxrAdapter.updateHud(config, prev, next, settings.value.hudFontScale)
        if (result.ok) {
            cxrPrevState = next
        } else {
            val now = System.currentTimeMillis()
            if (now - lastCxrErrorAt > 10_000L) {
                lastCxrErrorAt = now
                showNotice(result.message, isError = true)
            }
        }
    }

    // ---------------------------------------------------------------- CXR-M 인증 입력

    fun importSnLc(fileName: String, bytes: ByteArray) {
        if (bytes.isEmpty()) {
            showNotice("빈 파일이라 sn.lc로 저장하지 못했어요.", isError = true)
            return
        }
        val ok = settingsRepository.importSnLc(fileName, bytes)
        if (ok) showNotice("sn.lc 파일을 앱 전용 저장소에 보관했어요 · ${fileName.substringAfterLast('/').take(40)}")
        else showNotice("sn.lc 파일을 저장하지 못했어요.", isError = true)
    }

    fun removeSnLc() {
        settingsRepository.removeSnLc()
        showNotice("저장된 sn.lc를 삭제했어요.")
    }

    fun saveClientSecret(secret: String) {
        settingsRepository.setClientSecret(secret)
        if (secret.isBlank()) showNotice("CLIENT_SECRET을 삭제했어요.")
        else showNotice("CLIENT_SECRET을 저장했어요. 로컬(Keystore 암호화)에만 보관해요.")
    }

    fun clearClientSecret() = saveClientSecret("")

    fun saveDeviceMac(mac: String) {
        settingsRepository.setDeviceMac(mac)
    }

    override fun onCleared() {
        cueJob?.cancel()
        sampleJob?.cancel()
        speech.destroy()
        tts.shutdown()
        super.onCleared()
    }

    companion object {
        const val MIN_CUE_INTERVAL_MS = 3_500L
        const val CUE_ERROR_COOLDOWN_MS = 25_000L
        const val SAMPLE_TURN_INTERVAL_MS = 3_800L
    }
}
