package com.example.ui.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ExtraFoodDraftItem
import com.example.data.model.filterRecentCustomItems
import com.example.ui.components.DraftItemSnapshotEditDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.MessCard
import com.example.ui.components.RecentCustomItemRowCard
import com.example.ui.components.RecentCustomItemSearchField
import com.example.ui.components.RecentCustomItemsEmptyState
import com.example.ui.components.SelectedDraftItemsCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldBg
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SecondaryCyan
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.admin.BillEntryDateHeaderRow
import com.example.ui.admin.buildDescendingDatesForPeriod
import com.example.ui.viewmodel.CustomerDashboardData
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr
import java.util.UUID

@Composable
fun CustomerExtraBillsScreen(
    data: CustomerDashboardData,
    isBangla: Boolean,
    onSelectMonth: (String) -> Unit = {},
    onSelectAllTime: () -> Unit = {},
    onAddBillClick: () -> Unit
) {
    val isAllTime = data.isAllTimeSelected
    val activeMonth = data.activeSelectedMonth
    val periodLabel = if (isAllTime) {
        tr("All Time", "সর্বমোট", isBangla)
    } else {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    var selectedMealFilter by remember { mutableStateOf("all") }

    val periodEntries = remember(data.extraFoodEntries, isAllTime, activeMonth, data.currentReferenceToday) {
        data.extraFoodEntries
            .filter { e ->
                e.status != "deleted" && if (isAllTime) {
                    !BillingCalculator.isValidIsoDate(e.entryDate) || e.entryDate <= data.currentReferenceToday
                } else {
                    e.billingMonth == activeMonth
                }
            }
            .sortedWith(
                compareByDescending<com.example.data.model.ExtraFoodEntry> { it.entryDate }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
            )
    }
    val entries = remember(periodEntries, selectedMealFilter) {
        if (selectedMealFilter == "all") {
            periodEntries
        } else {
            periodEntries.filter { it.mealType.trim().equals(selectedMealFilter, ignoreCase = true) }
        }
    }
    val totalExtraAmountPoisha = remember(entries) {
        entries.filter { it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
            .sumOf { it.totalPricePoisha }
    }
    val groupedDates = remember(entries, periodEntries, isAllTime, activeMonth, data.currentReferenceToday) {
        val byDate = entries.groupBy { it.entryDate }
        val dates = buildDescendingDatesForPeriod(
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            existingDates = periodEntries.map { it.entryDate },
            referenceTodayDate = data.currentReferenceToday
        )
        dates.map { dateIso -> dateIso to (byDate[dateIso].orEmpty()) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_extra_bills_screen"),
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
                        text = tr("Extra Bills", "অতিরিক্ত বিল", isBangla),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$periodLabel • ${tr("Extra food billing history", "অতিরিক্ত খাবারের বিলের ইতিহাস", isBangla)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onAddBillClick,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("extra_bills_add_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Add Bill", "বিল যোগ করুন", isBangla))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            CustomerPeriodSelectorBar(
                availableMonths = data.availableMonths,
                selectedMonth = activeMonth,
                isAllTimeSelected = isAllTime,
                isBangla = isBangla,
                onSelectAllTime = onSelectAllTime,
                onSelectMonth = onSelectMonth,
                currentMonth = data.currentReferenceMonth
            )
        }

        item {
            MessCard(
                containerColor = InfoLight.copy(alpha = 0.45f),
                borderColor = SemanticInfo.copy(alpha = 0.35f)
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
                                contentDescription = null,
                                tint = SemanticInfo,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = tr("Total Extra Bill ($periodLabel)", "মোট অতিরিক্ত বিল ($periodLabel)", isBangla),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = tr(
                                    "${entries.size} item(s) recorded",
                                    "${entries.size}টি এন্ট্রি নথিভুক্ত",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = BillingCalculator.formatBdt(totalExtraAmountPoisha),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = SemanticInfo
                    )
                }
            }
        }

        item {
            MealPeriodFilterChipRow(
                selectedMeal = selectedMealFilter,
                onSelectMeal = { selectedMealFilter = it },
                isBangla = isBangla,
                testTagPrefix = "extra_bills_meal_filter"
            )
        }

        groupedDates.forEach { (dateIso, dayEntries) ->
            val dayTotal = dayEntries
                .filter { it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
                .sumOf { it.totalPricePoisha }
            item(key = "extra_date_hdr_$dateIso") {
                BillEntryDateHeaderRow(
                    dateIso = dateIso,
                    entryCount = dayEntries.size,
                    totalPoisha = dayTotal,
                    isBangla = isBangla
                )
            }
            if (dayEntries.isEmpty()) {
                item(key = "extra_date_empty_$dateIso") {
                    Text(
                        text = tr("No entries", "কোনো এন্ট্রি নেই", isBangla),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
            } else {
                items(dayEntries, key = { it.id }) { entry ->
                    MessCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${entry.foodName} × ${entry.quantity}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${BillingCalculator.formatDisplayDate(entry.entryDate)} • ${MessLabels.mealType(entry.mealType, isBangla)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${BillingCalculator.formatBdt(entry.unitPricePoisha)}/${tr("unit", "টি", isBangla)} • ${MessLabels.extraFoodSource(entry.source, isBangla)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (!entry.note.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = entry.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = BillingCalculator.formatBdt(entry.totalPricePoisha),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusBadge(status = entry.status, isBangla = isBangla)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddExtraBillDialog(
    data: CustomerDashboardData,
    isBangla: Boolean,
    isSubmitting: Boolean,
    submissionError: String? = null,
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSubmitBatch: (String, String, List<ExtraFoodDraftItem>, String?, String) -> Unit
) {
    val recentItems = data.effectiveRecentCustomItems
    var entryDate by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var mealType by remember { mutableStateOf("breakfast") }
    var entryMode by remember { mutableStateOf("recent") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedQuantities by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var priceOverridesPoisha by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var customDraftItems by remember { mutableStateOf<List<ExtraFoodDraftItem>>(emptyList()) }
    var editingDraftItem by remember { mutableStateOf<ExtraFoodDraftItem?>(null) }
    var customName by remember { mutableStateOf("") }
    var customPriceTaka by remember { mutableStateOf("") }
    var customQty by remember { mutableStateOf("1") }
    var note by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var submissionGroupId by remember { mutableStateOf(UUID.randomUUID().toString()) }

    androidx.compose.runtime.LaunchedEffect(submissionError) {
        if (submissionError != null) {
            submissionGroupId = UUID.randomUUID().toString()
        }
    }

    val filteredRecentItems = remember(recentItems, searchQuery) {
        filterRecentCustomItems(recentItems, searchQuery)
    }

    val stagedDraftItems = remember(selectedQuantities, priceOverridesPoisha, recentItems, customDraftItems) {
        val fromRecent = recentItems.mapNotNull { item ->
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
        if (pricePoisha == null || pricePoisha < 1L || pricePoisha > 10_000_000L) {
            return null to tr(
                "Please enter a valid positive price greater than ৳0.",
                "অনুগ্রহ করে ৳০-এর বেশি সঠিক মূল্য লিখুন।",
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
        if (name.length in 1..80 && price != null && price in 1L..10_000_000L && qty != null && qty in 1L..50L) {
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
        modifier = Modifier.testTag("add_extra_bill_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Add Extra Bill", "অতিরিক্ত বিল যোগ করুন", isBangla))
                Text(
                    text = tr(
                        "Pick from your recently added items or enter a custom item",
                        "আপনার সম্প্রতি যোগ করা খাবার বেছে নিন অথবা কাস্টম আইটেম লিখুন",
                        isBangla
                    ),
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
                            value = entryDate,
                            onDateSelected = {
                                entryDate = it
                                validationError = null
                                onClearError()
                            },
                            enabled = !isSubmitting,
                            isBangla = isBangla,
                            testTagPrefix = "extra_food_date"
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = tr("Meal Type", "খাবারের বেলা", isBangla),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("breakfast", "lunch", "dinner")) { meal ->
                                FilterChip(
                                    selected = mealType == meal,
                                    onClick = {
                                        if (!isSubmitting) {
                                            mealType = meal
                                            validationError = null
                                            onClearError()
                                        }
                                    },
                                    label = { Text(MessLabels.mealType(meal, isBangla)) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = InfoLight,
                                        selectedLabelColor = SecondaryCyan
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = !isSubmitting,
                                        selected = mealType == meal,
                                        selectedBorderColor = SecondaryCyan.copy(alpha = 0.65f)
                                    )
                                )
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
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = InfoLight,
                                    selectedLabelColor = SecondaryCyan
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = !isSubmitting,
                                    selected = entryMode == "recent",
                                    selectedBorderColor = SecondaryCyan.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_recent_extra_button")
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
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = InfoLight,
                                    selectedLabelColor = SecondaryCyan
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = !isSubmitting,
                                    selected = entryMode == "custom",
                                    selectedBorderColor = SecondaryCyan.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_custom_extra_button")
                            )
                        }
                    }

                    if (entryMode == "custom") {
                        item {
                            MessCard(
                                containerColor = EmeraldBg.copy(alpha = 0.25f),
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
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
                                        placeholder = { Text(tr("e.g. Special Paratha", "যেমন: স্পেশাল পরোটা", isBangla)) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("custom_extra_name_input")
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
                                            placeholder = { Text("50") },
                                            prefix = { Text("৳ ") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("custom_extra_price_input")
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
                                                .testTag("custom_extra_qty_input")
                                        )
                                    }
                                    androidx.compose.material3.OutlinedButton(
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
                                                submissionGroupId = UUID.randomUUID().toString()
                                            }
                                        },
                                        enabled = !isSubmitting && (customName.isNotBlank() || customPriceTaka.isNotBlank()),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("custom_extra_confirm_button")
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(tr("Stage & Add Another Item", "তালিকায় যোগ করে আরেকটি লিখুন", isBangla))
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
                                testTag = "recent_extra_search_input"
                            )
                        }

                        if (filteredRecentItems.isEmpty()) {
                            item {
                                RecentCustomItemsEmptyState(
                                    hasAnyItems = recentItems.isNotEmpty(),
                                    isBangla = isBangla,
                                    modifier = Modifier.testTag("recent_extra_empty_state")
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
                                        submissionGroupId = UUID.randomUUID().toString()
                                    },
                                    onDecrement = {
                                        selectedQuantities = if (qty <= 1L) {
                                            selectedQuantities - item.id
                                        } else {
                                            selectedQuantities + (item.id to (qty - 1L))
                                        }
                                        validationError = null
                                        onClearError()
                                        submissionGroupId = UUID.randomUUID().toString()
                                    },
                                    testTag = "recent_extra_item_${item.id}"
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
                                    submissionGroupId = UUID.randomUUID().toString()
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
                            .testTag("extra_bill_dialog_error")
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
                        text = tr("Total Price", "মোট মূল্য", isBangla),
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
                    if (!BillingCalculator.isValidIsoDate(entryDate)) {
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
                    validationError = null
                    onSubmitBatch(entryDate, mealType, finalItems, note, submissionGroupId)
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("submit_extra_food_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr("Adding...", "যোগ হচ্ছে...", isBangla))
                } else {
                    Text(
                        if (previewCount > 1) {
                            tr("Add $previewCount Items", "${previewCount}টি আইটেম যোগ করুন", isBangla)
                        } else {
                            tr("Add Item", "আইটেম যোগ করুন", isBangla)
                        }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { if (!isSubmitting) onDismiss() },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("close_add_extra_dialog_button")
            ) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )

    editingDraftItem?.let { draftTarget ->
        DraftItemSnapshotEditDialog(
            draft = draftTarget,
            minUnitPricePoisha = 1L,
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
                submissionGroupId = UUID.randomUUID().toString()
                editingDraftItem = null
            }
        )
    }
}
