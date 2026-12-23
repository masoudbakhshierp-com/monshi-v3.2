package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Driver
import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.Order
import com.example.data.model.SettlementStatus
import com.example.data.model.WashStage
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassOrangeButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.UnifiedCardHeaderRow
import com.example.ui.components.UnifiedExpandableOrderCard
import com.example.ui.components.UnifiedHighlightBox
import com.example.ui.components.UnifiedIdentityPhoneRow
import com.example.ui.components.UnifiedSquareActionButton
import com.example.ui.components.UnifiedStageStepperBox
import com.example.ui.components.UnifiedStatusPill
import com.example.ui.components.UnifiedTelemetryPairRow
import com.example.ui.theme.CleanGreenAccent
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanGreenPrimaryDark
import com.example.ui.theme.CleanGreenPrimaryLight
import com.example.ui.theme.CleanOrangeAccent
import com.example.ui.theme.CleanRedContainer
import com.example.ui.theme.CleanRedError
import com.example.ui.theme.CleanWarningBg
import com.example.ui.theme.CleanWarningText
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.GlassCardBorderColor
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.PurpleSolidPrimary
import com.example.utils.FarsiUtils
import com.example.utils.FinancialSettlementUtils
import com.example.utils.NavigationUtils
import com.example.utils.PricingUtils

private enum class SettlementMainSubTab(
    val label: String,
    val tag: String,
    val icon: ImageVector
) {
    ACTIVE("درخواست‌ها", "settlement_tab_active", Icons.Default.HourglassTop),
    UNSETTLED("منتظر تسویه", "settlement_tab_unsettled", Icons.Default.Payments),
    ARCHIVE("بایگانی", "settlement_tab_archive", Icons.Default.Inventory2)
}

private enum class ActiveSettlementFilter(val label: String) {
    ALL("همه جاری"),
    PENDING("منتظر بررسی"),
    REJECTED("ردشده")
}

private enum class SettlementCardActionType {
    APPROVE,
    REFER_TO_MANAGER
}

private data class PendingSettlementAction(
    val settlement: DriverOfficeSettlement,
    val type: SettlementCardActionType
)

