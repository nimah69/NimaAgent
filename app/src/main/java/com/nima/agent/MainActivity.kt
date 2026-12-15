package com.nima.agent

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var endpoint: EditText
    private lateinit var model: EditText
    private lateinit var apiKey: EditText
    private lateinit var prompt: EditText
    private lateinit var transcript: TextView
    private lateinit var sendButton: Button
    private var requestInProgress = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 23, 42)
        window.navigationBarColor = Color.rgb(15, 23, 42)
        buildUi()
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 18, 20, 14)
            setBackgroundColor(Color.rgb(248, 250, 252))
        }

        page.addView(TextView(this).apply {
            text = "Nima Agent"
            textSize = 25f
            setTextColor(Color.rgb(15, 23, 42))
            gravity = Gravity.CENTER_VERTICAL
        }, matchWrap())

        page.addView(TextView(this).apply {
            text = "نسخه آزمایشی ۰٫۱ — اتصال به مدل ابری"
            textSize = 13f
            setTextColor(Color.DKGRAY)
        }, matchWrap())

        endpoint = field("نشانی API", "https://openrouter.ai/api/v1/chat/completions")
        model = field("شناسه مدل", "openai/gpt-4o-mini")
        apiKey = field("کلید API (فقط در حافظه این اجرا)", "")
        apiKey.inputType = 129

        val config = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(endpoint, matchWrap())
            addView(model, matchWrap())
            addView(apiKey, matchWrap())
        }
        page.addView(ScrollView(this).apply { addView(config) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.9f))

        transcript = TextView(this).apply {
            text = "آماده‌ام. ابتدا کلید API معتبر وارد کن.\n"
            textSize = 15f
            setTextColor(Color.rgb(30, 41, 59))
            setPadding(12, 12, 12, 12)
            setBackgroundColor(Color.WHITE)
        }
        page.addView(ScrollView(this).apply {
            addView(transcript)
            isFillViewport = true
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.5f))

        prompt = EditText(this).apply {
            hint = "دستور یا پیام خود را بنویس..."
            minLines = 2
            maxLines = 4
            textSize = 16f
            gravity = Gravity.TOP
        }
        page.addView(prompt, matchWrap())

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sendButton = Button(this).apply {
            text = "ارسال به مدل"
            setOnClickListener { sendMessage() }
        }
        val clearButton = Button(this).apply {
            text = "پاک‌کردن گفتگو"
            setOnClickListener { transcript.text = "" }
        }
        actions.addView(sendButton, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(clearButton, LinearLayout.LayoutParams(0, -2, 1f))
        page.addView(actions, matchWrap())

        page.addView(TextView(this).apply {
            text = "در این نسخه هیچ کنترل خودکاری روی گوشی فعال نیست."
            textSize = 11f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
        }, matchWrap())

        setContentView(page)
    }

    private fun field(label: String, value: String): EditText =
        EditText(this).apply {
            hint = label
            setText(value)
            textSize = 14f
            setSingleLine(true)
        }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun sendMessage() {
        if (requestInProgress) return
        val key = apiKey.text.toString().trim()
        val userText = prompt.text.toString().trim()
        val url = endpoint.text.toString().trim()
        val modelId = model.text.toString().trim()

        if (key.isBlank() || userText.isBlank() || url.isBlank() || modelId.isBlank()) {
            append("\nهمه فیلدها را تکمیل کن.")
            return
        }
        if (!url.startsWith("https://")) {
            append("\nفقط نشانی HTTPS مجاز است.")
            return
        }

        prompt.setText("")
        append("\n\nتو: $userText\nNima Agent: در حال دریافت پاسخ...")
        requestInProgress = true
        sendButton.isEnabled = false

        executor.execute {
            val result = CloudChatClient.complete(url, key, modelId, userText)
            runOnUiThread {
                requestInProgress = false
                sendButton.isEnabled = true
                append("\n$result")
            }
        }
    }

    private fun append(text: String) {
        transcript.append(text)
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
