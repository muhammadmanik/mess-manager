package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AbsenceRequest
import com.example.data.model.AdminPromotionEligibilityResult
import com.example.data.model.AdminPromotionValidator
import com.example.data.model.AdminRecord
import com.example.data.model.AdminRegistrationPinConfig
import com.example.data.model.AdminRegistrationRequest
import com.example.data.model.AppNotification
import com.example.data.model.AuditLog
import com.example.data.model.BillingCycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.CustomerStatus
import com.example.data.model.DailyBill
import com.example.data.model.DailyBillLineItem
import com.example.data.model.DailyMenuItem
import com.example.data.model.ExtraFoodDraftItem
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.ExtraFoodItem
import com.example.data.model.MealPackage
import com.example.data.model.MessSettings
import com.example.data.model.NameChangeRequest
import com.example.data.model.PaymentAccountsConfig
import com.example.data.model.PaymentRecord
import com.example.data.model.RefundRecord
import com.example.data.model.RejectionReasonCode
import com.example.data.model.SecurityDeposit
import com.example.data.model.UserAccount
import com.example.util.BillingCalculator
import com.example.util.CustomerCodeUtils
import com.example.util.MessLabels
import com.example.util.OperationType
import com.example.util.PhoneUtils
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AdminOperationsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireAdminUid(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Admin must be signed in.")
    }

    private fun actorName(): String = auth.currentUser?.displayName ?: "Admin"

    private suspend fun resolveActingAdminInfo(adminUid: String): Triple<String, String, String> {
        val userSnap = runCatching { db.collection("users").document(adminUid).get().await() }.getOrNull()
        val adminSnap = runCatching { db.collection("admins").document(adminUid).get().await() }.getOrNull()
        val resolvedName = listOf(
            userSnap?.getString("fullName"),
            adminSnap?.getString("label"),
            auth.currentUser?.displayName
        ).firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty().ifBlank { "Admin" }
        val resolvedPhone = listOf(
            userSnap?.getString("phone"),
            adminSnap?.getString("phone"),
            PhoneUtils.extractPhoneFromInternalEmail(auth.currentUser?.email)
        ).firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
        return Triple(adminUid, resolvedName, resolvedPhone)
    }

    private fun buildRejectionCustomerUpdates(
        reasonCode: RejectionReasonCode,
        optionalNote: String?,
        adminUid: String,
        adminName: String,
        adminPhone: String
    ): MutableMap<String, Any> {
        val cleanNote = optionalNote?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
        val summaryReason = cleanNote ?: reasonCode.label(isBangla = false)
        val messageBn = reasonCode.buildCustomerMessageBn(adminName, adminPhone)
        return mutableMapOf<String, Any>(
            "rejectionReasonCode" to reasonCode.key,
            "rejectedByUid" to adminUid,
            "rejectedByName" to adminName,
            "rejectedByPhone" to adminPhone,
            "rejectedAt" to FieldValue.serverTimestamp(),
            "rejectionMessage" to messageBn,
            "securityDepositReviewedBy" to adminUid,
            "securityDepositReviewedAt" to FieldValue.serverTimestamp(),
            "securityDepositRejectionReason" to summaryReason.take(300)
        )
    }

    private fun addClearRejectionFields(map: MutableMap<String, Any>) {
        map["rejectionReasonCode"] = FieldValue.delete()
        map["rejectedByUid"] = FieldValue.delete()
        map["rejectedByName"] = FieldValue.delete()
        map["rejectedByPhone"] = FieldValue.delete()
        map["rejectedAt"] = FieldValue.delete()
        map["rejectionMessage"] = FieldValue.delete()
        map["securityDepositRejectionReason"] = FieldValue.delete()
    }

    fun observeAllCustomers(): Flow<List<CustomerProfile>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("customers").snapshots()
                .map { snap ->
                    snap.toObjects(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.fullName }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "customers", uid); throw e }
        )
    }

    fun observeAllSecurityDeposits(): Flow<List<SecurityDeposit>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("security_deposits").snapshots()
                .map { snap ->
                    snap.toObjects(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.customerName }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "security_deposits", uid); throw e }
        )
    }

    fun observeAllRefunds(): Flow<List<RefundRecord>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("refunds").snapshots()
                .map { snap ->
                    snap.toObjects(RefundRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.refundDate }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "refunds", uid); throw e }
        )
    }

    fun observeAllExtraFoodEntries(): Flow<List<ExtraFoodEntry>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("extra_food_entries").snapshots()
                .map { snap ->
                    snap.toObjects(ExtraFoodEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.entryDate }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "extra_food_entries", uid); throw e }
        )
    }

    fun observeAllDailyBills(): Flow<List<DailyBill>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("daily_bills").snapshots()
                .map { snap ->
                    snap.toObjects(DailyBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status != "deleted" }
                        .sortedWith(
                            compareByDescending<DailyBill> { it.billDate }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "daily_bills", uid); throw e }
        )
    }

    fun observeAllAbsenceRequests(): Flow<List<AbsenceRequest>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("absence_requests").snapshots()
                .map { snap ->
                    snap.toObjects(AbsenceRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.startDate }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "absence_requests", uid); throw e }
        )
    }

    fun observeAllBillingCycles(): Flow<List<BillingCycle>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("billing_cycles").snapshots()
                .map { snap ->
                    snap.toObjects(BillingCycle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.billingMonth }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "billing_cycles", uid); throw e }
        )
    }

    fun observeAllPayments(): Flow<List<PaymentRecord>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("payments").snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.paymentDate }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "payments", uid); throw e }
        )
    }

    fun observeAllNameChangeRequests(): Flow<List<NameChangeRequest>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("name_change_requests").snapshots()
                .map { snap ->
                    snap.toObjects(NameChangeRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<NameChangeRequest> { if (it.status.equals("pending", ignoreCase = true)) 0 else 1 }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "name_change_requests", uid); throw e }
        )
    }

    fun observeAdminNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("notifications")
                .whereEqualTo("targetRole", "admin")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "notifications", uid); throw e }
        )
    }

    fun observeAuditLogs(): Flow<List<AuditLog>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("audit_logs").snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "audit_logs", uid); throw e }
        )
    }

    fun observeAllUsers(): Flow<List<UserAccount>> = flow {
        val uid = requireAdminUid()
        emitAll(
            db.collection("users").snapshots()
                .map { snap ->
                    snap.toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.fullName }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "users", uid); throw e }
        )
    }

    fun observeAuthorizedAdmins(isRootOwner: Boolean): Flow<List<AdminRecord>> = flow {
        val uid = requireAdminUid()
        if (!isRootOwner) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("admins").snapshots()
                .map { snap ->
                    snap.toObjects(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.label }
                }
                .catch { e -> logFlowError(e, OperationType.LIST, "admins", uid); throw e }
        )
    }

    fun observeAdminRegistrationPinConfig(isRootOwner: Boolean): Flow<AdminRegistrationPinConfig> = flow {
        val uid = requireAdminUid()
        if (!isRootOwner) {
            emit(AdminRegistrationPinConfig())
            return@flow
        }
        emitAll(
            db.collection("app_config").document("admin_registration").snapshots()
                .map { snap ->
                    snap.toObject(AdminRegistrationPinConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AdminRegistrationPinConfig()
                }
                .catch { e ->
                    logFlowError(e, OperationType.GET, "app_config/admin_registration", uid)
                    emit(AdminRegistrationPinConfig())
                }
        )
    }

    fun observeAdminRegistrationRequests(isRootOwner: Boolean): Flow<List<AdminRegistrationRequest>> = flow {
        val uid = requireAdminUid()
        if (!isRootOwner) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("admin_requests").snapshots()
                .map { snap ->
                    snap.toObjects(AdminRegistrationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { e ->
                    logFlowError(e, OperationType.LIST, "admin_requests", uid)
                    emit(emptyList())
                }
        )
    }

    suspend fun saveAdminRegistrationPinAdmin(
        rawPin: String,
        isRootOwner: Boolean
    ): Result<Unit> {
        val docRef = db.collection("app_config").document("admin_registration")
        return try {
            val actorUid = requireRootOwnerUid()
            require(isRootOwner) { "Only the Root Owner can set the Admin Registration PIN." }
            val cleanPin = rawPin.trim()
            require(AdminRegistrationPinConfig.isValidPinFormat(cleanPin)) {
                "PIN must be 4 to 12 digits."
            }
            val config = AdminRegistrationPinConfig(
                pinHash = AdminRegistrationPinConfig.hashPin(cleanPin),
                pinLength = cleanPin.length,
                updatedBy = actorUid
            )
            docRef.set(config.toCreateMap(actorUid)).await()
            logAudit("ADMIN_PIN_UPDATED", "app_config", "admin_registration", "Owner updated Admin Registration PIN (${cleanPin.length} digits)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun reviewAdminRegistrationRequestAdmin(
        request: AdminRegistrationRequest,
        approve: Boolean,
        rejectionReason: String? = null
    ): Result<Unit> {
        val targetUid = request.userId.ifBlank { request.id }.trim()
        val reqRef = db.collection("admin_requests").document(targetUid.ifEmpty { "invalid" })
        val adminRef = db.collection("admins").document(targetUid.ifEmpty { "invalid" })
        val userRef = db.collection("users").document(targetUid.ifEmpty { "invalid" })
        return try {
            val actorUid = requireRootOwnerUid()
            require(targetUid.isNotEmpty() && targetUid.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                "Invalid applicant user ID."
            }
            require(targetUid != actorUid) { "Cannot review your own request." }
            val cleanReason = rejectionReason?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            db.runTransaction { tx ->
                val reqSnap = tx.get(reqRef)
                if (!reqSnap.exists()) {
                    throw IllegalStateException("Admin registration request not found.")
                }
                val userSnap = tx.get(userRef)
                val adminSnap = tx.get(adminRef)

                val reqUpdates = mutableMapOf<String, Any>(
                    "status" to if (approve) AdminRegistrationRequest.STATUS_APPROVED else AdminRegistrationRequest.STATUS_REJECTED,
                    "reviewedBy" to actorUid,
                    "reviewedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (approve) {
                    reqUpdates["rejectionReason"] = FieldValue.delete()
                } else if (cleanReason != null) {
                    reqUpdates["rejectionReason"] = cleanReason
                }
                tx.update(reqRef, reqUpdates)

                if (approve) {
                    if (!adminSnap.exists()) {
                        val label = request.fullName.trim().ifBlank { "Admin" }.take(100)
                        val record = AdminRecord(
                            uid = targetUid,
                            label = label,
                            email = request.email?.trim()?.takeIf { it.isNotEmpty() },
                            phone = request.phone?.trim()?.takeIf { it.isNotEmpty() },
                            addedBy = actorUid
                        )
                        tx.set(adminRef, record.toCreateMap())
                    }
                    val userUpdates = mutableMapOf<String, Any>(
                        "role" to "admin",
                        "status" to "active",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    request.fullName.trim().takeIf { it.isNotEmpty() }?.let { userUpdates["fullName"] = it.take(100) }
                    request.phone?.trim()?.takeIf { it.isNotEmpty() }?.let { userUpdates["phone"] = it.take(30) }
                    request.profileImageUrl?.trim()?.takeIf { it.startsWith("https://") }?.let {
                        userUpdates["profileImageUrl"] = it.take(1024)
                    }
                    request.profileImagePublicId?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        userUpdates["profileImagePublicId"] = it.take(256)
                    }
                    if (userSnap.exists()) {
                        tx.update(userRef, userUpdates)
                    } else {
                        val base = mutableMapOf<String, Any>(
                            "userId" to targetUid,
                            "fullName" to request.fullName.trim().ifBlank { "Admin" }.take(100),
                            "role" to "admin",
                            "language" to "en",
                            "status" to "active",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        request.email?.trim()?.takeIf { it.isNotEmpty() }?.let { base["email"] = it.take(150) }
                        request.phone?.trim()?.takeIf { it.isNotEmpty() }?.let { base["phone"] = it.take(30) }
                        request.profileImageUrl?.trim()?.takeIf { it.startsWith("https://") }?.let { base["profileImageUrl"] = it.take(1024) }
                        request.profileImagePublicId?.trim()?.takeIf { it.isNotEmpty() }?.let { base["profileImagePublicId"] = it.take(256) }
                        tx.set(userRef, base)
                    }
                }
            }.await()

            if (approve) {
                logAudit("ADMIN_REQUEST_APPROVED", "admin_request", targetUid, "Approved Admin access for ${request.fullName}")
                sendCustomerNotification(
                    userId = targetUid,
                    title = "Admin Access Approved",
                    titleBn = "অ্যাডমিন অ্যাক্সেস অনুমোদিত হয়েছে",
                    message = "Your Admin registration has been approved by the Owner. Welcome!",
                    messageBn = "মালিক আপনার অ্যাডমিন নিবন্ধন অনুমোদন করেছেন। স্বাগতম!",
                    category = "customer"
                )
            } else {
                logAudit("ADMIN_REQUEST_REJECTED", "admin_request", targetUid, "Rejected Admin request for ${request.fullName}")
                sendCustomerNotification(
                    userId = targetUid,
                    title = "Admin Request Rejected",
                    titleBn = "অ্যাডমিন আবেদন প্রত্যাখ্যাত হয়েছে",
                    message = cleanReason ?: "Your Admin registration request was rejected by the Owner.",
                    messageBn = cleanReason ?: "মালিক আপনার অ্যাডমিন নিবন্ধনের আবেদন প্রত্যাখ্যান করেছেন।",
                    category = "customer"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, reqRef.path)
            Result.failure(e)
        }
    }

    private fun requireRootOwnerUid(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("Owner must be signed in.")
        val isRootOwner = user.isEmailVerified && user.email == MessRepository.OWNER_ADMIN_EMAIL
        if (!isRootOwner) {
            throw SecurityException("Only the Root Owner can manage Admin access.")
        }
        return user.uid
    }

    suspend fun grantAdminAccess(targetUid: String, label: String, email: String?): Result<Unit> {
        val cleanUid = targetUid.trim()
        val docRef = db.collection("admins").document(cleanUid.ifEmpty { "invalid" })
        return try {
            val actorUid = requireRootOwnerUid()
            require(cleanUid.isNotEmpty() && cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                "Invalid Firebase User ID format"
            }
            require(!cleanUid.startsWith("managed_")) {
                "This customer has no linked sign-in account and cannot be promoted."
            }
            require(cleanUid != actorUid) {
                "Cannot promote yourself."
            }
            require(label.trim().length in 1..100) { "Label is required" }

            val custRef = db.collection("customers").document(cleanUid)
            val userRef = db.collection("users").document(cleanUid)
            val grantedRecord = db.runTransaction { tx ->
                val adminSnap = tx.get(docRef)
                if (adminSnap.exists()) {
                    throw IllegalStateException("This customer already has Admin access.")
                }
                val custSnap = tx.get(custRef)
                val customer = custSnap.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val eligibility = AdminPromotionValidator.evaluateCustomerEligibility(
                    customer = customer,
                    isActorRootOwner = true,
                    actorUid = actorUid,
                    existingAdminUids = emptySet()
                )
                if (eligibility is AdminPromotionEligibilityResult.Ineligible) {
                    throw IllegalStateException(eligibility.reasonEn)
                }
                val userSnap = tx.get(userRef)

                val resolvedEmail = email?.trim()?.takeIf { it.isNotEmpty() }
                    ?: customer?.email?.trim()?.takeIf { it.isNotEmpty() }
                val record = AdminRecord(
                    uid = cleanUid,
                    label = label.trim(),
                    email = resolvedEmail,
                    addedBy = actorUid
                )
                tx.set(docRef, record.toCreateMap())
                if (userSnap.exists()) {
                    tx.update(
                        userRef,
                        mapOf(
                            "role" to "admin",
                            "status" to "active",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                record
            }.await()

            logAudit("ADMIN_GRANTED", "admin", cleanUid, "Granted admin access to ${grantedRecord.label} ($cleanUid)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun approveSecurityDepositRequestAdmin(
        customerId: String,
        selectedPackage: MealPackage? = null
    ): Result<Unit> {
        val custRef = db.collection("customers").document(customerId)
        val depositRef = db.collection("security_deposits").document(customerId)
        return try {
            val adminUid = requireAdminUid()
            val pendingDepositPayRefs = db.collection("payments")
                .whereEqualTo("customerId", customerId)
                .get()
                .await()
                .documents
                .filter { doc ->
                    doc.getString("paymentType") == "security_deposit" &&
                        doc.getString("status") == "pending"
                }
                .map { it.reference }
                .ifEmpty { listOf(db.collection("payments").document("dep_init_$customerId")) }

            val approvedResult = db.runTransaction { tx ->
                val custSnap = tx.get(custRef)
                val customer = custSnap.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Customer record not found.")
                var depRefToUse = depositRef
                var depSnap = tx.get(depRefToUse)
                if (!depSnap.exists() && customer.userId.isNotBlank() && customer.userId != customerId) {
                    val altDepRef = db.collection("security_deposits").document(customer.userId)
                    val altDepSnap = tx.get(altDepRef)
                    if (altDepSnap.exists()) {
                        depRefToUse = altDepRef
                        depSnap = altDepSnap
                    }
                }
                val existingDep = if (depSnap.exists()) {
                    depSnap.toObject(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null

                val paySnaps = pendingDepositPayRefs.map { ref -> ref to tx.get(ref) }
                val pendingPay = paySnaps
                    .mapNotNull { (_, snap) ->
                        if (snap.exists()) {
                            snap.toObject(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    }
                    .firstOrNull {
                        it.paymentType.trim().equals("security_deposit", ignoreCase = true) &&
                            it.status.trim().equals("pending", ignoreCase = true) &&
                            it.amountPoisha >= 100L
                    }

                if (!customer.hasPendingSecurityDepositApproval(existingDep, pendingPay)) {
                    throw IllegalStateException("This customer does not have a pending Security Deposit request.")
                }

                val userRef = if (customer.userId.isNotBlank() && !customer.userId.startsWith("managed_")) {
                    db.collection("users").document(customer.userId)
                } else null
                val userSnap = userRef?.let { tx.get(it) }

                val isDaily = customer.effectiveBillingType() == BillingType.DAILY_ITEMIZED
                val resolvedPkgId: String
                val resolvedPkgName: String
                val resolvedPkgPrice: Long
                val resolvedMealsPerDay: Long?
                val resolvedAbsenceDeductionPerDay: Long?
                if (isDaily) {
                    resolvedPkgId = ""
                    resolvedPkgName = ""
                    resolvedPkgPrice = 0L
                    resolvedMealsPerDay = null
                    resolvedAbsenceDeductionPerDay = null
                } else if (customer.packageId.isNotBlank() && customer.packageName.isNotBlank() && customer.packagePricePoisha > 0L) {
                    resolvedPkgId = customer.packageId
                    resolvedPkgName = customer.packageName
                    resolvedPkgPrice = customer.packagePricePoisha
                    resolvedMealsPerDay = customer.mealsPerDay ?: 3L
                    resolvedAbsenceDeductionPerDay = customer.absenceDeductionPerDayPoisha
                        ?: selectedPackage?.takeIf { it.id == customer.packageId }?.absenceDeductionPerDayPoisha
                } else if (selectedPackage != null && selectedPackage.id.isNotBlank() && selectedPackage.pricePoisha > 0L) {
                    resolvedPkgId = selectedPackage.id
                    resolvedPkgName = selectedPackage.name
                    resolvedPkgPrice = selectedPackage.pricePoisha
                    resolvedMealsPerDay = selectedPackage.mealsPerDay.coerceIn(1L, 5L)
                    resolvedAbsenceDeductionPerDay = selectedPackage.absenceDeductionPerDayPoisha
                } else {
                    throw IllegalStateException("Assign a monthly meal package before approving this customer.")
                }

                val depositAmount = maxOf(
                    existingDep?.originalAmountPoisha ?: 0L,
                    customer.effectiveSecurityDepositPoisha(),
                    pendingPay?.amountPoisha ?: 0L
                )
                val depositDate = existingDep?.depositDate?.takeIf { BillingCalculator.isValidIsoDate(it) }
                    ?: customer.securityDepositDate.takeIf { BillingCalculator.isValidIsoDate(it) }
                    ?: pendingPay?.paymentDate?.takeIf { BillingCalculator.isValidIsoDate(it) }
                    ?: BillingCalculator.todayDate()
                val mealStart = existingDep?.mealStartingDate?.takeIf { BillingCalculator.isValidIsoDate(it) }
                    ?: customer.mealStartingDate.takeIf { BillingCalculator.isValidIsoDate(it) }
                    ?: customer.joiningDate

                val custUpdates = mutableMapOf<String, Any>(
                    "status" to CustomerStatus.ACTIVE.key,
                    "depositRequestStatus" to "approved",
                    "securityDepositStatus" to "held",
                    "securityDepositPoisha" to depositAmount,
                    "initialAdvanceAmountPoisha" to depositAmount,
                    "initialAdvanceCompleted" to true,
                    "securityDepositReviewedBy" to adminUid,
                    "securityDepositReviewedAt" to FieldValue.serverTimestamp(),
                    "packageId" to resolvedPkgId,
                    "packageName" to resolvedPkgName,
                    "packagePricePoisha" to resolvedPkgPrice,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                addClearRejectionFields(custUpdates)
                if (isDaily) {
                    if (customer.mealsPerDay != null) custUpdates["mealsPerDay"] = FieldValue.delete()
                    if (customer.absenceDeductionPerDayPoisha != null) custUpdates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                } else {
                    if (resolvedMealsPerDay != null) custUpdates["mealsPerDay"] = resolvedMealsPerDay
                    if (resolvedAbsenceDeductionPerDay != null) {
                        custUpdates["absenceDeductionPerDayPoisha"] = resolvedAbsenceDeductionPerDay.coerceAtLeast(0L)
                    }
                }
                tx.update(custRef, custUpdates)

                if (depSnap.exists()) {
                    val refunded = existingDep?.refundedAmountPoisha ?: 0L
                    val remaining = (depositAmount - refunded).coerceAtLeast(0L)
                    tx.update(
                        depRefToUse,
                        mapOf(
                            "status" to if (remaining == 0L && refunded > 0L) "refunded" else if (refunded > 0L) "partially_refunded" else "held",
                            "originalAmountPoisha" to depositAmount,
                            "remainingAmountPoisha" to remaining,
                            "approvalStatus" to "approved",
                            "reviewedBy" to adminUid,
                            "reviewedAt" to FieldValue.serverTimestamp(),
                            "rejectionReason" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val newDep = SecurityDeposit(
                        userId = customer.userId.ifBlank { customer.id },
                        customerId = customer.id,
                        customerName = customer.fullName,
                        originalAmountPoisha = depositAmount,
                        refundedAmountPoisha = 0L,
                        remainingAmountPoisha = depositAmount,
                        depositDate = depositDate,
                        mealStartingDate = mealStart,
                        paymentMethod = "cash",
                        status = "held",
                        notes = "Security Deposit / জামানত approved by admin",
                        approvalStatus = "approved",
                        reviewedBy = adminUid
                    )
                    tx.set(depRefToUse, newDep.toCreateMap())
                }

                paySnaps.forEach { (payRef, paySnap) ->
                    if (paySnap.exists()) {
                        tx.update(
                            payRef,
                            mapOf(
                                "status" to "verified",
                                "verifiedBy" to adminUid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (userRef != null && userSnap?.exists() == true) {
                    tx.update(
                        userRef,
                        mapOf(
                            "status" to CustomerStatus.ACTIVE.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                Triple(customer, depositAmount, resolvedPkgName)
            }.await()

            val (approvedCustomer, depositAmount, pkgName) = approvedResult
            val formattedAmount = BillingCalculator.formatBdt(depositAmount)
            logAudit(
                action = "SECURITY_DEPOSIT_APPROVED",
                entityType = "security_deposit",
                entityId = customerId,
                summary = "Approved Security Deposit ($formattedAmount) for ${approvedCustomer.fullName}${if (pkgName.isNotBlank()) " ($pkgName)" else ""}",
                customerId = customerId
            )
            sendCustomerNotification(
                userId = approvedCustomer.userId,
                title = "Security Deposit Approved",
                titleBn = "জামানত অনুমোদিত হয়েছে",
                message = "Your Security Deposit of $formattedAmount was approved and your membership is now active!",
                messageBn = "আপনার $formattedAmount জামানত অনুমোদিত হয়েছে এবং সদস্যপদ সক্রিয় হয়েছে!",
                category = "deposit"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, custRef.path)
            Result.failure(e)
        }
    }

    suspend fun rejectSecurityDepositRequestAdmin(
        customerId: String,
        reasonCode: RejectionReasonCode = RejectionReasonCode.INCORRECT_DEPOSIT,
        rejectionReason: String? = null
    ): Result<Unit> {
        val custRef = db.collection("customers").document(customerId)
        val depositRef = db.collection("security_deposits").document(customerId)
        return try {
            val adminUid = requireAdminUid()
            val (_, adminName, adminPhone) = resolveActingAdminInfo(adminUid)
            val cleanNote = rejectionReason?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
            val cleanReason = cleanNote ?: reasonCode.label(isBangla = false)
            val dynamicMessageBn = reasonCode.buildCustomerMessageBn(adminName, adminPhone)
            val pendingDepositPayRefs = db.collection("payments")
                .whereEqualTo("customerId", customerId)
                .get()
                .await()
                .documents
                .filter { doc ->
                    doc.getString("paymentType") == "security_deposit" &&
                        doc.getString("status") == "pending"
                }
                .map { it.reference }
                .ifEmpty { listOf(db.collection("payments").document("dep_init_$customerId")) }

            val rejectedResult = db.runTransaction { tx ->
                val custSnap = tx.get(custRef)
                val customer = custSnap.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Customer record not found.")
                var depRefToUse = depositRef
                var depSnap = tx.get(depRefToUse)
                if (!depSnap.exists() && customer.userId.isNotBlank() && customer.userId != customerId) {
                    val altDepRef = db.collection("security_deposits").document(customer.userId)
                    val altDepSnap = tx.get(altDepRef)
                    if (altDepSnap.exists()) {
                        depRefToUse = altDepRef
                        depSnap = altDepSnap
                    }
                }
                val existingDep = if (depSnap.exists()) {
                    depSnap.toObject(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null

                val paySnaps = pendingDepositPayRefs.map { ref -> ref to tx.get(ref) }
                val pendingPay = paySnaps
                    .mapNotNull { (_, snap) ->
                        if (snap.exists()) {
                            snap.toObject(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    }
                    .firstOrNull {
                        it.paymentType.trim().equals("security_deposit", ignoreCase = true) &&
                            it.status.trim().equals("pending", ignoreCase = true) &&
                            it.amountPoisha >= 100L
                    }

                if (!customer.hasPendingSecurityDepositApproval(existingDep, pendingPay)) {
                    throw IllegalStateException("This customer does not have a pending Security Deposit request.")
                }

                val userRef = if (customer.userId.isNotBlank() && !customer.userId.startsWith("managed_")) {
                    db.collection("users").document(customer.userId)
                } else null
                val userSnap = userRef?.let { tx.get(it) }

                val nextStatus = if (customer.normalizedStatus() == CustomerStatus.ACTIVE.key) {
                    CustomerStatus.ACTIVE.key
                } else {
                    CustomerStatus.REJECTED.key
                }
                val depositAmount = maxOf(
                    existingDep?.originalAmountPoisha ?: 0L,
                    customer.effectiveSecurityDepositPoisha(),
                    pendingPay?.amountPoisha ?: 0L
                )

                val custUpdates = mutableMapOf<String, Any>(
                    "status" to nextStatus,
                    "depositRequestStatus" to "rejected",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                custUpdates.putAll(
                    buildRejectionCustomerUpdates(
                        reasonCode = reasonCode,
                        optionalNote = cleanNote,
                        adminUid = adminUid,
                        adminName = adminName,
                        adminPhone = adminPhone
                    )
                )
                tx.update(custRef, custUpdates)

                if (depSnap.exists()) {
                    val depUpdates = mutableMapOf<String, Any>(
                        "approvalStatus" to "rejected",
                        "reviewedBy" to adminUid,
                        "reviewedAt" to FieldValue.serverTimestamp(),
                        "rejectionReason" to cleanReason.take(300),
                        "notes" to "Rejected (${reasonCode.key}): $cleanReason".take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    tx.update(depRefToUse, depUpdates)
                }

                paySnaps.forEach { (payRef, paySnap) ->
                    if (paySnap.exists()) {
                        val payUpdates = mutableMapOf<String, Any>(
                            "status" to "rejected",
                            "verifiedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (cleanReason != null) {
                            payUpdates["notes"] = "Rejected Security Deposit ($cleanReason)"
                        }
                        tx.update(payRef, payUpdates)
                    }
                }

                if (userRef != null && userSnap?.exists() == true && nextStatus != CustomerStatus.ACTIVE.key) {
                    tx.update(
                        userRef,
                        mapOf(
                            "status" to CustomerStatus.REJECTED.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                customer to depositAmount
            }.await()

            val (rejectedCustomer, depositAmount) = rejectedResult
            val formattedAmount = BillingCalculator.formatBdt(depositAmount)
            val reasonSuffix = " — ${reasonCode.label(false)}${cleanNote?.let { " ($it)" } ?: ""}"
            logAudit(
                action = "SECURITY_DEPOSIT_REJECTED",
                entityType = "security_deposit",
                entityId = customerId,
                summary = "Rejected Security Deposit ($formattedAmount) for ${rejectedCustomer.fullName}$reasonSuffix by $adminName",
                customerId = customerId
            )
            sendCustomerNotification(
                userId = rejectedCustomer.userId,
                title = "Security Deposit Request Rejected",
                titleBn = "জামানতের আবেদন প্রত্যাখ্যাত হয়েছে",
                message = reasonCode.buildCustomerMessageEn(adminName, adminPhone),
                messageBn = dynamicMessageBn,
                category = "deposit"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, custRef.path)
            Result.failure(e)
        }
    }

    suspend fun revokeAdminAccess(targetUid: String): Result<Unit> {
        val docRef = db.collection("admins").document(targetUid)
        return try {
            val actorUid = requireRootOwnerUid()
            require(targetUid != actorUid) { "Cannot revoke your own owner access" }
            docRef.delete().await()
            val userRef = db.collection("users").document(targetUid)
            if (userRef.get().await().exists()) {
                userRef.update(
                    mapOf(
                        "role" to "customer",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAudit("ADMIN_REVOKED", "admin", targetUid, "Revoked admin access for $targetUid")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveCustomerAdmin(
        existingId: String?,
        userId: String,
        fullName: String,
        phone: String,
        email: String?,
        pkg: MealPackage?,
        joiningDate: String,
        mealStartingDate: String = "",
        initialAdvanceAmountPoisha: Long = 0L,
        markInitialAdvanceCompleted: Boolean? = null,
        status: String,
        previousStatus: String? = null,
        billingType: BillingType = BillingType.MONTHLY_PACKAGE,
        rejectionReasonCode: RejectionReasonCode? = null,
        rejectionNote: String? = null
    ): Result<Unit> {
        val col = db.collection("customers")
        val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        return try {
            val adminUid = requireAdminUid()
            require(fullName.trim().length in 1..100) { "Customer name is required" }
            require(phone.trim().length <= 30) { "Phone must be at most 30 characters" }
            require(BillingCalculator.isValidIsoDate(joiningDate)) { "Invalid joining date" }
            val cleanMealStart = mealStartingDate.trim()
            require(cleanMealStart.isEmpty() || BillingCalculator.isValidIsoDate(cleanMealStart)) {
                "Invalid meal starting date (YYYY-MM-DD)"
            }
            require(initialAdvanceAmountPoisha in 0L..100_000_000L) {
                "Invalid security deposit amount"
            }
            val normalizedStatus = CustomerStatus.normalize(status)
            val normalizedPrev = previousStatus?.let { CustomerStatus.normalize(it) }
            val isDailyMode = billingType == BillingType.DAILY_ITEMIZED
            if (normalizedStatus == CustomerStatus.ACTIVE.key && !isDailyMode) {
                require(pkg != null && pkg.id.isNotBlank()) { "Assign a monthly package before activating membership" }
            }

            val pkgId = if (isDailyMode) "" else (pkg?.id ?: "")
            val pkgName = if (isDailyMode) "" else (pkg?.name ?: "")
            val pkgPrice = if (isDailyMode) 0L else (pkg?.pricePoisha ?: 0L)
            val pkgAbsenceDeduction = if (isDailyMode) null else pkg?.absenceDeductionPerDayPoisha?.coerceAtLeast(0L)
            val pkgMealsPerDay = if (isDailyMode) null else pkg?.mealsPerDay?.takeIf { it in 1L..5L }

            if (existingId.isNullOrBlank()) {
                val targetUserId = userId.ifBlank { "managed_${docRef.id}" }
                val effectiveMealStart = cleanMealStart.ifBlank { joiningDate }
                val completedFlag = markInitialAdvanceCompleted ?: true
                val depositDate = if (initialAdvanceAmountPoisha > 0L) joiningDate else ""
                val existingSnap = col.get().await()
                val existingCodes = existingSnap.documents.mapNotNullTo(HashSet()) { doc ->
                    doc.getString("customerCode")?.trim()?.takeIf { CustomerCodeUtils.isValidCustomerCode(it) }
                }
                val allocatedCode = CustomerCodeUtils.generateRandomCode(existingCodes)
                val profile = CustomerProfile(
                    userId = targetUserId,
                    fullName = fullName.trim(),
                    phone = phone.trim(),
                    email = email?.trim()?.takeIf { it.isNotEmpty() },
                    customerCode = allocatedCode,
                    packageId = pkgId,
                    packageName = pkgName,
                    packagePricePoisha = pkgPrice,
                    packageEffectiveDate = if (!isDailyMode && pkgId.isNotBlank()) effectiveMealStart else null,
                    absenceDeductionPerDayPoisha = pkgAbsenceDeduction,
                    mealsPerDay = pkgMealsPerDay,
                    joiningDate = joiningDate,
                    mealStartingDate = effectiveMealStart,
                    leavingDate = if (normalizedStatus == CustomerStatus.CLOSED.key) BillingCalculator.todayDate() else "",
                    initialAdvanceAmountPoisha = initialAdvanceAmountPoisha,
                    initialAdvanceCompleted = completedFlag,
                    securityDepositPoisha = initialAdvanceAmountPoisha,
                    securityDepositDate = depositDate,
                    securityDepositStatus = "held",
                    securityDepositRefundedPoisha = 0L,
                    securityDepositRefundDate = "",
                    status = normalizedStatus,
                    creditBalancePoisha = 0L,
                    billingType = billingType.key
                )
                val depositRef = db.collection("security_deposits").document(docRef.id)
                val depositPayRef = db.collection("payments").document("dep_init_${docRef.id}")
                val codeRef = db.collection("customer_codes").document(allocatedCode)
                db.runBatch { batch ->
                    batch.set(docRef, profile.toCreateMap())
                    batch.set(
                        codeRef,
                        mapOf(
                            "uid" to docRef.id,
                            "code" to allocatedCode,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (initialAdvanceAmountPoisha >= 100L) {
                        val deposit = SecurityDeposit(
                            userId = targetUserId,
                            customerId = docRef.id,
                            customerName = profile.fullName,
                            originalAmountPoisha = initialAdvanceAmountPoisha,
                            refundedAmountPoisha = 0L,
                            remainingAmountPoisha = initialAdvanceAmountPoisha,
                            depositDate = joiningDate,
                            mealStartingDate = effectiveMealStart,
                            paymentMethod = "cash",
                            status = "held",
                            notes = "Security Deposit / জামানত recorded by admin"
                        )
                        batch.set(depositRef, deposit.toCreateMap())
                        val depPay = PaymentRecord(
                            userId = targetUserId,
                            customerId = docRef.id,
                            customerName = profile.fullName,
                            billingMonth = joiningDate.take(7),
                            amountPoisha = initialAdvanceAmountPoisha,
                            paymentMethod = "cash",
                            paymentType = "security_deposit",
                            paymentDate = joiningDate,
                            notes = "Initial Security Deposit / জামানত",
                            status = "verified",
                            verifiedBy = auth.currentUser?.uid
                        )
                        batch.set(depositPayRef, depPay.toCreateMap())
                    }
                }.await()
                logAudit(
                    action = "CUSTOMER_CREATED",
                    entityType = "customer",
                    entityId = docRef.id,
                    summary = "Created customer ${profile.fullName} (${billingType.key}, ${pkgName.ifBlank { "No Package" }}, $normalizedStatus, mealStart=$effectiveMealStart, deposit=${BillingCalculator.formatBdt(initialAdvanceAmountPoisha)})",
                    customerId = docRef.id
                )
            } else {
                val depositRef = db.collection("security_deposits").document(existingId)
                val depositPayRef = db.collection("payments").document("dep_init_$existingId")
                val existingCustSnap = docRef.get().await()
                val existingProfile = existingCustSnap.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val existingLeavingDate = existingCustSnap.getString("leavingDate").orEmpty()
                val packageChanged = !isDailyMode && existingProfile != null && (
                    existingProfile.packageId != pkgId ||
                        existingProfile.packagePricePoisha != pkgPrice ||
                        existingProfile.absenceDeductionPerDayPoisha != pkgAbsenceDeduction
                    )
                if (packageChanged &&
                    existingProfile!!.packagePricePoisha > 0L &&
                    existingProfile.packageId.isNotBlank() &&
                    existingProfile.packageName.isNotBlank()
                ) {
                    val currentMonth = BillingCalculator.currentBillingMonth()
                    val oldStartMonth = maxOf(
                        BillingCalculator.effectiveStartMonth(existingProfile),
                        BillingCalculator.MINIMUM_ACTIVE_BILLING_MONTH
                    )
                    if (oldStartMonth < currentMonth) {
                        val priorMonths = BillingCalculator.enumerateMonthsBetween(oldStartMonth, currentMonth)
                            .filter { it < currentMonth }
                        for (pastMonth in priorMonths) {
                            val pastBillRef = db.collection("billing_cycles").document("${existingId}_$pastMonth")
                            if (!pastBillRef.get().await().exists()) {
                                generateOrUpdateBillAdmin(existingProfile, pastMonth)
                            }
                        }
                    }
                }
                val depositSnap = depositRef.get().await()
                val depositPayExists = depositPayRef.get().await().exists()
                val existingDeposit = depositSnap.toObject(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val refundedSoFar = existingDeposit?.refundedAmountPoisha ?: 0L
                require(initialAdvanceAmountPoisha >= refundedSoFar) {
                    "Security deposit cannot be less than already refunded amount (${BillingCalculator.formatBdt(refundedSoFar)})."
                }
                val newRemaining = (initialAdvanceAmountPoisha - refundedSoFar).coerceAtLeast(0L)
                val newDepositStatus = when {
                    initialAdvanceAmountPoisha == 0L -> "held"
                    refundedSoFar <= 0L -> "held"
                    newRemaining == 0L -> "refunded"
                    else -> "partially_refunded"
                }

                val updates = mutableMapOf<String, Any>(
                    "fullName" to fullName.trim(),
                    "phone" to phone.trim(),
                    "packageId" to pkgId,
                    "packageName" to pkgName,
                    "packagePricePoisha" to pkgPrice,
                    "joiningDate" to joiningDate,
                    "mealStartingDate" to cleanMealStart,
                    "initialAdvanceAmountPoisha" to initialAdvanceAmountPoisha,
                    "securityDepositPoisha" to initialAdvanceAmountPoisha,
                    "securityDepositStatus" to newDepositStatus,
                    "status" to normalizedStatus,
                    "billingType" to billingType.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isDailyMode) {
                    if (existingProfile?.absenceDeductionPerDayPoisha != null) {
                        updates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                    }
                    if (!existingProfile?.packageEffectiveDate.isNullOrBlank()) {
                        updates["packageEffectiveDate"] = FieldValue.delete()
                    }
                } else if (pkg != null) {
                    if (packageChanged) {
                        updates["packageEffectiveDate"] = BillingCalculator.todayDate()
                    }
                    if (pkgAbsenceDeduction != null) {
                        updates["absenceDeductionPerDayPoisha"] = pkgAbsenceDeduction
                    } else if (existingProfile?.absenceDeductionPerDayPoisha != null) {
                        updates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                    }
                }
                if (normalizedStatus == CustomerStatus.CLOSED.key && existingLeavingDate.isBlank()) {
                    updates["leavingDate"] = BillingCalculator.todayDate()
                } else if (normalizedStatus != CustomerStatus.CLOSED.key && normalizedPrev == CustomerStatus.CLOSED.key) {
                    updates["leavingDate"] = ""
                }
                if (isDailyMode) {
                    if (existingProfile?.mealsPerDay != null) {
                        updates["mealsPerDay"] = FieldValue.delete()
                    }
                } else if (pkgMealsPerDay != null) {
                    updates["mealsPerDay"] = pkgMealsPerDay
                }
                if (existingDeposit == null && initialAdvanceAmountPoisha > 0L) {
                    updates["securityDepositDate"] = joiningDate
                }
                val isTransitioningToRejected = normalizedStatus == CustomerStatus.REJECTED.key &&
                    normalizedPrev != CustomerStatus.REJECTED.key
                val isRePendingFromRejected = normalizedPrev == CustomerStatus.REJECTED.key &&
                    normalizedStatus == CustomerStatus.PENDING.key
                val effectiveRejectionCode = rejectionReasonCode
                    ?: existingProfile?.rejectionReasonCode?.let { RejectionReasonCode.fromRaw(it) }
                if (isTransitioningToRejected) {
                    require(effectiveRejectionCode != null) { "Please select a rejection reason before rejecting." }
                }
                val resolvedAdmin = if (isTransitioningToRejected || (normalizedStatus == CustomerStatus.REJECTED.key && rejectionReasonCode != null)) {
                    resolveActingAdminInfo(adminUid)
                } else null

                when {
                    isRePendingFromRejected -> updates["initialAdvanceCompleted"] = false
                    markInitialAdvanceCompleted != null -> updates["initialAdvanceCompleted"] = markInitialAdvanceCompleted
                    cleanMealStart.isNotBlank() || initialAdvanceAmountPoisha > 0L -> updates["initialAdvanceCompleted"] = true
                }
                if (normalizedStatus == CustomerStatus.ACTIVE.key) {
                    if (initialAdvanceAmountPoisha >= 100L) {
                        updates["depositRequestStatus"] = "approved"
                    }
                    addClearRejectionFields(updates)
                } else if (isRePendingFromRejected) {
                    // Delete depositRequestStatus instead of writing an unpermitted enum value (firestore.rules allows pending/approved/rejected).
                    updates["depositRequestStatus"] = FieldValue.delete()
                    addClearRejectionFields(updates)
                    updates["securityDepositReviewedBy"] = FieldValue.delete()
                    updates["securityDepositReviewedAt"] = FieldValue.delete()
                } else if (normalizedStatus == CustomerStatus.REJECTED.key) {
                    if (initialAdvanceAmountPoisha >= 100L || existingDeposit != null) {
                        updates["depositRequestStatus"] = "rejected"
                    }
                    if (resolvedAdmin != null && effectiveRejectionCode != null) {
                        val (_, aName, aPhone) = resolvedAdmin
                        updates.putAll(
                            buildRejectionCustomerUpdates(
                                reasonCode = effectiveRejectionCode,
                                optionalNote = rejectionNote,
                                adminUid = adminUid,
                                adminName = aName,
                                adminPhone = aPhone
                            )
                        )
                    }
                }
                email?.trim()?.takeIf { it.isNotEmpty() }?.let { updates["email"] = it }

                val pendingDepositPayRefsToReject = if (
                    normalizedStatus == CustomerStatus.REJECTED.key || isRePendingFromRejected
                ) {
                    db.collection("payments")
                        .whereEqualTo("customerId", existingId)
                        .get()
                        .await()
                        .documents
                        .filter { doc ->
                            doc.getString("paymentType")?.equals("security_deposit", ignoreCase = true) == true &&
                                doc.getString("status")?.equals("pending", ignoreCase = true) == true
                        }
                        .map { it.reference }
                } else {
                    emptyList()
                }

                db.runBatch { batch ->
                    batch.update(docRef, updates)
                    if (existingDeposit != null) {
                        val depUpdateMap = mutableMapOf<String, Any>(
                            "customerName" to fullName.trim(),
                            "originalAmountPoisha" to initialAdvanceAmountPoisha,
                            "remainingAmountPoisha" to newRemaining,
                            "mealStartingDate" to cleanMealStart,
                            "status" to newDepositStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (normalizedStatus == CustomerStatus.ACTIVE.key) {
                            depUpdateMap["approvalStatus"] = "approved"
                            depUpdateMap["rejectionReason"] = FieldValue.delete()
                        } else if (normalizedStatus == CustomerStatus.REJECTED.key) {
                            depUpdateMap["approvalStatus"] = "rejected"
                            if (effectiveRejectionCode != null) {
                                val summaryNote = rejectionNote?.trim()?.takeIf { it.isNotEmpty() }
                                    ?: effectiveRejectionCode.label(isBangla = false)
                                depUpdateMap["reviewedBy"] = adminUid
                                depUpdateMap["reviewedAt"] = FieldValue.serverTimestamp()
                                depUpdateMap["rejectionReason"] = summaryNote.take(300)
                                depUpdateMap["notes"] = "Rejected (${effectiveRejectionCode.key}): $summaryNote".take(300)
                            }
                        } else if (isRePendingFromRejected) {
                            // Keep approvalStatus = "rejected" until the customer submits a new request so
                            // Approve/Reject buttons do not reappear prematurely.
                            depUpdateMap["approvalStatus"] = "rejected"
                        }
                        batch.update(depositRef, depUpdateMap)
                    } else if (initialAdvanceAmountPoisha > 0L) {
                        val dep = SecurityDeposit(
                            userId = userId.ifBlank { existingId },
                            customerId = existingId,
                            customerName = fullName.trim(),
                            originalAmountPoisha = initialAdvanceAmountPoisha,
                            refundedAmountPoisha = 0L,
                            remainingAmountPoisha = initialAdvanceAmountPoisha,
                            depositDate = joiningDate,
                            mealStartingDate = cleanMealStart,
                            paymentMethod = "cash",
                            status = "held",
                            notes = "Security Deposit / জামানত synced by admin"
                        )
                        batch.set(depositRef, dep.toCreateMap())
                    }
                    if (pendingDepositPayRefsToReject.isNotEmpty()) {
                        pendingDepositPayRefsToReject.forEach { payRef ->
                            batch.update(
                                payRef,
                                mapOf(
                                    "status" to "rejected",
                                    "verifiedBy" to adminUid,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    if (initialAdvanceAmountPoisha >= 100L &&
                        normalizedStatus != CustomerStatus.REJECTED.key &&
                        !isRePendingFromRejected
                    ) {
                        val depDate = existingDeposit?.depositDate?.takeIf { BillingCalculator.isValidIsoDate(it) } ?: joiningDate
                        if (depositPayExists) {
                            batch.update(
                                depositPayRef,
                                mapOf(
                                    "amountPoisha" to initialAdvanceAmountPoisha,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            val depPay = PaymentRecord(
                                userId = userId.ifBlank { existingId },
                                customerId = existingId,
                                customerName = fullName.trim(),
                                billingMonth = depDate.take(7),
                                amountPoisha = initialAdvanceAmountPoisha,
                                paymentMethod = existingDeposit?.paymentMethod ?: "cash",
                                paymentType = "security_deposit",
                                transactionRef = existingDeposit?.transactionRef,
                                paymentDate = depDate,
                                notes = "Initial Security Deposit / জামানত",
                                status = "verified",
                                verifiedBy = auth.currentUser?.uid
                            )
                            batch.set(depositPayRef, depPay.toCreateMap())
                        }
                    }
                }.await()

                if (userId.isNotBlank() && !userId.startsWith("managed_")) {
                    val userRef = db.collection("users").document(userId)
                    if (userRef.get().await().exists()) {
                        userRef.update(
                            mapOf(
                                "fullName" to fullName.trim(),
                                "phone" to phone.trim(),
                                "status" to normalizedStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }

                val wasPending = normalizedPrev == CustomerStatus.PENDING.key
                val wasRejectedToPending = normalizedPrev == CustomerStatus.REJECTED.key &&
                    normalizedStatus == CustomerStatus.PENDING.key
                val actionName = when {
                    wasPending && normalizedStatus == CustomerStatus.ACTIVE.key -> "CUSTOMER_APPROVED"
                    normalizedStatus == CustomerStatus.REJECTED.key && normalizedPrev != CustomerStatus.REJECTED.key -> "CUSTOMER_REJECTED"
                    wasRejectedToPending -> "CUSTOMER_MOVED_TO_PENDING"
                    else -> "CUSTOMER_UPDATED"
                }
                val auditExtra = when {
                    actionName == "CUSTOMER_REJECTED" && effectiveRejectionCode != null ->
                        " [reason=${effectiveRejectionCode.key}${rejectionNote?.trim()?.takeIf { it.isNotEmpty() }?.let { ", note=$it" } ?: ""}]"
                    wasRejectedToPending ->
                        " [cleared rejection lock; priorReason=${existingProfile?.rejectionReasonCode ?: "legacy"}]"
                    else -> ""
                }
                logAudit(
                    action = actionName,
                    entityType = "customer",
                    entityId = existingId,
                    summary = "Updated $fullName ($pkgName, $normalizedStatus, mealStart=${cleanMealStart.ifBlank { "unset" }}, deposit=${BillingCalculator.formatBdt(initialAdvanceAmountPoisha)})$auditExtra",
                    customerId = existingId
                )
                if (actionName == "CUSTOMER_REJECTED" && resolvedAdmin != null && effectiveRejectionCode != null) {
                    val (_, aName, aPhone) = resolvedAdmin
                    sendCustomerNotification(
                        userId = userId,
                        title = "Registration Rejected",
                        titleBn = "নিবন্ধন প্রত্যাখ্যাত হয়েছে",
                        message = effectiveRejectionCode.buildCustomerMessageEn(aName, aPhone),
                        messageBn = effectiveRejectionCode.buildCustomerMessageBn(aName, aPhone),
                        category = "customer"
                    )
                } else if (wasRejectedToPending) {
                    sendCustomerNotification(
                        userId = userId,
                        title = "Re-submission Unlocked",
                        titleBn = "পুনরায় আবেদন করার সুযোগ খোলা হয়েছে",
                        message = "Admin moved your account back to Pending. Please update and re-submit your Security Deposit request.",
                        messageBn = "অ্যাডমিন আপনার অ্যাকাউন্ট পুনরায় অপেক্ষমাণ (Pending) করেছেন। অনুগ্রহ করে তথ্য সংশোধন করে নতুন জামানতের আবেদন জমা দিন।",
                        category = "deposit"
                    )
                }

                if (wasPending && normalizedStatus == CustomerStatus.ACTIVE.key) {
                    if (isDailyMode) {
                        sendCustomerNotification(
                            userId = userId,
                            title = "Membership Approved",
                            titleBn = "সদস্যপদ অনুমোদিত হয়েছে",
                            message = "Welcome $fullName! Your Daily Bill System membership is now active.",
                            messageBn = "স্বাগতম $fullName! আপনার দৈনিক বিল সিস্টেম সদস্যপদ সক্রিয় হয়েছে।",
                            category = "customer"
                        )
                    } else {
                        sendCustomerNotification(
                            userId = userId,
                            title = "Membership Approved",
                            titleBn = "সদস্যপদ অনুমোদিত হয়েছে",
                            message = "Welcome $fullName! Your membership is active with package: $pkgName (${BillingCalculator.formatBdt(pkgPrice)}).",
                            messageBn = "স্বাগতম $fullName! আপনার মেস সদস্যপদ সক্রিয় হয়েছে। প্যাকেজ: $pkgName (${BillingCalculator.formatBdt(pkgPrice)})।",
                            category = "customer"
                        )
                    }
                } else if (wasPending && (normalizedStatus == CustomerStatus.REJECTED.key || normalizedStatus == CustomerStatus.INACTIVE.key)) {
                    sendCustomerNotification(
                        userId = userId,
                        title = "Registration Status Updated",
                        titleBn = "নিবন্ধনের অবস্থা পরিবর্তিত হয়েছে",
                        message = "Your mess registration status was marked as $normalizedStatus. Contact the mess owner for assistance.",
                        messageBn = "আপনার নিবন্ধনটি $normalizedStatus হিসেবে নির্ধারণ করা হয়েছে। বিস্তারিত জানতে মেস মালিকের সাথে যোগাযোগ করুন।",
                        category = "customer"
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun changeCustomerBillingTypeAdmin(
        customer: CustomerProfile,
        targetBillingType: BillingType,
        effectiveDate: String,
        newPackage: MealPackage?
    ): Result<Unit> {
        val custRef = db.collection("customers").document(customer.id)
        return try {
            requireAdminUid()
            require(customer.normalizedStatus() != CustomerStatus.CLOSED.key) {
                "Cannot change billing type for a closed membership."
            }
            require(BillingCalculator.isValidIsoDate(effectiveDate)) {
                "Select a valid effective date (YYYY-MM-DD)."
            }
            val currentType = customer.effectiveBillingType()
            require(currentType != targetBillingType) {
                "Customer is already using ${targetBillingType.label(false)}."
            }

            if (targetBillingType == BillingType.MONTHLY_PACKAGE) {
                require(
                    newPackage != null &&
                        newPackage.id.isNotBlank() &&
                        newPackage.name.isNotBlank() &&
                        newPackage.pricePoisha > 0L &&
                        newPackage.mealsPerDay in 1L..5L
                ) {
                    "Select an active monthly package before switching to Monthly Package System."
                }
            }

            val effMonth = effectiveDate.take(7)
            val startMonth = maxOf(
                BillingCalculator.effectiveStartMonth(customer),
                BillingCalculator.MINIMUM_ACTIVE_BILLING_MONTH
            )
            if (startMonth < effMonth) {
                val priorMonths = BillingCalculator.enumerateMonthsBetween(startMonth, effMonth)
                    .filter { it < effMonth }
                for (pastMonth in priorMonths) {
                    val pastBillRef = db.collection("billing_cycles").document("${customer.id}_$pastMonth")
                    val pastSnap = pastBillRef.get().await()
                    val alreadyLocked = pastSnap.exists() && pastSnap.getBoolean("locked") == true
                    if (!alreadyLocked) {
                        generateOrUpdateBillAdmin(customer, pastMonth, lockBill = true)
                    }
                }
            }

            val custUpdates = mutableMapOf<String, Any>(
                "billingType" to targetBillingType.key,
                "billingTypeEffectiveDate" to effectiveDate,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (targetBillingType == BillingType.DAILY_ITEMIZED) {
                // Preserve mid-month prorated package charge if switching mid-month
                val monthStart = BillingCalculator.monthStartIso(effMonth)
                if (effectiveDate > monthStart && customer.packagePricePoisha > 0L) {
                    val preSwitchEnd = BillingCalculator.addDaysToIsoDate(effectiveDate, -1)
                    if (preSwitchEnd != null && preSwitchEnd >= monthStart) {
                        val settingsSnap = db.collection("settings").document("general").get().await()
                        val settings = settingsSnap.toObject(MessSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: MessSettings()
                        val absences = db.collection("absence_requests")
                            .whereEqualTo("customerId", customer.id)
                            .get().await()
                            .toObjects(AbsenceRequest::class.java)
                        val preBreakdown = BillingCalculator.calculateDailyBillingBreakdown(
                            customer = customer,
                            billingMonth = effMonth,
                            absenceRequests = absences,
                            storedBill = null,
                            divisor = settings.defaultDaysInMonth.toInt(),
                            referenceTodayDate = preSwitchEnd
                        )
                        val preSwitchCharge = preBreakdown.accumulatedPackageBillPoisha
                        if (preSwitchCharge > 0L) {
                            val entries = db.collection("extra_food_entries")
                                .whereEqualTo("customerId", customer.id)
                                .get().await()
                                .toObjects(ExtraFoodEntry::class.java)
                                .filter { BillingCalculator.isFromCurrentMembership(customer, it.createdAt, it.entryDate, it.billingMonth) }
                            val dailyBills = db.collection("daily_bills")
                                .whereEqualTo("customerId", customer.id)
                                .get().await()
                                .toObjects(DailyBill::class.java)
                                .filter { BillingCalculator.isFromCurrentMembership(customer, it.createdAt, it.billDate, it.billingMonth) }
                            val payments = db.collection("payments")
                                .whereEqualTo("customerId", customer.id)
                                .get().await()
                                .toObjects(PaymentRecord::class.java)
                                .filter { BillingCalculator.isFromCurrentMembership(customer, it.createdAt, it.paymentDate, it.billingMonth) }

                            val monthBills = db.collection("billing_cycles")
                                .whereEqualTo("customerId", customer.id)
                                .whereEqualTo("billingMonth", effMonth)
                                .get().await()
                                .toObjects(BillingCycle::class.java)
                            val existingBill = BillingCalculator.activeBillingCycleForMonth(customer, monthBills, effMonth)
                            val canonicalId = "${customer.id}_$effMonth"
                            val canonicalSnap = db.collection("billing_cycles").document(canonicalId).get().await()
                            val switchBillRef = when {
                                existingBill != null -> db.collection("billing_cycles").document(existingBill.id)
                                !canonicalSnap.exists() -> db.collection("billing_cycles").document(canonicalId)
                                else -> db.collection("billing_cycles").document("${canonicalId}_r${System.currentTimeMillis()}")
                            }
                            if (existingBill == null || !existingBill.locked) {
                                val extraTotal = entries
                                    .filter { it.billingMonth == effMonth && it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
                                    .sumOf { it.totalPricePoisha }
                                val dailyTotal = dailyBills
                                    .filter { it.status != "deleted" && it.billingMonth == effMonth }
                                    .sumOf { it.effectiveGrandTotalPoisha() }
                                val otherCharges = existingBill?.otherChargesPoisha ?: 0L
                                val creditsApplied = existingBill?.creditsAppliedPoisha ?: 0L
                                val paidTotal = payments
                                    .filter { it.billingMonth == effMonth && it.status == "verified" && BillingCalculator.isFoodBillPayment(it) }
                                    .sumOf { it.amountPoisha }
                                val finalBill = (preSwitchCharge + extraTotal + dailyTotal + otherCharges - creditsApplied).coerceAtLeast(0L)
                                val due = (finalBill - paidTotal).coerceAtLeast(0L)
                                val credit = (paidTotal - finalBill).coerceAtLeast(0L)
                                val pkgLabel = "${customer.packageName.ifBlank { "Package" }} (Pre-switch)".take(80)
                                val switchBill = BillingCycle(
                                    userId = customer.userId,
                                    customerId = customer.id,
                                    customerName = customer.fullName,
                                    billingMonth = effMonth,
                                    packageId = customer.packageId.ifBlank { "pkg_unassigned" },
                                    packageName = pkgLabel,
                                    packagePricePoisha = preSwitchCharge,
                                    absenceDeductionPoisha = 0L,
                                    extraFoodTotalPoisha = extraTotal,
                                    otherChargesPoisha = otherCharges,
                                    creditsAppliedPoisha = creditsApplied,
                                    finalBillPoisha = finalBill,
                                    totalPaidPoisha = paidTotal,
                                    remainingDuePoisha = due,
                                    advanceCreditPoisha = credit,
                                    status = if (due == 0L) "paid" else if (paidTotal > 0L) "partial" else "unpaid",
                                    locked = false,
                                    serviceDays = preBreakdown.eligibleDaysCount.toLong().coerceIn(0L, 31L),
                                    daysInMonth = preBreakdown.divisor.toLong().coerceIn(28L, 31L),
                                    billingType = BillingType.DAILY_ITEMIZED.key,
                                    dailyBillsTotalPoisha = dailyTotal
                                )
                                if (existingBill == null) {
                                    switchBillRef.set(switchBill.toCreateMap()).await()
                                } else {
                                    switchBillRef.update(
                                        mapOf(
                                            "packageId" to switchBill.packageId,
                                            "packageName" to switchBill.packageName,
                                            "packagePricePoisha" to switchBill.packagePricePoisha,
                                            "absenceDeductionPoisha" to 0L,
                                            "extraFoodTotalPoisha" to extraTotal,
                                            "finalBillPoisha" to finalBill,
                                            "totalPaidPoisha" to paidTotal,
                                            "remainingDuePoisha" to due,
                                            "advanceCreditPoisha" to credit,
                                            "status" to switchBill.status,
                                            "billingType" to BillingType.DAILY_ITEMIZED.key,
                                            "dailyBillsTotalPoisha" to dailyTotal,
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        )
                                    ).await()
                                }
                            }
                        }
                    }
                }
                custUpdates["packageId"] = ""
                custUpdates["packageName"] = ""
                custUpdates["packagePricePoisha"] = 0L
                if (customer.mealsPerDay != null) {
                    custUpdates["mealsPerDay"] = FieldValue.delete()
                }
                if (customer.absenceDeductionPerDayPoisha != null) {
                    custUpdates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                }
            } else {
                val pkg = newPackage!!
                custUpdates["packageId"] = pkg.id
                custUpdates["packageName"] = pkg.name
                custUpdates["packagePricePoisha"] = pkg.pricePoisha
                custUpdates["mealsPerDay"] = pkg.mealsPerDay
                val pkgAbsDed = pkg.absenceDeductionPerDayPoisha
                if (pkgAbsDed != null) {
                    custUpdates["absenceDeductionPerDayPoisha"] = pkgAbsDed.coerceAtLeast(0L)
                } else if (customer.absenceDeductionPerDayPoisha != null) {
                    custUpdates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                }
                if (customer.mealStartingDate.isBlank()) {
                    custUpdates["mealStartingDate"] = effectiveDate
                }
            }

            custRef.update(custUpdates).await()

            val updatedCustomer = customer.copy(
                billingType = targetBillingType.key,
                billingTypeEffectiveDate = effectiveDate,
                packageId = if (targetBillingType == BillingType.MONTHLY_PACKAGE) newPackage!!.id else "",
                packageName = if (targetBillingType == BillingType.MONTHLY_PACKAGE) newPackage!!.name else "",
                packagePricePoisha = if (targetBillingType == BillingType.MONTHLY_PACKAGE) newPackage!!.pricePoisha else 0L,
                absenceDeductionPerDayPoisha = if (targetBillingType == BillingType.MONTHLY_PACKAGE) newPackage!!.absenceDeductionPerDayPoisha else null,
                mealsPerDay = if (targetBillingType == BillingType.MONTHLY_PACKAGE) newPackage!!.mealsPerDay else null
            )
            refreshUnlockedBill(updatedCustomer.id, effMonth)

            val formattedEffDate = BillingCalculator.formatDisplayDate(effectiveDate)
            logAudit(
                action = "BILLING_TYPE_CHANGED",
                entityType = "customer",
                entityId = customer.id,
                summary = "Changed ${customer.fullName} billing type from ${currentType.key} to ${targetBillingType.key} effective $formattedEffDate",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Billing System Updated",
                titleBn = "বিলিং সিস্টেম পরিবর্তিত হয়েছে",
                message = if (targetBillingType == BillingType.DAILY_ITEMIZED) {
                    "Your account switched to Daily Itemized Billing effective $formattedEffDate."
                } else {
                    "Your account switched to Monthly Package (${newPackage!!.name}) effective $formattedEffDate."
                },
                messageBn = if (targetBillingType == BillingType.DAILY_ITEMIZED) {
                    "$formattedEffDate থেকে আপনার অ্যাকাউন্ট দৈনিক বিল সিস্টেমে পরিবর্তন করা হয়েছে।"
                } else {
                    "$formattedEffDate থেকে আপনার অ্যাকাউন্ট মাসিক প্যাকেজে (${newPackage!!.nameBn}) পরিবর্তন করা হয়েছে।"
                },
                category = "customer"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, custRef.path)
            Result.failure(e)
        }
    }

    suspend fun createDailyBillAdmin(
        customer: CustomerProfile,
        billDate: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        mealType: String = "breakfast",
        submissionToken: String = System.currentTimeMillis().toString()
    ): Result<Unit> {
        val cleanToken = submissionToken
            .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            .take(50)
            .ifBlank { System.currentTimeMillis().toString() }
        val docRef = db.collection("daily_bills").document("admin_db_$cleanToken")
        return try {
            val adminUid = requireAdminUid()
            require(customer.status != "closed") { "Membership is closed for ${customer.fullName}." }
            require(customer.isDailyItemized()) { "${customer.fullName} is on Monthly Package billing." }
            require(BillingCalculator.isValidIsoDate(billDate)) { "Select a valid date (YYYY-MM-DD)." }
            require(items.isNotEmpty() && items.size <= 30) { "Add between 1 and 30 food items." }

            if (docRef.get().await().exists()) {
                return Result.success(Unit)
            }

            val lineItems = items.map { draft ->
                val cleanName = draft.foodName.trim().take(80)
                val cleanNameBn = draft.foodNameBn.trim().ifBlank { cleanName }.take(80)
                require(cleanName.isNotEmpty()) { "Food item name is required." }
                require(draft.quantity in 1L..50L) { "Quantity must be between 1 and 50." }
                require(draft.unitPricePoisha in 100L..10_000_000L) { "Unit price must be at least ৳1." }
                val subtotal = draft.quantity * draft.unitPricePoisha
                DailyBillLineItem(
                    foodItemId = draft.foodItemId?.trim()?.takeIf { it.isNotEmpty() },
                    foodName = cleanName,
                    foodNameBn = cleanNameBn,
                    quantity = draft.quantity,
                    unitPricePoisha = draft.unitPricePoisha,
                    subtotalPoisha = subtotal,
                    source = if (draft.foodItemId.isNullOrBlank() || draft.foodItemId.startsWith("custom")) "custom" else "catalog"
                )
            }
            val grandTotal = lineItems.sumOf { it.subtotalPoisha }
            require(grandTotal in 100L..100_000_000L) { "Total bill must be at least ৳1." }

            val normalizedMeal = when (mealType.trim().lowercase()) {
                "lunch" -> "lunch"
                "dinner" -> "dinner"
                else -> "breakfast"
            }
            val billingMonth = billDate.take(7)
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(250)
            val bill = DailyBill(
                userId = customer.userId,
                customerId = customer.id,
                customerName = customer.fullName.trim().ifBlank { "Member" }.take(100),
                billingMonth = billingMonth,
                billDate = billDate,
                mealType = normalizedMeal,
                items = lineItems,
                itemCount = lineItems.size.toLong(),
                grandTotalPoisha = grandTotal,
                note = cleanNote,
                status = "active",
                createdByUid = adminUid,
                creatorRole = "admin"
            )
            docRef.set(bill.toCreateMap()).await()
            upsertRecentCustomItemsForCustomer(db, customer.userId.ifBlank { customer.id }, items, mealType = null)

            val summaryText = lineItems.joinToString(", ") { "${it.foodName} ×${it.quantity}" }
            val formattedDate = BillingCalculator.formatDisplayDate(billDate)
            logAudit(
                action = "DAILY_BILL_ADMIN_ADDED",
                entityType = "daily_bill",
                entityId = docRef.id,
                summary = "Admin added daily bill for ${customer.fullName}: [$summaryText] = ${BillingCalculator.formatBdt(grandTotal)} on $formattedDate",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Daily Bill Added",
                titleBn = "দৈনিক বিল যোগ হয়েছে",
                message = "$summaryText (${BillingCalculator.formatBdt(grandTotal)}) was recorded for $formattedDate.",
                messageBn = "$formattedDate তারিখে $summaryText (${BillingCalculator.formatBdt(grandTotal)}) দৈনিক বিলে যোগ হয়েছে।",
                category = "bill"
            )
            refreshUnlockedBill(customer.id, billingMonth)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateDailyBillAdmin(
        customer: CustomerProfile,
        bill: DailyBill,
        billDate: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        mealType: String = bill.normalizedMealType()
    ): Result<Unit> {
        val docRef = db.collection("daily_bills").document(bill.id)
        return try {
            requireAdminUid()
            require(bill.id.isNotBlank() && bill.status != "deleted") { "Daily bill entry not found." }
            require(BillingCalculator.isValidIsoDate(billDate)) { "Select a valid date (YYYY-MM-DD)." }
            require(items.isNotEmpty() && items.size <= 30) { "Add between 1 and 30 food items." }

            val lineItems = items.map { draft ->
                val cleanName = draft.foodName.trim().take(80)
                val cleanNameBn = draft.foodNameBn.trim().ifBlank { cleanName }.take(80)
                require(cleanName.isNotEmpty()) { "Food item name is required." }
                require(draft.quantity in 1L..50L) { "Quantity must be between 1 and 50." }
                require(draft.unitPricePoisha in 100L..10_000_000L) { "Unit price must be at least ৳1." }
                val subtotal = draft.quantity * draft.unitPricePoisha
                DailyBillLineItem(
                    foodItemId = draft.foodItemId?.trim()?.takeIf { it.isNotEmpty() },
                    foodName = cleanName,
                    foodNameBn = cleanNameBn,
                    quantity = draft.quantity,
                    unitPricePoisha = draft.unitPricePoisha,
                    subtotalPoisha = subtotal,
                    source = if (draft.foodItemId.isNullOrBlank() || draft.foodItemId.startsWith("custom")) "custom" else "catalog"
                )
            }
            val grandTotal = lineItems.sumOf { it.subtotalPoisha }
            require(grandTotal in 100L..100_000_000L) { "Total bill must be at least ৳1." }

            val normalizedMeal = when (mealType.trim().lowercase()) {
                "lunch" -> "lunch"
                "dinner" -> "dinner"
                else -> "breakfast"
            }
            val newMonth = billDate.take(7)
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(250)
            docRef.update(
                mapOf(
                    "customerName" to customer.fullName.trim().ifBlank { "Member" }.take(100),
                    "billDate" to billDate,
                    "billingMonth" to newMonth,
                    "mealType" to normalizedMeal,
                    "items" to lineItems.map { it.toMap() },
                    "itemCount" to lineItems.size.toLong(),
                    "grandTotalPoisha" to grandTotal,
                    "note" to (cleanNote ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            upsertRecentCustomItemsForCustomer(db, customer.userId.ifBlank { customer.id }, items, mealType = null)

            val formattedDate = BillingCalculator.formatDisplayDate(billDate)
            logAudit(
                action = "DAILY_BILL_ADMIN_UPDATED",
                entityType = "daily_bill",
                entityId = bill.id,
                summary = "Updated daily bill for ${customer.fullName} on $formattedDate to ${BillingCalculator.formatBdt(grandTotal)} (${lineItems.size} items)",
                customerId = customer.id
            )
            refreshUnlockedBill(customer.id, bill.billingMonth)
            if (newMonth != bill.billingMonth) {
                refreshUnlockedBill(customer.id, newMonth)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteDailyBillAdmin(
        customer: CustomerProfile,
        bill: DailyBill
    ): Result<Unit> {
        val docRef = db.collection("daily_bills").document(bill.id)
        return try {
            requireAdminUid()
            require(bill.id.isNotBlank()) { "Daily bill entry not found." }
            docRef.update(
                mapOf(
                    "status" to "deleted",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val formattedDate = BillingCalculator.formatDisplayDate(bill.billDate)
            logAudit(
                action = "DAILY_BILL_ADMIN_DELETED",
                entityType = "daily_bill",
                entityId = bill.id,
                summary = "Deleted daily bill for ${customer.fullName} on $formattedDate (${BillingCalculator.formatBdt(bill.effectiveGrandTotalPoisha())})",
                customerId = customer.id
            )
            refreshUnlockedBill(customer.id, bill.billingMonth)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun editSecurityDepositAdmin(
        customer: CustomerProfile,
        newOriginalAmountPoisha: Long,
        depositDate: String,
        paymentMethod: String,
        transactionRef: String?,
        notes: String?
    ): Result<Unit> {
        val depositRef = db.collection("security_deposits").document(customer.id)
        val custRef = db.collection("customers").document(customer.id)
        val depPayRef = db.collection("payments").document("dep_init_${customer.id}")
        return try {
            val adminUid = requireAdminUid()
            require(newOriginalAmountPoisha in 100L..100_000_000L) { "Security deposit must be at least ৳1" }
            require(BillingCalculator.isValidIsoDate(depositDate)) { "Invalid deposit date (YYYY-MM-DD)" }
            require(paymentMethod in listOf("cash", "bkash", "nagad", "bank_transfer", "other")) { "Invalid method" }

            db.runTransaction { tx ->
                val depSnap = tx.get(depositRef)
                val depPaySnap = tx.get(depPayRef)
                val existingDep = depSnap.toObject(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val refunded = existingDep?.refundedAmountPoisha ?: customer.securityDepositRefundedPoisha
                if (newOriginalAmountPoisha < refunded) {
                    throw IllegalArgumentException(
                        "Cannot set deposit below refunded amount (${BillingCalculator.formatBdt(refunded)})."
                    )
                }
                val remaining = (newOriginalAmountPoisha - refunded).coerceAtLeast(0L)
                val status = when {
                    refunded <= 0L -> "held"
                    remaining == 0L -> "refunded"
                    else -> "partially_refunded"
                }
                val cleanRef = transactionRef?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
                val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

                if (existingDep == null) {
                    val dep = SecurityDeposit(
                        userId = customer.userId,
                        customerId = customer.id,
                        customerName = customer.fullName,
                        originalAmountPoisha = newOriginalAmountPoisha,
                        refundedAmountPoisha = refunded,
                        remainingAmountPoisha = remaining,
                        depositDate = depositDate,
                        mealStartingDate = customer.mealStartingDate,
                        paymentMethod = paymentMethod,
                        transactionRef = cleanRef,
                        status = status,
                        refundDate = customer.securityDepositRefundDate.takeIf { it.isNotBlank() },
                        notes = cleanNotes ?: "Security Deposit / জামানত"
                    )
                    tx.set(depositRef, dep.toCreateMap())
                } else {
                    val depUpdates = mutableMapOf<String, Any>(
                        "customerName" to customer.fullName,
                        "originalAmountPoisha" to newOriginalAmountPoisha,
                        "remainingAmountPoisha" to remaining,
                        "depositDate" to depositDate,
                        "paymentMethod" to paymentMethod,
                        "status" to status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    cleanRef?.let { depUpdates["transactionRef"] = it }
                    cleanNotes?.let { depUpdates["notes"] = it }
                    tx.update(depositRef, depUpdates)
                }

                if (!depPaySnap.exists()) {
                    val depPay = PaymentRecord(
                        userId = customer.userId,
                        customerId = customer.id,
                        customerName = customer.fullName,
                        billingMonth = depositDate.take(7),
                        amountPoisha = newOriginalAmountPoisha,
                        paymentMethod = paymentMethod,
                        paymentType = "security_deposit",
                        transactionRef = cleanRef,
                        paymentDate = depositDate,
                        notes = cleanNotes ?: "Initial Security Deposit / জামানত",
                        status = "verified",
                        verifiedBy = adminUid
                    )
                    tx.set(depPayRef, depPay.toCreateMap())
                } else {
                    val payUpdates = mutableMapOf<String, Any>(
                        "amountPoisha" to newOriginalAmountPoisha,
                        "paymentMethod" to paymentMethod,
                        "paymentDate" to depositDate,
                        "billingMonth" to depositDate.take(7),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    cleanRef?.let { payUpdates["transactionRef"] = it }
                    cleanNotes?.let { payUpdates["notes"] = it }
                    tx.update(depPayRef, payUpdates)
                }

                tx.update(
                    custRef,
                    mapOf(
                        "securityDepositPoisha" to newOriginalAmountPoisha,
                        "initialAdvanceAmountPoisha" to newOriginalAmountPoisha,
                        "initialAdvanceCompleted" to true,
                        "securityDepositDate" to depositDate,
                        "securityDepositStatus" to status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                Unit
            }.await()

            logAudit(
                action = "SECURITY_DEPOSIT_UPDATED",
                entityType = "security_deposit",
                entityId = customer.id,
                summary = "Updated Security Deposit / জামানত for ${customer.fullName} to ${BillingCalculator.formatBdt(newOriginalAmountPoisha)} ($depositDate)",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Security Deposit Updated",
                titleBn = "জামানত আপডেট হয়েছে",
                message = "Your Security Deposit / জামানত record was updated to ${BillingCalculator.formatBdt(newOriginalAmountPoisha)}.",
                messageBn = "আপনার জামানতের পরিমাণ ${BillingCalculator.formatBdt(newOriginalAmountPoisha)} হিসেবে আপডেট করা হয়েছে।",
                category = "deposit"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, depositRef.path)
            Result.failure(e)
        }
    }

    suspend fun backfillMissingSecurityDepositPaymentsAdmin(
        customers: List<CustomerProfile>,
        securityDeposits: List<SecurityDeposit>,
        existingPayments: List<PaymentRecord>
    ) {
        try {
            val adminUid = requireAdminUid()
            val depByCust = securityDeposits.associateBy { it.customerId }
            val existingDepositCustIds = existingPayments
                .filter { it.paymentType == "security_deposit" || it.id.startsWith("dep_init_") }
                .map { it.customerId }
                .toSet()

            for (cust in customers) {
                if (cust.id in existingDepositCustIds) continue
                val dep = depByCust[cust.id]
                val amount = dep?.originalAmountPoisha ?: cust.effectiveSecurityDepositPoisha()
                if (amount < 100L) continue
                val payRef = db.collection("payments").document("dep_init_${cust.id}")
                if (payRef.get().await().exists()) continue
                val depositDate = dep?.depositDate?.takeIf { BillingCalculator.isValidIsoDate(it) }
                    ?: cust.securityDepositDate.takeIf { BillingCalculator.isValidIsoDate(it) }
                    ?: cust.joiningDate.takeIf { BillingCalculator.isValidIsoDate(it) }
                    ?: BillingCalculator.todayDate()
                val depPay = PaymentRecord(
                    userId = cust.userId,
                    customerId = cust.id,
                    customerName = cust.fullName,
                    billingMonth = depositDate.take(7),
                    amountPoisha = amount,
                    paymentMethod = dep?.paymentMethod ?: "cash",
                    paymentType = "security_deposit",
                    transactionRef = dep?.transactionRef,
                    paymentDate = depositDate,
                    notes = "Initial Security Deposit / জামানত",
                    status = "verified",
                    verifiedBy = adminUid
                )
                payRef.set(depPay.toCreateMap()).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun recordSecurityDepositRefundAdmin(
        customer: CustomerProfile,
        refundAmountPoisha: Long,
        refundMethod: String,
        refundDate: String,
        transactionRef: String?,
        notes: String?,
        idempotencyKey: String
    ): Result<Unit> {
        val cleanKey = idempotencyKey.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            .take(60)
            .ifBlank { System.currentTimeMillis().toString() }
        val refundRef = db.collection("refunds").document("dep_ref_$cleanKey")
        val depositRef = db.collection("security_deposits").document(customer.id)
        val custRef = db.collection("customers").document(customer.id)

        return try {
            val adminUid = requireAdminUid()
            require(refundAmountPoisha in 100L..100_000_000L) { "Refund amount must be at least ৳1" }
            require(BillingCalculator.isValidIsoDate(refundDate)) { "Invalid refund date (YYYY-MM-DD)" }
            require(refundMethod in listOf("cash", "bkash", "nagad", "bank_transfer", "other")) { "Invalid refund method" }

            if (refundRef.get().await().exists()) {
                return Result.success(Unit)
            }

            db.runTransaction { tx ->
                if (tx.get(refundRef).exists()) return@runTransaction
                val custSnap = tx.get(custRef)
                val latestCust = custSnap.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: customer
                val depSnap = tx.get(depositRef)
                val existingDep = depSnap.toObject(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

                val original = existingDep?.originalAmountPoisha ?: latestCust.effectiveSecurityDepositPoisha()
                val alreadyRefunded = existingDep?.refundedAmountPoisha ?: latestCust.securityDepositRefundedPoisha
                val remaining = (original - alreadyRefunded).coerceAtLeast(0L)

                if (original <= 0L || remaining <= 0L) {
                    throw IllegalStateException("No refundable security deposit remaining for ${latestCust.fullName}.")
                }
                if (refundAmountPoisha > remaining) {
                    throw IllegalArgumentException(
                        "Refund (${BillingCalculator.formatBdt(refundAmountPoisha)}) exceeds remaining deposit (${BillingCalculator.formatBdt(remaining)})."
                    )
                }

                val newRefunded = alreadyRefunded + refundAmountPoisha
                val newRemaining = (original - newRefunded).coerceAtLeast(0L)
                val newStatus = if (newRemaining == 0L) "refunded" else "partially_refunded"
                val cleanRef = transactionRef?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
                val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

                val refundRecord = RefundRecord(
                    userId = latestCust.userId,
                    customerId = latestCust.id,
                    customerName = latestCust.fullName,
                    refundType = "security_deposit",
                    amountPoisha = refundAmountPoisha,
                    refundMethod = refundMethod,
                    transactionRef = cleanRef,
                    refundDate = refundDate,
                    notes = cleanNotes,
                    processedBy = adminUid,
                    depositId = latestCust.id
                )
                tx.set(refundRef, refundRecord.toCreateMap())

                if (existingDep == null) {
                    val dep = SecurityDeposit(
                        userId = latestCust.userId,
                        customerId = latestCust.id,
                        customerName = latestCust.fullName,
                        originalAmountPoisha = original,
                        refundedAmountPoisha = newRefunded,
                        remainingAmountPoisha = newRemaining,
                        depositDate = latestCust.securityDepositDate.ifBlank { latestCust.joiningDate },
                        mealStartingDate = latestCust.mealStartingDate,
                        paymentMethod = "cash",
                        status = newStatus,
                        refundDate = refundDate,
                        notes = "Migrated & refunded"
                    )
                    tx.set(depositRef, dep.toCreateMap())
                } else {
                    tx.update(
                        depositRef,
                        mapOf(
                            "refundedAmountPoisha" to newRefunded,
                            "remainingAmountPoisha" to newRemaining,
                            "status" to newStatus,
                            "refundDate" to refundDate,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.update(
                    custRef,
                    mapOf(
                        "securityDepositPoisha" to original,
                        "securityDepositStatus" to newStatus,
                        "securityDepositRefundedPoisha" to newRefunded,
                        "securityDepositRefundDate" to refundDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            val formattedRefundDate = BillingCalculator.formatDisplayDate(refundDate)
            logAudit(
                action = "SECURITY_DEPOSIT_REFUNDED",
                entityType = "refund",
                entityId = refundRef.id,
                summary = "Refunded ${BillingCalculator.formatBdt(refundAmountPoisha)} Security Deposit / জামানত to ${customer.fullName} via $refundMethod on $formattedRefundDate",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Security Deposit Refunded",
                titleBn = "জামানত ফেরত সম্পন্ন হয়েছে",
                message = "${BillingCalculator.formatBdt(refundAmountPoisha)} of your Security Deposit / জামানত was refunded via $refundMethod on $formattedRefundDate.",
                messageBn = "$formattedRefundDate তারিখে আপনার জামানত থেকে ${BillingCalculator.formatBdt(refundAmountPoisha)} ($refundMethod) ফেরত দেওয়া হয়েছে।",
                category = "deposit"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, refundRef.path)
            Result.failure(e)
        }
    }

    suspend fun savePackageAdmin(
        existingId: String?,
        name: String,
        nameBn: String,
        pricePoisha: Long,
        mealsPerDay: Long,
        includedMeals: List<String>,
        description: String?,
        active: Boolean,
        absenceDeductionPerDayPoisha: Long? = null
    ): Result<Unit> {
        val col = db.collection("packages")
        val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        return try {
            requireAdminUid()
            require(name.trim().length in 1..80) { "Package name required (max 80 characters)" }
            require(pricePoisha in 100L..100_000_000L) { "Monthly price must be at least ৳1" }
            require(mealsPerDay in 1L..5L) { "Meals per day must be between 1 and 5" }
            require(includedMeals.isNotEmpty()) { "Select at least 1 included meal" }
            require(absenceDeductionPerDayPoisha == null || absenceDeductionPerDayPoisha in 0L..100_000_000L) {
                "Fixed absence deduction must be 0 or greater"
            }
            val cleanDesc = description?.trim()?.take(300)
            if (existingId.isNullOrBlank()) {
                val pkg = MealPackage(
                    name = name.trim(),
                    nameBn = nameBn.trim().ifEmpty { name.trim() }.take(80),
                    pricePoisha = pricePoisha,
                    absenceDeductionPerDayPoisha = absenceDeductionPerDayPoisha,
                    mealsPerDay = mealsPerDay,
                    includedMeals = includedMeals,
                    description = cleanDesc?.takeIf { it.isNotEmpty() },
                    active = active
                )
                docRef.set(pkg.toCreateMap()).await()
                logAudit("PACKAGE_CREATED", "package", docRef.id, "Created package ${pkg.name}")
            } else {
                val updates = mutableMapOf<String, Any>(
                    "name" to name.trim(),
                    "nameBn" to nameBn.trim().ifEmpty { name.trim() }.take(80),
                    "pricePoisha" to pricePoisha,
                    "mealsPerDay" to mealsPerDay,
                    "includedMeals" to includedMeals,
                    "description" to (cleanDesc ?: ""),
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (absenceDeductionPerDayPoisha != null) {
                    updates["absenceDeductionPerDayPoisha"] = absenceDeductionPerDayPoisha
                } else {
                    updates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                }
                docRef.update(updates).await()
                logAudit("PACKAGE_UPDATED", "package", existingId, "Updated package $name to ${BillingCalculator.formatBdt(pricePoisha)}")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    /**
     * Safely deletes a meal package WITHOUT deleting or modifying any customer financial history.
     * - Freezes prior months (< currentMonth) into immutable billing_cycles snapshots for affected
     *   customers if a snapshot does not already exist (using the deleted package's rate & deduction).
     * - Clears ONLY the active package pointer on affected customers so they display "No Package".
     * - Leaves payments, extra food entries, daily bills, absences, deposits, and historical bills intact.
     */
    suspend fun deletePackageAdmin(pkg: MealPackage): Result<Int> {
        val pkgRef = db.collection("packages").document(pkg.id)
        return try {
            requireAdminUid()
            require(pkg.id.isNotBlank()) { "Invalid package ID." }

            val affectedSnap = db.collection("customers")
                .whereEqualTo("packageId", pkg.id)
                .get()
                .await()
            val affectedCustomers = affectedSnap.documents.mapNotNull { doc ->
                doc.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.copy(id = doc.id)
            }

            val currentMonth = BillingCalculator.currentBillingMonth()
            for (cust in affectedCustomers) {
                if (cust.packagePricePoisha > 0L && cust.packageId.isNotBlank() && cust.packageName.isNotBlank()) {
                    val oldStartMonth = maxOf(
                        BillingCalculator.effectiveStartMonth(cust),
                        BillingCalculator.MINIMUM_ACTIVE_BILLING_MONTH
                    )
                    if (oldStartMonth < currentMonth) {
                        val priorMonths = BillingCalculator.enumerateMonthsBetween(oldStartMonth, currentMonth)
                            .filter { it < currentMonth }
                        for (pastMonth in priorMonths) {
                            val pastBillRef = db.collection("billing_cycles").document("${cust.id}_$pastMonth")
                            if (!pastBillRef.get().await().exists()) {
                                generateOrUpdateBillAdmin(cust, pastMonth)
                            }
                        }
                    }
                }
            }

            // Clear active package pointer in batches while keeping all historical records untouched
            affectedCustomers.chunked(400).forEach { chunk ->
                db.runBatch { batch ->
                    chunk.forEach { cust ->
                        val custUpdates = mutableMapOf<String, Any>(
                            "packageId" to "",
                            "packageName" to "",
                            "packagePricePoisha" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (cust.mealsPerDay != null) {
                            custUpdates["mealsPerDay"] = FieldValue.delete()
                        }
                        if (cust.absenceDeductionPerDayPoisha != null) {
                            custUpdates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                        }
                        if (!cust.packageEffectiveDate.isNullOrBlank()) {
                            custUpdates["packageEffectiveDate"] = FieldValue.delete()
                        }
                        batch.update(db.collection("customers").document(cust.id), custUpdates)
                    }
                }.await()
            }

            pkgRef.delete().await()
            logAudit(
                action = "PACKAGE_DELETED",
                entityType = "package",
                entityId = pkg.id,
                summary = "Deleted package ${pkg.name} (${BillingCalculator.formatBdt(pkg.pricePoisha)}); cleared active assignment for ${affectedCustomers.size} customer(s) with full financial history preserved"
            )
            Result.success(affectedCustomers.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, pkgRef.path)
            Result.failure(e)
        }
    }

    /**
     * Idempotently assigns valid unique User IDs (1000..9999, never leading '0')
     * to existing legacy customers missing one or holding an invalid value.
     * Never alters any financial records, billing history, status, or UIDs.
     */
    suspend fun backfillMissingCustomerCodesAdmin(customers: List<CustomerProfile>): Result<Int> {
        return try {
            requireAdminUid()
            val needsCode = customers.filter { !CustomerCodeUtils.isValidCustomerCode(it.customerCode) && it.id.isNotBlank() }
            if (needsCode.isEmpty()) return Result.success(0)

            val usedCodes = customers.mapNotNullTo(HashSet()) { c ->
                c.customerCode?.trim()?.takeIf { CustomerCodeUtils.isValidCustomerCode(it) }
            }
            var updated = 0
            needsCode.chunked(200).forEach { chunk ->
                db.runBatch { batch ->
                    chunk.forEach { cust ->
                        val newCode = CustomerCodeUtils.generateRandomCode(usedCodes)
                        usedCodes.add(newCode)
                        batch.update(
                            db.collection("customers").document(cust.id),
                            mapOf(
                                "customerCode" to newCode,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.set(
                            db.collection("customer_codes").document(newCode),
                            mapOf(
                                "uid" to cust.id,
                                "code" to newCode,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        updated++
                    }
                }.await()
            }
            if (updated > 0) {
                logAudit(
                    action = "CUSTOMER_CODES_BACKFILLED",
                    entityType = "customer",
                    entityId = "batch",
                    summary = "Assigned unique User IDs to $updated legacy customer(s)"
                )
            }
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "customers")
            Result.failure(e)
        }
    }

    suspend fun saveMenuItemAdmin(
        existingId: String?,
        mealType: String,
        itemName: String,
        itemNameBn: String,
        quantityLabel: String,
        active: Boolean
    ): Result<Unit> {
        val col = db.collection("menus")
        val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        return try {
            requireAdminUid()
            require(itemName.trim().isNotEmpty()) { "Item name required" }
            if (existingId.isNullOrBlank()) {
                val item = DailyMenuItem(
                    mealType = mealType,
                    itemName = itemName.trim(),
                    itemNameBn = itemNameBn.trim().ifEmpty { itemName.trim() },
                    quantityLabel = quantityLabel.trim().ifEmpty { "Standard" },
                    active = active
                )
                docRef.set(item.toCreateMap()).await()
            } else {
                docRef.update(
                    mapOf(
                        "mealType" to mealType,
                        "itemName" to itemName.trim(),
                        "itemNameBn" to itemNameBn.trim().ifEmpty { itemName.trim() },
                        "quantityLabel" to quantityLabel.trim().ifEmpty { "Standard" },
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMenuItemAdmin(menuId: String): Result<Unit> {
        val docRef = db.collection("menus").document(menuId)
        return try {
            requireAdminUid()
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveExtraFoodItemAdmin(
        existingId: String?,
        name: String,
        nameBn: String,
        category: String,
        pricePoisha: Long,
        active: Boolean
    ): Result<Unit> {
        val col = db.collection("extra_food_items")
        val docRef = if (existingId.isNullOrBlank()) col.document() else col.document(existingId)
        return try {
            requireAdminUid()
            require(name.trim().isNotEmpty()) { "Food name required" }
            require(pricePoisha >= 100L) { "Minimum price is ৳1" }
            if (existingId.isNullOrBlank()) {
                val item = ExtraFoodItem(
                    name = name.trim(),
                    nameBn = nameBn.trim().ifEmpty { name.trim() },
                    category = category,
                    pricePoisha = pricePoisha,
                    active = active
                )
                docRef.set(item.toCreateMap()).await()
                logAudit("EXTRA_ITEM_CREATED", "extra_food_item", docRef.id, "Created ${item.name} (${BillingCalculator.formatBdt(pricePoisha)})")
            } else {
                docRef.update(
                    mapOf(
                        "name" to name.trim(),
                        "nameBn" to nameBn.trim().ifEmpty { name.trim() },
                        "category" to category,
                        "pricePoisha" to pricePoisha,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logAudit("EXTRA_ITEM_UPDATED", "extra_food_item", existingId, "Updated $name to ${BillingCalculator.formatBdt(pricePoisha)}")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addManualExtraFoodBatchAdmin(
        customer: CustomerProfile,
        items: List<ExtraFoodDraftItem>,
        mealType: String,
        entryDate: String,
        note: String?,
        submissionToken: String
    ): Result<Unit> {
        val cleanToken = submissionToken
            .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            .take(60)
            .ifBlank { System.currentTimeMillis().toString() }
        val firstDocRef = db.collection("extra_food_entries").document("admin_extra_${cleanToken}_0")
        return try {
            requireAdminUid()
            require(customer.status != "closed") { "Membership is closed for ${customer.fullName}." }
            require(items.isNotEmpty()) { "Add at least one food item." }
            require(BillingCalculator.isValidIsoDate(entryDate)) { "Select a valid date (YYYY-MM-DD)" }
            require(mealType in listOf("breakfast", "lunch", "dinner")) { "Select a valid meal type" }

            // Idempotency guard for retries / double taps
            if (firstDocRef.get().await().exists() ||
                db.collection("extra_food_entries").document("admin_extra_$cleanToken").get().await().exists()
            ) {
                return Result.success(Unit)
            }

            val billingMonth = entryDate.substring(0, 7)
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(250)

            db.runBatch { batch ->
                items.forEachIndexed { idx, draft ->
                    val cleanName = draft.foodName.trim()
                    require(cleanName.length in 1..80) { "Food item name is required (max 80 chars)" }
                    require(draft.quantity in 1L..50L) { "Quantity must be between 1 and 50" }
                    require(draft.unitPricePoisha in 100L..10_000_000L) { "Unit price must be at least ৳1" }
                    val docRef = db.collection("extra_food_entries").document("admin_extra_${cleanToken}_$idx")
                    val effectiveSource = if (draft.foodItemId == "manual_admin_entry" || draft.foodItemId.isNullOrBlank()) "admin_manual" else draft.source
                    val entry = ExtraFoodEntry(
                        userId = customer.userId,
                        customerId = customer.id,
                        customerName = customer.fullName,
                        billingMonth = billingMonth,
                        entryDate = entryDate,
                        mealType = mealType,
                        foodItemId = draft.foodItemId?.trim()?.takeIf { it.isNotEmpty() } ?: "manual_admin_entry",
                        foodName = cleanName,
                        quantity = draft.quantity,
                        unitPricePoisha = draft.unitPricePoisha,
                        totalPricePoisha = draft.totalPricePoisha,
                        status = "approved",
                        note = cleanNote,
                        submissionGroupId = cleanToken,
                        source = effectiveSource,
                        creatorRole = "admin"
                    )
                    batch.set(docRef, entry.toCreateMap())
                }
            }.await()
            upsertRecentCustomItemsForCustomer(db, customer.userId.ifBlank { customer.id }, items, mealType = mealType)

            val grandTotalPoisha = items.sumOf { it.totalPricePoisha }
            val summaryText = items.joinToString(", ") { "${it.foodName.trim()} ×${it.quantity}" }
            val formattedEntryDate = BillingCalculator.formatDisplayDate(entryDate)
            logAudit(
                action = "EXTRA_FOOD_ADMIN_ADDED",
                entityType = "extra_food_entry",
                entityId = cleanToken,
                summary = "Admin added ${items.size} item(s) [$summaryText] totaling ${BillingCalculator.formatBdt(grandTotalPoisha)} on $formattedEntryDate ($mealType) for ${customer.fullName}",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Extra Food Added",
                titleBn = "অতিরিক্ত খাবার যোগ করা হয়েছে",
                message = "$summaryText (${BillingCalculator.formatBdt(grandTotalPoisha)}) was added for $formattedEntryDate (${MessLabels.mealType(mealType, false)}).",
                messageBn = "$formattedEntryDate তারিখে ${MessLabels.mealType(mealType, true)} বেলায় $summaryText (${BillingCalculator.formatBdt(grandTotalPoisha)}) যোগ করা হয়েছে।",
                category = "extra_food"
            )
            refreshUnlockedBill(customer.id, billingMonth)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, firstDocRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteExtraFoodEntryAdmin(entry: ExtraFoodEntry): Result<Unit> {
        val docRef = db.collection("extra_food_entries").document(entry.id)
        return try {
            requireAdminUid()
            docRef.update(
                mapOf(
                    "status" to "deleted",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val formattedDate = BillingCalculator.formatDisplayDate(entry.entryDate)
            logAudit(
                action = "EXTRA_FOOD_DELETED",
                entityType = "extra_food_entry",
                entityId = entry.id,
                summary = "Admin deleted extra food entry: ${entry.foodName} ×${entry.quantity} (${BillingCalculator.formatBdt(entry.totalPricePoisha)}) on $formattedDate for ${entry.customerName}",
                customerId = entry.customerId
            )
            refreshUnlockedBill(entry.customerId, entry.billingMonth)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun reviewExtraFoodEntryAdmin(
        entry: ExtraFoodEntry,
        newQuantity: Long,
        newStatus: String,
        note: String?,
        newFoodName: String = entry.foodName,
        newMealType: String = entry.mealType,
        newEntryDate: String = entry.entryDate,
        newUnitPricePoisha: Long = entry.unitPricePoisha
    ): Result<Unit> {
        val docRef = db.collection("extra_food_entries").document(entry.id)
        return try {
            requireAdminUid()
            val cleanName = newFoodName.trim()
            require(cleanName.length in 1..80) { "Food item name is required" }
            require(BillingCalculator.isValidIsoDate(newEntryDate)) { "Invalid date" }
            require(newMealType in listOf("breakfast", "lunch", "dinner")) { "Invalid meal type" }
            require(newQuantity in 1L..50L) { "Quantity must be between 1 and 50" }
            require(newUnitPricePoisha in 0L..10_000_000L) { "Invalid unit price" }
            require(newStatus in listOf("pending", "approved", "recorded", "corrected", "rejected", "deleted")) { "Invalid status" }

            val newBillingMonth = newEntryDate.substring(0, 7)
            val newTotal = newUnitPricePoisha * newQuantity
            val updates = mutableMapOf<String, Any>(
                "foodName" to cleanName,
                "mealType" to newMealType,
                "entryDate" to newEntryDate,
                "billingMonth" to newBillingMonth,
                "quantity" to newQuantity,
                "unitPricePoisha" to newUnitPricePoisha,
                "totalPricePoisha" to newTotal,
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            note?.trim()?.takeIf { it.isNotEmpty() }?.take(250)?.let { updates["note"] = it }
            docRef.update(updates).await()
            val formattedDate = BillingCalculator.formatDisplayDate(newEntryDate)
            logAudit(
                action = "EXTRA_FOOD_${newStatus.uppercase()}",
                entityType = "extra_food_entry",
                entityId = entry.id,
                summary = "${entry.customerName}: $cleanName ×$newQuantity (${BillingCalculator.formatBdt(newTotal)}) on $formattedDate -> $newStatus",
                customerId = entry.customerId
            )
            if (newStatus != entry.status) {
                sendCustomerNotification(
                    userId = entry.userId,
                    title = "Extra Food ${MessLabels.status(newStatus, false)}",
                    titleBn = "অতিরিক্ত খাবার: ${MessLabels.status(newStatus, true)}",
                    message = "$cleanName ×$newQuantity (${BillingCalculator.formatBdt(newTotal)}) on $formattedDate was marked ${MessLabels.status(newStatus, false)}.",
                    messageBn = "$formattedDate তারিখের $cleanName ×$newQuantity (${BillingCalculator.formatBdt(newTotal)}) ${MessLabels.status(newStatus, true)} হিসেবে নির্ধারণ করা হয়েছে।",
                    category = "extra_food"
                )
            }
            refreshUnlockedBill(entry.customerId, entry.billingMonth)
            if (newBillingMonth != entry.billingMonth) {
                refreshUnlockedBill(entry.customerId, newBillingMonth)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun reviewAbsenceRequestAdmin(
        request: AbsenceRequest,
        approve: Boolean,
        settings: MessSettings,
        customerPackagePricePoisha: Long,
        mealsPerDay: Int,
        fixedAbsenceDeductionPerDayPoisha: Long? = null
    ): Result<Unit> {
        val docRef = db.collection("absence_requests").document(request.id)
        return try {
            val adminUid = requireAdminUid()
            val deduction = if (approve) {
                BillingCalculator.calculateAbsenceDeductionPoisha(
                    packagePricePoisha = customerPackagePricePoisha,
                    daysInMonth = settings.defaultDaysInMonth.toInt(),
                    mealsPerDay = mealsPerDay,
                    absenceType = request.absenceType,
                    daysCount = request.daysCount.toInt(),
                    mealsSkippedCount = request.mealsSkippedCount.toInt(),
                    fixedAbsenceDeductionPerDayPoisha = fixedAbsenceDeductionPerDayPoisha
                )
            } else {
                0L
            }
            val newStatus = if (approve) "approved" else "rejected"
            docRef.update(
                mapOf(
                    "deductionPoisha" to deduction,
                    "status" to newStatus,
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val allAbsences = db.collection("absence_requests")
                .whereEqualTo("customerId", request.customerId)
                .get().await()
                .toObjects(AbsenceRequest::class.java)
            val breakdown = BillingCalculator.calculateMonthlyAbsenceBreakdown(
                absenceRequests = allAbsences,
                billingMonth = request.billingMonth,
                packagePricePoisha = customerPackagePricePoisha,
                daysInMonthBase = settings.defaultDaysInMonth.toInt(),
                mealsPerDay = mealsPerDay,
                absenceMode = settings.absenceMode,
                fixedAbsenceDeductionPerDayPoisha = fixedAbsenceDeductionPerDayPoisha
            )

            val formattedStart = BillingCalculator.formatDisplayDate(request.startDate)
            val formattedEnd = BillingCalculator.formatDisplayDate(request.endDate)
            logAudit(
                action = "ABSENCE_${newStatus.uppercase()}",
                entityType = "absence_request",
                entityId = request.id,
                summary = "${request.customerName} ($formattedStart..$formattedEnd): $newStatus; month total=${breakdown.totalApprovedAbsenceDays}d, eligible=${breakdown.eligibleAbsenceDays}d (max 5), month deduction=${BillingCalculator.formatBdt(breakdown.deductionPoisha)}",
                customerId = request.customerId
            )
            sendCustomerNotification(
                userId = request.userId,
                title = if (approve) "Absence Approved" else "Absence Rejected",
                titleBn = if (approve) "অনুপস্থিতি অনুমোদিত" else "অনুপস্থিতি বাতিল",
                message = if (approve) {
                    "Your absence ($formattedStart to $formattedEnd) was approved. Monthly eligible days: ${breakdown.eligibleAbsenceDays}/${BillingCalculator.MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH}."
                } else {
                    "Your absence request ($formattedStart to $formattedEnd) was declined."
                },
                messageBn = if (approve) {
                    "আপনার অনুপস্থিতি ($formattedStart থেকে $formattedEnd) অনুমোদিত হয়েছে। মাসের সর্বোচ্চ ৫ দিনের মধ্যে ${breakdown.eligibleAbsenceDays} দিন অনুমোদিত।"
                } else {
                    "আপনার অনুপস্থিতির আবেদন ($formattedStart থেকে $formattedEnd) বাতিল করা হয়েছে।"
                },
                category = "absence"
            )
            refreshUnlockedBill(request.customerId, request.billingMonth)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitAbsenceOnBehalfAdmin(
        customer: CustomerProfile,
        startDate: String,
        endDate: String,
        daysCount: Long,
        absenceType: String,
        mealsSkippedCount: Long,
        reason: String?,
        settings: MessSettings,
        mealsPerDay: Int
    ): Result<Unit> {
        val docRef = db.collection("absence_requests").document()
        return try {
            val adminUid = requireAdminUid()
            require(customer.status != "closed") { "Membership is closed for ${customer.fullName}." }
            require(BillingCalculator.isValidIsoDate(startDate) && BillingCalculator.isValidIsoDate(endDate)) {
                "Invalid date (YYYY-MM-DD)"
            }
            require(daysCount in 1L..31L) { "Days must be between 1 and 31" }
            require(mealsSkippedCount in 1L..93L) { "Meals skipped must be between 1 and 93" }
            require(absenceType in listOf("full_day", "meal_wise")) { "Invalid absence type" }

            val billingMonth = startDate.substring(0, 7)
            val deduction = BillingCalculator.calculateAbsenceDeductionPoisha(
                packagePricePoisha = customer.packagePricePoisha,
                daysInMonth = settings.defaultDaysInMonth.toInt(),
                mealsPerDay = mealsPerDay,
                absenceType = absenceType,
                daysCount = daysCount.toInt(),
                mealsSkippedCount = mealsSkippedCount.toInt(),
                fixedAbsenceDeductionPerDayPoisha = customer.absenceDeductionPerDayPoisha
            )
            val request = AbsenceRequest(
                userId = customer.userId,
                customerId = customer.id,
                customerName = customer.fullName,
                billingMonth = billingMonth,
                startDate = startDate,
                endDate = endDate,
                daysCount = daysCount,
                absenceType = absenceType,
                mealsSkippedCount = mealsSkippedCount,
                reason = reason?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                deductionPoisha = deduction,
                status = "approved",
                reviewedBy = adminUid
            )
            docRef.set(request.toCreateMap()).await()

            val allAbsences = db.collection("absence_requests")
                .whereEqualTo("customerId", customer.id)
                .get().await()
                .toObjects(AbsenceRequest::class.java)
            val breakdown = BillingCalculator.calculateMonthlyAbsenceBreakdown(
                absenceRequests = allAbsences,
                billingMonth = billingMonth,
                packagePricePoisha = customer.packagePricePoisha,
                daysInMonthBase = settings.defaultDaysInMonth.toInt(),
                mealsPerDay = mealsPerDay,
                absenceMode = settings.absenceMode,
                fixedAbsenceDeductionPerDayPoisha = customer.absenceDeductionPerDayPoisha
            )

            val formattedStart = BillingCalculator.formatDisplayDate(startDate)
            val formattedEnd = BillingCalculator.formatDisplayDate(endDate)
            logAudit(
                action = "ABSENCE_ADMIN_RECORDED",
                entityType = "absence_request",
                entityId = docRef.id,
                summary = "Recorded & approved absence ($formattedStart -> $formattedEnd) for ${customer.fullName}; month eligible=${breakdown.eligibleAbsenceDays}/5d",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Absence Recorded",
                titleBn = "অনুপস্থিতি সমন্বয় যোগ হয়েছে",
                message = "Absence ($formattedStart to $formattedEnd) recorded (${breakdown.eligibleAbsenceDays}/5 eligible days).",
                messageBn = "$formattedStart থেকে $formattedEnd অনুপস্থিতি যোগ হয়েছে (${breakdown.eligibleAbsenceDays}/৫ দিন)।",
                category = "absence"
            )
            refreshUnlockedBill(customer.id, billingMonth)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateAbsenceRequestAdmin(
        existing: AbsenceRequest,
        startDate: String,
        endDate: String,
        daysCount: Long,
        absenceType: String,
        mealsSkippedCount: Long,
        reason: String?,
        status: String,
        settings: MessSettings,
        customerPackagePricePoisha: Long,
        mealsPerDay: Int,
        fixedAbsenceDeductionPerDayPoisha: Long? = null
    ): Result<Unit> {
        val docRef = db.collection("absence_requests").document(existing.id)
        return try {
            val adminUid = requireAdminUid()
            require(BillingCalculator.isValidIsoDate(startDate) && BillingCalculator.isValidIsoDate(endDate)) {
                "Invalid date (YYYY-MM-DD)"
            }
            require(daysCount in 1L..31L) { "Days must be between 1 and 31" }
            require(mealsSkippedCount in 1L..93L) { "Meals skipped must be between 1 and 93" }
            require(absenceType in listOf("full_day", "meal_wise")) { "Invalid absence type" }
            require(status in listOf("pending", "approved", "rejected")) { "Invalid status" }

            val newBillingMonth = startDate.substring(0, 7)
            val deduction = if (status == "approved") {
                BillingCalculator.calculateAbsenceDeductionPoisha(
                    packagePricePoisha = customerPackagePricePoisha,
                    daysInMonth = settings.defaultDaysInMonth.toInt(),
                    mealsPerDay = mealsPerDay,
                    absenceType = absenceType,
                    daysCount = daysCount.toInt(),
                    mealsSkippedCount = mealsSkippedCount.toInt(),
                    fixedAbsenceDeductionPerDayPoisha = fixedAbsenceDeductionPerDayPoisha
                )
            } else {
                0L
            }

            val updates = mutableMapOf<String, Any>(
                "billingMonth" to newBillingMonth,
                "startDate" to startDate,
                "endDate" to endDate,
                "daysCount" to daysCount,
                "absenceType" to absenceType,
                "mealsSkippedCount" to mealsSkippedCount,
                "reason" to (reason?.trim()?.take(300) ?: ""),
                "deductionPoisha" to deduction,
                "status" to status,
                "reviewedBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()

            val formattedStart = BillingCalculator.formatDisplayDate(startDate)
            val formattedEnd = BillingCalculator.formatDisplayDate(endDate)
            logAudit(
                action = "ABSENCE_UPDATED",
                entityType = "absence_request",
                entityId = existing.id,
                summary = "Updated absence for ${existing.customerName} ($formattedStart -> $formattedEnd): status=$status, days=$daysCount, deduction=${BillingCalculator.formatBdt(deduction)}",
                customerId = existing.customerId
            )

            refreshUnlockedBill(existing.customerId, newBillingMonth)
            if (existing.billingMonth.isNotBlank() && existing.billingMonth != newBillingMonth) {
                refreshUnlockedBill(existing.customerId, existing.billingMonth)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordDirectPaymentAdmin(
        customer: CustomerProfile,
        billingMonth: String,
        amountPoisha: Long,
        paymentMethod: String,
        paymentType: String,
        transactionRef: String?,
        paymentDate: String,
        notes: String?,
        senderNumber: String? = null,
        senderAccount: String? = null
    ): Result<Unit> {
        val docRef = db.collection("payments").document()
        return try {
            val adminUid = requireAdminUid()
            require(amountPoisha >= 100L) { "Payment must be at least ৳1" }
            require(BillingCalculator.isValidIsoDate(paymentDate)) { "Invalid payment date" }
            val normalizedMethod = paymentMethod.trim().lowercase()
            val spec = MessLabels.paymentSenderSpec(normalizedMethod)
            val resolvedSenderNumber = if (spec.requiresSender && !spec.isBankAccount) {
                (senderNumber ?: transactionRef)?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
            } else {
                null
            }
            val resolvedSenderAccount = if (spec.requiresSender && spec.isBankAccount) {
                (senderAccount ?: transactionRef)?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
            } else {
                null
            }
            val senderToValidate = if (spec.isBankAccount) resolvedSenderAccount.orEmpty() else resolvedSenderNumber.orEmpty()
            require(!spec.requiresSender || MessLabels.isValidPaymentSender(normalizedMethod, senderToValidate)) {
                spec.validationErrorEn
            }
            val legacyTxRef = if (!spec.requiresSender) {
                transactionRef?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
            } else {
                (resolvedSenderAccount ?: resolvedSenderNumber)?.take(120)
            }
            val payment = PaymentRecord(
                userId = customer.userId,
                customerId = customer.id,
                customerName = customer.fullName,
                billingMonth = billingMonth,
                amountPoisha = amountPoisha,
                paymentMethod = normalizedMethod,
                paymentType = paymentType,
                transactionRef = legacyTxRef,
                senderNumber = resolvedSenderNumber,
                senderAccount = resolvedSenderAccount,
                paymentDate = paymentDate,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() },
                status = "verified",
                verifiedBy = adminUid
            )
            docRef.set(payment.toCreateMap()).await()
            logAudit(
                action = "PAYMENT_RECORDED",
                entityType = "payment",
                entityId = docRef.id,
                summary = "Recorded ${BillingCalculator.formatBdt(amountPoisha)} ($paymentMethod, $paymentType) for ${customer.fullName} ($billingMonth)",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Payment Verified",
                titleBn = "পেমেন্ট যাচাইকৃত",
                message = "${BillingCalculator.formatBdt(amountPoisha)} payment verified for $billingMonth.",
                messageBn = "$billingMonth মাসের ${BillingCalculator.formatBdt(amountPoisha)} পেমেন্ট নিশ্চিত করা হয়েছে।",
                category = "payment"
            )
            refreshUnlockedBill(customer.id, billingMonth)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun verifyOrRejectPaymentAdmin(payment: PaymentRecord, verify: Boolean): Result<Unit> {
        val docRef = db.collection("payments").document(payment.id)
        return try {
            val adminUid = requireAdminUid()
            val newStatus = if (verify) "verified" else "rejected"
            val isAdditionalDeposit = payment.paymentType.equals("security_deposit", ignoreCase = true) &&
                payment.id.startsWith("dep_add_")

            if (verify && isAdditionalDeposit) {
                val custRef = db.collection("customers").document(payment.customerId)
                val depRef = db.collection("security_deposits").document(payment.customerId)
                db.runTransaction { tx ->
                    val paySnap = tx.get(docRef)
                    val currentStatus = paySnap.getString("status").orEmpty()
                    if (currentStatus == "verified") return@runTransaction
                    val custSnap = tx.get(custRef)
                    val depSnap = tx.get(depRef)
                    val currentDep = depSnap.getLong("originalAmountPoisha")
                        ?: custSnap.getLong("securityDepositPoisha")
                        ?: custSnap.getLong("initialAdvanceAmountPoisha")
                        ?: 0L
                    val currentRefunded = depSnap.getLong("refundedAmountPoisha")
                        ?: custSnap.getLong("securityDepositRefundedPoisha")
                        ?: 0L
                    val currentRemaining = (currentDep - currentRefunded).coerceAtLeast(0L)
                    val updatedOriginal = currentDep + payment.amountPoisha
                    val updatedRemaining = (updatedOriginal - currentRefunded).coerceAtLeast(0L)
                    val updatedStatus = when {
                        updatedRemaining <= 0L -> "refunded"
                        currentRemaining == 0L -> "held"
                        currentRefunded > 0L -> "partially_refunded"
                        else -> "held"
                    }

                    tx.update(
                        docRef,
                        mapOf(
                            "status" to "verified",
                            "verifiedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (depSnap.exists()) {
                        tx.update(
                            depRef,
                            mapOf(
                                "originalAmountPoisha" to updatedOriginal,
                                "remainingAmountPoisha" to updatedRemaining,
                                "depositDate" to payment.paymentDate,
                                "status" to updatedStatus,
                                "approvalStatus" to "approved",
                                "reviewedBy" to adminUid,
                                "reviewedAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        val depRecord = SecurityDeposit(
                            userId = payment.userId,
                            customerId = payment.customerId,
                            customerName = payment.customerName,
                            originalAmountPoisha = updatedOriginal,
                            refundedAmountPoisha = currentRefunded,
                            remainingAmountPoisha = updatedRemaining,
                            depositDate = payment.paymentDate,
                            mealStartingDate = custSnap.getString("mealStartingDate") ?: payment.paymentDate,
                            paymentMethod = payment.paymentMethod,
                            senderNumber = payment.senderNumber,
                            senderAccount = payment.senderAccount,
                            status = updatedStatus,
                            approvalStatus = "approved",
                            reviewedBy = adminUid
                        )
                        tx.set(depRef, depRecord.toCreateMap())
                    }
                    if (custSnap.exists()) {
                        tx.update(
                            custRef,
                            mapOf(
                                "securityDepositPoisha" to updatedOriginal,
                                "securityDepositDate" to payment.paymentDate,
                                "securityDepositStatus" to updatedStatus,
                                "depositRequestStatus" to "approved",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            } else {
                docRef.update(
                    mapOf(
                        "status" to newStatus,
                        "verifiedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            logAudit(
                action = if (isAdditionalDeposit) "ADDITIONAL_DEPOSIT_${newStatus.uppercase()}" else "PAYMENT_${newStatus.uppercase()}",
                entityType = "payment",
                entityId = payment.id,
                summary = "${payment.customerName}: ${BillingCalculator.formatBdt(payment.amountPoisha)} -> $newStatus",
                customerId = payment.customerId
            )
            sendCustomerNotification(
                userId = payment.userId,
                title = when {
                    isAdditionalDeposit && verify -> "Additional Deposit Approved"
                    isAdditionalDeposit && !verify -> "Additional Deposit Rejected"
                    verify -> "Payment Verified"
                    else -> "Payment Rejected"
                },
                titleBn = when {
                    isAdditionalDeposit && verify -> "অতিরিক্ত জামানত অনুমোদিত হয়েছে"
                    isAdditionalDeposit && !verify -> "অতিরিক্ত জামানত বাতিল হয়েছে"
                    verify -> "পেমেন্ট নিশ্চিত হয়েছে"
                    else -> "পেমেন্ট বাতিল হয়েছে"
                },
                message = "${BillingCalculator.formatBdt(payment.amountPoisha)} (${payment.billingMonth}) was $newStatus.",
                messageBn = "${payment.billingMonth} এর ${BillingCalculator.formatBdt(payment.amountPoisha)} পেমেন্ট $newStatus হয়েছে।",
                category = if (isAdditionalDeposit) "deposit" else "payment"
            )
            if (!isAdditionalDeposit) {
                refreshUnlockedBill(payment.customerId, payment.billingMonth)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun addSecurityDepositAdmin(
        customer: CustomerProfile,
        amountPoisha: Long,
        paymentMethod: String,
        senderOrAccount: String?,
        paymentDate: String,
        notes: String?
    ): Result<Unit> {
        val token = UUID.randomUUID().toString().replace("-", "").take(20)
        val paymentId = "dep_add_admin_${customer.id}_$token"
        val payRef = db.collection("payments").document(paymentId)
        val custRef = db.collection("customers").document(customer.id)
        val depRef = db.collection("security_deposits").document(customer.id)
        return try {
            val adminUid = requireAdminUid()
            require(amountPoisha in 100L..100_000_000L) { "Amount must be at least ৳1." }
            require(BillingCalculator.isValidIsoDate(paymentDate)) { "Invalid date format (YYYY-MM-DD)." }
            val normalizedMethod = paymentMethod.trim().lowercase()
            require(normalizedMethod in setOf("cash", "bkash", "nagad", "rocket", "bank_transfer", "other")) {
                "Invalid payment method."
            }
            val cleanSender = senderOrAccount?.trim()?.takeIf { it.isNotEmpty() }
            if (MessLabels.paymentSenderSpec(normalizedMethod).requiresSender) {
                require(MessLabels.isValidPaymentSender(normalizedMethod, cleanSender.orEmpty())) {
                    "Enter a valid sender number or account."
                }
            }
            val resolvedSenderNumber = if (normalizedMethod in setOf("bkash", "nagad", "rocket")) cleanSender?.take(60) else null
            val resolvedSenderAccount = if (normalizedMethod == "bank_transfer") cleanSender?.take(100) else null
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            db.runTransaction { tx ->
                val custSnap = tx.get(custRef)
                val depSnap = tx.get(depRef)
                val currentOriginal = depSnap.getLong("originalAmountPoisha")
                    ?: custSnap.getLong("securityDepositPoisha")
                    ?: custSnap.getLong("initialAdvanceAmountPoisha")
                    ?: 0L
                val currentRefunded = depSnap.getLong("refundedAmountPoisha")
                    ?: custSnap.getLong("securityDepositRefundedPoisha")
                    ?: 0L
                val currentRemaining = (currentOriginal - currentRefunded).coerceAtLeast(0L)
                val updatedOriginal = currentOriginal + amountPoisha
                val updatedRemaining = (updatedOriginal - currentRefunded).coerceAtLeast(0L)
                val updatedStatus = when {
                    updatedRemaining <= 0L -> "refunded"
                    currentRemaining == 0L -> "held"
                    currentRefunded > 0L -> "partially_refunded"
                    else -> "held"
                }

                val payment = PaymentRecord(
                    userId = customer.userId,
                    customerId = customer.id,
                    customerName = customer.fullName.trim().ifBlank { "Member" }.take(100),
                    billingMonth = paymentDate.take(7),
                    amountPoisha = amountPoisha,
                    paymentMethod = normalizedMethod,
                    paymentType = "security_deposit",
                    senderNumber = resolvedSenderNumber,
                    senderAccount = resolvedSenderAccount,
                    paymentDate = paymentDate,
                    notes = cleanNotes,
                    status = "verified",
                    verifiedBy = adminUid
                )
                tx.set(payRef, payment.toCreateMap())
                if (depSnap.exists()) {
                    tx.update(
                        depRef,
                        mapOf(
                            "originalAmountPoisha" to updatedOriginal,
                            "remainingAmountPoisha" to updatedRemaining,
                            "depositDate" to paymentDate,
                            "status" to updatedStatus,
                            "approvalStatus" to "approved",
                            "reviewedBy" to adminUid,
                            "reviewedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val dep = SecurityDeposit(
                        userId = customer.userId,
                        customerId = customer.id,
                        customerName = customer.fullName,
                        originalAmountPoisha = updatedOriginal,
                        refundedAmountPoisha = currentRefunded,
                        remainingAmountPoisha = updatedRemaining,
                        depositDate = paymentDate,
                        mealStartingDate = customer.mealStartingDate.ifBlank { paymentDate },
                        paymentMethod = normalizedMethod,
                        senderNumber = resolvedSenderNumber,
                        senderAccount = resolvedSenderAccount,
                        status = updatedStatus,
                        notes = cleanNotes,
                        approvalStatus = "approved",
                        reviewedBy = adminUid
                    )
                    tx.set(depRef, dep.toCreateMap())
                }
                if (custSnap.exists()) {
                    tx.update(
                        custRef,
                        mapOf(
                            "securityDepositPoisha" to updatedOriginal,
                            "securityDepositDate" to paymentDate,
                            "securityDepositStatus" to updatedStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            logAudit(
                action = "ADDITIONAL_DEPOSIT_ADDED",
                entityType = "security_deposit",
                entityId = paymentId,
                summary = "Admin added deposit ${BillingCalculator.formatBdt(amountPoisha)} for ${customer.fullName} ($normalizedMethod)",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Security Deposit Added",
                titleBn = "নতুন জামানত যোগ হয়েছে",
                message = "Admin recorded an additional deposit of ${BillingCalculator.formatBdt(amountPoisha)} on ${BillingCalculator.formatDisplayDate(paymentDate)}.",
                messageBn = "অ্যাডমিন ${BillingCalculator.formatDisplayDate(paymentDate)} তারিখে ${BillingCalculator.formatBdt(amountPoisha)} অতিরিক্ত জামানত যোগ করেছেন।",
                category = "deposit"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, payRef.path)
            Result.failure(e)
        }
    }

    suspend fun updatePaymentAdmin(
        payment: PaymentRecord,
        amountPoisha: Long,
        paymentDate: String,
        billingMonth: String,
        paymentMethod: String,
        paymentType: String,
        senderOrAccount: String?,
        notes: String?,
        status: String
    ): Result<Unit> {
        val docRef = db.collection("payments").document(payment.id)
        return try {
            val adminUid = requireAdminUid()
            require(payment.id.isNotBlank()) { "Payment ID missing." }
            require(amountPoisha in 100L..100_000_000L) { "Amount must be at least ৳1." }
            require(BillingCalculator.isValidIsoDate(paymentDate)) { "Invalid date format (YYYY-MM-DD)." }
            require(BillingCalculator.isValidBillingMonth(billingMonth)) { "Invalid billing month." }
            val normalizedMethod = paymentMethod.trim().lowercase()
            require(normalizedMethod in setOf("cash", "bkash", "nagad", "rocket", "bank_transfer", "other")) {
                "Invalid payment method."
            }
            val normalizedType = paymentType.trim().lowercase()
            require(normalizedType in setOf("advance", "partial", "full", "security_deposit")) {
                "Invalid payment type."
            }
            val normalizedStatus = status.trim().lowercase()
            require(normalizedStatus in setOf("pending", "verified", "rejected")) {
                "Invalid payment status."
            }
            val cleanSender = senderOrAccount?.trim()?.takeIf { it.isNotEmpty() }
            if (MessLabels.paymentSenderSpec(normalizedMethod).requiresSender && !cleanSender.isNullOrBlank()) {
                require(MessLabels.isValidPaymentSender(normalizedMethod, cleanSender)) {
                    "Enter a valid sender number or account."
                }
            }
            val resolvedSenderNumber = if (normalizedMethod in setOf("bkash", "nagad", "rocket")) cleanSender?.take(60) else null
            val resolvedSenderAccount = if (normalizedMethod == "bank_transfer") cleanSender?.take(100) else null
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)

            val wasVerifiedDeposit = payment.paymentType.equals("security_deposit", ignoreCase = true) &&
                payment.status.equals("verified", ignoreCase = true)
            val isVerifiedDeposit = normalizedType == "security_deposit" && normalizedStatus == "verified"

            val deltaDeposit = when {
                wasVerifiedDeposit && isVerifiedDeposit -> amountPoisha - payment.amountPoisha
                !wasVerifiedDeposit && isVerifiedDeposit -> amountPoisha
                wasVerifiedDeposit && !isVerifiedDeposit -> -payment.amountPoisha
                else -> 0L
            }

            if (deltaDeposit != 0L && payment.customerId.isNotBlank()) {
                val custRef = db.collection("customers").document(payment.customerId)
                val depRef = db.collection("security_deposits").document(payment.customerId)
                db.runTransaction { tx ->
                    val custSnap = tx.get(custRef)
                    val depSnap = tx.get(depRef)
                    tx.update(
                        docRef,
                        mapOf(
                            "amountPoisha" to amountPoisha,
                            "paymentDate" to paymentDate,
                            "billingMonth" to billingMonth,
                            "paymentMethod" to normalizedMethod,
                            "paymentType" to normalizedType,
                            "senderNumber" to (resolvedSenderNumber ?: FieldValue.delete()),
                            "senderAccount" to (resolvedSenderAccount ?: FieldValue.delete()),
                            "notes" to (cleanNotes ?: FieldValue.delete()),
                            "status" to normalizedStatus,
                            "verifiedBy" to adminUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val currentOriginal = depSnap.getLong("originalAmountPoisha")
                        ?: custSnap.getLong("securityDepositPoisha")
                        ?: 0L
                    val currentRefunded = depSnap.getLong("refundedAmountPoisha")
                        ?: custSnap.getLong("securityDepositRefundedPoisha")
                        ?: 0L
                    val updatedOriginal = (currentOriginal + deltaDeposit).coerceAtLeast(0L)
                    val updatedRemaining = (updatedOriginal - currentRefunded).coerceAtLeast(0L)
                    val updatedDepStatus = if (updatedRemaining > 0L) {
                        if (currentRefunded > 0L) "partially_refunded" else "held"
                    } else "refunded"
                    if (depSnap.exists()) {
                        tx.update(
                            depRef,
                            mapOf(
                                "originalAmountPoisha" to updatedOriginal,
                                "remainingAmountPoisha" to updatedRemaining,
                                "status" to updatedDepStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    if (custSnap.exists()) {
                        tx.update(
                            custRef,
                            mapOf(
                                "securityDepositPoisha" to updatedOriginal,
                                "securityDepositStatus" to updatedDepStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }.await()
            } else {
                docRef.update(
                    mapOf(
                        "amountPoisha" to amountPoisha,
                        "paymentDate" to paymentDate,
                        "billingMonth" to billingMonth,
                        "paymentMethod" to normalizedMethod,
                        "paymentType" to normalizedType,
                        "senderNumber" to (resolvedSenderNumber ?: FieldValue.delete()),
                        "senderAccount" to (resolvedSenderAccount ?: FieldValue.delete()),
                        "notes" to (cleanNotes ?: FieldValue.delete()),
                        "status" to normalizedStatus,
                        "verifiedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            logAudit(
                action = "PAYMENT_UPDATED",
                entityType = "payment",
                entityId = payment.id,
                summary = "Updated payment for ${payment.customerName}: ${BillingCalculator.formatBdt(amountPoisha)} ($normalizedMethod, $normalizedType, $normalizedStatus)",
                customerId = payment.customerId
            )
            if (payment.billingMonth.isNotBlank()) {
                refreshUnlockedBill(payment.customerId, payment.billingMonth)
            }
            if (billingMonth != payment.billingMonth) {
                refreshUnlockedBill(payment.customerId, billingMonth)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun reviewNameChangeRequestAdmin(
        request: NameChangeRequest,
        approve: Boolean,
        rejectionReason: String? = null
    ): Result<Unit> {
        val reqRef = db.collection("name_change_requests").document(request.id)
        val custRef = db.collection("customers").document(request.customerId)
        val userRef = db.collection("users").document(request.userId)
        return try {
            val adminUid = requireAdminUid()
            require(request.id.isNotBlank()) { "Request not found." }
            val newStatus = if (approve) "approved" else "rejected"
            val cleanReason = rejectionReason?.trim()?.takeIf { it.isNotEmpty() }?.take(250)

            val normalizedNewPhone = if (approve && request.hasPhoneChange()) {
                val rawNew = request.requestedPhone.orEmpty().trim()
                PhoneUtils.formatBangladeshPhoneNumber(rawNew)
                    ?: PhoneUtils.formatToE164("+880", rawNew, false).getOrElse {
                        throw IllegalArgumentException("Requested phone number format is invalid.")
                    }
            } else null

            val newPhoneDigits = normalizedNewPhone?.let { PhoneUtils.normalizeToDigits(it) }

            if (approve && normalizedNewPhone != null && newPhoneDigits != null) {
                // Pre-transaction check across active customers and users to prevent duplicate phone ownership
                val matchingCustomers = db.collection("customers")
                    .whereEqualTo("phone", normalizedNewPhone)
                    .get().await()
                val conflictCustomer = matchingCustomers.documents.firstOrNull { doc ->
                    doc.id != request.customerId &&
                        doc.getString("userId") != request.userId &&
                        doc.getString("status") != "closed"
                }
                if (conflictCustomer != null) {
                    throw IllegalStateException("This phone number is already registered to another active member.")
                }

                val matchingUsers = db.collection("users")
                    .whereEqualTo("phone", normalizedNewPhone)
                    .get().await()
                val conflictUser = matchingUsers.documents.firstOrNull { doc ->
                    doc.id != request.userId &&
                        doc.getString("userId") != request.userId &&
                        doc.getString("status") != "closed"
                }
                if (conflictUser != null) {
                    throw IllegalStateException("This phone number is already registered to another active account.")
                }
            }

            db.runTransaction { tx ->
                // 1. All reads before any writes
                val custSnap = if (approve && request.customerId.isNotBlank()) tx.get(custRef) else null
                val userSnap = if (approve && request.userId.isNotBlank()) tx.get(userRef) else null

                val oldPhoneRaw = if (approve && normalizedNewPhone != null) {
                    listOf(
                        custSnap?.getString("phone"),
                        userSnap?.getString("phone"),
                        request.currentPhone
                    ).firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
                } else ""
                val oldNormalizedPhone = if (oldPhoneRaw.isNotBlank()) {
                    PhoneUtils.formatBangladeshPhoneNumber(oldPhoneRaw)
                        ?: PhoneUtils.formatToE164("+880", oldPhoneRaw, false).getOrNull()
                        ?: oldPhoneRaw
                } else ""
                val oldPhoneDigits = PhoneUtils.normalizeToDigits(oldNormalizedPhone)

                val newIndexRef = if (approve && newPhoneDigits != null && newPhoneDigits.length in 8..15) {
                    db.collection("phone_index").document(newPhoneDigits)
                } else null
                val oldIndexRef = if (approve && oldPhoneDigits.length in 8..15 && oldPhoneDigits != newPhoneDigits) {
                    db.collection("phone_index").document(oldPhoneDigits)
                } else null

                val newIndexSnap = newIndexRef?.let { tx.get(it) }
                val oldIndexSnap = oldIndexRef?.let { tx.get(it) }

                if (newIndexSnap != null && newIndexSnap.exists()) {
                    val ownerUid = newIndexSnap.getString("uid")
                    val isActive = newIndexSnap.getBoolean("active") != false
                    if (isActive && !ownerUid.isNullOrBlank() && ownerUid != request.userId) {
                        throw IllegalStateException("This phone number is already registered to another account.")
                    }
                }

                // 2. All writes
                val updates = mutableMapOf<String, Any>(
                    "status" to newStatus,
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!approve && cleanReason != null) {
                    updates["rejectionReason"] = cleanReason
                }
                tx.update(reqRef, updates)
                if (approve) {
                    val profileUpdates = mutableMapOf<String, Any>(
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (request.hasNameChange()) {
                        profileUpdates["fullName"] = request.requestedName.trim().take(100)
                    }
                    if (normalizedNewPhone != null) {
                        profileUpdates["phone"] = normalizedNewPhone.take(30)
                    }
                    if (profileUpdates.size > 1) {
                        if (custSnap != null && custSnap.exists()) {
                            tx.update(custRef, profileUpdates)
                        }
                        if (userSnap != null && userSnap.exists()) {
                            tx.update(userRef, profileUpdates)
                        }
                    }

                    if (newIndexRef != null && normalizedNewPhone != null) {
                        val hasVerifiedRealEmail = !userSnap?.getString("email").isNullOrBlank() ||
                            !custSnap?.getString("email").isNullOrBlank()
                        val resolvedAuthEmail = oldIndexSnap?.getString("authEmail")
                            ?.trim()
                            ?.takeIf { PhoneUtils.isInternalPhoneEmail(it) }
                            ?: newIndexSnap?.getString("authEmail")
                                ?.trim()
                                ?.takeIf {
                                    PhoneUtils.isInternalPhoneEmail(it) &&
                                        newIndexSnap.getString("uid") == request.userId
                                }
                            ?: if (!hasVerifiedRealEmail && oldPhoneDigits.length in 8..15) {
                                PhoneUtils.phoneToInternalEmail(oldNormalizedPhone)
                            } else null

                        val newIndexMap = mutableMapOf<String, Any>(
                            "uid" to request.userId,
                            "phone" to normalizedNewPhone,
                            "active" to true,
                            "createdAt" to (newIndexSnap?.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (resolvedAuthEmail != null) {
                            newIndexMap["authEmail"] = resolvedAuthEmail
                        }
                        tx.set(newIndexRef, newIndexMap)

                        if (oldIndexRef != null) {
                            val tombstoneMap = mutableMapOf<String, Any>(
                                "uid" to request.userId,
                                "phone" to oldNormalizedPhone.ifBlank { "+$oldPhoneDigits" },
                                "active" to false,
                                "createdAt" to (oldIndexSnap?.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            tx.set(oldIndexRef, tombstoneMap)
                        }
                    }
                }
            }.await()

            val changeParts = buildList {
                if (request.hasNameChange()) add("Name: ${request.currentName} -> ${request.requestedName}")
                if (request.hasPhoneChange()) add("Phone: ${request.currentPhone.orEmpty().ifBlank { "—" }} -> ${normalizedNewPhone ?: request.requestedPhone.orEmpty()}")
            }.ifEmpty { listOf("${request.currentName} -> ${request.requestedName}") }
            val changeSummary = changeParts.joinToString(", ")

            val notifLabelEn = when (request.effectiveRequestType()) {
                "both" -> "Profile Update"
                "phone" -> "Phone Number Change"
                else -> "Name Change"
            }
            val notifLabelBn = when (request.effectiveRequestType()) {
                "both" -> "প্রোফাইল আপডেট"
                "phone" -> "মোবাইল নম্বর পরিবর্তন"
                else -> "নাম পরিবর্তন"
            }

            logAudit(
                action = "NAME_CHANGE_${newStatus.uppercase()}",
                entityType = "name_change_request",
                entityId = request.id,
                summary = "$changeSummary ($newStatus)",
                customerId = request.customerId
            )
            sendCustomerNotification(
                userId = request.userId,
                title = if (approve) "$notifLabelEn Approved" else "$notifLabelEn Rejected",
                titleBn = if (approve) "$notifLabelBn অনুমোদিত হয়েছে" else "$notifLabelBn বাতিল হয়েছে",
                message = if (approve) {
                    "Your profile update ($changeSummary) has been approved."
                } else {
                    "Your $notifLabelEn request ($changeSummary) was rejected${cleanReason?.let { ": $it" } ?: "."}"
                },
                messageBn = if (approve) {
                    "আপনার $notifLabelBn ($changeSummary) অনুমোদিত হয়েছে।"
                } else {
                    "আপনার $notifLabelBn অনুরোধ ($changeSummary) বাতিল হয়েছে${cleanReason?.let { ": $it" } ?: "।"}"
                },
                category = "customer"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun generateOrUpdateBillAdmin(
        customer: CustomerProfile,
        billingMonth: String,
        otherChargesPoisha: Long = 0L,
        lockBill: Boolean = false
    ): Result<Unit> {
        val canonicalBillId = "${customer.id}_${billingMonth}"
        var billRef = db.collection("billing_cycles").document(canonicalBillId)
        return try {
            requireAdminUid()
            val startMonth = BillingCalculator.effectiveStartMonth(customer)
            if (billingMonth < startMonth) {
                return Result.success(Unit)
            }
            if (customer.status == "closed" && BillingCalculator.isValidIsoDate(customer.leavingDate)) {
                val leavingMonth = customer.leavingDate.take(7)
                if (billingMonth > leavingMonth) {
                    return Result.success(Unit)
                }
            }

            val monthBills = db.collection("billing_cycles")
                .whereEqualTo("customerId", customer.id)
                .whereEqualTo("billingMonth", billingMonth)
                .get().await()
                .toObjects(BillingCycle::class.java)
            val existingBill = BillingCalculator.activeBillingCycleForMonth(customer, monthBills, billingMonth)
            if (existingBill != null) {
                billRef = db.collection("billing_cycles").document(existingBill.id)
                if (existingBill.locked && !lockBill) {
                    return Result.success(Unit)
                }
            } else {
                val canonicalSnap = billRef.get().await()
                if (canonicalSnap.exists()) {
                    // Preserve historical pre-reactivation locked/closure doc and create a new active doc for this cycle
                    billRef = db.collection("billing_cycles").document("${canonicalBillId}_r${System.currentTimeMillis()}")
                }
            }

            val settingsSnap = db.collection("settings").document("general").get().await()
            val settings = settingsSnap.toObject(MessSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: MessSettings()
            val pkgSnap = if (customer.packageId.isNotBlank()) {
                db.collection("packages").document(customer.packageId).get().await()
            } else null
            val mealsPerDay = (pkgSnap?.getLong("mealsPerDay") ?: 3L).toInt()

            val entriesSnap = db.collection("extra_food_entries")
                .whereEqualTo("customerId", customer.id)
                .get().await()
            val extraFoodEntries = entriesSnap.toObjects(ExtraFoodEntry::class.java)

            val dailyBillsSnap = db.collection("daily_bills")
                .whereEqualTo("customerId", customer.id)
                .get().await()
            val dailyBills = dailyBillsSnap.toObjects(DailyBill::class.java)

            val absenceSnap = db.collection("absence_requests")
                .whereEqualTo("customerId", customer.id)
                .get().await()
            val absenceRequests = absenceSnap.toObjects(AbsenceRequest::class.java)

            val paymentsSnap = db.collection("payments")
                .whereEqualTo("customerId", customer.id)
                .get().await()
            val payments = paymentsSnap.toObjects(PaymentRecord::class.java)

            val predictedType = BillingCalculator.effectiveBillingTypeForMonth(customer, billingMonth, existingBill)
            val isDailyMonth = predictedType == BillingType.DAILY_ITEMIZED
            val packagePriceSnapshot = if (isDailyMonth) (existingBill?.packagePricePoisha ?: 0L) else (existingBill?.packagePricePoisha ?: customer.packagePricePoisha)
            val packageIdSnapshot = if (isDailyMonth && packagePriceSnapshot == 0L) {
                ""
            } else {
                (existingBill?.packageId?.takeIf { it.isNotBlank() } ?: customer.packageId).ifBlank { "pkg_unassigned" }
            }
            val packageNameSnapshot = if (isDailyMonth && packagePriceSnapshot == 0L) {
                ""
            } else {
                (existingBill?.packageName?.takeIf { it.isNotBlank() } ?: customer.packageName).ifBlank { "No Package" }
            }

            val absenceDeductionPerDaySnapshot = if (isDailyMonth) {
                null
            } else {
                existingBill?.absenceDeductionPerDayPoisha ?: customer.absenceDeductionPerDayPoisha
            }

            val baseForSummary = (existingBill ?: BillingCycle()).copy(
                packageId = packageIdSnapshot,
                packageName = packageNameSnapshot,
                packagePricePoisha = packagePriceSnapshot,
                absenceDeductionPerDayPoisha = absenceDeductionPerDaySnapshot,
                otherChargesPoisha = otherChargesPoisha,
                creditsAppliedPoisha = existingBill?.creditsAppliedPoisha ?: 0L,
                billingType = predictedType.key,
                locked = false
            )
            val summary = BillingCalculator.computeCustomerMonthSummary(
                customer = customer,
                billingMonth = billingMonth,
                extraFoodEntries = extraFoodEntries,
                absenceRequests = absenceRequests,
                payments = payments,
                storedBill = baseForSummary,
                daysInMonthBase = settings.defaultDaysInMonth.toInt(),
                mealsPerDay = mealsPerDay,
                absenceMode = settings.absenceMode,
                dailyBills = dailyBills
            )

            val finalStatus = if (lockBill && summary.remainingDuePoisha > 0) "finalized" else summary.status
            val effectiveDivisor = (summary.daysInMonth ?: settings.defaultDaysInMonth.toInt()).toLong()
            val eligibleDaysLong = summary.eligibleBillingDays.toLong().coerceIn(0L, 31L)
            val totalApprovedAbsLong = summary.totalApprovedAbsenceDays.toLong().coerceIn(0L, 31L)
            val eligibleAbsLong = summary.eligibleAbsenceDays.toLong().coerceIn(0L, 5L)
            val nonDeductibleAbsLong = summary.nonDeductibleAbsenceDays.toLong().coerceIn(0L, 31L)

            if (existingBill == null) {
                val bill = BillingCycle(
                    userId = customer.userId,
                    customerId = customer.id,
                    customerName = customer.fullName,
                    billingMonth = billingMonth,
                    packageId = packageIdSnapshot,
                    packageName = packageNameSnapshot,
                    packagePricePoisha = packagePriceSnapshot,
                    absenceDeductionPerDayPoisha = absenceDeductionPerDaySnapshot,
                    absenceDeductionPoisha = summary.absenceDeductionPoisha,
                    extraFoodTotalPoisha = summary.approvedExtraFoodPoisha,
                    otherChargesPoisha = otherChargesPoisha,
                    creditsAppliedPoisha = summary.creditsAppliedPoisha,
                    finalBillPoisha = summary.totalBillPoisha,
                    totalPaidPoisha = summary.totalPaymentsReceivedPoisha,
                    remainingDuePoisha = summary.remainingDuePoisha,
                    advanceCreditPoisha = summary.advanceCreditPoisha,
                    status = finalStatus,
                    locked = lockBill,
                    serviceDays = eligibleDaysLong,
                    daysInMonth = effectiveDivisor,
                    totalApprovedAbsenceDays = totalApprovedAbsLong,
                    eligibleAbsenceDays = eligibleAbsLong,
                    nonDeductibleAbsenceDays = nonDeductibleAbsLong,
                    closureBill = false,
                    billingType = summary.billingType.key,
                    dailyBillsTotalPoisha = summary.dailyBillsPoisha
                )
                billRef.set(bill.toCreateMap()).await()
                val monthLabel = BillingCalculator.formatMonthLabel(billingMonth, false)
                val monthLabelBn = BillingCalculator.formatMonthLabel(billingMonth, true)
                sendCustomerNotification(
                    userId = customer.userId,
                    title = "Monthly Bill Updated",
                    titleBn = "মাসিক বিল হালনাগাদ হয়েছে",
                    message = "Your $monthLabel bill to date is ${BillingCalculator.formatBdt(summary.totalBillPoisha)}. Due: ${BillingCalculator.formatBdt(summary.remainingDuePoisha)}.",
                    messageBn = "$monthLabelBn মাসের বর্তমান বিল ${BillingCalculator.formatBdt(summary.totalBillPoisha)}। বকেয়া: ${BillingCalculator.formatBdt(summary.remainingDuePoisha)}।",
                    category = "bill"
                )
            } else {
                val updateMap = mutableMapOf<String, Any>(
                    "customerName" to customer.fullName,
                    "packageId" to packageIdSnapshot,
                    "packageName" to packageNameSnapshot,
                    "packagePricePoisha" to packagePriceSnapshot,
                    "absenceDeductionPoisha" to summary.absenceDeductionPoisha,
                    "extraFoodTotalPoisha" to summary.approvedExtraFoodPoisha,
                    "otherChargesPoisha" to otherChargesPoisha,
                    "creditsAppliedPoisha" to summary.creditsAppliedPoisha,
                    "finalBillPoisha" to summary.totalBillPoisha,
                    "totalPaidPoisha" to summary.totalPaymentsReceivedPoisha,
                    "remainingDuePoisha" to summary.remainingDuePoisha,
                    "advanceCreditPoisha" to summary.advanceCreditPoisha,
                    "status" to finalStatus,
                    "locked" to lockBill,
                    "serviceDays" to eligibleDaysLong,
                    "daysInMonth" to effectiveDivisor,
                    "totalApprovedAbsenceDays" to totalApprovedAbsLong,
                    "eligibleAbsenceDays" to eligibleAbsLong,
                    "nonDeductibleAbsenceDays" to nonDeductibleAbsLong,
                    "billingType" to summary.billingType.key,
                    "dailyBillsTotalPoisha" to summary.dailyBillsPoisha,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (absenceDeductionPerDaySnapshot != null) {
                    updateMap["absenceDeductionPerDayPoisha"] = absenceDeductionPerDaySnapshot
                }
                billRef.update(updateMap).await()
            }

            if (billingMonth == BillingCalculator.currentBillingMonth() &&
                summary.advanceCreditPoisha != customer.creditBalancePoisha
            ) {
                db.collection("customers").document(customer.id).update(
                    mapOf(
                        "creditBalancePoisha" to summary.advanceCreditPoisha,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, billRef.path)
            Result.failure(e)
        }
    }

    suspend fun closeMembershipAndFinalizeBillAdmin(
        customer: CustomerProfile,
        leavingDate: String,
        otherChargesPoisha: Long = 0L,
        creditsAppliedPoisha: Long = 0L,
        refundDepositNow: Boolean = false,
        depositRefundAmountPoisha: Long = 0L,
        depositRefundMethod: String = "cash",
        depositRefundRef: String? = null,
        depositRefundNotes: String? = null,
        idempotencyToken: String = System.currentTimeMillis().toString()
    ): Result<Unit> {
        val cleanToken = idempotencyToken.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            .take(60)
            .ifBlank { System.currentTimeMillis().toString() }
        val custRef = db.collection("customers").document(customer.id)
        return try {
            val adminUid = requireAdminUid()
            require(customer.status != "closed") { "Membership for ${customer.fullName} is already closed." }
            require(BillingCalculator.isValidIsoDate(leavingDate)) { "Select a valid leaving date (YYYY-MM-DD)." }
            val startDate = BillingCalculator.effectiveStartDate(customer)
            require(leavingDate >= startDate) { "Leaving date ($leavingDate) cannot be before meal/joining start ($startDate)." }
            require(otherChargesPoisha in 0L..100_000_000L) { "Invalid other charges" }
            require(creditsAppliedPoisha in 0L..100_000_000L) { "Invalid credit applied" }
            if (refundDepositNow && depositRefundAmountPoisha > 0L) {
                require(depositRefundAmountPoisha >= 100L) { "Refund amount must be at least ৳1" }
                require(depositRefundMethod in listOf("cash", "bkash", "nagad", "bank_transfer", "other")) {
                    "Invalid refund method"
                }
            }

            val leavingMonth = leavingDate.take(7)
            val canonicalBillId = "${customer.id}_$leavingMonth"
            val monthBills = db.collection("billing_cycles")
                .whereEqualTo("customerId", customer.id)
                .whereEqualTo("billingMonth", leavingMonth)
                .get().await()
                .toObjects(BillingCycle::class.java)
            val activeCycle = BillingCalculator.activeBillingCycleForMonth(customer, monthBills, leavingMonth)
            val canonicalRef = db.collection("billing_cycles").document(canonicalBillId)
            val billRef = when {
                activeCycle != null -> db.collection("billing_cycles").document(activeCycle.id)
                !canonicalRef.get().await().exists() -> canonicalRef
                else -> db.collection("billing_cycles").document("${canonicalBillId}_r${cleanToken.take(16)}")
            }
            val depositRef = db.collection("security_deposits").document(customer.id)
            val refundDocRef = db.collection("refunds").document("close_ref_$cleanToken")

            val settingsSnap = db.collection("settings").document("general").get().await()
            val settings = settingsSnap.toObject(MessSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: MessSettings()
            val pkgSnap = if (customer.packageId.isNotBlank()) {
                db.collection("packages").document(customer.packageId).get().await()
            } else null
            val mealsPerDay = (pkgSnap?.getLong("mealsPerDay") ?: 3L).toInt()

            val entries = db.collection("extra_food_entries")
                .whereEqualTo("customerId", customer.id)
                .get().await()
                .toObjects(ExtraFoodEntry::class.java)
            val dailyBills = db.collection("daily_bills")
                .whereEqualTo("customerId", customer.id)
                .get().await()
                .toObjects(DailyBill::class.java)
            val absences = db.collection("absence_requests")
                .whereEqualTo("customerId", customer.id)
                .get().await()
                .toObjects(AbsenceRequest::class.java)
            val payments = db.collection("payments")
                .whereEqualTo("customerId", customer.id)
                .get().await()
                .toObjects(PaymentRecord::class.java)

            val preview = BillingCalculator.computeClosurePreview(
                customer = customer,
                leavingDate = leavingDate,
                extraFoodEntries = entries,
                absenceRequests = absences,
                payments = payments,
                securityDeposit = null,
                storedBill = BillingCycle(
                    otherChargesPoisha = otherChargesPoisha,
                    creditsAppliedPoisha = creditsAppliedPoisha
                ),
                mealsPerDay = mealsPerDay,
                absenceMode = settings.absenceMode,
                dailyBills = dailyBills
            )

            db.runTransaction { tx ->
                val latestCustSnap = tx.get(custRef)
                val latestCust = latestCustSnap.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Customer record not found.")
                if (latestCust.status == "closed") {
                    throw IllegalStateException("Membership is already closed.")
                }

                val existingBillSnap = tx.get(billRef)
                val existingBill = existingBillSnap.toObject(BillingCycle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existingBill != null && (existingBill.locked || existingBill.closureBill)) {
                    throw IllegalStateException("Final bill for $leavingMonth is already locked.")
                }

                val depSnap = tx.get(depositRef)
                val existingDep = depSnap.toObject(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

                val finalStatus = if (preview.remainingDuePoisha > 0L) "finalized" else "paid"
                val isDailyClosure = preview.billingType == BillingType.DAILY_ITEMIZED
                val pkgIdSnapshot = if (isDailyClosure) "" else latestCust.packageId.ifBlank { "pkg_unassigned" }
                val pkgNameSnapshot = if (isDailyClosure) "" else latestCust.packageName.ifBlank { "No Package" }

                if (existingBill == null) {
                    val bill = BillingCycle(
                        userId = latestCust.userId,
                        customerId = latestCust.id,
                        customerName = latestCust.fullName,
                        billingMonth = leavingMonth,
                        packageId = pkgIdSnapshot,
                        packageName = pkgNameSnapshot,
                        packagePricePoisha = preview.proratedPackagePoisha,
                        absenceDeductionPerDayPoisha = if (isDailyClosure) null else latestCust.absenceDeductionPerDayPoisha,
                        absenceDeductionPoisha = preview.absenceDeductionPoisha,
                        extraFoodTotalPoisha = preview.approvedExtraFoodPoisha,
                        otherChargesPoisha = otherChargesPoisha,
                        creditsAppliedPoisha = creditsAppliedPoisha,
                        finalBillPoisha = preview.finalBillPoisha,
                        totalPaidPoisha = preview.verifiedPaidPoisha,
                        remainingDuePoisha = preview.remainingDuePoisha,
                        advanceCreditPoisha = preview.advanceCreditPoisha,
                        status = finalStatus,
                        locked = true,
                        serviceDays = preview.serviceDays.toLong(),
                        daysInMonth = preview.daysInMonth.toLong(),
                        totalApprovedAbsenceDays = preview.totalApprovedAbsenceDays.toLong(),
                        eligibleAbsenceDays = preview.eligibleAbsenceDays.toLong(),
                        nonDeductibleAbsenceDays = preview.nonDeductibleAbsenceDays.toLong(),
                        closureBill = true,
                        billingType = preview.billingType.key,
                        dailyBillsTotalPoisha = preview.dailyBillsPoisha
                    )
                    tx.set(billRef, bill.toCreateMap())
                } else {
                    val closeUpdates = mutableMapOf<String, Any>(
                        "customerName" to latestCust.fullName,
                        "packageId" to pkgIdSnapshot,
                        "packageName" to pkgNameSnapshot,
                        "packagePricePoisha" to preview.proratedPackagePoisha,
                        "absenceDeductionPoisha" to preview.absenceDeductionPoisha,
                        "extraFoodTotalPoisha" to preview.approvedExtraFoodPoisha,
                        "otherChargesPoisha" to otherChargesPoisha,
                        "creditsAppliedPoisha" to creditsAppliedPoisha,
                        "finalBillPoisha" to preview.finalBillPoisha,
                        "totalPaidPoisha" to preview.verifiedPaidPoisha,
                        "remainingDuePoisha" to preview.remainingDuePoisha,
                        "advanceCreditPoisha" to preview.advanceCreditPoisha,
                        "status" to finalStatus,
                        "locked" to true,
                        "serviceDays" to preview.serviceDays.toLong(),
                        "daysInMonth" to preview.daysInMonth.toLong(),
                        "totalApprovedAbsenceDays" to preview.totalApprovedAbsenceDays.toLong(),
                        "eligibleAbsenceDays" to preview.eligibleAbsenceDays.toLong(),
                        "nonDeductibleAbsenceDays" to preview.nonDeductibleAbsenceDays.toLong(),
                        "closureBill" to true,
                        "billingType" to preview.billingType.key,
                        "dailyBillsTotalPoisha" to preview.dailyBillsPoisha,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    val snapDed = if (isDailyClosure) null else (existingBill.absenceDeductionPerDayPoisha ?: latestCust.absenceDeductionPerDayPoisha)
                    if (snapDed != null) closeUpdates["absenceDeductionPerDayPoisha"] = snapDed
                    tx.update(billRef, closeUpdates)
                }

                val custUpdates = mutableMapOf<String, Any>(
                    "status" to "closed",
                    "leavingDate" to leavingDate,
                    "creditBalancePoisha" to preview.advanceCreditPoisha,
                    "updatedAt" to FieldValue.serverTimestamp()
                )

                if (refundDepositNow && depositRefundAmountPoisha > 0L) {
                    val origDep = existingDep?.originalAmountPoisha ?: latestCust.effectiveSecurityDepositPoisha()
                    val alreadyRefunded = existingDep?.refundedAmountPoisha ?: latestCust.securityDepositRefundedPoisha
                    val remainingDep = (origDep - alreadyRefunded).coerceAtLeast(0L)
                    if (depositRefundAmountPoisha > remainingDep) {
                        throw IllegalArgumentException(
                            "Deposit refund exceeds remaining balance (${BillingCalculator.formatBdt(remainingDep)})."
                        )
                    }
                    val newRefunded = alreadyRefunded + depositRefundAmountPoisha
                    val newRemaining = (origDep - newRefunded).coerceAtLeast(0L)
                    val newDepStatus = if (newRemaining == 0L) "refunded" else "partially_refunded"
                    val cleanRef = depositRefundRef?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
                    val cleanNotes = depositRefundNotes?.trim()?.takeIf { it.isNotEmpty() }?.take(300)
                        ?: "Security deposit refund on membership closure ($leavingDate)"

                    val refundRec = RefundRecord(
                        userId = latestCust.userId,
                        customerId = latestCust.id,
                        customerName = latestCust.fullName,
                        refundType = "security_deposit",
                        amountPoisha = depositRefundAmountPoisha,
                        refundMethod = depositRefundMethod,
                        transactionRef = cleanRef,
                        refundDate = leavingDate,
                        notes = cleanNotes,
                        processedBy = adminUid,
                        depositId = latestCust.id,
                        billingMonth = leavingMonth
                    )
                    tx.set(refundDocRef, refundRec.toCreateMap())

                    if (existingDep == null) {
                        val dep = SecurityDeposit(
                            userId = latestCust.userId,
                            customerId = latestCust.id,
                            customerName = latestCust.fullName,
                            originalAmountPoisha = origDep,
                            refundedAmountPoisha = newRefunded,
                            remainingAmountPoisha = newRemaining,
                            depositDate = latestCust.securityDepositDate.ifBlank { latestCust.joiningDate },
                            mealStartingDate = latestCust.mealStartingDate,
                            paymentMethod = "cash",
                            status = newDepStatus,
                            refundDate = leavingDate,
                            notes = "Refunded on closure"
                        )
                        tx.set(depositRef, dep.toCreateMap())
                    } else {
                        tx.update(
                            depositRef,
                            mapOf(
                                "refundedAmountPoisha" to newRefunded,
                                "remainingAmountPoisha" to newRemaining,
                                "status" to newDepStatus,
                                "refundDate" to leavingDate,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    custUpdates["securityDepositPoisha"] = origDep
                    custUpdates["securityDepositStatus"] = newDepStatus
                    custUpdates["securityDepositRefundedPoisha"] = newRefunded
                    custUpdates["securityDepositRefundDate"] = leavingDate
                }

                tx.update(custRef, custUpdates)
            }.await()

            if (customer.userId.isNotBlank() && !customer.userId.startsWith("managed_")) {
                val userRef = db.collection("users").document(customer.userId)
                if (userRef.get().await().exists()) {
                    userRef.update(
                        mapOf(
                            "status" to "closed",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val formattedLeaving = BillingCalculator.formatDisplayDate(leavingDate)
            logAudit(
                action = "MEMBERSHIP_CLOSED",
                entityType = "customer",
                entityId = customer.id,
                summary = "Closed membership for ${customer.fullName} (leaving $formattedLeaving, ${preview.serviceDays}/${preview.daysInMonth}d, final bill ${BillingCalculator.formatBdt(preview.finalBillPoisha)}, due ${BillingCalculator.formatBdt(preview.remainingDuePoisha)})",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Membership Closed & Final Bill Issued",
                titleBn = "সদস্যপদ বন্ধ ও চূড়ান্ত বিল তৈরি হয়েছে",
                message = "Your membership closed on $formattedLeaving (${preview.serviceDays}/${preview.daysInMonth} days). Final bill: ${BillingCalculator.formatBdt(preview.finalBillPoisha)}, Due: ${BillingCalculator.formatBdt(preview.remainingDuePoisha)}.",
                messageBn = "$formattedLeaving তারিখে আপনার সদস্যপদ বন্ধ করা হয়েছে (${preview.serviceDays}/${preview.daysInMonth} দিন)। চূড়ান্ত বিল: ${BillingCalculator.formatBdt(preview.finalBillPoisha)}, বকেয়া: ${BillingCalculator.formatBdt(preview.remainingDuePoisha)}।",
                category = "closure"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, custRef.path)
            Result.failure(e)
        }
    }

    suspend fun reactivateMembershipFreshStartAdmin(customer: CustomerProfile): Result<Unit> {
        val custRef = db.collection("customers").document(customer.id)
        return try {
            requireAdminUid()
            require(customer.status == "closed") {
                "Only closed memberships can be reactivated."
            }
            val today = BillingCalculator.todayDate()
            db.runTransaction { tx ->
                val snap = tx.get(custRef)
                val latest = snap.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Customer record not found.")
                if (latest.status != "closed") {
                    throw IllegalStateException("Membership is not closed.")
                }
                val resetUpdates = mutableMapOf<String, Any>(
                    "status" to CustomerStatus.PENDING.key,
                    "billingType" to "",
                    "billingTypeEffectiveDate" to "",
                    "packageId" to "",
                    "packageName" to "",
                    "packagePricePoisha" to 0L,
                    "joiningDate" to today,
                    "mealStartingDate" to "",
                    "leavingDate" to "",
                    "creditBalancePoisha" to 0L,
                    "initialAdvanceCompleted" to false,
                    "initialAdvanceAmountPoisha" to 0L,
                    "securityDepositPoisha" to 0L,
                    "securityDepositDate" to "",
                    "securityDepositStatus" to "held",
                    "securityDepositRefundedPoisha" to 0L,
                    "securityDepositRefundDate" to "",
                    "depositRequestStatus" to FieldValue.delete(),
                    "securityDepositReviewedBy" to FieldValue.delete(),
                    "securityDepositReviewedAt" to FieldValue.delete(),
                    "securityDepositRejectionReason" to FieldValue.delete(),
                    "packageEffectiveDate" to FieldValue.delete(),
                    "absenceDeductionPerDayPoisha" to FieldValue.delete(),
                    "mealsPerDay" to FieldValue.delete(),
                    "rejectionReasonCode" to FieldValue.delete(),
                    "rejectedByUid" to FieldValue.delete(),
                    "rejectedByName" to FieldValue.delete(),
                    "rejectedByPhone" to FieldValue.delete(),
                    "rejectedAt" to FieldValue.delete(),
                    "rejectionMessage" to FieldValue.delete(),
                    "reactivatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.update(custRef, resetUpdates)
            }.await()

            if (customer.userId.isNotBlank() && !customer.userId.startsWith("managed_")) {
                val userRef = db.collection("users").document(customer.userId)
                if (userRef.get().await().exists()) {
                    userRef.update(
                        mapOf(
                            "status" to CustomerStatus.PENDING.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            logAudit(
                action = "MEMBERSHIP_REACTIVATED",
                entityType = "customer",
                entityId = customer.id,
                summary = "Reactivated membership for ${customer.fullName} with fresh Day 1 onboarding (zero carryover, historical records preserved)",
                customerId = customer.id
            )
            sendCustomerNotification(
                userId = customer.userId,
                title = "Membership Reactivated — Setup Required",
                titleBn = "সদস্যপদ পুনরায় চালু হয়েছে — নতুন সেটআপ প্রয়োজন",
                message = "Your membership has been reactivated for a fresh start. Please choose your billing type, submit a new security deposit, and pick your meal start date.",
                messageBn = "আপনার সদস্যপদ নতুনভাবে চালু করা হয়েছে। অনুগ্রহ করে বিলিং ধরন নির্বাচন করুন, নতুন জামানত জমা দিন এবং খাবার শুরুর তারিখ নির্ধারণ করুন।",
                category = "customer"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, custRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateSettingsAdmin(
        messName: String,
        address: String,
        phone: String,
        absenceMode: String,
        defaultDaysInMonth: Long,
        contactOwnerName: String = "",
        selectedContactAdminUid: String = "",
        selectedContactAdminName: String = "",
        selectedContactAdminRole: String = "",
        selectedContactAdminPhone: String = ""
    ): Result<String> {
        val docRef = db.collection("settings").document("general")
        return try {
            requireAdminUid()
            val cleanMessName = messName.trim().take(100)
            val cleanAddress = address.trim().take(200)
            val cleanSelectedName = selectedContactAdminName.trim().take(100)
            val cleanSelectedPhone = selectedContactAdminPhone.trim().take(30)
            val cleanSelectedRole = selectedContactAdminRole.trim().take(40)
            val cleanSelectedUid = selectedContactAdminUid.trim().take(128)
            val effectivePhone = cleanSelectedPhone.ifBlank { phone.trim().take(30) }
            val effectiveOwnerName = cleanSelectedName.ifBlank { contactOwnerName.trim().take(100) }
            require(cleanMessName.isNotEmpty()) { "Mess name is required." }
            require(defaultDaysInMonth in 28L..31L) { "Days divisor must be between 28 and 31." }
            require(absenceMode in setOf("full_day", "meal_wise")) { "Invalid absence mode." }

            val snap = docRef.get().await()
            val previous = snap.toObject(MessSettings::class.java)
            val payload = MessSettings(
                messName = cleanMessName,
                address = cleanAddress,
                phone = effectivePhone,
                contactOwnerName = effectiveOwnerName,
                selectedContactAdminUid = cleanSelectedUid,
                selectedContactAdminName = cleanSelectedName,
                selectedContactAdminRole = cleanSelectedRole,
                selectedContactAdminPhone = cleanSelectedPhone,
                absenceMode = absenceMode,
                defaultDaysInMonth = defaultDaysInMonth
            ).toCreateMap()
            if (snap.exists()) {
                docRef.update(payload).await()
            } else {
                docRef.set(payload).await()
            }

            val changedParts = buildList {
                if (previous == null || previous.messName != cleanMessName) add("Mess Name")
                if (previous == null || previous.address != cleanAddress) add("Address")
                if (previous == null || previous.selectedContactAdminUid != cleanSelectedUid || previous.selectedContactAdminPhone != cleanSelectedPhone || previous.selectedContactAdminName != cleanSelectedName) {
                    val label = cleanSelectedName.ifBlank { effectiveOwnerName }
                    add(if (label.isNotBlank()) "Contact ($label)" else "Contact")
                }
                if (previous == null || previous.absenceMode != absenceMode) add("Absence Mode")
                if (previous == null || previous.defaultDaysInMonth != defaultDaysInMonth) add("Days Divisor ($defaultDaysInMonth)")
            }
            val summary = if (changedParts.isEmpty()) {
                "Settings verified and up to date."
            } else {
                "Saved: ${changedParts.joinToString(", ")}."
            }
            logAudit("SETTINGS_UPDATED", "settings", "general", summary)
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateContactAdminSettingAdmin(
        selectedContactAdminUid: String,
        selectedContactAdminName: String,
        selectedContactAdminRole: String,
        selectedContactAdminPhone: String
    ): Result<String> {
        val docRef = db.collection("settings").document("general")
        return try {
            requireAdminUid()
            val cleanUid = selectedContactAdminUid.trim().take(128)
            val cleanName = selectedContactAdminName.trim().take(100)
            val cleanRole = selectedContactAdminRole.trim().take(40)
            val cleanPhone = selectedContactAdminPhone.trim().take(30)
            require(cleanName.isNotEmpty()) { "Please select an admin contact." }

            val snap = docRef.get().await()
            if (snap.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "contactOwnerName" to cleanName,
                    "selectedContactAdminUid" to cleanUid,
                    "selectedContactAdminName" to cleanName,
                    "selectedContactAdminRole" to cleanRole,
                    "selectedContactAdminPhone" to cleanPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanPhone.isNotBlank()) {
                    updates["phone"] = cleanPhone
                }
                docRef.update(updates).await()
            } else {
                val payload = MessSettings(
                    phone = cleanPhone.ifBlank { "01700-000000" },
                    contactOwnerName = cleanName,
                    selectedContactAdminUid = cleanUid,
                    selectedContactAdminName = cleanName,
                    selectedContactAdminRole = cleanRole,
                    selectedContactAdminPhone = cleanPhone
                ).toCreateMap()
                docRef.set(payload).await()
            }

            val summary = "Dashboard contact updated to $cleanName."
            logAudit("SETTINGS_UPDATED", "settings", "general", summary)
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun savePaymentAccountsAdmin(
        config: PaymentAccountsConfig,
        isRootOwner: Boolean
    ): Result<Unit> {
        val docRef = db.collection("app_config").document("payment_accounts")
        return try {
            val adminUid = requireAdminUid()
            require(isRootOwner) { "Only the Root Owner can update payment receive accounts." }
            val bkash = config.bkashNumber.trim().take(30)
            val nagad = config.nagadNumber.trim().take(30)
            val rocket = config.rocketNumber.trim().take(30)
            if (bkash.isNotEmpty()) {
                require(MessLabels.isValidPaymentSender("bkash", bkash)) { "Enter a valid bKash number (8-15 digits)." }
            }
            if (nagad.isNotEmpty()) {
                require(MessLabels.isValidPaymentSender("nagad", nagad)) { "Enter a valid Nagad number (8-15 digits)." }
            }
            if (rocket.isNotEmpty()) {
                require(MessLabels.isValidPaymentSender("rocket", rocket)) { "Enter a valid Rocket number (8-15 digits)." }
            }
            val payload = config.copy(
                bkashNumber = bkash,
                nagadNumber = nagad,
                rocketNumber = rocket
            ).toCreateMap(adminUid)
            docRef.set(payload).await()
            logAudit("PAYMENT_ACCOUNTS_UPDATED", "app_config", "payment_accounts", "Owner updated payment receive accounts")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateOwnStaffProfileAdmin(
        fullName: String,
        personalPhone: String
    ): Result<Unit> {
        val uid = try {
            requireAdminUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(uid)
        return try {
            val cleanName = fullName.trim()
            require(cleanName.length in 1..100) { "Display name is required (max 100 characters)." }
            val rawPhone = personalPhone.trim()
            val normalizedPhone = if (rawPhone.isEmpty()) {
                ""
            } else {
                PhoneUtils.formatToE164("+880", rawPhone, false).getOrElse {
                    throw IllegalArgumentException("Enter a valid Bangladesh phone number (e.g. 01712345678).")
                }
            }
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "fullName" to cleanName,
                        "phone" to normalizedPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val base = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "fullName" to cleanName,
                    "phone" to normalizedPhone,
                    "role" to "admin",
                    "language" to "bn",
                    "status" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                auth.currentUser?.email?.takeIf { it.isNotBlank() }?.let { base["email"] = it }
                docRef.set(base).await()
            }
            logAudit("STAFF_PROFILE_UPDATED", "user", uid, "Updated own staff profile ($cleanName)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateOwnStaffProfilePhotoAdmin(
        profileImageUrl: String,
        profileImagePublicId: String
    ): Result<Unit> {
        val uid = try {
            requireAdminUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("users").document(uid)
        return try {
            val cleanUrl = profileImageUrl.trim()
            require(cleanUrl.startsWith("https://") && cleanUrl.length <= 1024) {
                "Invalid profile photo URL."
            }
            val cleanId = profileImagePublicId.trim().take(256)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "profileImageUrl" to cleanUrl,
                        "profileImagePublicId" to cleanId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val base = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "fullName" to actorName().take(100),
                    "profileImageUrl" to cleanUrl,
                    "profileImagePublicId" to cleanId,
                    "role" to "admin",
                    "language" to "en",
                    "status" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                auth.currentUser?.email?.takeIf { it.isNotBlank() }?.let { base["email"] = it }
                docRef.set(base).await()
            }
            logAudit("STAFF_PHOTO_UPDATED", "user", uid, "Updated own staff profile picture")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    private suspend fun refreshUnlockedBill(customerId: String, billingMonth: String) {
        try {
            val custSnap = db.collection("customers").document(customerId).get().await()
            val customer = custSnap.toObject(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return
            if (customer.status == "closed") return
            generateOrUpdateBillAdmin(customer, billingMonth)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun sendCustomerNotification(
        userId: String,
        title: String,
        titleBn: String,
        message: String,
        messageBn: String,
        category: String
    ) {
        if (userId.startsWith("managed_")) return
        try {
            val notif = AppNotification(
                userId = userId,
                targetRole = "customer",
                title = title,
                titleBn = titleBn,
                message = message,
                messageBn = messageBn,
                category = category,
                read = false
            )
            db.collection("notifications").document().set(notif.toCreateMap()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun logAudit(
        action: String,
        entityType: String,
        entityId: String,
        summary: String,
        customerId: String? = null
    ) {
        try {
            val uid = auth.currentUser?.uid ?: return
            val log = AuditLog(
                actorUid = uid,
                actorName = actorName(),
                action = action,
                entityType = entityType,
                entityId = entityId,
                customerId = customerId,
                summary = summary
            )
            db.collection("audit_logs").document().set(log.toCreateMap()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
