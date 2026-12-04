package com.example.chat

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object ApiKeyManager {
    private const val PREFS_NAME = "hamgam_gemini_prefs"
    private const val KEY_CUSTOM_API_KEY = "custom_gemini_api_key" // Legacy key for Gemini
    private const val KEY_SELECTED_PROVIDER = "selected_ai_provider"
    private const val PREFIX_API_KEY = "api_key_"
    private const val PREFIX_BASE_URL = "base_url_"
    private const val PREFIX_MODEL = "model_"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "hamgam_api_key_master"
    private const val ENC_PREFIX = "enc:v1:"
    private const val GCM_TAG_BITS = 128

    private fun getOrCreateSecretKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encryptKey(plainText: String): String {
        val secretKey = getOrCreateSecretKey() ?: return plainText
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val encBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val encB64 = Base64.encodeToString(encBytes, Base64.NO_WRAP)
            "$ENC_PREFIX$ivB64:$encB64"
        } catch (_: Exception) {
            plainText
        }
    }

    private fun decryptKey(stored: String): String {
        if (!stored.startsWith(ENC_PREFIX)) return stored
        val secretKey = getOrCreateSecretKey() ?: return ""
        return try {
            val payload = stored.removePrefix(ENC_PREFIX)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Returns the currently active AI provider (defaults to GEMINI).
     */
    fun getSelectedProvider(context: Context): AiProvider {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val providerId = prefs.getString(KEY_SELECTED_PROVIDER, AiProvider.GEMINI.id) ?: AiProvider.GEMINI.id
        return AiProvider.fromId(providerId)
    }

    /**
     * Saves the selected AI provider.
     */
    fun saveSelectedProvider(context: Context, provider: AiProvider) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SELECTED_PROVIDER, provider.id).apply()
    }

    /**
     * Returns the API key for the given provider (or current provider by default).
     * Starts strictly EMPTY by default.
     * Preserves backwards compatibility with legacy custom_gemini_api_key.
     */
    fun getApiKey(context: Context, provider: AiProvider = getSelectedProvider(context)): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawProviderKey = prefs.getString(PREFIX_API_KEY + provider.id, null)?.trim()
        if (!rawProviderKey.isNullOrBlank()) {
            val decrypted = decryptKey(rawProviderKey).trim()
            if (!rawProviderKey.startsWith(ENC_PREFIX) && decrypted.isNotBlank()) {
                saveApiKey(context, decrypted, provider)
            }
            return decrypted
        }
        // Fallback for Gemini to the legacy pref key
        if (provider == AiProvider.GEMINI) {
            val rawLegacy = prefs.getString(KEY_CUSTOM_API_KEY, "")?.trim() ?: ""
            if (rawLegacy.isNotBlank()) {
                val decrypted = decryptKey(rawLegacy).trim()
                if (!rawLegacy.startsWith(ENC_PREFIX) && decrypted.isNotBlank()) {
                    saveApiKey(context, decrypted, provider)
                }
                return decrypted
            }
        }
        return ""
    }

    /**
     * Saves the API key for the given provider (or current provider by default).
     */
    fun saveApiKey(context: Context, apiKey: String, provider: AiProvider = getSelectedProvider(context)) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleanKey = apiKey.trim()
        val editor = prefs.edit()
        val keyName = PREFIX_API_KEY + provider.id
        if (cleanKey.isBlank()) {
            editor.remove(keyName)
            if (provider == AiProvider.GEMINI) {
                editor.remove(KEY_CUSTOM_API_KEY)
            }
        } else {
            val encrypted = encryptKey(cleanKey)
            editor.putString(keyName, encrypted)
            if (provider == AiProvider.GEMINI) {
                editor.putString(KEY_CUSTOM_API_KEY, encrypted)
            }
        }
        editor.apply()
    }

    /**
     * Clears the API key for the given provider.
     */
    fun clearApiKey(context: Context, provider: AiProvider = getSelectedProvider(context)) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit().remove(PREFIX_API_KEY + provider.id)
        if (provider == AiProvider.GEMINI) {
            editor.remove(KEY_CUSTOM_API_KEY)
        }
        editor.apply()
    }

    /**
     * Checks if the API key is configured.
     * Note: CUSTOM provider might work with empty key if local Ollama server doesn't need auth.
     */
    fun isKeyConfigured(context: Context, provider: AiProvider = getSelectedProvider(context)): Boolean {
        if (provider == AiProvider.OPENAI_COMPATIBLE) {
            return getApiKey(context, provider).isNotBlank() || getBaseUrl(context, provider).isNotBlank()
        }
        return getApiKey(context, provider).isNotBlank()
    }

    /**
     * Gets the base URL for the given provider (user-configured or default).
     */
    fun getBaseUrl(context: Context, provider: AiProvider = getSelectedProvider(context)): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val custom = prefs.getString(PREFIX_BASE_URL + provider.id, null)?.trim()
        return if (!custom.isNullOrBlank()) custom else provider.defaultBaseUrl
    }

    fun saveBaseUrl(context: Context, url: String, provider: AiProvider = getSelectedProvider(context)) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleanUrl = url.trim()
        val editor = prefs.edit()
        val keyName = PREFIX_BASE_URL + provider.id
        if (cleanUrl.isBlank() || cleanUrl == provider.defaultBaseUrl) {
            editor.remove(keyName)
        } else {
            editor.putString(keyName, cleanUrl)
        }
        editor.apply()
    }

    /**
     * Gets the model name for the given provider (user-configured or default).
     */
    fun getModel(context: Context, provider: AiProvider = getSelectedProvider(context)): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val custom = prefs.getString(PREFIX_MODEL + provider.id, null)?.trim()
        return if (!custom.isNullOrBlank()) custom else provider.defaultModel
    }

    fun saveModel(context: Context, model: String, provider: AiProvider = getSelectedProvider(context)) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleanModel = model.trim()
        val editor = prefs.edit()
        val keyName = PREFIX_MODEL + provider.id
        if (cleanModel.isBlank() || cleanModel == provider.defaultModel) {
            editor.remove(keyName)
        } else {
            editor.putString(keyName, cleanModel)
        }
        editor.apply()
    }
}

