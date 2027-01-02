package com.smartdaftar.ai.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.PersonEntity
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.data.repository.CurrencyBalance
import com.smartdaftar.ai.data.repository.DebtItemDetail
import com.smartdaftar.ai.data.repository.PersonDebtSummary
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import com.smartdaftar.ai.ui.components.EmptyPlaceholder
import com.smartdaftar.ai.ui.components.KpiMiniCard
import com.smartdaftar.ai.ui.components.TransactionRowItem
import com.smartdaftar.ai.ui.components.maskedMoney
import com.smartdaftar.ai.ui.theme.LocalFinanceColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    personDebts: List<PersonDebtSummary>,
    currencyBalances: List<CurrencyBalance>,
    currencies: List<CurrencyEntity>,
    allTransactions: List<TransactionEntity>,
    hideAmounts: Boolean,
    loadPersonDebts: suspend (Long) -> List<DebtItemDetail>,
    onAddDebt: (TransactionType, String) -> Unit,
    onRecordRepayment: (debtId: Long, amountMinor: Long, notes: String) -> Unit,
    onEditTransaction: (TransactionEntity) -> Unit,
    onDeletePerson: (PersonEntity) -> Unit
) {
    val fin = LocalFinanceColors.current
    var query by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf("ALL") } // ALL, LENT, BORROWED, OVERDUE
    var selectedPerson by remember { mutableStateOf<PersonDebtSummary?>(null) }

    val filtered = personDebts.filter { summary ->
        val matchesQuery = query.isBlank() ||
            summary.person.name.contains(query, ignoreCase = true) ||
            summary.person.phone.contains(query, ignoreCase = true)
        val matchesTab = when (filterTab) {
            "LENT" -> summary.currencyBalances.any { it.receivableRemainingMinor > 0L }
            "BORROWED" -> summary.currencyBalances.any { it.payableRemainingMinor > 0L }
            "OVERDUE" -> summary.overdueCount > 0
            else -> true
        }
        matchesQuery && matchesTab
    }

    val currMap = currencies.associateBy { it.code }
    val baseBal = currencyBalances.firstOrNull { it.currency.isBase } ?: currencyBalances.firstOrNull()

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onAddDebt(TransactionType.DEBT_LENT, "") },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.Add, contentDescription = "إضافة دين")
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
                Text("الديون والحسابات الشخصية", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }

            // Per-currency debt summary
            if (currencyBalances.isNotEmpty()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMiniCard(
                            title = "مستحق لي (${baseBal?.currency?.symbol ?: ""})",
                            value = maskedMoney(baseBal?.receivableRemainingMinor ?: 0L, baseBal?.currency?.symbol ?: "", hideAmounts),
                            accent = fin.debtLent,
                            container = fin.debtLentContainer,
                            icon = Icons.Default.Payments,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMiniCard(
                            title = "مستحق عليّ (${baseBal?.currency?.symbol ?: ""})",
                            value = maskedMoney(baseBal?.payableRemainingMinor ?: 0L, baseBal?.currency?.symbol ?: "", hideAmounts),
                            accent = fin.debtBorrowed,
                            container = fin.debtBorrowedContainer,
                            icon = Icons.Default.Payments,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Search bar
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("ابحث باسم الشخص أو رقم الهاتف...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Filter chips
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL" to "الكل", "LENT" to "لي عندهم", "BORROWED" to "عليّ لهم", "OVERDUE" to "متأخرة").forEach { (key, label) ->
                        FilterChip(selected = filterTab == key, onClick = { filterTab = key }, label = { Text(label) })
                    }
                }
            }

            // Quick add lent / borrowed buttons
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onAddDebt(TransactionType.DEBT_LENT, "") },
                        modifier = Modifier.weight(1f)
                    ) { Text("أقرضت شخصاً") }
                    OutlinedButton(
                        onClick = { onAddDebt(TransactionType.DEBT_BORROWED, "") },
                        modifier = Modifier.weight(1f)
                    ) { Text("اقترضت من شخص") }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        "لا توجد حسابات ديون مطابقة",
                        "سجّل أول شخص أقرضته أو اقترضت منه أموالاً لمتابعة الرصيد والسداد تلقائياً",
                        icon = Icons.Default.Person
                    )
                }
            } else {
                items(filtered, key = { it.person.id }) { item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPerson = item },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, if (item.overdueCount > 0) fin.expense else fin.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            item.person.name.take(1),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(item.person.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        if (item.person.phone.isNotBlank()) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Spacer(Modifier.width(4.dp))
                                                Text(item.person.phone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                                if (item.overdueCount > 0) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = fin.expenseContainer) {
                                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Warning, contentDescription = null, tint = fin.expense, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("متأخر (${item.overdueCount})", style = MaterialTheme.typography.labelSmall, color = fin.expense, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            item.currencyBalances.forEach { cb ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(cb.currency.nameAr, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (cb.receivableRemainingMinor > 0L) {
                                            Text(
                                                "لي: ${maskedMoney(cb.receivableRemainingMinor, cb.currency.symbol, hideAmounts)}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = fin.debtLent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (cb.payableRemainingMinor > 0L) {
                                            Text(
                                                "عليّ: ${maskedMoney(cb.payableRemainingMinor, cb.currency.symbol, hideAmounts)}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = fin.debtBorrowed,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (cb.receivableRemainingMinor == 0L && cb.payableRemainingMinor == 0L) {
                                            Text("مسدد بالكامل ✓", style = MaterialTheme.typography.labelMedium, color = fin.income)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    selectedPerson?.let { summary ->
        val personTxs = allTransactions.filter { it.personId == summary.person.id }
        var debtDetails by remember(summary.person.id, allTransactions.size) { mutableStateOf<List<DebtItemDetail>>(emptyList()) }
        var repayTarget by remember { mutableStateOf<DebtItemDetail?>(null) }

        LaunchedEffect(summary.person.id, allTransactions.size) {
            debtDetails = loadPersonDebts(summary.person.id)
        }

        ModalBottomSheet(
            onDismissRequest = { selectedPerson = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(summary.person.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        if (summary.person.phone.isNotBlank()) {
                            Text(summary.person.phone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (personTxs.isEmpty()) {
                        IconButton(onClick = { onDeletePerson(summary.person); selectedPerson = null }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف الشخص", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { selectedPerson = null; onAddDebt(TransactionType.DEBT_LENT, summary.person.name) },
                        modifier = Modifier.weight(1f)
                    ) { Text("أقرضته") }
                    OutlinedButton(
                        onClick = { selectedPerson = null; onAddDebt(TransactionType.DEBT_BORROWED, summary.person.name) },
                        modifier = Modifier.weight(1f)
                    ) { Text("اقترضت منه") }
                }

                Text("الديون وتفاصيل السداد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (debtDetails.isEmpty()) {
                    Text("لا توجد ديون مسجلة بعد لهذا الشخص.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    debtDetails.forEach { d ->
                        val isLent = d.debt.type == TransactionType.DEBT_LENT.name
                        val pct = MoneyMath.percentage(d.repaidMinor, d.debt.amountMinor)
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${if (isLent) "أقرضته" else "اقترضت منه"} • ${d.debt.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (d.remainingMinor == 0L) "مسدد ✓" else if (d.isOverdue) "متأخر" else "نشط",
                                        color = if (d.remainingMinor == 0L) fin.income else if (d.isOverdue) fin.expense else fin.debtLent,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Text(
                                    "الأصلي: ${MoneyMath.formatWithCurrency(d.debt.amountMinor, d.currency.symbol)} | المسدد: ${MoneyMath.formatWithCurrency(d.repaidMinor, d.currency.symbol)} | المتبقي: ${MoneyMath.formatWithCurrency(d.remainingMinor, d.currency.symbol)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (d.debt.dueDate != null) {
                                    Text("تاريخ الاستحقاق: ${DateUtils.formatDate(d.debt.dueDate)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                LinearProgressIndicator(
                                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                                )
                                if (!d.debt.attachmentPath.isNullOrBlank()) {
                                    val file = File(d.debt.attachmentPath)
                                    if (file.exists()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("مرفق مرتبط بالدين", style = MaterialTheme.typography.labelSmall)
                                        }
                                        AsyncImage(
                                            model = file,
                                            contentDescription = "مرفق الدين",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                }
                                if (d.remainingMinor > 0L) {
                                    Button(
                                        onClick = { repayTarget = d },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(if (isLent) "تسجيل تحصيل (جزئي / كامل)" else "تسجيل سداد (جزئي / كامل)")
                                    }
                                }
                            }
                        }
                    }
                }

                Text("سجل جميع المعاملات مع ${summary.person.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                personTxs.forEach { tx ->
                    TransactionRowItem(
                        tx = tx,
                        currency = currMap[tx.currencyCode],
                        category = null,
                        person = summary.person,
                        hideAmounts = hideAmounts,
                        onClick = { onEditTransaction(tx) }
                    )
                }
            }
        }

        repayTarget?.let { target ->
            var repayAmountText by remember { mutableStateOf(MoneyMath.formatPlainInput(target.remainingMinor)) }
            var repayNotes by remember { mutableStateOf("") }
            var repayErr by remember { mutableStateOf<String?>(null) }

            AlertDialog(
                onDismissRequest = { repayTarget = null },
                title = { Text("تسجيل دفعة سداد") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "المتبقي على هذا الدين: ${MoneyMath.formatWithCurrency(target.remainingMinor, target.currency.symbol)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = repayAmountText,
                            onValueChange = { repayAmountText = it; repayErr = null },
                            label = { Text("مبلغ السداد") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true
                        )
                        OutlinedButton(
                            onClick = { repayAmountText = MoneyMath.formatPlainInput(target.remainingMinor) }
                        ) { Text("سداد كامل المتبقي") }
                        OutlinedTextField(
                            value = repayNotes,
                            onValueChange = { repayNotes = it },
                            label = { Text("ملاحظات (اختياري)") },
                            singleLine = true
                        )
                        if (repayErr != null) Text(repayErr!!, color = MaterialTheme.colorScheme.error)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val minor = MoneyMath.parseToMinor(repayAmountText)
                        if (minor == null || minor > target.remainingMinor) {
                            repayErr = "أدخل مبلغاً صحيحاً لا يتجاوز المتبقي"
                            return@Button
                        }
                        onRecordRepayment(target.debt.id, minor, repayNotes)
                        repayTarget = null
                    }) { Text("تأكيد السداد") }
                },
                dismissButton = {
                    TextButton(onClick = { repayTarget = null }) { Text("إلغاء") }
                }
            )
        }
    }
}
