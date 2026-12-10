package com.forcesleep.service

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.provider.MediaStore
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
            addAll(runtimeApps(ctx))
        }
        return PolicyContext(
            now = LocalDateTime.ofInstant(now, ZoneId.systemDefault()),
            nowInstant = now,
            autoTime = Settings.Global.getInt(cr, Settings.Global.AUTO_TIME, 1) == 1,
            autoTimeZone = Settings.Global.getInt(cr, Settings.Global.AUTO_TIME_ZONE, 1) == 1,
            unlockUntil = store.unlockUntil,
            protection = store.protection,
            extraAllowed = extra,
            settingsPassUntil = store.settingsPassUntil,
            adminActive = isAdminActive(ctx),
            setupDone = store.setupDone,
            callAlert = callAlert,
        )
    }

    private var cached: Set<String>? = null

    /** This phone's home screen, camera and clock apps (Infinix/Tecno/Samsung/Google all differ). */
    private fun runtimeApps(ctx: Context): Set<String> = cached ?: buildSet {
        val pm = ctx.packageManager
        listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SET_ALARM),
        ).forEach { i ->
            pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                ?.takeIf { it != "android" }?.let { add(it) }
        }
    }.also { cached = it }

    fun isAdminActive(ctx: Context): Boolean =
        ctx.getSystemService(DevicePolicyManager::class.java).isAdminActive(AdminReceiver.component(ctx))
}
