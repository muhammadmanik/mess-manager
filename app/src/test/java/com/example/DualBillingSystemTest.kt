package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.model.AbsenceRequest
import com.example.data.model.BillingCycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.DashboardPeriod
import com.example.data.model.MealPackage
import com.example.data.model.MessSettings
import com.example.data.model.PaymentRecord
import com.example.data.model.SecurityDeposit
import com.example.ui.admin.AdminCustomerDetailScreen
import com.example.ui.admin.AdminCustomersScreen
import com.example.ui.admin.CloseMembershipDialog
import com.example.ui.customer.CustomerBillingTypeSelectionScreen
import com.example.ui.customer.CustomerDailyBillsScreen
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.CustomerDashboardData
import com.example.util.BillingCalculator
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
class DualBillingSystemTest {

    @get:Rule
    val composeRule = androidx.compose.ui.test.junit4.createComposeRule()

    private val packages = listOf(
        MealPackage(id = "pkg_2m", name = "2 Meals", pricePoisha = 320_000L, mealsPerDay = 2L, active = true),
        MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 380_000L, mealsPerDay = 3L, active = true)
    )

    @Test
    fun legacyCustomerWithoutBillingTypeDefaultsToMonthlyPackageWhileNewUnonboardedCustomerReturnsNull() {
        val legacyWithPackage = CustomerProfile(
            id = "c_legacy",
            userId = "c_legacy",
            fullName = "Legacy Member",
            packageId = "pkg_3m",
            packageName = "3 Meals",
            packagePricePoisha = 380_000L,
            mealsPerDay = 3L,
            mealStartingDate = "2027-01-01",
            status = "active",
            billingType = null
        )
        assertNull(legacyWithPackage.effectiveBillingTypeOrNull())
        assertEquals(BillingType.MONTHLY_PACKAGE, legacyWithPackage.effectiveBillingType())
        assertTrue(legacyWithPackage.isMonthlyPackage())

        val newUnonboardedPending = CustomerProfile(
            id = "c_new_pending",
            userId = "c_new_pending",
            fullName = "Fresh Google User",
            packageId = "",
            packageName = "",
            packagePricePoisha = 0L,
            status = "pending",
            initialAdvanceCompleted = null,
            billingType = null
        )
        assertNull(newUnonboardedPending.effectiveBillingTypeOrNull())
    }

    @Test
    fun billingTypeSelectionScreen_hasNoDefaultSelectedAndSubmitsChosenOption() {
        val newCustomer = CustomerProfile(
            id = "c_select",
            userId = "c_select",
            fullName = "Nadia Rahman",
            phone = "+8801711111111",
            status = "pending",
            billingType = null
        )
        var selectedResult: BillingType? = null

        composeRule.setContent {
            MessManagerTheme {
                CustomerBillingTypeSelectionScreen(
                    customer = newCustomer,
                    packages = packages,
                    isBangla = false,
                    isSubmitting = false,
                    onSelectBillingType = { selectedResult = it },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("billing_type_selection_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("billing_type_option_monthly").assertIsDisplayed()
        composeRule.onNodeWithTag("billing_type_option_daily").assertIsDisplayed()
        composeRule.onNodeWithTag("billing_type_selection_screen")
            .performScrollToNode(hasTestTag("billing_type_continue_button"))
        composeRule.onNodeWithTag("billing_type_continue_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("billing_type_selection_screen")
            .performScrollToNode(hasTestTag("billing_type_option_daily"))
        composeRule.onNodeWithTag("billing_type_option_daily").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("billing_type_selection_screen")
            .performScrollToNode(hasTestTag("billing_type_continue_button"))
        composeRule.onNodeWithTag("billing_type_continue_button")
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(BillingType.DAILY_ITEMIZED, selectedResult)
    }

    @Test
    fun dailyItemizedCalculations_zeroPackageAccrualZeroAbsenceDeductionAndDepositSeparation() {
        val dailyCustomer = CustomerProfile(
            id = "c_daily",
            userId = "c_daily",
            fullName = "Sajid Ahmed",
            packageId = "",
            packageName = "",
            packagePricePoisha = 0L,
            mealStartingDate = "2027-01-01",
            securityDepositPoisha = 300_000L,
            status = "active",
            billingType = BillingType.DAILY_ITEMIZED.key
        )
        val bills = listOf(
            DailyBill(
                id = "db_1",
                userId = "c_daily",
                customerId = "c_daily",
                billingMonth = "2027-01",
                billDate = "2027-01-05",
                items = listOf(
                    DailyBillLineItem(
                        foodItemId = "item_chicken",
                        foodName = "Chicken Curry",
                        quantity = 2,
                        unitPricePoisha = 12_000L,
                        subtotalPoisha = 24_000L,
                        source = "catalog"
                    )
                ),
                itemCount = 1,
                grandTotalPoisha = 24_000L,
                status = "active"
            ),
            DailyBill(
                id = "db_2",
                userId = "c_daily",
                customerId = "c_daily",
                billingMonth = "2027-01",
                billDate = "2027-01-06",
                items = listOf(
                    DailyBillLineItem(
                        foodItemId = null,
                        foodName = "Special Tea",
                        quantity = 3,
                        unitPricePoisha = 2_000L,
                        subtotalPoisha = 6_000L,
                        source = "custom"
                    )
                ),
                itemCount = 1,
                grandTotalPoisha = 6_000L,
                status = "active"
            ),
            DailyBill(
                id = "db_deleted",
                userId = "c_daily",
                customerId = "c_daily",
                billingMonth = "2027-01",
                billDate = "2027-01-06",
                grandTotalPoisha = 50_000L,
                status = "deleted"
            )
        )
        // Even if an old absence or a security deposit payment is present, daily customer gets zero deduction and deposit is excluded.
        val bogusAbsence = AbsenceRequest(
            id = "abs_1",
            customerId = "c_daily",
            billingMonth = "2027-01",
            startDate = "2027-01-03",
            endDate = "2027-01-04",
            daysCount = 2,
            status = "approved"
        )
        val foodPayment = PaymentRecord(
            id = "pay_food",
            customerId = "c_daily",
            billingMonth = "2027-01",
            amountPoisha = 18_000L,
            paymentType = "monthly_bill",
            paymentDate = "2027-01-10",
            status = "verified"
        )
        val depositPayment = PaymentRecord(
            id = "pay_dep",
            customerId = "c_daily",
            billingMonth = "2027-01",
            amountPoisha = 300_000L,
            paymentType = "security_deposit",
            paymentDate = "2027-01-01",
            status = "verified"
        )

        val statements = BillingCalculator.computeCustomerMonthlyStatements(
            customer = dailyCustomer,
            extraFoodEntries = emptyList(),
            absenceRequests = listOf(bogusAbsence),
            payments = listOf(foodPayment, depositPayment),
            billingCycles = emptyList(),
            referenceTodayDate = "2027-01-20",
            referenceMonth = "2027-01",
            minimumBillingMonth = "2027-01",
            dailyBills = bills
        )
        val jan = statements.getValue("2027-01")
        assertEquals(BillingType.DAILY_ITEMIZED, jan.billingType)
        assertEquals(0L, jan.packagePricePoisha)
        assertEquals(0L, jan.adjustedPackageBillPoisha)
        assertEquals(0L, jan.absenceDeductionPoisha)
        assertEquals(30_000L, jan.dailyBillsPoisha)
        assertEquals(2, jan.dailyBillCount)
        assertEquals(30_000L, jan.totalBillPoisha)
        assertEquals(18_000L, jan.totalPaymentsReceivedPoisha)
        assertEquals(12_000L, jan.remainingDuePoisha)
        assertEquals(0L, jan.advanceCreditPoisha)

        val allTime = BillingCalculator.computeCustomerAllTimeOverview(
            customer = dailyCustomer,
            statements = statements,
            extraFoodEntries = emptyList(),
            referenceTodayDate = "2027-01-20",
            dailyBills = bills
        )
        assertEquals(30_000L, allTime.totalDailyBillsPoisha)
        assertEquals(2, allTime.totalDailyBillEntries)
        assertEquals(12_000L, allTime.remainingDuePoisha)

        val adminAllTime = BillingCalculator.computeAdminAllTimeSummary(
            customers = listOf(dailyCustomer),
            packages = packages,
            payments = listOf(foodPayment, depositPayment),
            accountingStartMonth = "2027-01",
            referenceTodayDate = "2027-01-20",
            referenceMonth = "2027-01",
            dailyBills = bills
        )
        assertEquals(0L, adminAllTime.totalPackageRevenuePoisha)
        assertEquals(30_000L, adminAllTime.totalDailyBillsPoisha)
        assertEquals(12_000L, adminAllTime.totalOutstandingDuesPoisha)
    }

    @Test
    fun midMonthBillingTypeSwitch_preservesPriorChargeWithoutDoubleBilling() {
        // Customer started on Daily Bill in Feb 2027 with ৳250 bill before switching to Monthly Package (৳3,000/30 = ৳100/day) on Feb 16.
        val switchedToMonthly = CustomerProfile(
            id = "c_switch_m",
            userId = "c_switch_m",
            fullName = "Karim Switch",
            packageId = "pkg_3m",
            packageName = "3 Meals",
            packagePricePoisha = 300_000L,
            mealsPerDay = 3L,
            mealStartingDate = "2027-02-01",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            billingTypeEffectiveDate = "2027-02-16",
            status = "active"
        )
        val preSwitchDailyBill = DailyBill(
            id = "db_pre",
            userId = "c_switch_m",
            customerId = "c_switch_m",
            billingMonth = "2027-02",
            billDate = "2027-02-10",
            grandTotalPoisha = 25_000L,
            status = "active"
        )
        val febSummary = BillingCalculator.computeCustomerMonthSummary(
            customer = switchedToMonthly,
            billingMonth = "2027-02",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = emptyList(),
            storedBill = null,
            daysInMonthBase = 30,
            referenceTodayDate = "2027-02-20",
            dailyBills = listOf(preSwitchDailyBill)
        )
        // Package accrual runs Feb 16..Feb 20 = 5 days -> 5 * 100 = ৳500 (50_000 poisha), plus ৳250 pre-switch daily bill = ৳750 (75_000 poisha)
        assertEquals(BillingType.MONTHLY_PACKAGE, febSummary.billingType)
        assertEquals(5, febSummary.eligibleBillingDays)
        assertEquals(50_000L, febSummary.adjustedPackageBillPoisha)
        assertEquals(25_000L, febSummary.dailyBillsPoisha)
        assertEquals(75_000L, febSummary.totalBillPoisha)

        // Prior month Jan 2027 resolves historically to DAILY_ITEMIZED
        val janBillingType = BillingCalculator.effectiveBillingTypeForMonth(switchedToMonthly, "2027-01")
        assertEquals(BillingType.DAILY_ITEMIZED, janBillingType)
    }

    @Test
    fun closurePreviewAndDialog_supportsDailyItemizedCustomer() {
        val dailyCust = CustomerProfile(
            id = "c_close_daily",
            userId = "c_close_daily",
            fullName = "Daily Closer",
            mealStartingDate = "2027-03-01",
            securityDepositPoisha = 200_000L,
            status = "active",
            billingType = BillingType.DAILY_ITEMIZED.key
        )
        val bills = listOf(
            DailyBill(
                id = "db_c1",
                userId = "c_close_daily",
                customerId = "c_close_daily",
                billingMonth = "2027-03",
                billDate = "2027-03-08",
                grandTotalPoisha = 45_000L,
                status = "active"
            )
        )
        val deposit = SecurityDeposit(
            id = "sd_1",
            customerId = "c_close_daily",
            originalAmountPoisha = 200_000L,
            remainingAmountPoisha = 200_000L
        )
        val preview = BillingCalculator.computeClosurePreview(
            customer = dailyCust,
            leavingDate = "2027-03-12",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = emptyList(),
            securityDeposit = deposit,
            dailyBills = bills
        )
        assertEquals(BillingType.DAILY_ITEMIZED, preview.billingType)
        assertEquals(0L, preview.proratedPackagePoisha)
        assertEquals(45_000L, preview.dailyBillsPoisha)
        assertEquals(45_000L, preview.finalBillPoisha)

        val today = BillingCalculator.todayDate()
        val curMonth = BillingCalculator.currentBillingMonth()
        val dialogCust = dailyCust.copy(mealStartingDate = "$curMonth-01")
        val dialogBills = listOf(
            DailyBill(
                id = "db_c_today",
                userId = "c_close_daily",
                customerId = "c_close_daily",
                billingMonth = curMonth,
                billDate = today,
                grandTotalPoisha = 45_000L,
                status = "active"
            )
        )

        composeRule.setContent {
            MessManagerTheme {
                CloseMembershipDialog(
                    customer = dialogCust,
                    extraFoodEntries = emptyList(),
                    absenceRequests = emptyList(),
                    payments = emptyList(),
                    securityDeposit = deposit,
                    settings = MessSettings(),
                    mealsPerDay = 3,
                    isBangla = false,
                    isBusy = false,
                    dailyBills = dialogBills,
                    onDismiss = {},
                    onConfirmClose = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("Daily Food Bills", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("+৳450", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun adminCustomersAndDetailScreens_filterAndRenderDailyBillSystemCorrectly() {
        val monthlyCust = CustomerProfile(
            id = "c_m",
            userId = "c_m",
            fullName = "Monthly User",
            packageId = "pkg_3m",
            packageName = "3 Meals",
            packagePricePoisha = 380_000L,
            mealStartingDate = "2027-01-01",
            status = "active",
            billingType = BillingType.MONTHLY_PACKAGE.key
        )
        val dailyCust = CustomerProfile(
            id = "c_d",
            userId = "c_d",
            fullName = "Daily User",
            packageId = "",
            packageName = "",
            packagePricePoisha = 0L,
            mealStartingDate = "2027-01-01",
            status = "active",
            billingType = BillingType.DAILY_ITEMIZED.key
        )
        val dailyBill = DailyBill(
            id = "db_ui_1",
            userId = "c_d",
            customerId = "c_d",
            billingMonth = "2027-01",
            billDate = "2027-01-12",
            items = listOf(
                DailyBillLineItem(
                    foodItemId = "f1",
                    foodName = "Egg Bhuna",
                    quantity = 2,
                    unitPricePoisha = 6_000L,
                    subtotalPoisha = 12_000L,
                    source = "catalog"
                )
            ),
            itemCount = 1,
            grandTotalPoisha = 12_000L,
            status = "active"
        )
        val adminData = AdminDashboardData(
            customers = listOf(monthlyCust, dailyCust),
            packages = packages,
            dailyBills = listOf(dailyBill),
            settings = MessSettings(accountingStartMonth = "2027-01"),
            selectedMonth = "2027-01",
            dashboardPeriod = DashboardPeriod.SelectedMonth(2027, 1),
            referenceTodayDate = "2027-01-15"
        )

        var openedCustomerId by mutableStateOf<String?>(null)
        composeRule.setContent {
            MessManagerTheme {
                if (openedCustomerId == null) {
                    AdminCustomersScreen(
                        data = adminData,
                        isBangla = false,
                        isBusy = false,
                        onOpenCustomerDetail = { openedCustomerId = it }
                    )
                } else {
                    val cust = adminData.customers.first { it.id == openedCustomerId }
                    AdminCustomerDetailScreen(
                        customer = cust,
                        data = adminData,
                        isBangla = false,
                        isBusy = false,
                        onBack = { openedCustomerId = null }
                    )
                }
            }
        }

        // Billing Type filter chips show accurate counts and cross-filter list
        composeRule.onNodeWithTag("customer_billing_filter_all").assertTextContains("All Customers (2)")
        composeRule.onNodeWithTag("customer_billing_filter_monthly_package").assertTextContains("Monthly Package (1)")
        composeRule.onNodeWithTag("customer_billing_filter_daily_itemized").assertTextContains("Daily Bill (1)")

        composeRule.onNodeWithTag("customer_billing_filter_daily_itemized").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_card_c_m").assertDoesNotExist()
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_d"))
        composeRule.onNodeWithTag("customer_card_c_d").assertIsDisplayed()

        // Open Daily User detail screen: + Daily Bill visible, + Extra Bill & + Absence hidden, More menu has Change Billing Type
        composeRule.onNodeWithTag("customer_card_c_d").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_customer_detail_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_customer_detail_screen")
            .performScrollToNode(hasTestTag("detail_add_daily_bill_button"))
        composeRule.onNodeWithTag("detail_add_daily_bill_button").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_add_extra_button").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_add_absence_button").assertDoesNotExist()

        composeRule.onNodeWithTag("admin_customer_detail_screen")
            .performScrollToNode(hasTestTag("customer_detail_more_menu_button"))
        composeRule.onNodeWithTag("customer_detail_more_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_detail_change_billing_type_button").assertIsDisplayed()
    }

    @Test
    fun customerDailyBillsScreen_supportsShowAllAndMonthFiltering() {
        val dailyCust = CustomerProfile(
            id = "c_cust_daily",
            userId = "c_cust_daily",
            fullName = "Daily Customer",
            status = "active",
            billingType = BillingType.DAILY_ITEMIZED.key
        )
        val decBill = DailyBill(
            id = "db_dec",
            userId = "c_cust_daily",
            customerId = "c_cust_daily",
            billingMonth = "2026-12",
            billDate = "2026-12-20",
            items = listOf(
                DailyBillLineItem(foodName = "Kichuri", quantity = 1, unitPricePoisha = 15_000L, subtotalPoisha = 15_000L)
            ),
            itemCount = 1,
            grandTotalPoisha = 15_000L,
            status = "active"
        )
        val janBill = DailyBill(
            id = "db_jan",
            userId = "c_cust_daily",
            customerId = "c_cust_daily",
            billingMonth = "2027-01",
            billDate = "2027-01-05",
            items = listOf(
                DailyBillLineItem(foodName = "Fish Curry", quantity = 1, unitPricePoisha = 10_000L, subtotalPoisha = 10_000L)
            ),
            itemCount = 1,
            grandTotalPoisha = 10_000L,
            status = "active"
        )
        val custData = CustomerDashboardData(
            customer = dailyCust,
            dailyBills = listOf(decBill, janBill),
            selectedMonth = "2027-01",
            referenceTodayDate = "2027-01-10"
        )

        var selectedPeriod by mutableStateOf("2027-01")
        composeRule.setContent {
            MessManagerTheme {
                CustomerDailyBillsScreen(
                    data = custData,
                    customer = dailyCust,
                    selectedPeriod = selectedPeriod,
                    isBangla = false,
                    onSelectPeriod = { selectedPeriod = it },
                    onAddBillClick = {},
                    onEditBillClick = {},
                    onDeleteBillClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("customer_daily_bills_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_daily_bills_screen")
            .performScrollToNode(hasTestTag("daily_bill_card_db_jan"))
        composeRule.onNodeWithTag("daily_bill_card_db_jan").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_bill_card_db_dec").assertDoesNotExist()

        composeRule.onNodeWithTag("customer_daily_bills_screen")
            .performScrollToNode(hasTestTag("daily_bills_show_all_chip"))
        composeRule.onNodeWithTag("daily_bills_show_all_chip").performClick()
        composeRule.waitForIdle()
        assertEquals("show_all", selectedPeriod)
        composeRule.onNodeWithTag("customer_daily_bills_screen")
            .performScrollToNode(hasTestTag("daily_bill_card_db_dec"))
        composeRule.onNodeWithTag("daily_bill_card_db_dec").assertIsDisplayed()
    }
}
