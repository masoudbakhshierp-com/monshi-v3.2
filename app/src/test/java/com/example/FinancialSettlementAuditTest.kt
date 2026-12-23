package com.example

import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.SettlementStatus
import com.example.data.model.WashStage
import com.example.utils.FinancialSettlementUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialSettlementAuditTest {

    private fun sampleOrder(
        id: String = "ZM-1404-1001",
        trackingCode: String = id,
        finalPayable: Long = 1_000_000L,
        totalAmount: Long = 917_431L,
        taxAmount: Long = 82_569L,
        discountAmount: Long = 0L,
        depositAmount: Long = 0L,
        prepaidAmount: Long = 0L,
        remainingAmount: Long = 1_000_000L,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        paymentStatus: PaymentStatus = PaymentStatus.UNPAID,
        stage: WashStage = WashStage.DELIVERED,
        driverId: String? = "drv-1",
        officeSettled: Boolean = false,
        updatedAt: String = "2026-11-17T08:00:00.000000+00:00"
    ) = Order(
        id = id,
        trackingCode = trackingCode,
        customerName = "مشتری تست",
        customerPhone = "09120000001",
        customerAddress = "آدرس تست",
        finalPayable = finalPayable,
        totalAmount = totalAmount,
        taxAmount = taxAmount,
        discountAmount = discountAmount,
        depositAmount = depositAmount,
        prepaidAmount = prepaidAmount,
        remainingAmount = remainingAmount,
        paymentMethod = paymentMethod,
        paymentStatus = paymentStatus,
        stage = stage,
        driverId = driverId,
        officeSettled = officeSettled,
        updatedAt = updatedAt
    )

    @Test
    fun `collectibleAmount deducts prepaid deposit and never double counts driver debt`() {
        val withRemaining = sampleOrder(
            finalPayable = 1_200_000L,
            depositAmount = 400_000L,
            prepaidAmount = 400_000L,
            remainingAmount = 800_000L,
            paymentStatus = PaymentStatus.DEPOSIT
        )
        assertEquals(800_000L, FinancialSettlementUtils.collectibleAmount(withRemaining))

        val alreadyPaid = sampleOrder(
            finalPayable = 1_200_000L,
            depositAmount = 1_200_000L,
            prepaidAmount = 1_200_000L,
            remainingAmount = 0L,
            paymentStatus = PaymentStatus.PAID
        )
        assertEquals(0L, FinancialSettlementUtils.collectibleAmount(alreadyPaid))
    }

    @Test
    fun `calculateBreakdown separates UNPAID orders instead of dumping them into cash and applies driver overrides`() {
        val ordCashDeposit = sampleOrder(
            id = "o1",
            finalPayable = 1_000_000L,
            prepaidAmount = 300_000L,
            remainingAmount = 700_000L,
            paymentMethod = PaymentMethod.CASH,
            paymentStatus = PaymentStatus.DEPOSIT
        )
        val ordPos = sampleOrder(
            id = "o2",
            finalPayable = 500_000L,
            remainingAmount = 500_000L,
            paymentMethod = PaymentMethod.POS
        )
        val ordUnpaid = sampleOrder(
            id = "o3",
            finalPayable = 450_000L,
            remainingAmount = 450_000L,
            paymentMethod = PaymentMethod.UNPAID
        )

        val breakdownWithoutOverride = FinancialSettlementUtils.calculateBreakdown(listOf(ordCashDeposit, ordPos, ordUnpaid))
        assertEquals(700_000L, breakdownWithoutOverride.totalCash)
        assertEquals(500_000L, breakdownWithoutOverride.totalPos)
        assertEquals(450_000L, breakdownWithoutOverride.unpaidAmount)
        assertEquals(1, breakdownWithoutOverride.unpaidOrdersCount)
        assertEquals(1_200_000L, breakdownWithoutOverride.driverCollectedTotal)

        val breakdownWithOverride = FinancialSettlementUtils.calculateBreakdown(
            orders = listOf(ordCashDeposit, ordPos, ordUnpaid),
            methodOverrides = mapOf("o3" to PaymentMethod.CARD_TO_CARD)
        )
        assertEquals(700_000L, breakdownWithOverride.totalCash)
        assertEquals(500_000L, breakdownWithOverride.totalPos)
        assertEquals(450_000L, breakdownWithOverride.totalCardToCard)
        assertEquals(0L, breakdownWithOverride.unpaidAmount)
        assertEquals(0, breakdownWithOverride.unpaidOrdersCount)
        assertEquals(1_650_000L, breakdownWithOverride.driverCollectedTotal)
    }

    @Test
    fun `matchSettlementOrders rejects empty orderIds and rejects loose digit collisions`() {
        val orders = listOf(
            sampleOrder(id = "ZM-1404-1001", trackingCode = "ZM-1404-1001", driverId = "drv-1"),
            sampleOrder(id = "ZM-1405-1001", trackingCode = "ZM-1405-1001", driverId = "drv-1"),
            sampleOrder(id = "ORD-9999", trackingCode = "ORD-9999", driverId = "drv-1")
        )

        // Empty orderIds MUST return emptyList (no dangerous fallback closing all driver orders)
        val emptySettlement = DriverOfficeSettlement(
            id = "STL-1",
            driverId = "drv-1",
            driverName = "راننده",
            date = "1404/01/01",
            totalCash = 0L,
            totalPos = 0L,
            totalCardToCard = 0L,
            totalOnline = 0L,
            totalAmount = 0L,
            ordersCount = 0,
            returnedOrdersCount = 0,
            orderIds = emptyList(),
            status = SettlementStatus.PENDING_APPROVAL,
            createdAt = "2026-11-17T08:00:00Z"
        )
        assertTrue(FinancialSettlementUtils.matchSettlementOrders(emptySettlement, orders).isEmpty())

        // Digits-only "1001" MUST NOT ambiguously match ZM-1404-1001 or ZM-1405-1001
        val digitOnlySettlement = emptySettlement.copy(orderIds = listOf("1001"))
        assertTrue(FinancialSettlementUtils.matchSettlementOrders(digitOnlySettlement, orders).isEmpty())

        // Exact ID/trackingCode matches accurately
        val exactSettlement = emptySettlement.copy(orderIds = listOf("ZM-1404-1001"))
        val matched = FinancialSettlementUtils.matchSettlementOrders(exactSettlement, orders)
        assertEquals(1, matched.size)
        assertEquals("ZM-1404-1001", matched.first().id)
    }

    @Test
    fun `hasFinancialChanges and hasServerFinancialConflict protect online or driver payments on non-financial edits`() {
        val base = sampleOrder(
            totalAmount = 1_000_000L,
            discountAmount = 50_000L,
            depositAmount = 200_000L,
            prepaidAmount = 200_000L,
            remainingAmount = 840_000L,
            paymentMethod = PaymentMethod.CASH,
            paymentStatus = PaymentStatus.DEPOSIT,
            updatedAt = "2026-11-17T08:00:00.000000+00:00"
        )

        // Address/note only edit keeps financial state untouched
        assertFalse(
            FinancialSettlementUtils.hasFinancialChanges(
                base = base,
                newTotalAmount = 1_000_000L,
                newDiscountAmount = 50_000L,
                newDepositAmount = 200_000L,
                newPaymentMethod = PaymentMethod.CASH
            )
        )

        // Deposit or discount change requires financial update
        assertTrue(
            FinancialSettlementUtils.hasFinancialChanges(
                base = base,
                newTotalAmount = 1_000_000L,
                newDiscountAmount = 50_000L,
                newDepositAmount = 300_000L,
                newPaymentMethod = PaymentMethod.CASH
            )
        )

        // Server paid via ZarinPal while manager had edit dialog open -> conflict detected!
        val serverPaid = base.copy(
            paymentStatus = PaymentStatus.PAID,
            remainingAmount = 0L,
            prepaidAmount = 1_040_000L,
            updatedAt = "2026-11-17T08:05:12.123456+00:00"
        )
        assertTrue(FinancialSettlementUtils.hasServerFinancialConflict(base, serverPaid))
        assertFalse(FinancialSettlementUtils.hasServerFinancialConflict(base, base))
    }

    @Test
    fun `generateSettlementId produces unique prefixed IDs`() {
        val ids = (1..20).map { FinancialSettlementUtils.generateSettlementId() }
        assertTrue(ids.all { it.startsWith("STL-") && it.length >= 16 })
        assertNotEquals(ids[0], ids[1])
        assertEquals(20, ids.toSet().size)
    }

    @Test
    fun `collectibleAmount rounds unrounded server invoice totals down to thousand toman`() {
        val unrounded = sampleOrder(
            finalPayable = 123_456L,
            remainingAmount = 123_456L
        )
        assertEquals(123_000L, FinancialSettlementUtils.collectibleAmount(unrounded))

        val withDeposit = sampleOrder(
            finalPayable = 858_375L,
            depositAmount = 100_000L,
            prepaidAmount = 100_000L,
            remainingAmount = 0L,
            paymentStatus = PaymentStatus.DEPOSIT
        )
        assertEquals(758_000L, FinancialSettlementUtils.collectibleAmount(withDeposit))
    }
}
