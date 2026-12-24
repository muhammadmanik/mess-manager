package com.example.ui.auth

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminRegistrationRequest
import com.example.ui.components.CustomerAvatar
import com.example.ui.components.MessCard
import com.example.ui.components.messDangerOutlinedBorder
import com.example.ui.components.messDangerOutlinedButtonColors
import com.example.ui.components.messOutlinedTextFieldColors
import com.example.ui.theme.DangerLight
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceSecondary
import com.example.ui.theme.TextDisabled
import com.example.ui.theme.WarningLight
import com.example.util.PhoneUtils
import com.example.util.tr

@Composable
fun AdminProfileSetupScreen(
    initialFullName: String,
    email: String?,
    initialPhone: String?,
    isBangla: Boolean,
    isSubmitting: Boolean,
    uploadProgress: Float? = null,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    onSubmit: (fullName: String, phone: String?, photoUri: Uri?) -> Unit,
    onBack: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(enabled = !isSubmitting) {
        onBack()
    }

    val cleanDisplayEmail = remember(email) {
        email?.trim()?.takeIf { it.isNotEmpty() && !PhoneUtils.isInternalPhoneEmail(it) }
    }
    var fullName by rememberSaveable(initialFullName) { mutableStateOf(initialFullName.ifBlank { "" }) }
    var phone by rememberSaveable(initialPhone) { mutableStateOf(initialPhone.orEmpty()) }
    var selectedPhotoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            localError = null
            onClearError()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .testTag("admin_profile_setup_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (!isSubmitting) onBack() },
                            enabled = !isSubmitting,
                            modifier = Modifier.testTag("admin_setup_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = tr("Back", "ফিরে যান", isBangla),
                                tint = if (!isSubmitting) MaterialTheme.colorScheme.onBackground else TextDisabled
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr("Admin Profile Setup", "অ্যাডমিন প্রোফাইল সেটআপ", isBangla),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = tr(
                                    "PIN verified — complete your profile to request Owner approval",
                                    "পিন যাচাই সম্পন্ন — মালিকের অনুমোদনের জন্য প্রোফাইল সম্পন্ন করুন",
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
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr("Account Summary", "অ্যাকাউন্টের সারসংক্ষেপ", isBangla),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (cleanDisplayEmail != null) {
                                    Text(
                                        text = cleanDisplayEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        text = tr("Verified account", "যাচাইকৃত অ্যাকাউন্ট", isBangla),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    MessCard {
                        Text(
                            text = tr("Profile Picture (Optional)", "প্রোফাইল ছবি (ঐচ্ছিক)", isBangla),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tr(
                                "Not required to submit. You can also upload or change it later from Admin Settings.",
                                "জমা দেওয়ার জন্য ছবি বাধ্যতামূলক নয়। পরে অ্যাডমিন সেটিংস থেকেও যোগ বা পরিবর্তন করতে পারবেন।",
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
                            if (selectedPhotoUri != null) {
                                CustomerAvatar(
                                    name = fullName.ifBlank { "Admin" },
                                    imageUrl = selectedPhotoUri.toString(),
                                    size = 80.dp,
                                    modifier = Modifier.testTag("admin_setup_photo_preview")
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceSecondary)
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), CircleShape)
                                        .testTag("admin_setup_photo_placeholder"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoCamera,
                                        contentDescription = tr("Optional profile photo", "ঐচ্ছিক প্রোফাইল ছবি", isBangla),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isSubmitting,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.primary,
                                        disabledContentColor = TextDisabled
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (!isSubmitting) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("admin_setup_choose_photo_button")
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
                                        onClick = { selectedPhotoUri = null },
                                        enabled = !isSubmitting,
                                        colors = messDangerOutlinedButtonColors(),
                                        border = messDangerOutlinedBorder(!isSubmitting),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("admin_setup_remove_photo_button")
                                    ) {
                                        Text(tr("Remove Photo", "ছবি সরান", isBangla))
                                    }
                                }
                            }
                        }
                        if (isSubmitting && uploadProgress != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { uploadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item {
                    MessCard {
                        Text(
                            text = tr("Contact Details", "যোগাযোগের তথ্য", isBangla),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = {
                                fullName = it
                                localError = null
                                onClearError()
                            },
                            enabled = !isSubmitting,
                            label = { Text(tr("Full Name *", "পূর্ণ নাম *", isBangla)) },
                            leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                            colors = messOutlinedTextFieldColors(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_setup_name_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = {
                                phone = it
                                localError = null
                                onClearError()
                            },
                            enabled = !isSubmitting,
                            label = { Text(tr("Phone Number (Optional)", "ফোন নম্বর (ঐচ্ছিক)", isBangla)) },
                            placeholder = { Text("01712345678") },
                            colors = messOutlinedTextFieldColors(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_setup_phone_input")
                        )

                        val shownError = localError ?: errorMessage
                        if (!shownError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = shownError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("admin_setup_error_text")
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                val cleanName = fullName.trim()
                                val cleanPhone = phone.trim()
                                when {
                                    cleanName.isEmpty() -> {
                                        localError = tr("Please enter your full name.", "আপনার পূর্ণ নাম লিখুন।", isBangla)
                                    }
                                    cleanPhone.isNotEmpty() && PhoneUtils.formatToE164("+880", cleanPhone, isBangla).isFailure -> {
                                        localError = tr(
                                            "Enter a valid Bangladesh phone number (e.g. 01712345678).",
                                            "সঠিক বাংলাদেশি মোবাইল নম্বর দিন (যেমন 01712345678)।",
                                            isBangla
                                        )
                                    }
                                    else -> {
                                        localError = null
                                        val normalizedPhone = if (cleanPhone.isEmpty()) null
                                        else PhoneUtils.formatToE164("+880", cleanPhone, isBangla).getOrNull() ?: cleanPhone
                                        onSubmit(cleanName, normalizedPhone, selectedPhotoUri)
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = SurfaceElevated,
                                disabledContentColor = TextDisabled
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("admin_setup_submit_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(tr("Submitting...", "জমা দেওয়া হচ্ছে...", isBangla))
                            } else {
                                Text(tr("Submit Approval Request", "অনুমোদনের আবেদন জমা দিন", isBangla))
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
                            .testTag("admin_setup_sign_out_button")
                    ) {
                        Text(tr("Sign Out", "সাইন আউট", isBangla))
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPendingApprovalScreen(
    request: AdminRegistrationRequest,
    isBangla: Boolean,
    onResubmit: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    BackHandler(enabled = true) { }
    val isRejected = request.isRejected()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .testTag(if (isRejected) "admin_request_rejected_screen" else "admin_request_pending_screen"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(if (isRejected) DangerLight else WarningLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isRejected) Icons.Outlined.ReportProblem else Icons.Outlined.HourglassTop,
                        contentDescription = null,
                        tint = if (isRejected) SemanticDanger else SemanticWarning,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Text(
                    text = if (isRejected) {
                        tr("Admin Request Rejected", "অ্যাডমিন আবেদন প্রত্যাখ্যাত হয়েছে", isBangla)
                    } else {
                        tr("Waiting for Owner Approval", "মালিকের অনুমোদনের অপেক্ষায়", isBangla)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                MessCard(
                    containerColor = if (isRejected) DangerLight else SurfaceSecondary,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    borderColor = if (isRejected) SemanticDanger.copy(alpha = 0.65f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CustomerAvatar(
                            name = request.fullName.ifBlank { "Admin" },
                            imageUrl = request.profileImageUrl,
                            size = 54.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = request.fullName.ifBlank { tr("Applicant", "আবেদনকারী", isBangla) },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val meta = listOfNotNull(
                                request.email?.takeIf { it.isNotBlank() },
                                request.phone?.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isRejected) {
                            request.rejectionReason?.takeIf { it.isNotBlank() }
                                ?: tr(
                                    "Your request for Admin access was not approved by the Mess Owner. Please contact the Owner for details.",
                                    "মেস মালিক আপনার অ্যাডমিন অ্যাক্সেসের আবেদন অনুমোদন করেননি। বিস্তারিত জানতে মালিকের সাথে যোগাযোগ করুন।",
                                    isBangla
                                )
                        } else {
                            tr(
                                "Your Admin registration request has been submitted. Once the Owner approves it, this screen will automatically open the Admin Dashboard.",
                                "আপনার অ্যাডমিন নিবন্ধনের আবেদন জমা দেওয়া হয়েছে। মালিক অনুমোদন করলেই এই স্ক্রিনটি স্বয়ংক্রিয়ভাবে অ্যাডমিন ড্যাশবোর্ডে চলে যাবে।",
                                isBangla
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isRejected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isRejected && onResubmit != null) {
                    Button(
                        onClick = onResubmit,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_request_resubmit_button")
                    ) {
                        Text(tr("Update & Re-submit Request", "তথ্য হালনাগাদ করে পুনরায় আবেদন করুন", isBangla))
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    colors = messDangerOutlinedButtonColors(),
                    border = messDangerOutlinedBorder(true),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_pending_sign_out_button")
                ) {
                    Text(tr("Sign Out", "সাইন আউট", isBangla))
                }
            }
        }
    }
}
