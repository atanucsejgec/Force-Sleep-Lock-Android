package com.forcesleep.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.telecom.TelecomManager
import com.forcesleep.core.PaymentWatch
import com.forcesleep.core.isActive
import com.forcesleep.data.Store
import java.time.Instant

/**
 * Runs only during payment mode (when the accessibility blocker is off). Watches the foreground app
 * through usage stats; if anything other than a payment app / phone / home is opened, or the time is up,
 * payment mode ends and the blocker comes back. If only the owner can switch it on, this keeps running
 * and covers the screen until they have.
 */
class PaymentWatchService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private var lastCheck = 0L
    private var front: PaymentWatch.Screen? = null
    private lateinit var cover: TurnOnCover
    private lateinit var phoneApps: Set<String>
    private var homeApp: String? = null

    private val poll = object : Runnable {
        override fun run() {
            if (check()) { handler.removeCallbacks(this); handler.postDelayed(this, 700) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        cover = TurnOnCover(this) { A11ySwitch.openAccessibility(this) }
        homeApp = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).resolveActivity(packageManager)?.packageName
        phoneApps = setOfNotNull(getSystemService(TelecomManager::class.java)?.defaultDialerPackage)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Payment mode", NotificationManager.IMPORTANCE_LOW))
        val waiting = A11ySwitch.waitsForOwner(this)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(if (waiting) "Turn Force Sleep back on" else "Payment mode")
            .setContentText(if (waiting) "Your payment pause is over."
                else "Only payment apps. Opening anything else ends it.")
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
        if (until == null) { finish(); return false }
        if (!store.protection.isActive(Instant.now())) { A11ySwitch.clearPayment(this); finish(); return false }

        val opened = openedSinceLastCheck()
        opened.lastOrNull()?.let { front = it }
        if (!A11ySwitch.waitsForOwner(this) && PaymentWatch.isOver(Instant.now(), until, opened)) {
            Log.d(GuardService.TAG, "payment mode ended, front: ${front?.pkg} ${front?.className}")
            A11ySwitch.endPayment(this)
            if (!A11ySwitch.waitsForOwner(this)) { finish(); return false }
        }
        if (A11ySwitch.waitsForOwner(this)) {
            if (PaymentWatch.covers(front, A11ySwitch.hasSettingsPass(), phoneApps)) {
                if (PaymentWatch.leavesFor(front, homeApp)) goHome()
                cover.show()
            } else cover.hide()
        }
        return true
    }

    /** Allowed from the background because "Appear on top" is on. */
    private fun goHome() {
        runCatching {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun openedSinceLastCheck(): List<PaymentWatch.Screen> {
        val now = System.currentTimeMillis()
        return OpenedScreens.since(this, lastCheck - 500).also { lastCheck = now }
    }

    private fun finish() {
        handler.removeCallbacks(poll)
        cover.hide()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        cover.hide()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "payment"
        private const val NOTIF_ID = 2
    }
}
