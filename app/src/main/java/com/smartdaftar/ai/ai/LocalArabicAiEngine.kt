package com.smartdaftar.ai.ai

import com.smartdaftar.ai.data.db.CategoryEntity
import com.smartdaftar.ai.data.db.CategoryType
import com.smartdaftar.ai.data.db.CurrencyEntity
import com.smartdaftar.ai.data.db.TransactionEntity
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.data.repository.SmartDaftarRepository
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * High-accuracy offline Arabic NLP parser & database-grounded financial query engine.
 * - Extracts type, exact amount (including word multipliers like "150 ألف", "10 آلاف", "ألفين"),
 *   currency (YER/SAR/USD + custom), date ("اليوم", "أمس", "قبل أمس"), category, and person name.
 * - Answers financial queries strictly using real Room DB records — NEVER fabricates numbers.
 * - Runs both offline and as a verification/fallback layer alongside real cloud AI APIs.
 */
object LocalArabicAiEngine {

    private val numberRegex = Regex("""(\d+(?:[.,]\d+)?)""")

    private val categoryKeywords: Map<String, List<String>> = mapOf(
        "الطعام والشراب" to listOf("طعام", "اكل", "أكل", "غداء", "عشاء", "فطور", "مطعم", "قهوة", "شاي", "خبز", "بقالة", "سوبر", "ماء", "عصير", "خضار", "لحم", "دجاج", "فواكه", "رز", "وجبة", "مشروب", "شراب", "حلويات"),
        "المواصلات" to listOf("مواصلات", "باص", "تاكسي", "بترول", "بنزين", "ديزل", "وقود", "سيارة", "مشوار", "سفر", "تذكرة", "أجرة", "اجرة", "موتور", "دباب", "صيانة سيارة", "زيت"),
        "الصحة والأدوية" to listOf("صحة", "دواء", "ادوية", "أدوية", "علاج", "طبيب", "دكتور", "مستشفى", "صيدلية", "فحص", "تحليل", "عملية", "أسنان", "اسنان", "عيادة", "نظارة"),
        "الملابس" to listOf("ملابس", "ثوب", "قميص", "بنطلون", "حذاء", "جزمة", "شوز", "لبس", "عباية", "جاكيت", "فستان", "شميز", "معطف", "خياط"),
        "الاتصالات والإنترنت" to listOf("انترنت", "إنترنت", "نت", "رصيد", "باقة", "اتصالات", "شحن", "واي فاي", "هاتف", "تلفون", "جوال", "مكالمات", "فاتورة نت", "شريحة"),
        "السكن والإيجار" to listOf("سكن", "ايجار", "إيجار", "شقة", "بيت", "منزل", "كهرباء", "ماء البيت", "غاز", "صيانة", "أثاث", "اثاث", "فاتورة كهرباء"),
        "التعليم" to listOf("تعليم", "مدرسة", "جامعة", "كتب", "كتاب", "دفتر", "اقلام", "أقلام", "قرطاسية", "دورة", "كورس", "رسوم", "تدريب", "دراسة"),
        "الترفيه" to listOf("ترفيه", "سينما", "لعبة", "العاب", "ألعاب", "رحلة", "نزهة", "حديقة", "كافيه", "خروج", "مباراة", "اشتراك"),
        "المصاريف العائلية" to listOf("عائلة", "اسرة", "أسرة", "أولاد", "اولاد", "زوجة", "والد", "والدة", "أمي", "امي", "أبي", "ابي", "البيت", "مصروف البيت", "ضيوف", "أهل", "اهل", "هدايا عائلية"),
        "الراتب" to listOf("راتب", "راتبي", "معاش", "مرتب", "المرتب", "الراتب"),
        "الدخل الإضافي" to listOf("اضافي", "إضافي", "مكافأة", "مكافاة", "حافز", "عمولة", "بدل"),
        "العمل الحر" to listOf("عمل حر", "فريلانس", "مشروع", "تصميم", "برمجة", "خدمة", "استشارة", "تطوير"),
        "الهدايا" to listOf("هدية", "هدايا", "عيدية", "تبرع لي", "مساعدة لي"),
        "استرداد الأموال" to listOf("استرداد", "استرجاع", "ارجاع", "إرجاع", "رد مبلغ")
    )

