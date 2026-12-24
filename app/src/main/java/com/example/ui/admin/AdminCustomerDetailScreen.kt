package com.example.ui.admin

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.NameChangeRequest
import com.example.data.model.PaymentRecord
import com.example.ui.components.messDangerButtonColors
import com.example.ui.components.messDangerOutlinedBorder
import com.example.ui.components.messDangerOutlinedButtonColors
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.DailyBillingBreakdownCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MessCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SharedMonthSelectorBar
import com.example.ui.components.SharedOlderMonthSelectorDialog
import com.example.ui.components.StatusBadge
import com.example.ui.components.partitionMonthsForSelector
import com.example.ui.customer.AddSecurityDepositDialog
import com.example.ui.customer.DailyBillDetailDialog
import com.example.ui.customer.DailyBillEditorDialog
import com.example.ui.customer.DailyBillEntryCard
import com.example.ui.customer.DeleteDailyBillConfirmDialog
import androidx.compose.material3.OutlinedTextField
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.WarningLight
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.AdminViewModel
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr

@Composable
fun AdminCustomerDetailScreen(
    customer: CustomerProfile,
    data: AdminDashboardData,
    isBangla: Boolean,
    isBusy: Boolean,
    viewModel: AdminViewModel? = null,
    initialTabKey: String? = null,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val isDailyItemized = customer.isDailyItemized()
    val resolvedInitialTab = when (initialTabKey) {
        "requests" -> if (isDailyItemized) 2 else 3
        "payments" -> 1
        else -> 0
    }
    var activeTab by remember(customer.id, isDailyItemized, initialTabKey) { mutableIntStateOf(resolvedInitialTab) }
    var showPhotoViewer by remember { mutableStateOf(false) }
    var showReactivateConfirmDialog by remember { mutableStateOf(false) }
    var showEditCustomer by remember { mutableStateOf(false) }
    var showChangeBillingTypeDialog by remember { mutableStateOf(false) }
    var showAddDailyBillDialog by remember { mutableStateOf(false) }
    var viewingDailyBill by remember { mutableStateOf<DailyBill?>(null) }
    var editingDailyBill by remember { mutableStateOf<DailyBill?>(null) }
    var deletingDailyBill by remember { mutableStateOf<DailyBill?>(null) }
    var showManualExtraDialog by remember { mutableStateOf(false) }
    var editingExtraEntry by remember { mutableStateOf<ExtraFoodEntry?>(null) }
    var deletingExtraEntry by remember { mutableStateOf<ExtraFoodEntry?>(null) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var editingPayment by remember { mutableStateOf<PaymentRecord?>(null) }
    var showAbsenceDialog by remember { mutableStateOf(false) }
    var showAddDepositDialog by remember { mutableStateOf(false) }
    var showEditDepositDialog by remember { mutableStateOf(false) }
    var showRefundDepositDialog by remember { mutableStateOf(false) }
    var showCloseMembershipDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var rejectingNameChange by remember { mutableStateOf<NameChangeRequest?>(null) }
    var selectedDailyBillMealType by remember { mutableStateOf("breakfast") }

    val targetRecentItems = viewModel?.targetCustomerRecentItems?.collectAsStateWithLifecycle()?.value.orEmpty()
    LaunchedEffect(customer.id, customer.userId, showAddDailyBillDialog, editingDailyBill, showManualExtraDialog) {
        if (showAddDailyBillDialog || editingDailyBill != null || showManualExtraDialog) {
            viewModel?.observeRecentItemsFor(customer)
        }
    }

    val custEntries = remember(data.extraFoodEntries, customer) {
        data.extraFoodEntries.filter {
            it.customerId == customer.id &&
                BillingCalculator.isFromCurrentMembership(customer, it.createdAt, it.entryDate, it.billingMonth)
        }
    }
    val activeCustEntries = remember(custEntries) {
        custEntries.filter { it.status != "deleted" }
    }
    val custDailyBills = remember(data.dailyBills, customer) {
        data.dailyBillsForCustomer(customer.id)
            .filter {
                BillingCalculator.isFromCurrentMembership(customer, it.createdAt, it.billDate, it.billingMonth)
            }
            .sortedWith(
                compareByDescending<DailyBill> { it.billDate }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
            )
    }
    val custAbsences = remember(data.absenceRequests, customer) {
        data.absenceRequests.filter {
            it.customerId == customer.id &&
                BillingCalculator.isFromCurrentMembership(customer, it.createdAt, it.startDate, it.billingMonth)
        }
    }
    val custPayments = remember(data.payments, customer) {
        data.payments.filter {
            it.customerId == customer.id &&
                BillingCalculator.isFromCurrentMembership(customer, it.createdAt, it.paymentDate, it.billingMonth)
        }
    }
    val custNameChangeRequests = remember(data.nameChangeRequests, customer.id, customer.userId) {
        data.nameChangeRequestsForCustomer(customer)
            .sortedWith(
                compareBy<NameChangeRequest> { if (it.status.equals("pending", ignoreCase = true)) 0 else 1 }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
            )
    }
    val pendingRequestsCount = remember(data.nameChangeRequests, data.absenceRequests, data.payments, data.extraFoodEntries, customer.id, customer.userId) {
        data.pendingRequestsCountForCustomer(customer)
    }
    val depositRecord = remember(data.securityDeposits, customer.id) {
        data.securityDeposits.firstOrNull { it.customerId == customer.id }
    }
    val originalDepositPoisha = depositRecord?.originalAmountPoisha ?: customer.effectiveSecurityDepositPoisha()
    val refundedDepositPoisha = depositRecord?.refundedAmountPoisha ?: customer.securityDepositRefundedPoisha
    val remainingDepositPoisha = depositRecord?.remainingAmountPoisha ?: customer.effectiveRemainingDepositPoisha()

    val maxDetailMonth = if (!data.isAllTimeSelected && data.activeSelectedMonth > data.currentReferenceMonth) {
        data.activeSelectedMonth
    } else {
        data.currentReferenceMonth
    }
    val customerMonths = remember(
        customer,
        data.activeSelectedMonth,
        data.isAllTimeSelected,
        data.accountingStartMonth,
        data.currentReferenceMonth,
        custPayments,
        custEntries,
        custDailyBills,
        custAbsences,
        data.billingCycles
    ) {
        val custBills = data.billingCycles.filter {
            it.customerId == customer.id && !BillingCalculator.isPreReactivationBillingCycle(customer, it)
        }
        val extra = (
            custPayments.map { it.billingMonth } +
                custEntries.map { it.billingMonth } +
                custDailyBills.map { it.billingMonth } +
                custAbsences.map { it.billingMonth } +
                custBills.map { it.billingMonth } +
                listOfNotNull(data.activeSelectedMonth.takeIf { !data.isAllTimeSelected })
            ).filter { BillingCalculator.isValidBillingMonth(it) }
        BillingCalculator.customerActiveMonths(
            customer = customer,
            extraMonths = extra,
            referenceMonth = maxDetailMonth,
            minimumBillingMonth = data.accountingStartMonth,
            maximumBillingMonth = maxDetailMonth
        )
    }
    val detailMonthPartition = remember(customerMonths, data.currentReferenceMonth) {
        partitionMonthsForSelector(
            months = customerMonths + listOf(data.currentReferenceMonth),
            currentMonth = data.currentReferenceMonth,
            maxVisible = 12
        )
    }
    var showOlderDetailMonthsDialog by remember { mutableStateOf(false) }
    val defaultDetailMonth = if (data.isAllTimeSelected) {
        detailMonthPartition.visibleMonths.firstOrNull() ?: data.currentReferenceMonth
    } else if (data.activeSelectedMonth <= data.currentReferenceMonth) {
        data.activeSelectedMonth
    } else {
        detailMonthPartition.visibleMonths.firstOrNull() ?: data.currentReferenceMonth
    }
    var isDetailAllTime by remember(customer.id, data.isAllTimeSelected) {
        mutableStateOf(false)
    }
    var selectedDetailMonth by remember(customer.id, data.activeSelectedMonth, data.isAllTimeSelected) {
        mutableStateOf(defaultDetailMonth)
    }
    val allTimeCustomerTotal = remember(data, customer, isDetailAllTime) {
        if (isDetailAllTime) data.allTimeCustomerTotalFor(customer) else null
    }
    val scopedActiveEntries = remember(activeCustEntries, isDetailAllTime, selectedDetailMonth) {
        if (isDetailAllTime) activeCustEntries else activeCustEntries.filter { it.billingMonth == selectedDetailMonth }
    }
    val scopedDailyBills = remember(custDailyBills, isDetailAllTime, selectedDetailMonth) {
        if (isDetailAllTime) custDailyBills else custDailyBills.filter { it.billingMonth == selectedDetailMonth }
    }
    val scopedPayments = remember(custPayments, isDetailAllTime, selectedDetailMonth) {
        if (isDetailAllTime) custPayments else custPayments.filter { it.billingMonth == selectedDetailMonth || it.paymentDate.take(7) == selectedDetailMonth }
    }
    val scopedAbsences = remember(custAbsences, isDetailAllTime, selectedDetailMonth) {
        if (isDetailAllTime) custAbsences else custAbsences.filter {
            it.billingMonth == selectedDetailMonth || it.startDate.take(7) == selectedDetailMonth || it.endDate.take(7) == selectedDetailMonth
        }
    }

    val currentMonthSummary = remember(
        customer,
        selectedDetailMonth,
        custEntries,
        custDailyBills,
        custAbsences,
        custPayments,
        data.billingCycles,
        data.settings,
        data.packages
    ) {
        data.monthSummaryFor(customer, selectedDetailMonth)
    }
    val isDailyMonth = currentMonthSummary.billingType == BillingType.DAILY_ITEMIZED
    val isSelectedMonthLocked = currentMonthSummary.locked
    val mealsPerDay = remember(customer, data.packages) {
        customer.effectiveMealsPerDay(data.packages)
    }
    val pendingFoodPaidSelectedMonth = remember(custPayments, selectedDetailMonth) {
        custPayments
            .filter {
                it.billingMonth == selectedDetailMonth &&
                    it.status == "pending" &&
                    BillingCalculator.isFoodBillPayment(it)
            }
            .sumOf { it.amountPoisha }
    }

    val custLogs = remember(data.auditLogs, customer.id, custEntries, custDailyBills, custPayments, custAbsences) {
        val relatedIds = buildSet {
            add(customer.id)
            custEntries.forEach { add(it.id) }
            custDailyBills.forEach { add(it.id) }
            custPayments.forEach { add(it.id) }
            custAbsences.forEach { add(it.id) }
        }
        data.auditLogs.filter { it.customerId == customer.id || it.entityId in relatedIds }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_customer_detail_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Profile Card (2-row responsive layout preventing narrow name wrapping)
        item {
            val detailCode = customer.displayCustomerCode()
            val phoneLine = listOfNotNull(
                customer.phone.takeIf { it.isNotBlank() },
                customer.email?.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { tr("No phone/email", "ফোন/ইমেইল নেই", isBangla) }

            MessCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_detail_profile_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Top Row: Back + Profile Image + Name & Phone + User ID Badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("customer_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = tr("Back", "পেছনে যান", isBangla)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showPhotoViewer = true }
                                .testTag("customer_detail_avatar_button")
                        ) {
                            CustomerAvatar(
                                name = customer.fullName,
                                imageUrl = customer.profileImageUrl,
                                size = 48.dp
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = customer.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("customer_detail_name")
                            )
                            Text(
                                text = phoneLine,
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (detailCode != null) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.testTag("customer_detail_code")
                            ) {
                                Text(
                                    text = detailCode,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Bottom Row: Active Package / No Package + Status Badge + Edit + 3-dot Menu
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (customer.hasNoPackage()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = WarningLight,
                                    border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.55f)),
                                    modifier = Modifier.testTag("customer_detail_no_package_badge")
                                ) {
                                    Text(
                                        text = tr("No Package", "প্যাকেজ নেই", isBangla),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SemanticWarning,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                val pkgLabel = if (customer.isDailyItemized()) {
                                    tr("Daily Itemized Billing", "দৈনিক বিলিং", isBangla)
                                } else {
                                    customer.packageName.ifBlank { tr("Monthly Package", "মাসিক প্যাকেজ", isBangla) }
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = pkgLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusBadge(status = customer.status, isBangla = isBangla)
                            IconButton(
                                onClick = { showEditCustomer = true },
                                modifier = Modifier.testTag("customer_detail_edit_button")
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = tr("Edit Customer", "সম্পাদনা", isBangla)
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showMoreMenu = true },
                                    modifier = Modifier.testTag("customer_detail_more_menu_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.MoreVert,
                                        contentDescription = tr("More Options", "আরও অপশন", isBangla)
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false }
                                ) {
                                    if (customer.status != "closed") {
                                        DropdownMenuItem(
                                            text = { Text(tr("Change Billing Type", "বিলিং পদ্ধতি পরিবর্তন", isBangla)) },
                                            onClick = {
                                                showMoreMenu = false
                                                showChangeBillingTypeDialog = true
                                            },
                                            modifier = Modifier.testTag("customer_detail_change_billing_type_button")
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(tr("Edit Security Deposit", "জামানত পরিবর্তন", isBangla)) },
                                        onClick = {
                                            showMoreMenu = false
                                            showEditDepositDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(tr("Refund Security Deposit", "জামানত ফেরত", isBangla)) },
                                        onClick = {
                                            showMoreMenu = false
                                            showRefundDepositDialog = true
                                        },
                                        enabled = remainingDepositPoisha > 0L
                                    )
                                    if (customer.status != "closed") {
                                        DropdownMenuItem(
                                            text = { Text(tr("Close Membership", "মেম্বারশিপ সমাপ্ত", isBangla)) },
                                            onClick = {
                                                showMoreMenu = false
                                                showCloseMembershipDialog = true
                                            }
                                        )
                                    } else {
                                        DropdownMenuItem(
                                            text = { Text(tr("Reactivate Membership", "সদস্যপদ পুনরায় চালু করুন", isBangla)) },
                                            onClick = {
                                                showMoreMenu = false
                                                showReactivateConfirmDialog = true
                                            },
                                            modifier = Modifier.testTag("customer_detail_reactivate_menu_item")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (customer.status == "closed") {
            item {
                MessCard(
                    containerColor = WarningLight.copy(alpha = 0.55f),
                    borderColor = SemanticWarning.copy(alpha = 0.55f),
                    modifier = Modifier.testTag("customer_detail_closed_banner")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("Membership Closed", "সদস্যপদ বন্ধ রয়েছে", isBangla),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SemanticWarning
                        )
                        Text(
                            text = tr(
                                "Past records are preserved. Reactivating resets this member to Day 1 onboarding with zero carryover.",
                                "পূর্বের সকল হিসাব সংরক্ষিত থাকবে। পুনরায় চালু করলে শূন্য ব্যালেন্স নিয়ে নতুনভাবে শুরু হবে।",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showReactivateConfirmDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("customer_detail_reactivate_button")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Reactivate Membership", "সদস্যপদ পুনরায় চালু করুন", isBangla))
                        }
                    }
                }
            }
        }

        // Monthly Statement & Daily Billing Card
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isDetailAllTime) {
                        tr("All Time Account Summary", "সর্বমোট হিসাবের সারসংক্ষেপ", isBangla)
                    } else {
                        tr(
                            "Monthly Billing (${BillingCalculator.formatMonthLabel(data.accountingStartMonth, false)} Onward)",
                            "মাসিক বিলিং (${BillingCalculator.formatMonthLabel(data.accountingStartMonth, true)} থেকে)",
                            isBangla
                        )
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                SharedMonthSelectorBar(
                    visibleMonths = detailMonthPartition.visibleMonths,
                    selectedMonth = selectedDetailMonth,
                    isAllTimeSelected = isDetailAllTime,
                    isBangla = isBangla,
                    onSelectMonth = { m ->
                        isDetailAllTime = false
                        selectedDetailMonth = m
                    },
                    olderMonths = detailMonthPartition.olderMonths,
                    currentMonth = detailMonthPartition.effectiveCurrentMonth,
                    includeAllTimeFirst = true,
                    onSelectAllTime = { isDetailAllTime = true },
                    onOpenOlderMonthPicker = { showOlderDetailMonthsDialog = true },
                    alwaysShowOlderMonthsButton = true,
                    allTimeChipTestTag = "customer_detail_all_time_chip",
                    monthChipTagPrefix = "customer_detail_month_chip",
                    olderMonthButtonTestTag = "customer_detail_older_months_button",
                    modifier = Modifier.testTag("customer_detail_month_selector")
                )
                if (!isDetailAllTime && selectedDetailMonth < data.currentReferenceMonth) {
                    Spacer(modifier = Modifier.height(8.dp))
                    MessCard(
                        containerColor = InfoLight,
                        borderColor = SemanticInfo.copy(alpha = 0.55f),
                        modifier = Modifier.testTag("customer_detail_historical_period_banner")
                    ) {
                        Text(
                            text = tr(
                                "Viewing Historical Month: ${BillingCalculator.formatMonthLabel(selectedDetailMonth, false)}",
                                "পুরানো মাস দেখানো হচ্ছে: ${BillingCalculator.formatMonthLabel(selectedDetailMonth, true)}",
                                isBangla
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = SemanticInfo
                        )
                    }
                }
            }
        }

        item {
            val billSummary = currentMonthSummary
            val displayPkgPrice = billSummary.packagePricePoisha
            val displayAccrued = allTimeCustomerTotal?.totalPackageRevenuePoisha ?: billSummary.adjustedPackageBillPoisha
            val displayExtra = allTimeCustomerTotal?.totalExtraFoodPoisha ?: billSummary.approvedExtraFoodPoisha
            val displayTotal = allTimeCustomerTotal?.totalBillPoisha ?: billSummary.totalBillPoisha
            val displayPaid = allTimeCustomerTotal?.totalFoodPaidPoisha ?: billSummary.totalPaymentsReceivedPoisha
            val displayDue = allTimeCustomerTotal?.remainingDuePoisha ?: billSummary.remainingDuePoisha
            val displayAdvance = allTimeCustomerTotal?.advanceCreditPoisha ?: billSummary.advanceCreditPoisha
            val displayStatus = if (allTimeCustomerTotal != null) {
                when {
                    displayDue <= 0L -> "paid"
                    displayPaid > 0L -> "partial"
                    else -> "open"
                }
            } else {
                billSummary.status
            }
            val breakdownDays = if (isDetailAllTime) emptyList() else billSummary.dailyBreakdown?.days.orEmpty()
            val periodLabel = when {
                isDetailAllTime -> tr("All Time", "সর্বমোট", isBangla)
                breakdownDays.isNotEmpty() -> "${breakdownDays.first().displayDate} → ${breakdownDays.last().displayDate}"
                else -> BillingCalculator.formatMonthLabel(selectedDetailMonth, isBangla)
            }
            val divisor = billSummary.daysInMonth ?: BillingCalculator.MONTHLY_PACKAGE_DIVISOR
            val approvedAbs = billSummary.eligibleAbsenceDays
            val nonDeductibleAbs = billSummary.nonDeductibleAbsenceDays

            MessCard(
                containerColor = if (displayAdvance > 0L) EmeraldLight else MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val headerTitle = when {
                            isDetailAllTime && isDailyMonth -> "${MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla)} • ${tr("All Time", "সর্বমোট", isBangla)}"
                            isDetailAllTime -> "${customer.packageName.ifBlank { billSummary.packageName }} • ${tr("All Time", "সর্বমোট", isBangla)}"
                            isDailyMonth -> "${MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla)} • ${BillingCalculator.formatMonthLabel(selectedDetailMonth, isBangla)}"
                            else -> "${billSummary.packageName.ifBlank { customer.packageName }} • ${BillingCalculator.formatMonthLabel(selectedDetailMonth, isBangla)}"
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = periodLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(
                        status = displayStatus,
                        isBangla = isBangla
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                DetailRow(
                    label = tr("Billing System", "বিলিং পদ্ধতি", isBangla),
                    value = MessLabels.billingType(billSummary.billingType, isBangla),
                    valueColor = if (isDailyMonth) SemanticInfo else MaterialTheme.colorScheme.primary
                )

                if (!isDailyMonth) {
                    DetailRow(
                        label = tr("Monthly Package Base", "মাসিক প্যাকেজ মূল্য", isBangla),
                        value = BillingCalculator.formatBdt(displayPkgPrice)
                    )
                    DetailRow(
                        label = tr("Daily Rate (÷$divisor)", "দৈনিক হার (÷$divisor)", isBangla),
                        value = "${BillingCalculator.formatBdt(billSummary.dailyRatePoisha)}/${tr("day", "দিন", isBangla)}"
                    )
                    DetailRow(
                        label = tr(
                            "Net Meal Charge (${billSummary.eligibleBillingDays}d)",
                            "নিট খাবার চার্জ (${billSummary.eligibleBillingDays} দিন)",
                            isBangla
                        ),
                        value = BillingCalculator.formatBdt(displayAccrued)
                    )

                    if (approvedAbs > 0) {
                        DetailRow(
                            label = tr("Deductible Absences (Max 5/mo)", "অনুমোদিত ছুটি বাদ (সর্বোচ্চ ৫ দিন)", isBangla),
                            value = "$approvedAbs ${tr("day(s)", "দিন", isBangla)}",
                            valueColor = SemanticSuccess
                        )
                    }
                    if (nonDeductibleAbs > 0) {
                        DetailRow(
                            label = tr("Over 5-day Cap (Billed)", "৫ দিনের বেশি ছুটি (বিলযোগ্য)", isBangla),
                            value = "$nonDeductibleAbs ${tr("day(s)", "দিন", isBangla)}",
                            valueColor = SemanticWarning
                        )
                    }
                    DetailRow(
                        label = tr("Extra Food Bill", "অতিরিক্ত খাবার বিল", isBangla),
                        value = "+${BillingCalculator.formatBdt(displayExtra)}",
                        valueColor = SemanticInfo
                    )
                    if (billSummary.dailyBillsPoisha > 0L) {
                        DetailRow(
                            label = tr("Pre-Switch Daily Bills", "পূর্বের দৈনিক বিল", isBangla),
                            value = "+${BillingCalculator.formatBdt(billSummary.dailyBillsPoisha)}",
                            valueColor = SemanticInfo
                        )
                    }
                } else {
                    if (displayAccrued > 0L) {
                        DetailRow(
                            label = tr("Pre-Switch Package Charge", "পূর্বের প্যাকেজ চার্জ", isBangla),
                            value = BillingCalculator.formatBdt(displayAccrued)
                        )
                    }
                    DetailRow(
                        label = tr(
                            "Daily Food Bills (${billSummary.dailyBillCount} entries)",
                            "দৈনিক খাবার বিল (${billSummary.dailyBillCount}টি এন্ট্রি)",
                            isBangla
                        ),
                        value = "+${BillingCalculator.formatBdt(billSummary.dailyBillsPoisha)}",
                        valueColor = SemanticInfo
                    )
                    if (displayExtra > 0L) {
                        DetailRow(
                            label = tr("Extra Food Bill", "অতিরিক্ত খাবার বিল", isBangla),
                            value = "+${BillingCalculator.formatBdt(displayExtra)}",
                            valueColor = SemanticInfo
                        )
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                DetailRow(
                    label = tr("Total Food Bill", "মোট খাবার বিল", isBangla),
                    value = BillingCalculator.formatBdt(displayTotal),
                    bold = true
                )
                DetailRow(
                    label = tr("Food Payments Verified", "খাবার পেমেন্ট (যাচাইকৃত)", isBangla),
                    value = BillingCalculator.formatBdt(displayPaid),
                    valueColor = SemanticSuccess
                )
                if (pendingFoodPaidSelectedMonth > 0L) {
                    DetailRow(
                        label = tr("Pending Food Payments", "যাচাইয়ের অপেক্ষায়", isBangla),
                        value = BillingCalculator.formatBdt(pendingFoodPaidSelectedMonth),
                        valueColor = SemanticWarning
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                DetailRow(
                    label = tr("Remaining Food Due", "বকেয়া খাবার বিল", isBangla),
                    value = BillingCalculator.formatBdt(displayDue),
                    valueColor = if (displayDue > 0L) SemanticDanger else SemanticSuccess,
                    bold = true
                )
                DetailRow(
                    label = tr("Food Advance / Credit Balance", "খাবার অগ্রিম / ক্রেডিট ব্যালেন্স", isBangla),
                    value = BillingCalculator.formatBdt(displayAdvance),
                    valueColor = if (displayAdvance > 0L) SemanticSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    bold = displayAdvance > 0L
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val monthLabel = BillingCalculator.formatMonthLabel(selectedDetailMonth, isBangla)
                        val statement = buildString {
                            appendLine("${data.settings.messName} - STATEMENT ($monthLabel)")
                            appendLine("Member: ${customer.fullName} (${customer.phone})")
                            if (isDailyMonth) {
                                appendLine("Billing System: Daily Bill System")
                                if (displayAccrued > 0L) {
                                    appendLine("Pre-Switch Package Charge: ${BillingCalculator.formatBdt(displayAccrued)}")
                                }
                                appendLine("Daily Food Bills (${billSummary.dailyBillCount} entries): ${BillingCalculator.formatBdt(billSummary.dailyBillsPoisha)}")
                                if (displayExtra > 0L) {
                                    appendLine("Extra Food: ${BillingCalculator.formatBdt(displayExtra)}")
                                }
                            } else {
                                appendLine("Package: ${billSummary.packageName.ifBlank { customer.packageName }} ($mealsPerDay meals/day)")
                                appendLine("Net Meal Charge: ${BillingCalculator.formatBdt(displayAccrued)}")
                                appendLine("Deductible Absences Excluded: $approvedAbs day(s)")
                                appendLine("Extra Food: ${BillingCalculator.formatBdt(displayExtra)}")
                            }
                            appendLine("Total Food Bill: ${BillingCalculator.formatBdt(displayTotal)}")
                            appendLine("Food Payments Verified: ${BillingCalculator.formatBdt(displayPaid)}")
                            appendLine("Remaining Due: ${BillingCalculator.formatBdt(displayDue)}")
                            if (displayAdvance > 0L) {
                                appendLine("Food Advance Credit: ${BillingCalculator.formatBdt(displayAdvance)}")
                            }
                            if (remainingDepositPoisha > 0L) {
                                appendLine("Security Deposit Held (Separate): ${BillingCalculator.formatBdt(remainingDepositPoisha)}")
                            }
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Statement - ${customer.fullName} ($monthLabel)")
                            putExtra(Intent.EXTRA_TEXT, statement)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Customer Statement"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Share Statement", "স্টেটমেন্ট শেয়ার", isBangla))
                }
            }
        }

        // Daily Prorated Billing Breakdown for this month (Monthly Package only)
        if (!isDailyMonth) {
            currentMonthSummary.dailyBreakdown?.let { breakdownToDisplay ->
                item {
                    DailyBillingBreakdownCard(
                        breakdown = breakdownToDisplay,
                        isBangla = isBangla
                    )
                }
            }
        }

        // Isolated Security Deposit Card
        item {
            MessCard(
                containerColor = InfoLight,
                borderColor = SemanticInfo.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Security Deposit (Separate Balance)", "জামানত (আলাদা ব্যালেন্স)", isBangla),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = SemanticInfo
                    )
                    StatusBadge(
                        status = depositRecord?.status ?: if (remainingDepositPoisha > 0L) "held" else "refunded",
                        isBangla = isBangla
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                DetailRow(
                    label = tr("Original Security Deposit", "মূল জামানত", isBangla),
                    value = BillingCalculator.formatBdt(originalDepositPoisha),
                    valueColor = SemanticInfo
                )
                DetailRow(
                    label = tr("Refunded Amount", "ফেরতকৃত টাকা", isBangla),
                    value = BillingCalculator.formatBdt(refundedDepositPoisha)
                )
                DetailRow(
                    label = tr("Remaining Deposit Held", "বর্তমান সংরক্ষিত জামানত", isBangla),
                    value = BillingCalculator.formatBdt(remainingDepositPoisha),
                    valueColor = SemanticInfo,
                    bold = true
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tr(
                        "Tracked separately from food bills and dues.",
                        "খাবার বিল এবং বকেয়ার হিসাব থেকে আলাদাভাবে সংরক্ষিত।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val depositPaymentsHistory = remember(custPayments) {
                    custPayments
                        .filter { it.paymentType.equals("security_deposit", ignoreCase = true) }
                        .sortedWith(
                            compareByDescending<PaymentRecord> { it.paymentDate }
                                .thenByDescending { it.createdAt?.seconds ?: 0L }
                        )
                }
                if (depositPaymentsHistory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = tr("Deposit History", "জামানতের ইতিহাস", isBangla),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        depositPaymentsHistory.forEach { pay ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_deposit_history_${pay.id}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${BillingCalculator.formatBdt(pay.amountPoisha)} · ${MessLabels.paymentMethod(pay.paymentMethod, isBangla)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = buildString {
                                            append(BillingCalculator.formatDisplayDate(pay.paymentDate))
                                            pay.displaySenderOrRef()?.let { append(" · $it") }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(status = pay.status, isBangla = isBangla)
                            }
                        }
                    }
                }
                val depositRefundsHistory = remember(data.refunds, customer.id) {
                    data.refunds
                        .filter { it.customerId == customer.id && it.refundType == "security_deposit" }
                        .sortedByDescending { it.refundDate }
                }
                if (depositRefundsHistory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = tr("Refund History", "ফেরতের ইতিহাস", isBangla),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    depositRefundsHistory.forEach { ref ->
                        Text(
                            text = "• ${BillingCalculator.formatDisplayDate(ref.refundDate)}: ${BillingCalculator.formatBdt(ref.amountPoisha)} (${MessLabels.paymentMethod(ref.refundMethod, isBangla)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showAddDepositDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("detail_add_deposit_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("Add Deposit", "জামানত যোগ", isBangla), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    if (remainingDepositPoisha > 0L) {
                        Button(
                            onClick = { showRefundDepositDialog = true },
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Text(tr("Refund Deposit", "জামানত ফেরত", isBangla), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Quick Action Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isDailyItemized) {
                    Button(
                        onClick = { showAddDailyBillDialog = true },
                        enabled = !isBusy && customer.status != "closed" && !isSelectedMonthLocked,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_add_daily_bill_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("Daily Bill", "দৈনিক বিল", isBangla), maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = { showManualExtraDialog = true },
                        enabled = !isBusy && customer.status != "closed",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_add_extra_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("Extra Bill", "অতিরিক্ত", isBangla), maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { showPaymentDialog = true },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("detail_add_payment_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("Payment", "পেমেন্ট", isBangla), maxLines = 1)
                }
                if (!isDailyItemized) {
                    OutlinedButton(
                        onClick = { showAbsenceDialog = true },
                        enabled = !isBusy && customer.status != "closed",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_add_absence_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("Absence", "ছুটি", isBangla), maxLines = 1)
                    }
                }
            }
        }

        // Sub-Tabs
        item {
            val reqTabLabel = if (pendingRequestsCount > 0) {
                tr("Requests ($pendingRequestsCount)", "আবেদন ($pendingRequestsCount)", isBangla)
            } else {
                tr("Requests", "আবেদন", isBangla)
            }
            val tabLabels = if (isDailyItemized) {
                listOf(
                    tr("Daily Bills (${scopedDailyBills.size})", "দৈনিক বিল (${scopedDailyBills.size})", isBangla),
                    tr("Payments (${scopedPayments.size})", "পেমেন্ট (${scopedPayments.size})", isBangla),
                    reqTabLabel,
                    tr("Activity Log (${custLogs.size})", "কার্যক্রম লগ (${custLogs.size})", isBangla)
                )
            } else {
                listOf(
                    tr("Extra Food (${scopedActiveEntries.size})", "অতিরিক্ত খাবার (${scopedActiveEntries.size})", isBangla),
                    tr("Payments (${scopedPayments.size})", "পেমেন্ট (${scopedPayments.size})", isBangla),
                    tr("Absences (${scopedAbsences.size})", "ছুটি (${scopedAbsences.size})", isBangla),
                    reqTabLabel,
                    tr("Activity Log (${custLogs.size})", "কার্যক্রম লগ (${custLogs.size})", isBangla)
                )
            }
            val safeActiveTab = activeTab.coerceIn(0, tabLabels.lastIndex)
            ScrollableTabRow(selectedTabIndex = safeActiveTab, edgePadding = 0.dp) {
                tabLabels.forEachIndexed { idx, label ->
                    Tab(
                        selected = safeActiveTab == idx,
                        onClick = { activeTab = idx },
                        text = { Text(label) },
                        modifier = Modifier.testTag("customer_detail_tab_$idx")
                    )
                }
            }
        }

        val resolvedTab = if (isDailyItemized) {
            when (activeTab.coerceIn(0, 3)) {
                0 -> "daily_bills"
                1 -> "payments"
                2 -> "requests"
                else -> "logs"
            }
        } else {
            when (activeTab.coerceIn(0, 4)) {
                0 -> "extra_food"
                1 -> "payments"
                2 -> "absences"
                3 -> "requests"
                else -> "logs"
            }
        }

        when (resolvedTab) {
            "daily_bills" -> {
                if (scopedDailyBills.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr("No daily bills recorded yet", "এখনো কোনো দৈনিক বিল নেই", isBangla),
                            subtitle = tr("Tap + Daily Bill above to record food items for this customer.", "যোগ করতে উপরের + Daily Bill বাটনে ট্যাপ করুন।", isBangla)
                        )
                    }
                } else {
                    items(scopedDailyBills, key = { it.id }) { bill ->
                        val isBillMonthLocked = data.billingCycles.any {
                            it.customerId == customer.id &&
                                it.billingMonth == bill.billingMonth &&
                                !BillingCalculator.isPreReactivationBillingCycle(customer, it) &&
                                it.locked
                        }
                        DailyBillEntryCard(
                            bill = bill,
                            isBangla = isBangla,
                            canModify = !isBusy && customer.status != "closed" && !isBillMonthLocked,
                            onCardClick = { viewingDailyBill = bill },
                            onEditClick = { editingDailyBill = bill },
                            onDeleteClick = { deletingDailyBill = bill }
                        )
                    }
                }
            }
            "extra_food" -> {
                if (scopedActiveEntries.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr(
                                "No extra food entries recorded",
                                "কোনো অতিরিক্ত খাবার এন্ট্রি নেই",
                                isBangla
                            ),
                            subtitle = tr("Tap + Extra Bill above to add an itemized extra food charge.", "যোগ করতে উপরের Extra Bill বাটনে ট্যাপ করুন।", isBangla)
                        )
                    }
                } else {
                    items(scopedActiveEntries, key = { it.id }) { e ->
                        MessCard(onClick = { editingExtraEntry = e }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${e.foodName} × ${e.quantity}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${BillingCalculator.formatDisplayDate(e.entryDate)} • ${MessLabels.mealType(e.mealType, isBangla)} • ${BillingCalculator.formatBdt(e.unitPricePoisha)}/ea",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val tsLabel = BillingCalculator.formatTimestamp(e.createdAt)
                                    Text(
                                        text = if (tsLabel != "-") {
                                            "${MessLabels.extraFoodSource(e.source, isBangla)} • $tsLabel"
                                        } else {
                                            MessLabels.extraFoodSource(e.source, isBangla)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!e.note.isNullOrBlank()) {
                                        Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            BillingCalculator.formatBdt(e.totalPricePoisha),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        StatusBadge(status = e.status, isBangla = isBangla)
                                    }
                                    IconButton(
                                        onClick = { deletingExtraEntry = e },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("detail_delete_extra_${e.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = tr("Delete Entry", "এন্ট্রি মুছুন", isBangla),
                                            tint = SemanticDanger
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "payments" -> {
                if (scopedPayments.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr(
                                "No payment records yet",
                                "এখনো কোনো পেমেন্ট নেই",
                                isBangla
                            ),
                            subtitle = tr("Tap + Payment above to record a verified payment.", "পেমেন্ট রেকর্ড করতে উপরের Payment বাটনে ট্যাপ করুন।", isBangla)
                        )
                    }
                } else {
                    items(scopedPayments, key = { it.id }) { p ->
                        val isDeposit = !BillingCalculator.isFoodBillPayment(p)
                        MessCard(
                            containerColor = if (isDeposit) InfoLight else MaterialTheme.colorScheme.surface,
                            borderColor = if (isDeposit) SemanticInfo.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${MessLabels.paymentType(p.paymentType, isBangla)} • ${MessLabels.paymentMethod(p.paymentMethod, isBangla)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isDeposit) SemanticInfo else MaterialTheme.colorScheme.onSurface
                                    )
                                    val senderOrRef = p.displaySenderOrRef()
                                    val senderPrefix = if (p.isLegacyRefOnly()) "TxID" else tr("Sender", "প্রেরক", isBangla)
                                    Text(
                                        BillingCalculator.formatDisplayDate(p.paymentDate) + (senderOrRef?.let { " • $senderPrefix: $it" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isDeposit) {
                                        Text(
                                            tr("Held separately • Not counted toward food bills", "আলাদাভাবে সংরক্ষিত • খাবার বিলে যোগ হয় না", isBangla),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SemanticInfo
                                        )
                                    }
                                    if (!p.notes.isNullOrBlank()) {
                                        Text(p.notes, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            BillingCalculator.formatBdt(p.amountPoisha),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDeposit) SemanticInfo else SemanticSuccess
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        StatusBadge(status = p.status, isBangla = isBangla)
                                    }
                                    IconButton(
                                        onClick = { editingPayment = p },
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("detail_edit_payment_${p.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = tr("Edit Payment", "পেমেন্ট সম্পাদনা", isBangla),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (p.status == "pending") {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel?.verifyOrRejectPayment(p, false) },
                                        enabled = !isBusy,
                                        colors = messDangerOutlinedButtonColors(),
                                        border = messDangerOutlinedBorder(enabled = !isBusy),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Reject", "বাতিল", isBangla)) }
                                    Button(
                                        onClick = { viewModel?.verifyOrRejectPayment(p, true) },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Verify", "যাচাই", isBangla)) }
                                }
                            }
                        }
                    }
                }
            }
            "absences" -> {
                if (scopedAbsences.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr(
                                "No absence records yet",
                                "অনুপস্থিতির তথ্য নেই",
                                isBangla
                            ),
                            subtitle = tr("Tap + Absence above to record an absence adjustment.", "ছুটি যোগ করতে উপরের Absence বাটনে ট্যাপ করুন।", isBangla)
                        )
                    }
                } else {
                    items(scopedAbsences, key = { it.id }) { a ->
                        MessCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${BillingCalculator.formatDisplayDate(a.startDate)} → ${BillingCalculator.formatDisplayDate(a.endDate)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${a.daysCount}d • ${a.mealsSkippedCount} meals • ${a.absenceType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!a.reason.isNullOrBlank()) {
                                        Text(a.reason, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (a.deductionPoisha > 0L) {
                                        Text(
                                            "-${BillingCalculator.formatBdt(a.deductionPoisha)}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = SemanticSuccess
                                        )
                                    }
                                    StatusBadge(status = a.status, isBangla = isBangla)
                                }
                            }
                            if (a.status == "pending") {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel?.reviewAbsenceRequest(a, false, data.settings, data.customers, data.packages) },
                                        enabled = !isBusy,
                                        colors = messDangerOutlinedButtonColors(),
                                        border = messDangerOutlinedBorder(enabled = !isBusy),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Reject", "বাতিল", isBangla)) }
                                    Button(
                                        onClick = { viewModel?.reviewAbsenceRequest(a, true, data.settings, data.customers, data.packages) },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Approve", "অনুমোদন", isBangla)) }
                                }
                            }
                        }
                    }
                }
            }
            "requests" -> {
                val pendingPaymentsAll = custPayments.filter { it.status.equals("pending", ignoreCase = true) }
                val pendingAbsencesAll = custAbsences.filter { it.status.equals("pending", ignoreCase = true) }
                val pendingExtrasAll = activeCustEntries.filter { it.status.equals("pending", ignoreCase = true) }
                val hasAny = custNameChangeRequests.isNotEmpty() ||
                    pendingPaymentsAll.isNotEmpty() ||
                    pendingAbsencesAll.isNotEmpty() ||
                    pendingExtrasAll.isNotEmpty()

                if (!hasAny) {
                    item {
                        EmptyStateCard(
                            title = tr("No customer requests", "কোনো আবেদন নেই", isBangla),
                            subtitle = tr(
                                "Name change requests and pending payment, absence, or extra food requests appear here.",
                                "নাম পরিবর্তনের আবেদন ও অপেক্ষমান পেমেন্ট, ছুটি বা অতিরিক্ত খাবারের আবেদন এখানে দেখাবে।",
                                isBangla
                            )
                        )
                    }
                } else {
                    if (custNameChangeRequests.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = tr("Name & Phone Change Requests", "নাম ও নম্বর পরিবর্তনের আবেদন", isBangla)
                            )
                        }
                        items(custNameChangeRequests, key = { "ncr_${it.id}" }) { req ->
                            MessCard(
                                modifier = Modifier.testTag("detail_name_change_request_${req.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (req.hasNameChange() || !req.hasPhoneChange()) {
                                            Text(
                                                text = "${tr("Name", "নাম", isBangla)}: ${req.currentName} → ${req.requestedName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (req.hasPhoneChange()) {
                                            Text(
                                                text = "${tr("Phone", "মোবাইল", isBangla)}: ${req.currentPhone.orEmpty().ifBlank { "—" }} → ${req.requestedPhone.orEmpty()}",
                                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (!req.reason.isNullOrBlank()) {
                                            Text(
                                                text = req.reason,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        val ts = BillingCalculator.formatTimestamp(req.createdAt)
                                        if (ts != "-") {
                                            Text(
                                                text = ts,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!req.rejectionReason.isNullOrBlank() && req.status.equals("rejected", ignoreCase = true)) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "${tr("Reason", "কারণ", isBangla)}: ${req.rejectionReason}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SemanticDanger
                                            )
                                        }
                                    }
                                    StatusBadge(status = req.status, isBangla = isBangla)
                                }
                                if (req.status.equals("pending", ignoreCase = true)) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { rejectingNameChange = req },
                                            enabled = !isBusy,
                                            colors = messDangerOutlinedButtonColors(),
                                            border = messDangerOutlinedBorder(enabled = !isBusy),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("reject_name_change_${req.id}")
                                        ) { Text(tr("Reject", "বাতিল", isBangla)) }
                                        Button(
                                            onClick = {
                                                viewModel?.reviewNameChangeRequest(request = req, approve = true)
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("approve_name_change_${req.id}")
                                        ) { Text(tr("Approve", "অনুমোদন", isBangla)) }
                                    }
                                }
                            }
                        }
                    }

                    if (pendingPaymentsAll.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = tr("Pending Payment Requests", "অপেক্ষমান পেমেন্ট আবেদন", isBangla)
                            )
                        }
                        items(pendingPaymentsAll, key = { "req_pay_${it.id}" }) { p ->
                            val isDeposit = !BillingCalculator.isFoodBillPayment(p)
                            MessCard(
                                containerColor = if (isDeposit) InfoLight else MaterialTheme.colorScheme.surface,
                                borderColor = if (isDeposit) SemanticInfo.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${MessLabels.paymentType(p.paymentType, isBangla)} • ${MessLabels.paymentMethod(p.paymentMethod, isBangla)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            BillingCalculator.formatDisplayDate(p.paymentDate) +
                                                (p.displaySenderOrRef()?.let { " • $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        BillingCalculator.formatBdt(p.amountPoisha),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDeposit) SemanticInfo else SemanticSuccess
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel?.verifyOrRejectPayment(p, false) },
                                        enabled = !isBusy,
                                        colors = messDangerOutlinedButtonColors(),
                                        border = messDangerOutlinedBorder(enabled = !isBusy),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Reject", "বাতিল", isBangla)) }
                                    Button(
                                        onClick = { viewModel?.verifyOrRejectPayment(p, true) },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Verify", "যাচাই", isBangla)) }
                                }
                            }
                        }
                    }

                    if (pendingAbsencesAll.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = tr("Pending Absence Requests", "অপেক্ষমান ছুটির আবেদন", isBangla)
                            )
                        }
                        items(pendingAbsencesAll, key = { "req_abs_${it.id}" }) { a ->
                            MessCard {
                                Text(
                                    "${BillingCalculator.formatDisplayDate(a.startDate)} → ${BillingCalculator.formatDisplayDate(a.endDate)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${a.daysCount}d • ${a.mealsSkippedCount} meals • ${a.reason.orEmpty()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel?.reviewAbsenceRequest(a, false, data.settings, data.customers, data.packages) },
                                        enabled = !isBusy,
                                        colors = messDangerOutlinedButtonColors(),
                                        border = messDangerOutlinedBorder(enabled = !isBusy),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Reject", "বাতিল", isBangla)) }
                                    Button(
                                        onClick = { viewModel?.reviewAbsenceRequest(a, true, data.settings, data.customers, data.packages) },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Approve", "অনুমোদন", isBangla)) }
                                }
                            }
                        }
                    }

                    if (pendingExtrasAll.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = tr("Pending Extra Food Requests", "অপেক্ষমান অতিরিক্ত খাবার আবেদন", isBangla)
                            )
                        }
                        items(pendingExtrasAll, key = { "req_ext_${it.id}" }) { e ->
                            MessCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${e.foodName} × ${e.quantity}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${BillingCalculator.formatDisplayDate(e.entryDate)} • ${MessLabels.mealType(e.mealType, isBangla)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        BillingCalculator.formatBdt(e.totalPricePoisha),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel?.reviewExtraFoodEntry(
                                                entry = e,
                                                newQuantity = e.quantity,
                                                newStatus = "rejected",
                                                note = e.note,
                                                onDone = {}
                                            )
                                        },
                                        enabled = !isBusy,
                                        colors = messDangerOutlinedButtonColors(),
                                        border = messDangerOutlinedBorder(enabled = !isBusy),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Reject", "বাতিল", isBangla)) }
                                    Button(
                                        onClick = {
                                            viewModel?.reviewExtraFoodEntry(
                                                entry = e,
                                                newQuantity = e.quantity,
                                                newStatus = "approved",
                                                note = e.note,
                                                onDone = {}
                                            )
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.weight(1f)
                                    ) { Text(tr("Approve", "অনুমোদন", isBangla)) }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                if (custLogs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = tr("No customer activity logged yet", "কোনো কার্যক্রম লগ নেই", isBangla),
                            subtitle = tr("Administrative edits, extra bills, payments, and approvals appear here.", "সদস্যের সকল পরিবর্তনের ইতিহাস এখানে দেখাবে।", isBangla)
                        )
                    }
                } else {
                    items(custLogs, key = { it.id }) { log ->
                        MessCard {
                            Text(log.action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(log.summary, style = MaterialTheme.typography.bodyMedium)
                            Text("By ${log.actorName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showEditCustomer) {
        CustomerEditorDialog(
            existing = customer,
            packages = data.packages,
            isBangla = isBangla,
            isBusy = isBusy,
            reviewerName = data.currentAdminName,
            reviewerPhone = data.currentAdminPhone,
            onDismiss = { showEditCustomer = false },
            onSaveWithRejection = { name, phone, email, pkg, joinDate, mealStart, advPoisha, status, billingType, reasonCode, reasonNote ->
                viewModel?.saveCustomer(
                    existingId = customer.id,
                    userId = customer.userId,
                    fullName = name,
                    phone = phone,
                    email = email,
                    pkg = pkg,
                    joiningDate = joinDate,
                    mealStartingDate = mealStart,
                    initialAdvanceAmountPoisha = advPoisha,
                    status = status,
                    previousStatus = customer.status,
                    billingType = billingType,
                    rejectionReasonCode = reasonCode,
                    rejectionNote = reasonNote
                ) {
                    showEditCustomer = false
                }
            }
        )
    }

    if (showChangeBillingTypeDialog) {
        ChangeBillingTypeDialog(
            customer = customer,
            packages = data.packages,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showChangeBillingTypeDialog = false },
            onConfirm = { targetType, effectiveDate, newPkg ->
                viewModel?.changeCustomerBillingType(
                    customer = customer,
                    targetBillingType = targetType,
                    effectiveDate = effectiveDate,
                    newPackage = newPkg
                ) {
                    showChangeBillingTypeDialog = false
                }
            }
        )
    }

    if (showAddDailyBillDialog || editingDailyBill != null) {
        val editingTarget = editingDailyBill
        LaunchedEffect(editingTarget?.id) {
            selectedDailyBillMealType = editingTarget?.normalizedMealType() ?: "breakfast"
        }
        DailyBillEditorDialog(
            recentCustomItems = data.recentCustomItemsFor(customer, targetRecentItems),
            editingBill = editingTarget,
            targetCustomerName = customer.fullName,
            isBangla = isBangla,
            isSubmitting = isBusy,
            onDismiss = {
                showAddDailyBillDialog = false
                editingDailyBill = null
            },
            onMealTypeSelected = { selectedDailyBillMealType = it },
            onSubmit = { billDate, items, note, token ->
                if (editingTarget != null) {
                    viewModel?.updateDailyBill(
                        customer = customer,
                        bill = editingTarget,
                        billDate = billDate,
                        items = items,
                        note = note,
                        mealType = selectedDailyBillMealType
                    ) {
                        editingDailyBill = null
                    }
                } else {
                    viewModel?.createDailyBill(
                        customer = customer,
                        billDate = billDate,
                        items = items,
                        note = note,
                        submissionToken = token,
                        mealType = selectedDailyBillMealType
                    ) {
                        showAddDailyBillDialog = false
                    }
                }
            }
        )
    }

    viewingDailyBill?.let { detailBill ->
        val isBillMonthLocked = data.billingCycles.any {
            it.customerId == customer.id &&
                it.billingMonth == detailBill.billingMonth &&
                !BillingCalculator.isPreReactivationBillingCycle(customer, it) &&
                it.locked
        }
        DailyBillDetailDialog(
            bill = detailBill,
            isBangla = isBangla,
            canModify = !isBusy && customer.status != "closed" && !isBillMonthLocked,
            onDismiss = { viewingDailyBill = null },
            onEdit = {
                viewingDailyBill = null
                editingDailyBill = detailBill
            },
            onDelete = {
                viewingDailyBill = null
                deletingDailyBill = detailBill
            }
        )
    }

    deletingDailyBill?.let { delBill ->
        DeleteDailyBillConfirmDialog(
            bill = delBill,
            isBangla = isBangla,
            isSubmitting = isBusy,
            onDismiss = { deletingDailyBill = null },
            onConfirm = {
                viewModel?.deleteDailyBill(customer, delBill) {
                    deletingDailyBill = null
                }
            }
        )
    }

    if (showManualExtraDialog) {
        AdminManualExtraFoodDialog(
            customers = listOf(customer),
            initialCustomer = customer,
            recentCustomItemsForCustomer = { cust ->
                val isSameCustomer = cust.id == customer.id ||
                    (cust.userId.isNotBlank() && cust.userId == customer.userId)
                data.recentCustomItemsFor(
                    customer = cust,
                    storedItems = if (isSameCustomer) targetRecentItems else emptyList()
                )
            },
            onTargetCustomerChanged = { cust -> viewModel?.observeRecentItemsFor(cust) },
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showManualExtraDialog = false },
            onSubmitBatch = { cust, draftItems, mealType, entryDate, note, token ->
                viewModel?.addManualExtraFoodBatch(
                    customer = cust,
                    items = draftItems,
                    mealType = mealType,
                    entryDate = entryDate,
                    note = note,
                    submissionToken = token
                ) {
                    showManualExtraDialog = false
                }
            }
        )
    }

    if (editingExtraEntry != null) {
        val target = editingExtraEntry!!
        AdminEditExtraEntryDialog(
            entry = target,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { editingExtraEntry = null },
            onDelete = {
                editingExtraEntry = null
                viewModel?.deleteExtraFoodEntry(target)
            },
            onSave = { foodName, mealType, entryDate, qty, unitPrice, newStatus, note ->
                viewModel?.reviewExtraFoodEntry(
                    entry = target,
                    newQuantity = qty,
                    newStatus = newStatus,
                    note = note,
                    newFoodName = foodName,
                    newMealType = mealType,
                    newEntryDate = entryDate,
                    newUnitPricePoisha = unitPrice
                ) {
                    editingExtraEntry = null
                }
            }
        )
    }

    if (deletingExtraEntry != null) {
        val target = deletingExtraEntry!!
        AlertDialog(
            onDismissRequest = { deletingExtraEntry = null },
            title = { Text(tr("Delete Extra Food Entry?", "অতিরিক্ত খাবার এন্ট্রি মুছবেন?", isBangla)) },
            text = {
                Text(
                    tr(
                        "Remove ${target.foodName} (${BillingCalculator.formatBdt(target.totalPricePoisha)}) from ${customer.fullName}'s bill? Their bill recalculates immediately.",
                        "${customer.fullName}-এর বিল থেকে ${target.foodName} (${BillingCalculator.formatBdt(target.totalPricePoisha)}) মুছে ফেলবেন? বিল স্বয়ংক্রিয়ভাবে হালনাগাদ হবে।",
                        isBangla
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel?.deleteExtraFoodEntry(target) {
                            deletingExtraEntry = null
                        }
                    },
                    enabled = !isBusy,
                    colors = messDangerButtonColors(),
                    modifier = Modifier.testTag("confirm_detail_delete_extra_button")
                ) {
                    Text(tr("Delete", "মুছুন", isBangla))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingExtraEntry = null }) {
                    Text(tr("Cancel", "বাতিল", isBangla))
                }
            }
        )
    }

    if (showPaymentDialog) {
        RecordPaymentAdminDialog(
            customers = listOf(customer),
            initialCustomer = customer,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showPaymentDialog = false },
            onSubmit = { cust, amount, method, type, senderVal, date, notes ->
                val isBank = method.equals("bank_transfer", ignoreCase = true)
                viewModel?.recordDirectPayment(
                    customer = cust,
                    billingMonth = date.take(7),
                    amountPoisha = amount,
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

    if (showAbsenceDialog) {
        AdminRecordAbsenceDialog(
            customer = customer,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showAbsenceDialog = false },
            onSubmit = { startDate, endDate, daysCount, absenceType, mealsSkipped, reason ->
                viewModel?.submitAbsenceOnBehalf(
                    customer = customer,
                    startDate = startDate,
                    endDate = endDate,
                    daysCount = daysCount,
                    absenceType = absenceType,
                    mealsSkippedCount = mealsSkipped,
                    reason = reason,
                    settings = data.settings,
                    packages = data.packages
                ) {
                    showAbsenceDialog = false
                }
            }
        )
    }

    editingPayment?.let { target ->
        AdminEditPaymentDialog(
            payment = target,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { editingPayment = null },
            onSave = { amountPoisha, paymentDate, billingMonth, method, type, senderVal, notes, status ->
                viewModel?.updatePayment(
                    payment = target,
                    amountPoisha = amountPoisha,
                    paymentDate = paymentDate,
                    billingMonth = billingMonth,
                    paymentMethod = method,
                    paymentType = type,
                    senderOrAccount = senderVal,
                    notes = notes,
                    status = status
                ) {
                    editingPayment = null
                }
            }
        )
    }

    if (showAddDepositDialog) {
        AddSecurityDepositDialog(
            customerName = customer.fullName,
            currentTotalDepositPoisha = originalDepositPoisha,
            isBangla = isBangla,
            isSubmitting = isBusy,
            onDismiss = { showAddDepositDialog = false },
            onSubmit = { amountPoisha, method, senderOrAccount, paymentDate, notes ->
                viewModel?.addSecurityDeposit(
                    customer = customer,
                    amountPoisha = amountPoisha,
                    paymentMethod = method,
                    senderOrAccount = senderOrAccount,
                    paymentDate = paymentDate,
                    notes = notes
                ) {
                    showAddDepositDialog = false
                }
            }
        )
    }

    rejectingNameChange?.let { req ->
        var reason by remember(req.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!isBusy) rejectingNameChange = null },
            title = { Text(tr("Reject Name Change?", "নাম পরিবর্তন বাতিল করবেন?", isBangla)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            "Reject ${req.currentName} → ${req.requestedName}",
                            "${req.currentName} → ${req.requestedName} বাতিল করুন",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(tr("Reason (Optional)", "কারণ (ঐচ্ছিক)", isBangla)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel?.reviewNameChangeRequest(
                            request = req,
                            approve = false,
                            rejectionReason = reason.trim().ifBlank { null }
                        ) {
                            rejectingNameChange = null
                        }
                    },
                    enabled = !isBusy,
                    colors = messDangerButtonColors()
                ) { Text(tr("Reject", "বাতিল", isBangla)) }
            },
            dismissButton = {
                TextButton(onClick = { rejectingNameChange = null }, enabled = !isBusy) {
                    Text(tr("Cancel", "বন্ধ করুন", isBangla))
                }
            }
        )
    }

    if (showEditDepositDialog) {
        EditSecurityDepositDialog(
            customer = customer,
            deposit = depositRecord,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showEditDepositDialog = false },
            onSubmit = { newOrig, date, method, txRef, notes ->
                viewModel?.editSecurityDeposit(
                    customer = customer,
                    newOriginalAmountPoisha = newOrig,
                    depositDate = date,
                    paymentMethod = method,
                    transactionRef = txRef,
                    notes = notes
                ) {
                    showEditDepositDialog = false
                }
            }
        )
    }

    if (showRefundDepositDialog) {
        SecurityDepositRefundDialog(
            customer = customer,
            deposit = depositRecord,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = { showRefundDepositDialog = false },
            onSubmit = { refundAmt, method, date, txRef, notes, key ->
                viewModel?.recordSecurityDepositRefund(
                    customer = customer,
                    refundAmountPoisha = refundAmt,
                    refundMethod = method,
                    refundDate = date,
                    transactionRef = txRef,
                    notes = notes,
                    idempotencyKey = key
                ) {
                    showRefundDepositDialog = false
                }
            }
        )
    }

    if (showCloseMembershipDialog) {
        val mealsPerDay = customer.effectiveMealsPerDay(data.packages)
        CloseMembershipDialog(
            customer = customer,
            extraFoodEntries = custEntries,
            absenceRequests = custAbsences,
            payments = custPayments,
            securityDeposit = depositRecord,
            settings = data.settings,
            mealsPerDay = mealsPerDay,
            isBangla = isBangla,
            isBusy = isBusy,
            dailyBills = custDailyBills,
            onDismiss = { showCloseMembershipDialog = false },
            onConfirmClose = { leavingDate, otherChg, credApp, refundNow, refAmt, refMethod, refRef, refNotes, token ->
                viewModel?.closeMembershipAndFinalizeBill(
                    customer = customer,
                    leavingDate = leavingDate,
                    otherChargesPoisha = otherChg,
                    creditsAppliedPoisha = credApp,
                    refundDepositNow = refundNow,
                    depositRefundAmountPoisha = refAmt,
                    depositRefundMethod = refMethod,
                    depositRefundRef = refRef,
                    depositRefundNotes = refNotes,
                    idempotencyToken = token
                ) {
                    showCloseMembershipDialog = false
                }
            }
        )
    }

    if (showPhotoViewer) {
        Dialog(
            onDismissRequest = { showPhotoViewer = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { showPhotoViewer = false }
                    .testTag("customer_photo_viewer_dialog"),
                contentAlignment = Alignment.Center
            ) {
                if (!customer.profileImageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = customer.profileImageUrl,
                        contentDescription = customer.fullName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                            .clickable(enabled = false) {}
                    )
                } else {
                    CustomerAvatar(
                        name = customer.fullName,
                        imageUrl = null,
                        size = 180.dp
                    )
                }
                IconButton(
                    onClick = { showPhotoViewer = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        .testTag("customer_photo_viewer_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = tr("Close photo viewer", "বন্ধ করুন", isBangla),
                        tint = Color.White
                    )
                }
                Text(
                    text = customer.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(24.dp)
                )
            }
        }
    }

    if (showReactivateConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) showReactivateConfirmDialog = false },
            title = { Text(tr("Reactivate Membership?", "সদস্যপদ পুনরায় চালু করবেন?", isBangla)) },
            text = {
                Text(
                    tr(
                        "${customer.fullName} will start fresh from Day 1 with zero carryover. They will choose a billing type, submit a new security deposit, and select a new meal start date. All past bills and payments remain archived.",
                        "${customer.fullName} শূন্য ব্যালেন্স নিয়ে নতুনভাবে (Day 1) শুরু করবেন। তাকে বিলিং ধরন নির্বাচন, নতুন জামানত জমা ও নতুন খাবার শুরুর তারিখ নির্ধারণ করতে হবে। পূর্বের সকল বিল ও পেমেন্ট ইতিহাস সংরক্ষিত থাকবে।",
                        isBangla
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel?.reactivateMembershipFreshStart(customer) {
                            showReactivateConfirmDialog = false
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("confirm_reactivate_membership_button")
                ) {
                    Text(tr("Reactivate", "পুনরায় চালু করুন", isBangla))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showReactivateConfirmDialog = false },
                    enabled = !isBusy
                ) {
                    Text(tr("Cancel", "বাতিল", isBangla))
                }
            }
        )
    }

    if (showOlderDetailMonthsDialog) {
        SharedOlderMonthSelectorDialog(
            olderMonths = detailMonthPartition.olderMonths,
            selectedMonth = selectedDetailMonth,
            isAllTimeSelected = isDetailAllTime,
            accountingStartMonth = data.accountingStartMonth,
            currentReferenceMonth = detailMonthPartition.effectiveCurrentMonth,
            isBangla = isBangla,
            onSelectMonth = { m ->
                isDetailAllTime = false
                selectedDetailMonth = m
            },
            onSelectCurrentMonth = {
                isDetailAllTime = false
                selectedDetailMonth = detailMonthPartition.effectiveCurrentMonth
            },
            onDismiss = { showOlderDetailMonthsDialog = false }
        )
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = (if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium).copy(fontFeatureSettings = "tnum"),
            color = valueColor,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}
