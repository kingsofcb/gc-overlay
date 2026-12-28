package com.example.gcoverlay

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val statusText = TextView(this).apply {
            text = "Ready to start overlay"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 48)
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            fitsSystemWindows = true
            setPadding(64, 64, 64, 64)
        }

        val startBtn = Button(this).apply {
            text = "Start Overlay"
            textSize = 16f
        }
        val stopBtn = Button(this).apply {
            text = "Stop Overlay"
            textSize = 16f
        }

        startBtn.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
                Toast.makeText(this, "Turn on 'Appear on top' then tap Start again", Toast.LENGTH_LONG).show()
            } else {
                try {
                    val serviceIntent = Intent(this, OverlayService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                    statusText.text = "Overlay started!"
                } catch (e: Exception) {
                    statusText.text = "Error: ${e.message}"
                }
            }
        }

        stopBtn.setOnClickListener {
            stopService(Intent(this, OverlayService::class.java))
            statusText.text = "Overlay stopped"
        }

        layout.addView(statusText)
        layout.addView(startBtn)
        layout.addView(stopBtn)
        setContentView(layout)
    }
}
