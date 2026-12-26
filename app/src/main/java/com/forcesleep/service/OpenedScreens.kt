package com.forcesleep.service

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import com.forcesleep.core.PaymentWatch

/** Screens that came to the front, from usage stats: also the ones that hide from accessibility services. */
object OpenedScreens {
    /** Oldest first; empty without usage access. */
    fun since(ctx: Context, from: Long): List<PaymentWatch.Screen> {
        val events = ctx.getSystemService(UsageStatsManager::class.java)
            .queryEvents(from, System.currentTimeMillis()) ?: return emptyList()
        val e = UsageEvents.Event()
        val out = mutableListOf<PaymentWatch.Screen>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            @Suppress("DEPRECATION")
            val fg = e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                (Build.VERSION.SDK_INT >= 29 && e.eventType == UsageEvents.Event.ACTIVITY_RESUMED)
            if (fg) out += PaymentWatch.Screen(e.packageName, e.className)
        }
        return out
    }
}
