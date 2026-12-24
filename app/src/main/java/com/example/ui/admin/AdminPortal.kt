package com.example.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Fastfood
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AbsenceRequest
import com.example.data.model.CustomerProfile
import com.example.data.model.UiState
import com.example.ui.components.BarChartDatum
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FinancialBarChart
import com.example.ui.components.MessCard
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SharedMonthSelectorBar
import com.example.ui.components.SharedOlderMonthSelectorDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldBg
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.WarningLight
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.AdminViewModel
import com.example.update.AppUpdateManager
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr
import kotlinx.coroutines.launch

enum class AdminSection(val icon: ImageVector) {
    DASHBOARD(Icons.Outlined.Dashboard),
    CUSTOMERS(Icons.Outlined.People),
    PACKAGES(Icons.Outlined.Inventory2),
    MENU(Icons.Outlined.RestaurantMenu),
    ABSENCES(Icons.Outlined.EventBusy),
    PAYMENTS(Icons.Outlined.Payments),
    DAILY_ENTRIES(Icons.AutoMirrored.Outlined.ReceiptLong),
    EXTRA_ENTRIES(Icons.Outlined.Fastfood),
    REPORTS(Icons.Outlined.Assessment),
    SETTINGS(Icons.Outlined.Settings)
}

private fun AdminSection.label(isBangla: Boolean): String = when (this) {
    AdminSection.DASHBOARD -> tr("Dashboard", "ড্যাশবোর্ড", isBangla)
    AdminSection.CUSTOMERS -> tr("Customers", "গ্রাহকবৃন্দ", isBangla)
    AdminSection.PACKAGES -> tr("Packages", "প্যাকেজ", isBangla)
    AdminSection.MENU -> tr("Food Menu", "খাবারের মেনু", isBangla)
    AdminSection.ABSENCES -> tr("Absence Requests", "ছুটির আবেদন", isBangla)
    AdminSection.PAYMENTS -> tr("Payments", "পেমেন্ট", isBangla)
    AdminSection.DAILY_ENTRIES -> tr("Daily Entries", "দৈনিক এন্ট্রি", isBangla)
    AdminSection.EXTRA_ENTRIES -> tr("Extra Entries", "অতিরিক্ত এন্ট্রি", isBangla)
    AdminSection.REPORTS -> tr("Reports", "রিপোর্ট", isBangla)
    AdminSection.SETTINGS -> tr("Settings", "সেটিংস", isBangla)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPortal(
    viewModel: AdminViewModel,
    initialIsBangla: Boolean = false,
    appUpdateManager: AppUpdateManager? = null,
    onBanglaChange: (Boolean) -> Unit = {},
    onSignOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val updateUiState = appUpdateManager?.uiState?.collectAsStateWithLifecycle()?.value

    var currentSection by remember { mutableStateOf(AdminSection.DASHBOARD) }
    var selectedCustomerId by remember { mutableStateOf<String?>(null) }
    var selectedCustomerInitialTabKey by remember { mutableStateOf<String?>(null) }
    var showNotifications by remember { mutableStateOf(false) }
    var approvingCustomerFromNotif by remember { mutableStateOf<CustomerProfile?>(null) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val customersListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val packagesListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val dailyEntriesListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val extraEntriesListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val absencesListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val paymentsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val reportsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    LaunchedEffect(actionMessage) {
        actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    if (selectedCustomerId != null) {
        BackHandler { selectedCustomerId = null }
    } else if (currentSection != AdminSection.DASHBOARD) {
        BackHandler { currentSection = AdminSection.DASHBOARD }
    }

    val data = (uiState as? UiState.Success)?.data
    val selectedCustomer = data?.customers?.firstOrNull { it.id == selectedCustomerId }
    val accountLang = data?.userAccount?.language
    val isBangla = if (accountLang != null) accountLang == "bn" else initialIsBangla
    LaunchedEffect(accountLang) {
        if (accountLang != null) {
            val targetBangla = accountLang == "bn"
            if (targetBangla != initialIsBangla) {
                onBanglaChange(targetBangla)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = !isWide,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.RestaurantMenu, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Mess Manager", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(tr("Admin Console", "অ্যাডমিন প্যানেল", isBangla), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        AdminSection.entries.forEach { sec ->
                            NavigationDrawerItem(
                                selected = selectedCustomerId == null && currentSection == sec,
                                onClick = {
                                    selectedCustomerId = null
                                    currentSection = sec
                                    scope.launch { drawerState.close() }
                                },
                                icon = { Icon(sec.icon, contentDescription = null) },
                                label = { Text(sec.label(isBangla)) },
                                badge = {
                                    if (sec == AdminSection.CUSTOMERS && (data?.pendingCustomersCount ?: 0) > 0) {
                                        Badge { Text(data!!.pendingCustomersCount.toString()) }
                                    } else if (sec == AdminSection.ABSENCES && (data?.pendingAbsencesCount ?: 0) > 0) {
                                        Badge { Text(data!!.pendingAbsencesCount.toString()) }
                                    } else if (sec == AdminSection.PAYMENTS && (data?.pendingPaymentsCount ?: 0) > 0) {
                                        Badge { Text(data!!.pendingPaymentsCount.toString()) }
                                    } else if (sec == AdminSection.EXTRA_ENTRIES && (data?.extraFoodEntries?.count { it.status.equals("pending", ignoreCase = true) } ?: 0) > 0) {
                                        Badge { Text(data!!.extraFoodEntries.count { it.status.equals("pending", ignoreCase = true) }.toString()) }
                                    }
                                },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = EmeraldLight,
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (isWide) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        AdminSection.entries.forEach { sec ->
                            NavigationRailItem(
                                selected = selectedCustomerId == null && currentSection == sec,
                                onClick = {
                                    selectedCustomerId = null
                                    currentSection = sec
                                },
                                icon = { Icon(sec.icon, contentDescription = sec.label(isBangla)) },
                                label = { Text(sec.label(isBangla), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = EmeraldLight
                                )
                            )
                        }
                    }
                }

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                if (!isWide) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("admin_drawer_button")
                                    ) {
                                        Icon(Icons.Outlined.Menu, contentDescription = "Menu")
                                    }
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = if (selectedCustomer != null) {
                                            tr("Customer Billing Profile", "সদস্যের বিলিং প্রোফাইল", isBangla)
                                        } else {
                                            currentSection.label(isBangla)
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = data?.settings?.messName ?: "Mess Manager",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                val unread = data?.unreadNotificationsCount ?: 0
                                IconButton(
                                    onClick = { showNotifications = true },
                                    modifier = Modifier.testTag("admin_notifications_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unread > 0) Badge { Text(unread.toString()) }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (unread > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications,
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
                        if (!isWide) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                val quickTabs = listOf(
                                    Triple(AdminSection.DASHBOARD, Icons.Filled.Dashboard to Icons.Outlined.Dashboard, tr("Overview", "ড্যাশবোর্ড", isBangla)),
                                    Triple(AdminSection.CUSTOMERS, Icons.Filled.People to Icons.Outlined.People, tr("Customers", "গ্রাহক", isBangla)),
                                    Triple(AdminSection.DAILY_ENTRIES, Icons.AutoMirrored.Outlined.ReceiptLong to Icons.AutoMirrored.Outlined.ReceiptLong, tr("Daily", "দৈনিক", isBangla)),
                                    Triple(AdminSection.EXTRA_ENTRIES, Icons.Outlined.Fastfood to Icons.Outlined.Fastfood, tr("Extra", "অতিরিক্ত", isBangla))
                                )
                                quickTabs.forEach { (sec, icons, label) ->
                                    val selected = selectedCustomerId == null && currentSection == sec
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            selectedCustomerId = null
                                            currentSection = sec
                                        },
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
                                        modifier = Modifier.testTag("admin_nav_${sec.name.lowercase()}")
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
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    EmptyStateCard(
                                        title = tr("Admin Load Error", "তথ্য লোড করা যায়নি", isBangla),
                                        subtitle = state.message
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Button(onClick = onSignOut) { Text(tr("Sign Out", "সাইন আউট", isBangla)) }
                                }
                            }
                            is UiState.Success -> {
                                val d = state.data
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 960.dp)
                                        .fillMaxSize()
                                ) {
                                    if (selectedCustomer != null) {
                                        AdminCustomerDetailScreen(
                                            customer = selectedCustomer,
                                            data = d,
                                            isBangla = isBangla,
                                            isBusy = isBusy,
                                            viewModel = viewModel,
                                            initialTabKey = selectedCustomerInitialTabKey,
                                            onBack = {
                                                selectedCustomerId = null
                                                selectedCustomerInitialTabKey = null
                                            }
                                        )
                                    } else {
                                        when (currentSection) {
                                            AdminSection.DASHBOARD -> AdminDashboardOverview(
                                                data = d,
                                                isBangla = isBangla,
                                                isBusy = isBusy,
                                                onSelectMonth = viewModel::selectDashboardMonth,
                                                onReturnToCurrentMonth = viewModel::selectCurrentMonth,
                                                onSelectAllTime = viewModel::selectAllTime,
                                                onNavigate = {
                                                    selectedCustomerId = null
                                                    selectedCustomerInitialTabKey = null
                                                    currentSection = it
                                                },
                                                onReviewAbsence = { req, approve ->
                                                    viewModel.reviewAbsenceRequest(
                                                        request = req,
                                                        approve = approve,
                                                        settings = d.settings,
                                                        customers = d.customers,
                                                        packages = d.packages
                                                    )
                                                },
                                                onOpenCustomerDetail = { custId ->
                                                    selectedCustomerInitialTabKey = null
                                                    selectedCustomerId = custId
                                                },
                                                onOpenCustomerRequests = { custId ->
                                                    selectedCustomerInitialTabKey = "requests"
                                                    selectedCustomerId = custId
                                                }
                                            )
                                            AdminSection.CUSTOMERS -> AdminCustomersScreen(
                                                data = d,
                                                isBangla = isBangla,
                                                isBusy = isBusy,
                                                viewModel = viewModel,
                                                onOpenCustomerDetail = { selectedCustomerId = it },
                                                onSelectMonth = viewModel::selectDashboardMonth,
                                                onReturnToCurrentMonth = viewModel::selectCurrentMonth,
                                                onSelectAllTime = viewModel::selectAllTime,
                                                listState = customersListState
                                            )
                                            AdminSection.PACKAGES -> AdminPackagesScreen(
                                                data = d,
                                                isBangla = isBangla,
                                                isBusy = isBusy,
                                                viewModel = viewModel,
                                                listState = packagesListState
                                            )
                                            AdminSection.MENU -> AdminMenuScreen(d, isBangla, isBusy, viewModel)
                                            AdminSection.ABSENCES -> AdminAbsenceScreen(
                                                 data = d,
                                                 isBangla = isBangla,
                                                 isBusy = isBusy,
                                                 viewModel = viewModel,
                                                 onSelectMonth = viewModel::selectDashboardMonth,
                                                 onReturnToCurrentMonth = viewModel::selectCurrentMonth,
                                                 onSelectAllTime = viewModel::selectAllTime,
                                                 listState = absencesListState
                                             )
                                            AdminSection.PAYMENTS -> AdminPaymentsScreen(
                                                data = d,
                                                isBangla = isBangla,
                                                isBusy = isBusy,
                                                viewModel = viewModel,
                                                onSelectMonth = viewModel::selectDashboardMonth,
                                                onReturnToCurrentMonth = viewModel::selectCurrentMonth,
                                                onSelectAllTime = viewModel::selectAllTime,
                                                listState = paymentsListState
                                            )
                                            AdminSection.DAILY_ENTRIES -> AdminDailyBillEntriesScreen(
                                                data = d,
                                                isBangla = isBangla,
                                                isBusy = isBusy,
                                                viewModel = viewModel,
                                                onSelectMonth = viewModel::selectDashboardMonth,
                                                onReturnToCurrentMonth = viewModel::selectCurrentMonth,
                                                onSelectAllTime = viewModel::selectAllTime,
                                                listState = dailyEntriesListState
                                            )
                                            AdminSection.EXTRA_ENTRIES -> AdminExtraBillEntriesScreen(
                                                data = d,
                                                isBangla = isBangla,
                                                isBusy = isBusy,
                                                viewModel = viewModel,
                                                onSelectMonth = viewModel::selectDashboardMonth,
                                                onReturnToCurrentMonth = viewModel::selectCurrentMonth,
                                                onSelectAllTime = viewModel::selectAllTime,
                                                listState = extraEntriesListState
                                            )
                                            AdminSection.REPORTS -> AdminReportsScreen(
                                                data = d,
                                                isBangla = isBangla,
                                                onSelectMonth = viewModel::selectDashboardMonth,
                                                onReturnToCurrentMonth = viewModel::selectCurrentMonth,
                                                onSelectAllTime = viewModel::selectAllTime,
                                                listState = reportsListState
                                            )
                                            AdminSection.SETTINGS -> AdminSettingsScreen(
                                                data = d,
                                                isBangla = isBangla,
                                                isBusy = isBusy,
                                                viewModel = viewModel,
                                                updateUiState = updateUiState,
                                                onCheckForUpdates = { appUpdateManager?.checkManually() },
                                                onStartUpdate = {
                                                    appUpdateManager?.reopenAvailableUpdateDialog()
                                                    appUpdateManager?.startUpdateDownload()
                                                },
                                                onCancelUpdateDownload = { appUpdateManager?.cancelDownload() },
                                                onSignOut = onSignOut
                                            )
                                        }
                                    }
                                }

                                 if (showNotifications) {
                                    val notifScope = rememberCoroutineScope()
                                    val notifSnackbarHostState = remember { SnackbarHostState() }
                                    val visibleAdminNotifs = remember(d.notifications, d.currentAdminId) {
                                        d.notifications.filter { d.currentAdminId !in it.dismissedBy }
                                    }
                                    var showClearAdminNotifsConfirm by remember { mutableStateOf(false) }

                                    AlertDialog(
                                        onDismissRequest = { showNotifications = false },
                                        modifier = Modifier.testTag("admin_notifications_dialog"),
                                        title = { Text(tr("Admin Notifications", "অ্যাডমিন বিজ্ঞপ্তি", isBangla)) },
                                        text = {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 440.dp)
                                            ) {
                                                if (visibleAdminNotifs.isEmpty()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(160.dp)
                                                            .testTag("admin_notifications_empty_state"),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = tr("No notifications yet.", "কোনো বিজ্ঞপ্তি নেই।", isBangla),
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                } else {
                                                    LazyColumn(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        items(visibleAdminNotifs, key = { it.id }) { n ->
                                                            val linkedCustomer = n.relatedCustomerId?.let { rid ->
                                                                d.customers.firstOrNull { it.id == rid || it.userId == rid }
                                                            }
                                                            val adminDismissState = rememberSwipeToDismissBoxState(
                                                                confirmValueChange = { valv ->
                                                                    if (valv == SwipeToDismissBoxValue.StartToEnd || valv == SwipeToDismissBoxValue.EndToStart) {
                                                                        viewModel.dismissNotification(n.id)
                                                                        notifScope.launch {
                                                                            val res = notifSnackbarHostState.showSnackbar(
                                                                                message = tr("Notification dismissed", "বিজ্ঞপ্তি মুছে ফেলা হয়েছে", isBangla),
                                                                                actionLabel = tr("Undo", "পূর্বাবস্থায় ফেরান", isBangla)
                                                                            )
                                                                            if (res == SnackbarResult.ActionPerformed) {
                                                                                viewModel.restoreNotification(n.id)
                                                                            }
                                                                        }
                                                                        true
                                                                    } else false
                                                                }
                                                            )
                                                            SwipeToDismissBox(
                                                                state = adminDismissState,
                                                                backgroundContent = {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .fillMaxSize()
                                                                            .background(SemanticDanger.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                                                                            .padding(horizontal = 20.dp),
                                                                        contentAlignment = Alignment.CenterEnd
                                                                    ) {
                                                                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = SemanticDanger)
                                                                    }
                                                                }
                                                            ) {
                                                                MessCard(
                                                                    onClick = { if (!n.read) viewModel.markNotificationRead(n.id) },
                                                                    containerColor = if (n.read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                                    borderColor = if (n.read) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                                                ) {
                                                                    Row(
                                                                        modifier = Modifier.fillMaxWidth(),
                                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                                        verticalAlignment = Alignment.CenterVertically
                                                                    ) {
                                                                        if (linkedCustomer != null || !n.relatedCustomerName.isNullOrBlank()) {
                                                                            CustomerAvatar(
                                                                                name = linkedCustomer?.fullName ?: (n.relatedCustomerName ?: "Customer"),
                                                                                imageUrl = linkedCustomer?.profileImageUrl,
                                                                                size = 38.dp
                                                                            )
                                                                            Spacer(modifier = Modifier.width(10.dp))
                                                                        }
                                                                        Text(
                                                                            text = if (isBangla) n.titleBn else n.title,
                                                                            style = MaterialTheme.typography.titleSmall,
                                                                            fontWeight = FontWeight.SemiBold,
                                                                            modifier = Modifier.weight(1f)
                                                                        )
                                                                        if (linkedCustomer != null) {
                                                                            StatusBadge(status = linkedCustomer.status, isBangla = isBangla)
                                                                        }
                                                                    }
                                                                    Spacer(modifier = Modifier.height(2.dp))
                                                                    Text(
                                                                        text = if (isBangla) n.messageBn else n.message,
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                    )
                                                                    val metaParts = listOfNotNull(
                                                                        (n.relatedCustomerName ?: linkedCustomer?.fullName)?.takeIf { it.isNotBlank() },
                                                                        (n.relatedCustomerPhone ?: linkedCustomer?.phone)?.takeIf { it.isNotBlank() },
                                                                        n.registrationTimeLabel?.takeIf { it.isNotBlank() }
                                                                    )
                                                                    if (metaParts.isNotEmpty()) {
                                                                        Spacer(modifier = Modifier.height(4.dp))
                                                                        Text(
                                                                            text = metaParts.joinToString(" • "),
                                                                            style = MaterialTheme.typography.labelSmall,
                                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                        )
                                                                    }
                                                                    if (linkedCustomer != null) {
                                                                        Spacer(modifier = Modifier.height(8.dp))
                                                                        Row(
                                                                            modifier = Modifier.fillMaxWidth(),
                                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                                        ) {
                                                                            TextButton(
                                                                                onClick = {
                                                                                    if (!n.read) viewModel.markNotificationRead(n.id)
                                                                                    showNotifications = false
                                                                                    selectedCustomerId = linkedCustomer.id
                                                                                },
                                                                                modifier = Modifier.testTag("notif_open_profile_${linkedCustomer.id}")
                                                                            ) {
                                                                                Text(tr("Open Profile", "প্রোফাইল দেখুন", isBangla))
                                                                            }
                                                                            if (linkedCustomer.status == "pending") {
                                                                                Button(
                                                                                    onClick = {
                                                                                        if (!n.read) viewModel.markNotificationRead(n.id)
                                                                                        showNotifications = false
                                                                                        approvingCustomerFromNotif = linkedCustomer
                                                                                    },
                                                                                    modifier = Modifier.testTag("notif_approve_customer_${linkedCustomer.id}")
                                                                                ) {
                                                                                    Text(tr("Approve & Assign", "অনুমোদন করুন", isBangla))
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                SnackbarHost(
                                                    hostState = notifSnackbarHostState,
                                                    modifier = Modifier.align(Alignment.BottomCenter)
                                                )
                                            }
                                        },
                                        dismissButton = {
                                            TextButton(
                                                onClick = { showClearAdminNotifsConfirm = true },
                                                enabled = visibleAdminNotifs.isNotEmpty(),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_notifications_clear_button")
                                            ) {
                                                Text(tr("Clear", "সব মুছুন", isBangla))
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(
                                                onClick = { showNotifications = false },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("close_admin_notifications_button")
                                            ) {
                                                Text(tr("Close", "বন্ধ করুন", isBangla))
                                            }
                                        }
                                    )

                                    if (showClearAdminNotifsConfirm) {
                                        AlertDialog(
                                            onDismissRequest = { showClearAdminNotifsConfirm = false },
                                            title = {
                                                Text(tr("Clear all notifications?", "সব বিজ্ঞপ্তি মুছে ফেলবেন?", isBangla))
                                            },
                                            text = {
                                                Text(
                                                    tr(
                                                        "This will clear all currently visible notifications.",
                                                        "এটি বর্তমানে থাকা সব বিজ্ঞপ্তি মুছে ফেলবে।",
                                                        isBangla
                                                    )
                                                )
                                            },
                                            dismissButton = {
                                                TextButton(
                                                    onClick = { showClearAdminNotifsConfirm = false },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text(tr("Cancel", "বাতিল", isBangla))
                                                }
                                            },
                                            confirmButton = {
                                                Button(
                                                    onClick = {
                                                        showClearAdminNotifsConfirm = false
                                                        viewModel.clearNotifications(visibleAdminNotifs.map { it.id })
                                                    },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("confirm_clear_admin_notifications_button")
                                                ) {
                                                    Text(tr("OK", "ঠিক আছে", isBangla))
                                                }
                                            }
                                        )
                                    }
                                }

                                if (approvingCustomerFromNotif != null) {
                                    val target = approvingCustomerFromNotif!!
                                    CustomerEditorDialog(
                                        existing = target,
                                        packages = d.packages,
                                        isBangla = isBangla,
                                        isBusy = isBusy,
                                        onDismiss = { approvingCustomerFromNotif = null },
                                        onSave = { name, phone, email, pkg, joinDate, mealStart, advPoisha, status, billingType ->
                                            viewModel.saveCustomer(
                                                existingId = target.id,
                                                userId = target.userId,
                                                fullName = name,
                                                phone = phone,
                                                email = email,
                                                pkg = pkg,
                                                joiningDate = joinDate,
                                                mealStartingDate = mealStart,
                                                initialAdvanceAmountPoisha = advPoisha,
                                                status = status,
                                                previousStatus = target.status,
                                                billingType = billingType
                                            ) {
                                                approvingCustomerFromNotif = null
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
    }
}

@Composable
fun AdminDashboardAllTimeChip(
    isSelected: Boolean,
    isBangla: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("admin_dashboard_all_time_button"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            border = BorderStroke(
                width = 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DateRange,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = tr("All Time", "সর্বমোট", isBangla),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun DynamicDashboardMonthBar(
    visibleMonths: List<String>,
    selectedMonth: String,
    isAllTimeSelected: Boolean,
    isOlderHistoricalSelected: Boolean,
    olderMonthsCount: Int,
    isBangla: Boolean,
    onSelectMonth: (String) -> Unit,
    onOpenOlderMonthPicker: () -> Unit,
    modifier: Modifier = Modifier,
    includeAllTimeFirst: Boolean = false,
    onSelectAllTime: (() -> Unit)? = null,
    allTimeLabel: String = tr("All Time", "সর্বমোট", isBangla),
    allTimeChipTestTag: String = "customers_bar_all_time_chip",
    olderMonths: List<String> = emptyList(),
    currentMonth: String = BillingCalculator.currentBillingMonth()
) {
    val effectiveOlderList = remember(olderMonths, olderMonthsCount, selectedMonth, isOlderHistoricalSelected) {
        when {
            olderMonths.isNotEmpty() -> olderMonths
            isOlderHistoricalSelected -> listOf(selectedMonth)
            olderMonthsCount > 0 -> List(olderMonthsCount) { "1900-01" }
            else -> emptyList()
        }
    }
    SharedMonthSelectorBar(
        visibleMonths = visibleMonths,
        selectedMonth = selectedMonth,
        isAllTimeSelected = isAllTimeSelected,
        isBangla = isBangla,
        onSelectMonth = onSelectMonth,
        modifier = modifier,
        olderMonths = effectiveOlderList,
        currentMonth = currentMonth,
        includeAllTimeFirst = includeAllTimeFirst,
        onSelectAllTime = onSelectAllTime,
        allTimeLabel = allTimeLabel,
        onOpenOlderMonthPicker = onOpenOlderMonthPicker,
        alwaysShowOlderMonthsButton = true,
        allTimeChipTestTag = allTimeChipTestTag,
        monthChipTagPrefix = "dashboard_month_chip",
        olderMonthButtonTestTag = "dashboard_older_month_button"
    )
}

@Composable
fun OlderMonthSelectorDialog(
    olderMonths: List<String>,
    selectedMonth: String,
    isAllTimeSelected: Boolean,
    accountingStartMonth: String,
    currentReferenceMonth: String,
    isBangla: Boolean,
    onSelectMonth: (String) -> Unit,
    onSelectCurrentMonth: () -> Unit,
    onDismiss: () -> Unit
) {
    SharedOlderMonthSelectorDialog(
        olderMonths = olderMonths,
        selectedMonth = selectedMonth,
        isAllTimeSelected = isAllTimeSelected,
        accountingStartMonth = accountingStartMonth,
        currentReferenceMonth = currentReferenceMonth,
        isBangla = isBangla,
        onSelectMonth = onSelectMonth,
        onSelectCurrentMonth = onSelectCurrentMonth,
        onDismiss = onDismiss
    )
}

@Composable
fun SharedPeriodBannerCard(
    data: AdminDashboardData,
    isBangla: Boolean,
    onReturnToCurrentMonth: () -> Unit,
    modifier: Modifier = Modifier,
    allTimeTitle: String = tr("All Time Overview", "সর্বমোট সারসংক্ষেপ", isBangla),
    allTimeSubtitle: String? = null,
    monthSubtitle: String? = null,
    showInlineAllTimeButton: Boolean = false,
    onSelectAllTime: (() -> Unit)? = null
) {
    val currentMonth = data.currentReferenceMonth
    val activeMonth = data.activeSelectedMonth
    val isAllTime = data.isAllTimeSelected
    val isHistoricalSelected = !isAllTime && activeMonth < currentMonth
    val todayDisplay = remember(data.currentReferenceToday) {
        BillingCalculator.formatDisplayDate(data.currentReferenceToday)
    }
    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }
    val startMonthLabel = remember(data.accountingStartMonth, isBangla) {
        BillingCalculator.formatMonthLabel(data.accountingStartMonth, isBangla)
    }

    MessCard(
        modifier = modifier,
        containerColor = if (isHistoricalSelected) InfoLight else EmeraldLight,
        borderColor = if (isHistoricalSelected) SemanticInfo.copy(alpha = 0.55f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isAllTime) allTimeTitle else selectedMonthLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isHistoricalSelected) SemanticInfo else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("dashboard_selected_month_label")
                )
                Text(
                    text = when {
                        isAllTime -> {
                            allTimeSubtitle
                                ?: "$startMonthLabel → $todayDisplay • ${data.allTimeSummary.elapsedMonthsCount} ${tr("month(s)", "মাস", isBangla)}"
                        }
                        isHistoricalSelected -> {
                            monthSubtitle
                                ?: "${tr("Historical Month", "পুরানো মাস", isBangla)} • ${tr("Calendar-Month Ledger", "মাসিক ক্যালেন্ডার হিসাব", isBangla)}"
                        }
                        else -> {
                            monthSubtitle
                                ?: "${tr("Today", "আজ", isBangla)}: $todayDisplay • ${tr("Calendar-Month Ledger", "মাসিক ক্যালেন্ডার হিসাব", isBangla)}"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showInlineAllTimeButton && onSelectAllTime != null && !isAllTime) {
                    AdminDashboardAllTimeChip(
                        isSelected = false,
                        isBangla = isBangla,
                        onClick = onSelectAllTime
                    )
                }
                if (isAllTime || activeMonth != currentMonth) {
                    OutlinedButton(
                        onClick = onReturnToCurrentMonth,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_return_current_month_button")
                    ) {
                        Text(
                            text = tr("Current Month", "চলতি মাস", isBangla),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    StatusBadge(
                        status = "active",
                        isBangla = isBangla
                    )
                }
            }
        }
    }
}

@Composable
fun SharedAccountingPeriodSelector(
    data: AdminDashboardData,
    isBangla: Boolean,
    onSelectMonth: (String) -> Unit,
    onReturnToCurrentMonth: () -> Unit,
    modifier: Modifier = Modifier,
    selectorTestTag: String = "admin_dashboard_month_selector",
    allTimeTitle: String = tr("All Time Overview", "সর্বমোট সারসংক্ষেপ", isBangla),
    allTimeSubtitle: String? = null,
    monthSubtitle: String? = null,
    showInlineAllTimeButton: Boolean = false,
    includeAllTimeFirst: Boolean = false,
    onSelectAllTime: (() -> Unit)? = null,
    allTimeLabel: String = tr("All Time", "সর্বমোট", isBangla)
) {
    val currentMonth = data.currentReferenceMonth
    val activeMonth = data.activeSelectedMonth
    val isAllTime = data.isAllTimeSelected
    val isOlderSelected = data.isOlderHistoricalMonthSelected
    var showOlderMonthDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        DynamicDashboardMonthBar(
            visibleMonths = data.visibleDashboardMonths,
            selectedMonth = activeMonth,
            isAllTimeSelected = isAllTime,
            isOlderHistoricalSelected = isOlderSelected,
            olderMonthsCount = data.olderDashboardMonths.size,
            olderMonths = data.olderDashboardMonths,
            currentMonth = currentMonth,
            isBangla = isBangla,
            onSelectMonth = onSelectMonth,
            onOpenOlderMonthPicker = { showOlderMonthDialog = true },
            includeAllTimeFirst = includeAllTimeFirst,
            onSelectAllTime = onSelectAllTime,
            allTimeLabel = allTimeLabel,
            modifier = Modifier.testTag(selectorTestTag)
        )
        Spacer(modifier = Modifier.height(10.dp))
        SharedPeriodBannerCard(
            data = data,
            isBangla = isBangla,
            onReturnToCurrentMonth = onReturnToCurrentMonth,
            allTimeTitle = allTimeTitle,
            allTimeSubtitle = allTimeSubtitle,
            monthSubtitle = monthSubtitle,
            showInlineAllTimeButton = showInlineAllTimeButton,
            onSelectAllTime = onSelectAllTime
        )
    }

    if (showOlderMonthDialog) {
        OlderMonthSelectorDialog(
            olderMonths = data.olderDashboardMonths,
            selectedMonth = activeMonth,
            isAllTimeSelected = isAllTime,
            accountingStartMonth = data.accountingStartMonth,
            currentReferenceMonth = currentMonth,
            isBangla = isBangla,
            onSelectMonth = onSelectMonth,
            onSelectCurrentMonth = onReturnToCurrentMonth,
            onDismiss = { showOlderMonthDialog = false }
        )
    }
}

@Composable
fun AdminDashboardOverview(
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    onSelectMonth: (String) -> Unit,
    onReturnToCurrentMonth: () -> Unit = { onSelectMonth(data.currentReferenceMonth) },
    onSelectAllTime: () -> Unit = {},
    onNavigate: (AdminSection) -> Unit,
    onReviewAbsence: (AbsenceRequest, Boolean) -> Unit,
    onOpenCustomerDetail: (String) -> Unit,
    onOpenCustomerRequests: (String) -> Unit = onOpenCustomerDetail
) {
    val activeMonth = data.activeSelectedMonth
    val currentMonth = data.currentReferenceMonth
    val isAllTime = data.isAllTimeSelected
    val isOlderSelected = data.isOlderHistoricalMonthSelected
    var showOlderMonthDialog by remember { mutableStateOf(false) }

    val selectedMonthLabel = remember(activeMonth, isBangla) {
        BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    }
    val periodScopeLabel = if (isAllTime) {
        tr("All Time", "সর্বমোট", isBangla)
    } else {
        selectedMonthLabel
    }

    val allTimeSummary = if (isAllTime) data.allTimeSummary else null

    val displayActiveCustomers = allTimeSummary?.activeCustomersCount ?: data.monthlyActiveCustomersCount
    val displayPackageRevenuePoisha = allTimeSummary?.totalPackageRevenuePoisha ?: data.monthlyPackageRevenuePoisha
    val displayDailyBillsPoisha = allTimeSummary?.totalDailyBillsPoisha ?: data.monthlyDailyBillsSalesPoisha
    val displayExtraFoodPoisha = allTimeSummary?.totalExtraFoodSalesPoisha ?: data.monthlyExtraFoodSalesPoisha
    val displayFoodPaymentsPoisha = allTimeSummary?.totalFoodPaymentsPoisha ?: data.monthlyCollectedPaymentsPoisha
    val displayTotalBillPoisha = allTimeSummary?.customerTotals?.sumOf { it.totalBillPoisha } ?: data.monthlyTotalFoodBillPoisha
    val displayOutstandingDuesPoisha = allTimeSummary?.totalOutstandingDuesPoisha ?: data.monthlyOutstandingDuesPoisha

    val chartData = remember(
        isAllTime,
        allTimeSummary,
        data.monthlyBillableCustomers,
        activeMonth,
        data.extraFoodEntries,
        data.dailyBills,
        data.absenceRequests,
        data.payments,
        data.billingCycles,
        data.packages,
        data.settings
    ) {
        if (allTimeSummary != null) {
            allTimeSummary.chartCustomerTotals.map { item ->
                BarChartDatum(
                    label = item.customer.fullName.trim().split(" ").firstOrNull()?.take(8)
                        ?: item.customer.fullName.take(8),
                    primaryValue = item.totalBillPoisha / 100L,
                    secondaryValue = item.totalFoodPaidPoisha / 100L
                )
            }
        } else {
            data.monthlyBillableCustomers.take(5).map { cust ->
                val summary = data.monthSummaryFor(cust, activeMonth)
                BarChartDatum(
                    label = cust.fullName.trim().split(" ").firstOrNull()?.take(8) ?: cust.fullName.take(8),
                    primaryValue = summary.totalBillPoisha / 100L,
                    secondaryValue = summary.totalPaymentsReceivedPoisha / 100L
                )
            }
        }
    }
    val recentPayments = remember(isAllTime, allTimeSummary, data.paymentsForSelectedMonth) {
        if (allTimeSummary != null) {
            allTimeSummary.recentPayments.take(4)
        } else {
            data.paymentsForSelectedMonth.take(4)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_dashboard_overview"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = if (isAllTime) {
                    tr("All Time Operations Overview", "সর্বমোট কার্যক্রমের সারসংক্ষেপ", isBangla)
                } else {
                    tr("Monthly Operations Overview", "মাসিক কার্যক্রমের সারসংক্ষেপ", isBangla)
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            DynamicDashboardMonthBar(
                visibleMonths = data.visibleDashboardMonths,
                selectedMonth = activeMonth,
                isAllTimeSelected = isAllTime,
                isOlderHistoricalSelected = isOlderSelected,
                olderMonthsCount = data.olderDashboardMonths.size,
                olderMonths = data.olderDashboardMonths,
                currentMonth = currentMonth,
                isBangla = isBangla,
                onSelectMonth = onSelectMonth,
                onOpenOlderMonthPicker = { showOlderMonthDialog = true },
                includeAllTimeFirst = true,
                onSelectAllTime = onSelectAllTime,
                allTimeChipTestTag = "admin_dashboard_all_time_button",
                modifier = Modifier.testTag("admin_dashboard_month_selector")
            )
        }

        // 1. Active Calendar Month Ledger Card
        item {
            SharedPeriodBannerCard(
                data = data,
                isBangla = isBangla,
                onReturnToCurrentMonth = onReturnToCurrentMonth,
                modifier = Modifier.testTag("dashboard_active_period_card")
            )
        }

        // 2. Customers Pending Approval Card (Shown Only When Pending Customers > 0)
        if (data.pendingCustomersCount > 0) {
            item {
                MessCard(
                    onClick = { onNavigate(AdminSection.CUSTOMERS) },
                    containerColor = WarningLight.copy(alpha = 0.55f),
                    borderColor = SemanticWarning.copy(alpha = 0.5f),
                    modifier = Modifier.testTag("dashboard_pending_customers_summary_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(
                                    "${data.pendingCustomersCount} Customer(s) Pending Approval",
                                    "${data.pendingCustomersCount} জন গ্রাহক অনুমোদনের অপেক্ষায়",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr(
                                    "Tap to review registrations and verify selected meal packages.",
                                    "নিবন্ধন পর্যালোচনা ও নির্বাচিত প্যাকেজ যাচাই করতে ট্যাপ করুন।",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Badge { Text(data.pendingCustomersCount.toString()) }
                    }
                }
            }
        }

        // 2b. Owner-Only Pending Admin Registration Approval Requests Card
        if (data.isRootOwner && data.pendingAdminRequestsCount > 0) {
            item {
                MessCard(
                    onClick = { onNavigate(AdminSection.SETTINGS) },
                    containerColor = InfoLight.copy(alpha = 0.55f),
                    borderColor = SemanticInfo.copy(alpha = 0.5f),
                    modifier = Modifier.testTag("dashboard_pending_admin_requests_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(
                                    "${data.pendingAdminRequestsCount} Admin Request(s) Pending Approval",
                                    "${data.pendingAdminRequestsCount}টি অ্যাডমিন আবেদন অনুমোদনের অপেক্ষায়",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr(
                                    "Tap to review PIN-verified Admin requests in Settings.",
                                    "সেটিংসে গিয়ে পিন-যাচাইকৃত অ্যাডমিন আবেদন পর্যালোচনা করুন।",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Badge { Text(data.pendingAdminRequestsCount.toString()) }
                    }
                }
            }
        }

        // 3. Dynamic Absent Requests Summary Card (Shown Only When Pending Requests > 0)
        if (data.pendingAbsenceRequests.isNotEmpty()) {
            item {
                val pendingCount = data.pendingAbsenceRequests.size
                MessCard(
                    onClick = { onNavigate(AdminSection.ABSENCES) },
                    containerColor = WarningLight.copy(alpha = 0.55f),
                    borderColor = SemanticWarning.copy(alpha = 0.5f),
                    modifier = Modifier.testTag("dashboard_absent_requests_summary_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Absent Requests", "ছুটির আবেদন", isBangla),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val countText = if (pendingCount == 1) {
                                tr("1 Pending Request", "১টি অপেক্ষমান আবেদন", isBangla)
                            } else {
                                tr("$pendingCount Pending Requests", "${pendingCount}টি অপেক্ষমান আবেদন", isBangla)
                            }
                            Text(
                                text = "$countText • ${tr("Tap to review and approve or reject.", "পর্যালোচনা ও অনুমোদন/বাতিল করতে ট্যাপ করুন।", isBangla)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Badge { Text(pendingCount.toString()) }
                    }
                }
            }
        }

        // 3b. Dynamic Profile Change Requests Card (Shown Only When Pending > 0)
        if (data.pendingNameChangeCount > 0) {
            item {
                val pendingReq = remember(data.nameChangeRequests) {
                    data.nameChangeRequests.firstOrNull { it.status.equals("pending", ignoreCase = true) }
                }
                val reqCount = data.pendingNameChangeCount
                MessCard(
                    onClick = {
                        val targetId = pendingReq?.customerId?.takeIf { it.isNotBlank() }
                        if (targetId != null) {
                            onOpenCustomerRequests(targetId)
                        } else {
                            onNavigate(AdminSection.CUSTOMERS)
                        }
                    },
                    containerColor = InfoLight.copy(alpha = 0.55f),
                    borderColor = SemanticInfo.copy(alpha = 0.5f),
                    modifier = Modifier.testTag("dashboard_profile_change_requests_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Profile Change Requests", "নাম ও নম্বর পরিবর্তনের আবেদন", isBangla),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val countText = if (reqCount == 1) {
                                tr("1 Pending Request", "১টি অপেক্ষমান আবেদন", isBangla)
                            } else {
                                tr("$reqCount Pending Requests", "${reqCount}টি অপেক্ষমান আবেদন", isBangla)
                            }
                            Text(
                                text = "$countText • ${tr("Tap to review name or mobile number changes.", "নাম বা মোবাইল নম্বর পরিবর্তনের আবেদন পর্যালোচনা করতে ট্যাপ করুন।", isBangla)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Badge { Text(reqCount.toString()) }
                    }
                }
            }
        }

        // 4. Outstanding Due Card (Styled identically to Customer Dashboard Remaining Outstanding Due Hero Card)
        item {
            val dueStatus = when {
                displayOutstandingDuesPoisha <= 0L -> "paid"
                displayFoodPaymentsPoisha > 0L -> "partial"
                else -> "open"
            }
            MessCard(
                onClick = { onNavigate(AdminSection.REPORTS) },
                containerColor = if (displayOutstandingDuesPoisha > 0L) MaterialTheme.colorScheme.surface else EmeraldBg,
                borderColor = if (displayOutstandingDuesPoisha > 0L) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_kpi_outstanding_dues")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Outstanding Due", "বকেয়া টাকা", isBangla),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusBadge(
                        status = dueStatus,
                        isBangla = isBangla
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = BillingCalculator.formatBdt(displayOutstandingDuesPoisha),
                    style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (displayOutstandingDuesPoisha > 0L) SemanticDanger else SemanticSuccess,
                    modifier = Modifier.testTag("admin_hero_due_value")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${tr("Total Bill", "মোট বিল", isBangla)}: ${BillingCalculator.formatBdt(displayTotalBillPoisha)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("admin_hero_total_bill")
                    )
                    Text(
                        text = "${tr("Paid", "পরিশোধিত", isBangla)}: ${BillingCalculator.formatBdt(displayFoodPaymentsPoisha)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Medium,
                        color = SemanticSuccess,
                        modifier = Modifier.testTag("admin_hero_total_paid")
                    )
                }
            }
        }

        // 5. Remaining Four Summary Cards (Clean 2x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = tr("Active Customers", "সক্রিয় গ্রাহক", isBangla),
                        value = displayActiveCustomers.toString(),
                        subtitle = if (data.pendingCustomersCount > 0) {
                            "${data.activePackageSummaryLabel} • ${tr("Pend", "অপেক্ষমান", isBangla)}: ${data.pendingCustomersCount}"
                        } else {
                            "$periodScopeLabel • ${data.activePackageSummaryLabel}"
                        },
                        icon = Icons.Outlined.People,
                        onClick = { onNavigate(AdminSection.CUSTOMERS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_kpi_active_customers")
                    )
                    MetricCard(
                        title = tr("Package Revenue", "প্যাকেজ আয়", isBangla),
                        value = BillingCalculator.formatBdt(displayPackageRevenuePoisha),
                        subtitle = periodScopeLabel,
                        icon = Icons.Outlined.Inventory2,
                        onClick = { onNavigate(AdminSection.REPORTS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_kpi_package_revenue")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = tr("Extra Food Sales", "অতিরিক্ত খাবার বিক্রি", isBangla),
                        value = BillingCalculator.formatBdt(displayExtraFoodPoisha),
                        subtitle = periodScopeLabel,
                        icon = Icons.Outlined.Fastfood,
                        accentColor = SemanticInfo,
                        accentBg = InfoLight,
                        onClick = { onNavigate(AdminSection.EXTRA_ENTRIES) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_kpi_extra_food")
                    )
                    MetricCard(
                        title = tr("Food Payments", "খাবার পেমেন্ট আদায়", isBangla),
                        value = BillingCalculator.formatBdt(displayFoodPaymentsPoisha),
                        subtitle = "${tr("Verified", "যাচাইকৃত", isBangla)} • $periodScopeLabel",
                        icon = Icons.Outlined.Payments,
                        onClick = { onNavigate(AdminSection.REPORTS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_kpi_food_payments")
                    )
                }
                if (displayDailyBillsPoisha > 0L || data.dailyItemizedCustomersCount > 0) {
                    MessCard(
                        onClick = { onNavigate(AdminSection.DAILY_ENTRIES) },
                        containerColor = EmeraldLight,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        modifier = Modifier.testTag("dashboard_kpi_daily_bills")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("Daily Itemized Food Bills", "দৈনিক খাবার বিল", isBangla),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$periodScopeLabel • ${data.dailyItemizedCustomersCount} ${tr("active Daily Bill member(s)", "জন সক্রিয় দৈনিক বিল গ্রাহক", isBangla)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = BillingCalculator.formatBdt(displayDailyBillsPoisha),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Security Deposits Held (Isolated from Food Billing)
        item {
            MessCard(
                onClick = { onNavigate(AdminSection.REPORTS) },
                containerColor = InfoLight,
                borderColor = SemanticInfo.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr("Security Deposits (Held Separately)", "জামানত (আলাদা হিসাব)", isBangla),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SemanticInfo
                        )
                        Text(
                            text = tr(
                                "Refundable member deposits excluded from food billing & dues.",
                                "ফেরতযোগ্য জামানত খাবার বিল ও বকেয়ার হিসাব থেকে সম্পূর্ণ আলাদা।",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = BillingCalculator.formatBdt(data.totalSecurityDepositsHeldPoisha),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = SemanticInfo
                        )
                        if (data.totalDepositRefundsPoisha > 0L) {
                            Text(
                                text = "${tr("Refunded", "ফেরত", isBangla)}: ${BillingCalculator.formatBdt(data.totalDepositRefundsPoisha)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Customer Food Bill vs Collected Chart
        item {
            MessCard {
                SectionHeader(
                    title = "${tr("Customer Food Bill vs Paid", "গ্রাহকদের খাবার বিল ও জমা", isBangla)} ($periodScopeLabel)",
                    actionLabel = tr("Reports", "রিপোর্ট", isBangla),
                    onActionClick = { onNavigate(AdminSection.REPORTS) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (chartData.isEmpty() || chartData.all { it.primaryValue == 0L && it.secondaryValue == 0L }) {
                    Text(
                        text = tr(
                            "No billable charges or food payments recorded for $periodScopeLabel yet.",
                            "$periodScopeLabel-এর জন্য এখনো কোনো বিল বা পেমেন্ট নেই।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FinancialBarChart(
                        data = chartData,
                        primaryLegend = tr("Total Food Bill", "মোট খাবার বিল", isBangla),
                        secondaryLegend = tr("Food Paid", "জমা (খাবার)", isBangla)
                    )
                }
            }
        }

        // Recent Payments Quick List (Scoped to selected period)
        item {
            SectionHeader(
                title = "${tr("Payments & Deposits", "পেমেন্ট ও জামানত", isBangla)} • $periodScopeLabel",
                actionLabel = tr("View All", "সব দেখুন", isBangla),
                onActionClick = { onNavigate(AdminSection.REPORTS) }
            )
        }
        if (recentPayments.isEmpty()) {
            item {
                EmptyStateCard(
                    title = tr("No payments in $periodScopeLabel", "$periodScopeLabel-এ কোনো পেমেন্ট নেই", isBangla),
                    subtitle = tr("Payments recorded for $periodScopeLabel will appear here.", "$periodScopeLabel-এর পেমেন্টসমূহ এখানে দেখাবে।", isBangla)
                )
            }
        } else {
            items(recentPayments, key = { it.id }) { p ->
                val isDeposit = !BillingCalculator.isFoodBillPayment(p)
                val linkedCustomer = data.customerById(p.customerId)
                MessCard(
                    onClick = {
                        if (linkedCustomer != null) {
                            onOpenCustomerDetail(linkedCustomer.id)
                        } else {
                            onNavigate(AdminSection.REPORTS)
                        }
                    },
                    containerColor = if (isDeposit) InfoLight else MaterialTheme.colorScheme.surface,
                    borderColor = if (isDeposit) SemanticInfo.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomerAvatar(
                            name = p.customerName,
                            imageUrl = linkedCustomer?.profileImageUrl,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.customerName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${BillingCalculator.formatDisplayDate(p.paymentDate)} • ${MessLabels.paymentType(p.paymentType, isBangla)} • ${MessLabels.paymentMethod(p.paymentMethod, isBangla)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isDeposit) SemanticInfo else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                BillingCalculator.formatBdt(p.amountPoisha),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = if (isDeposit) SemanticInfo else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            StatusBadge(status = p.status, isBangla = isBangla)
                        }
                    }
                }
            }
        }
    }

    if (showOlderMonthDialog) {
        OlderMonthSelectorDialog(
            olderMonths = data.olderDashboardMonths,
            selectedMonth = activeMonth,
            isAllTimeSelected = isAllTime,
            accountingStartMonth = data.accountingStartMonth,
            currentReferenceMonth = currentMonth,
            isBangla = isBangla,
            onSelectMonth = onSelectMonth,
            onSelectCurrentMonth = onReturnToCurrentMonth,
            onDismiss = { showOlderMonthDialog = false }
        )
    }
}
