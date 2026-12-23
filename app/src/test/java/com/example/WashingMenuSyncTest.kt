package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Order
import com.example.data.model.WashStage
import com.example.data.remote.ManagerSupabaseClient
import com.example.data.remote.ManagerSupabaseConfig
import com.example.ui.screens.activeWashingOrders
import com.example.ui.screens.nextWashStage
import com.example.ui.screens.warehouseOrders
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WashingMenuSyncTest {

    @Test
    fun `WashStage parses panel wire aliases camelCase hyphens and Persian labels`() {
        assertEquals(WashStage.FACTORY_RECEIVED, WashStage.fromWire("factory_received"))
        assertEquals(WashStage.FACTORY_RECEIVED, WashStage.fromWire("factoryReceived"))
        assertEquals(WashStage.FACTORY_RECEIVED, WashStage.fromWire("delivered_to_workshop"))
        assertEquals(WashStage.FACTORY_RECEIVED, WashStage.fromWire("delivered_to_factory"))
        assertEquals(WashStage.FACTORY_RECEIVED, WashStage.fromWire("warehouse"))
        assertEquals(WashStage.FACTORY_RECEIVED, WashStage.fromWire("in-workshop"))
        assertEquals(WashStage.FACTORY_RECEIVED, WashStage.fromWire("ورود به کارگاه"))

        assertEquals(WashStage.COLLECTED, WashStage.fromWire("collected"))
        assertEquals(WashStage.COLLECTED, WashStage.fromWire("picked_up"))

        assertEquals(WashStage.DUSTING, WashStage.fromWire("dust"))
        assertEquals(WashStage.WASHING, WashStage.fromWire("in_washing"))
        assertEquals(WashStage.WASHING, WashStage.fromWire("در حال شست‌وشو"))
        assertEquals(WashStage.WASHING, WashStage.fromWire("سالن شست و شو"))
        assertEquals(WashStage.DEHYDRATING, WashStage.fromWire("dehydration"))
        assertEquals(WashStage.DRYING_ROOM, WashStage.fromWire("dryingRoom"))
        assertEquals(WashStage.DRYING_ROOM, WashStage.fromWire("drying"))
        assertEquals(WashStage.QUALITY_CONTROL, WashStage.fromWire("qualityControl"))
        assertEquals(WashStage.QUALITY_CONTROL, WashStage.fromWire("qc"))
        assertEquals(WashStage.PACKAGING, WashStage.fromWire("packed"))
        assertEquals(WashStage.READY_FOR_DELIVERY, WashStage.fromWire("readyForDelivery"))
        assertEquals(WashStage.READY_FOR_DELIVERY, WashStage.fromWire("ارسال برای تحویل"))

        assertNull(WashStage.fromWireOrNull("unknown_non_stage_value"))
    }

    @Test
    fun `rowToOrder parses alternate stage columns stringified carpets and rack fallbacks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val client = ManagerSupabaseClient(ManagerSupabaseConfig(context))

        val row = JSONObject().apply {
            put("id", "ord-wash-1")
            put("tracking_code", "IR-1405-1201")
            put("customer_name", "سارا حسینی")
            put("customer_phone", "09151234567")
            put("customer_address", "مشهد")
            put("stage", "")
            put("wash_stage", "dryingRoom")
            put("status", "unpaid")
            put("dirty_rack_code", "R-14")
            put(
                "carpets",
                """[{"id":"c1","carpet_type":"دستبافت","length":3,"width":4,"rack_location":"B2"}]"""
            )
            put("total_area", 0.0)
        }

        val order = client.rowToOrder(row)
        assertEquals(WashStage.DRYING_ROOM, order.stage)
        assertEquals("R-14", order.rackCode)
        assertEquals(1, order.carpets.size)
        assertEquals("دستبافت", order.carpets.first().carpetType)
        assertEquals("B2", order.carpets.first().rackLocation)
        assertEquals(12.0, order.carpets.first().area, 0.01)
        assertEquals(12.0, order.totalArea, 0.01)
    }

    @Test
    fun `warehouse and washing filters keep collected and factory_received orders synchronized`() {
        val oReg = Order(id = "1", trackingCode = "T1", customerName = "الف", customerPhone = "09120000001", customerAddress = "تهران", stage = WashStage.REGISTERED)
        val oCollected = oReg.copy(id = "2", trackingCode = "T2", stage = WashStage.COLLECTED)
        val oFactory = oReg.copy(id = "3", trackingCode = "T3", stage = WashStage.FACTORY_RECEIVED)
        val oWashing = oReg.copy(id = "4", trackingCode = "T4", stage = WashStage.WASHING)
        val oReady = oReg.copy(id = "5", trackingCode = "T5", stage = WashStage.READY_FOR_DELIVERY)

        val warehouse = warehouseOrders(listOf(oReg, oCollected, oFactory, oWashing, oReady))
        assertEquals(listOf("3", "2"), warehouse.map { it.id })

        val washing = activeWashingOrders(listOf(oReg, oCollected, oFactory, oWashing, oReady))
        assertEquals(listOf("4"), washing.map { it.id })

        assertEquals(listOf(WashStage.WASHING, WashStage.READY_FOR_DELIVERY), com.example.ui.screens.washPipeline)
        assertEquals(WashStage.WASHING, nextWashStage(WashStage.COLLECTED))
        assertEquals(WashStage.WASHING, nextWashStage(WashStage.FACTORY_RECEIVED))
        assertEquals(WashStage.READY_FOR_DELIVERY, nextWashStage(WashStage.WASHING))
        assertEquals(WashStage.READY_FOR_DELIVERY, nextWashStage(WashStage.DUSTING))
        assertEquals(WashStage.READY_FOR_DELIVERY, nextWashStage(WashStage.PACKAGING))
        assertNull(nextWashStage(WashStage.READY_FOR_DELIVERY))
    }

    @Test
    fun `workshopCarpetsCount sums carpets only for orders currently in washing menu`() {
        val carpet = com.example.data.model.CarpetItem(id = "c1", carpetType = "ماشینی", length = 3.0, width = 2.0, area = 6.0)
        val base = Order(id = "0", trackingCode = "T0", customerName = "الف", customerPhone = "09120000001", customerAddress = "تهران")

        val orders = listOf(
            base.copy(id = "1", stage = WashStage.REGISTERED, carpets = listOf(carpet, carpet)),
            base.copy(id = "2", stage = WashStage.COLLECTED, carpets = listOf(carpet, carpet)),
            base.copy(id = "3", stage = WashStage.FACTORY_RECEIVED, carpets = listOf(carpet)),
            base.copy(id = "4", stage = WashStage.WASHING, carpets = listOf(carpet, carpet, carpet)),
            base.copy(id = "5", stage = WashStage.READY_FOR_DELIVERY, carpets = listOf(carpet, carpet, carpet, carpet))
        )

        assertEquals(6, com.example.ui.screens.workshopCarpetsCount(orders))
    }

    @Test
    fun `matchesScannedQrToCarpet matches exact tagCode, Farsi digits, URL payloads, and prevents substring collisions`() {
        val carpet1 = com.example.data.model.CarpetItem(id = "c1", carpetType = "ماشینی", length = 3.0, width = 2.0, area = 6.0, tagCode = "ST-1001-01")
        val carpet10 = com.example.data.model.CarpetItem(id = "c10", carpetType = "دستبافت", length = 3.0, width = 4.0, area = 12.0, barcodeTag = "ST-1001-10")
        val carpetImplicit = com.example.data.model.CarpetItem(id = "c2", carpetType = "موکت", length = 2.0, width = 2.0, area = 4.0)
        val order = Order(
            id = "ord-1",
            trackingCode = "IR-1405-1001",
            orderSequence = 1001,
            customerName = "قاسمی",
            customerPhone = "09100405129",
            customerAddress = "مشهد",
            stage = WashStage.FACTORY_RECEIVED,
            carpets = listOf(carpet1, carpetImplicit, carpet10)
        )

        org.junit.Assert.assertTrue(
            com.example.ui.components.matchesScannedQrToCarpet("st-1001-01", order, carpet1, 0)
        )
        org.junit.Assert.assertTrue(
            com.example.ui.components.matchesScannedQrToCarpet("https://iran.yaselectrical.ir/tag/ST-1001-01", order, carpet1, 0)
        )
        org.junit.Assert.assertTrue(
            com.example.ui.components.matchesScannedQrToCarpet("ST-۱۰۰۱-۰۲", order, carpetImplicit, 1)
        )
        org.junit.Assert.assertTrue(
            com.example.ui.components.matchesScannedQrToCarpet("""{"tag":"ST-1001-10"}""", order, carpet10, 2)
        )
        org.junit.Assert.assertFalse(
            com.example.ui.components.matchesScannedQrToCarpet("ST-1001-10", order, carpet1, 0)
        )
        org.junit.Assert.assertFalse(
            com.example.ui.components.matchesScannedQrToCarpet("ST-1001-1", order, carpet10, 2)
        )
    }

    @Test
    fun `findCarpetMatchAcrossWarehouse finds only warehouse orders and returns matching carpet index`() {
        val c1 = com.example.data.model.CarpetItem(id = "c1", carpetType = "ماشینی", length = 3.0, width = 4.0, area = 12.0, tagCode = "ST-1004-01")
        val c2 = com.example.data.model.CarpetItem(id = "c2", carpetType = "دستبافت", length = 3.0, width = 4.0, area = 12.0, tagCode = "ST-1004-02")
        val cOther = com.example.data.model.CarpetItem(id = "c3", carpetType = "موکت", length = 2.0, width = 3.0, area = 6.0, tagCode = "ST-1005-01")

        val warehouseOrder = Order(
            id = "w1",
            trackingCode = "IR-1405-1004",
            customerName = "قاسمی",
            customerPhone = "09100405129",
            customerAddress = "مشهد",
            stage = WashStage.FACTORY_RECEIVED,
            carpets = listOf(c1, c2)
        )
        val washingOrder = Order(
            id = "w2",
            trackingCode = "IR-1405-1005",
            customerName = "رضایی",
            customerPhone = "09150000000",
            customerAddress = "مشهد",
            stage = WashStage.WASHING,
            carpets = listOf(cOther)
        )

        val match = com.example.ui.components.findCarpetMatchAcrossWarehouse("ST-1004-02", listOf(washingOrder, warehouseOrder))
        assertEquals("w1", match?.first?.id)
        assertEquals(1, match?.second)

        assertNull(com.example.ui.components.findCarpetMatchAcrossWarehouse("ST-1005-01", listOf(washingOrder, warehouseOrder)))
    }

    @Test
    fun `buildStageTransitionPatch clears pickup driver when moving to distribution without explicit dispatch`() {
        val pickupOrder = Order(
            id = "ord-dist-1",
            trackingCode = "IR-1405-2010",
            customerName = "مشتری تستی",
            customerPhone = "09151112233",
            customerAddress = "مشهد",
            stage = WashStage.WASHING,
            driverId = "drv-pickup-1",
            driverName = "سعید بخشی"
        )

        val (readyPatch, readyOrder) = com.example.ui.viewmodel.ManagerViewModel.buildStageTransitionPatch(
            order = pickupOrder,
            newStage = WashStage.READY_FOR_DELIVERY,
            nowIso = "2026-12-07T10:00:00Z"
        )
        assertEquals(WashStage.READY_FOR_DELIVERY, readyOrder.stage)
        assertNull(readyOrder.driverId)
        assertNull(readyOrder.driverName)
        assertEquals(WashStage.READY_FOR_DELIVERY.wireValue, readyPatch.getString("stage"))
        org.junit.Assert.assertTrue(readyPatch.isNull("driver_id"))
        org.junit.Assert.assertTrue(readyPatch.isNull("driver_name"))

        val (returnedPatch, returnedOrder) = com.example.ui.viewmodel.ManagerViewModel.buildStageTransitionPatch(
            order = pickupOrder,
            newStage = WashStage.RETURNED_TO_CLEAN_WAREHOUSE,
            nowIso = "2026-12-07T10:05:00Z"
        )
        assertNull(returnedOrder.driverId)
        assertNull(returnedOrder.driverName)
        org.junit.Assert.assertTrue(returnedPatch.isNull("driver_id"))
        org.junit.Assert.assertTrue(returnedPatch.isNull("driver_name"))

        // Moving inside washing retains pickup driver traceability until moved to distribution
        val (washingPatch, washingOrder) = com.example.ui.viewmodel.ManagerViewModel.buildStageTransitionPatch(
            order = pickupOrder.copy(stage = WashStage.COLLECTED),
            newStage = WashStage.WASHING,
            nowIso = "2026-12-07T09:00:00Z"
        )
        assertEquals("drv-pickup-1", washingOrder.driverId)
        assertEquals("سعید بخشی", washingOrder.driverName)
        org.junit.Assert.assertFalse(washingPatch.has("driver_id"))
    }
}
