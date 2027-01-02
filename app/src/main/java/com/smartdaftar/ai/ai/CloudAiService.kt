package com.smartdaftar.ai.ai

import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CategoryType
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.data.prefs.AiProvider
import com.smartdaftar.ai.data.prefs.SecureStorage
import com.smartdaftar.ai.data.repository.SmartDaftarRepository
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real HTTPS Cloud AI API service supporting Google Gemini API and OpenAI-Compatible endpoints.
 * API keys are read strictly from hardware-backed EncryptedSharedPreferences / BuildConfig (never hardcoded).
 * Every cloud response is grounded with actual Room DB snapshot JSON and strictly forbidden from fabricating numbers.
 * Falls back seamlessly to LocalArabicAiEngine when offline or when no API key is configured.
 */
class CloudAiService(
    private val secureStorage: SecureStorage,
    private val repository: SmartDaftarRepository
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun processUserMessage(
        userText: String,
        defaultCurrencyCode: String
    ): AiAssistantResponse {
        val apiKey = secureStorage.getAiApiKey()
        if (apiKey.isBlank()) {
            val local = LocalArabicAiEngine.handleMessage(userText, repository, defaultCurrencyCode)
            return local.copy(providerLabel = "المحرك المحلي (بدون مفتاح API)")
        }

        val provider = secureStorage.getAiProvider()
        val model = secureStorage.getAiModel()

        val cloudResult = withContext(Dispatchers.IO) {
            runCatching {
                val contextSnapshot = buildGroundedContextJson(defaultCurrencyCode)
                val systemPrompt = buildSystemPrompt(contextSnapshot, defaultCurrencyCode)
                val rawResponse = when (provider) {
                    AiProvider.GEMINI -> callGemini(apiKey, model, systemPrompt, userText)
                    AiProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                        baseUrl = secureStorage.getCustomBaseUrl(),
                        apiKey = apiKey,
                        model = model,
                        systemPrompt = systemPrompt,
                        userText = userText
                    )
                }
                parseCloudJsonResponse(rawResponse, userText, defaultCurrencyCode, provider.labelAr)
            }
        }

        return cloudResult.getOrElse {
            val fallback = LocalArabicAiEngine.handleMessage(userText, repository, defaultCurrencyCode)
            fallback.copy(
                replyText = "${fallback.replyText}\n\n(ملاحظة: تعذر الاتصال بواجهة الذكاء الاصطناعي السحابية فتم التحليل محلياً دون إنترنت.)",
                usedCloudApi = false,
                providerLabel = "المحرك المحلي (احتياطي)"
            )
        }
    }

    private suspend fun buildGroundedContextJson(defaultCurrencyCode: String): String {
        val currencies = repository.getCurrencies()
        val categories = repository.getCategories()
        val persons = repository.getPersons()
        val txs = repository.getAllTransactions()
        val dash = repository.computeDashboard(currencies, categories, txs, emptyList())
        val comp = repository.computePeriodComparison()
        val activeDebts = repository.getAllActiveDebts()

        return JSONObject().apply {
            put("todayDate", DateUtils.formatDate(DateUtils.now()))
            put("defaultCurrency", defaultCurrencyCode)
            put("baseCurrency", dash.baseCurrency.code)
            put("currencies", JSONArray().apply {
                currencies.forEach { put("${it.code} (${it.nameAr})") }
            })
            put("expenseCategories", JSONArray().apply {
                categories.filter { it.type == CategoryType.EXPENSE.name }.forEach { put(it.nameAr) }
            })
            put("incomeCategories", JSONArray().apply {
                categories.filter { it.type == CategoryType.INCOME.name }.forEach { put(it.nameAr) }
            })
            put("knownPersons", JSONArray().apply {
                persons.forEach { put(it.name) }
            })
            put("balancesByCurrency", JSONArray().apply {
                dash.currencyBalances.forEach { b ->
                    put(JSONObject().apply {
                        put("currency", b.currency.code)
                        put("availableBalance", MoneyMath.formatPlainInput(b.availableBalanceMinor))
                        put("monthlyIncome", MoneyMath.formatPlainInput(b.monthlyIncomeMinor))
                        put("monthlyExpense", MoneyMath.formatPlainInput(b.monthlyExpenseMinor))
                        put("receivableOwedToMe", MoneyMath.formatPlainInput(b.receivableRemainingMinor))
                        put("payableOwedByMe", MoneyMath.formatPlainInput(b.payableRemainingMinor))
                    })
                }
            })
            put("thisMonthTopCategoriesBaseCurrency", JSONArray().apply {
                dash.monthlyTopCategories.take(6).forEach {
                    put(JSONObject().apply {
                        put("category", it.nameAr)
                        put("amount", MoneyMath.formatPlainInput(it.amountBaseMinor))
                        put("percent", it.percentage)
                    })
                }
            })
            put("monthComparisonBaseCurrency", JSONObject().apply {
                put("currentMonthExpense", MoneyMath.formatPlainInput(comp.currentExpenseBaseMinor))
                put("previousMonthExpense", MoneyMath.formatPlainInput(comp.previousExpenseBaseMinor))
                put("changePercent", comp.expenseChangePercent)
            })
            put("overdueDebtsCount", activeDebts.count { it.isOverdue })
            put("recentTransactions", JSONArray().apply {
                txs.take(15).forEach { tx ->
                    put(JSONObject().apply {
                        put("type", tx.type)
                        put("amount", MoneyMath.formatPlainInput(tx.amountMinor))
                        put("currency", tx.currencyCode)
                        put("title", tx.title)
                        put("date", DateUtils.formatDate(tx.timestamp))
                    })
                }
            })
        }.toString()
    }

    private fun buildSystemPrompt(contextJson: String, defaultCurrencyCode: String): String = """
أنت «المحاسب الذكي – Smart Daftar AI»، مساعد مالي شخصي عربي دقيق للغاية.
النطاق: إدارة مالية شخصية فقط (مصاريف، إيرادات، ديون شخصية، سداد، ميزانيات). لا تتحدث أبداً عن مخازن أو منتجات أو مبيعات تجارية.
قواعد صارمة:
1. لا تخترع أو تفترض أي رقم أو معاملة غير موجودة في بيانات قاعدة البيانات الحقيقية المرفقة.
2. لا تجمع عملات مختلفة بدون تحويل واضح باستخدام العملة الأساسية.
3. إذا طلب المستخدم تسجيل عملية (مصروف، إيراد، إقراض، اقتراض، تحصيل، سداد)، أرجع الحقل "action" مملوءاً ولا تنفذ الحفظ بنفسك.
4. أجب دائماً بصيغة JSON صالحة فقط بدون أي نص خارج JSON، بهذا الهيكل:
{
  "reply": "رد عربي واضح ومختصر",
  "action": null أو {
    "type": "EXPENSE|INCOME|DEBT_LENT|DEBT_BORROWED|REPAYMENT_RECEIVED|REPAYMENT_PAID",
    "amount": "رقم مثل 3000 أو 150000",
    "currencyCode": "$defaultCurrencyCode أو YER أو SAR أو USD",
    "title": "وصف قصير",
    "categoryName": "اسم تصنيف مطابق إن وجد أو null",
    "personName": "اسم الشخص إن كان دين/سداد أو null",
    "daysAgo": 0
  }
}

البيانات الحقيقية الحالية من قاعدة بيانات المستخدم:
$contextJson
""".trimIndent()

    private fun callGemini(apiKey: String, model: String, systemPrompt: String, userText: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val body = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userText)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
            })
        }
        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Gemini HTTP ${resp.code}")
            val json = JSONObject(resp.body?.string().orEmpty())
            return json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userText: String
    ): String {
        val cleanUrl = baseUrl.trimEnd('/') + "/chat/completions"
        val body = JSONObject().apply {
            put("model", model)
            put("temperature", 0.1)
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userText))
            })
        }
        val req = Request.Builder()
            .url(cleanUrl)
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("API HTTP ${resp.code}")
            val json = JSONObject(resp.body?.string().orEmpty())
            return json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    private suspend fun parseCloudJsonResponse(
        rawJson: String,
        originalUserText: String,
        defaultCurrencyCode: String,
        providerLabel: String
    ): AiAssistantResponse {
        val clean = rawJson.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val obj = JSONObject(clean)
        val reply = obj.optString("reply", "تم تحليل طلبك.")
        val actionObj = obj.optJSONObject("action")

        val action = if (actionObj != null && !actionObj.isNull("amount")) {
            val type = runCatching { TransactionType.valueOf(actionObj.getString("type")) }.getOrNull()
                ?: return AiAssistantResponse(reply, null, true, providerLabel)
            val amountMinor = MoneyMath.parseToMinor(actionObj.opt("amount")?.toString().orEmpty())
                ?: return AiAssistantResponse(reply, null, true, providerLabel)
            val currencyCode = actionObj.optString("currencyCode", defaultCurrencyCode).uppercase()
            val currencies = repository.getCurrencies()
            val safeCurr = if (currencies.any { it.code == currencyCode }) currencyCode else defaultCurrencyCode
            val categories = repository.getCategories()
            val catName = if (actionObj.isNull("categoryName")) null else actionObj.optString("categoryName")
            val cat = catName?.let { n -> categories.firstOrNull { it.nameAr == n || it.nameAr.contains(n) } }
            val personName = if (actionObj.isNull("personName")) null else actionObj.optString("personName").takeIf { it.isNotBlank() }
            val person = personName?.let { n -> repository.getPersons().firstOrNull { it.name.equals(n, ignoreCase = true) } }
            val daysAgo = actionObj.optInt("daysAgo", 0).coerceIn(0, 365)
            val ts = if (daysAgo > 0) DateUtils.daysAgo(daysAgo) else DateUtils.now()

            var relatedDebtId: Long? = null
            if (type.isRepayment && person != null) {
                val expectedDebtType = if (type == TransactionType.REPAYMENT_RECEIVED) {
                    TransactionType.DEBT_LENT.name
                } else {
                    TransactionType.DEBT_BORROWED.name
                }
                val activeDebts = repository.getDebtDetailsForPerson(person.id)
                    .filter { it.debt.type == expectedDebtType && it.debt.currencyCode == safeCurr && it.remainingMinor > 0L }
                relatedDebtId = activeDebts.firstOrNull { it.remainingMinor >= amountMinor }?.debt?.id
                    ?: activeDebts.firstOrNull()?.debt?.id
            }

            val dups = repository.findPotentialDuplicates(type, amountMinor, safeCurr, ts, person?.id, cat?.id)
            val dupReason = if (dups.isNotEmpty()) {
                "تنبيه: توجد عملية مشابهة بنفس المبلغ والعملة في نفس اليوم (${dups.first().title})."
            } else null

            ProposedAction(
                type = type,
                amountMinor = amountMinor,
                currencyCode = safeCurr,
                title = actionObj.optString("title", type.labelAr),
                categoryName = cat?.nameAr ?: catName,
                categoryId = cat?.id,
                personName = personName,
                personId = person?.id,
                relatedDebtId = relatedDebtId,
                notes = originalUserText,
                timestamp = ts,
                isDuplicateWarning = dups.isNotEmpty(),
                duplicateReason = dupReason
            )
        } else null

        return AiAssistantResponse(
            replyText = reply,
            proposedAction = action,
            usedCloudApi = true,
            providerLabel = providerLabel
        )
    }
}
