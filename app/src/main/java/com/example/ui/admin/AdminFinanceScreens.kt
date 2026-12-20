package com.example.ui.admin

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminPromotionEligibilityResult
import com.example.data.model.AdminPromotionValidator
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.PaymentAccountsConfig
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MessCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.AdminViewModel
import com.example.util.BillingCalculator
import com.example.util.CustomerCodeUtils
import com.example.util.MessLabels
import com.example.util.PhoneUtils
import com.example.util.tr

@Composable
fun AdminAbsenceScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel,
    onSelectMonth: (String) -> Unit = viewModel::selectDashboardMonth,
    onReturnToCurrentMonth: () -> Unit = viewModel::selectCurrentMonth,
    onSelectAllTime: () -> Unit = viewModel::selectAllTime,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    var search by rememberSaveable { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    val monthlyCustomers = remember(data.customers) {
        data.customers.filter { it.isMonthlyPackage() }
    }
    var chosenCustomer by remember(monthlyCustomers) { mutableStateOf(monthlyCustomers.firstOrNull()) }
    var recordingAbsenceFor by remember { mutableStateOf<CustomerProfile?>(null) }

    val activeMonth = data.activeSelectedMonth
    val isAllTime = data.isAllTimeSelected
    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    val periodAbsences = remember(data.absenceRequests, data.customers, isAllTime, activeMonth, search) {
        val scoped = if (isAllTime) {
            data.absenceRequests
        } else {
            data.absenceRequests.filter { req ->
                req.billingMonth == activeMonth ||
                    req.startDate.take(7) == activeMonth ||
                    req.endDate.take(7) == activeMonth
            }
        }
        val searched = if (search.isBlank()) {
            scoped
        } else {
            scoped.filter { req ->
                val linked = data.customerById(req.customerId.ifBlank { req.userId })
                CustomerCodeUtils.matchesCustomerSearch(
                    query = search,
                    name = req.customerName,
                    phone = linked?.phone.orEmpty(),
                    email = linked?.email,
                    customerCode = linked?.customerCode
                )
            }
        }
        searched.sortedWith(
            compareBy<com.example.data.model.AbsenceRequest> { req ->
                when (req.status.lowercase()) {
                    "pending" -> 0
                    "approved" -> 1
                    "rejected" -> 2
                    else -> 3
                }
            }.thenByDescending { req ->
                req.createdAt?.seconds ?: 0L
            }.thenByDescending { req ->
                req.startDate
            }.thenBy { it.id }
        )
    }

    val approvedPeriodAbsences = remember(periodAbsences) {
        periodAbsences.filter { it.status == "approved" }
    }
    val totalApprovedDeductionPoisha = remember(approvedPeriodAbsences) {
        approvedPeriodAbsences.sumOf { it.deductionPoisha }
    }
    val totalApprovedDays = remember(approvedPeriodAbsences) {
        approvedPeriodAbsences.sumOf { it.daysCount }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (monthlyCustomers.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        chosenCustomer = monthlyCustomers.firstOrNull()
                        showAddDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("admin_add_absence_fab")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = tr("Record Absence", "ছুটি যোগ করুন", isBangla))
                }
            }
        }
    ) { pad ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(pad).testTag("absences_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SharedAccountingPeriodSelector(
                    data = data,
                    isBangla = isBangla,
                    onSelectMonth = onSelectMonth,
                    onReturnToCurrentMonth = onReturnToCurrentMonth,
                    selectorTestTag = "admin_absences_month_selector",
                    allTimeTitle = tr("Show All Absences", "সকল ছুটির আবেদন", isBangla),
                    allTimeSubtitle = tr("Showing all absence requests across all time", "সর্বকালের সকল ছুটির আবেদন", isBangla),
                    monthSubtitle = tr("Showing absence requests for $selectedMonthLabel", "$selectedMonthLabel-এর ছুটির আবেদন", isBangla),
                    showInlineAllTimeButton = false,
                    includeAllTimeFirst = true,
                    onSelectAllTime = onSelectAllTime,
                    allTimeLabel = tr("Show All", "সকল", isBangla)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    placeholder = { Text(tr("Search by name, phone, or User ID...", "নাম, ফোন বা ইউজার আইডি দিয়ে খুঁজুন...", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("absences_search_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                MessCard(
                    containerColor = EmeraldLight.copy(alpha = 0.35f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                    modifier = Modifier.testTag("admin_absences_summary_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Approved Absence Deduction Summary", "অনুমোদিত ছুটির কর্তনের সারসংক্ষেপ", isBangla),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isAllTime) tr("Show All Total", "সকল মোট", isBangla) else selectedMonthLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(status = "approved", isBangla = isBangla)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${tr("Approved Absences", "অনুমোদিত ছুটি", isBangla)}: ${approvedPeriodAbsences.size} (${totalApprovedDays}d)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${tr("Total Deduction", "মোট কর্তন", isBangla)}: -${BillingCalculator.formatBdt(totalApprovedDeductionPoisha)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = SemanticSuccess
                        )
                    }
                }
            }

            if (periodAbsences.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = tr("No absence requests in this period", "এই সময়ে কোনো ছুটির আবেদন নেই", isBangla),
                        subtitle = tr("Customer absence requests for this period will appear here.", "এই সময়ের সদস্যদের ছুটির আবেদন এখানে দেখাবে।", isBangla)
                    )
                }
            } else {
                items(periodAbsences, key = { it.id }) { req ->
                    val linkedCustomer = data.customerById(req.customerId ?: req.userId)
                    MessCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CustomerAvatar(
                                name = req.customerName,
                                imageUrl = linkedCustomer?.profileImageUrl,
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val absCode = linkedCustomer?.displayCustomerCode()
                                Text(
                                    text = if (absCode != null) "${req.customerName}  $absCode" else req.customerName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${BillingCalculator.formatDisplayDate(req.startDate)} → ${BillingCalculator.formatDisplayDate(req.endDate)} (${req.daysCount}d • ${req.mealsSkippedCount} meals)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!req.reason.isNullOrBlank()) {
                                    Text(req.reason, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (req.deductionPoisha > 0L) {
                                    Text(
                                        "-${BillingCalculator.formatBdt(req.deductionPoisha)}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = SemanticSuccess
                                    )
                                }
                                StatusBadge(status = req.status, isBangla = isBangla)
                            }
                        }
                        if (req.status == "pending") {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.reviewAbsenceRequest(req, false, data.settings, data.customers, data.packages) },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SemanticDanger),
                                    modifier = Modifier.weight(1f)
                                ) { Text(tr("Reject", "বাতিল", isBangla)) }
                                Button(
                                    onClick = { viewModel.reviewAbsenceRequest(req, true, data.settings, data.customers, data.packages) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                ) { Text(tr("Approve", "অনুমোদন", isBangla)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog && chosenCustomer != null) {
        var activeCust by remember { mutableStateOf(chosenCustomer!!) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(tr("Select Customer for Absence", "সদস্য নির্বাচন করুন", isBangla)) },
            text = {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(monthlyCustomers, key = { it.id }) { c ->
                        FilterChip(
                            selected = activeCust.id == c.id,
                            onClick = { activeCust = c },
                            leadingIcon = {
                                CustomerAvatar(name = c.fullName, imageUrl = c.profileImageUrl, size = 24.dp)
                            },
                            label = { Text(c.fullName) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showAddDialog = false
                    recordingAbsenceFor = activeCust
                }) { Text(tr("Next", "পরবর্তী", isBangla)) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(tr("Cancel", "বাতিল", isBangla)) }
            }
        )
    }

    if (recordingAbsenceFor != null) {
        val target = recordingAbsenceFor!!
        AdminRecordAbsenceDialog(
            customer = target,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { recordingAbsenceFor = null },
            onSubmit = { startDate, endDate, daysCount, absenceType, mealsSkipped, reason ->
                viewModel.submitAbsenceOnBehalf(
                    customer = target,
                    startDate = startDate,
                    endDate = endDate,
                    daysCount = daysCount,
                    absenceType = absenceType,
                    mealsSkippedCount = mealsSkipped,
                    reason = reason,
                    settings = data.settings,
                    packages = data.packages
                ) {
                    recordingAbsenceFor = null
                }
            }
        )
    }
}

@Composable
fun AdminBillingScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel,
    onOpenCustomerDetail: (String) -> Unit,
    onSelectMonth: (String) -> Unit = viewModel::selectDashboardMonth,
    onReturnToCurrentMonth: () -> Unit = viewModel::selectCurrentMonth,
    onSelectAllTime: () -> Unit = viewModel::selectAllTime,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    val context = LocalContext.current
    val selectedMonthLabel = remember(data.activeSelectedMonth, isBangla) {
        BillingCalculator.formatMonthLabel(data.activeSelectedMonth, isBangla)
    }
    val todayDisplay = remember { BillingCalculator.formatDisplayDate(BillingCalculator.todayDate()) }
    val billableCustomers = data.monthlyBillableCustomers
    val depositsByCustomer = remember(data.securityDeposits) {
        data.securityDeposits.associateBy { it.customerId }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_daily_billing_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SharedAccountingPeriodSelector(
                data = data,
                isBangla = isBangla,
                onSelectMonth = onSelectMonth,
                onReturnToCurrentMonth = onReturnToCurrentMonth,
                selectorTestTag = "billing_month_selector",
                allTimeTitle = tr("All Time Billing Summary", "সর্বমোট বিলিং সারসংক্ষেপ", isBangla),
                allTimeSubtitle = tr("Showing cumulative food billing summary", "সর্বমোট খাবার বিলিং সারসংক্ষেপ", isBangla),
                monthSubtitle = tr("Monthly ledger for $selectedMonthLabel", "$selectedMonthLabel-এর মাসিক বিলিং হিসাব", isBangla),
                includeAllTimeFirst = true,
                onSelectAllTime = onSelectAllTime
            )
            Spacer(modifier = Modifier.height(10.dp))
            MessCard(
                containerColor = EmeraldLight.copy(alpha = 0.35f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${tr("Monthly Billing Ledger", "মাসিক বিলিং হিসাব", isBangla)} • $selectedMonthLabel",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${tr("Today", "আজ", isBangla)}: $todayDisplay • ${tr("Asia/Dhaka Month", "মাসিক ক্যালেন্ডার", isBangla)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(status = "active", isBangla = isBangla)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${tr("Pkg Accrued", "প্যাকেজ", isBangla)}: ${BillingCalculator.formatBdt(data.monthlyPackageRevenuePoisha)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${tr("Extra", "অতিরিক্ত", isBangla)}: +${BillingCalculator.formatBdt(data.monthlyExtraFoodSalesPoisha)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticInfo,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (data.monthlyDailyBillsSalesPoisha > 0L || data.dailyItemizedCustomersCount > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${tr("Daily Food Bills", "দৈনিক খাবার বিল", isBangla)}: +${BillingCalculator.formatBdt(data.monthlyDailyBillsSalesPoisha)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticInfo,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${tr("Food Paid", "খাবার জমা", isBangla)}: ${BillingCalculator.formatBdt(data.monthlyCollectedPaymentsPoisha)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticSuccess,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${tr("Food Dues", "মোট বকেয়া", isBangla)}: ${BillingCalculator.formatBdt(data.monthlyOutstandingDuesPoisha)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (data.monthlyOutstandingDuesPoisha > 0L) SemanticDanger else SemanticSuccess,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${tr("Security Deposits Held (Separate)", "জামানত (আলাদা সংরক্ষিত)", isBangla)}: ${BillingCalculator.formatBdt(data.totalSecurityDepositsHeldPoisha)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SemanticInfo,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (billableCustomers.isEmpty()) {
            item {
                EmptyStateCard(
                    title = tr("No active billing members in $selectedMonthLabel", "$selectedMonthLabel মাসে কোনো সক্রিয় বিলিং সদস্য নেই", isBangla),
                    subtitle = tr(
                        "Approve members with a meal package to track calendar-month billing.",
                        "মাসিক বিলিং দেখতে সদস্য অনুমোদন করুন।",
                        isBangla
                    )
                )
            }
        } else {
            items(billableCustomers, key = { it.id }) { cust ->
                val summary = remember(
                    cust,
                    data.selectedMonth,
                    data.extraFoodEntries,
                    data.dailyBills,
                    data.absenceRequests,
                    data.payments,
                    data.billingCycles,
                    data.packages,
                    data.settings
                ) {
                    data.monthSummaryFor(cust, data.selectedMonth)
                }
                val isDailySummary = summary.billingType == BillingType.DAILY_ITEMIZED
                val mealsPerDay = remember(cust, data.packages) {
                    cust.effectiveMealsPerDay(data.packages)
                }
                val depositHeld = depositsByCustomer[cust.id]?.remainingAmountPoisha
                    ?: cust.effectiveRemainingDepositPoisha()
                MessCard(onClick = { onOpenCustomerDetail(cust.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomerAvatar(
                            name = cust.fullName,
                            imageUrl = cust.profileImageUrl,
                            size = 42.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val billingCode = cust.displayCustomerCode()
                            Text(
                                text = if (billingCode != null) "${cust.fullName}  $billingCode" else cust.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isDailySummary) {
                                    "${MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla)} • ${summary.dailyBillCount} ${tr("entries", "টি এন্ট্রি", isBangla)}"
                                } else {
                                    "${summary.packageName} • $mealsPerDay ${tr("meals/day", "বেলা/দিন", isBangla)} (${BillingCalculator.formatBdt(summary.dailyRatePoisha)}/${tr("day", "দিন", isBangla)})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusBadge(status = summary.status, isBangla = isBangla)
                            IconButton(
                                onClick = {
                                    val firstDay = summary.dailyBreakdown?.days?.firstOrNull()?.displayDate ?: selectedMonthLabel
                                    val lastDay = summary.dailyBreakdown?.days?.lastOrNull()?.displayDate ?: selectedMonthLabel
                                    val stmtCode = cust.displayCustomerCode()
                                    val statement = buildString {
                                        appendLine("${data.settings.messName} - MONTHLY BILLING STATEMENT ($selectedMonthLabel)")
                                        appendLine("Period: $firstDay → $lastDay")
                                        appendLine("Customer: ${cust.fullName}${if (stmtCode != null) " $stmtCode" else ""} (${cust.phone})")
                                        if (isDailySummary) {
                                            appendLine("Billing System: Daily Bill System")
                                            if (summary.adjustedPackageBillPoisha > 0L) {
                                                appendLine("Pre-Switch Package: ${BillingCalculator.formatBdt(summary.adjustedPackageBillPoisha)}")
                                            }
                                            appendLine("Daily Food Bills (${summary.dailyBillCount} entries): +${BillingCalculator.formatBdt(summary.dailyBillsPoisha)}")
                                            if (summary.approvedExtraFoodPoisha > 0L) {
                                                appendLine("Extra Food: +${BillingCalculator.formatBdt(summary.approvedExtraFoodPoisha)}")
                                            }
                                        } else {
                                            appendLine("Package: ${summary.packageName} ($mealsPerDay meals/day)")
                                            appendLine("Daily Rate: ${BillingCalculator.formatBdt(summary.dailyRatePoisha)}/day")
                                            appendLine("Eligible Meal Days: ${summary.eligibleBillingDays}d (Deductible Absences: ${summary.eligibleAbsenceDays}d)")
                                            appendLine("Accrued Package: ${BillingCalculator.formatBdt(summary.adjustedPackageBillPoisha)}")
                                            appendLine("Extra Food: +${BillingCalculator.formatBdt(summary.approvedExtraFoodPoisha)}")
                                        }
                                        appendLine("Total Food Bill: ${BillingCalculator.formatBdt(summary.totalBillPoisha)}")
                                        appendLine("Food Payments Verified: -${BillingCalculator.formatBdt(summary.totalPaymentsReceivedPoisha)}")
                                        appendLine("Remaining Due: ${BillingCalculator.formatBdt(summary.remainingDuePoisha)}")
                                        if (summary.advanceCreditPoisha > 0L) {
                                            appendLine("Advance Credit: ${BillingCalculator.formatBdt(summary.advanceCreditPoisha)}")
                                        }
                                        if (depositHeld > 0L) {
                                            appendLine("Security Deposit Held (Separate): ${BillingCalculator.formatBdt(depositHeld)}")
                                        }
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Monthly Statement - ${cust.fullName} ($selectedMonthLabel)")
                                        putExtra(Intent.EXTRA_TEXT, statement)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share Monthly Statement"))
                                }
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = tr("Share Statement", "স্টেটমেন্ট শেয়ার", isBangla))
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    if (isDailySummary) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${tr("Daily Bills", "দৈনিক বিল", isBangla)}: +${BillingCalculator.formatBdt(summary.dailyBillsPoisha)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SemanticInfo,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${summary.dailyBillCount} ${tr("entries", "টি এন্ট্রি", isBangla)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            val absNote = if (summary.eligibleAbsenceDays > 0) " (-${summary.eligibleAbsenceDays}d abs)" else ""
                            Text(
                                "${tr("Days", "দিন", isBangla)}: ${summary.eligibleBillingDays}d$absNote",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${tr("Pkg", "প্যাকেজ", isBangla)}: ${BillingCalculator.formatBdt(summary.adjustedPackageBillPoisha)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "${tr("Extra", "অতিরিক্ত", isBangla)}: +${BillingCalculator.formatBdt(summary.approvedExtraFoodPoisha)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SemanticInfo
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${tr("Food Bill", "খাবার বিল", isBangla)}: ${BillingCalculator.formatBdt(summary.totalBillPoisha)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${tr("Paid", "জমা", isBangla)}: ${BillingCalculator.formatBdt(summary.totalPaymentsReceivedPoisha)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = SemanticSuccess
                        )
                        Text(
                            "${tr("Due", "বকেয়া", isBangla)}: ${BillingCalculator.formatBdt(summary.remainingDuePoisha)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.remainingDuePoisha > 0L) SemanticDanger else SemanticSuccess
                        )
                    }
                    if (summary.advanceCreditPoisha > 0L) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${tr("Food Advance Credit", "খাবার অগ্রিম ক্রেডিট", isBangla)}: ${BillingCalculator.formatBdt(summary.advanceCreditPoisha)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SemanticSuccess,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (depositHeld > 0L) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${tr("Security Deposit Held (Separate)", "জামানত (আলাদা সংরক্ষিত)", isBangla)}: ${BillingCalculator.formatBdt(depositHeld)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SemanticInfo
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPaymentsScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel,
    onSelectMonth: (String) -> Unit = viewModel::selectDashboardMonth,
    onReturnToCurrentMonth: () -> Unit = viewModel::selectCurrentMonth,
    onSelectAllTime: () -> Unit = viewModel::selectAllTime,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    var search by rememberSaveable { mutableStateOf("") }
    var showRecordDialog by remember { mutableStateOf(false) }
    val activeMonth = data.activeSelectedMonth
    val isAllTime = data.isAllTimeSelected
    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    val periodPayments = remember(data.payments, data.customers, isAllTime, activeMonth, search) {
        val scoped = if (isAllTime) {
            data.payments
        } else {
            data.payments.filter { p ->
                p.paymentDate.take(7) == activeMonth || p.billingMonth == activeMonth
            }
        }
        val searched = if (search.isBlank()) {
            scoped
        } else {
            scoped.filter { p ->
                val linked = data.customerById(p.customerId.ifBlank { p.userId })
                CustomerCodeUtils.matchesCustomerSearch(
                    query = search,
                    name = p.customerName,
                    phone = linked?.phone.orEmpty(),
                    email = linked?.email,
                    customerCode = linked?.customerCode
                )
            }
        }
        searched.sortedWith(
            compareBy<com.example.data.model.PaymentRecord> { p ->
                when (p.status.lowercase()) {
                    "pending" -> 0
                    "verified" -> 1
                    "rejected" -> 2
                    else -> 3
                }
            }.thenByDescending { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.paymentDate }
                .thenBy { it.id }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showRecordDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("admin_record_payment_fab")
            ) { Icon(Icons.Outlined.Add, contentDescription = tr("Record Payment", "পেমেন্ট যোগ", isBangla)) }
        }
    ) { pad ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(pad).testTag("payments_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SharedAccountingPeriodSelector(
                    data = data,
                    isBangla = isBangla,
                    onSelectMonth = onSelectMonth,
                    onReturnToCurrentMonth = onReturnToCurrentMonth,
                    selectorTestTag = "admin_payments_month_selector",
                    allTimeTitle = tr("Show All Payments", "সকল পেমেন্ট", isBangla),
                    allTimeSubtitle = tr("Showing all payment records across all time", "সর্বকালের সকল পেমেন্ট রেকর্ড", isBangla),
                    monthSubtitle = tr("Showing payment records for $selectedMonthLabel", "$selectedMonthLabel-এর পেমেন্ট রেকর্ড", isBangla),
                    showInlineAllTimeButton = false,
                    includeAllTimeFirst = true,
                    onSelectAllTime = onSelectAllTime,
                    allTimeLabel = tr("Show All", "সকল", isBangla)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    placeholder = { Text(tr("Search payments by name, phone, or User ID...", "নাম, ফোন বা ইউজার আইডি দিয়ে পেমেন্ট খুঁজুন...", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payments_search_input")
                )
            }

            if (periodPayments.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = tr("No payment records in this period", "এই সময়ে কোনো পেমেন্ট রেকর্ড নেই", isBangla),
                        subtitle = tr("Tap + to record an advance, partial, or full food payment.", "পেমেন্ট রেকর্ড করতে + ট্যাপ করুন।", isBangla)
                    )
                }
            } else {
                items(periodPayments, key = { it.id }) { p ->
                    val isDeposit = !BillingCalculator.isFoodBillPayment(p)
                    val linkedCustomer = data.customerById(p.customerId ?: p.userId)
                    MessCard(
                        containerColor = if (isDeposit) InfoLight.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface,
                        borderColor = if (isDeposit) SemanticInfo.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CustomerAvatar(
                                name = p.customerName,
                                imageUrl = linkedCustomer?.profileImageUrl,
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                val payCode = linkedCustomer?.displayCustomerCode()
                                Text(
                                    text = if (payCode != null) "${p.customerName}  $payCode" else p.customerName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${BillingCalculator.formatDisplayDate(p.paymentDate)} • ${MessLabels.paymentMethod(p.paymentMethod, isBangla)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = MessLabels.paymentType(p.paymentType, isBangla),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isDeposit) SemanticInfo else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (isDeposit) {
                                    Text(
                                        text = tr(
                                            "Held separately • Not counted toward food bills",
                                            "আলাদাভাবে সংরক্ষিত • খাবার বিলে যোগ হয় না",
                                            isBangla
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val senderOrRef = p.displaySenderOrRef()
                                if (!senderOrRef.isNullOrBlank()) {
                                    val prefix = if (p.isLegacyRefOnly()) "TxID" else tr("Sender", "প্রেরক", isBangla)
                                    Text("$prefix: $senderOrRef", style = MaterialTheme.typography.bodySmall)
                                }
                                if (!p.notes.isNullOrBlank()) {
                                    Text(p.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    BillingCalculator.formatBdt(p.amountPoisha),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDeposit) SemanticInfo else SemanticSuccess
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusBadge(status = p.status, isBangla = isBangla)
                            }
                        }
                        if (p.status == "pending") {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.verifyOrRejectPayment(p, false) },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SemanticDanger),
                                    modifier = Modifier.weight(1f)
                                ) { Text(tr("Reject", "বাতিল", isBangla)) }
                                Button(
                                    onClick = { viewModel.verifyOrRejectPayment(p, true) },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f)
                                ) { Text(tr("Verify", "যাচাই করুন", isBangla)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRecordDialog && data.customers.isNotEmpty()) {
        RecordPaymentAdminDialog(
            customers = data.customers,
            initialCustomer = null,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showRecordDialog = false },
            onSubmit = { cust, amount, method, type, senderVal, date, notes ->
                val isBank = method.equals("bank_transfer", ignoreCase = true)
                viewModel.recordDirectPayment(
                    customer = cust,
                    billingMonth = date.take(7),
                    amountPoisha = amount,
                    paymentMethod = method,
                    paymentType = type,
                    transactionRef = null,
                    paymentDate = date,
                    notes = notes,
                    senderNumber = if (!isBank && method != "cash") senderVal else null,
                    senderAccount = if (isBank) senderVal else null
                ) {
                    showRecordDialog = false
                }
            }
        )
    }
}

@Composable
fun AdminReportsScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    onSelectMonth: (String) -> Unit = {},
    onReturnToCurrentMonth: () -> Unit = {},
    onSelectAllTime: () -> Unit = {},
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val isAllTime = data.isAllTimeSelected
    val activeMonth = data.activeSelectedMonth
    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }
    val periodScopeLabel = if (isAllTime) tr("All Time", "সর্বমোট", isBangla) else selectedMonthLabel
    val billableCustomers = data.monthlyBillableCustomers
    val depositsByCustomer = remember(data.securityDeposits) {
        data.securityDeposits.associateBy { it.customerId }
    }
    val totalEligibleDays = remember(billableCustomers, activeMonth, data.absenceRequests, data.dailyBills, data.settings) {
        billableCustomers.sumOf { data.monthSummaryFor(it, activeMonth).eligibleBillingDays }
    }
    val totalExcludedAbsenceDays = remember(billableCustomers, activeMonth, data.absenceRequests, data.dailyBills, data.settings) {
        billableCustomers.sumOf { data.monthSummaryFor(it, activeMonth).eligibleAbsenceDays }
    }
    val allTimeSummary = if (isAllTime) data.allTimeSummary else null
    val reportPackageRevenue = allTimeSummary?.totalPackageRevenuePoisha ?: data.monthlyPackageRevenuePoisha
    val reportDailyBills = allTimeSummary?.totalDailyBillsPoisha ?: data.monthlyDailyBillsSalesPoisha
    val reportExtraFood = allTimeSummary?.totalExtraFoodSalesPoisha ?: data.monthlyExtraFoodSalesPoisha
    val reportCollectedPayments = allTimeSummary?.totalFoodPaymentsPoisha ?: data.monthlyCollectedPaymentsPoisha
    val reportOutstandingDues = allTimeSummary?.totalOutstandingDuesPoisha ?: data.monthlyOutstandingDuesPoisha

    val scopedAuditLogs = remember(data.auditLogs, isAllTime, activeMonth) {
        if (isAllTime) {
            data.auditLogs
        } else {
            val tz = java.util.TimeZone.getTimeZone("Asia/Dhaka")
            val cal = java.util.Calendar.getInstance(tz)
            data.auditLogs.filter { log ->
                val ts = log.createdAt ?: return@filter false
                cal.timeInMillis = ts.toDate().time
                val ym = String.format(java.util.Locale.US, "%04d-%02d", cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1)
                ym == activeMonth
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(tr("Financial Reports", "আর্থিক রিপোর্ট", isBangla)) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(tr("Audit Logs", "অডিট লগ", isBangla)) })
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("reports_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SharedAccountingPeriodSelector(
                    data = data,
                    isBangla = isBangla,
                    onSelectMonth = onSelectMonth,
                    onReturnToCurrentMonth = onReturnToCurrentMonth,
                    selectorTestTag = "reports_month_selector",
                    allTimeTitle = tr("All Time Report", "সর্বমোট রিপোর্ট", isBangla),
                    allTimeSubtitle = if (tab == 0) {
                        tr("Showing cumulative financial report", "সর্বমোট আর্থিক রিপোর্ট", isBangla)
                    } else {
                        tr("Showing all audit logs (${scopedAuditLogs.size})", "সকল অডিট লগ (${scopedAuditLogs.size})", isBangla)
                    },
                    monthSubtitle = if (tab == 0) {
                        tr("Monthly report for $selectedMonthLabel", "$selectedMonthLabel-এর মাসিক রিপোর্ট", isBangla)
                    } else {
                        tr("Audit logs in $selectedMonthLabel (${scopedAuditLogs.size})", "$selectedMonthLabel-এর অডিট লগ (${scopedAuditLogs.size})", isBangla)
                    },
                    includeAllTimeFirst = true,
                    onSelectAllTime = onSelectAllTime
                )
            }

            if (tab == 0) {
                item {
                    MessCard {
                        SectionHeader(
                            title = if (isAllTime) {
                                tr("All Time Billing Summary", "সর্বমোট বিলিং সারসংক্ষেপ", isBangla)
                            } else {
                                "${tr("Monthly Billing Summary", "মাসিক বিলিং সারসংক্ষেপ", isBangla)} ($selectedMonthLabel)"
                            }
                        )
                        Text(
                            text = if (isAllTime) {
                                "${tr("Period", "সময়কাল", isBangla)}: $periodScopeLabel • ${data.allTimeSummary.elapsedMonthsCount} ${tr("month(s)", "মাস", isBangla)}"
                            } else {
                                "$activeMonth • $totalEligibleDays ${tr("billable days", "বিলযোগ্য দিন", isBangla)} • $totalExcludedAbsenceDays ${tr("deductible absence days", "ছুটির দিন বাদ", isBangla)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        ReportRow(tr("Net Meal Package Revenue", "নিট প্যাকেজ আয়", isBangla), BillingCalculator.formatBdt(reportPackageRevenue))
                        ReportRow(tr("Daily Food Bills", "দৈনিক খাবার বিল", isBangla), BillingCalculator.formatBdt(reportDailyBills))
                        ReportRow(tr("Extra Food Sales", "অতিরিক্ত খাবার বিক্রি", isBangla), BillingCalculator.formatBdt(reportExtraFood))
                        ReportRow(tr("Food Payments Collected", "খাবার পেমেন্ট আদায়", isBangla), BillingCalculator.formatBdt(reportCollectedPayments))
                        ReportRow(tr("Outstanding Food Dues", "মোট বকেয়া", isBangla), BillingCalculator.formatBdt(reportOutstandingDues))
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                val csv = buildString {
                                    appendLine("Month,Customer,Phone,BillingType,Package,MealsPerDay,DailyRate,EligibleDays,DeductibleAbsenceDays,NetPackageCharge,DailyBills,ExtraFood,TotalFoodBill,FoodPaid,Due,AdvanceCredit,SecurityDepositHeld,Status")
                                    billableCustomers.forEach { cust ->
                                        val summary = data.monthSummaryFor(cust, activeMonth)
                                        val mealsPerDay = if (summary.billingType == BillingType.DAILY_ITEMIZED) 0 else cust.effectiveMealsPerDay(data.packages)
                                        val depositHeld = depositsByCustomer[cust.id]?.remainingAmountPoisha
                                            ?: cust.effectiveRemainingDepositPoisha()
                                        appendLine(
                                            "\"$activeMonth\",\"${cust.fullName}\",\"${cust.phone}\",\"${summary.billingType.key}\",\"${summary.packageName}\",$mealsPerDay,${summary.dailyRatePoisha / 100.0},${summary.eligibleBillingDays},${summary.eligibleAbsenceDays},${summary.adjustedPackageBillPoisha / 100.0},${summary.dailyBillsPoisha / 100.0},${summary.approvedExtraFoodPoisha / 100.0},${summary.totalBillPoisha / 100.0},${summary.totalPaymentsReceivedPoisha / 100.0},${summary.remainingDuePoisha / 100.0},${summary.advanceCreditPoisha / 100.0},${depositHeld / 100.0},${summary.status}"
                                        )
                                    }
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "Mess_Manager_Monthly_Report_${activeMonth}.csv")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(intent, "Export CSV Report"))
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Export Monthly CSV Report", "মাসিক CSV রিপোর্ট এক্সপোর্ট", isBangla))
                        }
                    }
                }
                item {
                    MessCard(
                        containerColor = InfoLight.copy(alpha = 0.45f),
                        borderColor = SemanticInfo.copy(alpha = 0.35f)
                    ) {
                        SectionHeader(title = tr("Security Deposits Summary (Separate)", "জামানত সারসংক্ষেপ (আলাদা)", isBangla))
                        Spacer(modifier = Modifier.height(8.dp))
                        ReportRow(tr("Total Security Deposits Held", "মোট সংরক্ষিত জামানত", isBangla), BillingCalculator.formatBdt(data.totalSecurityDepositsHeldPoisha))
                        ReportRow(tr("Total Deposits Refunded", "মোট ফেরতকৃত জামানত", isBangla), BillingCalculator.formatBdt(data.totalDepositRefundsPoisha))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tr(
                                "Security deposits are tracked separately from daily food billing, package revenue, and dues.",
                                "জামানত দৈনিক খাবার বিল, প্যাকেজ আয় এবং বকেয়ার হিসাব থেকে সম্পূর্ণ আলাদাভাবে সংরক্ষিত হয়।",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                if (scopedAuditLogs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr("No audit logs in $periodScopeLabel", "$periodScopeLabel-এ কোনো অডিট লগ নেই", isBangla),
                            subtitle = tr("Administrative updates and financial reviews are logged here.", "গুরুত্বপূর্ণ পরিবর্তনসমূহ এখানে সংরক্ষিত হয়।", isBangla)
                        )
                    }
                } else {
                    items(scopedAuditLogs, key = { it.id }) { log ->
                        MessCard {
                            Text(log.action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                            Text("By ${log.actorName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AdminSettingsScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel,
    updateUiState: com.example.update.UpdateUiState? = null,
    onCheckForUpdates: () -> Unit = {},
    onStartUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onSwitchToMemberPreview: () -> Unit,
    onSignOut: () -> Unit
) {
    var messName by remember(data.settings.messName) { mutableStateOf(data.settings.messName) }
    var address by remember(data.settings.address) { mutableStateOf(data.settings.address) }
    var phone by remember(data.settings.phone) { mutableStateOf(data.settings.phone) }
    var absenceMode by remember(data.settings.absenceMode) { mutableStateOf(data.settings.absenceMode) }
    var daysStr by remember(data.settings.defaultDaysInMonth) { mutableStateOf(data.settings.defaultDaysInMonth.toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            MessCard {
                Text(tr("Mess Business Settings", "মেস সেটিংস", isBangla), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(value = messName, onValueChange = { messName = it }, label = { Text(tr("Mess / Hotel Name", "মেসের নাম", isBangla)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(tr("Address", "ঠিকানা", isBangla)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(tr("Contact Phone", "ফোন", isBangla)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(10.dp))
                Text(tr("Absence Calculation Mode", "অনুপস্থিতি হিসাবের ধরন", isBangla), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = absenceMode == "full_day", onClick = { absenceMode = "full_day" }, label = { Text(tr("Full-Day", "পূর্ণ দিন", isBangla)) })
                    FilterChip(selected = absenceMode == "meal_wise", onClick = { absenceMode = "meal_wise" }, label = { Text(tr("Meal-Wise", "বেলা অনুযায়ী", isBangla)) })
                }
                OutlinedTextField(
                    value = daysStr,
                    onValueChange = { daysStr = it.filter { c -> c.isDigit() } },
                    label = { Text(tr("Daily Billing Divisor (Days/Month, 28-31)", "দৈনিক বিলিং দিন ভাজক (২৮-৩১)", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        viewModel.updateSettings(messName, address, phone, absenceMode, (daysStr.toLongOrNull() ?: 30L).coerceIn(28L, 31L))
                    },
                    enabled = !isBusy && messName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) { Text(tr("Save Settings", "সেটিংস সংরক্ষণ করুন", isBangla)) }
            }
        }

        item {
            MessCard {
                Text(tr("Language / ভাষা", "ভাষা / Language", isBangla), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(selected = !isBangla, onClick = { viewModel.toggleLanguage(false) }, label = { Text("English") })
                    FilterChip(selected = isBangla, onClick = { viewModel.toggleLanguage(true) }, label = { Text("বাংলা") })
                }
            }
        }

        if (updateUiState != null) {
            item {
                com.example.ui.update.AppVersionUpdatesCard(
                    uiState = updateUiState,
                    isBangla = isBangla,
                    onCheckForUpdates = onCheckForUpdates,
                    onStartUpdate = onStartUpdate,
                    onCancelDownload = onCancelUpdateDownload
                )
            }
        }

        item {
            StaffProfileSettingsCard(
                data = data,
                isBangla = isBangla,
                isBusy = isBusy,
                onSave = { displayName, personalPhone ->
                    viewModel.updateOwnStaffProfile(displayName, personalPhone)
                }
            )
        }

        if (data.isRootOwner) {
            item {
                PaymentAccountsSettingsCard(
                    initialConfig = data.paymentAccounts,
                    isRootOwner = data.isRootOwner,
                    isBangla = isBangla,
                    isBusy = isBusy,
                    onSave = { config ->
                        viewModel.savePaymentAccounts(config)
                    }
                )
            }
            item {
                AuthorizedAdminsSettingsCard(
                    data = data,
                    isBangla = isBangla,
                    isBusy = isBusy,
                    viewModel = viewModel
                )
            }
        }

        item {
            OutlinedButton(
                onClick = { viewModel.seedDefaults() },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text(tr("Seed Default Packages & Menus", "ডিফল্ট প্যাকেজ ও মেনু লোড করুন", isBangla))
            }
        }

        item {
            OutlinedButton(
                onClick = onSwitchToMemberPreview,
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text(tr("Preview Customer Portal", "সদস্য পোর্টাল প্রিভিউ দেখুন", isBangla))
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SemanticDanger),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(tr("Sign Out", "সাইন আউট", isBangla))
            }
        }
    }
}

@Composable
fun StaffProfileSettingsCard(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    onSave: (fullName: String, personalPhone: String) -> Unit
) {
    var displayName by remember(data.currentAdminName) { mutableStateOf(data.currentAdminName) }
    var personalPhone by remember(data.currentAdminPhone) { mutableStateOf(data.currentAdminPhone) }
    var formError by remember { mutableStateOf<String?>(null) }

    MessCard(modifier = Modifier.testTag("staff_profile_settings_card")) {
        Text(
            text = tr("My Profile (Name & Personal Phone)", "আমার প্রোফাইল (নাম ও ব্যক্তিগত ফোন)", isBangla),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tr(
                "Used on rejection notices sent to customers (separate from the global mess shop phone).",
                "সদস্যদের প্রত্যাখ্যান বার্তায় আপনার নিজের নাম ও ব্যক্তিগত ফোন দেখানো হবে (মেস শপের নম্বর নয়)।",
                isBangla
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it; formError = null },
            label = { Text(tr("Display Name *", "প্রদর্শিত নাম *", isBangla)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("staff_profile_name_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = personalPhone,
            onValueChange = { personalPhone = it; formError = null },
            label = { Text(tr("Personal Phone Number (BD)", "ব্যক্তিগত মোবাইল নম্বর", isBangla)) },
            placeholder = { Text("01712345678") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("staff_profile_phone_input")
        )
        if (formError != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formError ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("staff_profile_error")
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = {
                val cleanName = displayName.trim()
                val cleanPhone = personalPhone.trim()
                if (cleanName.isEmpty()) {
                    formError = tr("Display name is required.", "নাম আবশ্যক।", isBangla)
                } else if (cleanPhone.isNotEmpty() && PhoneUtils.formatToE164("+880", cleanPhone, isBangla).isFailure) {
                    formError = tr(
                        "Enter a valid Bangladesh phone number (e.g. 01712345678).",
                        "সঠিক বাংলাদেশি মোবাইল নম্বর দিন (যেমন 01712345678)।",
                        isBangla
                    )
                } else {
                    formError = null
                    onSave(cleanName, cleanPhone)
                }
            },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("staff_profile_save_button")
        ) {
            Text(tr("Save My Profile", "প্রোফাইল সংরক্ষণ করুন", isBangla))
        }
    }
}

@Composable
fun PaymentAccountsSettingsCard(
    initialConfig: PaymentAccountsConfig,
    isRootOwner: Boolean,
    isBangla: Boolean,
    isBusy: Boolean,
    onSave: (PaymentAccountsConfig) -> Unit
) {
    if (!isRootOwner) return
    var bkashNumber by remember(initialConfig.bkashNumber) { mutableStateOf(initialConfig.bkashNumber) }
    var nagadNumber by remember(initialConfig.nagadNumber) { mutableStateOf(initialConfig.nagadNumber) }
    var rocketNumber by remember(initialConfig.rocketNumber) { mutableStateOf(initialConfig.rocketNumber) }
    var bankAccountNumber by remember(initialConfig.bankAccountNumber) { mutableStateOf(initialConfig.bankAccountNumber) }
    var bankName by remember(initialConfig.bankName) { mutableStateOf(initialConfig.bankName) }
    var bankBranch by remember(initialConfig.bankBranch) { mutableStateOf(initialConfig.bankBranch) }
    var accountHolderName by remember(initialConfig.accountHolderName) { mutableStateOf(initialConfig.accountHolderName) }
    var formError by remember { mutableStateOf<String?>(null) }

    MessCard(modifier = Modifier.testTag("payment_accounts_settings_card")) {
        Text(
            text = tr("Payment Accounts / Receive Numbers (Owner Only)", "পেমেন্ট গ্রহণ নম্বর (শুধুমাত্র মালিক)", isBangla),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tr(
                "Customers see these accounts as read-only in their Profile.",
                "সদস্যরা তাদের প্রোফাইলে এই নম্বরগুলো শুধু দেখার ও কপি করার জন্য পাবে।",
                isBangla
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = bkashNumber,
            onValueChange = { bkashNumber = it; formError = null },
            label = { Text(tr("bKash Number", "bKash নম্বর", isBangla)) },
            placeholder = { Text("017XXXXXXXX") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_bkash_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = nagadNumber,
            onValueChange = { nagadNumber = it; formError = null },
            label = { Text(tr("Nagad Number", "Nagad নম্বর", isBangla)) },
            placeholder = { Text("017XXXXXXXX") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_nagad_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = rocketNumber,
            onValueChange = { rocketNumber = it; formError = null },
            label = { Text(tr("Rocket Number", "Rocket নম্বর", isBangla)) },
            placeholder = { Text("017XXXXXXXXX") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_rocket_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = bankAccountNumber,
            onValueChange = { bankAccountNumber = it; formError = null },
            label = { Text(tr("Bank Account Number", "ব্যাংক অ্যাকাউন্ট নম্বর", isBangla)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_bank_account_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = bankName,
            onValueChange = { bankName = it; formError = null },
            label = { Text(tr("Bank Name (Optional)", "ব্যাংকের নাম (ঐচ্ছিক)", isBangla)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_bank_name_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = bankBranch,
            onValueChange = { bankBranch = it; formError = null },
            label = { Text(tr("Branch Name (Optional)", "শাখার নাম (ঐচ্ছিক)", isBangla)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_bank_branch_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = accountHolderName,
            onValueChange = { accountHolderName = it; formError = null },
            label = { Text(tr("Account Holder Name (Optional)", "অ্যাকাউন্ট হোল্ডারের নাম (ঐচ্ছিক)", isBangla)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_account_holder_input")
        )
        if (formError != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formError ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("payment_accounts_error")
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = {
                val b = bkashNumber.trim()
                val n = nagadNumber.trim()
                val r = rocketNumber.trim()
                when {
                    b.isNotEmpty() && !MessLabels.isValidPaymentSender("bkash", b) -> {
                        formError = tr("Enter a valid bKash number (8-15 digits).", "সঠিক bKash নম্বর দিন (৮-১৫ সংখ্যা)।", isBangla)
                    }
                    n.isNotEmpty() && !MessLabels.isValidPaymentSender("nagad", n) -> {
                        formError = tr("Enter a valid Nagad number (8-15 digits).", "সঠিক Nagad নম্বর দিন (৮-১৫ সংখ্যা)।", isBangla)
                    }
                    r.isNotEmpty() && !MessLabels.isValidPaymentSender("rocket", r) -> {
                        formError = tr("Enter a valid Rocket number (8-15 digits).", "সঠিক Rocket নম্বর দিন (৮-১৫ সংখ্যা)।", isBangla)
                    }
                    else -> {
                        formError = null
                        onSave(
                            PaymentAccountsConfig(
                                bkashNumber = b,
                                nagadNumber = n,
                                rocketNumber = r,
                                bankAccountNumber = bankAccountNumber.trim(),
                                bankName = bankName.trim(),
                                bankBranch = bankBranch.trim(),
                                accountHolderName = accountHolderName.trim()
                            )
                        )
                    }
                }
            },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_payment_accounts_button")
        ) {
            Text(tr("Save Payment Accounts", "পেমেন্ট নম্বর সংরক্ষণ করুন", isBangla))
        }
    }
}

@Composable
private fun AuthorizedAdminsSettingsCard(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel
) {
    if (!data.isRootOwner) return
    var showAddDialog by remember { mutableStateOf(false) }

    MessCard(modifier = Modifier.testTag("authorized_admins_settings_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("Authorized Admins (Owner Control)", "অনুমোদিত অ্যাডমিন ব্যবস্থাপনা", isBangla),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tr("Root Owner: mdmanikofficial0@gmail.com", "মূল মালিক: mdmanikofficial0@gmail.com", isBangla),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = { showAddDialog = true },
                enabled = !isBusy,
                modifier = Modifier.testTag("open_grant_admin_dialog_button")
            ) {
                Text(tr("Add Admin", "অ্যাডমিন যোগ", isBangla))
            }
        }

        if (data.authorizedAdmins.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = tr("No additional admins added yet.", "অতিরিক্ত কোনো অ্যাডমিন যোগ করা হয়নি।", isBangla),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                data.authorizedAdmins.forEach { adm ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(adm.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = listOfNotNull(adm.email?.takeIf { it.isNotBlank() }, adm.uid).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (adm.uid != data.userAccount?.userId) {
                            TextButton(
                                onClick = { viewModel.revokeAdminAccess(adm.uid) },
                                enabled = !isBusy
                            ) {
                                Text(tr("Revoke", "বাতিল", isBangla), color = SemanticDanger)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        GrantAdminAccessDialog(
            data = data,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showAddDialog = false },
            onGrantAccess = { uid, label, email ->
                viewModel.grantAdminAccess(uid, label, email) {
                    showAddDialog = false
                }
            }
        )
    }
}

@Composable
fun GrantAdminAccessDialog(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onGrantAccess: (targetUid: String, label: String, email: String?) -> Unit
) {
    if (!data.isRootOwner) return

    var searchQuery by remember { mutableStateOf("") }
    var selectedCustomerUid by remember { mutableStateOf<String?>(null) }
    var label by remember { mutableStateOf("") }

    val existingAdminIds = remember(data.authorizedAdmins) {
        data.authorizedAdmins.map { it.uid }.toSet()
    }

    val evaluatedCustomers = remember(data.customers, data.isRootOwner, data.currentAdminId, existingAdminIds) {
        data.customers
            .filter { it.userId != data.currentAdminId && it.userId !in existingAdminIds }
            .map { cust ->
                cust to AdminPromotionValidator.evaluateCustomerEligibility(
                    customer = cust,
                    isActorRootOwner = data.isRootOwner,
                    actorUid = data.currentAdminId,
                    existingAdminUids = existingAdminIds
                )
            }
    }

    val queryFiltered = remember(evaluatedCustomers, searchQuery) {
        if (searchQuery.isBlank()) evaluatedCustomers
        else evaluatedCustomers.filter { (cust, _) ->
            CustomerCodeUtils.matchesCustomerSearch(
                query = searchQuery,
                name = cust.fullName,
                phone = cust.phone,
                email = cust.email,
                customerCode = cust.customerCode
            )
        }
    }

    val eligibleCandidates = remember(queryFiltered) {
        queryFiltered
            .filter { (_, result) -> result is AdminPromotionEligibilityResult.Eligible }
            .map { (cust, _) -> cust }
            .sortedBy { it.fullName.lowercase() }
    }

    val ineligibleMatches = remember(queryFiltered, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else queryFiltered.mapNotNull { (cust, result) ->
            (result as? AdminPromotionEligibilityResult.Ineligible)?.let { cust to it }
        }
    }

    val selectedCustomer = remember(selectedCustomerUid, data.customers) {
        selectedCustomerUid?.let { uid ->
            data.customers.firstOrNull { it.userId == uid || it.id == uid }
        }
    }
    val selectedEligibility = remember(selectedCustomer, data.isRootOwner, data.currentAdminId, existingAdminIds) {
        if (selectedCustomer == null) null
        else AdminPromotionValidator.evaluateCustomerEligibility(
            customer = selectedCustomer,
            isActorRootOwner = data.isRootOwner,
            actorUid = data.currentAdminId,
            existingAdminUids = existingAdminIds
        )
    }
    val canConfirm = !isBusy &&
        selectedCustomer != null &&
        selectedEligibility is AdminPromotionEligibilityResult.Eligible &&
        label.trim().length in 1..100

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("grant_admin_dialog"),
        title = { Text(tr("Grant Admin Access", "অ্যাডমিন অনুমোদন দিন", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = tr(
                        "Only verified customers with Active status can be promoted to Admin.",
                        "শুধুমাত্র সক্রিয় (Active) স্ট্যাটাসের নিবন্ধিত গ্রাহকদেরই অ্যাডমিন করা যাবে।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    enabled = !isBusy,
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    placeholder = { Text(tr("Search by name, phone, email, or User ID...", "নাম, ফোন, ইমেইল বা ইউজার আইডি দিয়ে খুঁজুন...", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_promote_search_input")
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (eligibleCandidates.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = tr("No eligible Active customers", "যোগ্য কোনো সক্রিয় গ্রাহক নেই", isBangla),
                                subtitle = tr(
                                    "Pending, Inactive, Closed, Rejected, and unlinked accounts cannot be promoted.",
                                    "Pending, Inactive, Closed, Rejected বা লিংকহীন অ্যাকাউন্ট অ্যাডমিন করা যাবে না।",
                                    isBangla
                                )
                            )
                        }
                    } else {
                        items(eligibleCandidates, key = { it.userId }) { cust ->
                            val isSelected = selectedCustomerUid == cust.userId
                            MessCard(
                                onClick = {
                                    if (!isBusy) {
                                        selectedCustomerUid = cust.userId
                                        label = cust.fullName
                                    }
                                },
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.testTag("eligible_admin_candidate_${cust.userId}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CustomerAvatar(
                                            name = cust.fullName,
                                            imageUrl = cust.profileImageUrl,
                                            size = 36.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            val candCode = cust.displayCustomerCode()
                                            Text(
                                                text = if (candCode != null) "${cust.fullName}  $candCode" else cust.fullName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = cust.packageName.ifBlank { cust.phone.ifBlank { cust.userId } },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusBadge(status = cust.normalizedStatus(), isBangla = isBangla)
                                }
                            }
                        }
                    }

                    if (ineligibleMatches.isNotEmpty()) {
                        item {
                            Text(
                                text = tr("Ineligible Matches", "অযোগ্য গ্রাহক", isBangla),
                                style = MaterialTheme.typography.labelMedium,
                                color = SemanticDanger,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(ineligibleMatches, key = { it.first.id }) { (cust, ineligible) ->
                            MessCard(
                                onClick = null,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.testTag("ineligible_admin_candidate_${cust.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        val ineligCode = cust.displayCustomerCode()
                                        Text(
                                            text = if (ineligCode != null) "${cust.fullName}  $ineligCode" else cust.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isBangla) ineligible.reasonBn else ineligible.reasonEn,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SemanticDanger
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusBadge(status = cust.normalizedStatus(), isBangla = isBangla)
                                }
                            }
                        }
                    }
                }

                if (selectedCustomer != null) {
                    if (selectedEligibility is AdminPromotionEligibilityResult.Ineligible) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_admin_ineligible_error")
                        ) {
                            Text(
                                text = if (isBangla) selectedEligibility.reasonBn else selectedEligibility.reasonEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            enabled = !isBusy,
                            label = { Text(tr("Admin Name / Label", "অ্যাডমিনের নাম", isBangla)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_admin_label_input")
                        )
                        Text(
                            text = listOfNotNull(
                                selectedCustomer.email?.takeIf { it.isNotBlank() },
                                "UID: ${selectedCustomer.userId}"
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = selectedCustomer ?: return@Button
                    onGrantAccess(target.userId, label.trim(), target.email)
                },
                enabled = canConfirm,
                modifier = Modifier.testTag("confirm_grant_admin_button")
            ) {
                Text(tr("Grant Access", "অনুমোদন দিন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = { if (!isBusy) onDismiss() }, enabled = !isBusy) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )
}
