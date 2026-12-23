package com.forcesleep.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import com.forcesleep.data.Store

/** The phone's alarm sound at full volume, looping, with vibration. */
class WakeSound(private val ctx: Context, private val store: Store) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attrs).setOnAudioFocusChangeListener { }.build()
    private var player: MediaPlayer? = null
    private var beeper: ToneGenerator? = null
    private var on = false

    /** Call repeatedly while ringing: also undoes turning the volume down. */
    fun ring() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val volume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        if (!on && store.wakeOldVolume == null) store.wakeOldVolume = volume
        if (volume < max) setVolume(max)
        if (on) return
        on = true
        runCatching { audio.requestAudioFocus(focus) }
        player = candidates().firstNotNullOfOrNull { open(it) }
        if (player == null) beeper = runCatching {
            ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME)
                .apply { startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD) }
        }.getOrNull()
        @Suppress("DEPRECATION")
        ctx.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0), attrs)
    }

    fun silence() {
        if (on) {
            on = false
            player?.let { p -> runCatching { p.stop() }; p.release() }
            player = null
            beeper?.release()
            beeper = null
            ctx.getSystemService(Vibrator::class.java)?.cancel()
            runCatching { audio.abandonAudioFocusRequest(focus) }
        }
        store.wakeOldVolume?.let { setVolume(it); store.wakeOldVolume = null }
    }

    private fun setVolume(v: Int) {
        // Refused in some Do Not Disturb modes; the alarm then rings at the volume it has.
        runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, v, 0) }
    }

    private fun candidates(): List<Uri> = listOfNotNull(
        RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_ALARM),
        Settings.System.DEFAULT_ALARM_ALERT_URI,
        RingtoneManager.getValidRingtoneUri(ctx),
        Settings.System.DEFAULT_RINGTONE_URI,
    )

    private fun open(uri: Uri): MediaPlayer? {
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(attrs)
            p.setDataSource(ctx, uri)
            p.isLooping = true
            p.prepare()
            p.start()
            p
        } catch (e: Exception) { // a deleted or unreadable sound must not leave the owner asleep
            Log.w(GuardService.TAG, "alarm sound $uri failed: $e")
            p.release()
            null
        }
    }
}
