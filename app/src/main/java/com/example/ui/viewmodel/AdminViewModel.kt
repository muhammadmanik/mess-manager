package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AbsenceRequest
import com.example.data.model.AdminRecord
import com.example.data.model.AdminRegistrationPinConfig
import com.example.data.model.AdminRegistrationRequest
import com.example.data.model.AppNotification
import com.example.data.model.AuditLog
import com.example.data.model.BillingCycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.CustomerStatus
import com.example.data.model.DailyBill
import com.example.data.model.DailyMenuItem
import com.example.data.model.DashboardPeriod
import com.example.data.model.ExtraFoodDraftItem
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.ExtraFoodItem
import com.example.data.model.MealPackage
import com.example.data.model.MessSettings
import com.example.data.model.NameChangeRequest
import com.example.data.model.PaymentAccountsConfig
import com.example.data.model.PaymentRecord
import com.example.data.model.RecentCustomItem
import com.example.data.model.RefundRecord
import com.example.data.model.RejectionReasonCode
import com.example.data.model.SecurityDeposit
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.mergeRecentCustomItems
import com.example.data.repository.AdminOperationsRepository
import com.example.data.repository.MessRepository
import com.example.util.BillingCalculator
import com.example.util.ProfileImageHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContactAdminOption(
    val uid: String,
    val name: String,
    val roleLabel: String, // "Owner" | "Admin"
    val phone: String,
    val email: String = ""
)

