package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.example.data.model.AbsenceRequest
import com.example.data.model.CustomerProfile
import com.example.data.model.DashboardPeriod
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.MealPackage
import com.example.data.model.MessSettings
import com.example.data.model.PaymentRecord
import com.example.ui.admin.AdminCustomersScreen
import com.example.ui.admin.AdminDashboardAllTimeChip
import com.example.ui.admin.AdminDashboardOverview
import com.example.ui.admin.AdminSection
import com.example.ui.customer.CustomerBillsScreen
import com.example.ui.customer.CustomerHistoryScreen
import com.example.ui.customer.CustomerHomeScreen
import com.example.ui.customer.SubmitAbsenceDialog
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.CustomerDashboardData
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
class DashboardUxAndAbsenceLimitTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createComposeRule() = androidx.compose.ui.test.junit4.createComposeRule()

    private fun activeCustomer(
        id: String = "c1",
        name: String = "Tariq Hasan",
        pkgPrice: Long = 300_000L,
        mealStart: String = "2026-12-01"
    ) = CustomerProfile(
        id = id,
        userId = id,
        fullName = name,
        phone = "+8801711000001",
        packageId = "pkg_3m",
        packageName = "3 Meals",
        packagePricePoisha = pkgPrice,
        mealsPerDay = 3L,
        joiningDate = mealStart,
        mealStartingDate = mealStart,
        initialAdvanceCompleted = true,
        status = "active"
    )

    private fun absence(
        id: String,
        start: String,
        end: String,
        days: Long,
        status: String,
        customerId: String = "c1"
    ) = AbsenceRequest(
        id = id,
        userId = customerId,
        customerId = customerId,
        customerName = "Tariq Hasan",
        billingMonth = start.take(7),
        startDate = start,
        endDate = end,
        daysCount = days,
        absenceType = "full_day",
        mealsSkippedCount = days * 3L,
        status = status
    )

    @Test
    fun adminDashboard_groupsAbsentRequestsIntoSingleSummaryCardAndReactsDynamically() {
        val pendingCust = activeCustomer(id = "c_pend", name = "Pending User").copy(status = "pending")
        val fiveAbsences = (1..5).map { idx ->
            absence(
                id = "abs_$idx",
                start = "2026-12-0$idx",
                end = "2026-12-0$idx",
                days = 1L,
                status = "pending"
            )
        }
        var currentAbsences by mutableStateOf(fiveAbsences)
        var navigatedSection by mutableStateOf<AdminSection?>(null)

        composeRule.setContent {
            MessManagerTheme {
                val data = AdminDashboardData(
                    customers = listOf(activeCustomer(), pendingCust),
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    absenceRequests = currentAbsences,
                    selectedMonth = "2026-12",
                    dashboardPeriod = DashboardPeriod.SelectedMonth(2026, 12),
                    referenceTodayDate = "2026-12-18"
                )
                AdminDashboardOverview(
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onSelectMonth = {},
                    onReturnToCurrentMonth = {},
                    onNavigate = { navigatedSection = it },
                    onReviewAbsence = { _, _ -> },
                    onOpenCustomerDetail = {}
                )
            }
        }

        // Individual absent request cards must never appear
        composeRule.onNodeWithTag("dashboard_absent_request_abs_1").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard_absent_request_abs_5").assertDoesNotExist()

        // Single summary card displays 5 pending requests and navigates to ABSENCES on click
        composeRule.onNodeWithTag("dashboard_absent_requests_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_absent_requests_summary_card")
            .assertTextContains("Absent Requests", substring = true)
        composeRule.onNodeWithTag("dashboard_absent_requests_summary_card")
            .assertTextContains("5 Pending Requests", substring = true)

        composeRule.onNodeWithTag("dashboard_absent_requests_summary_card").performClick()
        assertEquals(AdminSection.ABSENCES, navigatedSection)

        // Reduce to 1 pending request -> singular label
        currentAbsences = listOf(fiveAbsences.first())
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_absent_requests_summary_card")
            .assertTextContains("1 Pending Request", substring = true)

        // Approve all -> summary card disappears cleanly
        currentAbsences = listOf(fiveAbsences.first().copy(status = "approved"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_absent_requests_summary_card").assertDoesNotExist()
    }

    @Test
    fun adminDashboard_reorganizesCardsInExactOrderDesignsHeroDueAndUsesFullMonthNames() {
        val pendingCust = activeCustomer(id = "c_pend", name = "Pending User").copy(status = "pending")
        val pendingAbs = absence(id = "abs_1", start = "2026-12-05", end = "2026-12-05", days = 1L, status = "pending")

        composeRule.setContent {
            MessManagerTheme {
                val data = AdminDashboardData(
                    customers = listOf(activeCustomer(), pendingCust),
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    absenceRequests = listOf(pendingAbs),
                    payments = listOf(
                        PaymentRecord(
                            id = "pay_v",
                            customerId = "c1",
                            billingMonth = "2026-12",
                            amountPoisha = 100_000L,
                            paymentType = "partial",
                            paymentDate = "2026-12-10",
                            status = "verified"
                        ),
                        PaymentRecord(
                            id = "pay_p",
                            customerId = "c1",
                            billingMonth = "2026-12",
                            amountPoisha = 50_000L,
                            paymentType = "partial",
                            paymentDate = "2026-12-11",
                            status = "pending"
                        )
                    ),
                    selectedMonth = "2026-12",
                    dashboardPeriod = DashboardPeriod.SelectedMonth(2026, 12),
                    referenceTodayDate = "2026-12-18"
                )
                AdminDashboardOverview(
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onSelectMonth = {},
                    onReturnToCurrentMonth = {},
                    onNavigate = {},
                    onReviewAbsence = { _, _ -> },
                    onOpenCustomerDetail = {}
                )
            }
        }

        // Full single-line month format ("December 2026", never abbreviated "Dec 2026")
        composeRule.onNodeWithTag("dashboard_month_chip_2026-12")
            .assertIsDisplayed()
            .assertTextContains("December 2026", substring = false)
        composeRule.onAllNodesWithText("Dec 2026", substring = true).assertCountEquals(0)

        // Pending Payments summary card must be completely removed from Admin Dashboard
        composeRule.onNodeWithTag("dashboard_kpi_pending_payments").assertDoesNotExist()
        composeRule.onAllNodesWithText("Pending Payments", substring = true).assertCountEquals(0)

        // Verify strict top-to-bottom section ordering:
        // 1. Active Calendar Month Ledger Card
        // 2. Customers Pending Approval Card
        // 3. Dynamic Absent Requests Summary Card
        // 4. Outstanding Due Card
        // 5. Remaining 2x2 Summary Cards
        val listBounds = composeRule.onNodeWithTag("admin_dashboard_overview").getBoundsInRoot()
        val activeMonthBounds = composeRule.onNodeWithTag("dashboard_active_period_card").getBoundsInRoot()
        val pendCustBounds = composeRule.onNodeWithTag("dashboard_pending_customers_summary_card").getBoundsInRoot()
        val absCardBounds = composeRule.onNodeWithTag("dashboard_absent_requests_summary_card").getBoundsInRoot()
        assertTrue(activeMonthBounds.top < pendCustBounds.top)
        assertTrue(pendCustBounds.top < absCardBounds.top)

        composeRule.onNodeWithTag("admin_dashboard_overview")
            .performScrollToNode(hasTestTag("dashboard_kpi_outstanding_dues"))
        val absAfterScrollBounds = composeRule.onNodeWithTag("dashboard_absent_requests_summary_card").getBoundsInRoot()
        val duesBounds = composeRule.onNodeWithTag("dashboard_kpi_outstanding_dues").getBoundsInRoot()
        assertTrue(absAfterScrollBounds.top < duesBounds.top)

        // Redesigned Outstanding Due hero card matches Customer Remaining Outstanding Due hero design with Admin aggregates
        composeRule.onNodeWithTag("dashboard_kpi_outstanding_dues")
            .assertTextContains("Outstanding Due", substring = true)
        composeRule.onNodeWithTag("admin_hero_due_value", useUnmergedTree = true)
            .assertTextContains("৳800", substring = true) // 18 eligible days * ৳100 = ৳1,800 bill - ৳1,000 verified paid = ৳800 due
        composeRule.onNodeWithTag("admin_hero_total_bill", useUnmergedTree = true)
            .assertTextContains("Total Bill: ৳1,800", substring = true)
        composeRule.onNodeWithTag("admin_hero_total_paid", useUnmergedTree = true)
            .assertTextContains("Paid: ৳1,000", substring = true)

        composeRule.onNodeWithTag("admin_dashboard_overview")
            .performScrollToNode(hasTestTag("dashboard_kpi_extra_food"))
        val activeCustomersBounds = composeRule.onNodeWithTag("dashboard_kpi_active_customers").getBoundsInRoot()
        val packageRevBounds = composeRule.onNodeWithTag("dashboard_kpi_package_revenue").getBoundsInRoot()
        val extraFoodBounds = composeRule.onNodeWithTag("dashboard_kpi_extra_food").getBoundsInRoot()
        val foodPayBounds = composeRule.onNodeWithTag("dashboard_kpi_food_payments").getBoundsInRoot()

        // Full-width Outstanding Dues (wider than side-by-side cards)
        val duesWidth = duesBounds.right - duesBounds.left
        val listWidth = listBounds.right - listBounds.left
        val halfCardWidth = activeCustomersBounds.right - activeCustomersBounds.left
        assertTrue("Outstanding Dues must span full width", duesWidth > listWidth * 0.85f)
        assertTrue("Outstanding Dues must be wider than 2x2 grid cards", duesWidth > halfCardWidth * 1.6f)

        // 2x2 grid ordering checks:
        assertTrue(activeCustomersBounds.top == packageRevBounds.top)
        assertTrue(extraFoodBounds.top == foodPayBounds.top)
        assertTrue(activeCustomersBounds.top < extraFoodBounds.top)
    }

    @Test
    fun customersScreen_monthSelectorUsesFullNamesAndExactOrderAllTimeCurrentPrevOlderMonths() {
        val custDec = activeCustomer(id = "c_dec", name = "Dec Member", mealStart = "2026-12-01")
        val custJan = activeCustomer(id = "c_jan", name = "Jan Member", mealStart = "2027-01-01")
        var selectedMonthState by mutableStateOf("2027-02")
        var isAllTimeState by mutableStateOf(false)

        composeRule.setContent {
            MessManagerTheme {
                val data = AdminDashboardData(
                    customers = listOf(custDec, custJan),
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    settings = MessSettings(accountingStartMonth = "2026-12"),
                    selectedMonth = selectedMonthState,
                    dashboardPeriod = if (isAllTimeState) DashboardPeriod.AllTime else DashboardPeriod.SelectedMonth.fromBillingMonth(selectedMonthState),
                    referenceTodayDate = "2027-02-18"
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
                        selectedMonthState = "2027-02"
                    },
                    onSelectAllTime = { isAllTimeState = true }
                )
            }
        }

        // Exact order: All Time -> February 2027 -> January 2027 -> December 2026 -> Older Months
        val allTimeBounds = composeRule.onNodeWithTag("customers_bar_all_time_chip").assertIsDisplayed().getBoundsInRoot()
        val febBounds = composeRule.onNodeWithTag("dashboard_month_chip_2027-02")
            .assertIsDisplayed()
            .assertTextContains("February 2027", substring = false)
            .getBoundsInRoot()
        val janBounds = composeRule.onNodeWithTag("dashboard_month_chip_2027-01")
            .assertIsDisplayed()
            .assertTextContains("January 2027", substring = false)
            .getBoundsInRoot()
        assertTrue(allTimeBounds.left < febBounds.left)
        assertTrue(febBounds.left < janBounds.left)

        composeRule.onNodeWithTag("customers_month_selector")
            .performScrollToNode(hasTestTag("dashboard_older_month_button"))
        composeRule.onNodeWithTag("dashboard_older_month_button")
            .assertIsDisplayed()
            .assertTextContains("Older Months", substring = true)

        composeRule.onNodeWithTag("customers_month_selector")
            .performScrollToNode(hasTestTag("customers_bar_all_time_chip"))
        composeRule.onNodeWithTag("customers_bar_all_time_chip").performClick()
        composeRule.waitForIdle()
        assertTrue(isAllTimeState)
        composeRule.onNodeWithTag("dashboard_selected_month_label").assertTextContains("All Time Overview")
    }

    @Test
    fun customerDashboard_monthSelectorStartsWithAllTimeExcludesPreJoinAndFutureAndIsolatesMonths() {
        // Customer joined in 2027-01-01; today is 2027-02-18 -> valid months are strictly 2027-02 and 2027-01
        val cust = activeCustomer(id = "c1", name = "Nadia Akter", pkgPrice = 300_000L, mealStart = "2027-01-01")
        val extras = listOf(
            ExtraFoodEntry(
                id = "e_jan",
                customerId = "c1",
                billingMonth = "2027-01",
                entryDate = "2027-01-12",
                foodName = "Chicken Roast",
                quantity = 1,
                unitPricePoisha = 15_000L,
                totalPricePoisha = 15_000L,
                status = "recorded"
            ),
            ExtraFoodEntry(
                id = "e_feb",
                customerId = "c1",
                billingMonth = "2027-02",
                entryDate = "2027-02-10",
                foodName = "Beef Curry",
                quantity = 1,
                unitPricePoisha = 25_000L,
                totalPricePoisha = 25_000L,
                status = "recorded"
            )
        )
        val payments = listOf(
            PaymentRecord(
                id = "p_jan",
                customerId = "c1",
                billingMonth = "2027-01",
                amountPoisha = 315_000L,
                paymentType = "full",
                paymentDate = "2027-01-29",
                status = "verified"
            )
        )
        var period by mutableStateOf<DashboardPeriod>(DashboardPeriod.SelectedMonth(2027, 2))

        composeRule.setContent {
            MessManagerTheme {
                val data = CustomerDashboardData(
                    customer = cust,
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    extraFoodEntries = extras,
                    payments = payments,
                    settings = MessSettings(accountingStartMonth = "2026-12", defaultDaysInMonth = 30L),
                    selectedMonth = (period as? DashboardPeriod.SelectedMonth)?.billingMonth ?: "2027-02",
                    dashboardPeriod = period,
                    referenceTodayDate = "2027-02-18"
                )
                CustomerHomeScreen(
                    data = data,
                    customer = cust,
                    isBangla = false,
                    onSelectMonth = { m ->
                        period = DashboardPeriod.SelectedMonth.fromBillingMonth(m) ?: period
                    },
                    onSelectAllTime = { period = DashboardPeriod.AllTime },
                    onQuickAddExtra = {},
                    onQuickAbsence = {},
                    onQuickPayment = {},
                    onViewBill = {}
                )
            }
        }

        // 1. All Time is FIRST in selector bar, followed by February 2027, then January 2027 (full month names)
        val allTimeBounds = composeRule.onNodeWithTag("customer_all_time_chip").assertIsDisplayed().getBoundsInRoot()
        val febBounds = composeRule.onNodeWithTag("customer_month_chip_2027-02")
            .assertIsDisplayed()
            .assertTextContains("February 2027", substring = false)
            .getBoundsInRoot()
        val janBounds = composeRule.onNodeWithTag("customer_month_chip_2027-01")
            .assertIsDisplayed()
            .assertTextContains("January 2027", substring = false)
            .getBoundsInRoot()
        assertTrue(allTimeBounds.left < febBounds.left)
        assertTrue(febBounds.left < janBounds.left)

        // Never shows pre-joining month (2026-12) or future month (2027-03)
        composeRule.onNodeWithTag("customer_month_chip_2026-12").assertDoesNotExist()
        composeRule.onNodeWithTag("customer_month_chip_2027-03").assertDoesNotExist()

        // 2. Selecting Jan 2027 isolates January data (৳150 extra, ৳3,150 paid)
        composeRule.onNodeWithTag("customer_month_chip_2027-01").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_hero_total_paid", useUnmergedTree = true).assertTextContains("৳3,150", substring = true)
        composeRule.onNodeWithTag("customer_home_screen").performScrollToNode(hasTestTag("customer_kpi_extra_food"))
        composeRule.onNode(
            hasTestTag("customer_kpi_extra_food") and hasAnyDescendant(hasText("৳150", substring = true))
        ).assertIsDisplayed()

        // 3. Selecting Feb 2027 isolates February data (৳250 extra, ৳0 verified paid in Feb)
        composeRule.onNodeWithTag("customer_home_screen").performScrollToNode(hasTestTag("customer_period_selector_bar"))
        composeRule.onNodeWithTag("customer_month_chip_2027-02").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_hero_total_paid", useUnmergedTree = true).assertTextContains("৳0", substring = true)
        composeRule.onNodeWithTag("customer_home_screen").performScrollToNode(hasTestTag("customer_kpi_extra_food"))
        composeRule.onNode(
            hasTestTag("customer_kpi_extra_food") and hasAnyDescendant(hasText("৳250", substring = true))
        ).assertIsDisplayed()

        // 4. Selecting All Time aggregates cumulative totals (৳400 extra, ৳3,150 paid, All Time summary card visible)
        composeRule.onNodeWithTag("customer_home_screen").performScrollToNode(hasTestTag("customer_period_selector_bar"))
        composeRule.onNodeWithTag("customer_all_time_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_all_time_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_hero_total_paid", useUnmergedTree = true).assertTextContains("৳3,150", substring = true)
        composeRule.onNodeWithTag("customer_home_screen").performScrollToNode(hasTestTag("customer_kpi_extra_food"))
        composeRule.onNode(
            hasTestTag("customer_kpi_extra_food") and hasAnyDescendant(hasText("৳400", substring = true))
        ).assertIsDisplayed()
    }

    @Test
    fun customerAbsenceLimit_businessRulesHandleUniqueApprovedPendingRejectedOverlapsAndMonthReset() {
        // 3 approved days + 2 pending + 2 rejected -> ONLY 3 counted, remaining 2, submission allowed
        val threeApprovedWithPendingRejected = listOf(
            absence("a1", "2026-12-01", "2026-12-03", 3L, "approved"),
            absence("a_pend", "2026-12-10", "2026-12-11", 2L, "pending"),
            absence("a_rej", "2026-12-12", "2026-12-13", 2L, "rejected")
        )
        assertEquals(3, BillingCalculator.approvedAbsenceDaysCountInMonth(threeApprovedWithPendingRejected, "2026-12"))
        assertEquals(2, BillingCalculator.remainingAbsenceAllowanceInMonth(threeApprovedWithPendingRejected, "2026-12"))
        assertTrue(
            BillingCalculator.validateAbsenceRequestAllowance(
                threeApprovedWithPendingRejected,
                startDate = "2026-12-20",
                endDate = "2026-12-21",
                daysCount = 2
            ).isSuccess
        )
        // Requesting 3 new days when only 2 remain fails
        assertTrue(
            BillingCalculator.validateAbsenceRequestAllowance(
                threeApprovedWithPendingRejected,
                startDate = "2026-12-20",
                endDate = "2026-12-22",
                daysCount = 3
            ).isFailure
        )

        // Overlapping approved ranges (Dec 01..03 and Dec 02..04 = 4 unique days, NOT 6)
        val overlappingApproved = listOf(
            absence("o1", "2026-12-01", "2026-12-03", 3L, "approved"),
            absence("o2", "2026-12-02", "2026-12-04", 3L, "approved")
        )
        assertEquals(4, BillingCalculator.approvedAbsenceDaysCountInMonth(overlappingApproved, "2026-12"))
        assertEquals(1, BillingCalculator.remainingAbsenceAllowanceInMonth(overlappingApproved, "2026-12"))

        // 2 + 2 + 1 = 5 approved days -> limit reached, exact Bangla message returned, resets cleanly in 2027-01
        val fiveApprovedDays = listOf(
            absence("f1", "2026-12-01", "2026-12-02", 2L, "approved"),
            absence("f2", "2026-12-05", "2026-12-06", 2L, "approved"),
            absence("f3", "2026-12-10", "2026-12-10", 1L, "approved")
        )
        assertEquals(5, BillingCalculator.approvedAbsenceDaysCountInMonth(fiveApprovedDays, "2026-12"))
        assertEquals(0, BillingCalculator.remainingAbsenceAllowanceInMonth(fiveApprovedDays, "2026-12"))
        val decBlocked = BillingCalculator.validateAbsenceRequestAllowance(
            fiveApprovedDays,
            startDate = "2026-12-20",
            endDate = "2026-12-20",
            daysCount = 1
        )
        assertTrue(decBlocked.isFailure)
        assertEquals(BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN, decBlocked.exceptionOrNull()?.message)

        // Next calendar month resets to full 5-day allowance
        assertEquals(0, BillingCalculator.approvedAbsenceDaysCountInMonth(fiveApprovedDays, "2027-01"))
        assertEquals(5, BillingCalculator.remainingAbsenceAllowanceInMonth(fiveApprovedDays, "2027-01"))
        assertTrue(
            BillingCalculator.validateAbsenceRequestAllowance(
                fiveApprovedDays,
                startDate = "2027-01-02",
                endDate = "2027-01-04",
                daysCount = 3
            ).isSuccess
        )
    }

    @Test
    fun customerHomeAndHistory_disableAbsenceButtonsAndShowExactBanglaMessageAt5ApprovedDays() {
        val cust = activeCustomer()
        val fiveApprovedDays = listOf(
            absence("f1", "2026-12-01", "2026-12-02", 2L, "approved"),
            absence("f2", "2026-12-05", "2026-12-06", 2L, "approved"),
            absence("f3", "2026-12-10", "2026-12-10", 1L, "approved")
        )
        val pendingOnly = listOf(
            absence("p1", "2026-12-01", "2026-12-05", 5L, "pending")
        )
        var currentAbsences by mutableStateOf(pendingOnly)
        var openedDialogCount = 0

        composeRule.setContent {
            MessManagerTheme {
                val data = CustomerDashboardData(
                    customer = cust,
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    absenceRequests = currentAbsences,
                    selectedMonth = "2026-12",
                    dashboardPeriod = DashboardPeriod.SelectedMonth(2026, 12),
                    referenceTodayDate = "2026-12-18"
                )
                CustomerHomeScreen(
                    data = data,
                    customer = cust,
                    isBangla = false,
                    onQuickAddExtra = {},
                    onQuickAbsence = { openedDialogCount++ },
                    onQuickPayment = {},
                    onViewBill = {}
                )
            }
        }

        // With 5 pending (0 approved) -> quick_absence MUST remain enabled and Bangla limit message absent
        composeRule.onNodeWithTag("quick_absence").assertIsEnabled()
        composeRule.onNodeWithTag("absence_limit_reached_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("quick_absence").performClick()
        assertEquals(1, openedDialogCount)

        // Update to 2+2+1=5 approved days -> quick_absence DISABLED & exact Bangla message displayed
        currentAbsences = fiveApprovedDays
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_absence").assertIsNotEnabled()
        composeRule.onNodeWithTag("absence_limit_reached_banner").assertIsDisplayed()
        composeRule.onNodeWithText(BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN).assertIsDisplayed()
        composeRule.onNodeWithTag("quick_absence").performClick()
        assertEquals(1, openedDialogCount) // Cannot open dialog even if clicked
    }

    @Test
    fun customerHistory_disablesAbsenceButtonAt5ApprovedDaysAndShowsExactBanglaMessage() {
        val cust = activeCustomer()
        val fiveApprovedDays = listOf(
            absence("f1", "2026-12-01", "2026-12-03", 3L, "approved"),
            absence("f2", "2026-12-05", "2026-12-06", 2L, "approved")
        )

        composeRule.setContent {
            MessManagerTheme {
                val blockedData = CustomerDashboardData(
                    customer = cust,
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    absenceRequests = fiveApprovedDays,
                    selectedMonth = "2026-12",
                    dashboardPeriod = DashboardPeriod.SelectedMonth(2026, 12),
                    referenceTodayDate = "2026-12-18"
                )
                CustomerHistoryScreen(
                    data = blockedData,
                    isBangla = false,
                    readOnly = false,
                    onRequestAbsenceClick = {},
                    onSubmitPaymentClick = {}
                )
            }
        }

        // Switch to Absences tab in History -> submit_absence_button disabled & exact Bangla message shown
        composeRule.onNodeWithTag("history_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("submit_absence_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("history_absence_limit_message").assertIsDisplayed()
        composeRule.onNodeWithText(BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN).assertIsDisplayed()
    }

    @Test
    fun customerAbsenceLimit_validates2Used3Used4UsedAnd5UsedExactBanglaMessages() {
        // Case 1: 2 approved days used -> remaining = 3
        val twoUsed = listOf(absence("a2", "2026-12-01", "2026-12-02", 2L, "approved"))
        assertEquals(3, BillingCalculator.remainingAbsenceAllowanceInMonth(twoUsed, "2026-12"))
        val case1Fail = BillingCalculator.validateAbsenceRequestAllowance(
            twoUsed, startDate = "2026-12-10", endDate = "2026-12-13", daysCount = 4
        )
        assertTrue(case1Fail.isFailure)
        assertEquals(
            "আপনি ইতোমধ্যে এই মাসে ২ দিন ছুটি কাটিয়েছেন। আপনি আর সর্বোচ্চ ৩ দিন ছুটি নিতে পারবেন।",
            case1Fail.exceptionOrNull()?.message
        )
        assertTrue(
            BillingCalculator.validateAbsenceRequestAllowance(
                twoUsed, startDate = "2026-12-10", endDate = "2026-12-12", daysCount = 3
            ).isSuccess
        )

        // Case 2: 3 approved days used -> remaining = 2
        val threeUsed = listOf(absence("a3", "2026-12-01", "2026-12-03", 3L, "approved"))
        assertEquals(2, BillingCalculator.remainingAbsenceAllowanceInMonth(threeUsed, "2026-12"))
        val case2Fail = BillingCalculator.validateAbsenceRequestAllowance(
            threeUsed, startDate = "2026-12-10", endDate = "2026-12-12", daysCount = 3
        )
        assertTrue(case2Fail.isFailure)
        assertEquals(
            "আপনি ইতোমধ্যে এই মাসে ৩ দিন ছুটি কাটিয়েছেন। আপনি আর সর্বোচ্চ ২ দিন ছুটি নিতে পারবেন।",
            case2Fail.exceptionOrNull()?.message
        )
        assertTrue(
            BillingCalculator.validateAbsenceRequestAllowance(
                threeUsed, startDate = "2026-12-10", endDate = "2026-12-11", daysCount = 2
            ).isSuccess
        )

        // Case 3: 4 approved days used -> remaining = 1
        val fourUsed = listOf(absence("a4", "2026-12-01", "2026-12-04", 4L, "approved"))
        assertEquals(1, BillingCalculator.remainingAbsenceAllowanceInMonth(fourUsed, "2026-12"))
        val case3Fail = BillingCalculator.validateAbsenceRequestAllowance(
            fourUsed, startDate = "2026-12-10", endDate = "2026-12-11", daysCount = 2
        )
        assertTrue(case3Fail.isFailure)
        assertEquals(
            "আপনি ইতোমধ্যে এই মাসে ৪ দিন ছুটি কাটিয়েছেন। আপনি আর সর্বোচ্চ ১ দিন ছুটি নিতে পারবেন।",
            case3Fail.exceptionOrNull()?.message
        )
        assertTrue(
            BillingCalculator.validateAbsenceRequestAllowance(
                fourUsed, startDate = "2026-12-10", endDate = "2026-12-10", daysCount = 1
            ).isSuccess
        )
    }

    @Test
    fun submitAbsenceDialog_dynamicallyUpdatesButtonAndExactBanglaMessageAcrossAllCases() {
        val twoUsed = listOf(absence("f2", "2026-12-01", "2026-12-02", 2L, "approved"))
        val threeUsed = listOf(absence("f3", "2026-12-01", "2026-12-03", 3L, "approved"))
        val fourUsed = listOf(absence("f4", "2026-12-01", "2026-12-04", 4L, "approved"))
        val fiveUsed = listOf(absence("f5", "2026-12-01", "2026-12-05", 5L, "approved"))
        var currentAbsences by mutableStateOf(twoUsed)

        composeRule.setContent {
            MessManagerTheme {
                SubmitAbsenceDialog(
                    isBangla = false,
                    isSubmitting = false,
                    defaultMode = "full_day",
                    existingAbsenceRequests = currentAbsences,
                    initialStartDate = "2026-12-18",
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _ -> }
                )
            }
        }

        // Case 5 & Case 1: 2 used (remaining 3) -> info shows, 2 days enabled -> 4 days disables & shows Bangla error -> 3 days re-enables immediately
        composeRule.onNodeWithTag("absence_dialog_allowance_info")
            .assertIsDisplayed()
            .assertTextContains("আপনি ইতোমধ্যে এই মাসে ২ দিন ছুটি কাটিয়েছেন। আপনি আর সর্বোচ্চ ৩ দিন ছুটি নিতে পারবেন।")
        composeRule.onNodeWithTag("absence_days_input").performTextReplacement("2")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_absence_submit_button").assertIsEnabled()

        composeRule.onNodeWithTag("absence_days_input").performTextReplacement("4")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_absence_submit_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("absence_dialog_limit_error")
            .assertIsDisplayed()
            .assertTextContains("আপনি ইতোমধ্যে এই মাসে ২ দিন ছুটি কাটিয়েছেন। আপনি আর সর্বোচ্চ ৩ দিন ছুটি নিতে পারবেন।")

        composeRule.onNodeWithTag("absence_days_input").performTextReplacement("3")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("absence_dialog_limit_error").assertDoesNotExist()
        composeRule.onNodeWithTag("confirm_absence_submit_button").assertIsEnabled()

        // Case 2: 3 used (remaining 2) -> 3 days disabled with Bangla message, 2 days enabled
        currentAbsences = threeUsed
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_absence_submit_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("absence_dialog_limit_error")
            .assertTextContains("আপনি ইতোমধ্যে এই মাসে ৩ দিন ছুটি কাটিয়েছেন। আপনি আর সর্বোচ্চ ২ দিন ছুটি নিতে পারবেন।")
        composeRule.onNodeWithTag("absence_days_input").performTextReplacement("2")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_absence_submit_button").assertIsEnabled()

        // Case 3: 4 used (remaining 1) -> 2 days disabled with Bangla message, 1 day enabled
        currentAbsences = fourUsed
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_absence_submit_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("absence_dialog_limit_error")
            .assertTextContains("আপনি ইতোমধ্যে এই মাসে ৪ দিন ছুটি কাটিয়েছেন। আপনি আর সর্বোচ্চ ১ দিন ছুটি নিতে পারবেন।")
        composeRule.onNodeWithTag("absence_days_input").performTextReplacement("1")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_absence_submit_button").assertIsEnabled()

        // Case 4: 5 used (remaining 0) -> Submit disabled & exact 5-day Bangla message shown
        currentAbsences = fiveUsed
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_absence_submit_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("absence_dialog_limit_error")
            .assertIsDisplayed()
            .assertTextContains("আপনি ইতোমধ্যে এই মাসে সর্বোচ্চ ৫ দিনের ছুটি কাটিয়েছেন। এই মাসে আর ছুটির আবেদন করা যাবে না।")
    }

    @Test
    fun customerBillsScreen_supportsAllTimeAndMonthlyFiltering() {
        val cust = activeCustomer(id = "c1", name = "Nadia Akter", pkgPrice = 300_000L, mealStart = "2027-01-01")
        val extras = listOf(
            ExtraFoodEntry(
                id = "e_jan",
                customerId = "c1",
                billingMonth = "2027-01",
                entryDate = "2027-01-12",
                foodName = "Chicken Roast",
                quantity = 1,
                unitPricePoisha = 15_000L,
                totalPricePoisha = 15_000L,
                status = "recorded"
            ),
            ExtraFoodEntry(
                id = "e_feb",
                customerId = "c1",
                billingMonth = "2027-02",
                entryDate = "2027-02-10",
                foodName = "Beef Curry",
                quantity = 1,
                unitPricePoisha = 25_000L,
                totalPricePoisha = 25_000L,
                status = "recorded"
            )
        )
        var period by mutableStateOf<DashboardPeriod>(DashboardPeriod.SelectedMonth(2027, 2))

        composeRule.setContent {
            MessManagerTheme {
                val data = CustomerDashboardData(
                    customer = cust,
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L)),
                    extraFoodEntries = extras,
                    settings = MessSettings(accountingStartMonth = "2026-12", defaultDaysInMonth = 30L),
                    selectedMonth = (period as? DashboardPeriod.SelectedMonth)?.billingMonth ?: "2027-02",
                    dashboardPeriod = period,
                    referenceTodayDate = "2027-02-18"
                )
                CustomerBillsScreen(
                    data = data,
                    customer = cust,
                    isBangla = false,
                    readOnly = false,
                    onSelectMonth = { m ->
                        period = DashboardPeriod.SelectedMonth.fromBillingMonth(m) ?: period
                    },
                    onSelectAllTime = { period = DashboardPeriod.AllTime },
                    onSubmitPaymentClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("customer_all_time_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_month_chip_2027-02").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_month_chip_2027-01").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_month_chip_2026-12").assertDoesNotExist()

        composeRule.onNodeWithTag("customer_all_time_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_bills_all_time_card").assertIsDisplayed()
    }
}
