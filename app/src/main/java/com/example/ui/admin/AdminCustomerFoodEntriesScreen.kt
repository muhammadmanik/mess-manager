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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.ExtraFoodEntry
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MessCard
import com.example.ui.components.StatusBadge
import com.example.ui.customer.DailyBillDetailDialog
import com.example.ui.customer.DailyBillEditorDialog
import com.example.ui.customer.DeleteDailyBillConfirmDialog
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.WarningLight
import com.example.ui.theme.SemanticWarning
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.AdminViewModel
import com.example.util.BillingCalculator
import com.example.util.CustomerCodeUtils
import com.example.util.MessLabels
import com.example.util.tr

data class CustomerFoodEntrySummary(
    val customerKey: String,
    val customer: CustomerProfile?,
    val customerName: String,
    val customerPhone: String,
    val billingType: BillingType,
    val extraEntries: List<ExtraFoodEntry>,
    val dailyBills: List<DailyBill>,
    val entryCount: Int,
    val customItemCount: Int,
    val totalPoisha: Long
)

data class CustomFoodEntryItem(
    val key: String,
    val customerKey: String,
    val customer: CustomerProfile?,
    val customerName: String,
    val customerPhone: String,
    val billingType: BillingType,
    val itemName: String,
    val quantity: Long,
    val unitPricePoisha: Long,
    val subtotalPoisha: Long,
    val date: String,
    val createdAtSeconds: Long,
    val mealType: String?,
    val note: String?,
    val status: String,
    val sourceExtraEntry: ExtraFoodEntry? = null,
    val sourceDailyBill: DailyBill? = null
)

fun isCustomExtraFoodEntry(entry: ExtraFoodEntry): Boolean {
    return entry.source.equals("custom", ignoreCase = true) ||
        entry.foodItemId.startsWith("custom", ignoreCase = true)
}

fun isCustomDailyBillLineItem(item: DailyBillLineItem): Boolean {
    return item.source.equals("custom", ignoreCase = true) ||
        item.foodItemId.isNullOrBlank() ||
        item.foodItemId.startsWith("custom", ignoreCase = true)
}

/**
 * Pure in-memory aggregation of active food entries across both billing systems:
 * - MONTHLY_PACKAGE: [ExtraFoodEntry] (non-deleted)
 * - DAILY_ITEMIZED: [DailyBill] (non-deleted)
 * Security Deposit records are never passed in or mixed here.
 */
