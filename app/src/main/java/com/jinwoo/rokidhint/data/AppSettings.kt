package com.jinwoo.rokidhint.data

import android.content.Context
import android.content.SharedPreferences
import com.jinwoo.rokidhint.core.AppTheme
import com.jinwoo.rokidhint.core.CueCategory
import com.jinwoo.rokidhint.core.HudFontScale
import com.jinwoo.rokidhint.core.HudSpec
import com.jinwoo.rokidhint.core.InputDevice
import com.jinwoo.rokidhint.core.Secrets
import com.jinwoo.rokidhint.core.SpeechLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * 화면이 구독하는 설정값. API 키 · CLIENT_SECRET 원문은 여기 담지 않고
 * [configured] 여부와 마스킹 문자열만 노출한다.
 */
data class AppSettings(
    val theme: AppTheme = AppTheme.PREMIUM_DARK,
    val edgeSwipeBack: Boolean = true,
    val autoPopup: Boolean = true,
    val cueDurationSec: Int = HudSpec.DEFAULT_CUE_DURATION_SEC,
    val enabledCategories: Set<CueCategory> = CueCategory.entries.toSet(),
    val hudFontScale: HudFontScale = HudFontScale.NORMAL,
    val hudBrightness: Float = 0.9f,
    val ttsEnabled: Boolean = false,
    val language: SpeechLanguage = SpeechLanguage.KOREAN,
    val inputDevice: InputDevice = InputDevice.PHONE,
    val showTranscript: Boolean = true,
    val model: String = HudSpec.DEFAULT_MODEL,
    val geminiKeyConfigured: Boolean = false,
    val maskedGeminiKey: String = "",
    val snLcName: String = "",
    val snLcSizeBytes: Long = 0L,
    val clientSecretConfigured: Boolean = false,
    val maskedClientSecret: String = "",
    val deviceMac: String = "",
) {
    val hasGeminiKey: Boolean get() = geminiKeyConfigured
    val hasSnLc: Boolean get() = snLcName.isNotBlank()
    val cxrAuthConfigured: Boolean get() = hasSnLc && clientSecretConfigured
    val isCustomModel: Boolean get() = model.trim() != HudSpec.DEFAULT_MODEL
}

