package com.forcesleep.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.forcesleep.core.WakePhase
import com.forcesleep.core.WakeRules
import com.forcesleep.core.WakeSession
import com.forcesleep.data.Store
import com.forcesleep.data.wakeReadTime
import com.forcesleep.ui.WakeActivity
import java.time.Instant
import java.time.LocalDateTime

/**
 * Runs from the alarm until the paragraph is read. It owns the sound and the clock, so leaving or
 * closing the alarm screen changes nothing. The state itself is [Store.wakeSession].
 */
class WakeService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private lateinit var sound: WakeSound
    private var wakeLock: PowerManager.WakeLock? = null
    private var wasInCall = false
    private var shownPhase: WakePhase? = null
    private var lastPush = 0L

    private val tick = object : Runnable {
        override fun run() { if (step()) handler.postDelayed(this, TICK_MS) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        sound = WakeSound(this, store)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Wake-up alarm", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null) // the service plays the alarm itself
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(QUIET, "Wake-up alarm: reading", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val now = Instant.now()
        val s = store.wakeSession
        when (intent?.action) {
            RING -> rang(s, now, intent.getStringExtra(DUE))
            STOP -> if (s != null) store.wakeSession = WakeRules.stopPressed(s, now, store.wakeReadTime)
            TYPE -> if (s != null) store.wakeSession = WakeRules.startTyping(s, now)
            PASSED -> store.wakeSession = null
        }
        // Android requires a notification after every foreground start, even when there is nothing left to do;
        // READING is the quiet one.
        show(store.wakeSession?.phase ?: WakePhase.READING)
        val lock = wakeLock ?: getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "forcesleep:wake")
            .apply { setReferenceCounted(false) }.also { wakeLock = it }
        lock.acquire(WakeRules.GIVE_UP.plus(WakeRules.TYPE_TIME).toMillis()) // a second alarm starts the hour again
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    /** An alarm came due; [s] is an earlier one that isn't finished yet. */
    private fun rang(s: WakeSession?, now: Instant, due: String?) {
        if (s != null) store.wakeSession = WakeRules.another(s, now)
        else {
            val reading = store.reading
            store.wakeSession = WakeRules.start(now, reading.next)
            store.reading = reading.rung()
        }
        if (due != null) store.wakeAlarms = store.wakeAlarms.rung(LocalDateTime.parse(due), LocalDateTime.now())
        WakeScheduler.sync(this, resume = false)
        Log.d(GuardService.TAG, "wake alarm rings")
    }

    /** One look at the state; false when the alarm is over. */
    private fun step(): Boolean {
        var s = store.wakeSession ?: return finish()
        val inCall = inCall()
        if (inCall) {
            wasInCall = true
            sound.silence()
            return if (Instant.now().isBefore(s.startedAt + WakeRules.GIVE_UP)) true else { store.wakeSession = null; finish() }
        }
        if (wasInCall) { wasInCall = false; s = WakeRules.afterCall(s) }
        val next = WakeRules.tick(s, Instant.now())
        if (next != store.wakeSession) store.wakeSession = next
        if (next == null) return finish()
        if (next.phase != shownPhase) show(next.phase)
        if (next.phase == WakePhase.RINGING) { sound.ring(); bringBack() } else sound.silence()
        return true
    }

    private fun finish(): Boolean {
        handler.removeCallbacks(tick)
        sound.silence()
        GuardService.instance?.refresh()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return false
    }

    /** Ringing with our screen hidden: open it again. Android allows this while our accessibility service is on. */
    private fun bringBack() {
        val now = System.currentTimeMillis()
        if (WakeActivity.visible || now - lastPush < PUSH_MS) return
        lastPush = now
        runCatching { startActivity(WakeActivity.intent(this)) }
    }

    private fun inCall(): Boolean = when (getSystemService(AudioManager::class.java).mode) {
        AudioManager.MODE_RINGTONE, AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION -> true
        else -> false
    }

    private fun show(phase: WakePhase) {
        shownPhase = phase
        val open = PendingIntent.getActivity(this, 0, WakeActivity.intent(this), PendingIntent.FLAG_IMMUTABLE)
        val ringing = phase == WakePhase.RINGING
        // A banner is only useful when our screen isn't there; on top of it, it would hide the countdown.
        val banner = ringing && !WakeActivity.visible
        val n = Notification.Builder(this, if (banner) CHANNEL else QUIET)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (ringing) "Time to wake up" else "Read your paragraph")
            .setContentText(if (ringing) "Tap to stop the alarm" else "The alarm rings again when the time is up")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setOngoing(true)
            .apply { if (banner) setFullScreenIntent(open, true) }
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        else startForeground(NOTIF_ID, n)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        sound.silence()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "wake"
        private const val QUIET = "wake_reading"
        private const val NOTIF_ID = 8
        private const val TICK_MS = 500L
        private const val PUSH_MS = 2_000L
        private const val RING = "ring"
        private const val STOP = "stop"
        private const val TYPE = "type"
        private const val PASSED = "passed"

        /** The alarm time a ring stands for, as a [LocalDateTime]. */
        const val DUE = "due"

        fun ring(ctx: Context, due: String?) = send(ctx, RING, due)
        fun resume(ctx: Context) = send(ctx, null)
        fun stopPressed(ctx: Context) = send(ctx, STOP)
        fun startTyping(ctx: Context) = send(ctx, TYPE)
        fun passed(ctx: Context) = send(ctx, PASSED)

        private fun send(ctx: Context, action: String?, due: String? = null) {
            runCatching { ctx.startForegroundService(Intent(ctx, WakeService::class.java).setAction(action).putExtra(DUE, due)) }
                .onFailure { Log.e(GuardService.TAG, "wake service not started: $it") }
        }
    }
}
