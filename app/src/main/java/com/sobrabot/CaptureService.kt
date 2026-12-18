package com.sobrabot

import android.app.*
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private lateinit var handler: Handler
    private var previous: Bitmap? = null
    private var lastSavedAt = 0L
    private var savedCount = 0

    override fun onCreate() {
        super.onCreate()
        val thread = HandlerThread("SobraAutoScan").apply { start() }
        handler = Handler(thread.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = "sobra_capture"
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "SOBRA BOT Auto Scan", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, channel).setContentTitle("SOBRA BOT Auto Scan")
                .setContentText("اسکن خودکار صفحه فعال است").setSmallIcon(android.R.drawable.ic_menu_camera).build()
        else Notification.Builder(this).setContentTitle("SOBRA BOT Auto Scan")
            .setSmallIcon(android.R.drawable.ic_menu_camera).build()
        startForeground(43, notification)

        if (projection == null) {
            val code = intent?.getIntExtra("resultCode", 0) ?: 0
            @Suppress("DEPRECATION")
            val data = intent?.getParcelableExtra<Intent>("projectionData")
            if (data != null) {
                val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projection = mgr.getMediaProjection(code, data)
                startReader()
            }
        }
        return START_STICKY
    }

    private fun startReader() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        reader?.setOnImageAvailableListener({ r ->
            val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastSavedAt >= 350) {
                    val frame = imageToBitmap(image)
                    val small = Bitmap.createScaledBitmap(frame, 96, 160, true)
                    val changed = previous == null || difference(previous!!, small) > 0.035
                    if (changed) {
                        saveFrame(frame)
                        lastSavedAt = now
                        previous?.recycle()
                        previous = small
                    } else small.recycle()
                    frame.recycle()
                }
            } catch (_: Exception) { }
            finally { image.close() }
        }, handler)
        display = projection?.createVirtualDisplay(
            "SOBRA-BOT-auto-scan", w, h, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader?.surface, null, handler
        )
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val padded = Bitmap.createBitmap(image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(buffer)
        val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        padded.recycle()
        return cropped
    }

    private fun difference(a: Bitmap, b: Bitmap): Double {
        val w = b.width; val h = b.height
        val aa = Bitmap.createScaledBitmap(a, w, h, true)
        val pa = IntArray(w * h); val pb = IntArray(w * h)
        aa.getPixels(pa, 0, w, 0, 0, w, h); b.getPixels(pb, 0, w, 0, 0, w, h)
        var changed = 0
        for (i in pa.indices) {
            val dr = abs(((pa[i] shr 16) and 255) - ((pb[i] shr 16) and 255))
            val dg = abs(((pa[i] shr 8) and 255) - ((pb[i] shr 8) and 255))
            val db = abs((pa[i] and 255) - (pb[i] and 255))
            if (dr + dg + db > 75) changed++
        }
        aa.recycle()
        return changed.toDouble() / pa.size
    }

    private fun saveFrame(bitmap: Bitmap) {
        try {
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "SOBRA-BOT/AutoScan")
            dir.mkdirs()
            val name = "scan-" + SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date()) + ".jpg"
            FileOutputStream(File(dir, name)).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 78, it) }
            savedCount++
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        display?.release(); reader?.close(); projection?.stop(); previous?.recycle()
        display = null; reader = null; projection = null; previous = null
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
