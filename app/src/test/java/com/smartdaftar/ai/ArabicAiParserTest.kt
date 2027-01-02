package com.smartdaftar.ai

import com.smartdaftar.ai.ai.LocalArabicAiEngine
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.SmartDaftarDatabase
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.domain.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicAiParserTest {

    private val currencies = SmartDaftarDatabase.defaultCurrencies()
    private val categories: List<CategoryEntity> = SmartDaftarDatabase.defaultCategories()
        .mapIndexed { idx, c -> c.copy(id = (idx + 1).toLong()) }

    @Test
    fun parsesAllPromptExampleCommands() {
        val food = LocalArabicAiEngine.parseTransactionCommand("صرفت اليوم 3000 ريال على الطعام", currencies, categories, "YER")
        assertNotNull(food)
        assertEquals(TransactionType.EXPENSE, food!!.type)
        assertEquals(3000_00L, food.amountMinor)
        assertEquals("YER", food.currencyCode)
        assertEquals("الطعام والشراب", food.categoryName)

        val transport = LocalArabicAiEngine.parseTransactionCommand("دفعت 2000 ريال مواصلات", currencies, categories, "YER")
        assertNotNull(transport)
        assertEquals(TransactionType.EXPENSE, transport!!.type)
        assertEquals(2000_00L, transport.amountMinor)
        assertEquals("المواصلات", transport.categoryName)

        val salary = LocalArabicAiEngine.parseTransactionCommand("استلمت راتبي 150 ألف ريال", currencies, categories, "YER")
        assertNotNull(salary)
        assertEquals(TransactionType.INCOME, salary!!.type)
        assertEquals(150_000_00L, salary.amountMinor)
        assertEquals("الراتب", salary.categoryName)

        val lent = LocalArabicAiEngine.parseTransactionCommand("أقرضت أحمد 20 ألف ريال", currencies, categories, "YER")
        assertNotNull(lent)
        assertEquals(TransactionType.DEBT_LENT, lent!!.type)
        assertEquals(20_000_00L, lent.amountMinor)
        assertEquals("أحمد", lent.personName)

        val repaid = LocalArabicAiEngine.parseTransactionCommand("سددت لمحمد 10 آلاف من الدين", currencies, categories, "YER")
        assertNotNull(repaid)
        assertEquals(TransactionType.REPAYMENT_PAID, repaid!!.type)
        assertEquals(10_000_00L, repaid.amountMinor)
        assertEquals("محمد", repaid.personName)

        val borrowed = LocalArabicAiEngine.parseTransactionCommand("استلفت من علي 50 ألف ريال", currencies, categories, "YER")
        assertNotNull(borrowed)
        assertEquals(TransactionType.DEBT_BORROWED, borrowed!!.type)
        assertEquals(50_000_00L, borrowed.amountMinor)
        assertEquals("علي", borrowed.personName)
    }

    @Test
    fun parsesForeignCurrenciesAndArabicIndicDigits() {
        val usd = LocalArabicAiEngine.parseTransactionCommand("صرفت ١٠٠ دولار على العلاج أمس", currencies, categories, "YER")
        assertNotNull(usd)
        assertEquals(TransactionType.EXPENSE, usd!!.type)
        assertEquals(100_00L, usd.amountMinor)
        assertEquals("USD", usd.currencyCode)
        assertEquals("الصحة والأدوية", usd.categoryName)
        assertTrue(DateUtils.isSameDay(usd.timestamp, DateUtils.daysAgo(1)))

        val sar = LocalArabicAiEngine.parseTransactionCommand("سلفت سالم 500 ريال سعودي", currencies, categories, "YER")
        assertNotNull(sar)
        assertEquals(TransactionType.DEBT_LENT, sar!!.type)
        assertEquals(500_00L, sar.amountMinor)
        assertEquals("SAR", sar.currencyCode)
        assertEquals("سالم", sar.personName)
    }

    @Test
    fun recognizesAllFinancialQuestions() {
        assertTrue(LocalArabicAiEngine.isQuestionOrQuery("كم صرفت هذا الأسبوع؟"))
        assertTrue(LocalArabicAiEngine.isQuestionOrQuery("كم إجمالي ديوني؟"))
        assertTrue(LocalArabicAiEngine.isQuestionOrQuery("ما أكثر تصنيف أنفقت عليه هذا الشهر؟"))
        assertTrue(LocalArabicAiEngine.isQuestionOrQuery("قارن مصاريف هذا الشهر بالشهر الماضي"))
    }
}
