package com.example.ai

import com.example.data.model.Customer
import com.example.data.model.NeshanCandidate
import com.example.data.model.Order
import com.example.data.model.WorkshopSettings
import com.example.utils.FarsiUtils
import com.example.utils.IranCityLocator
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private data class OfflineDistrictAnchor(
    val city: String,
    val title: String,
    val neighbourhood: String,
    val lat: Double,
    val lng: Double,
    val aliases: List<String>,
    val isCityUnique: Boolean = false
)

/**
 * موتور تحلیل کاملاً آفلاین و درون‌دستگاهی آدرس‌های فارسی ایران.
 * بدون نیاز به Firebase App Check، سرویس‌های گوگل یا فیلترشکن کار می‌کند.
 */
object OfflinePersianAddressAnalyzer {

    private val CITY_ALIASES = mapOf(
        "طهران" to "تهران",
        "بندر عباس" to "بندرعباس",
        "خرم اباد" to "خرم‌آباد"
    )

    private val GENERIC_ADDRESS_STOP_WORDS = setOf(
        "خیابان", "بلوار", "کوچه", "میدان", "بزرگراه", "آزادراه", "جاده", "بن", "بست",
        "بنبست", "نبش", "چهارراه", "تقاطع", "سه", "راه", "سهراه", "پلاک", "واحد", "طبقه",
        "زنگ", "بلوک", "قطعه", "کد", "پستی", "کدپستی", "ساختمان", "آپارتمان", "مجتمع",
        "برج", "سمت", "جنب", "روبه", "روبروی", "مقابل", "بعد", "قبل", "از", "به", "در",
        "با", "تا", "نرسیده", "پایین", "بالای", "شمالی", "جنوبی", "شرقی", "غربی",
        "مرکزی", "اصلی", "فرعی", "فاز", "شهرک", "منطقه", "ناحیه", "محدوده", "حوالی",
        "ایران", "استان", "شهر", "شهرستان", "محله", "کوی", "تهران", "مشهد", "اصفهان",
        "شیراز", "تبریز", "کرج", "قم", "اهواز", "رشت", "کرمانشاه", "ارومیه", "یزد"
    )

