package com.jinwoo.jarvispro.data

import android.content.Context
import androidx.core.content.edit
import com.jinwoo.jarvispro.core.ApiKeyAction
import com.jinwoo.jarvispro.core.GeminiModels
import com.jinwoo.jarvispro.core.JarvisPalette
import com.jinwoo.jarvispro.core.JarvisPalettes
import com.jinwoo.jarvispro.core.SettingsPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 설정 화면이 읽는 현재 값 묶음. */
data class SettingsSnapshot(
    val hasApiKey: Boolean = false,
    val apiKeyMasked: String = "없음",
    val apiKeyEncrypted: Boolean = false,
    val model: String = GeminiModels.DEFAULT_MODEL,
    val ttsVoice: String? = null,
    val ttsSpeed: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val losslessOriginal: Boolean = true,
    val noWakeRouter: Boolean = true,
    val conversationDnd: Boolean = false,
    val audioOnlyPowerSave: Boolean = false,
    val levelDefaultOn: Boolean = false,
    val alwaysOnService: Boolean = false,
    val monochromeTheme: Boolean = false,
    val diagExcludeSensitive: Boolean = true,
) {
    val palette: JarvisPalette
        get() = if (monochromeTheme) JarvisPalettes.MONOCHROME_DARK else JarvisPalettes.PASTEL_PINK_DARK
}

sealed interface ApiKeySaveResult {
    data class Saved(val encrypted: Boolean) : ApiKeySaveResult
    data object KeptExisting : ApiKeySaveResult
    data class Rejected(val reason: String) : ApiKeySaveResult
}

