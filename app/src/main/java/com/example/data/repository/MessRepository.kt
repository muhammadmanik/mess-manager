package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AbsenceRequest
import com.example.data.model.AdminRegistrationPinConfig
import com.example.data.model.AdminRegistrationRequest
import com.example.data.model.AppNotification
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
import com.example.data.model.RecentCustomItem
import com.example.data.model.RefundRecord
import com.example.data.model.SecurityDeposit
import com.example.data.model.UserAccount
import com.example.data.model.buildRecentCustomItemId
import com.example.data.model.isCustomRecentSourceItem
import com.example.util.MessLabels
import com.example.util.BillingCalculator
import com.example.util.CustomerCodeUtils
import com.example.util.OperationType
import com.example.util.PhoneUtils
import com.example.util.handleFirestoreError
import com.example.util.tr
import com.example.data.remote.CloudinaryImageUploader
import com.example.data.remote.CloudinaryUploadResult
import com.example.data.remote.ProfileImageUploader
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.UUID

class MessRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val imageUploader: ProfileImageUploader = CloudinaryImageUploader()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val absenceSubmissionMutex = Mutex()

    companion object {
        const val OWNER_ADMIN_EMAIL = "mdmanikofficial0@gmail.com"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
    }

    fun isBootstrappedAdmin(user: FirebaseUser?): Boolean {
        return user != null && user.isEmailVerified && user.email == OWNER_ADMIN_EMAIL
    }

    suspend fun checkIsAdmin(user: FirebaseUser?): Boolean {
        if (user == null) return false
        if (isBootstrappedAdmin(user)) return true
        return try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun observeIsAdminRealtime(user: FirebaseUser): Flow<Boolean> = flow {
        if (isBootstrappedAdmin(user)) {
            emit(true)
            return@flow
        }
        emitAll(
            db.collection("admins").document(user.uid)
                .snapshots()
                .map { snap -> snap.exists() }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(false)
                }
        )
    }

    fun observeAdminRegistrationPinConfig(): Flow<AdminRegistrationPinConfig> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("app_config").document("admin_registration")
                .snapshots()
                .map { snap ->
                    snap.toObject(AdminRegistrationPinConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AdminRegistrationPinConfig()
                }
                .catch { error ->
                    logFlowError(error, OperationType.GET, "app_config/admin_registration", uid)
                    if (error is FirebaseFirestoreException && error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        emit(AdminRegistrationPinConfig())
                    } else {
                        throw error
                    }
                }
        )
    }

    suspend fun verifyAdminRegistrationPin(rawPin: String): Result<Boolean> {
        val cleanPin = rawPin.trim()
        if (!AdminRegistrationPinConfig.isValidPinFormat(cleanPin)) {
            return Result.failure(IllegalArgumentException("Enter a valid numeric PIN (4 to 12 digits)."))
        }
        return try {
            requireUserId()
            val snap = db.collection("app_config").document("admin_registration").get().await()
            val config = snap.toObject(AdminRegistrationPinConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (config == null || !config.isConfigured()) {
                return Result.failure(IllegalStateException("Admin registration PIN has not been configured by the Owner yet."))
            }
            val matched = AdminRegistrationPinConfig.matchesPin(cleanPin, config.pinHash)
            Result.success(matched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "app_config/admin_registration")
            Result.failure(e)
        }
    }

    fun observeOwnAdminRequest(uid: String): Flow<AdminRegistrationRequest?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            db.collection("admin_requests").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AdminRegistrationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    logFlowError(error, OperationType.GET, "admin_requests/$uid", uid)
                    emit(null)
                }
        )
    }

    suspend fun submitAdminRegistrationRequest(
        fullName: String,
        phone: String?,
        email: String?,
        profileImageBytes: ByteArray? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val reqRef = db.collection("admin_requests").document(uid)
        return try {
            val cleanName = fullName.trim().take(100)
            require(cleanName.isNotEmpty()) { "Full name is required." }
            val cleanPhone = phone?.trim()?.takeIf { it.isNotEmpty() }?.take(30)
            val cleanEmail = email?.trim()?.takeIf { it.isNotEmpty() && !PhoneUtils.isInternalPhoneEmail(it) }?.take(150)

            var uploadedUrl: String? = null
            var uploadedPublicId: String? = null
            if (profileImageBytes != null && profileImageBytes.isNotEmpty()) {
                val uploadRes = uploadProfileImageBytes(uid, profileImageBytes, onProgress)
                uploadedUrl = uploadRes.secureUrl
                uploadedPublicId = uploadRes.publicId
            }

            val existingSnap = reqRef.get().await()
            if (existingSnap.exists()) {
                val currentStatus = existingSnap.getString("status").orEmpty()
                if (currentStatus.equals(AdminRegistrationRequest.STATUS_PENDING, ignoreCase = true)) {
                    return Result.success(Unit)
                }
                if (currentStatus.equals(AdminRegistrationRequest.STATUS_APPROVED, ignoreCase = true)) {
                    return Result.success(Unit)
                }
                val updates = mutableMapOf<String, Any>(
                    "fullName" to cleanName,
                    "status" to AdminRegistrationRequest.STATUS_PENDING,
                    "reviewedBy" to FieldValue.delete(),
                    "reviewedAt" to FieldValue.delete(),
                    "rejectionReason" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail != null) updates["email"] = cleanEmail
                if (cleanPhone != null) updates["phone"] = cleanPhone
                if (uploadedUrl != null) updates["profileImageUrl"] = uploadedUrl
                if (uploadedPublicId != null) updates["profileImagePublicId"] = uploadedPublicId
                reqRef.update(updates).await()
            } else {
                val request = AdminRegistrationRequest(
                    id = uid,
                    userId = uid,
                    fullName = cleanName,
                    email = cleanEmail,
                    phone = cleanPhone,
                    profileImageUrl = uploadedUrl,
                    profileImagePublicId = uploadedPublicId,
                    status = AdminRegistrationRequest.STATUS_PENDING
                )
                reqRef.set(request.toCreateMap()).await()
            }

            val phoneDisplay = cleanPhone ?: "No phone"
            sendAdminNotification(
                title = "New Admin Approval Request",
                titleBn = "নতুন অ্যাডমিন অনুমোদনের আবেদন",
                message = "$cleanName ($phoneDisplay) requested Admin access via PIN verification.",
                messageBn = "$cleanName ($phoneDisplay) পিন যাচাইয়ের মাধ্যমে অ্যাডমিন অ্যাক্সেসের আবেদন করেছেন।",
                category = "customer",
                relatedCustomerId = uid,
                relatedCustomerName = cleanName,
                relatedCustomerPhone = cleanPhone,
                registrationTimeLabel = BillingCalculator.nowDisplayLabel()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun uploadOwnStaffProfilePhoto(
        profileImageBytes: ByteArray,
        onProgress: (Float) -> Unit = {}
    ): Result<CloudinaryUploadResult> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val uploadResult = uploadProfileImageBytes(uid, profileImageBytes, onProgress)
            Result.success(uploadResult)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ensureUserAndSeedDefaults(
        user: FirebaseUser,
        preferredFullName: String? = null,
        preferredPhone: String? = null
    ): Result<Boolean> {
        val path = "users/${user.uid}"
        return try {
            val admin = checkIsAdmin(user)
            val resolvedName = preferredFullName?.trim()?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: if (admin) "Mess Owner" else "New Member"
            val resolvedPhone = preferredPhone?.trim()?.takeIf { it.isNotBlank() }
                ?: PhoneUtils.extractPhoneFromInternalEmail(user.email)
                ?: user.phoneNumber?.takeIf { it.isNotBlank() }
            val resolvedVerifiedEmail = user.email?.takeIf {
                user.isEmailVerified && it.isNotBlank() && !PhoneUtils.isInternalPhoneEmail(it)
            }

            val userRef = db.collection("users").document(user.uid)
            val snap = userRef.get().await()
            if (!snap.exists()) {
                val account = UserAccount(
                    userId = user.uid,
                    fullName = resolvedName.take(100),
                    email = resolvedVerifiedEmail,
                    phone = resolvedPhone,
                    role = if (admin) "admin" else "customer",
                    language = if (admin) "en" else "bn",
                    status = if (admin) "active" else "pending"
                )
                userRef.set(account.toCreateMap()).await()
            } else {
                val updates = mutableMapOf<String, Any>()
                if (admin && snap.getString("role") != "admin") {
                    updates["role"] = "admin"
                    updates["status"] = "active"
                }
                if (preferredFullName?.isNotBlank() == true &&
                    (snap.getString("fullName") == "New Member" || snap.getString("fullName") == "Mess User")
                ) {
                    updates["fullName"] = preferredFullName.trim().take(100)
                }
                if (resolvedVerifiedEmail != null && snap.getString("email").isNullOrBlank()) {
                    updates["email"] = resolvedVerifiedEmail
                }
                if (!resolvedPhone.isNullOrBlank() && snap.getString("phone").isNullOrBlank()) {
                    updates["phone"] = resolvedPhone
                }
                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    userRef.update(updates).await()
                }
            }

            if (admin) {
                seedDefaultCatalogIfEmpty()
            } else {
                val custRef = db.collection("customers").document(user.uid)
                val custSnap = custRef.get().await()
                if (!custSnap.exists()) {
                    val regTimeLabel = BillingCalculator.nowDisplayLabel()
                    val allocatedCode = allocateUniqueCustomerCode(user.uid)
                    val customer = CustomerProfile(
                        userId = user.uid,
                        fullName = resolvedName.take(100),
                        phone = resolvedPhone ?: "",
                        email = resolvedVerifiedEmail,
                        customerCode = allocatedCode,
                        packageId = "",
                        packageName = "",
                        packagePricePoisha = 0L,
                        joiningDate = BillingCalculator.todayDate(),
                        mealStartingDate = "",
                        initialAdvanceAmountPoisha = 0L,
                        initialAdvanceCompleted = false,
                        securityDepositPoisha = 0L,
                        securityDepositDate = "",
                        securityDepositStatus = "held",
                        securityDepositRefundedPoisha = 0L,
                        securityDepositRefundDate = "",
                        status = "pending",
                        creditBalancePoisha = 0L
                    )
                    val codeRef = db.collection("customer_codes").document(allocatedCode)
                    try {
                        db.runBatch { batch ->
                            batch.set(custRef, customer.toCreateMap())
                            batch.set(
                                codeRef,
                                mapOf(
                                    "uid" to user.uid,
                                    "code" to allocatedCode,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }.await()
                    } catch (_: Exception) {
                        custRef.set(customer.toCreateMap()).await()
                    }
                    if (customer.phone.isNotBlank()) {
                        claimPhoneIndexBestEffort(
                            e164Phone = customer.phone,
                            uid = user.uid,
                            authEmail = user.email?.takeIf { PhoneUtils.isInternalPhoneEmail(it) }
                        )
                    }
                    val phoneDisplay = customer.phone.ifBlank { "No phone" }
                    sendAdminNotification(
                        title = "New Customer Pending Approval",
                        titleBn = "নতুন সদস্য অনুমোদনের অপেক্ষায়",
                        message = "${customer.fullName} ($phoneDisplay) registered at $regTimeLabel and is pending approval.",
                        messageBn = "${customer.fullName} ($phoneDisplay) $regTimeLabel-এ নিবন্ধন করেছেন এবং অনুমোদনের অপেক্ষায় আছেন।",
                        category = "customer",
                        relatedCustomerId = customer.userId,
                        relatedCustomerName = customer.fullName,
                        relatedCustomerPhone = customer.phone.takeIf { it.isNotBlank() },
                        registrationTimeLabel = regTimeLabel
                    )
                } else {
                    syncLinkedAuthProfile(user, preferredFullName, resolvedPhone)
                    val existingPhone = custSnap.getString("phone")?.trim().orEmpty()
                    if (existingPhone.isNotBlank()) {
                        claimPhoneIndexBestEffort(
                            e164Phone = existingPhone,
                            uid = user.uid,
                            authEmail = user.email?.takeIf { PhoneUtils.isInternalPhoneEmail(it) }
                        )
                    }
                }
            }
            Result.success(admin)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun allocateUniqueCustomerCode(uid: String): String {
        repeat(24) {
            val candidate = CustomerCodeUtils.generateRandomCode()
            try {
                val snap = db.collection("customer_codes").document(candidate).get().await()
                if (!snap.exists() || snap.getString("uid") == uid) {
                    return candidate
                }
            } catch (_: Exception) {
                return candidate
            }
        }
        return CustomerCodeUtils.generateRandomCode()
    }

    suspend fun syncLinkedAuthProfile(
        user: FirebaseUser,
        preferredFullName: String? = null,
        preferredPhone: String? = null
    ): Result<Unit> {
        val uid = user.uid
        return try {
            val resolvedPhone = preferredPhone?.trim()?.takeIf { it.isNotBlank() }
                ?: PhoneUtils.extractPhoneFromInternalEmail(user.email)
                ?: user.phoneNumber?.takeIf { it.isNotBlank() }
            val resolvedVerifiedEmail = user.email?.takeIf {
                user.isEmailVerified && it.isNotBlank() && !PhoneUtils.isInternalPhoneEmail(it)
            }

            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            if (userSnap.exists() && userSnap.getString("status") != "closed") {
                val userUpdates = mutableMapOf<String, Any>()
                if (resolvedVerifiedEmail != null && userSnap.getString("email").isNullOrBlank()) {
                    userUpdates["email"] = resolvedVerifiedEmail
                }
                if (!resolvedPhone.isNullOrBlank() && userSnap.getString("phone").isNullOrBlank()) {
                    userUpdates["phone"] = resolvedPhone
                }
                val newName = preferredFullName?.trim()?.takeIf { it.isNotBlank() }
                if (newName != null && (userSnap.getString("fullName") == "New Member" || userSnap.getString("fullName").isNullOrBlank())) {
                    userUpdates["fullName"] = newName.take(100)
                }
                if (userUpdates.isNotEmpty()) {
                    userUpdates["updatedAt"] = FieldValue.serverTimestamp()
                    userRef.update(userUpdates).await()
                }
            }

            val custRef = db.collection("customers").document(uid)
            val custSnap = custRef.get().await()
            if (custSnap.exists() && custSnap.getString("status") != "closed") {
                val custUpdates = mutableMapOf<String, Any>()
                if (resolvedVerifiedEmail != null && custSnap.getString("email").isNullOrBlank()) {
                    custUpdates["email"] = resolvedVerifiedEmail
                }
                if (!resolvedPhone.isNullOrBlank() && custSnap.getString("phone").isNullOrBlank()) {
                    custUpdates["phone"] = resolvedPhone
                }
                val newName = preferredFullName?.trim()?.takeIf { it.isNotBlank() }
                if (newName != null && (custSnap.getString("fullName") == "New Member" || custSnap.getString("fullName").isNullOrBlank())) {
                    custUpdates["fullName"] = newName.take(100)
                }
                if (custUpdates.isNotEmpty()) {
                    custUpdates["updatedAt"] = FieldValue.serverTimestamp()
                    custRef.update(custUpdates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "customers/$uid")
            Result.failure(e)
        }
    }

    suspend fun seedDefaultCatalogIfEmpty(): Result<Unit> {
        return try {
            val pkgSnap = db.collection("packages").limit(1).get().await()
            if (pkgSnap.isEmpty) {
                val pkg3 = MealPackage(
                    name = "3 Meals Per Day",
                    nameBn = "৩ বেলা (সকাল, দুপুর ও রাত)",
                    pricePoisha = 380000L,
                    mealsPerDay = 3L,
                    includedMeals = listOf("breakfast", "lunch", "dinner"),
                    description = "Breakfast (2 Parathas + Veg), Lunch (Rice + Fish), Dinner (Rice + Chicken)",
                    active = true
                )
                val pkg2 = MealPackage(
                    name = "2 Meals Per Day",
                    nameBn = "২ বেলা (দুপুর ও রাত)",
                    pricePoisha = 320000L,
                    mealsPerDay = 2L,
                    includedMeals = listOf("lunch", "dinner"),
                    description = "Lunch (Rice + Fish) and Dinner (Rice + 1 Piece Chicken)",
                    active = true
                )
                db.collection("packages").document("pkg_3_meals").set(pkg3.toCreateMap()).await()
                db.collection("packages").document("pkg_2_meals").set(pkg2.toCreateMap()).await()
            }

            val menuSnap = db.collection("menus").limit(1).get().await()
            if (menuSnap.isEmpty) {
                val defaultMenus = mapOf(
                    "menu_bf_paratha" to DailyMenuItem("breakfast", "breakfast", "Paratha", "পরোটা", "2 Pieces", true),
                    "menu_bf_veg" to DailyMenuItem("breakfast", "breakfast", "Mixed Vegetable", "সবজি ভাজি", "1 Bowl", true),
                    "menu_ln_rice" to DailyMenuItem("lunch", "lunch", "Steamed Rice", "সাদা ভাত", "Regular", true),
                    "menu_ln_fish" to DailyMenuItem("lunch", "lunch", "Fish Curry", "মাছের তরকারি", "1 Piece", true),
                    "menu_dn_rice" to DailyMenuItem("dinner", "dinner", "Steamed Rice", "সাদা ভাত", "Regular", true),
                    "menu_dn_chicken" to DailyMenuItem("dinner", "dinner", "Chicken Curry", "মুরগির মাংস", "1 Piece", true)
                )
                defaultMenus.forEach { (id, item) ->
                    db.collection("menus").document(id).set(item.toCreateMap()).await()
                }
            }

            val extraSnap = db.collection("extra_food_items").limit(1).get().await()
            if (extraSnap.isEmpty) {
                val defaultExtras = mapOf(
                    "extra_egg" to ExtraFoodItem("extra_egg", "Egg", "ডিম ভাজি/সিদ্ধ", "breakfast", 2000L, true),
                    "extra_paratha" to ExtraFoodItem("extra_paratha", "Extra Paratha", "অতিরিক্ত পরোটা", "breakfast", 1500L, true),
                    "extra_beef" to ExtraFoodItem("extra_beef", "Beef Curry", "গরুর মাংস", "lunch", 15000L, true),
                    "extra_kala_bhuna" to ExtraFoodItem("extra_kala_bhuna", "Chicken Kala Bhuna", "চিকেন কালা ভুনা", "lunch", 10000L, true),
                    "extra_fish" to ExtraFoodItem("extra_fish", "Extra Fish", "অতিরিক্ত মাছ", "dinner", 5000L, true)
                )
                defaultExtras.forEach { (id, item) ->
                    db.collection("extra_food_items").document(id).set(item.toCreateMap()).await()
                }
            }

            val settingsRef = db.collection("settings").document("general")
            if (!settingsRef.get().await().exists()) {
                settingsRef.set(MessSettings().toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "catalog_seed")
            Result.failure(e)
        }
    }

    fun observeUserAccount(uid: String): Flow<UserAccount?> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.GET, path, uid); throw error }
        )
    }

    fun observeCustomerByUserId(uid: String): Flow<CustomerProfile?> = flow {
        require(uid.isNotBlank())
        val path = "customers"
        emitAll(
            db.collection("customers")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    fun observeSecurityDepositsForUser(uid: String): Flow<List<SecurityDeposit>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("security_deposits")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "security_deposits", uid); throw error }
        )
    }

    fun observeRefundsForUser(uid: String): Flow<List<RefundRecord>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("refunds")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RefundRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.refundDate }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "refunds", uid); throw error }
        )
    }

    fun observeRecentCustomItems(customerUid: String): Flow<List<RecentCustomItem>> = flow {
        if (customerUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "customers/$customerUid/recentCustomItems"
        emitAll(
            db.collection("customers")
                .document(customerUid)
                .collection("recentCustomItems")
                .snapshots()
                .map { snap ->
                    snap.toObjects(RecentCustomItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastUsedAt?.seconds ?: it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, customerUid); throw error }
        )
    }

    fun observePackages(): Flow<List<MealPackage>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("packages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(MealPackage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.pricePoisha }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "packages", uid); throw error }
        )
    }

    fun observeMenus(): Flow<List<DailyMenuItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("menus")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DailyMenuItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "menus", uid); throw error }
        )
    }

    fun observeExtraFoodItems(): Flow<List<ExtraFoodItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("extra_food_items")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ExtraFoodItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "extra_food_items", uid); throw error }
        )
    }

    fun observeSettings(): Flow<MessSettings> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("settings").document("general")
                .snapshots()
                .map { snap ->
                    snap.toObject(MessSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: MessSettings()
                }
                .catch { error -> logFlowError(error, OperationType.GET, "settings/general", uid); throw error }
        )
    }

    fun observePaymentAccounts(): Flow<PaymentAccountsConfig> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("app_config").document("payment_accounts")
                .snapshots()
                .map { snap ->
                    snap.toObject(PaymentAccountsConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: PaymentAccountsConfig()
                }
                .catch { error ->
                    logFlowError(error, OperationType.GET, "app_config/payment_accounts", uid)
                    if (error is FirebaseFirestoreException && error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        emit(PaymentAccountsConfig())
                    } else {
                        throw error
                    }
                }
        )
    }

    fun observeExtraFoodEntriesForUser(uid: String): Flow<List<ExtraFoodEntry>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("extra_food_entries")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ExtraFoodEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.entryDate }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "extra_food_entries", uid); throw error }
        )
    }

    fun observeDailyBillsForUser(uid: String): Flow<List<DailyBill>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("daily_bills")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DailyBill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status != "deleted" }
                        .sortedWith(
                            compareByDescending<DailyBill> { it.billDate }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "daily_bills", uid); throw error }
        )
    }

    fun observeAbsenceRequestsForUser(uid: String): Flow<List<AbsenceRequest>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("absence_requests")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AbsenceRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.startDate }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "absence_requests", uid); throw error }
        )
    }

    fun observeNameChangeRequestsForUser(uid: String): Flow<List<NameChangeRequest>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("name_change_requests")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(NameChangeRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "name_change_requests", uid); throw error }
        )
    }

    fun observeBillingCyclesForUser(uid: String): Flow<List<BillingCycle>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("billing_cycles")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BillingCycle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.billingMonth }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "billing_cycles", uid); throw error }
        )
    }

    fun observePaymentsForUser(uid: String): Flow<List<PaymentRecord>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("payments")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.paymentDate }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "payments", uid); throw error }
        )
    }

    fun observeCustomerNotifications(uid: String): Flow<List<AppNotification>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("notifications")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, "notifications", uid); throw error }
        )
    }

    suspend fun updateLanguage(uid: String, language: String): Result<Unit> {
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid)
            db.collection("users").document(uid).update(
                mapOf(
                    "language" to language,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitExtraFoodBatch(
        customer: CustomerProfile,
        entryDate: String,
        mealType: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        submissionGroupId: String
    ): Result<Unit> {
        val cleanGroupId = submissionGroupId
            .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            .take(40)
            .ifBlank { System.currentTimeMillis().toString() }
        return try {
            val uid = requireUserId()
            require(customer.status == "active") { "Only active memberships can submit extra food requests." }
            require(!customer.isDailyItemized()) { "Daily Bill customers record meals via Daily Bills instead of Extra Food." }
            require(customer.userId == uid && customer.id == uid) { "Account mismatch." }
            require(items.isNotEmpty()) { "Select at least one food item." }
            require(BillingCalculator.isValidIsoDate(entryDate)) { "Invalid date format (YYYY-MM-DD)." }
            require(mealType in listOf("breakfast", "lunch", "dinner")) { "Select a valid meal type." }

            val docPrefix = "cust_${uid}_${cleanGroupId}"
            val firstDocRef = db.collection("extra_food_entries").document("${docPrefix}_0")
            if (firstDocRef.get().await().exists()) {
                return Result.success(Unit)
            }

            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(250)
            val billingMonth = entryDate.take(7)

            db.runBatch { batch ->
                items.forEachIndexed { idx, draft ->
                    val cleanFoodName = draft.foodName.trim().take(80)
                    require(cleanFoodName.isNotEmpty()) { "Food item name is required." }
                    require(draft.quantity in 1L..50L) { "Quantity must be between 1 and 50." }
                    require(draft.unitPricePoisha in 1L..10_000_000L) { "Invalid unit price (must be greater than ৳0)." }
                    val effectiveItemId = draft.foodItemId?.takeIf { it.isNotBlank() }?.let { raw ->
                        if (draft.source == "custom" && !raw.startsWith("custom_")) "custom_$raw" else raw
                    } ?: "custom_${cleanGroupId}_$idx"
                    val docRef = db.collection("extra_food_entries").document("${docPrefix}_$idx")
                    val entry = ExtraFoodEntry(
                        userId = customer.userId,
                        customerId = customer.id,
                        customerName = customer.fullName,
                        billingMonth = billingMonth,
                        entryDate = entryDate,
                        mealType = mealType,
                        foodItemId = effectiveItemId,
                        foodName = cleanFoodName,
                        quantity = draft.quantity,
                        unitPricePoisha = draft.unitPricePoisha,
                        totalPricePoisha = draft.totalPricePoisha,
                        status = "recorded",
                        note = cleanNote,
                        submissionGroupId = cleanGroupId,
                        source = draft.source,
                        creatorRole = "customer"
                    )
                    batch.set(docRef, entry.toCreateMap())
                }
            }.await()
            upsertRecentCustomItemsForCustomer(db, customer.userId, items, mealType)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "extra_food_entries")
            Result.failure(e)
        }
    }

    private suspend fun uploadProfileImageBytes(
        uid: String,
        imageBytes: ByteArray,
        onProgress: (Float) -> Unit = {}
    ): CloudinaryUploadResult {
        require(imageBytes.isNotEmpty() && imageBytes.size <= 4 * 1024 * 1024) {
            "Profile photo must be a valid image under 4 MB."
        }
        return imageUploader.uploadCustomerProfileImage(
            uid = uid,
            imageBytes = imageBytes,
            onProgress = onProgress
        )
    }

    suspend fun updateCustomerProfilePicture(
        customer: CustomerProfile,
        profileImageBytes: ByteArray,
        onProgress: (Float) -> Unit = {}
    ): Result<CloudinaryUploadResult> {
        val custRef = db.collection("customers").document(customer.id)
        return try {
            val uid = requireUserId()
            require(customer.userId == uid && customer.id == uid) { "Account mismatch." }
            require(customer.status != "closed") { "Closed memberships cannot edit profile photos." }
            val uploadResult = uploadProfileImageBytes(uid, profileImageBytes, onProgress)
            custRef.update(
                mapOf(
                    "profileImageUrl" to uploadResult.secureUrl,
                    "profileImagePublicId" to uploadResult.publicId,
                    "profileImageUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(uploadResult)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, custRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitInitialAdvanceSetup(
        customer: CustomerProfile,
        selectedPackage: MealPackage?,
        advanceAmountPoisha: Long,
        mealStartingDate: String,
        paymentMethod: String,
        transactionRef: String?,
        profileImageBytes: ByteArray,
        onProgress: (Float) -> Unit = {},
        senderNumber: String? = null,
        senderAccount: String? = null,
        chosenBillingType: BillingType? = null
    ): Result<Unit> {
        val custRef = db.collection("customers").document(customer.id)
        val depositRef = db.collection("security_deposits").document(customer.id)
        val initPaymentRef = db.collection("payments").document("dep_init_${customer.id}")
        return try {
            val uid = requireUserId()
            require(customer.userId == uid && customer.id == uid) { "Account mismatch." }
            require(customer.status != "closed") { "Membership is closed." }
            require(customer.initialAdvanceCompleted != true) { "Initial setup has already been completed." }
            require(profileImageBytes.isNotEmpty()) {
                "Please upload a profile picture before submitting."
            }
            val resolvedBillingType = chosenBillingType ?: customer.effectiveBillingType()
            val isDaily = resolvedBillingType == BillingType.DAILY_ITEMIZED
            if (!isDaily) {
                require(
                    selectedPackage != null &&
                        selectedPackage.id.isNotBlank() &&
                        selectedPackage.active &&
                        selectedPackage.name.isNotBlank() &&
                        selectedPackage.mealsPerDay in 1L..5L &&
                        selectedPackage.pricePoisha > 0L
                ) {
                    "Please select a valid active meal package."
                }
            }
            require(advanceAmountPoisha in 100L..100_000_000L) {
                "Please enter a valid security deposit amount (at least ৳1)."
            }
            require(BillingCalculator.isValidIsoDate(mealStartingDate)) {
                "Please select a valid meal starting date (YYYY-MM-DD)."
            }
            val normalizedMethod = paymentMethod.trim().lowercase().ifEmpty { "cash" }
            val senderSpec = MessLabels.paymentSenderSpec(normalizedMethod)
            val resolvedSenderNumber = if (senderSpec.requiresSender && !senderSpec.isBankAccount) {
                (senderNumber ?: transactionRef)?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
            } else null
            val resolvedSenderAccount = if (senderSpec.requiresSender && senderSpec.isBankAccount) {
                (senderAccount ?: transactionRef)?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
            } else null
            if (senderSpec.requiresSender) {
                val checkVal = resolvedSenderAccount ?: resolvedSenderNumber.orEmpty()
                require(MessLabels.isValidPaymentSender(normalizedMethod, checkVal)) {
                    senderSpec.validationErrorBn
                }
            }
            val uploadResult = uploadProfileImageBytes(uid, profileImageBytes, onProgress)

            val depositDate = BillingCalculator.todayDate()
            val cleanRef = (resolvedSenderAccount ?: resolvedSenderNumber ?: transactionRef)
                ?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
            val formattedMealStart = BillingCalculator.formatDisplayDate(mealStartingDate)
            val existingDepositSnap = depositRef.get().await()
            val existingInitPaymentSnap = initPaymentRef.get().await()
            val existingDeposit = if (existingDepositSnap.exists()) {
                existingDepositSnap.toObject(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            val nextSubmissionCount = (existingDeposit?.submissionCount ?: 0L) + 1L
            val depositPaymentRef = if (existingInitPaymentSnap.exists()) {
                val token = UUID.randomUUID().toString().replace("-", "").take(20)
                db.collection("payments").document("dep_resub_${customer.id}_$token")
            } else {
                initPaymentRef
            }

            val deposit = SecurityDeposit(
                userId = uid,
                customerId = customer.id,
                customerName = customer.fullName,
                originalAmountPoisha = advanceAmountPoisha,
                refundedAmountPoisha = 0L,
                remainingAmountPoisha = advanceAmountPoisha,
                depositDate = depositDate,
                mealStartingDate = mealStartingDate,
                paymentMethod = normalizedMethod,
                transactionRef = cleanRef,
                senderNumber = resolvedSenderNumber,
                senderAccount = resolvedSenderAccount,
                status = "held",
                notes = "Initial Security Deposit / জামানত (Meal start: $formattedMealStart)",
                approvalStatus = "pending",
                submissionCount = nextSubmissionCount
            )
            val depositPayment = PaymentRecord(
                userId = uid,
                customerId = customer.id,
                customerName = customer.fullName,
                billingMonth = depositDate.take(7),
                amountPoisha = advanceAmountPoisha,
                paymentMethod = normalizedMethod,
                paymentType = "security_deposit",
                transactionRef = cleanRef,
                senderNumber = resolvedSenderNumber,
                senderAccount = resolvedSenderAccount,
                paymentDate = depositDate,
                notes = "Initial Security Deposit / জামানত (Meal start: $formattedMealStart)",
                status = "pending",
                verifiedBy = null
            )
            val custUpdates = mutableMapOf<String, Any>(
                "profileImageUrl" to uploadResult.secureUrl,
                "profileImagePublicId" to uploadResult.publicId,
                "profileImageUpdatedAt" to FieldValue.serverTimestamp(),
                "packageId" to (if (isDaily) "" else selectedPackage!!.id),
                "packageName" to (if (isDaily) "" else selectedPackage!!.name),
                "packagePricePoisha" to (if (isDaily) 0L else selectedPackage!!.pricePoisha),
                "initialAdvanceAmountPoisha" to advanceAmountPoisha,
                "mealStartingDate" to mealStartingDate,
                "initialAdvanceCompleted" to true,
                "securityDepositPoisha" to advanceAmountPoisha,
                "securityDepositDate" to depositDate,
                "securityDepositStatus" to "held",
                "depositRequestStatus" to "pending",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isDaily) {
                if (customer.mealsPerDay != null) {
                    custUpdates["mealsPerDay"] = FieldValue.delete()
                }
                if (customer.absenceDeductionPerDayPoisha != null) {
                    custUpdates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                }
            } else {
                custUpdates["mealsPerDay"] = selectedPackage!!.mealsPerDay
                val absDed = selectedPackage.absenceDeductionPerDayPoisha
                if (absDed != null) {
                    custUpdates["absenceDeductionPerDayPoisha"] = absDed.coerceAtLeast(0L)
                }
            }
            if (!customer.hasExplicitBillingType()) {
                custUpdates["billingType"] = if (isDaily) BillingType.DAILY_ITEMIZED.key else BillingType.MONTHLY_PACKAGE.key
            }

            db.runBatch { batch ->
                if (existingDepositSnap.exists()) {
                    val depUpdates = mutableMapOf<String, Any>(
                        "customerName" to customer.fullName,
                        "originalAmountPoisha" to advanceAmountPoisha,
                        "refundedAmountPoisha" to 0L,
                        "remainingAmountPoisha" to advanceAmountPoisha,
                        "depositDate" to depositDate,
                        "mealStartingDate" to mealStartingDate,
                        "paymentMethod" to normalizedMethod,
                        "status" to "held",
                        "approvalStatus" to "pending",
                        "submissionCount" to nextSubmissionCount,
                        "notes" to "Initial Security Deposit / জামানত (Meal start: $formattedMealStart)",
                        "reviewedBy" to FieldValue.delete(),
                        "reviewedAt" to FieldValue.delete(),
                        "rejectionReason" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanRef != null) depUpdates["transactionRef"] = cleanRef else depUpdates["transactionRef"] = FieldValue.delete()
                    if (resolvedSenderNumber != null) depUpdates["senderNumber"] = resolvedSenderNumber else depUpdates["senderNumber"] = FieldValue.delete()
                    if (resolvedSenderAccount != null) depUpdates["senderAccount"] = resolvedSenderAccount else depUpdates["senderAccount"] = FieldValue.delete()
                    batch.update(depositRef, depUpdates)
                } else {
                    batch.set(depositRef, deposit.toCreateMap())
                }
                batch.set(depositPaymentRef, depositPayment.toCreateMap())
                batch.update(custRef, custUpdates)
            }.await()

            if (isDaily) {
                sendAdminNotification(
                    title = "Daily Bill Setup & Deposit Submitted",
                    titleBn = "দৈনিক বিল ও জামানত জমা হয়েছে",
                    message = "${customer.fullName} chose Daily Itemized Billing and submitted Security Deposit ${BillingCalculator.formatBdt(advanceAmountPoisha)} (Start: $formattedMealStart).",
                    messageBn = "${customer.fullName} দৈনিক বিল সিস্টেম নির্বাচন করেছেন এবং ${BillingCalculator.formatBdt(advanceAmountPoisha)} জামানত জমা দিয়েছেন (শুরু: $formattedMealStart)।",
                    category = "deposit",
                    relatedCustomerId = customer.id,
                    relatedCustomerName = customer.fullName,
                    relatedCustomerPhone = customer.phone.takeIf { it.isNotBlank() },
                    registrationTimeLabel = BillingCalculator.nowDisplayLabel()
                )
            } else {
                sendAdminNotification(
                    title = "Security Deposit & Package Submitted",
                    titleBn = "জামানত ও প্যাকেজ জমা হয়েছে",
                    message = "${customer.fullName} selected ${selectedPackage!!.name} and submitted Security Deposit ${BillingCalculator.formatBdt(advanceAmountPoisha)} (Meal start: $formattedMealStart).",
                    messageBn = "${customer.fullName} ${selectedPackage.nameBn} প্যাকেজ ও ${BillingCalculator.formatBdt(advanceAmountPoisha)} জামানত জমা দিয়েছেন (খাবার শুরু: $formattedMealStart)।",
                    category = "deposit",
                    relatedCustomerId = customer.id,
                    relatedCustomerName = customer.fullName,
                    relatedCustomerPhone = customer.phone.takeIf { it.isNotBlank() },
                    registrationTimeLabel = BillingCalculator.nowDisplayLabel()
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, depositRef.path)
            Result.failure(e)
        }
    }

    suspend fun resubmitSecurityDepositRequest(
        customer: CustomerProfile,
        chosenBillingType: BillingType,
        selectedPackage: MealPackage?,
        advanceAmountPoisha: Long,
        mealStartingDate: String,
        paymentMethod: String,
        transactionRef: String?,
        profileImageBytes: ByteArray?,
        onProgress: (Float) -> Unit = {},
        senderNumber: String? = null,
        senderAccount: String? = null
    ): Result<Unit> {
        val custRef = db.collection("customers").document(customer.id)
        val depositRef = db.collection("security_deposits").document(customer.id)
        val userRef = db.collection("users").document(customer.userId)
        val resubToken = UUID.randomUUID().toString().replace("-", "").take(20)
        val resubPaymentId = "dep_resub_${customer.id}_$resubToken"
        val depositPaymentRef = db.collection("payments").document(resubPaymentId)
        return try {
            val uid = requireUserId()
            require(customer.userId == uid && customer.id == uid) { "Account mismatch." }
            val canResubmit = customer.normalizedStatus() == CustomerStatus.REJECTED.key ||
                (customer.normalizedStatus() == CustomerStatus.PENDING.key &&
                    customer.initialAdvanceCompleted == false)
            require(canResubmit) {
                "Only rejected or pending re-submission Security Deposit requests can be submitted."
            }
            val isDaily = chosenBillingType == BillingType.DAILY_ITEMIZED
            if (!isDaily) {
                require(
                    selectedPackage != null &&
                        selectedPackage.id.isNotBlank() &&
                        selectedPackage.active &&
                        selectedPackage.name.isNotBlank() &&
                        selectedPackage.mealsPerDay in 1L..5L &&
                        selectedPackage.pricePoisha > 0L
                ) {
                    "Please select a valid active meal package."
                }
            }
            require(advanceAmountPoisha in 100L..100_000_000L) {
                "Please enter a valid security deposit amount (at least ৳1)."
            }
            require(BillingCalculator.isValidIsoDate(mealStartingDate)) {
                "Please select a valid meal starting date (YYYY-MM-DD)."
            }
            require((profileImageBytes != null && profileImageBytes.isNotEmpty()) || !customer.profileImageUrl.isNullOrBlank()) {
                "Please upload a profile picture before submitting."
            }
            val normalizedMethod = paymentMethod.trim().lowercase().ifEmpty { "cash" }
            val senderSpec = MessLabels.paymentSenderSpec(normalizedMethod)
            val resolvedSenderNumber = if (senderSpec.requiresSender && !senderSpec.isBankAccount) {
                (senderNumber ?: transactionRef)?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
            } else null
            val resolvedSenderAccount = if (senderSpec.requiresSender && senderSpec.isBankAccount) {
                (senderAccount ?: transactionRef)?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
            } else null
            if (senderSpec.requiresSender) {
                val checkVal = resolvedSenderAccount ?: resolvedSenderNumber.orEmpty()
                require(MessLabels.isValidPaymentSender(normalizedMethod, checkVal)) {
                    senderSpec.validationErrorBn
                }
            }

            val uploadResult = if (profileImageBytes != null && profileImageBytes.isNotEmpty()) {
                uploadProfileImageBytes(uid, profileImageBytes, onProgress)
            } else null

            val depositDate = BillingCalculator.todayDate()
            val cleanRef = (resolvedSenderAccount ?: resolvedSenderNumber ?: transactionRef)
                ?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
            val formattedMealStart = BillingCalculator.formatDisplayDate(mealStartingDate)
            val existingDepositSnap = depositRef.get().await()
            val existingDeposit = if (existingDepositSnap.exists()) {
                existingDepositSnap.toObject(SecurityDeposit::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            val nextSubmissionCount = (existingDeposit?.submissionCount ?: 1L) + 1L
            val userExists = userRef.get().await().exists()

            val depositPayment = PaymentRecord(
                userId = uid,
                customerId = customer.id,
                customerName = customer.fullName,
                billingMonth = depositDate.take(7),
                amountPoisha = advanceAmountPoisha,
                paymentMethod = normalizedMethod,
                paymentType = "security_deposit",
                transactionRef = cleanRef,
                senderNumber = resolvedSenderNumber,
                senderAccount = resolvedSenderAccount,
                paymentDate = depositDate,
                notes = "Re-submitted Security Deposit #$nextSubmissionCount / পুনরায় জামানত আবেদন (Start: $formattedMealStart)",
                status = "pending",
                verifiedBy = null
            )

            val custUpdates = mutableMapOf<String, Any>(
                "status" to CustomerStatus.PENDING.key,
                "depositRequestStatus" to "pending",
                "securityDepositRejectionReason" to FieldValue.delete(),
                "securityDepositReviewedBy" to FieldValue.delete(),
                "securityDepositReviewedAt" to FieldValue.delete(),
                "rejectionReasonCode" to FieldValue.delete(),
                "rejectedByUid" to FieldValue.delete(),
                "rejectedByName" to FieldValue.delete(),
                "rejectedByPhone" to FieldValue.delete(),
                "rejectedAt" to FieldValue.delete(),
                "rejectionMessage" to FieldValue.delete(),
                "packageId" to (if (isDaily) "" else selectedPackage!!.id),
                "packageName" to (if (isDaily) "" else selectedPackage!!.name),
                "packagePricePoisha" to (if (isDaily) 0L else selectedPackage!!.pricePoisha),
                "initialAdvanceAmountPoisha" to advanceAmountPoisha,
                "mealStartingDate" to mealStartingDate,
                "initialAdvanceCompleted" to true,
                "securityDepositPoisha" to advanceAmountPoisha,
                "securityDepositDate" to depositDate,
                "securityDepositStatus" to "held",
                "billingType" to chosenBillingType.key,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isDaily) {
                if (customer.mealsPerDay != null) {
                    custUpdates["mealsPerDay"] = FieldValue.delete()
                }
                if (customer.absenceDeductionPerDayPoisha != null) {
                    custUpdates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                }
            } else {
                custUpdates["mealsPerDay"] = selectedPackage!!.mealsPerDay
                val absDed = selectedPackage.absenceDeductionPerDayPoisha
                if (absDed != null) {
                    custUpdates["absenceDeductionPerDayPoisha"] = absDed.coerceAtLeast(0L)
                } else if (customer.absenceDeductionPerDayPoisha != null) {
                    custUpdates["absenceDeductionPerDayPoisha"] = FieldValue.delete()
                }
            }
            if (uploadResult != null) {
                custUpdates["profileImageUrl"] = uploadResult.secureUrl
                custUpdates["profileImagePublicId"] = uploadResult.publicId
                custUpdates["profileImageUpdatedAt"] = FieldValue.serverTimestamp()
            }

            db.runBatch { batch ->
                if (existingDepositSnap.exists()) {
                    val depUpdates = mutableMapOf<String, Any>(
                        "customerName" to customer.fullName,
                        "originalAmountPoisha" to advanceAmountPoisha,
                        "refundedAmountPoisha" to 0L,
                        "remainingAmountPoisha" to advanceAmountPoisha,
                        "depositDate" to depositDate,
                        "mealStartingDate" to mealStartingDate,
                        "paymentMethod" to normalizedMethod,
                        "status" to "held",
                        "approvalStatus" to "pending",
                        "submissionCount" to nextSubmissionCount,
                        "notes" to "Re-submitted Security Deposit #$nextSubmissionCount / পুনরায় জামানত আবেদন (Start: $formattedMealStart)",
                        "reviewedBy" to FieldValue.delete(),
                        "reviewedAt" to FieldValue.delete(),
                        "rejectionReason" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanRef != null) {
                        depUpdates["transactionRef"] = cleanRef
                    } else {
                        depUpdates["transactionRef"] = FieldValue.delete()
                    }
                    if (resolvedSenderNumber != null) {
                        depUpdates["senderNumber"] = resolvedSenderNumber
                    } else {
                        depUpdates["senderNumber"] = FieldValue.delete()
                    }
                    if (resolvedSenderAccount != null) {
                        depUpdates["senderAccount"] = resolvedSenderAccount
                    } else {
                        depUpdates["senderAccount"] = FieldValue.delete()
                    }
                    batch.update(depositRef, depUpdates)
                } else {
                    val deposit = SecurityDeposit(
                        userId = uid,
                        customerId = customer.id,
                        customerName = customer.fullName,
                        originalAmountPoisha = advanceAmountPoisha,
                        refundedAmountPoisha = 0L,
                        remainingAmountPoisha = advanceAmountPoisha,
                        depositDate = depositDate,
                        mealStartingDate = mealStartingDate,
                        paymentMethod = normalizedMethod,
                        transactionRef = cleanRef,
                        senderNumber = resolvedSenderNumber,
                        senderAccount = resolvedSenderAccount,
                        status = "held",
                        notes = "Re-submitted Security Deposit #$nextSubmissionCount / পুনরায় জামানত আবেদন (Start: $formattedMealStart)",
                        approvalStatus = "pending",
                        submissionCount = nextSubmissionCount
                    )
                    batch.set(depositRef, deposit.toCreateMap())
                }
                batch.set(depositPaymentRef, depositPayment.toCreateMap())
                batch.update(custRef, custUpdates)
                if (userExists) {
                    batch.update(
                        userRef,
                        mapOf(
                            "status" to CustomerStatus.PENDING.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            sendAdminNotification(
                title = "New Security Deposit Re-Submitted",
                titleBn = "নতুন জামানত পুনরায় জমা হয়েছে",
                message = "${customer.fullName} re-submitted Security Deposit ${BillingCalculator.formatBdt(advanceAmountPoisha)} for review (Start: $formattedMealStart).",
                messageBn = "${customer.fullName} পর্যালোচনার জন্য পুনরায় ${BillingCalculator.formatBdt(advanceAmountPoisha)} জামানত জমা দিয়েছেন (শুরু: $formattedMealStart)।",
                category = "deposit",
                relatedCustomerId = customer.id,
                relatedCustomerName = customer.fullName,
                relatedCustomerPhone = customer.phone.takeIf { it.isNotBlank() },
                registrationTimeLabel = BillingCalculator.nowDisplayLabel()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, depositRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitDailyBill(
        customer: CustomerProfile,
        billDate: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        mealType: String = "breakfast",
        submissionToken: String = System.currentTimeMillis().toString()
    ): Result<Unit> {
        val cleanToken = submissionToken
            .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            .take(40)
            .ifBlank { System.currentTimeMillis().toString() }
        val uid = auth.currentUser?.uid ?: customer.userId
        val docRef = db.collection("daily_bills").document("db_${uid}_$cleanToken")
        return try {
            val activeUid = requireUserId()
            require(customer.status == "active") { "Only active memberships can add daily bills." }
            require(customer.isDailyItemized()) { "Daily Bills are available only for Daily Bill System members." }
            require(customer.userId == activeUid && customer.id == activeUid) { "Account mismatch." }
            require(BillingCalculator.isValidIsoDate(billDate)) { "Invalid date format (YYYY-MM-DD)." }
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
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(250)
            val bill = DailyBill(
                userId = customer.userId,
                customerId = customer.id,
                customerName = customer.fullName.trim().ifBlank { "Member" }.take(100),
                billingMonth = billDate.take(7),
                billDate = billDate,
                mealType = normalizedMeal,
                items = lineItems,
                itemCount = lineItems.size.toLong(),
                grandTotalPoisha = grandTotal,
                note = cleanNote,
                status = "active",
                createdByUid = activeUid,
                creatorRole = "customer"
            )
            docRef.set(bill.toCreateMap()).await()
            upsertRecentCustomItemsForCustomer(db, customer.userId, items, mealType = null)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateDailyBill(
        customer: CustomerProfile,
        bill: DailyBill,
        billDate: String,
        items: List<ExtraFoodDraftItem>,
        note: String?,
        mealType: String = bill.normalizedMealType()
    ): Result<Unit> {
        val docRef = db.collection("daily_bills").document(bill.id)
        return try {
            val activeUid = requireUserId()
            require(customer.status == "active") { "Only active memberships can edit daily bills." }
            require(customer.isDailyItemized()) { "Daily Bills are available only for Daily Bill System members." }
            require(customer.userId == activeUid && bill.userId == activeUid) { "Account mismatch." }
            require(bill.id.isNotBlank() && bill.status != "deleted") { "Daily bill entry not found." }
            require(BillingCalculator.isValidIsoDate(billDate)) { "Invalid date format (YYYY-MM-DD)." }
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
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(250)
            val updates = mutableMapOf<String, Any>(
                "customerName" to customer.fullName.trim().ifBlank { "Member" }.take(100),
                "billDate" to billDate,
                "billingMonth" to billDate.take(7),
                "mealType" to normalizedMeal,
                "items" to lineItems.map { it.toMap() },
                "itemCount" to lineItems.size.toLong(),
                "grandTotalPoisha" to grandTotal,
                "note" to (cleanNote ?: FieldValue.delete()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            upsertRecentCustomItemsForCustomer(db, customer.userId, items, mealType = null)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteDailyBill(
        customer: CustomerProfile,
        bill: DailyBill
    ): Result<Unit> {
        val docRef = db.collection("daily_bills").document(bill.id)
        return try {
            val activeUid = requireUserId()
            require(customer.status == "active") { "Only active memberships can delete daily bills." }
            require(customer.isDailyItemized()) { "Daily Bills are available only for Daily Bill System members." }
            require(customer.userId == activeUid && bill.userId == activeUid) { "Account mismatch." }
            require(bill.id.isNotBlank()) { "Daily bill entry not found." }
            docRef.update(
                mapOf(
                    "status" to "deleted",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun ensureSecurityDepositPaymentBackfill(
        customer: CustomerProfile,
        securityDeposit: SecurityDeposit?
    ) {
        val depositAmount = securityDeposit?.originalAmountPoisha ?: customer.effectiveSecurityDepositPoisha()
        if (depositAmount < 100L) return
        val uid = auth.currentUser?.uid ?: return
        if (customer.userId != uid || customer.id != uid) return
        val payRef = db.collection("payments").document("dep_init_${customer.id}")
        try {
            if (payRef.get().await().exists()) return
            val depositDate = securityDeposit?.depositDate?.takeIf { BillingCalculator.isValidIsoDate(it) }
                ?: customer.securityDepositDate.takeIf { BillingCalculator.isValidIsoDate(it) }
                ?: customer.joiningDate.takeIf { BillingCalculator.isValidIsoDate(it) }
                ?: BillingCalculator.todayDate()
            val payment = PaymentRecord(
                userId = uid,
                customerId = customer.id,
                customerName = customer.fullName,
                billingMonth = depositDate.take(7),
                amountPoisha = depositAmount,
                paymentMethod = securityDeposit?.paymentMethod ?: "cash",
                paymentType = "security_deposit",
                transactionRef = securityDeposit?.transactionRef,
                paymentDate = depositDate,
                notes = "Initial Security Deposit / জামানত",
                status = "verified",
                verifiedBy = null
            )
            payRef.set(payment.toCreateMap()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun submitAbsenceRequest(
        customer: CustomerProfile,
        startDate: String,
        endDate: String,
        daysCount: Long,
        absenceType: String,
        mealsSkippedCount: Long,
        reason: String?
    ): Result<Unit> = absenceSubmissionMutex.withLock {
        val docRef = db.collection("absence_requests").document()
        return@withLock try {
            val callerUid = requireUserId()
            require(customer.status == "active") { "Only active memberships can submit absence requests." }
            require(!customer.isDailyItemized()) { "Absence requests are only for Monthly Package memberships." }
            require(BillingCalculator.isValidIsoDate(startDate) && BillingCalculator.isValidIsoDate(endDate)) {
                "Invalid start or end date."
            }
            require(endDate >= startDate) { "End date cannot be before start date." }
            require(daysCount in 1L..31L) { "Days must be between 1 and 31" }
            require(mealsSkippedCount in 1L..93L) { "Meals skipped must be 1 to 93" }

            val targetUserId = customer.userId.ifBlank { callerUid }
            val targetCustomerId = customer.id.ifBlank { callerUid }
            val customerDocRef = db.collection("customers").document(targetCustomerId)

            val customerSnap = try {
                customerDocRef.get(Source.SERVER).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                customerDocRef.get().await()
            }
            val freshCustomer = customerSnap.toObject(CustomerProfile::class.java)?.copy(id = customerSnap.id) ?: customer
            require(freshCustomer.status == "active") { "Only active memberships can submit absence requests." }

            val absencesQuery = db.collection("absence_requests").whereEqualTo("userId", targetUserId)
            val existingAbsencesSnap = try {
                absencesQuery.get(Source.SERVER).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                absencesQuery.get().await()
            }
            val existingAbsences = existingAbsencesSnap.documents.mapNotNull { doc ->
                doc.toObject(AbsenceRequest::class.java)?.copy(id = doc.id)
            }
            val windowStart = BillingCalculator.effectiveStartDate(freshCustomer)
                .takeIf { BillingCalculator.isValidIsoDate(it) }
            val windowEnd = freshCustomer.leavingDate
                .takeIf { freshCustomer.status == "closed" && BillingCalculator.isValidIsoDate(it) }
            val validation = BillingCalculator.validateAbsenceRequestAllowance(
                absenceRequests = existingAbsences,
                startDate = startDate,
                endDate = endDate,
                daysCount = daysCount.toInt(),
                isBangla = true,
                windowStartDate = windowStart,
                windowEndDate = windowEnd
            )
            validation.exceptionOrNull()?.let { throw it }

            val req = AbsenceRequest(
                userId = targetUserId,
                customerId = targetCustomerId,
                customerName = freshCustomer.fullName,
                billingMonth = startDate.take(7),
                startDate = startDate,
                endDate = endDate,
                daysCount = daysCount,
                absenceType = absenceType,
                mealsSkippedCount = mealsSkippedCount,
                reason = reason?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                deductionPoisha = 0L,
                status = "pending"
            )
            db.runTransaction { tx ->
                val txCustSnap = tx.get(customerDocRef)
                val txStatus = txCustSnap.getString("status") ?: freshCustomer.status
                check(txStatus == "active") { "Only active memberships can submit absence requests." }
                tx.set(docRef, req.toCreateMap())
                null
            }.await()
            val formattedStart = BillingCalculator.formatDisplayDate(startDate)
            val formattedEnd = BillingCalculator.formatDisplayDate(endDate)
            sendAdminNotification(
                title = "New Absence Request",
                titleBn = "নতুন অনুপস্থিতির আবেদন",
                message = "${freshCustomer.fullName} requested $daysCount day(s) absence ($formattedStart to $formattedEnd).",
                messageBn = "${freshCustomer.fullName} $daysCount দিনের অনুপস্থিতির আবেদন করেছেন ($formattedStart থেকে $formattedEnd)।",
                category = "absence",
                relatedCustomerId = targetCustomerId,
                relatedCustomerName = freshCustomer.fullName,
                relatedCustomerPhone = freshCustomer.phone.takeIf { it.isNotBlank() }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitPaymentConfirmationRequest(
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
            requireUserId()
            require(customer.status == "active") { "Only active memberships can submit payment requests." }
            require(amountPoisha >= 100L) { "Amount must be at least ৳1" }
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
                notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                status = "pending"
            )
            docRef.set(payment.toCreateMap()).await()
            sendAdminNotification(
                title = "Payment Confirmation Request",
                titleBn = "পেমেন্ট নিশ্চিতকরণের অনুরোধ",
                message = "${customer.fullName} submitted a payment request (${BillingCalculator.formatBdt(amountPoisha)}).",
                messageBn = "${customer.fullName} ${BillingCalculator.formatBdt(amountPoisha)} পেমেন্ট নিশ্চিতকরণের অনুরোধ পাঠিয়েছেন।",
                category = "payment",
                relatedCustomerId = customer.id,
                relatedCustomerName = customer.fullName,
                relatedCustomerPhone = customer.phone.takeIf { it.isNotBlank() }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitAdditionalSecurityDeposit(
        customer: CustomerProfile,
        amountPoisha: Long,
        paymentMethod: String,
        senderOrAccount: String?,
        paymentDate: String,
        notes: String?,
        submissionToken: String = UUID.randomUUID().toString().replace("-", "").take(20)
    ): Result<Unit> {
        val activeUid = auth.currentUser?.uid ?: customer.userId
        val cleanToken = submissionToken
            .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            .take(40)
            .ifBlank { UUID.randomUUID().toString().replace("-", "").take(20) }
        val docRef = db.collection("payments").document("dep_add_${activeUid}_$cleanToken")
        return try {
            val uid = requireUserId()
            require(customer.status == "active") { "Only active memberships can add security deposits." }
            require(customer.userId == uid && customer.id == uid) { "Account mismatch." }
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
            val billingMonth = paymentDate.take(7)

            if (docRef.get().await().exists()) {
                return Result.success(Unit)
            }

            val payment = PaymentRecord(
                userId = uid,
                customerId = uid,
                customerName = customer.fullName.trim().ifBlank { "Member" }.take(100),
                billingMonth = billingMonth,
                amountPoisha = amountPoisha,
                paymentMethod = normalizedMethod,
                paymentType = "security_deposit",
                senderNumber = resolvedSenderNumber,
                senderAccount = resolvedSenderAccount,
                paymentDate = paymentDate,
                notes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                status = "pending"
            )
            docRef.set(payment.toCreateMap()).await()
            sendAdminNotification(
                title = "Additional Deposit Submitted",
                titleBn = "অতিরিক্ত জামানত জমা হয়েছে",
                message = "${customer.fullName} submitted an additional security deposit of ${BillingCalculator.formatBdt(amountPoisha)}.",
                messageBn = "${customer.fullName} ${BillingCalculator.formatBdt(amountPoisha)} অতিরিক্ত জামানতের অনুরোধ পাঠিয়েছেন।",
                category = "deposit",
                relatedCustomerId = customer.id,
                relatedCustomerName = customer.fullName,
                relatedCustomerPhone = customer.phone.takeIf { it.isNotBlank() }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitNameChangeRequest(
        customer: CustomerProfile,
        requestedName: String,
        reason: String?,
        requestedPhone: String? = null
    ): Result<Unit> {
        val activeUid = auth.currentUser?.uid ?: customer.userId
        val token = UUID.randomUUID().toString().replace("-", "").take(12)
        val docRef = db.collection("name_change_requests").document("ncr_${activeUid}_${System.currentTimeMillis()}_$token")
        return try {
            val uid = requireUserId()
            require(customer.userId == uid) { "Account mismatch." }
            val currentName = customer.fullName.trim().ifBlank { "Member" }.take(100)
            val currentPhoneRaw = customer.phone.trim().take(30)
            val normalizedCurrentPhone = if (currentPhoneRaw.isNotEmpty()) {
                PhoneUtils.formatBangladeshPhoneNumber(currentPhoneRaw) ?: currentPhoneRaw
            } else ""
            val cleanRequestedName = requestedName.trim().take(100).ifBlank { currentName }
            val cleanRequestedPhone = requestedPhone?.trim()?.take(30)?.takeIf { it.isNotEmpty() }

            val normalizedReqPhone = cleanRequestedPhone?.let {
                PhoneUtils.formatBangladeshPhoneNumber(it)
                    ?: throw IllegalArgumentException("Enter a valid Bangladesh mobile number.")
            }
            val nameChanged = !cleanRequestedName.equals(currentName, ignoreCase = false)
            val phoneChanged = normalizedReqPhone != null && normalizedReqPhone != normalizedCurrentPhone

            require(nameChanged || phoneChanged) {
                "Enter a new name or mobile number different from your current profile."
            }
            if (nameChanged) {
                require(cleanRequestedName.length >= 2) { "Enter a valid name (at least 2 characters)." }
            }
            if (phoneChanged && normalizedReqPhone != null) {
                val newDigits = PhoneUtils.normalizeToDigits(normalizedReqPhone)
                if (newDigits.length in 8..15) {
                    val existingIndex = db.collection("phone_index").document(newDigits).get().await()
                    if (existingIndex.exists() && existingIndex.getBoolean("active") != false) {
                        val ownerUid = existingIndex.getString("uid")
                        if (!ownerUid.isNullOrBlank() && ownerUid != uid) {
                            throw IllegalArgumentException("This mobile number is already registered to another account.")
                        }
                    }
                }
            }
            val currentPhone = normalizedCurrentPhone
            val requestType = when {
                nameChanged && phoneChanged -> "both"
                phoneChanged -> "phone"
                else -> "name"
            }

            val request = NameChangeRequest(
                userId = uid,
                customerId = customer.id.ifBlank { uid },
                currentName = currentName,
                requestedName = cleanRequestedName,
                currentPhone = currentPhone.ifBlank { null },
                requestedPhone = normalizedReqPhone,
                requestType = requestType,
                reason = reason?.trim()?.takeIf { it.isNotEmpty() }?.take(250),
                status = "pending"
            )
            docRef.set(request.toCreateMap()).await()

            val (title, titleBn, msgEn, msgBn) = when (requestType) {
                "both" -> arrayOf(
                    "Name & Phone Change Request",
                    "নাম ও মোবাইল নম্বর পরিবর্তনের অনুরোধ",
                    "$currentName requested profile update: Name → $cleanRequestedName, Phone → ${normalizedReqPhone.orEmpty()}.",
                    "$currentName নাম ($cleanRequestedName) ও মোবাইল নম্বর (${normalizedReqPhone.orEmpty()}) পরিবর্তনের অনুরোধ করেছেন।"
                )
                "phone" -> arrayOf(
                    "Phone Number Change Request",
                    "মোবাইল নম্বর পরিবর্তনের অনুরোধ",
                    "$currentName requested to change their mobile number to ${normalizedReqPhone.orEmpty()}.",
                    "$currentName তার মোবাইল নম্বর পরিবর্তন করে ${normalizedReqPhone.orEmpty()} করার অনুরোধ করেছেন।"
                )
                else -> arrayOf(
                    "Name Change Request",
                    "নাম পরিবর্তনের অনুরোধ",
                    "$currentName requested to change their name to $cleanRequestedName.",
                    "$currentName তার নাম পরিবর্তন করে $cleanRequestedName করার অনুরোধ করেছেন।"
                )
            }
            sendAdminNotification(
                title = title,
                titleBn = titleBn,
                message = msgEn,
                messageBn = msgBn,
                category = "customer",
                relatedCustomerId = customer.id.ifBlank { uid },
                relatedCustomerName = currentName,
                relatedCustomerPhone = currentPhone.takeIf { it.isNotBlank() }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun dismissNotification(notificationId: String, uid: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            db.collection("notifications").document(notificationId)
                .update("dismissedBy", FieldValue.arrayUnion(uid))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearNotificationsForUser(notificationIds: List<String>, uid: String): Result<Unit> {
        val cleanIds = notificationIds.distinct().filter { it.isNotBlank() }
        if (cleanIds.isEmpty() || uid.isBlank()) return Result.success(Unit)
        return try {
            requireUserId()
            cleanIds.chunked(400).forEach { chunk ->
                db.runBatch { batch ->
                    chunk.forEach { notifId ->
                        batch.update(
                            db.collection("notifications").document(notifId),
                            "dismissedBy",
                            FieldValue.arrayUnion(uid)
                        )
                    }
                }.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun restoreNotification(notificationId: String, uid: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            db.collection("notifications").document(notificationId)
                .update("dismissedBy", FieldValue.arrayRemove(uid))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimPhoneIndexBestEffort(
        e164Phone: String,
        uid: String,
        authEmail: String? = null
    ) {
        try {
            val normalizedPhone = PhoneUtils.formatBangladeshPhoneNumber(e164Phone) ?: e164Phone.trim()
            val digits = PhoneUtils.normalizeToDigits(normalizedPhone)
            if (digits.length in 8..15) {
                val indexRef = db.collection("phone_index").document(digits)
                val snap = indexRef.get().await()
                if (!snap.exists()) {
                    val data = mutableMapOf<String, Any>(
                        "uid" to uid,
                        "phone" to normalizedPhone,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    authEmail?.trim()?.takeIf { PhoneUtils.isInternalPhoneEmail(it) }?.let {
                        data["authEmail"] = it
                    }
                    indexRef.set(data).await()
                }
            }
        } catch (_: Exception) {}
    }

    suspend fun changeCustomerPhoneNumber(
        user: FirebaseUser,
        currentPassword: String,
        newE164Phone: String,
        isBangla: Boolean
    ): Result<Unit> {
        val uid = user.uid
        val normalizedNewPhone = PhoneUtils.formatBangladeshPhoneNumber(newE164Phone) ?: newE164Phone.trim()
        val newDigits = PhoneUtils.normalizeToDigits(normalizedNewPhone)
        if (newDigits.length !in 8..15) {
            return Result.failure(IllegalArgumentException(tr("Invalid phone number digits.", "অবৈধ মোবাইল নম্বর।", isBangla)))
        }
        return try {
            val indexRef = db.collection("phone_index").document(newDigits)
            val indexSnap = indexRef.get().await()
            if (indexSnap.exists() && indexSnap.getBoolean("active") != false) {
                val ownerUid = indexSnap.getString("uid")
                if (ownerUid != null && ownerUid != uid) {
                    return Result.failure(IllegalArgumentException(tr("This phone number is already registered by another account.", "এই মোবাইল নম্বরটি অন্য অ্যাকাউন্টে নিবন্ধিত।", isBangla)))
                }
            }

            val oldEmail = user.email ?: ""
            val isPhonePassword = PhoneUtils.isInternalPhoneEmail(oldEmail)
            var updatedAuthEmail: String? = null
            if (isPhonePassword) {
                if (currentPassword.isBlank()) {
                    return Result.failure(IllegalArgumentException(tr("Current password is required to change phone number.", "মোবাইল নম্বর পরিবর্তনের জন্য বর্তমান পাসওয়ার্ড প্রয়োজন।", isBangla)))
                }
                val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(oldEmail, currentPassword)
                user.reauthenticate(credential).await()
                val newInternalEmail = PhoneUtils.phoneToInternalEmail(normalizedNewPhone)
                try {
                    user.updateEmail(newInternalEmail).await()
                    updatedAuthEmail = newInternalEmail
                } catch (authErr: Exception) {
                    return Result.failure(IllegalArgumentException(tr("Failed to update login credentials: ${authErr.localizedMessage}", "লগইন তথ্য আপডেট ব্যর্থ: ${authErr.localizedMessage}", isBangla)))
                }
            }

            val oldCustSnap = db.collection("customers").document(uid).get().await()
            val oldPhoneRaw = oldCustSnap.getString("phone") ?: ""
            val oldNormalizedPhone = if (oldPhoneRaw.isNotBlank()) {
                PhoneUtils.formatBangladeshPhoneNumber(oldPhoneRaw) ?: oldPhoneRaw
            } else ""
            val oldDigits = PhoneUtils.normalizeToDigits(oldNormalizedPhone)

            val newIndexData = mutableMapOf<String, Any>(
                "uid" to uid,
                "phone" to normalizedNewPhone,
                "active" to true,
                "createdAt" to (indexSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (updatedAuthEmail != null) {
                newIndexData["authEmail"] = updatedAuthEmail
            }

            val batch = db.batch()
            batch.update(db.collection("users").document(uid), mapOf("phone" to normalizedNewPhone, "updatedAt" to FieldValue.serverTimestamp()))
            batch.update(db.collection("customers").document(uid), mapOf("phone" to normalizedNewPhone, "updatedAt" to FieldValue.serverTimestamp()))
            batch.set(indexRef, newIndexData)
            if (oldDigits.length in 8..15 && oldDigits != newDigits) {
                batch.set(
                    db.collection("phone_index").document(oldDigits),
                    mapOf(
                        "uid" to uid,
                        "phone" to oldNormalizedPhone.ifBlank { "+$oldDigits" },
                        "active" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "customers/$uid")
            Result.failure(e)
        }
    }

    private suspend fun sendAdminNotification(
        title: String,
        titleBn: String,
        message: String,
        messageBn: String,
        category: String,
        relatedCustomerId: String? = null,
        relatedCustomerName: String? = null,
        relatedCustomerPhone: String? = null,
        registrationTimeLabel: String? = null
    ) {
        try {
            val notif = AppNotification(
                userId = "admin",
                targetRole = "admin",
                title = title,
                titleBn = titleBn,
                message = message,
                messageBn = messageBn,
                category = category,
                relatedCustomerId = relatedCustomerId,
                relatedCustomerName = relatedCustomerName,
                relatedCustomerPhone = relatedCustomerPhone,
                registrationTimeLabel = registrationTimeLabel,
                read = false
            )
            db.collection("notifications").document().set(notif.toCreateMap()).await()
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

/**
 * Best-effort upsert of custom / recently-added food items strictly into
 * `customers/{customerUid}/recentCustomItems/{itemId}` with deterministic SHA-256 IDs
 * so repeated entries deduplicate instead of flooding the list.
 * Preserves `createdAt` immutability by updating existing docs instead of overwriting.
 */
internal suspend fun upsertRecentCustomItemsForCustomer(
    db: FirebaseFirestore,
    customerUid: String,
    items: List<ExtraFoodDraftItem>,
    mealType: String? = null
) {
    val cleanUid = customerUid.trim()
    if (cleanUid.isEmpty()) return
    val eligible = items
        .filter { isCustomRecentSourceItem(it) && it.foodName.trim().isNotEmpty() && it.unitPricePoisha in 1L..10_000_000L }
        .associateBy { buildRecentCustomItemId(it.foodName, it.unitPricePoisha) }
    if (eligible.isEmpty()) return

    val safeMealType = mealType?.takeIf { it in RecentCustomItem.VALID_MEAL_TYPES }
    val subcollection = db.collection("customers").document(cleanUid).collection("recentCustomItems")

    eligible.forEach { (itemId, draft) ->
        val docRef = subcollection.document(itemId)
        try {
            val cleanName = draft.foodName.trim().take(80)
            val cleanNameBn = draft.foodNameBn.trim().ifBlank { cleanName }.take(80)
            val safeQty = draft.quantity.coerceIn(1L, 50L)
            val recentModel = RecentCustomItem(
                id = itemId,
                customerUid = cleanUid,
                name = cleanName,
                nameBn = cleanNameBn,
                unitPricePoisha = draft.unitPricePoisha,
                lastQuantity = safeQty,
                mealType = safeMealType,
                useCount = 1L
            )
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                docRef.update(recentModel.toUpdateMap(nextQuantity = safeQty, nextMealType = safeMealType)).await()
            } else {
                docRef.set(recentModel.toCreateMap()).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
    }
}

