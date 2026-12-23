package com.example.ui.components.orderform

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ai.NeshanAiAddressUiState
import com.example.ai.OfflinePersianAddressAnalyzer
import com.example.data.model.NeshanCandidate
import com.example.ui.components.GlassOrangeButton
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanGreenPrimaryDark
import com.example.ui.theme.CleanGreenPrimaryLight
import com.example.ui.theme.CleanOrangeAccent
import com.example.ui.theme.CleanRedContainer
import com.example.ui.theme.CleanRedError
import com.example.ui.theme.CleanWarningBg
import com.example.ui.theme.CleanWarningText
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.PurpleSolidPrimary
import com.example.ui.theme.SemanticOnlineGreen
import com.example.utils.FarsiUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private enum class StepMapLayerMode {
    STANDARD,
    SATELLITE,
    NIGHT
}

@Composable
internal fun OrderStepMapLocation(
    currentLat: Double,
    currentLng: Double,
    hasPinnedLocation: Boolean,
    customerAddress: String,
    neshanApiKey: String,
    searchCandidates: List<NeshanCandidate>,
    isSearching: Boolean,
    searchError: String?,
    aiAddressState: NeshanAiAddressUiState = NeshanAiAddressUiState.Idle,
    onSearch: (term: String, lat: Double, lng: Double) -> Unit,
    onClearSearch: () -> Unit,
    onAnalyzeWithAi: (rawAddress: String, lat: Double, lng: Double) -> Unit = { _, _, _ -> },
    onClearAiAnalysis: () -> Unit = {},
    onReverseGeocode: suspend (Double, Double) -> String?,
    onLocationUpdated: (lat: Double, lng: Double, resolvedAddr: String?) -> Unit,
    onAddressEdited: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current

    var searchQuery by remember { mutableStateOf(customerAddress) }
    var zoom by remember { mutableIntStateOf(16) }
    var mapLayerMode by remember { mutableStateOf(StepMapLayerMode.STANDARD) }
    var isResolvingAddress by remember { mutableStateOf(false) }

    var hasSearched by remember { mutableStateOf(false) }
    var showCandidatesList by remember { mutableStateOf(false) }
    var lastSubmittedQuery by remember { mutableStateOf("") }

    fun successSignature(state: NeshanAiAddressUiState.Success): String =
        "${state.sourceAddress.trim()}|${state.selectedCandidate.lat}|${state.selectedCandidate.lng}|${state.extractedAddress.trim()}"

    var lastAppliedAiSuccessKey by remember {
        mutableStateOf(
            if (hasPinnedLocation && aiAddressState is NeshanAiAddressUiState.Success) {
                successSignature(aiAddressState)
            } else {
                ""
            }
        )
    }

    var mapSizePx by remember { mutableStateOf(IntSize.Zero) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var reverseJob by remember { mutableStateOf<Job?>(null) }

    val tileSizeDp = 256.dp
    val tileSizePx = with(density) { tileSizeDp.toPx() }
    val isAiAnalyzing = aiAddressState is NeshanAiAddressUiState.Analyzing

    // در صورت نبود متادیتای رتبه‌بندی در کاندیداهای خام (مثلاً تست‌ها)، رتبه‌بندی شبیه‌ترین و نزدیک‌ترین را محلی اعمال می‌کنیم
    val prioritizedCandidates = remember(searchCandidates, searchQuery, currentLat, currentLng) {
        if (searchCandidates.isEmpty()) {
            emptyList()
        } else if (searchCandidates.all { it.similarityPercent != null }) {
            searchCandidates
        } else {
            val activeQ = searchQuery.trim().ifBlank { customerAddress.trim() }
            if (activeQ.length >= 2) {
                val plan = OfflinePersianAddressAnalyzer.extractQueryPlan(activeQ)
                OfflinePersianAddressAnalyzer.rankCandidatesWithMetrics(
                    rawAddress = activeQ,
                    queryPlan = plan,
                    candidates = searchCandidates,
                    anchorLat = currentLat,
                    anchorLng = currentLng
                ).map { item ->
                    item.candidate.copy(
                        similarityPercent = item.similarityPercent,
                        distanceKm = item.distanceKm,
                        extractedAddress = item.extractedAddress,
                        matchReason = item.reason,
                        confidence = item.confidence
                    )
                }
            } else {
                searchCandidates
            }
        }
    }

    fun executeSearch() {
        val clean = searchQuery.trim().ifBlank { customerAddress.trim() }
        if (clean.length < 2 || isSearching || isAiAnalyzing) return
        if (searchQuery.isBlank()) searchQuery = clean
        keyboardController?.hide()
        onClearAiAnalysis()
        lastSubmittedQuery = clean
        hasSearched = true
        showCandidatesList = true
        onSearch(clean, currentLat, currentLng)
    }

    fun resolveAiTargetAddress(): String {
        val searchTrimmed = searchQuery.trim()
        val customerTrimmed = customerAddress.trim()
        return when {
            searchTrimmed.length >= 3 -> searchTrimmed
            customerTrimmed.length >= 3 -> customerTrimmed
            else -> searchTrimmed.ifBlank { customerTrimmed }
        }
    }

    fun executeAiAnalysis(addressInput: String = resolveAiTargetAddress()) {
        val clean = addressInput.trim()
        if (clean.length < 3 || isAiAnalyzing || isSearching) return
        keyboardController?.hide()
        lastAppliedAiSuccessKey = ""
        hasSearched = false
        showCandidatesList = false
        onAnalyzeWithAi(clean, currentLat, currentLng)
    }

    fun triggerReverseGeocode(targetLat: Double, targetLng: Double) {
        reverseJob?.cancel()
        reverseJob = scope.launch {
            val currentJob = coroutineContext[Job]
            isResolvingAddress = true
            try {
                val addr = onReverseGeocode(targetLat, targetLng)
                coroutineContext.ensureActive()
                onLocationUpdated(targetLat, targetLng, addr)
            } finally {
                if (reverseJob === currentJob) {
                    isResolvingAddress = false
                }
            }
        }
    }

    // ورود به مرحله دوم: در صورت داشتن آدرس از مرحله اول و نبودن پین قبلی، تحلیل آفلاین خودکار اجرا می‌شود
    LaunchedEffect(Unit) {
        val cleanInitial = customerAddress.trim()
        val alreadyAnalyzedSameAddress = aiAddressState is NeshanAiAddressUiState.Success &&
            aiAddressState.sourceAddress.trim() == cleanInitial
        if (!hasPinnedLocation &&
            cleanInitial.length >= 3 &&
            aiAddressState !is NeshanAiAddressUiState.Analyzing &&
            !alreadyAnalyzedSameAddress
        ) {
            hasSearched = false
            showCandidatesList = false
            onAnalyzeWithAi(cleanInitial, currentLat, currentLng)
        }
    }

    // اعمال نتیجه تحلیل خودکار و مرکز کردن نقشه روی بهترین گزینه
    LaunchedEffect(aiAddressState) {
        if (aiAddressState is NeshanAiAddressUiState.Success) {
            val sig = successSignature(aiAddressState)
            if (sig != lastAppliedAiSuccessKey) {
                lastAppliedAiSuccessKey = sig
                val best = aiAddressState.selectedCandidate
                dragOffsetX = 0f
                dragOffsetY = 0f
                zoom = 16
                if (!hasSearched) {
                    showCandidatesList = false
                }
                searchQuery = best.title.ifBlank { aiAddressState.extractedAddress }
                onLocationUpdated(best.lat, best.lng, aiAddressState.extractedAddress)
            }
        }
    }

    // هنگام برگشت نتایج جستجو، نقشه روی اولین گزینه (شبیه‌ترین و نزدیک‌ترین) مرکز می‌شود و لیست باز می‌ماند
    LaunchedEffect(prioritizedCandidates, isSearching, hasSearched) {
        if (hasSearched && !isSearching && !isAiAnalyzing && prioritizedCandidates.isNotEmpty()) {
            val top = prioritizedCandidates.first()
            dragOffsetX = 0f
            dragOffsetY = 0f
            zoom = 16
            showCandidatesList = true
            onLocationUpdated(
                top.lat,
                top.lng,
                top.extractedAddress.ifBlank { top.address.ifBlank { top.title } }
            )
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

        onLocationUpdated(newLat, newLng, null)
        triggerReverseGeocode(newLat, newLng)
    }

    val n = 2.0.pow(zoom)
    val fracX = (currentLng + 180.0) / 360.0 * n
    val latRad = Math.toRadians(currentLat.coerceIn(-85.0, 85.0))
    val fracY = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
    val centerTileX = floor(fracX).toInt()
    val centerTileY = floor(fracY).toInt()
    val subTileX = (fracX - centerTileX).toFloat()
    val subTileY = (fracY - centerTileY).toFloat()
    val maxTileIndex = (1 shl zoom) - 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // نوار جستجوی یکپارچه با رتبه‌بندی هوشمند شبیه‌ترین و نزدیک‌ترین
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "جستجو در بلد (خیابان، محله یا پلاک)...",
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { executeSearch() }),
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                hasSearched = false
                                showCandidatesList = false
                                onClearSearch()
                                onClearAiAnalysis()
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "پاک کردن جستجو", modifier = Modifier.size(18.dp))
                        }
                    }
                } else null,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("neshan_search_input")
            )

            val canSearch = searchQuery.trim().ifBlank { customerAddress.trim() }.length >= 2 &&
                !isSearching && !isAiAnalyzing
            GlassOrangeButton(
                onClick = { executeSearch() },
                enabled = canSearch,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("neshan_search_button")
            ) {
                if (isSearching && !isAiAnalyzing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = "جستجو و نمایش نتایج مرتب‌شده",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "جستجو",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }

        // کارت لیست نتایج مرتب‌شده بر اساس اولویت: شبیه‌ترین و نزدیک‌ترین
        AnimatedVisibility(
            visible = prioritizedCandidates.isNotEmpty() && showCandidatesList,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            RankedCandidatesListCard(
                candidates = prioritizedCandidates,
                isDark = isDark,
                onSelectCandidate = { cand ->
                    dragOffsetX = 0f
                    dragOffsetY = 0f
                    zoom = 16
                    showCandidatesList = false
                    searchQuery = cand.title.ifBlank { cand.address }
                    onLocationUpdated(
                        cand.lat,
                        cand.lng,
                        cand.extractedAddress.ifBlank { cand.address.ifBlank { cand.title } }
                    )
                },
                onClose = { showCandidatesList = false }
            )
        }

        // کارت فشرده وضعیت تحلیل (هنگامی که لیست بسته است یا در حال تحلیل/خطا است)
        val showAiStatusCard = aiAddressState !is NeshanAiAddressUiState.Idle &&
            !(showCandidatesList && prioritizedCandidates.isNotEmpty())
        if (showAiStatusCard) {
            NeshanAiAnalysisStatusCard(
                aiAddressState = aiAddressState,
                isDark = isDark,
                candidatesCount = prioritizedCandidates.size,
                showCandidatesList = showCandidatesList,
                onToggleCandidates = { showCandidatesList = !showCandidatesList },
                onRetry = {
                    val editedQuery = searchQuery.trim()
                    val prevSource = when (aiAddressState) {
                        is NeshanAiAddressUiState.Error -> aiAddressState.sourceAddress.trim()
                        is NeshanAiAddressUiState.NoMatch -> aiAddressState.sourceAddress.trim()
                        is NeshanAiAddressUiState.Success -> aiAddressState.sourceAddress.trim()
                        else -> customerAddress.trim()
                    }
                    val target = when {
                        aiAddressState is NeshanAiAddressUiState.Success -> {
                            val matchesPrevTitle = editedQuery == aiAddressState.selectedCandidate.title.trim() ||
                                editedQuery == aiAddressState.selectedCandidate.address.trim() ||
                                editedQuery == aiAddressState.extractedAddress.trim()
                            if (matchesPrevTitle || editedQuery.length < 3) prevSource else editedQuery
                        }
                        editedQuery.length >= 3 -> editedQuery
                        else -> prevSource.ifBlank { resolveAiTargetAddress() }
                    }
                    executeAiAnalysis(target)
                },
                onDismiss = onClearAiAnalysis
            )
        } else if (hasSearched && !isSearching && prioritizedCandidates.isEmpty() && (!searchError.isNullOrBlank() || lastSubmittedQuery.isNotBlank())) {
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
                        text = searchError ?: "نتیجه‌ای برای «$lastSubmittedQuery» پیدا نشد.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // بوم نقشه تعاملی با حداکثر فضای نمایش
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                .clipToBounds()
                .background(
                    when (mapLayerMode) {
                        StepMapLayerMode.NIGHT -> Color(0xFF151E28)
                        StepMapLayerMode.SATELLITE -> Color(0xFF1A2226)
                        StepMapLayerMode.STANDARD -> Color(0xFFDFE7EA)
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
                                        StepMapLayerMode.STANDARD -> "https://tile.openstreetmap.org/$zoom/$wrappedX/$tileY.png"
                                        StepMapLayerMode.SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$zoom/$tileY/$wrappedX"
                                        StepMapLayerMode.NIGHT -> "https://a.basemaps.cartocdn.com/dark_all/$zoom/$wrappedX/$tileY.png"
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

            // نقطه دقیق هدف در مرکز نقشه + پین موقعیت مشتری
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (hasPinnedLocation) CleanGreenPrimary else Color(0xFFEF4444))
                    .border(2.dp, Color.White, CircleShape)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-34).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasPinnedLocation) Color(0xEE0F4C3A) else Color(0xEE4C1D95),
                    border = BorderStroke(1.dp, if (hasPinnedLocation) SemanticOnlineGreen else Color(0xFFC084FC)),
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = if (hasPinnedLocation) "موقعیت پین شد" else "موقعیت مشتری",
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
                    modifier = Modifier.size(38.dp)
                )
            }

            // کنترل‌های شناور نقشه
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MapControlChipButton(
                    icon = when (mapLayerMode) {
                        StepMapLayerMode.STANDARD -> Icons.Default.SatelliteAlt
                        StepMapLayerMode.SATELLITE -> Icons.Default.DarkMode
                        StepMapLayerMode.NIGHT -> Icons.Default.WbSunny
                    },
                    description = "تغییر لایه نقشه",
                    onClick = {
                        mapLayerMode = when (mapLayerMode) {
                            StepMapLayerMode.STANDARD -> StepMapLayerMode.SATELLITE
                            StepMapLayerMode.SATELLITE -> StepMapLayerMode.NIGHT
                            StepMapLayerMode.NIGHT -> StepMapLayerMode.STANDARD
                        }
                    }
                )
                MapControlChipButton(
                    icon = Icons.Default.Add,
                    description = "بزرگ‌نمایی",
                    onClick = { if (zoom < 18) zoom++ }
                )
                MapControlChipButton(
                    icon = Icons.Default.Remove,
                    description = "کوچک‌نمایی",
                    onClick = { if (zoom > 11) zoom-- }
                )
                MapControlChipButton(
                    icon = Icons.Default.MyLocation,
                    description = "دریافت آدرس نقطه",
                    onClick = { triggerReverseGeocode(currentLat, currentLng) }
                )
            }

            // نشانگر مختصات انتخاب‌شده در گوشه بالا
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xDD1A1036),
                border = BorderStroke(0.8.dp, if (hasPinnedLocation) SemanticOnlineGreen else Color(0x70A78BFA)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (hasPinnedLocation) Icons.Default.CheckCircle else Icons.Default.TouchApp,
                        contentDescription = null,
                        tint = if (hasPinnedLocation) SemanticOnlineGreen else Color(0xFFFB923C),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = FarsiUtils.toFarsiDigits(
                            String.format(Locale.US, "%.4f , %.4f", currentLat, currentLng)
                        ),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // دکمه شناور باز کردن دوباره لیست نتایج مرتب‌شده روی نقشه
            if (prioritizedCandidates.isNotEmpty() && !showCandidatesList) {
                Surface(
                    onClick = { showCandidatesList = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xEE1A1036),
                    border = BorderStroke(1.dp, CleanGreenPrimary.copy(alpha = 0.75f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .testTag("neshan_reopen_results_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.ExpandLess,
                            contentDescription = null,
                            tint = SemanticOnlineGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "نتایج مرتب‌شده (${FarsiUtils.toFarsiDigits(prioritizedCandidates.size.toString())})",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // کارت فشرده نمایش و ویرایش آدرس پستی نقطه انتخاب‌شده
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isResolvingAddress) "در حال استعلام آدرس نقطه..." else "آدرس پستی انتخاب‌شده (قابل ویرایش پلاک/واحد):",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isResolvingAddress) CleanOrangeAccent else MaterialTheme.colorScheme.primary
                    )
                    if (isResolvingAddress) {
                        CircularProgressIndicator(
                            color = CleanOrangeAccent,
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.8.dp
                        )
                    }
                }
                OutlinedTextField(
                    value = customerAddress,
                    onValueChange = onAddressEdited,
                    placeholder = { Text("با جابجایی نقشه یا انتخاب از لیست تکمیل می‌شود...", fontSize = 11.sp) },
                    minLines = 1,
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("order_map_address_input")
                )
            }
        }
    }
}

