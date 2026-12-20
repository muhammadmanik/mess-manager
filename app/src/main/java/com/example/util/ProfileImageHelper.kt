package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object ProfileImageHelper {
    private const val MAX_DIMENSION_PX = 720
    private const val MAX_UPLOAD_BYTES = 3 * 1024 * 1024
    private const val MAX_RAW_INPUT_BYTES = 25 * 1024 * 1024

    private val SUPPORTED_MIME_TYPES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
        "image/heic",
        "image/heif",
        "image/bmp"
    )

    fun isSupportedImageMimeType(mimeType: String?): Boolean {
        val clean = mimeType?.trim()?.lowercase(Locale.US) ?: return false
        return clean in SUPPORTED_MIME_TYPES
    }

    suspend fun compressProfileImage(
        context: Context,
        uri: Uri
    ): ByteArray = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val declaredMime = resolver.getType(uri)?.trim()?.lowercase(Locale.US)
        if (declaredMime != null && (!declaredMime.startsWith("image/") || !isSupportedImageMimeType(declaredMime))) {
            throw IllegalArgumentException("Please select a supported image file (JPG, PNG, or WebP).")
        }

        val rawBytes = try {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: SecurityException) {
            throw IllegalArgumentException("Permission to read the selected image expired. Please choose the photo again.", e)
        } ?: throw IllegalArgumentException("Unable to read the selected image. Please choose the photo again.")

        if (rawBytes.isEmpty()) {
            throw IllegalArgumentException("The selected image file is empty.")
        }
        if (rawBytes.size > MAX_RAW_INPUT_BYTES) {
            throw IllegalArgumentException("Selected image is too large (max 25 MB).")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)

        val decodedMime = bounds.outMimeType?.trim()?.lowercase(Locale.US)
        if (decodedMime == null || !isSupportedImageMimeType(decodedMime)) {
            throw IllegalArgumentException("Please select a supported image file (JPG, PNG, or WebP).")
        }

        val srcWidth = bounds.outWidth
        val srcHeight = bounds.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) {
            throw IllegalArgumentException("Invalid or unsupported image file.")
        }

        var sampleSize = 1
        while (srcWidth / sampleSize > MAX_DIMENSION_PX * 2 || srcHeight / sampleSize > MAX_DIMENSION_PX * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Unable to decode the selected image.")

        val exifRotation = try {
            ByteArrayInputStream(rawBytes).use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
        } catch (_: Throwable) {
            0f
        }

        val oriented = if (exifRotation != 0f) {
            val matrix = Matrix().apply { postRotate(exifRotation) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated != decoded) decoded.recycle()
            rotated
        } else {
            decoded
        }

        val longest = max(oriented.width, oriented.height)
        val finalBitmap = if (longest > MAX_DIMENSION_PX) {
            val scale = MAX_DIMENSION_PX.toFloat() / longest.toFloat()
            val targetW = (oriented.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (oriented.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
            if (scaled != oriented) oriented.recycle()
            scaled
        } else {
            oriented
        }

        try {
            var quality = 82
            var bytes: ByteArray
            do {
                val out = ByteArrayOutputStream()
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                bytes = out.toByteArray()
                quality -= 12
            } while (bytes.size > MAX_UPLOAD_BYTES && quality >= 40)

            require(bytes.isNotEmpty() && bytes.size <= MAX_UPLOAD_BYTES) {
                "Selected image is too large even after compression."
            }
            bytes
        } finally {
            finalBitmap.recycle()
        }
    }
}
