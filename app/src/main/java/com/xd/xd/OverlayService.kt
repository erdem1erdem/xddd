package com.xd.xd

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.TextureView
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.concurrent.thread

class OverlayService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayRoot: FrameLayout? = null
    private var playback: OverlayPlayback? = null
    private var audioPlayback: AudioPlayback? = null
    private var imageBitmap: Bitmap? = null
    private var startedForeground = false
    private var jobs = 0
    private var finished = false
    private var volumeLocked = false
    private var volumeObserver: ContentObserver? = null
    private val volumeTick = object : Runnable {
        override fun run() {
            if (!volumeLocked) return
            VolumeLock.applyMax(this@OverlayService)
            handler.postDelayed(this, 200)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = intent?.getStringExtra(OverlayContract.EXTRA_MODE).orEmpty()
        if (mode == OverlayContract.MODE_VOLUME_LOCK || (intent == null && VolumeLock.isEnabled(this))) {
            enterForeground(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            startVolumeLock()
            return START_STICKY
        }
        enterForeground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        val video = intent?.getStringExtra(OverlayContract.EXTRA_VIDEO).orEmpty()
        val audio = intent?.getStringExtra(OverlayContract.EXTRA_AUDIO).orEmpty()
        val image = intent?.getStringExtra(OverlayContract.EXTRA_IMAGE).orEmpty()
        val fallbackDur = OverlayContract.intExtra(intent, OverlayContract.EXTRA_DURATION)
        val videoSec = OverlayContract.intExtra(intent, OverlayContract.EXTRA_VIDEO_SEC, fallbackDur)
        val audioSec = OverlayContract.intExtra(intent, OverlayContract.EXTRA_AUDIO_SEC, fallbackDur)
        val imageSec = OverlayContract.intExtra(intent, OverlayContract.EXTRA_IMAGE_SEC, fallbackDur)

        if (video.isBlank() && audio.isBlank() && image.isBlank()) {
            Log.e(OverlayContract.LOG_TAG, "VIDEO_ERROR missing source")
            finishAll()
            return START_NOT_STICKY
        }
        if (video.isNotBlank()) {
            if (!showVideo(video, videoSec)) {
                startFallback(intent, ownDone = true)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        if (audio.isNotBlank()) {
            beginJob()
            startAudio(audio, audioSec)
        }
        if (image.isNotBlank()) {
            beginJob()
            showImage(image, if (imageSec > 0) imageSec else 10)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        teardownAll()
        super.onDestroy()
    }

    private fun startVolumeLock() {
        VolumeLock.setEnabled(this, true)
        VolumeLock.applyMax(this)
        if (volumeLocked) return
        volumeLocked = true
        finished = false
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                if (volumeLocked) VolumeLock.applyMax(this@OverlayService)
            }
        }
        volumeObserver = observer
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        handler.removeCallbacks(volumeTick)
        handler.post(volumeTick)
        Log.i(OverlayContract.LOG_TAG, "VOLUME_LOCK_ON")
    }

    private fun beginJob() {
        jobs++
    }

    private fun endJob() {
        jobs--
        if (jobs <= 0) {
            Log.i(OverlayContract.LOG_TAG, "OVERLAY_DONE")
            finishAll()
        }
    }

    private fun showVideo(video: String, durationSec: Int): Boolean {
        val root = ensureOverlayWindow(opaque = true, consumeKeys = true) ?: return false
        val texture = TextureView(this)
        root.addView(
            texture,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        beginJob()
        playback = OverlayPlayback(this, texture, video, durationSec) {
            endJob()
        }.also { it.start() }
        return true
    }

    private fun startAudio(source: String, durationSec: Int) {
        audioPlayback = AudioPlayback(this, source, durationSec) {
            endJob()
        }.also { it.start() }
    }

    private fun showImage(source: String, durationSec: Int) {
        thread(name = "xd-image") {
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
                val root = ensureOverlayWindow(opaque = false, consumeKeys = false)
                if (root == null) {
                    startFallbackImage(source, durationSec)
                    handler.postDelayed({
                        Log.i(OverlayContract.LOG_TAG, "IMAGE_DONE")
                        endJob()
                    }, durationSec * 1000L)
                    return@post
                }
                val view = ImageView(this).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    adjustViewBounds = false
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

    private fun ensureOverlayWindow(opaque: Boolean, consumeKeys: Boolean): FrameLayout? {
        overlayRoot?.let { return it }
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }
        var flags = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (!consumeKeys) {
            flags = flags or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            flags,
            if (opaque) PixelFormat.OPAQUE else PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 0
        params.y = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(if (opaque) 0xFF000000.toInt() else 0x00000000)
            if (consumeKeys) {
                isFocusable = true
                isFocusableInTouchMode = true
                setOnKeyListener { _, keyCode, _ ->
                    keyCode == KeyEvent.KEYCODE_BACK
                }
            }
        }
        return try {
            wm.addView(root, params)
            overlayRoot = root
            if (consumeKeys) root.requestFocus()
            root
        } catch (e: Exception) {
            Log.i(OverlayContract.LOG_TAG, "overlay addView failed: ${e.message}")
            null
        }
    }

    private fun startFallback(src: Intent?, ownDone: Boolean) {
        val i = OverlayContract.copyExtras(
            src ?: Intent(),
            Intent(this, OverlayActivity::class.java)
        )
            .putExtra(OverlayContract.EXTRA_FALLBACK, true)
            .putExtra(OverlayContract.EXTRA_OWN_DONE, ownDone)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(i)
    }

    private fun startFallbackImage(image: String, imageSec: Int) {
        val i = Intent(this, OverlayActivity::class.java)
            .putExtra(OverlayContract.EXTRA_IMAGE, image)
            .putExtra(OverlayContract.EXTRA_IMAGE_SEC, imageSec)
            .putExtra(OverlayContract.EXTRA_FALLBACK, true)
            .putExtra(OverlayContract.EXTRA_OWN_DONE, false)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        startActivity(i)
    }

    private fun finishAll() {
        if (finished) return
        finished = true
        teardownAll()
        stopSelf()
    }

    private fun teardownAll() {
        volumeLocked = false
        handler.removeCallbacks(volumeTick)
        volumeObserver?.let {
            try {
                contentResolver.unregisterContentObserver(it)
            } catch (_: Exception) {
            }
        }
        volumeObserver = null
        handler.removeCallbacksAndMessages(null)
        playback?.release()
        playback = null
        audioPlayback?.release()
        audioPlayback = null
        overlayRoot?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
            }
        }
        overlayRoot = null
        imageBitmap?.recycle()
        imageBitmap = null
    }

    private fun enterForeground(type: Int) {
        if (startedForeground) return
        val channelId = "xd_ov"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                ".",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            nm.createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(" ")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(41, notification, type)
        } else {
            startForeground(41, notification)
        }
        startedForeground = true
    }
}
