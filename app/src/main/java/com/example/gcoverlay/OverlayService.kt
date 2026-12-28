package com.example.gcoverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import java.util.Locale

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var gridView: GridOverlayView
    private lateinit var calcPanel: LinearLayout

    private val elevations = listOf(0, 5, 10, 15, 20, 25, 30, -20, -15, -10, -5)
    private var elevIndex = 0

    private val ballPowers = listOf("P0", "P1", "P2", "P3", "P4")
    private var powerIndex = 0

    // Exact Wind-Per-Ring (Max, Mid, Min) from your uploaded WindChart PDFs (P0..P4)
    private data class WprTriple(val max: Double, val mid: Double, val min: Double)
    private data class ClubChart(val name: String, val byPower: List<WprTriple>)

    private val myClubs = listOf(
        ClubChart(
            "EM 7", listOf(
                WprTriple(2.15, 2.43, 2.80), // P0
                WprTriple(2.09, 2.36, 2.72), // P1
                WprTriple(2.05, 2.32, 2.67), // P2
                WprTriple(2.01, 2.28, 2.62), // P3
                WprTriple(1.96, 2.21, 2.55)  // P4
            )
        ),
        ClubChart(
            "Rock 6", listOf(
                WprTriple(1.19, 1.32, 1.49),
                WprTriple(1.15, 1.29, 1.45),
                WprTriple(1.13, 1.26, 1.42),
                WprTriple(1.11, 1.24, 1.40),
                WprTriple(1.08, 1.20, 1.36)
            )
        ),
        ClubChart(
            "Sniper 9", listOf(
                WprTriple(1.06, 1.18, 1.33),
                WprTriple(1.03, 1.15, 1.29),
                WprTriple(1.01, 1.12, 1.27),
                WprTriple(0.99, 1.10, 1.25),
                WprTriple(0.96, 1.07, 1.21)
            )
        ),
        ClubChart(
            "Guardian 7", listOf(
                WprTriple(1.23, 1.39, 1.60),
                WprTriple(1.20, 1.35, 1.55),
                WprTriple(1.18, 1.33, 1.52),
                WprTriple(1.15, 1.30, 1.50),
                WprTriple(1.12, 1.27, 1.45)
            )
        ),
        ClubChart(
            "Grizzly 7", listOf(
                WprTriple(0.96, 1.13, 1.36),
                WprTriple(0.94, 1.10, 1.32),
                WprTriple(0.92, 1.08, 1.30),
                WprTriple(0.90, 1.06, 1.27),
                WprTriple(0.88, 1.03, 1.24)
            )
        ),
        ClubChart(
            "Hornet 7", listOf(
                WprTriple(1.10, 1.46, 2.16),
                WprTriple(1.07, 1.42, 2.10),
                WprTriple(1.05, 1.39, 2.06),
                WprTriple(1.03, 1.37, 2.02),
                WprTriple(1.00, 1.33, 1.96)
            )
        ),
        ClubChart(
            "Thorn 6", listOf(
                WprTriple(1.98, 2.63, 3.92),
                WprTriple(1.92, 2.56, 3.81),
                WprTriple(1.89, 2.51, 3.73),
                WprTriple(1.85, 2.46, 3.66),
                WprTriple(1.80, 2.39, 3.56)
            )
        ),
        ClubChart(
            "EB 4", listOf(
                WprTriple(1.49, 2.97, 5.94),
                WprTriple(1.44, 2.89, 5.77),
                WprTriple(1.42, 2.83, 5.66),
                WprTriple(1.39, 2.78, 5.56),
                WprTriple(1.35, 2.70, 5.40)
            )
        ),
        ClubChart(
            "Razor 7", listOf(
                WprTriple(1.62, 3.24, 6.47),
                WprTriple(1.57, 3.14, 6.28),
                WprTriple(1.54, 3.08, 6.16),
                WprTriple(1.51, 3.02, 6.05),
                WprTriple(1.47, 2.94, 5.88)
            )
        ),
        ClubChart(
            "Malibu 7", listOf(
                WprTriple(1.37, 2.73, 5.47),
                WprTriple(1.33, 2.66, 5.31),
                WprTriple(1.30, 2.60, 5.21),
                WprTriple(1.28, 2.56, 5.11),
                WprTriple(1.24, 2.49, 4.97)
            )
        )
    )
    private var clubIndex = 0

    private val gridColors = listOf(
        Color.argb(200, 30, 120, 255),  // Notebook Blue
        Color.argb(190, 0, 255, 255),   // Cyan
        Color.argb(200, 0, 230, 118),   // Green
        Color.argb(190, 255, 255, 255), // White
        Color.argb(200, 255, 70, 70)    // Red
    )
    private val gridColorNames = listOf("Blue", "Cyan", "Green", "White", "Red")
    private var colorIndex = 0
    private var isRightSide = false

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForegroundWithNotification()
        addGridOverlay()
        addSidebarOverlay()
    }

    private fun startForegroundWithNotification() {
        val channelId = "gc_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "GC Overlay Service",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("GC Overlay Active")
            .setContentText("Tap Stop in GC Overlay Helper to close.")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    private inner class GridOverlayView : View(this) {
        var lineColor: Int = gridColors[0]
            set(value) {
                field = value
                thinPaint.color = value
                thickPaint.color = value
                invalidate()
            }

        private val thinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            strokeWidth = 3f
        }
        private val thickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            strokeWidth = 5f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f

            // Center vertical line
            canvas.drawLine(cx, h * 0.16f, cx, h * 0.84f, thinPaint)

            // Upper horizontal crosshair (bullseye line)
            val upperY = h * 0.345f
            canvas.drawLine(cx - w * 0.25f, upperY, cx + w * 0.25f, upperY, thinPaint)

            // Bold lower horizontal baseline
            val lowerY = h * 0.485f
            canvas.drawLine(cx - w * 0.28f, lowerY, cx + w * 0.28f, lowerY, thickPaint)

            // 9 curl guide vertical bars above TAKE SHOT bar
            val curlTop = h * 0.66f
            val curlBottom = h * 0.82f
            val step = w * 0.11f
            for (i in -4..4) {
                val x = cx + i * step
                val paint = if (i == 0) thickPaint else thinPaint
                canvas.drawLine(x, curlTop, x, curlBottom, paint)
            }
        }
    }

    private fun addGridOverlay() {
        gridView = GridOverlayView()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(gridView, params)
    }

    private fun addSidebarOverlay() {
        val screenW = resources.displayMetrics.widthPixels
        val panelWidth = 270
        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 12
            y = (resources.displayMetrics.heightPixels * 0.37f).toInt()
        }

        val panelBg = GradientDrawable().apply {
            setColor(Color.argb(235, 22, 74, 34))
            cornerRadius = 18f
            setStroke(2, Color.argb(180, 210, 235, 210))
        }

        calcPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg
            setPadding(16, 12, 16, 12)
        }

        val dragHandle = TextView(this).apply {
            text = "⋮⋮  GC CALC"
            setTextColor(Color.argb(220, 220, 255, 220))
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 2, 0, 8)
        }

        val elevBtn = makePillButton("Elev: 0%")
        val ballBtn = makePillButton("Ball: P0")
        val clubBtn = makePillButton(myClubs[0].name)

        val windLabel = TextView(this).apply {
            text = "WIND MPH:"
            setTextColor(Color.argb(200, 210, 235, 210))
            textSize = 9f
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 2)
        }

        val windInput = EditText(this).apply {
            hint = "0.0"
            setHintTextColor(Color.argb(160, 210, 230, 210))
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.argb(135, 0, 0, 0))
                cornerRadius = 10f
            }
            setPadding(8, 6, 8, 6)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        val maxRow = makeRingRow("Max")
        val midRow = makeRingRow("Mid")
        val minRow = makeRingRow("Min")

        val settingsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 8, 0, 4)
        }

        val toggleGridBtn = makePillButton("Grid: ON")
        val colorBtn = makePillButton("Color: Blue")
        val sideBtn = makePillButton("Side: Left")

        settingsPanel.addView(toggleGridBtn)
        settingsPanel.addView(spacer(6))
        settingsPanel.addView(colorBtn)
        settingsPanel.addView(spacer(6))
        settingsPanel.addView(sideBtn)

        fun updateRings() {
            val wind = windInput.text.toString().toDoubleOrNull() ?: 0.0
            val elev = elevations[elevIndex]
            val triple = myClubs[clubIndex].byPower[powerIndex]
            val effWind = wind * (1.0 + elev / 100.0)

            maxRow.second.text = String.format(Locale.US, "%.1f", effWind / triple.max)
            midRow.second.text = String.format(Locale.US, "%.1f", effWind / triple.mid)
            minRow.second.text = String.format(Locale.US, "%.1f", effWind / triple.min)
        }

        windInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = updateRings()
        })

        elevBtn.setOnClickListener {
            elevIndex = (elevIndex + 1) % elevations.size
            val e = elevations[elevIndex]
            elevBtn.text = if (e > 0) "Elev: +$e%" else "Elev: $e%"
            updateRings()
        }

        ballBtn.setOnClickListener {
            powerIndex = (powerIndex + 1) % ballPowers.size
            ballBtn.text = "Ball: ${ballPowers[powerIndex]}"
            updateRings()
        }

        clubBtn.setOnClickListener {
            clubIndex = (clubIndex + 1) % myClubs.size
            clubBtn.text = myClubs[clubIndex].name
            updateRings()
        }

        toggleGridBtn.setOnClickListener {
            if (gridView.visibility == View.VISIBLE) {
                gridView.visibility = View.GONE
                toggleGridBtn.text = "Grid: OFF"
            } else {
                gridView.visibility = View.VISIBLE
                toggleGridBtn.text = "Grid: ON"
            }
        }

        colorBtn.setOnClickListener {
            colorIndex = (colorIndex + 1) % gridColors.size
            gridView.lineColor = gridColors[colorIndex]
            colorBtn.text = "Color: ${gridColorNames[colorIndex]}"
        }

        sideBtn.setOnClickListener {
            isRightSide = !isRightSide
            params.x = if (isRightSide) screenW - panelWidth - 12 else 12
            sideBtn.text = if (isRightSide) "Side: Right" else "Side: Left"
            windowManager.updateViewLayout(calcPanel, params)
        }

        val moreBtn = TextView(this).apply {
            text = "•••"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 2)
            setOnClickListener {
                settingsPanel.visibility =
                    if (settingsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        dragHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(calcPanel, params)
                    true
                }
                else -> false
            }
        }

        calcPanel.addView(dragHandle)
        calcPanel.addView(elevBtn)
        calcPanel.addView(spacer(5))
        calcPanel.addView(ballBtn)
        calcPanel.addView(spacer(5))
        calcPanel.addView(clubBtn)
        calcPanel.addView(windLabel)
        calcPanel.addView(windInput)
        calcPanel.addView(spacer(4))
        calcPanel.addView(maxRow.first)
        calcPanel.addView(midRow.first)
        calcPanel.addView(minRow.first)
        calcPanel.addView(moreBtn)
        calcPanel.addView(settingsPanel)

        updateRings()
        windowManager.addView(calcPanel, params)
    }

    private fun makePillButton(label: String): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(10, 8, 10, 8)
        background = GradientDrawable().apply {
            setColor(Color.argb(120, 0, 0, 0))
            cornerRadius = 12f
        }
    }

    private fun makeRingRow(label: String): Pair<LinearLayout, TextView> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 3, 8, 3)
        }
        val labelView = TextView(this).apply {
            text = label
            setTextColor(Color.argb(220, 210, 235, 210))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valueView = TextView(this).apply {
            text = "0.0"
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
        }
        row.addView(labelView)
        row.addView(valueView)
        return Pair(row, valueView)
    }

    private fun spacer(heightPx: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::gridView.isInitialized) windowManager.removeView(gridView)
        if (::calcPanel.isInitialized) windowManager.removeView(calcPanel)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
