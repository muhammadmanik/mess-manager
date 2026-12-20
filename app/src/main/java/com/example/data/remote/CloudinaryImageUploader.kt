package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CloudinaryUploadResult(
    val secureUrl: String,
    val publicId: String
)

interface ProfileImageUploader {
    suspend fun uploadCustomerProfileImage(
        uid: String,
        imageBytes: ByteArray,
        onProgress: (Float) -> Unit = {}
    ): CloudinaryUploadResult
}

class CloudinaryImageUploader(
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val uploadEndpoint: String = UPLOAD_ENDPOINT
) : ProfileImageUploader {

    init {
        require(uploadEndpoint.startsWith("https://")) {
            "Cloudinary upload endpoint must use HTTPS."
        }
    }

    override suspend fun uploadCustomerProfileImage(
        uid: String,
        imageBytes: ByteArray,
        onProgress: (Float) -> Unit
    ): CloudinaryUploadResult {
        require(uid.isNotBlank()) { "Authenticated customer UID is required for upload." }
        require(imageBytes.isNotEmpty() && imageBytes.size <= MAX_UPLOAD_BYTES) {
            "Profile photo must be a valid image under 4 MB."
        }

        val uniquePublicId = buildUniquePublicId(uid)
        val fileBody = ProgressBytesRequestBody(
            bytes = imageBytes,
            mediaType = "image/jpeg".toMediaType(),
            onProgress = onProgress
        )

        val multipartBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("upload_preset", UPLOAD_PRESET)
            .addFormDataPart("folder", ASSET_FOLDER)
            .addFormDataPart("public_id", uniquePublicId)
            .addFormDataPart("file", "$uniquePublicId.jpg", fileBody)
            .build()

        val request = Request.Builder()
            .url(uploadEndpoint)
            .post(multipartBody)
            .build()

        return withContext(Dispatchers.IO) {
            onProgress(0.05f)
            val responseBody = executeCall(request)
            val result = parseUploadResponse(responseBody)
            onProgress(1f)
            result
        }
    }

    private suspend fun executeCall(request: Request): String =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isCancelled) return
                    cont.resumeWithException(
                        IOException("Network error while uploading profile photo. Please check your connection and retry.", e)
                    )
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val bodyText = res.body?.string().orEmpty()
                        if (!res.isSuccessful) {
                            val apiMessage = extractCloudinaryErrorMessage(bodyText)
                            val msg = apiMessage ?: "Photo upload failed (HTTP ${res.code}). Please try again."
                            cont.resumeWithException(IOException(msg))
                            return
                        }
                        cont.resume(bodyText)
                    }
                }
            })
        }

    companion object {
        const val CLOUD_NAME = "dvraggvuu"
        const val UPLOAD_PRESET = "mess_customer_profiles"
        const val ASSET_FOLDER = "mess_customer_profiles"
        const val UPLOAD_ENDPOINT = "https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload"
        private const val MAX_UPLOAD_BYTES = 4 * 1024 * 1024

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        fun buildUniquePublicId(
            uid: String,
            timestampMillis: Long = System.currentTimeMillis(),
            uniqueSuffix: String = UUID.randomUUID().toString().replace("-", "").take(12)
        ): String {
            val safeUid = uid.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "user" }.take(64)
            return "profile_${safeUid}_${timestampMillis}_$uniqueSuffix"
        }

        fun parseUploadResponse(responseJson: String): CloudinaryUploadResult {
            val root = try {
                SimpleJsonParser(responseJson).parseObject()
            } catch (e: Exception) {
                throw IOException("Invalid response from Cloudinary upload server.", e)
            }
            val secureUrl = (root["secure_url"] as? String)?.trim().orEmpty()
            val publicId = (root["public_id"] as? String)?.trim().orEmpty()
            if (!secureUrl.startsWith("https://")) {
                throw IOException("Cloudinary did not return a valid HTTPS image URL.")
            }
            if (publicId.isBlank()) {
                throw IOException("Cloudinary did not return a valid image public ID.")
            }
            return CloudinaryUploadResult(
                secureUrl = secureUrl,
                publicId = publicId
            )
        }

        @Suppress("UNCHECKED_CAST")
        fun extractCloudinaryErrorMessage(responseJson: String): String? {
            if (responseJson.isBlank()) return null
            return try {
                val root = SimpleJsonParser(responseJson).parseObject()
                val errObj = root["error"] as? Map<*, *>
                (errObj?.get("message") as? String)?.trim()?.takeIf { it.isNotEmpty() }
            } catch (_: Exception) {
                null
            }
        }
    }
}

