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

    // Standard distance ratios (Min / Max distance fraction of the club)
    private data class ClubType(val label: String, val midRatio: Double, val minRatio: Double)
    private val clubTypes = listOf(
        ClubType("Driver (75%)", 0.875, 0.75),
        ClubType("Wood (75%)", 0.875, 0.75),
        ClubType("LI (75%)", 0.875, 0.75),
        ClubType("SI (50%)", 0.75, 0.50),
        ClubType("Wedge (25%)", 0.625, 0.25),
        ClubType("Rough/Sand (25%)", 0.625, 0.25)
    )
    private var clubTypeIndex = 0

    private val gridColors = listOf(
        Color.argb(200, 30, 120, 255),  // Notebook Blue
        Color.argb(190, 0, 255, 255),   // Cyan
        Color.argb(200, 0, 230, 118),   // Green
        Color.argb(190, 255, 255, 255), // White
        Color.argb(200, 255, 70, 70)    // Red
    )
    private val gridColorNames = listOf("Blue", "Cyan", "Green", "White", "Red")
    private var colorIndex = 0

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

            // 1. Main center vertical line (from top sky area down past the ball)
            canvas.drawLine(cx, h * 0.24f, cx, h * 0.78f, thinPaint)

            // 2. Upper horizontal crosshair line (for ring pull alignment)
            val upperY = h * 0.39f
            canvas.drawLine(cx - w * 0.26f, upperY, cx + w * 0.26f, upperY, thinPaint)

            // 3. Bold lower horizontal baseline (just above the ball / pullback line)
            val lowerY = h * 0.50f
            canvas.drawLine(cx - w * 0.28f, lowerY, cx + w * 0.28f, lowerY, thickPaint)

            // 4. Curl guide vertical bars across the lower portion of the screen (center + 4 each side)
            val curlTop = h * 0.62f
            val curlBottom = h * 0.78f
            val step = w * 0.115f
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
        val params = WindowManager.LayoutParams(
            270,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 12
            y = 520
        }

        // Notebook-style dark green rounded panel
        val panelBg = GradientDrawable().apply {
            setColor(Color.argb(230, 26, 78, 36))
            cornerRadius = 18f
            setStroke(2, Color.argb(180, 210, 235, 210))
        }

        calcPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg
            setPadding(16, 12, 16, 12)
        }

        // Drag handle header
        val dragHandle = TextView(this).apply {
            text = "⋮⋮  GC CALC"
            setTextColor(Color.argb(220, 220, 255, 220))
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 2, 0, 8)
        }

        // Elevation cycle button
        val elevBtn = makePillButton("Elev: 0%")

        // Club type cycle button
        val clubBtn = makePillButton(clubTypes[0].label)

        // Live Wind Input
        val windInput = EditText(this).apply {
            hint = "Wind"
            setText("4.0")
            setHintTextColor(Color.argb(180, 210, 230, 210))
            setTextColor(Color.WHITE)
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = null
            setPadding(0, 6, 0, 2)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        // Max / Mid / Min readouts
        val maxRow = makeRingRow("Max")
        val midRow = makeRingRow("Mid")
        val minRow = makeRingRow("Min")

        // Expandable settings container (••• menu)
        val settingsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 8, 0, 4)
        }

        val wprLabel = TextView(this).apply {
            text = "Max WPR:"
            setTextColor(Color.argb(220, 220, 240, 220))
            textSize = 11f
            gravity = Gravity.CENTER
        }

        val wprInput = EditText(this).apply {
            hint = "e.g. 2.0"
            setText("2.0")
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.argb(120, 0, 0, 0))
                cornerRadius = 10f
            }
            setPadding(8, 6, 8, 6)
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        }

        val toggleGridBtn = makePillButton("Grid: ON")
        val colorBtn = makePillButton("Color: Blue")

        settingsPanel.addView(wprLabel)
        settingsPanel.addView(wprInput)
        settingsPanel.addView(spacer(6))
        settingsPanel.addView(toggleGridBtn)
        settingsPanel.addView(spacer(6))
        settingsPanel.addView(colorBtn)

        // Live recalculation helper
        fun updateRings() {
            val wind = windInput.text.toString().toDoubleOrNull() ?: 0.0
            val wpr = wprInput.text.toString().toDoubleOrNull() ?: 0.0
            val elev = elevations[elevIndex]
            val club = clubTypes[clubTypeIndex]

            if (wpr <= 0.0) {
                maxRow.second.text = "--"
                midRow.second.text = "--"
                minRow.second.text = "--"
                return
            }

            val effWind = wind * (1.0 + elev / 100.0)
            val maxRings = effWind / wpr
            val midRings = maxRings * club.midRatio
            val minRings = maxRings * club.minRatio

            maxRow.second.text = String.format(Locale.US, "%.1f", maxRings)
            midRow.second.text = String.format(Locale.US, "%.1f", midRings)
            minRow.second.text = String.format(Locale.US, "%.1f", minRings)
        }

        val liveWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = updateRings()
        }
        windInput.addTextChangedListener(liveWatcher)
        wprInput.addTextChangedListener(liveWatcher)

        elevBtn.setOnClickListener {
            elevIndex = (elevIndex + 1) % elevations.size
            val e = elevations[elevIndex]
            elevBtn.text = if (e > 0) "Elev: +$e%" else "Elev: $e%"
            updateRings()
        }

        clubBtn.setOnClickListener {
            clubTypeIndex = (clubTypeIndex + 1) % clubTypes.size
            clubBtn.text = clubTypes[clubTypeIndex].label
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

        // ••• Toggle Button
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

        // Dragging support on the header handle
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

        // Assemble sidebar
        calcPanel.addView(dragHandle)
        calcPanel.addView(elevBtn)
        calcPanel.addView(spacer(6))
        calcPanel.addView(clubBtn)
        calcPanel.addView(windInput)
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
