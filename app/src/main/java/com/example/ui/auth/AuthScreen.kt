package com.example.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.messFilterChipBorder
import com.example.ui.components.messFilterChipColors
import com.example.ui.theme.EmeraldBg
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextDisabled
import com.example.util.CountryCodeOption
import com.example.util.PhoneUtils
import com.example.util.tr
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    isBangla: Boolean,
    onToggleLanguage: (Boolean) -> Unit,
    externalError: String? = null,
    onClearExternalError: () -> Unit = {},
    onPrepareCustomerAuth: (fullName: String?, phone: String?) -> Unit = { _, _ -> },
    onPrepareAdminAuth: () -> Unit = {},
    onCustomerAuthSuccess: (fullName: String?, phone: String?) -> Unit,
    onAdminAuthSuccess: () -> Unit,
    db: FirebaseFirestore? = null
) {
    val scope = rememberCoroutineScope()

    var showAdminLoginPage by remember { mutableStateOf(false) }
    var isRegisterMode by remember { mutableStateOf(false) }
    var fullName by remember { mutableStateOf("") }
    var selectedCountry by remember { mutableStateOf(PhoneUtils.defaultCountry) }
    var customDialCode by remember { mutableStateOf("") }
    var useCustomDial by remember { mutableStateOf(false) }
    var showCountryPicker by remember { mutableStateOf(false) }

    var phoneNumberInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember(externalError) { mutableStateOf(externalError) }

    if (showAdminLoginPage) {
        BackHandler(enabled = !isSubmitting) {
            showAdminLoginPage = false
            errorMessage = null
            onClearExternalError()
        }
        AdminLoginPage(
            isBangla = isBangla,
            onToggleLanguage = onToggleLanguage,
            externalError = errorMessage,
            onBackToCustomerLogin = {
                showAdminLoginPage = false
                errorMessage = null
                onClearExternalError()
            },
            onPrepareAdminAuth = onPrepareAdminAuth,
            onAdminAuthSuccess = onAdminAuthSuccess,
            onAdminAuthError = { msg -> errorMessage = msg }
        )
        return
    }

    fun submitLogin() {
        errorMessage = null
        onClearExternalError()

        val activeDial = if (useCustomDial) customDialCode else selectedCountry.dialCode
        val e164 = PhoneUtils.formatToE164(activeDial, phoneNumberInput, isBangla).getOrElse { err ->
            errorMessage = err.message
            return
        }
        if (passwordInput.isEmpty()) {
            errorMessage = tr("Please enter your password.", "অনুগ্রহ করে আপনার পাসওয়ার্ড দিন।", isBangla)
            return
        }

        onPrepareCustomerAuth(null, e164)
        isSubmitting = true
        scope.launch {
            val res = signInWithPhonePassword(e164, passwordInput, isBangla, db = db)
            isSubmitting = false
            res.onSuccess {
                passwordInput = ""
                onCustomerAuthSuccess(null, e164)
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: tr("Sign in failed.", "সাইন ইন ব্যর্থ হয়েছে।", isBangla)
            }
        }
    }

    fun submitRegistration() {
        errorMessage = null
        onClearExternalError()

        val cleanName = fullName.trim()
        if (cleanName.isEmpty()) {
            errorMessage = tr("Please enter your full name to register.", "নিবন্ধনের জন্য আপনার পূর্ণ নাম লিখুন।", isBangla)
            return
        }
        if (cleanName.length > 100) {
            errorMessage = tr("Full name must be 100 characters or fewer.", "নাম ১০০ অক্ষরের মধ্যে হতে হবে।", isBangla)
            return
        }

        val activeDial = if (useCustomDial) customDialCode else selectedCountry.dialCode
        val e164 = PhoneUtils.formatToE164(activeDial, phoneNumberInput, isBangla).getOrElse { err ->
            errorMessage = err.message
            return
        }

        validateRegistrationPassword(passwordInput, confirmPasswordInput, isBangla)?.let { validationMsg ->
            errorMessage = validationMsg
            return
        }

        onPrepareCustomerAuth(cleanName, e164)
        isSubmitting = true
        scope.launch {
            val res = registerCustomerWithPhonePassword(cleanName, e164, passwordInput, isBangla, db = db)
            isSubmitting = false
            res.onSuccess {
                passwordInput = ""
                confirmPasswordInput = ""
                onCustomerAuthSuccess(cleanName, e164)
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: tr("Registration failed.", "নিবন্ধন ব্যর্থ হয়েছে।", isBangla)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(EmeraldBg, MaterialTheme.colorScheme.background)
                )
            )
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilterChip(
                    selected = !isBangla,
                    onClick = { onToggleLanguage(false) },
                    label = { Text("English") },
                    colors = messFilterChipColors(),
                    border = messFilterChipBorder(enabled = true, selected = !isBangla),
                    modifier = Modifier.testTag("lang_en_chip")
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilterChip(
                    selected = isBangla,
                    onClick = { onToggleLanguage(true) },
                    label = { Text("বাংলা") },
                    colors = messFilterChipColors(),
                    border = messFilterChipBorder(enabled = true, selected = isBangla),
                    modifier = Modifier.testTag("lang_bn_chip")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestaurantMenu,
                    contentDescription = "Mess Manager Logo",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Mess Manager",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tr(
                    "Welcome! Sign in or register as a mess member",
                    "স্বাগতম! মেস সদস্য হিসেবে সাইন ইন বা নিবন্ধন করুন",
                    isBangla
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isRegisterMode,
                            onClick = {
                                if (!isSubmitting) {
                                    isRegisterMode = false
                                    errorMessage = null
                                    confirmPasswordInput = ""
                                }
                            },
                            label = {
                                Text(
                                    tr("Customer Login", "সদস্য লগইন", isBangla),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center
                                )
                            },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = !isSubmitting, selected = !isRegisterMode),
                            modifier = Modifier.weight(1f).testTag("customer_login_tab")
                        )
                        FilterChip(
                            selected = isRegisterMode,
                            onClick = {
                                if (!isSubmitting) {
                                    isRegisterMode = true
                                    errorMessage = null
                                }
                            },
                            label = {
                                Text(
                                    tr("New Registration", "নতুন নিবন্ধন", isBangla),
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center
                                )
                            },
                            colors = messFilterChipColors(),
                            border = messFilterChipBorder(enabled = !isSubmitting, selected = isRegisterMode),
                            modifier = Modifier.weight(1f).testTag("customer_register_tab")
                        )
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage ?: "",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (isRegisterMode) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            enabled = !isSubmitting,
                            label = { Text(tr("Full Name", "পূর্ণ নাম", isBangla)) },
                            leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("register_full_name_input")
                        )
                    }

                    Text(
                        text = tr("Mobile Number", "মোবাইল নম্বর", isBangla),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .height(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !isSubmitting) { showCountryPicker = true }
                                .testTag("country_code_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (useCustomDial) {
                                        customDialCode.ifBlank { "+" }
                                    } else {
                                        "${selectedCountry.flag} ${selectedCountry.dialCode}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDropDown,
                                    contentDescription = tr("Select Country Code", "দেশ নির্বাচন", isBangla)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = phoneNumberInput,
                            onValueChange = { input ->
                                phoneNumberInput = input.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }
                            },
                            enabled = !isSubmitting,
                            label = { Text(tr("Mobile Number", "মোবাইল নম্বর", isBangla)) },
                            placeholder = {
                                Text(if (useCustomDial) "123456789" else selectedCountry.example)
                            },
                            leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("phone_number_input")
                        )
                    }

                    if (useCustomDial) {
                        OutlinedTextField(
                            value = customDialCode,
                            onValueChange = { customDialCode = it },
                            enabled = !isSubmitting,
                            label = { Text(tr("Custom Country Code (e.g. +49)", "কান্ট্রি কোড লিখুন (যেমন +49)", isBangla)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        enabled = !isSubmitting,
                        label = { Text(tr("Password", "পাসওয়ার্ড", isBangla)) },
                        supportingText = if (isRegisterMode) {
                            { Text(tr("At least 6 characters", "কমপক্ষে ৬ অক্ষরের পাসওয়ার্ড", isBangla)) }
                        } else null,
                        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = tr("Toggle password visibility", "পাসওয়ার্ড দেখুন/লুকান", isBangla)
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_input")
                    )

                    if (isRegisterMode) {
                        OutlinedTextField(
                            value = confirmPasswordInput,
                            onValueChange = { confirmPasswordInput = it },
                            enabled = !isSubmitting,
                            label = { Text(tr("Confirm Password", "পাসওয়ার্ড নিশ্চিত করুন", isBangla)) },
                            leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                                    Icon(
                                        imageVector = if (confirmPasswordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = tr("Toggle confirm password visibility", "পাসওয়ার্ড দেখুন/লুকান", isBangla)
                                    )
                                }
                            },
                            visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_password_input")
                        )
                    }

                    Button(
                        onClick = {
                            if (isRegisterMode) submitRegistration() else submitLogin()
                        },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = SurfaceElevated,
                            disabledContentColor = TextDisabled
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag(if (isRegisterMode) "phone_register_button" else "phone_login_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = if (isRegisterMode) {
                                    tr("Create Account", "অ্যাকাউন্ট তৈরি করুন", isBangla)
                                } else {
                                    tr("Sign In", "সাইন ইন করুন", isBangla)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    if (!isRegisterMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
                            Text(
                                text = tr("  OR  ", "  অথবা  ", isBangla),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
                        }

                        GoogleSignInButton(
                            label = tr("Continue with Google", "গুগল দিয়ে চালিয়ে যান", isBangla),
                            outlined = true,
                            testTagName = "continue_with_google_button",
                            onBeforeSignIn = { onPrepareCustomerAuth(null, null) },
                            onAuthSuccess = {
                                errorMessage = null
                                onClearExternalError()
                                onCustomerAuthSuccess(null, null)
                            },
                            onAuthError = { msg -> errorMessage = msg }
                        )
                    } else {
                        Text(
                            text = tr(
                                "New member accounts stay Pending until approved and assigned a meal package by the Mess Owner.",
                                "নতুন সদস্য অ্যাকাউন্ট মেস মালিক অনুমোদন এবং প্যাকেজ নির্ধারণ না করা পর্যন্ত অপেক্ষমান (Pending) অবস্থায় থাকবে।",
                                isBangla
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            TextButton(
                onClick = {
                    errorMessage = null
                    onClearExternalError()
                    showAdminLoginPage = true
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("discreet_admin_login_link")
            ) {
                Icon(
                    imageVector = Icons.Outlined.AdminPanelSettings,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tr("Owner / Admin Login", "মালিক / অ্যাডমিন লগইন", isBangla),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showCountryPicker) {
        CountryCodePickerDialog(
            isBangla = isBangla,
            selected = selectedCountry,
            onSelect = { country ->
                selectedCountry = country
                useCustomDial = false
                showCountryPicker = false
            },
            onSelectCustom = {
                useCustomDial = true
                showCountryPicker = false
            },
            onDismiss = { showCountryPicker = false }
        )
    }
}

@Composable
private fun AdminLoginPage(
    isBangla: Boolean,
    onToggleLanguage: (Boolean) -> Unit,
    externalError: String?,
    onBackToCustomerLogin: () -> Unit,
    onPrepareAdminAuth: () -> Unit,
    onAdminAuthSuccess: () -> Unit,
    onAdminAuthError: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(EmeraldBg, MaterialTheme.colorScheme.background)
                )
            )
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onBackToCustomerLogin,
                    modifier = Modifier.testTag("back_to_customer_login_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = tr("Back", "ফিরুন", isBangla),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Customer Login", "সদস্য লগইন", isBangla))
                }
                Row {
                    FilterChip(
                        selected = !isBangla,
                        onClick = { onToggleLanguage(false) },
                        label = { Text("EN") },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = !isBangla)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    FilterChip(
                        selected = isBangla,
                        onClick = { onToggleLanguage(true) },
                        label = { Text("বাংলা") },
                        colors = messFilterChipColors(),
                        border = messFilterChipBorder(enabled = true, selected = isBangla)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AdminPanelSettings,
                    contentDescription = "Admin Portal Logo",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = tr("Owner & Admin Login", "মালিক ও অ্যাডমিন লগইন", isBangla),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = tr(
                    "Restricted portal for the Mess Owner and authorized Mess Administrators.",
                    "মেস মালিক ও অনুমোদিত অ্যাডমিনদের জন্য সংরক্ষিত পোর্টাল।",
                    isBangla
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (externalError != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = externalError,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Text(
                        text = tr(
                            "Sign in with your authorized Owner or Admin Google account to approve members, manage packages, menus, and billing.",
                            "সদস্য অনুমোদন, প্যাকেজ, মেনু ও বিলিং পরিচালনার জন্য অনুমোদিত মালিক বা অ্যাডমিন গুগল অ্যাকাউন্ট দিয়ে সাইন ইন করুন।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    GoogleSignInButton(
                        label = tr("Sign in with Google", "গুগল দিয়ে সাইন ইন করুন", isBangla),
                        outlined = false,
                        testTagName = "admin_google_sign_in_button",
                        onBeforeSignIn = { onPrepareAdminAuth() },
                        onAuthSuccess = onAdminAuthSuccess,
                        onAuthError = onAdminAuthError
                    )
                }
            }
        }
    }
}

@Composable
fun CountryCodePickerDialog(
    isBangla: Boolean,
    selected: CountryCodeOption,
    onSelect: (CountryCodeOption) -> Unit,
    onSelectCustom: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Select Country Code", "কান্ট্রি কোড নির্বাচন করুন", isBangla)) },
        text = {
            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(PhoneUtils.supportedCountries) { country ->
                    val isSelected = country.dialCode == selected.dialCode
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) EmeraldLight else Color.Transparent,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(country) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${country.flag}  ${country.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = country.dialCode,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    TextButton(
                        onClick = onSelectCustom,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(tr("Enter Another Country Code (+...)", "অন্য দেশের কোড লিখুন (+...)", isBangla))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Close", "বন্ধ করুন", isBangla))
            }
        }
    )
}
