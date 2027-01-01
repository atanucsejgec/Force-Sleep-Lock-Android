package com.forcesleep.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.forcesleep.data.Store
import com.forcesleep.ui.WakeSettingsActivity
import java.time.LocalDateTime
import java.time.ZoneId

/** Sets the soonest of the wake-up alarms with Android; each ring sets the one after it. Safe to call at any time. */
object WakeScheduler {
    fun sync(ctx: Context, resume: Boolean = true) {
        val store = Store(ctx)
        if (resume && store.wakeSession != null) WakeService.resume(ctx) // e.g. the phone was restarted while it rang
        val next = store.wakeAlarms.nextRing(LocalDateTime.now())
        if (next == null) {
            ctx.getSystemService(AlarmManager::class.java).cancel(ring(ctx))
            return
        }
        ringAt(ctx, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), next)
    }

    /** [due] is the alarm time this ring stands for; null for a test ring. */
    fun ringAt(ctx: Context, atMs: Long, due: LocalDateTime? = null) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (canBeExact(ctx)) {
            val show = PendingIntent.getActivity(ctx, 0, Intent(ctx, WakeSettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atMs, show), ring(ctx, due))
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, ring(ctx, due)) // may be some minutes late
        }
        Log.d(GuardService.TAG, "wake alarm set for $atMs")
    }

    /** Only Android 12 lets the owner take this away. */
    fun canBeExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun ring(ctx: Context, due: LocalDateTime? = null) = PendingIntent.getBroadcast(ctx, 0,
        Intent(ctx, WakeRingReceiver::class.java).putExtra(WakeService.DUE, due?.toString()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** The alarm time has come. */
class WakeRingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = WakeService.ring(context, intent.getStringExtra(WakeService.DUE))
}

/** Android forgets alarms on restart and app update; a new clock or time zone moves them. */
class WakeSyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> WakeScheduler.sync(context)
        }
    }
}
