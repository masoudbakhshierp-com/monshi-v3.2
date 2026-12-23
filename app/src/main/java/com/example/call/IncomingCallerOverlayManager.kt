package com.example.call

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.local.OfflineDataCache
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.Order
import com.example.utils.FarsiUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

enum class CallerMatchKind {
    REGISTERED_CUSTOMER,
    WORKSHOP_DRIVER,
    NEW_CALLER
}

data class CallerOrderPrefill(
    val phone: String = "",
    val name: String = "",
    val address: String = "",
    val subscriptionCode: String = "",
    val lat: Double? = null,
    val lng: Double? = null
)

data class CallerOverlayPayload(
    val phone: String,
    val displayName: String,
    val matchKind: CallerMatchKind,
    val subscriptionCode: String = "",
    val address: String = "",
    val ordersCount: Int = 0,
    val latestOrderSummary: String = "",
    val driverPlateOrNote: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val isAnswered: Boolean = false,
    val isPreview: Boolean = false,
    val latestOrderTrackingCode: String = "",
    val latestOrderStageLabel: String = "",
    val latestOrderRemainingAmount: Long = 0L,
    val totalUnsettledAmount: Long = 0L,
    val customerNotes: String = ""
)

data class IncomingOverlayDecision(
    val shouldShow: Boolean,
    val payload: CallerOverlayPayload? = null,
    val suppressedReason: String = ""
)

object IncomingCallerOverlayManager {

    private const val PREFS_NAME = "zm_caller_overlay_prefs"
    private const val KEY_OVERLAY_ENABLED = "caller_overlay_enabled"
    private const val KEY_SHOW_UNKNOWN_CALLERS = "caller_overlay_show_unknown"
    private const val KEY_POS_X = "caller_overlay_pos_x"
    private const val KEY_POS_Y = "caller_overlay_pos_y"
    private const val KEY_HAS_POS = "caller_overlay_has_pos"

    const val ACTION_NEW_ORDER_FOR_CALLER = "com.example.ACTION_NEW_ORDER_FOR_CALLER"
    const val ACTION_VIEW_CUSTOMER_ORDERS = "com.example.ACTION_VIEW_CUSTOMER_ORDERS"
    const val EXTRA_CALLER_PHONE = "extra_caller_phone"
    const val EXTRA_CALLER_NAME = "extra_caller_name"
    const val EXTRA_CALLER_ADDRESS = "extra_caller_address"
    const val EXTRA_CALLER_SUBSCRIPTION = "extra_caller_subscription"
    const val EXTRA_CALLER_LAT = "extra_caller_lat"
    const val EXTRA_CALLER_LNG = "extra_caller_lng"

