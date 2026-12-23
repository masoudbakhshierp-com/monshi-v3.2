package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import com.example.ai.NeshanAiAddressUiState
import com.example.ai.VoiceEngineMode
import com.example.ai.VoiceOrderPrefill
import com.example.ai.VoiceOrderUiState
import com.example.call.CustomerCallCache
import com.example.data.model.CarpetItem
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.NeshanCandidate
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.data.model.ServiceTariffItem
import com.example.data.model.WashStage
import com.example.data.model.WorkshopSettings
import com.example.ui.components.GlassAnimatedAddFab
import com.example.ui.components.GlassAnimatedVoiceFab
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassDangerButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.OrderFormDialog
import com.example.ui.components.VoiceOrderAssistantDialog
import com.example.ui.theme.*
import com.example.utils.FarsiUtils
import com.example.utils.NavigationUtils

private enum class OrderStageFilter(val label: String) {
    ALL("همه"),
    REGISTERED("ثبت اولیه"),
    COLLECTION("جمع‌آوری"),
    WORKSHOP("کارگاه و شستشو"),
    DISTRIBUTION("توزیع"),
    DONE("تحویل / تسویه")
}

@Composable
fun OrdersManagementScreen(
    orders: List<Order>,
    drivers: List<Driver>,
    customers: List<Customer>,
    tariffs: List<ServiceTariffItem>,
    workshop: WorkshopSettings,
    neshanCandidates: List<NeshanCandidate>,
    isSearchingNeshan: Boolean,
    neshanSearchError: String?,
    neshanAiAddressState: NeshanAiAddressUiState = NeshanAiAddressUiState.Idle,
    isLoading: Boolean,
    errorMessage: String? = null,
    neshanApiKey: String,
    onSearchNeshan: (String, Double?, Double?) -> Unit,
    onClearNeshanSearch: () -> Unit,
    onAnalyzeAddressWithAi: (String, Double?, Double?) -> Unit = { _, _, _ -> },
    onClearAiAddressAnalysis: () -> Unit = {},
    onReverseGeocode: suspend (Double, Double) -> String?,
    onClearError: () -> Unit = {},
    onSaveOrder: (
        editingOrder: Order?,
        customerName: String,
        customerPhone: String,
        customerAddress: String,
        lat: Double?,
        lng: Double?,
        carpets: List<CarpetItem>,
        pickupDate: String,
        deliveryDate: String,
        discountAmount: Long,
        depositAmount: Long,
        paymentMethod: PaymentMethod,
        notes: String,
        assignedDriver: Driver?,
        subscriptionCode: String?,
        onSaved: () -> Unit
    ) -> Unit,
    onDeleteOrder: (Order) -> Unit,
    pendingCallerOrderPrefill: com.example.call.CallerOrderPrefill? = null,
    onConsumeCallerOrderPrefill: () -> Unit = {},
    pendingCallerOrderSearchPhone: String? = null,
    onConsumeCallerOrderSearchPhone: () -> Unit = {},
    voiceOrderUiState: VoiceOrderUiState = VoiceOrderUiState.Idle,
    pendingVoiceOrderPrefill: VoiceOrderPrefill? = null,
    voiceEngineMode: VoiceEngineMode = VoiceEngineMode.OFFLINE_FIRST,
    hasVoiceCustomGateway: Boolean = false,
    onAnalyzeVoiceAudio: (ByteArray) -> Unit = {},
    onAnalyzeVoiceText: (String) -> Unit = {},
    onOpenVoiceSettings: () -> Unit = {},
    onResetVoiceOrderUi: () -> Unit = {},
    onConsumePendingVoiceOrderPrefill: () -> Unit = {},
    reopenVoiceAssistantNonce: Int = 0,
    onOpenOrderForm: ((Order?, com.example.call.CallerOrderPrefill?, VoiceOrderPrefill?) -> Unit)? = null
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var stageFilter by remember { mutableStateOf(OrderStageFilter.ALL) }
    var showFormDialog by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<Order?>(null) }
    var activeCallerPrefill by remember { mutableStateOf<com.example.call.CallerOrderPrefill?>(null) }
    var activeVoicePrefill by remember { mutableStateOf<VoiceOrderPrefill?>(null) }
    var orderToDelete by remember { mutableStateOf<Order?>(null) }
    var expandedOrderIds by remember { mutableStateOf(setOf<String>()) }

    fun launchOrderForm(
        orderToEdit: Order?,
        callerPrefill: com.example.call.CallerOrderPrefill?,
        voicePrefill: VoiceOrderPrefill?
    ) {
        if (onOpenOrderForm != null) {
            onOpenOrderForm(orderToEdit, callerPrefill, voicePrefill)
        } else {
            editingOrder = orderToEdit
            activeCallerPrefill = callerPrefill
            activeVoicePrefill = voicePrefill
            showFormDialog = true
        }
    }

    LaunchedEffect(reopenVoiceAssistantNonce) {
        if (reopenVoiceAssistantNonce > 0) {
            onResetVoiceOrderUi()
            showVoiceDialog = true
        }
    }

    LaunchedEffect(pendingCallerOrderPrefill) {
        if (pendingCallerOrderPrefill != null) {
            launchOrderForm(null, pendingCallerOrderPrefill, null)
            onConsumeCallerOrderPrefill()
        }
    }

    LaunchedEffect(pendingVoiceOrderPrefill) {
        if (pendingVoiceOrderPrefill != null) {
            showVoiceDialog = false
            launchOrderForm(null, null, pendingVoiceOrderPrefill)
            onConsumePendingVoiceOrderPrefill()
        }
    }

    LaunchedEffect(pendingCallerOrderSearchPhone) {
        val phoneFilter = pendingCallerOrderSearchPhone?.trim().orEmpty()
        if (phoneFilter.isNotBlank()) {
            stageFilter = OrderStageFilter.ALL
            searchQuery = phoneFilter
            onConsumeCallerOrderSearchPhone()
        }
    }

    val filteredOrders = remember(orders, customers, searchQuery, stageFilter) {
        orders.filter { ord ->
            val matchesStage = when (stageFilter) {
                OrderStageFilter.ALL -> true
                OrderStageFilter.REGISTERED -> ord.stage == WashStage.REGISTERED
                OrderStageFilter.COLLECTION -> ord.stage.isCollectionGroup
                OrderStageFilter.WORKSHOP -> ord.stage.isWorkshopGroup
                OrderStageFilter.DISTRIBUTION -> ord.stage.isDistributionGroup
                OrderStageFilter.DONE -> ord.stage == WashStage.DELIVERED || ord.stage == WashStage.OFFICE_SETTLED
            }
            val q = FarsiUtils.toEnglishDigits(searchQuery.trim().lowercase())
            val effectiveSub = ord.subscriptionCode.takeIf { it.isNotBlank() }
                ?: customers.firstOrNull {
                    CustomerCallCache.phonesMatch(it.phone, ord.customerPhone)
                }?.subscriptionCode.orEmpty()
            val matchesSearch = q.isBlank() ||
                ord.customerName.lowercase().contains(q) ||
                FarsiUtils.toEnglishDigits(ord.customerPhone).contains(q) ||
                FarsiUtils.toEnglishDigits(effectiveSub.lowercase()).contains(q) ||
                ord.trackingCode.lowercase().contains(q) ||
                ord.customerAddress.lowercase().contains(q)
            matchesStage && matchesSearch
        }
    }

    if (showVoiceDialog) {
        VoiceOrderAssistantDialog(
            uiState = voiceOrderUiState,
            engineMode = voiceEngineMode,
            hasCustomGatewayConfigured = hasVoiceCustomGateway,
            onAnalyzeAudio = onAnalyzeVoiceAudio,
            onAnalyzeText = onAnalyzeVoiceText,
            onOpenVoiceSettings = onOpenVoiceSettings,
            onResetError = onResetVoiceOrderUi,
            onDismiss = {
                onResetVoiceOrderUi()
                showVoiceDialog = false
            }
        )
    }

    if (showFormDialog) {
        OrderFormDialog(
            editingOrder = editingOrder,
            prefillCaller = if (editingOrder == null) activeCallerPrefill else null,
            prefillVoice = if (editingOrder == null) activeVoicePrefill else null,
            onRetakeVoiceOrder = if (editingOrder == null && activeVoicePrefill != null) {
                {
                    showFormDialog = false
                    activeVoicePrefill = null
                    onResetVoiceOrderUi()
                    showVoiceDialog = true
                }
            } else {
                null
            },
            workshop = workshop,
            tariffs = tariffs,
            customers = customers,
            drivers = drivers,
            neshanCandidates = neshanCandidates,
            isSearchingNeshan = isSearchingNeshan,
            neshanSearchError = neshanSearchError,
            aiAddressState = neshanAiAddressState,
            isSaving = isLoading,
            submitError = errorMessage,
            neshanApiKey = neshanApiKey,
            onSearchNeshan = onSearchNeshan,
            onClearNeshanSearch = onClearNeshanSearch,
            onAnalyzeAddressWithAi = onAnalyzeAddressWithAi,
            onClearAiAddressAnalysis = onClearAiAddressAnalysis,
            onReverseGeocode = onReverseGeocode,
            onClearSubmitError = onClearError,
            onDismiss = {
                onClearError()
                onClearAiAddressAnalysis()
                showFormDialog = false
                editingOrder = null
                activeCallerPrefill = null
                activeVoicePrefill = null
            },
            onSubmit = { cName, cPhone, cAddr, lat, lng, carpets, pDate, dDate, disc, dep, pm, notes, drv, sub ->
                onSaveOrder(
                    editingOrder,
                    cName, cPhone, cAddr, lat, lng, carpets, pDate, dDate, disc, dep, pm, notes, drv, sub
                ) {
                    showFormDialog = false
                    editingOrder = null
                    activeCallerPrefill = null
                    activeVoicePrefill = null
                }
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
            text = { Text("آیا از حذف سفارش مشتری «${target.customerName}» اطمینان دارید؟") },
            confirmButton = {
                GlassDangerButton(
                    onClick = {
                        onDeleteOrder(target)
                        orderToDelete = null
                    }
                ) {
                    Text("حذف سفارش", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                GlassSecondaryButton(onClick = { orderToDelete = null }) {
                    Text("انصراف", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // KPI Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ManagerStatChip(
                    title = "کل سفارشات",
                    value = FarsiUtils.toFarsiDigits(orders.size.toString()),
                    accent = CleanGreenPrimary,
                    modifier = Modifier.weight(1f)
                )
                ManagerStatChip(
                    title = "صف جمع‌آوری",
                    value = FarsiUtils.toFarsiDigits(orders.count { it.stage == WashStage.REGISTERED || it.stage == WashStage.PICKUP_ASSIGNED }.toString()),
                    accent = CleanOrangeAccent,
                    modifier = Modifier.weight(1f)
                )
                ManagerStatChip(
                    title = "آماده توزیع",
                    value = FarsiUtils.toFarsiDigits(orders.count { it.stage == WashStage.READY_FOR_DELIVERY || it.stage == WashStage.OUT_FOR_DELIVERY }.toString()),
                    accent = CleanGreenAccent,
                    modifier = Modifier.weight(1f)
                )
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("جستجوی نام، موبایل، اشتراک، کد رهگیری یا آدرس...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "پاک کردن جستجو")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("orders_search_input")
            )

            // Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OrderStageFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = stageFilter == filter,
                        onClick = { stageFilter = filter },
                        label = { Text(filter.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }

            // Orders List
            if (filteredOrders.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = CleanGreenPrimary, modifier = Modifier.size(40.dp))
                        Text("سفارشی در این بخش یافت نشد", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("برای ثبت سفارش جدید دکمه «ثبت سفارش» پایین صفحه را لمس کنید.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 104.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredOrders, key = { it.id }) { order ->
                        val resolvedSubCode = remember(order.id, order.subscriptionCode, customers) {
                            order.subscriptionCode.takeIf { it.isNotBlank() }
                                ?: customers.firstOrNull {
                                    CustomerCallCache.phonesMatch(it.phone, order.customerPhone)
                                }?.subscriptionCode.orEmpty()
                        }
                        val isExpanded = expandedOrderIds.contains(order.id)
                        OrderSummaryCard(
                            order = order,
                            subscriptionCode = resolvedSubCode,
                            isExpanded = isExpanded,
                            onToggleExpand = {
                                expandedOrderIds = if (isExpanded) {
                                    expandedOrderIds - order.id
                                } else {
                                    expandedOrderIds + order.id
                                }
                            },
                            onEdit = {
                                launchOrderForm(order, null, null)
                            },
                            onOpenNeshan = {
                                NavigationUtils.launchBalad(context, order.lat, order.lng, order.customerAddress)
                            },
                            onCall = {
                                NavigationUtils.makePhoneCall(context, order.customerPhone)
                            },
                            onDelete = { orderToDelete = order }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassAnimatedVoiceFab(
                onClick = {
                    onResetVoiceOrderUi()
                    showVoiceDialog = true
                },
                modifier = Modifier.testTag("fab_voice_order")
            )

            GlassAnimatedAddFab(
                onClick = {
                    launchOrderForm(null, null, null)
                },
                modifier = Modifier.testTag("fab_create_order")
            )
        }
    }
}

@Composable
fun ManagerStatChip(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = accent)
            Text(title, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun OrderSummaryCard(
    order: Order,
    subscriptionCode: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onEdit: () -> Unit,
    onOpenNeshan: () -> Unit,
    onCall: () -> Unit,
    onDelete: () -> Unit
) {
    GlassCard(
        shape = RoundedCornerShape(16.dp),
        highlighted = isExpanded,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_card_${order.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ردیف جمع‌وجور لیست: فقط نام مشتری، شماره تماس و کد اشتراک
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = order.customerName.ifBlank { "مشتری بدون نام" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = FarsiUtils.toFarsiDigits(order.customerPhone),
                        fontSize = 12.sp,
                        color = CleanGreenPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CleanGreenPrimaryLight
                    ) {
                        Text(
                            text = when {
                                subscriptionCode.isBlank() -> "بدون اشتراک"
                                subscriptionCode.contains("اشتراک") -> FarsiUtils.toFarsiDigits(subscriptionCode)
                                else -> "اشتراک ${FarsiUtils.toFarsiDigits(subscriptionCode)}"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CleanGreenPrimaryDark,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "بستن جزئیات سفارش" else "مشاهده جزئیات کامل سفارش",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // جزئیات کامل کارت سفارش هنگام لمس آیتم
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
                            Surface(shape = RoundedCornerShape(8.dp), color = CleanGreenPrimaryLight) {
                                Text(
                                    text = order.trackingCode,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CleanGreenPrimaryDark,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = order.stage.persianLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = FarsiUtils.formatPrice(order.finalPayable),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CleanGreenPrimary
                        )
                    }

                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = order.customerAddress.ifBlank { "آدرس ثبت نشده" },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${FarsiUtils.toFarsiDigits(order.carpets.size.toString())} تخته • ${FarsiUtils.formatArea(order.totalArea)} • ${order.paymentStatus.persianLabel}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (!order.driverName.isNullOrBlank()) {
                            Surface(shape = RoundedCornerShape(8.dp), color = CleanWarningBg) {
                                Text(
                                    text = "سفیر: ${order.driverName}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CleanWarningText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (order.notes.isNotBlank()) {
                        Text(
                            text = "توضیحات: ${order.notes}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassSecondaryButton(
                            onClick = onEdit,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("edit_order_${order.id}")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ویرایش", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        GlassSecondaryButton(
                            onClick = onOpenNeshan,
                            warmAccent = true,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("neshan_order_${order.id}")
                        ) {
                            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("بلد", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        IconButton(
                            onClick = onCall,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "تماس با مشتری", tint = CleanGreenPrimary)
                        }

                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "حذف سفارش", tint = CleanRedError)
                        }
                    }
                }
            }
        }
    }
}
