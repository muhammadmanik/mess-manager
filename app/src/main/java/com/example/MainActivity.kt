package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.res.ResourcesCompat
import coil.imageLoader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.repository.AdminOperationsRepository
import com.example.data.repository.MessRepository
import com.example.ui.admin.AdminPortal
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.customer.CustomerPortal
import com.example.ui.theme.MessManagerTheme
import com.example.ui.update.AppUpdateDialogHost
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.CustomerViewModel
import com.example.update.AppUpdateManager
import com.example.util.tr
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            var isBangla by remember { mutableStateOf(false) }
            MessManagerTheme(isBangla = isBangla) {
                MessManagerApp(
                    isBangla = isBangla,
                    onBanglaChange = { isBangla = it }
                )
            }
        }
    }
}

private data class FirebaseStartupState(
    val isReady: Boolean = false,
    val auth: FirebaseAuth? = null,
    val firestore: FirebaseFirestore? = null,
    val initialUser: FirebaseUser? = null
)

@Composable
fun MessManagerApp(
    isBangla: Boolean,
    onBanglaChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    var startupState by remember { mutableStateOf(FirebaseStartupState()) }
    val appUpdateManager = remember(appContext) { AppUpdateManager(appContext) }

    LaunchedEffect(appContext) {
        startupState = withContext(Dispatchers.IO) {
            runCatching {
                ResourcesCompat.getFont(appContext, R.font.inter)
                ResourcesCompat.getFont(appContext, R.font.hind_siliguri)
                appContext.imageLoader
            }
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val auth = Firebase.auth
            val db = FirebaseFirestore.getInstance(databaseId)
            FirebaseStartupState(
                isReady = true,
                auth = auth,
                firestore = db,
                initialUser = auth.currentUser
            )
        }
    }

    LaunchedEffect(startupState.isReady, appUpdateManager) {
        if (startupState.isReady) {
            appUpdateManager.checkOnStartupIfDue()
        }
    }

    val auth = startupState.auth
    val db = startupState.firestore
    if (!startupState.isReady || auth == null || db == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    AppUpdateDialogHost(
        updateManager = appUpdateManager,
        isBangla = isBangla
    )

    var currentUser by remember(auth) { mutableStateOf(startupState.initialUser ?: auth.currentUser) }
    var pendingFullName by remember { mutableStateOf<String?>(null) }
    var pendingPhone by remember { mutableStateOf<String?>(null) }
    var adminLoginRequested by remember { mutableStateOf(false) }
    var authExternalError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            isBangla = isBangla,
            onToggleLanguage = onBanglaChange,
            externalError = authExternalError,
            onClearExternalError = { authExternalError = null },
            onPrepareCustomerAuth = { fullName, phone ->
                pendingFullName = fullName
                pendingPhone = phone
                adminLoginRequested = false
                authExternalError = null
            },
            onPrepareAdminAuth = {
                pendingFullName = null
                pendingPhone = null
                adminLoginRequested = true
                authExternalError = null
            },
            onCustomerAuthSuccess = { fullName, phone ->
                pendingFullName = fullName
                pendingPhone = phone
                adminLoginRequested = false
                authExternalError = null
                currentUser = auth.currentUser
            },
            onAdminAuthSuccess = {
                pendingFullName = null
                pendingPhone = null
                adminLoginRequested = true
                authExternalError = null
                currentUser = auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            AuthenticatedSessionRoot(
                user = user,
                auth = auth,
                db = db,
                appUpdateManager = appUpdateManager,
                pendingFullName = pendingFullName,
                pendingPhone = pendingPhone,
                adminLoginRequested = adminLoginRequested,
                isBangla = isBangla,
                onBanglaChange = onBanglaChange,
                onConsumeAuthFlags = {
                    pendingFullName = null
                    pendingPhone = null
                    adminLoginRequested = false
                },
                onUnauthorizedAdminAttempt = { errorMsg ->
                    pendingFullName = null
                    pendingPhone = null
                    adminLoginRequested = false
                    authExternalError = errorMsg
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedSessionRoot(
    user: FirebaseUser,
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    appUpdateManager: AppUpdateManager,
    pendingFullName: String?,
    pendingPhone: String?,
    adminLoginRequested: Boolean,
    isBangla: Boolean,
    onBanglaChange: (Boolean) -> Unit,
    onConsumeAuthFlags: () -> Unit,
    onUnauthorizedAdminAttempt: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messRepo = remember(db, auth) { MessRepository(db, auth) }

    var isResolvingRole by remember(user.uid) { mutableStateOf(true) }
    var isAdmin by remember(user.uid) { mutableStateOf(false) }
    var isRootOwner by remember(user.uid) { mutableStateOf(false) }
    var bootstrapError by remember(user.uid) { mutableStateOf<String?>(null) }
    var previewMemberMode by remember(user.uid) { mutableStateOf(false) }

    LaunchedEffect(user.uid) {
        isResolvingRole = true
        bootstrapError = null

        val adminFlag = messRepo.checkIsAdmin(user)
        if (adminLoginRequested && !adminFlag) {
            signOutUser(context = context, scope = scope) {
                onUnauthorizedAdminAttempt(
                    tr(
                        "Access denied: This account does not have Owner or Admin privileges.",
                        "প্রবেশাধিকার নেই: এই অ্যাকাউন্টটি মালিক বা অ্যাডমিন হিসেবে অনুমোদিত নয়।",
                        isBangla
                    )
                )
            }
            return@LaunchedEffect
        }

        val res = messRepo.ensureUserAndSeedDefaults(
            user = user,
            preferredFullName = pendingFullName,
            preferredPhone = pendingPhone
        )
        res.onSuccess { resolvedAdmin ->
            isAdmin = resolvedAdmin
            isRootOwner = messRepo.isBootstrappedAdmin(user)
            isResolvingRole = false
            onConsumeAuthFlags()
        }.onFailure { err ->
            bootstrapError = err.localizedMessage ?: "Failed to initialize account"
            isResolvingRole = false
        }
    }

    val handleSignOut: () -> Unit = {
        onBanglaChange(false)
        signOutUser(context = context, scope = scope)
    }

    when {
        isResolvingRole -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
        bootstrapError != null -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = bootstrapError ?: "Initialization error",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = handleSignOut) {
                    Text(tr("Sign Out", "সাইন আউট", isBangla))
                }
            }
        }
        isAdmin && !previewMemberMode -> {
            val adminViewModel: AdminViewModel = viewModel(
                key = "admin_${user.uid}",
                factory = viewModelFactory {
                    initializer {
                        AdminViewModel(
                            messRepo = messRepo,
                            adminRepo = AdminOperationsRepository(db, auth),
                            currentUserId = user.uid,
                            isRootOwner = isRootOwner
                        )
                    }
                }
            )
            AdminPortal(
                viewModel = adminViewModel,
                initialIsBangla = isBangla,
                appUpdateManager = appUpdateManager,
                onSwitchToMemberPreview = { previewMemberMode = true },
                onBanglaChange = onBanglaChange,
                onSignOut = handleSignOut
            )
        }
        else -> {
            val customerViewModel: CustomerViewModel = viewModel(
                key = "customer_${user.uid}",
                factory = viewModelFactory {
                    initializer {
                        CustomerViewModel(
                            repository = messRepo,
                            currentUserId = user.uid
                        )
                    }
                }
            )
            CustomerPortal(
                viewModel = customerViewModel,
                userEmail = user.email,
                defaultDisplayName = user.displayName ?: "New Member",
                isAdminPreview = isAdmin && previewMemberMode,
                initialIsBangla = isBangla,
                appUpdateManager = appUpdateManager,
                onExitAdminPreview = { previewMemberMode = false },
                onBanglaChange = onBanglaChange,
                onSignOut = handleSignOut
            )
        }
    }
}
