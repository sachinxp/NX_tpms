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

    fun playAlarmSound() {
        if (mediaPlayer?.isPlaying == true) return

        try {
            // Use a default system alarm or notification sound for now
            // In a real app, you might have a raw resource: R.raw.alarm_sound
            val alarmUri: Uri = Uri.parse("android.resource://" + context.packageName + "/raw/alarm_sound")
            
            mediaPlayer = MediaPlayer().apply {
                setDataSource(context, alarmUri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e("SoundPlayer", "Error playing alarm sound: ${e.message}")
            // Fallback to notification sound if raw resource fails
            playFallback()
        }
    }

    private fun playFallback() {
        try {
            val alarmUri = Settings.System.DEFAULT_ALARM_ALERT_URI
            if (alarmUri == null) {
                Log.e("SoundPlayer", "No system alarm alert URI available")
                return
            }
            mediaPlayer = MediaPlayer().apply {
                setDataSource(context, alarmUri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e("SoundPlayer", "Fallback sound also failed: ${e.message}")
        }
    }

    fun stopSound() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.stop()
            }
            it.release()
        }
        mediaPlayer = null
    }
}
