package com.example.util

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic salted password hashing (PBKDF2-HMAC-SHA256) for local offline verification
 * and zero-plaintext synchronization.
 */
object PasswordHasher {
    private const val PREFIX_PBKDF2 = "\$pbkdf2-sha256\$"
    private const val DEFAULT_ITERATIONS = 12_000
    private const val SALT_BYTES = 16
    private const val DERIVED_KEY_BYTES = 32
    private val secureRandom = SecureRandom()

    fun isBcryptHash(stored: String): Boolean {
        val t = stored.trim()
        return t.startsWith("\$2a\$") || t.startsWith("\$2b\$") || t.startsWith("\$2y\$")
    }

    fun isPbkdf2Hash(stored: String): Boolean =
        stored.trim().startsWith(PREFIX_PBKDF2)

    fun isHashed(stored: String): Boolean =
        isBcryptHash(stored) || isPbkdf2Hash(stored)

    fun hash(rawPassword: String): String {
        require(rawPassword.isNotEmpty()) { "Password tidak boleh kosong." }
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val derived = pbkdf2HmacSha256(
            password = rawPassword.toByteArray(StandardCharsets.UTF_8),
            salt = salt,
            iterations = DEFAULT_ITERATIONS,
            dkLen = DERIVED_KEY_BYTES
        )
        return "${PREFIX_PBKDF2}i=$DEFAULT_ITERATIONS\$${Base64Compat.encodeNoPadding(salt)}\$${Base64Compat.encodeNoPadding(derived)}"
    }

    fun hashIfNeeded(passwordOrHash: String): String {
        if (passwordOrHash.isBlank()) return ""
        return if (isHashed(passwordOrHash)) passwordOrHash.trim() else hash(passwordOrHash)
    }

    fun verify(rawInput: String, stored: String): Boolean {
        if (rawInput.isEmpty() || stored.isBlank()) return false
        val trimmedStored = stored.trim()
        if (isBcryptHash(trimmedStored)) {
            // Bcrypt hashes are verified by the backend server.
            return false
        }
        if (isPbkdf2Hash(trimmedStored)) {
            val parts = trimmedStored.split('$')
            // Format: ["", "pbkdf2-sha256", "i=12000", "<saltB64>", "<hashB64>"]
            if (parts.size != 5) return false
            val iterPart = parts[2]
            if (!iterPart.startsWith("i=")) return false
            val iterations = iterPart.removePrefix("i=").toIntOrNull() ?: return false
            if (iterations !in 1_000..1_000_000) return false
            return runCatching {
                val salt = Base64Compat.decode(parts[3])
                val expected = Base64Compat.decode(parts[4])
                val actual = pbkdf2HmacSha256(
                    password = rawInput.toByteArray(StandardCharsets.UTF_8),
                    salt = salt,
                    iterations = iterations,
                    dkLen = expected.size
                )
                MessageDigest.isEqual(expected, actual)
            }.getOrDefault(false)
        }
        // Legacy unhashed fallback for seamless upgrade from older DB rows (constant-time compare).
        return MessageDigest.isEqual(
            rawInput.toByteArray(StandardCharsets.UTF_8),
            trimmedStored.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        dkLen: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hashLen = 32
        val blockCount = (dkLen + hashLen - 1) / hashLen
        val output = ByteArray(blockCount * hashLen)
        val intBlock = ByteArray(4)

        for (blockIndex in 1..blockCount) {
            intBlock[0] = ((blockIndex ushr 24) and 0xFF).toByte()
            intBlock[1] = ((blockIndex ushr 16) and 0xFF).toByte()
            intBlock[2] = ((blockIndex ushr 8) and 0xFF).toByte()
            intBlock[3] = (blockIndex and 0xFF).toByte()

            mac.reset()
            mac.update(salt)
            mac.update(intBlock)
            var u = mac.doFinal()
            val t = u.copyOf()

            for (iter in 2..iterations) {
                mac.reset()
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, output, (blockIndex - 1) * hashLen, hashLen)
        }
        return output.copyOf(dkLen)
    }
}
