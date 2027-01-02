package com.smartdaftar.ai.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.smartdaftar.ai.data.db.AiActionStatus
import com.smartdaftar.ai.data.db.AiMessageEntity
import com.smartdaftar.ai.data.db.AiRole
import com.smartdaftar.ai.data.db.AuditAction
import com.smartdaftar.ai.data.db.AuditLogEntity
import com.smartdaftar.ai.data.db.BudgetEntity
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CategoryType
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.EntrySource
import com.smartdaftar.ai.data.db.PersonEntity
import com.smartdaftar.ai.data.db.SmartDaftarDatabase
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class SmartDaftarRepository(
    private val context: Context,
    private val db: SmartDaftarDatabase
) {
    val currenciesFlow: Flow<List<CurrencyEntity>> = db.currencyDao().observeAll()
    val categoriesFlow: Flow<List<CategoryEntity>> = db.categoryDao().observeAll()
    val personsFlow: Flow<List<PersonEntity>> = db.personDao().observeAll()
    val transactionsFlow: Flow<List<TransactionEntity>> = db.transactionDao().observeAll()
    val budgetsFlow: Flow<List<BudgetEntity>> = db.budgetDao().observeAll()
    val auditLogsFlow: Flow<List<AuditLogEntity>> = db.auditLogDao().observeRecent()
    val aiMessagesFlow: Flow<List<AiMessageEntity>> = db.aiMessageDao().observeAll()

    suspend fun ensureSeeded() {
        SmartDaftarDatabase.seedDefaults(db)
    }

    // ---- Currencies ----

    suspend fun getCurrencies(): List<CurrencyEntity> = db.currencyDao().getAll()

    suspend fun getBaseCurrency(): CurrencyEntity {
        return db.currencyDao().getBaseCurrency()
            ?: db.currencyDao().getByCode("YER")
            ?: SmartDaftarDatabase.defaultCurrencies().first()
    }

    suspend fun upsertCurrency(currency: CurrencyEntity) {
        db.withTransaction {
            val normalizedCode = currency.code.trim().uppercase()
            val toSave = currency.copy(code = normalizedCode)
            if (toSave.isBase) {
                db.currencyDao().clearBaseFlag()
                db.currencyDao().upsert(toSave.copy(rateToBaseMicros = 1_000_000L))
            } else {
                db.currencyDao().upsert(toSave)
            }
            logAudit("CURRENCY", 0L, AuditAction.UPDATE, "تحديث عملة $normalizedCode (${toSave.nameAr})")
        }
    }

    suspend fun setBaseCurrency(code: String) {
        db.withTransaction {
            val target = db.currencyDao().getByCode(code) ?: return@withTransaction
            if (target.isBase) return@withTransaction
            val oldRate = target.rateToBaseMicros.coerceAtLeast(1L)
            val all = db.currencyDao().getAll()
            db.currencyDao().clearBaseFlag()
            all.forEach { curr ->
                val newRate = if (curr.code == code) {
                    1_000_000L
                } else {
                    // newRate = curr.rateToBase / target.rateToBase
                    MoneyMath.convertFromBaseMinor(curr.rateToBaseMicros, oldRate).coerceAtLeast(1L)
                }
                db.currencyDao().upsert(curr.copy(isBase = curr.code == code, rateToBaseMicros = newRate))
            }
            logAudit("CURRENCY", 0L, AuditAction.UPDATE, "تغيير العملة الأساسية إلى ${target.nameAr}")
        }
    }

    suspend fun deleteCurrency(currency: CurrencyEntity): Result<Unit> {
        if (currency.isBase) return Result.failure(IllegalStateException("لا يمكن حذف العملة الأساسية"))
        val used = db.transactionDao().getAll().any { it.currencyCode == currency.code }
        if (used) return Result.failure(IllegalStateException("لا يمكن حذف عملة مرتبطة بمعاملات مسجلة"))
        db.currencyDao().delete(currency)
        logAudit("CURRENCY", 0L, AuditAction.DELETE, "حذف عملة ${currency.code}")
        return Result.success(Unit)
    }

    // ---- Categories ----

    suspend fun getCategories(): List<CategoryEntity> = db.categoryDao().getAll()

    suspend fun saveCategory(category: CategoryEntity): Long {
        val id = if (category.id == 0L) {
            db.categoryDao().insert(category.copy(isCustom = true))
        } else {
            db.categoryDao().update(category)
            category.id
        }
        logAudit(
            "CATEGORY",
            id,
            if (category.id == 0L) AuditAction.CREATE else AuditAction.UPDATE,
            "حفظ تصنيف: ${category.nameAr}"
        )
        return id
    }

    suspend fun deleteCategory(category: CategoryEntity): Result<Unit> {
        val used = db.transactionDao().getAll().any { it.categoryId == category.id }
        if (used) return Result.failure(IllegalStateException("لا يمكن حذف تصنيف مرتبط بمعاملات مسجلة"))
        db.categoryDao().delete(category)
        logAudit("CATEGORY", category.id, AuditAction.DELETE, "حذف تصنيف: ${category.nameAr}")
        return Result.success(Unit)
    }

    // ---- Persons ----

    suspend fun getPersons(): List<PersonEntity> = db.personDao().getAll()

    suspend fun getOrCreatePerson(name: String, phone: String = "", notes: String = ""): PersonEntity {
        val clean = name.trim()
        val existing = db.personDao().findByExactName(clean)
        if (existing != null) {
            if ((phone.isNotBlank() && existing.phone.isBlank()) || (notes.isNotBlank() && existing.notes.isBlank())) {
                val updated = existing.copy(
                    phone = existing.phone.ifBlank { phone.trim() },
                    notes = existing.notes.ifBlank { notes.trim() },
                    updatedAt = DateUtils.now()
                )
                db.personDao().update(updated)
                return updated
            }
            return existing
        }
        val entity = PersonEntity(
            name = clean,
            phone = phone.trim(),
            notes = notes.trim(),
            createdAt = DateUtils.now(),
            updatedAt = DateUtils.now()
        )
        val id = db.personDao().insert(entity)
        logAudit("PERSON", id, AuditAction.CREATE, "إضافة شخص: $clean")
        return entity.copy(id = id)
    }

    suspend fun savePerson(person: PersonEntity): Long {
        val now = DateUtils.now()
        val id = if (person.id == 0L) {
            db.personDao().insert(person.copy(name = person.name.trim(), phone = person.phone.trim(), createdAt = now, updatedAt = now))
        } else {
            db.personDao().update(person.copy(name = person.name.trim(), phone = person.phone.trim(), updatedAt = now))
            person.id
        }
        logAudit(
            "PERSON",
            id,
            if (person.id == 0L) AuditAction.CREATE else AuditAction.UPDATE,
            "حفظ بيانات الشخص: ${person.name.trim()}"
        )
        return id
    }

    suspend fun deletePerson(person: PersonEntity): Result<Unit> {
        val txs = db.transactionDao().getByPerson(person.id)
        if (txs.isNotEmpty()) {
            return Result.failure(IllegalStateException("لا يمكن حذف شخص لديه معاملات مالية. احذف معاملاته أولاً."))
        }
        db.personDao().delete(person)
        logAudit("PERSON", person.id, AuditAction.DELETE, "حذف الشخص: ${person.name}")
        return Result.success(Unit)
    }

    // ---- Transactions & Debts ----

    suspend fun getAllTransactions(): List<TransactionEntity> = db.transactionDao().getAll()

    suspend fun getTransactionById(id: Long): TransactionEntity? = db.transactionDao().getById(id)

    suspend fun findPotentialDuplicates(
        type: TransactionType,
        amountMinor: Long,
        currencyCode: String,
        timestamp: Long,
        personId: Long? = null,
        categoryId: Long? = null
    ): List<TransactionEntity> {
        val windowStart = DateUtils.startOfDay(timestamp)
        val windowEnd = DateUtils.endOfDay(timestamp)
        val candidates = db.transactionDao().findPotentialDuplicates(
            type.name, amountMinor, currencyCode, windowStart, windowEnd
        )
        return candidates.filter { tx ->
            when {
                type.isDebt || type.isRepayment ->
                    personId == null || tx.personId == null || tx.personId == personId
                else ->
                    categoryId == null || tx.categoryId == null || tx.categoryId == categoryId
            }
        }
    }

    suspend fun addTransaction(
        type: TransactionType,
        amountMinor: Long,
        currencyCode: String,
        title: String,
        categoryId: Long? = null,
        personId: Long? = null,
        relatedDebtId: Long? = null,
        notes: String = "",
        timestamp: Long = DateUtils.now(),
        dueDate: Long? = null,
        attachmentPath: String? = null,
        source: EntrySource = EntrySource.MANUAL,
        customExchangeRateMicros: Long? = null
    ): Long {
        require(amountMinor > 0L) { "المبلغ يجب أن يكون أكبر من صفر" }
        val currency = db.currencyDao().getByCode(currencyCode)
            ?: getBaseCurrency()
        val rateSnapshot = customExchangeRateMicros?.takeIf { it > 0L } ?: currency.rateToBaseMicros
        val now = DateUtils.now()
        val entity = TransactionEntity(
            type = type.name,
            amountMinor = amountMinor,
            currencyCode = currency.code,
            exchangeRateMicros = rateSnapshot,
            categoryId = categoryId,
            personId = personId,
            relatedDebtId = relatedDebtId,
            title = title.trim().ifEmpty { type.labelAr },
            notes = notes.trim(),
            timestamp = timestamp,
            dueDate = dueDate,
            attachmentPath = attachmentPath,
            source = source.name,
            createdAt = now,
            updatedAt = now
        )
        var insertedId = 0L
        db.withTransaction {
            insertedId = db.transactionDao().insert(entity)
            if (personId != null) {
                db.personDao().getById(personId)?.let { p ->
                    db.personDao().update(p.copy(updatedAt = now))
                }
            }
            logAudit(
                entityType = "TRANSACTION",
                entityId = insertedId,
                action = AuditAction.CREATE,
                summaryAr = "${type.labelAr}: ${MoneyMath.formatWithCurrency(amountMinor, currency.symbol)} - ${entity.title}",
                afterJson = transactionToJson(entity.copy(id = insertedId)).toString()
            )
        }
        return insertedId
    }

    suspend fun updateTransaction(updated: TransactionEntity) {
        require(updated.amountMinor > 0L) { "المبلغ يجب أن يكون أكبر من صفر" }
        db.withTransaction {
            val before = db.transactionDao().getById(updated.id)
            val saved = updated.copy(updatedAt = DateUtils.now())
            db.transactionDao().update(saved)
            val curr = db.currencyDao().getByCode(saved.currencyCode)
            val typeLabel = runCatching { TransactionType.valueOf(saved.type).labelAr }.getOrDefault(saved.type)
            logAudit(
                entityType = "TRANSACTION",
                entityId = saved.id,
                action = AuditAction.UPDATE,
                summaryAr = "تعديل $typeLabel: ${MoneyMath.formatWithCurrency(saved.amountMinor, curr?.symbol ?: saved.currencyCode)} - ${saved.title}",
                beforeJson = before?.let { transactionToJson(it).toString() },
                afterJson = transactionToJson(saved).toString()
            )
        }
    }

    suspend fun deleteTransaction(tx: TransactionEntity, deleteLinkedRepayments: Boolean = false) {
        db.withTransaction {
            if (deleteLinkedRepayments) {
                db.transactionDao().deleteRepaymentsForDebt(tx.id)
            }
            db.transactionDao().delete(tx)
            tx.attachmentPath?.let { path ->
                runCatching { File(path).delete() }
            }
            val curr = db.currencyDao().getByCode(tx.currencyCode)
            val typeLabel = runCatching { TransactionType.valueOf(tx.type).labelAr }.getOrDefault(tx.type)
            logAudit(
                entityType = "TRANSACTION",
                entityId = tx.id,
                action = AuditAction.DELETE,
                summaryAr = "حذف $typeLabel: ${MoneyMath.formatWithCurrency(tx.amountMinor, curr?.symbol ?: tx.currencyCode)} - ${tx.title}",
                beforeJson = transactionToJson(tx).toString()
            )
        }
    }

    suspend fun recordDebtRepayment(
        debtId: Long,
        amountMinor: Long,
        notes: String = "",
        timestamp: Long = DateUtils.now(),
        source: EntrySource = EntrySource.MANUAL
    ): Result<Long> {
        val debt = db.transactionDao().getById(debtId)
            ?: return Result.failure(IllegalArgumentException("الدين غير موجود"))
        val debtType = TransactionType.valueOf(debt.type)
        if (!debtType.isDebt) return Result.failure(IllegalArgumentException("المعاملة المحددة ليست ديناً"))
        val existingRepayments = db.transactionDao().getRepaymentsForDebt(debtId)
        val alreadyRepaid = existingRepayments.sumOf { it.amountMinor }
        val remaining = debt.amountMinor - alreadyRepaid
        if (amountMinor <= 0L) return Result.failure(IllegalArgumentException("مبلغ السداد يجب أن يكون أكبر من صفر"))
        if (amountMinor > remaining) {
            return Result.failure(IllegalStateException("مبلغ السداد أكبر من المتبقي على هذا الدين"))
        }
        val repayType = if (debtType == TransactionType.DEBT_LENT) {
            TransactionType.REPAYMENT_RECEIVED
        } else {
            TransactionType.REPAYMENT_PAID
        }
        val person = debt.personId?.let { db.personDao().getById(it) }
        val title = if (repayType == TransactionType.REPAYMENT_RECEIVED) {
            "تحصيل من ${person?.name ?: "شخص"}"
        } else {
            "سداد إلى ${person?.name ?: "شخص"}"
        }
        val id = addTransaction(
            type = repayType,
            amountMinor = amountMinor,
            currencyCode = debt.currencyCode,
            title = title,
            personId = debt.personId,
            relatedDebtId = debt.id,
            notes = notes.ifBlank { "دفعة على: ${debt.title}" },
            timestamp = timestamp,
            source = source,
            customExchangeRateMicros = debt.exchangeRateMicros
        )
        return Result.success(id)
    }

    suspend fun getDebtDetailsForPerson(personId: Long): List<DebtItemDetail> {
        val allTxs = db.transactionDao().getByPerson(personId)
        val currencies = db.currencyDao().getAll().associateBy { it.code }
        val person = db.personDao().getById(personId)
        val repaymentsByDebt = allTxs.filter { it.relatedDebtId != null }.groupBy { it.relatedDebtId }
        val now = DateUtils.now()
        return allTxs
            .filter {
                val t = runCatching { TransactionType.valueOf(it.type) }.getOrNull()
                t?.isDebt == true
            }
            .map { debt ->
                val repaid = repaymentsByDebt[debt.id]?.sumOf { it.amountMinor } ?: 0L
                val remaining = (debt.amountMinor - repaid).coerceAtLeast(0L)
                val overdue = remaining > 0L && DateUtils.isOverdue(debt.dueDate, now)
                val daysToDue = debt.dueDate?.let { DateUtils.daysUntil(it, now) }
                DebtItemDetail(
                    debt = debt,
                    currency = currencies[debt.currencyCode] ?: getBaseCurrency(),
                    person = person,
                    repaidMinor = repaid,
                    remainingMinor = remaining,
                    isOverdue = overdue,
                    daysToDue = daysToDue
                )
            }
    }

    suspend fun getAllActiveDebts(): List<DebtItemDetail> {
        val txs = db.transactionDao().getAll()
        val currencies = db.currencyDao().getAll().associateBy { it.code }
        val persons = db.personDao().getAll().associateBy { it.id }
        val repaymentsByDebt = txs.filter { it.relatedDebtId != null }.groupBy { it.relatedDebtId }
        val now = DateUtils.now()
        return txs
            .filter {
                val t = runCatching { TransactionType.valueOf(it.type) }.getOrNull()
                t?.isDebt == true
            }
            .map { debt ->
                val repaid = repaymentsByDebt[debt.id]?.sumOf { it.amountMinor } ?: 0L
                val remaining = (debt.amountMinor - repaid).coerceAtLeast(0L)
                DebtItemDetail(
                    debt = debt,
                    currency = currencies[debt.currencyCode] ?: getBaseCurrency(),
                    person = debt.personId?.let { persons[it] },
                    repaidMinor = repaid,
                    remainingMinor = remaining,
                    isOverdue = remaining > 0L && DateUtils.isOverdue(debt.dueDate, now),
                    daysToDue = debt.dueDate?.let { DateUtils.daysUntil(it, now) }
                )
            }
            .filter { it.remainingMinor > 0L }
    }

    // ---- Budgets ----

    suspend fun saveBudget(budget: BudgetEntity): Long {
        val existing = db.budgetDao().findBudget(budget.monthKey, budget.currencyCode, budget.categoryId)
        val toSave = if (existing != null && budget.id == 0L) budget.copy(id = existing.id) else budget
        val id = db.budgetDao().upsert(toSave)
        logAudit("BUDGET", id, AuditAction.UPDATE, "تحديث ميزانية ${toSave.monthKey} (${toSave.currencyCode})")
        return id
    }

    suspend fun deleteBudget(budget: BudgetEntity) {
        db.budgetDao().delete(budget)
        logAudit("BUDGET", budget.id, AuditAction.DELETE, "حذف ميزانية ${budget.monthKey}")
    }

    // ---- AI Messages ----

    suspend fun addAiMessage(
        role: AiRole,
        content: String,
        proposedActionJson: String? = null,
        actionStatus: AiActionStatus = AiActionStatus.NONE,
        isVoice: Boolean = false
    ): Long {
        return db.aiMessageDao().insert(
            AiMessageEntity(
                role = role.name,
                content = content,
                proposedActionJson = proposedActionJson,
                actionStatus = actionStatus.name,
                isVoice = isVoice,
                timestamp = DateUtils.now()
            )
        )
    }

    suspend fun updateAiMessageStatus(messageId: Long, status: AiActionStatus) {
        db.aiMessageDao().updateStatus(messageId, status.name)
    }

    suspend fun clearAiHistory() {
        db.aiMessageDao().deleteAll()
    }

    // ---- Reactive Dashboard & Debt Computations ----

    fun observeDashboard(): Flow<DashboardSnapshot> = combine(
        currenciesFlow,
        categoriesFlow,
        transactionsFlow,
        budgetsFlow
    ) { currencies, categories, txs, budgets ->
        computeDashboard(currencies, categories, txs, budgets)
    }

    fun observePersonDebtSummaries(): Flow<List<PersonDebtSummary>> = combine(
        currenciesFlow,
        personsFlow,
        transactionsFlow
    ) { currencies, persons, txs ->
        computePersonDebtSummaries(currencies, persons, txs)
    }

    fun computeDashboard(
        currencies: List<CurrencyEntity>,
        categories: List<CategoryEntity>,
        txs: List<TransactionEntity>,
        budgets: List<BudgetEntity>
    ): DashboardSnapshot {
        val base = currencies.firstOrNull { it.isBase }
            ?: currencies.firstOrNull()
            ?: SmartDaftarDatabase.defaultCurrencies().first()
        val currMap = currencies.associateBy { it.code }
        val catMap = categories.associateBy { it.id }

        val now = DateUtils.now()
        val todayStart = DateUtils.startOfDay(now)
        val monthKey = DateUtils.monthKey(now)
        val monthStart = DateUtils.startOfMonth(monthKey)
        val monthEnd = DateUtils.endOfMonth(monthKey)
        val yearStart = DateUtils.startOfYear()
        val yearEnd = DateUtils.endOfYear()

        // Independent per-currency balances
        val accMap = currencies.associate { it.code to MutableCurrencyAcc() }.toMutableMap()
        var unifiedIncome = 0L
        var unifiedExpense = 0L
        var unifiedLent = 0L
        var unifiedBorrowed = 0L
        var unifiedRepayRec = 0L
        var unifiedRepayPaid = 0L
        var unifiedDailyInc = 0L
        var unifiedDailyExp = 0L
        var unifiedMonthlyInc = 0L
        var unifiedMonthlyExp = 0L
        var unifiedYearlyInc = 0L
        var unifiedYearlyExp = 0L

        val monthlyCatMap = mutableMapOf<Long?, Pair<Long, Int>>()
        val repaymentsByDebt = txs.filter { it.relatedDebtId != null }.groupBy { it.relatedDebtId }
        var overdueCount = 0
        var dueSoonCount = 0

        for (tx in txs) {
            val type = runCatching { TransactionType.valueOf(tx.type) }.getOrNull() ?: continue
            val acc = accMap.getOrPut(tx.currencyCode) { MutableCurrencyAcc() }
            val baseAmount = MoneyMath.convertToBaseMinor(tx.amountMinor, tx.exchangeRateMicros)
            val isToday = tx.timestamp >= todayStart
            val isThisMonth = tx.timestamp in monthStart..monthEnd
            val isThisYear = tx.timestamp in yearStart..yearEnd

            when (type) {
                TransactionType.INCOME -> {
                    acc.income += tx.amountMinor
                    unifiedIncome += baseAmount
                    if (isToday) { acc.dailyInc += tx.amountMinor; unifiedDailyInc += baseAmount }
                    if (isThisMonth) { acc.monthlyInc += tx.amountMinor; unifiedMonthlyInc += baseAmount }
                    if (isThisYear) { acc.yearlyInc += tx.amountMinor; unifiedYearlyInc += baseAmount }
                }
                TransactionType.EXPENSE -> {
                    acc.expense += tx.amountMinor
                    unifiedExpense += baseAmount
                    if (isToday) { acc.dailyExp += tx.amountMinor; unifiedDailyExp += baseAmount }
                    if (isThisMonth) {
                        acc.monthlyExp += tx.amountMinor
                        unifiedMonthlyExp += baseAmount
                        val prev = monthlyCatMap[tx.categoryId] ?: (0L to 0)
                        monthlyCatMap[tx.categoryId] = (prev.first + baseAmount) to (prev.second + 1)
                    }
                    if (isThisYear) { acc.yearlyExp += tx.amountMinor; unifiedYearlyExp += baseAmount }
                }
                TransactionType.DEBT_LENT -> {
                    acc.lent += tx.amountMinor
                    unifiedLent += baseAmount
                    val repaid = repaymentsByDebt[tx.id]?.sumOf { it.amountMinor } ?: 0L
                    if (tx.amountMinor - repaid > 0L && tx.dueDate != null) {
                        val days = DateUtils.daysUntil(tx.dueDate, now)
                        if (days < 0) overdueCount++ else if (days <= 3) dueSoonCount++
                    }
                }
                TransactionType.DEBT_BORROWED -> {
                    acc.borrowed += tx.amountMinor
                    unifiedBorrowed += baseAmount
                    val repaid = repaymentsByDebt[tx.id]?.sumOf { it.amountMinor } ?: 0L
                    if (tx.amountMinor - repaid > 0L && tx.dueDate != null) {
                        val days = DateUtils.daysUntil(tx.dueDate, now)
                        if (days < 0) overdueCount++ else if (days <= 3) dueSoonCount++
                    }
                }
                TransactionType.REPAYMENT_RECEIVED -> {
                    acc.repayRec += tx.amountMinor
                    unifiedRepayRec += baseAmount
                }
                TransactionType.REPAYMENT_PAID -> {
                    acc.repayPaid += tx.amountMinor
                    unifiedRepayPaid += baseAmount
                }
            }
        }

        val balances = accMap.mapNotNull { (code, a) ->
            val curr = currMap[code] ?: return@mapNotNull null
            CurrencyBalance(
                currency = curr,
                totalIncomeMinor = a.income,
                totalExpenseMinor = a.expense,
                totalLentMinor = a.lent,
                totalBorrowedMinor = a.borrowed,
                totalRepaymentReceivedMinor = a.repayRec,
                totalRepaymentPaidMinor = a.repayPaid,
                dailyIncomeMinor = a.dailyInc,
                dailyExpenseMinor = a.dailyExp,
                monthlyIncomeMinor = a.monthlyInc,
                monthlyExpenseMinor = a.monthlyExp,
                yearlyIncomeMinor = a.yearlyInc,
                yearlyExpenseMinor = a.yearlyExp
            )
        }.sortedByDescending { it.currency.isBase }

        val topCats = monthlyCatMap.entries
            .map { (catId, pair) ->
                val cat = catId?.let { catMap[it] }
                CategorySpending(
                    category = cat,
                    nameAr = cat?.nameAr ?: "غير مصنف",
                    colorHex = cat?.colorHex ?: "#647470",
                    amountBaseMinor = pair.first,
                    percentage = MoneyMath.percentage(pair.first, unifiedMonthlyExp),
                    transactionCount = pair.second
                )
            }
            .sortedByDescending { it.amountBaseMinor }

        val last7Days = (6 downTo 0).map { d ->
            val dayTs = DateUtils.daysAgo(d)
            val s = DateUtils.startOfDay(dayTs)
            val e = DateUtils.endOfDay(dayTs)
            var inc = 0L
            var exp = 0L
            txs.filter { it.timestamp in s..e }.forEach { tx ->
                val b = MoneyMath.convertToBaseMinor(tx.amountMinor, tx.exchangeRateMicros)
                when (runCatching { TransactionType.valueOf(tx.type) }.getOrNull()) {
                    TransactionType.INCOME -> inc += b
                    TransactionType.EXPENSE -> exp += b
                    else -> Unit
                }
            }
            val runningBalance = txs.filter { it.timestamp <= e }.sumOf { tx ->
                val b = MoneyMath.convertToBaseMinor(tx.amountMinor, tx.exchangeRateMicros)
                when (runCatching { TransactionType.valueOf(tx.type) }.getOrNull()) {
                    TransactionType.INCOME, TransactionType.DEBT_BORROWED, TransactionType.REPAYMENT_RECEIVED -> b
                    TransactionType.EXPENSE, TransactionType.DEBT_LENT, TransactionType.REPAYMENT_PAID -> -b
                    null -> 0L
                }
            }
            DailyFlowPoint(DateUtils.formatShortDay(dayTs), inc, exp, runningBalance)
        }

        val activeBudgets = computeBudgetStatuses(
            budgets.filter { it.monthKey == monthKey },
            txs,
            currMap,
            catMap
        )

        val unifiedAvail = MoneyMath.calculateAvailableBalance(
            unifiedIncome, unifiedExpense, unifiedLent, unifiedBorrowed, unifiedRepayRec, unifiedRepayPaid
        )

        return DashboardSnapshot(
            baseCurrency = base,
            currencyBalances = balances,
            unifiedIncomeBaseMinor = unifiedIncome,
            unifiedExpenseBaseMinor = unifiedExpense,
            unifiedAvailableBaseMinor = unifiedAvail,
            unifiedLentBaseMinor = unifiedLent,
            unifiedBorrowedBaseMinor = unifiedBorrowed,
            unifiedReceivableBaseMinor = unifiedLent - unifiedRepayRec,
            unifiedPayableBaseMinor = unifiedBorrowed - unifiedRepayPaid,
            unifiedNetFlowBaseMinor = unifiedIncome - unifiedExpense,
            unifiedDailyIncomeBaseMinor = unifiedDailyInc,
            unifiedDailyExpenseBaseMinor = unifiedDailyExp,
            unifiedMonthlyIncomeBaseMinor = unifiedMonthlyInc,
            unifiedMonthlyExpenseBaseMinor = unifiedMonthlyExp,
            unifiedYearlyIncomeBaseMinor = unifiedYearlyInc,
            unifiedYearlyExpenseBaseMinor = unifiedYearlyExp,
            overdueDebtsCount = overdueCount,
            dueSoonDebtsCount = dueSoonCount,
            recentTransactions = txs.take(8),
            monthlyTopCategories = topCats,
            last7DaysFlow = last7Days,
            activeBudgets = activeBudgets
        )
    }

    fun computeBudgetStatuses(
        budgets: List<BudgetEntity>,
        txs: List<TransactionEntity>,
        currMap: Map<String, CurrencyEntity>,
        catMap: Map<Long, CategoryEntity>
    ): List<BudgetStatus> {
        return budgets.mapNotNull { b ->
            val curr = currMap[b.currencyCode] ?: return@mapNotNull null
            val start = DateUtils.startOfMonth(b.monthKey)
            val end = DateUtils.endOfMonth(b.monthKey)
            val spent = txs
                .filter { tx ->
                    tx.type == TransactionType.EXPENSE.name &&
                        tx.currencyCode == b.currencyCode &&
                        tx.timestamp in start..end &&
                        (b.categoryId == null || tx.categoryId == b.categoryId)
                }
                .sumOf { it.amountMinor }
            val percent = MoneyMath.percentage(spent, b.limitMinor)
            BudgetStatus(
                budget = b,
                category = b.categoryId?.let { catMap[it] },
                currency = curr,
                spentMinor = spent,
                remainingMinor = b.limitMinor - spent,
                percentUsed = percent,
                isNearLimit = percent >= b.alertThresholdPercent && spent <= b.limitMinor,
                isExceeded = spent > b.limitMinor
            )
        }
    }

    fun computePersonDebtSummaries(
        currencies: List<CurrencyEntity>,
        persons: List<PersonEntity>,
        txs: List<TransactionEntity>
    ): List<PersonDebtSummary> {
        val currMap = currencies.associateBy { it.code }
        val txsByPerson = txs.filter { it.personId != null }.groupBy { it.personId!! }
        val repaymentsByDebt = txs.filter { it.relatedDebtId != null }.groupBy { it.relatedDebtId }
        val now = DateUtils.now()

        return persons.map { person ->
            val pTxs = txsByPerson[person.id].orEmpty()
            val perCurr = mutableMapOf<String, MutablePersonCurrAcc>()
            var activeCount = 0
            var overdueCount = 0
            var lastAt = person.updatedAt
            for (tx in pTxs) {
                if (tx.timestamp > lastAt) lastAt = tx.timestamp
                val acc = perCurr.getOrPut(tx.currencyCode) { MutablePersonCurrAcc() }
                when (runCatching { TransactionType.valueOf(tx.type) }.getOrNull()) {
                    TransactionType.DEBT_LENT -> {
                        acc.lent += tx.amountMinor
                        val repaid = repaymentsByDebt[tx.id]?.sumOf { it.amountMinor } ?: 0L
                        if (tx.amountMinor - repaid > 0L) {
                            activeCount++
                            if (DateUtils.isOverdue(tx.dueDate, now)) overdueCount++
                        }
                    }
                    TransactionType.DEBT_BORROWED -> {
                        acc.borrowed += tx.amountMinor
                        val repaid = repaymentsByDebt[tx.id]?.sumOf { it.amountMinor } ?: 0L
                        if (tx.amountMinor - repaid > 0L) {
                            activeCount++
                            if (DateUtils.isOverdue(tx.dueDate, now)) overdueCount++
                        }
                    }
                    TransactionType.REPAYMENT_RECEIVED -> acc.repaidToMe += tx.amountMinor
                    TransactionType.REPAYMENT_PAID -> acc.repaidByMe += tx.amountMinor
                    else -> Unit
                }
            }
            val list = perCurr.mapNotNull { (code, a) ->
                val c = currMap[code] ?: return@mapNotNull null
                PersonCurrencyDebt(c, a.lent, a.borrowed, a.repaidToMe, a.repaidByMe)
            }
            PersonDebtSummary(
                person = person,
                currencyBalances = list,
                activeDebtCount = activeCount,
                overdueCount = overdueCount,
                lastTransactionAt = lastAt
            )
        }.sortedWith(compareByDescending<PersonDebtSummary> { it.overdueCount }.thenByDescending { it.activeDebtCount }.thenByDescending { it.lastTransactionAt })
    }

    suspend fun computePeriodComparison(
        currentMonthKey: String = DateUtils.monthKey()
    ): PeriodComparison {
        val prevKey = DateUtils.previousMonthKey(currentMonthKey)
        val cStart = DateUtils.startOfMonth(currentMonthKey)
        val cEnd = DateUtils.endOfMonth(currentMonthKey)
        val pStart = DateUtils.startOfMonth(prevKey)
        val pEnd = DateUtils.endOfMonth(prevKey)
        val txs = db.transactionDao().getAll()

        var cExp = 0L; var pExp = 0L; var cInc = 0L; var pInc = 0L
        txs.forEach { tx ->
            val b = MoneyMath.convertToBaseMinor(tx.amountMinor, tx.exchangeRateMicros)
            if (tx.timestamp in cStart..cEnd) {
                if (tx.type == TransactionType.EXPENSE.name) cExp += b
                if (tx.type == TransactionType.INCOME.name) cInc += b
            } else if (tx.timestamp in pStart..pEnd) {
                if (tx.type == TransactionType.EXPENSE.name) pExp += b
                if (tx.type == TransactionType.INCOME.name) pInc += b
            }
        }
        val diff = cExp - pExp
        val pct = if (pExp > 0L) MoneyMath.percentage(diff, pExp) else if (cExp > 0L) 100 else 0
        return PeriodComparison(
            currentLabel = DateUtils.formatMonthArabic(currentMonthKey),
            previousLabel = DateUtils.formatMonthArabic(prevKey),
            currentExpenseBaseMinor = cExp,
            previousExpenseBaseMinor = pExp,
            currentIncomeBaseMinor = cInc,
            previousIncomeBaseMinor = pInc,
            expenseDiffBaseMinor = diff,
            expenseChangePercent = pct
        )
    }

    /** Checks if adding/updating an expense crosses or exceeds a budget threshold */
    suspend fun checkBudgetAlerts(currencyCode: String, categoryId: Long?, monthKey: String = DateUtils.monthKey()): List<BudgetStatus> {
        val budgets = db.budgetDao().getByMonth(monthKey).filter {
            it.currencyCode == currencyCode && (it.categoryId == null || it.categoryId == categoryId)
        }
        if (budgets.isEmpty()) return emptyList()
        val currMap = db.currencyDao().getAll().associateBy { it.code }
        val catMap = db.categoryDao().getAll().associateBy { it.id }
        val txs = db.transactionDao().getAll()
        return computeBudgetStatuses(budgets, txs, currMap, catMap)
            .filter { it.isNearLimit || it.isExceeded }
    }

    // ---- Attachments ----

    suspend fun copyAttachmentToInternal(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "attachments").apply { mkdirs() }
            val ext = context.contentResolver.getType(uri)?.substringAfterLast("/")?.take(5) ?: "bin"
            val dest = File(dir, "att_${UUID.randomUUID()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: error("تعذر قراءة الملف المرفق")
            dest.absolutePath
        }
    }

    // ---- Backup & Restore (Complete JSON, excludes API keys!) ----

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "SmartDaftarAI")
        root.put("schemaVersion", 1)
        root.put("exportedAt", DateUtils.now())

        val currenciesArr = JSONArray()
        db.currencyDao().getAll().forEach { c ->
            currenciesArr.put(
                JSONObject().apply {
                    put("code", c.code)
                    put("nameAr", c.nameAr)
                    put("symbol", c.symbol)
                    put("rateToBaseMicros", c.rateToBaseMicros)
                    put("isBase", c.isBase)
                    put("isCustom", c.isCustom)
                    put("decimals", c.decimals)
                }
            )
        }
        root.put("currencies", currenciesArr)

        val categoriesArr = JSONArray()
        db.categoryDao().getAll().forEach { c ->
            categoriesArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("nameAr", c.nameAr)
                    put("type", c.type)
                    put("iconName", c.iconName)
                    put("colorHex", c.colorHex)
                    put("isCustom", c.isCustom)
                    put("sortOrder", c.sortOrder)
                }
            )
        }
        root.put("categories", categoriesArr)

        val personsArr = JSONArray()
        db.personDao().getAll().forEach { p ->
            personsArr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("phone", p.phone)
                    put("notes", p.notes)
                    put("createdAt", p.createdAt)
                    put("updatedAt", p.updatedAt)
                }
            )
        }
        root.put("persons", personsArr)

        val txArr = JSONArray()
        db.transactionDao().getAll().forEach { tx -> txArr.put(transactionToJson(tx)) }
        root.put("transactions", txArr)

        val budgetArr = JSONArray()
        db.budgetDao().getAll().forEach { b ->
            budgetArr.put(
                JSONObject().apply {
                    put("id", b.id)
                    if (b.categoryId != null) put("categoryId", b.categoryId) else put("categoryId", JSONObject.NULL)
                    put("monthKey", b.monthKey)
                    put("currencyCode", b.currencyCode)
                    put("limitMinor", b.limitMinor)
                    put("alertThresholdPercent", b.alertThresholdPercent)
                }
            )
        }
        root.put("budgets", budgetArr)

        val auditArr = JSONArray()
        db.auditLogDao().getAll().forEach { a ->
            auditArr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("entityType", a.entityType)
                    put("entityId", a.entityId)
                    put("action", a.action)
                    put("summaryAr", a.summaryAr)
                    put("beforeJson", a.beforeJson ?: JSONObject.NULL)
                    put("afterJson", a.afterJson ?: JSONObject.NULL)
                    put("timestamp", a.timestamp)
                }
            )
        }
        root.put("auditLogs", auditArr)

        logAudit("BACKUP", 0L, AuditAction.BACKUP, "تصدير نسخة احتياطية كاملة (${txArr.length()} معاملة)")
        root.toString(2)
    }

    suspend fun restoreBackupJson(jsonString: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(jsonString)
            if (root.optString("app") != "SmartDaftarAI") {
                throw IllegalArgumentException("ملف النسخة الاحتياطية غير صالح لتطبيق المحاسب الذكي")
            }

            val currencies = mutableListOf<CurrencyEntity>()
            val cArr = root.getJSONArray("currencies")
            for (i in 0 until cArr.length()) {
                val o = cArr.getJSONObject(i)
                currencies += CurrencyEntity(
                    code = o.getString("code"),
                    nameAr = o.getString("nameAr"),
                    symbol = o.getString("symbol"),
                    rateToBaseMicros = o.getLong("rateToBaseMicros"),
                    isBase = o.optBoolean("isBase", false),
                    isCustom = o.optBoolean("isCustom", false),
                    decimals = o.optInt("decimals", 2)
                )
            }

            val categories = mutableListOf<CategoryEntity>()
            val catArr = root.getJSONArray("categories")
            for (i in 0 until catArr.length()) {
                val o = catArr.getJSONObject(i)
                categories += CategoryEntity(
                    id = o.getLong("id"),
                    nameAr = o.getString("nameAr"),
                    type = o.getString("type"),
                    iconName = o.optString("iconName", "more_horiz"),
                    colorHex = o.optString("colorHex", "#647470"),
                    isCustom = o.optBoolean("isCustom", false),
                    sortOrder = o.optInt("sortOrder", 0)
                )
            }

            val persons = mutableListOf<PersonEntity>()
            val pArr = root.getJSONArray("persons")
            for (i in 0 until pArr.length()) {
                val o = pArr.getJSONObject(i)
                persons += PersonEntity(
                    id = o.getLong("id"),
                    name = o.getString("name"),
                    phone = o.optString("phone", ""),
                    notes = o.optString("notes", ""),
                    createdAt = o.optLong("createdAt", DateUtils.now()),
                    updatedAt = o.optLong("updatedAt", DateUtils.now())
                )
            }

            val txs = mutableListOf<TransactionEntity>()
            val tArr = root.getJSONArray("transactions")
            for (i in 0 until tArr.length()) {
                txs += jsonToTransaction(tArr.getJSONObject(i))
            }

            val budgets = mutableListOf<BudgetEntity>()
            val bArr = root.optJSONArray("budgets") ?: JSONArray()
            for (i in 0 until bArr.length()) {
                val o = bArr.getJSONObject(i)
                budgets += BudgetEntity(
                    id = o.getLong("id"),
                    categoryId = if (o.isNull("categoryId")) null else o.getLong("categoryId"),
                    monthKey = o.getString("monthKey"),
                    currencyCode = o.getString("currencyCode"),
                    limitMinor = o.getLong("limitMinor"),
                    alertThresholdPercent = o.optInt("alertThresholdPercent", 80)
                )
            }

            db.withTransaction {
                db.budgetDao().deleteAll()
                db.transactionDao().deleteAll()
                db.personDao().deleteAll()
                db.categoryDao().deleteAll()
                db.currencyDao().deleteAll()

                if (currencies.isNotEmpty()) db.currencyDao().insertAllIgnore(currencies)
                else db.currencyDao().insertAllIgnore(SmartDaftarDatabase.defaultCurrencies())
                if (categories.isNotEmpty()) db.categoryDao().insertAll(categories)
                else db.categoryDao().insertAll(SmartDaftarDatabase.defaultCategories())
                if (persons.isNotEmpty()) db.personDao().insertAll(persons)
                if (txs.isNotEmpty()) db.transactionDao().insertAll(txs)
                if (budgets.isNotEmpty()) db.budgetDao().insertAll(budgets)

                logAudit("RESTORE", 0L, AuditAction.RESTORE, "استعادة نسخة احتياطية كاملة (${txs.size} معاملة)")
            }
            txs.size
        }
    }

    private suspend fun logAudit(
        entityType: String,
        entityId: Long,
        action: AuditAction,
        summaryAr: String,
        beforeJson: String? = null,
        afterJson: String? = null
    ) {
        db.auditLogDao().insert(
            AuditLogEntity(
                entityType = entityType,
                entityId = entityId,
                action = action.name,
                summaryAr = summaryAr,
                beforeJson = beforeJson,
                afterJson = afterJson,
                timestamp = DateUtils.now()
            )
        )
    }

    private fun transactionToJson(tx: TransactionEntity): JSONObject = JSONObject().apply {
        put("id", tx.id)
        put("type", tx.type)
        put("amountMinor", tx.amountMinor)
        put("currencyCode", tx.currencyCode)
        put("exchangeRateMicros", tx.exchangeRateMicros)
        put("categoryId", tx.categoryId ?: JSONObject.NULL)
        put("personId", tx.personId ?: JSONObject.NULL)
        put("relatedDebtId", tx.relatedDebtId ?: JSONObject.NULL)
        put("title", tx.title)
        put("notes", tx.notes)
        put("timestamp", tx.timestamp)
        put("dueDate", tx.dueDate ?: JSONObject.NULL)
        put("attachmentPath", tx.attachmentPath ?: JSONObject.NULL)
        put("source", tx.source)
        put("createdAt", tx.createdAt)
        put("updatedAt", tx.updatedAt)
    }

    private fun jsonToTransaction(o: JSONObject): TransactionEntity = TransactionEntity(
        id = o.getLong("id"),
        type = o.getString("type"),
        amountMinor = o.getLong("amountMinor"),
        currencyCode = o.getString("currencyCode"),
        exchangeRateMicros = o.getLong("exchangeRateMicros"),
        categoryId = if (o.isNull("categoryId")) null else o.getLong("categoryId"),
        personId = if (o.isNull("personId")) null else o.getLong("personId"),
        relatedDebtId = if (o.isNull("relatedDebtId")) null else o.getLong("relatedDebtId"),
        title = o.optString("title", ""),
        notes = o.optString("notes", ""),
        timestamp = o.optLong("timestamp", DateUtils.now()),
        dueDate = if (o.isNull("dueDate")) null else o.getLong("dueDate"),
        attachmentPath = if (o.isNull("attachmentPath")) null else o.getString("attachmentPath"),
        source = o.optString("source", EntrySource.MANUAL.name),
        createdAt = o.optLong("createdAt", DateUtils.now()),
        updatedAt = o.optLong("updatedAt", DateUtils.now())
    )

    private class MutableCurrencyAcc {
        var income = 0L
        var expense = 0L
        var lent = 0L
        var borrowed = 0L
        var repayRec = 0L
        var repayPaid = 0L
        var dailyInc = 0L
        var dailyExp = 0L
        var monthlyInc = 0L
        var monthlyExp = 0L
        var yearlyInc = 0L
        var yearlyExp = 0L
    }

    private class MutablePersonCurrAcc {
        var lent = 0L
        var borrowed = 0L
        var repaidToMe = 0L
        var repaidByMe = 0L
    }
}
