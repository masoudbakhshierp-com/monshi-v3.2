package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import com.example.data.model.CarpetItem
import com.example.data.model.Customer
import com.example.data.model.ServiceTariffItem
import com.example.data.model.WorkshopSettings
import com.example.ui.components.OrderFormScreen
import com.example.ui.components.orderform.ThousandSeparatorVisualTransformation
import com.example.ui.components.orderform.sanitizeCurrencyDigits
import com.example.ui.theme.ZomorrodManagerTheme
import com.example.utils.FarsiUtils
import com.example.utils.PricingUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JalaliCalendarAndStep3Test {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `jalali round trip, leap years, parsing, and weekday calculation match calendar`() {
        assertEquals(Triple(2026, 12, 8), FarsiUtils.jalaliToGregorian(1405, 9, 17))
        assertEquals(FarsiUtils.JalaliDate(1405, 9, 17), FarsiUtils.gregorianToJalali(2026, 12, 8))
        assertEquals(3, FarsiUtils.getJalaliDayOfWeekSaturdayBased(1405, 9, 17)) // سه‌شنبه
        assertTrue(FarsiUtils.isJalaliLeapYear(1403))
        assertEquals(30, FarsiUtils.getJalaliMonthDays(1403, 12))
        assertFalse(FarsiUtils.isJalaliLeapYear(1404))
        assertEquals(29, FarsiUtils.getJalaliMonthDays(1404, 12))
        assertEquals(FarsiUtils.JalaliDate(1405, 9, 17), FarsiUtils.parseJalaliDate("۱۴۰۵/۰۹/۱۷"))
    }

    @Test
    fun `step 3 hides removed fields and opens jalali calendar on date tap`() {
        composeTestRule.setContent {
            ZomorrodManagerTheme {
                OrderFormScreen(
                    editingOrder = null,
                    workshop = WorkshopSettings(),
                    tariffs = listOf(
                        ServiceTariffItem(
                            id = "t1",
                            name = "ماشینی 700 شانه",
                            category = "carpet",
                            categoryLabel = "شستشو",
                            unit = "متر",
                            rate = 45000L,
                            isActive = true
                        )
                    ),
                    customers = emptyList<Customer>(),
                    drivers = emptyList(),
                    neshanCandidates = emptyList(),
                    isSearchingNeshan = false,
                    neshanSearchError = null,
                    isSaving = false,
                    neshanApiKey = "",
                    useSafeDrawingInsets = false,
                    onSearchNeshan = { _, _, _ -> },
                    onClearNeshanSearch = {},
                    onReverseGeocode = { _, _ -> null },
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        // مرحله ۱: وارد کردن شماره و نام مشتری و رفتن به مرحله ۲
        composeTestRule.onNodeWithTag("order_customer_phone_input").performScrollTo().performTextInput("09123456789")
        composeTestRule.onNodeWithTag("order_customer_name_input").performScrollTo().performTextInput("علی محمدی")
        composeTestRule.onNodeWithTag("order_step1_next_button").performClick()
        composeTestRule.waitForIdle()

        // مرحله ۲: تأیید موقعیت و رفتن به مرحله ۳
        composeTestRule.onNodeWithTag("order_step2_next_button").performClick()
        composeTestRule.waitForIdle()

        // مرحله ۳: فیلدهای حذف‌شده نباید وجود داشته باشند
        composeTestRule.onNodeWithText("طول (متر)").assertDoesNotExist()
        composeTestRule.onNodeWithText("عرض (متر)").assertDoesNotExist()
        composeTestRule.onNodeWithText("فی (تومان)").assertDoesNotExist()
        composeTestRule.onNodeWithText("خدمات شست‌وشو و تکمیلی:").assertDoesNotExist()
        composeTestRule.onNodeWithTag("order_driver_dropdown_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("روش پرداخت:").assertDoesNotExist()

        // باز شدن تقویم شمسی هنگام لمس تاریخ جمع‌آوری
        composeTestRule.onNodeWithTag("pickup_date_picker_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("jalali_calendar_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_jalali_date_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("jalali_calendar_dialog").assertDoesNotExist()
    }

    @Test
    fun `step 3 shows items and invoice summary and submits order without selecting any item`() {
        var submittedCarpets: List<CarpetItem> = listOf(
            CarpetItem(id = "sentinel", carpetType = "sentinel", length = 1.0, width = 1.0, area = 1.0)
        )
        var submitCalled = false

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                OrderFormScreen(
                    editingOrder = null,
                    workshop = WorkshopSettings(),
                    tariffs = listOf(
                        ServiceTariffItem(
                            id = "t1",
                            name = "ماشینی 700 شانه",
                            category = "carpet",
                            categoryLabel = "شستشو",
                            unit = "متر",
                            rate = 45000L,
                            isActive = true
                        )
                    ),
                    customers = emptyList(),
                    drivers = emptyList(),
                    neshanCandidates = emptyList(),
                    isSearchingNeshan = false,
                    neshanSearchError = null,
                    isSaving = false,
                    neshanApiKey = "",
                    useSafeDrawingInsets = false,
                    onSearchNeshan = { _, _, _ -> },
                    onClearNeshanSearch = {},
                    onReverseGeocode = { _, _ -> null },
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, carpets, _, _, _, _, _, _, _, _ ->
                        submitCalled = true
                        submittedCarpets = carpets
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("order_customer_phone_input").performScrollTo().performTextInput("09121112233")
        composeTestRule.onNodeWithTag("order_customer_name_input").performScrollTo().performTextInput("حسین رضایی")
        composeTestRule.onNodeWithTag("order_step1_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("order_step2_skip_button").performClick()
        composeTestRule.waitForIdle()

        // بخش اقلام سفارش و خلاصه فاکتور دوباره نمایش داده می‌شوند
        composeTestRule.onNodeWithTag("carpet_type_card_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("اقلام سفارش").assertIsDisplayed()
        composeTestRule.onNodeWithText("خلاصه فاکتور").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("مبلغ نهایی قابل پرداخت:").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("جمع کل:", substring = true).assertIsDisplayed()

        // ثبت نهایی سفارش بدون انتخاب هیچ قلمی باید بدون خطا انجام شود
        composeTestRule.onNodeWithTag("submit_order_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(submitCalled)
        assertTrue(submittedCarpets.isEmpty())
    }

    @Test
    fun `pricing simplifies final payable to thousand toman and formats currency inputs by 3 digits`() {
        assertEquals(123_000L, PricingUtils.roundDownToThousand(123_456L))
        assertEquals(0L, PricingUtils.roundDownToThousand(950L))
        // 787,500 + 70,875 (9% VAT) = 858,375 -> 858,000 ; minus 100,000 = 758,375 -> 758,000
        assertEquals(858_000L, PricingUtils.calcFinalPayable(787_500L, 0L))
        assertEquals(758_000L, PricingUtils.calcFinalPayable(787_500L, 100_000L))

        assertEquals("100000", sanitizeCurrencyDigits("۱۰۰,۰۰۰ تومان"))

        listOf("", "5", "100", "1000", "100000", "1234567").forEach { raw ->
            val transformed = ThousandSeparatorVisualTransformation.filter(AnnotatedString(raw))
            for (origIdx in 0..raw.length) {
                val t = transformed.offsetMapping.originalToTransformed(origIdx)
                assertTrue(t in 0..transformed.text.length)
            }
            for (transIdx in 0..transformed.text.length) {
                val o = transformed.offsetMapping.transformedToOriginal(transIdx)
                assertTrue(o in 0..raw.length)
            }
        }
        assertEquals(
            "100,000",
            ThousandSeparatorVisualTransformation.filter(AnnotatedString("100000")).text.text
        )
    }

    @Test
    fun `step 3 formats discount and deposit with commas and simplifies final invoice total`() {
        var submittedDiscount = -1L
        var submittedDeposit = -1L

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                OrderFormScreen(
                    editingOrder = null,
                    workshop = WorkshopSettings(),
                    tariffs = listOf(
                        ServiceTariffItem(
                            id = "t1",
                            name = "ماشینی 700 شانه",
                            category = "carpet",
                            categoryLabel = "شستشو",
                            unit = "متر",
                            rate = 45000L,
                            isActive = true
                        )
                    ),
                    customers = emptyList(),
                    drivers = emptyList(),
                    neshanCandidates = emptyList(),
                    isSearchingNeshan = false,
                    neshanSearchError = null,
                    isSaving = false,
                    neshanApiKey = "",
                    useSafeDrawingInsets = false,
                    onSearchNeshan = { _, _, _ -> },
                    onClearNeshanSearch = {},
                    onReverseGeocode = { _, _ -> null },
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _, _, _, discount, deposit, _, _, _, _ ->
                        submittedDiscount = discount
                        submittedDeposit = deposit
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("order_customer_phone_input").performScrollTo().performTextInput("09121112233")
        composeTestRule.onNodeWithTag("order_customer_name_input").performScrollTo().performTextInput("سارا نوری")
        composeTestRule.onNodeWithTag("order_step1_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("order_step2_skip_button").performClick()
        composeTestRule.waitForIdle()

        // دو بار لمس کارت فرش -> انتخاب متراژ ۹ متری (3.5×2.5 = 8.75 متر) -> ثبت با آیکون ✓ جلو کارت
        // 2 × 8.75 × 45,000 = 787,500 ; +9% VAT = 858,375 ; -100,000 تخفیف = 758,375 -> 758,000
        composeTestRule.onNodeWithTag("carpet_type_card_0").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("carpet_type_card_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("×۲").assertIsDisplayed()
        composeTestRule.onNodeWithTag("carpet_type_preset_0_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("۹ متری (", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("carpet_type_confirm_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("registered_carpet_group_0").performScrollTo().assertIsDisplayed()

        // ورود ۱۰۰۰۰۰ و ۵۰۰۰۰ و بررسی نمایش سه‌رقمی جدا (100,000 و 50,000) و ساده‌سازی جمع فاکتور
        composeTestRule.onNodeWithTag("order_discount_input").performScrollTo().performTextInput("100000")
        composeTestRule.onNodeWithTag("order_deposit_input").performScrollTo().performTextInput("50000")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("100,000").assertIsDisplayed()
        composeTestRule.onNodeWithText("50,000").assertIsDisplayed()
        composeTestRule.onNodeWithText("خلاصه فاکتور").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("۷۵۸,۰۰۰ تومان").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("submit_order_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(100_000L, submittedDiscount)
        assertEquals(50_000L, submittedDeposit)
    }
}
