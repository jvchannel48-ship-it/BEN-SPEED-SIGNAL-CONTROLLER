package com.benspeed.signalcontroller

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.Locale
import kotlin.concurrent.thread

class AdProtectionVpnService : VpnService() {
    @Volatile private var running = false
    private var tunnel: ParcelFileDescriptor? = null
    private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopProtection()
            stopSelf()
            return START_NOT_STICKY
        }
        createNotificationChannel()
        val notification: Notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("BEN Protection is active")
                .setContentText("DNS ad and tracker filtering is running")
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("BEN Protection is active")
                .setContentText("DNS ad and tracker filtering is running")
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setOngoing(true)
                .build()
        }
        startForeground(NOTIFICATION_ID, notification)
        if (!running) startProtection()
        return START_STICKY
    }

    private fun startProtection() {
        try {
            val builder = Builder()
                .setSession("BEN DNS Ad Protection")
                .setMtu(1500)
                .addAddress("10.111.0.1", 32)
                .addDnsServer("10.111.0.2")
                .addRoute("10.111.0.2", 32)
            val selectedApps = getSharedPreferences("ben_settings", MODE_PRIVATE)
                .getStringSet("protected_apps", emptySet()) ?: emptySet()
            selectedApps.forEach { packageName ->
                try { builder.addAllowedApplication(packageName) } catch (_: Exception) {}
            }
            tunnel = builder.establish()
            val fd = tunnel ?: run { stopSelf(); return }
            running = true
            worker = thread(name = "ben-dns-vpn") {
                val input = FileInputStream(fd.fileDescriptor)
                val output = FileOutputStream(fd.fileDescriptor)
                val buffer = ByteArray(32767)
                while (running) {
                    try {
                        val length = input.read(buffer)
                        if (length <= 0) continue
                        val packet = buffer.copyOf(length)
                        val response = handleIpv4Dns(packet)
                        if (response != null) output.write(response)
                    } catch (_: Exception) {
                        if (running) continue
                    }
                }
            }
        } catch (_: Exception) {
            stopProtection()
            stopSelf()
        }
    }

    private fun handleIpv4Dns(packet: ByteArray): ByteArray? {
        if (packet.size < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null
        val ipHeader = (packet[0].toInt() and 0x0F) * 4
        if (ipHeader < 20 || packet.size < ipHeader + 8) return null
        if ((packet[9].toInt() and 0xFF) != 17) return null
        val udpOffset = ipHeader
        val sourcePort = u16(packet, udpOffset)
        val destPort = u16(packet, udpOffset + 2)
        if (destPort != 53) return null
        val udpLength = u16(packet, udpOffset + 4)
        if (udpLength < 8 || packet.size < udpOffset + udpLength) return null
        val dnsStart = udpOffset + 8
        val dns = packet.copyOfRange(dnsStart, udpOffset + udpLength)
        if (dns.size < 17) return null

        val domain = readQuestionName(dns).lowercase(Locale.US).trimEnd('.')
        val responseDns = if (isBlocked(domain)) {
            blockedResponse(dns)
        } else {
            forwardDns(dns)
        } ?: return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val out = ByteArray(20 + 8 + responseDns.size)
        out[0] = 0x45
        put16(out, 2, out.size)
        out[8] = 64
        out[9] = 17
        System.arraycopy(dstIp, 0, out, 12, 4)
        System.arraycopy(srcIp, 0, out, 16, 4)
        put16(out, 10, checksum(out, 0, 20))
        put16(out, 20, 53)
        put16(out, 22, sourcePort)
        put16(out, 24, 8 + responseDns.size)
        out[26] = 0
        out[27] = 0
        System.arraycopy(responseDns, 0, out, 28, responseDns.size)
        return out
    }

    private fun forwardDns(query: ByteArray): ByteArray? {
        val prefs = getSharedPreferences("ben_settings", MODE_PRIVATE)
        val server = if (prefs.getString("dns_provider", "adguard") == "google") "8.8.8.8" else "94.140.14.14"
        return try {
            DatagramSocket().use { socket ->
                protect(socket)
                socket.soTimeout = 2800
                val address = InetAddress.getByName(server)
                socket.send(DatagramPacket(query, query.size, address, 53))
                val buffer = ByteArray(4096)
                val reply = DatagramPacket(buffer, buffer.size)
                socket.receive(reply)
                buffer.copyOf(reply.length)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readQuestionName(dns: ByteArray): String {
        var p = 12
        val labels = ArrayList<String>()
        while (p < dns.size) {
            val size = dns[p].toInt() and 0xFF
            p++
            if (size == 0) break
            if ((size and 0xC0) != 0 || p + size > dns.size) return ""
            labels.add(String(dns, p, size, Charsets.US_ASCII))
            p += size
        }
        return labels.joinToString(".")
    }

    private fun isBlocked(domain: String): Boolean {
        if (domain.isBlank()) return false
        val blocked = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "adnxs.com", "adsrvr.org", "app-measurement.com",
            "adcolony.com", "applovin.com", "unityads.unity3d.com", "vungle.com",
            "chartboost.com", " ironsrc.com", "mopub.com", "inmobi.com",
            "taboola.com", "outbrain.com", "criteo.com", "scorecardresearch.com"
        )
        return blocked.any { domain == it || domain.endsWith(".$it") }
    }

    private fun blockedResponse(query: ByteArray): ByteArray? {
        if (query.size < 17) return null
        var qEnd = 12
        while (qEnd < query.size) {
            val size = query[qEnd].toInt() and 0xFF
            qEnd++
            if (size == 0) break
            if ((size and 0xC0) != 0 || qEnd + size > query.size) return null
            qEnd += size
        }
        if (qEnd + 4 > query.size) return null
        val type = u16(query, qEnd)
        val questionEnd = qEnd + 4
        val answerLength = if (type == 1) 16 else if (type == 28) 28 else 0
        val out = ByteArray(12 + (questionEnd - 12) + answerLength)
        System.arraycopy(query, 0, out, 0, questionEnd)
        out[2] = 0x81.toByte()
        out[3] = 0x80.toByte()
        put16(out, 4, 1)
        put16(out, 6, if (answerLength == 0) 0 else 1)
        put16(out, 8, 0)
        put16(out, 10, 0)
        if (answerLength > 0) {
            var p = questionEnd
            out[p++] = 0xC0.toByte(); out[p++] = 0x0C
            put16(out, p, type); p += 2
            put16(out, p, 1); p += 2
            out[p++] = 0; out[p++] = 0; out[p++] = 0; out[p++] = 30
            if (type == 1) {
                put16(out, p, 4); p += 2
                out[p] = 0; out[p + 1] = 0; out[p + 2] = 0; out[p + 3] = 0
            } else {
                put16(out, p, 16); p += 2
                for (i in 0 until 16) out[p + i] = 0
            }
        }
        return out
    }

    private fun u16(a: ByteArray, p: Int): Int = ((a[p].toInt() and 0xFF) shl 8) or (a[p + 1].toInt() and 0xFF)
    private fun put16(a: ByteArray, p: Int, value: Int) {
        a[p] = (value ushr 8).toByte()
        a[p + 1] = value.toByte()
    }
    private fun checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + length - 1) {
            sum += (((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)).toLong()
            i += 2
        }
        if (i < offset + length) sum += ((data[i].toInt() and 0xFF) shl 8).toLong()
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    private fun stopProtection() {
        running = false
        try { tunnel?.close() } catch (_: Exception) {}
        tunnel = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "BEN Protection", NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onDestroy() {
        stopProtection()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.benspeed.signalcontroller.START_PROTECTION"
        const val ACTION_STOP = "com.benspeed.signalcontroller.STOP_PROTECTION"
        private const val CHANNEL_ID = "ben_protection"
        private const val NOTIFICATION_ID = 7312
    }
}
