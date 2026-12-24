package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface DashboardPeriod {
    data class SelectedMonth(val year: Int, val month: Int) : DashboardPeriod {
        val billingMonth: String
            get() = "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}"

        companion object {
            fun fromBillingMonth(billingMonth: String): SelectedMonth? {
                if (billingMonth.length != 7 || billingMonth[4] != '-') return null
                val y = billingMonth.substring(0, 4).toIntOrNull() ?: return null
                val m = billingMonth.substring(5, 7).toIntOrNull() ?: return null
                if (y < 1 || m !in 1..12) return null
                return SelectedMonth(y, m)
            }
        }
    }

    data object AllTime : DashboardPeriod
}

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val label: String = "",
    val email: String? = null,
    val phone: String? = null,
    val addedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "uid" to uid,
        "label" to label,
        "email" to email,
        "phone" to phone,
        "addedBy" to addedBy,
        "createdAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String? = null,
    val phone: String? = null,
    val profileImageUrl: String? = null,
    val profileImagePublicId: String? = null,
    val role: String = "customer",
    val language: String = "en",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "fullName" to fullName,
        "email" to email,
        "phone" to phone,
        "profileImageUrl" to profileImageUrl,
        "profileImagePublicId" to profileImagePublicId,
        "role" to role,
        "language" to language,
        "status" to status,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

enum class CustomerStatus(val key: String) {
    ACTIVE("active"),
    PENDING("pending"),
    INACTIVE("inactive"),
    REJECTED("rejected"),
    CLOSED("closed");

    fun label(isBangla: Boolean): String = com.example.util.MessLabels.status(key, isBangla)

    companion object {
        const val FILTER_ALL = "all"

        val editOptions: List<CustomerStatus> = listOf(ACTIVE, PENDING, INACTIVE, REJECTED, CLOSED)

        val filterKeys: List<String> = listOf(FILTER_ALL, ACTIVE.key, INACTIVE.key, REJECTED.key, PENDING.key, CLOSED.key)

        fun normalize(raw: String?): String {
            return when (raw?.trim()?.lowercase()) {
                "active", "approved" -> ACTIVE.key
                "pending" -> PENDING.key
                "inactive", "paused", "disabled" -> INACTIVE.key
                "rejected", "declined" -> REJECTED.key
                "closed", "left", "archived" -> CLOSED.key
                else -> PENDING.key
            }
        }

        fun fromKey(raw: String?): CustomerStatus {
            val normalized = normalize(raw)
            return entries.firstOrNull { it.key == normalized } ?: PENDING
        }
    }
}

enum class RejectionReasonCode(val key: String) {
    UNKNOWN("unknown"),
    INCORRECT_DEPOSIT("incorrect_deposit"),
    WRONG_BILLING_SYSTEM("wrong_billing_system");

    fun label(isBangla: Boolean): String = when (this) {
        UNKNOWN -> if (isBangla) "অজানা (অপরিচিত)" else "Unknown"
        INCORRECT_DEPOSIT -> if (isBangla) "ভুল ডিপোজিট" else "Incorrect Deposit"
        WRONG_BILLING_SYSTEM -> if (isBangla) "ভুল বিলিং সিস্টেম" else "Wrong Billing System"
    }

    fun shortDescription(isBangla: Boolean): String = when (this) {
        UNKNOWN -> if (isBangla) "গ্রাহককে চেনা যাচ্ছে না, অ্যাডমিনের সাথে যোগাযোগ করতে বলা হবে।" else "Customer is unrecognized and asked to contact Admin."
        INCORRECT_DEPOSIT -> if (isBangla) "ভুল ডিপোজিট অ্যামাউন্ট দেওয়ার বার্তা দেখানো হবে।" else "Informs customer the deposit amount is incorrect."
        WRONG_BILLING_SYSTEM -> if (isBangla) "ভুল বিলিং সিস্টেম নির্বাচনের বার্তা দেখানো হবে।" else "Informs customer the wrong billing system was chosen."
    }

