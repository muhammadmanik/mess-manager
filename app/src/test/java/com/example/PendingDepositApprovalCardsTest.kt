package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.PaymentRecord
import com.example.data.model.SecurityDeposit
import com.example.ui.admin.AdminCustomerListCard
import com.example.ui.customer.CustomerInactiveScreen
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PendingDepositApprovalCardsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun hasPendingSecurityDepositApproval_matchesBothMonthlyAndDailyAndClearsOnApproveOrReject() {
        val pendingMonthly = CustomerProfile(
            id = "c_monthly",
            userId = "c_monthly",
            fullName = "New Monthly",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            packageId = "pkg_3_meals",
            packageName = "3 Meals",
            packagePricePoisha = 380000L,
            initialAdvanceAmountPoisha = 200000L,
            securityDepositPoisha = 200000L,
            initialAdvanceCompleted = true,
            depositRequestStatus = "pending",
            status = "pending"
        )
        val pendingDepositMonthly = SecurityDeposit(
            id = "c_monthly",
            userId = "c_monthly",
            customerId = "c_monthly",
            originalAmountPoisha = 200000L,
            remainingAmountPoisha = 200000L,
            approvalStatus = "pending",
            depositDate = "2026-12-19"
        )
        assertTrue(pendingMonthly.hasPendingSecurityDepositApproval(pendingDepositMonthly))

        val pendingDaily = CustomerProfile(
            id = "c_daily",
            userId = "c_daily",
            fullName = "New Daily",
            billingType = BillingType.DAILY_ITEMIZED.key,
            initialAdvanceAmountPoisha = 150000L,
            securityDepositPoisha = 150000L,
            initialAdvanceCompleted = true,
            depositRequestStatus = "pending",
            status = "pending"
        )
        val pendingDepositDaily = SecurityDeposit(
            id = "c_daily",
            userId = "c_daily",
            customerId = "c_daily",
            originalAmountPoisha = 150000L,
            remainingAmountPoisha = 150000L,
            approvalStatus = "pending",
            depositDate = "2026-12-19"
        )
        assertTrue(pendingDaily.hasPendingSecurityDepositApproval(pendingDepositDaily))

        // After rejection
        val rejectedCust = pendingMonthly.copy(status = "rejected", depositRequestStatus = "rejected")
        val rejectedDep = pendingDepositMonthly.copy(approvalStatus = "rejected")
        assertFalse(rejectedCust.hasPendingSecurityDepositApproval(rejectedDep))

        // After re-submission
        val resubmittedCust = pendingMonthly.copy(status = "pending", depositRequestStatus = "pending")
        val resubmittedDep = pendingDepositMonthly.copy(approvalStatus = "pending", submissionCount = 2L)
        assertTrue(resubmittedCust.hasPendingSecurityDepositApproval(resubmittedDep))

        // After approval
        val approvedCust = pendingMonthly.copy(status = "active", depositRequestStatus = "approved")
        val approvedDep = pendingDepositMonthly.copy(approvalStatus = "approved")
        assertFalse(approvedCust.hasPendingSecurityDepositApproval(approvedDep))

        // Brand-new customer who hasn't submitted Security Deposit yet
        val unsubmitted = pendingMonthly.copy(
            initialAdvanceAmountPoisha = 0L,
            securityDepositPoisha = 0L,
            initialAdvanceCompleted = false,
            depositRequestStatus = null
        )
        assertFalse(unsubmitted.hasPendingSecurityDepositApproval(null))
    }

    @Test
    fun adminCustomerListCard_showsApproveAndRejectDynamicallyAndHidesWhenNotPending() {
        var hasPending by mutableStateOf(true)
        var isProcessing by mutableStateOf(false)
        var processingAction by mutableStateOf<String?>(null)
        var approveCount = 0
        var rejectCount = 0

        val customer = CustomerProfile(
            id = "cust_dep_1",
            userId = "cust_dep_1",
            fullName = "Karim Ahmed",
            phone = "+8801712345678",
            billingType = BillingType.DAILY_ITEMIZED.key,
            securityDepositPoisha = 200000L,
            initialAdvanceCompleted = true,
            depositRequestStatus = "pending",
            status = "pending"
        )

        composeRule.setContent {
            MessManagerTheme {
                AdminCustomerListCard(
                    customer = customer.copy(status = if (hasPending) "pending" else "active"),
                    remainingDuePoisha = 0L,
                    advanceCreditPoisha = 0L,
                    hasPendingDepositRequest = hasPending,
                    pendingDepositAmountPoisha = if (hasPending) 200000L else 0L,
                    pendingDepositDate = if (hasPending) "2026-12-19" else "",
                    isProcessingDepositAction = isProcessing,
                    processingDepositActionType = processingAction,
                    onApproveDeposit = if (hasPending) {
                        { approveCount++ }
                    } else null,
                    onRejectDeposit = if (hasPending) {
                        { rejectCount++ }
                    } else null,
                    isBangla = false,
                    onClick = {}
                )
            }
        }

        // Scenario 2: Pending banner + Approve & Reject visible
        composeRule.onNodeWithTag("customer_pending_deposit_banner_cust_dep_1", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("customer_approve_deposit_cust_dep_1").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("customer_reject_deposit_cust_dep_1").assertIsDisplayed().performClick()
        assertEquals(1, approveCount)
        assertEquals(1, rejectCount)

        // While processing, both buttons are disabled and spinner shows
        isProcessing = true
        processingAction = "approve"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_approve_deposit_cust_dep_1").assertIsNotEnabled()
        composeRule.onNodeWithTag("customer_reject_deposit_cust_dep_1").assertIsNotEnabled()
        composeRule.onNodeWithTag("customer_deposit_loading_cust_dep_1", useUnmergedTree = true).assertIsDisplayed()

        // Scenarios 3, 4, 6: Not pending -> banner & buttons completely removed
        isProcessing = false
        processingAction = null
        hasPending = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_pending_deposit_banner_cust_dep_1").assertDoesNotExist()
        composeRule.onNodeWithTag("customer_approve_deposit_cust_dep_1").assertDoesNotExist()
        composeRule.onNodeWithTag("customer_reject_deposit_cust_dep_1").assertDoesNotExist()

        // Scenario 5: Re-submitted -> banner & buttons reappear dynamically
        hasPending = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_pending_deposit_banner_cust_dep_1", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("customer_approve_deposit_cust_dep_1").assertIsDisplayed()
        composeRule.onNodeWithTag("customer_reject_deposit_cust_dep_1").assertIsDisplayed()
    }

    @Test
    fun customerInactiveScreen_rejectedShowsReasonAndAllowsResubmission() {
        var resubmitClicked = false
        val rejectedCustomer = CustomerProfile(
            id = "cust_rej_1",
            userId = "cust_rej_1",
            fullName = "Nadia Islam",
            status = "rejected",
            depositRequestStatus = "rejected",
            securityDepositRejectionReason = "Receipt photo unclear"
        )

        composeRule.setContent {
            MessManagerTheme {
                CustomerInactiveScreen(
                    customer = rejectedCustomer,
                    messPhone = "+8801700000000",
                    isBangla = false,
                    onResubmitDeposit = { resubmitClicked = true },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("rejected_resubmit_deposit_button")
            .assertIsDisplayed()
            .assertTextContains("Re-Submit", substring = true)
            .performClick()
        assertTrue(resubmitClicked)
    }

    @Test
    fun hasPendingSecurityDepositApproval_handlesPaymentFallbackStaleMismatchAndLegacyPending() {
        // 1. Pending payments/dep_* fallback when customer & security_deposits lack deposit fields
        val custWithOnlyPendingPayment = CustomerProfile(
            id = "cust_pay_only",
            userId = "uid_pay_only",
            fullName = "Payment Only User",
            status = "pending",
            initialAdvanceCompleted = false,
            securityDepositPoisha = 0L,
            initialAdvanceAmountPoisha = 0L,
            depositRequestStatus = null
        )
        val pendingPayment = PaymentRecord(
            id = "dep_init_cust_pay_only",
            userId = "uid_pay_only",
            customerId = "cust_pay_only",
            paymentType = "SECURITY_DEPOSIT",
            status = "PENDING",
            amountPoisha = 250000L,
            paymentDate = "2026-12-19"
        )
        assertTrue(
            custWithOnlyPendingPayment.hasPendingSecurityDepositApproval(
                securityDeposit = null,
                pendingDepositPayment = pendingPayment
            )
        )
        // Non-deposit or zero/tiny pending payment must NOT trigger approval buttons
        assertFalse(
            custWithOnlyPendingPayment.hasPendingSecurityDepositApproval(
                securityDeposit = null,
                pendingDepositPayment = pendingPayment.copy(paymentType = "partial")
            )
        )
        assertFalse(
            custWithOnlyPendingPayment.hasPendingSecurityDepositApproval(
                securityDeposit = null,
                pendingDepositPayment = pendingPayment.copy(amountPoisha = 50L)
            )
        )

        // 2. Stale opposite-doc conflict: customer says pending, deposit doc still says rejected
        val custPendingStaleDep = custWithOnlyPendingPayment.copy(
            depositRequestStatus = "pending",
            securityDepositPoisha = 200000L
        )
        val staleRejectedDep = SecurityDeposit(
            id = "cust_pay_only",
            userId = "uid_pay_only",
            customerId = "cust_pay_only",
            originalAmountPoisha = 200000L,
            approvalStatus = "rejected"
        )
        assertTrue(custPendingStaleDep.hasPendingSecurityDepositApproval(staleRejectedDep))

        // Reverse conflict: customer doc still says rejected, deposit doc says pending
        val staleRejectedCust = custWithOnlyPendingPayment.copy(
            status = "rejected",
            depositRequestStatus = "rejected",
            securityDepositPoisha = 200000L
        )
        val newPendingDep = staleRejectedDep.copy(approvalStatus = "PENDING")
        assertTrue(staleRejectedCust.hasPendingSecurityDepositApproval(newPendingDep))

        // 3. Legacy pending customer with submitted deposit amount but null requestStatus & false flag
        val legacyPending = CustomerProfile(
            id = "cust_legacy",
            userId = "uid_legacy",
            fullName = "Legacy Pending",
            status = "pending",
            initialAdvanceCompleted = false,
            securityDepositPoisha = 200000L,
            depositRequestStatus = null
        )
        assertTrue(legacyPending.hasPendingSecurityDepositApproval(null))

        // 4. Closed customer must never show pending approval buttons
        assertFalse(
            custPendingStaleDep.copy(status = "closed")
                .hasPendingSecurityDepositApproval(newPendingDep, pendingPayment)
        )
    }

    @Test
    fun adminDashboardData_resolvesDepositByUserIdPrefersPendingAndPaymentFallback() {
        val customer = CustomerProfile(
            id = "cust_doc_1",
            userId = "auth_uid_99",
            fullName = "Tariq Hasan",
            status = "pending",
            depositRequestStatus = null,
            initialAdvanceCompleted = false,
            securityDepositPoisha = 0L
        )
        val olderApprovedByCustomerId = SecurityDeposit(
            id = "dep_old",
            customerId = "cust_doc_1",
            userId = "auth_uid_99",
            originalAmountPoisha = 150000L,
            approvalStatus = "approved",
            depositDate = "2026-11-01",
            updatedAt = Timestamp(2000L, 0)
        )
        val pendingKeyedByUserId = SecurityDeposit(
            id = "auth_uid_99",
            customerId = "different_legacy_id",
            userId = "auth_uid_99",
            originalAmountPoisha = 300000L,
            approvalStatus = "pending",
            depositDate = "2026-12-19",
            updatedAt = Timestamp(1000L, 0)
        )
        val dashboardWithDupDeposits = AdminDashboardData(
            customers = listOf(customer),
            securityDeposits = listOf(olderApprovedByCustomerId, pendingKeyedByUserId)
        )

        val resolved = dashboardWithDupDeposits.securityDepositForCustomer(customer)
        assertNotNull(resolved)
        assertEquals("auth_uid_99", resolved?.id)
        assertTrue(dashboardWithDupDeposits.hasPendingDepositApproval(customer))
        assertEquals(300000L, dashboardWithDupDeposits.pendingDepositAmountPoisha(customer))
        assertEquals("2026-12-19", dashboardWithDupDeposits.pendingDepositDate(customer))

        // Payment-only fallback indexed by userId
        val payByUid = PaymentRecord(
            id = "dep_uid_1",
            userId = "auth_uid_99",
            customerId = "",
            paymentType = "security_deposit",
            status = "pending",
            amountPoisha = 220000L,
            paymentDate = "2026-12-18"
        )
        val dashboardWithPaymentOnly = AdminDashboardData(
            customers = listOf(customer),
            payments = listOf(payByUid)
        )
        assertTrue(dashboardWithPaymentOnly.hasPendingDepositApproval(customer))
        assertEquals(220000L, dashboardWithPaymentOnly.pendingDepositAmountPoisha(customer))
        assertEquals("2026-12-18", dashboardWithPaymentOnly.pendingDepositDate(customer))
    }

    @Test
    fun adminCustomerListCard_unsubmittedPendingShowsHintWithoutApproveOrRejectButtons() {
        val unsubmittedCustomer = CustomerProfile(
            id = "cust_unsub_1",
            userId = "uid_unsub_1",
            fullName = "New Registrant",
            status = "pending",
            initialAdvanceCompleted = false,
            securityDepositPoisha = 0L,
            depositRequestStatus = null
        )

        composeRule.setContent {
            MessManagerTheme {
                AdminCustomerListCard(
                    customer = unsubmittedCustomer,
                    remainingDuePoisha = 0L,
                    advanceCreditPoisha = 0L,
                    hasPendingDepositRequest = false,
                    pendingDepositAmountPoisha = 0L,
                    pendingDepositDate = "",
                    onApproveDeposit = null,
                    onRejectDeposit = null,
                    isBangla = false,
                    onClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("customer_awaiting_deposit_hint_cust_unsub_1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Awaiting Security Deposit", substring = true)
        composeRule.onNodeWithTag("customer_pending_deposit_banner_cust_unsub_1").assertDoesNotExist()
        composeRule.onNodeWithTag("customer_approve_deposit_cust_unsub_1").assertDoesNotExist()
        composeRule.onNodeWithTag("customer_reject_deposit_cust_unsub_1").assertDoesNotExist()
    }
}
