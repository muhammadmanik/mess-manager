package com.example.ui.admin

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Fastfood
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExtraFoodEntry
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MessCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.messDangerButtonColors
import com.example.ui.theme.SemanticDanger
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.AdminViewModel
import com.example.util.BillingCalculator
import com.example.util.tr

@Composable
fun AdminExtraBillEntriesScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel,
    onSelectMonth: (String) -> Unit = viewModel::selectDashboardMonth,
    onReturnToCurrentMonth: () -> Unit = viewModel::selectCurrentMonth,
    onSelectAllTime: () -> Unit = viewModel::selectAllTime,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Customers, 1 = Extra Bill Entries
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCustomerKey by rememberSaveable { mutableStateOf<String?>(null) }

    var showAddManualExtraDialog by remember { mutableStateOf(false) }
    var reviewingExtraEntry by remember { mutableStateOf<ExtraFoodEntry?>(null) }
    var deletingExtraEntry by remember { mutableStateOf<ExtraFoodEntry?>(null) }

    val entriesListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val detailListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val activeMonth = data.activeSelectedMonth
    val isAllTime = data.isAllTimeSelected
    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    val monthlyCustomers = remember(data.customers) {
        data.customers.filter { it.isMonthlyPackage() && it.status != "closed" }
    }

    val customerDateGroups = remember(data.customers, data.extraFoodEntries, isAllTime, activeMonth, searchQuery) {
        buildExtraBillCustomerDateGroups(
            customers = data.customers,
            extraEntries = data.extraFoodEntries,
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            searchQuery = searchQuery
        )
    }

    val entryDateGroups = remember(data.customers, data.extraFoodEntries, isAllTime, activeMonth, searchQuery) {
        buildExtraBillDateGroups(
            customers = data.customers,
            extraEntries = data.extraFoodEntries,
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            searchQuery = searchQuery
        )
    }

    val selectedCustomer = remember(selectedCustomerKey, data.customers) {
        selectedCustomerKey?.let { key -> data.customerById(key) }
    }

    val targetRecentItems by viewModel.targetCustomerRecentItems.collectAsStateWithLifecycle()
    var manualDialogCustomer by remember(showAddManualExtraDialog, selectedCustomer?.id) {
        mutableStateOf(
            selectedCustomer?.takeIf { it.isMonthlyPackage() }
                ?: monthlyCustomers.firstOrNull()
        )
    }
    LaunchedEffect(showAddManualExtraDialog, manualDialogCustomer?.id, manualDialogCustomer?.userId) {
        if (showAddManualExtraDialog && manualDialogCustomer != null) {
            viewModel.observeRecentItemsFor(manualDialogCustomer!!)
        }
    }

    if (selectedCustomerKey != null) {
        BackHandler { selectedCustomerKey = null }
        val custEntries = remember(data.extraFoodEntries, selectedCustomerKey, isAllTime, activeMonth) {
            data.extraFoodEntries
                .filter { e ->
                    e.status != "deleted" &&
                        (e.customerId == selectedCustomerKey || e.userId == selectedCustomerKey ||
                            (selectedCustomer != null && (e.customerId == selectedCustomer.id || e.userId == selectedCustomer.userId))) &&
                        (isAllTime || e.billingMonth == activeMonth || e.entryDate.take(7) == activeMonth)
                }
                .sortedWith(
                    compareByDescending<ExtraFoodEntry> { it.entryDate }
                        .thenByDescending { it.createdAt?.seconds ?: 0L }
                )
        }
        val custTotal = remember(custEntries) {
            custEntries
                .filter { it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
                .sumOf { it.totalPricePoisha }
        }
        val custName = selectedCustomer?.fullName ?: custEntries.firstOrNull()?.customerName ?: selectedCustomerKey!!

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            floatingActionButton = {
                if (selectedCustomer != null && selectedCustomer.isMonthlyPackage() && selectedCustomer.status != "closed") {
                    FloatingActionButton(
                        onClick = { showAddManualExtraDialog = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("extra_entries_detail_add_fab")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = tr("Add Extra Food", "অতিরিক্ত খাবার যোগ করুন", isBangla))
                    }
                }
            }
        ) { pad ->
            LazyColumn(
                state = detailListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .testTag("extra_entries_customer_detail_list"),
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
                            onClick = { selectedCustomerKey = null },
                            modifier = Modifier.testTag("extra_entries_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = tr("Back", "পেছনে যান", isBangla)
                            )
                        }
                        CustomerAvatar(
                            name = custName,
                            imageUrl = selectedCustomer?.profileImageUrl,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = custName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = tr(
                                    "${custEntries.size} entries • ${BillingCalculator.formatBdt(custTotal)}",
                                    "${custEntries.size}টি এন্ট্রি • ${BillingCalculator.formatBdt(custTotal)}",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        selectedCustomer?.displayCustomerCode()?.let { code ->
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
                        selectorTestTag = "extra_entries_detail_month_selector",
                        allTimeTitle = tr("Show All Extra Bills", "সকল অতিরিক্ত বিল", isBangla),
                        allTimeSubtitle = tr("Showing all extra bills for $custName", "$custName-এর সকল অতিরিক্ত বিল", isBangla),
                        monthSubtitle = tr("Showing $selectedMonthLabel extra bills for $custName", "$selectedMonthLabel-এ $custName-এর অতিরিক্ত বিল", isBangla),
                        showInlineAllTimeButton = false,
                        includeAllTimeFirst = true,
                        onSelectAllTime = onSelectAllTime,
                        allTimeLabel = tr("Show All", "সকল", isBangla)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val detailPeriodLabel = if (isAllTime) tr("All Time", "সর্বমোট", isBangla) else selectedMonthLabel
                    BillEntriesSummaryCard(
                        title = tr("Total Extra Bill ($detailPeriodLabel)", "মোট অতিরিক্ত বিল ($detailPeriodLabel)", isBangla),
                        totalAmountPoisha = custTotal,
                        totalEntriesCount = custEntries.size,
                        icon = Icons.Outlined.Fastfood,
                        isBangla = isBangla,
                        testTag = "extra_entries_detail_summary_card"
                    )
                }

                if (custEntries.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr("No extra bills in this period", "এই সময়ে কোনো অতিরিক্ত বিল নেই", isBangla),
                            subtitle = tr("Tap + to add an extra food bill for $custName.", "$custName-এর অতিরিক্ত খাবার বিল যোগ করতে + ট্যাপ করুন।", isBangla)
                        )
                    }
                } else {
                    items(custEntries, key = { it.id }) { entry ->
                        ExtraFoodEntryDetailCard(
                            entry = entry,
                            isBangla = isBangla,
                            isBusy = isBusy,
                            onClick = { reviewingExtraEntry = entry },
                            onDelete = { deletingExtraEntry = entry },
                            onApprove = {
                                viewModel.reviewExtraFoodEntry(
                                    entry = entry,
                                    newQuantity = entry.quantity,
                                    newStatus = "approved",
                                    note = entry.note,
                                    onDone = {}
                                )
                            },
                            onReject = {
                                viewModel.reviewExtraFoodEntry(
                                    entry = entry,
                                    newQuantity = entry.quantity,
                                    newStatus = "rejected",
                                    note = entry.note,
                                    onDone = {}
                                )
                            }
                        )
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text(tr("Customers", "গ্রাহকবৃন্দ", isBangla), maxLines = 1) },
                    modifier = Modifier.testTag("extra_entries_tab_customers")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text(tr("Extra Bill Entries", "অতিরিক্ত বিল এন্ট্রি", isBangla), maxLines = 1) },
                    modifier = Modifier.testTag("extra_entries_tab_list")
                )
            }

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                floatingActionButton = {
                    if (monthlyCustomers.isNotEmpty()) {
                        FloatingActionButton(
                            onClick = { showAddManualExtraDialog = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("extra_entries_add_fab")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = tr("Add Extra Food", "অতিরিক্ত খাবার যোগ করুন", isBangla))
                        }
                    }
                }
            ) { pad ->
                LazyColumn(
                    state = if (activeTab == 0) listState else entriesListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad)
                        .testTag(if (activeTab == 0) "extra_entries_customers_list" else "extra_entries_bills_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        SharedAccountingPeriodSelector(
                            data = data,
                            isBangla = isBangla,
                            onSelectMonth = onSelectMonth,
                            onReturnToCurrentMonth = onReturnToCurrentMonth,
                            selectorTestTag = "extra_entries_month_selector",
                            allTimeTitle = tr("Show All Extra Bills", "সকল অতিরিক্ত বিল", isBangla),
                            allTimeSubtitle = tr("Showing all extra food bills grouped by date", "তারিখ অনুযায়ী সকল অতিরিক্ত খাবার বিল", isBangla),
                            monthSubtitle = tr("Showing extra bills for $selectedMonthLabel", "$selectedMonthLabel-এর অতিরিক্ত বিল", isBangla),
                            showInlineAllTimeButton = false,
                            includeAllTimeFirst = true,
                            onSelectAllTime = onSelectAllTime,
                            allTimeLabel = tr("Show All", "সকল", isBangla)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(tr("Search by name, phone, User ID, or food...", "নাম, ফোন, ইউজার আইডি বা খাবার দিয়ে খুঁজুন...", isBangla))
                            },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("extra_entries_search_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val listPeriodLabel = if (isAllTime) tr("All Time", "সর্বমোট", isBangla) else selectedMonthLabel
                        val summaryTotalAmount = remember(activeTab, customerDateGroups, entryDateGroups) {
                            if (activeTab == 0) {
                                customerDateGroups.sumOf { section -> section.items.sumOf { it.totalPoisha } }
                            } else {
                                entryDateGroups.sumOf { section ->
                                    section.items
                                        .filter { it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
                                        .sumOf { it.totalPricePoisha }
                                }
                            }
                        }
                        val summaryTotalCount = remember(activeTab, customerDateGroups, entryDateGroups) {
                            if (activeTab == 0) {
                                customerDateGroups.sumOf { section -> section.items.sumOf { it.entryCount } }
                            } else {
                                entryDateGroups.sumOf { section -> section.items.size }
                            }
                        }
                        BillEntriesSummaryCard(
                            title = tr("Total Extra Bill ($listPeriodLabel)", "মোট অতিরিক্ত বিল ($listPeriodLabel)", isBangla),
                            totalAmountPoisha = summaryTotalAmount,
                            totalEntriesCount = summaryTotalCount,
                            icon = Icons.Outlined.Fastfood,
                            isBangla = isBangla,
                            testTag = if (activeTab == 0) "extra_entries_customers_summary_card" else "extra_entries_list_summary_card"
                        )
                    }

                    if (activeTab == 0) {
                        customerDateGroups.forEach { section ->
                            val totalEntriesForDay = section.items.sumOf { it.entryCount }
                            item(key = "extra_cust_header_${section.dateIso}") {
                                BillEntryDateHeaderRow(
                                    dateIso = section.dateIso,
                                    entryCount = totalEntriesForDay,
                                    isBangla = isBangla,
                                    testTagPrefix = "extra_entries_cust"
                                )
                            }
                            items(
                                items = section.items,
                                key = { "extra_cust_${section.dateIso}_${it.customerKey}" }
                            ) { summary ->
                                val summaryCode = summary.customer?.displayCustomerCode()
                                MessCard(
                                    onClick = { selectedCustomerKey = summary.customerKey },
                                    modifier = Modifier.testTag("extra_entries_customer_card_${section.dateIso}_${summary.customerKey}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CustomerAvatar(
                                            name = summary.customerName,
                                            imageUrl = summary.customer?.profileImageUrl,
                                            size = 44.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = summary.customerName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (summaryCode != null) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                    ) {
                                                        Text(
                                                            text = summaryCode,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (summary.customerPhone.isNotBlank()) {
                                                Text(
                                                    text = summary.customerPhone,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                BillingTypeBadge(type = summary.billingType, isBangla = isBangla)
                                                if (summary.customItemCount > 0) {
                                                    CustomItemPill(label = tr("${summary.customItemCount} custom", "${summary.customItemCount} কাস্টম", isBangla))
                                                }
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = BillingCalculator.formatBdt(summary.totalPoisha),
                                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (summary.pendingCount > 0) {
                                                StatusBadge(status = "pending", isBangla = isBangla)
                                            } else {
                                                Text(
                                                    text = tr(
                                                        "${summary.entryCount} ${if (summary.entryCount == 1) "entry" else "entries"}",
                                                        "${summary.entryCount}টি এন্ট্রি",
                                                        isBangla
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        entryDateGroups.forEach { section ->
                            item(key = "extra_bill_header_${section.dateIso}") {
                                BillEntryDateHeaderRow(
                                    dateIso = section.dateIso,
                                    entryCount = section.items.size,
                                    isBangla = isBangla,
                                    testTagPrefix = "extra_entries_bill"
                                )
                            }
                            items(
                                items = section.items,
                                key = { "extra_bill_${section.dateIso}_${it.id}" }
                            ) { entry ->
                                val linkedCust = data.customerById(entry.customerId.ifBlank { entry.userId })
                                ExtraFoodEntryDetailCard(
                                    entry = entry,
                                    isBangla = isBangla,
                                    isBusy = isBusy,
                                    showCustomerName = true,
                                    customerCode = linkedCust?.displayCustomerCode(),
                                    onClick = { reviewingExtraEntry = entry },
                                    onDelete = { deletingExtraEntry = entry },
                                    onApprove = {
                                        viewModel.reviewExtraFoodEntry(
                                            entry = entry,
                                            newQuantity = entry.quantity,
                                            newStatus = "approved",
                                            note = entry.note,
                                            onDone = {}
                                        )
                                    },
                                    onReject = {
                                        viewModel.reviewExtraFoodEntry(
                                            entry = entry,
                                            newQuantity = entry.quantity,
                                            newStatus = "rejected",
                                            note = entry.note,
                                            onDone = {}
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddManualExtraDialog && monthlyCustomers.isNotEmpty()) {
        val initialCust = selectedCustomer?.takeIf { it.isMonthlyPackage() }
        AdminManualExtraFoodDialog(
            customers = monthlyCustomers,
            initialCustomer = initialCust,
            recentCustomItemsForCustomer = { cust ->
                val isObservedTarget = manualDialogCustomer != null &&
                    (cust.id == manualDialogCustomer!!.id ||
                        (cust.userId.isNotBlank() && cust.userId == manualDialogCustomer!!.userId))
                data.recentCustomItemsFor(
                    customer = cust,
                    storedItems = if (isObservedTarget) targetRecentItems else emptyList()
                )
            },
            onTargetCustomerChanged = { cust ->
                manualDialogCustomer = cust
                viewModel.observeRecentItemsFor(cust)
            },
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showAddManualExtraDialog = false },
            onSubmitBatch = { cust, items, mealType, entryDate, note, token ->
                viewModel.addManualExtraFoodBatch(
                    customer = cust,
                    items = items,
                    mealType = mealType,
                    entryDate = entryDate,
                    note = note,
                    submissionToken = token
                ) {
                    showAddManualExtraDialog = false
                }
            }
        )
    }

    reviewingExtraEntry?.let { target ->
        AdminEditExtraEntryDialog(
            entry = target,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { reviewingExtraEntry = null },
            onDelete = {
                reviewingExtraEntry = null
                viewModel.deleteExtraFoodEntry(target)
            },
            onSave = { foodName, mealType, entryDate, qty, unitPrice, newStatus, note ->
                viewModel.reviewExtraFoodEntry(
                    entry = target,
                    newQuantity = qty,
                    newStatus = newStatus,
                    note = note,
                    newFoodName = foodName,
                    newMealType = mealType,
                    newEntryDate = entryDate,
                    newUnitPricePoisha = unitPrice
                ) {
                    reviewingExtraEntry = null
                }
            }
        )
    }

    deletingExtraEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingExtraEntry = null },
            title = { Text(tr("Delete Extra Food Entry?", "অতিরিক্ত খাবার এন্ট্রি মুছবেন?", isBangla)) },
            text = {
                Text(
                    tr(
                        "Remove ${target.foodName} (${BillingCalculator.formatBdt(target.totalPricePoisha)}) from ${target.customerName}'s bill? Their monthly total will recalculate immediately.",
                        "${target.customerName}-এর বিল থেকে ${target.foodName} (${BillingCalculator.formatBdt(target.totalPricePoisha)}) মুছে ফেলবেন? বিল স্বয়ংক্রিয়ভাবে হালনাগাদ হবে।",
                        isBangla
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteExtraFoodEntry(target) {
                            deletingExtraEntry = null
                        }
                    },
                    enabled = !isBusy,
                    colors = messDangerButtonColors(),
                    modifier = Modifier.testTag("confirm_delete_extra_list_button")
                ) {
                    Text(tr("Delete", "মুছুন", isBangla))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingExtraEntry = null }) {
                    Text(tr("Cancel", "বাতিল", isBangla))
                }
            }
        )
    }
}
