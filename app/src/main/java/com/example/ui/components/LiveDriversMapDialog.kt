package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.model.Driver
import com.example.data.model.Order
import com.example.data.model.WashStage
import com.example.ui.theme.*
import com.example.utils.FarsiUtils
import com.example.utils.NavigationUtils
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.*

private enum class LiveMapLayer(val label: String) {
    STANDARD("خیابانی"),
    VOYAGER("شهری روشن"),
    SATELLITE("ماهواره‌ای"),
    NIGHT("حالت شب")
}

private const val MAX_MERCATOR_LAT = 85.05112878
private const val MIN_ZOOM = 5f
private const val MAX_ZOOM = 18.5f

internal data class FleetCameraFit(
    val centerLat: Double,
    val centerLng: Double,
    val zoom: Float
)

internal fun isValidGeoCoord(lat: Double, lng: Double): Boolean {
    return lat.isFinite() &&
        lng.isFinite() &&
        lat in -MAX_MERCATOR_LAT..MAX_MERCATOR_LAT &&
        lng in -180.0..180.0 &&
        (abs(lat) > 0.0001 || abs(lng) > 0.0001)
}

internal fun hasValidDriverGps(driver: Driver): Boolean {
    return isValidGeoCoord(driver.currentLat, driver.currentLng)
}

internal fun lngToNormalizedX(lng: Double): Double {
    return ((lng.coerceIn(-180.0, 180.0) + 180.0) / 360.0).coerceIn(0.0, 1.0)
}

internal fun latToNormalizedY(lat: Double): Double {
    val clamped = lat.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
    val rad = Math.toRadians(clamped)
    return ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0).coerceIn(1e-7, 1.0 - 1e-7)
}

internal fun normalizedToLatLng(nx: Double, ny: Double): Pair<Double, Double> {
    val wrappedNx = ((nx % 1.0) + 1.0) % 1.0
    val clampedNy = ny.coerceIn(1e-7, 1.0 - 1e-7)
    val lng = wrappedNx * 360.0 - 180.0
    val latRad = atan(sinh(PI * (1.0 - 2.0 * clampedNy)))
    val lat = Math.toDegrees(latRad).coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
    return lat to lng
}

internal fun worldScalePx(zoom: Float, tileSizePx: Float): Double {
    return 2.0.pow(zoom.toDouble()) * tileSizePx.toDouble()
}

internal fun projectGeoToScreen(
    lat: Double,
    lng: Double,
    centerLat: Double,
    centerLng: Double,
    zoom: Float,
    tileSizePx: Float,
    viewportWidth: Float,
    viewportHeight: Float
): Pair<Float, Float> {
    val scale = worldScalePx(zoom, tileSizePx)
    var deltaNx = lngToNormalizedX(lng) - lngToNormalizedX(centerLng)
    if (deltaNx > 0.5) deltaNx -= 1.0
    if (deltaNx < -0.5) deltaNx += 1.0
    val deltaNy = latToNormalizedY(lat) - latToNormalizedY(centerLat)
    val x = (viewportWidth / 2.0 + deltaNx * scale).toFloat()
    val y = (viewportHeight / 2.0 + deltaNy * scale).toFloat()
    return x to y
}

internal fun transformCameraByGesture(
    centerLat: Double,
    centerLng: Double,
    zoom: Float,
    panX: Float,
    panY: Float,
    zoomFactor: Float,
    centroidX: Float,
    centroidY: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    tileSizePx: Float
): FleetCameraFit {
    if (viewportWidth <= 0f || viewportHeight <= 0f || tileSizePx <= 0f) {
        return FleetCameraFit(centerLat, centerLng, zoom)
    }
    val safeFactor = if (zoomFactor.isFinite() && zoomFactor > 0.01f) zoomFactor else 1f
    val newZoom = (zoom + (ln(safeFactor.toDouble()) / ln(2.0)).toFloat()).coerceIn(MIN_ZOOM, MAX_ZOOM)
    val scaleOld = worldScalePx(zoom, tileSizePx)
    val scaleNew = worldScalePx(newZoom, tileSizePx)

    val nxCenterOld = lngToNormalizedX(centerLng)
    val nyCenterOld = latToNormalizedY(centerLat)

    val focusNx = nxCenterOld + ((centroidX - panX) - viewportWidth / 2.0) / scaleOld
    val focusNy = nyCenterOld + ((centroidY - panY) - viewportHeight / 2.0) / scaleOld

    val nxCenterNew = focusNx - (centroidX - viewportWidth / 2.0) / scaleNew
    val nyCenterNew = focusNy - (centroidY - viewportHeight / 2.0) / scaleNew

    val (newLat, newLng) = normalizedToLatLng(nxCenterNew, nyCenterNew)
    return FleetCameraFit(newLat, newLng, newZoom)
}