data class AdminDashboardData(
    val userAccount: UserAccount? = null,
    val customers: List<CustomerProfile> = emptyList(),
    val users: List<UserAccount> = emptyList(),
    val authorizedAdmins: List<AdminRecord> = emptyList(),
    val adminRegistrationPinConfig: AdminRegistrationPinConfig = AdminRegistrationPinConfig(),
    val adminRequests: List<AdminRegistrationRequest> = emptyList(),
    val isRootOwner: Boolean = false,
    val packages: List<MealPackage> = emptyList(),
    val menus: List<DailyMenuItem> = emptyList(),
    val extraFoodItems: List<ExtraFoodItem> = emptyList(),
    val extraFoodEntries: List<ExtraFoodEntry> = emptyList(),
    val dailyBills: List<DailyBill> = emptyList(),
    val absenceRequests: List<AbsenceRequest> = emptyList(),
    val nameChangeRequests: List<NameChangeRequest> = emptyList(),
    val billingCycles: List<BillingCycle> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val securityDeposits: List<SecurityDeposit> = emptyList(),
    val refunds: List<RefundRecord> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val settings: MessSettings = MessSettings(),
    val paymentAccounts: PaymentAccountsConfig = PaymentAccountsConfig(),
    val selectedMonth: String = BillingCalculator.currentBillingMonth(),
    val dashboardPeriod: DashboardPeriod? = null,
    val referenceTodayDate: String = BillingCalculator.todayDate(),
    val currentAdminId: String = ""
) {
    val pendingAdminRequests: List<AdminRegistrationRequest>
        get() = adminRequests.filter { it.isPending() }

    val pendingAdminRequestsCount: Int
        get() = pendingAdminRequests.size

    val currentAdminPhotoUrl: String?
        get() = userAccount?.profileImageUrl?.takeIf { it.isNotBlank() }

    fun nameChangeRequestsForCustomer(customer: CustomerProfile): List<NameChangeRequest> {
        val keys = setOf(customer.id, customer.userId).filter { it.isNotBlank() }.toSet()
        return nameChangeRequests.filter { it.customerId in keys || it.userId in keys }
    }

    val pendingNameChangeCount: Int
        get() = nameChangeRequests.count { it.status.equals("pending", ignoreCase = true) }

    fun pendingRequestsCountForCustomer(customer: CustomerProfile): Int {
        val keys = setOf(customer.id, customer.userId).filter { it.isNotBlank() }.toSet()
        val nameReqs = nameChangeRequests.count {
            (it.customerId in keys || it.userId in keys) && it.status.equals("pending", ignoreCase = true)
        }
        val absReqs = absenceRequests.count {
            (it.customerId in keys || it.userId in keys) && it.status.equals("pending", ignoreCase = true)
        }
        val payReqs = payments.count {
            (it.customerId in keys || it.userId in keys) && it.status.equals("pending", ignoreCase = true)
        }
        val extraReqs = extraFoodEntries.count {
            (it.customerId in keys || it.userId in keys) && it.status.equals("pending", ignoreCase = true)
        }
        return nameReqs + absReqs + payReqs + extraReqs
    }

    fun selectableContactAdmins(): List<ContactAdminOption> {
        val result = mutableListOf<ContactAdminOption>()
        val seenUids = mutableSetOf<String>()
        val rootEmail = com.example.data.repository.MessRepository.OWNER_ADMIN_EMAIL

        // 1. Always include Root Owner first (from users list or current user if isRootOwner)
        val ownerUser = users.firstOrNull { it.email.equals(rootEmail, ignoreCase = true) }
            ?: userAccount?.takeIf { it.email.equals(rootEmail, ignoreCase = true) || isRootOwner }
        if (ownerUser != null) {
            val uid = ownerUser.userId.ifBlank { ownerUser.id }.ifBlank { if (isRootOwner) currentAdminId else "root_owner" }
            val ownerPhone = ownerUser.phone.orEmpty().trim()
                .ifBlank { customers.firstOrNull { it.userId == uid }?.phone.orEmpty().trim() }
                .ifBlank { settings.phone.takeIf { settings.selectedContactAdminUid.isBlank() || settings.selectedContactAdminUid == uid }.orEmpty().trim() }
            val ownerName = ownerUser.fullName.trim()
                .ifBlank { "Owner" }
            result.add(
                ContactAdminOption(
                    uid = uid,
                    name = ownerName,
                    roleLabel = "Owner",
                    phone = ownerPhone,
                    email = ownerUser.email.orEmpty().ifBlank { rootEmail }
                )
            )
            seenUids.add(uid)
        } else if (isRootOwner && currentAdminId.isNotBlank()) {
            result.add(
                ContactAdminOption(
                    uid = currentAdminId,
                    name = currentAdminName.ifBlank { "Owner" },
                    roleLabel = "Owner",
                    phone = currentAdminPhone,
                    email = rootEmail
                )
            )
            seenUids.add(currentAdminId)
        }

        // 2. Include all authorized admins
        authorizedAdmins.forEach { record ->
            val uid = record.uid.ifBlank { return@forEach }
            if (!seenUids.add(uid)) return@forEach
            val linkedUser = users.firstOrNull { it.userId == uid || it.id == uid }
            val linkedCustomer = customers.firstOrNull { it.userId == uid || it.id == uid }
            val recEmail = record.email.orEmpty()
            val resolvedName = linkedUser?.fullName?.trim()?.takeIf { it.isNotEmpty() }
                ?: record.label.trim().takeIf { it.isNotEmpty() }
                ?: linkedCustomer?.fullName?.trim()?.takeIf { it.isNotEmpty() }
                ?: recEmail.substringBefore("@").ifBlank { "Admin" }
            val resolvedPhone = linkedUser?.phone?.trim()?.takeIf { it.isNotEmpty() }
                ?: record.phone?.trim()?.takeIf { it.isNotEmpty() }
                ?: linkedCustomer?.phone?.trim().orEmpty()
            val role = if (recEmail.equals(rootEmail, ignoreCase = true) || linkedUser?.email.equals(rootEmail, ignoreCase = true)) {
                "Owner"
            } else {
                "Admin"
            }
            result.add(
                ContactAdminOption(
                    uid = uid,
                    name = resolvedName,
                    roleLabel = role,
                    phone = resolvedPhone,
                    email = recEmail.ifBlank { linkedUser?.email.orEmpty() }
                )
            )
        }

        // 3. Fallback: if current admin wasn't listed (e.g. non-owner admin viewing settings), include self
        if (currentAdminId.isNotBlank() && seenUids.add(currentAdminId)) {
            result.add(
                ContactAdminOption(
                    uid = currentAdminId,
                    name = currentAdminName.ifBlank { "Admin" },
                    roleLabel = if (isRootOwner) "Owner" else "Admin",
                    phone = currentAdminPhone,
                    email = userAccount?.email.orEmpty()
                )
            )
        }
        return result
    }
    val currentAdminName: String
        get() = userAccount?.fullName?.trim()?.takeIf { it.isNotEmpty() }
            ?: authorizedAdmins.firstOrNull { it.uid == currentAdminId }?.label?.trim()?.takeIf { it.isNotEmpty() }
            ?: ""

    val currentAdminPhone: String
        get() = userAccount?.phone?.trim()?.takeIf { it.isNotEmpty() }
            ?: authorizedAdmins.firstOrNull { it.uid == currentAdminId }?.phone?.trim()?.takeIf { it.isNotEmpty() }
            ?: ""

    private val extraByCustomer: Map<String, List<ExtraFoodEntry>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        extraFoodEntries.groupBy { it.customerId }
    }
    private val dailyBillsByCustomer: Map<String, List<DailyBill>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        dailyBills.filter { it.status != "deleted" }.groupBy { it.effectiveCustomerId() }
    }
    private val absencesByCustomer: Map<String, List<AbsenceRequest>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        absenceRequests.groupBy { it.customerId.orEmpty() }
    }
    private val paymentsByCustomer: Map<String, List<PaymentRecord>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        payments.groupBy { it.customerId.orEmpty() }
    }
    private val billsByCustomer: Map<String, List<BillingCycle>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        billingCycles.groupBy { it.customerId }
    }
    private val refundsByCustomer: Map<String, List<RefundRecord>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        refunds.groupBy { it.customerId }
    }
    private val securityDepositsByCustomer: Map<String, SecurityDeposit> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildMap {
            securityDeposits.groupBy { it.customerId.ifBlank { it.id } }.forEach { (key, list) ->
                val chosen = list.maxWithOrNull(
                    compareBy<SecurityDeposit> {
                        if (it.approvalStatus?.trim().equals("pending", ignoreCase = true)) 1 else 0
                    }.thenBy { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                )
                if (chosen != null) put(key, chosen)
            }
        }
    }

    private val pendingDepositPaymentsByKey: Map<String, PaymentRecord> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildMap {
            payments
                .filter {
                    it.paymentType.trim().equals("security_deposit", ignoreCase = true) &&
                        it.status.trim().equals("pending", ignoreCase = true) &&
                        it.amountPoisha >= 100L
                }
                .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                .forEach { p ->
                    val custId = p.customerId.orEmpty().trim()
                    val uid = p.userId.orEmpty().trim()
                    if (custId.isNotEmpty()) putIfAbsent(custId, p)
                    if (uid.isNotEmpty()) putIfAbsent(uid, p)
                }
        }
    }

    fun securityDepositForCustomer(customerId: String): SecurityDeposit? =
        securityDepositsByCustomer[customerId]

    fun securityDepositForCustomer(customer: CustomerProfile): SecurityDeposit? {
        val validKeys = setOf(customer.id, customer.userId).filter { it.isNotBlank() }.toSet()
        if (validKeys.isEmpty()) return null
        val matches = securityDeposits.filter { dep ->
            dep.customerId in validKeys || dep.id in validKeys || dep.userId in validKeys
        }
        return matches.maxWithOrNull(
            compareBy<SecurityDeposit> {
                if (it.approvalStatus?.trim().equals("pending", ignoreCase = true)) 1 else 0
            }.thenBy { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
        )
    }

    fun pendingDepositPaymentForCustomer(customer: CustomerProfile): PaymentRecord? {
        if (customer.id.isNotBlank()) pendingDepositPaymentsByKey[customer.id]?.let { return it }
        if (customer.userId.isNotBlank()) pendingDepositPaymentsByKey[customer.userId]?.let { return it }
        return null
    }

    fun hasPendingDepositApproval(customer: CustomerProfile): Boolean =
        customer.hasPendingSecurityDepositApproval(
            securityDeposit = securityDepositForCustomer(customer),
            pendingDepositPayment = pendingDepositPaymentForCustomer(customer)
        )

    fun pendingDepositAmountPoisha(customer: CustomerProfile): Long {
        val dep = securityDepositForCustomer(customer)
        val pay = pendingDepositPaymentForCustomer(customer)
        return maxOf(
            dep?.originalAmountPoisha ?: 0L,
            customer.effectiveSecurityDepositPoisha(),
            pay?.amountPoisha ?: 0L
        )
    }

    fun pendingDepositDate(customer: CustomerProfile): String {
        val dep = securityDepositForCustomer(customer)
        val pay = pendingDepositPaymentForCustomer(customer)
        return dep?.depositDate?.takeIf { it.isNotBlank() }
            ?: customer.securityDepositDate.takeIf { it.isNotBlank() }
            ?: pay?.paymentDate.orEmpty()
    }

    fun dailyBillsForCustomer(customerId: String): List<DailyBill> =
        dailyBillsByCustomer[customerId].orEmpty()

    fun recentCustomItemsFor(
        customer: CustomerProfile,
        storedItems: List<RecentCustomItem> = emptyList()
    ): List<RecentCustomItem> {
        val targetUid = customer.userId.ifBlank { customer.id }
        val targetId = customer.id.ifBlank { targetUid }
        return mergeRecentCustomItems(
            storedItems = storedItems,
            extraFoodEntries = extraByCustomer[targetId].orEmpty() +
                if (targetUid != targetId) extraByCustomer[targetUid].orEmpty() else emptyList(),
            dailyBills = dailyBillsByCustomer[targetId].orEmpty() +
                if (targetUid != targetId) dailyBillsByCustomer[targetUid].orEmpty() else emptyList(),
            targetCustomerUid = targetUid,
            targetCustomerId = targetId
        )
    }

    private val customersByKey: Map<String, CustomerProfile> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildMap(customers.size * 2) {
            for (c in customers) {
                if (c.id.isNotBlank()) putIfAbsent(c.id, c)
                if (c.userId.isNotBlank()) putIfAbsent(c.userId, c)
            }
        }
    }
    private val statusCounts: Map<String, Int> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        customers.groupingBy { it.normalizedStatus() }.eachCount()
    }

    val activeCustomers: List<CustomerProfile> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        customers.filter { it.normalizedStatus() == CustomerStatus.ACTIVE.key }
    }
    val pendingCustomersCount: Int get() = statusCounts[CustomerStatus.PENDING.key] ?: 0
    val inactiveCustomersCount: Int get() = statusCounts[CustomerStatus.INACTIVE.key] ?: 0
    val rejectedCustomersCount: Int get() = statusCounts[CustomerStatus.REJECTED.key] ?: 0
    val closedCustomersCount: Int get() = statusCounts[CustomerStatus.CLOSED.key] ?: 0
    val pendingExtraFoodCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        extraFoodEntries.count { it.status == "pending" }
    }
    val activePackagesCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        packages.count { it.active }
    }

    fun customerCountForStatus(statusKey: String): Int = when (statusKey) {
        CustomerStatus.FILTER_ALL -> customers.size
        else -> statusCounts[statusKey] ?: 0
    }

    fun customerCountForStatusIn(
        list: List<CustomerProfile>,
        statusKey: String
    ): Int = when (statusKey) {
        CustomerStatus.FILTER_ALL -> list.size
        else -> list.count { it.normalizedStatus() == statusKey }
    }

    fun customerById(idOrUserId: String?): CustomerProfile? {
        if (idOrUserId.isNullOrBlank()) return null
        return customersByKey[idOrUserId]
    }

    val dailyItemizedCustomersCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        activeCustomers.count { it.isDailyItemized() }
    }
    val monthlyPackageCustomersCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        activeCustomers.count { it.isMonthlyPackage() }
    }

    val threeMealCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        activeCustomers.count { c -> c.isMonthlyPackage() && c.effectiveMealsPerDay(packages) == 3 }
    }
    val twoMealCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        activeCustomers.count { c -> c.isMonthlyPackage() && c.effectiveMealsPerDay(packages) == 2 }
    }
    val activePackageSummaryLabel: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val grouped = activeCustomers.filter { it.isMonthlyPackage() }
            .groupBy { c -> c.effectiveMealsPerDay(packages) }
            .toSortedMap()
            .entries
            .joinToString(" • ") { (meals, list) -> "${meals}M: ${list.size}" }
        val dailySuffix = if (dailyItemizedCustomersCount > 0) " • Daily: $dailyItemizedCustomersCount" else ""
        (grouped.ifBlank { "$activePackagesCount active pkgs" }) + dailySuffix
    }

    val availableMonths: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        BillingCalculator.messActiveMonths(
            customers = customers,
            billingCycles = billingCycles,
            payments = payments,
            extraFoodEntries = extraFoodEntries,
            absenceRequests = absenceRequests,
            dailyBills = dailyBills
        )
    }

    val forwardMonths: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        BillingCalculator.forwardDashboardMonths(count = 12)
    }

    val currentReferenceToday: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        referenceTodayDate.takeIf { BillingCalculator.isValidIsoDate(it) } ?: BillingCalculator.todayDate()
    }

    val currentReferenceMonth: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        currentReferenceToday.take(7)
    }

    val accountingStartMonth: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        BillingCalculator.resolveAccountingStartMonth(
            settingsStartMonth = settings.accountingStartMonth,
            billingCycles = billingCycles,
            payments = payments,
            extraFoodEntries = extraFoodEntries,
            absenceRequests = absenceRequests,
            currentMonth = currentReferenceMonth,
            dailyBills = dailyBills
        )
    }

    val elapsedMonthPartition: BillingCalculator.ElapsedMonthPartition by lazy(LazyThreadSafetyMode.PUBLICATION) {
        BillingCalculator.splitElapsedDashboardMonths(
            accountingStartMonth = accountingStartMonth,
            currentMonth = currentReferenceMonth,
            maxVisible = 12
        )
    }

    val visibleDashboardMonths: List<String> get() = elapsedMonthPartition.visibleMonths

    val olderDashboardMonths: List<String> get() = elapsedMonthPartition.olderMonths

    val resolvedDashboardPeriod: DashboardPeriod
        get() = dashboardPeriod
            ?: DashboardPeriod.SelectedMonth.fromBillingMonth(selectedMonth)
            ?: DashboardPeriod.AllTime

    val isAllTimeSelected: Boolean get() = resolvedDashboardPeriod is DashboardPeriod.AllTime

    val activeSelectedMonth: String
        get() = (resolvedDashboardPeriod as? DashboardPeriod.SelectedMonth)?.billingMonth ?: selectedMonth

    val isOlderHistoricalMonthSelected: Boolean
        get() = !isAllTimeSelected && activeSelectedMonth in olderDashboardMonths

    val allTimeSummary: BillingCalculator.AdminAllTimeSummary by lazy(LazyThreadSafetyMode.PUBLICATION) {
        BillingCalculator.computeAdminAllTimeSummary(
            customers = customers,
            packages = packages,
            extraFoodEntries = extraFoodEntries,
            absenceRequests = absenceRequests,
            payments = payments,
            billingCycles = billingCycles,
            accountingStartMonth = accountingStartMonth,
            daysInMonthBase = settings.defaultDaysInMonth.toInt(),
            absenceMode = settings.absenceMode,
            referenceTodayDate = currentReferenceToday,
            referenceMonth = currentReferenceMonth,
            dailyBills = dailyBills
        )
    }

    private val allTimeCustomerTotalsById: Map<String, BillingCalculator.CustomerAllTimeTotal> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        allTimeSummary.customerTotals.associateBy { it.customer.id }
    }

    fun allTimeCustomerTotalFor(customer: CustomerProfile): BillingCalculator.CustomerAllTimeTotal {
        return allTimeCustomerTotalsById[customer.id] ?: BillingCalculator.CustomerAllTimeTotal(
            customer = customer,
            totalPackageRevenuePoisha = 0L,
            totalExtraFoodPoisha = 0L,
            totalBillPoisha = 0L,
            totalFoodPaidPoisha = 0L,
            remainingDuePoisha = 0L,
            advanceCreditPoisha = 0L
        )
    }

    fun isCustomerEligibleForMonth(
        customer: CustomerProfile,
        month: String = activeSelectedMonth
    ): Boolean = BillingCalculator.hasCustomerFoodAccountingInMonth(
        customer = customer,
        billingMonth = month,
        extraFoodEntries = extraByCustomer[customer.id].orEmpty(),
        absenceRequests = absencesByCustomer[customer.id].orEmpty(),
        payments = paymentsByCustomer[customer.id].orEmpty(),
        billingCycles = billsByCustomer[customer.id].orEmpty(),
        refunds = refundsByCustomer[customer.id].orEmpty(),
        accountingStartMonth = accountingStartMonth,
        referenceTodayDate = currentReferenceToday,
        dailyBills = dailyBillsByCustomer[customer.id].orEmpty()
    )

    val allTimeEligibleCustomers: List<CustomerProfile> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        customers.filter { cust ->
            BillingCalculator.hasCustomerFoodAccountingInAllTime(
                customer = cust,
                extraFoodEntries = extraByCustomer[cust.id].orEmpty(),
                absenceRequests = absencesByCustomer[cust.id].orEmpty(),
                payments = paymentsByCustomer[cust.id].orEmpty(),
                billingCycles = billsByCustomer[cust.id].orEmpty(),
                refunds = refundsByCustomer[cust.id].orEmpty(),
                accountingStartMonth = accountingStartMonth,
                referenceTodayDate = currentReferenceToday,
                dailyBills = dailyBillsByCustomer[cust.id].orEmpty()
            )
        }
    }

    val monthEligibleCustomers: List<CustomerProfile> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        customers.filter { cust -> isCustomerEligibleForMonth(cust, targetMonth) }
    }

    val customersForActivePeriod: List<CustomerProfile>
        get() = if (isAllTimeSelected) allTimeEligibleCustomers else monthEligibleCustomers

    private val monthSummariesByCustomerId: Map<String, BillingCalculator.CustomerMonthSummary> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val today = currentReferenceToday
        val targetMonth = activeSelectedMonth
        val daysInBase = settings.defaultDaysInMonth.toInt()
        customers.associate { cust ->
            val custBills = billsByCustomer[cust.id].orEmpty()
            val stored = BillingCalculator.activeBillingCycleForMonth(cust, custBills, targetMonth)
            val mealsPerDay = cust.effectiveMealsPerDay(packages)
            cust.id to BillingCalculator.computeCustomerMonthSummary(
                customer = cust,
                billingMonth = targetMonth,
                extraFoodEntries = extraByCustomer[cust.id].orEmpty(),
                absenceRequests = absencesByCustomer[cust.id].orEmpty(),
                payments = paymentsByCustomer[cust.id].orEmpty(),
                storedBill = stored,
                daysInMonthBase = daysInBase,
                mealsPerDay = mealsPerDay,
                absenceMode = settings.absenceMode,
                referenceTodayDate = today,
                openingFoodBalancePoisha = 0L,
                dailyBills = dailyBillsByCustomer[cust.id].orEmpty()
            )
        }
    }

    fun monthSummaryFor(
        customer: CustomerProfile,
        month: String = activeSelectedMonth
    ): BillingCalculator.CustomerMonthSummary {
        if (month == activeSelectedMonth) {
            monthSummariesByCustomerId[customer.id]?.let { return it }
        }
        val stored = BillingCalculator.activeBillingCycleForMonth(
            customer,
            billsByCustomer[customer.id].orEmpty(),
            month
        )
        return BillingCalculator.computeCustomerMonthSummary(
            customer = customer,
            billingMonth = month,
            extraFoodEntries = extraByCustomer[customer.id].orEmpty(),
            absenceRequests = absencesByCustomer[customer.id].orEmpty(),
            payments = paymentsByCustomer[customer.id].orEmpty(),
            storedBill = stored,
            daysInMonthBase = settings.defaultDaysInMonth.toInt(),
            mealsPerDay = customer.effectiveMealsPerDay(packages),
            absenceMode = settings.absenceMode,
            referenceTodayDate = currentReferenceToday,
            openingFoodBalancePoisha = 0L,
            dailyBills = dailyBillsByCustomer[customer.id].orEmpty()
        )
    }

    val monthlyBillableCustomers: List<CustomerProfile> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        customers.filter { cust ->
            cust.status in listOf("active", "closed", "inactive") &&
                (cust.packagePricePoisha > 0L || cust.isDailyItemized()) &&
                BillingCalculator.effectiveStartMonth(cust) <= targetMonth &&
                (cust.status != "closed" || !BillingCalculator.isValidIsoDate(cust.leavingDate) || cust.leavingDate.take(7) >= targetMonth)
        }
    }

    val monthlyActiveCustomersCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        activeCustomers.count { cust ->
            BillingCalculator.effectiveStartMonth(cust) <= targetMonth
        }
    }

    val monthlyPackageRevenuePoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        customers.sumOf { cust -> monthSummaryFor(cust, targetMonth).adjustedPackageBillPoisha }
    }

    val monthlyDailyBillsSalesPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        dailyBills
            .filter { it.status != "deleted" && it.billingMonth == targetMonth }
            .sumOf { it.effectiveGrandTotalPoisha() }
    }

    val monthlyExtraFoodSalesPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        extraFoodEntries
            .filter { it.billingMonth == targetMonth && it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
            .sumOf { it.totalPricePoisha }
    }

    val monthlyCollectedPaymentsPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        payments
            .filter {
                it.billingMonth == targetMonth &&
                    it.status == "verified" &&
                    BillingCalculator.isFoodBillPayment(it)
            }
            .sumOf { it.amountPoisha }
    }

    val monthlyTotalFoodBillPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        customers.sumOf { cust -> monthSummaryFor(cust, targetMonth).totalBillPoisha }
    }

    val monthlyOutstandingDuesPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        customers.sumOf { cust -> monthSummaryFor(cust, targetMonth).remainingDuePoisha }
    }

    val paymentsForSelectedMonth: List<PaymentRecord> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        payments.filter { it.billingMonth == targetMonth }
    }

    val monthlyPendingPaymentsCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        paymentsForSelectedMonth.count { it.status == "pending" }
    }

    val dailyBillableCustomers: List<CustomerProfile> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        customers.filter { cust ->
            cust.status in listOf("active", "closed", "inactive") && cust.packagePricePoisha > 0L
        }
    }

    private val dailyLedgersByCustomerId: Map<String, BillingCalculator.DailyBillingLedger> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val today = BillingCalculator.todayDate()
        val daysInBase = settings.defaultDaysInMonth.toInt()
        dailyBillableCustomers.associate { cust ->
            cust.id to BillingCalculator.computeDailyBillingLedger(
                customer = cust,
                extraFoodEntries = extraByCustomer[cust.id].orEmpty(),
                absenceRequests = absencesByCustomer[cust.id].orEmpty(),
                payments = paymentsByCustomer[cust.id].orEmpty(),
                mealsPerDay = cust.effectiveMealsPerDay(packages),
                daysInMonthBase = daysInBase,
                referenceTodayDate = today
            )
        }
    }

    fun dailyLedgerFor(customer: CustomerProfile): BillingCalculator.DailyBillingLedger =
        dailyLedgersByCustomerId[customer.id] ?: BillingCalculator.computeDailyBillingLedger(
            customer = customer,
            extraFoodEntries = extraByCustomer[customer.id].orEmpty(),
            absenceRequests = absencesByCustomer[customer.id].orEmpty(),
            payments = paymentsByCustomer[customer.id].orEmpty(),
            mealsPerDay = customer.effectiveMealsPerDay(packages),
            daysInMonthBase = settings.defaultDaysInMonth.toInt()
        )

    val dailyPackageRevenuePoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        dailyBillableCustomers.sumOf { dailyLedgerFor(it).accruedPackageBillPoisha }
    }

    val dailyExtraFoodSalesPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        extraFoodEntries
            .filter {
                it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES &&
                    (!BillingCalculator.isValidIsoDate(it.entryDate) || it.entryDate >= BillingCalculator.DAILY_BILLING_EFFECTIVE_DATE)
            }
            .sumOf { it.totalPricePoisha }
    }

    val dailyCollectedFoodPaymentsPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        payments
            .filter {
                BillingCalculator.isFoodBillPayment(it) &&
                    it.status == "verified" &&
                    (!BillingCalculator.isValidIsoDate(it.paymentDate) || it.paymentDate >= BillingCalculator.DAILY_BILLING_EFFECTIVE_DATE)
            }
            .sumOf { it.amountPoisha }
    }

    val dailyOutstandingDuesPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        dailyBillableCustomers.sumOf { dailyLedgerFor(it).remainingDuePoisha }
    }

    val totalSecurityDepositsHeldPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        customers.sumOf { cust ->
            val dep = securityDepositForCustomer(cust.id)
            val isRejectedDeposit = dep?.approvalStatus?.equals("rejected", ignoreCase = true) == true ||
                cust.depositRequestStatus?.equals("rejected", ignoreCase = true) == true ||
                cust.normalizedStatus() == CustomerStatus.REJECTED.key
            if (isRejectedDeposit) 0L else (dep?.remainingAmountPoisha ?: cust.effectiveRemainingDepositPoisha())
        }
    }

    val totalDepositRefundsPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        refunds
            .filter { it.refundType == "security_deposit" }
            .sumOf { it.amountPoisha }
    }

    val pendingAbsenceRequests: List<AbsenceRequest> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        absenceRequests.filter { it.status == "pending" }
    }
    val pendingAbsencesCount: Int get() = pendingAbsenceRequests.size
    val pendingPaymentsCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        payments.count { it.status == "pending" }
    }
    val unreadNotificationsCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        notifications.count { !it.read && currentAdminId !in it.dismissedBy }
    }
}

