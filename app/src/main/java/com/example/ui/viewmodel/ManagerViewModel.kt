package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.IranOpenAiCompatibleClient
import com.example.ai.NeshanAddressAiAnalyzer
import com.example.ai.NeshanAiAddressUiState
import com.example.ai.OfflinePersianAddressAnalyzer
import com.example.ai.OfflinePersianOrderNlu
import com.example.ai.PersianVoiceOrderMapper
import com.example.ai.PersianVoiceOrderParser
import com.example.ai.VoiceAiPreferences
import com.example.ai.VoiceEngineMode
import com.example.ai.VoiceOrderExtraction
import com.example.ai.VoiceOrderPrefill
import com.example.ai.VoiceOrderUiState
import com.example.call.CustomerCallCache
import com.example.data.WorkshopNameHolder
import com.example.data.local.OfflineDataCache
import com.example.data.local.OfflineSnapshot
import com.example.data.local.OfflineSyncItem
import com.example.data.local.OfflineSyncOpType
import com.example.data.local.OfflineSyncQueue
import com.example.data.model.CarpetItem
import com.example.data.model.ChatMessage
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.NeshanCandidate
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.ServiceTariffItem
import com.example.data.model.SettlementStatus
import com.example.data.model.SmsTemplate
import com.example.data.model.WashStage
import com.example.data.model.WorkshopSettings
import com.example.data.remote.ManagerSupabaseClient
import com.example.data.remote.ManagerSupabaseConfig
import com.example.data.remote.SessionExpiredException
import com.example.data.remote.SupabaseConflictException
import com.example.utils.CallLogHelper
import com.example.utils.DriverChatUtils
import com.example.utils.FarsiUtils
import com.example.utils.FinancialSettlementUtils
import com.example.utils.NetworkMonitor
import com.example.utils.PricingUtils
import com.example.utils.SettlementAlertEvaluation
import com.example.utils.SettlementEntryAlertManager
import com.example.utils.TimestampUtils
import com.example.utils.WashingEntryAlertManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WashingEntryAlertBanner(
    val orderCount: Int,
    val title: String,
    val subtitle: String,
    val nonce: Long = System.currentTimeMillis()
)

data class SettlementEntryAlertBanner(
    val itemCount: Int,
    val title: String,
    val subtitle: String,
    val nonce: Long = System.currentTimeMillis()
)

data class ManagerUiState(
    val isLoggedIn: Boolean = false,
    val managerEmail: String = "admin@yaselectrical.ir",
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    val panelUrl: String = "",
    val invoiceRouteTemplate: String = "",
    val subscriptionLocked: Boolean = false,
    val subscriptionMessage: String? = null,
    val supabaseHost: String = "",
    val isServerConfigured: Boolean = false,
    val isTestingConnection: Boolean = false,
    val connectionTestResult: String? = null,
    val themeMode: ManagerSupabaseConfig.AppThemeMode = ManagerSupabaseConfig.AppThemeMode.SYSTEM,
    val isAutoSyncEnabled: Boolean = true,
    val isManualOfflineMode: Boolean = false,
    val isAutoSyncOnReconnectEnabled: Boolean = true,
    val isFlushingSyncQueue: Boolean = false,
    val pendingSyncQueue: List<OfflineSyncItem> = emptyList(),
    val lastSyncedTimeLabel: String = "",
    val isOnline: Boolean = true,
    val workshop: WorkshopSettings = WorkshopSettings(),
    val orders: List<Order> = emptyList(),
    val drivers: List<Driver> = emptyList(),
    val settlements: List<DriverOfficeSettlement> = emptyList(),
    val tariffs: List<ServiceTariffItem> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val isSendingChat: Boolean = false,
    val isRefreshingLiveLocations: Boolean = false,
    val liveLocationsLastUpdatedLabel: String = "",
    val liveLocationsError: String? = null,
    val neshanCandidates: List<NeshanCandidate> = emptyList(),
    val isSearchingNeshan: Boolean = false,
    val neshanSearchError: String? = null,
    val neshanAiAddressState: NeshanAiAddressUiState = NeshanAiAddressUiState.Idle,
    val isWashingAlertEnabled: Boolean = true,
    val pendingOpenWashingMenu: Boolean = false,
    val washingEntryAlertBanner: WashingEntryAlertBanner? = null,
    val isSettlementAlertEnabled: Boolean = true,
    val pendingOpenSettlementMenu: Boolean = false,
    val settlementEntryAlertBanner: SettlementEntryAlertBanner? = null,
    val referredSettlementIds: Set<String> = emptySet(),
    val isCallerOverlayEnabled: Boolean = true,
    val isCallerOverlayShowUnknown: Boolean = true,
    val pendingCallerOrderPrefill: com.example.call.CallerOrderPrefill? = null,
    val pendingCallerOrderSearchPhone: String? = null,
    val voiceOrderUiState: VoiceOrderUiState = VoiceOrderUiState.Idle,
    val pendingVoiceOrderPrefill: VoiceOrderPrefill? = null,
    val voiceEngineMode: VoiceEngineMode = VoiceEngineMode.OFFLINE_FIRST,
    val voiceCustomBaseUrl: String = "",
    val voiceCustomApiKey: String = "",
    val voiceCustomChatModel: String = VoiceAiPreferences.DEFAULT_CHAT_MODEL,
    val voiceCustomAudioModel: String = VoiceAiPreferences.DEFAULT_AUDIO_MODEL,
    val isTestingVoiceGateway: Boolean = false,
    val voiceGatewayTestResult: String? = null
)

class ManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val config = ManagerSupabaseConfig(application)
    private val client = ManagerSupabaseClient(config)
    private val networkMonitor = NetworkMonitor(application)
    private val voiceAiPrefs = VoiceAiPreferences(application)
    private val iranGatewayClient = IranOpenAiCompatibleClient()
    private val voiceOrderParser = PersianVoiceOrderParser()
    private val neshanAddressAiAnalyzer = NeshanAddressAiAnalyzer()

    companion object {
        const val AUTO_SYNC_INTERVAL_MS = 60_000L
        const val FOREGROUND_RESUME_SYNC_MIN_INTERVAL_MS = 10_000L

        internal fun buildStageTransitionPatch(
            order: Order,
            newStage: WashStage,
            nowIso: String = TimestampUtils.nowIsoUtc()
        ): Pair<JSONObject, Order> {
            val shouldClearAssignedDriver = newStage == WashStage.READY_FOR_DELIVERY ||
                newStage == WashStage.RETURNED_TO_CLEAN_WAREHOUSE ||
                newStage == WashStage.REGISTERED
            val patch = JSONObject().apply {
                put("stage", newStage.wireValue)
                put("updated_at", nowIso)
                if (shouldClearAssignedDriver) {
                    put("driver_id", JSONObject.NULL)
                    put("driver_name", JSONObject.NULL)
                }
            }
            val localUpdated = order.copy(
                stage = newStage,
                driverId = if (shouldClearAssignedDriver) null else order.driverId,
                driverName = if (shouldClearAssignedDriver) null else order.driverName,
                updatedAt = nowIso
            )
            return patch to localUpdated
        }
    }

    private val persistenceMutex = Mutex()

    private var refreshJob: Job? = null
    private var flushQueueJob: Job? = null
    private var retryQueueJob: Job? = null
    private var autoSyncJob: Job? = null
    private var liveLocationsJob: Job? = null
    private var neshanSearchJob: Job? = null
    private var neshanAiAnalysisJob: Job? = null
    private var isAppInForeground: Boolean = true
    private var lastSyncCompletedNanos: Long? = null

    private val initialSession = config.loadSession()
    private val initialPanelUrl = config.getPanelUrl()

    private val _uiState = MutableStateFlow(
        ManagerUiState(
            isLoggedIn = initialSession != null,
            managerEmail = config.getLastEmail(),
            panelUrl = initialPanelUrl,
            invoiceRouteTemplate = config.getInvoiceRouteTemplate(initialPanelUrl),
            supabaseHost = config.getSupabaseHost(),
            isServerConfigured = config.isConfigured(),
            themeMode = config.getThemeMode(),
            isAutoSyncEnabled = true,
            isManualOfflineMode = false,
            isAutoSyncOnReconnectEnabled = true,
            pendingSyncQueue = emptyList(),
            isOnline = networkMonitor.isOnline.value,
            isWashingAlertEnabled = WashingEntryAlertManager.isAlertEnabled(application),
            isSettlementAlertEnabled = SettlementEntryAlertManager.isAlertEnabled(application),
            isCallerOverlayEnabled = com.example.call.IncomingCallerOverlayManager.isOverlayEnabled(application),
            isCallerOverlayShowUnknown = com.example.call.IncomingCallerOverlayManager.isShowForUnknownCallersEnabled(application),
            voiceEngineMode = voiceAiPrefs.getEngineMode(),
            voiceCustomBaseUrl = voiceAiPrefs.getCustomBaseUrl(),
            voiceCustomApiKey = voiceAiPrefs.getCustomApiKey(),
            voiceCustomChatModel = voiceAiPrefs.getCustomChatModel(),
            voiceCustomAudioModel = voiceAiPrefs.getCustomAudioModel()
        )
    )
    val uiState: StateFlow<ManagerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val startupData = withContext(Dispatchers.IO) {
                persistenceMutex.withLock {
                    config.setManualOfflineMode(false)
                    config.setAutoSyncEnabled(true)
                    config.setAutoSyncOnReconnectEnabled(true)
                    val queue = OfflineSyncQueue.getAll(application)
                    val session = config.loadSession()
                    val snapshot = if (session != null) OfflineDataCache.loadSnapshot(application) else null
                    val cachedWorkshop = if (session != null && snapshot == null) {
                        CustomerCallCache.getCachedWorkshopName(application)
                    } else {
                        ""
                    }
                    val fallbackDrivers = if (session != null) {
                        val snapDrivers = snapshot?.drivers.orEmpty()
                        if (snapDrivers.isNotEmpty()) {
                            snapDrivers
                        } else {
                            OfflineDataCache.loadDrivers(application).takeIf { it.isNotEmpty() }
                                ?: CustomerCallCache.getCachedDrivers(application).takeIf { it.isNotEmpty() }
                                ?: OfflineDataCache.deriveDriversFromOrdersAndSettlements(
                                    orders = snapshot?.orders.orEmpty(),
                                    settlements = snapshot?.settlements.orEmpty()
                                )
                        }
                    } else {
                        emptyList()
                    }
                    val referredIds = if (session != null) {
                        SettlementEntryAlertManager.getReferredSettlementIds(application)
                    } else {
                        emptySet()
                    }
                    Pair(queue to snapshot, Triple(cachedWorkshop, referredIds, fallbackDrivers))
                }
            }

            val (queueAndSnapshot, extrasTuple) = startupData
            val (initialQueue, snapshot) = queueAndSnapshot
            val (cachedWorkshop, initialReferredIds, fallbackDrivers) = extrasTuple
            _uiState.update { cur ->
                val withQueue = cur.copy(
                    pendingSyncQueue = initialQueue,
                    referredSettlementIds = initialReferredIds
                )
                if (snapshot != null && cur.isLoggedIn) {
                    val resolvedWsName = snapshot.workshop.name
                    if (!CustomerCallCache.isGenericWorkshopName(resolvedWsName)) {
                        WorkshopNameHolder.current = resolvedWsName
                    }
                    WorkshopNameHolder.supportPhone = snapshot.workshop.phones.firstOrNull().orEmpty()
                    val effectiveDrivers = snapshot.drivers.ifEmpty { fallbackDrivers }
                    withQueue.copy(
                        workshop = snapshot.workshop,
                        orders = snapshot.orders,
                        customers = snapshot.customers,
                        drivers = effectiveDrivers,
                        tariffs = snapshot.tariffs,
                        settlements = snapshot.settlements,
                        chatMessages = DriverChatUtils.enrichMessagesWithDriverNames(snapshot.chatMessages, effectiveDrivers),
                        lastSyncedTimeLabel = snapshot.lastSyncedTimeLabel.ifBlank { withQueue.lastSyncedTimeLabel }
                    )
                } else if (cur.isLoggedIn && (fallbackDrivers.isNotEmpty() || (cachedWorkshop.isNotBlank() && !CustomerCallCache.isGenericWorkshopName(cachedWorkshop)))) {
                    val hasValidWorkshop = cachedWorkshop.isNotBlank() && !CustomerCallCache.isGenericWorkshopName(cachedWorkshop)
                    if (hasValidWorkshop) {
                        WorkshopNameHolder.current = cachedWorkshop
                    }
                    withQueue.copy(
                        workshop = if (hasValidWorkshop) withQueue.workshop.copy(name = cachedWorkshop) else withQueue.workshop,
                        drivers = fallbackDrivers
                    )
                } else {
                    withQueue
                }
            }

            if (_uiState.value.isLoggedIn && _uiState.value.isServerConfigured) {
                val hasInitialQueued = initialQueue.isNotEmpty()
                if (networkMonitor.isOnline.value) {
                    if (hasInitialQueued) {
                        flushSyncQueueInternal(silent = true, triggerRefreshAfter = true)
                    } else {
                        refreshAll()
                    }
                } else if (hasInitialQueued) {
                    schedulePendingQueueRetry()
                }
                restartAutoSyncLoop()
            }

            var wasOnline = networkMonitor.isOnline.value
            kotlinx.coroutines.flow.combine(
                networkMonitor.isOnline,
                networkMonitor.connectivityEpoch
            ) { online, epoch -> online to epoch }.collect { (online, _) ->
                _uiState.update { it.copy(isOnline = online) }
                val cur = _uiState.value
                val justReconnected = online && !wasOnline
                val hasQueued = cur.pendingSyncQueue.isNotEmpty() || withContext(Dispatchers.IO) {
                    OfflineSyncQueue.getAll(getApplication()).isNotEmpty()
                }
                if (online && !cur.isManualOfflineMode && cur.isLoggedIn && cur.isServerConfigured) {
                    if (cur.isAutoSyncOnReconnectEnabled && hasQueued) {
                        flushSyncQueueInternal(silent = true, triggerRefreshAfter = true)
                    } else if (justReconnected && cur.isAutoSyncEnabled && isAppInForeground) {
                        refreshAllInternal(silent = true)
                    }
                }
                wasOnline = online
            }
        }
    }

    private fun canPerformOnlineRequest(): Boolean {
        val onlineNow = networkMonitor.refreshConnectivity()
        if (_uiState.value.isOnline != onlineNow) {
            _uiState.update { it.copy(isOnline = onlineNow) }
        }
        val st = _uiState.value
        return onlineNow && !st.isManualOfflineMode && config.isConfigured() && config.loadSession() != null
    }

    private fun isDeviceOnlineForExternalLookup(): Boolean {
        val onlineNow = networkMonitor.refreshConnectivity()
        if (_uiState.value.isOnline != onlineNow) {
            _uiState.update { it.copy(isOnline = onlineNow) }
        }
        return onlineNow && !_uiState.value.isManualOfflineMode
    }

    private fun isNetworkException(error: Throwable): Boolean {
        var cur: Throwable? = error
        while (cur != null) {
            if (cur is IOException) return true
            val msg = cur.message.orEmpty()
            if (msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("Failed to connect", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true) ||
                msg.contains("timed out", ignoreCase = true) ||
                msg.contains("Network is unreachable", ignoreCase = true) ||
                msg.contains("No route to host", ignoreCase = true) ||
                msg.contains("Connection refused", ignoreCase = true) ||
                msg.contains("broken pipe", ignoreCase = true) ||
                msg.contains("unexpected end of stream", ignoreCase = true) ||
                msg.contains("ECONNREFUSED", ignoreCase = true) ||
                msg.contains("ENETUNREACH", ignoreCase = true) ||
                msg.contains("EHOSTUNREACH", ignoreCase = true) ||
                msg.contains("UnknownHostException", ignoreCase = true) ||
                msg.contains("SocketTimeoutException", ignoreCase = true) ||
                msg.contains("ConnectException", ignoreCase = true) ||
                msg.contains("SocketException", ignoreCase = true) ||
                msg.contains("Software caused connection abort", ignoreCase = true) ||
                msg.contains("Connection reset", ignoreCase = true)
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    private fun persistOfflineSnapshotFromState(state: ManagerUiState = _uiState.value) {
        if (!state.isLoggedIn) return
        val snapshot = OfflineSnapshot(
            workshop = state.workshop,
            orders = state.orders,
            customers = state.customers,
            drivers = state.drivers,
            tariffs = state.tariffs,
            settlements = state.settlements,
            chatMessages = state.chatMessages,
            lastSyncedTimeLabel = state.lastSyncedTimeLabel,
            lastSyncedEpochMs = System.currentTimeMillis()
        )
        viewModelScope.launch(Dispatchers.IO) {
            persistenceMutex.withLock {
                if (!_uiState.value.isLoggedIn) return@withLock
                OfflineDataCache.saveSnapshot(
                    context = getApplication(),
                    snapshot = snapshot
                )
            }
        }
    }

    private fun enqueueOfflineOperation(item: OfflineSyncItem) {
        val updatedQueue = OfflineSyncQueue.enqueue(getApplication(), item)
        val onlineNow = networkMonitor.refreshConnectivity()
        _uiState.update { it.copy(pendingSyncQueue = updatedQueue, isOnline = onlineNow) }
        if (updatedQueue.isNotEmpty() && !_uiState.value.isManualOfflineMode && _uiState.value.isAutoSyncOnReconnectEnabled) {
            schedulePendingQueueRetry()
        }
    }

    private fun schedulePendingQueueRetry() {
        if (retryQueueJob?.isActive == true) return
        retryQueueJob = viewModelScope.launch {
            val delaysMs = longArrayOf(2_500L, 5_000L, 10_000L, 20_000L)
            var idx = 0
            while (isActive) {
                val waitMs = delaysMs[idx.coerceAtMost(delaysMs.lastIndex)]
                idx++
                delay(waitMs)
                val st = _uiState.value
                val queue = OfflineSyncQueue.getAll(getApplication())
                if (queue.isEmpty() || !st.isLoggedIn || !st.isServerConfigured || st.isManualOfflineMode || !st.isAutoSyncOnReconnectEnabled) {
                    break
                }
                val onlineNow = networkMonitor.refreshConnectivity()
                if (st.isOnline != onlineNow) {
                    _uiState.update { it.copy(isOnline = onlineNow) }
                }
                if (onlineNow && flushQueueJob?.isActive != true) {
                    flushSyncQueueInternal(silent = true, triggerRefreshAfter = true)
                    break
                }
            }
        }
    }

    private fun elapsedSinceLastSyncMs(): Long {
        val last = lastSyncCompletedNanos ?: return Long.MAX_VALUE
        return ((System.nanoTime() - last) / 1_000_000L).coerceAtLeast(0L)
    }

    private fun restartAutoSyncLoop() {
        autoSyncJob?.cancel()
        val state = _uiState.value
        if (!state.isAutoSyncEnabled || state.isManualOfflineMode || !state.isLoggedIn || !state.isServerConfigured || !isAppInForeground) {
            autoSyncJob = null
            return
        }
        autoSyncJob = viewModelScope.launch {
            while (isActive) {
                delay(AUTO_SYNC_INTERVAL_MS)
                val cur = _uiState.value
                if (!cur.isAutoSyncEnabled || cur.isManualOfflineMode || !cur.isLoggedIn || !cur.isServerConfigured || !isAppInForeground) {
                    break
                }
                if (cur.isOnline && !cur.isLoading && !cur.isSyncing && !cur.isFlushingSyncQueue) {
                    if (cur.pendingSyncQueue.isNotEmpty() && cur.isAutoSyncOnReconnectEnabled) {
                        flushSyncQueueInternal(silent = true, triggerRefreshAfter = true)
                    } else {
                        refreshAllInternal(silent = true)
                    }
                }
            }
        }
    }

    fun setForegroundState(inForeground: Boolean) {
        if (isAppInForeground == inForeground) return
        isAppInForeground = inForeground
        if (inForeground) {
            val onlineNow = networkMonitor.refreshConnectivity()
            val state = _uiState.value
            _uiState.update { it.copy(isOnline = onlineNow) }
            if (onlineNow && !state.isManualOfflineMode && state.isLoggedIn && state.isServerConfigured) {
                if (state.isAutoSyncOnReconnectEnabled && state.pendingSyncQueue.isNotEmpty()) {
                    flushSyncQueueInternal(silent = true, triggerRefreshAfter = true)
                } else if (state.isAutoSyncEnabled && elapsedSinceLastSyncMs() >= FOREGROUND_RESUME_SYNC_MIN_INTERVAL_MS) {
                    refreshAllInternal(silent = true)
                }
            }
            restartAutoSyncLoop()
        } else {
            autoSyncJob?.cancel()
            autoSyncJob = null
        }
    }

    fun refreshIfStale(minIntervalMs: Long = 5_000L) {
        val state = _uiState.value
        if (!state.isAutoSyncEnabled || state.isManualOfflineMode || !state.isLoggedIn || !state.isServerConfigured) return
        if (!state.isOnline || state.isSyncing || state.isLoading || state.isFlushingSyncQueue) return
        if (state.pendingSyncQueue.isNotEmpty() && state.isAutoSyncOnReconnectEnabled) {
            flushSyncQueueInternal(silent = true, triggerRefreshAfter = true)
        } else if (elapsedSinceLastSyncMs() >= minIntervalMs) {
            refreshAllInternal(silent = true)
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun toggleTheme() {
        val next = when (_uiState.value.themeMode) {
            ManagerSupabaseConfig.AppThemeMode.SYSTEM -> ManagerSupabaseConfig.AppThemeMode.LIGHT
            ManagerSupabaseConfig.AppThemeMode.LIGHT -> ManagerSupabaseConfig.AppThemeMode.DARK
            ManagerSupabaseConfig.AppThemeMode.DARK -> ManagerSupabaseConfig.AppThemeMode.SYSTEM
        }
        setThemeMode(next)
    }

    fun setThemeMode(mode: ManagerSupabaseConfig.AppThemeMode) {
        config.setThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun toggleAutoSync() {
        val next = !_uiState.value.isAutoSyncEnabled
        config.setAutoSyncEnabled(next)
        _uiState.update { it.copy(isAutoSyncEnabled = next) }
        if (next) {
            restartAutoSyncLoop()
            showToast("همگام‌سازی خودکار با پنل هر ۱ دقیقه فعال شد.")
        } else {
            autoSyncJob?.cancel()
            autoSyncJob = null
            showToast("همگام‌سازی خودکار متوقف شد.")
        }
    }

    fun toggleManualOfflineMode() {
        setManualOfflineMode(!_uiState.value.isManualOfflineMode)
    }

    fun setManualOfflineMode(enabled: Boolean) {
        config.setManualOfflineMode(enabled)
        val onlineNow = networkMonitor.refreshConnectivity()
        _uiState.update { it.copy(isManualOfflineMode = enabled, isOnline = onlineNow) }
        if (enabled) {
            autoSyncJob?.cancel()
            autoSyncJob = null
            showToast("حالت آفلاین فعال شد؛ تمام تغییرات تا زمان بازگشت به حالت آنلاین در صف همگام‌سازی ذخیره می‌شوند.")
        } else {
            restartAutoSyncLoop()
            if (onlineNow) {
                val pending = OfflineSyncQueue.getAll(getApplication())
                if (pending.isNotEmpty()) {
                    showToast("حالت آنلاین فعال شد؛ ارسال ${FarsiUtils.toFarsiDigits(pending.size.toString())} مورد از صف همگام‌سازی آغاز شد.")
                    flushSyncQueueInternal(silent = false, triggerRefreshAfter = true)
                } else {
                    showToast("حالت آنلاین فعال شد.")
                    refreshAllInternal(silent = true)
                }
            } else {
                showToast("حالت آفلاین دستی غیرفعال شد؛ برنامه در انتظار اتصال به اینترنت است.")
            }
        }
    }

    fun toggleAutoSyncOnReconnect() {
        val next = !_uiState.value.isAutoSyncOnReconnectEnabled
        config.setAutoSyncOnReconnectEnabled(next)
        _uiState.update { it.copy(isAutoSyncOnReconnectEnabled = next) }
        if (next) {
            showToast("همگام‌سازی خودکار صف در اولین اتصال به اینترنت فعال شد.")
            if (canPerformOnlineRequest() && _uiState.value.pendingSyncQueue.isNotEmpty()) {
                flushSyncQueueInternal(silent = false, triggerRefreshAfter = true)
            }
        } else {
            showToast("ارسال خودکار صف هنگام اتصال به اینترنت غیرفعال شد (می‌توانید دستی ارسال کنید).")
        }
    }

    fun flushSyncQueueNow() {
        val onlineNow = networkMonitor.refreshConnectivity()
        _uiState.update { it.copy(isOnline = onlineNow) }
        if (_uiState.value.isManualOfflineMode) {
            showToast("ابتدا «حالت آفلاین» را در تنظیمات خاموش کنید.")
            return
        }
        if (!onlineNow) {
            showToast("اینترنت در دسترس نیست؛ صف همگام‌سازی با اولین اتصال اینترنت ارسال می‌شود.")
            return
        }
        flushSyncQueueInternal(silent = false, triggerRefreshAfter = true)
    }

    fun removePendingSyncItem(itemId: String) {
        val updated = OfflineSyncQueue.removeById(getApplication(), itemId)
        _uiState.update { it.copy(pendingSyncQueue = updated) }
        showToast("مورد انتخاب‌شده از صف همگام‌سازی حذف شد.")
    }

    fun flushSyncQueueInternal(silent: Boolean, triggerRefreshAfter: Boolean) {
        if (!config.isConfigured() || config.loadSession() == null) return
        val onlineNow = networkMonitor.refreshConnectivity()
        if (_uiState.value.isOnline != onlineNow) {
            _uiState.update { it.copy(isOnline = onlineNow) }
        }
        if (_uiState.value.isManualOfflineMode || !onlineNow) return
        if (flushQueueJob?.isActive == true) return

        flushQueueJob = viewModelScope.launch {
            val initialQueue = OfflineSyncQueue.getAll(getApplication())
            if (initialQueue.isEmpty()) {
                if (triggerRefreshAfter) refreshAllInternal(silent = silent)
                return@launch
            }

            _uiState.update { it.copy(isFlushingSyncQueue = true) }
            var successCount = 0
            var networkInterrupted = false

            try {
                while (true) {
                    val stillOnline = networkMonitor.refreshConnectivity()
                    if (_uiState.value.isManualOfflineMode || !stillOnline) {
                        _uiState.update { it.copy(isOnline = stillOnline) }
                        networkInterrupted = true
                        break
                    }
                    val currentQueue = OfflineSyncQueue.getAll(getApplication())
                    val item = currentQueue.firstOrNull() ?: break

                    val outcome = runCatching { executeQueuedItem(item) }
                    val err = outcome.exceptionOrNull()
                    if (err == null) {
                        val remaining = OfflineSyncQueue.removeById(getApplication(), item.id)
                        _uiState.update { it.copy(pendingSyncQueue = remaining) }
                        successCount++
                    } else if (err is SessionExpiredException) {
                        _uiState.update { it.copy(errorMessage = err.message) }
                        break
                    } else if (isNetworkException(err)) {
                        val updated = OfflineSyncQueue.markAttemptFailed(
                            getApplication(),
                            item.id,
                            "انتظار برای اتصال پایدار اینترنت"
                        )
                        val refreshedOnline = networkMonitor.refreshConnectivity()
                        _uiState.update { it.copy(pendingSyncQueue = updated, isOnline = refreshedOnline) }
                        networkInterrupted = true
                        break
                    } else {
                        val updated = OfflineSyncQueue.markAttemptFailed(
                            getApplication(),
                            item.id,
                            err.message ?: "خطای همگام‌سازی با سرور"
                        )
                        _uiState.update { it.copy(pendingSyncQueue = updated) }
                        break
                    }
                }
            } finally {
                _uiState.update {
                    it.copy(
                        isFlushingSyncQueue = false,
                        pendingSyncQueue = OfflineSyncQueue.getAll(getApplication())
                    )
                }
                persistOfflineSnapshotFromState()
            }

            if (successCount > 0) {
                showToast(
                    "${FarsiUtils.toFarsiDigits(successCount.toString())} مورد از صف همگام‌سازی با سرور ثبت شد."
                )
            } else if (!silent && networkInterrupted) {
                showToast("اتصال اینترنت برقرار نیست؛ باقی موارد صف با اولین اتصال پایدار ارسال می‌شوند.")
            }

            if (networkInterrupted && _uiState.value.isAutoSyncOnReconnectEnabled && !_uiState.value.isManualOfflineMode) {
                schedulePendingQueueRetry()
            }

            if (triggerRefreshAfter && !networkInterrupted && canPerformOnlineRequest()) {
                refreshAllInternal(silent = true)
            }
        }
    }

    private suspend fun executeQueuedItem(item: OfflineSyncItem) {
        val payload = JSONObject(item.payloadJson)
        when (item.opType) {
            OfflineSyncOpType.CREATE_ORDER -> {
                val localOrderJson = payload.getJSONObject("order")
                var orderToCreate = OfflineDataCache.jsonToOrder(localOrderJson)
                val newCustomerObj = payload.optJSONObject("new_customer")
                var createdCustomer: Customer? = null

                if (newCustomerObj != null) {
                    val cust = OfflineDataCache.jsonToCustomer(newCustomerObj)
                    createdCustomer = try {
                        client.createCustomer(cust)
                    } catch (_: SupabaseConflictException) {
                        client.fetchCustomerByPhone(cust.phone) ?: cust
                    }
                    CustomerCallCache.upsertCustomer(getApplication(), createdCustomer)
                }

                val isProvisional = payload.optBoolean("provisional_sequence", true)
                val ws = _uiState.value.workshop
                var nextSeq = orderToCreate.orderSequence
                    ?: FarsiUtils.extractOrderSequence(orderToCreate.trackingCode).takeIf { it > 0 }
                    ?: ws.orderCodeStartNumber
                if (isProvisional) {
                    val serverMax = runCatching { client.fetchMaxOrderSequence() }.getOrNull() ?: 0
                    val localMax = _uiState.value.orders
                        .filter { it.id != orderToCreate.id }
                        .mapNotNull { it.orderSequence ?: FarsiUtils.extractOrderSequence(it.trackingCode).takeIf { s -> s > 0 } }
                        .maxOrNull() ?: 0
                    nextSeq = maxOf(nextSeq, serverMax + 1, localMax + 1)
                }

                var savedOrder: Order? = null
                var lastConflict: Exception? = null
                for (attempt in 0 until 4) {
                    val finalTracking = if (isProvisional || attempt > 0) {
                        FarsiUtils.generateOrderTrackingCode(
                            sequence = nextSeq,
                            prefix = ws.orderCodePrefix,
                            includeYear = ws.orderCodeIncludeYear
                        )
                    } else {
                        orderToCreate.trackingCode
                    }
                    val finalCarpets = if (isProvisional || attempt > 0) {
                        orderToCreate.carpets.mapIndexed { idx, c ->
                            val tag = FarsiUtils.generateCarpetTagCode(nextSeq, idx + 1)
                            c.copy(tagCode = tag, barcodeTag = tag)
                        }
                    } else {
                        orderToCreate.carpets
                    }
                    val candidateOrder = orderToCreate.copy(
                        id = if (isProvisional || attempt > 0) finalTracking else orderToCreate.id,
                        orderSequence = nextSeq,
                        trackingCode = finalTracking,
                        subscriptionCode = createdCustomer?.subscriptionCode?.ifBlank { orderToCreate.subscriptionCode }
                            ?: orderToCreate.subscriptionCode,
                        carpets = finalCarpets
                    )
                    try {
                        savedOrder = client.createOrder(candidateOrder)
                        break
                    } catch (conflict: SupabaseConflictException) {
                        lastConflict = conflict
                        nextSeq++
                    }
                }
                val confirmedOrder = savedOrder ?: throw (lastConflict ?: IllegalStateException("خطای تداخل کد سفارش در سرور"))

                val matchedCustId = payload.optString("matched_customer_id").takeIf { it.isNotBlank() }
                if (matchedCustId != null) {
                    val matchedCount = payload.optInt("matched_orders_count", 1)
                    val matchedSpent = payload.optLong("matched_total_spent", confirmedOrder.finalPayable)
                    runCatching {
                        client.updateCustomerStats(matchedCustId, matchedCount, matchedSpent)
                    }
                }

                val remappedQueue = OfflineSyncQueue.remapPendingOrderReference(
                    context = getApplication(),
                    oldOrderId = item.targetOrderId,
                    newOrderId = confirmedOrder.id,
                    newTrackingCode = confirmedOrder.trackingCode
                )
                _uiState.update { st ->
                    val updatedOrders = st.orders.map {
                        if (it.id == item.targetOrderId || it.id == confirmedOrder.id) confirmedOrder else it
                    }.let { list ->
                        if (list.any { it.id == confirmedOrder.id }) list else listOf(confirmedOrder) + list
                    }
                    val updatedCustomers = if (createdCustomer != null) {
                        listOf(createdCustomer) + st.customers.filterNot { it.id == createdCustomer.id }
                    } else {
                        st.customers
                    }
                    st.copy(
                        orders = updatedOrders,
                        customers = updatedCustomers,
                        pendingSyncQueue = remappedQueue
                    )
                }
            }

            OfflineSyncOpType.UPDATE_ORDER -> {
                val patch = payload.getJSONObject("patch")
                val updated = client.updateOrder(
                    orderId = item.targetOrderId,
                    patch = patch,
                    fallbackTrackingCode = item.trackingCode.ifBlank { item.targetOrderId }
                )
                if (updated != null) {
                    _uiState.update { st ->
                        st.copy(orders = st.orders.map { if (it.id == item.targetOrderId || it.id == updated.id) updated else it })
                    }
                }
            }

            OfflineSyncOpType.DELETE_ORDER -> {
                client.deleteOrder(item.targetOrderId)
            }

            OfflineSyncOpType.SEND_CHAT_MESSAGE -> {
                val msg = OfflineDataCache.jsonToChat(payload.getJSONObject("message"))
                val saved = client.sendChatMessage(msg)
                _uiState.update { st ->
                    st.copy(chatMessages = st.chatMessages.map { if (it.id == msg.id) saved else it })
                }
            }

            OfflineSyncOpType.CREATE_SETTLEMENT -> {
                val settlement = OfflineDataCache.jsonToSettlement(payload.getJSONObject("settlement"))
                val savedSettle = client.createSettlement(settlement)
                val patchesArr = payload.optJSONArray("order_patches") ?: JSONArray()
                val updatedOrdersMap = mutableMapOf<String, Order>()
                for (i in 0 until patchesArr.length()) {
                    val entry = patchesArr.optJSONObject(i) ?: continue
                    val ordId = entry.optString("order_id")
                    val tracking = entry.optString("tracking_code")
                    val patch = entry.optJSONObject("patch") ?: continue
                    val updatedOrd = client.updateOrder(ordId, patch, fallbackTrackingCode = tracking)
                    if (updatedOrd != null) {
                        updatedOrdersMap[ordId] = updatedOrd
                    }
                }
                _uiState.update { st ->
                    st.copy(
                        settlements = listOf(savedSettle) + st.settlements.filterNot { it.id == savedSettle.id },
                        orders = st.orders.map { updatedOrdersMap[it.id] ?: it }
                    )
                }
            }

            OfflineSyncOpType.UPDATE_SETTLEMENT -> {
                val settlementId = payload.getString("settlement_id")
                val patchesArr = payload.optJSONArray("order_patches") ?: JSONArray()
                val updatedOrdersMap = mutableMapOf<String, Order>()
                for (i in 0 until patchesArr.length()) {
                    val entry = patchesArr.optJSONObject(i) ?: continue
                    val ordId = entry.optString("order_id")
                    val tracking = entry.optString("tracking_code")
                    val patch = entry.optJSONObject("patch") ?: continue
                    val updatedOrd = client.updateOrder(ordId, patch, fallbackTrackingCode = tracking)
                    if (updatedOrd != null) {
                        updatedOrdersMap[ordId] = updatedOrd
                    }
                }
                val settlePatch = payload.getJSONObject("patch")
                val updatedSettle = client.updateSettlement(settlementId, settlePatch)
                _uiState.update { st ->
                    st.copy(
                        settlements = if (updatedSettle != null) {
                            st.settlements.map { if (it.id == settlementId) updatedSettle else it }
                        } else {
                            st.settlements
                        },
                        orders = st.orders.map { updatedOrdersMap[it.id] ?: it }
                    )
                }
            }

            OfflineSyncOpType.DELETE_SETTLEMENT -> {
                val settlementId = payload.getString("settlement_id")
                client.deleteSettlement(settlementId)
            }
        }
    }

    fun toggleWashingAlert() {
        val next = !_uiState.value.isWashingAlertEnabled
        WashingEntryAlertManager.setAlertEnabled(getApplication(), next)
        _uiState.update {
            it.copy(
                isWashingAlertEnabled = next,
                washingEntryAlertBanner = if (next) it.washingEntryAlertBanner else null
            )
        }
        showToast(
            if (next) "اعلان و صدای ورود سفارش به منوی شست‌وشو فعال شد."
            else "اعلان و صدای ورود سفارش به منوی شست‌وشو غیرفعال شد."
        )
    }

    fun queueOpenWashingMenu() {
        _uiState.update { it.copy(pendingOpenWashingMenu = true, washingEntryAlertBanner = null) }
    }

    fun consumePendingOpenWashingMenu() {
        _uiState.update { it.copy(pendingOpenWashingMenu = false) }
    }

    fun dismissWashingEntryAlertBanner() {
        _uiState.update { it.copy(washingEntryAlertBanner = null) }
    }

    fun toggleSettlementAlert() {
        val next = !_uiState.value.isSettlementAlertEnabled
        SettlementEntryAlertManager.setAlertEnabled(getApplication(), next)
        _uiState.update {
            it.copy(
                isSettlementAlertEnabled = next,
                settlementEntryAlertBanner = if (next) it.settlementEntryAlertBanner else null
            )
        }
        showToast(
            if (next) "اعلان و صدای ورود آیتم به منوی تسویه فعال شد."
            else "اعلان و صدای ورود آیتم به منوی تسویه غیرفعال شد."
        )
    }

    fun queueOpenSettlementMenu() {
        runCatching { SettlementEntryAlertManager.cancelNotification(getApplication()) }
        _uiState.update { it.copy(pendingOpenSettlementMenu = true, settlementEntryAlertBanner = null) }
    }

    fun consumePendingOpenSettlementMenu() {
        _uiState.update { it.copy(pendingOpenSettlementMenu = false) }
    }

    fun dismissSettlementEntryAlertBanner() {
        runCatching { SettlementEntryAlertManager.cancelNotification(getApplication()) }
        _uiState.update { it.copy(settlementEntryAlertBanner = null) }
    }

    /**
     * ارجاع سند تسویه به مدیر و انتقال به بایگانی اپ بدون هیچ ویرایش یا تأیید روی سرور،
     * تا مدیر از داخل پنل وب خودش تأیید نهایی را انجام دهد.
     */
    fun referSettlementToManager(settlement: DriverOfficeSettlement) {
        val updatedIds = SettlementEntryAlertManager.markSettlementReferredToManager(
            context = getApplication(),
            settlementId = settlement.id
        )
        runCatching { SettlementEntryAlertManager.cancelNotification(getApplication()) }
        _uiState.update {
            it.copy(
                referredSettlementIds = updatedIds,
                settlementEntryAlertBanner = null
            )
        }
        showToast("سند ${settlement.id} بدون ویرایش به مدیر ارجاع و بایگانی شد.")
    }

    fun toggleCallerOverlay() {
        val next = !_uiState.value.isCallerOverlayEnabled
        com.example.call.IncomingCallerOverlayManager.setOverlayEnabled(getApplication(), next)
        _uiState.update { it.copy(isCallerOverlayEnabled = next) }
        showToast(
            if (next) "کارت شناور شناسایی تماس فعال شد."
            else "کارت شناور شناسایی تماس غیرفعال شد."
        )
    }

    fun toggleCallerOverlayShowUnknown() {
        val next = !_uiState.value.isCallerOverlayShowUnknown
        com.example.call.IncomingCallerOverlayManager.setShowForUnknownCallersEnabled(getApplication(), next)
        _uiState.update { it.copy(isCallerOverlayShowUnknown = next) }
    }

    fun queueNewOrderForCaller(prefill: com.example.call.CallerOrderPrefill) {
        _uiState.update { it.copy(pendingCallerOrderPrefill = prefill) }
    }

    fun consumePendingCallerOrderPrefill() {
        _uiState.update { it.copy(pendingCallerOrderPrefill = null) }
    }

    fun queueCustomerOrdersFilter(phone: String) {
        val clean = phone.trim()
        if (clean.isBlank()) return
        _uiState.update { it.copy(pendingCallerOrderSearchPhone = clean) }
    }

    fun consumePendingCallerOrderSearchPhone() {
        _uiState.update { it.copy(pendingCallerOrderSearchPhone = null) }
    }

    fun resetVoiceOrderUi() {
        _uiState.update { it.copy(voiceOrderUiState = VoiceOrderUiState.Idle) }
    }

    fun consumePendingVoiceOrderPrefill() {
        _uiState.update { it.copy(pendingVoiceOrderPrefill = null) }
    }

    fun clearVoiceGatewayTestResult() {
        _uiState.update { it.copy(voiceGatewayTestResult = null) }
    }

    fun saveVoiceGatewayConfig(
        mode: VoiceEngineMode,
        baseUrl: String,
        apiKey: String,
        chatModel: String,
        audioModel: String
    ) {
        voiceAiPrefs.saveGatewayConfig(
            mode = mode,
            baseUrl = baseUrl,
            apiKey = apiKey,
            chatModel = chatModel,
            audioModel = audioModel
        )
        _uiState.update {
            it.copy(
                voiceEngineMode = voiceAiPrefs.getEngineMode(),
                voiceCustomBaseUrl = voiceAiPrefs.getCustomBaseUrl(),
                voiceCustomApiKey = voiceAiPrefs.getCustomApiKey(),
                voiceCustomChatModel = voiceAiPrefs.getCustomChatModel(),
                voiceCustomAudioModel = voiceAiPrefs.getCustomAudioModel(),
                voiceGatewayTestResult = null,
                toastMessage = "تنظیمات دستیار صوتی ذخیره شد."
            )
        }
    }

    fun testVoiceGatewayConnection(baseUrl: String, apiKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingVoiceGateway = true, voiceGatewayTestResult = null) }
            val result = iranGatewayClient.testConnection(baseUrl = baseUrl, apiKey = apiKey)
            _uiState.update {
                it.copy(
                    isTestingVoiceGateway = false,
                    voiceGatewayTestResult = result.getOrElse { err ->
                        err.localizedMessage ?: "برقراری ارتباط با درگاه ناموفق بود."
                    }
                )
            }
        }
    }

    fun analyzeVoiceOrderAudio(audioBytes: ByteArray) {
        viewModelScope.launch {
            val snapshot = _uiState.value
            val mode = snapshot.voiceEngineMode
            val gatewayReady = voiceAiPrefs.isCustomGatewayConfigured()
            val canAttemptNetwork = snapshot.isOnline && !snapshot.isManualOfflineMode

            if (mode == VoiceEngineMode.STRICT_OFFLINE ||
                (mode != VoiceEngineMode.FIREBASE_GEMINI && !gatewayReady)
            ) {
                _uiState.update {
                    it.copy(
                        voiceOrderUiState = VoiceOrderUiState.Error(
                            "برای تبدیل فایل صوتی در حالت آفلاین، از تب «گفتار زنده» یا «متن / تایپ» استفاده کنید؛ یا در تنظیمات یک درگاه بدون فیلترشکن ثبت نمایید."
                        )
                    )
                }
                return@launch
            }

            if (!canAttemptNetwork) {
                _uiState.update {
                    it.copy(
                        voiceOrderUiState = VoiceOrderUiState.Error(
                            "اینترنت متصل نیست؛ از تب «گفتار زنده (آفلاین)» یا «متن / تایپ» استفاده کنید تا سفارش بدون اینترنت تحلیل شود."
                        )
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    voiceOrderUiState = VoiceOrderUiState.Analyzing(
                        if (mode == VoiceEngineMode.FIREBASE_GEMINI) {
                            "در حال تبدیل و تحلیل صوت با Gemini..."
                        } else {
                            "در حال تبدیل صوت و تحلیل هوشمند از درگاه بدون فیلترشکن..."
                        }
                    )
                )
            }

            try {
                if (mode == VoiceEngineMode.FIREBASE_GEMINI) {
                    val extraction = voiceOrderParser.parseAudioOrder(
                        audioBytes = audioBytes,
                        tariffs = snapshot.tariffs,
                        drivers = snapshot.drivers
                    )
                    val latestPhone = resolveLatestIncomingPhoneIfNeeded(extraction)
                    val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(
                        extraction = extraction,
                        tariffs = snapshot.tariffs,
                        customers = snapshot.customers,
                        drivers = snapshot.drivers,
                        latestIncomingPhone = latestPhone
                    ).copy(engineLabel = "Gemini AI (صوتی)")
                    _uiState.update {
                        it.copy(voiceOrderUiState = VoiceOrderUiState.Idle, pendingVoiceOrderPrefill = prefill)
                    }
                } else {
                    val baseUrl = voiceAiPrefs.getCustomBaseUrl()
                    val apiKey = voiceAiPrefs.getCustomApiKey()
                    val audioModel = voiceAiPrefs.getCustomAudioModel()
                    val chatModel = voiceAiPrefs.getCustomChatModel()

                    val transcript = iranGatewayClient.transcribeAudio(
                        baseUrl = baseUrl,
                        apiKey = apiKey,
                        audioModel = audioModel,
                        audioBytes = audioBytes
                    )
                    val (extraction, engineTag) = runCatching {
                        iranGatewayClient.extractOrderFromText(
                            baseUrl = baseUrl,
                            apiKey = apiKey,
                            chatModel = chatModel,
                            transcriptText = transcript,
                            tariffs = snapshot.tariffs,
                            drivers = snapshot.drivers
                        ) to "درگاه بدون فیلترشکن + هوش مصنوعی"
                    }.getOrElse {
                        OfflinePersianOrderNlu.parse(
                            rawTranscript = transcript,
                            tariffs = snapshot.tariffs,
                            drivers = snapshot.drivers
                        ) to "تبدیل صوت ابری + تحلیل آفلاین فارسی"
                    }
                    val latestPhone = resolveLatestIncomingPhoneIfNeeded(extraction, transcript)
                    val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(
                        extraction = extraction,
                        tariffs = snapshot.tariffs,
                        customers = snapshot.customers,
                        drivers = snapshot.drivers,
                        latestIncomingPhone = latestPhone
                    ).copy(engineLabel = engineTag)
                    _uiState.update {
                        it.copy(voiceOrderUiState = VoiceOrderUiState.Idle, pendingVoiceOrderPrefill = prefill)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("ManagerViewModel", "Voice order audio parsing timed out", e)
                _uiState.update {
                    it.copy(
                        voiceOrderUiState = VoiceOrderUiState.Error(
                            "زمان پاسخ‌گویی به پایان رسید؛ برای کار بدون اینترنت از تب «گفتار زنده» استفاده کنید."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ManagerViewModel", "Voice order audio parsing failed", e)
                _uiState.update {
                    it.copy(
                        voiceOrderUiState = VoiceOrderUiState.Error(
                            e.localizedMessage ?: "خطا در تحلیل صوتی؛ می‌توانید از تب «گفتار زنده (آفلاین)» استفاده کنید."
                        )
                    )
                }
            }
        }
    }

    fun analyzeVoiceOrderText(spokenOrTypedText: String) {
        val cleanText = spokenOrTypedText.trim()
        if (cleanText.isBlank()) {
            _uiState.update {
                it.copy(voiceOrderUiState = VoiceOrderUiState.Error("متن سفارش خالی است؛ لطفاً صحبت کنید یا متن را وارد کنید."))
            }
            return
        }

        viewModelScope.launch {
            val snapshot = _uiState.value
            val mode = snapshot.voiceEngineMode
            val canUseNetwork = snapshot.isOnline && !snapshot.isManualOfflineMode
            val gatewayReady = voiceAiPrefs.isCustomGatewayConfigured()

            _uiState.update {
                it.copy(
                    voiceOrderUiState = VoiceOrderUiState.Analyzing(
                        when {
                            mode == VoiceEngineMode.STRICT_OFFLINE -> "در حال تحلیل هوشمند آفلاین گفتار فارسی..."
                            (mode == VoiceEngineMode.OFFLINE_FIRST || mode == VoiceEngineMode.IRAN_CLOUD_GATEWAY) &&
                                gatewayReady && canUseNetwork ->
                                "در حال تحلیل با درگاه بدون فیلترشکن (با پشتیبان آفلاین)..."
                            mode == VoiceEngineMode.FIREBASE_GEMINI && canUseNetwork ->
                                "در حال تحلیل با Gemini..."
                            else -> "در حال استخراج هوشمند سفارش با موتور آفلاین فارسی..."
                        }
                    )
                )
            }

            try {
                val (extraction, engineLabel) = when {
                    mode == VoiceEngineMode.STRICT_OFFLINE -> {
                        val offline = withContext(Dispatchers.Default) {
                            OfflinePersianOrderNlu.parse(cleanText, snapshot.tariffs, snapshot.drivers)
                        }
                        offline to "موتور هوشمند آفلاین فارسی (بدون اینترنت)"
                    }

                    mode == VoiceEngineMode.FIREBASE_GEMINI && canUseNetwork -> {
                        try {
                            val ext = voiceOrderParser.parseTextOrder(
                                spokenOrTypedText = cleanText,
                                tariffs = snapshot.tariffs,
                                drivers = snapshot.drivers
                            )
                            ext to "Gemini AI (Firebase)"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("ManagerViewModel", "Gemini text parse unavailable, falling back to offline NLU", e)
                            val offline = withContext(Dispatchers.Default) {
                                OfflinePersianOrderNlu.parse(cleanText, snapshot.tariffs, snapshot.drivers)
                            }
                            offline.copy(
                                confidenceWarnings = (offline.confidenceWarnings + "سرویس Gemini در دسترس نبود؛ سفارش با موتور آفلاین گوشی استخراج شد.").distinct()
                            ) to "موتور آفلاین فارسی (پشتیبان خودکار)"
                        }
                    }

                    (mode == VoiceEngineMode.IRAN_CLOUD_GATEWAY || mode == VoiceEngineMode.OFFLINE_FIRST) &&
                        gatewayReady && canUseNetwork -> {
                        try {
                            val ext = iranGatewayClient.extractOrderFromText(
                                baseUrl = voiceAiPrefs.getCustomBaseUrl(),
                                apiKey = voiceAiPrefs.getCustomApiKey(),
                                chatModel = voiceAiPrefs.getCustomChatModel(),
                                transcriptText = cleanText,
                                tariffs = snapshot.tariffs,
                                drivers = snapshot.drivers
                            )
                            ext to "درگاه بدون فیلترشکن + هوش مصنوعی"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("ManagerViewModel", "Iran cloud gateway failed, falling back seamlessly to offline NLU", e)
                            val offline = withContext(Dispatchers.Default) {
                                OfflinePersianOrderNlu.parse(cleanText, snapshot.tariffs, snapshot.drivers)
                            }
                            offline.copy(
                                confidenceWarnings = (offline.confidenceWarnings + "درگاه ابری در دسترس نبود؛ سفارش به‌صورت آفلاین روی گوشی تحلیل شد.").distinct()
                            ) to "موتور آفلاین فارسی (پشتیبان خودکار)"
                        }
                    }

                    else -> {
                        val offline = withContext(Dispatchers.Default) {
                            OfflinePersianOrderNlu.parse(cleanText, snapshot.tariffs, snapshot.drivers)
                        }
                        offline to "موتور هوشمند آفلاین فارسی"
                    }
                }

                val latestPhone = resolveLatestIncomingPhoneIfNeeded(extraction, cleanText)
                val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(
                    extraction = extraction,
                    tariffs = snapshot.tariffs,
                    customers = snapshot.customers,
                    drivers = snapshot.drivers,
                    latestIncomingPhone = latestPhone
                ).copy(engineLabel = engineLabel)

                _uiState.update {
                    it.copy(
                        voiceOrderUiState = VoiceOrderUiState.Idle,
                        pendingVoiceOrderPrefill = prefill
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ManagerViewModel", "Voice order text parsing failed", e)
                _uiState.update {
                    it.copy(
                        voiceOrderUiState = VoiceOrderUiState.Error(
                            e.localizedMessage ?: "خطا در تحلیل سفارش؛ لطفاً دوباره تلاش کنید."
                        )
                    )
                }
            }
        }
    }

    private suspend fun resolveLatestIncomingPhoneIfNeeded(
        extraction: VoiceOrderExtraction,
        rawInputText: String = ""
    ): String? {
        val wantsLatestCall = extraction.useLatestIncomingCall ||
            OfflinePersianOrderNlu.containsLatestCallCue(extraction.transcript) ||
            OfflinePersianOrderNlu.containsLatestCallCue(rawInputText)
        if (!wantsLatestCall || extraction.customerPhone.isNotBlank()) return null
        val app = getApplication<Application>()
        return CallLogHelper.loadLatestIncomingCall(app)?.phoneNumber
            ?: CustomerCallCache.getLatestIncomingPhone(app)
    }

    private fun handleNewSettlementEntriesIfAny(
        settlements: List<DriverOfficeSettlement>?,
        orders: List<Order>?,
        workshopName: String
    ) {
        val evaluation: SettlementAlertEvaluation = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = getApplication(),
            settlements = settlements,
            orders = orders
        )
        if (evaluation.isEmpty) return
        if (!_uiState.value.isSettlementAlertEnabled) return

        SettlementEntryAlertManager.notifyAndPlaySound(
            context = getApplication(),
            evaluation = evaluation,
            workshopName = workshopName
        )

        val newSettlements = evaluation.newPendingSettlements
        val newOrders = evaluation.newUnsettledOrders
        val total = evaluation.totalCount

        val title = when {
            newSettlements.isNotEmpty() && newOrders.isEmpty() -> {
                if (newSettlements.size == 1) "درخواست تسویه جدید در منوی تسویه"
                else "${FarsiUtils.toFarsiDigits(newSettlements.size.toString())} درخواست تسویه جدید در منوی تسویه"
            }
            newSettlements.isEmpty() && newOrders.isNotEmpty() -> {
                if (newOrders.size == 1) "آیتم جدید وارد منوی تسویه شد"
                else "${FarsiUtils.toFarsiDigits(newOrders.size.toString())} سفارش جدید وارد منوی تسویه شد"
            }
            else -> "${FarsiUtils.toFarsiDigits(total.toString())} آیتم جدید وارد منوی تسویه شد"
        }

        val subtitle = when {
            newSettlements.size == 1 && newOrders.isEmpty() -> {
                val first = newSettlements.first()
                "${first.driverName} • ${FarsiUtils.toFarsiDigits(first.ordersCount.toString())} فاکتور • ${FarsiUtils.formatPrice(first.totalAmount)}"
            }
            newSettlements.isEmpty() && newOrders.size == 1 -> {
                val first = newOrders.first()
                "${first.customerName} (${first.trackingCode}) • قابل تسویه: ${FarsiUtils.formatPrice(FinancialSettlementUtils.collectibleAmount(first))}"
            }
            newSettlements.isNotEmpty() && newOrders.isEmpty() -> {
                val first = newSettlements.first()
                "${first.driverName} و ${FarsiUtils.toFarsiDigits((newSettlements.size - 1).toString())} درخواست دیگر"
            }
            newSettlements.isEmpty() && newOrders.isNotEmpty() -> {
                val first = newOrders.first()
                "${first.customerName} (${first.trackingCode}) و ${FarsiUtils.toFarsiDigits((newOrders.size - 1).toString())} مورد دیگر"
            }
            else -> {
                "${FarsiUtils.toFarsiDigits(newSettlements.size.toString())} درخواست تسویه و ${FarsiUtils.toFarsiDigits(newOrders.size.toString())} سفارش منتظر تسویه"
            }
        }

        _uiState.update {
            it.copy(
                settlementEntryAlertBanner = SettlementEntryAlertBanner(
                    itemCount = total,
                    title = title,
                    subtitle = subtitle,
                    nonce = System.currentTimeMillis()
                )
            )
        }
    }

    private fun handleNewWashingEntriesIfAny(orders: List<Order>, workshopName: String) {
        val newlyEntered = WashingEntryAlertManager.evaluateNewlyEnteredOrders(getApplication(), orders)
        if (newlyEntered.isEmpty()) return
        if (!_uiState.value.isWashingAlertEnabled) return

        WashingEntryAlertManager.notifyAndPlaySound(
            context = getApplication(),
            newlyEnteredOrders = newlyEntered,
            workshopName = workshopName
        )

        val first = newlyEntered.first()
        val title = if (newlyEntered.size == 1) {
            "سفارش جدید وارد منوی شست‌وشو شد"
        } else {
            "${FarsiUtils.toFarsiDigits(newlyEntered.size.toString())} سفارش جدید وارد منوی شست‌وشو شد"
        }
        val subtitle = if (newlyEntered.size == 1) {
            "${first.customerName} (${first.trackingCode}) • ${FarsiUtils.toFarsiDigits(first.carpets.size.toString())} تخته"
        } else {
            "${first.customerName} (${first.trackingCode}) و ${FarsiUtils.toFarsiDigits((newlyEntered.size - 1).toString())} مورد دیگر"
        }

        _uiState.update {
            it.copy(
                washingEntryAlertBanner = WashingEntryAlertBanner(
                    orderCount = newlyEntered.size,
                    title = title,
                    subtitle = subtitle,
                    nonce = System.currentTimeMillis()
                )
            )
        }
    }

    // =========================================================================
    // Server Configuration & Auth
    // =========================================================================

    fun testPanelConnection(panelUrl: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestResult = null) }
            val result = client.discoverAndTestPanel(panelUrl)
            _uiState.update { state ->
                val message = result.fold(
                    onSuccess = { discovered ->
                        val wsHint = discovered.workshopName?.let { " • کارگاه: $it" } ?: ""
                        "✅ اتصال موفق به پنل (${discovered.elapsedMs} میلی‌ثانیه)$wsHint"
                    },
                    onFailure = { err ->
                        "❌ ${err.message ?: "خطا در اتصال به پنل"}"
                    }
                )
                state.copy(
                    isTestingConnection = false,
                    connectionTestResult = message
                )
            }
        }
    }

    fun connectAndSavePanel(panelUrl: String, onConnected: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestResult = null) }
            val result = client.discoverAndTestPanel(panelUrl)
            result.onSuccess { discovered ->
                config.savePanelConfig(
                    panelUrl = discovered.panelUrl,
                    supabaseUrl = discovered.supabaseUrl,
                    anonKey = discovered.anonKey
                )
                val discoveredWsName = discovered.workshopName?.trim().orEmpty()
                if (!CustomerCallCache.isGenericWorkshopName(discoveredWsName)) {
                    WorkshopNameHolder.current = discoveredWsName
                    CustomerCallCache.saveWorkshopName(getApplication(), discoveredWsName)
                }
                _uiState.update {
                    val savedPanel = config.getPanelUrl()
                    it.copy(
                        isTestingConnection = false,
                        panelUrl = savedPanel,
                        invoiceRouteTemplate = config.getInvoiceRouteTemplate(savedPanel),
                        supabaseHost = config.getSupabaseHost(),
                        isServerConfigured = config.isConfigured(),
                        workshop = if (!CustomerCallCache.isGenericWorkshopName(discoveredWsName)) {
                            it.workshop.copy(name = discoveredWsName)
                        } else {
                            it.workshop
                        },
                        connectionTestResult = null,
                        errorMessage = null
                    )
                }
                showToast("اتصال به پنل (${discovered.panelUrl}) با موفقیت برقرار شد.")
                if (_uiState.value.isLoggedIn) {
                    refreshAll()
                    restartAutoSyncLoop()
                }
                onConnected()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestResult = "❌ ${err.message ?: "خطا در اتصال به پنل"}"
                    )
                }
            }
        }
    }

    fun clearConnectionTestResult() {
        _uiState.update { it.copy(connectionTestResult = null) }
    }

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val res = client.signInWithPassword(email, password)
            res.onSuccess { session ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLoggedIn = true,
                        managerEmail = session.email,
                        errorMessage = null
                    )
                }
                refreshAll()
                restartAutoSyncLoop()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "خطا در ورود به سامانه"
                    )
                }
            }
        }
    }

    fun signOut() {
        autoSyncJob?.cancel()
        autoSyncJob = null
        retryQueueJob?.cancel()
        retryQueueJob = null
        flushQueueJob?.cancel()
        flushQueueJob = null
        refreshJob?.cancel()
        refreshJob = null
        liveLocationsJob?.cancel()
        liveLocationsJob = null
        neshanAiAnalysisJob?.cancel()
        neshanAiAnalysisJob = null
        lastSyncCompletedNanos = null
        config.clearSession()
        config.setManualOfflineMode(false)
        WorkshopNameHolder.current = "منشی هوشمند"
        WorkshopNameHolder.supportPhone = ""
        _uiState.update {
            it.copy(
                isLoggedIn = false,
                managerEmail = "",
                isManualOfflineMode = false,
                isFlushingSyncQueue = false,
                pendingSyncQueue = emptyList(),
                lastSyncedTimeLabel = "",
                isRefreshingLiveLocations = false,
                liveLocationsLastUpdatedLabel = "",
                liveLocationsError = null,
                workshop = WorkshopSettings(),
                orders = emptyList(),
                drivers = emptyList(),
                settlements = emptyList(),
                tariffs = emptyList(),
                customers = emptyList(),
                chatMessages = emptyList(),
                neshanCandidates = emptyList(),
                isSearchingNeshan = false,
                neshanSearchError = null,
                neshanAiAddressState = NeshanAiAddressUiState.Idle,
                pendingOpenWashingMenu = false,
                washingEntryAlertBanner = null,
                pendingOpenSettlementMenu = false,
                settlementEntryAlertBanner = null,
                referredSettlementIds = emptySet(),
                errorMessage = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            persistenceMutex.withLock {
                CustomerCallCache.clearAll(getApplication())
                OfflineDataCache.clearAll(getApplication())
                OfflineSyncQueue.clearAll(getApplication())
                WashingEntryAlertManager.resetOnSignOut(getApplication())
                SettlementEntryAlertManager.resetOnSignOut(getApplication())
            }
        }
    }

    // =========================================================================
    // Sync All Data from Supabase
    // =========================================================================

    fun refreshAll() {
        val onlineNow = networkMonitor.refreshConnectivity()
        _uiState.update { it.copy(isOnline = onlineNow) }
        if (_uiState.value.isManualOfflineMode) {
            showToast("حالت آفلاین فعال است؛ برای دریافت اطلاعات از سرور حالت آفلاین را خاموش کنید.")
            return
        }
        if (!onlineNow) {
            showToast("اینترنت در دسترس نیست؛ نمایش آخرین نسخه ذخیره‌شده آفلاین.")
            return
        }
        val pending = OfflineSyncQueue.getAll(getApplication())
        if (pending.isNotEmpty()) {
            flushSyncQueueInternal(silent = false, triggerRefreshAfter = true)
            return
        }
        refreshAllInternal(silent = false)
    }

    private fun refreshAllInternal(silent: Boolean) {
        if (!config.isConfigured() || config.loadSession() == null) return
        if (_uiState.value.isManualOfflineMode || !networkMonitor.isOnline.value) return
        if (refreshJob?.isActive == true) return
        if (silent && (_uiState.value.isLoading || _uiState.value.isSyncing)) return

        refreshJob = viewModelScope.launch {
            _uiState.update {
                if (silent) it.copy(isSyncing = true)
                else it.copy(isSyncing = true, errorMessage = null)
            }
            try {
                // قفل اشتراک: وقتی پنل قفل است دیتابیس به‌جای خطا لیست خالی برمی‌دهد؛ پس قبل از هر چیز
                // وضعیت را می‌پرسیم و نه لیست‌ها و نه حافظه‌ی تشخیص تماس را با داده‌ی خالی بازنویسی می‌کنیم.
                val sub = runCatching { client.fetchSubscriptionState() }.getOrNull()
                if (sub?.locked == true) {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            subscriptionLocked = true,
                            subscriptionMessage = sub.message
                                ?: "اشتراک این قالیشویی منقضی یا تعلیق شده است. برای تمدید با پشتیبانی تماس بگیرید.",
                            errorMessage = null
                        )
                    }
                    return@launch
                }
                if (_uiState.value.subscriptionLocked) {
                    _uiState.update { it.copy(subscriptionLocked = false, subscriptionMessage = null) }
                }
                coroutineScope {
                    val wsDeferred = async { runCatching { client.fetchWorkshopSettings() } }
                    val tariffsDeferred = async { runCatching { client.fetchTariffs() } }
                    val customersDeferred = async { runCatching { client.fetchCustomers() } }
                    val driversDeferred = async { runCatching { client.fetchDrivers() } }
                    val ordersDeferred = async { runCatching { client.fetchOrders() } }
                    val settlementsDeferred = async { runCatching { client.fetchSettlements() } }
                    val chatDeferred = async { runCatching { client.fetchChatMessages() } }

                    val wsRes = wsDeferred.await()
                    val ws = wsRes.getOrNull()
                    val tariffsRes = tariffsDeferred.await()
                    val customersRes = customersDeferred.await()
                    val driversRes = driversDeferred.await()
                    val ordersRes = ordersDeferred.await()
                    val settlementsRes = settlementsDeferred.await()
                    val chatRes = chatDeferred.await()
                    val expiredError = listOfNotNull(
                        wsRes.exceptionOrNull(),
                        tariffsRes.exceptionOrNull(),
                        customersRes.exceptionOrNull(),
                        ordersRes.exceptionOrNull(),
                        driversRes.exceptionOrNull(),
                        settlementsRes.exceptionOrNull(),
                        chatRes.exceptionOrNull()
                    ).firstOrNull { it is SessionExpiredException }

                    if (expiredError != null) {
                        signOut()
                        _uiState.update {
                            it.copy(
                                isSyncing = false,
                                errorMessage = expiredError.message
                            )
                        }
                        return@coroutineScope
                    }

                    val firstError = listOfNotNull(
                        ordersRes.exceptionOrNull(),
                        driversRes.exceptionOrNull(),
                        settlementsRes.exceptionOrNull()
                    ).firstOrNull()

                    if (ws != null) {
                        WorkshopNameHolder.current = ws.name
                        WorkshopNameHolder.supportPhone = ws.phones.firstOrNull().orEmpty()
                    }

                    val allNetworkFailed = ordersRes.isFailure && customersRes.isFailure && driversRes.isFailure
                    val syncTimeLabel = if (!allNetworkFailed) {
                        FarsiUtils.toFarsiDigits(
                            SimpleDateFormat("HH:mm", Locale.US).format(Date())
                        )
                    } else {
                        _uiState.value.lastSyncedTimeLabel
                    }
                    if (!allNetworkFailed) {
                        lastSyncCompletedNanos = System.nanoTime()
                    }

                    var syncedOrdersSnapshot: List<Order> = emptyList()
                    var syncedCustomersSnapshot: List<Customer> = emptyList()
                    var syncedDriversSnapshot: List<Driver> = emptyList()
                    var syncedWorkshopName = WorkshopNameHolder.current
                    var updatedStateSnapshot: ManagerUiState? = null
                    _uiState.update { current ->
                        val mergedCustomers = customersRes.getOrElse { current.customers }
                        val mergedOrders = ordersRes.getOrElse { current.orders }
                        val mergedDrivers = driversRes.getOrElse {
                            current.drivers.ifEmpty {
                                OfflineDataCache.loadDrivers(getApplication()).ifEmpty {
                                    CustomerCallCache.getCachedDrivers(getApplication())
                                }
                            }
                        }
                        val mergedWorkshop = ws ?: current.workshop
                        syncedOrdersSnapshot = mergedOrders
                        syncedCustomersSnapshot = mergedCustomers
                        syncedDriversSnapshot = mergedDrivers
                        syncedWorkshopName = mergedWorkshop.name
                        val nextState = current.copy(
                            isSyncing = false,
                            lastSyncedTimeLabel = syncTimeLabel,
                            workshop = mergedWorkshop,
                            tariffs = tariffsRes.getOrElse { current.tariffs },
                            customers = mergedCustomers,
                            drivers = mergedDrivers,
                            orders = mergedOrders,
                            settlements = settlementsRes.getOrElse { current.settlements },
                            chatMessages = DriverChatUtils.enrichMessagesWithDriverNames(
                                messages = chatRes.getOrElse { current.chatMessages },
                                drivers = mergedDrivers
                            ),
                            errorMessage = if (silent || (firstError != null && isNetworkException(firstError))) {
                                current.errorMessage
                            } else {
                                firstError?.message
                            }
                        )
                        updatedStateSnapshot = nextState
                        nextState
                    }
                    updatedStateSnapshot?.let { snapshotState ->
                        persistOfflineSnapshotFromState(snapshotState)
                        viewModelScope.launch(Dispatchers.IO) {
                            persistenceMutex.withLock {
                                if (!_uiState.value.isLoggedIn) return@withLock
                                if (ws != null) {
                                    CustomerCallCache.saveWorkshopName(getApplication(), ws.name)
                                }
                                OfflineDataCache.saveDrivers(
                                    context = getApplication(),
                                    drivers = syncedDriversSnapshot
                                )
                                CustomerCallCache.saveCustomersAndOrders(
                                    context = getApplication(),
                                    customers = syncedCustomersSnapshot,
                                    orders = syncedOrdersSnapshot,
                                    workshopName = syncedWorkshopName
                                )
                                CustomerCallCache.saveDrivers(
                                    context = getApplication(),
                                    drivers = syncedDriversSnapshot
                                )
                            }
                        }
                    }
                    if (ordersRes.isSuccess) {
                        handleNewWashingEntriesIfAny(syncedOrdersSnapshot, syncedWorkshopName)
                    }
                    if (settlementsRes.isSuccess || ordersRes.isSuccess) {
                        handleNewSettlementEntriesIfAny(
                            settlements = if (settlementsRes.isSuccess) updatedStateSnapshot?.settlements else null,
                            orders = if (ordersRes.isSuccess) syncedOrdersSnapshot else null,
                            workshopName = syncedWorkshopName
                        )
                    }
                    if (!silent) {
                        restartAutoSyncLoop()
                    }
                }
            } catch (e: Exception) {
                val netErr = isNetworkException(e)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        errorMessage = if (silent || netErr) it.errorMessage else (e.message ?: "خطا در همگام‌سازی داده‌ها")
                    )
                }
                if (!silent && netErr) {
                    showToast("اتصال اینترنت برقرار نیست؛ داده‌های کش آفلاین نمایش داده می‌شوند.")
                }
            }
        }
    }

    // =========================================================================
    // قفل اشتراک + پیامک‌ها + انبار (در پنل فقط سمت مرورگر انجام می‌شود؛ اینجا هم‌ارز آن)
    // =========================================================================

    private fun isNotLocked(): Boolean {
        if (_uiState.value.subscriptionLocked) {
            _uiState.update { it.copy(errorMessage = it.subscriptionMessage ?: "اشتراک پنل فعال نیست.") }
            return false
        }
        return true
    }

    private fun resolveSmsParams(
        template: SmsTemplate?,
        defaults: List<Pair<String, String>>,
        values: Map<String, String>,
        fallbackByName: (String) -> String
    ): List<Pair<String, String>> {
        if (template == null || template.parameters.isEmpty()) return defaults
        return template.parameters.map { p ->
            val v = values[p.valueTemplate].orEmpty().ifBlank { fallbackByName(p.name.uppercase()) }
            p.name to v
        }
    }

    private fun sendPatternSms(
        eventKey: String,
        logId: String,
        recipientName: String,
        phone: String,
        orderOrCode: String,
        messageText: String,
        templateId: Long,
        params: List<Pair<String, String>>
    ) {
        viewModelScope.launch {
            val reserved = runCatching {
                client.insertSmsLogIfNew(logId, recipientName, phone, orderOrCode, messageText, eventKey)
            }.getOrDefault("")
            if (reserved == null) return@launch // قبلاً ارسال شده
            val ok = runCatching { client.sendSmsPattern(phone, templateId, params) }.getOrDefault(false)
            if (reserved.isNotBlank()) client.updateSmsLogStatus(reserved, if (ok) "delivered" else "failed")
        }
    }

    private fun sendOrderCreatedSms(order: Order) {
        if (order.customerPhone.isBlank()) return
        viewModelScope.launch {
            val tpl = runCatching { client.fetchSmsTemplates() }.getOrNull()
                ?.firstOrNull { it.stageKey == "order_created" && it.isAutoSend && !it.templateId.isNullOrBlank() }
                ?: return@launch
            val templateId = tpl.templateId?.toLongOrNull() ?: return@launch
            val title = _uiState.value.workshop.name.ifBlank { "قالیشویی" }
            val name = order.customerName.ifBlank { "مشتری گرامی" }
            val values = mapOf(
                "customerName" to name,
                "trackingCode" to order.trackingCode,
                "subscriptionCode" to order.subscriptionCode,
                "customerAddress" to order.customerAddress,
                "workshopName" to title
            )
            val params = resolveSmsParams(
                tpl,
                defaults = listOf("NAME" to name, "TITLE" to title, "ORDERID" to order.trackingCode),
                values = values
            ) { n ->
                when (n) {
                    "NAME" -> name
                    "ORDERID" -> order.trackingCode
                    "CODE" -> order.subscriptionCode
                    "ADDRESS" -> order.customerAddress
                    else -> title
                }
            }
            sendPatternSms(
                eventKey = "${order.id}:order_created",
                logId = "SMS-${System.currentTimeMillis()}-oc",
                recipientName = order.customerName,
                phone = order.customerPhone,
                orderOrCode = order.trackingCode,
                messageText = tpl.messagePattern,
                templateId = templateId,
                params = params
            )
        }
    }

    private fun sendJoinedClubSms(customer: Customer) {
        if (customer.phone.isBlank()) return
        viewModelScope.launch {
            val tpl = runCatching { client.fetchSmsTemplates() }.getOrNull()
                ?.firstOrNull { it.stageKey == "customer_joined_club" || it.id == "TPL-CUSTOMER-JOINED-CLUB" }
            if (!(tpl?.isAutoSend ?: true)) return@launch
            val title = _uiState.value.workshop.name.ifBlank { "قالیشویی" }
            val name = customer.name.ifBlank { "مشتری گرامی" }
            val values = mapOf("customerName" to name, "subscriptionCode" to customer.subscriptionCode, "workshopName" to title)
            val params = resolveSmsParams(
                tpl,
                defaults = listOf("NAME" to name, "TITLE" to title, "CODE" to customer.subscriptionCode),
                values = values
            ) { n ->
                when (n) {
                    "CODE" -> customer.subscriptionCode
                    "NAME" -> name
                    else -> title
                }
            }
            sendPatternSms(
                eventKey = "${customer.id}:customer_joined_club",
                logId = "SMS-${System.currentTimeMillis()}-club",
                recipientName = customer.name,
                phone = customer.phone,
                orderOrCode = customer.subscriptionCode,
                messageText = tpl?.messagePattern?.takeIf { it.isNotBlank() }
                    ?: "ثبت‌نام شما در $title انجام شد. کد اشتراک شما: ${customer.subscriptionCode}",
                templateId = tpl?.templateId?.toLongOrNull() ?: 162749L,
                params = params
            )
        }
    }

    /** پیامک «آماده/در مسیر تحویل» (قالب ۵۶۲۴۶۰) هنگام رفتن سفارش به مراحل تحویل، مثل پنل. */
    private fun maybeSendDeliverySms(order: Order, newStage: WashStage) {
        if (newStage != WashStage.OUT_FOR_DELIVERY &&
            newStage != WashStage.READY_FOR_DELIVERY &&
            newStage != WashStage.RETURNED_TO_CLEAN_WAREHOUSE
        ) return
        if (order.customerPhone.isBlank()) return
        viewModelScope.launch {
            val tpl = runCatching { client.fetchSmsTemplates() }.getOrNull()
                ?.firstOrNull { it.stageKey == "ready_for_delivery" && it.isAutoSend && !it.templateId.isNullOrBlank() }
                ?: return@launch
            val templateId = tpl.templateId?.toLongOrNull() ?: return@launch
            val title = _uiState.value.workshop.name.ifBlank { "قالیشویی" }
            val name = order.customerName.ifBlank { "مشتری گرامی" }
            val address = order.customerAddress.ifBlank { "آدرس ثبت‌شده" }
            val values = mapOf(
                "customerName" to name,
                "trackingCode" to order.trackingCode,
                "customerAddress" to order.customerAddress,
                "workshopName" to title,
                "subscriptionCode" to order.subscriptionCode
            )
            val params = resolveSmsParams(
                tpl,
                defaults = listOf("NAME" to name, "ORDERID" to order.trackingCode, "ADDRESS" to address, "TITLE" to title),
                values = values
            ) { n ->
                when (n) {
                    "NAME" -> name
                    "ORDERID" -> order.trackingCode
                    "ADDRESS" -> address
                    "CODE" -> order.subscriptionCode
                    else -> title
                }
            }
            sendPatternSms(
                eventKey = "${order.id}:delivery_562460",
                logId = "SMS-${System.currentTimeMillis()}-dl",
                recipientName = order.customerName,
                phone = order.customerPhone,
                orderOrCode = order.trackingCode,
                messageText = tpl.messagePattern,
                templateId = templateId,
                params = params
            )
        }
    }

    /** کسر مواد مصرفی انبار بر اساس متراژ سفارش (usage_per_meter × متراژ)، مثل ثبت سفارش در پنل. */
    private fun deductInventoryForOrder(totalArea: Double) {
        if (totalArea <= 0.0) return
        viewModelScope.launch {
            val items = runCatching { client.fetchInventory() }.getOrNull() ?: return@launch
            for (item in items) {
                if (item.usagePerMeter <= 0.0) continue
                val used = Math.round(item.usagePerMeter * totalArea * 10.0) / 10.0
                val newStock = (Math.round((item.currentStock - used) * 10.0) / 10.0).coerceAtLeast(0.0)
                runCatching { client.updateInventoryStock(item.id, newStock) }
            }
        }
    }

    // =========================================================================
    // Orders Creation / Edit / Delete
    // =========================================================================

    fun saveOrder(
        editingOrder: Order?,
        customerName: String,
        customerPhone: String,
        customerAddress: String,
        lat: Double?,
        lng: Double?,
        carpetsDraft: List<CarpetItem>,
        pickupDate: String,
        deliveryDate: String,
        discountAmount: Long,
        depositAmount: Long,
        paymentMethod: PaymentMethod,
        notes: String,
        assignedDriver: Driver?,
        existingSubscriptionCode: String?,
        onSaved: () -> Unit
    ) {
        if (!isNotLocked()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val state = _uiState.value
                val ws = state.workshop
                val nowIso = TimestampUtils.nowIsoUtc()

                val totalArea = Math.round(carpetsDraft.sumOf { it.area } * 100.0) / 100.0
                val totalAmount = carpetsDraft.sumOf { it.totalPrice }
                val taxAmount = PricingUtils.calcTax(totalAmount)
                val finalPayable = PricingUtils.calcFinalPayable(totalAmount, discountAmount)
                val safeDeposit = if (finalPayable > 0L) depositAmount.coerceIn(0L, finalPayable) else depositAmount.coerceAtLeast(0L)
                val remaining = (finalPayable - safeDeposit).coerceAtLeast(0L)
                val payStatus = when {
                    finalPayable > 0L && remaining == 0L -> PaymentStatus.PAID
                    safeDeposit > 0L -> PaymentStatus.DEPOSIT
                    else -> editingOrder?.paymentStatus ?: PaymentStatus.UNPAID
                }

                val stage = if (editingOrder != null) {
                    if (assignedDriver != null && editingOrder.stage == WashStage.REGISTERED) {
                        WashStage.PICKUP_ASSIGNED
                    } else {
                        editingOrder.stage
                    }
                } else {
                    if (assignedDriver != null) WashStage.PICKUP_ASSIGNED else WashStage.REGISTERED
                }

                val cleanPhone = CustomerCallCache.normalizePhone(customerPhone)
                    .ifBlank { FarsiUtils.toEnglishDigits(customerPhone).trim() }

                val onlineAvailable = canPerformOnlineRequest()

                // تطبیق دقیق و نرمال‌شده مشتری (ابتدا در کش، سپس در سرور) برای جلوگیری از ایجاد مشترک تکراری
                var matchedCustomer = state.customers.firstOrNull {
                    CustomerCallCache.phonesMatch(it.phone, cleanPhone)
                } ?: if (cleanPhone.isNotBlank() && onlineAvailable) {
                    runCatching { client.fetchCustomerByPhone(cleanPhone) }.getOrNull()
                } else {
                    null
                }

                var subCode = existingSubscriptionCode?.takeIf { it.isNotBlank() }
                    ?: matchedCustomer?.subscriptionCode
                    ?: ""

                var newlyCreatedCustomer: Customer? = null
                var queuedNewCustomer: Customer? = null
                if (matchedCustomer == null && editingOrder == null && cleanPhone.isNotBlank()) {
                    subCode = subCode.ifBlank {
                        FarsiUtils.getNextCustomerCode(
                            existingCodes = state.customers.map { it.subscriptionCode },
                            prefix = ws.customerCodePrefix,
                            startNumber = ws.customerCodeStartNumber
                        )
                    }
                    val newCustomer = Customer(
                        id = "cust_${System.currentTimeMillis()}",
                        subscriptionCode = subCode,
                        name = customerName.trim(),
                        phone = cleanPhone,
                        address = customerAddress.trim(),
                        lat = lat,
                        lng = lng,
                        createdAt = nowIso,
                        ordersCount = 1,
                        totalSpent = finalPayable
                    )
                    if (onlineAvailable) {
                        try {
                            val createdCustomer = client.createCustomer(newCustomer)
                            newlyCreatedCustomer = createdCustomer
                            CustomerCallCache.upsertCustomer(getApplication(), createdCustomer)
                            sendJoinedClubSms(createdCustomer)
                        } catch (conflict: SupabaseConflictException) {
                            val existingServerCust = client.fetchCustomerByPhone(cleanPhone)
                            if (existingServerCust != null) {
                                matchedCustomer = existingServerCust
                                subCode = existingServerCust.subscriptionCode.ifBlank { subCode }
                            } else {
                                throw conflict
                            }
                        } catch (e: Exception) {
                            if (isNetworkException(e)) {
                                newlyCreatedCustomer = newCustomer
                                queuedNewCustomer = newCustomer
                                CustomerCallCache.upsertCustomer(getApplication(), newCustomer)
                            } else {
                                throw e
                            }
                        }
                    } else {
                        newlyCreatedCustomer = newCustomer
                        queuedNewCustomer = newCustomer
                        CustomerCallCache.upsertCustomer(getApplication(), newCustomer)
                    }
                }

                var savedInOfflineQueue = false
                val savedOrder: Order
                if (editingOrder == null) {
                    val existingSeqs = state.orders.mapNotNull {
                        it.orderSequence ?: FarsiUtils.extractOrderSequence(it.trackingCode).takeIf { seq -> seq > 0 }
                    }
                    val serverMaxSeq = if (onlineAvailable && queuedNewCustomer == null) {
                        runCatching { client.fetchMaxOrderSequence() }.getOrNull() ?: 0
                    } else {
                        0
                    }
                    var nextSeq = maxOf(
                        FarsiUtils.getNextOrderSequence(existingSeqs, ws.orderCodeStartNumber),
                        serverMaxSeq + 1
                    )

                    fun buildOrderDraft(seq: Int): Order {
                        val trackingCode = FarsiUtils.generateOrderTrackingCode(
                            sequence = seq,
                            prefix = ws.orderCodePrefix,
                            includeYear = ws.orderCodeIncludeYear
                        )
                        val finalCarpets = carpetsDraft.mapIndexed { idx, item ->
                            val tag = item.tagCode.ifBlank { FarsiUtils.generateCarpetTagCode(seq, idx + 1) }
                            item.copy(
                                id = item.id.ifBlank { "c_${System.currentTimeMillis()}_${idx + 1}" },
                                tagCode = tag,
                                barcodeTag = item.barcodeTag.ifBlank { tag }
                            )
                        }
                        return Order(
                            id = trackingCode,
                            orderSequence = seq,
                            trackingCode = trackingCode,
                            subscriptionCode = subCode,
                            customerName = customerName.trim(),
                            customerPhone = cleanPhone,
                            customerAddress = customerAddress.trim(),
                            lat = lat,
                            lng = lng,
                            carpets = finalCarpets,
                            totalArea = totalArea,
                            totalAmount = totalAmount,
                            depositAmount = safeDeposit,
                            prepaidAmount = safeDeposit,
                            remainingAmount = remaining,
                            discountAmount = discountAmount,
                            taxAmount = taxAmount,
                            finalPayable = finalPayable,
                            paymentMethod = paymentMethod,
                            paymentStatus = payStatus,
                            stage = stage,
                            driverId = assignedDriver?.id,
                            driverName = assignedDriver?.name,
                            officeSettled = false,
                            pickupDate = pickupDate.trim(),
                            deliveryDate = deliveryDate.trim(),
                            createdAt = nowIso,
                            updatedAt = nowIso,
                            notes = notes.trim()
                        )
                    }

                    if (!onlineAvailable || queuedNewCustomer != null) {
                        val offlineOrder = buildOrderDraft(nextSeq)
                        val queuePayload = JSONObject().apply {
                            put("order", OfflineDataCache.orderToJson(offlineOrder))
                            put("provisional_sequence", true)
                            if (queuedNewCustomer != null) {
                                put("new_customer", OfflineDataCache.customerToJson(queuedNewCustomer))
                            } else if (matchedCustomer != null) {
                                put("matched_customer_id", matchedCustomer.id)
                                put("matched_orders_count", matchedCustomer.ordersCount + 1)
                                put("matched_total_spent", matchedCustomer.totalSpent + finalPayable)
                            }
                        }
                        enqueueOfflineOperation(
                            OfflineSyncItem(
                                opType = OfflineSyncOpType.CREATE_ORDER,
                                title = "ثبت سفارش جدید (${offlineOrder.customerName})",
                                subtitle = "${offlineOrder.trackingCode} • ${FarsiUtils.toFarsiDigits(offlineOrder.carpets.size.toString())} تخته",
                                targetOrderId = offlineOrder.id,
                                trackingCode = offlineOrder.trackingCode,
                                payloadJson = queuePayload.toString()
                            )
                        )
                        savedOrder = offlineOrder
                        savedInOfflineQueue = true
                    } else {
                        var createdResult: Order? = null
                        var lastConflict: Exception? = null
                        var offlineFallbackOrder: Order? = null
                        for (attempt in 0 until 3) {
                            val orderObj = buildOrderDraft(nextSeq)
                            try {
                                createdResult = client.createOrder(orderObj)
                                break
                            } catch (conflict: SupabaseConflictException) {
                                lastConflict = conflict
                                nextSeq++
                            } catch (e: Exception) {
                                if (isNetworkException(e)) {
                                    offlineFallbackOrder = orderObj
                                    break
                                } else {
                                    throw e
                                }
                            }
                        }
                        if (createdResult != null) {
                            savedOrder = createdResult
                            sendOrderCreatedSms(createdResult)
                            deductInventoryForOrder(createdResult.totalArea)
                            if (matchedCustomer != null) {
                                val updatedCust = runCatching {
                                    client.updateCustomerStats(
                                        customerId = matchedCustomer.id,
                                        ordersCount = matchedCustomer.ordersCount + 1,
                                        totalSpent = matchedCustomer.totalSpent + finalPayable
                                    )
                                }.getOrNull()
                                if (updatedCust != null) {
                                    matchedCustomer = updatedCust
                                    CustomerCallCache.upsertCustomer(getApplication(), updatedCust)
                                }
                                val locSyncedCust = syncCustomerLocationFromOrder(matchedCustomer, createdResult)
                                if (locSyncedCust != null) {
                                    matchedCustomer = locSyncedCust
                                }
                            }
                        } else if (offlineFallbackOrder != null) {
                            val queuePayload = JSONObject().apply {
                                put("order", OfflineDataCache.orderToJson(offlineFallbackOrder))
                                put("provisional_sequence", true)
                                if (matchedCustomer != null) {
                                    put("matched_customer_id", matchedCustomer.id)
                                    put("matched_orders_count", matchedCustomer.ordersCount + 1)
                                    put("matched_total_spent", matchedCustomer.totalSpent + finalPayable)
                                }
                            }
                            enqueueOfflineOperation(
                                OfflineSyncItem(
                                    opType = OfflineSyncOpType.CREATE_ORDER,
                                    title = "ثبت سفارش جدید (${offlineFallbackOrder.customerName})",
                                    subtitle = "${offlineFallbackOrder.trackingCode} • ${FarsiUtils.toFarsiDigits(offlineFallbackOrder.carpets.size.toString())} تخته",
                                    targetOrderId = offlineFallbackOrder.id,
                                    trackingCode = offlineFallbackOrder.trackingCode,
                                    payloadJson = queuePayload.toString()
                                )
                            )
                            savedOrder = offlineFallbackOrder
                            savedInOfflineQueue = true
                        } else {
                            throw (lastConflict ?: Exception("خطای تکرار کد سفارش در سرور"))
                        }
                    }
                } else {
                    if (onlineAvailable) {
                        val latestServerOrder = runCatching { client.fetchOrderById(editingOrder.id) }.getOrNull()
                        if (latestServerOrder != null && FinancialSettlementUtils.hasServerFinancialConflict(editingOrder, latestServerOrder)) {
                            throw IllegalStateException(
                                "این سفارش هم‌زمان توسط راننده یا درگاه پرداخت تغییر یافته است. لطفاً ابتدا همگام‌سازی کنید تا اطلاعات پرداخت بازنویسی نشود."
                            )
                        }
                    }

                    val existingSeq = editingOrder.orderSequence
                        ?: FarsiUtils.extractOrderSequence(editingOrder.trackingCode).takeIf { it > 0 }
                        ?: 1
                    val finalCarpets = carpetsDraft.mapIndexed { idx, item ->
                        val tag = item.tagCode.ifBlank { FarsiUtils.generateCarpetTagCode(existingSeq, idx + 1) }
                        item.copy(
                            id = item.id.ifBlank { "c_${System.currentTimeMillis()}_${idx + 1}" },
                            tagCode = tag,
                            barcodeTag = item.barcodeTag.ifBlank { tag }
                        )
                    }

                    val financialChanged = FinancialSettlementUtils.hasFinancialChanges(
                        base = editingOrder,
                        newTotalAmount = totalAmount,
                        newDiscountAmount = discountAmount,
                        newDepositAmount = safeDeposit,
                        newPaymentMethod = paymentMethod
                    )

                    val patch = JSONObject().apply {
                        put("customer_name", customerName.trim())
                        put("customer_phone", cleanPhone)
                        put("customer_address", customerAddress.trim())
                        // مختصات فقط وقتی ارسال می‌شود که کاربر آن را تغییر داده باشد؛ وگرنه نسخه‌ی قدیمی فرم
                        // می‌تواند موقعیت تازه‌ی ثبت‌شده توسط راننده (اپ سفیر) را بازنویسی کند. 0.0 = نامشخص (ستون NOT NULL).
                        if (lat != editingOrder.lat || lng != editingOrder.lng) {
                            put("lat", lat ?: 0.0)
                            put("lng", lng ?: 0.0)
                        }
                        put("carpets", carpetsListToJsonArray(finalCarpets))
                        put("total_area", totalArea)
                        put("driver_id", (assignedDriver?.id ?: editingOrder.driverId) ?: JSONObject.NULL)
                        put("driver_name", (assignedDriver?.name ?: editingOrder.driverName) ?: JSONObject.NULL)
                        put("pickup_date", pickupDate.trim())
                        put("delivery_date", deliveryDate.trim())
                        put("notes", notes.trim())
                        put("updated_at", nowIso)
                        if (stage != editingOrder.stage) {
                            put("stage", stage.wireValue)
                        }
                        if (financialChanged) {
                            put("total_amount", totalAmount)
                            put("discount_amount", discountAmount)
                            put("tax_amount", taxAmount)
                            put("final_payable", finalPayable)
                            put("deposit_amount", safeDeposit)
                            put("prepaid_amount", safeDeposit)
                            put("remaining_amount", remaining)
                            put("payment_method", paymentMethod.wireValue)
                            put("payment_status", payStatus.wireValue)
                        }
                    }

                    val fallbackLocal = editingOrder.copy(
                        customerName = customerName.trim(),
                        customerPhone = cleanPhone,
                        customerAddress = customerAddress.trim(),
                        lat = lat,
                        lng = lng,
                        carpets = finalCarpets,
                        totalArea = totalArea,
                        totalAmount = if (financialChanged) totalAmount else editingOrder.totalAmount,
                        depositAmount = if (financialChanged) safeDeposit else editingOrder.depositAmount,
                        prepaidAmount = if (financialChanged) safeDeposit else editingOrder.prepaidAmount,
                        remainingAmount = if (financialChanged) remaining else editingOrder.remainingAmount,
                        discountAmount = if (financialChanged) discountAmount else editingOrder.discountAmount,
                        taxAmount = if (financialChanged) taxAmount else editingOrder.taxAmount,
                        finalPayable = if (financialChanged) finalPayable else editingOrder.finalPayable,
                        paymentMethod = if (financialChanged) paymentMethod else editingOrder.paymentMethod,
                        paymentStatus = if (financialChanged) payStatus else editingOrder.paymentStatus,
                        stage = stage,
                        driverId = assignedDriver?.id ?: editingOrder.driverId,
                        driverName = assignedDriver?.name ?: editingOrder.driverName,
                        pickupDate = pickupDate.trim(),
                        deliveryDate = deliveryDate.trim(),
                        updatedAt = nowIso,
                        notes = notes.trim()
                    )

                    fun enqueueEditPatch() {
                        enqueueOfflineOperation(
                            OfflineSyncItem(
                                opType = OfflineSyncOpType.UPDATE_ORDER,
                                title = "ویرایش سفارش ${editingOrder.trackingCode}",
                                subtitle = fallbackLocal.customerName,
                                targetOrderId = editingOrder.id,
                                trackingCode = editingOrder.trackingCode,
                                payloadJson = JSONObject().put("patch", patch).toString()
                            )
                        )
                        savedInOfflineQueue = true
                    }

                    savedOrder = if (onlineAvailable) {
                        try {
                            client.updateOrder(
                                orderId = editingOrder.id,
                                patch = patch,
                                fallbackTrackingCode = editingOrder.trackingCode
                            ) ?: fallbackLocal
                        } catch (e: Exception) {
                            if (isNetworkException(e)) {
                                enqueueEditPatch()
                                fallbackLocal
                            } else {
                                throw e
                            }
                        }
                    } else {
                        enqueueEditPatch()
                        fallbackLocal
                    }
                    if (!savedInOfflineQueue && matchedCustomer != null) {
                        val locSyncedCust = syncCustomerLocationFromOrder(matchedCustomer, savedOrder)
                        if (locSyncedCust != null) {
                            matchedCustomer = locSyncedCust
                        }
                    }
                }

                _uiState.update { st ->
                    val updatedCustomers = when {
                        newlyCreatedCustomer != null -> listOf(newlyCreatedCustomer) + st.customers.filterNot { it.id == newlyCreatedCustomer.id }
                        matchedCustomer != null -> {
                            val exists = st.customers.any { it.id == matchedCustomer.id }
                            if (exists) st.customers.map { if (it.id == matchedCustomer.id) matchedCustomer else it }
                            else listOf(matchedCustomer) + st.customers
                        }
                        else -> st.customers
                    }
                    val updatedList = if (editingOrder == null) {
                        listOf(savedOrder) + st.orders.filterNot { it.id == savedOrder.id }
                    } else {
                        st.orders.map { if (it.id == savedOrder.id) savedOrder else it }
                    }
                    CustomerCallCache.saveCustomersAndOrders(
                        context = getApplication(),
                        customers = updatedCustomers,
                        orders = updatedList,
                        workshopName = st.workshop.name
                    )
                    st.copy(isLoading = false, orders = updatedList, customers = updatedCustomers)
                }
                persistOfflineSnapshotFromState()

                showToast(
                    when {
                        savedInOfflineQueue && editingOrder == null ->
                            "سفارش ${savedOrder.trackingCode} در صف همگام‌سازی آفلاین ذخیره شد و با اولین اتصال ارسال می‌شود."
                        savedInOfflineQueue ->
                            "ویرایش سفارش ${savedOrder.trackingCode} در صف همگام‌سازی ذخیره شد."
                        editingOrder == null ->
                            "سفارش ${savedOrder.trackingCode} با موفقیت ثبت و به سرور ارسال شد."
                        else ->
                            "تغییرات سفارش ${savedOrder.trackingCode} ذخیره شد."
                    }
                )
                onSaved()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "خطا در ذخیره سفارش"
                    )
                }
            }
        }
    }

    /**
     * هماهنگ‌سازی آدرس/مختصات «مشتری» با سفارشی که همین الان ذخیره شد (تا سفارش بعدی همان مشتری و
     * پنجره‌ی تشخیص تماس، آدرس و پین درست را نشان بدهند):
     *  - اگر مشتری مختصات ندارد و سفارش دارد → مختصات سفارش در پروفایل مشتری ثبت می‌شود.
     *  - اگر آدرس مشتری خالی است → آدرس سفارش ثبت می‌شود.
     *  - اگر آدرس سفارش با آدرس مشتری یکی است ولی پین بیش از حدود ۳۰ متر اصلاح شده → پین اصلاح‌شده ثبت می‌شود.
     * آدرس متفاوتِ یک سفارش (مثلاً تحویل در مکان دیگر) پروفایل مشتری را تغییر نمی‌دهد.
     * بهترین‌تلاش است: خطا لاگ می‌شود و ذخیره‌ی سفارش را خراب نمی‌کند. مقدار برگشتی null یعنی تغییری لازم نبود/انجام نشد.
     */
    private suspend fun syncCustomerLocationFromOrder(customer: Customer?, order: Order): Customer? {
        if (customer == null || customer.id.isBlank() || customer.id.startsWith("cust_")) return null
        val oLat = order.lat
        val oLng = order.lng
        val orderHasPin = oLat != null && oLng != null &&
            oLat in -85.0..85.0 && oLng in -180.0..180.0 &&
            (kotlin.math.abs(oLat) > 0.0001 || kotlin.math.abs(oLng) > 0.0001)
        val custLat = customer.lat
        val custLng = customer.lng
        val custHasPin = custLat != null && custLng != null
        fun norm(a: String) = a.trim().replace(Regex("\\s+"), " ")
        val orderAddr = norm(order.customerAddress)
        val sameAddress = orderAddr.isNotBlank() && orderAddr == norm(customer.address)

        val needAddress = customer.address.isBlank() && orderAddr.isNotBlank()
        val pinMovedMeaningfully = orderHasPin && oLat != null && oLng != null &&
            custLat != null && custLng != null && sameAddress &&
            (kotlin.math.abs(oLat - custLat) > 0.0003 || kotlin.math.abs(oLng - custLng) > 0.0003)
        val needPin = orderHasPin && (!custHasPin || pinMovedMeaningfully)
        if (!needAddress && !needPin) return null

        return try {
            val updated = client.updateCustomerLocation(
                customerId = customer.id,
                address = if (needAddress) orderAddr else null,
                lat = if (needPin) oLat else null,
                lng = if (needPin) oLng else null
            )
            if (updated != null) CustomerCallCache.upsertCustomer(getApplication(), updated)
            updated
        } catch (e: SessionExpiredException) {
            _uiState.update { it.copy(errorMessage = e.message) }
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ManagerViewModel", "syncCustomerLocationFromOrder failed: ${e.message}")
            null
        }
    }

    fun deleteOrder(order: Order) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            fun applyLocalDeleteAndQueue() {
                enqueueOfflineOperation(
                    OfflineSyncItem(
                        opType = OfflineSyncOpType.DELETE_ORDER,
                        title = "حذف سفارش ${order.trackingCode}",
                        subtitle = order.customerName,
                        targetOrderId = order.id,
                        trackingCode = order.trackingCode,
                        payloadJson = JSONObject().put("order_id", order.id).toString()
                    )
                )
                _uiState.update { st ->
                    st.copy(
                        isLoading = false,
                        orders = st.orders.filterNot { it.id == order.id }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("حذف سفارش ${order.trackingCode} در صف همگام‌سازی ذخیره شد.")
            }

            if (!canPerformOnlineRequest()) {
                applyLocalDeleteAndQueue()
                return@launch
            }
            try {
                client.deleteOrder(order.id)
                _uiState.update { st ->
                    st.copy(
                        isLoading = false,
                        orders = st.orders.filterNot { it.id == order.id }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("سفارش ${order.trackingCode} حذف شد.")
            } catch (e: Exception) {
                if (isNetworkException(e)) {
                    applyLocalDeleteAndQueue()
                } else {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = e.message ?: "خطا در حذف سفارش")
                    }
                }
            }
        }
    }

    // =========================================================================
    // Collection & Distribution Driver Dispatch
    // =========================================================================

    fun assignOrderToDriver(order: Order, driver: Driver, targetStage: WashStage) {
        assignOrdersBatchToDriver(listOf(order), driver, targetStage)
    }

    fun assignOrdersBatchToDriver(ordersList: List<Order>, driver: Driver, targetStage: WashStage) {
        if (ordersList.isEmpty()) return
        if (!isNotLocked()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            var onlineCount = 0
            var queuedCount = 0
            val todayStr = FarsiUtils.getCurrentJalaliDate()
            val updatedMap = mutableMapOf<String, Order>()
            val onlineAvailable = canPerformOnlineRequest()

            for (order in ordersList) {
                val newSmsHistory = order.smsSentHistory +
                    "تخصیص به سفیر ${driver.name} (${targetStage.persianLabel}) در تاریخ $todayStr"
                val patch = JSONObject().apply {
                    put("driver_id", driver.id)
                    put("driver_name", driver.name)
                    put("stage", targetStage.wireValue)
                    put("sms_sent_history", JSONArray(newSmsHistory))
                    put("updated_at", TimestampUtils.nowIsoUtc())
                }
                val localUpdated = order.copy(
                    driverId = driver.id,
                    driverName = driver.name,
                    stage = targetStage,
                    smsSentHistory = newSmsHistory
                )
                if (!onlineAvailable) {
                    enqueueOfflineOperation(
                        OfflineSyncItem(
                            opType = OfflineSyncOpType.UPDATE_ORDER,
                            title = "اعزام راننده ${driver.name} (${order.trackingCode})",
                            subtitle = targetStage.persianLabel,
                            targetOrderId = order.id,
                            trackingCode = order.trackingCode,
                            payloadJson = JSONObject().put("patch", patch).toString()
                        )
                    )
                    updatedMap[order.id] = localUpdated
                    queuedCount++
                } else {
                    try {
                        val updated = client.updateOrder(
                            orderId = order.id,
                            patch = patch,
                            fallbackTrackingCode = order.trackingCode
                        ) ?: localUpdated
                        updatedMap[order.id] = updated
                        onlineCount++
                        maybeSendDeliverySms(updated, targetStage)
                    } catch (e: Exception) {
                        if (isNetworkException(e)) {
                            enqueueOfflineOperation(
                                OfflineSyncItem(
                                    opType = OfflineSyncOpType.UPDATE_ORDER,
                                    title = "اعزام راننده ${driver.name} (${order.trackingCode})",
                                    subtitle = targetStage.persianLabel,
                                    targetOrderId = order.id,
                                    trackingCode = order.trackingCode,
                                    payloadJson = JSONObject().put("patch", patch).toString()
                                )
                            )
                            updatedMap[order.id] = localUpdated
                            queuedCount++
                        } else {
                            _uiState.update { it.copy(errorMessage = e.message) }
                        }
                    }
                }
            }

            _uiState.update { st ->
                val mergedOrders = st.orders.map { updatedMap[it.id] ?: it }
                CustomerCallCache.saveCustomersAndOrders(
                    context = getApplication(),
                    customers = st.customers,
                    orders = mergedOrders,
                    workshopName = st.workshop.name
                )
                st.copy(
                    isSyncing = false,
                    orders = mergedOrders
                )
            }
            persistOfflineSnapshotFromState()
            if (queuedCount > 0) {
                showToast(
                    "${FarsiUtils.toFarsiDigits(queuedCount.toString())} تخصیص راننده (${driver.name}) در صف همگام‌سازی آفلاین ذخیره شد."
                )
            } else if (onlineCount > 0) {
                showToast(
                    "${FarsiUtils.toFarsiDigits(onlineCount.toString())} سفارش برای راننده ${driver.name} ارسال شد و در اپ راننده قابل مشاهده است."
                )
            }
        }
    }

    fun unassignDriver(order: Order, resetStage: WashStage) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            val patch = JSONObject().apply {
                put("driver_id", JSONObject.NULL)
                put("driver_name", JSONObject.NULL)
                put("stage", resetStage.wireValue)
                put("updated_at", TimestampUtils.nowIsoUtc())
            }
            val localUpdated = order.copy(
                driverId = null,
                driverName = null,
                stage = resetStage
            )
            fun applyLocalAndQueue() {
                enqueueOfflineOperation(
                    OfflineSyncItem(
                        opType = OfflineSyncOpType.UPDATE_ORDER,
                        title = "لغو تخصیص راننده (${order.trackingCode})",
                        subtitle = order.customerName,
                        targetOrderId = order.id,
                        trackingCode = order.trackingCode,
                        payloadJson = JSONObject().put("patch", patch).toString()
                    )
                )
                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        orders = st.orders.map { if (it.id == order.id) localUpdated else it }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("لغو تخصیص سفارش ${order.trackingCode} در صف همگام‌سازی ذخیره شد.")
            }

            if (!canPerformOnlineRequest()) {
                applyLocalAndQueue()
                return@launch
            }
            try {
                val updated = client.updateOrder(
                    orderId = order.id,
                    patch = patch,
                    fallbackTrackingCode = order.trackingCode
                ) ?: localUpdated
                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        orders = st.orders.map { if (it.id == order.id) updated else it }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("تخصیص راننده برای سفارش ${order.trackingCode} لغو شد.")
            } catch (e: Exception) {
                if (isNetworkException(e)) {
                    applyLocalAndQueue()
                } else {
                    _uiState.update { it.copy(isSyncing = false, errorMessage = e.message) }
                }
            }
        }
    }

    fun updateOrderLocation(order: Order, lat: Double, lng: Double) {
        viewModelScope.launch {
            val patch = JSONObject().put("lat", lat).put("lng", lng)
            val localUpdated = order.copy(lat = lat, lng = lng)
            fun applyLocalAndQueue() {
                enqueueOfflineOperation(
                    OfflineSyncItem(
                        opType = OfflineSyncOpType.UPDATE_ORDER,
                        title = "بروزرسانی موقعیت سفارش ${order.trackingCode}",
                        subtitle = order.customerName,
                        targetOrderId = order.id,
                        trackingCode = order.trackingCode,
                        payloadJson = JSONObject().put("patch", patch).toString()
                    )
                )
                _uiState.update { st ->
                    st.copy(orders = st.orders.map { if (it.id == order.id) localUpdated else it })
                }
                persistOfflineSnapshotFromState()
                showToast("موقعیت سفارش ${order.trackingCode} در صف همگام‌سازی ذخیره شد.")
            }

            if (!canPerformOnlineRequest()) {
                applyLocalAndQueue()
                return@launch
            }
            try {
                val updated = client.updateOrder(
                    orderId = order.id,
                    patch = patch,
                    fallbackTrackingCode = order.trackingCode
                ) ?: localUpdated
                _uiState.update { st ->
                    st.copy(orders = st.orders.map { if (it.id == order.id) updated else it })
                }
                persistOfflineSnapshotFromState()
            } catch (e: Exception) {
                if (isNetworkException(e)) {
                    applyLocalAndQueue()
                } else {
                    _uiState.update { it.copy(errorMessage = e.message ?: "خطا در ذخیره موقعیت سفارش") }
                }
            }
        }
    }

    fun updateOrderStage(order: Order, newStage: WashStage) {
        if (!isNotLocked()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            val nowIso = TimestampUtils.nowIsoUtc()
            val shouldClearAssignedDriver = newStage == WashStage.READY_FOR_DELIVERY ||
                newStage == WashStage.RETURNED_TO_CLEAN_WAREHOUSE ||
                newStage == WashStage.REGISTERED
            val (patch, localUpdated) = Companion.buildStageTransitionPatch(order, newStage, nowIso)

            fun applyLocalStageAndQueue() {
                enqueueOfflineOperation(
                    OfflineSyncItem(
                        opType = OfflineSyncOpType.UPDATE_ORDER,
                        title = "تغییر مرحله سفارش ${order.trackingCode}",
                        subtitle = "${order.customerName} ← ${newStage.persianLabel}",
                        targetOrderId = order.id,
                        trackingCode = order.trackingCode,
                        payloadJson = JSONObject().put("patch", patch).toString()
                    )
                )
                var updatedOrdersSnapshot: List<Order> = emptyList()
                _uiState.update { st ->
                    updatedOrdersSnapshot = st.orders.map { if (it.id == order.id) localUpdated else it }
                    CustomerCallCache.saveCustomersAndOrders(
                        context = getApplication(),
                        customers = st.customers,
                        orders = updatedOrdersSnapshot,
                        workshopName = st.workshop.name
                    )
                    st.copy(
                        isSyncing = false,
                        orders = updatedOrdersSnapshot
                    )
                }
                persistOfflineSnapshotFromState()
                if (!order.stage.isInWashingMenu && localUpdated.stage.isInWashingMenu) {
                    handleNewWashingEntriesIfAny(updatedOrdersSnapshot, _uiState.value.workshop.name)
                }
                if (!SettlementEntryAlertManager.isUnsettledOrderEntry(order) &&
                    SettlementEntryAlertManager.isUnsettledOrderEntry(localUpdated)
                ) {
                    handleNewSettlementEntriesIfAny(
                        settlements = null,
                        orders = updatedOrdersSnapshot,
                        workshopName = _uiState.value.workshop.name
                    )
                }
                showToast("وضعیت سفارش ${order.trackingCode} به «${newStage.persianLabel}» تغییر و در صف همگام‌سازی ذخیره شد.")
            }

            if (!canPerformOnlineRequest()) {
                applyLocalStageAndQueue()
                return@launch
            }
            try {
                val remoteUpdated = client.updateOrder(
                    orderId = order.id,
                    patch = patch,
                    fallbackTrackingCode = order.trackingCode
                ) ?: throw IllegalStateException(
                    "تغییر وضعیت سفارش ${order.trackingCode} در پنل ثبت نشد؛ لطفاً همگام‌سازی کنید یا دسترسی حساب را بررسی نمایید."
                )
                val updated = if (shouldClearAssignedDriver && (!remoteUpdated.driverId.isNullOrBlank() || !remoteUpdated.driverName.isNullOrBlank())) {
                    remoteUpdated.copy(driverId = null, driverName = null)
                } else {
                    remoteUpdated
                }
                maybeSendDeliverySms(updated, newStage)
                var updatedOrdersSnapshot: List<Order> = emptyList()
                _uiState.update { st ->
                    updatedOrdersSnapshot = st.orders.map { if (it.id == order.id) updated else it }
                    CustomerCallCache.saveCustomersAndOrders(
                        context = getApplication(),
                        customers = st.customers,
                        orders = updatedOrdersSnapshot,
                        workshopName = st.workshop.name
                    )
                    st.copy(
                        isSyncing = false,
                        orders = updatedOrdersSnapshot
                    )
                }
                persistOfflineSnapshotFromState()
                if (!order.stage.isInWashingMenu && updated.stage.isInWashingMenu) {
                    handleNewWashingEntriesIfAny(updatedOrdersSnapshot, _uiState.value.workshop.name)
                }
                if (!SettlementEntryAlertManager.isUnsettledOrderEntry(order) &&
                    SettlementEntryAlertManager.isUnsettledOrderEntry(updated)
                ) {
                    handleNewSettlementEntriesIfAny(
                        settlements = null,
                        orders = updatedOrdersSnapshot,
                        workshopName = _uiState.value.workshop.name
                    )
                }
                showToast("وضعیت سفارش ${order.trackingCode} به «${updated.stage.persianLabel}» تغییر یافت و با پنل همگام شد.")
            } catch (e: Exception) {
                if (isNetworkException(e)) {
                    applyLocalStageAndQueue()
                } else {
                    _uiState.update { it.copy(isSyncing = false, errorMessage = e.message) }
                }
            }
        }
    }

    // =========================================================================
    // Driver Office Settlements (Transactional Rollback & Accurate Breakdown)
    // =========================================================================

    private suspend fun rollbackPatchedOrders(originals: List<Order>) {
        for (orig in originals) {
            runCatching {
                val revertPatch = JSONObject().apply {
                    put("office_settled", orig.officeSettled)
                    put("office_settled_at", orig.officeSettledAt ?: JSONObject.NULL)
                    put("payment_status", orig.paymentStatus.wireValue)
                    put("payment_method", orig.paymentMethod.wireValue)
                    put("remaining_amount", orig.remainingAmount)
                    put("prepaid_amount", orig.prepaidAmount)
                    put("stage", orig.stage.wireValue)
                }
                client.updateOrder(orig.id, revertPatch)
            }
        }
    }

    fun approveSettlement(settlement: DriverOfficeSettlement) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            val patchedOriginals = mutableListOf<Order>()
            val nowIso = TimestampUtils.nowIsoUtc()
            val approvedAtText = "${FarsiUtils.getCurrentJalaliDateTime()} (تایید مدیر)"
            val allOrders = _uiState.value.orders

            val matchedOrders = FinancialSettlementUtils.matchSettlementOrders(settlement, allOrders)
            if (matchedOrders.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        errorMessage = "سفارش مرتبط با این سند تسویه یافت نشد. ابتدا لیست را همگام‌سازی کنید."
                    )
                }
                return@launch
            }

            fun buildOrderSettlementPatch(ord: Order): Pair<JSONObject, Order> {
                val fullPay = if (ord.finalPayable > 0L) ord.finalPayable
                else (ord.totalAmount + ord.taxAmount - ord.discountAmount).coerceAtLeast(0L)
                val newStage = if (ord.stage == WashStage.READY_FOR_DELIVERY || ord.stage == WashStage.OUT_FOR_DELIVERY || ord.stage == WashStage.DELIVERED) {
                    WashStage.OFFICE_SETTLED
                } else {
                    ord.stage
                }
                val orderPatch = JSONObject().apply {
                    put("office_settled", true)
                    put("office_settled_at", ord.officeSettledAt ?: nowIso)
                    put("payment_status", PaymentStatus.PAID.wireValue)
                    put("remaining_amount", 0L)
                    put("prepaid_amount", fullPay)
                    put("stage", newStage.wireValue)
                }
                val localOrd = ord.copy(
                    officeSettled = true,
                    officeSettledAt = ord.officeSettledAt ?: nowIso,
                    paymentStatus = PaymentStatus.PAID,
                    remainingAmount = 0L,
                    prepaidAmount = fullPay,
                    stage = newStage
                )
                return orderPatch to localOrd
            }

            val settlePatch = JSONObject().apply {
                put("status", SettlementStatus.APPROVED.wireValue)
                put("approved_at", approvedAtText)
                put("order_ids", JSONArray(matchedOrders.map { it.id }))
            }

            fun applyLocalApproveAndQueue() {
                val localOrdMap = mutableMapOf<String, Order>()
                val orderPatchesArr = JSONArray()
                for (ord in matchedOrders) {
                    val (patch, localOrd) = buildOrderSettlementPatch(ord)
                    localOrdMap[ord.id] = localOrd
                    orderPatchesArr.put(JSONObject().apply {
                        put("order_id", ord.id)
                        put("tracking_code", ord.trackingCode)
                        put("patch", patch)
                    })
                }
                val localSettle = settlement.copy(
                    status = SettlementStatus.APPROVED,
                    approvedAt = approvedAtText,
                    orderIds = matchedOrders.map { it.id }
                )
                enqueueOfflineOperation(
                    OfflineSyncItem(
                        opType = OfflineSyncOpType.UPDATE_SETTLEMENT,
                        title = "تأیید تسویه راننده ${settlement.driverName}",
                        subtitle = "${FarsiUtils.toFarsiDigits(matchedOrders.size.toString())} سفارش",
                        payloadJson = JSONObject().apply {
                            put("settlement_id", settlement.id)
                            put("patch", settlePatch)
                            put("order_patches", orderPatchesArr)
                        }.toString()
                    )
                )
                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        settlements = st.settlements.map { if (it.id == settlement.id) localSettle else it },
                        orders = st.orders.map { localOrdMap[it.id] ?: it }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("تأیید تسویه ${settlement.driverName} در صف همگام‌سازی ذخیره شد.")
            }

            if (!canPerformOnlineRequest()) {
                applyLocalApproveAndQueue()
                return@launch
            }

            try {
                val updatedOrdersMap = mutableMapOf<String, Order>()
                for (ord in matchedOrders) {
                    val (orderPatch, _) = buildOrderSettlementPatch(ord)
                    val updatedOrd = client.updateOrder(ord.id, orderPatch, fallbackTrackingCode = ord.trackingCode)
                        ?: throw IllegalStateException("خطا در به‌روزرسانی سفارش ${ord.trackingCode} هنگام تسویه")
                    patchedOriginals.add(ord)
                    updatedOrdersMap[ord.id] = updatedOrd
                }

                val updatedSettle = client.updateSettlement(settlement.id, settlePatch)
                    ?: throw IllegalStateException("خطا در ثبت تأیید سند تسویه روی سرور")

                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        settlements = st.settlements.map { if (it.id == settlement.id) updatedSettle else it },
                        orders = st.orders.map { updatedOrdersMap[it.id] ?: it }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("تسویه‌حساب ${settlement.driverName} تأیید و فاکتورهای مرتبط تسویه نهایی شدند.")
            } catch (e: Exception) {
                if (isNetworkException(e) && patchedOriginals.isEmpty()) {
                    applyLocalApproveAndQueue()
                } else {
                    rollbackPatchedOrders(patchedOriginals)
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            errorMessage = e.message ?: "خطا در تأیید تسویه؛ تغییرات برگردانده شد."
                        )
                    }
                }
            }
        }
    }

    fun rejectSettlement(settlement: DriverOfficeSettlement) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            val approvedAtText = "${FarsiUtils.getCurrentJalaliDateTime()} (رد توسط مدیر)"
            val patch = JSONObject().apply {
                put("status", SettlementStatus.REJECTED.wireValue)
                put("approved_at", approvedAtText)
            }
            val localRejected = settlement.copy(
                status = SettlementStatus.REJECTED,
                approvedAt = approvedAtText
            )
            fun applyLocalRejectAndQueue() {
                enqueueOfflineOperation(
                    OfflineSyncItem(
                        opType = OfflineSyncOpType.UPDATE_SETTLEMENT,
                        title = "رد تسویه ${settlement.driverName}",
                        subtitle = settlement.id,
                        payloadJson = JSONObject().apply {
                            put("settlement_id", settlement.id)
                            put("patch", patch)
                        }.toString()
                    )
                )
                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        settlements = st.settlements.map { if (it.id == settlement.id) localRejected else it }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("رد درخواست تسویه ${settlement.id} در صف همگام‌سازی ذخیره شد.")
            }

            if (!canPerformOnlineRequest()) {
                applyLocalRejectAndQueue()
                return@launch
            }
            try {
                val updated = client.updateSettlement(settlement.id, patch) ?: localRejected
                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        settlements = st.settlements.map { if (it.id == settlement.id) updated else it }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("درخواست تسویه ${settlement.id} رد شد.")
            } catch (e: Exception) {
                if (isNetworkException(e)) {
                    applyLocalRejectAndQueue()
                } else {
                    _uiState.update { it.copy(isSyncing = false, errorMessage = e.message) }
                }
            }
        }
    }

    fun createNewSettlement(
        driver: Driver,
        selectedOrders: List<Order>,
        dateText: String,
        notes: String,
        paymentMethodOverrides: Map<String, PaymentMethod> = emptyMap(),
        onDone: () -> Unit
    ) {
        if (selectedOrders.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, errorMessage = null) }
            val patchedOriginals = mutableListOf<Order>()
            var createdSettlementId: String? = null
            try {
                val breakdown = FinancialSettlementUtils.calculateBreakdown(selectedOrders, paymentMethodOverrides)
                if (breakdown.unpaidOrdersCount > 0) {
                    throw IllegalStateException(
                        "برای ${FarsiUtils.toFarsiDigits(breakdown.unpaidOrdersCount.toString())} سفارش روش پرداخت (نقدی، پوز، کارت‌به‌کارت یا آنلاین) انتخاب نشده است."
                    )
                }

                val nowIso = TimestampUtils.nowIsoUtc()
                val approvedText = "${dateText.ifBlank { FarsiUtils.getCurrentJalaliDate() }} - ${FarsiUtils.formatShortTime(System.currentTimeMillis())}"

                val newSettlement = DriverOfficeSettlement(
                    id = FinancialSettlementUtils.generateSettlementId(),
                    driverId = driver.id,
                    driverName = driver.name,
                    date = dateText.ifBlank { FarsiUtils.getCurrentJalaliDate() },
                    totalCash = breakdown.totalCash,
                    totalPos = breakdown.totalPos,
                    totalCardToCard = breakdown.totalCardToCard,
                    totalOnline = breakdown.totalOnline,
                    totalAmount = breakdown.driverCollectedTotal,
                    ordersCount = selectedOrders.size,
                    returnedOrdersCount = 0,
                    orderIds = selectedOrders.map { it.id },
                    status = SettlementStatus.APPROVED,
                    createdAt = nowIso,
                    approvedAt = approvedText,
                    notes = notes.trim().ifBlank {
                        "تسویه مستقیم با مدیر - شامل ${FarsiUtils.toFarsiDigits(selectedOrders.size.toString())} سفارش"
                    }
                )

                fun buildPatchForOrder(ord: Order): Pair<JSONObject, Order> {
                    val fullPay = if (ord.finalPayable > 0L) ord.finalPayable
                    else (ord.totalAmount + ord.taxAmount - ord.discountAmount).coerceAtLeast(0L)
                    val actualMethod = paymentMethodOverrides[ord.id] ?: ord.paymentMethod
                    val newStage = if (ord.stage == WashStage.DELIVERED || ord.stage == WashStage.OUT_FOR_DELIVERY || ord.stage == WashStage.READY_FOR_DELIVERY) {
                        WashStage.OFFICE_SETTLED
                    } else {
                        ord.stage
                    }
                    val patch = JSONObject().apply {
                        put("office_settled", true)
                        put("office_settled_at", nowIso)
                        put("payment_status", PaymentStatus.PAID.wireValue)
                        put("payment_method", actualMethod.wireValue)
                        put("remaining_amount", 0L)
                        put("prepaid_amount", fullPay)
                        put("stage", newStage.wireValue)
                    }
                    val localOrd = ord.copy(
                        officeSettled = true,
                        officeSettledAt = nowIso,
                        paymentStatus = PaymentStatus.PAID,
                        paymentMethod = actualMethod,
                        remainingAmount = 0L,
                        prepaidAmount = fullPay,
                        stage = newStage
                    )
                    return patch to localOrd
                }

                fun applyLocalSettlementAndQueue() {
                    val orderPatchesArr = JSONArray()
                    val updatedOrdersMap = mutableMapOf<String, Order>()
                    for (ord in selectedOrders) {
                        val (patch, localOrd) = buildPatchForOrder(ord)
                        updatedOrdersMap[ord.id] = localOrd
                        orderPatchesArr.put(JSONObject().apply {
                            put("order_id", ord.id)
                            put("tracking_code", ord.trackingCode)
                            put("patch", patch)
                        })
                    }
                    enqueueOfflineOperation(
                        OfflineSyncItem(
                            opType = OfflineSyncOpType.CREATE_SETTLEMENT,
                            title = "سند تسویه ${driver.name}",
                            subtitle = "${FarsiUtils.toFarsiDigits(selectedOrders.size.toString())} سفارش",
                            payloadJson = JSONObject().apply {
                                put("settlement", OfflineDataCache.settlementToJson(newSettlement))
                                put("order_patches", orderPatchesArr)
                            }.toString()
                        )
                    )
                    _uiState.update { st ->
                        st.copy(
                            isSyncing = false,
                            settlements = listOf(newSettlement) + st.settlements.filterNot { it.id == newSettlement.id },
                            orders = st.orders.map { updatedOrdersMap[it.id] ?: it }
                        )
                    }
                    persistOfflineSnapshotFromState()
                    showToast("سند تسویه ${newSettlement.id} در صف همگام‌سازی آفلاین ذخیره شد.")
                    onDone()
                }

                if (!canPerformOnlineRequest()) {
                    applyLocalSettlementAndQueue()
                    return@launch
                }

                val savedSettle = try {
                    client.createSettlement(newSettlement)
                } catch (e: Exception) {
                    if (isNetworkException(e)) {
                        applyLocalSettlementAndQueue()
                        return@launch
                    } else {
                        throw e
                    }
                }
                createdSettlementId = savedSettle.id

                val updatedOrdersMap = mutableMapOf<String, Order>()
                for (ord in selectedOrders) {
                    val (patch, _) = buildPatchForOrder(ord)
                    val updatedOrd = client.updateOrder(ord.id, patch, fallbackTrackingCode = ord.trackingCode)
                        ?: throw IllegalStateException("خطا در تسویه سفارش ${ord.trackingCode}")
                    patchedOriginals.add(ord)
                    updatedOrdersMap[ord.id] = updatedOrd
                }

                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        settlements = listOf(savedSettle) + st.settlements.filterNot { it.id == savedSettle.id },
                        orders = st.orders.map { updatedOrdersMap[it.id] ?: it }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("سند تسویه ${savedSettle.id} برای ${driver.name} با موفقیت ثبت شد.")
                onDone()
            } catch (e: Exception) {
                rollbackPatchedOrders(patchedOriginals)
                createdSettlementId?.let { id -> runCatching { client.deleteSettlement(id) } }
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        errorMessage = e.message ?: "خطا در ثبت تسویه؛ سند برگردانده شد."
                    )
                }
            }
        }
    }

    fun deleteSettlement(settlement: DriverOfficeSettlement) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            fun applyLocalDeleteAndQueue() {
                enqueueOfflineOperation(
                    OfflineSyncItem(
                        opType = OfflineSyncOpType.DELETE_SETTLEMENT,
                        title = "حذف سند تسویه ${settlement.driverName}",
                        subtitle = settlement.id,
                        payloadJson = JSONObject().put("settlement_id", settlement.id).toString()
                    )
                )
                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        settlements = st.settlements.filterNot { it.id == settlement.id }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("حذف سند تسویه ${settlement.id} در صف همگام‌سازی ذخیره شد.")
            }

            if (!canPerformOnlineRequest()) {
                applyLocalDeleteAndQueue()
                return@launch
            }
            try {
                client.deleteSettlement(settlement.id)
                _uiState.update { st ->
                    st.copy(
                        isSyncing = false,
                        settlements = st.settlements.filterNot { it.id == settlement.id }
                    )
                }
                persistOfflineSnapshotFromState()
                showToast("سند تسویه ${settlement.id} حذف شد.")
            } catch (e: Exception) {
                if (isNetworkException(e)) {
                    applyLocalDeleteAndQueue()
                } else {
                    _uiState.update { it.copy(isSyncing = false, errorMessage = e.message) }
                }
            }
        }
    }

    // =========================================================================
    // Neshan Maps Search & Reverse Geocode
    // =========================================================================

    private fun resolveSearchAnchor(
        ws: WorkshopSettings,
        focusLat: Double?,
        focusLng: Double?
    ): Pair<Double, Double> {
        val hasValidWsCoords = ws.lat in 24.0..41.0 && ws.lng in 43.0..64.0
        val hasDefaultTehranPlaceholder = kotlin.math.abs(ws.lat - 35.7219) < 0.0005 &&
            kotlin.math.abs(ws.lng - 51.3347) < 0.0005 &&
            ws.city.isBlank()
        val validFocusLat = focusLat?.takeIf { it in 24.0..41.0 }
        val validFocusLng = focusLng?.takeIf { it in 43.0..64.0 }

        // برای جستجو در کل شهر، مرکز شهر/کارگاه مبنا قرار می‌گیرد تا زوم نقشه در یک محله نتایج را محدود نکند
        val useWorkshopCityAnchor = hasValidWsCoords && !hasDefaultTehranPlaceholder && (
            validFocusLat == null || validFocusLng == null ||
                kotlin.math.hypot(ws.lat - validFocusLat, ws.lng - validFocusLng) < 0.8
            )
        val anchorLat = if (useWorkshopCityAnchor) ws.lat else (validFocusLat ?: ws.lat)
        val anchorLng = if (useWorkshopCityAnchor) ws.lng else (validFocusLng ?: ws.lng)
        return anchorLat to anchorLng
    }

    fun searchNeshan(term: String, focusLat: Double? = null, focusLng: Double? = null) {
        val cleanTerm = term.trim()
        neshanSearchJob?.cancel()
        if (cleanTerm.length < 2) {
            _uiState.update {
                it.copy(
                    isSearchingNeshan = false,
                    neshanCandidates = emptyList(),
                    neshanSearchError = null
                )
            }
            return
        }

        val snapshot = _uiState.value
        val ws = snapshot.workshop
        val (anchorLat, anchorLng) = resolveSearchAnchor(ws, focusLat, focusLng)
        val canUseNetworkMap = isDeviceOnlineForExternalLookup() &&
            snapshot.voiceEngineMode != VoiceEngineMode.STRICT_OFFLINE

        neshanSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingNeshan = true, neshanSearchError = null) }
            try {
                val plan = withContext(Dispatchers.Default) {
                    OfflinePersianAddressAnalyzer.extractQueryPlan(
                        rawAddress = cleanTerm,
                        workshopCity = ws.city,
                        workshopAddress = ws.address
                    )
                }
                val searchCity = plan.detectedCity.ifBlank { ws.city }

                val mergedMap = LinkedHashMap<String, NeshanCandidate>()
                fun addUniqueCandidates(list: List<NeshanCandidate>) {
                    list.forEach { cand ->
                        val key = String.format(
                            Locale.US,
                            "%.4f,%.4f,%s",
                            cand.lat,
                            cand.lng,
                            cand.title.trim().take(24)
                        )
                        if (!mergedMap.containsKey(key)) {
                            mergedMap[key] = cand
                        }
                    }
                }

                var lastFailure: Throwable? = null
                var hadCleanSuccess = false

                if (canUseNetworkMap) {
                    val queriesToTry = buildList {
                        if (plan.queryWithPlaque.isNotBlank()) add(plan.queryWithPlaque)
                        if (plan.primaryNeshanQuery.isNotBlank() && plan.primaryNeshanQuery != plan.queryWithPlaque) {
                            add(plan.primaryNeshanQuery)
                        }
                        if (plan.fallbackNeshanQuery.isNotBlank() &&
                            plan.fallbackNeshanQuery != plan.primaryNeshanQuery &&
                            plan.fallbackNeshanQuery != plan.queryWithPlaque
                        ) {
                            add(plan.fallbackNeshanQuery)
                        }
                        if (cleanTerm != plan.queryWithPlaque &&
                            cleanTerm != plan.primaryNeshanQuery &&
                            cleanTerm != plan.fallbackNeshanQuery
                        ) {
                            add(cleanTerm)
                        }
                    }
                    for (q in queriesToTry) {
                        val res = client.searchNeshanAddress(
                            term = q,
                            lat = anchorLat,
                            lng = anchorLng,
                            city = searchCity,
                            customApiKey = ws.neshanApiKey
                        )
                        if (res.isSuccess) {
                            hadCleanSuccess = true
                            lastFailure = null
                            addUniqueCandidates(res.getOrNull().orEmpty())
                            if (mergedMap.size >= 8) break
                        } else {
                            lastFailure = res.exceptionOrNull()
                        }
                    }
                }

                // ادغام سوابق مشتریان و بانک محلات آفلاین برای غنی‌سازی یا کار بدون اینترنت
                val localMatches = withContext(Dispatchers.Default) {
                    OfflinePersianAddressAnalyzer.buildLocalOfflineCandidates(
                        rawAddress = cleanTerm,
                        queryPlan = plan,
                        customers = snapshot.customers,
                        orders = snapshot.orders,
                        workshop = ws,
                        anchorLat = anchorLat,
                        anchorLng = anchorLng,
                        includeGenericCityFallback = mergedMap.isEmpty()
                    )
                }
                val usedOfflineFallbackOnly = mergedMap.isEmpty()
                addUniqueCandidates(localMatches)

                val allCandidates = mergedMap.values.toList()
                if (allCandidates.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isSearchingNeshan = false,
                            neshanCandidates = emptyList(),
                            neshanSearchError = if (!hadCleanSuccess && lastFailure != null) {
                                lastFailure.localizedMessage ?: "نتیجه‌ای برای «$cleanTerm» یافت نشد."
                            } else {
                                "نتیجه‌ای برای «$cleanTerm» پیدا نشد."
                            }
                        )
                    }
                    return@launch
                }

                val ranked = withContext(Dispatchers.Default) {
                    OfflinePersianAddressAnalyzer.rankCandidatesWithMetrics(
                        rawAddress = cleanTerm,
                        queryPlan = plan,
                        candidates = allCandidates,
                        anchorLat = anchorLat,
                        anchorLng = anchorLng,
                        isOfflineLocalSource = usedOfflineFallbackOnly
                    )
                }

                val enrichedCandidates = ranked.map { item ->
                    item.candidate.copy(
                        similarityPercent = item.similarityPercent,
                        distanceKm = item.distanceKm,
                        extractedAddress = item.extractedAddress,
                        matchReason = item.reason,
                        confidence = item.confidence
                    )
                }

                _uiState.update {
                    it.copy(
                        isSearchingNeshan = false,
                        neshanCandidates = enrichedCandidates,
                        neshanSearchError = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ManagerViewModel", "searchNeshan failed", e)
                _uiState.update {
                    it.copy(
                        isSearchingNeshan = false,
                        neshanCandidates = emptyList(),
                        neshanSearchError = e.localizedMessage ?: "خطا در جستجوی آدرس"
                    )
                }
            }
        }
    }

    private fun formatAiAddressError(e: Exception): String {
        val rawMsg = e.localizedMessage.orEmpty()
        val lower = rawMsg.lowercase()
        return when {
            "app check" in lower || "403" in lower ->
                "سرویس ابری گوگل در این شبکه در دسترس نیست؛ لطفاً از حالت تحلیل آفلاین استفاده کنید."
            "quota" in lower || "429" in lower || "resource_exhausted" in lower || "resource exhausted" in lower ->
                "سهمیه درخواست هوش مصنوعی موقتاً پر شده است؛ لطفاً چند لحظه بعد دوباره تلاش کنید."
            isNetworkException(e) ->
                "خطا در برقراری ارتباط اینترنتی؛ تحلیل آفلاین فعال است."
            rawMsg.isNotBlank() -> rawMsg
            else -> "خطا در تحلیل آدرس؛ می‌توانید نقطه را دستی روی نقشه انتخاب کنید."
        }
    }

    fun analyzeStep1AddressWithAi(
        rawAddress: String,
        focusLat: Double? = null,
        focusLng: Double? = null
    ) {
        val cleanRaw = rawAddress.trim()
        neshanAiAnalysisJob?.cancel()
        if (cleanRaw.length < 3) {
            _uiState.update {
                it.copy(
                    isSearchingNeshan = false,
                    neshanAiAddressState = NeshanAiAddressUiState.Error(
                        sourceAddress = rawAddress,
                        message = "برای تحلیل آدرس، ابتدا نشانی دقیق‌تری وارد کنید."
                    )
                )
            }
            return
        }

        val snapshot = _uiState.value
        val ws = snapshot.workshop
        val mode = snapshot.voiceEngineMode
        val canUseNetworkMap = isDeviceOnlineForExternalLookup() && mode != VoiceEngineMode.STRICT_OFFLINE
        val useFirebaseGemini = mode == VoiceEngineMode.FIREBASE_GEMINI && canUseNetworkMap

        neshanAiAnalysisJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearchingNeshan = false,
                    neshanSearchError = null,
                    neshanAiAddressState = NeshanAiAddressUiState.Analyzing(
                        sourceAddress = cleanRaw,
                        statusMessage = if (useFirebaseGemini) {
                            "در حال تحلیل آدرس مرحله اول با هوش مصنوعی..."
                        } else {
                            "در حال تحلیل آفلاین آدرس مرحله اول..."
                        }
                    )
                )
            }
            try {
                // مرحله ۱: استخراج ساختار آدرس به‌صورت پیش‌فرض کاملاً آفلاین (بدون App Check / VPN)
                val plan = if (useFirebaseGemini) {
                    try {
                        neshanAddressAiAnalyzer.extractNeshanQueries(
                            rawAddress = cleanRaw,
                            workshopCity = ws.city,
                            workshopAddress = ws.address
                        )
                    } catch (e: TimeoutCancellationException) {
                        coroutineContext.ensureActive()
                        Log.w("ManagerViewModel", "Gemini query extraction timed out; using offline analyzer", e)
                        withContext(Dispatchers.Default) {
                            OfflinePersianAddressAnalyzer.extractQueryPlan(cleanRaw, ws.city, ws.address)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("ManagerViewModel", "Gemini query extraction unavailable; using offline analyzer", e)
                        withContext(Dispatchers.Default) {
                            OfflinePersianAddressAnalyzer.extractQueryPlan(cleanRaw, ws.city, ws.address)
                        }
                    }
                } else {
                    withContext(Dispatchers.Default) {
                        OfflinePersianAddressAnalyzer.extractQueryPlan(
                            rawAddress = cleanRaw,
                            workshopCity = ws.city,
                            workshopAddress = ws.address
                        )
                    }
                }

                val searchCity = plan.detectedCity.ifBlank { ws.city }
                val (anchorLat, anchorLng) = resolveSearchAnchor(ws, focusLat, focusLng)

                var candidates: List<NeshanCandidate> = emptyList()
                var usedOfflineLocalCandidates = false

                // مرحله ۲: اگر اینترنت و نقشه فعال بود، جستجو روی نقشه بلد/OSM؛ در غیر این صورت یا نبود نتیجه -> سوابق و بانک محلات آفلاین
                if (canUseNetworkMap) {
                    val primaryDisplayQuery = plan.queryWithPlaque.ifBlank { plan.primaryNeshanQuery }
                    _uiState.update {
                        it.copy(
                            isSearchingNeshan = true,
                            neshanAiAddressState = NeshanAiAddressUiState.Analyzing(
                                sourceAddress = cleanRaw,
                                statusMessage = "در حال جستجو روی نقشه بلد برای «$primaryDisplayQuery»..."
                            )
                        )
                    }

                    val queriesToTry = buildList {
                        if (plan.queryWithPlaque.isNotBlank()) add(plan.queryWithPlaque)
                        if (plan.primaryNeshanQuery.isNotBlank() && plan.primaryNeshanQuery != plan.queryWithPlaque) {
                            add(plan.primaryNeshanQuery)
                        }
                        if (plan.fallbackNeshanQuery.isNotBlank() &&
                            plan.fallbackNeshanQuery != plan.primaryNeshanQuery &&
                            plan.fallbackNeshanQuery != plan.queryWithPlaque
                        ) {
                            add(plan.fallbackNeshanQuery)
                        }
                        if (cleanRaw != plan.queryWithPlaque &&
                            cleanRaw != plan.primaryNeshanQuery &&
                            cleanRaw != plan.fallbackNeshanQuery
                        ) {
                            add(cleanRaw)
                        }
                    }

                    for (q in queriesToTry) {
                        val searchResult = client.searchNeshanAddress(
                            term = q,
                            lat = anchorLat,
                            lng = anchorLng,
                            city = searchCity,
                            customApiKey = ws.neshanApiKey
                        )
                        if (searchResult.isSuccess) {
                            val list = searchResult.getOrNull().orEmpty()
                            if (list.isNotEmpty()) {
                                candidates = list
                                break
                            }
                        }
                    }
                }

                if (candidates.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isSearchingNeshan = false,
                            neshanAiAddressState = NeshanAiAddressUiState.Analyzing(
                                sourceAddress = cleanRaw,
                                statusMessage = "در حال تطبیق آفلاین با سوابق مشتریان و محلات شهر..."
                            )
                        )
                    }
                    candidates = withContext(Dispatchers.Default) {
                        OfflinePersianAddressAnalyzer.buildLocalOfflineCandidates(
                            rawAddress = cleanRaw,
                            queryPlan = plan,
                            customers = snapshot.customers,
                            orders = snapshot.orders,
                            workshop = ws,
                            anchorLat = anchorLat,
                            anchorLng = anchorLng
                        )
                    }
                    usedOfflineLocalCandidates = true
                }

                if (candidates.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isSearchingNeshan = false,
                            neshanCandidates = emptyList(),
                            neshanSearchError = null,
                            neshanAiAddressState = NeshanAiAddressUiState.NoMatch(
                                sourceAddress = cleanRaw,
                                searchedQuery = plan.primaryNeshanQuery.ifBlank { cleanRaw },
                                message = "مورد نزدیکی برای «${plan.primaryNeshanQuery.ifBlank { cleanRaw }}» پیدا نشد. می‌توانید پین را روی نقشه جابه‌جا کنید یا مرحله را رد کنید."
                            )
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        neshanCandidates = candidates,
                        neshanAiAddressState = NeshanAiAddressUiState.Analyzing(
                            sourceAddress = cleanRaw,
                            statusMessage = "در حال استخراج نزدیک‌ترین آدرس..."
                        )
                    )
                }

                // مرحله ۳: رتبه‌بندی گزینه‌ها و ساخت آدرس تمیز به‌صورت آفلاین روی دستگاه
                val match = if (useFirebaseGemini && !usedOfflineLocalCandidates) {
                    try {
                        neshanAddressAiAnalyzer.selectBestNeshanMatch(
                            rawAddress = cleanRaw,
                            queryPlan = plan,
                            candidates = candidates
                        )
                    } catch (e: TimeoutCancellationException) {
                        coroutineContext.ensureActive()
                        Log.w("ManagerViewModel", "Gemini match ranking timed out; using offline ranker", e)
                        withContext(Dispatchers.Default) {
                            OfflinePersianAddressAnalyzer.rankBestCandidateOffline(
                                rawAddress = cleanRaw,
                                queryPlan = plan,
                                candidates = candidates,
                                anchorLat = anchorLat,
                                anchorLng = anchorLng,
                                isOfflineLocalSource = false
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("ManagerViewModel", "Gemini match ranking unavailable; using offline ranker", e)
                        withContext(Dispatchers.Default) {
                            OfflinePersianAddressAnalyzer.rankBestCandidateOffline(
                                rawAddress = cleanRaw,
                                queryPlan = plan,
                                candidates = candidates,
                                anchorLat = anchorLat,
                                anchorLng = anchorLng,
                                isOfflineLocalSource = false
                            )
                        }
                    }
                } else {
                    withContext(Dispatchers.Default) {
                        OfflinePersianAddressAnalyzer.rankBestCandidateOffline(
                            rawAddress = cleanRaw,
                            queryPlan = plan,
                            candidates = candidates,
                            anchorLat = anchorLat,
                            anchorLng = anchorLng,
                            isOfflineLocalSource = usedOfflineLocalCandidates
                        )
                    }
                }

                val rankedAll = withContext(Dispatchers.Default) {
                    OfflinePersianAddressAnalyzer.rankCandidatesWithMetrics(
                        rawAddress = cleanRaw,
                        queryPlan = plan,
                        candidates = candidates,
                        anchorLat = anchorLat,
                        anchorLng = anchorLng,
                        isOfflineLocalSource = usedOfflineLocalCandidates
                    )
                }
                val enrichedByCandidate = rankedAll.associateBy { it.candidate }
                val enrichedTop = match.selectedCandidate.let { sel ->
                    val metrics = enrichedByCandidate[sel]
                    sel.copy(
                        similarityPercent = metrics?.similarityPercent,
                        distanceKm = metrics?.distanceKm,
                        extractedAddress = match.extractedAddress,
                        matchReason = match.reason,
                        confidence = match.confidence
                    )
                }
                val reordered = buildList {
                    add(enrichedTop)
                    rankedAll.forEach { item ->
                        if (item.candidate != match.selectedCandidate) {
                            add(
                                item.candidate.copy(
                                    similarityPercent = item.similarityPercent,
                                    distanceKm = item.distanceKm,
                                    extractedAddress = item.extractedAddress,
                                    matchReason = item.reason,
                                    confidence = item.confidence
                                )
                            )
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        isSearchingNeshan = false,
                        neshanCandidates = reordered,
                        neshanSearchError = null,
                        neshanAiAddressState = NeshanAiAddressUiState.Success(
                            sourceAddress = cleanRaw,
                            extractedAddress = match.extractedAddress,
                            selectedCandidate = enrichedTop,
                            confidence = match.confidence,
                            reason = match.reason
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(
                        isSearchingNeshan = false,
                        neshanAiAddressState = NeshanAiAddressUiState.Error(
                            sourceAddress = cleanRaw,
                            message = "مهلت زمانی تحلیل آدرس تمام شد؛ لطفاً دوباره تلاش کنید."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("ManagerViewModel", "analyzeStep1AddressWithAi failed", e)
                val errMsg = formatAiAddressError(e)
                _uiState.update {
                    it.copy(
                        isSearchingNeshan = false,
                        neshanAiAddressState = NeshanAiAddressUiState.Error(
                            sourceAddress = cleanRaw,
                            message = errMsg
                        )
                    )
                }
            }
        }
    }

    fun clearAiAddressAnalysis() {
        neshanAiAnalysisJob?.cancel()
        neshanAiAnalysisJob = null
        _uiState.update {
            it.copy(
                neshanAiAddressState = NeshanAiAddressUiState.Idle,
                isSearchingNeshan = false
            )
        }
    }

    fun clearNeshanCandidates() {
        neshanSearchJob?.cancel()
        neshanSearchJob = null
        neshanAiAnalysisJob?.cancel()
        neshanAiAnalysisJob = null
        _uiState.update {
            it.copy(
                neshanCandidates = emptyList(),
                isSearchingNeshan = false,
                neshanSearchError = null,
                neshanAiAddressState = NeshanAiAddressUiState.Idle
            )
        }
    }

    // =========================================================================
    // Driver Chat
    // =========================================================================

    fun refreshChatMessages() {
        if (!canPerformOnlineRequest()) return
        viewModelScope.launch {
            runCatching { client.fetchChatMessages() }
                .onSuccess { list ->
                    val currentDrivers = _uiState.value.drivers
                    val hasUnknownSenderDriver = list.any { msg ->
                        !msg.isFromOffice &&
                            !msg.driverId.isNullOrBlank() &&
                            DriverChatUtils.findDriverForChatMessage(msg, currentDrivers) == null
                    }
                    val effectiveDrivers = if (currentDrivers.isEmpty() || hasUnknownSenderDriver) {
                        runCatching { client.fetchDrivers() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: currentDrivers
                    } else {
                        currentDrivers
                    }
                    val enrichedMessages = DriverChatUtils.enrichMessagesWithDriverNames(list, effectiveDrivers)
                    _uiState.update { state ->
                        state.copy(
                            drivers = if (effectiveDrivers.isNotEmpty()) effectiveDrivers else state.drivers,
                            chatMessages = enrichedMessages
                        )
                    }
                }
        }
        refreshDriverLiveLocations(silent = true)
    }

    fun refreshDriverLiveLocations(silent: Boolean = true) {
        if (!canPerformOnlineRequest()) return
        if (liveLocationsJob?.isActive == true) return
        liveLocationsJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isRefreshingLiveLocations = true, liveLocationsError = null) }
            }
            try {
                val currentDrivers = _uiState.value.drivers
                if (currentDrivers.isEmpty()) {
                    val freshDrivers = client.fetchDrivers()
                    val nowLabel = FarsiUtils.toFarsiDigits(
                        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                    )
                    _uiState.update {
                        it.copy(
                            isRefreshingLiveLocations = false,
                            drivers = freshDrivers,
                            chatMessages = DriverChatUtils.enrichMessagesWithDriverNames(it.chatMessages, freshDrivers),
                            liveLocationsLastUpdatedLabel = nowLabel,
                            liveLocationsError = null
                        )
                    }
                    withContext(Dispatchers.IO) {
                        persistenceMutex.withLock {
                            if (_uiState.value.isLoggedIn) {
                                OfflineDataCache.saveDrivers(getApplication(), freshDrivers)
                            }
                        }
                    }
                } else {
                    val locMap = client.fetchLiveLocations()
                    // راننده‌ی جدیدی که در فهرست محلی نیست ولی موقعیت زنده فرستاده (مثلاً تازه وارد اپ سفیر شده)
                    // دیگر نادیده گرفته نمی‌شود: فهرست رانندگان دوباره از سرور خوانده می‌شود.
                    val knownIds = currentDrivers.flatMap { listOf(it.id, it.secondaryId) }.filter { it.isNotBlank() }.toSet()
                    val hasUnknownLiveDriver = locMap.keys.any { it !in knownIds }
                    val baseDrivers = if (hasUnknownLiveDriver) {
                        runCatching { client.fetchDrivers() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: currentDrivers
                    } else {
                        currentDrivers
                    }
                    val updatedDrivers = baseDrivers.map { drv ->
                        val loc = locMap[drv.id]
                            ?: drv.secondaryId.takeIf { it.isNotBlank() }?.let { locMap[it] }
                        // هرگز به موقعیتی قدیمی‌تر از موقعیتی که الان نمایش می‌دهیم برنمی‌گردیم
                        val isOlderThanShown = loc != null && loc.updatedAtMs > 0L &&
                            drv.lastLocationEpochMs > 0L && loc.updatedAtMs < drv.lastLocationEpochMs
                        if (loc != null && !isOlderThanShown) {
                            drv.copy(
                                currentLat = loc.lat,
                                currentLng = loc.lng,
                                speedKmh = loc.speedKmh,
                                isOnline = loc.isOnline,
                                lastLocationEpochMs = loc.updatedAtMs,
                                lastLocationLabel = loc.updatedAtLabel,
                                headingDeg = loc.headingDeg
                            )
                        } else {
                            drv
                        }
                    }
                    val nowLabel = FarsiUtils.toFarsiDigits(
                        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                    )
                    _uiState.update {
                        it.copy(
                            isRefreshingLiveLocations = false,
                            drivers = updatedDrivers,
                            liveLocationsLastUpdatedLabel = nowLabel,
                            liveLocationsError = null
                        )
                    }
                    withContext(Dispatchers.IO) {
                        persistenceMutex.withLock {
                            if (_uiState.value.isLoggedIn) {
                                OfflineDataCache.saveDrivers(getApplication(), updatedDrivers)
                            }
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SessionExpiredException) {
                signOut()
                _uiState.update {
                    it.copy(
                        isRefreshingLiveLocations = false,
                        liveLocationsError = e.message,
                        errorMessage = e.message
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshingLiveLocations = false,
                        liveLocationsError = e.localizedMessage?.take(120) ?: "خطا در دریافت موقعیت زنده رانندگان"
                    )
                }
            }
        }
    }

    fun sendChatMessage(driver: Driver?, rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return
        val ws = _uiState.value.workshop
        val tsLabel = FarsiUtils.toFarsiDigits(SimpleDateFormat("HH:mm", Locale.US).format(Date()))
        val newMsg = ChatMessage(
            id = "MSG-${System.currentTimeMillis()}",
            sender = "dispatch",
            senderName = "دفتر مرکزی ${ws.name}".trim(),
            driverId = driver?.id,
            text = text,
            timestampLabel = tsLabel
        )
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSendingChat = true,
                    chatMessages = it.chatMessages + newMsg
                )
            }
            fun enqueueChatOffline() {
                enqueueOfflineOperation(
                    OfflineSyncItem(
                        opType = OfflineSyncOpType.SEND_CHAT_MESSAGE,
                        title = "ارسال پیام به ${driver?.name ?: "همه رانندگان"}",
                        subtitle = text.take(45),
                        payloadJson = JSONObject().put("message", OfflineDataCache.chatToJson(newMsg)).toString()
                    )
                )
                _uiState.update { it.copy(isSendingChat = false) }
                persistOfflineSnapshotFromState()
                showToast("پیام در صف همگام‌سازی آفلاین قرار گرفت و با اولین اتصال اینترنت ارسال می‌شود.")
            }

            if (!canPerformOnlineRequest()) {
                enqueueChatOffline()
                return@launch
            }
            runCatching { client.sendChatMessage(newMsg) }
                .onSuccess { saved ->
                    _uiState.update { state ->
                        val updated = state.chatMessages.map { if (it.id == newMsg.id) saved else it }
                        state.copy(isSendingChat = false, chatMessages = updated)
                    }
                    persistOfflineSnapshotFromState()
                }
                .onFailure { err ->
                    if (isNetworkException(err)) {
                        enqueueChatOffline()
                    } else {
                        _uiState.update {
                            it.copy(
                                isSendingChat = false,
                                errorMessage = err.message ?: "خطا در ارسال پیام چت به راننده"
                            )
                        }
                    }
                }
        }
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): String? {
        val ws = _uiState.value.workshop
        return try {
            client.reverseGeocodeNeshan(lat, lng, ws.neshanApiKey)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun getNeshanApiKey(): String {
        val envKey = config.getBaladApiKey().trim()
        if (envKey.isNotBlank()) return envKey
        return _uiState.value.workshop.neshanApiKey?.trim()?.takeIf { !it.startsWith("service.") }.orEmpty()
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private fun carpetsListToJsonArray(carpets: List<CarpetItem>): JSONArray {
        val arr = JSONArray()
        for (c in carpets) {
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("carpetType", c.carpetType)
                put("length", c.length)
                put("width", c.width)
                put("area", c.area)
                put("services", JSONArray(c.services))
                if (c.notes.isNotBlank()) put("notes", c.notes)
                put("hasStain", c.hasStain)
                if (c.stainDetails.isNotBlank()) put("stainDetails", c.stainDetails)
                put("tagCode", c.tagCode)
                if (c.barcodeTag.isNotBlank()) put("barcodeTag", c.barcodeTag)
                if (c.rackLocation.isNotBlank()) put("rackLocation", c.rackLocation)
                put("unitPricePerMeter", c.unitPricePerMeter)
                put("totalPrice", c.totalPrice)
            })
        }
        return arr
    }
}
