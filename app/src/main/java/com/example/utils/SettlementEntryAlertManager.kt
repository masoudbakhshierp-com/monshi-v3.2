package com.example.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.Order
import com.example.data.model.SettlementStatus
import com.example.data.model.WashStage

data class SettlementAlertEvaluation(
    val newPendingSettlements: List<DriverOfficeSettlement> = emptyList(),
    val newUnsettledOrders: List<Order> = emptyList()
) {
    val totalCount: Int
        get() = newPendingSettlements.size + newUnsettledOrders.size

    val isEmpty: Boolean
        get() = totalCount == 0
}

/**
 * تشخیص ورود آیتم جدید (درخواست تسویه یا سفارش تحویلی منتظر تسویه) به منوی تسویه
 * و ارسال اعلان سیستمی + پخش صدای هشدار برای منشی.
 */
object SettlementEntryAlertManager {

    private const val PREFS_NAME = "zm_settlement_entry_alerts"
    private const val KEY_ENABLED = "settlement_entry_alert_enabled"
    private const val KEY_SETTLEMENTS_BASELINE_INIT = "settlements_baseline_initialized"
    private const val KEY_ORDERS_BASELINE_INIT = "settlement_orders_baseline_initialized"
    private const val KEY_KNOWN_SETTLEMENT_IDS = "known_settlement_entry_ids"
    private const val KEY_KNOWN_ORDER_IDS = "known_settlement_order_ids"
    private const val KEY_REFERRED_SETTLEMENT_IDS = "referred_to_manager_settlement_ids"
    private const val MAX_TRACKED_IDS = 600

    const val CHANNEL_ID = "zm_settlement_entry_alerts_v1"
    const val NOTIFICATION_ID = 42060
    private const val PENDING_INTENT_REQUEST_CODE = 42061
    const val ACTION_OPEN_SETTLEMENT_MENU = "com.example.ACTION_OPEN_SETTLEMENT_MENU"

