package com.benspeed.signalcontroller

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var dnsStatus: TextView
    private var currentTab = "HOME"
    private val prefs by lazy { getSharedPreferences("ben_settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showTab("HOME")
    }

    private fun showTab(tab: String) {
        currentTab = tab
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 22, 20, 20)
            setBackgroundColor(0xFFF4F6FA.toInt())
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "BEN SPEED SIGNAL CONTROLLER"
            textSize = 21f
            setTextColor(0xFF152238.toInt())
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)
        root.addView(info("Protection • DNS safety • Network tools"))
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf("HOME", "PROTECT", "APPS", "NETWORK").forEach { name ->
            val b = Button(this).apply {
                text = name
                textSize = 10f
                setOnClickListener { showTab(name) }
            }
            tabs.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(tabs)
        root.addView(divider())
        when (tab) {
            "HOME" -> buildHome(content)
            "PROTECT" -> buildProtection(content)
            "APPS" -> buildApps(content)
            "NETWORK" -> buildNetwork(content)
        }
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun buildHome(parent: LinearLayout) {
        parent.addView(label("AI ADS SMART BOOST"))
        parent.addView(info("One tap to start local DNS ad and tracker protection. This is DNS filtering, not an AI model or a full VPN location service."))
        val boost = Button(this).apply {
            text = "⚡ AI ADS SMART BOOST — ONE TAP"
            textSize = 15f
            setOnClickListener { requestProtection() }
        }
        parent.addView(boost, params())
        parent.addView(label("PROTECTION STATUS"))
        status = info(if (prefs.getBoolean("protection_on", false)) "Protection setting: ON" else "Protection setting: OFF")
        parent.addView(status)
        parent.addView(info("When active, DNS filtering applies to Wi-Fi and mobile data for the selected apps (or all apps if none are selected)."))
        parent.addView(label("DNS PROVIDER"))
        parent.addView(info(if (prefs.getString("dns_provider", "adguard") == "google") "Google DNS selected" else "AdGuard DNS selected"))
        parent.addView(label("IMPORTANT"))
        parent.addView(info("DNS filtering can block many ad and tracker domains. Ads built into drama/video streams, in-app first-party ads, and apps using private DNS-over-HTTPS may still appear."))
    }

    private fun buildProtection(parent: LinearLayout) {
        parent.addView(label("ADBLOCK PROTECTION"))
        val enabled = Switch(this).apply {
            text = "Protection ON / OFF"
            textSize = 17f
            isChecked = prefs.getBoolean("protection_on", false)
            setOnCheckedChangeListener { _, checked ->
                if (checked) requestProtection() else stopProtection()
            }
        }
        parent.addView(enabled, params())
        parent.addView(label("NETWORK COVERAGE"))
        parent.addView(info("Wi-Fi: protected while the local VPN is active"))
        parent.addView(info("Mobile data: protected while the local VPN is active"))
        parent.addView(info("Android VPN mode covers both network types together. Separate Wi-Fi-only and data-only switching is not enabled in this build."))
        parent.addView(label("DNS FILTER"))
        parent.addView(info("Blocks a built-in starter list of known advertising and tracking domains. The list is intentionally conservative."))
        parent.addView(info("Protection requires Android VPN permission. Android will show a system permission prompt before activation."))
    }

    private fun buildApps(parent: LinearLayout) {
        parent.addView(label("APP PROTECTION CONTROL"))
        parent.addView(info("Choose which installed apps use BEN DNS protection. If none are selected, protection covers all apps."))
        val selected = prefs.getStringSet("protected_apps", emptySet()) ?: emptySet()
        parent.addView(info("Selected apps: ${selected.size}"))
        val choose = Button(this).apply {
            text = "SELECT APPS TO PROTECT"
            setOnClickListener { showAppPicker() }
        }
        parent.addView(choose, params())
        parent.addView(info("Only apps using Android system DNS are filtered. Some apps use their own encrypted DNS or embedded ads and may bypass DNS blocking."))
    }

    private fun buildNetwork(parent: LinearLayout) {
        parent.addView(label("FASTER & SAFER DNS"))
        val choices = listOf("AdGuard DNS", "Google DNS")
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, choices)
            setSelection(if (prefs.getString("dns_provider", "adguard") == "google") 1 else 0)
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    prefs.edit().putString("dns_provider", if (position == 1) "google" else "adguard").apply()
                }
            }
        }
        parent.addView(spinner, params())
        parent.addView(info("Provider names are shown; raw DNS hostnames are hidden as requested."))
        dnsStatus = info("DNS latency: Not measured")
        parent.addView(dnsStatus)
        val test = Button(this).apply {
            text = "TEST DNS SPEED (ms)"
            setOnClickListener { testDns() }
        }
        parent.addView(test, params())
        parent.addView(label("VPN SERVER LOCATIONS"))
        parent.addView(info("Singapore and United States location routing are not available yet. This APK currently runs a local DNS-filtering VPN and does not change your public IP address."))
        parent.addView(info("The requested 9 server locations and their IP addresses require real, reachable VPN servers and credentials. No fake server IPs are displayed or used."))
        parent.addView(label("DATA / SPEED TOOLS"))
        parent.addView(info("This version does not claim to change carrier speed or force-stop other apps. Android does not grant a normal app permission to clear another app's private cache or force-close it."))
    }

    private fun requestProtection() {
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            startActivityForResult(prepare, VPN_REQUEST)
        } else {
            onActivityResult(VPN_REQUEST, RESULT_OK, null)
        }
    }

    @Deprecated("Deprecated by Android but retained for compatibility with supported devices")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VPN_REQUEST && resultCode == RESULT_OK) {
            val intent = Intent(this, AdProtectionVpnService::class.java).setAction(AdProtectionVpnService.ACTION_START)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            prefs.edit().putBoolean("protection_on", true).apply()
            showTab(currentTab)
        } else if (requestCode == VPN_REQUEST) {
            prefs.edit().putBoolean("protection_on", false).apply()
            showTab(currentTab)
        }
    }

    private fun stopProtection() {
        startService(Intent(this, AdProtectionVpnService::class.java).setAction(AdProtectionVpnService.ACTION_STOP))
        prefs.edit().putBoolean("protection_on", false).apply()
        showTab(currentTab)
    }

    private fun showAppPicker() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        if (apps.isEmpty()) {
            Toast.makeText(this, "No launchable apps found.", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = apps.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        val packages = apps.map { it.activityInfo.packageName }
        val selected = (prefs.getStringSet("protected_apps", emptySet()) ?: emptySet()).toMutableSet()
        val checked = BooleanArray(apps.size) { selected.contains(packages[it]) }
        AlertDialog.Builder(this)
            .setTitle("Choose protected apps")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                if (isChecked) selected.add(packages[which]) else selected.remove(packages[which])
            }
            .setPositiveButton("SAVE") { _, _ ->
                prefs.edit().putStringSet("protected_apps", selected.toSet()).apply()
                if (prefs.getBoolean("protection_on", false)) {
                    stopProtection()
                    requestProtection()
                } else showTab("APPS")
            }
            .setNegativeButton("CANCEL", null)
            .show()
    }

    private fun testDns() {
        dnsStatus.text = "Testing DNS latency…"
        val provider = prefs.getString("dns_provider", "adguard")
        val host = if (provider == "google") "8.8.8.8" else "94.140.14.14"
        thread {
            val start = System.nanoTime()
            val result = try {
                DatagramSocket().use { socket ->
                    socket.soTimeout = 2500
                    val query = byteArrayOf(0x12,0x34,0x01,0x00,0x00,0x01,0x00,0x00,0x00,0x00,0x00,0x00,0x07,0x65,0x78,0x61,0x6d,0x70,0x6c,0x65,0x03,0x63,0x6f,0x6d,0x00,0x00,0x01,0x00,0x01)
                    socket.send(DatagramPacket(query, query.size, InetAddress.getByName(host), 53))
                    val reply = DatagramPacket(ByteArray(512), 512)
                    socket.receive(reply)
                    ((System.nanoTime() - start) / 1_000_000L).toString() + " ms"
                }
            } catch (_: Exception) { "Timed out / unavailable" }
            runOnUiThread { dnsStatus.text = "DNS latency: $result" }
        }
    }

    private fun label(value: String) = TextView(this).apply {
        text = value; textSize = 15f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(0xFF26364D.toInt()); setPadding(0, 22, 0, 8)
    }
    private fun info(value: String) = TextView(this).apply {
        text = value; textSize = 14f; setTextColor(0xFF26364D.toInt()); setPadding(0, 7, 0, 7)
    }
    private fun divider() = TextView(this).apply {
        text = "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
        setTextColor(0xFFCBD3DF.toInt())
    }
    private fun params() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 8 }
    companion object { private const val VPN_REQUEST = 1001 }
}
