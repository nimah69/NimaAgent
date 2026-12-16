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
        val models = model.split(',', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (models.isEmpty()) return "شناسه مدل خالی است."
        var lastError = "هیچ مدل قابل استفاده‌ای پاسخ نداد."
        for ((index, candidate) in models.withIndex()) {
            if (cancelled.get()) return "درخواست لغو شد."
            var activeConnection: HttpURLConnection? = null
            try {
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
                val body = JSONObject().apply {
                    put("model", candidate)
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
                if (cancelled.get()) return "درخواست لغو شد."
                if (code in 200..299) {
                    val answer = JSONObject(response).optJSONArray("choices")
                        ?.optJSONObject(0)?.optJSONObject("message")?.optString("content")
                        ?.takeIf { it.isNotBlank() }
                    if (answer != null) return answer
                    lastError = "مدل $candidate پاسخ قابل‌خواندن نداد."
                } else {
                    lastError = "خطای سرویس برای $candidate ($code): ${response.take(900)}"
                    // Auth, permission and policy failures apply to the account/key; retrying
                    // another model cannot fix them. Quota/model/provider failures can.
                    if (code == 401 || code == 403) return lastError
                    if (code !in listOf(404, 408, 429) && code !in 500..599) return lastError
                }
            } catch (e: Exception) {
                if (cancelled.get()) return "درخواست لغو شد."
                lastError = "خطا در اتصال به $candidate: ${e.message ?: "نامشخص"}"
            } finally {
                activeConnection?.disconnect()
                connection = null
            }
            if (index < models.lastIndex && !cancelled.get()) {
                // Short backoff for provider throttling; don't stall long on free endpoints.
                try { Thread.sleep(350L * (index + 1)) } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return "درخواست لغو شد."
                }
            }
        }
        return "همه مدل‌های تنظیم‌شده ناموفق بودند. آخرین خطا: $lastError"
    }
}
