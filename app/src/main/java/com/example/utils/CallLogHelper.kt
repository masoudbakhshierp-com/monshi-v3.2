package com.example.utils

import android.content.Context
import android.provider.CallLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class IncomingCallType(val label: String) {
    INCOMING("تماس ورودی"),
    MISSED("بی‌پاسخ"),
    REJECTED("رد شده")
}

data class IncomingCallEntry(
    val id: String,
    val phoneNumber: String,
    val cachedName: String?,
    val timestampMs: Long,
    val formattedTime: String,
    val durationSeconds: Long,
    val callType: IncomingCallType
)

object CallLogHelper {

    suspend fun loadRecentIncomingCalls(
        context: Context,
        limit: Int = 80
    ): List<IncomingCallEntry> = withContext(Dispatchers.IO) {
        val results = mutableListOf<IncomingCallEntry>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.DATE,
            CallLog.Calls.TYPE,
            CallLog.Calls.DURATION
        )
        val selection = "${CallLog.Calls.TYPE} IN (?, ?, ?)"
        val selectionArgs = arrayOf(
            CallLog.Calls.INCOMING_TYPE.toString(),
            CallLog.Calls.MISSED_TYPE.toString(),
            CallLog.Calls.REJECTED_TYPE.toString()
        )
        val sortOrder = "${CallLog.Calls.DATE} DESC"

        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)

                while (cursor.moveToNext() && results.size < limit) {
                    val rawNumber = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                    val normalizedNumber = normalizeIranianPhone(rawNumber)
                    if (normalizedNumber.isBlank()) continue

                    val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else results.size.toString()
                    val cachedName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotBlank() } else null
                    val dateMs = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val rawType = if (typeIdx >= 0) cursor.getInt(typeIdx) else CallLog.Calls.INCOMING_TYPE
                    val duration = if (durIdx >= 0) cursor.getLong(durIdx) else 0L

                    val type = when (rawType) {
                        CallLog.Calls.MISSED_TYPE -> IncomingCallType.MISSED
                        CallLog.Calls.REJECTED_TYPE -> IncomingCallType.REJECTED
                        else -> IncomingCallType.INCOMING
                    }

                    results.add(
                        IncomingCallEntry(
                            id = "${id}_$dateMs",
                            phoneNumber = normalizedNumber,
                            cachedName = cachedName,
                            timestampMs = dateMs,
                            formattedTime = formatCallTimestamp(dateMs),
                            durationSeconds = duration,
                            callType = type
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        results
    }

    suspend fun loadLatestIncomingCall(context: Context): IncomingCallEntry? {
        return loadRecentIncomingCalls(context, limit = 1).firstOrNull()
    }

    fun normalizeIranianPhone(raw: String): String {
        val cleaned = FarsiUtils.toEnglishDigits(raw)
            .removePrefix("tel:")
            .replace(Regex("[\\s\\-()._]"), "")
            .trim()
        if (cleaned.isBlank()) return ""
        return when {
            cleaned.startsWith("+98") && cleaned.length >= 10 -> "0" + cleaned.removePrefix("+98")
            cleaned.startsWith("0098") && cleaned.length >= 11 -> "0" + cleaned.removePrefix("0098")
            cleaned.startsWith("98") && cleaned.length >= 10 && !cleaned.startsWith("0") -> "0" + cleaned.removePrefix("98")
            cleaned.length == 10 && cleaned.startsWith("9") -> "0$cleaned"
            else -> cleaned
        }
    }

    fun normalizeLivePhoneInput(raw: String): String {
        val eng = FarsiUtils.toEnglishDigits(raw)
        val compact = eng.replace(Regex("[\\s\\-()._]"), "")
        return when {
            compact.startsWith("+98") && compact.length >= 4 -> "0" + compact.removePrefix("+98")
            compact.startsWith("0098") && compact.length >= 5 -> "0" + compact.removePrefix("0098")
            compact.startsWith("989") && compact.length >= 12 -> "0" + compact.removePrefix("98")
            else -> eng
        }
    }

    private fun formatCallTimestamp(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val now = Calendar.getInstance()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).format(Date(timestampMs))

        val sameYear = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR)
        val sameDay = sameYear && cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
        if (sameDay) {
            return "امروز • ${FarsiUtils.toFarsiDigits(timeFmt)}"
        }

        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val isYesterday = cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) {
            return "دیروز • ${FarsiUtils.toFarsiDigits(timeFmt)}"
        }

        val (jy, jm, jd) = FarsiUtils.gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val dateStr = String.format(Locale.US, "%04d/%02d/%02d", jy, jm, jd)
        return FarsiUtils.toFarsiDigits("$dateStr • $timeFmt")
    }
}
