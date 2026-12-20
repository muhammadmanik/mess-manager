package com.example.update

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AppUpdateManager(
    private val context: Context,
    private val preferences: AppUpdatePreferences = AppUpdatePreferences(context),
    private val repository: AppUpdateRepository = AppUpdateRepository(),
    private val downloadManager: ApkDownloadManager = ApkDownloadManager(context),
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val installedVersionCodeProvider: () -> Long = {
        ApkVerificationHelper.getInstalledVersionCode(context)
    },
    private val installedVersionNameProvider: () -> String = {
        ApkVerificationHelper.getInstalledVersionName(context)
    },
    private val canRequestInstallsProvider: () -> Boolean = {
        ApkInstaller.canRequestPackageInstalls(context)
    },
    ioDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val checkMutex = Mutex()
    private var downloadJob: Job? = null

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private fun buildInitialState(): UpdateUiState {
        val installedCode = installedVersionCodeProvider()
        val installedName = installedVersionNameProvider()
        val cachedLatest = preferences.getCachedLatestMetadata()
        val cachedMandatory = preferences.getCachedMandatoryPolicy()
        val dismissedVersion = preferences.getDismissedOptionalVersionCode()
        val lastCheckedAt = preferences.getLastCheckTimestampMillis().takeIf { it > 0L }

        val offlineMandatory = AppUpdateDecisionEngine.evaluate(
            installedVersionCode = installedCode,
            remote = null,
            cachedMandatoryPolicy = cachedMandatory,
            serverReachable = false
        )

        val initialDecision = if (offlineMandatory.requirement == UpdateRequirement.MANDATORY) {
            offlineMandatory
        } else {
            val fromCached = AppUpdateDecisionEngine.evaluate(
                installedVersionCode = installedCode,
                remote = cachedLatest,
                cachedMandatoryPolicy = cachedMandatory,
                serverReachable = false
            )
            if (fromCached.info != null && fromCached.info.versionCode > installedCode) {
                fromCached
            } else {
                UpdateDecision(UpdateRequirement.NONE, cachedLatest)
            }
        }

        // Clear obsolete mandatory policy if user has already updated past it
        if (cachedMandatory != null && installedCode >= cachedMandatory.requiredVersionCode &&
            installedCode >= cachedMandatory.minimumSupportedVersion
        ) {
            preferences.clearMandatoryPolicy()
        }

        return UpdateUiState(
            installedVersionCode = installedCode,
            installedVersionName = installedName,
            metadataUrl = AppUpdateConfig.defaultMetadataUrl(),
            hostingConfigured = repository.isConfigured(),
            isChecking = false,
            lastCheckedAtMillis = lastCheckedAt,
            latestMetadata = initialDecision.info,
            requirement = initialDecision.requirement,
            dismissedOptionalVersionCode = dismissedVersion
        )
    }

    fun checkOnStartupIfDue() {
        val now = timeProvider()
        if (!repository.isConfigured()) {
            return
        }
        if (!preferences.shouldAutoCheck(now)) {
            return
        }
        scope.launch {
            performCheck(isManual = false)
        }
    }

    fun checkManually() {
        scope.launch {
            performCheck(isManual = true)
        }
    }

    suspend fun performCheck(isManual: Boolean) {
        if (!checkMutex.tryLock()) return
        try {
            val installedCode = installedVersionCodeProvider()
            val installedName = installedVersionNameProvider()

            _uiState.update {
                it.copy(
                    installedVersionCode = installedCode,
                    installedVersionName = installedName,
                    hostingConfigured = repository.isConfigured(),
                    isChecking = true,
                    lastErrorMessage = null
                )
            }

            if (!repository.isConfigured()) {
                _uiState.update {
                    it.copy(
                        isChecking = false,
                        statusMessage = if (isManual) {
                            "Update hosting URL is not configured yet. Set APP_UPDATE_METADATA_URL after configuring Cloudflare R2."
                        } else {
                            it.statusMessage
                        }
                    )
                }
                return
            }

            when (val result = repository.fetchLatestMetadata()) {
                is MetadataFetchResult.Success -> {
                    val now = timeProvider()
                    val info = result.info
                    preferences.recordCheckSuccess(now)
                    preferences.saveLatestValidMetadata(info)

                    val decision = AppUpdateDecisionEngine.evaluate(
                        installedVersionCode = installedCode,
                        remote = info,
                        cachedMandatoryPolicy = preferences.getCachedMandatoryPolicy(),
                        serverReachable = true
                    )

                    if (decision.requirement == UpdateRequirement.MANDATORY) {
                        preferences.saveMandatoryPolicy(info)
                    } else {
                        preferences.clearMandatoryPolicy()
                    }

                    val status = when {
                        decision.requirement == UpdateRequirement.MANDATORY ->
                            "Important update v${info.versionName} is required."
                        decision.requirement == UpdateRequirement.OPTIONAL ->
                            "Update v${info.versionName} is available."
                        else ->
                            "You are on the latest version (v$installedName)."
                    }

                    _uiState.update { current ->
                        current.copy(
                            installedVersionCode = installedCode,
                            installedVersionName = installedName,
                            isChecking = false,
                            lastCheckedAtMillis = now,
                            latestMetadata = info,
                            requirement = decision.requirement,
                            dismissedOptionalVersionCode = preferences.getDismissedOptionalVersionCode(),
                            statusMessage = status,
                            lastErrorMessage = null
                        )
                    }
                }

                is MetadataFetchResult.InvalidMetadata -> {
                    val now = timeProvider()
                    preferences.recordCheckFailure(now)
                    _uiState.update { current ->
                        // Invalid or corrupt metadata must NEVER falsely trigger a forced update.
                        current.copy(
                            isChecking = false,
                            lastCheckedAtMillis = now,
                            statusMessage = if (isManual) "Unable to read update information." else current.statusMessage,
                            lastErrorMessage = if (isManual) result.message else null
                        )
                    }
                }

                is MetadataFetchResult.NetworkError -> {
                    val now = timeProvider()
                    preferences.recordCheckFailure(now)
                    val offlineDecision = AppUpdateDecisionEngine.evaluate(
                        installedVersionCode = installedCode,
                        remote = null,
                        cachedMandatoryPolicy = preferences.getCachedMandatoryPolicy(),
                        serverReachable = false
                    )
                    _uiState.update { current ->
                        current.copy(
                            isChecking = false,
                            lastCheckedAtMillis = now,
                            latestMetadata = offlineDecision.info ?: current.latestMetadata,
                            requirement = if (offlineDecision.requirement == UpdateRequirement.MANDATORY) {
                                UpdateRequirement.MANDATORY
                            } else {
                                current.requirement
                            },
                            statusMessage = if (isManual) "Unable to check for updates right now." else current.statusMessage,
                            lastErrorMessage = if (isManual) result.message else null
                        )
                    }
                }

                MetadataFetchResult.NotConfigured -> {
                    _uiState.update {
                        it.copy(
                            isChecking = false,
                            hostingConfigured = false,
                            statusMessage = if (isManual) "Update hosting URL is not configured yet." else it.statusMessage
                        )
                    }
                }
            }
        } finally {
            checkMutex.unlock()
        }
    }

    fun dismissOptionalUpdate() {
        val state = _uiState.value
        if (state.requirement != UpdateRequirement.OPTIONAL) return
        val versionCode = state.latestMetadata?.versionCode ?: return
        preferences.setDismissedOptionalVersionCode(versionCode)
        _uiState.update {
            it.copy(dismissedOptionalVersionCode = versionCode)
        }
    }

    fun reopenAvailableUpdateDialog() {
        val state = _uiState.value
        if (state.latestMetadata == null || state.requirement == UpdateRequirement.NONE) return
        _uiState.update {
            it.copy(dismissedOptionalVersionCode = null)
        }
    }

    fun startUpdateDownload() {
        val state = _uiState.value
        val targetInfo = state.latestMetadata ?: return
        if (state.requirement == UpdateRequirement.NONE ||
            targetInfo.versionCode <= installedVersionCodeProvider()
        ) {
            return
        }
        if (downloadJob?.isActive == true) {
            return
        }

        // If already downloaded & verified on disk, proceed straight to permission/install check
        val existingVerified = downloadManager.findVerifiedCachedApk(targetInfo)
        if (existingVerified != null) {
            val nextDownloadState = if (canRequestInstallsProvider()) {
                ApkDownloadState.ReadyToInstall(existingVerified.absolutePath, targetInfo)
            } else {
                ApkDownloadState.PermissionRequired(existingVerified.absolutePath, targetInfo)
            }
            _uiState.update { it.copy(downloadState = nextDownloadState, lastErrorMessage = null) }
            return
        }

        downloadJob = scope.launch {
            _uiState.update {
                it.copy(
                    downloadState = ApkDownloadState.Downloading(
                        bytesRead = 0L,
                        totalBytes = targetInfo.fileSize,
                        progressFraction = 0f
                    ),
                    lastErrorMessage = null
                )
            }

            try {
                val result = downloadManager.downloadAndVerify(targetInfo) { progressState ->
                    _uiState.update { it.copy(downloadState = progressState) }
                }
                result.fold(
                    onSuccess = { verifiedApk ->
                        val nextState = if (canRequestInstallsProvider()) {
                            ApkDownloadState.ReadyToInstall(verifiedApk.absolutePath, targetInfo)
                        } else {
                            ApkDownloadState.PermissionRequired(verifiedApk.absolutePath, targetInfo)
                        }
                        _uiState.update { it.copy(downloadState = nextState, lastErrorMessage = null) }
                    },
                    onFailure = { error ->
                        if (error is CancellationException) {
                            _uiState.update { it.copy(downloadState = ApkDownloadState.Idle) }
                        } else {
                            val msg = error.message ?: "Failed to download or verify update."
                            _uiState.update {
                                it.copy(
                                    downloadState = ApkDownloadState.Failed(
                                        message = msg,
                                        canRetry = true,
                                        canOpenSettings = false
                                    ),
                                    lastErrorMessage = msg
                                )
                            }
                        }
                    }
                )
            } catch (_: CancellationException) {
                _uiState.update { it.copy(downloadState = ApkDownloadState.Idle) }
            }
        }
    }

    fun cancelDownload() {
        downloadManager.cancel()
        downloadJob?.cancel()
        downloadJob = null
        _uiState.update { it.copy(downloadState = ApkDownloadState.Idle) }
    }

    fun onUnknownSourcesPermissionReturned() {
        val state = _uiState.value
        val targetInfo = state.latestMetadata ?: return
        val apkPath = when (val ds = state.downloadState) {
            is ApkDownloadState.PermissionRequired -> ds.apkFilePath
            is ApkDownloadState.Failed -> downloadManager.findVerifiedCachedApk(targetInfo)?.absolutePath
            else -> null
        } ?: return

        if (canRequestInstallsProvider()) {
            _uiState.update {
                it.copy(
                    downloadState = ApkDownloadState.ReadyToInstall(apkPath, targetInfo),
                    lastErrorMessage = null
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    downloadState = ApkDownloadState.Failed(
                        message = "Install permission is still disabled. Allow \"Install unknown apps\" in Settings to continue.",
                        canRetry = true,
                        canOpenSettings = true
                    )
                )
            }
        }
    }

    fun markInstallerLaunched(apkFilePath: String, info: AppUpdateInfo) {
        _uiState.update {
            it.copy(downloadState = ApkDownloadState.AwaitingInstallerResult(apkFilePath, info))
        }
    }

    fun onInstallerActivityReturned(installerLaunchFailed: Boolean = false) {
        val current = _uiState.value
        val awaiting = current.downloadState as? ApkDownloadState.AwaitingInstallerResult
        val newInstalledCode = installedVersionCodeProvider()
        val newInstalledName = installedVersionNameProvider()
        val targetInfo = awaiting?.info ?: current.latestMetadata

        if (targetInfo != null && newInstalledCode >= targetInfo.versionCode) {
            preferences.clearMandatoryPolicy()
            _uiState.update {
                it.copy(
                    installedVersionCode = newInstalledCode,
                    installedVersionName = newInstalledName,
                    requirement = UpdateRequirement.NONE,
                    downloadState = ApkDownloadState.Idle,
                    statusMessage = "Updated to version v$newInstalledName.",
                    lastErrorMessage = null
                )
            }
            return
        }

        if (awaiting != null) {
            val msg = if (installerLaunchFailed) {
                "Could not open Android package installer on this device."
            } else {
                "Installation was cancelled or did not complete. Tap Update to install again."
            }
            _uiState.update {
                it.copy(
                    installedVersionCode = newInstalledCode,
                    installedVersionName = newInstalledName,
                    downloadState = ApkDownloadState.Failed(
                        message = msg,
                        canRetry = true,
                        canOpenSettings = !canRequestInstallsProvider()
                    ),
                    lastErrorMessage = msg
                )
            }
        }
    }
}
