package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Order
import com.example.data.model.WashStage
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassOrangeButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.QrCodeScannerDialog
import com.example.ui.components.QrScanFeedback
import com.example.ui.components.UnifiedCardHeaderRow
import com.example.ui.components.UnifiedExpandableOrderCard
import com.example.ui.components.UnifiedHighlightBox
import com.example.ui.components.UnifiedIdentityPhoneRow
import com.example.ui.components.UnifiedSquareActionButton
import com.example.ui.components.UnifiedStageStepperBox
import com.example.ui.components.UnifiedStatusPill
import com.example.ui.components.UnifiedTelemetryPairRow
import com.example.ui.components.WashingCarpetVerificationDialog
import com.example.ui.components.carpetVerificationKey
import com.example.ui.components.effectiveCarpetTag
import com.example.ui.components.findCarpetMatchAcrossWarehouse
import com.example.ui.components.findCarpetMatchAcrossWashingMenu
import com.example.ui.components.formatOrderShortTime
import com.example.ui.components.matchesScannedQrToCarpet
import com.example.ui.theme.*
import com.example.utils.FarsiUtils
import com.example.utils.NavigationUtils

private enum class WashSegment { WAREHOUSE, WASHING }

internal data class WashingCardStageOption(
    val stage: WashStage,
    val label: String
)

/** دو مرحله روی کارت‌های منوی شست‌وشو (همگام با WashStage پنل) */
internal val washPipeline = listOf(
    WashStage.WASHING,
    WashStage.READY_FOR_DELIVERY
)

internal val washingCardStageOptions = listOf(
    WashingCardStageOption(WashStage.WASHING, "سالن شست‌وشو"),
    WashingCardStageOption(WashStage.READY_FOR_DELIVERY, "ارسال برای تحویل")
)

internal fun nextWashStage(stage: WashStage): WashStage? = when {
    stage.isWashingWarehouseEntry -> WashStage.WASHING
    stage.isInActiveWashing -> WashStage.READY_FOR_DELIVERY
    else -> null
}

internal fun washStageDisplayLabel(stage: WashStage): String = when {
    stage == WashStage.WASHING || stage.isInActiveWashing -> "سالن شست‌وشو"
    stage == WashStage.READY_FOR_DELIVERY -> "ارسال برای تحویل"
    else -> stage.persianLabel
}

internal fun warehouseOrders(orders: List<Order>): List<Order> {
    return orders
        .filter { it.stage.isWashingWarehouseEntry }
        .sortedBy { if (it.stage == WashStage.FACTORY_RECEIVED) 0 else 1 }
}

internal fun activeWashingOrders(orders: List<Order>): List<Order> {
    return orders.filter { it.stage.isInActiveWashing }
}

internal fun workshopCarpetsCount(orders: List<Order>): Int {
    return orders.asSequence()
        .filter { it.stage.isInWashingMenu }
        .sumOf { it.carpets.size }
}

private fun effectiveOrderArea(order: Order): Double {
    return if (order.totalArea > 0.0) order.totalArea else order.carpets.sumOf { it.area }
}

