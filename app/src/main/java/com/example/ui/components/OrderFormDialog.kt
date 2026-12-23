package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.ai.NeshanAiAddressUiState
import com.example.ai.VoiceOrderPrefill
import com.example.call.CallerOrderPrefill
import com.example.call.CustomerCallCache
import com.example.data.model.CarpetItem
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.NeshanCandidate
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.data.model.ServiceTariffItem
import com.example.data.model.WorkshopSettings
import com.example.ui.components.orderform.CarpetDraft
import com.example.ui.components.orderform.OrderFormStep
import com.example.ui.components.orderform.OrderStepCustomer
import com.example.ui.components.orderform.OrderStepItemsAndReview
import com.example.ui.components.orderform.OrderStepMapLocation
import com.example.ui.components.orderform.defaultCarpetTypes
import com.example.ui.theme.CleanGreenPrimary
import com.example.ui.theme.CleanRedContainer
import com.example.ui.theme.CleanRedError
import com.example.ui.theme.HeaderSubtitleColor
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.ModernHeaderGradient
import com.example.ui.theme.PurpleSolidPrimary
import com.example.utils.CallLogHelper
import com.example.utils.FarsiUtils
import com.example.utils.IncomingCallEntry
import com.example.utils.PricingUtils
import kotlinx.coroutines.launch

@Composable
fun OrderFormDialog(
    editingOrder: Order?,
    prefillCaller: CallerOrderPrefill? = null,
    prefillVoice: VoiceOrderPrefill? = null,
    onRetakeVoiceOrder: (() -> Unit)? = null,
    workshop: WorkshopSettings,
    tariffs: List<ServiceTariffItem>,
    customers: List<Customer>,
    drivers: List<Driver>,
    neshanCandidates: List<NeshanCandidate>,
    isSearchingNeshan: Boolean,
    neshanSearchError: String?,
    aiAddressState: NeshanAiAddressUiState = NeshanAiAddressUiState.Idle,
    isSaving: Boolean,
    submitError: String? = null,
    neshanApiKey: String,
    onSearchNeshan: (String, Double?, Double?) -> Unit,
    onClearNeshanSearch: () -> Unit,
    onAnalyzeAddressWithAi: (String, Double?, Double?) -> Unit = { _, _, _ -> },
    onClearAiAddressAnalysis: () -> Unit = {},
    onReverseGeocode: suspend (Double, Double) -> String?,
    onClearSubmitError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSubmit: (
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
        subscriptionCode: String?
    ) -> Unit
) {
    Dialog(
        onDismissRequest = {
            onClearNeshanSearch()
            onClearAiAddressAnalysis()
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true
        )
    ) {
        OrderFormScreen(
            editingOrder = editingOrder,
            prefillCaller = prefillCaller,
            prefillVoice = prefillVoice,
            onRetakeVoiceOrder = onRetakeVoiceOrder,
            workshop = workshop,
            tariffs = tariffs,
            customers = customers,
            drivers = drivers,
            neshanCandidates = neshanCandidates,
            isSearchingNeshan = isSearchingNeshan,
            neshanSearchError = neshanSearchError,
            aiAddressState = aiAddressState,
            isSaving = isSaving,
            submitError = submitError,
            neshanApiKey = neshanApiKey,
            useSafeDrawingInsets = false,
            onSearchNeshan = onSearchNeshan,
            onClearNeshanSearch = onClearNeshanSearch,
            onAnalyzeAddressWithAi = onAnalyzeAddressWithAi,
            onClearAiAddressAnalysis = onClearAiAddressAnalysis,
            onReverseGeocode = onReverseGeocode,
            onClearSubmitError = onClearSubmitError,
            onDismiss = onDismiss,
            onSubmit = onSubmit
        )
    }
}

