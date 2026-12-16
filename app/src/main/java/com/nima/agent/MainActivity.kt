package com.nima.agent

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.Future

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var endpoint: EditText
    private lateinit var model: EditText
    private lateinit var apiKey: EditText
    private lateinit var provider: Spinner
    private lateinit var keyVault: ApiKeyVault
    private lateinit var quotaLedger: ProviderQuotaLedger
    private lateinit var quotaView: TextView
    private val providerNames = listOf("OpenRouter", "Groq", "Google Gemini", "Cloudflare Workers AI", "SambaNova", "NVIDIA NIM", "Z.ai", "OpenCode Console (اعتباری)", "سرویس سازگار سفارشی")
    private val providerEndpoints = listOf("https://openrouter.ai/api/v1/chat/completions", "https://api.groq.com/openai/v1/chat/completions", "https://generativelanguage.googleapis.com", "https://api.cloudflare.com/client/v4/accounts/ACCOUNT_ID/ai/v1/chat/completions", "https://api.sambanova.ai/v1/chat/completions", "https://integrate.api.nvidia.com/v1/chat/completions", "https://api.z.ai/api/paas/v4/chat/completions", "https://opencode.ai/inference/openai/v1/chat/completions", "https://api.openai.com/v1/chat/completions")
    private lateinit var prompt: EditText
    private lateinit var chat: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var settingsCard: LinearLayout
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
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(label("Nima Agent", 21f, ink).apply { paint.isFakeBoldText = true })
        status = label("", 12f, muted).apply {
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        titles.addView(status)
        header.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(chip("پاک‌کردن") { if (runner == null) welcome() })
        header.addView(chip("تنظیمات") {
            settingsCard.visibility = if (settingsCard.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        root.addView(header)

        keyVault = ApiKeyVault(this)
        quotaLedger = ProviderQuotaLedger(this)
        settingsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(14))
            background = shape(Color.WHITE, 18, line)
        }
        settingsCard.addView(label("ارائه‌دهنده هوش مصنوعی", 12f, muted), params(-1, -2, 6))
        provider = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, providerNames)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        settingsCard.addView(provider, params(-1, -2, 4))
        val savedPrefs = getSharedPreferences("provider_settings", MODE_PRIVATE)
        val savedProvider = savedPrefs.getInt("provider_index", 0).coerceIn(providerNames.indices)
        provider.setSelection(savedProvider)
        endpoint = setting("نشانی API (خودکار؛ قابل ویرایش)", providerEndpoints[savedProvider])
        model = setting("شناسه مدل یا فهرست مدل‌ها (با کاما جدا کن)", "openrouter/free")
        settingsCard.addView(chip("دریافت فهرست مدل‌های رایگان OpenRouter") { loadFreeOpenRouterModels() }, params(-1, -2, 8))
        settingsCard.addView(chip("استفاده از مدل‌های رایگان در OpenCode") { openOpenCodeFreeModels() }, params(-1, -2, 6))
        apiKey = setting("کلید API این ارائه‌دهنده", "")
        apiKey.inputType = 129
        try { apiKey.setText(keyVault.read(savedProvider.toString())) } catch (_: Exception) { apiKey.setText("") }
        provider.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                val previous = savedPrefs.getInt("provider_index", savedProvider).coerceIn(providerNames.indices)
                try { keyVault.save(previous.toString(), apiKey.text.toString()) } catch (_: Exception) {}
                savedPrefs.edit().putString("endpoint_$previous", endpoint.text.toString())
                    .putString("model_$previous", model.text.toString()).apply()
                endpoint.setText(savedPrefs.getString("endpoint_$position", providerEndpoints[position]))
                model.setText(savedPrefs.getString("model_$position", if (position == 0) "openrouter/free" else ""))
                try { apiKey.setText(keyVault.read(position.toString())) } catch (_: Exception) { apiKey.setText("") }
                savedPrefs.edit().putInt("provider_index", position).apply()
                updateQuotaDisplay()
            }
        }
        settingsCard.addView(chip("ذخیره امن کلید و تنظیمات") {
            try {
                keyVault.save(provider.selectedItemPosition.toString(), apiKey.text.toString())
                savedPrefs.edit().putInt("provider_index", provider.selectedItemPosition)
                    .putString("endpoint_${provider.selectedItemPosition}", endpoint.text.toString())
                    .putString("model_${provider.selectedItemPosition}", model.text.toString()).apply()
                updateQuotaDisplay()
                bubble("کلید API با Android Keystore رمزگذاری و ذخیره شد.", false)
            } catch (e: Exception) { bubble("ذخیره کلید انجام نشد: ${e.message}", false) }
        }, params(-1, -2, 8))
        settingsCard.addView(label(
            "OpenCode رایگان فقط داخل برنامه رسمی خودش کار می‌کند. در NimaAgent فقط مدل‌های رایگان OpenRouter از کاتالوگ زنده و با قیمت ورودی و خروجی صفر انتخاب می‌شوند؛ سهمیه رایگان محدود است. کلید هر سرویس جداگانه و رمزگذاری‌شده نگهداری می‌شود.",
            11f, muted
        ), params(-1, -2, 4))
        settingsCard.addView(label("پایش سهمیه و زمان ریست", 14f, ink).apply { paint.isFakeBoldText = true }, params(-1, -2, 12))
        quotaView = label("", 12f, muted).apply {
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = shape(this@MainActivity.background, 12)
            textDirection = View.TEXT_DIRECTION_RTL
        }
        settingsCard.addView(quotaView, params(-1, -2, 4))
        updateQuotaDisplay()
        settingsCard.addView(label("دسترسی‌های موردنیاز", 14f, ink).apply {
            paint.isFakeBoldText = true
        }, params(-1, -2, 10))
        settingsCard.addView(chip("فعال‌سازی کنترل صفحه (Accessibility)") {
            openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }, params(-1, -2, 8))
        settingsCard.addView(chip("اجازه تغییر تنظیمات سیستم (نور صفحه)") {
            requestWriteSettingsAccess()
        }, params(-1, -2, 8))
        settingsCard.addView(label(
            "مدیریت مجوزهای برنامه، اعلان‌ها و سایر دسترسی‌های قابل‌کنترل در اندروید",
            11f, muted
        ), params(-1, -2, 4))
        settingsCard.addView(chip("مدیریت مجوزها و اطلاعات برنامه") {
            openAppDetails()
        }, params(-1, -2, 8))
        settingsCard.addView(chip("بازکردن تنظیمات کلی گوشی") {
            openSystemSettings(Settings.ACTION_SETTINGS)
        }, params(-1, -2, 8))
        settingsCard.addView(label(
            "فقط دسترسی‌های لازم فعال شوند. اندروید اجازه اعطای خودکار همه مجوزها را نمی‌دهد؛ هر مجوز حساس باید در صفحه رسمی سیستم و با انتخاب خودت فعال شود.",
            11f, muted
        ), params(-1, -2, 4))
        root.addView(settingsCard, params(-1, -2, 4).apply { setMargins(dp(12), dp(4), dp(12), 0) })

        chat = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        chatScroll = ScrollView(this).apply { addView(chat) }
        root.addView(chatScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bar = LinearLayout(this).apply {
            gravity = Gravity.BOTTOM
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        prompt = EditText(this).apply {
            hint = "دستور خود را بنویس..."
            textSize = 15f
            maxLines = 4
            setTextColor(ink)
            setHintTextColor(muted)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = shape(Color.WHITE, 24, line)
        }
        bar.addView(prompt, LinearLayout.LayoutParams(0, -2, 1f))
        action = label("ارسال", 15f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            setOnClickListener { if (runner == null) send() else stopCurrentMission() }
        }
        bar.addView(action, LinearLayout.LayoutParams(dp(68), dp(48)).apply { marginStart = dp(8) })
        root.addView(bar)

        root.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                view.setPadding(i.left, i.top, i.right, i.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom
                )
            }
            insets
        }
        setContentView(root)
        lightSystemBars()
        setRunning(false)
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

    private fun params(width: Int, height: Int, top: Int) =
        LinearLayout.LayoutParams(width, height).apply { topMargin = dp(top) }

    private fun shape(fill: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    private fun chip(value: String, onClick: () -> Unit) = label(value, 13f, accent).apply {
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = shape(Color.rgb(238, 237, 253), 20)
        layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) }
        setOnClickListener { onClick() }
    }

    private fun setting(title: String, value: String): EditText {
        settingsCard.addView(label(title, 12f, muted), params(-1, -2, 6))
        val field = EditText(this).apply {
            setText(value)
            textSize = 13f
            setTextColor(ink)
            setSingleLine(true)
            textDirection = View.TEXT_DIRECTION_LTR
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = shape(this@MainActivity.background, 12)
        }
        settingsCard.addView(field, params(-1, -2, 4))
        return field
    }

    private fun bubble(message: String, mine: Boolean) {
        val view = label(message, 15f, if (mine) Color.WHITE else ink).apply {
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setLineSpacing(0f, 1.15f)
            maxWidth = (resources.displayMetrics.widthPixels * 0.82).toInt()
            background = if (mine) shape(accent, 18) else shape(Color.WHITE, 18, line)
            setTextIsSelectable(true)
        }
        chat.addView(view, params(-2, -2, 8).apply { gravity = if (mine) Gravity.START else Gravity.END })
        chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun welcome() {
        chat.removeAllViews()
        bubble("سلام! بگو روی گوشی چه کاری انجام بدهم.", false)
        listOf("تنظیمات را باز کن", "پیام‌رسان را باز کن").forEach { example ->
            chat.addView(chip(example) { prompt.setText(example) }, params(-2, -2, 8).apply { gravity = Gravity.END })
        }
    }

    private fun setRunning(running: Boolean) {
        action.text = if (running) "توقف" else "ارسال"
        action.background = shape(if (running) danger else accent, 24)
    }

    override fun onResume() {
        super.onResume()
        if (runner != null) return
        val accessibility = if (NimaAccessibilityService.isConnected) "● سرویس متصل است"
        else "○ سرویس متصل نیست (برای تنظیم لمس کن)"
        val writeAccess = if (Settings.System.canWrite(this)) "مجوز تغییر تنظیمات: فعال"
        else "مجوز تغییر تنظیمات: غیرفعال"
        status.text = "$accessibility | $writeAccess"
    }

    private fun openSystemSettings(action: String) {
        try {
            startActivity(Intent(action))
        } catch (e: Exception) {
            bubble("بازکردن تنظیمات ممکن نشد: " + e.message, false)
        }
    }

    private fun openAppDetails() {
        try {
            startActivity(Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            ))
        } catch (e: Exception) {
            bubble("بازکردن صفحه اطلاعات برنامه ممکن نشد: " + e.message, false)
        }
    }

    private fun requestWriteSettingsAccess() {
        if (Settings.System.canWrite(this)) {
            bubble("مجوز تغییر تنظیمات سیستم قبلاً فعال شده است.", false)
            return
        }
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (e: Exception) {
            bubble("بازکردن صفحه مجوز ممکن نشد: " + e.message, false)
        }
    }

    private fun isBrightnessRequest(message: String): Boolean {
        val normalized = message.replace("ي", "ی").replace("ك", "ک")
            .replace(" ", "").replace("‌", "").lowercase()
        return normalized.contains("نورصفحه") || normalized.contains("روشناییصفحه") ||
            normalized.contains("نورنمایشگر") || normalized.contains("روشنایینمایشگر")
    }

    private fun loadFreeOpenRouterModels() {
        if (provider.selectedItemPosition != 0) { bubble("برای دریافت کاتالوگ رایگان، ابتدا ارائه‌دهنده OpenRouter را انتخاب کن.", false); return }
        val key = apiKey.text.toString().trim()
        if (key.isEmpty()) { bubble("ابتدا کلید API رایگان OpenRouter را وارد کن.", false); return }
        bubble("در حال دریافت فهرست زنده مدل‌های رایگان...", false)
        executor.submit {
            try {
                val models = FreeModelCatalog.fetchOpenRouter(key)
                runOnUiThread {
                    if (models.isEmpty()) bubble("مدل رایگان قابل انتخابی دریافت نشد؛ اتصال، کلید و کاتالوگ را بررسی کن.", false)
                    else {
                        val labels = models.map { it.name + " · " + it.id }.toTypedArray()
                        AlertDialog.Builder(this).setTitle("مدل‌های رایگان OpenRouter")
                            .setItems(labels) { _, which ->
                                model.setText(models[which].id)
                                getSharedPreferences("provider_settings", MODE_PRIVATE).edit().putString("model_0", models[which].id).apply()
                                updateQuotaDisplay()
                                bubble("مدل " + models[which].id + " انتخاب شد؛ سهمیه رایگان محدود است.", false)
                            }.setNegativeButton("بستن", null).show()
                    }
                }
            } catch (e: Exception) { runOnUiThread { bubble("دریافت کاتالوگ ناموفق بود: " + e.message, false) } }
        }
    }

    private fun openOpenCodeFreeModels() {
        AlertDialog.Builder(this).setTitle("مدل‌های رایگان OpenCode")
            .setMessage("مدل‌های رایگان OpenCode فقط داخل برنامه رسمی OpenCode قابل استفاده‌اند و فراخوانی مستقیم از NimaAgent با خطای 403 رد می‌شود. در OpenCode از فهرست /models یک مدل رایگان انتخاب کن. این مسیر مدل را به NimaAgent متصل نمی‌کند.")
            .setNegativeButton("فعلاً نه", null)
            .setPositiveButton("بازکردن OpenCode") { _, _ ->
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://opencode.ai/download"))) }
                catch (e: Exception) { bubble("بازکردن صفحه OpenCode ممکن نشد: " + e.message, false) }
            }.show()
    }

    private fun updateQuotaDisplay() {
        if (!::quotaView.isInitialized || !::quotaLedger.isInitialized || !::provider.isInitialized || !::model.isInitialized) return
        val index = provider.selectedItemPosition.coerceIn(providerNames.indices)
        val models = model.text.toString().split(',', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        quotaView.text = quotaLedger.summary(index.toString(), models, providerNames[index].substringBefore(" ("))
    }

    private fun send() {
        val key = apiKey.text.toString().trim()
        val message = prompt.text.toString().trim()
        val url = endpoint.text.toString().trim()
        val modelId = model.text.toString().trim()
        if (::quotaView.isInitialized) updateQuotaDisplay()
        try { keyVault.save(provider.selectedItemPosition.toString(), key) } catch (_: Exception) {}
        getSharedPreferences("provider_settings", MODE_PRIVATE).edit()
            .putInt("provider_index", provider.selectedItemPosition)
            .putString("endpoint_${provider.selectedItemPosition}", url)
            .putString("model_${provider.selectedItemPosition}", modelId).apply()
        if (message.isEmpty()) return
        if (isBrightnessRequest(message) && !Settings.System.canWrite(this)) {
            AlertDialog.Builder(this).setTitle("مجوز تغییر روشنایی")
                .setMessage("برای تغییر مستقیم نور صفحه، اندروید باید اجازه «تغییر تنظیمات سیستم» را به Nima Agent بدهد. در صفحه بعد گزینه اجازه تغییر تنظیمات را فعال کن و سپس به برنامه برگرد و دستور را دوباره بفرست.")
                .setNegativeButton("بعداً", null)
                .setPositiveButton("رفتن به تنظیمات") { _, _ -> requestWriteSettingsAccess() }
                .show()
            return
        }
        if (key.isEmpty() || modelId.isEmpty() || !url.startsWith("https://")) {
            settingsCard.visibility = View.VISIBLE
            bubble("کلید API، شناسه مدل و نشانی HTTPS را در تنظیمات وارد کن.", false)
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
        val selectedProvider = provider.selectedItemPosition
        val current = AgentRunner(this, url, key, modelId,
            { usedModel, headers ->
                quotaLedger.record(selectedProvider.toString(), usedModel, headers)
                runOnUiThread { updateQuotaDisplay() }
            }) { text -> runOnUiThread { status.text = text } }
        runner = current
        prompt.setText("")
        settingsCard.visibility = View.GONE
        bubble(message, true)
        status.text = "در حال انجام..."
        setRunning(true)
        task = executor.submit {
            val result = try {
                current.run(message)
            } catch (_: InterruptedException) {
                "مأموریت لغو شد."
            } catch (e: Exception) {
                "خطا: ${e.message}"
            }
            runOnUiThread {
                if (runner === current) {
                    finishMission("آماده")
                    bubble(result, false)
                }
            }
        }
    }

    private fun finishMission(state: String) {
        runner = null
        task = null
        status.text = state
        setRunning(false)
    }

    fun stopCurrentMission() {
        val current = runner ?: return
        current.cancel()
        task?.cancel(true)
        finishMission("متوقف شد")
        bubble("مأموریت متوقف شد.", false)
    }

    override fun onDestroy() {
        runner?.cancel()
        executor.shutdownNow()
        super.onDestroy()
    }
}
