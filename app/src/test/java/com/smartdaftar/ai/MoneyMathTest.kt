package com.smartdaftar.ai

import com.smartdaftar.ai.domain.MoneyMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyMathTest {

    @Test
    fun parseToMinor_handlesStandardAndArabicDigits() {
        assertEquals(300000L, MoneyMath.parseToMinor("3000"))
        assertEquals(300050L, MoneyMath.parseToMinor("٣٬٠٠٠٫٥٠"))
        assertEquals(15025L, MoneyMath.parseToMinor("150.25"))
        assertNull(MoneyMath.parseToMinor("0"))
        assertNull(MoneyMath.parseToMinor("-50"))
        assertNull(MoneyMath.parseToMinor("abc"))
    }

    @Test
    fun exactDecimalMath_hasZeroFloatingPointDrift() {
        // Classic 0.1 + 0.2 == 0.3 test
        val a = MoneyMath.parseToMinor("0.1")!!
        val b = MoneyMath.parseToMinor("0.2")!!
        assertEquals(30L, a + b)
        assertEquals("0.30", MoneyMath.formatAmount(a + b))
    }

    @Test
    fun currencyConversion_usesExactSnapshotRates() {
        val usdMinor = MoneyMath.parseToMinor("100")!! // $100
        val rateMicros = MoneyMath.parseRateToMicros("535")!! // 1 USD = 535 YER
        val yerMinor = MoneyMath.convertToBaseMinor(usdMinor, rateMicros)
        assertEquals(5_350_000L, yerMinor) // 53,500 YER
        assertEquals(usdMinor, MoneyMath.convertFromBaseMinor(yerMinor, rateMicros))
    }

    @Test
    fun doubleEntryAvailableBalance_matchesNetWorth() {
        val salary = 150_000_00L
        val food = 3_000_00L
        val lent = 20_000_00L
        val repaidToMe = 10_000_00L
        val borrowed = 50_000_00L
        val repaidByMe = 10_000_00L

        val available = MoneyMath.calculateAvailableBalance(
            incomeMinor = salary,
            expenseMinor = food,
            lentMinor = lent,
            borrowedMinor = borrowed,
            repaymentReceivedMinor = repaidToMe,
            repaymentPaidMinor = repaidByMe
        )
        assertEquals(177_000_00L, available)

        val receivable = lent - repaidToMe
        val payable = borrowed - repaidByMe
        val netWorth = available + receivable - payable
        assertEquals(salary - food, netWorth)
    }

    @Test
    fun percentageCalculation_isAccurate() {
        assertEquals(25, MoneyMath.percentage(2500L, 10000L))
        assertEquals(0, MoneyMath.percentage(100L, 0L))
        assertEquals(120, MoneyMath.percentage(12000L, 10000L))
    }
}
