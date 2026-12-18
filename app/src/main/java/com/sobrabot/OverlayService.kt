package com.sobrabot

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        bubble = TextView(this).apply {
            text = "SB"
            textSize = 16f; setTextColor(0xffffffff.toInt()); setBackgroundColor(0xff2457d6.toInt())
            gravity = Gravity.CENTER; setPadding(18, 14, 18, 14)
            setOnClickListener {
                text = "..."
                startService(Intent(this@OverlayService, CaptureService::class.java).setAction(CaptureService.ACTION_CAPTURE))
                postDelayed({ text = "SB" }, 1500)
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 24; y = 220 }
        wm.addView(bubble, params)
    }
    override fun onDestroy() { bubble?.let { wm.removeView(it) }; bubble = null; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}