    fun buildCustomerMessageBn(
        rejectedByName: String?,
        rejectedByPhone: String?
    ): String {
        val safeName = rejectedByName?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) } ?: "অ্যাডমিন"
        val safePhone = rejectedByPhone?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }.orEmpty()
        return when (this) {
            UNKNOWN -> {
                if (safePhone.isNotEmpty()) {
                    "অ্যাডমিন আপনাকে চিনতে পারেনি, অনুগ্রহ করে অ্যাডমিন ($safeName) এর সাথে যোগাযোগ করুন। $safePhone"
                } else {
                    "অ্যাডমিন আপনাকে চিনতে পারেনি, অনুগ্রহ করে অ্যাডমিন ($safeName) এর সাথে যোগাযোগ করুন।"
                }
            }
            INCORRECT_DEPOSIT -> {
                val contact = if (safePhone.isNotEmpty()) "$safeName · $safePhone" else safeName
                "আপনি ভুল ডিপোজিট অ্যামাউন্ট দিয়েছেন, পুনরায় অ্যাপ্রুভাল রিকোয়েস্ট পাঠানোর জন্য অ্যাডমিনের সাথে যোগাযোগ করুন। ($contact)"
            }
            WRONG_BILLING_SYSTEM -> {
                val contact = if (safePhone.isNotEmpty()) "$safeName · $safePhone" else safeName
                "আপনি ভুল বিলিং সিস্টেম নির্বাচন করেছেন, পুনরায় অ্যাপ্রুভাল রিকোয়েস্ট পাঠানোর জন্য অ্যাডমিনের সাথে যোগাযোগ করুন। ($contact)"
            }
        }
    }

    fun buildCustomerMessageEn(
        rejectedByName: String?,
        rejectedByPhone: String?
    ): String {
        val safeName = rejectedByName?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) } ?: "Admin"
        val safePhone = rejectedByPhone?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }.orEmpty()
        val contact = if (safePhone.isNotEmpty()) "$safeName · $safePhone" else safeName
        return when (this) {
            UNKNOWN -> if (safePhone.isNotEmpty()) {
                "Admin could not recognize you. Please contact Admin ($safeName). $safePhone"
            } else {
                "Admin could not recognize you. Please contact Admin ($safeName)."
            }
            INCORRECT_DEPOSIT ->
                "You entered an incorrect deposit amount. Please contact Admin to request re-approval. ($contact)"
            WRONG_BILLING_SYSTEM ->
                "You selected the wrong billing system. Please contact Admin to request re-approval. ($contact)"
        }
    }

    companion object {
        fun fromRaw(raw: String?): RejectionReasonCode? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.key == normalized }
        }
    }
}

sealed class AdminPromotionEligibilityResult {
    data object Eligible : AdminPromotionEligibilityResult()
    data class Ineligible(val reasonEn: String, val reasonBn: String) : AdminPromotionEligibilityResult()
}

object AdminPromotionValidator {
    fun evaluateCustomerEligibility(
        customer: CustomerProfile?,
        isActorRootOwner: Boolean,
        actorUid: String,
        existingAdminUids: Set<String>
    ): AdminPromotionEligibilityResult {
        if (!isActorRootOwner) {
            return AdminPromotionEligibilityResult.Ineligible(
                reasonEn = "Only the Root Owner can promote a customer to Admin.",
                reasonBn = "শুধুমাত্র মূল মালিক কোনো গ্রাহককে অ্যাডমিন হিসেবে পদোন্নতি দিতে পারবেন।"
            )
        }
        if (customer == null) {
            return AdminPromotionEligibilityResult.Ineligible(
                reasonEn = "Only registered customers with an Active account can be promoted to Admin.",
                reasonBn = "শুধুমাত্র সক্রিয় নিবন্ধিত গ্রাহকদের অ্যাডমিন করা যাবে।"
            )
        }
        if (customer.userId.isBlank() || customer.userId.startsWith("managed_") || customer.id != customer.userId) {
            return AdminPromotionEligibilityResult.Ineligible(
                reasonEn = "This customer has no linked sign-in account and cannot be promoted.",
                reasonBn = "এই গ্রাহকের সাইন-ইন অ্যাকাউন্ট সংযুক্ত নেই, তাই অ্যাডমিন করা যাবে না।"
            )
        }
        if (customer.userId == actorUid) {
            return AdminPromotionEligibilityResult.Ineligible(
                reasonEn = "Root Owner already has full administrative privileges.",
                reasonBn = "মূল মালিকের ইতিমধ্যেই সম্পূর্ণ অ্যাডমিন অধিকার রয়েছে।"
            )
        }
        if (customer.userId in existingAdminUids) {
            return AdminPromotionEligibilityResult.Ineligible(
                reasonEn = "This customer already has Admin access.",
                reasonBn = "এই গ্রাহক ইতিমধ্যেই অ্যাডমিন হিসেবে অনুমোদিত।"
            )
        }
        val normStatus = customer.normalizedStatus()
        if (normStatus != CustomerStatus.ACTIVE.key) {
            val statusLabelEn = com.example.util.MessLabels.status(normStatus, isBangla = false)
            val statusLabelBn = com.example.util.MessLabels.status(normStatus, isBangla = true)
            return AdminPromotionEligibilityResult.Ineligible(
                reasonEn = "Only Active customers can be promoted to Admin (current status: $statusLabelEn).",
                reasonBn = "শুধুমাত্র সক্রিয় (Active) গ্রাহকদের অ্যাডমিন করা যাবে (বর্তমান স্ট্যাটাস: $statusLabelBn)।"
            )
        }
        return AdminPromotionEligibilityResult.Eligible
    }
}

enum class BillingType(val key: String) {
    MONTHLY_PACKAGE("monthly_package"),
    DAILY_ITEMIZED("daily_itemized");

