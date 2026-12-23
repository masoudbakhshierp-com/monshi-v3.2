package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChatMessage
import com.example.data.model.Driver
import com.example.data.remote.ManagerSupabaseClient
import com.example.data.remote.ManagerSupabaseConfig
import com.example.utils.DriverChatUtils
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DriverChatUtilsTest {

    private val drivers = listOf(
        Driver(
            id = "drv-row-1",
            name = "سعید بخشی",
            phone = "09151112233",
            secondaryId = "user-auth-1"
        ),
        Driver(
            id = "drv-row-2",
            name = "امیر هاشمی",
            phone = "09154445566",
            secondaryId = "user-auth-2"
        )
    )

    @Test
    fun `isGenericDriverSenderName detects all placeholder labels`() {
        assertTrue(DriverChatUtils.isGenericDriverSenderName("سفیر راننده"))
        assertTrue(DriverChatUtils.isGenericDriverSenderName("سفیر / راننده"))
        assertTrue(DriverChatUtils.isGenericDriverSenderName("سفیر کارگاه"))
        assertTrue(DriverChatUtils.isGenericDriverSenderName("راننده"))
        assertTrue(DriverChatUtils.isGenericDriverSenderName("driver"))
        assertTrue(DriverChatUtils.isGenericDriverSenderName("  "))
        assertFalse(DriverChatUtils.isGenericDriverSenderName("سعید بخشی"))
    }

    @Test
    fun `resolveIncomingDriverDisplayName replaces generic senderName using primary id or secondaryId`() {
        val msgById = ChatMessage(
            id = "m1",
            sender = "driver",
            senderName = "سفیر راننده",
            driverId = "drv-row-1",
            text = "رسیدم آدرس مشتری"
        )
        assertEquals("سعید بخشی", DriverChatUtils.resolveIncomingDriverDisplayName(msgById, drivers))

        val msgBySecondaryId = ChatMessage(
            id = "m2",
            sender = "driver",
            senderName = "سفیر / راننده",
            driverId = "user-auth-2",
            text = "بارگیری شد"
        )
        assertEquals("امیر هاشمی", DriverChatUtils.resolveIncomingDriverDisplayName(msgBySecondaryId, drivers))
        assertEquals("امیر هاشمی", DriverChatUtils.resolveChatBubbleHeaderName(msgBySecondaryId, drivers))

        val enriched = DriverChatUtils.enrichMessagesWithDriverNames(listOf(msgById, msgBySecondaryId), drivers)
        assertEquals("سعید بخشی", enriched[0].senderName)
        assertEquals("امیر هاشمی", enriched[1].senderName)
    }

    @Test
    fun `rowToChatMessage falls back to driver_name nested driver object and sender_id`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val client = ManagerSupabaseClient(ManagerSupabaseConfig(context))

        val rowWithNested = JSONObject().apply {
            put("id", "chat-1")
            put("sender", "driver")
            put("sender_name", "سفیر راننده")
            put("sender_id", "user-auth-1")
            put("driver", JSONObject().put("name", "سعید بخشی"))
            put("text", "سلام")
            put("created_at", "2026-12-07T08:30:00Z")
        }

        val parsed = client.rowToChatMessage(rowWithNested)
        assertEquals("user-auth-1", parsed.driverId)
        assertEquals("سعید بخشی", parsed.senderName)
    }
}
