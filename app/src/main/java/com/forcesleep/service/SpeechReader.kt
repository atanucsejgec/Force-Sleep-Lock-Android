package com.forcesleep.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.forcesleep.core.Transcript

/**
 * Live speech-to-text through the phone's recognizer (Google's). It stops at every pause, so it is
 * started again until [stop]. [onBroken] is called once if it can't work; it still keeps trying.
 */
class SpeechReader(private val ctx: Context, private val onText: (String) -> Unit, private val onBroken: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private val heard = Transcript()
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var language = 0
    private var onDevice = false
    private var errors = 0
    private var broken = false

    fun start() {
        if (running) return
        running = true
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            if (!offlineAvailable()) { reportBroken(); return }
            onDevice = true
        }
        listen()
    }

    fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
        release()
    }

    private fun release() {
        recognizer?.let { runCatching { it.destroy() } }
        recognizer = null
    }

    private fun offlineAvailable() = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)

    private fun listen() {
        if (!running) return
        val r = recognizer ?: (if (onDevice && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
            else SpeechRecognizer.createSpeechRecognizer(ctx)).also { recognizer = it; it.setRecognitionListener(Listener(it)) }
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGES[language])
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName))
    }

    private fun again(delayMs: Long, fresh: Boolean) {
        if (fresh) release()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ listen() }, delayMs)
    }

    private fun reportBroken() {
        if (broken) return
        broken = true
        onBroken()
    }

    /** [mine] tells late callbacks of an already replaced recognizer apart. */
    private inner class Listener(private val mine: SpeechRecognizer) : RecognitionListener {
        private fun best(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        private val current get() = running && recognizer === mine

        override fun onPartialResults(b: Bundle?) {
            val s = best(b)
            if (!current || s.isBlank()) return
            errors = 0
            heard.partial(s)
            onText(heard.text)
        }

        override fun onResults(b: Bundle?) {
            if (!current) return
            errors = 0
            heard.final(best(b))
            onText(heard.text)
            if (running) again(0, fresh = false)
        }

        override fun onError(error: Int) {
            if (!current) return
            heard.sessionEnded()
            Log.d(GuardService.TAG, "speech error $error (language ${LANGUAGES[language]}, on device $onDevice)")
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> again(100, fresh = false)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> reportBroken()
                else -> {
                    val badLanguage = error == ERROR_LANGUAGE_NOT_SUPPORTED || error == ERROR_LANGUAGE_UNAVAILABLE
                    if (badLanguage && language < LANGUAGES.lastIndex) {
                        language++
                        again(0, fresh = true) // at once: the owner is already reading
                        return
                    } else {
                        if (!onDevice && error in NETWORK && offlineAvailable()) onDevice = true
                        if (++errors >= MAX_ERRORS) reportBroken()
                    }
                    again(500, fresh = true)
                }
            }
        }

        override fun onReadyForSpeech(b: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(v: Float) {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(type: Int, b: Bundle?) {}
    }

    private companion object {
        val LANGUAGES = listOf("en-IN", "en-US")
        const val MAX_ERRORS = 3
        val NETWORK = setOf(SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER)
        // SpeechRecognizer.ERROR_LANGUAGE_*, Android 12+
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}
