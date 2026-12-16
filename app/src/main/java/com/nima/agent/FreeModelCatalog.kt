package com.nima.agent

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class FreeModelOption(val id: String, val name: String)

/** Fetches only explicitly free OpenRouter chat variants (:free). */
object FreeModelCatalog {
    fun fetchOpenRouter(apiKey: String): List<FreeModelOption> {
        val connection = (URL("https://openrouter.ai/api/v1/models").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 15000; readTimeout = 30000
            setRequestProperty("Authorization", "Bearer " + apiKey)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP " + code + ": " + body.take(500))
            val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
            val result = mutableListOf<FreeModelOption>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val id = item.optString("id")
                if (!id.endsWith(":free")) continue
                val architecture = item.optJSONObject("architecture")
                val inputs = architecture?.optJSONArray("input_modalities")
                val outputs = architecture?.optJSONArray("output_modalities")
                val hasTextInput = inputs?.let { a -> (0 until a.length()).any { a.optString(it) == "text" } } ?: true
                val hasTextOutput = outputs?.let { a -> (0 until a.length()).any { a.optString(it) == "text" } } ?: true
                if (!hasTextInput || !hasTextOutput) continue
                val pricing = item.optJSONObject("pricing") ?: continue
                if (pricing.optString("prompt") != "0" || pricing.optString("completion") != "0") continue
                val name = item.optString("name").takeIf { it.isNotBlank() } ?: id
                result.add(FreeModelOption(id, name))
            }
            return result.distinctBy { it.id }.sortedBy { it.name.lowercase() }
        } finally { connection.disconnect() }
    }
}
