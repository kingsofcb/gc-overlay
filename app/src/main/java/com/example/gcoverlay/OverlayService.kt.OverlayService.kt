package com.example.gcoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import java.util.Locale

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var gridView: View
    private lateinit var calcPanel: LinearLayout

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        startForegroundWithNotification()
        addCenterGridOverlay()
        addCalculatorOverlay()
    }

    private fun startForegroundWithNotification() {
        val channelId = "gc_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Overlay Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("GC Overlay Active")
            .setContentText("Tap Stop in the app to remove the overlay.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()

        startForeground(1, notification)
    }

    private fun addCenterGridOverlay() {
        gridView = object : View(this) {
            private val paint = Paint().apply {
                color = Color.argb(140, 0, 255, 255) // Semi-transparent cyan
                strokeWidth = 3f
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val cx = width / 2f
                val cy = height / 2f
                // Vertical alignment line + subtle horizontal tick
                canvas.drawLine(cx, 0f, cx, height.toFloat(), paint)
                canvas.drawLine(cx - 40f, cy, cx + 40f, cy, paint)
            }
        }

        val gridParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        windowManager.addView(gridView, gridParams)
    }

    private fun addCalculatorOverlay() {
        val calcParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 220
        }

        calcPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(210, 20, 20, 24))
            setPadding(24, 16, 24, 16)
        }

        val dragHandle = TextView(this).apply {
            text = "⇅ Wind Calc"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(0, 0, 0, 8)
        }

        val windInput = makeNumericInput("Wind")
        val elevInput = makeNumericInput("Elev % (e.g. 10)")
        val wprInput = makeNumericInput("WPR (e.g. 1.8)")

        val resultText = TextView(this).apply {
            text = "Rings: --"
            setTextColor(Color.CYAN)
            textSize = 14f
            setPadding(0, 8, 0, 8)
        }

        val calcBtn = Button(this).apply {
            text = "Calc"
            textSize = 11f
            setOnClickListener {
                val wind = windInput.text.toString().toDoubleOrNull() ?: 0.0
                val elev = elevInput.text.toString().toDoubleOrNull() ?: 0.0
                val wpr = wprInput.text.toString().toDoubleOrNull() ?: 1.0
                if (wpr > 0) {
                    val effectiveWind = wind * (1.0 + elev / 100.0)
                    val rings = effectiveWind / wpr
                    resultText.text = String.format(Locale.US, "Rings: %.2f", rings)
                }
            }
        }

        val toggleGridBtn = Button(this).apply {
            text = "Grid On/Off"
            textSize = 11f
            setOnClickListener {
                gridView.visibility = if (gridView.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }

        // Enable dragging via the header handle
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        dragHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = calcParams.x
                    initialY = calcParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    calcParams.x = initialX + (event.rawX - initialTouchX).toInt()
                    calcParams.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(calcPanel, calcParams)
                    true
                }
                else -> false
            }
        }

        calcPanel.addView(dragHandle)
        calcPanel.addView(windInput)
        calcPanel.addView(elevInput)
        calcPanel.addView(wprInput)
        calcPanel.addView(calcBtn)
        calcPanel.addView(resultText)
        calcPanel.addView(toggleGridBtn)

        windowManager.addView(calcPanel, calcParams)
    }

    private fun makeNumericInput(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setHintTextColor(Color.LTGRAY)
        setTextColor(Color.WHITE)
        textSize = 12f
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::gridView.isInitialized) windowManager.removeView(gridView)
        if (::calcPanel.isInitialized) windowManager.removeView(calcPanel)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
