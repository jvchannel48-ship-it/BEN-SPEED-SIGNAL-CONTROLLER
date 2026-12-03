package com.benspeed.signalcontroller

import android.app.Activity
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.view.Gravity

class MainActivity : Activity() {
    private val homeUrl = "https://more-fm-automation-system-rn2g-five.vercel.app/"
    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var errorPanel: LinearLayout
    private lateinit var errorText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(12, 14, 25)
        window.navigationBarColor = Color.rgb(12, 14, 25)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(createWebViewForCookies(), true)
        buildScreen()
        if (savedInstanceState == null) {
            loadHome()
        } else {
            webView.restoreState(savedInstanceState)
            if (webView.url.isNullOrBlank()) loadHome()
        }
    }

    // A short-lived WebView lets Android apply the third-party cookie policy before
    // the main view is initialized. It is immediately destroyed.
    private fun createWebViewForCookies(): WebView = WebView(this).also { it.destroy() }

    private fun buildScreen() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(12, 14, 25)) }
        webView = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            settings.mediaPlaybackRequiresUserGesture = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            isVerticalScrollBarEnabled = false
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress.progress = newProgress
                    progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    return uri.scheme != "https" && uri.scheme != "http"
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    errorPanel.visibility = View.GONE
                    progress.visibility = View.VISIBLE
                    progress.progress = 5
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    progress.progress = 100
                    progress.visibility = View.GONE
                    errorPanel.visibility = View.GONE
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) showError(
                        if (isOnline()) "The YS FM website could not be loaded. Please try again." 
                        else "YOU'RE OFFLINE. Connect to the internet, then tap Retry."
                    )
                }

                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: android.webkit.WebResourceResponse) {
                    if (request.isForMainFrame && errorResponse.statusCode >= 500) {
                        showError("YS FM is temporarily unavailable. Please try again.")
                    }
                }
            }
        }
        root.addView(webView, FrameLayout.LayoutParams(-1, -1))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(33, 196, 160))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
            visibility = View.GONE
        }
        root.addView(progress, FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP))

        errorPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
            setBackgroundColor(Color.rgb(12, 14, 25))
            visibility = View.GONE
            errorText = TextView(this@MainActivity).apply {
                text = "Unable to load YS FM."
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
            }
            addView(errorText, LinearLayout.LayoutParams(-1, dp(90)))
            addView(Button(this@MainActivity).apply {
                text = "RETRY"
                setOnClickListener { loadHome() }
            })
        }
        root.addView(errorPanel, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }

    private fun loadHome() {
        errorPanel.visibility = View.GONE
        if (!isOnline()) {
            showError("YOU'RE OFFLINE. Connect to the internet, then tap Retry.")
            return
        }
        webView.loadUrl(homeUrl)
    }

    private fun showError(message: String) {
        runOnUiThread {
            errorText.text = message
            errorPanel.visibility = View.VISIBLE
            progress.visibility = View.GONE
        }
    }

    private fun isOnline(): Boolean {
        val manager = getSystemService(ConnectivityManager::class.java)
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = WebViewClient()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