    private val DISTRICT_GAZETTEER: List<OfflineDistrictAnchor> = listOf(
        // تهران
        OfflineDistrictAnchor("تهران", "سعادت آباد", "سعادت آباد", 35.7817, 51.3752, listOf("سعادت آباد", "سعادت اباد", "سعادت‌آباد", "کاج", "علامه", "صرافها"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "شهرک غرب", "شهرک غرب", 35.7586, 51.3736, listOf("شهرک غرب", "فرحزادی", "دادمان", "ایران زمین", "ایران‌زمین"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "تهرانپارس", "تهرانپارس", 35.7418, 51.5276, listOf("تهرانپارس", "تهران پارس", "فلکه اول تهرانپارس", "فلکه دوم تهرانپارس", "فرجام"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "پونک", "پونک", 35.7647, 51.3318, listOf("پونک", "اشرفی اصفهانی", "سردار جنگل", "مخبری"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "صادقیه", "صادقیه", 35.7224, 51.3347, listOf("صادقیه", "آریاشهر", "ستارخان", "کاشانی", "آیت الله کاشانی", "فردوس"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "ونک", "ونک", 35.7575, 51.4100, listOf("ونک", "میدان ونک", "ملاصدرا", "کردستان", "گاندی"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "تجریش", "تجریش", 35.8056, 51.4308, listOf("تجریش", "شریعتی", "ولیعصر شمال", "زعفرانیه", "ولنجک", "فرشته", "الهیه"), isCityUnique = false),
        OfflineDistrictAnchor("تهران", "نیاوران", "نیاوران", 35.8142, 51.4694, listOf("نیاوران", "فرمانیه", "کامرانیه", "اقدسیه", "دارآباد", "آجودانیه"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "پاسداران", "پاسداران", 35.7676, 51.4606, listOf("پاسداران", "دروس", "هروی", "ساقدوش", "ضرابخانه"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "جردن", "آفریقا (جردن)", 35.7745, 51.4192, listOf("جردن", "آفریقا", "نلسون ماندلا", "میرداماد", "ظفر"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "یوسف آباد", "یوسف آباد", 35.7366, 51.4048, listOf("یوسف آباد", "یوسف اباد", "اسدآبادی", "امیرآباد", "کارگر شمالی"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "نارمک", "نارمک", 35.7336, 51.4944, listOf("نارمک", "هفت حوض", "رسالت", "مدائن", "دردشت"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "پیروزی", "پیروزی", 35.6914, 51.4731, listOf("پیروزی", "نیروی هوایی", "نبرد", "پرستار"), isCityUnique = false),
        OfflineDistrictAnchor("تهران", "اکباتان", "شهرک اکباتان", 35.7069, 51.3106, listOf("اکباتان", "شهرک اکباتان", "بیمه", "آپادانا"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "ولیعصر", "مرکز تهران", 35.7018, 51.4055, listOf("ولیعصر", "انقلاب", "فاطمی", "بلوار کشاورز", "کریمخان", "هفت تیر"), isCityUnique = false),
        OfflineDistrictAnchor("تهران", "نازی آباد", "نازی آباد", 35.6433, 51.3961, listOf("نازی آباد", "نازی اباد", "خزانه", "بهمن", "یاخچی آباد"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "افسریه", "افسریه", 35.6461, 51.4889, listOf("افسریه", "مسعودیه", "مشیریه"), isCityUnique = true),
        OfflineDistrictAnchor("تهران", "چیتگر", "منطقه ۲۲ چیتگر", 35.7478, 51.2036, listOf("چیتگر", "دریاچه چیتگر", "دهکده المپیک", "همت غرب", "گلستان غرب"), isCityUnique = true),

        // مشهد
        OfflineDistrictAnchor("مشهد", "بلوار وکیل آباد", "وکیل آباد", 36.3220, 59.5050, listOf("وکیل آباد", "وکیل اباد", "وکیل‌آباد", "اقبال لاهوری", "صیاد شیرازی", "هاشمیه", "هنرستان", "کوثر", "هفت تیر مشهد"), isCityUnique = true),
        OfflineDistrictAnchor("مشهد", "قاسم آباد", "قاسم آباد (شهرک غرب مشهد)", 36.3547, 59.4956, listOf("قاسم آباد", "قاسم اباد", "حجاب", "شاهد", "فلاحی", "اندیشه مشهد", "امامیه مشهد"), isCityUnique = true),
        OfflineDistrictAnchor("مشهد", "بلوار احمدآباد", "احمدآباد", 36.2869, 59.5758, listOf("احمدآباد", "احمد اباد", "کلاهدوز", "ابوطالب", "فلسطین مشهد", "محتشمی", "پاستور مشهد"), isCityUnique = false),
        OfflineDistrictAnchor("مشهد", "بلوار سجاد", "سجاد", 36.3164, 59.5469, listOf("سجاد", "بلوار سجاد", "بزرگمهر", "خیام", "جانباز", "فرامرز عباسی"), isCityUnique = true),
        OfflineDistrictAnchor("مشهد", "بلوار معلم", "معلم و آزادشهر", 36.3264, 59.5325, listOf("معلم", "آزادشهر", "امامت", "جلال آل احمد", "سیدرضی", "فرهنگ", "دانشجو"), isCityUnique = true),
        OfflineDistrictAnchor("مشهد", "کوهسنگی", "کوهسنگی", 36.2719, 59.5867, listOf("کوهسنگی", "زیست خاور", "بهشتی مشهد", "طالقانی مشهد"), isCityUnique = true),
        OfflineDistrictAnchor("مشهد", "بلوار طبرسی", "طبرسی و طلاب", 36.3125, 59.6500, listOf("طبرسی", "طلاب", "مفتح", "پنجتن", "ساختمان مشهد"), isCityUnique = true),
        OfflineDistrictAnchor("مشهد", "الهیه مشهد", "الهیه", 36.3822, 59.4694, listOf("الهیه", "محمدیه", "رحمانیه", "مجیدیه مشهد", "امیریه"), isCityUnique = false),
        OfflineDistrictAnchor("مشهد", "بلوار پیروزی مشهد", "پیروزی", 36.2981, 59.5208, listOf("پیروزی", "سرافرازان", "دلاوران", "لشکر"), isCityUnique = false),
        OfflineDistrictAnchor("مشهد", "حرم مطهر و مرکز شهر", "مرکز شهر مشهد", 36.2880, 59.6157, listOf("امام رضا", "شیرازی", "طوس", "نواب صفوی", "چهارراه شهدا", "شهدا"), isCityUnique = false),

        // اصفهان
        OfflineDistrictAnchor("اصفهان", "خیابان چهارباغ", "چهارباغ", 32.6514, 51.6675, listOf("چهارباغ", "سی و سه پل", "انقلاب اصفهان", "حکیم نظامی", "توحید اصفهان", "نظر"), isCityUnique = true),
        OfflineDistrictAnchor("اصفهان", "مرداویج", "مرداویج", 32.6203, 51.6625, listOf("مرداویج", "شیخ صدوق", "آینه خانه", "هزار جریب", "کوی امام"), isCityUnique = true),
        OfflineDistrictAnchor("اصفهان", "ملک شهر", "ملک شهر", 32.7244, 51.6486, listOf("ملک شهر", "رباط", "خانه اصفهان", "کاوه اصفهان"), isCityUnique = true),
        OfflineDistrictAnchor("اصفهان", "سپاهان شهر", "سپاهان شهر", 32.5678, 51.6536, listOf("سپاهان شهر", "سپاهان‌شهر", "بهارستان اصفهان"), isCityUnique = true),
        OfflineDistrictAnchor("اصفهان", "خیابان جی", "جی و پروین", 32.6589, 51.7167, listOf("خیابان جی", "پروین", "بزرگمهر اصفهان", "احمدآباد اصفهان"), isCityUnique = true),

        // شیراز
        OfflineDistrictAnchor("شیراز", "معالی آباد", "معالی آباد", 29.6708, 52.4706, listOf("معالی آباد", "معالی اباد", "فرهنگ شهر", "صنایع", "کسایی"), isCityUnique = true),
        OfflineDistrictAnchor("شیراز", "عفیف آباد و قصرالدشت", "قصرالدشت", 29.6272, 52.5092, listOf("عفیف آباد", "عفیف اباد", "قصرالدشت", "ستارخان", "زرگری", "چمران شیراز", "ملاصدرا شیراز"), isCityUnique = true),
        OfflineDistrictAnchor("شیراز", "صدرا", "شهر جدید صدرا", 29.7969, 52.4958, listOf("صدرا", "شهر صدرا", "گلستان شیراز"), isCityUnique = true),
        OfflineDistrictAnchor("شیراز", "قدوسی و ارم", "ارم و قدوسی", 29.6331, 52.5172, listOf("قدوسی", "بلوار ارم", "آزادی شیراز", "زند", "نمازی"), isCityUnique = true),

        // کرج
        OfflineDistrictAnchor("کرج", "گوهردشت", "گوهردشت", 35.8594, 50.9742, listOf("گوهردشت", "رجایی شهر", "باغستان", "شاهین ویلا"), isCityUnique = true),
        OfflineDistrictAnchor("کرج", "عظیمیه", "عظیمیه", 35.8442, 51.0181, listOf("عظیمیه", "جهانشهر", "طالقانی کرج"), isCityUnique = true),
        OfflineDistrictAnchor("کرج", "مهرشهر", "مهرشهر", 35.8031, 50.9033, listOf("مهرشهر", "گلشهر", "مهرویلا", "دهقان ویلا"), isCityUnique = true),
        OfflineDistrictAnchor("کرج", "فردیس", "فردیس", 35.7244, 50.9886, listOf("فردیس", "مارلیک", "ملارد", "مشکین دشت"), isCityUnique = true),

        // تبریز
        OfflineDistrictAnchor("تبریز", "ولیعصر تبریز", "ولیعصر تبریز", 38.0608, 46.3328, listOf("ولیعصر تبریز", "ائل گلی", "ایل گلی", "رشدیه", "آبرسان"), isCityUnique = true),
        OfflineDistrictAnchor("تبریز", "مرکز تبریز و باغمیشه", "باغمیشه و نصف راه", 38.0747, 46.2908, listOf("نصف راه", "باغمیشه", "منظریه تبریز", "زعفرانیه تبریز", "چایکنار"), isCityUnique = true),

        // قم
        OfflineDistrictAnchor("قم", "صفائیه و زنبیل آباد", "سالاریه و زنبیل آباد", 34.6147, 50.8581, listOf("سالاریه", "زنبیل آباد", "زنبیل اباد", "صفائیه", "بنیاد قم", "پردیسان"), isCityUnique = true),

        // اهواز
        OfflineDistrictAnchor("اهواز", "کیانپارس", "کیانپارس", 31.3458, 48.6789, listOf("کیانپارس", "کیان آباد", "زیتون کارمندی", "گلستان اهواز", "پادادشهر"), isCityUnique = true),

        // رشت
        OfflineDistrictAnchor("رشت", "گلسار", "گلسار", 37.3025, 49.5750, listOf("گلسار", "منظریه رشت", "معلم رشت", "سعدی رشت"), isCityUnique = true)
    )

    internal fun normalizePersianText(raw: String): String {
        var text = FarsiUtils.toEnglishDigits(raw)
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace('ؤ', 'و')
            .replace('إ', 'ا')
            .replace('أ', 'ا')
            .replace('ٱ', 'ا')
            .replace('\u200c', ' ')
            .replace('\u200f', ' ')
            .replace('_', ' ')
            .trim()

        // یکسان‌سازی اختصارات رایج آدرس‌های فارسی
        text = text.replace(Regex("(^|[\\s،,/\\-])خ\\.?\\s+"), "$1خیابان ")
        text = text.replace(Regex("(^|[\\s،,/\\-])بل\\.?\\s+"), "$1بلوار ")
        text = text.replace(Regex("(^|[\\s،,/\\-])ک\\.?\\s+"), "$1کوچه ")
        text = text.replace(Regex("(^|[\\s،,/\\-])م\\.?\\s+(?!متری(?=$|[\\s،,]))"), "$1میدان ")
        text = text.replace(Regex("(^|[\\s،,/\\-])پ\\.?\\s*([0-9]+)"), "$1پلاک $2")
        text = text.replace(Regex("(^|[\\s،,/\\-])ط\\.?\\s*([0-9]+|همکف|اول|دوم|سوم|چهارم|پنجم)"), "$1طبقه $2")

        // اصلاح فاصله‌های رایج «آباد»
        val endB = "(?=$|[\\s،,/\\-])"
        val startB = "(^|[\\s،,/\\-])"
        text = text.replace(Regex("\\s+اباد$endB"), " آباد")
        text = text.replace(Regex("\\s+آباد$endB"), " آباد")
        text = text.replace(Regex("([آ-ی])اباد$endB"), "$1آباد")
        text = text.replace(Regex("${startB}چهار\\s+راه$endB"), "$1چهارراه")
        text = text.replace(Regex("${startB}سه\\s+راه$endB"), "$1سه راه")
        text = text.replace(Regex("${startB}بن\\s+بست$endB"), "$1بن بست")
        text = text.replace(Regex("${startB}وکیل\\s*آباد$endB"), "$1وکیل آباد")
        text = text.replace(Regex("${startB}سعادت\\s*آباد$endB"), "$1سعادت آباد")
        text = text.replace(Regex("${startB}قاسم\\s*آباد$endB"), "$1قاسم آباد")
        text = text.replace(Regex("${startB}احمد\\s*آباد$endB"), "$1احمدآباد")
        text = text.replace(Regex("${startB}معالی\\s*آباد$endB"), "$1معالی آباد")
        text = text.replace(Regex("${startB}عفیف\\s*آباد$endB"), "$1عفیف آباد")
        text = text.replace(Regex("${startB}یوسف\\s*آباد$endB"), "$1یوسف آباد")

        return text.replace(Regex("\\s+"), " ").trim()
    }

    internal fun normalizeForFuzzyCompare(raw: String): String {
        return normalizePersianText(raw)
            .lowercase()
            .replace('آ', 'ا')
            .replace(Regex("[،,;؛:()\\[\\]{}\"'«»!؟?]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun extractBuildingDetailsAndStripStreet(normalized: String): Pair<String, String> {
        val detailParts = mutableListOf<String>()
        var streetOnly = normalized

        fun captureAndStrip(regex: Regex, formatter: (MatchResult) -> String) {
            val found = regex.findAll(streetOnly).toList()
            for (m in found) {
                val formatted = formatter(m).trim()
                if (formatted.isNotBlank() && detailParts.none { it == formatted }) {
                    detailParts.add(formatted)
                }
            }
            streetOnly = regex.replace(streetOnly, "$1 ")
        }

        val pStart = "(^|[\\s،,/\\-])"
        val pEnd = "(?=$|[\\s،,/\\-])"

        captureAndStrip(Regex("${pStart}کد\\s*پستی\\s*[:\\-]?\\s*([0-9\\-]{5,12})$pEnd")) {
            "کد پستی ${it.groupValues[2]}"
        }
        captureAndStrip(Regex("${pStart}پلاک\\s*[:\\-]?\\s*([0-9]+(?:\\s*/\\s*[0-9]+)?)$pEnd")) {
            "پلاک ${it.groupValues[2].trim()}"
        }
        captureAndStrip(Regex("${pStart}واحد\\s*[:\\-]?\\s*([0-9]+|اول|دوم|سوم|چهارم|پنجم|ششم|همکف|شرقی|غربی|شمالی|جنوبی)$pEnd")) {
            "واحد ${it.groupValues[2].trim()}"
        }
        captureAndStrip(Regex("${pStart}طبقه\\s*[:\\-]?\\s*([0-9]+|اول|دوم|سوم|چهارم|پنجم|ششم|هفتم|هشتم|همکف|زیرزمین)$pEnd")) {
            "طبقه ${it.groupValues[2].trim()}"
        }
        captureAndStrip(Regex("${pStart}زنگ\\s*[:\\-]?\\s*([0-9]+)$pEnd")) {
            "زنگ ${it.groupValues[2].trim()}"
        }
        captureAndStrip(Regex("${pStart}بلوک\\s*[:\\-]?\\s*([0-9a-zA-Zآ-ی]{1,6})$pEnd")) {
            "بلوک ${it.groupValues[2].trim()}"
        }
        captureAndStrip(Regex("${pStart}قطعه\\s*[:\\-]?\\s*([0-9]+)$pEnd")) {
            "قطعه ${it.groupValues[2].trim()}"
        }

        // اگر کاربر فقط بنویسد «مجتمع پردیس» یا «ساختمان رز» در انتهای آدرس، برای تمیزتر شدن جستجو جدا می‌کنیم
        streetOnly = streetOnly
            .replace(Regex("^[،,\\-\\s]+|[،,\\-\\s]+$"), "")
            .replace(Regex("\\s*[،,]\\s*[،,]+"), "، ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val buildingDetails = FarsiUtils.toFarsiDigits(detailParts.joinToString("، "))
        return streetOnly to buildingDetails
    }

    internal fun detectCity(
        normalizedAddress: String,
        workshopCity: String
    ): String {
        val fuzzyAddr = normalizeForFuzzyCompare(normalizedAddress)

        // 1. تطبیق صریح نام شهر یا معادل‌های آن
        for ((alias, canonical) in CITY_ALIASES) {
            if (fuzzyAddr.contains(normalizeForFuzzyCompare(alias))) {
                return canonical
            }
        }
        IranCityLocator.findByName(normalizedAddress)?.let { return it.name }

        // بررسی تک‌تک توکن‌ها و ترکیب دوتایی با IranCityLocator
        val tokens = fuzzyAddr.split(' ').filter { it.length >= 2 }
        for (i in tokens.indices) {
            IranCityLocator.findByName(tokens[i])?.let { return it.name }
            if (i + 1 < tokens.size) {
                IranCityLocator.findByName("${tokens[i]} ${tokens[i + 1]}")?.let { return it.name }
            }
        }

        val cleanWorkshopCity = IranCityLocator.findByName(workshopCity)?.name ?: workshopCity.trim()

        // 2. اگر نام شهر صریح در متن نبود و شهر کارگاه مشخص است، ببین آیا محله‌ی کاملاً منحصربه‌فرد شهر دیگری ذکر شده یا خیر
        val uniqueDistrictHit = DISTRICT_GAZETTEER.firstOrNull { anchor ->
            anchor.isCityUnique && anchor.aliases.any { alias ->
                fuzzyAddr.contains(normalizeForFuzzyCompare(alias))
            }
        }
        if (uniqueDistrictHit != null) {
            if (cleanWorkshopCity.isBlank() || cleanWorkshopCity == uniqueDistrictHit.city) {
                return uniqueDistrictHit.city
            }
            // اگر حتی شهر کارگاه چیز دیگری بود ولی محله منحصربه‌فرد (مثلاً وکیل‌آباد یا سعادت‌آباد) است، شهر درست را برگردان
            return uniqueDistrictHit.city
        }

        if (cleanWorkshopCity.isNotBlank()) {
            return cleanWorkshopCity
        }

        // 3. آخرین تلاش برای شهر کارگاه از روی هر محله‌ی شناخته‌شده
        val anyDistrictHit = DISTRICT_GAZETTEER.firstOrNull { anchor ->
            anchor.aliases.any { alias -> fuzzyAddr.contains(normalizeForFuzzyCompare(alias)) }
        }
        return anyDistrictHit?.city.orEmpty()
    }

    /**
     * استخراج کاملاً آفلاین کوئری‌های بهینه جستجو، شهر و جزئیات پلاک/واحد از آدرس خام مرحله اول.
     */
    fun extractQueryPlan(
        rawAddress: String,
        workshopCity: String = "",
        workshopAddress: String = ""
    ): NeshanAddressQueryPlan {
        val normalized = normalizePersianText(rawAddress)
        if (normalized.isBlank()) {
            return NeshanAddressQueryPlan(
                detectedCity = workshopCity.trim(),
                primaryNeshanQuery = "",
                fallbackNeshanQuery = "",
                buildingDetails = "",
                interpretationSummary = ""
            )
        }

        val detectedCity = detectCity(normalized, workshopCity)
        val (streetWithoutBuilding, buildingDetails) = extractBuildingDetailsAndStripStreet(normalized)

        // حذف نام شهر تکراری از ابتدای کوئری تا جستجوگر نقشه و امتیازدهی محلی دقیق‌تر شود
        var streetClean = streetWithoutBuilding
        if (detectedCity.isNotBlank()) {
            val escapedCity = Regex.escape(detectedCity)
            streetClean = streetClean
                .replace(Regex("(?:^|[\\s،,])(?:شهرستان|شهر)?\\s*$escapedCity(?=$|[\\s،,])"), " ")
                .replace(Regex("^[،,\\-\\s]+|[،,\\-\\s]+$"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        val primaryQuery = streetClean.ifBlank { streetWithoutBuilding }.ifBlank { normalized }
            .replace(Regex("\\s*[،,]\\s*"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // ساخت fallback گسترده‌تر: بخش اول معبر یا حذف کوچه/شماره‌های فرعی
        val segments = streetClean.split(Regex("[،,\\-/]+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val firstMainSegment = segments.firstOrNull().orEmpty()
        val withoutMinorLane = firstMainSegment
            .replace(Regex("(^|\\s)(?:کوچه|بن بست|فرعی)\\s+.*$"), "")
            .replace(Regex("\\s+[0-9]+\\s*$"), "")
            .trim()

        val fallbackQuery = when {
            withoutMinorLane.length >= 3 && withoutMinorLane != primaryQuery -> withoutMinorLane
            firstMainSegment.length >= 3 && firstMainSegment != primaryQuery -> firstMainSegment
            else -> {
                val contentTokens = tokenizeMeaningful(primaryQuery).filterNot { it.all(Char::isDigit) }
                if (contentTokens.size >= 2) contentTokens.take(2).joinToString(" ") else ""
            }
        }

        val summary = buildString {
            append("تحلیل آفلاین")
            if (detectedCity.isNotBlank()) {
                append(" در محدوده ")
                append(detectedCity)
            }
            if (primaryQuery.isNotBlank()) {
                append(": «")
                append(FarsiUtils.toFarsiDigits(primaryQuery))
                append("»")
            }
            if (buildingDetails.isNotBlank()) {
                append(" (")
                append(buildingDetails)
                append(")")
            }
        }

        val plaqueMatch = Regex("(?:^|[\\s،,])پلاک\\s*[:\\-]?\\s*([0-9]+(?:\\s*/\\s*[0-9]+)?)")
            .find(FarsiUtils.toEnglishDigits(buildingDetails))
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        val queryWithPlaque = if (!plaqueMatch.isNullOrBlank() && primaryQuery.isNotBlank()) {
            "$primaryQuery پلاک $plaqueMatch"
        } else {
            ""
        }

        return NeshanAddressQueryPlan(
            detectedCity = detectedCity,
            primaryNeshanQuery = primaryQuery,
            fallbackNeshanQuery = fallbackQuery,
            buildingDetails = buildingDetails,
            interpretationSummary = summary,
            queryWithPlaque = queryWithPlaque
        )
    }

    /**
     * ساخت فهرست گزینه‌های کاملاً آفلاین از روی سوابق مشتریان، سفارش‌های پیشین،
     * بانک محلات شهرهای ایران و مرکز شهر/کارخانه (بدون نیاز به اینترنت).
     */
    fun buildLocalOfflineCandidates(
        rawAddress: String,
        queryPlan: NeshanAddressQueryPlan,
        customers: List<Customer>,
        orders: List<Order>,
        workshop: WorkshopSettings,
        anchorLat: Double? = null,
        anchorLng: Double? = null,
        includeGenericCityFallback: Boolean = true
    ): List<NeshanCandidate> {
        val targetCity = queryPlan.detectedCity.ifBlank { workshop.city.trim() }
        val queryTokens = tokenizeMeaningful(
            "${queryPlan.primaryNeshanQuery} ${queryPlan.fallbackNeshanQuery} $rawAddress"
        )
        val fuzzyQuery = normalizeForFuzzyCompare("${queryPlan.primaryNeshanQuery} $rawAddress")

        val collected = mutableListOf<NeshanCandidate>()
        val seenCoords = HashSet<String>()

        fun addUnique(candidate: NeshanCandidate) {
            if (!isValidIranCoord(candidate.lat, candidate.lng)) return
            val key = String.format(Locale.US, "%.4f,%.4f,%s", candidate.lat, candidate.lng, candidate.title.take(24))
            if (seenCoords.add(key)) {
                collected.add(candidate)
            }
        }

        // ۱. سوابق مشتریان دارای مختصات معتبر
        customers.asSequence()
            .filter { isValidIranCoord(it.lat, it.lng) && it.address.isNotBlank() }
            .mapNotNull { cust ->
                val lat = cust.lat ?: return@mapNotNull null
                val lng = cust.lng ?: return@mapNotNull null
                val overlap = countTokenOverlap(queryTokens, "${cust.address} ${cust.name}", fuzzyQuery)
                if (overlap > 0) {
                    overlap to NeshanCandidate(
                        title = "نشانی ثبت‌شده مشترک: ${cust.address.trim().take(48)}",
                        address = cust.address.trim(),
                        neighbourhood = "سوابق مشتریان",
                        lat = lat,
                        lng = lng
                    )
                } else null
            }
            .sortedByDescending { it.first }
            .take(6)
            .forEach { addUnique(it.second) }

        // ۲. سفارش‌های قبلی دارای مختصات معتبر
        orders.asSequence()
            .filter { isValidIranCoord(it.lat, it.lng) && it.customerAddress.isNotBlank() }
            .mapNotNull { order ->
                val lat = order.lat ?: return@mapNotNull null
                val lng = order.lng ?: return@mapNotNull null
                val overlap = countTokenOverlap(queryTokens, order.customerAddress, fuzzyQuery)
                if (overlap > 0) {
                    overlap to NeshanCandidate(
                        title = "سوابق سفارش قبلی: ${order.customerAddress.trim().take(48)}",
                        address = order.customerAddress.trim(),
                        neighbourhood = "سوابق سفارش‌ها",
                        lat = lat,
                        lng = lng
                    )
                } else null
            }
            .sortedByDescending { it.first }
            .take(6)
            .forEach { addUnique(it.second) }

        // ۳. بانک محلات و معابر شناخته‌شده ایران (آفلاین)
        DISTRICT_GAZETTEER.asSequence()
            .filter { anchor ->
                targetCity.isBlank() || anchor.city == targetCity
            }
            .mapNotNull { anchor ->
                val aliasMatchScore = anchor.aliases.maxOfOrNull { alias ->
                    val fuzzyAlias = normalizeForFuzzyCompare(alias)
                    when {
                        fuzzyQuery.contains(fuzzyAlias) -> 5 + fuzzyAlias.length
                        else -> countTokenOverlap(queryTokens, alias, fuzzyQuery)
                    }
                } ?: 0
                if (aliasMatchScore > 0) {
                    aliasMatchScore to NeshanCandidate(
                        title = anchor.title,
                        address = "${anchor.city}، ${anchor.title}",
                        neighbourhood = anchor.neighbourhood,
                        lat = anchor.lat,
                        lng = anchor.lng
                    )
                } else null
            }
            .sortedByDescending { it.first }
            .take(6)
            .forEach { addUnique(it.second) }

        // ۴. Fallback به مرکز شهر یا کارخانه اگر هیچ مورد خیابانی/محلی آفلاین تطابق نداشت
        if (includeGenericCityFallback && collected.isEmpty()) {
            val cityInfo = IranCityLocator.findByName(targetCity)
            if (cityInfo != null) {
                addUnique(
                    NeshanCandidate(
                        title = "مرکز شهر ${cityInfo.name}",
                        address = "${cityInfo.name}، ${queryPlan.primaryNeshanQuery.ifBlank { rawAddress.trim() }}",
                        neighbourhood = "محدوده ${cityInfo.name}",
                        lat = cityInfo.centerLat,
                        lng = cityInfo.centerLng
                    )
                )
            } else if (isValidIranCoord(workshop.lat, workshop.lng)) {
                val labelCity = targetCity.ifBlank { workshop.city.trim() }.ifBlank { "محدوده کارگاه" }
                addUnique(
                    NeshanCandidate(
                        title = "حوالی $labelCity",
                        address = buildString {
                            if (labelCity != "محدوده کارگاه") {
                                append(labelCity)
                                append("، ")
                            }
                            append(queryPlan.primaryNeshanQuery.ifBlank { rawAddress.trim() })
                        },
                        neighbourhood = labelCity,
                        lat = workshop.lat,
                        lng = workshop.lng
                    )
                )
            } else if (isValidIranCoord(anchorLat, anchorLng) && anchorLat != null && anchorLng != null) {
                addUnique(
                    NeshanCandidate(
                        title = "محدوده فعلی نقشه",
                        address = queryPlan.primaryNeshanQuery.ifBlank { rawAddress.trim() },
                        neighbourhood = targetCity.ifBlank { "نقشه" },
                        lat = anchorLat,
                        lng = anchorLng
                    )
                )
            }
        }

        return collected
    }

    /**
     * رتبه‌بندی کامل فهرست نتایج بر اساس اولویت:
     * ۱) بیشترین شباهت متنی و ساختاری با آدرس (شبیه‌ترین)
     * ۲) کمترین فاصله جغرافیایی تا نقطه مرجع / مرکز شهر / کارگاه (نزدیک‌ترین)
     */
    fun rankCandidatesWithMetrics(
        rawAddress: String,
        queryPlan: NeshanAddressQueryPlan,
        candidates: List<NeshanCandidate>,
        anchorLat: Double? = null,
        anchorLng: Double? = null,
        isOfflineLocalSource: Boolean = false
    ): List<RankedAddressCandidate> {
        if (candidates.isEmpty()) return emptyList()

        val targetCity = queryPlan.detectedCity.trim()
        val cityInfo = IranCityLocator.findByName(targetCity)
        val refLat = if (isValidIranCoord(anchorLat, anchorLng)) anchorLat else cityInfo?.centerLat
        val refLng = if (isValidIranCoord(anchorLat, anchorLng)) anchorLng else cityInfo?.centerLng

        val fuzzyPrimary = normalizeForFuzzyCompare(queryPlan.primaryNeshanQuery)
        val fuzzyWithPlaque = normalizeForFuzzyCompare(queryPlan.queryWithPlaque)
        val fuzzyFallback = normalizeForFuzzyCompare(queryPlan.fallbackNeshanQuery)
        val queryTokens = tokenizeMeaningful("${queryPlan.primaryNeshanQuery} ${queryPlan.fallbackNeshanQuery}")
        val queryNumbers = extractStandaloneNumbers(queryPlan.primaryNeshanQuery)
        val plaqueToken = Regex("پلاک\\s*([0-9]+(?:\\s*/\\s*[0-9]+)?)")
            .find(normalizeForFuzzyCompare(queryPlan.buildingDetails.ifBlank { rawAddress }))
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        val queryWordTokens = queryTokens.filterNot { it.all(Char::isDigit) }
        val queryBigrams = buildWordBigrams(queryWordTokens)

        data class ScoredRow(
            val cand: NeshanCandidate,
            val similarityScore: Int,
            val similarityPercent: Int,
            val distanceKm: Double?,
            val totalScore: Double,
            val extractedAddress: String,
            val confidence: String,
            val reason: String
        )

        val scored = candidates.map { cand ->
            val combinedText = "${cand.title} ${cand.neighbourhood} ${cand.address}"
            val fuzzyCand = normalizeForFuzzyCompare(combinedText)
            val fuzzyTitle = normalizeForFuzzyCompare(cand.title)
            val candNumbers = extractStandaloneNumbers(combinedText)

            var simScore = 0
            var matchedExactPhrase = false

            // ۱. تطابق مستقیم عبارت کامل یا عنوان
            if (fuzzyPrimary.length >= 4 && fuzzyCand.contains(fuzzyPrimary)) {
                simScore += 65
                matchedExactPhrase = true
            }
            if (fuzzyPrimary.length >= 4 && fuzzyTitle.contains(fuzzyPrimary)) {
                simScore += 40
                matchedExactPhrase = true
            }
            if (fuzzyFallback.length >= 3 && fuzzyCand.contains(fuzzyFallback)) {
                simScore += 30
            }

            // ۲. تطابق توکن‌های متنی خیابان/محله و زوج‌کلمات (bigram)
            var matchedWords = 0
            for (tok in queryWordTokens) {
                if (fuzzyTitle.contains(tok)) {
                    simScore += 24
                    matchedWords++
                } else if (fuzzyCand.contains(tok)) {
                    simScore += 18
                    matchedWords++
                }
            }
            if (queryWordTokens.isNotEmpty()) {
                simScore += (matchedWords * 30) / queryWordTokens.size
            }
            for (bg in queryBigrams) {
                if (fuzzyCand.contains(bg)) {
                    simScore += 20
                }
            }

            // ۳. تطابق شماره کوچه/خیابان (مثلاً وکیل آباد ۱۸ vs ۲۰) و پلاک دقیق بلد
            var matchedNum = false
            for (num in queryNumbers) {
                if (num in candNumbers) {
                    simScore += 34
                    matchedNum = true
                } else if (candNumbers.isNotEmpty()) {
                    simScore -= 12
                }
            }
            if (!plaqueToken.isNullOrBlank()) {
                if (fuzzyCand.contains("پلاک $plaqueToken") ||
                    (fuzzyWithPlaque.length >= 6 && fuzzyCand.contains(fuzzyWithPlaque))
                ) {
                    simScore += 28
                    matchedNum = true
                }
            }

            // ۴. هم‌خوانی شهر
            if (targetCity.isNotBlank()) {
                val normCity = normalizeForFuzzyCompare(targetCity)
                if (fuzzyCand.contains(normCity)) {
                    simScore += 22
                } else if (cityInfo != null && isValidIranCoord(cand.lat, cand.lng)) {
                    val cityDistKm = haversineKm(cand.lat, cand.lng, cityInfo.centerLat, cityInfo.centerLng)
                    if (cityDistKm <= cityInfo.metroRadiusKm) {
                        simScore += 18
                    } else if (cityDistKm > cityInfo.metroRadiusKm * 2.2) {
                        simScore -= 50
                    }
                }
            }

            // ۵. اولویت معبر/آدرس واقعی نسبت به پین تقریبی مرکز شهر
            val isApproximateCenterOnly = cand.title.startsWith("مرکز شهر ") ||
                cand.title.startsWith("حوالی ") ||
                cand.title == "محدوده فعلی نقشه"
            if (isApproximateCenterOnly) {
                simScore -= 35
            }

            // ۶. محاسبه فاصله واقعی تا نقطه مرجع (نزدیک‌ترین)
            val distKm = if (refLat != null && refLng != null && isValidIranCoord(cand.lat, cand.lng)) {
                haversineKm(cand.lat, cand.lng, refLat, refLng)
            } else {
                null
            }
            val proximityBonus = if (distKm != null) {
                val baseBonus = 32.0 / (1.0 + distKm / 3.5)
                val farPenalty = if (distKm > 45.0) ((distKm - 45.0) / 8.0).coerceAtMost(40.0) else 0.0
                baseBonus - farPenalty
            } else {
                0.0
            }

            val totalScore = simScore.toDouble() + proximityBonus

            val maxReferenceSim = (65 + 40 + 30 + (queryWordTokens.size * 24) + 30 + (queryBigrams.size * 20) + (queryNumbers.size * 34) + 22)
                .coerceAtLeast(80)
            val simPercent = if (isApproximateCenterOnly) {
                25
            } else {
                ((simScore.toDouble() / maxReferenceSim.toDouble()) * 100.0)
                    .toInt()
                    .let { raw -> if (matchedExactPhrase) maxOf(raw, 86) else raw }
                    .coerceIn(18, 99)
            }

            val confidence = when {
                isApproximateCenterOnly -> "low"
                matchedExactPhrase || matchedWords >= 2 || (matchedWords >= 1 && matchedNum) || simScore >= 90 -> "high"
                matchedWords >= 1 || simScore >= 40 -> "medium"
                else -> "low"
            }

            val baseAddress = buildCleanCandidateAddress(cand, targetCity, rawAddress)
            val extractedAddress = buildString {
                append(baseAddress)
                if (queryPlan.buildingDetails.isNotBlank()) {
                    val fuzzyBase = normalizeForFuzzyCompare(baseAddress)
                    val fuzzyDetail = normalizeForFuzzyCompare(queryPlan.buildingDetails)
                    if (!fuzzyBase.contains(fuzzyDetail)) {
                        if (isNotEmpty()) append("، ")
                        append(queryPlan.buildingDetails)
                    }
                }
            }.ifBlank { FarsiUtils.toFarsiDigits(rawAddress.trim()) }

            val distStr = formatDistanceLabel(distKm)
            val reason = when {
                isApproximateCenterOnly ->
                    "تحلیل آفلاین انجام شد؛ معبر دقیق در حافظه دستگاه نبود و محدوده تقریبی «${cand.title}» انتخاب شد."
                isOfflineLocalSource && cand.neighbourhood.startsWith("سوابق") ->
                    buildString {
                        append("تطابق آفلاین با ${cand.neighbourhood}")
                        if (distStr.isNotBlank()) append(" • فاصله $distStr")
                    }
                isOfflineLocalSource ->
                    buildString {
                        append("تطابق آفلاین با محدوده «${cand.title}»")
                        if (distStr.isNotBlank()) append(" • فاصله $distStr")
                    }
                confidence == "high" ->
                    buildString {
                        append("تطابق بالا با معبر «${cand.title}»")
                        if (distStr.isNotBlank()) append(" • فاصله $distStr")
                    }
                else ->
                    buildString {
                        append("گزینه نزدیک منطبق با «${cand.title}»")
                        if (distStr.isNotBlank()) append(" • فاصله $distStr")
                    }
            }

            ScoredRow(
                cand = cand,
                similarityScore = simScore,
                similarityPercent = simPercent,
                distanceKm = distKm,
                totalScore = totalScore,
                extractedAddress = FarsiUtils.toFarsiDigits(extractedAddress),
                confidence = confidence,
                reason = reason
            )
        }

        val sorted = scored.sortedWith(
            compareByDescending<ScoredRow> { it.totalScore }
                .thenByDescending { it.similarityScore }
                .thenBy { it.distanceKm ?: Double.MAX_VALUE }
        )

        return sorted.mapIndexed { idx, row ->
            RankedAddressCandidate(
                candidate = row.cand,
                rank = idx + 1,
                similarityScore = row.similarityScore,
                similarityPercent = row.similarityPercent,
                distanceKm = row.distanceKm,
                totalScore = row.totalScore,
                extractedAddress = row.extractedAddress,
                confidence = row.confidence,
                reason = row.reason
            )
        }
    }

    /**
     * رتبه‌بندی و انتخاب بهترین گزینه کاملاً آفلاین روی دستگاه (قابل استفاده برای نتایج آنلاین نقشه بلد/OSM
     * و همچنین نتایج محلی آفلاین بدون هیچ تماسی با Firebase / App Check).
     */
    fun rankBestCandidateOffline(
        rawAddress: String,
        queryPlan: NeshanAddressQueryPlan,
        candidates: List<NeshanCandidate>,
        anchorLat: Double? = null,
        anchorLng: Double? = null,
        isOfflineLocalSource: Boolean = false
    ): NeshanAddressMatchResult {
        require(candidates.isNotEmpty()) { "فهرست نتایج برای تطبیق آدرس خالی است." }

        val ranked = rankCandidatesWithMetrics(
            rawAddress = rawAddress,
            queryPlan = queryPlan,
            candidates = candidates,
            anchorLat = anchorLat,
            anchorLng = anchorLng,
            isOfflineLocalSource = isOfflineLocalSource
        )
        val best = ranked.first()
        val originalIdx = candidates.indexOf(best.candidate).let { if (it >= 0) it else 0 }
        return NeshanAddressMatchResult(
            bestCandidateIndex = originalIdx,
            selectedCandidate = best.candidate,
            extractedAddress = best.extractedAddress,
            confidence = best.confidence,
            reason = best.reason
        )
    }

    fun formatDistanceLabel(distanceKm: Double?): String {
        if (distanceKm == null || distanceKm.isNaN() || distanceKm.isInfinite()) return ""
        return if (distanceKm < 1.0) {
            val meters = (distanceKm * 1000.0).toInt().coerceAtLeast(10)
            "${FarsiUtils.toFarsiDigits(meters.toString())} متر"
        } else if (distanceKm < 10.0) {
            val formatted = String.format(Locale.US, "%.1f", distanceKm).removeSuffix(".0")
            "${FarsiUtils.toFarsiDigits(formatted)} کیلومتر"
        } else {
            val km = distanceKm.toInt()
            "${FarsiUtils.toFarsiDigits(km.toString())} کیلومتر"
        }
    }

    private fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return r * c
    }

    private fun buildWordBigrams(tokens: List<String>): List<String> {
        if (tokens.size < 2) return emptyList()
        return (0 until tokens.lastIndex).map { i -> "${tokens[i]} ${tokens[i + 1]}" }
    }

    private fun buildCleanCandidateAddress(
        chosen: NeshanCandidate,
        targetCity: String,
        rawAddress: String
    ): String {
        val candAddr = chosen.address.trim()
        val candTitle = chosen.title.trim()
        val isGenericTitle = candTitle.startsWith("مرکز شهر ") ||
            candTitle.startsWith("حوالی ") ||
            candTitle == "محدوده فعلی نقشه" ||
            candTitle.startsWith("نشانی ثبت‌شده مشترک:") ||
            candTitle.startsWith("سوابق سفارش قبلی:")

        val base = when {
            candAddr.isNotBlank() && candTitle.isNotBlank() && !isGenericTitle &&
                !normalizeForFuzzyCompare(candAddr).contains(normalizeForFuzzyCompare(candTitle)) ->
                "$candAddr، $candTitle"
            candAddr.isNotBlank() -> candAddr
            !isGenericTitle && candTitle.isNotBlank() -> candTitle
            else -> rawAddress.trim()
        }

        if (targetCity.isNotBlank() && !normalizeForFuzzyCompare(base).contains(normalizeForFuzzyCompare(targetCity))) {
            return "$targetCity، $base"
        }
        return base
    }

    private fun tokenizeMeaningful(raw: String): List<String> {
        return normalizeForFuzzyCompare(raw)
            .split(' ')
            .asSequence()
            .map { it.trim() }
            .filter { tok ->
                tok.isNotBlank() &&
                    (tok.all(Char::isDigit) || (tok.length >= 2 && tok !in GENERIC_ADDRESS_STOP_WORDS))
            }
            .distinct()
            .toList()
    }

    private fun extractStandaloneNumbers(raw: String): Set<String> {
        return Regex("\\b[0-9]{1,4}\\b")
            .findAll(FarsiUtils.toEnglishDigits(raw))
            .map { it.value }
            .toSet()
    }

    private fun countTokenOverlap(
        queryTokens: List<String>,
        candidateText: String,
        fuzzyFullQuery: String
    ): Int {
        if (queryTokens.isEmpty() || candidateText.isBlank()) return 0
        val fuzzyCand = normalizeForFuzzyCompare(candidateText)
        var hits = 0
        for (tok in queryTokens) {
            if (tok.all(Char::isDigit)) {
                val candNums = extractStandaloneNumbers(fuzzyCand)
                if (tok in candNums) hits += 2
            } else if (fuzzyCand.contains(tok)) {
                hits += if (tok.length >= 5) 3 else 2
            }
        }
        if (fuzzyFullQuery.length >= 5 && fuzzyCand.contains(fuzzyFullQuery)) {
            hits += 4
        }
        return hits
    }

    private fun isValidIranCoord(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        return abs(lat) > 0.1 && abs(lng) > 0.1 && lat in 24.0..41.0 && lng in 43.0..64.0
    }
}
