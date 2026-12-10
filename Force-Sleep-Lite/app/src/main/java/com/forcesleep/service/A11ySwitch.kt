package com.forcesleep.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Turns our accessibility service on/off. Needs WRITE_SECURE_SETTINGS, granted once over adb:
 *   adb shell pm grant com.forcesleep.lite android.permission.WRITE_SECURE_SETTINGS
 */
object A11ySwitch {
    fun canWrite(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun me(ctx: Context) = ComponentName(ctx, GuardService::class.java).flattenToString()

    private fun current(ctx: Context): List<String> =
        (Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').filter { it.isNotBlank() }

    fun enable(ctx: Context): Boolean {
        if (!canWrite(ctx)) return false
        val list = current(ctx)
        if (list.none { it.equals(me(ctx), ignoreCase = true) }) {
            Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                (list + me(ctx)).joinToString(":"))
        }
        Settings.Secure.putInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        return true
    }

    fun disable(ctx: Context): Boolean {
        if (!canWrite(ctx)) return false
        val rest = current(ctx).filterNot { it.equals(me(ctx), ignoreCase = true) }
        Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, rest.joinToString(":"))
        return true
    }
}
