package com.example.ai

import com.example.data.model.Driver
import com.example.data.model.ServiceTariffItem
import com.example.utils.FarsiUtils
import java.util.Calendar

object OfflinePersianOrderNlu {

    private val numberUnitWords = mapOf(
        "صفر" to 0L,
        "یک" to 1L, "یه" to 1L, "یکی" to 1L,
        "دو" to 2L,
        "سه" to 3L,
        "چهار" to 4L, "چار" to 4L,
        "پنج" to 5L,
        "شش" to 6L, "شیش" to 6L,
        "هفت" to 7L, "هف" to 7L,
        "هشت" to 8L, "هش" to 8L,
        "نه" to 9L,
        "ده" to 10L,
        "یازده" to 11L,
        "دوازده" to 12L,
        "سیزده" to 13L,
        "چهارده" to 14L,
        "پانزده" to 15L, "پونزده" to 15L,
        "شانزده" to 16L, "شونزده" to 16L,
        "هفده" to 17L, "هفده‌تا" to 17L,
        "هجده" to 18L, "هژده" to 18L,
        "نوزده" to 19L,
        "بیست" to 20L,
        "سی" to 30L,
        "چهل" to 40L, "چل" to 40L,
        "پنجاه" to 50L,
        "شصت" to 60L,
        "هفتاد" to 70L,
        "هشتاد" to 80L,
        "نود" to 90L,
        "صد" to 100L, "یکصد" to 100L,
        "دویست" to 200L, "دویس" to 200L,
        "سیصد" to 300L,
        "چهارصد" to 400L, "چارصد" to 400L,
        "پانصد" to 500L, "پونصد" to 500L,
        "ششصد" to 600L, "شیشصد" to 600L,
        "هفتصد" to 700L,
        "هشتصد" to 800L,
        "نهصد" to 900L
    )

    private val latestCallCues = listOf(
        "آخرین تماس ورودی", "آخرین تماس", "اخرین تماس",
        "تماس آخر", "تماس اخر", "تماس آخری",
        "تماس اخیر", "اخیرترین تماس",
        "همین تماس", "تماس الان", "تماس فعلی",
        "آخرین شماره", "شماره آخر", "شماره تماس آخر"
    )

    private val honorificWords = setOf(
        "آقای", "آقا", "خانم", "خانوم", "بانو",
        "سرکار", "جناب", "مهندس", "دکتر", "استاد", "حاج", "حاجی", "آق"
    )

    private val nextWordContextualConnectors = setOf("به", "با", "در", "از", "برای")

    private val addressTriggerWords = setOf(
        "آدرس", "نشانی", "سمت", "محدوده", "محله", "منطقه",
        "خیابان", "خیابون", "بلوار", "کوچه", "میدان", "میدون", "شهرک", "فاز", "انتهای", "نبش"
    )

    private val stopMarkersForCustomerAndAddress = listOf(
        "شماره", "موبایل", "تلفن", "صفر", "نهصد", "کد اشتراک", "کد", "اشتراک",
        "آخرین", "تماس", "همین", "اخیر",
        "آدرس", "نشانی", "سمت", "محدوده", "محله", "منطقه",
        "خیابان", "خیابون", "بلوار", "کوچه", "میدان", "میدون", "شهرک", "فاز", "جاده", "پلاک",
        "تخته", "فرش", "قالی", "قالیچه", "موکت", "گلیم", "کناره", "پادری", "متری",
        "شستشو", "اعلاشویی", "اعلا", "نانو", "لکه", "رفو", "شیرازه",
        "بیعانه", "پیش پرداخت", "تخفیف", "کارتخوان", "پوز", "کارت به کارت",
        "نقدی", "نقد", "آنلاین", "تحویل", "جمع آوری", "سفیر", "راننده", "توضیحات", "یادداشت"
    )

    fun containsLatestCallCue(rawText: String): Boolean {
        if (rawText.isBlank()) return false
        val normalized = normalizeInput(rawText)
        return latestCallCues.any { normalized.contains(it) }
    }

