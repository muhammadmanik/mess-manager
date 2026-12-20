package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.CustomerStatus
import com.example.data.model.MealPackage
import com.example.data.model.RejectionReasonCode
import com.example.data.model.SecurityDeposit
import com.example.ui.admin.AdminCustomersScreen
import com.example.ui.admin.CustomerEditorDialog
import com.example.ui.admin.RejectionReasonPickerDialog
import com.example.ui.customer.CustomerInactiveScreen
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CustomersStatusTabsAndRejectionFlowTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rejectionReasonPickerDialog_requiresSelectionAndReturnsReasonAndNote() {
        var confirmedCode: RejectionReasonCode? = null
        var confirmedNote: String? = null

        composeRule.setContent {
            MessManagerTheme {
                RejectionReasonPickerDialog(
                    customerName = "Rahim Mia",
                    depositAmountPoisha = 200000L,
                    reviewerName = "Karim Admin",
                    reviewerPhone = "01711112222",
                    isBangla = true,
                    isBusy = false,
                    onDismiss = {},
                    onConfirm = { code, note ->
                        confirmedCode = code
                        confirmedNote = note
                    }
                )
            }
        }

        // Disabled until a mandatory reason is chosen
        composeRule.onNodeWithTag("confirm_reject_deposit_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("rejection_reason_option_incorrect_deposit")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rejection_reason_preview")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Karim Admin", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("01711112222", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("reject_deposit_reason_input")
            .performScrollTo()
            .performTextInput("Expected 3000 BDT")
        composeRule.onNodeWithTag("confirm_reject_deposit_button")
            .assertIsEnabled()
            .performClick()

        assertEquals(RejectionReasonCode.INCORRECT_DEPOSIT, confirmedCode)
        assertEquals("Expected 3000 BDT", confirmedNote)
    }

    @Test
    fun customerEditorDialog_settingRejectedOpensMandatoryReasonPicker() {
        var savedStatus: String? = null
        var savedReasonCode: RejectionReasonCode? = null
        var savedNote: String? = null

        val existingPending = CustomerProfile(
            id = "cust_ed_1",
            userId = "cust_ed_1",
            fullName = "Sajib Roy",
            phone = "01722223333",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            packageId = "pkg_3",
            packageName = "3 Meals",
            packagePricePoisha = 360000L,
            joiningDate = "2026-12-01",
            mealStartingDate = "2026-12-05",
            initialAdvanceAmountPoisha = 200000L,
            securityDepositPoisha = 200000L,
            status = "pending"
        )
        val pkg = MealPackage(id = "pkg_3", name = "3 Meals", mealsPerDay = 3L, pricePoisha = 360000L, active = true)

        composeRule.setContent {
            MessManagerTheme {
                CustomerEditorDialog(
                    existing = existingPending,
                    packages = listOf(pkg),
                    isBangla = false,
                    isBusy = false,
                    reviewerName = "Owner Name",
                    reviewerPhone = "01800001111",
                    onDismiss = {},
                    onSaveWithRejection = { _, _, _, _, _, _, _, status, _, reasonCode, note ->
                        savedStatus = status
                        savedReasonCode = reasonCode
                        savedNote = note
                    }
                )
            }
        }

        composeRule.onNodeWithTag("customer_editor_status_row")
            .performScrollTo()
            .performScrollToNode(hasTestTag("customer_editor_status_rejected"))
        composeRule.onNodeWithTag("customer_editor_status_rejected")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_editor_save_button")
            .assertIsEnabled()
            .assertTextContains("Select Reason", substring = true)
            .performClick()
        composeRule.waitForIdle()

        // Reason picker appears with confirm disabled until picked
        composeRule.onNodeWithTag("reject_deposit_dialog").assertExists()
        composeRule.onNodeWithTag("rejection_reason_option_unknown")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_reject_deposit_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("rejection_reason_option_wrong_billing_system")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_reject_deposit_button")
            .assertIsEnabled()
            .performClick()

        assertEquals("rejected", savedStatus)
        assertEquals(RejectionReasonCode.WRONG_BILLING_SYSTEM, savedReasonCode)
        assertEquals(null, savedNote)
    }

    @Test
    fun adminCustomersScreen_showsAllSixTabsAndMovesRejectedUnbilledCustomerToRejectedTab() {
        assertEquals(
            listOf("all", "active", "inactive", "rejected", "pending", "closed"),
            CustomerStatus.filterKeys
        )

        val unbilledPending = CustomerProfile(
            id = "c_rej_flow",
            userId = "c_rej_flow",
            fullName = "Unbilled Candidate",
            phone = "01733334444",
            billingType = BillingType.DAILY_ITEMIZED.key,
            status = "pending",
            depositRequestStatus = "pending",
            initialAdvanceCompleted = true,
            securityDepositPoisha = 200000L
        )
        val unbilledInactive = CustomerProfile(
            id = "c_inact_unbilled",
            userId = "c_inact_unbilled",
            fullName = "Inactive Unbilled",
            phone = "01744445555",
            billingType = BillingType.DAILY_ITEMIZED.key,
            status = "inactive"
        )
        val unbilledClosed = CustomerProfile(
            id = "c_closed_unbilled",
            userId = "c_closed_unbilled",
            fullName = "Closed Unbilled",
            phone = "01755556666",
            billingType = BillingType.DAILY_ITEMIZED.key,
            status = "closed"
        )
        var targetCustomer by mutableStateOf(unbilledPending)

        composeRule.setContent {
            MessManagerTheme {
                AdminCustomersScreen(
                    data = AdminDashboardData(
                        customers = listOf(targetCustomer, unbilledInactive, unbilledClosed),
                        selectedMonth = "2026-12",
                        referenceTodayDate = "2026-12-20"
                    ),
                    isBangla = false,
                    isBusy = false,
                    onOpenCustomerDetail = {}
                )
            }
        }

        composeRule.onNodeWithTag("customer_filter_all").assertTextContains("All (3)")
        composeRule.onNodeWithTag("customer_filter_active").assertTextContains("Active (0)")
        composeRule.onNodeWithTag("customer_filter_inactive").assertTextContains("Inactive (1)")
        composeRule.onNodeWithTag("customer_filter_rejected").assertTextContains("Rejected (0)")
        composeRule.onNodeWithTag("customer_filter_pending").assertTextContains("Pending (1)")
        composeRule.onNodeWithTag("customer_filter_closed").assertTextContains("Closed (1)")

        // Rejecting the pending unbilled customer immediately moves them from Pending -> Rejected
        targetCustomer = unbilledPending.copy(
            status = "rejected",
            depositRequestStatus = "rejected",
            rejectionReasonCode = RejectionReasonCode.UNKNOWN.key
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("customer_filter_all").assertTextContains("All (3)")
        composeRule.onNodeWithTag("customer_filter_pending").assertTextContains("Pending (0)")
        composeRule.onNodeWithTag("customer_filter_rejected").assertTextContains("Rejected (1)")

        composeRule.onNodeWithTag("customer_filter_rejected").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customers_lazy_column")
            .performScrollToNode(hasTestTag("customer_card_c_rej_flow"))
        composeRule.onNodeWithTag("customer_card_c_rej_flow").assertIsDisplayed()
    }

    @Test
    fun dynamicRejectionMessages_matchTemplatesAndHandleNullReviewerGracefully() {
        val unknownMsg = RejectionReasonCode.UNKNOWN.buildCustomerMessageBn("Admin Karim", "01712345678")
        assertEquals(
            "অ্যাডমিন আপনাকে চিনতে পারেনি, অনুগ্রহ করে অ্যাডমিন (Admin Karim) এর সাথে যোগাযোগ করুন। 01712345678",
            unknownMsg
        )
        val incorrectDepositMsg = RejectionReasonCode.INCORRECT_DEPOSIT.buildCustomerMessageBn("Admin Karim", "01712345678")
        assertEquals(
            "আপনি ভুল ডিপোজিট অ্যামাউন্ট দিয়েছেন, পুনরায় অ্যাপ্রুভাল রিকোয়েস্ট পাঠানোর জন্য অ্যাডমিনের সাথে যোগাযোগ করুন। (Admin Karim · 01712345678)",
            incorrectDepositMsg
        )
        val wrongBillingMsg = RejectionReasonCode.WRONG_BILLING_SYSTEM.buildCustomerMessageBn("Admin Karim", "01712345678")
        assertEquals(
            "আপনি ভুল বিলিং সিস্টেম নির্বাচন করেছেন, পুনরায় অ্যাপ্রুভাল রিকোয়েস্ট পাঠানোর জন্য অ্যাডমিনের সাথে যোগাযোগ করুন। (Admin Karim · 01712345678)",
            wrongBillingMsg
        )

        // Missing/null reviewer metadata never renders "null"
        val fallbackMsg = CustomerProfile(
            id = "c_null",
            status = "rejected",
            rejectionReasonCode = RejectionReasonCode.UNKNOWN.key,
            rejectedByName = null,
            rejectedByPhone = null
        ).displayRejectionMessage(isBangla = true, fallbackAdminName = "", fallbackAdminPhone = "")
        assertFalse(fallbackMsg.contains("null", ignoreCase = true))
        assertTrue(fallbackMsg.contains("অ্যাডমিন"))

        // Locked rejected screen hides resubmit button and shows dynamic Bangla message
        composeRule.setContent {
            MessManagerTheme {
                CustomerInactiveScreen(
                    customer = CustomerProfile(
                        id = "c_locked",
                        status = "rejected",
                        rejectionReasonCode = RejectionReasonCode.WRONG_BILLING_SYSTEM.key,
                        rejectedByName = "Rahim Owner",
                        rejectedByPhone = "01900001111"
                    ),
                    messPhone = "01900001111",
                    messOwnerName = "Rahim Owner",
                    isBangla = true,
                    onResubmitDeposit = null,
                    onSignOut = {}
                )
            }
        }
        composeRule.onNodeWithTag("rejected_dynamic_message")
            .assertIsDisplayed()
            .assertTextContains(
                "আপনি ভুল বিলিং সিস্টেম নির্বাচন করেছেন, পুনরায় অ্যাপ্রুভাল রিকোয়েস্ট পাঠানোর জন্য অ্যাডমিনের সাথে যোগাযোগ করুন। (Rahim Owner · 01900001111)"
            )
        composeRule.onNodeWithTag("rejected_resubmit_deposit_button").assertDoesNotExist()
        composeRule.onNodeWithTag("rejected_awaiting_admin_hint").assertIsDisplayed()
    }

    @Test
    fun rependingFlow_hidesApprovalButtonsUntilResubmittedThenRestoresThem() {
        val rejectedDep = SecurityDeposit(
            id = "c_repend",
            userId = "c_repend",
            customerId = "c_repend",
            originalAmountPoisha = 200000L,
            remainingAmountPoisha = 200000L,
            approvalStatus = "rejected"
        )
        // Admin moves Rejected -> Pending (clears active rejection lock & depositRequestStatus, keeps dep approvalStatus="rejected")
        val movedToPending = CustomerProfile(
            id = "c_repend",
            userId = "c_repend",
            fullName = "Re-Pending Member",
            status = "pending",
            initialAdvanceCompleted = false,
            depositRequestStatus = null,
            securityDepositPoisha = 200000L,
            rejectionReasonCode = null
        )
        assertFalse(movedToPending.hasPendingSecurityDepositApproval(rejectedDep, null))

        // Customer edits details and re-submits -> depositRequestStatus & dep approvalStatus become "pending"
        val resubmitted = movedToPending.copy(
            initialAdvanceCompleted = true,
            depositRequestStatus = "pending",
            securityDepositPoisha = 250000L
        )
        val resubmittedDep = rejectedDep.copy(
            originalAmountPoisha = 250000L,
            remainingAmountPoisha = 250000L,
            approvalStatus = "pending",
            submissionCount = 2L
        )
        assertTrue(resubmitted.hasPendingSecurityDepositApproval(resubmittedDep, null))
    }
}
