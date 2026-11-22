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
import android.provider.Settings
import com.forcesleep.data.Store
import java.time.Instant

/**
 * Turns our accessibility service on/off. Needs WRITE_SECURE_SETTINGS, granted once over adb:
 *   adb shell pm grant com.forcesleep android.permission.WRITE_SECURE_SETTINGS
 */
object A11ySwitch {
    fun canWrite(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Usage access (granted once over adb: appops set com.forcesleep GET_USAGE_STATS allow). */
    fun hasUsageAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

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
        if (!canWrite(ctx) || !hasUsageAccess(ctx)) return false
        if (Store(ctx).lend != null) return false // never switch the guard off while the phone is lent
        Store(ctx).paymentUntil = until
        ctx.startForegroundService(Intent(ctx, PaymentWatchService::class.java))
        ctx.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, until.toEpochMilli(), endIntent(ctx))
        return disable(ctx)
    }

    fun endPayment(ctx: Context) {
        Store(ctx).paymentUntil = null
        ctx.getSystemService(AlarmManager::class.java).cancel(endIntent(ctx))
        enable(ctx)
        ctx.stopService(Intent(ctx, PaymentWatchService::class.java))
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
