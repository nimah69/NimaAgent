package com.nima.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

data class Element(val id: Int, val label: String, val kind: String, val node: AccessibilityNodeInfo)
data class Screen(val pkg: String, val elements: List<Element>) {
    fun describe(): String = elements.joinToString("\n") { "[${it.id}] ${it.kind} ${it.label}" }.take(6000)
}

class NimaAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var overlay: Button? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        isConnected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    fun snapshot(): Screen {
        val root = rootInActiveWindow ?: return Screen("", emptyList())
        val out = mutableListOf<Element>()
        var visited = 0
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 30 || visited++ > 600 || out.size >= 150) return
            if (node.isVisibleToUser) {
                val label = labelOf(node)
                val kind = when {
                    node.isPassword -> "password"
                    node.isEditable -> "input"
                    node.isScrollable -> "scrollable"
                    node.isClickable -> "button"
                    else -> "text"
                }
                if (label.isNotEmpty() || kind != "text") out.add(Element(out.size, label, kind, node))
            }
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        walk(root, 0)
        return Screen(root.packageName?.toString().orEmpty(), out)
    }

    private fun labelOf(node: AccessibilityNodeInfo): String {
        if (node.isPassword) return "[فیلد رمز پنهان]"
        val own = listOfNotNull(node.text, node.contentDescription, node.hintText)
            .map { it.toString().trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")
        val id = node.viewIdResourceName?.substringAfterLast('/').orEmpty()
        return own.ifEmpty { if (node.isClickable || node.isEditable) id else "" }.take(160)
    }

    /** Own label plus the clickable parent's and its children's text, for safety checks. */
    fun safetyLabel(node: AccessibilityNodeInfo): String {
        val target = clickableAncestor(node) ?: node
        val out = StringBuilder(labelOf(node))
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 4 || out.length > 600) return
            out.append(' ').append(labelOf(n))
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(target, 0)
        return out.toString().trim()
    }

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth++ < 8) {
            if (current.isClickable) return current
            current = current.parent
        }
        return null
    }

    fun click(node: AccessibilityNodeInfo): Boolean {
        if (!node.refresh()) return false
        if (clickableAncestor(node)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
        val r = Rect()
        node.getBoundsInScreen(r)
        if (r.isEmpty || r.centerX() < 0 || r.centerY() < 0) return false
        val path = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build()
        val latch = CountDownLatch(1)
        var ok = false
        val started = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription?) { ok = true; latch.countDown() }
            override fun onCancelled(d: GestureDescription?) { latch.countDown() }
        }, null)
        if (started) latch.await(2, TimeUnit.SECONDS)
        return ok
    }

    fun type(node: AccessibilityNodeInfo, value: String): Boolean {
        if (!node.refresh() || !node.isEditable || node.isPassword) return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value.take(500))
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scroll(screen: Screen, id: Int, forward: Boolean): Boolean {
        val chosen = screen.elements.getOrNull(id)?.node?.takeIf { it.isScrollable }
            ?: screen.elements.map { it.node }.filter { it.isScrollable }.maxByOrNull {
                val r = Rect()
                it.getBoundsInScreen(r)
                r.width().toLong() * r.height()
            } ?: return false
        return chosen.performAction(
            if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        )
    }

    fun launch(intent: Intent) {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }

    fun showStop(onStop: () -> Unit) {
        main.post {
            if (overlay != null) return@post
            val button = Button(this).apply {
                text = "توقف"
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.rgb(185, 28, 28))
                setOnClickListener { onStop() }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.END; y = 80 }
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(button, params)
            overlay = button
        }
    }

    fun hideStop() {
        main.post {
            overlay?.let { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) }
            overlay = null
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        hideStop()
        isConnected = false
        instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: NimaAccessibilityService? = null
            private set
        @Volatile var isConnected = false
            private set
    }
}
