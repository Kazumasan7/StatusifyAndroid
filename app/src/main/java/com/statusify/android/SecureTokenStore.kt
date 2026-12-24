package com.statusify.android

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecureTokenStore {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "statusify_discord_token_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val ENC_KEY = "discord_token_enc"
    private const val IV_KEY = "discord_token_iv"
    private const val LEGACY_KEY = "discord_token"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    fun saveToken(prefs: SharedPreferences, rawToken: String) {
        val trimmed = rawToken.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(ENC_KEY).remove(IV_KEY).remove(LEGACY_KEY).apply()
            return
        }
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString(ENC_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(IV_KEY, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .remove(LEGACY_KEY)
                .apply()
        }.onFailure {
            prefs.edit().putString(LEGACY_KEY, trimmed).apply()
        }
    }

    fun loadToken(prefs: SharedPreferences): String {
        val encB64 = prefs.getString(ENC_KEY, null)
        val ivB64 = prefs.getString(IV_KEY, null)
        if (!encB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            val decrypted = runCatching {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                val spec = GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP))
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
                String(cipher.doFinal(Base64.decode(encB64, Base64.NO_WRAP)), Charsets.UTF_8)
            }.getOrNull()
            if (decrypted != null) return decrypted
        }
        // Automatic migration from legacy plaintext token
        val legacy = prefs.getString(LEGACY_KEY, "").orEmpty()
        if (legacy.isNotBlank()) saveToken(prefs, legacy)
        return legacy
    }
}
