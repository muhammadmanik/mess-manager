package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextDisabled
import com.example.util.PhoneUtils
import com.example.util.tr
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun GoogleSignInButton(
    label: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = true,
    testTagName: String = "google_sign_in_button",
    onBeforeSignIn: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }

    val clickHandler = {
        isLoading = true
        onBeforeSignIn()
        onGoogleSignInClicked(
            context = context,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                onAuthError(msg)
            },
            scope = scope,
            onAuthCancelled = { isLoading = false }
        )
    }

    if (outlined) {
        OutlinedButton(
            onClick = clickHandler,
            enabled = !isLoading,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                disabledContainerColor = MaterialTheme.colorScheme.surface,
                disabledContentColor = TextDisabled
            ),
            modifier = modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag(testTagName)
        ) {
            GoogleSignInButtonContent(isLoading = isLoading, label = label, primary = false)
        }
    } else {
        Button(
            onClick = clickHandler,
            enabled = !isLoading,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = SurfaceElevated,
                disabledContentColor = TextDisabled
            ),
            modifier = modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag(testTagName)
        ) {
            GoogleSignInButtonContent(isLoading = isLoading, label = label, primary = true)
        }
    }
}

@Composable
private fun GoogleSignInButtonContent(
    isLoading: Boolean,
    label: String,
    primary: Boolean
) {
    if (isLoading) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
            strokeWidth = 2.dp
        )
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = null,
                tint = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

suspend fun requestGoogleAuthCredential(
    context: Context,
    credentialManager: CredentialManager
): AuthCredential {
    val activity = context.findActivity()
        ?: throw IllegalStateException("Unable to launch Google Sign-In without an Activity context")
    val clientIdResId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName
    )
    if (clientIdResId == 0) {
        throw IllegalStateException(
            "Google Sign-In configuration missing: default_web_client_id not found. Ensure app/google-services.json includes a client_type 3 Web OAuth client."
        )
    }
    val clientId = try {
        context.getString(clientIdResId).trim()
    } catch (_: Exception) {
        ""
    }
    if (clientId.isEmpty()) {
        throw IllegalStateException(
            "Google Sign-In configuration missing: default_web_client_id is empty."
        )
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    val cred = credentialManager.getCredential(activity, request).credential
    if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        return GoogleAuthProvider.getCredential(token, null)
    } else {
        throw IllegalStateException("Unexpected credential type received")
    }
}

