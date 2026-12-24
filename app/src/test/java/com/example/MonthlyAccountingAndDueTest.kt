package com.example

import com.example.data.model.AbsenceRequest
import com.example.data.model.BillingCycle
import com.example.data.model.CustomerProfile
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.MealPackage
import com.example.data.model.PaymentRecord
import com.example.ui.viewmodel.AdminDashboardData
import com.example.util.BillingCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyAccountingAndDueTest {

    private fun makeCustomer(
        id: String = "cust_1",
        packageId: String = "pkg_3m",
        packageName: String = "3 Meals Per Day",
        packagePricePoisha: Long = 380_000L,
        mealsPerDay: Long = 3L,
        mealStartingDate: String = "2026-12-01",
        leavingDate: String = "",
        status: String = "active"
    ) = CustomerProfile(
        id = id,
        userId = id,
        fullName = "Test Customer $id",
        phone = "+8801711000001",
        packageId = packageId,
        packageName = packageName,
        packagePricePoisha = packagePricePoisha,
        mealsPerDay = mealsPerDay,
        joiningDate = mealStartingDate,
        mealStartingDate = mealStartingDate,
        leavingDate = leavingDate,
        status = status
    )

    @Test
    fun `daily billing starts from 1st, mid-month Dec 5, or late-month Dec 28 without future leakage`() {
        val custFirst = makeCustomer(id = "c_1", packagePricePoisha = 300_000L, mealStartingDate = "2026-12-01")
        val custFifth = makeCustomer(id = "c_5", packagePricePoisha = 300_000L, mealStartingDate = "2026-12-05")
        val custLate = makeCustomer(id = "c_28", packagePricePoisha = 300_000L, mealStartingDate = "2026-12-28")

        val bFirst = BillingCalculator.calculateDailyBillingBreakdown(
            customer = custFirst,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2026-12-17"
        )
        assertEquals(17, bFirst.eligibleDaysCount)
        assertEquals(170_000L, bFirst.accumulatedPackageBillPoisha)

        val bFifth = BillingCalculator.calculateDailyBillingBreakdown(
            customer = custFifth,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2026-12-17"
        )
        assertEquals(13, bFifth.eligibleDaysCount) // Dec 5..17 inclusive = 13 days
        assertEquals(130_000L, bFifth.accumulatedPackageBillPoisha)

        val bLateOnDec17 = BillingCalculator.calculateDailyBillingBreakdown(
            customer = custLate,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2026-12-17"
        )
        assertEquals(0, bLateOnDec17.eligibleDaysCount)
        assertEquals(0L, bLateOnDec17.accumulatedPackageBillPoisha)

        val bLateOnDec31 = BillingCalculator.calculateDailyBillingBreakdown(
            customer = custLate,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2026-12-31"
        )
        assertEquals(4, bLateOnDec31.eligibleDaysCount) // Dec 28..31 = 4 days
        assertEquals(40_000L, bLateOnDec31.accumulatedPackageBillPoisha)
    }

    @Test
    fun `month transitions Dec to Jan and Jan to Feb stay independent and respect closure date`() {
        val activeCustomer = makeCustomer(id = "c_active", packagePricePoisha = 300_000L, mealStartingDate = "2026-12-01")
        val closedCustomer = makeCustomer(
            id = "c_closed",
            packagePricePoisha = 300_000L,
            mealStartingDate = "2026-12-01",
            leavingDate = "2026-12-15",
            status = "closed"
        )

        val decClosed = BillingCalculator.computeCustomerMonthSummary(
            customer = closedCustomer,
            billingMonth = "2026-12",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = emptyList(),
            storedBill = null,
            referenceTodayDate = "2026-12-20"
        )
        assertEquals(15, decClosed.eligibleBillingDays)
        assertEquals(150_000L, decClosed.adjustedPackageBillPoisha)

        // Closed in Dec 2026 -> 0 days and ৳0 in Jan 2027 (no 1-day phantom charge)
        val janClosed = BillingCalculator.computeCustomerMonthSummary(
            customer = closedCustomer,
            billingMonth = "2027-01",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = emptyList(),
            storedBill = null,
            referenceTodayDate = "2027-01-31"
        )
        assertEquals(0, janClosed.eligibleBillingDays)
        assertEquals(0L, janClosed.adjustedPackageBillPoisha)
        assertEquals(0L, janClosed.remainingDuePoisha)

        // Future month (Jan 2027 when today is Dec 17, 2026) -> 0 due for active customer
        val futureJan = BillingCalculator.computeCustomerMonthSummary(
            customer = activeCustomer,
            billingMonth = "2027-01",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = emptyList(),
            storedBill = null,
            referenceTodayDate = "2026-12-17"
        )
        assertEquals(0, futureJan.eligibleBillingDays)
        assertEquals(0L, futureJan.totalBillPoisha)
        assertEquals(0L, futureJan.remainingDuePoisha)

        // Feb 2027 calendar boundary check (28 days)
        val febBreakdown = BillingCalculator.calculateDailyBillingBreakdown(
            customer = activeCustomer,
            billingMonth = "2027-02",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2027-02-28"
        )
        assertEquals(28, febBreakdown.eligibleDaysCount)
        assertEquals(280_000L, febBreakdown.accumulatedPackageBillPoisha)
    }

    @Test
    fun `absence rules enforce max 5 deductible days per month, ignore pending or rejected, and split cross-month ranges`() {
        val customer = makeCustomer(id = "c_abs", packagePricePoisha = 300_000L, mealStartingDate = "2026-12-01")
        val absences = listOf(
            // 7 approved days in Dec 2026 (Dec 02..Dec 08) -> only 5 deductible, Dec 07 & Dec 08 billed
            AbsenceRequest(
                id = "a_7days",
                customerId = "c_abs",
                billingMonth = "2026-12",
                startDate = "2026-12-02",
                endDate = "2026-12-08",
                daysCount = 7,
                status = "approved"
            ),
            // Duplicate overlapping approved date Dec 03 -> must NOT double-deduct
            AbsenceRequest(
                id = "a_dup",
                customerId = "c_abs",
                billingMonth = "2026-12",
                startDate = "2026-12-03",
                endDate = "2026-12-03",
                daysCount = 1,
                status = "approved"
            ),
            // Pending and rejected requests -> completely ignored
            AbsenceRequest(
                id = "a_pending",
                customerId = "c_abs",
                billingMonth = "2026-12",
                startDate = "2026-12-10",
                endDate = "2026-12-10",
                daysCount = 1,
                status = "pending"
            ),
            AbsenceRequest(
                id = "a_rejected",
                customerId = "c_abs",
                billingMonth = "2026-12",
                startDate = "2026-12-11",
                endDate = "2026-12-11",
                daysCount = 1,
                status = "rejected"
            )
        )

        // Dec 1..20 = 20 days. 5 deductible absence days -> 15 eligible days (days 6 & 7 billed!)
        val decBreakdown = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2026-12",
            absenceRequests = absences,
            divisor = 30,
            referenceTodayDate = "2026-12-20"
        )
        assertEquals(20, decBreakdown.totalDaysInWindow)
        assertEquals(7, decBreakdown.totalApprovedAbsenceDaysCount)
        assertEquals(5, decBreakdown.approvedAbsenceDaysCount)
        assertEquals(2, decBreakdown.nonDeductibleAbsenceDaysCount)
        assertEquals(15, decBreakdown.eligibleDaysCount)
        assertEquals(150_000L, decBreakdown.accumulatedPackageBillPoisha)
        assertTrue(decBreakdown.days.first { it.dateIso == "2026-12-06" }.isAbsence)
        assertFalse(decBreakdown.days.first { it.dateIso == "2026-12-07" }.isAbsence)
        assertTrue(decBreakdown.days.first { it.dateIso == "2026-12-07" }.isNonDeductibleAbsence)
        assertEquals(10_000L, decBreakdown.days.first { it.dateIso == "2026-12-07" }.dailyChargePoisha)

        // Cross-month absence range Dec 29 2026 -> Jan 03 2027 (3 days in Dec, 3 days in Jan)
        val crossMonthAbsences = listOf(
            AbsenceRequest(
                id = "a_cross",
                customerId = "c_abs",
                billingMonth = "2026-12",
                startDate = "2026-12-29",
                endDate = "2027-01-03",
                daysCount = 6,
                status = "approved"
            )
        )
        val decCross = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2026-12",
            absenceRequests = crossMonthAbsences,
            divisor = 30,
            referenceTodayDate = "2026-12-31"
        )
        val janCross = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2027-01",
            absenceRequests = crossMonthAbsences,
            divisor = 30,
            referenceTodayDate = "2027-01-10"
        )
        assertEquals(3, decCross.approvedAbsenceDaysCount)
        assertEquals(28, decCross.eligibleDaysCount)
        assertEquals(3, janCross.approvedAbsenceDaysCount)
        assertEquals(7, janCross.eligibleDaysCount)
    }

    @Test
    fun `prompt reference calculation and payment isolation with security deposit excluded`() {
        // Customer on ৳3,800 package, active days in window = 26, 4 approved absences -> 22 eligible days
        // Extra food: ৳1,350 (with rejected/deleted entries ignored)
        // Verified food payment: ৳2,000, Security deposit: ৳5,000 (excluded), Rejected payment: ৳500 (excluded)
        val customer = makeCustomer(id = "c_ref", packagePricePoisha = 380_000L, mealStartingDate = "2026-12-01")
        val absences = listOf(
            AbsenceRequest(
                id = "a_4",
                customerId = "c_ref",
                billingMonth = "2026-12",
                startDate = "2026-12-10",
                endDate = "2026-12-13",
                daysCount = 4,
                status = "approved"
            )
        )
        val extras = listOf(
            ExtraFoodEntry(id = "ef_1", customerId = "c_ref", billingMonth = "2026-12", entryDate = "2026-12-05", foodName = "Roast", quantity = 3, unitPricePoisha = 30_000L, totalPricePoisha = 90_000L, status = "approved"),
            ExtraFoodEntry(id = "ef_2", customerId = "c_ref", billingMonth = "2026-12", entryDate = "2026-12-14", foodName = "Fish", quantity = 1, unitPricePoisha = 45_000L, totalPricePoisha = 45_000L, status = "recorded"),
            ExtraFoodEntry(id = "ef_rej", customerId = "c_ref", billingMonth = "2026-12", entryDate = "2026-12-15", foodName = "Rejected", quantity = 1, unitPricePoisha = 20_000L, totalPricePoisha = 20_000L, status = "rejected"),
            ExtraFoodEntry(id = "ef_del", customerId = "c_ref", billingMonth = "2026-12", entryDate = "2026-12-16", foodName = "Deleted", quantity = 1, unitPricePoisha = 20_000L, totalPricePoisha = 20_000L, status = "deleted"),
            ExtraFoodEntry(id = "ef_jan", customerId = "c_ref", billingMonth = "2027-01", entryDate = "2027-01-02", foodName = "Jan Extra", quantity = 1, unitPricePoisha = 10_000L, totalPricePoisha = 10_000L, status = "recorded")
        )
        val payments = listOf(
            PaymentRecord(id = "p_dep", customerId = "c_ref", billingMonth = "2026-12", amountPoisha = 500_000L, paymentType = "security_deposit", status = "verified"),
            PaymentRecord(id = "p_food_1", customerId = "c_ref", billingMonth = "2026-12", amountPoisha = 120_000L, paymentType = "partial", status = "verified"),
            PaymentRecord(id = "p_food_2", customerId = "c_ref", billingMonth = "2026-12", amountPoisha = 80_000L, paymentType = "advance", status = "verified"),
            PaymentRecord(id = "p_rej", customerId = "c_ref", billingMonth = "2026-12", amountPoisha = 50_000L, paymentType = "partial", status = "rejected")
        )

        val summary = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-12",
            extraFoodEntries = extras,
            absenceRequests = absences,
            payments = payments,
            storedBill = null,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-12-26"
        )

        // 26 window days, 4 absences -> 22 eligible days -> round(380000 * 22 / 30) = 278,667 poisha
        assertEquals(22, summary.eligibleBillingDays)
        assertEquals(278_667L, summary.adjustedPackageBillPoisha)
        assertEquals(135_000L, summary.approvedExtraFoodPoisha)
        assertEquals(413_667L, summary.totalBillPoisha)
        assertEquals(200_000L, summary.totalPaymentsReceivedPoisha)
        assertEquals(213_667L, summary.remainingDuePoisha)
        assertEquals(0L, summary.advanceCreditPoisha)

        // Idempotency check: recomputing produces identical values without duplicating charges
        val summaryRepeat = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-12",
            extraFoodEntries = extras,
            absenceRequests = absences,
            payments = payments,
            storedBill = null,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-12-26"
        )
        assertEquals(summary.adjustedPackageBillPoisha, summaryRepeat.adjustedPackageBillPoisha)
        assertEquals(summary.remainingDuePoisha, summaryRepeat.remainingDuePoisha)
    }

    @Test
    fun `package price snapshot preserves historical month when customer switches package later`() {
        val updatedCustomer = makeCustomer(
            id = "c_snap",
            packageId = "pkg_3m",
            packageName = "3 Meals Per Day",
            packagePricePoisha = 380_000L,
            mealStartingDate = "2026-11-01"
        )
        val novSnapshot = BillingCycle(
            id = "c_snap_2026-11",
            userId = "c_snap",
            customerId = "c_snap",
            customerName = updatedCustomer.fullName,
            billingMonth = "2026-11",
            packageId = "pkg_2m",
            packageName = "2 Meals Per Day",
            packagePricePoisha = 320_000L,
            daysInMonth = 30L,
            locked = false
        )

        val novSummary = BillingCalculator.computeCustomerMonthSummary(
            customer = updatedCustomer,
            billingMonth = "2026-11",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = emptyList(),
            storedBill = novSnapshot,
            referenceTodayDate = "2026-12-17"
        )
        assertEquals("2 Meals Per Day", novSummary.packageName)
        assertEquals(320_000L, novSummary.packagePricePoisha)
        assertEquals(320_000L, novSummary.adjustedPackageBillPoisha)
    }

    @Test
    fun `forwardDashboardMonths excludes past months and rolls over cleanly into next year`() {
        val decMonths = BillingCalculator.forwardDashboardMonths(count = 12, currentMonth = "2026-12")
        assertEquals("2026-12", decMonths.first())
        assertEquals("2027-01", decMonths[1])
        assertEquals("2027-11", decMonths.last())
        assertFalse(decMonths.contains("2026-11"))

        val janMonths = BillingCalculator.forwardDashboardMonths(count = 4, currentMonth = "2027-01")
        assertEquals(listOf("2027-01", "2027-02", "2027-03", "2027-04"), janMonths)
        assertFalse(janMonths.contains("2026-12"))
    }

    @Test
    fun `AdminDashboardData KPIs match sum of customer card monthly due and extras and clear on future month`() {
        val currentMonth = BillingCalculator.currentBillingMonth()
        val futureMonth = BillingCalculator.forwardDashboardMonths(count = 2, currentMonth = currentMonth)[1]
        val startIso = "$currentMonth-01"

        val c1 = makeCustomer(id = "c1", packagePricePoisha = 300_000L, mealStartingDate = startIso)
        val c2 = makeCustomer(id = "c2", packagePricePoisha = 300_000L, mealStartingDate = startIso)
        val cPending = makeCustomer(id = "c_pend", packagePricePoisha = 300_000L, mealStartingDate = startIso, status = "pending")
        val cNoPkg = makeCustomer(id = "c_nopkg", packageId = "", packageName = "", packagePricePoisha = 0L, mealStartingDate = startIso)

        val extras = listOf(
            ExtraFoodEntry(id = "e1", customerId = "c1", billingMonth = currentMonth, entryDate = startIso, foodName = "Egg", quantity = 1, unitPricePoisha = 3_000L, totalPricePoisha = 3_000L, status = "recorded"),
            ExtraFoodEntry(id = "e2", customerId = "c2", billingMonth = currentMonth, entryDate = startIso, foodName = "Fish", quantity = 1, unitPricePoisha = 12_000L, totalPricePoisha = 12_000L, status = "approved")
        )
        val payments = listOf(
            PaymentRecord(id = "p1", customerId = "c1", billingMonth = currentMonth, amountPoisha = 50_000L, paymentType = "partial", status = "verified"),
            PaymentRecord(id = "p_dep", customerId = "c2", billingMonth = currentMonth, amountPoisha = 200_000L, paymentType = "security_deposit", status = "verified")
        )

        val decData = AdminDashboardData(
            customers = listOf(c1, c2, cPending, cNoPkg),
            packages = listOf(MealPackage(id = "pkg_3m", name = "3 Meals Per Day", pricePoisha = 300_000L, mealsPerDay = 3L)),
            extraFoodEntries = extras,
            payments = payments,
            selectedMonth = currentMonth
        )

        val expectedCardDuesSum = decData.customers.sumOf { decData.monthSummaryFor(it, currentMonth).remainingDuePoisha }
        val expectedCardExtrasSum = decData.customers.sumOf { decData.monthSummaryFor(it, currentMonth).approvedExtraFoodPoisha }
        assertEquals(expectedCardDuesSum, decData.monthlyOutstandingDuesPoisha)
        assertEquals(expectedCardExtrasSum, decData.monthlyExtraFoodSalesPoisha)
        assertEquals(15_000L, decData.monthlyExtraFoodSalesPoisha)
        assertEquals(50_000L, decData.monthlyCollectedPaymentsPoisha) // security deposit excluded
        assertTrue(decData.monthlyOutstandingDuesPoisha > 0L)

        // Switch to empty future month -> all revenue, extras, payments, dues reset to ৳0
        val janData = decData.copy(selectedMonth = futureMonth)
        assertEquals(0L, janData.monthlyPackageRevenuePoisha)
        assertEquals(0L, janData.monthlyExtraFoodSalesPoisha)
        assertEquals(0L, janData.monthlyCollectedPaymentsPoisha)
        assertEquals(0L, janData.monthlyOutstandingDuesPoisha)
    }
}
