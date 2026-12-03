package com.benspeed.signalcontroller

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class YsFmPlaybackService : MediaSessionService() {
    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val polling = AtomicBoolean(false)
    private var shouldPlay = false
    private var currentSource: String? = null
    private var lastErrorAt = 0L
    private val prefs by lazy { getSharedPreferences("ysfm_radio", MODE_PRIVATE) }
    private val pollTask = object : Runnable {
        override fun run() {
            if (shouldPlay) {
                refreshStation()
                main.postDelayed(this, 8000)
            }
        }
    }
    private var connectivity: ConnectivityManager? = null
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            main.postDelayed({ if (shouldPlay) refreshStation() }, 1200)
        }
    }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                prefs.edit().putBoolean("playing", isPlaying || shouldPlay).apply()
                prefs.edit().putBoolean("buffering", player.playbackState == Player.STATE_BUFFERING).apply()
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    shouldPlay = playWhenReady
                    prefs.edit().putBoolean("autoplay", playWhenReady).putBoolean("playing", playWhenReady).apply()
                    main.removeCallbacks(pollTask)
                    if (playWhenReady) pollTask.run()
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                prefs.edit().putBoolean("buffering", playbackState == Player.STATE_BUFFERING).apply()
                if (playbackState == Player.STATE_READY && player.playWhenReady) {
                    prefs.edit().putBoolean("playing", true).apply()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                prefs.edit().putBoolean("buffering", true).apply()
                currentSource = null
                val now = System.currentTimeMillis()
                val delay = if (now - lastErrorAt < 10000) 5000L else 1800L
                lastErrorAt = now
                main.postDelayed({ if (shouldPlay) refreshStation() }, delay)
            }
        })
        mediaSession = MediaSession.Builder(this, player).build()
        connectivity = getSystemService(ConnectivityManager::class.java)
        try { connectivity?.registerDefaultNetworkCallback(networkCallback) } catch (_: Exception) {}
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> startPlayback()
            ACTION_PAUSE -> pausePlayback()
            ACTION_STOP -> stopPlayback()
            else -> if (prefs.getBoolean("autoplay", false)) startPlayback()
        }
        return START_STICKY
    }

    private fun startPlayback() {
        shouldPlay = true
        prefs.edit().putBoolean("autoplay", true).putBoolean("playing", true).apply()
        showConnectingNotification()
        player.playWhenReady = true
        main.removeCallbacks(pollTask)
        pollTask.run()
    }

    private fun showConnectingNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(NOTIFICATION_CHANNEL, "YS FM Radio", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, NOTIFICATION_CHANNEL)
            else Notification.Builder(this)
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("YS FM 107.1")
            .setContentText("Live radio")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun pausePlayback() {
        shouldPlay = false
        prefs.edit().putBoolean("autoplay", false).putBoolean("playing", false).apply()
        main.removeCallbacks(pollTask)
        player.pause()
    }

    private fun stopPlayback() {
        pausePlayback()
        player.stop()
        player.clearMediaItems()
        currentSource = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun refreshStation() {
        if (!shouldPlay || !polling.compareAndSet(false, true)) return
        worker.execute {
            var result: JSONObject? = null
            try {
                val connection = (URL(NOW_PLAYING_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 9000
                    readTimeout = 12000
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    result = JSONObject(body)
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
                prefs.edit().putBoolean("buffering", true).apply()
            }
            main.post {
                try {
                    result?.let { applyNowPlaying(it) }
                } finally {
                    polling.set(false)
                }
            }
        }
    }

    private fun applyNowPlaying(data: JSONObject) {
        if (!shouldPlay) return
        val serverTime = data.optLong("serverTime", System.currentTimeMillis())
        if (data.optBoolean("offAir", false)) {
            prefs.edit().putString("title", "YS FM 107.1 · OFF AIR").apply()
            if (player.isPlaying) player.pause()
            return
        }
        val tracks = data.optJSONArray("tracks") ?: return
        val now = System.currentTimeMillis() + (serverTime - System.currentTimeMillis())
        var active: JSONObject? = null
        for (i in 0 until tracks.length()) {
            val track = tracks.optJSONObject(i) ?: continue
            val start = track.optLong("startAt", 0L)
            val duration = track.optDouble("duration", 0.0)
            if (now >= start && now < start + (duration * 1000.0).toLong()) {
                active = track
                break
            }
        }
        val track = active ?: return
        val source = track.optString("src", "")
        if (source.isBlank() || source == "null") return
        val normalizedSource = android.net.Uri.decode(source).lowercase()
        if (normalizedSource.contains("dreamtrackai") && normalizedSource.contains("your home of romantic music")) return
        prefs.edit().putString("title", "YS FM 107.1 · Live Radio").apply()
        if (source != currentSource || player.mediaItemCount == 0) {
            currentSource = source
            val metadata = MediaMetadata.Builder()
                .setTitle("YS FM 107.1 · Live Radio")
                .setArtist("Your Home of Romantic Music")
                .setAlbumTitle("YS FM 107.1")
                .build()
            val item = MediaItem.Builder().setUri(source).setMediaMetadata(metadata).build()
            val live = track.optBoolean("liveStream", false)
            val elapsed = if (live) 0L else (now - track.optLong("startAt", now)).coerceAtLeast(0L)
            player.setMediaItem(item, elapsed)
            player.prepare()
            player.playWhenReady = true
        } else if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
            player.prepare()
            player.playWhenReady = true
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the radio service alive when the user swipes the app away.
        if (shouldPlay) player.playWhenReady = true
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        shouldPlay = false
        main.removeCallbacksAndMessages(null)
        try { connectivity?.unregisterNetworkCallback(networkCallback) } catch (_: Exception) {}
        mediaSession?.release()
        player.release()
        worker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.benspeed.signalcontroller.action.PLAY"
        const val ACTION_PAUSE = "com.benspeed.signalcontroller.action.PAUSE"
        const val ACTION_STOP = "com.benspeed.signalcontroller.action.STOP"
        private const val NOW_PLAYING_URL = "https://more-fm-automation-system-rn2g-five.vercel.app/api/now"
        private const val NOTIFICATION_CHANNEL = "ysfm_radio_playback"
        private const val NOTIFICATION_ID = 1001
    }
}