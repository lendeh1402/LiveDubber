package com.example.livedubber

import android.app.Service
import android.content.Context
import android.content.Intent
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

class FloatingDubberService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var statusView: TextView? = null
    private var subtitleView: TextView? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                sendBroadcast(Intent(ACTION_REQUEST_STOP).setPackage(packageName))
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val status = intent.getStringExtra(EXTRA_STATUS)
                val subtitle = intent.getStringExtra(EXTRA_SUBTITLE)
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
                }
                return START_STICKY
            }
        }

        if (overlayView == null) {
            createOverlay()
        }

        intent?.getStringExtra(EXTRA_STATUS)?.let { statusView?.text = it }
        intent?.getStringExtra(EXTRA_SUBTITLE)?.let {
            if (it.isNotBlank()) subtitleView?.text = it
        }

        return START_STICKY
    }

    private fun createOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val bg = GradientDrawable().apply {
                setColor(Color.parseColor("#E6101726"))
                cornerRadius = 36f
                setStroke(3, Color.parseColor("#22D3EE"))
            }
            background = bg
            setPadding(28, 22, 28, 22)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleText = TextView(this).apply {
            text = "ALAD دوبله زنده"
            setTextColor(Color.parseColor("#22D3EE"))
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val stopBtn = Button(this).apply {
            text = "قطع"
            setTextColor(Color.WHITE)
            textSize = 11f
            val btnBg = GradientDrawable().apply {
                setColor(Color.parseColor("#DC2626"))
                cornerRadius = 24f
            }
            background = btnBg
            setPadding(24, 6, 24, 6)
            setOnClickListener {
                sendBroadcast(Intent(ACTION_REQUEST_STOP).setPackage(packageName))
                stopSelf()
            }
        }

        headerRow.addView(titleText)
        headerRow.addView(stopBtn)

        val stView = TextView(this).apply {
            text = "در حال دوبله زنده..."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11f
            setPadding(0, 8, 0, 4)
        }
        statusView = stView

        val subView = TextView(this).apply {
            text = "منتظر دریافت صدا..."
            setTextColor(Color.WHITE)
            textSize = 14f
            maxLines = 4
            setPadding(0, 4, 0, 0)
        }
        subtitleView = subView

        container.addView(headerRow)
        container.addView(stView)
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
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 140
            width = resources.displayMetrics.widthPixels - 64
        }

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
    }

    companion object {
        const val ACTION_UPDATE = "com.example.livedubber.action.UPDATE_OVERLAY"
        const val ACTION_STOP = "com.example.livedubber.action.STOP_OVERLAY"
        const val ACTION_REQUEST_STOP = "com.example.livedubber.action.REQUEST_STOP"
        const val EXTRA_STATUS = "extra_status"
        const val EXTRA_SUBTITLE = "extra_subtitle"
    }
}
