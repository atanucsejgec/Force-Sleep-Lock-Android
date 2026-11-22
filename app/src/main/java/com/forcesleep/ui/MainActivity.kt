package com.forcesleep.ui

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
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
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 64)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.rgb(10, 12, 20)); addView(list) })
        ServiceWatch.schedule(this)
    }

    override fun onResume() { super.onResume(); handler.post(ticker) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(ticker) }

    // ---------- rendering ----------

    private fun render() {
        list.removeAllViews()
        title("Force Sleep")
        note("Every night 11:30 PM – 4:00 AM only Phone and WhatsApp work.")

        val a11y = GuardService.isEnabled(this)
        val admin = Device.isAdminActive(this)
        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        val notif = (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        val protection = store.protection.effective(Instant.now())

        if (protection != Protection.Off) {
            if (a11y && admin && battery && notif && !store.setupDone) store.setupDone = true
            if (!store.setupDone || !a11y || !admin) {
                heading("Setup")
                step("1. Allow restricted settings", null,
                    "Opens App info. Tap ⋮ (top right) → \"Allow restricted settings\". Needed once before step 2.") {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }
                step("2. Turn on Force Sleep in Accessibility", a11y,
                    "Installed apps → Force Sleep → On.") { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                step("3. Activate device admin", admin, "Stops Force Sleep being uninstalled.") {
                    open(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(this))
                        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Stops Force Sleep being uninstalled on impulse."))
                }
                step("4. Allow running in background", battery, "So Samsung doesn't stop Force Sleep.") {
                    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                }
                step("5. Allow notifications, phone and call logs", notif,
                    "Warns you if protection stops, lifts the block screen when a call rings, and powers the call unlock.") {
                    val perms = mutableListOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG)
                    if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
                    requestPermissions(perms.toTypedArray(), 1)
                }
                step("6. Samsung: never sleeping apps", null,
                    "Settings → Battery → Background usage limits → Never sleeping apps → add Force Sleep.") {
                    open(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }

        heading("Status")
        when (protection) {
            Protection.On -> note(when {
                a11y -> "✅ Protected"
                A11ySwitch.inPayment(this) -> "💳 Payment mode — protection paused"
                else -> "⚠️ Accessibility is off — protection is NOT running"
            })
            is Protection.DisablePending -> {
                val left = Duration.between(Instant.now(), protection.requestedAt + DISABLE_DELAY)
                note("⏳ Turning off in %d h %02d min. Night block still works until then.".format(left.toHours(), left.toMinutes() % 60))
            }
            Protection.Off -> note("Protection is off.")
        }
        val now = LocalDateTime.now()
        note("Emergency unlocks left this week: ${UnlockQuota.unlocksLeft(store.unlockLog, now)} of ${UnlockQuota.MAX_PER_WEEK}")
        store.unlockUntil?.takeIf { it.isAfter(Instant.now()) }?.let {
            note("🔓 Unlocked for ${Duration.between(Instant.now(), it).toMinutes() + 1} more min")
        }

        heading("Payment mode")
        if (protection != Protection.Off) {
            val payUntil = store.paymentUntil?.takeIf { it.isAfter(Instant.now()) }
            when {
                !A11ySwitch.canWrite(this) || !A11ySwitch.hasUsageAccess(this) ->
                    note("Needs a one-time setup from a computer (adb).")
                payUntil != null -> {
                    note("Protection is paused so payment apps work. It comes back in " +
                        "${Duration.between(Instant.now(), payUntil).seconds / 60 + 1} min.")
                    button("End payment mode now") { A11ySwitch.endPayment(this); render() }
                }
                else -> {
                    note("Payment apps refuse to open while Force Sleep is on. This pauses protection for " +
                        "${PaymentMode.LENGTH.toMinutes()} min so you can pay — only payment apps, Phone and WhatsApp. " +
                        "Opening anything else turns protection back on at once. At night it only works while unlocked.")
                    val end = PaymentMode.endsAt(LocalDateTime.now(), ZoneId.systemDefault(), store.unlockUntil)
                    val ctxNow = Device.policyContext(this, store)
                    val clockOk = ctxNow.autoTime && ctxNow.autoTimeZone
                    if (end == null || !clockOk) note("Not available right now (sleep time).")
                    else button("Start payment mode (${PaymentMode.LENGTH.toMinutes()} min)") {
                        A11ySwitch.startPayment(this, end); render()
                    }
                }
            }
        }

        heading("Payment apps")
        note("Apps allowed during payment mode. New ones start working 24 hours after you add them.")
        val payApps = store.paymentApps
        for (app in payApps) {
            val label = appLabel(app.pkg)
            val status = if (app.isActiveAt(nowPay())) "active" else {
                val left = Duration.between(nowPay(), app.addedAt + com.forcesleep.core.PaymentApp.ACTIVATION_DELAY)
                "active in %d h %02d min".format(left.toHours(), left.toMinutes() % 60)
            }
            note("• $label — $status")
            button("Remove $label") { store.removePaymentApp(app.pkg); render() }
        }
        if (!showAppPicker) button("Add payment app…") { showAppPicker = true; render() }
        else {
            note("Tap an app to add it (active in 24 h):")
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            packageManager.queryIntentActivities(launcher, 0)
                .map { it.activityInfo.packageName }.distinct()
                .filter { p -> p != packageName && payApps.none { it.pkg == p } }
                .sortedBy { appLabel(it).lowercase() }
                .forEach { p -> button(appLabel(p)) { store.addPaymentApp(p, Instant.now()); showAppPicker = false; render() } }
            button("Cancel") { showAppPicker = false; render() }
        }

        heading("Call unlock contacts")
        note("At night, if one of these picks up your call — or after ${CallUnlock.MISSED_NEEDED} unanswered calls " +
            "(ringing ${CallUnlock.MIN_RING.seconds}+ s) — the phone unlocks for ${CallUnlock.LENGTH.toMinutes()} min. " +
            "New numbers start working 24 hours after you add them.")
        val nowI = Instant.now()
        val trusted = store.trustedNumbers
        if (trusted.isEmpty()) note("No contacts yet.")
        for (t in trusted) {
            val status = if (t.isActiveAt(nowI)) "active" else {
                val left = Duration.between(nowI, t.addedAt + TrustedNumber.ACTIVATION_DELAY)
                "active in %d h %02d min".format(left.toHours(), left.toMinutes() % 60)
            }
            note("• ${t.digits} — $status")
            button("Remove ${t.digits}") { store.removeTrusted(t.digits); render() }
        }
        val input = EditText(this).apply {
            hint = "Phone number"; inputType = InputType.TYPE_CLASS_PHONE
            setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
        }
        add(input)
        button("Add contact (active in 24 h)") {
            val d = TrustedNumber.normalize(input.text.toString())
            if (d != null) store.addTrusted(d, Instant.now())
            render()
        }

        heading("Unlock history")
        val fmt = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a")
        val log = (store.unlockLog.map { it to "Emergency unlock" } + store.callUnlockLog.map { it to "Call unlock" })
            .sortedByDescending { it.first }
        if (log.isEmpty()) note("No unlocks yet.") else log.take(20).forEach { (t, kind) -> note("• ${t.format(fmt)} — $kind") }

        heading("Turn off")
        when (protection) {
            Protection.On -> {
                note("Turning off takes 24 hours, so it can't be done on impulse.")
                button("Disable protection (24 h)") { store.protection = Protection.DisablePending(Instant.now()); render() }
            }
            is Protection.DisablePending -> button("Cancel — keep protection on") { store.protection = Protection.On; render() }
            Protection.Off -> {
                button("Turn protection back on") {
                    store.protection = Protection.On
                    if (!Device.isAdminActive(this)) store.setupDone = false
                    render()
                }
                button("Uninstall Force Sleep") {
                    getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(AdminReceiver.component(this))
                    store.setupDone = false
                    open(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
                }
            }
        }
        GuardService.instance?.refresh()
    }

    private var showAppPicker = false
    private fun nowPay(): Instant = Instant.now()
    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) { pkg }

    // ---------- tiny view helpers ----------

    private fun title(s: String) = add(TextView(this).apply { text = s; textSize = 30f; setTextColor(Color.WHITE) })
    private fun heading(s: String) = add(TextView(this).apply {
        text = s; textSize = 20f; setTextColor(Color.WHITE); setPadding(0, 48, 0, 8)
    })
    private fun note(s: String) = add(TextView(this).apply { text = s; textSize = 15f; setTextColor(Color.LTGRAY); setPadding(0, 6, 0, 6) })
    private fun button(label: String, onClick: () -> Unit) = add(Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { onClick() }
    })

    private fun step(label: String, done: Boolean?, hint: String, onClick: () -> Unit) {
        val mark = when (done) { true -> "✅ "; false -> "⬜ "; null -> "• " }
        button(mark + label) { onClick() }
        note(hint)
    }

    private fun add(v: View) = list.addView(v)
    private fun open(i: Intent) { runCatching { startActivity(i) } }

}
