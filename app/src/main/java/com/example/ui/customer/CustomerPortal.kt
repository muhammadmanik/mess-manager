package com.example.ui.customer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.UiState
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.DailyBillingBreakdownCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MessCard
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SharedMonthSelectorBar
import com.example.ui.components.SharedOlderMonthSelectorDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DangerLight
import com.example.ui.theme.EmeraldBg
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.SurfaceSecondary
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.WarningLight
import com.example.ui.viewmodel.CustomerDashboardData
import com.example.ui.viewmodel.CustomerViewModel
import com.example.update.AppUpdateManager
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr
import kotlinx.coroutines.launch

enum class CustomerTab {
    HOME, ADD_EXTRA, DAILY_BILLS, BILLS, HISTORY, PROFILE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerPortal(
    viewModel: CustomerViewModel,
    userEmail: String?,
    defaultDisplayName: String,
    isAdminPreview: Boolean,
    initialIsBangla: Boolean = false,
    appUpdateManager: AppUpdateManager? = null,
    onExitAdminPreview: () -> Unit,
    onAdminPinVerified: (() -> Unit)? = null,
    onBanglaChange: (Boolean) -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val isUploadingPhoto by viewModel.isUploadingPhoto.collectAsStateWithLifecycle()
    val photoUploadProgress by viewModel.photoUploadProgress.collectAsStateWithLifecycle()
    val photoUploadError by viewModel.photoUploadError.collectAsStateWithLifecycle()
    val extraBillError by viewModel.extraBillError.collectAsStateWithLifecycle()
    val dailyBillError by viewModel.dailyBillError.collectAsStateWithLifecycle()
    val selectedDailyBillPeriod by viewModel.selectedDailyBillPeriod.collectAsStateWithLifecycle()
    val updateUiState = appUpdateManager?.uiState?.collectAsStateWithLifecycle()?.value

    var currentTab by remember { mutableStateOf(CustomerTab.HOME) }
    var showNotifications by remember { mutableStateOf(false) }
    var showAbsenceDialog by remember { mutableStateOf(false) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showAddExtraBillDialog by remember { mutableStateOf(false) }
    var showDailyBillDialog by remember { mutableStateOf(false) }
    var showAddDepositDialog by remember { mutableStateOf(false) }
    var selectedDailyBillMealType by remember { mutableStateOf("breakfast") }
    var editingDailyBill by remember { mutableStateOf<DailyBill?>(null) }
    var deletingDailyBill by remember { mutableStateOf<DailyBill?>(null) }
    var pendingSelectedBillingType by remember { mutableStateOf<BillingType?>(null) }
    var showBillingTypeStepOverride by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val stateData = (uiState as? UiState.Success)?.data
    val custStatus = stateData?.customer?.status
    val isDailyCustomer = stateData?.customer?.isDailyItemized() == true
    val isClosedMember = custStatus == "closed"

    LaunchedEffect(custStatus, isDailyCustomer) {
        if (custStatus == "closed" && currentTab in listOf(CustomerTab.HOME, CustomerTab.ADD_EXTRA, CustomerTab.DAILY_BILLS)) {
            currentTab = CustomerTab.BILLS
        } else if (isDailyCustomer && currentTab == CustomerTab.ADD_EXTRA) {
            currentTab = CustomerTab.DAILY_BILLS
        } else if (!isDailyCustomer && currentTab == CustomerTab.DAILY_BILLS) {
            currentTab = CustomerTab.ADD_EXTRA
        }
    }

    if (isClosedMember && currentTab != CustomerTab.BILLS) {
        BackHandler { currentTab = CustomerTab.BILLS }
    } else if (!isClosedMember && currentTab != CustomerTab.HOME) {
        BackHandler { currentTab = CustomerTab.HOME }
    }

    val accountLang = stateData?.userAccount?.language
    val isBangla = if (accountLang != null) accountLang == "bn" else !isAdminPreview
    LaunchedEffect(accountLang, stateData?.userAccount?.userId) {
        if (accountLang == null && stateData?.userAccount?.userId != null) {
            viewModel.toggleLanguage(true)
        } else if (accountLang != null) {
            val targetBangla = accountLang == "bn"
            if (targetBangla != initialIsBangla) {
                onBanglaChange(targetBangla)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RestaurantMenu,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stateData?.settings?.messName ?: "Mess Manager",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val settings = stateData?.settings
                            val messPhone = settings?.effectiveContactPhone().orEmpty()
                            val messOwner = settings?.effectiveContactName().orEmpty()
                            val contactRole = settings?.effectiveContactRole().orEmpty()
                            val ownerLabel = if (messOwner.isNotBlank() && contactRole.isNotBlank()) {
                                "$messOwner ($contactRole)"
                            } else {
                                messOwner
                            }
                            val contactLine = listOfNotNull(
                                messPhone.takeIf { it.isNotBlank() },
                                ownerLabel.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            if (contactLine.isNotBlank()) {
                                Text(
                                    text = contactLine,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("customer_dashboard_mess_contact")
                                )
                            }
                            if (isAdminPreview) {
                                Text(
                                    text = tr("Member Preview", "সদস্য প্রিভিউ", isBangla),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else if (isClosedMember) {
                                Text(
                                    text = tr("Closed Membership (Read-Only)", "বন্ধ সদস্যপদ (শুধু দেখার জন্য)", isBangla),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SemanticDanger
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (isAdminPreview) {
                        TextButton(onClick = onExitAdminPreview) {
                            Text(tr("Admin", "অ্যাডমিন", isBangla))
                        }
                    }
                    val custId = stateData?.customer?.userId ?: ""
                    val unreadCount = stateData?.notifications?.filter { custId !in it.dismissedBy }?.count { !it.read } ?: 0
                    IconButton(
                        onClick = { showNotifications = true },
                        modifier = Modifier.testTag("customer_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge { Text(unreadCount.toString()) }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (unreadCount > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                                contentDescription = tr("Notifications", "বিজ্ঞপ্তি", isBangla)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            val cust = stateData?.customer
            if (cust != null && (cust.status == "active" || cust.status == "closed") && cust.initialAdvanceCompleted != false) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    val items = if (cust.status == "closed") {
                        listOf(
                            Triple(CustomerTab.BILLS, tr("My Bills", "আমার বিল", isBangla), Icons.AutoMirrored.Filled.ReceiptLong to Icons.AutoMirrored.Outlined.ReceiptLong),
                            Triple(CustomerTab.HISTORY, tr("History", "ইতিহাস", isBangla), Icons.Filled.History to Icons.Outlined.History),
                            Triple(CustomerTab.PROFILE, tr("Profile", "প্রোফাইল", isBangla), Icons.Filled.Person to Icons.Outlined.Person)
                        )
                    } else if (cust.isDailyItemized()) {
                        listOf(
                            Triple(CustomerTab.HOME, tr("Home", "হোম", isBangla), Icons.Filled.Home to Icons.Outlined.Home),
                            Triple(CustomerTab.DAILY_BILLS, tr("Daily Bills", "দৈনিক বিল", isBangla), Icons.Filled.AddCircle to Icons.Outlined.AddCircleOutline),
                            Triple(CustomerTab.BILLS, tr("My Bills", "আমার বিল", isBangla), Icons.AutoMirrored.Filled.ReceiptLong to Icons.AutoMirrored.Outlined.ReceiptLong),
                            Triple(CustomerTab.HISTORY, tr("History", "ইতিহাস", isBangla), Icons.Filled.History to Icons.Outlined.History),
                            Triple(CustomerTab.PROFILE, tr("Profile", "প্রোফাইল", isBangla), Icons.Filled.Person to Icons.Outlined.Person)
                        )
                    } else {
                        listOf(
                            Triple(CustomerTab.HOME, tr("Home", "হোম", isBangla), Icons.Filled.Home to Icons.Outlined.Home),
                            Triple(CustomerTab.ADD_EXTRA, tr("Extra", "অতিরিক্ত", isBangla), Icons.Filled.AddCircle to Icons.Outlined.AddCircleOutline),
                            Triple(CustomerTab.BILLS, tr("My Bills", "আমার বিল", isBangla), Icons.AutoMirrored.Filled.ReceiptLong to Icons.AutoMirrored.Outlined.ReceiptLong),
                            Triple(CustomerTab.HISTORY, tr("History", "ইতিহাস", isBangla), Icons.Filled.History to Icons.Outlined.History),
                            Triple(CustomerTab.PROFILE, tr("Profile", "প্রোফাইল", isBangla), Icons.Filled.Person to Icons.Outlined.Person)
                        )
                    }
                    items.forEach { (tab, label, icons) ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) icons.first else icons.second,
                                    contentDescription = label
                                )
                            },
                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = EmeraldLight
                            ),
                            modifier = Modifier.testTag("bottom_nav_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val state = uiState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                is UiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        EmptyStateCard(
                            title = tr("Unable to load data", "ডেটা লোড করা যায়নি", isBangla),
                            subtitle = state.message
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onSignOut) {
                            Text(tr("Sign Out", "সাইন আউট", isBangla))
                        }
                    }
                }
                is UiState.Success -> {
                    val data = state.data
                    val customer = data.customer
                    when {
                        customer == null && isAdminPreview -> {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 520.dp)
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                EmptyStateCard(
                                    title = tr("Admin Member Preview", "অ্যাডমিন সদস্য প্রিভিউ", isBangla),
                                    subtitle = tr(
                                        "No customer membership profile is attached to this Admin account.",
                                        "এই অ্যাডমিন অ্যাকাউন্টের সাথে কোনো সদস্য প্রোফাইল যুক্ত নেই।",
                                        isBangla
                                    )
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(onClick = onExitAdminPreview) {
                                    Text(tr("Return to Admin Portal", "অ্যাডমিন পোর্টালে ফিরে যান", isBangla))
                                }
                            }
                        }
                        customer == null -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = tr("Loading your member profile...", "প্রোফাইল লোড হচ্ছে...", isBangla),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    TextButton(onClick = onSignOut) {
                                        Text(tr("Sign Out", "সাইন আউট", isBangla))
                                    }
                                }
                            }
                        }
                        (showBillingTypeStepOverride && customer.initialAdvanceCompleted == false) ||
                            (
                                customer.effectiveBillingTypeOrNull() == null &&
                                    pendingSelectedBillingType == null &&
                                    customer.packageId.isBlank() &&
                                    customer.initialAdvanceCompleted != true &&
                                    customer.status !in listOf("rejected", "closed")
                            ) -> {
                            CustomerBillingTypeSelectionScreen(
                                customer = customer,
                                packages = data.packages,
                                isBangla = isBangla,
                                isSubmitting = isSubmitting,
                                initialSelectedType = pendingSelectedBillingType ?: customer.effectiveBillingTypeOrNull(),
                                onSelectBillingType = { chosenType ->
                                    pendingSelectedBillingType = chosenType
                                    showBillingTypeStepOverride = false
                                },
                                onVerifyAdminPin = if (onAdminPinVerified != null) {
                                    { pin, cb -> viewModel.verifyAdminRegistrationPin(pin, cb) }
                                } else null,
                                onAdminPinVerified = onAdminPinVerified,
                                onSignOut = onSignOut
                            )
                        }
                        customer.initialAdvanceCompleted == false -> {
                            val existingDep = data.securityDeposit
                            val isPendingResubmission = customer.depositRequestStatus == "rejected" ||
                                (customer.effectiveSecurityDepositPoisha() > 0L && existingDep != null)
                            val activeBillingType = pendingSelectedBillingType ?: customer.effectiveBillingTypeOrNull()
                            CustomerFirstTimeAdvanceScreen(
                                customer = customer,
                                packages = data.packages,
                                isBangla = isBangla,
                                isSubmitting = isSubmitting || isUploadingPhoto,
                                uploadProgress = photoUploadProgress,
                                uploadError = photoUploadError,
                                onClearUploadError = viewModel::clearPhotoUploadError,
                                isResubmission = isPendingResubmission,
                                initialDepositPoisha = if (isPendingResubmission) {
                                    maxOf(
                                        existingDep?.originalAmountPoisha ?: 0L,
                                        customer.effectiveSecurityDepositPoisha()
                                    )
                                } else {
                                    0L
                                },
                                initialMealStartDate = if (isPendingResubmission) {
                                    existingDep?.mealStartingDate?.takeIf { it.isNotBlank() }
                                        ?: customer.mealStartingDate
                                } else {
                                    ""
                                },
                                initialPaymentMethod = if (isPendingResubmission) {
                                    existingDep?.paymentMethod?.takeIf { it.isNotBlank() } ?: "cash"
                                } else {
                                    "cash"
                                },
                                rejectionReason = if (isPendingResubmission) {
                                    customer.securityDepositRejectionReason ?: existingDep?.rejectionReason
                                } else {
                                    null
                                },
                                selectedBillingTypeOverride = activeBillingType,
                                onBackToPackageSelection = {
                                    if (pendingSelectedBillingType == null) {
                                        pendingSelectedBillingType = customer.effectiveBillingTypeOrNull()
                                    }
                                    showBillingTypeStepOverride = true
                                },
                                onCancelResubmission = null,
                                onSubmitResubmission = if (isPendingResubmission) {
                                    { chosenType, selectedPkg, amountPoisha, mealStartDate, method, txRef, photoUri ->
                                        viewModel.resubmitSecurityDepositRequest(
                                            context = context,
                                            customer = customer,
                                            chosenBillingType = chosenType,
                                            selectedPackage = selectedPkg,
                                            advanceAmountPoisha = amountPoisha,
                                            mealStartingDate = mealStartDate,
                                            paymentMethod = method,
                                            transactionRef = txRef,
                                            profileImageUri = photoUri
                                        )
                                    }
                                } else {
                                    null
                                },
                                onSubmitAdvanceSetup = { selectedPkg, amountPoisha, mealStartDate, method, txRef, photoUri ->
                                    viewModel.submitInitialAdvanceSetup(
                                        context = context,
                                        customer = customer,
                                        selectedPackage = selectedPkg,
                                        advanceAmountPoisha = amountPoisha,
                                        mealStartingDate = mealStartDate,
                                        paymentMethod = method,
                                        transactionRef = txRef,
                                        profileImageUri = photoUri,
                                        chosenBillingType = activeBillingType
                                    )
                                },
                                onSignOut = onSignOut,
                                paymentAccounts = data.paymentAccounts
                            )
                        }
                        customer.status == "pending" -> {
                            CustomerPendingScreen(
                                data = data,
                                customer = customer,
                                isBangla = isBangla,
                                isSubmitting = isSubmitting,
                                onUpdateContact = { name, phone, done ->
                                    viewModel.submitProfileChangeRequest(
                                        customer = customer,
                                        requestedName = name,
                                        requestedPhone = phone,
                                        reason = null,
                                        onDone = done
                                    )
                                },
                                onRequestPhoneChange = { newPhone, done ->
                                    viewModel.submitProfileChangeRequest(
                                        customer = customer,
                                        requestedName = customer.fullName,
                                        requestedPhone = newPhone,
                                        reason = null,
                                        onDone = done
                                    )
                                },
                                onToggleLanguage = { viewModel.toggleLanguage(it) },
                                onSignOut = onSignOut
                            )
                        }
                        customer.status !in listOf("active", "closed") -> {
                            CustomerInactiveScreen(
                                customer = customer,
                                messPhone = data.settings.phone,
                                messOwnerName = data.settings.messName,
                                isBangla = isBangla,
                                // Keep resubmission locked while rejected; Admin moves Rejected -> Pending to reopen it.
                                onResubmitDeposit = null,
                                onSignOut = onSignOut
                            )
                        }
                        else -> {
                            val isClosed = customer.status == "closed"
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .fillMaxSize()
                            ) {
                                if (isClosed) {
                                    Surface(
                                        color = DangerLight.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, SemanticDanger.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Info,
                                                contentDescription = null,
                                                tint = SemanticDanger,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = tr("Membership Closed (Read-Only)", "সদস্যপদ বন্ধ (শুধুমাত্র দেখার জন্য)", isBangla),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SemanticDanger
                                                )
                                                Text(
                                                    text = tr(
                                                        "Left on ${BillingCalculator.formatDisplayDate(customer.leavingDate)}. You can view final bills, history, and Security Deposit / জামানত refund details.",
                                                        "সদস্যপদ সমাপ্তির তারিখ: ${BillingCalculator.formatDisplayDate(customer.leavingDate)}। আপনি চূড়ান্ত বিল, ইতিহাস ও জামানত ফেরতের তথ্য দেখতে পারবেন।",
                                                        isBangla
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            StatusBadge(status = "closed", isBangla = isBangla)
                                        }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    when (currentTab) {
                                        CustomerTab.HOME -> {
                                            if (isClosed) {
                                                CustomerBillsScreen(
                                                    data = data,
                                                    customer = customer,
                                                    isBangla = isBangla,
                                                    readOnly = true,
                                                    onSelectMonth = viewModel::selectMonth,
                                                    onSelectAllTime = viewModel::selectAllTime,
                                                    onSubmitPaymentClick = {}
                                                )
                                            } else {
                                                CustomerHomeScreen(
                                                    data = data,
                                                    customer = customer,
                                                    isBangla = isBangla,
                                                    onSelectMonth = viewModel::selectMonth,
                                                    onSelectAllTime = viewModel::selectAllTime,
                                                    onQuickAddExtra = {
                                                        viewModel.clearExtraBillError()
                                                        showAddExtraBillDialog = true
                                                    },
                                                    onQuickAddDailyBill = {
                                                        viewModel.clearDailyBillError()
                                                        editingDailyBill = null
                                                        showDailyBillDialog = true
                                                    },
                                                    onQuickAbsence = {
                                                        if (data.isMonthlyAbsenceLimitReached) {
                                                            coroutineScope.launch {
                                                                snackbarHostState.showSnackbar(BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN)
                                                            }
                                                        } else {
                                                            showAbsenceDialog = true
                                                        }
                                                    },
                                                    onQuickPayment = { showPaymentDialog = true },
                                                    onViewBill = { currentTab = CustomerTab.BILLS },
                                                    onViewDailyBills = { currentTab = CustomerTab.DAILY_BILLS }
                                                )
                                            }
                                        }
                                        CustomerTab.ADD_EXTRA -> {
                                            if (isClosed) {
                                                CustomerBillsScreen(
                                                    data = data,
                                                    customer = customer,
                                                    isBangla = isBangla,
                                                    readOnly = true,
                                                    onSelectMonth = viewModel::selectMonth,
                                                    onSelectAllTime = viewModel::selectAllTime,
                                                    onSubmitPaymentClick = {}
                                                )
                                            } else if (customer.isDailyItemized()) {
                                                CustomerDailyBillsScreen(
                                                    data = data,
                                                    customer = customer,
                                                    selectedPeriod = selectedDailyBillPeriod,
                                                    isBangla = isBangla,
                                                    readOnly = false,
                                                    onSelectPeriod = viewModel::selectDailyBillPeriod,
                                                    onAddBillClick = {
                                                        viewModel.clearDailyBillError()
                                                        editingDailyBill = null
                                                        showDailyBillDialog = true
                                                    },
                                                    onEditBillClick = { billToEdit ->
                                                        viewModel.clearDailyBillError()
                                                        editingDailyBill = billToEdit
                                                        showDailyBillDialog = true
                                                    },
                                                    onDeleteBillClick = { billToDelete ->
                                                        deletingDailyBill = billToDelete
                                                    }
                                                )
                                            } else {
                                                CustomerExtraBillsScreen(
                                                    data = data,
                                                    isBangla = isBangla,
                                                    onSelectMonth = viewModel::selectMonth,
                                                    onSelectAllTime = viewModel::selectAllTime,
                                                    onAddBillClick = {
                                                        viewModel.clearExtraBillError()
                                                        showAddExtraBillDialog = true
                                                    }
                                                )
                                            }
                                        }
                                        CustomerTab.DAILY_BILLS -> {
                                            if (isClosed) {
                                                CustomerBillsScreen(
                                                    data = data,
                                                    customer = customer,
                                                    isBangla = isBangla,
                                                    readOnly = true,
                                                    onSelectMonth = viewModel::selectMonth,
                                                    onSelectAllTime = viewModel::selectAllTime,
                                                    onSubmitPaymentClick = {}
                                                )
                                            } else {
                                                CustomerDailyBillsScreen(
                                                    data = data,
                                                    customer = customer,
                                                    selectedPeriod = selectedDailyBillPeriod,
                                                    isBangla = isBangla,
                                                    readOnly = false,
                                                    onSelectPeriod = viewModel::selectDailyBillPeriod,
                                                    onAddBillClick = {
                                                        viewModel.clearDailyBillError()
                                                        editingDailyBill = null
                                                        showDailyBillDialog = true
                                                    },
                                                    onEditBillClick = { billToEdit ->
                                                        viewModel.clearDailyBillError()
                                                        editingDailyBill = billToEdit
                                                        showDailyBillDialog = true
                                                    },
                                                    onDeleteBillClick = { billToDelete ->
                                                        deletingDailyBill = billToDelete
                                                    }
                                                )
                                            }
                                        }
                                        CustomerTab.BILLS -> CustomerBillsScreen(
                                            data = data,
                                            customer = customer,
                                            isBangla = isBangla,
                                            readOnly = isClosed,
                                            onSelectMonth = viewModel::selectMonth,
                                            onSelectAllTime = viewModel::selectAllTime,
                                            onSubmitPaymentClick = { if (!isClosed) showPaymentDialog = true },
                                            onAddDepositClick = { if (!isClosed) showAddDepositDialog = true }
                                        )
                                        CustomerTab.HISTORY -> CustomerHistoryScreen(
                                            data = data,
                                            isBangla = isBangla,
                                            readOnly = isClosed,
                                            onSelectMonth = viewModel::selectMonth,
                                            onSelectAllTime = viewModel::selectAllTime,
                                            onRequestAbsenceClick = {
                                                if (!isClosed) {
                                                    if (data.isMonthlyAbsenceLimitReached) {
                                                        coroutineScope.launch {
                                                            snackbarHostState.showSnackbar(BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN)
                                                        }
                                                    } else {
                                                        showAbsenceDialog = true
                                                    }
                                                }
                                            },
                                            onSubmitPaymentClick = { if (!isClosed) showPaymentDialog = true }
                                        )
                                        CustomerTab.PROFILE -> CustomerProfileScreen(
                                            data = data,
                                            customer = customer,
                                            isBangla = isBangla,
                                            isSubmitting = isSubmitting,
                                            isUploadingPhoto = isUploadingPhoto,
                                            uploadProgress = photoUploadProgress,
                                            uploadError = photoUploadError,
                                            onClearUploadError = viewModel::clearPhotoUploadError,
                                            isAdminPreview = isAdminPreview,
                                            readOnly = isClosed,
                                            updateUiState = updateUiState,
                                            onCheckForUpdates = { appUpdateManager?.checkManually() },
                                            onStartUpdate = {
                                                appUpdateManager?.reopenAvailableUpdateDialog()
                                                appUpdateManager?.startUpdateDownload()
                                            },
                                            onCancelUpdateDownload = { appUpdateManager?.cancelDownload() },
                                            onToggleLanguage = viewModel::toggleLanguage,
                                            onUpdateContact = { name, phone, done ->
                                                if (!isClosed) {
                                                    viewModel.submitProfileChangeRequest(
                                                        customer = customer,
                                                        requestedName = name,
                                                        requestedPhone = phone,
                                                        reason = null,
                                                        onDone = done
                                                    )
                                                } else done()
                                            },
                                            onUpdateProfilePhoto = if (!isClosed) {
                                                { uri, done ->
                                                    viewModel.updateProfilePhoto(context, customer, uri) { res ->
                                                        if (res.isSuccess) done()
                                                    }
                                                }
                                            } else null,
                                            onRequestPhoneChange = if (!isClosed) {
                                                { newPhone, done ->
                                                    viewModel.submitProfileChangeRequest(
                                                        customer = customer,
                                                        requestedName = customer.fullName,
                                                        requestedPhone = newPhone,
                                                        reason = null,
                                                        onDone = done
                                                    )
                                                }
                                            } else null,
                                            onAddDepositClick = { if (!isClosed) showAddDepositDialog = true },
                                            onExitAdminPreview = onExitAdminPreview,
                                            onSignOut = onSignOut
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showNotifications) {
                        CustomerNotificationsDialog(
                            data = data,
                            currentUserId = data.customer?.userId ?: "",
                            isBangla = isBangla,
                            onMarkRead = viewModel::markNotificationRead,
                            onDismissNotification = viewModel::dismissNotification,
                            onRestoreNotification = viewModel::restoreNotification,
                            onDismiss = { showNotifications = false }
                        )
                    }

                    if (showAbsenceDialog && customer != null && customer.status == "active" && !customer.isDailyItemized() && !data.isMonthlyAbsenceLimitReached) {
                        SubmitAbsenceDialog(
                            isBangla = isBangla,
                            isSubmitting = isSubmitting,
                            defaultMode = data.settings.absenceMode,
                            existingAbsenceRequests = data.absenceRequests,
                            customer = customer,
                            onDismiss = { showAbsenceDialog = false },
                            onSubmit = { startDate, endDate, days, type, meals, reason ->
                                viewModel.submitAbsence(customer, startDate, endDate, days, type, meals, reason) {
                                    showAbsenceDialog = false
                                }
                            }
                        )
                    }

                    if (showPaymentDialog && customer != null && customer.status == "active") {
                        SubmitPaymentDialog(
                            billingMonth = data.selectedMonth,
                            suggestedDuePoisha = data.activeBillSummary?.remainingDuePoisha ?: customer.packagePricePoisha,
                            isBangla = isBangla,
                            isSubmitting = isSubmitting,
                            onDismiss = { showPaymentDialog = false },
                            onSubmit = { amountPoisha, method, type, senderVal, date, notes ->
                                val isBank = method.equals("bank_transfer", ignoreCase = true)
                                viewModel.submitPaymentRequest(
                                    customer = customer,
                                    billingMonth = data.selectedMonth,
                                    amountPoisha = amountPoisha,
                                    paymentMethod = method,
                                    paymentType = type,
                                    transactionRef = null,
                                    paymentDate = date,
                                    notes = notes,
                                    senderNumber = if (!isBank && method != "cash") senderVal else null,
                                    senderAccount = if (isBank) senderVal else null
                                ) {
                                    showPaymentDialog = false
                                }
                            }
                        )
                    }

                    if (showAddExtraBillDialog && customer != null && customer.status == "active" && !customer.isDailyItemized()) {
                        AddExtraBillDialog(
                            data = data,
                            isBangla = isBangla,
                            isSubmitting = isSubmitting,
                            submissionError = extraBillError,
                            onClearError = viewModel::clearExtraBillError,
                            onDismiss = {
                                viewModel.clearExtraBillError()
                                showAddExtraBillDialog = false
                            },
                            onSubmitBatch = { date, mealType, items, note, groupId ->
                                viewModel.submitExtraFoodBatch(
                                    customer = customer,
                                    entryDate = date,
                                    mealType = mealType,
                                    items = items,
                                    note = note,
                                    submissionGroupId = groupId
                                ) {
                                    viewModel.clearExtraBillError()
                                    showAddExtraBillDialog = false
                                }
                            }
                        )
                    }

                    if (showDailyBillDialog && customer != null && customer.status == "active" && customer.isDailyItemized()) {
                        DailyBillEditorDialog(
                            recentCustomItems = data.effectiveRecentCustomItems,
                            editingBill = editingDailyBill,
                            isBangla = isBangla,
                            isSubmitting = isSubmitting,
                            submissionError = dailyBillError,
                            onClearError = viewModel::clearDailyBillError,
                            onDismiss = {
                                viewModel.clearDailyBillError()
                                editingDailyBill = null
                                selectedDailyBillMealType = "breakfast"
                                showDailyBillDialog = false
                            },
                            onMealTypeSelected = { slot ->
                                selectedDailyBillMealType = slot
                            },
                            onSubmit = { billDate, items, note, token ->
                                val targetEdit = editingDailyBill
                                val mealType = selectedDailyBillMealType
                                if (targetEdit != null) {
                                    viewModel.updateDailyBill(
                                        customer = customer,
                                        bill = targetEdit,
                                        billDate = billDate,
                                        items = items,
                                        note = note,
                                        mealType = mealType
                                    ) {
                                        viewModel.clearDailyBillError()
                                        editingDailyBill = null
                                        selectedDailyBillMealType = "breakfast"
                                        showDailyBillDialog = false
                                    }
                                } else {
                                    viewModel.submitDailyBill(
                                        customer = customer,
                                        billDate = billDate,
                                        items = items,
                                        note = note,
                                        submissionToken = token,
                                        mealType = mealType
                                    ) {
                                        viewModel.clearDailyBillError()
                                        selectedDailyBillMealType = "breakfast"
                                        showDailyBillDialog = false
                                    }
                                }
                            }
                        )
                    }

                    if (showAddDepositDialog && customer != null && customer.status == "active") {
                        AddSecurityDepositDialog(
                            customerName = customer.fullName,
                            currentTotalDepositPoisha = data.securityDeposit?.originalAmountPoisha ?: customer.effectiveSecurityDepositPoisha(),
                            isBangla = isBangla,
                            isSubmitting = isSubmitting,
                            onDismiss = { showAddDepositDialog = false },
                            onSubmit = { amountPoisha, method, sender, date, notes ->
                                viewModel.submitAdditionalSecurityDeposit(
                                    customer = customer,
                                    amountPoisha = amountPoisha,
                                    paymentMethod = method,
                                    senderOrAccount = sender,
                                    paymentDate = date,
                                    notes = notes
                                ) {
                                    showAddDepositDialog = false
                                }
                            }
                        )
                    }

                    deletingDailyBill?.let { targetDelete ->
                        if (customer != null && customer.status == "active" && customer.isDailyItemized()) {
                            DeleteDailyBillConfirmDialog(
                                bill = targetDelete,
                                isBangla = isBangla,
                                isSubmitting = isSubmitting,
                                onDismiss = { deletingDailyBill = null },
                                onConfirm = {
                                    viewModel.deleteDailyBill(customer, targetDelete) {
                                        deletingDailyBill = null
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerPeriodSelectorBar(
    availableMonths: List<String>,
    selectedMonth: String,
    isAllTimeSelected: Boolean,
    isBangla: Boolean,
    onSelectAllTime: () -> Unit,
    onSelectMonth: (String) -> Unit,
    modifier: Modifier = Modifier,
    currentMonth: String = BillingCalculator.currentBillingMonth(),
    allTimeLabel: String = tr("All Time", "সর্বমোট", isBangla)
) {
    val partition = remember(availableMonths, currentMonth) {
        com.example.ui.components.partitionMonthsForSelector(
            months = availableMonths + listOf(currentMonth),
            currentMonth = currentMonth,
            maxVisible = 12
        )
    }
    var showOlderMonthsDialog by remember { mutableStateOf(false) }

    SharedMonthSelectorBar(
        visibleMonths = partition.visibleMonths,
        selectedMonth = selectedMonth,
        isAllTimeSelected = isAllTimeSelected,
        isBangla = isBangla,
        onSelectMonth = onSelectMonth,
        modifier = modifier.testTag("customer_period_selector_bar"),
        olderMonths = partition.olderMonths,
        currentMonth = partition.effectiveCurrentMonth,
        includeAllTimeFirst = true,
        onSelectAllTime = onSelectAllTime,
        allTimeLabel = allTimeLabel,
        onOpenOlderMonthPicker = { showOlderMonthsDialog = true },
        alwaysShowOlderMonthsButton = true,
        allTimeChipTestTag = "customer_all_time_chip",
        monthChipTagPrefix = "customer_month_chip",
        olderMonthButtonTestTag = "customer_older_month_button"
    )

    if (showOlderMonthsDialog) {
        val startMonth = partition.olderMonths.lastOrNull()
            ?: partition.visibleMonths.lastOrNull()
            ?: partition.effectiveCurrentMonth
        SharedOlderMonthSelectorDialog(
            olderMonths = partition.olderMonths,
            selectedMonth = selectedMonth,
            isAllTimeSelected = isAllTimeSelected,
            accountingStartMonth = startMonth,
            currentReferenceMonth = partition.effectiveCurrentMonth,
            isBangla = isBangla,
            onSelectMonth = onSelectMonth,
            onSelectCurrentMonth = { onSelectMonth(partition.effectiveCurrentMonth) },
            onDismiss = { showOlderMonthsDialog = false }
        )
    }
}

@Composable
fun CustomerHomeScreen(
    data: CustomerDashboardData,
    customer: CustomerProfile,
    isBangla: Boolean,
    onSelectMonth: (String) -> Unit = {},
    onSelectAllTime: () -> Unit = {},
    onQuickAddExtra: () -> Unit,
    onQuickAddDailyBill: () -> Unit = {},
    onQuickAbsence: () -> Unit,
    onQuickPayment: () -> Unit,
    onViewBill: () -> Unit,
    onViewDailyBills: () -> Unit = {}
) {
    val isDailyItemized = customer.isDailyItemized()
    val isAllTime = data.isAllTimeSelected
    val activeMonth = data.activeSelectedMonth
    val allTime = if (isAllTime) data.allTimeOverview else null
    val bill = data.activeBillSummary
    val monthSummary = data.activeMonthSummary

    val duePoisha = allTime?.remainingDuePoisha ?: bill?.remainingDuePoisha ?: customer.packagePricePoisha
    val advanceCredit = allTime?.advanceCreditPoisha ?: bill?.advanceCreditPoisha ?: customer.creditBalancePoisha
    val displayTotalBillPoisha = allTime?.totalBillPoisha ?: bill?.finalBillPoisha ?: customer.packagePricePoisha
    val displayPaidPoisha = allTime?.totalPaidPoisha ?: bill?.totalPaidPoisha ?: 0L
    val displayExtraFoodPoisha = allTime?.totalExtraFoodPoisha ?: bill?.extraFoodTotalPoisha ?: 0L
    val displayDailyBillsPoisha = allTime?.totalDailyBillsPoisha ?: monthSummary?.dailyBillsPoisha ?: bill?.dailyBillsTotalPoisha ?: 0L
    val displayPackageAccruedPoisha = allTime?.totalPackageAccruedPoisha
        ?: monthSummary?.adjustedPackageBillPoisha
        ?: (bill?.packagePricePoisha ?: customer.packagePricePoisha)
    val heroStatus = allTime?.status ?: bill?.status ?: "open"

    val startFloor = data.customerMinimumStartMonth
    val endCap = data.availableMonths.firstOrNull() ?: data.currentReferenceMonth
    val scopedEntries = remember(data.extraFoodEntries, isAllTime, activeMonth, startFloor, endCap, data.currentReferenceToday) {
        data.extraFoodEntries.filter { e ->
            e.status != "deleted" && if (isAllTime) {
                e.billingMonth in startFloor..endCap &&
                    (!BillingCalculator.isValidIsoDate(e.entryDate) || e.entryDate <= data.currentReferenceToday)
            } else {
                e.billingMonth == activeMonth
            }
        }
    }
    val recentEntries = scopedEntries.take(5)

    val scopedDailyBills = remember(data.dailyBills, isAllTime, activeMonth, startFloor, endCap, data.currentReferenceToday) {
        data.dailyBills.filter { b ->
            b.status != "deleted" && if (isAllTime) {
                b.billingMonth in startFloor..endCap &&
                    (!BillingCalculator.isValidIsoDate(b.billDate) || b.billDate <= data.currentReferenceToday)
            } else {
                b.billingMonth == activeMonth
            }
        }.sortedWith(
            compareByDescending<DailyBill> { it.billDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    }
    val recentDailyBills = scopedDailyBills.take(5)
    val scopedDailyBillItemCount = remember(scopedDailyBills) {
        scopedDailyBills.sumOf { it.effectiveItemCount() }
    }

    val absenceLimitReached = data.isMonthlyAbsenceLimitReached
    val approvedAbsenceDaysUsed = data.currentMonthApprovedAbsenceDays
    val periodDisplayLabel = if (isAllTime) {
        tr("All Time", "সর্বমোট", isBangla)
    } else {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_home_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CustomerAvatar(
                    name = customer.fullName,
                    imageUrl = customer.profileImageUrl,
                    size = 48.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Assalamu Alaikum, ${customer.fullName}", "আসসালামু আলাইকুম, ${customer.fullName}", isBangla),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isDailyItemized) {
                            "${MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla)} • $periodDisplayLabel"
                        } else {
                            "${customer.packageName} • $periodDisplayLabel"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("customer_selected_period_label")
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            CustomerPeriodSelectorBar(
                availableMonths = data.availableMonths,
                selectedMonth = activeMonth,
                isAllTimeSelected = isAllTime,
                isBangla = isBangla,
                onSelectAllTime = onSelectAllTime,
                onSelectMonth = onSelectMonth,
                currentMonth = data.currentReferenceMonth
            )
        }

        // Prominent Outstanding Balance Hero Card
        item {
            MessCard(
                onClick = onViewBill,
                containerColor = if (duePoisha > 0) MaterialTheme.colorScheme.surface else EmeraldBg,
                borderColor = if (duePoisha > 0) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("customer_hero_balance_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (advanceCredit > 0L) {
                            tr("Advance Credit Balance", "অগ্রিম ক্রেডিট ব্যালেন্স", isBangla)
                        } else {
                            tr("Remaining Outstanding Due", "বর্তমান বকেয়া", isBangla)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusBadge(
                        status = heroStatus,
                        isBangla = isBangla
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (advanceCredit > 0L) {
                        BillingCalculator.formatBdt(advanceCredit)
                    } else {
                        BillingCalculator.formatBdt(duePoisha)
                    },
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (duePoisha > 0L) SemanticDanger else SemanticSuccess,
                    modifier = Modifier.testTag("customer_hero_due_value")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${tr("Total Bill", "মোট বিল", isBangla)}: ${BillingCalculator.formatBdt(displayTotalBillPoisha)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("customer_hero_total_bill")
                    )
                    Text(
                        text = "${tr("Paid", "পরিশোধিত", isBangla)}: ${BillingCalculator.formatBdt(displayPaidPoisha)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = SemanticSuccess,
                        modifier = Modifier.testTag("customer_hero_total_paid")
                    )
                }
            }
        }

        if (isDailyItemized) {
            // Daily Bill System Quick Actions (No Extra Food / No Absence Request)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        title = tr("Add Daily Bill", "দৈনিক বিল যোগ", isBangla),
                        icon = Icons.Outlined.Add,
                        bg = EmeraldLight,
                        fg = MaterialTheme.colorScheme.primary,
                        onClick = onQuickAddDailyBill,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_add_daily_bill")
                    )
                    QuickActionTile(
                        title = tr("Pay Bill", "পেমেন্ট", isBangla),
                        icon = Icons.Outlined.Payments,
                        bg = InfoLight,
                        fg = SemanticInfo,
                        onClick = onQuickPayment,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_payment")
                    )
                }
            }

            if (allTime != null) {
                item {
                    MessCard(
                        containerColor = SurfaceSecondary,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        modifier = Modifier.testTag("customer_all_time_summary_card")
                    ) {
                        Text(
                            text = tr("All Time Accounting Summary", "সর্বমোট হিসাবের সারসংক্ষেপ", isBangla),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${BillingCalculator.formatMonthLabel(allTime.startMonth, isBangla)} → ${BillingCalculator.formatMonthLabel(allTime.endMonth, isBangla)} • ${allTime.monthsCount} ${tr("month(s)", "মাস", isBangla)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tr(
                                "${allTime.totalDailyBillEntries} daily bill entry(s) • ${allTime.totalDailyBillItemCount} food item(s) recorded",
                                "${allTime.totalDailyBillEntries}টি দৈনিক বিল এন্ট্রি • ${allTime.totalDailyBillItemCount}টি খাবারের আইটেম",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Daily Bill System Summary Metrics Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            title = if (isAllTime) {
                                tr("Total Food Bills", "মোট খাবারের বিল", isBangla)
                            } else {
                                tr("This Month Food Bill", "চলতি মাসের খাবার বিল", isBangla)
                            },
                            value = BillingCalculator.formatBdt(displayDailyBillsPoisha),
                            subtitle = periodDisplayLabel,
                            icon = Icons.Outlined.RestaurantMenu,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_kpi_daily_bills_total")
                        )
                        MetricCard(
                            title = tr("Items Recorded", "মোট আইটেম", isBangla),
                            value = scopedDailyBillItemCount.toString(),
                            subtitle = tr("${scopedDailyBills.size} bill(s)", "${scopedDailyBills.size}টি বিল", isBangla),
                            icon = Icons.Outlined.Add,
                            accentColor = SemanticInfo,
                            accentBg = InfoLight,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_kpi_daily_bill_items")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            title = tr("Total Paid", "মোট পরিশোধ", isBangla),
                            value = BillingCalculator.formatBdt(displayPaidPoisha),
                            subtitle = "${tr("Verified", "যাচাইকৃত", isBangla)} • $periodDisplayLabel",
                            icon = Icons.Outlined.Payments,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_kpi_total_paid")
                        )
                        MetricCard(
                            title = tr("Security Deposit", "জামানত (আলাদা)", isBangla),
                            value = BillingCalculator.formatBdt(
                                data.securityDeposit?.remainingAmountPoisha ?: customer.effectiveRemainingDepositPoisha()
                            ),
                            subtitle = tr("Held separately", "আলাদা সংরক্ষিত", isBangla),
                            icon = Icons.Outlined.Info,
                            accentColor = MaterialTheme.colorScheme.primary,
                            accentBg = EmeraldLight,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("customer_kpi_security_deposit")
                        )
                    }
                }
            }

            // Recent Daily Bills
            item {
                SectionHeader(
                    title = tr("Recent Daily Bills", "সাম্প্রতিক দৈনিক বিল", isBangla),
                    actionLabel = tr("View All", "সব দেখুন", isBangla),
                    onActionClick = onViewDailyBills
                )
            }

            if (recentDailyBills.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = if (isAllTime) {
                            tr("No daily bills recorded", "কোনো দৈনিক বিল নেই", isBangla)
                        } else {
                            tr("No daily bills in $periodDisplayLabel", "$periodDisplayLabel-এ কোনো দৈনিক বিল নেই", isBangla)
                        },
                        subtitle = tr(
                            "Tap Add Daily Bill above to record what you ate.",
                            "আপনি যা খেয়েছেন তা যোগ করতে ওপরের দৈনিক বিল যোগ করুন বাটনে ট্যাপ করুন।",
                            isBangla
                        )
                    )
                }
            } else {
                items(recentDailyBills, key = { it.id }) { dBill ->
                    DailyBillEntryCard(
                        bill = dBill,
                        isBangla = isBangla,
                        canModify = false,
                        onCardClick = onViewDailyBills,
                        onEditClick = {},
                        onDeleteClick = {}
                    )
                }
            }
        } else {
            // Quick Actions Row + Monthly Absence Cap Warning Banner (Monthly Package System)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionTile(
                            title = tr("Add Extra", "অতিরিক্ত খাবার", isBangla),
                            icon = Icons.Outlined.Add,
                            bg = EmeraldLight,
                            fg = MaterialTheme.colorScheme.primary,
                            onClick = onQuickAddExtra,
                            modifier = Modifier.weight(1f).testTag("quick_add_extra")
                        )
                        QuickActionTile(
                            title = tr("Absence", "ছুটির আবেদন", isBangla),
                            icon = Icons.Outlined.EventBusy,
                            bg = WarningLight,
                            fg = SemanticWarning,
                            enabled = !absenceLimitReached,
                            onClick = onQuickAbsence,
                            modifier = Modifier.weight(1f).testTag("quick_absence")
                        )
                        QuickActionTile(
                            title = tr("Pay Bill", "পেমেন্ট", isBangla),
                            icon = Icons.Outlined.Payments,
                            bg = InfoLight,
                            fg = SemanticInfo,
                            onClick = onQuickPayment,
                            modifier = Modifier.weight(1f).testTag("quick_payment")
                        )
                    }
                    if (absenceLimitReached) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = WarningLight.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("absence_limit_reached_banner")
                        ) {
                            Text(
                                text = BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = SemanticWarning,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    } else if (approvedAbsenceDaysUsed > 0) {
                        Text(
                            text = BillingCalculator.formatAbsenceAllowanceMessageBn(
                                usedDays = approvedAbsenceDaysUsed,
                                remainingDays = data.currentMonthRemainingAbsenceDays
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("absence_allowance_status_text")
                        )
                    }
                }
            }

            // Daily Prorated Billing Breakdown Card (Selected Month) OR All Time Period Summary Card
            if (allTime != null) {
                item {
                    MessCard(
                        containerColor = SurfaceSecondary,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        modifier = Modifier.testTag("customer_all_time_summary_card")
                    ) {
                        Text(
                            text = tr("All Time Accounting Summary", "সর্বমোট হিসাবের সারসংক্ষেপ", isBangla),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${BillingCalculator.formatMonthLabel(allTime.startMonth, isBangla)} → ${BillingCalculator.formatMonthLabel(allTime.endMonth, isBangla)} • ${allTime.monthsCount} ${tr("month(s)", "মাস", isBangla)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = tr(
                                "${allTime.eligibleBillingDays} eligible billing days • ${allTime.totalApprovedAbsenceDays} approved absence day(s)",
                                "${allTime.eligibleBillingDays} টি বিলযোগ্য দিন • ${allTime.totalApprovedAbsenceDays} দিন অনুমোদিত ছুটি",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else {
                monthSummary?.dailyBreakdown?.let { breakdown ->
                    item {
                        DailyBillingBreakdownCard(
                            breakdown = breakdown,
                            isBangla = isBangla
                        )
                    }
                }
            }

            // Financial Summary Metrics Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val effectiveDivisor = BillingCalculator.MONTHLY_PACKAGE_DIVISOR
                        MetricCard(
                            title = tr("Daily Rate", "দৈনিক প্যাকেজ রেট", isBangla),
                            value = BillingCalculator.formatBdt(
                                monthSummary?.dailyRatePoisha
                                    ?: BillingCalculator.calculateCumulativePackagePoisha(customer.packagePricePoisha, 1, effectiveDivisor)
                            ),
                            subtitle = if (allTime != null) {
                                "${allTime.eligibleBillingDays} ${tr("total eligible days", "মোট যোগ্য দিন", isBangla)}"
                            } else {
                                "${monthSummary?.eligibleBillingDays ?: 0} / $effectiveDivisor ${tr("eligible days", "যোগ্য দিন", isBangla)}"
                            },
                            icon = Icons.Outlined.RestaurantMenu,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = tr("Extra Food", "অতিরিক্ত খাবার", isBangla),
                            value = BillingCalculator.formatBdt(displayExtraFoodPoisha),
                            subtitle = "${scopedEntries.count { it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }} ${tr("recorded", "যুক্ত", isBangla)}",
                            icon = Icons.Outlined.Add,
                            accentColor = SemanticInfo,
                            accentBg = InfoLight,
                            modifier = Modifier.weight(1f).testTag("customer_kpi_extra_food")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            title = tr("Package Accrued", "অর্জিত প্যাকেজ বিল", isBangla),
                            value = BillingCalculator.formatBdt(displayPackageAccruedPoisha),
                            subtitle = if (allTime != null) {
                                "${customer.packageName} • $periodDisplayLabel"
                            } else {
                                customer.packageName
                            },
                            icon = Icons.Outlined.RestaurantMenu,
                            modifier = Modifier.weight(1f).testTag("customer_kpi_package_accrued")
                        )
                        MetricCard(
                            title = tr("Total Paid", "মোট পরিশোধ", isBangla),
                            value = BillingCalculator.formatBdt(displayPaidPoisha),
                            subtitle = "${tr("Verified", "যাচাইকৃত", isBangla)} • $periodDisplayLabel",
                            icon = Icons.Outlined.Payments,
                            modifier = Modifier.weight(1f).testTag("customer_kpi_total_paid")
                        )
                    }
                }
            }

            // Daily Included Food Menu
            if (data.menus.isNotEmpty()) {
                item {
                    SectionHeader(title = tr("Today's Included Menu", "আজকের নির্ধারিত মেনু", isBangla))
                    Spacer(modifier = Modifier.height(8.dp))
                    MessCard {
                        listOf("breakfast", "lunch", "dinner").forEachIndexed { idx, meal ->
                            val itemsForMeal = data.menus.filter { it.active && it.mealType == meal }
                            if (itemsForMeal.isNotEmpty()) {
                                if (idx > 0) Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = MessLabels.mealType(meal, isBangla),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = itemsForMeal.joinToString(" • ") {
                                        "${if (isBangla) it.itemNameBn else it.itemName} (${it.quantityLabel})"
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // Recent Extra Food Entries
            item {
                SectionHeader(
                    title = tr("Recent Extra Food", "সাম্প্রতিক অতিরিক্ত খাবার", isBangla),
                    actionLabel = tr("Add", "যোগ করুন", isBangla),
                    onActionClick = onQuickAddExtra
                )
            }

            if (recentEntries.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = if (isAllTime) {
                            tr("No extra food recorded", "কোনো অতিরিক্ত খাবার নেই", isBangla)
                        } else {
                            tr("No extra food this month", "এই মাসে অতিরিক্ত খাবার নেই", isBangla)
                        },
                        subtitle = tr("Tap Add Extra to log eggs, beef, or extra items.", "ডিম, মাংস বা অতিরিক্ত আইটেম যোগ করতে ট্যাপ করুন।", isBangla)
                    )
                }
            } else {
                items(recentEntries, key = { it.id }) { entry ->
                    MessCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${entry.foodName} × ${entry.quantity}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${BillingCalculator.formatDisplayDate(entry.entryDate)} • ${MessLabels.mealType(entry.mealType, isBangla)} • ${MessLabels.extraFoodSource(entry.source, isBangla)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = BillingCalculator.formatBdt(entry.totalPricePoisha),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusBadge(status = entry.status, isBangla = isBangla)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    bg: Color,
    fg: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (enabled) MaterialTheme.colorScheme.onSurface else TextDisabled,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (enabled) bg else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (enabled) fg else TextDisabled,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else TextDisabled
            )
        }
    }
}
