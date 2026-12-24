package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomerProfile
import com.example.data.model.ExtraFoodDraftItem
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.RecentCustomItem
import com.example.data.model.filterRecentCustomItems
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.DraftItemSnapshotEditDialog
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.RecentCustomItemRowCard
import com.example.ui.components.RecentCustomItemSearchField
import com.example.ui.components.RecentCustomItemsEmptyState
import com.example.ui.components.SelectedDraftItemsCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.messDangerButtonColors
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SecondaryCyan
import com.example.ui.theme.SemanticDanger
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr
import java.util.UUID

@Composable
fun AdminManualExtraFoodDialog(
    customers: List<CustomerProfile>,
    initialCustomer: CustomerProfile?,
    recentCustomItemsForCustomer: (CustomerProfile) -> List<RecentCustomItem> = { emptyList() },
    onTargetCustomerChanged: (CustomerProfile) -> Unit = {},
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmitBatch: (
        customer: CustomerProfile,
        items: List<ExtraFoodDraftItem>,
        mealType: String,
        entryDate: String,
        note: String?,
        submissionToken: String
    ) -> Unit
) {
    var selectedCustomer by remember { mutableStateOf(initialCustomer ?: customers.firstOrNull { it.status == "active" } ?: customers.firstOrNull()) }
    var entryMode by remember { mutableStateOf("recent") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedQuantities by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var priceOverridesPoisha by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    val draftItems = remember { mutableStateListOf<ExtraFoodDraftItem>() }
    var editingDraftItem by remember { mutableStateOf<ExtraFoodDraftItem?>(null) }
    var foodName by remember { mutableStateOf("") }
    var quantityStr by remember { mutableStateOf("1") }
    var unitPriceStr by remember { mutableStateOf("") }
    var entryDate by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var mealType by remember { mutableStateOf("lunch") }
    var note by remember { mutableStateOf("") }
    val submissionToken = remember { UUID.randomUUID().toString() }

    val targetRecentItems = selectedCustomer?.let { recentCustomItemsForCustomer(it) }.orEmpty()
    val filteredRecentItems = remember(targetRecentItems, searchQuery) {
        filterRecentCustomItems(targetRecentItems, searchQuery)
    }

    val recentStagedItems = remember(selectedQuantities, priceOverridesPoisha, targetRecentItems) {
        targetRecentItems.mapNotNull { item ->
            val qty = selectedQuantities[item.id] ?: 0L
            if (qty > 0L) {
                ExtraFoodDraftItem(
                    foodItemId = "custom_${item.id}",
                    foodName = item.name,
                    foodNameBn = item.nameBn.ifBlank { item.name },
                    quantity = qty,
                    unitPricePoisha = priceOverridesPoisha[item.id] ?: item.unitPricePoisha,
                    source = "custom"
                )
            } else null
        }
    }

    val customQty = quantityStr.toLongOrNull() ?: 0L
    val customUnitPricePoisha = BillingCalculator.takaToPoisha(unitPriceStr) ?: 0L
    val canAddCustom = foodName.trim().length in 1..80 &&
        customQty in 1L..50L &&
        customUnitPricePoisha in 100L..10_000_000L

    val stagedCombined = recentStagedItems + draftItems.toList()
    val effectiveItems = if (stagedCombined.isNotEmpty()) {
        if (canAddCustom) {
            stagedCombined + ExtraFoodDraftItem(
                foodItemId = "custom_${UUID.randomUUID().toString().take(8)}",
                foodName = foodName.trim(),
                foodNameBn = foodName.trim(),
                quantity = customQty,
                unitPricePoisha = customUnitPricePoisha,
                source = "custom"
            )
        } else {
            stagedCombined
        }
    } else if (canAddCustom) {
        listOf(
            ExtraFoodDraftItem(
                foodItemId = "custom_${UUID.randomUUID().toString().take(8)}",
                foodName = foodName.trim(),
                foodNameBn = foodName.trim(),
                quantity = customQty,
                unitPricePoisha = customUnitPricePoisha,
                source = "custom"
            )
        )
    } else {
        emptyList()
    }

    val grandTotalPoisha = effectiveItems.sumOf { it.totalPricePoisha }
    val dateValid = BillingCalculator.isValidIsoDate(entryDate)
    val canSubmit = !isBusy &&
        selectedCustomer != null &&
        effectiveItems.isNotEmpty() &&
        dateValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Add Extra Food Bill", "অতিরিক্ত খাবারের বিল যোগ করুন", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (initialCustomer == null && customers.isNotEmpty()) {
                    Text(
                        text = tr("Select Customer", "সদস্য নির্বাচন করুন", isBangla),
                        style = MaterialTheme.typography.labelLarge
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(customers, key = { it.id }) { cust ->
                            FilterChip(
                                selected = selectedCustomer?.id == cust.id,
                                onClick = {
                                    if (selectedCustomer?.id != cust.id) {
                                        selectedCustomer = cust
                                        selectedQuantities = emptyMap()
                                        priceOverridesPoisha = emptyMap()
                                        searchQuery = ""
                                        onTargetCustomerChanged(cust)
                                    }
                                },
                                leadingIcon = {
                                    CustomerAvatar(name = cust.fullName, imageUrl = cust.profileImageUrl, size = 24.dp)
                                },
                                label = { Text(cust.fullName) },
                                colors = messFilterChipColors(),
                                border = messFilterChipBorder(enabled = true, selected = selectedCustomer?.id == cust.id),
                                modifier = Modifier.testTag("manual_extra_customer_${cust.id}")
                            )
                        }
                    }
                } else if (selectedCustomer != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CustomerAvatar(
                            name = selectedCustomer!!.fullName,
                            imageUrl = selectedCustomer!!.profileImageUrl,
                            size = 36.dp
                        )
                        Text(
                            text = "${tr("Customer", "সদস্য", isBangla)}: ${selectedCustomer!!.fullName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = entryMode == "recent",
                        onClick = { entryMode = "recent" },
                        label = { Text(tr("Recently Added", "সম্প্রতি যোগ করা", isBangla)) },
                        colors = messFilterChipColors(
                            selectedContainerColor = InfoLight,
                            selectedContentColor = SecondaryCyan
                        ),
                        border = messFilterChipBorder(
                            enabled = true,
                            selected = entryMode == "recent",
                            selectedBorderColor = SecondaryCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_extra_mode_recent_button")
                    )
                    FilterChip(
                        selected = entryMode == "custom",
                        onClick = { entryMode = "custom" },
                        label = { Text(tr("Custom Item", "কাস্টম আইটেম", isBangla)) },
                        colors = messFilterChipColors(
                            selectedContainerColor = InfoLight,
                            selectedContentColor = SecondaryCyan
                        ),
                        border = messFilterChipBorder(
                            enabled = true,
                            selected = entryMode == "custom",
                            selectedBorderColor = SecondaryCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_extra_mode_custom_button")
                    )
                }

                if (entryMode == "recent") {
                    RecentCustomItemSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        enabled = !isBusy,
                        isBangla = isBangla,
                        testTag = "manual_extra_recent_search_input"
                    )
                    if (filteredRecentItems.isEmpty()) {
                        RecentCustomItemsEmptyState(
                            hasAnyItems = targetRecentItems.isNotEmpty(),
                            isBangla = isBangla,
                            modifier = Modifier.testTag("manual_extra_recent_empty_state")
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            filteredRecentItems.forEach { item ->
                                val qty = selectedQuantities[item.id] ?: 0L
                                val displayItem = priceOverridesPoisha[item.id]?.let { overridePrice ->
                                    item.copy(unitPricePoisha = overridePrice)
                                } ?: item
                                RecentCustomItemRowCard(
                                    item = displayItem,
                                    selectedQty = qty,
                                    isBangla = isBangla,
                                    enabled = !isBusy,
                                    onIncrement = {
                                        selectedQuantities = selectedQuantities + (item.id to (qty + 1L).coerceAtMost(50L))
                                        if (qty == 0L && item.mealType in listOf("breakfast", "lunch", "dinner")) {
                                            mealType = item.mealType!!
                                        }
                                    },
                                    onDecrement = {
                                        selectedQuantities = if (qty <= 1L) {
                                            selectedQuantities - item.id
                                        } else {
                                            selectedQuantities + (item.id to (qty - 1L))
                                        }
                                    },
                                    testTag = "manual_extra_recent_item_${item.id}"
                                )
                            }
                        }
                    }
                } else {
                    // Custom item builder
                    OutlinedTextField(
                        value = foodName,
                        onValueChange = { foodName = it },
                        label = { Text(tr("Custom Food Item Name", "নিজস্ব খাবারের নাম", isBangla)) },
                        placeholder = { Text(tr("e.g. Extra Chicken / Egg Bhuna", "যেমন: অতিরিক্ত মুরগি / ডিম ভুনা", isBangla)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_extra_food_name_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = unitPriceStr,
                            onValueChange = { input ->
                                val filtered = input.filter { c -> c.isDigit() || c == '.' }
                                if (filtered.count { it == '.' } <= 1) {
                                    unitPriceStr = filtered
                                }
                            },
                            label = { Text(tr("Unit Price (৳)", "একক মূল্য (৳)", isBangla)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("manual_extra_unit_price_input")
                        )
                        OutlinedTextField(
                            value = quantityStr,
                            onValueChange = { quantityStr = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text(tr("Qty", "সংখ্যা", isBangla)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .width(72.dp)
                                .testTag("manual_extra_qty_input")
                        )
                        OutlinedButton(
                            onClick = {
                                if (canAddCustom) {
                                    draftItems.add(
                                        ExtraFoodDraftItem(
                                            foodItemId = "custom_${UUID.randomUUID().toString().take(8)}",
                                            foodName = foodName.trim(),
                                            foodNameBn = foodName.trim(),
                                            quantity = customQty,
                                            unitPricePoisha = customUnitPricePoisha,
                                            source = "custom"
                                        )
                                    )
                                    foodName = ""
                                    quantityStr = "1"
                                    unitPriceStr = ""
                                }
                            },
                            enabled = canAddCustom,
                            modifier = Modifier.testTag("manual_extra_add_to_list_button")
                        ) {
                            Text(tr("Add", "যোগ", isBangla))
                        }
                    }
                }

                // Selected Draft Items Cart
                if (stagedCombined.isNotEmpty()) {
                    SelectedDraftItemsCard(
                        items = stagedCombined,
                        isBangla = isBangla,
                        enabled = !isBusy,
                        onEditItem = { editingDraftItem = it },
                        onRemoveItem = { draft ->
                            val rawRecentId = draft.foodItemId?.removePrefix("custom_") ?: ""
                            if (rawRecentId in selectedQuantities) {
                                selectedQuantities = selectedQuantities - rawRecentId
                                priceOverridesPoisha = priceOverridesPoisha - rawRecentId
                            } else {
                                draftItems.removeAll { it.foodItemId == draft.foodItemId }
                            }
                        }
                    )
                }

                Surface(
                    color = EmeraldLight.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Combined Grand Total (${effectiveItems.size})", "সর্বমোট (${effectiveItems.size} আইটেম)", isBangla),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = BillingCalculator.formatBdt(grandTotalPoisha),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                IsoDatePickerField(
                    label = tr("Entry Date", "তারিখ", isBangla),
                    value = entryDate,
                    onDateSelected = { entryDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "manual_extra_date"
                )

                Text(tr("Meal Type", "খাবারের বেলা", isBangla), style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("breakfast", "lunch", "dinner")) { mt ->
                        FilterChip(
                            selected = mealType == mt,
                            onClick = { mealType = mt },
                            label = { Text(MessLabels.mealType(mt, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = mealType == mt),
                            modifier = Modifier.testTag("manual_extra_meal_$mt")
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 250) note = it },
                    label = { Text(tr("Optional Note", "ঐচ্ছিক নোট", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_extra_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cust = selectedCustomer ?: return@Button
                    onSubmitBatch(
                        cust,
                        effectiveItems,
                        mealType,
                        entryDate,
                        note.trim().takeIf { it.isNotEmpty() },
                        submissionToken
                    )
                },
                enabled = canSubmit,
                modifier = Modifier.testTag("manual_extra_submit_button")
            ) {
                Text(tr("Add ${effectiveItems.size} Item(s)", "${effectiveItems.size}টি যোগ করুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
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
                    val idx = draftItems.indexOfFirst { it.foodItemId == draftTarget.foodItemId }
                    if (idx >= 0) {
                        draftItems[idx] = draftItems[idx].copy(unitPricePoisha = newPrice, quantity = newQty)
                    }
                }
                editingDraftItem = null
            }
        )
    }
}

@Composable
fun AdminEditExtraEntryDialog(
    entry: ExtraFoodEntry,
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (
        foodName: String,
        mealType: String,
        entryDate: String,
        quantity: Long,
        unitPricePoisha: Long,
        newStatus: String,
        note: String?
    ) -> Unit
) {
    var foodName by remember { mutableStateOf(entry.foodName) }
    var mealType by remember { mutableStateOf(entry.mealType) }
    var entryDate by remember { mutableStateOf(entry.entryDate) }
    var qtyStr by remember { mutableStateOf(entry.quantity.toString()) }
    var unitPriceStr by remember {
        mutableStateOf(
            if (entry.unitPricePoisha % 100L == 0L) {
                (entry.unitPricePoisha / 100L).toString()
            } else {
                String.format(java.util.Locale.US, "%.2f", entry.unitPricePoisha / 100.0)
            }
        )
    }
    var note by remember { mutableStateOf(entry.note ?: "") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val qty = (qtyStr.toLongOrNull() ?: 0L)
    val unitPricePoisha = BillingCalculator.takaToPoisha(unitPriceStr) ?: -1L
    val valid = !isBusy &&
        foodName.trim().length in 1..80 &&
        BillingCalculator.isValidIsoDate(entryDate) &&
        qty in 1L..50L &&
        unitPricePoisha >= 0L

    val edited = foodName.trim() != entry.foodName ||
        mealType != entry.mealType ||
        entryDate != entry.entryDate ||
        qty != entry.quantity ||
        unitPricePoisha != entry.unitPricePoisha

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${entry.customerName}: ${entry.foodName}", modifier = Modifier.weight(1f))
                StatusBadge(status = entry.status, isBangla = isBangla)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val createdLabel = BillingCalculator.formatTimestamp(entry.createdAt)
                val sourceLabel = MessLabels.extraFoodSource(entry.source, isBangla)
                Text(
                    text = if (createdLabel != "-") "$sourceLabel • $createdLabel" else sourceLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = foodName,
                    onValueChange = { foodName = it },
                    label = { Text(tr("Food Item Name", "খাবারের নাম", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unitPriceStr,
                        onValueChange = { input ->
                            val filtered = input.filter { c -> c.isDigit() || c == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                unitPriceStr = filtered
                            }
                        },
                        label = { Text(tr("Unit Price (৳)", "একক মূল্য (৳)", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text(tr("Quantity", "পরিমাণ", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (qty in 1L..50L && unitPricePoisha >= 0L) {
                    Text(
                        text = "${tr("Updated Total", "মোট মূল্য", isBangla)}: ${BillingCalculator.formatBdt(qty * unitPricePoisha)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IsoDatePickerField(
                    label = tr("Entry Date", "তারিখ", isBangla),
                    value = entryDate,
                    onDateSelected = { entryDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "edit_extra_date"
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("breakfast", "lunch", "dinner")) { mt ->
                        FilterChip(
                            selected = mealType == mt,
                            onClick = { mealType = mt },
                            label = { Text(MessLabels.mealType(mt, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = mealType == mt)
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 250) note = it },
                    label = { Text(tr("Admin Note", "অ্যাডমিন নোট", isBangla)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.status == "pending") {
                    TextButton(
                        onClick = {
                            onSave(
                                foodName.trim(),
                                mealType,
                                entryDate,
                                qty.coerceIn(1L, 50L),
                                unitPricePoisha.coerceAtLeast(0L),
                                "rejected",
                                note.ifBlank { "Rejected by admin" }
                            )
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.textButtonColors(contentColor = SemanticDanger)
                    ) {
                        Text(tr("Reject", "বাতিল", isBangla))
                    }
                }
                Button(
                    onClick = {
                        val targetStatus = when {
                            entry.status == "pending" && !edited -> "approved"
                            edited -> "corrected"
                            entry.status == "rejected" -> "recorded"
                            else -> entry.status
                        }
                        onSave(
                            foodName.trim(),
                            mealType,
                            entryDate,
                            qty,
                            unitPricePoisha,
                            targetStatus,
                            note.trim().takeIf { it.isNotEmpty() }
                        )
                    },
                    enabled = valid,
                    modifier = Modifier.testTag("edit_extra_save_button")
                ) {
                    Text(
                        when {
                            entry.status == "pending" && !edited -> tr("Approve", "অনুমোদন", isBangla)
                            entry.status == "pending" -> tr("Save & Approve", "সংশোধন ও অনুমোদন", isBangla)
                            else -> tr("Save Changes", "সংরক্ষণ করুন", isBangla)
                        }
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null && entry.status != "deleted") {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        enabled = !isBusy,
                        colors = ButtonDefaults.textButtonColors(contentColor = SemanticDanger),
                        modifier = Modifier.testTag("edit_extra_delete_button")
                    ) {
                        Text(tr("Delete", "মুছুন", isBangla))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(tr("Close", "বন্ধ করুন", isBangla))
                }
            }
        }
    )

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tr("Delete Extra Food Entry?", "অতিরিক্ত খাবার এন্ট্রি মুছবেন?", isBangla)) },
            text = {
                Text(
                    tr(
                        "Remove ${entry.foodName} (${BillingCalculator.formatBdt(entry.totalPricePoisha)}) from ${entry.customerName}'s bill? This immediately recalculates their bill.",
                        "${entry.customerName}-এর বিল থেকে ${entry.foodName} (${BillingCalculator.formatBdt(entry.totalPricePoisha)}) মুছে ফেলবেন? বিল স্বয়ংক্রিয়ভাবে হালনাগাদ হবে।",
                        isBangla
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = messDangerButtonColors(),
                    modifier = Modifier.testTag("confirm_delete_extra_dialog_button")
                ) {
                    Text(tr("Delete", "মুছুন", isBangla))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(tr("Cancel", "বাতিল", isBangla))
                }
            }
        )
    }
}
