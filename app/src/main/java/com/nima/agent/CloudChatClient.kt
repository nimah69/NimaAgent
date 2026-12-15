package com.nima.agent

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

class CloudChatRequest(
    private val endpoint: String,
    private val apiKey: String,
    private val model: String,
    private val prompt: String
) {
    private val cancelled = AtomicBoolean(false)
    @Volatile private var connection: HttpURLConnection? = null

    fun cancel() {
        cancelled.set(true)
        connection?.disconnect()
    }

    fun execute(): String {
        if (cancelled.get()) return "درخواست لغو شد."
        var activeConnection: HttpURLConnection? = null
        return try {
            activeConnection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connection = this
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            if (cancelled.get()) {
                activeConnection.disconnect()
                return "درخواست لغو شد."
            }
            val body = JSONObject().apply {
                put("model", model)
                put("messages", JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt)
                ))
                put("temperature", 0.2)
            }
            activeConnection.outputStream.use {
                it.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            if (cancelled.get()) return "درخواست لغو شد."
            val code = activeConnection.responseCode
            val stream = if (code in 200..299) activeConnection.inputStream else activeConnection.errorStream
            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (cancelled.get()) {
                "درخواست لغو شد."
            } else if (code !in 200..299) {
                "خطای سرویس ($code): ${response.take(1200)}"
            } else {
                JSONObject(response).optJSONArray("choices")
                    ?.optJSONObject(0)?.optJSONObject("message")?.optString("content")
                    ?.takeIf { it.isNotBlank() } ?: "پاسخ قابل‌خواندن از سرویس دریافت نشد."
            }
        } catch (e: Exception) {
            if (cancelled.get()) "درخواست لغو شد."
            else "خطا در اتصال: ${e.message ?: "نامشخص"}"
        } finally {
            activeConnection?.disconnect()
            connection = null
        }
    }
}