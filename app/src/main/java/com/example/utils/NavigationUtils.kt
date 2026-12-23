package com.example.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.model.Order
import java.util.Locale

object NavigationUtils {

    /**
     * تولید لینک مستقیم تحت وب مسیریاب بلد با قرارگیری پین در مقصد
     */
    fun getBaladWebUrl(lat: Double, lng: Double): String {
        val latStr = String.format(Locale.US, "%.5f", lat).trimEnd('0').trimEnd('.')
        val lngStr = String.format(Locale.US, "%.5f", lng).trimEnd('0').trimEnd('.')
        return "https://balad.ir/location?latitude=$latStr&longitude=$lngStr&zoom=17"
    }

    fun getNeshanWebUrl(lat: Double, lng: Double): String = getBaladWebUrl(lat, lng)

    fun getNeshanShortUrl(lat: Double, lng: Double): String = getBaladWebUrl(lat, lng)

    // -------------------------------------------------------------------------
    // لینک فاکتور مشتری — دقیقاً مطابق پنل (src/utils/invoiceUrl.ts) و تابع دیتابیس get_public_invoice:
    //   {آدرس پنل}/{کداشتراک}-{کدپیگیری}   مثال: https://iran.example.ir/zm802-zm14051045
    // هر دو بخش slug حروف کوچک و فقط a-z و 0-9 هستند؛ کد اشتراک خالی => zm802؛ کد پیگیری خالی => id.
    // -------------------------------------------------------------------------

    private fun cleanSlugPart(v: String): String =
        v.lowercase(Locale.ROOT).filter { it in 'a'..'z' || it in '0'..'9' }

    /** فقط origin (بدون مسیر/query)؛ بدون پروتکل => https. خالی یعنی نامعتبر. */
    fun normalizeBaseUrl(raw: String?): String {
        var v = raw?.trim().orEmpty()
        if (v.isBlank()) return ""
        if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(v)) v = "https://$v"
        return try {
            val u = Uri.parse(v)
            val scheme = u.scheme?.lowercase(Locale.ROOT).orEmpty()
            val host = u.host.orEmpty()
            if ((scheme != "https" && scheme != "http") || host.isBlank()) return ""
            val port = if (u.port != -1) ":${u.port}" else ""
            "$scheme://$host$port"
        } catch (_: Exception) {
            ""
        }
    }

    fun buildInvoiceSlug(subscriptionCode: String, trackingCode: String, orderId: String): String {
        val sub = cleanSlugPart(subscriptionCode.trim().ifBlank { "ZM-802" }).ifBlank { "zm802" }
        val trk = cleanSlugPart(trackingCode.ifBlank { orderId }.trim()).ifBlank { "1000" }
        return "$sub-$trk"
    }

    /**
     * اولویت آدرس پایه مثل پنل: «آدرس پنل» ثبت‌شده در تنظیمات کارگاه (panel_base_url) و سپس
     * آدرسی که در خود اپ منشی برای اتصال وارد شده است.
     */
    fun buildCustomerInvoiceUrl(
        order: Order,
        workshopPanelBaseUrl: String,
        fallbackPanelUrl: String
    ): String {
        val base = normalizeBaseUrl(workshopPanelBaseUrl).ifBlank { normalizeBaseUrl(fallbackPanelUrl) }
        if (base.isBlank()) return ""
        return "$base/${buildInvoiceSlug(order.subscriptionCode, order.trackingCode, order.id)}"
    }

    fun openUrl(context: Context, url: String, emptyMessage: String = "لینک معتبری برای باز کردن یافت نشد"): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            Toast.makeText(context, emptyMessage, Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            Toast.makeText(context, "مرورگر برای باز کردن لینک یافت نشد", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun copyToClipboard(
        context: Context,
        label: String,
        text: String,
        toastMessage: String = "لینک در حافظه کپی شد"
    ): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            Toast.makeText(context, "لینکی برای کپی وجود ندارد", Toast.LENGTH_SHORT).show()
            return false
        }
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(label, trimmed))
            Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * هدایت راننده به مسیریابی با بلد (Balad).
     * در صورت نبود مختصات دقیق، جستجوی جغرافیایی بر اساس متن آدرس باز می‌شود.
     */
    fun launchBalad(context: Context, lat: Double?, lng: Double?, address: String) {
        if (lat == null || lng == null || (lat == 0.0 && lng == 0.0)) {
            if (address.isBlank()) {
                Toast.makeText(context, "موقعیت جغرافیایی برای این سفارش ثبت نشده است", Toast.LENGTH_SHORT).show()
                return
            }
            val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(address)}")
            for (pkg in listOf("ir.balad", "com.baladmaps")) {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                        setPackage(pkg)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    return
                } catch (_: Exception) {
                }
            }
            try {
                val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "موقعیت جغرافیایی ثبت نشده و مسیریاب یافت نشد", Toast.LENGTH_SHORT).show()
            }
            return
        }

        val latStr = String.format(Locale.US, "%.5f", lat).trimEnd('0').trimEnd('.')
        val lngStr = String.format(Locale.US, "%.5f", lng).trimEnd('0').trimEnd('.')
        val labelSuffix = address.trim().takeIf { it.isNotBlank() }?.let { "(${Uri.encode(it)})" } ?: ""
        val geoUri = Uri.parse("geo:$latStr,$lngStr?q=$latStr,$lngStr$labelSuffix")

        // پکیج‌های رسمی اپلیکیشن مسیریاب بلد در اندروید
        val baladPackages = listOf(
            "ir.balad",
            "com.baladmaps"
        )

        var isAppLaunched = false

        // ۱. تلاش برای باز کردن مستقیم در اپلیکیشن بلد
        for (pkg in baladPackages) {
            try {
                val appIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                    setPackage(pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(appIntent)
                isAppLaunched = true
                break
            } catch (_: Exception) {
            }
        }

        // ۲. در صورت عدم نصب اپلیکیشن بلد، باز کردن لینک تحت وب بلد
        if (!isAppLaunched) {
            try {
                val webUrl = getBaladWebUrl(lat, lng)
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            } catch (_: Exception) {
                // ۳. آخرین گزینه: مسیریاب پیش‌فرض دستگاه
                launchGenericGeo(context, lat, lng, address)
            }
        }
    }

    fun launchNeshan(context: Context, lat: Double?, lng: Double?, address: String) {
        launchBalad(context, lat, lng, address)
    }

    private fun launchGenericGeo(context: Context, lat: Double, lng: Double, label: String) {
        try {
            val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
            val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "برنامه مسیریاب یافت نشد", Toast.LENGTH_SHORT).show()
        }
    }

    fun makePhoneCall(context: Context, phoneNumber: String) {
        try {
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$phoneNumber")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "امکان برقراری تماس وجود ندارد", Toast.LENGTH_SHORT).show()
        }
    }
}
