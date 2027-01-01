package com.forcesleep.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import com.forcesleep.admin.AdminReceiver
import com.forcesleep.core.DISABLE_DELAY
import com.forcesleep.core.Protection
import com.forcesleep.core.UnlockQuota
import com.forcesleep.core.effective
import com.forcesleep.service.A11ySwitch
import com.forcesleep.service.Device
import com.forcesleep.service.GuardService
import com.forcesleep.service.ServiceWatch
import com.forcesleep.service.WakeScheduler
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Home: status at a glance, links to Payment mode and Call unlock, history, turn off. */
class MainActivity : Screen() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ServiceWatch.schedule(this)
        WakeScheduler.sync(this)
    }

    override fun build() {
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
        add(Ui.text(this, "🌙", 40f).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        add(Ui.text(this, "Force Sleep", 30f, Ui.TEXT, bold = true))
        add(Ui.text(this, "Every night 11:30 PM – 4:00 AM, only Phone, WhatsApp, Camera and payments work.", 15f))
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
        val left = UnlockQuota.unlocksLeft(store.unlockLog, now)
        add(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = Ui.dp(this@MainActivity, 18) }
            addView(Ui.stat(this@MainActivity, "$left / ${UnlockQuota.MAX_PER_WEEK}", "Emergency unlocks left this week",
                if (left > 0) Ui.TEXT else Ui.DANGER), LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(View(this@MainActivity), LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 12), 1))
            addView(Ui.stat(this@MainActivity, "$activeContacts", "Call-unlock contacts active"),
                LinearLayout.LayoutParams(0, WRAP, 1f))
        })

        // ---- setup (only while something is missing) ----
        if (protection != Protection.Off) {
            if (a11y && admin && battery && perms && !store.setupDone) store.setupDone = true
            if (!store.setupDone || !a11y || !admin || !battery || !perms) {
                val c = card("Finish setup", "🛠")
                step(c, "Allow restricted settings", null, "App info → ⋮ → Allow restricted settings") {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }
                step(c, "Turn on in Accessibility", a11y, "Installed apps → Force Sleep → On") {
                    A11ySwitch.openAccessibility(this)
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
                step(c, "Set up payment mode", A11ySwitch.paymentReady(this), "So PhonePe, Paytm and bank apps can open") {
                    open(Intent(this, PaymentActivity::class.java))
                }
                step(c, "Samsung: never sleeping apps", null, "Battery → Background usage limits") {
                    open(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }

        // ---- links ----
        val alarms = store.wakeAlarms
        val alarmsOn = alarms.list.count { it.enabled }
        val nextWake = alarms.nextRing(java.time.LocalDateTime.now())?.format(DateTimeFormatter.ofPattern("h:mm a"))
        navCard("Wake-up alarm", "⏰",
            when (alarmsOn) {
                0 -> "Morning alarms that ring until you read a paragraph aloud."
                1 -> "Rings at $nextWake until you read a paragraph aloud."
                else -> "$alarmsOn alarms on, next at $nextWake. Each rings until you read a paragraph aloud."
            },
            if (nextWake != null) Ui.chip(this, nextWake, Ui.GOOD) else null,
        ) { open(Intent(this, WakeSettingsActivity::class.java)) }
        if (protection != Protection.Off) {
            val paying = A11ySwitch.inPayment(this)
            navCard("Payment mode", "💳",
                if (paying) "Paused for payment apps right now — tap to end early."
                else "Opening PhonePe, Paytm or a bank app pauses Force Sleep for ${com.forcesleep.core.PaymentMode.AUTO_LENGTH.toMinutes()} min — day or night.",
                when {
                    paying -> Ui.chip(this, "On", Ui.ACCENT)
                    !A11ySwitch.paymentReady(this) -> Ui.chip(this, "Set up", Ui.WARN)
                    else -> null
                },
            ) { open(Intent(this, PaymentActivity::class.java)) }
        }
        val pending = store.trustedNumbers.count { !it.isActiveAt(nowI) }
        navCard("Call unlock", "📞",
            when {
                store.trustedNumbers.isEmpty() -> "Add trusted contacts who can unlock your phone at night."
                pending > 0 -> "$activeContacts active, $pending waiting for 24 h."
                else -> "$activeContacts contacts can unlock your phone at night."
            },
            if (activeContacts > 0) Ui.chip(this, "$activeContacts", Ui.GOOD) else null,
        ) { open(Intent(this, CallUnlockActivity::class.java)) }

        navCard("Lend mode", "🤝",
            if (store.lendArmed) "Waiting — open the app or chat, then tap the notification."
            else "Lending your phone? Lock it to one app or one WhatsApp chat.",
            if (store.lendArmed) Ui.chip(this, "Ready", Ui.ACCENT) else null,
        ) { open(Intent(this, LendActivity::class.java)) }

        // ---- history ----
        run {
            val c = card("Unlock history", "🕑")
            val fmt = DateTimeFormatter.ofPattern("EEE d MMM · h:mm a")
            val log = (store.unlockLog.map { it to "Emergency" } + store.callUnlockLog.map { it to "Call" })
                .sortedByDescending { it.first }
            if (log.isEmpty()) c.addView(Ui.text(this, "No unlocks yet. 🎉", 15f, Ui.TEXT))
            log.take(10).forEachIndexed { i, (t, kind) ->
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
    }
}
