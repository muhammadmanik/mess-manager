package com.example

import com.example.ui.auth.mapPhonePasswordAuthErrorDetails
import com.example.ui.auth.validateRegistrationPassword
import com.example.util.PhoneUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneUtilsTest {

    @Test
    fun `bangladesh local number with leading zero formats to E164`() {
        val result = PhoneUtils.formatToE164("+880", "01712345678")
        assertTrue(result.isSuccess)
        assertEquals("+8801712345678", result.getOrNull())
    }

    @Test
    fun `bangladesh number without leading zero formats to E164`() {
        val result = PhoneUtils.formatToE164("+880", "1712345678")
        assertTrue(result.isSuccess)
        assertEquals("+8801712345678", result.getOrNull())
    }

    @Test
    fun `all variants of same bangladesh number map to identical internal email to prevent duplicates`() {
        val variants = listOf("01712345678", "1712345678", "+880 1712-345678", "8801712345678")
        val emails = variants.map { raw ->
            val e164 = PhoneUtils.formatToE164("+880", raw).getOrThrow()
            PhoneUtils.phoneToInternalEmail(e164)
        }.toSet()

        assertEquals(1, emails.size)
        val internalEmail = emails.first()
        assertEquals("8801712345678@phone.messmanager.app", internalEmail)
        assertTrue(PhoneUtils.isInternalPhoneEmail(internalEmail))
        assertEquals("+8801712345678", PhoneUtils.extractPhoneFromInternalEmail(internalEmail))
        assertFalse(PhoneUtils.isInternalPhoneEmail("mdmanikofficial0@gmail.com"))
        assertNull(PhoneUtils.extractPhoneFromInternalEmail("mdmanikofficial0@gmail.com"))
    }

    @Test
    fun `international number formats to E164`() {
        val india = PhoneUtils.formatToE164("+91", "9876543210")
        assertTrue(india.isSuccess)
        assertEquals("+919876543210", india.getOrNull())

        val uk = PhoneUtils.formatToE164("+44", "07700900123")
        assertTrue(uk.isSuccess)
        assertEquals("+447700900123", uk.getOrNull())
    }

    @Test
    fun `invalid bangladesh or empty numbers fail with clear message`() {
        assertTrue(PhoneUtils.formatToE164("+880", "").isFailure)
        assertTrue(PhoneUtils.formatToE164("+880", "12345").isFailure)
        assertTrue(PhoneUtils.formatToE164("+880", "0171234567").isFailure)
        assertTrue(PhoneUtils.formatToE164("+880", "02712345678").isFailure)
    }

    @Test
    fun `registration password validation enforces length and matching confirmation`() {
        assertNotNull(validateRegistrationPassword("", "", isBangla = false))
        assertNotNull(validateRegistrationPassword("12345", "12345", isBangla = false))
        assertNotNull(validateRegistrationPassword("secret1", "secret2", isBangla = false))
        assertNull(validateRegistrationPassword("secret123", "secret123", isBangla = false))
    }

    @Test
    fun `mapPhonePasswordAuthErrorDetails handles duplicate phone, wrong password, and weak password`() {
        val duplicateMsg = mapPhonePasswordAuthErrorDetails(
            errorCode = "ERROR_EMAIL_ALREADY_IN_USE",
            rawMessage = "Email already in use",
            isBangla = false,
            isUserCollision = true
        )
        assertTrue(duplicateMsg.contains("already registered"))

        val badCredsMsg = mapPhonePasswordAuthErrorDetails(
            errorCode = "ERROR_INVALID_CREDENTIAL",
            rawMessage = "INVALID_LOGIN_CREDENTIALS",
            isBangla = false,
            isInvalidCredentials = true
        )
        assertTrue(badCredsMsg.contains("Incorrect mobile number or password"))

        val weakPassMsg = mapPhonePasswordAuthErrorDetails(
            errorCode = "ERROR_WEAK_PASSWORD",
            rawMessage = "Weak password",
            isBangla = false,
            isWeakPassword = true
        )
        assertTrue(weakPassMsg.contains("at least 6 characters"))

        val opNotAllowedMsg = mapPhonePasswordAuthErrorDetails(
            errorCode = "ERROR_OPERATION_NOT_ALLOWED",
            rawMessage = "Disabled",
            isBangla = false,
            projectId = "gen-lang-client-0771619958"
        )
        assertTrue(opNotAllowedMsg.contains("gen-lang-client-0771619958"))
    }

    @Test
    fun `normalizeToDigits and formatBangladeshPhoneNumber handle local and international strings`() {
        assertEquals("8801712345678", PhoneUtils.normalizeToDigits("+880 1712-345678"))
        assertEquals("+8801712345678", PhoneUtils.formatBangladeshPhoneNumber("01712345678"))
        assertEquals("+8801712345678", PhoneUtils.formatBangladeshPhoneNumber("+8801712345678"))
        assertNull(PhoneUtils.formatBangladeshPhoneNumber("12345"))
    }
}