/** SharedPreferences + KeyVault 기반 설정 저장소. 값이 바뀔 때마다 [snapshot]이 갱신된다. */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val vault = KeyVault(context.applicationContext)

    private val _snapshot = MutableStateFlow(readSnapshot())
    val snapshot: StateFlow<SettingsSnapshot> = _snapshot

    init {
        migrateLegacyModelIfNeeded()
    }

    /** v6.0.1: 앱 시작 시 저장된 gemini-2.5-* 모델을 새 기본 모델로 자동 이전한다. */
    private fun migrateLegacyModelIfNeeded() {
        val stored = prefs.getString(KEY_MODEL, null)
        val migrated = GeminiModels.migrateLegacy(stored) ?: return
        prefs.edit { putString(KEY_MODEL, migrated) }
        _snapshot.value = readSnapshot()
    }

    fun refresh() {
        _snapshot.value = readSnapshot()
    }

    private fun readSnapshot(): SettingsSnapshot {
        val key = vault.loadKey()
        return SettingsSnapshot(
            hasApiKey = !key.isNullOrEmpty(),
            apiKeyMasked = SettingsPolicy.maskKey(key),
            apiKeyEncrypted = vault.isEncryptedStorage(),
            model = GeminiModels.orDefault(prefs.getString(KEY_MODEL, null)),
            ttsVoice = prefs.getString(KEY_TTS_VOICE, null)?.takeIf { it.isNotEmpty() },
            ttsSpeed = prefs.getFloat(KEY_TTS_SPEED, 1.0f),
            ttsPitch = prefs.getFloat(KEY_TTS_PITCH, 1.0f),
            losslessOriginal = prefs.getBoolean(KEY_LOSSLESS, true),
            noWakeRouter = prefs.getBoolean(KEY_NO_WAKE_ROUTER, true),
            conversationDnd = prefs.getBoolean(KEY_CONVERSATION_DND, false),
            audioOnlyPowerSave = prefs.getBoolean(KEY_AUDIO_ONLY, false),
            levelDefaultOn = prefs.getBoolean(KEY_LEVEL_DEFAULT, false),
            alwaysOnService = prefs.getBoolean(KEY_ALWAYS_ON_SERVICE, false),
            monochromeTheme = prefs.getBoolean(KEY_MONOCHROME, false),
            diagExcludeSensitive = prefs.getBoolean(KEY_DIAG_EXCLUDE, true),
        )
    }

    // ---- Gemini API 키 ----
    fun apiKey(): String? = vault.loadKey()

    fun saveApiKey(rawInput: String): ApiKeySaveResult {
        return when (val action = SettingsPolicy.resolveApiKeyInput(vault.loadKey(), rawInput)) {
            ApiKeyAction.KeepExisting -> ApiKeySaveResult.KeptExisting
            is ApiKeyAction.Reject -> ApiKeySaveResult.Rejected(action.reason)
            is ApiKeyAction.Save -> {
                val encrypted = vault.saveKey(action.key)
                refresh()
                ApiKeySaveResult.Saved(encrypted)
            }
        }
    }

    fun clearApiKey() {
        vault.clear()
        refresh()
    }

    // ---- 모델 ----
    var model: String
        get() = GeminiModels.orDefault(prefs.getString(KEY_MODEL, null))
        set(value) {
            val normalized = GeminiModels.normalize(value) ?: return
            prefs.edit { putString(KEY_MODEL, normalized) }
            refresh()
        }

    // ---- TTS ----
    fun setTtsVoice(name: String?) {
        prefs.edit { if (name.isNullOrEmpty()) remove(KEY_TTS_VOICE) else putString(KEY_TTS_VOICE, name) }
        refresh()
    }

    fun setTtsSpeed(value: Float) {
        prefs.edit { putFloat(KEY_TTS_SPEED, value.coerceIn(0.5f, 2.0f)) }
        refresh()
    }

    fun setTtsPitch(value: Float) {
        prefs.edit { putFloat(KEY_TTS_PITCH, value.coerceIn(0.5f, 2.0f)) }
        refresh()
    }

    // ---- 토글들 ----
    fun setLosslessOriginal(value: Boolean) = putBooleanAndRefresh(KEY_LOSSLESS, value)
    fun setNoWakeRouter(value: Boolean) = putBooleanAndRefresh(KEY_NO_WAKE_ROUTER, value)
    fun setConversationDnd(value: Boolean) = putBooleanAndRefresh(KEY_CONVERSATION_DND, value)
    fun setAudioOnlyPowerSave(value: Boolean) = putBooleanAndRefresh(KEY_AUDIO_ONLY, value)
    fun setLevelDefaultOn(value: Boolean) = putBooleanAndRefresh(KEY_LEVEL_DEFAULT, value)
    fun setAlwaysOnService(value: Boolean) = putBooleanAndRefresh(KEY_ALWAYS_ON_SERVICE, value)
    fun setMonochromeTheme(value: Boolean) = putBooleanAndRefresh(KEY_MONOCHROME, value)
    fun setDiagExcludeSensitive(value: Boolean) = putBooleanAndRefresh(KEY_DIAG_EXCLUDE, value)

    private fun putBooleanAndRefresh(key: String, value: Boolean) {
        prefs.edit { putBoolean(key, value) }
        refresh()
    }

    companion object {
        private const val PREFS_NAME = "jarvis_settings"
        private const val KEY_MODEL = "gemini_model_name"
        private const val KEY_TTS_VOICE = "tts_voice"
        private const val KEY_TTS_SPEED = "tts_speed"
        private const val KEY_TTS_PITCH = "tts_pitch"
        private const val KEY_LOSSLESS = "lossless_original_enabled"
        private const val KEY_NO_WAKE_ROUTER = "no_wake_router_enabled"
        private const val KEY_CONVERSATION_DND = "conversation_dnd_enabled"
        private const val KEY_AUDIO_ONLY = "audio_only_power_save_enabled"
        private const val KEY_LEVEL_DEFAULT = "level_default_on"
        private const val KEY_ALWAYS_ON_SERVICE = "always_on_service_enabled"
        private const val KEY_MONOCHROME = "monochrome_theme_enabled"
        private const val KEY_DIAG_EXCLUDE = "diag_exclude_sensitive"
    }
}