private data class PeriodSelectionState(
    val selectedMonth: String,
    val isAllTime: Boolean = false
) {
    fun toDashboardPeriod(): DashboardPeriod =
        if (isAllTime) {
            DashboardPeriod.AllTime
        } else {
            DashboardPeriod.SelectedMonth.fromBillingMonth(selectedMonth) ?: DashboardPeriod.AllTime
        }
}

class AdminViewModel(
    private val messRepo: MessRepository,
    private val adminRepo: AdminOperationsRepository,
    private val currentUserId: String,
    private val isRootOwner: Boolean = false
) : ViewModel() {

    private val _periodSelection = MutableStateFlow(
        PeriodSelectionState(selectedMonth = BillingCalculator.currentBillingMonth(), isAllTime = false)
    )
    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy = _isBusy.asStateFlow()

    private val _isUploadingStaffPhoto = MutableStateFlow(false)
    val isUploadingStaffPhoto = _isUploadingStaffPhoto.asStateFlow()

    private val streamA = combine(
        messRepo.observeUserAccount(currentUserId),
        adminRepo.observeAllCustomers(),
        messRepo.observePackages(),
        messRepo.observeMenus(),
        messRepo.observeExtraFoodItems()
    ) { user, custs, pkgs, menus, items ->
        listOf(user, custs, pkgs, menus, items)
    }

    private val streamB = combine(
        adminRepo.observeAllExtraFoodEntries(),
        adminRepo.observeAllAbsenceRequests(),
        adminRepo.observeAllBillingCycles(),
        adminRepo.observeAllPayments(),
        adminRepo.observeAdminNotifications()
    ) { entries, absences, bills, payments, notifs ->
        listOf(entries, absences, bills, payments, notifs)
    }

    private val streamC = combine(
        adminRepo.observeAuditLogs(),
        messRepo.observeSettings(),
        adminRepo.observeAllUsers(),
        adminRepo.observeAuthorizedAdmins(isRootOwner),
        _periodSelection
    ) { logs, settings, users, admins, periodState ->
        listOf(logs, settings, users, admins, periodState)
    }

    private val _recentItemsTargetUid = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val targetCustomerRecentItems: StateFlow<List<RecentCustomItem>> = _recentItemsTargetUid
        .flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                messRepo.observeRecentCustomItems(uid)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        emit(emptyList())
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun observeRecentItemsFor(customer: CustomerProfile?) {
        _recentItemsTargetUid.value = customer?.let { it.userId.ifBlank { it.id } }?.takeIf { it.isNotBlank() }
    }

    private val streamD = combine(
        adminRepo.observeAllSecurityDeposits(),
        adminRepo.observeAllRefunds(),
        adminRepo.observeAllDailyBills(),
        messRepo.observePaymentAccounts(),
        adminRepo.observeAllNameChangeRequests()
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }
    ) { deposits, refunds, dailyBills, paymentAccounts, nameChangeRequests ->
        listOf(deposits, refunds, dailyBills, paymentAccounts, nameChangeRequests)
    }

    private val streamE = combine(
        adminRepo.observeAdminRegistrationPinConfig(isRootOwner),
        adminRepo.observeAdminRegistrationRequests(isRootOwner)
    ) { pinConfig, adminReqs ->
        pinConfig to adminReqs
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<UiState<AdminDashboardData>> = combine(
        streamA,
        streamB,
        streamC,
        streamD,
        streamE
    ) { a, b, c, d, e ->
        val periodState = c[4] as PeriodSelectionState
        AdminDashboardData(
            userAccount = a[0] as? UserAccount,
            customers = a[1] as List<CustomerProfile>,
            packages = a[2] as List<MealPackage>,
            menus = a[3] as List<DailyMenuItem>,
            extraFoodItems = a[4] as List<ExtraFoodItem>,
            extraFoodEntries = b[0] as List<ExtraFoodEntry>,
            dailyBills = d[2] as List<DailyBill>,
            absenceRequests = b[1] as List<AbsenceRequest>,
            nameChangeRequests = d[4] as List<NameChangeRequest>,
            billingCycles = b[2] as List<BillingCycle>,
            payments = b[3] as List<PaymentRecord>,
            notifications = b[4] as List<AppNotification>,
            auditLogs = c[0] as List<AuditLog>,
            settings = c[1] as MessSettings,
            paymentAccounts = d[3] as PaymentAccountsConfig,
            users = c[2] as List<UserAccount>,
            authorizedAdmins = c[3] as List<AdminRecord>,
            adminRegistrationPinConfig = e.first,
            adminRequests = e.second,
            isRootOwner = isRootOwner,
            selectedMonth = periodState.selectedMonth,
            dashboardPeriod = periodState.toDashboardPeriod(),
            securityDeposits = d[0] as List<SecurityDeposit>,
            refunds = d[1] as List<RefundRecord>,
            currentAdminId = currentUserId
        )
    }
        .map<AdminDashboardData, UiState<AdminDashboardData>> { data ->
            // Pre-compute heavy ledgers and revenue totals on Dispatchers.Default so Compose reads cached values in O(1)
            data.activePackageSummaryLabel
            data.availableMonths
            data.accountingStartMonth
            data.elapsedMonthPartition
            data.customersForActivePeriod
            if (data.isAllTimeSelected) {
                data.allTimeSummary
            } else {
                data.monthlyPackageRevenuePoisha
                data.monthlyDailyBillsSalesPoisha
                data.monthlyExtraFoodSalesPoisha
                data.monthlyCollectedPaymentsPoisha
                data.monthlyOutstandingDuesPoisha
            }
            data.totalSecurityDepositsHeldPoisha
            data.unreadNotificationsCount
            UiState.Success(data)
        }
        .flowOn(Dispatchers.Default)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(UiState.Error(rootError.message ?: "Failed to load admin data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private var hasRunDepositBackfill = false
    private var hasRunCustomerCodeBackfill = false

    init {
        viewModelScope.launch {
            uiState.collect { state ->
                val data = (state as? UiState.Success)?.data ?: return@collect
                if (!hasRunDepositBackfill) {
                    val existingDepositCustIds = data.payments
                        .filter { it.paymentType == "security_deposit" || it.id.startsWith("dep_init_") }
                        .map { it.customerId }
                        .toSet()
                    val depByCust = data.securityDeposits.associateBy { it.customerId }
                    val needsBackfill = data.customers.any { cust ->
                        cust.normalizedStatus() != CustomerStatus.REJECTED.key &&
                            !cust.depositRequestStatus.equals("rejected", ignoreCase = true) &&
                            cust.id !in existingDepositCustIds &&
                            ((depByCust[cust.id]?.originalAmountPoisha ?: cust.effectiveSecurityDepositPoisha()) >= 100L)
                    }
                    if (needsBackfill) {
                        hasRunDepositBackfill = true
                        adminRepo.backfillMissingSecurityDepositPaymentsAdmin(
                            customers = data.customers,
                            securityDeposits = data.securityDeposits,
                            existingPayments = data.payments
                        )
                    }
                }
                if (!hasRunCustomerCodeBackfill) {
                    val needsCodeBackfill = data.customers.any {
                        it.id.isNotBlank() && !com.example.util.CustomerCodeUtils.isValidCustomerCode(it.customerCode)
                    }
                    if (needsCodeBackfill) {
                        hasRunCustomerCodeBackfill = true
                        adminRepo.backfillMissingCustomerCodesAdmin(data.customers)
                    }
                }
            }
        }
    }

    fun selectMonth(month: String) {
        if (BillingCalculator.isValidBillingMonth(month)) {
            _periodSelection.value = PeriodSelectionState(selectedMonth = month, isAllTime = false)
        }
    }

    fun selectDashboardMonth(month: String) {
        val current = BillingCalculator.currentBillingMonth()
        if (BillingCalculator.isValidBillingMonth(month) && month <= current) {
            _periodSelection.value = PeriodSelectionState(selectedMonth = month, isAllTime = false)
        }
    }

    fun selectAllTime() {
        val current = _periodSelection.value
        _periodSelection.value = current.copy(isAllTime = true)
    }

    fun selectCurrentMonth() {
        _periodSelection.value = PeriodSelectionState(
            selectedMonth = BillingCalculator.currentBillingMonth(),
            isAllTime = false
        )
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun toggleLanguage(bangla: Boolean) {
        viewModelScope.launch {
            messRepo.updateLanguage(currentUserId, if (bangla) "bn" else "en")
        }
    }

    fun reactivateMembershipFreshStart(customer: CustomerProfile, onDone: () -> Unit = {}) {
        launchAction("Membership reactivated for fresh onboarding", onDone) {
            adminRepo.reactivateMembershipFreshStartAdmin(customer)
        }
    }

    fun grantAdminAccess(targetUid: String, label: String, email: String?, onDone: () -> Unit) {
        launchAction("Admin access granted", onDone) {
            adminRepo.grantAdminAccess(targetUid, label, email)
        }
    }

    fun revokeAdminAccess(targetUid: String) {
        launchAction("Admin access revoked") {
            adminRepo.revokeAdminAccess(targetUid)
        }
    }

    fun saveCustomer(
        existingId: String?,
        userId: String,
        fullName: String,
        phone: String,
        email: String?,
        pkg: MealPackage?,
        joiningDate: String,
        mealStartingDate: String = "",
        initialAdvanceAmountPoisha: Long = 0L,
        markInitialAdvanceCompleted: Boolean? = null,
        status: String,
        previousStatus: String? = null,
        billingType: BillingType = BillingType.MONTHLY_PACKAGE,
        rejectionReasonCode: RejectionReasonCode? = null,
        rejectionNote: String? = null,
        onDone: () -> Unit
    ) {
        val msg = when {
            previousStatus == "pending" && status == "active" && billingType == BillingType.DAILY_ITEMIZED ->
                "Customer approved (Daily Bill System)"
            previousStatus == "pending" && status == "active" -> "Customer approved & package assigned"
            previousStatus == "pending" && status == "rejected" -> "Customer registration rejected"
            previousStatus == "rejected" && status == "pending" -> "Customer moved back to Pending for re-submission"
            status == "rejected" -> "Customer marked as Rejected"
            else -> "Customer saved"
        }
        launchAction(msg, onDone) {
            adminRepo.saveCustomerAdmin(
                existingId = existingId,
                userId = userId,
                fullName = fullName,
                phone = phone,
                email = email,
                pkg = pkg,
                joiningDate = joiningDate,
                mealStartingDate = mealStartingDate,
                initialAdvanceAmountPoisha = initialAdvanceAmountPoisha,
                markInitialAdvanceCompleted = markInitialAdvanceCompleted,
                status = status,
                previousStatus = previousStatus,
                billingType = billingType,
                rejectionReasonCode = rejectionReasonCode,
                rejectionNote = rejectionNote
            )
        }
    }

    fun approveSecurityDepositRequest(
        customer: CustomerProfile,
        selectedPackage: MealPackage? = null,
        onDone: () -> Unit = {}
    ) {
        launchAction(
            "Security Deposit approved for ${customer.fullName}",
            onDone
        ) {
            adminRepo.approveSecurityDepositRequestAdmin(
                customerId = customer.id,
                selectedPackage = selectedPackage
            )
        }
    }

    fun rejectSecurityDepositRequest(
        customer: CustomerProfile,
        reasonCode: RejectionReasonCode = RejectionReasonCode.INCORRECT_DEPOSIT,
        reason: String? = null,
        onDone: () -> Unit = {}
    ) {
        launchAction(
            "Security Deposit rejected for ${customer.fullName}",
            onDone
        ) {
            adminRepo.rejectSecurityDepositRequestAdmin(
                customerId = customer.id,
                reasonCode = reasonCode,
                rejectionReason = reason
            )
        }
    }

    fun changeCustomerBillingType(
        customer: CustomerProfile,
        targetBillingType: BillingType,
        effectiveDate: String,
        newPackage: MealPackage?,
        onDone: () -> Unit
    ) {
        launchAction(
            "Updated ${customer.fullName} to ${targetBillingType.label(false)}",
            onDone
        ) {
            adminRepo.changeCustomerBillingTypeAdmin(
                customer = customer,
                targetBillingType = targetBillingType,
                effectiveDate = effectiveDate,
                newPackage = newPackage
            )
        }
    }

    fun createDailyBill(
        customer: CustomerProfile,
        billDate: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        submissionToken: String,
        mealType: String = "breakfast",
        onDone: () -> Unit
    ) {
        val total = items.sumOf { it.totalPricePoisha }
        launchAction(
            "Added daily bill (${BillingCalculator.formatBdt(total)}) for ${customer.fullName}",
            onDone
        ) {
            adminRepo.createDailyBillAdmin(
                customer = customer,
                billDate = billDate,
                items = items,
                note = note,
                mealType = mealType,
                submissionToken = submissionToken
            )
        }
    }

    fun updateDailyBill(
        customer: CustomerProfile,
        bill: DailyBill,
        billDate: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        mealType: String = bill.normalizedMealType(),
        onDone: () -> Unit
    ) {
        launchAction(
            "Daily bill updated for ${customer.fullName}",
            onDone
        ) {
            adminRepo.updateDailyBillAdmin(
                customer = customer,
                bill = bill,
                billDate = billDate,
                items = items,
                note = note,
                mealType = mealType
            )
        }
    }

    fun deleteDailyBill(
        customer: CustomerProfile,
        bill: DailyBill,
        onDone: () -> Unit = {}
    ) {
        launchAction(
            "Daily bill entry deleted for ${customer.fullName}",
            onDone
        ) {
            adminRepo.deleteDailyBillAdmin(customer, bill)
        }
    }

    fun editSecurityDeposit(
        customer: CustomerProfile,
        newOriginalAmountPoisha: Long,
        depositDate: String,
        paymentMethod: String,
        transactionRef: String?,
        notes: String?,
        onDone: () -> Unit
    ) {
        launchAction("Security deposit updated for ${customer.fullName}", onDone) {
            adminRepo.editSecurityDepositAdmin(
                customer = customer,
                newOriginalAmountPoisha = newOriginalAmountPoisha,
                depositDate = depositDate,
                paymentMethod = paymentMethod,
                transactionRef = transactionRef,
                notes = notes
            )
        }
    }

    fun recordSecurityDepositRefund(
        customer: CustomerProfile,
        refundAmountPoisha: Long,
        refundMethod: String,
        refundDate: String,
        transactionRef: String?,
        notes: String?,
        idempotencyKey: String,
        onDone: () -> Unit
    ) {
        launchAction(
            "Refunded ${BillingCalculator.formatBdt(refundAmountPoisha)} security deposit to ${customer.fullName}",
            onDone
        ) {
            adminRepo.recordSecurityDepositRefundAdmin(
                customer = customer,
                refundAmountPoisha = refundAmountPoisha,
                refundMethod = refundMethod,
                refundDate = refundDate,
                transactionRef = transactionRef,
                notes = notes,
                idempotencyKey = idempotencyKey
            )
        }
    }

    fun closeMembershipAndFinalizeBill(
        customer: CustomerProfile,
        leavingDate: String,
        otherChargesPoisha: Long = 0L,
        creditsAppliedPoisha: Long = 0L,
        refundDepositNow: Boolean = false,
        depositRefundAmountPoisha: Long = 0L,
        depositRefundMethod: String = "cash",
        depositRefundRef: String? = null,
        depositRefundNotes: String? = null,
        idempotencyToken: String,
        onDone: () -> Unit
    ) {
        launchAction("Membership closed & final bill locked for ${customer.fullName}", onDone) {
            adminRepo.closeMembershipAndFinalizeBillAdmin(
                customer = customer,
                leavingDate = leavingDate,
                otherChargesPoisha = otherChargesPoisha,
                creditsAppliedPoisha = creditsAppliedPoisha,
                refundDepositNow = refundDepositNow,
                depositRefundAmountPoisha = depositRefundAmountPoisha,
                depositRefundMethod = depositRefundMethod,
                depositRefundRef = depositRefundRef,
                depositRefundNotes = depositRefundNotes,
                idempotencyToken = idempotencyToken
            )
        }
    }

    fun savePackage(
        existingId: String?,
        name: String,
        nameBn: String,
        pricePoisha: Long,
        mealsPerDay: Long,
        includedMeals: List<String>,
        description: String?,
        active: Boolean,
        absenceDeductionPerDayPoisha: Long? = null,
        onDone: () -> Unit
    ) {
        launchAction("Package saved", onDone) {
            adminRepo.savePackageAdmin(
                existingId = existingId,
                name = name,
                nameBn = nameBn,
                pricePoisha = pricePoisha,
                mealsPerDay = mealsPerDay,
                includedMeals = includedMeals,
                description = description,
                active = active,
                absenceDeductionPerDayPoisha = absenceDeductionPerDayPoisha
            )
        }
    }

    fun deletePackage(
        pkg: MealPackage,
        onDone: () -> Unit = {}
    ) {
        val isBn = (uiState.value as? UiState.Success<AdminDashboardData>)?.data?.userAccount?.language == "bn"
        launchAction(
            if (isBn) "প্যাকেজ মুছে ফেলা হয়েছে (ইতিহাস সংরক্ষিত)" else "Package deleted (history preserved)",
            onDone
        ) {
            adminRepo.deletePackageAdmin(pkg).map { }
        }
    }

    fun saveMenuItem(
        existingId: String?,
        mealType: String,
        itemName: String,
        itemNameBn: String,
        quantityLabel: String,
        active: Boolean,
        onDone: () -> Unit
    ) {
        launchAction("Menu item saved", onDone) {
            adminRepo.saveMenuItemAdmin(existingId, mealType, itemName, itemNameBn, quantityLabel, active)
        }
    }

    fun deleteMenuItem(menuId: String) {
        launchAction("Menu item removed") {
            adminRepo.deleteMenuItemAdmin(menuId)
        }
    }

    fun addManualExtraFoodBatch(
        customer: CustomerProfile,
        items: List<ExtraFoodDraftItem>,
        mealType: String,
        entryDate: String,
        note: String?,
        submissionToken: String,
        onDone: () -> Unit
    ) {
        val total = items.sumOf { it.totalPricePoisha }
        launchAction(
            "Added ${items.size} extra food item(s) (${BillingCalculator.formatBdt(total)}) for ${customer.fullName}",
            onDone
        ) {
            adminRepo.addManualExtraFoodBatchAdmin(
                customer = customer,
                items = items,
                mealType = mealType,
                entryDate = entryDate,
                note = note,
                submissionToken = submissionToken
            )
        }
    }

    fun reviewExtraFoodEntry(
        entry: ExtraFoodEntry,
        newQuantity: Long,
        newStatus: String,
        note: String?,
        newFoodName: String = entry.foodName,
        newMealType: String = entry.mealType,
        newEntryDate: String = entry.entryDate,
        newUnitPricePoisha: Long = entry.unitPricePoisha,
        onDone: () -> Unit
    ) {
        launchAction("Entry updated ($newStatus)", onDone) {
            adminRepo.reviewExtraFoodEntryAdmin(
                entry = entry,
                newQuantity = newQuantity,
                newStatus = newStatus,
                note = note,
                newFoodName = newFoodName,
                newMealType = newMealType,
                newEntryDate = newEntryDate,
                newUnitPricePoisha = newUnitPricePoisha
            )
        }
    }

    fun deleteExtraFoodEntry(
        entry: ExtraFoodEntry,
        onDone: () -> Unit = {}
    ) {
        launchAction(
            "Extra food entry deleted (${entry.foodName})",
            onDone
        ) {
            adminRepo.deleteExtraFoodEntryAdmin(entry)
        }
    }

    fun reviewAbsenceRequest(
        request: AbsenceRequest,
        approve: Boolean,
        settings: MessSettings,
        customers: List<CustomerProfile>,
        packages: List<MealPackage>
    ) {
        val cust = customers.firstOrNull { it.id == request.customerId }
        val pkgPrice = cust?.packagePricePoisha ?: 380000L
        val mealsPerDay = cust?.effectiveMealsPerDay(packages) ?: 3
        val fixedDed = cust?.absenceDeductionPerDayPoisha
        launchAction(if (approve) "Absence approved" else "Absence rejected") {
            adminRepo.reviewAbsenceRequestAdmin(
                request = request,
                approve = approve,
                settings = settings,
                customerPackagePricePoisha = pkgPrice,
                mealsPerDay = mealsPerDay,
                fixedAbsenceDeductionPerDayPoisha = fixedDed
            )
        }
    }

    fun submitAbsenceOnBehalf(
        customer: CustomerProfile,
        startDate: String,
        endDate: String,
        daysCount: Long,
        absenceType: String,
        mealsSkippedCount: Long,
        reason: String?,
        settings: MessSettings,
        packages: List<MealPackage>,
        onDone: () -> Unit
    ) {
        val mealsPerDay = customer.effectiveMealsPerDay(packages)
        launchAction("Absence recorded & approved for ${customer.fullName}", onDone) {
            adminRepo.submitAbsenceOnBehalfAdmin(
                customer = customer,
                startDate = startDate,
                endDate = endDate,
                daysCount = daysCount,
                absenceType = absenceType,
                mealsSkippedCount = mealsSkippedCount,
                reason = reason,
                settings = settings,
                mealsPerDay = mealsPerDay
            )
        }
    }

    fun updateAbsenceRequest(
        existing: AbsenceRequest,
        startDate: String,
        endDate: String,
        daysCount: Long,
        absenceType: String,
        mealsSkippedCount: Long,
        reason: String?,
        status: String,
        settings: MessSettings,
        customers: List<CustomerProfile>,
        packages: List<MealPackage>,
        onDone: () -> Unit
    ) {
        val cust = customers.firstOrNull { it.id == existing.customerId }
        val pkgPrice = cust?.packagePricePoisha ?: 380000L
        val mealsPerDay = cust?.effectiveMealsPerDay(packages) ?: 3
        val fixedDed = cust?.absenceDeductionPerDayPoisha
        launchAction("Absence updated for ${existing.customerName}", onDone) {
            adminRepo.updateAbsenceRequestAdmin(
                existing = existing,
                startDate = startDate,
                endDate = endDate,
                daysCount = daysCount,
                absenceType = absenceType,
                mealsSkippedCount = mealsSkippedCount,
                reason = reason,
                status = status,
                settings = settings,
                customerPackagePricePoisha = pkgPrice,
                mealsPerDay = mealsPerDay,
                fixedAbsenceDeductionPerDayPoisha = fixedDed
            )
        }
    }

    fun recordDirectPayment(
        customer: CustomerProfile,
        billingMonth: String,
        amountPoisha: Long,
        paymentMethod: String,
        paymentType: String,
        transactionRef: String?,
        paymentDate: String,
        notes: String?,
        senderNumber: String? = null,
        senderAccount: String? = null,
        onDone: () -> Unit
    ) {
        launchAction("Payment recorded & verified", onDone) {
            adminRepo.recordDirectPaymentAdmin(
                customer = customer,
                billingMonth = billingMonth,
                amountPoisha = amountPoisha,
                paymentMethod = paymentMethod,
                paymentType = paymentType,
                transactionRef = transactionRef,
                paymentDate = paymentDate,
                notes = notes,
                senderNumber = senderNumber,
                senderAccount = senderAccount
            )
        }
    }

    fun savePaymentAccounts(
        config: PaymentAccountsConfig,
        onDone: () -> Unit = {}
    ) {
        launchAction("Payment accounts updated", onDone) {
            adminRepo.savePaymentAccountsAdmin(config = config, isRootOwner = isRootOwner)
        }
    }

    fun updateOwnStaffProfile(
        fullName: String,
        personalPhone: String,
        onDone: () -> Unit = {}
    ) {
        launchAction("Profile updated", onDone) {
            adminRepo.updateOwnStaffProfileAdmin(fullName = fullName, personalPhone = personalPhone)
        }
    }

    fun updateOwnStaffProfilePhoto(
        context: Context,
        imageUri: Uri,
        onDone: () -> Unit = {}
    ) {
        if (_isUploadingStaffPhoto.value || _isBusy.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isUploadingStaffPhoto.value = true
            val res = try {
                val bytes = ProfileImageHelper.compressProfileImage(appContext, imageUri)
                val upload = messRepo.uploadOwnStaffProfilePhoto(bytes).getOrThrow()
                adminRepo.updateOwnStaffProfilePhotoAdmin(upload.secureUrl, upload.publicId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            _isUploadingStaffPhoto.value = false
            res.onSuccess {
                _actionMessage.value = "Profile photo updated"
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to update profile photo"
            }
        }
    }

    fun saveAdminRegistrationPin(
        rawPin: String,
        onDone: () -> Unit = {}
    ) {
        launchAction("Admin Registration PIN saved", onDone) {
            adminRepo.saveAdminRegistrationPinAdmin(rawPin = rawPin, isRootOwner = isRootOwner)
        }
    }

    fun reviewAdminRegistrationRequest(
        request: AdminRegistrationRequest,
        approve: Boolean,
        rejectionReason: String? = null,
        onDone: () -> Unit = {}
    ) {
        val msg = if (approve) "Admin access approved for ${request.fullName}" else "Admin request rejected"
        launchAction(msg, onDone) {
            adminRepo.reviewAdminRegistrationRequestAdmin(
                request = request,
                approve = approve,
                rejectionReason = rejectionReason
            )
        }
    }

    fun verifyOrRejectPayment(payment: PaymentRecord, verify: Boolean) {
        launchAction(if (verify) "Payment verified" else "Payment rejected") {
            adminRepo.verifyOrRejectPaymentAdmin(payment, verify)
        }
    }

    fun addSecurityDeposit(
        customer: CustomerProfile,
        amountPoisha: Long,
        paymentMethod: String,
        senderOrAccount: String?,
        paymentDate: String,
        notes: String?,
        onDone: () -> Unit = {}
    ) {
        launchAction(
            "Added ${BillingCalculator.formatBdt(amountPoisha)} deposit for ${customer.fullName}",
            onDone
        ) {
            adminRepo.addSecurityDepositAdmin(
                customer = customer,
                amountPoisha = amountPoisha,
                paymentMethod = paymentMethod,
                senderOrAccount = senderOrAccount,
                paymentDate = paymentDate,
                notes = notes
            )
        }
    }

    fun updatePayment(
        payment: PaymentRecord,
        amountPoisha: Long,
        paymentDate: String,
        billingMonth: String,
        paymentMethod: String,
        paymentType: String,
        senderOrAccount: String?,
        notes: String?,
        status: String,
        onDone: () -> Unit = {}
    ) {
        launchAction("Payment updated for ${payment.customerName}", onDone) {
            adminRepo.updatePaymentAdmin(
                payment = payment,
                amountPoisha = amountPoisha,
                paymentDate = paymentDate,
                billingMonth = billingMonth,
                paymentMethod = paymentMethod,
                paymentType = paymentType,
                senderOrAccount = senderOrAccount,
                notes = notes,
                status = status
            )
        }
    }

    fun reviewNameChangeRequest(
        request: NameChangeRequest,
        approve: Boolean,
        rejectionReason: String? = null,
        onDone: () -> Unit = {}
    ) {
        launchAction(
            if (approve) "Name updated to ${request.requestedName}" else "Name change request rejected",
            onDone
        ) {
            adminRepo.reviewNameChangeRequestAdmin(request, approve, rejectionReason)
        }
    }

    fun updateSettings(
        messName: String,
        address: String,
        phone: String,
        absenceMode: String,
        defaultDaysInMonth: Long,
        contactOwnerName: String = "",
        selectedContactAdminUid: String = "",
        selectedContactAdminName: String = "",
        selectedContactAdminRole: String = "",
        selectedContactAdminPhone: String = "",
        onResult: (Result<String>) -> Unit = {}
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = adminRepo.updateSettingsAdmin(
                messName = messName,
                address = address,
                phone = phone,
                absenceMode = absenceMode,
                defaultDaysInMonth = defaultDaysInMonth,
                contactOwnerName = contactOwnerName,
                selectedContactAdminUid = selectedContactAdminUid,
                selectedContactAdminName = selectedContactAdminName,
                selectedContactAdminRole = selectedContactAdminRole,
                selectedContactAdminPhone = selectedContactAdminPhone
            )
            _isBusy.value = false
            res.onSuccess { summary ->
                _actionMessage.value = summary
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save settings"
            }
            onResult(res)
        }
    }

    fun updateContactAdminSetting(
        option: ContactAdminOption,
        isRootOwner: Boolean,
        onResult: (Result<String>) -> Unit = {}
    ) {
        if (!isRootOwner || _isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = adminRepo.updateContactAdminSettingAdmin(
                selectedContactAdminUid = option.uid,
                selectedContactAdminName = option.name,
                selectedContactAdminRole = option.roleLabel.ifBlank { "Admin" },
                selectedContactAdminPhone = option.phone
            )
            _isBusy.value = false
            res.onSuccess { summary ->
                _actionMessage.value = summary
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to update contact admin"
            }
            onResult(res)
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            messRepo.markNotificationRead(id)
        }
    }

    fun dismissNotification(id: String) {
        viewModelScope.launch {
            messRepo.dismissNotification(id, currentUserId)
        }
    }

    fun clearNotifications(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val res = messRepo.clearNotificationsForUser(ids, currentUserId)
            res.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to clear notifications"
            }
        }
    }

    fun restoreNotification(id: String) {
        viewModelScope.launch {
            messRepo.restoreNotification(id, currentUserId)
        }
    }

    private fun launchAction(
        successMsg: String,
        onDone: (() -> Unit)? = null,
        block: suspend () -> Result<Unit>
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = block()
            _isBusy.value = false
            res.onSuccess {
                _actionMessage.value = successMsg
                onDone?.invoke()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Operation failed"
            }
        }
    }
}