internal fun haversineMeters(
    lat1: Double,
    lng1: Double,
    lat2: Double,
    lng2: Double
): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2.0).pow(2.0) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2.0).pow(2.0)
    return 2.0 * r * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
}

internal fun computeGeodesicBearingDeg(
    fromLat: Double,
    fromLng: Double,
    toLat: Double,
    toLng: Double
): Float {
    val phi1 = Math.toRadians(fromLat)
    val phi2 = Math.toRadians(toLat)
    val dLambda = Math.toRadians(toLng - fromLng)
    val y = sin(dLambda) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
    val deg = Math.toDegrees(atan2(y, x)).toFloat()
    return ((deg % 360f) + 360f) % 360f
}

internal fun computeFleetCameraFit(
    points: List<Pair<Double, Double>>,
    fallbackLat: Double,
    fallbackLng: Double
): FleetCameraFit {
    val valid = points.filter { (lat, lng) -> isValidGeoCoord(lat, lng) }
    if (valid.isEmpty()) {
        val safeLat = if (abs(fallbackLat) > 0.0001) fallbackLat else 35.7219
        val safeLng = if (abs(fallbackLng) > 0.0001) fallbackLng else 51.3347
        return FleetCameraFit(safeLat, safeLng, 13f)
    }
    if (valid.size == 1) {
        return FleetCameraFit(valid.first().first, valid.first().second, 15.5f)
    }
    val minLat = valid.minOf { it.first }
    val maxLat = valid.maxOf { it.first }
    val minLng = valid.minOf { it.second }
    val maxLng = valid.maxOf { it.second }
    val span = max(maxLat - minLat, maxLng - minLng).coerceAtLeast(0.001)
    val zoom = when {
        span < 0.004 -> 16f
        span < 0.012 -> 15f
        span < 0.030 -> 14f
        span < 0.075 -> 13f
        span < 0.160 -> 12f
        span < 0.350 -> 11f
        span < 0.800 -> 10f
        else -> 9f
    }
    return FleetCameraFit(
        centerLat = (minLat + maxLat) / 2.0,
        centerLng = (minLng + maxLng) / 2.0,
        zoom = zoom
    )
}

internal fun formatRelativeGpsAge(
    epochMs: Long,
    fallbackLabel: String,
    nowMs: Long = System.currentTimeMillis()
): String {
    if (epochMs > 0L) {
        val diffSec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 12L -> "هم‌اکنون"
            diffSec < 60L -> "${FarsiUtils.toFarsiDigits(diffSec.toString())} ثانیه پیش"
            diffSec < 3600L -> "${FarsiUtils.toFarsiDigits((diffSec / 60L).toString())} دقیقه پیش"
            else -> if (fallbackLabel.isNotBlank()) FarsiUtils.toFarsiDigits(fallbackLabel) else "بیش از ۱ ساعت پیش"
        }
    }
    return if (fallbackLabel.isNotBlank()) FarsiUtils.toFarsiDigits(fallbackLabel) else "نامشخص"
}

