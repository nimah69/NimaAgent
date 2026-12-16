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
    private val prompt: String,
    private val onQuota: (String, Map<String, String>) -> Unit = { _, _ -> }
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
        val isGemini = endpoint.contains("generativelanguage.googleapis.com")
        var lastError = "هیچ مدل قابل استفاده‌ای پاسخ نداد."
        for ((index, candidate) in models.withIndex()) {
            if (cancelled.get()) return "درخواست لغو شد."
            var active: HttpURLConnection? = null
            try {
                val target = if (isGemini) {
                    "https://generativelanguage.googleapis.com/v1beta/models/${candidate}:generateContent"
                } else endpoint
                active = (URL(target).openConnection() as HttpURLConnection).apply {
                    connection = this
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Accept", "application/json")
                    if (isGemini) setRequestProperty("x-goog-api-key", apiKey)
                    else setRequestProperty("Authorization", "Bearer $apiKey")
                }
                val body = if (isGemini) {
                    JSONObject().put("contents", JSONArray().put(
                        JSONObject().put("role", "user").put("parts", JSONArray().put(
                            JSONObject().put("text", prompt)
                        ))
                    ))
                } else {
                    JSONObject().apply {
                        put("model", candidate)
                        put("messages", JSONArray().put(
                            JSONObject().put("role", "user").put("content", prompt)
                        ))
                        put("temperature", 0.2)
                    }
                }
                active.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (cancelled.get()) return "درخواست لغو شد."
                val code = active.responseCode
                val headers = listOf("x-ratelimit-remaining-requests", "x-ratelimit-limit-requests", "x-ratelimit-reset-requests", "retry-after")
                    .mapNotNull { name -> active.getHeaderField(name)?.let { name to it } }.toMap()
                val response = (if (code in 200..299) active.inputStream else active.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (cancelled.get()) return "درخواست لغو شد."
                onQuota(candidate, headers)
                if (code in 200..299) {
                    val json = JSONObject(response)
                    val answer = if (isGemini) {
                        json.optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")
                            ?.optJSONObject(0)?.optString("text")
                    } else {
                        json.optJSONArray("choices")?.optJSONObject(0)
                            ?.optJSONObject("message")?.optString("content")
                    }?.takeIf { !it.isNullOrBlank() }
                    if (answer != null) return answer
                    lastError = "مدل $candidate پاسخ قابل‌خواندن نداد."
                } else {
                    lastError = "خطای سرویس برای $candidate ($code): ${response.take(900)}"
                    if (code == 401 || code == 403) return lastError
                    if (code !in listOf(404, 408, 429) && code !in 500..599) return lastError
                }
            } catch (e: Exception) {
                if (cancelled.get()) return "درخواست لغو شد."
                lastError = "خطا در اتصال به $candidate: ${e.message ?: "نامشخص"}"
            } finally {
                active?.disconnect()
                connection = null
            }
            if (index < models.lastIndex && !cancelled.get()) {
                try { Thread.sleep(350L * (index + 1)) } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return "درخواست لغو شد."
                }
            }
        }
        return "همه مدل‌های تنظیم‌شده ناموفق بودند. آخرین خطا: $lastError"
    }
}
