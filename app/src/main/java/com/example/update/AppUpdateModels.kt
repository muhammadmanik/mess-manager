package com.example.update

import com.example.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object AppUpdateConfig {
    const val DEFAULT_CHECK_INTERVAL_MILLIS: Long = 24L * 60L * 60L * 1000L
    const val MAX_REASONABLE_APK_BYTES: Long = 500L * 1024L * 1024L // 500 MB
    const val STORAGE_BUFFER_BYTES: Long = 10L * 1024L * 1024L // 10 MB safety buffer

    private val PLACEHOLDER_HOST_MARKERS = listOf(
        "REPLACE-WITH-YOUR-R2-DOMAIN",
        "YOUR-DOMAIN",
        "example.com",
        "example.org"
    )

    fun defaultMetadataUrl(): String = BuildConfig.UPDATE_METADATA_URL.trim()

    fun isValidHttpsUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        if (clean.any { it.isWhitespace() }) return false
        return try {
            val uri = URI(clean)
            uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() &&
                !isPlaceholderUrl(clean)
        } catch (_: Exception) {
            false
        }
    }

    fun isPlaceholderUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return true
        return PLACEHOLDER_HOST_MARKERS.any { marker ->
            clean.contains(marker, ignoreCase = true)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}

data class AppUpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val minimumSupportedVersion: Long,
    val forceUpdate: Boolean,
    val releaseTitle: String,
    val releaseNotes: List<String>,
    val apkUrl: String,
    val sha256: String,
    val fileSize: Long,
    val publishedAt: String
) {
    fun toJsonString(): String {
        val obj = JSONObject()
        obj.put("versionCode", versionCode)
        obj.put("versionName", versionName)
        obj.put("minimumSupportedVersion", minimumSupportedVersion)
        obj.put("forceUpdate", forceUpdate)
        obj.put("releaseTitle", releaseTitle)
        obj.put("releaseNotes", JSONArray(releaseNotes))
        obj.put("apkUrl", apkUrl)
        obj.put("sha256", sha256)
        obj.put("fileSize", fileSize)
        obj.put("publishedAt", publishedAt)
        return obj.toString()
    }
}

enum class UpdateRequirement {
    NONE,
    OPTIONAL,
    MANDATORY
}

data class CachedMandatoryPolicy(
    val requiredVersionCode: Long,
    val minimumSupportedVersion: Long,
    val forceUpdate: Boolean,
    val metadata: AppUpdateInfo
)

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(
        val bytesRead: Long,
        val totalBytes: Long,
        val progressFraction: Float
    ) : ApkDownloadState
    data object Verifying : ApkDownloadState
    data class PermissionRequired(
        val apkFilePath: String,
        val info: AppUpdateInfo
    ) : ApkDownloadState
    data class ReadyToInstall(
        val apkFilePath: String,
        val info: AppUpdateInfo
    ) : ApkDownloadState
    data class AwaitingInstallerResult(
        val apkFilePath: String,
        val info: AppUpdateInfo
    ) : ApkDownloadState
    data class Failed(
        val message: String,
        val canRetry: Boolean = true,
        val canOpenSettings: Boolean = false
    ) : ApkDownloadState
}

data class UpdateUiState(
    val installedVersionCode: Long,
    val installedVersionName: String,
    val metadataUrl: String,
    val hostingConfigured: Boolean,
    val isChecking: Boolean = false,
    val lastCheckedAtMillis: Long? = null,
    val latestMetadata: AppUpdateInfo? = null,
    val requirement: UpdateRequirement = UpdateRequirement.NONE,
    val dismissedOptionalVersionCode: Long? = null,
    val downloadState: ApkDownloadState = ApkDownloadState.Idle,
    val statusMessage: String? = null,
    val lastErrorMessage: String? = null
) {
    val shouldShowModalDialog: Boolean
        get() = when (requirement) {
            UpdateRequirement.MANDATORY -> latestMetadata != null
            UpdateRequirement.OPTIONAL -> latestMetadata != null &&
                dismissedOptionalVersionCode != latestMetadata.versionCode
            UpdateRequirement.NONE -> false
        }
}

data class UpdateDecision(
    val requirement: UpdateRequirement,
    val info: AppUpdateInfo?
)

