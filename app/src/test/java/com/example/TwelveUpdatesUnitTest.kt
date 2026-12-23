package com.example

import com.example.data.model.AdminRecord
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.MessSettings
import com.example.data.model.NameChangeRequest
import com.example.data.model.UserAccount
import com.example.data.repository.MessRepository
import com.example.ui.admin.CustomerSortMode
import com.example.ui.admin.sortAndFilterCustomersByMode
import com.example.ui.viewmodel.AdminDashboardData
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TwelveUpdatesUnitTest {

    @Test
    fun dailyBill_normalizedMealType_and_toCreateMap() {
        val defaultBill = DailyBill(mealType = "")
        assertEquals("breakfast", defaultBill.normalizedMealType())

        val lunchBill = DailyBill(
            id = "b1",
            userId = "u1",
            customerId = "c1",
            customerName = "Test",
            billingMonth = "2026-12",
            billDate = "2026-12-22",
            mealType = "LUNCH"
        )
        assertEquals("lunch", lunchBill.normalizedMealType())
        assertEquals("lunch", lunchBill.toCreateMap()["mealType"])

        val invalidBill = DailyBill(mealType = "brunch")
        assertEquals("breakfast", invalidBill.normalizedMealType())
    }

    @Test
    fun nameChangeRequest_toCreateMap_preservesExpectedFields() {
        val req = NameChangeRequest(
            id = "ncr_1",
            customerId = "c1",
            userId = "u1",
            currentName = "Old Name",
            requestedName = "New Name",
            reason = "Typo fix",
            status = "pending"
        )
        val map = req.toCreateMap()
        assertEquals("c1", map["customerId"])
        assertEquals("u1", map["userId"])
        assertEquals("Old Name", map["currentName"])
        assertEquals("New Name", map["requestedName"])
        assertEquals("Typo fix", map["reason"])
        assertEquals("pending", map["status"])
    }

    @Test
    fun messSettings_effectiveContactHelpers_preferSelectedAdmin() {
        val legacy = MessSettings(
            phone = "01700000001",
            contactOwnerName = "Legacy Owner"
        )
        assertEquals("01700000001", legacy.effectiveContactPhone())
        assertEquals("Legacy Owner", legacy.effectiveContactName())

        val selected = legacy.copy(
            selectedContactAdminUid = "admin_2",
            selectedContactAdminName = "Karim Manager",
            selectedContactAdminRole = "Admin",
            selectedContactAdminPhone = "01811111111"
        )
        assertEquals("01811111111", selected.effectiveContactPhone())
        assertEquals("Karim Manager", selected.effectiveContactName())
        assertEquals("Admin", selected.effectiveContactRole())
        val map = selected.toCreateMap()
        assertEquals("admin_2", map["selectedContactAdminUid"])
        assertEquals("Karim Manager", map["selectedContactAdminName"])
        assertEquals("Admin", map["selectedContactAdminRole"])
        assertEquals("01811111111", map["selectedContactAdminPhone"])
    }

    @Test
    fun selectableContactAdmins_includesRootOwnerAndAuthorizedAdmins() {
        val data = AdminDashboardData(
            isRootOwner = true,
            currentAdminId = "owner_uid",
            userAccount = UserAccount(
                id = "owner_uid",
                userId = "owner_uid",
                email = MessRepository.OWNER_ADMIN_EMAIL,
                fullName = "Main Owner",
                phone = "01711111111",
                role = "admin"
            ),
            users = listOf(
                UserAccount(
                    id = "admin_uid_2",
                    userId = "admin_uid_2",
                    email = "manager@example.com",
                    fullName = "Manager Two",
                    phone = "01822222222",
                    role = "admin"
                )
            ),
            authorizedAdmins = listOf(
                AdminRecord(
                    id = "admin_uid_2",
                    uid = "admin_uid_2",
                    label = "Manager Two",
                    email = "manager@example.com",
                    phone = "01822222222"
                )
            )
        )
        val options = data.selectableContactAdmins()
        assertEquals(2, options.size)
        assertEquals("owner_uid", options[0].uid)
        assertEquals("Owner", options[0].roleLabel)
        assertEquals("admin_uid_2", options[1].uid)
        assertEquals("Admin", options[1].roleLabel)
        assertEquals("01822222222", options[1].phone)
    }

    @Test
    fun sortAndFilterCustomersByMode_sortsAndFiltersCorrectly() {
        val cAlice = CustomerProfile(
            id = "c1",
            fullName = "Alice",
            status = "active",
            joiningDate = "2026-11-10",
            createdAt = Timestamp(1000L, 0),
            updatedAt = Timestamp(5000L, 0)
        )
        val cZara = CustomerProfile(
            id = "c2",
            fullName = "Zara",
            status = "active",
            joiningDate = "2026-12-05",
            createdAt = Timestamp(4000L, 0),
            updatedAt = Timestamp(4200L, 0)
        )
        val cBob = CustomerProfile(
            id = "c3",
            fullName = "Bob",
            status = "pending",
            joiningDate = "2026-12-01",
            createdAt = Timestamp(2000L, 0),
            updatedAt = Timestamp(3000L, 0)
        )
        val list = listOf(cZara, cAlice, cBob)

        assertEquals(
            listOf("c3", "c1", "c2"),
            sortAndFilterCustomersByMode(list, CustomerSortMode.DEFAULT, "2026-12") { false }.map { it.id }
        )
        assertEquals(
            listOf("c1", "c3", "c2"),
            sortAndFilterCustomersByMode(list, CustomerSortMode.NAME_ASC, "2026-12") { false }.map { it.id }
        )
        assertEquals(
            listOf("c2", "c3", "c1"),
            sortAndFilterCustomersByMode(list, CustomerSortMode.NAME_DESC, "2026-12") { false }.map { it.id }
        )
        assertEquals(
            listOf("c1", "c2", "c3"),
            sortAndFilterCustomersByMode(list, CustomerSortMode.RECENTLY_MODIFIED, "2026-12") { false }.map { it.id }
        )
        assertEquals(
            listOf("c2", "c3", "c1"),
            sortAndFilterCustomersByMode(list, CustomerSortMode.RECENTLY_ADDED, "2026-12") { false }.map { it.id }
        )
        val thisMonth = sortAndFilterCustomersByMode(list, CustomerSortMode.THIS_MONTH_ADDED, "2026-12") { false }
        assertTrue(thisMonth.map { it.id } == listOf("c2", "c3"))
    }
}
