package com.example.util

import kotlin.random.Random

/**
 * Generates and validates unique User IDs in the strict range [1000, 9999]
 * (never starting with '0'), and provides unified customer search matching.
 */
object CustomerCodeUtils {
    const val MIN_CODE: Int = 1000
    const val MAX_CODE: Int = 9999
    private val VALID_CODE_REGEX = Regex("^[1-9][0-9]{3}$")

    fun isValidCustomerCode(code: String?): Boolean {
        val cleaned = code?.trim() ?: return false
        return VALID_CODE_REGEX.matches(cleaned)
    }

    /**
     * Generates a random User ID strictly in [1000, 9999], retrying if it collides
     * with any code in [existingCodes].
     */
    fun generateRandomCode(
        existingCodes: Set<String> = emptySet(),
        random: Random = Random.Default
    ): String {
        val normalizedExisting = existingCodes.mapTo(HashSet()) { it.trim() }
        repeat(64) {
            val candidate = random.nextInt(MIN_CODE, MAX_CODE + 1).toString()
            if (candidate !in normalizedExisting) return candidate
        }
        // Deterministic fallback scan if the keyspace is heavily populated
        for (value in MIN_CODE..MAX_CODE) {
            val candidate = value.toString()
            if (candidate !in normalizedExisting) return candidate
        }
        return random.nextInt(MIN_CODE, MAX_CODE + 1).toString()
    }

    /**
     * Returns formatted badge text (e.g. "#4821") for a valid User ID, or null if absent/invalid.
     */
    fun formatBadge(code: String?): String? {
        val cleaned = code?.trim() ?: return null
        return if (isValidCustomerCode(cleaned)) "#$cleaned" else null
    }

    /**
     * Matches customer search queries by Name, Phone Number, optional Email, or User ID.
     * Case-insensitive, trimmed, supports partial or exact match, and ignores an optional leading '#'.
     */
    fun matchesCustomerSearch(
        query: String,
        name: String,
        phone: String = "",
        email: String? = null,
        customerCode: String? = null
    ): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return true
        val normalizedCodeQuery = trimmed.removePrefix("#").trim()

        if (name.contains(trimmed, ignoreCase = true)) return true
        if (phone.isNotBlank() && phone.contains(trimmed, ignoreCase = true)) return true
        if (!email.isNullOrBlank() && email.contains(trimmed, ignoreCase = true)) return true
        if (!customerCode.isNullOrBlank()) {
            val cleanCode = customerCode.trim()
            if (normalizedCodeQuery.isNotEmpty() && cleanCode.contains(normalizedCodeQuery, ignoreCase = true)) {
                return true
            }
            if ("#$cleanCode".contains(trimmed, ignoreCase = true)) return true
        }
        return false
    }
}
