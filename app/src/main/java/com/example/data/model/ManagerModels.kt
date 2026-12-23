package com.example.data.model

enum class WashStage(val wireValue: String, val persianLabel: String) {
    REGISTERED("registered", "ثبت اولیه سفارش"),
    PICKUP_ASSIGNED("pickup_assigned", "اعزام جهت جمع‌آوری"),
    COLLECTED("collected", "جمع‌آوری شده توسط راننده"),
    FACTORY_RECEIVED("factory_received", "ورود به کارگاه"),
    DUSTING("dusting", "غبارگیری"),
    WASHING("washing", "در حال شستشو"),
    DEHYDRATING("dehydrating", "آبگیری"),
    DRYING_ROOM("drying_room", "گرمخانه"),
    QUALITY_CONTROL("quality_control", "کنترل کیفیت"),
    PACKAGING("packaging", "بسته‌بندی"),
    READY_FOR_DELIVERY("ready_for_delivery", "آماده تحویل به مشتری"),
    OUT_FOR_DELIVERY("out_for_delivery", "در مسیر تحویل به مشتری"),
    DELIVERED("delivered", "تحویل‌شده به مشتری"),
    RETURNED_TO_CLEAN_WAREHOUSE("returned_to_clean_warehouse", "برگشت به انبار تمیز"),
    OFFICE_SETTLED("office_settled", "تسویه نهایی با دفتر");

    val isCollectionGroup: Boolean
        get() = this == REGISTERED || this == PICKUP_ASSIGNED || this == COLLECTED

    val isWorkshopGroup: Boolean
        get() = this == FACTORY_RECEIVED || this == DUSTING || this == WASHING ||
            this == DEHYDRATING || this == DRYING_ROOM || this == QUALITY_CONTROL || this == PACKAGING

    val isWashingWarehouseEntry: Boolean
        get() = this == FACTORY_RECEIVED || this == COLLECTED

    val isInActiveWashing: Boolean
        get() = this == DUSTING || this == WASHING || this == DEHYDRATING ||
            this == DRYING_ROOM || this == QUALITY_CONTROL || this == PACKAGING

    val isInWashingMenu: Boolean
        get() = isWashingWarehouseEntry || isInActiveWashing

    val isBeforeWashingMenu: Boolean
        get() = this == REGISTERED || this == PICKUP_ASSIGNED

    val isDistributionGroup: Boolean
        get() = this == READY_FOR_DELIVERY || this == OUT_FOR_DELIVERY || this == RETURNED_TO_CLEAN_WAREHOUSE

    companion object {
        private val CAMEL_CASE_REGEX = Regex("([a-z0-9])([A-Z])")
        private val SEPARATORS_REGEX = Regex("[\\s\\-\u200c_]+")

        private fun normalizeWire(value: String?): String {
            val raw = value?.trim().orEmpty()
            if (raw.isBlank() || raw.equals("null", ignoreCase = true)) return ""
            return raw
                .replace(CAMEL_CASE_REGEX, "$1_$2")
                .lowercase(java.util.Locale.US)
                .replace('ي', 'ی')
                .replace('ك', 'ک')
                .replace(SEPARATORS_REGEX, "_")
                .trim('_')
        }

        fun fromWireOrNull(value: String?): WashStage? {
            val clean = normalizeWire(value)
            if (clean.isBlank()) return null

            entries.firstOrNull { it.wireValue == clean }?.let { return it }
            entries.firstOrNull { normalizeWire(it.persianLabel) == clean }?.let { return it }

            return when (clean) {
                "registered", "new", "pending", "created", "draft", "initial",
                "ثبت_اولیه", "ثبت_سفارش" -> REGISTERED

                "assigned", "pickup_assigned", "pickup_dispatched", "driver_assigned",
                "en_route_pickup", "enroute_pickup",
                "اعزام_جهت_جمع_آوری", "اعزام_به_راننده" -> PICKUP_ASSIGNED

                "collected", "picked_up", "pickup_completed", "picked",
                "invoiced_by_driver", "driver_invoiced",
                "جمع_آوری_شده", "دریافت_از_مشتری" -> COLLECTED

                "delivered_to_workshop", "delivered_to_factory", "workshop_received",
                "received_at_workshop", "received_at_factory", "arrived_workshop",
                "arrived_factory", "arrived_at_workshop", "arrived_at_factory",
                "warehouse", "dirty_warehouse", "in_warehouse", "workshop",
                "in_workshop", "workshop_entry", "entered_workshop", "factory",
                "in_factory", "received",
                "انبار", "ورودی_کارگاه", "ورود_به_انبار", "انبار_ورودی" -> FACTORY_RECEIVED

                "dusting", "dust", "ghobargiri", "ghobar" -> DUSTING

                "washing", "in_washing", "wash", "washing_started", "wash_queue", "washing_queue",
                "شستشو", "شست_وشو", "شست_و_شو", "در_حال_شست_وشو", "در_حال_شست_و_شو",
                "سالن_شست_وشو", "سالن_شست_و_شو", "سالن_شستشو" -> WASHING

                "dehydrating", "dehydrate", "dehydration", "water_extraction",
                "spinning", "spin_dry", "spin", "abgiri" -> DEHYDRATING

                "drying_room", "drying", "dry_room", "dry", "hot_room",
                "garmkhaneh", "garmkhane" -> DRYING_ROOM

                "quality_control", "qc", "quality", "inspection", "control" -> QUALITY_CONTROL

                "packaging", "packing", "packed", "baste_bandi",
                "بسته_بندی" -> PACKAGING

                "ready_for_delivery", "ready", "ready_delivery", "clean_warehouse", "ready_to_deliver",
                "آماده_تحویل", "ارسال_برای_تحویل" -> READY_FOR_DELIVERY

                "out_for_delivery", "delivery_assigned", "delivering",
                "en_route_delivery", "enroute_delivery",
                "در_مسیر_تحویل" -> OUT_FOR_DELIVERY

                "delivered_settled", "delivered", "completed", "done",
                "تحویل_شده" -> DELIVERED

                "returned_to_clean_warehouse", "returned", "return_to_warehouse",
                "returned_warehouse", "برگشت_به_انبار" -> RETURNED_TO_CLEAN_WAREHOUSE

                "office_settled", "settled", "final_settled",
                "تسویه_نهایی" -> OFFICE_SETTLED

                else -> null
            }
        }

        fun fromWire(value: String?): WashStage = fromWireOrNull(value) ?: REGISTERED
    }
}

