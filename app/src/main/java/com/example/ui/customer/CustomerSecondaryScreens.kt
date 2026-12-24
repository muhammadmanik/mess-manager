package com.example.ui.customer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Delete
import com.example.ui.admin.BillEntryDateHeaderRow
import com.example.ui.admin.buildDescendingDatesForPeriod
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AbsenceRequest
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.DailyBill
import com.example.data.model.PaymentAccountsConfig
import com.example.ui.components.PaymentSenderInputField
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.DailyBillingBreakdownCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.MessCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.messDangerOutlinedBorder
import com.example.ui.components.messDangerOutlinedButtonColors
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.components.messOutlinedTextFieldColors
import com.example.ui.theme.SurfaceSecondary
import com.example.ui.theme.EmeraldBg
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.WarningLight
import com.example.ui.viewmodel.CustomerDashboardData
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.PhoneUtils
import com.example.util.tr

@Composable
fun CustomerBillsScreen(
    data: CustomerDashboardData,
    customer: CustomerProfile,
    isBangla: Boolean,
    readOnly: Boolean = false,
    onSelectMonth: (String) -> Unit,
    onSelectAllTime: () -> Unit = {},
    onSubmitPaymentClick: () -> Unit,
    onAddDepositClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val isAllTime = data.isAllTimeSelected
    val activeMonth = data.activeSelectedMonth
    val allTime = if (isAllTime) data.allTimeOverview else null
    val bill = data.activeBillSummary
    val summary = data.activeMonthSummary
    val startFloor = data.customerMinimumStartMonth
    val endCap = data.availableMonths.firstOrNull() ?: data.currentReferenceMonth
    val isDailyCustomer = customer.isDailyItemized()
    val billTypeForSelectedMonth = summary?.billingType
        ?: BillingType.fromRaw(bill?.billingType)
        ?: customer.effectiveBillingType()
    val isDailySelectedMonth = billTypeForSelectedMonth == BillingType.DAILY_ITEMIZED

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("customer_bills_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = if (isAllTime) {
                    tr("All Time Statement", "সর্বমোট বিলের বিবরণ", isBangla)
                } else {
                    tr("My Monthly Bill", "আমার মাসিক বিল", isBangla)
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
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

        if (allTime != null) {
            item {
                MessCard(modifier = Modifier.testTag("customer_bills_all_time_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomerAvatar(
                            name = customer.fullName,
                            imageUrl = customer.profileImageUrl,
                            size = 42.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = customer.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isDailyCustomer && allTime.totalPackageAccruedPoisha == 0L) {
                                    "${MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla)} • ${BillingCalculator.formatMonthLabel(allTime.startMonth, isBangla)} – ${BillingCalculator.formatMonthLabel(allTime.endMonth, isBangla)}"
                                } else {
                                    "${customer.packageName.ifBlank { MessLabels.billingType(customer.effectiveBillingType(), isBangla) }} • ${BillingCalculator.formatMonthLabel(allTime.startMonth, isBangla)} – ${BillingCalculator.formatMonthLabel(allTime.endMonth, isBangla)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(status = allTime.status, isBangla = isBangla)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(modifier = Modifier.height(12.dp))
                    if (allTime.totalPackageAccruedPoisha > 0L || !isDailyCustomer) {
                        BillLineRow(
                            label = tr(
                                "Accrued Package (${allTime.eligibleBillingDays} days across ${allTime.monthsCount} month(s))",
                                "অর্জিত প্যাকেজ (${allTime.eligibleBillingDays} দিন • ${allTime.monthsCount} মাস)",
                                isBangla
                            ),
                            amount = BillingCalculator.formatBdt(allTime.totalPackageAccruedPoisha)
                        )
                    }
                    if (allTime.totalApprovedAbsenceDays > 0) {
                        Text(
                            text = tr(
                                "Approved absences excluded: ${allTime.totalApprovedAbsenceDays} day(s)",
                                "অনুমোদিত অনুপস্থিতি বাদ: ${allTime.totalApprovedAbsenceDays} দিন",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = SemanticSuccess,
                            modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                        )
                    }
                    if (allTime.totalDailyBillsPoisha > 0L || isDailyCustomer) {
                        BillLineRow(
                            label = tr(
                                "Total Daily Bills (${allTime.totalDailyBillEntries} entries)",
                                "মোট দৈনিক বিল (${allTime.totalDailyBillEntries}টি)",
                                isBangla
                            ),
                            amount = if (allTime.totalPackageAccruedPoisha > 0L) "+${BillingCalculator.formatBdt(allTime.totalDailyBillsPoisha)}" else BillingCalculator.formatBdt(allTime.totalDailyBillsPoisha)
                        )
                    }
                    if (allTime.totalExtraFoodPoisha > 0L || !isDailyCustomer) {
                        BillLineRow(
                            label = tr("Total Extra Food", "মোট অতিরিক্ত খাবার", isBangla),
                            amount = "+${BillingCalculator.formatBdt(allTime.totalExtraFoodPoisha)}"
                        )
                    }
                    if (allTime.totalOtherChargesPoisha > 0) {
                        BillLineRow(
                            label = tr("Other Charges", "অন্যান্য চার্জ", isBangla),
                            amount = "+${BillingCalculator.formatBdt(allTime.totalOtherChargesPoisha)}"
                        )
                    }
                    if (allTime.totalCreditsAppliedPoisha > 0) {
                        BillLineRow(
                            label = tr("Credits Applied", "পূর্ববর্তী ক্রেডিট", isBangla),
                            amount = "-${BillingCalculator.formatBdt(allTime.totalCreditsAppliedPoisha)}",
                            valueColor = SemanticSuccess
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                    BillLineRow(
                        label = tr("All Time Cumulative Bill", "সর্বমোট বিল", isBangla),
                        amount = BillingCalculator.formatBdt(allTime.totalBillPoisha),
                        bold = true
                    )
                    BillLineRow(
                        label = tr("All Time Verified Payments", "মোট যাচাইকৃত পেমেন্ট", isBangla),
                        amount = "-${BillingCalculator.formatBdt(allTime.totalPaidPoisha)}",
                        valueColor = SemanticSuccess
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                    BillLineRow(
                        label = if (allTime.advanceCreditPoisha > 0) {
                            tr("Advance Credit", "অগ্রিম ব্যালেন্স", isBangla)
                        } else {
                            tr("Remaining Due", "বাকি বকেয়া", isBangla)
                        },
                        amount = if (allTime.advanceCreditPoisha > 0) {
                            BillingCalculator.formatBdt(allTime.advanceCreditPoisha)
                        } else {
                            BillingCalculator.formatBdt(allTime.remainingDuePoisha)
                        },
                        valueColor = if (allTime.remainingDuePoisha > 0) SemanticDanger else SemanticSuccess,
                        bold = true
                    )
                    if (!readOnly) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onSubmitPaymentClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("submit_payment_button")
                        ) {
                            Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("Submit Payment", "পেমেন্ট পাঠান", isBangla))
                        }
                    }
                }
            }
        } else if (bill != null) {
            item {
                MessCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CustomerAvatar(
                            name = customer.fullName,
                            imageUrl = customer.profileImageUrl,
                            size = 42.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = customer.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isDailySelectedMonth) {
                                    "${MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla)} • ${BillingCalculator.formatMonthLabel(bill.billingMonth, isBangla)}"
                                } else {
                                    "${bill.packageName} • ${BillingCalculator.formatMonthLabel(bill.billingMonth, isBangla)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (bill.locked) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Locked",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            StatusBadge(status = bill.status, isBangla = isBangla)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(modifier = Modifier.height(12.dp))

                    if (summary != null && summary.openingFoodBalancePoisha != 0L) {
                        BillLineRow(
                            label = tr("Opening Balance (Carried Forward)", "পূর্ববর্তী ব্যালেন্স", isBangla),
                            amount = if (summary.openingFoodBalancePoisha > 0) "+${BillingCalculator.formatBdt(summary.openingFoodBalancePoisha)}" else "-${BillingCalculator.formatBdt(-summary.openingFoodBalancePoisha)}",
                            valueColor = if (summary.openingFoodBalancePoisha > 0) SemanticDanger else SemanticSuccess
                        )
                    }

                    if (!isDailySelectedMonth) {
                        BillLineRow(
                            label = tr("Monthly Package Base", "মাসিক প্যাকেজ মূল", isBangla),
                            amount = BillingCalculator.formatBdt(bill.packagePricePoisha)
                        )
                        if (summary != null) {
                            val effectiveDivisor = summary.daysInMonth ?: BillingCalculator.MONTHLY_PACKAGE_DIVISOR
                            BillLineRow(
                                label = if (bill.closureBill && bill.serviceDays != null && bill.daysInMonth != null) {
                                    tr(
                                        "Prorated Package (${bill.serviceDays}/${bill.daysInMonth} days)",
                                        "প্রোরেটেড প্যাকেজ (${bill.serviceDays}/${bill.daysInMonth} দিন)",
                                        isBangla
                                    )
                                } else {
                                    tr(
                                        "Accrued Package (${summary.eligibleBillingDays}/$effectiveDivisor days)",
                                        "অর্জিত প্যাকেজ (${summary.eligibleBillingDays}/$effectiveDivisor দিন)",
                                        isBangla
                                    )
                                },
                                amount = BillingCalculator.formatBdt(summary.adjustedPackageBillPoisha)
                            )
                        }
                        if (bill.absenceDeductionPoisha > 0L || (summary != null && summary.totalApprovedAbsenceDays > 0)) {
                            Column(modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)) {
                                Text(
                                    text = tr(
                                        "Approved absences excluded: ${summary?.totalApprovedAbsenceDays ?: 0} day(s) (-${BillingCalculator.formatBdt(bill.absenceDeductionPoisha)})",
                                        "অনুমোদিত অনুপস্থিতি বাদ: ${summary?.totalApprovedAbsenceDays ?: 0} দিন (-${BillingCalculator.formatBdt(bill.absenceDeductionPoisha)})",
                                        isBangla
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SemanticSuccess
                                )
                                if (summary != null && summary.nonDeductibleAbsenceDays > 0) {
                                    Text(
                                        text = "${tr("Non-deductible Absence Days", "অ-সমন্বয়যোগ্য দিন", isBangla)}: ${summary.nonDeductibleAbsenceDays}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SemanticWarning
                                    )
                                }
                            }
                        }
                        BillLineRow(
                            label = tr("Extra Food", "অতিরিক্ত খাবার", isBangla),
                            amount = "+${BillingCalculator.formatBdt(bill.extraFoodTotalPoisha)}"
                        )
                        if (bill.dailyBillsTotalPoisha > 0L) {
                            BillLineRow(
                                label = tr("Daily Food Bills", "দৈনিক খাবারের বিল", isBangla),
                                amount = "+${BillingCalculator.formatBdt(bill.dailyBillsTotalPoisha)}"
                            )
                        }
                    } else {
                        if ((summary?.adjustedPackageBillPoisha ?: 0L) > 0L) {
                            BillLineRow(
                                label = tr("Pre-Switch Package Charge", "পরিবর্তন-পূর্ব প্যাকেজ চার্জ", isBangla),
                                amount = BillingCalculator.formatBdt(summary!!.adjustedPackageBillPoisha)
                            )
                        }
                        BillLineRow(
                            label = tr(
                                "Daily Food Bills (${summary?.dailyBillCount ?: scopedDailyBills.size} entries)",
                                "দৈনিক খাবারের বিল (${summary?.dailyBillCount ?: scopedDailyBills.size}টি)",
                                isBangla
                            ),
                            amount = BillingCalculator.formatBdt(bill.dailyBillsTotalPoisha)
                        )
                        if (bill.extraFoodTotalPoisha > 0L) {
                            BillLineRow(
                                label = tr("Pre-Switch Extra Food", "পূর্ববর্তী অতিরিক্ত খাবার", isBangla),
                                amount = "+${BillingCalculator.formatBdt(bill.extraFoodTotalPoisha)}"
                            )
                        }
                    }
                    if (bill.otherChargesPoisha > 0) {
                        BillLineRow(
                            label = tr("Other Charges", "অন্যান্য চার্জ", isBangla),
                            amount = "+${BillingCalculator.formatBdt(bill.otherChargesPoisha)}"
                        )
                    }
                    if (bill.creditsAppliedPoisha > 0) {
                        BillLineRow(
                            label = tr("Credits Applied", "পূর্ববর্তী ক্রেডিট", isBangla),
                            amount = "-${BillingCalculator.formatBdt(bill.creditsAppliedPoisha)}",
                            valueColor = SemanticSuccess
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                    BillLineRow(
                        label = tr("Final Monthly Bill", "চূড়ান্ত মাসিক বিল", isBangla),
                        amount = BillingCalculator.formatBdt(bill.finalBillPoisha),
                        bold = true
                    )
                    BillLineRow(
                        label = tr("Verified Payments", "যাচাইকৃত পেমেন্ট", isBangla),
                        amount = "-${BillingCalculator.formatBdt(bill.totalPaidPoisha)}",
                        valueColor = SemanticSuccess
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                    BillLineRow(
                        label = if (bill.advanceCreditPoisha > 0) {
                            tr("Advance Credit", "অগ্রিম ব্যালেন্স", isBangla)
                        } else {
                            tr("Remaining Due", "বাকি বকেয়া", isBangla)
                        },
                        amount = if (bill.advanceCreditPoisha > 0) {
                            BillingCalculator.formatBdt(bill.advanceCreditPoisha)
                        } else {
                            BillingCalculator.formatBdt(bill.remainingDuePoisha)
                        },
                        valueColor = if (bill.remainingDuePoisha > 0) SemanticDanger else SemanticSuccess,
                        bold = true
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!readOnly) {
                            Button(
                                onClick = onSubmitPaymentClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .testTag("submit_payment_button")
                            ) {
                                Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Submit Payment", "পেমেন্ট পাঠান", isBangla))
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val summaryText = buildString {
                                    appendLine("MESS MANAGER STATEMENT (${BillingCalculator.formatMonthLabel(bill.billingMonth, isBangla)})")
                                    appendLine("Member: ${customer.fullName} (${customer.phone})")
                                    if (isDailySelectedMonth) {
                                        appendLine("Billing System: Daily Bill System")
                                        if ((summary?.adjustedPackageBillPoisha ?: 0L) > 0L) {
                                            appendLine("Pre-Switch Package Charge: ${BillingCalculator.formatBdt(summary!!.adjustedPackageBillPoisha)}")
                                        }
                                        appendLine("Daily Food Bills: ${BillingCalculator.formatBdt(bill.dailyBillsTotalPoisha)}")
                                    } else {
                                        appendLine("Package: ${bill.packageName}")
                                        if (summary != null) {
                                            appendLine("Eligible Billing Days: ${summary.eligibleBillingDays}/${summary.daysInMonth ?: BillingCalculator.MONTHLY_PACKAGE_DIVISOR}")
                                            appendLine("Accrued Package Fee: ${BillingCalculator.formatBdt(summary.adjustedPackageBillPoisha)}")
                                        } else {
                                            appendLine("Package Fee: ${BillingCalculator.formatBdt(bill.packagePricePoisha)}")
                                        }
                                        appendLine("Approved Absences Excluded: ${summary?.totalApprovedAbsenceDays ?: 0} day(s)")
                                        appendLine("Extra Food: +${BillingCalculator.formatBdt(bill.extraFoodTotalPoisha)}")
                                    }
                                    appendLine("Final Bill: ${BillingCalculator.formatBdt(bill.finalBillPoisha)}")
                                    appendLine("Verified Paid: -${BillingCalculator.formatBdt(bill.totalPaidPoisha)}")
                                    appendLine("Remaining Due: ${BillingCalculator.formatBdt(bill.remainingDuePoisha)}")
                                    appendLine("Security Deposit / জামানত Held: ${BillingCalculator.formatBdt(customer.effectiveRemainingDepositPoisha())}")
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Mess Bill Statement - ${BillingCalculator.formatMonthLabel(bill.billingMonth, isBangla)}")
                                    putExtra(Intent.EXTRA_TEXT, summaryText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Statement"))
                            },
                            modifier = if (readOnly) Modifier.fillMaxWidth().height(46.dp) else Modifier.height(46.dp)
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share Statement", modifier = Modifier.size(18.dp))
                            if (readOnly) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Share Statement", "স্টেটমেন্ট শেয়ার করুন", isBangla))
                            }
                        }
                    }
                }
            }

            if (!isDailySelectedMonth) {
                summary?.dailyBreakdown?.let { breakdown ->
                    item {
                        DailyBillingBreakdownCard(
                            breakdown = breakdown,
                            isBangla = isBangla
                        )
                    }
                }
            }
        }

        item {
            val depositPayments = remember(data.payments) {
                data.payments.filter { it.paymentType.equals("security_deposit", ignoreCase = true) }
            }
            SecurityDepositSummaryCard(
                customer = customer,
                securityDeposit = data.securityDeposit,
                refunds = data.refunds,
                depositPayments = depositPayments,
                isBangla = isBangla,
                onAddDepositClick = if (!readOnly) onAddDepositClick else null
            )
        }

        val showDailyBreakdown = if (isAllTime) isDailyCustomer || scopedDailyBills.isNotEmpty() else isDailySelectedMonth
        if (showDailyBreakdown) {
            item {
                SectionHeader(title = tr("Daily Bills Breakdown", "দৈনিক বিলের বিবরণ", isBangla))
            }
            if (scopedDailyBills.isEmpty()) {
                item {
                    val scopeLabel = if (isAllTime) {
                        tr("All Time", "সর্বমোট", isBangla)
                    } else {
                        BillingCalculator.formatMonthLabel(bill?.billingMonth ?: activeMonth, isBangla)
                    }
                    EmptyStateCard(
                        title = tr("No daily food bills", "কোনো দৈনিক বিল নেই", isBangla),
                        subtitle = tr("No daily food bills recorded for $scopeLabel.", "$scopeLabel-এ কোনো দৈনিক বিল নেই।", isBangla)
                    )
                }
            } else {
                items(scopedDailyBills, key = { "bill_daily_${it.id}" }) { dBill ->
                    DailyBillEntryCard(
                        bill = dBill,
                        isBangla = isBangla,
                        canModify = false,
                        onEditClick = {},
                        onDeleteClick = {}
                    )
                }
            }
        }

        if (!isDailyCustomer || scopedEntries.isNotEmpty()) {
            item {
                SectionHeader(title = tr("Extra Food Breakdown", "অতিরিক্ত খাবারের বিবরণ", isBangla))
            }
            if (scopedEntries.isEmpty()) {
                item {
                    val scopeLabel = if (isAllTime) {
                        tr("All Time", "সর্বমোট", isBangla)
                    } else {
                        BillingCalculator.formatMonthLabel(bill?.billingMonth ?: activeMonth, isBangla)
                    }
                    EmptyStateCard(
                        title = tr("No extra food charges", "কোনো অতিরিক্ত খাবার নেই", isBangla),
                        subtitle = tr("No extra food recorded for $scopeLabel.", "$scopeLabel-এ কোনো অতিরিক্ত খাবার নেই।", isBangla)
                    )
                }
            } else {
                items(scopedEntries, key = { it.id }) { e ->
                    val isBilled = e.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES
                    MessCard(
                        containerColor = if (isBilled) MaterialTheme.colorScheme.surface else SurfaceSecondary
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${e.foodName} × ${e.quantity}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${BillingCalculator.formatDisplayDate(e.entryDate)} • ${MessLabels.mealType(e.mealType, isBangla)} (${BillingCalculator.formatBdt(e.unitPricePoisha)}/ea) • ${MessLabels.extraFoodSource(e.source, isBangla)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    BillingCalculator.formatBdt(e.totalPricePoisha),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                StatusBadge(status = e.status, isBangla = isBangla)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BillLineRow(
    label: String,
    amount: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = amount,
            style = (if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                .copy(fontFeatureSettings = "tnum"),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = valueColor
        )
    }
}

@Composable
fun CustomerHistoryScreen(
    data: CustomerDashboardData,
    isBangla: Boolean,
    readOnly: Boolean = false,
    onSelectMonth: (String) -> Unit = {},
    onSelectAllTime: () -> Unit = {},
    onRequestAbsenceClick: () -> Unit,
    onSubmitPaymentClick: () -> Unit
) {
    val isDailyCustomer = data.isDailyItemizedCustomer
    val isAllTime = data.isAllTimeSelected
    val activeMonth = data.activeSelectedMonth
    val periodLabel = if (isAllTime) tr("All Time", "সর্বমোট", isBangla) else BillingCalculator.formatMonthLabel(activeMonth, isBangla)
    val tabs = if (isDailyCustomer) {
        listOf(
            tr("Daily Bills", "দৈনিক বিল", isBangla),
            tr("Payments", "পেমেন্ট", isBangla),
            tr("Refunds", "ফেরত", isBangla)
        )
    } else {
        listOf(
            tr("Extra Food", "অতিরিক্ত খাবার", isBangla),
            tr("Absences", "অনুপস্থিতি", isBangla),
            tr("Payments", "পেমেন্ট", isBangla),
            tr("Refunds", "ফেরত", isBangla)
        )
    }
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()
    var extraMealFilter by remember { mutableStateOf("all") }
    var dailyMealFilter by remember { mutableStateOf("all") }

    val visibleExtraEntries = remember(data.extraFoodEntries, isAllTime, activeMonth, data.currentReferenceToday) {
        data.extraFoodEntries.filter { e ->
            e.status != "deleted" && if (isAllTime) {
                !BillingCalculator.isValidIsoDate(e.entryDate) || e.entryDate <= data.currentReferenceToday
            } else {
                e.billingMonth == activeMonth
            }
        }
    }
    val filteredExtraEntries = remember(visibleExtraEntries, extraMealFilter) {
        if (extraMealFilter == "all") visibleExtraEntries
        else visibleExtraEntries.filter { it.mealType.trim().equals(extraMealFilter, ignoreCase = true) }
    }
    val groupedExtraDates = remember(filteredExtraEntries, visibleExtraEntries, isAllTime, activeMonth, data.currentReferenceToday) {
        val byDate = filteredExtraEntries.groupBy { it.entryDate }
        val dates = buildDescendingDatesForPeriod(
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            existingDates = visibleExtraEntries.map { it.entryDate },
            referenceTodayDate = data.currentReferenceToday
        )
        dates.map { d -> d to byDate[d].orEmpty() }
    }

    val visibleDailyBills = remember(data.dailyBills, isAllTime, activeMonth, data.currentReferenceToday) {
        data.dailyBills.filter { b ->
            b.status != "deleted" && if (isAllTime) {
                !BillingCalculator.isValidIsoDate(b.billDate) || b.billDate <= data.currentReferenceToday
            } else {
                b.billingMonth == activeMonth
            }
        }.sortedWith(
            compareByDescending<DailyBill> { it.billDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    }
    val filteredDailyBills = remember(visibleDailyBills, dailyMealFilter) {
        if (dailyMealFilter == "all") visibleDailyBills
        else visibleDailyBills.filter { it.normalizedMealType().equals(dailyMealFilter, ignoreCase = true) }
    }
    val groupedDailyDates = remember(filteredDailyBills, visibleDailyBills, isAllTime, activeMonth, data.currentReferenceToday) {
        val byDate = filteredDailyBills.groupBy { it.billDate }
        val dates = buildDescendingDatesForPeriod(
            isAllTime = isAllTime,
            selectedMonth = activeMonth,
            existingDates = visibleDailyBills.map { it.billDate },
            referenceTodayDate = data.currentReferenceToday
        )
        dates.map { d -> d to byDate[d].orEmpty() }
    }
    val visibleAbsences = remember(data.absenceRequests, isAllTime, activeMonth) {
        if (isAllTime) {
            data.absenceRequests
        } else {
            data.absenceRequests.filter { req ->
                req.billingMonth == activeMonth ||
                    req.startDate.take(7) == activeMonth ||
                    req.endDate.take(7) == activeMonth
            }
        }
    }
    val visiblePayments = remember(data.payments, isAllTime, activeMonth) {
        if (isAllTime) {
            data.payments
        } else {
            data.payments.filter { p ->
                p.billingMonth == activeMonth || p.paymentDate.take(7) == activeMonth
            }
        }
    }
    val visibleRefunds = remember(data.refunds, isAllTime, activeMonth) {
        if (isAllTime) {
            data.refunds
        } else {
            data.refunds.filter { r ->
                r.refundDate.take(7) == activeMonth
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        CustomerPeriodSelectorBar(
            availableMonths = data.availableMonths,
            selectedMonth = activeMonth,
            isAllTimeSelected = isAllTime,
            isBangla = isBangla,
            onSelectAllTime = onSelectAllTime,
            onSelectMonth = onSelectMonth,
            currentMonth = data.currentReferenceMonth,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
        TabRow(selectedTabIndex = pagerState.currentPage.coerceIn(0, tabs.lastIndex)) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = pagerState.currentPage == idx,
                    onClick = {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(idx)
                        }
                    },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("history_tab_$idx")
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("history_pager")
        ) { page ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val resolvedCategory = if (isDailyCustomer) {
                    when (page) {
                        0 -> "daily_bills"
                        1 -> "payments"
                        else -> "refunds"
                    }
                } else {
                    when (page) {
                        0 -> "extra_food"
                        1 -> "absences"
                        2 -> "payments"
                        else -> "refunds"
                    }
                }
                when (resolvedCategory) {
                    "daily_bills" -> {
                        item(key = "history_daily_filter_row") {
                            MealPeriodFilterChipRow(
                                selectedMeal = dailyMealFilter,
                                onSelectMeal = { dailyMealFilter = it },
                                isBangla = isBangla,
                                testTagPrefix = "history_daily_meal_filter"
                            )
                        }
                        groupedDailyDates.forEach { (dateIso, dayBills) ->
                            val dayTotal = dayBills.sumOf { it.effectiveGrandTotalPoisha() }
                            item(key = "hist_daily_hdr_$dateIso") {
                                BillEntryDateHeaderRow(
                                    dateIso = dateIso,
                                    entryCount = dayBills.size,
                                    totalPoisha = dayTotal,
                                    isBangla = isBangla
                                )
                            }
                            if (dayBills.isEmpty()) {
                                item(key = "hist_daily_empty_$dateIso") {
                                    Text(
                                        text = tr("No entries", "কোনো এন্ট্রি নেই", isBangla),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                items(dayBills, key = { it.id }) { dBill ->
                                    DailyBillEntryCard(
                                        bill = dBill,
                                        isBangla = isBangla,
                                        canModify = false,
                                        onEditClick = {},
                                        onDeleteClick = {}
                                    )
                                }
                            }
                        }
                    }
                    "extra_food" -> {
                        item(key = "history_extra_filter_row") {
                            MealPeriodFilterChipRow(
                                selectedMeal = extraMealFilter,
                                onSelectMeal = { extraMealFilter = it },
                                isBangla = isBangla,
                                testTagPrefix = "history_extra_meal_filter"
                            )
                        }
                        groupedExtraDates.forEach { (dateIso, dayEntries) ->
                            val dayTotal = dayEntries
                                .filter { it.status in BillingCalculator.BILLED_EXTRA_FOOD_STATUSES }
                                .sumOf { it.totalPricePoisha }
                            item(key = "hist_extra_hdr_$dateIso") {
                                BillEntryDateHeaderRow(
                                    dateIso = dateIso,
                                    entryCount = dayEntries.size,
                                    totalPoisha = dayTotal,
                                    isBangla = isBangla
                                )
                            }
                            if (dayEntries.isEmpty()) {
                                item(key = "hist_extra_empty_$dateIso") {
                                    Text(
                                        text = tr("No entries", "কোনো এন্ট্রি নেই", isBangla),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                items(dayEntries, key = { it.id }) { e ->
                                    MessCard {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${e.foodName} × ${e.quantity}", style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "${BillingCalculator.formatDisplayDate(e.entryDate)} • ${MessLabels.mealType(e.mealType, isBangla)} • ${MessLabels.extraFoodSource(e.source, isBangla)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (!e.note.isNullOrBlank()) {
                                                    Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    BillingCalculator.formatBdt(e.totalPricePoisha),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                                StatusBadge(status = e.status, isBangla = isBangla)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "absences" -> {
                        if (!readOnly) {
                            val absenceLimitReached = data.isMonthlyAbsenceLimitReached
                            val approvedDaysUsed = data.currentMonthApprovedAbsenceDays
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onRequestAbsenceClick,
                                        enabled = !absenceLimitReached,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("submit_absence_button")
                                    ) {
                                        Text(tr("Submit Absence Request", "অনুপস্থিতির আবেদন করুন", isBangla))
                                    }
                                    if (absenceLimitReached) {
                                        androidx.compose.material3.Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = com.example.ui.theme.WarningLight.copy(alpha = 0.6f),
                                            border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.5f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("history_absence_limit_message")
                                        ) {
                                            Text(
                                                text = BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = SemanticWarning,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            )
                                        }
                                    } else if (approvedDaysUsed > 0) {
                                        Text(
                                            text = BillingCalculator.formatAbsenceAllowanceMessageBn(
                                                usedDays = approvedDaysUsed,
                                                remainingDays = data.currentMonthRemainingAbsenceDays
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("history_absence_allowance_info")
                                        )
                                    }
                                }
                            }
                        }
                        if (visibleAbsences.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = tr("No absence requests in $periodLabel", "$periodLabel-এ কোনো অনুপস্থিতির আবেদন নেই", isBangla),
                                    subtitle = tr("Submit an absence request when you are away.", "মেসে না থাকলে ছুটির আবেদন করুন।", isBangla)
                                )
                            }
                        } else {
                            items(visibleAbsences, key = { it.id }) { req ->
                                MessCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${BillingCalculator.formatDisplayDate(req.startDate)} → ${BillingCalculator.formatDisplayDate(req.endDate)}",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                "${req.daysCount} ${tr("days", "দিন", isBangla)} • ${req.mealsSkippedCount} ${tr("meals", "বেলা", isBangla)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!req.reason.isNullOrBlank()) {
                                                Text(req.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            if (req.deductionPoisha > 0L) {
                                                Text(
                                                    "-${BillingCalculator.formatBdt(req.deductionPoisha)}",
                                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold,
                                                    color = SemanticSuccess
                                                )
                                                Spacer(modifier = Modifier.height(4.dp))
                                            }
                                            StatusBadge(status = req.status, isBangla = isBangla)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "payments" -> {
                        if (!readOnly) {
                            item {
                                Button(
                                    onClick = onSubmitPaymentClick,
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) {
                                    Text(tr("Submit Payment Confirmation", "পেমেন্ট নিশ্চিতকরণ পাঠান", isBangla))
                                }
                            }
                        }
                        if (visiblePayments.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = tr("No payment history in $periodLabel", "$periodLabel-এ কোনো পেমেন্ট ইতিহাস নেই", isBangla),
                                    subtitle = tr("Payments recorded or submitted appear here.", "আপনার পেমেন্টের তালিকা এখানে দেখাবে।", isBangla)
                                )
                            }
                        } else {
                            items(visiblePayments, key = { it.id }) { p ->
                                val isDeposit = p.paymentType == "security_deposit"
                                MessCard(
                                    containerColor = if (isDeposit) InfoLight else MaterialTheme.colorScheme.surface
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
                                            Text(
                                                BillingCalculator.formatDisplayDate(p.paymentDate) +
                                                    if (isDeposit) {
                                                        " • ${tr("Held separately from food billing", "খাবার বিল থেকে আলাদা সংরক্ষিত", isBangla)}"
                                                    } else {
                                                        " • ${BillingCalculator.formatMonthLabel(p.billingMonth, isBangla)}"
                                                    },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            val senderOrRef = p.displaySenderOrRef()
                                            if (!senderOrRef.isNullOrBlank()) {
                                                val prefix = if (p.isLegacyRefOnly()) "TxID" else tr("Sender", "প্রেরক", isBangla)
                                                Text(
                                                    "$prefix: $senderOrRef",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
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
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (visibleRefunds.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = tr("No refunds recorded in $periodLabel", "$periodLabel-এ কোনো ফেরত রেকর্ড নেই", isBangla),
                                    subtitle = tr("Security deposit or closing credit refunds appear here.", "জামানত ফেরতের তথ্য এখানে দেখাবে।", isBangla)
                                )
                            }
                        } else {
                            items(visibleRefunds, key = { it.id }) { r ->
                                MessCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                tr("Security Deposit Refund", "জামানত ফেরত", isBangla),
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                "${BillingCalculator.formatDisplayDate(r.refundDate)} • ${MessLabels.paymentMethod(r.refundMethod, isBangla)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!r.notes.isNullOrBlank()) {
                                                Text(r.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Text(
                                            BillingCalculator.formatBdt(r.amountPoisha),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.Bold,
                                            color = SemanticSuccess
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
}

@Composable
fun CustomerProfileScreen(
    data: CustomerDashboardData,
    customer: CustomerProfile,
    isBangla: Boolean,
    isSubmitting: Boolean,
    isUploadingPhoto: Boolean = false,
    uploadProgress: Float? = null,
    uploadError: String? = null,
    onClearUploadError: () -> Unit = {},
    isAdminPreview: Boolean,
    readOnly: Boolean = false,
    updateUiState: com.example.update.UpdateUiState? = null,
    onCheckForUpdates: () -> Unit = {},
    onStartUpdate: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onToggleLanguage: (Boolean) -> Unit,
    onUpdateContact: (String, String, () -> Unit) -> Unit,
    onUpdateProfilePhoto: ((Uri, () -> Unit) -> Unit)? = null,
    onChangePhoneNumber: ((String, String, () -> Unit) -> Unit)? = null,
    onRequestPhoneChange: ((String, () -> Unit) -> Unit)? = null,
    onAddDepositClick: (() -> Unit)? = null,
    onExitAdminPreview: () -> Unit,
    onSignOut: () -> Unit
) {
    val authUser = remember { Firebase.auth.currentUser }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val registeredPhone = remember(authUser) {
        PhoneUtils.extractPhoneFromInternalEmail(authUser?.email)
    }
    val isPhonePasswordAccount = registeredPhone != null
    var name by remember(customer.fullName) { mutableStateOf(customer.fullName) }
    var phone by remember(customer.phone, registeredPhone) {
        mutableStateOf(customer.phone.ifBlank { registeredPhone ?: "" })
    }
    var pendingPhotoUri by remember(customer.profileImageUrl) { mutableStateOf<Uri?>(null) }
    var showChangePhoneDialog by remember { mutableStateOf(false) }
    var showPaymentAccountsDialog by remember { mutableStateOf(false) }
    val pendingProfileRequest = remember(data.nameChangeRequests) {
        data.nameChangeRequests.firstOrNull { it.status.equals("pending", ignoreCase = true) }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingPhotoUri = uri
            onClearUploadError()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = tr("Customer Profile", "সদস্য প্রোফাইল", isBangla),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            MessCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CustomerAvatar(
                        name = customer.fullName,
                        imageUrl = pendingPhotoUri?.toString() ?: customer.profileImageUrl,
                        size = 84.dp,
                        modifier = Modifier.testTag("profile_avatar")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        val profileCode = customer.displayCustomerCode()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = customer.fullName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (profileCode != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.testTag("profile_customer_code")
                                ) {
                                    Text(
                                        text = profileCode,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (pendingProfileRequest != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val pendingLabel = buildString {
                                if (pendingProfileRequest.hasNameChange()) {
                                    append(tr("Name: ${pendingProfileRequest.requestedName}", "নাম: ${pendingProfileRequest.requestedName}", isBangla))
                                }
                                if (pendingProfileRequest.hasPhoneChange()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(tr("Phone: ${pendingProfileRequest.requestedPhone}", "নম্বর: ${pendingProfileRequest.requestedPhone}", isBangla))
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = WarningLight,
                                border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.55f)),
                                modifier = Modifier.testTag("profile_pending_approval_badge")
                            ) {
                                Text(
                                    text = tr(
                                        "Pending Approval${if (pendingLabel.isNotBlank()) " · $pendingLabel" else ""}",
                                        "অনুমোদন অপেক্ষমাণ${if (pendingLabel.isNotBlank()) " · $pendingLabel" else ""}",
                                        isBangla
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SemanticWarning,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (customer.phone.isNotBlank()) {
                            Text(
                                text = customer.phone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusBadge(status = customer.status, isBangla = isBangla)
                            if (customer.hasNoPackage()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = WarningLight,
                                    border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.55f)),
                                    modifier = Modifier.testTag("profile_no_package_badge")
                                ) {
                                    Text(
                                        text = tr("No Package", "প্যাকেজ নেই", isBangla),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SemanticWarning,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (!readOnly && onUpdateProfilePhoto != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    if (pendingPhotoUri == null) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isUploadingPhoto && !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_change_photo_button")
                        ) {
                            Text(tr("Change Photo", "প্রোফাইল ছবি পরিবর্তন করুন", isBangla))
                        }
                    } else {
                        Text(
                            text = tr("Preview selected — tap Save Photo to upload.", "নতুন ছবি নির্বাচিত হয়েছে — আপলোড করতে সংরক্ষণ করুন।", isBangla),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (isUploadingPhoto) {
                            Spacer(modifier = Modifier.height(8.dp))
                            if (uploadProgress != null) {
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { uploadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${tr("Uploading...", "আপলোড হচ্ছে...", isBangla)} ${(uploadProgress.coerceIn(0f, 1f) * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                        if (uploadError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = uploadError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("profile_photo_error_text")
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    pendingPhotoUri = null
                                    onClearUploadError()
                                },
                                enabled = !isUploadingPhoto,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_cancel_photo_button")
                            ) {
                                Text(tr("Cancel", "বাতিল", isBangla))
                            }
                            Button(
                                onClick = {
                                    val targetUri = pendingPhotoUri ?: return@Button
                                    onUpdateProfilePhoto(targetUri) {
                                        pendingPhotoUri = null
                                    }
                                },
                                enabled = !isUploadingPhoto,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_save_photo_button")
                            ) {
                                if (isUploadingPhoto) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text(
                                        if (uploadError != null) {
                                            tr("Retry Save", "পুনরায় চেষ্টা", isBangla)
                                        } else {
                                            tr("Save Photo", "ছবি সংরক্ষণ", isBangla)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            MessCard {
                Text(
                    text = if (customer.isDailyItemized()) {
                        tr("Account & Billing System", "অ্যাকাউন্ট ও বিলিং পদ্ধতি", isBangla)
                    } else {
                        tr("Account & Package", "অ্যাকাউন্ট ও প্যাকেজ", isBangla)
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("${tr("Billing System", "বিলিং পদ্ধতি", isBangla)}: ${MessLabels.billingType(customer.effectiveBillingType(), isBangla)}")
                if (customer.isMonthlyPackage()) {
                    Text("${tr("Package", "প্যাকেজ", isBangla)}: ${customer.packageName} (${BillingCalculator.formatBdt(customer.packagePricePoisha)})")
                }
                Text(
                    text = "${if (customer.isDailyItemized()) tr("Starting Date", "শুরুর তারিখ", isBangla) else tr("Meal Starting Date", "খাবার শুরুর তারিখ", isBangla)}: ${BillingCalculator.formatDisplayDate(customer.mealStartingDate.ifBlank { customer.joiningDate })}"
                )
                Text("${tr("Joining Date", "যোগদানের তারিখ", isBangla)}: ${BillingCalculator.formatDisplayDate(customer.joiningDate)}")
                if (customer.leavingDate.isNotBlank()) {
                    Text("${tr("Leaving Date", "সমাপ্তির তারিখ", isBangla)}: ${BillingCalculator.formatDisplayDate(customer.leavingDate)}", color = SemanticDanger)
                }
                if (!customer.email.isNullOrBlank() && !PhoneUtils.isInternalPhoneEmail(customer.email)) {
                    Text("Email: ${customer.email}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(8.dp))
                StatusBadge(status = customer.status, isBangla = isBangla)
            }
        }
        item {
            val depositPayments = remember(data.payments) {
                data.payments.filter { it.paymentType.equals("security_deposit", ignoreCase = true) }
            }
            SecurityDepositSummaryCard(
                customer = customer,
                securityDeposit = data.securityDeposit,
                refunds = data.refunds,
                depositPayments = depositPayments,
                isBangla = isBangla,
                onAddDepositClick = if (!readOnly) onAddDepositClick else null
            )
        }
        item {
            PaymentNumbersCompactCard(
                paymentAccounts = data.paymentAccounts,
                isBangla = isBangla,
                onClick = { showPaymentAccountsDialog = true },
                cardTestTag = "customer_payment_numbers_card",
                buttonTestTag = "open_payment_numbers_button"
            )
        }
        item {
            MessCard {
                Text(tr("Personal Details", "ব্যক্তিগত তথ্য", isBangla), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (!readOnly) name = it },
                    enabled = !readOnly,
                    label = { Text(tr("Full Name", "পূর্ণ নাম", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (!isPhonePasswordAccount && !readOnly) phone = it },
                    enabled = !isPhonePasswordAccount && !readOnly,
                    label = {
                        Text(
                            if (isPhonePasswordAccount) {
                                tr("Registered Mobile Number", "নিবন্ধিত মোবাইল নম্বর", isBangla)
                            } else {
                                tr("Phone Number", "মোবাইল নম্বর", isBangla)
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!readOnly && isPhonePasswordAccount && (onRequestPhoneChange != null || onChangePhoneNumber != null)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            showChangePhoneDialog = true
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("change_phone_number_button")
                    ) {
                        Text(tr("Change Mobile Number", "মোবাইল নম্বর পরিবর্তন করুন", isBangla))
                    }
                }
                if (pendingProfileRequest != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WarningLight.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("personal_details_pending_approval_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = tr("Pending Approval", "অ্যাডমিনের অনুমোদনের অপেক্ষায়", isBangla),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = SemanticWarning
                            )
                            if (pendingProfileRequest.hasNameChange()) {
                                Text(
                                    text = tr(
                                        "Requested Name: ${pendingProfileRequest.requestedName}",
                                        "প্রস্তাবিত নাম: ${pendingProfileRequest.requestedName}",
                                        isBangla
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (pendingProfileRequest.hasPhoneChange()) {
                                Text(
                                    text = tr(
                                        "Requested Phone: ${pendingProfileRequest.requestedPhone}",
                                        "প্রস্তাবিত নম্বর: ${pendingProfileRequest.requestedPhone}",
                                        isBangla
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                if (!readOnly) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val targetPhone = (registeredPhone ?: phone).trim()
                    val hasChanges = name.trim() != customer.fullName.trim() ||
                        (!isPhonePasswordAccount && phone.trim() != customer.phone.trim())
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onUpdateContact(name.trim(), targetPhone) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }
                        },
                        enabled = !isSubmitting && name.trim().length >= 2 && targetPhone.length >= 4 && hasChanges,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_save_changes_button")
                    ) {
                        if (isSubmitting) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        else Text(tr("Save Changes", "পরিবর্তন সংরক্ষণ করুন", isBangla))
                    }
                }
            }
        }
        item {
            AccountSignInCard(
                customerPhone = customer.phone,
                isBangla = isBangla
            )
        }
        if (!readOnly) {
            item {
                MessCard {
                    Text(tr("Language / ভাষা", "ভাষা / Language", isBangla), style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = !isBangla,
                            onClick = { onToggleLanguage(false) },
                            label = { Text("English") },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = !isBangla)
                        )
                        FilterChip(
                            selected = isBangla,
                            onClick = { onToggleLanguage(true) },
                            label = { Text("বাংলা") },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = isBangla)
                        )
                    }
                }
            }
        }
        if (updateUiState != null) {
            item {
                com.example.ui.update.AppVersionUpdatesCard(
                    uiState = updateUiState,
                    isBangla = isBangla,
                    onCheckForUpdates = onCheckForUpdates,
                    onStartUpdate = onStartUpdate,
                    onCancelDownload = onCancelUpdateDownload
                )
            }
        }
        if (isAdminPreview) {
            item {
                OutlinedButton(
                    onClick = onExitAdminPreview,
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Text(tr("Return to Admin Portal", "অ্যাডমিন পোর্টালে ফিরে যান", isBangla))
                }
            }
        }
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = messDangerOutlinedButtonColors(),
                border = messDangerOutlinedBorder(true),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sign_out_button")
            ) {
                Text(tr("Sign Out", "সাইন আউট", isBangla))
            }
        }
    }

    if (showChangePhoneDialog) {
        val requestOnlyMode = onRequestPhoneChange != null
        ChangePhoneNumberDialog(
            currentPhone = customer.phone.ifBlank { registeredPhone ?: "" },
            isBangla = isBangla,
            isSubmitting = isSubmitting,
            requirePassword = !requestOnlyMode,
            onDismiss = {
                focusManager.clearFocus()
                keyboardController?.hide()
                showChangePhoneDialog = false
            },
            onSubmit = { pwd, newP ->
                focusManager.clearFocus()
                keyboardController?.hide()
                if (requestOnlyMode) {
                    onRequestPhoneChange.invoke(newP) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        showChangePhoneDialog = false
                    }
                } else {
                    onChangePhoneNumber?.invoke(pwd, newP) {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        showChangePhoneDialog = false
                    }
                }
            }
        )
    }

    if (showPaymentAccountsDialog) {
        CustomerPaymentAccountsDialog(
            paymentAccounts = data.paymentAccounts,
            isBangla = isBangla,
            onDismiss = { showPaymentAccountsDialog = false }
        )
    }
}

@Composable
fun CustomerPaymentAccountsDialog(
    paymentAccounts: PaymentAccountsConfig,
    isBangla: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                tr("Payment Numbers", "টাকা পাঠানোর নম্বর", isBangla),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = tr(
                        "Send money to one of the official accounts below, then submit your payment request with your sender number.",
                        "নিচের যেকোনো নম্বরে টাকা পাঠিয়ে আপনার প্রেরক নম্বরসহ পেমেন্ট রিকোয়েস্ট পাঠান।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PaymentNumbersReadOnlyList(
                    paymentAccounts = paymentAccounts,
                    isBangla = isBangla
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("close_payment_info_button")) {
                Text(tr("Close", "বন্ধ করুন", isBangla))
            }
        }
    )
}

@Composable
fun PaymentNumbersReadOnlyList(
    paymentAccounts: PaymentAccountsConfig,
    isBangla: Boolean
) {
    val context = LocalContext.current
    fun copyValue(label: String, value: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(
            context,
            tr("$label copied", "$label কপি করা হয়েছে", isBangla),
            Toast.LENGTH_SHORT
        ).show()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PaymentAccountReadOnlyRow(
            label = "bKash",
            value = paymentAccounts.bkashNumber,
            isBangla = isBangla,
            tag = "payment_info_bkash",
            onCopy = { copyValue("bKash", it) }
        )
        PaymentAccountReadOnlyRow(
            label = "Nagad",
            value = paymentAccounts.nagadNumber,
            isBangla = isBangla,
            tag = "payment_info_nagad",
            onCopy = { copyValue("Nagad", it) }
        )
        PaymentAccountReadOnlyRow(
            label = "Rocket",
            value = paymentAccounts.rocketNumber,
            isBangla = isBangla,
            tag = "payment_info_rocket",
            onCopy = { copyValue("Rocket", it) }
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth().testTag("payment_info_bank")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr("Bank Account", "ব্যাংক অ্যাকাউন্ট", isBangla),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (paymentAccounts.hasBankConfigured()) {
                        if (paymentAccounts.bankName.isNotBlank()) {
                            Text(
                                text = paymentAccounts.bankName,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (paymentAccounts.bankBranch.isNotBlank()) {
                            Text(
                                text = "${tr("Branch", "শাখা", isBangla)}: ${paymentAccounts.bankBranch}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (paymentAccounts.accountHolderName.isNotBlank()) {
                            Text(
                                text = "${tr("Holder", "অ্যাকাউন্টের নাম", isBangla)}: ${paymentAccounts.accountHolderName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (paymentAccounts.bankAccountNumber.isNotBlank()) {
                            Text(
                                text = paymentAccounts.bankAccountNumber,
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = tr("Not set", "সেট করা হয়নি", isBangla),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (paymentAccounts.bankAccountNumber.isNotBlank()) {
                    IconButton(
                        onClick = { copyValue(tr("Bank Account", "ব্যাংক অ্যাকাউন্ট", isBangla), paymentAccounts.bankAccountNumber) },
                        modifier = Modifier.testTag("copy_payment_info_bank")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = tr("Copy Bank Account", "ব্যাংক অ্যাকাউন্ট কপি করুন", isBangla),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentAccountReadOnlyRow(
    label: String,
    value: String,
    isBangla: Boolean,
    tag: String,
    onCopy: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = value.ifBlank { tr("Not set", "সেট করা হয়নি", isBangla) },
                    style = if (value.isNotBlank()) {
                        MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
                    } else {
                        MaterialTheme.typography.bodySmall
                    },
                    fontWeight = if (value.isNotBlank()) FontWeight.Bold else FontWeight.Normal,
                    color = if (value.isNotBlank()) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            if (value.isNotBlank()) {
                IconButton(
                    onClick = { onCopy(value) },
                    modifier = Modifier.testTag("copy_$tag")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = tr("Copy $label number", "$label নম্বর কপি করুন", isBangla),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun ChangePhoneNumberDialog(
    currentPhone: String,
    isBangla: Boolean,
    isSubmitting: Boolean,
    requirePassword: Boolean = true,
    onDismiss: () -> Unit,
    onSubmit: (currentPassword: String, newPhone: String) -> Unit
) {
    var newPhone by remember { mutableStateOf("") }
    var currentPassword by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Change Mobile Number", "মোবাইল নম্বর পরিবর্তন", isBangla)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${tr("Current Mobile Number", "বর্তমান নম্বর", isBangla)}: $currentPhone",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!requirePassword) {
                    Text(
                        text = tr(
                            "Your request will be sent to Admin for approval before updating your number.",
                            "অ্যাডমিন অনুমোদনের পর আপনার মোবাইল নম্বর আপডেট হবে।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticWarning
                    )
                }
                OutlinedTextField(
                    value = newPhone,
                    onValueChange = {
                        newPhone = it
                        errorMsg = null
                    },
                    label = { Text(tr("New Mobile Number", "নতুন মোবাইল নম্বর", isBangla)) },
                    placeholder = { Text("01XXXXXXXXX") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().testTag("new_phone_input")
                )
                if (requirePassword) {
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = {
                            currentPassword = it
                            errorMsg = null
                        },
                        label = { Text(tr("Current Password", "বর্তমান পাসওয়ার্ড", isBangla)) },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("current_password_input")
                    )
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val formatted = PhoneUtils.formatBangladeshPhoneNumber(newPhone.trim())
                    if (formatted == null) {
                        errorMsg = tr("Please enter a valid 11-digit phone number.", "সঠিক ১১ ডিজিটের মোবাইল নম্বর দিন।", isBangla)
                    } else if (formatted == currentPhone.trim()) {
                        errorMsg = tr("Enter a number different from your current number.", "বর্তমান নম্বরের চেয়ে ভিন্ন একটি নম্বর দিন।", isBangla)
                    } else if (requirePassword && currentPassword.isBlank()) {
                        errorMsg = tr("Password is required.", "পাসওয়ার্ড আবশ্যক।", isBangla)
                    } else {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onSubmit(currentPassword, formatted)
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("confirm_change_phone_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Text(
                        if (requirePassword) {
                            tr("Change Number", "নম্বর পরিবর্তন করুন", isBangla)
                        } else {
                            tr("Submit Request", "অনুরোধ পাঠান", isBangla)
                        }
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerNotificationsDialog(
    data: CustomerDashboardData,
    currentUserId: String,
    isBangla: Boolean,
    onMarkRead: (String) -> Unit,
    onDismissNotification: (String) -> Unit,
    onRestoreNotification: (String) -> Unit,
    onClearNotifications: (List<String>) -> Unit = {},
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val visibleNotifs = remember(data.notifications, currentUserId) {
        data.notifications.filter { currentUserId !in it.dismissedBy }
    }
    var showClearConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("customer_notifications_dialog"),
        title = { Text(tr("Notifications", "বিজ্ঞপ্তি", isBangla)) },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                if (visibleNotifs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .testTag("customer_notifications_empty_state"),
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
                        items(visibleNotifs, key = { it.id }) { n ->
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { valv ->
                                    if (valv == SwipeToDismissBoxValue.StartToEnd || valv == SwipeToDismissBoxValue.EndToStart) {
                                        onDismissNotification(n.id)
                                        scope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = tr("Notification dismissed", "বিজ্ঞপ্তি মুছে ফেলা হয়েছে", isBangla),
                                                actionLabel = tr("Undo", "পূর্বাবস্থায় ফেরান", isBangla)
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                onRestoreNotification(n.id)
                                            }
                                        }
                                        true
                                    } else false
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                backgroundContent = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(SemanticDanger.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Icon(androidx.compose.material.icons.Icons.Outlined.Delete, contentDescription = null, tint = SemanticDanger)
                                    }
                                }
                            ) {
                                MessCard(
                                    onClick = { if (!n.read) onMarkRead(n.id) },
                                    containerColor = if (n.read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    borderColor = if (n.read) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                ) {
                                    Text(
                                        text = if (isBangla) n.titleBn else n.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isBangla) n.messageBn else n.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = { showClearConfirm = true },
                enabled = visibleNotifs.isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("customer_notifications_clear_button")
            ) {
                Text(tr("Clear", "সব মুছুন", isBangla))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("close_customer_notifications_button")
            ) {
                Text(tr("Close", "বন্ধ করুন", isBangla))
            }
        }
    )

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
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
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(tr("Cancel", "বাতিল", isBangla))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearNotifications(visibleNotifs.map { it.id })
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_clear_customer_notifications_button")
                ) {
                    Text(tr("OK", "ঠিক আছে", isBangla))
                }
            }
        )
    }
}

@Composable
fun SubmitAbsenceDialog(
    isBangla: Boolean,
    isSubmitting: Boolean,
    defaultMode: String,
    existingAbsenceRequests: List<AbsenceRequest> = emptyList(),
    customer: CustomerProfile? = null,
    initialStartDate: String = BillingCalculator.todayDate(),
    onDismiss: () -> Unit,
    onSubmit: (String, String, Long, String, Long, String?) -> Unit
) {
    var startDate by remember { mutableStateOf(initialStartDate) }
    var daysStr by remember { mutableStateOf("1") }
    var absenceType by remember { mutableStateOf(defaultMode) }
    var mealsStr by remember { mutableStateOf("3") }
    var reason by remember { mutableStateOf("") }

    val parsedDays = (daysStr.toIntOrNull() ?: 0).coerceIn(0, 31)
    val calculatedEndDate = remember(startDate, parsedDays) {
        if (parsedDays in 1..31) {
            BillingCalculator.calculateInclusiveEndDate(startDate, parsedDays) ?: ""
        } else {
            ""
        }
    }
    val windowStart = remember(customer) {
        customer?.let { BillingCalculator.effectiveStartDate(it) }
            ?.takeIf { BillingCalculator.isValidIsoDate(it) }
    }
    val windowEnd = remember(customer) {
        customer?.leavingDate
            ?.takeIf { customer.status == "closed" && BillingCalculator.isValidIsoDate(it) }
    }
    val targetMonth = remember(startDate) {
        if (BillingCalculator.isValidIsoDate(startDate)) startDate.take(7) else BillingCalculator.currentBillingMonth()
    }
    val usedInMonth = remember(existingAbsenceRequests, targetMonth, windowStart, windowEnd) {
        BillingCalculator.approvedAbsenceDaysCountInMonth(
            absenceRequests = existingAbsenceRequests,
            billingMonth = targetMonth,
            windowStartDate = windowStart,
            windowEndDate = windowEnd
        )
    }
    val remainingInMonth = remember(existingAbsenceRequests, targetMonth, windowStart, windowEnd) {
        BillingCalculator.remainingAbsenceAllowanceInMonth(
            absenceRequests = existingAbsenceRequests,
            billingMonth = targetMonth,
            windowStartDate = windowStart,
            windowEndDate = windowEnd
        )
    }
    val allowanceValidation = remember(
        existingAbsenceRequests,
        startDate,
        calculatedEndDate,
        parsedDays,
        remainingInMonth,
        isBangla,
        windowStart,
        windowEnd
    ) {
        if (remainingInMonth <= 0) {
            Result.failure(IllegalStateException(BillingCalculator.ABSENCE_MONTHLY_LIMIT_REACHED_BN))
        } else if (BillingCalculator.isValidIsoDate(startDate) && parsedDays in 1..31 && calculatedEndDate.length == 10) {
            BillingCalculator.validateAbsenceRequestAllowance(
                absenceRequests = existingAbsenceRequests,
                startDate = startDate,
                endDate = calculatedEndDate,
                daysCount = parsedDays,
                isBangla = isBangla,
                windowStartDate = windowStart,
                windowEndDate = windowEnd
            )
        } else {
            Result.success(Unit)
        }
    }
    val allowanceError = allowanceValidation.exceptionOrNull()?.localizedMessage

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Vacation / Absence Request", "ছুটি / অনুপস্থিতির আবেদন", isBangla)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                IsoDatePickerField(
                    label = tr("Vacation Start Date", "ছুটি শুরুর তারিখ", isBangla),
                    value = startDate,
                    onDateSelected = { startDate = it },
                    enabled = !isSubmitting,
                    isBangla = isBangla,
                    testTagPrefix = "absence_start_date"
                )
                OutlinedTextField(
                    value = daysStr,
                    onValueChange = { input ->
                        val cleaned = input.filter { ch -> ch.isDigit() }.take(2)
                        daysStr = cleaned
                        val d = cleaned.toIntOrNull()
                        if (d != null && d in 1..31 && absenceType == "meal_wise") {
                            mealsStr = (d * 3).toString()
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(tr("Number of Vacation Days (1-31)", "ছুটির দিন সংখ্যা (১-৩১)", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("absence_days_input")
                )
                if (allowanceError != null) {
                    Text(
                        text = allowanceError,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SemanticDanger,
                        modifier = Modifier.testTag("absence_dialog_limit_error")
                    )
                } else if (usedInMonth > 0) {
                    Text(
                        text = BillingCalculator.formatAbsenceAllowanceMessageBn(usedInMonth, remainingInMonth),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("absence_dialog_allowance_info")
                    )
                }
                OutlinedTextField(
                    value = BillingCalculator.formatDisplayDate(calculatedEndDate.ifBlank { null }),
                    onValueChange = {},
                    readOnly = true,
                    enabled = false,
                    label = { Text(tr("Vacation End Date (Auto-calculated)", "ছুটি শেষের তারিখ (স্বয়ংক্রিয়)", isBangla)) },
                    colors = messOutlinedTextFieldColors(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("absence_end_date_display")
                )
                if (calculatedEndDate.isNotBlank()) {
                    Text(
                        text = "${BillingCalculator.formatDisplayDate(startDate)} → ${BillingCalculator.formatDisplayDate(calculatedEndDate)} ($parsedDays ${tr("day(s) inclusive", "দিন", isBangla)})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = absenceType == "full_day",
                        onClick = { absenceType = "full_day" },
                        label = { Text(tr("Full Day", "পূর্ণ দিন", isBangla)) },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = absenceType == "full_day")
                    )
                    FilterChip(
                        selected = absenceType == "meal_wise",
                        onClick = { absenceType = "meal_wise" },
                        label = { Text(tr("Meal-wise", "বেলা অনুযায়ী", isBangla)) },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = absenceType == "meal_wise")
                    )
                }
                if (absenceType == "meal_wise") {
                    OutlinedTextField(
                        value = mealsStr,
                        onValueChange = { mealsStr = it.filter { ch -> ch.isDigit() } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(tr("Meals Skipped", "বাদ যাওয়া বেলার সংখ্যা", isBangla)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(tr("Reason (Optional)", "কারণ (ঐচ্ছিক)", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = tr(
                        "Max 5 approved absence days per month qualify for bill deduction.",
                        "প্রতি মাসে সর্বোচ্চ ৫ অনুমোদিত অনুপস্থিতি দিনের বিল সমন্বয় প্রযোজ্য।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val days = parsedDays.toLong().coerceIn(1L, 31L)
                    val meals = if (absenceType == "meal_wise") {
                        (mealsStr.toLongOrNull() ?: (days * 3L)).coerceIn(1L, 93L)
                    } else {
                        (days * 3L).coerceIn(1L, 93L)
                    }
                    onSubmit(startDate, calculatedEndDate, days, absenceType, meals, reason)
                },
                enabled = !isSubmitting && BillingCalculator.isValidIsoDate(startDate) &&
                    parsedDays in 1..31 && calculatedEndDate.length == 10 && allowanceValidation.isSuccess,
                modifier = Modifier.testTag("confirm_absence_submit_button")
            ) {
                Text(tr("Submit Request", "আবেদন জমা দিন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল", isBangla)) }
        }
    )
}

@Composable
fun SubmitPaymentDialog(
    billingMonth: String,
    suggestedDuePoisha: Long,
    isBangla: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Long, String, String, String?, String, String?) -> Unit
) {
    val defaultTaka = (suggestedDuePoisha / 100L).coerceAtLeast(100L).toString()
    var amountStr by remember { mutableStateOf(defaultTaka) }
    var method by remember { mutableStateOf("cash") }
    var paymentType by remember { mutableStateOf("full") }
    var senderInput by remember { mutableStateOf("") }
    var showSenderError by remember { mutableStateOf(false) }
    var paymentDate by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var notes by remember { mutableStateOf("") }
    val senderSpec = MessLabels.paymentSenderSpec(method)
    val isSenderValid = MessLabels.isValidPaymentSender(method, senderInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Submit Payment Request", "পেমেন্ট নিশ্চিতকরণ", isBangla)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text(tr("Amount (BDT / ৳)", "টাকার পরিমাণ (৳)", isBangla)) },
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
                            modifier = Modifier.testTag("customer_payment_method_$m")
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("advance", "partial", "full")) { t ->
                        FilterChip(
                            selected = paymentType == t,
                            onClick = { paymentType = t },
                            label = { Text(t.replaceFirstChar { it.uppercase() }) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = true, selected = paymentType == t)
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
                    testTagPrefix = "customer_payment_sender"
                )
                IsoDatePickerField(
                    label = tr("Payment Date", "পেমেন্টের তারিখ", isBangla),
                    value = paymentDate,
                    onDateSelected = { paymentDate = it },
                    enabled = !isSubmitting,
                    isBangla = isBangla,
                    testTagPrefix = "payment_date"
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(tr("Notes (Optional)", "নোট (ঐচ্ছিক)", isBangla)) },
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
                        onSubmit(poisha, method, paymentType, cleanedSender, paymentDate, notes)
                    }
                },
                enabled = !isSubmitting && poisha >= 100L && paymentDate.length == 10 && isSenderValid,
                modifier = Modifier.testTag("submit_payment_confirm_button")
            ) {
                Text(tr("Submit ($billingMonth)", "জমা দিন", isBangla))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "বাতিল", isBangla)) }
        }
    )
}
