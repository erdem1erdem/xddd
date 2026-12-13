package com.xd.xd

import android.content.Intent

object OverlayContract {
    const val EXTRA_MODE = "mode"
    const val EXTRA_VIDEO = "video"
    const val EXTRA_AUDIO = "audio"
    const val EXTRA_IMAGE = "image"
    const val EXTRA_FALLBACK = "fallback"
    const val EXTRA_OWN_DONE = "own_done"
    const val EXTRA_DURATION = "duration"
    const val EXTRA_VIDEO_SEC = "video_sec"
    const val EXTRA_AUDIO_SEC = "audio_sec"
    const val EXTRA_IMAGE_SEC = "image_sec"
    const val LOG_TAG = "XD_OVERLAY"
    const val ACTION_PLAY = "com.xd.xd.PLAY_OVERLAY"

    const val MODE_VIDEO = "video"
    const val MODE_AUDIO = "audio"
    const val MODE_IMAGE = "image"
    const val MODE_BOTH = "both"
    const val MODE_VOLUME_LOCK = "volume_lock"

    fun copyExtras(from: Intent, to: Intent): Intent {
        listOf(
            EXTRA_MODE, EXTRA_VIDEO, EXTRA_AUDIO, EXTRA_IMAGE
        ).forEach { key ->
            from.getStringExtra(key)?.let { to.putExtra(key, it) }
        }
        listOf(
            EXTRA_DURATION, EXTRA_VIDEO_SEC, EXTRA_AUDIO_SEC, EXTRA_IMAGE_SEC
        ).forEach { key ->
            if (from.hasExtra(key)) {
                to.putExtra(key, from.getIntExtra(key, 0))
            }
        }
        if (from.hasExtra(EXTRA_FALLBACK)) {
            to.putExtra(EXTRA_FALLBACK, from.getBooleanExtra(EXTRA_FALLBACK, false))
        }
        if (from.hasExtra(EXTRA_OWN_DONE)) {
            to.putExtra(EXTRA_OWN_DONE, from.getBooleanExtra(EXTRA_OWN_DONE, true))
        }
        return to
    }

    fun intExtra(intent: Intent?, key: String, fallback: Int = 0): Int {
        if (intent == null) return fallback
        return if (intent.hasExtra(key)) intent.getIntExtra(key, fallback) else fallback
    }
}
