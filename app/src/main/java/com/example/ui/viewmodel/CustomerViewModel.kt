package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AbsenceRequest
import com.example.data.model.AppNotification
import com.example.data.model.BillingCycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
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
import com.example.data.model.SecurityDeposit
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.mergeRecentCustomItems
import com.example.data.repository.MessRepository
import com.example.util.BillingCalculator
import com.example.util.PhoneUtils
import com.example.util.ProfileImageHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CustomerDashboardData(
    val userAccount: UserAccount? = null,
    val customer: CustomerProfile? = null,
    val packages: List<MealPackage> = emptyList(),
    val menus: List<DailyMenuItem> = emptyList(),
    val extraFoodItems: List<ExtraFoodItem> = emptyList(),
    val recentCustomItems: List<RecentCustomItem> = emptyList(),
    val extraFoodEntries: List<ExtraFoodEntry> = emptyList(),
    val dailyBills: List<DailyBill> = emptyList(),
    val absenceRequests: List<AbsenceRequest> = emptyList(),
    val nameChangeRequests: List<NameChangeRequest> = emptyList(),
    val billingCycles: List<BillingCycle> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val securityDeposits: List<SecurityDeposit> = emptyList(),
    val refunds: List<RefundRecord> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val settings: MessSettings = MessSettings(),
    val paymentAccounts: PaymentAccountsConfig = PaymentAccountsConfig(),
    val selectedMonth: String = BillingCalculator.currentBillingMonth(),
    val dashboardPeriod: DashboardPeriod? = null,
    val referenceTodayDate: String = BillingCalculator.todayDate()
) {
    val effectiveRecentCustomItems: List<RecentCustomItem> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val custUid = customer?.userId.orEmpty()
        val custId = customer?.id.orEmpty().ifBlank { custUid }
        mergeRecentCustomItems(
            storedItems = recentCustomItems,
            extraFoodEntries = extraFoodEntries,
            dailyBills = dailyBills,
            targetCustomerUid = custUid,
            targetCustomerId = custId
        )
    }

    val isDailyItemizedCustomer: Boolean
        get() = customer?.isDailyItemized() == true
    val securityDeposit: SecurityDeposit?
        get() = securityDeposits.firstOrNull()

    val isMembershipClosed: Boolean
        get() = customer?.status == "closed"

    val currentReferenceToday: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        referenceTodayDate.takeIf { BillingCalculator.isValidIsoDate(it) } ?: BillingCalculator.todayDate()
    }

    val currentReferenceMonth: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        currentReferenceToday.take(7)
    }

    val resolvedDashboardPeriod: DashboardPeriod
        get() = dashboardPeriod
            ?: DashboardPeriod.SelectedMonth.fromBillingMonth(selectedMonth)
            ?: DashboardPeriod.AllTime

    val isAllTimeSelected: Boolean
        get() = resolvedDashboardPeriod is DashboardPeriod.AllTime

    val activeSelectedMonth: String
        get() = (resolvedDashboardPeriod as? DashboardPeriod.SelectedMonth)?.billingMonth ?: selectedMonth

    val customerMinimumStartMonth: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val cust = customer ?: return@lazy currentReferenceMonth
        val custStart = BillingCalculator.effectiveStartMonth(cust)
        val systemFloor = BillingCalculator.resolveAccountingStartMonth(
            settingsStartMonth = settings.accountingStartMonth,
            billingCycles = billingCycles,
            payments = payments,
            extraFoodEntries = extraFoodEntries,
            absenceRequests = absenceRequests,
            currentMonth = currentReferenceMonth,
            dailyBills = dailyBills
        )
        maxOf(custStart, systemFloor)
    }

    val availableMonths: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val cust = customer ?: return@lazy listOf(currentReferenceMonth)
        val startFloor = customerMinimumStartMonth
        if (startFloor > currentReferenceMonth) {
            return@lazy emptyList()
        }
        val maxEnd = if (cust.status == "closed" && BillingCalculator.isValidIsoDate(cust.leavingDate)) {
            minOf(currentReferenceMonth, maxOf(startFloor, cust.leavingDate.take(7)))
        } else {
            currentReferenceMonth
        }
        val dataMonths = buildList {
            addAll(billingCycles.map { it.billingMonth })
            addAll(payments.map { it.billingMonth })
            addAll(extraFoodEntries.map { it.billingMonth })
            addAll(dailyBills.filter { it.status != "deleted" }.map { it.billingMonth })
            addAll(absenceRequests.map { it.billingMonth })
        }.filter { BillingCalculator.isValidBillingMonth(it) && it in startFloor..maxEnd }
        BillingCalculator.customerActiveMonths(
            customer = cust,
            extraMonths = dataMonths,
            referenceMonth = maxEnd,
            minimumBillingMonth = startFloor,
            maximumBillingMonth = maxEnd
        )
    }

    val monthlyStatements: Map<String, BillingCalculator.CustomerMonthSummary> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val cust = customer ?: return@lazy emptyMap()
        val mealsPerDay = cust.effectiveMealsPerDay(packages)
        val startFloor = customerMinimumStartMonth
        val maxEnd = availableMonths.firstOrNull() ?: currentReferenceMonth
        BillingCalculator.computeCustomerMonthlyStatements(
            customer = cust,
            extraFoodEntries = extraFoodEntries,
            absenceRequests = absenceRequests,
            payments = payments,
            billingCycles = billingCycles,
            daysInMonthBase = settings.defaultDaysInMonth.toInt(),
            mealsPerDay = mealsPerDay,
            absenceMode = settings.absenceMode,
            referenceTodayDate = currentReferenceToday,
            referenceMonth = maxEnd,
            minimumBillingMonth = startFloor,
            maximumBillingMonth = maxEnd,
            dailyBills = dailyBills
        )
    }

    val allTimeOverview: BillingCalculator.CustomerAllTimeOverview? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val cust = customer ?: return@lazy null
        BillingCalculator.computeCustomerAllTimeOverview(
            customer = cust,
            statements = monthlyStatements,
            extraFoodEntries = extraFoodEntries,
            referenceTodayDate = currentReferenceToday,
            dailyBills = dailyBills
        )
    }

    val currentMonthSummary: BillingCalculator.CustomerMonthSummary? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        monthlyStatements[currentReferenceMonth] ?: customer?.let { cust ->
            val stored = billingCycles.firstOrNull { it.billingMonth == currentReferenceMonth }
            val mealsPerDay = cust.effectiveMealsPerDay(packages)
            BillingCalculator.computeCustomerMonthSummary(
                customer = cust,
                billingMonth = currentReferenceMonth,
                extraFoodEntries = extraFoodEntries,
                absenceRequests = absenceRequests,
                payments = payments,
                storedBill = stored,
                daysInMonthBase = settings.defaultDaysInMonth.toInt(),
                mealsPerDay = mealsPerDay,
                absenceMode = settings.absenceMode,
                referenceTodayDate = currentReferenceToday,
                dailyBills = dailyBills
            )
        }
    }

    val activeMonthSummary: BillingCalculator.CustomerMonthSummary? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val targetMonth = activeSelectedMonth
        monthlyStatements[targetMonth] ?: customer?.let { cust ->
            val stored = billingCycles.firstOrNull { it.billingMonth == targetMonth }
            val mealsPerDay = cust.effectiveMealsPerDay(packages)
            BillingCalculator.computeCustomerMonthSummary(
                customer = cust,
                billingMonth = targetMonth,
                extraFoodEntries = extraFoodEntries,
                absenceRequests = absenceRequests,
                payments = payments,
                storedBill = stored,
                daysInMonthBase = settings.defaultDaysInMonth.toInt(),
                mealsPerDay = mealsPerDay,
                absenceMode = settings.absenceMode,
                referenceTodayDate = currentReferenceToday,
                dailyBills = dailyBills
            )
        }
    }

    val activeBillSummary: BillingCycle? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val cust = customer ?: return@lazy null
        val targetMonth = activeSelectedMonth
        val stored = billingCycles.firstOrNull { it.billingMonth == targetMonth }
        if (stored != null && stored.locked) return@lazy stored
        val summary = activeMonthSummary ?: return@lazy null
        BillingCycle(
            id = stored?.id ?: "${cust.id}_$targetMonth",
            userId = cust.userId,
            customerId = cust.id,
            customerName = cust.fullName,
            billingMonth = targetMonth,
            packageId = summary.packageId,
            packageName = summary.packageName,
            packagePricePoisha = summary.packagePricePoisha,
            absenceDeductionPoisha = summary.absenceDeductionPoisha,
            extraFoodTotalPoisha = summary.approvedExtraFoodPoisha,
            otherChargesPoisha = summary.otherChargesPoisha,
            creditsAppliedPoisha = summary.creditsAppliedPoisha,
            finalBillPoisha = summary.totalBillPoisha,
            totalPaidPoisha = summary.totalPaymentsReceivedPoisha,
            remainingDuePoisha = summary.remainingDuePoisha,
            advanceCreditPoisha = summary.advanceCreditPoisha,
            status = summary.status,
            locked = summary.locked,
            serviceDays = summary.serviceDays?.toLong(),
            daysInMonth = summary.daysInMonth?.toLong(),
            totalApprovedAbsenceDays = summary.totalApprovedAbsenceDays.toLong(),
            eligibleAbsenceDays = summary.eligibleAbsenceDays.toLong(),
            nonDeductibleAbsenceDays = summary.nonDeductibleAbsenceDays.toLong(),
            closureBill = summary.closureBill,
            billingType = summary.billingType.key,
            dailyBillsTotalPoisha = summary.dailyBillsPoisha
        )
    }

    val currentMonthDailyBills: List<DailyBill> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        dailyBills.filter { it.status != "deleted" && it.billingMonth == currentReferenceMonth }
    }

    val currentMonthDailyBillsPoisha: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        currentMonthDailyBills.sumOf { it.effectiveGrandTotalPoisha() }
    }

    val currentMonthDailyBillItemsCount: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        currentMonthDailyBills.sumOf { it.effectiveItemCount() }
    }

    val totalDailyBillItemsAllTimeCount: Long by lazy(LazyThreadSafetyMode.PUBLICATION) {
        dailyBills.filter { it.status != "deleted" }.sumOf { it.effectiveItemCount() }
    }

    val dailyLedger: BillingCalculator.DailyBillingLedger? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val cust = customer ?: return@lazy null
        BillingCalculator.computeDailyBillingLedger(
            customer = cust,
            extraFoodEntries = extraFoodEntries,
            absenceRequests = absenceRequests,
            payments = payments,
            mealsPerDay = cust.effectiveMealsPerDay(packages),
            daysInMonthBase = settings.defaultDaysInMonth.toInt(),
            referenceTodayDate = currentReferenceToday
        )
    }

    private val absenceWindowStartDate: String?
        get() = customer?.let { BillingCalculator.effectiveStartDate(it) }
            ?.takeIf { BillingCalculator.isValidIsoDate(it) }

    private val absenceWindowEndDate: String?
        get() = customer?.leavingDate
            ?.takeIf { customer.status == "closed" && BillingCalculator.isValidIsoDate(it) }

    fun approvedAbsenceDaysInMonth(billingMonth: String = currentReferenceMonth): Int =
        BillingCalculator.approvedAbsenceDaysCountInMonth(
            absenceRequests = absenceRequests,
            billingMonth = billingMonth,
            windowStartDate = absenceWindowStartDate,
            windowEndDate = absenceWindowEndDate
        )

    fun remainingAbsenceAllowanceInMonth(billingMonth: String = currentReferenceMonth): Int =
        BillingCalculator.remainingAbsenceAllowanceInMonth(
            absenceRequests = absenceRequests,
            billingMonth = billingMonth,
            windowStartDate = absenceWindowStartDate,
            windowEndDate = absenceWindowEndDate
        )

    val currentMonthApprovedAbsenceDays: Int
        get() = approvedAbsenceDaysInMonth(currentReferenceMonth)

    val currentMonthRemainingAbsenceDays: Int
        get() = remainingAbsenceAllowanceInMonth(currentReferenceMonth)

    val isMonthlyAbsenceLimitReached: Boolean
        get() = currentMonthRemainingAbsenceDays <= 0
}