private class ProgressBytesRequestBody(
    private val bytes: ByteArray,
    private val mediaType: MediaType,
    private val onProgress: (Float) -> Unit
) : RequestBody() {
    override fun contentType(): MediaType = mediaType

    override fun contentLength(): Long = bytes.size.toLong()

    override fun writeTo(sink: BufferedSink) {
        val total = bytes.size.toLong().coerceAtLeast(1L)
        var uploaded = 0L
        val chunkSize = 8192
        var offset = 0
        while (offset < bytes.size) {
            val count = minOf(chunkSize, bytes.size - offset)
            sink.write(bytes, offset, count)
            offset += count
            uploaded += count
            val fraction = (uploaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) * 0.9f + 0.05f
            onProgress(fraction.coerceIn(0.05f, 0.95f))
        }
    }
}

private class SimpleJsonParser(private val input: String) {
    private var index = 0

    fun parseObject(): Map<String, Any?> {
        skipWhitespace()
        if (peek() != '{') throw IllegalArgumentException("Expected JSON object")
        index++
        val map = linkedMapOf<String, Any?>()
        skipWhitespace()
        if (peek() == '}') {
            index++
            return map
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            if (peek() != ':') throw IllegalArgumentException("Expected ':'")
            index++
            val value = parseValue()
            map[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                '}' -> {
                    index++
                    return map
                }
                else -> throw IllegalArgumentException("Expected ',' or '}'")
            }
        }
    }

    private fun parseValue(): Any? {
        skipWhitespace()
        return when (val ch = peek()) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> consumeLiteral("true", true)
            'f' -> consumeLiteral("false", false)
            'n' -> consumeLiteral("null", null)
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected character '$ch'")
        }
    }

    private fun parseArray(): List<Any?> {
        index++
        val list = mutableListOf<Any?>()
        skipWhitespace()
        if (peek() == ']') {
            index++
            return list
        }
        while (true) {
            list.add(parseValue())
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                ']' -> {
                    index++
                    return list
                }
                else -> throw IllegalArgumentException("Expected ',' or ']'")
            }
        }
    }

    private fun parseString(): String {
        if (peek() != '"') throw IllegalArgumentException("Expected '\"'")
        index++
        val sb = StringBuilder()
        while (index < input.length) {
            val ch = input[index++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (index >= input.length) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = input[index++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (index + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                            val code = input.substring(index, index + 4).toInt(16)
                            sb.append(code.toChar())
                            index += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = index
        if (peek() == '-') index++
        while (index < input.length && input[index] in '0'..'9') index++
        var isFloat = false
        if (index < input.length && input[index] == '.') {
            isFloat = true
            index++
            while (index < input.length && input[index] in '0'..'9') index++
        }
        if (index < input.length && (input[index] == 'e' || input[index] == 'E')) {
            isFloat = true
            index++
            if (index < input.length && (input[index] == '+' || input[index] == '-')) index++
            while (index < input.length && input[index] in '0'..'9') index++
        }
        val raw = input.substring(start, index)
        return if (isFloat) raw.toDouble() else raw.toLong()
    }

    private fun <T> consumeLiteral(expected: String, value: T): T {
        if (!input.startsWith(expected, index)) {
            throw IllegalArgumentException("Expected $expected")
        }
        index += expected.length
        return value
    }

    private fun skipWhitespace() {
        while (index < input.length && input[index].isWhitespace()) {
            index++
        }
    }

    private fun peek(): Char {
        if (index >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
        return input[index]
    }
}
