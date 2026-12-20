package com.example

import com.example.data.model.CustomerProfile
import com.example.data.remote.CloudinaryImageUploader
import com.example.util.ProfileImageHelper
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CloudinaryProfileUploadTest {

    @Test
    fun cloudinaryConstants_matchUnsignedConfigAndHttpsEndpoint() {
        assertEquals("dvraggvuu", CloudinaryImageUploader.CLOUD_NAME)
        assertEquals("mess_customer_profiles", CloudinaryImageUploader.UPLOAD_PRESET)
        assertEquals("mess_customer_profiles", CloudinaryImageUploader.ASSET_FOLDER)
        assertEquals(
            "https://api.cloudinary.com/v1_1/dvraggvuu/image/upload",
            CloudinaryImageUploader.UPLOAD_ENDPOINT
        )
        assertTrue(CloudinaryImageUploader.UPLOAD_ENDPOINT.startsWith("https://"))
    }

    @Test
    fun buildUniquePublicId_includesSanitizedUidAndNeverRepeats() {
        val id1 = CloudinaryImageUploader.buildUniquePublicId("user_abc@123", 1700000000000L, "aaaa1111bbbb")
        val id2 = CloudinaryImageUploader.buildUniquePublicId("user_abc@123", 1700000000000L, "cccc2222dddd")
        assertTrue(id1.startsWith("profile_user_abc_123_1700000000000_"))
        assertNotEquals(id1, id2)
        assertFalse(id1.contains("/"))
    }

    @Test
    fun parseUploadResponse_extractsHttpsUrlAndPublicId() {
        val json = """
            {
              "public_id": "mess_customer_profiles/profile_uid1_12345_abcd",
              "secure_url": "https://res.cloudinary.com/dvraggvuu/image/upload/v1/mess_customer_profiles/profile_uid1_12345_abcd.jpg"
            }
        """.trimIndent()
        val parsed = CloudinaryImageUploader.parseUploadResponse(json)
        assertEquals("mess_customer_profiles/profile_uid1_12345_abcd", parsed.publicId)
        assertEquals(
            "https://res.cloudinary.com/dvraggvuu/image/upload/v1/mess_customer_profiles/profile_uid1_12345_abcd.jpg",
            parsed.secureUrl
        )
    }

    @Test(expected = IOException::class)
    fun parseUploadResponse_rejectsInsecureHttpUrl() {
        val json = """
            {
              "public_id": "mess_customer_profiles/profile_uid1",
              "secure_url": "http://res.cloudinary.com/dvraggvuu/image/upload/v1/mess_customer_profiles/profile_uid1.jpg"
            }
        """.trimIndent()
        CloudinaryImageUploader.parseUploadResponse(json)
    }

    @Test(expected = IOException::class)
    fun parseUploadResponse_rejectsMissingPublicId() {
        val json = """
            {
              "public_id": "",
              "secure_url": "https://res.cloudinary.com/dvraggvuu/image/upload/v1/mess_customer_profiles/profile_uid1.jpg"
            }
        """.trimIndent()
        CloudinaryImageUploader.parseUploadResponse(json)
    }

    @Test
    fun uploadCustomerProfileImage_sendsUnsignedMultipartWithoutApiSecretAndReportsProgress() = runTest {
        var capturedUrl = ""
        var capturedBodyText = ""
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedUrl = req.url.toString()
                val buffer = Buffer()
                req.body?.writeTo(buffer)
                capturedBodyText = buffer.readUtf8()
                assertTrue(req.body is MultipartBody)

                val bodyJson = """
                    {
                      "public_id": "mess_customer_profiles/profile_uid99_123_xyz",
                      "secure_url": "https://res.cloudinary.com/dvraggvuu/image/upload/v1700/mess_customer_profiles/profile_uid99_123_xyz.jpg"
                    }
                """.trimIndent()

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val uploader = CloudinaryImageUploader(client = fakeClient)
        val progressSteps = mutableListOf<Float>()
        val result = uploader.uploadCustomerProfileImage(
            uid = "uid99",
            imageBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()),
            onProgress = { progressSteps.add(it) }
        )

        assertEquals(CloudinaryImageUploader.UPLOAD_ENDPOINT, capturedUrl)
        assertTrue(capturedBodyText.contains("name=\"upload_preset\""))
        assertTrue(capturedBodyText.contains("mess_customer_profiles"))
        assertTrue(capturedBodyText.contains("name=\"folder\""))
        assertTrue(capturedBodyText.contains("name=\"public_id\""))
        assertTrue(capturedBodyText.contains("profile_uid99_"))
        assertFalse(capturedBodyText.contains("api_secret"))
        assertEquals("mess_customer_profiles/profile_uid99_123_xyz", result.publicId)
        assertTrue(result.secureUrl.startsWith("https://"))
        assertTrue(progressSteps.isNotEmpty())
        assertEquals(1f, progressSteps.last())
    }

    @Test
    fun uploadCustomerProfileImage_surfacesCloudinaryErrorOnFailure() = runTest {
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val errJson = """{"error":{"message":"Invalid image file"}}"""
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(400)
                    .message("Bad Request")
                    .body(errJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val uploader = CloudinaryImageUploader(client = fakeClient)
        var thrown: Throwable? = null
        try {
            uploader.uploadCustomerProfileImage("uid99", byteArrayOf(1, 2, 3))
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue(thrown is IOException)
        assertEquals("Invalid image file", thrown?.message)
    }

    @Test
    fun uploadCustomerProfileImage_surfacesNetworkFailureForRetry() = runTest {
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { _ -> throw IOException("timeout") }
            .build()

        val uploader = CloudinaryImageUploader(client = fakeClient)
        var thrown: Throwable? = null
        try {
            uploader.uploadCustomerProfileImage("uid99", byteArrayOf(1, 2, 3))
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue(thrown is IOException)
        assertTrue(thrown?.message?.contains("Network error", ignoreCase = true) == true)
    }

    @Test
    fun profileImageHelper_validatesSupportedImageMimeTypes() {
        assertTrue(ProfileImageHelper.isSupportedImageMimeType("image/jpeg"))
        assertTrue(ProfileImageHelper.isSupportedImageMimeType("image/png"))
        assertTrue(ProfileImageHelper.isSupportedImageMimeType("image/webp"))
        assertTrue(ProfileImageHelper.isSupportedImageMimeType("image/heic"))
        assertFalse(ProfileImageHelper.isSupportedImageMimeType("image/svg+xml"))
        assertFalse(ProfileImageHelper.isSupportedImageMimeType("application/pdf"))
        assertFalse(ProfileImageHelper.isSupportedImageMimeType(null))
    }

    @Test
    fun customerProfile_preservesLegacyProfilesWithoutImageFields() {
        val legacy = CustomerProfile(
            id = "cust_1",
            userId = "cust_1",
            fullName = "Legacy Member",
            phone = "+8801711000001",
            status = "active"
        )
        assertNull(legacy.profileImageUrl)
        assertNull(legacy.profileImagePublicId)
        assertNull(legacy.profileImageUpdatedAt)
        val map = legacy.toCreateMap()
        assertFalse(map.containsKey("profileImageUrl"))
        assertFalse(map.containsKey("profileImagePublicId"))
    }
}
