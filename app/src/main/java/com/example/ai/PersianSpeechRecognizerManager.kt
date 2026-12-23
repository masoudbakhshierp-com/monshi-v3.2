package com.example.ai

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.inputmethod.InputMethodManager

data class SpeechCapabilities(
    val onDeviceAvailable: Boolean,
    val standardAvailable: Boolean,
    val googleSpeechPopupAvailable: Boolean,
    val googleRecognitionComponent: ComponentName?,
    val gboardInstalled: Boolean,
    val gboardActive: Boolean,
    val voiceImeAvailable: Boolean
) {
    val anyAvailable: Boolean
        get() = standardAvailable || googleSpeechPopupAvailable || onDeviceAvailable || googleRecognitionComponent != null
}

/**
 * Tracks speech segments and elapsed silence across recognizer restarts so brief pauses
 * up to [pauseGraceMs] (default 3 seconds) do not terminate dictation prematurely.
 */
internal class SpeechPauseCoordinator(
    val pauseGraceMs: Long = PersianSpeechRecognizerManager.DEFAULT_PAUSE_GRACE_MS,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val committedSegments = mutableListOf<String>()
    private var currentPartial: String = ""
    private var lastPartialTextForActivity: String = ""
    private var lastActivityMs: Long = clockMs()

    var hasRecordedAnySpeech: Boolean = false
        private set

    fun reset() {
        committedSegments.clear()
        currentPartial = ""
        lastPartialTextForActivity = ""
        hasRecordedAnySpeech = false
        lastActivityMs = clockMs()
    }

    fun markSpeechActivity() {
        hasRecordedAnySpeech = true
        lastActivityMs = clockMs()
    }

    fun onPartial(text: String): String {
        val clean = text.trim()
        if (clean.isNotBlank()) {
            currentPartial = clean
            if (clean != lastPartialTextForActivity) {
                lastPartialTextForActivity = clean
                markSpeechActivity()
            }
        }
        return buildMergedTranscript()
    }

    fun onSegmentCommitted(text: String): String {
        val clean = text.trim().ifBlank { currentPartial.trim() }
        currentPartial = ""
        if (clean.isNotBlank()) {
            if (committedSegments.lastOrNull() != clean) {
                committedSegments.add(clean)
            }
            if (clean != lastPartialTextForActivity) {
                lastPartialTextForActivity = clean
                markSpeechActivity()
            } else {
                hasRecordedAnySpeech = true
            }
        }
        return buildMergedTranscript()
    }

    fun commitPendingPartial(): String {
        val pending = currentPartial.trim()
        currentPartial = ""
        if (pending.isNotBlank() && committedSegments.lastOrNull() != pending) {
            committedSegments.add(pending)
        }
        return buildMergedTranscript()
    }

    fun remainingGraceMs(): Long {
        val elapsed = (clockMs() - lastActivityMs).coerceAtLeast(0L)
        return (pauseGraceMs - elapsed).coerceAtLeast(0L)
    }

    fun hasTimedOut(): Boolean = remainingGraceMs() <= 0L

    fun buildMergedTranscript(): String {
        val partialClean = currentPartial.trim()
        val parts = if (partialClean.isNotBlank() && committedSegments.lastOrNull() != partialClean) {
            committedSegments + partialClean
        } else {
            committedSegments
        }
        return parts.joinToString(" ").trim()
    }
}

