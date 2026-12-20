package com.example.util

import androidx.compose.runtime.compositionLocalOf

val LocalIsBangla = compositionLocalOf { false }

data class AppLabel(val en: String, val bn: String)

fun tr(en: String, bn: String, isBangla: Boolean): String = if (isBangla) bn else en

object MessLabels {
    fun mealType(type: String, isBangla: Boolean): String = when (type) {
        "breakfast" -> tr("Breakfast", "সকালের নাস্তা", isBangla)
        "lunch" -> tr("Lunch", "দুপুরের খাবার", isBangla)
        "dinner" -> tr("Dinner", "রাতের খাবার", isBangla)
        else -> tr("All Meals", "সব বেলা", isBangla)
    }

    fun status(status: String, isBangla: Boolean): String = when (status.trim().lowercase()) {
        "active" -> tr("Active", "সক্রিয়", isBangla)
        "inactive" -> tr("Inactive", "নিষ্ক্রিয়", isBangla)
        "recorded" -> tr("Recorded", "নথিভুক্ত", isBangla)
        "corrected" -> tr("Corrected", "সংশোধিত", isBangla)
        "rejected", "declined" -> tr("Rejected", "প্রত্যাখ্যাত", isBangla)
        "deleted" -> tr("Deleted", "মুছে ফেলা", isBangla)
        "pending" -> tr("Pending", "অপেক্ষমান", isBangla)
        "approved" -> tr("Approved", "অনুমোদিত", isBangla)
        "verified" -> tr("Verified", "যাচাইকৃত", isBangla)
        "paid" -> tr("Paid", "পরিশোধিত", isBangla)
        "partial" -> tr("Partial", "আংশিক", isBangla)
        "unpaid" -> tr("Unpaid", "বকেয়া", isBangla)
        "open" -> tr("Open", "চলমান", isBangla)
        "finalized" -> tr("Finalized", "চূড়ান্ত", isBangla)
        "closed" -> tr("Closed", "বন্ধ", isBangla)
        "held" -> tr("Held", "সংরক্ষিত", isBangla)
        "partially_refunded" -> tr("Partially Refunded", "আংশিক ফেরত", isBangla)
        "refunded" -> tr("Refunded", "ফেরত সম্পন্ন", isBangla)
        else -> status.replaceFirstChar { it.uppercase() }
    }

    fun paymentMethod(method: String, isBangla: Boolean): String = when (method.trim().lowercase()) {
        "cash" -> tr("Cash", "নগদ", isBangla)
        "bkash" -> tr("bKash", "বিকাশ", isBangla)
        "nagad" -> tr("Nagad", "নগদ (Nagad)", isBangla)
        "rocket" -> tr("Rocket", "রকেট", isBangla)
        "bank_transfer" -> tr("Bank Transfer", "ব্যাংক ট্রান্সফার", isBangla)
        else -> tr("Other", "অন্যান্য", isBangla)
    }

    data class PaymentMethodSenderSpec(
        val requiresSender: Boolean,
        val helperLabel: String,
        val placeholder: String,
        val isBankAccount: Boolean,
        val validationErrorBn: String,
        val validationErrorEn: String
    )

