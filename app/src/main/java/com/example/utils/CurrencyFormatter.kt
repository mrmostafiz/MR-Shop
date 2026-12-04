package com.example.utils

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object CurrencyFormatter {
    private val enSymbols = DecimalFormatSymbols(Locale.US)
    private val decimalFormat = DecimalFormat("#,##0.##", enSymbols)
    private val twoDecimalFormat = DecimalFormat("#,##0.00", enSymbols)

    fun formatBdt(amount: Double, showDecimals: Boolean = false): String {
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
        val formatted = if (showDecimals || (safe % 1.0 != 0.0)) {
            twoDecimalFormat.format(safe)
        } else {
            decimalFormat.format(safe)
        }
        return "৳ $formatted"
    }

    fun formatNumber(value: Int): String = decimalFormat.format(value)

    fun formatNumber(value: Double): String = decimalFormat.format(value)
}

object DateTimeUtils {
    fun formatDateTime(timestamp: Long, language: AppLanguage): String {
        val locale = if (language == AppLanguage.BANGLA) Locale("bn", "BD") else Locale.ENGLISH
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", locale)
        return sdf.format(Date(timestamp))
    }

    fun formatDate(timestamp: Long, language: AppLanguage): String {
        val locale = if (language == AppLanguage.BANGLA) Locale("bn", "BD") else Locale.ENGLISH
        val sdf = SimpleDateFormat("dd MMM yyyy", locale)
        return sdf.format(Date(timestamp))
    }

    fun formatTime(timestamp: Long, language: AppLanguage): String {
        val locale = if (language == AppLanguage.BANGLA) Locale("bn", "BD") else Locale.ENGLISH
        val sdf = SimpleDateFormat("hh:mm a", locale)
        return sdf.format(Date(timestamp))
    }

    fun formatShortDate(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd/MM", Locale.ENGLISH)
        return sdf.format(Date(timestamp))
    }

    fun startOfToday(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfToday(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun daysAgoStart(days: Int): Long {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -days)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun startOfMonth(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun generateInvoiceNumber(): String {
        val sdf = SimpleDateFormat("yyMMdd-HHmmss", Locale.US)
        val suffix = (10..99).random()
        return "INV-${sdf.format(Date())}-$suffix"
    }
}