class CustomerViewModel(
    private val repository: MessRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _dashboardPeriod = MutableStateFlow<DashboardPeriod>(
        DashboardPeriod.SelectedMonth.fromBillingMonth(BillingCalculator.currentBillingMonth())
            ?: DashboardPeriod.AllTime
    )
    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage = _actionMessage.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting = _isSubmitting.asStateFlow()

    private val _isUploadingPhoto = MutableStateFlow(false)
    val isUploadingPhoto = _isUploadingPhoto.asStateFlow()

    private val _photoUploadProgress = MutableStateFlow<Float?>(null)
    val photoUploadProgress = _photoUploadProgress.asStateFlow()

    private val _photoUploadError = MutableStateFlow<String?>(null)
    val photoUploadError = _photoUploadError.asStateFlow()

    private val _extraBillError = MutableStateFlow<String?>(null)
    val extraBillError = _extraBillError.asStateFlow()

    private val _dailyBillError = MutableStateFlow<String?>(null)
    val dailyBillError = _dailyBillError.asStateFlow()

    private val _selectedDailyBillPeriod = MutableStateFlow(BillingCalculator.currentBillingMonth())
    val selectedDailyBillPeriod = _selectedDailyBillPeriod.asStateFlow()

    private class TaggedStreamException(val source: String, cause: Throwable) : Exception(cause.message, cause)

    private fun <T> kotlinx.coroutines.flow.Flow<T>.tagSource(source: String): kotlinx.coroutines.flow.Flow<T> =
        catch { error ->
            if (error is CancellationException) throw error
            throw TaggedStreamException(source, error)
        }

    private val baseStream1 = combine(
        repository.observeUserAccount(currentUserId).tagSource("users/$currentUserId"),
        repository.observeCustomerByUserId(currentUserId).tagSource("customers"),
        repository.observePackages().tagSource("packages"),
        repository.observeMenus().tagSource("menus"),
        repository.observeExtraFoodItems().tagSource("extra_food_items")
    ) { user, cust, pkgs, menus, items ->
        listOf(user, cust, pkgs, menus, items)
    }

    private val baseStream2 = combine(
        repository.observeExtraFoodEntriesForUser(currentUserId).tagSource("extra_food_entries"),
        repository.observeAbsenceRequestsForUser(currentUserId).tagSource("absence_requests"),
        repository.observeBillingCyclesForUser(currentUserId).tagSource("billing_cycles"),
        repository.observePaymentsForUser(currentUserId).tagSource("payments"),
        repository.observeCustomerNotifications(currentUserId).tagSource("notifications")
    ) { entries, absences, bills, payments, notifications ->
        listOf(entries, absences, bills, payments, notifications)
    }

    private val baseStream3 = combine(
        repository.observeSecurityDepositsForUser(currentUserId).tagSource("security_deposits"),
        repository.observeRefundsForUser(currentUserId).tagSource("refunds"),
        repository.observeSettings().tagSource("settings/general"),
        _dashboardPeriod,
        repository.observeDailyBillsForUser(currentUserId).tagSource("daily_bills")
    ) { deposits, refunds, settings, period, dailyBills ->
        listOf(deposits, refunds, settings, period, dailyBills)
    }

    private val recentCustomItemsStream = repository.observeRecentCustomItems(currentUserId)
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }

    private val paymentAccountsStream = repository.observePaymentAccounts()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(PaymentAccountsConfig())
        }

    private val nameChangeRequestsStream = repository.observeNameChangeRequestsForUser(currentUserId)
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }

    private val extrasStream = combine(
        recentCustomItemsStream,
        paymentAccountsStream,
        nameChangeRequestsStream
    ) { recentItems, paymentAccounts, nameChangeRequests ->
        Triple(recentItems, paymentAccounts, nameChangeRequests)
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<UiState<CustomerDashboardData>> = combine(
        baseStream1,
        baseStream2,
        baseStream3,
        extrasStream
    ) { s1, s2, s3, extras ->
        val (recentItems, paymentAccounts, nameChangeRequests) = extras
        val cust = s1[1] as? CustomerProfile
        val requestedPeriod = s3[3] as DashboardPeriod
        val today = BillingCalculator.todayDate()
        val currentMonth = today.take(7)
        val settings = s3[2] as MessSettings
        val extraEntries = s2[0] as List<ExtraFoodEntry>
        val absences = s2[1] as List<AbsenceRequest>
        val bills = s2[2] as List<BillingCycle>
        val payments = s2[3] as List<PaymentRecord>
        val dailyBills = s3[4] as List<DailyBill>

        val systemFloor = BillingCalculator.resolveAccountingStartMonth(
            settingsStartMonth = settings.accountingStartMonth,
            billingCycles = bills,
            payments = payments,
            extraFoodEntries = extraEntries,
            absenceRequests = absences,
            currentMonth = currentMonth,
            dailyBills = dailyBills
        )
        val validMonths = if (cust != null) {
            val startFloor = maxOf(BillingCalculator.effectiveStartMonth(cust), systemFloor)
            if (startFloor > currentMonth) {
                listOf(currentMonth)
            } else {
                val maxEnd = if (cust.status == "closed" && BillingCalculator.isValidIsoDate(cust.leavingDate)) {
                    minOf(currentMonth, maxOf(startFloor, cust.leavingDate.take(7)))
                } else {
                    currentMonth
                }
                BillingCalculator.customerActiveMonths(
                    customer = cust,
                    extraMonths = dailyBills.filter { it.status != "deleted" }.map { it.billingMonth },
                    referenceMonth = maxEnd,
                    minimumBillingMonth = startFloor,
                    maximumBillingMonth = maxEnd
                )
            }
        } else {
            listOf(currentMonth)
        }
        val fallbackMonth = validMonths.firstOrNull() ?: currentMonth
        val resolvedPeriod = when (requestedPeriod) {
            is DashboardPeriod.AllTime -> DashboardPeriod.AllTime
            is DashboardPeriod.SelectedMonth -> {
                if (requestedPeriod.billingMonth in validMonths) {
                    requestedPeriod
                } else {
                    DashboardPeriod.SelectedMonth.fromBillingMonth(fallbackMonth) ?: requestedPeriod
                }
            }
        }
        val effectiveMonth = (resolvedPeriod as? DashboardPeriod.SelectedMonth)?.billingMonth ?: fallbackMonth

        CustomerDashboardData(
            userAccount = s1[0] as? UserAccount,
            customer = cust,
            packages = s1[2] as List<MealPackage>,
            menus = s1[3] as List<DailyMenuItem>,
            extraFoodItems = s1[4] as List<ExtraFoodItem>,
            recentCustomItems = recentItems,
            extraFoodEntries = extraEntries,
            dailyBills = dailyBills,
            absenceRequests = absences,
            nameChangeRequests = nameChangeRequests,
            billingCycles = bills,
            payments = payments,
            notifications = s2[4] as List<AppNotification>,
            securityDeposits = s3[0] as List<SecurityDeposit>,
            refunds = s3[1] as List<RefundRecord>,
            settings = settings,
            paymentAccounts = paymentAccounts,
            selectedMonth = effectiveMonth,
            dashboardPeriod = resolvedPeriod,
            referenceTodayDate = today
        )
    }
        .map<CustomerDashboardData, UiState<CustomerDashboardData>> { data ->
            // Pre-compute heavy ledger and monthly statements on Dispatchers.Default so Compose reads cached values in O(1)
            if (data.customer != null) {
                data.availableMonths
                data.allTimeOverview
                data.activeBillSummary
                data.dailyLedger
            }
            UiState.Success(data)
        }
        .flowOn(Dispatchers.Default)
        .catch { error ->
            val tagged = generateSequence(error) { it.cause }
                .filterIsInstance<TaggedStreamException>()
                .firstOrNull()
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            val baseMsg = rootError.message ?: "Failed to load customer data"
            emit(UiState.Error(if (tagged != null) "${tagged.source}: $baseMsg" else baseMsg))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val backfilledCustomerIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            uiState.collect { state ->
                val data = (state as? UiState.Success)?.data ?: return@collect
                val cust = data.customer ?: return@collect
                if (cust.id in backfilledCustomerIds) return@collect
                val hasDeposit = (data.securityDeposit?.originalAmountPoisha ?: cust.effectiveSecurityDepositPoisha()) >= 100L
                val isRejected = cust.normalizedStatus() == "rejected" || cust.depositRequestStatus == "rejected"
                val alreadyHasDepositPayment = data.payments.any {
                    it.id == "dep_init_${cust.id}" || it.paymentType == "security_deposit"
                }
                if (hasDeposit && !isRejected && !alreadyHasDepositPayment) {
                    backfilledCustomerIds.add(cust.id)
                    repository.ensureSecurityDepositPaymentBackfill(cust, data.securityDeposit)
                }
            }
        }
    }

    fun resubmitSecurityDepositRequest(
        context: Context,
        customer: CustomerProfile,
        chosenBillingType: BillingType,
        selectedPackage: MealPackage?,
        advanceAmountPoisha: Long,
        mealStartingDate: String,
        paymentMethod: String,
        transactionRef: String?,
        profileImageUri: Uri?,
        onDone: () -> Unit = {}
    ) {
        if (_isSubmitting.value || _isUploadingPhoto.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _photoUploadError.value = null
            _photoUploadProgress.value = if (profileImageUri != null) 0f else null
            _isSubmitting.value = true
            _isUploadingPhoto.value = profileImageUri != null
            val res = try {
                val compressedBytes = if (profileImageUri != null) {
                    ProfileImageHelper.compressProfileImage(appContext, profileImageUri)
                } else null
                val isBank = paymentMethod.equals("bank_transfer", ignoreCase = true)
                val isDigital = paymentMethod.trim().lowercase() != "cash"
                repository.resubmitSecurityDepositRequest(
                    customer = customer,
                    chosenBillingType = chosenBillingType,
                    selectedPackage = selectedPackage,
                    advanceAmountPoisha = advanceAmountPoisha,
                    mealStartingDate = mealStartingDate,
                    paymentMethod = paymentMethod,
                    transactionRef = transactionRef,
                    profileImageBytes = compressedBytes,
                    onProgress = { progress ->
                        _photoUploadProgress.value = progress
                    },
                    senderNumber = if (isDigital && !isBank) transactionRef else null,
                    senderAccount = if (isBank) transactionRef else null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            _photoUploadProgress.value = null
            _isUploadingPhoto.value = false
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) {
                    "নতুন জামানতের আবেদন পর্যালোচনার জন্য পাঠানো হয়েছে"
                } else {
                    "New Security Deposit request submitted for Admin review"
                }
                onDone()
            }.onFailure { err ->
                val friendly = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (currentIsBangla) {
                        "জামানতের আবেদন পুনরায় পাঠানো যায়নি। আবার চেষ্টা করুন।"
                    } else {
                        "Failed to re-submit Security Deposit request. Please try again."
                    }
                _photoUploadError.value = friendly
                _actionMessage.value = friendly
            }
        }
    }

    fun selectMonth(month: String) {
        DashboardPeriod.SelectedMonth.fromBillingMonth(month)?.let {
            _dashboardPeriod.value = it
        }
    }

    fun selectAllTime() {
        _dashboardPeriod.value = DashboardPeriod.AllTime
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun clearExtraBillError() {
        _extraBillError.value = null
    }

    fun clearDailyBillError() {
        _dailyBillError.value = null
    }

    fun selectDailyBillPeriod(period: String) {
        if (period == "show_all" || BillingCalculator.isValidBillingMonth(period)) {
            _selectedDailyBillPeriod.value = period
        }
    }

    fun clearPhotoUploadError() {
        _photoUploadError.value = null
    }

    fun toggleLanguage(bangla: Boolean) {
        viewModelScope.launch {
            repository.updateLanguage(currentUserId, if (bangla) "bn" else "en")
        }
    }

    private val currentIsBangla: Boolean
        get() = (uiState.value as? UiState.Success)?.data?.userAccount?.language != "en"

    fun syncLinkedAccount(user: FirebaseUser, preferredFullName: String? = null) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.syncLinkedAuthProfile(user, preferredFullName)
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) "সাইন-ইন পদ্ধতি যুক্ত হয়েছে" else "Sign-in method linked"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: if (currentIsBangla) "প্রোফাইল সিঙ্ক করতে ব্যর্থ হয়েছে" else "Failed to sync linked profile"
            }
        }
    }

    fun updateContact(customerId: String, fullName: String, phone: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.updateOwnCustomerContact(customerId, fullName, phone)
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) "প্রোফাইল আপডেট হয়েছে" else "Profile updated"
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: if (currentIsBangla) "প্রোফাইল আপডেট করতে ব্যর্থ হয়েছে" else "Failed to update profile"
            }
        }
    }

    fun submitExtraFood(
        customer: CustomerProfile,
        entryDate: String,
        mealType: String,
        item: ExtraFoodItem,
        quantity: Long,
        note: String?,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.submitExtraFoodEntry(
                customer = customer,
                entryDate = entryDate,
                mealType = mealType,
                item = item,
                quantity = quantity,
                note = note
            )
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) {
                    "আপনার অতিরিক্ত খাবার বিলে ${quantity}x ${item.nameBn.ifBlank { item.name }} যোগ হয়েছে"
                } else {
                    "Added ${quantity}x ${item.name} to your extra food bill"
                }
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: if (currentIsBangla) "অতিরিক্ত খাবার যোগ করতে ব্যর্থ হয়েছে" else "Failed to submit extra food"
            }
        }
    }

    fun submitExtraFoodBatch(
        customer: CustomerProfile,
        entryDate: String,
        mealType: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        submissionGroupId: String,
        onDone: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _extraBillError.value = null
            _isSubmitting.value = true
            val res = repository.submitExtraFoodBatch(
                customer = customer,
                entryDate = entryDate,
                mealType = mealType,
                items = items,
                note = note,
                submissionGroupId = submissionGroupId
            )
            _isSubmitting.value = false
            res.onSuccess {
                val totalPoisha = items.sumOf { it.totalPricePoisha }
                _actionMessage.value = if (currentIsBangla) {
                    "${items.size}টি আইটেম (${BillingCalculator.formatBdt(totalPoisha)}) অতিরিক্ত খাবার বিলে যোগ হয়েছে"
                } else {
                    "Added ${items.size} item(s) (${BillingCalculator.formatBdt(totalPoisha)}) to your extra food bill"
                }
                onDone()
            }.onFailure { err ->
                _extraBillError.value = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (currentIsBangla) {
                        "অতিরিক্ত খাবার যোগ করা যায়নি। অনুগ্রহ করে ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                    } else {
                        "Failed to add extra food item. Please check your connection and try again."
                    }
            }
        }
    }

    fun selectInitialBillingType(
        customer: CustomerProfile,
        billingType: BillingType,
        onDone: () -> Unit = {}
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.selectInitialBillingType(customer, billingType)
            _isSubmitting.value = false
            res.onSuccess {
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: if (currentIsBangla) {
                    "বিলিং পদ্ধতি সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।"
                } else {
                    "Could not save billing method. Please try again."
                }
            }
        }
    }

    fun submitDailyBill(
        customer: CustomerProfile,
        billDate: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        submissionToken: String,
        mealType: String = "breakfast",
        onDone: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _dailyBillError.value = null
            _isSubmitting.value = true
            val res = repository.submitDailyBill(
                customer = customer,
                billDate = billDate,
                items = items,
                note = note,
                mealType = mealType,
                submissionToken = submissionToken
            )
            _isSubmitting.value = false
            res.onSuccess {
                val totalPoisha = items.sumOf { it.totalPricePoisha }
                _actionMessage.value = if (currentIsBangla) {
                    "${items.size}টি খাবারের আইটেম (${BillingCalculator.formatBdt(totalPoisha)}) দৈনিক বিলে যোগ হয়েছে"
                } else {
                    "Added ${items.size} item(s) (${BillingCalculator.formatBdt(totalPoisha)}) to your Daily Bill"
                }
                onDone()
            }.onFailure { err ->
                _dailyBillError.value = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (currentIsBangla) {
                        "দৈনিক বিল সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।"
                    } else {
                        "Failed to save daily bill. Please check your connection and try again."
                    }
            }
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
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _dailyBillError.value = null
            _isSubmitting.value = true
            val res = repository.updateDailyBill(
                customer = customer,
                bill = bill,
                billDate = billDate,
                items = items,
                note = note,
                mealType = mealType
            )
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) {
                    "দৈনিক বিল আপডেট হয়েছে"
                } else {
                    "Daily bill updated"
                }
                onDone()
            }.onFailure { err ->
                _dailyBillError.value = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (currentIsBangla) {
                        "দৈনিক বিল আপডেট করা যায়নি।"
                    } else {
                        "Failed to update daily bill."
                    }
            }
        }
    }

    fun deleteDailyBill(
        customer: CustomerProfile,
        bill: DailyBill,
        onDone: () -> Unit = {}
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _dailyBillError.value = null
            _isSubmitting.value = true
            val res = repository.deleteDailyBill(customer = customer, bill = bill)
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) {
                    "দৈনিক বিল এন্ট্রি মুছে ফেলা হয়েছে"
                } else {
                    "Daily bill entry deleted"
                }
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (currentIsBangla) {
                        "দৈনিক বিল মুছে ফেলা যায়নি।"
                    } else {
                        "Failed to delete daily bill entry."
                    }
            }
        }
    }

    fun submitInitialAdvanceSetup(
        context: Context,
        customer: CustomerProfile,
        selectedPackage: MealPackage?,
        advanceAmountPoisha: Long,
        mealStartingDate: String,
        paymentMethod: String,
        transactionRef: String?,
        profileImageUri: Uri,
        onDone: () -> Unit = {}
    ) {
        if (_isSubmitting.value || _isUploadingPhoto.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _photoUploadError.value = null
            _photoUploadProgress.value = 0f
            _isSubmitting.value = true
            _isUploadingPhoto.value = true
            val res = try {
                val compressedBytes = ProfileImageHelper.compressProfileImage(appContext, profileImageUri)
                val isBank = paymentMethod.equals("bank_transfer", ignoreCase = true)
                val isDigital = paymentMethod.trim().lowercase() != "cash"
                repository.submitInitialAdvanceSetup(
                    customer = customer,
                    selectedPackage = selectedPackage,
                    advanceAmountPoisha = advanceAmountPoisha,
                    mealStartingDate = mealStartingDate,
                    paymentMethod = paymentMethod,
                    transactionRef = transactionRef,
                    profileImageBytes = compressedBytes,
                    onProgress = { progress ->
                        _photoUploadProgress.value = progress
                    },
                    senderNumber = if (isDigital && !isBank) transactionRef else null,
                    senderAccount = if (isBank) transactionRef else null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            _photoUploadProgress.value = null
            _isUploadingPhoto.value = false
            _isSubmitting.value = false
            res.onSuccess {
                val formattedStart = BillingCalculator.formatDisplayDate(mealStartingDate)
                val isDaily = customer.effectiveBillingType() == BillingType.DAILY_ITEMIZED
                _actionMessage.value = if (isDaily) {
                    if (currentIsBangla) {
                        "প্রোফাইল ছবি, জামানত (${BillingCalculator.formatBdt(advanceAmountPoisha)}) ও শুরুর তারিখ ($formattedStart) সংরক্ষিত হয়েছে"
                    } else {
                        "Profile photo, Security Deposit (${BillingCalculator.formatBdt(advanceAmountPoisha)}) & start date ($formattedStart) saved"
                    }
                } else {
                    val pkgNameBn = selectedPackage?.nameBn?.ifBlank { selectedPackage.name }.orEmpty()
                    val pkgNameEn = selectedPackage?.name.orEmpty()
                    if (currentIsBangla) {
                        "$pkgNameBn, প্রোফাইল ছবি, জামানত (${BillingCalculator.formatBdt(advanceAmountPoisha)}) ও মিল শুরুর তারিখ ($formattedStart) সংরক্ষিত হয়েছে"
                    } else {
                        "$pkgNameEn, profile photo, Security Deposit (${BillingCalculator.formatBdt(advanceAmountPoisha)}) & meal start ($formattedStart) saved"
                    }
                }
                onDone()
            }.onFailure { err ->
                val friendly = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (currentIsBangla) {
                        "ছবি আপলোড বা তথ্য সংরক্ষণ ব্যর্থ হয়েছে। সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                    } else {
                        "Failed to upload photo or save setup. Please check your connection and try again."
                    }
                _photoUploadError.value = friendly
                _actionMessage.value = friendly
            }
        }
    }

    fun updateProfilePhoto(
        context: Context,
        customer: CustomerProfile,
        imageUri: Uri,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (_isUploadingPhoto.value || _isSubmitting.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _photoUploadError.value = null
            _photoUploadProgress.value = 0f
            _isUploadingPhoto.value = true
            val res = try {
                val compressedBytes = ProfileImageHelper.compressProfileImage(appContext, imageUri)
                repository.updateCustomerProfilePicture(
                    customer = customer,
                    profileImageBytes = compressedBytes,
                    onProgress = { progress ->
                        _photoUploadProgress.value = progress
                    }
                ).map { }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            _photoUploadProgress.value = null
            _isUploadingPhoto.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) "প্রোফাইল ছবি আপডেট হয়েছে" else "Profile photo updated"
            }.onFailure { err ->
                val friendly = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: if (currentIsBangla) {
                        "ছবি আপডেট ব্যর্থ হয়েছে। আপনার পূর্বের ছবি অপরিবর্তিত রয়েছে।"
                    } else {
                        "Failed to update profile photo. Your previous photo has been kept."
                    }
                _photoUploadError.value = friendly
                _actionMessage.value = friendly
            }
            onResult(res)
        }
    }

    fun submitAbsence(
        customer: CustomerProfile,
        startDate: String,
        endDate: String,
        daysCount: Long,
        absenceType: String,
        mealsSkippedCount: Long,
        reason: String?,
        onDone: () -> Unit
    ) {
        if (_isSubmitting.value) return
        val currentAbsences = (uiState.value as? UiState.Success)?.data?.absenceRequests.orEmpty()
        val windowStart = BillingCalculator.effectiveStartDate(customer)
            .takeIf { BillingCalculator.isValidIsoDate(it) }
        val windowEnd = customer.leavingDate
            .takeIf { customer.status == "closed" && BillingCalculator.isValidIsoDate(it) }
        val allowanceCheck = BillingCalculator.validateAbsenceRequestAllowance(
            absenceRequests = currentAbsences,
            startDate = startDate,
            endDate = endDate,
            daysCount = daysCount.toInt(),
            isBangla = currentIsBangla,
            windowStartDate = windowStart,
            windowEndDate = windowEnd
        )
        allowanceCheck.exceptionOrNull()?.let { err ->
            _actionMessage.value = err.localizedMessage ?: BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN
            return
        }
        viewModelScope.launch {
            if (_isSubmitting.value) return@launch
            _isSubmitting.value = true
            val res = repository.submitAbsenceRequest(
                customer = customer,
                startDate = startDate,
                endDate = endDate,
                daysCount = daysCount,
                absenceType = absenceType,
                mealsSkippedCount = mealsSkippedCount,
                reason = reason
            )
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) "অনুপস্থিতির আবেদন যাচাইয়ের জন্য পাঠানো হয়েছে" else "Absence request submitted for review"
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: if (currentIsBangla) "অনুপস্থিতির আবেদন পাঠাতে ব্যর্থ হয়েছে" else "Failed to submit absence request"
            }
        }
    }

    fun submitAdditionalSecurityDeposit(
        customer: CustomerProfile,
        amountPoisha: Long,
        paymentMethod: String,
        senderOrAccount: String?,
        paymentDate: String,
        notes: String?,
        onDone: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.submitAdditionalSecurityDeposit(
                customer = customer,
                amountPoisha = amountPoisha,
                paymentMethod = paymentMethod,
                senderOrAccount = senderOrAccount,
                paymentDate = paymentDate,
                notes = notes
            )
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) {
                    "অতিরিক্ত জামানতের (${BillingCalculator.formatBdt(amountPoisha)}) অনুরোধ পাঠানো হয়েছে"
                } else {
                    "Additional deposit request (${BillingCalculator.formatBdt(amountPoisha)}) submitted for approval"
                }
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: if (currentIsBangla) {
                    "অতিরিক্ত জামানতের অনুরোধ পাঠানো যায়নি"
                } else {
                    "Failed to submit additional deposit request"
                }
            }
        }
    }

    fun submitNameChangeRequest(
        customer: CustomerProfile,
        requestedName: String,
        reason: String?,
        onDone: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.submitNameChangeRequest(
                customer = customer,
                requestedName = requestedName,
                reason = reason
            )
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) {
                    "নাম পরিবর্তনের অনুরোধ অ্যাডমিনের কাছে পাঠানো হয়েছে"
                } else {
                    "Name change request sent to Admin for approval"
                }
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: if (currentIsBangla) {
                    "নাম পরিবর্তনের অনুরোধ পাঠানো যায়নি"
                } else {
                    "Failed to submit name change request"
                }
            }
        }
    }

    fun submitPaymentRequest(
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
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.submitPaymentConfirmationRequest(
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
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (currentIsBangla) "পেমেন্ট নিশ্চিতকরণের অনুরোধ পাঠানো হয়েছে" else "Payment confirmation request submitted"
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: if (currentIsBangla) "পেমেন্ট অনুরোধ পাঠাতে ব্যর্থ হয়েছে" else "Failed to submit payment request"
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    fun dismissNotification(id: String) {
        viewModelScope.launch {
            repository.dismissNotification(id, currentUserId)
        }
    }

    fun clearNotifications(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val res = repository.clearNotificationsForUser(ids, currentUserId)
            res.onFailure { err ->
                _actionMessage.value = err.localizedMessage
                    ?: if (currentIsBangla) "বিজ্ঞপ্তি মুছে ফেলা যায়নি" else "Failed to clear notifications"
            }
        }
    }

    fun restoreNotification(id: String) {
        viewModelScope.launch {
            repository.restoreNotification(id, currentUserId)
        }
    }

    fun changePhoneNumber(
        currentPassword: String,
        newRawPhone: String,
        isBangla: Boolean,
        onDone: () -> Unit
    ) {
        val user = Firebase.auth.currentUser ?: run {
            _actionMessage.value = if (isBangla) "অনুগ্রহ করে পুনরায় লগইন করুন" else "Please log in again"
            return
        }
        val formatted = PhoneUtils.formatBangladeshPhoneNumber(newRawPhone) ?: run {
            _actionMessage.value = if (isBangla) "অবৈধ মোবাইল নম্বর। ১১ ডিজিট বা +880 দিয়ে লিখুন।" else "Invalid phone number. Use 11 digits or +880 format."
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            val res = repository.changeCustomerPhoneNumber(
                user = user,
                currentPassword = currentPassword,
                newE164Phone = formatted,
                isBangla = isBangla
            )
            _isSubmitting.value = false
            res.onSuccess {
                _actionMessage.value = if (isBangla) "মোবাইল নম্বর সফলভাবে পরিবর্তন করা হয়েছে" else "Phone number updated successfully"
                onDone()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to update phone number"
            }
        }
    }
}
