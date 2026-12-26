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
import android.app.Notification
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import android.content.Intent
import android.os.Build
import com.forcesleep.core.Lend
import com.forcesleep.core.LendTarget
import com.forcesleep.core.PaymentApps
import com.forcesleep.core.PaymentMode
import com.forcesleep.core.PaymentWatch
import com.forcesleep.core.Policy
import com.forcesleep.core.PolicyContext
import com.forcesleep.core.Verdict
import com.forcesleep.core.Window
import com.forcesleep.core.isActive
import com.forcesleep.data.Store
import com.forcesleep.ui.WakeActivity
import java.time.LocalDateTime
import java.time.ZoneId

class GuardService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private lateinit var overlay: BlockOverlay
    private lateinit var calls: CallWatcher

    private val evaluate = Runnable { evaluateNow() }
    private val tick = object : Runnable {
        override fun run() {
            evaluateNow()
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onServiceConnected() {
        store = Store(this)
        calls = CallWatcher(this, store) { refresh() }
        overlay = BlockOverlay(this, store, calls)
        calls.start()
        instance = this
        A11ySwitch.clearPayment(this) // we are back on, so a pause is over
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
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            if (event.packageName?.toString() == Policy.LAUNCHER) onIconTapped(event)
            return
        }
        var settleMs = 120L
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (pkg == "com.android.systemui") closeShadeIfLent()
            val cls = event.className?.toString()
            // Only real screens (activities/dialogs), not view classes like FrameLayout.
            if (pkg != null && cls != null && !cls.startsWith("android.widget.") && !cls.startsWith("android.view.")) {
                lastScreen = pkg to cls
            }
            if (pkg in PaymentApps.APPS) settleMs = 0L // pause before the app looks for us
        }
        // Let window changes settle, then judge the top app window.
        retries = 0
        handler.removeCallbacks(evaluate)
        handler.postDelayed(evaluate, settleMs)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::calls.isInitialized) calls.stop()
        if (::overlay.isInitialized) overlay.hide()
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** Re-check right now (e.g. after an unlock or a setting change). */
    fun refresh() = handler.post(evaluate)

    private fun evaluateNow() {
        if (instance !== this) { handler.removeCallbacksAndMessages(null); if (::overlay.isInitialized) overlay.hide(); return }
        val seen = visibleWindows()
        val ws = if (seen.isEmpty()) PaymentWatch.onScreen(seen, lastOpened()) else seen
        if (ws.isEmpty()) {
            Log.d(TAG, "no readable windows; keeping state")
            // An app that is still opening shows up in usage stats a moment later.
            if (retries < MAX_RETRIES) { retries++; handler.postDelayed(evaluate, RETRY_MS) }
            return
        }
        ws.firstOrNull { it.pkg !in NOT_LENDABLE }?.let { lastApp = it }
        val context = Device.policyContext(this, store, callAlert = isCallAlert())
        store.pausedFor?.let { old -> if (PaymentWatch.stillOpen(ws, old) == null) store.pausedFor = null }
        PaymentWatch.autoPauseFor(ws, store.pausedFor)?.let { if (autoPause(it, context)) { overlay.hide(); return } }
        val verdict = Policy.decideAll(ws, context)
        Log.d(TAG, ws.joinToString(" + ") { "${it.pkg} ${it.className}" } + " -> $verdict")
        if (verdict == Verdict.ALLOW) overlay.hide() else overlay.show(verdict)
    }

    // ---------- automatic payment pause ----------

    /** Counts looks at a hidden screen since the last event, so a dark screen isn't polled all night. */
    private var retries = 0

    /** The screen opened last. Usage stats know it even if the app hides from accessibility services. */
    private fun lastOpened(): PaymentWatch.Screen? =
        OpenedScreens.since(this, System.currentTimeMillis() - TICK_MS).lastOrNull()
            ?: lastScreen?.let { (pkg, cls) -> PaymentWatch.Screen(pkg, cls) }

    /** Payment apps look for accessibility services while they start, so pause on the tap, before the app is there. */
    private fun onIconTapped(event: AccessibilityEvent) {
        val texts = event.text.map { it.toString() } + listOfNotNull(event.contentDescription?.toString())
        val pkg = PaymentApps.tapped(paymentLabels(), texts) ?: return
        if (!PaymentWatch.mayPause(visibleWindows())) return // empty while the app is opening
        autoPause(pkg, Device.policyContext(this, store))
    }

    private fun autoPause(pkg: String, c: PolicyContext): Boolean {
        if (!c.protection.isActive(c.nowInstant) || !c.autoTime || !c.autoTimeZone) return false
        val end = PaymentMode.endsAt(LocalDateTime.now(), ZoneId.systemDefault(), store.unlockUntil, PaymentMode.AUTO_LENGTH)
            ?: return false
        val old = store.pausedFor
        store.pausedFor = pkg
        if (!A11ySwitch.startPayment(this, end)) {
            Log.d(TAG, "no pause for $pkg, ready=${A11ySwitch.paymentReady(this)}")
            store.pausedFor = old
            return false
        }
        Log.d(TAG, "paused for $pkg until $end")
        return true
    }

    /** Names under the home screen icons of the installed payment apps. */
    private fun paymentLabels(): Map<String, String> = PaymentApps.APPS.keys.mapNotNull { pkg ->
        runCatching { pkg to packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
    }.toMap()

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
            val cls = screenOf(pkg)
            out += window(pkg, cls, texts, root)
        }
        if (out.isEmpty()) {
            val root = rootInActiveWindow ?: return out
            val pkg = root.packageName?.toString() ?: return out
            val texts = mutableListOf<String>().also { collectTexts(root, it) }
            out += window(pkg, screenOf(pkg), texts, root)
        }
        return out
    }

    private fun window(pkg: String, cls: String?, texts: List<String>, root: AccessibilityNodeInfo): Window {
        if (pkg !in Lend.WHATSAPP) return Window(pkg, cls, texts, isSystemApp(pkg))
        val chat = root.findAccessibilityNodeInfosByViewId("$pkg:id/conversation_contact_name")
            .firstNotNullOfOrNull { it.text?.toString() }
        val list = root.findAccessibilityNodeInfosByViewId("$pkg:id/conversations_row_contact_name").isNotEmpty()
        return Window(pkg, cls, texts, isSystemApp(pkg), chatTitle = chat, showsChatList = list)
    }

    // ---------- lend mode ----------

    private var lastShadeClose = 0L

    /** Called from the "Lock here" notification action. Returns a message for the owner. */
    fun lockHere(): String {
        if (!store.lendArmed && store.lend == null) return "Start lend mode in Force Sleep first."
        val w = lastApp ?: return "Open the app you want to lend first."
        Log.d(TAG, "lend target ${w.pkg} ${w.className} chat=${w.chatTitle != null}")
        val target = LendTarget(w.pkg, if (w.pkg in Lend.WHATSAPP) w.chatTitle else null)
        store.lend = target
        store.lendArmed = false
        val what = describe(target)
        LendNotice.locked(this, what)
        closeShade()
        refresh()
        return "Locked to $what"
    }

    fun describe(t: LendTarget): String {
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(t.pkg, 0)).toString() }
            catch (_: PackageManager.NameNotFoundException) { t.pkg }
        return if (t.chat != null) "$label · ${t.chat}" else label
    }

    /** "Back to …" on the lend screen: reopen the lent app and, for WhatsApp, the lent chat. */
    fun returnToTarget() {
        val t = store.lend ?: return
        overlay.hide()
        if (t.chat != null && clickChat(t)) return
        packageManager.getLaunchIntentForPackage(t.pkg)?.let {
            runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        if (t.chat != null) handler.postDelayed({ clickChat(t) }, 900)
    }

    private fun clickChat(t: LendTarget): Boolean {
        val root = rootInActiveWindow ?: return false
        if (root.packageName?.toString() != t.pkg) return false
        val row = root.findAccessibilityNodeInfosByViewId("${t.pkg}:id/conversations_row_contact_name")
            .firstOrNull { it.text?.toString() == t.chat } ?: return false
        var n: AccessibilityNodeInfo? = row
        while (n != null && !n.isClickable) n = n.parent
        return n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    private fun closeShadeIfLent() {
        if (store.lend == null) return
        val now = System.currentTimeMillis()
        if (now - lastShadeClose < 400) return
        lastShadeClose = now
        closeShade()
    }

    private fun closeShade() {
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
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

    /** We are about to open this screen: Android reports it about half a second late, and the guard would flash up. */
    fun opening(pkg: String, className: String) { lastScreen = pkg to className }

    /** The keyboard or system UI can be the last one reported while the alarm is on screen, so ask the alarm itself. */
    private fun screenOf(pkg: String): String? =
        if (pkg == packageName && WakeActivity.visible) WakeActivity::class.java.name
        else lastScreen?.takeIf { it.first == pkg }?.second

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
        private const val MAX_NODES = 300
        private const val MAX_RETRIES = 5
        private const val RETRY_MS = 400L
        private const val CALL_GRACE_MS = 30_000L
        /** Never a lend target: system UI, Android itself, our own screens, the home screen. */
        private val NOT_LENDABLE = setOf("com.android.systemui", "android", "com.forcesleep", "com.sec.android.app.launcher")

        /** The last real app on screen (not system UI / launcher / us) — what "Lock here" locks to. */
        @Volatile private var lastApp: Window? = null

        @Volatile var instance: GuardService? = null
            private set

        fun isEnabled(ctx: Context): Boolean {
            val me = ComponentName(ctx, GuardService::class.java).flattenToString()
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
