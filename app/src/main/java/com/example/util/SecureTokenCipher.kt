package com.example.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts and decrypts sensitive tokens/credentials (Bearer JWT, API Client Key, Roll session JSON)
 * using Android Keystore AES-256-GCM on Android devices, with a process-scoped AES-256-GCM fallback
 * exclusively for JVM unit/Robolectric environments where AndroidKeyStore is absent.
 */
object SecureTokenCipher {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "kasir_ku_token_aes_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val PREFIX_KEYSTORE = "enc:v1:"
    private const val PREFIX_JVM_FALLBACK = "enc:j1:"

    @Volatile
    private var jvmFallbackKey: SecretKey? = null

    fun isEncryptedPayload(raw: String?): Boolean {
        val t = raw.orEmpty()
        return t.startsWith(PREFIX_KEYSTORE) || t.startsWith(PREFIX_JVM_FALLBACK)
    }

    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val (key, prefix) = resolveAesKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val iv = if (prefix == PREFIX_KEYSTORE) {
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.iv
        } else {
            val generatedIv = ByteArray(GCM_IV_BYTES).also { SecureRandom().nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, generatedIv))
            generatedIv
        }
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        val encoded = Base64Compat.encodeNoPadding(combined)
        return prefix + encoded
    }

    fun decrypt(storedValue: String?): String {
        val raw = storedValue.orEmpty()
        if (raw.isEmpty()) return ""
        val (prefix, isKeystore) = when {
            raw.startsWith(PREFIX_KEYSTORE) -> PREFIX_KEYSTORE to true
            raw.startsWith(PREFIX_JVM_FALLBACK) -> PREFIX_JVM_FALLBACK to false
            // Transparent legacy compatibility for pre-encryption preferences
            else -> return raw
        }
        return runCatching {
            val payload = Base64Compat.decode(raw.removePrefix(prefix))
            if (payload.size < 2) return ""
            val ivLen = payload[0].toInt() and 0xFF
            if (ivLen <= 0 || payload.size <= 1 + ivLen) return ""
            val iv = payload.copyOfRange(1, 1 + ivLen)
            val cipherBytes = payload.copyOfRange(1 + ivLen, payload.size)
            val key = if (isKeystore) getOrCreateAndroidKeystoreKey() else getOrCreateJvmFallbackKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }

    private fun resolveAesKey(): Pair<SecretKey, String> {
        return runCatching {
            getOrCreateAndroidKeystoreKey() to PREFIX_KEYSTORE
        }.getOrElse {
            getOrCreateJvmFallbackKey() to PREFIX_JVM_FALLBACK
        }
    }

    private fun getOrCreateAndroidKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun getOrCreateJvmFallbackKey(): SecretKey {
        jvmFallbackKey?.let { return it }
        synchronized(this) {
            jvmFallbackKey?.let { return it }
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            val key = SecretKeySpec(bytes, "AES")
            jvmFallbackKey = key
            return key
        }
    }
}
