package com.nima.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class ScreenObservation(
    val text: String,
    val signature: Int,
    val packageName: String,
    val eventCount: Long
)

class NimaAccessibilityService : AccessibilityService() {
    private val mainHandler = Handler(Looper.getMainLooper())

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
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> "تغییر متن"
            else -> "رویداد رابط کاربری"
        }
        observedEvents++
        latestScreenText = observeScreen().text
    }

    fun observeScreen(): ScreenObservation {
        val root = rootInActiveWindow
        if (root == null) return ScreenObservation(
            "صفحه فعال در دسترس نیست.", "صفحه فعال در دسترس نیست.".hashCode(),
            lastObservedPackage, observedEvents
        )
        val nodes = collectNodes(root)
        val out = StringBuilder()
        try {
            nodes.forEachIndexed { index, node ->
                if (out.length < 7000) {
                    val id = "e${index + 1}"
                    val bounds = Rect().also { node.getBoundsInScreen(it) }
                    val text = if (node.isPassword) "[فیلد رمز پنهان شد]" else node.text?.toString()?.trim().orEmpty()
                    val desc = if (node.isPassword) "" else node.contentDescription?.toString()?.trim().orEmpty()
                    val viewId = node.viewIdResourceName.orEmpty()
                    val labels = listOf(text, desc, viewId).filter { it.isNotBlank() }.distinct()
                    if (labels.isNotEmpty() || node.isClickable || node.isScrollable || node.isEditable) {
                        out.append("[").append(id).append("] ")
                        if (labels.isNotEmpty()) out.append(labels.joinToString(" | ").take(280))
                        out.append(" {")
                        if (node.isClickable) out.append("click ")
                        if (node.isScrollable) out.append("scroll ")
                        if (node.isEditable && !node.isPassword) out.append("editable ")
                        out.append("bounds=${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}")
                        out.append("}\n")
                    }
                }
            }
        } catch (_: Exception) {
            out.append("خواندن ساختار صفحه کامل نشد.")
        } finally {
            nodes.asReversed().forEach { try { it.recycle() } catch (_: Exception) { } }
        }
        val text = out.toString().take(7000).ifBlank { "متن قابل‌خواندن در صفحه پیدا نشد." }
        latestScreenText = text
        return ScreenObservation(text, text.hashCode(), lastObservedPackage, observedEvents)
    }

    private fun collectNodes(root: AccessibilityNodeInfo): MutableList<AccessibilityNodeInfo> {
        val result = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 18 || result.size >= 260) return
            result.add(node)
            if (depth >= 18) return
            for (i in 0 until node.childCount) {
                if (result.size >= 260) break
                val child = node.getChild(i) ?: continue
                walk(child, depth + 1)
            }
        }
        walk(root, 0)
        return result
    }

    fun performLocalAction(
        action: String,
        target: String = "",
        value: String = "",
        confirmed: Boolean = false
    ): String {
        val root = rootInActiveWindow ?: return "صفحه فعال در دسترس نیست."
        val nodes = collectNodes(root)
        try {
            when (action.lowercase()) {
                "click" -> {
                    if (target.isBlank()) return "هدف کلیک مشخص نیست."
                    val matches = matchingNodes(nodes, target)
                    if (matches.isEmpty()) return "عنصر هدف پیدا نشد."
                    if (matches.size > 1) return "ASK_USER:چند عنصر با این عنوان وجود دارد؛ شناسه دقیق عنصر را از پیش‌نمایش مشخص کن."
                    val matched = matches.single()
                    val label = nodeLabel(matched)
                    val semanticLabel = listOf(
                        matched.text?.toString(), matched.contentDescription?.toString()
                    ).filterNotNull().joinToString(" ").trim()
                    if (!confirmed && (semanticLabel.isBlank() || AgentSafety.isSensitiveTarget("$target $label"))) {
                        return "REQUIRES_CONFIRMATION: عنصر بدون برچسب روشن یا احتمالاً حساس است."
                    }
                    var candidate: AccessibilityNodeInfo? = matched
                    var candidateOwned = false
                    var depth = 0
                    while (candidate != null && depth++ < 8) {
                        if (candidate.isClickable && candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            if (candidateOwned) candidate.recycle()
                            return "SUCCESS: فرمان کلیک روی عنصر اجرا شد."
                        }
                        val parent = candidate.parent
                        if (!candidateOwned) candidate.recycle()
                        candidate = parent
                        candidateOwned = parent != null && nodes.none { it === parent }
                    }
                    val bounds = Rect().also { matched.getBoundsInScreen(it) }
                    return if (bounds.width() > 0 && bounds.height() > 0 &&
                        dispatchTap(bounds.centerX().toFloat(), bounds.centerY().toFloat())
                    ) "SUCCESS: ضربه مختصاتی ارسال شد." else "کلیک و ضربه جایگزین موفق نشد."
                }
                "type" -> {
                    if (value.isBlank()) return "متن برای تایپ خالی است."
                    val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                        ?: return "فیلد ورودی فعال پیدا نشد."
                    try {
                        if (!focused.isEditable || focused.isPassword) {
                            return "این فیلد قابل‌ویرایش نیست یا فیلد رمز است."
                        }
                        val context = buildString {
                            append(nodeLabel(focused))
                            var parent = focused.parent
                            var depth = 0
                            while (parent != null && depth++ < 5) {
                                append(" ").append(nodeLabel(parent))
                                val next = parent.parent
                                parent.recycle()
                                parent = next
                            }
                        }
                        val protectedField = listOf(
                            "رمز", "گذرواژه", "کلمه عبور", "کد تایید", "کد تأیید",
                            "یکبار مصرف", "یک‌بارمصرف", "cvv", "otp", "password",
                            "verification code", "card number"
                        ).any { context.contains(it, ignoreCase = true) }
                        if (protectedField) return "تایپ در فیلد حساس ممنوع است."
                        val args = Bundle().apply {
                            putCharSequence(
                                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                                value.take(500)
                            )
                        }
                        return if (focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                            "SUCCESS: متن در فیلد قابل‌ویرایش وارد شد."
                        } else "ورود متن در این فیلد ممکن نشد."
                    } finally {
                        focused.recycle()
                    }
                }
                "scroll_forward", "scroll_backward" -> {
                    var scrollNode: AccessibilityNodeInfo? = null
                    var scrollNodeOwned = false
                    if (target.isNotBlank()) {
                        val matches = matchingNodes(nodes, target)
                        if (matches.size > 1) return "ASK_USER:چند ناحیه مشابه وجود دارد؛ ناحیه موردنظر را مشخص کن."
                        if (matches.size == 1) {
                            var current: AccessibilityNodeInfo? = matches.single()
                            var currentOwned = false
                            var depth = 0
                            while (current != null && depth++ < 8) {
                                if (current.isScrollable) {
                                    scrollNode = current
                                    scrollNodeOwned = currentOwned
                                    break
                                }
                                val parent = current.parent
                                if (currentOwned && nodes.none { it === current }) current.recycle()
                                current = parent
                                currentOwned = parent != null && nodes.none { it === parent }
                            }
                        }
                    } else {
                        val scrollables = nodes.filter { it.isScrollable }
                        scrollNode = scrollables.filter { it !== root }.maxByOrNull {
                            val rect = Rect().also { bounds -> it.getBoundsInScreen(bounds) }
                            rect.width().toLong() * rect.height().toLong()
                        } ?: scrollables.firstOrNull()
                    }
                    val selected = scrollNode ?: return "ناحیه قابل‌اسکرول مرتبط پیدا نشد."
                    try {
                        val forward = action == "scroll_forward"
                        val direction = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                            else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                        if (selected.performAction(direction)) {
                            return "SUCCESS: فرمان اسکرول به ناحیه مرتبط ارسال شد."
                        }
                        val bounds = Rect().also { selected.getBoundsInScreen(it) }
                        val fromY = if (forward) bounds.bottom - bounds.height() * 0.18f
                            else bounds.top + bounds.height() * 0.18f
                        val toY = if (forward) bounds.top + bounds.height() * 0.18f
                            else bounds.bottom - bounds.height() * 0.18f
                        return if (bounds.width() > 0 && bounds.height() > 100 &&
                            dispatchSwipe(bounds.centerX().toFloat(), fromY, bounds.centerX().toFloat(), toY)
                        ) "SUCCESS: حرکت لمسی اسکرول ارسال شد." else "اسکرول و حرکت جایگزین موفق نشد."
                    } finally {
                        if (scrollNodeOwned) selected.recycle()
                    }
                }
                else -> return "عملیات ناشناخته است."
            }
        } finally {
            nodes.asReversed().forEach { try { it.recycle() } catch (_: Exception) { } }
        }
    }

    private fun matchingNodes(nodes: List<AccessibilityNodeInfo>, target: String): List<AccessibilityNodeInfo> {
        val idMatch = Regex("^e([1-9][0-9]*)$").matchEntire(target.trim())
        if (idMatch != null) {
            val index = idMatch.groupValues[1].toIntOrNull()?.minus(1) ?: return emptyList()
            return nodes.getOrNull(index)?.let(::listOf) ?: emptyList()
        }
        val normalized = AppNameMatcher.normalize(target)
        return nodes.filter { node ->
            val values = listOf(node.text?.toString(), node.contentDescription?.toString(), node.viewIdResourceName)
                .filterNotNull().map(AppNameMatcher::normalize)
            values.any { it == normalized || it.contains(normalized) }
        }
    }

    private fun nodeLabel(node: AccessibilityNodeInfo): String =
        listOf(node.text?.toString(), node.contentDescription?.toString(), node.viewIdResourceName, node.hintText?.toString())
            .filterNotNull().joinToString(" ")

    private fun dispatchTap(x: Float, y: Float): Boolean = dispatchPath {
        moveTo(x, y)
    }

    private fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean = dispatchPath {
        moveTo(x1, y1)
        lineTo(x2, y2)
    }

    private fun dispatchPath(build: Path.() -> Unit): Boolean {
        val info = try { serviceInfo } catch (_: Exception) { null } ?: return false
        if (info.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES == 0) return false
        val path = Path().apply(build)
        val latch = CountDownLatch(1)
        var completed = false
        val task = Runnable {
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
                .build()
            val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    completed = true
                    latch.countDown()
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    latch.countDown()
                }
            }, mainHandler)
            if (!accepted) latch.countDown()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) task.run() else mainHandler.post(task)
        return try {
            latch.await(2, TimeUnit.SECONDS) && completed
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    fun openAppByPackage(packageName: String): String {
        val apps = AppCatalog.list(this)
        val allowed = apps.map { it.packageName }.toSet()
        if (packageName !in allowed) return "بسته برنامه در فهرست مجاز Launcher نیست."
        if (lastObservedPackage == packageName) return "SUCCESS: برنامه از قبل در پیش‌زمینه است."
        if (!AppCatalog.launch(this, packageName, allowed)) return "بازکردن برنامه از طریق Launcher ممکن نشد."
        val deadline = System.currentTimeMillis() + 5000
        while (System.currentTimeMillis() < deadline) {
            if (Thread.currentThread().isInterrupted) return "بازکردن برنامه لغو شد."
            if (lastObservedPackage == packageName) return "SUCCESS: برنامه در پیش‌زمینه مشاهده شد."
            try { Thread.sleep(150) } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return "بازکردن برنامه لغو شد."
            }
        }
        return "برنامه اجرا شد، اما حضور آن در پیش‌زمینه تأیید نشد."
    }

    override fun onInterrupt() { }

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
        @Volatile var observedEvents = 0L
            private set
        @Volatile var latestScreenText = "هنوز محتوایی مشاهده نشده"
            private set
    }
}
