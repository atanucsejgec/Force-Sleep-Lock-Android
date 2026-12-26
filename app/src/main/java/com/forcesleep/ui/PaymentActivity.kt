package com.forcesleep.ui

import android.app.AppOpsManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import com.forcesleep.core.PaymentApps
import com.forcesleep.core.PaymentMode
import com.forcesleep.core.Protection
import com.forcesleep.core.effective
import com.forcesleep.service.A11ySwitch
import com.forcesleep.service.Device
import com.forcesleep.service.GuardService
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Start/stop payment mode and see which apps it allows. */
class PaymentActivity : Screen() {
    private var openedUsageSwitch = false

    /** Comes back here as soon as usage access is switched on; the guard covers that page from then on. */
    private val usageWatch = AppOpsManager.OnOpChangedListener { _, _ ->
        runOnUiThread {
            if (openedUsageSwitch && !isDestroyed && A11ySwitch.hasUsageAccess(this)) {
                openedUsageSwitch = false
                open(Intent(this, PaymentActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        getSystemService(AppOpsManager::class.java)
            .startWatchingMode(AppOpsManager.OPSTR_GET_USAGE_STATS, packageName, usageWatch)
    }

    override fun onDestroy() {
        getSystemService(AppOpsManager::class.java).stopWatchingMode(usageWatch)
        super.onDestroy()
    }

    override fun build() {
        val nowI = Instant.now()
        backHeader("Payment mode", "Payment apps won't open while Force Sleep is on, so opening one pauses it for ${PaymentMode.AUTO_LENGTH.toMinutes()} minutes — day or night.")
        if (store.protection.effective(nowI) == Protection.Off) {
            card("Not needed", "💳").addView(Ui.text(this, "Protection is off, so payment apps already work."))
            return
        }

        when {
            A11ySwitch.waitsForOwner(this) -> turnOnCard()
            !A11ySwitch.paymentReady(this) -> setupCard()
            else -> pauseCard(nowI)
        }
        appsCard()
        if (!A11ySwitch.canWrite(this)) computerCard()
    }

    /** The pause is over and Android only lets the owner switch Force Sleep on. */
    private fun turnOnCard() {
        val c = card("Turn Force Sleep back on", "💳")
        c.addView(Ui.text(this, "Your payment pause is over. Tap the button, then Installed apps → Force Sleep → On."))
        c.addView(Ui.primaryButton(this, "Turn on") { A11ySwitch.openAccessibility(this) })
    }

    /** Shown until both switches are on. No computer needed. */
    private fun setupCard() {
        val usage = A11ySwitch.hasUsageAccess(this)
        val c = card("Set up once", "🛠")
        c.addView(Ui.text(this, "Payment mode needs two things. They stay on until Force Sleep is uninstalled."))
        step(c, "Usage access", usage, "Shows which app is open, so payment mode ends when you leave the payment app.",
            if (usage) null else "Open") { openUsageSwitch() }
        if (!A11ySwitch.canWrite(this)) step(c, "Appear on top", A11ySwitch.canCover(this),
            "Find Force Sleep in the list. After a payment, it covers the screen until you turn Force Sleep back on.",
            if (A11ySwitch.canCover(this)) null else "Open") { openOverlaySwitch() }
    }

    /** Optional: saves the owner from switching the service back on by hand. */
    private fun computerCard() {
        val c = card("Turn back on by itself", "💻")
        c.addView(Ui.text(this, "Optional. After each payment you turn Force Sleep back on yourself. To skip that, connect the " +
            "phone to a computer with USB debugging on and run this once.", 14f)
            .apply { setPadding(0, Ui.dp(this@PaymentActivity, 12), 0, Ui.dp(this@PaymentActivity, 8)) })
        c.addView(Ui.text(this, A11ySwitch.SETUP_COMMAND, 13f, Ui.TEXT).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        })
        c.addView(Ui.secondaryButton(this, "Copy command") {
            getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Force Sleep setup", A11ySwitch.SETUP_COMMAND))
            // Android 13+ shows its own "copied" message.
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        })
    }

    private fun openUsageSwitch() {
        openedUsageSwitch = true
        val mine = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName"))
        val page = mine.resolveActivity(packageManager)
        if (page != null) GuardService.instance?.opening(page.packageName, page.className)
        open(if (page != null) mine else Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    private fun openOverlaySwitch() {
        val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        i.resolveActivity(packageManager)?.let { GuardService.instance?.opening(it.packageName, it.className) }
        open(i)
    }

    private fun pauseCard(nowI: Instant) {
        val c = card("Pause for payments", "💳")
        val payUntil = store.paymentUntil?.takeIf { it.isAfter(nowI) }
        when {
            payUntil != null -> {
                val mins = Duration.between(nowI, payUntil).seconds / 60 + 1
                c.addView(Ui.text(this, "$mins min", 34f, Ui.ACCENT, bold = true))
                c.addView(Ui.text(this, if (A11ySwitch.canWrite(this))
                    "left. Protection comes back after that — or as soon as you open a non-payment app."
                    else "left. After that, or when you open a non-payment app, you turn Force Sleep back on."))
                c.addView(Ui.secondaryButton(this, "End payment mode now") { A11ySwitch.endPayment(this); render() })
            }
            else -> {
                c.addView(Ui.text(this, "Just open a payment app: protection pauses for ${PaymentMode.AUTO_LENGTH.toMinutes()} " +
                    "minutes by itself. Need longer? Start it here for ${PaymentMode.LENGTH.toMinutes()} minutes. " +
                    "Only the apps below, Phone, WhatsApp and Messages may be opened — anything else ends it at once."))
                val end = PaymentMode.endsAt(LocalDateTime.now(), ZoneId.systemDefault(), store.unlockUntil)
                val ctxNow = Device.policyContext(this, store)
                if (end == null || !ctxNow.autoTime || !ctxNow.autoTimeZone)
                    c.addView(Ui.text(this, "Turn on automatic date & time and time zone first.", 14f, Ui.WARN)
                        .apply { setPadding(0, Ui.dp(this@PaymentActivity, 10), 0, 0) })
                else c.addView(Ui.primaryButton(this, "Start payment mode · ${PaymentMode.LENGTH.toMinutes()} min") {
                    A11ySwitch.startPayment(this, end); render()
                })
            }
        }
    }

    private fun appsCard() {
        val installed = PaymentApps.APPS.filterKeys { isInstalled(it) }
        val a = card("Allowed apps", "✅")
        a.addView(Ui.text(this, "Payment and bank apps found on your phone. The list is built in and can't be changed.", 14f))
        if (installed.isEmpty()) a.addView(Ui.text(this, "No supported payment apps installed.", 15f, Ui.TEXT)
            .apply { setPadding(0, Ui.dp(this@PaymentActivity, 10), 0, 0) })
        installed.entries.forEachIndexed { i, (pkg, name) ->
            if (i > 0) a.addView(Ui.divider(this))
            a.addView(Ui.row(this, appLabel(pkg, name), null, null, null))
        }
    }

    private fun isInstalled(pkg: String) = try { packageManager.getApplicationInfo(pkg, 0); true }
        catch (_: PackageManager.NameNotFoundException) { false }

    private fun appLabel(pkg: String, fallback: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) { fallback }
}
