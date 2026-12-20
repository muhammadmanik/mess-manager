package com.example.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale

data class ArchivePackageMetadata(
    val packageName: String,
    val versionCode: Long,
    val signingCertSha256s: Set<String>
)

fun interface ArchivePackageInspector {
    fun inspect(context: Context, apkFile: File): ArchivePackageMetadata?
}

object ApkVerificationHelper {

    val defaultArchiveInspector = ArchivePackageInspector { context, apkFile ->
        readArchiveMetadata(context, apkFile)
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        FileInputStream(file).use { input ->
            var read = input.read(buffer)
            while (read != -1) {
                digest.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun verifyFileIntegrity(
        file: File,
        expectedSize: Long,
        expectedSha256: String
    ): Result<Unit> {
        if (!file.exists() || !file.isFile) {
            return Result.failure(IllegalStateException("Downloaded APK file was not found."))
        }
        val actualSize = file.length()
        if (actualSize != expectedSize) {
            return Result.failure(
                IllegalStateException(
                    "Downloaded APK size mismatch (expected $expectedSize bytes, got $actualSize bytes)."
                )
            )
        }
        val actualHash = computeSha256(file)
        if (!actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
            return Result.failure(
                SecurityException("Downloaded APK checksum verification failed (SHA-256 mismatch).")
            )
        }
        return Result.success(Unit)
    }

    fun getInstalledVersionCode(context: Context): Long {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            extractVersionCode(info)
        } catch (_: Exception) {
            1L
        }
    }

    fun getInstalledVersionName(context: Context): String {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    fun getInstalledSigningCertSha256Set(context: Context): Set<String> {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
            extractCertSha256Set(info)
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun readArchiveMetadata(context: Context, apkFile: File): ArchivePackageMetadata? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(flags)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        PackageManager.GET_SIGNING_CERTIFICATES
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.GET_SIGNATURES
                )
            } ?: return null

            val pkgName = info.packageName ?: return null
            ArchivePackageMetadata(
                packageName = pkgName,
                versionCode = extractVersionCode(info),
                signingCertSha256s = extractCertSha256Set(info)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun verifyDownloadedApkPackage(
        context: Context,
        apkFile: File,
        expectedPackageName: String,
        expectedVersionCode: Long,
        installedVersionCode: Long,
        installedCertSha256s: Set<String> = getInstalledSigningCertSha256Set(context),
        inspector: ArchivePackageInspector = defaultArchiveInspector
    ): Result<ArchivePackageMetadata> {
        val archive = inspector.inspect(context, apkFile)
            ?: return Result.failure(
                IllegalStateException("Downloaded file is not a valid Android APK package.")
            )
        if (archive.packageName != expectedPackageName) {
            return Result.failure(
                SecurityException(
                    "APK package ID mismatch (expected $expectedPackageName, found ${archive.packageName})."
                )
            )
        }
        if (archive.versionCode != expectedVersionCode) {
            return Result.failure(
                IllegalStateException(
                    "APK versionCode mismatch (expected $expectedVersionCode, found ${archive.versionCode})."
                )
            )
        }
        if (archive.versionCode <= installedVersionCode) {
            return Result.failure(
                IllegalStateException(
                    "APK version (${archive.versionCode}) is not newer than installed version ($installedVersionCode)."
                )
            )
        }
        if (installedCertSha256s.isEmpty() || archive.signingCertSha256s.isEmpty()) {
            return Result.failure(
                SecurityException("Unable to verify APK signing certificate compatibility.")
            )
        }
        val compatible = archive.signingCertSha256s.any { it in installedCertSha256s }
        if (!compatible) {
            return Result.failure(
                SecurityException(
                    "APK signing certificate does not match the currently installed app."
                )
            )
        }
        return Result.success(archive)
    }

    private fun extractVersionCode(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    private fun extractCertSha256Set(info: PackageInfo): Set<String> {
        val signatures = mutableListOf<Signature>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                si.apkContentsSigners?.let { signatures.addAll(it) }
                si.signingCertificateHistory?.let { signatures.addAll(it) }
            }
        }
        if (signatures.isEmpty()) {
            @Suppress("DEPRECATION")
            info.signatures?.let { signatures.addAll(it) }
        }
        return signatures.map { sha256Hex(it.toByteArray()) }.toSet()
    }
}
