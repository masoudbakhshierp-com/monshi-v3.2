package com.example.call

import android.content.Context
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.Order
import com.example.data.remote.SecurePrefsHelper
import com.example.utils.FarsiUtils
import org.json.JSONArray
import org.json.JSONObject

data class CachedCustomerRecord(
    val id: String,
    val subscriptionCode: String,
    val name: String,
    val phone: String,
    val address: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val ordersCount: Int = 0,
    val latestOrderSummary: String = "",
    val latestOrderTrackingCode: String = "",
    val latestOrderStageLabel: String = "",
    val latestOrderRemainingAmount: Long = 0L,
    val totalUnsettledAmount: Long = 0L,
    val notes: String = ""
)

object CustomerCallCache {

    private const val PREFS_NAME = "zm_customer_call_cache"
    private const val KEY_CUSTOMERS_JSON = "cached_customers_v1"
    private const val KEY_DRIVER_PHONES_JSON = "cached_driver_phones_v1"
    private const val KEY_DRIVERS_FULL_JSON = "cached_drivers_full_v1"
    private const val KEY_WORKSHOP_NAME = "cached_workshop_name"
    private const val KEY_UPDATED_AT = "cached_updated_at"
    private const val KEY_LAST_INCOMING_PHONE = "cached_last_incoming_phone_v1"

    private fun securePrefs(context: Context): SecurePrefsHelper =
        SecurePrefsHelper(context.applicationContext, PREFS_NAME)

    fun normalizePhone(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmedRaw = FarsiUtils.toEnglishDigits(raw)
            .trim()
            .removePrefix("tel:")
            .trim()
        val stripped = trimmedRaw
            .replace(Regex("[\\s\\-()._+]"), "")
            .trim()
        if (stripped.isBlank()) return ""

        return when {
            stripped.startsWith("0098") && stripped.length >= 11 -> "0" + stripped.removePrefix("0098")
            trimmedRaw.startsWith("+98") && stripped.length >= 10 -> "0" + stripped.removePrefix("98")
            stripped.startsWith("98") && stripped.length >= 10 && !stripped.startsWith("0") -> "0" + stripped.removePrefix("98")
            stripped.length == 10 && stripped.startsWith("9") -> "0$stripped"
            else -> stripped
        }
    }

    private fun isIranianMobileDigits(digits: String): Boolean {
        return digits.length == 11 && digits.startsWith("09")
    }

    fun phoneMatchKey(raw: String?): String {
        val norm = normalizePhone(raw).filter { it.isDigit() }
        if (norm.isBlank()) return ""
        return if (norm.length >= 10) norm.takeLast(10) else norm
    }

    /**
     * تطبیق ایمن شماره تماس:
     * - شماره‌های موبایل (`09xxxxxxxxx`) فقط به‌صورت دقیق با ۱۱ رقم تطبیق داده می‌شوند (جلوگیری از تداخل با تلفن ثابت هم‌رقم).
     * - شماره‌های ثابت با پیش‌شماره (`021...`, `051...`) به‌صورت کامل یا با شماره محلی هم‌انتها (صرفاً برای ثابت، نه موبایل) تطبیق می‌یابند.
     */
    fun phonesMatch(a: String?, b: String?): Boolean {
        val normA = normalizePhone(a).filter { it.isDigit() }
        val normB = normalizePhone(b).filter { it.isDigit() }
        if (normA.isBlank() || normB.isBlank()) return false
        if (normA == normB) return true

        val mobileA = isIranianMobileDigits(normA)
        val mobileB = isIranianMobileDigits(normB)
        if (mobileA || mobileB) {
            return mobileA && mobileB && normA == normB
        }

        val keyA = phoneMatchKey(normA)
        val keyB = phoneMatchKey(normB)
        if (keyA.length >= 10 && keyB.length >= 10 && keyA == keyB) return true

        // پشتیبانی از شماره ثابت ۷ یا ۸ رقمی بدون پیش‌شماره در برابر شماره ثابت کامل با پیش‌شماره
        if (normA.length in 7..8 && normB.length >= 10 && !normB.startsWith("09") && normB.endsWith(normA)) {
            return true
        }
        if (normB.length in 7..8 && normA.length >= 10 && !normA.startsWith("09") && normA.endsWith(normB)) {
            return true
        }
        return false
    }

    internal fun buildLatestOrderSummary(order: Order): String {
        val countPart = if (order.carpets.isNotEmpty()) {
            " • ${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته"
        } else {
            ""
        }
        return "آخرین سفارش: ${order.trackingCode} (${order.stage.persianLabel}$countPart)"
    }

