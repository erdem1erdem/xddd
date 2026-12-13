package com.xd.xd

import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.TextureView
import android.view.WindowManager
import android.window.OnBackInvokedDispatcher
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.concurrent.thread

class OverlayActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var playback: OverlayPlayback? = null
    private var audioPlayback: AudioPlayback? = null
    private var imageBitmap: Bitmap? = null
    private var jobs = 0
    private var ownDone = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { }
        }
        ownDone = intent.getBooleanExtra(OverlayContract.EXTRA_OWN_DONE, true)
        val video = intent.getStringExtra(OverlayContract.EXTRA_VIDEO).orEmpty()
        val audio = intent.getStringExtra(OverlayContract.EXTRA_AUDIO).orEmpty()
        val image = intent.getStringExtra(OverlayContract.EXTRA_IMAGE).orEmpty()
        val fallbackDur = OverlayContract.intExtra(intent, OverlayContract.EXTRA_DURATION)
        val videoSec = OverlayContract.intExtra(intent, OverlayContract.EXTRA_VIDEO_SEC, fallbackDur)
        val audioSec = OverlayContract.intExtra(intent, OverlayContract.EXTRA_AUDIO_SEC, fallbackDur)
        val imageSec = OverlayContract.intExtra(intent, OverlayContract.EXTRA_IMAGE_SEC, fallbackDur)
        if (video.isBlank() && audio.isBlank() && image.isBlank()) {
            Log.e(OverlayContract.LOG_TAG, "VIDEO_ERROR missing source")
            finishAndRemove()
            return
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(
                if (image.isNotBlank() && video.isBlank()) 0x00000000 else 0xFF000000.toInt()
            )
        }
        setContentView(root)
        if (video.isNotBlank()) {
            beginJob()
            playVideo(root, video, videoSec)
        }
        if (audio.isNotBlank()) {
            beginJob()
            audioPlayback = AudioPlayback(this, audio, audioSec) { endJob() }.also { it.start() }
        }
        if (image.isNotBlank()) {
            beginJob()
            showImage(root, image, if (imageSec > 0) imageSec else 10)
        }
    }

    private fun playVideo(root: FrameLayout, video: String, durationSec: Int) {
        val texture = TextureView(this)
        root.addView(
            texture,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        playback = OverlayPlayback(this, texture, video, durationSec) { endJob() }.also { it.start() }
    }

    private fun showImage(root: FrameLayout, source: String, durationSec: Int) {
        thread(name = "xd-image-act") {
            val bmp = try {
                ImageLoader.decode(source)
            } catch (e: Exception) {
                Log.e(OverlayContract.LOG_TAG, "IMAGE_ERROR ${e.message}")
                null
            }
            handler.post {
                if (bmp == null) {
                    Log.e(OverlayContract.LOG_TAG, "IMAGE_ERROR decode")
                    endJob()
                    return@post
                }
                imageBitmap = bmp
                val view = ImageView(this).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                }
                root.addView(
                    view,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
                Log.i(OverlayContract.LOG_TAG, "IMAGE_START")
                handler.postDelayed({
                    Log.i(OverlayContract.LOG_TAG, "IMAGE_DONE")
                    endJob()
                }, durationSec * 1000L)
            }
        }
    }

    private fun beginJob() {
        jobs++
    }

    private fun endJob() {
        jobs--
        if (jobs <= 0) {
            if (ownDone) {
                Log.i(OverlayContract.LOG_TAG, "OVERLAY_DONE")
            }
            finishAndRemove()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        playback?.release()
        playback = null
        audioPlayback?.release()
        audioPlayback = null
        imageBitmap?.recycle()
        imageBitmap = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Süre bitene kadar kapatma.
    }

    private fun finishAndRemove() {
        playback?.release()
        playback = null
        audioPlayback?.release()
        audioPlayback = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            finishAndRemoveTask()
        } else {
            finish()
        }
    }
}
