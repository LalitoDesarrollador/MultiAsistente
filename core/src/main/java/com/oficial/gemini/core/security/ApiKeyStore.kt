package com.oficial.gemini.core.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the user's own Gemini API key encrypted with a non-exportable Android Keystore key.
 *
 * This protects the key at rest on a normal device. It cannot make a client-side credential
 * impossible to recover on a rooted or otherwise compromised device.
 */
class ApiKeyStore(context: Context, preferencesName: String = PREFERENCES_NAME) {
    private val preferences = context.applicationContext.getSharedPreferences(
        preferencesName,
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun save(apiKey: String) {
        val normalized = apiKey.trim()
        require(normalized.isNotEmpty()) { "La API key no puede estar vacía." }

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val ciphertext = cipher.doFinal(normalized.toByteArray(StandardCharsets.UTF_8))

        check(preferences.edit()
            .putString(FIELD_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .putString(FIELD_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .commit()) { "No se pudo guardar la API key de forma segura." }
    }

    @Synchronized
    fun load(): String? {
        val encodedCiphertext = preferences.getString(FIELD_CIPHERTEXT, null) ?: return null
        val encodedIv = preferences.getString(FIELD_IV, null) ?: return null

        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            cipher.init(
                Cipher.DECRYPT_MODE,
                KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                    .getKey(KEY_ALIAS, null) as SecretKey,
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            )
            val plaintext = cipher.doFinal(Base64.decode(encodedCiphertext, Base64.NO_WRAP))
            String(plaintext, StandardCharsets.UTF_8)
        }.getOrElse {
            // A transient Keystore failure must never destroy the saved credential.
            // Explicit clear/save remain the only operations that replace it.
            null
        }
    }

    @Synchronized
    fun clear() {
        preferences.edit().clear().commit()
    }

    // Presence is cheap and must not be confused with temporary Keystore availability.
    fun hasKey(): Boolean = preferences.contains(FIELD_CIPHERTEXT) && preferences.contains(FIELD_IV)

    /** Android guarda [listener] con una referencia débil: quien escucha debe conservarlo. */
    fun listen(listener: SharedPreferences.OnSharedPreferenceChangeListener) = preferences.registerOnSharedPreferenceChangeListener(listener)
    fun unlisten(listener: SharedPreferences.OnSharedPreferenceChangeListener) = preferences.unregisterOnSharedPreferenceChangeListener(listener)

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "gemini_assistant_user_api_key"
        const val PREFERENCES_NAME = "gemini_secure_credentials"
        const val FIELD_CIPHERTEXT = "api_key_ciphertext"
        const val FIELD_IV = "api_key_iv"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_LENGTH_BITS = 128
    }
}
