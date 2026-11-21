package com.forcesleep.data

import android.content.Context
import com.forcesleep.core.Protection
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class Store(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("force_sleep", Context.MODE_PRIVATE)

    var protection: Protection
        get() = when (prefs.getString(K_PROT, "on")) {
            "off" -> Protection.Off
            "pending" -> Protection.DisablePending(Instant.ofEpochMilli(prefs.getLong(K_PROT_AT, 0)))
            else -> Protection.On
        }
        set(v) {
            val e = prefs.edit()
            when (v) {
                Protection.On -> e.putString(K_PROT, "on")
                Protection.Off -> e.putString(K_PROT, "off")
                is Protection.DisablePending -> e.putString(K_PROT, "pending").putLong(K_PROT_AT, v.requestedAt.toEpochMilli())
            }
            e.apply()
        }

    var unlockUntil: Instant?
        get() = instant(K_UNLOCK)
        set(v) = putInstant(K_UNLOCK, v)

    var settingsPassUntil: Instant?
        get() = instant(K_PASS)
        set(v) = putInstant(K_PASS, v)

    var setupDone: Boolean
        get() = prefs.getBoolean(K_SETUP, false)
        set(v) = prefs.edit().putBoolean(K_SETUP, v).apply()

    /** Local date-times of completed emergency unlocks, oldest first. */
    val unlockLog: List<LocalDateTime>
        get() = prefs.getString(K_LOG, "")!!.split(',').filter { it.isNotBlank() }
            .map { LocalDateTime.ofInstant(Instant.ofEpochMilli(it.toLong()), ZoneId.systemDefault()) }

    fun addUnlock(at: LocalDateTime) {
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val old = prefs.getString(K_LOG, "")!!
        prefs.edit().putString(K_LOG, if (old.isEmpty()) "$ms" else "$old,$ms").apply()
    }

    private fun instant(k: String): Instant? =
        if (prefs.contains(k)) Instant.ofEpochMilli(prefs.getLong(k, 0)) else null

    private fun putInstant(k: String, v: Instant?) {
        val e = prefs.edit()
        if (v == null) e.remove(k) else e.putLong(k, v.toEpochMilli())
        e.apply()
    }

    private companion object {
        const val K_PROT = "protection"
        const val K_PROT_AT = "protection_at"
        const val K_UNLOCK = "unlock_until"
        const val K_PASS = "settings_pass_until"
        const val K_SETUP = "setup_done"
        const val K_LOG = "unlock_log"
    }
}