    fun saveCustomersAndOrders(
        context: Context,
        customers: List<Customer>,
        orders: List<Order>,
        workshopName: String? = null
    ) {
        val mergedByKey = LinkedHashMap<String, CachedCustomerRecord>()
        val orderCountsByKey = HashMap<String, Int>()
        val latestOrderByKey = HashMap<String, Order>()
        val unsettledSumByKey = HashMap<String, Long>()

        val sortedOrders = orders.sortedByDescending { it.createdAt }
        for (ord in sortedOrders) {
            val key = phoneMatchKey(ord.customerPhone)
            if (key.isBlank()) continue
            orderCountsByKey[key] = (orderCountsByKey[key] ?: 0) + 1
            if (!latestOrderByKey.containsKey(key)) {
                latestOrderByKey[key] = ord
            }
            if (!ord.officeSettled && ord.remainingAmount > 0L) {
                unsettledSumByKey[key] = (unsettledSumByKey[key] ?: 0L) + ord.remainingAmount
            }
        }

        for (c in customers) {
            val norm = normalizePhone(c.phone)
            val key = phoneMatchKey(norm)
            if (key.isBlank() || c.name.isBlank()) continue
            val orderCount = maxOf(c.ordersCount, orderCountsByKey[key] ?: 0)
            val latestOrd = latestOrderByKey[key]
            val summary = latestOrd?.let(::buildLatestOrderSummary).orEmpty()
            val latestRem = if (latestOrd != null && !latestOrd.officeSettled && latestOrd.remainingAmount > 0L) {
                latestOrd.remainingAmount
            } else {
                0L
            }
            mergedByKey[key] = CachedCustomerRecord(
                id = c.id,
                subscriptionCode = c.subscriptionCode,
                name = c.name.trim(),
                phone = norm,
                address = c.address.trim().ifBlank { latestOrd?.customerAddress?.trim().orEmpty() },
                lat = c.lat ?: latestOrd?.lat,
                lng = c.lng ?: latestOrd?.lng,
                ordersCount = orderCount,
                latestOrderSummary = summary,
                latestOrderTrackingCode = latestOrd?.trackingCode.orEmpty(),
                latestOrderStageLabel = latestOrd?.stage?.persianLabel.orEmpty(),
                latestOrderRemainingAmount = latestRem,
                totalUnsettledAmount = unsettledSumByKey[key] ?: 0L,
                notes = c.notes.trim().ifBlank { latestOrd?.notes?.trim().orEmpty() }
            )
        }

        for ((key, ord) in latestOrderByKey) {
            if (!mergedByKey.containsKey(key) && ord.customerName.isNotBlank()) {
                val norm = normalizePhone(ord.customerPhone)
                val latestRem = if (!ord.officeSettled && ord.remainingAmount > 0L) ord.remainingAmount else 0L
                mergedByKey[key] = CachedCustomerRecord(
                    id = ord.id,
                    subscriptionCode = ord.subscriptionCode,
                    name = ord.customerName.trim(),
                    phone = norm,
                    address = ord.customerAddress.trim(),
                    lat = ord.lat,
                    lng = ord.lng,
                    ordersCount = orderCountsByKey[key] ?: 1,
                    latestOrderSummary = buildLatestOrderSummary(ord),
                    latestOrderTrackingCode = ord.trackingCode,
                    latestOrderStageLabel = ord.stage.persianLabel,
                    latestOrderRemainingAmount = latestRem,
                    totalUnsettledAmount = unsettledSumByKey[key] ?: 0L,
                    notes = ord.notes.trim()
                )
            }
        }

        persistRecords(context, mergedByKey.values.toList(), workshopName)
    }

    /**
     * افزودن یا به‌روزرسانی یک مشتری تکی بدون پاک‌کردن بقیه مشتریان یا صفرکردن `ordersCount` کش فعلی.
     */
    fun upsertCustomer(context: Context, customer: Customer) {
        val norm = normalizePhone(customer.phone)
        val key = phoneMatchKey(norm)
        if (key.isBlank() || customer.name.isBlank()) return

        val existingList = getCachedCustomers(context).toMutableList()
        val matchIdx = existingList.indexOfFirst { phonesMatch(it.phone, norm) }
        val prev = if (matchIdx >= 0) existingList[matchIdx] else null

        val record = CachedCustomerRecord(
            id = customer.id,
            subscriptionCode = customer.subscriptionCode.ifBlank { prev?.subscriptionCode.orEmpty() },
            name = customer.name.trim(),
            phone = norm,
            address = customer.address.trim().ifBlank { prev?.address.orEmpty() },
            lat = customer.lat ?: prev?.lat,
            lng = customer.lng ?: prev?.lng,
            ordersCount = maxOf(prev?.ordersCount ?: 0, customer.ordersCount),
            latestOrderSummary = prev?.latestOrderSummary.orEmpty(),
            latestOrderTrackingCode = prev?.latestOrderTrackingCode.orEmpty(),
            latestOrderStageLabel = prev?.latestOrderStageLabel.orEmpty(),
            latestOrderRemainingAmount = prev?.latestOrderRemainingAmount ?: 0L,
            totalUnsettledAmount = prev?.totalUnsettledAmount ?: 0L,
            notes = customer.notes.trim().ifBlank { prev?.notes.orEmpty() }
        )
        if (matchIdx >= 0) {
            existingList[matchIdx] = record
        } else {
            existingList.add(0, record)
        }
        persistRecords(context, existingList, workshopName = null)
    }

