package com.forcesleep.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.forcesleep.data.Store

/** Lend mode notifications: "Lock here" while arming, then a quiet "phone is lent" notice. */
object LendNotice {
    private const val CHANNEL = "lend"
    private const val ID = 7
    const val LOCK = "com.forcesleep.LEND_LOCK"
    const val CANCEL = "com.forcesleep.LEND_CANCEL"

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).also {
        it.createNotificationChannel(NotificationChannel(CHANNEL, "Lend mode", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun action(ctx: Context, a: String, code: Int) = PendingIntent.getBroadcast(ctx, code,
        Intent(ctx, LendReceiver::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun arm(ctx: Context) = nm(ctx).notify(ID, Notification.Builder(ctx, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
        .setContentTitle("🔒 Tap here to lock to this screen")
        .setContentText("Lend mode: open the app or WhatsApp chat to lend first.")
        .setContentIntent(action(ctx, LOCK, 1))
        .setOngoing(true)
        .addAction(Notification.Action.Builder(null, "🔒 Lock here", action(ctx, LOCK, 1)).build())
        .addAction(Notification.Action.Builder(null, "Cancel", action(ctx, CANCEL, 2)).build())
        .build())

    fun locked(ctx: Context, what: String) = nm(ctx).notify(ID, Notification.Builder(ctx, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
        .setContentTitle("Phone is lent")
        .setContentText("Locked to $what")
        .setOngoing(true)
        .build())

    fun cancel(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(ID)
}

class LendReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            LendNotice.LOCK -> {
                val msg = GuardService.instance?.lockHere() ?: "Force Sleep isn't running — open it first."
                android.util.Log.d(GuardService.TAG, "lend lock: $msg")
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            LendNotice.CANCEL -> {
                Store(context).lendArmed = false
                LendNotice.cancel(context)
            }
        }
    }
}
