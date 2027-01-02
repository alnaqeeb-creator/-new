package com.smartdaftar.ai.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TransactionType(val labelAr: String) {
    EXPENSE("مصروف"),
    INCOME("إيراد"),
    DEBT_LENT("أقرضت (لي)"),
    DEBT_BORROWED("اقترضت (عليّ)"),
    REPAYMENT_RECEIVED("تحصيل دين"),
    REPAYMENT_PAID("سداد دين");

    val isDebt: Boolean get() = this == DEBT_LENT || this == DEBT_BORROWED
    val isRepayment: Boolean get() = this == REPAYMENT_RECEIVED || this == REPAYMENT_PAID
}

enum class CategoryType(val labelAr: String) {
    EXPENSE("مصروفات"),
    INCOME("إيرادات")
}

enum class EntrySource(val labelAr: String) {
    MANUAL("يدوي"),
    AI_TEXT("مساعد ذكي"),
    AI_VOICE("إدخال صوتي")
}

enum class AuditAction(val labelAr: String) {
    CREATE("إضافة"),
    UPDATE("تعديل"),
    DELETE("حذف"),
    BACKUP("نسخ احتياطي"),
    RESTORE("استعادة")
}

enum class AiRole {
    USER,
    ASSISTANT
}

enum class AiActionStatus {
    NONE,
    PENDING,
    CONFIRMED,
    REJECTED,
    DUPLICATE_WARNING
}

@Entity(tableName = "currencies")
data class CurrencyEntity(
    @PrimaryKey val code: String,
    val nameAr: String,
    val symbol: String,
    /** How many base currency units equal 1 unit of this currency, scaled by 1_000_000 */
    val rateToBaseMicros: Long,
    val isBase: Boolean = false,
    val isCustom: Boolean = false,
    val decimals: Int = 2
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nameAr: String,
    val type: String, // CategoryType.name
    val iconName: String,
    val colorHex: String,
    val isCustom: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "persons",
    indices = [Index(value = ["name"])]
)
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["type"]),
        Index(value = ["currencyCode"]),
        Index(value = ["categoryId"]),
        Index(value = ["personId"]),
        Index(value = ["relatedDebtId"]),
        Index(value = ["timestamp"]),
        Index(value = ["dueDate"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // TransactionType.name
    /** Exact integer minor units (amount * 100) */
    val amountMinor: Long,
    val currencyCode: String,
    /** Snapshot of currency rate to base at transaction time (x1_000_000) */
    val exchangeRateMicros: Long,
    val categoryId: Long? = null,
    val personId: Long? = null,
    val relatedDebtId: Long? = null,
    val title: String,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val dueDate: Long? = null,
    val attachmentPath: String? = null,
    val source: String = EntrySource.MANUAL.name,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["monthKey", "currencyCode", "categoryId"], unique = true)
    ]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Null means overall monthly budget */
    val categoryId: Long? = null,
    val monthKey: String, // yyyy-MM
    val currencyCode: String,
    val limitMinor: Long,
    val alertThresholdPercent: Int = 80
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["timestamp"])]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String,
    val entityId: Long,
    val action: String, // AuditAction.name
    val summaryAr: String,
    val beforeJson: String? = null,
    val afterJson: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_messages",
    indices = [Index(value = ["timestamp"])]
)
data class AiMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // AiRole.name
    val content: String,
    val proposedActionJson: String? = null,
    val actionStatus: String = AiActionStatus.NONE.name,
    val isVoice: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