    suspend fun handleMessage(
        rawText: String,
        repository: SmartDaftarRepository,
        defaultCurrencyCode: String
    ): AiAssistantResponse {
        val text = MoneyMath.normalizeDigits(rawText).trim()
        if (text.isEmpty()) {
            return AiAssistantResponse("اكتب أو قل العملية المالية أو سؤالك، مثل: «صرفت اليوم 3000 ريال على الطعام» أو «كم إجمالي ديوني؟»")
        }

        val currencies = repository.getCurrencies()
        val categories = repository.getCategories()
        val persons = repository.getPersons()
        val defaultCurrency = currencies.firstOrNull { it.code == defaultCurrencyCode }
            ?: repository.getBaseCurrency()

        // 1) Check if user is asking a financial question / report query
        if (isQuestionOrQuery(text)) {
            val answer = answerFinancialQuery(text, repository, currencies, categories)
            return AiAssistantResponse(
                replyText = answer,
                proposedAction = null,
                usedCloudApi = false,
                providerLabel = "المحرك الذكي المحلي"
            )
        }

        // 2) Otherwise try to parse a financial transaction command
        val parsed = parseTransactionCommand(text, currencies, categories, defaultCurrency.code)
        if (parsed != null) {
            val existingPerson = parsed.personName?.let { name ->
                persons.firstOrNull { it.name.equals(name, ignoreCase = true) }
            }
            var relatedDebtId: Long? = null
            if (parsed.type.isRepayment && existingPerson != null) {
                val expectedDebtType = if (parsed.type == TransactionType.REPAYMENT_RECEIVED) {
                    TransactionType.DEBT_LENT.name
                } else {
                    TransactionType.DEBT_BORROWED.name
                }
                val activeDebts = repository.getDebtDetailsForPerson(existingPerson.id)
                    .filter { it.debt.type == expectedDebtType && it.debt.currencyCode == parsed.currencyCode && it.remainingMinor > 0L }
                    .sortedBy { it.debt.timestamp }
                relatedDebtId = activeDebts.firstOrNull { it.remainingMinor >= parsed.amountMinor }?.debt?.id
                    ?: activeDebts.firstOrNull()?.debt?.id
            }

            val duplicates = repository.findPotentialDuplicates(
                type = parsed.type,
                amountMinor = parsed.amountMinor,
                currencyCode = parsed.currencyCode,
                timestamp = parsed.timestamp,
                personId = existingPerson?.id,
                categoryId = parsed.categoryId
            )

            val dupWarning = duplicates.isNotEmpty()
            val dupReason = if (dupWarning) {
                "تنبيه: توجد عملية مشابهة بنفس المبلغ والعملة في نفس اليوم (${duplicates.first().title}). تأكد قبل الحفظ."
            } else null

            val finalAction = parsed.copy(
                personId = existingPerson?.id,
                relatedDebtId = relatedDebtId,
                isDuplicateWarning = dupWarning,
                duplicateReason = dupReason
            )
            val currSymbol = currencies.firstOrNull { it.code == finalAction.currencyCode }?.symbol ?: finalAction.currencyCode
            val reply = buildString {
                append("فهمت العملية التالية. راجع التفاصيل ثم اضغط «تأكيد وحفظ»:")
                append("\n• النوع: ${finalAction.type.labelAr}")
                append("\n• المبلغ: ${MoneyMath.formatWithCurrency(finalAction.amountMinor, currSymbol)}")
                if (!finalAction.personName.isNullOrBlank()) append("\n• الشخص: ${finalAction.personName}")
                if (!finalAction.categoryName.isNullOrBlank()) append("\n• التصنيف: ${finalAction.categoryName}")
                append("\n• التاريخ: ${DateUtils.formatDate(finalAction.timestamp)}")
                if (dupReason != null) append("\n⚠️ $dupReason")
            }
            return AiAssistantResponse(
                replyText = reply,
                proposedAction = finalAction,
                usedCloudApi = false,
                providerLabel = "المحرك الذكي المحلي"
            )
        }

        // 3) Friendly guidance when intent wasn't clear
        return AiAssistantResponse(
            replyText = "لم أتمكن من تحديد المبلغ أو نوع الطلب بدقة.\nجرّب أمثلة مثل:\n• صرفت اليوم 3000 ريال على الطعام\n• استلمت راتبي 150 ألف ريال\n• أقرضت أحمد 20 ألف ريال\n• سددت لمحمد 10 آلاف من الدين\n• استلفت من علي 50 ألف ريال\n• كم صرفت هذا الأسبوع؟\n• كم إجمالي ديوني؟"
        )
    }

