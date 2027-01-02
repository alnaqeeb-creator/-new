package com.smartdaftar.ai.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        CurrencyEntity::class,
        CategoryEntity::class,
        PersonEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        AuditLogEntity::class,
        AiMessageEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SmartDaftarDatabase : RoomDatabase() {
    abstract fun currencyDao(): CurrencyDao
    abstract fun categoryDao(): CategoryDao
    abstract fun personDao(): PersonDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun aiMessageDao(): AiMessageDao

    companion object {
        const val DB_NAME = "smart_daftar_ai.db"

        @Volatile
        private var INSTANCE: SmartDaftarDatabase? = null

        fun getInstance(context: Context): SmartDaftarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): SmartDaftarDatabase {
            lateinit var db: SmartDaftarDatabase
            db = Room.databaseBuilder(
                context,
                SmartDaftarDatabase::class.java,
                DB_NAME
            )
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaults(db)
                        }
                    }
                })
                // No fallbackToDestructiveMigration: protects user financial data across app updates.
                .build()
            return db
        }

        suspend fun seedDefaults(db: SmartDaftarDatabase) {
            db.currencyDao().insertAllIgnore(defaultCurrencies())
            if (db.categoryDao().count() == 0) {
                db.categoryDao().insertAll(defaultCategories())
            }
        }

        fun defaultCurrencies(): List<CurrencyEntity> = listOf(
            // Base currency = YER. Rates are editable manually by the user inside Settings/Currencies.
            CurrencyEntity("YER", "الريال اليمني", "ر.ي", 1_000_000L, isBase = true, isCustom = false, decimals = 0),
            CurrencyEntity("USD", "الدولار الأمريكي", "$", 535_000_000L, isBase = false, isCustom = false, decimals = 2),
            CurrencyEntity("SAR", "الريال السعودي", "ر.س", 142_000_000L, isBase = false, isCustom = false, decimals = 2)
        )

        fun defaultCategories(): List<CategoryEntity> = listOf(
            // Personal Expense Categories ONLY (strictly no commercial/store categories)
            CategoryEntity(nameAr = "الطعام والشراب", type = CategoryType.EXPENSE.name, iconName = "restaurant", colorHex = "#E06A4E", sortOrder = 1),
            CategoryEntity(nameAr = "المواصلات", type = CategoryType.EXPENSE.name, iconName = "directions_car", colorHex = "#2F7D9A", sortOrder = 2),
            CategoryEntity(nameAr = "الصحة والأدوية", type = CategoryType.EXPENSE.name, iconName = "medical_services", colorHex = "#0E8A6D", sortOrder = 3),
            CategoryEntity(nameAr = "الملابس", type = CategoryType.EXPENSE.name, iconName = "checkroom", colorHex = "#A3649F", sortOrder = 4),
            CategoryEntity(nameAr = "الاتصالات والإنترنت", type = CategoryType.EXPENSE.name, iconName = "wifi", colorHex = "#4B6CB7", sortOrder = 5),
            CategoryEntity(nameAr = "السكن والإيجار", type = CategoryType.EXPENSE.name, iconName = "home", colorHex = "#C48A2A", sortOrder = 6),
            CategoryEntity(nameAr = "التعليم", type = CategoryType.EXPENSE.name, iconName = "school", colorHex = "#3E6B99", sortOrder = 7),
            CategoryEntity(nameAr = "الترفيه", type = CategoryType.EXPENSE.name, iconName = "movie", colorHex = "#C74E78", sortOrder = 8),
            CategoryEntity(nameAr = "المصاريف العائلية", type = CategoryType.EXPENSE.name, iconName = "family_restroom", colorHex = "#7A5FA8", sortOrder = 9),
            CategoryEntity(nameAr = "المصاريف الشخصية الأخرى", type = CategoryType.EXPENSE.name, iconName = "more_horiz", colorHex = "#647470", sortOrder = 10),

            // Personal Income Categories
            CategoryEntity(nameAr = "الراتب", type = CategoryType.INCOME.name, iconName = "payments", colorHex = "#0B875B", sortOrder = 1),
            CategoryEntity(nameAr = "الدخل الإضافي", type = CategoryType.INCOME.name, iconName = "add_card", colorHex = "#1A9A78", sortOrder = 2),
            CategoryEntity(nameAr = "العمل الحر", type = CategoryType.INCOME.name, iconName = "work", colorHex = "#247BA0", sortOrder = 3),
            CategoryEntity(nameAr = "الهدايا", type = CategoryType.INCOME.name, iconName = "card_giftcard", colorHex = "#C98D26", sortOrder = 4),
            CategoryEntity(nameAr = "استرداد الأموال", type = CategoryType.INCOME.name, iconName = "replay", colorHex = "#5A7D7C", sortOrder = 5),
            CategoryEntity(nameAr = "مصادر دخل أخرى", type = CategoryType.INCOME.name, iconName = "savings", colorHex = "#4B8B6F", sortOrder = 6)
        )
    }
}
