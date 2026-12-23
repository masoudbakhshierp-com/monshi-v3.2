package com.example.data.local

import android.content.Context
import com.example.data.model.CarpetItem
import com.example.data.model.ChatMessage
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.ServiceTariffItem
import com.example.data.model.SettlementStatus
import com.example.data.model.WashStage
import com.example.data.model.WorkshopSettings
import com.example.data.remote.SecurePrefsHelper
import org.json.JSONArray
import org.json.JSONObject

data class OfflineSnapshot(
    val workshop: WorkshopSettings = WorkshopSettings(),
    val orders: List<Order> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val drivers: List<Driver> = emptyList(),
    val tariffs: List<ServiceTariffItem> = emptyList(),
    val settlements: List<DriverOfficeSettlement> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val lastSyncedTimeLabel: String = "",
    val lastSyncedEpochMs: Long = 0L
)

/**
 * ذخیره و بازیابی امن کامل داده‌های کارگاه، سفارش‌ها، مشتریان، رانندگان، تعرفه‌ها، تسویه‌ها و چت
 * برای کارکرد کامل برنامه در حالت آفلاین (بدون دسترسی به اینترنت).
 */
object OfflineDataCache {

    private const val PREFS_NAME = "zm_offline_snapshot_v1"
    private const val KEY_SNAPSHOT_JSON = "snapshot_payload_v1"
    private const val KEY_DRIVERS_JSON = "offline_drivers_v1"

    private val lock = Any()

    private fun prefs(context: Context): SecurePrefsHelper =
        SecurePrefsHelper(context.applicationContext, PREFS_NAME)

    fun saveDrivers(context: Context, drivers: List<Driver>) {
        synchronized(lock) {
            val arr = JSONArray().apply {
                drivers.forEach { put(driverToJson(it)) }
            }
            prefs(context).putSensitiveStringSync(KEY_DRIVERS_JSON, arr.toString())
        }
    }

    fun loadDrivers(context: Context): List<Driver> {
        synchronized(lock) {
            val p = prefs(context)
            val dedicatedRaw = p.getSensitiveString(KEY_DRIVERS_JSON, "")
            val dedicated = parseDriversArrayJson(dedicatedRaw)
            if (dedicated.isNotEmpty()) return dedicated

            val snapRaw = p.getSensitiveString(KEY_SNAPSHOT_JSON, "")
            if (snapRaw.isBlank()) return emptyList()
            return runCatching {
                val root = JSONObject(snapRaw)
                parseDriversJsonArray(root.optJSONArray("drivers"))
            }.getOrDefault(emptyList())
        }
    }

    fun deriveDriversFromOrdersAndSettlements(
        orders: List<Order>,
        settlements: List<DriverOfficeSettlement> = emptyList()
    ): List<Driver> {
        val byId = LinkedHashMap<String, Driver>()
        for (ord in orders) {
            val dId = ord.driverId?.trim().orEmpty()
            val dName = ord.driverName?.trim().orEmpty()
            if (dId.isNotBlank() && dName.isNotBlank() && !byId.containsKey(dId)) {
                byId[dId] = Driver(
                    id = dId,
                    name = dName,
                    phone = "",
                    appStatus = "active",
                    isOnline = false
                )
            }
        }
        for (stl in settlements) {
            val dId = stl.driverId.trim()
            val dName = stl.driverName.trim()
            if (dId.isNotBlank() && dName.isNotBlank() && !byId.containsKey(dId)) {
                byId[dId] = Driver(
                    id = dId,
                    name = dName,
                    phone = "",
                    appStatus = "active",
                    isOnline = false
                )
            }
        }
        return byId.values.toList()
    }

    fun saveSnapshot(context: Context, snapshot: OfflineSnapshot) {
        synchronized(lock) {
            val p = prefs(context)
            val driversArr = JSONArray().apply { snapshot.drivers.forEach { put(driverToJson(it)) } }
            p.putSensitiveStringSync(KEY_DRIVERS_JSON, driversArr.toString())

            val root = JSONObject().apply {
                put("workshop", workshopToJson(snapshot.workshop))
                put("orders", JSONArray().apply { snapshot.orders.forEach { put(orderToJson(it)) } })
                put("customers", JSONArray().apply { snapshot.customers.forEach { put(customerToJson(it)) } })
                put("drivers", driversArr)
                put("tariffs", JSONArray().apply { snapshot.tariffs.forEach { put(tariffToJson(it)) } })
                put("settlements", JSONArray().apply { snapshot.settlements.forEach { put(settlementToJson(it)) } })
                put("chat_messages", JSONArray().apply { snapshot.chatMessages.forEach { put(chatToJson(it)) } })
                put("last_synced_label", snapshot.lastSyncedTimeLabel)
                put("last_synced_epoch_ms", snapshot.lastSyncedEpochMs)
            }
            p.putSensitiveStringSync(KEY_SNAPSHOT_JSON, root.toString())
        }
    }

