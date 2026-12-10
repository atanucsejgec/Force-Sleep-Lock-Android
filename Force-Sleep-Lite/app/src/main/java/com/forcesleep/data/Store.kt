package com.forcesleep.data

import android.content.Context
import com.forcesleep.core.PinAttempts
import com.forcesleep.core.Protection
import java.time.Instant

class Store(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("force_sleep_lite", Context.MODE_PRIVATE)

    var protection: Protection
        get() = when (prefs.getString("protection", "on")) {
            "off" -> Protection.Off
            "pending" -> Protection.DisablePending(Instant.ofEpochMilli(prefs.getLong("protection_at", 0)))
            else -> Protection.On
        }
        set(v) {
            val e = prefs.edit()
            when (v) {
                Protection.On -> e.putString("protection", "on")
                Protection.Off -> e.putString("protection", "off")
                is Protection.DisablePending -> e.putString("protection", "pending").putLong("protection_at", v.requestedAt.toEpochMilli())
            }
            e.apply()
        }

    var unlockUntil: Instant?
        get() = instant("unlock_until")
        set(v) = putInstant("unlock_until", v)

    var settingsPassUntil: Instant?
        get() = instant("settings_pass_until")
        set(v) = putInstant("settings_pass_until", v)

    var setupDone: Boolean
        get() = prefs.getBoolean("setup_done", false)
        set(v) = prefs.edit().putBoolean("setup_done", v).apply()

    var pinAttempts: PinAttempts
        get() = PinAttempts(prefs.getInt("pin_wrong", 0), instant("pin_locked_until"))
        set(v) { prefs.edit().putInt("pin_wrong", v.wrong).apply(); putInstant("pin_locked_until", v.lockedUntil) }

    /** Times the PIN unlocked the phone (epoch ms), newest last, max 20. */
    val pinLog: List<Instant>
        get() = prefs.getString("pin_log", "")!!.split(',').filter { it.isNotBlank() }.map { Instant.ofEpochMilli(it.toLong()) }

    fun addPinUnlock(at: Instant) {
        val list = (pinLog + at).takeLast(20)
        prefs.edit().putString("pin_log", list.joinToString(",") { it.toEpochMilli().toString() }).apply()
    }

    private fun instant(k: String): Instant? =
        if (prefs.contains(k)) Instant.ofEpochMilli(prefs.getLong(k, 0)) else null

    private fun putInstant(k: String, v: Instant?) {
        val e = prefs.edit()
        if (v == null) e.remove(k) else e.putLong(k, v.toEpochMilli())
        e.apply()
    }
}
