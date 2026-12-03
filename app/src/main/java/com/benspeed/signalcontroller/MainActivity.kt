package com.benspeed.signalcontroller

import android.app.Activity
import android.app.DownloadManager
import android.app.ProgressDialog
import android.content.*
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.*
import android.view.Gravity
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val dark = Color.rgb(18, 19, 30)
    private val panel = Color.rgb(37, 39, 53)
    private val mint = Color.rgb(45, 210, 174)
    private lateinit var networkStatus: TextView
    private lateinit var playerStatus: TextView
    private lateinit var playButton: Button
    private var downloadId = -1L
    private var latestApkUrl: String? = null
    private var latestVersion = 0
    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
            if (id == downloadId) installDownloadedApk()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = dark
        window.navigationBarColor = dark
        registerReceiver(downloadReceiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE))
        showHome()
        updateNetworkStatus()
        main.post(networkLoop)
        checkForUpdate(true)
    }

    private fun showHome() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(28), dp(22), dp(18))
            setBackgroundColor(dark)
        }
        root.addView(TextView(this).apply {
            text = "YS FM 107.1"
            textSize = 29f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD)
        }, lp(58))
        root.addView(TextView(this).apply {
            text = "YOUR HOME OF ROMANTIC MUSIC"
            textSize = 11f
            letterSpacing = .12f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }, lp(30))
        networkStatus = TextView(this).apply {
            text = "● CHECKING CONNECTION"
            textSize = 14f
            setTextColor(mint)
            gravity = Gravity.CENTER
        }
        root.addView(networkStatus, lp(58))
        playerStatus = TextView(this).apply {
            text = "READY TO PLAY"
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        root.addView(playerStatus, lp(34))
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(22), dp(18), dp(22))
            setBackgroundColor(panel)
        }
        card.addView(TextView(this).apply {
            text = "LIVE RADIO"
            textSize = 12f
            setTextColor(mint)
            gravity = Gravity.CENTER
        }, lp(30))
        card.addView(TextView(this).apply {
            text = "107.1"
            textSize = 54f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD)
        }, lp(82))
        card.addView(TextView(this).apply {
            text = "Streaming from YS FM"
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }, lp(28))
        root.addView(card, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(12); bottomMargin = dp(18) })
        playButton = Button(this).apply {
            text = "▶  PLAY LIVE"
            setOnClickListener { togglePlayback() }
        }
        root.addView(playButton, lp(54))
        root.addView(Button(this).apply {
            text = "CHECK FOR UPDATES"
            setOnClickListener { checkForUpdate(false) }
        }, lp(50))
        root.addView(Button(this).apply {
            text = "EXIT"
            setOnClickListener { stopService(Intent(this@MainActivity, YsFmPlaybackService::class.java)); finishAffinity() }
        }, lp(50))
        setContentView(root)
    }

    private fun togglePlayback() {
        val prefs = getSharedPreferences("ysfm_radio", MODE_PRIVATE)
        val playing = prefs.getBoolean("autoplay", false)
        val action = if (playing) YsFmPlaybackService.ACTION_PAUSE else YsFmPlaybackService.ACTION_PLAY
        startService(Intent(this, YsFmPlaybackService::class.java).setAction(action))
        playButton.text = if (playing) "▶  PLAY LIVE" else "Ⅱ  PAUSE"
        playerStatus.text = if (playing) "RADIO PAUSED" else "CONNECTING TO LIVE RADIO"
    }

    private fun updateNetworkStatus() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val network = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(network)
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        networkStatus.text = if (online) "● ONLINE" else "● YOU'RE OFFLINE"
        networkStatus.setTextColor(if (online) mint else Color.rgb(255, 120, 120))
        if (!online) playerStatus.text = "You're offline. Check your internet connection."
        else if (getSharedPreferences("ysfm_radio", MODE_PRIVATE).getBoolean("playing", false)) playerStatus.text = "LIVE RADIO"
    }

    private val networkLoop = object : Runnable {
        override fun run() { updateNetworkStatus(); main.postDelayed(this, 5000) }
    }

    private fun checkForUpdate(showCurrent: Boolean) {
        val dialog = ProgressDialog(this).apply {
            setMessage("Checking for updates…")
            setCancelable(false)
            show()
        }
        worker.execute {
            try {
                val connection = URL("https://api.github.com/repos/jvchannel48-ship-it/BEN-SPEED-SIGNAL-CONTROLLER/releases/latest")
                    .openConnection() as HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                connection.disconnect()
                val tag = json.optString("tag_name", "")
                val number = tag.substringAfterLast("v", "0").toIntOrNull() ?: 0
                val assets = json.optJSONArray("assets")
                var apk: String? = null
                if (assets != null) for (i in 0 until assets.length()) {
                    val item = assets.getJSONObject(i)
                    if (item.optString("name").endsWith(".apk")) { apk = item.optString("browser_download_url"); break }
                }
                main.post {
                    dialog.dismiss()
                    if (apk != null && number > BuildConfig.VERSION_CODE) {
                        latestVersion = number
                        latestApkUrl = apk
                        showUpdateDialog(tag)
                    } else if (showCurrent) {
                        Toast.makeText(this, "You're using the latest version.", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (_: Exception) {
                main.post {
                    dialog.dismiss()
                    if (showCurrent) Toast.makeText(this, "Update check unavailable. Please try again later.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showUpdateDialog(version: String) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(12), dp(22), dp(8))
            addView(TextView(this@MainActivity).apply {
                text = "A new version is ready"
                textSize = 20f
                setTextColor(Color.WHITE)
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            addView(TextView(this@MainActivity).apply {
                text = "YS FM app update $version is available. Update now to get the latest features."
                textSize = 14f
                setTextColor(Color.LTGRAY)
            }, lp(58))
        }
        android.app.AlertDialog.Builder(this)
            .setView(box)
            .setPositiveButton("UPDATE NOW") { _, _ -> downloadUpdate() }
            .setNegativeButton("LATER", null)
            .setCancelable(false)
            .show()
    }

    private fun downloadUpdate() {
        val url = latestApkUrl ?: return
        try {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle("YS FM app update")
                .setDescription("Downloading update…")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, "ysfm-update.apk")
            downloadId = (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, "Downloading update. Check the download notification for progress.", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to start the update download.", Toast.LENGTH_LONG).show()
        }
    }

    private fun installDownloadedApk() {
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val uri = manager.getUriForDownloadedFile(downloadId) ?: return
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(intent) } catch (_: Exception) {
            Toast.makeText(this, "Open the downloaded APK to install the update.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        try { unregisterReceiver(downloadReceiver) } catch (_: Exception) {}
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun lp(height: Int) = LinearLayout.LayoutParams(-1, dp(height)).apply { topMargin = dp(5) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
