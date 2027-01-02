package com.smartdaftar.ai.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.PersonEntity
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.data.repository.DashboardSnapshot
import com.smartdaftar.ai.ui.components.EmptyPlaceholder
import com.smartdaftar.ai.ui.components.KpiMiniCard
import com.smartdaftar.ai.ui.components.TransactionRowItem
import com.smartdaftar.ai.ui.components.maskedMoney
import com.smartdaftar.ai.ui.theme.LocalFinanceColors

@Composable
fun TransactionsScreen(
    transactions: List<TransactionEntity>,
    dashboard: DashboardSnapshot?,
    currencies: List<CurrencyEntity>,
    categories: List<CategoryEntity>,
    persons: List<PersonEntity>,
    hideAmounts: Boolean,
    onAddTransaction: (TransactionType) -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit
) {
    val fin = LocalFinanceColors.current
    var tabIdx by remember { mutableIntStateOf(0) } // 0 = All, 1 = Expenses, 2 = Income
    var query by remember { mutableStateOf("") }
    var selectedCurrency by remember { mutableStateOf<String?>(null) }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }

    val currMap = currencies.associateBy { it.code }
    val catMap = categories.associateBy { it.id }
    val personMap = persons.associateBy { it.id }
    val baseSym = dashboard?.baseCurrency?.symbol ?: "ر.ي"

    val filtered = transactions.filter { tx ->
        val matchesTab = when (tabIdx) {
            1 -> tx.type == TransactionType.EXPENSE.name
            2 -> tx.type == TransactionType.INCOME.name
            else -> true
        }
        val matchesCurr = selectedCurrency == null || tx.currencyCode == selectedCurrency
        val matchesCat = selectedCategoryId == null || tx.categoryId == selectedCategoryId
        val pName = tx.personId?.let { personMap[it]?.name }.orEmpty()
        val cName = tx.categoryId?.let { catMap[it]?.nameAr }.orEmpty()
        val matchesQ = query.isBlank() ||
            tx.title.contains(query, ignoreCase = true) ||
            tx.notes.contains(query, ignoreCase = true) ||
            pName.contains(query, ignoreCase = true) ||
            cName.contains(query, ignoreCase = true)
        matchesTab && matchesCurr && matchesCat && matchesQ
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    val t = if (tabIdx == 2) TransactionType.INCOME else TransactionType.EXPENSE
                    onAddTransaction(t)
                },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة عملية")
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("المصاريف والإيرادات", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }

            item {
                val options = listOf("الكل", "المصاريف", "الإيرادات")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = tabIdx == idx,
                            onClick = { tabIdx = idx; selectedCategoryId = null },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size)
                        ) { Text(label) }
                    }
                }
            }

            // Period totals (Daily / Monthly / Yearly)
            if (dashboard != null) {
                item {
                    when (tabIdx) {
                        1 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiMiniCard("اليوم", maskedMoney(dashboard.unifiedDailyExpenseBaseMinor, baseSym, hideAmounts), fin.expense, fin.expenseContainer, Icons.Default.ArrowUpward, Modifier.weight(1f))
                            KpiMiniCard("الشهر", maskedMoney(dashboard.unifiedMonthlyExpenseBaseMinor, baseSym, hideAmounts), fin.expense, fin.expenseContainer, Icons.Default.ArrowUpward, Modifier.weight(1f))
                            KpiMiniCard("السنة", maskedMoney(dashboard.unifiedYearlyExpenseBaseMinor, baseSym, hideAmounts), fin.expense, fin.expenseContainer, Icons.Default.ArrowUpward, Modifier.weight(1f))
                        }
                        2 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiMiniCard("اليوم", maskedMoney(dashboard.unifiedDailyIncomeBaseMinor, baseSym, hideAmounts), fin.income, fin.incomeContainer, Icons.Default.ArrowDownward, Modifier.weight(1f))
                            KpiMiniCard("الشهر", maskedMoney(dashboard.unifiedMonthlyIncomeBaseMinor, baseSym, hideAmounts), fin.income, fin.incomeContainer, Icons.Default.ArrowDownward, Modifier.weight(1f))
                            KpiMiniCard("السنة", maskedMoney(dashboard.unifiedYearlyIncomeBaseMinor, baseSym, hideAmounts), fin.income, fin.incomeContainer, Icons.Default.ArrowDownward, Modifier.weight(1f))
                        }
                        else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiMiniCard("دخل الشهر", maskedMoney(dashboard.unifiedMonthlyIncomeBaseMinor, baseSym, hideAmounts), fin.income, fin.incomeContainer, Icons.Default.ArrowDownward, Modifier.weight(1f))
                            KpiMiniCard("مصاريف الشهر", maskedMoney(dashboard.unifiedMonthlyExpenseBaseMinor, baseSym, hideAmounts), fin.expense, fin.expenseContainer, Icons.Default.ArrowUpward, Modifier.weight(1f))
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("ابحث بالوصف أو التصنيف أو الشخص أو الملاحظات...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Currency filter
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = selectedCurrency == null, onClick = { selectedCurrency = null }, label = { Text("كل العملات") })
                    currencies.forEach { c ->
                        FilterChip(
                            selected = selectedCurrency == c.code,
                            onClick = { selectedCurrency = if (selectedCurrency == c.code) null else c.code },
                            label = { Text(c.nameAr) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        "لا توجد معاملات مطابقة",
                        "اضغط على زر الإضافة لتسجيل مصروف أو إيراد جديد",
                        icon = Icons.AutoMirrored.Filled.ReceiptLong
                    )
                }
            } else {
                items(filtered, key = { it.id }) { tx ->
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
}
