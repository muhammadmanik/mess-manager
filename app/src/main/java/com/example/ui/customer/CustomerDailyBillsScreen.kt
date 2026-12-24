package com.example.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.ExtraFoodDraftItem
import com.example.data.model.RecentCustomItem
import com.example.data.model.filterRecentCustomItems
import com.example.ui.components.DraftItemSnapshotEditDialog
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.MessCard
import com.example.ui.components.RecentCustomItemRowCard
import com.example.ui.components.RecentCustomItemSearchField
import com.example.ui.components.RecentCustomItemsEmptyState
import com.example.ui.components.SelectedDraftItemsCard
import com.example.ui.components.SharedMonthSelectorBar
import com.example.ui.components.SharedOlderMonthSelectorDialog
import com.example.ui.components.messDangerButtonColors
import com.example.ui.components.messDangerOutlinedBorder
import com.example.ui.components.messDangerOutlinedButtonColors
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.components.partitionMonthsForSelector
import com.example.ui.admin.BillEntryDateHeaderRow
import com.example.ui.admin.buildDescendingDatesForPeriod
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SecondaryCyan
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SurfaceSecondary
import com.example.ui.viewmodel.CustomerDashboardData
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr
import java.util.UUID

@Composable
fun MealPeriodFilterChipRow(
    selectedMeal: String,
    onSelectMeal: (String) -> Unit,
    isBangla: Boolean,
    testTagPrefix: String = "meal_filter"
) {
    val options = listOf("all", "breakfast", "lunch", "dinner")
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(options) { slot ->
            val label = if (slot == "all") {
                tr("All", "সব", isBangla)
            } else {
                MessLabels.mealType(slot, isBangla)
            }
            FilterChip(
                selected = selectedMeal == slot,
                onClick = { onSelectMeal(slot) },
                label = { Text(label) },
                colors = messFilterChipColors(
                    selectedContainerColor = InfoLight,
                    selectedContentColor = SecondaryCyan
                ),
                border = messFilterChipBorder(
                    enabled = true,
                    selected = selectedMeal == slot,
                    selectedBorderColor = SecondaryCyan
                ),
                modifier = Modifier.testTag("${testTagPrefix}_$slot")
            )
        }
    }
}

