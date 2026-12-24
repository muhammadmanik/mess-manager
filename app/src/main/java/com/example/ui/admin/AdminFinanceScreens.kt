package com.example.ui.admin

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AdminRegistrationPinConfig
import com.example.data.model.AdminRegistrationRequest
import com.example.data.model.PaymentAccountsConfig
import com.example.data.model.PaymentRecord
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.MessCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.messDangerButtonColors
import com.example.ui.components.messDangerOutlinedBorder
import com.example.ui.components.messDangerOutlinedButtonColors
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.theme.DangerLight
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SurfaceSecondary
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.ContactAdminOption
import com.example.util.BillingCalculator
import com.example.util.CustomerCodeUtils
import com.example.util.MessLabels
import com.example.util.PhoneUtils
import com.example.util.tr

private data class AbsenceCustomerSummary(
    val customer: CustomerProfile,
    val totalRequests: Int,
    val pendingCount: Int,
    val approvedCount: Int,
    val approvedDays: Long,
    val totalDeductionPoisha: Long,
    val latestTimestampSec: Long
)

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
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Customers, 1 = Absence Request List
    var search by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf("all") } // all, approved, rejected, pending
    var selectedCustomerId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var chosenCustomer by remember { mutableStateOf<CustomerProfile?>(null) }
    var recordingAbsenceFor by remember { mutableStateOf<CustomerProfile?>(null) }
    var editingAbsence by remember { mutableStateOf<com.example.data.model.AbsenceRequest?>(null) }

    val customerListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val detailListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val monthlyCustomers = remember(data.customers) {
        data.customers.filter { it.isMonthlyPackage() }
    }
    val activeMonth = data.activeSelectedMonth
    val isAllTime = data.isAllTimeSelected
    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    val scopedAbsences = remember(data.absenceRequests, isAllTime, activeMonth) {
        if (isAllTime) {
            data.absenceRequests
        } else {
            data.absenceRequests.filter { req ->
                req.billingMonth == activeMonth ||
                    req.startDate.take(7) == activeMonth ||
                    req.endDate.take(7) == activeMonth
            }
        }
    }

    val customerSummaries = remember(data.customers, scopedAbsences, search) {
        val absencesByCustomer = scopedAbsences.groupBy { it.customerId.ifBlank { it.userId } }
        val eligibleCustomers = data.customers.filter { cust ->
            cust.isMonthlyPackage() || absencesByCustomer.containsKey(cust.id)
        }
        eligibleCustomers
            .filter { cust ->
                search.isBlank() || CustomerCodeUtils.matchesCustomerSearch(
                    query = search,
                    name = cust.fullName,
                    phone = cust.phone,
                    email = cust.email,
                    customerCode = cust.customerCode
                )
            }
            .map { cust ->
                val reqs = absencesByCustomer[cust.id].orEmpty()
                val approved = reqs.filter { it.status.equals("approved", ignoreCase = true) }
                AbsenceCustomerSummary(
                    customer = cust,
                    totalRequests = reqs.size,
                    pendingCount = reqs.count { it.status.equals("pending", ignoreCase = true) },
                    approvedCount = approved.size,
                    approvedDays = approved.sumOf { it.daysCount },
                    totalDeductionPoisha = approved.sumOf { it.deductionPoisha },
                    latestTimestampSec = reqs.maxOfOrNull { it.createdAt?.seconds ?: 0L } ?: 0L
                )
            }
            .sortedWith(
                compareByDescending<AbsenceCustomerSummary> { it.pendingCount > 0 }
                    .thenByDescending { it.latestTimestampSec }
                    .thenByDescending { it.totalRequests }
                    .thenBy { it.customer.fullName.lowercase() }
            )
    }

    val filteredAbsences = remember(scopedAbsences, data.customers, search, statusFilter) {
        val searched = if (search.isBlank()) {
            scopedAbsences
        } else {
            scopedAbsences.filter { req ->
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
        val statusFiltered = if (statusFilter == "all") {
            searched
        } else {
            searched.filter { it.status.equals(statusFilter, ignoreCase = true) }
        }
        statusFiltered.sortedWith(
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

    val approvedPeriodAbsences = remember(scopedAbsences) {
        scopedAbsences.filter { it.status.equals("approved", ignoreCase = true) }
    }
    val totalApprovedDeductionPoisha = remember(approvedPeriodAbsences) {
        approvedPeriodAbsences.sumOf { it.deductionPoisha }
    }
    val totalApprovedDays = remember(approvedPeriodAbsences) {
        approvedPeriodAbsences.sumOf { it.daysCount }
    }

    val selectedCustomer = remember(selectedCustomerId, data.customers) {
        selectedCustomerId?.let { id -> data.customers.firstOrNull { it.id == id } }
    }

    if (selectedCustomer != null) {
        BackHandler { selectedCustomerId = null }
        val custAbsences = remember(scopedAbsences, selectedCustomer.id) {
            scopedAbsences
                .filter { (it.customerId.ifBlank { it.userId }) == selectedCustomer.id }
                .sortedWith(
                    compareBy<com.example.data.model.AbsenceRequest> { req ->
                        when (req.status.lowercase()) {
                            "pending" -> 0
                            "approved" -> 1
                            "rejected" -> 2
                            else -> 3
                        }
                    }.thenByDescending { it.createdAt?.seconds ?: 0L }
                        .thenByDescending { it.startDate }
                )
        }
        val custApproved = remember(custAbsences) { custAbsences.filter { it.status.equals("approved", ignoreCase = true) } }
        val custDays = remember(custApproved) { custApproved.sumOf { it.daysCount } }
        val custDeduction = remember(custApproved) { custApproved.sumOf { it.deductionPoisha } }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            floatingActionButton = {
                if (selectedCustomer.status != "closed") {
                    FloatingActionButton(
                        onClick = { recordingAbsenceFor = selectedCustomer },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("absence_customer_detail_add_fab")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = tr("Record Absence", "ছুটি যোগ করুন", isBangla))
                    }
                }
            }
        ) { pad ->
            LazyColumn(
                state = detailListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .testTag("absence_customer_detail_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { selectedCustomerId = null },
                            modifier = Modifier.testTag("absence_customer_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = tr("Back", "পেছনে যান", isBangla)
                            )
                        }
                        CustomerAvatar(
                            name = selectedCustomer.fullName,
                            imageUrl = selectedCustomer.profileImageUrl,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedCustomer.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedCustomer.phone.ifBlank { tr("No phone", "ফোন নেই", isBangla) },
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        selectedCustomer.displayCustomerCode()?.let { code ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = code,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SharedAccountingPeriodSelector(
                        data = data,
                        isBangla = isBangla,
                        onSelectMonth = onSelectMonth,
                        onReturnToCurrentMonth = onReturnToCurrentMonth,
                        selectorTestTag = "absence_customer_detail_month_selector",
                        allTimeTitle = tr("Show All Absences", "সকল ছুটির আবেদন", isBangla),
                        allTimeSubtitle = tr("Showing all absence requests for ${selectedCustomer.fullName}", "${selectedCustomer.fullName}-এর সকল ছুটির আবেদন", isBangla),
                        monthSubtitle = tr("Showing $selectedMonthLabel absences for ${selectedCustomer.fullName}", "$selectedMonthLabel-এ ${selectedCustomer.fullName}-এর ছুটি", isBangla),
                        showInlineAllTimeButton = false,
                        includeAllTimeFirst = true,
                        onSelectAllTime = onSelectAllTime,
                        allTimeLabel = tr("Show All", "সকল", isBangla)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    AbsenceDeductionSummaryCard(
                        title = tr("Approved Absence Deduction Summary", "অনুমোদিত ছুটির কর্তনের সারসংক্ষেপ", isBangla),
                        periodLabel = if (isAllTime) tr("Show All Total", "সকল মোট", isBangla) else selectedMonthLabel,
                        approvedCount = custApproved.size,
                        approvedDays = custDays,
                        totalDeductionPoisha = custDeduction,
                        isBangla = isBangla
                    )
                }

                if (custAbsences.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr("No absence requests", "কোনো ছুটির আবেদন নেই", isBangla),
                            subtitle = tr("Tap + to record an absence for ${selectedCustomer.fullName}.", "${selectedCustomer.fullName}-এর ছুটি যোগ করতে + ট্যাপ করুন।", isBangla)
                        )
                    }
                } else {
                    items(custAbsences, key = { it.id }) { req ->
                        AdminAbsenceRequestCard(
                            req = req,
                            linkedCustomer = selectedCustomer,
                            isBangla = isBangla,
                            isBusy = isBusy,
                            onApprove = { viewModel.reviewAbsenceRequest(req, true, data.settings, data.customers, data.packages) },
                            onReject = { viewModel.reviewAbsenceRequest(req, false, data.settings, data.customers, data.packages) },
                            onEdit = { editingAbsence = req }
                        )
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            tr("Customers", "গ্রাহকবৃন্দ", isBangla),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("absence_tab_customers")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            tr("Absence Request List", "ছুটির আবেদনের তালিকা", isBangla),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("absence_tab_requests")
                )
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
                    state = if (selectedTab == 0) customerListState else listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad)
                        .testTag(if (selectedTab == 0) "absences_customers_list" else "absences_lazy_column"),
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
                            placeholder = {
                                Text(tr("Search by name, phone, or User ID...", "নাম, ফোন বা ইউজার আইডি দিয়ে খুঁজুন...", isBangla))
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("absences_search_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        AbsenceDeductionSummaryCard(
                            title = tr("Approved Absence Deduction Summary", "অনুমোদিত ছুটির কর্তনের সারসংক্ষেপ", isBangla),
                            periodLabel = if (isAllTime) tr("Show All Total", "সকল মোট", isBangla) else selectedMonthLabel,
                            approvedCount = approvedPeriodAbsences.size,
                            approvedDays = totalApprovedDays,
                            totalDeductionPoisha = totalApprovedDeductionPoisha,
                            isBangla = isBangla
                        )
                    }

                    if (selectedTab == 0) {
                        if (customerSummaries.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = tr("No matching customers", "কোনো গ্রাহক পাওয়া যায়নি", isBangla),
                                    subtitle = tr("Try adjusting your search query.", "অন্য নাম, ফোন বা ইউজার আইডি দিয়ে খুঁজুন।", isBangla)
                                )
                            }
                        } else {
                            items(customerSummaries, key = { it.customer.id }) { summary ->
                                val cust = summary.customer
                                MessCard(
                                    onClick = { selectedCustomerId = cust.id },
                                    modifier = Modifier.testTag("absence_customer_card_${cust.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CustomerAvatar(
                                            name = cust.fullName,
                                            imageUrl = cust.profileImageUrl,
                                            size = 44.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = cust.fullName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                cust.displayCustomerCode()?.let { code ->
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                    ) {
                                                        Text(
                                                            text = code,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = tr(
                                                    "${summary.totalRequests} requests • ${summary.approvedDays}d approved",
                                                    "${summary.totalRequests}টি আবেদন • ${summary.approvedDays} দিন অনুমোদিত",
                                                    isBangla
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = if (summary.totalDeductionPoisha > 0L) "-${BillingCalculator.formatBdt(summary.totalDeductionPoisha)}" else "৳0",
                                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = if (summary.totalDeductionPoisha > 0L) SemanticSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (summary.pendingCount > 0) {
                                                StatusBadge(status = "pending", isBangla = isBangla)
                                            } else {
                                                Text(
                                                    text = tr("${summary.approvedCount} Approved", "${summary.approvedCount}টি অনুমোদিত", isBangla),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(
                                    listOf(
                                        "all" to tr("All", "সব", isBangla),
                                        "approved" to tr("Approved", "অনুমোদিত", isBangla),
                                        "rejected" to tr("Rejected", "বাতিল", isBangla),
                                        "pending" to tr("Pending", "অপেক্ষমাণ", isBangla)
                                    )
                                ) { (key, label) ->
                                    FilterChip(
                                        selected = statusFilter == key,
                                        onClick = { statusFilter = key },
                                        label = { Text(label, maxLines = 1) },
                                        colors = messFilterChipColors(),
                                        border = messFilterChipBorder(enabled = true, selected = statusFilter == key),
                                        modifier = Modifier.testTag("absence_status_filter_$key")
                                    )
                                }
                            }
                        }
                        if (filteredAbsences.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = tr("No absence requests in this period", "এই সময়ে কোনো ছুটির আবেদন নেই", isBangla),
                                    subtitle = tr("Try changing the status filter or search query.", "অবস্থা ফিল্টার বা সার্চ পরিবর্তন করে দেখুন।", isBangla)
                                )
                            }
                        } else {
                            items(filteredAbsences, key = { it.id }) { req ->
                                val linkedCustomer = data.customerById(req.customerId.ifBlank { req.userId })
                                AdminAbsenceRequestCard(
                                    req = req,
                                    linkedCustomer = linkedCustomer,
                                    isBangla = isBangla,
                                    isBusy = isBusy,
                                    onApprove = { viewModel.reviewAbsenceRequest(req, true, data.settings, data.customers, data.packages) },
                                    onReject = { viewModel.reviewAbsenceRequest(req, false, data.settings, data.customers, data.packages) },
                                    onEdit = { editingAbsence = req }
                                )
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
                            label = { Text(c.fullName) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = activeCust.id == c.id)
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

    if (editingAbsence != null) {
        val req = editingAbsence!!
        val targetCust = data.customerById(req.customerId.ifBlank { req.userId }) ?: CustomerProfile(
            id = req.customerId.ifBlank { req.userId },
            userId = req.userId,
            fullName = req.customerName
        )
        AdminEditAbsenceDialog(
            customer = targetCust,
            existing = req,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { editingAbsence = null },
            onSave = { startDate, endDate, daysCount, absenceType, mealsSkipped, reason, status ->
                viewModel.updateAbsenceRequest(
                    existing = req,
                    startDate = startDate,
                    endDate = endDate,
                    daysCount = daysCount,
                    absenceType = absenceType,
                    mealsSkippedCount = mealsSkipped,
                    reason = reason,
                    status = status,
                    settings = data.settings,
                    customers = data.customers,
                    packages = data.packages
                ) {
                    editingAbsence = null
                }
            }
        )
    }
}

@Composable
private fun AbsenceDeductionSummaryCard(
    title: String,
    periodLabel: String,
    approvedCount: Int,
    approvedDays: Long,
    totalDeductionPoisha: Long,
    isBangla: Boolean
) {
    MessCard(
        containerColor = SurfaceSecondary,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_absences_summary_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusBadge(status = "approved", isBangla = isBangla)
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = tr("Approved Absences", "অনুমোদিত ছুটি", isBangla),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$approvedCount (${approvedDays}d)",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("absence_summary_approved_value")
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = tr("Total Deduction", "মোট কর্তন", isBangla),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "-${BillingCalculator.formatBdt(totalDeductionPoisha)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = SemanticSuccess,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("absence_summary_total_deduction")
                )
            }
        }
    }
}

@Composable
private fun AdminAbsenceRequestCard(
    req: com.example.data.model.AbsenceRequest,
    linkedCustomer: CustomerProfile?,
    isBangla: Boolean,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onEdit: () -> Unit
) {
    MessCard(modifier = Modifier.testTag("absence_request_card_${req.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CustomerAvatar(
                name = req.customerName,
                imageUrl = linkedCustomer?.profileImageUrl,
                size = 42.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                val absCode = linkedCustomer?.displayCustomerCode()
                Text(
                    text = if (absCode != null) "${req.customerName}  $absCode" else req.customerName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${BillingCalculator.formatDisplayDate(req.startDate)} → ${BillingCalculator.formatDisplayDate(req.endDate)} (${req.daysCount}d • ${req.mealsSkippedCount} meals)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!req.reason.isNullOrBlank()) {
                    Text(
                        text = req.reason,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                enabled = !isBusy,
                modifier = Modifier.testTag("edit_absence_button_${req.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = tr("Edit Absence", "ছুটি সম্পাদনা", isBangla),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(status = req.status, isBangla = isBangla)
            if (req.deductionPoisha > 0L) {
                Text(
                    text = "-${BillingCalculator.formatBdt(req.deductionPoisha)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = SemanticSuccess,
                    maxLines = 1
                )
            }
        }
        if (req.status == "pending") {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onReject,
                    enabled = !isBusy,
                    colors = messDangerOutlinedButtonColors(),
                    border = messDangerOutlinedBorder(enabled = !isBusy),
                    modifier = Modifier.weight(1f)
                ) { Text(tr("Reject", "বাতিল", isBangla)) }
                Button(
                    onClick = onApprove,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) { Text(tr("Approve", "অনুমোদন", isBangla)) }
            }
        }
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
                containerColor = SurfaceSecondary,
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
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
    var editingPayment by remember { mutableStateOf<PaymentRecord?>(null) }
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
                    val linkedCustomer = data.customerById(p.customerId)
                    MessCard(
                        containerColor = if (isDeposit) InfoLight else MaterialTheme.colorScheme.surface,
                        borderColor = if (isDeposit) SemanticInfo.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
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
                                IconButton(
                                    onClick = { editingPayment = p },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("edit_payment_${p.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = tr("Edit Payment", "পেমেন্ট সম্পাদনা", isBangla),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (p.status == "pending") {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.verifyOrRejectPayment(p, false) },
                                    enabled = !isBusy,
                                    colors = messDangerOutlinedButtonColors(),
                                    border = messDangerOutlinedBorder(enabled = !isBusy),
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

    editingPayment?.let { target ->
        AdminEditPaymentDialog(
            payment = target,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { editingPayment = null },
            onSave = { amountPoisha, paymentDate, billingMonth, method, type, senderVal, notes, status ->
                viewModel.updatePayment(
                    payment = target,
                    amountPoisha = amountPoisha,
                    paymentDate = paymentDate,
                    billingMonth = billingMonth,
                    paymentMethod = method,
                    paymentType = type,
                    senderOrAccount = senderVal,
                    notes = notes,
                    status = status
                ) {
                    editingPayment = null
                }
            }
        )
    }
}

@Composable
fun AdminEditPaymentDialog(
    payment: PaymentRecord,
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        amountPoisha: Long,
        paymentDate: String,
        billingMonth: String,
        paymentMethod: String,
        paymentType: String,
        senderOrAccount: String?,
        notes: String?,
        status: String
    ) -> Unit
) {
    var amountStr by remember(payment.id) {
        mutableStateOf(
            if (payment.amountPoisha % 100L == 0L) (payment.amountPoisha / 100L).toString()
            else String.format(java.util.Locale.US, "%.2f", payment.amountPoisha / 100.0)
        )
    }
    var paymentDate by remember(payment.id) { mutableStateOf(payment.paymentDate.ifBlank { BillingCalculator.todayDate() }) }
    var paymentMethod by remember(payment.id) { mutableStateOf(payment.paymentMethod.ifBlank { "cash" }.lowercase()) }
    var paymentType by remember(payment.id) { mutableStateOf(payment.paymentType.ifBlank { "partial" }.lowercase()) }
    var senderOrAccount by remember(payment.id) {
        mutableStateOf(
            payment.senderNumber?.takeIf { it.isNotBlank() }
                ?: payment.senderAccount?.takeIf { it.isNotBlank() }
                ?: payment.transactionRef.orEmpty()
        )
    }
    var notes by remember(payment.id) { mutableStateOf(payment.notes.orEmpty()) }
    var status by remember(payment.id) { mutableStateOf(payment.status.ifBlank { "verified" }.lowercase()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("admin_edit_payment_dialog"),
        title = { Text(tr("Edit Payment Record", "পেমেন্ট রেকর্ড সম্পাদনা", isBangla)) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = payment.customerName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = {
                            amountStr = it.filter { c -> c.isDigit() || c == '.' }
                            errorMsg = null
                        },
                        label = { Text(tr("Amount (BDT)", "পরিমাণ (টাকা)", isBangla)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_payment_amount_input")
                    )
                }
                item {
                    IsoDatePickerField(
                        value = paymentDate,
                        onDateSelected = { paymentDate = it },
                        label = tr("Payment Date", "পেমেন্টের তারিখ", isBangla),
                        enabled = !isBusy,
                        isBangla = isBangla,
                        testTagPrefix = "edit_payment_date"
                    )
                }
                item {
                    Text(tr("Payment Type", "পেমেন্টের ধরন", isBangla), style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val types = listOf("advance", "partial", "full", "security_deposit")
                        items(types) { t ->
                            FilterChip(
                                selected = paymentType == t,
                                onClick = { paymentType = t },
                                label = { Text(MessLabels.paymentType(t, isBangla)) },
                                colors = messFilterChipColors(),
                                border = messFilterChipBorder(enabled = true, selected = paymentType == t)
                            )
                        }
                    }
                }
                item {
                    Text(tr("Payment Method", "পেমেন্ট মাধ্যম", isBangla), style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val methods = listOf("cash", "bkash", "nagad", "rocket", "bank_transfer")
                        items(methods) { m ->
                            FilterChip(
                                selected = paymentMethod == m,
                                onClick = { paymentMethod = m },
                                label = { Text(MessLabels.paymentMethod(m, isBangla)) },
                                colors = messFilterChipColors(),
                                border = messFilterChipBorder(enabled = true, selected = paymentMethod == m)
                            )
                        }
                    }
                }
                if (paymentMethod != "cash") {
                    item {
                        val isBank = paymentMethod == "bank_transfer"
                        OutlinedTextField(
                            value = senderOrAccount,
                            onValueChange = { senderOrAccount = it },
                            label = {
                                Text(
                                    if (isBank) tr("Sender Account", "প্রেরকের অ্যাকাউন্ট", isBangla)
                                    else tr("Sender Number", "প্রেরকের নম্বর", isBangla)
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_payment_sender_input")
                        )
                    }
                }
                item {
                    Text(tr("Status", "অবস্থা", isBangla), style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val statuses = listOf("pending", "verified", "rejected")
                        items(statuses) { s ->
                            FilterChip(
                                selected = status == s,
                                onClick = { status = s },
                                label = { Text(MessLabels.status(s, isBangla)) },
                                colors = messFilterChipColors(),
                                border = messFilterChipBorder(enabled = true, selected = status == s)
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(tr("Notes (Optional)", "নোট (ঐচ্ছিক)", isBangla)) },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_payment_notes_input")
                    )
                }
                if (errorMsg != null) {
                    item {
                        Text(
                            text = errorMsg!!,
                            color = SemanticDanger,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val poisha = BillingCalculator.takaToPoisha(amountStr)
                    if (poisha == null || poisha <= 0L) {
                        errorMsg = tr("Enter a valid positive amount.", "সঠিক পরিমাণ লিখুন।", isBangla)
                        return@Button
                    }
                    if (!BillingCalculator.isValidIsoDate(paymentDate)) {
                        errorMsg = tr("Select a valid payment date.", "সঠিক তারিখ নির্বাচন করুন।", isBangla)
                        return@Button
                    }
                    val cleanedSender = if (paymentMethod == "cash") null else senderOrAccount.trim().ifBlank { null }
                    onSave(
                        poisha,
                        paymentDate,
                        paymentDate.take(7),
                        paymentMethod,
                        paymentType,
                        cleanedSender,
                        notes.trim().ifBlank { null },
                        status
                    )
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("edit_payment_save_button")
            ) {
                Text(tr("Save Changes", "সংরক্ষণ করুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )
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
                        containerColor = InfoLight,
                        borderColor = SemanticInfo.copy(alpha = 0.45f)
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
    onSignOut: () -> Unit
) {
    var messName by remember { mutableStateOf(data.settings.messName) }
    var address by remember { mutableStateOf(data.settings.address) }
    var absenceMode by remember { mutableStateOf(data.settings.absenceMode) }
    var daysStr by remember { mutableStateOf(data.settings.defaultDaysInMonth.toString()) }

    val contactAdmins = remember(data.users, data.authorizedAdmins, data.customers, data.userAccount, data.isRootOwner, data.settings) {
        data.selectableContactAdmins()
    }
    var showContactAdminDialog by remember { mutableStateOf(false) }

    var isDirty by remember { mutableStateOf(false) }
    var saveStatusMessage by remember { mutableStateOf<String?>(null) }
    var saveIsError by remember { mutableStateOf(false) }

    val settingsVersion = data.settings.updatedAt?.seconds ?: -1L
    LaunchedEffect(settingsVersion, data.settings.messName) {
        if (!isDirty) {
            messName = data.settings.messName
            address = data.settings.address
            absenceMode = data.settings.absenceMode
            daysStr = data.settings.defaultDaysInMonth.toString()
        }
    }

    val selectedContactOption: ContactAdminOption? = remember(data.settings.selectedContactAdminUid, contactAdmins) {
        contactAdmins.firstOrNull { it.uid == data.settings.selectedContactAdminUid } ?: contactAdmins.firstOrNull()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (data.isRootOwner) {
            item {
                MessCard(
                    modifier = Modifier.testTag("settings_contact_admin_card")
                ) {
                    Text(
                        text = tr("Customer Dashboard Contact Admin", "গ্রাহক ড্যাশবোর্ডের যোগাযোগকারী অ্যাডমিন", isBangla),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "Select which admin or owner appears in the Customer Dashboard header.",
                            "গ্রাহক ড্যাশবোর্ডে কোন অ্যাডমিন বা মালিকের নাম ও ফোন দেখাবে তা নির্বাচন করুন।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val displayContactName = data.settings.effectiveContactName().ifBlank {
                        selectedContactOption?.name.orEmpty().ifBlank { tr("Not selected", "নির্বাচিত নয়", isBangla) }
                    }
                    val displayContactPhone = data.settings.effectiveContactPhone().ifBlank {
                        selectedContactOption?.phone.orEmpty()
                    }
                    val displayContactRole = data.settings.effectiveContactRole().ifBlank {
                        selectedContactOption?.roleLabel.orEmpty()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = displayContactName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (displayContactRole.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (displayContactRole.equals("Owner", ignoreCase = true)) InfoLight else MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = if (displayContactRole.equals("Owner", ignoreCase = true)) {
                                                tr("Owner", "মালিক", isBangla)
                                            } else {
                                                tr("Admin", "অ্যাডমিন", isBangla)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (displayContactRole.equals("Owner", ignoreCase = true)) SemanticInfo else MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (displayContactPhone.isNotBlank()) {
                                Text(
                                    text = displayContactPhone,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showContactAdminDialog = true },
                        enabled = !isBusy && contactAdmins.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_change_contact_admin_button")
                    ) {
                        Text(tr("Change Contact", "যোগাযোগ পরিবর্তন করুন", isBangla))
                    }
                }
            }
        }

        item {
            MessCard {
                Text(tr("Mess Business Settings", "মেস সেটিংস", isBangla), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = messName,
                    onValueChange = {
                        messName = it
                        isDirty = true
                        saveStatusMessage = null
                    },
                    label = { Text(tr("Mess / Hotel Name", "মেসের নাম", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_mess_name_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        isDirty = true
                        saveStatusMessage = null
                    },
                    label = { Text(tr("Address", "ঠিকানা", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_mess_address_input")
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(tr("Absence Calculation Mode", "অনুপস্থিতি হিসাবের ধরন", isBangla), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = absenceMode == "full_day",
                        onClick = {
                            absenceMode = "full_day"
                            isDirty = true
                            saveStatusMessage = null
                        },
                        label = { Text(tr("Full-Day", "পূর্ণ দিন", isBangla)) },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = absenceMode == "full_day")
                    )
                    FilterChip(
                        selected = absenceMode == "meal_wise",
                        onClick = {
                            absenceMode = "meal_wise"
                            isDirty = true
                            saveStatusMessage = null
                        },
                        label = { Text(tr("Meal-Wise", "বেলা অনুযায়ী", isBangla)) },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = absenceMode == "meal_wise")
                    )
                }
                OutlinedTextField(
                    value = daysStr,
                    onValueChange = {
                        daysStr = it.filter { c -> c.isDigit() }
                        isDirty = true
                        saveStatusMessage = null
                    },
                    label = { Text(tr("Daily Billing Divisor (Days/Month, 28-31)", "দৈনিক বিলিং দিন ভাজক (২৮-৩১)", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (saveStatusMessage != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (saveIsError) DangerLight.copy(alpha = 0.65f) else EmeraldLight.copy(alpha = 0.65f),
                        border = BorderStroke(
                            1.dp,
                            if (saveIsError) SemanticDanger.copy(alpha = 0.45f) else SemanticSuccess.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_save_feedback_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (saveIsError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = if (saveIsError) SemanticDanger else SemanticSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = saveStatusMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (saveIsError) SemanticDanger else SemanticSuccess,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        viewModel.updateSettings(
                            messName = messName,
                            address = address,
                            phone = data.settings.phone,
                            absenceMode = absenceMode,
                            defaultDaysInMonth = (daysStr.toLongOrNull() ?: 30L).coerceIn(28L, 31L),
                            contactOwnerName = data.settings.contactOwnerName,
                            selectedContactAdminUid = data.settings.selectedContactAdminUid,
                            selectedContactAdminName = data.settings.selectedContactAdminName,
                            selectedContactAdminRole = data.settings.selectedContactAdminRole,
                            selectedContactAdminPhone = data.settings.selectedContactAdminPhone
                        ) { result ->
                            result.onSuccess { summary ->
                                isDirty = false
                                saveIsError = false
                                saveStatusMessage = summary
                            }.onFailure { err ->
                                saveIsError = true
                                saveStatusMessage = err.localizedMessage
                                    ?: tr("Failed to save settings.", "সেটিংস সংরক্ষণ করা যায়নি।", isBangla)
                            }
                        }
                    },
                    enabled = !isBusy && messName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_save_button")
                ) { Text(tr("Save Settings", "সেটিংস সংরক্ষণ করুন", isBangla)) }
            }
        }

        item {
            MessCard {
                Text(tr("Language / ভাষা", "ভাষা / Language", isBangla), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = !isBangla,
                        onClick = { viewModel.toggleLanguage(false) },
                        label = { Text("English") },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = !isBangla)
                    )
                    FilterChip(
                        selected = isBangla,
                        onClick = { viewModel.toggleLanguage(true) },
                        label = { Text("বাংলা") },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = isBangla)
                    )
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
            val isUploadingStaffPhoto by viewModel.isUploadingStaffPhoto.collectAsStateWithLifecycle()
            val ctx = LocalContext.current
            StaffProfileSettingsCard(
                data = data,
                isBangla = isBangla,
                isBusy = isBusy,
                isUploadingPhoto = isUploadingStaffPhoto,
                onUploadPhoto = { uri ->
                    viewModel.updateOwnStaffProfilePhoto(ctx, uri)
                },
                onSave = { displayName, personalPhone ->
                    viewModel.updateOwnStaffProfile(displayName, personalPhone)
                }
            )
        }

        if (data.isRootOwner) {
            item {
                AdminRegistrationPinSettingsCard(
                    pinConfig = data.adminRegistrationPinConfig,
                    isRootOwner = data.isRootOwner,
                    isBangla = isBangla,
                    isBusy = isBusy,
                    onSavePin = { pin, onDone ->
                        viewModel.saveAdminRegistrationPin(pin, onDone)
                    }
                )
            }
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
                onClick = onSignOut,
                colors = messDangerOutlinedButtonColors(),
                border = messDangerOutlinedBorder(enabled = true),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(tr("Sign Out", "সাইন আউট", isBangla))
            }
        }
    }

    if (data.isRootOwner && showContactAdminDialog) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) showContactAdminDialog = false },
            title = {
                Text(tr("Select Dashboard Contact", "ড্যাশবোর্ডের যোগাযোগ নির্বাচন করুন", isBangla))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    contactAdmins.forEach { option ->
                        val isSelected = data.settings.selectedContactAdminUid == option.uid ||
                            (data.settings.selectedContactAdminUid.isBlank() && selectedContactOption?.uid == option.uid)
                        Surface(
                            onClick = {
                                viewModel.updateContactAdminSetting(option, data.isRootOwner) {
                                    showContactAdminDialog = false
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) EmeraldLight else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_contact_admin_${option.uid}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.Person,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = option.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (option.roleLabel.equals("Owner", ignoreCase = true)) InfoLight else MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = if (option.roleLabel.equals("Owner", ignoreCase = true)) {
                                                    tr("Owner", "মালিক", isBangla)
                                                } else {
                                                    tr("Admin", "অ্যাডমিন", isBangla)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (option.roleLabel.equals("Owner", ignoreCase = true)) SemanticInfo else MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Phone,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = option.phone.ifBlank { tr("No phone set in profile", "প্রোফাইলে ফোন নম্বর নেই", isBangla) },
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showContactAdminDialog = false },
                    enabled = !isBusy
                ) {
                    Text(tr("Close", "বন্ধ করুন", isBangla))
                }
            }
        )
    }
}

@Composable
fun StaffProfileSettingsCard(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    isUploadingPhoto: Boolean = false,
    onUploadPhoto: ((android.net.Uri) -> Unit)? = null,
    onSave: (fullName: String, personalPhone: String) -> Unit
) {
    var displayName by remember(data.currentAdminName) { mutableStateOf(data.currentAdminName) }
    var personalPhone by remember(data.currentAdminPhone) { mutableStateOf(data.currentAdminPhone) }
    var formError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && onUploadPhoto != null) {
            onUploadPhoto(uri)
        }
    }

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
        if (onUploadPhoto != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CustomerAvatar(
                    name = data.currentAdminName.ifBlank { "Admin" },
                    imageUrl = data.currentAdminPhotoUrl,
                    size = 64.dp,
                    modifier = Modifier.testTag("staff_profile_avatar")
                )
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isBusy && !isUploadingPhoto,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("staff_profile_upload_photo_button")
                ) {
                    if (isUploadingPhoto) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("Uploading...", "আপলোড হচ্ছে...", isBangla))
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (data.currentAdminPhotoUrl.isNullOrBlank()) {
                                tr("Upload Photo", "ছবি আপলোড", isBangla)
                            } else {
                                tr("Change Photo", "ছবি পরিবর্তন", isBangla)
                            }
                        )
                    }
                }
            }
        }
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
fun AdminRegistrationPinSettingsCard(
    pinConfig: AdminRegistrationPinConfig,
    isRootOwner: Boolean,
    isBangla: Boolean,
    isBusy: Boolean,
    onSavePin: (String, () -> Unit) -> Unit
) {
    if (!isRootOwner) return
    var pinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var savedBanner by remember { mutableStateOf(false) }

    MessCard(modifier = Modifier.testTag("admin_registration_pin_settings_card")) {
        Text(
            text = tr("Admin Registration PIN (Owner Only)", "অ্যাডমিন রেজিস্ট্রেশন পিন (শুধুমাত্র মালিক)", isBangla),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tr(
                "Share this numeric PIN only with trusted people registering as Admin. It is stored securely as a hash.",
                "শুধুমাত্র বিশ্বস্ত ব্যক্তিদের এই পিন নম্বর দিন। এটি নিরাপদ হ্যাশ আকারে সংরক্ষিত থাকে।",
                isBangla
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (pinConfig.isConfigured()) EmeraldLight else DangerLight
        ) {
            Text(
                text = if (pinConfig.isConfigured()) {
                    tr("PIN Active (${pinConfig.pinLength} digits)", "পিন সক্রিয় (${pinConfig.pinLength} সংখ্যা)", isBangla)
                } else {
                    tr("PIN Not Configured", "পিন সেট করা হয়নি", isBangla)
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (pinConfig.isConfigured()) SemanticSuccess else SemanticDanger,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = pinInput,
            onValueChange = { input ->
                pinInput = input.filter { it.isDigit() }.take(AdminRegistrationPinConfig.MAX_PIN_LENGTH)
                formError = null
                savedBanner = false
            },
            enabled = !isBusy,
            label = {
                Text(
                    if (pinConfig.isConfigured()) {
                        tr("New Admin PIN (4-12 digits)", "নতুন অ্যাডমিন পিন (৪-১২ সংখ্যা)", isBangla)
                    } else {
                        tr("Set Admin PIN (4-12 digits)", "অ্যাডমিন পিন সেট করুন (৪-১২ সংখ্যা)", isBangla)
                    }
                )
            },
            leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
            trailingIcon = {
                IconButton(
                    onClick = { showPin = !showPin },
                    modifier = Modifier.testTag("owner_admin_pin_visibility_toggle")
                ) {
                    Icon(
                        imageVector = if (showPin) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showPin) tr("Hide PIN", "পিন লুকান", isBangla) else tr("Show PIN", "পিন দেখান", isBangla)
                    )
                }
            },
            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("owner_admin_pin_input")
        )
        if (formError != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("owner_admin_pin_error")
            )
        } else if (savedBanner) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = tr("Admin Registration PIN saved securely.", "অ্যাডমিন রেজিস্ট্রেশন পিন নিরাপদে সংরক্ষিত হয়েছে।", isBangla),
                style = MaterialTheme.typography.bodySmall,
                color = SemanticSuccess,
                modifier = Modifier.testTag("owner_admin_pin_saved_text")
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = {
                val clean = pinInput.trim()
                if (!AdminRegistrationPinConfig.isValidPinFormat(clean)) {
                    formError = tr(
                        "PIN must be between 4 and 12 digits.",
                        "পিন অবশ্যই ৪ থেকে ১২ সংখ্যার মধ্যে হতে হবে।",
                        isBangla
                    )
                } else {
                    formError = null
                    onSavePin(clean) {
                        pinInput = ""
                        savedBanner = true
                    }
                }
            },
            enabled = !isBusy && pinInput.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("save_admin_pin_button")
        ) {
            Text(tr("Save Admin PIN", "অ্যাডমিন পিন সংরক্ষণ করুন", isBangla))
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
    var rejectingRequest by remember { mutableStateOf<AdminRegistrationRequest?>(null) }
    var rejectionNote by remember { mutableStateOf("") }

    MessCard(modifier = Modifier.testTag("authorized_admins_settings_card")) {
        if (data.pendingAdminRequests.isNotEmpty()) {
            Text(
                text = tr(
                    "Pending Admin Approval Requests (${data.pendingAdminRequests.size})",
                    "অপেক্ষমাণ অ্যাডমিন অনুমোদনের আবেদন (${data.pendingAdminRequests.size})",
                    isBangla
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                data.pendingAdminRequests.forEach { req ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = InfoLight,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, SemanticInfo.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pending_admin_request_card_${req.userId}")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CustomerAvatar(
                                    name = req.fullName.ifBlank { "Admin" },
                                    imageUrl = req.profileImageUrl,
                                    size = 44.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = req.fullName.ifBlank { tr("Applicant", "আবেদনকারী", isBangla) },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val contact = listOfNotNull(
                                        req.email?.takeIf { it.isNotBlank() },
                                        req.phone?.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (contact.isNotBlank()) {
                                        Text(
                                            text = contact,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.reviewAdminRegistrationRequest(req, approve = true)
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("approve_admin_request_${req.userId}")
                                ) {
                                    Text(tr("Approve", "অনুমোদন", isBangla))
                                }
                                OutlinedButton(
                                    onClick = {
                                        rejectionNote = ""
                                        rejectingRequest = req
                                    },
                                    enabled = !isBusy,
                                    colors = messDangerOutlinedButtonColors(),
                                    border = messDangerOutlinedBorder(enabled = !isBusy),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("reject_admin_request_${req.userId}")
                                ) {
                                    Text(tr("Reject", "প্রত্যাখ্যান", isBangla))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(modifier = Modifier.height(12.dp))
        }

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

    val targetReject = rejectingRequest
    if (targetReject != null) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) rejectingRequest = null },
            title = { Text(tr("Reject Admin Request", "অ্যাডমিন আবেদন প্রত্যাখ্যান", isBangla)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr(
                            "Reject request from ${targetReject.fullName}?",
                            "${targetReject.fullName}-এর আবেদন প্রত্যাখ্যান করবেন?",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = rejectionNote,
                        onValueChange = { rejectionNote = it.take(300) },
                        label = { Text(tr("Reason (Optional)", "কারণ (ঐচ্ছিক)", isBangla)) },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_request_rejection_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reviewAdminRegistrationRequest(
                            request = targetReject,
                            approve = false,
                            rejectionReason = rejectionNote
                        ) {
                            rejectingRequest = null
                            rejectionNote = ""
                        }
                    },
                    enabled = !isBusy,
                    colors = messDangerButtonColors(),
                    modifier = Modifier.testTag("confirm_reject_admin_request_button")
                ) {
                    Text(tr("Reject", "প্রত্যাখ্যান", isBangla))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { rejectingRequest = null },
                    enabled = !isBusy
                ) {
                    Text(tr("Cancel", "বাতিল", isBangla))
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
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
