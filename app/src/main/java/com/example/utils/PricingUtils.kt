package com.example.utils

/**
 * محاسبه‌ی مبلغ کل/مالیات/مبلغ نهایی — باید همیشه دقیقاً با تابع
 * computeOrderTotals در supabase/functions/_shared/orderMapping.ts (سمت
 * سرور، تک منبع حقیقتِ نهایی) یکی بماند. قبل از این فایل، هیچ‌جای اپ
 * مالیات را محاسبه نمی‌کرد؛ ستون taxAmount در OrderEntity از قبل وجود
 * داشت ولی همیشه ۰ می‌ماند و هیچ‌جا استفاده نمی‌شد.
 */
object PricingUtils {

    /** باید دقیقاً با VAT_RATE سمت سرور و OrdersView.tsx (پنل) یکی باشد. */
    const val VAT_RATE: Double = 0.09

    fun calcTax(totalAmount: Long): Long =
        Math.round(totalAmount * VAT_RATE)

    /** ساده‌سازی مبلغ نهایی به هزار تومان (صفر کردن سه رقم آخر، مثلاً ۱۲۳,۴۵۶ -> ۱۲۳,۰۰۰). */
    fun roundDownToThousand(amount: Long): Long =
        if (amount <= 0L) 0L else (amount / 1000L) * 1000L

    /** مبلغ نهایی قابل‌پرداخت = (مبلغ کل + مالیات - تخفیف) ساده‌شده در سطح هزار تومان. */
    fun calcFinalPayable(totalAmount: Long, discountAmount: Long): Long {
        val tax = calcTax(totalAmount)
        val raw = (totalAmount + tax - discountAmount).coerceAtLeast(0L)
        return roundDownToThousand(raw)
    }
}
