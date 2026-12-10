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

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val bg = GradientDrawable().apply {
                setColor(Color.parseColor("#EB101726"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#22D3EE"))
            }
            background = bg
            setPadding(dp(14), dp(10), dp(14), dp(12))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val stopBtn = TextView(this).apply {
            text = "قطع"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            val btnBg = GradientDrawable().apply {
                setColor(Color.parseColor("#DC2626"))
                cornerRadius
