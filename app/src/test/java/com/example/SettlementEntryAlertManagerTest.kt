package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.Order
import com.example.data.model.SettlementStatus
import com.example.data.model.WashStage
import com.example.utils.SettlementAlertEvaluation
import com.example.utils.SettlementEntryAlertManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettlementEntryAlertManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SettlementEntryAlertManager.resetOnSignOut(context)
        SettlementEntryAlertManager.setAlertEnabled(context, true)
    }

    private fun sampleOrder(
        id: String,
        stage: WashStage,
        officeSettled: Boolean = false,
        name: String = "علی رضایی"
    ): Order {
        return Order(
            id = id,
            trackingCode = "ORD-$id",
            customerName = name,
            customerPhone = "09120000001",
            customerAddress = "تهران",
            finalPayable = 1_200_000L,
            stage = stage,
            officeSettled = officeSettled
        )
    }

    private fun sampleSettlement(
        id: String,
        status: SettlementStatus = SettlementStatus.PENDING_APPROVAL,
        orderIds: List<String> = emptyList(),
        driverName: String = "محمد کریمی"
    ): DriverOfficeSettlement {
        return DriverOfficeSettlement(
            id = id,
            driverId = "drv-1",
            driverName = driverName,
            date = "1405/08/27",
            totalCash = 1_200_000L,
            totalPos = 0L,
            totalCardToCard = 0L,
            totalOnline = 0L,
            totalAmount = 1_200_000L,
            ordersCount = orderIds.size.coerceAtLeast(1),
            returnedOrdersCount = 0,
            orderIds = orderIds,
            status = status,
            createdAt = "2026-11-18T10:00:00Z"
        )
    }

    @Test
    fun `baseline seeds existing items then alerts on new pending settlement or newly delivered unsettled order`() {
        val oldSettlement = sampleSettlement("STL-1", SettlementStatus.PENDING_APPROVAL)
        val approvedSettlement = sampleSettlement("STL-0", SettlementStatus.APPROVED)
        val oldDelivered = sampleOrder("1", WashStage.DELIVERED, officeSettled = false)
        val outForDelivery = sampleOrder("2", WashStage.OUT_FOR_DELIVERY, officeSettled = false)

        val baseline = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = listOf(oldSettlement, approvedSettlement),
            orders = listOf(oldDelivered, outForDelivery)
        )
        assertTrue(baseline.isEmpty)

        // همگام‌سازی دوم: سفارش ۲ تحویل مشتری شده و وارد «منتظر تسویه» در منوی تسویه می‌شود
        val deliveredNow = outForDelivery.copy(stage = WashStage.DELIVERED)
        val onOrderDelivered = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = listOf(oldSettlement, approvedSettlement),
            orders = listOf(oldDelivered, deliveredNow)
        )
        assertTrue(onOrderDelivered.newPendingSettlements.isEmpty())
        assertEquals(listOf("2"), onOrderDelivered.newUnsettledOrders.map { it.id })

        // همگام‌سازی سوم: درخواست تسویه جدید از راننده ثبت می‌شود
        val newSettlement = sampleSettlement("STL-2", SettlementStatus.PENDING_APPROVAL, orderIds = listOf("2"))
        val onSettlementCreated = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = listOf(oldSettlement, approvedSettlement, newSettlement),
            orders = listOf(oldDelivered, deliveredNow)
        )
        assertEquals(listOf("STL-2"), onSettlementCreated.newPendingSettlements.map { it.id })
        assertTrue(onSettlementCreated.newUnsettledOrders.isEmpty())

        // تایید و بایگانی کردن نباید اعلان جدید بسازد
        val approvedNow = newSettlement.copy(status = SettlementStatus.APPROVED)
        val settledOrder = deliveredNow.copy(stage = WashStage.OFFICE_SETTLED, officeSettled = true)
        val afterApprove = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = listOf(oldSettlement, approvedSettlement, approvedNow),
            orders = listOf(oldDelivered, settledOrder)
        )
        assertTrue(afterApprove.isEmpty)
    }

    @Test
    fun `simultaneous pending settlement and covered delivered order deduplicates into single settlement alert`() {
        SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = emptyList(),
            orders = listOf(sampleOrder("10", WashStage.OUT_FOR_DELIVERY))
        )

        val eval = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = listOf(sampleSettlement("STL-10", SettlementStatus.PENDING_APPROVAL, orderIds = listOf("10"))),
            orders = listOf(sampleOrder("10", WashStage.DELIVERED, officeSettled = false))
        )
        assertEquals(1, eval.totalCount)
        assertEquals(listOf("STL-10"), eval.newPendingSettlements.map { it.id })
        assertTrue(eval.newUnsettledOrders.isEmpty())
    }

    @Test
    fun `order reverted before delivery and delivered again alerts again`() {
        SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = emptyList(),
            orders = listOf(sampleOrder("20", WashStage.OUT_FOR_DELIVERY))
        )

        val firstEnter = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = null,
            orders = listOf(sampleOrder("20", WashStage.DELIVERED, officeSettled = false))
        )
        assertEquals(listOf("20"), firstEnter.newUnsettledOrders.map { it.id })

        val reverted = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = null,
            orders = listOf(sampleOrder("20", WashStage.OUT_FOR_DELIVERY))
        )
        assertTrue(reverted.isEmpty)

        val secondEnter = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = null,
            orders = listOf(sampleOrder("20", WashStage.DELIVERED, officeSettled = false))
        )
        assertEquals(listOf("20"), secondEnter.newUnsettledOrders.map { it.id })
    }

    @Test
    fun `notifyAndPlaySound posts high-priority notification only when enabled`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = Shadows.shadowOf(nm)

        val eval = SettlementAlertEvaluation(
            newPendingSettlements = listOf(sampleSettlement("STL-99", orderIds = listOf("1", "2")))
        )

        SettlementEntryAlertManager.setAlertEnabled(context, false)
        SettlementEntryAlertManager.notifyAndPlaySound(context, eval, "قالیشویی زمرد")
        assertFalse(SettlementEntryAlertManager.isAlertEnabled(context))
        assertEquals(0, shadowNm.allNotifications.size)

        SettlementEntryAlertManager.setAlertEnabled(context, true)
        SettlementEntryAlertManager.notifyAndPlaySound(context, eval, "قالیشویی زمرد")
        assertTrue(SettlementEntryAlertManager.isAlertEnabled(context))

        val posted = shadowNm.getNotification(SettlementEntryAlertManager.NOTIFICATION_ID)
        assertNotNull(posted)
        assertEquals(
            NotificationManager.IMPORTANCE_HIGH,
            nm.getNotificationChannel(SettlementEntryAlertManager.CHANNEL_ID)?.importance
        )
    }

    @Test
    fun `referred settlement is persisted, excluded from future alerts, and cleared on sign out`() {
        val existing = sampleSettlement("STL-100", SettlementStatus.PENDING_APPROVAL)
        SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = listOf(existing),
            orders = emptyList()
        )

        val updated = SettlementEntryAlertManager.markSettlementReferredToManager(context, "STL-200")
        assertTrue("STL-200" in updated)
        assertEquals(setOf("STL-200"), SettlementEntryAlertManager.getReferredSettlementIds(context))

        val evalAfterRefer = SettlementEntryAlertManager.evaluateNewlyEnteredItems(
            context = context,
            settlements = listOf(
                existing,
                sampleSettlement("STL-200", SettlementStatus.PENDING_APPROVAL)
            ),
            orders = emptyList()
        )
        assertTrue(evalAfterRefer.isEmpty)

        SettlementEntryAlertManager.resetOnSignOut(context)
        assertTrue(SettlementEntryAlertManager.getReferredSettlementIds(context).isEmpty())
    }
}
