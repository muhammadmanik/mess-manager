package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AbsenceRequest
import com.example.data.model.BillingCycle
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.ExtraFoodEntry
import com.example.data.model.MessSettings
import com.example.data.model.PaymentRecord
import com.example.data.model.SecurityDeposit
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.messDangerButtonColors
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.components.messSwitchColors
import com.example.ui.theme.DangerLight
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticSuccess
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.tr
import java.util.UUID

@Composable
fun EditSecurityDepositDialog(
    customer: CustomerProfile,
    deposit: SecurityDeposit?,
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        newOriginalAmountPoisha: Long,
        depositDate: String,
        paymentMethod: String,
        transactionRef: String?,
        notes: String?
    ) -> Unit
) {
    val currentOrig = deposit?.originalAmountPoisha ?: customer.effectiveSecurityDepositPoisha()
    val currentRefunded = deposit?.refundedAmountPoisha ?: customer.securityDepositRefundedPoisha

    var amountStr by remember {
        mutableStateOf(if (currentOrig > 0L) (currentOrig / 100L).toString() else "0")
    }
    var depositDate by remember {
        mutableStateOf(
            deposit?.depositDate?.takeIf { BillingCalculator.isValidIsoDate(it) }
                ?: customer.securityDepositDate.takeIf { BillingCalculator.isValidIsoDate(it) }
                ?: customer.mealStartingDate.takeIf { BillingCalculator.isValidIsoDate(it) }
                ?: BillingCalculator.todayDate()
        )
    }
    var paymentMethod by remember { mutableStateOf(deposit?.paymentMethod ?: "cash") }
    var txRef by remember { mutableStateOf(deposit?.transactionRef ?: "") }
    var notes by remember { mutableStateOf(deposit?.notes ?: "") }

    val newOrigPoisha = BillingCalculator.takaToPoisha(amountStr) ?: -1L
    val valid = !isBusy &&
        newOrigPoisha >= currentRefunded &&
        BillingCalculator.isValidIsoDate(depositDate)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Edit Security Deposit / জামানত", "নিরাপত্তা জামানত সম্পাদনা", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${customer.fullName} • ${tr("Refunded so far", "ইতিমধ্যে ফেরত", isBangla)}: ${BillingCalculator.formatBdt(currentRefunded)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { c -> c.isDigit() } },
                    label = { Text(tr("Original Security Deposit (৳)", "মোট নিরাপত্তা জামানত (৳)", isBangla)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_deposit_amount_input")
                )
                if (newOrigPoisha in 0L until currentRefunded) {
                    Text(
                        text = tr(
                            "Deposit cannot be lower than already refunded amount (${BillingCalculator.formatBdt(currentRefunded)}).",
                            "ইতিমধ্যে ফেরত দেওয়া টাকার (${BillingCalculator.formatBdt(currentRefunded)}) চেয়ে কম হতে পারবে না।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticDanger
                    )
                }
                IsoDatePickerField(
                    label = tr("Deposit Date", "জমার তারিখ", isBangla),
                    value = depositDate,
                    onDateSelected = { depositDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "edit_deposit_date"
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("cash", "bkash", "nagad", "bank_transfer")) { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(MessLabels.paymentMethod(m, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = paymentMethod == m)
                        )
                    }
                }
                OutlinedTextField(
                    value = txRef,
                    onValueChange = { txRef = it },
                    label = { Text(tr("Tx Reference (Optional)", "ট্রানজেকশন রেফারেন্স", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 300) notes = it },
                    label = { Text(tr("Notes", "নোট", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        newOrigPoisha,
                        depositDate,
                        paymentMethod,
                        txRef.trim().takeIf { it.isNotEmpty() },
                        notes.trim().takeIf { it.isNotEmpty() }
                    )
                },
                enabled = valid,
                modifier = Modifier.testTag("edit_deposit_save_button")
            ) {
                Text(tr("Save Deposit", "সংরক্ষণ করুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল", isBangla)) }
        }
    )
}

@Composable
fun SecurityDepositRefundDialog(
    customer: CustomerProfile,
    deposit: SecurityDeposit?,
    isBangla: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        refundAmountPoisha: Long,
        refundMethod: String,
        refundDate: String,
        transactionRef: String?,
        notes: String?,
        idempotencyKey: String
    ) -> Unit
) {
    val orig = deposit?.originalAmountPoisha ?: customer.effectiveSecurityDepositPoisha()
    val refunded = deposit?.refundedAmountPoisha ?: customer.securityDepositRefundedPoisha
    val remaining = (orig - refunded).coerceAtLeast(0L)

    var refundAmountStr by remember { mutableStateOf((remaining / 100L).toString()) }
    var refundMethod by remember { mutableStateOf("cash") }
    var refundDate by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var txRef by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val idempotencyKey = remember { UUID.randomUUID().toString() }

    val refundPoisha = BillingCalculator.takaToPoisha(refundAmountStr) ?: 0L
    val overLimit = refundPoisha > remaining
    val valid = !isBusy &&
        remaining > 0L &&
        refundPoisha in 1L..remaining &&
        BillingCalculator.isValidIsoDate(refundDate)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Refund Security Deposit / জামানত ফেরত", "জামানত ফেরত দিন", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = EmeraldLight,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(customer.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${tr("Original Deposit", "মূল জামানত", isBangla)}: ${BillingCalculator.formatBdt(orig)} • " +
                                "${tr("Refunded", "ফেরত", isBangla)}: ${BillingCalculator.formatBdt(refunded)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "${tr("Remaining Held", "বর্তমান জমা", isBangla)}: ${BillingCalculator.formatBdt(remaining)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                OutlinedTextField(
                    value = refundAmountStr,
                    onValueChange = { refundAmountStr = it.filter { c -> c.isDigit() } },
                    label = { Text(tr("Refund Amount (৳)", "ফেরতের পরিমাণ (৳)", isBangla)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = overLimit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("refund_deposit_amount_input")
                )
                if (overLimit) {
                    Text(
                        text = tr(
                            "Refund cannot exceed remaining held deposit (${BillingCalculator.formatBdt(remaining)}).",
                            "বাকি জামানতের (${BillingCalculator.formatBdt(remaining)}) বেশি ফেরত দেওয়া যাবে না।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticDanger
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("cash", "bkash", "nagad", "bank_transfer")) { m ->
                        FilterChip(
                            selected = refundMethod == m,
                            onClick = { refundMethod = m },
                            label = { Text(MessLabels.paymentMethod(m, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = refundMethod == m)
                        )
                    }
                }
                IsoDatePickerField(
                    label = tr("Refund Date", "ফেরতের তারিখ", isBangla),
                    value = refundDate,
                    onDateSelected = { refundDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "refund_deposit_date"
                )
                OutlinedTextField(
                    value = txRef,
                    onValueChange = { txRef = it },
                    label = { Text(tr("Tx Reference (Optional)", "ট্রানজেকশন রেফারেন্স", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (it.length <= 300) notes = it },
                    label = { Text(tr("Notes", "নোট", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        refundPoisha,
                        refundMethod,
                        refundDate,
                        txRef.trim().takeIf { it.isNotEmpty() },
                        notes.trim().takeIf { it.isNotEmpty() },
                        idempotencyKey
                    )
                },
                enabled = valid,
                modifier = Modifier.testTag("refund_deposit_submit_button")
            ) {
                Text(tr("Confirm Refund", "ফেরত নিশ্চিত করুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল", isBangla)) }
        }
    )
}

@Composable
fun CloseMembershipDialog(
    customer: CustomerProfile,
    extraFoodEntries: List<ExtraFoodEntry>,
    absenceRequests: List<AbsenceRequest>,
    payments: List<PaymentRecord>,
    securityDeposit: SecurityDeposit?,
    settings: MessSettings,
    mealsPerDay: Int,
    isBangla: Boolean,
    isBusy: Boolean,
    dailyBills: List<DailyBill> = emptyList(),
    onDismiss: () -> Unit,
    onConfirmClose: (
        leavingDate: String,
        otherChargesPoisha: Long,
        creditsAppliedPoisha: Long,
        refundDepositNow: Boolean,
        depositRefundAmountPoisha: Long,
        depositRefundMethod: String,
        depositRefundRef: String?,
        depositRefundNotes: String?,
        idempotencyToken: String
    ) -> Unit
) {
    var leavingDate by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var otherChargesStr by remember { mutableStateOf("0") }
    var creditsStr by remember { mutableStateOf("0") }

    val remainingDeposit = securityDeposit?.remainingAmountPoisha ?: customer.effectiveRemainingDepositPoisha()
    var refundDepositNow by remember { mutableStateOf(false) }
    var refundAmountStr by remember { mutableStateOf((remainingDeposit / 100L).toString()) }
    var refundMethod by remember { mutableStateOf("cash") }
    var refundRef by remember { mutableStateOf("") }
    var refundNotes by remember { mutableStateOf("") }
    val idempotencyToken = remember { UUID.randomUUID().toString() }

    val otherChargesPoisha = BillingCalculator.takaToPoisha(otherChargesStr) ?: 0L
    val creditsPoisha = BillingCalculator.takaToPoisha(creditsStr) ?: 0L
    val depositRefundPoisha = if (refundDepositNow) (BillingCalculator.takaToPoisha(refundAmountStr) ?: 0L) else 0L

    val preview = remember(
        customer,
        leavingDate,
        extraFoodEntries,
        absenceRequests,
        payments,
        securityDeposit,
        otherChargesPoisha,
        creditsPoisha,
        settings,
        mealsPerDay,
        dailyBills
    ) {
        BillingCalculator.computeClosurePreview(
            customer = customer,
            leavingDate = leavingDate,
            extraFoodEntries = extraFoodEntries,
            absenceRequests = absenceRequests,
            payments = payments,
            securityDeposit = securityDeposit,
            storedBill = BillingCycle(
                otherChargesPoisha = otherChargesPoisha,
                creditsAppliedPoisha = creditsPoisha
            ),
            mealsPerDay = mealsPerDay,
            absenceMode = settings.absenceMode,
            dailyBills = dailyBills
        )
    }

    val startFloor = BillingCalculator.effectiveStartDate(customer)
    val leavingDateValid = BillingCalculator.isValidIsoDate(leavingDate) && leavingDate >= startFloor
    val depositValid = !refundDepositNow || (depositRefundPoisha in 1L..remainingDeposit)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Close Membership & Final Bill", "সদস্যপদ সমাপ্তি ও চূড়ান্ত বিল", isBangla)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = DangerLight.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = tr(
                            "Closing locks the final partial-month bill and switches ${customer.fullName} to Read-Only access.",
                            "সদস্যপদ বন্ধ করলে চূড়ান্ত বিল লক হবে এবং ${customer.fullName} শুধুমাত্র তথ্য দেখতে পারবেন।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                IsoDatePickerField(
                    label = tr("Leaving / Closure Date", "বিদায় / সমাপ্তির তারিখ", isBangla),
                    value = leavingDate,
                    onDateSelected = { leavingDate = it },
                    enabled = !isBusy,
                    isBangla = isBangla,
                    testTagPrefix = "close_membership_leaving_date"
                )
                if (!leavingDateValid) {
                    val formattedFloor = BillingCalculator.formatDisplayDate(startFloor)
                    Text(
                        text = tr(
                            "Leaving date must be on or after meal start date ($formattedFloor).",
                            "সমাপ্তির তারিখ অবশ্যই মিল শুরুর তারিখের ($formattedFloor) সমান বা পরে হতে হবে।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticDanger
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = otherChargesStr,
                        onValueChange = { otherChargesStr = it.filter { c -> c.isDigit() } },
                        label = { Text(tr("Other Charges (৳)", "অন্যান্য চার্জ (৳)", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = creditsStr,
                        onValueChange = { creditsStr = it.filter { c -> c.isDigit() } },
                        label = { Text(tr("Credits Applied (৳)", "ক্রেডিট সমন্বয় (৳)", isBangla)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Live Proration Preview Card
                Surface(
                    color = EmeraldLight.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${tr("Final Statement", "চূড়ান্ত বিল বিবরণী", isBangla)} (${BillingCalculator.formatMonthLabel(preview.billingMonth, isBangla)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (preview.billingType != BillingType.DAILY_ITEMIZED) {
                            PreviewLine(
                                tr("Service Window", "সেবার সময়কাল", isBangla),
                                "${BillingCalculator.formatDisplayDate(preview.serviceStartDate)} → ${BillingCalculator.formatDisplayDate(preview.leavingDate)} (${preview.serviceDays}/${preview.daysInMonth}d)"
                            )
                            PreviewLine(
                                tr("Prorated Package Fee", "আনুপাতিক প্যাকেজ বিল", isBangla),
                                BillingCalculator.formatBdt(preview.proratedPackagePoisha)
                            )
                            PreviewLine(
                                "${tr("Absence", "ছুটি", isBangla)} (${preview.eligibleAbsenceDays}/${preview.totalApprovedAbsenceDays}d)",
                                "-${BillingCalculator.formatBdt(preview.absenceDeductionPoisha)}",
                                SemanticSuccess
                            )
                            PreviewLine(
                                tr("Approved Extra Food", "অনুমোদিত অতিরিক্ত খাবার", isBangla),
                                "+${BillingCalculator.formatBdt(preview.approvedExtraFoodPoisha)}"
                            )
                        } else {
                            PreviewLine(
                                tr("Billing System", "বিলিং পদ্ধতি", isBangla),
                                MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla)
                            )
                            PreviewLine(
                                tr("Daily Food Bills", "দৈনিক খাবার বিল", isBangla),
                                "+${BillingCalculator.formatBdt(preview.dailyBillsPoisha)}"
                            )
                            if (preview.approvedExtraFoodPoisha > 0L) {
                                PreviewLine(
                                    tr("Extra Food", "অতিরিক্ত খাবার", isBangla),
                                    "+${BillingCalculator.formatBdt(preview.approvedExtraFoodPoisha)}"
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        PreviewLine(
                            tr("Final Bill", "চূড়ান্ত বিল", isBangla),
                            BillingCalculator.formatBdt(preview.finalBillPoisha),
                            bold = true
                        )
                        PreviewLine(
                            tr("Verified Paid", "যাচাইকৃত জমা", isBangla),
                            BillingCalculator.formatBdt(preview.verifiedPaidPoisha),
                            SemanticSuccess
                        )
                        PreviewLine(
                            tr("Remaining Due", "বকেয়া", isBangla),
                            BillingCalculator.formatBdt(preview.remainingDuePoisha),
                            if (preview.remainingDuePoisha > 0L) SemanticDanger else SemanticSuccess,
                            bold = true
                        )
                        if (preview.advanceCreditPoisha > 0L) {
                            PreviewLine(
                                tr("Advance / Credit", "অগ্রিম / ক্রেডিট", isBangla),
                                BillingCalculator.formatBdt(preview.advanceCreditPoisha),
                                SemanticSuccess
                            )
                        }
                    }
                }

                // Separate Security Deposit Refund option
                if (remainingDeposit > 0L) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tr("Refund Security Deposit Now", "জামানত ফেরত দিন", isBangla),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${tr("Held separately", "আলাদা জামানত", isBangla)}: ${BillingCalculator.formatBdt(remainingDeposit)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = refundDepositNow,
                                    onCheckedChange = { refundDepositNow = it },
                                    colors = messSwitchColors()
                                )
                            }
                            if (refundDepositNow) {
                                OutlinedTextField(
                                    value = refundAmountStr,
                                    onValueChange = { refundAmountStr = it.filter { c -> c.isDigit() } },
                                    label = { Text(tr("Deposit Refund (৳)", "জামানত ফেরত (৳)", isBangla)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    isError = !depositValid,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(listOf("cash", "bkash", "nagad", "bank_transfer")) { m ->
                                        FilterChip(
                                            selected = refundMethod == m,
                                            onClick = { refundMethod = m },
                                            label = { Text(MessLabels.paymentMethod(m, isBangla)) },
                                            colors = messFilterChipColors(),
                                            border = messFilterChipBorder(enabled = true, selected = refundMethod == m)
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = refundRef,
                                    onValueChange = { refundRef = it },
                                    label = { Text(tr("Refund Tx Reference", "ফেরত রেফারেন্স", isBangla)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = refundNotes,
                                    onValueChange = { refundNotes = it },
                                    label = { Text(tr("Refund Note", "ফেরত নোট", isBangla)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmClose(
                        leavingDate,
                        otherChargesPoisha,
                        creditsPoisha,
                        refundDepositNow,
                        depositRefundPoisha,
                        refundMethod,
                        refundRef.trim().takeIf { it.isNotEmpty() },
                        refundNotes.trim().takeIf { it.isNotEmpty() },
                        idempotencyToken
                    )
                },
                enabled = !isBusy && leavingDateValid && depositValid,
                colors = messDangerButtonColors(),
                modifier = Modifier.testTag("close_membership_confirm_button")
            ) {
                Text(tr("Close & Lock Bill", "সদস্যপদ সমাপ্ত করুন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল", isBangla)) }
        }
    )
}

@Composable
private fun PreviewLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}
