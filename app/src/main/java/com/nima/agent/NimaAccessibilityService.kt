package com.nima.agent

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.Bundle

class NimaAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        lastObservedPackage = event.packageName?.toString() ?: lastObservedPackage
        lastEventType = when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "تغییر پنجره"
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> "تغییر پنجره‌های باز"
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> "تغییر محتوای صفحه"
            else -> "رویداد رابط کاربری"
        }
        observedEvents++
        // Capture is local-only. Nothing in this service sends screen text to the network.
        val root = rootInActiveWindow ?: return
        try {
            val out = StringBuilder()
            var visited = 0
            fun walk(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 14 || visited >= 180 || out.length >= 7000) return
                visited++
                if (node.isPassword) {
                    out.append("[فیلد رمز عبور پنهان شد]\n")
                } else {
                    val text = node.text?.toString()?.trim().orEmpty()
                    val desc = node.contentDescription?.toString()?.trim().orEmpty()
                    if (text.isNotEmpty()) out.append(text.take(240)).append('\n')
                    if (desc.isNotEmpty() && desc != text) out.append(desc.take(180)).append('\n')
                }
                for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
            }
            walk(root, 0)
            latestScreenText = out.toString().take(7000).ifBlank { "متن قابل‌خواندن در صفحه پیدا نشد." }
        } catch (_: Exception) {
            latestScreenText = "خواندن ساختار این صفحه ممکن نشد."
        } finally {
            root.recycle()
        }
    }


    fun performLocalAction(action: String, target: String = "", value: String = "", confirmed: Boolean = false): String {
        val root = rootInActiveWindow ?: return "صفحه فعال در دسترس نیست."
        try {
            when (action.lowercase()) {
                "scroll_forward" -> return if (root.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) "اسکرول رو به پایین انجام شد." else "ناحیه قابل‌اسکرول پیدا نشد."
                "scroll_backward" -> return if (root.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) "اسکرول رو به بالا انجام شد." else "ناحیه قابل‌اسکرول پیدا نشد."
                "click" -> {
                    if (target.isBlank()) return "هدف کلیک مشخص نیست."
                    val sensitiveTerms = listOf("پرداخت", "خرید", "حذف", "ارسال", "انتشار", "ثبت نهایی", "تأیید نهایی", "انتقال", "سفارش", "شارژ", "برداشت", "تراکنش", "delete", "pay", "purchase", "send", "publish", "transfer", "checkout", "confirm")
                    if (!confirmed && sensitiveTerms.any { target.contains(it, ignoreCase = true) }) return "REQUIRES_CONFIRMATION: هدف کلیک حساس تشخیص داده شد."
                    val matches = root.findAccessibilityNodeInfosByText(target)
                    for (node in matches) {
                        var candidate: AccessibilityNodeInfo? = node
                        var depth = 0
                        while (candidate != null && depth++ < 8) {
                            if (candidate.isClickable) {
                                val label = listOf(candidate.text?.toString(), candidate.contentDescription?.toString()).filterNotNull().joinToString(" ")
                                if (!confirmed && sensitiveTerms.any { label.contains(it, ignoreCase = true) }) return "REQUIRES_CONFIRMATION: عنصر کلیک حساس تشخیص داده شد."
                                if (candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return "روی هدف انتخاب‌شده کلیک شد."
                            }
                            candidate = candidate.parent
                        }
                    }
                    return "عنصر قابل‌کلیک پیدا نشد."
                }
                "type" -> {
                    if (value.isBlank()) return "متن برای تایپ خالی است."
                    val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return "فیلد ورودی فعال پیدا نشد."
                    if (!focused.isEditable || focused.isPassword) return "این فیلد قابل‌ویرایش نیست یا فیلد رمز است."
                    var ancestor: AccessibilityNodeInfo? = focused
                    var context = ""
                    var depth = 0
                    while (ancestor != null && depth++ < 5) {
                        context += " " + (ancestor.text?.toString() ?: "") + " " + (ancestor.contentDescription?.toString() ?: "") + " " + (ancestor.hintText?.toString() ?: "")
                        ancestor = ancestor.parent
                    }
                    val sensitiveFieldTerms = listOf("رمز", "گذرواژه", "کلمه عبور", "کد تایید", "کد تأیید", "یکبار مصرف", "یک‌بارمصرف", "cvv", "otp", "password", "verification code", "card number")
                    if (!confirmed && sensitiveFieldTerms.any { context.contains(it, ignoreCase = true) }) return "REQUIRES_CONFIRMATION: فیلد ورودی حساس تشخیص داده شد."
                    val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value.take(500)) }
                    return if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) "متن در فیلد فعال وارد شد." else "تایپ در این فیلد ممکن نشد."
                }
                else -> return "عملیات ناشناخته است."
            }
        } finally {
            root.recycle()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        isConnected = false
        instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: NimaAccessibilityService? = null
            private set
        @Volatile var isConnected = false
            private set
        @Volatile var lastObservedPackage = "هنوز رویدادی دریافت نشده"
            private set
        @Volatile var lastEventType = "—"
            private set
        @Volatile var observedEvents = 0
            private set
        @Volatile var latestScreenText = "هنوز محتوایی مشاهده نشده"
            private set
    }
}