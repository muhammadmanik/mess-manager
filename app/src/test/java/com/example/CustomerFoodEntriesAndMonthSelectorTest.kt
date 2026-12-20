package com.example

import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.ExtraFoodEntry
import com.example.ui.admin.buildAllCustomFoodEntries
import com.example.ui.admin.buildCustomerFoodEntrySummaries
import com.example.ui.components.partitionMonthsForSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerFoodEntriesAndMonthSelectorTest {

    private val monthlyCustomer = CustomerProfile(
        id = "cust_m1",
        userId = "uid_m1",
        fullName = "Rahim Uddin",
        phone = "01711111111",
        billingType = BillingType.MONTHLY_PACKAGE.key,
        status = "active"
    )

    private val dailyCustomer = CustomerProfile(
        id = "cust_d1",
        userId = "uid_d1",
        fullName = "Karim Hasan",
        phone = "01822222222",
        billingType = BillingType.DAILY_ITEMIZED.key,
        status = "active"
    )

    private val zeroEntryCustomer = CustomerProfile(
        id = "cust_zero",
        userId = "uid_zero",
        fullName = "No Entry User",
        phone = "01933333333",
        billingType = BillingType.MONTHLY_PACKAGE.key,
        status = "active"
    )

    @Test
    fun partitionMonthsForSelector_excludesFutureMonthsAndSplitsOlder() {
        val months = listOf(
            "2027-02", "2027-01", // future — must be excluded
            "2026-12", "2026-11", "2026-10", "2026-09", "2026-08", "2026-07",
            "2026-06", "2026-05", "2026-04", "2026-03", "2026-02", "2026-01",
            "2025-12", "2025-11", "2026-12" // duplicate
        )

        val result = partitionMonthsForSelector(
            months = months,
            currentMonth = "2026-12",
            maxVisible = 12
        )

        assertEquals("2026-12", result.effectiveCurrentMonth)
        assertEquals(12, result.visibleMonths.size)
        assertEquals("2026-12", result.visibleMonths.first())
        assertEquals("2026-01", result.visibleMonths.last())
        assertFalse(result.visibleMonths.contains("2027-01"))
        assertFalse(result.visibleMonths.contains("2027-02"))
        assertEquals(listOf("2025-12", "2025-11"), result.olderMonths)
    }

    @Test
    fun buildCustomerFoodEntrySummaries_excludesZeroEntryCustomersAndPreservesBillingTypes() {
        val extras = listOf(
            ExtraFoodEntry(
                id = "e1",
                userId = "uid_m1",
                customerId = "cust_m1",
                customerName = "Rahim Uddin",
                billingMonth = "2026-12",
                entryDate = "2026-12-10",
                foodItemId = "",
                foodName = "Special Biryani",
                quantity = 2,
                unitPricePoisha = 15000L,
                totalPricePoisha = 30000L,
                status = "approved",
                source = "custom"
            ),
            ExtraFoodEntry(
                id = "e_deleted",
                userId = "uid_zero",
                customerId = "cust_zero",
                customerName = "No Entry User",
                billingMonth = "2026-12",
                entryDate = "2026-12-11",
                foodName = "Deleted Item",
                quantity = 1,
                unitPricePoisha = 5000L,
                totalPricePoisha = 5000L,
                status = "deleted",
                source = "custom"
            )
        )
        val dailyBills = listOf(
            DailyBill(
                id = "d1",
                userId = "uid_d1",
                customerId = "cust_d1",
                customerName = "Karim Hasan",
                billingMonth = "2026-12",
                billDate = "2026-12-12",
                items = listOf(
                    DailyBillLineItem(
                        foodItemId = "cat_egg",
                        foodName = "Boiled Egg",
                        quantity = 2,
                        unitPricePoisha = 2000L,
                        subtotalPoisha = 4000L,
                        source = "catalog"
                    ),
                    DailyBillLineItem(
                        foodItemId = null,
                        foodName = "Custom Beef Tehari",
                        quantity = 1,
                        unitPricePoisha = 22000L,
                        subtotalPoisha = 22000L,
                        source = "custom"
                    )
                ),
                itemCount = 2,
                grandTotalPoisha = 26000L,
                status = "recorded"
            ),
            DailyBill(
                id = "d_prev_month",
                userId = "uid_d1",
                customerId = "cust_d1",
                customerName = "Karim Hasan",
                billingMonth = "2026-11",
                billDate = "2026-11-28",
                items = listOf(
                    DailyBillLineItem(
                        foodItemId = "cat_dal",
                        foodName = "Dal",
                        quantity = 1,
                        unitPricePoisha = 3000L,
                        subtotalPoisha = 3000L,
                        source = "catalog"
                    )
                ),
                itemCount = 1,
                grandTotalPoisha = 3000L,
                status = "recorded"
            )
        )

        val decSummaries = buildCustomerFoodEntrySummaries(
            customers = listOf(monthlyCustomer, dailyCustomer, zeroEntryCustomer),
            extraFoodEntries = extras,
            dailyBills = dailyBills,
            isAllTime = false,
            selectedMonth = "2026-12",
            referenceTodayDate = "2026-12-19"
        )

        assertEquals(2, decSummaries.size)
        assertTrue(decSummaries.none { it.customerKey == "cust_zero" })

        val rahim = decSummaries.first { it.customerKey == "cust_m1" }
        assertEquals(BillingType.MONTHLY_PACKAGE, rahim.billingType)
        assertEquals(1, rahim.entryCount)
        assertEquals(1, rahim.customItemCount)
        assertEquals(30000L, rahim.totalPoisha)

        val karim = decSummaries.first { it.customerKey == "cust_d1" }
        assertEquals(BillingType.DAILY_ITEMIZED, karim.billingType)
        assertEquals(1, karim.entryCount)
        assertEquals(1, karim.customItemCount)
        assertEquals(26000L, karim.totalPoisha)

        val allTimeSummaries = buildCustomerFoodEntrySummaries(
            customers = listOf(monthlyCustomer, dailyCustomer, zeroEntryCustomer),
            extraFoodEntries = extras,
            dailyBills = dailyBills,
            isAllTime = true,
            selectedMonth = "2026-12",
            referenceTodayDate = "2026-12-19"
        )
        val karimAllTime = allTimeSummaries.first { it.customerKey == "cust_d1" }
        assertEquals(2, karimAllTime.entryCount)
        assertEquals(29000L, karimAllTime.totalPoisha)

        val novSummaries = buildCustomerFoodEntrySummaries(
            customers = listOf(monthlyCustomer, dailyCustomer, zeroEntryCustomer),
            extraFoodEntries = extras,
            dailyBills = dailyBills,
            isAllTime = false,
            selectedMonth = "2026-11",
            referenceTodayDate = "2026-12-19"
        )
        assertEquals(1, novSummaries.size)
        assertEquals("cust_d1", novSummaries.first().customerKey)
    }

    @Test
    fun buildAllCustomFoodEntries_combinesBothBillingTypesAndExcludesCatalogAndDeleted() {
        val extras = listOf(
            ExtraFoodEntry(
                id = "e_custom",
                userId = "uid_m1",
                customerId = "cust_m1",
                customerName = "Rahim Uddin",
                billingMonth = "2026-12",
                entryDate = "2026-12-15",
                foodName = "Custom Roast",
                quantity = 1,
                unitPricePoisha = 18000L,
                totalPricePoisha = 18000L,
                status = "recorded",
                source = "custom",
                note = "Less spicy"
            ),
            ExtraFoodEntry(
                id = "e_catalog",
                userId = "uid_m1",
                customerId = "cust_m1",
                customerName = "Rahim Uddin",
                billingMonth = "2026-12",
                entryDate = "2026-12-14",
                foodItemId = "cat_1",
                foodName = "Egg",
                quantity = 1,
                unitPricePoisha = 2000L,
                totalPricePoisha = 2000L,
                status = "approved",
                source = "catalog"
            ),
            ExtraFoodEntry(
                id = "e_del",
                userId = "uid_m1",
                customerId = "cust_m1",
                customerName = "Rahim Uddin",
                billingMonth = "2026-12",
                entryDate = "2026-12-14",
                foodName = "Deleted Custom",
                quantity = 1,
                unitPricePoisha = 9000L,
                totalPricePoisha = 9000L,
                status = "deleted",
                source = "custom"
            )
        )
        val dailyBills = listOf(
            DailyBill(
                id = "d_mix",
                userId = "uid_d1",
                customerId = "cust_d1",
                customerName = "Karim Hasan",
                billingMonth = "2026-12",
                billDate = "2026-12-16",
                items = listOf(
                    DailyBillLineItem(
                        foodItemId = "cat_rice",
                        foodName = "Rice",
                        quantity = 1,
                        unitPricePoisha = 3000L,
                        subtotalPoisha = 3000L,
                        source = "catalog"
                    ),
                    DailyBillLineItem(
                        foodItemId = "custom_123",
                        foodName = "Custom Kacchi",
                        quantity = 2,
                        unitPricePoisha = 25000L,
                        subtotalPoisha = 50000L,
                        source = "custom"
                    )
                ),
                itemCount = 2,
                grandTotalPoisha = 53000L,
                note = "Evening guest",
                status = "recorded"
            ),
            DailyBill(
                id = "d_deleted",
                userId = "uid_d1",
                customerId = "cust_d1",
                customerName = "Karim Hasan",
                billingMonth = "2026-12",
                billDate = "2026-12-17",
                items = listOf(
                    DailyBillLineItem(
                        foodItemId = null,
                        foodName = "Removed Custom",
                        quantity = 1,
                        unitPricePoisha = 5000L,
                        subtotalPoisha = 5000L,
                        source = "custom"
                    )
                ),
                itemCount = 1,
                grandTotalPoisha = 5000L,
                status = "deleted"
            )
        )

        val customItems = buildAllCustomFoodEntries(
            customers = listOf(monthlyCustomer, dailyCustomer),
            extraFoodEntries = extras,
            dailyBills = dailyBills,
            isAllTime = false,
            selectedMonth = "2026-12",
            referenceTodayDate = "2026-12-19"
        )

        assertEquals(2, customItems.size)
        // Sorted newest first: d_mix (12-16) then e_custom (12-15)
        assertEquals("Custom Kacchi", customItems[0].itemName)
        assertEquals(BillingType.DAILY_ITEMIZED, customItems[0].billingType)
        assertEquals(2L, customItems[0].quantity)
        assertEquals(50000L, customItems[0].subtotalPoisha)
        assertEquals("Evening guest", customItems[0].note)

        assertEquals("Custom Roast", customItems[1].itemName)
        assertEquals(BillingType.MONTHLY_PACKAGE, customItems[1].billingType)
        assertEquals(18000L, customItems[1].subtotalPoisha)
        assertEquals("Less spicy", customItems[1].note)
    }
}
