package com.sobrabot

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

class CaptureService : Service() {
    companion object {
        const val ACTION_INIT = "com.sobrabot.INIT"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "data"
        private const val CHANNEL = "sobra_capture"
        private const val NOTIFICATION_ID = 71
    }

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var overlay: LinearLayout? = null
    private var scanButton: Button? = null
    private var scanning = false
    private val handler = Handler(Looper.getMainLooper())
    private var lastSample: IntArray? = null
    private var savedCount = 0
    private var frameBusy = false
    private val scanTask = object : Runnable {
        override fun run() {
            if (scanning) {
                captureFrame()
                handler.postDelayed(this, 450)
            }
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_INIT) {
            createNotificationChannel()
            startForeground(NOTIFICATION_ID, buildNotification("آماده؛ اسکن هنوز شروع نشده"))
            val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)
            if (data != null) initializeProjection(code, data)
            showOverlay()
        }
        return START_STICKY
    }

    private fun initializeProjection(resultCode: Int, data: Intent) {
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = mgr.getMediaProjection(resultCode, data)
            val metrics = resources.displayMetrics
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val density = metrics.densityDpi
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            display = projection?.createVirtualDisplay(
                "SOBRA-BOT", width, height, density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader?.surface, null, handler
            )
        } catch (e: Exception) {
            Toast.makeText(this, "خطا در آماده‌سازی ضبط صفحه", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun showOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "ابتدا مجوز نمایش روی برنامه‌های دیگر را فعال کن.", Toast.LENGTH_LONG).show()
            return
        }
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val button = Button(this).apply {
            text = "شروع اسکن"
            textSize = 12f
            setPadding(8, 2, 8, 2)
            setOnClickListener { toggleScan() }
        }
        scanButton = button
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(button, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        overlay = box
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                   else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 16
            y = 180
        }
        try { wm.addView(box, params) } catch (_: Exception) {}
    }

    private fun toggleScan() {
        scanning = !scanning
        if (scanning) {
            savedCount = 0
            lastSample = null
            scanButton?.text = "توقف اسکن"
            updateNotification("اسکن فعال است")
            handler.post(scanTask)
            Toast.makeText(this, "اسکن شروع شد", Toast.LENGTH_SHORT).show()
        } else {
            handler.removeCallbacks(scanTask)
            scanButton?.text = "شروع اسکن"
            updateNotification("اسکن متوقف شد؛ $savedCount تصویر ذخیره شد")
            Toast.makeText(this, "اسکن متوقف شد", Toast.LENGTH_SHORT).show()
        }
    }

    private fun captureFrame() {
        if (frameBusy) return
        val img = try { reader?.acquireLatestImage() } catch (_: Exception) { null } ?: return
        frameBusy = true
        try {
            val bitmap = imageToBitmap(img)
            img.close()
            if (bitmap != null) {
                val sample = sampleBitmap(bitmap)
                val previous = lastSample
                if (previous == null || difference(previous, sample) > 90) {
                    saveBitmap(bitmap)
                    lastSample = sample
                }
                bitmap.recycle()
            }
        } catch (_: Exception) {
            try { img.close() } catch (_: Exception) {}
        } finally {
            frameBusy = false
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val padded = Bitmap.createBitmap(
            image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888
        )
        padded.copyPixelsFromBuffer(buffer)
        val result = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        padded.recycle()
        return result
    }

    private fun sampleBitmap(bitmap: Bitmap): IntArray {
        val w = 16
        val h = 16
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val values = IntArray(w * h)
        small.getPixels(values, 0, w, 0, 0, w, h)
        small.recycle()
        return values
    }

    private fun difference(a: IntArray, b: IntArray): Int {
        var total = 0
        for (i in a.indices) {
            val ar = (a[i] shr 16) and 255
            val ag = (a[i] shr 8) and 255
            val ab = a[i] and 255
            val br = (b[i] shr 16) and 255
            val bg = (b[i] shr 8) and 255
            val bb = b[i] and 255
            total += abs(ar - br) + abs(ag - bg) + abs(ab - bb)
        }
        return total / a.size
    }

    private fun saveBitmap(bitmap: Bitmap) {
        val folder = File(getExternalFilesDir(null), "Pictures/SOBRA-BOT/ManualScan")
        if (!folder.exists()) folder.mkdirs()
        val file = File(folder, "frame_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        savedCount++
        updateNotification("اسکن فعال؛ $savedCount تصویر ذخیره شد")
    }

    private fun buildNotification(message: String): Notification {
        val pending = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setContentTitle("SOBRA BOT")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(message: String) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "SOBRA BOT capture", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        scanning = false
        handler.removeCallbacksAndMessages(null)
        try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            overlay?.let { wm.removeView(it) }
        } catch (_: Exception) {}
        display?.release()
        reader?.close()
        projection?.stop()
        super.onDestroy()
    }
}
