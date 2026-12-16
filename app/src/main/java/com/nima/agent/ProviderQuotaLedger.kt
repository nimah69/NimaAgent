package com.nima.agent

import android.content.Context
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Local request counter; provider headers override estimates when available. */
class ProviderQuotaLedger(context: Context) {
    private val prefs = context.getSharedPreferences("provider_quota_ledger", Context.MODE_PRIVATE)

    @Synchronized fun record(provider: String, model: String, headers: Map<String, String>) {
        val day = Instant.now().atZone(ZoneOffset.UTC).toLocalDate().toString()
        val key = "$provider|$model"
        val storedDay = prefs.getString("$key.day", "")
        val count = if (storedDay == day) prefs.getInt("$key.count", 0) + 1 else 1
        val edit = prefs.edit().putString("$key.day", day).putInt("$key.count", count)
            .putLong("$key.updated", System.currentTimeMillis())
        headers["x-ratelimit-remaining-requests"]?.toIntOrNull()?.let { edit.putInt("$key.remaining", it) }
        headers["x-ratelimit-limit-requests"]?.toIntOrNull()?.let { edit.putInt("$key.limit", it) }
        headers["x-ratelimit-reset-requests"]?.let { parseDurationMillis(it) }?.let {
            edit.putLong("$key.reset", System.currentTimeMillis() + it)
        }
        edit.apply()
    }

    @Synchronized fun summary(provider: String, models: List<String>, providerLabel: String): String {
        if (models.isEmpty()) return "برای نمایش سهمیه، شناسه مدل را وارد کن."
        val now = System.currentTimeMillis()
        val lines = models.map { model ->
            val key = "$provider|$model"
            val day = Instant.now().atZone(ZoneOffset.UTC).toLocalDate().toString()
            val count = if (prefs.getString("$key.day", "") == day) prefs.getInt("$key.count", 0) else 0
            val remaining = prefs.getInt("$key.remaining", -1)
            val limit = prefs.getInt("$key.limit", -1)
            val reset = prefs.getLong("$key.reset", 0L)
            val resetText = if (reset > now) " | ریست محدودیت درخواست: " +
                DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneOffset.systemDefault())
                    .format(Instant.ofEpochMilli(reset)) else ""
            val official = if (remaining >= 0 && limit > 0) " | باقی‌مانده طبق هدر سرویس: $remaining از $limit" else ""
            "• $model\n  مصرف موفق ثبت‌شده در برنامه (امروز UTC): $count$official$resetText"
        }
        val resetHint = when (providerLabel) {
            "OpenRouter" -> "ریست سهمیه روزانه رایگان OpenRouter: نیمه‌شب UTC (حدود ۰۳:۳۰ تهران در زمستان)."
            "Cloudflare Workers AI" -> "سهمیه روزانه Cloudflare طبق مستندات در ۰۰:۰۰ UTC ریست می‌شود."
            "Groq" -> "زمان ریست روزانه ثابت از مستندات عمومی مشخص نیست؛ هدرهای rate-limit فقط پنجره‌های اعلام‌شده را نشان می‌دهند."
            else -> "زمان ریست سهمیه این سرویس از این برنامه قابل تأیید نیست؛ به پنل رسمی سرویس مراجعه کن."
        }
        return lines.joinToString("\n") + "\n\n$resetHint\nشمارنده محلی فقط درخواست‌های موفق ارسال‌شده از همین نصب را می‌شمارد؛ مصرف خارج از برنامه را نمی‌بیند."
    }

    private fun parseDurationMillis(value: String): Long? {
        val regex = Regex("(?:(\\d+(?:\\.\\d+)?)h)?(?:(\\d+(?:\\.\\d+)?)m)?(?:(\\d+(?:\\.\\d+)?)s)?")
        val match = regex.matchEntire(value.trim()) ?: return null
        val h = match.groupValues[1].toDoubleOrNull() ?: 0.0
        val m = match.groupValues[2].toDoubleOrNull() ?: 0.0
        val s = match.groupValues[3].toDoubleOrNull() ?: 0.0
        val total = ((h * 3600 + m * 60 + s) * 1000).toLong()
        return total.takeIf { it > 0 }
    }
}
