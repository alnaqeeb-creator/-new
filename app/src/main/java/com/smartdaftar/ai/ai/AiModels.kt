package com.smartdaftar.ai.ai

import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.domain.DateUtils
import org.json.JSONObject

data class ProposedAction(
    val type: TransactionType,
    val amountMinor: Long,
    val currencyCode: String,
    val title: String,
    val categoryName: String? = null,
    val categoryId: Long? = null,
    val personName: String? = null,
    val personId: Long? = null,
    val relatedDebtId: Long? = null,
    val notes: String = "",
    val timestamp: Long = DateUtils.now(),
    val dueDate: Long? = null,
    val isDuplicateWarning: Boolean = false,
    val duplicateReason: String? = null
) {
    fun toJson(): String = JSONObject().apply {
        put("type", type.name)
        put("amountMinor", amountMinor)
        put("currencyCode", currencyCode)
        put("title", title)
        put("categoryName", categoryName ?: JSONObject.NULL)
        put("categoryId", categoryId ?: JSONObject.NULL)
        put("personName", personName ?: JSONObject.NULL)
        put("personId", personId ?: JSONObject.NULL)
        put("relatedDebtId", relatedDebtId ?: JSONObject.NULL)
        put("notes", notes)
        put("timestamp", timestamp)
        put("dueDate", dueDate ?: JSONObject.NULL)
        put("isDuplicateWarning", isDuplicateWarning)
        put("duplicateReason", duplicateReason ?: JSONObject.NULL)
    }.toString()

    companion object {
        fun fromJson(json: String): ProposedAction? = runCatching {
            val o = JSONObject(json)
            ProposedAction(
                type = TransactionType.valueOf(o.getString("type")),
                amountMinor = o.getLong("amountMinor"),
                currencyCode = o.getString("currencyCode"),
                title = o.optString("title", ""),
                categoryName = if (o.isNull("categoryName")) null else o.getString("categoryName"),
                categoryId = if (o.isNull("categoryId")) null else o.getLong("categoryId"),
                personName = if (o.isNull("personName")) null else o.getString("personName"),
                personId = if (o.isNull("personId")) null else o.getLong("personId"),
                relatedDebtId = if (o.isNull("relatedDebtId")) null else o.getLong("relatedDebtId"),
                notes = o.optString("notes", ""),
                timestamp = o.optLong("timestamp", DateUtils.now()),
                dueDate = if (o.isNull("dueDate")) null else o.getLong("dueDate"),
                isDuplicateWarning = o.optBoolean("isDuplicateWarning", false),
                duplicateReason = if (o.isNull("duplicateReason")) null else o.getString("duplicateReason")
            )
        }.getOrNull()
    }
}

data class AiAssistantResponse(
    val replyText: String,
    val proposedAction: ProposedAction? = null,
    val usedCloudApi: Boolean = false,
    val providerLabel: String = "المحرك الذكي المحلي"
)
