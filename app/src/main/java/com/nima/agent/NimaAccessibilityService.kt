package com.nima.agent

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class NimaAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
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

    override fun onInterrupt() {}

    override fun onDestroy() {
        isConnected = false
        super.onDestroy()
    }

    companion object {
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