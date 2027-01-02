package com.smartdaftar.ai.data.repository

import com.smartdaftar.ai.data.db.BudgetEntity
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.PersonEntity
import com.smartdaftar.ai.data.db.TransactionEntity

/**
 * Exact financial ledger balances strictly isolated per single currency.
 * We NEVER blindly add different currencies together.
 */
data class CurrencyBalance(
    val currency: CurrencyEntity,
    val totalIncomeMinor: Long = 0L,
    val totalExpenseMinor: Long = 0L,
    val totalLentMinor: Long = 0L,
    val totalBorrowedMinor: Long = 0L,
    val totalRepaymentReceivedMinor: Long = 0L,
    val totalRepaymentPaidMinor: Long = 0L,
    val dailyIncomeMinor: Long = 0L,
    val dailyExpenseMinor: Long = 0L,
    val monthlyIncomeMinor: Long = 0L,
    val monthlyExpenseMinor: Long = 0L,
    val yearlyIncomeMinor: Long = 0L,
    val yearlyExpenseMinor: Long = 0L
) {
    /** Remaining money others owe me (لك) */
    val receivableRemainingMinor: Long get() = totalLentMinor - totalRepaymentReceivedMinor

    /** Remaining money I owe others (عليّ) */
    val payableRemainingMinor: Long get() = totalBorrowedMinor - totalRepaymentPaidMinor

    /** Available cash calculated strictly from recorded transactions */
    val availableBalanceMinor: Long
        get() = totalIncomeMinor + totalBorrowedMinor + totalRepaymentReceivedMinor -
            totalExpenseMinor - totalLentMinor - totalRepaymentPaidMinor

    /** Net cash flow = Income - Expenses */
    val netCashFlowMinor: Long get() = totalIncomeMinor - totalExpenseMinor

    /** Monthly net cash flow = Monthly Income - Monthly Expenses */
    val monthlyNetFlowMinor: Long get() = monthlyIncomeMinor - monthlyExpenseMinor

    /** Net financial worth = Available + Receivable - Payable */
    val netWorthMinor: Long get() = availableBalanceMinor + receivableRemainingMinor - payableRemainingMinor
}

data class PersonCurrencyDebt(
    val currency: CurrencyEntity,
    val lentMinor: Long = 0L,
    val borrowedMinor: Long = 0L,
    val repaidToMeMinor: Long = 0L,
    val repaidByMeMinor: Long = 0L
) {
    val receivableRemainingMinor: Long get() = lentMinor - repaidToMeMinor
    val payableRemainingMinor: Long get() = borrowedMinor - repaidByMeMinor
    /** Positive = they owe me, Negative = I owe them */
    val netForMeMinor: Long get() = receivableRemainingMinor - payableRemainingMinor
}

data class DebtItemDetail(
    val debt: TransactionEntity,
    val currency: CurrencyEntity,
    val person: PersonEntity?,
    val repaidMinor: Long,
    val remainingMinor: Long,
    val isOverdue: Boolean,
    val daysToDue: Long?
)

data class PersonDebtSummary(
    val person: PersonEntity,
    val currencyBalances: List<PersonCurrencyDebt>,
    val activeDebtCount: Int,
    val overdueCount: Int,
    val lastTransactionAt: Long
)

data class CategorySpending(
    val category: CategoryEntity?,
    val nameAr: String,
    val colorHex: String,
    val amountBaseMinor: Long,
    val percentage: Int,
    val transactionCount: Int
)

data class BudgetStatus(
    val budget: BudgetEntity,
    val category: CategoryEntity?,
    val currency: CurrencyEntity,
    val spentMinor: Long,
    val remainingMinor: Long,
    val percentUsed: Int,
    val isNearLimit: Boolean,
    val isExceeded: Boolean
)

data class DailyFlowPoint(
    val dayLabel: String,
    val incomeBaseMinor: Long,
    val expenseBaseMinor: Long,
    val balanceBaseMinor: Long
)

data class PeriodComparison(
    val currentLabel: String,
    val previousLabel: String,
    val currentExpenseBaseMinor: Long,
    val previousExpenseBaseMinor: Long,
    val currentIncomeBaseMinor: Long,
    val previousIncomeBaseMinor: Long,
    val expenseDiffBaseMinor: Long,
    val expenseChangePercent: Int
)

data class DashboardSnapshot(
    val baseCurrency: CurrencyEntity,
    val currencyBalances: List<CurrencyBalance>,
    /** Unified totals explicitly converted to baseCurrency using each transaction's snapshot exchange rate */
    val unifiedIncomeBaseMinor: Long,
    val unifiedExpenseBaseMinor: Long,
    val unifiedAvailableBaseMinor: Long,
    val unifiedLentBaseMinor: Long,
    val unifiedBorrowedBaseMinor: Long,
    val unifiedReceivableBaseMinor: Long,
    val unifiedPayableBaseMinor: Long,
    val unifiedNetFlowBaseMinor: Long,
    val unifiedDailyIncomeBaseMinor: Long,
    val unifiedDailyExpenseBaseMinor: Long,
    val unifiedMonthlyIncomeBaseMinor: Long,
    val unifiedMonthlyExpenseBaseMinor: Long,
    val unifiedYearlyIncomeBaseMinor: Long,
    val unifiedYearlyExpenseBaseMinor: Long,
    val overdueDebtsCount: Int,
    val dueSoonDebtsCount: Int,
    val recentTransactions: List<TransactionEntity>,
    val monthlyTopCategories: List<CategorySpending>,
    val last7DaysFlow: List<DailyFlowPoint>,
    val activeBudgets: List<BudgetStatus>
)
