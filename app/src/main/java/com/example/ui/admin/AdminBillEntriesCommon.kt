package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.ExtraFoodEntry
import com.example.ui.components.MessCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.messDangerOutlinedBorder
import com.example.ui.components.messDangerOutlinedButtonColors
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.WarningLight
import com.example.util.BillingCalculator
import com.example.util.CustomerCodeUtils
import com.example.util.MessLabels
import com.example.util.tr
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class DateGroupedSection<T>(
    val dateIso: String,
    val items: List<T>
)

data class BillCustomerDateSummary(
    val customerKey: String,
    val customer: CustomerProfile?,
    val customerName: String,
    val customerPhone: String,
    val billingType: BillingType,
    val entryCount: Int,
    val customItemCount: Int,
    val totalPoisha: Long,
    val latestTimestampMillis: Long,
    val pendingCount: Int = 0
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

private fun timestampMillisOf(created: com.google.firebase.Timestamp?, updated: com.google.firebase.Timestamp?): Long {
    val c = created?.let { it.seconds * 1000L + (it.nanoseconds / 1_000_000L) } ?: 0L
    val u = updated?.let { it.seconds * 1000L + (it.nanoseconds / 1_000_000L) } ?: 0L
    return maxOf(c, u)
}

/**
 * Generates every ISO date in the active period in descending order (newest first),
 * never dropping zero-entry dates.
 */
fun buildDescendingDatesForPeriod(
    isAllTime: Boolean,
    selectedMonth: String,
    existingDates: Collection<String>,
    referenceTodayDate: String = BillingCalculator.todayDate()
): List<String> {
    val fmt = DateTimeFormatter.ISO_LOCAL_DATE
    val today = runCatching { LocalDate.parse(referenceTodayDate, fmt) }.getOrNull() ?: LocalDate.now()
    val validExisting = existingDates
        .filter { BillingCalculator.isValidIsoDate(it) }
        .mapNotNull { runCatching { LocalDate.parse(it, fmt) }.getOrNull() }

    val datesSet = linkedSetOf<LocalDate>()

    if (isAllTime) {
        val earliestExisting = validExisting.minOrNull()
        val start = earliestExisting ?: today.withDayOfMonth(1)
        val end = maxOf(today, validExisting.maxOrNull() ?: today)
        // Guard against unbounded ranges (> 366 days) by still keeping all existing dates plus recent range
        val effectiveStart = if (start.isBefore(end.minusDays(365))) end.minusDays(365) else start
        var cur = end
        while (!cur.isBefore(effectiveStart)) {
            datesSet.add(cur)
            cur = cur.minusDays(1)
        }
        validExisting.forEach { datesSet.add(it) }
    } else {
        val ym = runCatching { YearMonth.parse(selectedMonth) }.getOrNull()
        if (ym != null) {
            val monthEnd = ym.atEndOfMonth()
            val maxExistingInMonth = validExisting.filter { YearMonth.from(it) == ym }.maxOrNull()
            val end = when {
                ym == YearMonth.from(today) -> maxOf(today, maxExistingInMonth ?: today)
                ym.isAfter(YearMonth.from(today)) -> maxExistingInMonth ?: monthEnd
                else -> monthEnd
            }
            val start = ym.atDay(1)
            var cur = end
            while (!cur.isBefore(start)) {
                datesSet.add(cur)
                cur = cur.minusDays(1)
            }
            validExisting.filter { YearMonth.from(it) == ym }.forEach { datesSet.add(it) }
        } else {
            datesSet.add(today)
            validExisting.forEach { datesSet.add(it) }
        }
    }

    return datesSet
        .sortedDescending()
        .map { it.format(fmt) }
}

/**
 * Formats localized date header summary:
 * - When entries exist: "December 21, 2026 | Entries: 1" (BN: "December 21, 2026 | এন্ট্রি: 1")
 * - When no entries exist: "December 21, 2026 | No entries" (BN: "December 21, 2026 | কোনো এন্ট্রি নেই")
 */
fun formatBillEntriesDateHeader(
    dateIso: String,
    entryCount: Int,
    isBangla: Boolean
): String {
    val dateLabel = BillingCalculator.formatDisplayDate(dateIso)
    return if (entryCount > 0) {
        if (isBangla) "$dateLabel | এন্ট্রি: $entryCount" else "$dateLabel | Entries: $entryCount"
    } else {
        if (isBangla) "$dateLabel | কোনো এন্ট্রি নেই" else "$dateLabel | No entries"
    }
}

private fun buildCustomerLookup(customers: List<CustomerProfile>): Map<String, CustomerProfile> = buildMap {
    customers.forEach { c ->
        if (c.id.isNotBlank()) putIfAbsent(c.id, c)
        if (c.userId.isNotBlank()) putIfAbsent(c.userId, c)
    }
}

fun buildDailyBillDateGroups(
    customers: List<CustomerProfile>,
    dailyBills: List<DailyBill>,
    isAllTime: Boolean,
    selectedMonth: String,
    searchQuery: String = "",
    referenceTodayDate: String = BillingCalculator.todayDate()
): List<DateGroupedSection<DailyBill>> {
    val customerMap = buildCustomerLookup(customers)
    val q = searchQuery.trim()
    val scoped = dailyBills.filter { bill ->
        bill.status != "deleted" && if (isAllTime) {
            !BillingCalculator.isValidIsoDate(bill.billDate) || bill.billDate <= referenceTodayDate
        } else {
            bill.billingMonth == selectedMonth || bill.billDate.take(7) == selectedMonth
        }
    }
    val filtered = if (q.isBlank()) {
        scoped
    } else {
        scoped.filter { bill ->
            val cust = customerMap[bill.effectiveCustomerId()] ?: customerMap[bill.userId]
            CustomerCodeUtils.matchesCustomerSearch(
                query = q,
                name = cust?.fullName ?: bill.customerName,
                phone = cust?.phone.orEmpty(),
                email = cust?.email,
                customerCode = cust?.customerCode
            ) || bill.items.any { item ->
                item.foodName.contains(q, ignoreCase = true) ||
                    item.foodNameBn.contains(q, ignoreCase = true)
            }
        }
    }
    val byDate = filtered.groupBy { it.billDate }
    val allDates = buildDescendingDatesForPeriod(
        isAllTime = isAllTime,
        selectedMonth = selectedMonth,
        existingDates = if (q.isBlank()) scoped.map { it.billDate } else filtered.map { it.billDate },
        referenceTodayDate = referenceTodayDate
    )
    return allDates.map { dateIso ->
        val dayItems = byDate[dateIso].orEmpty().sortedWith(
            compareByDescending<DailyBill> { timestampMillisOf(it.createdAt, it.updatedAt) }
                .thenBy { it.customerName.lowercase() }
        )
        DateGroupedSection(dateIso = dateIso, items = dayItems)
    }
}

fun buildDailyBillCustomerDateGroups(
    customers: List<CustomerProfile>,
    dailyBills: List<DailyBill>,
    isAllTime: Boolean,
    selectedMonth: String,
    searchQuery: String = "",
    referenceTodayDate: String = BillingCalculator.todayDate()
): List<DateGroupedSection<BillCustomerDateSummary>> {
    val customerMap = buildCustomerLookup(customers)
    val dateGroups = buildDailyBillDateGroups(
        customers = customers,
        dailyBills = dailyBills,
        isAllTime = isAllTime,
        selectedMonth = selectedMonth,
        searchQuery = searchQuery,
        referenceTodayDate = referenceTodayDate
    )
    return dateGroups.map { section ->
        val byCust = section.items.groupBy { bill ->
            val cust = customerMap[bill.effectiveCustomerId()] ?: customerMap[bill.userId]
            cust?.id ?: bill.effectiveCustomerId().ifBlank { bill.userId }
        }
        val summaries = byCust.map { (custKey, bills) ->
            val cust = customerMap[custKey]
            val fallbackName = bills.firstOrNull()?.customerName?.takeIf { it.isNotBlank() } ?: custKey
            val latestTs = bills.maxOfOrNull { timestampMillisOf(it.createdAt, it.updatedAt) } ?: 0L
            BillCustomerDateSummary(
                customerKey = custKey,
                customer = cust,
                customerName = cust?.fullName?.ifBlank { fallbackName } ?: fallbackName,
                customerPhone = cust?.phone.orEmpty(),
                billingType = cust?.effectiveBillingType() ?: BillingType.DAILY_ITEMIZED,
                entryCount = bills.size,
                customItemCount = bills.sumOf { b -> b.items.count { isCustomDailyBillLineItem(it) } },
                totalPoisha = bills.sumOf { it.effectiveGrandTotalPoisha() },
                latestTimestampMillis = latestTs
            )
        }.sortedWith(
            compareByDescending<BillCustomerDateSummary> { it.latestTimestampMillis }
                .thenByDescending { it.entryCount }
                .thenBy { it.customerName.lowercase() }
        )
        DateGroupedSection(dateIso = section.dateIso, items = summaries)
    }
}

fun buildExtraBillDateGroups(
    customers: List<CustomerProfile>,
    extraEntries: List<ExtraFoodEntry>,
    isAllTime: Boolean,
    selectedMonth: String,
    searchQuery: String = "",
    referenceTodayDate: String = BillingCalculator.todayDate()
): List<DateGroupedSection<ExtraFoodEntry>> {
    val customerMap = buildCustomerLookup(customers)
    val q = searchQuery.trim()
    val scoped = extraEntries.filter { entry ->
        entry.status != "deleted" && if (isAllTime) {
            !BillingCalculator.isValidIsoDate(entry.entryDate) || entry.entryDate <= referenceTodayDate
        } else {
            entry.billingMonth == selectedMonth || entry.entryDate.take(7) == selectedMonth
        }
    }
    val filtered = if (q.isBlank()) {
        scoped
    } else {
        scoped.filter { entry ->
            val cust = customerMap[entry.customerId] ?: customerMap[entry.userId]
            CustomerCodeUtils.matchesCustomerSearch(
                query = q,
                name = cust?.fullName ?: entry.customerName,
                phone = cust?.phone.orEmpty(),
                email = cust?.email,
                customerCode = cust?.customerCode
            ) || entry.foodName.contains(q, ignoreCase = true)
        }
    }
    val byDate = filtered.groupBy { it.entryDate }
    val allDates = buildDescendingDatesForPeriod(
        isAllTime = isAllTime,
        selectedMonth = selectedMonth,
        existingDates = if (q.isBlank()) scoped.map { it.entryDate } else filtered.map { it.entryDate },
        referenceTodayDate = referenceTodayDate
    )
    return allDates.map { dateIso ->
        val dayItems = byDate[dateIso].orEmpty().sortedWith(
            compareByDescending<ExtraFoodEntry> { timestampMillisOf(it.createdAt, it.updatedAt) }
                .thenBy { it.customerName.lowercase() }
        )
        DateGroupedSection(dateIso = dateIso, items = dayItems)
    }
}

fun buildExtraBillCustomerDateGroups(
    customers: List<CustomerProfile>,
    extraEntries: List<ExtraFoodEntry>,
    isAllTime: Boolean,
    selectedMonth: String,
    searchQuery: String = "",
    referenceTodayDate: String = BillingCalculator.todayDate()
): List<DateGroupedSection<BillCustomerDateSummary>> {
    val customerMap = buildCustomerLookup(customers)
    val dateGroups = buildExtraBillDateGroups(
        customers = customers,
        extraEntries = extraEntries,
        isAllTime = isAllTime,
        selectedMonth = selectedMonth,
        searchQuery = searchQuery,
        referenceTodayDate = referenceTodayDate
    )
    return dateGroups.map { section ->
        val byCust = section.items.groupBy { entry ->
            val cust = customerMap[entry.customerId] ?: customerMap[entry.userId]
            cust?.id ?: entry.customerId.ifBlank { entry.userId }
        }
        val summaries = byCust.map { (custKey, entries) ->
            val cust = customerMap[custKey]
            val fallbackName = entries.firstOrNull()?.customerName?.takeIf { it.isNotBlank() } ?: custKey
            val latestTs = entries.maxOfOrNull { timestampMillisOf(it.createdAt, it.updatedAt) } ?: 0L
            BillCustomerDateSummary(
                customerKey = custKey,
                customer = cust,
                customerName = cust?.fullName?.ifBlank { fallbackName } ?: fallbackName,
                customerPhone = cust?.phone.orEmpty(),
                billingType = cust?.effectiveBillingType() ?: BillingType.MONTHLY_PACKAGE,
                entryCount = entries.size,
                customItemCount = entries.count { isCustomExtraFoodEntry(it) },
                totalPoisha = entries
                    .filter { it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
                    .sumOf { it.totalPricePoisha },
                latestTimestampMillis = latestTs,
                pendingCount = entries.count { it.status.equals("pending", ignoreCase = true) }
            )
        }.sortedWith(
            compareByDescending<BillCustomerDateSummary> { it.latestTimestampMillis }
                .thenByDescending { it.entryCount }
                .thenBy { it.customerName.lowercase() }
        )
        DateGroupedSection(dateIso = section.dateIso, items = summaries)
    }
}

@Composable
fun BillEntryDateHeaderRow(
    dateIso: String,
    entryCount: Int,
    isBangla: Boolean,
    testTagPrefix: String = "bill_entries",
    totalPoisha: Long? = null
) {
    val hasEntries = entryCount > 0
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (hasEntries) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (hasEntries) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_date_header_$dateIso")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatBillEntriesDateHeader(dateIso, entryCount, isBangla),
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = if (hasEntries) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (hasEntries && totalPoisha != null && totalPoisha > 0L) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = BillingCalculator.formatBdt(totalPoisha),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun BillingTypeBadge(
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
fun CustomItemPill(label: String) {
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
fun FoodEntryDailyBillDetailCard(
    bill: DailyBill,
    isBangla: Boolean,
    canModify: Boolean,
    showCustomerName: Boolean = false,
    customerCode: String? = null,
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
                    text = if (showCustomerName) {
                        if (customerCode != null) "${bill.customerName}  $customerCode" else bill.customerName
                    } else {
                        BillingCalculator.formatDisplayDate(bill.billDate)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (showCustomerName) {
                            append(BillingCalculator.formatDisplayDate(bill.billDate))
                            append(" • ")
                        }
                        append(
                            tr(
                                "${bill.effectiveItemCount()} item(s)",
                                "${bill.effectiveItemCount()}টি আইটেম",
                                isBangla
                            )
                        )
                    },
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
fun ExtraFoodEntryDetailCard(
    entry: ExtraFoodEntry,
    isBangla: Boolean,
    isBusy: Boolean,
    showCustomerName: Boolean = false,
    customerCode: String? = null,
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCustom) {
                        CustomItemPill(label = tr("Custom", "কাস্টম", isBangla))
                    }
                }
                if (showCustomerName) {
                    Text(
                        text = if (customerCode != null) "${entry.customerName}  $customerCode" else entry.customerName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
fun BillEntriesSummaryCard(
    title: String,
    totalAmountPoisha: Long,
    totalEntriesCount: Int,
    icon: ImageVector,
    isBangla: Boolean,
    testTag: String,
    subtitleExtra: String? = null
) {
    MessCard(
        containerColor = InfoLight,
        borderColor = SemanticInfo.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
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
                        imageVector = icon,
                        contentDescription = title,
                        tint = SemanticInfo,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tr(
                            "$totalEntriesCount ${if (totalEntriesCount == 1) "entry" else "entries"} recorded",
                            "${totalEntriesCount}টি এন্ট্রি নথিভুক্ত",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!subtitleExtra.isNullOrBlank()) {
                        Text(
                            text = subtitleExtra,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = BillingCalculator.formatBdt(totalAmountPoisha),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = SemanticInfo
            )
        }
    }
}

