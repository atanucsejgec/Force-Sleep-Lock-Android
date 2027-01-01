package com.forcesleep.data

import android.content.Context
import com.forcesleep.core.CallRecord
import com.forcesleep.core.Protection
import com.forcesleep.core.TrustedNumber
import com.forcesleep.core.OwnParagraph
import com.forcesleep.core.ReadingList
import com.forcesleep.core.WakeAlarms
import com.forcesleep.core.WakeConfig
import com.forcesleep.core.WakeSession
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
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

    /** Payment mode: protection is switched off until this moment. */
    var paymentUntil: Instant?
        get() = instant(K_PAY)
        set(v) = putInstant(K_PAY, v)

    /** The payment app that already had its automatic pause since it was opened. */
    var pausedFor: String?
        get() = prefs.getString(K_PAUSED_FOR, null)
        set(v) = prefs.edit().putString(K_PAUSED_FOR, v).apply()

    var setupDone: Boolean
        get() = prefs.getBoolean(K_SETUP, false)
        set(v) = prefs.edit().putBoolean(K_SETUP, v).apply()

    /** Debug builds only: pretend it is block time, and shorten the unlock timings. */
    var debugForceNight: Boolean
        get() = com.forcesleep.BuildConfig.DEBUG && prefs.getBoolean(K_DBG_NIGHT, false)
        set(v) = prefs.edit().putBoolean(K_DBG_NIGHT, v).apply()

    var debugForceDay: Boolean
        get() = com.forcesleep.BuildConfig.DEBUG && prefs.getBoolean(K_DBG_DAY, false)
        set(v) = prefs.edit().putBoolean(K_DBG_DAY, v).apply()

    var debugShortTimers: Boolean
        get() = com.forcesleep.BuildConfig.DEBUG && prefs.getBoolean(K_DBG_SHORT, false)
        set(v) = prefs.edit().putBoolean(K_DBG_SHORT, v).apply()

    /** Local date-times of completed emergency unlocks, oldest first. */
    val unlockLog: List<LocalDateTime>
        get() = prefs.getString(K_LOG, "")!!.split(',').filter { it.isNotBlank() }
            .map { LocalDateTime.ofInstant(Instant.ofEpochMilli(it.toLong()), ZoneId.systemDefault()) }

    fun addUnlock(at: LocalDateTime) {
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val old = prefs.getString(K_LOG, "")!!
        prefs.edit().putString(K_LOG, if (old.isEmpty()) "$ms" else "$old,$ms").apply()
    }

    fun debugClearUnlocks() {
        if (com.forcesleep.BuildConfig.DEBUG) prefs.edit().remove(K_LOG).remove(K_UNLOCK).apply()
    }

    /** Recent outgoing calls (newest last, max 30): "number|endedMs|rangMs|answered". */
    val callRecords: List<CallRecord>
        get() = prefs.getString(K_CALLS, "")!!.split(';').filter { it.isNotBlank() }.mapNotNull {
            val f = it.split('|')
            if (f.size != 4) null else CallRecord(
                f[0], Instant.ofEpochMilli(f[1].toLong()), java.time.Duration.ofMillis(f[2].toLong()), f[3] == "1")
        }

    fun addCallRecord(r: CallRecord) {
        val entry = "${r.number.replace("|", "").replace(";", "")}|${r.endedAt.toEpochMilli()}|${r.rang.toMillis()}|${if (r.answered) 1 else 0}"
        val list = (prefs.getString(K_CALLS, "")!!.split(';').filter { it.isNotBlank() } + entry).takeLast(30)
        prefs.edit().putString(K_CALLS, list.joinToString(";")).apply()
    }

    /** Owner-added call-unlock contacts ("digits|addedMs;..."). */
    val trustedNumbers: List<TrustedNumber>
        get() = prefs.getString(K_TRUSTED, "")!!.split(';').filter { it.isNotBlank() }.mapNotNull {
            val f = it.split('|')
            if (f.size != 2) null else TrustedNumber(f[0], Instant.ofEpochMilli(f[1].toLong()))
        }

    /** Adds [digits] (already normalized) starting its 24 h wait; returns false if already present. */
    fun addTrusted(digits: String, at: Instant): Boolean {
        val list = trustedNumbers
        if (list.any { it.digits == digits }) return false
        saveTrusted(list + TrustedNumber(digits, at))
        return true
    }

    /** Removing is immediate — it only makes unlocking harder. */
    fun removeTrusted(digits: String) = saveTrusted(trustedNumbers.filter { it.digits != digits })

    private fun saveTrusted(list: List<TrustedNumber>) =
        prefs.edit().putString(K_TRUSTED, list.joinToString(";") { "${it.digits}|${it.addedAt.toEpochMilli()}" }).apply()

    var lastCallUnlockAt: Instant?
        get() = instant(K_CALL_UNLOCK)
        set(v) = putInstant(K_CALL_UNLOCK, v)

    /** Local date-times of call unlocks, oldest first. */
    val callUnlockLog: List<LocalDateTime>
        get() = prefs.getString(K_CALL_LOG, "")!!.split(',').filter { it.isNotBlank() }
            .map { LocalDateTime.ofInstant(Instant.ofEpochMilli(it.toLong()), ZoneId.systemDefault()) }

    fun addCallUnlock(at: Instant) {
        val old = prefs.getString(K_CALL_LOG, "")!!
        val ms = at.toEpochMilli()
        prefs.edit().putString(K_CALL_LOG, if (old.isEmpty()) "$ms" else "$old,$ms").apply()
    }

    /** Lend mode: the app/chat the phone is locked to while lent. */
    var lend: com.forcesleep.core.LendTarget?
        get() = com.forcesleep.core.LendTarget.decode(prefs.getString("lend", null))
        set(v) = prefs.edit().putString("lend", v?.encode()).apply()

    /** Lend mode is waiting for the owner to tap "Lock here". */
    var lendArmed: Boolean
        get() = prefs.getBoolean("lend_armed", false)
        set(v) = prefs.edit().putBoolean("lend_armed", v).apply()

    /** The wake-up alarms as the owner set them. */
    var wakeAlarms: WakeAlarms
        get() = prefs.getString("wake_alarms", null)?.let(WakeAlarms::decode) ?: singleAlarm()
        set(v) = prefs.edit().putString("wake_alarms", v.encode()).apply()

    /** Up to version 1.3.0 there was one alarm, saved in three values. */
    private fun singleAlarm(): WakeAlarms =
        if (!prefs.contains("wake_minutes")) WakeAlarms()
        else WakeAlarms(listOf(WakeConfig(
            prefs.getBoolean("wake_on", false),
            LocalTime.ofSecondOfDay(prefs.getInt("wake_minutes", 6 * 60) * 60L),
            WakeAlarms.days(prefs.getString("wake_days", "")!!),
        )))

    /** The alarm that is ringing or being read right now. */
    var wakeSession: WakeSession?
        get() = WakeSession.decode(prefs.getString("wake_session", null))
        set(v) = prefs.edit().putString("wake_session", v?.encode()).apply()

    /** What the alarm asks to read. Own paragraphs are one line each ([OwnParagraph.clean]). */
    var reading: ReadingList
        get() = ReadingList(
            prefs.getString("wake_own", "")!!.split('\n').filter { it.isNotEmpty() },
            prefs.getInt("wake_paragraph", -1),
            prefs.getString("wake_pick", null),
        )
        set(v) = prefs.edit()
            .putString("wake_own", v.own.joinToString("\n"))
            .putInt("wake_paragraph", v.last)
            .putString("wake_pick", v.pick)
            .apply()

    /** Alarm volume to put back once the alarm is silent. */
    var wakeOldVolume: Int?
        get() = if (prefs.contains("wake_volume")) prefs.getInt("wake_volume", 0) else null
        set(v) = prefs.edit().run { if (v == null) remove("wake_volume") else putInt("wake_volume", v) }.apply()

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
        const val K_PAY = "payment_until"
        const val K_PAUSED_FOR = "paused_for"
        const val K_LOG = "unlock_log"
        const val K_CALLS = "call_records"
        const val K_TRUSTED = "trusted_numbers"
        const val K_CALL_UNLOCK = "last_call_unlock"
        const val K_CALL_LOG = "call_unlock_log"
        const val K_DBG_NIGHT = "debug_force_night"
        const val K_DBG_DAY = "debug_force_day"
        const val K_DBG_SHORT = "debug_short_timers"
    }
}

/** Emergency-unlock timings; debug builds can shorten them to 30 s for testing. */
val Store.unlockWait: java.time.Duration
    get() = if (debugShortTimers) java.time.Duration.ofSeconds(30) else com.forcesleep.core.UnlockQuota.WAIT

val Store.unlockLength: java.time.Duration
    get() = if (debugShortTimers) java.time.Duration.ofSeconds(30) else com.forcesleep.core.UnlockQuota.UNLOCK

val Store.wakeReadTime: java.time.Duration
    get() = if (debugShortTimers) java.time.Duration.ofSeconds(30) else com.forcesleep.core.WakeRules.READ_TIME
