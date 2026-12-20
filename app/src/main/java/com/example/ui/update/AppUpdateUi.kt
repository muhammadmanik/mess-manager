package com.example.ui.update

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.MessCard
import com.example.ui.theme.DangerLight
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.InfoLight
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import com.example.ui.theme.WarningLight
import com.example.update.ApkDownloadState
import com.example.update.ApkInstaller
import com.example.update.AppUpdateConfig
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateManager
import com.example.update.UpdateRequirement
import com.example.update.UpdateUiState
import com.example.util.tr
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppUpdateDialogHost(
    updateManager: AppUpdateManager,
    isBangla: Boolean
) {
    val context = LocalContext.current
    val uiState by updateManager.uiState.collectAsStateWithLifecycle()

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        updateManager.onUnknownSourcesPermissionReturned()
    }

    val installerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        updateManager.onInstallerActivityReturned(installerLaunchFailed = false)
    }

    val launchApkInstaller: (String, AppUpdateInfo) -> Unit = { apkPath, info ->
        updateManager.markInstallerLaunched(apkPath, info)
        try {
            val intent = ApkInstaller.createInstallIntent(context, File(apkPath))
            installerLauncher.launch(intent)
        } catch (_: Exception) {
            updateManager.onInstallerActivityReturned(installerLaunchFailed = true)
        }
    }

    val readyState = uiState.downloadState as? ApkDownloadState.ReadyToInstall
    LaunchedEffect(readyState?.apkFilePath) {
        if (readyState != null && uiState.shouldShowModalDialog) {
            launchApkInstaller(readyState.apkFilePath, readyState.info)
        }
    }

    val latest = uiState.latestMetadata
    if (uiState.shouldShowModalDialog && latest != null) {
        when (uiState.requirement) {
            UpdateRequirement.OPTIONAL -> {
                OptionalUpdateDialog(
                    uiState = uiState,
                    info = latest,
                    isBangla = isBangla,
                    onUpdateClick = { updateManager.startUpdateDownload() },
                    onLaterClick = { updateManager.dismissOptionalUpdate() },
                    onCancelDownload = { updateManager.cancelDownload() },
                    onOpenUnknownSourcesSettings = {
                        launchUnknownSourcesSettings(context, unknownSourcesLauncher::launch)
                    },
                    onInstallReadyApk = { path -> launchApkInstaller(path, latest) }
                )
            }

            UpdateRequirement.MANDATORY -> {
                MandatoryUpdateDialog(
                    uiState = uiState,
                    info = latest,
                    isBangla = isBangla,
                    onUpdateClick = { updateManager.startUpdateDownload() },
                    onCancelDownload = { updateManager.cancelDownload() },
                    onOpenUnknownSourcesSettings = {
                        launchUnknownSourcesSettings(context, unknownSourcesLauncher::launch)
                    },
                    onInstallReadyApk = { path -> launchApkInstaller(path, latest) }
                )
            }

            UpdateRequirement.NONE -> Unit
        }
    }
}

private fun launchUnknownSourcesSettings(
    context: Context,
    launcher: (Intent) -> Unit
) {
    try {
        launcher(ApkInstaller.createUnknownAppSourcesIntent(context))
    } catch (_: Exception) {
    }
}

