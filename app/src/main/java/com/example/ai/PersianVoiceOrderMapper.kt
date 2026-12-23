package com.example.ai

import com.example.call.CustomerCallCache
import com.example.data.model.CarpetItem
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.PaymentMethod
import com.example.data.model.ServiceTariffItem
import com.example.utils.FarsiUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

object PersianVoiceOrderMapper {

    private val defaultCarpetCatalog = listOf(
        "ماشینی 700 شانه" to 45000L,
        "ماشینی 1200 شانه" to 55000L,
        "ماشینی 1500 شانه" to 65000L,
        "دستبافت کاشان" to 120000L,
        "دستبافت تبریز" to 140000L,
        "دستبافت ابریشم قم" to 220000L,
        "موکت و گلیم" to 35000L,
        "فرش بلژیکی و فانتزی" to 50000L
    )

    private val defaultServices = listOf(
        "شستشوی عادی",
        "اعلاشویی و نانو",
        "لکه‌بری تخصصی",
        "رفوگری و ترمیمی",
        "شیرازه دوزی"
    )

    fun parseVoiceOrderResponseJson(rawJson: String): VoiceOrderExtraction {
        val root = JSONObject(rawJson)

        val carpetsJson = root.optJSONArray("carpets") ?: JSONArray()
        val carpets = buildList {
            for (i in 0 until carpetsJson.length()) {
                val item = carpetsJson.optJSONObject(i) ?: continue
                val servicesJson = item.optJSONArray("serviceHints") ?: JSONArray()
                val services = buildList {
                    for (j in 0 until servicesJson.length()) {
                        val s = servicesJson.optString(j).trim()
                        if (s.isNotBlank()) add(s)
                    }
                }
                add(
                    VoiceCarpetExtraction(
                        carpetTypeHint = item.optString("carpetTypeHint").trim(),
                        lengthMeters = item.optDouble("lengthMeters", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
                        widthMeters = item.optDouble("widthMeters", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
                        areaSqm = item.optDouble("areaSqm", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
                        quantity = item.optInt("quantity", 1).coerceIn(1, 20),
                        serviceHints = services,
                        hasStain = item.optBoolean("hasStain", false),
                        stainDetails = item.optString("stainDetails").trim(),
                        notes = item.optString("notes").trim()
                    )
                )
            }
        }

        val warningsJson = root.optJSONArray("confidenceWarnings") ?: JSONArray()
        val warnings = buildList {
            for (i in 0 until warningsJson.length()) {
                val w = warningsJson.optString(i).trim()
                if (w.isNotBlank()) add(w)
            }
        }

        return VoiceOrderExtraction(
            transcript = root.optString("transcript").trim(),
            customerName = root.optString("customerName").trim(),
            customerPhone = root.optString("customerPhone").trim(),
            useLatestIncomingCall = root.optBoolean("useLatestIncomingCall", false),
            customerAddress = root.optString("customerAddress").trim(),
            subscriptionCode = root.optString("subscriptionCode").trim(),
            carpets = carpets,
            pickupDate = root.optString("pickupDate").trim(),
            deliveryDate = root.optString("deliveryDate").trim(),
            discountAmount = root.optLong("discountAmount", 0L).coerceAtLeast(0L),
            depositAmount = root.optLong("depositAmount", 0L).coerceAtLeast(0L),
            paymentMethodKey = root.optString("paymentMethodKey", "unpaid").trim(),
            driverNameHint = root.optString("driverNameHint").trim(),
            notes = root.optString("notes").trim(),
            confidenceWarnings = warnings
        )
    }

    fun mapToOrderPrefill(
        extraction: VoiceOrderExtraction,
        tariffs: List<ServiceTariffItem>,
        customers: List<Customer>,
        drivers: List<Driver>,
        defaultPickupJalali: String = FarsiUtils.getCurrentJalaliDate(),
        defaultDeliveryJalali: String = FarsiUtils.getCurrentJalaliDate(3),
        latestIncomingPhone: String? = null
    ): VoiceOrderPrefill {
        val activeTariffs = tariffs.filter { it.isActive }
        val carpetCatalog = activeTariffs.filter {
            it.category.contains("carpet", ignoreCase = true) ||
                it.category.contains("wash", ignoreCase = true) ||
                it.unit.contains("متر")
        }.map { it.name to it.rate }.ifEmpty { defaultCarpetCatalog }

        val serviceOptions = activeTariffs.filter {
            it.category.contains("service", ignoreCase = true) ||
                it.category.contains("repair", ignoreCase = true) ||
                it.category.contains("extra", ignoreCase = true)
        }.map { it.name }.ifEmpty { defaultServices }

        val normalizedExplicitPhone = normalizeIranianPhoneInput(extraction.customerPhone)
        val requestedLatestCall = extraction.useLatestIncomingCall ||
            OfflinePersianOrderNlu.containsLatestCallCue(extraction.transcript)
        val normalizedLatestPhone = if (normalizedExplicitPhone.isBlank() && requestedLatestCall) {
            normalizeIranianPhoneInput(latestIncomingPhone.orEmpty())
        } else {
            ""
        }
        val normalizedPhone = normalizedExplicitPhone.ifBlank { normalizedLatestPhone }
        val normalizedSub = FarsiUtils.toEnglishDigits(extraction.subscriptionCode).trim()
        val cleanedName = stripCustomerHonorifics(normalizePersianSpacing(extraction.customerName))
        val cleanedAddress = normalizePersianSpacing(extraction.customerAddress)

        // Match existing customer by phone -> subscription code -> unambiguous name match
        val matchedCustomer = findMatchingCustomer(
            customers = customers,
            phone = normalizedPhone,
            subscriptionCode = normalizedSub,
            name = cleanedName
        )

        val finalName = cleanedName.ifBlank {
            stripCustomerHonorifics(normalizePersianSpacing(matchedCustomer?.name.orEmpty()))
        }
        val finalPhone = normalizedPhone.ifBlank {
            normalizeIranianPhoneInput(matchedCustomer?.phone.orEmpty())
        }
        val finalAddress = cleanedAddress.ifBlank { matchedCustomer?.address.orEmpty() }
        val finalSubCode = normalizedSub.ifBlank { matchedCustomer?.subscriptionCode.orEmpty() }

        val rawCarpets = extraction.carpets.ifEmpty {
            listOf(VoiceCarpetExtraction(carpetTypeHint = carpetCatalog.first().first, lengthMeters = 4.0, widthMeters = 3.0))
        }

        val mappedCarpets = buildList {
            for (c in rawCarpets) {
                val (matchedType, unitPrice) = resolveCarpetTypeAndRate(c.carpetTypeHint, carpetCatalog)
                val (len, wid) = resolveCarpetDimensions(c)
                val area = (Math.round(len * wid * 100.0) / 100.0)
                val resolvedServices = resolveServices(c.serviceHints, serviceOptions)
                val stainFlag = c.hasStain || c.stainDetails.isNotBlank() ||
                    resolvedServices.any { it.contains("لکه") }
                val totalPrice = (area * unitPrice).roundToLong()

                repeat(c.quantity.coerceIn(1, 20)) {
                    add(
                        CarpetItem(
                            id = UUID.randomUUID().toString(),
                            carpetType = matchedType,
                            length = len,
                            width = wid,
                            area = area,
                            services = resolvedServices,
                            notes = normalizePersianSpacing(c.notes),
                            hasStain = stainFlag,
                            stainDetails = normalizePersianSpacing(c.stainDetails),
                            unitPricePerMeter = unitPrice,
                            totalPrice = totalPrice
                        )
                    )
                }
            }
        }

        val resolvedPickup = normalizeJalaliDateOrFallback(extraction.pickupDate, defaultPickupJalali)
        val resolvedDelivery = normalizeJalaliDateOrFallback(extraction.deliveryDate, defaultDeliveryJalali)
        val resolvedPayment = resolvePaymentMethod(extraction.paymentMethodKey)
        val resolvedDriver = findMatchingDriver(drivers, extraction.driverNameHint)

        val warnings = extraction.confidenceWarnings.toMutableList()
        if (requestedLatestCall && normalizedExplicitPhone.isBlank() && finalPhone.isBlank()) {
            warnings.add("درخواست «آخرین تماس» ثبت شد، اما شماره‌ای از تاریخچه تماس دریافت نشد؛ از دکمه «از تماس ورودی» یا به‌صورت دستی وارد کنید.")
        } else if (requestedLatestCall && normalizedLatestPhone.isNotBlank()) {
            warnings.removeAll { it.contains("نام یا شماره تماس") }
            warnings.removeAll { it.contains("آدرس مشتری مشخص نبود") && finalAddress.isNotBlank() }
        }
        if (finalPhone.isNotBlank() && finalPhone.startsWith("09") && finalPhone.length != 11) {
            warnings.add("شماره موبایل تشخیص‌داده‌شده (${FarsiUtils.toFarsiDigits(finalPhone)}) ۱۱ رقم نیست؛ لطفاً بررسی کنید.")
        }
        if (matchedCustomer != null) {
            warnings.add("مشترک قبلی «${matchedCustomer.name}» یافت شد و اطلاعات تکمیلی از پرونده مشتری جایگذاری شد.")
        }

        val mergedNotes = buildString {
            val base = normalizePersianSpacing(extraction.notes)
            if (base.isNotBlank()) append(base)
            val carpetNotes = rawCarpets.mapNotNull { normalizePersianSpacing(it.notes).takeIf { n -> n.isNotBlank() } }.distinct()
            if (carpetNotes.isNotEmpty()) {
                if (isNotEmpty()) append(" | ")
                append(carpetNotes.joinToString("، "))
            }
        }

        return VoiceOrderPrefill(
            transcript = extraction.transcript,
            customerName = finalName,
            customerPhone = finalPhone,
            useLatestIncomingCall = requestedLatestCall,
            customerAddress = finalAddress,
            subscriptionCode = finalSubCode,
            lat = matchedCustomer?.lat,
            lng = matchedCustomer?.lng,
            matchedCustomerName = matchedCustomer?.name,
            carpets = mappedCarpets,
            pickupDate = resolvedPickup,
            deliveryDate = resolvedDelivery,
            discountAmount = extraction.discountAmount.coerceAtLeast(0L),
            depositAmount = extraction.depositAmount.coerceAtLeast(0L),
            paymentMethod = resolvedPayment,
            assignedDriver = resolvedDriver,
            notes = mergedNotes,
            warnings = warnings.distinct()
        )
    }

    internal fun stripCustomerHonorifics(rawName: String): String {
        var current = normalizePersianSpacing(rawName).replace('\u200c', ' ').trim()
        if (current.isBlank()) return ""
        val multiWordPrefixes = listOf(
            "جناب آقای", "جناب آقا", "سرکار خانم", "سرکار خانوم",
            "حاج آقای", "حاج آقا", "حاجی آقا", "حاج خانم", "حاج خانوم",
            "استاد گرامی", "مهندس آقای", "دکتر آقای"
        )
        val singleWordPrefixes = setOf(
            "آقای", "آقا", "خانم", "خانوم", "بانو",
            "جناب", "سرکار", "مهندس", "دکتر", "استاد", "حاج", "حاجی", "آق"
        )
        var changed = true
        while (changed && current.isNotBlank()) {
            changed = false
            for (prefix in multiWordPrefixes) {
                if (current.startsWith("$prefix ")) {
                    val rest = current.removePrefix(prefix).trim()
                    if (rest.length >= 2) {
                        current = rest
                        changed = true
                        break
                    }
                }
            }
            if (changed) continue
            val firstSpace = current.indexOf(' ')
            if (firstSpace > 0) {
                val firstWord = current.substring(0, firstSpace).trim()
                val rest = current.substring(firstSpace + 1).trim()
                if (firstWord in singleWordPrefixes && rest.length >= 2) {
                    current = rest
                    changed = true
                }
            }
        }
        return current.trim()
    }

    internal fun normalizeIranianPhoneInput(raw: String): String {
        val digitsOnly = FarsiUtils.toEnglishDigits(raw)
            .filter { it.isDigit() || it == '+' }
        if (digitsOnly.isBlank()) return ""
        return when {
            digitsOnly.startsWith("+98") && digitsOnly.length >= 4 -> "0" + digitsOnly.substring(3)
            digitsOnly.startsWith("0098") && digitsOnly.length >= 5 -> "0" + digitsOnly.substring(4)
            digitsOnly.startsWith("98") && digitsOnly.length >= 10 && !digitsOnly.startsWith("0") -> "0" + digitsOnly.substring(2)
            digitsOnly.startsWith("9") && digitsOnly.length == 10 -> "0$digitsOnly"
            else -> digitsOnly.removePrefix("+")
        }
    }

    internal fun normalizePersianSpacing(raw: String): String {
        return raw.trim()
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace(Regex("\\s+"), " ")
    }

    private fun findMatchingCustomer(
        customers: List<Customer>,
        phone: String,
        subscriptionCode: String,
        name: String
    ): Customer? {
        if (customers.isEmpty()) return null
        if (phone.isNotBlank()) {
            customers.firstOrNull { CustomerCallCache.phonesMatch(it.phone, phone) }?.let { return it }
        }
        if (subscriptionCode.isNotBlank()) {
            customers.firstOrNull {
                FarsiUtils.toEnglishDigits(it.subscriptionCode).equals(subscriptionCode, ignoreCase = true)
            }?.let { return it }
        }
        if (name.length >= 3) {
            val cleanTarget = normalizePersianSpacing(name).lowercase()
            val exactMatches = customers.filter {
                normalizePersianSpacing(it.name).lowercase() == cleanTarget
            }
            if (exactMatches.size == 1) return exactMatches.first()
        }
        return null
    }

    internal fun resolveCarpetTypeAndRate(
        hint: String,
        catalog: List<Pair<String, Long>>
    ): Pair<String, Long> {
        val normalized = normalizePersianSpacing(FarsiUtils.toEnglishDigits(hint)).lowercase()
        if (normalized.isBlank()) return catalog.first()

        catalog.firstOrNull { (name, _) ->
            normalizePersianSpacing(FarsiUtils.toEnglishDigits(name)).lowercase() == normalized
        }?.let { return it }

        catalog.firstOrNull { (name, _) ->
            val n = normalizePersianSpacing(FarsiUtils.toEnglishDigits(name)).lowercase()
            n.contains(normalized) || normalized.contains(n)
        }?.let { return it }

        val keywordGroups = listOf(
            listOf("ابریشم", "گل ابریشم"),
            listOf("تبریز"),
            listOf("کاشان", "دستباف", "دستبافت"),
            listOf("1500", "۱۵۰۰"),
            listOf("1200", "۱۲۰۰", "1000", "۱۰۰۰"),
            listOf("700", "۷۰۰", "500", "۵۰۰", "ماشینی"),
            listOf("موکت", "گلیم", "پلاس", "نمد", "جاجیم"),
            listOf("بلژیک", "فانتزی", "مدرن", "شگی", "ترک")
        )
        for (group in keywordGroups) {
            if (group.any { normalized.contains(it) }) {
                catalog.firstOrNull { (name, _) ->
                    val n = normalizePersianSpacing(FarsiUtils.toEnglishDigits(name)).lowercase()
                    group.any { n.contains(it) }
                }?.let { return it }
            }
        }
        return catalog.first()
    }

    internal fun resolveCarpetDimensions(c: VoiceCarpetExtraction): Pair<Double, Double> {
        if (c.lengthMeters > 0.0 && c.widthMeters > 0.0) {
            return c.lengthMeters to c.widthMeters
        }
        val hintLower = normalizePersianSpacing(FarsiUtils.toEnglishDigits(c.carpetTypeHint + " " + c.notes)).lowercase()
        val area = c.areaSqm
        return when {
            area > 0.0 && abs(area - 12.0) <= 0.6 -> 4.0 to 3.0
            area > 0.0 && abs(area - 9.0) <= 0.6 -> 3.5 to 2.5
            area > 0.0 && abs(area - 6.0) <= 0.6 -> 3.0 to 2.0
            area > 0.0 && abs(area - 4.0) <= 0.5 -> 2.5 to 1.5
            area > 0.0 && abs(area - 3.0) <= 0.4 -> 2.0 to 1.5
            hintLower.contains("کناره") || hintLower.contains("راهرو") -> 3.0 to 1.0
            area > 0.0 -> {
                val defaultWidth = if (area >= 6.0) 2.5 else 1.5
                val computedLen = Math.round((area / defaultWidth) * 100.0) / 100.0
                computedLen to defaultWidth
            }
            c.lengthMeters > 0.0 -> c.lengthMeters to 2.0
            c.widthMeters > 0.0 -> 3.0 to c.widthMeters
            else -> 4.0 to 3.0
        }
    }

    internal fun resolveServices(
        hints: List<String>,
        serviceOptions: List<String>
    ): List<String> {
        if (hints.isEmpty()) return listOf(serviceOptions.first())
        val matched = mutableListOf<String>()
        for (rawHint in hints) {
            val h = normalizePersianSpacing(rawHint).lowercase()
            val direct = serviceOptions.firstOrNull { opt ->
                val o = normalizePersianSpacing(opt).lowercase()
                o == h || o.contains(h) || h.contains(o)
            }
            if (direct != null) {
                matched.add(direct)
                continue
            }
            val aliasTarget = when {
                h.contains("اعلا") || h.contains("نانو") || h.contains("ویژه") || h.contains("ضدعفونی") ->
                    serviceOptions.firstOrNull { it.contains("اعلا") || it.contains("نانو") }
                h.contains("لکه") || h.contains("شستشوی لکه") || h.contains("چربی") || h.contains("خشکشویی") ->
                    serviceOptions.firstOrNull { it.contains("لکه") }
                h.contains("رفو") || h.contains("ترمیم") || h.contains("پارگی") || h.contains("سوخت") ->
                    serviceOptions.firstOrNull { it.contains("رفو") || it.contains("ترمیم") }
                h.contains("شیرازه") || h.contains("ریشه") || h.contains("دور") ->
                    serviceOptions.firstOrNull { it.contains("شیرازه") || it.contains("ریشه") }
                else -> serviceOptions.firstOrNull { it.contains("عادی") }
            }
            if (aliasTarget != null) matched.add(aliasTarget)
        }
        return matched.distinct().ifEmpty { listOf(serviceOptions.first()) }
    }

    internal fun resolvePaymentMethod(key: String): PaymentMethod {
        val k = normalizePersianSpacing(key).lowercase()
        return when {
            k == "cash" || k.contains("نقد") -> PaymentMethod.CASH
            k == "pos" || k.contains("پوز") || k.contains("کارتخوان") || k.contains("دستگاه") -> PaymentMethod.POS
            k == "card_to_card" || k.contains("کارت به کارت") || k.contains("انتقال") -> PaymentMethod.CARD_TO_CARD
            k == "online" || k.contains("آنلاین") || k.contains("اینترنت") || k.contains("لینک") -> PaymentMethod.ONLINE
            else -> PaymentMethod.UNPAID
        }
    }

    internal fun findMatchingDriver(drivers: List<Driver>, hint: String): Driver? {
        val clean = normalizePersianSpacing(hint).lowercase()
        if (clean.isBlank() || drivers.isEmpty()) return null
        drivers.firstOrNull { normalizePersianSpacing(it.name).lowercase() == clean }?.let { return it }
        drivers.firstOrNull {
            val dn = normalizePersianSpacing(it.name).lowercase()
            dn.contains(clean) || clean.contains(dn)
        }?.let { return it }
        val hintTokens = clean.split(" ").filter { it.length >= 2 }
        return drivers.firstOrNull { drv ->
            val dn = normalizePersianSpacing(drv.name).lowercase()
            hintTokens.any { token -> dn.contains(token) }
        }
    }

    private fun normalizeJalaliDateOrFallback(raw: String, fallback: String): String {
        val eng = FarsiUtils.toEnglishDigits(raw).trim()
        val match = Regex("(\\d{4})/(\\d{1,2})/(\\d{1,2})").find(eng) ?: return fallback
        val y = match.groupValues[1]
        val m = match.groupValues[2].padStart(2, '0')
        val d = match.groupValues[3].padStart(2, '0')
        return "$y/$m/$d"
    }
}
