package com.xd.xd

import android.content.Context
import android.media.AudioManager
import android.os.Build

object VolumeLock {
    private const val PREFS = "xd_lock"
    private const val KEY = "on"

    private val streams = intArrayOf(
        AudioManager.STREAM_VOICE_CALL,
        AudioManager.STREAM_SYSTEM,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_ALARM,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_DTMF,
    )

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY, enabled)
            .apply()
    }

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY, false)
    }

    fun applyMax(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        for (stream in streams) {
            pin(am, stream)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            pin(am, AudioManager.STREAM_ACCESSIBILITY)
        }
    }

    private fun pin(am: AudioManager, stream: Int) {
        try {
            val max = am.getStreamMaxVolume(stream)
            if (max > 0 && am.getStreamVolume(stream) != max) {
                am.setStreamVolume(stream, max, 0)
            }
        } catch (_: Exception) {
        }
    }
}
