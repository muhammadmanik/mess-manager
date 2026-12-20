package com.example.update

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

fun interface StorageSpaceProvider {
    fun availableBytes(directory: File): Long
}

class ApkDownloadManager(
    private val context: Context,
    private val client: OkHttpClient = defaultDownloadClient(),
    private val storageSpaceProvider: StorageSpaceProvider = defaultStorageSpaceProvider,
    private val archiveInspector: ArchivePackageInspector = ApkVerificationHelper.defaultArchiveInspector,
    private val installedVersionCodeProvider: () -> Long = {
        ApkVerificationHelper.getInstalledVersionCode(context)
    },
    private val installedCertsProvider: () -> Set<String> = {
        ApkVerificationHelper.getInstalledSigningCertSha256Set(context)
    },
    private val maxRetries: Int = 2,
    private val retryDelayMillis: Long = 800L
) {
    private val downloadMutex = Mutex()
    private val activeCallRef = AtomicReference<Call?>(null)
    private val cancelledByUser = AtomicBoolean(false)

    fun updatesDirectory(): File {
        val dir = File(context.cacheDir, UPDATES_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun targetApkFile(info: AppUpdateInfo): File {
        val hashPrefix = info.sha256.take(12)
        return File(updatesDirectory(), "mess-manager-v${info.versionCode}-$hashPrefix.apk")
    }

    fun findVerifiedCachedApk(info: AppUpdateInfo): File? {
        val file = targetApkFile(info)
        if (!file.exists()) return null
        val integrity = ApkVerificationHelper.verifyFileIntegrity(file, info.fileSize, info.sha256)
        if (integrity.isFailure) {
            file.delete()
            return null
        }
        val pkgVerify = ApkVerificationHelper.verifyDownloadedApkPackage(
            context = context,
            apkFile = file,
            expectedPackageName = context.packageName,
            expectedVersionCode = info.versionCode,
            installedVersionCode = installedVersionCodeProvider(),
            installedCertSha256s = installedCertsProvider(),
            inspector = archiveInspector
        )
        if (pkgVerify.isFailure) {
            file.delete()
            return null
        }
        return file
    }

    fun cancel() {
        cancelledByUser.set(true)
        activeCallRef.getAndSet(null)?.cancel()
    }

    suspend fun downloadAndVerify(
        info: AppUpdateInfo,
        onStateChange: (ApkDownloadState) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!downloadMutex.tryLock()) {
            return@withContext Result.failure(IllegalStateException("An update download is already in progress."))
        }
        cancelledByUser.set(false)
        try {
            if (!AppUpdateConfig.isValidHttpsUrl(info.apkUrl)) {
                return@withContext Result.failure(
                    SecurityException("Update download blocked: APK URL must use HTTPS.")
                )
            }

            val dir = updatesDirectory()
            val finalFile = targetApkFile(info)
            val partFile = File(dir, "${finalFile.name}.part")

            // Fast-path: already verified on disk (e.g. returning from Unknown Sources settings)
            findVerifiedCachedApk(info)?.let { verifiedCached ->
                cleanupStaleUpdateFiles(dir, keepNames = setOf(verifiedCached.name))
                return@withContext Result.success(verifiedCached)
            }

            cleanupStaleUpdateFiles(dir, keepNames = setOf(finalFile.name, partFile.name))

            val existingPartSize = if (partFile.exists()) partFile.length() else 0L
            if (existingPartSize > info.fileSize) {
                partFile.delete()
            }

            val bytesStillNeeded = (info.fileSize - (if (partFile.exists()) partFile.length() else 0L))
                .coerceAtLeast(0L)
            val requiredFreeBytes = bytesStillNeeded + AppUpdateConfig.STORAGE_BUFFER_BYTES
            val availableFreeBytes = storageSpaceProvider.availableBytes(dir)
            if (availableFreeBytes < requiredFreeBytes) {
                return@withContext Result.failure(
                    IOException(
                        "Not enough storage space to download update. Free at least ${
                            AppUpdateConfig.formatBytes(requiredFreeBytes)
                        } and try again."
                    )
                )
            }

            var downloadCompleted = false
            var lastDownloadFailure: Exception? = null

            for (attempt in 0..maxRetries) {
                currentCoroutineContext().ensureActive()
                if (cancelledByUser.get()) {
                    partFile.delete()
                    return@withContext Result.failure(CancellationException("Download cancelled."))
                }

                try {
                    streamApkWithResume(info, partFile, onStateChange)
                    downloadCompleted = true
                    break
                } catch (ce: CancellationException) {
                    if (cancelledByUser.get()) {
                        partFile.delete()
                    }
                    throw ce
                } catch (e: IOException) {
                    lastDownloadFailure = e
                    if (cancelledByUser.get()) {
                        partFile.delete()
                        return@withContext Result.failure(CancellationException("Download cancelled."))
                    }
                    if (attempt == maxRetries) {
                        break
                    }
                    if (retryDelayMillis > 0L) {
                        delay(retryDelayMillis * (attempt + 1))
                    }
                } catch (e: Exception) {
                    lastDownloadFailure = e
                    break
                }
            }

            if (!downloadCompleted) {
                return@withContext Result.failure(
                    lastDownloadFailure ?: IOException("Failed to download APK update.")
                )
            }

            if (finalFile.exists()) {
                finalFile.delete()
            }
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            onStateChange(ApkDownloadState.Verifying)

            val integrityResult = ApkVerificationHelper.verifyFileIntegrity(
                file = finalFile,
                expectedSize = info.fileSize,
                expectedSha256 = info.sha256
            )
            if (integrityResult.isFailure) {
                finalFile.delete()
                partFile.delete()
                return@withContext Result.failure(
                    integrityResult.exceptionOrNull()
                        ?: SecurityException("APK integrity verification failed.")
                )
            }

            val packageResult = ApkVerificationHelper.verifyDownloadedApkPackage(
                context = context,
                apkFile = finalFile,
                expectedPackageName = context.packageName,
                expectedVersionCode = info.versionCode,
                installedVersionCode = installedVersionCodeProvider(),
                installedCertSha256s = installedCertsProvider(),
                inspector = archiveInspector
            )
            if (packageResult.isFailure) {
                finalFile.delete()
                partFile.delete()
                return@withContext Result.failure(
                    packageResult.exceptionOrNull()
                        ?: SecurityException("APK package verification failed.")
                )
            }

            Result.success(finalFile)
        } finally {
            activeCallRef.set(null)
            downloadMutex.unlock()
        }
    }

    private suspend fun streamApkWithResume(
        info: AppUpdateInfo,
        partFile: File,
        onStateChange: (ApkDownloadState) -> Unit
    ) {
        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        if (existingBytes == info.fileSize && info.fileSize > 0L) {
            onStateChange(ApkDownloadState.Downloading(info.fileSize, info.fileSize, 1f))
            return
        }
        if (existingBytes > info.fileSize) {
            partFile.delete()
            existingBytes = 0L
        }

        val requestBuilder = Request.Builder()
            .url(info.apkUrl)
            .header("Cache-Control", "no-cache")
            .get()
        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = client.newCall(requestBuilder.build())
        activeCallRef.set(call)

        try {
            call.execute().use { response ->
                if (response.code == 416 && existingBytes > 0L) {
                    // Range not satisfiable; clear partial file and retry from byte 0
                    partFile.delete()
                    throw IOException("Partial download out of range; restarting.")
                }
                if (!response.isSuccessful) {
                    throw IOException("Download failed with HTTP ${response.code}.")
                }

                val body = response.body ?: throw IOException("Download response body is empty.")
                val isPartialResume = response.code == 206 && existingBytes > 0L
                val append = isPartialResume
                if (!append && partFile.exists()) {
                    partFile.delete()
                    existingBytes = 0L
                }

                val contentLength = body.contentLength()
                if (contentLength > 0L) {
                    val expectedTotalFromServer = existingBytes + contentLength
                    if (expectedTotalFromServer != info.fileSize) {
                        throw IOException(
                            "Server APK size ($expectedTotalFromServer bytes) does not match expected size (${info.fileSize} bytes)."
                        )
                    }
                }

                var totalRead = existingBytes
                onStateChange(
                    ApkDownloadState.Downloading(
                        bytesRead = totalRead,
                        totalBytes = info.fileSize,
                        progressFraction = (totalRead.toFloat() / info.fileSize.toFloat()).coerceIn(0f, 1f)
                    )
                )

                val buffer = ByteArray(8192)
                var lastEmitAt = 0L
                body.byteStream().use { input ->
                    FileOutputStream(partFile, append).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            if (cancelledByUser.get()) {
                                throw CancellationException("Download cancelled.")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            totalRead += read
                            if (totalRead > info.fileSize) {
                                partFile.delete()
                                throw IOException("Downloaded stream exceeded expected APK file size.")
                            }
                            output.write(buffer, 0, read)

                            val now = System.currentTimeMillis()
                            if (now - lastEmitAt >= 80L || totalRead == info.fileSize) {
                                lastEmitAt = now
                                val fraction = (totalRead.toFloat() / info.fileSize.toFloat()).coerceIn(0f, 1f)
                                onStateChange(
                                    ApkDownloadState.Downloading(
                                        bytesRead = totalRead,
                                        totalBytes = info.fileSize,
                                        progressFraction = fraction
                                    )
                                )
                            }
                        }
                        output.flush()
                    }
                }
            }
        } finally {
            activeCallRef.compareAndSet(call, null)
        }
    }

    private fun cleanupStaleUpdateFiles(dir: File, keepNames: Set<String>) {
        dir.listFiles()?.forEach { child ->
            if (child.isFile && child.name !in keepNames) {
                child.delete()
            }
        }
    }

    companion object {
        const val UPDATES_DIR_NAME = "apk_updates"

        val defaultStorageSpaceProvider = StorageSpaceProvider { dir ->
            try {
                if (!dir.exists()) dir.mkdirs()
                StatFs(dir.absolutePath).availableBytes
            } catch (_: Exception) {
                0L
            }
        }

        fun defaultDownloadClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
