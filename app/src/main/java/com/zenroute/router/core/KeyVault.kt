package com.zenroute.router.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for API keys,
 * plus passphrase-protected PBKDF2-HMAC-SHA256 encrypted JSON backup/restore.
 */
class KeyVault(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun getOrCreateMasterKey(): SecretKey {
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 14) return null
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val data = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun saveApiKey(providerId: String, apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_PREFIX + providerId).apply()
        } else {
            prefs.edit().putString(KEY_PREFIX + providerId, encrypt(trimmed)).apply()
        }
    }

    fun getApiKey(providerId: String): String? {
        val raw = prefs.getString(KEY_PREFIX + providerId, null) ?: return null
        return decrypt(raw)?.takeIf { it.isNotBlank() }
    }

    fun hasApiKey(providerId: String): Boolean = !getApiKey(providerId).isNullOrBlank()

    fun getAllKeys(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in prefs.all) {
            if (k.startsWith(KEY_PREFIX) && v is String) {
                val id = k.removePrefix(KEY_PREFIX)
                decrypt(v)?.takeIf { it.isNotBlank() }?.let { out[id] = it }
            }
        }
        return out
    }

    fun getOrCreateLocalToken(): String {
        val stored = prefs.getString(LOCAL_TOKEN_KEY, null)?.let { decrypt(it) }
        if (!stored.isNullOrBlank()) return stored
        return regenerateLocalToken()
    }

    fun regenerateLocalToken(): String {
        val bytes = ByteArray(18)
        SecureRandom().nextBytes(bytes)
        val token = "zr_" + Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        prefs.edit().putString(LOCAL_TOKEN_KEY, encrypt(token)).apply()
        return token
    }

    fun exportEncryptedBackup(passphrase: String): String {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters" }
        val payload = JSONObject()
        getAllKeys().forEach { (id, key) -> payload.put(id, key) }

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val secretKey = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(payload.toString().toByteArray(Charsets.UTF_8))

        val envelope = JSONObject().apply {
            put("v", 1)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        }
        return envelope.toString()
    }

    fun importEncryptedBackup(backupJson: String, passphrase: String): Int {
        val envelope = JSONObject(backupJson)
        val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val data = Base64.decode(envelope.getString("data"), Base64.NO_WRAP)

        val secretKey = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val plain = String(cipher.doFinal(data), Charsets.UTF_8)
        val keysObj = JSONObject(plain)
        var imported = 0
        val iter = keysObj.keys()
        while (iter.hasNext()) {
            val id = iter.next()
            val value = keysObj.optString(id, "")
            if (value.isNotBlank()) {
                saveApiKey(id, value)
                imported++
            }
        }
        return imported
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 65_536, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    companion object {
        private const val PREFS_NAME = "zenroute_key_vault_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "zenroute_master_aes_gcm_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_PREFIX = "pk_"
        private const val LOCAL_TOKEN_KEY = "local_gateway_token"
    }
}
