package com.example.util

data class CountryCodeOption(
    val name: String,
    val flag: String,
    val dialCode: String,
    val example: String
)

object PhoneUtils {

    const val INTERNAL_PHONE_EMAIL_DOMAIN = "phone.messmanager.app"

    val defaultCountry = CountryCodeOption(
        name = "Bangladesh",
        flag = "\uD83C\uDDE7\uD83C\uDDE9",
        dialCode = "+880",
        example = "01712345678"
    )

    val supportedCountries = listOf(
        defaultCountry,
        CountryCodeOption("India", "\uD83C\uDDEE\uD83C\uDDF3", "+91", "9876543210"),
        CountryCodeOption("Pakistan", "\uD83C\uDDF5\uD83C\uDDF0", "+92", "3001234567"),
        CountryCodeOption("Saudi Arabia", "\uD83C\uDDF8\uD83C\uDDE6", "+966", "501234567"),
        CountryCodeOption("UAE", "\uD83C\uDDE6\uD83C\uDDEA", "+971", "501234567"),
        CountryCodeOption("Malaysia", "\uD83C\uDDF2\uD83C\uDDFE", "+60", "123456789"),
        CountryCodeOption("Singapore", "\uD83C\uDDF8\uD83C\uDDEC", "+65", "81234567"),
        CountryCodeOption("Qatar", "\uD83C\uDDF6\uD83C\uDDE6", "+974", "33123456"),
        CountryCodeOption("Kuwait", "\uD83C\uDDF0\uD83C\uDDFC", "+965", "51234567"),
        CountryCodeOption("Oman", "\uD83C\uDDF4\uD83C\uDDF2", "+968", "91234567"),
        CountryCodeOption("United Kingdom", "\uD83C\uDDEC\uD83C\uDDE7", "+44", "7700900123"),
        CountryCodeOption("USA / Canada", "\uD83C\uDDFA\uD83C\uDDF8", "+1", "4155550199"),
        CountryCodeOption("Australia", "\uD83C\uDDE6\uD83C\uDDFA", "+61", "412345678")
    )

    fun formatToE164(
        dialCode: String,
        rawInput: String,
        isBangla: Boolean = false
    ): Result<String> {
        val trimmed = rawInput.trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "")
        if (trimmed.isEmpty()) {
            return Result.failure(
                IllegalArgumentException(
                    tr("Please enter your mobile number.", "অনুগ্রহ করে আপনার মোবাইল নম্বর দিন।", isBangla)
                )
            )
        }

        if (trimmed.startsWith("+")) {
            val digitsOnly = "+" + trimmed.drop(1).filter { it.isDigit() }
            if (digitsOnly.startsWith("+880")) {
                val bdLocal = digitsOnly.removePrefix("+880").let {
                    if (it.startsWith("0")) it.drop(1) else it
                }
                if (bdLocal.length != 10 || !bdLocal.startsWith("1")) {
                    return Result.failure(
                        IllegalArgumentException(
                            tr(
                                "Enter a valid 11-digit Bangladesh mobile number (e.g. 01712345678).",
                                "সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর দিন (যেমন 01712345678)।",
                                isBangla
                            )
                        )
                    )
                }
                return Result.success("+880$bdLocal")
            }
            return if (Regex("^\\+[1-9][0-9]{7,14}$").matches(digitsOnly)) {
                Result.success(digitsOnly)
            } else {
                Result.failure(
                    IllegalArgumentException(
                        tr(
                            "Enter a valid international phone number (e.g. +8801712345678).",
                            "সঠিক আন্তর্জাতিক মোবাইল নম্বর দিন (যেমন +8801712345678)।",
                            isBangla
                        )
                    )
                )
            }
        }

        val cleanDial = "+" + dialCode.filter { it.isDigit() }
        if (cleanDial.length < 2 || cleanDial.length > 5) {
            return Result.failure(
                IllegalArgumentException(
                    tr("Please select or enter a valid country code.", "সঠিক কান্ট্রি কোড নির্বাচন করুন।", isBangla)
                )
            )
        }

        var localDigits = trimmed.filter { it.isDigit() }
        val dialDigits = cleanDial.drop(1)

        if (localDigits.startsWith(dialDigits) && localDigits.length > dialDigits.length + 6) {
            localDigits = localDigits.removePrefix(dialDigits)
        }

        if (cleanDial == "+880") {
            if (localDigits.startsWith("0")) {
                localDigits = localDigits.drop(1)
            }
            if (localDigits.length != 10 || !localDigits.startsWith("1")) {
                return Result.failure(
                    IllegalArgumentException(
                        tr(
                            "Enter a valid 11-digit Bangladesh mobile number (e.g. 01712345678).",
                            "সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর দিন (যেমন 01712345678)।",
                            isBangla
                        )
                    )
                )
            }
        } else {
            if (localDigits.startsWith("0") && localDigits.length > 7) {
                localDigits = localDigits.drop(1)
            }
            val totalLength = dialDigits.length + localDigits.length
            if (localDigits.length < 6 || totalLength !in 8..15) {
                return Result.failure(
                    IllegalArgumentException(
                        tr(
                            "Enter a valid phone number for $cleanDial.",
                            "$cleanDial এর জন্য সঠিক মোবাইল নম্বর দিন।",
                            isBangla
                        )
                    )
                )
            }
        }

        val e164 = cleanDial + localDigits
        return if (Regex("^\\+[1-9][0-9]{7,14}$").matches(e164)) {
            Result.success(e164)
        } else {
            Result.failure(
                IllegalArgumentException(
                    tr("Invalid phone number format.", "মোবাইল নম্বরের ফরম্যাট সঠিক নয়।", isBangla)
                )
            )
        }
    }

    fun phoneToInternalEmail(e164Phone: String): String {
        val digits = e164Phone.filter { it.isDigit() }
        require(digits.length in 8..15) { "Phone number must be valid E.164 digits before mapping." }
        return "$digits@$INTERNAL_PHONE_EMAIL_DOMAIN"
    }

    fun isInternalPhoneEmail(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase() ?: return false
        return normalized.endsWith("@$INTERNAL_PHONE_EMAIL_DOMAIN")
    }

    fun extractPhoneFromInternalEmail(email: String?): String? {
        if (!isInternalPhoneEmail(email)) return null
        val localPart = email!!.trim().substringBefore("@")
        return if (Regex("^[1-9][0-9]{7,14}$").matches(localPart)) {
            "+$localPart"
        } else {
            null
        }
    }

    fun normalizeToDigits(phone: String): String {
        return phone.filter { it.isDigit() }
    }

    fun formatBangladeshPhoneNumber(raw: String): String? {
        val res = formatToE164("+880", raw, false)
        return res.getOrNull()
    }
}
