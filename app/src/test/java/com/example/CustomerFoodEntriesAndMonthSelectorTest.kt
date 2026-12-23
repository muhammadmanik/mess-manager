package com.example

import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.MessSettings
import com.example.ui.admin.AdminSection
import com.example.ui.admin.buildDailyBillCustomerDateGroups
import com.example.ui.admin.buildDailyBillDateGroups
import com.example.ui.admin.buildDescendingDatesForPeriod
import com.example.ui.admin.buildExtraBillCustomerDateGroups
import com.example.ui.admin.buildExtraBillDateGroups
import com.example.ui.admin.formatBillEntriesDateHeader
import com.example.ui.components.partitionMonthsForSelector
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerFoodEntriesAndMonthSelectorTest {

    private val monthlyCustomerA = CustomerProfile(
        id = "cust_m1",
        userId = "uid_m1",
        fullName = "Alpha Member",
        phone = "01711111111",
        billingType = BillingType.MONTHLY_PACKAGE.key,
        status = "active"
    )

    private val monthlyCustomerB = CustomerProfile(
        id = "cust_m2",
        userId = "uid_m2",
        fullName = "Zeta Member",
        phone = "01722222222",
        billingType = BillingType.MONTHLY_PACKAGE.key,
        status = "active"
    )

    private val dailyCustomerA = CustomerProfile(
        id = "cust_d1",
        userId = "uid_d1",
        fullName = "Alpha Daily",
        phone = "01811111111",
        billingType = BillingType.DAILY_ITEMIZED.key,
        status = "active"
    )

    private val dailyCustomerB = CustomerProfile(
        id = "cust_d2",
        userId = "uid_d2",
        fullName = "Zeta Daily",
        phone = "01822222222",
        billingType = BillingType.DAILY_ITEMIZED.key,
        status = "active"
    )

    @Test
    fun partitionMonthsForSelector_excludesFutureMonthsAndSplitsOlder() {
        val months = listOf(
            "2027-02", "2027-01",
            "2026-12", "2026-11", "2026-10", "2026-09", "2026-08", "2026-07",
            "2026-06", "2026-05", "2026-04", "2026-03", "2026-02", "2026-01",
            "2025-12", "2025-11", "2026-12"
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
    fun adminSections_includeDailyExtraAndPayments_withoutLegacyFoodEntries() {
        val names = AdminSection.entries.map { it.name }.toSet()
        assertTrue(names.contains("DAILY_ENTRIES"))
        assertTrue(names.contains("EXTRA_ENTRIES"))
        assertTrue(names.contains("PAYMENTS"))
        assertFalse(names.contains("CUSTOMER_FOOD_ENTRIES"))
    }

    @Test
    fun buildDescendingDatesForPeriod_keepsZeroEntryDatesNewestFirst() {
        val dates = buildDescendingDatesForPeriod(
            isAllTime = false,
            selectedMonth = "2026-12",
            existingDates = listOf("2026-12-21", "2026-12-18"),
            referenceTodayDate = "2026-12-21"
        )
        assertEquals(21, dates.size)
        assertEquals("2026-12-21", dates.first())
        assertEquals("2026-12-01", dates.last())
        assertTrue(dates.contains("2026-12-20"))
        assertTrue(dates.contains("2026-12-19"))
    }

    @Test
    fun formatBillEntriesDateHeader_localizedCountsAndZeroState() {
        val enWithEntries = formatBillEntriesDateHeader("2026-12-21", 3, isBangla = false)
        val enEmpty = formatBillEntriesDateHeader("2026-12-20", 0, isBangla = false)
        val bnWithEntries = formatBillEntriesDateHeader("2026-12-21", 1, isBangla = true)
        val bnEmpty = formatBillEntriesDateHeader("2026-12-20", 0, isBangla = true)

        assertTrue(enWithEntries.endsWith("| Entries: 3"))
        assertTrue(enEmpty.endsWith("| No entries"))
        assertTrue(bnWithEntries.endsWith("| এন্ট্রি: 1"))
        assertTrue(bnEmpty.endsWith("| কোনো এন্ট্রি নেই"))
    }

    @Test
    fun buildDailyBillCustomerDateGroups_ordersByRecencyAndPreservesZeroEntryDates() {
        val olderBill = DailyBill(
            id = "d_old",
            userId = "uid_d1",
            customerId = "cust_d1",
            customerName = "Alpha Daily",
            billingMonth = "2026-12",
            billDate = "2026-12-21",
            items = listOf(
                DailyBillLineItem(foodName = "Rice", quantity = 1, unitPricePoisha = 3000L, subtotalPoisha = 3000L)
            ),
            itemCount = 1,
            grandTotalPoisha = 3000L,
            status = "active",
            createdAt = Timestamp(1000L, 0)
        )
        val newerBill = DailyBill(
            id = "d_new",
            userId = "uid_d2",
            customerId = "cust_d2",
            customerName = "Zeta Daily",
            billingMonth = "2026-12",
            billDate = "2026-12-21",
            items = listOf(
                DailyBillLineItem(foodName = "Kacchi", quantity = 1, unitPricePoisha = 25000L, subtotalPoisha = 25000L)
            ),
            itemCount = 1,
            grandTotalPoisha = 25000L,
            status = "active",
            createdAt = Timestamp(2000L, 0)
        )
        val deletedBill = newerBill.copy(id = "d_del", status = "deleted", createdAt = Timestamp(9999L, 0))

        val customerGroups = buildDailyBillCustomerDateGroups(
            customers = listOf(dailyCustomerA, dailyCustomerB),
            dailyBills = listOf(olderBill, newerBill, deletedBill),
            isAllTime = false,
            selectedMonth = "2026-12",
            referenceTodayDate = "2026-12-21"
        )
        assertEquals(21, customerGroups.size)
        val dec21 = customerGroups.first { it.dateIso == "2026-12-21" }
        assertEquals(2, dec21.items.size)
        // Most recent timestamp first: Zeta Daily (2000s) before Alpha Daily (1000s)
        assertEquals("cust_d2", dec21.items[0].customerKey)
        assertEquals("cust_d1", dec21.items[1].customerKey)

        val dec20 = customerGroups.first { it.dateIso == "2026-12-20" }
        assertTrue(dec20.items.isEmpty())

        val billGroups = buildDailyBillDateGroups(
            customers = listOf(dailyCustomerA, dailyCustomerB),
            dailyBills = listOf(olderBill, newerBill, deletedBill),
            isAllTime = false,
            selectedMonth = "2026-12",
            referenceTodayDate = "2026-12-21"
        )
        assertEquals(2, billGroups.first { it.dateIso == "2026-12-21" }.items.size)
        assertEquals("d_new", billGroups.first { it.dateIso == "2026-12-21" }.items[0].id)
    }

    @Test
    fun buildExtraBillCustomerDateGroups_ordersByRecencyAndExcludesDeleted() {
        val olderExtra = ExtraFoodEntry(
            id = "e_old",
            userId = "uid_m1",
            customerId = "cust_m1",
            customerName = "Alpha Member",
            billingMonth = "2026-12",
            entryDate = "2026-12-21",
            foodName = "Egg",
            quantity = 1,
            unitPricePoisha = 2000L,
            totalPricePoisha = 2000L,
            status = "approved",
            source = "custom",
            createdAt = Timestamp(500L, 0)
        )
        val newerExtra = ExtraFoodEntry(
            id = "e_new",
            userId = "uid_m2",
            customerId = "cust_m2",
            customerName = "Zeta Member",
            billingMonth = "2026-12",
            entryDate = "2026-12-21",
            foodName = "Chicken Roast",
            quantity = 1,
            unitPricePoisha = 18000L,
            totalPricePoisha = 18000L,
            status = "pending",
            source = "custom",
            createdAt = Timestamp(1500L, 0)
        )
        val deletedExtra = newerExtra.copy(id = "e_del", status = "deleted", createdAt = Timestamp(9999L, 0))

        val customerGroups = buildExtraBillCustomerDateGroups(
            customers = listOf(monthlyCustomerA, monthlyCustomerB),
            extraEntries = listOf(olderExtra, newerExtra, deletedExtra),
            isAllTime = false,
            selectedMonth = "2026-12",
            referenceTodayDate = "2026-12-21"
        )
        val dec21 = customerGroups.first { it.dateIso == "2026-12-21" }
        assertEquals(2, dec21.items.size)
        assertEquals("cust_m2", dec21.items[0].customerKey)
        assertEquals(1, dec21.items[0].pendingCount)
        assertEquals("cust_m1", dec21.items[1].customerKey)

        val entryGroups = buildExtraBillDateGroups(
            customers = listOf(monthlyCustomerA, monthlyCustomerB),
            extraEntries = listOf(olderExtra, newerExtra, deletedExtra),
            isAllTime = false,
            selectedMonth = "2026-12",
            referenceTodayDate = "2026-12-21"
        )
        assertEquals(2, entryGroups.first { it.dateIso == "2026-12-21" }.items.size)
        assertEquals("e_new", entryGroups.first { it.dateIso == "2026-12-21" }.items[0].id)
        assertTrue(entryGroups.first { it.dateIso == "2026-12-19" }.items.isEmpty())
    }

    @Test
    fun messSettings_includesContactOwnerNameInCreateMap() {
        val settings = MessSettings(
            messName = "Mashaallah Hotel",
            phone = "01700-123456",
            contactOwnerName = "Md. Rahman"
        )
        val map = settings.toCreateMap()
        assertEquals("01700-123456", map["phone"])
        assertEquals("Md. Rahman", map["contactOwnerName"])
    }
}
