package com.nima.agent

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*
import java.util.concurrent.Executors
import java.util.concurrent.Future

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var endpoint: EditText
    private lateinit var model: EditText
    private lateinit var apiKey: EditText
    private lateinit var prompt: EditText
    private lateinit var transcript: TextView
    private lateinit var status: TextView
    private lateinit var sendButton: Button
    private lateinit var stopButton: Button
    private var runner: AgentRunner? = null
    private var task: Future<*>? = null
    private var consented = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        fun <T : View> add(view: T): T { page.addView(view); return view }
        fun input(label: String, value: String) = add(EditText(this).apply {
            hint = label
            setText(value)
            setSingleLine(true)
        })
        fun button(label: String, onClick: () -> Unit) = add(Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        })
        add(TextView(this).apply { text = "Nima Agent — نسخه ۰٫۵"; textSize = 22f })
        endpoint = input("نشانی API", "https://openrouter.ai/api/v1/chat/completions")
        model = input("شناسه مدل", "openai/gpt-4o-mini")
        apiKey = input("کلید API (فقط در حافظه این اجرا)", "")
        apiKey.inputType = 129
        status = add(TextView(this))
        button("تنظیم دسترسی Accessibility") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        stopButton = button("توقف اضطراری") { stopCurrentMission() }
        stopButton.isEnabled = false
        stopButton.setTextColor(Color.rgb(185, 28, 28))
        transcript = add(TextView(this).apply { textSize = 15f; setPadding(0, 12, 0, 12) })
        prompt = add(EditText(this).apply { hint = "دستور خود را بنویس..."; minLines = 2 })
        sendButton = button("ارسال به مدل") { send() }
        button("پاک‌کردن گفتگو") { transcript.text = "" }
        setContentView(ScrollView(this).apply { addView(page) })
    }

    override fun onResume() {
        super.onResume()
        if (runner == null) status.text =
            if (NimaAccessibilityService.isConnected) "وضعیت: سرویس متصل است" else "وضعیت: سرویس متصل نیست"
    }

    private fun send() {
        if (runner != null) return
        val key = apiKey.text.toString().trim()
        val text = prompt.text.toString().trim()
        val url = endpoint.text.toString().trim()
        val modelId = model.text.toString().trim()
        if (key.isEmpty() || text.isEmpty() || modelId.isEmpty() || !url.startsWith("https://")) {
            transcript.append("\nهمه فیلدها را تکمیل کن (نشانی فقط HTTPS).")
            return
        }
        if (!consented) {
            AlertDialog.Builder(this).setTitle("اجازه ارسال داده")
                .setMessage("متن صفحه‌های باز و فهرست برنامه‌های نصب‌شده برای سرویس مدل در $url ارسال می‌شود.")
                .setNegativeButton("لغو", null)
                .setPositiveButton("اجازه می‌دهم") { _, _ -> consented = true; send() }
                .show()
            return
        }
        val current = AgentRunner(this, url, key, modelId) { line -> runOnUiThread { status.text = line } }
        runner = current
        prompt.setText("")
        transcript.append("\n\nتو: $text")
        sendButton.isEnabled = false
        stopButton.isEnabled = true
        task = executor.submit {
            val result = try {
                current.run(text)
            } catch (_: InterruptedException) {
                "مأموریت لغو شد."
            } catch (e: Exception) {
                "خطا: ${e.message}"
            }
            runOnUiThread {
                if (runner === current) {
                    finishMission()
                    transcript.append("\nNima Agent: $result")
                }
            }
        }
    }

    private fun finishMission() {
        runner = null
        task = null
        sendButton.isEnabled = true
        stopButton.isEnabled = false
    }

    fun stopCurrentMission() {
        val current = runner ?: return
        current.cancel()
        task?.cancel(true)
        finishMission()
        status.text = "وضعیت: با توقف اضطراری لغو شد"
    }

    override fun onDestroy() {
        stopCurrentMission()
        executor.shutdownNow()
        super.onDestroy()
    }
}
