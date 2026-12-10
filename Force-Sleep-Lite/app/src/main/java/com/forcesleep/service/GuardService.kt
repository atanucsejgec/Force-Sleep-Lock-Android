package com.forcesleep.service

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.TelephonyManager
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
        if (instance !== this) return // an old copy left alive after a rebind; the newest connected copy rules
        if (event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            val n = event.parcelableData as? Notification
            val pkg = event.packageName?.toString()
            if (n?.category == Notification.CATEGORY_CALL && pkg != null && pkg in Policy.ALWAYS_ALLOWED) {
                callAlertUntil = System.currentTimeMillis() + CALL_GRACE_MS
                handler.post(evaluate)
                handler.postDelayed(evaluate, CALL_GRACE_MS + 500)
            }
            return
        }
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
        handler.postDelayed(evaluate, 150)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.hide()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Re-check right now (e.g. after an unlock or a setting change). */
    fun refresh() = handler.post(evaluate)

    private fun evaluateNow() {
        if (instance !== this) { handler.removeCallbacksAndMessages(null); if (::overlay.isInitialized) overlay.hide(); return }
        val ws = visibleWindows()
        if (ws.isEmpty()) return
        val verdict = Policy.decideAll(ws, Device.policyContext(this, store, callAlert = isCallAlert()))
        Log.d(TAG, ws.joinToString(" + ") { "${it.pkg} ${it.className}" } + " -> $verdict")
        if (verdict == Verdict.ALLOW) overlay.hide() else overlay.show(verdict)
    }

    private var callAlertUntil = 0L

    /** A call is ringing (phone line, or a call notification from Phone/WhatsApp in the last 30 s). */
    private fun isCallAlert(): Boolean {
        if (System.currentTimeMillis() < callAlertUntil) return true
        return try {
            @Suppress("DEPRECATION")
            getSystemService(TelephonyManager::class.java).callState == TelephonyManager.CALL_STATE_RINGING
        } catch (_: SecurityException) { false }
    }

    /**
     * Every app window on screen: all application windows (split screen, pop-up view, PiP) plus
     * floating windows drawn by user-installed apps. System UI, keyboard and our overlay are skipped.
     */
    private fun visibleWindows(): List<Window> {
        val infos = try { windows } catch (_: Exception) { emptyList() }
        val out = mutableListOf<Window>()
        for (info in infos) {
            val root = info.root ?: continue
            val pkg = root.packageName?.toString() ?: continue
            val keep = when (info.type) {
                AccessibilityWindowInfo.TYPE_APPLICATION -> true
                AccessibilityWindowInfo.TYPE_SYSTEM -> pkg != packageName && !isSystemApp(pkg)
                else -> false
            }
            if (!keep) continue
            val texts = mutableListOf<String>()
            info.title?.let { texts += it.toString() }
            collectTexts(root, texts)
            if (root.findAccessibilityNodeInfosByText(Policy.APP_NAME).isNotEmpty()) texts += Policy.APP_NAME
            out += Window(pkg, lastScreen?.takeIf { it.first == pkg }?.second, texts, isSystemApp(pkg))
        }
        if (out.isEmpty()) {
            val root = rootInActiveWindow ?: return out
            val pkg = root.packageName?.toString() ?: return out
            val texts = mutableListOf<String>().also { collectTexts(root, it) }
            out += Window(pkg, lastScreen?.takeIf { it.first == pkg }?.second, texts, isSystemApp(pkg))
        }
        return out
    }

    private val systemAppCache = HashMap<String, Boolean>()
    private fun isSystemApp(pkg: String): Boolean = systemAppCache.getOrPut(pkg) {
        try {
            packageManager.getApplicationInfo(pkg, 0).flags and
                (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (_: PackageManager.NameNotFoundException) { true } // invisible → treat as system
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
        const val TAG = "ForceSleepLite"
        private const val TICK_MS = 15_000L
        private const val MAX_NODES = 200 // lighter on low-end phones
        private const val CALL_GRACE_MS = 30_000L

        @Volatile var instance: GuardService? = null
            private set

        fun isEnabled(ctx: Context): Boolean {
            val me = ComponentName(ctx, GuardService::class.java).flattenToString()
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