@Composable
fun OptionalUpdateDialog(
    uiState: UpdateUiState,
    info: AppUpdateInfo,
    isBangla: Boolean,
    onUpdateClick: () -> Unit,
    onLaterClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onInstallReadyApk: (String) -> Unit
) {
    val isDownloadingOrVerifying = uiState.downloadState is ApkDownloadState.Downloading ||
        uiState.downloadState is ApkDownloadState.Verifying

    AlertDialog(
        onDismissRequest = {
            if (!isDownloadingOrVerifying) onLaterClick()
        },
        modifier = Modifier.testTag("optional_update_dialog"),
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmeraldLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = tr("App Update", "অ্যাপ আপডেট", isBangla),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        },
        title = {
            Text(
                text = tr("New Update Available", "নতুন আপডেট উপলব্ধ", isBangla),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            UpdateDialogBody(
                uiState = uiState,
                info = info,
                isMandatory = false,
                isBangla = isBangla,
                onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
                onInstallReadyApk = onInstallReadyApk
            )
        },
        confirmButton = {
            when (val ds = uiState.downloadState) {
                is ApkDownloadState.Downloading,
                is ApkDownloadState.Verifying -> {
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_cancel_button")
                    ) {
                        Text(tr("Cancel Download", "ডাউনলোড বাতিল", isBangla))
                    }
                }

                is ApkDownloadState.PermissionRequired -> {
                    Button(
                        onClick = onOpenUnknownSourcesSettings,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_open_settings_button")
                    ) {
                        Text(tr("Allow in Settings", "সেটিংসে অনুমতি দিন", isBangla))
                    }
                }

                is ApkDownloadState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallReadyApk(ds.apkFilePath) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_install_now_button")
                    ) {
                        Text(tr("Install Now", "এখনই ইনস্টল করুন", isBangla))
                    }
                }

                is ApkDownloadState.Failed -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ds.canOpenSettings) {
                            OutlinedButton(
                                onClick = onOpenUnknownSourcesSettings,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("update_open_settings_button")
                            ) {
                                Text(tr("Open Settings", "সেটিংস খুলুন", isBangla))
                            }
                        }
                        Button(
                            onClick = onUpdateClick,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("update_now_button")
                        ) {
                            Text(tr("Retry", "পুনরায় চেষ্টা", isBangla))
                        }
                    }
                }

                else -> {
                    Button(
                        onClick = onUpdateClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("update_now_button")
                    ) {
                        Text(tr("Update", "আপডেট করুন", isBangla))
                    }
                }
            }
        },
        dismissButton = {
            if (!isDownloadingOrVerifying) {
                TextButton(
                    onClick = onLaterClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("update_later_button")
                ) {
                    Text(tr("Later", "পরে", isBangla))
                }
            }
        }
    )
}

@Composable
fun MandatoryUpdateDialog(
    uiState: UpdateUiState,
    info: AppUpdateInfo,
    isBangla: Boolean,
    onUpdateClick: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onInstallReadyApk: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        modifier = Modifier.testTag("mandatory_update_dialog"),
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DangerLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = tr("Important Update Required", "গুরুত্বপূর্ণ আপডেট প্রয়োজন", isBangla),
                    tint = SemanticDanger
                )
            }
        },
        title = {
            Text(
                text = tr("Important Update Required", "গুরুত্বপূর্ণ আপডেট প্রয়োজন", isBangla),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            UpdateDialogBody(
                uiState = uiState,
                info = info,
                isMandatory = true,
                isBangla = isBangla,
                onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
                onInstallReadyApk = onInstallReadyApk
            )
        },
        confirmButton = {
            when (val ds = uiState.downloadState) {
                is ApkDownloadState.Downloading,
                is ApkDownloadState.Verifying -> {
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("update_cancel_button")
                    ) {
                        Text(tr("Cancel Download", "ডাউনলোড বাতিল", isBangla))
                    }
                }

                is ApkDownloadState.PermissionRequired -> {
                    Button(
                        onClick = onOpenUnknownSourcesSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("update_open_settings_button")
                    ) {
                        Text(tr("Allow Install in Settings", "সেটিংসে ইনস্টল অনুমতি দিন", isBangla))
                    }
                }

                is ApkDownloadState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallReadyApk(ds.apkFilePath) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("update_install_now_button")
                    ) {
                        Text(tr("Install Now", "এখনই ইনস্টল করুন", isBangla))
                    }
                }

                is ApkDownloadState.Failed -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (ds.canOpenSettings) {
                            OutlinedButton(
                                onClick = onOpenUnknownSourcesSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("update_open_settings_button")
                            ) {
                                Text(tr("Open App Install Settings", "ইনস্টল সেটিংস খুলুন", isBangla))
                            }
                        }
                        Button(
                            onClick = onUpdateClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("update_now_button")
                        ) {
                            Text(tr("Retry Update", "পুনরায় আপডেট করুন", isBangla))
                        }
                    }
                }

                else -> {
                    Button(
                        onClick = onUpdateClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("update_now_button")
                    ) {
                        Text(tr("Update", "আপডেট করুন", isBangla))
                    }
                }
            }
        }
    )
}

