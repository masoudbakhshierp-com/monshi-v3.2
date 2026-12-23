package com.example

import com.example.ai.OfflinePersianOrderNlu
import com.example.ai.PersianVoiceOrderMapper
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.PaymentMethod
import com.example.data.model.ServiceTariffItem
import com.example.utils.FarsiUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfflinePersianOrderNluTest {

    private val tariffs = listOf(
        ServiceTariffItem(id = "t1", name = "ماشینی 700 شانه", category = "carpet_wash", categoryLabel = "شستشو", rate = 45000L, isActive = true),
        ServiceTariffItem(id = "t2", name = "ماشینی 1200 شانه", category = "carpet_wash", categoryLabel = "شستشو", rate = 60000L, isActive = true),
        ServiceTariffItem(id = "t3", name = "دستبافت کاشان", category = "carpet_wash", categoryLabel = "دستبافت", rate = 135000L, isActive = true),
        ServiceTariffItem(id = "t4", name = "دستبافت تبریز", category = "carpet_wash", categoryLabel = "دستبافت", rate = 150000L, isActive = true),
        ServiceTariffItem(id = "t5", name = "شستشوی عادی", category = "extra_service", categoryLabel = "خدمات", rate = 0L, isActive = true),
        ServiceTariffItem(id = "t6", name = "اعلاشویی و نانو", category = "extra_service", categoryLabel = "خدمات", rate = 15000L, isActive = true),
        ServiceTariffItem(id = "t7", name = "لکه‌بری تخصصی", category = "extra_service", categoryLabel = "خدمات", rate = 25000L, isActive = true),
        ServiceTariffItem(id = "t8", name = "رفوگری و ترمیمی", category = "extra_service", categoryLabel = "خدمات", rate = 40000L, isActive = true)
    )

    private val customers = listOf(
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

    private val drivers = listOf(
        Driver(id = "d1", name = "علی رضایی", phone = "09151112233"),
        Driver(id = "d2", name = "حسین احمدی", phone = "09154445566")
    )

    @Test
    fun `parses complex multi-carpet colloquial Persian order completely offline`() {
        val spoken = "سفارش برای خانم مریم کریمی شماره ۰۹۱۲۳۴۵۶۷۸۹ ستارخان کوچه سوم پلاک ۱۲؛ دوتا دوازده متری ۱۲۰۰ شانه اعلاشویی و یه نه متری دستبافت کاشان با لکه چای، بیعانه پونصد تومن کارتخوان، تخفیف صد تومن، تحویل پس‌فردا با سفیر رضایی"

        val extraction = OfflinePersianOrderNlu.parse(spoken, tariffs, drivers)
        val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(extraction, tariffs, customers, drivers)

        assertEquals("مریم کریمی", prefill.customerName)
        assertEquals("09123456789", prefill.customerPhone)
        assertTrue(prefill.customerAddress.contains("ستارخان"))
        assertEquals(3, prefill.carpets.size) // 2 x 12m + 1 x 9m

        assertEquals("ماشینی 1200 شانه", prefill.carpets[0].carpetType)
        assertEquals(4.0, prefill.carpets[0].length, 0.01)
        assertEquals(3.0, prefill.carpets[0].width, 0.01)
        assertTrue(prefill.carpets[0].services.contains("اعلاشویی و نانو"))

        assertEquals("دستبافت کاشان", prefill.carpets[2].carpetType)
        assertEquals(3.5, prefill.carpets[2].length, 0.01)
        assertEquals(2.5, prefill.carpets[2].width, 0.01)
        assertTrue(prefill.carpets[2].hasStain)
        assertTrue(prefill.carpets[2].stainDetails.contains("چای"))

        assertEquals(500000L, prefill.depositAmount)
        assertEquals(100000L, prefill.discountAmount)
        assertEquals(PaymentMethod.POS, prefill.paymentMethod)
        assertNotNull(prefill.assignedDriver)
        assertEquals("d1", prefill.assignedDriver?.id)
        assertEquals(
            FarsiUtils.toEnglishDigits(FarsiUtils.getCurrentJalaliDate(2)),
            FarsiUtils.toEnglishDigits(prefill.deliveryDate)
        )
    }

    @Test
    fun `extracts spoken Persian word numbers for mobile phone and custom carpet dimensions`() {
        val spoken = "به نام آقای زارعی صفر نهصد و پونزده دویست و سی و چهار پنجاه و شش هفتاد و هشت؛ آدرس بلوار وکیل آباد پلاک ۴ طبقه سوم؛ یک جفت قالی ۳ در ۴ دستبافت تبریز با رفوگری"

        val extraction = OfflinePersianOrderNlu.parse(spoken, tariffs, drivers)
        val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(extraction, tariffs, emptyList(), drivers)

        assertEquals("زارعی", prefill.customerName)
        assertEquals("09152345678", prefill.customerPhone)
        assertTrue(prefill.customerAddress.contains("وکیل آباد"))
        assertEquals(2, prefill.carpets.size) // یک جفت = 2
        assertEquals("دستبافت تبریز", prefill.carpets[0].carpetType)
        assertEquals(4.0, prefill.carpets[0].length, 0.01)
        assertEquals(3.0, prefill.carpets[0].width, 0.01)
        assertTrue(prefill.carpets[0].services.contains("رفوگری و ترمیمی"))
        assertTrue(prefill.notes.contains("طبقه سوم"))
    }

    @Test
    fun `matches subscription code and enriches CRM coordinates offline`() {
        val spoken = "مشتری اشتراک 1042 یه کناره ۴ متری و یه قالیچه با کارت به کارت بیعانه دویست هزار تومان"

        val extraction = OfflinePersianOrderNlu.parse(spoken, tariffs, drivers)
        val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(extraction, tariffs, customers, drivers)

        assertEquals("1042", prefill.subscriptionCode)
        assertEquals("مریم کریمی", prefill.customerName)
        assertEquals("09123456789", prefill.customerPhone)
        assertEquals(35.721, prefill.lat ?: 0.0, 0.001)
        assertEquals(PaymentMethod.CARD_TO_CARD, prefill.paymentMethod)
        assertEquals(200000L, prefill.depositAmount)
        assertEquals(2, prefill.carpets.size)
        assertEquals(4.0, prefill.carpets[0].length, 0.01)
        assertEquals(1.0, prefill.carpets[0].width, 0.01)
        assertEquals(2.5, prefill.carpets[1].length, 0.01)
        assertEquals(1.5, prefill.carpets[1].width, 0.01)
    }

    @Test
    fun `parses order with honorific stripped, latest call cue resolved from +98, and natural address boundary`() {
        val spoken = "سفارش آقای بخشی آخرین تماس به آدرس تهران خیابان ولیعصر پلاک ۱۲ دو تا ۱۲ متری اعلاشویی"

        val extraction = OfflinePersianOrderNlu.parse(spoken, tariffs, drivers)
        val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(
            extraction = extraction,
            tariffs = tariffs,
            customers = customers,
            drivers = drivers,
            latestIncomingPhone = "+989123456789"
        )

        assertEquals("بخشی", extraction.customerName)
        assertEquals("بخشی", prefill.customerName)
        assertTrue(extraction.useLatestIncomingCall)
        assertTrue(prefill.useLatestIncomingCall)
        assertEquals("09123456789", prefill.customerPhone)
        assertEquals("تهران خیابان ولیعصر پلاک 12", prefill.customerAddress)
        assertEquals(2, prefill.carpets.size)
        assertEquals(4.0, prefill.carpets[0].length, 0.01)
        assertEquals(3.0, prefill.carpets[0].width, 0.01)
        assertTrue(prefill.carpets[0].services.contains("اعلاشویی و نانو"))
    }

    @Test
    fun `normalizes +98 mobile and landline in spoken order text and preserves surnames starting with agha`() {
        val spoken = "سفارش سرکار خانم دکتر آقازاده شماره +98 21 88776655 به آدرس میرداماد پلاک ۵ یک ۶ متری"

        val extraction = OfflinePersianOrderNlu.parse(spoken, tariffs, drivers)
        val prefill = PersianVoiceOrderMapper.mapToOrderPrefill(extraction, tariffs, emptyList(), drivers)

        assertEquals("آقازاده", prefill.customerName)
        assertEquals("02188776655", prefill.customerPhone)
        assertEquals("میرداماد پلاک 5", prefill.customerAddress)
        assertEquals(1, prefill.carpets.size)
        assertEquals(3.0, prefill.carpets[0].length, 0.01)
        assertEquals(2.0, prefill.carpets[0].width, 0.01)
    }
}
