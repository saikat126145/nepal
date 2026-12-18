package com.example.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtil {
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)
    private val displayFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    private val timestampFormat = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US)

    fun todayIso(): String = isoFormat.format(Date())

    fun currentMonthIso(): String = monthFormat.format(Date())

    fun millisToIso(millis: Long): String = isoFormat.format(Date(millis))

    fun isoToMillis(iso: String): Long {
        return try {
            isoFormat.parse(iso)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    fun formatDateDisplay(iso: String): String {
        val parts = iso.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else iso
    }

    fun formatMonthDisplay(ym: String): String {
        val parts = ym.split("-")
        if (parts.size != 2) return ym
        val monthIdx = parts[1].toIntOrNull()?.minus(1) ?: return ym
        val cal = Calendar.getInstance()
        cal.set(Calendar.MONTH, monthIdx.coerceIn(0, 11))
        val monthName = SimpleDateFormat("MMM", Locale.US).format(cal.time)
        return "$monthName ${parts[0]}"
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return ""
        return timestampFormat.format(Date(millis))
    }
}

object MoneyUtil {
    private val indianSymbols = DecimalFormatSymbols(Locale("en", "IN"))
    private val indianFormatter = DecimalFormat("#,##,##0.##", indianSymbols)

    fun formatMoney(amount: Double): String {
        val absVal = kotlin.math.abs(amount)
        val formatted = indianFormatter.format(absVal)
        return if (amount < 0) "-₹$formatted" else "₹$formatted"
    }
}
