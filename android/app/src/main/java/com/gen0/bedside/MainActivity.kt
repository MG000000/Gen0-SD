package com.gen0.bedside

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUI()
        setContentView(R.layout.activity_main)

        companionInstance = this
        webView = findViewById(R.id.webView)
        setupWebView()
        webView.loadUrl("file:///android_asset/index.html")

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                100
            )
        }

        startActivity(
            android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.webViewClient = WebViewClient()
    }

    private fun hideSystemUI() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    fun updateTrack(title: String, artist: String, playing: Boolean) {
        runOnUiThread {
            val safeTitle = title.replace("\\", "\\\\").replace("'", "\\'")
            val safeArtist = artist.replace("\\", "\\\\").replace("'", "\\'")
            webView.evaluateJavascript(
                "window.updateBedsideTrack('$safeTitle','$safeArtist',$playing);",
                null
            )
        }
    }

    fun showMessage(title: String, message: String) {
        runOnUiThread {
            val safeTitle = title.replace("\\", "\\\\").replace("'", "\\'")
            val safeMessage = message.replace("\\", "\\\\").replace("'", "\\'")
            webView.evaluateJavascript(
                "window.showBedsideMessage('$safeTitle','$safeMessage');",
                null
            )
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemUI()
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "Bedside:KeepAwake"
        )
        wakeLock?.acquire()
    }

    override fun onPause() {
        wakeLock?.release()
        wakeLock = null
        super.onPause()
    }

    override fun onDestroy() {
        if (companionInstance === this) companionInstance = null
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private var companionInstance: MainActivity? = null

        fun updateTrack(title: String, artist: String, playing: Boolean) {
            companionInstance?.updateTrack(title, artist, playing)
        }

        fun showMessage(title: String, message: String) {
            companionInstance?.showMessage(title, message)
        }
    }
}
