package com.forcesleep.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.forcesleep.core.Policy
import com.forcesleep.core.Verdict
import com.forcesleep.core.Window
import com.forcesleep.data.Store

class GuardService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private lateinit var overlay: BlockOverlay

    private val evaluate = Runnable { evaluateNow() }
    private val tick = object : Runnable {
        override fun run() {
            evaluateNow()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onServiceConnected() {
        store = Store(this)
        overlay = BlockOverlay(this, store)
        instance = this
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!::store.isInitialized) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            val cls = event.className?.toString()
            // Only real screens (activities/dialogs), not view classes like FrameLayout.
            if (pkg != null && cls != null && !cls.startsWith("android.widget.") && !cls.startsWith("android.view.")) {
                lastScreen = pkg to cls
            }
        }
        // Let window changes settle, then judge the top app window.
        handler.removeCallbacks(evaluate)
        handler.postDelayed(evaluate, 120)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.hide()
        instance = null
        super.onDestroy()
    }

    /** Re-check right now (e.g. after an unlock or a setting change). */
    fun refresh() = handler.post(evaluate)

    private fun evaluateNow() {
        val w = topAppWindow() ?: return
        val verdict = Policy.decide(w, Device.policyContext(this, store))
        Log.d(TAG, "${w.pkg} ${w.className} -> $verdict")
        if (verdict == Verdict.ALLOW) overlay.hide() else overlay.show(verdict)
    }

    /** The front-most application window (ignores system UI, keyboard and our overlay). */
    private fun topAppWindow(): Window? {
        val app = try {
            windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.maxByOrNull { it.layer }
        } catch (_: Exception) { null }
        val root = app?.root ?: rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString() ?: return null
        val texts = mutableListOf<String>()
        app?.title?.let { texts += it.toString() }
        collectTexts(root, texts)
        val cls = lastScreen?.takeIf { it.first == pkg }?.second
        return Window(pkg, cls, texts)
    }

    /** Last (package, screen class) reported by a window-state event. */
    private var lastScreen: Pair<String, String>? = null

    private fun collectTexts(root: AccessibilityNodeInfo, out: MutableList<String>) {
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var seen = 0
        while (queue.isNotEmpty() && seen < MAX_NODES) {
            val n = queue.removeFirst()
            seen++
            n.text?.let { out += it.toString() }
            n.contentDescription?.let { out += it.toString() }
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
    }

    companion object {
        const val TAG = "ForceSleep"
        private const val TICK_MS = 15_000L
        private const val MAX_NODES = 150

        @Volatile var instance: GuardService? = null
            private set

        fun isEnabled(ctx: Context): Boolean {
            val me = ComponentName(ctx, GuardService::class.java).flattenToString()
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
