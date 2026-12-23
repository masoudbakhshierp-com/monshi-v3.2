package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.call.CustomerCallCache
import com.example.data.model.Customer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("منشی هوشمند", appName)
    }

    @Test
    fun `phone normalization and customer cache lookup work across formats`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("09123456789", CustomerCallCache.normalizePhone("+98 912-345-6789"))
        assertEquals("09123456789", CustomerCallCache.normalizePhone("00989123456789"))
        assertEquals("09123456789", CustomerCallCache.normalizePhone("۰۹۱۲۳۴۵۶۷۸۹"))
        assertTrue(CustomerCallCache.phonesMatch("+989123456789", "0912 345 6789"))

        val customer = Customer(
            id = "c1",
            subscriptionCode = "ZM-801",
            name = "مریم رضایی",
            phone = "09123456789",
            address = "تهران، بلوار کشاورز",
            ordersCount = 3
        )
        CustomerCallCache.saveCustomersAndOrders(context, listOf(customer), emptyList(), "قالیشویی زمرد")

        val matched = CustomerCallCache.findCustomerByPhone(context, "+989123456789")
        assertNotNull(matched)
        assertEquals("مریم رضایی", matched?.name)
        assertEquals("ZM-801", matched?.subscriptionCode)
    }

    @Test
    fun `theme mode defaults to system and persists overrides`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = com.example.data.remote.ManagerSupabaseConfig(context)
        assertEquals(com.example.data.remote.ManagerSupabaseConfig.AppThemeMode.SYSTEM, config.getThemeMode())

        config.setThemeMode(com.example.data.remote.ManagerSupabaseConfig.AppThemeMode.LIGHT)
        assertEquals(com.example.data.remote.ManagerSupabaseConfig.AppThemeMode.LIGHT, config.getThemeMode())

        config.setThemeMode(com.example.data.remote.ManagerSupabaseConfig.AppThemeMode.DARK)
        assertEquals(com.example.data.remote.ManagerSupabaseConfig.AppThemeMode.DARK, config.getThemeMode())

        config.setThemeMode(com.example.data.remote.ManagerSupabaseConfig.AppThemeMode.SYSTEM)
        assertEquals(com.example.data.remote.ManagerSupabaseConfig.AppThemeMode.SYSTEM, config.getThemeMode())
    }
}
