package com.forcesleep.service

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import com.forcesleep.core.CallRecord
import com.forcesleep.core.CallUnlock
import com.forcesleep.core.Schedule
import com.forcesleep.data.Store
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Watches phone calls. When an outgoing call ends, reads it from the call log and records it;
 * if the call-unlock rule is met during block hours, unlocks the phone for 30 minutes.
 */
class CallWatcher(private val ctx: Context, private val store: Store, private val onUnlock: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val tm = ctx.getSystemService(TelephonyManager::class.java)
    private var offhookAt: Long? = null
    private var callback: Any? = null

    fun start() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) = onState(state)
                }
                tm.registerTelephonyCallback(ctx.mainExecutor, cb)
                callback = cb
            } else {
                @Suppress("DEPRECATION")
                val l = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) = onState(state)
                }
                @Suppress("DEPRECATION")
                tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
                callback = l
            }
        } catch (e: SecurityException) {
            Log.w(GuardService.TAG, "no phone-state permission; call unlock disabled")
        }
    }

    fun stop() {
        val cb = callback ?: return
        if (Build.VERSION.SDK_INT >= 31 && cb is TelephonyCallback) tm.unregisterTelephonyCallback(cb)
        else @Suppress("DEPRECATION") tm.listen(cb as PhoneStateListener, PhoneStateListener.LISTEN_NONE)
        callback = null
    }

    private fun onState(state: Int) {
        when (state) {
            TelephonyManager.CALL_STATE_OFFHOOK -> if (offhookAt == null) offhookAt = System.currentTimeMillis()
            TelephonyManager.CALL_STATE_IDLE -> {
                val start = offhookAt ?: return
                offhookAt = null
                val end = System.currentTimeMillis()
                // The call log row is written just after the call ends.
                handler.postDelayed({ recordCall(start, end) }, 2_000)
            }
        }
    }

    private fun recordCall(startMs: Long, endMs: Long) {
        val row = try {
            ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DURATION, CallLog.Calls.TYPE),
                "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DATE} >= ?",
                arrayOf(CallLog.Calls.OUTGOING_TYPE.toString(), (startMs - 10_000).toString()),
                "${CallLog.Calls.DATE} DESC",
            )?.use { c -> if (c.moveToFirst()) c.getString(0) to c.getLong(1) else null }
        } catch (e: SecurityException) {
            Log.w(GuardService.TAG, "no call-log permission; call unlock disabled"); null
        } ?: return

        val (number, talkSeconds) = row
        val rec = CallRecord(number ?: "", Instant.ofEpochMilli(endMs), Duration.ofMillis(endMs - startMs), talkSeconds > 0)
        store.addCallRecord(rec)
        Log.d(GuardService.TAG, "call recorded: trusted=${CallUnlock.isTrusted(rec.number)} answered=${rec.answered} rang=${rec.rang.seconds}s")
        checkUnlock()
    }

    fun since(): Instant {
        val start = Schedule.blockStartedAt(LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant()
        val last = store.lastCallUnlockAt
        return if (last != null && last.isAfter(start)) last else start
    }

    private fun checkUnlock() {
        val now = Instant.now()
        val night = store.debugForceNight || Schedule.isBlockTime(LocalDateTime.now())
        if (!night || !CallUnlock.earned(store.callRecords, since())) return
        store.lastCallUnlockAt = now
        store.addCallUnlock(now)
        val until = now.plus(CallUnlock.LENGTH)
        val current = store.unlockUntil
        if (current == null || current.isBefore(until)) store.unlockUntil = until
        Log.d(GuardService.TAG, "call unlock granted until $until")
        onUnlock()
    }
}
