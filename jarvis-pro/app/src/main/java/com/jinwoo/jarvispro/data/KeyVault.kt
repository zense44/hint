package com.jinwoo.jarvispro.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Gemini API 키 보관소.
 *
 * v6.0: Android Keystore의 AES-256-GCM 키로 암호화해 SharedPreferences에 저장한다.
 * (v5.2가 쓰던 deprecated `androidx.security:security-crypto` 의존을 없애고 표준 Keystore API로 직접 구현.)
 * Keystore를 쓸 수 없는 기기에서는 평문으로 저장하되 [isEncryptedStorage]가 false가 되어
 * 설정 화면에 "평문 저장됨" 경고가 뜬다.
 */
class KeyVault(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedKey: String? = null

    @Volatile
    private var cacheLoaded = false

    fun saveKey(apiKey: String): Boolean {
        val encrypted = runCatching {
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val cipherText = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
            val combined = cipher.iv + cipherText
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.onFailure { Log.w(TAG, "API 키 암호화 실패: ${it.message}") }.getOrNull()

        val editor = prefs.edit()
        if (encrypted != null) {
            editor.putString(KEY_CIPHERTEXT, encrypted)
                .putBoolean(KEY_ENCRYPTED, true)
                .remove(KEY_PLAINTEXT)
        } else {
            editor.putString(KEY_PLAINTEXT, apiKey)
                .putBoolean(KEY_ENCRYPTED, false)
                .remove(KEY_CIPHERTEXT)
        }
        editor.apply()
        cachedKey = apiKey
        cacheLoaded = true
        return encrypted != null
    }

    fun loadKey(): String? {
        if (cacheLoaded) return cachedKey
        val key = readFromDisk()
        cachedKey = key
        cacheLoaded = true
        return key
    }

    private fun readFromDisk(): String? {
        val cipherText = prefs.getString(KEY_CIPHERTEXT, null)
        if (!cipherText.isNullOrEmpty()) {
            val decrypted = runCatching {
                val combined = Base64.decode(cipherText, Base64.NO_WRAP)
                if (combined.size <= IV_LENGTH) return@runCatching null
                val iv = combined.copyOfRange(0, IV_LENGTH)
                val body = combined.copyOfRange(IV_LENGTH, combined.size)
                val key = getOrCreateSecretKey()
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                String(cipher.doFinal(body), Charsets.UTF_8)
            }.onFailure { Log.w(TAG, "API 키 복호화 실패: ${it.message}") }.getOrNull()
            if (!decrypted.isNullOrEmpty()) return decrypted
            // 암호문이 깨졌으면(기기 키 초기화 등) 평문 폴백이 있으면 그걸 쓴다.
        }
        val plain = prefs.getString(KEY_PLAINTEXT, null)
        return plain?.takeIf { it.isNotEmpty() }
    }

    fun isEncryptedStorage(): Boolean =
        prefs.getBoolean(KEY_ENCRYPTED, false) && !prefs.getString(KEY_CIPHERTEXT, null).isNullOrEmpty()

    fun clear() {
        prefs.edit().clear().apply()
        cachedKey = null
        cacheLoaded = true
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val TAG = "KeyVault"
        private const val PREFS_NAME = "jarvis_secure"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "jarvis_pro_api_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
        private const val KEY_CIPHERTEXT = "api_key_ct"
        private const val KEY_PLAINTEXT = "api_key_plain"
        private const val KEY_ENCRYPTED = "api_key_encrypted"
    }
}
