package com.smartdaftar.ai.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "smart_daftar_prefs")

enum class ThemeMode(val labelAr: String) {
    SYSTEM("تلقائي (النظام)"),
    LIGHT("الوضع النهاري"),
    DARK("الوضع الليلي")
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultCurrencyCode: String = "YER",
    val hideAmounts: Boolean = false,
    val flagSecureEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val pinEnabled: Boolean = false,
    val dailyExpenseReminderEnabled: Boolean = true,
    val dailyReminderHour: Int = 21,
    val dailySummaryEnabled: Boolean = false,
    val debtAlertsEnabled: Boolean = true,
    val budgetAlertsEnabled: Boolean = true,
    val userDisplayName: String = ""
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_CURRENCY = stringPreferencesKey("default_currency")
        val HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
        val FLAG_SECURE = booleanPreferencesKey("flag_secure")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val DAILY_REMINDER = booleanPreferencesKey("daily_reminder")
        val DAILY_REMINDER_HOUR = intPreferencesKey("daily_reminder_hour")
        val DAILY_SUMMARY = booleanPreferencesKey("daily_summary")
        val DEBT_ALERTS = booleanPreferencesKey("debt_alerts")
        val BUDGET_ALERTS = booleanPreferencesKey("budget_alerts")
        val USER_NAME = stringPreferencesKey("user_display_name")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            defaultCurrencyCode = prefs[Keys.DEFAULT_CURRENCY] ?: "YER",
            hideAmounts = prefs[Keys.HIDE_AMOUNTS] ?: false,
            flagSecureEnabled = prefs[Keys.FLAG_SECURE] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            dailyExpenseReminderEnabled = prefs[Keys.DAILY_REMINDER] ?: true,
            dailyReminderHour = prefs[Keys.DAILY_REMINDER_HOUR] ?: 21,
            dailySummaryEnabled = prefs[Keys.DAILY_SUMMARY] ?: false,
            debtAlertsEnabled = prefs[Keys.DEBT_ALERTS] ?: true,
            budgetAlertsEnabled = prefs[Keys.BUDGET_ALERTS] ?: true,
            userDisplayName = prefs[Keys.USER_NAME] ?: ""
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultCurrency(code: String) {
        context.dataStore.edit { it[Keys.DEFAULT_CURRENCY] = code }
    }

    suspend fun setHideAmounts(hide: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_AMOUNTS] = hide }
    }

    suspend fun setFlagSecure(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FLAG_SECURE] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setPinEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PIN_ENABLED] = enabled }
    }

    suspend fun setDailyReminder(enabled: Boolean, hour: Int = 21) {
        context.dataStore.edit {
            it[Keys.DAILY_REMINDER] = enabled
            it[Keys.DAILY_REMINDER_HOUR] = hour.coerceIn(0, 23)
        }
    }

    suspend fun setDailySummary(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DAILY_SUMMARY] = enabled }
    }

    suspend fun setDebtAlerts(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEBT_ALERTS] = enabled }
    }

    suspend fun setBudgetAlerts(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BUDGET_ALERTS] = enabled }
    }

    suspend fun setUserDisplayName(name: String) {
        context.dataStore.edit { it[Keys.USER_NAME] = name.trim() }
    }
}
