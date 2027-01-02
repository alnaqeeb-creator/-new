package com.smartdaftar.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.PersonEntity
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.data.repository.DashboardSnapshot
import com.smartdaftar.ai.domain.MoneyMath
import com.smartdaftar.ai.ui.components.CategoryDonutChart
import com.smartdaftar.ai.ui.components.EmptyPlaceholder
import com.smartdaftar.ai.ui.components.IncomeExpenseBarChart
import com.smartdaftar.ai.ui.components.KpiMiniCard
import com.smartdaftar.ai.ui.components.SectionCard
import com.smartdaftar.ai.ui.components.TransactionRowItem
import com.smartdaftar.ai.ui.components.maskedMoney
import com.smartdaftar.ai.ui.theme.LocalFinanceColors

@Composable
fun DashboardScreen(
    snapshot: DashboardSnapshot?,
    currencies: List<CurrencyEntity>,
    categories: List<CategoryEntity>,
    persons: List<PersonEntity>,
    hideAmounts: Boolean,
    onToggleHideAmounts: () -> Unit,
    onQuickAdd: (TransactionType) -> Unit,
    onOpenAi: () -> Unit,
    onOpenDebts: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenReports: () -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit
) {
    val fin = LocalFinanceColors.current
    val currMap = currencies.associateBy { it.code }
    val catMap = categories.associateBy { it.id }
    val personMap = persons.associateBy { it.id }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "المحاسب الذكي",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Smart Daftar • إدارة مالية شخصية",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onToggleHideAmounts) {
                        Icon(
                            if (hideAmounts) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "إخفاء أو إظهار المبالغ"
                        )
                    }
                    IconButton(onClick = onOpenAi) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "المساعد الذكي", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        if (snapshot == null) {
            item { EmptyPlaceholder("جاري تحميل البيانات...", "لحظة واحدة من فضلك") }
            return@LazyColumn
        }

        val baseSym = snapshot.baseCurrency.symbol

        // Hero Balance Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(fin.heroStart, fin.heroEnd)))
                    .padding(20.dp)
            ) {
                Column {
                    Text(
                        "الرصيد الشخصي المتاح (معادل ${snapshot.baseCurrency.nameAr})",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        maskedMoney(snapshot.unifiedAvailableBaseMinor, baseSym, hideAmounts),
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "صافي التدفق المالي: ${maskedMoney(snapshot.unifiedNetFlowBaseMinor, baseSym, hideAmounts)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFD6F5EC)
                    )
                    Spacer(Modifier.height(14.dp))

                    // Independent per-currency balances (never blindly mixed!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        snapshot.currencyBalances.forEach { cb ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(
                                        cb.currency.nameAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        maskedMoney(cb.availableBalanceMinor, cb.currency.symbol, hideAmounts),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Overdue / Due soon warning
        if (snapshot.overdueDebtsCount > 0) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDebts() },
                    shape = RoundedCornerShape(14.dp),
                    color = fin.expenseContainer
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = fin.expense)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "لديك ${snapshot.overdueDebtsCount} دين متأخر عن موعد الاستحقاق — اضغط للمراجعة",
                            color = fin.expense,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Quick Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionPill("مصروف", Icons.Default.ArrowUpward, fin.expense, fin.expenseContainer, Modifier.weight(1f)) {
                    onQuickAdd(TransactionType.EXPENSE)
                }
                QuickActionPill("إيراد", Icons.Default.ArrowDownward, fin.income, fin.incomeContainer, Modifier.weight(1f)) {
                    onQuickAdd(TransactionType.INCOME)
                }
                QuickActionPill("أقرضت", Icons.Default.SwapHoriz, fin.debtLent, fin.debtLentContainer, Modifier.weight(1f)) {
                    onQuickAdd(TransactionType.DEBT_LENT)
                }
                QuickActionPill("اقترضت", Icons.Default.AccountBalanceWallet, fin.debtBorrowed, fin.debtBorrowedContainer, Modifier.weight(1f)) {
                    onQuickAdd(TransactionType.DEBT_BORROWED)
                }
            }
        }

        // Core KPIs: Income / Expense
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMiniCard(
                    title = "إجمالي الدخل",
                    value = maskedMoney(snapshot.unifiedIncomeBaseMinor, baseSym, hideAmounts),
                    subtitle = "الشهر: ${maskedMoney(snapshot.unifiedMonthlyIncomeBaseMinor, baseSym, hideAmounts)}",
                    accent = fin.income,
                    container = fin.incomeContainer,
                    icon = Icons.Default.ArrowDownward,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTransactions
                )
                KpiMiniCard(
                    title = "إجمالي المصروفات",
                    value = maskedMoney(snapshot.unifiedExpenseBaseMinor, baseSym, hideAmounts),
                    subtitle = "الشهر: ${maskedMoney(snapshot.unifiedMonthlyExpenseBaseMinor, baseSym, hideAmounts)}",
                    accent = fin.expense,
                    container = fin.expenseContainer,
                    icon = Icons.Default.ArrowUpward,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTransactions
                )
            }
        }

        // Debt KPIs: Receivable / Payable + Lent / Borrowed
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMiniCard(
                    title = "ديون مستحقة لي",
                    value = maskedMoney(snapshot.unifiedReceivableBaseMinor, baseSym, hideAmounts),
                    subtitle = "أقرضت: ${maskedMoney(snapshot.unifiedLentBaseMinor, baseSym, hideAmounts)}",
                    accent = fin.debtLent,
                    container = fin.debtLentContainer,
                    icon = Icons.Default.SwapHoriz,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDebts
                )
                KpiMiniCard(
                    title = "ديون مستحقة عليّ",
                    value = maskedMoney(snapshot.unifiedPayableBaseMinor, baseSym, hideAmounts),
                    subtitle = "اقترضت: ${maskedMoney(snapshot.unifiedBorrowedBaseMinor, baseSym, hideAmounts)}",
                    accent = fin.debtBorrowed,
                    container = fin.debtBorrowedContainer,
                    icon = Icons.Default.AccountBalanceWallet,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDebts
                )
            }
        }

        // Daily & Monthly Summary Card
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("الملخص اليومي والشهري", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = onOpenReports) { Text("التقارير") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("اليوم", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("دخل: ${maskedMoney(snapshot.unifiedDailyIncomeBaseMinor, baseSym, hideAmounts)}", color = fin.income, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("مصروف: ${maskedMoney(snapshot.unifiedDailyExpenseBaseMinor, baseSym, hideAmounts)}", color = fin.expense, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("هذا الشهر", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("دخل: ${maskedMoney(snapshot.unifiedMonthlyIncomeBaseMinor, baseSym, hideAmounts)}", color = fin.income, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("مصروف: ${maskedMoney(snapshot.unifiedMonthlyExpenseBaseMinor, baseSym, hideAmounts)}", color = fin.expense, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Last 7 days bar chart
        item {
            SectionCard {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("حركة الدخل والمصاريف (آخر 7 أيام)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    IncomeExpenseBarChart(snapshot.last7DaysFlow, baseSym, hideAmounts)
                }
            }
        }

        // Category Donut Chart
        item {
            SectionCard {
                Column {
                    Text("توزيع مصاريف هذا الشهر", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    CategoryDonutChart(snapshot.monthlyTopCategories, baseSym, hideAmounts)
                }
            }
        }

        // Active Budgets Progress
        if (snapshot.activeBudgets.isNotEmpty()) {
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("متابعة الميزانية الشهرية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        snapshot.activeBudgets.take(4).forEach { bs ->
                            val label = bs.category?.nameAr ?: "الميزانية العامة"
                            val barColor = when {
                                bs.isExceeded -> fin.expense
                                bs.isNearLimit -> fin.gold
                                else -> fin.income
                            }
                            Column {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "${bs.percentUsed}% (${maskedMoney(bs.spentMinor, bs.currency.symbol, hideAmounts)})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = barColor
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (bs.percentUsed / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = barColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("آخر المعاملات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onOpenTransactions) { Text("عرض الكل") }
            }
        }

        if (snapshot.recentTransactions.isEmpty()) {
            item {
                EmptyPlaceholder(
                    "لا توجد معاملات بعد",
                    "استخدم الأزرار السريعة بالأعلى أو جرّب المساعد الذكي الصوتي لتسجيل أول عملية"
                )
            }
        } else {
            items(snapshot.recentTransactions, key = { it.id }) { tx ->
                TransactionRowItem(
                    tx = tx,
                    currency = currMap[tx.currencyCode],
                    category = tx.categoryId?.let { catMap[it] },
                    person = tx.personId?.let { personMap[it] },
                    hideAmounts = hideAmounts,
                    onClick = { onEditTransaction(tx) }
                )
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bg
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.Bold)
        }
    }
}
