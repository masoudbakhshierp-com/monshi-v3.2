package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Order
import com.example.data.model.WashStage
import com.example.utils.WashingEntryAlertManager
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
class WashingEntryAlertManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WashingEntryAlertManager.resetOnSignOut(context)
        WashingEntryAlertManager.setAlertEnabled(context, true)
    }

    private fun sampleOrder(id: String, stage: WashStage, name: String = "علی رضایی"): Order {
        return Order(
            id = id,
            trackingCode = "ORD-$id",
            customerName = name,
            customerPhone = "09120000001",
            customerAddress = "تهران",
            stage = stage
        )
    }

    @Test
    fun `initial baseline seeds existing washing menu orders then alerts on collected without duplicating on factory_received`() {
        val existingInMenu = sampleOrder("1", WashStage.FACTORY_RECEIVED)
        val existingCollected = sampleOrder("3", WashStage.COLLECTED)
        val pendingPickup = sampleOrder("2", WashStage.PICKUP_ASSIGNED)

        // اولین همگام‌سازی: ثبت مبنا بدون اعلان تکراری برای سفارش‌های قبلی
        val firstEval = WashingEntryAlertManager.evaluateNewlyEnteredOrders(
            context,
            listOf(existingInMenu, existingCollected, pendingPickup)
        )
        assertTrue(firstEval.isEmpty())

        // همگام‌سازی دوم: سفارش ۲ توسط راننده جمع‌آوری شده و وارد منوی شست‌وشو می‌شود (اعلان فوری)
        val enteredMenuAsCollected = pendingPickup.copy(stage = WashStage.COLLECTED)
        val secondEval = WashingEntryAlertManager.evaluateNewlyEnteredOrders(
            context,
            listOf(existingInMenu, existingCollected, enteredMenuAsCollected)
        )
        assertEquals(listOf("2"), secondEval.map { it.id })

        // ثبت ورود به کارگاه (COLLECTED -> FACTORY_RECEIVED) نباید اعلان تکراری بسازد
        val confirmedAtWorkshop = enteredMenuAsCollected.copy(stage = WashStage.FACTORY_RECEIVED)
        val thirdEval = WashingEntryAlertManager.evaluateNewlyEnteredOrders(
            context,
            listOf(existingInMenu, existingCollected, confirmedAtWorkshop)
        )
        assertTrue(thirdEval.isEmpty())

        // پیشرفت به مراحل بعدی داخل شست‌وشو نیز نباید اعلان تکراری بدهد
        val movedToWashing = confirmedAtWorkshop.copy(stage = WashStage.WASHING)
        val fourthEval = WashingEntryAlertManager.evaluateNewlyEnteredOrders(
            context,
            listOf(existingInMenu, existingCollected, movedToWashing)
        )
        assertTrue(fourthEval.isEmpty())
    }

    @Test
    fun `order returned before washing menu and re-entering as collected alerts again`() {
        WashingEntryAlertManager.evaluateNewlyEnteredOrders(
            context,
            listOf(sampleOrder("10", WashStage.REGISTERED))
        )

        val firstEnter = WashingEntryAlertManager.evaluateNewlyEnteredOrders(
            context,
            listOf(sampleOrder("10", WashStage.COLLECTED))
        )
        assertEquals(listOf("10"), firstEnter.map { it.id })

        // برگشت به مرحله قبل از ورود به منوی شست‌وشو
        val returned = WashingEntryAlertManager.evaluateNewlyEnteredOrders(
            context,
            listOf(sampleOrder("10", WashStage.PICKUP_ASSIGNED))
        )
        assertTrue(returned.isEmpty())

        // ورود مجدد به منوی شست‌وشو
        val secondEnter = WashingEntryAlertManager.evaluateNewlyEnteredOrders(
            context,
            listOf(sampleOrder("10", WashStage.COLLECTED))
        )
        assertEquals(listOf("10"), secondEnter.map { it.id })
    }

    @Test
    fun `notifyAndPlaySound posts high-priority notification only when enabled`() {
        val nm = context.getSystemService(NotificationManager::class.java)!!
        val shadowNm = Shadows.shadowOf(nm)

        val newOrder = sampleOrder("55", WashStage.FACTORY_RECEIVED, name = "زهرا محمدی")

        WashingEntryAlertManager.setAlertEnabled(context, false)
        WashingEntryAlertManager.notifyAndPlaySound(context, listOf(newOrder), "قالیشویی زمرد")
        assertFalse(WashingEntryAlertManager.isAlertEnabled(context))
        assertEquals(0, shadowNm.allNotifications.size)

        WashingEntryAlertManager.setAlertEnabled(context, true)
        WashingEntryAlertManager.notifyAndPlaySound(context, listOf(newOrder), "قالیشویی زمرد")
        assertTrue(WashingEntryAlertManager.isAlertEnabled(context))

        val posted = shadowNm.getNotification(WashingEntryAlertManager.NOTIFICATION_ID)
        assertNotNull(posted)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(WashingEntryAlertManager.CHANNEL_ID)?.importance)
    }
}
