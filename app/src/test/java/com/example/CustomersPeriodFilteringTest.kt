package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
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
import com.example.ui.admin.AdminCustomerDetailScreen
import com.example.ui.admin.AdminCustomersScreen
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
class CustomersPeriodFilteringTest {

    @get:Rule
    val composeRule = androidx.compose.ui.test.junit4.createComposeRule()

    private fun customer(
        id: String,
        name: String,
        phone: String = "+8801700000000",
        pkgName: String = "3 Meals Per Day",
        pkgPrice: Long = 300_000L,
        mealStart: String = "2026-12-01",
        joiningDate: String = mealStart,
        leavingDate: String = "",
        status: String = "active",
        deposit: Long = 0L
    ) = CustomerProfile(
        id = id,
        userId = id,
        fullName = name,
        phone = phone,
        packageId = if (pkgPrice > 0L) "pkg_3m" else "",
        packageName = pkgName,
        packagePricePoisha = pkgPrice,
        mealsPerDay = 3L,
        joiningDate = joiningDate,
        mealStartingDate = mealStart,
        leavingDate = leavingDate,
        securityDepositPoisha = deposit,
        status = status
    )

    private val defaultPackages = listOf(
        MealPackage(id = "pkg_3m", name = "3 Meals Per Day", pricePoisha = 300_000L, mealsPerDay = 3L),
        MealPackage(id = "pkg_2m", name = "2 Meals", pricePoisha = 220_000L, mealsPerDay = 2L)
    )

    @Test
    fun scenario1_to_7_eligibilityRules_excludeDepositOnlyProfileOnlyAndFutureRecords() {
        // c_dec_closed: Closed at end of Dec 2026 -> eligible in Dec 2026 & All Time, NOT Jan 2027
        val cDecClosed = customer(
            id = "c_dec_closed",
            name = "Dec Closed Member",
            mealStart = "2026-12-01",
            leavingDate = "2026-12-20",
            status = "closed"
        )
        // c_jan_extra: Inactive/package 0 in Jan 2027, but has an extra food charge in Jan 2027
        val cJanExtra = customer(
            id = "c_jan_extra",
            name = "Jan Extra Member",
            pkgName = "",
            pkgPrice = 0L,
            mealStart = "2027-01-01",
            status = "inactive"
        )
        val janExtraEntry = ExtraFoodEntry(
            id = "ef_jan",
            customerId = "c_jan_extra",
            billingMonth = "2027-01",
            entryDate = "2027-01-12",
            mealType = "lunch",
            foodName = "Beef Curry",
            quantity = 1,
            unitPricePoisha = 20_000L,
            totalPricePoisha = 20_000L,
            status = "recorded"
        )
        // c_multi: Active from Dec 2026 onward -> eligible in Dec, Jan, Feb & All Time
        val cMulti = customer(
            id = "c_multi",
            name = "Multi Month Active",
            mealStart = "2026-12-01",
            status = "active"
        )
        // c_refund_jan: Pending customer with a verified non-deposit food refund in Jan 2027 -> eligible in Jan & All Time
        val cRefundJan = customer(
            id = "c_refund_jan",
            name = "Jan Refund Pending",
            pkgName = "",
            pkgPrice = 0L,
            mealStart = "2027-01-05",
            status = "pending"
        )
        val janFoodRefund = RefundRecord(
            id = "ref_jan",
            customerId = "c_refund_jan",
            customerName = "Jan Refund Pending",
            billingMonth = "2027-01",
            amountPoisha = 15_000L,
            refundType = "food_credit_refund",
            refundDate = "2027-01-18"
        )
        // c_deposit_only: Verified Security Deposit + SecurityDeposit record, NO food accounting -> NEVER eligible
        val cDepositOnly = customer(
            id = "c_deposit_only",
            name = "Deposit Only Person",
            pkgName = "",
            pkgPrice = 0L,
            mealStart = "2026-12-01",
            status = "active",
            deposit = 500_000L
        )
        val depositPayment = PaymentRecord(
            id = "p_dep",
            customerId = "c_deposit_only",
            billingMonth = "2026-12",
            amountPoisha = 500_000L,
            paymentType = "security_deposit",
            paymentDate = "2026-12-01",
            status = "verified"
        )
        val depositRecord = SecurityDeposit(
            id = "sd_dep",
            customerId = "c_deposit_only",
            originalAmountPoisha = 500_000L,
            remainingAmountPoisha = 500_000L
        )
        // c_profile_only: Registered profile / pending with mealStartingDate only -> NEVER eligible
        val cProfileOnly = customer(
            id = "c_profile_only",
            name = "Profile Only Person",
            pkgName = "",
            pkgPrice = 0L,
            mealStart = "2026-12-10",
            status = "pending"
        )
        // c_rejected_no_records: Rejected account with NO food records -> NEVER eligible
        val cRejected = customer(
            id = "c_rejected",
            name = "Rejected No History",
            pkgName = "3 Meals Per Day",
            pkgPrice = 300_000L,
            mealStart = "2026-12-01",
            status = "rejected"
        )
        // c_future_only: Starts in March 2027 when referenceTodayDate is 2027-01-20 -> NEVER eligible in Jan or All Time
        val cFutureOnly = customer(
            id = "c_future_only",
            name = "Future Starter",
            mealStart = "2027-03-01",
            status = "active"
        )

        val allCustomers = listOf(
            cDecClosed,
            cJanExtra,
            cMulti,
            cRefundJan,
            cDepositOnly,
            cProfileOnly,
            cRejected,
            cFutureOnly
        )

        val decData = AdminDashboardData(
            customers = allCustomers,
            packages = defaultPackages,
            extraFoodEntries = listOf(janExtraEntry),
            payments = listOf(depositPayment),
            securityDeposits = listOf(depositRecord),
            refunds = listOf(janFoodRefund),
            settings = MessSettings(accountingStartMonth = "2026-12"),
            selectedMonth = "2026-12",
            dashboardPeriod = DashboardPeriod.SelectedMonth(2026, 12),
            referenceTodayDate = "2027-01-20"
        )
        val decIds = decData.customersForActivePeriod.map { it.id }.toSet()
        assertEquals(setOf("c_dec_closed", "c_multi"), decIds)

        val janData = decData.copy(
            selectedMonth = "2027-01",
            dashboardPeriod = DashboardPeriod.SelectedMonth(2027, 1)
        )
        val janIds = janData.customersForActivePeriod.map { it.id }.toSet()
        assertEquals(setOf("c_multi", "c_jan_extra", "c_refund_jan"), janIds)
        assertFalse("c_dec_closed" in janIds)

        val allTimeData = decData.copy(
            selectedMonth = "2027-01",
            dashboardPeriod = DashboardPeriod.AllTime
        )
        val allTimeIds = allTimeData.customersForActivePeriod.map { it.id }.toSet()
        assertEquals(setOf("c_dec_closed", "c_multi", "c_jan_extra", "c_refund_jan"), allTimeIds)
        assertFalse("c_deposit_only" in allTimeIds)
        assertFalse("c_profile_only" in allTimeIds)
        assertFalse("c_rejected" in allTimeIds)
        assertFalse("c_future_only" in allTimeIds)
    }

