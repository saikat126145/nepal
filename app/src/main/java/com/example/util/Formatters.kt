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
    private val timestampFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

    private val bnMonths = arrayOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল",
        "মে", "জুন", "জুলাই", "আগস্ট",
        "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )
    private val enMonths = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    private val enMonthsFull = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    private val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun toBengaliDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            if (ch in '0'..'9') append(bnDigits[ch - '0']) else append(ch)
        }
    }

    fun fromBengaliDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            val idx = bnDigits.indexOf(ch)
            if (idx >= 0) append(('0' + idx)) else append(ch)
        }
    }

    /**
     * Matches a search query against entry name, note/land name, and date in both Bengali and English forms
     * (supports ISO yyyy-MM-dd, dd/MM/yyyy, dd-MM-yyyy, Bangla/English digits, and month names).
     */
    fun matchesEntrySearch(query: String, name: String, note: String, isoDate: String): Boolean {
        val rawQ = query.trim().lowercase(Locale.ROOT)
        if (rawQ.isEmpty()) return true
        val normQ = fromBengaliDigits(rawQ)

        if (name.lowercase(Locale.ROOT).contains(rawQ) || name.lowercase(Locale.ROOT).contains(normQ)) return true
        if (note.lowercase(Locale.ROOT).contains(rawQ) || note.lowercase(Locale.ROOT).contains(normQ)) return true
        if (isoDate.lowercase(Locale.ROOT).contains(normQ)) return true

        val enDate = formatDateDisplay(isoDate, "en").lowercase(Locale.ROOT)
        if (enDate.contains(normQ)) return true

        val bnDate = formatDateDisplay(isoDate, "bn").lowercase(Locale.ROOT)
        if (bnDate.contains(rawQ) || fromBengaliDigits(bnDate).contains(normQ)) return true

        val parts = isoDate.split("-")
        if (parts.size == 3) {
            val y = parts[0]
            val mInt = parts[1].toIntOrNull()
            val dInt = parts[2].toIntOrNull()
            if (mInt != null && mInt in 1..12 && dInt != null) {
                val enFull = "$dInt ${enMonthsFull[mInt - 1].lowercase(Locale.ROOT)} $y"
                if (enFull.contains(normQ)) return true
                val dd = parts[2]
                val mm = parts[1]
                val slashPadded = "$dd/$mm/$y"
                val dashPadded = "$dd-$mm-$y"
                val slashShort = "$dInt/$mInt/$y"
                if (slashPadded.contains(normQ) || dashPadded.contains(normQ) || slashShort.contains(normQ)) return true
            }
        }
        return false
    }

    fun formatYear(year: Int, lang: String = "bn"): String =
        if (lang == "en") year.toString() else toBengaliDigits(year.toString())

    fun monthName(monthNumber: Int, lang: String = "bn", full: Boolean = true): String {
        val idx = (monthNumber - 1).coerceIn(0, 11)
        return when {
            lang == "en" && full -> enMonthsFull[idx]
            lang == "en" -> enMonths[idx]
            else -> bnMonths[idx]
        }
    }

    fun todayIso(): String = isoFormat.format(Date())

    fun currentMonthIso(): String = monthFormat.format(Date())

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

    fun millisToIso(millis: Long): String = isoFormat.format(Date(millis))

    fun isoToMillis(iso: String): Long {
        return try {
            isoFormat.parse(iso)?.time ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    /**
     * Always includes the year beside the date:
     * - Bengali ("bn"): e.g. "১৯ ডিসেম্বর ২০২৬"
     * - English ("en"): e.g. "19 Dec 2026"
     */
    fun formatDateDisplay(iso: String, lang: String = "bn"): String {
        val parts = iso.split("-")
        if (parts.size != 3) return iso
        val year = parts[0]
        val monthIdx = parts[1].toIntOrNull()?.minus(1) ?: return iso
        val dayInt = parts[2].toIntOrNull() ?: return iso
        if (monthIdx !in 0..11) return iso
        return if (lang == "en") {
            "$dayInt ${enMonths[monthIdx]} $year"
        } else {
            "${toBengaliDigits(dayInt.toString())} ${bnMonths[monthIdx]} ${toBengaliDigits(year)}"
        }
    }

    /**
     * Always includes the year beside the month:
     * - Bengali ("bn"): e.g. "ডিসেম্বর ২০২৬"
     * - English ("en"): e.g. "Dec 2026"
     */
    fun formatMonthDisplay(ym: String, lang: String = "bn", full: Boolean = false): String {
        val parts = ym.split("-")
        if (parts.size != 2) return ym
        val year = parts[0]
        val monthNum = parts[1].toIntOrNull() ?: return ym
        if (monthNum !in 1..12) return ym
        val name = monthName(monthNum, lang, full)
        return if (lang == "en") {
            "$name $year"
        } else {
            "$name ${toBengaliDigits(year)}"
        }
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
