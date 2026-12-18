package com.example.offload.data.remote
import com.example.offload.R

import com.example.offload.ui.main.*
import com.example.offload.ui.adapter.*
import com.example.offload.viewmodel.*
import com.example.offload.model.*
import com.example.offload.data.local.*
import com.example.offload.data.remote.*
import com.example.offload.engine.*



import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID

internal fun normalizeHubAddress(address: String): String {
    val value = address.trim()
    return (if (value.contains("://")) value else "http://$value").trimEnd('/')
}

class HubOffloadClient(private val context: Context) {

    suspend fun offloadToHub(
        ipAddress: String,
        deviceId: String,
        taskType: String,
        fileUri: Uri,
        executionTier: String = "HUB",
        imageMode: String  = "GRAYSCALE",
        pdfMode: String    = "ANALYZE",
        textMode: String   = "WORD_COUNT",
        videoMode: String  = "FACE_DETECTION"
    ): OffloadResult = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        var connection: HttpURLConnection? = null
        try {
            val baseUrl = normalizeHubAddress(ipAddress)
            val apiPath = if (executionTier == "CLOUD") "/api/cloud/upload/" else "/api/upload/"
            val file = File.createTempFile("offloadx-", uploadExtension(fileUri), context.cacheDir)
            tempFile = file
            val source = context.contentResolver.openInputStream(fileUri)
                ?: return@withContext OffloadResult(false, null, "Cannot read the selected file.", executionTier = executionTier)
            source.use { input -> file.outputStream().use { output -> input.copyTo(output) } }

            val boundary = "OffloadX-${UUID.randomUUID()}"
            val request = URL("$baseUrl$apiPath").openConnection() as HttpURLConnection
            connection = request
            authorizeHubConnection(context, request)
            request.requestMethod = "POST"
            request.doOutput = true
            request.connectTimeout = if (executionTier == "CLOUD") 90_000 else 60_000
            request.readTimeout = if (executionTier == "CLOUD") 180_000 else 120_000
            request.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            val fields = mapOf(
                "device_id" to deviceId, "task_type" to taskType, "image_mode" to imageMode,
                "pdf_mode" to pdfMode, "text_mode" to textMode, "video_mode" to videoMode
            )
            val header = buildString {
                for ((name, value) in fields) {
                    append("--$boundary\r\n")
                    append("Content-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
                }
                append("--$boundary\r\n")
                append("Content-Disposition: form-data; name=\"file\"; filename=\"${file.name}\"\r\n")
                append("Content-Type: application/octet-stream\r\n\r\n")
            }.toByteArray(Charsets.UTF_8)
            val footer = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
            request.setFixedLengthStreamingMode(header.size.toLong() + file.length() + footer.size)
            request.outputStream.use { output ->
                output.write(header)
                file.inputStream().use { it.copyTo(output) }
                output.write(footer)
            }

            val code = request.responseCode
            val body = (if (code in 200..299) request.inputStream else request.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            val result = json?.optJSONObject("result")
            val tier = json?.optString("execution_tier", executionTier) ?: executionTier
            val processingMs = (json?.optDouble("processing_time_ms", 0.0) ?: 0.0).toLong()
            if (code !in 200..299 || json?.optString("status") != "COMPLETED" || result == null ||
                result.optString("status") == "error"
            ) {
                val message = json?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: result?.optString("error_caught")?.takeIf { it.isNotBlank() }
                    ?: if (code in 200..299) "The server returned an invalid processing result." else "Server returned HTTP $code."
                return@withContext OffloadResult(false, null, message, processingMs, tier)
            }

            val resultUrl = result.optString("processed_url").takeIf { it.isNotBlank() }
                ?.let { URL(URL("$baseUrl/"), it).toString() }
            val message = if (result.optString("status") == "partial") {
                "Partial: ${result.optString("mode")}"
            } else {
                null
            }
            OffloadResult(true, resultUrl, message, processingMs, tier, result.optString("file_type"), result.optString("compute_device").takeIf { it.isNotEmpty() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            OffloadResult(false, null, "Server timed out.", executionTier = executionTier)
        } catch (e: java.net.ConnectException) {
            OffloadResult(false, null, "Cannot connect to $ipAddress.", executionTier = executionTier)
        } catch (e: Exception) {
            OffloadResult(false, null, e.message ?: "Upload failed.", executionTier = executionTier)
        } finally {
            connection?.disconnect()
            tempFile?.delete()
        }
    }

    private fun uploadExtension(uri: Uri): String {
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        val extension = name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
            ?.takeIf { it.matches(Regex("[a-z0-9]{1,10}")) }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(resolver.getType(uri))
            ?: "bin"
        return ".$extension"
    }
}

data class OffloadResult(
    val success: Boolean,
    val resultMsg: String?,
    val errorMessage: String?,
    val serverProcessingTimeMs: Long = 0L,
    val executionTier: String = "HUB",
    val fileType: String = "",
    val computeDevice: String? = null
)
