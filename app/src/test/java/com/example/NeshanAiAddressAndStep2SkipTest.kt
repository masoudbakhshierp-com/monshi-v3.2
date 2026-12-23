package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.ai.NeshanAddressAiAnalyzer
import com.example.ai.NeshanAddressQueryPlan
import com.example.ai.NeshanAiAddressUiState
import com.example.data.model.NeshanCandidate
import com.example.data.model.ServiceTariffItem
import com.example.data.model.WorkshopSettings
import com.example.ui.components.OrderFormScreen
import com.example.ui.theme.ZomorrodManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NeshanAiAddressAndStep2SkipTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val analyzer = NeshanAddressAiAnalyzer()

    @Test
    fun `parseQueryPlanJson extracts query plan and falls back cleanly on blank fields`() {
        val raw = """
            {
              "detectedCity": "مشهد",
              "primaryNeshanQuery": "وکیل آباد ۱۸",
              "fallbackNeshanQuery": "بلوار وکیل آباد",
              "buildingDetails": "پلاک ۱۲ واحد ۳",
              "interpretationSummary": "آدرس در محدوده وکیل آباد مشهد"
            }
        """.trimIndent()

        val plan = analyzer.parseQueryPlanJson(
            rawJson = raw,
            fallbackAddress = "وکیل اباد 18 پ 12",
            fallbackCity = "تهران"
        )

        assertEquals("مشهد", plan.detectedCity)
        assertEquals("وکیل آباد ۱۸", plan.primaryNeshanQuery)
        assertEquals("بلوار وکیل آباد", plan.fallbackNeshanQuery)
        assertEquals("پلاک ۱۲ واحد ۳", plan.buildingDetails)
    }

    @Test
    fun `parseMatchRankJson clamps index and preserves selected candidate`() {
        val candidates = listOf(
            NeshanCandidate(
                title = "خیابان فرعی الف",
                address = "مشهد، بلوار احمدآباد",
                neighbourhood = "احمدآباد",
                lat = 36.2850,
                lng = 59.5750
            ),
            NeshanCandidate(
                title = "وکیل آباد ۱۸",
                address = "مشهد، بلوار وکیل آباد، وکیل آباد ۱۸",
                neighbourhood = "وکیل آباد",
                lat = 36.3220,
                lng = 59.5050
            )
        )
        val plan = NeshanAddressQueryPlan(
            detectedCity = "مشهد",
            primaryNeshanQuery = "وکیل آباد ۱۸",
            fallbackNeshanQuery = "بلوار وکیل آباد",
            buildingDetails = "پلاک ۱۲",
            interpretationSummary = "وکیل آباد ۱۸"
        )

        val match = analyzer.parseMatchRankJson(
            rawJson = """
                {
                  "bestCandidateIndex": 1,
                  "extractedAddress": "مشهد، بلوار وکیل آباد، وکیل آباد ۱۸، پلاک ۱۲",
                  "confidence": "high",
                  "analysisReason": "تطابق کامل با خیابان وکیل آباد ۱۸ روی نقشه نشان"
                }
            """.trimIndent(),
            rawAddress = "مشهد وکیل اباد 18 پلاک 12",
            queryPlan = plan,
            candidates = candidates
        )

        assertEquals(1, match.bestCandidateIndex)
        assertEquals(36.3220, match.selectedCandidate.lat, 0.0001)
        assertEquals(59.5050, match.selectedCandidate.lng, 0.0001)
        assertEquals("high", match.confidence)
        assertTrue(match.extractedAddress.contains("پلاک ۱۲"))
    }

    @Test
    fun `parseQueryPlanJson throws readable Persian error on malformed json`() {
        var thrown: Throwable? = null
        try {
            analyzer.parseQueryPlanJson(
                rawJson = "{ invalid json",
                fallbackAddress = "تهران ولیعصر",
                fallbackCity = "تهران"
            )
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue(thrown is IllegalStateException)
        assertTrue(thrown?.message.orEmpty().contains("پاسخ هوش مصنوعی"))
    }

    @Test
    fun `parseMatchRankJson throws readable Persian error on malformed json`() {
        val candidates = listOf(
            NeshanCandidate(
                title = "خیابان ولیعصر",
                address = "تهران، ولیعصر",
                neighbourhood = "ونک",
                lat = 35.75,
                lng = 51.41
            )
        )
        val plan = NeshanAddressQueryPlan(
            detectedCity = "تهران",
            primaryNeshanQuery = "ولیعصر",
            fallbackNeshanQuery = "تهران ولیعصر",
            buildingDetails = "",
            interpretationSummary = ""
        )
        var thrown: Throwable? = null
        try {
            analyzer.parseMatchRankJson(
                rawJson = "not-json",
                rawAddress = "تهران ولیعصر",
                queryPlan = plan,
                candidates = candidates
            )
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue(thrown is IllegalStateException)
        assertTrue(thrown?.message.orEmpty().contains("ساختار پاسخ هوش مصنوعی"))
    }

    @Test
    fun `step 2 ai retry uses edited search text after error`() {
        val analyzedAddresses = mutableListOf<String>()
        var aiState by mutableStateOf<NeshanAiAddressUiState>(NeshanAiAddressUiState.Idle)

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                OrderFormScreen(
                    editingOrder = null,
                    workshop = WorkshopSettings(city = "مشهد", lat = 36.2972, lng = 59.6067),
                    tariffs = emptyList(),
                    customers = emptyList(),
                    drivers = emptyList(),
                    neshanCandidates = emptyList(),
                    isSearchingNeshan = false,
                    neshanSearchError = null,
                    aiAddressState = aiState,
                    isSaving = false,
                    neshanApiKey = "",
                    useSafeDrawingInsets = false,
                    onSearchNeshan = { _, _, _ -> },
                    onClearNeshanSearch = {},
                    onAnalyzeAddressWithAi = { raw, _, _ ->
                        analyzedAddresses.add(raw)
                        aiState = if (analyzedAddresses.size == 1) {
                            NeshanAiAddressUiState.Error(
                                sourceAddress = raw,
                                message = "خطای آزمایشی"
                            )
                        } else {
                            NeshanAiAddressUiState.Success(
                                sourceAddress = raw,
                                extractedAddress = "مشهد، بلوار احمدآباد",
                                selectedCandidate = NeshanCandidate(
                                    title = "بلوار احمدآباد",
                                    address = "مشهد، بلوار احمدآباد",
                                    neighbourhood = "احمدآباد",
                                    lat = 36.2880,
                                    lng = 59.5790
                                ),
                                confidence = "high",
                                reason = "تطابق با ویرایش جدید"
                            )
                        }
                    },
                    onClearAiAddressAnalysis = {},
                    onReverseGeocode = { _, _ -> null },
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithTag("order_customer_phone_input").performScrollTo().performTextInput("09151112233")
        composeTestRule.onNodeWithTag("order_customer_name_input").performScrollTo().performTextInput("سارا رضایی")
        composeTestRule.onNodeWithTag("order_customer_address_input").performScrollTo().performTextInput("احمداباد قدیم")
        composeTestRule.onNodeWithTag("order_step1_next_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("احمداباد قدیم"), analyzedAddresses)

        // ویرایش متن جستجو و زدن تحلیل مجدد
        composeTestRule.onNodeWithTag("neshan_search_input").performTextInput(" جدید")
        composeTestRule.onNodeWithTag("neshan_ai_retry_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, analyzedAddresses.size)
        assertTrue(analyzedAddresses[1].contains("احمداباد قدیم"))
        assertTrue(analyzedAddresses[1].contains("جدید"))
        composeTestRule.onNodeWithTag("neshan_ai_result_card").assertIsDisplayed()
    }

    @Test
    fun `step 2 auto analyzes step 1 address and centers on ai result`() {
        val analyzedAddresses = mutableListOf<String>()
        var submittedLat: Double? = null
        var submittedLng: Double? = null
        var submittedAddress = ""
        var aiState by mutableStateOf<NeshanAiAddressUiState>(NeshanAiAddressUiState.Idle)

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                OrderFormScreen(
                    editingOrder = null,
                    workshop = WorkshopSettings(city = "مشهد", lat = 36.2972, lng = 59.6067),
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
                    aiAddressState = aiState,
                    isSaving = false,
                    neshanApiKey = "",
                    useSafeDrawingInsets = false,
                    onSearchNeshan = { _, _, _ -> },
                    onClearNeshanSearch = {},
                    onAnalyzeAddressWithAi = { raw, _, _ ->
                        analyzedAddresses.add(raw)
                        aiState = NeshanAiAddressUiState.Success(
                            sourceAddress = raw,
                            extractedAddress = "مشهد، بلوار وکیل آباد، وکیل آباد ۱۸، پلاک ۱۲",
                            selectedCandidate = NeshanCandidate(
                                title = "وکیل آباد ۱۸",
                                address = "مشهد، بلوار وکیل آباد، وکیل آباد ۱۸",
                                neighbourhood = "وکیل آباد",
                                lat = 36.3225,
                                lng = 59.5060
                            ),
                            confidence = "high",
                            reason = "نزدیک‌ترین معبر منطبق در نقشه نشان"
                        )
                    },
                    onClearAiAddressAnalysis = {},
                    onReverseGeocode = { _, _ -> null },
                    onDismiss = {},
                    onSubmit = { _, _, addr, lat, lng, _, _, _, _, _, _, _, _, _ ->
                        submittedAddress = addr
                        submittedLat = lat
                        submittedLng = lng
                    }
                )
            }
        }

        // مرحله ۱: ثبت مشخصات و آدرس
        composeTestRule.onNodeWithTag("order_customer_phone_input").performScrollTo().performTextInput("09151112233")
        composeTestRule.onNodeWithTag("order_customer_name_input").performScrollTo().performTextInput("رضا کریمی")
        composeTestRule.onNodeWithTag("order_customer_address_input").performScrollTo().performTextInput("مشهد وکیل آباد ۱۸ پلاک ۱۲")
        composeTestRule.onNodeWithTag("order_step1_next_button").performClick()
        composeTestRule.waitForIdle()

        // بررسی تحلیل خودکار آدرس مرحله اول در مرحله دوم و نمایش کارت نتیجه
        assertEquals(listOf("مشهد وکیل آباد ۱۸ پلاک ۱۲"), analyzedAddresses)
        composeTestRule.onNodeWithTag("neshan_ai_result_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("نزدیک‌ترین آدرس استخراج‌شده (تطابق بالا)").assertIsDisplayed()

        // تأیید و رفتن به مرحله ۳ و ثبت سفارش بدون نیاز به ثبت اقلام
        composeTestRule.onNodeWithTag("order_step2_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("submit_order_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(36.3225, submittedLat!!, 0.0001)
        assertEquals(59.5060, submittedLng!!, 0.0001)
        assertTrue(submittedAddress.contains("وکیل آباد ۱۸"))
    }

    @Test
    fun `step 2 skip button advances to step 3 without setting coordinates`() {
        var submittedCalled = false
        var submittedLat: Double? = 99.0
        var submittedLng: Double? = 99.0
        var submittedAddress = ""

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                OrderFormScreen(
                    editingOrder = null,
                    workshop = WorkshopSettings(city = "تهران", lat = 35.7219, lng = 51.3347),
                    tariffs = emptyList(),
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
                    onSubmit = { _, _, addr, lat, lng, _, _, _, _, _, _, _, _, _ ->
                        submittedCalled = true
                        submittedAddress = addr
                        submittedLat = lat
                        submittedLng = lng
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("order_customer_phone_input").performScrollTo().performTextInput("09120001122")
        composeTestRule.onNodeWithTag("order_customer_name_input").performScrollTo().performTextInput("مریم احمدی")
        composeTestRule.onNodeWithTag("order_customer_address_input").performScrollTo().performTextInput("سعادت‌آباد کوچه ۵")
        composeTestRule.onNodeWithTag("order_step1_next_button").performClick()
        composeTestRule.waitForIdle()

        // لمس دکمه رد کردن مرحله دوم بدون تعیین مختصات
        composeTestRule.onNodeWithTag("order_step2_skip_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // اکنون در مرحله سوم هستیم؛ ثبت سفارش بدون نیاز به ثبت اقلام
        composeTestRule.onNodeWithTag("submit_order_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(submittedCalled)
        assertNull(submittedLat)
        assertNull(submittedLng)
        assertEquals("سعادت‌آباد کوچه ۵", submittedAddress)
    }

    @Test
    fun `step 2 search button displays ranked similarity and proximity results list`() {
        var candidates by mutableStateOf<List<NeshanCandidate>>(emptyList())
        var submittedLat: Double? = null
        var submittedLng: Double? = null

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                OrderFormScreen(
                    editingOrder = null,
                    workshop = WorkshopSettings(city = "مشهد", lat = 36.2972, lng = 59.6067),
                    tariffs = emptyList(),
                    customers = emptyList(),
                    drivers = emptyList(),
                    neshanCandidates = candidates,
                    isSearchingNeshan = false,
                    neshanSearchError = null,
                    isSaving = false,
                    neshanApiKey = "",
                    useSafeDrawingInsets = false,
                    onSearchNeshan = { _, _, _ ->
                        candidates = listOf(
                            NeshanCandidate(
                                title = "بلوار احمدآباد",
                                address = "مشهد، بلوار احمدآباد",
                                neighbourhood = "احمدآباد",
                                lat = 36.2869,
                                lng = 59.5758
                            ),
                            NeshanCandidate(
                                title = "وکیل آباد ۱۸",
                                address = "مشهد، بلوار وکیل آباد، وکیل آباد ۱۸",
                                neighbourhood = "وکیل آباد",
                                lat = 36.3220,
                                lng = 59.5050
                            )
                        )
                    },
                    onClearNeshanSearch = { candidates = emptyList() },
                    onReverseGeocode = { _, _ -> null },
                    onDismiss = {},
                    onSubmit = { _, _, _, lat, lng, _, _, _, _, _, _, _, _, _ ->
                        submittedLat = lat
                        submittedLng = lng
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("order_customer_phone_input").performScrollTo().performTextInput("09153334455")
        composeTestRule.onNodeWithTag("order_customer_name_input").performScrollTo().performTextInput("امیر حسینی")
        composeTestRule.onNodeWithTag("order_customer_address_input").performScrollTo().performTextInput("وکیل آباد ۱۸")
        composeTestRule.onNodeWithTag("order_step1_next_button").performClick()
        composeTestRule.waitForIdle()

        // زدن دکمه جستجو در مرحله دوم و نمایش لیست مرتب‌شده بر اساس شبیه‌ترین و نزدیک‌ترین
        composeTestRule.onNodeWithTag("neshan_search_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("neshan_ranked_results_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("بهترین نتایج (شبیه‌ترین و نزدیک‌ترین)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("neshan_ranked_item_0").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("order_step2_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("submit_order_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(36.3220, submittedLat!!, 0.0001)
        assertEquals(59.5050, submittedLng!!, 0.0001)
    }
}
