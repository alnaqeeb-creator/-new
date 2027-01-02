package com.smartdaftar.ai.ui.sheets

import android.app.DatePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CategoryType
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.PersonEntity
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionFormSheet(
    initialType: TransactionType = TransactionType.EXPENSE,
    existingTx: TransactionEntity? = null,
    initialPersonName: String = "",
    currencies: List<CurrencyEntity>,
    categories: List<CategoryEntity>,
    persons: List<PersonEntity>,
    defaultCurrencyCode: String,
    onDismiss: () -> Unit,
    onSaveNew: (
        type: TransactionType,
        amountMinor: Long,
        currencyCode: String,
        title: String,
        categoryId: Long?,
        personName: String?,
        personPhone: String,
        notes: String,
        timestamp: Long,
        dueDate: Long?,
        attachmentUri: Uri?,
        customRateMicros: Long?
    ) -> Unit,
    onUpdateExisting: (TransactionEntity) -> Unit = {},
    onDeleteExisting: ((TransactionEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedType by remember {
        mutableStateOf(existingTx?.let { runCatching { TransactionType.valueOf(it.type) }.getOrNull() } ?: initialType)
    }
    var amountText by remember {
        mutableStateOf(existingTx?.let { MoneyMath.formatPlainInput(it.amountMinor) }.orEmpty())
    }
    var selectedCurrency by remember {
        mutableStateOf(existingTx?.currencyCode ?: defaultCurrencyCode.ifEmpty { currencies.firstOrNull()?.code ?: "YER" })
    }
    var customRateText by remember {
        mutableStateOf(
            existingTx?.let { MoneyMath.formatRate(it.exchangeRateMicros) }
                ?: currencies.firstOrNull { it.code == selectedCurrency }?.let { MoneyMath.formatRate(it.rateToBaseMicros) }
                ?: "1"
        )
    }
    var titleText by remember { mutableStateOf(existingTx?.title.orEmpty()) }
    var notesText by remember { mutableStateOf(existingTx?.notes.orEmpty()) }
    var selectedCategoryId by remember { mutableStateOf(existingTx?.categoryId) }
    var personName by remember {
        mutableStateOf(
            existingTx?.personId?.let { id -> persons.firstOrNull { it.id == id }?.name }.orEmpty()
                .ifEmpty { initialPersonName }
        )
    }
    var personPhone by remember { mutableStateOf("") }
    var txTimestamp by remember { mutableLongStateOf(existingTx?.timestamp ?: DateUtils.now()) }
    var dueDate by remember { mutableStateOf(existingTx?.dueDate) }
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachmentUri = uri
    }

    val selectableTypes = listOf(
        TransactionType.EXPENSE,
        TransactionType.INCOME,
        TransactionType.DEBT_LENT,
        TransactionType.DEBT_BORROWED
    )
    val currObj = currencies.firstOrNull { it.code == selectedCurrency }
    val showCategories = selectedType == TransactionType.EXPENSE || selectedType == TransactionType.INCOME
    val typedCategories = categories.filter {
        it.type == if (selectedType == TransactionType.EXPENSE) CategoryType.EXPENSE.name else CategoryType.INCOME.name
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (existingTx == null) "تسجيل عملية جديدة" else "تعديل العملية",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            if (existingTx == null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    selectableTypes.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = {
                                selectedType = t
                                selectedCategoryId = null
                            },
                            label = { Text(t.labelAr) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = { Text("المبلغ (${currObj?.symbol ?: selectedCurrency})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Text("العملة", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                currencies.forEach { c ->
                    FilterChip(
                        selected = selectedCurrency == c.code,
                        onClick = {
                            selectedCurrency = c.code
                            customRateText = MoneyMath.formatRate(c.rateToBaseMicros)
                        },
                        label = { Text("${c.nameAr} (${c.symbol})") }
                    )
                }
            }

            if (currObj != null && !currObj.isBase) {
                OutlinedTextField(
                    value = customRateText,
                    onValueChange = { customRateText = it },
                    label = { Text("سعر الصرف وقت العملية (مقابل العملة الأساسية)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            if (selectedType.isDebt) {
                OutlinedTextField(
                    value = personName,
                    onValueChange = { personName = it; errorMsg = null },
                    label = { Text(if (selectedType == TransactionType.DEBT_LENT) "اسم الشخص الذي أقرضته" else "اسم الشخص الذي اقترضت منه") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                if (persons.isNotEmpty() && personName.isBlank()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        persons.take(6).forEach { p ->
                            FilterChip(
                                selected = false,
                                onClick = { personName = p.name; personPhone = p.phone },
                                label = { Text(p.name) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = personPhone,
                    onValueChange = { personPhone = it },
                    label = { Text("رقم الهاتف (اختياري)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            if (showCategories) {
                Text("التصنيف", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    typedCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                selectedCategoryId = cat.id
                                if (titleText.isBlank()) titleText = cat.nameAr
                            },
                            label = { Text(cat.nameAr) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = { Text("وصف العملية") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = txTimestamp }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                cal.set(y, m, d)
                                txTimestamp = cal.timeInMillis
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("التاريخ: ${DateUtils.formatDate(txTimestamp)}")
                }

                if (selectedType.isDebt) {
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = dueDate ?: DateUtils.daysFromNow(7) }
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    cal.set(y, m, d, 23, 59, 0)
                                    dueDate = cal.timeInMillis
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(dueDate?.let { "الاستحقاق: ${DateUtils.formatDate(it)}" } ?: "تاريخ الاستحقاق")
                    }
                }
            }

            if (selectedType.isDebt) {
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("image/*", "application/pdf")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            attachmentUri != null -> "تم اختيار مرفق جديد ✓"
                            !existingTx?.attachmentPath.isNullOrBlank() -> "يوجد مرفق محفوظ (اضغط للتغيير)"
                            else -> "إرفاق صورة إيصال أو مستند (اختياري)"
                        }
                    )
                }
            }

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text("ملاحظات اختيارية") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                shape = RoundedCornerShape(14.dp)
            )

            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (existingTx != null && onDeleteExisting != null) {
                    TextButton(
                        onClick = { onDeleteExisting(existingTx); onDismiss() },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("حذف")
                    }
                }
                Button(
                    onClick = {
                        val amountMinor = MoneyMath.parseToMinor(amountText)
                        if (amountMinor == null) {
                            errorMsg = "يرجى إدخال مبلغ صحيح أكبر من صفر"
                            return@Button
                        }
                        if (selectedType.isDebt && personName.isBlank()) {
                            errorMsg = "يرجى إدخال اسم الشخص"
                            return@Button
                        }
                        val rateMicros = MoneyMath.parseRateToMicros(customRateText)
                        val finalTitle = titleText.trim().ifEmpty {
                            when {
                                selectedType == TransactionType.DEBT_LENT -> "سلفة لـ ${personName.trim()}"
                                selectedType == TransactionType.DEBT_BORROWED -> "دين من ${personName.trim()}"
                                else -> typedCategories.firstOrNull { it.id == selectedCategoryId }?.nameAr ?: selectedType.labelAr
                            }
                        }
                        if (existingTx == null) {
                            onSaveNew(
                                selectedType,
                                amountMinor,
                                selectedCurrency,
                                finalTitle,
                                selectedCategoryId,
                                if (selectedType.isDebt) personName.trim() else null,
                                personPhone.trim(),
                                notesText.trim(),
                                txTimestamp,
                                dueDate,
                                attachmentUri,
                                rateMicros
                            )
                        } else {
                            onUpdateExisting(
                                existingTx.copy(
                                    amountMinor = amountMinor,
                                    currencyCode = selectedCurrency,
                                    exchangeRateMicros = rateMicros ?: existingTx.exchangeRateMicros,
                                    categoryId = selectedCategoryId,
                                    title = finalTitle,
                                    notes = notesText.trim(),
                                    timestamp = txTimestamp,
                                    dueDate = dueDate
                                )
                            )
                        }
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (existingTx == null) "حفظ العملية" else "حفظ التعديلات", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
