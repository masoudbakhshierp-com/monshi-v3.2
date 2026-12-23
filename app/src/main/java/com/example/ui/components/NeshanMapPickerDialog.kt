package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.NeshanCandidate
import com.example.ui.theme.*
import com.example.utils.FarsiUtils
import com.example.utils.NavigationUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.*

private enum class MapLayerMode {
    STANDARD,
    SATELLITE,
    NIGHT
}

@Composable
fun NeshanMapPickerDialog(
    initialLat: Double,
    initialLng: Double,
    initialAddress: String,
    neshanApiKey: String,
    searchCandidates: List<NeshanCandidate>,
    isSearching: Boolean,
    searchError: String? = null,
    onSearch: (term: String, lat: Double, lng: Double) -> Unit,
    onClearSearch: () -> Unit = {},
    onReverseGeocode: suspend (Double, Double) -> String?,
    onDismiss: () -> Unit,
    onConfirmLocation: (lat: Double, lng: Double, address: String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var searchQuery by remember { mutableStateOf(initialAddress) }
    var currentLat by remember { mutableStateOf(initialLat) }
    var currentLng by remember { mutableStateOf(initialLng) }
    var resolvedAddress by remember { mutableStateOf(initialAddress) }
    var zoom by remember { mutableStateOf(16) }
    var mapLayerMode by remember { mutableStateOf(MapLayerMode.STANDARD) }
    var isResolvingAddress by remember { mutableStateOf(false) }

    // Search UX state
    var hasSearched by remember { mutableStateOf(false) }
    var showCandidatesList by remember { mutableStateOf(true) }
    var lastSubmittedQuery by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current

    // Interactive drag & map viewport state
    var mapSizePx by remember { mutableStateOf(IntSize.Zero) }
    var dragOffsetX by remember { mutableStateOf(0f) }
    var dragOffsetY by remember { mutableStateOf(0f) }

    val scope = rememberCoroutineScope()
    var reverseJob by remember { mutableStateOf<Job?>(null) }

    val tileSizeDp = 256.dp
    val tileSizePx = with(density) { tileSizeDp.toPx() }

    fun executeSearch() {
        val clean = searchQuery.trim()
        if (clean.length < 2 || isSearching) return
        keyboardController?.hide()
        lastSubmittedQuery = clean
        hasSearched = true
        showCandidatesList = true
        onSearch(clean, currentLat, currentLng)
    }

    // Center map automatically on top Neshan match when a search completes
    LaunchedEffect(searchCandidates, isSearching) {
        if (hasSearched && !isSearching && searchCandidates.isNotEmpty()) {
            val top = searchCandidates.first()
            currentLat = top.lat
            currentLng = top.lng
            dragOffsetX = 0f
            dragOffsetY = 0f
            resolvedAddress = top.address.ifBlank { top.title }
            zoom = 16
        }
    }

    fun triggerReverseGeocode(targetLat: Double, targetLng: Double) {
        reverseJob?.cancel()
        reverseJob = scope.launch {
            isResolvingAddress = true
            val addr = onReverseGeocode(targetLat, targetLng)
            if (!addr.isNullOrBlank()) {
                resolvedAddress = addr
            }
            isResolvingAddress = false
        }
    }

    fun shiftByPixels(deltaXPx: Float, deltaYPx: Float) {
        if (tileSizePx <= 0f) return
        val n = 2.0.pow(zoom)
        val fracX = (currentLng + 180.0) / 360.0 * n
        val latRad = Math.toRadians(currentLat.coerceIn(-85.0, 85.0))
        val fracY = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n

        val newFracX = (fracX + deltaXPx / tileSizePx).coerceIn(0.0, n - 1e-6)
        val newFracY = (fracY + deltaYPx / tileSizePx).coerceIn(0.0, n - 1e-6)

        val newLng = newFracX / n * 360.0 - 180.0
        val newLatRad = atan(sinh(PI * (1.0 - 2.0 * newFracY / n)))
        val newLat = Math.toDegrees(newLatRad).coerceIn(-85.0, 85.0)

        currentLat = newLat
        currentLng = newLng
        triggerReverseGeocode(newLat, newLng)
    }

    // Current Web Mercator tile coordinates
    val n = 2.0.pow(zoom)
    val fracX = (currentLng + 180.0) / 360.0 * n
    val latRad = Math.toRadians(currentLat.coerceIn(-85.0, 85.0))
    val fracY = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
    val centerTileX = floor(fracX).toInt()
    val centerTileY = floor(fracY).toInt()
    val subTileX = (fracX - centerTileX).toFloat()
    val subTileY = (fracY - centerTileY).toFloat()
    val maxTileIndex = (1 shl zoom) - 1

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DarkSurfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, GlassCardBorderColor),
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .fillMaxWidth(0.95f)
                .widthIn(max = 600.dp)
                .fillMaxHeight(0.90f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = CircleShape, color = CleanGreenPrimaryLight, modifier = Modifier.size(36.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = null, tint = CleanGreenPrimary)
                            }
                        }
                        Column {
                            Text("انتخاب موقعیت روی نقشه بلد", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text("نقشه را با لمس جابجا کنید یا در کل شهر جستجو نمایید", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Close, contentDescription = "بستن نقشه")
                    }
                }

                // Search Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("جستجوی آدرس در بلد (خیابان، محله، پلاک...)", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { executeSearch() }),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        hasSearched = false
                                        onClearSearch()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "پاک کردن جستجو", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("neshan_search_input")
                    )
                    GlassOrangeButton(
                        onClick = { executeSearch() },
                        enabled = searchQuery.trim().length >= 2 && !isSearching,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("neshan_search_button")
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Search, contentDescription = "جستجو در بلد")
                        }
                    }
                }

                // Search Candidates / Error / Empty Status
                if (searchCandidates.isNotEmpty() && showCandidatesList) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, CleanGreenPrimary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 195.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "نتایج جستجو در کل شهر (${FarsiUtils.toFarsiDigits(searchCandidates.size.toString())} مورد)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CleanGreenPrimary
                                )
                                TextButton(
                                    onClick = { showCandidatesList = false },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("بستن لیست", fontSize = 10.sp)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            LazyColumn(modifier = Modifier.padding(4.dp)) {
                                items(searchCandidates) { cand ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                currentLat = cand.lat
                                                currentLng = cand.lng
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                resolvedAddress = cand.address.ifBlank { cand.title }
                                                zoom = 16
                                                showCandidatesList = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Place, contentDescription = null, tint = CleanGreenPrimary, modifier = Modifier.size(18.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = cand.title,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (cand.neighbourhood.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = CleanGreenPrimaryLight
                                                    ) {
                                                        Text(
                                                            text = cand.neighbourhood,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = CleanGreenPrimary,
                                                            maxLines = 1,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (cand.address.isNotBlank()) {
                                                Text(cand.address, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }
                        }
                    }
                } else if (searchCandidates.isNotEmpty() && !showCandidatesList) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CleanGreenPrimaryLight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showCandidatesList = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "نمایش سایر نتایج جستجو (${FarsiUtils.toFarsiDigits(searchCandidates.size.toString())} مورد)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanGreenPrimary
                            )
                            Icon(Icons.Default.ExpandMore, contentDescription = null, tint = CleanGreenPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                } else if (hasSearched && !isSearching && (!searchError.isNullOrBlank() || lastSubmittedQuery.isNotBlank())) {
                    val isErr = !searchError.isNullOrBlank()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isErr) CleanRedError.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (isErr) CleanRedError.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (isErr) Icons.Default.ErrorOutline else Icons.Default.Info,
                                contentDescription = null,
                                tint = if (isErr) CleanRedError else CleanOrangeAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = searchError ?: "نتیجه‌ای برای «$lastSubmittedQuery» در بلد پیدا نشد. عبارت کوتاه‌تری جستجو کنید.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Interactive Touch-Panning & Tap-to-Pin Map Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clipToBounds()
                        .background(
                            when (mapLayerMode) {
                                MapLayerMode.NIGHT -> Color(0xFF151E28)
                                MapLayerMode.SATELLITE -> Color(0xFF1A2226)
                                MapLayerMode.STANDARD -> Color(0xFFDFE7EA)
                            }
                        )
                        .onSizeChanged { mapSizePx = it }
                        .pointerInput(zoom, currentLat, currentLng) {
                            detectTapGestures { tapOffset ->
                                if (mapSizePx.width > 0 && mapSizePx.height > 0) {
                                    val dx = tapOffset.x - mapSizePx.width / 2f
                                    val dy = tapOffset.y - mapSizePx.height / 2f
                                    shiftByPixels(dx, dy)
                                }
                            }
                        }
                        .pointerInput(zoom) {
                            detectDragGestures(
                                onDragEnd = {
                                    val finalDx = -dragOffsetX
                                    val finalDy = -dragOffsetY
                                    dragOffsetX = 0f
                                    dragOffsetY = 0f
                                    if (abs(finalDx) > 2f || abs(finalDy) > 2f) {
                                        shiftByPixels(finalDx, finalDy)
                                    }
                                },
                                onDragCancel = {
                                    dragOffsetX = 0f
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetX += dragAmount.x
                                    dragOffsetY += dragAmount.y
                                }
                            )
                        }
                        .testTag("interactive_map_viewport")
                ) {
                    // Force strict LTR inside the slippy tile canvas so IntOffset(posX, posY) is never mirrored in Persian RTL
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (mapSizePx.width > 0 && mapSizePx.height > 0) {
                                val originX = mapSizePx.width / 2f - subTileX * tileSizePx + dragOffsetX
                                val originY = mapSizePx.height / 2f - subTileY * tileSizePx + dragOffsetY

                                for (dx in -2..2) {
                                    for (dy in -2..2) {
                                        val tileX = centerTileX + dx
                                        val tileY = centerTileY + dy
                                        if (tileY in 0..maxTileIndex) {
                                            val wrappedX = ((tileX % (maxTileIndex + 1)) + (maxTileIndex + 1)) % (maxTileIndex + 1)
                                            val tileUrl = when (mapLayerMode) {
                                                MapLayerMode.STANDARD -> "https://tile.openstreetmap.org/$zoom/$wrappedX/$tileY.png"
                                                MapLayerMode.SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$zoom/$tileY/$wrappedX"
                                                MapLayerMode.NIGHT -> "https://a.basemaps.cartocdn.com/dark_all/$zoom/$wrappedX/$tileY.png"
                                            }
                                            val tileRequest = remember(tileUrl) {
                                                ImageRequest.Builder(context)
                                                    .data(tileUrl)
                                                    .addHeader("User-Agent", "ZomorodSecretaryAndroid/1.0")
                                                    .crossfade(false)
                                                    .build()
                                            }
                                            val posX = (originX + dx * tileSizePx).roundToInt()
                                            val posY = (originY + dy * tileSizePx).roundToInt()

                                            AsyncImage(
                                                model = tileRequest,
                                                contentDescription = null,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier
                                                    .offset { IntOffset(posX, posY) }
                                                    .size(tileSizeDp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Center Customer Pin
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xEE4C1D95),
                            border = BorderStroke(1.dp, Color(0xFFC084FC))
                        ) {
                            Text(
                                text = "موقعیت مشتری",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = "پین مقصد",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    // Layer Mode, Zoom & Resolve Address Controls (Top Start)
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SmallMapControlButton(
                            icon = when (mapLayerMode) {
                                MapLayerMode.STANDARD -> Icons.Default.SatelliteAlt
                                MapLayerMode.SATELLITE -> Icons.Default.DarkMode
                                MapLayerMode.NIGHT -> Icons.Default.WbSunny
                            },
                            description = "تغییر لایه نقشه",
                            onClick = {
                                mapLayerMode = when (mapLayerMode) {
                                    MapLayerMode.STANDARD -> MapLayerMode.SATELLITE
                                    MapLayerMode.SATELLITE -> MapLayerMode.NIGHT
                                    MapLayerMode.NIGHT -> MapLayerMode.STANDARD
                                }
                            }
                        )
                        SmallMapControlButton(
                            icon = Icons.Default.Add,
                            description = "بزرگ‌نمایی",
                            onClick = { if (zoom < 18) zoom++ }
                        )
                        SmallMapControlButton(
                            icon = Icons.Default.Remove,
                            description = "کوچک‌نمایی",
                            onClick = { if (zoom > 11) zoom-- }
                        )
                        SmallMapControlButton(
                            icon = Icons.Default.MyLocation,
                            description = "دریافت آدرس نقطه",
                            onClick = { triggerReverseGeocode(currentLat, currentLng) }
                        )
                    }

                    // Touch Instruction Pill (Bottom Center)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xCC1A1036),
                        border = BorderStroke(0.5.dp, Color(0x70A78BFA)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.TouchApp,
                                contentDescription = null,
                                tint = Color(0xFFFB923C),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "نقشه را با انگشت بکشید یا روی نقطه دلخواه لمس کنید",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Selected Address & Coordinates
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isResolvingAddress) "در حال دریافت آدرس از بلد..." else "آدرس انتخاب‌شده:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanGreenPrimary
                            )
                            Text(
                                text = FarsiUtils.toFarsiDigits(
                                    String.format(Locale.US, "%.4f , %.4f", currentLat, currentLng)
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = resolvedAddress.ifBlank { "با حرکت دادن نقشه، آدرس این نقطه به‌صورت خودکار دریافت می‌شود" },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2
                        )
                    }
                }

                GlassOrangeButton(
                    onClick = { onConfirmLocation(currentLat, currentLng, resolvedAddress) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_neshan_location_button")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("تأیید موقعیت و ثبت روی سفارش", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun SmallMapControlButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xE61A1036),
        border = BorderStroke(1.dp, Color(0x70A78BFA)),
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(19.dp))
        }
    }
}
