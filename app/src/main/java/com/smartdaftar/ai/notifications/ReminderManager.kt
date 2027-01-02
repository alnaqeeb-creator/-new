package com.smartdaftar.ai.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.smartdaftar.ai.R
import com.smartdaftar.ai.data.db.SmartDaftarDatabase
import com.smartdaftar.ai.data.prefs.AppPreferences
import com.smartdaftar.ai.data.repository.BudgetStatus
import com.smartdaftar.ai.data.repository.SmartDaftarRepository
import com.smartdaftar.ai.domain.MoneyMath
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

object ReminderManager {
    const val CHANNEL_DEBTS = "channel_debts"
    const val CHANNEL_DAILY = "channel_daily"
    const val CHANNEL_BUDGET = "channel_budget"
    private const val WORK_NAME = "smart_daftar_daily_reminders"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DEBTS, "تنبيهات الديون ومواعيد السداد", NotificationManager.IMPORTANCE_HIGH)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DAILY, "تذكيرات المصاريف والملخص اليومي", NotificationManager.IMPORTANCE_DEFAULT)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_BUDGET, "تنبيهات الميزانية", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    fun scheduleDailyWorker(context: Context) {
        runCatching {
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }

    fun showBudgetAlert(context: Context, status: BudgetStatus) {
        ensureChannels(context)
        val label = status.category?.nameAr ?: "الميزانية الشهرية العامة"
        val title = if (status.isExceeded) "تجاوزت ميزانية $label!" else "اقتربت من حد ميزانية $label"
        val body = "المصروف: ${MoneyMath.formatWithCurrency(status.spentMinor, status.currency.symbol)} " +
            "من أصل ${MoneyMath.formatWithCurrency(status.budget.limitMinor, status.currency.symbol)} (${status.percentUsed}%)"
        notifySafe(context, CHANNEL_BUDGET, 3000 + status.budget.id.toInt(), title, body)
    }

    internal fun notifySafe(context: Context, channelId: String, id: Int, title: String, body: String) {
        runCatching {
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(id, notif)
        }
    }
}

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = AppPreferences(applicationContext).settingsFlow.first()
        val db = SmartDaftarDatabase.getInstance(applicationContext)
        val repo = SmartDaftarRepository(applicationContext, db)
        ReminderManager.ensureChannels(applicationContext)

        if (prefs.debtAlertsEnabled) {
            val active = repo.getAllActiveDebts()
            val overdue = active.filter { it.isOverdue }
            val dueSoon = active.filter { !it.isOverdue && (it.daysToDue ?: 99L) in 0L..2L }
            if (overdue.isNotEmpty()) {
                ReminderManager.notifySafe(
                    applicationContext,
                    ReminderManager.CHANNEL_DEBTS,
                    1001,
                    "تنبيه ديون متأخرة (${overdue.size})",
                    "لديك ${overdue.size} دين متأخر عن موعد سداده. افتح قسم الديون للمتابعة."
                )
            } else if (dueSoon.isNotEmpty()) {
                ReminderManager.notifySafe(
                    applicationContext,
                    ReminderManager.CHANNEL_DEBTS,
                    1002,
                    "موعد سداد ديون قريب (${dueSoon.size})",
                    "لديك ${dueSoon.size} دين يستحق خلال الأيام القادمة."
                )
            }
        }

        if (prefs.dailyExpenseReminderEnabled) {
            ReminderManager.notifySafe(
                applicationContext,
                ReminderManager.CHANNEL_DAILY,
                2001,
                "تذكير المحاسب الذكي",
                "لا تنسَ تسجيل مصاريفك وإيراداتك اليومية للحفاظ على دقة حساباتك."
            )
        }

        if (prefs.dailySummaryEnabled) {
            val dash = repo.computeDashboard(
                repo.getCurrencies(),
                repo.getCategories(),
                repo.getAllTransactions(),
                emptyList()
            )
            val sym = dash.baseCurrency.symbol
            ReminderManager.notifySafe(
                applicationContext,
                ReminderManager.CHANNEL_DAILY,
                2002,
                "الملخص المالي اليومي",
                "مصاريف اليوم: ${MoneyMath.formatWithCurrency(dash.unifiedDailyExpenseBaseMinor, sym)} | " +
                    "دخل اليوم: ${MoneyMath.formatWithCurrency(dash.unifiedDailyIncomeBaseMinor, sym)}"
            )
        }

        return Result.success()
    }
}