    private fun persistRecords(
        context: Context,
        records: List<CachedCustomerRecord>,
        workshopName: String?
    ) {
        val arr = JSONArray()
        for (rec in records) {
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("sub", rec.subscriptionCode)
                    put("name", rec.name)
                    put("phone", rec.phone)
                    put("address", rec.address)
                    if (rec.lat != null && rec.lng != null) {
                        put("lat", rec.lat)
                        put("lng", rec.lng)
                    }
                    put("count", rec.ordersCount)
                    if (rec.latestOrderSummary.isNotBlank()) put("latest_summary", rec.latestOrderSummary)
                    if (rec.latestOrderTrackingCode.isNotBlank()) put("latest_tracking", rec.latestOrderTrackingCode)
                    if (rec.latestOrderStageLabel.isNotBlank()) put("latest_stage", rec.latestOrderStageLabel)
                    if (rec.latestOrderRemainingAmount > 0L) put("latest_remaining", rec.latestOrderRemainingAmount)
                    if (rec.totalUnsettledAmount > 0L) put("total_unsettled", rec.totalUnsettledAmount)
                    if (rec.notes.isNotBlank()) put("notes", rec.notes)
                }
            )
        }

        val prefs = securePrefs(context)
        prefs.putSensitiveStringSync(KEY_CUSTOMERS_JSON, arr.toString())
        val cleanWorkshopName = workshopName?.trim().orEmpty()
        if (!isGenericWorkshopName(cleanWorkshopName)) {
            prefs.putPlainStringSync(KEY_WORKSHOP_NAME, cleanWorkshopName)
        }
        prefs.putSensitiveLong(KEY_UPDATED_AT, System.currentTimeMillis())
    }

    fun isGenericWorkshopName(name: String?): Boolean {
        val clean = name?.trim().orEmpty()
        return clean.isBlank() ||
            clean == "منشی هوشمند" ||
            clean == "کارگاه" ||
            clean == "کارگاه قالیشویی" ||
            clean == "قالیشویی"
    }

    fun saveWorkshopName(context: Context, workshopName: String?) {
        val clean = workshopName?.trim().orEmpty()
        if (!isGenericWorkshopName(clean)) {
            securePrefs(context).putPlainStringSync(KEY_WORKSHOP_NAME, clean)
        }
    }

    fun getCachedCustomers(context: Context): List<CachedCustomerRecord> {
        val rawJson = securePrefs(context).getSensitiveString(KEY_CUSTOMERS_JSON, "")
        if (rawJson.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(rawJson)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val phone = obj.optString("phone", "").trim()
                    if (name.isBlank() || phone.isBlank()) continue
                    val lat = if (obj.has("lat") && !obj.isNull("lat")) {
                        obj.optDouble("lat", Double.NaN).takeIf { !it.isNaN() && it != 0.0 }
                    } else null
                    val lng = if (obj.has("lng") && !obj.isNull("lng")) {
                        obj.optDouble("lng", Double.NaN).takeIf { !it.isNaN() && it != 0.0 }
                    } else null
                    add(
                        CachedCustomerRecord(
                            id = obj.optString("id", ""),
                            subscriptionCode = obj.optString("sub", ""),
                            name = name,
                            phone = phone,
                            address = obj.optString("address", ""),
                            lat = lat,
                            lng = lng,
                            ordersCount = obj.optInt("count", 0),
                            latestOrderSummary = obj.optString("latest_summary", ""),
                            latestOrderTrackingCode = obj.optString("latest_tracking", ""),
                            latestOrderStageLabel = obj.optString("latest_stage", ""),
                            latestOrderRemainingAmount = obj.optLong("latest_remaining", 0L),
                            totalUnsettledAmount = obj.optLong("total_unsettled", 0L),
                            notes = obj.optString("notes", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getCachedCustomerCount(context: Context): Int = getCachedCustomers(context).size

    fun getCachedWorkshopName(context: Context): String {
        return securePrefs(context).getPlainString(KEY_WORKSHOP_NAME, "")
            .takeIf { it.isNotBlank() } ?: "منشی هوشمند"
    }

    fun saveDrivers(context: Context, drivers: List<Driver>) {
        val arr = JSONArray()
        for (drv in drivers) {
            if (drv.name.isBlank()) continue
            arr.put(
                JSONObject().apply {
                    put("id", drv.id)
                    put("name", drv.name.trim())
                    put("phone", normalizePhone(drv.phone))
                    put("vehicle_plate", drv.vehiclePlate.trim())
                    put("vehicle_model", drv.vehicleModel.trim())
                    put("app_status", drv.appStatus)
                }
            )
        }
        securePrefs(context).putSensitiveStringSync(KEY_DRIVERS_FULL_JSON, arr.toString())
        saveDriverPhones(context, drivers.map { it.phone })
    }

    fun getCachedDrivers(context: Context): List<Driver> {
        val rawJson = securePrefs(context).getSensitiveString(KEY_DRIVERS_FULL_JSON, "")
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    if (name.isBlank()) continue
                    add(
                        Driver(
                            id = id,
                            name = name,
                            phone = obj.optString("phone", ""),
                            vehiclePlate = obj.optString("vehicle_plate", ""),
                            vehicleModel = obj.optString("vehicle_model", ""),
                            appStatus = obj.optString("app_status", "active")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveDriverPhones(context: Context, phones: List<String>) {
        val normalizedList = phones
            .map { normalizePhone(it) }
            .filter { it.isNotBlank() }
            .distinct()
        val arr = JSONArray()
        normalizedList.forEach { arr.put(it) }
        securePrefs(context).putSensitiveStringSync(KEY_DRIVER_PHONES_JSON, arr.toString())
    }

    fun isDriverPhone(context: Context, rawPhone: String): Boolean {
        if (rawPhone.isBlank()) return false
        val rawJson = securePrefs(context).getSensitiveString(KEY_DRIVER_PHONES_JSON, "")
        if (rawJson.isBlank()) return false
        return try {
            val arr = JSONArray(rawJson)
            for (i in 0 until arr.length()) {
                val drvPhone = arr.optString(i, "")
                if (drvPhone.isNotBlank() && phonesMatch(drvPhone, rawPhone)) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    fun saveLatestIncomingPhone(context: Context, rawPhone: String?) {
        val norm = normalizePhone(rawPhone)
        if (norm.isBlank()) return
        securePrefs(context).putSensitiveStringSync(KEY_LAST_INCOMING_PHONE, norm)
    }

    fun getLatestIncomingPhone(context: Context): String? {
        val saved = securePrefs(context).getSensitiveString(KEY_LAST_INCOMING_PHONE, "")
        return normalizePhone(saved).takeIf { it.isNotBlank() }
    }

    fun clearAll(context: Context) {
        securePrefs(context).clearAll()
    }

    fun findCustomerByPhone(
        context: Context,
        rawPhone: String,
        inMemoryCustomers: List<Customer> = emptyList()
    ): CachedCustomerRecord? {
        if (rawPhone.isBlank()) return null

        val cachedMatch = getCachedCustomers(context).firstOrNull { phonesMatch(it.phone, rawPhone) }
        val inMemMatch = inMemoryCustomers.firstOrNull { phonesMatch(it.phone, rawPhone) }
        if (inMemMatch != null) {
            return CachedCustomerRecord(
                id = inMemMatch.id,
                subscriptionCode = inMemMatch.subscriptionCode.ifBlank { cachedMatch?.subscriptionCode.orEmpty() },
                name = inMemMatch.name.trim(),
                phone = normalizePhone(inMemMatch.phone),
                address = inMemMatch.address.trim().ifBlank { cachedMatch?.address.orEmpty() },
                lat = inMemMatch.lat ?: cachedMatch?.lat,
                lng = inMemMatch.lng ?: cachedMatch?.lng,
                ordersCount = maxOf(inMemMatch.ordersCount, cachedMatch?.ordersCount ?: 0),
                latestOrderSummary = cachedMatch?.latestOrderSummary.orEmpty(),
                latestOrderTrackingCode = cachedMatch?.latestOrderTrackingCode.orEmpty(),
                latestOrderStageLabel = cachedMatch?.latestOrderStageLabel.orEmpty(),
                latestOrderRemainingAmount = cachedMatch?.latestOrderRemainingAmount ?: 0L,
                totalUnsettledAmount = cachedMatch?.totalUnsettledAmount ?: 0L,
                notes = inMemMatch.notes.trim().ifBlank { cachedMatch?.notes.orEmpty() }
            )
        }

        return cachedMatch
    }
}
