package com.nima.agent

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.Future

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var prompt: EditText
    private lateinit var chat: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var status: TextView
    private lateinit var action: TextView
    private var runner: AgentRunner? = null
    private var task: Future<*>? = null
    private var consented = false
    private val background = Color.rgb(244, 245, 251)
    private val ink = Color.rgb(24, 27, 45)
    private val muted = Color.rgb(110, 116, 139)
    private val accent = Color.rgb(79, 70, 229)
    private val danger = Color.rgb(220, 38, 38)
    private val line = Color.rgb(226, 228, 240)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(this@MainActivity.background)
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(label("Nima Agent", 21f, ink).apply { paint.isFakeBoldText = true })
        status = label("آماده", 12f, muted)
        titles.addView(status)
        header.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(chip("تنظیمات") {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        header.addView(chip("پاک‌کردن") { if (runner == null) welcome() })
        root.addView(header, LinearLayout.LayoutParams(-1, -2))

        chat = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        chatScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(chat, android.widget.FrameLayout.LayoutParams(-1, -2))
        }
        root.addView(chatScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bar = LinearLayout(this).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(10))
            background = shape(Color.WHITE, 18, line)
        }
        prompt = EditText(this).apply {
            hint = "پیام یا دستور خود را بنویس..."
            textSize = 15f
            minLines = 1
            maxLines = 4
            setTextColor(ink)
            setHintTextColor(muted)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = shape(this@MainActivity.background, 18)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
        }
        bar.addView(prompt, LinearLayout.LayoutParams(0, -2, 1f))
        action = label("ارسال", 15f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { if (runner == null) send() else stopCurrentMission() }
        }
        bar.addView(action, LinearLayout.LayoutParams(dp(72), dp(48)).apply { marginStart = dp(8) })
        root.addView(bar, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(10), dp(4), dp(10), dp(8))
        })

        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                // Keep the composer above the keyboard, or above the navigation bar
                // when the keyboard is hidden. max() avoids double-counting insets.
                val bottomInset = maxOf(bars.bottom, ime.bottom)
                view.setPadding(bars.left, bars.top, bars.right, bottomInset)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(root)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        lightSystemBars()
        welcome()
    }

    private fun lightSystemBars() {
        window.statusBarColor = background
        window.navigationBarColor = background
        if (Build.VERSION.SDK_INT >= 30) {
            val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(flags, flags)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun shape(fill: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }
    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
    }
    private fun chip(value: String, onClick: () -> Unit) = label(value, 13f, accent).apply {
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(9), dp(12), dp(9))
        background = shape(Color.rgb(238, 237, 253), 20)
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) }
        setOnClickListener { onClick() }
    }

    private fun bubble(message: String, mine: Boolean) {
        val view = label(message, 15f, if (mine) Color.WHITE else ink).apply {
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setLineSpacing(0f, 1.15f)
            maxWidth = (resources.displayMetrics.widthPixels * 0.84).toInt()
            background = if (mine) shape(accent, 18) else shape(Color.WHITE, 18, line)
            setTextIsSelectable(true)
        }
        chat.addView(view, LinearLayout.LayoutParams(-2, -2).apply {
            topMargin = dp(8); gravity = if (mine) Gravity.START else Gravity.END
        })
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun welcome() {
        chat.removeAllViews()
        bubble("سلام! بگو روی گوشی چه کاری انجام بدهم.", false)
        listOf("تنظیمات را باز کن", "پیام‌رسان را باز کن").forEach { example ->
            chat.addView(chip(example) { prompt.setText(example) },
                LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8); gravity = Gravity.END })
        }
    }

    private fun setRunning(running: Boolean) {
        action.text = if (running) "توقف" else "ارسال"
        action.background = shape(if (running) danger else accent, 24)
    }

    override fun onResume() {
        super.onResume()
        if (runner == null && ::status.isInitialized) {
            val accessibility = if (NimaAccessibilityService.isConnected) "سرویس کنترل متصل است"
                else "سرویس کنترل متصل نیست"
            status.text = "$accessibility  •  تنظیمات از منوی بالا"
        }
    }

    private fun isBrightnessRequest(message: String): Boolean {
        val normalized = message.replace("ي", "ی").replace("ك", "ک")
            .replace(" ", "").replace("‌", "").lowercase()
        return normalized.contains("نورصفحه") || normalized.contains("روشناییصفحه") ||
            normalized.contains("نورنمایشگر") || normalized.contains("روشنایینمایشگر")
    }

    private fun send() {
        val prefs = getSharedPreferences("provider_settings", MODE_PRIVATE)
        val storedProvider = prefs.getInt("provider_index", 0)
        val selectedProvider = if (storedProvider in listOf(0, 9, 10)) storedProvider else 0
        val url = prefs.getString("endpoint_$selectedProvider", "")?.trim().orEmpty()
        val modelId = prefs.getString("model_$selectedProvider", "")?.trim().orEmpty()
        val key = try { ApiKeyVault(this).read(selectedProvider.toString()) } catch (_: Exception) { "" }
        val message = prompt.text.toString().trim()
        if (message.isEmpty()) return
        if (isBrightnessRequest(message) && !Settings.System.canWrite(this)) {
            AlertDialog.Builder(this).setTitle("مجوز تغییر روشنایی")
                .setMessage("برای تغییر مستقیم نور صفحه، باید اجازه تغییر تنظیمات سیستم را فعال کنی.")
                .setNegativeButton("بعداً", null)
                .setPositiveButton("رفتن به تنظیمات") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:$packageName")))
                }.show()
            return
        }
        if (key.isEmpty() || modelId.isEmpty() || !url.startsWith("https://")) {
            bubble("ابتدا از منوی تنظیمات، ارائه‌دهنده، مدل، نشانی API و کلید را کامل و ذخیره کن.", false)
            return
        }
        if (!consented) {
            AlertDialog.Builder(this).setTitle("اجازه ارسال داده")
                .setMessage("متن صفحه‌های باز و فهرست برنامه‌ها برای سرویس مدل در $url ارسال می‌شود.")
                .setNegativeButton("لغو", null)
                .setPositiveButton("اجازه می‌دهم") { _, _ -> consented = true; send() }
                .show()
            return
        }
        val current = AgentRunner(this, url, key, modelId, { usedModel, headers ->
            ProviderQuotaLedger(this).record(selectedProvider.toString(), usedModel, headers)
        }) { text -> runOnUiThread { status.text = text } }
        runner = current
        prompt.setText("")
        bubble(message, true)
        status.text = "در حال انجام..."
        setRunning(true)
        task = executor.submit {
            val result = try { current.run(message) }
            catch (_: InterruptedException) { "مأموریت لغو شد." }
            catch (e: Exception) { "خطا: ${e.message}" }
            runOnUiThread {
                if (runner === current) {
                    runner = null; task = null; status.text = "آماده"; setRunning(false)
                    bubble(result, false)
                }
            }
        }
    }

    fun stopCurrentMission() {
        val current = runner ?: return
        current.cancel(); task?.cancel(true)
        runner = null; task = null; status.text = "متوقف شد"; setRunning(false)
        bubble("مأموریت متوقف شد.", false)
    }

    override fun onDestroy() {
        runner?.cancel()
        executor.shutdownNow()
        super.onDestroy()
    }
}