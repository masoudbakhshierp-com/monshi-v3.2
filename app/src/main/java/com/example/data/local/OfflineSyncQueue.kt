package com.example.data.local

import android.content.Context
import com.example.data.remote.SecurePrefsHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class OfflineSyncOpType(val wireValue: String, val persianLabel: String) {
    CREATE_ORDER("create_order", "ثبت سفارش جدید"),
    UPDATE_ORDER("update_order", "بروزرسانی سفارش"),
    DELETE_ORDER("delete_order", "حذف سفارش"),
    SEND_CHAT_MESSAGE("send_chat_message", "ارسال پیام چت"),
    CREATE_SETTLEMENT("create_settlement", "ثبت سند تسویه"),
    UPDATE_SETTLEMENT("update_settlement", "تغییر وضعیت تسویه"),
    DELETE_SETTLEMENT("delete_settlement", "حذف سند تسویه");

    companion object {
        fun fromWire(raw: String?): OfflineSyncOpType? =
            entries.firstOrNull { it.wireValue == raw }
    }
}

data class OfflineSyncItem(
    val id: String = "sync_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
    val opType: OfflineSyncOpType,
    val title: String,
    val subtitle: String,
    val targetOrderId: String = "",
    val trackingCode: String = "",
    val payloadJson: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val retryCount: Int = 0,
    val lastError: String? = null
)

/**
 * صف ماندگار عملیات آفلاین (FIFO)؛ در نبود اینترنت یا حالت آفلاین دستی تغییرات را ذخیره می‌کند
 * تا با اولین اتصال به اینترنت به‌صورت خودکار و ترتیبی با سرور همگام‌سازی شوند.
 */
object OfflineSyncQueue {

    private const val PREFS_NAME = "zm_offline_sync_queue_v1"
    private const val KEY_QUEUE_JSON = "pending_sync_items_v1"

    private val lock = Any()

    private fun prefs(context: Context): SecurePrefsHelper =
        SecurePrefsHelper(context.applicationContext, PREFS_NAME)

    fun getAll(context: Context): List<OfflineSyncItem> {
        synchronized(lock) {
            return readAllLocked(context)
        }
    }

    fun enqueue(context: Context, item: OfflineSyncItem): List<OfflineSyncItem> {
        synchronized(lock) {
            val current = readAllLocked(context).toMutableList()
            // اگر سفارش در همین صف آفلاین ایجاد شده و هنوز به سرور نرفته و اکنون حذف می‌شود،
            // عملیات ایجاد و ویرایش‌های میانی آن لغو می‌شوند تا درخواست اضافه به سرور نرود.
            if (item.opType == OfflineSyncOpType.DELETE_ORDER && item.targetOrderId.isNotBlank()) {
                val hasPendingCreate = current.any {
                    it.opType == OfflineSyncOpType.CREATE_ORDER && it.targetOrderId == item.targetOrderId
                }
                if (hasPendingCreate) {
                    current.removeAll { it.targetOrderId == item.targetOrderId }
                    writeAllLocked(context, current)
                    return current
                }
            }
            current.add(item)
            writeAllLocked(context, current)
            return current
        }
    }

    fun removeById(context: Context, queueItemId: String): List<OfflineSyncItem> {
        synchronized(lock) {
            val updated = readAllLocked(context).filterNot { it.id == queueItemId }
            writeAllLocked(context, updated)
            return updated
        }
    }

    fun markAttemptFailed(context: Context, queueItemId: String, errorMessage: String?): List<OfflineSyncItem> {
        synchronized(lock) {
            val updated = readAllLocked(context).map { item ->
                if (item.id == queueItemId) {
                    item.copy(
                        retryCount = item.retryCount + 1,
                        lastError = errorMessage?.take(180)
                    )
                } else {
                    item
                }
            }
            writeAllLocked(context, updated)
            return updated
        }
    }

    /**
     * پس از ثبت موفق یک سفارش آفلاین در سرور و دریافت شناسه/کد رهگیری واقعی،
     * عملیات‌های بعدی صف که به شناسه موقت اشاره داشتند به شناسه واقعی منتقل می‌شوند.
     */
    fun remapPendingOrderReference(
        context: Context,
        oldOrderId: String,
        newOrderId: String,
        newTrackingCode: String
    ): List<OfflineSyncItem> {
        if (oldOrderId.isBlank() || newOrderId.isBlank()) return getAll(context)
        synchronized(lock) {
            val updated = readAllLocked(context).map { item ->
                if (item.targetOrderId == oldOrderId && item.opType != OfflineSyncOpType.CREATE_ORDER) {
                    item.copy(
                        targetOrderId = newOrderId,
                        trackingCode = newTrackingCode.ifBlank { item.trackingCode }
                    )
                } else {
                    item
                }
            }
            writeAllLocked(context, updated)
            return updated
        }
    }

    fun clearAll(context: Context): List<OfflineSyncItem> {
        synchronized(lock) {
            prefs(context).clearAll()
            return emptyList()
        }
    }

    private fun readAllLocked(context: Context): List<OfflineSyncItem> {
        val raw = prefs(context).getSensitiveString(KEY_QUEUE_JSON, "")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val opType = OfflineSyncOpType.fromWire(obj.optString("op_type")) ?: continue
                    add(
                        OfflineSyncItem(
                            id = obj.optString("id"),
                            opType = opType,
                            title = obj.optString("title"),
                            subtitle = obj.optString("subtitle"),
                            targetOrderId = obj.optString("target_order_id"),
                            trackingCode = obj.optString("tracking_code"),
                            payloadJson = obj.optString("payload_json"),
                            createdAtMs = obj.optLong("created_at_ms", 0L),
                            retryCount = obj.optInt("retry_count", 0),
                            lastError = obj.optString("last_error").takeIf { it.isNotBlank() && it != "null" }
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun writeAllLocked(context: Context, items: List<OfflineSyncItem>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("op_type", item.opType.wireValue)
                    put("title", item.title)
                    put("subtitle", item.subtitle)
                    put("target_order_id", item.targetOrderId)
                    put("tracking_code", item.trackingCode)
                    put("payload_json", item.payloadJson)
                    put("created_at_ms", item.createdAtMs)
                    put("retry_count", item.retryCount)
                    if (!item.lastError.isNullOrBlank()) {
                        put("last_error", item.lastError)
                    }
                }
            )
        }
        prefs(context).putSensitiveString(KEY_QUEUE_JSON, arr.toString())
    }
}
