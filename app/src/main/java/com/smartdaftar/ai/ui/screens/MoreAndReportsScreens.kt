package com.smartdaftar.ai.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.smartdaftar.ai.data.db.AuditLogEntity
import com.smartdaftar.ai.data.db.BudgetEntity
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CategoryType
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.prefs.AiProvider
import com.smartdaftar.ai.data.prefs.ThemeMode
import com.smartdaftar.ai.data.prefs.UserSettings
import com.smartdaftar.ai.data.repository.DashboardSnapshot
import com.smartdaftar.ai.data.repository.PeriodComparison
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import com.smartdaftar.ai.export.ReportExporter
import com.smartdaftar.ai.security.BiometricHelper
import com.smartdaftar.ai.ui.components.BalanceTrendLineChart
import com.smartdaftar.ai.ui.components.CategoryDonutChart
import com.smartdaftar.ai.ui.components.SectionCard
import com.smartdaftar.ai.ui.components.maskedMoney
import com.smartdaftar.ai.ui.theme.LocalFinanceColors
import com.smartdaftar.ai.viewmodel.SmartDaftarViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MoreSection(val titleAr: String) {
    HUB("المزيد والإعدادات"),
    REPORTS("التقارير والتحليلات"),
    BUDGETS("الميزانية الشخصية"),
    CURRENCIES("العملات وأسعار الصرف"),
    CATEGORIES("إدارة التصنيفات"),
    SECURITY("الأمان والنسخ الاحتياطي"),
    NOTIFICATIONS("الإشعارات والتذكيرات"),
    AUDIT_LOG("سجل التعديلات"),
    AI_SETTINGS("إعدادات الذكاء الاصطناعي")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoreScreen(
    initialSection: MoreSection = MoreSection.HUB,
    viewModel: SmartDaftarViewModel,
    dashboard: DashboardSnapshot?,
    periodComparison: PeriodComparison?,
    currencies: List<CurrencyEntity>,
    categories: List<CategoryEntity>,
    budgets: List<BudgetEntity>,
    auditLogs: List<AuditLogEntity>,
    settings: UserSettings,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit
) {
    var section by remember(initialSection) { mutableStateOf(initialSection) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize()) {
        if (section != MoreSection.HUB) {
            TopAppBar(
                title = { Text(section.titleAr, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { section = MoreSection.HUB }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }

        when (section) {
            MoreSection.HUB -> MoreHubContent(settings, viewModel) { section = it }
            MoreSection.REPORTS -> ReportsContent(dashboard, periodComparison, settings.hideAmounts, onExportPdf, onExportExcel)
            MoreSection.BUDGETS -> BudgetsContent(dashboard, budgets, categories, currencies, settings.hideAmounts, viewModel)
            MoreSection.CURRENCIES -> CurrenciesContent(currencies, viewModel)
            MoreSection.CATEGORIES -> CategoriesContent(categories, viewModel)
            MoreSection.SECURITY -> SecurityAndBackupContent(context, scope, settings, viewModel)
            MoreSection.NOTIFICATIONS -> NotificationsContent(settings, viewModel)
            MoreSection.AUDIT_LOG -> AuditLogContent(auditLogs)
            MoreSection.AI_SETTINGS -> AiSettingsContent(viewModel)
        }
    }
}

@Composable
private fun MoreHubContent(
    settings: UserSettings,
    viewModel: SmartDaftarViewModel,
    onSelect: (MoreSection) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("المزيد والإعدادات", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
        }

        item { MoreRow("التقارير والتحليلات + PDF / Excel", "تقارير يومية وشهرية وسنوية ومقارنة وتصدير", Icons.Default.Assessment) { onSelect(MoreSection.REPORTS) } }
        item { MoreRow("إدارة الميزانية الشخصية", "حدود شهرية ولكل تصنيف مع نصائح توفير", Icons.Default.Savings) { onSelect(MoreSection.BUDGETS) } }
        item { MoreRow("العملات وأسعار الصرف", "YER / USD / SAR وإضافة عملات جديدة", Icons.Default.CurrencyExchange) { onSelect(MoreSection.CURRENCIES) } }
        item { MoreRow("إدارة التصنيفات الشخصية", "إضافة وتعديل تصنيفات المصاريف والإيرادات", Icons.Default.Category) { onSelect(MoreSection.CATEGORIES) } }
        item { MoreRow("إعدادات الذكاء الاصطناعي (API)", "ربط Gemini أو OpenAI بشكل مشفر وآمن", Icons.Default.AutoAwesome) { onSelect(MoreSection.AI_SETTINGS) } }
        item { MoreRow("الأمان والنسخ الاحتياطي", "رمز PIN، البصمة، التصدير والاستعادة", Icons.Default.Lock) { onSelect(MoreSection.SECURITY) } }
        item { MoreRow("الإشعارات والتذكيرات", "الديون المتأخرة، التذكير اليومي، الميزانية", Icons.Default.Notifications) { onSelect(MoreSection.NOTIFICATIONS) } }
        item { MoreRow("سجل التعديلات", "تتبع جميع عمليات الإضافة والتعديل والحذف", Icons.Default.History) { onSelect(MoreSection.AUDIT_LOG) } }

        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("مظهر التطبيق", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.labelAr) }
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun MoreRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ReportsContent(
    dashboard: DashboardSnapshot?,
    comparison: PeriodComparison?,
    hideAmounts: Boolean,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit
) {
    val fin = LocalFinanceColors.current
    if (dashboard == null) return
    val baseSym = dashboard.baseCurrency.symbol

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onExportPdf, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("تصدير PDF")
                }
                OutlinedButton(onClick = onExportExcel, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.TableChart, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("تصدير Excel")
                }
            }
        }

        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ملخص الفترات (معادل $baseSym)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("اليوم: دخل ${maskedMoney(dashboard.unifiedDailyIncomeBaseMinor, baseSym, hideAmounts)} | مصروف ${maskedMoney(dashboard.unifiedDailyExpenseBaseMinor, baseSym, hideAmounts)}")
                    Text("هذا الشهر: دخل ${maskedMoney(dashboard.unifiedMonthlyIncomeBaseMinor, baseSym, hideAmounts)} | مصروف ${maskedMoney(dashboard.unifiedMonthlyExpenseBaseMinor, baseSym, hideAmounts)}")
                    Text("هذا العام: دخل ${maskedMoney(dashboard.unifiedYearlyIncomeBaseMinor, baseSym, hideAmounts)} | مصروف ${maskedMoney(dashboard.unifiedYearlyExpenseBaseMinor, baseSym, hideAmounts)}")
                    Text("الديون لك: ${maskedMoney(dashboard.unifiedReceivableBaseMinor, baseSym, hideAmounts)} | عليك: ${maskedMoney(dashboard.unifiedPayableBaseMinor, baseSym, hideAmounts)}")
                }
            }
        }

        if (comparison != null) {
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("مقارنة الشهر الحالي بالسابق", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${comparison.currentLabel}: ${maskedMoney(comparison.currentExpenseBaseMinor, baseSym, hideAmounts)}")
                        Text("${comparison.previousLabel}: ${maskedMoney(comparison.previousExpenseBaseMinor, baseSym, hideAmounts)}")
                        val color = if (comparison.expenseDiffBaseMinor > 0L) fin.expense else fin.income
                        Text(
                            "التغيير: ${comparison.expenseChangePercent}% (${maskedMoney(kotlin.math.abs(comparison.expenseDiffBaseMinor), baseSym, hideAmounts)})",
                            color = color,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            SectionCard {
                Column {
                    Text("تطور الرصيد الشخصي (آخر 7 أيام)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    BalanceTrendLineChart(dashboard.last7DaysFlow, baseSym, hideAmounts)
                }
            }
        }

        item {
            SectionCard {
                Column {
                    Text("أكثر التصنيفات استهلاكاً للمال", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    CategoryDonutChart(dashboard.monthlyTopCategories, baseSym, hideAmounts)
                }
            }
        }

        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الأرصدة المستقلة حسب كل عملة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    dashboard.currencyBalances.forEach { cb ->
                        Column {
                            Text(cb.currency.nameAr, fontWeight = FontWeight.Bold)
                            Text(
                                "متاح: ${maskedMoney(cb.availableBalanceMinor, cb.currency.symbol, hideAmounts)} | دخل: ${maskedMoney(cb.totalIncomeMinor, cb.currency.symbol, hideAmounts)} | مصروف: ${maskedMoney(cb.totalExpenseMinor, cb.currency.symbol, hideAmounts)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetsContent(
    dashboard: DashboardSnapshot?,
    budgets: List<BudgetEntity>,
    categories: List<CategoryEntity>,
    currencies: List<CurrencyEntity>,
    hideAmounts: Boolean,
    viewModel: SmartDaftarViewModel
) {
    val fin = LocalFinanceColors.current
    var showAdd by remember { mutableStateOf(false) }
    val monthKey = DateUtils.monthKey()
    val expenseCats = categories.filter { it.type == CategoryType.EXPENSE.name }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Button(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("إضافة / تعديل ميزانية شهرية")
            }
        }

        val active = dashboard?.activeBudgets.orEmpty()
        items(active, key = { it.budget.id }) { bs ->
            val label = bs.category?.nameAr ?: "الميزانية الشهرية العامة"
            val barColor = when {
                bs.isExceeded -> fin.expense
                bs.isNearLimit -> fin.gold
                else -> fin.income
            }
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { viewModel.deleteBudget(bs.budget) }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (bs.percentUsed / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = barColor
                    )
                    Text(
                        "المصروف: ${maskedMoney(bs.spentMinor, bs.currency.symbol, hideAmounts)} / ${maskedMoney(bs.budget.limitMinor, bs.currency.symbol, hideAmounts)} (${bs.percentUsed}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = barColor
                    )
                    Text(
                        if (bs.remainingMinor >= 0L) "المتبقي: ${maskedMoney(bs.remainingMinor, bs.currency.symbol, hideAmounts)}"
                        else "تجاوز بمقدار: ${maskedMoney(-bs.remainingMinor, bs.currency.symbol, hideAmounts)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        if (dashboard != null && dashboard.monthlyTopCategories.isNotEmpty()) {
            val top = dashboard.monthlyTopCategories.first()
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("💡 اقتراح لتقليل المصاريف", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "أعلى بند إنفاق لك هذا الشهر هو «${top.nameAr}» بنسبة ${top.percentage}%. خفضه بنسبة 15% فقط سيوفر لك ${maskedMoney((top.amountBaseMinor * 15L) / 100L, dashboard.baseCurrency.symbol, hideAmounts)}.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        var amountText by remember { mutableStateOf("") }
        var selectedCurr by remember { mutableStateOf(currencies.firstOrNull { it.isBase }?.code ?: "YER") }
        var selectedCatId by remember { mutableStateOf<Long?>(null) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("ضبط ميزانية شهر ${DateUtils.formatMonthArabic(monthKey)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("الحد الشهري") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        currencies.forEach { c ->
                            FilterChip(selected = selectedCurr == c.code, onClick = { selectedCurr = c.code }, label = { Text(c.code) })
                        }
                    }
                    Text("التصنيف (اتركه «الكل» للميزانية العامة):", style = MaterialTheme.typography.labelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = selectedCatId == null, onClick = { selectedCatId = null }, label = { Text("الكل") })
                        expenseCats.forEach { c ->
                            FilterChip(selected = selectedCatId == c.id, onClick = { selectedCatId = c.id }, label = { Text(c.nameAr) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val minor = MoneyMath.parseToMinor(amountText) ?: return@Button
                    viewModel.saveBudget(
                        BudgetEntity(
                            categoryId = selectedCatId,
                            monthKey = monthKey,
                            currencyCode = selectedCurr,
                            limitMinor = minor
                        )
                    )
                    showAdd = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun CurrenciesContent(currencies: List<CurrencyEntity>, viewModel: SmartDaftarViewModel) {
    var showDialog by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<CurrencyEntity?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Button(onClick = { editTarget = null; showDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("إضافة عملة جديدة")
            }
        }
        items(currencies, key = { it.code }) { c ->
            SectionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${c.nameAr} (${c.code} - ${c.symbol})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (c.isBase) "العملة الأساسية للتقارير الموحدة"
                            else "سعر الصرف: 1 ${c.code} = ${MoneyMath.formatRate(c.rateToBaseMicros)} من العملة الأساسية",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        if (!c.isBase) {
                            TextButton(onClick = { viewModel.setBaseCurrency(c.code) }) { Text("أساسية") }
                        }
                        TextButton(onClick = { editTarget = c; showDialog = true }) { Text("تعديل") }
                    }
                }
            }
        }
    }

    if (showDialog) {
        var code by remember { mutableStateOf(editTarget?.code.orEmpty()) }
        var name by remember { mutableStateOf(editTarget?.nameAr.orEmpty()) }
        var symbol by remember { mutableStateOf(editTarget?.symbol.orEmpty()) }
        var rate by remember { mutableStateOf(editTarget?.let { MoneyMath.formatRate(it.rateToBaseMicros) } ?: "1") }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editTarget == null) "إضافة عملة" else "تعديل سعر الصرف") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(code, { code = it.uppercase() }, label = { Text("الرمز العالمي (مثل EUR)") }, enabled = editTarget == null, singleLine = true)
                    OutlinedTextField(name, { name = it }, label = { Text("الاسم بالعربي (مثل اليورو)") }, singleLine = true)
                    OutlinedTextField(symbol, { symbol = it }, label = { Text("الرمز المختصر (مثل €)") }, singleLine = true)
                    if (editTarget?.isBase != true) {
                        OutlinedTextField(rate, { rate = it }, label = { Text("سعر الصرف مقابل العملة الأساسية") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val r = MoneyMath.parseRateToMicros(rate) ?: return@Button
                    if (code.isBlank() || name.isBlank()) return@Button
                    viewModel.saveCurrency(
                        CurrencyEntity(
                            code = code.trim().uppercase(),
                            nameAr = name.trim(),
                            symbol = symbol.trim().ifEmpty { code.trim().uppercase() },
                            rateToBaseMicros = if (editTarget?.isBase == true) 1_000_000L else r,
                            isBase = editTarget?.isBase == true,
                            isCustom = editTarget?.isCustom ?: true
                        )
                    )
                    showDialog = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun CategoriesContent(categories: List<CategoryEntity>, viewModel: SmartDaftarViewModel) {
    var showAdd by remember { mutableStateOf(false) }
    var filterType by remember { mutableStateOf(CategoryType.EXPENSE) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filterType == CategoryType.EXPENSE, onClick = { filterType = CategoryType.EXPENSE }, label = { Text("تصنيفات المصاريف") })
                FilterChip(selected = filterType == CategoryType.INCOME, onClick = { filterType = CategoryType.INCOME }, label = { Text("تصنيفات الإيرادات") })
            }
        }
        item {
            Button(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("إنشاء تصنيف خاص جديد")
            }
        }
        items(categories.filter { it.type == filterType.name }, key = { it.id }) { cat ->
            SectionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(cat.nameAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (cat.isCustom) {
                        IconButton(onClick = { viewModel.deleteCategory(cat) }) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Text("افتراضي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("تصنيف خاص جديد") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("اسم التصنيف") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    if (name.isBlank()) return@Button
                    viewModel.saveCategory(
                        CategoryEntity(
                            nameAr = name.trim(),
                            type = filterType.name,
                            iconName = "more_horiz",
                            colorHex = if (filterType == CategoryType.EXPENSE) "#0B6E5B" else "#0E8A56",
                            isCustom = true
                        )
                    )
                    showAdd = false
                }) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun SecurityAndBackupContent(
    context: Context,
    scope: kotlinx.coroutines.CoroutineScope,
    settings: UserSettings,
    viewModel: SmartDaftarViewModel
) {
    var showPinDialog by remember { mutableStateOf(false) }
    val canBio = remember { BiometricHelper.canAuthenticate(context) }

    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.buildBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }
                viewModel.emitMessage("تم حفظ النسخة الاحتياطية بنجاح")
            }
        }
    }

    val backupLoader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }
                if (json.isNotBlank()) viewModel.restoreFromJson(json)
            }
        }
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("قفل التطبيق والخصوصية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("قفل برقم PIN (${if (viewModel.secure.hasPin()) "مفعّل" else "غير مفعّل"})")
                        if (viewModel.secure.hasPin()) {
                            TextButton(onClick = { viewModel.disablePin() }) { Text("إيقاف") }
                        } else {
                            Button(onClick = { showPinDialog = true }) { Text("تفعيل") }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("بصمة الإصبع")
                            if (!canBio) Text("غير مدعومة أو غير مسجلة على هذا الجهاز", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.biometricEnabled, enabled = canBio && viewModel.secure.hasPin(), onCheckedChange = { viewModel.setBiometric(it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("منع لقطات الشاشة (حماية إضافية)")
                        Switch(checked = settings.flagSecureEnabled, onCheckedChange = { viewModel.setFlagSecure(it) })
                    }
                }
            }
        }

        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "تحتفظ النسخة الاحتياطية بجميع العملات والتصنيفات والأشخاص والمعاملات والديون والميزانيات. لا تتضمن النسخة مفتاح API السري لحمايتك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { backupSaver.launch("SmartDaftar_Backup_${DateUtils.formatDate(DateUtils.now()).replace('/', '-')}.json") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("تصدير نسخة احتياطية كاملة (JSON)") }
                    OutlinedButton(
                        onClick = { backupLoader.launch(arrayOf("application/json", "text/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("استعادة نسخة احتياطية") }
                }
            }
        }
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("تعيين رمز PIN (4-6 أرقام)") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    label = { Text("رمز PIN") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (pin.length in 4..6) {
                        viewModel.setPinCode(pin)
                        showPinDialog = false
                    }
                }) { Text("تفعيل القفل") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun NotificationsContent(settings: UserSettings, viewModel: SmartDaftarViewModel) {
    var daily by remember(settings) { mutableStateOf(settings.dailyExpenseReminderEnabled) }
    var summary by remember(settings) { mutableStateOf(settings.dailySummaryEnabled) }
    var debts by remember(settings) { mutableStateOf(settings.debtAlertsEnabled) }
    var budget by remember(settings) { mutableStateOf(settings.budgetAlertsEnabled) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToggleRow("تذكير بمواعيد الديون والمتأخرات", debts) { debts = it }
                    ToggleRow("تذكير يومي بتسجيل المصاريف", daily) { daily = it }
                    ToggleRow("ملخص مالي يومي اختياري", summary) { summary = it }
                    ToggleRow("تنبيه عند الاقتراب أو تجاوز الميزانية", budget) { budget = it }
                    Button(
                        onClick = { viewModel.setReminders(daily, summary, debts, budget) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حفظ إعدادات التنبيهات") }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AuditLogContent(logs: List<AuditLogEntity>) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (logs.isEmpty()) {
            item { Text("لا توجد تعديلات مسجلة بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(logs, key = { it.id }) { log ->
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(log.summaryAr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${log.action} • ${DateUtils.formatDateTime(log.timestamp)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiSettingsContent(viewModel: SmartDaftarViewModel) {
    var provider by remember { mutableStateOf(viewModel.secure.getAiProvider()) }
    var apiKey by remember { mutableStateOf(viewModel.secure.getAiApiKey()) }
    var model by remember { mutableStateOf(viewModel.secure.getAiModel()) }
    var baseUrl by remember { mutableStateOf(viewModel.secure.getCustomBaseUrl()) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ربط واجهة الذكاء الاصطناعي الحقيقية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "يُحفظ مفتاح API مشفراً داخل Android Keystore على جهازك فقط ولا يتم رفعه أو تضمينه في النسخ الاحتياطية. بدون مفتاح، يعمل المساعد عبر المحرك العربي المحلي دون إنترنت.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiProvider.entries.forEach { p ->
                            FilterChip(
                                selected = provider == p,
                                onClick = {
                                    provider = p
                                    if (p == AiProvider.GEMINI && model.startsWith("gpt")) model = "gemini-2.5-flash"
                                    if (p == AiProvider.OPENAI_COMPATIBLE && model.startsWith("gemini")) model = "gpt-4o-mini"
                                },
                                label = { Text(p.labelAr) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("مفتاح API (سري ومشفر)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("اسم النموذج (مثل gemini-2.5-flash)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (provider == AiProvider.OPENAI_COMPATIBLE) {
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("رابط Base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Button(
                        onClick = { viewModel.saveAiConfig(provider, apiKey, model, baseUrl) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("حفظ مشفر") }
                }
            }
        }
    }
}
