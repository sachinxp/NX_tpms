package com.example.treel_tpms.alarm

import android.content.Context
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Thin Text-To-Speech wrapper used to announce tyre status (e.g. "All tyres are
 * healthy") once readings are in. Initialisation is async, so announcements made
 * before the engine is ready are queued.
 */
@Singleton
class SpeechAnnouncer @Inject constructor(
    @ApplicationContext context: Context
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var ready = false
    private var pending: String? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            runCatching { tts?.language = Locale.getDefault() }
            ready = true
            pending?.let { speakNow(it) }
            pending = null
        }
    }

    fun announce(text: String) {
        if (ready) speakNow(text) else pending = text
    }

    private fun speakNow(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nx_tpms_status")
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
