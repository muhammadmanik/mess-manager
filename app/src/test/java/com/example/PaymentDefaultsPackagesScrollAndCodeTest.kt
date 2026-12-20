package com.example

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.example.data.model.AbsenceRequest
import com.example.data.model.BillingCycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DashboardPeriod
import com.example.data.model.MealPackage
import com.example.data.model.MessSettings
import com.example.data.model.PaymentRecord
import com.example.data.model.SecurityDeposit
import com.example.ui.admin.AdminCustomerDetailScreen
import com.example.ui.admin.AdminCustomersScreen
import com.example.ui.customer.CustomerFirstTimeAdvanceScreen
import com.example.ui.customer.SubmitPaymentDialog
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import com.example.util.BillingCalculator
import com.example.util.CustomerCodeUtils
import com.example.util.MessLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaymentDefaultsPackagesScrollAndCodeTest {

    @get:Rule
    val composeRule = createComposeRule()

    // region 1. Submit Payment Default = Cash

    @Test
    fun submitPaymentDialog_defaultsToCashWithSenderHiddenAndEnabled() {
        var submittedMethod: String? = null
        var submittedSender: String? = "unset"

        composeRule.setContent {
            MessManagerTheme {
                SubmitPaymentDialog(
                    billingMonth = "2026-12",
                    suggestedDuePoisha = 150000L,
                    isBangla = true,
                    isSubmitting = false,
                    onDismiss = {},
                    onSubmit = { _, method, _, sender, _, _ ->
                        submittedMethod = method
                        submittedSender = sender
                    }
                )
            }
        }

        composeRule.onNodeWithTag("customer_payment_sender_input").assertDoesNotExist()
        composeRule.onNodeWithTag("submit_payment_confirm_button").assertIsEnabled()
        composeRule.onNodeWithTag("submit_payment_confirm_button").performClick()

        assertEquals("cash", submittedMethod)
        assertNull(submittedSender)
    }

    // endregion

    // region 2. Customer Security Deposit Dynamic Sender Field

    @Test
    fun securityDepositScreen_dynamicSenderFieldsForDigitalMethodsAndHiddenForCash() {
        val customer = CustomerProfile(
            id = "u_dep_1",
            userId = "u_dep_1",
            fullName = "Karim",
            phone = "01711111111",
            status = "pending",
            billingType = BillingType.DAILY_ITEMIZED.key,
            packageId = "",
            packageName = "",
            packagePricePoisha = 0L
        )

        composeRule.setContent {
            MessManagerTheme {
                CustomerFirstTimeAdvanceScreen(
                    customer = customer,
                    packages = emptyList(),
                    isBangla = true,
                    isSubmitting = false,
                    initialPaymentMethod = "cash",
                    onSubmitAdvanceSetup = { _, _, _, _, _, _ -> },
                    onSignOut = {}
                )
            }
        }

        // Default Cash -> sender input hidden
        composeRule.onNodeWithTag("deposit_payment_sender_input").assertDoesNotExist()
        // Scroll the outer LazyColumn down so the payment method row sits comfortably inside the viewport
        composeRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
        composeRule.waitForIdle()

        // bKash
        composeRule.onNodeWithTag("deposit_payment_method_bkash").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deposit_payment_method_bkash").assertIsSelected()
        composeRule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deposit_payment_sender_helper", useUnmergedTree = true)
            .assertTextContains("যে bKash নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", substring = true)

        // Nagad
        composeRule.onNodeWithTag("deposit_payment_method_nagad").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deposit_payment_sender_helper", useUnmergedTree = true)
            .assertTextContains("যে Nagad নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", substring = true)

        // Rocket
        composeRule.onNodeWithTag("deposit_payment_method_rocket").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deposit_payment_sender_helper", useUnmergedTree = true)
            .assertTextContains("যে Rocket নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", substring = true)

        // Bank Transfer
        composeRule.onNodeWithTag("deposit_payment_method_bank_transfer").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deposit_payment_sender_helper", useUnmergedTree = true)
            .assertTextContains("যে অ্যাকাউন্ট বা কার্ড থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", substring = true)

        // Cash again -> hidden
        composeRule.onNodeWithTag("deposit_payment_method_cash").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("deposit_payment_sender_input", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun securityDepositModel_serializesAndDisplaysSenderFields() {
        val dep = SecurityDeposit(
            id = "u1",
            userId = "u1",
            customerId = "u1",
            customerName = "Rahim",
            originalAmountPoisha = 200000L,
            remainingAmountPoisha = 200000L,
            paymentMethod = "bkash",
            senderNumber = "01712345678",
            transactionRef = "01712345678"
        )
        val map = dep.toCreateMap()
        assertEquals("01712345678", map["senderNumber"])
        assertEquals("01712345678", map["transactionRef"])
        assertEquals("01712345678", dep.displaySenderOrRef())
        assertFalse(dep.isLegacyRefOnly())

        val legacy = SecurityDeposit(
            id = "u2",
            paymentMethod = "bkash",
            transactionRef = "OLDTX123"
        )
        assertTrue(legacy.isLegacyRefOnly())
        assertEquals("OLDTX123", legacy.displaySenderOrRef())
    }

    // endregion

    // region 3. No Package State, Filter & Forward-Only Package Billing

    @Test
    fun customerProfile_hasNoPackageAndFilterKeyPresent() {
        assertTrue(BillingType.filterKeys.contains(BillingType.FILTER_NO_PACKAGE))

        val unassigned = CustomerProfile(
            id = "c1",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            packageId = "",
            packageName = "",
            packagePricePoisha = 0L,
            status = "active"
        )
        val assigned = unassigned.copy(
            id = "c2",
            packageId = "pkg1",
            packageName = "Standard 3 Meals",
            packagePricePoisha = 380000L
        )
        val daily = unassigned.copy(
            id = "c3",
            billingType = BillingType.DAILY_ITEMIZED.key
        )

        assertTrue(unassigned.hasNoPackage())
        assertFalse(assigned.hasNoPackage())
        assertFalse(daily.hasNoPackage())
    }

    @Test
    fun forwardOnlyBilling_clampsToPackageEffectiveDateWithoutAlteringPastMonths() {
        val pkg = MealPackage(
            id = "pkg_std",
            name = "Standard 3 Meals",
            pricePoisha = 300000L,
            absenceDeductionPerDayPoisha = 5000L,
            mealsPerDay = 3
        )
        val reassignedCustomer = CustomerProfile(
            id = "c_fwd",
            userId = "c_fwd",
            fullName = "Hasan",
            status = "active",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            packageId = "pkg_std",
            packageName = "Standard 3 Meals",
            packagePricePoisha = 300000L,
            absenceDeductionPerDayPoisha = 5000L,
            mealsPerDay = 3,
            joiningDate = "2026-10-01",
            mealStartingDate = "2026-10-01",
            packageEffectiveDate = "2026-12-10"
        )

        val decBreakdown = BillingCalculator.calculateDailyBillingBreakdown(
            customer = reassignedCustomer,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            storedBill = null,
            referenceTodayDate = "2026-12-15",
            fixedAbsenceDeductionPerDayPoisha = pkg.absenceDeductionPerDayPoisha
        )

        // Forward-only: billed strictly from 2026-12-10 through 2026-12-15 (6 days), not from Dec 1
        assertEquals(6, decBreakdown.days.size)
        assertEquals("2026-12-10", decBreakdown.days.first().dateIso)
        assertEquals("2026-12-15", decBreakdown.days.last().dateIso)

        // Historical snapshot remains completely immutable
        val novSnapshot = BillingCycle(
            id = "c_fwd_2026-11",
            userId = "c_fwd",
            customerId = "c_fwd",
            customerName = "Hasan",
            billingMonth = "2026-11",
            packageId = "pkg_old_deleted",
            packageName = "Deleted Old Plan",
            packagePricePoisha = 240000L,
            finalBillPoisha = 240000L,
            status = "finalized",
            locked = true
        )
        val novSummary = BillingCalculator.computeCustomerMonthSummary(
            customer = reassignedCustomer.copy(packageId = "", packageName = "", packagePricePoisha = 0L),
            billingMonth = "2026-11",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = emptyList(),
            storedBill = novSnapshot,
            referenceTodayDate = "2026-12-15"
        )
        assertEquals("Deleted Old Plan", novSummary.packageName)
        assertEquals(240000L, novSummary.totalBillPoisha)
    }

    // endregion

    // region 4. Auto-Generated 4-Digit Random Customer ID (1000..9999) & Unified Search

    @Test
    fun customerCodeUtils_generatesStrictFourDigitWithoutLeadingZeroAndRetriesCollisions() {
        val random = Random(42)
        repeat(200) {
            val code = CustomerCodeUtils.generateRandomCode(random = random)
            assertTrue("Expected 4-digit 1000..9999 but got $code", CustomerCodeUtils.isValidCustomerCode(code))
            assertFalse("Leading zero forbidden: $code", code.startsWith("0"))
            val n = code.toInt()
            assertTrue(n in 1000..9999)
        }

        assertFalse(CustomerCodeUtils.isValidCustomerCode("0123"))
        assertFalse(CustomerCodeUtils.isValidCustomerCode("999"))
        assertFalse(CustomerCodeUtils.isValidCustomerCode("10000"))
        assertFalse(CustomerCodeUtils.isValidCustomerCode("12a4"))
        assertTrue(CustomerCodeUtils.isValidCustomerCode("1000"))
        assertTrue(CustomerCodeUtils.isValidCustomerCode("9999"))

        // Collision avoidance
        val generated = CustomerCodeUtils.generateRandomCode(
            existingCodes = setOf("4821", "4822"),
            random = object : Random() {
                private val seq = listOf(3821, 3822, 3900)
                private var i = 0
                override fun nextBits(bitCount: Int): Int = 0
                override fun nextInt(from: Int, until: Int): Int = from + seq[i++ % seq.size]
            }
        )
        assertEquals("4900", generated)
        assertEquals("#4900", CustomerCodeUtils.formatBadge(generated))
    }

    @Test
    fun customerCodeUtils_unifiedSearchMatchesNamePhoneEmailAndCodeWithOptionalHash() {
        assertTrue(CustomerCodeUtils.matchesCustomerSearch("4821", "Tariqul", "01711112222", "t@mail.com", "4821"))
        assertTrue(CustomerCodeUtils.matchesCustomerSearch("#4821", "Tariqul", "01711112222", "t@mail.com", "4821"))
        assertTrue(CustomerCodeUtils.matchesCustomerSearch("tariq", "Tariqul", "01711112222", "t@mail.com", "4821"))
        assertTrue(CustomerCodeUtils.matchesCustomerSearch("111222", "Tariqul", "01711112222", "t@mail.com", "4821"))
        assertTrue(CustomerCodeUtils.matchesCustomerSearch("t@mail", "Tariqul", "01711112222", "t@mail.com", "4821"))
        assertFalse(CustomerCodeUtils.matchesCustomerSearch("9999", "Tariqul", "01711112222", "t@mail.com", "4821"))
    }

    // endregion

    // region 5. Admin Customers: No Package Badge/Filter, Pending-First Sort, 4-Digit ID & Scroll Retention

    @Test
    fun adminCustomersScreen_showsCodeBadgeNoPackageBadgeAndFiltersNoPackage() {
        val noPkgCust = CustomerProfile(
            id = "c_nopkg",
            userId = "c_nopkg",
            fullName = "Zahin Unassigned",
            phone = "01700000001",
            customerCode = "4821",
            status = "active",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            packageId = "",
            packageName = "",
            packagePricePoisha = 0L
        )
        val pendingCust = CustomerProfile(
            id = "c_pend",
            userId = "c_pend",
            fullName = "Amina Pending",
            phone = "01700000002",
            customerCode = "7312",
            status = "pending",
            depositRequestStatus = "pending",
            initialAdvanceCompleted = true,
            billingType = BillingType.MONTHLY_PACKAGE.key,
            packageId = "p1",
            packageName = "Basic",
            packagePricePoisha = 300000L
        )
        val data = AdminDashboardData(
            settings = MessSettings(messName = "Test Mess"),
            customers = listOf(noPkgCust, pendingCust),
            selectedMonth = "2026-12",
            dashboardPeriod = DashboardPeriod.AllTime,
            referenceTodayDate = "2026-12-15"
        )
        val hoistedListState = LazyListState()

        composeRule.setContent {
            MessManagerTheme {
                AdminCustomersScreen(
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onOpenCustomerDetail = {},
                    listState = hoistedListState
                )
            }
        }

        // Scroll pending card into view and verify 4-digit code badge
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_pend"))
        composeRule.onNodeWithTag("customer_card_code_c_pend", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("#7312", useUnmergedTree = true).assertIsDisplayed()

        // Scroll unassigned card into view and verify 4-digit code + No Package badge
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_nopkg"))
        composeRule.onNodeWithTag("customer_card_code_c_nopkg", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("#4821", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("customer_no_package_badge_c_nopkg", useUnmergedTree = true).assertIsDisplayed()

        // Scroll back up to filter bar and filter by No Package chip
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customers_search_input"))
        composeRule.onNodeWithTag("customer_billing_filter_no_package").performScrollTo().performClick()
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_nopkg"))
        composeRule.onNodeWithTag("customer_card_name_c_nopkg", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("customer_card_c_pend").fetchSemanticsNodes().isEmpty())

        // Reset filter to All Customers and search by "#4821"
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customers_search_input"))
        composeRule.onNodeWithTag("customer_billing_filter_all").performScrollTo().performClick()
        composeRule.onNodeWithTag("customers_search_input").performTextInput("#4821")
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_nopkg"))
        composeRule.onNodeWithTag("customer_card_name_c_nopkg", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("customer_card_c_pend").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun adminCustomerDetailScreen_showsFourDigitCodeAndNoPackageBadge() {
        val cust = CustomerProfile(
            id = "c_det",
            userId = "c_det",
            fullName = "Farhan",
            phone = "01733334444",
            customerCode = "5501",
            status = "active",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            packageId = "",
            packageName = "",
            packagePricePoisha = 0L
        )
        val data = AdminDashboardData(
            settings = MessSettings(messName = "Test Mess"),
            customers = listOf(cust),
            selectedMonth = "2026-12",
            referenceTodayDate = "2026-12-15"
        )

        composeRule.setContent {
            MessManagerTheme {
                AdminCustomerDetailScreen(
                    customer = cust,
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("customer_detail_code", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("#5501", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("customer_detail_no_package_badge", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun pendingSorting_ranksPendingRequestsAboveNonPending() {
        val activeAbs = AbsenceRequest(id = "a1", status = "approved", startDate = "2026-12-14")
        val pendAbs = AbsenceRequest(id = "a2", status = "pending", startDate = "2026-12-01")
        val sortedAbs = listOf(activeAbs, pendAbs).sortedWith(
            compareBy<AbsenceRequest> { if (it.status == "pending") 0 else 1 }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.startDate }
                .thenBy { it.id }
        )
        assertEquals("a2", sortedAbs.first().id)

        val verifiedPay = PaymentRecord(id = "p1", status = "verified", paymentDate = "2026-12-14")
        val pendPay = PaymentRecord(id = "p2", status = "pending", paymentDate = "2026-12-01")
        val sortedPay = listOf(verifiedPay, pendPay).sortedWith(
            compareBy<PaymentRecord> { if (it.status == "pending") 0 else 1 }
                .thenByDescending { it.paymentDate }
                .thenBy { it.id }
        )
        assertEquals("p2", sortedPay.first().id)
    }

    // endregion
}
