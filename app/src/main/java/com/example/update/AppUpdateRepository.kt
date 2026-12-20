package com.example.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class MetadataFetchResult {
    data class Success(val info: AppUpdateInfo) : MetadataFetchResult()
    data class InvalidMetadata(val message: String) : MetadataFetchResult()
    data class NetworkError(val message: String, val isHttpError: Boolean = false) : MetadataFetchResult()
    data object NotConfigured : MetadataFetchResult()
}

class AppUpdateRepository(
    private val metadataUrl: String = AppUpdateConfig.defaultMetadataUrl(),
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val maxRetries: Int = 2,
    private val retryDelayMillis: Long = 600L
) {
    fun isConfigured(): Boolean = AppUpdateConfig.isValidHttpsUrl(metadataUrl)

    suspend fun fetchLatestMetadata(): MetadataFetchResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext MetadataFetchResult.NotConfigured
        }

        val request = Request.Builder()
            .url(metadataUrl)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache, no-store, max-age=0")
            .get()
            .build()

        var lastError: IOException? = null
        for (attempt in 0..maxRetries) {
            try {
                client.newCall(request).execute().use { response ->
                    val code = response.code
                    if (!response.isSuccessful) {
                        val isRetryable = code >= 500 || code == 429
                        if (!isRetryable || attempt == maxRetries) {
                            return@withContext MetadataFetchResult.NetworkError(
                                message = "Update server returned HTTP $code.",
                                isHttpError = true
                            )
                        }
                    } else {
                        val body = response.body?.string().orEmpty()
                        return@withContext UpdateMetadataParser.parse(body).fold(
                            onSuccess = { MetadataFetchResult.Success(it) },
                            onFailure = { err ->
                                MetadataFetchResult.InvalidMetadata(
                                    err.message ?: "Invalid update metadata."
                                )
                            }
                        )
                    }
                }
            } catch (e: IOException) {
                lastError = e
                if (attempt == maxRetries) {
                    return@withContext MetadataFetchResult.NetworkError(
                        message = e.localizedMessage ?: "Unable to reach update server."
                    )
                }
            }
            if (retryDelayMillis > 0L) {
                delay(retryDelayMillis * (attempt + 1))
            }
        }

        MetadataFetchResult.NetworkError(
            message = lastError?.localizedMessage ?: "Unable to reach update server."
        )
    }

    companion object {
        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