@Composable
fun CustomerDailyBillsScreen(
    data: CustomerDashboardData,
    customer: CustomerProfile,
    selectedPeriod: String,
    isBangla: Boolean,
    readOnly: Boolean = false,
    onSelectPeriod: (String) -> Unit,
    onAddBillClick: () -> Unit,
    onEditBillClick: (DailyBill) -> Unit,
    onDeleteBillClick: (DailyBill) -> Unit
) {
    val activeBills = remember(data.dailyBills) {
        data.dailyBills
            .filter { it.status != "deleted" }
            .sortedWith(
                compareByDescending<DailyBill> { it.billDate }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
            )
    }

    val currentRefMonth = data.currentReferenceMonth
    val monthPartition = remember(data.availableMonths, activeBills, currentRefMonth) {
        partitionMonthsForSelector(
            months = data.availableMonths + activeBills.map { it.billingMonth } + listOf(currentRefMonth),
            currentMonth = currentRefMonth,
            maxVisible = 12
        )
    }
    val dynamicMonths = monthPartition.visibleMonths
    val visibleRecentMonths = monthPartition.visibleMonths
    val olderMonths = monthPartition.olderMonths
    var showOlderMonthsDialog by remember { mutableStateOf(false) }

    val isShowAll = selectedPeriod == "show_all"
    val effectiveMonth = remember(selectedPeriod, dynamicMonths, currentRefMonth) {
        if (!isShowAll && BillingCalculator.isValidBillingMonth(selectedPeriod)) {
            selectedPeriod
        } else {
            dynamicMonths.firstOrNull() ?: currentRefMonth
        }
    }

    var selectedMealFilter by remember { mutableStateOf("all") }

    val periodScopedBills = remember(activeBills, isShowAll, effectiveMonth) {
        if (isShowAll) activeBills else activeBills.filter { it.billingMonth == effectiveMonth }
    }
    val scopedBills = remember(periodScopedBills, selectedMealFilter) {
        if (selectedMealFilter == "all") {
            periodScopedBills
        } else {
            periodScopedBills.filter { it.normalizedMealType().equals(selectedMealFilter, ignoreCase = true) }
        }
    }
    val groupedDates = remember(scopedBills, periodScopedBills, isShowAll, effectiveMonth, data.currentReferenceToday) {
        val byDate = scopedBills.groupBy { it.billDate }
        val dates = buildDescendingDatesForPeriod(
            isAllTime = isShowAll,
            selectedMonth = effectiveMonth,
            existingDates = periodScopedBills.map { it.billDate },
            referenceTodayDate = data.currentReferenceToday
        )
        dates.map { dateIso -> dateIso to (byDate[dateIso].orEmpty()) }
    }

    val totalAmountPoisha = remember(scopedBills) {
        scopedBills.sumOf { it.effectiveGrandTotalPoisha() }
    }
    val paidAmountPoisha = remember(data.payments, isShowAll, effectiveMonth, data.currentReferenceToday) {
        data.payments
            .filter { payment ->
                payment.status == "verified" &&
                    BillingCalculator.isFoodBillPayment(payment) &&
                    (!BillingCalculator.isValidIsoDate(payment.paymentDate) || payment.paymentDate <= data.currentReferenceToday) &&
                    (isShowAll || payment.billingMonth == effectiveMonth)
            }
            .sumOf { it.amountPoisha }
    }
    val dueAmountPoisha = remember(totalAmountPoisha, paidAmountPoisha) {
        (totalAmountPoisha - paidAmountPoisha).coerceAtLeast(0L)
    }
    val periodLabel = if (isShowAll) {
        tr("All Time", "সর্বমোট", isBangla)
    } else {
        BillingCalculator.formatMonthLabel(effectiveMonth, isBangla)
    }

    var viewingBill by remember { mutableStateOf<DailyBill?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_daily_bills_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Daily Bills", "দৈনিক বিল", isBangla),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$periodLabel • ${tr("Daily Itemized Food Log", "প্রতিদিনের খাবারের হিসাব", isBangla)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!readOnly) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onAddBillClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("daily_bills_add_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("Add Bill", "বিল যোগ করুন", isBangla))
                    }
                }
            }
        }

        // Shared horizontal month selector with Show All first
        item {
            SharedMonthSelectorBar(
                visibleMonths = visibleRecentMonths,
                selectedMonth = effectiveMonth,
                isAllTimeSelected = isShowAll,
                isBangla = isBangla,
                onSelectMonth = onSelectPeriod,
                olderMonths = olderMonths,
                currentMonth = monthPartition.effectiveCurrentMonth,
                includeAllTimeFirst = true,
                onSelectAllTime = { onSelectPeriod("show_all") },
                allTimeLabel = tr("Show All", "সব দেখুন", isBangla),
                onOpenOlderMonthPicker = { showOlderMonthsDialog = true },
                alwaysShowOlderMonthsButton = true,
                allTimeChipTestTag = "daily_bills_show_all_chip",
                monthChipTagPrefix = "daily_bills_month_chip",
                olderMonthButtonTestTag = "daily_bills_older_months_chip",
                modifier = Modifier.testTag("daily_bills_period_selector")
            )
        }

        // Summary Card reusing exact Total Extra Bill card structure & visual hierarchy
        item {
            MessCard(
                containerColor = InfoLight,
                borderColor = SemanticInfo.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("daily_bills_total_amount_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(InfoLight),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                                contentDescription = tr("Total Daily Bill", "মোট দৈনিক বিল", isBangla),
                                tint = SemanticInfo,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = tr("Total Daily Bill ($periodLabel)", "মোট দৈনিক বিল ($periodLabel)", isBangla),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("daily_bills_period_label_text")
                            )
                            Text(
                                text = tr(
                                    "${scopedBills.size} item(s) recorded",
                                    "${scopedBills.size}টি এন্ট্রি নথিভুক্ত",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${tr("Paid", "পরিশোধিত", isBangla)}: ${BillingCalculator.formatBdt(paidAmountPoisha)} • ${tr("Due", "বকেয়া", isBangla)}: ${BillingCalculator.formatBdt(dueAmountPoisha)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("daily_bills_paid_amount_text")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = BillingCalculator.formatBdt(totalAmountPoisha),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = SemanticInfo,
                        modifier = Modifier.testTag("daily_bills_total_amount_value")
                    )
                }
            }
        }

        item {
            MealPeriodFilterChipRow(
                selectedMeal = selectedMealFilter,
                onSelectMeal = { selectedMealFilter = it },
                isBangla = isBangla,
                testTagPrefix = "daily_bills_meal_filter"
            )
        }

        groupedDates.forEach { (dateIso, dayBills) ->
            val dayTotal = dayBills.sumOf { it.effectiveGrandTotalPoisha() }
            item(key = "daily_date_hdr_$dateIso") {
                BillEntryDateHeaderRow(
                    dateIso = dateIso,
                    entryCount = dayBills.size,
                    totalPoisha = dayTotal,
                    isBangla = isBangla
                )
            }
            if (dayBills.isEmpty()) {
                item(key = "daily_date_empty_$dateIso") {
                    Text(
                        text = tr("No entries", "কোনো এন্ট্রি নেই", isBangla),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
            } else {
                items(dayBills, key = { it.id }) { bill ->
                    DailyBillEntryCard(
                        bill = bill,
                        isBangla = isBangla,
                        canModify = false,
                        onCardClick = { viewingBill = bill },
                        onEditClick = { onEditBillClick(bill) },
                        onDeleteClick = { onDeleteBillClick(bill) }
                    )
                }
            }
        }
    }

    if (showOlderMonthsDialog) {
        val startMonth = olderMonths.lastOrNull()
            ?: visibleRecentMonths.lastOrNull()
            ?: monthPartition.effectiveCurrentMonth
        SharedOlderMonthSelectorDialog(
            olderMonths = olderMonths,
            selectedMonth = effectiveMonth,
            isAllTimeSelected = isShowAll,
            accountingStartMonth = startMonth,
            currentReferenceMonth = monthPartition.effectiveCurrentMonth,
            isBangla = isBangla,
            onSelectMonth = onSelectPeriod,
            onSelectCurrentMonth = { onSelectPeriod(monthPartition.effectiveCurrentMonth) },
            onDismiss = { showOlderMonthsDialog = false }
        )
    }

    viewingBill?.let { detailBill ->
        DailyBillDetailDialog(
            bill = detailBill,
            isBangla = isBangla,
            canModify = false,
            onDismiss = { viewingBill = null },
            onEdit = {
                viewingBill = null
                onEditBillClick(detailBill)
            },
            onDelete = {
                viewingBill = null
                onDeleteBillClick(detailBill)
            }
        )
    }
}

@Composable
fun DailyBillEntryCard(
    bill: DailyBill,
    isBangla: Boolean,
    canModify: Boolean,
    onCardClick: () -> Unit = {},
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    MessCard(
        onClick = onCardClick,
        modifier = Modifier.testTag("daily_bill_card_${bill.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${BillingCalculator.formatDisplayDate(bill.billDate)} • ${MessLabels.mealType(bill.normalizedMealType(), isBangla)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tr(
                        "${bill.effectiveItemCount()} item(s) • ${bill.totalQuantity()} qty",
                        "${bill.effectiveItemCount()}টি আইটেম • মোট ${bill.totalQuantity()}টি",
                        isBangla
                    ) + if (bill.creatorRole == "admin") {
                        " • ${tr("Added by Admin", "অ্যাডমিন যুক্ত করেছেন", isBangla)}"
                    } else {
                        ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = BillingCalculator.formatBdt(bill.effectiveGrandTotalPoisha()),
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (bill.items.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                bill.items.forEach { item ->
                    val displayName = if (isBangla) item.foodNameBn.ifBlank { item.foodName } else item.foodName
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$displayName × ${item.quantity} (${BillingCalculator.formatBdt(item.unitPricePoisha)})",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = BillingCalculator.formatBdt(item.effectiveSubtotalPoisha()),
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (!bill.note.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${tr("Note", "নোট", isBangla)}: ${bill.note}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (canModify) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier.testTag("edit_daily_bill_${bill.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = tr("Edit daily bill", "দৈনিক বিল সম্পাদনা করুন", isBangla),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("delete_daily_bill_${bill.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = tr("Delete daily bill", "দৈনিক বিল মুছুন", isBangla),
                        tint = SemanticDanger
                    )
                }
            }
        }
    }
}

@Composable
fun DailyBillDetailDialog(
    bill: DailyBill,
    isBangla: Boolean,
    canModify: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("daily_bill_detail_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Daily Bill Details", "দৈনিক বিলের বিস্তারিত", isBangla))
                Text(
                    text = "${BillingCalculator.formatDisplayDate(bill.billDate)} • ${MessLabels.mealType(bill.normalizedMealType(), isBangla)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                bill.items.forEach { item ->
                    val name = if (isBangla) item.foodNameBn.ifBlank { item.foodName } else item.foodName
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$name × ${item.quantity}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${BillingCalculator.formatBdt(item.unitPricePoisha)}/${tr("unit", "টি", isBangla)} • ${MessLabels.extraFoodSource(item.source, isBangla)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = BillingCalculator.formatBdt(item.effectiveSubtotalPoisha()),
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (!bill.note.isNullOrBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "${tr("Note", "নোট", isBangla)}: ${bill.note}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Grand Total", "সর্বমোট বিল", isBangla),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = BillingCalculator.formatBdt(bill.effectiveGrandTotalPoisha()),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            if (canModify) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = messDangerOutlinedButtonColors(),
                        border = messDangerOutlinedBorder(enabled = true)
                    ) {
                        Text(tr("Delete", "মুছুন", isBangla))
                    }
                    Button(onClick = onEdit) {
                        Text(tr("Edit", "সম্পাদনা", isBangla))
                    }
                }
            } else {
                Button(onClick = onDismiss) {
                    Text(tr("Close", "বন্ধ করুন", isBangla))
                }
            }
        },
        dismissButton = {
            if (canModify) {
                TextButton(onClick = onDismiss) {
                    Text(tr("Close", "বন্ধ করুন", isBangla))
                }
            }
        }
    )
}

