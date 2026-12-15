package com.nima.agent

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class NimaAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val packageName = event.packageName?.toString() ?: return
        lastObservedPackage = packageName
        lastEventType = when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "تغییر پنجره"
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> "تغییر پنجره‌های باز"
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> "تغییر ساختار صفحه"
            else -> "رویداد رابط کاربری"
        }
        observedEvents += 1
    }

    override fun onInterrupt() {
        // Observer-only stage: there are no automated actions to interrupt.
    }

    override fun onDestroy() {
        isConnected = false
        super.onDestroy()
    }

    companion object {
        @Volatile var isConnected: Boolean = false
            private set
        @Volatile var lastObservedPackage: String = "هنوز رویدادی دریافت نشده"
            private set
        @Volatile var lastEventType: String = "—"
            private set
        @Volatile var observedEvents: Int = 0
            private set
    }
}