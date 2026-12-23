package com.example

import com.example.ai.PersianVoiceOrderMapper
import com.example.ai.VoiceCarpetExtraction
import com.example.ai.VoiceOrderExtraction
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.PaymentMethod
import com.example.data.model.ServiceTariffItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PersianVoiceOrderMapperTest {

    private val sampleTariffs = listOf(
        ServiceTariffItem(id = "t1", name = "ماشینی 1200 شانه", category = "carpet_wash", categoryLabel = "شستشو", rate = 60000L, unit = "مترمربع", isActive = true),
        ServiceTariffItem(id = "t2", name = "دستبافت کاشان", category = "carpet_wash", categoryLabel = "دستبافت", rate = 135000L, unit = "مترمربع", isActive = true),
        ServiceTariffItem(id = "t3", name = "شستشوی عادی", category = "extra_service", categoryLabel = "خدمات", rate = 0L, isActive = true),
        ServiceTariffItem(id = "t4", name = "اعلاشویی و نانو", category = "extra_service", categoryLabel = "خدمات", rate = 15000L, isActive = true),
        ServiceTariffItem(id = "t5", name = "لکه‌بری تخصصی", category = "extra_service", categoryLabel = "خدمات", rate = 25000L, isActive = true)
    )

    private val sampleCustomers = listOf(
        Customer(
            id = "c1",
            subscriptionCode = "1042",
            name = "مریم کریمی",
            phone = "09123456789",
            address = "تهران، ستارخان، کوچه بهار، پلاک ۱۲",
            lat = 35.721,
            lng = 51.365
        )
    )

    private val sampleDrivers = listOf(
        Driver(id = "d1", name = "علی رضایی", phone = "09151112233"),
        Driver(id = "d2", name = "حسین احمدی", phone = "09154445566")
    )

    @Test
    fun `parseVoiceOrderResponseJson parses multi-carpet structured payload accurately`() {
        val rawJson = """
            {
              "transcript": "سفارش خانم کریمی ۰۹۱۲۳۴۵۶۷۸۹ دوتا ۱۲ متری ۱۲۰۰ شانه اعلاشویی و یه ۹ متری کاشان با لکه چای بیعانه پونصد هزار کارتخوان سفیر رضایی",
              "customerName": "خانم کریمی",
              "customerPhone": "۰۹۱۲۳۴۵۶۷۸۹",
              "customerAddress": "",
              "subscriptionCode": "",
              "carpets": [
                {
                  "carpetTypeHint": "ماشینی ۱۲۰۰ شانه",
                  "lengthMeters": 4,
                  "widthMeters": 3,
                  "areaSqm": 12,
                  "quantity": 2,
                  "serviceHints": ["اعلا شویی و نانو"],
                  "hasStain": false
                },
                {
                  "carpetTypeHint": "دستباف کاشان",
                  "areaSqm": 9,
                  "quantity": 1,
                  "serviceHints": ["شستشو", "لکه بری"],
                  "hasStain": true,
                  "stainDetails": "لکه چای"
                }
              ],
              "pickupDate": "1405/09/17",
              "deliveryDate": "1405/09/20",
              "discountAmount": 50000,
              "depositAmount": 500000,
              "paymentMethodKey": "pos",
              "driverNameHint": "رضایی",
              "notes": "طبقه سوم",
              "confidenceWarnings": []
            }
        """.trimIndent()

        val extraction = PersianVoiceOrderMapper.parseVoiceOrderResponseJson(rawJson)

        assertEquals("خانم کریمی", extraction.customerName)
        assertEquals(2, extraction.carpets.size)
        assertEquals(2, extraction.carpets[0].quantity)
        assertEquals(true, extraction.carpets[1].hasStain)
        assertEquals("لکه چای", extraction.carpets[1].stainDetails)
        assertEquals(500000L, extraction.depositAmount)
        assertEquals("pos", extraction.paymentMethodKey)
        assertEquals("رضایی", extraction.driverNameHint)
    }

    @Test
    fun `mapToOrderPrefill enriches existing CRM customer, expands quantities, and resolves sizes and drivers`() {
        val extraction = VoiceOrderExtraction(
            transcript = "دو تخته دوازده متری ۱۲۰۰ شانه اعلاشویی و یه نه متری دستبافت کاشان با لکه چای",
            customerName = "خانم کریمی",
            customerPhone = "+989123456789",
            customerAddress = "",
            carpets = listOf(
                VoiceCarpetExtraction(
                    carpetTypeHint = "۱۲۰۰ شانه",
                    areaSqm = 12.0,
                    quantity = 2,
                    serviceHints = listOf("اعلاشویی نانو")
                ),
                VoiceCarpetExtraction(
                    carpetTypeHint = "دستبافت کاشان",
                    areaSqm = 9.0,
                    quantity = 1,
                    serviceHints = listOf("لکه‌بری تخصصی"),
                    hasStain = true,
                    stainDetails = "لکه چای"
                )
            ),
            pickupDate = "1405/9/17",
            deliveryDate = "1405/9/20",
            discountAmount = 50000L,
            depositAmount = 500000L,
            paymentMethodKey = "pos",
            driverNameHint = "رضایی"
        )

        val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(
            extraction = extraction,
            tariffs = sampleTariffs,
            customers = sampleCustomers,
            drivers = sampleDrivers,
            defaultPickupJalali = "1405/09/17",
            defaultDeliveryJalali = "1405/09/20"
        )

        assertEquals("کریمی", prefill.customerName)
        assertEquals("09123456789", prefill.customerPhone)
        assertEquals("تهران، ستارخان، کوچه بهار، پلاک ۱۲", prefill.customerAddress)
        assertEquals("1042", prefill.subscriptionCode)
        assertEquals(35.721, prefill.lat ?: 0.0, 0.001)
        assertEquals(51.365, prefill.lng ?: 0.0, 0.001)

        // Expanded into 3 physical CarpetItem records (2 + 1)
        assertEquals(3, prefill.carpets.size)
        assertEquals("ماشینی 1200 شانه", prefill.carpets[0].carpetType)
        assertEquals(4.0, prefill.carpets[0].length, 0.01)
        assertEquals(3.0, prefill.carpets[0].width, 0.01)
        assertEquals(60000L, prefill.carpets[0].unitPricePerMeter)
        assertEquals(720000L, prefill.carpets[0].totalPrice)
        assertTrue(prefill.carpets[0].services.contains("اعلاشویی و نانو"))

        assertEquals("دستبافت کاشان", prefill.carpets[2].carpetType)
        assertEquals(3.5, prefill.carpets[2].length, 0.01)
        assertEquals(2.5, prefill.carpets[2].width, 0.01)
        assertTrue(prefill.carpets[2].hasStain)
        assertEquals("لکه چای", prefill.carpets[2].stainDetails)

        assertEquals("1405/09/17", prefill.pickupDate)
        assertEquals("1405/09/20", prefill.deliveryDate)
        assertEquals(PaymentMethod.POS, prefill.paymentMethod)
        assertNotNull(prefill.assignedDriver)
        assertEquals("d1", prefill.assignedDriver?.id)
    }

    @Test
    fun `mapToOrderPrefill flags invalid mobile length in warnings`() {
        val extraction = VoiceOrderExtraction(
            transcript = "تست",
            customerName = "احمدی",
            customerPhone = "091234",
            carpets = listOf(VoiceCarpetExtraction(carpetTypeHint = "کناره", quantity = 1))
        )

        val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(
            extraction = extraction,
            tariffs = sampleTariffs,
            customers = emptyList(),
            drivers = sampleDrivers
        )

        assertEquals(1, prefill.carpets.size)
        assertEquals(3.0, prefill.carpets[0].length, 0.01)
        assertEquals(1.0, prefill.carpets[0].width, 0.01)
        assertTrue(prefill.warnings.any { it.contains("۱۱ رقم نیست") })
    }

    @Test
    fun `CallLogHelper normalizes +98 and 0098 incoming phones to 0`() {
        assertEquals("09123456789", com.example.utils.CallLogHelper.normalizeIranianPhone("+989123456789"))
        assertEquals("09123456789", com.example.utils.CallLogHelper.normalizeIranianPhone("+98 912-345-6789"))
        assertEquals("09123456789", com.example.utils.CallLogHelper.normalizeIranianPhone("00989123456789"))
        assertEquals("02188776655", com.example.utils.CallLogHelper.normalizeIranianPhone("+982188776655"))
        assertEquals("09151112233", com.example.utils.CallLogHelper.normalizeLivePhoneInput("+98 915 111 2233"))
        assertEquals("+98", com.example.utils.CallLogHelper.normalizeLivePhoneInput("+98"))
    }
}
