package com.example.utils

import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class SettlementBreakdown(
    val totalCash: Long = 0L,
    val totalPos: Long = 0L,
    val totalCardToCard: Long = 0L,
    val totalOnline: Long = 0L,
    val unpaidAmount: Long = 0L,
    val unpaidOrdersCount: Int = 0
) {
    /** جمع مبلغ واقعی تحویلی راننده با احتساب عدم شمارش بیعانه‌های قبلی و جلوگیری از ورود خودکار UNPAID به نقد. */
    val driverCollectedTotal: Long
        get() = totalCash + totalPos + totalCardToCard + totalOnline

    val totalAmount: Long
        get() = driverCollectedTotal
}

/**
 * منطق خالص و یکپارچه محاسبات مالی تسویه‌حساب و تطبیق دقیق سفارش‌های تسویه.
 * به‌عنوان تک‌منبع حقیقت در ManagerViewModel، DriverSettlementScreen و تست‌ها استفاده می‌شود.
 */
object FinancialSettlementUtils {

    /**
     * مبلغ مانده‌ای که پس از کسر پیش‌پرداخت/بیعانه برای تسویه باقی می‌ماند.
     * هرگز مبلغ پیش‌پرداخت قبلی مشتری را دوباره در بدهی راننده حساب نمی‌کند.
     */
    fun collectibleAmount(order: Order): Long {
        val effectiveFinal = if (order.finalPayable > 0L) {
            order.finalPayable
        } else {
            (order.totalAmount + order.taxAmount - order.discountAmount).coerceAtLeast(0L)
        }
        val alreadyPrepaid = maxOf(order.prepaidAmount, order.depositAmount).coerceIn(0L, effectiveFinal)
        val rawCollectible = when {
            order.remainingAmount > 0L -> order.remainingAmount.coerceAtMost(effectiveFinal)
            alreadyPrepaid >= effectiveFinal -> 0L
            alreadyPrepaid > 0L -> (effectiveFinal - alreadyPrepaid).coerceAtLeast(0L)
            order.paymentStatus == PaymentStatus.PAID || order.paymentStatus == PaymentStatus.OFFICE_SETTLED -> 0L
            else -> effectiveFinal
        }
        return PricingUtils.roundDownToThousand(rawCollectible)
    }

    /**
     * محاسبه تفکیک‌شده مبالغ تسویه بر اساس مبلغ واقعی دریافتی (با پشتیبانی از روش پرداخت واقعی ثبت‌شده برای هر سفارش).
     * سفارش‌های با وضعیت نامشخص (UNPAID) به بخش مجزای `unpaidAmount` منتقل می‌شوند تا به‌اشتباه در ستون «نقدی» جمع نشوند.
     */
    fun calculateBreakdown(
        orders: List<Order>,
        methodOverrides: Map<String, PaymentMethod> = emptyMap()
    ): SettlementBreakdown {
        var cash = 0L
        var pos = 0L
        var card = 0L
        var online = 0L
        var unpaid = 0L
        var unpaidCount = 0

        for (ord in orders) {
            val amount = collectibleAmount(ord)
            val method = methodOverrides[ord.id] ?: ord.paymentMethod
            when (method) {
                PaymentMethod.CASH -> cash += amount
                PaymentMethod.POS -> pos += amount
                PaymentMethod.CARD_TO_CARD -> card += amount
                PaymentMethod.ONLINE -> online += amount
                PaymentMethod.UNPAID -> {
                    if (amount > 0L) {
                        unpaid += amount
                        unpaidCount++
                    }
                }
            }
        }
        return SettlementBreakdown(
            totalCash = cash,
            totalPos = pos,
            totalCardToCard = card,
            totalOnline = online,
            unpaidAmount = unpaid,
            unpaidOrdersCount = unpaidCount
        )
    }

    /**
     * تطبیق سخت‌گیرانه سفارش‌های مرتبط با یک سند تسویه.
     * - اگر `orderIds` خالی باشد، هیچ سفارشی تطبیق داده نمی‌شود (حذف fallback خطرناک بستن همه سفارش‌های راننده).
     * - فقط تطبیق دقیق شناسه یا کد پیگیری پذیرفته می‌شود (بدون تطبیق ضعیف فقط-ارقام).
     */
    fun matchSettlementOrders(
        settlement: DriverOfficeSettlement,
        orders: List<Order>
    ): List<Order> {
        val linkedIds = settlement.orderIds
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (linkedIds.isEmpty()) return emptyList()

        return orders.filter { o ->
            linkedIds.any { clean ->
                o.id.equals(clean, ignoreCase = true) ||
                    o.trackingCode.equals(clean, ignoreCase = true)
            }
        }
    }

    fun generateSettlementId(): String {
        val dayStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val suffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase(Locale.US)
        return "STL-$dayStamp-$suffix"
    }

    /**
     * بررسی تغییرات مالی فرم ویرایش سفارش نسبت به نسخه پایه.
     * اگر کاربر فقط نام، آدرس، یادداشت یا تاریخ را تغییر داده باشد، مقادیر پرداخت/بیعانه را بازنویسی نمی‌کنیم
     * تا پرداخت آنلاین زرین‌پال یا ثبت پرداخت راننده روی سرور از بین نرود.
     */
    fun hasFinancialChanges(
        base: Order,
        newTotalAmount: Long,
        newDiscountAmount: Long,
        newDepositAmount: Long,
        newPaymentMethod: PaymentMethod
    ): Boolean {
        return base.totalAmount != newTotalAmount ||
            base.discountAmount != newDiscountAmount ||
            base.depositAmount != newDepositAmount ||
            base.paymentMethod != newPaymentMethod
    }

    /** بررسی تداخل هم‌زمان وضعیت پرداخت/تسویه بین نسخه محلی هنگام باز کردن فرم و آخرین نسخه سرور. */
    fun hasServerFinancialConflict(localBase: Order, latestServer: Order): Boolean {
        val updatedChanged = localBase.updatedAt.isNotBlank() &&
            latestServer.updatedAt.isNotBlank() &&
            localBase.updatedAt != latestServer.updatedAt

        val paymentChanged = localBase.paymentStatus != latestServer.paymentStatus ||
            localBase.prepaidAmount != latestServer.prepaidAmount ||
            localBase.remainingAmount != latestServer.remainingAmount ||
            localBase.officeSettled != latestServer.officeSettled

        return paymentChanged || (updatedChanged && localBase.stage != latestServer.stage)
    }
}