@Composable
fun DailyBillEditorDialog(
    recentCustomItems: List<RecentCustomItem> = emptyList(),
    editingBill: DailyBill? = null,
    targetCustomerName: String? = null,
    isBangla: Boolean,
    isSubmitting: Boolean,
    submissionError: String? = null,
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit,
    onMealTypeSelected: ((String) -> Unit)? = null,
    onSubmit: (billDate: String, items: List<ExtraFoodDraftItem>, note: String?, submissionToken: String) -> Unit
) {
    val initialEditedItems = remember(editingBill) {
        editingBill?.items?.map { item ->
            ExtraFoodDraftItem(
                foodItemId = item.foodItemId ?: "edit_${UUID.randomUUID().toString().take(8)}",
                foodName = item.foodName,
                foodNameBn = item.foodNameBn.ifBlank { item.foodName },
                quantity = item.quantity,
                unitPricePoisha = item.unitPricePoisha,
                source = item.source.ifBlank { "custom" }
            )
        }.orEmpty()
    }

    var billDate by remember(editingBill) {
        mutableStateOf(editingBill?.billDate?.takeIf { BillingCalculator.isValidIsoDate(it) } ?: BillingCalculator.todayDate())
    }
    var mealType by remember(editingBill) {
        mutableStateOf(editingBill?.normalizedMealType() ?: "breakfast")
    }
    var entryMode by remember(editingBill) { mutableStateOf("recent") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedQuantities by remember(editingBill) { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var priceOverridesPoisha by remember(editingBill) { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var customDraftItems by remember(editingBill) { mutableStateOf(initialEditedItems) }
    var editingDraftItem by remember { mutableStateOf<ExtraFoodDraftItem?>(null) }
    var customName by remember { mutableStateOf("") }
    var customPriceTaka by remember { mutableStateOf("") }
    var customQty by remember { mutableStateOf("1") }
    var note by remember(editingBill) { mutableStateOf(editingBill?.note.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var submissionToken by remember(editingBill) { mutableStateOf(UUID.randomUUID().toString()) }

    LaunchedEffect(submissionError) {
        if (submissionError != null) {
            submissionToken = UUID.randomUUID().toString()
        }
    }

    val filteredRecentItems = remember(recentCustomItems, searchQuery) {
        filterRecentCustomItems(recentCustomItems, searchQuery)
    }

    val stagedDraftItems = remember(selectedQuantities, priceOverridesPoisha, recentCustomItems, customDraftItems) {
        val fromRecent = recentCustomItems.mapNotNull { item ->
            val qty = selectedQuantities[item.id] ?: 0L
            if (qty > 0L) {
                val unitPrice = priceOverridesPoisha[item.id] ?: item.unitPricePoisha
                ExtraFoodDraftItem(
                    foodItemId = "custom_${item.id}",
                    foodName = item.name,
                    foodNameBn = item.nameBn.ifBlank { item.name },
                    quantity = qty,
                    unitPricePoisha = unitPrice,
                    source = "custom"
                )
            } else null
        }
        fromRecent + customDraftItems
    }

    fun parseInlineCustomItemOrNull(): Pair<ExtraFoodDraftItem?, String?> {
        val trimmedName = customName.trim()
        val hasAnyCustomInput = trimmedName.isNotEmpty() || customPriceTaka.trim().isNotEmpty()
        if (!hasAnyCustomInput) {
            return if (entryMode == "custom" && stagedDraftItems.isEmpty()) {
                null to tr(
                    "Please enter a food item name and price.",
                    "অনুগ্রহ করে খাবারের নাম এবং মূল্য লিখুন।",
                    isBangla
                )
            } else {
                null to null
            }
        }
        if (trimmedName.isEmpty() || trimmedName.length > 80) {
            return null to tr(
                "Food item name is required (1-80 characters).",
                "খাবারের নাম প্রয়োজন (১-৮০ অক্ষর)।",
                isBangla
            )
        }
        val pricePoisha = BillingCalculator.takaToPoisha(customPriceTaka)
        if (pricePoisha == null || pricePoisha < 100L || pricePoisha > 10_000_000L) {
            return null to tr(
                "Please enter a valid unit price of at least ৳1.",
                "অনুগ্রহ করে প্রতি পিস কমপক্ষে ৳১ সঠিক মূল্য লিখুন।",
                isBangla
            )
        }
        val qtyLong = customQty.trim().toLongOrNull()
        if (qtyLong == null || qtyLong !in 1L..50L) {
            return null to tr(
                "Quantity must be a whole number between 1 and 50.",
                "পরিমাণ ১ থেকে ৫০-এর মধ্যে একটি পূর্ণসংখ্যা হতে হবে।",
                isBangla
            )
        }
        return ExtraFoodDraftItem(
            foodItemId = "custom_${UUID.randomUUID().toString().take(8)}",
            foodName = trimmedName,
            foodNameBn = trimmedName,
            quantity = qtyLong,
            unitPricePoisha = pricePoisha,
            source = "custom"
        ) to null
    }

    val liveInlineItem = remember(customName, customPriceTaka, customQty) {
        val name = customName.trim()
        val price = BillingCalculator.takaToPoisha(customPriceTaka)
        val qty = customQty.trim().toLongOrNull()
        if (name.length in 1..80 && price != null && price in 100L..10_000_000L && qty != null && qty in 1L..50L) {
            ExtraFoodDraftItem(
                foodItemId = "custom_preview",
                foodName = name,
                foodNameBn = name,
                quantity = qty,
                unitPricePoisha = price,
                source = "custom"
            )
        } else null
    }

    val previewTotalPoisha = stagedDraftItems.sumOf { it.totalPricePoisha } + (liveInlineItem?.totalPricePoisha ?: 0L)
    val previewCount = stagedDraftItems.size + if (liveInlineItem != null) 1 else 0
    val displayedError = validationError ?: submissionError

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        modifier = Modifier.testTag("daily_bill_editor_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (editingBill != null) {
                        tr("Edit Daily Bill", "দৈনিক বিল সম্পাদনা করুন", isBangla)
                    } else {
                        tr("Add Daily Bill", "দৈনিক বিল যোগ করুন", isBangla)
                    }
                )
                Text(
                    text = if (!targetCustomerName.isNullOrBlank()) {
                        targetCustomerName
                    } else {
                        tr(
                            "Pick from recently added items or enter a custom item",
                            "সম্প্রতি যোগ করা খাবার বেছে নিন অথবা কাস্টম আইটেম লিখুন",
                            isBangla
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        IsoDatePickerField(
                            label = tr("Date", "তারিখ", isBangla),
                            value = billDate,
                            onDateSelected = {
                                billDate = it
                                validationError = null
                                onClearError()
                            },
                            enabled = !isSubmitting,
                            isBangla = isBangla,
                            testTagPrefix = "daily_bill_date"
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tr("Meal Period", "খাবারের সময়", isBangla),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf("breakfast", "lunch", "dinner")) { slot ->
                                    FilterChip(
                                        selected = mealType == slot,
                                        onClick = {
                                            if (!isSubmitting) {
                                                mealType = slot
                                                onMealTypeSelected?.invoke(slot)
                                            }
                                        },
                                        label = { Text(MessLabels.mealType(slot, isBangla)) },
                                        colors = messFilterChipColors(
                                            selectedContainerColor = InfoLight,
                                            selectedContentColor = SecondaryCyan
                                        ),
                                        border = messFilterChipBorder(
                                            enabled = !isSubmitting,
                                            selected = mealType == slot,
                                            selectedBorderColor = SecondaryCyan
                                        ),
                                        modifier = Modifier.testTag("daily_bill_meal_slot_$slot")
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = entryMode == "recent",
                                onClick = {
                                    if (!isSubmitting) {
                                        entryMode = "recent"
                                        validationError = null
                                        onClearError()
                                    }
                                },
                                label = { Text(tr("Recently Added", "সম্প্রতি যোগ করা", isBangla)) },
                                colors = messFilterChipColors(
                                    selectedContainerColor = InfoLight,
                                    selectedContentColor = SecondaryCyan
                                ),
                                border = messFilterChipBorder(
                                    enabled = !isSubmitting,
                                    selected = entryMode == "recent",
                                    selectedBorderColor = SecondaryCyan
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("daily_bill_mode_recent_button")
                            )
                            FilterChip(
                                selected = entryMode == "custom",
                                onClick = {
                                    if (!isSubmitting) {
                                        entryMode = "custom"
                                        validationError = null
                                        onClearError()
                                    }
                                },
                                label = { Text(tr("Custom Item", "কাস্টম আইটেম", isBangla)) },
                                colors = messFilterChipColors(
                                    selectedContainerColor = InfoLight,
                                    selectedContentColor = SecondaryCyan
                                ),
                                border = messFilterChipBorder(
                                    enabled = !isSubmitting,
                                    selected = entryMode == "custom",
                                    selectedBorderColor = SecondaryCyan
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("daily_bill_mode_custom_button")
                            )
                        }
                    }

                    if (entryMode == "custom") {
                        item {
                            MessCard(
                                containerColor = SurfaceSecondary,
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = tr("Custom Food Item", "কাস্টম খাবারের বিবরণ", isBangla),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    OutlinedTextField(
                                        value = customName,
                                        onValueChange = {
                                            customName = it
                                            validationError = null
                                            onClearError()
                                        },
                                        enabled = !isSubmitting,
                                        label = { Text(tr("Food Item Name *", "খাবারের নাম *", isBangla)) },
                                        placeholder = { Text(tr("e.g. Chicken Curry & Rice", "যেমন: ভাত ও মুরগির মাংস", isBangla)) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("daily_bill_custom_name_input")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = customPriceTaka,
                                            onValueChange = {
                                                customPriceTaka = it
                                                validationError = null
                                                onClearError()
                                            },
                                            enabled = !isSubmitting,
                                            label = { Text(tr("Price (৳) *", "মূল্য (৳) *", isBangla)) },
                                            placeholder = { Text("80") },
                                            prefix = { Text("৳ ") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("daily_bill_custom_price_input")
                                        )
                                        OutlinedTextField(
                                            value = customQty,
                                            onValueChange = {
                                                customQty = it
                                                validationError = null
                                                onClearError()
                                            },
                                            enabled = !isSubmitting,
                                            label = { Text(tr("Qty *", "পরিমাণ *", isBangla)) },
                                            placeholder = { Text("1") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier
                                                .width(110.dp)
                                                .testTag("daily_bill_custom_qty_input")
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val (item, err) = parseInlineCustomItemOrNull()
                                            if (err != null) {
                                                validationError = err
                                            } else if (item != null) {
                                                customDraftItems = customDraftItems + item
                                                customName = ""
                                                customPriceTaka = ""
                                                customQty = "1"
                                                validationError = null
                                                submissionToken = UUID.randomUUID().toString()
                                            }
                                        },
                                        enabled = !isSubmitting && (customName.isNotBlank() || customPriceTaka.isNotBlank()),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("daily_bill_custom_add_button")
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tr("Add & Enter Another Item", "তালিকায় যোগ করে আরেকটি লিখুন", isBangla))
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            RecentCustomItemSearchField(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                enabled = !isSubmitting,
                                isBangla = isBangla,
                                testTag = "daily_bill_recent_search_input"
                            )
                        }

                        if (filteredRecentItems.isEmpty()) {
                            item {
                                RecentCustomItemsEmptyState(
                                    hasAnyItems = recentCustomItems.isNotEmpty(),
                                    isBangla = isBangla,
                                    modifier = Modifier.testTag("daily_bill_recent_empty_state")
                                )
                            }
                        } else {
                            items(filteredRecentItems, key = { it.id }) { item ->
                                val qty = selectedQuantities[item.id] ?: 0L
                                val displayItem = priceOverridesPoisha[item.id]?.let { overridePrice ->
                                    item.copy(unitPricePoisha = overridePrice)
                                } ?: item
                                RecentCustomItemRowCard(
                                    item = displayItem,
                                    selectedQty = qty,
                                    isBangla = isBangla,
                                    enabled = !isSubmitting,
                                    onIncrement = {
                                        selectedQuantities = selectedQuantities + (item.id to (qty + 1L).coerceAtMost(50L))
                                        validationError = null
                                        onClearError()
                                        submissionToken = UUID.randomUUID().toString()
                                    },
                                    onDecrement = {
                                        selectedQuantities = if (qty <= 1L) {
                                            selectedQuantities - item.id
                                        } else {
                                            selectedQuantities + (item.id to (qty - 1L))
                                        }
                                        validationError = null
                                        onClearError()
                                        submissionToken = UUID.randomUUID().toString()
                                    },
                                    testTag = "daily_bill_recent_item_${item.id}"
                                )
                            }
                        }
                    }

                    if (stagedDraftItems.isNotEmpty()) {
                        item {
                            SelectedDraftItemsCard(
                                items = stagedDraftItems,
                                isBangla = isBangla,
                                enabled = !isSubmitting,
                                onEditItem = { editingDraftItem = it },
                                onRemoveItem = { draft ->
                                    val rawRecentId = draft.foodItemId?.removePrefix("custom_") ?: ""
                                    if (rawRecentId in selectedQuantities) {
                                        selectedQuantities = selectedQuantities - rawRecentId
                                        priceOverridesPoisha = priceOverridesPoisha - rawRecentId
                                    } else {
                                        customDraftItems = customDraftItems.filter { it.foodItemId != draft.foodItemId }
                                    }
                                    submissionToken = UUID.randomUUID().toString()
                                }
                            )
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            enabled = !isSubmitting,
                            label = { Text(tr("Optional Note", "ঐচ্ছিক নোট", isBangla)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (displayedError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_bill_dialog_error")
                    ) {
                        Text(
                            text = displayedError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Total Amount", "মোট মূল্য", isBangla),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = BillingCalculator.formatBdt(previewTotalPoisha),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    onClearError()
                    if (!BillingCalculator.isValidIsoDate(billDate)) {
                        validationError = tr("Please select a valid date.", "অনুগ্রহ করে সঠিক তারিখ নির্বাচন করুন।", isBangla)
                        return@Button
                    }
                    val (inlineCustom, inlineErr) = parseInlineCustomItemOrNull()
                    if (inlineErr != null) {
                        validationError = inlineErr
                        return@Button
                    }
                    val finalItems = if (inlineCustom != null) {
                        stagedDraftItems + inlineCustom
                    } else {
                        stagedDraftItems
                    }
                    if (finalItems.isEmpty()) {
                        validationError = tr(
                            "Select at least one recently added item or enter a custom item.",
                            "কমপক্ষে একটি সম্প্রতি যোগ করা খাবার বেছে নিন অথবা কাস্টম আইটেম লিখুন।",
                            isBangla
                        )
                        return@Button
                    }
                    if (finalItems.size > 30) {
                        validationError = tr(
                            "Maximum 30 items allowed per daily bill.",
                            "একটি দৈনিক বিলে সর্বোচ্চ ৩০টি আইটেম যোগ করা যাবে।",
                            isBangla
                        )
                        return@Button
                    }
                    validationError = null
                    onMealTypeSelected?.invoke(mealType)
                    onSubmit(billDate, finalItems, note.trim().takeIf { it.isNotBlank() }, submissionToken)
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("submit_daily_bill_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr("Saving...", "সংরক্ষণ হচ্ছে...", isBangla))
                } else if (editingBill != null) {
                    Text(tr("Save Changes", "পরিবর্তন সংরক্ষণ", isBangla))
                } else {
                    Text(
                        if (previewCount > 1) {
                            tr("Save $previewCount Items", "${previewCount}টি আইটেম সংরক্ষণ", isBangla)
                        } else {
                            tr("Save Daily Bill", "বিল সংরক্ষণ করুন", isBangla)
                        }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { if (!isSubmitting) onDismiss() },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("close_daily_bill_dialog_button")
            ) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )

    editingDraftItem?.let { draftTarget ->
        DraftItemSnapshotEditDialog(
            draft = draftTarget,
            minUnitPricePoisha = 100L,
            isBangla = isBangla,
            onDismiss = { editingDraftItem = null },
            onSave = { newPrice, newQty ->
                val rawRecentId = draftTarget.foodItemId?.removePrefix("custom_") ?: ""
                if (rawRecentId in selectedQuantities) {
                    selectedQuantities = selectedQuantities + (rawRecentId to newQty)
                    priceOverridesPoisha = priceOverridesPoisha + (rawRecentId to newPrice)
                } else {
                    customDraftItems = customDraftItems.map { existing ->
                        if (existing.foodItemId == draftTarget.foodItemId) {
                            existing.copy(unitPricePoisha = newPrice, quantity = newQty)
                        } else existing
                    }
                }
                submissionToken = UUID.randomUUID().toString()
                editingDraftItem = null
            }
        )
    }
}

@Composable
fun DeleteDailyBillConfirmDialog(
    bill: DailyBill,
    isBangla: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        modifier = Modifier.testTag("delete_daily_bill_confirm_dialog"),
        title = { Text(tr("Delete Daily Bill?", "দৈনিক বিল মুছবেন?", isBangla)) },
        text = {
            Text(
                text = tr(
                    "Remove the daily bill entry dated ${BillingCalculator.formatDisplayDate(bill.billDate)} (${BillingCalculator.formatBdt(bill.effectiveGrandTotalPoisha())})? Monthly and All Time totals will update automatically.",
                    "${BillingCalculator.formatDisplayDate(bill.billDate)} তারিখের ${BillingCalculator.formatBdt(bill.effectiveGrandTotalPoisha())} টাকার দৈনিক বিলটি মুছে ফেলবেন? মাসিক ও সর্বমোট হিসাব স্বয়ংক্রিয়ভাবে আপডেট হবে।",
                    isBangla
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isSubmitting,
                colors = messDangerButtonColors(),
                modifier = Modifier.testTag("confirm_delete_daily_bill_button")
            ) {
                Text(tr("Delete", "মুছুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting
            ) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )
}
