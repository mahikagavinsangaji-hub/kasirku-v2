package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Formats plain digit input with Indonesian thousand separators (e.g. 100000 -> 100.000)
 * for display while keeping the underlying state String as raw digits.
 */
class ThousandSeparatorVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || !raw.all { it.isDigit() }) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val sb = StringBuilder(raw.length + raw.length / 3)
        var count = 0
        for (i in raw.length - 1 downTo 0) {
            if (count > 0 && count % 3 == 0) {
                sb.append('.')
            }
            sb.append(raw[i])
            count++
        }
        val formatted = sb.reverse().toString()
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                if (clamped == 0) return 0
                var seenDigits = 0
                for (idx in formatted.indices) {
                    if (formatted[idx].isDigit()) {
                        seenDigits++
                        if (seenDigits == clamped) {
                            return idx + 1
                        }
                    }
                }
                return formatted.length
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                var digitsBefore = 0
                for (idx in 0 until clamped) {
                    if (formatted[idx].isDigit()) {
                        digitsBefore++
                    }
                }
                return digitsBefore.coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

val IndonesianNumberVisualTransformation = ThousandSeparatorVisualTransformation()
