package com.forcesleep.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.forcesleep.core.PaymentApps
import com.forcesleep.data.Store
import java.time.Instant

/**
 * Runs only during payment mode (when the accessibility blocker is off). Watches the foreground app
 * through usage stats; if anything other than a payment app / phone / home is opened, payment mode
 * ends at once and the blocker comes back.
 */
class PaymentWatchService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private var lastCheck = 0L

    private val poll = object : Runnable {
        override fun run() {
            if (check()) handler.postDelayed(this, 700)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        store = Store(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Payment mode", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Payment mode")
            .setContentText("Only payment apps. Opening anything else turns protection back on.")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, n)
        lastCheck = System.currentTimeMillis() - 2_000
        handler.removeCallbacks(poll)
        handler.post(poll)
        return START_STICKY
    }

    /** Returns false when payment mode is over and polling should stop. */
    private fun check(): Boolean {
        val until = store.paymentUntil
        if (until == null || !until.isAfter(Instant.now())) { finish(); return false }

        val usm = getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(lastCheck - 500, now)
        lastCheck = now
        val e = UsageEvents.Event()
        val apps = store.paymentApps
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val fg = e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                (Build.VERSION.SDK_INT >= 29 && e.eventType == UsageEvents.Event.ACTIVITY_RESUMED)
            if (fg && !PaymentApps.allows(e.packageName, apps, Instant.now())) {
                Log.d(GuardService.TAG, "payment mode ended: ${e.packageName} opened")
                A11ySwitch.endPayment(this)
                finish()
                return false
            }
        }
        return true
    }

    private fun finish() {
        handler.removeCallbacks(poll)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "payment"
        private const val NOTIF_ID = 2
    }
}
