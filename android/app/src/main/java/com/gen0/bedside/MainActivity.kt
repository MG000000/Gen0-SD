package com.gen0.bedside

import android.annotation.SuppressLint
import android.content.ComponentName
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import androidx.activity.ComponentActivity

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

        if (!hasNotificationListenerAccess()) {
            startActivity(android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun hasNotificationListenerAccess(): Boolean {
        val enabledListeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        val componentName = ComponentName(this, BedsideNotificationListener::class.java)
        return enabledListeners.split(':').any { it == componentName.flattenToString() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                BedsideNotificationListener.refreshCurrentTrack()
            }
        }
        webView.addJavascriptInterface(BedsideBridge(), "BedsideNative")
    }

    private fun hideSystemUI() {
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    fun updateTrack(
        title: String,
        artist: String,
        playing: Boolean,
        cover: String,
        duration: Long,
        position: Long
    ) {
        runOnUiThread {
            webView.evaluateJavascript(
                "window.updateBedsideTrack(" +
                    "${JSONObject.quote(title)}," +
                    "${JSONObject.quote(artist)}," +
                    "$playing," +
                    "${JSONObject.quote(cover)}," +
                    "$duration," +
                    "$position);",
                null
            )
        }
    }

    fun showMessage(title: String, message: String, appName: String) {
        runOnUiThread {
            webView.evaluateJavascript(
                "window.showBedsideMessage(" +
                    "${JSONObject.quote(title)}," +
                    "${JSONObject.quote(message)}," +
                    "${JSONObject.quote(appName)});",
                null
            )
        }
    }

    inner class BedsideBridge {
        @JavascriptInterface
        fun mediaControl(action: String) {
            BedsideNotificationListener.mediaControl(action)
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

        fun updateTrack(
            title: String,
            artist: String,
            playing: Boolean,
            cover: String = "",
            duration: Long = 0,
            position: Long = 0
        ) {
            companionInstance?.updateTrack(title, artist, playing, cover, duration, position)
        }

        fun showMessage(title: String, message: String, appName: String) {
            companionInstance?.showMessage(title, message, appName)
        }
    }
}
