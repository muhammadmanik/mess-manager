package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldLight
import com.example.util.BillingCalculator
import com.example.util.tr

data class SelectorMonthPartition(
    val visibleMonths: List<String>,
    val olderMonths: List<String>,
    val effectiveCurrentMonth: String
)

/**
 * Normalizes and partitions billing months for the shared horizontal Month Selector.
 * Guarantees:
 * - Only valid `YYYY-MM` months on or before [currentMonth] (Asia/Dhaka) — NO future months.
 * - Distinct, sorted newest-first (`descending`).
 * - First [maxVisible] months appear directly in the bar; remaining earlier months go to [olderMonths].
 */
fun partitionMonthsForSelector(
    months: List<String>,
    currentMonth: String = BillingCalculator.currentBillingMonth(),
    maxVisible: Int = 12
): SelectorMonthPartition {
    val safeMax = maxVisible.coerceAtLeast(1)
    val safeCurrent = if (BillingCalculator.isValidBillingMonth(currentMonth)) {
        currentMonth
    } else {
        BillingCalculator.currentBillingMonth()
    }
    val validElapsed = months
        .filter { BillingCalculator.isValidBillingMonth(it) && it <= safeCurrent }
        .distinct()
        .sortedDescending()
    return SelectorMonthPartition(
        visibleMonths = validElapsed.take(safeMax),
        olderMonths = validElapsed.drop(safeMax),
        effectiveCurrentMonth = safeCurrent
    )
}

/**
 * Single shared horizontal Month Selector component used across the entire app
 * (except excluded static pages: Packages, Food Menu, Settings, Customer Profile).
 *
 * Ordering is strictly consistent everywhere:
 * `[All Time / Show All]` → `[Elapsed Months with Year (Asia/Dhaka, newest first, no future months)]` → `[Older Months]`
 */
