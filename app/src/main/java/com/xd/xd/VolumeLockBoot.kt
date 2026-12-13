package com.xd.xd

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class VolumeLockBoot : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!VolumeLock.isEnabled(context)) return
        val service = Intent(context, OverlayService::class.java)
            .putExtra(OverlayContract.EXTRA_MODE, OverlayContract.MODE_VOLUME_LOCK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(service)
        } else {
            context.startService(service)
        }
    }
}