    @Test
    fun scenario8_historicalMonthPreservesSnapshotPackageAndAmountsOnCustomerCard() {
        // Customer currently had package changed to "2 Meals" in Jan 2027,
        // while Dec 2026 locked BillingCycle snapshot holds "3 Meals Per Day" and verified totals.
        val modifiedProfile = customer(
            id = "c_snap",
            name = "Snapshot Customer",
            pkgName = "2 Meals",
            pkgPrice = 220_000L,
            mealStart = "2026-12-01",
            status = "active"
        )
        val decCycle = BillingCycle(
            id = "c_snap_2026-12",
            customerId = "c_snap",
            billingMonth = "2026-12",
            packageId = "pkg_3m",
            packageName = "3 Meals Per Day",
            packagePricePoisha = 300_000L,
            extraFoodTotalPoisha = 40_000L,
            finalBillPoisha = 340_000L,
            totalPaidPoisha = 200_000L,
            remainingDuePoisha = 140_000L,
            status = "partial",
            locked = true
        )
        val data = AdminDashboardData(
            customers = listOf(modifiedProfile),
            packages = defaultPackages,
            billingCycles = listOf(decCycle),
            settings = MessSettings(accountingStartMonth = "2026-12"),
            selectedMonth = "2026-12",
            dashboardPeriod = DashboardPeriod.SelectedMonth(2026, 12),
            referenceTodayDate = "2027-01-15"
        )

        composeRule.setContent {
            MessManagerTheme {
                AdminCustomersScreen(
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onOpenCustomerDetail = {}
                )
            }
        }

        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_snap"))
        composeRule.onNodeWithTag("customer_card_package_c_snap", useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(hasAnyChild(hasText("3 Meals Per Day")))
        composeRule.onNodeWithTag("customer_card_due_c_snap", useUnmergedTree = true)
            .assertTextContains("1,400", substring = true)
        composeRule.onNodeWithTag("customer_card_extras_c_snap", useUnmergedTree = true)
            .assertTextContains("400", substring = true)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun scenario9_10_11_12_13_olderMonthDialogSearchChipCountsEmptyStateAndRapidSwitch() {
        // Multi-year dataset from 2026-12 through 2031-12 (61 months -> 12 visible + Older Month button).
        val dec2026Only = customer(
            id = "c_2026_only",
            name = "Legacy Dec Member",
            mealStart = "2026-12-01",
            leavingDate = "2026-12-25",
            status = "closed"
        )
        val current2031Active = customer(
            id = "c_2031_active",
            name = "Current Active Member",
            mealStart = "2031-11-01",
            status = "active"
        )
        val current2031Inactive = customer(
            id = "c_2031_inactive",
            name = "Current Inactive Member",
            pkgName = "",
            pkgPrice = 0L,
            mealStart = "2031-12-01",
            status = "inactive"
        )
        val dec2031ExtraForInactive = ExtraFoodEntry(
            id = "ef_2031",
            customerId = "c_2031_inactive",
            billingMonth = "2031-12",
            entryDate = "2031-12-10",
            mealType = "dinner",
            foodName = "Chicken Roast",
            quantity = 1,
            unitPricePoisha = 25_000L,
            totalPricePoisha = 25_000L,
            status = "recorded"
        )
        // Profile-only customer who must never be counted in filter chips or shown
        val unbilledPending = customer(
            id = "c_unbilled_pending",
            name = "Unbilled Pending Profile",
            pkgName = "",
            pkgPrice = 0L,
            mealStart = "2031-12-01",
            status = "pending"
        )
        // Absence-only customer in Dec 2026
        val decAbsenceOnly = customer(
            id = "c_abs_2026",
            name = "Absence Dec Inactive",
            pkgName = "",
            pkgPrice = 0L,
            mealStart = "2026-12-01",
            status = "inactive"
        )
        val approvedDecAbsence = AbsenceRequest(
            id = "abs_dec",
            customerId = "c_abs_2026",
            customerName = "Absence Dec Inactive",
            startDate = "2026-12-05",
            endDate = "2026-12-07",
            billingMonth = "2026-12",
            daysCount = 3,
            status = "approved"
        )

        var selectedMonthState by mutableStateOf("2031-12")
        var isAllTimeState by mutableStateOf(false)
        var addFabClickedCount by mutableStateOf(0)

        composeRule.setContent {
            MessManagerTheme {
                val period = if (isAllTimeState) {
                    DashboardPeriod.AllTime
                } else {
                    DashboardPeriod.SelectedMonth.fromBillingMonth(selectedMonthState)
                }
                val data = AdminDashboardData(
                    customers = listOf(dec2026Only, current2031Active, current2031Inactive, unbilledPending, decAbsenceOnly),
                    packages = defaultPackages,
                    extraFoodEntries = listOf(dec2031ExtraForInactive),
                    absenceRequests = listOf(approvedDecAbsence),
                    settings = MessSettings(accountingStartMonth = "2026-12"),
                    selectedMonth = selectedMonthState,
                    dashboardPeriod = period,
                    referenceTodayDate = "2031-12-18"
                )
                AdminCustomersScreen(
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onOpenCustomerDetail = { addFabClickedCount++ },
                    onSelectMonth = { m ->
                        isAllTimeState = false
                        selectedMonthState = m
                    },
                    onReturnToCurrentMonth = {
                        isAllTimeState = false
                        selectedMonthState = "2031-12"
                    },
                    onSelectAllTime = { isAllTimeState = true }
                )
            }
        }

        // Task #9 + Period filtering: Dec 2031 shows 2 eligible customers (1 Active, 1 Inactive) PLUS unbilledPending always surfaced for admin approval/search.
        composeRule.onNodeWithTag("customer_filter_all").assertTextContains("All (3)")
        composeRule.onNodeWithTag("customer_filter_active").assertTextContains("Active (1)")
        composeRule.onNodeWithTag("customer_filter_inactive").assertTextContains("Inactive (1)")
        composeRule.onNodeWithTag("customer_filter_pending").assertTextContains("Pending (1)")

        // Scenario 9: "Older Month" label (never "More Back") + no future month 2032-01
        composeRule.onNodeWithTag("customers_month_selector")
            .performScrollToNode(hasTestTag("dashboard_older_month_button"))
        composeRule.onNodeWithTag("dashboard_older_month_button").assertIsDisplayed()
        composeRule.onNodeWithText("Older Month", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("More Back", substring = true).assertCountEquals(0)
        composeRule.onNodeWithTag("dashboard_month_chip_2032-01").assertDoesNotExist()

        // Open Older Month dialog -> pick 2026-12 (historical month with closed + absence-only customers, plus always-visible pending request)
        composeRule.onNodeWithTag("dashboard_older_month_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("older_month_selector_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("older_month_dialog_list")
            .performScrollToNode(hasTestTag("older_month_option_2026-12"))
        composeRule.onNodeWithTag("older_month_option_2026-12").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("customer_filter_all").assertTextContains("All (3)")
        composeRule.onNodeWithTag("customer_filter_closed").assertTextContains("Closed (1)")
        composeRule.onNodeWithTag("customer_filter_inactive").assertTextContains("Inactive (1)")
        composeRule.onNodeWithTag("customer_filter_pending").assertTextContains("Pending (1)")
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_2026_only"))
        composeRule.onNodeWithTag("customer_card_c_2026_only").assertIsDisplayed()
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_abs_2026"))
        composeRule.onNodeWithTag("customer_card_c_abs_2026").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_card_c_2031_active").assertDoesNotExist()

        isAllTimeState = true
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_selected_month_label").assertTextContains("All Time Overview")
        composeRule.onNodeWithTag("customer_filter_all").assertTextContains("All (5)")
        composeRule.onNodeWithTag("customer_filter_active").assertTextContains("Active (1)")
        composeRule.onNodeWithTag("customer_filter_inactive").assertTextContains("Inactive (2)")
        composeRule.onNodeWithTag("customer_filter_closed").assertTextContains("Closed (1)")
        composeRule.onNodeWithTag("customer_filter_pending").assertTextContains("Pending (1)")
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_unbilled_pending"))
        composeRule.onNodeWithTag("customer_card_c_unbilled_pending").assertIsDisplayed()

        // Search inside All Time narrows both list and chip counts (also verifies searching pending by name)
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customers_search_input"))
        composeRule.onNodeWithTag("customers_search_input").performTextInput("Unbilled")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_filter_all").assertTextContains("All (1)")
        composeRule.onNodeWithTag("customer_filter_pending").assertTextContains("Pending (1)")
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_unbilled_pending"))
        composeRule.onNodeWithTag("customer_card_c_unbilled_pending").assertIsDisplayed()

        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customers_search_input"))
        composeRule.onNodeWithTag("customers_search_input").performTextClearance()
        composeRule.onNodeWithTag("customers_search_input").performTextInput("Legacy")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_filter_all").assertTextContains("All (1)")
        composeRule.onNodeWithTag("customer_filter_closed").assertTextContains("Closed (1)")
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_2026_only"))
        composeRule.onNodeWithTag("customer_card_c_2026_only").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_card_c_2031_active").assertDoesNotExist()

        // Clear search and test status chip filtering
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customers_search_input"))
        composeRule.onNodeWithTag("customers_search_input").performTextClearance()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_filter_inactive").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_2031_inactive"))
        composeRule.onNodeWithTag("customer_card_c_2031_inactive").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_card_c_2031_active").assertDoesNotExist()
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_filter_all"))
        composeRule.onNodeWithTag("customer_filter_all").performClick()
        composeRule.waitForIdle()
        // Scenario 12: Rapid month switching + Return to Current Month settles cleanly on 2031-12
        selectedMonthState = "2031-10"
        isAllTimeState = false
        composeRule.waitForIdle()
        selectedMonthState = "2031-11"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_return_current_month_button").performClick()
        composeRule.waitForIdle()

        assertEquals("2031-12", selectedMonthState)
        assertFalse(isAllTimeState)
        composeRule.onNodeWithTag("dashboard_selected_month_label").assertTextContains("December 2031")
        composeRule.onNodeWithTag("add_customer_fab").assertIsDisplayed()
    }

    @Test
    fun scenario13_emptyPeriodStateShowsEmptyCardAndQuickSwitchButtons() {
        val currentActive = customer(
            id = "c_2031_active",
            name = "Current Active Member",
            mealStart = "2031-11-01",
            status = "active"
        )
        var selectedMonthState by mutableStateOf("2031-12")
        var isAllTimeState by mutableStateOf(false)

        composeRule.setContent {
            MessManagerTheme {
                val period = if (isAllTimeState) {
                    DashboardPeriod.AllTime
                } else {
                    DashboardPeriod.SelectedMonth.fromBillingMonth(selectedMonthState)
                }
                val data = AdminDashboardData(
                    customers = listOf(currentActive),
                    packages = defaultPackages,
                    settings = MessSettings(accountingStartMonth = "2026-12"),
                    selectedMonth = selectedMonthState,
                    dashboardPeriod = period,
                    referenceTodayDate = "2031-12-18"
                )
                AdminCustomersScreen(
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onOpenCustomerDetail = {},
                    onSelectMonth = { m ->
                        isAllTimeState = false
                        selectedMonthState = m
                    },
                    onReturnToCurrentMonth = {
                        isAllTimeState = false
                        selectedMonthState = "2031-12"
                    },
                    onSelectAllTime = { isAllTimeState = true }
                )
            }
        }

        composeRule.onNodeWithTag("customers_month_selector")
            .performScrollToNode(hasTestTag("dashboard_older_month_button"))
        composeRule.onNodeWithTag("dashboard_older_month_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("older_month_dialog_list")
            .performScrollToNode(hasTestTag("older_month_option_2028-05"))
        composeRule.onNodeWithTag("older_month_option_2028-05").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customers_empty_period_state"))
        composeRule.onNodeWithTag("customers_empty_period_state").assertIsDisplayed()
        composeRule.onNodeWithText("No customers have accounting records for May 2028.", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("customer_card_c_2031_active").assertDoesNotExist()
        composeRule.onNodeWithTag("customers_empty_switch_all_time")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("customers_empty_switch_current_month")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun scenario14_clickingCustomerOpensCustomerDetailOnSelectedHistoricalOrLatestMonthAndShowsAddFabDialog() {
        val cHist = customer(
            id = "c_detail_hist",
            name = "Tariq Hasan",
            pkgName = "2 Meals",
            pkgPrice = 220_000L,
            mealStart = "2026-10-01",
            status = "active"
        )
        val octPayment = PaymentRecord(
            id = "p_oct",
            customerId = "c_detail_hist",
            billingMonth = "2026-10",
            amountPoisha = 220_000L,
            paymentType = "monthly_bill",
            paymentDate = "2026-10-10",
            status = "verified"
        )
        var selectedCustomerId by mutableStateOf<String?>(null)
        var isAllTimeState by mutableStateOf(false)
        var selectedMonthState by mutableStateOf("2026-10")

        composeRule.setContent {
            MessManagerTheme {
                val period = if (isAllTimeState) {
                    DashboardPeriod.AllTime
                } else {
                    DashboardPeriod.SelectedMonth.fromBillingMonth(selectedMonthState)
                }
                val data = AdminDashboardData(
                    customers = listOf(cHist),
                    packages = defaultPackages,
                    payments = listOf(octPayment),
                    settings = MessSettings(accountingStartMonth = "2026-10"),
                    selectedMonth = selectedMonthState,
                    dashboardPeriod = period,
                    referenceTodayDate = "2027-01-15"
                )
                if (selectedCustomerId == null) {
                    AdminCustomersScreen(
                        data = data,
                        isBangla = false,
                        isBusy = false,
                        onOpenCustomerDetail = { selectedCustomerId = it },
                        onSelectMonth = { m ->
                            isAllTimeState = false
                            selectedMonthState = m
                        },
                        onReturnToCurrentMonth = {
                            isAllTimeState = false
                            selectedMonthState = "2027-01"
                        },
                        onSelectAllTime = { isAllTimeState = true }
                    )
                } else {
                    AdminCustomerDetailScreen(
                        customer = cHist,
                        data = data,
                        isBangla = false,
                        isBusy = false,
                        onBack = { selectedCustomerId = null }
                    )
                }
            }
        }

        // Open customer while viewing historical Oct 2026 -> Detail screen opens directly on Oct 2026 with historical banner
        composeRule.onNodeWithTag("customer_card_c_detail_hist").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_customer_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_detail_historical_period_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Viewing Historical Month: October 2026", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("customer_detail_month_chip_2026-10").assertIsDisplayed()

        // Go back, switch to All Time, and reopen customer -> defaults to latest active month (Jan 2027, no historical banner)
        composeRule.onNodeWithTag("customer_detail_back_button").performClick()
        composeRule.waitForIdle()
        isAllTimeState = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_card_c_detail_hist").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_customer_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_detail_historical_period_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("customer_detail_month_chip_2027-01").assertIsDisplayed()
        composeRule.onNodeWithText("2 Meals • January 2027", substring = true).assertIsDisplayed()

        // Go back and verify Add Customer FAB opens dialog
        composeRule.onNodeWithTag("customer_detail_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_customer_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Add Customer", substring = true).assertIsDisplayed()
    }
}
