package com.smartdaftar.ai.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Exact monetary arithmetic utility using integer minor units (x100) and BigDecimal.
 * Strictly avoids Double/Float arithmetic for all balances, debts, budgets, and conversions.
 */
object MoneyMath {
    const val MINOR_SCALE = 2
    val MINOR_FACTOR: BigDecimal = BigDecimal.valueOf(100)
    const val RATE_SCALE = 6
    val RATE_FACTOR: BigDecimal = BigDecimal.valueOf(1_000_000L)

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٫' -> sb.append('.')
                '٬' -> { /* Arabic thousands separator, skip */ }
                else -> sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    /**
     * Parses a user-entered monetary string (supports Arabic-Indic digits and commas)
     * into exact minor units (x100). Returns null if invalid or non-positive when requirePositive=true.
     */
    fun parseToMinor(raw: String, requirePositive: Boolean = true): Long? {
        val cleaned = normalizeDigits(raw)
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned).setScale(MINOR_SCALE, RoundingMode.HALF_UP)
            val minor = bd.multiply(MINOR_FACTOR).longValueExact()
            if (requirePositive && minor <= 0L) null else minor
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Parses an exchange rate string into micro units (x1,000,000).
     * For example, "1" -> 1_000_000, "535.5" -> 535_500_000.
     */
    fun parseRateToMicros(raw: String): Long? {
        val cleaned = normalizeDigits(raw)
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned).setScale(RATE_SCALE, RoundingMode.HALF_UP)
            val micros = bd.multiply(RATE_FACTOR).longValueExact()
            if (micros <= 0L) null else micros
        } catch (_: Exception) {
            null
        }
    }

    fun minorToBigDecimal(minor: Long): BigDecimal =
        BigDecimal.valueOf(minor).divide(MINOR_FACTOR, MINOR_SCALE, RoundingMode.HALF_UP)

    fun microsToRateDecimal(rateMicros: Long): BigDecimal =
        BigDecimal.valueOf(rateMicros).divide(RATE_FACTOR, RATE_SCALE, RoundingMode.HALF_UP)

    /**
     * Converts an amount in minor units using its snapshot exchange rate (units of base per 1 unit of source).
     */
    fun convertToBaseMinor(amountMinor: Long, rateToBaseMicros: Long): Long {
        if (rateToBaseMicros == 1_000_000L) return amountMinor
        val amount = BigDecimal.valueOf(amountMinor)
        val rate = BigDecimal.valueOf(rateToBaseMicros)
        return amount.multiply(rate)
            .divide(RATE_FACTOR, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Converts an amount from base minor units into a target currency minor units.
     */
    fun convertFromBaseMinor(baseMinor: Long, targetRateToBaseMicros: Long): Long {
        if (targetRateToBaseMicros <= 0L) return 0L
        if (targetRateToBaseMicros == 1_000_000L) return baseMinor
        val amount = BigDecimal.valueOf(baseMinor)
        val rate = BigDecimal.valueOf(targetRateToBaseMicros)
        return amount.multiply(RATE_FACTOR)
            .divide(rate, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Computes percentage (0..100+) using BigDecimal.
     */
    fun percentage(partMinor: Long, totalMinor: Long): Int {
        if (totalMinor <= 0L) return 0
        return BigDecimal.valueOf(partMinor)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalMinor), 0, RoundingMode.HALF_UP)
            .toInt()
    }

    fun percentageDecimal(partMinor: Long, totalMinor: Long): BigDecimal {
        if (totalMinor <= 0L) return BigDecimal.ZERO
        return BigDecimal.valueOf(partMinor)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalMinor), 1, RoundingMode.HALF_UP)
    }

    fun formatAmount(minor: Long, showDecimalsIfNeeded: Boolean = true): String {
        val bd = minorToBigDecimal(minor)
        val hasFraction = bd.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ','
            decimalSeparator = '.'
        }
        val pattern = if (showDecimalsIfNeeded && hasFraction) "#,##0.00" else "#,##0"
        return DecimalFormat(pattern, symbols).format(bd)
    }

    fun formatWithCurrency(minor: Long, currencySymbol: String): String {
        return "${formatAmount(minor)} $currencySymbol"
    }

    fun formatPlainInput(minor: Long): String {
        val bd = minorToBigDecimal(minor).stripTrailingZeros()
        return if (bd.scale() < 0) bd.setScale(0).toPlainString() else bd.toPlainString()
    }

    fun formatRate(rateMicros: Long): String {
        val bd = microsToRateDecimal(rateMicros).stripTrailingZeros()
        return if (bd.scale() < 0) bd.setScale(0).toPlainString() else bd.toPlainString()
    }

    /**
     * Net balance = Income + Borrowed + RepaymentsReceived - Expenses - Lent - RepaymentsPaid
     */
    fun calculateAvailableBalance(
        incomeMinor: Long,
        expenseMinor: Long,
        lentMinor: Long,
        borrowedMinor: Long,
        repaymentReceivedMinor: Long,
        repaymentPaidMinor: Long
    ): Long {
        return incomeMinor + borrowedMinor + repaymentReceivedMinor -
            expenseMinor - lentMinor - repaymentPaidMinor
    }
}
