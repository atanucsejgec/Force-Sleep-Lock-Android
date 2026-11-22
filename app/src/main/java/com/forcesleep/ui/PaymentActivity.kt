package com.forcesleep.ui

import android.content.pm.PackageManager
import com.forcesleep.core.PaymentApps
import com.forcesleep.core.PaymentMode
import com.forcesleep.core.Protection
import com.forcesleep.core.effective
import com.forcesleep.service.A11ySwitch
import com.forcesleep.service.Device
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Start/stop payment mode and see which apps it allows. */
class PaymentActivity : Screen() {

    override fun build() {
        val nowI = Instant.now()
        backHeader("Payment mode", "Payment apps won't open while Force Sleep is on. Pause it briefly to pay — day or night.")
        if (store.protection.effective(nowI) == Protection.Off) {
            card("Not needed", "💳").addView(Ui.text(this, "Protection is off, so payment apps already work."))
            return
        }

        val c = card("Pause for payments", "💳")
        val payUntil = store.paymentUntil?.takeIf { it.isAfter(nowI) }
        when {
            !A11ySwitch.canWrite(this) || !A11ySwitch.hasUsageAccess(this) ->
                c.addView(Ui.text(this, "Needs a one-time setup from a computer."))
            payUntil != null -> {
                val mins = Duration.between(nowI, payUntil).seconds / 60 + 1
                c.addView(Ui.text(this, "$mins min", 34f, Ui.ACCENT, bold = true))
                c.addView(Ui.text(this, "left. Protection comes back after that — or as soon as you open a non-payment app."))
                c.addView(Ui.secondaryButton(this, "End payment mode now") { A11ySwitch.endPayment(this); render() })
            }
            else -> {
                c.addView(Ui.text(this, "Pauses protection for ${PaymentMode.LENGTH.toMinutes()} minutes. Only the apps " +
                    "below, Phone, WhatsApp and Messages may be opened — anything else ends it at once."))
                val end = PaymentMode.endsAt(LocalDateTime.now(), ZoneId.systemDefault(), store.unlockUntil)
                val ctxNow = Device.policyContext(this, store)
                if (end == null || !ctxNow.autoTime || !ctxNow.autoTimeZone)
                    c.addView(Ui.text(this, "Not available during sleep time unless you're unlocked.", 14f, Ui.WARN)
                        .apply { setPadding(0, Ui.dp(this@PaymentActivity, 10), 0, 0) })
                else c.addView(Ui.primaryButton(this, "Start payment mode · ${PaymentMode.LENGTH.toMinutes()} min") {
                    A11ySwitch.startPayment(this, end); render()
                })
            }
        }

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
