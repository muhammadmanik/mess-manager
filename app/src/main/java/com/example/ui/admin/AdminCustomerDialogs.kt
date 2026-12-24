package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.CustomerStatus
import com.example.data.model.MealPackage
import com.example.data.model.RejectionReasonCode
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.MessCard
import com.example.ui.components.PaymentSenderInputField
import com.example.ui.components.messDangerButtonColors
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.components.messOutlinedTextFieldColors
import com.example.ui.theme.DangerLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.SurfaceSecondary
import com.example.ui.theme.WarningLight
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr

@Composable
fun CustomerEditorDialog(
    existing: CustomerProfile?,
    packages: List<MealPackage>,
    isBangla: Boolean,
    isBusy: Boolean,
    reviewerName: String = "",
    reviewerPhone: String = "",
    onDismiss: () -> Unit,
    onSave: (
        fullName: String,
        phone: String,
        email: String?,
        pkg: MealPackage?,
        joiningDate: String,
        mealStartingDate: String,
        initialAdvanceAmountPoisha: Long,
        status: String,
        billingType: BillingType
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onSaveWithRejection: ((
        fullName: String,
        phone: String,
        email: String?,
        pkg: MealPackage?,
        joiningDate: String,
        mealStartingDate: String,
        initialAdvanceAmountPoisha: Long,
        status: String,
        billingType: BillingType,
        rejectionReasonCode: RejectionReasonCode?,
        rejectionNote: String?
    ) -> Unit)? = null
) {
    val activePkgs = remember(packages, existing?.packageId) {
        packages
            .filter { it.active || it.id == existing?.packageId }
            .sortedWith(compareBy<MealPackage> { it.mealsPerDay }.thenBy { it.pricePoisha })
    }
    var name by remember { mutableStateOf(existing?.fullName ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var billingType by remember {
        mutableStateOf(existing?.effectiveBillingType() ?: BillingType.MONTHLY_PACKAGE)
    }
    var selectedPkg by remember {
        mutableStateOf(
            activePkgs.firstOrNull { it.id == existing?.packageId }
                ?: if (
                    (existing == null || existing.status == "pending") &&
                    (existing?.effectiveBillingType() ?: BillingType.MONTHLY_PACKAGE) == BillingType.MONTHLY_PACKAGE
                ) {
                    activePkgs.firstOrNull()
                } else {
                    null
                }
        )
    }
    var joinDate by remember { mutableStateOf(existing?.joiningDate?.ifBlank { BillingCalculator.todayDate() } ?: BillingCalculator.todayDate()) }
    var mealStartDate by remember {
        mutableStateOf(
            existing?.mealStartingDate?.takeIf { it.isNotBlank() }
                ?: if (existing == null) BillingCalculator.todayDate() else ""
        )
    }
    var advanceTakaStr by remember {
        mutableStateOf(
            existing?.initialAdvanceAmountPoisha?.takeIf { it > 0L }?.let { (it / 100L).toString() } ?: ""
        )
    }
    var status by remember {
        mutableStateOf(
            if (existing?.normalizedStatus() == CustomerStatus.PENDING.key) CustomerStatus.ACTIVE.key
            else (existing?.normalizedStatus() ?: CustomerStatus.ACTIVE.key)
        )
    }

    val isDailyItemized = billingType == BillingType.DAILY_ITEMIZED
    val advancePoisha = if (advanceTakaStr.isBlank()) 0L else (BillingCalculator.takaToPoisha(advanceTakaStr) ?: -1L)
    val mealDateValid = mealStartDate.isBlank() || BillingCalculator.isValidIsoDate(mealStartDate)
    var showRejectionReasonPicker by remember { mutableStateOf(false) }

    val wasAlreadyRejected = existing?.normalizedStatus() == CustomerStatus.REJECTED.key
    val isTransitioningToRejected = status == CustomerStatus.REJECTED.key && !wasAlreadyRejected

    val dispatchSave: (RejectionReasonCode?, String?) -> Unit = { reasonCode, reasonNote ->
        val pkgToSave = if (isDailyItemized) {
            null
        } else if (status == "active") {
            selectedPkg ?: activePkgs.firstOrNull()
        } else {
            selectedPkg
        }
        if (onSaveWithRejection != null) {
            onSaveWithRejection(
                name,
                phone,
                email,
                pkgToSave,
                joinDate,
                mealStartDate,
                advancePoisha.coerceAtLeast(0L),
                status,
                billingType,
                reasonCode,
                reasonNote
            )
        } else {
            onSave(
                name,
                phone,
                email,
                pkgToSave,
                joinDate,
                mealStartDate,
                advancePoisha.coerceAtLeast(0L),
                status,
                billingType
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    existing == null -> tr("Add Customer", "নতুন সদস্য", isBangla)
                    existing.status == "pending" -> tr("Review & Approve Member", "সদস্য অনুমোদন ও সিস্টেম", isBangla)
                    else -> tr("Edit Customer", "সদস্য সম্পাদনা", isBangla)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (existing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CustomerAvatar(
                            name = existing.fullName,
                            imageUrl = existing.profileImageUrl,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = existing.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = existing.phone.ifBlank { existing.email ?: "" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Full Name", "নাম", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(tr("Phone", "মোবাইল", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email (${tr("Optional", "ঐচ্ছিক", isBangla)})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerField(
                    label = tr("Joining Date", "যোগদানের তারিখ", isBangla),
                    value = joinDate,
                    onDateSelected = { joinDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "customer_join_date"
                )
                IsoDatePickerField(
                    label = if (isDailyItemized) {
                        tr("Starting Date", "শুরুর তারিখ", isBangla)
                    } else {
                        tr("Meal Starting Date", "মিল শুরুর তারিখ", isBangla)
                    },
                    value = mealStartDate,
                    onDateSelected = { mealStartDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "customer_meal_start_date"
                )
                OutlinedTextField(
                    value = advanceTakaStr,
                    onValueChange = { advanceTakaStr = it.filter { c -> c.isDigit() } },
                    label = { Text(tr("Security Deposit / জামানত (৳)", "নিরাপত্তা জামানত (৳)", isBangla)) },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_initial_advance_input")
                )

                Text(tr("Billing System", "বিলিং পদ্ধতি", isBangla), style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BillingType.entries) { bt ->
                        FilterChip(
                            selected = billingType == bt,
                            onClick = {
                                billingType = bt
                                if (bt == BillingType.DAILY_ITEMIZED) {
                                    selectedPkg = null
                                } else if (selectedPkg == null) {
                                    selectedPkg = activePkgs.firstOrNull()
                                }
                            },
                            label = { Text(MessLabels.billingType(bt, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = billingType == bt),
                            modifier = Modifier.testTag("customer_editor_billing_type_${bt.key}")
                        )
                    }
                }

                if (!isDailyItemized) {
                    Text(tr("Monthly Package", "মাসিক প্যাকেজ", isBangla), style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (status != "active") {
                            item {
                                FilterChip(
                                    selected = selectedPkg == null,
                                    onClick = { selectedPkg = null },
                                    label = { Text(tr("None", "প্যাকেজ নেই", isBangla)) },
                                    colors = messFilterChipColors(),
                                    border = messFilterChipBorder(enabled = true, selected = selectedPkg == null)
                                )
                            }
                        }
                        items(activePkgs) { p ->
                            FilterChip(
                                selected = selectedPkg?.id == p.id,
                                onClick = { selectedPkg = p },
                                label = { Text("${p.name} (${BillingCalculator.formatBdt(p.pricePoisha)})") },
                                colors = messFilterChipColors(),
                                border = messFilterChipBorder(enabled = true, selected = selectedPkg?.id == p.id)
                            )
                        }
                    }
                } else {
                    Text(
                        text = tr(
                            "No fixed monthly package. Customer pays only for recorded daily itemized food bills.",
                            "কোনো মাসিক প্যাকেজ নেই। শুধুমাত্র প্রতিদিনের খাবারের তালিকা অনুযায়ী বিল হবে।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(tr("Account Status", "অ্যাকাউন্ট স্ট্যাটাস", isBangla), style = MaterialTheme.typography.labelLarge)
                val statusOptions = remember { CustomerStatus.editOptions.map { it.key } }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("customer_editor_status_row")
                ) {
                    items(statusOptions) { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = {
                                status = st
                                if (st == CustomerStatus.ACTIVE.key && !isDailyItemized && selectedPkg == null) {
                                    selectedPkg = activePkgs.firstOrNull()
                                }
                            },
                            label = { Text(MessLabels.status(st, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = status == st),
                            modifier = Modifier.testTag("customer_editor_status_$st")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isTransitioningToRejected && onSaveWithRejection != null) {
                        showRejectionReasonPicker = true
                    } else {
                        dispatchSave(null, null)
                    }
                },
                enabled = !isBusy &&
                    name.isNotBlank() &&
                    phone.trim().length <= 30 &&
                    BillingCalculator.isValidIsoDate(joinDate) &&
                    mealDateValid &&
                    advancePoisha >= 0L &&
                    (isDailyItemized || status != "active" || selectedPkg != null),
                modifier = Modifier.testTag("customer_editor_save_button")
            ) {
                Text(
                    when {
                        existing?.status == "pending" && status == "active" ->
                            tr("Approve & Activate", "অনুমোদন ও সক্রিয় করুন", isBangla)
                        isTransitioningToRejected ->
                            tr("Select Reason & Reject", "কারণ নির্বাচন ও প্রত্যাখ্যান", isBangla)
                        else ->
                            tr("Save", "সংরক্ষণ", isBangla)
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )

    if (showRejectionReasonPicker) {
        RejectionReasonPickerDialog(
            customerName = name.ifBlank { existing?.fullName.orEmpty() },
            depositAmountPoisha = advancePoisha.takeIf { it >= 100L },
            reviewerName = reviewerName,
            reviewerPhone = reviewerPhone,
            isBangla = isBangla,
            isBusy = isBusy,
            onDismiss = {
                if (!isBusy) showRejectionReasonPicker = false
            },
            onConfirm = { reasonCode, optionalNote ->
                showRejectionReasonPicker = false
                dispatchSave(reasonCode, optionalNote)
            }
        )
    }
}

@Composable
fun RejectionReasonPickerDialog(
    customerName: String,
    depositAmountPoisha: Long? = null,
    reviewerName: String = "",
    reviewerPhone: String = "",
    isBangla: Boolean,
    isBusy: Boolean,
    isProcessingTarget: Boolean = isBusy,
    title: String = tr("Reject Customer Request", "আবেদন প্রত্যাখ্যানের কারণ", isBangla),
    onDismiss: () -> Unit,
    onConfirm: (reasonCode: RejectionReasonCode, optionalNote: String?) -> Unit
) {
    var selectedReason by remember { mutableStateOf<RejectionReasonCode?>(null) }
    var optionalNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (depositAmountPoisha != null && depositAmountPoisha >= 100L) {
                        tr(
                            "Select a mandatory reason to reject $customerName's request (${BillingCalculator.formatBdt(depositAmountPoisha)}).",
                            "$customerName-এর আবেদন (${BillingCalculator.formatBdt(depositAmountPoisha)}) প্রত্যাখ্যান করতে একটি কারণ নির্বাচন করুন।",
                            isBangla
                        )
                    } else {
                        tr(
                            "Select a mandatory reason to mark $customerName as Rejected.",
                            "$customerName-কে প্রত্যাখ্যান করতে অবশ্যই একটি কারণ নির্বাচন করুন।",
                            isBangla
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RejectionReasonCode.entries.forEach { reason ->
                        val isSelected = selectedReason == reason
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) {
                                DangerLight
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) SemanticDanger else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(enabled = !isBusy) { selectedReason = reason }
                                .testTag("rejection_reason_option_${reason.key}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = if (!isBusy) {
                                        { selectedReason = reason }
                                    } else null,
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = SemanticDanger
                                    )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = reason.label(isBangla),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) SemanticDanger else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = reason.shortDescription(isBangla),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                selectedReason?.let { chosen ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WarningLight,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rejection_reason_preview")
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = tr("Customer will see:", "গ্রাহক যে বার্তাটি দেখবেন:", isBangla),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SemanticWarning
                            )
                            Text(
                                text = chosen.buildCustomerMessageBn(reviewerName, reviewerPhone),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = optionalNote,
                    onValueChange = { optionalNote = it.take(300) },
                    enabled = !isBusy,
                    label = { Text(tr("Additional Note (Optional)", "অতিরিক্ত নোট (ঐচ্ছিক)", isBangla)) },
                    placeholder = { Text(tr("Optional internal or extra note", "ঐচ্ছিক অতিরিক্ত তথ্য", isBangla)) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reject_deposit_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = selectedReason ?: return@Button
                    val cleanNote = optionalNote.trim().takeIf { it.isNotEmpty() }
                    onConfirm(chosen, cleanNote)
                },
                enabled = !isBusy && selectedReason != null,
                colors = messDangerButtonColors(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_reject_deposit_button")
            ) {
                if (isProcessingTarget) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onError,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(tr("Confirm Reject", "প্রত্যাখ্যান নিশ্চিত করুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_reject_deposit_button")
            ) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        },
        modifier = Modifier.testTag("reject_deposit_dialog")
    )
}

@Composable
fun ChangeBillingTypeDialog(
    customer: CustomerProfile,
    packages: List<MealPackage>,
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (targetType: BillingType, effectiveDate: String, newPackage: MealPackage?) -> Unit
) {
    val currentType = customer.effectiveBillingType()
    val targetType = if (currentType == BillingType.MONTHLY_PACKAGE) {
        BillingType.DAILY_ITEMIZED
    } else {
        BillingType.MONTHLY_PACKAGE
    }
    val activePkgs = remember(packages) {
        packages
            .filter { it.active }
            .sortedWith(compareBy<MealPackage> { it.mealsPerDay }.thenBy { it.pricePoisha })
    }
    var effectiveDate by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var selectedPkg by remember(activePkgs) { mutableStateOf(activePkgs.firstOrNull()) }

    val startFloor = BillingCalculator.effectiveStartDate(customer)
    val dateValid = BillingCalculator.isValidIsoDate(effectiveDate) && effectiveDate >= startFloor
    val packageValid = targetType == BillingType.DAILY_ITEMIZED || selectedPkg != null

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        modifier = Modifier.testTag("change_billing_type_dialog"),
        title = { Text(tr("Change Billing Type", "বিলিং পদ্ধতি পরিবর্তন করুন", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${customer.fullName}: ${MessLabels.billingType(currentType, isBangla)} → ${MessLabels.billingType(targetType, isBangla)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                MessCard(
                    containerColor = WarningLight,
                    borderColor = SemanticWarning.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = tr(
                            "Switching billing systems locks all completed historical months before ${BillingCalculator.formatMonthLabel(effectiveDate.take(7), false)} so past ledgers never change. If switching mid-month, charges accrued before ${BillingCalculator.formatDisplayDate(effectiveDate)} remain preserved without double billing.",
                            "বিলিং পদ্ধতি পরিবর্তন করলে ${BillingCalculator.formatMonthLabel(effectiveDate.take(7), true)}-এর আগের সকল মাসের হিসাব লক থাকবে যেন পূর্বের হিসাব পরিবর্তন না হয়। মাসের মাঝামাঝি পরিবর্তন করলে ${BillingCalculator.formatDisplayDate(effectiveDate)}-এর আগের হিসাব অক্ষুণ্ণ থাকবে।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                IsoDatePickerField(
                    label = tr("Effective Date", "কার্যকর তারিখ", isBangla),
                    value = effectiveDate,
                    onDateSelected = { effectiveDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "change_billing_effective_date"
                )
                if (!dateValid) {
                    Text(
                        text = tr(
                            "Effective date must be on or after ${BillingCalculator.formatDisplayDate(startFloor)}.",
                            "কার্যকর তারিখ অবশ্যই ${BillingCalculator.formatDisplayDate(startFloor)} বা তার পরে হতে হবে।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (targetType == BillingType.MONTHLY_PACKAGE) {
                    Text(
                        text = tr("Select New Monthly Package *", "নতুন মাসিক প্যাকেজ নির্বাচন করুন *", isBangla),
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (activePkgs.isEmpty()) {
                        Text(
                            text = tr("No active meal packages found. Create an active package first.", "কোনো সক্রিয় প্যাকেজ নেই। আগে একটি প্যাকেজ তৈরি করুন।", isBangla),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(activePkgs, key = { it.id }) { p ->
                                FilterChip(
                                    selected = selectedPkg?.id == p.id,
                                    onClick = { selectedPkg = p },
                                    label = { Text("${p.name} (${BillingCalculator.formatBdt(p.pricePoisha)})") },
                                    colors = messFilterChipColors(),
                                    border = messFilterChipBorder(enabled = true, selected = selectedPkg?.id == p.id),
                                    modifier = Modifier.testTag("switch_package_chip_${p.id}")
                                )
                            }
                        }
                    }
                } else {
                    MessCard(
                        containerColor = SurfaceSecondary
                    ) {
                        Text(
                            text = tr(
                                "New System: Daily Bill System (No fixed monthly package fee, no daily accrual, no absence deduction).",
                                "নতুন পদ্ধতি: দৈনিক বিল সিস্টেম (মাসিক প্যাকেজ চার্জ নেই, ছুটি কর্তন নেই — শুধু দৈনিক খাবারের বিল)।",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(targetType, effectiveDate, selectedPkg) },
                enabled = !isBusy && dateValid && packageValid,
                modifier = Modifier.testTag("confirm_change_billing_type_button")
            ) {
                Text(tr("Confirm Switch", "পরিবর্তন নিশ্চিত করুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { if (!isBusy) onDismiss() },
                enabled = !isBusy
            ) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )
}

@Composable
fun RecordPaymentAdminDialog(
    customers: List<CustomerProfile>,
    initialCustomer: CustomerProfile? = null,
    billingMonth: String = BillingCalculator.currentBillingMonth(),
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (CustomerProfile, Long, String, String, String?, String, String?) -> Unit
) {
    var selectedCustomer by remember { mutableStateOf(initialCustomer ?: customers.first()) }
    var amountStr by remember { mutableStateOf("2000") }
    var method by remember { mutableStateOf("cash") }
    var type by remember { mutableStateOf("full") }
    var senderInput by remember { mutableStateOf("") }
    var showSenderError by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var notes by remember { mutableStateOf("") }
    val senderSpec = MessLabels.paymentSenderSpec(method)
    val isSenderValid = MessLabels.isValidPaymentSender(method, senderInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Record Verified Payment", "পেমেন্ট রেকর্ড করুন", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (initialCustomer == null) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(customers, key = { it.id }) { c ->
                            val chipCode = c.displayCustomerCode()
                            FilterChip(
                                selected = selectedCustomer.id == c.id,
                                onClick = { selectedCustomer = c },
                                leadingIcon = {
                                    CustomerAvatar(name = c.fullName, imageUrl = c.profileImageUrl, size = 24.dp)
                                },
                                label = {
                                    Text(if (chipCode != null) "${c.fullName} $chipCode" else c.fullName)
                                },
                                colors = messFilterChipColors(),
                                border = messFilterChipBorder(enabled = true, selected = selectedCustomer.id == c.id)
                            )
                        }
                    }
                } else {
                    val initCode = initialCustomer.displayCustomerCode()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CustomerAvatar(
                            name = initialCustomer.fullName,
                            imageUrl = initialCustomer.profileImageUrl,
                            size = 36.dp
                        )
                        Text(
                            text = buildString {
                                append(tr("Customer", "সদস্য", isBangla))
                                append(": ")
                                append(initialCustomer.fullName)
                                if (initCode != null) {
                                    append(" ")
                                    append(initCode)
                                }
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { c -> c.isDigit() } },
                    label = { Text(tr("Amount (৳)", "টাকার পরিমাণ (৳)", isBangla)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("cash", "bkash", "nagad", "rocket", "bank_transfer")) { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = {
                                if (method != m) {
                                    method = m
                                    showSenderError = false
                                    if (m == "cash") senderInput = ""
                                }
                            },
                            label = { Text(MessLabels.paymentMethod(m, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = method == m),
                            modifier = Modifier.testTag("admin_payment_method_$m")
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("advance", "partial", "full")) { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(MessLabels.paymentType(t, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = type == t)
                        )
                    }
                }
                PaymentSenderInputField(
                    method = method,
                    value = senderInput,
                    onValueChange = {
                        senderInput = it
                        showSenderError = false
                    },
                    isBangla = isBangla,
                    showValidationError = showSenderError,
                    testTagPrefix = "admin_payment_sender"
                )
                IsoDatePickerField(
                    label = tr("Payment Date", "পেমেন্টের তারিখ", isBangla),
                    value = date,
                    onDateSelected = { date = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "admin_payment_date"
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(tr("Notes", "নোট", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val poisha = BillingCalculator.takaToPoisha(amountStr) ?: 0L
            Button(
                onClick = {
                    if (!isSenderValid) {
                        showSenderError = true
                    } else {
                        val cleanedSender = if (senderSpec.requiresSender) senderInput.trim() else null
                        onSubmit(selectedCustomer, poisha, method, type, cleanedSender, date, notes)
                    }
                },
                enabled = !isBusy && poisha >= 100L && BillingCalculator.isValidIsoDate(date) && isSenderValid,
                modifier = Modifier.testTag("record_payment_confirm_button")
            ) {
                Text(tr("Record Payment", "পেমেন্ট সংরক্ষণ", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল", isBangla)) }
        }
    )
}

@Composable
fun AdminRecordAbsenceDialog(
    customer: CustomerProfile,
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        startDate: String,
        endDate: String,
        daysCount: Long,
        absenceType: String,
        mealsSkippedCount: Long,
        reason: String?
    ) -> Unit
) {
    var startDate by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var daysStr by remember { mutableStateOf("1") }
    var absenceType by remember { mutableStateOf("full_day") }
    var mealsStr by remember { mutableStateOf("3") }
    var reason by remember { mutableStateOf("") }

    val days = (daysStr.toLongOrNull() ?: 0L)
    val calculatedEndDate = remember(startDate, days) {
        if (BillingCalculator.isValidIsoDate(startDate) && days in 1L..31L) {
            BillingCalculator.calculateInclusiveEndDate(startDate, days.toInt()) ?: startDate
        } else {
            ""
        }
    }
    val meals = (mealsStr.toLongOrNull() ?: 0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Record Approved Absence", "ছুটি ও সমন্বয় যোগ করুন", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CustomerAvatar(
                        name = customer.fullName,
                        imageUrl = customer.profileImageUrl,
                        size = 36.dp
                    )
                    Text(
                        text = "${tr("Customer", "সদস্য", isBangla)}: ${customer.fullName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IsoDatePickerField(
                    label = tr("Vacation Start Date", "ছুটি শুরুর তারিখ", isBangla),
                    value = startDate,
                    onDateSelected = { startDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "admin_absence_start"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = daysStr,
                        onValueChange = {
                            val filtered = it.filter { c -> c.isDigit() }.take(2)
                            daysStr = filtered
                            val d = filtered.toLongOrNull()
                            if (d != null && d in 1L..31L && absenceType == "full_day") {
                                mealsStr = (d * 3L).toString()
                            }
                        },
                        label = { Text(tr("Days (1-31)", "দিনের সংখ্যা", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_absence_days_input")
                    )
                    OutlinedTextField(
                        value = mealsStr,
                        onValueChange = { mealsStr = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text(tr("Meals Skipped", "বাদ মিল", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = calculatedEndDate.takeIf { it.isNotBlank() }?.let { BillingCalculator.formatDisplayDate(it) }
                        ?: tr("Enter valid start date & days", "সঠিক তারিখ ও দিন দিন", isBangla),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(tr("Vacation End Date (Auto-calculated inclusive)", "ছুটি শেষের তারিখ (স্বয়ংক্রিয়)", isBangla)) },
                    singleLine = true,
                    colors = messOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_absence_end_date_display")
                )
                Text(
                    text = tr(
                        "Max ${BillingCalculator.MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH} approved absence days/month qualify for fee deduction.",
                        "প্রতি মাসে সর্বোচ্চ ${BillingCalculator.MAX_ELIGIBLE_ABSENCE_DAYS_PER_MONTH} দিন অনুমোদিত ছুটির টাকা সমন্বয় হবে।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = absenceType == "full_day",
                        onClick = {
                            absenceType = "full_day"
                            if (days in 1L..31L) mealsStr = (days * 3L).toString()
                        },
                        label = { Text(tr("Full Day", "পূর্ণ দিন", isBangla)) },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = absenceType == "full_day")
                    )
                    FilterChip(
                        selected = absenceType == "meal_wise",
                        onClick = { absenceType = "meal_wise" },
                        label = { Text(tr("Meal Wise", "বেলা অনুযায়ী", isBangla)) },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = absenceType == "meal_wise")
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 300) reason = it },
                    label = { Text(tr("Reason / Note", "কারণ / নোট", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        startDate,
                        calculatedEndDate,
                        days,
                        absenceType,
                        meals,
                        reason.trim().takeIf { it.isNotEmpty() }
                    )
                },
                enabled = !isBusy &&
                    BillingCalculator.isValidIsoDate(startDate) &&
                    BillingCalculator.isValidIsoDate(calculatedEndDate) &&
                    days in 1L..31L &&
                    meals in 1L..93L
            ) {
                Text(tr("Record & Approve", "যোগ ও অনুমোদন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল", isBangla)) }
        }
    )
}

@Composable
fun AdminEditAbsenceDialog(
    customer: CustomerProfile,
    existing: com.example.data.model.AbsenceRequest,
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        startDate: String,
        endDate: String,
        daysCount: Long,
        absenceType: String,
        mealsSkippedCount: Long,
        reason: String?,
        status: String
    ) -> Unit
) {
    var startDate by remember(existing.id) { mutableStateOf(existing.startDate) }
    var daysStr by remember(existing.id) { mutableStateOf(existing.daysCount.toString()) }
    var absenceType by remember(existing.id) { mutableStateOf(existing.absenceType) }
    var mealsStr by remember(existing.id) { mutableStateOf(existing.mealsSkippedCount.toString()) }
    var reason by remember(existing.id) { mutableStateOf(existing.reason.orEmpty()) }
    var status by remember(existing.id) { mutableStateOf(existing.status.lowercase()) }

    val days = (daysStr.toLongOrNull() ?: 0L)
    val calculatedEndDate = remember(startDate, days) {
        if (BillingCalculator.isValidIsoDate(startDate) && days in 1L..31L) {
            BillingCalculator.calculateInclusiveEndDate(startDate, days.toInt()) ?: startDate
        } else {
            ""
        }
    }
    val meals = (mealsStr.toLongOrNull() ?: 0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("admin_edit_absence_dialog"),
        title = { Text(tr("Edit Absence Request", "ছুটির আবেদন সম্পাদনা", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CustomerAvatar(
                        name = customer.fullName,
                        imageUrl = customer.profileImageUrl,
                        size = 36.dp
                    )
                    Text(
                        text = "${tr("Customer", "সদস্য", isBangla)}: ${customer.fullName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = tr("Status", "অবস্থা", isBangla),
                    style = MaterialTheme.typography.labelLarge
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("pending", "approved", "rejected")) { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = {
                                Text(
                                    when (st) {
                                        "approved" -> tr("Approved", "অনুমোদিত", isBangla)
                                        "rejected" -> tr("Rejected", "বাতিল", isBangla)
                                        else -> tr("Pending", "অপেক্ষমাণ", isBangla)
                                    }
                                )
                            },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = status == st),
                            modifier = Modifier.testTag("admin_edit_absence_status_$st")
                        )
                    }
                }
                IsoDatePickerField(
                    label = tr("Vacation Start Date", "ছুটি শুরুর তারিখ", isBangla),
                    value = startDate,
                    onDateSelected = { startDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "admin_edit_absence_start"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = daysStr,
                        onValueChange = {
                            val filtered = it.filter { c -> c.isDigit() }.take(2)
                            daysStr = filtered
                            val d = filtered.toLongOrNull()
                            if (d != null && d in 1L..31L && absenceType == "full_day") {
                                mealsStr = (d * 3L).toString()
                            }
                        },
                        label = { Text(tr("Days (1-31)", "দিনের সংখ্যা", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_edit_absence_days_input")
                    )
                    OutlinedTextField(
                        value = mealsStr,
                        onValueChange = { mealsStr = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text(tr("Meals Skipped", "বাদ মিল", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_edit_absence_meals_input")
                    )
                }
                OutlinedTextField(
                    value = calculatedEndDate.takeIf { it.isNotBlank() }?.let { BillingCalculator.formatDisplayDate(it) }
                        ?: tr("Enter valid start date & days", "সঠিক তারিখ ও দিন দিন", isBangla),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(tr("Vacation End Date (Auto-calculated inclusive)", "ছুটি শেষের তারিখ (স্বয়ংক্রিয়)", isBangla)) },
                    singleLine = true,
                    colors = messOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = absenceType == "full_day",
                        onClick = {
                            absenceType = "full_day"
                            if (days in 1L..31L) mealsStr = (days * 3L).toString()
                        },
                        label = { Text(tr("Full Day", "পূর্ণ দিন", isBangla)) },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = absenceType == "full_day")
                    )
                    FilterChip(
                        selected = absenceType == "meal_wise",
                        onClick = { absenceType = "meal_wise" },
                        label = { Text(tr("Meal Wise", "বেলা অনুযায়ী", isBangla)) },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = absenceType == "meal_wise")
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 300) reason = it },
                    label = { Text(tr("Reason / Note", "কারণ / নোট", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_edit_absence_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        startDate,
                        calculatedEndDate,
                        days,
                        absenceType,
                        meals,
                        reason.trim().takeIf { it.isNotEmpty() },
                        status
                    )
                },
                enabled = !isBusy &&
                    BillingCalculator.isValidIsoDate(startDate) &&
                    BillingCalculator.isValidIsoDate(calculatedEndDate) &&
                    days in 1L..31L &&
                    meals in 1L..93L,
                modifier = Modifier.testTag("admin_edit_absence_save_button")
            ) {
                Text(tr("Save Changes", "পরিবর্তন সংরক্ষণ", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল", isBangla)) }
        }
    )
}
