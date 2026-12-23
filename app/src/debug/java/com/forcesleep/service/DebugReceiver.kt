package com.forcesleep.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forcesleep.data.Store

/**
 * Debug builds only (src/debug). Examples:
 *   adb shell am broadcast -n com.forcesleep/.service.DebugReceiver -a com.forcesleep.DEBUG --ez night true
 *   adb shell am broadcast -n com.forcesleep/.service.DebugReceiver -a com.forcesleep.DEBUG --ez short true
 *   adb shell am broadcast -n com.forcesleep/.service.DebugReceiver -a com.forcesleep.DEBUG --ez reset_unlocks true
 *   … --ez wake true   the wake-up alarm rings in 3 s
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = Store(context)
        if (intent.hasExtra("night")) store.debugForceNight = intent.getBooleanExtra("night", false)
        if (intent.hasExtra("day")) store.debugForceDay = intent.getBooleanExtra("day", false)
        if (intent.hasExtra("short")) store.debugShortTimers = intent.getBooleanExtra("short", false)
        if (intent.getBooleanExtra("reset_unlocks", false)) store.debugClearUnlocks()
        if (intent.getBooleanExtra("wake", false)) WakeScheduler.ringAt(context, System.currentTimeMillis() + 3_000)
        if (intent.getBooleanExtra("remove_admin", false)) {
            // Lets the debug build be swapped for the release build during development.
            context.getSystemService(android.app.admin.DevicePolicyManager::class.java)
                .removeActiveAdmin(com.forcesleep.admin.AdminReceiver.component(context))
        }
        GuardService.instance?.refresh()
    }
}
