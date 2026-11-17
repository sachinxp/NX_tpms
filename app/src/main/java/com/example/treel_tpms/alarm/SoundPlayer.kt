package com.example.treel_tpms.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.Settings
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SoundPlayer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var mediaPlayer: MediaPlayer? = null

    /** All MediaPlayer calls are guarded: a player in an error state throws IllegalStateException,
     *  which used to take the whole app down (e.g. when stopping the sound after a snooze). */
    private fun isActive(): Boolean {
        val p = mediaPlayer ?: return false
        return runCatching { p.isPlaying }.getOrDefault(false)
    }

    fun playAlarmSound() {
        if (isActive()) return
        if (mediaPlayer != null) stopSound()      // stale/errored player: drop it and start fresh

        val own = Uri.parse("android.resource://" + context.packageName + "/raw/alarm_sound")
        if (!start(own)) {
            Log.w("SoundPlayer", "alarm_sound resource failed, using system alarm sound")
            Settings.System.DEFAULT_ALARM_ALERT_URI?.let { start(it) }
        }
    }

    private fun start(uri: Uri): Boolean {
        var p: MediaPlayer? = null
        return try {
            p = MediaPlayer().apply {
                setDataSource(context, uri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (mediaPlayer === mp) mediaPlayer = null
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = p
            true
        } catch (e: Exception) {
            Log.e("SoundPlayer", "Cannot play $uri: ${e.message}")
            runCatching { p?.release() }
            false
        }
    }

    fun stopSound() {
        val p = mediaPlayer
        mediaPlayer = null
        if (p == null) return
        runCatching { if (p.isPlaying) p.stop() }
        runCatching { p.release() }
    }
}