    fun parse(
        rawTranscript: String,
        tariffs: List<ServiceTariffItem>,
        drivers: List<Driver>
    ): VoiceOrderExtraction {
        val cleanOriginal = rawTranscript.trim()
        val normalized = normalizeInput(cleanOriginal)

        val phone = extractPhone(normalized)
        val useLatestIncomingCall = phone.isBlank() && containsLatestCallCue(normalized)
        val subCode = extractSubscriptionCode(normalized)
        val customerName = extractCustomerName(normalized)
        val address = extractAddress(normalized)
        val (pickupDate, deliveryDate) = extractDates(normalized)
        val depositAmount = extractFinancialAmount(normalized, listOf("بیعانه", "پیش پرداخت", "علی الحساب"))
        val discountAmount = extractFinancialAmount(normalized, listOf("تخفیف"))
        val paymentKey = extractPaymentMethodKey(normalized)
        val driverHint = extractDriverHint(normalized, drivers)
        val carpetSource = buildCleanCarpetCorpus(normalized, address, customerName, phone)
        val carpets = extractCarpets(carpetSource, tariffs)
        val notes = extractNotes(normalized)

        val warnings = mutableListOf<String>()
        if (customerName.isBlank() && phone.isBlank() && !useLatestIncomingCall && subCode.isBlank()) {
            warnings.add("نام یا شماره تماس مشتری در جمله تشخیص داده نشد؛ لطفاً در فرم بررسی کنید.")
        }
        if (address.isBlank() && phone.isBlank() && !useLatestIncomingCall && subCode.isBlank()) {
            warnings.add("آدرس مشتری مشخص نبود؛ در صورت نیاز دستی یا از نقشه انتخاب کنید.")
        }

        return VoiceOrderExtraction(
            transcript = cleanOriginal,
            customerName = customerName,
            customerPhone = phone,
            useLatestIncomingCall = useLatestIncomingCall,
            customerAddress = address,
            subscriptionCode = subCode,
            carpets = carpets,
            pickupDate = pickupDate,
            deliveryDate = deliveryDate,
            discountAmount = discountAmount,
            depositAmount = depositAmount,
            paymentMethodKey = paymentKey,
            driverNameHint = driverHint,
            notes = notes,
            confidenceWarnings = warnings
        )
    }

