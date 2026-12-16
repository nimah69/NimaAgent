package com.nima.agent

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.graphics.Color
import android.graphics.Rect
import android.view.Gravity
import android.view.ViewGroup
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
    private lateinit var rootScroll: ScrollView
    private lateinit var sendButton: Button
    private lateinit var stopButton: Button
    private lateinit var accessibilityStatus: TextView
    private lateinit var missionStatus: TextView
    private lateinit var screenPreview: TextView
    private val uiHandler = Handler(Looper.getMainLooper())
    private val previewUpdater = object : Runnable { override fun run() { if (::screenPreview.isInitialized && NimaAccessibilityService.isConnected) screenPreview.text = NimaAccessibilityService.latestScreenText; uiHandler.postDelayed(this, 1000) } }
    private var requestInProgress = false
    private var missionId = 0L
    private var currentRequest: CloudChatRequest? = null
    private var currentTask: Future<*>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 23, 42)
        window.navigationBarColor = Color.rgb(15, 23, 42)
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        refreshAccessibilityStatus()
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
            text = "نسخه آزمایشی ۰٫۲ — چت ابری و هسته کنترل محلی"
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
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 132))

        page.addView(TextView(this).apply {
            text = "دسترسی مشاهده رابط کاربری"
            textSize = 15f
            setTextColor(Color.rgb(15, 23, 42))
        }, matchWrap())
        accessibilityStatus = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.DKGRAY)
            setPadding(0, 3, 0, 3)
        }
        page.addView(accessibilityStatus, matchWrap())
        screenPreview = TextView(this).apply { text = "در انتظار محتوای صفحه..."; textSize = 12f; setTextColor(Color.DKGRAY); setPadding(10, 10, 10, 10); setBackgroundColor(Color.WHITE) }
        page.addView(TextView(this).apply { text = "پیش‌نمایش محتوای قابل‌دسترسی صفحه (محلی)"; textSize = 14f; setTextColor(Color.rgb(15, 23, 42)) }, matchWrap())
        page.addView(ScrollView(this).apply { addView(screenPreview) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 120))
        page.addView(Button(this).apply {
            text = "تنظیم دسترسی Accessibility"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }, matchWrap())

        missionStatus = TextView(this).apply {
            text = "وضعیت مأموریت: آماده"
            textSize = 13f
            setTextColor(Color.rgb(30, 41, 59))
            setPadding(0, 5, 0, 5)
        }
        page.addView(missionStatus, matchWrap())
        stopButton = Button(this).apply {
            text = "توقف اضطراری"
            isEnabled = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(185, 28, 28))
            setOnClickListener { stopCurrentMission() }
        }
        page.addView(stopButton, matchWrap())

        transcript = TextView(this).apply {
            text = "آماده‌ام. ابتدا کلید API معتبر وارد کن.\n"
            textSize = 15f
            setTextColor(Color.rgb(30, 41, 59))
            setPadding(12, 12, 12, 12)
            setBackgroundColor(Color.WHITE)
        }
        page.addView(transcript, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        prompt = EditText(this).apply {
            hint = "دستور یا پیام خود را بنویس..."
            minLines = 2
            maxLines = 4
            textSize = 16f
            gravity = Gravity.TOP
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    rootScroll.postDelayed({
                        if (!isFinishing) {
                            val rect = Rect()
                            getDrawingRect(rect)
                            rootScroll.offsetDescendantRectToMyCoords(this, rect)
                            rootScroll.smoothScrollTo(0, rect.bottom + 24)
                        }
                    }, 350)
                }
            }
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
            text = "متن قابل‌دسترسی صفحه فقط به‌صورت محلی نمایش داده می‌شود؛ فیلدهای رمز پنهان می‌شوند و هیچ کلیک یا تایپی انجام نمی‌شود."
            textSize = 11f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
        }, matchWrap())
        rootScroll = ScrollView(this).apply {
            isFillViewport = true
            isSmoothScrollingEnabled = true
            addView(page, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        setContentView(rootScroll)
        refreshAccessibilityStatus()
        uiHandler.removeCallbacks(previewUpdater)
        uiHandler.post(previewUpdater)
    }

    private fun field(label: String, value: String): EditText =
        EditText(this).apply {
            hint = label
            setText(value)
            textSize = 14f
            setSingleLine(true)
        }

    private fun matchWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, NimaAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        return splitter.any { it.equals(expected, ignoreCase = true) }
    }

    private fun refreshAccessibilityStatus() {
        if (!::accessibilityStatus.isInitialized) return
        accessibilityStatus.text = when {
            NimaAccessibilityService.isConnected ->
                "وضعیت: فعال و متصل | آخرین برنامه: ${NimaAccessibilityService.lastObservedPackage} | ${NimaAccessibilityService.lastEventType} | رویدادها: ${NimaAccessibilityService.observedEvents}"
            isAccessibilityEnabled() -> "وضعیت: مجوز روشن است؛ سرویس هنوز متصل نشده."
            else -> "وضعیت: غیرفعال"
        }
    }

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
        missionId += 1
        val thisMission = missionId
        missionStatus.text = "وضعیت مأموریت: در حال اجرا"
        stopButton.isEnabled = true
        sendButton.isEnabled = false

        currentTask = executor.submit {
            var instruction = userText
            var finalResult = ""
            var steps = 0
            while (steps < 12 && thisMission == missionId && !Thread.currentThread().isInterrupted) {
                val screenContext = NimaAccessibilityService.latestScreenText.take(5000)
                val agentPrompt = "تو عامل کنترل گوشی هستی. درخواست کاربر: " + instruction +
                    "\nمتن فعلی صفحه: " + screenContext +
                    "\nدر هر نوبت حداکثر یک دستور دقیق بده: ACTION:scroll_forward یا ACTION:scroll_backward یا ACTION:click|متن دقیق عنصر یا ACTION:type|متن. پیمایش، بازکردن برنامه/منو/صفحه، کلیک‌های عادی و تایپ در فیلدهای عادی را انجام بده. برای پرداخت، خرید، انتقال وجه، حذف، ارسال/انتشار محتوا، ثبت نهایی سفارش و تأییدهای برگشت‌ناپذیر اقدام نکن و از کاربر اجازه بخواه. اگر کار تمام است پاسخ عادی بده. بعد از هر اقدام با متن تازه صفحه تصمیم بگیر و از تکرار بی‌نتیجه خودداری کن."
                val request = CloudChatRequest(url, key, modelId, agentPrompt)
                currentRequest = request
                val result = request.execute()
                currentRequest = null
                if (thisMission != missionId || Thread.currentThread().isInterrupted) break
                val command = result.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("ACTION:") }
                if (command == null) {
                    finalResult = result
                    break
                }
                val action = command.removePrefix("ACTION:").trim()
                val parts = action.split("|", limit = 2)
                val actionName = parts[0].trim().lowercase()
                val argument = parts.getOrNull(1)?.trim().orEmpty()
                if (actionName !in setOf("scroll_forward", "scroll_backward", "click", "type")) {
                    finalResult = result
                    break
                }
                if ((actionName == "click" || actionName == "type") && argument.isBlank()) {
                    finalResult = "دستور عامل هدف یا متن مشخصی نداشت."
                    break
                }
                val actionResult = NimaAccessibilityService.instance?.performLocalAction(
                    actionName, if (actionName == "click") argument else "", if (actionName == "type") argument else ""
                ) ?: "سرویس Accessibility متصل نیست."
                if (actionResult.startsWith("REQUIRES_CONFIRMATION:")) {
                    finalResult = "ACTION:$actionName|$argument"
                    break
                }
                steps++
                runOnUiThread {
                    if (thisMission == missionId && !isFinishing) missionStatus.text = "وضعیت مأموریت: مرحله $steps از ۱۲ | $actionResult"
                }
                if (!actionResult.contains("انجام شد") && !actionResult.contains("کلیک شد") && !actionResult.contains("وارد شد")) {
                    finalResult = actionResult
                    break
                }
                Thread.sleep(500)
                instruction = "اقدام قبلی انجام شد. صفحه جدید را از روی متن فعلی بررسی کن و مرحله بعدی مأموریت اصلی را انجام بده؛ اگر کار تمام شده پاسخ نهایی بده."
                continue

            }
            if (steps >= 12 && finalResult.isBlank()) finalResult = "برای ایمنی، مأموریت پس از ۱۲ اقدام متوقف شد."
            if (finalResult.isBlank() && thisMission != missionId) finalResult = "مأموریت لغو شد."
            runOnUiThread {
                if (thisMission != missionId || isFinishing) return@runOnUiThread
                requestInProgress = false
                currentRequest = null
                currentTask = null
                sendButton.isEnabled = true
                stopButton.isEnabled = false
                missionStatus.text = "وضعیت مأموریت: پایان‌یافته"
                handleAgentResponse(finalResult)
            }
        }
    }

    private fun handleAgentResponse(raw: String) {
        val command = raw.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("ACTION:") }
        if (command == null) { append("\n$raw"); return }
        val parts = command.removePrefix("ACTION:").split("|", limit = 2)
        val action = parts[0].trim()
        val argument = parts.getOrNull(1)?.trim().orEmpty()
        if (action == "scroll_forward" || action == "scroll_backward") {
            val result = NimaAccessibilityService.instance?.performLocalAction(action) ?: "سرویس Accessibility متصل نیست."
            append("\nاقدام عامل: $result"); return
        }
        if (action == "click" || action == "type") {
            val description = if (action == "click") "کلیک روی «$argument»" else "تایپ متن در فیلد"
            AlertDialog.Builder(this).setTitle("تأیید اقدام حساس").setMessage("$description\n\nاین اقدام حساس تشخیص داده شده؛ فقط با تأیید تو اجرا می‌شود.")
                .setNegativeButton("لغو", null).setPositiveButton("اجرا") { _, _ ->
                    val result = NimaAccessibilityService.instance?.performLocalAction(action, argument, argument, confirmed = true) ?: "سرویس Accessibility متصل نیست."
                    append("\nاقدام عامل: $result")
                }.show()
            append("\nاقدام حساس برای تأیید تو متوقف شد."); return
        }
        append("\n$raw")
    }
    private fun stopCurrentMission() {
        if (!requestInProgress) {
            append("\nمأموریت فعالی وجود ندارد.")
            return
        }
        missionId += 1
        currentRequest?.cancel()
        currentTask?.cancel(true)
        currentRequest = null
        currentTask = null
        requestInProgress = false
        sendButton.isEnabled = true
        stopButton.isEnabled = false
        missionStatus.text = "وضعیت مأموریت: با توقف اضطراری لغو شد"
        append("\n\nتوقف اضطراری: درخواست جاری لغو شد. اگر سرویس مقصد قبلاً درخواست را دریافت کرده باشد، توقف نمی‌تواند اثر آن را پس بگیرد.")
    }

    private fun append(text: String) {
        transcript.append(text)
        if (::rootScroll.isInitialized) {
            rootScroll.post { rootScroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(previewUpdater)
        currentRequest?.cancel()
        executor.shutdownNow()
        super.onDestroy()
    }
}