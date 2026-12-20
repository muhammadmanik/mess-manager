package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminPromotionEligibilityResult
import com.example.data.model.AdminPromotionValidator
import com.example.data.model.AdminRecord
import com.example.data.model.AppNotification
import com.example.data.model.CustomerProfile
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.ExtraFoodItem
import com.example.data.model.MealPackage
import com.example.ui.admin.AdminCustomerListCard
import com.example.ui.admin.AdminDashboardOverview
import com.example.ui.admin.GrantAdminAccessDialog
import com.example.ui.customer.AddExtraBillDialog
import com.example.ui.customer.CustomerNotificationsDialog
import com.example.ui.theme.MessManagerTheme
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.CustomerDashboardData
import com.example.util.BillingCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiAndAdminPromotionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun adminPromotionValidator_enforcesRootOwnerAndActiveCustomerOnlyAcrossAllStatuses() {
        val ownerUid = "owner_1"
        val activeCustomer = CustomerProfile(
            id = "u_active",
            userId = "u_active",
            fullName = "Rahim Active",
            status = "active"
        )
        val pendingCustomer = activeCustomer.copy(id = "u_pending", userId = "u_pending", status = "pending")
        val inactiveCustomer = activeCustomer.copy(id = "u_inactive", userId = "u_inactive", status = "inactive")
        val rejectedCustomer = activeCustomer.copy(id = "u_rejected", userId = "u_rejected", status = "rejected")
        val closedCustomer = activeCustomer.copy(id = "u_closed", userId = "u_closed", status = "closed")
        val managedCustomer = activeCustomer.copy(id = "c_managed", userId = "managed_c_managed", status = "active")

        assertEquals(
            AdminPromotionEligibilityResult.Eligible,
            AdminPromotionValidator.evaluateCustomerEligibility(
                customer = activeCustomer,
                isActorRootOwner = true,
                actorUid = ownerUid,
                existingAdminUids = emptySet()
            )
        )

        assertTrue(
            AdminPromotionValidator.evaluateCustomerEligibility(
                customer = activeCustomer,
                isActorRootOwner = false,
                actorUid = "staff_admin",
                existingAdminUids = emptySet()
            ) is AdminPromotionEligibilityResult.Ineligible
        )

        listOf(pendingCustomer, inactiveCustomer, rejectedCustomer, closedCustomer, managedCustomer, null).forEach { candidate ->
            assertTrue(
                "Expected ${candidate?.status ?: "null"} to be ineligible",
                AdminPromotionValidator.evaluateCustomerEligibility(
                    customer = candidate,
                    isActorRootOwner = true,
                    actorUid = ownerUid,
                    existingAdminUids = emptySet()
                ) is AdminPromotionEligibilityResult.Ineligible
            )
        }

        assertTrue(
            AdminPromotionValidator.evaluateCustomerEligibility(
                customer = activeCustomer,
                isActorRootOwner = true,
                actorUid = ownerUid,
                existingAdminUids = setOf("u_active")
            ) is AdminPromotionEligibilityResult.Ineligible
        )
        assertTrue(
            AdminPromotionValidator.evaluateCustomerEligibility(
                customer = activeCustomer.copy(id = ownerUid, userId = ownerUid),
                isActorRootOwner = true,
                actorUid = ownerUid,
                existingAdminUids = emptySet()
            ) is AdminPromotionEligibilityResult.Ineligible
        )
    }

    @Test
    fun grantAdminAccessDialog_showsOnlyActiveCustomersSelectableAndBlocksIneligibleMatches() {
        var grantedUid: String? = null
        val dashboardData = AdminDashboardData(
            isRootOwner = true,
            currentAdminId = "owner_1",
            authorizedAdmins = listOf(AdminRecord(uid = "already_adm", label = "Old Admin")),
            customers = listOf(
                CustomerProfile(id = "uid_active", userId = "uid_active", fullName = "Tariq Active", packageName = "3 Meals Per Day", status = "active"),
                CustomerProfile(id = "uid_pending", userId = "uid_pending", fullName = "Nadia Pending", status = "pending"),
                CustomerProfile(id = "uid_inactive", userId = "uid_inactive", fullName = "Karim Inactive", status = "inactive"),
                CustomerProfile(id = "uid_rejected", userId = "uid_rejected", fullName = "Rana Rejected", status = "rejected"),
                CustomerProfile(id = "uid_closed", userId = "uid_closed", fullName = "Sajib Closed", status = "closed")
            )
        )

        composeRule.setContent {
            MessManagerTheme {
                GrantAdminAccessDialog(
                    data = dashboardData,
                    isBangla = false,
                    isBusy = false,
                    onDismiss = {},
                    onGrantAccess = { uid, _, _ -> grantedUid = uid }
                )
            }
        }

        composeRule.onNodeWithTag("grant_admin_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("eligible_admin_candidate_uid_active").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_grant_admin_button").assertIsNotEnabled()

        listOf(
            "Pending" to "ineligible_admin_candidate_uid_pending",
            "Inactive" to "ineligible_admin_candidate_uid_inactive",
            "Rejected" to "ineligible_admin_candidate_uid_rejected",
            "Closed" to "ineligible_admin_candidate_uid_closed"
        ).forEach { (query, tag) ->
            composeRule.onNodeWithTag("admin_promote_search_input").performTextReplacement(query)
            composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed().performClick()
            composeRule.onNodeWithTag("confirm_grant_admin_button").assertIsNotEnabled()
        }

        composeRule.onNodeWithTag("admin_promote_search_input").performTextReplacement("")
        composeRule.onNodeWithTag("eligible_admin_candidate_uid_active").assertIsDisplayed()
        assertEquals(null, grantedUid)
    }

    @Test
    fun grantAdminAccessDialog_allowsRootOwnerPromotingActiveCustomer() {
        var grantedUid: String? = null
        var grantedLabel: String? = null
        val dashboardData = AdminDashboardData(
            isRootOwner = true,
            currentAdminId = "owner_1",
            customers = listOf(
                CustomerProfile(id = "uid_active", userId = "uid_active", fullName = "Tariq Active", email = "tariq@example.com", packageName = "3 Meals Per Day", status = "active"),
                CustomerProfile(id = "uid_closed", userId = "uid_closed", fullName = "Sajib Closed", status = "closed")
            )
        )

        composeRule.setContent {
            MessManagerTheme {
                GrantAdminAccessDialog(
                    data = dashboardData,
                    isBangla = false,
                    isBusy = false,
                    onDismiss = {},
                    onGrantAccess = { uid, label, _ ->
                        grantedUid = uid
                        grantedLabel = label
                    }
                )
            }
        }

        composeRule.onNodeWithTag("eligible_admin_candidate_uid_active").performClick()
        composeRule.onNodeWithTag("confirm_grant_admin_button").assertIsEnabled().performClick()
        assertEquals("uid_active", grantedUid)
        assertEquals("Tariq Active", grantedLabel)
    }

    @Test
    fun adminCustomerListCard_rendersRequiredFieldsIncludingPhoneAndMonthlyExtrasAcrossWidths() {
        val longNameCustomer = CustomerProfile(
            id = "cust_1",
            userId = "cust_1",
            fullName = "Mohammad Abdur Rahman Chowdhury",
            phone = "+8801711998877",
            email = "secret-email@example.com",
            packageName = "Premium 3 Meals Executive Package",
            packagePricePoisha = 380000L,
            securityDepositPoisha = 500000L,
            mealStartingDate = "2026-12-01",
            leavingDate = "2026-12-28",
            status = "active"
        )
        var cardWidth by mutableStateOf(360.dp)
        var clicked = false

        composeRule.setContent {
            MessManagerTheme {
                Box(modifier = Modifier.width(cardWidth)) {
                    AdminCustomerListCard(
                        customer = longNameCustomer,
                        remainingDuePoisha = 125000L,
                        advanceCreditPoisha = 0L,
                        extraFoodPoisha = 35000L,
                        isBangla = false,
                        onClick = { clicked = true }
                    )
                }
            }
        }

        listOf(360.dp, 375.dp, 393.dp, 720.dp).forEach { width ->
            cardWidth = width
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("customer_card_avatar_cust_1", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("customer_card_name_cust_1", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("customer_card_phone_cust_1", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextContains("+8801711998877")
            composeRule.onNodeWithTag("customer_card_package_cust_1", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("customer_card_due_cust_1", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextContains("Total Due", substring = true)
            composeRule.onNodeWithTag("customer_card_extras_cust_1", useUnmergedTree = true)
                .assertIsDisplayed()
                .assertTextContains("Extras", substring = true)
            composeRule.onNodeWithTag("customer_card_extras_cust_1", useUnmergedTree = true)
                .assertTextContains("350", substring = true)
            composeRule.onNodeWithTag("customer_card_status_cust_1", useUnmergedTree = true)
                .assertIsDisplayed()
                .assert(hasAnyChild(hasText("Active")))

            // Unnecessary clutter (email, security deposit amount, leaving date) must NOT exist on the card
            composeRule.onNodeWithText("secret-email@example.com", substring = true).assertDoesNotExist()
            composeRule.onNodeWithText("5,000", substring = true).assertDoesNotExist()
            composeRule.onNodeWithText("2026-12-28", substring = true).assertDoesNotExist()
        }

        composeRule.onNodeWithTag("customer_card_cust_1").performClick()
        assertTrue(clicked)
    }

    @Test
    fun adminCustomerListCard_handlesZeroDueCreditMissingAvatarAndAllFiveStatusesCleanly() {
        val statuses = listOf("active" to "Active", "pending" to "Pending", "inactive" to "Inactive", "rejected" to "Rejected", "closed" to "Closed")
        var activeStatusKey by mutableStateOf("active")
        var currentRemaining by mutableStateOf(0L)
        var currentAdvance by mutableStateOf(50000L)

        composeRule.setContent {
            MessManagerTheme {
                val cust = CustomerProfile(
                    id = "c_state",
                    userId = "c_state",
                    fullName = "Member $activeStatusKey",
                    phone = "+8801800000000",
                    profileImageUrl = "",
                    packageName = if (activeStatusKey == "pending") "" else "2 Meals",
                    status = activeStatusKey
                )
                AdminCustomerListCard(
                    customer = cust,
                    remainingDuePoisha = currentRemaining,
                    advanceCreditPoisha = currentAdvance,
                    extraFoodPoisha = 0L,
                    isBangla = false,
                    onClick = {}
                )
            }
        }

        statuses.forEach { (statusKey, expectedLabel) ->
            activeStatusKey = statusKey
            currentRemaining = 0L
            currentAdvance = if (statusKey == "active") 50000L else 0L
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("customer_card_avatar_c_state", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("customer_card_phone_c_state", useUnmergedTree = true).assertTextContains("+8801800000000")
            composeRule.onNodeWithTag("customer_card_status_c_state", useUnmergedTree = true)
                .assertIsDisplayed()
                .assert(hasAnyChild(hasText(expectedLabel)))
            composeRule.onNodeWithTag("customer_card_due_c_state", useUnmergedTree = true).assertTextContains("৳0", substring = true)
            composeRule.onNodeWithTag("customer_card_extras_c_state", useUnmergedTree = true).assertTextContains("৳0", substring = true)
        }
    }

    @Test
    fun adminDashboardOverview_monthSelectorStartsAtCurrentMonthAndUpdatesMetricsOnSelection() {
        val prevMonth = "2026-11"
        val currentMonth = "2026-12"
        val futureMonth = "2027-01"
        val startIso = "$currentMonth-01"
        val customer = CustomerProfile(
            id = "cust_dash",
            userId = "cust_dash",
            fullName = "Karim Hassan",
            phone = "+8801711223344",
            packageId = "pkg_3m",
            packageName = "3 Meals",
            packagePricePoisha = 300_000L, // 10,000 poisha/day (30-day divisor)
            mealsPerDay = 3L,
            joiningDate = startIso,
            mealStartingDate = startIso,
            status = "active"
        )
        val extraEntry = ExtraFoodEntry(
            id = "ef_dash_1",
            customerId = "cust_dash",
            billingMonth = currentMonth,
            entryDate = startIso,
            mealType = "lunch",
            foodName = "Roast",
            quantity = 1,
            unitPricePoisha = 15_000L,
            totalPricePoisha = 15_000L,
            status = "recorded"
        )
        var selectedMonthState by mutableStateOf(currentMonth)

        composeRule.setContent {
            MessManagerTheme {
                val data = AdminDashboardData(
                    customers = listOf(customer),
                    packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals", pricePoisha = 300_000L, mealsPerDay = 3L)),
                    extraFoodEntries = listOf(extraEntry),
                    settings = com.example.data.model.MessSettings(accountingStartMonth = prevMonth),
                    selectedMonth = selectedMonthState,
                    referenceTodayDate = "2026-12-18"
                )
                AdminDashboardOverview(
                    data = data,
                    isBangla = false,
                    isBusy = false,
                    onSelectMonth = { selectedMonthState = it },
                    onNavigate = {},
                    onReviewAbsence = { _, _ -> },
                    onOpenCustomerDetail = {}
                )
            }
        }

        composeRule.onNodeWithTag("admin_dashboard_month_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_month_chip_$prevMonth").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_month_chip_$currentMonth").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_older_month_button").assertIsDisplayed()
        // Future months and pre-start months must NEVER be rendered on Admin Dashboard
        composeRule.onNodeWithTag("dashboard_month_chip_$futureMonth").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard_month_chip_2025-01").assertDoesNotExist()
        composeRule.onNodeWithTag("dashboard_selected_month_label")
            .assertTextContains(BillingCalculator.formatMonthLabel(currentMonth, false))
        composeRule.onNodeWithTag("dashboard_kpi_extra_food")
            .assertTextContains("৳150", substring = true)

        composeRule.onNodeWithTag("dashboard_month_chip_$prevMonth").performClick()
        composeRule.waitForIdle()

        assertEquals(prevMonth, selectedMonthState)
        composeRule.onNodeWithTag("dashboard_selected_month_label")
            .assertTextContains(BillingCalculator.formatMonthLabel(prevMonth, false))
        composeRule.onNodeWithTag("dashboard_kpi_package_revenue")
            .assertTextContains("৳0", substring = true)
        composeRule.onNodeWithTag("dashboard_kpi_extra_food")
            .assertTextContains("৳0", substring = true)
        composeRule.onNodeWithTag("dashboard_kpi_outstanding_dues")
            .assertTextContains("৳0", substring = true)
    }

    @Test
    fun unifiedPopups_addExtraBillRendersInStandardAlertDialog() {
        val customerData = CustomerDashboardData(
            extraFoodItems = listOf(
                ExtraFoodItem(id = "egg_1", name = "Boiled Egg", nameBn = "সেদ্ধ ডিম", category = "breakfast", pricePoisha = 2000L, active = true)
            )
        )

        composeRule.setContent {
            MessManagerTheme {
                AddExtraBillDialog(
                    data = customerData,
                    isBangla = false,
                    isSubmitting = false,
                    onDismiss = {},
                    onSubmitBatch = { _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("add_extra_bill_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("submit_extra_food_button").assertIsDisplayed()
        composeRule.onNodeWithTag("close_add_extra_dialog_button").assertIsDisplayed()
    }

    @Test
    fun unifiedPopups_customerNotificationsRendersInStandardAlertDialog() {
        val customerData = CustomerDashboardData(
            notifications = listOf(
                AppNotification(id = "n1", title = "Bill Ready", message = "Your monthly statement is updated.", read = false)
            )
        )

        composeRule.setContent {
            MessManagerTheme {
                CustomerNotificationsDialog(
                    data = customerData,
                    currentUserId = "u1",
                    isBangla = false,
                    onMarkRead = {},
                    onDismissNotification = {},
                    onRestoreNotification = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("customer_notifications_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("close_customer_notifications_button").assertIsDisplayed()
    }
}
