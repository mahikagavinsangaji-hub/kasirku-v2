package com.example.util

import java.io.ByteArrayOutputStream

/**
 * Pure-Kotlin RFC 4648 Base64 codec compatible with Android API 24+ and pure JVM unit tests.
 * Replaces java.util.Base64 (which requires Android API 26+).
 */
internal object Base64Compat {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(256) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
        // Support URL-safe characters too in case external payloads pass '-' or '_'
        this['-'.code] = 62
        this['_'.code] = 63
    }

    fun encodeNoPadding(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i++].toInt() and 0xFF
            val hasB1 = i < input.size
            val b1 = if (hasB1) input[i++].toInt() and 0xFF else 0
            val hasB2 = i < input.size
            val b2 = if (hasB2) input[i++].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(ALPHABET[(triple ushr 18) and 0x3F])
            out.append(ALPHABET[(triple ushr 12) and 0x3F])
            if (hasB1) {
                out.append(ALPHABET[(triple ushr 6) and 0x3F])
            }
            if (hasB2) {
                out.append(ALPHABET[triple and 0x3F])
            }
        }
        return out.toString()
    }

    fun decode(encoded: String): ByteArray {
        val clean = encoded.trim()
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream((clean.length * 3) / 4 + 3)
        var buffer = 0
        var bitsCollected = 0
        for (ch in clean) {
            if (ch == '=' || ch.isWhitespace()) continue
            val code = if (ch.code < 256) DECODE_TABLE[ch.code] else -1
            require(code >= 0) { "Invalid Base64 character: $ch" }
            buffer = (buffer shl 6) or code
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                out.write((buffer ushr bitsCollected) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}
