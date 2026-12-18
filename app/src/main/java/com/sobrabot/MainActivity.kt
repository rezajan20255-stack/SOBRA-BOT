package com.sobrabot

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private val requestCapture = 501
    private lateinit var mode: Spinner
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 28, 24, 28)
        }
        root.addView(TextView(this).apply {
            text = "SOBRA BOT 2.0\nردیاب کارت و جفت‌یاب آزمایشی"
            textSize = 23f; gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "تعداد کارت‌های این دور را انتخاب کن. سپس مجوزها را بده و داخل بازی اسکن را دستی شروع کن."
            textSize = 15f; gravity = Gravity.CENTER; setPadding(0,20,0,20)
        })
        mode = Spinner(this)
        mode.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("۱۸ کارت","۲۴ کارت","۳۰ کارت"))
        root.addView(mode)
        status = TextView(this).apply { text = "وضعیت: آماده"; textSize = 14f; gravity = Gravity.CENTER; setPadding(0,18,0,18) }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "فعال‌کردن دکمه شناور"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } else status.text = "مجوز دکمه شناور فعال است"
            }
        })
        root.addView(Button(this).apply {
            text = "دادن مجوز ضبط صفحه"
            setOnClickListener {
                val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(m.createScreenCaptureIntent(), requestCapture)
            }
        })
        setContentView(root)
    }
    @Deprecated("Deprecated")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val svc = Intent(this, CaptureService::class.java).apply {
                action = CaptureService.ACTION_INIT
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_DATA, data)
                putExtra(CaptureService.EXTRA_COUNT, when(mode.selectedItemPosition){1->24;2->30;else->18})
            }
            startForegroundService(svc)
            status.text = "آماده؛ وارد بازی شو و اسکن را شروع کن."
        } else status.text = "مجوز ضبط صفحه لغو شد."
    }
}
