package com.example

import com.example.ai.OfflinePersianAddressAnalyzer
import com.example.data.model.Customer
import com.example.data.model.NeshanCandidate
import com.example.data.model.Order
import com.example.data.model.WorkshopSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePersianAddressAnalyzerTest {

    @Test
    fun `extractQueryPlan expands colloquial Persian abbreviations and strips building details`() {
        val plan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = "خ سعادت اباد ک 5 پ 12 ط 3 زنگ 2",
            workshopCity = "تهران"
        )

        assertEquals("تهران", plan.detectedCity)
        assertTrue(plan.primaryNeshanQuery.contains("خیابان سعادت آباد"))
        assertTrue(plan.primaryNeshanQuery.contains("کوچه 5"))
        assertEquals("خیابان سعادت آباد", plan.fallbackNeshanQuery)
        assertTrue(plan.buildingDetails.contains("پلاک ۱۲"))
        assertTrue(plan.buildingDetails.contains("طبقه ۳"))
        assertTrue(plan.buildingDetails.contains("زنگ ۲"))
    }

    @Test
    fun `detectCity preserves workshop city for generic streets and detects unique city districts`() {
        val mashhadPlan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = "بلوار وکیل آباد ۱۸ پلاک ۵",
            workshopCity = "تهران"
        )
        assertEquals("مشهد", mashhadPlan.detectedCity)

        val workshopCityPlan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = "خیابان آزادی کوچه ۱۰ پلاک ۴",
            workshopCity = "شیراز"
        )
        assertEquals("شیراز", workshopCityPlan.detectedCity)
    }

    @Test
    fun `buildLocalOfflineCandidates finds saved customer and past order coordinates without internet`() {
        val plan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = "مشهد بلوار کوثر شمالی ۶ پلاک ۳۴",
            workshopCity = "مشهد"
        )
        val customers = listOf(
            Customer(
                id = "c1",
                subscriptionCode = "ZM1001",
                name = "حسین محمدی",
                phone = "09151234567",
                address = "مشهد، بلوار کوثر، کوثر شمالی ۶، پلاک ۳۰",
                lat = 36.3112,
                lng = 59.5123
            )
        )
        val orders = listOf(
            Order(
                id = "o1",
                trackingCode = "ZM2001",
                customerName = "مریم نوری",
                customerPhone = "09159998877",
                customerAddress = "مشهد، بلوار احمدآباد",
                lat = 36.2869,
                lng = 59.5758
            )
        )

        val candidates = OfflinePersianAddressAnalyzer.buildLocalOfflineCandidates(
            rawAddress = "مشهد بلوار کوثر شمالی ۶ پلاک ۳۴",
            queryPlan = plan,
            customers = customers,
            orders = orders,
            workshop = WorkshopSettings(city = "مشهد", lat = 36.2972, lng = 59.6067)
        )

        assertTrue(candidates.isNotEmpty())
        val match = OfflinePersianAddressAnalyzer.rankBestCandidateOffline(
            rawAddress = "مشهد بلوار کوثر شمالی ۶ پلاک ۳۴",
            queryPlan = plan,
            candidates = candidates,
            isOfflineLocalSource = true
        )

        assertEquals(36.3112, match.selectedCandidate.lat, 0.0001)
        assertEquals(59.5123, match.selectedCandidate.lng, 0.0001)
        assertTrue(match.extractedAddress.contains("پلاک ۳۴"))
        assertTrue(match.reason.contains("آفلاین"))
    }

    @Test
    fun `buildLocalOfflineCandidates falls back to built-in Iranian district gazetteer and city center`() {
        val districtPlan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = "شیراز معالی اباد ک 11 واحد 4",
            workshopCity = "تهران"
        )
        val districtCandidates = OfflinePersianAddressAnalyzer.buildLocalOfflineCandidates(
            rawAddress = "شیراز معالی اباد ک 11 واحد 4",
            queryPlan = districtPlan,
            customers = emptyList(),
            orders = emptyList(),
            workshop = WorkshopSettings(city = "تهران", lat = 35.6992, lng = 51.3380)
        )
        val districtMatch = OfflinePersianAddressAnalyzer.rankBestCandidateOffline(
            rawAddress = "شیراز معالی اباد ک 11 واحد 4",
            queryPlan = districtPlan,
            candidates = districtCandidates,
            isOfflineLocalSource = true
        )
        assertEquals(29.6708, districtMatch.selectedCandidate.lat, 0.01)
        assertEquals("high", districtMatch.confidence)
        assertTrue(districtMatch.extractedAddress.contains("واحد ۴"))

        val unknownStreetPlan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = "سبزوار خیابان بیهق پلاک ۱۰",
            workshopCity = "مشهد"
        )
        val cityCandidates = OfflinePersianAddressAnalyzer.buildLocalOfflineCandidates(
            rawAddress = "سبزوار خیابان بیهق پلاک ۱۰",
            queryPlan = unknownStreetPlan,
            customers = emptyList(),
            orders = emptyList(),
            workshop = WorkshopSettings(city = "مشهد", lat = 36.2972, lng = 59.6067)
        )
        val cityMatch = OfflinePersianAddressAnalyzer.rankBestCandidateOffline(
            rawAddress = "سبزوار خیابان بیهق پلاک ۱۰",
            queryPlan = unknownStreetPlan,
            candidates = cityCandidates,
            isOfflineLocalSource = true
        )
        assertEquals("low", cityMatch.confidence)
        assertEquals(36.2126, cityMatch.selectedCandidate.lat, 0.01)
        assertTrue(cityMatch.extractedAddress.contains("پلاک ۱۰"))
    }

    @Test
    fun `rankBestCandidateOffline picks exact street and alley number among map candidates`() {
        val plan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = "مشهد وکیل اباد 18 پلاک 12",
            workshopCity = "مشهد"
        )
        val candidates = listOf(
            NeshanCandidate(
                title = "بلوار احمدآباد",
                address = "مشهد، بلوار احمدآباد",
                neighbourhood = "احمدآباد",
                lat = 36.2869,
                lng = 59.5758
            ),
            NeshanCandidate(
                title = "وکیل آباد ۲۲",
                address = "مشهد، بلوار وکیل آباد، وکیل آباد ۲۲",
                neighbourhood = "وکیل آباد",
                lat = 36.3250,
                lng = 59.4980
            ),
            NeshanCandidate(
                title = "وکیل آباد ۱۸",
                address = "مشهد، بلوار وکیل آباد، وکیل آباد ۱۸",
                neighbourhood = "وکیل آباد",
                lat = 36.3220,
                lng = 59.5050
            )
        )

        val match = OfflinePersianAddressAnalyzer.rankBestCandidateOffline(
            rawAddress = "مشهد وکیل اباد 18 پلاک 12",
            queryPlan = plan,
            candidates = candidates,
            isOfflineLocalSource = false
        )

        assertEquals(2, match.bestCandidateIndex)
        assertEquals("وکیل آباد ۱۸", match.selectedCandidate.title)
        assertEquals("high", match.confidence)
        assertTrue(match.extractedAddress.contains("پلاک ۱۲"))
    }

    @Test
    fun `rankCandidatesWithMetrics orders equal-similarity candidates by proximity and formats distance`() {
        val plan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = "مشهد بلوار آزادی",
            workshopCity = "مشهد"
        )
        // مرجع: نزدیک مرکز مشهد (36.2972, 59.6067)
        val farSameStreet = NeshanCandidate(
            title = "بلوار آزادی",
            address = "مشهد، انتهای بلوار آزادی",
            neighbourhood = "آزادی",
            lat = 36.3850,
            lng = 59.4600
        )
        val nearSameStreet = NeshanCandidate(
            title = "بلوار آزادی",
            address = "مشهد، بلوار آزادی، سه‌راه فردوسی",
            neighbourhood = "آزادی",
            lat = 36.3040,
            lng = 59.5990
        )
        val unrelatedNear = NeshanCandidate(
            title = "خیابان امام خمینی",
            address = "مشهد، خیابان امام خمینی",
            neighbourhood = "مرکز شهر",
            lat = 36.2975,
            lng = 59.6060
        )

        val ranked = OfflinePersianAddressAnalyzer.rankCandidatesWithMetrics(
            rawAddress = "مشهد بلوار آزادی",
            queryPlan = plan,
            candidates = listOf(farSameStreet, unrelatedNear, nearSameStreet),
            anchorLat = 36.2972,
            anchorLng = 59.6067
        )

        assertEquals(3, ranked.size)
        // شبیه‌ترین + نزدیک‌ترین باید رتبه ۱ باشد
        assertEquals(nearSameStreet.lat, ranked[0].candidate.lat, 0.0001)
        assertEquals(1, ranked[0].rank)
        // گزینه هم‌نامِ دورتر باید قبل از خیابان نامرتبط قرار گیرد یا امتیاز شباهت بالاتری داشته باشد
        assertTrue(ranked[0].similarityPercent >= ranked[2].similarityPercent)
        assertTrue((ranked[0].distanceKm ?: 99.0) < (ranked[1].distanceKm ?: 99.0) || ranked[0].similarityScore > ranked[1].similarityScore)
        assertEquals("۵۰۰ متر", OfflinePersianAddressAnalyzer.formatDistanceLabel(0.5))
        assertTrue(OfflinePersianAddressAnalyzer.formatDistanceLabel(2.4).contains("کیلومتر"))
    }

    @Test
    fun `extractQueryPlan populates queryWithPlaque and rankCandidatesWithMetrics boosts matching plaque`() {
        val rawAddress = "تهران خیابان ولیعصر کوچه ۵ پلاک ۱۲ واحد ۳"
        val plan = OfflinePersianAddressAnalyzer.extractQueryPlan(
            rawAddress = rawAddress,
            workshopCity = "تهران"
        )

        assertTrue(plan.queryWithPlaque.contains("پلاک 12"))
        assertTrue(!plan.primaryNeshanQuery.contains("پلاک"))
        assertEquals("تهران", plan.detectedCity)

        val wrongPlaque = NeshanCandidate(
            title = "کوچه ۵، پلاک ۱۸",
            address = "تهران، خیابان ولیعصر، کوچه ۵، پلاک ۱۸",
            neighbourhood = "ولیعصر",
            lat = 35.7510,
            lng = 51.4110
        )
        val exactPlaque = NeshanCandidate(
            title = "کوچه ۵، پلاک ۱۲",
            address = "تهران، خیابان ولیعصر، کوچه ۵، پلاک ۱۲",
            neighbourhood = "ولیعصر",
            lat = 35.7515,
            lng = 51.4115
        )

        val ranked = OfflinePersianAddressAnalyzer.rankCandidatesWithMetrics(
            rawAddress = rawAddress,
            queryPlan = plan,
            candidates = listOf(wrongPlaque, exactPlaque),
            anchorLat = 35.7500,
            anchorLng = 51.4100
        )

        assertEquals(2, ranked.size)
        assertEquals(exactPlaque.lat, ranked[0].candidate.lat, 0.0001)
        assertTrue(ranked[0].similarityScore > ranked[1].similarityScore)
    }
}