@Composable
fun SharedMonthSelectorBar(
    visibleMonths: List<String>,
    selectedMonth: String,
    isAllTimeSelected: Boolean,
    isBangla: Boolean,
    onSelectMonth: (String) -> Unit,
    modifier: Modifier = Modifier,
    olderMonths: List<String> = emptyList(),
    currentMonth: String = BillingCalculator.currentBillingMonth(),
    includeAllTimeFirst: Boolean = true,
    onSelectAllTime: (() -> Unit)? = null,
    allTimeLabel: String = tr("All Time", "সর্বমোট", isBangla),
    onOpenOlderMonthPicker: (() -> Unit)? = null,
    alwaysShowOlderMonthsButton: Boolean = false,
    olderMonthsLabel: String = tr("Older Months", "পুরানো মাসসমূহ", isBangla),
    allTimeChipTestTag: String = "month_selector_all_time_chip",
    monthChipTagPrefix: String = "month_selector_chip",
    olderMonthButtonTestTag: String = "month_selector_older_button"
) {
    val safeCurrentMonth = if (BillingCalculator.isValidBillingMonth(currentMonth)) {
        currentMonth
    } else {
        BillingCalculator.currentBillingMonth()
    }
    val orderedMonths = remember(visibleMonths, safeCurrentMonth) {
        visibleMonths
            .filter { BillingCalculator.isValidBillingMonth(it) && it <= safeCurrentMonth }
            .distinct()
            .sortedDescending()
    }
    val safeOlderMonths = remember(olderMonths, safeCurrentMonth) {
        olderMonths
            .filter { BillingCalculator.isValidBillingMonth(it) && it <= safeCurrentMonth }
            .distinct()
            .sortedDescending()
    }
    val showAllTimeChip = includeAllTimeFirst && onSelectAllTime != null
    val isOlderHistoricalSelected = !isAllTimeSelected && selectedMonth in safeOlderMonths
    val showOlderButton = onOpenOlderMonthPicker != null && (alwaysShowOlderMonthsButton || safeOlderMonths.isNotEmpty())
    val allTimeOffset = if (showAllTimeChip) 1 else 0
    val listState = rememberLazyListState()

    LaunchedEffect(selectedMonth, orderedMonths, isAllTimeSelected, isOlderHistoricalSelected, showAllTimeChip, showOlderButton) {
        val targetIndex = when {
            isAllTimeSelected -> 0
            isOlderHistoricalSelected && showOlderButton -> allTimeOffset + orderedMonths.size
            else -> {
                val monthIdx = orderedMonths.indexOf(selectedMonth)
                if (monthIdx >= 0) allTimeOffset + monthIdx else 0
            }
        }
        val maxIdx = (allTimeOffset + orderedMonths.size + (if (showOlderButton) 1 else 0) - 1).coerceAtLeast(0)
        listState.animateScrollToItem(targetIndex.coerceIn(0, maxIdx))
    }

    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        if (showAllTimeChip) {
            item(key = "shared_selector_all_time") {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectAllTime() }
                        .testTag(allTimeChipTestTag),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isAllTimeSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isAllTimeSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DateRange,
                                contentDescription = null,
                                tint = if (isAllTimeSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = allTimeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isAllTimeSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isAllTimeSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        items(orderedMonths, key = { it }) { month ->
            val isSelected = !isAllTimeSelected && month == selectedMonth
            val fullLabel = BillingCalculator.formatMonthLabel(month, isBangla)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectMonth(month) }
                    .testTag("${monthChipTagPrefix}_$month"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Text(
                        text = fullLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        if (showOlderButton) {
            item(key = "shared_selector_older_months") {
                val isOlderActive = !isAllTimeSelected && isOlderHistoricalSelected
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenOlderMonthPicker)
                        .testTag(olderMonthButtonTestTag),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isOlderActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isOlderActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = if (isOlderActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (safeOlderMonths.isNotEmpty()) {
                                    "$olderMonthsLabel (${safeOlderMonths.size})"
                                } else {
                                    olderMonthsLabel
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isOlderActive) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isOlderActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SharedOlderMonthSelectorDialog(
    olderMonths: List<String>,
    selectedMonth: String,
    isAllTimeSelected: Boolean,
    accountingStartMonth: String,
    currentReferenceMonth: String,
    isBangla: Boolean,
    onSelectMonth: (String) -> Unit,
    onSelectCurrentMonth: () -> Unit,
    onDismiss: () -> Unit
) {
    val safeOlderMonths = remember(olderMonths, currentReferenceMonth) {
        olderMonths
            .filter { BillingCalculator.isValidBillingMonth(it) && it <= currentReferenceMonth }
            .distinct()
            .sortedDescending()
    }
    val groupedByYear = remember(safeOlderMonths) {
        safeOlderMonths.groupBy { it.substring(0, 4) }
            .entries
            .sortedByDescending { it.key }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("older_month_selector_dialog"),
        title = {
            Column {
                Text(
                    text = tr("Older Months", "পুরানো মাসসমূহ", isBangla),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${BillingCalculator.formatMonthLabel(accountingStartMonth, isBangla)} – ${BillingCalculator.formatMonthLabel(currentReferenceMonth, isBangla)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            if (safeOlderMonths.isEmpty()) {
                MessCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    borderColor = MaterialTheme.colorScheme.outline
                ) {
                    Text(
                        text = tr(
                            "No archived months beyond the 12-month bar yet.",
                            "১২ মাসের তালিকার বাইরে এখনো কোনো পুরানো মাস নেই।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "All elapsed months since ${BillingCalculator.formatMonthLabel(accountingStartMonth, isBangla)} are shown directly in the month bar.",
                            "${BillingCalculator.formatMonthLabel(accountingStartMonth, isBangla)} থেকে সব চলমান মাস সরাসরি মাস বারেই দেখা যাচ্ছে।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .testTag("older_month_dialog_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groupedByYear.forEach { (year, monthsInYear) ->
                        item(key = "header_$year") {
                            Text(
                                text = year,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(monthsInYear, key = { it }) { month ->
                            val isSelected = !isAllTimeSelected && month == selectedMonth
                            val (monthName, yearText) = BillingCalculator.monthNameAndYear(month, isBangla)
                            Surface(
                                onClick = {
                                    onSelectMonth(month)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) EmeraldLight else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("older_month_option_$month")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$monthName $yearText",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isSelected) {
                                        StatusBadge(status = "active", isBangla = isBangla)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (isAllTimeSelected || selectedMonth != currentReferenceMonth) {
                TextButton(
                    onClick = {
                        onSelectCurrentMonth()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("older_month_dialog_current_button")
                ) {
                    Text(tr("Current Month", "চলতি মাস", isBangla))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_older_month_dialog_button")
            ) {
                Text(tr("Close", "বন্ধ করুন", isBangla))
            }
        }
    )
}
