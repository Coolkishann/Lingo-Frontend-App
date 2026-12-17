package com.lingofloat.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed class ImproveResult {
    data class Success(val improvedText: String) : ImproveResult()
    data class Error(val message: String) : ImproveResult()
}

class LingoApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun improveText(
        baseUrl: String,
        text: String,
        style: WritingStyle
    ): ImproveResult = withContext(Dispatchers.IO) {
        val cleanBaseUrl = baseUrl.trim().trimEnd('/')
        if (!cleanBaseUrl.startsWith("http://") && !cleanBaseUrl.startsWith("https://")) {
            return@withContext ImproveResult.Error("Invalid backend URL. Must start with http:// or https://")
        }

        val payload = JSONObject().apply {
            put("text", text)
            put("style", style.id)
        }.toString()

        val request = Request.Builder()
            .url("$cleanBaseUrl/api/improve")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(rawBody) }.getOrNull()

                if (!response.isSuccessful) {
                    val serverError = json?.optString("error")?.takeIf { it.isNotBlank() }
                    return@withContext ImproveResult.Error(
                        serverError ?: "Server error (${response.code})."
                    )
                }

                val improved = json?.optString("improvedText")?.trim().orEmpty()
                if (improved.isEmpty()) {
                    ImproveResult.Error("AI returned an empty response.")
                } else {
                    ImproveResult.Success(improved)
                }
            }
        } catch (_: UnknownHostException) {
            ImproveResult.Error("No internet connection or backend host unreachable.")
        } catch (_: SocketTimeoutException) {
            ImproveResult.Error("Request timed out. Please try again.")
        } catch (e: IOException) {
            ImproveResult.Error("Connection failed: ${e.localizedMessage ?: "Network error"}")
        } catch (e: Exception) {
            ImproveResult.Error("Unexpected error: ${e.localizedMessage ?: "Unknown"}")
        }
    }
}
