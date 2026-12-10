package com.example.livedubber

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class FloatingDubberService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var statusView: TextView? = null
    private var subtitleView: TextView? = null
    private var volumeBadgeView: TextView? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentVolumePercent = 100

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
    }

    private fun startAsForeground() {
        val channelId = "alad_dubber_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "ALAD Live Dubber",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("ALAD دوبله زنده فعال است")
            .setContentText("در حال ترجمه و دوبله هم‌زمان صدا")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            startForeground(101, notification, serviceType)
        } else {
            startForeground(101, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (overlayView == null) {
            createOverlay()
        }

        when (intent?.action) {
            ACTION_STOP -> {
                sendBroadcast(Intent(ACTION_REQUEST_STOP).setPackage(packageName))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val status = intent.getStringExtra(EXTRA_STATUS)
                val subtitle = intent.getStringExtra(EXTRA_SUBTITLE)
                val vol = intent.getIntExtra(EXTRA_VOLUME, currentVolumePercent)
                currentVolumePercent = vol

                mainHandler.post {
                    if (status != null) {
                        statusView?.text = status
                    }
                    if (subtitle != null) {
                        subtitleView?.text = if (subtitle.isBlank()) {
                            "منتظر دریافت صدا..."
                        } else {
                            subtitle
                        }
                    }
                    volumeBadgeView?.text = "ولوم دوبله: $currentVolumePercent%"
                }
                return START_STICKY
            }
        }

        intent?.getStringExtra(EXTRA_STATUS)?.let { statusView?.text = it }
        intent?.getStringExtra(EXTRA_SUBTITLE)?.let {
            if (it.isNotBlank()) subtitleView?.text = it
        }
        val initialVol = intent?.getIntExtra(EXTRA_VOLUME, currentVolumePercent) ?: currentVolumePercent
        currentVolumePercent = initialVol
        volumeBadgeView?.text = "ولوم دوبله: $currentVolumePercent%"

        return START_STICKY
    }

    private fun createOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#EE0E1525"))
        bg.cornerRadius = 36f
        bg.setStroke(3, Color.parseColor("#22D3EE"))
        container.background = bg
        container.setPadding(28, 22, 28, 22)

        val headerRow = LinearLayout(this)
        headerRow.orientation = LinearLayout.HORIZONTAL
        headerRow.gravity = Gravity.CENTER_VERTICAL

        val titleText = TextView(this)
        titleText.text = "ALAD • ارتباط زنده با پلیر"
        titleText.setTextColor(Color.parseColor("#22D3EE"))
        titleText.textSize = 13f
        titleText.setTypeface(titleText.typeface, Typeface.BOLD)
        titleText.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        )

        val volMinusBtn = Button(this)
        volMinusBtn.text = "-"
        volMinusBtn.setTextColor(Color.WHITE)
        volMinusBtn.textSize = 13f
        volMinusBtn.setPadding(16, 2, 16, 2)
        volMinusBtn.setOnClickListener {
            currentVolumePercent = (currentVolumePercent - 15).coerceIn(0, 150)
            volumeBadgeView?.text = "ولوم دوبله: $currentVolumePercent%"
            val volIntent = Intent(ACTION_REQUEST_VOLUME)
            volIntent.setPackage(packageName)
            volIntent.putExtra(EXTRA_VOLUME, currentVolumePercent)
            sendBroadcast(volIntent)
        }

        val volPlusBtn = Button(this)
        volPlusBtn.text = "+"
        volPlusBtn.setTextColor(Color.WHITE)
        volPlusBtn.textSize = 13f
        volPlusBtn.setPadding(16, 2, 16, 2)
        volPlusBtn.setOnClickListener {
            currentVolumePercent = (currentVolumePercent + 15).coerceIn(0, 150)
            volumeBadgeView?.text = "ولوم دوبله: $currentVolumePercent%"
            val volIntent = Intent(ACTION_REQUEST_VOLUME)
            volIntent.setPackage(packageName)
            volIntent.putExtra(EXTRA_VOLUME, currentVolumePercent)
            sendBroadcast(volIntent)
        }

        val stopBtn = Button(this)
        stopBtn.text = "قطع"
        stopBtn.setTextColor(Color.WHITE)
        stopBtn.textSize = 11f
        val btnBg = GradientDrawable()
        btnBg.setColor(Color.parseColor("#DC2626"))
        btnBg.cornerRadius = 24f
        stopBtn.background = btnBg
        stopBtn.setPadding(22, 6, 22, 6)
        stopBtn.setOnClickListener {
            val reqStop = Intent(ACTION_REQUEST_STOP)
            reqStop.setPackage(packageName)
            sendBroadcast(reqStop)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }

        headerRow.addView(titleText)
        headerRow.addView(volMinusBtn)
        headerRow.addView(volPlusBtn)
        headerRow.addView(stopBtn)

        val metaRow = LinearLayout(this)
        metaRow.orientation = LinearLayout.HORIZONTAL
        metaRow.gravity = Gravity.CENTER_VERTICAL
        metaRow.setPadding(0, 8, 0, 4)

        val stView = TextView(this)
        stView.text = "در حال دوبله زنده..."
        stView.setTextColor(Color.parseColor("#94A3B8"))
        stView.textSize = 11f
        stView.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        )
        statusView = stView

        val volView = TextView(this)
        volView.text = "ولوم دوبله: $currentVolumePercent%"
        volView.setTextColor(Color.parseColor("#22D3EE"))
        volView.textSize = 11f
        volumeBadgeView = volView

        metaRow.addView(stView)
        metaRow.addView(volView)

        val subView = TextView(this)
        subView.text = "منتظر دریافت صدا..."
        subView.setTextColor(Color.WHITE)
        subView.textSize = 14f
        subView.maxLines = 4
        subView.setPadding(0, 4, 0, 0)
        subtitleView = subView

        container.addView(headerRow)
        container.addView(metaRow)
        container.addView(subView)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        params.x = 0
        params.y = 140
        params.width = resources.displayMetrics.widthPixels - 64

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchX).toInt()
                    params.y = initialY + (event.rawY - touchY).toInt()
                    wm.updateViewLayout(container, params)
                    true
                }
                else -> false
            }
        }

        wm.addView(container, params)
        overlayView = container
    }

    override fun onDestroy() {
        super.onDestroy()
        overlayView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
            }
        }
        overlayView = null
        statusView = null
        subtitleView = null
        volumeBadgeView = null
    }

    companion object {
        const val ACTION_UPDATE = "com.example.livedubber.action.UPDATE_OVERLAY"
        const val ACTION_STOP = "com.example.livedubber.action.STOP_OVERLAY"
        const val ACTION_REQUEST_STOP = "com.example.livedubber.action.REQUEST_STOP"
        const val ACTION_REQUEST_VOLUME = "com.example.livedubber.action.REQUEST_VOLUME"
        const val EXTRA_STATUS = "extra_status"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_VOLUME = "extra_volume"
    }
}
