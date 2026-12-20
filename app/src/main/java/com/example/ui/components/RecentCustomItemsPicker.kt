package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.ExtraFoodDraftItem
import com.example.data.model.RecentCustomItem
import com.example.ui.theme.EmeraldBg
import com.example.ui.theme.SemanticDanger
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr
import java.util.Locale

@Composable
fun RecentCustomItemSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    enabled: Boolean,
    isBangla: Boolean,
    testTag: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        enabled = enabled,
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty() && enabled) {
                IconButton(
                    onClick = { onQueryChange("") }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = tr("Clear search", "সার্চ মুছুন", isBangla),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        placeholder = {
            Text(
                tr(
                    "Search recently added items (e.g. Egg, 20)...",
                    "সম্প্রতি যোগ করা খাবার খুঁজুন (যেমন: ডিম, ২০)...",
                    isBangla
                )
            )
        },
        singleLine = true,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
fun RecentCustomItemsEmptyState(
    hasAnyItems: Boolean,
    isBangla: Boolean,
    modifier: Modifier = Modifier
) {
    EmptyStateCard(
        title = if (hasAnyItems) {
            tr("No matching items found", "মিলে এমন কোনো খাবার পাওয়া যায়নি", isBangla)
        } else {
            tr("No recently added items yet", "এখনো সম্প্রতি যোগ করা কোনো খাবার নেই", isBangla)
        },
        subtitle = if (hasAnyItems) {
            tr(
                "Try a different name/price or switch to 'Custom Item' to add a new one.",
                "অন্য নাম বা মূল্য লিখে খুঁজুন অথবা নতুন আইটেম যোগ করতে 'কাস্টম আইটেম'-এ যান।",
                isBangla
            )
        } else {
            tr(
                "Switch to 'Custom Item' to add an item. It will automatically appear here next time.",
                "নতুন খাবার যোগ করতে 'কাস্টম আইটেম'-এ যান। এরপর থেকে এটি এখানে স্বয়ংক্রিয়ভাবে দেখাবে।",
                isBangla
            )
        },
        modifier = modifier
    )
}

@Composable
fun RecentCustomItemRowCard(
    item: RecentCustomItem,
    selectedQty: Long,
    isBangla: Boolean,
    enabled: Boolean,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val isSelected = selectedQty > 0L
    val displayName = if (isBangla) item.nameBn.ifBlank { item.name } else item.name
    val subtitleParts = buildList {
        add(BillingCalculator.formatBdt(item.unitPricePoisha))
        item.mealType?.takeIf { it in RecentCustomItem.VALID_MEAL_TYPES }?.let { mt ->
            add(MessLabels.mealType(mt, isBangla))
        }
        if (item.useCount > 1L) {
            add(tr("Used ${item.useCount}×", "${item.useCount} বার ব্যবহৃত", isBangla))
        }
    }

    MessCard(
        onClick = { if (enabled && selectedQty < 50L) onIncrement() },
        containerColor = if (isSelected) EmeraldBg else MaterialTheme.colorScheme.surface,
        borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        modifier = modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                    Text(
                        text = subtitleParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedQty > 0L) {
                    IconButton(
                        onClick = { if (enabled) onDecrement() }
                    ) {
                        Icon(
                            Icons.Outlined.Remove,
                            contentDescription = tr("Decrease $displayName", "$displayName কমান", isBangla)
                        )
                    }
                    Text(
                        text = selectedQty.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                IconButton(
                    onClick = { if (enabled && selectedQty < 50L) onIncrement() }
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = tr("Add $displayName", "$displayName যোগ করুন", isBangla),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun SelectedDraftItemsCard(
    items: List<ExtraFoodDraftItem>,
    isBangla: Boolean,
    enabled: Boolean,
    onEditItem: (ExtraFoodDraftItem) -> Unit,
    onRemoveItem: (ExtraFoodDraftItem) -> Unit,
    modifier: Modifier = Modifier
) {
    MessCard(
        containerColor = EmeraldBg.copy(alpha = 0.35f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Text(
            text = tr("Selected Items (${items.size})", "নির্বাচিত খাবার (${items.size}টি)", isBangla),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        items.forEach { draft ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${if (isBangla) draft.foodNameBn else draft.foodName} × ${draft.quantity}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${BillingCalculator.formatBdt(draft.unitPricePoisha)} × ${draft.quantity}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = BillingCalculator.formatBdt(draft.totalPricePoisha),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(
                    onClick = { if (enabled) onEditItem(draft) }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = tr("Edit ${draft.foodName}", "${draft.foodName} সম্পাদনা", isBangla),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { if (enabled) onRemoveItem(draft) }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = tr("Remove ${draft.foodName}", "${draft.foodName} সরান", isBangla),
                        tint = SemanticDanger,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DraftItemSnapshotEditDialog(
    draft: ExtraFoodDraftItem,
    minUnitPricePoisha: Long,
    isBangla: Boolean,
    onDismiss: () -> Unit,
    onSave: (newUnitPricePoisha: Long, newQuantity: Long) -> Unit
) {
    var priceTaka by remember(draft) {
        mutableStateOf(
            if (draft.unitPricePoisha % 100L == 0L) {
                (draft.unitPricePoisha / 100L).toString()
            } else {
                String.format(Locale.US, "%.2f", draft.unitPricePoisha / 100.0)
            }
        )
    }
    var qtyText by remember(draft) { mutableStateOf(draft.quantity.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedPrice = BillingCalculator.takaToPoisha(priceTaka)
    val parsedQty = qtyText.trim().toLongOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("draft_item_edit_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Edit Item for This Bill", "এই বিলের জন্য আইটেম সম্পাদনা", isBangla))
                Text(
                    text = if (isBangla) draft.foodNameBn else draft.foodName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(
                        "Updating the price only changes this bill entry. Previously saved bills stay untouched.",
                        "মূল্য পরিবর্তন করলে শুধু এই বিলটি পরিবর্তিত হবে। আগের সংরক্ষিত বিল অপরিবর্তিত থাকবে।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = priceTaka,
                        onValueChange = {
                            priceTaka = it
                            error = null
                        },
                        label = { Text(tr("Unit Price (৳)", "একক মূল্য (৳)", isBangla)) },
                        prefix = { Text("৳ ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("draft_item_edit_price_input")
                    )
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = {
                            qtyText = it.filter { ch -> ch.isDigit() }.take(2)
                            error = null
                        },
                        label = { Text(tr("Qty", "পরিমাণ", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("draft_item_edit_qty_input")
                    )
                }
                if (parsedPrice != null && parsedQty != null && parsedQty in 1L..50L && parsedPrice >= minUnitPricePoisha) {
                    Text(
                        text = "${tr("Subtotal", "মোট", isBangla)}: ${BillingCalculator.formatBdt(parsedPrice * parsedQty)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = parsedPrice
                    val q = parsedQty
                    if (p == null || p < minUnitPricePoisha || p > 10_000_000L) {
                        error = if (minUnitPricePoisha >= 100L) {
                            tr("Enter a unit price of at least ৳1.", "কমপক্ষে ৳১ একক মূল্য লিখুন।", isBangla)
                        } else {
                            tr("Enter a valid positive price.", "৳০-এর বেশি সঠিক মূল্য লিখুন।", isBangla)
                        }
                        return@Button
                    }
                    if (q == null || q !in 1L..50L) {
                        error = tr("Quantity must be between 1 and 50.", "পরিমাণ ১ থেকে ৫০-এর মধ্যে হতে হবে।", isBangla)
                        return@Button
                    }
                    onSave(p, q)
                },
                modifier = Modifier.testTag("draft_item_edit_save_button")
            ) {
                Text(tr("Apply", "প্রয়োগ করুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )
}
