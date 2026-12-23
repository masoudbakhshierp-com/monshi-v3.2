package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.call.CallerMatchKind
import com.example.call.CustomerCallCache
import com.example.call.IncomingCallerOverlayManager
import com.example.data.local.OfflineDataCache
import com.example.data.local.OfflineSnapshot
import com.example.data.model.CarpetItem
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.Order
import com.example.data.model.WashStage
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
class IncomingCallerOverlayManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CustomerCallCache.clearAll(context)
        IncomingCallerOverlayManager.setOverlayEnabled(context, true)
        IncomingCallerOverlayManager.setShowForUnknownCallersEnabled(context, true)
    }

    @Test
    fun `resolveCallerPayload identifies registered customer without device contacts and enriches latest order`() {
        val customer = Customer(
            id = "cust-1",
            subscriptionCode = "IR-801",
            name = "مریم محمدی",
            phone = "09151234567",
            address = "مشهد، بلوار معلم ۱۴",
            lat = 36.31,
            lng = 59.54,
            ordersCount = 2
        )
        val order = Order(
            id = "ord-1",
            trackingCode = "IR-1405-1009",
            subscriptionCode = "IR-801",
            customerName = "مریم محمدی",
            customerPhone = "09151234567",
            customerAddress = "مشهد، بلوار معلم ۱۴",
            stage = WashStage.WASHING,
            carpets = listOf(CarpetItem(id = "c1", carpetType = "فرش ماشینی", length = 3.0, width = 4.0, area = 12.0)),
            createdAt = "2026-11-26T10:00:00Z"
        )
        CustomerCallCache.saveCustomersAndOrders(context, listOf(customer), listOf(order), "قالیشویی زمرد")
        OfflineDataCache.saveSnapshot(
            context,
            OfflineSnapshot(customers = listOf(customer), orders = listOf(order))
        )

        val payload = IncomingCallerOverlayManager.resolveCallerPayload(context, "+989151234567")
        assertNotNull(payload)
        assertEquals(CallerMatchKind.REGISTERED_CUSTOMER, payload!!.matchKind)
        assertEquals("مریم محمدی", payload.displayName)
        assertEquals("09151234567", payload.phone)
        assertEquals("IR-801", payload.subscriptionCode)
        assertEquals("مشهد، بلوار معلم ۱۴", payload.address)
        assertEquals(2, payload.ordersCount)
        assertTrue(payload.latestOrderSummary.contains("IR-1405-1009"))
    }

    @Test
    fun `resolveCallerPayload identifies workshop driver and unknown caller accurately`() {
        val driver = Driver(id = "drv-1", name = "سعید بخشی", phone = "09159998877", vehiclePlate = "۱۲ ج ۳۴۵")
        CustomerCallCache.saveDriverPhones(context, listOf(driver.phone))
        OfflineDataCache.saveSnapshot(context, OfflineSnapshot(drivers = listOf(driver)))

        val driverPayload = IncomingCallerOverlayManager.resolveCallerPayload(context, "09159998877")
        assertNotNull(driverPayload)
        assertEquals(CallerMatchKind.WORKSHOP_DRIVER, driverPayload!!.matchKind)
        assertEquals("سعید بخشی", driverPayload.displayName)
        assertTrue(driverPayload.driverPlateOrNote.contains("۱۲ ج ۳۴۵"))

        val unknownPayload = IncomingCallerOverlayManager.resolveCallerPayload(context, "09351112233")
        assertNotNull(unknownPayload)
        assertEquals(CallerMatchKind.NEW_CALLER, unknownPayload!!.matchKind)
        assertEquals("مشتری جدید", unknownPayload.displayName)
    }

    @Test
    fun `settings toggles and prefill intent extraction persist and parse cleanly`() {
        assertTrue(IncomingCallerOverlayManager.isOverlayEnabled(context))
        IncomingCallerOverlayManager.setOverlayEnabled(context, false)
        assertFalse(IncomingCallerOverlayManager.isOverlayEnabled(context))

        assertTrue(IncomingCallerOverlayManager.isShowForUnknownCallersEnabled(context))
        IncomingCallerOverlayManager.setShowForUnknownCallersEnabled(context, false)
        assertFalse(IncomingCallerOverlayManager.isShowForUnknownCallersEnabled(context))

        val intent = Intent(IncomingCallerOverlayManager.ACTION_NEW_ORDER_FOR_CALLER).apply {
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_PHONE, "09123456789")
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_NAME, "حسین کریمی")
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_ADDRESS, "تهران، سعادت‌آباد")
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_SUBSCRIPTION, "IR-902")
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_LAT, 35.78)
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_LNG, 51.37)
        }
        val prefill = IncomingCallerOverlayManager.extractOrderPrefill(intent)
        assertNotNull(prefill)
        assertEquals("09123456789", prefill!!.phone)
        assertEquals("حسین کریمی", prefill.name)
        assertEquals("IR-902", prefill.subscriptionCode)
        assertEquals(35.78, prefill.lat ?: 0.0, 0.001)

        assertNull(IncomingCallerOverlayManager.extractOrderPrefill(Intent("OTHER_ACTION")))

        val ordersIntent = Intent(IncomingCallerOverlayManager.ACTION_VIEW_CUSTOMER_ORDERS).apply {
            putExtra(IncomingCallerOverlayManager.EXTRA_CALLER_PHONE, "09123456789")
        }
        assertEquals("09123456789", IncomingCallerOverlayManager.extractCustomerOrdersSearchPhone(ordersIntent))
        assertNull(IncomingCallerOverlayManager.extractCustomerOrdersSearchPhone(Intent(IncomingCallerOverlayManager.ACTION_NEW_ORDER_FOR_CALLER)))

        IncomingCallerOverlayManager.saveOverlayPosition(context, 42, 180)
        assertEquals(42 to 180, IncomingCallerOverlayManager.getSavedOverlayPosition(context))
    }

    @Test
    fun `resolveCallerPayload reads financial remaining amount, notes, and full driver details from light CustomerCallCache`() {
        OfflineDataCache.clearAll(context)
        val customer = Customer(
            id = "cust-light",
            subscriptionCode = "ZM-550",
            name = "سارا احمدی",
            phone = "09153334455",
            address = "مشهد، بلوار پیروزی",
            notes = "زنگ طبقه دوم کار نمی‌کند",
            ordersCount = 2
        )
        val unpaidOrder = Order(
            id = "ord-u1",
            trackingCode = "ZM-1405-55",
            customerName = "سارا احمدی",
            customerPhone = "09153334455",
            customerAddress = "مشهد، بلوار پیروزی",
            stage = WashStage.READY_FOR_DELIVERY,
            remainingAmount = 320_000L,
            officeSettled = false,
            createdAt = "2026-12-01T12:00:00Z"
        )
        CustomerCallCache.saveCustomersAndOrders(context, listOf(customer), listOf(unpaidOrder), "قالیشویی زمرد")

        val resolved = IncomingCallerOverlayManager.resolveCallerPayload(context, "09153334455")
        assertNotNull(resolved)
        assertEquals("سارا احمدی", resolved!!.displayName)
        assertEquals("ZM-1405-55", resolved.latestOrderTrackingCode)
        assertEquals(320_000L, resolved.latestOrderRemainingAmount)
        assertEquals(320_000L, resolved.totalUnsettledAmount)
        assertEquals("زنگ طبقه دوم کار نمی‌کند", resolved.customerNotes)

        val driver = Driver(
            id = "drv-light",
            name = "امیر هاشمی",
            phone = "09157776655",
            vehicleModel = "پراید وانت",
            vehiclePlate = "۲۲ د ۵۶۷"
        )
        CustomerCallCache.saveDrivers(context, listOf(driver))
        val drvPayload = IncomingCallerOverlayManager.resolveCallerPayload(context, "09157776655")
        assertNotNull(drvPayload)
        assertEquals(CallerMatchKind.WORKSHOP_DRIVER, drvPayload!!.matchKind)
        assertEquals("امیر هاشمی", drvPayload.displayName)
        assertTrue(drvPayload.driverPlateOrNote.contains("پراید وانت"))
        assertTrue(drvPayload.driverPlateOrNote.contains("۲۲ د ۵۶۷"))
    }

    @Test
    fun `evaluateIncomingCallOverlay shows only for app customers and new calls while suppressing device contacts and drivers`() {
        val customer = Customer(
            id = "cust-ov-1",
            subscriptionCode = "ZM-900",
            name = "مهدی کریمی",
            phone = "09151230001",
            address = "مشهد، بلوار سجاد",
            ordersCount = 1
        )
        val driver = Driver(
            id = "drv-ov-1",
            name = "رضا حسینی",
            phone = "09159990002"
        )

        // Registered app customer, NOT in device phone contacts -> SHOULD SHOW
        val appCustomerDecision = IncomingCallerOverlayManager.evaluateIncomingCallOverlay(
            context = context,
            rawPhone = "09151230001",
            customersOverride = listOf(customer),
            ordersOverride = emptyList(),
            driversOverride = listOf(driver),
            isDeviceContactOverride = false
        )
        assertTrue(appCustomerDecision.shouldShow)
        assertEquals(CallerMatchKind.REGISTERED_CUSTOMER, appCustomerDecision.payload?.matchKind)
        assertEquals("مهدی کریمی", appCustomerDecision.payload?.displayName)

        // Saved in phone's own contacts (even if also in app or unknown) -> MUST SUPPRESS
        val savedContactDecision = IncomingCallerOverlayManager.evaluateIncomingCallOverlay(
            context = context,
            rawPhone = "09151230001",
            customersOverride = listOf(customer),
            ordersOverride = emptyList(),
            driversOverride = listOf(driver),
            isDeviceContactOverride = true
        )
        assertFalse(savedContactDecision.shouldShow)
        assertEquals("device_contact", savedContactDecision.suppressedReason)

        // New unknown caller when unknown callers enabled -> SHOULD SHOW
        IncomingCallerOverlayManager.setShowForUnknownCallersEnabled(context, true)
        val newCallerDecision = IncomingCallerOverlayManager.evaluateIncomingCallOverlay(
            context = context,
            rawPhone = "09357778899",
            customersOverride = listOf(customer),
            ordersOverride = emptyList(),
            driversOverride = listOf(driver),
            isDeviceContactOverride = false
        )
        assertTrue(newCallerDecision.shouldShow)
        assertEquals(CallerMatchKind.NEW_CALLER, newCallerDecision.payload?.matchKind)

        // New caller when unknown toggle is OFF -> SUPPRESS
        IncomingCallerOverlayManager.setShowForUnknownCallersEnabled(context, false)
        val unknownOffDecision = IncomingCallerOverlayManager.evaluateIncomingCallOverlay(
            context = context,
            rawPhone = "09357778899",
            customersOverride = listOf(customer),
            ordersOverride = emptyList(),
            driversOverride = listOf(driver),
            isDeviceContactOverride = false
        )
        assertFalse(unknownOffDecision.shouldShow)
        assertEquals("unknown_disabled", unknownOffDecision.suppressedReason)

        // Workshop driver -> SUPPRESS
        IncomingCallerOverlayManager.setShowForUnknownCallersEnabled(context, true)
        val driverDecision = IncomingCallerOverlayManager.evaluateIncomingCallOverlay(
            context = context,
            rawPhone = "09159990002",
            customersOverride = listOf(customer),
            ordersOverride = emptyList(),
            driversOverride = listOf(driver),
            isDeviceContactOverride = false
        )
        assertFalse(driverDecision.shouldShow)
        assertEquals("workshop_driver", driverDecision.suppressedReason)
    }

    @Test
    fun `CallerLookupHelper isPhoneInDeviceContacts detects saved contacts via ContentResolver including +98 and blank names`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_CONTACTS)

        val uri = android.net.Uri.withAppendedPath(
            android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            android.net.Uri.encode("+989120001122")
        )
        fun createContactCursor() = org.robolectric.fakes.RoboCursor().apply {
            setColumnNames(
                listOf(
                    android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME,
                    android.provider.ContactsContract.PhoneLookup.PHOTO_URI
                )
            )
            setResults(arrayOf(arrayOf<Any?>("", null)))
        }
        val shadowResolver = org.robolectric.Shadows.shadowOf(app.contentResolver)
        shadowResolver.setCursor(uri, createContactCursor())

        assertTrue(com.example.call.CallerLookupHelper.isPhoneInDeviceContacts(app, "09120001122"))

        shadowResolver.setCursor(uri, createContactCursor())
        val decision = IncomingCallerOverlayManager.evaluateIncomingCallOverlay(
            context = app,
            rawPhone = "09120001122",
            customersOverride = emptyList(),
            ordersOverride = emptyList(),
            driversOverride = emptyList()
        )
        assertFalse(decision.shouldShow)
        assertEquals("device_contact", decision.suppressedReason)
    }
}
