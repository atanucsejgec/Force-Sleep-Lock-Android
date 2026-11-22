package com.forcesleep.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.app.Notification
import android.os.SystemClock
import com.forcesleep.core.isActive
import com.forcesleep.data.Store
import com.forcesleep.ui.MainActivity
import java.time.Instant

/** Every ~15 min: if protection is on but the accessibility service is off, nag with an ongoing notification. */
object ServiceWatch {
    private const val CHANNEL = "watch"
    private const val NOTIF_ID = 1

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            pending(ctx),
        )
        check(ctx)
    }

    fun check(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val store = Store(ctx)
        val active = store.protection.isActive(Instant.now())
        if (active && !GuardService.isEnabled(ctx)) {
            val until = store.paymentUntil
            if (until != null && until.isAfter(Instant.now())) { nm.cancel(NOTIF_ID); return } // paying
            if (until != null) A11ySwitch.endPayment(ctx) else A11ySwitch.enable(ctx) // self-heal
        }
        if (!active || GuardService.isEnabled(ctx)) {
            nm.cancel(NOTIF_ID)
            return
        }
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Protection status", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(NOTIF_ID, Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Force Sleep is off")
            .setContentText("Tap to turn it back on")
            .setContentIntent(open)
            .setOngoing(true)
            .build())
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 0, Intent(ctx, WatchReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class WatchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = ServiceWatch.check(context)
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // After a reboot the lock screen needs the owner's PIN anyway, so a lend ends here.
            Store(context).apply { lend = null; lendArmed = false }
            LendNotice.cancel(context)
            ServiceWatch.schedule(context)
        }
    }
}
