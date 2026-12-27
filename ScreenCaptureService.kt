package com.agent.trader.capture

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import androidx.core.content.IntentCompat
import com.agent.trader.overlay.FloatingAgentService

class ScreenCaptureService : Service() {
    companion object {
        var instance: ScreenCaptureService? = null
            private set
    }
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var latest: Image? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val data = intent?.let { IntentCompat.getParcelableExtra(it, "data", Intent::class.java) }
        if (intent == null || data == null) { stopSelf(); return START_NOT_STICKY }
        if (projection != null) return START_NOT_STICKY
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("capture", "Screen capture", NotificationManager.IMPORTANCE_LOW))
        val note = Notification.Builder(this, "capture").setContentTitle("Screen capture is on")
            .setSmallIcon(android.R.drawable.ic_menu_view).build()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(1, note)

        val handler = Handler(Looper.getMainLooper())
        val mp = getSystemService(MediaProjectionManager::class.java)
            .getMediaProjection(intent.getIntExtra("code", Activity.RESULT_CANCELED), data)
        if (mp == null) { stopSelf(); return START_NOT_STICKY }
        projection = mp
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, handler)
        // Portrait or landscape is fixed when capture starts.
        val m = resources.displayMetrics
        val r = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({
            it.acquireLatestImage()?.let { img -> latest?.close(); latest = img }
        }, handler)
        reader = r
        display = mp.createVirtualDisplay("chart", m.widthPixels, m.heightPixels, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler)
        instance = this
        startService(Intent(this as Context, FloatingAgentService::class.java))
        return START_NOT_STICKY
    }

    /** Main thread only. Returns a downscaled copy of the newest frame. */
    fun grab(): Bitmap? {
        val img = latest ?: return null
        val p = img.planes[0]
        p.buffer.rewind()
        val full = Bitmap.createBitmap(p.rowStride / p.pixelStride, img.height, Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(p.buffer)
        val crop = Bitmap.createBitmap(full, 0, 0, img.width, img.height)
        val scale = minOf(1f, 1600f / maxOf(img.width, img.height))
        return Bitmap.createScaledBitmap(crop, (img.width * scale).toInt(), (img.height * scale).toInt(), true)
    }

    override fun onDestroy() {
        instance = null
        stopService(Intent(this, FloatingAgentService::class.java))
        reader?.setOnImageAvailableListener(null, null)
        display?.release()
        latest?.close()
        reader?.close()
        projection?.stop()
        super.onDestroy()
    }
}