fun onGoogleSignInClicked(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    scope.launch {
        try {
            val credentialManager = CredentialManager.create(context)
            val authCred = requestGoogleAuthCredential(context, credentialManager)
            Firebase.auth.signInWithCredential(authCred).await()
            onAuthSuccess()
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun validateRegistrationPassword(
    password: String,
    confirmPassword: String,
    isBangla: Boolean
): String? {
    if (password.isBlank()) {
        return tr("Please enter a password.", "অনুগ্রহ করে একটি পাসওয়ার্ড দিন।", isBangla)
    }
    if (password.length < 6) {
        return tr(
            "Password must be at least 6 characters.",
            "পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।",
            isBangla
        )
    }
    if (password != confirmPassword) {
        return tr(
            "Passwords do not match. Please re-enter carefully.",
            "পাসওয়ার্ড দুটি মেলেনি। অনুগ্রহ করে একই পাসওয়ার্ড দিন।",
            isBangla
        )
    }
    return null
}

sealed interface PhoneLoginResolution {
    data class Proceed(val authEmail: String) : PhoneLoginResolution
    data object DeactivatedPhone : PhoneLoginResolution
}

internal enum class PhoneRegistrationCheck {
    ALLOWED,
    ALREADY_REGISTERED,
    TOMBSTONED_CONFLICT
}

internal fun resolvePhoneRegistrationEligibility(
    docExists: Boolean,
    isActive: Boolean?
): PhoneRegistrationCheck {
    if (!docExists) return PhoneRegistrationCheck.ALLOWED
    return if (isActive == false) {
        PhoneRegistrationCheck.TOMBSTONED_CONFLICT
    } else {
        PhoneRegistrationCheck.ALREADY_REGISTERED
    }
}

internal fun mapPhoneLookupError(e: Exception, isBangla: Boolean): String {
    return if (e is FirebaseNetworkException) {
        tr(
            "Network error while verifying your phone number. Please check your internet connection and try again.",
            "মোবাইল নম্বর যাচাই করার সময় নেটওয়ার্ক সমস্যা হয়েছে। অনুগ্রহ করে ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।",
            isBangla
        )
    } else {
        e.localizedMessage?.takeIf { it.isNotBlank() }?.let {
            tr(
                "Could not verify phone number right now. Please try again.",
                "এই মুহূর্তে মোবাইল নম্বর যাচাই করা যায়নি। অনুগ্রহ করে আবার চেষ্টা করুন।",
                isBangla
            )
        } ?: tr(
            "Could not verify phone number right now. Please try again.",
            "এই মুহূর্তে মোবাইল নম্বর যাচাই করা যায়নি। অনুগ্রহ করে আবার চেষ্টা করুন।",
            isBangla
        )
    }
}

internal fun resolvePhoneLoginTarget(
    docExists: Boolean,
    isActive: Boolean?,
    storedAuthEmail: String?,
    fallbackInternalEmail: String
): PhoneLoginResolution {
    if (!docExists) {
        return PhoneLoginResolution.Proceed(fallbackInternalEmail)
    }
    if (isActive == false) {
        return PhoneLoginResolution.DeactivatedPhone
    }
    val resolvedEmail = storedAuthEmail?.trim()
        ?.takeIf { PhoneUtils.isInternalPhoneEmail(it) }
        ?: fallbackInternalEmail
    return PhoneLoginResolution.Proceed(resolvedEmail)
}

suspend fun registerCustomerWithPhonePassword(
    fullName: String,
    e164Phone: String,
    password: String,
    isBangla: Boolean,
    db: FirebaseFirestore? = null
): Result<FirebaseUser> {
    val cleanName = fullName.trim()
    if (cleanName.isEmpty()) {
        return Result.failure(
            IllegalArgumentException(
                tr("Please enter your full name.", "অনুগ্রহ করে আপনার পূর্ণ নাম লিখুন।", isBangla)
            )
        )
    }
    val firebaseAuth = Firebase.auth
    val normalizedPhone = PhoneUtils.formatBangladeshPhoneNumber(e164Phone) ?: e164Phone.trim()
    val phoneDigits = PhoneUtils.normalizeToDigits(normalizedPhone)
    if (db != null && phoneDigits.length in 8..15) {
        val checkResult = try {
            val snap = db.collection("phone_index").document(phoneDigits).get().await()
            resolvePhoneRegistrationEligibility(
                docExists = snap.exists(),
                isActive = if (snap.exists()) snap.getBoolean("active") else null
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PhonePasswordAuth", "Pre-registration phone lookup failed: ${e.message}")
            return Result.failure(IllegalStateException(mapPhoneLookupError(e, isBangla), e))
        }
        when (checkResult) {
            PhoneRegistrationCheck.ALREADY_REGISTERED -> {
                return Result.failure(
                    IllegalStateException(
                        tr(
                            "This mobile number is already registered. Please log in with your password instead.",
                            "এই মোবাইল নম্বরটি ইতিমধ্যে নিবন্ধিত আছে। অনুগ্রহ করে আপনার পাসওয়ার্ড দিয়ে লগইন করুন।",
                            isBangla
                        )
                    )
                )
            }
            PhoneRegistrationCheck.TOMBSTONED_CONFLICT -> {
                return Result.failure(
                    IllegalStateException(
                        tr(
                            "This mobile number was previously replaced and cannot be re-registered. Please use a different mobile number.",
                            "এই মোবাইল নম্বরটি পূর্বে পরিবর্তন করে বন্ধ করা হয়েছে এবং পুনরায় নিবন্ধন করা যাবে না। অনুগ্রহ করে অন্য মোবাইল নম্বর ব্যবহার করুন।",
                            isBangla
                        )
                    )
                )
            }
            PhoneRegistrationCheck.ALLOWED -> Unit
        }
    }
    val internalEmail = PhoneUtils.phoneToInternalEmail(normalizedPhone)
    return try {
        val result = firebaseAuth.createUserWithEmailAndPassword(internalEmail, password).await()
        val user = result.user
            ?: return Result.failure(IllegalStateException("Account creation completed without a user session."))
        try {
            user.updateProfile(userProfileChangeRequest { displayName = cleanName.take(100) }).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PhonePasswordAuth", "Optional displayName update skipped: ${e.message}")
        }
        Result.success(user)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val projectId = firebaseAuth.app.options.projectId
        Log.w("PhonePasswordAuth", "Registration failed (project=$projectId): ${e.javaClass.simpleName}")
        Result.failure(IllegalStateException(mapPhonePasswordAuthError(e, isBangla, projectId), e))
    }
}

suspend fun signInWithPhonePassword(
    e164Phone: String,
    password: String,
    isBangla: Boolean,
    db: FirebaseFirestore? = null
): Result<FirebaseUser> {
    if (password.isEmpty()) {
        return Result.failure(
            IllegalArgumentException(
                tr("Please enter your password.", "অনুগ্রহ করে আপনার পাসওয়ার্ড দিন।", isBangla)
            )
        )
    }
    val firebaseAuth = Firebase.auth
    val normalizedPhone = PhoneUtils.formatBangladeshPhoneNumber(e164Phone) ?: e164Phone.trim()
    val fallbackInternalEmail = PhoneUtils.phoneToInternalEmail(normalizedPhone)
    val phoneDigits = PhoneUtils.normalizeToDigits(normalizedPhone)

    val loginEmail = if (db != null && phoneDigits.length in 8..15) {
        val lookupResolution = try {
            val snap = db.collection("phone_index").document(phoneDigits).get().await()
            resolvePhoneLoginTarget(
                docExists = snap.exists(),
                isActive = if (snap.exists()) snap.getBoolean("active") else null,
                storedAuthEmail = if (snap.exists()) snap.getString("authEmail") else null,
                fallbackInternalEmail = fallbackInternalEmail
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PhonePasswordAuth", "phone_index lookup failed: ${e.message}")
            return Result.failure(IllegalStateException(mapPhoneLookupError(e, isBangla), e))
        }

        when (lookupResolution) {
            is PhoneLoginResolution.DeactivatedPhone -> {
                return Result.failure(
                    IllegalStateException(
                        tr(
                            "This mobile number has been changed. Please log in with your updated phone number.",
                            "এই মোবাইল নম্বরটি পরিবর্তন করা হয়েছে। অনুগ্রহ করে আপনার নতুন নম্বর দিয়ে লগইন করুন।",
                            isBangla
                        )
                    )
                )
            }
            is PhoneLoginResolution.Proceed -> lookupResolution.authEmail
        }
    } else {
        fallbackInternalEmail
    }

    return try {
        val result = firebaseAuth.signInWithEmailAndPassword(loginEmail, password).await()
        val user = result.user
            ?: return Result.failure(IllegalStateException("Login completed without a user session."))
        Result.success(user)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val projectId = firebaseAuth.app.options.projectId
        Log.w("PhonePasswordAuth", "Login failed (project=$projectId): ${e.javaClass.simpleName}")
        Result.failure(IllegalStateException(mapPhonePasswordAuthError(e, isBangla, projectId), e))
    }
}

suspend fun updateCustomerPassword(
    currentPassword: String,
    newPassword: String,
    confirmNewPassword: String,
    isBangla: Boolean
): Result<Unit> {
    if (currentPassword.isEmpty()) {
        return Result.failure(
            IllegalArgumentException(
                tr("Enter your current password.", "বর্তমান পাসওয়ার্ড দিন।", isBangla)
            )
        )
    }
    validateRegistrationPassword(newPassword, confirmNewPassword, isBangla)?.let { validationMsg ->
        return Result.failure(IllegalArgumentException(validationMsg))
    }
    val firebaseAuth = Firebase.auth
    val user = firebaseAuth.currentUser
        ?: return Result.failure(
            IllegalStateException(tr("You must be signed in.", "আপনাকে সাইন ইন থাকতে হবে।", isBangla))
        )
    val internalEmail = user.email?.takeIf { PhoneUtils.isInternalPhoneEmail(it) }
        ?: return Result.failure(
            IllegalStateException(
                tr(
                    "Password changes are only supported for Phone + Password accounts.",
                    "পাসওয়ার্ড পরিবর্তন শুধুমাত্র ফোন + পাসওয়ার্ড অ্যাকাউন্টের জন্য প্রযোজ্য।",
                    isBangla
                )
            )
        )
    return try {
        val credential = EmailAuthProvider.getCredential(internalEmail, currentPassword)
        user.reauthenticate(credential).await()
        user.updatePassword(newPassword).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val projectId = firebaseAuth.app.options.projectId
        Log.w("PhonePasswordAuth", "Password update failed (project=$projectId): ${e.javaClass.simpleName}")
        Result.failure(IllegalStateException(mapPhonePasswordAuthError(e, isBangla, projectId), e))
    }
}

fun mapPhonePasswordAuthError(
    e: Exception,
    isBangla: Boolean,
    projectId: String? = null
): String {
    return mapPhonePasswordAuthErrorDetails(
        errorCode = (e as? FirebaseAuthException)?.errorCode,
        rawMessage = e.message.orEmpty(),
        localizedMessage = e.localizedMessage,
        isBangla = isBangla,
        projectId = projectId,
        isTooManyRequests = e is FirebaseTooManyRequestsException,
        isNetworkError = e is FirebaseNetworkException,
        isUserCollision = e is FirebaseAuthUserCollisionException,
        isWeakPassword = e is FirebaseAuthWeakPasswordException,
        isInvalidCredentials = e is FirebaseAuthInvalidCredentialsException,
        isInvalidUser = e is FirebaseAuthInvalidUserException
    )
}

internal fun mapPhonePasswordAuthErrorDetails(
    errorCode: String?,
    rawMessage: String,
    localizedMessage: String? = null,
    isBangla: Boolean,
    projectId: String? = null,
    isTooManyRequests: Boolean = false,
    isNetworkError: Boolean = false,
    isUserCollision: Boolean = false,
    isWeakPassword: Boolean = false,
    isInvalidCredentials: Boolean = false,
    isInvalidUser: Boolean = false
): String {
    return when {
        isTooManyRequests -> tr(
            "Too many attempts. Please wait a few minutes and try again.",
            "অতিরিক্ত চেষ্টা করা হয়েছে। কিছুক্ষণ অপেক্ষা করে আবার চেষ্টা করুন।",
            isBangla
        )
        isNetworkError -> tr(
            "Network error. Please check your internet connection and try again.",
            "নেটওয়ার্ক সমস্যা। অনুগ্রহ করে আপনার ইন্টারনেট সংযোগ পরীক্ষা করুন।",
            isBangla
        )
        isUserCollision || errorCode == "ERROR_EMAIL_ALREADY_IN_USE" -> tr(
            "This mobile number is already registered. Please log in with your password instead.",
            "এই মোবাইল নম্বরটি ইতিমধ্যে নিবন্ধিত আছে। অনুগ্রহ করে আপনার পাসওয়ার্ড দিয়ে লগইন করুন।",
            isBangla
        )
        isWeakPassword || errorCode == "ERROR_WEAK_PASSWORD" -> tr(
            "Password is too weak. Please enter at least 6 characters.",
            "পাসওয়ার্ডটি দুর্বল। কমপক্ষে ৬ অক্ষরের পাসওয়ার্ড ব্যবহার করুন।",
            isBangla
        )
        errorCode == "ERROR_USER_DISABLED" -> tr(
            "This account has been disabled. Contact the Mess Owner for assistance.",
            "এই অ্যাকাউন্টটি নিষ্ক্রিয় করা হয়েছে। সাহায্যের জন্য মেস মালিকের সাথে যোগাযোগ করুন।",
            isBangla
        )
        isInvalidCredentials || isInvalidUser ||
            errorCode == "ERROR_WRONG_PASSWORD" ||
            errorCode == "ERROR_USER_NOT_FOUND" ||
            errorCode == "ERROR_INVALID_CREDENTIAL" ||
            rawMessage.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) -> tr(
            "Incorrect mobile number or password. Please check and try again.",
            "মোবাইল নম্বর অথবা পাসওয়ার্ড সঠিক নয়। অনুগ্রহ করে যাচাই করে আবার চেষ্টা করুন।",
            isBangla
        )
        errorCode == "ERROR_OPERATION_NOT_ALLOWED" -> {
            val projectSuffix = projectId?.takeIf { it.isNotBlank() }?.let { " (project: $it)" } ?: ""
            tr(
                "Email/Password authentication is not enabled in Firebase Authentication Console$projectSuffix.",
                "Firebase Authentication কনসোলে$projectSuffix Email/Password লগইন চালু করা নেই।",
                isBangla
            )
        }
        errorCode != null -> localizedMessage ?: tr(
            "Authentication failed ($errorCode). Please try again.",
            "অথেনটিকেশন ব্যর্থ হয়েছে ($errorCode)। অনুগ্রহ করে আবার চেষ্টা করুন।",
            isBangla
        )
        else -> localizedMessage ?: tr("Authentication failed. Please try again.", "সাইন ইন ব্যর্থ হয়েছে।", isBangla)
    }
}

fun signOutUser(
    context: Context,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                val credentialManager = CredentialManager.create(context)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
