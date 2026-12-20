package com.example

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AbsenceRequest
import com.example.data.model.AdminRecord
import com.example.data.model.BillingCycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.MessSettings
import com.example.data.model.PaymentAccountsConfig
import com.example.data.model.PaymentRecord
import com.example.data.model.RejectionReasonCode
import com.example.data.model.UserAccount
import com.example.ui.admin.PaymentAccountsSettingsCard
import com.example.ui.admin.RecordPaymentAdminDialog
import com.example.ui.admin.StaffProfileSettingsCard
import com.example.ui.customer.CustomerPaymentAccountsDialog
import com.example.ui.customer.SubmitPaymentDialog
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import com.example.util.BillingCalculator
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaymentProfilesAndAbsenceDeductionTest {

    @get:Rule
    val composeRule = createComposeRule()

    // region 1. Dynamic Payment Sender Fields & Backward Compatibility

    @Test
    fun paymentSenderSpec_matchesRequiredBengaliLabelsAndValidation() {
        val bkash = MessLabels.paymentSenderSpec("bkash")
        assertTrue(bkash.requiresSender)
        assertFalse(bkash.isBankAccount)
        assertEquals("যে bKash নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", bkash.helperLabel)
        assertEquals("bKash নম্বর দিন", bkash.placeholder)

        val nagad = MessLabels.paymentSenderSpec("nagad")
        assertEquals("যে Nagad নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", nagad.helperLabel)
        assertEquals("Nagad নম্বর দিন", nagad.placeholder)

        val rocket = MessLabels.paymentSenderSpec("rocket")
        assertEquals("যে Rocket নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", rocket.helperLabel)
        assertEquals("Rocket নম্বর দিন", rocket.placeholder)

        val bank = MessLabels.paymentSenderSpec("bank_transfer")
        assertTrue(bank.requiresSender)
        assertTrue(bank.isBankAccount)
        assertEquals("যে অ্যাকাউন্ট বা কার্ড থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", bank.helperLabel)
        assertEquals("অ্যাকাউন্ট/কার্ড নম্বর দিন", bank.placeholder)

        val cash = MessLabels.paymentSenderSpec("cash")
        assertFalse(cash.requiresSender)
        assertTrue(MessLabels.isValidPaymentSender("cash", ""))
        assertFalse(MessLabels.isValidPaymentSender("bkash", ""))
        assertFalse(MessLabels.isValidPaymentSender("rocket", "12345"))
        assertTrue(MessLabels.isValidPaymentSender("bkash", "01712345678"))
        assertTrue(MessLabels.isValidPaymentSender("rocket", "017123456789"))
        assertTrue(MessLabels.isValidPaymentSender("bank_transfer", "AC-12345678"))
        assertFalse(MessLabels.isValidPaymentSender("bank_transfer", "12"))
    }

    @Test
    fun paymentRecord_displaySenderOrRef_preservesLegacyTransactionRef() {
        val senderNumRecord = PaymentRecord(
            paymentMethod = "bkash",
            senderNumber = "01711112222",
            transactionRef = "OLDREF123"
        )
        assertEquals("01711112222", senderNumRecord.displaySenderOrRef())
        assertFalse(senderNumRecord.isLegacyRefOnly())

        val senderAcctRecord = PaymentRecord(
            paymentMethod = "bank_transfer",
            senderAccount = "1234-5678-9012"
        )
        assertEquals("1234-5678-9012", senderAcctRecord.displaySenderOrRef())
        assertFalse(senderAcctRecord.isLegacyRefOnly())

        val legacyRecord = PaymentRecord(
            paymentMethod = "nagad",
            transactionRef = "TRX999"
        )
        assertEquals("TRX999", legacyRecord.displaySenderOrRef())
        assertTrue(legacyRecord.isLegacyRefOnly())

        val cashRecord = PaymentRecord(paymentMethod = "cash")
        assertNull(cashRecord.displaySenderOrRef())
        assertFalse(cashRecord.isLegacyRefOnly())
    }

    @Test
    fun submitPaymentDialog_dynamicSenderLabelsAndCashHidesField() {
        var submittedMethod = ""
        var submittedSender: String? = "unset"

        composeRule.setContent {
            MessManagerTheme {
                SubmitPaymentDialog(
                    billingMonth = "2026-12",
                    suggestedDuePoisha = 200000L,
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

        // Default is Cash -> sender field hidden, submit button enabled immediately
        composeRule.onNodeWithTag("customer_payment_sender_input").assertDoesNotExist()
        composeRule.onNodeWithTag("submit_payment_confirm_button").assertIsEnabled()

        // Switch to bKash -> sender field required, button disabled until valid
        composeRule.onNodeWithTag("customer_payment_method_bkash").performClick()
        composeRule.onNodeWithTag("customer_payment_sender_helper")
            .assertTextContains("যে bKash নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", substring = true)
        composeRule.onNodeWithTag("submit_payment_confirm_button").assertIsNotEnabled()

        // Switch to Rocket
        composeRule.onNodeWithTag("customer_payment_method_rocket").performClick()
        composeRule.onNodeWithTag("customer_payment_sender_helper")
            .assertTextContains("যে Rocket নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", substring = true)
        composeRule.onNodeWithTag("customer_payment_sender_input").performTextInput("017123456789")
        composeRule.onNodeWithTag("submit_payment_confirm_button").assertIsEnabled()

        // Switch back to Cash -> hides sender field and stays enabled
        composeRule.onNodeWithTag("customer_payment_method_cash").performClick()
        composeRule.onNodeWithTag("customer_payment_sender_input").assertDoesNotExist()
        composeRule.onNodeWithTag("submit_payment_confirm_button").assertIsEnabled()
        composeRule.onNodeWithTag("submit_payment_confirm_button").performClick()

        assertEquals("cash", submittedMethod)
        assertNull(submittedSender)
    }

    @Test
    fun recordPaymentAdminDialog_requiresSenderForDigitalAndAllowsCash() {
        val customer = CustomerProfile(id = "c1", userId = "c1", fullName = "Tariqul", status = "active")
        var submittedMethod = ""
        var submittedSender: String? = null

        composeRule.setContent {
            MessManagerTheme {
                RecordPaymentAdminDialog(
                    customers = listOf(customer),
                    initialCustomer = customer,
                    billingMonth = "2026-12",
                    isBangla = true,
                    isBusy = false,
                    onDismiss = {},
                    onSubmit = { _, _, method, _, sender, _, _ ->
                        submittedMethod = method
                        submittedSender = sender
                    }
                )
            }
        }

        // Default is Cash -> no sender input, button enabled
        composeRule.onNodeWithTag("admin_payment_sender_input").assertDoesNotExist()
        composeRule.onNodeWithTag("record_payment_confirm_button").assertIsEnabled()

        // Select Nagad -> requires sender
        composeRule.onNodeWithTag("admin_payment_method_nagad").performClick()
        composeRule.onNodeWithTag("admin_payment_sender_helper")
            .assertTextContains("যে Nagad নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন", substring = true)
        composeRule.onNodeWithTag("record_payment_confirm_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("admin_payment_sender_input").performTextInput("01812345678")
        composeRule.onNodeWithTag("record_payment_confirm_button").assertIsEnabled()
        composeRule.onNodeWithTag("record_payment_confirm_button").performClick()

        assertEquals("nagad", submittedMethod)
        assertEquals("01812345678", submittedSender)
    }

    // endregion

    // region 2. Owner Payment Accounts & Customer Read-Only View

    @Test
    fun paymentAccountsSettingsCard_hiddenForRegularAdmin_visibleForRootOwner() {
        composeRule.setContent {
            MessManagerTheme {
                PaymentAccountsSettingsCard(
                    initialConfig = PaymentAccountsConfig(bkashNumber = "01700000001"),
                    isRootOwner = false,
                    isBangla = false,
                    isBusy = false,
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithTag("payment_accounts_settings_card").assertDoesNotExist()
    }

    @Test
    fun paymentAccountsSettingsCard_visibleForRootOwner() {
        composeRule.setContent {
            MessManagerTheme {
                PaymentAccountsSettingsCard(
                    initialConfig = PaymentAccountsConfig(bkashNumber = "01700000001"),
                    isRootOwner = true,
                    isBangla = false,
                    isBusy = false,
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithTag("payment_accounts_settings_card").assertIsDisplayed()
    }

    @Test
    fun customerPaymentAccountsDialog_showsNotSetAndCopiesConfiguredNumber() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.clearPrimaryClip()

        composeRule.setContent {
            MessManagerTheme {
                CustomerPaymentAccountsDialog(
                    paymentAccounts = PaymentAccountsConfig(
                        bkashNumber = "01799887766",
                        nagadNumber = "",
                        rocketNumber = "",
                        bankAccountNumber = "2050123456",
                        bankName = "Islami Bank"
                    ),
                    isBangla = false,
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("payment_info_bkash").assertIsDisplayed()
        composeRule.onNodeWithText("01799887766").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_payment_info_bkash").performClick()

        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals("01799887766", copied)

        composeRule.onNodeWithTag("payment_info_bank").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Islami Bank").assertIsDisplayed()
    }

    // endregion

    // region 3. Staff Profile & Rejection Attribution

    @Test
    fun adminDashboardData_currentAdminPhone_neverFallsBackToShopPhone() {
        val shopSettings = MessSettings(messName = "Green Mess", phone = "01999999999")
        val dataWithoutPersonalPhone = AdminDashboardData(
            currentAdminId = "admin1",
            userAccount = UserAccount(userId = "admin1", fullName = "Rafiq", phone = ""),
            authorizedAdmins = listOf(AdminRecord(uid = "admin1", label = "Rafiq", phone = null)),
            settings = shopSettings
        )
        assertEquals("", dataWithoutPersonalPhone.currentAdminPhone)

        val msgBn = RejectionReasonCode.UNKNOWN.buildCustomerMessageBn(
            rejectedByName = "Rafiq",
            rejectedByPhone = dataWithoutPersonalPhone.currentAdminPhone
        )
        assertFalse(msgBn.contains("01999999999"))
        assertFalse(msgBn.contains("null", ignoreCase = true))
        assertTrue(msgBn.contains("Rafiq"))

        val dataWithPersonalPhone = AdminDashboardData(
            currentAdminId = "admin1",
            userAccount = UserAccount(userId = "admin1", fullName = "Rafiq", phone = "+8801712345678"),
            settings = shopSettings
        )
        assertEquals("+8801712345678", dataWithPersonalPhone.currentAdminPhone)
        val msgEn = RejectionReasonCode.INCORRECT_DEPOSIT.buildCustomerMessageEn(
            rejectedByName = "Rafiq",
            rejectedByPhone = dataWithPersonalPhone.currentAdminPhone
        )
        assertTrue(msgEn.contains("Rafiq"))
        assertTrue(msgEn.contains("+8801712345678"))
        assertFalse(msgEn.contains("01999999999"))
    }

    @Test
    fun staffProfileSettingsCard_validatesBangladeshPhoneBeforeSave() {
        var savedName: String? = null
        var savedPhone: String? = null

        composeRule.setContent {
            MessManagerTheme {
                StaffProfileSettingsCard(
                    data = AdminDashboardData(
                        currentAdminId = "owner1",
                        userAccount = UserAccount(userId = "owner1", fullName = "Manik", phone = ""),
                        settings = MessSettings(phone = "01999999999")
                    ),
                    isBangla = false,
                    isBusy = false,
                    onSave = { name, phone ->
                        savedName = name
                        savedPhone = phone
                    }
                )
            }
        }

        // Invalid phone shows validation error and does not invoke onSave
        composeRule.onNodeWithTag("staff_profile_phone_input").performTextInput("12345")
        composeRule.onNodeWithTag("staff_profile_save_button").performClick()
        composeRule.onNodeWithTag("staff_profile_error").assertIsDisplayed()
        assertNull(savedName)

        // Valid BD phone saves properly
        composeRule.onNodeWithTag("staff_profile_phone_input").performTextClearance()
        composeRule.onNodeWithTag("staff_profile_phone_input").performTextInput("01712345678")
        composeRule.onNodeWithTag("staff_profile_save_button").performClick()
        assertEquals("Manik", savedName)
        assertEquals("01712345678", savedPhone)
    }

    // endregion

    // region 4. Package-Based Fixed Absence Deduction Math

    @Test
    fun fixedAbsenceDeduction_3800PackageWith100Deduction_exactZeroDriftMath() {
        val pkgPrice = 380000L // ৳3,800.00
        val fixedDeduction = 10000L // ৳100.00

        // Daily rate = 3800 / 30 = 126.67 (12667 poisha)
        val netAbsentDaily = BillingCalculator.calculateFixedAbsenceNetDailyPoisha(
            packagePricePoisha = pkgPrice,
            fixedDeductionPerDayPoisha = fixedDeduction,
            divisor = 30
        )
        assertEquals(2667L, netAbsentDaily) // ৳26.67

        // 1 absent day deduction = ৳100.00
        assertEquals(
            10000L,
            BillingCalculator.calculateFixedAbsenceDeductionForDaysPoisha(pkgPrice, fixedDeduction, 1, 30)
        )
        // 5 absent days deduction = ৳500.00
        assertEquals(
            50000L,
            BillingCalculator.calculateFixedAbsenceDeductionForDaysPoisha(pkgPrice, fixedDeduction, 5, 30)
        )

        val customer = CustomerProfile(
            id = "c1",
            userId = "c1",
            fullName = "Sajib",
            packageId = "pkg_3800",
            packageName = "Standard",
            packagePricePoisha = pkgPrice,
            absenceDeductionPerDayPoisha = fixedDeduction,
            mealsPerDay = 3L,
            joiningDate = "2026-01-01",
            mealStartingDate = "2026-01-01",
            status = "active",
            billingType = BillingType.MONTHLY_PACKAGE.key
        )

        // 30-day month (April 2026) with 1 approved absent day -> exact ৳3,700.00
        val oneDayAbsence = listOf(
            AbsenceRequest(
                id = "a1",
                userId = "c1",
                customerId = "c1",
                billingMonth = "2026-04",
                startDate = "2026-04-05",
                endDate = "2026-04-05",
                daysCount = 1L,
                absenceType = "full_day",
                status = "approved"
            )
        )
        val summary1Day = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-04",
            extraFoodEntries = emptyList(),
            absenceRequests = oneDayAbsence,
            payments = emptyList(),
            storedBill = null,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-04-30"
        )
        assertEquals(380000L, summary1Day.packagePricePoisha)
        assertEquals(10000L, summary1Day.absenceDeductionPoisha)
        assertEquals(370000L, summary1Day.totalBillPoisha)
        assertEquals(1, summary1Day.eligibleAbsenceDays)

        // Day 4 cum = round(4*380000/30) = 50667; Day 5 cum = round((4*380000+80000)/30) = 53333; delta = 2666 (zero cumulative drift)
        val absentDayRow = summary1Day.dailyBreakdown!!.days.first { it.dateIso == "2026-04-05" }
        assertTrue(absentDayRow.isAbsence)
        assertEquals(2666L, absentDayRow.dailyChargePoisha)
        assertEquals(370000L, summary1Day.dailyBreakdown!!.days.last().cumulativePackagePoisha)

        // 5 approved absent days -> exact ৳3,300.00
        val fiveDayAbsence = listOf(
            AbsenceRequest(
                id = "a5",
                userId = "c1",
                customerId = "c1",
                billingMonth = "2026-04",
                startDate = "2026-04-01",
                endDate = "2026-04-05",
                daysCount = 5L,
                absenceType = "full_day",
                status = "approved"
            )
        )
        val summary5Days = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-04",
            extraFoodEntries = emptyList(),
            absenceRequests = fiveDayAbsence,
            payments = emptyList(),
            storedBill = null,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-04-30"
        )
        assertEquals(50000L, summary5Days.absenceDeductionPoisha)
        assertEquals(330000L, summary5Days.totalBillPoisha)
        assertEquals(5, summary5Days.eligibleAbsenceDays)

        // 7 approved absent days -> capped at 5 deductible days (2 non-deductible full-rate days)
        val sevenDayAbsence = listOf(
            AbsenceRequest(
                id = "a7",
                userId = "c1",
                customerId = "c1",
                billingMonth = "2026-04",
                startDate = "2026-04-01",
                endDate = "2026-04-07",
                daysCount = 7L,
                absenceType = "full_day",
                status = "approved"
            )
        )
        val summary7Days = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-04",
            extraFoodEntries = emptyList(),
            absenceRequests = sevenDayAbsence,
            payments = emptyList(),
            storedBill = null,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-04-30"
        )
        assertEquals(5, summary7Days.eligibleAbsenceDays)
        assertEquals(2, summary7Days.nonDeductibleAbsenceDays)
        assertEquals(50000L, summary7Days.absenceDeductionPoisha)
        assertEquals(330000L, summary7Days.totalBillPoisha)
    }

    @Test
    fun fixedAbsenceDeduction_clampsAtZero_whenDeductionExceedsDailyRate() {
        val pkgPrice = 380000L // Daily = 126.67
        val hugeDeduction = 15000L // ৳150.00 > ৳126.67

        val netAbsentDaily = BillingCalculator.calculateFixedAbsenceNetDailyPoisha(
            packagePricePoisha = pkgPrice,
            fixedDeductionPerDayPoisha = hugeDeduction,
            divisor = 30
        )
        assertEquals(0L, netAbsentDaily)

        val deductionFor1Day = BillingCalculator.calculateFixedAbsenceDeductionForDaysPoisha(
            packagePricePoisha = pkgPrice,
            fixedDeductionPerDayPoisha = hugeDeduction,
            eligibleDays = 1,
            divisor = 30
        )
        assertEquals(12667L, deductionFor1Day) // Never exceeds daily rate
    }

    @Test
    fun fixedAbsenceDeduction_legacyNullPreservesFullDayDeduction_andSnapshotProtectsHistory() {
        val legacyCustomer = CustomerProfile(
            id = "c2",
            userId = "c2",
            fullName = "Legacy User",
            packageId = "pkg_legacy",
            packageName = "Old Plan",
            packagePricePoisha = 300000L, // ৳3,000 / 30 = ৳100/day
            absenceDeductionPerDayPoisha = null,
            mealsPerDay = 3L,
            joiningDate = "2026-01-01",
            mealStartingDate = "2026-01-01",
            status = "active",
            billingType = BillingType.MONTHLY_PACKAGE.key
        )
        val oneDayAbsence = listOf(
            AbsenceRequest(
                id = "la1",
                userId = "c2",
                customerId = "c2",
                billingMonth = "2026-04",
                startDate = "2026-04-10",
                endDate = "2026-04-10",
                daysCount = 1L,
                absenceType = "full_day",
                status = "approved"
            )
        )
        val legacySummary = BillingCalculator.computeCustomerMonthSummary(
            customer = legacyCustomer,
            billingMonth = "2026-04",
            extraFoodEntries = emptyList(),
            absenceRequests = oneDayAbsence,
            payments = emptyList(),
            storedBill = null,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-04-30"
        )
        assertEquals(10000L, legacySummary.absenceDeductionPoisha) // full day = ৳100
        assertEquals(290000L, legacySummary.totalBillPoisha) // ৳2,900
        assertEquals(0L, legacySummary.dailyBreakdown!!.days.first { it.dateIso == "2026-04-10" }.dailyChargePoisha)

        // Historical snapshot protection: stored bill snapshots ৳50/day deduction even after customer updated to ৳100/day
        val editedCustomer = legacyCustomer.copy(
            packagePricePoisha = 380000L,
            absenceDeductionPerDayPoisha = 10000L
        )
        val historicalBill = BillingCycle(
            userId = "c2",
            customerId = "c2",
            billingMonth = "2026-04",
            packageId = "pkg_legacy",
            packageName = "Old Plan",
            packagePricePoisha = 300000L,
            absenceDeductionPerDayPoisha = 5000L,
            locked = false
        )
        val snapshotSummary = BillingCalculator.computeCustomerMonthSummary(
            customer = editedCustomer,
            billingMonth = "2026-04",
            extraFoodEntries = emptyList(),
            absenceRequests = oneDayAbsence,
            payments = emptyList(),
            storedBill = historicalBill,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-04-30"
        )
        assertEquals(5000L, snapshotSummary.absenceDeductionPoisha)
        assertEquals(295000L, snapshotSummary.totalBillPoisha)
    }

    @Test
    fun dailyItemizedCustomer_completelyUnaffectedByFixedAbsenceDeduction() {
        val dailyCustomer = CustomerProfile(
            id = "d1",
            userId = "d1",
            fullName = "Daily User",
            packagePricePoisha = 0L,
            absenceDeductionPerDayPoisha = 10000L, // ignored for daily_itemized
            joiningDate = "2026-01-01",
            mealStartingDate = "2026-01-01",
            status = "active",
            billingType = BillingType.DAILY_ITEMIZED.key
        )
        val summary = BillingCalculator.computeCustomerMonthSummary(
            customer = dailyCustomer,
            billingMonth = "2026-04",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = emptyList(),
            storedBill = null,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-04-30",
            dailyBills = listOf(
                DailyBill(
                    id = "db1",
                    userId = "d1",
                    customerId = "d1",
                    billingMonth = "2026-04",
                    billDate = "2026-04-05",
                    items = listOf(
                        DailyBillLineItem(
                            foodName = "Chicken Curry",
                            quantity = 1L,
                            unitPricePoisha = 12000L,
                            subtotalPoisha = 12000L
                        )
                    ),
                    itemCount = 1L,
                    grandTotalPoisha = 12000L,
                    status = "active"
                )
            )
        )
        assertEquals(0L, summary.absenceDeductionPoisha)
        assertEquals(12000L, summary.dailyBillsPoisha)
        assertEquals(12000L, summary.totalBillPoisha)
    }

    // endregion
}
