package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import com.example.data.model.CarpetItem
import com.example.data.model.Driver
import com.example.data.model.Order
import com.example.data.model.PaymentMethod
import com.example.data.model.WashStage
import com.example.ui.screens.CollectionMenuScreen
import com.example.ui.screens.DistributionMenuScreen
import com.example.ui.screens.DriverSettlementScreen
import com.example.ui.screens.WashingMenuScreen
import com.example.ui.theme.ZomorrodManagerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExpandableOrderCardsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleCarpet() = CarpetItem(
        id = "c1",
        carpetType = "ماشینی ۷۰۰ شانه",
        length = 3.0,
        width = 4.0,
        area = 12.0,
        unitPricePerMeter = 50000L,
        totalPrice = 600000L
    )

    private fun sampleDriver() = Driver(
        id = "drv-1",
        name = "رضا محمدی",
        phone = "09151112233",
        isOnline = true
    )

    @Test
    fun `washing menu orders are collapsed by default and expand on click`() {
        val warehouseOrder = Order(
            id = "wash-1",
            trackingCode = "IR-1405-101",
            customerName = "علی کریمی",
            customerPhone = "09120001122",
            customerAddress = "تهران، خیابان آزادی",
            stage = WashStage.FACTORY_RECEIVED,
            carpets = listOf(sampleCarpet()),
            totalArea = 12.0,
            rackCode = "A2"
        )
        val activeWashingOrder = warehouseOrder.copy(
            id = "wash-2",
            trackingCode = "IR-1405-102",
            customerName = "مریم صادقی",
            stage = WashStage.WASHING
        )

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                WashingMenuScreen(
                    orders = listOf(warehouseOrder, activeWashingOrder),
                    onAdvanceStage = { _, _ -> }
                )
            }
        }

        // Warehouse order starts collapsed: header visible, expanded advance button does not exist
        composeTestRule.onNodeWithTag("washing_order_header_wash-1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("washing_advance_wash-1").assertDoesNotExist()

        // Tap header -> expands and shows action button
        composeTestRule.onNodeWithTag("washing_order_header_wash-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("washing_advance_wash-1").performScrollTo().assertIsDisplayed()

        // Tap header again -> collapses back
        composeTestRule.onNodeWithTag("washing_order_header_wash-1").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("washing_advance_wash-1").assertDoesNotExist()

        // Switch to washing hall segment -> also starts collapsed and expands on click
        composeTestRule.onNode(hasText("سالن شست‌وشو") and hasClickAction()).performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("washing_order_header_wash-2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("washing_advance_wash-2").assertDoesNotExist()

        composeTestRule.onNodeWithTag("washing_order_header_wash-2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("washing_advance_wash-2").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `collection menu pending and sent orders start collapsed and expand on click`() {
        val pendingOrder = Order(
            id = "col-1",
            trackingCode = "IR-1405-201",
            customerName = "حسین رضایی",
            customerPhone = "09123334455",
            customerAddress = "تهران، ستارخان",
            stage = WashStage.REGISTERED,
            carpets = listOf(sampleCarpet()),
            totalArea = 12.0
        )
        val sentOrder = pendingOrder.copy(
            id = "col-2",
            trackingCode = "IR-1405-202",
            customerName = "سارا احمدی",
            stage = WashStage.PICKUP_ASSIGNED,
            driverId = "drv-1",
            driverName = "رضا محمدی"
        )

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                CollectionMenuScreen(
                    orders = listOf(pendingOrder, sentOrder),
                    drivers = listOf(sampleDriver()),
                    onAssignDriver = { _, _ -> },
                    onBatchAssignDrivers = { _, _ -> },
                    onUnassignDriver = {},
                    onMarkCollected = {}
                )
            }
        }

        // Pending order starts collapsed
        composeTestRule.onNodeWithTag("pending_order_header_col-1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("assign_route_col-1").assertDoesNotExist()

        composeTestRule.onNodeWithTag("pending_order_header_col-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("assign_route_col-1").performScrollTo().assertIsDisplayed()

        // Switch to sent segment -> starts collapsed and expands to reveal action button
        composeTestRule.onNodeWithTag("route_dispatch_list").performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("route_segment_sent").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sent_order_header_col-2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ثبت دریافت فرش").assertDoesNotExist()

        composeTestRule.onNodeWithTag("sent_order_header_col-2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ثبت دریافت فرش").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `distribution menu pending sent and workshop orders start collapsed and expand on click`() {
        val readyOrder = Order(
            id = "dist-1",
            trackingCode = "IR-1405-301",
            customerName = "امیر حسینی",
            customerPhone = "09125556677",
            customerAddress = "مشهد، بلوار وکیل‌آباد",
            stage = WashStage.READY_FOR_DELIVERY,
            carpets = listOf(sampleCarpet()),
            totalArea = 12.0,
            finalPayable = 600000L,
            remainingAmount = 600000L
        )
        val outOrder = readyOrder.copy(
            id = "dist-2",
            trackingCode = "IR-1405-302",
            customerName = "زهرا ناصری",
            stage = WashStage.OUT_FOR_DELIVERY,
            driverId = "drv-1",
            driverName = "رضا محمدی"
        )
        val workshopOrder = readyOrder.copy(
            id = "dist-3",
            trackingCode = "IR-1405-303",
            customerName = "کمال بهرامی",
            stage = WashStage.WASHING
        )

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                DistributionMenuScreen(
                    orders = listOf(readyOrder, outOrder, workshopOrder),
                    drivers = listOf(sampleDriver()),
                    onAssignDriverForDelivery = { _, _ -> },
                    onBatchAssignForDelivery = { _, _ -> },
                    onUnassignDriver = {},
                    onMarkReadyForDelivery = {},
                    onMarkDelivered = {}
                )
            }
        }

        // Pending delivery starts collapsed
        composeTestRule.onNodeWithTag("pending_order_header_dist-1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("assign_route_dist-1").assertDoesNotExist()
        composeTestRule.onNodeWithTag("pending_order_header_dist-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("assign_route_dist-1").performScrollTo().assertIsDisplayed()

        // Sent delivery starts collapsed
        composeTestRule.onNodeWithTag("route_dispatch_list").performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("route_segment_sent").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sent_order_header_dist-2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ثبت تحویل نهایی").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sent_order_header_dist-2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ثبت تحویل نهایی").performScrollTo().assertIsDisplayed()

        // Workshop segment starts collapsed
        composeTestRule.onNodeWithTag("route_dispatch_list").performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("route_segment_workshop").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("workshop_order_header_dist-3").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("آماده تحویل کن").assertDoesNotExist()
        composeTestRule.onNodeWithTag("workshop_order_header_dist-3").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("آماده تحویل کن").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settlement screen unsettled orders start collapsed and expand on click`() {
        val unsettledOrder = Order(
            id = "set-1",
            trackingCode = "IR-1405-401",
            customerName = "فرهاد کاظمی",
            customerPhone = "09127778899",
            customerAddress = "تهران، ونک",
            stage = WashStage.DELIVERED,
            officeSettled = false,
            driverId = "drv-1",
            driverName = "رضا محمدی",
            paymentMethod = PaymentMethod.CASH,
            carpets = listOf(sampleCarpet()),
            totalArea = 12.0,
            totalAmount = 600000L,
            finalPayable = 600000L,
            remainingAmount = 600000L
        )

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                DriverSettlementScreen(
                    settlements = emptyList(),
                    orders = listOf(unsettledOrder),
                    drivers = listOf(sampleDriver())
                )
            }
        }

        // Switch to unsettled orders sub-tab
        composeTestRule.onNodeWithTag("settlement_tab_unsettled").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Unsettled order starts collapsed: header displayed, invoice button absent
        composeTestRule.onNodeWithTag("unsettled_order_header_set-1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("unsettled_invoice_link_set-1").assertDoesNotExist()

        // Tap header -> expands and reveals invoice link button
        composeTestRule.onNodeWithTag("unsettled_order_header_set-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("unsettled_invoice_link_set-1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `distribution menu simplifies unrounded remaining amount to thousand toman`() {
        val unroundedDelivery = Order(
            id = "dist-round-1",
            trackingCode = "IR-1405-501",
            customerName = "جواد ناصری",
            customerPhone = "09128889900",
            customerAddress = "تهران، تجریش",
            stage = WashStage.READY_FOR_DELIVERY,
            carpets = listOf(sampleCarpet()),
            totalArea = 12.0,
            totalAmount = 113_262L,
            taxAmount = 10_194L,
            finalPayable = 123_456L,
            remainingAmount = 123_456L
        )

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                DistributionMenuScreen(
                    orders = listOf(unroundedDelivery),
                    drivers = listOf(sampleDriver()),
                    onAssignDriverForDelivery = { _, _ -> },
                    onBatchAssignForDelivery = { _, _ -> },
                    onUnassignDriver = {},
                    onMarkReadyForDelivery = {},
                    onMarkDelivered = {}
                )
            }
        }

        // Collapsed badge shows 123,000 (not 123,456)
        composeTestRule.onNodeWithText("مانده: ۱۲۳,۰۰۰").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("مانده: ۱۲۳,۴۵۶").assertDoesNotExist()

        // Expanded card shows 123,000 تومان (not 123,456 تومان)
        composeTestRule.onNodeWithTag("pending_order_header_dist-round-1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("مانده: ۱۲۳,۰۰۰ تومان").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("مانده: ۱۲۳,۴۵۶ تومان").assertDoesNotExist()
    }

    @Test
    fun `settlement menu simplifies unrounded invoice and settlement totals to thousand toman`() {
        val unroundedOrder = Order(
            id = "set-round-1",
            trackingCode = "IR-1405-601",
            customerName = "رضا بهمنی",
            customerPhone = "09129990011",
            customerAddress = "تهران، میرداماد",
            stage = WashStage.DELIVERED,
            officeSettled = false,
            driverId = "drv-1",
            driverName = "رضا محمدی",
            paymentMethod = PaymentMethod.CASH,
            carpets = listOf(sampleCarpet()),
            totalArea = 12.0,
            totalAmount = 113_262L,
            taxAmount = 10_194L,
            finalPayable = 123_456L,
            remainingAmount = 123_456L
        )

        composeTestRule.setContent {
            ZomorrodManagerTheme {
                DriverSettlementScreen(
                    settlements = emptyList(),
                    orders = listOf(unroundedOrder),
                    drivers = listOf(sampleDriver())
                )
            }
        }

        // Unrounded 123,456 never shown; simplified 123,000 shown in KPI & unsettled order card
        composeTestRule.onNodeWithText("۱۲۳,۴۵۶").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settlement_tab_unsettled").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unsettled_order_header_set-round-1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("unsettled_order_header_set-round-1").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("۱۲۳,۴۵۶ تومان").assertDoesNotExist()
        composeTestRule.onNodeWithTag("unsettled_invoice_link_set-round-1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۲۳,۰۰۰ تومان", substring = false).let { }
        org.junit.Assert.assertTrue(
            composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("۱۲۳,۰۰۰ تومان")).fetchSemanticsNodes().isNotEmpty()
        )
    }
}
