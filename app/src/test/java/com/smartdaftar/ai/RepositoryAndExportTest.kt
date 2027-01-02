package com.smartdaftar.ai

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.smartdaftar.ai.ai.LocalArabicAiEngine
import com.smartdaftar.ai.data.db.SmartDaftarDatabase
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.data.repository.SmartDaftarRepository
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.export.ReportExporter
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RepositoryAndExportTest {

    private lateinit var context: Context
    private lateinit var db: SmartDaftarDatabase
    private lateinit var repo: SmartDaftarRepository

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SmartDaftarDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = SmartDaftarRepository(context, db)
        repo.ensureSeeded()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun debtsPartialFullRepaymentAndOverpaymentProtection() = runTest {
        val ahmed = repo.getOrCreatePerson("أحمد", "777000111")
        val debtId = repo.addTransaction(
            type = TransactionType.DEBT_LENT,
            amountMinor = 20_000_00L,
            currencyCode = "YER",
            title = "سلفة لأحمد",
            personId = ahmed.id,
            dueDate = DateUtils.daysAgo(2) // overdue
        )

        // Partial repayment
        val r1 = repo.recordDebtRepayment(debtId, 8_000_00L, "دفعة أولى")
        assertTrue(r1.isSuccess)

        var details = repo.getDebtDetailsForPerson(ahmed.id)
        assertEquals(12_000_00L, details.first().remainingMinor)
        assertTrue(details.first().isOverdue)

        // Over-repayment must fail
        val over = repo.recordDebtRepayment(debtId, 15_000_00L, "زيادة")
        assertTrue(over.isFailure)

        // Full remaining repayment
        val r2 = repo.recordDebtRepayment(debtId, 12_000_00L, "دفعة أخيرة")
        assertTrue(r2.isSuccess)

        details = repo.getDebtDetailsForPerson(ahmed.id)
        assertEquals(0L, details.first().remainingMinor)
        assertFalse(details.first().isOverdue)
    }

    @Test
    fun multiCurrencyIsolationAndSnapshotRateAccuracy() = runTest {
        val foodCat = repo.getCategories().first { it.nameAr == "الطعام والشراب" }
        repo.addTransaction(TransactionType.INCOME, 100_000_00L, "YER", "راتب")
        repo.addTransaction(TransactionType.INCOME, 100_00L, "USD", "عمل حر", customExchangeRateMicros = 530_000_000L)
        repo.addTransaction(TransactionType.EXPENSE, 5_000_00L, "YER", "طعام", categoryId = foodCat.id)

        val dash = repo.computeDashboard(repo.getCurrencies(), repo.getCategories(), repo.getAllTransactions(), emptyList())
        val yerBal = dash.currencyBalances.first { it.currency.code == "YER" }
        val usdBal = dash.currencyBalances.first { it.currency.code == "USD" }

        // Independent currency balances must NOT mix!
        assertEquals(95_000_00L, yerBal.availableBalanceMinor)
        assertEquals(100_00L, usdBal.availableBalanceMinor)

        // Unified base uses snapshot rate: 95,000 + (100 * 530 = 53,000) = 148,000 YER
        assertEquals(148_000_00L, dash.unifiedAvailableBaseMinor)
    }

    @Test
    fun backupRestoreAndAuditLogIntegrity() = runTest {
        repo.addTransaction(TransactionType.INCOME, 50_000_00L, "YER", "راتب تجريبي")
        repo.addTransaction(TransactionType.EXPENSE, 3_000_00L, "YER", "غداء")
        val ahmed = repo.getOrCreatePerson("أحمد")
        repo.addTransaction(TransactionType.DEBT_LENT, 10_000_00L, "YER", "سلفة", personId = ahmed.id)

        val json = repo.exportBackupJson()
        assertFalse("Backup must never contain API keys", json.contains("GEMINI_API_KEY"))

        // Wipe and restore
        db.transactionDao().deleteAll()
        db.personDao().deleteAll()
        assertEquals(0, repo.getAllTransactions().size)

        val restoredCount = repo.restoreBackupJson(json).getOrThrow()
        assertEquals(3, restoredCount)
        assertEquals(3, repo.getAllTransactions().size)
        assertEquals(1, repo.getPersons().size)
        assertTrue(db.auditLogDao().getAll().isNotEmpty())
    }

    @Test
    fun groundedAiEngineUsesRealDatabaseAndDetectsDuplicates() = runTest {
        repo.addTransaction(TransactionType.EXPENSE, 3_000_00L, "YER", "طعام", timestamp = DateUtils.now())
        val respDup = LocalArabicAiEngine.handleMessage("صرفت اليوم 3000 ريال على الطعام", repo, "YER")
        assertTrue(respDup.proposedAction?.isDuplicateWarning == true)

        val queryResp = LocalArabicAiEngine.handleMessage("كم صرفت هذا الأسبوع؟", repo, "YER")
        assertTrue(queryResp.replyText.contains("3,000"))
    }

    @Test
    fun excelXlsxExportCreatesValidMultiSheetWorkbook() = runTest {
        repo.addTransaction(TransactionType.INCOME, 150_000_00L, "YER", "الراتب")
        repo.addTransaction(TransactionType.EXPENSE, 3_000_00L, "YER", "طعام")

        val file = ReportExporter.exportExcelXlsx(context, repo).getOrThrow()
        assertTrue(file.exists() && file.length() > 500)

        ZipFile(file).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue(names.contains("[Content_Types].xml"))
            assertTrue(names.contains("xl/workbook.xml"))
            assertTrue(names.contains("xl/worksheets/sheet1.xml"))
            assertTrue(names.contains("xl/worksheets/sheet2.xml"))
            assertTrue(names.contains("xl/worksheets/sheet3.xml"))
        }
    }
}
