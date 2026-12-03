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
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("ysfm_radio", MODE_PRIVATE) }
    private lateinit var statusText: TextView
    private lateinit var songText: TextView
    private lateinit var playButton: Button
    private lateinit var homePage: ScrollView
    private lateinit var settingsPage: ScrollView
    private lateinit var qualitySummary: TextView
    private lateinit var autoQualityButton: Button
    private lateinit var standardQualityButton: Button
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            if (::statusText.isInitialized) {
                val playing = prefs.getBoolean("playing", false)
                val buffering = prefs.getBoolean("buffering", false)
                statusText.text = when {
                    buffering -> "RECONNECTING · WAITING FOR NETWORK"
                    playing -> "RADIO PLAYING · YS FM 107.1"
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
            setBackgroundColor(Color.rgb(10, 17, 32))
        }
        homePage = buildHomePage()
        settingsPage = buildSettingsPage()
        val pages = FrameLayout(this).apply {
            addView(homePage, ViewGroup.LayoutParams(-1, -1))
            addView(settingsPage, ViewGroup.LayoutParams(-1, -1))
        }
        root.addView(pages, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 8)
            setBackgroundColor(Color.rgb(17, 28, 48))
        }
        val home = navButton("HOME") { showTab(false) }
        val settings = navButton("SETTINGS") { showTab(true) }
        nav.addView(home, LinearLayout.LayoutParams(0, dp(52), 1f))
        nav.addView(settings, LinearLayout.LayoutParams(0, dp(52), 1f))
        root.addView(nav, LinearLayout.LayoutParams(-1, dp(68)))
        setContentView(root)
        showTab(false)
        updateQualityButtons()
    }

    private fun buildHomePage(): ScrollView {
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(32), dp(24), dp(24))
        }
        content.addView(label("YS FM 107.1", 30f, Color.WHITE, true), params())
        content.addView(label("YOUR HOME OF ROMANTIC MUSIC", 13f, Color.LTGRAY), params())
        content.addView(label("● LIVE RADIO", 16f, Color.RED, true), params(30))
        songText = label("Your Home of Romantic Music", 18f, Color.WHITE, true)
        content.addView(songText, params(24))
        statusText = label("READY TO PLAY", 12f, Color.LTGRAY)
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
        content.addView(Button(this).apply {
            text = "STOP RADIO"
            setOnClickListener {
                startService(Intent(this@MainActivity, YsFmPlaybackService::class.java).setAction(YsFmPlaybackService.ACTION_STOP))
            }
        }, params(10))
        content.addView(label(
            "Background playback stays active while you use Facebook or lock your screen. Keep the YS FM notification enabled for quick play and pause controls.",
            13f, Color.LTGRAY
        ), params(30))
        scroll.addView(content)
        return scroll
    }

    private fun buildSettingsPage(): ScrollView {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(24))
        }
        content.addView(label("SETTINGS", 26f, Color.WHITE, true), params())
        content.addView(label("Audio Quality / Bitrate", 19f, Color.WHITE, true), params(28))
        content.addView(label(
            "Piliin kung paano gagamitin ang audio quality. Ang aktuwal na bitrate ay nakadepende rin sa available na stream source.",
            13f, Color.LTGRAY
        ), params(8))
        autoQualityButton = Button(this).apply {
            text = "AUTO · 64–128 kbps"
            setOnClickListener {
                prefs.edit().putString("audio_quality", "auto").apply()
                updateQualityButtons()
            }
        }
        content.addView(autoQualityButton, params(18))
        standardQualityButton = Button(this).apply {
            text = "NORMAL / STANDARD · 64–96 kbps"
            setOnClickListener {
                prefs.edit().putString("audio_quality", "standard").apply()
                updateQualityButtons()
            }
        }
        content.addView(standardQualityButton, params(10))
        qualitySummary = label("", 13f, Color.LTGRAY)
        content.addView(qualitySummary, params(14))
        content.addView(label(
            "AUTO: target range 64–128 kbps, para sa pag-adjust batay sa network kapag may stream variants. NORMAL: target range 64–96 kbps para makatipid sa mobile data.",
            13f, Color.LTGRAY
        ), params(14))
        content.addView(label(
            "Note: Ang kasalukuyang YS FM playlist at DZMM source ay nagbibigay ng audio URL na may sariling bitrate. Hindi pa sila nagbibigay ng magkakahiwalay na 64/96/128 kbps stream variants, kaya ang pagpili rito ay sine-save bilang preference at hindi nito kino-convert ang source audio.",
            12f, Color.rgb(255, 190, 120)
        ), params(22))
        val scroll = ScrollView(this)
        scroll.addView(content)
        return scroll
    }

    private fun updateQualityButtons() {
        if (!::qualitySummary.isInitialized) return
        val auto = prefs.getString("audio_quality", "auto") != "standard"
        autoQualityButton.isEnabled = !auto
        standardQualityButton.isEnabled = auto
        qualitySummary.text = if (auto) "Selected: AUTO · 64–128 kbps" else "Selected: NORMAL / STANDARD · 64–96 kbps"
    }

    private fun showTab(settings: Boolean) {
        homePage.visibility = if (settings) View.GONE else View.VISIBLE
        settingsPage.visibility = if (settings) View.VISIBLE else View.GONE
    }

    private fun navButton(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        textSize = 12f
        setOnClickListener { action() }
    }

    private fun label(textValue: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = textValue
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2026)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun params(top: Int = 8) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    override fun onDestroy() {
        handler.removeCallbacks(refresh)
        super.onDestroy()
    }
}
