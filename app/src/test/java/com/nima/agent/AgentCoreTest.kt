package com.nima.agent

import org.junit.Assert.*
import org.junit.Test

class AgentCoreTest {
    private val apps = listOf(AppInfo("پیام‌رسان بله", "a"), AppInfo("پیام‌رسان ایتا", "b"), AppInfo("تنظیمات", "c"))

    @Test fun separatesConversationFromPhoneControl() {
        assertFalse(AgentCore.requiresDeviceControl("سلام"))
        assertFalse(AgentCore.requiresDeviceControl("حالت چطوره؟"))
        assertFalse(AgentCore.requiresDeviceControl("چطور فونت گوشی را تغییر بدهم؟"))
        assertTrue(AgentCore.requiresDeviceControl("واتساپ رو باز کن"))
        assertTrue(AgentCore.requiresDeviceControl("نور صفحه رو زیاد کن"))
        assertTrue(AgentCore.requiresDeviceControl("به مریم پیام بده"))
    }

    @Test fun brightnessActionIsRecognized() {
        assertTrue("adjust_brightness" in AgentCore.ACTIONS)
        assertTrue(AgentCore.requiresDeviceControl("نور صفحه رو زیاد کن"))
        assertTrue(AgentCore.requiresDeviceControl("نور صفحه رو کم کن"))
    }

    @Test fun matching() {
        assertEquals(2, AgentCore.matchApps("پيام رسان", apps).size)
        assertEquals("c", AgentCore.matchApps("تنظیمات", apps).single().pkg)
    }

    @Test fun parsing() {
        assertEquals("click", AgentCore.parseCommand("```json\n{\"action\":\"click\",\"id\":3}\n```")?.action)
        assertNull(AgentCore.parseCommand("{\"action\":\"format\"}"))
    }

    @Test fun safety() {
        assertTrue(AgentCore.isSensitive("ارسال"))
        assertFalse(AgentCore.isSensitive(""))
        assertFalse(AgentCore.isSensitive("جستجو"))
        assertTrue(AgentCore.isSensitive("ارسال پیام"))
        assertFalse(AgentCore.isSensitive("جستجو"))
    }
}
