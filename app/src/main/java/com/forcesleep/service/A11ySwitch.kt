package com.forcesleep.service

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.os.Process
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.forcesleep.core.PaymentMode
import com.forcesleep.data.Store
import java.time.Instant

/**
 * Turns our accessibility service off for a payment and on again. With WRITE_SECURE_SETTINGS, granted once over adb
 * ([SETUP_COMMAND]), both happen by themselves. Without it the service can still switch itself off, but only the owner can
 * switch it on: [PaymentWatchService] covers the screen until they do, which needs "Appear on top".
 */
object A11ySwitch {
    /** Optional, once on a computer: the service then comes back on by itself. Android has no switch for the first one. */
    const val SETUP_COMMAND = "adb shell \"pm grant com.forcesleep android.permission.WRITE_SECURE_SETTINGS; " +
        "appops set com.forcesleep GET_USAGE_STATS allow\""

    fun canWrite(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Usage access: a switch in Settings, or [SETUP_COMMAND]. */
    fun hasUsageAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    /** "Appear on top", for the screen that asks to switch the service back on. */
    fun canCover(ctx: Context) = Settings.canDrawOverlays(ctx)

    /** Payment mode can start, and what comes after it can't be skipped. */
    fun paymentReady(ctx: Context) = hasUsageAccess(ctx) && (canWrite(ctx) || canCover(ctx))

    private fun me(ctx: Context) = ComponentName(ctx, GuardService::class.java).flattenToString()

    private fun current(ctx: Context): List<String> =
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').filter { it.isNotBlank() }

    fun enable(ctx: Context): Boolean {
        if (!canWrite(ctx)) return false
        val list = current(ctx)
        if (list.none { it.equals(me(ctx), ignoreCase = true) }) {
            Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                (list + me(ctx)).joinToString(":"))
        }
        Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        return true
    }

    fun disable(ctx: Context): Boolean {
        if (!canWrite(ctx)) return false
        val rest = current(ctx).filterNot { it.equals(me(ctx), ignoreCase = true) }
        Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, rest.joinToString(":"))
        return true
    }

    // ---------- payment mode ----------

    /** Switches protection off until [until]; an alarm (and the 15-min watchdog) switches it back on. */
    fun startPayment(ctx: Context, until: Instant): Boolean {
        if (!paymentReady(ctx)) return false
        val store = Store(ctx)
        if (store.lend != null) return false // never switch the guard off while the phone is lent
        val guard = GuardService.instance
        if (!canWrite(ctx) && guard == null) return false // not running, so there is nothing to pause
        store.paymentUntil = until
        if (!startWatch(ctx)) { store.paymentUntil = null; return false } // never pause without the watcher
        ctx.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, until.toEpochMilli(), endIntent(ctx))
        if (canWrite(ctx)) return disable(ctx)
        guard?.disableSelf()
        return true
    }

    /** Switches the service back on, or covers the screen until the owner does. */
    fun endPayment(ctx: Context) {
        if (canWrite(ctx)) { enable(ctx); clearPayment(ctx); return }
        ctx.getSystemService(AlarmManager::class.java).cancel(endIntent(ctx))
        Store(ctx).paymentUntil = PaymentMode.OVER
        startWatch(ctx)
    }

    /** The service is running again (or not wanted any more): nothing is left to wait for. */
    fun clearPayment(ctx: Context) {
        Store(ctx).paymentUntil = null
        ctx.getSystemService(AlarmManager::class.java).cancel(endIntent(ctx))
        ctx.stopService(Intent(ctx, PaymentWatchService::class.java))
    }

    /** The pause is over and the owner has to switch the service back on. */
    fun waitsForOwner(ctx: Context): Boolean = Store(ctx).paymentUntil == PaymentMode.OVER

    /** Android can refuse a start from the background when battery optimisation is on. */
    private fun startWatch(ctx: Context): Boolean =
        runCatching { ctx.startForegroundService(Intent(ctx, PaymentWatchService::class.java)) }
            .onFailure { Log.w(GuardService.TAG, "payment watcher not started", it) }.isSuccess

    /** Accessibility settings stay uncovered until this moment (elapsedRealtime). */
    @Volatile private var settingsPassUntil = 0L

    fun hasSettingsPass() = SystemClock.elapsedRealtime() < settingsPassUntil

    /** Opens accessibility settings and gives the owner a minute there. */
    fun openAccessibility(ctx: Context) {
        settingsPassUntil = SystemClock.elapsedRealtime() + 60_000
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun inPayment(ctx: Context): Boolean = Store(ctx).paymentUntil?.isAfter(Instant.now()) == true

    private fun endIntent(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, PaymentEndReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class PaymentEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        A11ySwitch.endPayment(context)
        ServiceWatch.check(context)
    }
}
