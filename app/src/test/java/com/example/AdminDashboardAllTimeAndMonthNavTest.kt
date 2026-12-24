package com.example

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import com.example.data.model.AbsenceRequest
import com.example.data.model.BillingCycle
import com.example.data.model.CustomerProfile
import com.example.data.model.DashboardPeriod
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.MealPackage
import com.example.data.model.MessSettings
import com.example.data.model.PaymentRecord
import com.example.data.model.RefundRecord
import com.example.data.model.SecurityDeposit
import com.example.ui.admin.AdminDashboardOverview
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import com.example.util.BillingCalculator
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
class AdminDashboardAllTimeAndMonthNavTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createComposeRule() = androidx.compose.ui.test.junit4.createComposeRule()

    private fun customer(
        id: String,
        name: String,
        pkgPrice: Long = 300_000L,
        mealStart: String = "2026-12-01",
        status: String = "active",
        leavingDate: String = "",
        deposit: Long = 200_000L
    ) = CustomerProfile(
        id = id,
        userId = id,
        fullName = name,
        phone = "+8801700000000",
        packageId = if (pkgPrice > 0) "pkg_3m" else "",
        packageName = if (pkgPrice > 0) "3 Meals Per Day" else "",
        packagePricePoisha = pkgPrice,
        mealsPerDay = 3L,
        joiningDate = mealStart,
        mealStartingDate = mealStart,
        leavingDate = leavingDate,
        securityDepositPoisha = deposit,
        status = status
    )

    @Test
    fun resolveAccountingStartMonth_usesConfigOrEarliestRecordAndIgnoresFutureAndSingleCustomer() {
        // Explicit configured start month takes precedence when valid and <= currentMonth
        assertEquals(
            "2026-06",
            BillingCalculator.resolveAccountingStartMonth(
                settingsStartMonth = "2026-06",
                currentMonth = "2026-12"
            )
        )
        // Future configured start month is ignored
        assertEquals(
            "2026-12",
            BillingCalculator.resolveAccountingStartMonth(
                settingsStartMonth = "2028-01",
                currentMonth = "2026-12"
            )
        )
        // Earlier historical ledger record shifts start month earlier cleanly
        val historicalPayment = PaymentRecord(
            id = "p_hist",
            customerId = "c1",
            billingMonth = "2026-08",
            amountPoisha = 10_000L,
            paymentDate = "2026-08-10",
            status = "verified"
        )
        assertEquals(
            "2026-08",
            BillingCalculator.resolveAccountingStartMonth(
                settingsStartMonth = "",
                payments = listOf(historicalPayment),
                currentMonth = "2026-12"
            )
        )
        // Empty records in launch month default to MINIMUM_ACTIVE_BILLING_MONTH
        assertEquals(
            "2026-12",
            BillingCalculator.resolveAccountingStartMonth(currentMonth = "2026-12")
        )
    }

    @Test
    fun dynamicMonthProgression_launchThrough61Months_neverShowsFutureAndHandlesYearAndLeapTransitions() {
        // 1. Launch month Dec 2026 -> 1 month only
        val decLaunch = BillingCalculator.splitElapsedDashboardMonths("2026-12", "2026-12")
        assertEquals(listOf("2026-12"), decLaunch.visibleMonths)
        assertTrue(decLaunch.olderMonths.isEmpty())

        // 2. +1, +2, +3 months including Dec -> Jan transition
        val jan2027 = BillingCalculator.splitElapsedDashboardMonths("2026-12", "2027-01")
        assertEquals(listOf("2026-12", "2027-01"), jan2027.visibleMonths)
        assertTrue(jan2027.olderMonths.isEmpty())

        val mar2027 = BillingCalculator.splitElapsedDashboardMonths("2026-12", "2027-03")
        assertEquals(listOf("2026-12", "2027-01", "2027-02", "2027-03"), mar2027.visibleMonths)
        assertFalse(mar2027.allElapsedMonths.contains("2027-04"))

        // 3. Leap year February 2028
        assertEquals(29, BillingCalculator.calendarDaysInMonth("2028-02"))
        assertTrue(BillingCalculator.isValidIsoDate("2028-02-29"))
        assertEquals("February" to "2028", BillingCalculator.monthNameAndYear("2028-02"))
        val leapMar = BillingCalculator.splitElapsedDashboardMonths("2026-12", "2028-03")
        assertEquals(16, leapMar.allElapsedMonths.size)
        assertEquals(12, leapMar.visibleMonths.size)
        assertEquals("2027-04", leapMar.visibleMonths.first())
        assertEquals("2028-03", leapMar.visibleMonths.last())
        assertEquals(listOf("2027-03", "2027-02", "2027-01", "2026-12"), leapMar.olderMonths)

        // 4. Exactly 12 elapsed months -> all 12 visible, 0 older
        val twelveMonths = BillingCalculator.splitElapsedDashboardMonths("2026-12", "2027-11")
        assertEquals(12, twelveMonths.visibleMonths.size)
        assertEquals("2026-12", twelveMonths.visibleMonths.first())
        assertEquals("2027-11", twelveMonths.visibleMonths.last())
        assertTrue(twelveMonths.olderMonths.isEmpty())

        // 5. 5+ year span (Dec 2026 -> Dec 2031 = 61 months)
        val fiveYears = BillingCalculator.splitElapsedDashboardMonths("2026-12", "2031-12")
        assertEquals(61, fiveYears.allElapsedMonths.size)
        assertEquals(12, fiveYears.visibleMonths.size)
        assertEquals("2031-01", fiveYears.visibleMonths.first())
        assertEquals("2031-12", fiveYears.visibleMonths.last())
        assertEquals(49, fiveYears.olderMonths.size)
        assertEquals("2030-12", fiveYears.olderMonths.first())
        assertEquals("2026-12", fiveYears.olderMonths.last())
    }

    @Test
    fun allTimeSummary_aggregatesAcrossYearsExcludesFutureAndDepositsAndPreventsDoubleCounting() {
        val c1 = customer(id = "c1", name = "Rahim", pkgPrice = 300_000L, mealStart = "2026-12-01")
        val c2 = customer(id = "c2", name = "Karim", pkgPrice = 300_000L, mealStart = "2027-01-01", status = "closed", leavingDate = "2027-02-15")
        val pkgs = listOf(MealPackage(id = "pkg_3m", name = "3 Meals Per Day", pricePoisha = 300_000L, mealsPerDay = 3L))

        val extras = listOf(
            // Valid past & current months
            ExtraFoodEntry(id = "e1", customerId = "c1", billingMonth = "2026-12", entryDate = "2026-12-10", foodName = "Egg", quantity = 1, unitPricePoisha = 5_000L, totalPricePoisha = 5_000L, status = "recorded"),
            ExtraFoodEntry(id = "e2", customerId = "c1", billingMonth = "2028-02", entryDate = "2028-02-29", foodName = "Roast", quantity = 1, unitPricePoisha = 12_000L, totalPricePoisha = 12_000L, status = "approved"),
            // Deleted & rejected must be excluded
            ExtraFoodEntry(id = "e_rej", customerId = "c1", billingMonth = "2027-05", entryDate = "2027-05-03", foodName = "Rejected", quantity = 1, unitPricePoisha = 9_000L, totalPricePoisha = 9_000L, status = "rejected"),
            // Future-dated & pre-start must be excluded
            ExtraFoodEntry(id = "e_fut", customerId = "c1", billingMonth = "2028-04", entryDate = "2028-04-02", foodName = "Future", quantity = 1, unitPricePoisha = 50_000L, totalPricePoisha = 50_000L, status = "recorded"),
            ExtraFoodEntry(id = "e_pre", customerId = "c1", billingMonth = "2026-10", entryDate = "2026-10-15", foodName = "PreStart", quantity = 1, unitPricePoisha = 50_000L, totalPricePoisha = 50_000L, status = "recorded")
        )

        val payments = listOf(
            PaymentRecord(id = "p_c1_1", customerId = "c1", billingMonth = "2026-12", amountPoisha = 305_000L, paymentType = "full", paymentDate = "2026-12-28", status = "verified"),
            // Overpayment by c1 creates advance credit instead of distorting total dues
            PaymentRecord(id = "p_c1_2", customerId = "c1", billingMonth = "2028-03", amountPoisha = 5_000_000L, paymentType = "advance", paymentDate = "2028-03-10", status = "verified"),
            // Security deposit MUST NEVER count in food payments or dues
            PaymentRecord(id = "dep_c1", customerId = "c1", billingMonth = "2026-12", amountPoisha = 200_000L, paymentType = "security_deposit", paymentDate = "2026-12-01", status = "verified"),
            // Pending payment counts toward pending count, not verified revenue
            PaymentRecord(id = "p_pend", customerId = "c2", billingMonth = "2028-03", amountPoisha = 40_000L, paymentType = "partial", paymentDate = "2028-03-14", status = "pending"),
            // Future payment excluded
            PaymentRecord(id = "p_fut", customerId = "c2", billingMonth = "2028-04", amountPoisha = 90_000L, paymentType = "full", paymentDate = "2028-04-01", status = "verified")
        )

        // Reference today: 2028-03-15 (16 months from 2026-12)
        val summary = BillingCalculator.computeAdminAllTimeSummary(
            customers = listOf(c1, c2),
            packages = pkgs,
            extraFoodEntries = extras,
            payments = payments,
            accountingStartMonth = "2026-12",
            referenceTodayDate = "2028-03-15",
            referenceMonth = "2028-03"
        )

        assertEquals(16, summary.elapsedMonthsCount)
        assertEquals(17_000L, summary.totalExtraFoodSalesPoisha) // 5,000 + 12,000 only
        assertEquals(5_305_000L, summary.totalFoodPaymentsPoisha) // 305,000 + 5,000,000 (deposit & future excluded)
        assertEquals(1, summary.pendingPaymentsCount) // future pending excluded; 1 pending in window

        val c1Total = summary.customerTotals.first { it.customer.id == "c1" }
        val c2Total = summary.customerTotals.first { it.customer.id == "c2" }

        // c1: 13 months >=30 days (13 * 300,000 = 3,900,000) + Feb 2027 (28 days = 280,000)
        // + leap Feb 2028 (29 days = 290,000) + Mar 1..15 2028 (15 days = 150,000) = 4,620,000 pkg + 17,000 extra = 4,637,000
        val expectedC1Pkg = 4_620_000L
        val expectedC1Bill = expectedC1Pkg + 17_000L
        assertEquals(expectedC1Pkg, c1Total.totalPackageRevenuePoisha)
        assertEquals(expectedC1Bill, c1Total.totalBillPoisha)
        assertEquals(0L, c1Total.remainingDuePoisha)
        assertEquals(5_305_000L - expectedC1Bill, c1Total.advanceCreditPoisha)

        // c2 closed on 2027-02-15 -> Jan full (300,000) + Feb closure 15/30 days (150,000) = 450,000
        val expectedC2Pkg = 300_000L + BillingCalculator.calculateCumulativePackagePoisha(
            300_000L,
            15,
            BillingCalculator.MONTHLY_PACKAGE_DIVISOR
        )
        assertEquals(expectedC2Pkg, c2Total.totalPackageRevenuePoisha)
        assertEquals(expectedC2Pkg, c2Total.remainingDuePoisha)
        assertEquals(0L, c2Total.advanceCreditPoisha)

        // All Time totals must not subtract c1's advance credit from c2's unpaid due
        assertEquals(expectedC2Pkg, summary.totalOutstandingDuesPoisha)
        assertEquals(5_305_000L - expectedC1Bill, summary.totalAdvanceCreditsPoisha)
        assertEquals(expectedC1Pkg + expectedC2Pkg, summary.totalPackageRevenuePoisha)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun topAppBar_placesAllTimeChipBesideNotificationAndRendersLaunchMonthWithOlderMonth() {
        val cust = customer(id = "c1", name = "Amina Begum", mealStart = "2026-12-01")
        var periodState by mutableStateOf<DashboardPeriod>(DashboardPeriod.SelectedMonth(2026, 12))

        composeRule.setContent {
            MessManagerTheme {
                val data = AdminDashboardData(
                    customers = listOf(cust),
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    extraFoodEntries = listOf(
                        ExtraFoodEntry(
                            id = "e1",
                            customerId = "c1",
                            billingMonth = "2026-12",
                            entryDate = "2026-12-10",
                            foodName = "Roast",
                            quantity = 1,
                            unitPricePoisha = 15_000L,
                            totalPricePoisha = 15_000L,
                            status = "recorded"
                        )
                    ),
                    selectedMonth = (periodState as? DashboardPeriod.SelectedMonth)?.billingMonth ?: "2026-12",
                    dashboardPeriod = periodState,
                    referenceTodayDate = "2026-12-18"
                )
                androidx.compose.material3.Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Dashboard") },
                            actions = {
                                IconButton(
                                    onClick = {},
                                    modifier = Modifier.testTag("admin_notifications_button")
                                ) {
                                    Icon(Icons.Outlined.Notifications, contentDescription = "Notifications")
                                }
                            },
                            modifier = Modifier.testTag("test_admin_top_bar")
                        )
                    }
                ) { _ ->
                    AdminDashboardOverview(
                        data = data,
                        isBangla = false,
                        isBusy = false,
                        onSelectMonth = { m ->
                            periodState = DashboardPeriod.SelectedMonth.fromBillingMonth(m) ?: periodState
                        },
                        onReturnToCurrentMonth = {
                            periodState = DashboardPeriod.SelectedMonth(2026, 12)
                        },
                        onSelectAllTime = {
                            periodState = DashboardPeriod.AllTime
                        },
                        onNavigate = {},
                        onReviewAbsence = { _, _ -> },
                        onOpenCustomerDetail = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("admin_dashboard_all_time_button").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("admin_notifications_button").assertIsDisplayed()
        // Launch month Dec 2026 -> December / 2026 + Older Month (never "More Back")
        composeRule.onNodeWithTag("dashboard_month_chip_2026-12").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_older_month_button").assertIsDisplayed()
        composeRule.onAllNodesWithText("More Back", substring = true).assertCountEquals(0)
        composeRule.onNodeWithTag("dashboard_month_chip_2027-01").assertDoesNotExist()

        // Tap All Time
        composeRule.onNodeWithTag("admin_dashboard_all_time_button").performClick()
        composeRule.waitForIdle()
        assertEquals(DashboardPeriod.AllTime, periodState)
        composeRule.onNodeWithTag("dashboard_selected_month_label").assertTextContains("All Time Overview")
        composeRule.onNodeWithTag("dashboard_return_current_month_button").assertIsDisplayed()

        // Tap Month chip exits All Time mode
        composeRule.onNodeWithTag("dashboard_month_chip_2026-12").performClick()
        composeRule.waitForIdle()
        assertEquals(DashboardPeriod.SelectedMonth(2026, 12), periodState)
        composeRule.onNodeWithTag("dashboard_selected_month_label").assertTextContains("December 2026")
    }

    @Test
    fun sixteenMonthsAndFiveYears_olderMonthDialogListsExactArchivedRangeAndHandlesRapidSwitching() {
        val cust = customer(id = "c1", name = "Sadia Islam", pkgPrice = 300_000L, mealStart = "2026-12-01")
        val deposits = listOf(SecurityDeposit(id = "c1", customerId = "c1", originalAmountPoisha = 200_000L, remainingAmountPoisha = 200_000L))
        val refunds = listOf(RefundRecord(id = "r1", customerId = "c1", refundType = "security_deposit", amountPoisha = 50_000L))
        val payments = listOf(
            PaymentRecord(id = "p_old", customerId = "c1", billingMonth = "2026-12", amountPoisha = 120_000L, paymentType = "partial", paymentDate = "2026-12-20", status = "verified"),
            PaymentRecord(id = "p_mid", customerId = "c1", billingMonth = "2027-08", amountPoisha = 180_000L, paymentType = "partial", paymentDate = "2027-08-15", status = "verified"),
            PaymentRecord(id = "p_recent", customerId = "c1", billingMonth = "2031-11", amountPoisha = 300_000L, paymentType = "full", paymentDate = "2031-11-15", status = "verified"),
            PaymentRecord(id = "p_dep", customerId = "c1", billingMonth = "2026-12", amountPoisha = 200_000L, paymentType = "security_deposit", paymentDate = "2026-12-01", status = "verified")
        )
        // 61 elapsed months: 2026-12 .. 2031-12
        var periodState by mutableStateOf<DashboardPeriod>(DashboardPeriod.SelectedMonth(2031, 12))

        composeRule.setContent {
            MessManagerTheme {
                val data = AdminDashboardData(
                    customers = listOf(cust),
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    payments = payments,
                    securityDeposits = deposits,
                    refunds = refunds,
                    settings = MessSettings(accountingStartMonth = "2026-12"),
                    selectedMonth = (periodState as? DashboardPeriod.SelectedMonth)?.billingMonth ?: "2031-12",
                    dashboardPeriod = periodState,
                    referenceTodayDate = "2031-12-18"
                )
                AdminDashboardOverview(
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onSelectMonth = { m ->
                        periodState = DashboardPeriod.SelectedMonth.fromBillingMonth(m) ?: periodState
                    },
                    onReturnToCurrentMonth = {
                        periodState = DashboardPeriod.SelectedMonth(2031, 12)
                    },
                    onNavigate = {},
                    onReviewAbsence = { _, _ -> },
                    onOpenCustomerDetail = {}
                )
            }
        }

        // Scroll horizontally to Older Month button & open picker
        composeRule.onNodeWithTag("admin_dashboard_month_selector")
            .performScrollToNode(hasTestTag("dashboard_older_month_button"))
        composeRule.onNodeWithTag("dashboard_older_month_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("older_month_selector_dialog").assertIsDisplayed()
        // Most recent archived month (2030-12) is at top, future 2032-01 and pre-start 2026-11 do not exist
        composeRule.onNodeWithTag("older_month_option_2030-12").assertIsDisplayed()
        composeRule.onNodeWithTag("older_month_option_2032-01").assertDoesNotExist()
        composeRule.onNodeWithTag("older_month_option_2026-11").assertDoesNotExist()

        // Select historical month 2030-12
        composeRule.onNodeWithTag("older_month_option_2030-12").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("older_month_selector_dialog").assertDoesNotExist()
        assertEquals(DashboardPeriod.SelectedMonth(2030, 12), periodState)
        composeRule.onNodeWithTag("dashboard_selected_month_label").assertTextContains("December 2030")
        composeRule.onNodeWithTag("dashboard_return_current_month_button").assertIsDisplayed()

        // Return to Current Month button resets back to 2031-12
        composeRule.onNodeWithTag("dashboard_return_current_month_button").performClick()
        composeRule.waitForIdle()
        assertEquals(DashboardPeriod.SelectedMonth(2031, 12), periodState)
        composeRule.onNodeWithTag("dashboard_selected_month_label").assertTextContains("December 2031")

        // Switch to All Time -> verifies multi-year food payments (1200 + 1800 + 3000 = ৳6,000, excluding ৳2,000 deposit)
        periodState = DashboardPeriod.AllTime
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_kpi_food_payments").assertTextContains("৳6,000", substring = true)

        // Rapid switching check
        periodState = DashboardPeriod.SelectedMonth(2027, 8)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_kpi_food_payments").assertTextContains("৳1,800", substring = true)
        periodState = DashboardPeriod.AllTime
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_kpi_food_payments").assertTextContains("৳6,000", substring = true)
    }
}