@Composable
fun OrderFormScreen(
    editingOrder: Order?,
    prefillCaller: CallerOrderPrefill? = null,
    prefillVoice: VoiceOrderPrefill? = null,
    onRetakeVoiceOrder: (() -> Unit)? = null,
    workshop: WorkshopSettings,
    tariffs: List<ServiceTariffItem>,
    customers: List<Customer>,
    drivers: List<Driver>,
    neshanCandidates: List<NeshanCandidate>,
    isSearchingNeshan: Boolean,
    neshanSearchError: String?,
    aiAddressState: NeshanAiAddressUiState = NeshanAiAddressUiState.Idle,
    isSaving: Boolean,
    submitError: String? = null,
    neshanApiKey: String,
    useSafeDrawingInsets: Boolean = true,
    onSearchNeshan: (String, Double?, Double?) -> Unit,
    onClearNeshanSearch: () -> Unit,
    onAnalyzeAddressWithAi: (String, Double?, Double?) -> Unit = { _, _, _ -> },
    onClearAiAddressAnalysis: () -> Unit = {},
    onReverseGeocode: suspend (Double, Double) -> String?,
    onClearSubmitError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSubmit: (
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
        subscriptionCode: String?
    ) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val screenBg = if (isDark) Color(0xFF140B29) else Color(0xFFF7F4FC)
    val barBg = if (isDark) Color(0xFF1F123D) else Color.White

    var currentStep by remember(editingOrder, prefillCaller, prefillVoice) {
        mutableStateOf(OrderFormStep.CUSTOMER)
    }

    var customerName by remember(editingOrder, prefillCaller, prefillVoice) {
        mutableStateOf(
            editingOrder?.customerName
                ?: prefillVoice?.customerName?.takeIf { it.isNotBlank() }
                ?: prefillCaller?.name.orEmpty()
        )
    }
    var customerPhone by remember(editingOrder, prefillCaller, prefillVoice) {
        val rawInitialPhone = editingOrder?.customerPhone
            ?: prefillVoice?.customerPhone?.takeIf { it.isNotBlank() }
            ?: prefillCaller?.phone.orEmpty()
        mutableStateOf(
            CallLogHelper.normalizeIranianPhone(rawInitialPhone).ifBlank { rawInitialPhone }
        )
    }
    var customerAddress by remember(editingOrder, prefillCaller, prefillVoice) {
        mutableStateOf(
            editingOrder?.customerAddress
                ?: prefillVoice?.customerAddress?.takeIf { it.isNotBlank() }
                ?: prefillCaller?.address.orEmpty()
        )
    }
    var lat by remember(editingOrder, prefillCaller, prefillVoice) {
        mutableStateOf(editingOrder?.lat ?: prefillVoice?.lat ?: prefillCaller?.lat)
    }
    var lng by remember(editingOrder, prefillCaller, prefillVoice) {
        mutableStateOf(editingOrder?.lng ?: prefillVoice?.lng ?: prefillCaller?.lng)
    }
    var mapLat by remember(editingOrder, prefillCaller, prefillVoice) {
        mutableDoubleStateOf(lat ?: workshop.lat)
    }
    var mapLng by remember(editingOrder, prefillCaller, prefillVoice) {
        mutableDoubleStateOf(lng ?: workshop.lng)
    }
    var subscriptionCode by remember(editingOrder, prefillCaller, prefillVoice) {
        mutableStateOf(
            editingOrder?.subscriptionCode
                ?: prefillVoice?.subscriptionCode?.takeIf { it.isNotBlank() }
                ?: prefillCaller?.subscriptionCode.orEmpty()
        )
    }
    var pickupDate by remember(editingOrder, prefillVoice) {
        mutableStateOf(
            editingOrder?.pickupDate?.ifBlank { FarsiUtils.getCurrentJalaliDate() }
                ?: prefillVoice?.pickupDate?.ifBlank { FarsiUtils.getCurrentJalaliDate() }
                ?: FarsiUtils.getCurrentJalaliDate()
        )
    }
    var deliveryDate by remember(editingOrder, prefillVoice) {
        mutableStateOf(
            editingOrder?.deliveryDate?.ifBlank { FarsiUtils.getCurrentJalaliDate(3) }
                ?: prefillVoice?.deliveryDate?.ifBlank { FarsiUtils.getCurrentJalaliDate(3) }
                ?: FarsiUtils.getCurrentJalaliDate(3)
        )
    }
    var discountText by remember(editingOrder, prefillVoice) {
        mutableStateOf(
            ((editingOrder?.discountAmount ?: prefillVoice?.discountAmount ?: 0L)
                .takeIf { it > 0L }?.toString()) ?: ""
        )
    }
    var depositText by remember(editingOrder, prefillVoice) {
        mutableStateOf(
            ((editingOrder?.depositAmount ?: prefillVoice?.depositAmount ?: 0L)
                .takeIf { it > 0L }?.toString()) ?: ""
        )
    }
    var paymentMethod by remember(editingOrder, prefillVoice) {
        mutableStateOf(editingOrder?.paymentMethod ?: prefillVoice?.paymentMethod ?: PaymentMethod.UNPAID)
    }
    var notes by remember(editingOrder, prefillVoice) {
        mutableStateOf(editingOrder?.notes ?: prefillVoice?.notes.orEmpty())
    }
    var selectedDriver by remember(editingOrder, prefillVoice, drivers) {
        mutableStateOf(
            drivers.firstOrNull { it.id == editingOrder?.driverId }
                ?: prefillVoice?.assignedDriver?.let { vd -> drivers.firstOrNull { it.id == vd.id } ?: vd }
        )
    }

    var carpets by remember(editingOrder, prefillVoice) {
        val sourceCarpets = editingOrder?.carpets ?: prefillVoice?.carpets
        val initial = sourceCarpets?.takeIf { it.isNotEmpty() }?.map {
            CarpetDraft(
                id = it.id,
                carpetType = it.carpetType,
                lengthText = it.length.toString().removeSuffix(".0"),
                widthText = it.width.toString().removeSuffix(".0"),
                unitPriceText = it.unitPricePerMeter.toString(),
                selectedServices = it.services.ifEmpty { listOf("شستشوی عادی") },
                hasStain = it.hasStain,
                stainDetails = it.stainDetails,
                tagCode = it.tagCode
            )
        } ?: emptyList()
        mutableStateOf(initial)
    }

    var attemptedStep1 by remember(editingOrder) { mutableStateOf(false) }
    var skippedMapStep by remember(editingOrder, prefillCaller, prefillVoice) { mutableStateOf(false) }
    var validationError by remember(editingOrder) { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            onClearAiAddressAnalysis()
        }
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showIncomingCallsDialog by remember { mutableStateOf(false) }
    var incomingCalls by remember { mutableStateOf<List<IncomingCallEntry>>(emptyList()) }
    var isLoadingIncomingCalls by remember { mutableStateOf(false) }
    var callLogPermissionDenied by remember { mutableStateOf(false) }
    var pendingAutoFillLatestFromVoice by remember { mutableStateOf(false) }

    fun applyPhoneAndMaybeMatchCustomer(rawPhone: String, fallbackCachedName: String? = null) {
        val normalized = CallLogHelper.normalizeIranianPhone(rawPhone).ifBlank { rawPhone.trim() }
        if (normalized.isBlank()) return
        customerPhone = normalized
        val matchedCust = customers.firstOrNull { CustomerCallCache.phonesMatch(it.phone, normalized) }
        if (matchedCust != null) {
            if (customerName.isBlank()) customerName = matchedCust.name
            if (customerAddress.isBlank() && matchedCust.address.isNotBlank()) {
                customerAddress = matchedCust.address
                if (matchedCust.lat != null && matchedCust.lng != null) {
                    lat = matchedCust.lat
                    lng = matchedCust.lng
                    mapLat = matchedCust.lat
                    mapLng = matchedCust.lng
                }
            }
            if (subscriptionCode.isBlank()) subscriptionCode = matchedCust.subscriptionCode
        } else if (customerName.isBlank() && !fallbackCachedName.isNullOrBlank()) {
            customerName = fallbackCachedName
        }
        validationError = null
    }

    fun loadCallsAndShowDialog() {
        showIncomingCallsDialog = true
        callLogPermissionDenied = false
        coroutineScope.launch {
            isLoadingIncomingCalls = true
            incomingCalls = CallLogHelper.loadRecentIncomingCalls(context)
            isLoadingIncomingCalls = false
        }
    }

    val callLogPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val wasVoiceAutoFill = pendingAutoFillLatestFromVoice
        pendingAutoFillLatestFromVoice = false
        if (granted) {
            if (wasVoiceAutoFill) {
                coroutineScope.launch {
                    val latest = CallLogHelper.loadLatestIncomingCall(context)
                    val resolved = latest?.phoneNumber ?: CustomerCallCache.getLatestIncomingPhone(context)
                    if (!resolved.isNullOrBlank() && customerPhone.isBlank()) {
                        applyPhoneAndMaybeMatchCustomer(resolved, latest?.cachedName)
                    }
                }
            } else {
                loadCallsAndShowDialog()
            }
        } else {
            val cached = CustomerCallCache.getLatestIncomingPhone(context)
            if (wasVoiceAutoFill && !cached.isNullOrBlank() && customerPhone.isBlank()) {
                applyPhoneAndMaybeMatchCustomer(cached)
            } else {
                callLogPermissionDenied = true
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(prefillVoice) {
        if (prefillVoice?.useLatestIncomingCall == true && customerPhone.isBlank()) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CALL_LOG
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                val latest = CallLogHelper.loadLatestIncomingCall(context)
                val resolved = latest?.phoneNumber ?: CustomerCallCache.getLatestIncomingPhone(context)
                if (!resolved.isNullOrBlank()) {
                    applyPhoneAndMaybeMatchCustomer(resolved, latest?.cachedName)
                }
            } else {
                val cached = CustomerCallCache.getLatestIncomingPhone(context)
                if (!cached.isNullOrBlank()) {
                    applyPhoneAndMaybeMatchCustomer(cached)
                } else {
                    pendingAutoFillLatestFromVoice = true
                    callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                }
            }
        }
    }

    fun onIncomingCallsClick() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            loadCallsAndShowDialog()
        } else {
            pendingAutoFillLatestFromVoice = false
            callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
        }
    }

    val carpetOptions = remember(tariffs) {
        val activeTariffs = tariffs.filter { it.isActive && it.rate > 0L }
        val carpetTariffs = activeTariffs.filter {
            it.category.equals("carpet", ignoreCase = true) ||
                it.categoryLabel.contains("شست") ||
                it.categoryLabel.contains("فرش")
        }
        val source = carpetTariffs.ifEmpty { activeTariffs }
        if (source.isNotEmpty()) {
            source.map { it.name to it.rate }
        } else {
            defaultCarpetTypes
        }
    }

    val discountAmt = FarsiUtils.toEnglishDigits(discountText).filter { it in '0'..'9' }.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val depositAmt = FarsiUtils.toEnglishDigits(depositText).filter { it in '0'..'9' }.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val subtotalAmount = remember(carpets) { carpets.sumOf { it.totalPrice } }
    val taxAmount = remember(subtotalAmount) { PricingUtils.calcTax(subtotalAmount) }
    val finalPayable = remember(subtotalAmount, discountAmt) {
        PricingUtils.calcFinalPayable(subtotalAmount, discountAmt)
    }
    val totalArea = remember(carpets) { Math.round(carpets.sumOf { it.area } * 100.0) / 100.0 }
    val hasPinnedLocation = lat != null && lng != null

    fun handleBackAction() {
        validationError = null
        onClearSubmitError()
        when (currentStep) {
            OrderFormStep.CUSTOMER -> {
                onClearNeshanSearch()
                onClearAiAddressAnalysis()
                onDismiss()
            }
            OrderFormStep.MAP_LOCATION -> {
                onClearNeshanSearch()
                onClearAiAddressAnalysis()
                currentStep = OrderFormStep.CUSTOMER
            }
            OrderFormStep.ITEMS_AND_REVIEW -> {
                currentStep = OrderFormStep.MAP_LOCATION
            }
        }
    }

    fun skipMapStepAndContinue() {
        validationError = null
        onClearSubmitError()
        lat = null
        lng = null
        skippedMapStep = true
        onClearNeshanSearch()
        onClearAiAddressAnalysis()
        currentStep = OrderFormStep.ITEMS_AND_REVIEW
    }

    fun validateStep1AndAdvance(targetStep: OrderFormStep) {
        attemptedStep1 = true
        val err = when {
            customerPhone.isBlank() -> "لطفاً شماره تماس مشتری را وارد کنید."
            customerName.isBlank() -> "لطفاً نام و نام خانوادگی مشتری را وارد کنید."
            else -> null
        }
        if (err != null) {
            validationError = err
            return
        }
        validationError = null
        onClearSubmitError()
        if (currentStep == OrderFormStep.MAP_LOCATION && targetStep == OrderFormStep.ITEMS_AND_REVIEW) {
            if (lat == null || lng == null) {
                lat = mapLat
                lng = mapLng
            }
            skippedMapStep = false
            onClearNeshanSearch()
        }
        currentStep = targetStep
    }

    fun submitFinalOrder() {
        attemptedStep1 = true
        when {
            customerPhone.isBlank() -> {
                validationError = "لطفاً شماره تماس مشتری را وارد کنید."
                currentStep = OrderFormStep.CUSTOMER
                return
            }
            customerName.isBlank() -> {
                validationError = "لطفاً نام و نام خانوادگی مشتری را وارد کنید."
                currentStep = OrderFormStep.CUSTOMER
                return
            }
            customerAddress.isBlank() && !skippedMapStep -> {
                validationError = "لطفاً آدرس مشتری را روی نقشه انتخاب یا به صورت متنی وارد کنید."
                currentStep = OrderFormStep.MAP_LOCATION
                return
            }
        }
        validationError = null
        onClearSubmitError()
        val builtCarpets = carpets.map { d ->
            CarpetItem(
                id = d.id,
                carpetType = d.carpetType,
                length = d.length,
                width = d.width,
                area = d.area,
                services = d.selectedServices,
                hasStain = d.hasStain,
                stainDetails = d.stainDetails,
                tagCode = d.tagCode,
                barcodeTag = d.tagCode,
                unitPricePerMeter = d.unitPrice,
                totalPrice = d.totalPrice
            )
        }
        onSubmit(
            customerName,
            customerPhone,
            customerAddress,
            lat,
            lng,
            builtCarpets,
            pickupDate,
            deliveryDate,
            discountAmt,
            depositAmt,
            paymentMethod,
            notes,
            selectedDriver,
            subscriptionCode.ifBlank { null }
        )
    }

    if (showIncomingCallsDialog) {
        IncomingCallsPickerDialog(
            calls = incomingCalls,
            customers = customers,
            isLoading = isLoadingIncomingCalls,
            onRefresh = { loadCallsAndShowDialog() },
            onDismiss = { showIncomingCallsDialog = false },
            onSelectCall = { entry, matchedCust ->
                applyPhoneAndMaybeMatchCustomer(entry.phoneNumber, entry.cachedName)
                if (matchedCust != null) {
                    if (customerName.isBlank()) customerName = matchedCust.name
                    if (customerAddress.isBlank() && matchedCust.address.isNotBlank()) {
                        customerAddress = matchedCust.address
                        if (matchedCust.lat != null && matchedCust.lng != null) {
                            lat = matchedCust.lat
                            lng = matchedCust.lng
                            mapLat = matchedCust.lat
                            mapLng = matchedCust.lng
                        }
                    }
                    if (subscriptionCode.isBlank()) subscriptionCode = matchedCust.subscriptionCode
                }
                showIncomingCallsDialog = false
            }
        )
    }

    BackHandler(enabled = true) { handleBackAction() }

    Surface(
        shape = RectangleShape,
        color = screenBg,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // هدر تمام‌عرض + استپر ۳ مرحله‌ای
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ModernHeaderGradient)
                    .then(
                        if (useSafeDrawingInsets) {
                            Modifier.windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.18f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (editingOrder == null) Icons.Default.AddShoppingCart else Icons.Default.EditNote,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = if (editingOrder == null) "ثبت سفارش جدید" else "ویرایش سفارش ${editingOrder.trackingCode}",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = currentStep.fullTitle,
                                        color = HeaderSubtitleColor,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    onClearNeshanSearch()
                                    onClearAiAddressAnalysis()
                                    onDismiss()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "بستن فرم", tint = Color.White)
                            }
                        }

                        // نوار ۳ مرحله‌ای بالای فرم
                        OrderFormStepIndicatorRow(
                            currentStep = currentStep,
                            isMapCompleted = hasPinnedLocation || skippedMapStep || currentStep.stepIndex > OrderFormStep.MAP_LOCATION.stepIndex,
                            onSelectStep = { target ->
                                if (target.stepIndex <= currentStep.stepIndex) {
                                    validationError = null
                                    onClearSubmitError()
                                    if (currentStep == OrderFormStep.MAP_LOCATION && target != OrderFormStep.MAP_LOCATION) {
                                        onClearNeshanSearch()
                                        onClearAiAddressAnalysis()
                                    }
                                    currentStep = target
                                } else {
                                    validateStep1AndAdvance(target)
                                }
                            }
                        )
                    }
                }

                // محتوای مرحله فعال بدون imePadding میانی تا با بالا آمدن کیبورد فضای خالی ایجاد نشود
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(
                            if (useSafeDrawingInsets) {
                                Modifier.windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    AnimatedContent(
                        targetState = currentStep,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "order_wizard_step_transition"
                    ) { step ->
                        when (step) {
                            OrderFormStep.CUSTOMER -> OrderStepCustomer(
                                isEditMode = editingOrder != null,
                                prefillVoice = prefillVoice,
                                onRetakeVoiceOrder = onRetakeVoiceOrder,
                                customers = customers,
                                customerName = customerName,
                                customerPhone = customerPhone,
                                customerAddress = customerAddress,
                                subscriptionCode = subscriptionCode,
                                attemptedAdvance = attemptedStep1,
                                callLogPermissionDenied = callLogPermissionDenied,
                                onCustomerNameChange = { customerName = it },
                                onCustomerPhoneChange = { customerPhone = CallLogHelper.normalizeLivePhoneInput(it) },
                                onCustomerAddressChange = { customerAddress = it },
                                onSelectExistingCustomer = { cust ->
                                    customerName = cust.name
                                    customerPhone = CallLogHelper.normalizeIranianPhone(cust.phone).ifBlank { cust.phone }
                                    if (cust.address.isNotBlank()) customerAddress = cust.address
                                    if (cust.lat != null && cust.lng != null) {
                                        lat = cust.lat
                                        lng = cust.lng
                                        mapLat = cust.lat
                                        mapLng = cust.lng
                                    }
                                    if (cust.subscriptionCode.isNotBlank()) subscriptionCode = cust.subscriptionCode
                                    validationError = null
                                },
                                onIncomingCallsClick = ::onIncomingCallsClick
                            )

                            OrderFormStep.MAP_LOCATION -> OrderStepMapLocation(
                                currentLat = mapLat,
                                currentLng = mapLng,
                                hasPinnedLocation = hasPinnedLocation,
                                customerAddress = customerAddress,
                                neshanApiKey = neshanApiKey,
                                searchCandidates = neshanCandidates,
                                isSearching = isSearchingNeshan,
                                searchError = neshanSearchError,
                                aiAddressState = aiAddressState,
                                onSearch = { term, sLat, sLng -> onSearchNeshan(term, sLat, sLng) },
                                onClearSearch = onClearNeshanSearch,
                                onAnalyzeWithAi = { addr, sLat, sLng -> onAnalyzeAddressWithAi(addr, sLat, sLng) },
                                onClearAiAnalysis = onClearAiAddressAnalysis,
                                onReverseGeocode = onReverseGeocode,
                                onLocationUpdated = { newLat, newLng, resolvedAddr ->
                                    mapLat = newLat
                                    mapLng = newLng
                                    lat = newLat
                                    lng = newLng
                                    skippedMapStep = false
                                    if (!resolvedAddr.isNullOrBlank()) {
                                        customerAddress = resolvedAddr
                                    }
                                    validationError = null
                                },
                                onAddressEdited = { customerAddress = it }
                            )

                            OrderFormStep.ITEMS_AND_REVIEW -> OrderStepItemsAndReview(
                                customerName = customerName,
                                customerPhone = customerPhone,
                                customerAddress = customerAddress,
                                hasPinnedLocation = hasPinnedLocation,
                                carpetOptions = carpetOptions,
                                carpets = carpets,
                                subtotalAmount = subtotalAmount,
                                taxAmount = taxAmount,
                                discountAmount = discountAmt,
                                depositAmount = depositAmt,
                                finalPayable = finalPayable,
                                totalArea = totalArea,
                                pickupDate = pickupDate,
                                deliveryDate = deliveryDate,
                                discountText = discountText,
                                depositText = depositText,
                                notes = notes,
                                onEditCustomerStep = { currentStep = OrderFormStep.CUSTOMER },
                                onEditMapStep = { currentStep = OrderFormStep.MAP_LOCATION },
                                onAddCarpetBatch = { typeName, rate, preset, count ->
                                    val additions = List(count) {
                                        CarpetDraft(
                                            id = "",
                                            carpetType = typeName,
                                            lengthText = preset.lengthText,
                                            widthText = preset.widthText,
                                            unitPriceText = rate.toString()
                                        )
                                    }
                                    carpets = carpets + additions
                                    validationError = null
                                },
                                onIncrementCarpetGroup = { group ->
                                    carpets = carpets + group.sample.copy(id = "", tagCode = "")
                                },
                                onDecrementCarpetGroup = { group ->
                                    val dropIndex = group.indices.lastOrNull() ?: return@OrderStepItemsAndReview
                                    carpets = carpets.filterIndexed { idx, _ -> idx != dropIndex }
                                },
                                onRemoveCarpetGroup = { group ->
                                    val removeSet = group.indices.toSet()
                                    carpets = carpets.filterIndexed { idx, _ -> idx !in removeSet }
                                },
                                onPickupDateChange = { pickupDate = it },
                                onDeliveryDateChange = { deliveryDate = it },
                                onDiscountChange = { discountText = it },
                                onDepositChange = { depositText = it },
                                onNotesChange = { notes = it }
                            )
                        }
                    }
                }

                // بنر خطای اعتبارسنجی یا سرور
                val activeError = validationError ?: submitError
                if (!activeError.isNullOrBlank()) {
                    Surface(
                        color = CleanRedContainer,
                        border = BorderStroke(1.dp, CleanRedError.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("order_form_error_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CleanRedError, modifier = Modifier.size(18.dp))
                            Text(
                                text = activeError,
                                color = CleanRedError,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    validationError = null
                                    onClearSubmitError()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "بستن خطا", tint = CleanRedError, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // نوار عملیات پایین صفحه متناسب با مرحله جاری
                Surface(
                    color = barBg,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (useSafeDrawingInsets) {
                                    Modifier.windowInsetsPadding(
                                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(
                                horizontal = 14.dp,
                                vertical = if (currentStep == OrderFormStep.MAP_LOCATION) 8.dp else 10.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(
                            if (currentStep == OrderFormStep.MAP_LOCATION) 6.dp else 8.dp
                        )
                    ) {
                        if (currentStep == OrderFormStep.ITEMS_AND_REVIEW) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (carpets.isNotEmpty()) {
                                        "${FarsiUtils.toFarsiDigits(carpets.size.toString())} تخته • ${FarsiUtils.formatArea(totalArea)}"
                                    } else {
                                        "بدون انتخاب قلم (اختیاری)"
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "جمع کل: ${FarsiUtils.formatPrice(finalPayable)}",
                                    fontSize = 12.5.sp,
                                    color = CleanGreenPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassSecondaryButton(
                                onClick = { handleBackAction() },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                if (currentStep != OrderFormStep.CUSTOMER) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("مرحله قبل", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                } else {
                                    Text("انصراف", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                            }

                            when (currentStep) {
                                OrderFormStep.CUSTOMER -> {
                                    GlassOrangeButton(
                                        onClick = { validateStep1AndAdvance(OrderFormStep.MAP_LOCATION) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(2f)
                                            .height(48.dp)
                                            .testTag("order_step1_next_button")
                                    ) {
                                        Text("ادامه: انتخاب روی نقشه", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                }

                                OrderFormStep.MAP_LOCATION -> {
                                    GlassOrangeButton(
                                        onClick = { validateStep1AndAdvance(OrderFormStep.ITEMS_AND_REVIEW) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(2f)
                                            .height(48.dp)
                                            .testTag("order_step2_next_button")
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("تأیید موقعیت و ادامه", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
                                    }
                                }

                                OrderFormStep.ITEMS_AND_REVIEW -> {
                                    GlassOrangeButton(
                                        onClick = { submitFinalOrder() },
                                        enabled = !isSaving,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(2f)
                                            .height(48.dp)
                                            .testTag("submit_order_button")
                                    ) {
                                        if (isSaving) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = when {
                                                    editingOrder != null -> "ذخیره تغییرات"
                                                    prefillVoice != null -> "تأیید نهایی و ثبت سفارش"
                                                    else -> "ثبت و ارسال سفارش"
                                                },
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (currentStep == OrderFormStep.MAP_LOCATION) {
                            GlassSecondaryButton(
                                onClick = { skipMapStepAndContinue() },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("order_step2_skip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "رد کردن مرحله دوم (بدون تعیین مختصات)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun OrderFormStepIndicatorRow(
    currentStep: OrderFormStep,
    isMapCompleted: Boolean,
    onSelectStep: (OrderFormStep) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OrderFormStep.entries.forEach { step ->
            val isActive = step == currentStep
            val isCompleted = step.stepIndex < currentStep.stepIndex ||
                (step == OrderFormStep.MAP_LOCATION && isMapCompleted && !isActive)

            val containerColor = when {
                isActive -> Color.White
                isCompleted -> CleanGreenPrimary.copy(alpha = 0.9f)
                else -> Color.White.copy(alpha = 0.14f)
            }
            val contentColor = when {
                isActive -> PurpleSolidPrimary
                else -> Color.White
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = containerColor,
                border = if (isActive) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectStep(step) }
                    .let {
                        if (step == OrderFormStep.MAP_LOCATION) it.testTag("open_neshan_picker_button") else it
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(
                                if (isActive) PurpleSolidPrimary.copy(alpha = 0.14f)
                                else Color.White.copy(alpha = 0.22f)
                            )
                    ) {
                        if (isCompleted && !isActive) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        } else {
                            Text(
                                text = FarsiUtils.toFarsiDigits((step.stepIndex + 1).toString()),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = contentColor
                            )
                        }
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = step.shortTitle,
                        fontSize = 10.5.sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
