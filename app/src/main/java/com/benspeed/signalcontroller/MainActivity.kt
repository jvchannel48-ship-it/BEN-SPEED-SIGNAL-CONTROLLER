package com.benspeed.signalcontroller

import android.app.Activity
import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var downValue: EditText
    private lateinit var upValue: EditText
    private lateinit var downUnit: Spinner
    private lateinit var upUnit: Spinner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(0xFFF4F6FA.toInt())
        }
        val title = TextView(this).apply {
            text = "BEN SPEED SIGNAL CONTROLLER"
            textSize = 22f
            setTextColor(0xFF152238.toInt())
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)
        root.addView(label("DOWNLOAD LIMIT"))
        downValue = numberInput("Enter download limit")
        downUnit = unitSpinner()
        root.addView(row(downValue, downUnit))
        root.addView(label("UPLOAD LIMIT"))
        upValue = numberInput("Enter upload limit")
        upUnit = unitSpinner()
        root.addView(row(upValue, upUnit))

        val start = Button(this).apply {
            text = "START"
            setOnClickListener {
                if (downValue.text.isNullOrBlank() || upValue.text.isNullOrBlank()) {
                    status.text = "Enter both download and upload limits."
                } else {
                    status.text = "Preview build only: packet-forwarding and traffic-shaping engine is not installed. No phone traffic is being limited."
                }
            }
        }
        root.addView(start, params())
        val stop = Button(this).apply {
            text = "STOP"
            setOnClickListener { status.text = "Controller stopped. No traffic shaping is active." }
        }
        root.addView(stop, params())

        root.addView(label("DATA USAGE DASHBOARD"))
        root.addView(info("Download used: Not measured yet"))
        root.addView(info("Upload used: Not measured yet"))
        root.addView(info("Combined usage: Not measured yet"))
        root.addView(info("Daily usage: Not measured yet"))
        status = TextView(this).apply {
            text = "Ready. This preview does not yet control device-wide network speed."
            textSize = 14f
            setTextColor(0xFF9A4D00.toInt())
            setPadding(0, 18, 0, 0)
        }
        root.addView(status)
        val note = TextView(this).apply {
            text = "Non-root Android speed limiting requires a working VPN packet-forwarding and traffic-shaping engine. Hotspot per-device controls depend on device privileges and are not included in this preview."
            textSize = 12f
            setTextColor(0xFF596579.toInt())
            setPadding(0, 20, 0, 0)
        }
        root.addView(note)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun label(value: String) = TextView(this).apply {
        text = value; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(0xFF26364D.toInt()); setPadding(0, 22, 0, 8)
    }
    private fun info(value: String) = TextView(this).apply {
        text = value; textSize = 15f; setTextColor(0xFF26364D.toInt()); setPadding(0, 8, 0, 8)
    }
    private fun numberInput(hintText: String) = EditText(this).apply {
        hint = hintText; inputType = 8194; setSingleLine(true)
    }
    private fun unitSpinner() = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("KB/s", "MB/s"))
    }
    private fun row(a: EditText, b: Spinner) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(a, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
        addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }
    private fun params() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = 8 }
}
