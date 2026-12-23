package com.example.utils

import kotlin.math.hypot

data class IranCityInfo(
    val name: String,
    val centerLat: Double,
    val centerLng: Double,
    val metroRadiusKm: Double = 35.0,
    val sweepDeltaLat: Double = 0.085,
    val sweepDeltaLng: Double = 0.11
)

object IranCityLocator {

    private val MAJOR_CITIES = listOf(
        IranCityInfo("تهران", 35.6992, 51.3380, metroRadiusKm = 45.0, sweepDeltaLat = 0.11, sweepDeltaLng = 0.16),
        IranCityInfo("مشهد", 36.2972, 59.6067, metroRadiusKm = 40.0, sweepDeltaLat = 0.095, sweepDeltaLng = 0.13),
        IranCityInfo("اصفهان", 32.6546, 51.6680, metroRadiusKm = 38.0, sweepDeltaLat = 0.09, sweepDeltaLng = 0.12),
        IranCityInfo("شیراز", 29.5918, 52.5837, metroRadiusKm = 35.0, sweepDeltaLat = 0.085, sweepDeltaLng = 0.11),
        IranCityInfo("تبریز", 38.0962, 46.2738, metroRadiusKm = 32.0, sweepDeltaLat = 0.08, sweepDeltaLng = 0.10),
        IranCityInfo("کرج", 35.8400, 50.9391, metroRadiusKm = 30.0, sweepDeltaLat = 0.075, sweepDeltaLng = 0.10),
        IranCityInfo("قم", 34.6416, 50.8746, metroRadiusKm = 28.0, sweepDeltaLat = 0.07, sweepDeltaLng = 0.09),
        IranCityInfo("اهواز", 31.3183, 48.6706, metroRadiusKm = 32.0, sweepDeltaLat = 0.08, sweepDeltaLng = 0.10),
        IranCityInfo("کرمانشاه", 34.3142, 47.0650, metroRadiusKm = 28.0, sweepDeltaLat = 0.07, sweepDeltaLng = 0.09),
        IranCityInfo("ارومیه", 37.5527, 45.0761, metroRadiusKm = 28.0, sweepDeltaLat = 0.07, sweepDeltaLng = 0.09),
        IranCityInfo("رشت", 37.2808, 49.5832, metroRadiusKm = 25.0, sweepDeltaLat = 0.065, sweepDeltaLng = 0.085),
        IranCityInfo("زاهدان", 29.4963, 60.8629, metroRadiusKm = 28.0, sweepDeltaLat = 0.07, sweepDeltaLng = 0.09),
        IranCityInfo("همدان", 34.7989, 48.5150, metroRadiusKm = 25.0, sweepDeltaLat = 0.065, sweepDeltaLng = 0.085),
        IranCityInfo("کرمان", 30.2839, 57.0834, metroRadiusKm = 30.0, sweepDeltaLat = 0.075, sweepDeltaLng = 0.095),
        IranCityInfo("یزد", 31.8974, 54.3569, metroRadiusKm = 28.0, sweepDeltaLat = 0.07, sweepDeltaLng = 0.09),
        IranCityInfo("اردبیل", 38.2498, 48.2933, metroRadiusKm = 25.0, sweepDeltaLat = 0.065, sweepDeltaLng = 0.085),
        IranCityInfo("بندرعباس", 27.1832, 56.2666, metroRadiusKm = 28.0, sweepDeltaLat = 0.07, sweepDeltaLng = 0.09),
        IranCityInfo("اراک", 34.0954, 49.7013, metroRadiusKm = 25.0, sweepDeltaLat = 0.065, sweepDeltaLng = 0.085),
        IranCityInfo("قزوین", 36.2688, 50.0041, metroRadiusKm = 25.0, sweepDeltaLat = 0.065, sweepDeltaLng = 0.085),
        IranCityInfo("زنجان", 36.6736, 48.4787, metroRadiusKm = 24.0, sweepDeltaLat = 0.06, sweepDeltaLng = 0.08),
        IranCityInfo("سنندج", 35.3144, 46.9923, metroRadiusKm = 24.0, sweepDeltaLat = 0.06, sweepDeltaLng = 0.08),
        IranCityInfo("گرگان", 36.8427, 54.4439, metroRadiusKm = 24.0, sweepDeltaLat = 0.06, sweepDeltaLng = 0.08),
        IranCityInfo("ساری", 36.5633, 53.0601, metroRadiusKm = 24.0, sweepDeltaLat = 0.06, sweepDeltaLng = 0.08),
        IranCityInfo("خرم‌آباد", 33.4878, 48.3558, metroRadiusKm = 24.0, sweepDeltaLat = 0.06, sweepDeltaLng = 0.08),
        IranCityInfo("نیشابور", 36.2133, 58.7958, metroRadiusKm = 22.0, sweepDeltaLat = 0.055, sweepDeltaLng = 0.075),
        IranCityInfo("سبزوار", 36.2126, 57.6819, metroRadiusKm = 22.0, sweepDeltaLat = 0.055, sweepDeltaLng = 0.075),
        IranCityInfo("کاشان", 33.9850, 51.4100, metroRadiusKm = 22.0, sweepDeltaLat = 0.055, sweepDeltaLng = 0.075),
        IranCityInfo("بوشهر", 28.9234, 50.8203, metroRadiusKm = 24.0, sweepDeltaLat = 0.06, sweepDeltaLng = 0.08),
        IranCityInfo("بجنورد", 37.4747, 57.3290, metroRadiusKm = 22.0, sweepDeltaLat = 0.055, sweepDeltaLng = 0.075),
        IranCityInfo("بیرجند", 32.8663, 59.2211, metroRadiusKm = 22.0, sweepDeltaLat = 0.055, sweepDeltaLng = 0.075)
    )