enum class PaymentMethod(val wireValue: String, val persianLabel: String) {
    UNPAID("unpaid", "پرداخت‌نشده"),
    CASH("cash", "نقدی"),
    POS("pos", "کارتخوان پوز"),
    CARD_TO_CARD("card_to_card", "کارت‌به‌کارت"),
    ONLINE("online", "پرداخت آنلاین");

    companion object {
        fun fromWire(value: String?): PaymentMethod {
            val clean = value?.trim()?.lowercase() ?: ""
            return entries.firstOrNull { it.wireValue == clean } ?: UNPAID
        }
    }
}

enum class PaymentStatus(val wireValue: String, val persianLabel: String) {
    UNPAID("unpaid", "تسویه‌نشده"),
    DEPOSIT("deposit", "بیعانه"),
    PAID("paid", "پرداخت کامل"),
    OFFICE_SETTLED("office_settled", "تسویه با دفتر");

    companion object {
        fun fromWire(value: String?): PaymentStatus {
            val clean = value?.trim()?.lowercase() ?: ""
            return entries.firstOrNull { it.wireValue == clean } ?: UNPAID
        }
    }
}

enum class SettlementStatus(val wireValue: String, val persianLabel: String) {
    PENDING_APPROVAL("pending_approval", "در انتظار تأیید"),
    APPROVED("approved", "تأییدشده"),
    REJECTED("rejected", "ردشده");

    companion object {
        fun fromWire(value: String?): SettlementStatus {
            val clean = value?.trim()?.lowercase() ?: ""
            return entries.firstOrNull { it.wireValue == clean } ?: PENDING_APPROVAL
        }
    }
}

data class CarpetItem(
    val id: String,
    val carpetType: String,
    val length: Double,
    val width: Double,
    val area: Double,
    val services: List<String> = emptyList(),
    val notes: String = "",
    val hasStain: Boolean = false,
    val stainDetails: String = "",
    val tagCode: String = "",
    val barcodeTag: String = "",
    val rackLocation: String = "",
    val unitPricePerMeter: Long = 0L,
    val totalPrice: Long = 0L
)