fun buildCustomerFoodEntrySummaries(
    customers: List<CustomerProfile>,
    extraFoodEntries: List<ExtraFoodEntry>,
    dailyBills: List<DailyBill>,
    isAllTime: Boolean,
    selectedMonth: String,
    referenceTodayDate: String = BillingCalculator.todayDate()
): List<CustomerFoodEntrySummary> {
    val customerMap = buildMap<String, CustomerProfile> {
        customers.forEach { c ->
            if (c.id.isNotBlank()) putIfAbsent(c.id, c)
            if (c.userId.isNotBlank()) putIfAbsent(c.userId, c)
        }
    }

    val scopedExtras = extraFoodEntries.filter { e ->
        e.status != "deleted" && if (isAllTime) {
            !BillingCalculator.isValidIsoDate(e.entryDate) || e.entryDate <= referenceTodayDate
        } else {
            e.billingMonth == selectedMonth
        }
    }

    val scopedDailyBills = dailyBills.filter { b ->
        b.status != "deleted" && if (isAllTime) {
            !BillingCalculator.isValidIsoDate(b.billDate) || b.billDate <= referenceTodayDate
        } else {
            b.billingMonth == selectedMonth
        }
    }

    val extrasByCustKey = mutableMapOf<String, MutableList<ExtraFoodEntry>>()
    for (entry in scopedExtras) {
        val resolvedCust = customerMap[entry.customerId] ?: customerMap[entry.userId]
        val key = resolvedCust?.id ?: entry.customerId.ifBlank { entry.userId }
        extrasByCustKey.getOrPut(key) { mutableListOf() }.add(entry)
    }

    val dailyBillsByCustKey = mutableMapOf<String, MutableList<DailyBill>>()
    for (bill in scopedDailyBills) {
        val resolvedCust = customerMap[bill.effectiveCustomerId()] ?: customerMap[bill.userId]
        val key = resolvedCust?.id ?: bill.effectiveCustomerId().ifBlank { bill.userId }
        dailyBillsByCustKey.getOrPut(key) { mutableListOf() }.add(bill)
    }

    val allKeys = (extrasByCustKey.keys + dailyBillsByCustKey.keys).toSet()

    return allKeys.mapNotNull { key ->
        val extras = extrasByCustKey[key].orEmpty().sortedWith(
            compareByDescending<ExtraFoodEntry> { it.entryDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
        val bills = dailyBillsByCustKey[key].orEmpty().sortedWith(
            compareByDescending<DailyBill> { it.billDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
        val totalEntries = extras.size + bills.size
        if (totalEntries == 0) return@mapNotNull null

        val cust = customerMap[key]
        val billingType = when {
            cust != null -> cust.effectiveBillingType()
            bills.isNotEmpty() && extras.isEmpty() -> BillingType.DAILY_ITEMIZED
            else -> BillingType.MONTHLY_PACKAGE
        }
        val extraTotal = extras
            .filter { it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
            .sumOf { it.totalPricePoisha }
        val dailyTotal = bills.sumOf { it.effectiveGrandTotalPoisha() }
        val customCount = extras.count { isCustomExtraFoodEntry(it) } +
            bills.sumOf { b -> b.items.count { isCustomDailyBillLineItem(it) } }
        val fallbackName = extras.firstOrNull()?.customerName?.takeIf { it.isNotBlank() }
            ?: bills.firstOrNull()?.customerName?.takeIf { it.isNotBlank() }
            ?: key

        CustomerFoodEntrySummary(
            customerKey = key,
            customer = cust,
            customerName = cust?.fullName?.ifBlank { fallbackName } ?: fallbackName,
            customerPhone = cust?.phone.orEmpty(),
            billingType = billingType,
            extraEntries = extras,
            dailyBills = bills,
            entryCount = totalEntries,
            customItemCount = customCount,
            totalPoisha = extraTotal + dailyTotal
        )
    }.sortedWith(
        compareByDescending<CustomerFoodEntrySummary> { it.totalPoisha }
            .thenByDescending { it.entryCount }
            .thenBy { it.customerName.lowercase() }
    )
}

/**
 * Pure in-memory aggregation of all custom food entries across both billing types.
 */
fun buildAllCustomFoodEntries(
    customers: List<CustomerProfile>,
    extraFoodEntries: List<ExtraFoodEntry>,
    dailyBills: List<DailyBill>,
    isAllTime: Boolean,
    selectedMonth: String,
    referenceTodayDate: String = BillingCalculator.todayDate()
): List<CustomFoodEntryItem> {
    val customerMap = buildMap<String, CustomerProfile> {
        customers.forEach { c ->
            if (c.id.isNotBlank()) putIfAbsent(c.id, c)
            if (c.userId.isNotBlank()) putIfAbsent(c.userId, c)
        }
    }

    val results = mutableListOf<CustomFoodEntryItem>()

    for (entry in extraFoodEntries) {
        if (entry.status == "deleted" || !isCustomExtraFoodEntry(entry)) continue
        val matchesPeriod = if (isAllTime) {
            !BillingCalculator.isValidIsoDate(entry.entryDate) || entry.entryDate <= referenceTodayDate
        } else {
            entry.billingMonth == selectedMonth
        }
        if (!matchesPeriod) continue

        val cust = customerMap[entry.customerId] ?: customerMap[entry.userId]
        val billingType = cust?.effectiveBillingType() ?: BillingType.MONTHLY_PACKAGE
        results.add(
            CustomFoodEntryItem(
                key = "extra_${entry.id}",
                customerKey = cust?.id ?: entry.customerId.ifBlank { entry.userId },
                customer = cust,
                customerName = cust?.fullName?.ifBlank { entry.customerName } ?: entry.customerName,
                customerPhone = cust?.phone.orEmpty(),
                billingType = billingType,
                itemName = entry.foodName,
                quantity = entry.quantity,
                unitPricePoisha = entry.unitPricePoisha,
                subtotalPoisha = entry.totalPricePoisha,
                date = entry.entryDate,
                createdAtSeconds = entry.createdAt?.seconds ?: 0L,
                mealType = entry.mealType,
                note = entry.note,
                status = entry.status,
                sourceExtraEntry = entry
            )
        )
    }

    for (bill in dailyBills) {
        if (bill.status == "deleted") continue
        val matchesPeriod = if (isAllTime) {
            !BillingCalculator.isValidIsoDate(bill.billDate) || bill.billDate <= referenceTodayDate
        } else {
            bill.billingMonth == selectedMonth
        }
        if (!matchesPeriod) continue

        val cust = customerMap[bill.effectiveCustomerId()] ?: customerMap[bill.userId]
        val billingType = cust?.effectiveBillingType() ?: BillingType.DAILY_ITEMIZED
        bill.items.forEachIndexed { idx, line ->
            if (!isCustomDailyBillLineItem(line)) return@forEachIndexed
            results.add(
                CustomFoodEntryItem(
                    key = "daily_${bill.id}_$idx",
                    customerKey = cust?.id ?: bill.effectiveCustomerId().ifBlank { bill.userId },
                    customer = cust,
                    customerName = cust?.fullName?.ifBlank { bill.customerName } ?: bill.customerName,
                    customerPhone = cust?.phone.orEmpty(),
                    billingType = billingType,
                    itemName = line.foodName.ifBlank { line.foodNameBn },
                    quantity = line.quantity,
                    unitPricePoisha = line.unitPricePoisha,
                    subtotalPoisha = line.effectiveSubtotalPoisha(),
                    date = bill.billDate,
                    createdAtSeconds = bill.createdAt?.seconds ?: 0L,
                    mealType = null,
                    note = bill.note,
                    status = bill.status,
                    sourceDailyBill = bill
                )
            )
        }
    }

    return results.sortedWith(
        compareByDescending<CustomFoodEntryItem> { it.date }
            .thenByDescending { it.createdAtSeconds }
            .thenBy { it.customerName.lowercase() }
    )
}

@Composable
fun AdminCustomerFoodEntriesScreen(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel,
    onSelectMonth: (String) -> Unit,
    onReturnToCurrentMonth: () -> Unit,
    onSelectAllTime: () -> Unit,
    customersTabListState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
    customEntriesTabListState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
) {
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCustomerKey by rememberSaveable { mutableStateOf<String?>(null) }

    var reviewingExtraEntry by remember { mutableStateOf<ExtraFoodEntry?>(null) }
    var deletingExtraEntry by remember { mutableStateOf<ExtraFoodEntry?>(null) }
    var showAddManualExtraDialog by remember { mutableStateOf(false) }

    var viewingDailyBill by remember { mutableStateOf<DailyBill?>(null) }
    var editingDailyBill by remember { mutableStateOf<Pair<CustomerProfile, DailyBill>?>(null) }
    var deletingDailyBill by remember { mutableStateOf<Pair<CustomerProfile, DailyBill>?>(null) }
    var addingDailyBillFor by remember { mutableStateOf<CustomerProfile?>(null) }

    if (selectedCustomerKey != null) {
        BackHandler { selectedCustomerKey = null }
    }

    val isAllTime = data.isAllTimeSelected
    val activeMonth = data.activeSelectedMonth
    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    val customerSummaries = remember(
        data.customers,
        data.extraFoodEntries,
        data.dailyBills,
        isAllTime,
        activeMonth,
        data.currentReferenceToday
    ) {
        buildCustomerFoodEntrySummaries(
            customers = data.customers,
            extraFoodEntries = data.extraFoodEntries,
            dailyBills = data.dailyBills,
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            referenceTodayDate = data.currentReferenceToday
        )
    }

    val allCustomEntries = remember(
        data.customers,
        data.extraFoodEntries,
        data.dailyBills,
        isAllTime,
        activeMonth,
        data.currentReferenceToday
    ) {
        buildAllCustomFoodEntries(
            customers = data.customers,
            extraFoodEntries = data.extraFoodEntries,
            dailyBills = data.dailyBills,
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            referenceTodayDate = data.currentReferenceToday
        )
    }

    val filteredCustomerSummaries = remember(customerSummaries, searchQuery) {
        if (searchQuery.isBlank()) {
            customerSummaries
        } else {
            customerSummaries.filter { s ->
                CustomerCodeUtils.matchesCustomerSearch(
                    query = searchQuery,
                    name = s.customerName,
                    phone = s.customerPhone,
                    email = s.customer?.email,
                    customerCode = s.customer?.customerCode
                )
            }
        }
    }

    val filteredCustomEntries = remember(allCustomEntries, searchQuery) {
        if (searchQuery.isBlank()) {
            allCustomEntries
        } else {
            allCustomEntries.filter { item ->
                CustomerCodeUtils.matchesCustomerSearch(
                    query = searchQuery,
                    name = item.customerName,
                    phone = item.customerPhone,
                    email = item.customer?.email,
                    customerCode = item.customer?.customerCode
                )
            }
        }
    }

    val selectedSummary = remember(customerSummaries, selectedCustomerKey) {
        selectedCustomerKey?.let { key -> customerSummaries.firstOrNull { it.customerKey == key } }
    }
    val selectedCustomerFallback = remember(data.customers, selectedCustomerKey) {
        selectedCustomerKey?.let { key -> data.customerById(key) }
    }

    val totalEntriesCount = remember(customerSummaries) { customerSummaries.sumOf { it.entryCount } }
    val totalPeriodPoisha = remember(customerSummaries) { customerSummaries.sumOf { it.totalPoisha } }
    val periodLabel = if (isAllTime) tr("All Time", "সর্বমোট", isBangla) else selectedMonthLabel

    val monthlyCustomers = remember(data.customers) {
        data.customers.filter { it.isMonthlyPackage() && it.status != "closed" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_customer_food_entries_screen")
    ) {
        if (selectedCustomerKey != null) {
            val detailCust = selectedSummary?.customer ?: selectedCustomerFallback
            val detailName = selectedSummary?.customerName ?: detailCust?.fullName ?: selectedCustomerKey.orEmpty()
            val detailType = selectedSummary?.billingType ?: detailCust?.effectiveBillingType() ?: BillingType.MONTHLY_PACKAGE
            val detailExtras = selectedSummary?.extraEntries.orEmpty()
            val detailDailyBills = selectedSummary?.dailyBills.orEmpty()

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                floatingActionButton = {
                    if (detailCust != null && detailCust.status != "closed") {
                        FloatingActionButton(
                            onClick = {
                                if (detailCust.isDailyItemized()) {
                                    addingDailyBillFor = detailCust
                                } else {
                                    showAddManualExtraDialog = true
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("food_entries_detail_add_fab")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = tr("Add Food Entry", "খাবার এন্ট্রি যোগ করুন", isBangla))
                        }
                    }
                }
            ) { pad ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad)
                        .testTag("food_entries_customer_detail_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SharedAccountingPeriodSelector(
                            data = data,
                            isBangla = isBangla,
                            onSelectMonth = onSelectMonth,
                            onReturnToCurrentMonth = onReturnToCurrentMonth,
                            selectorTestTag = "food_entries_detail_month_selector",
                            allTimeTitle = tr("All Time Food Entries", "সর্বমোট খাবার এন্ট্রি", isBangla),
                            allTimeSubtitle = tr(
                                "Showing all entries for $detailName",
                                "$detailName-এর সর্বমোট এন্ট্রি",
                                isBangla
                            ),
                            monthSubtitle = tr(
                                "Showing entries for $detailName in $selectedMonthLabel",
                                "$selectedMonthLabel-এ $detailName-এর এন্ট্রি",
                                isBangla
                            ),
                            includeAllTimeFirst = true,
                            onSelectAllTime = onSelectAllTime
                        )
                    }

                    item {
                        MessCard(
                            containerColor = EmeraldLight.copy(alpha = 0.25f),
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = { selectedCustomerKey = null },
                                    modifier = Modifier.testTag("food_entries_detail_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = tr("Back", "পেছনে", isBangla)
                                    )
                                }
                                CustomerAvatar(
                                    name = detailName,
                                    imageUrl = detailCust?.profileImageUrl,
                                    size = 44.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    val detailCode = detailCust?.displayCustomerCode()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = detailName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (detailCode != null) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier.testTag("food_entries_detail_customer_code")
                                            ) {
                                                Text(
                                                    text = detailCode,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (!detailCust?.phone.isNullOrBlank()) {
                                        Text(
                                            text = detailCust.phone,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    BillingTypeBadge(type = detailType, isBangla = isBangla)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = BillingCalculator.formatBdt(selectedSummary?.totalPoisha ?: 0L),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = tr(
                                            "${selectedSummary?.entryCount ?: 0} entries",
                                            "${selectedSummary?.entryCount ?: 0}টি এন্ট্রি",
                                            isBangla
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (detailExtras.isEmpty() && detailDailyBills.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = tr("No food entries in $periodLabel", "$periodLabel-এ কোনো খাবার এন্ট্রি নেই", isBangla),
                                subtitle = tr(
                                    "Switch the Month Selector above to view entries from another period.",
                                    "অন্য সময়ের এন্ট্রি দেখতে উপরের মাস নির্বাচন পরিবর্তন করুন।",
                                    isBangla
                                )
                            )
                        }
                    }

                    if (detailDailyBills.isNotEmpty()) {
                        item {
                            Text(
                                text = tr("Daily Bill Entries (${detailDailyBills.size})", "দৈনিক বিল এন্ট্রি (${detailDailyBills.size})", isBangla),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SemanticInfo
                            )
                        }
                        items(detailDailyBills, key = { "detail_daily_${it.id}" }) { bill ->
                            val isMonthLocked = data.billingCycles.any {
                                it.customerId == bill.effectiveCustomerId() &&
                                    it.billingMonth == bill.billingMonth &&
                                    it.locked
                            }
                            val canModify = !isBusy && detailCust != null && detailCust.status != "closed" && !isMonthLocked
                            FoodEntryDailyBillDetailCard(
                                bill = bill,
                                isBangla = isBangla,
                                canModify = canModify,
                                onClick = { viewingDailyBill = bill },
                                onDelete = { if (detailCust != null) deletingDailyBill = detailCust to bill }
                            )
                        }
                    }

                    if (detailExtras.isNotEmpty()) {
                        item {
                            Text(
                                text = tr("Extra Food Entries (${detailExtras.size})", "অতিরিক্ত খাবার এন্ট্রি (${detailExtras.size})", isBangla),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(detailExtras, key = { "detail_extra_${it.id}" }) { entry ->
                            ExtraFoodEntryDetailCard(
                                entry = entry,
                                isBangla = isBangla,
                                isBusy = isBusy,
                                onClick = { reviewingExtraEntry = entry },
                                onDelete = { deletingExtraEntry = entry },
                                onApprove = {
                                    viewModel.reviewExtraFoodEntry(entry, entry.quantity, "approved", entry.note, onDone = {})
                                },
                                onReject = {
                                    viewModel.reviewExtraFoodEntry(entry, entry.quantity, "rejected", entry.note ?: "Rejected by admin", onDone = {})
                                }
                            )
                        }
                    }
                }
            }
        } else {
            TabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = {
                        Text(
                            tr(
                                "Customers (${filteredCustomerSummaries.size})",
                                "গ্রাহক (${filteredCustomerSummaries.size})",
                                isBangla
                            ),
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("food_entries_tab_customers")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = {
                        Text(
                            tr(
                                "All Custom Entries (${filteredCustomEntries.size})",
                                "সকল কাস্টম (${filteredCustomEntries.size})",
                                isBangla
                            ),
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("food_entries_tab_custom")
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
                            modifier = Modifier.testTag("food_entries_add_fab")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = tr("Add Extra Food Bill", "অতিরিক্ত খাবার বিল যোগ", isBangla))
                        }
                    }
                }
            ) { pad ->
                LazyColumn(
                    state = if (activeTab == 0) customersTabListState else customEntriesTabListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad)
                        .testTag(if (activeTab == 0) "food_entries_customers_list" else "food_entries_custom_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SharedAccountingPeriodSelector(
                            data = data,
                            isBangla = isBangla,
                            onSelectMonth = onSelectMonth,
                            onReturnToCurrentMonth = onReturnToCurrentMonth,
                            selectorTestTag = "food_entries_month_selector",
                            allTimeTitle = tr("All Time Food Entries", "সর্বমোট খাবার এন্ট্রি", isBangla),
                            allTimeSubtitle = tr(
                                "${customerSummaries.size} customer(s) • $totalEntriesCount entries • ${BillingCalculator.formatBdt(totalPeriodPoisha)}",
                                "${customerSummaries.size} জন গ্রাহক • $totalEntriesCount টি এন্ট্রি • ${BillingCalculator.formatBdt(totalPeriodPoisha)}",
                                isBangla
                            ),
                            monthSubtitle = tr(
                                "${customerSummaries.size} customer(s) • $totalEntriesCount entries • ${BillingCalculator.formatBdt(totalPeriodPoisha)}",
                                "${customerSummaries.size} জন গ্রাহক • $totalEntriesCount টি এন্ট্রি • ${BillingCalculator.formatBdt(totalPeriodPoisha)}",
                                isBangla
                            ),
                            includeAllTimeFirst = true,
                            onSelectAllTime = onSelectAllTime
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    tr(
                                        "Search by name, phone, or User ID",
                                        "নাম, ফোন বা ইউজার আইডি দিয়ে খুঁজুন",
                                        isBangla
                                    )
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null)
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("food_entries_search_input")
                        )
                    }

                    if (activeTab == 0) {
                        if (filteredCustomerSummaries.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = tr(
                                        if (searchQuery.isNotBlank()) "No matching customers" else "No customers with food entries in $periodLabel",
                                        if (searchQuery.isNotBlank()) "মিল থাকা কোনো গ্রাহক নেই" else "$periodLabel-এ কোনো গ্রাহকের খাবার এন্ট্রি নেই",
                                        isBangla
                                    ),
                                    subtitle = tr(
                                        if (searchQuery.isNotBlank()) "Try another name, phone number, or User ID." else "Only customers with at least one Extra Food or Daily Bill entry appear here.",
                                        if (searchQuery.isNotBlank()) "অন্য নাম, ফোন বা ইউজার আইডি দিয়ে চেষ্টা করুন।" else "শুধুমাত্র কমপক্ষে একটি অতিরিক্ত খাবার বা দৈনিক বিল এন্ট্রি থাকা গ্রাহকরা এখানে দেখাবেন।",
                                        isBangla
                                    )
                                )
                            }
                        } else {
                            items(filteredCustomerSummaries, key = { it.customerKey }) { summary ->
                                val summaryCode = summary.customer?.displayCustomerCode()
                                MessCard(
                                    onClick = { selectedCustomerKey = summary.customerKey },
                                    modifier = Modifier.testTag("food_entries_customer_card_${summary.customerKey}")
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
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                        modifier = Modifier.testTag("food_entries_customer_code_${summary.customerKey}")
                                                    ) {
                                                        Text(
                                                            text = summaryCode,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (summary.customerPhone.isNotBlank()) {
                                                Text(
                                                    text = summary.customerPhone,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                BillingTypeBadge(type = summary.billingType, isBangla = isBangla)
                                                if (summary.customItemCount > 0) {
                                                    CustomItemPill(
                                                        label = tr("${summary.customItemCount} custom", "${summary.customItemCount} কাস্টম", isBangla)
                                                    )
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
                        if (filteredCustomEntries.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = tr(
                                        if (searchQuery.isNotBlank()) "No matching custom entries" else "No custom food entries in $periodLabel",
                                        if (searchQuery.isNotBlank()) "মিল থাকা কোনো কাস্টম এন্ট্রি নেই" else "$periodLabel-এ কোনো কাস্টম খাবার এন্ট্রি নেই",
                                        isBangla
                                    ),
                                    subtitle = tr(
                                        if (searchQuery.isNotBlank()) "Try another name, phone number, or User ID." else "Custom items added by Monthly Package or Daily Bill customers appear here.",
                                        if (searchQuery.isNotBlank()) "অন্য নাম, ফোন বা ইউজার আইডি দিয়ে চেষ্টা করুন।" else "মাসিক প্যাকেজ বা দৈনিক বিল গ্রাহকদের কাস্টম খাবার আইটেম এখানে দেখাবে।",
                                        isBangla
                                    )
                                )
                            }
                        } else {
                            items(filteredCustomEntries, key = { it.key }) { item ->
                                val itemCode = item.customer?.displayCustomerCode()
                                MessCard(
                                    onClick = {
                                        when {
                                            item.sourceExtraEntry != null -> reviewingExtraEntry = item.sourceExtraEntry
                                            item.sourceDailyBill != null -> viewingDailyBill = item.sourceDailyBill
                                            else -> selectedCustomerKey = item.customerKey
                                        }
                                    },
                                    modifier = Modifier.testTag("custom_food_entry_card_${item.key}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CustomerAvatar(
                                            name = item.customerName,
                                            imageUrl = item.customer?.profileImageUrl,
                                            size = 40.dp
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${item.itemName} × ${item.quantity}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = buildString {
                                                    append(item.customerName)
                                                    if (itemCode != null) {
                                                        append(" ")
                                                        append(itemCode)
                                                    }
                                                    if (item.customerPhone.isNotBlank()) {
                                                        append(" • ")
                                                        append(item.customerPhone)
                                                    }
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                BillingTypeBadge(type = item.billingType, isBangla = isBangla)
                                                CustomItemPill(label = tr("Custom", "কাস্টম", isBangla))
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = buildString {
                                                    append(BillingCalculator.formatDisplayDate(item.date))
                                                    if (!item.mealType.isNullOrBlank()) {
                                                        append(" • ")
                                                        append(MessLabels.mealType(item.mealType, isBangla))
                                                    }
                                                    append(" • ")
                                                    append(BillingCalculator.formatBdt(item.unitPricePoisha))
                                                    append("/${tr("ea", "টি", isBangla)}")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!item.note.isNullOrBlank()) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = item.note,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = BillingCalculator.formatBdt(item.subtotalPoisha),
                                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            StatusBadge(status = item.status, isBangla = isBangla)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetRecentItems by viewModel.targetCustomerRecentItems.collectAsStateWithLifecycle()
    val dailyEditorCust = addingDailyBillFor ?: editingDailyBill?.first
    val dailyEditorTarget = editingDailyBill?.second
    var manualDialogCustomer by remember(showAddManualExtraDialog, selectedSummary?.customer?.id) {
        mutableStateOf(
            selectedSummary?.customer?.takeIf { it.isMonthlyPackage() }
                ?: monthlyCustomers.firstOrNull()
        )
    }
    val activeRecentTarget = when {
        dailyEditorCust != null -> dailyEditorCust
        showAddManualExtraDialog -> manualDialogCustomer
        else -> null
    }
    LaunchedEffect(activeRecentTarget?.id, activeRecentTarget?.userId) {
        if (activeRecentTarget != null) {
            viewModel.observeRecentItemsFor(activeRecentTarget)
        }
    }

    // Dialogs
    if (showAddManualExtraDialog && monthlyCustomers.isNotEmpty()) {
        val initialCust = selectedSummary?.customer?.takeIf { it.isMonthlyPackage() }
        AdminManualExtraFoodDialog(
            customers = monthlyCustomers,
            initialCustomer = initialCust,
            recentCustomItemsForCustomer = { cust ->
                val isObservedTarget = activeRecentTarget != null &&
                    (cust.id == activeRecentTarget.id ||
                        (cust.userId.isNotBlank() && cust.userId == activeRecentTarget.userId))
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
                    colors = ButtonDefaults.buttonColors(containerColor = SemanticDanger),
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

    viewingDailyBill?.let { bill ->
        val linkedCust = data.customerById(bill.effectiveCustomerId())
        val isMonthLocked = data.billingCycles.any {
            it.customerId == bill.effectiveCustomerId() &&
                it.billingMonth == bill.billingMonth &&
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
            onSubmit = { billDate, items, note, token ->
                if (dailyEditorTarget != null) {
                    viewModel.updateDailyBill(
                        customer = dailyEditorCust,
                        bill = dailyEditorTarget,
                        billDate = billDate,
                        items = items,
                        note = note
                    ) {
                        editingDailyBill = null
                    }
                } else {
                    viewModel.createDailyBill(
                        customer = dailyEditorCust,
                        billDate = billDate,
                        items = items,
                        note = note,
                        submissionToken = token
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

@Composable
private fun BillingTypeBadge(
    type: BillingType,
    isBangla: Boolean
) {
    val isDaily = type == BillingType.DAILY_ITEMIZED
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isDaily) InfoLight else EmeraldLight,
        border = BorderStroke(
            width = 1.dp,
            color = if (isDaily) SemanticInfo.copy(alpha = 0.5f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        )
    ) {
        Text(
            text = MessLabels.billingTypeShort(type, isBangla),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isDaily) SemanticInfo else MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CustomItemPill(label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = WarningLight,
        border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = SemanticWarning,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun FoodEntryDailyBillDetailCard(
    bill: DailyBill,
    isBangla: Boolean,
    canModify: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    MessCard(
        onClick = onClick,
        borderColor = SemanticInfo.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = BillingCalculator.formatDisplayDate(bill.billDate),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tr(
                        "${bill.effectiveItemCount()} item(s)",
                        "${bill.effectiveItemCount()}টি আইটেম",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = BillingCalculator.formatBdt(bill.effectiveGrandTotalPoisha()),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = SemanticInfo
                    )
                    StatusBadge(status = bill.status, isBangla = isBangla)
                }
                if (canModify) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = tr("Delete Entry", "এন্ট্রি মুছুন", isBangla),
                            tint = SemanticDanger
                        )
                    }
                }
            }
        }
        if (bill.items.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                bill.items.forEach { item ->
                    val isCustom = isCustomDailyBillLineItem(item)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${if (isBangla && item.foodNameBn.isNotBlank()) item.foodNameBn else item.foodName} × ${item.quantity}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isCustom) {
                                CustomItemPill(label = tr("Custom", "কাস্টম", isBangla))
                            }
                        }
                        Text(
                            text = "${BillingCalculator.formatBdt(item.unitPricePoisha)}/${tr("ea", "টি", isBangla)} = ${BillingCalculator.formatBdt(item.effectiveSubtotalPoisha())}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (!bill.note.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = bill.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ExtraFoodEntryDetailCard(
    entry: ExtraFoodEntry,
    isBangla: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val isCustom = isCustomExtraFoodEntry(entry)
    MessCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${entry.foodName} × ${entry.quantity}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCustom) {
                        CustomItemPill(label = tr("Custom", "কাস্টম", isBangla))
                    }
                }
                Text(
                    text = "${BillingCalculator.formatDisplayDate(entry.entryDate)} • ${MessLabels.mealType(entry.mealType, isBangla)} • ${BillingCalculator.formatBdt(entry.unitPricePoisha)}/${tr("ea", "টি", isBangla)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!entry.note.isNullOrBlank()) {
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = BillingCalculator.formatBdt(entry.totalPricePoisha),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    StatusBadge(status = entry.status, isBangla = isBangla)
                }
                IconButton(
                    onClick = onDelete,
                    enabled = !isBusy
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = tr("Delete Entry", "এন্ট্রি মুছুন", isBangla),
                        tint = SemanticDanger
                    )
                }
            }
        }
        if (entry.status == "pending") {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onReject,
                    enabled = !isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SemanticDanger),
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
