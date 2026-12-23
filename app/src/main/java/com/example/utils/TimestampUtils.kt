package com.example.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * ابزار تجزیه استاندارد ISO-8601 با پشتیبانی کامل از کسری‌های میکروثانیه/نانوثانیه Postgres
 * (مانند `2026-11-17T07:10:00.123456+00:00`) بدون خطای تبدیل میلی‌ثانیه در SimpleDateFormat.
 */
object TimestampUtils {

    private val ISO_FRACTION_REGEX = Regex(
        """^(\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2})(?:\.(\d+))?(Z|[+-]\d{2}:?\d{2})?$"""
    )

    fun parseIsoTimestampMs(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        val clean = iso.trim()
        val match = ISO_FRACTION_REGEX.matchEntire(clean)
        val normalized = if (match != null) {
            val base = match.groupValues[1].replace(' ', 'T')
            val fracRaw = match.groupValues[2]
            val tzRaw = match.groupValues[3]
            val millis = if (fracRaw.isEmpty()) {
                "000"
            } else {
                fracRaw.take(3).padEnd(3, '0')
            }
            val tz = when {
                tzRaw.isEmpty() || tzRaw == "Z" -> "+00:00"
                tzRaw.length == 5 && (tzRaw.startsWith("+") || tzRaw.startsWith("-")) ->
                    "${tzRaw.substring(0, 3)}:${tzRaw.substring(3, 5)}"
                else -> tzRaw
            }
            "$base.$millis$tz"
        } else {
            clean
        }

        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val date = sdf.parse(normalized)
                if (date != null) return date.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    fun formatIsoTimeHm(iso: String?): String {
        val ms = parseIsoTimestampMs(iso)
        if (ms <= 0L) return ""
        val sdf = SimpleDateFormat("HH:mm", Locale.US)
        return sdf.format(Date(ms))
    }

    fun nowIsoUtc(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