data class Order(
    val id: String,
    val orderSequence: Int? = null,
    val trackingCode: String,
    val subscriptionCode: String = "",
    val customerName: String,
    val customerPhone: String,
    val customerAddress: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val carpets: List<CarpetItem> = emptyList(),
    val totalArea: Double = 0.0,
    val totalAmount: Long = 0L,
    val depositAmount: Long = 0L,
    val prepaidAmount: Long = 0L,
    val remainingAmount: Long = 0L,
    val discountAmount: Long = 0L,
    val taxAmount: Long = 0L,
    val finalPayable: Long = 0L,
    val paymentMethod: PaymentMethod = PaymentMethod.UNPAID,
    val paymentStatus: PaymentStatus = PaymentStatus.UNPAID,
    val stage: WashStage = WashStage.REGISTERED,
    val driverId: String? = null,
    val driverName: String? = null,
    val rackCode: String? = null,
    val cleanRackCode: String? = null,
    val returnReason: String? = null,
    val customerSignatureUrl: String? = null,
    val officeSettled: Boolean = false,
    val officeSettledAt: String? = null,
    val pickupDate: String = "",
    val deliveryDate: String = "",
    val createdAt: String = "",
    val updatedAt: String = "",
    val notes: String = "",
    val smsSentHistory: List<String> = emptyList(),
    val invoiceUrl: String? = null
)

data class Driver(
    val id: String,
    val name: String,
    val phone: String,
    val vehiclePlate: String = "",
    val vehicleModel: String = "",
    val appStatus: String = "active",
    val currentLat: Double = 0.0,
    val currentLng: Double = 0.0,
    val speedKmh: Int = 0,
    val isOnline: Boolean = false,
    val lastLocationEpochMs: Long = 0L,
    val lastLocationLabel: String = "",
    val headingDeg: Float = 0f,
    val secondaryId: String = ""
)

data class DriverOfficeSettlement(
    val id: String,
    val driverId: String,
    val driverName: String,
    val date: String,
    val totalCash: Long,
    val totalPos: Long,
    val totalCardToCard: Long,
    val totalOnline: Long,
    val totalAmount: Long,
    val ordersCount: Int,
    val returnedOrdersCount: Int,
    val orderIds: List<String>,
    val status: SettlementStatus,
    val createdAt: String,
    val approvedAt: String? = null,
    val notes: String? = null
)

data class ServiceTariffItem(
    val id: String,
    val name: String,
    val category: String,
    val categoryLabel: String,
    val pricingType: String = "per_square_meter",
    val unit: String = "مترمربع",
    val rate: Long = 0L,
    val description: String = "",
    val minArea: Double? = null,
    val isActive: Boolean = true,
    val isPopular: Boolean = false
)

data class Customer(
    val id: String,
    val subscriptionCode: String,
    val name: String,
    val phone: String,
    val address: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val notes: String = "",
    val createdAt: String = "",
    val ordersCount: Int = 0,
    val totalSpent: Long = 0L
)

data class WorkshopSettings(
    val id: String = "main",
    val name: String = "کارگاه قالیشویی",
    val city: String = "",
    val address: String = "",
    val phones: List<String> = emptyList(),
    val lat: Double = 35.7219,
    val lng: Double = 51.3347,
    val neshanApiKey: String? = null,
    val orderCodePrefix: String = "ZM",
    val orderCodeStartNumber: Int = 1001,
    val orderCodeIncludeYear: Boolean = true,
    val customerCodePrefix: String = "ZM",
    val customerCodeStartNumber: Int = 800,
    /** دامنه‌ی اختصاصی پنل این کارگاه (workshop_settings.panel_base_url) برای ساخت لینک فاکتور مشتری */
    val panelBaseUrl: String = ""
)

data class NeshanCandidate(
    val title: String,
    val address: String,
    val neighbourhood: String = "",
    val lat: Double,
    val lng: Double,
    val similarityPercent: Int? = null,
    val distanceKm: Double? = null,
    val extractedAddress: String = "",
    val matchReason: String = "",
    val confidence: String = ""
)

data class ManagerSession(
    val accessToken: String,
    val refreshToken: String,
    val email: String,
    val userId: String,
    val expiresAtEpochSec: Long
)

data class ChatMessage(
    val id: String,
    val sender: String,
    val senderName: String = "",
    val driverId: String? = null,
    val text: String,
    val timestampLabel: String = "",
    val createdAt: String = "",
    val imageUrl: String? = null,
    val isVoice: Boolean = false,
    val audioDuration: Int? = null,
    val locationLat: Double? = null,
    val locationLng: Double? = null,
    val locationLabel: String? = null
) {
    val isFromOffice: Boolean
        get() = sender != "driver"
}

data class PanelSubscriptionState(
    val locked: Boolean = false,
    val reason: String? = null,
    val expiresAt: String? = null,
    val message: String? = null
)

data class SmsTemplateParam(val name: String, val valueTemplate: String)

data class SmsTemplate(
    val id: String,
    val stageKey: String,
    val isAutoSend: Boolean,
    val messagePattern: String,
    val templateId: String?,
    val parameters: List<SmsTemplateParam>
)

data class InventoryItem(
    val id: String,
    val name: String,
    val currentStock: Double,
    val usagePerMeter: Double
)
