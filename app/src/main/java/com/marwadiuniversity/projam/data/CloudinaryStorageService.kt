package com.marwadiuniversity.projam.data

import android.content.Context
import android.net.Uri
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

object CloudinaryConfig {
    const val API_KEY = "572693721252967"
    const val API_SECRET = "N8brvA9PrrnC383Tcq5CRRc7g0g"
    var cloudName = "dx3tt1c5v"
    const val MAX_FILES_LIMIT = 10
    const val MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024L // Strictly 10 MB maximum
}

class CloudinaryStorageService {

    companion object {
        @Volatile
        private var instance: CloudinaryStorageService? = null

        fun getInstance(): CloudinaryStorageService {
            return instance ?: synchronized(this) {
                instance ?: CloudinaryStorageService().also { instance = it }
            }
        }

        fun resolveMimeType(fileName: String, passedMime: String = ""): String {
            if (passedMime.contains("/") && passedMime != "application/octet-stream") return passedMime
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "pdf" -> "application/pdf"
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                "webp" -> "image/webp"
                "gif" -> "image/gif"
                "svg" -> "image/svg+xml"
                "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                "doc" -> "application/msword"
                "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                "xls" -> "application/vnd.ms-excel"
                "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                "ppt" -> "application/vnd.ms-powerpoint"
                "txt", "csv", "log" -> "text/plain"
                "zip" -> "application/zip"
                "rar" -> "application/x-rar-compressed"
                "tar", "gz" -> "application/gzip"
                "json" -> "application/json"
                else -> "application/octet-stream"
            }
        }
    }

    private val jsonParser = Json { ignoreUnknownKeys = true }

    suspend fun uploadFile(
        fileBytes: ByteArray,
        fileName: String,
        mimeType: String = "application/octet-stream",
        folder: String = "projam_announcements"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (fileBytes.size > CloudinaryConfig.MAX_FILE_SIZE_BYTES) {
            val sizeMb = fileBytes.size / (1024 * 1024)
            return@withContext Result.failure(
                IllegalArgumentException("File size exceeds 10MB limit. Current size: ${sizeMb} MB. Please upload a file under 10MB.")
            )
        }

        val resolvedMime = resolveMimeType(fileName, mimeType)

        try {
            val timestamp = (System.currentTimeMillis() / 1000L).toString()
            // Cloudinary signature requires parameters sorted alphabetically: folder, timestamp
            val toSign = "folder=$folder&timestamp=$timestamp${CloudinaryConfig.API_SECRET}"
            val signature = sha1Hex(toSign)

            val endpoint = "https://api.cloudinary.com/v1_1/${CloudinaryConfig.cloudName}/auto/upload"
            val boundary = "---ProjamBoundary${UUID.randomUUID()}"
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                doInput = true
                useCaches = false
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                connectTimeout = 60000
                readTimeout = 60000
                setChunkedStreamingMode(32768)
            }

            DataOutputStream(conn.outputStream).use { out ->
                // api_key
                writeFormField(out, boundary, "api_key", CloudinaryConfig.API_KEY)
                // timestamp
                writeFormField(out, boundary, "timestamp", timestamp)
                // folder
                writeFormField(out, boundary, "folder", folder)
                // signature
                writeFormField(out, boundary, "signature", signature)

                // file
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
                out.writeBytes("Content-Type: $resolvedMime\r\n\r\n")
                out.write(fileBytes)
                out.writeBytes("\r\n")

                // closing boundary
                out.writeBytes("--$boundary--\r\n")
                out.flush()
            }

            val responseCode = conn.responseCode
            val responseStream = if (responseCode in 200..299) conn.inputStream else conn.errorStream
            val responseText = responseStream.bufferedReader().use { it.readText() }

            if (responseCode in 200..299) {
                val json = jsonParser.parseToJsonElement(responseText).jsonObject
                val secureUrl = json["secure_url"]?.jsonPrimitive?.content
                    ?: json["url"]?.jsonPrimitive?.content
                    ?: return@withContext Result.failure(IllegalStateException("No secure_url in Cloudinary response"))
                Result.success(secureUrl)
            } else {
                android.util.Log.w("Cloudinary", "Cloudinary returned $responseCode: $responseText. Attempting Supabase storage fallback...")
                try {
                    val supabasePath = "$folder/${UUID.randomUUID()}_$fileName"
                    SupabaseClientProvider.client.storage["announcements"].upload(
                        path = supabasePath,
                        data = fileBytes
                    ) {
                        upsert = true
                    }
                    val pubUrl = SupabaseClientProvider.client.storage["announcements"].publicUrl(supabasePath)
                    Result.success(pubUrl)
                } catch (_: Exception) {
                    Result.failure(IllegalStateException("Upload failed ($responseCode): $responseText"))
                }
            }
        } catch (e: Exception) {
            try {
                val supabasePath = "$folder/${UUID.randomUUID()}_$fileName"
                SupabaseClientProvider.client.storage["announcements"].upload(
                    path = supabasePath,
                    data = fileBytes
                ) {
                    upsert = true
                }
                val pubUrl = SupabaseClientProvider.client.storage["announcements"].publicUrl(supabasePath)
                Result.success(pubUrl)
            } catch (_: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun uploadUri(
        context: Context,
        uri: Uri,
        fileName: String,
        mimeType: String = "application/octet-stream",
        folder: String = "projam_announcements"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                readAllBytes(stream)
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read file URI: $uri"))
            uploadFile(bytes, fileName, mimeType, folder)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun writeFormField(out: DataOutputStream, boundary: String, name: String, value: String) {
        out.writeBytes("--$boundary\r\n")
        out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
        out.writeBytes("$value\r\n")
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun readAllBytes(input: InputStream): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var read: Int
        while (input.read(buffer).also { read = it } != -1) {
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
