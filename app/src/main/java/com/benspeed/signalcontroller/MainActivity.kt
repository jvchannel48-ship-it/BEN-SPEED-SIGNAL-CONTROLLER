package com.benspeed.signalcontroller

import android.app.Activity
import android.os.Bundle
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
import android.widget.Toast

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("ben_vpn", MODE_PRIVATE) }
    private lateinit var pages: Array<ScrollView>
    private lateinit var status: TextView
    private lateinit var serverLabel: TextView
    private lateinit var connect: Button
    private val bg = Color.rgb(17, 18, 29)
    private val panel = Color.rgb(34, 35, 49)
    private val accent = Color.rgb(32, 190, 157)
    private val countries = (1..10).map { "Singapore ${it.toString().padStart(2, '0')}" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val stack = FrameLayout(this)
        pages = arrayOf(homePage(), countriesPage(), settingsPage())
        pages.forEach { stack.addView(it, FrameLayout.LayoutParams(-1, -1)); it.visibility = View.GONE }
        root.addView(stack, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(27, 28, 41))
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        listOf("⌂\nHOME", "◎\nCOUNTRIES", "⚙\nSETTINGS").forEachIndexed { i, title ->
            nav.addView(Button(this).apply {
                text = title
                textSize = 11f
                setTextColor(if (i == 0) accent else Color.LTGRAY)
                setBackgroundColor(Color.TRANSPARENT)
                setOnClickListener { showPage(i) }
            }, LinearLayout.LayoutParams(0, dp(58), 1f))
        }
        root.addView(nav)
        setContentView(root)
        showPage(0)
        refreshHome()
    }

    private fun homePage(): ScrollView {
        val c = column()
        c.addView(label("BEN VPN", 28f, Color.WHITE, true), params(24))
        c.addView(label("PRIVATE CONNECTION", 12f, Color.LTGRAY), params(2))
        status = label("● NOT CONNECTED", 15f, accent, true)
        c.addView(status, params(24))
        c.addView(panelCard("NetShield", "DNS protection interface • optional feature"), params(18))
        c.addView(label("Browsing safely from", 12f, Color.LTGRAY), params(25))
        serverLabel = label(prefs.getString("server", "Fastest Server") ?: "Fastest Server", 17f, Color.WHITE, true)
        c.addView(panelCardView(serverLabel), params(8))
        connect = Button(this).apply {
            text = "CONNECT"
            setOnClickListener {
                Toast.makeText(this@MainActivity,
                    "Walang naka-install na tunay na VPN server configuration. Pumili muna ng server na may valid endpoint at credentials.",
                    Toast.LENGTH_LONG).show()
            }
        }
        c.addView(connect, params(14))
        c.addView(Button(this).apply { text = "CHANGE SERVER"; setOnClickListener { showPage(1) } }, params(8))
        c.addView(label("Pumili ng server at protocol sa Settings. Ang server list ay mga pagpipilian lamang hanggang maidagdag ang tunay na VPN endpoints.", 12f, Color.LTGRAY), params(24))
        return scroll(c)
    }

    private fun countriesPage(): ScrollView {
        val c = column()
        c.addView(label("Countries", 25f, Color.WHITE, true), params(22))
        c.addView(label("Free locations • Singapore", 13f, Color.LTGRAY), params(6))
        c.addView(Button(this).apply {
            text = "⚡  Fastest Server"
            setOnClickListener { selectServer("Fastest Server") }
        }, params(16))
        countries.forEach { name ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(8), dp(8), dp(8))
                setBackgroundColor(panel)
            }
            row.addView(label("🇸🇬  $name", 14f, Color.WHITE), LinearLayout.LayoutParams(0, dp(48), 1f))
            row.addView(Button(this).apply {
                text = if ((prefs.getString("server", "") ?: "") == name) "SELECTED" else "SELECT"
                setOnClickListener { selectServer(name) }
            })
            c.addView(row, params(7))
        }
        c.addView(label("Server entries are placeholders; connection requires a real server address and authorized credentials.", 12f, Color.rgb(255, 190, 120)), params(18))
        return scroll(c)
    }

    private fun settingsPage(): ScrollView {
        val c = column()
        c.addView(label("Settings", 25f, Color.WHITE, true), params(22))
        c.addView(label("Tunnel Protocol", 17f, Color.WHITE, true), params(18))
        listOf("Automatic", "WireGuard", "OpenVPN").forEach { option ->
            c.addView(Button(this).apply {
                text = (if ((prefs.getString("protocol", "Automatic") ?: "Automatic") == option) "✓  " else "") + option
                setOnClickListener {
                    prefs.edit().putString("protocol", option).apply()
                    Toast.makeText(this@MainActivity, "$option selected. Kailangan pa rin ng compatible server configuration.", Toast.LENGTH_SHORT).show()
                    showPage(2)
                }
            }, params(7))
        }
        c.addView(label("Carrier Profile", 17f, Color.WHITE, true), params(24))
        listOf("Default Internet", "DITO", "Smart", "TNT").forEach { option ->
            c.addView(Button(this).apply {
                text = (if ((prefs.getString("carrier", "Default Internet") ?: "Default Internet") == option) "✓  " else "") + option
                setOnClickListener {
                    prefs.edit().putString("carrier", option).apply()
                    Toast.makeText(this@MainActivity, "$option profile selected. Gagamitin pa rin ang regular at authorized internet access.", Toast.LENGTH_SHORT).show()
                    showPage(2)
                }
            }, params(7))
        }
        c.addView(label("Ang carrier selector ay profile label lamang. Hindi ito nagbibigay ng libreng data o nag-aalis ng promo, load, o network restrictions.", 12f, Color.rgb(255, 190, 120)), params(18))
        return scroll(c)
    }

    private fun selectServer(name: String) {
        prefs.edit().putString("server", name).apply()
        if (::serverLabel.isInitialized) serverLabel.text = name
        Toast.makeText(this, "$name selected", Toast.LENGTH_SHORT).show()
        showPage(0)
    }

    private fun refreshHome() {
        if (::serverLabel.isInitialized) serverLabel.text = prefs.getString("server", "Fastest Server")
    }

    private fun showPage(index: Int) {
        pages.forEachIndexed { i, page -> page.visibility = if (i == index) View.VISIBLE else View.GONE }
        refreshHome()
    }

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), dp(24))
    }

    private fun scroll(content: View): ScrollView = ScrollView(this).apply { addView(content) }

    private fun panelCard(title: String, subtitle: String): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            setBackgroundColor(panel)
            addView(label(title, 15f, Color.WHITE, true))
            addView(label(subtitle, 11f, Color.LTGRAY), params(4))
        }
        return box
    }

    private fun panelCardView(view: View): View = LinearLayout(this).apply {
        setPadding(dp(14), dp(10), dp(14), dp(10))
        setBackgroundColor(panel)
        addView(view, LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun label(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun params(top: Int = 8) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
