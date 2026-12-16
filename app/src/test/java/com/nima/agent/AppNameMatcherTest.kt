package com.nima.agent

import org.junit.Assert.*
import org.junit.Test

class AppNameMatcherTest {
    private val apps = listOf(
        LaunchableApp("تنظیمات", "com.android.settings"),
        LaunchableApp("Telegram", "org.telegram.messenger"),
        LaunchableApp("WhatsApp", "com.whatsapp"),
        LaunchableApp("Messages", "com.google.android.apps.messaging")
    )

    @Test fun normalizesPersianVariantsAndHalfSpace() {
        assertEquals(AppNameMatcher.normalize("پیام‌رسان"), AppNameMatcher.normalize("پيام رسان"))
        assertEquals(AppNameMatcher.normalize("کیف"), AppNameMatcher.normalize("كيف"))
    }

    @Test fun matchesSettingsInPersianAndEnglish() {
        assertEquals("com.android.settings", AppNameMatcher.findMatches("تنظیمات", apps).single().packageName)
        assertEquals("com.android.settings", AppNameMatcher.findMatches("Settings", apps).single().packageName)
    }

    @Test fun genericMessengerQueryRemainsAmbiguous() {
        assertEquals(3, AppNameMatcher.findMatches("پیام‌رسان", apps).size)
    }
}
