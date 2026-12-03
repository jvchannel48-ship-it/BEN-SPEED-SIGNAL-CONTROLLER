package com.benspeed.signalcontroller

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("ysfm_radio", MODE_PRIVATE) }
    private lateinit var statusText: TextView
    private lateinit var songText: TextView
    private lateinit var playButton: Button
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            if (::statusText.isInitialized) {
                val playing = prefs.getBoolean("playing", false)
                val buffering = prefs.getBoolean("buffering", false)
                statusText.text = when {
                    buffering -> "RECONNECTING · WAITING FOR NETWORK"
                    playing -> "● LIVE · YS FM 107.1"
                    else -> "READY TO PLAY"
                }
                statusText.setTextColor(if (playing && !buffering) Color.RED else Color.LTGRAY)
                songText.text = prefs.getString("title", "Your Home of Romantic Music") ?: "Your Home of Romantic Music"
                playButton.text = if (playing) "PAUSE RADIO" else "PLAY LIVE RADIO"
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refresh)
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 32, 24, 24)
            setBackgroundColor(Color.rgb(10, 17, 32))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val brand = TextView(this).apply {
            text = "YS FM 107.1"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        content.addView(brand, params())
        val tagline = TextView(this).apply {
            text = "YOUR HOME OF ROMANTIC MUSIC"
            textSize = 13f
            letterSpacing = 0.12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        content.addView(tagline, params())
        content.addView(TextView(this).apply {
            text = "● LIVE RADIO"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.RED)
            gravity = Gravity.CENTER
        }, params(30))
        songText = TextView(this).apply {
            text = "Your Home of Romantic Music"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        content.addView(songText, params(24))
        statusText = TextView(this).apply {
            text = "READY TO PLAY"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        content.addView(statusText, params(12))

        playButton = Button(this).apply {
            text = "PLAY LIVE RADIO"
            textSize = 16f
            setOnClickListener {
                if (prefs.getBoolean("playing", false)) {
                    startService(Intent(this@MainActivity, YsFmPlaybackService::class.java).setAction(YsFmPlaybackService.ACTION_PAUSE))
                } else {
                    val intent = Intent(this@MainActivity, YsFmPlaybackService::class.java).setAction(YsFmPlaybackService.ACTION_PLAY)
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
                }
            }
        }
        content.addView(playButton, params(26))
        val stopButton = Button(this).apply {
            text = "STOP RADIO"
            setOnClickListener {
                startService(Intent(this@MainActivity, YsFmPlaybackService::class.java).setAction(YsFmPlaybackService.ACTION_STOP))
            }
        }
        content.addView(stopButton, params(10))
        content.addView(TextView(this).apply {
            text = "Background playback stays active while you use Facebook or lock your screen. Keep the YS FM notification enabled for quick play and pause controls."
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }, params(30))
        root.addView(content, LinearLayout.LayoutParams(-1, -2))
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2026)
        }
    }

    private fun params(top: Int = 8) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = top }

    override fun onDestroy() {
        handler.removeCallbacks(refresh)
        super.onDestroy()
    }
}