    fun isAlertEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, true)
    }

    fun setAlertEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    @Synchronized
    fun getReferredSettlementIds(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_REFERRED_SETTLEMENT_IDS, emptySet())
            ?.toSet()
            ?: emptySet()
    }

    @Synchronized
    fun markSettlementReferredToManager(context: Context, settlementId: String): Set<String> {
        val cleanId = settlementId.trim()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_REFERRED_SETTLEMENT_IDS, emptySet())
            ?.toMutableSet()
            ?: mutableSetOf()
        if (cleanId.isNotBlank()) {
            current.add(cleanId)
        }
        val trimmed = if (current.size > MAX_TRACKED_IDS) {
            current.toList().takeLast(MAX_TRACKED_IDS).toSet()
        } else {
            current.toSet()
        }
        prefs.edit()
            .putStringSet(KEY_REFERRED_SETTLEMENT_IDS, trimmed)
            .apply()
        return trimmed
    }

    fun isPendingSettlementEntry(settlement: DriverOfficeSettlement): Boolean {
        return settlement.status == SettlementStatus.PENDING_APPROVAL
    }

    fun isUnsettledOrderEntry(order: Order): Boolean {
        return (order.stage == WashStage.DELIVERED || order.stage == WashStage.OFFICE_SETTLED) && !order.officeSettled
    }

    /**
     * بررسی درخواست‌های تسویه و سفارش‌های تحویلی منتظر تسویه برای تشخیص ورود آیتم جدید به منوی تسویه.
     * در اولین همگام‌سازی پس از ورود به حساب، موارد فعلی به‌عنوان مبنا ثبت می‌شوند تا اعلان تکراری ایجاد نشود.
     */
    @Synchronized
    fun evaluateNewlyEnteredItems(
        context: Context,
        settlements: List<DriverOfficeSettlement>?,
        orders: List<Order>?
    ): SettlementAlertEvaluation {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        var dirty = false

        val newPendingSettlements: List<DriverOfficeSettlement> = if (settlements != null) {
            val pending = settlements.filter { isPendingSettlementEntry(it) }
            val nonPendingIds = settlements.asSequence()
                .filter { !isPendingSettlementEntry(it) }
                .map { it.id }
                .toSet()
            val initialized = prefs.getBoolean(KEY_SETTLEMENTS_BASELINE_INIT, false)
            if (!initialized) {
                val initialIds = pending.map { it.id }.takeLast(MAX_TRACKED_IDS).toSet()
                editor.putBoolean(KEY_SETTLEMENTS_BASELINE_INIT, true)
                editor.putStringSet(KEY_KNOWN_SETTLEMENT_IDS, initialIds)
                dirty = true
                emptyList()
            } else {
                val knownIds = prefs.getStringSet(KEY_KNOWN_SETTLEMENT_IDS, emptySet())
                    ?.toMutableSet()
                    ?: mutableSetOf()
                val referredIds = prefs.getStringSet(KEY_REFERRED_SETTLEMENT_IDS, emptySet()) ?: emptySet()
                if (nonPendingIds.isNotEmpty()) {
                    knownIds.removeAll(nonPendingIds)
                }
                val newlyEntered = pending.filter { it.id !in knownIds && it.id !in referredIds }
                for (s in pending) {
                    knownIds.add(s.id)
                }
                val trimmedIds = if (knownIds.size > MAX_TRACKED_IDS) {
                    val activePendingIds = pending.map { it.id }.toSet()
                    val prioritized = knownIds.filter { it in activePendingIds }.toMutableSet()
                    if (prioritized.size > MAX_TRACKED_IDS) prioritized.take(MAX_TRACKED_IDS).toSet() else prioritized
                } else {
                    knownIds
                }
                editor.putStringSet(KEY_KNOWN_SETTLEMENT_IDS, trimmedIds)
                dirty = true
                newlyEntered
            }
        } else {
            emptyList()
        }

        val rawNewUnsettledOrders: List<Order> = if (orders != null) {
            val unsettled = orders.filter { isUnsettledOrderEntry(it) }
            val preDeliveryIds = orders.asSequence()
                .filter { it.stage != WashStage.DELIVERED && it.stage != WashStage.OFFICE_SETTLED }
                .map { it.id }
                .toSet()
            val initialized = prefs.getBoolean(KEY_ORDERS_BASELINE_INIT, false)
            if (!initialized) {
                val initialIds = unsettled.map { it.id }.takeLast(MAX_TRACKED_IDS).toSet()
                editor.putBoolean(KEY_ORDERS_BASELINE_INIT, true)
                editor.putStringSet(KEY_KNOWN_ORDER_IDS, initialIds)
                dirty = true
                emptyList()
            } else {
                val knownIds = prefs.getStringSet(KEY_KNOWN_ORDER_IDS, emptySet())
                    ?.toMutableSet()
                    ?: mutableSetOf()
                if (preDeliveryIds.isNotEmpty()) {
                    knownIds.removeAll(preDeliveryIds)
                }
                val newlyEntered = unsettled.filter { it.id !in knownIds }
                for (o in unsettled) {
                    knownIds.add(o.id)
                }
                val trimmedIds = if (knownIds.size > MAX_TRACKED_IDS) {
                    val currentIds = orders.map { it.id }.toSet()
                    val prioritized = knownIds.filter { it in currentIds }.toMutableSet()
                    if (prioritized.size > MAX_TRACKED_IDS) prioritized.take(MAX_TRACKED_IDS).toSet() else prioritized
                } else {
                    knownIds
                }
                editor.putStringSet(KEY_KNOWN_ORDER_IDS, trimmedIds)
                dirty = true
                newlyEntered
            }
        } else {
            emptyList()
        }

        if (dirty) {
            editor.apply()
        }

        val filteredNewOrders = if (newPendingSettlements.isNotEmpty() && rawNewUnsettledOrders.isNotEmpty()) {
            val coveredOrderIds = newPendingSettlements
                .flatMap { s -> FinancialSettlementUtils.matchSettlementOrders(s, rawNewUnsettledOrders) }
                .map { it.id }
                .toSet()
            rawNewUnsettledOrders.filterNot { it.id in coveredOrderIds }
        } else {
            rawNewUnsettledOrders
        }

        return SettlementAlertEvaluation(
            newPendingSettlements = newPendingSettlements,
            newUnsettledOrders = filteredNewOrders
        )
    }

    @Synchronized
    fun resetOnSignOut(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SETTLEMENTS_BASELINE_INIT)
            .remove(KEY_ORDERS_BASELINE_INIT)
            .remove(KEY_KNOWN_SETTLEMENT_IDS)
            .remove(KEY_KNOWN_ORDER_IDS)
            .remove(KEY_REFERRED_SETTLEMENT_IDS)
            .apply()
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return

        val soundUri = runCatching {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }.getOrNull()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            CHANNEL_ID,
            "اعلان ورود آیتم به منوی تسویه",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "هشدار و صدای اعلان هنگام ورود درخواست تسویه یا سفارش منتظر تسویه به منوی تسویه"
            if (soundUri != null) {
                setSound(soundUri, audioAttrs)
            }
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 280L, 140L, 360L)
            enableLights(true)
            lightColor = 0xFFF97316.toInt()
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    fun cancelNotification(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIFICATION_ID)
    }

    fun notifyAndPlaySound(
        context: Context,
        evaluation: SettlementAlertEvaluation,
        workshopName: String = "منشی هوشمند"
    ) {
        if (evaluation.isEmpty || !isAlertEnabled(context)) return

        postNotification(context, evaluation, workshopName)
        WashingEntryAlertManager.playAlertSoundAndVibrate(context)
    }

    fun postNotification(
        context: Context,
        evaluation: SettlementAlertEvaluation,
        workshopName: String = "منشی هوشمند"
    ) {
        if (evaluation.isEmpty) return
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val settlements = evaluation.newPendingSettlements
        val orders = evaluation.newUnsettledOrders
        val total = evaluation.totalCount

        val title = when {
            settlements.isNotEmpty() && orders.isEmpty() -> {
                if (settlements.size == 1) "درخواست تسویه جدید در منوی تسویه"
                else "${FarsiUtils.toFarsiDigits(settlements.size.toString())} درخواست تسویه جدید در منوی تسویه"
            }
            settlements.isEmpty() && orders.isNotEmpty() -> {
                if (orders.size == 1) "آیتم جدید وارد منوی تسویه شد"
                else "${FarsiUtils.toFarsiDigits(orders.size.toString())} سفارش جدید وارد منوی تسویه شد"
            }
            else -> "${FarsiUtils.toFarsiDigits(total.toString())} آیتم جدید وارد منوی تسویه شد"
        }

        val summaryText = when {
            settlements.size == 1 && orders.isEmpty() -> {
                val first = settlements.first()
                "${first.driverName} • ${FarsiUtils.toFarsiDigits(first.ordersCount.toString())} فاکتور • ${FarsiUtils.formatPrice(first.totalAmount)}"
            }
            settlements.isEmpty() && orders.size == 1 -> {
                val first = orders.first()
                val collectible = FinancialSettlementUtils.collectibleAmount(first)
                "${first.customerName} (${first.trackingCode}) • قابل تسویه: ${FarsiUtils.formatPrice(collectible)}"
            }
            settlements.isNotEmpty() && orders.isEmpty() -> {
                val first = settlements.first()
                "${first.driverName} (${FarsiUtils.formatPrice(first.totalAmount)}) و ${FarsiUtils.toFarsiDigits((settlements.size - 1).toString())} درخواست دیگر"
            }
            settlements.isEmpty() && orders.isNotEmpty() -> {
                val first = orders.first()
                "${first.customerName} (${first.trackingCode}) و ${FarsiUtils.toFarsiDigits((orders.size - 1).toString())} سفارش دیگر"
            }
            else -> {
                "${FarsiUtils.toFarsiDigits(settlements.size.toString())} درخواست تسویه و ${FarsiUtils.toFarsiDigits(orders.size.toString())} سفارش منتظر تسویه"
            }
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_SETTLEMENT_MENU
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            PENDING_INTENT_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = runCatching {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }.getOrNull()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_smart_receptionist_app)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setSubText(workshopName.ifBlank { "منشی هوشمند" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setColor(0xFFF97316.toInt())
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            .setContentIntent(contentPendingIntent)

        if (soundUri != null) {
            builder.setSound(soundUri)
        }

        if (total == 1 && settlements.size == 1) {
            val s = settlements.first()
            val details = buildString {
                append("سفیر: ${s.driverName}")
                append("\nشناسه تسویه: ${s.id}")
                append("\nتعداد فاکتور: ${FarsiUtils.toFarsiDigits(s.ordersCount.toString())} مورد")
                append("\nمبلغ کل: ${FarsiUtils.formatPrice(s.totalAmount)}")
            }
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(details))
        } else if (total == 1 && orders.size == 1) {
            val o = orders.first()
            val details = buildString {
                append("مشتری: ${o.customerName}")
                append("\nکد سفارش: ${o.trackingCode}")
                append("\nوضعیت: منتظر تسویه با صندوق")
                append("\nمبلغ قابل تسویه: ${FarsiUtils.formatPrice(FinancialSettlementUtils.collectibleAmount(o))}")
            }
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(details))
        } else {
            val inbox = NotificationCompat.InboxStyle().setBigContentTitle(title)
            val lines = buildList {
                settlements.forEach { s ->
                    add("درخواست تسویه: ${s.driverName} (${FarsiUtils.formatPrice(s.totalAmount)})")
                }
                orders.forEach { o ->
                    add("منتظر تسویه: ${o.trackingCode} • ${o.customerName}")
                }
            }
            lines.take(5).forEach { inbox.addLine(it) }
            if (lines.size > 5) {
                inbox.setSummaryText("+ ${FarsiUtils.toFarsiDigits((lines.size - 5).toString())} مورد دیگر")
            }
            builder.setStyle(inbox)
        }

        try {
            nm.notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS ممکن است در اندروید ۱۳+ هنوز تأیید نشده باشد؛ صدا و بنر داخل برنامه همچنان فعال می‌شوند.
        }
    }
}
