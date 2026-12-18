package com.sobrabot

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import android.graphics.Color

class MainActivity : Activity() {
    private val requestCapture = 501
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 32, 28, 32)
            setBackgroundColor(Color.rgb(245, 248, 246))
        }
        val title = TextView(this).apply {
            text = "SOBRA BOT"
            textSize = 28f
            setTextColor(Color.rgb(20, 70, 42))
            gravity = Gravity.CENTER
        }
        val info = TextView(this).apply {
            text = "دستیار تصویری بازی

۱) مجوز نمایش روی برنامه‌های دیگر را فعال کن.
۲) دکمه شروع دسترسی تصویر را بزن.
۳) وارد بازی شو و از دکمه شناور «شروع اسکن» استفاده کن.
۴) برای پایان، «توقف اسکن» را بزن."
            textSize = 16f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        }
        status = TextView(this).apply {
            text = "وضعیت: آماده"
            textSize = 14f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 18)
        }
        val overlay = Button(this).apply {
            text = "فعال‌کردن دکمه شناور"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    startActivity(i)
                } else {
                    status.text = "وضعیت: مجوز دکمه شناور فعال است"
                }
            }
        }
        val capture = Button(this).apply {
            text = "دادن مجوز ضبط صفحه"
            setOnClickListener {
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
            }
        }
        root.addView(title)
        root.addView(info)
        root.addView(status)
        root.addView(overlay)
        root.addView(capture)
        setContentView(root)
    }

    @Deprecated("Deprecated in Android but supported for this target")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                action = CaptureService.ACTION_INIT
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_DATA, data)
            }
            startForegroundService(service)
            status.text = "وضعیت: آماده اسکن؛ وارد بازی شو و دکمه شناور را بزن."
        } else if (requestCode == requestCapture) {
            status.text = "وضعیت: مجوز ضبط صفحه داده نشد."
        }
    }
}
