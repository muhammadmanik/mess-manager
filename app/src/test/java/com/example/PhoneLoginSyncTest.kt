package com.example

import com.example.ui.auth.PhoneLoginResolution
import com.example.ui.auth.PhoneRegistrationCheck
import com.example.ui.auth.resolvePhoneLoginTarget
import com.example.ui.auth.resolvePhoneRegistrationEligibility
import com.example.util.PhoneUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLoginSyncTest {

    @Test
    fun resolvePhoneLoginTarget_missingDoc_fallsBackToInternalEmail() {
        val fallback = "8801712345678@phone.messmanager.app"
        val result = resolvePhoneLoginTarget(
            docExists = false,
            isActive = null,
            storedAuthEmail = null,
            fallbackInternalEmail = fallback
        )
        assertEquals(PhoneLoginResolution.Proceed(fallback), result)
    }

    @Test
    fun resolvePhoneLoginTarget_inactiveTombstone_blocksOldPhoneLogin() {
        val fallback = "8801712345678@phone.messmanager.app"
        val result = resolvePhoneLoginTarget(
            docExists = true,
            isActive = false,
            storedAuthEmail = null,
            fallbackInternalEmail = fallback
        )
        assertTrue(result is PhoneLoginResolution.DeactivatedPhone)
    }

    @Test
    fun resolvePhoneLoginTarget_inactiveTombstone_blocksEvenIfStoredAuthEmailPresent() {
        val result = resolvePhoneLoginTarget(
            docExists = true,
            isActive = false,
            storedAuthEmail = "8801700000001@phone.messmanager.app",
            fallbackInternalEmail = "8801712345678@phone.messmanager.app"
        )
        assertTrue(result is PhoneLoginResolution.DeactivatedPhone)
    }

    @Test
    fun resolvePhoneLoginTarget_activeUpdatedPhone_resolvesOriginalAuthEmail() {
        val originalAuthEmail = "8801700000001@phone.messmanager.app"
        val newFallback = "8801899999999@phone.messmanager.app"
        val result = resolvePhoneLoginTarget(
            docExists = true,
            isActive = true,
            storedAuthEmail = originalAuthEmail,
            fallbackInternalEmail = newFallback
        )
        assertEquals(PhoneLoginResolution.Proceed(originalAuthEmail), result)
    }

    @Test
    fun resolvePhoneLoginTarget_activeDocWithLegacyMissingActiveFlag_proceeds() {
        val originalAuthEmail = "8801700000001@phone.messmanager.app"
        val result = resolvePhoneLoginTarget(
            docExists = true,
            isActive = null,
            storedAuthEmail = originalAuthEmail,
            fallbackInternalEmail = "8801899999999@phone.messmanager.app"
        )
        assertEquals(PhoneLoginResolution.Proceed(originalAuthEmail), result)
    }

    @Test
    fun resolvePhoneLoginTarget_activeDocWithInvalidOrNullAuthEmail_fallsBack() {
        val fallback = "8801899999999@phone.messmanager.app"
        val nullResult = resolvePhoneLoginTarget(
            docExists = true,
            isActive = true,
            storedAuthEmail = null,
            fallbackInternalEmail = fallback
        )
        val nonInternalResult = resolvePhoneLoginTarget(
            docExists = true,
            isActive = true,
            storedAuthEmail = "user@gmail.com",
            fallbackInternalEmail = fallback
        )
        assertEquals(PhoneLoginResolution.Proceed(fallback), nullResult)
        assertEquals(PhoneLoginResolution.Proceed(fallback), nonInternalResult)
    }

    @Test
    fun formatBangladeshPhoneNumber_normalizesConsistently() {
        assertEquals("+8801712345678", PhoneUtils.formatBangladeshPhoneNumber("01712345678"))
        assertEquals("+8801712345678", PhoneUtils.formatBangladeshPhoneNumber("8801712345678"))
        assertEquals("+8801712345678", PhoneUtils.formatBangladeshPhoneNumber("+8801712345678"))
        assertEquals("+8801712345678", PhoneUtils.formatBangladeshPhoneNumber("01712-345678"))
        assertEquals("+8801712345678", PhoneUtils.formatBangladeshPhoneNumber("+880 01712 345678"))
    }

    @Test
    fun resolvePhoneRegistrationEligibility_handlesMissingActiveAndTombstonedDocs() {
        assertEquals(
            PhoneRegistrationCheck.ALLOWED,
            resolvePhoneRegistrationEligibility(docExists = false, isActive = null)
        )
        assertEquals(
            PhoneRegistrationCheck.ALREADY_REGISTERED,
            resolvePhoneRegistrationEligibility(docExists = true, isActive = true)
        )
        assertEquals(
            PhoneRegistrationCheck.ALREADY_REGISTERED,
            resolvePhoneRegistrationEligibility(docExists = true, isActive = null)
        )
        assertEquals(
            PhoneRegistrationCheck.TOMBSTONED_CONFLICT,
            resolvePhoneRegistrationEligibility(docExists = true, isActive = false)
        )
    }
}
