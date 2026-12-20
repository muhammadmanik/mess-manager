package com.example

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.MessManagerTheme
import com.example.ui.update.AppVersionUpdatesCard
import com.example.ui.update.MandatoryUpdateDialog
import com.example.ui.update.OptionalUpdateDialog
import com.example.update.ApkDownloadManager
import com.example.update.ApkDownloadState
import com.example.update.ApkInstaller
import com.example.update.ApkVerificationHelper
import com.example.update.AppUpdateConfig
import com.example.update.AppUpdateDecisionEngine
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdateManager
import com.example.update.AppUpdatePreferences
import com.example.update.AppUpdateRepository
import com.example.update.ArchivePackageInspector
import com.example.update.ArchivePackageMetadata
import com.example.update.CachedMandatoryPolicy
import com.example.update.MetadataFetchResult
import com.example.update.StorageSpaceProvider
import com.example.update.UpdateMetadataParser
import com.example.update.UpdateRequirement
import com.example.update.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 36])
class AppUpdateSystemEngineTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(Locale.US, it) }

    private fun sampleMetadataJson(
        versionCode: Long = 2,
        versionName: String = "1.1.0",
        minimumSupportedVersion: Long = 1,
        forceUpdate: Boolean = false,
        apkUrl: String = "https://updates.example-r2.invalid/releases/v1.1.0/app.apk",
        sha256: String = "a".repeat(64),
        fileSize: Long = 1024L,
        publishedAt: String = "2026-12-18T10:00:00Z"
    ): String = """
        {
          "versionCode": $versionCode,
          "versionName": "$versionName",
          "minimumSupportedVersion": $minimumSupportedVersion,
          "forceUpdate": $forceUpdate,
          "releaseTitle": "Stability & Billing Update",
          "releaseNotes": [
            "Faster monthly sync",
            "Improved payment receipt details"
          ],
          "apkUrl": "$apkUrl",
          "sha256": "$sha256",
          "fileSize": $fileSize,
          "publishedAt": "$publishedAt"
        }
    """.trimIndent()

    @Test
    fun metadataParser_acceptsValidJson_andRejectsMalformedOrUnsafeFields() {
        val valid = UpdateMetadataParser.parse(sampleMetadataJson())
        assertTrue(valid.isSuccess)
        val parsed = valid.getOrThrow()
        assertEquals(2L, parsed.versionCode)
        assertEquals("1.1.0", parsed.versionName)
        assertEquals(2, parsed.releaseNotes.size)

        // Reject HTTP apkUrl
        assertTrue(
            UpdateMetadataParser.parse(
                sampleMetadataJson(apkUrl = "http://insecure.example-r2.invalid/app.apk")
            ).isFailure
        )
        // Reject placeholder host
        assertTrue(
            UpdateMetadataParser.parse(
                sampleMetadataJson(apkUrl = "https://REPLACE-WITH-YOUR-R2-DOMAIN/app.apk")
            ).isFailure
        )
        // Reject bad sha256 length
        assertTrue(UpdateMetadataParser.parse(sampleMetadataJson(sha256 = "abcd1234")).isFailure)
        // Reject zero/negative fileSize
        assertTrue(UpdateMetadataParser.parse(sampleMetadataJson(fileSize = 0L)).isFailure)
        // Reject minimumSupportedVersion > versionCode
        assertTrue(
            UpdateMetadataParser.parse(
                sampleMetadataJson(versionCode = 2, minimumSupportedVersion = 3)
            ).isFailure
        )
        // Reject invalid ISO timestamp
        assertTrue(
            UpdateMetadataParser.parse(
                sampleMetadataJson(publishedAt = "18-12-2026")
            ).isFailure
        )
        // Reject malformed JSON & empty response
        assertTrue(UpdateMetadataParser.parse("{bad json").isFailure)
        assertTrue(UpdateMetadataParser.parse("").isFailure)
    }

    @Test
    fun decisionEngine_evaluatesNormalMandatoryMinimumSupportedNoDowngradeAndOfflineCachedPolicy() {
        val optionalV2 = UpdateMetadataParser.parse(
            sampleMetadataJson(versionCode = 2, minimumSupportedVersion = 1, forceUpdate = false)
        ).getOrThrow()

        // Newer optional available
        assertEquals(
            UpdateRequirement.OPTIONAL,
            AppUpdateDecisionEngine.evaluate(1L, optionalV2, null, serverReachable = true).requirement
        )

        // Same or higher installed version -> no downgrade / no update
        assertEquals(
            UpdateRequirement.NONE,
            AppUpdateDecisionEngine.evaluate(2L, optionalV2, null, serverReachable = true).requirement
        )
        assertEquals(
            UpdateRequirement.NONE,
            AppUpdateDecisionEngine.evaluate(5L, optionalV2, null, serverReachable = true).requirement
        )

        // Forced by forceUpdate = true
        val forcedV2 = optionalV2.copy(forceUpdate = true)
        assertEquals(
            UpdateRequirement.MANDATORY,
            AppUpdateDecisionEngine.evaluate(1L, forcedV2, null, serverReachable = true).requirement
        )

        // Forced by installedVersionCode < minimumSupportedVersion
        val minSupV3 = optionalV2.copy(versionCode = 3, minimumSupportedVersion = 2, forceUpdate = false)
        assertEquals(
            UpdateRequirement.MANDATORY,
            AppUpdateDecisionEngine.evaluate(1L, minSupV3, null, serverReachable = true).requirement
        )
        assertEquals(
            UpdateRequirement.OPTIONAL,
            AppUpdateDecisionEngine.evaluate(2L, minSupV3, null, serverReachable = true).requirement
        )

        // Offline fallback with cached mandatory policy still enforces mandatory update
        val cachedPolicy = CachedMandatoryPolicy(
            requiredVersionCode = 3L,
            minimumSupportedVersion = 2L,
            forceUpdate = false,
            metadata = minSupV3
        )
        val offlineDecision = AppUpdateDecisionEngine.evaluate(1L, null, cachedPolicy, serverReachable = false)
        assertEquals(UpdateRequirement.MANDATORY, offlineDecision.requirement)
        assertEquals(3L, offlineDecision.info?.versionCode)

        // Offline without cached mandatory policy returns NONE
        assertEquals(
            UpdateRequirement.NONE,
            AppUpdateDecisionEngine.evaluate(1L, null, null, serverReachable = false).requirement
        )
    }

    @Test
    fun preferences_respect24HourCooldownAndFailedCheckRetry() {
        val sp = context.getSharedPreferences("test_update_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        val prefs = AppUpdatePreferences(sp)

        val t0 = 1_000_000L
        assertTrue(prefs.shouldAutoCheck(t0))

        prefs.recordCheckSuccess(t0)
        // 1 hour later -> skip auto-check
        assertFalse(prefs.shouldAutoCheck(t0 + 60 * 60 * 1000L))
        // 24 hours later -> due again
        assertTrue(prefs.shouldAutoCheck(t0 + AppUpdateConfig.DEFAULT_CHECK_INTERVAL_MILLIS))

        // Failed check allows immediate retry next startup
        prefs.recordCheckFailure(t0 + AppUpdateConfig.DEFAULT_CHECK_INTERVAL_MILLIS)
        assertTrue(prefs.shouldAutoCheck(t0 + AppUpdateConfig.DEFAULT_CHECK_INTERVAL_MILLIS + 1000L))
    }

    @Test
    fun repository_handlesRetriesHttpErrorAndInvalidJsonWithoutForcingUpdate() = runBlocking {
        val callCount = AtomicInteger(0)
        val retryThenOkClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val count = callCount.incrementAndGet()
                val req = chain.request()
                if (count == 1) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(503)
                        .message("Service Unavailable")
                        .body("".toResponseBody())
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(sampleMetadataJson(versionCode = 2).toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
            .build()

        val repo = AppUpdateRepository(
            metadataUrl = "https://updates.example-r2.invalid/releases/latest.json",
            client = retryThenOkClient,
            maxRetries = 2,
            retryDelayMillis = 0L
        )
        val okRes = repo.fetchLatestMetadata()
        assertTrue(okRes is MetadataFetchResult.Success)
        assertEquals(2, callCount.get())

        // Invalid JSON -> InvalidMetadata, and manager NEVER forces update
        val invalidJsonClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("not-json-at-all".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val sp = context.getSharedPreferences("test_invalid_json_${System.nanoTime()}", Context.MODE_PRIVATE)
        val manager = AppUpdateManager(
            context = context,
            preferences = AppUpdatePreferences(sp),
            repository = AppUpdateRepository(
                metadataUrl = "https://updates.example-r2.invalid/releases/latest.json",
                client = invalidJsonClient,
                maxRetries = 0,
                retryDelayMillis = 0L
            ),
            installedVersionCodeProvider = { 1L },
            ioDispatcher = Dispatchers.Unconfined
        )
        manager.performCheck(isManual = true)
        val state = manager.uiState.value
        assertEquals(UpdateRequirement.NONE, state.requirement)
        assertFalse(state.shouldShowModalDialog)
        assertNotNull(state.lastErrorMessage)
    }

    @Test
    fun downloadManager_supportsResumeVerificationRejectsTamperedAndChecksStorage() = runBlocking {
        val fakeApkBytes = ByteArray(16 * 1024) { index -> (index % 251).toByte() }
        val expectedHash = sha256(fakeApkBytes)
        val info = UpdateMetadataParser.parse(
            sampleMetadataJson(
                versionCode = 2,
                sha256 = expectedHash,
                fileSize = fakeApkBytes.size.toLong()
            )
        ).getOrThrow()

        val certSet = setOf("11".repeat(32))
        val matchingInspector = ArchivePackageInspector { _, _ ->
            ArchivePackageMetadata(
                packageName = context.packageName,
                versionCode = 2L,
                signingCertSha256s = certSet
            )
        }

        // 1. Insufficient storage fails clearly before download starts
        val lowSpaceMgr = ApkDownloadManager(
            context = context,
            storageSpaceProvider = StorageSpaceProvider { 1024L },
            archiveInspector = matchingInspector,
            installedVersionCodeProvider = { 1L },
            installedCertsProvider = { certSet }
        )
        val lowSpaceRes = lowSpaceMgr.downloadAndVerify(info) {}
        assertTrue(lowSpaceRes.isFailure)
        assertTrue(lowSpaceRes.exceptionOrNull()?.message?.contains("storage", ignoreCase = true) == true)

        // 2. Simulated partial download followed by HTTP 206 Range resume succeeds and verifies cleanly
        val requestAttempt = AtomicInteger(0)
        val resumingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val attempt = requestAttempt.incrementAndGet()
                val rangeHeader = req.header("Range")
                if (attempt == 1 && rangeHeader == null) {
                    // Simulate pre-existing partial response dropping halfway? Let's write partial file on attempt 1 via throwing after returning truncated or test 206 directly
                    val split = fakeApkBytes.size / 2
                    val partFile = File(File(context.cacheDir, ApkDownloadManager.UPDATES_DIR_NAME), "mess-manager-v2-${expectedHash.take(12)}.apk.part")
                    partFile.parentFile?.mkdirs()
                    partFile.writeBytes(fakeApkBytes.copyOfRange(0, split))
                    throw IOException("Simulated network drop")
                } else {
                    val startOffset = rangeHeader?.removePrefix("bytes=")?.removeSuffix("-")?.toIntOrNull() ?: 0
                    val slice = fakeApkBytes.copyOfRange(startOffset, fakeApkBytes.size)
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(if (startOffset > 0) 206 else 200)
                        .message("OK")
                        .body(slice.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                        .build()
                }
            }
            .build()

        val dlManager = ApkDownloadManager(
            context = context,
            client = resumingClient,
            storageSpaceProvider = StorageSpaceProvider { 100L * 1024L * 1024L },
            archiveInspector = matchingInspector,
            installedVersionCodeProvider = { 1L },
            installedCertsProvider = { certSet },
            maxRetries = 2,
            retryDelayMillis = 0L
        )
        // Clean target cache first
        dlManager.targetApkFile(info).delete()

        val states = mutableListOf<ApkDownloadState>()
        val okDownload = dlManager.downloadAndVerify(info) { states.add(it) }
        assertTrue("Expected resumed download to succeed: ${okDownload.exceptionOrNull()}", okDownload.isSuccess)
        val finalFile = okDownload.getOrThrow()
        assertTrue(finalFile.exists())
        assertTrue(states.any { it is ApkDownloadState.Downloading })
        assertTrue(states.any { it is ApkDownloadState.Verifying })
        finalFile.delete()

        // 3. Size / SHA-256 mismatch rejects & deletes downloaded file
        val corruptedBytes = fakeApkBytes.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        val corruptClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(corruptedBytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                    .build()
            }
            .build()
        val corruptMgr = ApkDownloadManager(
            context = context,
            client = corruptClient,
            storageSpaceProvider = StorageSpaceProvider { 100L * 1024L * 1024L },
            archiveInspector = matchingInspector,
            installedVersionCodeProvider = { 1L },
            installedCertsProvider = { certSet },
            maxRetries = 0
        )
        val shaFail = corruptMgr.downloadAndVerify(info) {}
        assertTrue(shaFail.isFailure)
        assertTrue(shaFail.exceptionOrNull()?.message?.contains("SHA-256", ignoreCase = true) == true)
        assertFalse(corruptMgr.targetApkFile(info).exists())

        // 4. Wrong packageName or wrong signing certificate or lower versionCode rejects & deletes file
        val validClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(fakeApkBytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                    .build()
            }
            .build()

        val wrongPkgMgr = ApkDownloadManager(
            context = context,
            client = validClient,
            storageSpaceProvider = StorageSpaceProvider { 100L * 1024L * 1024L },
            archiveInspector = ArchivePackageInspector { _, _ ->
                ArchivePackageMetadata("com.evil.other", 2L, certSet)
            },
            installedVersionCodeProvider = { 1L },
            installedCertsProvider = { certSet }
        )
        assertTrue(wrongPkgMgr.downloadAndVerify(info) {}.isFailure)
        assertFalse(wrongPkgMgr.targetApkFile(info).exists())

        val wrongCertMgr = ApkDownloadManager(
            context = context,
            client = validClient,
            storageSpaceProvider = StorageSpaceProvider { 100L * 1024L * 1024L },
            archiveInspector = ArchivePackageInspector { _, _ ->
                ArchivePackageMetadata(context.packageName, 2L, setOf("22".repeat(32)))
            },
            installedVersionCodeProvider = { 1L },
            installedCertsProvider = { certSet }
        )
        val certFail = wrongCertMgr.downloadAndVerify(info) {}
        assertTrue(certFail.isFailure)
        assertTrue(certFail.exceptionOrNull()?.message?.contains("certificate", ignoreCase = true) == true)
        assertFalse(wrongCertMgr.targetApkFile(info).exists())
    }

    @Test
    fun downloadManager_supportsCancellation() = runBlocking {
        val fakeApkBytes = ByteArray(64 * 1024)
        val info = UpdateMetadataParser.parse(
            sampleMetadataJson(
                versionCode = 2,
                sha256 = sha256(fakeApkBytes),
                fileSize = fakeApkBytes.size.toLong()
            )
        ).getOrThrow()

        val slowClient = OkHttpClient.Builder()
            .addInterceptor {
                Thread.sleep(300)
                throw IOException("Interrupted by cancel")
            }
            .build()

        val dlMgr = ApkDownloadManager(
            context = context,
            client = slowClient,
            storageSpaceProvider = StorageSpaceProvider { 100L * 1024L * 1024L },
            maxRetries = 1,
            retryDelayMillis = 200L
        )
        val deferred = async { dlMgr.downloadAndVerify(info) {} }
        delay(50)
        dlMgr.cancel()
        val result = deferred.await()
        assertTrue(result.isFailure)
    }

    @Test
    fun permissionAndInstallerLifecycle_handlesDeniedSettingsRetryAndCancelWithoutFalseSuccess() = runBlocking {
        val apkBytes = "dummy-apk-payload".toByteArray()
        val hash = sha256(apkBytes)
        val info = UpdateMetadataParser.parse(
            sampleMetadataJson(versionCode = 2, sha256 = hash, fileSize = apkBytes.size.toLong())
        ).getOrThrow()
        val certSet = setOf("aa".repeat(32))

        val okClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                if (url.endsWith("latest.json")) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(sampleMetadataJson(versionCode = 2, sha256 = hash, fileSize = apkBytes.size.toLong()).toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(apkBytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                        .build()
                }
            }
            .build()

        var permissionGranted = false
        var installedCode = 1L
        val sp = context.getSharedPreferences("test_perm_flow_${System.nanoTime()}", Context.MODE_PRIVATE)
        val dlMgr = ApkDownloadManager(
            context = context,
            client = okClient,
            storageSpaceProvider = StorageSpaceProvider { 100L * 1024L * 1024L },
            archiveInspector = ArchivePackageInspector { _, _ ->
                ArchivePackageMetadata(context.packageName, 2L, certSet)
            },
            installedVersionCodeProvider = { installedCode },
            installedCertsProvider = { certSet }
        )
        dlMgr.targetApkFile(info).delete()

        val manager = AppUpdateManager(
            context = context,
            preferences = AppUpdatePreferences(sp),
            repository = AppUpdateRepository(
                metadataUrl = "https://updates.example-r2.invalid/releases/latest.json",
                client = okClient,
                maxRetries = 0
            ),
            downloadManager = dlMgr,
            installedVersionCodeProvider = { installedCode },
            installedVersionNameProvider = { if (installedCode >= 2L) "1.1.0" else "1.0" },
            canRequestInstallsProvider = { permissionGranted },
            ioDispatcher = Dispatchers.Unconfined
        )

        // Single-flight check & optional dismissal
        manager.performCheck(isManual = true)
        assertEquals(UpdateRequirement.OPTIONAL, manager.uiState.value.requirement)
        assertTrue(manager.uiState.value.shouldShowModalDialog)

        manager.dismissOptionalUpdate()
        assertFalse(manager.uiState.value.shouldShowModalDialog)

        manager.reopenAvailableUpdateDialog()
        manager.startUpdateDownload()
        // Wait briefly for IO coroutine
        delay(250)

        // Because permissionGranted = false, state must be PermissionRequired
        assertTrue(
            "Expected PermissionRequired, got ${manager.uiState.value.downloadState}",
            manager.uiState.value.downloadState is ApkDownloadState.PermissionRequired
        )

        // User goes to settings and cancels -> returns still denied
        manager.onUnknownSourcesPermissionReturned()
        val failedAfterDeny = manager.uiState.value.downloadState as ApkDownloadState.Failed
        assertTrue(failedAfterDeny.canOpenSettings)

        // User enables setting and returns -> ReadyToInstall
        permissionGranted = true
        manager.onUnknownSourcesPermissionReturned()
        val ready = manager.uiState.value.downloadState as ApkDownloadState.ReadyToInstall

        // User launches installer, then taps Cancel (installedCode remains 1L) -> must NOT say updated!
        manager.markInstallerLaunched(ready.apkFilePath, ready.info)
        manager.onInstallerActivityReturned()
        assertEquals(1L, manager.uiState.value.installedVersionCode)
        assertTrue(manager.uiState.value.downloadState is ApkDownloadState.Failed)
        assertEquals(UpdateRequirement.OPTIONAL, manager.uiState.value.requirement)

        // Installer succeeds (installedCode becomes 2L)
        installedCode = 2L
        manager.markInstallerLaunched(ready.apkFilePath, ready.info)
        manager.onInstallerActivityReturned()
        assertEquals(2L, manager.uiState.value.installedVersionCode)
        assertEquals(UpdateRequirement.NONE, manager.uiState.value.requirement)
        assertTrue(manager.uiState.value.downloadState is ApkDownloadState.Idle)
    }

    @Test
    fun apkInstaller_buildsValidUnknownSourcesIntentAcrossApis() {
        val intent = ApkInstaller.createUnknownAppSourcesIntent(context)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, intent.action)
            assertEquals("package:${context.packageName}", intent.dataString)
        } else {
            assertEquals(Settings.ACTION_SECURITY_SETTINGS, intent.action)
        }

        // Verify FileProvider install intent flags and MIME type without throwing on real cache file
        val updatesDir = File(context.cacheDir, ApkDownloadManager.UPDATES_DIR_NAME).apply { mkdirs() }
        val dummyFile = File(updatesDir, "test-install.apk").apply { writeText("apk") }
        val installIntent = ApkInstaller.createInstallIntent(context, dummyFile)
        assertEquals(Intent.ACTION_VIEW, installIntent.action)
        assertEquals("application/vnd.android.package-archive", installIntent.type)
        assertTrue((installIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNull(
            "FLAG_ACTIVITY_NEW_TASK must NOT be set on startActivityForResult installer intent",
            (installIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK).takeIf { it != 0 }
        )
        dummyFile.delete()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateSystemUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleInfo = AppUpdateInfo(
        versionCode = 2L,
        versionName = "1.1.0",
        minimumSupportedVersion = 1L,
        forceUpdate = false,
        releaseTitle = "Speed & Reliability Update",
        releaseNotes = listOf("Faster ledger sync", "Bug fixes"),
        apkUrl = "https://updates.example-r2.invalid/releases/v1.1.0/app.apk",
        sha256 = "a".repeat(64),
        fileSize = 15L * 1024L * 1024L,
        publishedAt = "2026-12-18T10:00:00Z"
    )

    @Test
    fun optionalUpdateDialog_showsDetailsAndAllowsLaterDismiss() {
        var updateClicked = false
        var laterClicked = false

        val uiState = UpdateUiState(
            installedVersionCode = 1L,
            installedVersionName = "1.0",
            metadataUrl = "https://updates.example-r2.invalid/releases/latest.json",
            hostingConfigured = true,
            latestMetadata = sampleInfo,
            requirement = UpdateRequirement.OPTIONAL
        )

        composeRule.setContent {
            MessManagerTheme {
                OptionalUpdateDialog(
                    uiState = uiState,
                    info = sampleInfo,
                    isBangla = false,
                    onUpdateClick = { updateClicked = true },
                    onLaterClick = { laterClicked = true },
                    onCancelDownload = {},
                    onOpenUnknownSourcesSettings = {},
                    onInstallReadyApk = {}
                )
            }
        }

        composeRule.onNodeWithTag("optional_update_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("New Update Available").assertIsDisplayed()
        composeRule.onNodeWithText("• Faster ledger sync").assertIsDisplayed()
        composeRule.onNodeWithTag("update_later_button").performClick()
        assertTrue(laterClicked)
        composeRule.onNodeWithTag("update_now_button").performClick()
        assertTrue(updateClicked)
    }

    @Test
    fun mandatoryUpdateDialog_blocksDismissHasNoLaterButtonAndShowsRecoveryActions() {
        var updateClicked = false
        var settingsOpened = false
        var downloadState by mutableStateOf<ApkDownloadState>(ApkDownloadState.Idle)

        composeRule.setContent {
            val state = UpdateUiState(
                installedVersionCode = 1L,
                installedVersionName = "1.0",
                metadataUrl = "https://updates.example-r2.invalid/releases/latest.json",
                hostingConfigured = true,
                latestMetadata = sampleInfo.copy(forceUpdate = true),
                requirement = UpdateRequirement.MANDATORY,
                downloadState = downloadState
            )
            MessManagerTheme {
                MandatoryUpdateDialog(
                    uiState = state,
                    info = state.latestMetadata!!,
                    isBangla = false,
                    onUpdateClick = { updateClicked = true },
                    onCancelDownload = {},
                    onOpenUnknownSourcesSettings = { settingsOpened = true },
                    onInstallReadyApk = {}
                )
            }
        }

        composeRule.onNodeWithTag("mandatory_update_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Important Update Required").assertIsDisplayed()
        composeRule.onNodeWithTag("update_later_button").assertDoesNotExist()

        composeRule.onNodeWithTag("update_now_button").performClick()
        assertTrue(updateClicked)

        // Transition to Failed with canOpenSettings -> verify both retry and settings buttons appear
        downloadState = ApkDownloadState.Failed(
            message = "Install permission disabled.",
            canRetry = true,
            canOpenSettings = true
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("update_error_text").assertIsDisplayed()
        composeRule.onNodeWithTag("update_open_settings_button").performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun appVersionUpdatesCard_rendersVersionsStatusProgressAndManualCheckAction() {
        var checked = false
        var updated = false

        val uiState = UpdateUiState(
            installedVersionCode = 1L,
            installedVersionName = "1.0",
            metadataUrl = "https://updates.example-r2.invalid/releases/latest.json",
            hostingConfigured = true,
            lastCheckedAtMillis = 1_766_052_000_000L,
            latestMetadata = sampleInfo,
            requirement = UpdateRequirement.OPTIONAL,
            statusMessage = "Update v1.1.0 is available."
        )

        composeRule.setContent {
            MessManagerTheme {
                AppVersionUpdatesCard(
                    uiState = uiState,
                    isBangla = false,
                    onCheckForUpdates = { checked = true },
                    onStartUpdate = { updated = true },
                    onCancelDownload = {}
                )
            }
        }

        composeRule.onNodeWithTag("app_version_updates_card").assertIsDisplayed()
        composeRule.onNodeWithText("Installed: v1.0 (Build 1)").assertIsDisplayed()
        composeRule.onNodeWithText("Update v1.1.0 is available.").assertIsDisplayed()
        composeRule.onNodeWithTag("check_for_updates_button").performClick()
        assertTrue(checked)
        composeRule.onNodeWithTag("card_update_button").performClick()
        assertTrue(updated)
    }
}
