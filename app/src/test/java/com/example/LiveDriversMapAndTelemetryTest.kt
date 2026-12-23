package com.example

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OfflineDataCache
import com.example.data.model.Driver
import com.example.data.remote.ManagerSupabaseClient
import com.example.data.remote.ManagerSupabaseConfig
import com.example.ui.components.LiveDriversMapDialog
import com.example.ui.components.computeFleetCameraFit
import com.example.ui.components.computeGeodesicBearingDeg
import com.example.ui.components.formatRelativeGpsAge
import com.example.ui.components.hasValidDriverGps
import com.example.ui.components.haversineMeters
import com.example.ui.components.latToNormalizedY
import com.example.ui.components.lngToNormalizedX
import com.example.ui.components.normalizedToLatLng
import com.example.ui.components.projectGeoToScreen
import com.example.ui.components.transformCameraByGesture
import com.example.ui.theme.ZomorrodManagerTheme
import com.example.utils.FarsiUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveDriversMapAndTelemetryTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        OfflineDataCache.clearAll(context)
    }

    @After
    fun tearDown() {
        OfflineDataCache.clearAll(context)
    }

    @Test
    fun `parseLiveLocationsMap parses speed, heading, aliases, online status, filters zeros and keeps newest row`() {
        val client = ManagerSupabaseClient(ManagerSupabaseConfig(context))
        val nowMs = Instant.parse("2026-12-06T12:00:00Z").toEpochMilli()

        val rawJson = """
            [
              {
                "driver_id": "drv-1",
                "latitude": 35.7000,
                "longitude": 51.3000,
                "speed_mps": 5.0,
                "heading": 45.0,
                "updated_at": "2026-12-06T11:50:00Z"
              },
              {
                "driver_id": "drv-1",
                "latitude": 35.7219,
                "longitude": 51.3347,
                "speed_mps": 10.0,
                "heading": 180.5,
                "updated_at": "2026-12-06T11:58:30Z"
              },
              {
                "user_id": "drv-2",
                "lat": 36.2972,
                "lng": 59.6067,
                "speed_kmh": 54.0,
                "bearing": 270.0,
                "recorded_at": "2026-12-06T11:59:10Z"
              },
              {
                "driver_id": "drv-stale",
                "latitude": 35.7400,
                "longitude": 51.4000,
                "speed_mps": 0.0,
                "updated_at": "2026-12-06T11:52:00Z"
              },
              {
                "driver_id": "drv-zero",
                "latitude": 0.0,
                "longitude": 0.0,
                "speed_mps": 2.0,
                "updated_at": "2026-12-06T11:59:50Z"
              }
            ]
        """.trimIndent()

        val parsed = client.parseLiveLocationsMap(rawJson, nowMs = nowMs)

        val drv1 = parsed["drv-1"]
        assertNotNull(drv1)
        assertEquals(35.7219, drv1!!.lat, 1e-6)
        assertEquals(51.3347, drv1.lng, 1e-6)
        assertEquals(36, drv1.speedKmh)
        assertEquals(180.5f, drv1.headingDeg, 0.01f)
        assertTrue(drv1.isOnline)

        val drv2 = parsed["drv-2"]
        assertNotNull(drv2)
        assertEquals(36.2972, drv2!!.lat, 1e-6)
        assertEquals(59.6067, drv2.lng, 1e-6)
        assertEquals(54, drv2.speedKmh)
        assertEquals(270f, drv2.headingDeg, 0.01f)
        assertTrue(drv2.isOnline)

        val stale = parsed["drv-stale"]
        assertNotNull(stale)
        assertFalse(stale!!.isOnline)

        assertNull(parsed["drv-zero"])
    }

    @Test
    fun `Mercator projection and pan-pinch gesture transform keep geo markers pixel-locked to tiles`() {
        val markerLat = 36.2972
        val markerLng = 59.6067
        val tileSizePx = 768f
        val viewportW = 1080f
        val viewportH = 1920f

        // Round-trip precision check
        val (rtLat, rtLng) = normalizedToLatLng(lngToNormalizedX(markerLng), latToNormalizedY(markerLat))
        assertEquals(markerLat, rtLat, 1e-6)
        assertEquals(markerLng, rtLng, 1e-6)

        val initialZoom = 15f
        val (beforeX, beforeY) = projectGeoToScreen(
            lat = markerLat,
            lng = markerLng,
            centerLat = markerLat,
            centerLng = markerLng,
            zoom = initialZoom,
            tileSizePx = tileSizePx,
            viewportWidth = viewportW,
            viewportHeight = viewportH
        )
        assertEquals(viewportW / 2f, beforeX, 0.01f)
        assertEquals(viewportH / 2f, beforeY, 0.01f)

        // Pan by (+120px right, -85px up): marker screen position MUST shift by exactly (+120, -85)
        val panned = transformCameraByGesture(
            centerLat = markerLat,
            centerLng = markerLng,
            zoom = initialZoom,
            panX = 120f,
            panY = -85f,
            zoomFactor = 1f,
            centroidX = viewportW / 2f,
            centroidY = viewportH / 2f,
            viewportWidth = viewportW,
            viewportHeight = viewportH,
            tileSizePx = tileSizePx
        )
        val (afterPanX, afterPanY) = projectGeoToScreen(
            lat = markerLat,
            lng = markerLng,
            centerLat = panned.centerLat,
            centerLng = panned.centerLng,
            zoom = panned.zoom,
            tileSizePx = tileSizePx,
            viewportWidth = viewportW,
            viewportHeight = viewportH
        )
        assertEquals(beforeX + 120f, afterPanX, 0.5f)
        assertEquals(beforeY - 85f, afterPanY, 0.5f)

        // Pinch zoom 1.5x centered at (700, 1100): the geo point under (700, 1100) stays fixed!
        val focusLat = 36.2920
        val focusLng = 59.6120
        val (fxBefore, fyBefore) = projectGeoToScreen(
            lat = focusLat,
            lng = focusLng,
            centerLat = markerLat,
            centerLng = markerLng,
            zoom = initialZoom,
            tileSizePx = tileSizePx,
            viewportWidth = viewportW,
            viewportHeight = viewportH
        )
        val zoomed = transformCameraByGesture(
            centerLat = markerLat,
            centerLng = markerLng,
            zoom = initialZoom,
            panX = 0f,
            panY = 0f,
            zoomFactor = 1.5f,
            centroidX = fxBefore,
            centroidY = fyBefore,
            viewportWidth = viewportW,
            viewportHeight = viewportH,
            tileSizePx = tileSizePx
        )
        val (fxAfter, fyAfter) = projectGeoToScreen(
            lat = focusLat,
            lng = focusLng,
            centerLat = zoomed.centerLat,
            centerLng = zoomed.centerLng,
            zoom = zoomed.zoom,
            tileSizePx = tileSizePx,
            viewportWidth = viewportW,
            viewportHeight = viewportH
        )
        assertEquals(fxBefore, fxAfter, 0.5f)
        assertEquals(fyBefore, fyAfter, 0.5f)
        assertTrue(zoomed.zoom > initialZoom)
    }

    @Test
    fun `haversineMeters and computeGeodesicBearingDeg calculate accurate distances and cardinal directions`() {
        val distMeters = haversineMeters(35.7000, 51.3000, 35.7090, 51.3000)
        assertEquals(1000.0, distMeters, 25.0)

        assertEquals(0f, computeGeodesicBearingDeg(35.0, 51.0, 36.0, 51.0), 1f)
        assertEquals(90f, computeGeodesicBearingDeg(35.0, 51.0, 35.0, 52.0), 1f)
        assertEquals(180f, computeGeodesicBearingDeg(36.0, 51.0, 35.0, 51.0), 1f)
        assertEquals(270f, computeGeodesicBearingDeg(35.0, 52.0, 35.0, 51.0), 1f)
    }

    @Test
    fun `RTL LiveDriversMapDialog keeps driver car marker visibly anchored inside viewport after pan gesture`() {
        val driver = Driver(
            id = "DRV-RTL-1",
            name = "رضا احمدی",
            phone = "09121112233",
            isOnline = true,
            currentLat = 36.2972,
            currentLng = 59.6067,
            speedKmh = 42,
            lastLocationEpochMs = System.currentTimeMillis() - 5_000L
        )

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                LiveDriversMapDialog(
                    drivers = listOf(driver),
                    orders = emptyList(),
                    workshopLat = 36.2950,
                    workshopLng = 59.6050,
                    workshopName = "کارگاه تست",
                    neshanApiKey = null,
                    initialSelectedDriverId = driver.id,
                    onRefreshNow = {},
                    onMessageDriver = {},
                    onDismiss = {}
                )
            }
        }

        val mapNode = composeTestRule.onNodeWithTag("live_drivers_fullscreen_map")
        val carNode = composeTestRule.onNodeWithTag("live_car_marker_${driver.id}")
        mapNode.assertIsDisplayed()
        carNode.assertIsDisplayed()

        val mapBounds = mapNode.getBoundsInRoot()
        val initialCarBounds = carNode.getBoundsInRoot()
        // Before drag, car marker must be centered horizontally inside map bounds (not mirrored off-screen!)
        assertTrue(initialCarBounds.left >= mapBounds.left)
        assertTrue(initialCarBounds.right <= mapBounds.right)

        // Pan slightly right (drag 40dp): marker must shift right (+delta > 0), NOT jump off left edge!
        mapNode.performTouchInput {
            val cy = centerY
            val cx = centerX
            down(Offset(cx, cy))
            moveBy(Offset(60f, 0f))
            up()
        }
        composeTestRule.waitForIdle()

        val afterPanCarBounds = carNode.getBoundsInRoot()
        carNode.assertIsDisplayed()
        assertTrue(afterPanCarBounds.left > initialCarBounds.left)
        assertTrue(afterPanCarBounds.right <= mapBounds.right)
    }

    @Test
    fun `hasValidDriverGps and computeFleetCameraFit handle empty, single and fleet bounds`() {
        val noGps = Driver(id = "d0", name = "بدون مکان", phone = "09120000000", currentLat = 0.0, currentLng = 0.0)
        val outOfBounds = Driver(id = "d_bad", name = "خطا", phone = "09120000001", currentLat = 91.0, currentLng = 51.3)
        val validDriver = Driver(id = "d1", name = "احمد", phone = "09121111111", currentLat = 35.7100, currentLng = 51.3300)

        assertFalse(hasValidDriverGps(noGps))
        assertFalse(hasValidDriverGps(outOfBounds))
        assertTrue(hasValidDriverGps(validDriver))

        val emptyFit = computeFleetCameraFit(emptyList(), fallbackLat = 36.2972, fallbackLng = 59.6067)
        assertEquals(36.2972, emptyFit.centerLat, 1e-6)
        assertEquals(59.6067, emptyFit.centerLng, 1e-6)
        assertEquals(13f, emptyFit.zoom, 0.01f)

        val singleFit = computeFleetCameraFit(listOf(35.7100 to 51.3300), fallbackLat = 35.7, fallbackLng = 51.3)
        assertEquals(35.7100, singleFit.centerLat, 1e-6)
        assertEquals(51.3300, singleFit.centerLng, 1e-6)
        assertEquals(15.5f, singleFit.zoom, 0.01f)

        val fleetFit = computeFleetCameraFit(
            listOf(35.7000 to 51.3000, 35.7500 to 51.4000),
            fallbackLat = 35.7,
            fallbackLng = 51.3
        )
        assertEquals(35.7250, fleetFit.centerLat, 1e-6)
        assertEquals(51.3500, fleetFit.centerLng, 1e-6)
        assertEquals(12f, fleetFit.zoom, 0.01f)
    }

    @Test
    fun `formatRelativeGpsAge formats live, seconds, minutes and fallback labels in Farsi`() {
        val nowMs = 1_700_000_000_000L
        assertEquals("هم‌اکنون", formatRelativeGpsAge(nowMs - 5_000L, "12:00", nowMs))
        assertEquals("${FarsiUtils.toFarsiDigits("45")} ثانیه پیش", formatRelativeGpsAge(nowMs - 45_000L, "12:00", nowMs))
        assertEquals("${FarsiUtils.toFarsiDigits("4")} دقیقه پیش", formatRelativeGpsAge(nowMs - 240_000L, "12:00", nowMs))
        assertEquals(FarsiUtils.toFarsiDigits("10:30"), formatRelativeGpsAge(0L, "10:30", nowMs))
        assertEquals("نامشخص", formatRelativeGpsAge(0L, "", nowMs))
    }

    @Test
    fun `OfflineDataCache persists live GPS telemetry fields and secondaryId for drivers`() {
        val drv = Driver(
            id = "DRV-LIVE-1",
            secondaryId = "uuid-driver-99",
            name = "مهدی کریمی",
            phone = "09123456789",
            vehiclePlate = "۱۲ ب ۳۴۵",
            vehicleModel = "وانت آریسان",
            isOnline = true,
            currentLat = 35.7312,
            currentLng = 51.4123,
            speedKmh = 48,
            lastLocationEpochMs = 1_700_000_123_000L,
            lastLocationLabel = "14:25",
            headingDeg = 92.5f
        )

        OfflineDataCache.saveDrivers(context, listOf(drv))
        val loaded = OfflineDataCache.loadDrivers(context)

        assertEquals(1, loaded.size)
        val restored = loaded.first()
        assertEquals("DRV-LIVE-1", restored.id)
        assertEquals("uuid-driver-99", restored.secondaryId)
        assertTrue(restored.isOnline)
        assertEquals(35.7312, restored.currentLat, 1e-6)
        assertEquals(51.4123, restored.currentLng, 1e-6)
        assertEquals(48, restored.speedKmh)
        assertEquals(1_700_000_123_000L, restored.lastLocationEpochMs)
        assertEquals("14:25", restored.lastLocationLabel)
        assertEquals(92.5f, restored.headingDeg, 0.01f)
    }
}
