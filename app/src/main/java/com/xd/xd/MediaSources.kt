package com.xd.xd

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import java.io.File

object MediaSources {
    fun setDataSource(context: Context, player: MediaPlayer, raw: String) {
        val src = raw.trim()
        when {
            src.startsWith("http://", true) || src.startsWith("https://", true) ->
                player.setDataSource(context, Uri.parse(src))
            src.startsWith("file://", true) || src.startsWith("content://", true) ->
                player.setDataSource(context, Uri.parse(src))
            else -> {
                val file = File(src)
                if (file.exists()) {
                    player.setDataSource(file.absolutePath)
                } else {
                    player.setDataSource(src)
                }
            }
        }
    }

    fun requestFocus(context: Context): AudioFocusRequest? {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                am.requestAudioFocus(req)
                req
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun abandonFocus(context: Context, request: AudioFocusRequest?) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                request?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }
}