private fun orderInvoiceTotal(order: Order): Long {
    val raw = if (order.finalPayable > 0L) {
        order.finalPayable
    } else {
        (order.totalAmount + order.taxAmount - order.discountAmount).coerceAtLeast(0L)
    }
    return PricingUtils.roundDownToThousand(raw)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DriverSettlementScreen(
    settlements: List<DriverOfficeSettlement>,
    orders: List<Order>,
    drivers: List<Driver> = emptyList(),
    referredSettlementIds: Set<String> = emptySet(),
    panelUrl: String = "",
    workshopPanelBaseUrl: String = "",
    isSyncing: Boolean = false,
    onRefresh: () -> Unit = {},
    onApproveSettlement: (DriverOfficeSettlement) -> Unit = {},
    onReferToManager: (DriverOfficeSettlement) -> Unit = {}
) {
    val context = LocalContext.current
    var subTab by remember { mutableStateOf(SettlementMainSubTab.ACTIVE) }
    var activeFilter by remember { mutableStateOf(ActiveSettlementFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedUnsettledOrderIds by remember { mutableStateOf(setOf<String>()) }
    var pendingAction by remember { mutableStateOf<PendingSettlementAction?>(null) }

    val unsettledOrders = remember(orders) {
        orders.filter { (it.stage == WashStage.DELIVERED || it.stage == WashStage.OFFICE_SETTLED) && !it.officeSettled }
    }
    val activeSettlements = remember(settlements, referredSettlementIds) {
        settlements.filter { it.status != SettlementStatus.APPROVED && it.id !in referredSettlementIds }
    }
    val archivedSettlements = remember(settlements, referredSettlementIds) {
        settlements.filter { it.status == SettlementStatus.APPROVED || it.id in referredSettlementIds }
    }
    val pendingApprovalList = remember(activeSettlements) {
        activeSettlements.filter { it.status == SettlementStatus.PENDING_APPROVAL }
    }
    val rejectedList = remember(activeSettlements) {
        activeSettlements.filter { it.status == SettlementStatus.REJECTED }
    }
    val approvedTotal = remember(archivedSettlements) {
        archivedSettlements.sumOf { PricingUtils.roundDownToThousand(it.totalAmount) }
    }
    val pendingTotal = remember(pendingApprovalList) {
        pendingApprovalList.sumOf { PricingUtils.roundDownToThousand(it.totalAmount) }
    }
    val unsettledCollectibleTotal = remember(unsettledOrders) {
        unsettledOrders.sumOf { FinancialSettlementUtils.collectibleAmount(it) }
    }

    fun resolveDriverPhone(settlement: DriverOfficeSettlement): String {
        val byId = settlement.driverId.takeIf { it.isNotBlank() }?.let { id ->
            drivers.firstOrNull { it.id == id }?.phone
        }
        if (!byId.isNullOrBlank()) return byId
        return drivers.firstOrNull {
            it.name.trim().equals(settlement.driverName.trim(), ignoreCase = true)
        }?.phone.orEmpty()
    }

    fun matchesSettlementSearch(s: DriverOfficeSettlement, query: String): Boolean {
        val q = FarsiUtils.toEnglishDigits(query.trim().lowercase())
        if (q.isBlank()) return true
        val linkedOrders = FinancialSettlementUtils.matchSettlementOrders(s, orders)
        return s.id.lowercase().contains(q) ||
            s.driverName.lowercase().contains(q) ||
            FarsiUtils.toEnglishDigits(s.date.lowercase()).contains(q) ||
            s.orderIds.any { it.lowercase().contains(q) } ||
            linkedOrders.any { ord ->
                ord.trackingCode.lowercase().contains(q) ||
                    ord.customerName.lowercase().contains(q) ||
                    FarsiUtils.toEnglishDigits(ord.customerPhone).contains(q)
            }
    }

    val filteredActiveSettlements = remember(activeSettlements, orders, activeFilter, searchQuery) {
        activeSettlements.filter { s ->
            val matchStatus = when (activeFilter) {
                ActiveSettlementFilter.ALL -> true
                ActiveSettlementFilter.PENDING -> s.status == SettlementStatus.PENDING_APPROVAL
                ActiveSettlementFilter.REJECTED -> s.status == SettlementStatus.REJECTED
            }
            matchStatus && matchesSettlementSearch(s, searchQuery)
        }
    }

    val filteredArchivedSettlements = remember(archivedSettlements, orders, searchQuery) {
        archivedSettlements.filter { s -> matchesSettlementSearch(s, searchQuery) }
    }

    val filteredUnsettledOrders = remember(unsettledOrders, searchQuery) {
        val q = FarsiUtils.toEnglishDigits(searchQuery.trim().lowercase())
        if (q.isBlank()) {
            unsettledOrders
        } else {
            unsettledOrders.filter { ord ->
                ord.trackingCode.lowercase().contains(q) ||
                    ord.customerName.lowercase().contains(q) ||
                    FarsiUtils.toEnglishDigits(ord.customerPhone).contains(q) ||
                    (ord.driverName?.lowercase()?.contains(q) == true)
            }
        }
    }

    fun openOrderInvoice(ord: Order) {
        val url = NavigationUtils.buildCustomerInvoiceUrl(ord, workshopPanelBaseUrl, panelUrl)
        NavigationUtils.openUrl(
            context = context,
            url = url,
            emptyMessage = "آدرس پنل وب در تنظیمات ثبت نشده است؛ لینک فاکتور در دسترس نیست."
        )
    }

    fun copyOrderInvoice(ord: Order) {
        val url = NavigationUtils.buildCustomerInvoiceUrl(ord, workshopPanelBaseUrl, panelUrl)
        NavigationUtils.copyToClipboard(
            context = context,
            label = "لینک فاکتور ${ord.trackingCode}",
            text = url,
            toastMessage = "لینک فاکتور ${ord.trackingCode} کپی شد"
        )
    }

    fun openRawOrderCodeInvoice(rawCode: String) {
        fun clean(v: String) = v.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
        val target = clean(FarsiUtils.toEnglishDigits(rawCode.trim()))
        val found = orders.firstOrNull { clean(it.trackingCode) == target || clean(it.id) == target }
        if (found == null) {
            android.widget.Toast.makeText(
                context,
                "این فاکتور در لیست سفارش‌ها نیست؛ یک‌بار همگام‌سازی کنید.",
                android.widget.Toast.LENGTH_LONG
            ).show()
            return
        }
        openOrderInvoice(found)
    }

    pendingAction?.let { action ->
        val s = action.settlement
        val isApprove = action.type == SettlementCardActionType.APPROVE
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            containerColor = DarkSurfaceElevated,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = {
                Text(
                    text = if (isApprove) "تأیید و بایگانی سند تسویه" else "ارجاع به مدیر و بایگانی",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
            },
            text = {
                Text(
                    text = buildString {
                        append("آیا سند «${s.id}» به نام ${s.driverName} با مبلغ کل ")
                        append(FarsiUtils.formatPrice(PricingUtils.roundDownToThousand(s.totalAmount)))
                        if (isApprove) {
                            append(" تأیید نهایی و در پرونده مالی بایگانی شود؟ سفارش‌های مرتبط به وضعیت تسویه‌شده منتقل می‌شوند.")
                        } else {
                            append(" بدون هیچ ویرایش یا تأییدی، در اپ بایگانی و برای تأیید نهایی به پنل مدیر ارجاع داده شود؟")
                        }
                    },
                    fontSize = 12.5.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                GlassOrangeButton(
                    onClick = {
                        pendingAction = null
                        if (isApprove) {
                            onApproveSettlement(s)
                        } else {
                            onReferToManager(s)
                        }
                    },
                    modifier = Modifier.testTag("confirm_settlement_action_button")
                ) {
                    Icon(
                        imageVector = if (isApprove) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isApprove) "تایید و بایگانی" else "ارجاع به مدیر",
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            },
            dismissButton = {
                GlassSecondaryButton(onClick = { pendingAction = null }) {
                    Text("انصراف", fontWeight = FontWeight.Bold)
                }
            },
            modifier = Modifier.testTag("confirm_settlement_action_dialog")
        )
    }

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
            // 1. ردیف KPIهای مالی (مبلغ + تعداد در یک نگاه)
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettlementKpiCard(
                        title = "در انتظار بررسی",
                        amount = FarsiUtils.formatPriceShort(pendingTotal),
                        countLabel = "${FarsiUtils.toFarsiDigits(pendingApprovalList.size.toString())} سند",
                        accent = CleanOrangeAccent,
                        onClick = {
                            subTab = SettlementMainSubTab.ACTIVE
                            activeFilter = ActiveSettlementFilter.PENDING
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SettlementKpiCard(
                        title = "معوق تحویلی",
                        amount = FarsiUtils.formatPriceShort(unsettledCollectibleTotal),
                        countLabel = "${FarsiUtils.toFarsiDigits(unsettledOrders.size.toString())} سفارش",
                        accent = CleanGreenAccent,
                        onClick = { subTab = SettlementMainSubTab.UNSETTLED },
                        modifier = Modifier.weight(1f)
                    )
                    SettlementKpiCard(
                        title = "بایگانی و ارجاع",
                        amount = FarsiUtils.formatPriceShort(approvedTotal),
                        countLabel = "${FarsiUtils.toFarsiDigits(archivedSettlements.size.toString())} سند",
                        accent = CleanGreenPrimary,
                        onClick = { subTab = SettlementMainSubTab.ARCHIVE },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2. تب‌سوئیچر سه‌گانه با آیکون و شمارنده زنده
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, GlassCardBorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SettlementMainSubTab.entries.forEach { tab ->
                            val selected = subTab == tab
                            val count = when (tab) {
                                SettlementMainSubTab.ACTIVE -> activeSettlements.size
                                SettlementMainSubTab.UNSETTLED -> unsettledOrders.size
                                SettlementMainSubTab.ARCHIVE -> archivedSettlements.size
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) PurpleSolidPrimary else Color.Transparent,
                                contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { subTab = tab }
                                    .testTag(tab.tag)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${tab.label} (${FarsiUtils.toFarsiDigits(count.toString())})",
                                        fontSize = 10.5.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. جستجو در همه تب‌ها + دکمه بروزرسانی سریع
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("جستجو: سفیر، مشتری، کد سند یا فاکتور...", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "پاک کردن جستجو")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settlement_search_input")
                    )

                    UnifiedSquareActionButton(
                        icon = Icons.Default.Sync,
                        contentDescription = "همگام‌سازی لیست تسویه",
                        onClick = onRefresh,
                        enabled = !isSyncing,
                        tint = CleanGreenPrimary,
                        modifier = Modifier.size(54.dp)
                    )
                }
            }

            when (subTab) {
                SettlementMainSubTab.ACTIVE -> {
                    if (rejectedList.isNotEmpty()) {
                        item {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ActiveSettlementFilter.entries.forEach { f ->
                                    val selected = activeFilter == f
                                    val filterCount = when (f) {
                                        ActiveSettlementFilter.ALL -> activeSettlements.size
                                        ActiveSettlementFilter.PENDING -> pendingApprovalList.size
                                        ActiveSettlementFilter.REJECTED -> rejectedList.size
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = { activeFilter = f },
                                        label = {
                                            Text(
                                                text = "${f.label} (${FarsiUtils.toFarsiDigits(filterCount.toString())})",
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PurpleSolidPrimary,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (filteredActiveSettlements.isEmpty()) {
                        item {
                            val hasQueryOrFilter = searchQuery.isNotBlank() || activeFilter != ActiveSettlementFilter.ALL
                            EmptySettlementPlaceholder(
                                message = when {
                                    hasQueryOrFilter -> "سند تسویه‌ای با این فیلتر یا جستجو یافت نشد"
                                    archivedSettlements.isNotEmpty() -> "درخواست تسویه جاری در انتظار بررسی نیست"
                                    else -> "هنوز سند تسویه‌ای از سوی سفیران ارسال نشده است"
                                },
                                actionLabel = when {
                                    hasQueryOrFilter -> "پاک کردن فیلترها"
                                    archivedSettlements.isNotEmpty() -> "مشاهده بایگانی (${FarsiUtils.toFarsiDigits(archivedSettlements.size.toString())})"
                                    else -> null
                                },
                                actionIcon = if (hasQueryOrFilter) Icons.Default.Clear else Icons.Default.Inventory2,
                                onAction = when {
                                    hasQueryOrFilter -> {
                                        {
                                            searchQuery = ""
                                            activeFilter = ActiveSettlementFilter.ALL
                                        }
                                    }
                                    archivedSettlements.isNotEmpty() -> {
                                        { subTab = SettlementMainSubTab.ARCHIVE }
                                    }
                                    else -> null
                                }
                            )
                        }
                    } else {
                        items(filteredActiveSettlements, key = { it.id }) { settle ->
                            SettlementCard(
                                settlement = settle,
                                orders = orders,
                                driverPhone = resolveDriverPhone(settle),
                                isArchived = false,
                                onCallDriver = {
                                    val phone = resolveDriverPhone(settle)
                                    if (phone.isNotBlank()) {
                                        NavigationUtils.makePhoneCall(context, phone)
                                    }
                                },
                                onApprove = {
                                    pendingAction = PendingSettlementAction(settle, SettlementCardActionType.APPROVE)
                                },
                                onReferToManager = {
                                    pendingAction = PendingSettlementAction(settle, SettlementCardActionType.REFER_TO_MANAGER)
                                },
                                onOpenInvoice = ::openOrderInvoice,
                                onCopyInvoice = ::copyOrderInvoice,
                                onOpenRawCodeInvoice = ::openRawOrderCodeInvoice
                            )
                        }
                    }
                }

                SettlementMainSubTab.UNSETTLED -> {
                    if (unsettledOrders.isNotEmpty()) {
                        item {
                            UnifiedHighlightBox(warmAccent = true) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "مطالبات تحویل‌شده منتظر تسویه سفیر",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${FarsiUtils.toFarsiDigits(unsettledOrders.size.toString())} سفارش تحویل‌شده هنوز با صندوق تسویه نشده است",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = FarsiUtils.formatPrice(unsettledCollectibleTotal),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = CleanOrangeAccent
                                    )
                                }
                            }
                        }
                    }

                    if (filteredUnsettledOrders.isEmpty()) {
                        item {
                            EmptySettlementPlaceholder(
                                message = if (searchQuery.isNotBlank()) {
                                    "سفارش معوقی با این جستجو یافت نشد"
                                } else {
                                    "تمامی سفارشات تحویل‌شده با صندوق تسویه شده‌اند"
                                },
                                icon = Icons.Default.CheckCircle,
                                actionLabel = if (searchQuery.isNotBlank()) "پاک کردن جستجو" else null,
                                actionIcon = Icons.Default.Clear,
                                onAction = if (searchQuery.isNotBlank()) {
                                    { searchQuery = "" }
                                } else null
                            )
                        }
                    } else {
                        items(filteredUnsettledOrders, key = { it.id }) { ord ->
                            val isExpanded = expandedUnsettledOrderIds.contains(ord.id)
                            UnsettledOrderCard(
                                order = ord,
                                isExpanded = isExpanded,
                                onToggleExpand = {
                                    expandedUnsettledOrderIds = if (isExpanded) {
                                        expandedUnsettledOrderIds - ord.id
                                    } else {
                                        expandedUnsettledOrderIds + ord.id
                                    }
                                },
                                onCall = { NavigationUtils.makePhoneCall(context, ord.customerPhone) },
                                onOpenInvoice = { openOrderInvoice(ord) },
                                onCopyInvoice = { copyOrderInvoice(ord) }
                            )
                        }
                    }
                }

                SettlementMainSubTab.ARCHIVE -> {
                    if (filteredArchivedSettlements.isEmpty()) {
                        item {
                            EmptySettlementPlaceholder(
                                message = if (searchQuery.isBlank()) {
                                    "هنوز تسویه‌حساب تکمیل‌شده‌ای در بایگانی وجود ندارد"
                                } else {
                                    "موردی با این جستجو در بایگانی یافت نشد"
                                },
                                icon = Icons.Default.Inventory2,
                                actionLabel = if (searchQuery.isNotBlank()) "پاک کردن جستجو" else null,
                                actionIcon = Icons.Default.Clear,
                                onAction = if (searchQuery.isNotBlank()) {
                                    { searchQuery = "" }
                                } else null
                            )
                        }
                    } else {
                        items(filteredArchivedSettlements, key = { it.id }) { settle ->
                            SettlementCard(
                                settlement = settle,
                                orders = orders,
                                driverPhone = resolveDriverPhone(settle),
                                isArchived = true,
                                onCallDriver = {
                                    val phone = resolveDriverPhone(settle)
                                    if (phone.isNotBlank()) {
                                        NavigationUtils.makePhoneCall(context, phone)
                                    }
                                },
                                onApprove = {},
                                onReferToManager = {},
                                onOpenInvoice = ::openOrderInvoice,
                                onCopyInvoice = ::copyOrderInvoice,
                                onOpenRawCodeInvoice = ::openRawOrderCodeInvoice
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettlementKpiCard(
    title: String,
    amount: String,
    countLabel: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) Color(0xCC211442) else Color(0xECFFFFFF),
        border = BorderStroke(1.dp, accent.copy(alpha = if (isDark) 0.45f else 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = amount,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = countLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettlementCard(
    settlement: DriverOfficeSettlement,
    orders: List<Order>,
    driverPhone: String,
    isArchived: Boolean,
    onCallDriver: () -> Unit,
    onApprove: () -> Unit,
    onReferToManager: () -> Unit,
    onOpenInvoice: (Order) -> Unit,
    onCopyInvoice: (Order) -> Unit,
    onOpenRawCodeInvoice: (String) -> Unit
) {
    val isApprovedByPanel = settlement.status == SettlementStatus.APPROVED
    val isReferredAwaitingPanel = isArchived && !isApprovedByPanel

    val badgeBg = when {
        isApprovedByPanel -> CleanGreenPrimaryLight
        isReferredAwaitingPanel -> CleanGreenPrimaryLight
        settlement.status == SettlementStatus.REJECTED -> CleanRedContainer
        else -> CleanWarningBg
    }
    val badgeFg = when {
        isApprovedByPanel -> CleanGreenPrimaryDark
        isReferredAwaitingPanel -> CleanGreenPrimaryDark
        settlement.status == SettlementStatus.REJECTED -> CleanRedError
        else -> CleanWarningText
    }
    val badgeLabel = when {
        isApprovedByPanel -> "بایگانی • تأیید‌شده"
        isReferredAwaitingPanel -> "بایگانی • ارجاع‌شده به مدیر"
        else -> settlement.status.persianLabel
    }

    val matchedOrders = remember(settlement.orderIds, orders) {
        FinancialSettlementUtils.matchSettlementOrders(settlement, orders)
    }
    val unmatchedCodes = remember(settlement.orderIds, matchedOrders) {
        settlement.orderIds.filter { raw ->
            val trimmed = raw.trim()
            trimmed.isNotBlank() && matchedOrders.none { o ->
                o.id.equals(trimmed, ignoreCase = true) ||
                    o.trackingCode.equals(trimmed, ignoreCase = true)
            }
        }
    }
    val totalCarpetsInSettlement = remember(matchedOrders) {
        matchedOrders.sumOf { it.carpets.size }
    }
    val itemsCount = matchedOrders.size + unmatchedCodes.size
    var itemsExpanded by rememberSaveable(settlement.id) {
        mutableStateOf(false)
    }

    val settlementSteps = listOf("ثبت سند سفیر", "بررسی / ارجاع", "تأیید و بایگانی")
    val activeStep: Int
    val allCompleted: Boolean
    val errorStep: Boolean
    val summaryText: String
    when {
        isApprovedByPanel -> {
            activeStep = 2
            allCompleted = true
            errorStep = false
            summaryText = "مرحله فعلی: سند تسویه تأیید و در پرونده مالی بایگانی شد"
        }
        isReferredAwaitingPanel -> {
            activeStep = 2
            allCompleted = false
            errorStep = false
            summaryText = "مرحله فعلی: بدون ویرایش به مدیر ارجاع شد و منتظر تأیید در پنل مدیر است"
        }
        settlement.status == SettlementStatus.REJECTED -> {
            activeStep = 1
            allCompleted = false
            errorStep = true
            summaryText = "مرحله فعلی: سند تسویه رد شده است"
        }
        else -> {
            activeStep = 1
            allCompleted = false
            errorStep = false
            summaryText = "مرحله فعلی: آماده تأیید و بایگانی یا ارجاع به پنل مدیر"
        }
    }

    val onlineTotal = settlement.totalCardToCard + settlement.totalOnline

    GlassCard(
        shape = RoundedCornerShape(22.dp),
        highlighted = isArchived,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settlement_card_${settlement.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. ردیف هدر: کد سند + بج وضعیت
            UnifiedCardHeaderRow(
                primaryBadgeText = "سند ${settlement.id}"
            ) {
                UnifiedStatusPill(
                    text = badgeLabel,
                    backgroundColor = badgeBg,
                    contentColor = badgeFg
                )
            }

            // 2. نام سفیر + تماس مستقیم با سفیر یا تعداد فاکتور
            val carpetSuffix = if (matchedOrders.isNotEmpty()) {
                " • ${FarsiUtils.toFarsiDigits(totalCarpetsInSettlement.toString())} تخته فرش"
            } else {
                ""
            }
            UnifiedIdentityPhoneRow(
                name = settlement.driverName.ifBlank { "سفیر نامشخص" },
                phone = driverPhone,
                subtitle = "ثبت: ${FarsiUtils.toFarsiDigits(settlement.date)} • ${FarsiUtils.toFarsiDigits(settlement.ordersCount.toString())} فاکتور$carpetSuffix",
                avatarIcon = Icons.Default.LocalShipping,
                onCall = if (driverPhone.isNotBlank()) onCallDriver else null,
                trailingBadge = {
                    UnifiedStatusPill(
                        text = "${FarsiUtils.toFarsiDigits(settlement.ordersCount.toString())} فاکتور",
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            )

            // 3. باکس مالی برجسته: جمع کل بزرگ + تفکیک کانال‌های پرداخت
            UnifiedHighlightBox(warmAccent = settlement.status == SettlementStatus.PENDING_APPROVAL) {
                val totalTint = if (settlement.status == SettlementStatus.PENDING_APPROVAL) {
                    CleanOrangeAccent
                } else {
                    CleanGreenPrimary
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = totalTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "جمع کل سند تسویه",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = FarsiUtils.formatPrice(PricingUtils.roundDownToThousand(settlement.totalAmount)),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = totalTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BreakdownTile("نقدی", PricingUtils.roundDownToThousand(settlement.totalCash), Modifier.weight(1f))
                    BreakdownTile("پوز سیار", PricingUtils.roundDownToThousand(settlement.totalPos), Modifier.weight(1f))
                    BreakdownTile("کارت / آنلاین", PricingUtils.roundDownToThousand(onlineTotal), Modifier.weight(1f))
                }

                if (!settlement.notes.isNullOrBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    Text(
                        text = "یادداشت سفیر: ${settlement.notes}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 4. استپر مراحل تسویه حساب
            UnifiedStageStepperBox(
                steps = settlementSteps,
                activeIndex = activeStep,
                allCompleted = allCompleted,
                isError = errorStep,
                currentStageSummary = summaryText
            )

            // 5. بخش بازشونده ریز اقلام و فاکتورها
            if (itemsCount > 0) {
                Surface(
                    onClick = { itemsExpanded = !itemsExpanded },
                    shape = RoundedCornerShape(13.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "ریز فاکتورها (${FarsiUtils.toFarsiDigits(itemsCount.toString())} قلم)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (itemsExpanded) "بستن" else "مشاهده",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanGreenPrimary
                            )
                            Icon(
                                imageVector = if (itemsExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = CleanGreenPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = itemsExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        matchedOrders.forEach { ord ->
                            SettlementLineItemCard(
                                settlementId = settlement.id,
                                order = ord,
                                onOpenInvoice = { onOpenInvoice(ord) },
                                onCopyInvoice = { onCopyInvoice(ord) }
                            )
                        }
                        unmatchedCodes.forEach { code ->
                            UnmatchedSettlementCodeItem(
                                code = code,
                                onOpenInvoice = { onOpenRawCodeInvoice(code) }
                            )
                        }
                    }
                }
            }

            // 6. نوار اکشن پایین کارت (تایید و بایگانی + ارجاع به مدیر بدون تغییر در سرور)
            if (!isArchived) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassOrangeButton(
                        onClick = onApprove,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("approve_settlement_${settlement.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "تایید و بایگانی",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    GlassSecondaryButton(
                        onClick = onReferToManager,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("refer_settlement_${settlement.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ارجاع به مدیر",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isApprovedByPanel) Icons.Default.CheckCircle else Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            tint = if (isApprovedByPanel) CleanGreenPrimary else CleanOrangeAccent,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = if (isApprovedByPanel) {
                                settlement.approvedAt?.takeIf { it.isNotBlank() }?.let {
                                    "تأیید‌شده توسط مدیر • ${FarsiUtils.toFarsiDigits(it)}"
                                } ?: "تأیید‌شده توسط مدیر در پنل"
                            } else {
                                "ارجاع‌شده به مدیر • منتظر تأیید از داخل پنل مدیریت"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettlementLineItemCard(
    settlementId: String,
    order: Order,
    onOpenInvoice: () -> Unit,
    onCopyInvoice: () -> Unit
) {
    val invoiceTotal = orderInvoiceTotal(order)
    val carpetCount = order.carpets.size
    val prepaid = PricingUtils.roundDownToThousand(maxOf(order.prepaidAmount, order.depositAmount))

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settlement_item_${settlementId}_${order.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Surface(shape = RoundedCornerShape(8.dp), color = PurpleSolidPrimary) {
                        Text(
                            text = order.trackingCode,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = order.customerName.ifBlank { "مشتری" },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                UnifiedStatusPill(
                    text = order.paymentMethod.persianLabel,
                    backgroundColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.Default.Layers,
                        contentDescription = null,
                        tint = CleanOrangeAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = buildString {
                            append("${FarsiUtils.toFarsiDigits(carpetCount.toString())} تخته")
                            if (order.totalArea > 0.0) {
                                append(" (${FarsiUtils.formatArea(order.totalArea)})")
                            }
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FarsiUtils.formatPrice(invoiceTotal),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CleanGreenPrimary
                    )
                    if (prepaid in 1 until invoiceTotal) {
                        Text(
                            text = "بیعانه: ${FarsiUtils.formatPriceShort(prepaid)}",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UnifiedSquareActionButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "کپی لینک فاکتور",
                    onClick = onCopyInvoice,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("settlement_copy_link_${order.id}")
                )

                Surface(
                    onClick = onOpenInvoice,
                    shape = RoundedCornerShape(12.dp),
                    color = CleanOrangeAccent.copy(alpha = 0.14f),
                    contentColor = CleanOrangeAccent,
                    border = BorderStroke(1.dp, CleanOrangeAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settlement_invoice_link_${order.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "لینک فاکتور مشتری",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnmatchedSettlementCodeItem(
    code: String,
    onOpenInvoice: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "فاکتور $code",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
            Surface(
                onClick = onOpenInvoice,
                shape = RoundedCornerShape(10.dp),
                color = CleanGreenPrimaryLight,
                contentColor = CleanGreenPrimaryDark,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("لینک فاکتور", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun UnsettledOrderCard(
    order: Order,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCall: () -> Unit,
    onOpenInvoice: () -> Unit,
    onCopyInvoice: () -> Unit
) {
    val invoiceTotal = orderInvoiceTotal(order)
    val collectible = FinancialSettlementUtils.collectibleAmount(order)
    val areaVal = if (order.totalArea > 0.0) order.totalArea else order.carpets.sumOf { it.area }
    val areaText = if (areaVal > 0.0) FarsiUtils.formatArea(areaVal) else order.paymentMethod.persianLabel

    UnifiedExpandableOrderCard(
        customerName = order.customerName.ifBlank { "مشتری بدون نام" },
        subtitle = "${FarsiUtils.toFarsiDigits(order.customerPhone.ifBlank { order.trackingCode })} • سفیر: ${order.driverName ?: "نامشخص"}",
        badgeText = FarsiUtils.formatPriceShort(collectible),
        isExpanded = isExpanded,
        onToggleExpand = onToggleExpand,
        badgeBackgroundColor = CleanWarningBg,
        badgeContentColor = CleanWarningText,
        modifier = Modifier.testTag("unsettled_order_card_${order.id}"),
        headerModifier = Modifier.testTag("unsettled_order_header_${order.id}")
    ) {
            UnifiedCardHeaderRow(
                primaryBadgeText = "سفارش ${order.trackingCode}"
            ) {
                UnifiedStatusPill(
                    text = "منتظر تسویه با دفتر",
                    backgroundColor = CleanWarningBg,
                    contentColor = CleanWarningText
                )
            }

            UnifiedIdentityPhoneRow(
                name = order.customerName.ifBlank { "مشتری بدون نام" },
                phone = order.customerPhone,
                subtitle = "سفیر: ${order.driverName ?: "نامشخص"}",
                onCall = onCall
            )

            UnifiedStageStepperBox(
                steps = listOf("تحویل به مشتری", "ثبت سند سفیر", "تسویه دفتر"),
                activeIndex = 1,
                currentStageSummary = "مرحله فعلی: تحویل‌شده؛ در انتظار ارسال سند تسویه توسط سفیر"
            )

            UnifiedTelemetryPairRow(
                startIcon = Icons.Default.Layers,
                startTitle = "${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته فرش",
                startSubtitle = areaText,
                endIcon = Icons.Default.Payments,
                endTitle = order.paymentMethod.persianLabel,
                endSubtitle = "روش پرداخت"
            )

            UnifiedHighlightBox(warmAccent = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "مبلغ کل فاکتور:",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FarsiUtils.formatPrice(invoiceTotal),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "مبلغ قابل تسویه با دفتر:",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = FarsiUtils.formatPrice(collectible),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CleanOrangeAccent
                    )
                }
            }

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
                UnifiedSquareActionButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "کپی لینک فاکتور",
                    onClick = onCopyInvoice,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )

                GlassOrangeButton(
                    onClick = onOpenInvoice,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("unsettled_invoice_link_${order.id}")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("لینک فاکتور مشتری", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
    }
}

@Composable
private fun BreakdownTile(label: String, amount: Long, modifier: Modifier = Modifier) {
    val isDark = LocalIsDarkTheme.current
    val hasAmount = amount > 0L
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = if (hasAmount) {
            if (isDark) Color(0x88140B29) else MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            1.dp,
            if (hasAmount) CleanGreenPrimary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = FarsiUtils.formatPriceShort(amount),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (hasAmount) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptySettlementPlaceholder(
    message: String,
    icon: ImageVector = Icons.Default.Payments,
    actionLabel: String? = null,
    actionIcon: ImageVector = Icons.Default.Inventory2,
    onAction: (() -> Unit)? = null
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = CleanGreenPrimary, modifier = Modifier.size(36.dp))
            Text(message, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (actionLabel != null && onAction != null) {
                GlassSecondaryButton(
                    onClick = onAction,
                    warmAccent = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(actionIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
