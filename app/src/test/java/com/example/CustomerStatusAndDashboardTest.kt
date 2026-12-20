package com.example

import com.example.data.model.AbsenceRequest
import com.example.data.model.CustomerProfile
import com.example.data.model.CustomerStatus
import com.example.ui.viewmodel.AdminDashboardData
import com.example.util.MessLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerStatusAndDashboardTest {

    @Test
    fun customerStatus_includesAllFiveStatusesInEditAndFilterLists() {
        assertEquals(
            listOf(
                CustomerStatus.ACTIVE,
                CustomerStatus.PENDING,
                CustomerStatus.INACTIVE,
                CustomerStatus.REJECTED,
                CustomerStatus.CLOSED
            ),
            CustomerStatus.editOptions
        )
        assertEquals(
            listOf("all", "active", "inactive", "rejected", "pending", "closed"),
            CustomerStatus.filterKeys
        )
    }

    @Test
    fun customerStatus_normalizesLegacyAndVariantValuesConsistently() {
        assertEquals("active", CustomerStatus.normalize("Active"))
        assertEquals("active", CustomerStatus.normalize("approved"))
        assertEquals("pending", CustomerStatus.normalize(" pending "))
        assertEquals("inactive", CustomerStatus.normalize("paused"))
        assertEquals("inactive", CustomerStatus.normalize("disabled"))
        assertEquals("rejected", CustomerStatus.normalize("declined"))
        assertEquals("closed", CustomerStatus.normalize("left"))
        assertEquals("closed", CustomerStatus.normalize("archived"))
        assertEquals("pending", CustomerStatus.normalize(null))
        assertEquals("Rejected", MessLabels.status("declined", isBangla = false))
    }

    @Test
    fun adminDashboardData_countsAllFiveStatusesSeparately() {
        val data = AdminDashboardData(
            customers = listOf(
                CustomerProfile(id = "c1", userId = "u1", fullName = "A", status = "active"),
                CustomerProfile(id = "c2", userId = "u2", fullName = "B", status = "pending"),
                CustomerProfile(id = "c3", userId = "u3", fullName = "C", status = "inactive"),
                CustomerProfile(id = "c4", userId = "u4", fullName = "D", status = "rejected"),
                CustomerProfile(id = "c5", userId = "u5", fullName = "E", status = "closed"),
                CustomerProfile(id = "c6", userId = "u6", fullName = "F", status = "declined")
            )
        )

        assertEquals(6, data.customerCountForStatus(CustomerStatus.FILTER_ALL))
        assertEquals(1, data.customerCountForStatus(CustomerStatus.ACTIVE.key))
        assertEquals(1, data.customerCountForStatus(CustomerStatus.PENDING.key))
        assertEquals(1, data.customerCountForStatus(CustomerStatus.INACTIVE.key))
        assertEquals(2, data.customerCountForStatus(CustomerStatus.REJECTED.key))
        assertEquals(1, data.customerCountForStatus(CustomerStatus.CLOSED.key))
        assertEquals(1, data.inactiveCustomersCount)
        assertEquals(2, data.rejectedCustomersCount)
        assertEquals(1, data.closedCustomersCount)
    }

    @Test
    fun adminDashboardData_pendingAbsenceRequestsUpdatesDynamicallyAndResolvesCustomerAvatar() {
        val alice = CustomerProfile(
            id = "alice_doc",
            userId = "alice_uid",
            fullName = "Alice Rahman",
            profileImageUrl = "https://example.com/alice.jpg",
            status = "active"
        )
        val pendingReq = AbsenceRequest(
            id = "abs_1",
            userId = "alice_uid",
            customerId = "alice_doc",
            customerName = "Alice Rahman",
            status = "pending"
        )
        val approvedReq = AbsenceRequest(
            id = "abs_2",
            userId = "alice_uid",
            customerId = "alice_doc",
            customerName = "Alice Rahman",
            status = "approved"
        )

        val emptyData = AdminDashboardData(
            customers = listOf(alice),
            absenceRequests = listOf(approvedReq)
        )
        assertTrue(emptyData.pendingAbsenceRequests.isEmpty())
        assertEquals(0, emptyData.pendingAbsencesCount)

        val activeData = AdminDashboardData(
            customers = listOf(alice),
            absenceRequests = listOf(approvedReq, pendingReq)
        )
        assertEquals(1, activeData.pendingAbsenceRequests.size)
        assertEquals("abs_1", activeData.pendingAbsenceRequests.first().id)
        assertEquals("https://example.com/alice.jpg", activeData.customerById("alice_doc")?.profileImageUrl)
        assertEquals("https://example.com/alice.jpg", activeData.customerById("alice_uid")?.profileImageUrl)
        assertNull(activeData.customerById("unknown"))
    }
}
