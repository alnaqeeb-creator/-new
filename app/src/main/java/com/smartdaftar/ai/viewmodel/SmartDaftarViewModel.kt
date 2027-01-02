package com.smartdaftar.ai.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartdaftar.ai.SmartDaftarApp
import com.smartdaftar.ai.ai.CloudAiService
import com.smartdaftar.ai.ai.ProposedAction
import com.smartdaftar.ai.data.db.AiActionStatus
import com.smartdaftar.ai.data.db.AiMessageEntity
import com.smartdaftar.ai.data.db.AiRole
import com.smartdaftar.ai.data.db.AuditLogEntity
import com.smartdaftar.ai.data.db.BudgetEntity
import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.EntrySource
import com.smartdaftar.ai.data.db.PersonEntity
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.data.prefs.AiProvider
import com.smartdaftar.ai.data.prefs.ThemeMode
import com.smartdaftar.ai.data.prefs.UserSettings
import com.smartdaftar.ai.data.repository.DashboardSnapshot
import com.smartdaftar.ai.data.repository.DebtItemDetail
import com.smartdaftar.ai.data.repository.PeriodComparison
import com.smartdaftar.ai.data.repository.PersonDebtSummary
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.export.ReportExporter
import com.smartdaftar.ai.notifications.ReminderManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class SmartDaftarViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SmartDaftarApp
    val repo = app.repository
    val prefs = app.preferences
    val secure = app.secureStorage
    private val cloudAi = CloudAiService(secure, repo)

    val settings: StateFlow<UserSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val currencies: StateFlow<List<CurrencyEntity>> = repo.currenciesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categories: StateFlow<List<CategoryEntity>> = repo.categoriesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val persons: StateFlow<List<PersonEntity>> = repo.personsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val transactions: StateFlow<List<TransactionEntity>> = repo.transactionsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val budgets: StateFlow<List<BudgetEntity>> = repo.budgetsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repo.auditLogsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val aiMessages: StateFlow<List<AiMessageEntity>> = repo.aiMessagesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dashboard: StateFlow<DashboardSnapshot?> = repo.observeDashboard()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val personDebts: StateFlow<List<PersonDebtSummary>> = repo.observePersonDebtSummaries()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _aiBusy = MutableStateFlow(false)
    val aiBusy: StateFlow<Boolean> = _aiBusy.asStateFlow()

    private val _activeDebts = MutableStateFlow<List<DebtItemDetail>>(emptyList())
    val activeDebts: StateFlow<List<DebtItemDetail>> = _activeDebts.asStateFlow()

    private val _periodComparison = MutableStateFlow<PeriodComparison?>(null)
    val periodComparison: StateFlow<PeriodComparison?> = _periodComparison.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val toast = _toast.asSharedFlow()

    private val _isLocked = MutableStateFlow(secure.hasPin())
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    init {
        refreshDerivedData()
        viewModelScope.launch {
            transactions.collect { refreshDerivedData() }
        }
    }

    fun refreshDerivedData() {
        viewModelScope.launch {
            _activeDebts.value = repo.getAllActiveDebts()
            _periodComparison.value = repo.computePeriodComparison()
        }
    }

    fun emitMessage(msg: String) {
        _toast.tryEmit(msg)
    }

    // ---- App Lock ----

    fun unlockWithPin(pin: String): Boolean {
        val ok = secure.verifyPin(pin)
        if (ok) _isLocked.value = false
        return ok
    }

    fun unlockWithBiometric() {
        _isLocked.value = false
    }

    fun setPinCode(pin: String) {
        secure.setPin(pin)
        viewModelScope.launch { prefs.setPinEnabled(true) }
        emitMessage("تم تفعيل قفل رمز PIN بنجاح")
    }

    fun disablePin() {
        secure.clearPin()
        viewModelScope.launch {
            prefs.setPinEnabled(false)
            prefs.setBiometricEnabled(false)
        }
        _isLocked.value = false
        emitMessage("تم إيقاف قفل التطبيق")
    }

    fun lockNowIfEnabled() {
        if (secure.hasPin()) _isLocked.value = true
    }

    // ---- Transactions ----

    fun saveNewTransaction(
        type: TransactionType,
        amountMinor: Long,
        currencyCode: String,
        title: String,
        categoryId: Long? = null,
        personName: String? = null,
        personPhone: String = "",
        notes: String = "",
        timestamp: Long = DateUtils.now(),
        dueDate: Long? = null,
        attachmentUri: Uri? = null,
        customRateMicros: Long? = null,
        source: EntrySource = EntrySource.MANUAL,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                val personId = if (!personName.isNullOrBlank()) {
                    repo.getOrCreatePerson(personName, personPhone).id
                } else null
                val attPath = attachmentUri?.let { repo.copyAttachmentToInternal(it).getOrNull() }
                repo.addTransaction(
                    type = type,
                    amountMinor = amountMinor,
                    currencyCode = currencyCode,
                    title = title,
                    categoryId = categoryId,
                    personId = personId,
                    notes = notes,
                    timestamp = timestamp,
                    dueDate = dueDate,
                    attachmentPath = attPath,
                    source = source,
                    customExchangeRateMicros = customRateMicros
                )
                if (type == TransactionType.EXPENSE && settings.value.budgetAlertsEnabled) {
                    val alerts = repo.checkBudgetAlerts(currencyCode, categoryId)
                    alerts.forEach { ReminderManager.showBudgetAlert(app, it) }
                    if (alerts.any { it.isExceeded }) {
                        emitMessage("تنبيه: تم تجاوز حد الميزانية المحدد!")
                    } else if (alerts.any { it.isNearLimit }) {
                        emitMessage("تنبيه: اقتربت من تجاوز حد الميزانية!")
                    }
                }
            }.onSuccess {
                emitMessage("تم حفظ العملية بنجاح")
                onDone()
            }.onFailure {
                emitMessage(it.message ?: "حدث خطأ أثناء حفظ العملية")
            }
        }
    }

    fun updateTransaction(tx: TransactionEntity, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repo.updateTransaction(tx) }
                .onSuccess {
                    emitMessage("تم تعديل العملية بنجاح")
                    onDone()
                }
                .onFailure { emitMessage(it.message ?: "تعذر تعديل العملية") }
        }
    }

    fun deleteTransaction(tx: TransactionEntity, deleteLinkedRepayments: Boolean = false) {
        viewModelScope.launch {
            runCatching { repo.deleteTransaction(tx, deleteLinkedRepayments) }
                .onSuccess { emitMessage("تم حذف العملية") }
                .onFailure { emitMessage(it.message ?: "تعذر حذف العملية") }
        }
    }

    fun recordRepayment(debtId: Long, amountMinor: Long, notes: String, timestamp: Long = DateUtils.now(), onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.recordDebtRepayment(debtId, amountMinor, notes, timestamp)
                .onSuccess {
                    emitMessage("تم تسجيل السداد وتحديث المتبقي تلقائياً")
                    onDone()
                }
                .onFailure { emitMessage(it.message ?: "تعذر تسجيل السداد") }
        }
    }

    suspend fun getDebtDetailsForPerson(personId: Long): List<DebtItemDetail> =
        repo.getDebtDetailsForPerson(personId)

    fun savePerson(person: PersonEntity, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repo.savePerson(person) }
                .onSuccess {
                    emitMessage("تم حفظ بيانات الشخص")
                    onDone()
                }
                .onFailure { emitMessage(it.message ?: "تعذر حفظ البيانات") }
        }
    }

    fun deletePerson(person: PersonEntity, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repo.deletePerson(person)
                .onSuccess {
                    emitMessage("تم حذف الشخص")
                    onDone()
                }
                .onFailure { emitMessage(it.message ?: "تعذر حذف الشخص") }
        }
    }

    // ---- Categories / Currencies / Budgets ----

    fun saveCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repo.saveCategory(category)
            emitMessage("تم حفظ التصنيف")
        }
    }

    fun deleteCategory(category: CategoryEntity) {
        viewModelScope.launch {
            repo.deleteCategory(category)
                .onSuccess { emitMessage("تم حذف التصنيف") }
                .onFailure { emitMessage(it.message ?: "تعذر حذف التصنيف") }
        }
    }

    fun saveCurrency(currency: CurrencyEntity) {
        viewModelScope.launch {
            repo.upsertCurrency(currency)
            emitMessage("تم حفظ العملة وسعر الصرف")
        }
    }

    fun setBaseCurrency(code: String) {
        viewModelScope.launch {
            repo.setBaseCurrency(code)
            prefs.setDefaultCurrency(code)
            emitMessage("تم تغيير العملة الأساسية إلى $code")
        }
    }

    fun deleteCurrency(currency: CurrencyEntity) {
        viewModelScope.launch {
            repo.deleteCurrency(currency)
                .onSuccess { emitMessage("تم حذف العملة") }
                .onFailure { emitMessage(it.message ?: "تعذر حذف العملة") }
        }
    }

    fun saveBudget(budget: BudgetEntity) {
        viewModelScope.launch {
            repo.saveBudget(budget)
            emitMessage("تم حفظ الميزانية")
        }
    }

    fun deleteBudget(budget: BudgetEntity) {
        viewModelScope.launch {
            repo.deleteBudget(budget)
            emitMessage("تم حذف الميزانية")
        }
    }

    // ---- AI Assistant ----

    fun sendAiMessage(text: String, isVoice: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty() || _aiBusy.value) return
        viewModelScope.launch {
            _aiBusy.value = true
            repo.addAiMessage(AiRole.USER, clean, isVoice = isVoice)
            val response = cloudAi.processUserMessage(clean, settings.value.defaultCurrencyCode)
            val status = when {
                response.proposedAction == null -> AiActionStatus.NONE
                response.proposedAction.isDuplicateWarning -> AiActionStatus.DUPLICATE_WARNING
                else -> AiActionStatus.PENDING
            }
            repo.addAiMessage(
                role = AiRole.ASSISTANT,
                content = response.replyText,
                proposedActionJson = response.proposedAction?.toJson(),
                actionStatus = status
            )
            _aiBusy.value = false
        }
    }

    fun confirmAiAction(messageId: Long, action: ProposedAction) {
        viewModelScope.launch {
            runCatching {
                val src = EntrySource.AI_TEXT
                if (action.type.isRepayment && action.relatedDebtId != null) {
                    val res = repo.recordDebtRepayment(
                        debtId = action.relatedDebtId,
                        amountMinor = action.amountMinor,
                        notes = action.notes,
                        timestamp = action.timestamp,
                        source = src
                    )
                    res.getOrThrow()
                } else {
                    val personId = if (!action.personName.isNullOrBlank()) {
                        action.personId ?: repo.getOrCreatePerson(action.personName).id
                    } else null
                    repo.addTransaction(
                        type = action.type,
                        amountMinor = action.amountMinor,
                        currencyCode = action.currencyCode,
                        title = action.title,
                        categoryId = action.categoryId,
                        personId = personId,
                        notes = action.notes,
                        timestamp = action.timestamp,
                        dueDate = action.dueDate,
                        source = src
                    )
                }
                repo.updateAiMessageStatus(messageId, AiActionStatus.CONFIRMED)
            }.onSuccess {
                emitMessage("تم تأكيد وحفظ العملية بنجاح ✓")
            }.onFailure {
                emitMessage(it.message ?: "تعذر حفظ العملية المقترحة")
            }
        }
    }

    fun rejectAiAction(messageId: Long) {
        viewModelScope.launch {
            repo.updateAiMessageStatus(messageId, AiActionStatus.REJECTED)
            emitMessage("تم إلغاء العملية المقترحة")
        }
    }

    fun clearAiChat() {
        viewModelScope.launch { repo.clearAiHistory() }
    }

    // ---- AI Config ----

    fun saveAiConfig(provider: AiProvider, apiKey: String, model: String, baseUrl: String) {
        secure.setAiProvider(provider)
        secure.setAiApiKey(apiKey)
        secure.setAiModel(model)
        secure.setCustomBaseUrl(baseUrl)
        emitMessage("تم حفظ إعدادات الذكاء الاصطناعي بشكل مشفر وآمن")
    }

    // ---- Settings ----

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setHideAmounts(hide: Boolean) {
        viewModelScope.launch { prefs.setHideAmounts(hide) }
    }

    fun setFlagSecure(enabled: Boolean) {
        viewModelScope.launch { prefs.setFlagSecure(enabled) }
    }

    fun setBiometric(enabled: Boolean) {
        viewModelScope.launch { prefs.setBiometricEnabled(enabled) }
    }

    fun setReminders(daily: Boolean, summary: Boolean, debts: Boolean, budget: Boolean) {
        viewModelScope.launch {
            prefs.setDailyReminder(daily)
            prefs.setDailySummary(summary)
            prefs.setDebtAlerts(debts)
            prefs.setBudgetAlerts(budget)
            emitMessage("تم تحديث إعدادات الإشعارات")
        }
    }

    // ---- Exports & Backup ----

    fun exportPdf(onReady: (File) -> Unit) {
        viewModelScope.launch {
            ReportExporter.exportPdfReport(app, repo)
                .onSuccess {
                    emitMessage("تم إنشاء تقرير PDF بنجاح")
                    onReady(it)
                }
                .onFailure { emitMessage(it.message ?: "تعذر تصدير PDF") }
        }
    }

    fun exportExcel(onReady: (File) -> Unit) {
        viewModelScope.launch {
            ReportExporter.exportExcelXlsx(app, repo)
                .onSuccess {
                    emitMessage("تم إنشاء ملف Excel (.xlsx) بنجاح")
                    onReady(it)
                }
                .onFailure { emitMessage(it.message ?: "تعذر تصدير Excel") }
        }
    }

    suspend fun buildBackupJson(): String = repo.exportBackupJson()

    fun restoreFromJson(json: String) {
        viewModelScope.launch {
            repo.restoreBackupJson(json)
                .onSuccess { count -> emitMessage("تمت الاستعادة بنجاح ($count معاملة)") }
                .onFailure { emitMessage(it.message ?: "فشل استعادة النسخة الاحتياطية") }
        }
    }
}