class SettingsRepository(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 복호화된 비밀 값은 메모리에만 둔다. */
    private var geminiKey: String = ""
    private var clientSecret: String = ""

    private val _settings = MutableStateFlow(loadInitial())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadInitial(): AppSettings {
        geminiKey = decryptPref(KEY_GEMINI_KEY)
        clientSecret = decryptPref(KEY_CLIENT_SECRET)
        return rebuild()
    }

    fun apiKey(): String = geminiKey

    fun clientSecret(): String = clientSecret

    fun setGeminiKey(rawKey: String) {
        val clean = rawKey.trim()
        geminiKey = clean
        val stored = if (clean.isEmpty()) "" else SecretCipher.encrypt(clean)
        prefs.edit().putString(KEY_GEMINI_KEY, stored).apply()
        publish()
    }

    fun clearGeminiKey() {
        setGeminiKey("")
    }

    fun setClientSecret(raw: String) {
        val clean = raw.trim()
        clientSecret = clean
        val stored = if (clean.isEmpty()) "" else SecretCipher.encrypt(clean)
        prefs.edit().putString(KEY_CLIENT_SECRET, stored).apply()
        publish()
    }

    fun clearClientSecret() {
        setClientSecret("")
    }

    fun setDeviceMac(raw: String) {
        prefs.edit().putString(KEY_DEVICE_MAC, raw.trim().take(32)).apply()
        publish()
    }

    /** sn.lc 인증 파일을 앱 전용 저장소(filesDir/cxr/sn.lc)에 복사한다. 내용은 로그에 남기지 않는다. */
    fun importSnLc(fileName: String, bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        return runCatching {
            val dir = File(appContext.filesDir, CXR_DIR).apply { mkdirs() }
            File(dir, SN_LC_FILE).writeBytes(bytes)
            val cleanName = fileName.substringAfterLast('/').trim().take(80).ifBlank { "sn.lc" }
            prefs.edit()
                .putString(KEY_SN_LC_NAME, cleanName)
                .putLong(KEY_SN_LC_SIZE, bytes.size.toLong())
                .apply()
            publish()
            true
        }.getOrDefault(false)
    }

    fun removeSnLc() {
        runCatching { File(File(appContext.filesDir, CXR_DIR), SN_LC_FILE).delete() }
        prefs.edit().remove(KEY_SN_LC_NAME).remove(KEY_SN_LC_SIZE).apply()
        publish()
    }

    fun snLcFile(): File = File(File(appContext.filesDir, CXR_DIR), SN_LC_FILE)

    fun setTheme(theme: AppTheme) = putString(KEY_THEME, theme.id)
    fun setEdgeSwipeBack(enabled: Boolean) = putBoolean(KEY_EDGE_SWIPE, enabled)
    fun setAutoPopup(enabled: Boolean) = putBoolean(KEY_AUTO_POPUP, enabled)

    fun setCueDuration(seconds: Int) {
        val clean = seconds.coerceIn(HudSpec.MIN_CUE_DURATION_SEC, HudSpec.MAX_CUE_DURATION_SEC)
        prefs.edit().putInt(KEY_CUE_DURATION, clean).apply()
        publish()
    }

    fun setCategoryEnabled(category: CueCategory, enabled: Boolean) {
        val current = _settings.value.enabledCategories.toMutableSet()
        if (enabled) current.add(category) else current.remove(category)
        saveCategories(current)
    }

    fun setEnabledCategories(categories: Set<CueCategory>) = saveCategories(categories)

    private fun saveCategories(categories: Set<CueCategory>) {
        prefs.edit().putString(KEY_CATEGORIES, categories.joinToString(",") { it.id }).apply()
        publish()
    }

    fun setHudFontScale(scale: HudFontScale) = putString(KEY_HUD_FONT, scale.id)

    fun setHudBrightness(value: Float) {
        prefs.edit().putFloat(KEY_HUD_BRIGHTNESS, value.coerceIn(0.25f, 1f)).apply()
        publish()
    }

    fun setTtsEnabled(enabled: Boolean) = putBoolean(KEY_TTS, enabled)
    fun setLanguage(language: SpeechLanguage) = putString(KEY_LANGUAGE, language.id)
    fun setInputDevice(device: InputDevice) = putString(KEY_INPUT_DEVICE, device.id)
    fun setShowTranscript(show: Boolean) = putBoolean(KEY_SHOW_TRANSCRIPT, show)

    fun setModel(rawModel: String) {
        val clean = rawModel.trim().take(80)
        prefs.edit().putString(KEY_MODEL, clean).apply()
        publish()
    }

    private fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
        publish()
    }

    private fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
        publish()
    }

    private fun decryptPref(key: String): String {
        val stored = prefs.getString(key, "").orEmpty()
        return if (stored.isBlank()) "" else SecretCipher.decrypt(stored)
    }

    private fun publish() {
        _settings.value = rebuild()
    }

    private fun rebuild(): AppSettings {
        val enabled = if (prefs.contains(KEY_CATEGORIES)) {
            val ids = prefs.getString(KEY_CATEGORIES, "").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
            ids.mapNotNull { id -> CueCategory.entries.firstOrNull { it.id == id } }.toSet()
        } else {
            CueCategory.entries.toSet()
        }
        val model = prefs.getString(KEY_MODEL, "").orEmpty().trim().ifBlank { HudSpec.DEFAULT_MODEL }
        val duration = prefs.getInt(KEY_CUE_DURATION, HudSpec.DEFAULT_CUE_DURATION_SEC)
            .coerceIn(HudSpec.MIN_CUE_DURATION_SEC, HudSpec.MAX_CUE_DURATION_SEC)
        return AppSettings(
            theme = AppTheme.fromId(prefs.getString(KEY_THEME, AppTheme.PREMIUM_DARK.id)),
            edgeSwipeBack = prefs.getBoolean(KEY_EDGE_SWIPE, true),
            autoPopup = prefs.getBoolean(KEY_AUTO_POPUP, true),
            cueDurationSec = duration,
            enabledCategories = enabled,
            hudFontScale = HudFontScale.fromId(prefs.getString(KEY_HUD_FONT, HudFontScale.NORMAL.id)),
            hudBrightness = prefs.getFloat(KEY_HUD_BRIGHTNESS, 0.9f).coerceIn(0.25f, 1f),
            ttsEnabled = prefs.getBoolean(KEY_TTS, false),
            language = SpeechLanguage.fromId(prefs.getString(KEY_LANGUAGE, SpeechLanguage.KOREAN.id)),
            inputDevice = InputDevice.fromId(prefs.getString(KEY_INPUT_DEVICE, InputDevice.PHONE.id)),
            showTranscript = prefs.getBoolean(KEY_SHOW_TRANSCRIPT, true),
            model = model,
            geminiKeyConfigured = Secrets.isConfigured(geminiKey),
            maskedGeminiKey = Secrets.mask(geminiKey),
            snLcName = prefs.getString(KEY_SN_LC_NAME, "").orEmpty(),
            snLcSizeBytes = prefs.getLong(KEY_SN_LC_SIZE, 0L),
            clientSecretConfigured = Secrets.isConfigured(clientSecret),
            maskedClientSecret = Secrets.mask(clientSecret),
            deviceMac = prefs.getString(KEY_DEVICE_MAC, "").orEmpty(),
        )
    }

    companion object {
        private const val PREFS_NAME = "rokid_hint_settings"
        private const val KEY_THEME = "theme"
        private const val KEY_EDGE_SWIPE = "edge_swipe_back"
        private const val KEY_AUTO_POPUP = "auto_popup"
        private const val KEY_CUE_DURATION = "cue_duration_sec"
        private const val KEY_CATEGORIES = "enabled_categories"
        private const val KEY_HUD_FONT = "hud_font_scale"
        private const val KEY_HUD_BRIGHTNESS = "hud_brightness"
        private const val KEY_TTS = "tts_enabled"
        private const val KEY_LANGUAGE = "speech_language"
        private const val KEY_INPUT_DEVICE = "input_device"
        private const val KEY_SHOW_TRANSCRIPT = "show_transcript"
        private const val KEY_MODEL = "gemini_model"
        private const val KEY_GEMINI_KEY = "gemini_api_key"
        private const val KEY_SN_LC_NAME = "sn_lc_name"
        private const val KEY_SN_LC_SIZE = "sn_lc_size"
        private const val KEY_CLIENT_SECRET = "cxr_client_secret"
        private const val KEY_DEVICE_MAC = "cxr_device_mac"

        const val CXR_DIR = "cxr"
        const val SN_LC_FILE = "sn.lc"
    }
}