@Composable
fun LiveDriversMapDialog(
    drivers: List<Driver>,
    orders: List<Order>,
    workshopLat: Double,
    workshopLng: Double,
    workshopName: String,
    neshanApiKey: String?,
    initialSelectedDriverId: String? = null,
    isRefreshing: Boolean = false,
    lastUpdatedLabel: String = "",
    liveLocationsError: String? = null,
    onRefreshNow: () -> Unit,
    onMessageDriver: (Driver) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val parentLayoutDirection = LocalLayoutDirection.current

    val trackedDrivers = remember(drivers) { drivers.filter { hasValidDriverGps(it) } }
    val onlineTrackedCount = remember(trackedDrivers) { trackedDrivers.count { it.isOnline } }

    var selectedDriverId by remember {
        mutableStateOf(
            initialSelectedDriverId?.takeIf { id -> drivers.any { it.id == id } }
                ?: trackedDrivers.firstOrNull { it.isOnline }?.id
                ?: trackedDrivers.firstOrNull()?.id
                ?: drivers.firstOrNull()?.id
        )
    }

    val initialFit = remember {
        val focused = initialSelectedDriverId?.let { id -> trackedDrivers.firstOrNull { it.id == id } }
        if (focused != null) {
            FleetCameraFit(focused.currentLat, focused.currentLng, 15.5f)
        } else {
            val pts = trackedDrivers.map { it.currentLat to it.currentLng }
            computeFleetCameraFit(pts, workshopLat, workshopLng)
        }
    }

    var centerLat by remember { mutableStateOf(initialFit.centerLat) }
    var centerLng by remember { mutableStateOf(initialFit.centerLng) }
    var zoom by remember { mutableStateOf(initialFit.zoom) }
    var autoFollowDriver by remember { mutableStateOf(initialSelectedDriverId != null) }
    var hasFittedRealGps by remember { mutableStateOf(trackedDrivers.isNotEmpty()) }
    var mapLayer by remember { mutableStateOf(LiveMapLayer.STANDARD) }
    var mapSizePx by remember { mutableStateOf(IntSize.Zero) }

    // Real GPS breadcrumb history & computed bearing per driver during this live session
    val driverTrails = remember { mutableStateMapOf<String, List<Pair<Double, Double>>>() }
    val computedHeadings = remember { mutableStateMapOf<String, Float>() }

    LaunchedEffect(trackedDrivers) {
        trackedDrivers.forEach { drv ->
            val pt = drv.currentLat to drv.currentLng
            val existing = driverTrails[drv.id].orEmpty()
            val last = existing.lastOrNull()
            if (last == null) {
                driverTrails[drv.id] = listOf(pt)
                if (drv.headingDeg > 0f) {
                    computedHeadings[drv.id] = drv.headingDeg
                }
            } else {
                val movedMeters = haversineMeters(last.first, last.second, pt.first, pt.second)
                if (movedMeters >= 4.0) {
                    driverTrails[drv.id] = (existing + pt).takeLast(60)
                    computedHeadings[drv.id] = if (drv.headingDeg > 0f) {
                        drv.headingDeg
                    } else {
                        computeGeodesicBearingDeg(last.first, last.second, pt.first, pt.second)
                    }
                } else if (drv.headingDeg > 0f) {
                    computedHeadings[drv.id] = drv.headingDeg
                }
            }
        }

        if (!hasFittedRealGps && trackedDrivers.isNotEmpty()) {
            val focused = initialSelectedDriverId?.let { id -> trackedDrivers.firstOrNull { it.id == id } }
                ?: selectedDriverId?.let { id -> trackedDrivers.firstOrNull { it.id == id } }
            if (focused != null) {
                centerLat = focused.currentLat
                centerLng = focused.currentLng
                zoom = 15.5f
                selectedDriverId = focused.id
            } else {
                val fit = computeFleetCameraFit(
                    points = trackedDrivers.map { it.currentLat to it.currentLng },
                    fallbackLat = workshopLat,
                    fallbackLng = workshopLng
                )
                centerLat = fit.centerLat
                centerLng = fit.centerLng
                zoom = fit.zoom
                selectedDriverId = trackedDrivers.firstOrNull { it.isOnline }?.id
                    ?: trackedDrivers.firstOrNull()?.id
            }
            hasFittedRealGps = true
        }
    }

    val selectedDriver = remember(drivers, selectedDriverId) {
        drivers.firstOrNull { it.id == selectedDriverId }
    }

    val tileSizeDp = 256.dp
    val tileSizePx = with(density) { tileSizeDp.toPx() }

    // Poll real live driver GPS coordinates from Supabase every 5 seconds while open
    LaunchedEffect(Unit) {
        onRefreshNow()
        while (true) {
            delay(5_000L)
            onRefreshNow()
        }
    }

    // Smoothly follow selected driver when Auto-Follow is active
    LaunchedEffect(
        autoFollowDriver,
        selectedDriver?.id,
        selectedDriver?.currentLat,
        selectedDriver?.currentLng
    ) {
        val target = selectedDriver
        if (autoFollowDriver && target != null && hasValidDriverGps(target)) {
            centerLat = target.currentLat
            centerLng = target.currentLng
        }
    }

    fun focusDriver(driver: Driver, enableFollow: Boolean = true) {
        selectedDriverId = driver.id
        if (hasValidDriverGps(driver)) {
            centerLat = driver.currentLat
            centerLng = driver.currentLng
            if (zoom < 14f) zoom = 15.5f
            autoFollowDriver = enableFollow
        }
    }

    fun fitAllDrivers() {
        autoFollowDriver = false
        val driverPoints = trackedDrivers.map { it.currentLat to it.currentLng }
        val pts = if (driverPoints.isNotEmpty()) {
            driverPoints
        } else {
            listOf(workshopLat to workshopLng)
        }
        val fit = computeFleetCameraFit(pts, workshopLat, workshopLng)
        centerLat = fit.centerLat
        centerLng = fit.centerLng
        zoom = fit.zoom
    }

    val tileZoom = floor(zoom.toDouble()).toInt().coerceIn(4, 18)
    val tileScale = 2.0.pow(zoom.toDouble() - tileZoom).toFloat()
    val scaledTilePx = tileSizePx * tileScale
    val n = 1 shl tileZoom
    val fracX = lngToNormalizedX(centerLng) * n
    val fracY = latToNormalizedY(centerLat) * n
    val centerTileX = floor(fracX).toInt()
    val centerTileY = floor(fracY).toInt()
    val subTileX = (fracX - centerTileX).toFloat()
    val subTileY = (fracY - centerTileY).toFloat()
    val maxTileIndex = n - 1

    val activeOrdersForSelected = remember(orders, selectedDriverId) {
        if (selectedDriverId == null) emptyList()
        else orders.filter {
            it.driverId == selectedDriverId &&
                (it.stage == WashStage.PICKUP_ASSIGNED || it.stage == WashStage.OUT_FOR_DELIVERY) &&
                it.lat != null && it.lng != null && isValidGeoCoord(it.lat, it.lng)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = when (mapLayer) {
                LiveMapLayer.NIGHT -> Color(0xFF151E28)
                LiveMapLayer.SATELLITE -> Color(0xFF1A2226)
                LiveMapLayer.VOYAGER -> Color(0xFFF3F1EA)
                LiveMapLayer.STANDARD -> Color(0xFFDFE7EA)
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("live_drivers_fullscreen_map")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 1. Full-Screen Continuous Web Mercator Slippy Map Viewport (Strict LTR physical coordinates)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .onSizeChanged { mapSizePx = it }
                        .pointerInput(Unit) {
                            detectTransformGestures(panZoomLock = false) { centroid, pan, gestureZoom, _ ->
                                if (abs(pan.x) > 0.5f || abs(pan.y) > 0.5f || abs(gestureZoom - 1f) > 0.005f) {
                                    autoFollowDriver = false
                                    val updated = transformCameraByGesture(
                                        centerLat = centerLat,
                                        centerLng = centerLng,
                                        zoom = zoom,
                                        panX = pan.x,
                                        panY = pan.y,
                                        zoomFactor = gestureZoom,
                                        centroidX = centroid.x,
                                        centroidY = centroid.y,
                                        viewportWidth = mapSizePx.width.toFloat(),
                                        viewportHeight = mapSizePx.height.toFloat(),
                                        tileSizePx = tileSizePx
                                    )
                                    centerLat = updated.centerLat
                                    centerLng = updated.centerLng
                                    zoom = updated.zoom
                                }
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { tapOffset ->
                                    autoFollowDriver = false
                                    val updated = transformCameraByGesture(
                                        centerLat = centerLat,
                                        centerLng = centerLng,
                                        zoom = zoom,
                                        panX = 0f,
                                        panY = 0f,
                                        zoomFactor = 2f,
                                        centroidX = tapOffset.x,
                                        centroidY = tapOffset.y,
                                        viewportWidth = mapSizePx.width.toFloat(),
                                        viewportHeight = mapSizePx.height.toFloat(),
                                        tileSizePx = tileSizePx
                                    )
                                    centerLat = updated.centerLat
                                    centerLng = updated.centerLng
                                    zoom = updated.zoom
                                }
                            )
                        }
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (mapSizePx.width > 0 && mapSizePx.height > 0) {
                                val originX = mapSizePx.width / 2f - subTileX * scaledTilePx
                                val originY = mapSizePx.height / 2f - subTileY * scaledTilePx

                                val horizontalRadius = ((mapSizePx.width / scaledTilePx) / 2f).toInt() + 1
                                val verticalRadius = ((mapSizePx.height / scaledTilePx) / 2f).toInt() + 1

                                for (dx in -horizontalRadius..horizontalRadius) {
                                    for (dy in -verticalRadius..verticalRadius) {
                                        val tileX = centerTileX + dx
                                        val tileY = centerTileY + dy
                                        if (tileY in 0..maxTileIndex) {
                                            val wrappedX = ((tileX % (maxTileIndex + 1)) + (maxTileIndex + 1)) % (maxTileIndex + 1)
                                            val tileUrl = when (mapLayer) {
                                                LiveMapLayer.STANDARD -> "https://tile.openstreetmap.org/$tileZoom/$wrappedX/$tileY.png"
                                                LiveMapLayer.VOYAGER -> "https://basemaps.cartocdn.com/rastertiles/voyager/$tileZoom/$wrappedX/$tileY.png"
                                                LiveMapLayer.SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$tileZoom/$tileY/$wrappedX"
                                                LiveMapLayer.NIGHT -> "https://a.basemaps.cartocdn.com/dark_all/$tileZoom/$wrappedX/$tileY.png"
                                            }
                                            val tileReq = remember(tileUrl) {
                                                ImageRequest.Builder(context)
                                                    .data(tileUrl)
                                                    .addHeader("User-Agent", "ZomorodSecretaryAndroid/1.0")
                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                    .diskCachePolicy(CachePolicy.ENABLED)
                                                    .crossfade(false)
                                                    .build()
                                            }
                                            val leftPx = floor(originX + dx * scaledTilePx).toInt()
                                            val topPx = floor(originY + dy * scaledTilePx).toInt()
                                            val rightPx = ceil(originX + (dx + 1) * scaledTilePx).toInt()
                                            val bottomPx = ceil(originY + (dy + 1) * scaledTilePx).toInt()
                                            val widthDp = with(density) { (rightPx - leftPx).coerceAtLeast(1).toDp() }
                                            val heightDp = with(density) { (bottomPx - topPx).coerceAtLeast(1).toDp() }

                                            AsyncImage(
                                                model = tileReq,
                                                contentDescription = null,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier
                                                    .absoluteOffset { IntOffset(leftPx, topPx) }
                                                    .size(widthDp, heightDp)
                                            )
                                        }
                                    }
                                }

                                val viewportW = mapSizePx.width.toFloat()
                                val viewportH = mapSizePx.height.toFloat()

                                // Real GPS breadcrumb trail polyline for the selected driver
                                val selectedTrail = selectedDriverId?.let { driverTrails[it] }.orEmpty()
                                if (selectedTrail.size >= 2) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val path = Path()
                                        selectedTrail.forEachIndexed { idx, (lat, lng) ->
                                            val (px, py) = projectGeoToScreen(
                                                lat = lat,
                                                lng = lng,
                                                centerLat = centerLat,
                                                centerLng = centerLng,
                                                zoom = zoom,
                                                tileSizePx = tileSizePx,
                                                viewportWidth = viewportW,
                                                viewportHeight = viewportH
                                            )
                                            if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                        }
                                        drawPath(
                                            path = path,
                                            color = SemanticOnlineGreen.copy(alpha = 0.78f),
                                            style = Stroke(
                                                width = with(density) { 4.dp.toPx() },
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }
                                }

                                // Workshop HQ Marker (anchored physically with absoluteOffset)
                                if (isValidGeoCoord(workshopLat, workshopLng)) {
                                    val (wsX, wsY) = projectGeoToScreen(
                                        lat = workshopLat,
                                        lng = workshopLng,
                                        centerLat = centerLat,
                                        centerLng = centerLng,
                                        zoom = zoom,
                                        tileSizePx = tileSizePx,
                                        viewportWidth = viewportW,
                                        viewportHeight = viewportH
                                    )
                                    var wsPinSize by remember { mutableStateOf(IntSize.Zero) }
                                    val pinRadiusPx = with(density) { 18.dp.toPx() }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .onSizeChanged { wsPinSize = it }
                                            .absoluteOffset {
                                                IntOffset(
                                                    (wsX - wsPinSize.width / 2f).roundToInt(),
                                                    (wsY - wsPinSize.height + pinRadiusPx).roundToInt()
                                                )
                                            }
                                    ) {
                                        CompositionLocalProvider(LocalLayoutDirection provides parentLayoutDirection) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xEB2E1065),
                                                border = BorderStroke(1.dp, Color(0xFFC4B5FD)),
                                                shadowElevation = 4.dp
                                            ) {
                                                Text(
                                                    text = workshopName.ifBlank { "کارگاه مرکزی" },
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Surface(
                                                shape = CircleShape,
                                                color = PurpleSolidPrimary,
                                                border = BorderStroke(2.dp, Color.White),
                                                shadowElevation = 6.dp,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.Store,
                                                        contentDescription = "موقعیت کارگاه",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Active destination pins for selected driver's missions (anchored with absoluteOffset)
                                activeOrdersForSelected.forEach { order ->
                                    val oLat = order.lat ?: return@forEach
                                    val oLng = order.lng ?: return@forEach
                                    val (ordX, ordY) = projectGeoToScreen(
                                        lat = oLat,
                                        lng = oLng,
                                        centerLat = centerLat,
                                        centerLng = centerLng,
                                        zoom = zoom,
                                        tileSizePx = tileSizePx,
                                        viewportWidth = viewportW,
                                        viewportHeight = viewportH
                                    )
                                    var ordSize by remember { mutableStateOf(IntSize.Zero) }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .onSizeChanged { ordSize = it }
                                            .absoluteOffset {
                                                IntOffset(
                                                    (ordX - ordSize.width / 2f).roundToInt(),
                                                    (ordY - ordSize.height).roundToInt()
                                                )
                                            }
                                    ) {
                                        CompositionLocalProvider(LocalLayoutDirection provides parentLayoutDirection) {
                                            Surface(
                                                shape = RoundedCornerShape(7.dp),
                                                color = Color(0xE67C2D12),
                                                border = BorderStroke(1.dp, GlassOrangeBorderLight),
                                                shadowElevation = 4.dp
                                            ) {
                                                Text(
                                                    text = order.customerName.take(14),
                                                    color = Color.White,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Icon(
                                                Icons.Default.LocationOn,
                                                contentDescription = "مقصد ${order.customerName}",
                                                tint = CleanOrangeAccent,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                }

                                // Live Vehicle Car Markers (anchored strictly via absoluteOffset, never mirrored in RTL!)
                                trackedDrivers.forEach { driver ->
                                    AnimatedDriverCarMarker(
                                        driver = driver,
                                        effectiveHeadingDeg = computedHeadings[driver.id] ?: driver.headingDeg,
                                        isSelected = driver.id == selectedDriverId,
                                        centerLat = centerLat,
                                        centerLng = centerLng,
                                        zoom = zoom,
                                        tileSizePx = tileSizePx,
                                        viewportWidth = viewportW,
                                        viewportHeight = viewportH,
                                        parentLayoutDirection = parentLayoutDirection,
                                        onClick = { focusDriver(driver, enableFollow = true) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Top Floating HUD Bar (Close + Fleet Live Status + Refresh)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xEB1A1036),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, Color(0x66C4B5FD)),
                        shadowElevation = 10.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("close_live_drivers_map_button")
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "بستن نقشه تمام‌صفحه",
                                    tint = Color.White
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (onlineTrackedCount > 0) SemanticOnlineGreen else CleanOrangeAccent)
                                    )
                                    Text(
                                        text = "ردیابی زنده GPS رانندگان",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val statusSubtitle = buildString {
                                    append("${FarsiUtils.toFarsiDigits(onlineTrackedCount.toString())} آنلاین")
                                    append(" • ${FarsiUtils.toFarsiDigits(trackedDrivers.size.toString())} موقعیت ثبت‌شده")
                                    append(" • ${mapLayer.label}")
                                    if (lastUpdatedLabel.isNotBlank()) {
                                        append(" • $lastUpdatedLabel")
                                    }
                                }
                                Text(
                                    text = statusSubtitle,
                                    color = Color(0xFFDCD3FF),
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = onRefreshNow,
                                enabled = !isRefreshing,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_live_drivers_map_button")
                            ) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "بروزرسانی فوری موقعیت خودروها",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }

                    if (!liveLocationsError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xEB7F1D1D),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.65f)),
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = Color(0xFFFECACA),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = liveLocationsError,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 3. Floating Map Controls (Layer, Zoom +/-, Fit Fleet, Center Workshop, Auto-Follow)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(start = 12.dp, top = 86.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FloatingMapControlBtn(
                        icon = when (mapLayer) {
                            LiveMapLayer.STANDARD -> Icons.Default.Layers
                            LiveMapLayer.VOYAGER -> Icons.Default.SatelliteAlt
                            LiveMapLayer.SATELLITE -> Icons.Default.DarkMode
                            LiveMapLayer.NIGHT -> Icons.Default.WbSunny
                        },
                        contentDescription = "تغییر نمای نقشه",
                        onClick = {
                            mapLayer = when (mapLayer) {
                                LiveMapLayer.STANDARD -> LiveMapLayer.VOYAGER
                                LiveMapLayer.VOYAGER -> LiveMapLayer.SATELLITE
                                LiveMapLayer.SATELLITE -> LiveMapLayer.NIGHT
                                LiveMapLayer.NIGHT -> LiveMapLayer.STANDARD
                            }
                        }
                    )
                    FloatingMapControlBtn(
                        icon = Icons.Default.Add,
                        contentDescription = "بزرگ‌نمایی نقشه",
                        onClick = { zoom = (zoom + 1f).coerceIn(MIN_ZOOM, MAX_ZOOM) }
                    )
                    FloatingMapControlBtn(
                        icon = Icons.Default.Remove,
                        contentDescription = "کوچک‌نمایی نقشه",
                        onClick = { zoom = (zoom - 1f).coerceIn(MIN_ZOOM, MAX_ZOOM) }
                    )
                    FloatingMapControlBtn(
                        icon = Icons.Default.ZoomOutMap,
                        contentDescription = "نمایش همه خودروها",
                        onClick = { fitAllDrivers() }
                    )
                    if (isValidGeoCoord(workshopLat, workshopLng)) {
                        FloatingMapControlBtn(
                            icon = Icons.Default.Store,
                            contentDescription = "مرکز روی کارگاه",
                            onClick = {
                                autoFollowDriver = false
                                centerLat = workshopLat
                                centerLng = workshopLng
                                if (zoom < 14f) zoom = 15.5f
                            }
                        )
                    }
                    if (selectedDriver != null && hasValidDriverGps(selectedDriver)) {
                        FloatingMapControlBtn(
                            icon = if (autoFollowDriver) Icons.Default.GpsFixed else Icons.Default.GpsNotFixed,
                            contentDescription = "تعقیب خودکار خودرو",
                            isActive = autoFollowDriver,
                            onClick = {
                                val next = !autoFollowDriver
                                autoFollowDriver = next
                                if (next) {
                                    centerLat = selectedDriver.currentLat
                                    centerLng = selectedDriver.currentLng
                                    if (zoom < 14f) zoom = 15.5f
                                }
                            }
                        )
                    }
                }

                // 4. Honest Empty Real-GPS Notice (Never fabricates or fakes coordinates)
                if (trackedDrivers.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xEB211442),
                        border = BorderStroke(1.dp, GlassOrangeBorderLight.copy(alpha = 0.5f)),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.DirectionsCar,
                                contentDescription = null,
                                tint = GlassOrangeStart,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "هنوز هیچ راننده‌ای موقعیت GPS واقعی از اپلیکیشن راننده ارسال نکرده است.",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // 5. Bottom Floating Driver Selector Strip + Selected Vehicle Real-Telemetry Card
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .fillMaxWidth()
                        .widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = selectedDriver != null,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 }
                    ) {
                        selectedDriver?.let { drv ->
                            val hasGps = hasValidDriverGps(drv)
                            val activeMissionsCount = orders.count {
                                it.driverId == drv.id &&
                                    (it.stage == WashStage.PICKUP_ASSIGNED || it.stage == WashStage.OUT_FOR_DELIVERY)
                            }
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color(0xF21C113A),
                                contentColor = Color.White,
                                border = BorderStroke(
                                    1.2.dp,
                                    if (drv.isOnline) SemanticOnlineGreen.copy(alpha = 0.65f) else Color(0x66C4B5FD)
                                ),
                                shadowElevation = 12.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("selected_driver_gps_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (drv.isOnline) SemanticOnlineGreen else Color(0xFF475569),
                                                modifier = Modifier.size(44.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.DirectionsCar,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = drv.name,
                                                        color = Color.White,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = if (drv.isOnline) SemanticOnlineGreen.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.12f)
                                                    ) {
                                                        Text(
                                                            text = if (drv.isOnline) "زنده" else "آفلاین",
                                                            color = if (drv.isOnline) Color(0xFF6EE7B7) else Color(0xFFCBD5E1),
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                val sub = buildString {
                                                    if (drv.vehicleModel.isNotBlank()) append(drv.vehicleModel)
                                                    if (drv.vehiclePlate.isNotBlank()) {
                                                        if (isNotEmpty()) append(" • ")
                                                        append("پلاک ${FarsiUtils.toFarsiDigits(drv.vehiclePlate)}")
                                                    }
                                                    if (hasGps) {
                                                        if (isNotEmpty()) append(" • ")
                                                        append(String.format(Locale.US, "%.5f, %.5f", drv.currentLat, drv.currentLng))
                                                    } else if (isEmpty()) {
                                                        append("بدون سیگنال GPS واقعی")
                                                    }
                                                }
                                                Text(
                                                    text = sub,
                                                    color = Color(0xFFDCD3FF),
                                                    fontSize = 10.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            if (hasGps) {
                                                Text(
                                                    text = "${FarsiUtils.toFarsiDigits(drv.speedKmh.toString())} کم/س",
                                                    color = GlassOrangeStart,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Text(
                                                    text = formatRelativeGpsAge(drv.lastLocationEpochMs, drv.lastLocationLabel),
                                                    color = Color(0xFFC4B5FD),
                                                    fontSize = 10.sp
                                                )
                                            } else {
                                                Text(
                                                    text = "بدون GPS",
                                                    color = Color(0xFFFCA5A5),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    // Telemetry Pills + Action Buttons
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (activeMissionsCount > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color.White.copy(alpha = 0.1f)
                                            ) {
                                                Text(
                                                    text = "${FarsiUtils.toFarsiDigits(activeMissionsCount.toString())} مأموریت فعال",
                                                    color = Color(0xFFDDD6FE),
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.weight(1f))

                                        if (drv.phone.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = { NavigationUtils.makePhoneCall(context, drv.phone) },
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                                border = BorderStroke(1.dp, Color(0x66C4B5FD)),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text("تماس", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = { onMessageDriver(drv) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            border = BorderStroke(1.dp, Color(0x80A78BFA)),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("پیام", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }

                                        if (hasGps) {
                                            GlassOrangeButton(
                                                onClick = {
                                                    NavigationUtils.launchBalad(
                                                        context,
                                                        drv.currentLat,
                                                        drv.currentLng,
                                                        drv.name
                                                    )
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text("بلد", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Horizontal Vehicle Quick-Switch Carousel
                    if (drivers.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(drivers, key = { it.id }) { drv ->
                                val isSel = drv.id == selectedDriverId
                                val hasGps = hasValidDriverGps(drv)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSel) Color(0xF57C3AED) else Color(0xE61A1036),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSel) Color.White else if (drv.isOnline) SemanticOnlineGreen.copy(alpha = 0.6f) else Color(0x4FC4B5FD)
                                    ),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { focusDriver(drv, enableFollow = true) }
                                        .testTag("live_map_driver_chip_${drv.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        drv.isOnline && hasGps -> SemanticOnlineGreen
                                                        hasGps -> CleanOrangeAccent
                                                        else -> Color(0xFF64748B)
                                                    }
                                                )
                                        )
                                        Icon(
                                            Icons.Default.DirectionsCar,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = drv.name,
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (hasGps && drv.speedKmh > 0) {
                                            Text(
                                                text = "• ${FarsiUtils.toFarsiDigits(drv.speedKmh.toString())}",
                                                color = Color(0xFFFED7AA),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedDriverCarMarker(
    driver: Driver,
    effectiveHeadingDeg: Float,
    isSelected: Boolean,
    centerLat: Double,
    centerLng: Double,
    zoom: Float,
    tileSizePx: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    parentLayoutDirection: LayoutDirection,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    var startLat by remember(driver.id) { mutableStateOf(driver.currentLat) }
    var startLng by remember(driver.id) { mutableStateOf(driver.currentLng) }
    var endLat by remember(driver.id) { mutableStateOf(driver.currentLat) }
    var endLng by remember(driver.id) { mutableStateOf(driver.currentLng) }
    val animProgress = remember(driver.id) { Animatable(1f) }

    LaunchedEffect(driver.currentLat, driver.currentLng) {
        if (!isValidGeoCoord(driver.currentLat, driver.currentLng)) return@LaunchedEffect
        if (!isValidGeoCoord(endLat, endLng) || !isValidGeoCoord(startLat, startLng)) {
            startLat = driver.currentLat
            startLng = driver.currentLng
            endLat = driver.currentLat
            endLng = driver.currentLng
            animProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (abs(endLat - driver.currentLat) > 1e-7 || abs(endLng - driver.currentLng) > 1e-7) {
            val t = animProgress.value.toDouble()
            startLat += (endLat - startLat) * t
            startLng += (endLng - startLng) * t
            endLat = driver.currentLat
            endLng = driver.currentLng
            animProgress.snapTo(0f)
            animProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
            )
        }
    }

    val displayLat = startLat + (endLat - startLat) * animProgress.value
    val displayLng = startLng + (endLng - startLng) * animProgress.value
    val (screenX, screenY) = projectGeoToScreen(
        lat = displayLat,
        lng = displayLng,
        centerLat = centerLat,
        centerLng = centerLng,
        zoom = zoom,
        tileSizePx = tileSizePx,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight
    )

    val infiniteTransition = rememberInfiniteTransition(label = "carPulse_${driver.id}")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_${driver.id}"
    )

    var markerSize by remember { mutableStateOf(IntSize.Zero) }
    val pinCenterFromBottomPx = with(density) { 24.dp.toPx() }
    val badgeBg = when {
        isSelected -> CleanOrangeAccent
        driver.isOnline -> SemanticOnlineGreen
        else -> Color(0xFF475569)
    }

    // IMPORTANT: Keep root positioned inside strict LTR canvas with absoluteOffset so RTL never mirrors X!
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .onSizeChanged { markerSize = it }
            .absoluteOffset {
                IntOffset(
                    (screenX - markerSize.width / 2f).roundToInt(),
                    (screenY - markerSize.height + pinCenterFromBottomPx).roundToInt()
                )
            }
            .clickable(onClick = onClick)
            .testTag("live_car_marker_${driver.id}")
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides parentLayoutDirection) {
            // Driver Name + Speed Floating Pill
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (isSelected) Color(0xF51A1036) else Color(0xE01A1036),
                border = BorderStroke(1.dp, if (isSelected) GlassOrangeStart else Color(0x80C4B5FD)),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = driver.name,
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (driver.speedKmh > 0) {
                        Text(
                            text = "${FarsiUtils.toFarsiDigits(driver.speedKmh.toString())} کم/س",
                            color = GlassOrangeStart,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            // Car Marker Pin with Pulsing Live Halo & Real Heading Pointer
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(48.dp)
            ) {
                if (driver.isOnline || isSelected) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                                alpha = (0.45f / pulseScale).coerceIn(0.12f, 0.45f)
                            }
                            .clip(CircleShape)
                            .background(badgeBg)
                    )
                }

                if (effectiveHeadingDeg > 0.1f || driver.speedKmh > 0) {
                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .size(48.dp)
                            .graphicsLayer { rotationZ = effectiveHeadingDeg }
                    ) {
                        Icon(
                            Icons.Default.Navigation,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(if (isSelected) 42.dp else 36.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(2.dp, Color.White, CircleShape)
                ) {
                    Icon(
                        Icons.Default.DirectionsCar,
                        contentDescription = "خودرو ${driver.name}",
                        tint = Color.White,
                        modifier = Modifier.size(if (isSelected) 22.dp else 19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingMapControlBtn(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) CleanOrangeAccent else Color(0xE81A1036),
        border = BorderStroke(1.dp, if (isActive) Color.White else Color(0x70C4B5FD)),
        shadowElevation = 6.dp,
        modifier = Modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
