package com.forcesleep.service

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.provider.Settings
import android.telecom.TelecomManager
import com.forcesleep.admin.AdminReceiver
import com.forcesleep.core.PolicyContext
import com.forcesleep.data.Store
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Reads live device state into a [PolicyContext]. */
object Device {
    fun policyContext(ctx: Context, store: Store, now: Instant = Instant.now(), callAlert: Boolean = false): PolicyContext {
        val cr = ctx.contentResolver
        val extra = buildSet {
            ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { add(it) }
        }
        return PolicyContext(
            now = LocalDateTime.ofInstant(now, ZoneId.systemDefault()).let {
                if (store.debugForceDay) it.withHour(12) else it
            },
            nowInstant = now,
            autoTime = Settings.Global.getInt(cr, Settings.Global.AUTO_TIME, 1) == 1,
            autoTimeZone = Settings.Global.getInt(cr, Settings.Global.AUTO_TIME_ZONE, 1) == 1,
            unlockUntil = store.unlockUntil,
            protection = store.protection,
            extraAllowed = extra,
            settingsPassUntil = store.settingsPassUntil,
            adminActive = isAdminActive(ctx),
            setupDone = store.setupDone,
            forceNight = store.debugForceNight,
            callAlert = callAlert,
            lend = store.lend,
            wakeActive = store.wakeSession != null,
            usageAccessMissing = !A11ySwitch.hasUsageAccess(ctx),
            overlayAccessMissing = !A11ySwitch.canWrite(ctx) && !A11ySwitch.canCover(ctx),
        )
    }

    fun isAdminActive(ctx: Context): Boolean =
        ctx.getSystemService(DevicePolicyManager::class.java).isAdminActive(AdminReceiver.component(ctx))
}
