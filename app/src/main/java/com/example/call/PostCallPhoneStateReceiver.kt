package com.example.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.example.data.remote.SecurePrefsHelper

/**
 * تشخیص پایان تماس‌های ورودی پاسخ‌داده‌شده برای ارسال پیامک خودکار لینک سفارش.
 */
class PostCallPhoneStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return

        @Suppress("DEPRECATION")
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        val pendingResult = goAsync()
        handlePhoneStateChange(
            context = context.applicationContext,
            state = state,
            rawIncomingNumber = incomingNumber,
            nowMs = System.currentTimeMillis(),
            onComplete = {
                try {
                    pendingResult.finish()
                } catch (_: Exception) {
                }
            }
        )
    }

    companion object {
        private const val PREFS_NAME = "zm_phone_state_tracker"
        private const val KEY_PENDING_PHONE = "pending_phone"
        private const val KEY_IS_INCOMING = "pending_is_incoming"
        private const val KEY_WAS_ANSWERED = "pending_was_answered"
        private const val KEY_RING_TS = "pending_ring_ts"
        private const val MAX_RING_TO_ANSWER_MS = 120_000L

        private val stateLock = Any()

        private fun prefs(context: Context): SecurePrefsHelper =
            SecurePrefsHelper(context.applicationContext, PREFS_NAME)

        fun clearPendingState(context: Context) {
            synchronized(stateLock) {
                prefs(context).clearAll()
            }
        }

        internal fun handlePhoneStateChange(
            context: Context,
            state: String,
            rawIncomingNumber: String?,
            nowMs: Long = System.currentTimeMillis(),
            runSynchronouslyForTest: Boolean = false,
            onComplete: (() -> Unit)? = null
        ) {
            var endedPhoneToProcess: String? = null
            var ringTsToProcess = 0L
            var ringingOverlayPhone: String? = null
            var markOverlayAnswered = false
            var dismissOverlayOnIdle = false

            synchronized(stateLock) {
                val p = prefs(context)
                when (state) {
                    TelephonyManager.EXTRA_STATE_RINGING -> {
                        val norm = CustomerCallCache.normalizePhone(rawIncomingNumber).ifBlank {
                            rawIncomingNumber?.trim().orEmpty()
                        }
                        val prevRingTs = p.getSensitiveLong(KEY_RING_TS, 0L)
                        val isFreshCall = prevRingTs == 0L || (nowMs - prevRingTs) > 4_000L
                        if (isFreshCall) {
                            p.putBoolean(KEY_IS_INCOMING, true)
                            p.putBoolean(KEY_WAS_ANSWERED, false)
                            p.putSensitiveLong(KEY_RING_TS, nowMs)
                            if (norm.isNotBlank()) {
                                p.putSensitiveString(KEY_PENDING_PHONE, norm)
                            } else {
                                p.putSensitiveString(KEY_PENDING_PHONE, "")
                            }
                        } else if (norm.isNotBlank()) {
                            p.putSensitiveString(KEY_PENDING_PHONE, norm)
                        }
                        val effectivePhone = norm.ifBlank { p.getSensitiveString(KEY_PENDING_PHONE, "") }
                        if (effectivePhone.isNotBlank()) {
                            CustomerCallCache.saveLatestIncomingPhone(context, effectivePhone)
                            ringingOverlayPhone = effectivePhone
                        }
                    }

                    TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                        val isIncoming = p.getBoolean(KEY_IS_INCOMING, false)
                        val ringTs = p.getSensitiveLong(KEY_RING_TS, 0L)
                        if (isIncoming && ringTs > 0L && (nowMs - ringTs) in 0L..MAX_RING_TO_ANSWER_MS) {
                            p.putBoolean(KEY_WAS_ANSWERED, true)
                            val norm = CustomerCallCache.normalizePhone(rawIncomingNumber).ifBlank {
                                rawIncomingNumber?.trim().orEmpty()
                            }
                            if (norm.isNotBlank()) {
                                CustomerCallCache.saveLatestIncomingPhone(context, norm)
                            }
                            if (norm.isNotBlank() && p.getSensitiveString(KEY_PENDING_PHONE, "").isBlank()) {
                                p.putSensitiveString(KEY_PENDING_PHONE, norm)
                            }
                            markOverlayAnswered = true
                        } else {
                            // تماس خروجی یا وضعیت قدیمی: نباید به‌عنوان تماس ورودی علامت بخورد
                            p.putBoolean(KEY_IS_INCOMING, false)
                            p.putBoolean(KEY_WAS_ANSWERED, false)
                            p.putSensitiveString(KEY_PENDING_PHONE, "")
                            p.putSensitiveLong(KEY_RING_TS, 0L)
                        }
                    }

                    TelephonyManager.EXTRA_STATE_IDLE -> {
                        val isIncoming = p.getBoolean(KEY_IS_INCOMING, false)
                        val wasAnswered = p.getBoolean(KEY_WAS_ANSWERED, false)
                        val pendingPhone = p.getSensitiveString(KEY_PENDING_PHONE, "").ifBlank {
                            CustomerCallCache.normalizePhone(rawIncomingNumber)
                        }
                        val ringTs = p.getSensitiveLong(KEY_RING_TS, 0L)

                        p.clearAll()
                        dismissOverlayOnIdle = true

                        if (isIncoming && wasAnswered && pendingPhone.isNotBlank() &&
                            !PostCallSmsManager.wasRecentlyProcessed(pendingPhone, nowMs)
                        ) {
                            endedPhoneToProcess = pendingPhone
                            ringTsToProcess = if (ringTs > 0L) ringTs else nowMs
                        }
                    }
                }
            }

            var pendingOperations = 0
            val completionLock = Any()
            var earlyComplete = false
            val stepFinished: () -> Unit = {
                val shouldInvoke = synchronized(completionLock) {
                    pendingOperations = (pendingOperations - 1).coerceAtLeast(0)
                    pendingOperations == 0 && earlyComplete
                }
                if (shouldInvoke) {
                    onComplete?.invoke()
                }
            }

            if (!runSynchronouslyForTest) {
                if (ringingOverlayPhone != null) {
                    synchronized(completionLock) { pendingOperations++ }
                    IncomingCallerOverlayManager.onIncomingCallRinging(
                        context = context,
                        rawPhone = ringingOverlayPhone,
                        onDispatched = stepFinished
                    )
                }
                if (markOverlayAnswered) {
                    IncomingCallerOverlayManager.onIncomingCallAnswered(context)
                }
                if (dismissOverlayOnIdle) {
                    IncomingCallerOverlayManager.onCallEnded(context)
                }
            }

            val phone = endedPhoneToProcess
            if (phone == null) {
                val invokeNow = synchronized(completionLock) {
                    earlyComplete = true
                    pendingOperations == 0
                }
                if (invokeNow) {
                    onComplete?.invoke()
                }
                return
            }

            val snap = CallUiSnapshot(
                callId = "ps_${ringTsToProcess}_$phone",
                phoneNumber = phone,
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = ringTsToProcess
            )

            if (runSynchronouslyForTest) {
                PostCallSmsManager.handleCallEnded(context, snap, phone, nowMs)
                onComplete?.invoke()
            } else {
                synchronized(completionLock) {
                    pendingOperations++
                    earlyComplete = true
                }
                PostCallSmsManager.processCallEndedAsync(
                    context = context,
                    snapshot = snap,
                    fallbackRawPhone = phone,
                    nowMs = nowMs,
                    onComplete = stepFinished
                )
            }
        }
    }
}
