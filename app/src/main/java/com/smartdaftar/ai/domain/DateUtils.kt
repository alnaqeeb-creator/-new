package com.smartdaftar.ai.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {
    private val arLocale = Locale("ar")

    fun now(): Long = System.currentTimeMillis()

    fun monthKey(timestamp: Long = now()): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun previousMonthKey(currentKey: String = monthKey()): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance()
        cal.time = sdf.parse(currentKey) ?: Date()
        cal.add(Calendar.MONTH, -1)
        return sdf.format(cal.time)
    }

    fun startOfDay(timestamp: Long = now()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDay(timestamp: Long = now()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun startOfWeek(timestamp: Long = now()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = timestamp
            firstDayOfWeek = Calendar.SATURDAY
            set(Calendar.DAY_OF_WEEK, Calendar.SATURDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis > timestamp) {
                add(Calendar.DAY_OF_YEAR, -7)
            }
        }
        return cal.timeInMillis
    }

    fun startOfMonth(monthKey: String = monthKey()): Long {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance().apply {
            time = sdf.parse(monthKey) ?: Date()
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfMonth(monthKey: String = monthKey()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfMonth(monthKey)
            add(Calendar.MONTH, 1)
            add(Calendar.MILLISECOND, -1)
        }
        return cal.timeInMillis
    }

    fun startOfYear(year: Int = Calendar.getInstance().get(Calendar.YEAR)): Long {
        val cal = Calendar.getInstance().apply {
            set(year, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfYear(year: Int = Calendar.getInstance().get(Calendar.YEAR)): Long {
        val cal = Calendar.getInstance().apply {
            set(year, Calendar.DECEMBER, 31, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    fun daysAgo(days: Int): Long {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -days)
        }
        return cal.timeInMillis
    }

    fun daysFromNow(days: Int): Long {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, days)
        }
        return cal.timeInMillis
    }

    fun formatDate(timestamp: Long): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun formatDateTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd - hh:mm a", Locale.US)
        return sdf.format(Date(timestamp))
    }

    fun formatShortDay(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd MMM", arLocale)
        return sdf.format(Date(timestamp))
    }

    fun formatMonthArabic(monthKey: String): String {
        val parser = SimpleDateFormat("yyyy-MM", Locale.US)
        val date = parser.parse(monthKey) ?: return monthKey
        val sdf = SimpleDateFormat("MMMM yyyy", arLocale)
        return sdf.format(date)
    }

    fun isOverdue(dueDate: Long?, nowMs: Long = now()): Boolean {
        if (dueDate == null) return false
        return dueDate < startOfDay(nowMs)
    }

    fun daysUntil(targetMs: Long, nowMs: Long = now()): Long {
        val diff = startOfDay(targetMs) - startOfDay(nowMs)
        return diff / 86_400_000L
    }

    fun isSameDay(a: Long, b: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = a }
        val c2 = Calendar.getInstance().apply { timeInMillis = b }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }
}
