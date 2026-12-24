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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MessCard
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.customer.DailyBillDetailDialog
import com.example.ui.customer.DailyBillEditorDialog
import com.example.ui.customer.DeleteDailyBillConfirmDialog
import com.example.ui.theme.SemanticInfo
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.AdminViewModel
import com.example.util.BillingCalculator
import com.example.util.tr

@Composable
fun AdminDailyBillEntriesScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel,
    onSelectMonth: (String) -> Unit = viewModel::selectDashboardMonth,
    onReturnToCurrentMonth: () -> Unit = viewModel::selectCurrentMonth,
    onSelectAllTime: () -> Unit = viewModel::selectAllTime,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Customers, 1 = Daily Bill Entries
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCustomerKey by rememberSaveable { mutableStateOf<String?>(null) }

    var showCustomerPickerForAdd by remember { mutableStateOf(false) }
    var addingDailyBillFor by remember { mutableStateOf<CustomerProfile?>(null) }
    var editingDailyBill by remember { mutableStateOf<Pair<CustomerProfile, DailyBill>?>(null) }
    var viewingDailyBill by remember { mutableStateOf<DailyBill?>(null) }
    var deletingDailyBill by remember { mutableStateOf<Pair<CustomerProfile, DailyBill>?>(null) }
    var selectedDailyBillMealType by remember { mutableStateOf("breakfast") }

    val entriesListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val detailListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val activeMonth = data.activeSelectedMonth
    val isAllTime = data.isAllTimeSelected
    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    val dailyCustomers = remember(data.customers) {
        data.customers.filter { it.isDailyItemized() && it.status != "closed" }
    }

    val customerDateGroups = remember(data.customers, data.dailyBills, isAllTime, activeMonth, searchQuery) {
        buildDailyBillCustomerDateGroups(
            customers = data.customers,
            dailyBills = data.dailyBills,
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            searchQuery = searchQuery
        )
    }

    val entryDateGroups = remember(data.customers, data.dailyBills, isAllTime, activeMonth, searchQuery) {
        buildDailyBillDateGroups(
            customers = data.customers,
            dailyBills = data.dailyBills,
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            searchQuery = searchQuery
        )
    }

    val selectedCustomer = remember(selectedCustomerKey, data.customers) {
        selectedCustomerKey?.let { key -> data.customerById(key) }
    }

    val targetRecentItems by viewModel.targetCustomerRecentItems.collectAsStateWithLifecycle()
    val dailyEditorCust = addingDailyBillFor ?: editingDailyBill?.first
    val dailyEditorTarget = editingDailyBill?.second
    LaunchedEffect(dailyEditorCust?.id, dailyEditorCust?.userId) {
        if (dailyEditorCust != null) {
            viewModel.observeRecentItemsFor(dailyEditorCust)
        }
    }

    if (selectedCustomerKey != null) {
        BackHandler { selectedCustomerKey = null }
        val custBills = remember(data.dailyBills, selectedCustomerKey, isAllTime, activeMonth) {
            data.dailyBills
                .filter { b ->
                    b.status != "deleted" &&
                        (b.effectiveCustomerId() == selectedCustomerKey || b.userId == selectedCustomerKey ||
                            (selectedCustomer != null && (b.effectiveCustomerId() == selectedCustomer.id || b.userId == selectedCustomer.userId))) &&
                        (isAllTime || b.billingMonth == activeMonth || b.billDate.take(7) == activeMonth)
                }
                .sortedWith(
                    compareByDescending<DailyBill> { it.billDate }
                        .thenByDescending { it.createdAt?.seconds ?: 0L }
                )
        }
        val custTotal = remember(custBills) { custBills.sumOf { it.effectiveGrandTotalPoisha() } }
        val custName = selectedCustomer?.fullName ?: custBills.firstOrNull()?.customerName ?: selectedCustomerKey!!

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            floatingActionButton = {
                if (selectedCustomer != null && selectedCustomer.status != "closed") {
                    FloatingActionButton(
                        onClick = { addingDailyBillFor = selectedCustomer },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("daily_entries_detail_add_fab")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = tr("Add Daily Bill", "দৈনিক বিল যোগ করুন", isBangla))
                    }
                }
            }
        ) { pad ->
            LazyColumn(
                state = detailListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .testTag("daily_entries_customer_detail_list"),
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
                            modifier = Modifier.testTag("daily_entries_detail_back_button")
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
                                    "${custBills.size} entries • ${BillingCalculator.formatBdt(custTotal)}",
                                    "${custBills.size}টি এন্ট্রি • ${BillingCalculator.formatBdt(custTotal)}",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = SemanticInfo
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
                        selectorTestTag = "daily_entries_detail_month_selector",
                        allTimeTitle = tr("Show All Daily Bills", "সকল দৈনিক বিল", isBangla),
                        allTimeSubtitle = tr("Showing all daily bills for $custName", "$custName-এর সকল দৈনিক বিল", isBangla),
                        monthSubtitle = tr("Showing $selectedMonthLabel daily bills for $custName", "$selectedMonthLabel-এ $custName-এর দৈনিক বিল", isBangla),
                        showInlineAllTimeButton = false,
                        includeAllTimeFirst = true,
                        onSelectAllTime = onSelectAllTime,
                        allTimeLabel = tr("Show All", "সকল", isBangla)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val detailPeriodLabel = if (isAllTime) tr("All Time", "সর্বমোট", isBangla) else selectedMonthLabel
                    BillEntriesSummaryCard(
                        title = tr("Total Daily Bill ($detailPeriodLabel)", "মোট দৈনিক বিল ($detailPeriodLabel)", isBangla),
                        totalAmountPoisha = custTotal,
                        totalEntriesCount = custBills.size,
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        isBangla = isBangla,
                        testTag = "daily_entries_detail_summary_card"
                    )
                }

                if (custBills.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr("No daily bills in this period", "এই সময়ে কোনো দৈনিক বিল নেই", isBangla),
                            subtitle = tr("Tap + to add a daily bill for $custName.", "$custName-এর দৈনিক বিল যোগ করতে + ট্যাপ করুন।", isBangla)
                        )
                    }
                } else {
                    items(custBills, key = { it.id }) { bill ->
                        val isLocked = data.billingCycles.any {
                            it.customerId == bill.effectiveCustomerId() &&
                                it.billingMonth == bill.billingMonth &&
                                (selectedCustomer == null || !BillingCalculator.isPreReactivationBillingCycle(selectedCustomer, it)) &&
                                it.locked
                        }
                        val canModify = !isBusy && selectedCustomer != null && selectedCustomer.status != "closed" && !isLocked
                        FoodEntryDailyBillDetailCard(
                            bill = bill,
                            isBangla = isBangla,
                            canModify = canModify,
                            onClick = { viewingDailyBill = bill },
                            onDelete = { if (selectedCustomer != null) deletingDailyBill = selectedCustomer to bill }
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
                    modifier = Modifier.testTag("daily_entries_tab_customers")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text(tr("Daily Bill Entries", "দৈনিক বিল এন্ট্রি", isBangla), maxLines = 1) },
                    modifier = Modifier.testTag("daily_entries_tab_list")
                )
            }

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                floatingActionButton = {
                    if (dailyCustomers.isNotEmpty()) {
                        FloatingActionButton(
                            onClick = { showCustomerPickerForAdd = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("daily_entries_add_fab")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = tr("Add Daily Bill", "দৈনিক বিল যোগ করুন", isBangla))
                        }
                    }
                }
            ) { pad ->
                LazyColumn(
                    state = if (activeTab == 0) listState else entriesListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad)
                        .testTag(if (activeTab == 0) "daily_entries_customers_list" else "daily_entries_bills_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        SharedAccountingPeriodSelector(
                            data = data,
                            isBangla = isBangla,
                            onSelectMonth = onSelectMonth,
                            onReturnToCurrentMonth = onReturnToCurrentMonth,
                            selectorTestTag = "daily_entries_month_selector",
                            allTimeTitle = tr("Show All Daily Bills", "সকল দৈনিক বিল", isBangla),
                            allTimeSubtitle = tr("Showing all daily bills grouped by date", "তারিখ অনুযায়ী সকল দৈনিক বিল", isBangla),
                            monthSubtitle = tr("Showing daily bills for $selectedMonthLabel", "$selectedMonthLabel-এর দৈনিক বিল", isBangla),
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
                                .testTag("daily_entries_search_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val listPeriodLabel = if (isAllTime) tr("All Time", "সর্বমোট", isBangla) else selectedMonthLabel
                        val summaryTotalAmount = remember(activeTab, customerDateGroups, entryDateGroups) {
                            if (activeTab == 0) {
                                customerDateGroups.sumOf { section -> section.items.sumOf { it.totalPoisha } }
                            } else {
                                entryDateGroups.sumOf { section -> section.items.sumOf { it.effectiveGrandTotalPoisha() } }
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
                            title = tr("Total Daily Bill ($listPeriodLabel)", "মোট দৈনিক বিল ($listPeriodLabel)", isBangla),
                            totalAmountPoisha = summaryTotalAmount,
                            totalEntriesCount = summaryTotalCount,
                            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                            isBangla = isBangla,
                            testTag = if (activeTab == 0) "daily_entries_customers_summary_card" else "daily_entries_list_summary_card"
                        )
                    }

                    if (activeTab == 0) {
                        customerDateGroups.forEach { section ->
                            val totalEntriesForDay = section.items.sumOf { it.entryCount }
                            item(key = "daily_cust_header_${section.dateIso}") {
                                BillEntryDateHeaderRow(
                                    dateIso = section.dateIso,
                                    entryCount = totalEntriesForDay,
                                    isBangla = isBangla,
                                    testTagPrefix = "daily_entries_cust"
                                )
                            }
                            items(
                                items = section.items,
                                key = { "daily_cust_${section.dateIso}_${it.customerKey}" }
                            ) { summary ->
                                val summaryCode = summary.customer?.displayCustomerCode()
                                MessCard(
                                    onClick = { selectedCustomerKey = summary.customerKey },
                                    modifier = Modifier.testTag("daily_entries_customer_card_${section.dateIso}_${summary.customerKey}")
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
                                                color = SemanticInfo
                                            )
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
                            item(key = "daily_bill_header_${section.dateIso}") {
                                BillEntryDateHeaderRow(
                                    dateIso = section.dateIso,
                                    entryCount = section.items.size,
                                    isBangla = isBangla,
                                    testTagPrefix = "daily_entries_bill"
                                )
                            }
                            items(
                                items = section.items,
                                key = { "daily_bill_${section.dateIso}_${it.id}" }
                            ) { bill ->
                                val linkedCust = data.customerById(bill.effectiveCustomerId())
                                val isLocked = data.billingCycles.any {
                                    it.customerId == bill.effectiveCustomerId() &&
                                        it.billingMonth == bill.billingMonth &&
                                        (linkedCust == null || !BillingCalculator.isPreReactivationBillingCycle(linkedCust, it)) &&
                                        it.locked
                                }
                                val canModify = !isBusy && linkedCust != null && linkedCust.status != "closed" && !isLocked
                                FoodEntryDailyBillDetailCard(
                                    bill = bill,
                                    isBangla = isBangla,
                                    canModify = canModify,
                                    showCustomerName = true,
                                    customerCode = linkedCust?.displayCustomerCode(),
                                    onClick = { viewingDailyBill = bill },
                                    onDelete = { if (linkedCust != null) deletingDailyBill = linkedCust to bill }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomerPickerForAdd && dailyCustomers.isNotEmpty()) {
        var chosen by remember { mutableStateOf(dailyCustomers.first()) }
        AlertDialog(
            onDismissRequest = { showCustomerPickerForAdd = false },
            title = { Text(tr("Select Customer for Daily Bill", "দৈনিক বিলের গ্রাহক নির্বাচন", isBangla)) },
            text = {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(dailyCustomers, key = { it.id }) { c ->
                        FilterChip(
                            selected = chosen.id == c.id,
                            onClick = { chosen = c },
                            leadingIcon = {
                                CustomerAvatar(name = c.fullName, imageUrl = c.profileImageUrl, size = 24.dp)
                            },
                            label = { Text(c.fullName) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = chosen.id == c.id)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showCustomerPickerForAdd = false
                    addingDailyBillFor = chosen
                }) { Text(tr("Next", "পরবর্তী", isBangla)) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomerPickerForAdd = false }) { Text(tr("Cancel", "বাতিল", isBangla)) }
            }
        )
    }

    viewingDailyBill?.let { bill ->
        val linkedCust = data.customerById(bill.effectiveCustomerId())
        val isMonthLocked = data.billingCycles.any {
            it.customerId == bill.effectiveCustomerId() &&
                it.billingMonth == bill.billingMonth &&
                (linkedCust == null || !BillingCalculator.isPreReactivationBillingCycle(linkedCust, it)) &&
                it.locked
        }
        val canModify = !isBusy && linkedCust != null && linkedCust.status != "closed" && !isMonthLocked
        DailyBillDetailDialog(
            bill = bill,
            isBangla = isBangla,
            canModify = canModify,
            onDismiss = { viewingDailyBill = null },
            onEdit = {
                viewingDailyBill = null
                if (linkedCust != null) editingDailyBill = linkedCust to bill
            },
            onDelete = {
                viewingDailyBill = null
                if (linkedCust != null) deletingDailyBill = linkedCust to bill
            }
        )
    }

    if (dailyEditorCust != null) {
        LaunchedEffect(dailyEditorTarget?.id) {
            selectedDailyBillMealType = dailyEditorTarget?.normalizedMealType() ?: "breakfast"
        }
        DailyBillEditorDialog(
            recentCustomItems = data.recentCustomItemsFor(dailyEditorCust, targetRecentItems),
            editingBill = dailyEditorTarget,
            targetCustomerName = dailyEditorCust.fullName,
            isBangla = isBangla,
            isSubmitting = isBusy,
            onDismiss = {
                addingDailyBillFor = null
                editingDailyBill = null
            },
            onMealTypeSelected = { selectedDailyBillMealType = it },
            onSubmit = { billDate, items, note, token ->
                if (dailyEditorTarget != null) {
                    viewModel.updateDailyBill(
                        customer = dailyEditorCust,
                        bill = dailyEditorTarget,
                        billDate = billDate,
                        items = items,
                        note = note,
                        mealType = selectedDailyBillMealType
                    ) {
                        editingDailyBill = null
                    }
                } else {
                    viewModel.createDailyBill(
                        customer = dailyEditorCust,
                        billDate = billDate,
                        items = items,
                        note = note,
                        submissionToken = token,
                        mealType = selectedDailyBillMealType
                    ) {
                        addingDailyBillFor = null
                    }
                }
            }
        )
    }

    deletingDailyBill?.let { (cust, delBill) ->
        DeleteDailyBillConfirmDialog(
            bill = delBill,
            isBangla = isBangla,
            isSubmitting = isBusy,
            onDismiss = { deletingDailyBill = null },
            onConfirm = {
                viewModel.deleteDailyBill(cust, delBill) {
                    deletingDailyBill = null
                }
            }
        )
    }
}