    fun paymentSenderSpec(method: String): PaymentMethodSenderSpec = when (method.trim().lowercase()) {
        "bkash" -> PaymentMethodSenderSpec(
            requiresSender = true,
            helperLabel = "যে bKash নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন",
            placeholder = "bKash নম্বর দিন",
            isBankAccount = false,
            validationErrorBn = "অনুগ্রহ করে সঠিক bKash নম্বর দিন (কমপক্ষে ৮ সংখ্যা)।",
            validationErrorEn = "Enter a valid bKash sender number (at least 8 digits)."
        )
        "nagad" -> PaymentMethodSenderSpec(
            requiresSender = true,
            helperLabel = "যে Nagad নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন",
            placeholder = "Nagad নম্বর দিন",
            isBankAccount = false,
            validationErrorBn = "অনুগ্রহ করে সঠিক Nagad নম্বর দিন (কমপক্ষে ৮ সংখ্যা)।",
            validationErrorEn = "Enter a valid Nagad sender number (at least 8 digits)."
        )
        "rocket" -> PaymentMethodSenderSpec(
            requiresSender = true,
            helperLabel = "যে Rocket নম্বর থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন",
            placeholder = "Rocket নম্বর দিন",
            isBankAccount = false,
            validationErrorBn = "অনুগ্রহ করে সঠিক Rocket নম্বর দিন (কমপক্ষে ৮ সংখ্যা)।",
            validationErrorEn = "Enter a valid Rocket sender number (at least 8 digits)."
        )
        "bank_transfer" -> PaymentMethodSenderSpec(
            requiresSender = true,
            helperLabel = "যে অ্যাকাউন্ট বা কার্ড থেকে টাকা পাঠিয়েছেন সেই নম্বর দিন",
            placeholder = "অ্যাকাউন্ট/কার্ড নম্বর দিন",
            isBankAccount = true,
            validationErrorBn = "অনুগ্রহ করে সঠিক অ্যাকাউন্ট বা কার্ড নম্বর দিন।",
            validationErrorEn = "Enter a valid sender account or card number."
        )
        else -> PaymentMethodSenderSpec(
            requiresSender = false,
            helperLabel = "",
            placeholder = "",
            isBankAccount = false,
            validationErrorBn = "",
            validationErrorEn = ""
        )
    }

    fun isValidPaymentSender(method: String, rawSender: String): Boolean {
        val spec = paymentSenderSpec(method)
        if (!spec.requiresSender) return true
        val trimmed = rawSender.trim()
        if (trimmed.isEmpty()) return false
        return if (spec.isBankAccount) {
            val alnumCount = trimmed.count { it.isLetterOrDigit() }
            val digitCount = trimmed.count { it.isDigit() }
            alnumCount >= 4 && digitCount >= 4 && trimmed.length <= 60
        } else {
            val digits = trimmed.filter { it.isDigit() }
            val hasOnlyPhoneChars = trimmed.all { it.isDigit() || it == '+' || it == '-' || it == ' ' }
            hasOnlyPhoneChars && digits.length in 8..15
        }
    }

    fun extraFoodSource(source: String, isBangla: Boolean): String = when (source) {
        "custom" -> tr("Custom Item", "কাস্টম আইটেম", isBangla)
        "admin_manual" -> tr("Admin Manual", "অ্যাডমিন", isBangla)
        else -> tr("Predefined Item", "নির্ধারিত আইটেম", isBangla)
    }

    fun paymentType(type: String, isBangla: Boolean): String = when (type) {
        "security_deposit" -> tr("Security Deposit Received", "জামানত প্রাপ্ত", isBangla)
        "advance" -> tr("Advance Food Payment", "অগ্রিম খাবার পেমেন্ট", isBangla)
        "partial" -> tr("Partial Food Payment", "আংশিক খাবার পেমেন্ট", isBangla)
        "full" -> tr("Full Food Payment", "পূর্ণ খাবার পেমেন্ট", isBangla)
        else -> type.replaceFirstChar { it.uppercase() }
    }

    fun billingType(type: com.example.data.model.BillingType, isBangla: Boolean): String = when (type) {
        com.example.data.model.BillingType.MONTHLY_PACKAGE -> tr("Monthly Package", "মাসিক প্যাকেজ", isBangla)
        com.example.data.model.BillingType.DAILY_ITEMIZED -> tr("Daily Bill System", "দৈনিক বিল সিস্টেম", isBangla)
    }

    fun billingTypeShort(type: com.example.data.model.BillingType, isBangla: Boolean): String = when (type) {
        com.example.data.model.BillingType.MONTHLY_PACKAGE -> tr("Monthly Package", "মাসিক প্যাকেজ", isBangla)
        com.example.data.model.BillingType.DAILY_ITEMIZED -> tr("Daily Bill", "দৈনিক বিল", isBangla)
    }
}
