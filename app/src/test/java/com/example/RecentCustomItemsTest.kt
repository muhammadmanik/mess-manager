package com.example

import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.ExtraFoodDraftItem
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.RecentCustomItem
import com.example.data.model.buildRecentCustomItemId
import com.example.data.model.filterRecentCustomItems
import com.example.data.model.isCustomRecentSourceItem
import com.example.data.model.mergeRecentCustomItems
import com.example.data.model.normalizeRecentItemName
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentCustomItemsTest {

    @Test
    fun buildRecentCustomItemId_deduplicatesNormalizedNameAndPriceAndSupportsBangla() {
        val id1 = buildRecentCustomItemId("  Beef   Tehari  ", 18000L)
        val id2 = buildRecentCustomItemId("beef tehari", 18000L)
        val idDifferentPrice = buildRecentCustomItemId("beef tehari", 20000L)

        assertEquals(id1, id2)
        assertNotEquals(id1, idDifferentPrice)
        assertTrue(id1.matches(Regex("^rc_[0-9a-f]{24}$")))

        val bnId1 = buildRecentCustomItemId("  গরুর   তেহারি ", 18000L)
        val bnId2 = buildRecentCustomItemId("গরুর তেহারি", 18000L)
        assertEquals(bnId1, bnId2)
        assertTrue(bnId1.matches(Regex("^rc_[0-9a-f]{24}$")))

        assertEquals("beef tehari", normalizeRecentItemName("  Beef   TEHARI "))
    }

    @Test
    fun isCustomRecentSourceItem_distinguishesCustomAndCatalogItems() {
        assertTrue(
            isCustomRecentSourceItem(
                ExtraFoodDraftItem(
                    foodItemId = "custom_123",
                    foodName = "Special Paratha",
                    quantity = 2L,
                    unitPricePoisha = 3000L,
                    source = "custom"
                )
            )
        )
        assertTrue(
            isCustomRecentSourceItem(
                ExtraFoodDraftItem(
                    foodItemId = "manual_admin_entry",
                    foodName = "Roast",
                    quantity = 1L,
                    unitPricePoisha = 15000L,
                    source = "admin_manual"
                )
            )
        )
        assertFalse(
            isCustomRecentSourceItem(
                ExtraFoodDraftItem(
                    foodItemId = "item_egg",
                    foodName = "Egg",
                    quantity = 1L,
                    unitPricePoisha = 2000L,
                    source = "catalog"
                )
            )
        )
    }

    @Test
    fun mergeRecentCustomItems_strictlyIsolatesCustomersAndSortsMostRecentFirst() {
        val t1 = Timestamp(1_700_000_100L, 0)
        val t2 = Timestamp(1_700_000_200L, 0)
        val t3 = Timestamp(1_700_000_300L, 0)

        val stored = listOf(
            RecentCustomItem(
                id = buildRecentCustomItemId("Mutton Curry", 22000L),
                customerUid = "alice_uid",
                name = "Mutton Curry",
                nameBn = "খাসির মাংস",
                unitPricePoisha = 22000L,
                lastQuantity = 1L,
                useCount = 3L,
                createdAt = t1,
                lastUsedAt = t3,
                updatedAt = t3
            ),
            // Same normalized name & price as stored, older fallback must deduplicate
            RecentCustomItem(
                id = buildRecentCustomItemId("Bob Secret Dish", 9900L),
                customerUid = "bob_uid",
                name = "Bob Secret Dish",
                nameBn = "ববের খাবার",
                unitPricePoisha = 9900L,
                lastQuantity = 1L,
                useCount = 1L,
                createdAt = t3,
                lastUsedAt = t3,
                updatedAt = t3
            )
        )

        val extraEntries = listOf(
            // Duplicate of Alice's stored Mutton Curry @ 22000 (older)
            ExtraFoodEntry(
                id = "e1",
                userId = "alice_uid",
                customerId = "alice_uid",
                foodItemId = "custom_old",
                foodName = "  mutton   curry ",
                quantity = 2L,
                unitPricePoisha = 22000L,
                totalPricePoisha = 44000L,
                status = "recorded",
                source = "custom",
                updatedAt = t1
            ),
            // Deleted entry must be ignored
            ExtraFoodEntry(
                id = "e2",
                userId = "alice_uid",
                customerId = "alice_uid",
                foodItemId = "custom_del",
                foodName = "Deleted Snack",
                quantity = 1L,
                unitPricePoisha = 5000L,
                totalPricePoisha = 5000L,
                status = "deleted",
                source = "custom",
                updatedAt = t3
            ),
            // Catalog entry must be ignored
            ExtraFoodEntry(
                id = "e3",
                userId = "alice_uid",
                customerId = "alice_uid",
                foodItemId = "item_egg",
                foodName = "Egg",
                quantity = 1L,
                unitPricePoisha = 2000L,
                totalPricePoisha = 2000L,
                status = "recorded",
                source = "catalog",
                updatedAt = t3
            ),
            // Bob's custom entry must never leak into Alice's list
            ExtraFoodEntry(
                id = "e4",
                userId = "bob_uid",
                customerId = "bob_uid",
                foodItemId = "custom_bob",
                foodName = "Bob Biryani",
                quantity = 1L,
                unitPricePoisha = 25000L,
                totalPricePoisha = 25000L,
                status = "recorded",
                source = "custom",
                updatedAt = t3
            )
        )

        val dailyBills = listOf(
            // Alice's historical custom daily bill line item (same name, DIFFERENT price kept separate)
            DailyBill(
                id = "b1",
                userId = "alice_uid",
                customerId = "alice_uid",
                billDate = "2026-12-10",
                billingMonth = "2026-12",
                status = "active",
                updatedAt = t2,
                items = listOf(
                    DailyBillLineItem(
                        foodItemId = "custom_m2",
                        foodName = "Mutton Curry",
                        foodNameBn = "খাসির মাংস",
                        quantity = 1L,
                        unitPricePoisha = 24000L,
                        subtotalPoisha = 24000L,
                        source = "custom"
                    ),
                    DailyBillLineItem(
                        foodItemId = "item_tea",
                        foodName = "Catalog Tea",
                        foodNameBn = "চা",
                        quantity = 1L,
                        unitPricePoisha = 1500L,
                        subtotalPoisha = 1500L,
                        source = "catalog"
                    )
                )
            ),
            // Deleted daily bill must be ignored
            DailyBill(
                id = "b2",
                userId = "alice_uid",
                customerId = "alice_uid",
                billDate = "2026-12-11",
                billingMonth = "2026-12",
                status = "deleted",
                updatedAt = t3,
                items = listOf(
                    DailyBillLineItem(
                        foodItemId = "custom_del_b",
                        foodName = "Deleted Bill Food",
                        foodNameBn = "মুছে ফেলা খাবার",
                        quantity = 1L,
                        unitPricePoisha = 8000L,
                        subtotalPoisha = 8000L,
                        source = "custom"
                    )
                )
            )
        )

        val result = mergeRecentCustomItems(
            storedItems = stored,
            extraFoodEntries = extraEntries,
            dailyBills = dailyBills,
            targetCustomerUid = "alice_uid",
            targetCustomerId = "alice_uid"
        )

        assertEquals(2, result.size)
        // Most recently used first (t3 before t2)
        assertEquals("Mutton Curry", result[0].name)
        assertEquals(22000L, result[0].unitPricePoisha)
        assertEquals(3L, result[0].useCount)
        assertEquals("Mutton Curry", result[1].name)
        assertEquals(24000L, result[1].unitPricePoisha)
    }

    @Test
    fun filterRecentCustomItems_matchesEnglishBanglaAndPrice() {
        val items = listOf(
            RecentCustomItem(
                id = "rc_1",
                customerUid = "alice",
                name = "Chicken Khichuri",
                nameBn = "মুরগির খিচুড়ি",
                unitPricePoisha = 15000L
            ),
            RecentCustomItem(
                id = "rc_2",
                customerUid = "alice",
                name = "Milk Tea",
                nameBn = "দুধ চা",
                unitPricePoisha = 2500L
            )
        )

        assertEquals(2, filterRecentCustomItems(items, "").size)
        assertEquals(listOf("rc_1"), filterRecentCustomItems(items, "khich").map { it.id })
        assertEquals(listOf("rc_2"), filterRecentCustomItems(items, "দুধ").map { it.id })
        assertEquals(listOf("rc_1"), filterRecentCustomItems(items, "150").map { it.id })
        assertEquals(listOf("rc_2"), filterRecentCustomItems(items, "৳25").map { it.id })
        assertTrue(filterRecentCustomItems(items, "pizza").isEmpty())
    }
}