    private val lookupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isOverlayEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_OVERLAY_ENABLED, true)
    }

    fun setOverlayEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_OVERLAY_ENABLED, enabled)
            .apply()
        if (!enabled) {
            dismissOverlay(context)
        }
    }

    fun isShowForUnknownCallersEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_UNKNOWN_CALLERS, true)
    }

    fun setShowForUnknownCallersEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_UNKNOWN_CALLERS, enabled)
            .apply()
    }

    fun saveOverlayPosition(context: Context, x: Int, y: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_POS_X, x)
            .putInt(KEY_POS_Y, y)
            .putBoolean(KEY_HAS_POS, true)
            .apply()
    }

    fun getSavedOverlayPosition(context: Context): Pair<Int, Int>? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_HAS_POS, false)) return null
        return prefs.getInt(KEY_POS_X, 0) to prefs.getInt(KEY_POS_Y, 0)
    }

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        } else {
            true
        }
    }

    fun openOverlayPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val pkgIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(pkgIntent)
        }.onFailure {
            runCatching { context.startActivity(fallbackIntent) }
        }
    }

    fun resolveCallerPayload(
        context: Context,
        rawPhone: String,
        customersOverride: List<Customer>? = null,
        ordersOverride: List<Order>? = null,
        driversOverride: List<Driver>? = null,
        isPreview: Boolean = false
    ): CallerOverlayPayload? {
        val normPhone = CustomerCallCache.normalizePhone(rawPhone).ifBlank { rawPhone.trim() }
        if (normPhone.isBlank()) return null

        val cachedCustomer = CustomerCallCache.findCustomerByPhone(
            context = context,
            rawPhone = normPhone,
            inMemoryCustomers = customersOverride.orEmpty()
        )

        val needOrdersFallback = ordersOverride == null && (
            cachedCustomer == null ||
                (cachedCustomer.ordersCount > 0 && cachedCustomer.latestOrderSummary.isBlank())
            )
        val snapshot = if (ordersOverride == null && needOrdersFallback) {
            OfflineDataCache.loadSnapshot(context)
        } else {
            null
        }
        val effectiveCachedCustomer = cachedCustomer ?: snapshot?.customers?.let { custs ->
            CustomerCallCache.findCustomerByPhone(context, normPhone, custs)
        }
        val orders = ordersOverride ?: snapshot?.orders.orEmpty()

        val matchedOrders = orders
            .filter { CustomerCallCache.phonesMatch(it.customerPhone, normPhone) }
            .sortedByDescending { it.createdAt }

        val latestOrder = matchedOrders.firstOrNull()
        val computedLatestSummary = latestOrder?.let(CustomerCallCache::buildLatestOrderSummary)
            ?: effectiveCachedCustomer?.latestOrderSummary.orEmpty()
        val computedTracking = latestOrder?.trackingCode?.ifBlank { "" }
            ?: effectiveCachedCustomer?.latestOrderTrackingCode.orEmpty()
        val computedStage = latestOrder?.stage?.persianLabel
            ?: effectiveCachedCustomer?.latestOrderStageLabel.orEmpty()
        val computedLatestRemaining = when {
            latestOrder != null -> if (!latestOrder.officeSettled && latestOrder.remainingAmount > 0L) latestOrder.remainingAmount else 0L
            else -> effectiveCachedCustomer?.latestOrderRemainingAmount ?: 0L
        }
        val computedTotalUnsettled = when {
            matchedOrders.isNotEmpty() -> matchedOrders
                .filter { !it.officeSettled && it.remainingAmount > 0L }
                .sumOf { it.remainingAmount }
            else -> effectiveCachedCustomer?.totalUnsettledAmount ?: 0L
        }

        if (effectiveCachedCustomer != null) {
            val effectiveAddress = effectiveCachedCustomer.address.ifBlank { latestOrder?.customerAddress.orEmpty() }
            val effectiveCount = maxOf(effectiveCachedCustomer.ordersCount, matchedOrders.size)
            val effectiveNotes = effectiveCachedCustomer.notes.ifBlank { latestOrder?.notes.orEmpty().trim() }
            return CallerOverlayPayload(
                phone = normPhone,
                displayName = effectiveCachedCustomer.name.ifBlank { "مشتری ثبت‌شده" },
                matchKind = CallerMatchKind.REGISTERED_CUSTOMER,
                subscriptionCode = effectiveCachedCustomer.subscriptionCode.ifBlank { latestOrder?.subscriptionCode.orEmpty() },
                address = effectiveAddress,
                ordersCount = effectiveCount,
                latestOrderSummary = computedLatestSummary,
                lat = effectiveCachedCustomer.lat ?: latestOrder?.lat,
                lng = effectiveCachedCustomer.lng ?: latestOrder?.lng,
                isPreview = isPreview,
                latestOrderTrackingCode = computedTracking,
                latestOrderStageLabel = computedStage,
                latestOrderRemainingAmount = computedLatestRemaining,
                totalUnsettledAmount = computedTotalUnsettled,
                customerNotes = effectiveNotes
            )
        }

        if (latestOrder != null && latestOrder.customerName.isNotBlank()) {
            return CallerOverlayPayload(
                phone = normPhone,
                displayName = latestOrder.customerName.trim(),
                matchKind = CallerMatchKind.REGISTERED_CUSTOMER,
                subscriptionCode = latestOrder.subscriptionCode,
                address = latestOrder.customerAddress,
                ordersCount = matchedOrders.size,
                latestOrderSummary = computedLatestSummary,
                lat = latestOrder.lat,
                lng = latestOrder.lng,
                isPreview = isPreview,
                latestOrderTrackingCode = computedTracking,
                latestOrderStageLabel = computedStage,
                latestOrderRemainingAmount = computedLatestRemaining,
                totalUnsettledAmount = computedTotalUnsettled,
                customerNotes = latestOrder.notes.trim()
            )
        }

        val drivers = driversOverride
            ?: CustomerCallCache.getCachedDrivers(context).takeIf { it.isNotEmpty() }
            ?: OfflineDataCache.loadDrivers(context)
        val matchedDriver = drivers.firstOrNull { CustomerCallCache.phonesMatch(it.phone, normPhone) }
        val isCachedDriver = matchedDriver != null || CustomerCallCache.isDriverPhone(context, normPhone)
        if (isCachedDriver) {
            val driverName = matchedDriver?.name?.takeIf { it.isNotBlank() } ?: "سفیر / راننده کارگاه"
            val plateInfo = buildString {
                val model = matchedDriver?.vehicleModel?.trim().orEmpty()
                val plate = matchedDriver?.vehiclePlate?.trim().orEmpty()
                if (model.isNotBlank()) append(model)
                if (plate.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append("پلاک: $plate")
                }
            }
            return CallerOverlayPayload(
                phone = normPhone,
                displayName = driverName,
                matchKind = CallerMatchKind.WORKSHOP_DRIVER,
                driverPlateOrNote = plateInfo,
                isPreview = isPreview
            )
        }

        return CallerOverlayPayload(
            phone = normPhone,
            displayName = "مشتری جدید",
            matchKind = CallerMatchKind.NEW_CALLER,
            isPreview = isPreview
        )
    }

    fun evaluateIncomingCallOverlay(
        context: Context,
        rawPhone: String?,
        customersOverride: List<Customer>? = null,
        ordersOverride: List<Order>? = null,
        driversOverride: List<Driver>? = null,
        isDeviceContactOverride: Boolean? = null
    ): IncomingOverlayDecision {
        val appContext = context.applicationContext
        if (!isOverlayEnabled(appContext)) {
            return IncomingOverlayDecision(shouldShow = false, suppressedReason = "disabled")
        }
        val cleanPhone = rawPhone?.trim().orEmpty()
        if (cleanPhone.isBlank()) {
            return IncomingOverlayDecision(shouldShow = false, suppressedReason = "blank_phone")
        }
        val isSavedInContacts = isDeviceContactOverride
            ?: CallerLookupHelper.isPhoneInDeviceContacts(appContext, cleanPhone)
        if (isSavedInContacts) {
            return IncomingOverlayDecision(shouldShow = false, suppressedReason = "device_contact")
        }
        val payload = resolveCallerPayload(
            context = appContext,
            rawPhone = cleanPhone,
            customersOverride = customersOverride,
            ordersOverride = ordersOverride,
            driversOverride = driversOverride
        ) ?: return IncomingOverlayDecision(shouldShow = false, suppressedReason = "unresolvable")

        return when (payload.matchKind) {
            CallerMatchKind.REGISTERED_CUSTOMER -> {
                IncomingOverlayDecision(shouldShow = true, payload = payload)
            }
            CallerMatchKind.NEW_CALLER -> {
                if (isShowForUnknownCallersEnabled(appContext)) {
                    IncomingOverlayDecision(shouldShow = true, payload = payload)
                } else {
                    IncomingOverlayDecision(shouldShow = false, suppressedReason = "unknown_disabled")
                }
            }
            CallerMatchKind.WORKSHOP_DRIVER -> {
                IncomingOverlayDecision(shouldShow = false, suppressedReason = "workshop_driver")
            }
        }
    }

    fun onIncomingCallRinging(
        context: Context,
        rawPhone: String?,
        onDispatched: (() -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val cleanPhone = rawPhone?.trim().orEmpty()
        if (cleanPhone.isNotBlank()) {
            CustomerCallCache.saveLatestIncomingPhone(appContext, cleanPhone)
        }
        if (!isOverlayEnabled(appContext) || !canDrawOverlays(appContext)) {
            onDispatched?.invoke()
            return
        }
        if (cleanPhone.isBlank()) {
            onDispatched?.invoke()
            return
        }

        lookupScope.launch {
            try {
                val decision = evaluateIncomingCallOverlay(appContext, cleanPhone)
                val payload = decision.payload
                if (decision.shouldShow && payload != null) {
                    startOverlayService(appContext, IncomingCallerOverlayService.buildShowIntent(appContext, payload))
                }
            } finally {
                onDispatched?.invoke()
            }
        }
    }

    fun onIncomingCallAnswered(context: Context) {
        val appContext = context.applicationContext
        if (!isOverlayEnabled(appContext) || !canDrawOverlays(appContext)) return
        startOverlayService(appContext, IncomingCallerOverlayService.buildAnsweredIntent(appContext))
    }

    fun onCallEnded(context: Context) {
        dismissOverlay(context)
    }

    fun showPreviewOverlay(
        context: Context,
        sampleCustomer: Customer? = null
    ) {
        val appContext = context.applicationContext
        if (!canDrawOverlays(appContext)) return

        val payload = if (sampleCustomer != null) {
            resolveCallerPayload(
                context = appContext,
                rawPhone = sampleCustomer.phone,
                customersOverride = listOf(sampleCustomer),
                isPreview = true
            )
        } else {
            val cachedFirst = CustomerCallCache.getCachedCustomers(appContext).firstOrNull()
            if (cachedFirst != null) {
                resolveCallerPayload(appContext, cachedFirst.phone, isPreview = true)
            } else {
                null
            }
        } ?: CallerOverlayPayload(
            phone = "09123456789",
            displayName = "علی رضایی (نمونه)",
            matchKind = CallerMatchKind.REGISTERED_CUSTOMER,
            subscriptionCode = "IR-801",
            address = "مشهد، بلوار وکیل‌آباد، خیابان هفت‌تیر ۱۲، پلاک ۴۲",
            ordersCount = 3,
            latestOrderSummary = "آخرین سفارش: IR-1405-1002 (در سالن شست‌وشو • ۲ تخته)",
            isPreview = true,
            latestOrderTrackingCode = "IR-1405-1002",
            latestOrderStageLabel = "در سالن شست‌وشو",
            latestOrderRemainingAmount = 450_000L,
            totalUnsettledAmount = 450_000L
        )

        startOverlayService(appContext, IncomingCallerOverlayService.buildShowIntent(appContext, payload))
    }

    fun dismissOverlay(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            appContext.stopService(Intent(appContext, IncomingCallerOverlayService::class.java))
        }
    }

    private fun startOverlayService(context: Context, intent: Intent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }

    fun extractOrderPrefill(intent: Intent?): CallerOrderPrefill? {
        if (intent?.action != ACTION_NEW_ORDER_FOR_CALLER) return null
        val rawPhone = intent.getStringExtra(EXTRA_CALLER_PHONE)?.trim().orEmpty()
        val phone = CustomerCallCache.normalizePhone(rawPhone).ifBlank { rawPhone }
        val name = intent.getStringExtra(EXTRA_CALLER_NAME)?.trim().orEmpty()
        val address = intent.getStringExtra(EXTRA_CALLER_ADDRESS)?.trim().orEmpty()
        val sub = intent.getStringExtra(EXTRA_CALLER_SUBSCRIPTION)?.trim().orEmpty()
        val lat = if (intent.hasExtra(EXTRA_CALLER_LAT)) {
            intent.getDoubleExtra(EXTRA_CALLER_LAT, Double.NaN).takeIf { !it.isNaN() && it != 0.0 }
        } else null
        val lng = if (intent.hasExtra(EXTRA_CALLER_LNG)) {
            intent.getDoubleExtra(EXTRA_CALLER_LNG, Double.NaN).takeIf { !it.isNaN() && it != 0.0 }
        } else null

        if (phone.isBlank() && name.isBlank()) return null
        return CallerOrderPrefill(
            phone = phone,
            name = name,
            address = address,
            subscriptionCode = sub,
            lat = lat,
            lng = lng
        )
    }

    fun extractCustomerOrdersSearchPhone(intent: Intent?): String? {
        if (intent?.action != ACTION_VIEW_CUSTOMER_ORDERS) return null
        val raw = intent.getStringExtra(EXTRA_CALLER_PHONE)?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return CustomerCallCache.normalizePhone(raw).ifBlank { raw }
    }
}
