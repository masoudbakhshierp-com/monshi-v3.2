package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Driver
import com.example.data.model.NeshanCandidate
import com.example.data.model.Order
import com.example.data.model.WashStage
import com.example.ui.components.DriverPickerDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDangerButton
import com.example.ui.components.GlassOrangeButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.NeshanMapPickerDialog
import com.example.ui.components.ORDER_LIFECYCLE_STEPS
import com.example.ui.components.UnifiedAddressBox
import com.example.ui.components.UnifiedCardHeaderRow
import com.example.ui.components.UnifiedExpandableOrderCard
import com.example.ui.components.UnifiedHighlightBox
import com.example.ui.components.UnifiedIdentityPhoneRow
import com.example.ui.components.UnifiedSquareActionButton
import com.example.ui.components.UnifiedStageStepperBox
import com.example.ui.components.UnifiedStatusPill
import com.example.ui.components.UnifiedTelemetryPairRow
import com.example.ui.components.formatOrderShortTime
import com.example.ui.theme.*
import com.example.utils.FarsiUtils
import com.example.utils.NavigationUtils
import com.example.utils.PricingUtils
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * نمای مسیریابی (هم‌شکل «مرکز مسیریابی» پنل وب) برای منوهای جمع‌آوری و توزیع.
 *
 * رفتار:
 *  - تب «در انتظار ارسال»: کارت‌های شماره‌دار با ترتیب‌دهی دستی، بهینه‌سازی TSP، زمان‌بندی تخمینی (ETA)،
 *    لینک‌های نشان، تعیین لوکیشن، حذف و «ارسال به سفیر».
 *  - به‌محض ارسال به راننده، سفارش از تب انتظار حذف و در تب «ارسال شده‌ها» به‌صورت لیست (گروه‌بندی بر اساس راننده) نمایش داده می‌شود.
 */
enum class RouteMode { PICKUP, DELIVERY }

private enum class RouteSegment { PENDING, SENT, WORKSHOP }

private data class StopSchedule(val arrival: String, val legMinutes: Int, val legKm: Double)

private data class ScheduleResult(
    val stops: Map<String, StopSchedule>,
    val totalKm: Double,
    val totalMinutes: Int
)

private val DeliveryPurpleAccent = PurpleSolidBright

private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return r * 2 * atan2(sqrt(a), sqrt(1 - a))
}

private val Order.latV: Double get() = lat ?: 0.0
private val Order.lngV: Double get() = lng ?: 0.0

private fun hasExactCoords(o: Order): Boolean = o.latV != 0.0 && o.lngV != 0.0

private fun stopLat(o: Order, idx: Int, wsLat: Double): Double =
    if (hasExactCoords(o)) o.latV else wsLat + 0.02 + idx * 0.012

private fun stopLng(o: Order, idx: Int, wsLng: Double): Double =
    if (hasExactCoords(o)) o.lngV else wsLng + 0.02 + idx * 0.010

private fun parseDeparture(text: String): Int {
    val parts = FarsiUtils.toEnglishDigits(text).split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return h.coerceIn(0, 23) * 60 + m.coerceIn(0, 59)
}

private fun formatClock(totalMinutes: Int): String {
    val h = (totalMinutes / 60) % 24
    val m = totalMinutes % 60
    return FarsiUtils.toFarsiDigits(String.format(Locale.US, "%02d:%02d", h, m))
}

private fun computeSchedules(
    orders: List<Order>,
    startLat: Double,
    startLng: Double,
    departure: String,
    serviceMinutes: Int,
    wsLat: Double,
    wsLng: Double
): ScheduleResult {
    var clock = parseDeparture(departure)
    var prevLat = startLat
    var prevLng = startLng
    var totalKm = 0.0
    var totalMin = 0
    val map = LinkedHashMap<String, StopSchedule>()
    orders.forEachIndexed { idx, o ->
        val lat = stopLat(o, idx, wsLat)
        val lng = stopLng(o, idx, wsLng)
        val dist = haversineKm(prevLat, prevLng, lat, lng)
        val drive = max(3, ((dist / 24.0) * 60).roundToInt() + 2)
        clock += drive
        val arrival = formatClock(clock)
        clock += serviceMinutes
        totalKm += dist
        totalMin += drive
        map[o.id] = StopSchedule(arrival, drive, Math.round(dist * 10) / 10.0)
        prevLat = lat
        prevLng = lng
    }
    return ScheduleResult(map, Math.round(totalKm * 10) / 10.0, totalMin)
}