object AppUpdateDecisionEngine {
    fun evaluate(
        installedVersionCode: Long,
        remote: AppUpdateInfo?,
        cachedMandatoryPolicy: CachedMandatoryPolicy?,
        serverReachable: Boolean
    ): UpdateDecision {
        if (remote != null) {
            if (remote.versionCode <= installedVersionCode) {
                return UpdateDecision(UpdateRequirement.NONE, remote)
            }
            val isMandatory = remote.forceUpdate || installedVersionCode < remote.minimumSupportedVersion
            return UpdateDecision(
                requirement = if (isMandatory) UpdateRequirement.MANDATORY else UpdateRequirement.OPTIONAL,
                info = remote
            )
        }

        if (!serverReachable && cachedMandatoryPolicy != null) {
            val cached = cachedMandatoryPolicy.metadata
            val stillBelowTarget = installedVersionCode < cached.versionCode
            val stillViolatesPolicy = cachedMandatoryPolicy.forceUpdate ||
                installedVersionCode < cachedMandatoryPolicy.minimumSupportedVersion
            if (stillBelowTarget && stillViolatesPolicy) {
                return UpdateDecision(UpdateRequirement.MANDATORY, cached)
            }
        }

        return UpdateDecision(UpdateRequirement.NONE, null)
    }
}

object UpdateMetadataParser {
    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")
    private val ISO_TIMESTAMP_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
    )

    fun parse(rawJson: String): Result<AppUpdateInfo> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("Update metadata response is empty."))
        }
        return try {
            val obj = JSONObject(rawJson)

            val versionCode = readStrictWholeNumber(obj, "versionCode")
                ?: return Result.failure(IllegalArgumentException("Invalid or missing versionCode."))
            if (versionCode <= 0L) {
                return Result.failure(IllegalArgumentException("versionCode must be positive."))
            }

            val versionName = (obj.opt("versionName") as? String)?.trim().orEmpty()
            if (versionName.isEmpty() || versionName.length > 64) {
                return Result.failure(IllegalArgumentException("Invalid or missing versionName."))
            }

            val minimumSupportedVersion = readStrictWholeNumber(obj, "minimumSupportedVersion")
                ?: return Result.failure(IllegalArgumentException("Invalid or missing minimumSupportedVersion."))
            if (minimumSupportedVersion < 1L || minimumSupportedVersion > versionCode) {
                return Result.failure(IllegalArgumentException("minimumSupportedVersion must be between 1 and versionCode."))
            }

            val forceUpdateRaw = obj.opt("forceUpdate")
            if (forceUpdateRaw !is Boolean) {
                return Result.failure(IllegalArgumentException("forceUpdate must be a boolean."))
            }

            val releaseTitle = (obj.opt("releaseTitle") as? String)?.trim().orEmpty()
                .ifEmpty { "New Update Available" }

            val notesArray = obj.opt("releaseNotes") as? JSONArray
                ?: return Result.failure(IllegalArgumentException("releaseNotes must be a string array."))
            val releaseNotes = mutableListOf<String>()
            for (i in 0 until notesArray.length()) {
                val item = notesArray.opt(i) as? String
                    ?: return Result.failure(IllegalArgumentException("releaseNotes must contain only strings."))
                val clean = item.trim()
                if (clean.isNotEmpty()) {
                    releaseNotes.add(clean)
                }
            }

            val apkUrl = (obj.opt("apkUrl") as? String)?.trim().orEmpty()
            if (!AppUpdateConfig.isValidHttpsUrl(apkUrl)) {
                return Result.failure(IllegalArgumentException("apkUrl must be a valid HTTPS URL."))
            }

            val sha256 = (obj.opt("sha256") as? String)?.trim()?.lowercase(Locale.US).orEmpty()
            if (!SHA256_REGEX.matches(sha256)) {
                return Result.failure(IllegalArgumentException("sha256 must be a valid 64-character hex digest."))
            }

            val fileSize = readStrictWholeNumber(obj, "fileSize")
                ?: return Result.failure(IllegalArgumentException("Invalid or missing fileSize."))
            if (fileSize !in 1L..AppUpdateConfig.MAX_REASONABLE_APK_BYTES) {
                return Result.failure(IllegalArgumentException("fileSize must be positive and within safe limits."))
            }

            val publishedAt = (obj.opt("publishedAt") as? String)?.trim().orEmpty()
            if (!isValidIsoTimestamp(publishedAt)) {
                return Result.failure(IllegalArgumentException("publishedAt must be a valid ISO-8601 timestamp."))
            }

            Result.success(
                AppUpdateInfo(
                    versionCode = versionCode,
                    versionName = versionName,
                    minimumSupportedVersion = minimumSupportedVersion,
                    forceUpdate = forceUpdateRaw,
                    releaseTitle = releaseTitle,
                    releaseNotes = releaseNotes,
                    apkUrl = apkUrl,
                    sha256 = sha256,
                    fileSize = fileSize,
                    publishedAt = publishedAt
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Malformed update metadata JSON.", e))
        }
    }

    private fun readStrictWholeNumber(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.opt(key) ?: return null
        return when (value) {
            is Int -> value.toLong()
            is Long -> value
            else -> null
        }
    }

    fun isValidIsoTimestamp(value: String): Boolean {
        if (value.isBlank()) return false
        for (pattern in ISO_TIMESTAMP_PATTERNS) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val parsed = fmt.parse(value)
                if (parsed != null) return true
            } catch (_: Exception) {
            }
        }
        return false
    }
}
