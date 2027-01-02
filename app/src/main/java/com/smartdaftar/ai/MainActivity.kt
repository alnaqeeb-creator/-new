package com.smartdaftar.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.export.ReportExporter
import com.smartdaftar.ai.security.BiometricHelper
import com.smartdaftar.ai.ui.screens.AiAssistantScreen
import com.smartdaftar.ai.ui.screens.DashboardScreen
import com.smartdaftar.ai.ui.screens.DebtsScreen
import com.smartdaftar.ai.ui.screens.LockScreen
import com.smartdaftar.ai.ui.screens.MoreScreen
import com.smartdaftar.ai.ui.screens.MoreSection
import com.smartdaftar.ai.ui.screens.TransactionsScreen
import com.smartdaftar.ai.ui.sheets.TransactionFormSheet
import com.smartdaftar.ai.ui.theme.SmartDaftarTheme
import com.smartdaftar.ai.viewmodel.SmartDaftarViewModel

class MainActivity : FragmentActivity() {
    private val viewModel: SmartDaftarViewModel by viewModels()

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val settings by viewModel.settings.collectAsState()
            val isLocked by viewModel.isLocked.collectAsState()

            LaunchedEffect(settings.flagSecureEnabled) {
                if (settings.flagSecureEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            SmartDaftarTheme(themeMode = settings.themeMode) {
                if (isLocked && viewModel.secure.hasPin()) {
                    LockScreen(
                        biometricEnabled = settings.biometricEnabled,
                        canUseBiometric = BiometricHelper.canAuthenticate(this),
                        onRequestBiometric = {
                            BiometricHelper.authenticate(
                                activity = this,
                                onSuccess = { viewModel.unlockWithBiometric() },
                                onError = { viewModel.emitMessage(it) }
                            )
                        },
                        onVerifyPin = { viewModel.unlockWithPin(it) }
                    )
                } else {
                    SmartDaftarRoot(
                        viewModel = viewModel,
                        onSharePdf = { file ->
                            ReportExporter.shareFile(this, file, "application/pdf", "مشاركة تقرير PDF")
                        },
                        onShareExcel = { file ->
                            ReportExporter.shareFile(
                                this,
                                file,
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "مشاركة ملف Excel"
                            )
                        }
                    )
                }
            }
        }
    }
}

private data class NavTab(val label: String, val icon: ImageVector)

