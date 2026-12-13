package com.xd.xd

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log

class OverlayTrampolineActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra(OverlayContract.EXTRA_MODE).orEmpty()
        val video = intent.getStringExtra(OverlayContract.EXTRA_VIDEO).orEmpty()
        val audio = intent.getStringExtra(OverlayContract.EXTRA_AUDIO).orEmpty()
        val image = intent.getStringExtra(OverlayContract.EXTRA_IMAGE).orEmpty()
        if (video.isBlank() && audio.isBlank() && image.isBlank() &&
            mode != OverlayContract.MODE_VOLUME_LOCK
        ) {
            Log.e(OverlayContract.LOG_TAG, "VIDEO_ERROR missing source")
            finish()
            return
        }
        val service = OverlayContract.copyExtras(intent, Intent(this, OverlayService::class.java))
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(service)
            } else {
                startService(service)
            }
        } catch (e: Exception) {
            Log.i(OverlayContract.LOG_TAG, "service start failed, fullscreen fallback")
            startActivity(
                OverlayContract.copyExtras(intent, Intent(this, OverlayActivity::class.java))
                    .putExtra(OverlayContract.EXTRA_FALLBACK, true)
            )
        }
        finish()
    }
}