    private val STREET_OR_DISTRICT_PREFIXES = listOf(
        "محله", "بلوار", "خیابان", "کوچه", "میدان", "بزرگراه", "آزادراه", "جاده",
        "بن‌بست", "بن بست", "پاساژ", "شهرک", "کوی", "منطقه", "فاز", "پلاک"
    )

    fun approxDistanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = (lat1 - lat2) * 111.0
        val dLng = (lng1 - lng2) * 90.0
        return hypot(dLat, dLng)
    }

    fun detectCityByCoords(lat: Double, lng: Double): IranCityInfo? {
        return MAJOR_CITIES
            .filter { approxDistanceKm(lat, lng, it.centerLat, it.centerLng) <= it.metroRadiusKm }
            .minByOrNull { approxDistanceKm(lat, lng, it.centerLat, it.centerLng) }
    }

    fun findByName(rawCity: String?): IranCityInfo? {
        val clean = rawCity?.trim()?.removePrefix("شهر ")?.removePrefix("شهرستان ")?.trim().orEmpty()
        if (clean.isBlank()) return null
        return MAJOR_CITIES.firstOrNull { clean.equals(it.name, ignoreCase = true) || clean.contains(it.name) }
    }

    fun isValidCityName(candidate: String?): Boolean {
        val clean = candidate?.trim().orEmpty()
        if (clean.length < 2) return false
        if (clean.equals("null", ignoreCase = true)) return false
        if (clean.any { it.isDigit() }) return false
        return STREET_OR_DISTRICT_PREFIXES.none { prefix ->
            clean.startsWith(prefix) || clean.contains("$prefix ")
        }
    }

    /**
     * تولید ۵ نقطه پوشش‌دهنده کل شهر (مرکز شهر + ۴ بخش جغرافیایی) برای غلبه بر محدودیت شعاع محلی API نشان.
     */
    fun citySweepPoints(anchorLat: Double, anchorLng: Double, cityInfo: IranCityInfo?): List<Pair<Double, Double>> {
        val cLat = cityInfo?.centerLat ?: anchorLat
        val cLng = cityInfo?.centerLng ?: anchorLng
        val dLat = cityInfo?.sweepDeltaLat ?: 0.085
        val dLng = cityInfo?.sweepDeltaLng ?: 0.11
        return listOf(
            cLat to cLng,
            (cLat + dLat) to (cLng - dLng),
            (cLat + dLat) to (cLng + dLng),
            (cLat - dLat) to (cLng - dLng),
            (cLat - dLat) to (cLng + dLng)
        )
    }
}
