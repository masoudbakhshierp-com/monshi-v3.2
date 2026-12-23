package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.VoiceOrderPrefill
import com.example.call.CallerOrderPrefill
import com.example.data.model.Order
import com.example.data.model.SettlementStatus
import com.example.data.model.WashStage
import com.example.ui.components.GlassDangerButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.OrderFormScreen
import com.example.ui.components.PostCallSmsSettingsDialog
import com.example.ui.components.SupabaseConfigDialog
import com.example.ui.theme.*
import com.example.ui.viewmodel.ManagerUiState
import com.example.ui.viewmodel.ManagerViewModel
import com.example.utils.FarsiUtils
import com.example.utils.WashingEntryAlertManager

private data class OrderFormRequest(
    val editingOrder: Order? = null,
    val callerPrefill: CallerOrderPrefill? = null,
    val voicePrefill: VoiceOrderPrefill? = null
)

private enum class ManagerTab(
    val label: String,
    val icon: ImageVector,
    val testTagName: String
) {
    ORDERS("سفارشات", Icons.AutoMirrored.Filled.ReceiptLong, "nav_tab_orders"),
    COLLECTION("جمع‌آوری", Icons.Default.LocalShipping, "nav_tab_collection"),
    WASHING("شست‌وشو", Icons.Default.LocalLaundryService, "nav_tab_washing"),
    DISTRIBUTION("توزیع", Icons.Default.Inventory2, "nav_tab_distribution"),
    SETTLEMENTS("تسویه", Icons.Default.AccountBalanceWallet, "nav_tab_settlements"),
    CHAT("چت راننده", Icons.AutoMirrored.Filled.Chat, "nav_tab_chat")
}

