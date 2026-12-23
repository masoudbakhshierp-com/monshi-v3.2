package com.example.call

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.data.remote.ManagerSupabaseConfig
import com.example.utils.FarsiUtils
import java.util.Locale
import kotlin.math.abs

/**
 * سرویس نمایش کارت شناور بهینه‌شده شناسایی مشتری روی صفحه تماس
 * (بدون تغییر دیالر پیش‌فرض گوشی، با پشتیبانی از جمع‌شدن به حباب، تایمر مکالمه، کپی سریع و تم روشن/تیره).
 */
class IncomingCallerOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var callStateChipView: TextView? = null
    private var collapsedSubtitleView: TextView? = null
    private var currentPayload: CallerOverlayPayload? = null
    private var isCollapsed: Boolean = false
    private var answeredAtElapsedMs: Long = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val callTimerRunnable = object : Runnable {
        override fun run() {
            val active = currentPayload ?: return
            if (!active.isAnswered || overlayView == null) return
            updateLiveDurationLabels()
            mainHandler.postDelayed(this, 1000L)
        }
    }

    private data class OverlayThemePalette(
        val isDark: Boolean,
        val cardTopBg: Int,
        val cardBottomBg: Int,
        val cardStroke: Int,
        val handleColor: Int,
        val titleText: Int,
        val bodyText: Int,
        val mutedText: Int,
        val infoBoxBg: Int,
        val infoBoxStroke: Int,
        val iconBtnBg: Int,
        val iconBtnStroke: Int,
        val iconBtnTint: Int,
        val subBadgeBg: Int,
        val subBadgeStroke: Int,
        val subBadgeText: Int,
        val copyChipBg: Int,
        val copyChipStroke: Int,
        val copyChipText: Int,
        val secondaryBtnBg: Int,
        val secondaryBtnStroke: Int,
        val secondaryBtnText: Int
    )

    private data class PillStyle(
        val label: String,
        val bg: Int,
        val fg: Int,
        val stroke: Int
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_DISMISS) {
            removeOverlayView()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val incomingPayload = extractPayloadFromIntent(intent)
        val initialPayload = incomingPayload ?: currentPayload
        startForegroundSafely(initialPayload)

        if (!IncomingCallerOverlayManager.canDrawOverlays(this)) {
            removeOverlayView()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_MARK_ANSWERED -> {
                val active = currentPayload
                if (active != null && !active.isPreview) {
                    if (answeredAtElapsedMs == 0L) {
                        answeredAtElapsedMs = android.os.SystemClock.elapsedRealtime()
                    }
                    currentPayload = active.copy(isAnswered = true)
                    updateCallStateChip(isAnswered = true, isPreview = false)
                    startCallTimer()
                } else if (overlayView == null) {
                    stopForegroundCompat()
                    stopSelf()
                }
            }
            ACTION_SHOW -> {
                val payload = incomingPayload
                if (payload != null) {
                    val existingPayload = currentPayload
                    val samePhoneAlreadyVisible = overlayView != null &&
                        existingPayload != null &&
                        !payload.isPreview &&
                        !existingPayload.isPreview &&
                        CustomerCallCache.phonesMatch(existingPayload.phone, payload.phone)

                    if (samePhoneAlreadyVisible && existingPayload != null) {
                        val preservedAnswered = existingPayload.isAnswered || payload.isAnswered
                        currentPayload = payload.copy(isAnswered = preservedAnswered)
                        updateCallStateChip(preservedAnswered, payload.isPreview)
                    } else {
                        isCollapsed = false
                        answeredAtElapsedMs = if (payload.isAnswered) android.os.SystemClock.elapsedRealtime() else 0L
                        currentPayload = payload
                        showOrReplaceOverlay(payload)
                        if (payload.isAnswered) {
                            startCallTimer()
                        } else {
                            stopCallTimer()
                        }
                    }
                }
            }
            else -> {
                if (overlayView == null) {
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopCallTimer()
        removeOverlayView()
        stopForegroundCompat()
        super.onDestroy()
    }

    private fun startCallTimer() {
        mainHandler.removeCallbacks(callTimerRunnable)
        mainHandler.post(callTimerRunnable)
    }

    private fun stopCallTimer() {
        mainHandler.removeCallbacks(callTimerRunnable)
    }

    private fun formatElapsedCallDuration(): String {
        if (answeredAtElapsedMs <= 0L) return ""
        val secTotal = ((android.os.SystemClock.elapsedRealtime() - answeredAtElapsedMs) / 1000L).coerceAtLeast(0L)
        val mins = secTotal / 60L
        val secs = secTotal % 60L
        return FarsiUtils.toFarsiDigits(String.format(Locale.US, "%02d:%02d", mins, secs))
    }

    private fun updateLiveDurationLabels() {
        val active = currentPayload ?: return
        val palette = resolvePalette(active.matchKind)
        val style = callStateColors(active.isAnswered, active.isPreview, palette)
        callStateChipView?.apply {
            text = style.label
            setTextColor(style.fg)
            background = roundedBox(style.bg, dp(10), style.stroke, dp(1))
        }
        collapsedSubtitleView?.apply {
            val dur = formatElapsedCallDuration()
            text = if (active.isAnswered && dur.isNotBlank()) {
                "در حال مکالمه • $dur"
            } else {
                FarsiUtils.toFarsiDigits(active.phone)
            }
        }
    }

    private fun startForegroundSafely(payload: CallerOverlayPayload?) {
        ensureNotificationChannel()
        val title = when {
            payload == null -> "شناسایی تماس ورودی"
            payload.matchKind == CallerMatchKind.REGISTERED_CUSTOMER -> "تماس مشتری: ${payload.displayName}"
            payload.matchKind == CallerMatchKind.WORKSHOP_DRIVER -> "تماس سفیر: ${payload.displayName}"
            else -> "تماس ورودی جدید"
        }
        val text = payload?.let { FarsiUtils.toFarsiDigits(it.phone) } ?: "کارت شناور در حال نمایش است"

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            51001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_smart_receptionist_app)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "کارت شناور تماس ورودی",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "نمایش کارت اطلاعات مشتری هنگام تماس ورودی"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun isDarkOverlayTheme(): Boolean {
        val mode = runCatching { ManagerSupabaseConfig(this).getThemeMode() }
            .getOrDefault(ManagerSupabaseConfig.AppThemeMode.SYSTEM)
        return when (mode) {
            ManagerSupabaseConfig.AppThemeMode.DARK -> true
            ManagerSupabaseConfig.AppThemeMode.LIGHT -> false
            ManagerSupabaseConfig.AppThemeMode.SYSTEM -> {
                val nightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightMask == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun resolvePalette(matchKind: CallerMatchKind): OverlayThemePalette {
        val dark = isDarkOverlayTheme()
        val darkStroke = when (matchKind) {
            CallerMatchKind.REGISTERED_CUSTOMER -> Color.parseColor("#B810B981")
            CallerMatchKind.WORKSHOP_DRIVER -> Color.parseColor("#B88B5CF6")
            CallerMatchKind.NEW_CALLER -> Color.parseColor("#B8F97316")
        }
        val lightStroke = when (matchKind) {
            CallerMatchKind.REGISTERED_CUSTOMER -> Color.parseColor("#AA10B981")
            CallerMatchKind.WORKSHOP_DRIVER -> Color.parseColor("#AA7C3AED")
            CallerMatchKind.NEW_CALLER -> Color.parseColor("#AAF97316")
        }

        return if (dark) {
            OverlayThemePalette(
                isDark = true,
                cardTopBg = Color.parseColor("#F5140E27"),
                cardBottomBg = Color.parseColor("#F5231542"),
                cardStroke = darkStroke,
                handleColor = Color.parseColor("#55FFFFFF"),
                titleText = Color.WHITE,
                bodyText = Color.parseColor("#F3F0FF"),
                mutedText = Color.parseColor("#CBD5E1"),
                infoBoxBg = Color.parseColor("#780B051B"),
                infoBoxStroke = Color.parseColor("#44A78BFA"),
                iconBtnBg = Color.parseColor("#1FFFFFFF"),
                iconBtnStroke = Color.parseColor("#40C4B5FD"),
                iconBtnTint = Color.parseColor("#EDE9FE"),
                subBadgeBg = Color.parseColor("#6D28D9"),
                subBadgeStroke = Color.parseColor("#88C4B5FD"),
                subBadgeText = Color.WHITE,
                copyChipBg = Color.parseColor("#24FFFFFF"),
                copyChipStroke = Color.parseColor("#45FFFFFF"),
                copyChipText = Color.parseColor("#E2E8F0"),
                secondaryBtnBg = Color.parseColor("#22FFFFFF"),
                secondaryBtnStroke = Color.parseColor("#55C4B5FD"),
                secondaryBtnText = Color.parseColor("#F5F3FF")
            )
        } else {
            OverlayThemePalette(
                isDark = false,
                cardTopBg = Color.parseColor("#FAFFFFFF"),
                cardBottomBg = Color.parseColor("#FAF4F7FB"),
                cardStroke = lightStroke,
                handleColor = Color.parseColor("#331E293B"),
                titleText = Color.parseColor("#0F172A"),
                bodyText = Color.parseColor("#1E293B"),
                mutedText = Color.parseColor("#475569"),
                infoBoxBg = Color.parseColor("#F1F5F9"),
                infoBoxStroke = Color.parseColor("#CBD5E1"),
                iconBtnBg = Color.parseColor("#EEF2F7"),
                iconBtnStroke = Color.parseColor("#CBD5E1"),
                iconBtnTint = Color.parseColor("#334155"),
                subBadgeBg = Color.parseColor("#EDE9FE"),
                subBadgeStroke = Color.parseColor("#C4B5FD"),
                subBadgeText = Color.parseColor("#5B21B6"),
                copyChipBg = Color.parseColor("#E2E8F0"),
                copyChipStroke = Color.parseColor("#CBD5E1"),
                copyChipText = Color.parseColor("#334155"),
                secondaryBtnBg = Color.parseColor("#E2E8F0"),
                secondaryBtnStroke = Color.parseColor("#CBD5E1"),
                secondaryBtnText = Color.parseColor("#1E293B")
            )
        }
    }

    private fun showOrReplaceOverlay(payload: CallerOverlayPayload, animateEntrance: Boolean = true) {
        val wm = windowManager ?: return
        removeOverlayView(preserveTimer = true)

        val displayMetrics = resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val cardWidth = if (isCollapsed) {
            (screenWidth * 0.86f).toInt().coerceAtMost(dp(340))
        } else {
            (screenWidth * 0.94f).toInt().coerceAtMost(dp(420))
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        @Suppress("DEPRECATION")
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED

        val savedPos = IncomingCallerOverlayManager.getSavedOverlayPosition(this)
        val maxX = ((screenWidth - cardWidth) / 2).coerceAtLeast(0)
        val maxY = (displayMetrics.heightPixels - dp(190)).coerceAtLeast(dp(40))
        val initialX = (savedPos?.first ?: 0).coerceIn(-maxX, maxX)
        val initialY = (savedPos?.second ?: dp(38)).coerceIn(dp(18), maxY)

        val params = WindowManager.LayoutParams(
            cardWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = initialX
            y = initialY
        }

        val view = if (isCollapsed) {
            buildCollapsedPillView(payload, params)
        } else {
            buildOverlayCardView(payload, params)
        }
        overlayParams = params
        overlayView = view

        runCatching {
            wm.addView(view, params)
            if (animateEntrance) {
                view.alpha = 0f
                view.translationY = -dp(14).toFloat()
                view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(200L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }.onFailure {
            overlayView = null
            overlayParams = null
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun toggleCollapsedMode() {
        val active = currentPayload ?: return
        isCollapsed = !isCollapsed
        showOrReplaceOverlay(active, animateEntrance = false)
    }

    private fun removeOverlayView(preserveTimer: Boolean = false) {
        if (!preserveTimer) {
            stopCallTimer()
        }
        val view = overlayView ?: return
        overlayView = null
        overlayParams = null
        callStateChipView = null
        collapsedSubtitleView = null
        runCatching {
            windowManager?.removeViewImmediate(view)
        }.onFailure {
            runCatching { windowManager?.removeView(view) }
        }
    }

    private fun updateCallStateChip(isAnswered: Boolean, isPreview: Boolean) {
        val active = currentPayload ?: return
        val palette = resolvePalette(active.matchKind)
        val style = callStateColors(isAnswered, isPreview, palette)
        callStateChipView?.apply {
            text = style.label
            setTextColor(style.fg)
            background = roundedBox(style.bg, dp(10), style.stroke, dp(1))
        }
        updateLiveDurationLabels()
    }

    private fun callStateColors(isAnswered: Boolean, isPreview: Boolean, palette: OverlayThemePalette): PillStyle {
        return when {
            isPreview -> PillStyle(
                label = "پیش‌نمایش",
                bg = if (palette.isDark) Color.parseColor("#33A78BFA") else Color.parseColor("#EDE9FE"),
                fg = if (palette.isDark) Color.parseColor("#DDD6FE") else Color.parseColor("#6D28D9"),
                stroke = if (palette.isDark) Color.parseColor("#77A78BFA") else Color.parseColor("#C4B5FD")
            )
            isAnswered -> {
                val dur = formatElapsedCallDuration()
                val label = if (dur.isNotBlank()) "مکالمه • $dur" else "در حال مکالمه"
                PillStyle(
                    label = label,
                    bg = if (palette.isDark) Color.parseColor("#2B10B981") else Color.parseColor("#DCFCE7"),
                    fg = if (palette.isDark) Color.parseColor("#6EE7B7") else Color.parseColor("#047857"),
                    stroke = if (palette.isDark) Color.parseColor("#8810B981") else Color.parseColor("#6EE7B7")
                )
            }
            else -> PillStyle(
                label = "تماس ورودی",
                bg = if (palette.isDark) Color.parseColor("#2EF59E0B") else Color.parseColor("#FEF3C7"),
                fg = if (palette.isDark) Color.parseColor("#FCD34D") else Color.parseColor("#B45309"),
                stroke = if (palette.isDark) Color.parseColor("#88F59E0B") else Color.parseColor("#FCD34D")
            )
        }
    }

    private fun categoryStyle(payload: CallerOverlayPayload, palette: OverlayThemePalette): PillStyle {
        return when (payload.matchKind) {
            CallerMatchKind.REGISTERED_CUSTOMER -> {
                val countSuffix = if (payload.ordersCount > 0) {
                    " • ${FarsiUtils.toFarsiDigits(payload.ordersCount.toString())} سفارش"
                } else ""
                val title = if (payload.ordersCount > 1) "مشتری وفادار" else "مشتری ثبت‌شده"
                PillStyle(
                    label = "$title$countSuffix",
                    bg = if (palette.isDark) Color.parseColor("#2B10B981") else Color.parseColor("#D1FAE5"),
                    fg = if (palette.isDark) Color.parseColor("#6EE7B7") else Color.parseColor("#065F46"),
                    stroke = if (palette.isDark) Color.parseColor("#8810B981") else Color.parseColor("#6EE7B7")
                )
            }
            CallerMatchKind.WORKSHOP_DRIVER -> PillStyle(
                label = "سفیر کارگاه",
                bg = if (palette.isDark) Color.parseColor("#338B5CF6") else Color.parseColor("#EDE9FE"),
                fg = if (palette.isDark) Color.parseColor("#DDD6FE") else Color.parseColor("#5B21B6"),
                stroke = if (palette.isDark) Color.parseColor("#88A78BFA") else Color.parseColor("#C4B5FD")
            )
            CallerMatchKind.NEW_CALLER -> PillStyle(
                label = "شماره جدید",
                bg = if (palette.isDark) Color.parseColor("#30F97316") else Color.parseColor("#FFEDD5"),
                fg = if (palette.isDark) Color.parseColor("#FDBA74") else Color.parseColor("#C2410C"),
                stroke = if (palette.isDark) Color.parseColor("#88F97316") else Color.parseColor("#FDBA74")
            )
        }
    }

    private fun buildCollapsedPillView(
        payload: CallerOverlayPayload,
        params: WindowManager.LayoutParams
    ): View {
        val palette = resolvePalette(payload.matchKind)
        val wrapper = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }

        val pillBg = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(palette.cardTopBg, palette.cardBottomBg)
        ).apply {
            cornerRadius = dp(28).toFloat()
            setStroke(dp(1.2f), palette.cardStroke)
        }

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = pillBg
            elevation = dp(12).toFloat()
            setPadding(dp(10), dp(6), dp(8), dp(6))
        }

        val dotColor = when (payload.matchKind) {
            CallerMatchKind.REGISTERED_CUSTOMER -> Color.parseColor("#10B981")
            CallerMatchKind.WORKSHOP_DRIVER -> Color.parseColor("#8B5CF6")
            CallerMatchKind.NEW_CALLER -> Color.parseColor("#F97316")
        }
        val statusDot = View(this).apply {
            background = roundedBox(dotColor, dp(6), Color.TRANSPARENT, 0)
        }
        pill.addView(statusDot, LinearLayout.LayoutParams(dp(10), dp(10)).apply {
            marginEnd = dp(8)
        })

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val titleTv = TextView(this).apply {
            text = payload.displayName
            setTextColor(palette.titleText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val dur = formatElapsedCallDuration()
        val subTv = TextView(this).apply {
            text = if (payload.isAnswered && dur.isNotBlank()) {
                "در حال مکالمه • $dur"
            } else {
                FarsiUtils.toFarsiDigits(payload.phone)
            }
            setTextColor(palette.mutedText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }.also { collapsedSubtitleView = it }

        textCol.addView(titleTv)
        textCol.addView(subTv)
        pill.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        })

        val expandBtn = ImageButton(this).apply {
            contentDescription = "باز کردن جزئیات کارت"
            setImageResource(R.drawable.ic_overlay_expand)
            imageTintList = ColorStateList.valueOf(palette.iconBtnTint)
            background = roundedBox(palette.iconBtnBg, dp(12), palette.iconBtnStroke, dp(1))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(9), dp(9), dp(9), dp(9))
            setOnClickListener { toggleCollapsedMode() }
        }
        pill.addView(expandBtn, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(6) })

        val closeBtn = ImageButton(this).apply {
            contentDescription = "بستن کارت شناور"
            setImageResource(R.drawable.ic_overlay_close)
            imageTintList = ColorStateList.valueOf(palette.iconBtnTint)
            background = roundedBox(palette.iconBtnBg, dp(12), palette.iconBtnStroke, dp(1))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { dismissSelf() }
        }
        pill.addView(closeBtn, LinearLayout.LayoutParams(dp(44), dp(44)))

        attachDragAndSwipeBehavior(pill, wrapper, params)
        wrapper.addView(pill, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        return wrapper
    }

    private fun buildOverlayCardView(
        payload: CallerOverlayPayload,
        params: WindowManager.LayoutParams
    ): View {
        val palette = resolvePalette(payload.matchKind)
        val wrapper = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(4), dp(4), dp(4), dp(10))
        }

        val cardBackground = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(palette.cardTopBg, palette.cardBottomBg)
        ).apply {
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1.3f), palette.cardStroke)
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = cardBackground
            elevation = dp(14).toFloat()
            setPadding(dp(13), dp(7), dp(13), dp(12))
        }

        // دستگیره کشیدن و جابه‌جایی بالای کارت
        val dragHandle = View(this).apply {
            background = roundedBox(palette.handleColor, dp(3), Color.TRANSPARENT, 0)
        }
        card.addView(dragHandle, LinearLayout.LayoutParams(dp(36), dp(3.5f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(7)
        })

        // ردیف اول: نشان دسته‌بندی + وضعیت/تایمر مکالمه + دکمه کوچک‌سازی و بستن
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val kindBadge = buildBadgeTextView(categoryStyle(payload, palette))
        topRow.addView(kindBadge, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(5) })

        val stateBadge = buildBadgeTextView(callStateColors(payload.isAnswered, payload.isPreview, palette)).also {
            callStateChipView = it
        }
        topRow.addView(stateBadge, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        topRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        val minimizeButton = ImageButton(this).apply {
            contentDescription = "کوچک‌سازی کارت"
            setImageResource(R.drawable.ic_overlay_minimize)
            imageTintList = ColorStateList.valueOf(palette.iconBtnTint)
            background = roundedBox(palette.iconBtnBg, dp(11), palette.iconBtnStroke, dp(1))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { toggleCollapsedMode() }
        }
        topRow.addView(minimizeButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginEnd = dp(6)
        })

        val closeButton = ImageButton(this).apply {
            contentDescription = "بستن کارت شناور"
            setImageResource(R.drawable.ic_overlay_close)
            imageTintList = ColorStateList.valueOf(palette.iconBtnTint)
            background = roundedBox(palette.iconBtnBg, dp(11), palette.iconBtnStroke, dp(1))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { dismissSelf() }
        }
        topRow.addView(closeButton, LinearLayout.LayoutParams(dp(44), dp(44)))

        card.addView(topRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        // ردیف دوم: آواتار + نام مشتری/سفیر + شماره تماس با کپی یک‌ضرب + اشتراک
        val identityRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val avatarBg = when (payload.matchKind) {
            CallerMatchKind.REGISTERED_CUSTOMER -> if (palette.isDark) Color.parseColor("#3310B981") else Color.parseColor("#D1FAE5")
            CallerMatchKind.WORKSHOP_DRIVER -> if (palette.isDark) Color.parseColor("#368B5CF6") else Color.parseColor("#EDE9FE")
            CallerMatchKind.NEW_CALLER -> if (palette.isDark) Color.parseColor("#33F97316") else Color.parseColor("#FFEDD5")
        }
        val avatarTint = when (payload.matchKind) {
            CallerMatchKind.REGISTERED_CUSTOMER -> if (palette.isDark) Color.parseColor("#6EE7B7") else Color.parseColor("#047857")
            CallerMatchKind.WORKSHOP_DRIVER -> if (palette.isDark) Color.parseColor("#DDD6FE") else Color.parseColor("#6D28D9")
            CallerMatchKind.NEW_CALLER -> if (palette.isDark) Color.parseColor("#FDBA74") else Color.parseColor("#C2410C")
        }
        val avatarView = ImageView(this).apply {
            setImageResource(
                if (payload.matchKind == CallerMatchKind.WORKSHOP_DRIVER) {
                    R.drawable.ic_overlay_truck
                } else {
                    R.drawable.ic_overlay_person
                }
            )
            imageTintList = ColorStateList.valueOf(avatarTint)
            background = roundedBox(avatarBg, dp(14), avatarTint.withAlpha(0x55), dp(1))
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        identityRow.addView(avatarView, LinearLayout.LayoutParams(dp(46), dp(46)).apply {
            marginEnd = dp(11)
        })

        val nameCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val nameText = TextView(this).apply {
            text = payload.displayName
            setTextColor(palette.titleText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17.5f)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        nameCol.addView(nameText)

        val phoneSubRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val phoneText = TextView(this).apply {
            text = FarsiUtils.toFarsiDigits(payload.phone)
            textDirection = View.TEXT_DIRECTION_LTR
            setTextColor(palette.mutedText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
        }
        phoneSubRow.addView(phoneText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) })

        val copyPhoneBtn = TextView(this).apply {
            text = "کپی"
            setTextColor(palette.copyChipText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTypeface(typeface, Typeface.BOLD)
            background = roundedBox(palette.copyChipBg, dp(7), palette.copyChipStroke, dp(0.8f))
            setPadding(dp(7), dp(2), dp(7), dp(2))
            setOnClickListener {
                copyTextToClipboard("شماره تماس", payload.phone)
                text = "کپی شد ✓"
                mainHandler.postDelayed({ text = "کپی" }, 1600L)
            }
        }
        phoneSubRow.addView(copyPhoneBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) })

        if (payload.subscriptionCode.isNotBlank()) {
            val subBadge = TextView(this).apply {
                text = "اشتراک ${FarsiUtils.toFarsiDigits(payload.subscriptionCode)}"
                setTextColor(palette.subBadgeText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTypeface(typeface, Typeface.BOLD)
                background = roundedBox(
                    bgColor = palette.subBadgeBg,
                    radiusPx = dp(8),
                    strokeColor = palette.subBadgeStroke,
                    strokeWidthPx = dp(0.8f)
                )
                setPadding(dp(7), dp(2), dp(7), dp(2))
            }
            phoneSubRow.addView(subBadge)
        }

        nameCol.addView(phoneSubRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(3) })

        identityRow.addView(nameCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(identityRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(9) })

        // ردیف سوم: باکس فشرده سوابق، مانده حساب، آدرس و یادداشت
        val unsettledToShow = maxOf(payload.totalUnsettledAmount, payload.latestOrderRemainingAmount)
        val hasDetails = payload.ordersCount > 0 ||
            payload.latestOrderSummary.isNotBlank() ||
            payload.address.isNotBlank() ||
            payload.customerNotes.isNotBlank() ||
            payload.driverPlateOrNote.isNotBlank() ||
            payload.matchKind == CallerMatchKind.NEW_CALLER

        if (hasDetails) {
            val infoBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = roundedBox(
                    bgColor = palette.infoBoxBg,
                    radiusPx = dp(14),
                    strokeColor = palette.infoBoxStroke,
                    strokeWidthPx = dp(1)
                )
                setPadding(dp(11), dp(8), dp(11), dp(8))
            }

            if (payload.matchKind == CallerMatchKind.NEW_CALLER) {
                val hintView = TextView(this).apply {
                    text = "این شماره هنوز در لیست مشتریان اپ ثبت نشده است."
                    setTextColor(if (palette.isDark) Color.parseColor("#FDE68A") else Color.parseColor("#B45309"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                }
                infoBox.addView(hintView)
            } else {
                if (payload.latestOrderSummary.isNotBlank() || unsettledToShow > 0L) {
                    val orderRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutDirection = View.LAYOUT_DIRECTION_RTL
                    }

                    val summaryTv = TextView(this).apply {
                        text = FarsiUtils.toFarsiDigits(
                            payload.latestOrderSummary.ifBlank {
                                "${payload.ordersCount} سفارش ثبت‌شده"
                            }
                        )
                        setTextColor(if (palette.isDark) Color.parseColor("#A7F3D0") else Color.parseColor("#065F46"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
                        setTypeface(typeface, Typeface.BOLD)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    orderRow.addView(summaryTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

                    if (unsettledToShow > 0L) {
                        val balanceBadge = buildBadgeTextView(
                            PillStyle(
                                label = "مانده: ${FarsiUtils.formatPrice(unsettledToShow)}",
                                bg = if (palette.isDark) Color.parseColor("#38F59E0B") else Color.parseColor("#FEF3C7"),
                                fg = if (palette.isDark) Color.parseColor("#FDE68A") else Color.parseColor("#92400E"),
                                stroke = if (palette.isDark) Color.parseColor("#88F59E0B") else Color.parseColor("#F59E0B")
                            )
                        )
                        orderRow.addView(balanceBadge, LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = dp(6) })
                    } else if (payload.ordersCount > 0) {
                        val settledBadge = buildBadgeTextView(
                            PillStyle(
                                label = "تسویه ✓",
                                bg = if (palette.isDark) Color.parseColor("#2B10B981") else Color.parseColor("#DCFCE7"),
                                fg = if (palette.isDark) Color.parseColor("#6EE7B7") else Color.parseColor("#047857"),
                                stroke = if (palette.isDark) Color.parseColor("#6610B981") else Color.parseColor("#6EE7B7")
                            )
                        )
                        orderRow.addView(settledBadge, LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = dp(6) })
                    }

                    infoBox.addView(orderRow, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (payload.address.isNotBlank() || payload.customerNotes.isNotBlank()) {
                            bottomMargin = dp(5)
                        }
                    })
                }

                if (payload.address.isNotBlank()) {
                    val addrRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.TOP
                        layoutDirection = View.LAYOUT_DIRECTION_RTL
                    }
                    val locIcon = ImageView(this).apply {
                        setImageResource(R.drawable.ic_overlay_location)
                        imageTintList = ColorStateList.valueOf(
                            if (palette.isDark) Color.parseColor("#FDBA74") else Color.parseColor("#EA580C")
                        )
                    }
                    addrRow.addView(locIcon, LinearLayout.LayoutParams(dp(14), dp(14)).apply {
                        topMargin = dp(2)
                        marginEnd = dp(5)
                    })
                    val addrText = TextView(this).apply {
                        text = payload.address
                        setTextColor(palette.bodyText)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        setOnClickListener {
                            copyTextToClipboard("آدرس مشتری", payload.address)
                            val original = payload.address
                            text = "آدرس کپی شد ✓"
                            mainHandler.postDelayed({ text = original }, 1500L)
                        }
                    }
                    addrRow.addView(addrText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    infoBox.addView(addrRow, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (payload.customerNotes.isNotBlank() || payload.driverPlateOrNote.isNotBlank()) {
                            bottomMargin = dp(4)
                        }
                    })
                }

                if (payload.customerNotes.isNotBlank()) {
                    val noteText = TextView(this).apply {
                        text = "یادداشت: ${payload.customerNotes}"
                        setTextColor(if (palette.isDark) Color.parseColor("#FDE68A") else Color.parseColor("#9A3412"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    infoBox.addView(noteText)
                }

                if (payload.driverPlateOrNote.isNotBlank()) {
                    val driverNote = TextView(this).apply {
                        text = FarsiUtils.toFarsiDigits(payload.driverPlateOrNote)
                        setTextColor(palette.bodyText)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
                    }
                    infoBox.addView(driverNote)
                }
            }

            card.addView(infoBox, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(9) })
        }

        // ردیف چهارم: دکمه‌های کاربردی پایین کارت
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val primaryLabel = if (payload.matchKind == CallerMatchKind.WORKSHOP_DRIVER) {
            "ورود به برنامه"
        } else {
            "ثبت سفارش جدید"
        }

        val primaryBtnBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            if (payload.matchKind == CallerMatchKind.REGISTERED_CUSTOMER) {
                intArrayOf(Color.parseColor("#10B981"), Color.parseColor("#047857"))
            } else {
                intArrayOf(Color.parseColor("#FB923C"), Color.parseColor("#EA580C"))
            }
        ).apply {
            cornerRadius = dp(13).toFloat()
            setStroke(
                dp(1),
                if (payload.matchKind == CallerMatchKind.REGISTERED_CUSTOMER) {
                    Color.parseColor("#88A7F3D0")
                } else {
                    Color.parseColor("#88FED7AA")
                }
            )
        }

        val primaryBtn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = primaryBtnBg
            minimumHeight = dp(48)
            setPadding(dp(12), dp(0), dp(12), dp(0))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (payload.matchKind == CallerMatchKind.WORKSHOP_DRIVER) {
                    openMainApp()
                } else {
                    openOrderFormForCaller(payload)
                }
            }
        }
        val orderIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_overlay_order)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }
        primaryBtn.addView(orderIcon, LinearLayout.LayoutParams(dp(16), dp(16)).apply {
            marginEnd = dp(6)
        })
        val primaryText = TextView(this).apply {
            text = primaryLabel
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        primaryBtn.addView(primaryText)

        actionsRow.addView(primaryBtn, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
            marginEnd = dp(8)
        })

        if (payload.matchKind == CallerMatchKind.REGISTERED_CUSTOMER && payload.ordersCount > 0) {
            val historyBtn = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                background = roundedBox(
                    bgColor = palette.secondaryBtnBg,
                    radiusPx = dp(13),
                    strokeColor = palette.secondaryBtnStroke,
                    strokeWidthPx = dp(1)
                )
                minimumHeight = dp(48)
                setPadding(dp(12), dp(0), dp(12), dp(0))
                isClickable = true
                isFocusable = true
                setOnClickListener { openCustomerOrdersHistory(payload) }
            }
            val histIcon = ImageView(this).apply {
                setImageResource(R.drawable.ic_overlay_history)
                imageTintList = ColorStateList.valueOf(palette.secondaryBtnText)
            }
            historyBtn.addView(histIcon, LinearLayout.LayoutParams(dp(15), dp(15)).apply {
                marginEnd = dp(5)
            })
            val histText = TextView(this).apply {
                text = "سوابق (${FarsiUtils.toFarsiDigits(payload.ordersCount.toString())})"
                setTextColor(palette.secondaryBtnText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
            }
            historyBtn.addView(histText)
            actionsRow.addView(historyBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(48)
            ))
        } else {
            val dismissBtn = TextView(this).apply {
                text = "بستن"
                gravity = Gravity.CENTER
                setTextColor(palette.secondaryBtnText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTypeface(typeface, Typeface.BOLD)
                background = roundedBox(
                    bgColor = palette.secondaryBtnBg,
                    radiusPx = dp(13),
                    strokeColor = palette.secondaryBtnStroke,
                    strokeWidthPx = dp(1)
                )
                minimumHeight = dp(48)
                setPadding(dp(18), dp(0), dp(18), dp(0))
                isClickable = true
                isFocusable = true
                setOnClickListener { dismissSelf() }
            }
            actionsRow.addView(dismissBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(48)
            ))
        }

        card.addView(actionsRow)

        attachDragAndSwipeBehavior(card, wrapper, params)

        wrapper.addView(card, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        return wrapper
    }

    private fun buildBadgeTextView(style: PillStyle): TextView {
        return TextView(this).apply {
            text = style.label
            setTextColor(style.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTypeface(typeface, Typeface.BOLD)
            background = roundedBox(style.bg, dp(9), style.stroke, dp(1))
            setPadding(dp(8), dp(2.5f), dp(8), dp(2.5f))
            maxLines = 1
        }
    }

    private fun attachDragAndSwipeBehavior(
        dragTarget: View,
        rootView: View,
        params: WindowManager.LayoutParams
    ) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startRawX = 0f
        var startRawY = 0f
        var initialX = 0
        var initialY = 0
        var isDragging = false
        var velocityTracker: VelocityTracker? = null

        dragTarget.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    initialX = params.x
                    initialY = params.y
                    isDragging = false
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain()?.apply { addMovement(event) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
                    val dx = (event.rawX - startRawX).toInt()
                    val dy = (event.rawY - startRawY).toInt()
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val metrics = resources.displayMetrics
                        val maxY = (metrics.heightPixels - rootView.height.coerceAtLeast(dp(64))).coerceAtLeast(dp(20))
                        val allowSwipeSlack = dp(120)
                        val maxX = ((metrics.widthPixels - params.width) / 2).coerceAtLeast(0) + allowSwipeSlack
                        params.x = (initialX + dx).coerceIn(-maxX, maxX)
                        params.y = (initialY + dy).coerceIn(dp(12), maxY)
                        runCatching { windowManager?.updateViewLayout(rootView, params) }

                        val dismissThreshold = (params.width * 0.42f).coerceAtLeast(dp(120).toFloat())
                        val alphaProgress = (abs(params.x) / dismissThreshold).coerceIn(0f, 0.55f)
                        rootView.alpha = 1f - alphaProgress
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    var dismissAnimated = false
                    if (isDragging) {
                        velocityTracker?.computeCurrentVelocity(1000)
                        val vx = velocityTracker?.xVelocity ?: 0f
                        val dx = event.rawX - startRawX
                        val metrics = resources.displayMetrics
                        val maxBoundX = ((metrics.widthPixels - params.width) / 2).coerceAtLeast(0)
                        val flingDismiss = abs(vx) > 1450f && abs(dx) > dp(65)
                        val dragDismiss = abs(params.x) > (params.width * 0.45f)

                        if (flingDismiss || dragDismiss) {
                            dismissAnimated = true
                            val direction = if (dx >= 0) 1f else -1f
                            rootView.animate()
                                .alpha(0f)
                                .translationX(direction * dp(180))
                                .setDuration(150L)
                                .withEndAction { dismissSelf() }
                                .start()
                        } else {
                            params.x = params.x.coerceIn(-maxBoundX, maxBoundX)
                            rootView.alpha = 1f
                            runCatching { windowManager?.updateViewLayout(rootView, params) }
                            IncomingCallerOverlayManager.saveOverlayPosition(this, params.x, params.y)
                        }
                    }
                    velocityTracker?.recycle()
                    velocityTracker = null
                    isDragging && !dismissAnimated || dismissAnimated
                }
                else -> false
            }
        }
    }

    private fun copyTextToClipboard(label: String, value: String) {
        if (value.isBlank()) return
        runCatching {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        }
    }

    private fun openMainApp() {
        dismissSelf()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        runCatching { startActivity(intent) }
    }

    private fun openCustomerOrdersHistory(payload: CallerOverlayPayload) {
        dismissSelf()
        val intent = Intent(this, MainActivity::class.java).apply {
            action = IncomingCallerOverlayManager.ACTION_VIEW_CUSTOMER_ORDERS
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_PHONE, payload.phone)
        }
        runCatching { startActivity(intent) }
    }

    private fun openOrderFormForCaller(payload: CallerOverlayPayload) {
        dismissSelf()
        val prefillName = if (payload.matchKind == CallerMatchKind.REGISTERED_CUSTOMER && !payload.isPreview) {
            payload.displayName
        } else if (payload.isPreview && payload.matchKind == CallerMatchKind.REGISTERED_CUSTOMER) {
            payload.displayName.removeSuffix(" (نمونه)").trim()
        } else {
            ""
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            action = IncomingCallerOverlayManager.ACTION_NEW_ORDER_FOR_CALLER
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_PHONE, payload.phone)
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_NAME, prefillName)
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_ADDRESS, payload.address)
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_SUBSCRIPTION, payload.subscriptionCode)
            payload.lat?.let { putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_LAT, it) }
            payload.lng?.let { putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_LNG, it) }
        }
        runCatching { startActivity(intent) }
    }

    private fun dismissSelf() {
        removeOverlayView()
        stopForegroundCompat()
        stopSelf()
    }

    private fun roundedBox(
        bgColor: Int,
        radiusPx: Int,
        strokeColor: Int,
        strokeWidthPx: Int
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(bgColor)
            cornerRadius = radiusPx.toFloat()
            if (strokeWidthPx > 0 && strokeColor != Color.TRANSPARENT) {
                setStroke(strokeWidthPx, strokeColor)
            }
        }
    }

    private fun Int.withAlpha(alphaByte: Int): Int {
        return (this and 0x00FFFFFF) or ((alphaByte and 0xFF) shl 24)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    private fun extractPayloadFromIntent(intent: Intent?): CallerOverlayPayload? {
        if (intent == null || !intent.hasExtra(EXTRA_PHONE)) return null
        val phone = intent.getStringExtra(EXTRA_PHONE).orEmpty()
        if (phone.isBlank()) return null
        val kindName = intent.getStringExtra(EXTRA_MATCH_KIND).orEmpty()
        val kind = CallerMatchKind.entries.firstOrNull { it.name == kindName } ?: CallerMatchKind.NEW_CALLER
        val lat = if (intent.hasExtra(EXTRA_LAT)) intent.getDoubleExtra(EXTRA_LAT, 0.0).takeIf { it != 0.0 } else null
        val lng = if (intent.hasExtra(EXTRA_LNG)) intent.getDoubleExtra(EXTRA_LNG, 0.0).takeIf { it != 0.0 } else null

        return CallerOverlayPayload(
            phone = phone,
            displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME).orEmpty().ifBlank { "مشتری" },
            matchKind = kind,
            subscriptionCode = intent.getStringExtra(EXTRA_SUBSCRIPTION_CODE).orEmpty(),
            address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty(),
            ordersCount = intent.getIntExtra(EXTRA_ORDERS_COUNT, 0),
            latestOrderSummary = intent.getStringExtra(EXTRA_LATEST_ORDER_SUMMARY).orEmpty(),
            driverPlateOrNote = intent.getStringExtra(EXTRA_DRIVER_NOTE).orEmpty(),
            lat = lat,
            lng = lng,
            isAnswered = intent.getBooleanExtra(EXTRA_IS_ANSWERED, false),
            isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false),
            latestOrderTrackingCode = intent.getStringExtra(EXTRA_LATEST_ORDER_TRACKING).orEmpty(),
            latestOrderStageLabel = intent.getStringExtra(EXTRA_LATEST_ORDER_STAGE).orEmpty(),
            latestOrderRemainingAmount = intent.getLongExtra(EXTRA_LATEST_REMAINING, 0L),
            totalUnsettledAmount = intent.getLongExtra(EXTRA_TOTAL_UNSETTLED, 0L),
            customerNotes = intent.getStringExtra(EXTRA_CUSTOMER_NOTES).orEmpty()
        )
    }

    companion object {
        private const val CHANNEL_ID = "zm_caller_overlay_service_v1"
        private const val NOTIFICATION_ID = 42080

        private const val ACTION_SHOW = "com.example.call.action.SHOW_OVERLAY"
        private const val ACTION_MARK_ANSWERED = "com.example.call.action.MARK_ANSWERED"
        private const val ACTION_DISMISS = "com.example.call.action.DISMISS_OVERLAY"

        private const val EXTRA_PHONE = "extra_phone"
        private const val EXTRA_DISPLAY_NAME = "extra_display_name"
        private const val EXTRA_MATCH_KIND = "extra_match_kind"
        private const val EXTRA_SUBSCRIPTION_CODE = "extra_subscription_code"
        private const val EXTRA_ADDRESS = "extra_address"
        private const val EXTRA_ORDERS_COUNT = "extra_orders_count"
        private const val EXTRA_LATEST_ORDER_SUMMARY = "extra_latest_order_summary"
        private const val EXTRA_DRIVER_NOTE = "extra_driver_note"
        private const val EXTRA_LAT = "extra_lat"
        private const val EXTRA_LNG = "extra_lng"
        private const val EXTRA_IS_ANSWERED = "extra_is_answered"
        private const val EXTRA_IS_PREVIEW = "extra_is_preview"
        private const val EXTRA_LATEST_ORDER_TRACKING = "extra_latest_order_tracking"
        private const val EXTRA_LATEST_ORDER_STAGE = "extra_latest_order_stage"
        private const val EXTRA_LATEST_REMAINING = "extra_latest_remaining"
        private const val EXTRA_TOTAL_UNSETTLED = "extra_total_unsettled"
        private const val EXTRA_CUSTOMER_NOTES = "extra_customer_notes"

        fun buildShowIntent(context: Context, payload: CallerOverlayPayload): Intent {
            return Intent(context, IncomingCallerOverlayService::class.java).apply {
                action = ACTION_SHOW
                putExtra(EXTRA_PHONE, payload.phone)
                putExtra(EXTRA_DISPLAY_NAME, payload.displayName)
                putExtra(EXTRA_MATCH_KIND, payload.matchKind.name)
                putExtra(EXTRA_SUBSCRIPTION_CODE, payload.subscriptionCode)
                putExtra(EXTRA_ADDRESS, payload.address)
                putExtra(EXTRA_ORDERS_COUNT, payload.ordersCount)
                putExtra(EXTRA_LATEST_ORDER_SUMMARY, payload.latestOrderSummary)
                putExtra(EXTRA_DRIVER_NOTE, payload.driverPlateOrNote)
                payload.lat?.let { putExtra(EXTRA_LAT, it) }
                payload.lng?.let { putExtra(EXTRA_LNG, it) }
                putExtra(EXTRA_IS_ANSWERED, payload.isAnswered)
                putExtra(EXTRA_IS_PREVIEW, payload.isPreview)
                putExtra(EXTRA_LATEST_ORDER_TRACKING, payload.latestOrderTrackingCode)
                putExtra(EXTRA_LATEST_ORDER_STAGE, payload.latestOrderStageLabel)
                putExtra(EXTRA_LATEST_REMAINING, payload.latestOrderRemainingAmount)
                putExtra(EXTRA_TOTAL_UNSETTLED, payload.totalUnsettledAmount)
                putExtra(EXTRA_CUSTOMER_NOTES, payload.customerNotes)
            }
        }

        fun buildAnsweredIntent(context: Context): Intent {
            return Intent(context, IncomingCallerOverlayService::class.java).apply {
                action = ACTION_MARK_ANSWERED
            }
        }
    }
}
