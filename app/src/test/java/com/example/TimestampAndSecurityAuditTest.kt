package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.call.CustomerCallCache
import com.example.data.model.Customer
import com.example.data.model.ManagerSession
import com.example.data.remote.ManagerSupabaseConfig
import com.example.utils.TimestampUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimestampAndSecurityAuditTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CustomerCallCache.clearAll(context)
        ManagerSupabaseConfig(context).clearSession()
    }

    @Test
    fun `TimestampUtils parses Postgres microsecond timestamps accurately`() {
        val microIso = "2026-11-17T07:10:00.123456+00:00"
        val msIso = "2026-11-17T07:10:00.123Z"
        val parsedMicro = TimestampUtils.parseIsoTimestampMs(microIso)
        val parsedMs = TimestampUtils.parseIsoTimestampMs(msIso)

        assertTrue(parsedMicro > 0L)
        assertEquals(parsedMs, parsedMicro)

        val shortFraction = TimestampUtils.parseIsoTimestampMs("2026-11-17T07:10:00.5Z")
        assertEquals(parsedMs + 377L, shortFraction)

        val tehranOffset = TimestampUtils.parseIsoTimestampMs("2026-11-17T10:40:00.123000+03:30")
        assertEquals(parsedMs, tehranOffset)

        assertEquals(0L, TimestampUtils.parseIsoTimestampMs("not-a-timestamp"))
        assertTrue(TimestampUtils.parseIsoTimestampMs(TimestampUtils.nowIsoUtc()) > 0L)
    }

    @Test
    fun `phonesMatch prevents mobile vs landline tail collision while matching valid landline and mobile formats`() {
        assertTrue(CustomerCallCache.phonesMatch("09121234567", "+989121234567"))
        assertTrue(CustomerCallCache.phonesMatch("00989121234567", "۰۹۱۲۱۲۳۴۵۶۷"))
        assertTrue(CustomerCallCache.phonesMatch("02188776655", "88776655"))

        // Critical: mobile 09123456789 must NEVER collide with landline 05123456789
        assertFalse(CustomerCallCache.phonesMatch("09123456789", "05123456789"))
        assertFalse(CustomerCallCache.phonesMatch("09123456789", "123456789"))
        assertFalse(CustomerCallCache.phonesMatch("09121112233", "09121112234"))
    }

    @Test
    fun `upsertCustomer preserves existing customers and ordersCount and clearAll wipes cache`() {
        val c1 = Customer(
            id = "c1",
            subscriptionCode = "ZM-801",
            name = "مشتری اول",
            phone = "09121111111",
            address = "آدرس اول",
            ordersCount = 4
        )
        val c2 = Customer(
            id = "c2",
            subscriptionCode = "ZM-802",
            name = "مشتری دوم",
            phone = "09122222222",
            address = "آدرس دوم",
            ordersCount = 2
        )
        CustomerCallCache.saveCustomersAndOrders(context, listOf(c1, c2), emptyList(), "قالیشویی زمرد")

        // Targeted lookup upsert of a 3rd caller must NOT wipe c1/c2 or zero out ordersCount
        val c3 = Customer(
            id = "c3",
            subscriptionCode = "ZM-803",
            name = "مشتری سوم",
            phone = "+989123333333",
            address = "آدرس سوم",
            ordersCount = 5
        )
        CustomerCallCache.upsertCustomer(context, c3)

        assertEquals(3, CustomerCallCache.getCachedCustomerCount(context))
        assertEquals(4, CustomerCallCache.findCustomerByPhone(context, "09121111111")?.ordersCount)
        assertEquals("مشتری سوم", CustomerCallCache.findCustomerByPhone(context, "09123333333")?.name)
        assertEquals("قالیشویی زمرد", CustomerCallCache.getCachedWorkshopName(context))

        // SignOut cleanup wipes all customer PII and workshop name
        CustomerCallCache.clearAll(context)
        assertEquals(0, CustomerCallCache.getCachedCustomerCount(context))
        assertNull(CustomerCallCache.findCustomerByPhone(context, "09121111111"))
        assertEquals("منشی هوشمند", CustomerCallCache.getCachedWorkshopName(context))
    }

    @Test
    fun `ManagerSupabaseConfig enforces https, persists encrypted session, and clears email on signOut`() {
        val cfg = ManagerSupabaseConfig(context)

        // Plain HTTP URL must be rejected
        cfg.savePanelConfig("http://insecure.example.com", "http://bad.supabase.co", "abcdefghijklmnopqrstuvwx")
        assertEquals("", cfg.getPanelUrl())

        cfg.savePanelConfig(
            panelUrl = "https://panel.example.com/",
            supabaseUrl = "https://validref12345.supabase.co/",
            anonKey = "sb_publishable_1234567890abcdef1234567890"
        )
        assertEquals("https://panel.example.com", cfg.getPanelUrl())
        assertEquals("https://validref12345.supabase.co", cfg.getUrl())
        assertEquals("validref12345.supabase.co", cfg.getSupabaseHost())

        val session = ManagerSession(
            accessToken = "jwt-access-token",
            refreshToken = "jwt-refresh-token",
            email = "admin@example.com",
            userId = "uid-1",
            expiresAtEpochSec = 9_999_999_999L
        )
        cfg.saveSession(session)
        val loaded = cfg.loadSession()
        assertNotNull(loaded)
        assertEquals("jwt-access-token", loaded?.accessToken)
        assertEquals("admin@example.com", cfg.getLastEmail())

        cfg.clearSession()
        assertNull(cfg.loadSession())
        assertEquals("", cfg.getLastEmail())
    }

    @Test
    fun `candidateDriverQueries starts with driver_id without id and never requests api_key`() {
        val client = com.example.data.remote.ManagerSupabaseClient(ManagerSupabaseConfig(context))
        val queries = client.candidateDriverQueries()
        assertTrue(queries.isNotEmpty())
        val primary = queries.first()
        assertTrue(primary.contains("driver_id"))
        assertFalse(primary.contains("select=id,"))
        assertFalse(queries.any { it.contains("api_key") })
    }

    @Test
    fun `mergeAndRankCityCandidates deduplicates nearby results and ranks whole-city matches first`() {
        val client = com.example.data.remote.ManagerSupabaseClient(ManagerSupabaseConfig(context))
        val mashhadAnchorLat = 36.2972
        val mashhadAnchorLng = 59.6067

        val farTehran = com.example.data.model.NeshanCandidate(
            title = "بلوار سجاد تهران",
            address = "تهران، بلوار سجاد",
            lat = 35.7219,
            lng = 51.3347
        )
        val mashhadSajjadWest = com.example.data.model.NeshanCandidate(
            title = "بلوار سجاد",
            address = "مشهد، بلوار سجاد، سجاد ۱۰",
            lat = 36.3185,
            lng = 59.5461
        )
        val mashhadSajjadDup = com.example.data.model.NeshanCandidate(
            title = "سجاد",
            address = "سجاد",
            lat = 36.31855,
            lng = 59.54615
        )
        val mashhadVakilabad = com.example.data.model.NeshanCandidate(
            title = "قاسم‌آباد",
            address = "مشهد، قاسم‌آباد، بلوار شاهد",
            lat = 36.3630,
            lng = 59.4900
        )

        val merged = client.mergeAndRankCityCandidates(
            primaryCityScoped = listOf(farTehran, mashhadSajjadDup),
            geocodeCandidates = listOf(mashhadSajjadWest),
            secondaryRaw = listOf(mashhadVakilabad),
            resolvedCity = "مشهد",
            anchorLat = mashhadAnchorLat,
            anchorLng = mashhadAnchorLng
        )

        // Duplicate at 36.3185/59.5461 must collapse keeping the fuller address
        assertEquals(3, merged.size)
        assertTrue(merged[0].address.contains("مشهد"))
        assertTrue(merged[1].address.contains("مشهد"))
        assertEquals("مشهد، بلوار سجاد، سجاد ۱۰", merged.first { it.lat > 36.31 && it.lat < 36.32 }.address)
        assertEquals("تهران، بلوار سجاد", merged.last().address)
    }

    @Test
    fun `IranCityLocator detects Mashhad from edge coords and builds 5-sector city sweep without street tokens`() {
        val detected = com.example.utils.IranCityLocator.detectCityByCoords(36.3290, 59.6871)
        assertNotNull(detected)
        assertEquals("مشهد", detected?.name)

        assertFalse(com.example.utils.IranCityLocator.isValidCityName("بلوار طبرسی شمالی"))
        assertFalse(com.example.utils.IranCityLocator.isValidCityName("محله احمدآباد"))
        assertTrue(com.example.utils.IranCityLocator.isValidCityName("مشهد"))

        val points = com.example.utils.IranCityLocator.citySweepPoints(36.3290, 59.6871, detected)
        assertEquals(5, points.size)
        // Must span distinct west/east & north/south sectors around true Mashhad center
        assertTrue(points.any { it.second < 59.50 })
        assertTrue(points.any { it.second > 59.70 })

        // Query relevance ranks exact street/boulevard hit above unrelated local shop
        val client = com.example.data.remote.ManagerSupabaseClient(ManagerSupabaseConfig(context))
        val localShop = com.example.data.model.NeshanCandidate(
            title = "سوپرمارکت وکیل",
            address = "مشهد، طبرسی شمالی",
            lat = 36.3291,
            lng = 59.6872
        )
        val mainBlvd = com.example.data.model.NeshanCandidate(
            title = "بلوار وکیل آباد",
            address = "مشهد، بلوار وکیل آباد",
            neighbourhood = "وکیل آباد",
            lat = 36.3210,
            lng = 59.4950
        )
        val ranked = client.mergeAndRankCityCandidates(
            primaryCityScoped = listOf(localShop),
            geocodeCandidates = emptyList(),
            secondaryRaw = listOf(mainBlvd),
            resolvedCity = "مشهد",
            anchorLat = 36.2972,
            anchorLng = 59.6067,
            searchTerm = "وکیل آباد"
        )
        assertEquals("بلوار وکیل آباد", ranked.first().title)
    }

    @Test
    fun `extractInvoiceRouteTemplateFromScript and buildCustomerInvoiceUrl resolve invoice links accurately`() {
        val client = com.example.data.remote.ManagerSupabaseClient(ManagerSupabaseConfig(context))

        val templateJs = "const url=`\${window.location.origin}/invoice/\${order.tracking_code}`;"
        assertEquals("/invoice/{code}", client.extractInvoiceRouteTemplateFromScript(templateJs))

        val routerJs = """createHashRouter([{path:"/track/:code",element:e}])"""
        assertEquals("/#/track/{code}", client.extractInvoiceRouteTemplateFromScript(routerJs))

        val queryJs = """const q="/?invoice="+encodeURIComponent(id);"""
        assertEquals("/?invoice={code}", client.extractInvoiceRouteTemplateFromScript(queryJs))

        val ordDefault = com.example.data.model.Order(
            id = "ord-99",
            trackingCode = "IR-1405-1007",
            subscriptionCode = "ZM-805",
            customerName = "مشتری",
            customerPhone = "09150000000",
            customerAddress = "آدرس"
        )
        assertEquals(
            "https://panel.example.ir/zm805-ir14051007",
            com.example.utils.NavigationUtils.buildCustomerInvoiceUrl(
                order = ordDefault,
                workshopPanelBaseUrl = "https://panel.example.ir/",
                fallbackPanelUrl = "https://iran.yaselectrical.ir/"
            )
        )
        assertEquals(
            "https://iran.yaselectrical.ir/zm805-ir14051007",
            com.example.utils.NavigationUtils.buildCustomerInvoiceUrl(
                order = ordDefault,
                workshopPanelBaseUrl = "",
                fallbackPanelUrl = "https://iran.yaselectrical.ir"
            )
        )
        val ordEmptySub = ordDefault.copy(subscriptionCode = "")
        assertEquals(
            "https://iran.yaselectrical.ir/zm802-ir14051007",
            com.example.utils.NavigationUtils.buildCustomerInvoiceUrl(
                order = ordEmptySub,
                workshopPanelBaseUrl = "",
                fallbackPanelUrl = "https://iran.yaselectrical.ir"
            )
        )
    }

    @Test
    fun `parseBaladCandidates parses Balad v5 results and GeoJSON features with plaque`() {
        val client = com.example.data.remote.ManagerSupabaseClient(ManagerSupabaseConfig(context))

        val baladV5Json = """
            {
              "results": [
                {
                  "maintext": "کوچه شهید بهشتی",
                  "subtitle": "مشهد، بلوار سجاد، سجاد ۱۰",
                  "neighborhood_name": "سجاد",
                  "plaque": "14",
                  "center_point": { "lat": 36.3185, "lng": 59.5461 }
                },
                {
                  "type": "Feature",
                  "geometry": { "coordinates": [59.5050, 36.3220] },
                  "properties": {
                    "title": "وکیل آباد ۱۸",
                    "address": "مشهد، بلوار وکیل آباد، پلاک ۱۸",
                    "neighborhood": "وکیل آباد"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = client.parseBaladCandidates(baladV5Json, fallbackTerm = "سجاد")
        assertEquals(2, parsed.size)

        assertEquals("کوچه شهید بهشتی", parsed[0].title)
        assertTrue(parsed[0].address.contains("پلاک 14"))
        assertEquals("سجاد", parsed[0].neighbourhood)
        assertEquals(36.3185, parsed[0].lat, 1e-5)
        assertEquals(59.5461, parsed[0].lng, 1e-5)

        assertEquals("وکیل آباد ۱۸", parsed[1].title)
        assertEquals(36.3220, parsed[1].lat, 1e-5)
        assertEquals(59.5050, parsed[1].lng, 1e-5)

        val reverseJson = """
            {
              "formatted_address": "تهران، خیابان ولیعصر، کوچه پنجم",
              "components": { "city": "تهران", "plaque": "22" }
            }
        """.trimIndent()
        val reverseAddr = client.parseBaladReverseAddress(reverseJson)
        assertNotNull(reverseAddr)
        assertTrue(reverseAddr!!.contains("خیابان ولیعصر"))
        assertTrue(reverseAddr.contains("پلاک 22"))

        val baladKey = ManagerSupabaseConfig(context).getBaladApiKey()
        assertFalse(baladKey.contains("placeholder", ignoreCase = true))
    }
}
