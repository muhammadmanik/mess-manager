package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Keep
@IgnoreExtraProperties
data class RecentCustomItem(
    @DocumentId val id: String = "",
    val customerUid: String = "",
    val name: String = "",
    val nameBn: String = "",
    val unitPricePoisha: Long = 0L,
    val lastQuantity: Long = 1L,
    val mealType: String? = null,
    val useCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val lastUsedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap<String, Any> {
        put("customerUid", customerUid)
        put("name", name.trim().take(80))
        put("nameBn", nameBn.trim().ifBlank { name.trim() }.take(80))
        put("unitPricePoisha", unitPricePoisha.coerceIn(1L, 10_000_000L))
        put("lastQuantity", lastQuantity.coerceIn(1L, 50L))
        if (mealType in VALID_MEAL_TYPES) {
            put("mealType", mealType!!)
        }
        put("useCount", useCount.coerceIn(1L, 1_000_000L))
        put("createdAt", FieldValue.serverTimestamp())
        put("lastUsedAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(nextQuantity: Long, nextMealType: String? = mealType): Map<String, Any> = buildMap<String, Any> {
        put("name", name.trim().take(80))
        put("nameBn", nameBn.trim().ifBlank { name.trim() }.take(80))
        put("unitPricePoisha", unitPricePoisha.coerceIn(1L, 10_000_000L))
        put("lastQuantity", nextQuantity.coerceIn(1L, 50L))
        if (nextMealType in VALID_MEAL_TYPES) {
            put("mealType", nextMealType!!)
        }
        put("useCount", FieldValue.increment(1L))
        put("lastUsedAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    companion object {
        val VALID_MEAL_TYPES = setOf("breakfast", "lunch", "dinner")
    }
}

fun normalizeRecentItemName(raw: String): String =
    raw.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

fun recentCustomItemDedupKey(name: String, unitPricePoisha: Long): String =
    "${normalizeRecentItemName(name)}|$unitPricePoisha"

/**
 * Generates a deterministic Firestore-safe document ID (`rc_<24 hex chars>`)
 * from normalized item name + unit price snapshot so re-adding the same item
 * at the same price updates/deduplicates the existing document instead of flooding.
 * Handles English, Bangla, and mixed Unicode names safely.
 */
fun buildRecentCustomItemId(name: String, unitPricePoisha: Long): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(recentCustomItemDedupKey(name, unitPricePoisha).toByteArray(Charsets.UTF_8))
    val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
    return "rc_$hex"
}

fun isCustomRecentSourceItem(draft: ExtraFoodDraftItem): Boolean {
    val src = draft.source.trim().lowercase(Locale.ROOT)
    val id = draft.foodItemId?.trim().orEmpty()
    return src == "custom" ||
        src == "admin_manual" ||
        id.isBlank() ||
        id.startsWith("custom", ignoreCase = true) ||
        id == "manual_admin_entry"
}

private fun isoDateToEpochSeconds(isoDate: String): Long {
    return runCatching {
        LocalDate.parse(isoDate).atStartOfDay(ZoneId.of("Asia/Dhaka")).toEpochSecond()
    }.getOrDefault(0L)
}

private data class RankedRecentItem(
    val item: RecentCustomItem,
    val sortSeconds: Long,
    val fromSubcollection: Boolean
)

/**
 * Builds the strictly customer-isolated `Recently Added` list for [targetCustomerUid].
 * Combines:
 * 1) Persisted docs from `customers/{targetCustomerUid}/recentCustomItems`
 * 2) Backward-compatible fallback from that SAME customer's existing non-deleted
 *    custom `ExtraFoodEntry` and `DailyBillLineItem` records.
 *
 * Items from any other customer UID or global admin catalog are strictly excluded.
 * Deduplicates by `(normalizedName, unitPricePoisha)`, keeping the most recently used snapshot,
 * and sorts most-recently-used first.
 */
fun mergeRecentCustomItems(
    storedItems: List<RecentCustomItem>,
    extraFoodEntries: List<ExtraFoodEntry> = emptyList(),
    dailyBills: List<DailyBill> = emptyList(),
    targetCustomerUid: String,
    targetCustomerId: String = targetCustomerUid
): List<RecentCustomItem> {
    val validKeys = setOf(targetCustomerUid, targetCustomerId).filter { it.isNotBlank() }.toSet()
    if (validKeys.isEmpty()) return emptyList()

    val ranked = mutableMapOf<String, RankedRecentItem>()

    fun consider(candidate: RecentCustomItem, sortSeconds: Long, fromSubcollection: Boolean) {
        val cleanName = candidate.name.trim()
        if (cleanName.isEmpty() || candidate.unitPricePoisha <= 0L) return
        val key = recentCustomItemDedupKey(cleanName, candidate.unitPricePoisha)
        val existing = ranked[key]
        if (existing == null ||
            sortSeconds > existing.sortSeconds ||
            (sortSeconds == existing.sortSeconds && fromSubcollection && !existing.fromSubcollection)
        ) {
            val merged = candidate.copy(
                id = candidate.id.ifBlank { buildRecentCustomItemId(cleanName, candidate.unitPricePoisha) },
                customerUid = targetCustomerUid,
                name = cleanName,
                nameBn = candidate.nameBn.trim().ifBlank { cleanName },
                useCount = maxOf(candidate.useCount, existing?.item?.useCount ?: 1L)
            )
            ranked[key] = RankedRecentItem(merged, sortSeconds, fromSubcollection)
        }
    }

    // 1. Authoritative customer subcollection docs
    storedItems.forEach { item ->
        if (item.customerUid in validKeys) {
            val ts = item.lastUsedAt?.seconds ?: item.updatedAt?.seconds ?: item.createdAt?.seconds ?: 0L
            consider(item, ts, fromSubcollection = true)
        }
    }

    // 2. Fallback from THIS customer's historical custom ExtraFoodEntry records
    extraFoodEntries.forEach { entry ->
        val belongsToCustomer = entry.userId in validKeys || entry.customerId in validKeys
        if (!belongsToCustomer || entry.status == "deleted") return@forEach
        val isCustom = entry.source.equals("custom", ignoreCase = true) ||
            entry.source.equals("admin_manual", ignoreCase = true) ||
            entry.foodItemId.isBlank() ||
            entry.foodItemId.startsWith("custom", ignoreCase = true) ||
            entry.foodItemId == "manual_admin_entry"
        if (!isCustom || entry.unitPricePoisha <= 0L) return@forEach

        val ts = entry.updatedAt?.seconds ?: entry.createdAt?.seconds ?: isoDateToEpochSeconds(entry.entryDate)
        consider(
            RecentCustomItem(
                id = buildRecentCustomItemId(entry.foodName, entry.unitPricePoisha),
                customerUid = targetCustomerUid,
                name = entry.foodName,
                nameBn = entry.foodName,
                unitPricePoisha = entry.unitPricePoisha,
                lastQuantity = entry.quantity.coerceIn(1L, 50L),
                mealType = entry.mealType.takeIf { it in RecentCustomItem.VALID_MEAL_TYPES },
                useCount = 1L,
                createdAt = entry.createdAt,
                lastUsedAt = entry.updatedAt ?: entry.createdAt,
                updatedAt = entry.updatedAt
            ),
            sortSeconds = ts,
            fromSubcollection = false
        )
    }

    // 3. Fallback from THIS customer's historical custom DailyBill line items
    dailyBills.forEach { bill ->
        val belongsToCustomer = bill.userId in validKeys || bill.effectiveCustomerId() in validKeys
        if (!belongsToCustomer || bill.status == "deleted") return@forEach
        val ts = bill.updatedAt?.seconds ?: bill.createdAt?.seconds ?: isoDateToEpochSeconds(bill.billDate)
        bill.items.forEach { line ->
            val isCustom = line.source.equals("custom", ignoreCase = true) ||
                line.foodItemId.isNullOrBlank() ||
                line.foodItemId.startsWith("custom", ignoreCase = true)
            if (!isCustom || line.unitPricePoisha <= 0L) return@forEach

            consider(
                RecentCustomItem(
                    id = buildRecentCustomItemId(line.foodName, line.unitPricePoisha),
                    customerUid = targetCustomerUid,
                    name = line.foodName,
                    nameBn = line.foodNameBn.ifBlank { line.foodName },
                    unitPricePoisha = line.unitPricePoisha,
                    lastQuantity = line.quantity.coerceIn(1L, 50L),
                    mealType = null,
                    useCount = 1L,
                    createdAt = bill.createdAt,
                    lastUsedAt = bill.updatedAt ?: bill.createdAt,
                    updatedAt = bill.updatedAt
                ),
                sortSeconds = ts,
                fromSubcollection = false
            )
        }
    }

    return ranked.values
        .sortedWith(
            compareByDescending<RankedRecentItem> { it.sortSeconds }
                .thenBy { normalizeRecentItemName(it.item.name) }
        )
        .map { it.item }
}

/**
 * Filters a customer's `Recently Added` list by name (English/Bangla) or unit price.
 */
fun filterRecentCustomItems(items: List<RecentCustomItem>, query: String): List<RecentCustomItem> {
    val q = query.trim()
    if (q.isEmpty()) return items
    val qLower = q.lowercase(Locale.ROOT)
    val qDigits = q.filter { it.isDigit() || it == '.' }
    return items.filter { item ->
        val priceTakaInt = (item.unitPricePoisha / 100L).toString()
        val priceTakaFull = if (item.unitPricePoisha % 100L == 0L) {
            priceTakaInt
        } else {
            String.format(Locale.US, "%.2f", item.unitPricePoisha / 100.0)
        }
        item.name.lowercase(Locale.ROOT).contains(qLower) ||
            item.nameBn.lowercase(Locale.ROOT).contains(qLower) ||
            (qDigits.isNotEmpty() && (priceTakaInt.contains(qDigits) || priceTakaFull.contains(qDigits)))
    }
}
