package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OfflineDataCache
import com.example.data.local.OfflineSnapshot
import com.example.data.local.OfflineSyncItem
import com.example.data.local.OfflineSyncOpType
import com.example.data.local.OfflineSyncQueue
import com.example.data.model.CarpetItem
import com.example.data.model.ChatMessage
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.ServiceTariffItem
import com.example.data.model.SettlementStatus
import com.example.data.model.WashStage
import com.example.data.model.WorkshopSettings
import com.example.data.remote.ManagerSupabaseClient
import com.example.data.remote.ManagerSupabaseConfig
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflineSyncQueueTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        OfflineSyncQueue.clearAll(context)
        OfflineDataCache.clearAll(context)
    }

    @After
    fun tearDown() {
        OfflineSyncQueue.clearAll(context)
        OfflineDataCache.clearAll(context)
    }

    @Test
    fun `enqueue preserves FIFO order and persists across reads`() {
        val first = OfflineSyncItem(
            id = "q-1",
            opType = OfflineSyncOpType.CREATE_ORDER,
            title = "ثبت سفارش اول",
            subtitle = "آفلاین",
            targetOrderId = "local-1",
            trackingCode = "OFF-1",
            payloadJson = """{"id":"local-1"}""",
            createdAtMs = 1000L
        )
        val second = OfflineSyncItem(
            id = "q-2",
            opType = OfflineSyncOpType.SEND_CHAT_MESSAGE,
            title = "ارسال پیام چت",
            subtitle = "به راننده",
            payloadJson = """{"text":"سلام"}""",
            createdAtMs = 2000L
        )

        OfflineSyncQueue.enqueue(context, first)
        val afterSecond = OfflineSyncQueue.enqueue(context, second)

        assertEquals(listOf("q-1", "q-2"), afterSecond.map { it.id })
        val reloaded = OfflineSyncQueue.getAll(context)
        assertEquals(listOf("q-1", "q-2"), reloaded.map { it.id })
        assertEquals(OfflineSyncOpType.CREATE_ORDER, reloaded[0].opType)
        assertEquals(OfflineSyncOpType.SEND_CHAT_MESSAGE, reloaded[1].opType)
    }

    @Test
    fun `deleting an unsynced offline order cancels its pending create and updates`() {
        OfflineSyncQueue.enqueue(
            context,
            OfflineSyncItem(
                id = "q-create",
                opType = OfflineSyncOpType.CREATE_ORDER,
                title = "ثبت سفارش موقت",
                subtitle = "",
                targetOrderId = "local-ord-9",
                trackingCode = "OFF-9",
                payloadJson = "{}"
            )
        )
        OfflineSyncQueue.enqueue(
            context,
            OfflineSyncItem(
                id = "q-update",
                opType = OfflineSyncOpType.UPDATE_ORDER,
                title = "تغییر وضعیت",
                subtitle = "",
                targetOrderId = "local-ord-9",
                trackingCode = "OFF-9",
                payloadJson = "{}"
            )
        )
        OfflineSyncQueue.enqueue(
            context,
            OfflineSyncItem(
                id = "q-chat",
                opType = OfflineSyncOpType.SEND_CHAT_MESSAGE,
                title = "پیام مستقل",
                subtitle = "",
                payloadJson = "{}"
            )
        )

        val remaining = OfflineSyncQueue.enqueue(
            context,
            OfflineSyncItem(
                id = "q-delete",
                opType = OfflineSyncOpType.DELETE_ORDER,
                title = "حذف سفارش موقت",
                subtitle = "",
                targetOrderId = "local-ord-9",
                payloadJson = "{}"
            )
        )

        assertEquals(listOf("q-chat"), remaining.map { it.id })
    }

    @Test
    fun `deleting a synced server order stays queued while offline`() {
        val remaining = OfflineSyncQueue.enqueue(
            context,
            OfflineSyncItem(
                id = "q-del-server",
                opType = OfflineSyncOpType.DELETE_ORDER,
                title = "حذف سفارش سرور",
                subtitle = "",
                targetOrderId = "srv-ord-55",
                payloadJson = """{"order_id":"srv-ord-55"}"""
            )
        )

        assertEquals(listOf("q-del-server"), remaining.map { it.id })
    }

    @Test
    fun `remapPendingOrderReference updates dependent offline mutations after server creation`() {
        OfflineSyncQueue.enqueue(
            context,
            OfflineSyncItem(
                id = "q-create",
                opType = OfflineSyncOpType.CREATE_ORDER,
                title = "ایجاد",
                subtitle = "",
                targetOrderId = "local-temp-1",
                trackingCode = "LOCAL-1",
                payloadJson = "{}"
            )
        )
        OfflineSyncQueue.enqueue(
            context,
            OfflineSyncItem(
                id = "q-patch",
                opType = OfflineSyncOpType.UPDATE_ORDER,
                title = "تغییر وضعیت به شست‌وشو",
                subtitle = "",
                targetOrderId = "local-temp-1",
                trackingCode = "LOCAL-1",
                payloadJson = "{}"
            )
        )

        val remapped = OfflineSyncQueue.remapPendingOrderReference(
            context = context,
            oldOrderId = "local-temp-1",
            newOrderId = "srv-real-900",
            newTrackingCode = "ZM-1405-900"
        )

        assertEquals("local-temp-1", remapped[0].targetOrderId)
        assertEquals("srv-real-900", remapped[1].targetOrderId)
        assertEquals("ZM-1405-900", remapped[1].trackingCode)
    }

    @Test
    fun `markAttemptFailed increments retry count and removeById deletes item`() {
        OfflineSyncQueue.enqueue(
            context,
            OfflineSyncItem(
                id = "q-10",
                opType = OfflineSyncOpType.UPDATE_ORDER,
                title = "تغییر مرحله",
                subtitle = "",
                targetOrderId = "ord-10",
                payloadJson = "{}"
            )
        )

        val afterFail = OfflineSyncQueue.markAttemptFailed(context, "q-10", "timeout")
        assertEquals(1, afterFail.single().retryCount)
        assertEquals("timeout", afterFail.single().lastError)

        val afterRemove = OfflineSyncQueue.removeById(context, "q-10")
        assertTrue(afterRemove.isEmpty())
    }

    @Test
    fun `OfflineDataCache round-trips full workshop snapshot accurately`() {
        val snapshot = OfflineSnapshot(
            workshop = WorkshopSettings(
                id = "main",
                name = "قالیشویی یاس",
                city = "مشهد",
                address = "بلوار وکیل‌آباد",
                phones = listOf("05138889900"),
                lat = 36.32,
                lng = 59.52
            ),
            orders = listOf(
                Order(
                    id = "ord-1",
                    trackingCode = "IR-1405-1001",
                    customerName = "علی رضایی",
                    customerPhone = "09151112233",
                    customerAddress = "مشهد",
                    carpets = listOf(
                        CarpetItem(
                            id = "c1",
                            carpetType = "ابریشم",
                            length = 3.0,
                            width = 2.0,
                            area = 6.0,
                            services = listOf("لکه‌بری"),
                            rackLocation = "B1",
                            unitPricePerMeter = 120000L,
                            totalPrice = 720000L
                        )
                    ),
                    totalArea = 6.0,
                    totalAmount = 720000L,
                    finalPayable = 720000L,
                    paymentMethod = PaymentMethod.POS,
                    paymentStatus = PaymentStatus.PAID,
                    stage = WashStage.WASHING,
                    driverId = "DRV-1",
                    driverName = "سعید",
                    rackCode = "A-01"
                )
            ),
            customers = listOf(
                Customer(
                    id = "cust-1",
                    subscriptionCode = "SUB-1",
                    name = "علی رضایی",
                    phone = "09151112233",
                    address = "مشهد",
                    ordersCount = 1,
                    totalSpent = 720000L
                )
            ),
            drivers = listOf(
                Driver(id = "DRV-1", name = "سعید", phone = "09159998877", isOnline = true)
            ),
            tariffs = listOf(
                ServiceTariffItem(
                    id = "t1",
                    name = "اعلاشویی",
                    category = "washing",
                    categoryLabel = "شست‌وشو",
                    rate = 120000L
                )
            ),
            settlements = listOf(
                DriverOfficeSettlement(
                    id = "stl-1",
                    driverId = "DRV-1",
                    driverName = "سعید",
                    date = "1405/01/15",
                    totalCash = 0L,
                    totalPos = 720000L,
                    totalCardToCard = 0L,
                    totalOnline = 0L,
                    totalAmount = 720000L,
                    ordersCount = 1,
                    returnedOrdersCount = 0,
                    orderIds = listOf("ord-1"),
                    status = SettlementStatus.PENDING_APPROVAL,
                    createdAt = "2026-04-04T10:00:00Z"
                )
            ),
            chatMessages = listOf(
                ChatMessage(
                    id = "msg-1",
                    sender = "dispatch",
                    senderName = "منشی",
                    driverId = "DRV-1",
                    text = "سفارش آماده است",
                    timestampLabel = "10:15"
                )
            ),
            lastSyncedTimeLabel = "10:20",
            lastSyncedEpochMs = 123456789L
        )

        OfflineDataCache.saveSnapshot(context, snapshot)
        val loaded = OfflineDataCache.loadSnapshot(context)

        assertNotNull(loaded)
        assertEquals("قالیشویی یاس", loaded!!.workshop.name)
        assertEquals(1, loaded.orders.size)
        assertEquals(WashStage.WASHING, loaded.orders.first().stage)
        assertEquals("ابریشم", loaded.orders.first().carpets.first().carpetType)
        assertEquals(1, loaded.customers.size)
        assertEquals(1, loaded.drivers.size)
        assertEquals(1, loaded.tariffs.size)
        assertEquals(SettlementStatus.PENDING_APPROVAL, loaded.settlements.first().status)
        assertEquals("سفارش آماده است", loaded.chatMessages.first().text)
        assertEquals("10:20", loaded.lastSyncedTimeLabel)

        OfflineDataCache.clearAll(context)
        assertNull(OfflineDataCache.loadSnapshot(context))
    }

    @Test
    fun `ManagerSupabaseConfig persists offline and reconnect auto-sync flags`() {
        val cfg = ManagerSupabaseConfig(context)
        assertFalse(cfg.isManualOfflineMode())
        assertTrue(cfg.isAutoSyncOnReconnectEnabled())

        cfg.setManualOfflineMode(true)
        cfg.setAutoSyncOnReconnectEnabled(false)

        assertTrue(cfg.isManualOfflineMode())
        assertFalse(cfg.isAutoSyncOnReconnectEnabled())
    }

    @Test
    fun `remote order and customer serialization defaults null coordinates to zero to satisfy NOT NULL columns`() {
        val client = ManagerSupabaseClient(ManagerSupabaseConfig(context))
        val orderWithoutPin = Order(
            id = "ZM-1405-1005",
            trackingCode = "ZM-1405-1005",
            customerName = "مریم محمدی",
            customerPhone = "09121234567",
            customerAddress = "تهران، خیابان آزادی",
            lat = null,
            lng = null
        )
        val orderJson = client.orderToJson(orderWithoutPin)
        assertFalse(orderJson.isNull("lat"))
        assertFalse(orderJson.isNull("lng"))
        assertEquals(0.0, orderJson.getDouble("lat"), 0.0)
        assertEquals(0.0, orderJson.getDouble("lng"), 0.0)

        val roundTrippedOrder = client.rowToOrder(orderJson)
        assertNull(roundTrippedOrder.lat)
        assertNull(roundTrippedOrder.lng)

        val customerWithoutPin = Customer(
            id = "cust_1",
            subscriptionCode = "ZM-801",
            name = "مریم محمدی",
            phone = "09121234567",
            address = "تهران، خیابان آزادی",
            lat = null,
            lng = null
        )
        val custJson = client.customerToRemoteJson(customerWithoutPin)
        assertFalse(custJson.isNull("lat"))
        assertFalse(custJson.isNull("lng"))
        assertEquals(0.0, custJson.getDouble("lat"), 0.0)
        assertEquals(0.0, custJson.getDouble("lng"), 0.0)
    }

    @Test
    fun `OfflineDataCache preserves drivers via dedicated key and derives drivers when snapshot drivers list is empty`() {
        val driver = Driver(
            id = "DRV-77",
            name = "رضا ناصری",
            phone = "09151230099",
            vehiclePlate = "۱۴ الف ۲۲۲",
            vehicleModel = "نیسان"
        )
        OfflineDataCache.saveDrivers(context, listOf(driver))
        val loadedDedicated = OfflineDataCache.loadDrivers(context)
        assertEquals(1, loadedDedicated.size)
        assertEquals("DRV-77", loadedDedicated.first().id)
        assertEquals("رضا ناصری", loadedDedicated.first().name)

        // حتی وقتی اسنپ‌شات سفارش‌های بدون راننده ذخیره شده باشد یا بخش دیگری خطا داشته باشد، راننده از کش اختصاصی برمی‌گردد
        val derived = OfflineDataCache.deriveDriversFromOrdersAndSettlements(
            orders = listOf(
                Order(
                    id = "ord-99",
                    trackingCode = "ZM-99",
                    customerName = "زهرا",
                    customerPhone = "09120001122",
                    customerAddress = "تهران",
                    driverId = "DRV-88",
                    driverName = "مجید کریمی"
                )
            ),
            settlements = listOf(
                DriverOfficeSettlement(
                    id = "stl-88",
                    driverId = "DRV-89",
                    driverName = "جواد حسینی",
                    date = "1405/02/01",
                    totalCash = 0L,
                    totalPos = 0L,
                    totalCardToCard = 0L,
                    totalOnline = 0L,
                    totalAmount = 0L,
                    ordersCount = 0,
                    returnedOrdersCount = 0,
                    orderIds = emptyList(),
                    status = SettlementStatus.PENDING_APPROVAL,
                    createdAt = "2026-12-01T10:00:00Z"
                )
            )
        )
        assertEquals(listOf("DRV-88", "DRV-89"), derived.map { it.id })
    }
}
