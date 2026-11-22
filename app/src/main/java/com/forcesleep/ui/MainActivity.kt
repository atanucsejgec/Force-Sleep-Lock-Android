package com.forcesleep.ui

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import com.forcesleep.admin.AdminReceiver
import com.forcesleep.core.CallUnlock
import com.forcesleep.core.DISABLE_DELAY
import com.forcesleep.core.PaymentMode
import com.forcesleep.core.TrustedNumber
import com.forcesleep.core.Protection
import com.forcesleep.core.UnlockQuota
import com.forcesleep.core.effective
import com.forcesleep.data.Store
import com.forcesleep.service.A11ySwitch
import com.forcesleep.service.Device
import com.forcesleep.service.GuardService
import com.forcesleep.service.ServiceWatch
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var list: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() { render(); handler.postDelayed(this, 30_000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val pad = Ui.dp(this, 18)
        list.setPadding(pad, 0, pad, pad)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
            clipToPadding = true
            addView(list)
        }
        Ui.applySystemBarPadding(scroll, 0)
        setContentView(scroll)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        ServiceWatch.schedule(this)
    }

    override fun onResume() { super.onResume(); handler.post(ticker) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(ticker) }

    /** Keeps a half-typed phone number across the 30-second refresh. */
    private var numberDraft = ""

    // ---------- rendering ----------

    private fun render() {
        list.removeAllViews()

        val a11y = GuardService.isEnabled(this)
        val admin = Device.isAdminActive(this)
        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        val perms = (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        val protection = store.protection.effective(Instant.now())
        val nowI = Instant.now()
        val now = LocalDateTime.now()

        // ---- header ----
        add(Ui.text(this, "🌙", 40f))
        add(Ui.text(this, "Force Sleep", 30f, Ui.TEXT, bold = true))
        add(Ui.text(this, "Every night 11:30 PM – 4:00 AM, only Phone and WhatsApp work.", 15f))
        val (statusText, statusColor) = when {
            protection == Protection.Off -> "Protection off" to Ui.MUTED
            protection is Protection.DisablePending -> {
                val left = Duration.between(nowI, protection.requestedAt + DISABLE_DELAY)
                "Turning off in %d h %02d min".format(left.toHours(), left.toMinutes() % 60) to Ui.WARN
            }
            a11y -> "Protected" to Ui.GOOD
            A11ySwitch.inPayment(this) -> "Payment mode — paused" to Ui.ACCENT
            else -> "Not running — finish setup" to Ui.DANGER
        }
        add(Ui.chip(this, "●  $statusText", statusColor).apply {
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = Ui.dp(this@MainActivity, 12) }
        })
        store.unlockUntil?.takeIf { it.isAfter(nowI) }?.let {
            add(Ui.text(this, "🔓 Unlocked for ${Duration.between(nowI, it).toMinutes() + 1} more min", 14f, Ui.WARN)
                .apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        }

        // ---- stats ----
        val activeContacts = store.trustedNumbers.count { it.isActiveAt(nowI) }
        add(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(this@MainActivity, 18) }
            val left = UnlockQuota.unlocksLeft(store.unlockLog, now)
            addView(Ui.stat(this@MainActivity, "$left / ${UnlockQuota.MAX_PER_WEEK}", "Emergency unlocks left this week",
                if (left > 0) Ui.TEXT else Ui.DANGER), LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(View(this@MainActivity), LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 12), 1))
            addView(Ui.stat(this@MainActivity, "$activeContacts", "Call-unlock contacts active"),
                LinearLayout.LayoutParams(0, WRAP, 1f))
        })

        // ---- setup ----
        if (protection != Protection.Off) {
            if (a11y && admin && battery && perms && !store.setupDone) store.setupDone = true
            if (!store.setupDone || !a11y || !admin) {
                val c = card("Finish setup", "🛠")
                step(c, "Allow restricted settings", null, "App info → ⋮ → Allow restricted settings") {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }
                step(c, "Turn on in Accessibility", a11y, "Installed apps → Force Sleep → On") {
                    open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                step(c, "Activate device admin", admin, "Stops it being uninstalled") {
                    open(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(this))
                        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Stops Force Sleep being uninstalled on impulse."))
                }
                step(c, "Allow running in background", battery, "So Samsung doesn't stop it") {
                    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                }
                step(c, "Allow notifications, phone & call logs", perms, "For call unlock and warnings") {
                    val p = mutableListOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG)
                    if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
                    requestPermissions(p.toTypedArray(), 1)
                }
                step(c, "Samsung: never sleeping apps", null, "Battery → Background usage limits") {
                    open(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }

        // ---- payment mode ----
        if (protection != Protection.Off) {
            val c = card("Payment mode", "💳")
            val payUntil = store.paymentUntil?.takeIf { it.isAfter(nowI) }
            when {
                !A11ySwitch.canWrite(this) || !A11ySwitch.hasUsageAccess(this) ->
                    c.addView(Ui.text(this, "Needs a one-time setup from a computer."))
                payUntil != null -> {
                    c.addView(Ui.text(this, "Protection is paused for payment apps. It comes back in " +
                        "${Duration.between(nowI, payUntil).seconds / 60 + 1} min, or as soon as you open another app."))
                    c.addView(Ui.secondaryButton(this, "End payment mode now") { A11ySwitch.endPayment(this); render() })
                }
                else -> {
                    c.addView(Ui.text(this, "Payment apps won't open while Force Sleep is on. This pauses it for " +
                        "${PaymentMode.LENGTH.toMinutes()} min — opening any non-payment app ends it at once."))
                    val end = PaymentMode.endsAt(now, ZoneId.systemDefault(), store.unlockUntil)
                    val ctxNow = Device.policyContext(this, store)
                    if (end == null || !ctxNow.autoTime || !ctxNow.autoTimeZone)
                        c.addView(Ui.text(this, "Not available during sleep time unless you're unlocked.", 14f, Ui.WARN)
                            .apply { setPadding(0, Ui.dp(this@MainActivity, 10), 0, 0) })
                    else c.addView(Ui.primaryButton(this, "Start payment mode · ${PaymentMode.LENGTH.toMinutes()} min") {
                        A11ySwitch.startPayment(this, end); render()
                    })
                }
            }
            val installed = store.paymentApps.filter { isInstalled(it.pkg) }
            if (installed.isNotEmpty()) {
                c.addView(Ui.text(this, "ALLOWED APPS", 12f, Ui.MUTED, bold = true)
                    .apply { setPadding(0, Ui.dp(this@MainActivity, 18), 0, Ui.dp(this@MainActivity, 2)) })
                installed.forEachIndexed { i, app ->
                    if (i > 0) c.addView(Ui.divider(this))
                    c.addView(Ui.row(this, appLabel(app.pkg), null, "Remove") { store.removePaymentApp(app.pkg); render() })
                }
            }
        }

        // ---- call unlock contacts ----
        run {
            val c = card("Call unlock", "📞")
            c.addView(Ui.text(this, "At night, if a contact picks up — or after ${CallUnlock.MISSED_NEEDED} unanswered calls " +
                "ringing ${CallUnlock.MIN_RING.seconds}+ s — the phone unlocks for ${CallUnlock.LENGTH.toMinutes()} min. " +
                "New contacts start working 24 hours after you add them."))
            val trusted = store.trustedNumbers
            if (trusted.isEmpty()) c.addView(Ui.text(this, "No contacts yet.", 15f, Ui.TEXT)
                .apply { setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0) })
            trusted.forEachIndexed { i, t ->
                if (i == 0) c.addView(View(this), LinearLayout.LayoutParams(1, Ui.dp(this, 8)))
                if (i > 0) c.addView(Ui.divider(this))
                val chip = if (t.isActiveAt(nowI)) Ui.chip(this, "Active", Ui.GOOD) else {
                    val left = Duration.between(nowI, t.addedAt + TrustedNumber.ACTIVATION_DELAY)
                    Ui.chip(this, "in %d h %02d m".format(left.toHours(), left.toMinutes() % 60), Ui.WARN)
                }
                c.addView(Ui.row(this, formatNumber(t.digits), chip, "Remove") { store.removeTrusted(t.digits); render() })
            }
            val input = EditText(this).apply {
                hint = "Add a phone number"
                inputType = InputType.TYPE_CLASS_PHONE
                setText(numberDraft)
                setSelection(numberDraft.length)
                setTextColor(Ui.TEXT)
                setHintTextColor(Ui.MUTED)
                textSize = 16f
                background = Ui.rounded(this@MainActivity, Ui.BG, 14, Ui.CARD_BORDER)
                val p = Ui.dp(this@MainActivity, 14)
                setPadding(p, p, p, p)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(e: Editable?) { numberDraft = e?.toString() ?: "" }
                })
            }
            c.addView(input, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(this@MainActivity, 14) })
            c.addView(Ui.secondaryButton(this, "Add contact · active in 24 h") {
                val d = TrustedNumber.normalize(numberDraft)
                if (d != null) { store.addTrusted(d, Instant.now()); numberDraft = "" }
                render()
            })
        }

        // ---- history ----
        run {
            val c = card("Unlock history", "🕑")
            val fmt = DateTimeFormatter.ofPattern("EEE d MMM · h:mm a")
            val log = (store.unlockLog.map { it to "Emergency" } + store.callUnlockLog.map { it to "Call" })
                .sortedByDescending { it.first }
            if (log.isEmpty()) c.addView(Ui.text(this, "No unlocks yet. 🎉", 15f, Ui.TEXT))
            log.take(20).forEachIndexed { i, (t, kind) ->
                if (i > 0) c.addView(Ui.divider(this))
                c.addView(Ui.row(this, t.format(fmt), Ui.chip(this, kind, if (kind == "Call") Ui.ACCENT else Ui.WARN), null, null))
            }
        }

        // ---- turn off ----
        run {
            val c = card("Turn off", "🔒")
            when (protection) {
                Protection.On -> {
                    c.addView(Ui.text(this, "Turning off takes 24 hours, so it can't be done on impulse."))
                    c.addView(Ui.dangerButton(this, "Disable protection (24 h)") {
                        store.protection = Protection.DisablePending(Instant.now()); render()
                    })
                }
                is Protection.DisablePending -> {
                    c.addView(Ui.text(this, "Night block keeps working until the 24 hours are up."))
                    c.addView(Ui.primaryButton(this, "Cancel — keep protection on") { store.protection = Protection.On; render() })
                }
                Protection.Off -> {
                    c.addView(Ui.primaryButton(this, "Turn protection back on") {
                        store.protection = Protection.On
                        if (!Device.isAdminActive(this)) store.setupDone = false
                        render()
                    })
                    c.addView(Ui.dangerButton(this, "Uninstall Force Sleep") {
                        getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(AdminReceiver.component(this))
                        store.setupDone = false
                        open(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
                    })
                }
            }
        }
        GuardService.instance?.refresh()
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) { pkg }

    private fun isInstalled(pkg: String) = try { packageManager.getApplicationInfo(pkg, 0); true }
        catch (_: PackageManager.NameNotFoundException) { false }

    private fun formatNumber(d: String) = if (d.length == 10) "${d.substring(0, 5)} ${d.substring(5)}" else d

    // ---------- tiny view helpers ----------

    private fun card(title: String, icon: String): LinearLayout =
        Ui.card(this).also { it.addView(Ui.cardTitle(this, title, icon)); list.addView(it) }

    private fun step(c: LinearLayout, label: String, done: Boolean?, hint: String, onClick: () -> Unit) {
        val chip = when (done) {
            true -> Ui.chip(this, "Done", Ui.GOOD)
            false -> Ui.chip(this, "To do", Ui.WARN)
            null -> Ui.chip(this, "Check", Ui.MUTED)
        }
        c.addView(Ui.row(this, label, chip, "Open") { onClick() })
        c.addView(Ui.text(this, hint, 13f).apply { setPadding(0, 0, 0, Ui.dp(this@MainActivity, 6)) })
    }

    private fun add(v: View) = list.addView(v)
    private fun open(i: Intent) { runCatching { startActivity(i) } }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