    fun loadSnapshot(context: Context): OfflineSnapshot? {
        synchronized(lock) {
            val p = prefs(context)
            val raw = p.getSensitiveString(KEY_SNAPSHOT_JSON, "")
            val dedicatedDrivers = parseDriversArrayJson(p.getSensitiveString(KEY_DRIVERS_JSON, ""))

            if (raw.isBlank()) {
                return if (dedicatedDrivers.isNotEmpty()) {
                    OfflineSnapshot(drivers = dedicatedDrivers)
                } else {
                    null
                }
            }

            val root = runCatching { JSONObject(raw) }.getOrNull()
                ?: return if (dedicatedDrivers.isNotEmpty()) OfflineSnapshot(drivers = dedicatedDrivers) else null

            val ws = runCatching { root.optJSONObject("workshop")?.let(::jsonToWorkshop) }.getOrNull()
                ?: WorkshopSettings()

            val ordersArr = root.optJSONArray("orders") ?: JSONArray()
            val orders = buildList(ordersArr.length()) {
                for (i in 0 until ordersArr.length()) {
                    ordersArr.optJSONObject(i)?.let { obj ->
                        runCatching { jsonToOrder(obj) }.getOrNull()?.let(::add)
                    }
                }
            }

            val custArr = root.optJSONArray("customers") ?: JSONArray()
            val customers = buildList(custArr.length()) {
                for (i in 0 until custArr.length()) {
                    custArr.optJSONObject(i)?.let { obj ->
                        runCatching { jsonToCustomer(obj) }.getOrNull()?.let(::add)
                    }
                }
            }

            val snapDrivers = parseDriversJsonArray(root.optJSONArray("drivers"))

            val tariffArr = root.optJSONArray("tariffs") ?: JSONArray()
            val tariffs = buildList(tariffArr.length()) {
                for (i in 0 until tariffArr.length()) {
                    tariffArr.optJSONObject(i)?.let { obj ->
                        runCatching { jsonToTariff(obj) }.getOrNull()?.let(::add)
                    }
                }
            }

            val settleArr = root.optJSONArray("settlements") ?: JSONArray()
            val settlements = buildList(settleArr.length()) {
                for (i in 0 until settleArr.length()) {
                    settleArr.optJSONObject(i)?.let { obj ->
                        runCatching { jsonToSettlement(obj) }.getOrNull()?.let(::add)
                    }
                }
            }

            val chatArr = root.optJSONArray("chat_messages") ?: JSONArray()
            val chat = buildList(chatArr.length()) {
                for (i in 0 until chatArr.length()) {
                    chatArr.optJSONObject(i)?.let { obj ->
                        runCatching { jsonToChat(obj) }.getOrNull()?.let(::add)
                    }
                }
            }

            val resolvedDrivers = when {
                snapDrivers.isNotEmpty() -> snapDrivers
                dedicatedDrivers.isNotEmpty() -> dedicatedDrivers
                else -> deriveDriversFromOrdersAndSettlements(orders, settlements)
            }

            return OfflineSnapshot(
                workshop = ws,
                orders = orders,
                customers = customers,
                drivers = resolvedDrivers,
                tariffs = tariffs,
                settlements = settlements,
                chatMessages = chat,
                lastSyncedTimeLabel = root.optString("last_synced_label", ""),
                lastSyncedEpochMs = root.optLong("last_synced_epoch_ms", 0L)
            )
        }
    }

