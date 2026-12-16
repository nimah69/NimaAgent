package com.nima.agent

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

data class LaunchableApp(val label: String, val packageName: String)

object AppCatalog {
    fun list(context: Context): List<LaunchableApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return context.packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(context.packageManager)?.toString()?.trim().orEmpty()
                if (packageName.isBlank() || label.isBlank()) null else LaunchableApp(label, packageName)
            }
            .distinctBy { it.packageName }
            .sortedBy { AppNameMatcher.normalize(it.label) }
    }

    fun launch(context: Context, packageName: String, allowedPackages: Set<String>): Boolean {
        if (packageName !in allowedPackages) return false
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

object AppNameMatcher {
    private val messengerPackages = setOf(
        "com.whatsapp", "org.telegram.messenger", "org.thoughtcrime.securesms",
        "com.google.android.apps.messaging", "com.facebook.orca", "ir.eitaa.messenger",
        "ir.nasim", "ir.resaneh1.iptv", "mobi.mmdt.ottplus", "com.imo.android.imoim"
    )

    fun normalize(value: String): String = value.lowercase()
        .replace('ي', 'ی')
        .replace('ك', 'ک')
        .replace("ـ", "")
        .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
        .replace(Regex("[\\u200c\\u200d\\u200e\\u200f]"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

    fun findMatches(query: String, apps: List<LaunchableApp>): List<LaunchableApp> {
        val q = normalize(query)
        if (q.isBlank()) return emptyList()
        val messengerQuery = q in setOf("پیام رسان", "پیامرسان", "messaging app", "messenger app", "chat app")
        if (messengerQuery) return apps.filter { it.packageName in messengerPackages }

        val settingsQuery = q in setOf("تنظیمات", "settings", "phone settings", "system settings")
        if (settingsQuery) {
            val settings = apps.filter {
                it.packageName == "com.android.settings" ||
                    normalize(it.label) in setOf("تنظیمات", "settings")
            }
            if (settings.isNotEmpty()) return settings
        }

        val exact = apps.filter {
            normalize(it.label) == q || normalize(it.packageName) == q
        }
        if (exact.isNotEmpty()) return exact
        return apps.filter {
            normalize(it.label).contains(q) || q.contains(normalize(it.label)) ||
                normalize(it.packageName).contains(q)
        }
    }
}
