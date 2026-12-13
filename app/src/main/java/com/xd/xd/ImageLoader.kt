package com.xd.xd

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object ImageLoader {
    fun decode(source: String, maxSide: Int = 1920): Bitmap? {
        val src = source.trim()
        return if (src.startsWith("http://", true) || src.startsWith("https://", true)) {
            decodeUrl(src, maxSide)
        } else {
            val path = src.removePrefix("file://")
            decodeFile(path, maxSide)
        }
    }

    private fun decodeFile(path: String, maxSide: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun decodeUrl(url: String, maxSide: Int): Bitmap? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            instanceFollowRedirects = true
        }
        return try {
            conn.inputStream.use { input ->
                val bytes = input.readBytes()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        val longest = maxOf(width, height)
        if (longest <= 0) return 1
        while (longest / sample > maxSide) {
            sample *= 2
        }
        return sample
    }
}