    fun label(isBangla: Boolean): String = com.example.util.MessLabels.billingType(this, isBangla)
    fun shortLabel(isBangla: Boolean): String = com.example.util.MessLabels.billingTypeShort(this, isBangla)

    companion object {
        const val FILTER_ALL = "all"
        const val FILTER_NO_PACKAGE = "no_package"

        val filterKeys: List<String> = listOf(FILTER_ALL, MONTHLY_PACKAGE.key, DAILY_ITEMIZED.key, FILTER_NO_PACKAGE)

        fun fromRaw(raw: String?): BillingType? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.key == normalized }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CustomerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val email: String? = null,
    val customerCode: String? = null,
    val profileImageUrl: String? = null,
    val profileImagePublicId: String? = null,
    val profileImageUpdatedAt: Timestamp? = null,
    val packageId: String = "",
    val packageName: String = "",
    val packagePricePoisha: Long = 0L,
    val packageEffectiveDate: String? = null,
    val absenceDeductionPerDayPoisha: Long? = null,
    val mealsPerDay: Long? = null,
    val joiningDate: String = "",
    val mealStartingDate: String = "",
    val leavingDate: String = "",
    val initialAdvanceAmountPoisha: Long = 0L,
    val initialAdvanceCompleted: Boolean? = null,
    val securityDepositPoisha: Long = 0L,
    val securityDepositDate: String = "",
    val securityDepositStatus: String = "held",
    val securityDepositRefundedPoisha: Long = 0L,
    val securityDepositRefundDate: String = "",
    val status: String = "pending",
    val creditBalancePoisha: Long = 0L,
    val billingType: String? = null,
    val billingTypeEffectiveDate: String? = null,
    val depositRequestStatus: String? = null,
    val securityDepositReviewedBy: String? = null,
    val securityDepositReviewedAt: Timestamp? = null,
    val securityDepositRejectionReason: String? = null,
    val rejectionReasonCode: String? = null,
    val rejectedByUid: String? = null,
    val rejectedByName: String? = null,
    val rejectedByPhone: String? = null,
    val rejectedAt: Timestamp? = null,
    val rejectionMessage: String? = null,
    val reactivatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun normalizedStatus(): String = CustomerStatus.normalize(status)

    fun hasExplicitBillingType(): Boolean = BillingType.fromRaw(billingType) != null

    fun displayRejectionMessage(
        isBangla: Boolean = true,
        fallbackAdminName: String = "",
        fallbackAdminPhone: String = ""
    ): String {
        val name = rejectedByName?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: fallbackAdminName.trim()
        val phone = rejectedByPhone?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            ?: fallbackAdminPhone.trim()
        val code = RejectionReasonCode.fromRaw(rejectionReasonCode)
        if (code != null) {
            return if (isBangla) {
                code.buildCustomerMessageBn(name, phone)
            } else {
                code.buildCustomerMessageEn(name, phone)
            }
        }
        rejectionMessage?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val legacyNote = securityDepositRejectionReason?.trim()?.takeIf { it.isNotEmpty() }
        if (legacyNote != null) {
            return if (isBangla) "কারণ: $legacyNote" else "Reason: $legacyNote"
        }
        return if (isBangla) {
            val contact = listOf(name.ifBlank { "অ্যাডমিন" }, phone).filter { it.isNotBlank() }.joinToString(" · ")
            "মেস মালিক আপনার নিবন্ধনটি প্রত্যাখ্যান করেছেন। প্রয়োজনে অ্যাডমিনের সাথে যোগাযোগ করুন। ($contact)"
        } else {
            val contact = listOf(name.ifBlank { "Admin" }, phone).filter { it.isNotBlank() }.joinToString(" · ")
            "Your registration was declined by the Mess Owner. Please contact Admin ($contact)."
        }
    }

    /**
     * Returns true when this customer currently has a PENDING Security Deposit approval request.
     * Single source of truth across:
     * - `customers/{id}` (`depositRequestStatus`, `initialAdvanceCompleted`, `securityDepositPoisha`)
     * - `security_deposits/{id}` (`approvalStatus`, `originalAmountPoisha`)
     * - `payments/dep_*` (`paymentType == "security_deposit"`, `status == "pending"`)
     */
    fun hasPendingSecurityDepositApproval(
        securityDeposit: SecurityDeposit? = null,
        pendingDepositPayment: PaymentRecord? = null
    ): Boolean {
        val normStatus = normalizedStatus()
        if (normStatus == CustomerStatus.CLOSED.key) {
            return false
        }

        val explicitReq = depositRequestStatus?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val depApproval = securityDeposit?.approvalStatus?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val hasValidPendingPayment = pendingDepositPayment != null &&
            pendingDepositPayment.paymentType.trim().equals("security_deposit", ignoreCase = true) &&
            pendingDepositPayment.status.trim().equals("pending", ignoreCase = true) &&
            pendingDepositPayment.amountPoisha >= 100L

        val depositAmount = maxOf(
            effectiveSecurityDepositPoisha(),
            securityDeposit?.originalAmountPoisha ?: 0L,
            if (hasValidPendingPayment) pendingDepositPayment.amountPoisha else 0L
        )

        // 1. Explicit pending marker on any authoritative source (handles stale opposite-doc mismatches)
        if (explicitReq == "pending" || depApproval == "pending" || hasValidPendingPayment) {
            return true
        }

        // 2. Explicitly finalized with no pending source above
        if (explicitReq in setOf("approved", "rejected") || depApproval in setOf("approved", "rejected")) {
            return false
        }

        // 3. Legacy / partial-write pending customer with a submitted deposit amount (>= ৳1) or completed setup
        return normStatus == CustomerStatus.PENDING.key &&
            (initialAdvanceCompleted == true || depositAmount >= 100L)
    }

