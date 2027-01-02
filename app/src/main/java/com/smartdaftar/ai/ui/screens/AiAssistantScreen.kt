package com.smartdaftar.ai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.smartdaftar.ai.ai.ProposedAction
import com.smartdaftar.ai.ai.VoiceInputHelper
import com.smartdaftar.ai.data.db.AiActionStatus
import com.smartdaftar.ai.data.db.AiMessageEntity
import com.smartdaftar.ai.data.db.AiRole
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import com.smartdaftar.ai.ui.theme.LocalFinanceColors

@Composable
fun AiAssistantScreen(
    messages: List<AiMessageEntity>,
    currencies: List<CurrencyEntity>,
    isBusy: Boolean,
    hasApiKey: Boolean,
    onSendMessage: (text: String, isVoice: Boolean) -> Unit,
    onConfirmAction: (messageId: Long, action: ProposedAction) -> Unit,
    onRejectAction: (messageId: Long) -> Unit,
    onClearChat: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val fin = LocalFinanceColors.current
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var voiceActive by remember { mutableStateOf(false) }
    val currMap = currencies.associateBy { it.code }

    val voiceHelper = remember {
        VoiceInputHelper(
            context = context,
            onPartialResult = { partial -> inputText = partial },
            onFinalResult = { final ->
                inputText = final
                voiceActive = true
            },
            onListeningChanged = { listening -> isListening = listening },
            onError = { msg -> onShowToast(msg) }
        )
    }

    DisposableEffect(Unit) {
        onDispose { voiceHelper.stop() }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voiceHelper.startListening("ar-YE")
        else onShowToast("صلاحية الميكروفون مطلوبة للإدخال الصوتي")
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickPrompts = listOf(
        "صرفت اليوم 3000 ريال على الطعام",
        "دفعت 2000 ريال مواصلات",
        "استلمت راتبي 150 ألف ريال",
        "أقرضت أحمد 20 ألف ريال",
        "سددت لمحمد 10 آلاف من الدين",
        "استلفت من علي 50 ألف ريال",
        "كم صرفت هذا الأسبوع؟",
        "كم إجمالي ديوني؟",
        "ما أكثر تصنيف أنفقت عليه هذا الشهر؟",
        "قارن مصاريف هذا الشهر بالشهر الماضي"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("المساعد المالي الذكي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (hasApiKey) "متصل بواجهة AI API + التحقق المحلي" else "يعمل بالمحرك العربي المحلي (أضف API للذكاء السحابي)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    IconButton(onClick = onClearChat) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "مسح المحادثة")
                    }
                }
            }
        }

        // Quick prompt chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPrompts.forEach { sample ->
                AssistChip(
                    onClick = { onSendMessage(sample, false) },
                    label = { Text(sample, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        // Chat list
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("أهلاً بك في المحاسب الذكي! 👋", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "يمكنك الكتابة أو التحدث بالصوت باللغة العربية الطبيعية لتسجيل المصاريف والإيرادات والديون والسداد، أو سؤالني عن بياناتك المالية الحقيقية.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "• لن يتم حفظ أي عملية إلا بعد مراجعتك وموافقتك.\n• لا يتم اختراع أي أرقام غير موجودة في قاعدة بياناتك.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (!hasApiKey) {
                                OutlinedButton(onClick = onOpenAiSettings) {
                                    Text("ربط مفتاح API (Gemini / OpenAI)")
                                }
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == AiRole.USER.name
                val status = runCatching { AiActionStatus.valueOf(msg.actionStatus) }.getOrDefault(AiActionStatus.NONE)
                val proposed = msg.proposedActionJson?.let { ProposedAction.fromJson(it) }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isUser) Alignment.Start else Alignment.End
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isUser) 4.dp else 16.dp,
                            bottomEnd = if (isUser) 16.dp else 4.dp
                        ),
                        color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = if (!isUser) BorderStroke(1.dp, fin.cardBorder) else null,
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                msg.content,
                                color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (msg.isVoice && isUser) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "🎤 رسالة صوتية",
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }

                    if (proposed != null) {
                        Spacer(Modifier.height(6.dp))
                        val sym = currMap[proposed.currencyCode]?.symbol ?: proposed.currencyCode
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                when (status) {
                                    AiActionStatus.DUPLICATE_WARNING -> fin.gold
                                    AiActionStatus.CONFIRMED -> fin.income
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            ),
                            modifier = Modifier.widthIn(max = 320.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("معاينة العملية قبل الحفظ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("النوع: ${proposed.type.labelAr}", style = MaterialTheme.typography.bodySmall)
                                Text("المبلغ: ${MoneyMath.formatWithCurrency(proposed.amountMinor, sym)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("الوصف: ${proposed.title}", style = MaterialTheme.typography.bodySmall)
                                if (!proposed.personName.isNullOrBlank()) Text("الشخص: ${proposed.personName}", style = MaterialTheme.typography.bodySmall)
                                if (!proposed.categoryName.isNullOrBlank()) Text("التصنيف: ${proposed.categoryName}", style = MaterialTheme.typography.bodySmall)
                                Text("التاريخ: ${DateUtils.formatDate(proposed.timestamp)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                if (proposed.isDuplicateWarning && !proposed.duplicateReason.isNullOrBlank()) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = fin.goldContainer) {
                                        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Warning, contentDescription = null, tint = fin.gold, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(proposed.duplicateReason, style = MaterialTheme.typography.labelSmall, color = fin.gold)
                                        }
                                    }
                                }

                                when (status) {
                                    AiActionStatus.PENDING, AiActionStatus.DUPLICATE_WARNING -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            Button(
                                                onClick = { onConfirmAction(msg.id, proposed) },
                                                modifier = Modifier.weight(1f)
                                            ) { Text(if (status == AiActionStatus.DUPLICATE_WARNING) "حفظ رغم التشابه" else "تأكيد وحفظ") }
                                            OutlinedButton(onClick = { onRejectAction(msg.id) }) { Text("إلغاء") }
                                        }
                                    }
                                    AiActionStatus.CONFIRMED -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = fin.income, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("تم التأكيد والحفظ في قاعدة البيانات", color = fin.income, style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    AiActionStatus.REJECTED -> {
                                        Text("تم إلغاء العملية ولم تُحفظ.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                                    }
                                    AiActionStatus.NONE -> Unit
                                }
                            }
                        }
                    }
                }
            }

            if (isBusy) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("جاري التحليل...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Composer bar
        Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        if (isListening) {
                            voiceHelper.stop()
                        } else {
                            val perm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                            if (perm == PackageManager.PERMISSION_GRANTED) {
                                voiceHelper.startListening("ar-YE")
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (isListening) fin.expense else MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = "إدخال صوتي",
                        tint = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it; voiceActive = false },
                    placeholder = { Text(if (isListening) "أستمع إليك الآن..." else "اكتب عملية أو سؤالاً مالياً...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendMessage(inputText, voiceActive)
                            inputText = ""
                            voiceActive = false
                        }
                    },
                    enabled = !isBusy && inputText.isNotBlank(),
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}
