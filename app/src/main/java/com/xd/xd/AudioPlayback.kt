package com.xd.xd

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log

class AudioPlayback(
    private val context: Context,
    private val source: String,
    private val durationSec: Int,
    private val onEnded: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var released = false
    private var ended = false

    fun start() {
        if (source.isBlank()) {
            Log.e(OverlayContract.LOG_TAG, "AUDIO_ERROR empty source")
            emitEnd()
            return
        }
        focusRequest = MediaSources.requestFocus(context)
        val mp = MediaPlayer()
        player = mp
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        mp.setVolume(1f, 1f)
        mp.setWakeMode(context, android.os.PowerManager.PARTIAL_WAKE_LOCK)
        mp.isLooping = durationSec > 0
        mp.setOnPreparedListener {
            if (released) return@setOnPreparedListener
            Log.i(OverlayContract.LOG_TAG, "AUDIO_START")
            try {
                mp.start()
            } catch (e: Exception) {
                Log.e(OverlayContract.LOG_TAG, "AUDIO_ERROR start ${e.message}")
                emitEnd()
                return@setOnPreparedListener
            }
            if (durationSec > 0) {
                handler.postDelayed({
                    Log.i(OverlayContract.LOG_TAG, "AUDIO_DONE")
                    emitEnd()
                }, durationSec * 1000L)
            }
        }
        mp.setOnCompletionListener {
            if (durationSec > 0) return@setOnCompletionListener
            Log.i(OverlayContract.LOG_TAG, "AUDIO_DONE")
            emitEnd()
        }
        mp.setOnErrorListener { _, what, extra ->
            Log.e(OverlayContract.LOG_TAG, "AUDIO_ERROR what=$what extra=$extra")
            emitEnd()
            true
        }
        try {
            MediaSources.setDataSource(context, mp, source)
            mp.prepareAsync()
        } catch (e: Exception) {
            Log.e(OverlayContract.LOG_TAG, "AUDIO_ERROR ${e.message}")
            emitEnd()
        }
    }

    fun release() {
        if (released) return
        released = true
        handler.removeCallbacksAndMessages(null)
        MediaSources.abandonFocus(context, focusRequest)
        focusRequest = null
        try {
            player?.reset()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }

    private fun emitEnd() {
        if (ended) return
        ended = true
        onEnded()
    }
}
