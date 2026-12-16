package com.example.util

import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object Formatters {
    private val indonesiaLocale = Locale.Builder().setLanguage("id").setRegion("ID").build()
    private val indonesiaSymbols = DecimalFormatSymbols(indonesiaLocale).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    private val integerFormatThreadLocal = ThreadLocal.withInitial {
        DecimalFormat("#,##0", indonesiaSymbols).apply {
            isGroupingUsed = true
            maximumFractionDigits = 0
            roundingMode = RoundingMode.HALF_UP
        }
    }

    fun rupiah(amount: Long): String {
        val sign = if (amount < 0L) "-" else ""
        val absVal = if (amount == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amount)
        return "${sign}Rp ${integerFormatThreadLocal.get()!!.format(absVal)}"
    }

    fun rupiah(amount: Int): String = rupiah(amount.toLong())

    fun number(amount: Long): String {
        val sign = if (amount < 0L) "-" else ""
        val absVal = if (amount == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amount)
        return "$sign${integerFormatThreadLocal.get()!!.format(absVal)}"
    }

    fun number(amount: Int): String = number(amount.toLong())

    fun signedNumber(amount: Long): String = when {
        amount > 0L -> "+${number(amount)}"
        else -> number(amount)
    }

    fun signedNumber(amount: Int): String = signedNumber(amount.toLong())

    fun decimal(value: Double, maxFractionDigits: Int = 2): String {
        if (!value.isFinite()) return "0"
        val digits = maxFractionDigits.coerceIn(0, 6)
        val pattern = if (digits == 0) "#,##0" else "#,##0." + "#".repeat(digits)
        val fmt = DecimalFormat(pattern, indonesiaSymbols).apply {
            isGroupingUsed = true
            minimumFractionDigits = 0
            maximumFractionDigits = digits
            roundingMode = RoundingMode.HALF_UP
        }
        val formatted = fmt.format(if (kotlin.math.abs(value) < 1e-9) 0.0 else value)
        return if (formatted == "-0") "0" else formatted
    }

    fun percent(value: Double, maxFractionDigits: Int = 1): String =
        "${decimal(value, maxFractionDigits)}%"

    fun todayDate(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    fun currentTime(): String {
        return SimpleDateFormat("HH:mm", Locale.US).format(Date())
    }

    fun currentMonthYear(): String {
        return SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }

    fun formatDateDisplay(isoDate: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate) ?: return isoDate
            SimpleDateFormat("dd MMM yyyy", indonesiaLocale).format(parsed)
        } catch (_: Exception) {
            isoDate
        }
    }

    fun generateId(prefix: String): String {
        val stamp = SimpleDateFormat("yyMMddHHmmss", Locale.US).format(Date())
        val rand = UUID.randomUUID().toString().take(4).uppercase(Locale.US)
        return "$prefix-$stamp-$rand"
    }

    fun generateBarcodeNumber(): String {
        val digits = (100000000000L..999999999999L).random()
        return digits.toString()
    }
}