@Composable
fun MainManagerScreen(viewModel: ManagerViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeOrderFormRequest by remember { mutableStateOf<OrderFormRequest?>(null) }
    var reopenVoiceAssistantNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(uiState.toastMessage) {
        val msg = uiState.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(uiState.errorMessage, uiState.isLoggedIn, activeOrderFormRequest) {
        val err = uiState.errorMessage
        if (!err.isNullOrBlank() && uiState.isLoggedIn && activeOrderFormRequest == null) {
            snackbarHostState.showSnackbar(err, duration = SnackbarDuration.Long)
            viewModel.clearError()
        }
    }

    if (!uiState.isLoggedIn) {
        var showPanelConnectionEditor by remember { mutableStateOf(false) }
        val isPanelReady = uiState.isServerConfigured && uiState.panelUrl.isNotBlank()
        val showPanelConnectionPage = !isPanelReady || showPanelConnectionEditor

        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = showPanelConnectionPage,
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 6 })
                        .togetherWith(fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { -it / 6 })
                },
                label = "preLoginOnboardingFlow"
            ) { onPanelStep ->
                if (onPanelStep) {
                    PanelConnectionScreen(
                        initialPanelUrl = uiState.panelUrl,
                        currentSupabaseHost = uiState.supabaseHost,
                        isServerConfigured = isPanelReady,
                        isConnecting = uiState.isTestingConnection,
                        testResult = uiState.connectionTestResult,
                        canNavigateBack = isPanelReady,
                        onBackToLogin = {
                            viewModel.clearConnectionTestResult()
                            showPanelConnectionEditor = false
                        },
                        onTestPanelConnection = viewModel::testPanelConnection,
                        onConnectAndSavePanel = { url ->
                            viewModel.connectAndSavePanel(url) {
                                showPanelConnectionEditor = false
                            }
                        }
                    )
                } else {
                    ManagerLoginScreen(
                        initialEmail = uiState.managerEmail,
                        panelUrl = uiState.panelUrl,
                        supabaseHost = uiState.supabaseHost,
                        isServerConfigured = uiState.isServerConfigured,
                        isLoading = uiState.isLoading,
                        errorMessage = uiState.errorMessage,
                        onSignIn = viewModel::signIn,
                        onOpenPanelConnection = {
                            viewModel.clearConnectionTestResult()
                            showPanelConnectionEditor = true
                        }
                    )
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp)
            )
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentTab by remember { mutableStateOf(ManagerTab.ORDERS) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showNotesAndSketches by remember { mutableStateOf(false) }
    var showSupabaseConfig by remember { mutableStateOf(false) }
    var showPostCallSmsSettings by remember { mutableStateOf(false) }
    var showVoiceAiSettings by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setForegroundState(true)
                Lifecycle.Event.ON_STOP -> viewModel.setForegroundState(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.setForegroundState(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var hasNotificationsPerm by remember {
        mutableStateOf(WashingEntryAlertManager.hasNotificationPermission(context))
    }
    var hasOverlayPerm by remember {
        mutableStateOf(com.example.call.IncomingCallerOverlayManager.canDrawOverlays(context))
    }
    var hasCallDetectPerm by remember {
        mutableStateOf(com.example.call.PostCallSmsManager.hasCallDetectionPermissions(context))
    }
    var hasContactsPerm by remember {
        mutableStateOf(com.example.call.PostCallSmsManager.hasReadContactsPermission(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val resumeObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationsPerm = WashingEntryAlertManager.hasNotificationPermission(context)
                hasOverlayPerm = com.example.call.IncomingCallerOverlayManager.canDrawOverlays(context)
                hasCallDetectPerm = com.example.call.PostCallSmsManager.hasCallDetectionPermissions(context)
                hasContactsPerm = com.example.call.PostCallSmsManager.hasReadContactsPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(resumeObserver)
        onDispose { lifecycleOwner.lifecycle.removeObserver(resumeObserver) }
    }

    var promptedNotifOnce by remember { mutableStateOf(false) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationsPerm = granted || WashingEntryAlertManager.hasNotificationPermission(context)
    }
    val callDetectPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasCallDetectPerm = com.example.call.PostCallSmsManager.hasCallDetectionPermissions(context)
    }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPerm = granted || com.example.call.PostCallSmsManager.hasReadContactsPermission(context)
    }

    LaunchedEffect(uiState.isLoggedIn, uiState.isWashingAlertEnabled, uiState.isSettlementAlertEnabled) {
        if (uiState.isLoggedIn &&
            (uiState.isWashingAlertEnabled || uiState.isSettlementAlertEnabled) &&
            !promptedNotifOnce &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WashingEntryAlertManager.hasNotificationPermission(context)
        ) {
            promptedNotifOnce = true
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(uiState.pendingOpenWashingMenu) {
        if (uiState.pendingOpenWashingMenu) {
            showNotesAndSketches = false
            showSettingsScreen = false
            currentTab = ManagerTab.WASHING
            viewModel.consumePendingOpenWashingMenu()
        }
    }

    LaunchedEffect(uiState.pendingOpenSettlementMenu) {
        if (uiState.pendingOpenSettlementMenu) {
            showNotesAndSketches = false
            showSettingsScreen = false
            currentTab = ManagerTab.SETTLEMENTS
            viewModel.consumePendingOpenSettlementMenu()
        }
    }

    LaunchedEffect(uiState.pendingCallerOrderPrefill) {
        if (uiState.pendingCallerOrderPrefill != null) {
            showNotesAndSketches = false
            showSettingsScreen = false
            currentTab = ManagerTab.ORDERS
        }
    }

    LaunchedEffect(uiState.pendingCallerOrderSearchPhone) {
        if (!uiState.pendingCallerOrderSearchPhone.isNullOrBlank()) {
            showNotesAndSketches = false
            showSettingsScreen = false
            currentTab = ManagerTab.ORDERS
        }
    }

    BackHandler(enabled = currentTab != ManagerTab.ORDERS && activeOrderFormRequest == null) {
        currentTab = ManagerTab.ORDERS
    }

    LaunchedEffect(currentTab) {
        if (currentTab == ManagerTab.WASHING ||
            currentTab == ManagerTab.COLLECTION ||
            currentTab == ManagerTab.DISTRIBUTION ||
            currentTab == ManagerTab.SETTLEMENTS
        ) {
            viewModel.refreshIfStale(5_000L)
        }
    }

    LaunchedEffect(currentTab, uiState.washingEntryAlertBanner) {
        if (currentTab == ManagerTab.WASHING && uiState.washingEntryAlertBanner != null) {
            viewModel.dismissWashingEntryAlertBanner()
        }
    }

    LaunchedEffect(currentTab, uiState.settlementEntryAlertBanner) {
        if (currentTab == ManagerTab.SETTLEMENTS && uiState.settlementEntryAlertBanner != null) {
            viewModel.dismissSettlementEntryAlertBanner()
        }
    }

    val pendingCollectionBadge = remember(uiState.orders) {
        uiState.orders.count { it.stage == WashStage.REGISTERED }
    }
    val readyDistributionBadge = remember(uiState.orders) {
        uiState.orders.count { it.stage == WashStage.READY_FOR_DELIVERY }
    }
    val pendingSettlementBadge = remember(uiState.settlements, uiState.referredSettlementIds) {
        uiState.settlements.count {
            it.status == SettlementStatus.PENDING_APPROVAL && it.id !in uiState.referredSettlementIds
        }
    }
    val totalDriverMessagesCount = remember(uiState.chatMessages) {
        uiState.chatMessages.count { !it.isFromOffice }
    }
    var seenDriverMessagesCount by remember { mutableStateOf(0) }
    LaunchedEffect(currentTab, totalDriverMessagesCount) {
        if (currentTab == ManagerTab.CHAT) {
            seenDriverMessagesCount = totalDriverMessagesCount
        }
    }
    val unreadChatBadge = if (currentTab == ManagerTab.CHAT) 0 else (totalDriverMessagesCount - seenDriverMessagesCount).coerceAtLeast(0)

    if (showSupabaseConfig) {
        SupabaseConfigDialog(
            initialPanelUrl = uiState.panelUrl,
            currentSupabaseHost = uiState.supabaseHost,
            isConnecting = uiState.isTestingConnection,
            testResult = uiState.connectionTestResult,
            onDismiss = {
                viewModel.clearConnectionTestResult()
                showSupabaseConfig = false
            },
            onTestPanelConnection = viewModel::testPanelConnection,
            onConnectAndSavePanel = { url ->
                viewModel.connectAndSavePanel(url) {
                    showSupabaseConfig = false
                }
            }
        )
    }

    if (showPostCallSmsSettings) {
        PostCallSmsSettingsDialog(
            workshopName = uiState.workshop.name,
            panelUrl = uiState.panelUrl,
            onSaved = {
                showPostCallSmsSettings = false
            },
            onDismiss = {
                showPostCallSmsSettings = false
            },
            onOpenPanelConfig = {
                showPostCallSmsSettings = false
                showSupabaseConfig = true
            }
        )
    }

    if (showVoiceAiSettings) {
        com.example.ui.components.VoiceAiSettingsDialog(
            currentMode = uiState.voiceEngineMode,
            currentBaseUrl = uiState.voiceCustomBaseUrl,
            currentApiKey = uiState.voiceCustomApiKey,
            currentChatModel = uiState.voiceCustomChatModel,
            currentAudioModel = uiState.voiceCustomAudioModel,
            isTestingConnection = uiState.isTestingVoiceGateway,
            testResult = uiState.voiceGatewayTestResult,
            onClearTestResult = viewModel::clearVoiceGatewayTestResult,
            onTestGateway = viewModel::testVoiceGatewayConnection,
            onSave = { mode, url, key, chatModel, audioModel ->
                viewModel.saveVoiceGatewayConfig(mode, url, key, chatModel, audioModel)
                showVoiceAiSettings = false
            },
            onDismiss = {
                viewModel.clearVoiceGatewayTestResult()
                showVoiceAiSettings = false
            }
        )
    }

    if (showLogoutConfirm) {
        val pendingCount = uiState.pendingSyncQueue.size
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = DarkSurfaceElevated,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("خروج از حساب مدیریت", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    if (pendingCount > 0) {
                        "آیا مایلید از پنل مدیریت (${uiState.managerEmail}) خارج شوید؟ توجه: ${FarsiUtils.toFarsiDigits(pendingCount.toString())} عملیات در صف همگام‌سازی هنوز به سرور ارسال نشده‌اند و با خروج پاک خواهند شد."
                    } else {
                        "آیا مایلید از پنل مدیریت (${uiState.managerEmail}) خارج شوید؟"
                    }
                )
            },
            confirmButton = {
                GlassDangerButton(
                    onClick = {
                        showLogoutConfirm = false
                        showNotesAndSketches = false
                        showSettingsScreen = false
                        viewModel.signOut()
                    }
                ) {
                    Text("خروج", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                GlassSecondaryButton(onClick = { showLogoutConfirm = false }) {
                    Text("انصراف", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showNotesAndSketches) {
        NotesSketchesScreen(
            onBack = { showNotesAndSketches = false }
        )
        return
    }

    if (showSettingsScreen) {
        SettingsScreen(
            uiState = uiState,
            hasNotificationsPermission = hasNotificationsPerm,
            hasOverlayPermission = hasOverlayPerm,
            hasCallDetectionPermission = hasCallDetectPerm,
            hasContactsPermission = hasContactsPerm,
            snackbarHostState = snackbarHostState,
            onBack = { showSettingsScreen = false },
            onFlushSyncQueueNow = viewModel::flushSyncQueueNow,
            onRemovePendingSyncItem = viewModel::removePendingSyncItem,
            onToggleWashingAlert = {
                val willEnable = !uiState.isWashingAlertEnabled
                viewModel.toggleWashingAlert()
                if (willEnable &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !WashingEntryAlertManager.hasNotificationPermission(context)
                ) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onToggleSettlementAlert = {
                val willEnable = !uiState.isSettlementAlertEnabled
                viewModel.toggleSettlementAlert()
                if (willEnable &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !WashingEntryAlertManager.hasNotificationPermission(context)
                ) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onToggleCallerOverlay = viewModel::toggleCallerOverlay,
            onToggleCallerOverlayUnknown = viewModel::toggleCallerOverlayShowUnknown,
            onRequestOverlayPermission = {
                com.example.call.IncomingCallerOverlayManager.openOverlayPermissionSettings(context)
            },
            onRequestCallDetectionPermission = {
                callDetectPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_CALL_LOG
                    )
                )
            },
            onRequestContactsPermission = {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            },
            onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onSelectThemeMode = viewModel::setThemeMode,
            onOpenPostCallSmsSettings = { showPostCallSmsSettings = true },
            onOpenVoiceAiSettings = { showVoiceAiSettings = true },
            onOpenNotesAndSketches = { showNotesAndSketches = true },
            onOpenPanelConfig = { showSupabaseConfig = true },
            onLogoutClick = { showLogoutConfirm = true }
        )
        return
    }

    val warehouseWashingBadge = remember(uiState.orders) {
        uiState.orders.count { it.stage.isWashingWarehouseEntry }
    }

    fun badgeForTab(tab: ManagerTab): Int = when (tab) {
        ManagerTab.ORDERS -> 0
        ManagerTab.COLLECTION -> pendingCollectionBadge
        ManagerTab.WASHING -> warehouseWashingBadge
        ManagerTab.DISTRIBUTION -> readyDistributionBadge
        ManagerTab.SETTLEMENTS -> pendingSettlementBadge
        ManagerTab.CHAT -> unreadChatBadge
    }

    if (uiState.subscriptionLocked) {
        SubscriptionLockedScreen(
            message = uiState.subscriptionMessage,
            isChecking = uiState.isSyncing,
            onRecheck = viewModel::refreshAll,
            onLogout = { showLogoutConfirm = true }
        )
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ModernAppBackgroundGradient)
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    ManagerTopHeader(
                        uiState = uiState,
                        onRefresh = viewModel::refreshAll,
                        onOpenSettings = { showSettingsScreen = true },
                        onFlushSyncQueue = viewModel::flushSyncQueueNow,
                        onOpenConfig = { showSupabaseConfig = true }
                    )

                    val washingAlert = uiState.washingEntryAlertBanner
                    if (washingAlert != null) {
                        Surface(
                            color = Color.Transparent,
                            contentColor = Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ModernPrimaryButtonGradient)
                                .clickable {
                                    currentTab = ManagerTab.WASHING
                                    viewModel.dismissWashingEntryAlertBanner()
                                }
                                .testTag("washing_entry_alert_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = washingAlert.title,
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = washingAlert.subtitle,
                                            color = Color(0xFFFFEDD5),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.White.copy(alpha = 0.22f),
                                        contentColor = Color.White
                                    ) {
                                        Text(
                                            text = "مشاهده",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = viewModel::dismissWashingEntryAlertBanner,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "بستن اعلان",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val settlementAlert = uiState.settlementEntryAlertBanner
                    if (settlementAlert != null) {
                        Surface(
                            color = Color.Transparent,
                            contentColor = Color.White,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ModernPrimaryButtonGradient)
                                .clickable {
                                    currentTab = ManagerTab.SETTLEMENTS
                                    viewModel.dismissSettlementEntryAlertBanner()
                                }
                                .testTag("settlement_entry_alert_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = settlementAlert.title,
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = settlementAlert.subtitle,
                                            color = Color(0xFFFFEDD5),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.White.copy(alpha = 0.22f),
                                        contentColor = Color.White
                                    ) {
                                        Text(
                                            text = "مشاهده",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = viewModel::dismissSettlementEntryAlertBanner,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "بستن اعلان",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ModernBottomNavGradient)
                    ) {
                        HorizontalDivider(color = GlassCardBorderColor, thickness = 1.dp)
                        NavigationBar(
                            containerColor = Color.Transparent,
                            tonalElevation = 0.dp,
                            windowInsets = NavigationBarDefaults.windowInsets
                        ) {
                            ManagerTab.entries.forEach { tab ->
                                val badge = badgeForTab(tab)
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = {
                                        currentTab = tab
                                        if (tab == ManagerTab.WASHING) {
                                            viewModel.dismissWashingEntryAlertBanner()
                                        } else if (tab == ManagerTab.SETTLEMENTS) {
                                            viewModel.dismissSettlementEntryAlertBanner()
                                        }
                                    },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (badge > 0) {
                                                    Badge(containerColor = CleanOrangeAccent, contentColor = Color.White) {
                                                        Text(FarsiUtils.toFarsiDigits(badge.toString()), fontSize = 10.sp)
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontSize = 10.sp,
                                            fontWeight = if (currentTab == tab) FontWeight.ExtraBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = CleanGreenPrimary,
                                        selectedTextColor = CleanGreenPrimary,
                                        indicatorColor = CleanGreenPrimaryLight
                                    ),
                                    modifier = Modifier.testTag(tab.testTagName)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .then(
                        if (useNavRail) {
                            Modifier
                                .windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(
                                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                                    )
                                )
                                .consumeWindowInsets(WindowInsets.safeDrawing)
                        } else {
                            Modifier
                        }
                    )
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxHeight()
                            .background(ModernBottomNavGradient)
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ManagerTab.entries.forEach { tab ->
                            val badge = badgeForTab(tab)
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = {
                                    currentTab = tab
                                    if (tab == ManagerTab.WASHING) {
                                        viewModel.dismissWashingEntryAlertBanner()
                                    } else if (tab == ManagerTab.SETTLEMENTS) {
                                        viewModel.dismissSettlementEntryAlertBanner()
                                    }
                                },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badge > 0) {
                                                Badge(containerColor = CleanOrangeAccent, contentColor = Color.White) {
                                                    Text(FarsiUtils.toFarsiDigits(badge.toString()), fontSize = 10.sp)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (currentTab == tab) FontWeight.ExtraBold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CleanGreenPrimary,
                                    selectedTextColor = CleanGreenPrimary,
                                    indicatorColor = CleanGreenPrimaryLight
                                ),
                                modifier = Modifier.testTag(tab.testTagName)
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (currentTab) {
                        ManagerTab.ORDERS -> OrdersManagementScreen(
                            orders = uiState.orders,
                            drivers = uiState.drivers,
                            customers = uiState.customers,
                            tariffs = uiState.tariffs,
                            workshop = uiState.workshop,
                            neshanCandidates = uiState.neshanCandidates,
                            isSearchingNeshan = uiState.isSearchingNeshan,
                            neshanSearchError = uiState.neshanSearchError,
                            neshanAiAddressState = uiState.neshanAiAddressState,
                            isLoading = uiState.isLoading,
                            errorMessage = uiState.errorMessage,
                            neshanApiKey = viewModel.getNeshanApiKey(),
                            onSearchNeshan = { term, lat, lng -> viewModel.searchNeshan(term, lat, lng) },
                            onClearNeshanSearch = viewModel::clearNeshanCandidates,
                            onAnalyzeAddressWithAi = { addr, lat, lng -> viewModel.analyzeStep1AddressWithAi(addr, lat, lng) },
                            onClearAiAddressAnalysis = viewModel::clearAiAddressAnalysis,
                            onReverseGeocode = viewModel::reverseGeocode,
                            onClearError = viewModel::clearError,
                            onSaveOrder = viewModel::saveOrder,
                            onDeleteOrder = viewModel::deleteOrder,
                            pendingCallerOrderPrefill = uiState.pendingCallerOrderPrefill,
                            onConsumeCallerOrderPrefill = viewModel::consumePendingCallerOrderPrefill,
                            pendingCallerOrderSearchPhone = uiState.pendingCallerOrderSearchPhone,
                            onConsumeCallerOrderSearchPhone = viewModel::consumePendingCallerOrderSearchPhone,
                            voiceOrderUiState = uiState.voiceOrderUiState,
                            pendingVoiceOrderPrefill = uiState.pendingVoiceOrderPrefill,
                            voiceEngineMode = uiState.voiceEngineMode,
                            hasVoiceCustomGateway = uiState.voiceCustomBaseUrl.isNotBlank() && uiState.voiceCustomApiKey.isNotBlank(),
                            onAnalyzeVoiceAudio = viewModel::analyzeVoiceOrderAudio,
                            onAnalyzeVoiceText = viewModel::analyzeVoiceOrderText,
                            onOpenVoiceSettings = { showVoiceAiSettings = true },
                            onResetVoiceOrderUi = viewModel::resetVoiceOrderUi,
                            onConsumePendingVoiceOrderPrefill = viewModel::consumePendingVoiceOrderPrefill,
                            reopenVoiceAssistantNonce = reopenVoiceAssistantNonce,
                            onOpenOrderForm = { editOrd, callerPre, voicePre ->
                                viewModel.clearError()
                                activeOrderFormRequest = OrderFormRequest(
                                    editingOrder = editOrd,
                                    callerPrefill = if (editOrd == null) callerPre else null,
                                    voicePrefill = if (editOrd == null) voicePre else null
                                )
                            }
                        )

                        ManagerTab.COLLECTION -> CollectionMenuScreen(
                            orders = uiState.orders,
                            drivers = uiState.drivers,
                            neshanApiKey = viewModel.getNeshanApiKey(),
                            workshopLat = uiState.workshop.lat,
                            workshopLng = uiState.workshop.lng,
                            isAppOffline = !uiState.isOnline || uiState.isManualOfflineMode,
                            onDeleteOrder = viewModel::deleteOrder,
                            onSendChat = { driver, text -> viewModel.sendChatMessage(driver, text) },
                            onUpdateOrderLocation = { order, lat, lng -> viewModel.updateOrderLocation(order, lat, lng) },
                            neshanCandidates = uiState.neshanCandidates,
                            isSearchingNeshan = uiState.isSearchingNeshan,
                            neshanSearchError = uiState.neshanSearchError,
                            onSearchNeshan = { term, lat, lng -> viewModel.searchNeshan(term, lat, lng) },
                            onClearNeshanSearch = viewModel::clearNeshanCandidates,
                            onReverseGeocode = viewModel::reverseGeocode,
                            onAssignDriver = { order, driver ->
                                viewModel.assignOrderToDriver(order, driver, WashStage.PICKUP_ASSIGNED)
                            },
                            onBatchAssignDrivers = { ordersList, driver ->
                                viewModel.assignOrdersBatchToDriver(ordersList, driver, WashStage.PICKUP_ASSIGNED)
                            },
                            onUnassignDriver = { order ->
                                viewModel.unassignDriver(order, WashStage.REGISTERED)
                            },
                            onMarkCollected = { order ->
                                viewModel.updateOrderStage(order, WashStage.COLLECTED)
                            }
                        )

                        ManagerTab.WASHING -> WashingMenuScreen(
                            orders = uiState.orders,
                            onAdvanceStage = { order, stage -> viewModel.updateOrderStage(order, stage) },
                            isSyncing = uiState.isSyncing,
                            lastSyncedTimeLabel = uiState.lastSyncedTimeLabel,
                            onRefresh = viewModel::refreshAll
                        )

                        ManagerTab.DISTRIBUTION -> DistributionMenuScreen(
                            orders = uiState.orders,
                            drivers = uiState.drivers,
                            neshanApiKey = viewModel.getNeshanApiKey(),
                            workshopLat = uiState.workshop.lat,
                            workshopLng = uiState.workshop.lng,
                            isAppOffline = !uiState.isOnline || uiState.isManualOfflineMode,
                            onDeleteOrder = viewModel::deleteOrder,
                            onSendChat = { driver, text -> viewModel.sendChatMessage(driver, text) },
                            onUpdateOrderLocation = { order, lat, lng -> viewModel.updateOrderLocation(order, lat, lng) },
                            neshanCandidates = uiState.neshanCandidates,
                            isSearchingNeshan = uiState.isSearchingNeshan,
                            neshanSearchError = uiState.neshanSearchError,
                            onSearchNeshan = { term, lat, lng -> viewModel.searchNeshan(term, lat, lng) },
                            onClearNeshanSearch = viewModel::clearNeshanCandidates,
                            onReverseGeocode = viewModel::reverseGeocode,
                            onAssignDriverForDelivery = { order, driver ->
                                viewModel.assignOrderToDriver(order, driver, WashStage.OUT_FOR_DELIVERY)
                            },
                            onBatchAssignForDelivery = { ordersList, driver ->
                                viewModel.assignOrdersBatchToDriver(ordersList, driver, WashStage.OUT_FOR_DELIVERY)
                            },
                            onUnassignDriver = { order ->
                                viewModel.unassignDriver(order, WashStage.READY_FOR_DELIVERY)
                            },
                            onMarkReadyForDelivery = { order ->
                                viewModel.updateOrderStage(order, WashStage.READY_FOR_DELIVERY)
                            },
                            onMarkDelivered = { order ->
                                viewModel.updateOrderStage(order, WashStage.DELIVERED)
                            }
                        )

                        ManagerTab.SETTLEMENTS -> DriverSettlementScreen(
                            settlements = uiState.settlements,
                            orders = uiState.orders,
                            drivers = uiState.drivers,
                            referredSettlementIds = uiState.referredSettlementIds,
                            panelUrl = uiState.panelUrl,
                            workshopPanelBaseUrl = uiState.workshop.panelBaseUrl,
                            isSyncing = uiState.isSyncing,
                            onRefresh = viewModel::refreshAll,
                            onApproveSettlement = viewModel::approveSettlement,
                            onReferToManager = viewModel::referSettlementToManager
                        )

                        ManagerTab.CHAT -> DriverChatScreen(
                            drivers = uiState.drivers,
                            orders = uiState.orders,
                            messages = uiState.chatMessages,
                            isSending = uiState.isSendingChat,
                            onRefreshChat = viewModel::refreshChatMessages,
                            onSendMessage = viewModel::sendChatMessage,
                            workshopLat = uiState.workshop.lat,
                            workshopLng = uiState.workshop.lng,
                            workshopName = uiState.workshop.name,
                            neshanApiKey = viewModel.getNeshanApiKey(),
                            isRefreshingLiveLocations = uiState.isRefreshingLiveLocations,
                            liveLocationsLastUpdatedLabel = uiState.liveLocationsLastUpdatedLabel,
                            liveLocationsError = uiState.liveLocationsError,
                            onRefreshLiveLocations = { viewModel.refreshDriverLiveLocations(silent = true) }
                        )
                    }
                }
            }
        }

        val formRequest = activeOrderFormRequest
        if (formRequest != null) {
            OrderFormScreen(
                editingOrder = formRequest.editingOrder,
                prefillCaller = formRequest.callerPrefill,
                prefillVoice = formRequest.voicePrefill,
                onRetakeVoiceOrder = if (formRequest.editingOrder == null && formRequest.voicePrefill != null) {
                    {
                        activeOrderFormRequest = null
                        reopenVoiceAssistantNonce++
                    }
                } else {
                    null
                },
                workshop = uiState.workshop,
                tariffs = uiState.tariffs,
                customers = uiState.customers,
                drivers = uiState.drivers,
                neshanCandidates = uiState.neshanCandidates,
                isSearchingNeshan = uiState.isSearchingNeshan,
                neshanSearchError = uiState.neshanSearchError,
                aiAddressState = uiState.neshanAiAddressState,
                isSaving = uiState.isLoading,
                submitError = uiState.errorMessage,
                neshanApiKey = viewModel.getNeshanApiKey(),
                useSafeDrawingInsets = true,
                onSearchNeshan = { term, lat, lng -> viewModel.searchNeshan(term, lat, lng) },
                onClearNeshanSearch = viewModel::clearNeshanCandidates,
                onAnalyzeAddressWithAi = { addr, lat, lng -> viewModel.analyzeStep1AddressWithAi(addr, lat, lng) },
                onClearAiAddressAnalysis = viewModel::clearAiAddressAnalysis,
                onReverseGeocode = viewModel::reverseGeocode,
                onClearSubmitError = viewModel::clearError,
                onDismiss = {
                    viewModel.clearError()
                    viewModel.clearAiAddressAnalysis()
                    activeOrderFormRequest = null
                },
                onSubmit = { cName, cPhone, cAddr, lat, lng, carpets, pDate, dDate, disc, dep, pm, notes, drv, sub ->
                    viewModel.saveOrder(
                        formRequest.editingOrder,
                        cName, cPhone, cAddr, lat, lng, carpets, pDate, dDate, disc, dep, pm, notes, drv, sub
                    ) {
                        activeOrderFormRequest = null
                    }
                }
            )
        }
    }
}

@Composable
private fun ManagerTopHeader(
    uiState: ManagerUiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onFlushSyncQueue: () -> Unit,
    onOpenConfig: () -> Unit
) {
    val panelHost = remember(uiState.panelUrl) {
        uiState.panelUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .ifBlank { "تنظیم نشده" }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(ModernHeaderGradient)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 960.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: Full Workshop Title + Sync & Settings Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = uiState.workshop.name,
                    color = Color.White,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    HeaderActionIconButton(
                        onClick = onRefresh,
                        enabled = !uiState.isSyncing && !uiState.isFlushingSyncQueue,
                        testTagName = "header_refresh_button"
                    ) {
                        if (uiState.isSyncing || uiState.isFlushingSyncQueue) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Default.Sync,
                                contentDescription = "بروزرسانی و همگام‌سازی",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    HeaderActionIconButton(
                        onClick = onOpenSettings,
                        testTagName = "header_settings_button"
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "منوی تنظیمات",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            if (uiState.pendingSyncQueue.isNotEmpty() || uiState.isManualOfflineMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF59E0B))
                                )
                            }
                        }
                    }
                }
            }

            // Row 2: Clean Full-Width Glass Status & Active Panel Bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.12f),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                uiState.isManualOfflineMode -> Color(0x4DF97316)
                                uiState.isOnline -> Color(0x3810B981)
                                else -> Color(0x4DF43F5E)
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    uiState.isManualOfflineMode -> Color(0x99FDBA74)
                                    uiState.isOnline -> Color(0x8834D399)
                                    else -> Color(0x99FDA4AF)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                uiState.isManualOfflineMode -> Color(0xFFFDBA74)
                                                uiState.isOnline -> Color(0xFF34D399)
                                                else -> Color(0xFFFDA4AF)
                                            }
                                        )
                                )
                                Text(
                                    text = when {
                                        uiState.isManualOfflineMode -> "حالت آفلاین"
                                        uiState.isOnline -> "آنلاین"
                                        else -> "آفلاین"
                                    },
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (uiState.pendingSyncQueue.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0x4DF97316),
                                border = BorderStroke(1.dp, Color(0x99FDBA74)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (uiState.isOnline && !uiState.isManualOfflineMode) {
                                            onFlushSyncQueue()
                                        } else {
                                            onOpenSettings()
                                        }
                                    }
                                    .testTag("header_sync_queue_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudUpload,
                                        contentDescription = "صف همگام‌سازی",
                                        tint = Color(0xFFFFEDD5),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "صف: ${FarsiUtils.toFarsiDigits(uiState.pendingSyncQueue.size.toString())}",
                                        color = Color.White,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "منشی هوشمند",
                                color = HeaderSubtitleColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenConfig)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = HeaderSubtitleColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = panelHost,
                            color = Color(0xFFF5F3FF),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderActionIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    testTagName: String,
    content: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        Surface(
            shape = RoundedCornerShape(11.dp),
            color = Color.White.copy(alpha = 0.16f),
            contentColor = Color.White,
            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f)),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
    }
}

@Composable
private fun SubscriptionLockedScreen(
    message: String?,
    isChecking: Boolean,
    onRecheck: () -> Unit,
    onLogout: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ModernAppBackgroundGradient)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = CleanRedError, modifier = Modifier.size(56.dp))
            Text("اشتراک پنل فعال نیست", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            Text(message ?: "اشتراک این قالیشویی منقضی یا تعلیق شده است.", fontSize = 14.sp)
            Text("تا زمان تمدید، ثبت و مشاهده‌ی سفارش‌ها در اپ منشی غیرفعال است.", fontSize = 12.sp)
            Button(onClick = onRecheck, enabled = !isChecking) {
                Text(if (isChecking) "در حال بررسی..." else "بررسی مجدد وضعیت اشتراک")
            }
            TextButton(onClick = onLogout) { Text("خروج از حساب") }
        }
    }
}
