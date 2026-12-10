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
import android.widget.LinearLayout
import com.forcesleep.admin.AdminReceiver
import com.forcesleep.core.Protection
import com.forcesleep.core.effective
import com.forcesleep.service.Device
import com.forcesleep.service.GuardService
import com.forcesleep.service.ServiceWatch
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Home: status, setup, PIN unlock history, turn off (with PIN). */
class MainActivity : Screen() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ServiceWatch.schedule(this)
    }

    override fun build() {
        val a11y = GuardService.isEnabled(this)
        val admin = Device.isAdminActive(this)
        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        val perms = (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val nowI = Instant.now()
        val protection = store.protection.effective(nowI)

        // ---- header ----
        add(Ui.text(this, "🌙", 40f).apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
        add(Ui.text(this, "Force Sleep Lite", 30f, Ui.TEXT, bold = true))
        add(Ui.text(this, "Every night 11:00 PM – 4:00 AM, only Phone, WhatsApp, Camera and Alarm work.", 15f))
        val (statusText, statusColor) = when {
            protection == Protection.Off -> "Protection off" to Ui.MUTED
            a11y -> "Protected" to Ui.GOOD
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

        // ---- setup (only while something is missing) ----
        if (protection != Protection.Off) {
            if (a11y && admin && battery && perms && !store.setupDone) store.setupDone = true
            if (!store.setupDone || !a11y || !admin) {
                val c = card("Finish setup", "🛠")
                step(c, "Allow restricted settings", null, "App info → ⋮ → Allow restricted settings") {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }
                step(c, "Turn on in Accessibility", a11y, "Downloaded apps → Force Sleep Lite → On") {
                    open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                step(c, "Activate device admin", admin, "Stops it being uninstalled") {
                    open(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(this))
                        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Stops Force Sleep Lite being uninstalled on impulse."))
                }
                step(c, "Allow running in background", battery, "So the phone doesn't stop it") {
                    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                }
                step(c, "Allow notifications & phone", perms, "So calls are never hidden") {
                    val p = mutableListOf(Manifest.permission.READ_PHONE_STATE)
                    if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
                    requestPermissions(p.toTypedArray(), 1)
                }
                step(c, "Infinix: allow auto-start", null, "Phone Master → App management → Auto-start → On") {
                    open(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }

        // ---- PIN unlocks ----
        run {
            val c = card("PIN unlocks", "🔑")
            c.addView(Ui.text(this, "At night, the PIN unlocks the phone for 15 minutes.", 14f))
            val fmt = DateTimeFormatter.ofPattern("EEE d MMM · h:mm a")
            val log = store.pinLog.reversed()
            if (log.isEmpty()) c.addView(Ui.text(this, "No unlocks yet. 🎉", 15f, Ui.TEXT)
                .apply { setPadding(0, Ui.dp(this@MainActivity, 8), 0, 0) })
            log.take(10).forEachIndexed { i, t ->
                if (i > 0) c.addView(Ui.divider(this))
                c.addView(Ui.row(this, LocalDateTime.ofInstant(t, ZoneId.systemDefault()).format(fmt), null, null, null))
            }
        }

        // ---- turn off ----
        run {
            val c = card("Turn off", "🔒")
            if (protection != Protection.Off) {
                c.addView(Ui.text(this, "Needs the PIN."))
                c.addView(Ui.dangerButton(this, "Turn protection off") {
                    open(Intent(this, PinActivity::class.java).putExtra(PinActivity.EXTRA_TURN_OFF, true))
                })
            } else {
                c.addView(Ui.primaryButton(this, "Turn protection back on") {
                    store.protection = Protection.On
                    if (!Device.isAdminActive(this)) store.setupDone = false
                    render()
                })
                c.addView(Ui.dangerButton(this, "Uninstall Force Sleep Lite") {
                    getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(AdminReceiver.component(this))
                    store.setupDone = false
                    open(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
                })
            }
        }
    }

    private fun step(c: LinearLayout, label: String, done: Boolean?, hint: String, onClick: () -> Unit) {
        val chip = when (done) {
            true -> Ui.chip(this, "Done", Ui.GOOD)
            false -> Ui.chip(this, "To do", Ui.WARN)
            null -> Ui.chip(this, "Check", Ui.MUTED)
        }
        c.addView(Ui.row(this, label, chip, "Open") { onClick() })
        c.addView(Ui.text(this, hint, 13f).apply { setPadding(0, 0, 0, Ui.dp(this@MainActivity, 6)) })
    }
}