    /**
     * Returns the explicit BillingType if set, or null for customers who have not completed
     * initial Billing Type selection yet.
     */
    fun effectiveBillingTypeOrNull(): BillingType? = BillingType.fromRaw(billingType)

    fun effectiveBillingType(): BillingType = effectiveBillingTypeOrNull() ?: BillingType.MONTHLY_PACKAGE

    fun isDailyItemized(): Boolean = effectiveBillingType() == BillingType.DAILY_ITEMIZED

    fun isMonthlyPackage(): Boolean = !isDailyItemized()

    fun hasNoPackage(): Boolean =
        effectiveBillingTypeOrNull() != BillingType.DAILY_ITEMIZED &&
            (packageId.isBlank() || packageName.isBlank())

    fun displayCustomerCode(): String? = com.example.util.CustomerCodeUtils.formatBadge(customerCode)

    fun effectiveSecurityDepositPoisha(): Long =
        if (securityDepositPoisha > 0L) securityDepositPoisha else initialAdvanceAmountPoisha

    fun effectiveRemainingDepositPoisha(): Long =
        (effectiveSecurityDepositPoisha() - securityDepositRefundedPoisha).coerceAtLeast(0L)

    fun effectiveMealsPerDay(packages: List<MealPackage> = emptyList()): Int =
        mealsPerDay?.toInt()?.takeIf { it > 0 }
            ?: packages.firstOrNull { it.id == packageId }?.mealsPerDay?.toInt()?.takeIf { it > 0 }
            ?: if (packageId.contains("2") || packageName.contains("2")) 2 else 3

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "fullName" to fullName,
        "phone" to phone,
        "email" to email,
        "customerCode" to customerCode,
        "profileImageUrl" to profileImageUrl,
        "profileImagePublicId" to profileImagePublicId,
        "profileImageUpdatedAt" to profileImageUpdatedAt,
        "packageId" to packageId,
        "packageName" to packageName,
        "packagePricePoisha" to packagePricePoisha,
        "packageEffectiveDate" to packageEffectiveDate,
        "absenceDeductionPerDayPoisha" to absenceDeductionPerDayPoisha,
        "mealsPerDay" to mealsPerDay,
        "joiningDate" to joiningDate,
        "mealStartingDate" to mealStartingDate,
        "leavingDate" to leavingDate,
        "initialAdvanceAmountPoisha" to initialAdvanceAmountPoisha,
        "initialAdvanceCompleted" to (initialAdvanceCompleted ?: false),
        "securityDepositPoisha" to securityDepositPoisha,
        "securityDepositDate" to securityDepositDate,
        "securityDepositStatus" to securityDepositStatus,
        "securityDepositRefundedPoisha" to securityDepositRefundedPoisha,
        "securityDepositRefundDate" to securityDepositRefundDate,
        "status" to CustomerStatus.normalize(status),
        "creditBalancePoisha" to creditBalancePoisha,
        "billingType" to billingType,
        "billingTypeEffectiveDate" to billingTypeEffectiveDate,
        "depositRequestStatus" to depositRequestStatus,
        "securityDepositReviewedBy" to securityDepositReviewedBy,
        "securityDepositReviewedAt" to securityDepositReviewedAt,
        "securityDepositRejectionReason" to securityDepositRejectionReason,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class SecurityDeposit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val originalAmountPoisha: Long = 0L,
    val refundedAmountPoisha: Long = 0L,
    val remainingAmountPoisha: Long = 0L,
    val depositDate: String = "",
    val mealStartingDate: String = "",
    val paymentMethod: String = "cash",
    val transactionRef: String? = null,
    val senderNumber: String? = null,
    val senderAccount: String? = null,
    val status: String = "held",
    val refundDate: String? = null,
    val notes: String? = null,
    val approvalStatus: String? = null,
    val reviewedBy: String? = null,
    val reviewedAt: Timestamp? = null,
    val rejectionReason: String? = null,
    val submissionCount: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun displaySenderOrRef(): String? = listOf(
        senderNumber,
        senderAccount,
        transactionRef
    ).firstOrNull { !it.isNullOrBlank() }?.trim()

