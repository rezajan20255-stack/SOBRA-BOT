package com.sobrabot

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val requestCapture = 703
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 42, 32, 32) }
        layout.addView(TextView(this).apply {
            text = "SOBRA BOT 0.3 — Auto Scan آزمایشی\n\nپس از تأیید Screen Capture، نمونه‌برداری خودکار از صفحه آغاز می‌شود. برای حفظ حریم خصوصی، فقط فریم‌های تغییرکرده در فضای خصوصی برنامه ذخیره می‌شوند. هنوز تشخیص جفت کارت و علامت‌گذاری فعال نیست."
            textSize = 17f
        })
        layout.addView(Button(this).apply {
            text = "۱) اجازه نمایش روی برنامه‌ها"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity))
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                else startOverlay()
            }
        })
        layout.addView(Button(this).apply {
            text = "۲) شروع اسکن خودکار صفحه"
            setOnClickListener {
                val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(mgr.createScreenCaptureIntent(), requestCapture)
            }
        })
        setContentView(layout)
    }
    private fun startOverlay() { startService(Intent(this, OverlayService::class.java)) }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val i = Intent(this, CaptureService::class.java).apply {
                putExtra("resultCode", resultCode); putExtra("projectionData", data)
            }
            startForegroundService(i)
            if (Settings.canDrawOverlays(this)) startOverlay()
        }
    }
}
