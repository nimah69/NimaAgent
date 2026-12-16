package com.nima.agent

import org.json.JSONObject

data class AppInfo(val label: String, val pkg: String)
data class AgentCommand(val action: String, val id: Int, val arg: String)

object AgentCore {
    val ACTIONS = setOf("open_app", "click", "type", "scroll_forward", "scroll_backward", "adjust_brightness", "ask_user", "done")

    fun normalize(s: String): String = s.lowercase()
        .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
        .replace("\u200c", "").replace(Regex("\\s+"), "")

    /** Separate explicit phone-control requests from ordinary conversation. */
    fun requiresDeviceControl(message: String): Boolean {
        val n = normalize(message)
        // How-to questions describe an operation; they do not authorize the
        // agent to perform that operation on the device.
        val informationalPrefixes = listOf("چطور", "چگونه", "بهچهصورت", "روش", "راه")
        if (informationalPrefixes.any { n.startsWith(it) }) return false

        val actionPhrases = listOf(
            "بازکن", "بازکنید", "بازکردن", "اجراکن", "راهاندازی", "بروبه", "واردشو",
            "کلیککن", "لمسکن", "اسکرولکن", "بالاببر", "پایینببر",
            "زیادکن", "کمکن", "روشنکن", "خاموشکن", "فعالکن", "غیرفعالکن",
            "تغییربده", "عوضکن", "تنظیمکن", "بفرست", "ارسالکن", "پیامبده",
            "تماسبگیر", "حذفکن", "پاککن", "نصبکن", "دانلودکن", "تایپکن",
            "بنویس", "انتخابکن", "ثبتکن", "ذخیرهکن", "پخشکن", "متوقفکن",
            "قفلکن", "بازکرده", "ارسالکن", "واردکن"
        )
        return actionPhrases.any { n.contains(it) }
    }

    fun matchApps(query: String, apps: List<AppInfo>): List<AppInfo> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        apps.firstOrNull { it.pkg == query.trim() }?.let { return listOf(it) }
        val exact = apps.filter { normalize(it.label) == q }
        return exact.ifEmpty { apps.filter { normalize(it.label).contains(q) } }
    }

    fun parseCommand(raw: String): AgentCommand? = try {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        val json = JSONObject(raw.substring(start, end + 1))
        val action = json.getString("action")
        if (action in ACTIONS) AgentCommand(action, json.optInt("id", -1), json.optString("arg", "")) else null
    } catch (_: Exception) {
        null
    }

    private val sensitive = listOf(
        "پرداخت", "خرید", "حذف", "پاک", "ارسال", "بفرست", "انتشار", "ثبت", "تأیید", "تایید", "انتقال",
        "سفارش", "شارژ", "برداشت", "تراکنش", "نصب", "اجازه", "تماس", "خروج", "بازنشانی",
        "delete", "remove", "pay", "buy", "purchase", "send", "publish", "post", "share", "transfer",
        "checkout", "confirm", "install", "allow", "call", "reset", "erase", "submit", "order", "logout"
    )
    private val secretField = listOf(
        "رمز", "گذرواژه", "کلمه عبور", "کد تأیید", "کد تایید", "یکبار مصرف", "شماره کارت",
        "cvv", "otp", "password", "verification code", "card number", "pin code"
    )

    /** Confirm only when the visible label indicates a consequential action.
     * An empty label alone is not proof of risk; otherwise ordinary unlabeled
     * navigation controls would trigger repeated, unnecessary confirmations.
     */
    fun isSensitive(label: String): Boolean {
        val n = normalize(label)
        return n.isNotEmpty() && sensitive.any { n.contains(normalize(it)) }
    }

    fun isSecretField(label: String): Boolean {
        val n = normalize(label)
        return secretField.any { n.contains(normalize(it)) }
    }
}
