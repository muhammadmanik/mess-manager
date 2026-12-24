package com.example

import com.example.data.model.AbsenceRequest
import com.example.data.model.BillingCycle
import com.example.data.model.CustomerProfile
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.PaymentRecord
import com.example.util.BillingCalculator
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingCalculatorTest {

    private fun sampleCustomer(
        mealStartingDate: String = "2026-12-02",
        packagePricePoisha: Long = 380_000L,
        creditPoisha: Long = 0L
    ) = CustomerProfile(
        id = "cust_1",
        userId = "cust_1",
        fullName = "Rahim Uddin",
        phone = "+8801712345678",
        packageId = "pkg_3_meals",
        packageName = "3 Meals Per Day",
        packagePricePoisha = packagePricePoisha,
        joiningDate = "2026-12-01",
        mealStartingDate = mealStartingDate,
        initialAdvanceAmountPoisha = 200_000L,
        initialAdvanceCompleted = true,
        status = "active",
        creditBalancePoisha = creditPoisha
    )

    @Test
    fun `computeCustomerMonthSummary calculates total bill, verified payments, and remaining due`() {
        val customer = sampleCustomer()
        val entries = listOf(
            ExtraFoodEntry(
                id = "e1",
                customerId = "cust_1",
                billingMonth = "2026-12",
                entryDate = "2026-12-05",
                mealType = "lunch",
                foodName = "Chicken Roast",
                quantity = 2,
                unitPricePoisha = 8_000L,
                totalPricePoisha = 16_000L,
                status = "recorded"
            ),
            ExtraFoodEntry(
                id = "e2",
                customerId = "cust_1",
                billingMonth = "2026-12",
                entryDate = "2026-12-06",
                mealType = "dinner",
                foodName = "Rejected Item",
                quantity = 1,
                unitPricePoisha = 10_000L,
                totalPricePoisha = 10_000L,
                status = "rejected"
            ),
            ExtraFoodEntry(
                id = "e4",
                customerId = "cust_1",
                billingMonth = "2026-12",
                entryDate = "2026-12-07",
                mealType = "dinner",
                foodName = "Deleted Item",
                quantity = 1,
                unitPricePoisha = 9_000L,
                totalPricePoisha = 9_000L,
                status = "deleted"
            ),
            ExtraFoodEntry(
                id = "e3",
                customerId = "cust_1",
                billingMonth = "2026-11",
                entryDate = "2026-11-20",
                mealType = "lunch",
                foodName = "Previous Month Egg",
                quantity = 1,
                unitPricePoisha = 2_500L,
                totalPricePoisha = 2_500L,
                status = "recorded"
            )
        )
        val absences = listOf(
            AbsenceRequest(
                id = "a1",
                customerId = "cust_1",
                billingMonth = "2026-12",
                startDate = "2026-12-10",
                endDate = "2026-12-12",
                daysCount = 3,
                absenceType = "full_day",
                mealsSkippedCount = 9,
                deductionPoisha = 38_000L,
                status = "approved"
            ),
            AbsenceRequest(
                id = "a2",
                customerId = "cust_1",
                billingMonth = "2026-12",
                startDate = "2026-12-14",
                endDate = "2026-12-14",
                daysCount = 1,
                absenceType = "full_day",
                mealsSkippedCount = 3,
                deductionPoisha = 12_700L,
                status = "pending"
            )
        )
        val payments = listOf(
            PaymentRecord(
                id = "p1",
                customerId = "cust_1",
                billingMonth = "2026-12",
                amountPoisha = 200_000L,
                paymentMethod = "bkash",
                paymentType = "advance",
                paymentDate = "2026-12-01",
                status = "verified"
            ),
            PaymentRecord(
                id = "p2",
                customerId = "cust_1",
                billingMonth = "2026-12",
                amountPoisha = 50_000L,
                paymentMethod = "cash",
                paymentType = "partial",
                paymentDate = "2026-12-08",
                status = "pending"
            ),
            PaymentRecord(
                id = "p3",
                customerId = "cust_1",
                billingMonth = "2026-11",
                amountPoisha = 380_000L,
                paymentMethod = "cash",
                paymentType = "full",
                paymentDate = "2026-11-30",
                status = "verified"
            )
        )

        val summary = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-12",
            extraFoodEntries = entries,
            absenceRequests = absences,
            payments = payments,
            storedBill = null,
            referenceTodayDate = "2026-12-31"
        )

        assertEquals(380_000L, summary.packagePricePoisha)
        assertEquals(27, summary.eligibleBillingDays)
        assertEquals(38_000L, summary.absenceDeductionPoisha)
        assertEquals(342_000L, summary.adjustedPackageBillPoisha)
        assertEquals(16_000L, summary.approvedExtraFoodPoisha)
        assertEquals(358_000L, summary.totalBillPoisha)
        assertEquals(200_000L, summary.advancePaymentsPoisha)
        assertEquals(200_000L, summary.totalPaymentsReceivedPoisha)
        assertEquals(50_000L, summary.pendingPaymentsPoisha)
        assertEquals(158_000L, summary.remainingDuePoisha)
        assertEquals(0L, summary.advanceCreditPoisha)
        assertEquals("partial", summary.status)
    }

    @Test
    fun `computeCustomerMonthSummary prevents negative due and exposes excess as advance credit`() {
        val customer = sampleCustomer()
        val payments = listOf(
            PaymentRecord(
                id = "p1",
                customerId = "cust_1",
                billingMonth = "2026-12",
                amountPoisha = 450_000L, // ৳4,500 paid against ৳3,800 full 30-day bill
                paymentMethod = "cash",
                paymentType = "advance",
                paymentDate = "2026-12-01",
                status = "verified"
            )
        )

        val summary = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-12",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = payments,
            storedBill = null,
            referenceTodayDate = "2026-12-31"
        )

        assertEquals(380_000L, summary.totalBillPoisha)
        assertEquals(450_000L, summary.totalPaymentsReceivedPoisha)
        assertEquals(0L, summary.remainingDuePoisha)
        assertEquals(70_000L, summary.advanceCreditPoisha)
        assertEquals("paid", summary.status)
    }

    @Test
    fun `daily prorated billing accrues from mealStartingDate with cumulative rounding and caps at monthly base`() {
        val customer = sampleCustomer(mealStartingDate = "2026-12-01", packagePricePoisha = 380_000L)

        val day1 = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2026-12-01"
        )
        assertEquals(1, day1.eligibleDaysCount)
        assertEquals(12_667L, day1.accumulatedPackageBillPoisha) // round(380000 / 30)

        val day2 = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2026-12-02"
        )
        assertEquals(2, day2.eligibleDaysCount)
        assertEquals(25_333L, day2.accumulatedPackageBillPoisha) // round(380000 * 2 / 30)
        assertEquals(12_667L, day2.days[0].dailyChargePoisha)
        assertEquals(12_666L, day2.days[1].dailyChargePoisha)

        val day31 = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2026-12-31"
        )
        assertEquals(31, day31.eligibleDaysCount)
        assertEquals(380_000L, day31.accumulatedPackageBillPoisha)
        assertEquals(0L, day31.days.last().dailyChargePoisha)
    }

    @Test
    fun `daily prorated billing excludes approved absence dates and always divides by 30`() {
        val customer = sampleCustomer(mealStartingDate = "2026-12-10", packagePricePoisha = 300_000L)
        val absences = listOf(
            AbsenceRequest(
                id = "abs_approved",
                customerId = "cust_1",
                billingMonth = "2026-12",
                startDate = "2026-12-12",
                endDate = "2026-12-13",
                daysCount = 2,
                status = "approved"
            ),
            AbsenceRequest(
                id = "abs_pending",
                customerId = "cust_1",
                billingMonth = "2026-12",
                startDate = "2026-12-14",
                endDate = "2026-12-14",
                daysCount = 1,
                status = "pending"
            )
        )

        // Window: Dec 10..Dec 15 = 6 days; Dec 12 & Dec 13 excluded -> 4 eligible days
        // Always divides by 30 even if divisor=28 is passed
        val breakdown = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2026-12",
            absenceRequests = absences,
            divisor = 28,
            referenceTodayDate = "2026-12-15"
        )

        assertEquals(30, breakdown.divisor)
        assertEquals(6, breakdown.totalDaysInWindow)
        assertEquals(2, breakdown.approvedAbsenceDaysCount)
        assertEquals(4, breakdown.eligibleDaysCount)
        assertEquals(
            BillingCalculator.calculateCumulativePackagePoisha(300_000L, 4, 30),
            breakdown.accumulatedPackageBillPoisha
        )
        assertEquals(10_000L, breakdown.currentDailyRatePoisha)
        // Approved absence dates have 0 charge
        assertTrue(breakdown.days.first { it.dateIso == "2026-12-12" }.isAbsence)
        assertEquals(0L, breakdown.days.first { it.dateIso == "2026-12-12" }.dailyChargePoisha)
        // Pending absence date is still billed
        assertFalse(breakdown.days.first { it.dateIso == "2026-12-14" }.isAbsence)
        assertTrue(breakdown.days.first { it.dateIso == "2026-12-14" }.dailyChargePoisha > 0L)
    }

    @Test
    fun `monthly package daily accrued rate always divides by 30 across 28 29 30 and 31 day months`() {
        val customer = sampleCustomer(mealStartingDate = "2026-12-01", packagePricePoisha = 300_000L)
        listOf("2027-02", "2028-02", "2027-04", "2026-12").forEach { month ->
            val breakdown = BillingCalculator.calculateDailyBillingBreakdown(
                customer = customer,
                billingMonth = month,
                absenceRequests = emptyList(),
                referenceTodayDate = "$month-10"
            )
            assertEquals("Month $month divisor must be 30", 30, breakdown.divisor)
            assertEquals("Month $month daily rate must be package/30", 10_000L, breakdown.currentDailyRatePoisha)
            assertEquals("Month $month 10-day accrual", 100_000L, breakdown.accumulatedPackageBillPoisha)
        }
    }

    @Test
    fun `name and phone change request helpers identify request types accurately`() {
        val nameOnly = com.example.data.model.NameChangeRequest(
            currentName = "Alice",
            requestedName = "Alicia",
            currentPhone = "01711111111",
            requestedPhone = null
        )
        assertTrue(nameOnly.hasNameChange())
        assertFalse(nameOnly.hasPhoneChange())
        assertEquals("name", nameOnly.effectiveRequestType())

        val phoneOnly = com.example.data.model.NameChangeRequest(
            currentName = "Alice",
            requestedName = "Alice",
            currentPhone = "01711111111",
            requestedPhone = "01822222222"
        )
        assertFalse(phoneOnly.hasNameChange())
        assertTrue(phoneOnly.hasPhoneChange())
        assertEquals("phone", phoneOnly.effectiveRequestType())

        val both = com.example.data.model.NameChangeRequest(
            currentName = "Alice",
            requestedName = "Alicia",
            currentPhone = "01711111111",
            requestedPhone = "01822222222"
        )
        assertTrue(both.hasNameChange())
        assertTrue(both.hasPhoneChange())
        assertEquals("both", both.effectiveRequestType())
    }

    @Test
    fun `daily prorated billing charges zero before mealStartingDate and resets each calendar month`() {
        val customer = sampleCustomer(mealStartingDate = "2026-12-20", packagePricePoisha = 380_000L)

        val beforeStart = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2026-12",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2026-12-18"
        )
        assertEquals(0, beforeStart.eligibleDaysCount)
        assertEquals(0L, beforeStart.accumulatedPackageBillPoisha)

        val janDay3 = BillingCalculator.calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = "2027-01",
            absenceRequests = emptyList(),
            divisor = 30,
            referenceTodayDate = "2027-01-03"
        )
        assertEquals(3, janDay3.eligibleDaysCount)
        assertEquals(38_000L, janDay3.accumulatedPackageBillPoisha)
    }

    @Test
    fun `locked stored billing cycle snapshot stays immutable against subsequent live items`() {
        val customer = sampleCustomer()
        val lockedSnapshot = BillingCycle(
            id = "cust_1_2026-11",
            userId = "cust_1",
            customerId = "cust_1",
            customerName = "Rahim Uddin",
            billingMonth = "2026-11",
            packageId = "pkg_2_meals",
            packageName = "2 Meals Per Day",
            packagePricePoisha = 320_000L,
            absenceDeductionPoisha = 0L,
            extraFoodTotalPoisha = 10_000L,
            finalBillPoisha = 330_000L,
            totalPaidPoisha = 330_000L,
            remainingDuePoisha = 0L,
            advanceCreditPoisha = 0L,
            status = "paid",
            locked = true
        )
        val liveEntry = ExtraFoodEntry(
            id = "e_new",
            customerId = "cust_1",
            billingMonth = "2026-11",
            entryDate = "2026-11-29",
            mealType = "dinner",
            foodName = "Late Entry",
            quantity = 1,
            unitPricePoisha = 5_000L,
            totalPricePoisha = 5_000L,
            status = "recorded"
        )

        val summary = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-11",
            extraFoodEntries = listOf(liveEntry),
            absenceRequests = emptyList(),
            payments = emptyList(),
            storedBill = lockedSnapshot
        )

        assertTrue(summary.locked)
        assertEquals(320_000L, summary.packagePricePoisha)
        assertEquals(10_000L, summary.approvedExtraFoodPoisha)
        assertEquals(330_000L, summary.totalBillPoisha)
        assertEquals(0L, summary.remainingDuePoisha)
    }

    @Test
    fun `date standardization formats ISO dates to MMMM dd, yyyy and validates taka inputs`() {
        assertEquals("December 14, 2026", BillingCalculator.formatDisplayDate("2026-12-14"))
        assertEquals("January 05, 2026", BillingCalculator.formatDisplayDate("2026-01-05"))
        assertEquals("-", BillingCalculator.formatDisplayDate(""))
        assertEquals("-", BillingCalculator.formatDisplayDate(null as String?))

        assertTrue(BillingCalculator.isValidIsoDate("2026-12-14"))
        assertFalse(BillingCalculator.isValidIsoDate("2026-02-30"))
        assertFalse(BillingCalculator.isValidIsoDate("14-12-2026"))
        assertFalse(BillingCalculator.isValidIsoDate(""))

        val millis = BillingCalculator.isoDateToUtcMillis("2026-12-14")
        assertNotNull(millis)
        assertEquals("2026-12-14", BillingCalculator.millisToIsoDate(millis!!))

        assertEquals(200_000L, BillingCalculator.takaToPoisha("2000"))
        assertEquals(255_000L, BillingCalculator.takaToPoisha("2,550"))
        assertEquals(4_550L, BillingCalculator.takaToPoisha("45.50"))
        assertNull(BillingCalculator.takaToPoisha("-100"))
        assertNull(BillingCalculator.takaToPoisha("abc"))
    }

    @Test
    fun `isFoodBillPayment excludes security_deposit from food payments, dues, and credits`() {
        val customer = sampleCustomer(mealStartingDate = "2026-12-01", packagePricePoisha = 320_000L)
        val payments = listOf(
            PaymentRecord(
                id = "dep_init_cust_1",
                customerId = "cust_1",
                billingMonth = "2026-12",
                amountPoisha = 200_000L,
                paymentMethod = "cash",
                paymentType = "security_deposit",
                paymentDate = "2026-12-01",
                status = "verified"
            ),
            PaymentRecord(
                id = "pay_food_1",
                customerId = "cust_1",
                billingMonth = "2026-12",
                amountPoisha = 150_000L,
                paymentMethod = "bkash",
                paymentType = "advance",
                paymentDate = "2026-12-05",
                status = "verified"
            )
        )

        assertFalse(BillingCalculator.isFoodBillPayment(payments[0]))
        assertTrue(BillingCalculator.isFoodBillPayment(payments[1]))

        val summary = BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = "2026-12",
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = payments,
            storedBill = null,
            referenceTodayDate = "2026-12-31"
        )

        assertEquals(320_000L, summary.totalBillPoisha)
        assertEquals(150_000L, summary.totalPaymentsReceivedPoisha)
        assertEquals(170_000L, summary.remainingDuePoisha)
        assertEquals(0L, summary.advanceCreditPoisha)
    }

    @Test
    fun `computeDailyBillingLedger accrues from DAILY_BILLING_EFFECTIVE_DATE, excludes approved absences, and isolates deposits`() {
        assertEquals("2026-12-15", BillingCalculator.DAILY_BILLING_EFFECTIVE_DATE)

        val customer = CustomerProfile(
            id = "cust_2m",
            userId = "cust_2m",
            fullName = "Karim Mia",
            phone = "+8801711112222",
            packageId = "pkg_2_meals",
            packageName = "2 Meals Per Day",
            packagePricePoisha = 320_000L,
            mealsPerDay = 2L,
            joiningDate = "2026-12-10",
            mealStartingDate = "2026-12-10",
            initialAdvanceAmountPoisha = 200_000L,
            initialAdvanceCompleted = true,
            securityDepositPoisha = 200_000L,
            status = "active"
        )

        val entries = listOf(
            ExtraFoodEntry(
                id = "ef_before",
                customerId = "cust_2m",
                billingMonth = "2026-12",
                entryDate = "2026-12-14",
                mealType = "dinner",
                foodName = "Pre-rollout Egg",
                quantity = 1,
                unitPricePoisha = 2_000L,
                totalPricePoisha = 2_000L,
                status = "recorded"
            ),
            ExtraFoodEntry(
                id = "ef_after",
                customerId = "cust_2m",
                billingMonth = "2026-12",
                entryDate = "2026-12-16",
                mealType = "lunch",
                foodName = "Roast Chicken",
                quantity = 2,
                unitPricePoisha = 8_000L,
                totalPricePoisha = 16_000L,
                status = "recorded"
            )
        )

        val absences = listOf(
            AbsenceRequest(
                id = "abs_1",
                customerId = "cust_2m",
                billingMonth = "2026-12",
                startDate = "2026-12-16",
                endDate = "2026-12-16",
                daysCount = 1,
                status = "approved"
            )
        )

        val payments = listOf(
            PaymentRecord(
                id = "dep_init_cust_2m",
                customerId = "cust_2m",
                billingMonth = "2026-12",
                amountPoisha = 200_000L,
                paymentMethod = "cash",
                paymentType = "security_deposit",
                paymentDate = "2026-12-15",
                status = "verified"
            ),
            PaymentRecord(
                id = "pay_food_2m",
                customerId = "cust_2m",
                billingMonth = "2026-12",
                amountPoisha = 20_000L,
                paymentMethod = "bkash",
                paymentType = "partial",
                paymentDate = "2026-12-16",
                status = "verified"
            )
        )

        // Window: Dec 15..Dec 18 = 4 days total, Dec 16 is approved absence -> 3 eligible days
        val ledger = BillingCalculator.computeDailyBillingLedger(
            customer = customer,
            extraFoodEntries = entries,
            absenceRequests = absences,
            payments = payments,
            mealsPerDay = 2,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-12-18"
        )

        val expectedAccrued = BillingCalculator.calculateCumulativePackagePoisha(320_000L, 3, 30) // 32_000L
        assertEquals("2026-12-15", ledger.effectiveStartDate)
        assertEquals("2026-12-18", ledger.effectiveEndDate)
        assertEquals(2, ledger.mealsPerDay)
        assertEquals(4, ledger.totalWindowDaysCount)
        assertEquals(1, ledger.approvedAbsenceDaysCount)
        assertEquals(3, ledger.eligibleDaysCount)
        assertEquals(expectedAccrued, ledger.accruedPackageBillPoisha)
        assertEquals(16_000L, ledger.approvedExtraFoodPoisha)
        assertEquals(expectedAccrued + 16_000L, ledger.totalFoodBillPoisha)
        assertEquals(20_000L, ledger.verifiedFoodPaidPoisha) // excludes 200_000L security_deposit
        assertEquals(expectedAccrued + 16_000L - 20_000L, ledger.remainingDuePoisha)
        assertEquals(0L, ledger.advanceCreditPoisha)
        assertEquals("partial", ledger.status)
    }

    @Test
    fun `dynamic package pricing and snapshotted mealsPerDay drive daily billing while keeping deposit separate`() {
        val custom4MealPackage = com.example.data.model.MealPackage(
            id = "pkg_custom_4m",
            name = "4 Meals Deluxe",
            nameBn = "৪ বেলা ডিলাক্স",
            pricePoisha = 450_000L,
            mealsPerDay = 4L,
            includedMeals = listOf("breakfast", "lunch", "dinner"),
            active = true
        )
        val customer = CustomerProfile(
            id = "cust_4m",
            userId = "cust_4m",
            fullName = "Tariq Mahmud",
            phone = "+8801711113333",
            packageId = custom4MealPackage.id,
            packageName = custom4MealPackage.name,
            packagePricePoisha = custom4MealPackage.pricePoisha,
            mealsPerDay = custom4MealPackage.mealsPerDay,
            joiningDate = "2026-12-15",
            mealStartingDate = "2026-12-15",
            initialAdvanceAmountPoisha = 300_000L,
            initialAdvanceCompleted = true,
            securityDepositPoisha = 300_000L,
            status = "active"
        )

        // Even if admin updates/deactivates the catalog package later, customer snapshot stays preserved
        val editedCatalog = listOf(custom4MealPackage.copy(pricePoisha = 540_000L, mealsPerDay = 5L, active = false))
        val preservedMealsPerDay = customer.effectiveMealsPerDay(editedCatalog)
        assertEquals(4, preservedMealsPerDay)

        val ledger = BillingCalculator.computeDailyBillingLedger(
            customer = customer,
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = listOf(
                PaymentRecord(
                    id = "dep_init_cust_4m",
                    customerId = "cust_4m",
                    billingMonth = "2026-12",
                    amountPoisha = 300_000L,
                    paymentMethod = "bkash",
                    paymentType = "security_deposit",
                    paymentDate = "2026-12-15",
                    status = "verified"
                )
            ),
            mealsPerDay = preservedMealsPerDay,
            daysInMonthBase = 30,
            referenceTodayDate = "2026-12-24"
        )

        // 10 eligible days at 450,000 / 30 = 15,000 poisha/day -> 150,000 poisha (৳1,500)
        assertEquals(15_000L, ledger.dailyRatePoisha)
        assertEquals(10, ledger.eligibleDaysCount)
        assertEquals(150_000L, ledger.accruedPackageBillPoisha)
        assertEquals(0L, ledger.verifiedFoodPaidPoisha)
        assertEquals(150_000L, ledger.remainingDuePoisha)
    }

    @Test
    fun `extra bill custom price validation handles valid, zero, negative, and malformed inputs`() {
        assertEquals(5_000L, BillingCalculator.takaToPoisha("50"))
        assertEquals(50L, BillingCalculator.takaToPoisha("0.50"))
        assertEquals(0L, BillingCalculator.takaToPoisha("0"))
        assertNull(BillingCalculator.takaToPoisha(""))
        assertNull(BillingCalculator.takaToPoisha("-25"))
        assertNull(BillingCalculator.takaToPoisha("invalid"))
    }

    @Test
    fun `computeCustomerMonthlyStatements carries forward unpaid due and advance credit from Dec 2026 onward while isolating deposit`() {
        val customer = CustomerProfile(
            id = "cust_carry",
            userId = "cust_carry",
            fullName = "Hasan Ali",
            phone = "+8801712345670",
            packageId = "pkg_3_meals",
            packageName = "3 Meals Per Day",
            packagePricePoisha = 300_000L, // ৳3,000 -> ৳100/day (divisor 30)
            joiningDate = "2026-10-01",
            mealStartingDate = "2026-10-01",
            securityDepositPoisha = 200_000L,
            status = "active"
        )
        val payments = listOf(
            // Security deposit must NEVER affect monthly food balance
            PaymentRecord(
                id = "dep_1",
                customerId = "cust_carry",
                billingMonth = "2026-12",
                amountPoisha = 200_000L,
                paymentMethod = "cash",
                paymentType = "security_deposit",
                paymentDate = "2026-12-01",
                status = "verified"
            ),
            // Dec food payment: paid ৳2,000 against ৳3,000 Dec bill -> ৳1,000 due carries to Jan 2027
            PaymentRecord(
                id = "pay_dec",
                customerId = "cust_carry",
                billingMonth = "2026-12",
                amountPoisha = 200_000L,
                paymentMethod = "bkash",
                paymentType = "partial",
                paymentDate = "2026-12-10",
                status = "verified"
            ),
            // Jan food payment: paid ৳4,500 -> covers ৳1,000 opening + ৳3,000 Jan bill, leaving ৳500 advance credit
            PaymentRecord(
                id = "pay_jan",
                customerId = "cust_carry",
                billingMonth = "2027-01",
                amountPoisha = 450_000L,
                paymentMethod = "cash",
                paymentType = "full",
                paymentDate = "2027-01-25",
                status = "verified"
            )
        )

        val statements = BillingCalculator.computeCustomerMonthlyStatements(
            customer = customer,
            extraFoodEntries = emptyList(),
            absenceRequests = emptyList(),
            payments = payments,
            billingCycles = emptyList(),
            daysInMonthBase = 30,
            referenceTodayDate = "2027-01-31",
            referenceMonth = "2027-01"
        )

        // Pre-Dec 2026 months (2026-10, 2026-11) are excluded from active statements
        assertEquals(listOf("2026-12", "2027-01"), statements.keys.toList())

        val dec = statements["2026-12"]!!
        assertEquals(0L, dec.openingFoodBalancePoisha)
        assertEquals(300_000L, dec.totalBillPoisha)
        assertEquals(200_000L, dec.totalPaymentsReceivedPoisha)
        assertEquals(100_000L, dec.remainingDuePoisha)
        assertEquals("partial", dec.status)

        val jan = statements["2027-01"]!!
        assertEquals(100_000L, jan.openingFoodBalancePoisha)
        assertEquals(300_000L, jan.totalBillPoisha)
        assertEquals(450_000L, jan.totalPaymentsReceivedPoisha)
        assertEquals(0L, jan.remainingDuePoisha)
        assertEquals(50_000L, jan.advanceCreditPoisha)
        assertEquals("paid", jan.status)
    }

    @Test
    fun `absence deduction uses 80 percent of daily rate dynamically for 3800 and 3200 packages`() {
        // ৳3,800 package (380,000 poisha) / 30 = 12,666.67 poisha/day * 0.80 = 10,133.33 -> 10,133 poisha (৳101.33) per day
        val deduction3800 = BillingCalculator.calculateAbsenceDeductionPoisha(
            packagePricePoisha = 380_000L,
            daysInMonth = 30,
            mealsPerDay = 3,
            absenceType = "full_day",
            daysCount = 1,
            mealsSkippedCount = 3
        )
        assertEquals(10_133L, deduction3800)

        // ৳3,200 package (320,000 poisha) / 30 = 10,666.67 poisha/day * 0.80 = 8,533.33 -> 8,533 poisha (৳85.33) per day
        val deduction3200 = BillingCalculator.calculateAbsenceDeductionPoisha(
            packagePricePoisha = 320_000L,
            daysInMonth = 30,
            mealsPerDay = 3,
            absenceType = "full_day",
            daysCount = 1,
            mealsSkippedCount = 3
        )
        assertEquals(8_533L, deduction3200)
    }

    @Test
    fun `reactivated customer isolates same-month locked closure bill and pre-reactivation carryover`() {
        val reactivatedAt = Timestamp(2_000L, 0)
        val preReactTs = Timestamp(1_000L, 0)
        val postReactTs = Timestamp(3_000L, 0)

        val reactivatedCustomer = CustomerProfile(
            id = "cust_react",
            userId = "cust_react",
            fullName = "Reactivated Member",
            phone = "+8801712345679",
            packageId = "pkg_3000",
            packageName = "Standard 3000",
            packagePricePoisha = 300_000L, // ৳100/day
            joiningDate = "2027-01-15",
            mealStartingDate = "2027-01-15",
            status = "active",
            reactivatedAt = reactivatedAt
        )

        // Prior month unpaid cycle AND same-month locked closure cycle from previous membership
        val historicalCycles = listOf(
            BillingCycle(
                id = "cust_react_2026-12",
                customerId = "cust_react",
                billingMonth = "2026-12",
                packagePricePoisha = 300_000L,
                finalBillPoisha = 300_000L,
                totalPaidPoisha = 100_000L,
                remainingDuePoisha = 200_000L,
                locked = true,
                createdAt = preReactTs,
                updatedAt = preReactTs
            ),
            BillingCycle(
                id = "cust_react_2027-01",
                customerId = "cust_react",
                billingMonth = "2027-01",
                packagePricePoisha = 100_000L,
                finalBillPoisha = 100_000L,
                totalPaidPoisha = 50_000L,
                remainingDuePoisha = 50_000L,
                locked = true,
                closureBill = true,
                createdAt = preReactTs,
                updatedAt = preReactTs
            )
        )

        val entries = listOf(
            ExtraFoodEntry(
                id = "ef_old",
                customerId = "cust_react",
                billingMonth = "2027-01",
                entryDate = "2027-01-05",
                foodName = "Old Kebab",
                quantity = 1,
                unitPricePoisha = 5_000L,
                totalPricePoisha = 5_000L,
                status = "recorded",
                createdAt = preReactTs
            ),
            ExtraFoodEntry(
                id = "ef_new",
                customerId = "cust_react",
                billingMonth = "2027-01",
                entryDate = "2027-01-16",
                foodName = "Fresh Egg",
                quantity = 1,
                unitPricePoisha = 3_000L,
                totalPricePoisha = 3_000L,
                status = "recorded",
                createdAt = postReactTs
            )
        )

        val payments = listOf(
            PaymentRecord(
                id = "pay_old",
                customerId = "cust_react",
                billingMonth = "2027-01",
                amountPoisha = 50_000L,
                paymentMethod = "cash",
                paymentType = "partial",
                paymentDate = "2027-01-08",
                status = "verified",
                createdAt = preReactTs
            ),
            PaymentRecord(
                id = "pay_new",
                customerId = "cust_react",
                billingMonth = "2027-01",
                amountPoisha = 10_000L,
                paymentMethod = "bkash",
                paymentType = "partial",
                paymentDate = "2027-01-16",
                status = "verified",
                createdAt = postReactTs
            )
        )

        // Pre-reactivation locked closure doc must NOT be selected as the active billing cycle
        assertNull(BillingCalculator.activeBillingCycleForMonth(reactivatedCustomer, historicalCycles, "2027-01"))

        // Pre-reactivation month (2026-12) must NOT be pulled into customerActiveMonths
        val activeMonths = BillingCalculator.customerActiveMonths(
            customer = reactivatedCustomer,
            extraMonths = listOf("2026-12", "2027-01"),
            referenceMonth = "2027-01",
            minimumBillingMonth = "2026-12",
            maximumBillingMonth = "2027-01"
        )
        assertEquals(listOf("2027-01"), activeMonths)

        val statements = BillingCalculator.computeCustomerMonthlyStatements(
            customer = reactivatedCustomer,
            extraFoodEntries = entries,
            absenceRequests = emptyList(),
            payments = payments,
            billingCycles = historicalCycles,
            daysInMonthBase = 30,
            referenceTodayDate = "2027-01-17",
            referenceMonth = "2027-01",
            minimumBillingMonth = "2026-12",
            maximumBillingMonth = "2027-01"
        )

        assertEquals(listOf("2027-01"), statements.keys.toList())
        val jan = statements["2027-01"]!!
        assertFalse(jan.locked)
        assertFalse(jan.closureBill)
        assertEquals(0L, jan.openingFoodBalancePoisha)
        // Jan 15, 16, 17 = 3 days * ৳100 = ৳300 (30,000 poisha) + ৳30 fresh egg = 33,000 poisha
        assertEquals(30_000L, jan.adjustedPackageBillPoisha)
        assertEquals(3_000L, jan.approvedExtraFoodPoisha)
        assertEquals(33_000L, jan.totalBillPoisha)
        assertEquals(10_000L, jan.totalPaymentsReceivedPoisha)
        assertEquals(23_000L, jan.remainingDuePoisha)
    }
}
