package com.gen0.bedside

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.telecom.TelecomManager
import android.app.role.RoleManager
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
                BedsideCallController.publishCurrentCall()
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

    fun showCall(visible: Boolean, number: String, state: String) {
        runOnUiThread {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(visible)
                setTurnScreenOn(visible)
            }
            webView.evaluateJavascript(
                "window.showBedsideCall($visible," +
                    "${JSONObject.quote(number)}," +
                    "${JSONObject.quote(state)});",
                null
            )
        }
    }

    inner class BedsideBridge {
        @JavascriptInterface
        fun mediaControl(action: String) {
            BedsideNotificationListener.mediaControl(action)
        }

        @JavascriptInterface
        fun callControl(action: String) {
            runOnUiThread {
                when (action) {
                    "answer" -> BedsideCallController.answer()
                    "reject" -> BedsideCallController.reject()
                    "hangup" -> BedsideCallController.hangUp()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
        hideSystemUI()
        BedsideCallController.publishCurrentCall()
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "Bedside:KeepAwake"
        )
        wakeLock?.acquire()
        requestCallPermissionsAndRole()
    }

    override fun onPause() {
        isVisible = false
        BedsideCallController.publishCurrentCall()
        wakeLock?.release()
        wakeLock = null
        super.onPause()
    }

    @Suppress("DEPRECATION")
    private fun requestCallPermissionsAndRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            val preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            if (!preferences.getBoolean(POST_NOTIFICATIONS_REQUESTED, false)) {
                preferences.edit().putBoolean(POST_NOTIFICATIONS_REQUESTED, true).apply()
                requestPermissions(
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    REQUEST_POST_NOTIFICATIONS
                )
                return
            }
        }

        val preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
        if (preferences.getBoolean(DIALER_ROLE_REQUESTED, false)) return

        val telecomManager = getSystemService(TELECOM_SERVICE) as TelecomManager
        if (telecomManager.defaultDialerPackage == packageName) return

        val requestIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (!roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) return
            roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
        }

        preferences.edit().putBoolean(DIALER_ROLE_REQUESTED, true).apply()
        startActivityForResult(requestIntent, REQUEST_DIALER_ROLE)
    }

    override fun onDestroy() {
        isVisible = false
        if (companionInstance === this) companionInstance = null
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val PREFERENCES = "bedside_settings"
        private const val POST_NOTIFICATIONS_REQUESTED = "post_notifications_requested"
        private const val DIALER_ROLE_REQUESTED = "dialer_role_requested"
        private const val REQUEST_POST_NOTIFICATIONS = 100
        private const val REQUEST_DIALER_ROLE = 101
        private var companionInstance: MainActivity? = null
        @Volatile
        var isVisible = false
            private set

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

        fun showCall(visible: Boolean, number: String, state: String) {
            companionInstance?.showCall(visible, number, state)
        }
    }
}