    fun isLegacyRefOnly(): Boolean =
        senderNumber.isNullOrBlank() && senderAccount.isNullOrBlank() && !transactionRef.isNullOrBlank()

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "customerId" to customerId,
        "customerName" to customerName,
        "originalAmountPoisha" to originalAmountPoisha,
        "refundedAmountPoisha" to refundedAmountPoisha,
        "remainingAmountPoisha" to remainingAmountPoisha,
        "depositDate" to depositDate,
        "mealStartingDate" to mealStartingDate,
        "paymentMethod" to paymentMethod,
        "transactionRef" to transactionRef,
        "senderNumber" to senderNumber,
        "senderAccount" to senderAccount,
        "status" to status,
        "refundDate" to refundDate,
        "notes" to notes,
        "approvalStatus" to approvalStatus,
        "reviewedBy" to reviewedBy,
        "reviewedAt" to reviewedAt,
        "rejectionReason" to rejectionReason,
        "submissionCount" to submissionCount,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class RefundRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val refundType: String = "security_deposit",
    val amountPoisha: Long = 0L,
    val refundMethod: String = "cash",
    val transactionRef: String? = null,
    val refundDate: String = "",
    val notes: String? = null,
    val processedBy: String = "",
    val depositId: String? = null,
    val billingMonth: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "customerId" to customerId,
        "customerName" to customerName,
        "refundType" to refundType,
        "amountPoisha" to amountPoisha,
        "refundMethod" to refundMethod,
        "transactionRef" to transactionRef,
        "refundDate" to refundDate,
        "notes" to notes,
        "processedBy" to processedBy,
        "depositId" to depositId,
        "billingMonth" to billingMonth,
        "createdAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class MealPackage(
    @DocumentId val id: String = "",
    val name: String = "",
    val nameBn: String = "",
    val pricePoisha: Long = 0L,
    val absenceDeductionPerDayPoisha: Long? = null,
    val mealsPerDay: Long = 3L,
    val includedMeals: List<String> = emptyList(),
    val description: String? = null,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "name" to name,
        "nameBn" to nameBn,
        "pricePoisha" to pricePoisha,
        "absenceDeductionPerDayPoisha" to absenceDeductionPerDayPoisha,
        "mealsPerDay" to mealsPerDay,
        "includedMeals" to includedMeals,
        "description" to description,
        "active" to active,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class DailyMenuItem(
    @DocumentId val id: String = "",
    val mealType: String = "breakfast",
    val itemName: String = "",
    val itemNameBn: String = "",
    val quantityLabel: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "mealType" to mealType,
        "itemName" to itemName,
        "itemNameBn" to itemNameBn,
        "quantityLabel" to quantityLabel,
        "active" to active,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ExtraFoodItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val nameBn: String = "",
    val category: String = "all",
    val pricePoisha: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "name" to name,
        "nameBn" to nameBn,
        "category" to category,
        "pricePoisha" to pricePoisha,
        "active" to active,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

data class ExtraFoodDraftItem(
    val foodItemId: String?,
    val foodName: String,
    val foodNameBn: String = foodName,
    val quantity: Long,
    val unitPricePoisha: Long,
    val source: String = if (foodItemId.isNullOrBlank() || foodItemId.startsWith("custom")) "custom" else "catalog"
) {
    val totalPricePoisha: Long get() = unitPricePoisha * quantity
}

@Keep
@IgnoreExtraProperties
data class ExtraFoodEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val billingMonth: String = "",
    val entryDate: String = "",
    val mealType: String = "breakfast",
    val foodItemId: String = "",
    val foodName: String = "",
    val quantity: Long = 1L,
    val unitPricePoisha: Long = 0L,
    val totalPricePoisha: Long = 0L,
    val status: String = "recorded",
    val note: String? = null,
    val submissionGroupId: String? = null,
    val source: String = "catalog", // "catalog", "custom", "admin_manual"
    val creatorRole: String = "customer", // "customer", "admin"
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "customerId" to customerId,
        "customerName" to customerName,
        "billingMonth" to billingMonth,
        "entryDate" to entryDate,
        "mealType" to mealType,
        "foodItemId" to foodItemId,
        "foodName" to foodName,
        "quantity" to quantity,
        "unitPricePoisha" to unitPricePoisha,
        "totalPricePoisha" to totalPricePoisha,
        "status" to status,
        "note" to note,
        "submissionGroupId" to submissionGroupId,
        "source" to source,
        "creatorRole" to creatorRole,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class DailyBillLineItem(
    val foodItemId: String? = null,
    val foodName: String = "",
    val foodNameBn: String = "",
    val quantity: Long = 1L,
    val unitPricePoisha: Long = 0L,
    val subtotalPoisha: Long = 0L,
    val source: String = "catalog" // "catalog" | "custom"
) {
    fun effectiveSubtotalPoisha(): Long =
        if (subtotalPoisha > 0L) subtotalPoisha else quantity.coerceAtLeast(1L) * unitPricePoisha.coerceAtLeast(0L)

    fun toMap(): Map<String, Any> = mapOf(
        "foodItemId" to foodItemId,
        "foodName" to foodName,
        "foodNameBn" to foodNameBn.ifBlank { foodName },
        "quantity" to quantity,
        "unitPricePoisha" to unitPricePoisha,
        "subtotalPoisha" to effectiveSubtotalPoisha(),
        "source" to source
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class DailyBill(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String? = null,
    val customerName: String = "",
    val billingMonth: String = "",
    val billDate: String = "",
    val mealType: String = "breakfast", // "breakfast" | "lunch" | "dinner"
    val items: List<DailyBillLineItem> = emptyList(),
    val itemCount: Long = 0L,
    val grandTotalPoisha: Long = 0L,
    val note: String? = null,
    val status: String = "active", // "active" | "deleted"
    val createdByUid: String = "",
    val creatorRole: String = "customer", // "customer" | "admin"
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveCustomerId(): String = customerId?.takeIf { it.isNotBlank() } ?: userId

    fun normalizedMealType(): String = when (mealType.trim().lowercase()) {
        "lunch" -> "lunch"
        "dinner" -> "dinner"
        else -> "breakfast"
    }

    fun effectiveItemCount(): Long = if (itemCount > 0L) itemCount else items.size.toLong()

    fun totalQuantity(): Long = items.sumOf { it.quantity.coerceAtLeast(1L) }

    fun effectiveGrandTotalPoisha(): Long =
        if (grandTotalPoisha > 0L) grandTotalPoisha else items.sumOf { it.effectiveSubtotalPoisha() }

    fun toCreateMap(createdAtValue: Any = FieldValue.serverTimestamp()): Map<String, Any> = mapOf(
        "userId" to userId,
        "customerId" to effectiveCustomerId(),
        "customerName" to customerName,
        "billingMonth" to billingMonth,
        "billDate" to billDate,
        "mealType" to normalizedMealType(),
        "items" to items.map { it.toMap() },
        "itemCount" to items.size.toLong(),
        "grandTotalPoisha" to effectiveGrandTotalPoisha(),
        "note" to note,
        "status" to status,
        "createdByUid" to createdByUid,
        "creatorRole" to creatorRole,
        "createdAt" to createdAtValue,
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class AbsenceRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val billingMonth: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val daysCount: Long = 1L,
    val absenceType: String = "full_day",
    val mealsSkippedCount: Long = 3L,
    val reason: String? = null,
    val deductionPoisha: Long = 0L,
    val status: String = "pending",
    val reviewedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "customerId" to customerId,
        "customerName" to customerName,
        "billingMonth" to billingMonth,
        "startDate" to startDate,
        "endDate" to endDate,
        "daysCount" to daysCount,
        "absenceType" to absenceType,
        "mealsSkippedCount" to mealsSkippedCount,
        "reason" to reason,
        "deductionPoisha" to deductionPoisha,
        "status" to status,
        "reviewedBy" to reviewedBy,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class NameChangeRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val currentName: String = "",
    val requestedName: String = "",
    val currentPhone: String? = null,
    val requestedPhone: String? = null,
    val requestType: String? = null, // "name" | "phone" | "both"
    val reason: String? = null,
    val status: String = "pending", // "pending" | "approved" | "rejected"
    val reviewedBy: String? = null,
    val rejectionReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasNameChange(): Boolean =
        requestedName.trim().isNotEmpty() && !requestedName.trim().equals(currentName.trim(), ignoreCase = false)

    fun hasPhoneChange(): Boolean {
        val req = requestedPhone?.trim().orEmpty()
        val cur = currentPhone?.trim().orEmpty()
        return req.isNotEmpty() && req != cur
    }

    fun effectiveRequestType(): String = when {
        hasNameChange() && hasPhoneChange() -> "both"
        hasPhoneChange() -> "phone"
        else -> "name"
    }

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "customerId" to customerId,
        "currentName" to currentName.trim().take(100),
        "requestedName" to requestedName.trim().take(100),
        "currentPhone" to currentPhone?.trim()?.take(30)?.takeIf { it.isNotEmpty() },
        "requestedPhone" to requestedPhone?.trim()?.take(30)?.takeIf { it.isNotEmpty() },
        "requestType" to (requestType?.trim()?.takeIf { it.isNotEmpty() } ?: effectiveRequestType()),
        "reason" to reason?.trim()?.take(250)?.takeIf { it.isNotEmpty() },
        "status" to status,
        "reviewedBy" to reviewedBy,
        "rejectionReason" to rejectionReason,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class BillingCycle(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val billingMonth: String = "",
    val packageId: String = "",
    val packageName: String = "",
    val packagePricePoisha: Long = 0L,
    val absenceDeductionPerDayPoisha: Long? = null,
    val absenceDeductionPoisha: Long = 0L,
    val extraFoodTotalPoisha: Long = 0L,
    val otherChargesPoisha: Long = 0L,
    val creditsAppliedPoisha: Long = 0L,
    val finalBillPoisha: Long = 0L,
    val totalPaidPoisha: Long = 0L,
    val remainingDuePoisha: Long = 0L,
    val advanceCreditPoisha: Long = 0L,
    val status: String = "open",
    val locked: Boolean = false,
    val serviceDays: Long? = null,
    val daysInMonth: Long? = null,
    val totalApprovedAbsenceDays: Long? = null,
    val eligibleAbsenceDays: Long? = null,
    val nonDeductibleAbsenceDays: Long? = null,
    val closureBill: Boolean = false,
    val billingType: String? = null,
    val dailyBillsTotalPoisha: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "customerId" to customerId,
        "customerName" to customerName,
        "billingMonth" to billingMonth,
        "packageId" to packageId,
        "packageName" to packageName,
        "packagePricePoisha" to packagePricePoisha,
        "absenceDeductionPerDayPoisha" to absenceDeductionPerDayPoisha,
        "absenceDeductionPoisha" to absenceDeductionPoisha,
        "extraFoodTotalPoisha" to extraFoodTotalPoisha,
        "otherChargesPoisha" to otherChargesPoisha,
        "creditsAppliedPoisha" to creditsAppliedPoisha,
        "finalBillPoisha" to finalBillPoisha,
        "totalPaidPoisha" to totalPaidPoisha,
        "remainingDuePoisha" to remainingDuePoisha,
        "advanceCreditPoisha" to advanceCreditPoisha,
        "status" to status,
        "locked" to locked,
        "serviceDays" to serviceDays,
        "daysInMonth" to daysInMonth,
        "totalApprovedAbsenceDays" to totalApprovedAbsenceDays,
        "eligibleAbsenceDays" to eligibleAbsenceDays,
        "nonDeductibleAbsenceDays" to nonDeductibleAbsenceDays,
        "closureBill" to closureBill,
        "billingType" to billingType,
        "dailyBillsTotalPoisha" to dailyBillsTotalPoisha,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val billingMonth: String = "",
    val amountPoisha: Long = 0L,
    val paymentMethod: String = "cash",
    val paymentType: String = "partial",
    val transactionRef: String? = null,
    val senderNumber: String? = null,
    val senderAccount: String? = null,
    val paymentDate: String = "",
    val notes: String? = null,
    val status: String = "pending",
    val verifiedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun displaySenderOrRef(): String? = listOf(
        senderNumber,
        senderAccount,
        transactionRef
    ).firstOrNull { !it.isNullOrBlank() }?.trim()

    fun isLegacyRefOnly(): Boolean =
        senderNumber.isNullOrBlank() && senderAccount.isNullOrBlank() && !transactionRef.isNullOrBlank()

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "customerId" to customerId,
        "customerName" to customerName,
        "billingMonth" to billingMonth,
        "amountPoisha" to amountPoisha,
        "paymentMethod" to paymentMethod,
        "paymentType" to paymentType,
        "transactionRef" to transactionRef,
        "senderNumber" to senderNumber,
        "senderAccount" to senderAccount,
        "paymentDate" to paymentDate,
        "notes" to notes,
        "status" to status,
        "verifiedBy" to verifiedBy,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetRole: String = "customer",
    val title: String = "",
    val titleBn: String = "",
    val message: String = "",
    val messageBn: String = "",
    val category: String = "bill",
    val relatedCustomerId: String? = null,
    val relatedCustomerName: String? = null,
    val relatedCustomerPhone: String? = null,
    val registrationTimeLabel: String? = null,
    val read: Boolean = false,
    val dismissedBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "targetRole" to targetRole,
        "title" to title,
        "titleBn" to titleBn,
        "message" to message,
        "messageBn" to messageBn,
        "category" to category,
        "relatedCustomerId" to relatedCustomerId,
        "relatedCustomerName" to relatedCustomerName,
        "relatedCustomerPhone" to relatedCustomerPhone,
        "registrationTimeLabel" to registrationTimeLabel,
        "read" to read,
        "dismissedBy" to dismissedBy,
        "createdAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val customerId: String? = null,
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "actorUid" to actorUid,
        "actorName" to actorName,
        "action" to action,
        "entityType" to entityType,
        "entityId" to entityId,
        "customerId" to customerId,
        "summary" to summary,
        "createdAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class MessSettings(
    @DocumentId val id: String = "",
    val messName: String = "Dhaka Smart Mess",
    val address: String = "Mirpur-10, Dhaka, Bangladesh",
    val phone: String = "01700-000000",
    val contactOwnerName: String = "",
    val selectedContactAdminUid: String = "",
    val selectedContactAdminName: String = "",
    val selectedContactAdminRole: String = "",
    val selectedContactAdminPhone: String = "",
    val absenceMode: String = "full_day",
    val defaultDaysInMonth: Long = 30L,
    val accountingStartMonth: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveContactName(): String =
        selectedContactAdminName.trim().ifBlank { contactOwnerName.trim() }

    fun effectiveContactPhone(): String =
        selectedContactAdminPhone.trim().ifBlank { phone.trim() }

    fun effectiveContactRole(): String =
        selectedContactAdminRole.trim()

    fun toCreateMap(): Map<String, Any> = mapOf(
        "messName" to messName.trim().take(100),
        "address" to address.trim().take(200),
        "phone" to phone.trim().take(30),
        "contactOwnerName" to contactOwnerName.trim().take(100),
        "selectedContactAdminUid" to selectedContactAdminUid.trim().take(128),
        "selectedContactAdminName" to selectedContactAdminName.trim().take(100),
        "selectedContactAdminRole" to selectedContactAdminRole.trim().take(40),
        "selectedContactAdminPhone" to selectedContactAdminPhone.trim().take(30),
        "absenceMode" to absenceMode,
        "defaultDaysInMonth" to defaultDaysInMonth,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class PaymentAccountsConfig(
    @DocumentId val id: String = "payment_accounts",
    val bkashNumber: String = "",
    val nagadNumber: String = "",
    val rocketNumber: String = "",
    val bankAccountNumber: String = "",
    val bankName: String = "",
    val bankBranch: String = "",
    val accountHolderName: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasBankConfigured(): Boolean =
        bankAccountNumber.isNotBlank() || bankName.isNotBlank() || accountHolderName.isNotBlank()

    fun hasAnyConfigured(): Boolean =
        bkashNumber.isNotBlank() || nagadNumber.isNotBlank() || rocketNumber.isNotBlank() || hasBankConfigured()

    fun toCreateMap(actorUid: String): Map<String, Any> = mapOf(
        "bkashNumber" to bkashNumber.trim().take(30),
        "nagadNumber" to nagadNumber.trim().take(30),
        "rocketNumber" to rocketNumber.trim().take(30),
        "bankAccountNumber" to bankAccountNumber.trim().take(60),
        "bankName" to bankName.trim().take(100),
        "bankBranch" to bankBranch.trim().take(100),
        "accountHolderName" to accountHolderName.trim().take(100),
        "updatedBy" to actorUid,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AdminRegistrationPinConfig(
    @DocumentId val id: String = "admin_registration",
    val pinHash: String = "",
    val pinLength: Int = 0,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isConfigured(): Boolean = pinHash.length == 64 && pinLength in MIN_PIN_LENGTH..MAX_PIN_LENGTH

    fun toCreateMap(actorUid: String): Map<String, Any> = mapOf(
        "pinHash" to pinHash,
        "pinLength" to pinLength,
        "updatedBy" to actorUid,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    companion object {
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 12
        private const val PIN_HASH_SALT = "messmanager_admin_pin_v1:"

        fun isValidPinFormat(rawPin: String): Boolean {
            val clean = rawPin.trim()
            return clean.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && clean.all { it.isDigit() }
        }

        fun hashPin(rawPin: String): String {
            val clean = rawPin.trim()
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest((PIN_HASH_SALT + clean).toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun matchesPin(rawPin: String, storedHash: String): Boolean {
            val clean = rawPin.trim()
            if (clean.isEmpty() || storedHash.length != 64) return false
            val candidateHash = hashPin(clean).toByteArray(Charsets.UTF_8)
            val expectedHash = storedHash.lowercase().toByteArray(Charsets.UTF_8)
            return java.security.MessageDigest.isEqual(candidateHash, expectedHash)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AdminRegistrationRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String? = null,
    val phone: String? = null,
    val profileImageUrl: String? = null,
    val profileImagePublicId: String? = null,
    val status: String = STATUS_PENDING,
    val reviewedBy: String? = null,
    val rejectionReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val reviewedAt: Timestamp? = null
) {
    fun isPending(): Boolean = status.equals(STATUS_PENDING, ignoreCase = true)
    fun isApproved(): Boolean = status.equals(STATUS_APPROVED, ignoreCase = true)
    fun isRejected(): Boolean = status.equals(STATUS_REJECTED, ignoreCase = true)

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "fullName" to fullName.trim().take(100),
        "email" to email?.trim()?.takeIf { it.isNotEmpty() }?.take(150),
        "phone" to phone?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
        "profileImageUrl" to profileImageUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(1024),
        "profileImagePublicId" to profileImagePublicId?.trim()?.takeIf { it.isNotEmpty() }?.take(256),
        "status" to STATUS_PENDING,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_APPROVED = "approved"
        const val STATUS_REJECTED = "rejected"
    }
}

