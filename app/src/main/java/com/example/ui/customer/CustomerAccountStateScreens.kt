package com.example.ui.customer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import com.example.data.model.BillingType
import com.example.data.model.CustomerProfile
import com.example.data.model.MealPackage
import com.example.data.model.PaymentAccountsConfig
import com.example.data.model.PaymentRecord
import com.example.data.model.RefundRecord
import com.example.data.model.SecurityDeposit
import com.example.ui.auth.updateCustomerPassword
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.MessCard
import com.example.ui.components.PaymentSenderInputField
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.messDangerOutlinedBorder
import com.example.ui.components.messDangerOutlinedButtonColors
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.components.messOutlinedTextFieldColors
import com.example.ui.components.messSwitchColors
import com.example.ui.theme.DangerLight
import com.example.ui.theme.EmeraldBg
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SecondaryCyan
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.SurfaceSecondary
import com.example.ui.theme.WarningLight
import com.example.ui.viewmodel.CustomerDashboardData
import com.example.util.BillingCalculator
import com.example.util.MessLabels
import com.example.util.PhoneUtils
import com.example.util.tr
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun CustomerBillingTypeSelectionScreen(
    customer: CustomerProfile,
    packages: List<MealPackage>,
    isBangla: Boolean,
    isSubmitting: Boolean,
    initialSelectedType: BillingType? = null,
    onSelectBillingType: (BillingType) -> Unit,
    onVerifyAdminPin: ((pin: String, onResult: (Result<Boolean>) -> Unit) -> Unit)? = null,
    onAdminPinVerified: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    BackHandler(enabled = true) { }

    var selectedType by rememberSaveable(initialSelectedType?.key) {
        mutableStateOf(initialSelectedType?.key ?: customer.effectiveBillingTypeOrNull()?.key)
    }
    var registerAsAdmin by rememberSaveable { mutableStateOf(false) }
    var adminPinInput by rememberSaveable { mutableStateOf("") }
    var showPinText by remember { mutableStateOf(false) }
    var isVerifyingPin by remember { mutableStateOf(false) }
    var adminPinError by remember { mutableStateOf<String?>(null) }

    val activePackages = remember(packages) {
        packages
            .filter { it.active && it.pricePoisha > 0L }
            .sortedWith(compareBy<MealPackage> { it.mealsPerDay }.thenBy { it.pricePoisha })
    }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize()
            .testTag("billing_type_selection_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            MessCard(
                containerColor = EmeraldBg,
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(EmeraldLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (isBangla) {
                                "আপনি কোন পদ্ধতিতে খাবারের হিসাব রাখতে চান?"
                            } else {
                                "How would you like to keep track of your meal bill?"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${customer.fullName}${if (customer.phone.isNotBlank()) " • ${customer.phone}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = tr(
                        "Choose your billing system once before completing setup. No option is pre-selected.",
                        "সেটআপ সম্পন্ন করার আগে আপনার পছন্দের বিলিং পদ্ধতি নির্বাচন করুন।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (onVerifyAdminPin != null && onAdminPinVerified != null) {
            item {
                MessCard(
                    containerColor = if (registerAsAdmin) EmeraldBg else MaterialTheme.colorScheme.surface,
                    borderColor = if (registerAsAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.testTag("register_as_admin_toggle_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AdminPanelSettings,
                                contentDescription = null,
                                tint = if (registerAsAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("Register as Admin", "অ্যাডমিন হিসেবে নিবন্ধন করুন", isBangla),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = tr(
                                        "Requires Owner-provided Admin Registration PIN",
                                        "মালিক প্রদত্ত অ্যাডমিন রেজিস্ট্রেশন পিন প্রয়োজন",
                                        isBangla
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = registerAsAdmin,
                            enabled = !isSubmitting && !isVerifyingPin,
                            colors = messSwitchColors(),
                            onCheckedChange = { checked ->
                                registerAsAdmin = checked
                                adminPinError = null
                                if (!checked) adminPinInput = ""
                            },
                            modifier = Modifier.testTag("register_as_admin_switch")
                        )
                    }
                }
            }
        }

        if (registerAsAdmin && onVerifyAdminPin != null && onAdminPinVerified != null) {
            item {
                MessCard(
                    borderColor = if (adminPinError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                    modifier = Modifier.testTag("admin_pin_verification_card")
                ) {
                    Text(
                        text = tr("Enter Admin Registration PIN", "অ্যাডমিন রেজিস্ট্রেশন পিন লিখুন", isBangla),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "Enter the numeric PIN configured by the Mess Owner to continue to Admin profile setup.",
                            "অ্যাডমিন প্রোফাইল সেটআপে যেতে মেস মালিকের দেওয়া পিন নম্বর লিখুন।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = adminPinInput,
                        onValueChange = { input ->
                            adminPinInput = input.filter { it.isDigit() }.take(12)
                            adminPinError = null
                        },
                        enabled = !isVerifyingPin,
                        label = { Text(tr("Admin PIN", "অ্যাডমিন পিন", isBangla)) },
                        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(
                                onClick = { showPinText = !showPinText },
                                modifier = Modifier.testTag("admin_pin_visibility_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showPinText) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPinText) {
                                        tr("Hide PIN", "পিন লুকান", isBangla)
                                    } else {
                                        tr("Show PIN", "পিন দেখান", isBangla)
                                    }
                                )
                            }
                        },
                        visualTransformation = if (showPinText) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_registration_pin_input")
                    )

                    if (adminPinError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = adminPinError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("admin_pin_error_text")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            val clean = adminPinInput.trim()
                            if (clean.length < 4) {
                                adminPinError = tr(
                                    "Enter a valid numeric PIN (at least 4 digits).",
                                    "সঠিক পিন নম্বর লিখুন (কমপক্ষে ৪ সংখ্যা)।",
                                    isBangla
                                )
                                return@Button
                            }
                            isVerifyingPin = true
                            adminPinError = null
                            onVerifyAdminPin(clean) { result ->
                                isVerifyingPin = false
                                result.onSuccess { matched ->
                                    if (matched) {
                                        adminPinError = null
                                        onAdminPinVerified()
                                    } else {
                                        adminPinError = tr(
                                            "Incorrect PIN. Please try again or turn off Register as Admin to continue as a customer.",
                                            "ভুল পিন। আবার চেষ্টা করুন অথবা সাধারণ সদস্য হিসেবে নিবন্ধন করতে সুইচটি বন্ধ করুন।",
                                            isBangla
                                        )
                                    }
                                }.onFailure { err ->
                                    adminPinError = err.localizedMessage?.takeIf { it.isNotBlank() }
                                        ?: tr(
                                            "Unable to verify PIN right now. Please try again.",
                                            "এই মুহূর্তে পিন যাচাই করা যায়নি। আবার চেষ্টা করুন।",
                                            isBangla
                                        )
                                }
                            }
                        },
                        enabled = !isVerifyingPin && adminPinInput.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("verify_admin_pin_button")
                    ) {
                        if (isVerifyingPin) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(tr("Verifying...", "যাচাই হচ্ছে...", isBangla))
                        } else {
                            Text(tr("Verify PIN & Continue", "পিন যাচাই করে এগিয়ে যান", isBangla))
                        }
                    }
                }
            }
        } else {
        item {
            val isMonthlySelected = selectedType == BillingType.MONTHLY_PACKAGE.key
            MessCard(
                onClick = { if (!isSubmitting) selectedType = BillingType.MONTHLY_PACKAGE.key },
                containerColor = if (isMonthlySelected) EmeraldBg else MaterialTheme.colorScheme.surface,
                borderColor = if (isMonthlySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.testTag("billing_type_option_monthly")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    RadioButton(
                        selected = isMonthlySelected,
                        onClick = if (!isSubmitting) {
                            { selectedType = BillingType.MONTHLY_PACKAGE.key }
                        } else null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = MessLabels.billingType(BillingType.MONTHLY_PACKAGE, isBangla),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isMonthlySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = tr(
                                "Eat meals under a fixed monthly package with daily accrual and absence adjustments.",
                                "নির্দিষ্ট মাসিক প্যাকেজ অনুযায়ী খাবার গ্রহণ করুন।",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (activePackages.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                activePackages.forEach { pkg ->
                                    val pkgTitle = if (isBangla) pkg.nameBn.ifBlank { pkg.name } else pkg.name
                                    Text(
                                        text = "• $pkgTitle — ${BillingCalculator.formatBdt(pkg.pricePoisha)}/${tr("month", "মাস", isBangla)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "• 2 Meals — ৳3,200/${tr("month", "মাস", isBangla)}\n• 3 Meals — ৳3,800/${tr("month", "মাস", isBangla)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        item {
            val isDailySelected = selectedType == BillingType.DAILY_ITEMIZED.key
            MessCard(
                onClick = { if (!isSubmitting) selectedType = BillingType.DAILY_ITEMIZED.key },
                containerColor = if (isDailySelected) EmeraldBg else MaterialTheme.colorScheme.surface,
                borderColor = if (isDailySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.testTag("billing_type_option_daily")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    RadioButton(
                        selected = isDailySelected,
                        onClick = if (!isSubmitting) {
                            { selectedType = BillingType.DAILY_ITEMIZED.key }
                        } else null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = MessLabels.billingType(BillingType.DAILY_ITEMIZED, isBangla),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDailySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = tr(
                                "Record each meal or food item you eat every day and pay only for what you ordered at month end.",
                                "প্রতিদিন যে খাবার খাবেন, সেই খাবারের বিল লিখে রাখুন। মাস শেষে মোট বিল পরিশোধ করুন।",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tr(
                                "No fixed monthly package fee • Pay per food item recorded",
                                "কোনো নির্দিষ্ট মাসিক প্যাকেজ নেই • প্রতিদিনের খাবারের দাম অনুযায়ী বিল",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item {
            val chosen = BillingType.fromRaw(selectedType)
            Button(
                onClick = { if (chosen != null && !isSubmitting) onSelectBillingType(chosen) },
                enabled = !isSubmitting && chosen != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("billing_type_continue_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(tr("Continue", "পরবর্তী ধাপ", isBangla))
                }
            }
        }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                enabled = !isSubmitting,
                colors = messDangerOutlinedButtonColors(),
                border = messDangerOutlinedBorder(!isSubmitting),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("billing_type_sign_out_button")
            ) {
                Text(tr("Sign Out", "সাইন আউট", isBangla))
            }
        }
    }
}

@Composable
fun CustomerFirstTimeAdvanceScreen(
    customer: CustomerProfile,
    packages: List<MealPackage>,
    isBangla: Boolean,
    isSubmitting: Boolean,
    uploadProgress: Float? = null,
    uploadError: String? = null,
    onClearUploadError: () -> Unit = {},
    isResubmission: Boolean = false,
    initialDepositPoisha: Long = 0L,
    initialMealStartDate: String = "",
    initialPaymentMethod: String = "cash",
    rejectionReason: String? = null,
    selectedBillingTypeOverride: BillingType? = null,
    onBackToPackageSelection: (() -> Unit)? = null,
    onCancelResubmission: (() -> Unit)? = null,
    onSubmitResubmission: ((BillingType, MealPackage?, Long, String, String, String?, Uri?) -> Unit)? = null,
    onSubmitAdvanceSetup: (MealPackage?, Long, String, String, String?, Uri) -> Unit,
    onSignOut: () -> Unit,
    paymentAccounts: PaymentAccountsConfig = PaymentAccountsConfig()
) {
    // Allow returning cleanly to Package Selection (or cancelling resubmission) on Android system Back
    BackHandler(enabled = true) {
        if (!isSubmitting) {
            when {
                isResubmission && onCancelResubmission != null -> onCancelResubmission()
                onBackToPackageSelection != null -> onBackToPackageSelection()
            }
        }
    }

    var chosenBillingTypeKey by rememberSaveable(customer.id, isResubmission, selectedBillingTypeOverride?.key) {
        mutableStateOf((selectedBillingTypeOverride ?: customer.effectiveBillingType()).key)
    }
    val effectiveBillingType = BillingType.fromRaw(chosenBillingTypeKey)
        ?: selectedBillingTypeOverride
        ?: customer.effectiveBillingType()
    val isDailyItemized = effectiveBillingType == BillingType.DAILY_ITEMIZED
    val packageOptions = remember(packages) {
        packages
            .filter { it.active && it.pricePoisha > 0L }
            .sortedWith(
                compareBy<MealPackage> { it.mealsPerDay }
                    .thenBy { it.pricePoisha }
                    .thenBy { it.name }
            )
    }

    val hasExistingPhoto = !customer.profileImageUrl.isNullOrBlank()
    var selectedPhotoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var selectedPackageId by rememberSaveable(customer.id, isResubmission) {
        mutableStateOf(if (isResubmission) customer.packageId.takeIf { it.isNotBlank() } else null)
    }
    var amountStr by rememberSaveable(customer.id, isResubmission) {
        mutableStateOf(
            if (isResubmission && initialDepositPoisha >= 100L) {
                val taka = initialDepositPoisha / 100L
                val rem = initialDepositPoisha % 100L
                if (rem == 0L) taka.toString() else "${taka}.${rem.toString().padStart(2, '0')}"
            } else ""
        )
    }
    var mealStartingDate by rememberSaveable(customer.id, isResubmission) {
        mutableStateOf(
            if (isResubmission && BillingCalculator.isValidIsoDate(initialMealStartDate)) {
                initialMealStartDate
            } else {
                BillingCalculator.todayDate()
            }
        )
    }
    var paymentMethod by rememberSaveable(customer.id, isResubmission) {
        mutableStateOf(if (isResubmission && initialPaymentMethod.isNotBlank()) initialPaymentMethod else "cash")
    }
    var txRef by rememberSaveable { mutableStateOf("") }
    var showSenderError by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showPaymentAccountsDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            validationError = null
            onClearUploadError()
        }
    }

    val selectedPackage = packageOptions.firstOrNull { it.id == selectedPackageId }
    val parsedPoisha = BillingCalculator.takaToPoisha(amountStr) ?: 0L

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val backAction: (() -> Unit)? = onBackToPackageSelection ?: if (isResubmission) onCancelResubmission else null
        if (backAction != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (!isSubmitting) backAction() },
                        enabled = !isSubmitting,
                        modifier = Modifier.testTag("deposit_back_to_package_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = tr("Back to Package Selection", "প্যাকেজ নির্বাচনে ফিরে যান", isBangla)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tr("Back to Package Selection", "প্যাকেজ নির্বাচনে ফিরে যান", isBangla),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (isResubmission) {
            item {
                MessCard(
                    containerColor = DangerLight,
                    borderColor = SemanticDanger.copy(alpha = 0.65f),
                    modifier = Modifier.testTag("resubmit_rejection_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReportProblem,
                            contentDescription = null,
                            tint = SemanticDanger,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = tr("Previous Deposit Request Rejected", "পূর্ববর্তী জামানতের আবেদন প্রত্যাখ্যাত", isBangla),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SemanticDanger
                        )
                    }
                    if (!rejectionReason.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${tr("Reason", "কারণ", isBangla)}: $rejectionReason",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "Update your details below and submit a new Security Deposit request for Admin review.",
                            "নিচের তথ্য সংশোধন করে অ্যাডমিনের পর্যালোচনার জন্য পুনরায় জামানতের আবেদন পাঠান।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            MessCard(
                containerColor = SurfaceSecondary,
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(EmeraldLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Payments,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (isResubmission) {
                                tr("Re-Submit Security Deposit", "পুনরায় জামানত আবেদন", isBangla)
                            } else if (isDailyItemized) {
                                tr("Profile & Security Deposit Setup", "প্রোফাইল ও জামানত সেটআপ", isBangla)
                            } else {
                                tr("Membership & Deposit Setup", "প্যাকেজ ও জামানত সেটআপ", isBangla)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${customer.fullName}${if (customer.phone.isNotBlank()) " • ${customer.phone}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isDailyItemized) {
                        tr(
                            "Upload your profile photo, enter your refundable Security Deposit / জামানত (BDT), and pick your Daily Bill starting date.",
                            "আপনার প্রোফাইল ছবি আপলোড করুন, ফেরতযোগ্য জামানত (৳) এবং দৈনিক বিল শুরুর তারিখ দিন।",
                            isBangla
                        )
                    } else {
                        tr(
                            "Upload your profile photo, select your daily meal package, enter your refundable Security Deposit / জামানত (BDT), and pick your meal starting date.",
                            "আপনার প্রোফাইল ছবি আপলোড করুন, দৈনিক খাবার প্যাকেজ নির্বাচন করুন, ফেরতযোগ্য জামানত (৳) এবং খাবার শুরুর তারিখ দিন।",
                            isBangla
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (isResubmission) {
            item {
                MessCard {
                    Text(
                        text = tr("Billing System", "বিলিং সিস্টেম", isBangla),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(BillingType.MONTHLY_PACKAGE, BillingType.DAILY_ITEMIZED)) { bt ->
                            FilterChip(
                                selected = effectiveBillingType == bt,
                                onClick = {
                                    if (!isSubmitting) {
                                        chosenBillingTypeKey = bt.key
                                        validationError = null
                                    }
                                },
                                label = { Text(MessLabels.billingType(bt, isBangla)) },
                                colors = messFilterChipColors(),
                                border = messFilterChipBorder(enabled = !isSubmitting, selected = effectiveBillingType == bt),
                                modifier = Modifier.testTag("resubmit_billing_type_${bt.key}")
                            )
                        }
                    }
                }
            }
        }

        item {
            MessCard(
                borderColor = if (selectedPhotoUri == null && validationError != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.outline
                }
            ) {
                Text(
                    text = tr("1. Profile Picture *", "১. প্রোফাইল ছবি *", isBangla),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tr(
                        "Required so mess management can identify you easily.",
                        "মেস পরিচালনার সুবিধার্থে আপনার একটি স্পষ্ট ছবি আপলোড করা বাধ্যতামূলক।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (selectedPhotoUri != null || (isResubmission && hasExistingPhoto)) {
                        CustomerAvatar(
                            name = customer.fullName,
                            imageUrl = selectedPhotoUri?.toString() ?: customer.profileImageUrl,
                            size = 88.dp,
                            modifier = Modifier.testTag("setup_photo_preview")
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(CircleShape)
                                .background(EmeraldBg)
                                .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), CircleShape)
                                .testTag("setup_photo_placeholder"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = tr("Profile photo required", "প্রোফাইল ছবি প্রয়োজন", isBangla),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("setup_choose_photo_button")
                        ) {
                            Text(
                                if (selectedPhotoUri == null) {
                                    tr("Choose Photo", "ছবি নির্বাচন করুন", isBangla)
                                } else {
                                    tr("Change Photo", "ছবি পরিবর্তন করুন", isBangla)
                                }
                            )
                        }
                        if (selectedPhotoUri != null) {
                            OutlinedButton(
                                onClick = {
                                    selectedPhotoUri = null
                                    validationError = null
                                    onClearUploadError()
                                },
                                enabled = !isSubmitting,
                                colors = messDangerOutlinedButtonColors(),
                                border = messDangerOutlinedBorder(!isSubmitting),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("setup_remove_photo_button")
                            ) {
                                Text(tr("Remove Photo", "ছবি সরান", isBangla))
                            }
                        }
                    }
                }
                if (isSubmitting && uploadProgress != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { uploadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val pct = (uploadProgress.coerceIn(0f, 1f) * 100).toInt()
                    Text(
                        text = if (pct >= 98) {
                            tr("Saving profile & setup...", "তথ্য সংরক্ষণ হচ্ছে...", isBangla)
                        } else {
                            tr("Uploading profile photo... $pct%", "প্রোফাইল ছবি আপলোড হচ্ছে... $pct%", isBangla)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (!isDailyItemized) {
            item {
                MessCard {
                    Text(
                        text = tr("2. Select Meal Package *", "২. খাবার প্যাকেজ নির্বাচন করুন *", isBangla),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "Monthly rate is billed daily based on your active days.",
                            "সক্রিয় দিনের ওপর ভিত্তি করে দৈনিক হিসাব অনুযায়ী বিল হবে।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (packageOptions.isEmpty()) {
                        EmptyStateCard(
                            title = tr(
                                "No active meal packages available",
                                "কোনো সক্রিয় খাবার প্যাকেজ পাওয়া যায়নি",
                                isBangla
                            ),
                            subtitle = tr(
                                "No active meal packages are currently available. Please contact the Mess Owner or Admin to configure packages before completing setup.",
                                "বর্তমানে কোনো সক্রিয় খাবার প্যাকেজ নেই। সেটআপ সম্পন্ন করার আগে অনুগ্রহ করে মেস মালিক বা অ্যাডমিনের সাথে যোগাযোগ করুন।",
                                isBangla
                            )
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            packageOptions.forEach { pkg ->
                                val isSelected = selectedPackageId == pkg.id
                                val dailyRatePoisha = BillingCalculator.calculateCumulativePackagePoisha(pkg.pricePoisha, 1, 30)
                                val includedLabel = pkg.includedMeals.joinToString(" + ") { MessLabels.mealType(it, isBangla) }
                                MessCard(
                                    onClick = {
                                        if (!isSubmitting) {
                                            selectedPackageId = pkg.id
                                            validationError = null
                                        }
                                    },
                                    containerColor = if (isSelected) EmeraldBg else MaterialTheme.colorScheme.surface,
                                    borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.testTag("setup_package_${pkg.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = if (!isSubmitting) {
                                                {
                                                    selectedPackageId = pkg.id
                                                    validationError = null
                                                }
                                            } else null
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isBangla) pkg.nameBn else pkg.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${pkg.mealsPerDay} ${tr("meals/day", "বেলা/দিন", isBangla)}${if (includedLabel.isNotBlank()) " • $includedLabel" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (!pkg.description.isNullOrBlank()) {
                                                Text(
                                                    text = pkg.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = "${BillingCalculator.formatBdt(dailyRatePoisha)}/${tr("day", "দিন", isBangla)} (${tr("÷ 30 days", "÷ ৩০ দিন", isBangla)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = BillingCalculator.formatBdt(pkg.pricePoisha),
                                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = tr("per month", "প্রতি মাস", isBangla),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

        item {
            MessCard {
                Text(
                    text = if (isDailyItemized) {
                        tr("2. Security Deposit & Starting Date", "২. জামানত ও শুরুর তারিখ", isBangla)
                    } else {
                        tr("3. Security Deposit & Meal Start Date", "৩. জামানত ও খাবার শুরুর তারিখ", isBangla)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { input ->
                        amountStr = input.filter { ch -> ch.isDigit() || ch == '.' }
                        validationError = null
                    },
                    enabled = !isSubmitting,
                    label = { Text(tr("Security Deposit / জামানত (BDT / ৳)", "জামানতের পরিমাণ (টাকা / ৳)", isBangla)) },
                    placeholder = { Text(tr("e.g. 2000", "যেমন ২০০০", isBangla)) },
                    prefix = { Text("৳ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("initial_advance_amount_input")
                )
                if (parsedPoisha >= 100L) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${tr("Security Deposit", "জামানত", isBangla)}: ${BillingCalculator.formatBdt(parsedPoisha)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                IsoDatePickerField(
                    label = if (isDailyItemized) {
                        tr("Starting Date", "শুরুর তারিখ", isBangla)
                    } else {
                        tr("Meal Starting Date", "খাবার শুরুর তারিখ", isBangla)
                    },
                    value = mealStartingDate,
                    onDateSelected = {
                        mealStartingDate = it
                        validationError = null
                    },
                    enabled = !isSubmitting,
                    isBangla = isBangla,
                    testTagPrefix = "initial_meal_start_date"
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = tr("Payment Method", "পেমেন্টের মাধ্যম", isBangla),
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("cash", "bkash", "nagad", "rocket", "bank_transfer")) { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = {
                                if (!isSubmitting && paymentMethod != m) {
                                    paymentMethod = m
                                    showSenderError = false
                                    validationError = null
                                    if (m == "cash") txRef = ""
                                }
                            },
                            label = { Text(MessLabels.paymentMethod(m, isBangla)) },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = !isSubmitting, selected = paymentMethod == m),
                            modifier = Modifier.testTag("deposit_payment_method_$m")
                        )
                    }
                }

                if (MessLabels.paymentSenderSpec(paymentMethod).requiresSender) {
                    Spacer(modifier = Modifier.height(10.dp))
                    PaymentSenderInputField(
                        method = paymentMethod,
                        value = txRef,
                        onValueChange = {
                            txRef = it
                            showSenderError = false
                            validationError = null
                        },
                        isBangla = isBangla,
                        showValidationError = showSenderError,
                        testTagPrefix = "deposit_payment_sender"
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                PaymentNumbersCompactCard(
                    paymentAccounts = paymentAccounts,
                    isBangla = isBangla,
                    onClick = { showPaymentAccountsDialog = true },
                    cardTestTag = "deposit_payment_numbers_card",
                    buttonTestTag = "deposit_open_payment_numbers_button"
                )

                val displayError = validationError ?: uploadError
                if (displayError != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("initial_advance_error_text")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val photoUri = selectedPhotoUri
                        val amountPoisha = BillingCalculator.takaToPoisha(amountStr)
                        onClearUploadError()
                        when {
                            photoUri == null && !(isResubmission && hasExistingPhoto) -> {
                                validationError = tr(
                                    "Please upload a profile picture before submitting.",
                                    "জমা দেওয়ার আগে অনুগ্রহ করে একটি প্রোফাইল ছবি আপলোড করুন।",
                                    isBangla
                                )
                            }
                            !isDailyItemized && packageOptions.isEmpty() -> {
                                validationError = tr(
                                    "No active meal packages are available. Please contact the Mess Owner or Admin.",
                                    "কোনো সক্রিয় খাবার প্যাকেজ পাওয়া যায়নি। অনুগ্রহ করে অ্যাডমিনের সাথে যোগাযোগ করুন।",
                                    isBangla
                                )
                            }
                            !isDailyItemized && selectedPackage == null -> {
                                validationError = tr(
                                    "Please select a meal package before submitting.",
                                    "জমা দেওয়ার আগে অনুগ্রহ করে একটি খাবার প্যাকেজ নির্বাচন করুন।",
                                    isBangla
                                )
                            }
                            amountPoisha == null || amountPoisha < 100L -> {
                                validationError = tr(
                                    "Please enter a valid security deposit amount of at least ৳1.",
                                    "অনুগ্রহ করে কমপক্ষে ৳১ বা তার বেশি সঠিক জামানতের পরিমাণ দিন।",
                                    isBangla
                                )
                            }
                            amountPoisha > 100_000_000L -> {
                                validationError = tr(
                                    "Security deposit exceeds the allowed maximum.",
                                    "জামানতের পরিমাণ অনুমোদিত সীমার চেয়ে বেশি।",
                                    isBangla
                                )
                            }
                            !BillingCalculator.isValidIsoDate(mealStartingDate) -> {
                                validationError = tr(
                                    "Please select a valid starting date.",
                                    "অনুগ্রহ করে শুরুর সঠিক তারিখ নির্বাচন করুন।",
                                    isBangla
                                )
                            }
                            !MessLabels.isValidPaymentSender(paymentMethod, txRef) -> {
                                showSenderError = true
                                val spec = MessLabels.paymentSenderSpec(paymentMethod)
                                validationError = if (isBangla) spec.validationErrorBn else spec.validationErrorEn
                            }
                            isResubmission && onSubmitResubmission != null -> {
                                validationError = null
                                onSubmitResubmission(
                                    effectiveBillingType,
                                    if (isDailyItemized) null else selectedPackage,
                                    amountPoisha,
                                    mealStartingDate,
                                    paymentMethod,
                                    if (paymentMethod == "cash") null else txRef.trim().takeIf { it.isNotEmpty() },
                                    photoUri
                                )
                            }
                            photoUri != null -> {
                                validationError = null
                                onSubmitAdvanceSetup(
                                    if (isDailyItemized) null else selectedPackage,
                                    amountPoisha,
                                    mealStartingDate,
                                    paymentMethod,
                                    if (paymentMethod == "cash") null else txRef.trim().takeIf { it.isNotEmpty() },
                                    photoUri
                                )
                            }
                        }
                    },
                    enabled = !isSubmitting && (isDailyItemized || packageOptions.isNotEmpty()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("initial_advance_submit_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val pctText = uploadProgress?.let { " ${(it.coerceIn(0f, 1f) * 100).toInt()}%" } ?: ""
                        Text(tr("Saving$pctText...", "সংরক্ষণ হচ্ছে$pctText...", isBangla))
                    } else if (uploadError != null) {
                        Text(tr("Retry Submit", "পুনরায় চেষ্টা করুন", isBangla))
                    } else if (isResubmission) {
                        Text(tr("Re-Submit Security Deposit", "পুনরায় জামানত জমা দিন", isBangla))
                    } else if (isDailyItemized) {
                        Text(tr("Submit Profile & Security Deposit", "প্রোফাইল ও জামানত জমা দিন", isBangla))
                    } else {
                        Text(tr("Submit Package & Security Deposit", "প্যাকেজ ও জামানত জমা দিন", isBangla))
                    }
                }
            }
        }

        val secondaryBackAction: (() -> Unit)? = if (isResubmission && onCancelResubmission != null) {
            onCancelResubmission
        } else {
            onBackToPackageSelection
        }
        if (secondaryBackAction != null) {
            item {
                OutlinedButton(
                    onClick = secondaryBackAction,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("deposit_back_to_package_button")
                ) {
                    Text(tr("Back to Package Selection", "প্যাকেজ নির্বাচনে ফিরে যান", isBangla))
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                enabled = !isSubmitting,
                colors = messDangerOutlinedButtonColors(),
                border = messDangerOutlinedBorder(!isSubmitting),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("initial_advance_sign_out_button")
            ) {
                Text(tr("Sign Out", "সাইন আউট", isBangla))
            }
        }
    }

    if (showPaymentAccountsDialog) {
        CustomerPaymentAccountsDialog(
            paymentAccounts = paymentAccounts,
            isBangla = isBangla,
            onDismiss = { showPaymentAccountsDialog = false }
        )
    }
}

@Composable
fun PaymentNumbersCompactCard(
    paymentAccounts: PaymentAccountsConfig,
    isBangla: Boolean,
    onClick: () -> Unit,
    cardTestTag: String = "customer_payment_numbers_card",
    buttonTestTag: String = "open_payment_numbers_button"
) {
    MessCard(
        onClick = onClick,
        modifier = Modifier.testTag(cardTestTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = tr("Payment Numbers", "টাকা পাঠানোর নম্বর", isBangla),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (paymentAccounts.hasAnyConfigured()) {
                            tr(
                                "Tap to view & copy bKash, Nagad, Rocket or Bank info",
                                "bKash, Nagad, Rocket বা ব্যাংক তথ্য দেখতে ট্যাপ করুন",
                                isBangla
                            )
                        } else {
                            tr(
                                "View payment receive numbers (read-only)",
                                "পেমেন্ট নম্বর দেখুন (শুধু দেখার জন্য)",
                                isBangla
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(
                onClick = onClick,
                modifier = Modifier.testTag(buttonTestTag)
            ) {
                Text(tr("View", "দেখুন", isBangla))
            }
        }
    }
}

@Composable
fun SecurityDepositSummaryCard(
    customer: CustomerProfile,
    securityDeposit: SecurityDeposit?,
    refunds: List<RefundRecord> = emptyList(),
    depositPayments: List<PaymentRecord> = emptyList(),
    isBangla: Boolean,
    onAddDepositClick: (() -> Unit)? = null
) {
    val originalDeposit = securityDeposit?.originalAmountPoisha ?: customer.effectiveSecurityDepositPoisha()
    val refundedAmount = securityDeposit?.refundedAmountPoisha ?: customer.securityDepositRefundedPoisha
    val remainingHeld = securityDeposit?.remainingAmountPoisha ?: customer.effectiveRemainingDepositPoisha()
    val depositStatus = securityDeposit?.status ?: customer.securityDepositStatus.ifBlank { "held" }
    val depositDate = securityDeposit?.depositDate?.ifBlank { null }
        ?: customer.securityDepositDate.ifBlank { customer.joiningDate }
    val startDate = customer.mealStartingDate.ifBlank { customer.joiningDate }
    val refundDate = securityDeposit?.refundDate?.ifBlank { null } ?: customer.securityDepositRefundDate

    MessCard(containerColor = EmeraldBg) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("Security Deposit / জামানত", "জামানত (Security Deposit)", isBangla),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            StatusBadge(status = depositStatus, isBangla = isBangla)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = tr(
                "Lifetime refundable deposit • kept separate from monthly billing",
                "আজীবন ফেরতযোগ্য জামানত • মাসিক বিল থেকে সম্পূর্ণ আলাদা",
                isBangla
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        DepositDetailRow(
            label = tr("Original Deposit", "মূল জামানত", isBangla),
            value = BillingCalculator.formatBdt(originalDeposit),
            valueColor = MaterialTheme.colorScheme.primary,
            bold = true
        )
        DepositDetailRow(
            label = tr("Deposit Date", "জমার তারিখ", isBangla),
            value = BillingCalculator.formatDisplayDate(depositDate)
        )
        DepositDetailRow(
            label = if (customer.isDailyItemized()) {
                tr("Starting Date", "শুরুর তারিখ", isBangla)
            } else {
                tr("Meal Starting Date", "খাবার শুরুর তারিখ", isBangla)
            },
            value = BillingCalculator.formatDisplayDate(startDate)
        )
        if (refundedAmount > 0L) {
            DepositDetailRow(
                label = tr("Refunded Amount", "ফেরতকৃত পরিমাণ", isBangla),
                value = BillingCalculator.formatBdt(refundedAmount),
                valueColor = SemanticSuccess
            )
            if (refundDate.isNotBlank()) {
                DepositDetailRow(
                    label = tr("Refund Date", "ফেরতের তারিখ", isBangla),
                    value = BillingCalculator.formatDisplayDate(refundDate)
                )
            }
        }
        DepositDetailRow(
            label = tr("Remaining Held", "বর্তমানে সংরক্ষিত", isBangla),
            value = BillingCalculator.formatBdt(remainingHeld),
            valueColor = if (remainingHeld > 0L) MaterialTheme.colorScheme.primary else SemanticSuccess,
            bold = true
        )
        val sortedDepositPayments = remember(depositPayments) {
            depositPayments.sortedWith(
                compareByDescending<PaymentRecord> { it.paymentDate }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
            )
        }
        if (sortedDepositPayments.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = tr("Deposit History", "জামানতের ইতিহাস", isBangla),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sortedDepositPayments.forEach { pay ->
                    val senderText = pay.senderAccount?.takeIf { it.isNotBlank() }
                        ?: pay.senderNumber?.takeIf { it.isNotBlank() }
                        ?: pay.transactionRef?.takeIf { it.isNotBlank() }
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("deposit_history_item_${pay.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${BillingCalculator.formatBdt(pay.amountPoisha)} · ${MessLabels.paymentMethod(pay.paymentMethod, isBangla)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = buildString {
                                        append(BillingCalculator.formatDisplayDate(pay.paymentDate))
                                        if (!senderText.isNullOrBlank()) {
                                            append(" · ")
                                            append(senderText)
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!pay.notes.isNullOrBlank()) {
                                    Text(
                                        text = pay.notes,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusBadge(status = pay.status, isBangla = isBangla)
                        }
                    }
                }
            }
        }
        val depositRefunds = refunds.filter { it.refundType == "security_deposit" }
        if (depositRefunds.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = tr("Refund History", "ফেরতের ইতিহাস", isBangla),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            depositRefunds.forEach { ref ->
                Text(
                    text = "• ${BillingCalculator.formatDisplayDate(ref.refundDate)}: ${BillingCalculator.formatBdt(ref.amountPoisha)} (${MessLabels.paymentMethod(ref.refundMethod, isBangla)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (onAddDepositClick != null && customer.status == "active") {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onAddDepositClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_security_deposit_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(tr("Add Deposit", "জামানত যোগ করুন", isBangla))
            }
        }
    }
}

@Composable
fun AddSecurityDepositDialog(
    customerName: String,
    currentTotalDepositPoisha: Long,
    isBangla: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (amountPoisha: Long, paymentMethod: String, senderOrAccount: String?, paymentDate: String, notes: String?) -> Unit
) {
    var amountStr by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("cash") }
    var senderOrAccount by remember { mutableStateOf("") }
    var paymentDate by remember { mutableStateOf(BillingCalculator.todayDate()) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showSenderError by remember { mutableStateOf(false) }

    val methods = listOf("cash", "bkash", "nagad", "rocket", "bank_transfer")

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(tr("Add Security Deposit", "অতিরিক্ত জামানত যোগ করুন", isBangla))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = tr(
                        "$customerName • Current Deposit: ${BillingCalculator.formatBdt(currentTotalDepositPoisha)}",
                        "$customerName • বর্তমান জামানত: ${BillingCalculator.formatBdt(currentTotalDepositPoisha)}",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = {
                        amountStr = it
                        errorMsg = null
                    },
                    label = { Text(tr("Deposit Amount (BDT)", "জামানতের পরিমাণ (৳)", isBangla)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_deposit_amount_input")
                )
                IsoDatePickerField(
                    label = tr("Deposit Date", "জমার তারিখ", isBangla),
                    value = paymentDate,
                    onDateSelected = {
                        paymentDate = it
                        errorMsg = null
                    },
                    enabled = !isSubmitting,
                    isBangla = isBangla,
                    testTagPrefix = "add_deposit_date"
                )
                Text(
                    text = tr("Payment Method", "পেমেন্ট পদ্ধতি", isBangla),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(methods) { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = {
                                paymentMethod = method
                                showSenderError = false
                                errorMsg = null
                            },
                            label = { Text(MessLabels.paymentMethod(method, isBangla)) },
                            colors = messFilterChipColors(
                                selectedContainerColor = InfoLight,
                                selectedContentColor = SecondaryCyan
                            ),
                            border = messFilterChipBorder(
                                enabled = true,
                                selected = paymentMethod == method,
                                selectedBorderColor = SecondaryCyan
                            ),
                            modifier = Modifier.testTag("add_deposit_method_$method")
                        )
                    }
                }
                if (MessLabels.paymentSenderSpec(paymentMethod).requiresSender) {
                    PaymentSenderInputField(
                        method = paymentMethod,
                        value = senderOrAccount,
                        onValueChange = {
                            senderOrAccount = it
                            showSenderError = false
                            errorMsg = null
                        },
                        isBangla = isBangla,
                        showValidationError = showSenderError,
                        testTagPrefix = "add_deposit_sender"
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(tr("Note (optional)", "নোট (ঐচ্ছিক)", isBangla)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountPoisha = BillingCalculator.takaToPoisha(amountStr)
                    when {
                        amountPoisha == null || amountPoisha < 100L -> {
                            errorMsg = tr("Enter a valid amount of at least ৳1.", "কমপক্ষে ৳১ বা তার বেশি পরিমাণ দিন।", isBangla)
                        }
                        !BillingCalculator.isValidIsoDate(paymentDate) -> {
                            errorMsg = tr("Select a valid date.", "সঠিক তারিখ নির্বাচন করুন।", isBangla)
                        }
                        !MessLabels.isValidPaymentSender(paymentMethod, senderOrAccount) -> {
                            showSenderError = true
                            val spec = MessLabels.paymentSenderSpec(paymentMethod)
                            errorMsg = if (isBangla) spec.validationErrorBn else spec.validationErrorEn
                        }
                        else -> {
                            onSubmit(
                                amountPoisha,
                                paymentMethod,
                                if (paymentMethod == "cash") null else senderOrAccount.trim().takeIf { it.isNotEmpty() },
                                paymentDate,
                                notes.trim().takeIf { it.isNotEmpty() }
                            )
                        }
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("add_deposit_confirm_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(tr("Submit", "জমা দিন", isBangla))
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

@Composable
private fun DepositDetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@Composable
fun CustomerPendingScreen(
    data: CustomerDashboardData,
    customer: CustomerProfile,
    isBangla: Boolean,
    isSubmitting: Boolean,
    onUpdateContact: (String, String, () -> Unit) -> Unit,
    onChangePhoneNumber: ((String, String, () -> Unit) -> Unit)? = null,
    onRequestPhoneChange: ((String, () -> Unit) -> Unit)? = null,
    onToggleLanguage: (Boolean) -> Unit = {},
    onSignOut: () -> Unit
) {
    val authUser = remember { Firebase.auth.currentUser }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val registeredLoginPhone = remember(authUser) { PhoneUtils.extractPhoneFromInternalEmail(authUser?.email) }
    val isPhonePasswordAccount = registeredLoginPhone != null

    var fullName by remember(customer.fullName) { mutableStateOf(customer.fullName) }
    var phone by remember(customer.phone, registeredLoginPhone) {
        mutableStateOf(customer.phone.ifBlank { registeredLoginPhone ?: "" })
    }
    var contactValidationError by remember { mutableStateOf<String?>(null) }
    var showChangePhoneDialog by remember { mutableStateOf(false) }
    var showPaymentAccountsDialog by remember { mutableStateOf(false) }
    val pendingProfileRequest = remember(data.nameChangeRequests) {
        data.nameChangeRequests.firstOrNull { it.status.equals("pending", ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            MessCard(
                containerColor = WarningLight,
                borderColor = SemanticWarning.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        CustomerAvatar(
                            name = customer.fullName,
                            imageUrl = customer.profileImageUrl,
                            size = 48.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = tr("Account Pending Approval", "অ্যাকাউন্ট অনুমোদনের অপেক্ষায়", isBangla),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = tr(
                                    "Your registration is received",
                                    "আপনার নিবন্ধন গ্রহণ করা হয়েছে",
                                    isBangla
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            customer.displayCustomerCode()?.let { userCode ->
                                Text(
                                    text = "${tr("User ID", "ইউজার আইডি", isBangla)}: $userCode",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = SecondaryCyan,
                                    modifier = Modifier.testTag("pending_user_id_text")
                                )
                            }
                        }
                    }
                    StatusBadge(status = customer.status, isBangla = isBangla)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (customer.isDailyItemized()) {
                        tr(
                            "The Mess Owner / Admin will review your profile and approve your Daily Bill System membership before your dashboard is activated.",
                            "মেস মালিক বা অ্যাডমিন আপনার তথ্য যাচাই করে দৈনিক বিল সিস্টেমে সদস্যপদ অনুমোদন করলে আপনার ড্যাশবোর্ড চালু হবে।",
                            isBangla
                        )
                    } else {
                        tr(
                            "The Mess Owner / Admin will review your profile, approve your membership, and assign your monthly meal package before your billing dashboard is activated.",
                            "মেস মালিক বা অ্যাডমিন আপনার তথ্য যাচাই করে সদস্যপদ অনুমোদন এবং মাসিক খাবার প্যাকেজ নির্ধারণ করলে আপনার বিলিং ড্যাশবোর্ড চালু হবে।",
                            isBangla
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        item {
            MessCard {
                Text(
                    text = tr("Your Contact Details", "আপনার যোগাযোগের তথ্য", isBangla),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tr(
                        "Ensure your full name and mobile number are accurate so the Mess Owner can recognize and approve you.",
                        "মেস মালিক যাতে আপনাকে সহজে চিনতে ও অনুমোদন করতে পারেন, সেজন্য আপনার পূর্ণ নাম ও মোবাইল নম্বর সঠিক রাখুন।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(tr("Full Name", "পূর্ণ নাম", isBangla)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pending_full_name_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (!isPhonePasswordAccount) phone = it },
                    enabled = !isPhonePasswordAccount,
                    label = {
                        Text(
                            if (isPhonePasswordAccount) {
                                tr("Registered Mobile Number", "নিবন্ধিত মোবাইল নম্বর", isBangla)
                            } else {
                                tr("Phone Number (e.g. +88017...)", "মোবাইল নম্বর", isBangla)
                            }
                        )
                    },
                    colors = messOutlinedTextFieldColors(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pending_phone_input")
                )
                if (isPhonePasswordAccount && (onRequestPhoneChange != null || onChangePhoneNumber != null)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            showChangePhoneDialog = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("pending_change_phone_number_button")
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
                            .testTag("pending_profile_change_request_card")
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
                if (!customer.email.isNullOrBlank() && !PhoneUtils.isInternalPhoneEmail(customer.email)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Email: ${customer.email}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (contactValidationError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = contactValidationError ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                val hasContactChanges = fullName.trim() != customer.fullName.trim() ||
                    (!isPhonePasswordAccount && phone.trim() != customer.phone.trim())
                Button(
                    onClick = {
                        val effectivePhone = (registeredLoginPhone ?: phone).trim()
                        if (fullName.trim().length < 2 || effectivePhone.length < 4) {
                            contactValidationError = tr(
                                "Please enter your full name and a valid phone number.",
                                "অনুগ্রহ করে পূর্ণ নাম এবং সঠিক মোবাইল নম্বর দিন।",
                                isBangla
                            )
                        } else {
                            contactValidationError = null
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onUpdateContact(fullName.trim(), effectivePhone) {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }
                        }
                    },
                    enabled = !isSubmitting && hasContactChanges,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("pending_save_contact_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    } else {
                        Text(tr("Save Contact Details", "তথ্য সংরক্ষণ করুন", isBangla))
                    }
                }
            }
        }

        item {
            SecurityDepositSummaryCard(
                customer = customer,
                securityDeposit = data.securityDeposit,
                refunds = data.refunds,
                isBangla = isBangla
            )
        }

        item {
            PaymentNumbersCompactCard(
                paymentAccounts = data.paymentAccounts,
                isBangla = isBangla,
                onClick = { showPaymentAccountsDialog = true },
                cardTestTag = "pending_payment_numbers_card",
                buttonTestTag = "pending_open_payment_numbers_button"
            )
        }

        item {
            MessCard(
                modifier = Modifier.testTag("pending_language_card")
            ) {
                Text(
                    text = tr("Language / ভাষা", "ভাষা / Language", isBangla),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = !isBangla,
                        onClick = { onToggleLanguage(false) },
                        label = { Text("English") },
                        colors = messFilterChipColors(
                            selectedContainerColor = InfoLight,
                            selectedContentColor = SecondaryCyan
                        ),
                        border = messFilterChipBorder(
                            enabled = true,
                            selected = !isBangla,
                            selectedBorderColor = SecondaryCyan
                        ),
                        modifier = Modifier.testTag("pending_lang_en_chip")
                    )
                    FilterChip(
                        selected = isBangla,
                        onClick = { onToggleLanguage(true) },
                        label = { Text("বাংলা") },
                        colors = messFilterChipColors(
                            selectedContainerColor = InfoLight,
                            selectedContentColor = SecondaryCyan
                        ),
                        border = messFilterChipBorder(
                            enabled = true,
                            selected = isBangla,
                            selectedBorderColor = SecondaryCyan
                        ),
                        modifier = Modifier.testTag("pending_lang_bn_chip")
                    )
                }
            }
        }

        item {
            AccountSignInCard(
                customerPhone = customer.phone,
                isBangla = isBangla
            )
        }

        if (!customer.isDailyItemized() && data.packages.any { it.active }) {
            item {
                SectionHeader(title = tr("Available Meal Packages", "উপলব্ধ খাবারের প্যাকেজ", isBangla))
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    data.packages.filter { it.active }.forEach { pkg ->
                        MessCard(containerColor = SurfaceSecondary) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isBangla) pkg.nameBn else pkg.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (!pkg.description.isNullOrBlank()) {
                                        Text(
                                            text = pkg.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = BillingCalculator.formatBdt(pkg.pricePoisha),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!customer.isDailyItemized() && data.menus.any { it.active }) {
            item {
                SectionHeader(title = tr("Today's Mess Menu", "আজকের মেস মেনু", isBangla))
                Spacer(modifier = Modifier.height(8.dp))
                MessCard {
                    listOf("breakfast", "lunch", "dinner").forEachIndexed { idx, meal ->
                        val itemsForMeal = data.menus.filter { it.active && it.mealType == meal }
                        if (itemsForMeal.isNotEmpty()) {
                            if (idx > 0) Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = MessLabels.mealType(meal, isBangla),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = itemsForMeal.joinToString(" • ") {
                                    "${if (isBangla) it.itemNameBn else it.itemName} (${it.quantityLabel})"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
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
                    .testTag("pending_sign_out_button")
            ) {
                Text(tr("Sign Out", "সাইন আউট", isBangla))
            }
        }
    }

    if (showChangePhoneDialog) {
        val requestOnlyMode = onRequestPhoneChange != null
        ChangePhoneNumberDialog(
            currentPhone = customer.phone.ifBlank { registeredLoginPhone ?: "" },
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
fun CustomerInactiveScreen(
    customer: CustomerProfile,
    messPhone: String,
    isBangla: Boolean,
    messOwnerName: String = "",
    onResubmitDeposit: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val isRejected = customer.normalizedStatus() == "rejected"
    val dynamicRejectionMessage = remember(customer, isBangla, messOwnerName, messPhone) {
        if (isRejected) {
            customer.displayRejectionMessage(
                isBangla = isBangla,
                fallbackAdminName = messOwnerName,
                fallbackAdminPhone = messPhone
            )
        } else {
            ""
        }
    }
    Column(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MessCard(
            containerColor = DangerLight,
            borderColor = SemanticDanger.copy(alpha = 0.65f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.ReportProblem,
                        contentDescription = null,
                        tint = SemanticDanger,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isRejected) {
                            tr("Registration Declined", "নিবন্ধন প্রত্যাখ্যাত হয়েছে", isBangla)
                        } else {
                            tr("Membership Inactive", "সদস্যপদ নিষ্ক্রিয়", isBangla)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusBadge(status = customer.status, isBangla = isBangla)
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (isRejected && dynamicRejectionMessage.isNotBlank()) {
                Text(
                    text = dynamicRejectionMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("rejected_dynamic_message")
                )
            } else {
                Text(
                    text = tr(
                        "Your mess membership is currently marked as inactive. Contact the Mess Owner to reactivate your meal package.",
                        "আপনার মেস সদস্যপদ বর্তমানে নিষ্ক্রিয় অবস্থায় রয়েছে। পুনরায় চালু করতে মেস মালিকের সাথে যোগাযোগ করুন।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (isRejected && onResubmitDeposit == null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = tr(
                        "Re-submission will open once an Admin moves your account back to Pending.",
                        "অ্যাডমিন আপনার অ্যাকাউন্ট পুনরায় পেন্ডিং অবস্থায় নিলে আপনি আবার আবেদন জমা দিতে পারবেন।",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("rejected_awaiting_admin_hint")
                )
            }
            if (isRejected && !customer.securityDepositRejectionReason.isNullOrBlank() &&
                !dynamicRejectionMessage.contains(customer.securityDepositRejectionReason.trim())
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${tr("Note", "নোট", isBangla)}: ${customer.securityDepositRejectionReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticDanger
                )
            }
            if (messPhone.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${tr("Mess Contact", "যোগাযোগ", isBangla)}: $messPhone",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (onResubmitDeposit != null && (customer.normalizedStatus() == "rejected" || customer.depositRequestStatus.equals("rejected", ignoreCase = true))) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onResubmitDeposit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("rejected_resubmit_deposit_button")
            ) {
                Text(tr("Re-Submit Security Deposit", "পুনরায় জামানত জমা দিন", isBangla))
            }
            Spacer(modifier = Modifier.height(10.dp))
        } else {
            Spacer(modifier = Modifier.height(18.dp))
        }

        OutlinedButton(
            onClick = onSignOut,
            colors = messDangerOutlinedButtonColors(),
            border = messDangerOutlinedBorder(true),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("inactive_sign_out_button")
        ) {
            Text(tr("Sign Out", "সাইন আউট", isBangla))
        }
    }
}

@Composable
fun AccountSignInCard(
    customerPhone: String,
    isBangla: Boolean
) {
    val authUser = remember { Firebase.auth.currentUser }
    val internalPhone = PhoneUtils.extractPhoneFromInternalEmail(authUser?.email)
    val isPhonePasswordUser = internalPhone != null

    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    MessCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tr("Account Security", "অ্যাকাউন্ট নিরাপত্তা", isBangla),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = if (isPhonePasswordUser) Icons.Outlined.Phone else Icons.Outlined.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (isPhonePasswordUser) {
                            tr("Mobile & Password Login", "মোবাইল ও পাসওয়ার্ড লগইন", isBangla)
                        } else {
                            tr("Google Account", "গুগল অ্যাকাউন্ট", isBangla)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (isPhonePasswordUser) {
                            internalPhone
                        } else {
                            authUser?.email?.takeIf { it.isNotBlank() } ?: "-"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SemanticSuccess, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("Active", "সক্রিয়", isBangla), style = MaterialTheme.typography.labelMedium, color = SemanticSuccess)
            }
        }

        if (isPhonePasswordUser) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    statusMessage = null
                    showChangePasswordDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("change_password_button")
            ) {
                Text(tr("Change Password", "পাসওয়ার্ড পরিবর্তন করুন", isBangla))
            }
        }

        if (statusMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusMessage ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = SemanticSuccess
            )
        }
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            isBangla = isBangla,
            onDismiss = { showChangePasswordDialog = false },
            onPasswordChanged = {
                showChangePasswordDialog = false
                statusMessage = tr("Password updated successfully.", "পাসওয়ার্ড সফলভাবে পরিবর্তিত হয়েছে।", isBangla)
            }
        )
    }
}

@Composable
private fun ChangePasswordDialog(
    isBangla: Boolean,
    onDismiss: () -> Unit,
    onPasswordChanged: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(tr("Change Password", "পাসওয়ার্ড পরিবর্তন", isBangla)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (errorMsg != null) {
                    Text(
                        text = errorMsg ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = { currentPassword = it },
                    enabled = !isSaving,
                    label = { Text(tr("Current Password", "বর্তমান পাসওয়ার্ড", isBangla)) },
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPasswords = !showPasswords }) {
                            Icon(
                                imageVector = if (showPasswords) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = tr("Toggle password visibility", "পাসওয়ার্ড দেখুন/লুকান", isBangla)
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    enabled = !isSaving,
                    label = { Text(tr("New Password (min 6 chars)", "নতুন পাসওয়ার্ড (কমপক্ষে ৬ অক্ষর)", isBangla)) },
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    enabled = !isSaving,
                    label = { Text(tr("Confirm New Password", "নতুন পাসওয়ার্ড নিশ্চিত করুন", isBangla)) },
                    visualTransformation = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    errorMsg = null
                    isSaving = true
                    scope.launch {
                        val res = updateCustomerPassword(currentPassword, newPassword, confirmPassword, isBangla)
                        isSaving = false
                        res.onSuccess { onPasswordChanged() }
                            .onFailure { err -> errorMsg = err.localizedMessage }
                    }
                },
                enabled = !isSaving
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Text(tr("Update", "আপডেট", isBangla))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(tr("Cancel", "বাতিল", isBangla))
            }
        }
    )
}
