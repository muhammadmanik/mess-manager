package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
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
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.DashboardPeriod
import com.example.data.model.MessSettings
import com.example.data.model.PaymentAccountsConfig
import com.example.data.model.PaymentRecord
import com.example.data.model.RecentCustomItem
import com.example.ui.admin.AdminCustomersScreen
import com.example.ui.admin.AdminManualExtraFoodDialog
import com.example.ui.customer.AddExtraBillDialog
import com.example.ui.customer.CustomerDailyBillsScreen
import com.example.ui.customer.CustomerPendingScreen
import com.example.ui.customer.CustomerProfileScreen
import com.example.ui.customer.DailyBillEditorDialog
import com.example.ui.customer.SubmitPaymentDialog
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.CustomerDashboardData
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiAlignmentAndCyanTabsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun ensureFirebaseInitialized() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("AIzaSyTestKeyForRobolectricUiTests")
                    .setProjectId("test-mess-manager")
                    .build()
            )
        }
    }

    @Test
    fun dailyBillsSummaryCard_reusesTotalExtraBillLayoutWithPaidDueAndAllTimeLabel() {
        val customer = CustomerProfile(
            id = "c_daily",
            userId = "c_daily",
            fullName = "Daily Diner",
            status = "active",
            billingType = BillingType.DAILY_ITEMIZED.key
        )
        val bills = listOf(
            DailyBill(
                id = "b1",
                userId = "c_daily",
                billingMonth = "2026-12",
                billDate = "2026-12-10",
                items = listOf(
                    DailyBillLineItem(foodName = "Khichuri", quantity = 1L, unitPricePoisha = 12000L, subtotalPoisha = 12000L)
                ),
                itemCount = 1L,
                grandTotalPoisha = 12000L
            ),
            DailyBill(
                id = "b2",
                userId = "c_daily",
                billingMonth = "2026-11",
                billDate = "2026-11-20",
                items = listOf(
                    DailyBillLineItem(foodName = "Fish Curry", quantity = 1L, unitPricePoisha = 8000L, subtotalPoisha = 8000L)
                ),
                itemCount = 1L,
                grandTotalPoisha = 8000L
            )
        )
        val payments = listOf(
            PaymentRecord(
                id = "p1",
                userId = "c_daily",
                billingMonth = "2026-12",
                paymentDate = "2026-12-11",
                amountPoisha = 5000L,
                status = "verified",
                paymentType = "partial"
            )
        )

        composeRule.setContent {
            MessManagerTheme {
                var selectedPeriod by remember { mutableStateOf("2026-12") }
                CustomerDailyBillsScreen(
                    data = CustomerDashboardData(
                        customer = customer,
                        dailyBills = bills,
                        payments = payments,
                        selectedMonth = "2026-12",
                        referenceTodayDate = "2026-12-15"
                    ),
                    customer = customer,
                    selectedPeriod = selectedPeriod,
                    isBangla = false,
                    onSelectPeriod = { selectedPeriod = it },
                    onAddBillClick = {},
                    onEditBillClick = {},
                    onDeleteBillClick = {}
                )
            }
        }

        composeRule.onNodeWithTag("daily_bills_total_amount_card", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("daily_bills_period_label_text", useUnmergedTree = true)
            .assertTextContains("Total Daily Bill (December 2026)", substring = true)
        composeRule.onNodeWithText("1 item(s) recorded", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("daily_bills_paid_amount_text", useUnmergedTree = true)
            .assertTextContains("Paid: ৳50", substring = true)
            .assertTextContains("Due: ৳70", substring = true)
        composeRule.onNodeWithTag("daily_bills_total_amount_value", useUnmergedTree = true)
            .assertTextContains("৳120", substring = true)

        // Toggle Show All -> label reads All Time
        composeRule.onNodeWithTag("daily_bills_show_all_chip").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("daily_bills_period_label_text", useUnmergedTree = true)
            .assertTextContains("Total Daily Bill (All Time)", substring = true)
        composeRule.onNodeWithText("2 item(s) recorded", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("daily_bills_total_amount_value", useUnmergedTree = true)
            .assertTextContains("৳200", substring = true)
    }

    @Test
    fun customerPendingScreen_showsUserIdPaymentNumbersAndLanguageToggle() {
        val pendingCustomer = CustomerProfile(
            id = "u_pend",
            userId = "u_pend",
            fullName = "Sakib",
            phone = "01712345678",
            customerCode = "4821",
            status = "pending",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            initialAdvanceCompleted = true
        )
        val paymentAccounts = PaymentAccountsConfig(
            bkashNumber = "01700001111",
            nagadNumber = "01800002222",
            rocketNumber = "01900003333",
            bankName = "Dutch-Bangla Bank",
            bankAccountNumber = "1234567890"
        )
        var toggledToBangla: Boolean? = null

        composeRule.setContent {
            MessManagerTheme {
                var isBangla by remember { mutableStateOf(false) }
                CustomerPendingScreen(
                    data = CustomerDashboardData(
                        customer = pendingCustomer,
                        paymentAccounts = paymentAccounts
                    ),
                    customer = pendingCustomer,
                    isBangla = isBangla,
                    isSubmitting = false,
                    onUpdateContact = { _, _, _ -> },
                    onToggleLanguage = { bn ->
                        isBangla = bn
                        toggledToBangla = bn
                    },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("pending_user_id_text", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("User ID: #4821", substring = true)

        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("pending_payment_numbers_card"))
        composeRule.onNodeWithTag("pending_payment_numbers_card").assertIsDisplayed()
        composeRule.onNodeWithTag("pending_open_payment_numbers_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payment_info_bkash", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("payment_info_nagad", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("payment_info_rocket", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("payment_info_bank", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("close_payment_info_button").performClick()
        composeRule.waitForIdle()

        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("pending_language_card"))
        composeRule.onNodeWithTag("pending_language_card").assertIsDisplayed()
        composeRule.onNodeWithTag("pending_lang_en_chip").assertIsSelected()
        composeRule.onNodeWithTag("pending_lang_bn_chip").assertIsNotSelected()

        composeRule.onNodeWithTag("pending_lang_bn_chip").performClick()
        composeRule.waitForIdle()
        assertEquals(true, toggledToBangla)
        composeRule.onNodeWithTag("pending_lang_bn_chip").assertIsSelected()
    }

    @Test
    fun customerProfileScreen_keepsPaymentNumbersCardWorking() {
        val activeCustomer = CustomerProfile(
            id = "u_act",
            userId = "u_act",
            fullName = "Nadia",
            phone = "01711112222",
            customerCode = "6504",
            status = "active",
            billingType = BillingType.MONTHLY_PACKAGE.key,
            packageId = "p1",
            packageName = "Standard",
            packagePricePoisha = 350000L
        )
        val paymentAccounts = PaymentAccountsConfig(
            bkashNumber = "01799998888",
            nagadNumber = "01899997777"
        )

        composeRule.setContent {
            MessManagerTheme {
                CustomerProfileScreen(
                    data = CustomerDashboardData(
                        customer = activeCustomer,
                        paymentAccounts = paymentAccounts
                    ),
                    customer = activeCustomer,
                    isBangla = false,
                    isSubmitting = false,
                    isAdminPreview = false,
                    onToggleLanguage = {},
                    onUpdateContact = { _, _, _ -> },
                    onExitAdminPreview = {},
                    onSignOut = {}
                )
            }
        }

        composeRule.onAllNodes(hasScrollAction()).onFirst()
            .performScrollToNode(hasTestTag("customer_payment_numbers_card"))
        composeRule.onNodeWithTag("customer_payment_numbers_card").assertIsDisplayed()
        composeRule.onNodeWithTag("open_payment_numbers_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payment_info_bkash", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun submitPaymentDialog_placesCashFirstAndDefaultSelected() {
        composeRule.setContent {
            MessManagerTheme {
                SubmitPaymentDialog(
                    billingMonth = "2026-12",
                    suggestedDuePoisha = 120000L,
                    isBangla = false,
                    isSubmitting = false,
                    onDismiss = {},
                    onSubmit = { _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("customer_payment_method_cash").assertIsSelected()
        composeRule.onNodeWithTag("customer_payment_method_bkash").assertIsNotSelected()
        composeRule.onNodeWithTag("customer_payment_method_nagad").assertIsNotSelected()

        val cashLeft = composeRule.onNodeWithTag("customer_payment_method_cash").getBoundsInRoot().left
        val bkashLeft = composeRule.onNodeWithTag("customer_payment_method_bkash").getBoundsInRoot().left
        val nagadLeft = composeRule.onNodeWithTag("customer_payment_method_nagad").getBoundsInRoot().left

        assertTrue("Expected Cash before bKash ($cashLeft < $bkashLeft)", cashLeft < bkashLeft)
        assertTrue("Expected bKash before Nagad ($bkashLeft < $nagadLeft)", bkashLeft < nagadLeft)
    }

    @Test
    fun adminCustomersScreen_usesUserIdLabelWithoutFourDigitWording() {
        val data = AdminDashboardData(
            settings = MessSettings(messName = "Test Mess"),
            customers = emptyList(),
            selectedMonth = "2026-12",
            dashboardPeriod = DashboardPeriod.AllTime,
            referenceTodayDate = "2026-12-15"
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

        composeRule.onNodeWithText("Search by name, phone, email, or User ID...", useUnmergedTree = true)
            .assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("customers_search_input").fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun billPopups_recentlyAddedAndCustomTabsSwitchProperly() {
        val recent = listOf(
            RecentCustomItem(id = "r1", name = "Dim Bhuna", nameBn = "ডিম ভুনা", unitPricePoisha = 4000L)
        )
        val cust = CustomerProfile(id = "c1", userId = "c1", fullName = "Tariq", status = "active")

        composeRule.setContent {
            MessManagerTheme {
                AddExtraBillDialog(
                    data = CustomerDashboardData(customer = cust, recentCustomItems = recent),
                    isBangla = false,
                    isSubmitting = false,
                    onDismiss = {},
                    onSubmitBatch = { _, _, _, _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("mode_recent_extra_button").assertIsSelected()
        composeRule.onNodeWithTag("open_custom_extra_button").assertIsNotSelected()
        composeRule.onNodeWithTag("open_custom_extra_button").performClick()
        composeRule.onNodeWithTag("open_custom_extra_button").assertIsSelected()
    }

    @Test
    fun dailyBillEditorDialog_tabsSwitchProperly() {
        composeRule.setContent {
            MessManagerTheme {
                DailyBillEditorDialog(
                    recentCustomItems = emptyList(),
                    isBangla = false,
                    isSubmitting = false,
                    onDismiss = {},
                    onSubmit = { _, _, _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("daily_bill_mode_recent_button").assertIsSelected()
        composeRule.onNodeWithTag("daily_bill_mode_custom_button").performClick()
        composeRule.onNodeWithTag("daily_bill_mode_custom_button").assertIsSelected()
    }

    @Test
    fun adminManualExtraFoodDialog_tabsSwitchProperly() {
        val cust = CustomerProfile(id = "c1", userId = "c1", fullName = "Tariq", status = "active")

        composeRule.setContent {
            MessManagerTheme {
                AdminManualExtraFoodDialog(
                    customers = listOf(cust),
                    initialCustomer = cust,
                    isBangla = false,
                    isBusy = false,
                    onDismiss = {},
                    onSubmitBatch = { _, _, _, _, _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("manual_extra_mode_recent_button").assertIsSelected()
        composeRule.onNodeWithTag("manual_extra_mode_custom_button").performClick()
        composeRule.onNodeWithTag("manual_extra_mode_custom_button").assertIsSelected()
    }
}