/** نزدیک‌ترین همسایه (همان الگوریتم پنل) -> ترتیب جدید + کیلومتر صرفه‌جویی */
private fun optimizeNearest(
    items: List<Order>,
    startLat: Double,
    startLng: Double,
    wsLat: Double,
    wsLng: Double
): Pair<List<String>, Double> {
    var curLat = startLat
    var curLng = startLng
    var initial = 0.0
    items.forEachIndexed { idx, o ->
        val lat = stopLat(o, idx, wsLat)
        val lng = stopLng(o, idx, wsLng)
        initial += haversineKm(curLat, curLng, lat, lng)
        curLat = lat
        curLng = lng
    }
    val unvisited = items.mapIndexed { idx, o -> Triple(o.id, stopLat(o, idx, wsLat), stopLng(o, idx, wsLng)) }.toMutableList()
    val sorted = mutableListOf<String>()
    var optimized = 0.0
    var sLat = startLat
    var sLng = startLng
    while (unvisited.isNotEmpty()) {
        var best = 0
        var bestDist = Double.MAX_VALUE
        unvisited.forEachIndexed { i, t ->
            val d = haversineKm(sLat, sLng, t.second, t.third)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        val next = unvisited.removeAt(best)
        sorted.add(next.first)
        optimized += bestDist
        sLat = next.second
        sLng = next.third
    }
    val saved = max(0.0, Math.round((initial - optimized) * 10) / 10.0)
    return sorted to saved
}

@Composable
fun RouteDispatchScreen(
    mode: RouteMode,
    orders: List<Order>,
    drivers: List<Driver>,
    neshanApiKey: String? = null,
    workshopLat: Double = 35.7219,
    workshopLng: Double = 51.3347,
    isAppOffline: Boolean = false,
    onAssign: (Order, Driver) -> Unit,
    onBatchAssign: (List<Order>, Driver) -> Unit,
    onUnassign: (Order) -> Unit,
    onAdvance: (Order) -> Unit,
    onMarkReadyForDelivery: ((Order) -> Unit)? = null,
    onDeleteOrder: ((Order) -> Unit)? = null,
    onSendChat: ((Driver, String) -> Unit)? = null,
    onUpdateOrderLocation: ((Order, Double, Double) -> Unit)? = null,
    neshanCandidates: List<NeshanCandidate> = emptyList(),
    isSearchingNeshan: Boolean = false,
    neshanSearchError: String? = null,
    onSearchNeshan: (String, Double, Double) -> Unit = { _, _, _ -> },
    onClearNeshanSearch: () -> Unit = {},
    onReverseGeocode: suspend (Double, Double) -> String? = { _, _ -> null }
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    val isPickup = mode == RouteMode.PICKUP
    val accent = if (isPickup) CleanOrangeAccent else CleanGreenPrimary
    val solidAccent = if (isPickup) GlassOrangeMid else PurpleSolidPrimary
    val missionType = if (isPickup) "جمع‌آوری فرش از مشتری" else "تحویل فرش به مشتری"

    var selectedDriverId by remember { mutableStateOf("all") }
    var showDriverDropdown by remember { mutableStateOf(false) }
    var showRouteSettings by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var segment by remember { mutableStateOf(RouteSegment.PENDING) }
    var expandedOrderIds by remember { mutableStateOf(setOf<String>()) }
    var departure by remember {
        mutableStateOf(FarsiUtils.toFarsiDigits(SimpleDateFormat("HH:mm", Locale.US).format(Date())))
    }
    var serviceMinutes by remember { mutableStateOf(15) }
    var showServiceDropdown by remember { mutableStateOf(false) }
    var customOrderIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var copiedOrderId by remember { mutableStateOf<String?>(null) }
    var pickerTarget by remember { mutableStateOf<List<Order>?>(null) }
    var orderToDelete by remember { mutableStateOf<Order?>(null) }
    var pinningOrder by remember { mutableStateOf<Order?>(null) }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(4500)
            notice = null
        }
    }
    LaunchedEffect(copiedOrderId) {
        if (copiedOrderId != null) {
            delay(2500)
            copiedOrderId = null
        }
    }

    val effectiveDrivers = remember(drivers, orders) {
        if (drivers.isNotEmpty()) {
            drivers
        } else {
            com.example.data.local.OfflineDataCache.deriveDriversFromOrdersAndSettlements(orders)
        }
    }

    val selectedDriver = effectiveDrivers.firstOrNull { it.id == selectedDriverId }

    // همان قاعده‌ی پنل: با انتخاب راننده، سفارشات او + سفارشات بدون راننده نمایش داده می‌شوند
    val scoped = remember(orders, selectedDriverId) {
        if (selectedDriverId == "all") orders
        else orders.filter { it.driverId == selectedDriverId || it.driverId.isNullOrBlank() }
    }

    val pendingRaw = remember(scoped, mode) {
        scoped.filter {
            if (isPickup) it.stage == WashStage.REGISTERED
            else it.stage == WashStage.READY_FOR_DELIVERY || it.stage == WashStage.RETURNED_TO_CLEAN_WAREHOUSE
        }
    }
    val sentRaw = remember(scoped, mode) {
        scoped.filter {
            if (isPickup) it.stage == WashStage.PICKUP_ASSIGNED else it.stage == WashStage.OUT_FOR_DELIVERY
        }
    }
    val workshopRaw = remember(scoped, mode) {
        if (isPickup) emptyList()
        else scoped.filter { it.stage.isWorkshopGroup || it.stage == WashStage.COLLECTED }
    }

    val query = FarsiUtils.toEnglishDigits(searchQuery.trim().lowercase())
    fun matches(o: Order): Boolean = query.isBlank() ||
        o.customerName.lowercase().contains(query) ||
        FarsiUtils.toEnglishDigits(o.customerPhone).contains(query) ||
        o.trackingCode.lowercase().contains(query) ||
        o.id.lowercase().contains(query) ||
        o.customerAddress.lowercase().contains(query)

    val pendingList = remember(pendingRaw, query, customOrderIds) {
        val base = pendingRaw.filter { matches(it) }
        if (customOrderIds.isEmpty()) base
        else base.sortedWith(Comparator { a, b ->
            val ia = customOrderIds.indexOf(a.id)
            val ib = customOrderIds.indexOf(b.id)
            when {
                ia != -1 && ib != -1 -> ia - ib
                ia != -1 -> -1
                ib != -1 -> 1
                else -> 0
            }
        })
    }
    val sentList = remember(sentRaw, query) { sentRaw.filter { matches(it) } }
    val workshopList = remember(workshopRaw, query) { workshopRaw.filter { matches(it) } }

    val startLat = if (selectedDriver != null && selectedDriver.currentLat != 0.0) selectedDriver.currentLat else workshopLat
    val startLng = if (selectedDriver != null && selectedDriver.currentLng != 0.0) selectedDriver.currentLng else workshopLng

    val schedule = remember(pendingList, departure, serviceMinutes, startLat, startLng, workshopLat, workshopLng) {
        computeSchedules(pendingList, startLat, startLng, departure, serviceMinutes, workshopLat, workshopLng)
    }
    val fuelLiters = String.format(Locale.US, "%.1f", schedule.totalKm * 8.5 / 100.0)

    val activeCounts = remember(orders) {
        orders.filter { it.stage == WashStage.PICKUP_ASSIGNED || it.stage == WashStage.OUT_FOR_DELIVERY }
            .mapNotNull { it.driverId }
            .groupingBy { it }
            .eachCount()
    }

    fun singleChatText(order: Order, drv: Driver): String {
        val url = NavigationUtils.getBaladWebUrl(
            if (hasExactCoords(order)) order.latV else workshopLat,
            if (hasExactCoords(order)) order.lngV else workshopLng
        )
        return "[دستور مرکز]: سفیر محترم ${drv.name}، ماموریت جدید ($missionType) سفارش ${order.trackingCode} (${order.customerName}) ثبت شد.\n" +
            "آدرس: ${order.customerAddress}\nمسیریابی با بلد: $url"
    }

    fun batchChatText(list: List<Order>, drv: Driver): String {
        val summary = list.mapIndexed { i, o -> "${i + 1}. ${o.customerName} (${o.customerAddress})" }.joinToString("\n")
        return "[دستور مرکز]: سفیر محترم ${drv.name}، تعداد ${FarsiUtils.toFarsiDigits(list.size.toString())} ماموریت جدید به شما تخصیص یافت:\n$summary"
    }

    fun moveStop(orderId: String, up: Boolean) {
        val ids = pendingList.map { it.id }.toMutableList()
        val index = ids.indexOf(orderId)
        if (index == -1) return
        val target = if (up) index - 1 else index + 1
        if (target < 0 || target >= ids.size) return
        val moved = ids.removeAt(index)
        ids.add(target, moved)
        customOrderIds = ids
    }

    // ---------------- Dialogs ----------------
    pickerTarget?.let { list ->
        val isBatch = list.size > 1
        DriverPickerDialog(
            title = if (isBatch) {
                "تخصیص گروهی ${if (isPickup) "دریافت" else "ارسال"} (${FarsiUtils.toFarsiDigits(list.size.toString())} سفارش)"
            } else {
                "انتخاب سفیر برای ${if (isPickup) "جمع‌آوری" else "تحویل"}"
            },
            subtitle = if (isBatch) "سفارشات همزمان برای اپ راننده ارسال می‌شوند"
            else "سفارش ${list.first().trackingCode} • ${list.first().customerName}",
            drivers = effectiveDrivers,
            activeOrderCountsByDriver = activeCounts,
            isAppOffline = isAppOffline,
            onDismiss = { pickerTarget = null },
            onSelectDriver = { drv ->
                if (isBatch) {
                    onBatchAssign(list, drv)
                    onSendChat?.invoke(drv, batchChatText(list, drv))
                    notice = "تعداد ${FarsiUtils.toFarsiDigits(list.size.toString())} سفارش به سفیر ${drv.name} ارسال شد و به «ارسال شده‌ها» منتقل گردید."
                } else {
                    val o = list.first()
                    onAssign(o, drv)
                    onSendChat?.invoke(drv, singleChatText(o, drv))
                    notice = "سفارش ${o.trackingCode} به سفیر ${drv.name} ارسال شد و به «ارسال شده‌ها» منتقل گردید."
                }
                customOrderIds = customOrderIds - list.map { it.id }.toSet()
                pickerTarget = null
            }
        )
    }

    orderToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { orderToDelete = null },
            containerColor = DarkSurfaceElevated,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("حذف سفارش ${target.trackingCode}", fontWeight = FontWeight.Bold) },
            text = { Text("سفارش «${target.customerName}» برای همیشه از سامانه حذف می‌شود. ادامه می‌دهید؟", fontSize = 13.sp) },
            confirmButton = {
                GlassDangerButton(
                    onClick = {
                        onDeleteOrder?.invoke(target)
                        customOrderIds = customOrderIds - target.id
                        notice = "سفارش ${target.trackingCode} حذف شد."
                        orderToDelete = null
                    }
                ) { Text("حذف سفارش", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            },
            dismissButton = {
                GlassSecondaryButton(onClick = { orderToDelete = null }) {
                    Text("انصراف", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        )
    }

    pinningOrder?.let { target ->
        NeshanMapPickerDialog(
            initialLat = if (hasExactCoords(target)) target.latV else workshopLat,
            initialLng = if (hasExactCoords(target)) target.lngV else workshopLng,
            initialAddress = target.customerAddress,
            neshanApiKey = neshanApiKey.orEmpty(),
            searchCandidates = neshanCandidates,
            isSearching = isSearchingNeshan,
            searchError = neshanSearchError,
            onSearch = { term, lat, lng -> onSearchNeshan(term, lat, lng) },
            onClearSearch = onClearNeshanSearch,
            onReverseGeocode = onReverseGeocode,
            onDismiss = {
                onClearNeshanSearch()
                pinningOrder = null
            },
            onConfirmLocation = { lat, lng, _ ->
                onUpdateOrderLocation?.invoke(target, lat, lng)
                notice = "موقعیت دقیق سفارش ${target.trackingCode} ثبت شد."
                onClearNeshanSearch()
                pinningOrder = null
            }
        )
    }

    // ---------------- Screen ----------------
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 780.dp)
            .padding(horizontal = 16.dp)
            .testTag("route_dispatch_list"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)
    ) {
        // 1. Compact Filter & Search Bar + Expandable Route Settings Drawer
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("جستجو: نام، تلفن، آدرس یا کد...", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "پاک کردن")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )

                    // Driver selector pill
                    Box {
                        GlassSecondaryButton(
                            onClick = { showDriverDropdown = true },
                            warmAccent = selectedDriver != null,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(52.dp)
                        ) {
                            Icon(
                                Icons.Default.LocalShipping,
                                contentDescription = "فیلتر سفیر",
                                tint = if (selectedDriver != null) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = selectedDriver?.name ?: "همه",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 76.dp)
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(
                            expanded = showDriverDropdown,
                            onDismissRequest = { showDriverDropdown = false },
                            containerColor = DarkSurfaceElevated
                        ) {
                            DropdownMenuItem(
                                text = { Text("همه سفیران و ناوگان فعال") },
                                onClick = {
                                    selectedDriverId = "all"
                                    showDriverDropdown = false
                                }
                            )
                            effectiveDrivers.forEach { d ->
                                DropdownMenuItem(
                                    text = { Text("${d.name}${if (d.vehicleModel.isNotBlank()) " (${d.vehicleModel})" else ""}") },
                                    onClick = {
                                        selectedDriverId = d.id
                                        showDriverDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    // Toggle route/schedule drawer
                    FilledTonalIconButton(
                        onClick = { showRouteSettings = !showRouteSettings },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (showRouteSettings || customOrderIds.isNotEmpty()) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (showRouteSettings || customOrderIds.isNotEmpty()) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("route_settings_toggle")
                    ) {
                        Box {
                            Icon(Icons.Default.Tune, contentDescription = "تنظیمات و بهینه‌سازی مسیر")
                            if (customOrderIds.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(7.dp)
                                        .offset(x = 2.dp, y = (-2).dp)
                                ) {
                                    Surface(shape = CircleShape, color = accent, modifier = Modifier.fillMaxSize()) {}
                                }
                            }
                        }
                    }
                }

                // Expandable route & timing settings drawer (closed by default to keep screen airy)
                AnimatedVisibility(
                    visible = showRouteSettings,
                    enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
                ) {
                    GlassCard(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "تنظیمات زمان‌بندی و مسیر",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (pendingList.isNotEmpty()) {
                                    Text(
                                        text = "${FarsiUtils.toFarsiDigits(schedule.totalKm.toString())} km • ${FarsiUtils.toFarsiDigits(schedule.totalMinutes.toString())} د • ~${FarsiUtils.toFarsiDigits(fuelLiters)} L",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = accent
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = departure,
                                    onValueChange = { v -> departure = v.filter { it.isDigit() || it == ':' }.take(5) },
                                    label = { Text("شروع حرکت", fontSize = 10.sp) },
                                    leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    GlassSecondaryButton(
                                        onClick = { showServiceDropdown = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                    ) {
                                        Text(
                                            text = "توقف: ${FarsiUtils.toFarsiDigits(serviceMinutes.toString())} د",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                    }
                                    DropdownMenu(
                                        expanded = showServiceDropdown,
                                        onDismissRequest = { showServiceDropdown = false },
                                        containerColor = DarkSurfaceElevated
                                    ) {
                                        listOf(10, 15, 20, 30).forEach { m ->
                                            DropdownMenuItem(
                                                text = { Text("${FarsiUtils.toFarsiDigits(m.toString())} دقیقه") },
                                                onClick = {
                                                    serviceMinutes = m
                                                    showServiceDropdown = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassOrangeButton(
                                    onClick = {
                                        if (pendingList.size < 2) {
                                            notice = "برای بهینه‌سازی حداقل به ۲ سفارش نیاز است."
                                        } else {
                                            val (sorted, saved) = optimizeNearest(pendingList, startLat, startLng, workshopLat, workshopLng)
                                            customOrderIds = sorted
                                            notice = "ایستگاه‌ها بهینه‌سازی شدند! صرفه‌جویی تخمینی: ${FarsiUtils.toFarsiDigits(saved.toString())} کیلومتر."
                                        }
                                    },
                                    enabled = pendingList.size >= 2,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("route_drawer_optimize_button")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (isPickup) "بهینه‌سازی دریافت" else "بهینه‌سازی ارسال",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                if (customOrderIds.isNotEmpty()) {
                                    GlassSecondaryButton(
                                        onClick = {
                                            customOrderIds = emptyList()
                                            notice = "ترتیب ایستگاه‌ها به حالت اولیه بازنشانی شد."
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("بازنشانی", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Toast
        notice?.let { msg ->
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = PurpleSolidPrimary, contentColor = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(msg, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = { notice = null },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // 2. Segments Tab Bar (counts built right in, replacing 5 heavy KPI boxes)
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, GlassCardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SegmentButton(
                        label = if (isPickup) "صف دریافت" else "انتظار ارسال",
                        count = pendingRaw.size,
                        selected = segment == RouteSegment.PENDING,
                        accent = solidAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("route_segment_pending"),
                        onClick = { segment = RouteSegment.PENDING }
                    )
                    SegmentButton(
                        label = "ارسال شده‌ها",
                        count = sentRaw.size,
                        selected = segment == RouteSegment.SENT,
                        accent = solidAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("route_segment_sent"),
                        onClick = { segment = RouteSegment.SENT }
                    )
                    if (!isPickup && onMarkReadyForDelivery != null) {
                        SegmentButton(
                            label = "در کارگاه",
                            count = workshopRaw.size,
                            selected = segment == RouteSegment.WORKSHOP,
                            accent = solidAccent,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("route_segment_workshop"),
                            onClick = { segment = RouteSegment.WORKSHOP }
                        )
                    }
                }
            }
        }

        when (segment) {
            RouteSegment.PENDING -> {
                // Contextual batch action bar shown ONLY when there are pending items
                if (pendingList.isNotEmpty()) {
                    item {
                        GlassCard(
                            shape = RoundedCornerShape(14.dp),
                            highlighted = true,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${FarsiUtils.toFarsiDigits(pendingList.size.toString())} ایستگاه • ${FarsiUtils.toFarsiDigits(schedule.totalKm.toString())} km",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "زمان مسیر: ${FarsiUtils.toFarsiDigits(schedule.totalMinutes.toString())} دقیقه",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (pendingList.size >= 2) {
                                        GlassSecondaryButton(
                                            onClick = {
                                                val (sorted, saved) = optimizeNearest(pendingList, startLat, startLng, workshopLat, workshopLng)
                                                customOrderIds = sorted
                                                notice = "مسیر بهینه شد (صرفه‌جویی ${FarsiUtils.toFarsiDigits(saved.toString())} km)"
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("route_optimize_button")
                                        ) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp), tint = accent)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("چینش", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent)
                                        }
                                    }

                                    GlassOrangeButton(
                                        onClick = { pickerTarget = pendingList },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag(if (isPickup) "batch_assign_collection_button" else "batch_assign_distribution_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "ارسال همه (${FarsiUtils.toFarsiDigits(pendingList.size.toString())})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (pendingList.isEmpty()) {
                    item {
                        val shortcutLabel: String?
                        val shortcutAction: (() -> Unit)?
                        when {
                            query.isNotBlank() -> {
                                shortcutLabel = "پاک کردن جستجو"
                                shortcutAction = { searchQuery = "" }
                            }
                            !isPickup && workshopRaw.isNotEmpty() && onMarkReadyForDelivery != null -> {
                                shortcutLabel = "مشاهده ${FarsiUtils.toFarsiDigits(workshopRaw.size.toString())} سفارش در کارگاه"
                                shortcutAction = { segment = RouteSegment.WORKSHOP }
                            }
                            sentRaw.isNotEmpty() -> {
                                shortcutLabel = "مشاهده ${FarsiUtils.toFarsiDigits(sentRaw.size.toString())} سفارش ارسال‌شده"
                                shortcutAction = { segment = RouteSegment.SENT }
                            }
                            else -> {
                                shortcutLabel = null
                                shortcutAction = null
                            }
                        }
                        EmptyRouteState(
                            isPickup = isPickup,
                            accent = accent,
                            title = if (query.isNotBlank()) "هیچ سفارشی با این عبارت یافت نشد."
                            else if (isPickup) "سفارشی در انتظار دریافت نیست"
                            else "سفارشی در انتظار ارسال نیست",
                            subtitle = if (isPickup) "سفارش‌های جدید ثبت‌شده در این بخش قرار می‌گیرند."
                            else if (workshopRaw.isNotEmpty()) "${FarsiUtils.toFarsiDigits(workshopRaw.size.toString())} سفارش در حال شست‌وشو در بخش «در کارگاه» است."
                            else "سفارش‌های آماده تحویل به صورت خودکار در این فهرست قرار می‌گیرند.",
                            actionLabel = shortcutLabel,
                            onAction = shortcutAction
                        )
                    }
                } else {
                    itemsIndexed(pendingList, key = { _, o -> o.id }) { idx, order ->
                        val isExpanded = expandedOrderIds.contains(order.id)
                        PendingStopCard(
                            order = order,
                            index = idx,
                            total = pendingList.size,
                            isPickup = isPickup,
                            accent = accent,
                            schedule = schedule.stops[order.id],
                            copied = copiedOrderId == order.id,
                            canDelete = onDeleteOrder != null,
                            canPin = onUpdateOrderLocation != null,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                expandedOrderIds = if (isExpanded) {
                                    expandedOrderIds - order.id
                                } else {
                                    expandedOrderIds + order.id
                                }
                            },
                            onMoveUp = { moveStop(order.id, true) },
                            onMoveDown = { moveStop(order.id, false) },
                            onDelete = { orderToDelete = order },
                            onPin = { pinningOrder = order },
                            onAssign = { pickerTarget = listOf(order) },
                            onNeshanApp = {
                                NavigationUtils.launchBalad(context, order.lat, order.lng, order.customerAddress)
                            },
                            onNeshanWeb = {
                                val la = if (hasExactCoords(order)) order.latV else workshopLat
                                val ln = if (hasExactCoords(order)) order.lngV else workshopLng
                                runCatching { uriHandler.openUri(NavigationUtils.getBaladWebUrl(la, ln)) }
                            },
                            onCopy = {
                                val la = if (hasExactCoords(order)) order.latV else workshopLat
                                val ln = if (hasExactCoords(order)) order.lngV else workshopLng
                                clipboard.setText(AnnotatedString(NavigationUtils.getBaladWebUrl(la, ln)))
                                copiedOrderId = order.id
                            },
                            onCall = { NavigationUtils.makePhoneCall(context, order.customerPhone) }
                        )
                    }
                }
            }

            RouteSegment.SENT -> {
                if (sentList.isEmpty()) {
                    item {
                        EmptyRouteState(
                            isPickup = isPickup,
                            accent = accent,
                            title = if (query.isNotBlank()) "هیچ سفارشی با این عبارت یافت نشد." else "هنوز سفارشی برای سفیر ارسال نشده است",
                            subtitle = "سفارش‌هایی که به راننده ارسال می‌کنید از فهرست انتظار حذف و اینجا نمایش داده می‌شوند."
                        )
                    }
                } else {
                    val grouped = sentList.groupBy { it.driverName.orEmpty().ifBlank { "سفیر نامشخص" } }
                    grouped.forEach { (driverName, list) ->
                        item(key = "hdr_$driverName") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("سفیر: $driverName", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = CleanGreenPrimaryDark)
                                Text(
                                    "${FarsiUtils.toFarsiDigits(list.size.toString())} سفارش",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(list, key = { it.id }) { order ->
                            val isExpanded = expandedOrderIds.contains(order.id)
                            SentOrderRow(
                                order = order,
                                isPickup = isPickup,
                                accent = accent,
                                isExpanded = isExpanded,
                                onToggleExpand = {
                                    expandedOrderIds = if (isExpanded) {
                                        expandedOrderIds - order.id
                                    } else {
                                        expandedOrderIds + order.id
                                    }
                                },
                                onUnassign = { onUnassign(order) },
                                onAdvance = { onAdvance(order) },
                                onCall = { NavigationUtils.makePhoneCall(context, order.customerPhone) },
                                onNavigate = { NavigationUtils.launchBalad(context, order.lat, order.lng, order.customerAddress) }
                            )
                        }
                    }
                }
            }

            RouteSegment.WORKSHOP -> {
                if (workshopList.isEmpty()) {
                    item {
                        EmptyRouteState(
                            isPickup = isPickup,
                            accent = accent,
                            title = "سفارشی در کارگاه نیست",
                            subtitle = "سفارش‌های در حال شست‌وشو اینجا نمایش داده می‌شوند تا پس از اتمام، «آماده تحویل» شوند."
                        )
                    }
                } else {
                    items(workshopList, key = { it.id }) { order ->
                        val isExpanded = expandedOrderIds.contains(order.id)
                        WorkshopRouteCard(
                            order = order,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                expandedOrderIds = if (isExpanded) {
                                    expandedOrderIds - order.id
                                } else {
                                    expandedOrderIds + order.id
                                }
                            },
                            onCall = { NavigationUtils.makePhoneCall(context, order.customerPhone) },
                            onMarkReadyForDelivery = { onMarkReadyForDelivery?.invoke(order) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentButton(
    label: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent else Color.Transparent,
        contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(5.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) Color.White.copy(alpha = 0.25f) else accent.copy(alpha = 0.16f)
            ) {
                Text(
                    text = FarsiUtils.toFarsiDigits(count.toString()),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyRouteState(
    isPickup: Boolean,
    accent: Color,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isPickup) Icons.Default.Inventory2 else Icons.Default.LocalShipping,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(36.dp)
            )
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null && onAction != null) {
                GlassSecondaryButton(
                    onClick = onAction,
                    warmAccent = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .heightIn(min = 48.dp)
                ) {
                    Text(actionLabel, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PendingStopCard(
    order: Order,
    index: Int,
    total: Int,
    isPickup: Boolean,
    accent: Color,
    schedule: StopSchedule?,
    copied: Boolean,
    canDelete: Boolean,
    canPin: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onPin: () -> Unit,
    onAssign: () -> Unit,
    onNeshanApp: () -> Unit,
    onNeshanWeb: () -> Unit,
    onCopy: () -> Unit,
    onCall: () -> Unit
) {
    val exact = hasExactCoords(order)
    val areaVal = if (order.totalArea > 0.0) order.totalArea else order.carpets.sumOf { it.area }
    val areaText = if (areaVal > 0.0) FarsiUtils.formatArea(areaVal) else "در انتظار متراژ"
    val (fallbackTimeTitle, fallbackTimeSub) = formatOrderShortTime(order)

    val activeStep = if (isPickup) 1 else 3
    val stopOrderText = FarsiUtils.toFarsiDigits((index + 1).toString())
    val stageSummary = if (isPickup) {
        "مرحله فعلی: نوبت $stopOrderText در صف اعزام جمع‌آوری"
    } else {
        "مرحله فعلی: نوبت $stopOrderText در صف ارسال به مشتری"
    }

    val simplifiedRemaining = PricingUtils.roundDownToThousand(order.remainingAmount)
    val summaryBadge = when {
        !exact && canPin -> "نیاز به لوکیشن"
        !isPickup && simplifiedRemaining > 0L -> "مانده: ${FarsiUtils.formatPriceShort(simplifiedRemaining)}"
        !isPickup && order.finalPayable > 0L && simplifiedRemaining <= 0L -> "تسویه کامل"
        schedule != null -> "رسیدن ${schedule.arrival}"
        else -> "${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته"
    }
    val summaryBadgeBg = if (!exact && canPin) CleanWarningBg else CleanGreenPrimaryLight
    val summaryBadgeFg = if (!exact && canPin) CleanWarningText else CleanGreenPrimaryDark

    UnifiedExpandableOrderCard(
        customerName = "$stopOrderText. ${order.customerName.ifBlank { "مشتری بدون نام" }}",
        subtitle = "${FarsiUtils.toFarsiDigits(order.customerPhone.ifBlank { order.trackingCode })} • ${order.trackingCode}",
        badgeText = summaryBadge,
        isExpanded = isExpanded,
        onToggleExpand = onToggleExpand,
        badgeBackgroundColor = summaryBadgeBg,
        badgeContentColor = summaryBadgeFg,
        modifier = Modifier.testTag("pending_order_card_${order.id}"),
        headerModifier = Modifier.testTag("pending_order_header_${order.id}")
    ) {
            // 1. ردیف هدر: شماره نوبت و کد رهگیری + کنترل ترتیب و وضعیت
            UnifiedCardHeaderRow(
                primaryBadgeText = "${if (isPickup) "دریافت" else "ارسال"} $stopOrderText • ${order.trackingCode}"
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onMoveUp,
                            enabled = index > 0,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                contentDescription = "نوبت بالاتر",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = onMoveDown,
                            enabled = index < total - 1,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.ArrowDownward,
                                contentDescription = "نوبت پایین‌تر",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 2. نام مشتری + دکمه تماس یک‌ضرب
            UnifiedIdentityPhoneRow(
                name = order.customerName.ifBlank { "مشتری بدون نام" },
                phone = order.customerPhone,
                subtitle = if (isPickup) "در انتظار اعزام سفیر" else "در انبار آماده توزیع",
                onCall = onCall
            )

            // 3. استپر چرخه سفارش
            UnifiedStageStepperBox(
                steps = ORDER_LIFECYCLE_STEPS,
                activeIndex = activeStep,
                currentStageSummary = stageSummary
            )

            // 4. باکس نشانی دقیق مشتری + دکمه نشان
            UnifiedAddressBox(
                address = order.customerAddress,
                onOpenNeshan = onNeshanApp
            )

            // 5. ردیف مشخصات فرش‌ها و زمان‌بندی ETA
            UnifiedTelemetryPairRow(
                startIcon = Icons.Default.Inventory2,
                startTitle = "${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته فرش",
                startSubtitle = areaText,
                endIcon = Icons.Default.Schedule,
                endTitle = if (schedule != null) "رسیدن ${schedule.arrival}" else fallbackTimeTitle,
                endSubtitle = if (schedule != null) {
                    "${FarsiUtils.toFarsiDigits(schedule.legKm.toString())} کیلومتر • ${FarsiUtils.toFarsiDigits(schedule.legMinutes.toString())} دقیقه"
                } else {
                    fallbackTimeSub
                }
            )

            // 6. باکس هایلایت مختصات نقشه، وضعیت تسویه/قفسه تمیز
            if (canPin || (!isPickup && (order.finalPayable > 0L || !order.cleanRackCode.isNullOrBlank()))) {
                UnifiedHighlightBox(warmAccent = !exact && canPin) {
                    if (canPin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (exact) Icons.Default.MyLocation else Icons.Default.LocationOff,
                                    contentDescription = null,
                                    tint = if (exact) CleanGreenPrimary else CleanRedError,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "موقعیت روی نقشه:",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                onClick = onPin,
                                shape = RoundedCornerShape(9.dp),
                                color = if (exact) CleanGreenPrimary.copy(alpha = 0.16f) else CleanRedError.copy(alpha = 0.15f),
                                border = BorderStroke(
                                    1.dp,
                                    if (exact) CleanGreenPrimary.copy(alpha = 0.35f) else CleanRedError.copy(alpha = 0.35f)
                                )
                            ) {
                                Text(
                                    text = if (exact) "مختصات دقیق ✓" else "تعیین لوکیشن 📍",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (exact) CleanGreenPrimaryDark else CleanRedError,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (!isPickup && order.finalPayable > 0L) {
                        if (canPin) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "وضعیت مالی تحویل:",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            UnifiedStatusPill(
                                text = if (simplifiedRemaining <= 0L) {
                                    "تسویه کامل ✓"
                                } else {
                                    "مانده: ${FarsiUtils.formatPrice(simplifiedRemaining)}"
                                },
                                backgroundColor = if (simplifiedRemaining <= 0L) CleanGreenPrimaryLight else CleanWarningBg,
                                contentColor = if (simplifiedRemaining <= 0L) CleanGreenPrimaryDark else CleanWarningText
                            )
                        }
                    }

                    if (!isPickup && !order.cleanRackCode.isNullOrBlank()) {
                        Text(
                            text = "قفسه انبار تمیز: ${order.cleanRackCode}${if (!order.returnReason.isNullOrBlank()) " • علت برگشت: ${order.returnReason}" else ""}",
                            fontSize = 11.sp,
                            color = CleanOrangeAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 7. نوار اکشن پایین کارت
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UnifiedSquareActionButton(
                    icon = Icons.Default.Call,
                    contentDescription = "تماس با مشتری",
                    onClick = onCall,
                    enabled = order.customerPhone.isNotBlank(),
                    tint = CleanGreenPrimary
                )
                UnifiedSquareActionButton(
                    icon = Icons.Default.Language,
                    contentDescription = "باز کردن در بلد وب",
                    onClick = onNeshanWeb,
                    tint = accent
                )
                UnifiedSquareActionButton(
                    icon = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                    contentDescription = if (copied) "لینک کپی شد" else "کپی لینک نقشه",
                    onClick = onCopy,
                    tint = if (copied) CleanGreenPrimary else MaterialTheme.colorScheme.onSurface
                )
                if (canDelete) {
                    UnifiedSquareActionButton(
                        icon = Icons.Default.DeleteOutline,
                        contentDescription = "حذف سفارش",
                        onClick = onDelete,
                        tint = CleanRedError,
                        borderColor = CleanRedError.copy(alpha = 0.28f)
                    )
                }

                GlassOrangeButton(
                    onClick = onAssign,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("assign_route_${order.id}")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "ارسال به سفیر",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
    }
}

@Composable
private fun SentOrderRow(
    order: Order,
    isPickup: Boolean,
    accent: Color,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onUnassign: () -> Unit,
    onAdvance: () -> Unit,
    onCall: () -> Unit,
    onNavigate: () -> Unit
) {
    val areaVal = if (order.totalArea > 0.0) order.totalArea else order.carpets.sumOf { it.area }
    val areaText = if (areaVal > 0.0) FarsiUtils.formatArea(areaVal) else "ثبت متراژ در محل"
    val (timeTitle, timeSubtitle) = formatOrderShortTime(order)

    UnifiedExpandableOrderCard(
        customerName = order.customerName.ifBlank { "مشتری بدون نام" },
        subtitle = "${FarsiUtils.toFarsiDigits(order.customerPhone.ifBlank { order.trackingCode })} • سفیر: ${order.driverName.orEmpty().ifBlank { "نامشخص" }}",
        badgeText = if (isPickup) "در مسیر جمع‌آوری" else "در مسیر تحویل",
        isExpanded = isExpanded,
        onToggleExpand = onToggleExpand,
        badgeBackgroundColor = accent.copy(alpha = 0.16f),
        badgeContentColor = if (isPickup) CleanWarningText else CleanGreenPrimaryDark,
        modifier = Modifier.testTag("sent_order_card_${order.id}"),
        headerModifier = Modifier.testTag("sent_order_header_${order.id}")
    ) {
            UnifiedCardHeaderRow(
                primaryBadgeText = "سفارش ${order.trackingCode}"
            ) {
                UnifiedStatusPill(
                    text = if (isPickup) "در مسیر جمع‌آوری" else "در مسیر تحویل",
                    backgroundColor = accent.copy(alpha = 0.16f),
                    contentColor = if (isPickup) CleanWarningText else CleanGreenPrimaryDark
                )
            }

            UnifiedIdentityPhoneRow(
                name = order.customerName.ifBlank { "مشتری بدون نام" },
                phone = order.customerPhone,
                subtitle = "سفیر: ${order.driverName.orEmpty().ifBlank { "نامشخص" }}",
                onCall = onCall
            )

            UnifiedStageStepperBox(
                steps = ORDER_LIFECYCLE_STEPS,
                activeIndex = if (isPickup) 1 else 3,
                currentStageSummary = if (isPickup) {
                    "مرحله فعلی: سفیر در مسیر دریافت فرش از مشتری"
                } else {
                    "مرحله فعلی: سفیر در مسیر تحویل نهایی به مشتری"
                }
            )

            UnifiedAddressBox(
                address = order.customerAddress,
                onOpenNeshan = onNavigate
            )

            UnifiedTelemetryPairRow(
                startIcon = Icons.Default.Inventory2,
                startTitle = "${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته فرش",
                startSubtitle = areaText,
                endIcon = Icons.Default.Schedule,
                endTitle = timeTitle,
                endSubtitle = timeSubtitle
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UnifiedSquareActionButton(
                    icon = Icons.Default.Call,
                    contentDescription = "تماس با مشتری",
                    onClick = onCall,
                    enabled = order.customerPhone.isNotBlank(),
                    tint = CleanGreenPrimary
                )

                GlassSecondaryButton(
                    onClick = onUnassign,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("لغو ارسال", fontSize = 11.sp, color = CleanRedError, fontWeight = FontWeight.Bold)
                }

                GlassOrangeButton(
                    onClick = onAdvance,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isPickup) "ثبت دریافت فرش" else "ثبت تحویل نهایی",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
    }
}

@Composable
private fun WorkshopRouteCard(
    order: Order,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCall: () -> Unit,
    onMarkReadyForDelivery: () -> Unit
) {
    val areaVal = if (order.totalArea > 0.0) order.totalArea else order.carpets.sumOf { it.area }
    val areaText = if (areaVal > 0.0) FarsiUtils.formatArea(areaVal) else "در انتظار متراژ"
    val (timeTitle, timeSubtitle) = formatOrderShortTime(order)

    UnifiedExpandableOrderCard(
        customerName = order.customerName.ifBlank { "مشتری بدون نام" },
        subtitle = "${FarsiUtils.toFarsiDigits(order.customerPhone.ifBlank { order.trackingCode })} • ${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته",
        badgeText = order.stage.persianLabel,
        isExpanded = isExpanded,
        onToggleExpand = onToggleExpand,
        badgeBackgroundColor = CleanGreenPrimaryLight,
        badgeContentColor = CleanGreenPrimaryDark,
        modifier = Modifier.testTag("workshop_order_card_${order.id}"),
        headerModifier = Modifier.testTag("workshop_order_header_${order.id}")
    ) {
            UnifiedCardHeaderRow(
                primaryBadgeText = "سفارش ${order.trackingCode}"
            ) {
                UnifiedStatusPill(
                    text = order.stage.persianLabel,
                    backgroundColor = CleanGreenPrimaryLight,
                    contentColor = CleanGreenPrimaryDark
                )
            }

            UnifiedIdentityPhoneRow(
                name = order.customerName.ifBlank { "مشتری بدون نام" },
                phone = order.customerPhone,
                subtitle = order.rackCode?.takeIf { it.isNotBlank() }?.let { "قفسه $it" },
                onCall = onCall
            )

            UnifiedStageStepperBox(
                steps = listOf("انبار کارگاه", "سالن شست‌وشو", "ارسال برای تحویل"),
                activeIndex = if (order.stage.isWashingWarehouseEntry) 0 else 1,
                currentStageSummary = "مرحله فعلی: ${order.stage.persianLabel} در کارگاه"
            )

            UnifiedTelemetryPairRow(
                startIcon = Icons.Default.LocalLaundryService,
                startTitle = "${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته فرش",
                startSubtitle = areaText,
                endIcon = Icons.Default.Schedule,
                endTitle = timeTitle,
                endSubtitle = timeSubtitle
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UnifiedSquareActionButton(
                    icon = Icons.Default.Call,
                    contentDescription = "تماس با مشتری",
                    onClick = onCall,
                    enabled = order.customerPhone.isNotBlank(),
                    tint = CleanGreenPrimary
                )

                GlassOrangeButton(
                    onClick = onMarkReadyForDelivery,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "آماده تحویل کن",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
    }
}
