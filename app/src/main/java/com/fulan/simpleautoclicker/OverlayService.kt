package com.fulan.simpleautoclicker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var markerView: TextView? = null
    private var controlButton: TextView? = null
    private var markerParams: WindowManager.LayoutParams? = null

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var intervalMs = 1000L

    private val tapRunnable = object : Runnable {
        override fun run() {
            if (isRunning) {
                performTap()
                handler.postDelayed(this, intervalMs)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForegroundNotification()

        val prefs = getSharedPreferences(Prefs.NAME, MODE_PRIVATE)
        intervalMs = prefs.getLong(Prefs.INTERVAL_MS, 1000L)

        addMarkerView()
        addControlButton()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            WindowManager.LayoutParams.TYPE_PHONE

    private fun addMarkerView() {
        val marker = TextView(this).apply {
            text = "+"
            textSize = 24f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#77FF0000"))
            gravity = Gravity.CENTER
        }
        val params = WindowManager.LayoutParams(
            90, 90,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 300
        params.y = 500

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f

        marker.setOnTouchListener { _, event ->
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
                    windowManager.updateViewLayout(marker, params)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(marker, params)
        markerView = marker
        markerParams = params
    }

    private fun addControlButton() {
        val button = TextView(this).apply {
            text = "\u25B6" // play icon (▶)
            textSize = 20f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#CC000000"))
            gravity = Gravity.CENTER
        }
        val params = WindowManager.LayoutParams(
            110, 110,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 300
        params.y = 800

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        button.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager.updateViewLayout(button, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleRunning(button)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(button, params)
        controlButton = button
    }

    private fun toggleRunning(button: TextView) {
        isRunning = !isRunning
        button.text = if (isRunning) "\u23F8" else "\u25B6" // ⏸ or ▶
        if (isRunning) {
            handler.post(tapRunnable)
        } else {
            handler.removeCallbacks(tapRunnable)
        }
    }

    private fun performTap() {
        val params = markerParams ?: return
        val x = (params.x + 45).toFloat()
        val y = (params.y + 45).toFloat()
        ClickAccessibilityService.instance?.tap(x, y)
    }

    private fun startForegroundNotification() {
        val channelId = "auto_clicker_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "Auto Clicker", NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Auto Clicker aktif")
            .setContentText("Geser titik merah ke posisi tap, lalu tekan tombol bulat")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .build()
        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(tapRunnable)
        markerView?.let { runCatching { windowManager.removeView(it) } }
        controlButton?.let { runCatching { windowManager.removeView(it) } }
    }
}