class PersianSpeechRecognizerManager(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pauseCoordinator = SpeechPauseCoordinator(DEFAULT_PAUSE_GRACE_MS)

    private var isSessionActive: Boolean = false
    private var userRequestedStop: Boolean = false
    private var speechInProgressInSegment: Boolean = false
    private var busyRetryCount: Int = 0
    private var sessionAttempts: List<RecognizerAttempt> = emptyList()
    private var sessionAttemptIndex: Int = 0

    private var sessionOnReady: ((Boolean) -> Unit)? = null
    private var sessionOnRmsNormalized: ((Float) -> Unit)? = null
    private var sessionOnPartialResult: ((String) -> Unit)? = null
    private var sessionOnFinalResult: ((String) -> Unit)? = null
    private var sessionOnError: ((String, Boolean) -> Unit)? = null

    private var silenceTimeoutRunnable: Runnable? = null
    private var restartSegmentRunnable: Runnable? = null

    companion object {
        const val DEFAULT_PAUSE_GRACE_MS = 3000L
        const val SPEECH_COMPLETE_SILENCE_TIMEOUT_MS = 4500L
        const val SPEECH_POSSIBLY_COMPLETE_SILENCE_TIMEOUT_MS = 3800L
        const val SPEECH_MINIMUM_INPUT_LENGTH_MS = 8000L
        private const val SEGMENT_RESTART_DELAY_MS = 140L
        private const val MAX_BUSY_RETRIES = 3

        private val preferredGoogleRecognitionPackages = listOf(
            "com.google.android.tts",
            "com.google.android.googlequicksearchbox",
            "com.google.android.as"
        )

        private const val GBOARD_PACKAGE = "com.google.android.inputmethod.latin"

        internal fun applyPersianRecognitionExtras(
            intent: Intent,
            preferOffline: Boolean,
            completeSilenceMs: Long = SPEECH_COMPLETE_SILENCE_TIMEOUT_MS,
            possiblyCompleteSilenceMs: Long = SPEECH_POSSIBLY_COMPLETE_SILENCE_TIMEOUT_MS,
            minimumLengthMs: Long = SPEECH_MINIMUM_INPUT_LENGTH_MS
        ) {
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, completeSilenceMs)
            intent.putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                possiblyCompleteSilenceMs
            )
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, minimumLengthMs)
            if (preferOffline) {
                intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        fun createGoogleSpeechPopupIntent(preferOffline: Boolean = false): Intent {
            return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                applyPersianRecognitionExtras(this, preferOffline = preferOffline)
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "سفارش را به فارسی بگویید...")
            }
        }

        fun checkCapabilities(context: Context): SpeechCapabilities {
            val onDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
            } else {
                false
            }
            val standard = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
            val popupAvailable = runCatching {
                createGoogleSpeechPopupIntent(preferOffline = false)
                    .resolveActivity(context.packageManager) != null
            }.getOrDefault(false)

            val googleServiceComponent = findPreferredGoogleRecognitionService(context)
            val (gboardInstalled, gboardActive, voiceImeAvailable) = inspectInputMethods(context)

            return SpeechCapabilities(
                onDeviceAvailable = onDevice,
                standardAvailable = standard,
                googleSpeechPopupAvailable = popupAvailable,
                googleRecognitionComponent = googleServiceComponent,
                gboardInstalled = gboardInstalled,
                gboardActive = gboardActive,
                voiceImeAvailable = voiceImeAvailable
            )
        }

        private fun findPreferredGoogleRecognitionService(context: Context): ComponentName? {
            return runCatching {
                val services = context.packageManager.queryIntentServices(
                    Intent(RecognitionService.SERVICE_INTERFACE),
                    0
                )
                for (pkg in preferredGoogleRecognitionPackages) {
                    val match = services.firstOrNull { it.serviceInfo?.packageName == pkg }
                    if (match?.serviceInfo != null) {
                        return@runCatching ComponentName(
                            match.serviceInfo.packageName,
                            match.serviceInfo.name
                        )
                    }
                }
                services.firstOrNull()?.serviceInfo?.let {
                    ComponentName(it.packageName, it.name)
                }
            }.getOrNull()
        }

        private fun inspectInputMethods(context: Context): Triple<Boolean, Boolean, Boolean> {
            return runCatching {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    ?: return@runCatching Triple(false, false, false)
                val enabled = imm.enabledInputMethodList
                val gboardInstalled = enabled.any { it.packageName == GBOARD_PACKAGE } ||
                    imm.inputMethodList.any { it.packageName == GBOARD_PACKAGE }
                val gboardEnabled = enabled.any { it.packageName == GBOARD_PACKAGE }
                val hasVoiceSubtype = enabled.any { imi ->
                    imm.getEnabledInputMethodSubtypeList(imi, true).any { subtype ->
                        subtype.mode.equals("voice", ignoreCase = true)
                    }
                }
                Triple(gboardInstalled, gboardEnabled, hasVoiceSubtype)
            }.getOrDefault(Triple(false, false, false))
        }

        fun openInputMethodPicker(context: Context): Boolean {
            return runCatching {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    ?: return@runCatching false
                imm.showInputMethodPicker()
                true
            }.getOrDefault(false)
        }
    }

    /**
     * Starts live speech capture with ~3 seconds of continuous pause tolerance across segments.
     */
    fun startListening(
        forceStrictOffline: Boolean = false,
        onReady: (isOnDevice: Boolean) -> Unit,
        onRmsNormalized: (Float) -> Unit,
        onPartialResult: (String) -> Unit,
        onFinalResult: (String) -> Unit,
        onSuggestGooglePopupOrError: (errorMessage: String, shouldOfferPopupFallback: Boolean) -> Unit
    ) {
        mainHandler.post {
            val caps = checkCapabilities(context)
            if (!caps.anyAvailable) {
                onSuggestGooglePopupOrError(
                    "سرویس گفتار داخل اپ در دسترس نیست؛ از «تایپ صوتی Gboard» استفاده کنید.",
                    false
                )
                return@post
            }

            val attempts = buildAttemptPlan(caps, forceStrictOffline)
            if (attempts.isEmpty()) {
                onSuggestGooglePopupOrError(
                    "موتور تشخیص گفتار در دسترس نیست؛ از پنجره گفتار گوگل یا Gboard استفاده کنید.",
                    caps.googleSpeechPopupAvailable
                )
                return@post
            }

            cancelScheduledRunnables()
            destroyInternal()

            pauseCoordinator.reset()
            isSessionActive = true
            userRequestedStop = false
            speechInProgressInSegment = false
            busyRetryCount = 0
            sessionAttempts = attempts
            sessionAttemptIndex = 0
            sessionOnReady = onReady
            sessionOnRmsNormalized = onRmsNormalized
            sessionOnPartialResult = onPartialResult
            sessionOnFinalResult = onFinalResult
            sessionOnError = onSuggestGooglePopupOrError

            runAttempt(attemptIndex = 0)
        }
    }

    private data class RecognizerAttempt(
        val component: ComponentName?,
        val useOnDeviceApi: Boolean,
        val preferOfflineExtra: Boolean
    )

    private fun buildAttemptPlan(
        caps: SpeechCapabilities,
        forceStrictOffline: Boolean
    ): List<RecognizerAttempt> {
        val list = mutableListOf<RecognizerAttempt>()
        if (forceStrictOffline) {
            if (caps.onDeviceAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                list.add(RecognizerAttempt(component = null, useOnDeviceApi = true, preferOfflineExtra = true))
            }
            if (caps.googleRecognitionComponent != null) {
                list.add(RecognizerAttempt(component = caps.googleRecognitionComponent, useOnDeviceApi = false, preferOfflineExtra = true))
            } else if (caps.standardAvailable) {
                list.add(RecognizerAttempt(component = null, useOnDeviceApi = false, preferOfflineExtra = true))
            }
        } else {
            if (caps.googleRecognitionComponent != null) {
                list.add(RecognizerAttempt(component = caps.googleRecognitionComponent, useOnDeviceApi = false, preferOfflineExtra = false))
            }
            if (caps.standardAvailable) {
                list.add(RecognizerAttempt(component = null, useOnDeviceApi = false, preferOfflineExtra = false))
            }
            if (caps.onDeviceAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                list.add(RecognizerAttempt(component = null, useOnDeviceApi = true, preferOfflineExtra = true))
            }
        }
        return list.distinct()
    }

    private fun cancelScheduledRunnables() {
        silenceTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        silenceTimeoutRunnable = null
        restartSegmentRunnable?.let { mainHandler.removeCallbacks(it) }
        restartSegmentRunnable = null
    }

    private fun scheduleSilenceAutoStopIfNeeded() {
        silenceTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        silenceTimeoutRunnable = null
        if (!isSessionActive || userRequestedStop || speechInProgressInSegment) return

        val remaining = pauseCoordinator.remainingGraceMs()
        if (remaining <= 0L) {
            finishSessionOnTimeout()
            return
        }

        val runnable = Runnable {
            silenceTimeoutRunnable = null
            if (isSessionActive && !speechInProgressInSegment) {
                finishSessionOnTimeout()
            }
        }
        silenceTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, remaining)
    }

    private fun finishSessionOnTimeout() {
        if (!isSessionActive) return
        val merged = pauseCoordinator.commitPendingPartial()
        if (merged.isNotBlank()) {
            finishWithSuccess(merged)
        } else {
            finishWithError("صدایی تشخیص داده نشد؛ لطفاً دوباره صحبت کنید.", offerPopup = false)
        }
    }

    private fun finishWithSuccess(text: String) {
        val cb = sessionOnFinalResult
        clearSessionState()
        cb?.invoke(text)
    }

    private fun finishWithError(message: String, offerPopup: Boolean) {
        val cb = sessionOnError
        clearSessionState()
        cb?.invoke(message, offerPopup)
    }

    private fun clearSessionState() {
        isSessionActive = false
        userRequestedStop = false
        speechInProgressInSegment = false
        cancelScheduledRunnables()
        destroyInternal()
        sessionOnReady = null
        sessionOnRmsNormalized = null
        sessionOnPartialResult = null
        sessionOnFinalResult = null
        sessionOnError = null
    }

    private fun scheduleSegmentRestart(attemptIndex: Int) {
        if (!isSessionActive || userRequestedStop) return
        restartSegmentRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            restartSegmentRunnable = null
            if (isSessionActive && !userRequestedStop) {
                runAttempt(attemptIndex)
            }
        }
        restartSegmentRunnable = runnable
        mainHandler.postDelayed(runnable, SEGMENT_RESTART_DELAY_MS)
    }

    private fun runAttempt(attemptIndex: Int) {
        if (!isSessionActive || userRequestedStop) return
        destroyInternal()
        sessionAttemptIndex = attemptIndex
        speechInProgressInSegment = false

        val attempt = sessionAttempts.getOrNull(attemptIndex) ?: run {
            val committed = pauseCoordinator.commitPendingPartial()
            if (committed.isNotBlank()) {
                finishWithSuccess(committed)
            } else {
                val caps = checkCapabilities(context)
                finishWithError(
                    "تشخیص گفتار داخلی پاسخ نداد؛ پنجره گفتار گوگل یا کیبورد Gboard آماده است.",
                    caps.googleSpeechPopupAvailable
                )
            }
            return
        }

        val instance = runCatching {
            when {
                attempt.useOnDeviceApi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                attempt.component != null ->
                    SpeechRecognizer.createSpeechRecognizer(context, attempt.component)
                else ->
                    SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrNull()

        if (instance == null) {
            if (attemptIndex + 1 < sessionAttempts.size) {
                runAttempt(attemptIndex + 1)
            } else {
                val caps = checkCapabilities(context)
                finishWithError(
                    "راه‌اندازی سرویس گفتار داخلی ناموفق بود؛ از گفتار گوگل یا Gboard استفاده کنید.",
                    caps.googleSpeechPopupAvailable
                )
            }
            return
        }

        recognizer = instance

        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (!isSessionActive) return
                busyRetryCount = 0
                sessionOnReady?.invoke(attempt.useOnDeviceApi)
                scheduleSilenceAutoStopIfNeeded()
            }

            override fun onBeginningOfSpeech() {
                if (!isSessionActive) return
                speechInProgressInSegment = true
                silenceTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                silenceTimeoutRunnable = null
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (!isSessionActive) return
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                sessionOnRmsNormalized?.invoke(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (!isSessionActive) return
                speechInProgressInSegment = false
                scheduleSilenceAutoStopIfNeeded()
            }

            override fun onError(error: Int) {
                if (!isSessionActive) return
                speechInProgressInSegment = false

                if (userRequestedStop) {
                    val committed = pauseCoordinator.commitPendingPartial()
                    if (committed.isNotBlank()) {
                        finishWithSuccess(committed)
                    } else {
                        clearSessionState()
                    }
                    return
                }

                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    val merged = pauseCoordinator.commitPendingPartial()
                    if (merged.isNotBlank()) {
                        sessionOnPartialResult?.invoke(merged)
                    }
                    if (!pauseCoordinator.hasTimedOut()) {
                        scheduleSilenceAutoStopIfNeeded()
                        scheduleSegmentRestart(attemptIndex)
                        return
                    }
                    if (merged.isNotBlank()) {
                        finishWithSuccess(merged)
                    } else {
                        finishWithError(mapSpeechErrorToPersian(error), offerPopup = false)
                    }
                    return
                }

                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && busyRetryCount < MAX_BUSY_RETRIES) {
                    busyRetryCount++
                    scheduleSilenceAutoStopIfNeeded()
                    scheduleSegmentRestart(attemptIndex)
                    return
                }

                val isLanguageUnavailableError = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
                    error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                    )
                val isRecoverableServiceFailure = isLanguageUnavailableError ||
                    error == SpeechRecognizer.ERROR_CLIENT ||
                    error == SpeechRecognizer.ERROR_SERVER ||
                    error == SpeechRecognizer.ERROR_NETWORK ||
                    error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT

                if (isRecoverableServiceFailure && attemptIndex + 1 < sessionAttempts.size) {
                    runAttempt(attemptIndex + 1)
                    return
                }

                val merged = pauseCoordinator.commitPendingPartial()
                if (merged.isNotBlank()) {
                    finishWithSuccess(merged)
                    return
                }

                val caps = checkCapabilities(context)
                val canPopupFallback = isRecoverableServiceFailure && caps.googleSpeechPopupAvailable
                finishWithError(mapSpeechErrorToPersian(error), canPopupFallback)
            }

            override fun onResults(results: Bundle?) {
                if (!isSessionActive) return
                speechInProgressInSegment = false
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = list?.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
                val merged = pauseCoordinator.onSegmentCommitted(best)

                if (merged.isNotBlank()) {
                    sessionOnPartialResult?.invoke(merged)
                }

                if (userRequestedStop || pauseCoordinator.hasTimedOut()) {
                    if (merged.isBlank()) {
                        finishWithError("صدایی تشخیص داده نشد؛ لطفاً واضح‌تر صحبت کنید.", offerPopup = false)
                    } else {
                        finishWithSuccess(merged)
                    }
                } else {
                    scheduleSilenceAutoStopIfNeeded()
                    scheduleSegmentRestart(attemptIndex)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!isSessionActive) return
                val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = list?.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
                if (text.isNotBlank()) {
                    silenceTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                    silenceTimeoutRunnable = null
                    val merged = pauseCoordinator.onPartial(text)
                    if (merged.isNotBlank()) {
                        sessionOnPartialResult?.invoke(merged)
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            applyPersianRecognitionExtras(this, preferOffline = attempt.preferOfflineExtra)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        runCatching {
            instance.startListening(intent)
        }.onFailure { err ->
            if (attemptIndex + 1 < sessionAttempts.size) {
                runAttempt(attemptIndex + 1)
            } else {
                val merged = pauseCoordinator.commitPendingPartial()
                if (merged.isNotBlank()) {
                    finishWithSuccess(merged)
                } else {
                    val caps = checkCapabilities(context)
                    finishWithError(
                        err.localizedMessage ?: "خطا در شروع تشخیص گفتار گوشی.",
                        caps.googleSpeechPopupAvailable
                    )
                }
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            if (!isSessionActive) return@post
            userRequestedStop = true
            cancelScheduledRunnables()
            if (recognizer != null && speechInProgressInSegment) {
                runCatching { recognizer?.stopListening() }
            } else {
                val merged = pauseCoordinator.commitPendingPartial()
                if (merged.isNotBlank()) {
                    finishWithSuccess(merged)
                } else {
                    clearSessionState()
                }
            }
        }
    }

    fun destroy() {
        mainHandler.post {
            clearSessionState()
        }
    }

    private fun destroyInternal() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun mapSpeechErrorToPersian(errorCode: Int): String = when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "خطا در دریافت صدا از میکروفون."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "دسترسی میکروفون صادر نشده است."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER ->
            "سرویس پس‌زمینه گفتار پاسخ نداد؛ لطفاً از «پنجره مستقیم گفتار گوگل» یا «کیبورد صوتی Gboard» استفاده کنید."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            "بسته آفلاین فارسی سرویس پس‌زمینه نصب نیست؛ از «پنجره مستقیم گفتار گوگل» یا «کیبورد صوتی Gboard» استفاده کنید."
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "صدایی تشخیص داده نشد؛ لطفاً دوباره صحبت کنید."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "موتور تشخیص گفتار مشغول است؛ یک لحظه صبر کرده و دوباره بزنید."
        else -> "سرویس پس‌زمینه گفتار در دسترس نبود (کد $errorCode)؛ از گفتار گوگل یا Gboard استفاده کنید."
    }
}