@Composable
private fun RankedCandidatesListCard(
    candidates: List<NeshanCandidate>,
    isDark: Boolean,
    onSelectCandidate: (NeshanCandidate) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        border = BorderStroke(1.dp, CleanGreenPrimary.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 230.dp)
            .testTag("neshan_ranked_results_card")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isDark) Color(0xFF0E2B20) else CleanGreenPrimaryLight.copy(alpha = 0.7f)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = CleanGreenPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "بهترین نتایج (شبیه‌ترین و نزدیک‌ترین)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDark) Color(0xFF86EFAC) else CleanGreenPrimaryDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CleanGreenPrimary.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "${FarsiUtils.toFarsiDigits(candidates.size.toString())} مورد",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color(0xFF86EFAC) else CleanGreenPrimaryDark,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                TextButton(
                    onClick = onClose,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("بستن", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            LazyColumn(
                contentPadding = PaddingValues(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(candidates) { idx, cand ->
                    val isTop = idx == 0
                    val cardBg = when {
                        isTop && isDark -> Color(0xFF103125)
                        isTop -> CleanGreenPrimaryLight.copy(alpha = 0.55f)
                        isDark -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                    val cardBorder = if (isTop) {
                        CleanGreenPrimary.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    }
                    val distLabel = OfflinePersianAddressAnalyzer.formatDistanceLabel(cand.distanceKm)
                    val simLabel = cand.similarityPercent?.let {
                        "شبیه ${FarsiUtils.toFarsiDigits(it.toString())}٪"
                    } ?: when (cand.confidence.lowercase()) {
                        "high" -> "تطابق بالا"
                        "low" -> "تقریبی"
                        else -> "تطابق مناسب"
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectCandidate(cand) }
                            .testTag("neshan_ranked_item_$idx")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isTop) CleanGreenPrimary else PurpleSolidPrimary.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = if (isTop) {
                                                "#۱ بهترین"
                                            } else {
                                                "#${FarsiUtils.toFarsiDigits((idx + 1).toString())}"
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isTop) Color.White else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = cand.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (distLabel.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = CleanOrangeAccent.copy(alpha = 0.16f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.NearMe,
                                                    contentDescription = null,
                                                    tint = CleanOrangeAccent,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                                Text(
                                                    text = distLabel,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isDark) Color(0xFFFDBA74) else Color(0xFFC2410C)
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isTop) {
                                            CleanGreenPrimary.copy(alpha = 0.18f)
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        }
                                    ) {
                                        Text(
                                            text = simLabel,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isTop) {
                                                if (isDark) Color(0xFF86EFAC) else CleanGreenPrimaryDark
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            val displayAddr = cand.extractedAddress.ifBlank { cand.address }
                            if (displayAddr.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Place,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = displayAddr,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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

@Composable
private fun NeshanAiAnalysisStatusCard(
    aiAddressState: NeshanAiAddressUiState,
    isDark: Boolean,
    candidatesCount: Int,
    showCandidatesList: Boolean,
    onToggleCandidates: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val (bgColor, borderColor, accentColor) = when (aiAddressState) {
        is NeshanAiAddressUiState.Analyzing -> Triple(
            if (isDark) Color(0xFF28164F) else Color(0xFFF3E8FF),
            PurpleSolidPrimary.copy(alpha = 0.5f),
            PurpleSolidPrimary
        )
        is NeshanAiAddressUiState.Success -> Triple(
            if (isDark) Color(0xFF0F2E22) else CleanGreenPrimaryLight,
            CleanGreenPrimary.copy(alpha = 0.55f),
            CleanGreenPrimary
        )
        is NeshanAiAddressUiState.NoMatch -> Triple(
            if (isDark) Color(0xFF2B2112) else CleanWarningBg,
            CleanOrangeAccent.copy(alpha = 0.5f),
            CleanOrangeAccent
        )
        is NeshanAiAddressUiState.Error -> Triple(
            if (isDark) Color(0xFF33151B) else CleanRedContainer,
            CleanRedError.copy(alpha = 0.55f),
            CleanRedError
        )
        NeshanAiAddressUiState.Idle -> return
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("neshan_ai_result_card")
    ) {
        when (aiAddressState) {
            is NeshanAiAddressUiState.Analyzing -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = aiAddressState.statusMessage,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "لغو تحلیل",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            is NeshanAiAddressUiState.Success -> {
                val confidenceLabel = when (aiAddressState.confidence.lowercase()) {
                    "high" -> "تطابق بالا"
                    "low" -> "تطابق تقریبی"
                    else -> "تطابق متوسط"
                }
                val distText = OfflinePersianAddressAnalyzer.formatDistanceLabel(aiAddressState.selectedCandidate.distanceKm)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "نزدیک‌ترین آدرس استخراج‌شده ($confidenceLabel)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDark) Color(0xFF86EFAC) else CleanGreenPrimaryDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (candidatesCount > 1) {
                            TextButton(
                                onClick = onToggleCandidates,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("neshan_ai_show_candidates_button")
                            ) {
                                Text(
                                    text = if (showCandidatesList) {
                                        "بستن لیست"
                                    } else {
                                        "لیست (${FarsiUtils.toFarsiDigits(candidatesCount.toString())})"
                                    },
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (distText.isNotBlank()) {
                            Text(
                                text = distText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanOrangeAccent
                            )
                        }
                    }
                    Text(
                        text = aiAddressState.extractedAddress,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${aiAddressState.selectedCandidate.title} • ${aiAddressState.reason}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            is NeshanAiAddressUiState.NoMatch -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                    Text(
                        text = aiAddressState.message,
                        fontSize = 11.sp,
                        color = if (isDark) Color(0xFFFDE68A) else CleanWarningText,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRetry,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("neshan_ai_retry_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("تلاش مجدد", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            is NeshanAiAddressUiState.Error -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                    Text(
                        text = aiAddressState.message,
                        fontSize = 11.sp,
                        color = if (isDark) Color(0xFFFCA5A5) else CleanRedError,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onRetry,
                        colors = ButtonDefaults.textButtonColors(contentColor = accentColor),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("neshan_ai_retry_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("تلاش مجدد", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            NeshanAiAddressUiState.Idle -> Unit
        }
    }
}

@Composable
private fun MapControlChipButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xE61A1036),
        border = BorderStroke(1.dp, Color(0x70A78BFA)),
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(19.dp))
        }
    }
}
