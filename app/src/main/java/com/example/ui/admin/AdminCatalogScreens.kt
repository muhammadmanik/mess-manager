package com.example.ui.admin

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.CustomerStatus
import com.example.data.model.DailyMenuItem
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.ExtraFoodItem
import com.example.data.model.MealPackage
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MessCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.WarningLight
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.AdminViewModel
import com.example.util.BillingCalculator
import com.example.util.CustomerCodeUtils
import com.example.util.MessLabels
import com.example.util.tr

@Composable
fun AdminCustomersScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel? = null,
    onOpenCustomerDetail: (String) -> Unit,
    onSelectMonth: (String) -> Unit = { viewModel?.selectDashboardMonth(it) },
    onReturnToCurrentMonth: () -> Unit = { viewModel?.selectCurrentMonth() },
    onSelectAllTime: () -> Unit = { viewModel?.selectAllTime() },
    showInlineAllTimeButton: Boolean = false,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    var search by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf(CustomerStatus.FILTER_ALL) }
    var billingTypeFilter by rememberSaveable { mutableStateOf(BillingType.FILTER_ALL) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var rejectingDepositCustomer by remember { mutableStateOf<CustomerProfile?>(null) }
    var processingCustomerId by remember { mutableStateOf<String?>(null) }
    var processingAction by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isBusy) {
        if (!isBusy) {
            processingCustomerId = null
            processingAction = null
        }
    }

    val activeMonth = data.activeSelectedMonth
    val isAllTime = data.isAllTimeSelected
    val periodCustomers = remember(
        data.customersForActivePeriod,
        data.allTimeEligibleCustomers,
        data.customers,
        data.securityDeposits,
        data.payments,
        isAllTime,
        activeMonth,
        data.currentReferenceMonth
    ) {
        val base = data.customersForActivePeriod
        val allTimeEligibleIds = data.allTimeEligibleCustomers.mapTo(HashSet()) { it.id }
        val alwaysVisible = data.customers.filter { cust ->
            val st = cust.normalizedStatus()
            st == CustomerStatus.PENDING.key ||
                st == CustomerStatus.REJECTED.key ||
                data.hasPendingDepositApproval(cust) ||
                ((st == CustomerStatus.INACTIVE.key || st == CustomerStatus.CLOSED.key) &&
                    cust.id !in allTimeEligibleIds) ||
                (st == CustomerStatus.ACTIVE.key && cust.hasNoPackage() &&
                    (isAllTime || activeMonth == data.currentReferenceMonth))
        }
        (base + alwaysVisible).distinctBy { it.id }
    }
    val searchMatchedCustomers = remember(periodCustomers, search) {
        if (search.isBlank()) {
            periodCustomers
        } else {
            periodCustomers.filter { cust ->
                CustomerCodeUtils.matchesCustomerSearch(
                    query = search,
                    name = cust.fullName,
                    phone = cust.phone,
                    email = cust.email,
                    customerCode = cust.customerCode
                )
            }
        }
    }
    val billingMatchedCustomers = remember(searchMatchedCustomers, billingTypeFilter) {
        when (billingTypeFilter) {
            BillingType.FILTER_ALL -> searchMatchedCustomers
            BillingType.FILTER_NO_PACKAGE -> searchMatchedCustomers.filter { cust -> cust.hasNoPackage() }
            else -> {
                val target = BillingType.fromRaw(billingTypeFilter)
                searchMatchedCustomers.filter { cust -> cust.effectiveBillingTypeOrNull() == target }
            }
        }
    }
    val filtered = remember(billingMatchedCustomers, statusFilter, data.securityDeposits, data.payments) {
        billingMatchedCustomers
            .filter { cust ->
                statusFilter == CustomerStatus.FILTER_ALL || cust.normalizedStatus() == statusFilter
            }
            .sortedWith(
                compareBy<CustomerProfile> { cust ->
                    when {
                        data.hasPendingDepositApproval(cust) -> 0
                        cust.normalizedStatus() == CustomerStatus.PENDING.key -> 0
                        cust.normalizedStatus() == CustomerStatus.ACTIVE.key -> 1
                        cust.normalizedStatus() == CustomerStatus.INACTIVE.key -> 2
                        cust.normalizedStatus() == CustomerStatus.REJECTED.key -> 3
                        else -> 4
                    }
                }.thenByDescending { cust ->
                    if (data.hasPendingDepositApproval(cust) || cust.normalizedStatus() == CustomerStatus.PENDING.key) {
                        cust.updatedAt?.seconds ?: cust.createdAt?.seconds ?: 0L
                    } else 0L
                }.thenBy { it.fullName.lowercase() }
                    .thenBy { it.id }
            )
    }

    val filterKey = "$isAllTime|$activeMonth|$statusFilter|$billingTypeFilter"
    var lastAppliedFilterKey by rememberSaveable { mutableStateOf(filterKey) }
    LaunchedEffect(filterKey) {
        if (lastAppliedFilterKey != filterKey) {
            lastAppliedFilterKey = filterKey
            listState.scrollToItem(0)
        }
    }

    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_customer_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = tr("Add Customer", "সদস্য যোগ করুন", isBangla))
            }
        }
    ) { pad ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .testTag("customers_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SharedAccountingPeriodSelector(
                    data = data,
                    isBangla = isBangla,
                    onSelectMonth = onSelectMonth,
                    onReturnToCurrentMonth = onReturnToCurrentMonth,
                    selectorTestTag = "customers_month_selector",
                    allTimeTitle = tr("All Time Overview", "সর্বমোট সারসংক্ষেপ", isBangla),
                    allTimeSubtitle = tr(
                        "Showing ${periodCustomers.size} customer(s) with food accounting history",
                        "খাবার হিসাবসহ ${periodCustomers.size} জন গ্রাহক দেখাচ্ছে",
                        isBangla
                    ),
                    monthSubtitle = tr(
                        "Showing ${periodCustomers.size} customer(s) with food accounting in $selectedMonthLabel",
                        "$selectedMonthLabel-এ খাবার হিসাবসহ ${periodCustomers.size} জন গ্রাহক",
                        isBangla
                    ),
                    showInlineAllTimeButton = showInlineAllTimeButton,
                    includeAllTimeFirst = true,
                    onSelectAllTime = onSelectAllTime
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    placeholder = { Text(tr("Search by name, phone, email, or User ID...", "নাম, ফোন, ইমেইল বা ইউজার আইডি দিয়ে খুঁজুন...", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customers_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chips = CustomerStatus.filterKeys.map { key ->
                        val count = data.customerCountForStatusIn(billingMatchedCustomers, key)
                        val title = when (key) {
                            CustomerStatus.FILTER_ALL -> tr("All", "সকল", isBangla)
                            else -> MessLabels.status(key, isBangla)
                        }
                        key to "$title ($count)"
                    }
                    items(chips) { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("customer_filter_$key")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val statusScoped = if (statusFilter == CustomerStatus.FILTER_ALL) {
                        searchMatchedCustomers
                    } else {
                        searchMatchedCustomers.filter { it.normalizedStatus() == statusFilter }
                    }
                    val typeChips = BillingType.filterKeys.map { key ->
                        val count = when (key) {
                            BillingType.FILTER_ALL -> statusScoped.size
                            BillingType.FILTER_NO_PACKAGE -> statusScoped.count { it.hasNoPackage() }
                            else -> {
                                val target = BillingType.fromRaw(key)
                                statusScoped.count { it.effectiveBillingTypeOrNull() == target }
                            }
                        }
                        val title = when (key) {
                            BillingType.FILTER_ALL -> tr("All Customers", "সবাই", isBangla)
                            BillingType.MONTHLY_PACKAGE.key -> tr("Monthly Package", "মাসিক প্যাকেজ", isBangla)
                            BillingType.FILTER_NO_PACKAGE -> tr("No Package", "প্যাকেজ নেই", isBangla)
                            else -> tr("Daily Bill", "দৈনিক বিল", isBangla)
                        }
                        key to "$title ($count)"
                    }
                    items(typeChips) { (key, label) ->
                        FilterChip(
                            selected = billingTypeFilter == key,
                            onClick = { billingTypeFilter = key },
                            label = { Text(label) },
                            modifier = Modifier.testTag("customer_billing_filter_$key")
                        )
                    }
                }
            }
            if (periodCustomers.isEmpty()) {
                item {
                    MessCard(
                        modifier = Modifier.testTag("customers_empty_period_state")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isAllTime) {
                                    tr(
                                        "No customers have accounting records yet.",
                                        "এখনো কোনো গ্রাহকের খাবার হিসাব নেই।",
                                        isBangla
                                    )
                                } else {
                                    tr(
                                        "No customers have accounting records for $selectedMonthLabel.",
                                        "$selectedMonthLabel মাসে কোনো গ্রাহকের খাবার হিসাব নেই।",
                                        isBangla
                                    )
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr(
                                    "Only customers with food billing, extra food, payments, or approved absences in this period appear here.",
                                    "শুধুমাত্র এই সময়কালে খাবার বিল, অতিরিক্ত খাবার, পেমেন্ট বা অনুমোদিত ছুটির হিসাব থাকা গ্রাহকরাই এখানে দেখাবে।",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isAllTime) {
                                    OutlinedButton(
                                        onClick = onSelectAllTime,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("customers_empty_switch_all_time")
                                    ) {
                                        Text(tr("All Time", "সর্বমোট", isBangla))
                                    }
                                }
                                if (isAllTime || activeMonth != data.currentReferenceMonth) {
                                    Button(
                                        onClick = onReturnToCurrentMonth,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("customers_empty_switch_current_month")
                                    ) {
                                        Text(tr("Current Month", "চলতি মাস", isBangla))
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = tr("No customers found", "কোনো গ্রাহক পাওয়া যায়নি", isBangla),
                        subtitle = tr("Try adjusting your search query or status filter.", "সার্চ বা স্ট্যাটাস ফিল্টার পরিবর্তন করে আবার দেখুন।", isBangla),
                        modifier = Modifier.testTag("customers_empty_filter_state")
                    )
                }
            } else {
                items(filtered, key = { it.id }) { cust ->
                    val securityDeposit = data.securityDepositForCustomer(cust)
                    val pendingDepositPay = data.pendingDepositPaymentForCustomer(cust)
                    val hasPendingDeposit = data.hasPendingDepositApproval(cust)
                    val pendingDepositAmount = if (hasPendingDeposit) {
                        data.pendingDepositAmountPoisha(cust)
                    } else 0L
                    val pendingDepositDate = if (hasPendingDeposit) {
                        data.pendingDepositDate(cust)
                    } else ""
                    LaunchedEffect(
                        cust.id,
                        cust.status,
                        cust.depositRequestStatus,
                        cust.initialAdvanceCompleted,
                        cust.securityDepositPoisha,
                        securityDeposit?.approvalStatus,
                        securityDeposit?.originalAmountPoisha,
                        pendingDepositPay?.status,
                        pendingDepositPay?.amountPoisha,
                        hasPendingDeposit
                    ) {
                        if (cust.normalizedStatus() == CustomerStatus.PENDING.key || hasPendingDeposit) {
                            Log.d(
                                "PendingDepositDebug",
                                "cust=${cust.id} uid=${cust.userId} status=${cust.status} " +
                                    "reqStatus=${cust.depositRequestStatus} initDone=${cust.initialAdvanceCompleted} " +
                                    "custDep=${cust.effectiveSecurityDepositPoisha()} " +
                                    "depFound=${securityDeposit != null} depApproval=${securityDeposit?.approvalStatus} " +
                                    "depAmt=${securityDeposit?.originalAmountPoisha} " +
                                    "payPending=${pendingDepositPay != null} payAmt=${pendingDepositPay?.amountPoisha} " +
                                    "=> showButtons=$hasPendingDeposit"
                            )
                        }
                    }
                    val isCardProcessing = processingCustomerId == cust.id && isBusy
                    val cardProcessingAction = if (isCardProcessing) processingAction else null
                    val canTriggerDepositActions = !isBusy && viewModel != null

                    val onApproveClick: () -> Unit = {
                        if (viewModel != null && !isBusy) {
                            processingCustomerId = cust.id
                            processingAction = "approve"
                            viewModel.approveSecurityDepositRequest(cust) {
                                processingCustomerId = null
                                processingAction = null
                            }
                        }
                    }
                    val onRejectClick: () -> Unit = {
                        if (viewModel != null && !isBusy) {
                            rejectingDepositCustomer = cust
                        }
                    }

                    if (isAllTime) {
                        val allTimeTotal = remember(cust, data.allTimeSummary) {
                            data.allTimeCustomerTotalFor(cust)
                        }
                        AdminCustomerListCard(
                            customer = cust,
                            remainingDuePoisha = allTimeTotal.remainingDuePoisha,
                            advanceCreditPoisha = allTimeTotal.advanceCreditPoisha,
                            extraFoodPoisha = allTimeTotal.totalExtraFoodPoisha,
                            dailyBillsPoisha = allTimeTotal.totalDailyBillsPoisha,
                            packageNameOverride = null,
                            hasPendingDepositRequest = hasPendingDeposit,
                            pendingDepositAmountPoisha = pendingDepositAmount,
                            pendingDepositDate = pendingDepositDate,
                            isProcessingDepositAction = isCardProcessing,
                            processingDepositActionType = cardProcessingAction,
                            depositActionsEnabled = canTriggerDepositActions,
                            onApproveDeposit = if (hasPendingDeposit && viewModel != null) onApproveClick else null,
                            onRejectDeposit = if (hasPendingDeposit && viewModel != null) onRejectClick else null,
                            isBangla = isBangla,
                            onClick = { onOpenCustomerDetail(cust.id) }
                        )
                    } else {
                        val summary = remember(
                            cust,
                            activeMonth,
                            data.extraFoodEntries,
                            data.dailyBills,
                            data.absenceRequests,
                            data.payments,
                            data.billingCycles,
                            data.packages,
                            data.settings
                        ) {
                            data.monthSummaryFor(cust, activeMonth)
                        }
                        AdminCustomerListCard(
                            customer = cust,
                            remainingDuePoisha = summary.remainingDuePoisha,
                            advanceCreditPoisha = summary.advanceCreditPoisha,
                            extraFoodPoisha = summary.approvedExtraFoodPoisha,
                            dailyBillsPoisha = summary.dailyBillsPoisha,
                            packageNameOverride = summary.packageName,
                            hasPendingDepositRequest = hasPendingDeposit,
                            pendingDepositAmountPoisha = pendingDepositAmount,
                            pendingDepositDate = pendingDepositDate,
                            isProcessingDepositAction = isCardProcessing,
                            processingDepositActionType = cardProcessingAction,
                            depositActionsEnabled = canTriggerDepositActions,
                            onApproveDeposit = if (hasPendingDeposit && viewModel != null) onApproveClick else null,
                            onRejectDeposit = if (hasPendingDeposit && viewModel != null) onRejectClick else null,
                            isBangla = isBangla,
                            onClick = { onOpenCustomerDetail(cust.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CustomerEditorDialog(
            existing = null,
            packages = data.packages,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showCreateDialog = false },
            onSave = { name, phone, email, pkg, joinDate, mealStart, advPoisha, status, billingType ->
                viewModel?.saveCustomer(
                    existingId = null,
                    userId = "",
                    fullName = name,
                    phone = phone,
                    email = email,
                    pkg = pkg,
                    joiningDate = joinDate,
                    mealStartingDate = mealStart,
                    initialAdvanceAmountPoisha = advPoisha,
                    status = status,
                    previousStatus = null,
                    billingType = billingType
                ) {
                    showCreateDialog = false
                }
            }
        )
    }

    rejectingDepositCustomer?.let { target ->
        val targetAmount = data.pendingDepositAmountPoisha(target)
        RejectionReasonPickerDialog(
            customerName = target.fullName,
            depositAmountPoisha = targetAmount,
            reviewerName = data.currentAdminName,
            reviewerPhone = data.currentAdminPhone,
            isBangla = isBangla,
            isBusy = isBusy,
            isProcessingTarget = isBusy && processingCustomerId == target.id,
            title = tr("Reject Security Deposit?", "জামানতের আবেদন প্রত্যাখ্যান করবেন?", isBangla),
            onDismiss = {
                if (!isBusy) rejectingDepositCustomer = null
            },
            onConfirm = { reasonCode, note ->
                if (viewModel != null && !isBusy) {
                    processingCustomerId = target.id
                    processingAction = "reject"
                    viewModel.rejectSecurityDepositRequest(
                        customer = target,
                        reasonCode = reasonCode,
                        reason = note
                    ) {
                        rejectingDepositCustomer = null
                        processingCustomerId = null
                        processingAction = null
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminCustomerListCard(
    customer: CustomerProfile,
    remainingDuePoisha: Long,
    advanceCreditPoisha: Long,
    extraFoodPoisha: Long = 0L,
    dailyBillsPoisha: Long = 0L,
    packageNameOverride: String? = null,
    hasPendingDepositRequest: Boolean = false,
    pendingDepositAmountPoisha: Long = 0L,
    pendingDepositDate: String = "",
    isProcessingDepositAction: Boolean = false,
    processingDepositActionType: String? = null,
    depositActionsEnabled: Boolean = true,
    onApproveDeposit: (() -> Unit)? = null,
    onRejectDeposit: (() -> Unit)? = null,
    isBangla: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val normalizedStatus = customer.normalizedStatus()
    val effectiveBillingType = customer.effectiveBillingTypeOrNull()
    val isDailyItemized = effectiveBillingType == BillingType.DAILY_ITEMIZED
    val effectivePackageName = packageNameOverride ?: customer.packageName
    val hasPackage = effectivePackageName.isNotBlank()
    val packageLabel = when {
        hasPackage -> effectivePackageName
        isDailyItemized -> MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla)
        else -> tr("No Package", "প্যাকেজ নেই", isBangla)
    }
    val customerCodeBadge = customer.displayCustomerCode()
    val phoneLabel = customer.phone.trim().ifBlank { tr("No phone", "ফোন নেই", isBangla) }
    val dueText = when {
        remainingDuePoisha > 0L ->
            "${tr("Total Due", "মোট বকেয়া", isBangla)}: ${BillingCalculator.formatBdt(remainingDuePoisha)}"
        advanceCreditPoisha > 0L ->
            "${tr("Total Due", "মোট বকেয়া", isBangla)}: ${BillingCalculator.formatBdt(0L)} (${tr("Credit", "অগ্রিম", isBangla)} ${BillingCalculator.formatBdt(advanceCreditPoisha)})"
        else ->
            "${tr("Total Due", "মোট বকেয়া", isBangla)}: ${BillingCalculator.formatBdt(0L)}"
    }
    val extrasText = "${tr("Extras", "অতিরিক্ত", isBangla)}: ${BillingCalculator.formatBdt(extraFoodPoisha)}"
    val dailyBillsText = "${tr("Daily Bills", "দৈনিক বিল", isBangla)}: ${BillingCalculator.formatBdt(dailyBillsPoisha)}"
    val dueColor = if (remainingDuePoisha > 0L) SemanticDanger else SemanticSuccess

    MessCard(
        onClick = onClick,
        modifier = modifier.testTag("customer_card_${customer.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CustomerAvatar(
                name = customer.fullName,
                imageUrl = customer.profileImageUrl,
                size = 48.dp,
                modifier = Modifier.testTag("customer_card_avatar_${customer.id}")
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = customer.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag("customer_card_name_${customer.id}")
                    )
                    if (customerCodeBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .testTag("customer_card_code_${customer.id}")
                        ) {
                            Text(
                                text = customerCodeBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = when {
                            hasPackage -> MaterialTheme.colorScheme.primaryContainer
                            isDailyItemized -> InfoLight
                            else -> WarningLight.copy(alpha = 0.25f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                hasPackage -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                isDailyItemized -> SemanticInfo.copy(alpha = 0.4f)
                                else -> SemanticWarning.copy(alpha = 0.55f)
                            }
                        ),
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag(
                                if (!hasPackage && !isDailyItemized) {
                                    "customer_no_package_badge_${customer.id}"
                                } else {
                                    "customer_card_package_${customer.id}"
                                }
                            )
                    ) {
                        Text(
                            text = packageLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                hasPackage -> MaterialTheme.colorScheme.onPrimaryContainer
                                isDailyItemized -> SemanticInfo
                                else -> SemanticWarning
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (effectiveBillingType != null && (hasPackage || !isDailyItemized)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isDailyItemized) InfoLight else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (isDailyItemized) SemanticInfo.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .testTag("customer_card_billing_type_${customer.id}")
                        ) {
                            Text(
                                text = MessLabels.billingTypeShort(effectiveBillingType, isBangla),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDailyItemized) SemanticInfo else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Text(
                    text = phoneLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("customer_card_phone_${customer.id}")
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = dueText,
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = dueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .testTag("customer_card_due_${customer.id}")
                )
                if (isDailyItemized) {
                    Text(
                        text = dailyBillsText,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = SemanticInfo,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag("customer_card_daily_bills_${customer.id}")
                    )
                }
                if (!isDailyItemized || extraFoodPoisha > 0L) {
                    Text(
                        text = extrasText,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = SemanticInfo,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag("customer_card_extras_${customer.id}")
                    )
                }
            }
            StatusBadge(
                status = normalizedStatus,
                isBangla = isBangla,
                modifier = Modifier.testTag("customer_card_status_${customer.id}")
            )
        }

        if (hasPendingDepositRequest) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = WarningLight.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_pending_deposit_banner_${customer.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HourglassTop,
                        contentDescription = null,
                        tint = SemanticWarning,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (pendingDepositAmountPoisha >= 100L) {
                                "${tr("Pending Deposit", "অপেক্ষমাণ জামানত", isBangla)} • ${BillingCalculator.formatBdt(pendingDepositAmountPoisha)}"
                            } else {
                                tr("Pending Deposit Approval", "জামানত অনুমোদন অপেক্ষমাণ", isBangla)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = SemanticWarning
                        )
                        if (pendingDepositDate.isNotBlank() && BillingCalculator.isValidIsoDate(pendingDepositDate)) {
                            Text(
                                text = "${tr("Submitted", "জমার তারিখ", isBangla)}: ${BillingCalculator.formatDisplayDate(pendingDepositDate)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (onApproveDeposit != null || onRejectDeposit != null) {
                Spacer(modifier = Modifier.height(10.dp))
                val buttonsEnabled = depositActionsEnabled && !isProcessingDepositAction
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onRejectDeposit != null) {
                        OutlinedButton(
                            onClick = onRejectDeposit,
                            enabled = buttonsEnabled,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SemanticDanger),
                            border = BorderStroke(
                                1.dp,
                                if (buttonsEnabled) SemanticDanger.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("customer_reject_deposit_${customer.id}")
                        ) {
                            if (isProcessingDepositAction && processingDepositActionType == "reject") {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .testTag("customer_deposit_loading_${customer.id}"),
                                    color = SemanticDanger,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr("Reject", "প্রত্যাখ্যান", isBangla),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (onApproveDeposit != null) {
                        Button(
                            onClick = onApproveDeposit,
                            enabled = buttonsEnabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("customer_approve_deposit_${customer.id}")
                        ) {
                            if (isProcessingDepositAction && processingDepositActionType == "approve") {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .testTag("customer_deposit_loading_${customer.id}"),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tr("Approve", "অনুমোদন", isBangla),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else if (normalizedStatus == CustomerStatus.PENDING.key) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = tr(
                    "Awaiting Security Deposit submission from customer",
                    "গ্রাহকের জামানত জমার অপেক্ষায়",
                    isBangla
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("customer_awaiting_deposit_hint_${customer.id}")
            )
        }
    }
}

@Composable
fun AdminPackagesScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    var editing by remember { mutableStateOf<MealPackage?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deletingPackage by remember { mutableStateOf<MealPackage?>(null) }

    val sortedPackages = remember(data.packages) {
        data.packages.sortedWith(
            compareByDescending<MealPackage> { it.active }
                .thenBy { it.mealsPerDay }
                .thenBy { it.pricePoisha }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { creating = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_package_fab")
            ) { Icon(Icons.Outlined.Add, contentDescription = tr("Add Package", "প্যাকেজ যোগ করুন", isBangla)) }
        }
    ) { pad ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (sortedPackages.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = tr("No meal packages configured", "কোনো খাবার প্যাকেজ তৈরি করা হয়নি", isBangla),
                        subtitle = tr(
                            "Tap + to create meal packages (e.g., 1, 2, 3, or 4 meals/day). Active packages appear dynamically for customers.",
                            "নতুন প্যাকেজ তৈরি করতে + ট্যাপ করুন। সক্রিয় প্যাকেজগুলো সদস্যদের সেটআপে স্বয়ংক্রিয়ভাবে দেখাবে।",
                            isBangla
                        )
                    )
                }
            } else {
                items(sortedPackages, key = { it.id }) { pkg ->
                    val dailyRatePoisha = BillingCalculator.calculateCumulativePackagePoisha(pkg.pricePoisha, 1, 30)
                    MessCard(
                        onClick = { editing = pkg },
                        modifier = Modifier.testTag("admin_package_card_${pkg.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isBangla) pkg.nameBn else pkg.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${pkg.mealsPerDay} ${tr("meals/day", "বেলা/দিন", isBangla)} • ${pkg.includedMeals.joinToString(", ") { MessLabels.mealType(it, isBangla) }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${BillingCalculator.formatBdt(dailyRatePoisha)}/${tr("day", "দিন", isBangla)} (${tr("÷ 30 days", "÷ ৩০ দিন", isBangla)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val absDed = pkg.absenceDeductionPerDayPoisha
                                if (absDed != null) {
                                    val netAbsentPoisha = BillingCalculator.calculateFixedAbsenceNetDailyPoisha(
                                        packagePricePoisha = pkg.pricePoisha,
                                        fixedDeductionPerDayPoisha = absDed,
                                        divisor = 30
                                    )
                                    Text(
                                        text = "${tr("Absence Deduction", "অনুপস্থিতি কর্তন", isBangla)}: ${BillingCalculator.formatBdt(absDed)}/${tr("day", "দিন", isBangla)} (${tr("Net", "নেট", isBangla)}: ${BillingCalculator.formatBdt(netAbsentPoisha)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!pkg.description.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(pkg.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    BillingCalculator.formatBdt(pkg.pricePoisha),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    StatusBadge(status = if (pkg.active) "active" else "inactive", isBangla = isBangla)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Switch(
                                        checked = pkg.active,
                                        enabled = !isBusy,
                                        onCheckedChange = { nextActive ->
                                            viewModel.savePackage(
                                                existingId = pkg.id,
                                                name = pkg.name,
                                                nameBn = pkg.nameBn,
                                                pricePoisha = pkg.pricePoisha,
                                                mealsPerDay = pkg.mealsPerDay.coerceIn(1L, 5L),
                                                includedMeals = pkg.includedMeals.ifEmpty { listOf("lunch", "dinner") },
                                                description = pkg.description,
                                                active = nextActive,
                                                absenceDeductionPerDayPoisha = pkg.absenceDeductionPerDayPoisha
                                            ) {}
                                        },
                                        modifier = Modifier.testTag("package_active_switch_${pkg.id}")
                                    )
                                    IconButton(
                                        onClick = { deletingPackage = pkg },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("package_delete_button_${pkg.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = tr("Delete package", "প্যাকেজ মুছুন", isBangla),
                                            tint = SemanticDanger
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deletingPackage?.let { pkgToDelete ->
        val assignedCount = remember(data.customers, pkgToDelete.id) {
            data.customers.count { it.packageId == pkgToDelete.id }
        }
        AlertDialog(
            onDismissRequest = { if (!isBusy) deletingPackage = null },
            modifier = Modifier.testTag("package_delete_confirm_dialog"),
            title = {
                Text(
                    text = tr("Delete Package?", "প্যাকেজ মুছে ফেলবেন?", isBangla),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isBangla) pkgToDelete.nameBn else pkgToDelete.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = tr(
                            "This removes the package from active selection without deleting any customer bills, payments, extra bills, absences, security deposits, or historical accounting records.",
                            "এটি প্যাকেজটি সক্রিয় তালিকা থেকে সরিয়ে দেবে। কোনো গ্রাহকের বিল, পেমেন্ট, অতিরিক্ত বিল, ছুটি, জামানত বা পূর্বের হিসাব মুছে যাবে না।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (assignedCount > 0) {
                        Text(
                            text = tr(
                                "$assignedCount currently assigned customer(s) will keep all historical snapshots frozen and display \"No Package\" until you assign a new package (effective forward-only).",
                                "$assignedCount জন বর্তমান গ্রাহকের পূর্বের হিসাব অপরিবর্তিত থাকবে এবং নতুন প্যাকেজ দেওয়া না পর্যন্ত \"প্যাকেজ নেই\" দেখাবে।",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = SemanticWarning,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePackage(pkgToDelete) {
                            deletingPackage = null
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = SemanticDanger),
                    modifier = Modifier.testTag("package_delete_confirm_button")
                ) {
                    Text(tr("Delete", "মুছে ফেলুন", isBangla))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingPackage = null },
                    enabled = !isBusy
                ) {
                    Text(tr("Cancel", "বাতিল", isBangla))
                }
            }
        )
    }

    if (creating || editing != null) {
        val target = editing
        var name by remember { mutableStateOf(target?.name ?: "") }
        var nameBn by remember { mutableStateOf(target?.nameBn ?: "") }
        var priceTaka by remember {
            mutableStateOf(
                target?.let {
                    if (it.pricePoisha % 100L == 0L) (it.pricePoisha / 100L).toString()
                    else String.format(Locale.US, "%.2f", it.pricePoisha / 100.0)
                } ?: ""
            )
        }
        var mealsCount by remember { mutableStateOf(target?.mealsPerDay?.toString() ?: "3") }
        var absenceDedTaka by remember {
            mutableStateOf(
                target?.absenceDeductionPerDayPoisha?.let {
                    if (it % 100L == 0L) (it / 100L).toString()
                    else String.format(Locale.US, "%.2f", it / 100.0)
                } ?: ""
            )
        }
        var desc by remember { mutableStateOf(target?.description ?: "") }
        var active by remember { mutableStateOf(target?.active ?: true) }
        var meals by remember { mutableStateOf(target?.includedMeals ?: listOf("breakfast", "lunch", "dinner")) }
        var formError by remember { mutableStateOf<String?>(null) }

        val parsedPoisha = BillingCalculator.takaToPoisha(priceTaka)
        val parsedAbsDedPoisha = if (absenceDedTaka.trim().isEmpty()) {
            null
        } else {
            BillingCalculator.takaToPoisha(absenceDedTaka)
        }
        val previewDailyPoisha = parsedPoisha?.takeIf { it >= 100L }?.let {
            BillingCalculator.calculateCumulativePackagePoisha(it, 1, 30)
        }
        val previewNetAbsentPoisha = if (parsedPoisha != null && parsedPoisha >= 100L && parsedAbsDedPoisha != null && parsedAbsDedPoisha >= 0L) {
            BillingCalculator.calculateFixedAbsenceNetDailyPoisha(parsedPoisha, parsedAbsDedPoisha, 30)
        } else {
            null
        }

        AlertDialog(
            onDismissRequest = { if (!isBusy) { creating = false; editing = null } },
            title = { Text(if (target == null) tr("New Package", "নতুন প্যাকেজ", isBangla) else tr("Edit Package", "প্যাকেজ সম্পাদনা", isBangla)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; formError = null },
                        label = { Text(tr("Package Name (EN) *", "প্যাকেজের নাম (ইংরেজি) *", isBangla)) },
                        placeholder = { Text("e.g. 2 Meals Standard") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("package_name_input")
                    )
                    OutlinedTextField(
                        value = nameBn,
                        onValueChange = { nameBn = it; formError = null },
                        label = { Text(tr("Package Name (BN, Optional)", "প্যাকেজের নাম (বাংলা, ঐচ্ছিক)", isBangla)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("package_name_bn_input")
                    )
                    OutlinedTextField(
                        value = priceTaka,
                        onValueChange = { input ->
                            val filtered = input.filter { c -> c.isDigit() || c == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                priceTaka = filtered
                                formError = null
                            }
                        },
                        label = { Text(tr("Monthly Price (৳) *", "মাসিক মূল্য (৳) *", isBangla)) },
                        placeholder = { Text("3500") },
                        prefix = { Text("৳ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("package_price_input")
                    )
                    if (previewDailyPoisha != null) {
                        Text(
                            text = "${tr("Daily billing rate", "দৈনিক রেট", isBangla)}: ${BillingCalculator.formatBdt(previewDailyPoisha)}/${tr("day", "দিন", isBangla)} (${tr("price ÷ 30", "মূল্য ÷ ৩০", isBangla)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = absenceDedTaka,
                        onValueChange = { input ->
                            val filtered = input.filter { c -> c.isDigit() || c == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                absenceDedTaka = filtered
                                formError = null
                            }
                        },
                        label = { Text(tr("Absence Deduction / Day (৳)", "অনুপস্থিতি কর্তন / দিন (৳)", isBangla)) },
                        placeholder = { Text("100") },
                        prefix = { Text("৳ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("package_absence_deduction_input")
                    )
                    if (previewNetAbsentPoisha != null) {
                        Text(
                            text = "${tr("Net bill on approved absent day", "অনুমোদিত ছুটির দিনে নেট বিল", isBangla)}: ${BillingCalculator.formatBdt(previewNetAbsentPoisha)} (${tr("clamped at ৳0", "সর্বনিম্ন ৳০", isBangla)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.testTag("package_absence_net_preview")
                        )
                    }
                    OutlinedTextField(
                        value = mealsCount,
                        onValueChange = { mealsCount = it.filter { c -> c.isDigit() }.take(1); formError = null },
                        label = { Text(tr("Meals Per Day (1-5) *", "দৈনিক মিল সংখ্যা (১-৫) *", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("package_meals_count_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("breakfast", "lunch", "dinner")) { m ->
                            FilterChip(
                                selected = meals.contains(m),
                                onClick = {
                                    meals = if (meals.contains(m) && meals.size > 1) meals - m else if (!meals.contains(m)) meals + m else meals
                                },
                                label = { Text(MessLabels.mealType(m, isBangla)) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text(tr("Description (Optional)", "বিবরণ (ঐচ্ছিক)", isBangla)) },
                        modifier = Modifier.fillMaxWidth().testTag("package_description_input")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("Active (Visible to Customers)", "সক্রিয় (সদস্যদের জন্য দৃশ্যমান)", isBangla))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                    if (formError != null) {
                        Text(
                            text = formError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val mealsNum = mealsCount.toLongOrNull()
                        when {
                            name.trim().isEmpty() -> {
                                formError = tr("Package name is required.", "প্যাকেজের নাম প্রয়োজন।", isBangla)
                            }
                            parsedPoisha == null || parsedPoisha < 100L -> {
                                formError = tr("Enter a valid monthly price of at least ৳1.", "কমপক্ষে ৳১ সঠিক মাসিক মূল্য দিন।", isBangla)
                            }
                            absenceDedTaka.trim().isNotEmpty() && (parsedAbsDedPoisha == null || parsedAbsDedPoisha < 0L) -> {
                                formError = tr("Absence deduction must be 0 or greater.", "অনুপস্থিতি কর্তন ০ বা তার বেশি হতে হবে।", isBangla)
                            }
                            mealsNum == null || mealsNum !in 1L..5L -> {
                                formError = tr("Meals per day must be between 1 and 5.", "দৈনিক মিল সংখ্যা ১ থেকে ৫-এর মধ্যে হতে হবে।", isBangla)
                            }
                            else -> {
                                formError = null
                                viewModel.savePackage(
                                    existingId = target?.id,
                                    name = name,
                                    nameBn = nameBn,
                                    pricePoisha = parsedPoisha,
                                    mealsPerDay = mealsNum,
                                    includedMeals = meals,
                                    description = desc,
                                    active = active,
                                    absenceDeductionPerDayPoisha = parsedAbsDedPoisha
                                ) {
                                    creating = false; editing = null
                                }
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("save_package_button")
                ) { Text(tr("Save", "সংরক্ষণ", isBangla)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isBusy) { creating = false; editing = null } },
                    enabled = !isBusy
                ) { Text(tr("Cancel", "বাতিল", isBangla)) }
            }
        )
    }
}

@Composable
fun AdminMenuScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel
) {
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<DailyMenuItem?>(null) }
    var creating by remember { mutableStateOf(false) }
    var editingCatalogItem by remember { mutableStateOf<ExtraFoodItem?>(null) }
    var creatingCatalogItem by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(tr("Daily Menu", "দৈনিক মেনু", isBangla), maxLines = 1) },
                modifier = Modifier.testTag("menu_tab_daily")
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text(tr("Extra Food Catalog", "খাবার তালিকা", isBangla), maxLines = 1) },
                modifier = Modifier.testTag("menu_tab_extra_catalog")
            )
        }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        if (tab == 0) creating = true else creatingCatalogItem = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag(if (tab == 0) "add_menu_item_fab" else "add_extra_catalog_fab")
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = if (tab == 0) {
                            tr("Add Menu Item", "মেনু আইটেম যোগ", isBangla)
                        } else {
                            tr("Add Extra Food Item", "নতুন খাবার আইটেম", isBangla)
                        }
                    )
                }
            }
        ) { pad ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (tab == 0) {
                    listOf("breakfast", "lunch", "dinner").forEach { meal ->
                        val list = data.menus.filter { it.mealType == meal }
                        item {
                            Text(
                                MessLabels.mealType(meal, isBangla),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(list, key = { it.id }) { m ->
                            MessCard(onClick = { editing = m }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(if (isBangla) m.itemNameBn else m.itemName, style = MaterialTheme.typography.titleMedium)
                                        Text(m.quantityLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { viewModel.deleteMenuItem(m.id) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = SemanticDanger)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (data.extraFoodItems.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = tr("No catalog items yet", "কোনো খাবারের তালিকা নেই", isBangla),
                                subtitle = tr("Tap + to add predefined extra food items and prices.", "নির্ধারিত খাবার আইটেম যোগ করতে + ট্যাপ করুন।", isBangla)
                            )
                        }
                    } else {
                        items(data.extraFoodItems, key = { it.id }) { item ->
                            MessCard(onClick = { editingCatalogItem = item }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            if (isBangla) item.nameBn else item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            MessLabels.mealType(item.category, isBangla),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            BillingCalculator.formatBdt(item.pricePoisha),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        StatusBadge(status = if (item.active) "active" else "inactive", isBangla = isBangla)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        val target = editing
        var mealType by remember { mutableStateOf(target?.mealType ?: "breakfast") }
        var name by remember { mutableStateOf(target?.itemName ?: "") }
        var nameBn by remember { mutableStateOf(target?.itemNameBn ?: "") }
        var qty by remember { mutableStateOf(target?.quantityLabel ?: "1 Portion") }
        AlertDialog(
            onDismissRequest = { creating = false; editing = null },
            title = { Text(if (target == null) tr("Add Menu Item", "মেনু আইটেম যোগ", isBangla) else tr("Edit Menu Item", "মেনু সম্পাদনা", isBangla)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("breakfast", "lunch", "dinner")) { mt ->
                            FilterChip(selected = mealType == mt, onClick = { mealType = mt }, label = { Text(MessLabels.mealType(mt, isBangla)) })
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item Name (EN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = nameBn, onValueChange = { nameBn = it }, label = { Text("Item Name (BN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("Quantity Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveMenuItem(target?.id, mealType, name, nameBn, qty, true) {
                            creating = false; editing = null
                        }
                    },
                    enabled = !isBusy && name.isNotBlank()
                ) { Text(tr("Save", "সংরক্ষণ", isBangla)) }
            },
            dismissButton = { TextButton(onClick = { creating = false; editing = null }) { Text(tr("Cancel", "বাতিল", isBangla)) } }
        )
    }

    if (creatingCatalogItem || editingCatalogItem != null) {
        val target = editingCatalogItem
        var name by remember { mutableStateOf(target?.name ?: "") }
        var nameBn by remember { mutableStateOf(target?.nameBn ?: "") }
        var category by remember { mutableStateOf(target?.category ?: "all") }
        var priceTaka by remember { mutableStateOf(target?.let { (it.pricePoisha / 100).toString() } ?: "20") }
        var active by remember { mutableStateOf(target?.active ?: true) }
        AlertDialog(
            onDismissRequest = { creatingCatalogItem = false; editingCatalogItem = null },
            title = { Text(if (target == null) tr("New Extra Item", "নতুন আইটেম", isBangla) else tr("Edit Extra Item", "আইটেম সম্পাদনা", isBangla)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (EN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = nameBn, onValueChange = { nameBn = it }, label = { Text("Name (BN)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = priceTaka,
                        onValueChange = { input ->
                            val filtered = input.filter { c -> c.isDigit() || c == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                priceTaka = filtered
                            }
                        },
                        label = { Text("Unit Price (৳)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("breakfast", "lunch", "dinner", "all")) { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(MessLabels.mealType(cat, isBangla)) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Active", "সক্রিয়", isBangla))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                val poisha = BillingCalculator.takaToPoisha(priceTaka) ?: 0L
                Button(
                    onClick = {
                        viewModel.saveExtraFoodItem(target?.id, name, nameBn, category, poisha, active) {
                            creatingCatalogItem = false; editingCatalogItem = null
                        }
                    },
                    enabled = !isBusy && name.isNotBlank() && poisha >= 100L
                ) { Text(tr("Save", "সংরক্ষণ", isBangla)) }
            },
            dismissButton = { TextButton(onClick = { creatingCatalogItem = false; editingCatalogItem = null }) { Text(tr("Cancel", "বাতিল", isBangla)) } }
        )
    }
}

