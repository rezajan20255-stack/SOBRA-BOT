package com.sobrabot

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import kotlin.math.*

class CaptureService : Service() {
    companion object {
        const val ACTION_INIT="com.sobrabot.INIT"
        const val EXTRA_RESULT_CODE="resultCode"
        const val EXTRA_DATA="data"
        const val EXTRA_COUNT="cardCount"
        private const val CHANNEL="sobra_capture"
        private const val NOTIFICATION_ID=72
    }
    private var projection:MediaProjection?=null
    private var reader:ImageReader?=null
    private var display:VirtualDisplay?=null
    private var overlay:LinearLayout?=null
    private var scanButton:Button?=null
    private var marksView:MarksView?=null
    private var scanning=false
    private var cardCount=18
    private var screenW=0
    private var screenH=0
    private var processedAt=0L
    private val known=HashMap<Int,Long>()
    private val pairs=HashMap<Long,MutableList<Int>>()
    private var frameCount=0
    private val handler=Handler(Looper.getMainLooper())

    override fun onBind(intent:Intent?)=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action==ACTION_INIT){
            createChannel()
            startForeground(NOTIFICATION_ID,notification("آماده؛ اسکن خاموش است"))
            cardCount=intent.getIntExtra(EXTRA_COUNT,18)
            val data=intent.getParcelableExtra<Intent>(EXTRA_DATA)
            if(data!=null) initCapture(intent.getIntExtra(EXTRA_RESULT_CODE,Activity.RESULT_CANCELED),data)
            showOverlay()
        }
        return START_NOT_STICKY
    }
    private fun initCapture(code:Int,data:Intent){
        try{
            val pm=getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection=pm.getMediaProjection(code,data)
            val dm=resources.displayMetrics
            screenW=dm.widthPixels;screenH=dm.heightPixels
            reader=ImageReader.newInstance(screenW,screenH,PixelFormat.RGBA_8888,3)
            reader?.setOnImageAvailableListener({ r ->
                if(scanning && SystemClock.elapsedRealtime()-processedAt>100){
                    val image=try{r.acquireLatestImage()}catch(_:Exception){null}
                    if(image!=null){processedAt=SystemClock.elapsedRealtime(); process(image)}
                }else { try{r.acquireLatestImage()?.close()}catch(_:Exception){} }
            },handler)
            display=projection?.createVirtualDisplay("SOBRA-BOT",screenW,screenH,dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader?.surface,null,handler)
        }catch(e:Exception){Toast.makeText(this,"خطا در آماده‌سازی ضبط صفحه",Toast.LENGTH_LONG).show();stopSelf()}
    }
    private fun showOverlay(){
        if(!Settings.canDrawOverlays(this)){Toast.makeText(this,"مجوز نمایش روی برنامه‌های دیگر لازم است",Toast.LENGTH_LONG).show();return}
        val wm=getSystemService(WINDOW_SERVICE) as WindowManager
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        scanButton=Button(this).apply{text="شروع اسکن";textSize=12f;setOnClickListener{toggleScan()}}
        root.addView(scanButton)
        overlay=root
        val type=if(Build.VERSION.SDK_INT>=26)WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val p=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT)
        p.gravity=Gravity.TOP or Gravity.END;p.x=12;p.y=170
        try{wm.addView(root,p)}catch(_:Exception){}
        // A separate full-screen transparent overlay draws pair outlines.
        val mark=MarksView(this);marksView=mark
        val mp=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT)
        try{wm.addView(mark,mp)}catch(_:Exception){}
    }
    private fun toggleScan(){
        scanning=!scanning
        if(scanning){known.clear();pairs.clear();frameCount=0;marksView?.invalidate();scanButton?.text="توقف اسکن";updateNotification("اسکن فعال")}
        else{scanButton?.text="شروع اسکن";updateNotification("متوقف؛ $frameCount فریم بررسی شد")}
        Toast.makeText(this,if(scanning)"اسکن شروع شد" else "اسکن متوقف شد",Toast.LENGTH_SHORT).show()
    }
    private fun process(image:Image){
        var bmp:Bitmap?=null
        try{
            val plane=image.planes[0];val buffer=plane.buffer
            val pixelStride=plane.pixelStride;val rowStride=plane.rowStride
            val paddedW=image.width+(rowStride-pixelStride*image.width)/pixelStride
            val padded=Bitmap.createBitmap(paddedW,image.height,Bitmap.Config.ARGB_8888)
            buffer.rewind();padded.copyPixelsFromBuffer(buffer)
            bmp=Bitmap.createBitmap(padded,0,0,image.width,image.height);padded.recycle()
            frameCount++
            analyzeBoard(bmp!!)
        }catch(_:Exception){}finally{image.close();bmp?.recycle()}
    }
    // Ratios are based on the submitted portrait gameplay recording. Calibration may be needed
    // if the game uses a different aspect ratio or has additional UI bars.
    private fun analyzeBoard(b:Bitmap){
        val left=(b.width*0.075f).roundToInt()
        val right=(b.width*0.95f).roundToInt()
        val top=(b.height*0.305f).roundToInt()
        val bottom=(b.height*0.815f).roundToInt()
        val cols=if(cardCount==30)5 else 4
        val rows=if(cardCount==18)5 else if(cardCount==24)6 else 6
        val cellW=(right-left).toFloat()/cols
        val cellH=(bottom-top).toFloat()/rows
        val found=ArrayList<RectF>()
        val now=SystemClock.elapsedRealtime()
        for(i in 0 until cardCount){
            val row=i/cols;val col=i%cols
            var cx=left+(col+0.5f)*cellW
            // 18-card layout in the recording has two centered cards on the fifth row.
            if(cardCount==18 && row==4) cx=left+cellW*(1.5f+col)
            val cy=top+(row+0.5f)*cellH
            val x0=(cx-cellW*0.39f).roundToInt().coerceAtLeast(0)
            val x1=(cx+cellW*0.39f).roundToInt().coerceAtMost(b.width)
            val y0=(cy-cellH*0.39f).roundToInt().coerceAtLeast(0)
            val y1=(cy+cellH*0.39f).roundToInt().coerceAtMost(b.height)
            if(x1<=x0||y1<=y0)continue
            val crop=Bitmap.createBitmap(b,x0,y0,x1-x0,y1-y0)
            val hash=perceptualHash(crop)
            crop.recycle()
            // Card backs are predominantly cyan; ignore them by checking center color.
            val center=b.getPixel(((x0+x1)/2).coerceIn(0,b.width-1),((y0+y1)/2).coerceIn(0,b.height-1))
            val rr=Color.red(center);val gg=Color.green(center);val bb=Color.blue(center)
            val looksBack=bb>130 && gg>110 && bb>rr*1.12
            if(!looksBack && hash!=0L){
                val old=known[i]
                if(old==null || old==hash){
                    known[i]=hash
                    val list=pairs.getOrPut(hash){mutableListOf()}
                    if(!list.contains(i) && list.size<2)list.add(i)
                }
            }
        }
        val matched=pairs.values.filter{it.size==2}.flatten().toSet()
        val rects=matched.map{idx->
            val row=idx/cols;val col=idx%cols
            val cx=if(cardCount==18&&row==4) left+cellW*(1.5f+col) else left+(col+0.5f)*cellW
            val cy=top+(row+0.5f)*cellH
            RectF(cx-cellW*0.43f,cy-cellH*0.43f,cx+cellW*0.43f,cy+cellH*0.43f)
        }
        handler.post{marksView?.setRects(rects);updateNotification("اسکن فعال؛ $frameCount فریم، ${matched.size} کارت جفت‌شده")}
        if(frameCount%10==0)saveFrame(b)
    }
    private fun perceptualHash(src:Bitmap):Long{
        val small=Bitmap.createScaledBitmap(src,8,8,true)
        val vals=IntArray(64);small.getPixels(vals,0,8,0,0,8,8);small.recycle()
        val gray=vals.map{(Color.red(it)*299+Color.green(it)*587+Color.blue(it)*114)/1000}
        val avg=gray.average()
        var hash=0L
        for(i in 0 until 64)if(gray[i]>avg)hash=hash or (1L shl i)
        return hash
    }
    private fun saveFrame(b:Bitmap){
        try{
            val dir=File(getExternalFilesDir(null),"Pictures/SOBRA-BOT/Frames");dir.mkdirs()
            FileOutputStream(File(dir,"frame_${System.currentTimeMillis()}.jpg")).use{b.compress(Bitmap.CompressFormat.JPEG,82,it)}
        }catch(_:Exception){}
    }
    inner class MarksView(ctx:Context):View(ctx){
        private val paint=Paint( Paint.ANTI_ALIAS_FLAG ).apply{color=Color.GREEN;style=Paint.Style.STROKE;strokeWidth=6f}
        private var rects:List<RectF> = emptyList()
        fun setRects(r:List<RectF>){rects=r;invalidate()}
        override fun onDraw(canvas:Canvas){super.onDraw(canvas);for(r in rects)canvas.drawRoundRect(r,12f,12f,paint)}
    }
    private fun notification(msg:String):Notification{
        val pi=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this,CHANNEL).setContentTitle("SOBRA BOT").setContentText(msg)
            .setSmallIcon(android.R.drawable.ic_menu_camera).setContentIntent(pi).setOngoing(true).build()
    }
    private fun updateNotification(msg:String){(getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID,notification(msg))}
    private fun createChannel(){if(Build.VERSION.SDK_INT>=26){val c=NotificationChannel(CHANNEL,"SOBRA BOT capture",NotificationManager.IMPORTANCE_LOW);(getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(c)}}
    override fun onDestroy(){
        scanning=false
        try{val wm=getSystemService(WINDOW_SERVICE) as WindowManager;overlay?.let{wm.removeView(it)};marksView?.let{wm.removeView(it)}}catch(_:Exception){}
        display?.release();reader?.close();projection?.stop();super.onDestroy()
    }
}