/**
 * منوی شست‌وشو: سفارش‌های جمع‌آوری‌شده و تحویلی به کارگاه (انبار ورودی) و سفارش‌های در حال شست‌وشو.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WashingMenuScreen(
    orders: List<Order>,
    onAdvanceStage: (Order, WashStage) -> Unit,
    isSyncing: Boolean = false,
    lastSyncedTimeLabel: String = "",
    onRefresh: () -> Unit = {}
) {
    val context = LocalContext.current
    var segment by remember { mutableStateOf(WashSegment.WAREHOUSE) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedOrderIds by remember { mutableStateOf(setOf<String>()) }
    val checkedCarpetKeysByOrder = remember { mutableStateMapOf<String, Set<String>>() }
    var verifyingOrderId by remember { mutableStateOf<String?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }
    var qrScanFeedback by remember { mutableStateOf<QrScanFeedback?>(null) }

    val warehouse = remember(orders) { warehouseOrders(orders) }
    val washing = remember(orders) { activeWashingOrders(orders) }
    val totalWorkshopCarpets = remember(orders) { workshopCarpetsCount(orders) }
    val verifyingOrder = remember(orders, verifyingOrderId) {
        orders.firstOrNull { it.id == verifyingOrderId }
    }

    fun requestStageTransition(order: Order, targetStage: WashStage) {
        if (targetStage == WashStage.WASHING &&
            order.stage.isWashingWarehouseEntry &&
            order.carpets.isNotEmpty()
        ) {
            verifyingOrderId = order.id
        } else {
            onAdvanceStage(order, targetStage)
        }
    }

    val q = FarsiUtils.toEnglishDigits(searchQuery.trim().lowercase())
    fun matches(o: Order) = q.isBlank() ||
        o.customerName.lowercase().contains(q) ||
        o.trackingCode.lowercase().contains(q) ||
        o.rackCode.orEmpty().lowercase().contains(q) ||
        FarsiUtils.toEnglishDigits(o.customerPhone).contains(q) ||
        o.carpets.indices.any { idx ->
            effectiveCarpetTag(o, o.carpets[idx], idx).lowercase().contains(q)
        }

    val list = (if (segment == WashSegment.WAREHOUSE) warehouse else washing).filter { matches(it) }

    PullToRefreshBox(
        isRefreshing = isSyncing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ManagerStatChip("در انبار", FarsiUtils.toFarsiDigits(warehouse.size.toString()), CleanGreenAccent, Modifier.weight(1f))
                    ManagerStatChip("سالن شست‌وشو", FarsiUtils.toFarsiDigits(washing.size.toString()), CleanGreenPrimary, Modifier.weight(1f))
                    ManagerStatChip(
                        "تعداد فرش کارگاه",
                        FarsiUtils.toFarsiDigits(totalWorkshopCarpets.toString()),
                        CleanOrangeAccent,
                        Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("جستجو: مشتری، کد سفارش، تگ یا قفسه...", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "پاک کردن جستجو")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        onClick = {
                            qrScanFeedback = null
                            showQrScanner = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = CleanOrangeAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.2.dp, CleanOrangeAccent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("washing_qr_scanner_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = "اسکن QR تگ فرش",
                                tint = CleanOrangeAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CleanGreenPrimaryLight.copy(alpha = 0.45f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, CleanGreenPrimary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        WashSegmentButton("انبار (ورودی کارگاه)", warehouse.size, segment == WashSegment.WAREHOUSE, Modifier.weight(1f)) {
                            segment = WashSegment.WAREHOUSE
                        }
                        WashSegmentButton("سالن شست‌وشو", washing.size, segment == WashSegment.WASHING, Modifier.weight(1f)) {
                            segment = WashSegment.WASHING
                        }
                    }
                }
            }

            if (list.isEmpty()) {
                item {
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
                            Icon(Icons.Default.LocalLaundryService, contentDescription = null, tint = CleanGreenPrimary, modifier = Modifier.size(36.dp))
                            Text(
                                if (q.isNotBlank()) "هیچ سفارشی با این عبارت یافت نشد."
                                else if (segment == WashSegment.WAREHOUSE) "سفارشی در انبار نیست" else "سفارشی در سالن شست‌وشو نیست",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "سفارش‌هایی که راننده از مشتری دریافت و به کارگاه تحویل می‌دهد، به‌صورت خودکار اینجا نمایش داده می‌شوند.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (lastSyncedTimeLabel.isNotBlank()) {
                                Text(
                                    text = "آخرین همگام‌سازی با پنل: $lastSyncedTimeLabel",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GlassSecondaryButton(
                                onClick = onRefresh,
                                enabled = !isSyncing,
                                warmAccent = true,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .testTag("washing_empty_refresh_button")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isSyncing) "در حال همگام‌سازی..." else "همگام‌سازی با پنل",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                items(list, key = { it.id }) { order ->
                    val isExpanded = expandedOrderIds.contains(order.id)
                    WashingOrderCard(
                        order = order,
                        isExpanded = isExpanded,
                        isSyncing = isSyncing,
                        checkedKeys = checkedCarpetKeysByOrder[order.id].orEmpty(),
                        onToggleExpand = {
                            expandedOrderIds = if (isExpanded) {
                                expandedOrderIds - order.id
                            } else {
                                expandedOrderIds + order.id
                            }
                        },
                        onCall = { NavigationUtils.makePhoneCall(context, order.customerPhone) },
                        onSelectStage = { targetStage -> requestStageTransition(order, targetStage) }
                    )
                }
            }
        }
    }

    if (verifyingOrder != null) {
        val checkedKeys = checkedCarpetKeysByOrder[verifyingOrder.id].orEmpty()
        WashingCarpetVerificationDialog(
            order = verifyingOrder,
            checkedKeys = checkedKeys,
            isSyncing = isSyncing,
            onToggleCarpet = { key ->
                val current = checkedCarpetKeysByOrder[verifyingOrder.id].orEmpty()
                checkedCarpetKeysByOrder[verifyingOrder.id] =
                    if (current.contains(key)) current - key else current + key
            },
            onSelectAll = {
                checkedCarpetKeysByOrder[verifyingOrder.id] = verifyingOrder.carpets.indices
                    .map { idx -> carpetVerificationKey(verifyingOrder, verifyingOrder.carpets[idx], idx) }
                    .toSet()
            },
            onClearAll = {
                checkedCarpetKeysByOrder.remove(verifyingOrder.id)
            },
            onOpenQrScanner = {
                qrScanFeedback = null
                showQrScanner = true
            },
            onConfirmEnterWashingHall = {
                val targetOrder = verifyingOrder
                verifyingOrderId = null
                checkedCarpetKeysByOrder.remove(targetOrder.id)
                onAdvanceStage(targetOrder, WashStage.WASHING)
            },
            onDismiss = { verifyingOrderId = null }
        )
    }

    if (showQrScanner) {
        QrCodeScannerDialog(
            title = if (verifyingOrder != null) {
                "اسکن تگ سفارش ${verifyingOrder.trackingCode}"
            } else {
                "اسکن QR تگ فرش"
            },
            subtitle = if (verifyingOrder != null) {
                "بارکد یا QR تگ هر فرش را اسکن کنید تا به‌صورت خودکار تیک بخورد."
            } else {
                "تگ روی فرش را اسکن کنید تا سفارش و قلم مربوطه پیدا و تیک بخورد."
            },
            feedback = qrScanFeedback,
            onQrScanned = { rawCode ->
                val activeOrder = verifyingOrder
                if (activeOrder != null) {
                    val localIdx = activeOrder.carpets.indices.firstOrNull { idx ->
                        matchesScannedQrToCarpet(rawCode, activeOrder, activeOrder.carpets[idx], idx)
                    }
                    if (localIdx != null) {
                        val carpet = activeOrder.carpets[localIdx]
                        val key = carpetVerificationKey(activeOrder, carpet, localIdx)
                        val updated = checkedCarpetKeysByOrder[activeOrder.id].orEmpty() + key
                        checkedCarpetKeysByOrder[activeOrder.id] = updated
                        val tag = effectiveCarpetTag(activeOrder, carpet, localIdx)
                        val total = activeOrder.carpets.size
                        val checkedCount = activeOrder.carpets.indices.count { idx ->
                            updated.contains(carpetVerificationKey(activeOrder, activeOrder.carpets[idx], idx))
                        }
                        qrScanFeedback = QrScanFeedback(
                            message = "✓ تگ $tag تیک خورد (${FarsiUtils.toFarsiDigits(checkedCount.toString())} از ${FarsiUtils.toFarsiDigits(total.toString())})",
                            isSuccess = true
                        )
                        if (checkedCount == total) {
                            showQrScanner = false
                            Toast.makeText(
                                context,
                                "تمامی اقلام سفارش ${activeOrder.trackingCode} تیک خوردند؛ آماده تأیید ورود به سالن شست‌وشو",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        val otherMatch = findCarpetMatchAcrossWarehouse(rawCode, orders)
                        if (otherMatch != null) {
                            val (otherOrd, otherIdx) = otherMatch
                            val otherCarpet = otherOrd.carpets[otherIdx]
                            val otherKey = carpetVerificationKey(otherOrd, otherCarpet, otherIdx)
                            checkedCarpetKeysByOrder[otherOrd.id] = checkedCarpetKeysByOrder[otherOrd.id].orEmpty() + otherKey
                            val otherTag = effectiveCarpetTag(otherOrd, otherCarpet, otherIdx)
                            segment = WashSegment.WAREHOUSE
                            verifyingOrderId = otherOrd.id
                            qrScanFeedback = QrScanFeedback(
                                message = "تگ $otherTag مربوط به سفارش ${otherOrd.trackingCode} بود و تیک خورد.",
                                isSuccess = true
                            )
                        } else {
                            val activeWashingMatch = findCarpetMatchAcrossWashingMenu(rawCode, orders)
                            if (activeWashingMatch != null) {
                                val (washOrd, washIdx) = activeWashingMatch
                                val washTag = effectiveCarpetTag(washOrd, washOrd.carpets[washIdx], washIdx)
                                qrScanFeedback = QrScanFeedback(
                                    message = "تگ $washTag (سفارش ${washOrd.trackingCode}) هم‌اکنون در سالن شست‌وشو است.",
                                    isSuccess = true
                                )
                            } else {
                                qrScanFeedback = QrScanFeedback(
                                    message = "تگ «$rawCode» با اقلام این سفارش منطبق نیست.",
                                    isSuccess = false
                                )
                            }
                        }
                    }
                } else {
                    val warehouseMatch = findCarpetMatchAcrossWarehouse(rawCode, orders)
                    if (warehouseMatch != null) {
                        val (matchedOrd, idx) = warehouseMatch
                        val carpet = matchedOrd.carpets[idx]
                        val key = carpetVerificationKey(matchedOrd, carpet, idx)
                        val updated = checkedCarpetKeysByOrder[matchedOrd.id].orEmpty() + key
                        checkedCarpetKeysByOrder[matchedOrd.id] = updated
                        val tag = effectiveCarpetTag(matchedOrd, carpet, idx)
                        segment = WashSegment.WAREHOUSE
                        verifyingOrderId = matchedOrd.id
                        val total = matchedOrd.carpets.size
                        val checkedCount = matchedOrd.carpets.indices.count { i ->
                            updated.contains(carpetVerificationKey(matchedOrd, matchedOrd.carpets[i], i))
                        }
                        qrScanFeedback = QrScanFeedback(
                            message = "✓ تگ $tag از سفارش ${matchedOrd.trackingCode} تیک خورد (${FarsiUtils.toFarsiDigits(checkedCount.toString())} از ${FarsiUtils.toFarsiDigits(total.toString())})",
                            isSuccess = true
                        )
                        if (checkedCount == total) {
                            showQrScanner = false
                            Toast.makeText(
                                context,
                                "تمامی اقلام سفارش ${matchedOrd.trackingCode} تیک خوردند؛ آماده تأیید ورود به سالن شست‌وشو",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        val washingMatch = findCarpetMatchAcrossWashingMenu(rawCode, orders)
                        if (washingMatch != null) {
                            val (washOrd, washIdx) = washingMatch
                            val washTag = effectiveCarpetTag(washOrd, washOrd.carpets[washIdx], washIdx)
                            qrScanFeedback = QrScanFeedback(
                                message = "تگ $washTag (سفارش ${washOrd.trackingCode}) هم‌اکنون در سالن شست‌وشو است.",
                                isSuccess = true
                            )
                        } else {
                            qrScanFeedback = QrScanFeedback(
                                message = "فرشی با کد تگ «$rawCode» در انبار کارگاه یافت نشد.",
                                isSuccess = false
                            )
                        }
                    }
                }
            },
            onDismiss = { showQrScanner = false }
        )
    }
}

@Composable
private fun WashingOrderCard(
    order: Order,
    isExpanded: Boolean,
    isSyncing: Boolean,
    checkedKeys: Set<String>,
    onToggleExpand: () -> Unit,
    onCall: () -> Unit,
    onSelectStage: (WashStage) -> Unit
) {
    val next = nextWashStage(order.stage)
    var showStagePicker by remember { mutableStateOf(false) }
    val isCollectedPendingArrival = order.stage == WashStage.COLLECTED
    val stageBg = if (isCollectedPendingArrival) CleanWarningBg else CleanGreenPrimaryLight
    val stageFg = if (isCollectedPendingArrival) CleanWarningText else CleanGreenPrimaryDark
    val area = effectiveOrderArea(order)
    val areaLabel = "${FarsiUtils.toFarsiDigits(String.format(java.util.Locale.US, "%.1f", area))} مترمربع"
    val (timeTitle, timeSubtitle) = formatOrderShortTime(order)

    val washingSteps = listOf("انبار کارگاه", "سالن شست‌وشو", "ارسال برای تحویل")
    val (activeWashStep, allWashDone, washSummary) = when {
        order.stage.isWashingWarehouseEntry -> Triple(
            0,
            false,
            if (order.stage == WashStage.COLLECTED) {
                "مرحله فعلی: جمع‌آوری شده؛ آماده تحویل به انبار کارگاه"
            } else {
                "مرحله فعلی: در انبار کارگاه؛ آماده انتقال به سالن شست‌وشو"
            }
        )
        order.stage.isInActiveWashing -> Triple(
            1,
            false,
            "مرحله فعلی: ${order.stage.persianLabel}؛ آماده ارسال برای تحویل"
        )
        else -> Triple(2, true, "مرحله فعلی: آماده ارسال برای تحویل به مشتری")
    }

    val rackItems = order.carpets.filter { it.rackLocation.isNotBlank() }
    val rackSummaryTitle = if (!order.rackCode.isNullOrBlank()) {
        "قفسه ${order.rackCode}"
    } else {
        timeTitle
    }
    val rackSummarySubtitle = if (!order.rackCode.isNullOrBlank()) {
        timeTitle
    } else {
        timeSubtitle
    }

    val summarySubtitle = buildString {
        append(FarsiUtils.toFarsiDigits(order.customerPhone.ifBlank { order.trackingCode }))
        append(" • ")
        append("${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته")
        if (!order.rackCode.isNullOrBlank()) {
            append(" • قفسه ${FarsiUtils.toFarsiDigits(order.rackCode)}")
        }
    }

    UnifiedExpandableOrderCard(
        customerName = order.customerName.ifBlank { "مشتری بدون نام" },
        subtitle = summarySubtitle,
        badgeText = washStageDisplayLabel(order.stage),
        isExpanded = isExpanded,
        onToggleExpand = onToggleExpand,
        badgeBackgroundColor = stageBg,
        badgeContentColor = stageFg,
        modifier = Modifier.testTag("washing_order_card_${order.id}"),
        headerModifier = Modifier.testTag("washing_order_header_${order.id}")
    ) {
            // 1. هدر کارت: بج کد سفارش + دراپ‌داون تغییر مرحله کارگاه
            UnifiedCardHeaderRow(
                primaryBadgeText = "سفارش ${order.trackingCode}"
            ) {
                Box {
                    UnifiedStatusPill(
                        text = washStageDisplayLabel(order.stage),
                        backgroundColor = stageBg,
                        contentColor = stageFg,
                        trailingIcon = Icons.Default.ArrowDropDown,
                        modifier = Modifier.clickable(enabled = !isSyncing) { showStagePicker = true }
                    )
                    DropdownMenu(
                        expanded = showStagePicker,
                        onDismissRequest = { showStagePicker = false },
                        containerColor = DarkSurfaceElevated
                    ) {
                        washingCardStageOptions.forEach { option ->
                            val isSelected = (option.stage == WashStage.WASHING && order.stage.isInActiveWashing) ||
                                (option.stage == order.stage)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = if (isSelected) CleanOrangeAccent else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    showStagePicker = false
                                    if (!isSelected) {
                                        onSelectStage(option.stage)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // 2. نام مشتری + دکمه تماس یک‌ضرب
            UnifiedIdentityPhoneRow(
                name = order.customerName.ifBlank { "مشتری بدون نام" },
                phone = order.customerPhone,
                subtitle = order.driverName?.takeIf { it.isNotBlank() }?.let { "سفیر جمع‌آوری: $it" },
                onCall = onCall
            )

            // 3. استپر مراحل کارگاه (انبار -> سالن شست‌وشو -> ارسال برای تحویل)
            UnifiedStageStepperBox(
                steps = washingSteps,
                activeIndex = activeWashStep,
                allCompleted = allWashDone,
                currentStageSummary = washSummary
            )

            // 4. ردیف مشخصات فرش‌ها و قفسه/زمان
            UnifiedTelemetryPairRow(
                startIcon = Icons.Default.LocalLaundryService,
                startTitle = "${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته فرش",
                startSubtitle = areaLabel,
                endIcon = if (!order.rackCode.isNullOrBlank()) Icons.Default.Inventory2 else Icons.Default.Schedule,
                endTitle = rackSummaryTitle,
                endSubtitle = rackSummarySubtitle
            )

            // 5. باکس هایلایت جزئیات قفسه، تگ اقلام و یادداشت شست‌وشو
            val showTagBox = order.stage.isWashingWarehouseEntry && order.carpets.isNotEmpty()
            val verifiedCount = if (showTagBox) {
                order.carpets.indices.count { idx ->
                    checkedKeys.contains(carpetVerificationKey(order, order.carpets[idx], idx))
                }
            } else {
                0
            }
            if (rackItems.isNotEmpty() || order.notes.isNotBlank() || !order.rackCode.isNullOrBlank() || showTagBox) {
                UnifiedHighlightBox {
                    if (!order.rackCode.isNullOrBlank()) {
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
                                    imageVector = Icons.Default.Warehouse,
                                    contentDescription = null,
                                    tint = CleanOrangeAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "کد قفسه کارگاه:",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            UnifiedStatusPill(
                                text = "قفسه ${order.rackCode}",
                                backgroundColor = CleanWarningBg,
                                contentColor = CleanWarningText
                            )
                        }
                    }

                    if (showTagBox) {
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
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = null,
                                    tint = if (verifiedCount == order.carpets.size) CleanGreenPrimary else CleanOrangeAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (verifiedCount > 0) {
                                        "تطبیق تگ فرش‌ها: ${FarsiUtils.toFarsiDigits(verifiedCount.toString())} از ${FarsiUtils.toFarsiDigits(order.carpets.size.toString())}"
                                    } else {
                                        "تگ اقلام (${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته):"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (verifiedCount == order.carpets.size) CleanGreenPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Text(
                            text = order.carpets.mapIndexed { idx, carpet ->
                                val tag = effectiveCarpetTag(order, carpet, idx)
                                val isTicked = checkedKeys.contains(carpetVerificationKey(order, carpet, idx))
                                if (isTicked) "✓ $tag" else tag
                            }.joinToString(" • "),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (rackItems.isNotEmpty()) {
                        Text(
                            text = rackItems.joinToString(" • ") {
                                "${it.carpetType.ifBlank { "فرش" }}: ${it.rackLocation}"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (order.notes.isNotBlank()) {
                        Text(
                            text = "توضیحات شست‌وشو: ${order.notes}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 6. نوار اکشن پایین کارت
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

                if (next != null) {
                    val requiresVerification = next == WashStage.WASHING &&
                        order.stage.isWashingWarehouseEntry &&
                        order.carpets.isNotEmpty()
                    val actionLabel = when {
                        requiresVerification -> "تطبیق اقلام و سالن شست‌وشو"
                        next == WashStage.WASHING -> "سالن شست‌وشو"
                        next == WashStage.READY_FOR_DELIVERY -> "ارسال برای تحویل"
                        else -> next.persianLabel
                    }
                    GlassOrangeButton(
                        onClick = { onSelectStage(next) },
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("washing_advance_${order.id}")
                    ) {
                        Icon(
                            imageVector = if (requiresVerification) Icons.Default.FactCheck else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = actionLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
    }
}

@Composable
private fun WashSegmentButton(label: String, count: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) PurpleSolidPrimary else Color.Transparent,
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
                label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(5.dp))
            Surface(shape = RoundedCornerShape(10.dp), color = if (selected) Color.White.copy(alpha = 0.25f) else CleanGreenPrimary.copy(alpha = 0.16f)) {
                Text(
                    FarsiUtils.toFarsiDigits(count.toString()),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}

