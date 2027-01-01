package com.jinwoo.jarvispro

import android.content.Context
import com.jinwoo.jarvispro.data.DiagLog
import com.jinwoo.jarvispro.data.SettingsStore
import com.jinwoo.jarvispro.net.GeminiClient
import com.jinwoo.jarvispro.voice.VoiceEngine

/** 앱 전역 싱글턴: 설정·진단 로그·Gemini 클라이언트·음성 엔진. */
object JarvisRuntime {
    private val lock = Any()

    @Volatile
    private var ready = false

    lateinit var settings: SettingsStore
        private set
    lateinit var diag: DiagLog
        private set
    lateinit var client: GeminiClient
        private set
    lateinit var engine: VoiceEngine
        private set

    fun init(context: Context) {
        if (ready) return
        synchronized(lock) {
            if (ready) return
            val app = context.applicationContext
            val settingsStore = SettingsStore(app)
            val diagLog = DiagLog(app) { settingsStore.snapshot.value.diagExcludeSensitive }
            val geminiClient = GeminiClient()
            settings = settingsStore
            diag = diagLog
            client = geminiClient
            engine = VoiceEngine(app, settingsStore, diagLog, geminiClient)
            ready = true
        }
    }
}
