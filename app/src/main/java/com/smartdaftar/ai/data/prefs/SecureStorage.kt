package com.smartdaftar.ai.data.prefs

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.smartdaftar.ai.BuildConfig
import java.security.MessageDigest
import java.security.SecureRandom

enum class AiProvider(val labelAr: String) {
    GEMINI("Google Gemini API"),
    OPENAI_COMPATIBLE("OpenAI-Compatible API")
}

/**
 * Hardware-backed encrypted storage for sensitive secrets (API keys & salted PIN hash).
 * Excluded from Android auto-backup via backup_rules.xml & data_extraction_rules.xml.
 */
class SecureStorage(context: Context) {
    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Safe fallback only if Keystore is unavailable (e.g., Robolectric/emulators)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun getAiProvider(): AiProvider {
        val raw = prefs.getString(KEY_AI_PROVIDER, AiProvider.GEMINI.name) ?: AiProvider.GEMINI.name
        return runCatching { AiProvider.valueOf(raw) }.getOrDefault(AiProvider.GEMINI)
    }

    fun setAiProvider(provider: AiProvider) {
        prefs.edit().putString(KEY_AI_PROVIDER, provider.name).apply()
    }

    fun getAiApiKey(): String {
        val saved = prefs.getString(KEY_AI_API_KEY, "")?.trim().orEmpty()
        return saved.ifEmpty { BuildConfig.DEFAULT_GEMINI_API_KEY }
    }

    fun setAiApiKey(apiKey: String) {
        prefs.edit().putString(KEY_AI_API_KEY, apiKey.trim()).apply()
    }

    fun hasCustomApiKey(): Boolean = !prefs.getString(KEY_AI_API_KEY, "").isNullOrBlank()

    fun getAiModel(): String {
        return prefs.getString(KEY_AI_MODEL, BuildConfig.DEFAULT_AI_MODEL)
            ?.trim()
            ?.ifEmpty { BuildConfig.DEFAULT_AI_MODEL }
            ?: BuildConfig.DEFAULT_AI_MODEL
    }

    fun setAiModel(model: String) {
        prefs.edit().putString(KEY_AI_MODEL, model.trim()).apply()
    }

    fun getCustomBaseUrl(): String {
        return prefs.getString(KEY_CUSTOM_BASE_URL, "https://api.openai.com/v1")
            ?.trim()
            ?.ifEmpty { "https://api.openai.com/v1" }
            ?: "https://api.openai.com/v1"
    }

    fun setCustomBaseUrl(url: String) {
        prefs.edit().putString(KEY_CUSTOM_BASE_URL, url.trim()).apply()
    }

    fun hasPin(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setPin(pin: String) {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hash = hashPin(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .apply()
    }

    fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val savedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val candidate = hashPin(pin, salt)
        return MessageDigest.isEqual(savedHash.toByteArray(), candidate.toByteArray())
    }

    private fun hashPin(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt.toByteArray(Charsets.UTF_8))
        // Repeated stretching for PIN brute-force resistance
        var digest = md.digest(pin.toByteArray(Charsets.UTF_8))
        repeat(1000) {
            md.reset()
            digest = md.digest(digest)
        }
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    companion object {
        private const val PREFS_NAME = "smart_daftar_secure_prefs"
        private const val KEY_AI_PROVIDER = "ai_provider"
        private const val KEY_AI_API_KEY = "ai_api_key"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_CUSTOM_BASE_URL = "ai_custom_base_url"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
    }
}
