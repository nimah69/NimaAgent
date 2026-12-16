package com.nima.agent

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.util.concurrent.Executors

class SettingsActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var provider: Spinner
    private lateinit var endpoint: EditText
    private lateinit var model: EditText
    private lateinit var apiKey: EditText
    private lateinit var quotaView: TextView
    private lateinit var keyVault: ApiKeyVault
    private val providerNames = listOf("OpenRouter", "Groq", "Google Gemini", "Cloudflare Workers AI", "SambaNova", "NVIDIA NIM", "Z.ai", "OpenCode Console (اعتباری)", "سرویس سازگار سفارشی", "Token Harbor (رایگان)", "APInex (رایگان)")
    private val providerEndpoints = listOf(
        "https://openrouter.ai/api/v1/chat/completions",
        "https://api.groq.com/openai/v1/chat/completions",
        "https://generativelanguage.googleapis.com",
        "https://api.cloudflare.com/client/v4/accounts/ACCOUNT_ID/ai/v1/chat/completions",
        "https://api.sambanova.ai/v1/chat/completions",
        "https://integrate.api.nvidia.com/v1/chat/completions",
        "https://api.z.ai/api/paas/v4/chat/completions",
        "https://opencode.ai/inference/openai/v1/chat/completions",
        "https://api.openai.com/v1/chat/completions",
        "https://tokenharbor.ai/v1/chat/completions",
        "https://api.apinex.bond/v1/chat/completions"
    )
    private val bg = Color.rgb(244, 245, 251)
    private val ink = Color.rgb(24, 27, 45)
    private val muted = Color.rgb(110, 116, 139)
    private val accent = Color.rgb(79, 70, 229)
    private val line = Color.rgb(226, 228, 240)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        keyVault = ApiKeyVault(this)
        val prefs = getSharedPreferences("provider_settings", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(bg)
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(10))
        }
        header.addView(label("تنظیمات Nima Agent", 20f, ink).apply { paint.isFakeBoldText = true },
            LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(chip("بازگشت") { finish() })
        root.addView(header)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(20))
        }
        val section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(16))
            background = shape(Color.WHITE, 18, line)
        }
        section.addView(label("اتصال به ارائه‌دهنده هوش مصنوعی", 16f, ink).apply {
            paint.isFakeBoldText = true
        })
        section.addView(label("ارائه‌دهنده", 12f, muted), params(-1, -2, 12))
        provider = Spinner(this).apply {
            adapter = ArrayAdapter(this@SettingsActivity, android.R.layout.simple_spinner_dropdown_item, providerNames)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setSelection(prefs.getInt("provider_index", 0).coerceIn(providerNames.indices))
        }
        section.addView(provider, params(-1, -2, 4))
        endpoint = field(section, "نشانی API", "", 10)
        model = field(section, "شناسه مدل (چند مدل را با کاما جدا کن)", "", 10)
        section.addView(chip("دریافت فهرست مدل‌های رایگان OpenRouter") { loadFreeOpenRouterModels() },
            params(-1, -2, 8))
        section.addView(chip("راهنمای مدل‌های رایگان OpenCode") { openOpenCodeInfo() },
            params(-1, -2, 6))
        section.addView(chip("راهنمای اتصال رایگان Token Harbor") { openTokenHarborInfo() },
            params(-1, -2, 6))
        section.addView(chip("راهنمای اتصال رایگان APInex") { openApinexInfo() },
            params(-1, -2, 6))
        apiKey = field(section, "کلید API این ارائه‌دهنده", "", 10).apply { inputType = 129 }
        section.addView(chip("ذخیره امن کلید و تنظیمات") { saveSettings(true) }, params(-1, -2, 10))
        section.addView(label(
            "کلید هر ارائه‌دهنده جداگانه با Android Keystore رمزگذاری می‌شود. برای APInex فقط شناسه free/deepseek-v4.1-flash را انتخاب کن تا درخواست به مسیر رایگان ارسال شود. سهمیه رایگان محدود است؛ هیچ مدل پولی یا جایگزین خودکاری تنظیم نشده است.",
            12f, muted
        ), params(-1, -2, 10))
        content.addView(section)

        val quotaSection = cardSection(content, "پایش سهمیه و زمان ریست")
        quotaView = label("", 12f, muted).apply {
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = shape(bg, 12)
            textDirection = View.TEXT_DIRECTION_RTL
        }
        quotaSection.addView(quotaView, params(-1, -2, 8))

        val access = cardSection(content, "دسترسی‌های اندروید")
        access.addView(label("کنترل برنامه‌های دیگر به مجوز Accessibility نیاز دارد. تغییر روشنایی نیز مجوز جداگانه سیستم را می‌خواهد.", 12f, muted),
            params(-1, -2, 6))
        access.addView(chip("تنظیم سرویس کنترل صفحه (Accessibility)") {
            openSystemSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }, params(-1, -2, 8))
        access.addView(chip("اجازه تغییر تنظیمات سیستم (روشنایی)") {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }, params(-1, -2, 8))
        access.addView(chip("مدیریت مجوزها و اطلاعات برنامه") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }, params(-1, -2, 8))
        access.addView(chip("تنظیمات کلی گوشی") { openSystemSettings(Settings.ACTION_SETTINGS) },
            params(-1, -2, 8))

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content, android.widget.FrameLayout.LayoutParams(-1, -2))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        provider.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val previous = prefs.getInt("provider_index", position).coerceIn(providerNames.indices)
                if (previous != position && ::apiKey.isInitialized) saveProviderOnly(previous)
                endpoint.setText(prefs.getString("endpoint_$position", providerEndpoints[position]))
                model.setText(prefs.getString("model_$position", defaultModel(position)))
                try { apiKey.setText(keyVault.read(position.toString())) } catch (_: Exception) { apiKey.setText("") }
                prefs.edit().putInt("provider_index", position).apply()
                refreshQuota()
            }
        }
        val initial = provider.selectedItemPosition
        endpoint.setText(prefs.getString("endpoint_$initial", providerEndpoints[initial]))
        model.setText(prefs.getString("model_$initial", defaultModel(initial)))
        try { apiKey.setText(keyVault.read(initial.toString())) } catch (_: Exception) { apiKey.setText("") }
        refreshQuota()
    }

    private fun defaultModel(index: Int): String = when (index) {
        0 -> "openrouter/free"
        9 -> "deepseek-v4.1-flash:free"
        10 -> "free/deepseek-v4.1-flash"
        else -> ""
    }

    private fun saveProviderOnly(index: Int) {
        val prefs = getSharedPreferences("provider_settings", MODE_PRIVATE)
        try { keyVault.save(index.toString(), apiKey.text.toString()) } catch (_: Exception) {}
        prefs.edit().putString("endpoint_$index", endpoint.text.toString())
            .putString("model_$index", model.text.toString()).apply()
    }

    private fun saveSettings(showMessage: Boolean) {
        val index = provider.selectedItemPosition
        try {
            keyVault.save(index.toString(), apiKey.text.toString())
            getSharedPreferences("provider_settings", MODE_PRIVATE).edit()
                .putInt("provider_index", index)
                .putString("endpoint_$index", endpoint.text.toString())
                .putString("model_$index", model.text.toString()).apply()
            refreshQuota()
            if (showMessage) toast("تنظیمات و کلید به‌صورت رمزگذاری‌شده ذخیره شد.")
        } catch (e: Exception) { toast("ذخیره انجام نشد: ${e.message}") }
    }

    private fun refreshQuota() {
        if (!::quotaView.isInitialized || !::provider.isInitialized || !::model.isInitialized) return
        val index = provider.selectedItemPosition.coerceIn(providerNames.indices)
        val models = model.text.toString().split(',', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        quotaView.text = ProviderQuotaLedger(this).summary(index.toString(), models, providerNames[index].substringBefore(" ("))
    }

    private fun loadFreeOpenRouterModels() {
        if (provider.selectedItemPosition != 0) { toast("ابتدا OpenRouter را انتخاب کن."); return }
        val key = apiKey.text.toString().trim()
        if (key.isEmpty()) { toast("ابتدا کلید API را وارد کن."); return }
        toast("در حال دریافت فهرست مدل‌ها...")
        executor.submit {
            try {
                val models = FreeModelCatalog.fetchOpenRouter(key)
                runOnUiThread {
                    if (models.isEmpty()) toast("مدل رایگانی دریافت نشد؛ اتصال و کلید را بررسی کن.")
                    else AlertDialog.Builder(this).setTitle("مدل‌های رایگان OpenRouter")
                        .setItems(models.map { "${it.name} · ${it.id}" }.toTypedArray()) { _, which ->
                            model.setText(models[which].id)
                            saveSettings(false)
                            refreshQuota()
                            toast("مدل انتخاب شد.")
                        }.setNegativeButton("بستن", null).show()
                }
            } catch (e: Exception) { runOnUiThread { toast("دریافت فهرست ناموفق بود: ${e.message}") } }
        }
    }

    private fun openTokenHarborInfo() {
        AlertDialog.Builder(this).setTitle("اتصال رایگان DeepSeek از Token Harbor")
            .setMessage(
                "۱) در Token Harbor حساب رایگان بساز و ایمیل را تأیید کن.\n" +
                "۲) از داشبورد یک Universal API Key بساز و در فیلد کلید API وارد کن.\n" +
                "۳) ارائه‌دهنده Token Harbor (رایگان) را انتخاب کن.\n" +
                "۴) نشانی API و مدل به‌صورت پیش‌فرض تنظیم شده‌اند: deepseek-v4.1-flash:free\n\n" +
                "مدل :free هزینه توکنی ندارد و از سهمیه رایگان چرخشی هفت‌روزه استفاده می‌کند؛ سهمیه نامحدود نیست. برای جلوگیری از هزینه، شناسه مدل را به نسخه بدون :free تغییر نده."
            )
            .setNegativeButton("بستن", null)
            .setPositiveButton("ساخت کلید API") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tokenharbor.ai/dashboard/api-keys")))
            }.show()
    }

    private fun openApinexInfo() {
        AlertDialog.Builder(this).setTitle("اتصال رایگان DeepSeek از APInex")
            .setMessage(
                "۱) در APInex حساب بساز و از داشبورد API Key دریافت کن.\n" +
                "۲) ارائه‌دهنده APInex (رایگان) را انتخاب کن و کلید را وارد کن.\n" +
                "۳) نشانی API و مدل رایگان به‌صورت پیش‌فرض تنظیم شده‌اند:\n" +
                "https://api.apinex.bond/v1/chat/completions\n" +
                "free/deepseek-v4.1-flash\n\n" +
                "طبق کاتالوگ فعلی APInex، تعرفه این شناسه صفر و محدودیت رایگان ۱۵ درخواست در دقیقه برای هر حساب است. سهمیه نامحدود یا تضمین‌شده نیست و ممکن است تغییر کند. فقط شناسه دارای پیشوند free/ را استفاده کن."
            )
            .setNegativeButton("بستن", null)
            .setPositiveButton("ساخت حساب و کلید API") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://apinex.bond/models/free-deepseek-v4-1-flash")))
            }.show()
    }

    private fun openOpenCodeInfo() {
        AlertDialog.Builder(this).setTitle("مدل‌های رایگان OpenCode")
            .setMessage("مدل‌های رایگان OpenCode فقط در برنامه رسمی خودش قابل استفاده‌اند و فراخوانی از برنامه‌های دیگر با خطای 403 رد می‌شود.")
            .setNegativeButton("بستن", null)
            .setPositiveButton("بازکردن وب‌سایت") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://opencode.ai/download")))
            }.show()
    }

    private fun openSystemSettings(action: String) {
        try { startActivity(Intent(action)) } catch (e: Exception) { toast("بازکردن تنظیمات ناموفق بود: ${e.message}") }
    }

    private fun field(parent: LinearLayout, title: String, value: String, top: Int): EditText {
        parent.addView(label(title, 12f, muted), params(-1, -2, top))
        return EditText(this).apply {
            setText(value); textSize = 13f; setTextColor(ink); setSingleLine(true)
            textDirection = View.TEXT_DIRECTION_LTR
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = shape(bg, 12)
            parent.addView(this, params(-1, -2, 4))
        }
    }

    private fun cardSection(parent: LinearLayout, title: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            background = shape(Color.WHITE, 18, line)
        }
        card.addView(label(title, 16f, ink).apply { paint.isFakeBoldText = true })
        parent.addView(card, params(-1, -2, 12))
        return card
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun params(width: Int, height: Int, top: Int) =
        LinearLayout.LayoutParams(width, height).apply { topMargin = dp(top) }
    private fun shape(fill: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }
    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
    }
    private fun chip(value: String, onClick: () -> Unit) = label(value, 13f, accent).apply {
        gravity = Gravity.CENTER; setPadding(dp(12), dp(10), dp(12), dp(10))
        background = shape(Color.rgb(238, 237, 253), 20)
        setOnClickListener { onClick() }
    }
    private fun toast(message: String) =
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}