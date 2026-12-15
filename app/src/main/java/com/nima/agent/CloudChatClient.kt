package com.nima.agent

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object CloudChatClient {
    fun complete(endpoint: String, apiKey: String, model: String, prompt: String): String {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }

            val body = JSONObject().apply {
                put("model", model)
                put("messages", JSONArray().put(
                    JSONObject().put("role", "user").put("content", prompt)
                ))
                put("temperature", 0.2)
            }

            connection.outputStream.use {
                it.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }

            if (code !in 200..299) {
                "خطای سرویس ($code): ${response.take(1200)}"
            } else {
                JSONObject(response).optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.takeIf { it.isNotBlank() }
                    ?: "پاسخ قابل‌خواندن از سرویس دریافت نشد."
            }
        } catch (e: Exception) {
            "خطا در اتصال: ${e.message ?: "نامشخص"}"
        } finally {
            connection?.disconnect()
        }
    }
}