    internal fun normalizeInput(raw: String): String {
        return FarsiUtils.toEnglishDigits(raw)
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace('\u200c', ' ')
            .replace("پيش‌پرداخت", "پیش پرداخت")
            .replace("پیش‌پرداخت", "پیش پرداخت")
            .replace("پس‌فردا", "پس فردا")
            .replace("لکه‌بری", "لکه بری")
            .replace("لکه‌گیری", "لکه گیری")
            .replace("اعلاشویی", "اعلا شویی")
            .replace("کارت‌خوان", "کارتخوان")
            .replace("کارت‌به‌کارت", "کارت به کارت")
            .replace("اخرین تماس", "آخرین تماس")
            .replace("تماس اخر", "تماس آخر")
            .replace("آدرسش", "آدرس")
            .replace("ادرس", "آدرس")
            .replace("نشانی‌اش", "نشانی")
            .replace("شمارش", "شماره")
            .replace("شماره‌اش", "شماره")
            .replace(Regex("(?<=^|\\s)خانوم(?=\\s|$|[،؛.])"), "خانم")
            .replace("سه تخته", "3 تخته")
            .replace("دو تخته", "2 تخته")
            .replace("یک تخته", "1 تخته")
            .replace("یه تخته", "1 تخته")
            .replace(Regex("(?<=^|\\s)(?:یه|یک)\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "1 تا")
            .replace(Regex("(?<=^|\\s)دو\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "2 تا")
            .replace(Regex("(?<=^|\\s)سه\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "3 تا")
            .replace(Regex("(?<=^|\\s)(?:چهار\\s*(?:تا|دونه|عدد)|چارتا)(?=\\s|$|[،؛.])"), "4 تا")
            .replace(Regex("(?<=^|\\s)پنج\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "5 تا")
            .replace(Regex("(?<=^|\\s)(?:شش|شیش)\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "6 تا")
            .replace(Regex("(?<=^|\\s)هفت\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "7 تا")
            .replace(Regex("(?<=^|\\s)هشت\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "8 تا")
            .replace(Regex("(?<=^|\\s)نه\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "9 تا")
            .replace(Regex("(?<=^|\\s)ده\\s*(?:تا|دونه|عدد)(?=\\s|$|[،؛.])"), "10 تا")
            .replace("دوتا", "2 تا")
            .replace("سه تا", "3 تا")
            .replace("چهار تا", "4 تا")
            .replace("پنج تا", "5 تا")
            .replace("یک جفت", "2 تخته")
            .replace("یه جفت", "2 تخته")
            .replace("پانزده متری", "15 متری")
            .replace("پونزده متری", "15 متری")
            .replace("دوازده متری", "12 متری")
            .replace("نه متری", "9 متری")
            .replace("هشت متری", "8 متری")
            .replace("هفت متری", "7 متری")
            .replace("شش متری", "6 متری")
            .replace("شیش متری", "6 متری")
            .replace("چهار متری", "4 متری")
            .replace("سه متری", "3 متری")
            .replace("هفتصد شانه", "700 شانه")
            .replace("هزار شانه", "1000 شانه")
            .replace("هزار و دویست شانه", "1200 شانه")
            .replace("هزار و پانصد شانه", "1500 شانه")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    internal fun extractPhone(normalized: String): String {
        // 1. Direct mobile/landline digits starting with +98 / 0098 / 09 / 9...
        val digitPattern = Regex("(?:\\+98|0098|0)?\\s*9[0-9\\s-]{9,13}")
        digitPattern.find(normalized)?.let { m ->
            val rawMatch = m.value.trim()
            val digitsWithPlus = rawMatch.filter { it.isDigit() || it == '+' }
            val normalizedMobile = PersianVoiceOrderMapper.normalizeIranianPhoneInput(digitsWithPlus)
            if (normalizedMobile.startsWith("09") && normalizedMobile.length == 11) return normalizedMobile
            if (normalizedMobile.length in 10..11 && normalizedMobile.startsWith("0")) return normalizedMobile
        }

        // 2. Landline or non-mobile number with +98 / 0098 (e.g. +982188776655 -> 02188776655)
        val intlLandlinePattern = Regex("(?:\\+98|0098)[\\s-]*[1-8]\\d[\\s-]*\\d{7,8}")
        intlLandlinePattern.find(normalized)?.let { m ->
            val digitsWithPlus = m.value.filter { it.isDigit() || it == '+' }
            val normalizedLandline = PersianVoiceOrderMapper.normalizeIranianPhoneInput(digitsWithPlus)
            if (normalizedLandline.startsWith("0") && normalizedLandline.length in 9..11) {
                return normalizedLandline
            }
        }

        // 3. Spoken digit/number words starting with "صفر نهصد"
        val spokenMobileRegex = Regex("(?:صفر\\s+)?نهصد(?:\\s+و)?\\s+[^؛،.\\n]{4,100}")
        spokenMobileRegex.find(normalized)?.let { m ->
            val converted = convertSpokenDigitsSequence(m.value)
            if (converted.startsWith("09") && converted.length >= 10) {
                return converted.take(11)
            }
        }

        // 4. Local landline fallback e.g. 021xxxxxxxx or 051xxxxxxxx
        val landlinePattern = Regex("\\b0[1-8]\\d[\\s-]?\\d{7,8}\\b")
        landlinePattern.find(normalized)?.let {
            return it.value.filter { ch -> ch.isDigit() }
        }
        return ""
    }

    private fun convertSpokenDigitsSequence(fragment: String): String {
        val out = StringBuilder()
        val tokens = fragment.split(" ").filter { it.isNotBlank() && it != "و" }
        var acc = 0L
        var hasAcc = false
        for (tok in tokens) {
            if (tok.all { it.isDigit() }) {
                if (hasAcc) {
                    out.append(acc)
                    acc = 0L
                    hasAcc = false
                }
                out.append(tok)
                if (out.length >= 11) break
                continue
            }
            val num = numberUnitWords[tok]
            if (num != null) {
                if (num == 0L) {
                    if (hasAcc) {
                        out.append(acc)
                        acc = 0L
                        hasAcc = false
                    }
                    out.append("0")
                } else if (!hasAcc) {
                    acc = num
                    hasAcc = true
                } else {
                    val canCombine = when {
                        num >= 100L -> false
                        num >= 20L -> acc >= 100L && acc % 100L == 0L
                        else -> (acc % 100L == 0L) || (acc % 10L == 0L && (acc % 100L) >= 20L && num in 1L..9L)
                    }
                    if (canCombine) {
                        acc += num
                    } else {
                        out.append(acc)
                        acc = num
                    }
                }
            } else {
                if (hasAcc) {
                    out.append(acc)
                    acc = 0L
                    hasAcc = false
                }
                if (out.length >= 11) break
            }
        }
        if (hasAcc) out.append(acc)
        return out.toString()
    }

    private fun extractSubscriptionCode(normalized: String): String {
        val m = Regex("(?:کد\\s*اشتراک|اشتراک\\s*(?:شماره|کد)?|شماره\\s*پرونده|پرونده)\\s*(?:[:؛]?\\s*)([A-Za-z0-9-]+)").find(normalized)
        return m?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun extractCustomerName(normalized: String): String {
        val explicitOrderRegex = Regex(
            "(?:ثبت\\s+سفارش\\s+برای|ثبت\\s+سفارش|سفارش\\s+برای|سفارش|به\\s+نام|نام\\s+مشتری|مشتری)\\s+([\\u0600-\\u06FF]+(?:\\s+[\\u0600-\\u06FF]+){0,4})"
        )
        val honorificRegex = Regex(
            "(?:سرکار\\s+خانم|جناب\\s+آقای|جناب\\s+آقا|حاج\\s+آقای|حاج\\s+آقا|حاج\\s+خانم|آقای|آقا|خانم|بانو|جناب|مهندس|دکتر|استاد|حاجی|حاج)\\s+([\\u0600-\\u06FF]+(?:\\s+[\\u0600-\\u06FF]+){0,3})"
        )

        fun tryExtractFromMatches(matches: Sequence<MatchResult>, stripCommandPrefixes: Boolean): String {
            for (m in matches) {
                val precedingStart = (m.range.first - 16).coerceAtLeast(0)
                val contextBefore = normalized.substring(precedingStart, m.range.first)
                if (contextBefore.contains("سفیر") || contextBefore.contains("راننده")) continue

                var candidate = m.value.trim()
                if (stripCommandPrefixes) {
                    candidate = candidate.replace(
                        Regex("^(?:ثبت\\s+سفارش\\s+برای|ثبت\\s+سفارش|سفارش\\s+برای|سفارش|به\\s+نام|نام\\s+مشتری|مشتری)\\s+"),
                        ""
                    ).trim()
                }
                candidate = trimBeforeStopMarkers(candidate, honorificWords)
                val cleaned = PersianVoiceOrderMapper.stripCustomerHonorifics(candidate)
                if (cleaned.length >= 2 &&
                    stopMarkersForCustomerAndAddress.none { cleaned == it || cleaned.startsWith("$it ") } &&
                    honorificWords.none { cleaned == it }
                ) {
                    return cleaned
                }
            }
            return ""
        }

        tryExtractFromMatches(explicitOrderRegex.findAll(normalized), stripCommandPrefixes = true)
            .takeIf { it.isNotBlank() }?.let { return it }

        tryExtractFromMatches(honorificRegex.findAll(normalized), stripCommandPrefixes = false)
            .takeIf { it.isNotBlank() }?.let { return it }

        // Fallback: leading bare name immediately before "آخرین تماس" / "شماره" / "+98" / "09..."
        val bareLeadingRegex = Regex(
            "^([\\u0600-\\u06FF]{2,}(?:\\s+[\\u0600-\\u06FF]{2,}){0,2})\\s+(?=آخرین\\s+تماس|تماس\\s+آخر|تماس\\s+اخیر|شماره\\s+|موبایل\\s+|تلفن\\s+|(?:\\+98|0098|09)\\d)"
        )
        bareLeadingRegex.find(normalized)?.let { m ->
            val candidate = PersianVoiceOrderMapper.stripCustomerHonorifics(
                trimBeforeStopMarkers(m.groupValues[1], emptySet())
            )
            if (candidate.length >= 2 && stopMarkersForCustomerAndAddress.none { candidate == it }) {
                return candidate
            }
        }
        return ""
    }

    private fun trimBeforeStopMarkers(raw: String, keepPrefixes: Collection<String> = emptySet()): String {
        var cut = raw
        val punctIdx = cut.indexOfAny(charArrayOf('،', '؛', '.', '\n', '?', '؟'))
        if (punctIdx > 0) cut = cut.substring(0, punctIdx)

        val words = cut.split(" ").filter { it.isNotBlank() }
        val kept = mutableListOf<String>()
        for ((idx, w) in words.withIndex()) {
            val nextWord = words.getOrNull(idx + 1).orEmpty()
            val cleanWord = w.trim(':', '؛', '،', '.')
            if (idx == 0 && keepPrefixes.none { cleanWord == it } && stopMarkersForCustomerAndAddress.contains(cleanWord)) {
                break
            }
            if (idx > 0) {
                if (cleanWord.all { it.isDigit() } || stopMarkersForCustomerAndAddress.any { m -> cleanWord == m }) {
                    break
                }
                if (cleanWord in nextWordContextualConnectors &&
                    (nextWord in addressTriggerWords || stopMarkersForCustomerAndAddress.contains(nextWord))
                ) {
                    break
                }
                if (cleanWord == "یه" || cleanWord == "یک" || numberUnitWords.containsKey(cleanWord)) {
                    if (idx >= 2 || nextWord in setOf("تخته", "تا", "جفت", "فرش", "قالی", "قالیچه", "موکت", "گلیم", "کناره", "متری")) {
                        break
                    }
                }
            }
            kept.add(w)
        }
        return kept.joinToString(" ").trim()
    }

    private fun extractAddress(normalized: String): String {
        val explicitAddr = Regex("(?:به\\s+)?(?:آدرس|نشانی)\\s*[:؛]?\\s*([^؛\\n]+)").find(normalized)
        val areaAddr = if (explicitAddr == null) {
            Regex("(?:محدوده|سمت|منطقه)\\s*[:؛]?\\s*([^؛\\n]+)").find(normalized)
        } else null

        val rawSection = when {
            explicitAddr != null -> explicitAddr.groupValues[1]
            areaAddr != null -> areaAddr.groupValues[1]
            else -> {
                val streetCue = Regex(
                    "(?:^|\\s)((?:[\\u0600-\\u06FF]+\\s+){0,2}(?:خیابان|خیابون|بلوار|میدان|میدون|شهرک|فاز|محله|انتهای|نبش|کوچه|بزرگراه|اتوبان|جاده)\\s+[^؛\\n]+)"
                ).find(normalized)
                val matched = streetCue?.groupValues?.getOrNull(1)?.trim().orEmpty()
                matched.replace(Regex("^(?:به|در|از|شماره|موبایل|تلفن|مشتری|نام|آقای|آقا|خانم|بانو)\\s+"), "").trim()
            }
        }
        if (rawSection.isBlank()) return ""

        var cleaned = rawSection
        val carpetBoundaryRegex = Regex(
            "\\s+(?:\\d+\\s*(?:تا|تخته|عدد|جفت|متری|متر\\s*مربع)|" +
                "(?:یه|یک)\\s+(?:تخته|تا|جفت|فرش|قالی|قالیچه|موکت|گلیم|کناره|پادری|\\d+\\s*متری)|" +
                "(?:دو|سه|چهار|پنج)\\s+(?:تا|تخته|جفت|فرش|قالی|قالیچه|موکت|گلیم|کناره|\\d+\\s*متری)|" +
                "(?:تخته|فرش|قالی|قالیچه|موکت|گلیم|کناره|پادری)(?=\\s|$|[،؛.])|" +
                "\\d+(?:\\.\\d+)?\\s*(?:در|×|x)\\s*\\d+(?:\\.\\d+)?(?=\\s|$|[،؛.]))"
        )
        carpetBoundaryRegex.find(cleaned)?.let { m ->
            if (m.range.first > 2) cleaned = cleaned.substring(0, m.range.first)
        }

        val stopPhrases = listOf(
            "آخرین تماس", "تماس آخر", "تماس اخیر", "همین تماس",
            "با شماره", "شماره تماس", "شماره ", "موبایل ", "تلفن ", "کد اشتراک", "اشتراک ",
            "بیعانه", "پیش پرداخت", "تخفیف", "کارتخوان", "پوز", "کارت به کارت",
            "نقدی", "آنلاین", "تحویل", "جمع آوری", "سفیر ", "راننده ", "توضیحات", "یادداشت"
        )
        for (marker in stopPhrases) {
            val idx = cleaned.indexOf(marker)
            if (idx > 2) cleaned = cleaned.substring(0, idx)
        }
        cleaned = cleaned
            .replace(Regex("(?:\\+98|0098|0)?\\s*9\\d[\\d\\s-]{8,12}"), " ")
            .replace(Regex("(?:\\+98|0098|0)\\s*[1-8]\\d[\\d\\s-]{7,9}"), " ")
            .replace(Regex("\\s*[،,;]+\\s*$"), "")
            .replace(Regex("\\s+(?:و|با)\\s*$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned
    }

    private fun buildCleanCarpetCorpus(
        normalized: String,
        address: String,
        customerName: String,
        phone: String
    ): String {
        var corpus = normalized
        if (address.length >= 5) {
            val normAddr = normalizeInput(address)
            if (normAddr.length >= 5 && corpus.contains(normAddr)) {
                corpus = corpus.replace(normAddr, " | ")
            }
        }
        if (customerName.length >= 3) {
            corpus = corpus.replace(Regex("(?:آقای|خانم|آقا|بانو)?\\s*${Regex.escape(customerName)}"), " ")
        }
        if (phone.length >= 8) {
            corpus = corpus.replace(phone, " ")
        }
        return corpus.replace(Regex("\\s+"), " ").trim()
    }

    internal fun extractFinancialAmount(normalized: String, keywords: List<String>): Long {
        for (kw in keywords) {
            val regex = Regex("$kw\\s*(?:مبلغ|حدود|به مبلغ)?\\s*([\\u0600-\\u06FF0-9.,\\s]{1,35}?)(?=\\s*(?:تومان|تومن|ریال|کارتخوان|پوز|کارت به کارت|نقد|آنلاین|تحویل|با |؛|،|$))")
            val match = regex.find(normalized) ?: continue
            val phrase = match.groupValues[1].trim()
            val parsed = parsePersianMoneyPhrase(phrase, normalized.substring(match.range.first, (match.range.last + 12).coerceAtMost(normalized.length)))
            if (parsed > 0L) return parsed
        }
        return 0L
    }

    internal fun parsePersianMoneyPhrase(phrase: String, contextWindow: String): Long {
        val clean = normalizeInput(phrase)
            .replace(",", "")
            .replace("،", "")
            .trim()
        if (clean.isBlank()) return 0L

        val hasMillion = clean.contains("میلیون") || clean.contains("ملیون") || contextWindow.contains("میلیون")
        val hasHezar = clean.contains("هزار") || contextWindow.contains("هزار")
        val isRial = contextWindow.contains("ریال")

        val baseVal = parseSpokenAmountValue(clean)
        if (baseVal <= 0L) return 0L

        var amount = when {
            hasMillion && baseVal < 1000L -> baseVal * 1_000_000L
            hasHezar && baseVal < 10_000L -> baseVal * 1_000L
            !hasHezar && !hasMillion && !isRial && baseVal in 10L..999L -> baseVal * 1_000L
            else -> baseVal
        }
        if (isRial && amount >= 10L) {
            amount /= 10L
        }
        return amount
    }

    internal fun parseSpokenAmountValue(clean: String): Long {
        // Supports mixed digits + spoken words like "1 میلیون و 200" or "پونصد" or "500000"
        val directDigit = Regex("^(\\d+)$").find(clean)?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (directDigit != null) return directDigit

        val tokens = clean.split(" ").filter { it.isNotBlank() && it != "و" }
        var total = 0L
        var current = 0L
        for (tok in tokens) {
            val d = tok.toLongOrNull()
            if (d != null) {
                current += d
                continue
            }
            val w = numberUnitWords[tok]
            if (w != null) {
                current += w
                continue
            }
            when (tok) {
                "هزار" -> {
                    total += (if (current == 0L) 1L else current) * 1_000L
                    current = 0L
                }
                "میلیون", "ملیون" -> {
                    total += (if (current == 0L) 1L else current) * 1_000_000L
                    current = 0L
                }
            }
        }
        return total + current
    }

    private fun extractPaymentMethodKey(normalized: String): String = when {
        normalized.contains("کارتخوان") || normalized.contains("پوز") || normalized.contains("دستگاه") -> "pos"
        normalized.contains("کارت به کارت") || normalized.contains("انتقال") || normalized.contains("واریز") -> "card_to_card"
        normalized.contains("نقدی") || normalized.contains("نقد") -> "cash"
        normalized.contains("آنلاین") || normalized.contains("اینترنتی") || normalized.contains("لینک پرداخت") -> "online"
        else -> "unpaid"
    }

    private fun extractDriverHint(normalized: String, drivers: List<Driver>): String {
        val explicit = Regex("(?:سفیر|راننده)\\s+(?:آقای\\s+)?([\\u0600-\\u06FF]+(?:\\s+[\\u0600-\\u06FF]+)?)")
            .find(normalized)
            ?.groupValues?.getOrNull(1)?.trim()
        if (!explicit.isNullOrBlank()) {
            return trimBeforeStopMarkers(explicit)
        }
        for (drv in drivers) {
            val cleanDrv = PersianVoiceOrderMapper.normalizePersianSpacing(drv.name)
            if (cleanDrv.length >= 3 && normalized.contains(cleanDrv)) return drv.name
            val tokens = cleanDrv.split(" ").filter { it.length >= 3 }
            if (tokens.any { tok -> normalized.contains("با $tok") || normalized.contains("سفیر $tok") || normalized.contains("آقای $tok") }) {
                return drv.name
            }
        }
        return ""
    }

    private fun extractDates(normalized: String): Pair<String, String> {
        val defaultPickup = FarsiUtils.getCurrentJalaliDate(0)
        var pickup = defaultPickup
        var delivery = FarsiUtils.getCurrentJalaliDate(3)

        val explicitDates = Regex("(14\\d{2}/\\d{1,2}/\\d{1,2})").findAll(normalized).map { it.value }.toList()
        if (explicitDates.size >= 2) {
            return explicitDates[0] to explicitDates[1]
        }

        val deliveryChunk = Regex("(?:تحویل|برگشت|آماده)\\s+([^؛،]+)").find(normalized)?.groupValues?.getOrNull(1)
        if (!deliveryChunk.isNullOrBlank()) {
            resolveRelativeJalaliDate(deliveryChunk)?.let { delivery = it }
        } else if (explicitDates.size == 1) {
            delivery = explicitDates.first()
        } else {
            // Check anywhere for relative delivery cues
            when {
                normalized.contains("پس فردا") -> delivery = FarsiUtils.getCurrentJalaliDate(2)
                normalized.contains("فردا") -> delivery = FarsiUtils.getCurrentJalaliDate(1)
                normalized.contains("هفته دیگه") || normalized.contains("هفته آینده") -> delivery = FarsiUtils.getCurrentJalaliDate(7)
            }
        }

        val pickupChunk = Regex("(?:جمع آوری|برداشت|مراجعه)\\s+([^؛،]+)").find(normalized)?.groupValues?.getOrNull(1)
        if (!pickupChunk.isNullOrBlank()) {
            resolveRelativeJalaliDate(pickupChunk)?.let { pickup = it }
        }

        return pickup to delivery
    }

    private fun resolveRelativeJalaliDate(chunk: String): String? {
        Regex("(14\\d{2}/\\d{1,2}/\\d{1,2})").find(chunk)?.let { return it.value }
        when {
            chunk.contains("امروز") -> return FarsiUtils.getCurrentJalaliDate(0)
            chunk.contains("پس فردا") -> return FarsiUtils.getCurrentJalaliDate(2)
            chunk.contains("فردا") -> return FarsiUtils.getCurrentJalaliDate(1)
            chunk.contains("هفته دیگه") || chunk.contains("هفته آینده") -> return FarsiUtils.getCurrentJalaliDate(7)
        }
        Regex("(\\d+|[\\u0600-\\u06FF]+)\\s*روز\\s*(?:دیگه|دیگر|بعد|آینده)").find(chunk)?.let { m ->
            val rawNum = m.groupValues[1]
            val days = rawNum.toIntOrNull() ?: numberUnitWords[rawNum]?.toInt()
            if (days != null && days in 1..60) return FarsiUtils.getCurrentJalaliDate(days)
        }

        val weekdays = listOf(
            Calendar.SATURDAY to listOf("شنبه"),
            Calendar.SUNDAY to listOf("یکشنبه", "یک شنبه"),
            Calendar.MONDAY to listOf("دوشنبه", "دو شنبه"),
            Calendar.TUESDAY to listOf("سه شنبه", "سه‌شنبه"),
            Calendar.WEDNESDAY to listOf("چهارشنبه", "چهار شنبه"),
            Calendar.THURSDAY to listOf("پنجشنبه", "پنج شنبه"),
            Calendar.FRIDAY to listOf("جمعه")
        )
        for ((targetCalDay, names) in weekdays) {
            if (names.any { chunk.contains(it) }) {
                val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
                var diff = (targetCalDay - today + 7) % 7
                if (diff == 0) diff = 7
                return FarsiUtils.getCurrentJalaliDate(diff)
            }
        }
        return null
    }

    internal fun extractCarpets(
        normalized: String,
        tariffs: List<ServiceTariffItem>
    ): List<VoiceCarpetExtraction> {
        val rawSegments = splitCarpetSegments(normalized)
        val results = mutableListOf<VoiceCarpetExtraction>()

        for (seg in rawSegments) {
            val hasCarpetIndicator = seg.contains("متری") ||
                seg.contains("تخته") ||
                seg.contains("فرش") ||
                seg.contains("قالی") ||
                seg.contains("موکت") ||
                seg.contains("گلیم") ||
                seg.contains("کناره") ||
                seg.contains("پادری") ||
                seg.contains("شانه") ||
                seg.contains("دستباف") ||
                seg.contains("ابریشم") ||
                Regex("\\b\\d+(?:\\.\\d+)?\\s*(?:در|×|x)\\s*\\d+(?:\\.\\d+)?\\b").containsMatchIn(seg)
            if (!hasCarpetIndicator) continue

            val qty = extractCarpetQuantity(seg)
            val (len, wid, area) = extractCarpetSize(seg)
            val typeHint = detectCarpetTypeHint(seg, tariffs)
            val services = detectServiceHints(seg, tariffs)
            val (hasStain, stainDetails) = detectStainInfo(seg)

            results.add(
                VoiceCarpetExtraction(
                    carpetTypeHint = typeHint,
                    lengthMeters = len,
                    widthMeters = wid,
                    areaSqm = area,
                    quantity = qty,
                    serviceHints = services,
                    hasStain = hasStain,
                    stainDetails = stainDetails
                )
            )
        }

        if (results.isEmpty()) {
            // Single global pass fallback
            val typeHint = detectCarpetTypeHint(normalized, tariffs)
            val services = detectServiceHints(normalized, tariffs)
            val (hasStain, stainDetails) = detectStainInfo(normalized)
            val (len, wid, area) = extractCarpetSize(normalized)
            val qty = extractCarpetQuantity(normalized)
            results.add(
                VoiceCarpetExtraction(
                    carpetTypeHint = typeHint,
                    lengthMeters = len,
                    widthMeters = wid,
                    areaSqm = area,
                    quantity = qty,
                    serviceHints = services,
                    hasStain = hasStain,
                    stainDetails = stainDetails
                )
            )
        }
        return results
    }

    private fun splitCarpetSegments(normalized: String): List<String> {
        val preSplit = normalized
            .replace("؛", "|")
            .replace("،", "|")
            .replace(Regex("\\s+و\\s+(?=(?:یه|یک|1|2|3|4|5|6|دو|سه|چهار|پنج)\\s+(?:تخته|تا|عدد|جفت|قالی|قالیچه|فرش|موکت|گلیم|کناره|12|9|6|4|3))"), "|")
            .replace(Regex("\\s+و\\s+(?=(?:کناره|موکت|گلیم|قالیچه)(?:\\s|$|[،؛.]))"), "|")
        return preSplit.split("|").map { it.trim() }.filter { it.isNotBlank() }
    }

    private fun extractCarpetQuantity(seg: String): Int {
        val m = Regex("(?:^|\\s)(\\d+)\\s*(?:تخته|تا فرش|تا قالی|تا موکت|تا|عدد)(?=\\s|$|[،؛.])").find(seg)
        val n = m?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (n != null && n in 1..20) return n
        val wordMatch = Regex("(?:^|\\s)(دو|سه|چهار|چار|پنج|شش|شیش)\\s+(?:12|9|6|4|3|تخته|فرش|قالی|قالیچه|موکت|کناره)").find(seg)
        val wn = wordMatch?.groupValues?.getOrNull(1)?.let { numberUnitWords[it]?.toInt() }
        if (wn != null && wn in 1..20) return wn
        return 1
    }

    private fun extractCarpetSize(seg: String): Triple<Double, Double, Double> {
        val dimMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:در|×|x|\\*)\\s*(\\d+(?:\\.\\d+)?)").find(seg)
        if (dimMatch != null) {
            val l = dimMatch.groupValues[1].toDoubleOrNull() ?: 0.0
            val w = dimMatch.groupValues[2].toDoubleOrNull() ?: 0.0
            if (l > 0.0 && w > 0.0) {
                return Triple(maxOf(l, w), minOf(l, w), Math.round(l * w * 100.0) / 100.0)
            }
        }
        if (seg.contains("کناره")) {
            val lenM = Regex("(\\d+(?:\\.\\d+)?)\\s*متری").find(seg)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 3.0
            return Triple(lenM, 1.0, lenM)
        }
        if (seg.contains("پادری")) {
            return Triple(1.0, 0.6, 0.6)
        }
        val areaMatch = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:متری|متر\\s*مربع|متر)").find(seg)
        val area = areaMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        if (area > 0.0) {
            return Triple(0.0, 0.0, area)
        }
        if (seg.contains("قالیچه")) return Triple(2.5, 1.5, 4.0)
        return Triple(4.0, 3.0, 12.0)
    }

    private fun detectCarpetTypeHint(seg: String, tariffs: List<ServiceTariffItem>): String {
        val activeNames = tariffs.filter { it.isActive }.map { it.name }
        for (name in activeNames) {
            val clean = normalizeInput(name)
            if (seg.contains(clean)) return name
        }
        return when {
            seg.contains("ابریشم") -> "دستبافت ابریشم قم"
            seg.contains("تبریز") -> "دستبافت تبریز"
            seg.contains("کاشان") || seg.contains("دستبافت") || seg.contains("دستباف") -> "دستبافت کاشان"
            seg.contains("1500") -> "ماشینی 1500 شانه"
            seg.contains("1200") || seg.contains("1000") -> "ماشینی 1200 شانه"
            seg.contains("700") || seg.contains("500") || seg.contains("ماشینی") -> "ماشینی 700 شانه"
            seg.contains("موکت") || seg.contains("گلیم") || seg.contains("پلاس") || seg.contains("جاجیم") -> "موکت و گلیم"
            seg.contains("بلژیک") || seg.contains("فانتزی") || seg.contains("ترک") || seg.contains("مدرن") || seg.contains("شگی") -> "فرش بلژیکی و فانتزی"
            else -> "ماشینی 700 شانه"
        }
    }

    private fun detectServiceHints(seg: String, tariffs: List<ServiceTariffItem>): List<String> {
        val list = mutableListOf<String>()
        if (seg.contains("اعلا") || seg.contains("نانو") || seg.contains("ویژه") || seg.contains("ضدعفونی") || seg.contains("vip")) {
            list.add("اعلاشویی و نانو")
        }
        if (seg.contains("لکه") || seg.contains("چربی") || seg.contains("چای") || seg.contains("قهوه") || seg.contains("سوختگی")) {
            list.add("لکه‌بری تخصصی")
        }
        if (seg.contains("رفو") || seg.contains("ترمیم") || seg.contains("پارگی")) {
            list.add("رفوگری و ترمیمی")
        }
        if (seg.contains("شیرازه") || seg.contains("ریشه")) {
            list.add("شیرازه دوزی")
        }
        if (seg.contains("عادی") || seg.contains("معمولی") || seg.contains("ساده")) {
            list.add("شستشوی عادی")
        }
        tariffs.filter { it.isActive }.forEach { t ->
            val n = normalizeInput(t.name)
            if ((t.category.contains("service", true) || t.category.contains("extra", true)) && seg.contains(n)) {
                list.add(t.name)
            }
        }
        return list.distinct().ifEmpty { listOf("شستشوی عادی") }
    }

    private fun detectStainInfo(seg: String): Pair<Boolean, String> {
        val stainRegex = Regex("(لکه\\s+[\\u0600-\\u06FF]+(?:\\s+و\\s+[\\u0600-\\u06FF]+)?)")
        val match = stainRegex.find(seg)
        if (match != null) {
            return true to match.groupValues[1].trim()
        }
        val hasAnyStainCue = seg.contains("لکه") || seg.contains("کثیف") || seg.contains("سوختگی") || seg.contains("چربی")
        return hasAnyStainCue to if (hasAnyStainCue) "نیازمند لکه‌بری" else ""
    }

    private fun extractNotes(normalized: String): String {
        val explicit = Regex("(?:توضیح(?:ات)?|نکته|یادداشت)\\s*[:؛]?\\s*([^؛\\n]+)").find(normalized)?.groupValues?.getOrNull(1)?.trim()
        val extra = mutableListOf<String>()
        if (!explicit.isNullOrBlank()) extra.add(explicit)
        val floorMatch = Regex("(طبقه\\s+(?:اول|دوم|سوم|چهارم|پنجم|ششم|همکف|\\d+)(?:\\s+بدون\\s+آسانسور)?)").find(normalized)
        if (floorMatch != null && (explicit == null || !explicit.contains("طبقه"))) {
            extra.add(floorMatch.groupValues[1].trim())
        }
        return extra.distinct().joinToString(" • ")
    }
}
