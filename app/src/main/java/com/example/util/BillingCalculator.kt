package com.example.util

import com.example.data.model.AbsenceRequest
import com.example.data.model.BillingCycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.PaymentRecord
import com.example.data.model.RefundRecord
import com.example.data.model.SecurityDeposit
import com.google.firebase.Timestamp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object BillingCalculator {

    const val MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH = 5
    const val MONTHLY_PACKAGE_DIVISOR = 30
    const val DAILY_BILLING_EFFECTIVE_DATE = "2026-12-15"
    const val MINIMUM_ACTIVE_BILLING_MONTH = "2026-12"
    const val ABSENCE_MONTHLY_LIMIT_REACHED_BN =
        "আপনি ইতোমধ্যে এই মাসে সর্বোচ্চ ৫ দিনের ছুটি কাটিয়েছেন। এই মাসে আর ছুটির আবেদন করা যাবে না।"
    val BILLED_EXTRA_FOOD_STATUSES = setOf("approved", "corrected", "recorded")

    fun isFoodBillPayment(payment: PaymentRecord): Boolean =
        payment.paymentType != "security_deposit"

    private val DHAKA_TZ: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")
    private val EN_IN_LOCALE: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
    private val BN_BD_LOCALE: Locale = Locale.Builder().setLanguage("bn").setRegion("BD").build()

    private val EN_IN_NUMBER_FORMAT = ThreadLocal.withInitial {
        NumberFormat.getNumberInstance(EN_IN_LOCALE)
    }
    private val ISO_MONTH_DHAKA_FORMAT = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = DHAKA_TZ }
    }
    private val ISO_DATE_DHAKA_FORMAT = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = DHAKA_TZ }
    }
    private val DISPLAY_DATE_DHAKA_FORMAT = ThreadLocal.withInitial {
        SimpleDateFormat("MMMM dd, yyyy", Locale.US).apply { timeZone = DHAKA_TZ }
    }
    private val DISPLAY_TS_DHAKA_FORMAT = ThreadLocal.withInitial {
        SimpleDateFormat("MMMM dd, yyyy, hh:mm a", Locale.US).apply { timeZone = DHAKA_TZ }
    }
    private val MONTH_LABEL_EN_FORMAT = ThreadLocal.withInitial {
        SimpleDateFormat("MMMM yyyy", Locale.US).apply { timeZone = DHAKA_TZ }
    }
    private val MONTH_LABEL_BN_FORMAT = ThreadLocal.withInitial {
        SimpleDateFormat("MMMM yyyy", BN_BD_LOCALE).apply { timeZone = DHAKA_TZ }
    }
    private val MONTH_NAMES_EN = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    private fun isLeapYear(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

    private fun daysInMonthFor(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 0
    }

    private fun parseDigitSegment(s: String, start: Int, end: Int): Int {
        var acc = 0
        for (i in start until end) {
            val d = s[i] - '0'
            if (d !in 0..9) return -1
            acc = acc * 10 + d
        }
        return acc
    }

    private fun parseIsoDateParts(dateStr: String): Triple<Int, Int, Int>? {
        if (dateStr.length != 10 || dateStr[4] != '-' || dateStr[7] != '-') return null
        val year = parseDigitSegment(dateStr, 0, 4)
        val month = parseDigitSegment(dateStr, 5, 7)
        val day = parseDigitSegment(dateStr, 8, 10)
        if (year < 1 || month !in 1..12) return null
        val maxDay = daysInMonthFor(year, month)
        if (day !in 1..maxDay) return null
        return Triple(year, month, day)
    }

    private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val doy = (153L * (month + if (month > 2) -3 else 9) + 2L) / 5L + day - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    private fun civilFromDays(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719468L
        val era = (if (z >= 0L) z else z - 146096L) / 146097L
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        var y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + if (mp < 10L) 3L else -9L
        if (m <= 2L) y += 1L
        return Triple(y.toInt(), m.toInt(), d.toInt())
    }

    private fun formatIsoParts(year: Int, month: Int, day: Int): String {
        val sb = StringBuilder(10)
        sb.append(year.toString().padStart(4, '0'))
        sb.append('-')
        if (month < 10) sb.append('0')
        sb.append(month)
        sb.append('-')
        if (day < 10) sb.append('0')
        sb.append(day)
        return sb.toString()
    }

    fun calculateFixedAbsenceNetDailyPoisha(
        packagePricePoisha: Long,
        fixedDeductionPerDayPoisha: Long,
        divisor: Int = 30
    ): Long {
        if (packagePricePoisha <= 0L || divisor <= 0) return 0L
        val safeDeduction = fixedDeductionPerDayPoisha.coerceAtLeast(0L)
        val numerator = (packagePricePoisha - safeDeduction * divisor.toLong()).coerceAtLeast(0L)
        return BigDecimal.valueOf(numerator)
            .divide(BigDecimal.valueOf(divisor.toLong()), 0, RoundingMode.HALF_UP)
            .toLong()
            .coerceIn(0L, packagePricePoisha)
    }

    fun calculateFixedAbsenceDeductionForDaysPoisha(
        packagePricePoisha: Long,
        fixedDeductionPerDayPoisha: Long,
        eligibleDays: Int,
        divisor: Int = 30
    ): Long {
        if (packagePricePoisha <= 0L || eligibleDays <= 0 || divisor <= 0) return 0L
        val safeDays = eligibleDays.toLong()
        val safeDeduction = fixedDeductionPerDayPoisha.coerceAtLeast(0L)
        val effectiveNumeratorDeduction = minOf(packagePricePoisha, safeDeduction * divisor.toLong())
        return BigDecimal.valueOf(effectiveNumeratorDeduction)
            .multiply(BigDecimal.valueOf(safeDays))
            .divide(BigDecimal.valueOf(divisor.toLong()), 0, RoundingMode.HALF_UP)
            .toLong()
            .coerceIn(0L, packagePricePoisha)
    }

    fun calculateAbsenceDeductionPoisha(
        packagePricePoisha: Long,
        daysInMonth: Int,
        mealsPerDay: Int,
        absenceType: String,
        daysCount: Int,
        mealsSkippedCount: Int,
        fixedAbsenceDeductionPerDayPoisha: Long? = null
    ): Long {
        if (packagePricePoisha <= 0L || daysInMonth <= 0) return 0L
        if (fixedAbsenceDeductionPerDayPoisha != null) {
            return calculateFixedAbsenceDeductionForDaysPoisha(
                packagePricePoisha = packagePricePoisha,
                fixedDeductionPerDayPoisha = fixedAbsenceDeductionPerDayPoisha,
                eligibleDays = daysCount.coerceAtLeast(0),
                divisor = daysInMonth
            )
        }
        return if (absenceType == "meal_wise" && mealsPerDay > 0) {
            val totalMeals = daysInMonth.toLong() * mealsPerDay.toLong()
            if (totalMeals <= 0L) return 0L
            BigDecimal.valueOf(packagePricePoisha)
                .multiply(BigDecimal.valueOf(mealsSkippedCount.coerceAtLeast(0).toLong()))
                .multiply(BigDecimal("0.80"))
                .divide(BigDecimal.valueOf(totalMeals), 0, RoundingMode.HALF_UP)
                .toLong()
                .coerceAtMost(packagePricePoisha)
        } else {
            BigDecimal.valueOf(packagePricePoisha)
                .multiply(BigDecimal.valueOf(daysCount.coerceAtLeast(0).toLong()))
                .multiply(BigDecimal("0.80"))
                .divide(BigDecimal.valueOf(daysInMonth.toLong()), 0, RoundingMode.HALF_UP)
                .toLong()
                .coerceAtMost(packagePricePoisha)
        }
    }

    fun calculateProratedPackagePoisha(
        packagePricePoisha: Long,
        serviceDays: Int,
        daysInMonth: Int
    ): Long {
        if (packagePricePoisha <= 0L || serviceDays <= 0 || daysInMonth <= 0) return 0L
        if (serviceDays >= daysInMonth) return packagePricePoisha
        return BigDecimal.valueOf(packagePricePoisha)
            .multiply(BigDecimal.valueOf(serviceDays.toLong()))
            .divide(BigDecimal.valueOf(daysInMonth.toLong()), 0, RoundingMode.HALF_UP)
            .toLong()
            .coerceIn(0L, packagePricePoisha)
    }

    data class AbsenceMonthBreakdown(
        val billingMonth: String,
        val totalApprovedAbsenceDays: Int,
        val eligibleAbsenceDays: Int,
        val nonDeductibleAbsenceDays: Int,
        val approvedUniqueDates: Set<String>,
        val deductionPoisha: Long
    ) {
        val capApplied: Boolean get() = totalApprovedAbsenceDays > eligibleAbsenceDays
    }

    fun approvedUniqueAbsenceDatesInMonth(
        absenceRequests: List<AbsenceRequest>,
        billingMonth: String,
        windowStartDate: String? = null,
        windowEndDate: String? = null
    ): Set<String> {
        if (!isValidBillingMonth(billingMonth)) return emptySet()
        val approved = absenceRequests.filter { req ->
            req.status == "approved" && (
                req.billingMonth == billingMonth ||
                    (isValidIsoDate(req.startDate) && isValidIsoDate(req.endDate) &&
                        req.startDate.take(7) <= billingMonth && req.endDate.take(7) >= billingMonth)
                )
        }
        val uniqueDates = linkedSetOf<String>()
        approved.forEach { req ->
            val dates = enumerateDatesInMonth(
                startDate = req.startDate,
                endDate = req.endDate,
                billingMonth = billingMonth,
                minDate = windowStartDate,
                maxDate = windowEndDate
            )
            if (dates.isNotEmpty()) {
                uniqueDates.addAll(dates)
            } else if (req.billingMonth == billingMonth && req.daysCount > 0L) {
                for (i in 1..req.daysCount.toInt().coerceAtMost(31)) {
                    uniqueDates.add("$billingMonth-legacy-${req.id}-$i")
                }
            }
        }
        return uniqueDates
    }

    fun toBanglaDigits(value: Int): String {
        val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
        return value.toString().map { ch ->
            if (ch in '0'..'9') bnDigits[ch - '0'] else ch
        }.joinToString("")
    }

    fun formatAbsenceAllowanceMessageBn(usedDays: Int, remainingDays: Int): String {
        val safeUsed = usedDays.coerceAtLeast(0)
        val safeRemaining = remainingDays.coerceAtLeast(0)
        if (safeRemaining <= 0 || safeUsed >= MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH) {
            return ABSENCE_MONTHLY_LIMIT_REACHED_BN
        }
        return "আপনি ইতোমধ্যে এই মাসে ${toBanglaDigits(safeUsed)} দিন ছুটি কাটিয়েছেন। আপনি আর সর্বোচ্চ ${toBanglaDigits(safeRemaining)} দিন ছুটি নিতে পারবেন।"
    }

    fun approvedAbsenceDaysCountInMonth(
        absenceRequests: List<AbsenceRequest>,
        billingMonth: String,
        windowStartDate: String? = null,
        windowEndDate: String? = null
    ): Int = approvedUniqueAbsenceDatesInMonth(
        absenceRequests = absenceRequests,
        billingMonth = billingMonth,
        windowStartDate = windowStartDate,
        windowEndDate = windowEndDate
    ).size

    fun remainingAbsenceAllowanceInMonth(
        absenceRequests: List<AbsenceRequest>,
        billingMonth: String,
        windowStartDate: String? = null,
        windowEndDate: String? = null
    ): Int = (MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH - approvedAbsenceDaysCountInMonth(
        absenceRequests = absenceRequests,
        billingMonth = billingMonth,
        windowStartDate = windowStartDate,
        windowEndDate = windowEndDate
    )).coerceAtLeast(0)

    fun validateAbsenceRequestAllowance(
        absenceRequests: List<AbsenceRequest>,
        startDate: String,
        endDate: String,
        daysCount: Int,
        isBangla: Boolean = true,
        windowStartDate: String? = null,
        windowEndDate: String? = null
    ): Result<Unit> {
        if (!isValidIsoDate(startDate) || !isValidIsoDate(endDate) || endDate < startDate || daysCount < 1) {
            return Result.failure(IllegalArgumentException("Invalid absence date range."))
        }
        val spannedMonths = enumerateMonthsBetween(startDate.take(7), endDate.take(7)).sorted()
        for (month in spannedMonths) {
            val approvedDates = approvedUniqueAbsenceDatesInMonth(
                absenceRequests = absenceRequests,
                billingMonth = month,
                windowStartDate = windowStartDate,
                windowEndDate = windowEndDate
            )
            val usedCount = approvedDates.size
            val remaining = (MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH - usedCount).coerceAtLeast(0)
            if (remaining <= 0) {
                return Result.failure(IllegalStateException(ABSENCE_MONTHLY_LIMIT_REACHED_BN))
            }
            val requestedInMonth = enumerateDatesInMonth(startDate, endDate, month)
            val requestedDaysInMonth = if (spannedMonths.size == 1) {
                maxOf(requestedInMonth.size, daysCount)
            } else {
                requestedInMonth.size
            }
            if (requestedDaysInMonth > remaining) {
                return Result.failure(
                    IllegalStateException(formatAbsenceAllowanceMessageBn(usedCount, remaining))
                )
            }
        }
        return Result.success(Unit)
    }

    fun calculateMonthlyAbsenceBreakdown(
        absenceRequests: List<AbsenceRequest>,
        billingMonth: String,
        packagePricePoisha: Long,
        daysInMonthBase: Int,
        mealsPerDay: Int = 3,
        absenceMode: String = "full_day",
        windowStartDate: String? = null,
        windowEndDate: String? = null,
        fixedAbsenceDeductionPerDayPoisha: Long? = null
    ): AbsenceMonthBreakdown {
        val approved = absenceRequests.filter { req ->
            req.status == "approved" && (
                req.billingMonth == billingMonth ||
                    (isValidIsoDate(req.startDate) && isValidIsoDate(req.endDate) &&
                        req.startDate.take(7) <= billingMonth && req.endDate.take(7) >= billingMonth)
                )
        }
        val uniqueDates = linkedSetOf<String>()
        val mealsPerDate = linkedMapOf<String, Int>()
        val safeMealsPerDay = mealsPerDay.coerceAtLeast(1)

        approved.forEach { req ->
            val dates = enumerateDatesInMonth(
                startDate = req.startDate,
                endDate = req.endDate,
                billingMonth = billingMonth,
                minDate = windowStartDate,
                maxDate = windowEndDate
            )
            if (dates.isNotEmpty()) {
                val perDayMeals = if (req.absenceType == "meal_wise" && req.daysCount <= 1L) {
                    req.mealsSkippedCount.toInt().coerceIn(1, safeMealsPerDay)
                } else {
                    safeMealsPerDay
                }
                dates.forEach { d ->
                    uniqueDates.add(d)
                    val prev = mealsPerDate[d] ?: 0
                    mealsPerDate[d] = maxOf(prev, perDayMeals).coerceAtMost(safeMealsPerDay)
                }
            }
        }

        val totalApprovedDays = uniqueDates.size
        val eligibleDays = totalApprovedDays.coerceAtMost(MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH)
        val nonDeductibleDays = (totalApprovedDays - eligibleDays).coerceAtLeast(0)

        val useMealWise = absenceMode == "meal_wise" &&
            approved.any { it.absenceType == "meal_wise" && it.daysCount <= 1L }

        val deduction = if (eligibleDays == 0 || packagePricePoisha <= 0L) {
            0L
        } else if (fixedAbsenceDeductionPerDayPoisha != null) {
            calculateFixedAbsenceDeductionForDaysPoisha(
                packagePricePoisha = packagePricePoisha,
                fixedDeductionPerDayPoisha = fixedAbsenceDeductionPerDayPoisha,
                eligibleDays = eligibleDays,
                divisor = daysInMonthBase
            )
        } else if (useMealWise) {
            val cappedMeals = mealsPerDate.entries
                .sortedBy { it.key }
                .take(MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH)
                .sumOf { it.value }
                .coerceAtMost(MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH * safeMealsPerDay)
            calculateAbsenceDeductionPoisha(
                packagePricePoisha = packagePricePoisha,
                daysInMonth = daysInMonthBase,
                mealsPerDay = safeMealsPerDay,
                absenceType = "meal_wise",
                daysCount = eligibleDays,
                mealsSkippedCount = cappedMeals
            )
        } else {
            calculateAbsenceDeductionPoisha(
                packagePricePoisha = packagePricePoisha,
                daysInMonth = daysInMonthBase,
                mealsPerDay = safeMealsPerDay,
                absenceType = "full_day",
                daysCount = eligibleDays,
                mealsSkippedCount = eligibleDays * safeMealsPerDay
            )
        }

        return AbsenceMonthBreakdown(
            billingMonth = billingMonth,
            totalApprovedAbsenceDays = totalApprovedDays,
            eligibleAbsenceDays = eligibleDays,
            nonDeductibleAbsenceDays = nonDeductibleDays,
            approvedUniqueDates = uniqueDates,
            deductionPoisha = deduction
        )
    }

    data class BillCalculationResult(
        val finalBillPoisha: Long,
        val remainingDuePoisha: Long,
        val advanceCreditPoisha: Long,
        val status: String
    )

    fun computeMonthlyBill(
        packagePricePoisha: Long,
        absenceDeductionPoisha: Long,
        extraFoodTotalPoisha: Long,
        otherChargesPoisha: Long,
        creditsAppliedPoisha: Long,
        totalPaidPoisha: Long
    ): BillCalculationResult {
        val adjustedPackage = (packagePricePoisha - absenceDeductionPoisha).coerceAtLeast(0L)
        val grossBill = adjustedPackage + extraFoodTotalPoisha + otherChargesPoisha
        val finalBill = (grossBill - creditsAppliedPoisha).coerceAtLeast(0L)
        val remainingDue = (finalBill - totalPaidPoisha).coerceAtLeast(0L)
        val advanceCredit = (totalPaidPoisha - finalBill).coerceAtLeast(0L)
        val status = when {
            finalBill == 0L || remainingDue == 0L -> "paid"
            totalPaidPoisha > 0L -> "partial"
            else -> "unpaid"
        }
        return BillCalculationResult(
            finalBillPoisha = finalBill,
            remainingDuePoisha = remainingDue,
            advanceCreditPoisha = advanceCredit,
            status = status
        )
    }

    fun formatBdt(poisha: Long): String {
        val isNegative = poisha < 0
        val absPoisha = kotlin.math.abs(poisha)
        val taka = absPoisha / 100
        val remPoisha = absPoisha % 100
        val formatter = EN_IN_NUMBER_FORMAT.get()!!
        val formattedTaka = formatter.format(taka)
        val sign = if (isNegative) "-" else ""
        return if (remPoisha == 0L) {
            "${sign}৳$formattedTaka"
        } else {
            val pStr = remPoisha.toString().padStart(2, '0')
            "${sign}৳$formattedTaka.$pStr"
        }
    }

    fun takaToPoisha(takaInput: String): Long? {
        val cleaned = takaInput.trim().replace(",", "").replace("৳", "")
        if (cleaned.isEmpty()) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        if (bd < BigDecimal.ZERO) return null
        return bd.multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
    }

    fun currentBillingMonth(): String {
        return ISO_MONTH_DHAKA_FORMAT.get()!!.format(Date())
    }

    fun todayDate(): String {
        return ISO_DATE_DHAKA_FORMAT.get()!!.format(Date())
    }

    fun formatMonthLabel(billingMonth: String, isBangla: Boolean = false): String {
        if (!isValidBillingMonth(billingMonth)) return billingMonth
        return try {
            val date = ISO_MONTH_DHAKA_FORMAT.get()!!.parse(billingMonth) ?: return billingMonth
            val fmt = if (isBangla) MONTH_LABEL_BN_FORMAT.get()!! else MONTH_LABEL_EN_FORMAT.get()!!
            fmt.format(date)
        } catch (_: Exception) {
            billingMonth
        }
    }

    /**
     * Generates chronological calendar months starting at [currentMonth] (Asia/Dhaka) and moving forward.
     * Past months are intentionally excluded so dashboard navigation flows cleanly into upcoming months.
     */
    fun forwardDashboardMonths(
        count: Int = 12,
        currentMonth: String = currentBillingMonth()
    ): List<String> {
        val safeCount = count.coerceIn(1, 36)
        val start = if (isValidBillingMonth(currentMonth)) currentMonth else currentBillingMonth()
        var year = parseDigitSegment(start, 0, 4)
        var month = parseDigitSegment(start, 5, 7)
        if (year < 1 || month !in 1..12) return listOf(currentBillingMonth())
        return buildList(safeCount) {
            repeat(safeCount) {
                add("${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}")
                month++
                if (month > 12) {
                    month = 1
                    year++
                }
            }
        }
    }

    data class ElapsedMonthPartition(
        val allElapsedMonths: List<String>,
        val visibleMonths: List<String>,
        val olderMonths: List<String>
    )

    fun monthNameAndYear(billingMonth: String, isBangla: Boolean = false): Pair<String, String> {
        if (!isValidBillingMonth(billingMonth)) return billingMonth to ""
        val year = billingMonth.substring(0, 4)
        val monthIdx = parseDigitSegment(billingMonth, 5, 7) - 1
        if (!isBangla && monthIdx in MONTH_NAMES_EN.indices) {
            return MONTH_NAMES_EN[monthIdx] to year
        }
        return try {
            val date = ISO_MONTH_DHAKA_FORMAT.get()!!.parse(billingMonth)
            if (date != null) {
                val monthFmt = SimpleDateFormat("MMMM", if (isBangla) BN_BD_LOCALE else Locale.US).apply {
                    timeZone = DHAKA_TZ
                }
                val yearFmt = SimpleDateFormat("yyyy", if (isBangla) BN_BD_LOCALE else Locale.US).apply {
                    timeZone = DHAKA_TZ
                }
                monthFmt.format(date) to yearFmt.format(date)
            } else {
                billingMonth to ""
            }
        } catch (_: Exception) {
            billingMonth to ""
        }
    }

    /**
     * Resolves the global mess accounting start month (`YYYY-MM`) in Asia/Dhaka.
     * Uses explicit [settingsStartMonth] when valid and not in the future; otherwise picks the
     * earliest valid mess ledger record month if earlier than the launch month [MINIMUM_ACTIVE_BILLING_MONTH],
     * falling back to `min(MINIMUM_ACTIVE_BILLING_MONTH, currentMonth)`.
     * Never derives start month from only a single customer profile.
     */
    fun resolveAccountingStartMonth(
        settingsStartMonth: String = "",
        billingCycles: List<BillingCycle> = emptyList(),
        payments: List<PaymentRecord> = emptyList(),
        extraFoodEntries: List<ExtraFoodEntry> = emptyList(),
        absenceRequests: List<AbsenceRequest> = emptyList(),
        currentMonth: String = currentBillingMonth(),
        dailyBills: List<DailyBill> = emptyList()
    ): String {
        val safeCurrent = if (isValidBillingMonth(currentMonth)) currentMonth else currentBillingMonth()
        val trimmedConfig = settingsStartMonth.trim()
        if (isValidBillingMonth(trimmedConfig) && trimmedConfig <= safeCurrent) {
            return trimmedConfig
        }
        val defaultLaunch = minOf(MINIMUM_ACTIVE_BILLING_MONTH, safeCurrent)
        val candidateMonths = buildList {
            billingCycles.forEach { if (isValidBillingMonth(it.billingMonth)) add(it.billingMonth) }
            payments.forEach {
                val m = it.billingMonth.takeIf { bm -> isValidBillingMonth(bm) }
                    ?: it.paymentDate.takeIf { d -> isValidIsoDate(d) }?.take(7)
                if (m != null) add(m)
            }
            extraFoodEntries.forEach {
                val m = it.billingMonth.takeIf { bm -> isValidBillingMonth(bm) }
                    ?: it.entryDate.takeIf { d -> isValidIsoDate(d) }?.take(7)
                if (m != null) add(m)
            }
            dailyBills.filter { it.status != "deleted" }.forEach {
                val m = it.billingMonth.takeIf { bm -> isValidBillingMonth(bm) }
                    ?: it.billDate.takeIf { d -> isValidIsoDate(d) }?.take(7)
                if (m != null) add(m)
            }
            absenceRequests.forEach {
                val m = it.billingMonth.takeIf { bm -> isValidBillingMonth(bm) }
                    ?: it.startDate.takeIf { d -> isValidIsoDate(d) }?.take(7)
                if (m != null) add(m)
            }
        }.filter { it <= safeCurrent }

        val earliestRecord = candidateMonths.minOrNull()
        return if (earliestRecord != null && earliestRecord < defaultLaunch) {
            earliestRecord
        } else {
            defaultLaunch
        }
    }

    /**
     * Generates all elapsed calendar months from [accountingStartMonth] through [currentMonth]
     * inclusive in ascending chronological order (oldest -> newest). Future months (`> currentMonth`)
     * are never included.
     */
    fun elapsedDashboardMonths(
        accountingStartMonth: String,
        currentMonth: String = currentBillingMonth()
    ): List<String> {
        val safeCurrent = if (isValidBillingMonth(currentMonth)) currentMonth else currentBillingMonth()
        val safeStart = if (isValidBillingMonth(accountingStartMonth) && accountingStartMonth <= safeCurrent) {
            accountingStartMonth
        } else {
            safeCurrent
        }
        return enumerateMonthsBetween(safeStart, safeCurrent).sorted()
    }

    /**
     * Partitions elapsed months into:
     * - [visibleMonths]: up to [maxVisible] (default 12) most recent elapsed months in ascending chronological order.
     * - [olderMonths]: any remaining earlier elapsed months between [accountingStartMonth] and the month right
     *   before [visibleMonths.first()], sorted newest-first for quick selection inside the "Older Month" picker.
     */
    fun splitElapsedDashboardMonths(
        accountingStartMonth: String,
        currentMonth: String = currentBillingMonth(),
        maxVisible: Int = 12
    ): ElapsedMonthPartition {
        val safeMax = maxVisible.coerceAtLeast(1)
        val allElapsed = elapsedDashboardMonths(accountingStartMonth, currentMonth)
        val visible = allElapsed.takeLast(safeMax)
        val older = if (allElapsed.size > safeMax) {
            allElapsed.dropLast(safeMax).sortedDescending()
        } else {
            emptyList()
        }
        return ElapsedMonthPartition(
            allElapsedMonths = allElapsed,
            visibleMonths = visible,
            olderMonths = older
        )
    }

    fun isValidIsoDate(dateStr: String): Boolean = parseIsoDateParts(dateStr) != null

    fun isValidBillingMonth(monthStr: String): Boolean {
        if (monthStr.length != 7 || monthStr[4] != '-') return false
        val year = parseDigitSegment(monthStr, 0, 4)
        val month = parseDigitSegment(monthStr, 5, 7)
        return year >= 1 && month in 1..12
    }

    fun millisToIsoDate(utcMillis: Long): String {
        val epochDay = Math.floorDiv(utcMillis, 86_400_000L)
        val (y, m, d) = civilFromDays(epochDay)
        return formatIsoParts(y, m, d)
    }

    fun isoDateToUtcMillis(dateStr: String): Long? {
        val (y, m, d) = parseIsoDateParts(dateStr) ?: return null
        return daysFromCivil(y, m, d) * 86_400_000L
    }

    fun addDaysToIsoDate(isoDate: String, deltaDays: Int): String? {
        val (y, m, d) = parseIsoDateParts(isoDate) ?: return null
        val (ny, nm, nd) = civilFromDays(daysFromCivil(y, m, d) + deltaDays.toLong())
        return formatIsoParts(ny, nm, nd)
    }

    fun calculateInclusiveEndDate(startDate: String, daysCount: Int): String? {
        if (daysCount < 1) return null
        return addDaysToIsoDate(startDate, daysCount - 1)
    }

    fun calculateInclusiveDaysBetween(startDate: String, endDate: String): Int {
        val (sy, sm, sd) = parseIsoDateParts(startDate) ?: return 0
        val (ey, em, ed) = parseIsoDateParts(endDate) ?: return 0
        val startDay = daysFromCivil(sy, sm, sd)
        val endDay = daysFromCivil(ey, em, ed)
        if (endDay < startDay) return 0
        return (endDay - startDay).toInt() + 1
    }

    fun calendarDaysInMonth(billingMonth: String): Int {
        if (!isValidBillingMonth(billingMonth)) return 30
        val year = parseDigitSegment(billingMonth, 0, 4)
        val month = parseDigitSegment(billingMonth, 5, 7)
        return daysInMonthFor(year, month).takeIf { it > 0 } ?: 30
    }

    fun monthStartIso(billingMonth: String): String = "$billingMonth-01"

    fun monthEndIso(billingMonth: String): String {
        val days = calendarDaysInMonth(billingMonth)
        return "$billingMonth-${days.toString().padStart(2, '0')}"
    }

    fun enumerateDatesInMonth(
        startDate: String,
        endDate: String,
        billingMonth: String,
        minDate: String? = null,
        maxDate: String? = null
    ): List<String> {
        if (!isValidIsoDate(startDate) || !isValidIsoDate(endDate) || !isValidBillingMonth(billingMonth)) {
            return emptyList()
        }
        if (endDate < startDate) return emptyList()
        var effectiveStart = maxOf(startDate, monthStartIso(billingMonth))
        var effectiveEnd = minOf(endDate, monthEndIso(billingMonth))
        if (minDate != null && isValidIsoDate(minDate)) {
            effectiveStart = maxOf(effectiveStart, minDate)
        }
        if (maxDate != null && isValidIsoDate(maxDate)) {
            effectiveEnd = minOf(effectiveEnd, maxDate)
        }
        if (effectiveEnd < effectiveStart) return emptyList()
        val count = calculateInclusiveDaysBetween(effectiveStart, effectiveEnd)
        return (0 until count).mapNotNull { offset -> addDaysToIsoDate(effectiveStart, offset) }
    }

    fun effectiveStartDate(customer: CustomerProfile): String {
        return customer.mealStartingDate.takeIf { isValidIsoDate(it) }
            ?: customer.joiningDate.takeIf { isValidIsoDate(it) }
            ?: todayDate()
    }

    fun effectiveStartMonth(customer: CustomerProfile): String {
        return effectiveStartDate(customer).take(7)
    }

    fun enumerateMonthsBetween(startMonth: String, endMonth: String): List<String> {
        if (!isValidBillingMonth(startMonth) || !isValidBillingMonth(endMonth)) return emptyList()
        if (endMonth < startMonth) return emptyList()
        val startParts = startMonth.split("-")
        val endParts = endMonth.split("-")
        var year = startParts[0].toInt()
        var month = startParts[1].toInt()
        val endYear = endParts[0].toInt()
        val endMonthNum = endParts[1].toInt()
        val result = mutableListOf<String>()
        while (year < endYear || (year == endYear && month <= endMonthNum)) {
            result.add("${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}")
            month++
            if (month > 12) {
                month = 1
                year++
            }
        }
        return result.sortedDescending()
    }

    private fun Timestamp.isBefore(other: Timestamp): Boolean {
        return seconds < other.seconds || (seconds == other.seconds && nanoseconds < other.nanoseconds)
    }

    fun isFromCurrentMembership(
        customer: CustomerProfile,
        createdAt: Timestamp? = null,
        recordDateIso: String? = null,
        recordMonth: String? = null
    ): Boolean {
        val startMonth = effectiveStartMonth(customer)
        if (!recordMonth.isNullOrBlank() && isValidBillingMonth(recordMonth) && recordMonth < startMonth) {
            return false
        }
        val reactTs = customer.reactivatedAt ?: return true
        if (createdAt != null) {
            return !createdAt.isBefore(reactTs)
        }
        if (!recordDateIso.isNullOrBlank() && isValidIsoDate(recordDateIso) && isValidIsoDate(customer.joiningDate)) {
            return recordDateIso >= customer.joiningDate
        }
        return true
    }

    fun isPreReactivationBillingCycle(
        customer: CustomerProfile,
        cycle: BillingCycle
    ): Boolean {
        if (cycle.closureBill && customer.normalizedStatus() != "closed") {
            return true
        }
        val reactTs = customer.reactivatedAt ?: return false
        val startMonth = effectiveStartMonth(customer)
        if (isValidBillingMonth(cycle.billingMonth) && cycle.billingMonth < startMonth) {
            return true
        }
        val cycleTs = cycle.updatedAt ?: cycle.createdAt
        return cycleTs != null && cycleTs.isBefore(reactTs)
    }

    fun activeBillingCycleForMonth(
        customer: CustomerProfile,
        billingCycles: List<BillingCycle>,
        billingMonth: String
    ): BillingCycle? {
        return billingCycles
            .filter { it.billingMonth == billingMonth && !isPreReactivationBillingCycle(customer, it) }
            .sortedWith(
                compareByDescending<BillingCycle> { (it.updatedAt ?: it.createdAt)?.seconds ?: 0L }
                    .thenByDescending { (it.updatedAt ?: it.createdAt)?.nanoseconds ?: 0 }
            )
            .firstOrNull()
    }

    fun customerActiveMonths(
        customer: CustomerProfile,
        extraMonths: Collection<String> = emptyList(),
        referenceMonth: String = currentBillingMonth(),
        minimumBillingMonth: String = MINIMUM_ACTIVE_BILLING_MONTH,
        maximumBillingMonth: String? = null
    ): List<String> {
        val rawStart = effectiveStartMonth(customer)
        val startMonth = maxOf(rawStart, minimumBillingMonth)
        val rawEndMonth = if (customer.status == "closed" && isValidIsoDate(customer.leavingDate)) {
            maxOf(startMonth, customer.leavingDate.take(7))
        } else {
            maxOf(startMonth, referenceMonth)
        }
        val endMonth = if (maximumBillingMonth != null && isValidBillingMonth(maximumBillingMonth)) {
            minOf(rawEndMonth, maximumBillingMonth)
        } else {
            rawEndMonth
        }
        val base = if (startMonth <= endMonth) {
            enumerateMonthsBetween(startMonth, endMonth).toMutableSet()
        } else {
            linkedSetOf()
        }
        val maxExtraMonth = maximumBillingMonth?.takeIf { isValidBillingMonth(it) } ?: endMonth
        val minExtraMonth = startMonth
        extraMonths.filter { isValidBillingMonth(it) && it >= minExtraMonth && it <= maxExtraMonth }
            .forEach { base.add(it) }
        return base.sortedDescending()
    }

    fun messActiveMonths(
        customers: List<CustomerProfile>,
        billingCycles: List<BillingCycle>,
        payments: List<PaymentRecord>,
        extraFoodEntries: List<ExtraFoodEntry>,
        absenceRequests: List<AbsenceRequest>,
        referenceMonth: String = currentBillingMonth(),
        dailyBills: List<DailyBill> = emptyList()
    ): List<String> {
        val customerStarts = customers
            .filter { it.status != "rejected" }
            .map { effectiveStartMonth(it) }
            .filter { isValidBillingMonth(it) }
        val rawEarliest = customerStarts.minOrNull() ?: referenceMonth
        val earliestStart = maxOf(rawEarliest, MINIMUM_ACTIVE_BILLING_MONTH)
        val maxEnd = maxOf(
            referenceMonth,
            customers.filter { it.status == "closed" && isValidIsoDate(it.leavingDate) }
                .maxOfOrNull { it.leavingDate.take(7) } ?: referenceMonth
        )
        val result = enumerateMonthsBetween(earliestStart, maxEnd).toMutableSet()
        billingCycles.map { it.billingMonth }.filter { isValidBillingMonth(it) && it >= earliestStart }.forEach { result.add(it) }
        payments.map { it.billingMonth }.filter { isValidBillingMonth(it) && it >= earliestStart }.forEach { result.add(it) }
        extraFoodEntries.map { it.billingMonth }.filter { isValidBillingMonth(it) && it >= earliestStart }.forEach { result.add(it) }
        dailyBills.filter { it.status != "deleted" }.map { it.billingMonth }.filter { isValidBillingMonth(it) && it >= earliestStart }.forEach { result.add(it) }
        absenceRequests.map { it.billingMonth }.filter { isValidBillingMonth(it) && it >= earliestStart }.forEach { result.add(it) }
        if (result.isEmpty()) result.add(maxOf(referenceMonth, MINIMUM_ACTIVE_BILLING_MONTH))
        return result.sortedDescending()
    }

    fun formatDisplayDate(dateStr: String?): String {
        if (dateStr.isNullOrBlank()) return "-"
        val clean = dateStr.trim()
        val parts = if (clean.length == 10) {
            parseIsoDateParts(clean)
        } else if (clean.length > 10) {
            parseIsoDateParts(clean.substring(0, 10))
        } else {
            null
        }
        if (parts == null) return clean
        val (year, month, day) = parts
        val dayStr = if (day < 10) "0$day" else day.toString()
        return "${MONTH_NAMES_EN[month - 1]} $dayStr, $year"
    }

    fun formatDisplayDate(date: Date?): String {
        if (date == null) return "-"
        return DISPLAY_DATE_DHAKA_FORMAT.get()!!.format(date)
    }

    fun formatTimestamp(timestamp: Timestamp?): String {
        if (timestamp == null) return "-"
        return DISPLAY_TS_DHAKA_FORMAT.get()!!.format(timestamp.toDate())
    }

    fun nowDisplayLabel(): String {
        return DISPLAY_TS_DHAKA_FORMAT.get()!!.format(Date())
    }

    data class DailyBillingDay(
        val dateIso: String,
        val displayDate: String,
        val dayNumber: Int,
        val isBillable: Boolean,
        val isAbsence: Boolean,
        val absenceReason: String? = null,
        val dailyChargePoisha: Long,
        val cumulativePackagePoisha: Long,
        val isNonDeductibleAbsence: Boolean = false
    )

    data class DailyBillingBreakdown(
        val billingMonth: String,
        val packagePricePoisha: Long,
        val divisor: Int,
        val mealStartingDate: String,
        val mealStartingDateIso: String,
        val eligibleDaysCount: Int,
        val approvedAbsenceDaysCount: Int,
        val totalDaysInWindow: Int,
        val accumulatedPackageBillPoisha: Long,
        val currentDailyRatePoisha: Long,
        val days: List<DailyBillingDay>,
        val totalApprovedAbsenceDaysCount: Int = approvedAbsenceDaysCount,
        val nonDeductibleAbsenceDaysCount: Int = 0,
        val fixedAbsenceDeductionPerDayPoisha: Long? = null
    )

    fun calculateCumulativePackagePoisha(
        packagePricePoisha: Long,
        eligibleDays: Int,
        divisor: Int = 30
    ): Long {
        if (packagePricePoisha <= 0L || eligibleDays <= 0 || divisor <= 0) return 0L
        return BigDecimal.valueOf(packagePricePoisha)
            .multiply(BigDecimal.valueOf(eligibleDays.toLong()))
            .divide(BigDecimal.valueOf(divisor.toLong()), 0, RoundingMode.HALF_UP)
            .toLong()
    }

    fun calculateDailyBillingBreakdown(
        customer: CustomerProfile,
        billingMonth: String,
        absenceRequests: List<AbsenceRequest>,
        storedBill: BillingCycle? = null,
        divisor: Int = 30,
        referenceTodayDate: String = todayDate(),
        fixedAbsenceDeductionPerDayPoisha: Long? = null
    ): DailyBillingBreakdown {
        val effectiveFixedDeduction = fixedAbsenceDeductionPerDayPoisha
            ?: storedBill?.absenceDeductionPerDayPoisha
            ?: customer.absenceDeductionPerDayPoisha
        val isClosure = storedBill?.closureBill == true ||
            (customer.status == "closed" && isValidIsoDate(customer.leavingDate) && customer.leavingDate.take(7) == billingMonth)
        val effectivePkgPrice = if (isClosure) {
            customer.packagePricePoisha
        } else {
            storedBill?.packagePricePoisha ?: customer.packagePricePoisha
        }
        val effectiveDivisor = MONTHLY_PACKAGE_DIVISOR
        val mealStart = effectiveStartDate(customer)
        val effectivePkgStart = run {
            var start = mealStart
            if (customer.effectiveBillingType() == BillingType.MONTHLY_PACKAGE &&
                !customer.billingTypeEffectiveDate.isNullOrBlank() &&
                isValidIsoDate(customer.billingTypeEffectiveDate)
            ) {
                start = maxOf(start, customer.billingTypeEffectiveDate)
            }
            if (storedBill == null &&
                !customer.packageEffectiveDate.isNullOrBlank() &&
                isValidIsoDate(customer.packageEffectiveDate)
            ) {
                start = maxOf(start, customer.packageEffectiveDate)
            }
            start
        }
        val monthStart = monthStartIso(billingMonth)
        val monthEnd = monthEndIso(billingMonth)

        val standardRate = if (effectiveDivisor > 0 && effectivePkgPrice > 0L) {
            BigDecimal.valueOf(effectivePkgPrice)
                .divide(BigDecimal.valueOf(effectiveDivisor.toLong()), 0, RoundingMode.HALF_UP)
                .toLong()
        } else 0L

        val isBillableCustomer = effectivePkgPrice > 0L &&
            (storedBill != null || customer.status !in setOf("pending", "rejected"))

        if (!isBillableCustomer || effectivePkgStart > monthEnd) {
            return DailyBillingBreakdown(
                billingMonth = billingMonth,
                packagePricePoisha = effectivePkgPrice,
                divisor = effectiveDivisor,
                mealStartingDate = formatDisplayDate(effectivePkgStart),
                mealStartingDateIso = effectivePkgStart,
                eligibleDaysCount = 0,
                approvedAbsenceDaysCount = 0,
                totalDaysInWindow = 0,
                accumulatedPackageBillPoisha = 0L,
                currentDailyRatePoisha = standardRate,
                days = emptyList(),
                totalApprovedAbsenceDaysCount = 0,
                nonDeductibleAbsenceDaysCount = 0
            )
        }

        val windowStart = maxOf(monthStart, effectivePkgStart)
        val currentMonth = referenceTodayDate.take(7)
        val windowEnd = when {
            storedBill != null && storedBill.locked -> {
                if (customer.status == "closed" && isValidIsoDate(customer.leavingDate)) {
                    minOf(monthEnd, customer.leavingDate)
                } else {
                    monthEnd
                }
            }
            billingMonth < currentMonth -> {
                if (customer.status == "closed" && isValidIsoDate(customer.leavingDate)) {
                    minOf(monthEnd, customer.leavingDate)
                } else {
                    monthEnd
                }
            }
            billingMonth == currentMonth -> {
                val cap = minOf(monthEnd, referenceTodayDate)
                if (customer.status == "closed" && isValidIsoDate(customer.leavingDate)) {
                    minOf(cap, customer.leavingDate)
                } else {
                    cap
                }
            }
            else -> ""
        }

        if (windowEnd.isEmpty() || windowStart > windowEnd) {
            return DailyBillingBreakdown(
                billingMonth = billingMonth,
                packagePricePoisha = effectivePkgPrice,
                divisor = effectiveDivisor,
                mealStartingDate = formatDisplayDate(mealStart),
                mealStartingDateIso = mealStart,
                eligibleDaysCount = 0,
                approvedAbsenceDaysCount = 0,
                totalDaysInWindow = 0,
                accumulatedPackageBillPoisha = 0L,
                currentDailyRatePoisha = standardRate,
                days = emptyList(),
                totalApprovedAbsenceDaysCount = 0,
                nonDeductibleAbsenceDaysCount = 0
            )
        }

        val approvedDateReasons = linkedMapOf<String, String>()
        absenceRequests
            .filter { it.status == "approved" && isValidIsoDate(it.startDate) && isValidIsoDate(it.endDate) }
            .forEach { req ->
                val dList = enumerateDatesInMonth(
                    startDate = req.startDate,
                    endDate = req.endDate,
                    billingMonth = billingMonth,
                    minDate = windowStart,
                    maxDate = windowEnd
                )
                val reasonText = req.reason.takeIf { !it.isNullOrBlank() } ?: "Approved Absence"
                dList.forEach { d ->
                    if (!approvedDateReasons.containsKey(d)) {
                        approvedDateReasons[d] = reasonText
                    }
                }
            }

        val sortedApprovedDates = approvedDateReasons.keys.sorted()
        val deductibleAbsenceDates = sortedApprovedDates
            .take(MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH)
            .toSet()
        val totalApprovedInWindow = sortedApprovedDates.size
        val nonDeductibleApprovedInWindow = (totalApprovedInWindow - deductibleAbsenceDates.size).coerceAtLeast(0)

        val daysList = mutableListOf<DailyBillingDay>()
        var eligibleCount = 0
        var deductibleAbsenceCount = 0
        var prevCumulative = 0L
        var runningNumerator = 0L
        val maxNumerator = effectivePkgPrice * effectiveDivisor.toLong()
        val absentDayNumerator = effectiveFixedDeduction?.let { fixedDed ->
            (effectivePkgPrice - fixedDed.coerceAtLeast(0L) * effectiveDivisor.toLong()).coerceAtLeast(0L)
        } ?: 0L

        val allDatesInWindow = enumerateDatesInMonth(windowStart, windowEnd, billingMonth)
        allDatesInWindow.forEachIndexed { index, dateIso ->
            val isDeductibleAbsence = deductibleAbsenceDates.contains(dateIso)
            val isNonDeductibleAbsence = !isDeductibleAbsence && approvedDateReasons.containsKey(dateIso)
            val isBillable = !isDeductibleAbsence
            val dailyCharge: Long
            val currentCumulative: Long

            if (isBillable) {
                eligibleCount++
                runningNumerator = (runningNumerator + effectivePkgPrice).coerceAtMost(maxNumerator)
                currentCumulative = BigDecimal.valueOf(runningNumerator)
                    .divide(BigDecimal.valueOf(effectiveDivisor.toLong()), 0, RoundingMode.HALF_UP)
                    .toLong()
                    .coerceIn(0L, effectivePkgPrice)
                dailyCharge = (currentCumulative - prevCumulative).coerceAtLeast(0L)
                prevCumulative = currentCumulative
            } else {
                deductibleAbsenceCount++
                if (effectiveFixedDeduction != null) {
                    runningNumerator = (runningNumerator + absentDayNumerator).coerceAtMost(maxNumerator)
                    currentCumulative = BigDecimal.valueOf(runningNumerator)
                        .divide(BigDecimal.valueOf(effectiveDivisor.toLong()), 0, RoundingMode.HALF_UP)
                        .toLong()
                        .coerceIn(0L, effectivePkgPrice)
                    dailyCharge = (currentCumulative - prevCumulative).coerceAtLeast(0L)
                    prevCumulative = currentCumulative
                } else {
                    dailyCharge = 0L
                    currentCumulative = prevCumulative
                }
            }

            daysList.add(
                DailyBillingDay(
                    dateIso = dateIso,
                    displayDate = formatDisplayDate(dateIso),
                    dayNumber = index + 1,
                    isBillable = isBillable,
                    isAbsence = isDeductibleAbsence,
                    absenceReason = if (isDeductibleAbsence || isNonDeductibleAbsence) approvedDateReasons[dateIso] else null,
                    dailyChargePoisha = dailyCharge,
                    cumulativePackagePoisha = currentCumulative,
                    isNonDeductibleAbsence = isNonDeductibleAbsence
                )
            )
        }

        val totalAccumulated = if (effectiveFixedDeduction != null) {
            BigDecimal.valueOf(runningNumerator)
                .divide(BigDecimal.valueOf(effectiveDivisor.toLong()), 0, RoundingMode.HALF_UP)
                .toLong()
                .coerceIn(0L, effectivePkgPrice)
        } else {
            calculateCumulativePackagePoisha(effectivePkgPrice, eligibleCount, effectiveDivisor)
                .coerceAtMost(effectivePkgPrice)
        }

        return DailyBillingBreakdown(
            billingMonth = billingMonth,
            packagePricePoisha = effectivePkgPrice,
            divisor = effectiveDivisor,
            mealStartingDate = formatDisplayDate(mealStart),
            mealStartingDateIso = mealStart,
            eligibleDaysCount = eligibleCount,
            approvedAbsenceDaysCount = deductibleAbsenceCount,
            totalDaysInWindow = allDatesInWindow.size,
            accumulatedPackageBillPoisha = totalAccumulated,
            currentDailyRatePoisha = standardRate,
            days = daysList,
            totalApprovedAbsenceDaysCount = totalApprovedInWindow,
            nonDeductibleAbsenceDaysCount = nonDeductibleApprovedInWindow,
            fixedAbsenceDeductionPerDayPoisha = effectiveFixedDeduction
        )
    }

    fun effectiveBillingTypeForMonth(
        customer: CustomerProfile,
        billingMonth: String,
        storedBill: BillingCycle? = null
    ): BillingType {
        val storedType = BillingType.fromRaw(storedBill?.billingType)
        if (storedType != null) return storedType
        val currentType = customer.effectiveBillingType()
        val effDate = customer.billingTypeEffectiveDate?.takeIf { isValidIsoDate(it) }
        if (effDate != null && isValidBillingMonth(billingMonth)) {
            val effMonth = effDate.take(7)
            if (billingMonth < effMonth) {
                return if (currentType == BillingType.DAILY_ITEMIZED) {
                    BillingType.MONTHLY_PACKAGE
                } else {
                    BillingType.DAILY_ITEMIZED
                }
            }
        }
        return currentType
    }

    data class CustomerMonthSummary(
        val billingMonth: String,
        val packageId: String,
        val packageName: String,
        val packagePricePoisha: Long,
        val absenceDeductionPoisha: Long,
        val adjustedPackageBillPoisha: Long,
        val approvedExtraFoodPoisha: Long,
        val otherChargesPoisha: Long,
        val creditsAppliedPoisha: Long,
        val totalBillPoisha: Long,
        val advancePaymentsPoisha: Long,
        val pendingAdvancePaymentsPoisha: Long,
        val totalPaymentsReceivedPoisha: Long,
        val pendingPaymentsPoisha: Long,
        val remainingDuePoisha: Long,
        val advanceCreditPoisha: Long,
        val status: String,
        val locked: Boolean,
        val totalApprovedAbsenceDays: Int = 0,
        val eligibleAbsenceDays: Int = 0,
        val nonDeductibleAbsenceDays: Int = 0,
        val serviceDays: Int? = null,
        val daysInMonth: Int? = null,
        val closureBill: Boolean = false,
        val dailyBreakdown: DailyBillingBreakdown? = null,
        val dailyRatePoisha: Long = 0L,
        val eligibleBillingDays: Int = 0,
        val openingFoodBalancePoisha: Long = 0L,
        val netPeriodDuePoisha: Long = 0L,
        val closingBalancePoisha: Long = 0L,
        val periodRemainingDuePoisha: Long = (totalBillPoisha - totalPaymentsReceivedPoisha).coerceAtLeast(0L),
        val periodAdvanceCreditPoisha: Long = (totalPaymentsReceivedPoisha - totalBillPoisha).coerceAtLeast(0L),
        val billingType: BillingType = BillingType.MONTHLY_PACKAGE,
        val dailyBillsPoisha: Long = 0L,
        val dailyBillCount: Int = 0,
        val dailyBillItemCount: Long = 0L,
        val fixedAbsenceDeductionPerDayPoisha: Long? = null
    )

    fun computeCustomerMonthSummary(
        customer: CustomerProfile,
        billingMonth: String,
        extraFoodEntries: List<ExtraFoodEntry>,
        absenceRequests: List<AbsenceRequest>,
        payments: List<PaymentRecord>,
        storedBill: BillingCycle?,
        daysInMonthBase: Int = 30,
        mealsPerDay: Int = 3,
        absenceMode: String = "full_day",
        referenceTodayDate: String = todayDate(),
        openingFoodBalancePoisha: Long = 0L,
        dailyBills: List<DailyBill> = emptyList()
    ): CustomerMonthSummary {
        val effectiveStoredBill = storedBill?.takeUnless { isPreReactivationBillingCycle(customer, it) }
        val activePayments = payments.filter {
            isFromCurrentMembership(customer, it.createdAt, it.paymentDate, it.billingMonth)
        }
        val activeExtraFood = extraFoodEntries.filter {
            isFromCurrentMembership(customer, it.createdAt, it.entryDate, it.billingMonth)
        }
        val activeAbsences = absenceRequests.filter {
            isFromCurrentMembership(customer, it.createdAt, it.startDate, it.billingMonth)
        }
        val activeDailyBills = dailyBills.filter {
            isFromCurrentMembership(customer, it.createdAt, it.billDate, it.billingMonth)
        }

        val monthPayments = activePayments.filter { it.billingMonth == billingMonth && isFoodBillPayment(it) }
        val verifiedAdvance = monthPayments
            .filter { it.status == "verified" && it.paymentType == "advance" }
            .sumOf { it.amountPoisha }
        val pendingAdvance = monthPayments
            .filter { it.status == "pending" && it.paymentType == "advance" }
            .sumOf { it.amountPoisha }
        val pendingTotal = monthPayments
            .filter { it.status == "pending" }
            .sumOf { it.amountPoisha }
        val verifiedPaid = monthPayments
            .filter { it.status == "verified" }
            .sumOf { it.amountPoisha }

        val validMonthDailyBills = activeDailyBills.filter {
            it.status != "deleted" && it.billingMonth == billingMonth
        }
        val monthDailyBillsPoisha = validMonthDailyBills.sumOf { it.effectiveGrandTotalPoisha() }
        val monthDailyBillCount = validMonthDailyBills.size
        val monthDailyBillItemCount = validMonthDailyBills.sumOf { it.effectiveItemCount() }

        val monthBillingType = effectiveBillingTypeForMonth(customer, billingMonth, effectiveStoredBill)

        if (effectiveStoredBill != null && effectiveStoredBill.locked) {
            val isStoredDaily = monthBillingType == BillingType.DAILY_ITEMIZED
            val dailyTotal = if (effectiveStoredBill.dailyBillsTotalPoisha > 0L) effectiveStoredBill.dailyBillsTotalPoisha else if (isStoredDaily) monthDailyBillsPoisha else 0L
            val adjustedPkg = if (isStoredDaily && effectiveStoredBill.packagePricePoisha == 0L) {
                0L
            } else {
                (effectiveStoredBill.finalBillPoisha - effectiveStoredBill.extraFoodTotalPoisha - dailyTotal -
                    effectiveStoredBill.otherChargesPoisha + effectiveStoredBill.creditsAppliedPoisha).coerceAtLeast(0L)
            }
            val breakdownDays = if (isStoredDaily) calendarDaysInMonth(billingMonth) else MONTHLY_PACKAGE_DIVISOR
            val absenceBreakdown = if (isStoredDaily) null else calculateMonthlyAbsenceBreakdown(
                absenceRequests = activeAbsences,
                billingMonth = billingMonth,
                packagePricePoisha = effectiveStoredBill.packagePricePoisha,
                daysInMonthBase = breakdownDays,
                mealsPerDay = mealsPerDay,
                absenceMode = absenceMode,
                fixedAbsenceDeductionPerDayPoisha = effectiveStoredBill.absenceDeductionPerDayPoisha
            )
            val dailyBreakdown = if (isStoredDaily) null else calculateDailyBillingBreakdown(
                customer = customer,
                billingMonth = billingMonth,
                absenceRequests = activeAbsences,
                storedBill = effectiveStoredBill,
                divisor = breakdownDays,
                referenceTodayDate = referenceTodayDate,
                fixedAbsenceDeductionPerDayPoisha = effectiveStoredBill.absenceDeductionPerDayPoisha
            )
            val netPeriod = effectiveStoredBill.finalBillPoisha - effectiveStoredBill.totalPaidPoisha
            val closing = openingFoodBalancePoisha + netPeriod
            val remDue = closing.coerceAtLeast(0L)
            val advCredit = (-closing).coerceAtLeast(0L)
            return CustomerMonthSummary(
                billingMonth = billingMonth,
                packageId = effectiveStoredBill.packageId,
                packageName = effectiveStoredBill.packageName,
                packagePricePoisha = effectiveStoredBill.packagePricePoisha,
                absenceDeductionPoisha = effectiveStoredBill.absenceDeductionPoisha,
                adjustedPackageBillPoisha = adjustedPkg,
                approvedExtraFoodPoisha = effectiveStoredBill.extraFoodTotalPoisha,
                otherChargesPoisha = effectiveStoredBill.otherChargesPoisha,
                creditsAppliedPoisha = effectiveStoredBill.creditsAppliedPoisha,
                totalBillPoisha = effectiveStoredBill.finalBillPoisha,
                advancePaymentsPoisha = verifiedAdvance,
                pendingAdvancePaymentsPoisha = pendingAdvance,
                totalPaymentsReceivedPoisha = effectiveStoredBill.totalPaidPoisha,
                pendingPaymentsPoisha = pendingTotal,
                remainingDuePoisha = remDue,
                advanceCreditPoisha = advCredit,
                status = effectiveStoredBill.status,
                locked = true,
                totalApprovedAbsenceDays = effectiveStoredBill.totalApprovedAbsenceDays?.toInt() ?: (absenceBreakdown?.totalApprovedAbsenceDays ?: 0),
                eligibleAbsenceDays = effectiveStoredBill.eligibleAbsenceDays?.toInt() ?: (absenceBreakdown?.eligibleAbsenceDays ?: 0),
                nonDeductibleAbsenceDays = effectiveStoredBill.nonDeductibleAbsenceDays?.toInt() ?: (absenceBreakdown?.nonDeductibleAbsenceDays ?: 0),
                serviceDays = effectiveStoredBill.serviceDays?.toInt(),
                daysInMonth = effectiveStoredBill.daysInMonth?.toInt(),
                closureBill = effectiveStoredBill.closureBill,
                dailyBreakdown = dailyBreakdown,
                dailyRatePoisha = dailyBreakdown?.currentDailyRatePoisha ?: 0L,
                eligibleBillingDays = dailyBreakdown?.eligibleDaysCount ?: 0,
                openingFoodBalancePoisha = openingFoodBalancePoisha,
                netPeriodDuePoisha = netPeriod,
                closingBalancePoisha = closing,
                billingType = monthBillingType,
                dailyBillsPoisha = dailyTotal,
                dailyBillCount = monthDailyBillCount,
                dailyBillItemCount = monthDailyBillItemCount,
                fixedAbsenceDeductionPerDayPoisha = effectiveStoredBill.absenceDeductionPerDayPoisha
            )
        }

        if (monthBillingType == BillingType.DAILY_ITEMIZED) {
            val otherCharges = effectiveStoredBill?.otherChargesPoisha ?: 0L
            val creditsApplied = effectiveStoredBill?.creditsAppliedPoisha ?: 0L
            val extraTotal = activeExtraFood
                .filter { it.billingMonth == billingMonth && it.status in BILLED_EXTRA_FOOD_STATUSES }
                .sumOf { it.totalPricePoisha }
            // Preserve pre-switch prorated package charge if Admin switched Monthly -> Daily mid-month
            val preSwitchPackagePoisha = if (
                effectiveStoredBill != null &&
                effectiveStoredBill.packagePricePoisha > 0L &&
                customer.billingTypeEffectiveDate?.take(7) == billingMonth
            ) {
                effectiveStoredBill.packagePricePoisha
            } else {
                0L
            }
            val finalBill = (preSwitchPackagePoisha + monthDailyBillsPoisha + extraTotal + otherCharges - creditsApplied).coerceAtLeast(0L)
            val netPeriod = finalBill - verifiedPaid
            val closing = openingFoodBalancePoisha + netPeriod
            val remDue = closing.coerceAtLeast(0L)
            val advCredit = (-closing).coerceAtLeast(0L)
            val resolvedStatus = when {
                closing <= 0L -> "paid"
                verifiedPaid > 0L || openingFoodBalancePoisha < 0L -> "partial"
                else -> "unpaid"
            }
            return CustomerMonthSummary(
                billingMonth = billingMonth,
                packageId = if (preSwitchPackagePoisha > 0L) effectiveStoredBill?.packageId.orEmpty() else "",
                packageName = if (preSwitchPackagePoisha > 0L) effectiveStoredBill?.packageName.orEmpty() else "",
                packagePricePoisha = preSwitchPackagePoisha,
                absenceDeductionPoisha = 0L,
                adjustedPackageBillPoisha = preSwitchPackagePoisha,
                approvedExtraFoodPoisha = extraTotal,
                otherChargesPoisha = otherCharges,
                creditsAppliedPoisha = creditsApplied,
                totalBillPoisha = finalBill,
                advancePaymentsPoisha = verifiedAdvance,
                pendingAdvancePaymentsPoisha = pendingAdvance,
                totalPaymentsReceivedPoisha = verifiedPaid,
                pendingPaymentsPoisha = pendingTotal,
                remainingDuePoisha = remDue,
                advanceCreditPoisha = advCredit,
                status = resolvedStatus,
                locked = false,
                totalApprovedAbsenceDays = 0,
                eligibleAbsenceDays = 0,
                nonDeductibleAbsenceDays = 0,
                serviceDays = null,
                daysInMonth = null,
                closureBill = effectiveStoredBill?.closureBill == true,
                dailyBreakdown = null,
                dailyRatePoisha = 0L,
                eligibleBillingDays = 0,
                openingFoodBalancePoisha = openingFoodBalancePoisha,
                netPeriodDuePoisha = netPeriod,
                closingBalancePoisha = closing,
                billingType = BillingType.DAILY_ITEMIZED,
                dailyBillsPoisha = monthDailyBillsPoisha,
                dailyBillCount = monthDailyBillCount,
                dailyBillItemCount = monthDailyBillItemCount
            )
        }

        val effectivePkgPrice = effectiveStoredBill?.packagePricePoisha ?: customer.packagePricePoisha
        val isClosure = effectiveStoredBill?.closureBill == true ||
            (customer.status == "closed" && isValidIsoDate(customer.leavingDate) && customer.leavingDate.take(7) == billingMonth)
        val rawWindowStart = if (isClosure) {
            maxOf(monthStartIso(billingMonth), effectiveStartDate(customer))
        } else null
        val windowStart = if (
            rawWindowStart != null &&
            customer.effectiveBillingType() == BillingType.MONTHLY_PACKAGE &&
            !customer.billingTypeEffectiveDate.isNullOrBlank() &&
            isValidIsoDate(customer.billingTypeEffectiveDate)
        ) {
            maxOf(rawWindowStart, customer.billingTypeEffectiveDate)
        } else {
            rawWindowStart
        }
        val windowEnd = if (isClosure && isValidIsoDate(customer.leavingDate)) {
            customer.leavingDate
        } else null
        val breakdownBasePrice = if (isClosure) customer.packagePricePoisha else effectivePkgPrice
        val breakdownDays = MONTHLY_PACKAGE_DIVISOR

        val effectiveFixedAbsenceDeduction = effectiveStoredBill?.absenceDeductionPerDayPoisha
            ?: customer.absenceDeductionPerDayPoisha

        val absenceBreakdown = calculateMonthlyAbsenceBreakdown(
            absenceRequests = activeAbsences,
            billingMonth = billingMonth,
            packagePricePoisha = breakdownBasePrice,
            daysInMonthBase = breakdownDays,
            mealsPerDay = mealsPerDay,
            absenceMode = absenceMode,
            windowStartDate = windowStart,
            windowEndDate = windowEnd,
            fixedAbsenceDeductionPerDayPoisha = effectiveFixedAbsenceDeduction
        )

        val dailyBreakdown = calculateDailyBillingBreakdown(
            customer = customer,
            billingMonth = billingMonth,
            absenceRequests = activeAbsences,
            storedBill = effectiveStoredBill,
            divisor = MONTHLY_PACKAGE_DIVISOR,
            referenceTodayDate = referenceTodayDate,
            fixedAbsenceDeductionPerDayPoisha = effectiveFixedAbsenceDeduction
        )

        val packagePrice = effectivePkgPrice
        val extraTotal = activeExtraFood
            .filter { it.billingMonth == billingMonth && it.status in BILLED_EXTRA_FOOD_STATUSES }
            .sumOf { it.totalPricePoisha }
        val otherCharges = effectiveStoredBill?.otherChargesPoisha ?: 0L
        val creditsApplied = effectiveStoredBill?.creditsAppliedPoisha ?: 0L

        // Daily accumulated package charge applies from mealStartingDate up to today (or month end for past months)
        val adjustedPackageBill = dailyBreakdown.accumulatedPackageBillPoisha
        val accruedWithoutAbsences = calculateCumulativePackagePoisha(
            packagePricePoisha = packagePrice,
            eligibleDays = dailyBreakdown.totalDaysInWindow,
            divisor = dailyBreakdown.divisor
        ).coerceAtMost(packagePrice)
        val absenceDeduction = (accruedWithoutAbsences - adjustedPackageBill).coerceAtLeast(0L)

        // Include any daily bills recorded prior to a Monthly Package switch in this transition month
        val preSwitchDailyBills = if (
            customer.billingTypeEffectiveDate?.take(7) == billingMonth &&
            isValidIsoDate(customer.billingTypeEffectiveDate)
        ) {
            validMonthDailyBills
                .filter { !isValidIsoDate(it.billDate) || it.billDate < customer.billingTypeEffectiveDate }
                .sumOf { it.effectiveGrandTotalPoisha() }
        } else {
            0L
        }

        val calc = computeMonthlyBill(
            packagePricePoisha = adjustedPackageBill,
            absenceDeductionPoisha = 0L, // Approved absence dates already excluded from dailyBreakdown eligible days
            extraFoodTotalPoisha = extraTotal + preSwitchDailyBills,
            otherChargesPoisha = otherCharges,
            creditsAppliedPoisha = creditsApplied,
            totalPaidPoisha = verifiedPaid
        )

        val netPeriod = calc.finalBillPoisha - verifiedPaid
        val closing = openingFoodBalancePoisha + netPeriod
        val remDue = closing.coerceAtLeast(0L)
        val advCredit = (-closing).coerceAtLeast(0L)
        val resolvedStatus = when {
            closing <= 0L -> "paid"
            verifiedPaid > 0L || openingFoodBalancePoisha < 0L -> "partial"
            else -> "unpaid"
        }

        val totalApproved = maxOf(
            dailyBreakdown.totalApprovedAbsenceDaysCount,
            absenceBreakdown.totalApprovedAbsenceDays
        )
        val eligibleAbs = maxOf(
            dailyBreakdown.approvedAbsenceDaysCount,
            absenceBreakdown.eligibleAbsenceDays
        ).coerceAtMost(MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH)
        val nonDeductibleAbs = (totalApproved - eligibleAbs).coerceAtLeast(0)

        return CustomerMonthSummary(
            billingMonth = billingMonth,
            packageId = effectiveStoredBill?.packageId ?: customer.packageId,
            packageName = effectiveStoredBill?.packageName ?: customer.packageName,
            packagePricePoisha = packagePrice,
            absenceDeductionPoisha = absenceDeduction,
            adjustedPackageBillPoisha = adjustedPackageBill,
            approvedExtraFoodPoisha = extraTotal,
            otherChargesPoisha = otherCharges,
            creditsAppliedPoisha = creditsApplied,
            totalBillPoisha = calc.finalBillPoisha,
            advancePaymentsPoisha = verifiedAdvance,
            pendingAdvancePaymentsPoisha = pendingAdvance,
            totalPaymentsReceivedPoisha = verifiedPaid,
            pendingPaymentsPoisha = pendingTotal,
            remainingDuePoisha = remDue,
            advanceCreditPoisha = advCredit,
            status = resolvedStatus,
            locked = false,
            totalApprovedAbsenceDays = totalApproved,
            eligibleAbsenceDays = eligibleAbs,
            nonDeductibleAbsenceDays = nonDeductibleAbs,
            serviceDays = dailyBreakdown.eligibleDaysCount,
            daysInMonth = dailyBreakdown.divisor,
            closureBill = effectiveStoredBill?.closureBill == true,
            dailyBreakdown = dailyBreakdown,
            dailyRatePoisha = dailyBreakdown.currentDailyRatePoisha,
            eligibleBillingDays = dailyBreakdown.eligibleDaysCount,
            openingFoodBalancePoisha = openingFoodBalancePoisha,
            netPeriodDuePoisha = netPeriod,
            closingBalancePoisha = closing,
            billingType = BillingType.MONTHLY_PACKAGE,
            dailyBillsPoisha = preSwitchDailyBills,
            dailyBillCount = if (preSwitchDailyBills > 0L) monthDailyBillCount else 0,
            dailyBillItemCount = if (preSwitchDailyBills > 0L) monthDailyBillItemCount else 0L,
            fixedAbsenceDeductionPerDayPoisha = effectiveFixedAbsenceDeduction
        )
    }

    fun computeCustomerMonthlyStatements(
        customer: CustomerProfile,
        extraFoodEntries: List<ExtraFoodEntry>,
        absenceRequests: List<AbsenceRequest>,
        payments: List<PaymentRecord>,
        billingCycles: List<BillingCycle>,
        daysInMonthBase: Int = 30,
        mealsPerDay: Int = 3,
        absenceMode: String = "full_day",
        referenceTodayDate: String = todayDate(),
        referenceMonth: String = currentBillingMonth(),
        minimumBillingMonth: String = MINIMUM_ACTIVE_BILLING_MONTH,
        maximumBillingMonth: String? = null,
        dailyBills: List<DailyBill> = emptyList()
    ): Map<String, CustomerMonthSummary> {
        val activeCycles = billingCycles.filter { !isPreReactivationBillingCycle(customer, it) }
        val activePayments = payments.filter {
            isFromCurrentMembership(customer, it.createdAt, it.paymentDate, it.billingMonth)
        }
        val activeExtraFood = extraFoodEntries.filter {
            isFromCurrentMembership(customer, it.createdAt, it.entryDate, it.billingMonth)
        }
        val activeAbsences = absenceRequests.filter {
            isFromCurrentMembership(customer, it.createdAt, it.startDate, it.billingMonth)
        }
        val validDailyBills = dailyBills.filter {
            it.status != "deleted" && isFromCurrentMembership(customer, it.createdAt, it.billDate, it.billingMonth)
        }
        val extraMonths = (activePayments.map { it.billingMonth } +
            activeExtraFood.map { it.billingMonth } +
            validDailyBills.map { it.billingMonth } +
            activeCycles.map { it.billingMonth }).filter { isValidBillingMonth(it) }
        val activeMonths = customerActiveMonths(
            customer = customer,
            extraMonths = extraMonths,
            referenceMonth = referenceMonth,
            minimumBillingMonth = minimumBillingMonth,
            maximumBillingMonth = maximumBillingMonth
        ).sorted() // Ascending order: "2026-12", "2027-01", etc.

        val statements = linkedMapOf<String, CustomerMonthSummary>()
        var carriedForwardBalance = 0L

        for (m in activeMonths) {
            val stored = activeBillingCycleForMonth(customer, activeCycles, m)
            val summary = computeCustomerMonthSummary(
                customer = customer,
                billingMonth = m,
                extraFoodEntries = activeExtraFood,
                absenceRequests = activeAbsences,
                payments = activePayments,
                storedBill = stored,
                daysInMonthBase = daysInMonthBase,
                mealsPerDay = mealsPerDay,
                absenceMode = absenceMode,
                referenceTodayDate = referenceTodayDate,
                openingFoodBalancePoisha = carriedForwardBalance,
                dailyBills = validDailyBills
            )
            statements[m] = summary
            carriedForwardBalance = summary.closingBalancePoisha
        }
        return statements
    }

    data class CustomerAllTimeOverview(
        val customerId: String,
        val packageName: String,
        val startMonth: String,
        val endMonth: String,
        val monthsCount: Int,
        val eligibleBillingDays: Int,
        val totalApprovedAbsenceDays: Int,
        val eligibleAbsenceDays: Int,
        val nonDeductibleAbsenceDays: Int,
        val totalPackageAccruedPoisha: Long,
        val totalAbsenceDeductionPoisha: Long,
        val totalExtraFoodPoisha: Long,
        val totalOtherChargesPoisha: Long,
        val totalCreditsAppliedPoisha: Long,
        val totalBillPoisha: Long,
        val totalPaidPoisha: Long,
        val pendingPaymentsPoisha: Long,
        val remainingDuePoisha: Long,
        val advanceCreditPoisha: Long,
        val closingBalancePoisha: Long,
        val billedExtraFoodCount: Int,
        val status: String,
        val totalDailyBillsPoisha: Long = 0L,
        val totalDailyBillEntries: Int = 0,
        val totalDailyBillItemCount: Long = 0L
    )

    fun computeCustomerAllTimeOverview(
        customer: CustomerProfile,
        statements: Map<String, CustomerMonthSummary>,
        extraFoodEntries: List<ExtraFoodEntry>,
        referenceTodayDate: String = todayDate(),
        dailyBills: List<DailyBill> = emptyList()
    ): CustomerAllTimeOverview {
        val safeToday = if (isValidIsoDate(referenceTodayDate)) referenceTodayDate else todayDate()
        val safeRefMonth = safeToday.take(7)
        val sortedStatements = statements.entries.sortedBy { it.key }.map { it.value }
        val startMonth = sortedStatements.firstOrNull()?.billingMonth ?: effectiveStartMonth(customer)
        val endMonth = sortedStatements.lastOrNull()?.billingMonth ?: safeRefMonth
        val totalPkgAccrued = sortedStatements.sumOf { it.adjustedPackageBillPoisha }
        val totalAbsenceDed = sortedStatements.sumOf { it.absenceDeductionPoisha }
        val totalExtra = sortedStatements.sumOf { it.approvedExtraFoodPoisha }
        val totalDailyBills = sortedStatements.sumOf { it.dailyBillsPoisha }
        val totalOther = sortedStatements.sumOf { it.otherChargesPoisha }
        val totalCredits = sortedStatements.sumOf { it.creditsAppliedPoisha }
        val totalBill = sortedStatements.sumOf { it.totalBillPoisha }
        val totalPaid = sortedStatements.sumOf { it.totalPaymentsReceivedPoisha }
        val pendingPaid = sortedStatements.sumOf { it.pendingPaymentsPoisha }
        val closing = sortedStatements.lastOrNull()?.closingBalancePoisha ?: 0L
        val remDue = closing.coerceAtLeast(0L)
        val advCredit = (-closing).coerceAtLeast(0L)
        val status = when {
            closing <= 0L -> "paid"
            totalPaid > 0L -> "partial"
            else -> "unpaid"
        }
        val billedExtraCount = extraFoodEntries.count { e ->
            isFromCurrentMembership(customer, e.createdAt, e.entryDate, e.billingMonth) &&
                e.status in BILLED_EXTRA_FOOD_STATUSES &&
                e.billingMonth in startMonth..endMonth &&
                (!isValidIsoDate(e.entryDate) || e.entryDate <= safeToday)
        }
        val validDailyBills = dailyBills.filter { b ->
            b.status != "deleted" &&
                isFromCurrentMembership(customer, b.createdAt, b.billDate, b.billingMonth) &&
                b.billingMonth in startMonth..endMonth &&
                (!isValidIsoDate(b.billDate) || b.billDate <= safeToday)
        }
        return CustomerAllTimeOverview(
            customerId = customer.id,
            packageName = customer.packageName,
            startMonth = startMonth,
            endMonth = endMonth,
            monthsCount = sortedStatements.size,
            eligibleBillingDays = sortedStatements.sumOf { it.eligibleBillingDays },
            totalApprovedAbsenceDays = sortedStatements.sumOf { it.totalApprovedAbsenceDays },
            eligibleAbsenceDays = sortedStatements.sumOf { it.eligibleAbsenceDays },
            nonDeductibleAbsenceDays = sortedStatements.sumOf { it.nonDeductibleAbsenceDays },
            totalPackageAccruedPoisha = totalPkgAccrued,
            totalAbsenceDeductionPoisha = totalAbsenceDed,
            totalExtraFoodPoisha = totalExtra,
            totalOtherChargesPoisha = totalOther,
            totalCreditsAppliedPoisha = totalCredits,
            totalBillPoisha = totalBill,
            totalPaidPoisha = totalPaid,
            pendingPaymentsPoisha = pendingPaid,
            remainingDuePoisha = remDue,
            advanceCreditPoisha = advCredit,
            closingBalancePoisha = closing,
            billedExtraFoodCount = billedExtraCount,
            status = status,
            totalDailyBillsPoisha = totalDailyBills,
            totalDailyBillEntries = validDailyBills.size,
            totalDailyBillItemCount = validDailyBills.sumOf { it.effectiveItemCount() }
        )
    }

    data class CustomerAllTimeTotal(
        val customer: CustomerProfile,
        val totalPackageRevenuePoisha: Long,
        val totalExtraFoodPoisha: Long,
        val totalBillPoisha: Long,
        val totalFoodPaidPoisha: Long,
        val remainingDuePoisha: Long,
        val advanceCreditPoisha: Long,
        val totalDailyBillsPoisha: Long = 0L,
        val totalDailyBillEntries: Int = 0
    )

    data class AdminAllTimeSummary(
        val accountingStartMonth: String,
        val referenceTodayDate: String,
        val referenceMonth: String,
        val elapsedMonthsCount: Int,
        val activeCustomersCount: Int,
        val totalCustomersCount: Int,
        val totalPackageRevenuePoisha: Long,
        val totalExtraFoodSalesPoisha: Long,
        val totalFoodPaymentsPoisha: Long,
        val totalOutstandingDuesPoisha: Long,
        val totalAdvanceCreditsPoisha: Long,
        val pendingPaymentsCount: Int,
        val customerTotals: List<CustomerAllTimeTotal>,
        val chartCustomerTotals: List<CustomerAllTimeTotal>,
        val recentPayments: List<PaymentRecord>,
        val totalDailyBillsPoisha: Long = 0L
    )

    fun computeAdminAllTimeSummary(
        customers: List<CustomerProfile>,
        packages: List<com.example.data.model.MealPackage> = emptyList(),
        extraFoodEntries: List<ExtraFoodEntry> = emptyList(),
        absenceRequests: List<AbsenceRequest> = emptyList(),
        payments: List<PaymentRecord> = emptyList(),
        billingCycles: List<BillingCycle> = emptyList(),
        accountingStartMonth: String,
        daysInMonthBase: Int = 30,
        absenceMode: String = "full_day",
        referenceTodayDate: String = todayDate(),
        referenceMonth: String = referenceTodayDate.take(7),
        dailyBills: List<DailyBill> = emptyList()
    ): AdminAllTimeSummary {
        val safeToday = if (isValidIsoDate(referenceTodayDate)) referenceTodayDate else todayDate()
        val safeRefMonth = if (isValidBillingMonth(referenceMonth)) referenceMonth else safeToday.take(7)
        val safeStartMonth = if (isValidBillingMonth(accountingStartMonth) && accountingStartMonth <= safeRefMonth) {
            accountingStartMonth
        } else {
            safeRefMonth
        }
        val startDateIso = monthStartIso(safeStartMonth)
        val elapsedMonths = elapsedDashboardMonths(safeStartMonth, safeRefMonth)

        fun isExtraInWindow(e: ExtraFoodEntry): Boolean {
            if (isValidIsoDate(e.entryDate) && e.entryDate > safeToday) return false
            val m = e.billingMonth
            return if (isValidBillingMonth(m)) {
                m in safeStartMonth..safeRefMonth
            } else {
                isValidIsoDate(e.entryDate) && e.entryDate in startDateIso..safeToday
            }
        }

        fun isDailyBillInWindow(b: DailyBill): Boolean {
            if (b.status == "deleted") return false
            if (isValidIsoDate(b.billDate) && b.billDate > safeToday) return false
            val m = b.billingMonth
            return if (isValidBillingMonth(m)) {
                m in safeStartMonth..safeRefMonth
            } else {
                isValidIsoDate(b.billDate) && b.billDate in startDateIso..safeToday
            }
        }

        fun isPaymentInWindow(p: PaymentRecord): Boolean {
            if (isValidIsoDate(p.paymentDate) && p.paymentDate > safeToday) return false
            val m = p.billingMonth
            return if (isValidBillingMonth(m)) {
                m in safeStartMonth..safeRefMonth
            } else {
                isValidIsoDate(p.paymentDate) && p.paymentDate in startDateIso..safeToday
            }
        }

        val inWindowExtras = extraFoodEntries.filter(::isExtraInWindow)
        val inWindowDailyBills = dailyBills.filter(::isDailyBillInWindow)
        val inWindowPayments = payments.filter(::isPaymentInWindow)
        val inWindowCycles = billingCycles.filter {
            isValidBillingMonth(it.billingMonth) && it.billingMonth in safeStartMonth..safeRefMonth
        }
        val inWindowAbsences = absenceRequests.filter { req ->
            val m = req.billingMonth
            if (isValidBillingMonth(m)) {
                m <= safeRefMonth
            } else {
                !isValidIsoDate(req.startDate) || req.startDate <= safeToday
            }
        }

        val extrasByCustomer = inWindowExtras.groupBy { it.customerId }
        val dailyBillsByCustomer = inWindowDailyBills.groupBy { it.effectiveCustomerId() }
        val paymentsByCustomer = inWindowPayments.groupBy { it.customerId }
        val cyclesByCustomer = inWindowCycles.groupBy { it.customerId }
        val absencesByCustomer = inWindowAbsences.groupBy { it.customerId }

        val customerTotals = customers.map { cust ->
            val custDailyBills = dailyBillsByCustomer[cust.id].orEmpty()
                .ifEmpty { dailyBillsByCustomer[cust.userId].orEmpty() }
            val statements = computeCustomerMonthlyStatements(
                customer = cust,
                extraFoodEntries = extrasByCustomer[cust.id].orEmpty(),
                absenceRequests = absencesByCustomer[cust.id].orEmpty(),
                payments = paymentsByCustomer[cust.id].orEmpty(),
                billingCycles = cyclesByCustomer[cust.id].orEmpty(),
                daysInMonthBase = daysInMonthBase,
                mealsPerDay = cust.effectiveMealsPerDay(packages),
                absenceMode = absenceMode,
                referenceTodayDate = safeToday,
                referenceMonth = safeRefMonth,
                minimumBillingMonth = safeStartMonth,
                maximumBillingMonth = safeRefMonth,
                dailyBills = custDailyBills
            )
            val totalPkgRev = statements.values.sumOf { it.adjustedPackageBillPoisha }
            val totalExtra = statements.values.sumOf { it.approvedExtraFoodPoisha }
            val totalDaily = statements.values.sumOf { it.dailyBillsPoisha }
            val totalBill = statements.values.sumOf { it.totalBillPoisha }
            val totalPaid = statements.values.sumOf { it.totalPaymentsReceivedPoisha }
            val closingBalance = statements.values.lastOrNull()?.closingBalancePoisha ?: 0L
            CustomerAllTimeTotal(
                customer = cust,
                totalPackageRevenuePoisha = totalPkgRev,
                totalExtraFoodPoisha = totalExtra,
                totalBillPoisha = totalBill,
                totalFoodPaidPoisha = totalPaid,
                remainingDuePoisha = closingBalance.coerceAtLeast(0L),
                advanceCreditPoisha = (-closingBalance).coerceAtLeast(0L),
                totalDailyBillsPoisha = totalDaily,
                totalDailyBillEntries = custDailyBills.size
            )
        }

        val totalPkgRevenue = customerTotals.sumOf { it.totalPackageRevenuePoisha }
        val totalExtraSales = inWindowExtras
            .filter { it.status in BILLED_EXTRA_FOOD_STATUSES }
            .sumOf { it.totalPricePoisha }
        val totalDailySales = customerTotals.sumOf { it.totalDailyBillsPoisha }
        val totalFoodPaid = inWindowPayments
            .filter { it.status == "verified" && isFoodBillPayment(it) }
            .sumOf { it.amountPoisha }
        val totalDues = customerTotals.sumOf { it.remainingDuePoisha }
        val totalAdvanceCredits = customerTotals.sumOf { it.advanceCreditPoisha }
        val pendingCount = inWindowPayments.count { it.status == "pending" }
        val activeCount = customers.count {
            it.normalizedStatus() == "active" && effectiveStartMonth(it) <= safeRefMonth
        }
        val chartTotals = customerTotals
            .filter {
                it.totalBillPoisha > 0L ||
                    it.totalFoodPaidPoisha > 0L ||
                    (it.customer.normalizedStatus() == "active" &&
                        (it.customer.packagePricePoisha > 0L || it.customer.isDailyItemized()))
            }
            .sortedWith(
                compareByDescending<CustomerAllTimeTotal> { it.totalBillPoisha }
                    .thenByDescending { it.totalFoodPaidPoisha }
            )
            .take(5)
        val recentPayments = inWindowPayments.sortedByDescending { it.paymentDate }

        return AdminAllTimeSummary(
            accountingStartMonth = safeStartMonth,
            referenceTodayDate = safeToday,
            referenceMonth = safeRefMonth,
            elapsedMonthsCount = elapsedMonths.size,
            activeCustomersCount = activeCount,
            totalCustomersCount = customers.size,
            totalPackageRevenuePoisha = totalPkgRevenue,
            totalExtraFoodSalesPoisha = totalExtraSales,
            totalFoodPaymentsPoisha = totalFoodPaid,
            totalOutstandingDuesPoisha = totalDues,
            totalAdvanceCreditsPoisha = totalAdvanceCredits,
            pendingPaymentsCount = pendingCount,
            customerTotals = customerTotals,
            chartCustomerTotals = chartTotals,
            recentPayments = recentPayments,
            totalDailyBillsPoisha = totalDailySales
        )
    }

    fun isMeaningfulBillingCycle(cycle: BillingCycle): Boolean {
        return cycle.packagePricePoisha > 0L ||
            cycle.absenceDeductionPoisha > 0L ||
            cycle.extraFoodTotalPoisha > 0L ||
            cycle.dailyBillsTotalPoisha > 0L ||
            cycle.otherChargesPoisha > 0L ||
            cycle.creditsAppliedPoisha > 0L ||
            cycle.finalBillPoisha > 0L ||
            cycle.totalPaidPoisha > 0L ||
            cycle.remainingDuePoisha > 0L ||
            cycle.advanceCreditPoisha > 0L ||
            (cycle.serviceDays ?: 0L) > 0L ||
            cycle.closureBill
    }

    /**
     * Authoritative food-accounting eligibility check for a customer within a single calendar [billingMonth].
     * Strictly excludes security deposits, profile creation alone, registration date alone, and future dates/months.
     */
    fun hasCustomerFoodAccountingInMonth(
        customer: CustomerProfile,
        billingMonth: String,
        extraFoodEntries: List<ExtraFoodEntry> = emptyList(),
        absenceRequests: List<AbsenceRequest> = emptyList(),
        payments: List<PaymentRecord> = emptyList(),
        billingCycles: List<BillingCycle> = emptyList(),
        refunds: List<RefundRecord> = emptyList(),
        accountingStartMonth: String = MINIMUM_ACTIVE_BILLING_MONTH,
        referenceTodayDate: String = todayDate(),
        dailyBills: List<DailyBill> = emptyList()
    ): Boolean {
        val safeToday = if (isValidIsoDate(referenceTodayDate)) referenceTodayDate else todayDate()
        val safeRefMonth = safeToday.take(7)
        if (!isValidBillingMonth(billingMonth)) return false
        val safeStartMonth = if (isValidBillingMonth(accountingStartMonth) && accountingStartMonth <= safeRefMonth) {
            accountingStartMonth
        } else {
            safeRefMonth
        }
        if (billingMonth < safeStartMonth || billingMonth > safeRefMonth) return false

        if (billingCycles.any {
                it.billingMonth == billingMonth &&
                    !isPreReactivationBillingCycle(customer, it) &&
                    isMeaningfulBillingCycle(it)
            }
        ) {
            return true
        }
        if (dailyBills.any { b ->
                b.status != "deleted" &&
                    b.billingMonth == billingMonth &&
                    isFromCurrentMembership(customer, b.createdAt, b.billDate, b.billingMonth) &&
                    (!isValidIsoDate(b.billDate) || b.billDate <= safeToday)
            }
        ) {
            return true
        }
        if (extraFoodEntries.any { e ->
                e.status in BILLED_EXTRA_FOOD_STATUSES &&
                    e.billingMonth == billingMonth &&
                    isFromCurrentMembership(customer, e.createdAt, e.entryDate, e.billingMonth) &&
                    (!isValidIsoDate(e.entryDate) || e.entryDate <= safeToday)
            }
        ) {
            return true
        }
        if (payments.any { p ->
                isFoodBillPayment(p) &&
                    p.status in setOf("verified", "pending") &&
                    p.billingMonth == billingMonth &&
                    isFromCurrentMembership(customer, p.createdAt, p.paymentDate, p.billingMonth) &&
                    (!isValidIsoDate(p.paymentDate) || p.paymentDate <= safeToday)
            }
        ) {
            return true
        }
        val maxAllowedDate = minOf(monthEndIso(billingMonth), safeToday)
        if (absenceRequests.any { req ->
                req.status == "approved" &&
                    isFromCurrentMembership(customer, req.createdAt, req.startDate, req.billingMonth) &&
                    (
                        (isValidIsoDate(req.startDate) && isValidIsoDate(req.endDate) &&
                            enumerateDatesInMonth(
                                startDate = req.startDate,
                                endDate = req.endDate,
                                billingMonth = billingMonth,
                                maxDate = maxAllowedDate
                            ).isNotEmpty()) ||
                            (req.billingMonth == billingMonth && req.daysCount > 0L && (!isValidIsoDate(req.startDate) || req.startDate <= safeToday))
                        )
            }
        ) {
            return true
        }
        if (refunds.any { r ->
                r.refundType != "security_deposit" &&
                    isFromCurrentMembership(customer, r.createdAt, r.refundDate, r.billingMonth) &&
                    (!isValidIsoDate(r.refundDate) || r.refundDate <= safeToday) &&
                    (r.billingMonth == billingMonth ||
                        (r.billingMonth.isNullOrBlank() && isValidIsoDate(r.refundDate) && r.refundDate.take(7) == billingMonth))
            }
        ) {
            return true
        }
        if ((customer.packagePricePoisha > 0L || customer.isDailyItemized()) &&
            customer.normalizedStatus() !in setOf("pending", "rejected")
        ) {
            val mealStart = effectiveStartDate(customer)
            val monthStart = monthStartIso(billingMonth)
            val monthEnd = monthEndIso(billingMonth)
            if (mealStart <= monthEnd) {
                val windowStart = maxOf(monthStart, mealStart)
                var windowEnd = if (billingMonth < safeRefMonth) monthEnd else minOf(monthEnd, safeToday)
                if (customer.normalizedStatus() == "closed" && isValidIsoDate(customer.leavingDate)) {
                    windowEnd = minOf(windowEnd, customer.leavingDate)
                }
                if (windowStart <= windowEnd) return true
            }
        }
        return false
    }

    /**
     * Authoritative food-accounting eligibility check for a customer across the entire global accounting period
     * `[accountingStartMonth .. referenceTodayDate]`.
     * Strictly excludes security deposits, profile creation alone, registration date alone, and future records.
     */
    fun hasCustomerFoodAccountingInAllTime(
        customer: CustomerProfile,
        extraFoodEntries: List<ExtraFoodEntry> = emptyList(),
        absenceRequests: List<AbsenceRequest> = emptyList(),
        payments: List<PaymentRecord> = emptyList(),
        billingCycles: List<BillingCycle> = emptyList(),
        refunds: List<RefundRecord> = emptyList(),
        accountingStartMonth: String = MINIMUM_ACTIVE_BILLING_MONTH,
        referenceTodayDate: String = todayDate(),
        dailyBills: List<DailyBill> = emptyList()
    ): Boolean {
        val safeToday = if (isValidIsoDate(referenceTodayDate)) referenceTodayDate else todayDate()
        val safeRefMonth = safeToday.take(7)
        val safeStartMonth = if (isValidBillingMonth(accountingStartMonth) && accountingStartMonth <= safeRefMonth) {
            accountingStartMonth
        } else {
            safeRefMonth
        }
        val startIso = monthStartIso(safeStartMonth)

        if (billingCycles.any {
                it.billingMonth in safeStartMonth..safeRefMonth &&
                    !isPreReactivationBillingCycle(customer, it) &&
                    isMeaningfulBillingCycle(it)
            }
        ) {
            return true
        }
        if (dailyBills.any { b ->
                b.status != "deleted" &&
                    isFromCurrentMembership(customer, b.createdAt, b.billDate, b.billingMonth) &&
                    (!isValidIsoDate(b.billDate) || b.billDate <= safeToday) &&
                    (if (isValidBillingMonth(b.billingMonth)) {
                        b.billingMonth in safeStartMonth..safeRefMonth
                    } else {
                        isValidIsoDate(b.billDate) && b.billDate in startIso..safeToday
                    })
            }
        ) {
            return true
        }
        if (extraFoodEntries.any { e ->
                e.status in BILLED_EXTRA_FOOD_STATUSES &&
                    isFromCurrentMembership(customer, e.createdAt, e.entryDate, e.billingMonth) &&
                    (!isValidIsoDate(e.entryDate) || e.entryDate <= safeToday) &&
                    (if (isValidBillingMonth(e.billingMonth)) {
                        e.billingMonth in safeStartMonth..safeRefMonth
                    } else {
                        isValidIsoDate(e.entryDate) && e.entryDate in startIso..safeToday
                    })
            }
        ) {
            return true
        }
        if (payments.any { p ->
                isFoodBillPayment(p) &&
                    p.status in setOf("verified", "pending") &&
                    isFromCurrentMembership(customer, p.createdAt, p.paymentDate, p.billingMonth) &&
                    (!isValidIsoDate(p.paymentDate) || p.paymentDate <= safeToday) &&
                    (if (isValidBillingMonth(p.billingMonth)) {
                        p.billingMonth in safeStartMonth..safeRefMonth
                    } else {
                        isValidIsoDate(p.paymentDate) && p.paymentDate in startIso..safeToday
                    })
            }
        ) {
            return true
        }
        if (absenceRequests.any { req ->
                req.status == "approved" &&
                    isFromCurrentMembership(customer, req.createdAt, req.startDate, req.billingMonth) &&
                    (
                        (isValidIsoDate(req.startDate) && isValidIsoDate(req.endDate) &&
                            req.endDate >= startIso && req.startDate <= safeToday && req.endDate >= req.startDate) ||
                            (isValidBillingMonth(req.billingMonth) && req.billingMonth in safeStartMonth..safeRefMonth &&
                                req.daysCount > 0L && (!isValidIsoDate(req.startDate) || req.startDate <= safeToday))
                        )
            }
        ) {
            return true
        }
        if (refunds.any { r ->
                r.refundType != "security_deposit" &&
                    isFromCurrentMembership(customer, r.createdAt, r.refundDate, r.billingMonth) &&
                    (!isValidIsoDate(r.refundDate) || r.refundDate <= safeToday) &&
                    (if (!r.billingMonth.isNullOrBlank() && isValidBillingMonth(r.billingMonth)) {
                        r.billingMonth in safeStartMonth..safeRefMonth
                    } else {
                        isValidIsoDate(r.refundDate) && r.refundDate in startIso..safeToday
                    })
            }
        ) {
            return true
        }
        if ((customer.packagePricePoisha > 0L || customer.isDailyItemized()) &&
            customer.normalizedStatus() !in setOf("pending", "rejected")
        ) {
            val mealStart = effectiveStartDate(customer)
            val windowStart = maxOf(startIso, mealStart)
            var windowEnd = safeToday
            if (customer.normalizedStatus() == "closed" && isValidIsoDate(customer.leavingDate)) {
                windowEnd = minOf(windowEnd, customer.leavingDate)
            }
            if (windowStart <= windowEnd) return true
        }
        return false
    }

    data class ClosureBillingPreview(
        val billingMonth: String,
        val leavingDate: String,
        val serviceStartDate: String,
        val daysInMonth: Int,
        val serviceDays: Int,
        val fullMonthPackagePoisha: Long,
        val proratedPackagePoisha: Long,
        val totalApprovedAbsenceDays: Int,
        val eligibleAbsenceDays: Int,
        val nonDeductibleAbsenceDays: Int,
        val absenceDeductionPoisha: Long,
        val adjustedPackagePoisha: Long,
        val approvedExtraFoodPoisha: Long,
        val otherChargesPoisha: Long,
        val creditsAppliedPoisha: Long,
        val finalBillPoisha: Long,
        val verifiedPaidPoisha: Long,
        val remainingDuePoisha: Long,
        val advanceCreditPoisha: Long,
        val status: String,
        val originalSecurityDepositPoisha: Long,
        val refundedSecurityDepositPoisha: Long,
        val remainingSecurityDepositPoisha: Long,
        val dailyBillsPoisha: Long = 0L,
        val billingType: BillingType = BillingType.MONTHLY_PACKAGE
    )

    fun computeClosurePreview(
        customer: CustomerProfile,
        leavingDate: String,
        extraFoodEntries: List<ExtraFoodEntry>,
        absenceRequests: List<AbsenceRequest>,
        payments: List<PaymentRecord>,
        securityDeposit: SecurityDeposit?,
        storedBill: BillingCycle? = null,
        mealsPerDay: Int = 3,
        absenceMode: String = "full_day",
        dailyBills: List<DailyBill> = emptyList()
    ): ClosureBillingPreview {
        val safeLeaving = if (isValidIsoDate(leavingDate)) leavingDate else todayDate()
        val billingMonth = safeLeaving.take(7)
        val isDailyMode = customer.isDailyItemized()
        val calendarDays = calendarDaysInMonth(billingMonth)
        val daysInMonth = if (isDailyMode) calendarDays else MONTHLY_PACKAGE_DIVISOR
        val startDate = effectiveStartDate(customer)
        val serviceStart = maxOf(monthStartIso(billingMonth), startDate)
        val serviceDays = if (safeLeaving < serviceStart) {
            0
        } else {
            calculateInclusiveDaysBetween(serviceStart, safeLeaving).coerceIn(0, calendarDays)
        }
        val activeExtraEntries = extraFoodEntries.filter {
            isFromCurrentMembership(customer, it.createdAt, it.entryDate, it.billingMonth)
        }
        val activeAbsences = absenceRequests.filter {
            isFromCurrentMembership(customer, it.createdAt, it.startDate, it.billingMonth)
        }
        val activePayments = payments.filter {
            isFromCurrentMembership(customer, it.createdAt, it.paymentDate, it.billingMonth)
        }
        val activeDailyBills = dailyBills.filter {
            isFromCurrentMembership(customer, it.createdAt, it.billDate, it.billingMonth)
        }

        val monthDailyBillsPoisha = activeDailyBills
            .filter {
                it.status != "deleted" &&
                    it.billingMonth == billingMonth &&
                    (!isValidIsoDate(it.billDate) || it.billDate <= safeLeaving)
            }
            .sumOf { it.effectiveGrandTotalPoisha() }

        val proratedPackage = if (isDailyMode) {
            0L
        } else {
            calculateProratedPackagePoisha(
                packagePricePoisha = customer.packagePricePoisha,
                serviceDays = serviceDays,
                daysInMonth = MONTHLY_PACKAGE_DIVISOR
            ).coerceAtMost(customer.packagePricePoisha)
        }
        val absenceBreakdown = if (isDailyMode) {
            null
        } else {
            calculateMonthlyAbsenceBreakdown(
                absenceRequests = activeAbsences,
                billingMonth = billingMonth,
                packagePricePoisha = customer.packagePricePoisha,
                daysInMonthBase = MONTHLY_PACKAGE_DIVISOR,
                mealsPerDay = mealsPerDay,
                absenceMode = absenceMode,
                windowStartDate = serviceStart,
                windowEndDate = safeLeaving,
                fixedAbsenceDeductionPerDayPoisha = storedBill?.absenceDeductionPerDayPoisha ?: customer.absenceDeductionPerDayPoisha
            )
        }
        val cappedDeduction = (absenceBreakdown?.deductionPoisha ?: 0L).coerceAtMost(proratedPackage)
        val approvedExtra = activeExtraEntries
            .filter {
                it.billingMonth == billingMonth &&
                    it.status in BILLED_EXTRA_FOOD_STATUSES &&
                    (!isValidIsoDate(it.entryDate) || it.entryDate <= safeLeaving)
            }
            .sumOf { it.totalPricePoisha }
        val otherCharges = storedBill?.otherChargesPoisha ?: 0L
        val creditsApplied = storedBill?.creditsAppliedPoisha ?: 0L
        val verifiedPaid = activePayments
            .filter { it.billingMonth == billingMonth && it.status == "verified" && isFoodBillPayment(it) }
            .sumOf { it.amountPoisha }

        val calc = computeMonthlyBill(
            packagePricePoisha = proratedPackage,
            absenceDeductionPoisha = cappedDeduction,
            extraFoodTotalPoisha = approvedExtra + monthDailyBillsPoisha,
            otherChargesPoisha = otherCharges,
            creditsAppliedPoisha = creditsApplied,
            totalPaidPoisha = verifiedPaid
        )

        val origDeposit = securityDeposit?.originalAmountPoisha ?: customer.effectiveSecurityDepositPoisha()
        val refundedDeposit = securityDeposit?.refundedAmountPoisha ?: customer.securityDepositRefundedPoisha
        val remainingDeposit = (origDeposit - refundedDeposit).coerceAtLeast(0L)

        return ClosureBillingPreview(
            billingMonth = billingMonth,
            leavingDate = safeLeaving,
            serviceStartDate = serviceStart,
            daysInMonth = daysInMonth,
            serviceDays = serviceDays,
            fullMonthPackagePoisha = if (isDailyMode) 0L else customer.packagePricePoisha,
            proratedPackagePoisha = proratedPackage,
            totalApprovedAbsenceDays = absenceBreakdown?.totalApprovedAbsenceDays ?: 0,
            eligibleAbsenceDays = absenceBreakdown?.eligibleAbsenceDays ?: 0,
            nonDeductibleAbsenceDays = absenceBreakdown?.nonDeductibleAbsenceDays ?: 0,
            absenceDeductionPoisha = cappedDeduction,
            adjustedPackagePoisha = (proratedPackage - cappedDeduction).coerceAtLeast(0L),
            approvedExtraFoodPoisha = approvedExtra,
            otherChargesPoisha = otherCharges,
            creditsAppliedPoisha = creditsApplied,
            finalBillPoisha = calc.finalBillPoisha,
            verifiedPaidPoisha = verifiedPaid,
            remainingDuePoisha = calc.remainingDuePoisha,
            advanceCreditPoisha = calc.advanceCreditPoisha,
            status = calc.status,
            originalSecurityDepositPoisha = origDeposit,
            refundedSecurityDepositPoisha = refundedDeposit,
            remainingSecurityDepositPoisha = remainingDeposit,
            dailyBillsPoisha = monthDailyBillsPoisha,
            billingType = if (isDailyMode) BillingType.DAILY_ITEMIZED else BillingType.MONTHLY_PACKAGE
        )
    }

    data class DailyBillingLedger(
        val customerId: String,
        val packageId: String,
        val packageName: String,
        val mealsPerDay: Int,
        val monthlyPackagePricePoisha: Long,
        val divisor: Int,
        val dailyRatePoisha: Long,
        val effectiveStartDate: String,
        val effectiveEndDate: String,
        val eligibleDaysCount: Int,
        val approvedAbsenceDaysCount: Int,
        val totalWindowDaysCount: Int,
        val accruedPackageBillPoisha: Long,
        val approvedExtraFoodPoisha: Long,
        val totalFoodBillPoisha: Long,
        val verifiedFoodPaidPoisha: Long,
        val pendingFoodPaidPoisha: Long,
        val remainingDuePoisha: Long,
        val advanceCreditPoisha: Long,
        val status: String,
        val breakdown: DailyBillingBreakdown
    )

    fun computeDailyBillingLedger(
        customer: CustomerProfile,
        extraFoodEntries: List<ExtraFoodEntry>,
        absenceRequests: List<AbsenceRequest>,
        payments: List<PaymentRecord>,
        mealsPerDay: Int = 3,
        daysInMonthBase: Int = 30,
        effectiveRolloutDate: String = DAILY_BILLING_EFFECTIVE_DATE,
        referenceTodayDate: String = todayDate()
    ): DailyBillingLedger {
        val safeDivisor = daysInMonthBase.coerceIn(28, 31)
        val pkgPrice = customer.packagePricePoisha.coerceAtLeast(0L)
        val dailyRate = if (pkgPrice > 0L) {
            BigDecimal.valueOf(pkgPrice)
                .divide(BigDecimal.valueOf(safeDivisor.toLong()), 0, RoundingMode.HALF_UP)
                .toLong()
        } else 0L

        val customerStart = effectiveStartDate(customer)
        val windowStart = maxOf(customerStart, effectiveRolloutDate)
        val windowEnd = if (customer.status == "closed" && isValidIsoDate(customer.leavingDate)) {
            minOf(referenceTodayDate, customer.leavingDate)
        } else {
            referenceTodayDate
        }

        val activeAbsences = absenceRequests.filter {
            isFromCurrentMembership(customer, it.createdAt, it.startDate, it.billingMonth)
        }
        val activeExtras = extraFoodEntries.filter {
            isFromCurrentMembership(customer, it.createdAt, it.entryDate, it.billingMonth)
        }
        val activePayments = payments.filter {
            isFromCurrentMembership(customer, it.createdAt, it.paymentDate, it.billingMonth)
        }

        val approvedDates = linkedMapOf<String, String>()
        activeAbsences
            .filter { it.status == "approved" && isValidIsoDate(it.startDate) && isValidIsoDate(it.endDate) }
            .forEach { req ->
                val rangeStart = maxOf(req.startDate, windowStart)
                val rangeEnd = minOf(req.endDate, windowEnd)
                if (rangeEnd >= rangeStart) {
                    val cnt = calculateInclusiveDaysBetween(rangeStart, rangeEnd)
                    for (offset in 0 until cnt) {
                        val iso = addDaysToIsoDate(rangeStart, offset) ?: continue
                        approvedDates[iso] = req.reason.takeIf { !it.isNullOrBlank() } ?: "Approved Absence"
                    }
                }
            }

        val isBillableMember = customer.status in setOf("active", "inactive", "closed") && pkgPrice > 0L
        val totalDaysInWindow = if (isBillableMember && windowEnd >= windowStart) {
            calculateInclusiveDaysBetween(windowStart, windowEnd)
        } else 0

        val daysList = mutableListOf<DailyBillingDay>()
        var eligibleCount = 0
        var absenceCount = 0
        var prevCumulative = 0L

        for (offset in 0 until totalDaysInWindow) {
            val dateIso = addDaysToIsoDate(windowStart, offset) ?: continue
            val isAbsence = approvedDates.containsKey(dateIso)
            val isBillable = !isAbsence
            val dailyCharge: Long
            val cumulative: Long
            if (isBillable) {
                eligibleCount++
                cumulative = calculateCumulativePackagePoisha(pkgPrice, eligibleCount, safeDivisor)
                dailyCharge = (cumulative - prevCumulative).coerceAtLeast(0L)
                prevCumulative = cumulative
            } else {
                absenceCount++
                dailyCharge = 0L
                cumulative = prevCumulative
            }
            daysList.add(
                DailyBillingDay(
                    dateIso = dateIso,
                    displayDate = formatDisplayDate(dateIso),
                    dayNumber = offset + 1,
                    isBillable = isBillable,
                    isAbsence = isAbsence,
                    absenceReason = approvedDates[dateIso],
                    dailyChargePoisha = dailyCharge,
                    cumulativePackagePoisha = cumulative
                )
            )
        }

        val accruedPackage = calculateCumulativePackagePoisha(pkgPrice, eligibleCount, safeDivisor)
        val extraFoodTotal = activeExtras
            .filter {
                it.status in BILLED_EXTRA_FOOD_STATUSES &&
                    isValidIsoDate(it.entryDate) &&
                    it.entryDate >= windowStart &&
                    it.entryDate <= windowEnd
            }
            .sumOf { it.totalPricePoisha }

        val foodPayments = activePayments.filter {
            isFoodBillPayment(it) &&
                (!isValidIsoDate(it.paymentDate) || it.paymentDate >= effectiveRolloutDate)
        }
        val verifiedPaid = foodPayments
            .filter { it.status == "verified" }
            .sumOf { it.amountPoisha }
        val pendingPaid = foodPayments
            .filter { it.status == "pending" }
            .sumOf { it.amountPoisha }

        val totalFoodBill = accruedPackage + extraFoodTotal
        val remainingDue = (totalFoodBill - verifiedPaid).coerceAtLeast(0L)
        val advanceCredit = (verifiedPaid - totalFoodBill).coerceAtLeast(0L)
        val status = when {
            totalFoodBill == 0L || remainingDue == 0L -> "paid"
            verifiedPaid > 0L -> "partial"
            else -> "unpaid"
        }

        val breakdown = DailyBillingBreakdown(
            billingMonth = windowEnd.take(7),
            packagePricePoisha = pkgPrice,
            divisor = safeDivisor,
            mealStartingDate = formatDisplayDate(windowStart),
            mealStartingDateIso = windowStart,
            eligibleDaysCount = eligibleCount,
            approvedAbsenceDaysCount = absenceCount,
            totalDaysInWindow = daysList.size,
            accumulatedPackageBillPoisha = accruedPackage,
            currentDailyRatePoisha = dailyRate,
            days = daysList
        )

        return DailyBillingLedger(
            customerId = customer.id,
            packageId = customer.packageId,
            packageName = customer.packageName,
            mealsPerDay = mealsPerDay.coerceIn(1, 5),
            monthlyPackagePricePoisha = pkgPrice,
            divisor = safeDivisor,
            dailyRatePoisha = dailyRate,
            effectiveStartDate = windowStart,
            effectiveEndDate = windowEnd,
            eligibleDaysCount = eligibleCount,
            approvedAbsenceDaysCount = absenceCount,
            totalWindowDaysCount = daysList.size,
            accruedPackageBillPoisha = accruedPackage,
            approvedExtraFoodPoisha = extraFoodTotal,
            totalFoodBillPoisha = totalFoodBill,
            verifiedFoodPaidPoisha = verifiedPaid,
            pendingFoodPaidPoisha = pendingPaid,
            remainingDuePoisha = remainingDue,
            advanceCreditPoisha = advanceCredit,
            status = status,
            breakdown = breakdown
        )
    }
}
