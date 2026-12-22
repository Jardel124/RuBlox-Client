package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.example.data.model.AuthMethod
import com.example.data.model.StoredSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and stores the authenticated Roblox session locally using Android Keystore
 * (AES-256-GCM). No plaintext credentials are ever written to disk or logged.
 */
class SecureSessionStore(context: Context) {

    private val sessionFile = File(context.applicationContext.filesDir, FILE_NAME)

    suspend fun saveSession(session: StoredSession) = withContext(Dispatchers.IO) {
        val key = getOrCreateSecretKey()
        val payload = JSONObject().apply {
            put("cookie", session.cookieValue)
            put("method", session.method.name)
        }.toString().toByteArray(Charsets.UTF_8)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(payload)

        // Binary format: [1 byte ivLen][ivBytes][ciphertext+tag]
        val output = ByteArray(1 + iv.size + ciphertext.size)
        output[0] = iv.size.toByte()
        System.arraycopy(iv, 0, output, 1, iv.size)
        System.arraycopy(ciphertext, 0, output, 1 + iv.size, ciphertext.size)

        // Write atomically via temp file
        val tempFile = File(sessionFile.parentFile, "$FILE_NAME.tmp")
        tempFile.writeBytes(output)
        if (!tempFile.renameTo(sessionFile)) {
            sessionFile.writeBytes(output)
            tempFile.delete()
        }
        payload.fill(0)
    }

    suspend fun loadSession(): StoredSession? = withContext(Dispatchers.IO) {
        if (!sessionFile.exists()) return@withContext null
        return@withContext try {
            val raw = sessionFile.readBytes()
            if (raw.size < 2) {
                clearSessionInternal()
                return@withContext null
            }
            val ivLen = raw[0].toInt() and 0xFF
            if (ivLen < 12 || raw.size <= 1 + ivLen) {
                clearSessionInternal()
                return@withContext null
            }
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val ciphertext = raw.copyOfRange(1 + ivLen, raw.size)

            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = cipher.doFinal(ciphertext)

            val json = JSONObject(String(plaintext, Charsets.UTF_8))
            plaintext.fill(0)

            val cookie = RobloxDomainValidator.sanitizeCookieInput(json.optString("cookie", ""))
            val methodName = json.optString("method", AuthMethod.ROBLOX_WEBVIEW.name)
            val method = runCatching { AuthMethod.valueOf(methodName) }
                .getOrDefault(AuthMethod.ROBLOX_WEBVIEW)

            if (cookie == null) {
                clearSessionInternal()
                null
            } else {
                StoredSession(cookieValue = cookie, method = method)
            }
        } catch (_: Exception) {
            // If Keystore key rotated or file corrupted, wipe cleanly without leaking details
            clearSessionInternal()
            null
        }
    }

    suspend fun clearSession() = withContext(Dispatchers.IO) {
        clearSessionInternal()
    }

    private fun clearSessionInternal() {
        if (sessionFile.exists()) {
            // Best-effort overwrite before delete
            runCatching {
                val len = sessionFile.length().coerceAtMost(4096L).toInt()
                if (len > 0) sessionFile.writeBytes(ByteArray(len))
            }
            sessionFile.delete()
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "rublox_session_aes256_gcm_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val FILE_NAME = "rublox_session.enc"
    }
}
