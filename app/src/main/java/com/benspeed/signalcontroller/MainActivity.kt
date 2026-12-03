package com.benspeed.signalcontroller

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import android.text.InputType

class MainActivity : Activity() {
    private val bg = Color.rgb(8, 14, 29)
    private val panel = Color.rgb(18, 29, 51)
    private val mint = Color.rgb(44, 226, 184)
    private val blue = Color.rgb(39, 126, 255)
    private val prefs by lazy { getSharedPreferences("speed_limiter_profile", MODE_PRIVATE) }
    private lateinit var downloadValue: EditText
    private lateinit var uploadValue: EditText
    private lateinit var downloadUnit: Spinner
    private lateinit var uploadUnit: Spinner
    private lateinit var appList: LinearLayout
    private lateinit var status: TextView
    private val selectedApps = linkedSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        selectedApps.addAll(prefs.getStringSet("selected_apps", emptySet()) ?: emptySet())
        showLimiter()
    }

    private fun showLimiter() {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(28))
        }
        scroll.addView(root)

        root.addView(TextView(this).apply {
            text = "BEN SPEED"
            textSize = 27f
            letterSpacing = .10f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            gravity = Gravity.CENTER
        }, lp(42))
        root.addView(TextView(this).apply {
            text = "SIGNAL LIMITER"
            textSize = 12f
            letterSpacing = .28f
            setTextColor(mint)
            gravity = Gravity.CENTER
        }, lp(28))

        val hero = card()
        hero.addView(TextView(this).apply {
            text = "NETWORK CONTROL"
            textSize = 11f
            letterSpacing = .16f
            setTextColor(mint)
            gravity = Gravity.CENTER
        }, lp(25))
        hero.addView(TextView(this).apply {
            text = "Control your data profile"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }, lp(38))
        hero.addView(TextView(this).apply {
            text = "Choose apps and configure download / upload targets."
            textSize = 12f
            setTextColor(Color.rgb(174, 190, 215))
            gravity = Gravity.CENTER
        }, lp(28))
        root.addView(hero, lp(126, top = 18))

        root.addView(sectionTitle("DOWNLOAD LIMIT"))
        val downCard = card().apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        downloadValue = numberField(prefs.getString("download_value", "256") ?: "256", "Enter download limit")
        downloadUnit = unitSpinner(prefs.getString("download_unit", "KB/s") ?: "KB/s")
        downCard.addView(downloadValue, LinearLayout.LayoutParams(0, dp(54), 1f))
        downCard.addView(downloadUnit, LinearLayout.LayoutParams(dp(112), dp(54)).apply { leftMargin = dp(10) })
        root.addView(downCard, lp(78))

        root.addView(sectionTitle("UPLOAD LIMIT"))
        val upCard = card().apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        uploadValue = numberField(prefs.getString("upload_value", "128") ?: "128", "Enter upload limit")
        uploadUnit = unitSpinner(prefs.getString("upload_unit", "KB/s") ?: "KB/s")
        upCard.addView(uploadValue, LinearLayout.LayoutParams(0, dp(54), 1f))
        upCard.addView(uploadUnit, LinearLayout.LayoutParams(dp(112), dp(54)).apply { leftMargin = dp(10) })
        root.addView(upCard, lp(78))

        val appHeader = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
        }
        appHeader.addView(sectionTitle("SELECT APPS"), LinearLayout.LayoutParams(0, dp(38), 1f))
        appHeader.addView(TextView(this).apply {
            text = "SELECT ALL"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(mint)
            setPadding(dp(10), dp(8), dp(4), dp(8))
            setOnClickListener { selectAllApps() }
        })
        root.addView(appHeader, lp(38, top = 10))

        val appCard = card()
        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        appCard.addView(appList)
        root.addView(appCard, lp(-2))
        loadLaunchableApps()

        status = TextView(this).apply {
            text = "READY · PROFILE NOT ACTIVE"
            textSize = 11f
            letterSpacing = .08f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 205, 104))
        }
        root.addView(status, lp(38, top = 12))

        root.addView(raisedButton("START LIMITER", mint, Color.rgb(5, 39, 42)) {
            saveProfile()
            requestVpnProtection()
        }, lp(58, top = 8))
        root.addView(raisedButton("STOP VPN", Color.rgb(41, 62, 91), Color.WHITE) {
            stopService(Intent(this, AdProtectionVpnService::class.java).setAction(AdProtectionVpnService.ACTION_STOP))
            status.text = "VPN STOPPED · SPEED LIMITER NOT ACTIVE"
        }, lp(50, top = 8))

        root.addView(raisedButton("RESET PROFILE", Color.rgb(41, 62, 91), Color.WHITE) {
            downloadValue.setText("256")
            uploadValue.setText("128")
            downloadUnit.setSelection(0)
            uploadUnit.setSelection(0)
            selectedApps.clear()
            for (i in 0 until appList.childCount) {
                (appList.getChildAt(i) as? CheckBox)?.isChecked = false
            }
            status.text = "PROFILE RESET"
        }, lp(54, top = 10))

        root.addView(TextView(this).apply {
            text = "Units: KB/s and MB/s. 2 Mbps is approximately 256 KB/s. Actual speed control requires a supported traffic-shaping engine and may vary by Android device."
            textSize = 11f
            setTextColor(Color.rgb(135, 153, 180))
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(14), dp(8), dp(8))
        }, lp(-2, top = 10))

        setContentView(scroll)
    }


    private fun requestVpnProtection() {
        val prepare = VpnService.prepare(this)
        if (prepare != null) startActivityForResult(prepare, VPN_REQUEST)
        else startProtectionService()
    }

    @Deprecated("Deprecated by Android but retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VPN_REQUEST) {
            if (resultCode == RESULT_OK) startProtectionService()
            else status.text = "VPN PERMISSION DENIED"
        }
    }

    private fun startProtectionService() {
        val intent = Intent(this, AdProtectionVpnService::class.java).setAction(AdProtectionVpnService.ACTION_START)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        status.text = "VPN PROTECTION ACTIVE · SPEED SHAPING NOT ACTIVE"
        AlertDialog.Builder(this)
            .setTitle("VPN protection active")
            .setMessage("Android VPN protection is connected. The key icon should appear in the status bar. Speed limits are saved, but traffic shaping is not yet active.")
            .setPositiveButton("OK", null)
            .show()
    }

    companion object { private const val VPN_REQUEST = 1001 }

    private fun loadLaunchableApps() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }

        if (apps.isEmpty()) {
            appList.addView(TextView(this).apply {
                text = "No launchable apps found."
                setTextColor(Color.LTGRAY)
                setPadding(dp(8), dp(12), dp(8), dp(12))
            })
            return
        }
        apps.forEachIndexed { index, info ->
            val pkg = info.activityInfo.packageName
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(7), dp(4), dp(7))
            }
            val icon = ImageView(this).apply {
                setImageDrawable(info.loadIcon(packageManager))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(34), dp(34)))
            val check = CheckBox(this).apply {
                text = info.loadLabel(packageManager)
                textSize = 14f
                setTextColor(Color.WHITE)
                buttonTintList = android.content.res.ColorStateList.valueOf(mint)
                isChecked = selectedApps.contains(pkg)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedApps.add(pkg) else selectedApps.remove(pkg)
                }
            }
            row.addView(check, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(8) })
            appList.addView(row)
            if (index != apps.lastIndex) appList.addView(View(this).apply {
                setBackgroundColor(Color.rgb(36, 50, 75))
            }, LinearLayout.LayoutParams(-1, dp(1)))
        }
    }

    private fun selectAllApps() {
        for (i in 0 until appList.childCount) {
            val row = appList.getChildAt(i) as? LinearLayout ?: continue
            for (j in 0 until row.childCount) {
                val child = row.getChildAt(j)
                if (child is CheckBox) child.isChecked = true
            }
        }
    }

    private fun saveProfile() {
        prefs.edit()
            .putString("download_value", downloadValue.text.toString().trim())
            .putString("download_unit", downloadUnit.selectedItem.toString())
            .putString("upload_value", uploadValue.text.toString().trim())
            .putString("upload_unit", uploadUnit.selectedItem.toString())
            .putStringSet("selected_apps", selectedApps.toSet())
            .apply()
    }

    private fun numberField(value: String, hintText: String) = EditText(this).apply {
        setText(value)
        hint = hintText
        textSize = 16f
        setTextColor(Color.WHITE)
        setHintTextColor(Color.rgb(135, 153, 180))
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        setPadding(dp(14), 0, dp(10), 0)
        background = rounded(Color.rgb(8, 17, 34), dp(14))
        setSingleLine(true)
    }

    private fun unitSpinner(selected: String) = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("KB/s", "MB/s"))
        setSelection(if (selected == "MB/s") 1 else 0)
        background = rounded(Color.rgb(29, 48, 76), dp(14))
    }

    private fun sectionTitle(label: String) = TextView(this).apply {
        text = label
        textSize = 11f
        letterSpacing = .12f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.rgb(169, 190, 220))
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(13), dp(14), dp(13))
        background = rounded(panel, dp(20))
        elevation = dp(7).toFloat()
    }

    private fun raisedButton(label: String, top: Int, bottom: Int, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 13f
        letterSpacing = .08f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(bottom)
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, shade(top))).apply {
            cornerRadius = dp(17).toFloat()
            setStroke(dp(1), Color.argb(85, 255, 255, 255))
        }
        elevation = dp(9).toFloat()
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
        setStroke(dp(1), Color.argb(55, 255, 255, 255))
    }

    private fun shade(color: Int): Int {
        val r = (Color.red(color) * .72f).toInt()
        val g = (Color.green(color) * .72f).toInt()
        val b = (Color.blue(color) * .72f).toInt()
        return Color.rgb(r, g, b)
    }

    private fun lp(height: Int, top: Int = 5) = LinearLayout.LayoutParams(-1, if (height == -2) -2 else dp(height)).apply {
        topMargin = dp(top)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