    fun isQuestionOrQuery(text: String): Boolean {
        val q = text.lowercase()
        val starters = listOf("كم ", "ما ", "ماهي", "ما هو", "ما أكثر", "ما اكثر", "قارن", "مقارنة", "ملخص", "تقرير", "اعرض", "وريني", "عطني", "اعطني", "أعطني", "هل ", "كيف ", "متوسط", "نصيحة", "نصائح", "اقترح", "اقتراحات", "من له", "من عليه", "الديون المتأخرة", "المتأخرة", "الميزانية")
        return text.contains("؟") || text.contains("?") || starters.any { q.contains(it) }
    }

    fun parseTransactionCommand(
        rawInput: String,
        currencies: List<CurrencyEntity>,
        categories: List<CategoryEntity>,
        defaultCurrencyCode: String
    ): ProposedAction? {
        val text = MoneyMath.normalizeDigits(rawInput).trim()
        val amountMinor = extractAmountMinor(text) ?: return null
        if (amountMinor <= 0L) return null

        val type = detectTransactionType(text)
        val currencyCode = detectCurrencyCode(text, currencies, defaultCurrencyCode)
        val timestamp = detectDate(text)
        val personName = if (type.isDebt || type.isRepayment) extractPersonName(text, type) else null
        val matchedCategory = if (type == TransactionType.EXPENSE || type == TransactionType.INCOME) {
            detectCategory(text, categories, if (type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME)
        } else null

        val title = when (type) {
            TransactionType.EXPENSE -> matchedCategory?.nameAr ?: extractShortDescription(text, "مصروف شخصي")
            TransactionType.INCOME -> matchedCategory?.nameAr ?: extractShortDescription(text, "إيراد شخصي")
            TransactionType.DEBT_LENT -> if (!personName.isNullOrBlank()) "سلفة لـ $personName" else "إقراض شخصي"
            TransactionType.DEBT_BORROWED -> if (!personName.isNullOrBlank()) "دين من $personName" else "اقتراض شخصي"
            TransactionType.REPAYMENT_RECEIVED -> if (!personName.isNullOrBlank()) "تحصيل من $personName" else "تحصيل دين"
            TransactionType.REPAYMENT_PAID -> if (!personName.isNullOrBlank()) "سداد إلى $personName" else "سداد دين"
        }

        return ProposedAction(
            type = type,
            amountMinor = amountMinor,
            currencyCode = currencyCode,
            title = title,
            categoryName = matchedCategory?.nameAr,
            categoryId = matchedCategory?.id,
            personName = personName,
            notes = text,
            timestamp = timestamp
        )
    }

    fun extractAmountMinor(rawText: String): Long? {
        val text = MoneyMath.normalizeDigits(rawInputFix(rawText))

        // Word-only amounts
        if (text.contains("نصف مليون") || text.contains("نص مليون")) {
            return BigDecimal("500000").multiply(MoneyMath.MINOR_FACTOR).longValueExact()
        }
        if (text.contains("مليونين")) {
            return BigDecimal("2000000").multiply(MoneyMath.MINOR_FACTOR).longValueExact()
        }
        if (Regex("""(?<!\d)\s*ألفين\b|\bالفين\b""").containsMatchIn(text)) {
            return BigDecimal("2000").multiply(MoneyMath.MINOR_FACTOR).longValueExact()
        }
        if (text.contains("نصف ألف") || text.contains("نص ألف") || text.contains("نص الف")) {
            return BigDecimal("500").multiply(MoneyMath.MINOR_FACTOR).longValueExact()
        }

        val match = numberRegex.find(text)
        if (match != null) {
            val rawNum = match.groupValues[1].replace(",", "")
            val base = runCatching { BigDecimal(rawNum) }.getOrNull() ?: return null
            val after = text.substring(match.range.last + 1).trimStart()
            val multiplier = when {
                after.startsWith("مليون") || after.startsWith("ملايين") -> BigDecimal("1000000")
                after.startsWith("ألف") || after.startsWith("الف") ||
                    after.startsWith("آلاف") || after.startsWith("الاف") -> BigDecimal("1000")
                else -> BigDecimal.ONE
            }
            val result = base.multiply(multiplier)
                .setScale(MoneyMath.MINOR_SCALE, RoundingMode.HALF_UP)
                .multiply(MoneyMath.MINOR_FACTOR)
            return runCatching { result.longValueExact() }.getOrNull()
        }

        if (text.contains("مليون")) {
            return BigDecimal("1000000").multiply(MoneyMath.MINOR_FACTOR).longValueExact()
        }
        if (text.contains("ألف") || text.contains("الف")) {
            return BigDecimal("1000").multiply(MoneyMath.MINOR_FACTOR).longValueExact()
        }
        return null
    }

    private fun rawInputFix(input: String): String =
        input.replace(Regex("""(\d)\s+(\d{3})(?!\d)"""), "$1$2")

    fun detectTransactionType(text: String): TransactionType {
        val t = text.trim()
        // Repayments first (more specific than generic "دفعت" or "سددت")
        if (hasAny(t, listOf("سددت ل", "سددت الي", "سددت إلى", "رديت ل", "رجعت ل", "دفعت من دين", "من الدين", "سداد ل", "سداد دين ل", "سددت دين"))) {
            return TransactionType.REPAYMENT_PAID
        }
        if (hasAny(t, listOf("سدد لي", "سددلي", "دفع لي", "رجع لي", "رجعلي", "رد لي", "استلمت من دين", "تحصيل من", "قبضت من دين", "وفاني", "سداد من"))) {
            return TransactionType.REPAYMENT_RECEIVED
        }
        // Debt lent (I gave money to someone to be repaid)
        if (hasAny(t, listOf("أقرضت", "اقرضت", "سلفت", "سلفني؟", "أعطيت", "اعطيت", "سلفة ل", "دين على", "دين ل", "ادينت ل"))) {
            return TransactionType.DEBT_LENT
        }
        // Debt borrowed (I took money from someone)
        if (hasAny(t, listOf("استلفت", "استلف", "اقترضت", "تدينت", "استدنت", "سلفني", "أخذت دين", "اخذت دين", "تسلف من", "دين من", "اقرضني", "أقرضني"))) {
            return TransactionType.DEBT_BORROWED
        }
        // Income
        if (hasAny(t, listOf("استلمت", "راتب", "راتبي", "قبضت", "دخل", "إيراد", "ايراد", "مكافأة", "مكافاة", "هدية", "أرباح", "ارباح", "عمل حر", "فريلانس", "دخل لي", "استرداد", "وصلني مبلغ"))) {
            return TransactionType.INCOME
        }
        // Default = Expense
        return TransactionType.EXPENSE
    }

    fun detectCurrencyCode(
        text: String,
        currencies: List<CurrencyEntity>,
        defaultCurrencyCode: String
    ): String {
        val lower = text.lowercase()
        if (lower.contains("دولار") || lower.contains("usd") || lower.contains("$")) {
            if (currencies.any { it.code == "USD" }) return "USD"
        }
        if (lower.contains("سعودي") || lower.contains("sar") || lower.contains("ر.س")) {
            if (currencies.any { it.code == "SAR" }) return "SAR"
        }
        if (lower.contains("يمني") || lower.contains("yer") || lower.contains("ر.ي")) {
            if (currencies.any { it.code == "YER" }) return "YER"
        }
        // Check custom currencies by code or Arabic name
        currencies.forEach { curr ->
            if (lower.contains(curr.code.lowercase()) || lower.contains(curr.nameAr.lowercase())) {
                return curr.code
            }
        }
        return defaultCurrencyCode
    }

    fun detectDate(text: String, nowMs: Long = DateUtils.now()): Long {
        return when {
            text.contains("أول أمس") || text.contains("اول امس") || text.contains("قبل أمس") || text.contains("قبل امس") -> DateUtils.daysAgo(2)
            text.contains("أمس") || text.contains("امس") || text.contains("البارحة") -> DateUtils.daysAgo(1)
            else -> nowMs
        }
    }

    fun extractPersonName(text: String, type: TransactionType): String? {
        val patterns = when (type) {
            TransactionType.DEBT_LENT -> listOf(
                Regex("""(?:أقرضت|اقرضت|سلفت|أعطيت|اعطيت)\s+(?:الاخ|الأخ|أخوي|صاحبي|صديقي|زميلي|لـ|ل)?\s*([\p{InArabic}A-Za-z]+(?:\s+[\p{InArabic}A-Za-z]+)?)""")
            )
            TransactionType.DEBT_BORROWED -> listOf(
                Regex("""(?:استلفت|اقترضت|تدينت|استدنت)\s+(?:من)\s+(?:الاخ|الأخ|صاحبي|صديقي)?\s*([\p{InArabic}A-Za-z]+(?:\s+[\p{InArabic}A-Za-z]+)?)"""),
                Regex("""(?:سلفني|أقرضني|اقرضني)\s+([\p{InArabic}A-Za-z]+)""")
            )
            TransactionType.REPAYMENT_PAID -> listOf(
                Regex("""(?:سددت|رديت|رجعت|دفعت)\s+(?:لـ|ل|إلى|الي)\s*([\p{InArabic}A-Za-z]+(?:\s+[\p{InArabic}A-Za-z]+)?)"""),
                Regex("""(?:سداد)\s+(?:لـ|ل|إلى|الي)\s*([\p{InArabic}A-Za-z]+)""")
            )
            TransactionType.REPAYMENT_RECEIVED -> listOf(
                Regex("""(?:سدد|دفع|رجع|رد|وفى)\s*(?:لي)?\s*([\p{InArabic}A-Za-z]+(?:\s+[\p{InArabic}A-Za-z]+)?)"""),
                Regex("""(?:تحصيل|استلمت|قبضت)\s+(?:من)\s+([\p{InArabic}A-Za-z]+)""")
            )
            else -> emptyList()
        }

        val stopWords = setOf(
            "مبلغ", "ريال", "دولار", "سعودي", "يمني", "ألف", "الف", "آلاف", "الاف", "مليون",
            "من", "في", "على", "اليوم", "أمس", "امس", "دين", "الدين", "سلفة", "لي"
        )
        for (regex in patterns) {
            val m = regex.find(text)
            if (m != null) {
                val candidate = m.groupValues[1]
                    .split(Regex("""\s+"""))
                    .takeWhile { it !in stopWords && !it.any(Char::isDigit) }
                    .take(2)
                    .joinToString(" ")
                    .trim()
                if (candidate.length >= 2 && candidate !in stopWords) {
                    return candidate
                }
            }
        }
        return null
    }

    fun detectCategory(
        text: String,
        categories: List<CategoryEntity>,
        categoryType: CategoryType
    ): CategoryEntity? {
        val typed = categories.filter { it.type == categoryType.name }
        val lower = text.lowercase()
        // Direct match with custom/default category names
        typed.firstOrNull { lower.contains(it.nameAr.lowercase()) }?.let { return it }
        // Keyword match
        for ((catName, keywords) in categoryKeywords) {
            if (keywords.any { lower.contains(it) }) {
                typed.firstOrNull { it.nameAr == catName }?.let { return it }
            }
        }
        return if (categoryType == CategoryType.EXPENSE) {
            typed.firstOrNull { it.nameAr == "المصاريف الشخصية الأخرى" } ?: typed.lastOrNull()
        } else {
            typed.firstOrNull { it.nameAr == "مصادر دخل أخرى" } ?: typed.lastOrNull()
        }
    }

    private fun extractShortDescription(text: String, fallback: String): String {
        val cleaned = text
            .replace(numberRegex, "")
            .replace(Regex("""(ريال|يمني|سعودي|دولار|ألف|الف|آلاف|الاف|مليون|اليوم|أمس|امس|صرفت|دفعت|استلمت|قبضت|على|في|من|لـ)"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return cleaned.take(40).ifEmpty { fallback }
    }

    private fun hasAny(text: String, keywords: List<String>): Boolean =
        keywords.any { text.contains(it, ignoreCase = true) }

    // ---- Grounded Database Query Engine (ZERO hallucinated numbers) ----

    suspend fun answerFinancialQuery(
        rawQuery: String,
        repository: SmartDaftarRepository,
        currencies: List<CurrencyEntity>,
        categories: List<CategoryEntity>
    ): String {
        val q = rawQuery.lowercase()
        val txs = repository.getAllTransactions()
        val dashboard = repository.computeDashboard(
            currencies = currencies,
            categories = categories,
            txs = txs,
            budgets = emptyList()
        )
        val baseSym = dashboard.baseCurrency.symbol

        // This week spending
        if (q.contains("أسبوع") || q.contains("اسبوع")) {
            val weekStart = DateUtils.startOfWeek()
            val weekTxs = txs.filter { it.type == TransactionType.EXPENSE.name && it.timestamp >= weekStart }
            if (weekTxs.isEmpty()) {
                return "لم يتم تسجيل أي مصاريف هذا الأسبوع حتى الآن."
            }
            val byCurr = weekTxs.groupBy { it.currencyCode }
                .map { (code, list) ->
                    val sym = currencies.firstOrNull { it.code == code }?.symbol ?: code
                    val sum = list.sumOf { it.amountMinor }
                    "• ${MoneyMath.formatWithCurrency(sum, sym)} (${list.size} عملية)"
                }
            val totalBase = weekTxs.sumOf { MoneyMath.convertToBaseMinor(it.amountMinor, it.exchangeRateMicros) }
            return buildString {
                append("📊 مصاريفك هذا الأسبوع:\n")
                append(byCurr.joinToString("\n"))
                if (weekTxs.map { it.currencyCode }.distinct().size > 1) {
                    append("\n\nالمعادل الموحد بالعملة الأساسية: ${MoneyMath.formatWithCurrency(totalBase, baseSym)}")
                }
            }
        }

        // Compare this month vs last month
        if (q.contains("قارن") || q.contains("مقارنة") || (q.contains("الشهر الماضي") && q.contains("هذا الشهر"))) {
            val comp = repository.computePeriodComparison()
            val direction = when {
                comp.expenseDiffBaseMinor > 0L -> "ارتفاع بنسبة ${comp.expenseChangePercent}%"
                comp.expenseDiffBaseMinor < 0L -> "انخفاض بنسبة ${kotlin.math.abs(comp.expenseChangePercent)}%"
                else -> "دون تغيير"
            }
            return buildString {
                append("📈 مقارنة المصاريف (محسوبة بالمعادل الموحد $baseSym):\n")
                append("• ${comp.currentLabel}: ${MoneyMath.formatWithCurrency(comp.currentExpenseBaseMinor, baseSym)}\n")
                append("• ${comp.previousLabel}: ${MoneyMath.formatWithCurrency(comp.previousExpenseBaseMinor, baseSym)}\n")
                append("• الفرق: ${MoneyMath.formatWithCurrency(kotlin.math.abs(comp.expenseDiffBaseMinor), baseSym)} ($direction)")
            }
        }

        // Top spending category this month
        if (q.contains("أكثر تصنيف") || q.contains("اكثر تصنيف") || q.contains("أعلى تصنيف") || q.contains("اعلى تصنيف") || q.contains("أين تذهب")) {
            val top = dashboard.monthlyTopCategories
            if (top.isEmpty()) {
                return "لا توجد مصاريف مسجلة هذا الشهر لتحليل التصنيفات."
            }
            return buildString {
                append("🏷️ أكثر التصنيفات إنفاقاً هذا الشهر (بالمعادل $baseSym):\n")
                top.take(5).forEachIndexed { idx, cat ->
                    append("${idx + 1}. ${cat.nameAr}: ${MoneyMath.formatWithCurrency(cat.amountBaseMinor, baseSym)} (${cat.percentage}%)\n")
                }
                append("\nنصيحة: ركّز على تقليل الإنفاق في «${top.first().nameAr}» لتوفير جزء أكبر من دخلك.")
            }
        }

        // Debts summary / overdue debts
        if (q.contains("ديون") || q.contains("دين") || q.contains("لي وكم علي") || q.contains("متأخر")) {
            val active = repository.getAllActiveDebts()
            if (active.isEmpty()) {
                return "لا توجد ديون نشطة مسجلة حالياً."
            }
            val perCurr = dashboard.currencyBalances.filter {
                it.receivableRemainingMinor != 0L || it.payableRemainingMinor != 0L
            }
            val overdue = active.filter { it.isOverdue }
            return buildString {
                append("📒 ملخص ديونك الحقيقي:\n")
                perCurr.forEach { bal ->
                    append("\nالعملة: ${bal.currency.nameAr}\n")
                    append("• مستحقة لك: ${MoneyMath.formatWithCurrency(bal.receivableRemainingMinor, bal.currency.symbol)}\n")
                    append("• مستحقة عليك: ${MoneyMath.formatWithCurrency(bal.payableRemainingMinor, bal.currency.symbol)}\n")
                }
                if (overdue.isNotEmpty()) {
                    append("\n⚠️ الديون المتأخرة (${overdue.size}):\n")
                    overdue.take(5).forEach { d ->
                        append("• ${d.person?.name ?: "شخص"}: متبقي ${MoneyMath.formatWithCurrency(d.remainingMinor, d.currency.symbol)} (استحقت ${DateUtils.formatDate(d.debt.dueDate ?: 0L)})\n")
                    }
                }
            }
        }

        // Daily / Today spending
        if (q.contains("اليوم")) {
            return buildString {
                append("📅 ملخص اليوم (بالمعادل $baseSym):\n")
                append("• الدخل اليوم: ${MoneyMath.formatWithCurrency(dashboard.unifiedDailyIncomeBaseMinor, baseSym)}\n")
                append("• المصاريف اليوم: ${MoneyMath.formatWithCurrency(dashboard.unifiedDailyExpenseBaseMinor, baseSym)}\n")
                val net = dashboard.unifiedDailyIncomeBaseMinor - dashboard.unifiedDailyExpenseBaseMinor
                append("• الصافي: ${MoneyMath.formatWithCurrency(net, baseSym)}")
            }
        }

        // General financial summary / advice
        return buildString {
            append("💼 ملخصك المالي الحقيقي:\n")
            dashboard.currencyBalances.forEach { b ->
                if (b.availableBalanceMinor != 0L || b.totalIncomeMinor != 0L || b.totalExpenseMinor != 0L) {
                    append("\n[${b.currency.nameAr}]\n")
                    append("• المتاح: ${MoneyMath.formatWithCurrency(b.availableBalanceMinor, b.currency.symbol)}\n")
                    append("• دخل الشهر: ${MoneyMath.formatWithCurrency(b.monthlyIncomeMinor, b.currency.symbol)}\n")
                    append("• مصاريف الشهر: ${MoneyMath.formatWithCurrency(b.monthlyExpenseMinor, b.currency.symbol)}\n")
                }
            }
            if (txs.isEmpty()) {
                append("\nلا توجد معاملات مسجلة بعد. ابدأ بتسجيل مصاريفك أو دخلك أو ديونك!")
            } else {
                append("\n• الديون لك (موحد $baseSym): ${MoneyMath.formatWithCurrency(dashboard.unifiedReceivableBaseMinor, baseSym)}")
                append("\n• الديون عليك (موحد $baseSym): ${MoneyMath.formatWithCurrency(dashboard.unifiedPayableBaseMinor, baseSym)}")
                if (dashboard.monthlyTopCategories.isNotEmpty()) {
                    append("\n• أعلى تصنيف هذا الشهر: ${dashboard.monthlyTopCategories.first().nameAr} (${dashboard.monthlyTopCategories.first().percentage}%)")
                }
            }
        }
    }
}
