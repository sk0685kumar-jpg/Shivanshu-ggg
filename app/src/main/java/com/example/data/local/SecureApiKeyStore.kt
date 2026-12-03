package com.example.data.local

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

private const val TAG = "SecureApiKeyStore"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "shivam_iaio_api_key_aes"
private const val PREFS_NAME = "shivam_secure_key_prefs"
private const val PREF_ENCRYPTED_KEY = "encrypted_gemini_api_key"
private const val PREF_USE_CUSTOM = "use_custom_api_key"
private const val PREF_CUSTOM_MODEL = "custom_gemini_model"
private const val DEFAULT_CUSTOM_MODEL = "gemini-2.5-flash"

data class ApiKeyConfig(
    val useCustomKey: Boolean = false,
    val apiKey: String = "",
    val customModel: String = DEFAULT_CUSTOM_MODEL
) {
    val isCustomActive: Boolean
        get() = useCustomKey && apiKey.isNotBlank()

    val maskedKey: String
        get() = when {
            apiKey.isBlank() -> ""
            apiKey.length <= 8 -> "••••••••"
            else -> "${apiKey.take(4)}••••••${apiKey.takeLast(4)}"
        }
}

class SecureApiKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun loadConfig(): ApiKeyConfig {
        val useCustom = prefs.getBoolean(PREF_USE_CUSTOM, false)
        val model = prefs.getString(PREF_CUSTOM_MODEL, DEFAULT_CUSTOM_MODEL)
            ?.ifBlank { DEFAULT_CUSTOM_MODEL }
            ?: DEFAULT_CUSTOM_MODEL
        val encrypted = prefs.getString(PREF_ENCRYPTED_KEY, null)
        val decrypted = if (!encrypted.isNullOrBlank()) decrypt(encrypted) else ""
        return ApiKeyConfig(
            useCustomKey = useCustom && decrypted.isNotBlank(),
            apiKey = decrypted,
            customModel = model
        )
    }

    fun saveConfig(useCustomKey: Boolean, rawApiKey: String, customModel: String): ApiKeyConfig {
        val cleanKey = rawApiKey.trim()
        val cleanModel = customModel.trim().ifBlank { DEFAULT_CUSTOM_MODEL }
        val encrypted = if (cleanKey.isNotBlank()) encrypt(cleanKey) else ""

        prefs.edit()
            .putBoolean(PREF_USE_CUSTOM, useCustomKey && cleanKey.isNotBlank())
            .putString(PREF_CUSTOM_MODEL, cleanModel)
            .putString(PREF_ENCRYPTED_KEY, encrypted)
            .apply()

        return ApiKeyConfig(
            useCustomKey = useCustomKey && cleanKey.isNotBlank(),
            apiKey = cleanKey,
            customModel = cleanModel
        )
    }

    fun clearKey(): ApiKeyConfig {
        prefs.edit()
            .putBoolean(PREF_USE_CUSTOM, false)
            .remove(PREF_ENCRYPTED_KEY)
            .apply()
        val model = prefs.getString(PREF_CUSTOM_MODEL, DEFAULT_CUSTOM_MODEL) ?: DEFAULT_CUSTOM_MODEL
        return ApiKeyConfig(useCustomKey = false, apiKey = "", customModel = model)
    }

    private fun getOrCreateKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                KEYSTORE_PROVIDER
            )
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
        } catch (e: Exception) {
            Log.w(TAG, "AndroidKeyStore unavailable in this environment: ${e.message}")
            null
        }
    }

    private fun encrypt(plainText: String): String {
        return try {
            val key = getOrCreateKey()
            if (key == null) {
                return "PLAIN_B64:" + Base64.encodeToString(
                    plainText.toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP
                )
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            "GCM:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e(TAG, "Encryption failed", e)
            ""
        }
    }

    private fun decrypt(stored: String): String {
        return try {
            when {
                stored.startsWith("PLAIN_B64:") -> {
                    val bytes = Base64.decode(stored.removePrefix("PLAIN_B64:"), Base64.NO_WRAP)
                    String(bytes, Charsets.UTF_8)
                }
                stored.startsWith("GCM:") -> {
                    val key = getOrCreateKey() ?: return ""
                    val combined = Base64.decode(stored.removePrefix("GCM:"), Base64.NO_WRAP)
                    val ivLen = combined[0].toInt() and 0xFF
                    val iv = combined.copyOfRange(1, 1 + ivLen)
                    val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                    String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
                }
                else -> ""
            }
        } catch (e: Exception) {
            Log.e(TAG, "Decryption failed", e)
            ""
        }
    }
}
