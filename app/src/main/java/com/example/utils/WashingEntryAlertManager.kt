package com.example.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.Order
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * تشخیص ورود سفارش جدید به منوی شست‌وشو و ارسال اعلان سیستمی + پخش صدای هشدار برای منشی.
 */
object WashingEntryAlertManager {

    private const val PREFS_NAME = "zm_washing_entry_alerts"
    private const val KEY_ENABLED = "washing_entry_alert_enabled"
    private const val KEY_BASELINE_INIT = "washing_baseline_initialized"
    private const val KEY_KNOWN_IDS = "known_washing_order_ids"
    private const val MAX_TRACKED_IDS = 600

    const val CHANNEL_ID = "zm_washing_entry_alerts_v1"
    const val NOTIFICATION_ID = 42050
    const val ACTION_OPEN_WASHING_MENU = "com.example.ACTION_OPEN_WASHING_MENU"

    private const val SOUND_COOLDOWN_MS = 1800L

    @Volatile
    private var lastSoundPlayedAtMs: Long = 0L

    @Volatile
    private var activeRingtone: Ringtone? = null

    private val audioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun isAlertEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, true)
    }

    fun setAlertEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * بررسی لیست سفارش‌های همگام‌سازی‌شده و برگرداندن سفارش‌هایی که به تازگی وارد منوی شست‌وشو شده‌اند.
     * در اولین بار پس از ورود به حساب، وضعیت فعلی به عنوان مبنا ثبت می‌شود تا سفارش‌های قدیمی اعلان تکراری نسازند.
     */
    @Synchronized
    fun evaluateNewlyEnteredOrders(context: Context, orders: List<Order>): List<Order> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val washingMenuOrders = orders.filter { it.stage.isInWashingMenu }
        val preWashingOrderIds = orders.asSequence()
            .filter { it.stage.isBeforeWashingMenu }
            .map { it.id }
            .toSet()

        val initialized = prefs.getBoolean(KEY_BASELINE_INIT, false)
        if (!initialized) {
            val initialIds = washingMenuOrders.map { it.id }.takeLast(MAX_TRACKED_IDS).toSet()
            prefs.edit()
                .putBoolean(KEY_BASELINE_INIT, true)
                .putStringSet(KEY_KNOWN_IDS, initialIds)
                .apply()
            return emptyList()
        }

        val knownIds = prefs.getStringSet(KEY_KNOWN_IDS, emptySet())
            ?.toMutableSet()
            ?: mutableSetOf()

        // اگر سفارشی به مراحل قبل از منوی شست‌وشو (ثبت اولیه یا اعزام جمع‌آوری) برگردانده شود،
        // از لیست دیده‌شده‌ها حذف می‌شود تا در صورت ورود مجدد به منوی شست‌وشو دوباره اعلان صادر شود.
        if (preWashingOrderIds.isNotEmpty()) {
            knownIds.removeAll(preWashingOrderIds)
        }

        val newlyEntered = washingMenuOrders.filter { it.id !in knownIds }

        for (order in washingMenuOrders) {
            knownIds.add(order.id)
        }
        val trimmedIds = if (knownIds.size > MAX_TRACKED_IDS) {
            val currentIds = orders.map { it.id }.toSet()
            val prioritized = knownIds.filter { it in currentIds }.toMutableSet()
            if (prioritized.size > MAX_TRACKED_IDS) {
                prioritized.take(MAX_TRACKED_IDS).toSet()
            } else {
                prioritized
            }
        } else {
            knownIds
        }

        prefs.edit()
            .putStringSet(KEY_KNOWN_IDS, trimmedIds)
            .apply()

        return newlyEntered
    }

    @Synchronized
    fun resetOnSignOut(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_BASELINE_INIT)
            .remove(KEY_KNOWN_IDS)
            .apply()
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return

        val soundUri = runCatching {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }.getOrNull()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channel = NotificationChannel(
            CHANNEL_ID,
            "اعلان ورود سفارش به شست‌وشو",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "هشدار و صدای اعلان هنگام ورود سفارش جدید به منوی شست‌وشو"
            if (soundUri != null) {
                setSound(soundUri, audioAttrs)
            }
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 280L, 140L, 360L)
            enableLights(true)
            lightColor = 0xFF7C3AED.toInt()
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    /**
     * ارسال اعلان سیستمی + پخش صدای هشدار (در صورت فعال بودن تنظیمات و عدم سکوت کامل دستگاه).
     */
    fun notifyAndPlaySound(
        context: Context,
        newlyEnteredOrders: List<Order>,
        workshopName: String = "منشی هوشمند"
    ) {
        if (newlyEnteredOrders.isEmpty() || !isAlertEnabled(context)) return

        postNotification(context, newlyEnteredOrders, workshopName)
        playAlertSoundAndVibrate(context)
    }

    fun postNotification(
        context: Context,
        newlyEnteredOrders: List<Order>,
        workshopName: String = "منشی هوشمند"
    ) {
        if (newlyEnteredOrders.isEmpty()) return
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val first = newlyEnteredOrders.first()
        val title = if (newlyEnteredOrders.size == 1) {
            "ورود سفارش جدید به منوی شست‌وشو"
        } else {
            "${FarsiUtils.toFarsiDigits(newlyEnteredOrders.size.toString())} سفارش جدید وارد منوی شست‌وشو شد"
        }

        val summaryText = if (newlyEnteredOrders.size == 1) {
            val carpetsStr = FarsiUtils.toFarsiDigits(first.carpets.size.toString())
            "${first.customerName} (${first.trackingCode}) • $carpetsStr تخته • ${first.stage.persianLabel}"
        } else {
            val restCount = FarsiUtils.toFarsiDigits((newlyEnteredOrders.size - 1).toString())
            "${first.customerName} (${first.trackingCode}) و $restCount سفارش دیگر"
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_WASHING_MENU
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            42051,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = runCatching {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }.getOrNull()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_smart_receptionist_app)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setSubText(workshopName.ifBlank { "منشی هوشمند" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setColor(0xFF7C3AED.toInt())
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            .setContentIntent(contentPendingIntent)

        if (soundUri != null) {
            builder.setSound(soundUri)
        }

        if (newlyEnteredOrders.size == 1) {
            val details = buildString {
                append("مشتری: ${first.customerName}")
                append("\nکد سفارش: ${first.trackingCode}")
                append("\nوضعیت: ${first.stage.persianLabel}")
                append("\nتعداد فرش: ${FarsiUtils.toFarsiDigits(first.carpets.size.toString())} تخته")
                if (first.totalArea > 0.0) {
                    append(" (${FarsiUtils.formatArea(first.totalArea)})")
                }
            }
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(details))
        } else {
            val inbox = NotificationCompat.InboxStyle().setBigContentTitle(title)
            newlyEnteredOrders.take(5).forEach { ord ->
                inbox.addLine("${ord.trackingCode} • ${ord.customerName} (${FarsiUtils.toFarsiDigits(ord.carpets.size.toString())} تخته)")
            }
            if (newlyEnteredOrders.size > 5) {
                inbox.setSummaryText("+ ${FarsiUtils.toFarsiDigits((newlyEnteredOrders.size - 5).toString())} سفارش دیگر")
            }
            builder.setStyle(inbox)
        }

        try {
            nm.notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS ممکن است در اندروید ۱۳+ هنوز تأیید نشده باشد؛ صدا و بنر داخل برنامه همچنان فعال می‌شوند.
        }
    }

    /**
     * پخش زنگ اعلان واضح در زمان باز بودن برنامه (با احترام به حالت سکوت دستگاه).
     */
    fun playAlertSoundAndVibrate(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastSoundPlayedAtMs < SOUND_COOLDOWN_MS) return
        lastSoundPlayedAtMs = now

        val audioManager = runCatching {
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }.getOrNull()
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

        if (ringerMode != AudioManager.RINGER_MODE_SILENT) {
            triggerVibration(context)
        }
        if (ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return
        }

        val playedRingtone = runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val ringtone = uri?.let { RingtoneManager.getRingtone(context.applicationContext, it) }
            if (ringtone != null) {
                activeRingtone?.let { prev ->
                    runCatching { if (prev.isPlaying) prev.stop() }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    ringtone.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                activeRingtone = ringtone
                ringtone.play()
                audioScope.launch {
                    delay(3500L)
                    runCatching {
                        if (ringtone.isPlaying) ringtone.stop()
                    }
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!playedRingtone) {
            audioScope.launch {
                runCatching {
                    val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 320)
                    delay(420L)
                    tone.release()
                }
            }
        }
    }

    private fun triggerVibration(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createWaveform(longArrayOf(0L, 220L, 120L, 280L), -1)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(longArrayOf(0L, 220L, 120L, 280L), -1)
                }
            }
        }
    }
}
