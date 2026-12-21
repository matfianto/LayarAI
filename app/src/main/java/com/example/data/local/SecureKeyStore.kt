package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and stores the user's BYOK API key using an AES-GCM key held inside the Android
 * Keystore. Stored in a dedicated SharedPreferences file excluded from cloud backup.
 */
class SecureKeyStore(context: Context) {
  private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun saveApiKey(apiKey: String) {
    val trimmed = apiKey.trim()
    if (trimmed.isEmpty()) {
      prefs.edit().remove(KEY_CIPHERTEXT).remove(KEY_IV).apply()
      return
    }
    runCatching {
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
      val iv = cipher.iv
      val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
      prefs
        .edit()
        .putString(KEY_CIPHERTEXT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
        .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
        .apply()
    }
  }

  fun readApiKey(): String {
    val ciphertextBase64 = prefs.getString(KEY_CIPHERTEXT, null) ?: return ""
    val ivBase64 = prefs.getString(KEY_IV, null) ?: return ""
    return runCatching {
      val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
      val encrypted = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
      String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }.getOrDefault("")
  }

  private fun getOrCreateSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null)
    if (existing is SecretKey) return existing
    val keyGenerator =
      KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  companion object {
    private const val PREFS_NAME = "layarai_secure_prefs"
    private const val KEY_ALIAS = "layarai_api_key_aes"
    private const val KEY_CIPHERTEXT = "api_key_ct"
    private const val KEY_IV = "api_key_iv"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH = 128
  }
}
