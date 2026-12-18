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
    private val requestCapture = 701
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 36)
        }
        layout.addView(TextView(this).apply {
            text = "SOBRA BOT — نسخه آزمایشی\n\nدستیار تحلیل کارت‌ها؛ بدون لمس خودکار یا انجام حرکت به‌جای بازیکن."
            textSize = 18f
        })
        layout.addView(Button(this).apply {
            text = "۱) اجازه نمایش روی برنامه‌ها"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")))
                } else startOverlay()
            }
        })
        layout.addView(Button(this).apply {
            text = "۲) فعال‌کردن خواندن صفحه"
            setOnClickListener {
                val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(mgr.createScreenCaptureIntent(), requestCapture)
            }
        })
        layout.addView(TextView(this).apply {
            text = "\nروش آزمایش: بازی را باز کن، یک کارت را رو کن، سپس دکمه شناور را بزن تا تصویر صفحه ثبت شود. این نسخه صرفاً اسکلت اولیه است و هنوز تشخیص تصویری نهایی در آن فعال نشده."
            textSize = 14f
        })
        setContentView(layout)
    }
    private fun startOverlay() { startService(Intent(this, OverlayService::class.java)) }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val i = Intent(this, CaptureService::class.java).apply {
                putExtra("resultCode", resultCode); putExtra("data", data)
            }
            startForegroundService(i)
        }
    }
}