@Composable
private fun UpdateDialogBody(
    uiState: UpdateUiState,
    info: AppUpdateInfo,
    isMandatory: Boolean,
    isBangla: Boolean,
    onOpenUnknownSourcesSettings: () -> Unit,
    onInstallReadyApk: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isMandatory) {
            Surface(
                color = DangerLight,
                border = BorderStroke(1.dp, SemanticDanger.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = tr(
                            "This update is required to continue using Mess Manager.",
                            "অ্যাপ ব্যবহার চালিয়ে যেতে এই আপডেটটি ইনস্টল করা আবশ্যক।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SemanticDanger
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "Current: v${uiState.installedVersionName} (${uiState.installedVersionCode}) → Required: v${info.versionName} (${info.versionCode})",
                            "বর্তমান: v${uiState.installedVersionName} (${uiState.installedVersionCode}) → প্রয়োজনীয়: v${info.versionName} (${info.versionCode})",
                            isBangla
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        } else {
            Surface(
                color = EmeraldLight,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "v${info.versionName} (Build ${info.versionCode})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = info.releaseTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = AppUpdateConfig.formatBytes(info.fileSize),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isMandatory) {
            Text(
                text = "${info.releaseTitle} • ${AppUpdateConfig.formatBytes(info.fileSize)}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        DownloadStatusSection(
            downloadState = uiState.downloadState,
            isBangla = isBangla,
            onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
            onInstallReadyApk = onInstallReadyApk
        )

        if (info.releaseNotes.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tr("What's new:", "নতুন পরিবর্তনসমূহ:", isBangla),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                info.releaseNotes.forEach { note ->
                    Text(
                        text = "• $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadStatusSection(
    downloadState: ApkDownloadState,
    isBangla: Boolean,
    onOpenUnknownSourcesSettings: () -> Unit,
    onInstallReadyApk: (String) -> Unit
) {
    when (downloadState) {
        ApkDownloadState.Idle -> Unit
        is ApkDownloadState.Downloading -> {
            HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = tr("Downloading update...", "আপডেট ডাউনলোড হচ্ছে...", isBangla),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${(downloadState.progressFraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { downloadState.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_download_progress")
                )
                Text(
                    text = "${AppUpdateConfig.formatBytes(downloadState.bytesRead)} / ${AppUpdateConfig.formatBytes(downloadState.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        ApkDownloadState.Verifying -> {
            HorizontalDivider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = tr("Verifying SHA-256 & package signature...", "SHA-256 এবং স্বাক্ষর যাচাই হচ্ছে...", isBangla),
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticInfo
                )
            }
        }

        is ApkDownloadState.PermissionRequired -> {
            Surface(
                color = WarningLight,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Security,
                        contentDescription = null,
                        tint = SemanticWarning
                    )
                    Text(
                        text = tr(
                            "Allow \"Install unknown apps\" for Mess Manager in Settings, then return here to finish installing.",
                            "ইনস্টল সম্পন্ন করতে সেটিংসে \"Install unknown apps\" অনুমতি চালু করে ফিরে আসুন।",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        is ApkDownloadState.ReadyToInstall -> {
            Surface(
                color = EmeraldLight,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = SemanticSuccess
                    )
                    Text(
                        text = tr(
                            "Update verified. Opening Android package installer...",
                            "আপডেট যাচাই সম্পন্ন। অ্যান্ড্রয়েড ইনস্টলার খোলা হচ্ছে...",
                            isBangla
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        is ApkDownloadState.AwaitingInstallerResult -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = tr("Waiting for installer confirmation...", "ইনস্টলার নিশ্চিতকরণের জন্য অপেক্ষা করা হচ্ছে...", isBangla),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        is ApkDownloadState.Failed -> {
            Surface(
                color = DangerLight,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = downloadState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticDanger,
                    modifier = Modifier
                        .padding(10.dp)
                        .testTag("update_error_text")
                )
            }
        }
    }
}

@Composable
fun AppVersionUpdatesCard(
    uiState: UpdateUiState,
    isBangla: Boolean,
    onCheckForUpdates: () -> Unit,
    onStartUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latest = uiState.latestMetadata
    val hasNewerUpdate = latest != null && uiState.requirement != UpdateRequirement.NONE

    MessCard(modifier = modifier.testTag("app_version_updates_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (hasNewerUpdate) InfoLight else EmeraldLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = if (hasNewerUpdate) SemanticInfo else MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr("App Version & Updates", "অ্যাপ সংস্করণ ও আপডেট", isBangla),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = tr(
                        "Installed: v${uiState.installedVersionName} (Build ${uiState.installedVersionCode})",
                        "বর্তমান সংস্করণ: v${uiState.installedVersionName} (Build ${uiState.installedVersionCode})",
                        isBangla
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (latest != null) {
            Text(
                text = tr(
                    "Latest available: v${latest.versionName} (Build ${latest.versionCode}) • ${AppUpdateConfig.formatBytes(latest.fileSize)}",
                    "সর্বশেষ উপলব্ধ: v${latest.versionName} (Build ${latest.versionCode}) • ${AppUpdateConfig.formatBytes(latest.fileSize)}",
                    isBangla
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (hasNewerUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (hasNewerUpdate) FontWeight.SemiBold else FontWeight.Normal
            )
        }

        val statusLine = uiState.lastErrorMessage ?: uiState.statusMessage ?: when {
            !uiState.hostingConfigured -> tr(
                "Update server URL pending configuration.",
                "আপডেট সার্ভারের URL এখনও কনফিগার করা হয়নি।",
                isBangla
            )
            hasNewerUpdate -> tr(
                "A newer version is ready to download.",
                "একটি নতুন সংস্করণ ডাউনলোডের জন্য প্রস্তুত।",
                isBangla
            )
            else -> tr("App is up to date.", "অ্যাপটি সর্বশেষ সংস্করণে আছে।", isBangla)
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = statusLine,
            style = MaterialTheme.typography.bodySmall,
            color = if (uiState.lastErrorMessage != null) SemanticDanger else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("update_status_text")
        )

        uiState.lastCheckedAtMillis?.let { checkedAt ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${tr("Last checked", "সর্বশেষ যাচাই", isBangla)}: ${formatTimestamp(checkedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (uiState.downloadState is ApkDownloadState.Downloading) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { uiState.downloadState.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${(uiState.downloadState.progressFraction * 100).toInt()}% • ${
                    AppUpdateConfig.formatBytes(uiState.downloadState.bytesRead)
                } / ${AppUpdateConfig.formatBytes(uiState.downloadState.totalBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCheckForUpdates,
                enabled = !uiState.isChecking && uiState.downloadState !is ApkDownloadState.Downloading,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("check_for_updates_button")
            ) {
                if (uiState.isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(tr("Check for Updates", "আপডেট খুঁজুন", isBangla))
            }

            if (uiState.downloadState is ApkDownloadState.Downloading) {
                OutlinedButton(
                    onClick = onCancelDownload,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("card_cancel_download_button")
                ) {
                    Text(tr("Cancel", "বাতিল", isBangla))
                }
            } else if (hasNewerUpdate) {
                Button(
                    onClick = onStartUpdate,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("card_update_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(tr("Update", "আপডেট", isBangla))
                }
            }
        }
    }
}

private fun formatTimestamp(millis: Long): String {
    return try {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(millis))
    } catch (_: Exception) {
        ""
    }
}
