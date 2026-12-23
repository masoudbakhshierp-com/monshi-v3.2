package com.example.utils

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object FarsiUtils {

    private val priceFormatter = ThreadLocal.withInitial { DecimalFormat("#,###") }
    private val dateTimeFormatter = ThreadLocal.withInitial { SimpleDateFormat("HH:mm - yyyy/MM/dd", Locale.getDefault()) }
    private val shortTimeFormatter = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    fun formatPrice(amountToman: Long): String {
        val formatted = priceFormatter.get()?.format(amountToman) ?: amountToman.toString()
        return "${toFarsiDigits(formatted)} تومان"
    }

    fun formatPriceShort(amountToman: Long): String {
        val formatted = priceFormatter.get()?.format(amountToman) ?: amountToman.toString()
        return toFarsiDigits(formatted)
    }

    fun toFarsiDigits(input: String): String {
        val farsiDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val builder = StringBuilder()
        for (ch in input) {
            if (ch in '0'..'9') {
                builder.append(farsiDigits[ch - '0'])
            } else {
                builder.append(ch)
            }
        }
        return builder.toString()
    }

    fun toEnglishDigits(input: String): String {
        return input
            .replace('۰', '0').replace('۱', '1').replace('۲', '2').replace('۳', '3').replace('۴', '4')
            .replace('۵', '5').replace('۶', '6').replace('۷', '7').replace('۸', '8').replace('۹', '9')
            .replace('٠', '0').replace('١', '1').replace('٢', '2').replace('٣', '3').replace('٤', '4')
            .replace('٥', '5').replace('٦', '6').replace('٧', '7').replace('٨', '8').replace('٩', '9')
    }

    fun formatArea(sqMeters: Double): String {
        val formatted = String.format(Locale.US, "%.2f", sqMeters).trimEnd('0').trimEnd('.')
        return "${toFarsiDigits(formatted)} متر مربع"
    }

    fun formatCurrentTimeFarsi(): String {
        return toFarsiDigits(dateTimeFormatter.get()?.format(Date()) ?: "")
    }

    fun formatShortTime(timestamp: Long): String {
        return toFarsiDigits(shortTimeFormatter.get()?.format(Date(timestamp)) ?: "")
    }

    data class JalaliDate(val jy: Int, val jm: Int, val jd: Int)

    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gDaysInMonth = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        val jDaysInMonth = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)

        val gy2 = gy - 1600
        val gm2 = gm - 1
        val gd2 = gd - 1

        var gDayNo = 365 * gy2 + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400
        for (i in 0 until gm2) gDayNo += gDaysInMonth[i]
        if (gm2 > 1 && ((gy % 4 == 0 && gy % 100 != 0) || gy % 400 == 0)) gDayNo += 1
        gDayNo += gd2

        var jDayNo = gDayNo - 79
        val jNp = jDayNo / 12053
        jDayNo %= 12053

        var jy = 979 + 33 * jNp + 4 * (jDayNo / 1461)
        jDayNo %= 1461

        if (jDayNo >= 366) {
            jy += (jDayNo - 1) / 365
            jDayNo = (jDayNo - 1) % 365
        }

        var jm = 12
        for (i in 0 until 11) {
            if (jDayNo < jDaysInMonth[i]) {
                jm = i + 1
                break
            }
            jDayNo -= jDaysInMonth[i]
        }
        val jd = jDayNo + 1

        return JalaliDate(jy, jm, jd)
    }

    fun getCurrentJalaliYear(): Int {
        val cal = Calendar.getInstance()
        return gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        ).jy
    }

    fun getCurrentJalaliDate(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance().apply {
            if (offsetDays != 0) add(Calendar.DAY_OF_MONTH, offsetDays)
        }
        val j = gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        return formatJalaliDate(j.jy, j.jm, j.jd)
    }

    fun formatJalaliDate(jy: Int, jm: Int, jd: Int): String {
        val raw = String.format(Locale.US, "%04d/%02d/%02d", jy, jm, jd)
        return toFarsiDigits(raw)
    }

    fun parseJalaliDate(input: String): JalaliDate? {
        val clean = toEnglishDigits(input).trim()
        val parts = clean.split("/", "-").filter { it.isNotBlank() }
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (y !in 1300..1500 || m !in 1..12) return null
        val maxDay = getJalaliMonthDays(y, m)
        if (d !in 1..maxDay) return null
        return JalaliDate(y, m, d)
    }

    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        val jy2 = jy - 979
        val jm2 = jm - 1
        val jd2 = jd - 1
        val jDaysInMonth = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)
        val gDaysInMonth = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

        var jDayNo = 365 * jy2 + (jy2 / 33) * 8 + ((jy2 % 33) + 3) / 4
        for (i in 0 until jm2) jDayNo += jDaysInMonth[i]
        jDayNo += jd2

        var gDayNo = jDayNo + 79
        var gy = 1600 + 400 * (gDayNo / 146097)
        gDayNo %= 146097

        var leap = true
        if (gDayNo >= 36525) {
            gDayNo--
            gy += 100 * (gDayNo / 36524)
            gDayNo %= 36524
            if (gDayNo >= 365) gDayNo++ else leap = false
        }

        gy += 4 * (gDayNo / 1461)
        gDayNo %= 1461

        if (gDayNo >= 366) {
            leap = false
            gDayNo--
            gy += gDayNo / 365
            gDayNo %= 365
        }

        var i = 0
        while (i < 11) {
            val v = gDaysInMonth[i] + if (i == 1 && leap) 1 else 0
            if (gDayNo < v) break
            gDayNo -= v
            i++
        }
        return Triple(gy, i + 1, gDayNo + 1)
    }

    fun isJalaliLeapYear(jy: Int): Boolean {
        val (gy, gm, gd) = jalaliToGregorian(jy, 12, 30)
        return gregorianToJalali(gy, gm, gd) == JalaliDate(jy, 12, 30)
    }

    fun getJalaliMonthDays(jy: Int, jm: Int): Int = when {
        jm in 1..6 -> 31
        jm in 7..11 -> 30
        jm == 12 -> if (isJalaliLeapYear(jy)) 30 else 29
        else -> 30
    }

    /** ۰ = شنبه ... ۶ = جمعه */
    fun getJalaliDayOfWeekSaturdayBased(jy: Int, jm: Int, jd: Int): Int {
        val (gy, gm, gd) = jalaliToGregorian(jy, jm, jd)
        val cal = Calendar.getInstance().apply {
            set(gy, gm - 1, gd, 12, 0, 0)
        }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> 0
            Calendar.SUNDAY -> 1
            Calendar.MONDAY -> 2
            Calendar.TUESDAY -> 3
            Calendar.WEDNESDAY -> 4
            Calendar.THURSDAY -> 5
            Calendar.FRIDAY -> 6
            else -> 0
        }
    }

    fun getJalaliMonthName(jm: Int): String = when (jm) {
        1 -> "فروردین"
        2 -> "اردیبهشت"
        3 -> "خرداد"
        4 -> "تیر"
        5 -> "مرداد"
        6 -> "شهریور"
        7 -> "مهر"
        8 -> "آبان"
        9 -> "آذر"
        10 -> "دی"
        11 -> "بهمن"
        12 -> "اسفند"
        else -> ""
    }

    fun getJalaliWeekdayName(satBasedIndex: Int): String = when (satBasedIndex) {
        0 -> "شنبه"
        1 -> "یکشنبه"
        2 -> "دوشنبه"
        3 -> "سه‌شنبه"
        4 -> "چهارشنبه"
        5 -> "پنجشنبه"
        6 -> "جمعه"
        else -> ""
    }

    fun getCurrentJalaliDateTime(): String {
        val dateStr = getCurrentJalaliDate()
        val timeStr = shortTimeFormatter.get()?.format(Date()) ?: "00:00"
        return "$dateStr - ${toFarsiDigits(timeStr)}"
    }

    fun generateOrderTrackingCode(
        sequence: Int,
        year: Int = getCurrentJalaliYear(),
        prefix: String = "ZM",
        includeYear: Boolean = true
    ): String {
        val cleanPrefix = prefix.trim().ifBlank { "ZM" }.uppercase(Locale.US)
        return if (includeYear) "$cleanPrefix-$year-$sequence" else "$cleanPrefix-$sequence"
    }

    fun generateCarpetTagCode(orderSequence: Int, itemIndexOneBased: Int): String {
        val padded = itemIndexOneBased.toString().padStart(2, '0')
        return "ST-$orderSequence-$padded"
    }

    fun extractOrderSequence(trackingCode: String): Int {
        val matches = Regex("\\d+").findAll(toEnglishDigits(trackingCode)).toList()
        return matches.lastOrNull()?.value?.toIntOrNull() ?: 0
    }

    fun getNextOrderSequence(existingSequences: List<Int>, startNumber: Int = 1001): Int {
        val validMax = existingSequences.filter { it > 0 }.maxOrNull() ?: 0
        return if (validMax >= startNumber) validMax + 1 else startNumber
    }

    fun getNextCustomerCode(existingCodes: List<String>, prefix: String = "ZM", startNumber: Int = 800): String {
        val cleanPrefix = prefix.trim().ifBlank { "ZM" }.uppercase(Locale.US)
        val maxNum = existingCodes.mapNotNull { code ->
            Regex("\\d+").findAll(toEnglishDigits(code)).lastOrNull()?.value?.toIntOrNull()
        }.maxOrNull() ?: 0
        val nextNum = if (maxNum >= startNumber) maxNum + 1 else startNumber
        return "$cleanPrefix-$nextNum"
    }
}