    private fun parseDriversArrayJson(raw: String): List<Driver> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            parseDriversJsonArray(JSONArray(raw))
        }.getOrDefault(emptyList())
    }

    private fun parseDriversJsonArray(arr: JSONArray?): List<Driver> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { obj ->
                    runCatching { jsonToDriver(obj) }.getOrNull()?.let { drv ->
                        if (drv.id.isNotBlank() && drv.name.isNotBlank()) add(drv)
                    }
                }
            }
        }
    }

    fun clearAll(context: Context) {
        synchronized(lock) {
            prefs(context).clearAll()
        }
    }

    internal fun orderToJson(order: Order): JSONObject = JSONObject().apply {
        put("id", order.id)
        if (order.orderSequence != null) put("order_sequence", order.orderSequence)
        put("tracking_code", order.trackingCode)
        put("subscription_code", order.subscriptionCode)
        put("customer_name", order.customerName)
        put("customer_phone", order.customerPhone)
        put("customer_address", order.customerAddress)
        if (order.lat != null) put("lat", order.lat)
        if (order.lng != null) put("lng", order.lng)
        put("carpets", JSONArray().apply {
            order.carpets.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("carpetType", c.carpetType)
                    put("length", c.length)
                    put("width", c.width)
                    put("area", c.area)
                    put("services", JSONArray(c.services))
                    put("notes", c.notes)
                    put("hasStain", c.hasStain)
                    put("stainDetails", c.stainDetails)
                    put("tagCode", c.tagCode)
                    put("barcodeTag", c.barcodeTag)
                    put("rackLocation", c.rackLocation)
                    put("unitPricePerMeter", c.unitPricePerMeter)
                    put("totalPrice", c.totalPrice)
                })
            }
        })
        put("total_area", order.totalArea)
        put("total_amount", order.totalAmount)
        put("deposit_amount", order.depositAmount)
        put("prepaid_amount", order.prepaidAmount)
        put("remaining_amount", order.remainingAmount)
        put("discount_amount", order.discountAmount)
        put("tax_amount", order.taxAmount)
        put("final_payable", order.finalPayable)
        put("payment_method", order.paymentMethod.wireValue)
        put("payment_status", order.paymentStatus.wireValue)
        put("stage", order.stage.wireValue)
        if (order.driverId != null) put("driver_id", order.driverId)
        if (order.driverName != null) put("driver_name", order.driverName)
        if (order.rackCode != null) put("rack_code", order.rackCode)
        if (order.cleanRackCode != null) put("clean_rack_code", order.cleanRackCode)
        if (order.returnReason != null) put("return_reason", order.returnReason)
        if (order.customerSignatureUrl != null) put("customer_signature_url", order.customerSignatureUrl)
        put("office_settled", order.officeSettled)
        if (order.officeSettledAt != null) put("office_settled_at", order.officeSettledAt)
        put("pickup_date", order.pickupDate)
        put("delivery_date", order.deliveryDate)
        put("created_at", order.createdAt)
        put("updated_at", order.updatedAt)
        put("notes", order.notes)
        put("sms_sent_history", JSONArray(order.smsSentHistory))
        if (order.invoiceUrl != null) put("invoice_url", order.invoiceUrl)
    }

    internal fun jsonToOrder(obj: JSONObject): Order {
        val carpetsArr = obj.optJSONArray("carpets") ?: JSONArray()
        val carpets = buildList(carpetsArr.length()) {
            for (i in 0 until carpetsArr.length()) {
                val c = carpetsArr.optJSONObject(i) ?: continue
                val srvArr = c.optJSONArray("services") ?: JSONArray()
                val services = buildList(srvArr.length()) {
                    for (j in 0 until srvArr.length()) {
                        srvArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
                add(
                    CarpetItem(
                        id = c.optString("id"),
                        carpetType = c.optString("carpetType"),
                        length = c.optDouble("length", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        width = c.optDouble("width", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        area = c.optDouble("area", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        services = services,
                        notes = c.optString("notes"),
                        hasStain = c.optBoolean("hasStain", false),
                        stainDetails = c.optString("stainDetails"),
                        tagCode = c.optString("tagCode"),
                        barcodeTag = c.optString("barcodeTag"),
                        rackLocation = c.optString("rackLocation"),
                        unitPricePerMeter = c.optLong("unitPricePerMeter", 0L),
                        totalPrice = c.optLong("totalPrice", 0L)
                    )
                )
            }
        }
        val smsArr = obj.optJSONArray("sms_sent_history") ?: JSONArray()
        val sms = buildList(smsArr.length()) {
            for (i in 0 until smsArr.length()) {
                smsArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
        return Order(
            id = obj.optString("id"),
            orderSequence = if (obj.has("order_sequence") && !obj.isNull("order_sequence")) obj.optInt("order_sequence") else null,
            trackingCode = obj.optString("tracking_code").ifBlank { obj.optString("id") },
            subscriptionCode = obj.optString("subscription_code"),
            customerName = obj.optString("customer_name"),
            customerPhone = obj.optString("customer_phone"),
            customerAddress = obj.optString("customer_address"),
            lat = obj.optDouble("lat", Double.NaN).takeIf { obj.has("lat") && !obj.isNull("lat") && !it.isNaN() },
            lng = obj.optDouble("lng", Double.NaN).takeIf { obj.has("lng") && !obj.isNull("lng") && !it.isNaN() },
            carpets = carpets,
            totalArea = obj.optDouble("total_area", 0.0).takeIf { !it.isNaN() } ?: 0.0,
            totalAmount = obj.optLong("total_amount", 0L),
            depositAmount = obj.optLong("deposit_amount", 0L),
            prepaidAmount = obj.optLong("prepaid_amount", 0L),
            remainingAmount = obj.optLong("remaining_amount", 0L),
            discountAmount = obj.optLong("discount_amount", 0L),
            taxAmount = obj.optLong("tax_amount", 0L),
            finalPayable = obj.optLong("final_payable", 0L),
            paymentMethod = PaymentMethod.fromWire(obj.optString("payment_method")),
            paymentStatus = PaymentStatus.fromWire(obj.optString("payment_status")),
            stage = WashStage.fromWire(obj.optString("stage")),
            driverId = obj.optString("driver_id").takeIf { it.isNotBlank() && it != "null" },
            driverName = obj.optString("driver_name").takeIf { it.isNotBlank() && it != "null" },
            rackCode = obj.optString("rack_code").takeIf { it.isNotBlank() && it != "null" },
            cleanRackCode = obj.optString("clean_rack_code").takeIf { it.isNotBlank() && it != "null" },
            returnReason = obj.optString("return_reason").takeIf { it.isNotBlank() && it != "null" },
            customerSignatureUrl = obj.optString("customer_signature_url").takeIf { it.isNotBlank() && it != "null" },
            officeSettled = obj.optBoolean("office_settled", false),
            officeSettledAt = obj.optString("office_settled_at").takeIf { it.isNotBlank() && it != "null" },
            pickupDate = obj.optString("pickup_date"),
            deliveryDate = obj.optString("delivery_date"),
            createdAt = obj.optString("created_at"),
            updatedAt = obj.optString("updated_at"),
            notes = obj.optString("notes"),
            smsSentHistory = sms,
            invoiceUrl = obj.optString("invoice_url").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    internal fun customerToJson(c: Customer): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("subscription_code", c.subscriptionCode)
        put("name", c.name)
        put("phone", c.phone)
        put("address", c.address)
        if (c.lat != null) put("lat", c.lat)
        if (c.lng != null) put("lng", c.lng)
        put("notes", c.notes)
        put("created_at", c.createdAt)
        put("orders_count", c.ordersCount)
        put("total_spent", c.totalSpent)
    }

    internal fun jsonToCustomer(obj: JSONObject): Customer = Customer(
        id = obj.optString("id"),
        subscriptionCode = obj.optString("subscription_code"),
        name = obj.optString("name"),
        phone = obj.optString("phone"),
        address = obj.optString("address"),
        lat = obj.optDouble("lat", Double.NaN).takeIf { obj.has("lat") && !obj.isNull("lat") && !it.isNaN() },
        lng = obj.optDouble("lng", Double.NaN).takeIf { obj.has("lng") && !obj.isNull("lng") && !it.isNaN() },
        notes = obj.optString("notes"),
        createdAt = obj.optString("created_at"),
        ordersCount = obj.optInt("orders_count", 0),
        totalSpent = obj.optLong("total_spent", 0L)
    )

    private fun driverToJson(d: Driver): JSONObject = JSONObject().apply {
        put("id", d.id)
        put("secondary_id", d.secondaryId)
        put("name", d.name)
        put("phone", d.phone)
        put("vehicle_plate", d.vehiclePlate)
        put("vehicle_model", d.vehicleModel)
        put("app_status", d.appStatus)
        put("current_lat", d.currentLat)
        put("current_lng", d.currentLng)
        put("speed_kmh", d.speedKmh)
        put("is_online", d.isOnline)
        put("last_location_epoch_ms", d.lastLocationEpochMs)
        put("last_location_label", d.lastLocationLabel)
        put("heading_deg", d.headingDeg.toDouble())
    }

    private fun jsonToDriver(obj: JSONObject): Driver = Driver(
        id = obj.optString("id"),
        secondaryId = obj.optString("secondary_id", ""),
        name = obj.optString("name"),
        phone = obj.optString("phone"),
        vehiclePlate = obj.optString("vehicle_plate"),
        vehicleModel = obj.optString("vehicle_model"),
        appStatus = obj.optString("app_status", "active"),
        currentLat = obj.optDouble("current_lat", 0.0).takeIf { !it.isNaN() } ?: 0.0,
        currentLng = obj.optDouble("current_lng", 0.0).takeIf { !it.isNaN() } ?: 0.0,
        speedKmh = obj.optInt("speed_kmh", 0),
        isOnline = obj.optBoolean("is_online", false),
        lastLocationEpochMs = obj.optLong("last_location_epoch_ms", 0L),
        lastLocationLabel = obj.optString("last_location_label", ""),
        headingDeg = obj.optDouble("heading_deg", 0.0).takeIf { !it.isNaN() }?.toFloat() ?: 0f
    )

    private fun tariffToJson(t: ServiceTariffItem): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("name", t.name)
        put("category", t.category)
        put("category_label", t.categoryLabel)
        put("pricing_type", t.pricingType)
        put("unit", t.unit)
        put("rate", t.rate)
        put("description", t.description)
        if (t.minArea != null) put("min_area", t.minArea)
        put("is_active", t.isActive)
        put("is_popular", t.isPopular)
    }

    private fun jsonToTariff(obj: JSONObject): ServiceTariffItem = ServiceTariffItem(
        id = obj.optString("id"),
        name = obj.optString("name"),
        category = obj.optString("category"),
        categoryLabel = obj.optString("category_label"),
        pricingType = obj.optString("pricing_type", "per_square_meter"),
        unit = obj.optString("unit", "مترمربع"),
        rate = obj.optLong("rate", 0L),
        description = obj.optString("description"),
        minArea = obj.optDouble("min_area", Double.NaN).takeIf { obj.has("min_area") && !obj.isNull("min_area") && !it.isNaN() },
        isActive = obj.optBoolean("is_active", true),
        isPopular = obj.optBoolean("is_popular", false)
    )

    internal fun settlementToJson(s: DriverOfficeSettlement): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("driver_id", s.driverId)
        put("driver_name", s.driverName)
        put("date", s.date)
        put("total_cash", s.totalCash)
        put("total_pos", s.totalPos)
        put("total_card_to_card", s.totalCardToCard)
        put("total_online", s.totalOnline)
        put("total_amount", s.totalAmount)
        put("orders_count", s.ordersCount)
        put("returned_orders_count", s.returnedOrdersCount)
        put("order_ids", JSONArray(s.orderIds))
        put("status", s.status.wireValue)
        put("created_at", s.createdAt)
        if (s.approvedAt != null) put("approved_at", s.approvedAt)
        if (s.notes != null) put("notes", s.notes)
    }

    internal fun jsonToSettlement(obj: JSONObject): DriverOfficeSettlement {
        val idsArr = obj.optJSONArray("order_ids") ?: JSONArray()
        val ids = buildList(idsArr.length()) {
            for (i in 0 until idsArr.length()) {
                idsArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
        return DriverOfficeSettlement(
            id = obj.optString("id"),
            driverId = obj.optString("driver_id"),
            driverName = obj.optString("driver_name"),
            date = obj.optString("date"),
            totalCash = obj.optLong("total_cash", 0L),
            totalPos = obj.optLong("total_pos", 0L),
            totalCardToCard = obj.optLong("total_card_to_card", 0L),
            totalOnline = obj.optLong("total_online", 0L),
            totalAmount = obj.optLong("total_amount", 0L),
            ordersCount = obj.optInt("orders_count", ids.size),
            returnedOrdersCount = obj.optInt("returned_orders_count", 0),
            orderIds = ids,
            status = SettlementStatus.fromWire(obj.optString("status")),
            createdAt = obj.optString("created_at"),
            approvedAt = obj.optString("approved_at").takeIf { it.isNotBlank() && it != "null" },
            notes = obj.optString("notes").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    internal fun chatToJson(m: ChatMessage): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("sender", m.sender)
        put("sender_name", m.senderName)
        if (m.driverId != null) put("driver_id", m.driverId)
        put("text", m.text)
        put("ts_label", m.timestampLabel)
        put("created_at", m.createdAt)
        if (m.imageUrl != null) put("image_url", m.imageUrl)
        put("is_voice", m.isVoice)
        if (m.audioDuration != null) put("audio_duration", m.audioDuration)
        if (m.locationLat != null) put("location_lat", m.locationLat)
        if (m.locationLng != null) put("location_lng", m.locationLng)
        if (m.locationLabel != null) put("location_label", m.locationLabel)
    }

    internal fun jsonToChat(obj: JSONObject): ChatMessage = ChatMessage(
        id = obj.optString("id"),
        sender = obj.optString("sender", "dispatch"),
        senderName = obj.optString("sender_name"),
        driverId = obj.optString("driver_id").takeIf { it.isNotBlank() && it != "null" },
        text = obj.optString("text"),
        timestampLabel = obj.optString("ts_label"),
        createdAt = obj.optString("created_at"),
        imageUrl = obj.optString("image_url").takeIf { it.isNotBlank() && it != "null" },
        isVoice = obj.optBoolean("is_voice", false),
        audioDuration = if (obj.has("audio_duration") && !obj.isNull("audio_duration")) obj.optInt("audio_duration") else null,
        locationLat = obj.optDouble("location_lat", Double.NaN).takeIf { obj.has("location_lat") && !obj.isNull("location_lat") && !it.isNaN() },
        locationLng = obj.optDouble("location_lng", Double.NaN).takeIf { obj.has("location_lng") && !obj.isNull("location_lng") && !it.isNaN() },
        locationLabel = obj.optString("location_label").takeIf { it.isNotBlank() && it != "null" }
    )

    private fun workshopToJson(w: WorkshopSettings): JSONObject = JSONObject().apply {
        put("id", w.id)
        put("name", w.name)
        put("city", w.city)
        put("address", w.address)
        put("phones", JSONArray(w.phones))
        put("lat", w.lat)
        put("lng", w.lng)
        if (w.neshanApiKey != null) put("neshan_api_key", w.neshanApiKey)
        put("order_code_prefix", w.orderCodePrefix)
        put("order_code_start_number", w.orderCodeStartNumber)
        put("order_code_include_year", w.orderCodeIncludeYear)
        put("customer_code_prefix", w.customerCodePrefix)
        put("customer_code_start_number", w.customerCodeStartNumber)
        put("panel_base_url", w.panelBaseUrl)
    }

    private fun jsonToWorkshop(obj: JSONObject): WorkshopSettings {
        val phonesArr = obj.optJSONArray("phones") ?: JSONArray()
        val phones = buildList(phonesArr.length()) {
            for (i in 0 until phonesArr.length()) {
                phonesArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
        return WorkshopSettings(
            id = obj.optString("id", "main"),
            name = obj.optString("name", "کارگاه قالیشویی").ifBlank { "کارگاه قالیشویی" },
            city = obj.optString("city"),
            address = obj.optString("address"),
            phones = phones,
            lat = obj.optDouble("lat", 35.7219).takeIf { !it.isNaN() } ?: 35.7219,
            lng = obj.optDouble("lng", 51.3347).takeIf { !it.isNaN() } ?: 51.3347,
            neshanApiKey = obj.optString("neshan_api_key").takeIf { it.isNotBlank() && it != "null" },
            orderCodePrefix = obj.optString("order_code_prefix", "ZM").ifBlank { "ZM" },
            orderCodeStartNumber = obj.optInt("order_code_start_number", 1001),
            orderCodeIncludeYear = obj.optBoolean("order_code_include_year", true),
            customerCodePrefix = obj.optString("customer_code_prefix", "ZM").ifBlank { "ZM" },
            customerCodeStartNumber = obj.optInt("customer_code_start_number", 800),
            panelBaseUrl = obj.optString("panel_base_url").takeIf { it.isNotBlank() && it != "null" } ?: ""
        )
    }
}
