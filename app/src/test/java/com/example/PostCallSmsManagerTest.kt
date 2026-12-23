package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.example.call.CachedCustomerRecord
import com.example.call.CallLifecycleState
import com.example.call.CallUiSnapshot
import com.example.call.CallerIdentity
import com.example.call.CustomerCallCache
import com.example.call.PostCallPhoneStateReceiver
import com.example.call.PostCallSmsConfig
import com.example.call.PostCallSmsManager
import com.example.call.PostCallSmsStatus
import com.example.data.WorkshopNameHolder
import com.example.data.model.Customer
import com.example.data.remote.ManagerSupabaseConfig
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PostCallSmsManagerTest {

    private lateinit var context: Context
    private lateinit var application: Application

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        context = application
        CustomerCallCache.clearAll(context)
        PostCallSmsManager.clearStateForTest(context)
        PostCallPhoneStateReceiver.clearPendingState(context)
        WorkshopNameHolder.current = "منشی هوشمند"
        ManagerSupabaseConfig(context).savePanelConfig(
            panelUrl = "https://iran.yaselectrical.ir",
            supabaseUrl = "",
            anonKey = ""
        )
    }

    @After
    fun tearDown() {
        PostCallSmsManager.clearStateForTest(context)
        PostCallPhoneStateReceiver.clearPendingState(context)
        CustomerCallCache.clearAll(context)
    }

    @Test
    fun `answered incoming call from new caller sends SMS with workshop name, polite request, and trailing link`() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.SEND_SMS)
        WorkshopNameHolder.current = "قالیشویی ایران خراسان"

        val sentRecords = mutableListOf<Pair<String, String>>()
        PostCallSmsManager.smsSenderOverride = { _, dest, body ->
            sentRecords.add(dest to body)
        }

        val snap = CallUiSnapshot(
            callId = "call_1",
            phoneNumber = "+989151234567",
            state = CallLifecycleState.DISCONNECTED,
            isIncoming = true,
            wasAnswered = true,
            connectTimeMillis = 990_000L,
            workshopName = "قالیشویی ایران خراسان"
        )

        val result = PostCallSmsManager.handleCallEnded(context, snap, nowMs = 1_000_000L)
        assertNotNull(result)
        assertEquals(PostCallSmsStatus.SENT, result?.status)
        assertEquals(1, sentRecords.size)
        assertEquals("09151234567", sentRecords.first().first)

        val msg = sentRecords.first().second
        assertTrue(msg.contains("قالیشویی ایران خراسان"))
        assertTrue(msg.contains("سفارش"))
        assertTrue(msg.endsWith("https://iran.yaselectrical.ir/order"))
        assertEquals(
            "https://iran.yaselectrical.ir/order",
            PostCallSmsManager.formatOrderLinkFromPanelUrl("https://iran.yaselectrical.ir/order/")
        )
    }

    @Test
    fun `skips unanswered calls, outgoing calls by default, saved contacts, and registered customers`() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.SEND_SMS)
        CustomerCallCache.saveCustomersAndOrders(
            context = context,
            customers = listOf(
                Customer(
                    id = "cust_1",
                    subscriptionCode = "ZM-101",
                    name = "علی رضایی",
                    phone = "09157776655",
                    address = "مشهد"
                )
            ),
            orders = emptyList(),
            workshopName = "قالیشویی ایران خراسان"
        )

        val sentRecords = mutableListOf<Pair<String, String>>()
        PostCallSmsManager.smsSenderOverride = { _, dest, body ->
            sentRecords.add(dest to body)
        }

        // 1. Missed / rejected / unanswered incoming call must NOT send SMS
        val missedResult = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_missed",
                phoneNumber = "09151110001",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = false,
                connectTimeMillis = 0L
            ),
            nowMs = 10_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_NOT_ANSWERED, missedResult?.status)

        // 2. Outgoing call must NOT send SMS by default
        val outgoingResult = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_outgoing_default",
                phoneNumber = "09151110002",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = false,
                wasAnswered = true,
                connectTimeMillis = 15_000L
            ),
            nowMs = 20_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_OUTGOING, outgoingResult?.status)

        // 3. Registered customer in cache must NOT receive SMS
        val customerCachedResult = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_reg_cache",
                phoneNumber = "09157776655",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 25_000L
            ),
            nowMs = 30_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_REGISTERED_CUSTOMER, customerCachedResult?.status)

        // 4. Registered customer attached to snapshot identity must NOT receive SMS
        val customerSnapshotResult = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_reg_snap",
                phoneNumber = "09151110003",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 35_000L,
                callerIdentity = CallerIdentity(
                    rawPhone = "09151110003",
                    normalizedPhone = "09151110003",
                    matchedCustomer = CachedCustomerRecord("c2", "ZM-102", "سارا", "09151110003", "تهران"),
                    isLookupComplete = true
                )
            ),
            nowMs = 40_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_REGISTERED_CUSTOMER, customerSnapshotResult?.status)

        // 5. Saved phone contact must NOT receive SMS
        val contactResult = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_contact",
                phoneNumber = "09151110004",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 45_000L,
                callerIdentity = CallerIdentity(
                    rawPhone = "09151110004",
                    normalizedPhone = "09151110004",
                    contactName = "همکار کارگاه",
                    isLookupComplete = true
                )
            ),
            nowMs = 50_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_CONTACT, contactResult?.status)

        // 6. Telecom contact flag must also block SMS
        val telecomContactResult = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_telecom_contact",
                phoneNumber = "09151110005",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                isDeviceContactFromTelecom = true,
                connectTimeMillis = 55_000L
            ),
            nowMs = 60_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_CONTACT, telecomContactResult?.status)

        assertTrue(sentRecords.isEmpty())
    }

    @Test
    fun `skips landlines, skips fleet drivers, and enforces cooldown`() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.SEND_SMS)
        CustomerCallCache.saveDriverPhones(context, listOf("09159998877"))

        val sentRecords = mutableListOf<Pair<String, String>>()
        PostCallSmsManager.smsSenderOverride = { _, dest, body ->
            sentRecords.add(dest to body)
        }

        // Landline skipped
        val landlineResult = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_landline",
                phoneNumber = "05138887766",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 5_000L
            ),
            nowMs = 10_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_NOT_MOBILE, landlineResult?.status)

        // Driver skipped
        val driverResult = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_driver",
                phoneNumber = "09159998877",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 15_000L
            ),
            nowMs = 20_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_DRIVER, driverResult?.status)

        // First answered call to new customer succeeds
        val firstCustomer = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_cust_1",
                phoneNumber = "09151112233",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 25_000L
            ),
            nowMs = 30_000L
        )
        assertEquals(PostCallSmsStatus.SENT, firstCustomer?.status)

        // Duplicate callId ignored cleanly
        val dupCallId = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_cust_1",
                phoneNumber = "09151112233",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 25_000L
            ),
            nowMs = 40_000L
        )
        assertNull(dupCallId)

        // Redial within cooldown skipped
        val secondCustomer = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_cust_2",
                phoneNumber = "09151112233",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 55_000L
            ),
            nowMs = 60_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_COOLDOWN, secondCustomer?.status)
        assertEquals(1, sentRecords.size)
    }

    @Test
    fun `respects missing SEND_SMS permission and always uses panel-synced workshop name and connected panel link`() {
        Shadows.shadowOf(application).denyPermissions(Manifest.permission.SEND_SMS)
        val noPerm = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_noperm",
                phoneNumber = "09123456789",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 90_000L
            ),
            nowMs = 100_000L
        )
        assertEquals(PostCallSmsStatus.SKIPPED_NO_PERMISSION, noPerm?.status)

        Shadows.shadowOf(application).grantPermissions(Manifest.permission.SEND_SMS)

        // Simulate syncing workshop name from web panel and updating connected panel URL
        CustomerCallCache.saveWorkshopName(context, "قالیشویی زمرد طلایی")
        // Generic placeholder must NOT overwrite cached real workshop name
        CustomerCallCache.saveWorkshopName(context, "کارگاه قالیشویی")
        WorkshopNameHolder.current = "کارگاه قالیشویی"
        ManagerSupabaseConfig(context).savePanelConfig(
            panelUrl = "https://panel.khorasan-carpet.ir/",
            supabaseUrl = "",
            anonKey = ""
        )
        PostCallSmsManager.saveConfig(
            context,
            PostCallSmsConfig(
                enabled = true,
                messageTemplate = "سپاس از تماس شما با {workshop}",
                skipDriverNumbers = true,
                skipDeviceContacts = true,
                skipRegisteredCustomers = true,
                includeOutgoingCalls = false,
                cooldownMinutes = 0
            )
        )

        var capturedBody = ""
        PostCallSmsManager.smsSenderOverride = { _, _, body -> capturedBody = body }

        val sent = PostCallSmsManager.handleCallEnded(
            context,
            CallUiSnapshot(
                callId = "call_custom_ws",
                phoneNumber = "09123456789",
                state = CallLifecycleState.DISCONNECTED,
                isIncoming = true,
                wasAnswered = true,
                connectTimeMillis = 190_000L,
                workshopName = "منشی هوشمند"
            ),
            nowMs = 200_000L
        )
        assertEquals(PostCallSmsStatus.SENT, sent?.status)
        assertTrue(capturedBody.contains("قالیشویی زمرد طلایی"))
        assertTrue(capturedBody.endsWith("https://panel.khorasan-carpet.ir/order"))
        assertFalse(PostCallSmsManager.isEligibleMobileNumber("02188776655"))
    }

    @Test
    fun `phone state receiver sends SMS only for answered incoming new numbers`() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.SEND_SMS)
        WorkshopNameHolder.current = "قالیشویی ایران خراسان"
        CustomerCallCache.saveCustomersAndOrders(
            context = context,
            customers = listOf(
                Customer(id = "c_old", subscriptionCode = "ZM-5", name = "مشتری قدیم", phone = "09158887766", address = "آدرس")
            ),
            orders = emptyList(),
            workshopName = "قالیشویی ایران خراسان"
        )

        val sentRecords = mutableListOf<Pair<String, String>>()
        PostCallSmsManager.smsSenderOverride = { _, dest, body ->
            sentRecords.add(dest to body)
        }

        // Case A: Missed incoming call (RINGING -> IDLE without OFFHOOK) -> NO SMS
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_RINGING, "09150001122", nowMs = 1_000L, runSynchronouslyForTest = true
        )
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_IDLE, null, nowMs = 5_000L, runSynchronouslyForTest = true
        )
        assertTrue(sentRecords.isEmpty())

        // Case B: Outgoing call (OFFHOOK -> IDLE without RINGING) -> NO SMS
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_OFFHOOK, "09150001133", nowMs = 10_000L, runSynchronouslyForTest = true
        )
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_IDLE, null, nowMs = 20_000L, runSynchronouslyForTest = true
        )
        assertTrue(sentRecords.isEmpty())

        // Case C: Answered incoming call from registered customer -> NO SMS
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_RINGING, "09158887766", nowMs = 30_000L, runSynchronouslyForTest = true
        )
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_OFFHOOK, null, nowMs = 32_000L, runSynchronouslyForTest = true
        )
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_IDLE, null, nowMs = 50_000L, runSynchronouslyForTest = true
        )
        assertTrue(sentRecords.isEmpty())

        // Case D: Answered incoming call from NEW mobile caller -> SENDS SMS
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_RINGING, "09159991100", nowMs = 60_000L, runSynchronouslyForTest = true
        )
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_OFFHOOK, null, nowMs = 62_000L, runSynchronouslyForTest = true
        )
        PostCallPhoneStateReceiver.handlePhoneStateChange(
            context, TelephonyManager.EXTRA_STATE_IDLE, null, nowMs = 90_000L, runSynchronouslyForTest = true
        )
        assertEquals(1, sentRecords.size)
        assertEquals("09159991100", sentRecords.first().first)
        assertTrue(sentRecords.first().second.contains("قالیشویی ایران خراسان"))
        assertTrue(sentRecords.first().second.endsWith("https://iran.yaselectrical.ir/order"))
    }
}