@Composable
private fun SmartDaftarRoot(
    viewModel: SmartDaftarViewModel,
    onSharePdf: (java.io.File) -> Unit,
    onShareExcel: (java.io.File) -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val dashboard by viewModel.dashboard.collectAsState()
    val currencies by viewModel.currencies.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val persons by viewModel.persons.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val personDebts by viewModel.personDebts.collectAsState()
    val budgets by viewModel.budgets.collectAsState()
    val auditLogs by viewModel.auditLogs.collectAsState()
    val aiMessages by viewModel.aiMessages.collectAsState()
    val aiBusy by viewModel.aiBusy.collectAsState()
    val periodComparison by viewModel.periodComparison.collectAsState()

    val snackbarHost = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.toast.collect { msg -> snackbarHost.showSnackbar(msg) }
    }

    var currentTab by remember { mutableIntStateOf(0) }
    var moreInitialSection by remember { mutableStateOf(MoreSection.HUB) }

    var showTxSheet by remember { mutableStateOf(false) }
    var sheetInitialType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var sheetPersonName by remember { mutableStateOf("") }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }

    val tabs = listOf(
        NavTab("الرئيسية", Icons.Default.Dashboard),
        NavTab("الديون", Icons.Default.AccountBalanceWallet),
        NavTab("العمليات", Icons.AutoMirrored.Filled.ReceiptLong),
        NavTab("المساعد", Icons.Default.AutoAwesome),
        NavTab("المزيد", Icons.Default.MoreHoriz)
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { idx, tab ->
                    NavigationBarItem(
                        selected = currentTab == idx,
                        onClick = {
                            if (idx == 4) moreInitialSection = MoreSection.HUB
                            currentTab = idx
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                0 -> DashboardScreen(
                    snapshot = dashboard,
                    currencies = currencies,
                    categories = categories,
                    persons = persons,
                    hideAmounts = settings.hideAmounts,
                    onToggleHideAmounts = { viewModel.setHideAmounts(!settings.hideAmounts) },
                    onQuickAdd = { type ->
                        editingTx = null
                        sheetInitialType = type
                        sheetPersonName = ""
                        showTxSheet = true
                    },
                    onOpenAi = { currentTab = 3 },
                    onOpenDebts = { currentTab = 1 },
                    onOpenTransactions = { currentTab = 2 },
                    onOpenReports = {
                        moreInitialSection = MoreSection.REPORTS
                        currentTab = 4
                    },
                    onEditTransaction = { tx ->
                        editingTx = tx
                        sheetPersonName = ""
                        showTxSheet = true
                    }
                )
                1 -> DebtsScreen(
                    personDebts = personDebts,
                    currencyBalances = dashboard?.currencyBalances.orEmpty(),
                    currencies = currencies,
                    allTransactions = transactions,
                    hideAmounts = settings.hideAmounts,
                    loadPersonDebts = { viewModel.getDebtDetailsForPerson(it) },
                    onAddDebt = { type, pName ->
                        editingTx = null
                        sheetInitialType = type
                        sheetPersonName = pName
                        showTxSheet = true
                    },
                    onRecordRepayment = { debtId, amountMinor, notes ->
                        viewModel.recordRepayment(debtId, amountMinor, notes)
                    },
                    onEditTransaction = { tx ->
                        editingTx = tx
                        sheetPersonName = ""
                        showTxSheet = true
                    },
                    onDeletePerson = { viewModel.deletePerson(it) }
                )
                2 -> TransactionsScreen(
                    transactions = transactions,
                    dashboard = dashboard,
                    currencies = currencies,
                    categories = categories,
                    persons = persons,
                    hideAmounts = settings.hideAmounts,
                    onAddTransaction = { type ->
                        editingTx = null
                        sheetInitialType = type
                        sheetPersonName = ""
                        showTxSheet = true
                    },
                    onEditTransaction = { tx ->
                        editingTx = tx
                        sheetPersonName = ""
                        showTxSheet = true
                    }
                )
                3 -> AiAssistantScreen(
                    messages = aiMessages,
                    currencies = currencies,
                    isBusy = aiBusy,
                    hasApiKey = viewModel.secure.getAiApiKey().isNotBlank(),
                    onSendMessage = { text, isVoice -> viewModel.sendAiMessage(text, isVoice) },
                    onConfirmAction = { id, action -> viewModel.confirmAiAction(id, action) },
                    onRejectAction = { id -> viewModel.rejectAiAction(id) },
                    onClearChat = { viewModel.clearAiChat() },
                    onOpenAiSettings = {
                        moreInitialSection = MoreSection.AI_SETTINGS
                        currentTab = 4
                    },
                    onShowToast = { viewModel.emitMessage(it) }
                )
                4 -> MoreScreen(
                    initialSection = moreInitialSection,
                    viewModel = viewModel,
                    dashboard = dashboard,
                    periodComparison = periodComparison,
                    currencies = currencies,
                    categories = categories,
                    budgets = budgets,
                    auditLogs = auditLogs,
                    settings = settings,
                    onExportPdf = { viewModel.exportPdf(onSharePdf) },
                    onExportExcel = { viewModel.exportExcel(onShareExcel) }
                )
            }
        }
    }

    if (showTxSheet) {
        TransactionFormSheet(
            initialType = sheetInitialType,
            existingTx = editingTx,
            initialPersonName = sheetPersonName,
            currencies = currencies,
            categories = categories,
            persons = persons,
            defaultCurrencyCode = settings.defaultCurrencyCode,
            onDismiss = { showTxSheet = false },
            onSaveNew = { type, amountMinor, curr, title, catId, pName, pPhone, notes, ts, due, att, rate ->
                viewModel.saveNewTransaction(
                    type = type,
                    amountMinor = amountMinor,
                    currencyCode = curr,
                    title = title,
                    categoryId = catId,
                    personName = pName,
                    personPhone = pPhone,
                    notes = notes,
                    timestamp = ts,
                    dueDate = due,
                    attachmentUri = att,
                    customRateMicros = rate
                )
            },
            onUpdateExisting = { tx -> viewModel.updateTransaction(tx) },
            onDeleteExisting = { tx ->
                val isDebt = runCatching { TransactionType.valueOf(tx.type).isDebt }.getOrDefault(false)
                viewModel.deleteTransaction(tx, deleteLinkedRepayments = isDebt)
            }
        )
    }
}
