package com.xd.xd

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.TextureView

class OverlayPlayback(
    private val context: Context,
    private val textureView: TextureView,
    private val source: String,
    private val durationSec: Int = 0,
    private val onEnded: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var focusRequest: AudioFocusRequest? = null
    private var prepared = false
    private var surfaceReady = false
    private var released = false
    private var ended = false

    fun start() {
        if (source.isBlank()) {
            Log.e(OverlayContract.LOG_TAG, "VIDEO_ERROR empty source")
            emitEnd()
            return
        }
        focusRequest = MediaSources.requestFocus(context)
        val mp = MediaPlayer()
        player = mp
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
        )
        mp.setVolume(1f, 1f)
        mp.setWakeMode(context, android.os.PowerManager.PARTIAL_WAKE_LOCK)
        mp.setOnPreparedListener {
            if (released) return@setOnPreparedListener
            prepared = true
            maybeStart()
        }
        mp.setOnCompletionListener {
            Log.i(OverlayContract.LOG_TAG, "VIDEO_DONE")
            emitEnd()
        }
        mp.setOnErrorListener { _, what, extra ->
            Log.e(OverlayContract.LOG_TAG, "VIDEO_ERROR what=$what extra=$extra")
            emitEnd()
            true
        }
        try {
            MediaSources.setDataSource(context, mp, source)
        } catch (e: Exception) {
            Log.e(OverlayContract.LOG_TAG, "VIDEO_ERROR ${e.message}")
            emitEnd()
            return
        }
        bindTexture()
        mp.prepareAsync()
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
        surface?.release()
        surface = null
    }

    private fun bindTexture() {
        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                attachSurface(st)
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                surfaceReady = false
                try {
                    player?.setSurface(null)
                } catch (_: Exception) {
                }
                surface?.release()
                surface = null
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
        }
        textureView.surfaceTexture?.let { attachSurface(it) }
    }

    private fun attachSurface(st: SurfaceTexture) {
        if (released) return
        surface?.release()
        val s = Surface(st)
        surface = s
        try {
            player?.setSurface(s)
        } catch (e: Exception) {
            Log.e(OverlayContract.LOG_TAG, "VIDEO_ERROR surface ${e.message}")
            emitEnd()
            return
        }
        surfaceReady = true
        maybeStart()
    }

    private fun maybeStart() {
        val mp = player ?: return
        if (!prepared || !surfaceReady || released) return
        Log.i(OverlayContract.LOG_TAG, "VIDEO_START")
        try {
            mp.start()
        } catch (e: Exception) {
            Log.e(OverlayContract.LOG_TAG, "VIDEO_ERROR start ${e.message}")
            emitEnd()
            return
        }
        if (durationSec > 0) {
            handler.postDelayed({
                Log.i(OverlayContract.LOG_TAG, "VIDEO_DONE")
                emitEnd()
            }, durationSec * 1000L)
        }
    }

    private fun emitEnd() {
        if (ended) return
        ended = true
        onEnded()
    }
}
