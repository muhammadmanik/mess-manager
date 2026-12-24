package com.example

import com.example.data.model.AdminRegistrationPinConfig
import com.example.data.model.AdminRegistrationRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminRegistrationTest {

    @Test
    fun pinFormatValidation_acceptsValidNumericPinsOnly() {
        assertTrue(AdminRegistrationPinConfig.isValidPinFormat("1234"))
        assertTrue(AdminRegistrationPinConfig.isValidPinFormat(" 482910 "))
        assertTrue(AdminRegistrationPinConfig.isValidPinFormat("123456789012"))

        assertFalse(AdminRegistrationPinConfig.isValidPinFormat(""))
        assertFalse(AdminRegistrationPinConfig.isValidPinFormat("123"))
        assertFalse(AdminRegistrationPinConfig.isValidPinFormat("1234567890123"))
        assertFalse(AdminRegistrationPinConfig.isValidPinFormat("12ab"))
    }

    @Test
    fun pinHashingAndMatching_worksWithoutPlaintextStorage() {
        val hash = AdminRegistrationPinConfig.hashPin("567890")
        assertEquals(64, hash.length)
        assertFalse(hash.contains("567890"))

        val config = AdminRegistrationPinConfig(
            pinHash = hash,
            pinLength = 6,
            updatedBy = "owner_uid"
        )
        assertTrue(config.isConfigured())
        assertTrue(AdminRegistrationPinConfig.matchesPin("567890", config.pinHash))
        assertTrue(AdminRegistrationPinConfig.matchesPin(" 567890 ", config.pinHash))
        assertFalse(AdminRegistrationPinConfig.matchesPin("567891", config.pinHash))
        assertFalse(AdminRegistrationPinConfig.matchesPin("", config.pinHash))
        assertFalse(AdminRegistrationPinConfig.matchesPin("567890", "invalid"))
    }

    @Test
    fun adminRegistrationRequest_statusHelpersWork() {
        val pending = AdminRegistrationRequest(userId = "u1", fullName = "Alice", status = "pending")
        val approved = AdminRegistrationRequest(userId = "u2", fullName = "Bob", status = "approved")
        val rejected = AdminRegistrationRequest(userId = "u3", fullName = "Cara", status = "rejected")

        assertTrue(pending.isPending())
        assertFalse(pending.isApproved())
        assertFalse(pending.isRejected())

        assertTrue(approved.isApproved())
        assertTrue(rejected.isRejected())
    }
}
