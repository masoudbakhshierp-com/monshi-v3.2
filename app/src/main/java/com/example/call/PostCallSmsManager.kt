package com.example.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.data.WorkshopNameHolder
import com.example.data.remote.ManagerSupabaseClient
import com.example.data.remote.ManagerSupabaseConfig
import com.example.data.remote.SecurePrefsHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

enum class PostCallSmsStatus {
    SENT,
    SKIPPED_DISABLED,
    SKIPPED_OUTGOING,
    SKIPPED_NOT_ANSWERED,
    SKIPPED_NOT_MOBILE,
    SKIPPED_DRIVER,
    SKIPPED_REGISTERED_CUSTOMER,
    SKIPPED_CONTACT,
    SKIPPED_NO_PERMISSION,
    SKIPPED_NO_LINK,
    SKIPPED_COOLDOWN,
    FAILED
}

data class PostCallSmsConfig(
    val enabled: Boolean = true,
    val messageTemplate: String = PostCallSmsManager.DEFAULT_TEMPLATE,
    val skipDriverNumbers: Boolean = true,
    val skipDeviceContacts: Boolean = true,
    val skipRegisteredCustomers: Boolean = true,
    val includeOutgoingCalls: Boolean = false,
    val cooldownMinutes: Int = 720
)

data class PostCallSmsEvent(
    val phone: String,
    val status: PostCallSmsStatus,
    val messagePreview: String = "",
    val detail: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

object PostCallSmsManager {

    private const val PREFS_NAME = "zm_post_call_sms_prefs"
    private const val KEY_ENABLED = "post_call_sms_enabled"
    private const val KEY_WORKSHOP_NAME = "post_call_sms_workshop_name"
    private const val KEY_ORDER_LINK = "post_call_sms_order_link"
    private const val KEY_TEMPLATE = "post_call_sms_template"
    private const val KEY_SKIP_DRIVERS = "post_call_sms_skip_drivers"
    private const val KEY_SKIP_CONTACTS = "post_call_sms_skip_contacts"
    private const val KEY_SKIP_CUSTOMERS = "post_call_sms_skip_customers"
    private const val KEY_INCLUDE_OUTGOING = "post_call_sms_include_outgoing"
    private const val KEY_COOLDOWN_MINUTES = "post_call_sms_cooldown_min"
    private const val KEY_SENT_HISTORY_JSON = "post_call_sms_sent_history"

    const val PLACEHOLDER_WORKSHOP = "{workshop}"
    const val PLACEHOLDER_LINK = "{link}"

    const val DEFAULT_TEMPLATE =
        "مشتری گرامی، از تماس شما با {workshop} سپاسگزاریم.\n" +
            "لطفاً جهت ثبت سریع و آنلاین سفارش خود، از طریق لینک زیر اقدام فرمایید:\n" +
            "{link}"

    private val sendLock = Any()
    private val processedCallIds = LinkedHashSet<String>()
    private val recentHandledPhonesMs = HashMap<String, Long>()
    internal val smsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _lastEvent = MutableStateFlow<PostCallSmsEvent?>(null)
    val lastEvent: StateFlow<PostCallSmsEvent?> = _lastEvent.asStateFlow()

    private val _recentEvents = MutableStateFlow<List<PostCallSmsEvent>>(emptyList())
    val recentEvents: StateFlow<List<PostCallSmsEvent>> = _recentEvents.asStateFlow()

    internal var smsSenderOverride: ((Context, String, String) -> Unit)? = null

    private fun prefs(context: Context): SecurePrefsHelper =
        SecurePrefsHelper(context.applicationContext, PREFS_NAME)

    fun hasSendSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasReadContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCallDetectionPermissions(context: Context): Boolean {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val hasCallLog = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        return hasPhoneState && hasCallLog
    }

    fun getConfig(context: Context): PostCallSmsConfig {
        val p = prefs(context)
        val template = p.getPlainString(KEY_TEMPLATE, "").ifBlank { DEFAULT_TEMPLATE }
        val cooldown = p.getPlainString(KEY_COOLDOWN_MINUTES, "720").toIntOrNull() ?: 720
        return PostCallSmsConfig(
            enabled = p.getBoolean(KEY_ENABLED, true),
            messageTemplate = template,
            skipDriverNumbers = p.getBoolean(KEY_SKIP_DRIVERS, true),
            skipDeviceContacts = p.getBoolean(KEY_SKIP_CONTACTS, true),
            skipRegisteredCustomers = p.getBoolean(KEY_SKIP_CUSTOMERS, true),
            includeOutgoingCalls = p.getBoolean(KEY_INCLUDE_OUTGOING, false),
            cooldownMinutes = cooldown.coerceAtLeast(0)
        )
    }

    fun saveConfig(context: Context, config: PostCallSmsConfig) {
        val p = prefs(context)
        p.putBoolean(KEY_ENABLED, config.enabled)
        p.putPlainString(KEY_WORKSHOP_NAME, null)
        p.putPlainString(KEY_ORDER_LINK, null)
        p.putPlainString(
            KEY_TEMPLATE,
            config.messageTemplate.trim().ifBlank { DEFAULT_TEMPLATE }
        )
        p.putBoolean(KEY_SKIP_DRIVERS, config.skipDriverNumbers)
        p.putBoolean(KEY_SKIP_CONTACTS, config.skipDeviceContacts)
        p.putBoolean(KEY_SKIP_CUSTOMERS, config.skipRegisteredCustomers)
        p.putBoolean(KEY_INCLUDE_OUTGOING, config.includeOutgoingCalls)
        p.putPlainString(KEY_COOLDOWN_MINUTES, config.cooldownMinutes.coerceAtLeast(0).toString())
    }

    private fun isGenericWorkshopPlaceholder(name: String): Boolean {
        return CustomerCallCache.isGenericWorkshopName(name)
    }

    fun resolveAutoWorkshopName(context: Context, explicitWorkshopName: String? = null): String {
        val explicit = explicitWorkshopName?.trim().orEmpty()
        if (!isGenericWorkshopPlaceholder(explicit)) return explicit

        val holderName = WorkshopNameHolder.current.trim()
        if (!isGenericWorkshopPlaceholder(holderName)) return holderName

        val cached = CustomerCallCache.getCachedWorkshopName(context).trim()
        if (!isGenericWorkshopPlaceholder(cached)) return cached

        return "قالیشویی"
    }

    fun resolveWorkshopName(
        context: Context,
        explicitWorkshopName: String? = null,
        @Suppress("UNUSED_PARAMETER") config: PostCallSmsConfig = getConfig(context)
    ): String {
        return resolveAutoWorkshopName(context, explicitWorkshopName)
    }

    fun formatOrderLinkFromPanelUrl(rawPanelUrl: String): String {
        val candidate = rawPanelUrl.trim().trimEnd('/')
        if (candidate.isBlank()) return ""
        val withScheme = if (candidate.startsWith("http://", ignoreCase = true) ||
            candidate.startsWith("https://", ignoreCase = true)
        ) {
            candidate
        } else {
            "https://$candidate"
        }
        val cleanBase = withScheme.substringBefore("?").substringBefore("#").trimEnd('/')
        return if (cleanBase.endsWith("/order", ignoreCase = true)) {
            cleanBase
        } else {
            "$cleanBase/order"
        }
    }

    fun resolveOrderLink(
        context: Context,
        @Suppress("UNUSED_PARAMETER") config: PostCallSmsConfig = getConfig(context)
    ): String {
        return formatOrderLinkFromPanelUrl(ManagerSupabaseConfig(context).getPanelUrl())
    }

    fun buildSmsBody(
        workshopName: String,
        orderLink: String,
        template: String = DEFAULT_TEMPLATE
    ): String {
        val cleanWorkshop = workshopName.trim().ifBlank { "قالیشویی" }
        val cleanLink = orderLink.trim()
        val rawTemplate = template.trim().ifBlank { DEFAULT_TEMPLATE }

        val hasWorkshopToken = rawTemplate.contains(PLACEHOLDER_WORKSHOP)
        val hasLinkToken = rawTemplate.contains(PLACEHOLDER_LINK)

        var rendered = rawTemplate
            .replace(PLACEHOLDER_WORKSHOP, cleanWorkshop)
            .replace(PLACEHOLDER_LINK, cleanLink)

        if (!hasWorkshopToken && !rendered.contains(cleanWorkshop)) {
            rendered = "$cleanWorkshop\n$rendered"
        }
        if (!hasLinkToken && cleanLink.isNotBlank() && !rendered.contains(cleanLink)) {
            rendered = "$rendered\n$cleanLink"
        }
        return rendered.trim()
    }

    fun isEligibleMobileNumber(rawPhone: String?): Boolean {
        val norm = CustomerCallCache.normalizePhone(rawPhone).filter { it.isDigit() }
        return norm.length == 11 && norm.startsWith("09")
    }

    fun wasRecentlyProcessed(rawPhone: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val normPhone = CustomerCallCache.normalizePhone(rawPhone).ifBlank { rawPhone.trim() }
        if (normPhone.isBlank()) return false
        synchronized(sendLock) {
            val prev = recentHandledPhonesMs[normPhone] ?: return false
            return (nowMs - prev) in 0L..15_000L
        }
    }

    fun processCallEndedAsync(
        context: Context,
        snapshot: CallUiSnapshot?,
        fallbackRawPhone: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        onComplete: (() -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        smsScope.launch {
            try {
                val rawPhone = snapshot?.callerIdentity?.normalizedPhone?.takeIf { it.isNotBlank() }
                    ?: snapshot?.phoneNumber?.takeIf { it.isNotBlank() }
                    ?: fallbackRawPhone.orEmpty()
                val normPhone = CustomerCallCache.normalizePhone(rawPhone).ifBlank { rawPhone.trim() }

                val config = getConfig(appContext)
                val skipNetworkLookup = !config.enabled ||
                    (snapshot != null && !snapshot.isIncoming && !config.includeOutgoingCalls) ||
                    (snapshot != null && !snapshot.wasAnswered && snapshot.connectTimeMillis <= 0L) ||
                    !isEligibleMobileNumber(normPhone) ||
                    (config.skipDriverNumbers && CustomerCallCache.isDriverPhone(appContext, normPhone)) ||
                    !hasSendSmsPermission(appContext) ||
                    resolveOrderLink(appContext, config).isBlank()

                if (skipNetworkLookup) {
                    handleCallEnded(appContext, snapshot, fallbackRawPhone, nowMs)
                    return@launch
                }

                var enrichedSnapshot = snapshot
                val cfg = ManagerSupabaseConfig(appContext)
                val needsLookup = enrichedSnapshot?.callerIdentity?.isLookupComplete != true ||
                    (enrichedSnapshot.callerIdentity.matchedCustomer == null &&
                        enrichedSnapshot.callerIdentity.contactName.isNullOrBlank())

                val resolvedBeforeNetwork = resolveAutoWorkshopName(appContext, enrichedSnapshot?.workshopName)
                val shouldRefreshWorkshopName = cfg.isConfigured() &&
                    (isGenericWorkshopPlaceholder(resolvedBeforeNetwork) || needsLookup)

                var syncedWorkshopFromPanel: String? = null
                if (needsLookup && (config.skipRegisteredCustomers || config.skipDeviceContacts)) {
                    var identity = CallerLookupHelper.lookupCaller(appContext, normPhone)
                    coroutineScope {
                        val workshopJob = if (shouldRefreshWorkshopName) {
                            async {
                                withTimeoutOrNull(2_000L) {
                                    ManagerSupabaseClient(cfg).fetchWorkshopNameQuick()
                                }
                            }
                        } else null

                        val serverCustomer = if (config.skipRegisteredCustomers &&
                            identity.matchedCustomer == null &&
                            cfg.isConfigured() &&
                            cfg.loadSession() != null
                        ) {
                            withTimeoutOrNull(3_000L) {
                                runCatching {
                                    ManagerSupabaseClient(cfg).fetchCustomerByPhone(normPhone)
                                }.getOrNull()
                            }
                        } else null

                        if (serverCustomer != null) {
                            CustomerCallCache.upsertCustomer(appContext, serverCustomer)
                            identity = CallerLookupHelper.lookupCaller(
                                context = appContext,
                                rawPhone = normPhone,
                                inMemoryCustomers = listOf(serverCustomer)
                            )
                        }
                        syncedWorkshopFromPanel = workshopJob?.await()
                    }
                    enrichedSnapshot = (enrichedSnapshot ?: CallUiSnapshot(
                        callId = "ps_${nowMs}_$normPhone",
                        phoneNumber = normPhone,
                        state = CallLifecycleState.DISCONNECTED,
                        isIncoming = true,
                        wasAnswered = true,
                        connectTimeMillis = nowMs
                    )).copy(callerIdentity = identity)
                } else if (shouldRefreshWorkshopName) {
                    syncedWorkshopFromPanel = withTimeoutOrNull(2_000L) {
                        ManagerSupabaseClient(cfg).fetchWorkshopNameQuick()
                    }
                }

                val freshWs = syncedWorkshopFromPanel?.trim().orEmpty()
                if (!isGenericWorkshopPlaceholder(freshWs)) {
                    WorkshopNameHolder.current = freshWs
                    CustomerCallCache.saveWorkshopName(appContext, freshWs)
                    enrichedSnapshot = (enrichedSnapshot ?: CallUiSnapshot(
                        callId = "ps_${nowMs}_$normPhone",
                        phoneNumber = normPhone,
                        state = CallLifecycleState.DISCONNECTED,
                        isIncoming = true,
                        wasAnswered = true,
                        connectTimeMillis = nowMs
                    )).copy(workshopName = freshWs)
                }

                handleCallEnded(appContext, enrichedSnapshot, fallbackRawPhone, nowMs)
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun handleCallEnded(
        context: Context,
        snapshot: CallUiSnapshot?,
        fallbackRawPhone: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): PostCallSmsEvent? {
        val callId = snapshot?.callId.orEmpty()
        val rawPhone = snapshot?.callerIdentity?.normalizedPhone?.takeIf { it.isNotBlank() }
            ?: snapshot?.phoneNumber?.takeIf { it.isNotBlank() }
            ?: fallbackRawPhone.orEmpty()
        val normPhone = CustomerCallCache.normalizePhone(rawPhone).ifBlank { rawPhone.trim() }

        synchronized(sendLock) {
            if (callId.isNotBlank()) {
                if (!processedCallIds.add(callId)) {
                    return null
                }
                while (processedCallIds.size > 200) {
                    val oldest = processedCallIds.iterator().next()
                    processedCallIds.remove(oldest)
                }
            }

            if (normPhone.isNotBlank() && callId.startsWith("ps_")) {
                val prev = recentHandledPhonesMs[normPhone]
                if (prev != null && (nowMs - prev) in 0L..15_000L) {
                    return null
                }
            }
            if (recentHandledPhonesMs.size > 200) {
                recentHandledPhonesMs.entries.removeAll { (_, ts) -> (nowMs - ts) !in 0L..60_000L }
            }
            if (normPhone.isNotBlank()) {
                recentHandledPhonesMs[normPhone] = nowMs
            }

            val config = getConfig(context)
            if (!config.enabled) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_DISABLED,
                        detail = "ارسال پیامک خودکار پایان تماس در تنظیمات غیرفعال است.",
                        timestampMs = nowMs
                    )
                )
            }

            if (snapshot != null && !snapshot.isIncoming && !config.includeOutgoingCalls) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_OUTGOING,
                        detail = "ارسال پیامک فقط برای تماس‌های دریافتی تنظیم شده است.",
                        timestampMs = nowMs
                    )
                )
            }

            if (snapshot != null && !snapshot.wasAnswered && snapshot.connectTimeMillis <= 0L) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_NOT_ANSWERED,
                        detail = "تماس پاسخ داده نشد (بی‌پاسخ یا ردشده)؛ پیامک ارسال نشد.",
                        timestampMs = nowMs
                    )
                )
            }

            if (!isEligibleMobileNumber(normPhone)) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_NOT_MOBILE,
                        detail = "ارسال پیامک فقط برای شماره‌های موبایل معتبر (09...) انجام می‌شود.",
                        timestampMs = nowMs
                    )
                )
            }

            if (config.skipDriverNumbers && CustomerCallCache.isDriverPhone(context, normPhone)) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_DRIVER,
                        detail = "شماره متعلق به سفیر/راننده قالیشویی است و پیامک مشتری ارسال نشد.",
                        timestampMs = nowMs
                    )
                )
            }

            if (config.skipRegisteredCustomers) {
                val isRegisteredCustomer = snapshot?.callerIdentity?.matchedCustomer != null ||
                    CustomerCallCache.findCustomerByPhone(context, normPhone) != null
                if (isRegisteredCustomer) {
                    return emit(
                        PostCallSmsEvent(
                            phone = normPhone,
                            status = PostCallSmsStatus.SKIPPED_REGISTERED_CUSTOMER,
                            detail = "شماره متعلق به مشتری ثبت‌شده در سامانه است و پیامک مشتری جدید ارسال نشد.",
                            timestampMs = nowMs
                        )
                    )
                }
            }

            if (config.skipDeviceContacts) {
                val isSavedContact = !snapshot?.callerIdentity?.contactName.isNullOrBlank() ||
                    snapshot?.isDeviceContactFromTelecom == true ||
                    CallerLookupHelper.isPhoneInDeviceContacts(context, normPhone)
                if (isSavedContact) {
                    return emit(
                        PostCallSmsEvent(
                            phone = normPhone,
                            status = PostCallSmsStatus.SKIPPED_CONTACT,
                            detail = "شماره در مخاطبین گوشی ذخیره شده است و پیامک ارسال نشد.",
                            timestampMs = nowMs
                        )
                    )
                }
            }

            if (!hasSendSmsPermission(context)) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_NO_PERMISSION,
                        detail = "دسترسی ارسال پیامک (SEND_SMS) هنوز به برنامه داده نشده است.",
                        timestampMs = nowMs
                    )
                )
            }

            val orderLink = resolveOrderLink(context, config)
            if (orderLink.isBlank()) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_NO_LINK,
                        detail = "لینک ثبت سفارش یا آدرس پنل تنظیم نشده است.",
                        timestampMs = nowMs
                    )
                )
            }

            if (config.cooldownMinutes > 0) {
                val lastSentMs = getLastSentTimestamp(context, normPhone)
                val cooldownMs = config.cooldownMinutes * 60_000L
                if (lastSentMs > 0L && (nowMs - lastSentMs) in 0L until cooldownMs) {
                    return emit(
                        PostCallSmsEvent(
                            phone = normPhone,
                            status = PostCallSmsStatus.SKIPPED_COOLDOWN,
                            detail = "برای جلوگیری از تکرار، پیامک قبلاً برای این شماره ارسال شده است.",
                            timestampMs = nowMs
                        )
                    )
                }
            }

            val workshopName = resolveWorkshopName(context, snapshot?.workshopName, config)
            val body = buildSmsBody(workshopName, orderLink, config.messageTemplate)
            return executeSend(context, normPhone, body, nowMs)
        }
    }

    fun sendManually(
        context: Context,
        rawPhone: String,
        explicitWorkshopName: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): PostCallSmsEvent {
        val normPhone = CustomerCallCache.normalizePhone(rawPhone).ifBlank { rawPhone.trim() }
        synchronized(sendLock) {
            if (!isEligibleMobileNumber(normPhone)) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_NOT_MOBILE,
                        detail = "شماره تماس موبایل معتبر نیست.",
                        timestampMs = nowMs
                    )
                )
            }
            if (!hasSendSmsPermission(context)) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_NO_PERMISSION,
                        detail = "ابتدا مجوز ارسال پیامک (SEND_SMS) را تأیید کنید.",
                        timestampMs = nowMs
                    )
                )
            }
            val config = getConfig(context)
            val orderLink = resolveOrderLink(context, config)
            if (orderLink.isBlank()) {
                return emit(
                    PostCallSmsEvent(
                        phone = normPhone,
                        status = PostCallSmsStatus.SKIPPED_NO_LINK,
                        detail = "ابتدا لینک ثبت سفارش یا آدرس پنل را تنظیم کنید.",
                        timestampMs = nowMs
                    )
                )
            }
            val workshopName = resolveWorkshopName(context, explicitWorkshopName, config)
            val body = buildSmsBody(workshopName, orderLink, config.messageTemplate)
            return executeSend(context, normPhone, body, nowMs)
        }
    }

    private fun executeSend(
        context: Context,
        normalizedMobile: String,
        body: String,
        nowMs: Long
    ): PostCallSmsEvent {
        return try {
            val customSender = smsSenderOverride
            if (customSender != null) {
                customSender.invoke(context, normalizedMobile, body)
            } else {
                sendViaSystemSmsManager(context, normalizedMobile, body)
            }
            recordSentTimestamp(context, normalizedMobile, nowMs)
            emit(
                PostCallSmsEvent(
                    phone = normalizedMobile,
                    status = PostCallSmsStatus.SENT,
                    messagePreview = body,
                    detail = "پیامک لینک ثبت سفارش با خط گوشی ارسال شد.",
                    timestampMs = nowMs
                )
            )
        } catch (e: SecurityException) {
            emit(
                PostCallSmsEvent(
                    phone = normalizedMobile,
                    status = PostCallSmsStatus.SKIPPED_NO_PERMISSION,
                    detail = "دسترسی ارسال پیامک رد شده است.",
                    timestampMs = nowMs
                )
            )
        } catch (e: Exception) {
            emit(
                PostCallSmsEvent(
                    phone = normalizedMobile,
                    status = PostCallSmsStatus.FAILED,
                    detail = e.localizedMessage ?: "خطا در ارسال پیامک از طریق سیم‌کارت گوشی",
                    timestampMs = nowMs
                )
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun sendViaSystemSmsManager(context: Context, destination: String, body: String) {
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        } ?: throw IllegalStateException("سرویس پیامک در این دستگاه در دسترس نیست")

        val parts = smsManager.divideMessage(body)
        if (parts != null && parts.size > 1) {
            smsManager.sendMultipartTextMessage(destination, null, parts, null, null)
        } else {
            smsManager.sendTextMessage(destination, null, body, null, null)
        }
    }

    private fun getLastSentTimestamp(context: Context, normalizedMobile: String): Long {
        val raw = prefs(context).getPlainString(KEY_SENT_HISTORY_JSON, "")
        if (raw.isBlank()) return 0L
        return runCatching { JSONObject(raw).optLong(normalizedMobile, 0L) }.getOrDefault(0L)
    }

    private fun recordSentTimestamp(context: Context, normalizedMobile: String, timestampMs: Long) {
        val p = prefs(context)
        val raw = p.getPlainString(KEY_SENT_HISTORY_JSON, "")
        val obj = runCatching { if (raw.isBlank()) JSONObject() else JSONObject(raw) }
            .getOrElse { JSONObject() }
        obj.put(normalizedMobile, timestampMs)

        // نگه‌داری حداکثر ۲۰۰ شماره اخیر برای سبک ماندن حافظه تنظیمات
        if (obj.length() > 200) {
            val entries = mutableListOf<Pair<String, Long>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                entries.add(k to obj.optLong(k, 0L))
            }
            entries.sortByDescending { it.second }
            val trimmed = JSONObject()
            entries.take(150).forEach { (k, v) -> trimmed.put(k, v) }
            p.putPlainString(KEY_SENT_HISTORY_JSON, trimmed.toString())
        } else {
            p.putPlainString(KEY_SENT_HISTORY_JSON, obj.toString())
        }
    }

    private fun emit(event: PostCallSmsEvent): PostCallSmsEvent {
        _lastEvent.value = event
        _recentEvents.value = (listOf(event) + _recentEvents.value).take(15)
        return event
    }

    fun clearEvent() {
        _lastEvent.value = null
    }

    internal fun clearStateForTest(context: Context) {
        synchronized(sendLock) {
            processedCallIds.clear()
            recentHandledPhonesMs.clear()
            prefs(context).clearAll()
            _lastEvent.value = null
            _recentEvents.value = emptyList()
            smsSenderOverride = null
        }
    }
}
