package com.gen0.bedside

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebViewClient
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.webkit.WebViewAssetLoader

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var wakeLock: PowerManager.WakeLock? = null
    private var brightnessAnimator: ValueAnimator? = null
    private var pendingWebPermissionRequest: PermissionRequest? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUI()
        setContentView(R.layout.activity_main)

        companionInstance = this
        webView = findViewById(R.id.webView)
        setupWebView()
        webView.loadUrl("$APP_ASSET_ORIGIN/assets/index.html")

    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    if (request.origin.scheme != "https" ||
                        request.origin.host != APP_ASSET_HOST ||
                        !request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE) ||
                        request.resources.any { it != PermissionRequest.RESOURCE_AUDIO_CAPTURE }
                    ) {
                        request.deny()
                    } else if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                    } else {
                        pendingWebPermissionRequest?.deny()
                        pendingWebPermissionRequest = request
                        requestPermissions(
                            arrayOf(android.Manifest.permission.RECORD_AUDIO),
                            REQUEST_RECORD_AUDIO
                        )
                    }
                }
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

            override fun onPageFinished(view: WebView, url: String) {
                BedsideNotificationListener.refreshCurrentTrack()
                BedsideCallController.publishCurrentCall()
                view.evaluateJavascript("window.refreshBedsideNightMode()", null)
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

    fun showMessage(title: String, message: String, appName: String, durationMillis: Long) {
        runOnUiThread {
            webView.evaluateJavascript(
                "window.showBedsideMessage(" +
                    "${JSONObject.quote(title)}," +
                    "${JSONObject.quote(message)}," +
                    "${JSONObject.quote(appName)}," +
                    "$durationMillis);",
                null
            )
        }
    }

    fun showCall(
        visible: Boolean,
        displayName: String,
        number: String,
        photoDataUrl: String,
        state: String,
        muted: Boolean,
        speaker: Boolean,
        connectedAt: Long,
        canReplyWithText: Boolean
    ) {
        runOnUiThread {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(visible)
                setTurnScreenOn(visible)
            }
            webView.evaluateJavascript(
                "window.showBedsideCall($visible," +
                    "${JSONObject.quote(displayName)}," +
                    "${JSONObject.quote(number)}," +
                    "${JSONObject.quote(photoDataUrl)}," +
                    "${JSONObject.quote(state)}," +
                    "$muted,$speaker,$connectedAt,$canReplyWithText);",
                null
            )
        }
    }

    private fun setScreenBrightness(brightness: Float) {
        runOnUiThread {
            brightnessAnimator?.let { animator ->
                brightnessAnimator = null
                animator.cancel()
            }
            val restoreSystemBrightness = brightness < 0f
            val current = currentScreenBrightness()
            val target = if (restoreSystemBrightness) {
                systemScreenBrightness()
            } else {
                brightness.coerceIn(0.05f, 0.8f)
            }
            val animator = ValueAnimator.ofFloat(current, target).apply {
                duration = 1800
                addUpdateListener {
                    setScreenBrightnessValue(it.animatedValue as Float)
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (brightnessAnimator !== animation) return
                        brightnessAnimator = null
                        if (restoreSystemBrightness) {
                            setScreenBrightnessValue(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
                        }
                    }
                })
            }
            brightnessAnimator = animator
            animator.start()
        }
    }

    private fun currentScreenBrightness(): Float {
        val windowBrightness = window.attributes.screenBrightness
        return if (windowBrightness >= 0f) windowBrightness else systemScreenBrightness()
    }

    private fun systemScreenBrightness(): Float =
        Settings.System.getInt(
            contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            128
        ).coerceIn(0, 255) / 255f

    private fun setScreenBrightnessValue(brightness: Float) {
        val attributes = window.attributes
        attributes.screenBrightness = brightness
        window.attributes = attributes
    }

    private fun restoreScreenBrightness() {
        brightnessAnimator?.let { animator ->
            brightnessAnimator = null
            animator.cancel()
        }
        setScreenBrightnessValue(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
    }

    @Suppress("DEPRECATION")
    private fun requestContactPermission() {
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(android.Manifest.permission.READ_CONTACTS),
                REQUEST_READ_CONTACTS
            )
        }
    }

    inner class BedsideBridge {
        @JavascriptInterface
        fun mediaControl(action: String) {
            BedsideNotificationListener.mediaControl(action)
        }

        @JavascriptInterface
        fun callControl(action: String, value: String) {
            runOnUiThread {
                when (action) {
                    "answer" -> BedsideCallController.answer()
                    "reject" -> BedsideCallController.reject()
                    "hangup" -> BedsideCallController.hangUp()
                    "mute" -> BedsideCallController.toggleMute()
                    "speaker" -> BedsideCallController.toggleSpeaker()
                    "rejectWithMessage" -> BedsideCallController.rejectWithMessage(value)
                }
            }
        }

        @JavascriptInterface
        fun getSettings(): String = BedsideStore.settingsJson(this@MainActivity)

        @JavascriptInterface
        fun saveSettings(json: String) {
            BedsideStore.saveSettings(this@MainActivity, json)
            runOnUiThread { BedsideCallController.refreshContactInfo() }
        }

        @JavascriptInterface
        fun requestContactPermission() {
            runOnUiThread { this@MainActivity.requestContactPermission() }
        }

        @JavascriptInterface
        fun setScreenBrightness(brightness: Float) {
            this@MainActivity.setScreenBrightness(brightness)
        }

        @JavascriptInterface
        fun getHistory(): String = BedsideStore.historyJson(this@MainActivity)

        @JavascriptInterface
        fun clearHistory() {
            BedsideStore.clearHistory(this@MainActivity)
        }

        @JavascriptInterface
        fun setTemporaryQuiet(minutes: Int) {
            BedsideStore.setTemporaryQuiet(this@MainActivity, minutes)
        }

        @JavascriptInterface
        fun dialNumber(number: String) {
            val safeNumber = number.filter { it.isDigit() || it in "+*#," }
            if (safeNumber.isBlank()) return
            runOnUiThread {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", safeNumber, null)))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isVisible = true
        hideSystemUI()
        if (::webView.isInitialized) {
            webView.evaluateJavascript("window.refreshBedsideNightMode()", null)
        }
        BedsideCallController.publishCurrentCall()
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "Bedside:KeepAwake"
        )
        wakeLock?.acquire()
    }

    override fun onPause() {
        isVisible = false
        BedsideCallController.publishCurrentCall()
        restoreScreenBrightness()
        wakeLock?.release()
        wakeLock = null
        super.onPause()
    }

    @Deprecated("Deprecated in Android")
    @Suppress("DEPRECATION")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_RECORD_AUDIO) {
            val request = pendingWebPermissionRequest
            pendingWebPermissionRequest = null
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                request?.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
            } else {
                request?.deny()
            }
            return
        }
        if (requestCode == REQUEST_READ_CONTACTS &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        ) {
            BedsideCallController.refreshContactInfo()
        }
    }

    override fun onDestroy() {
        isVisible = false
        pendingWebPermissionRequest?.deny()
        pendingWebPermissionRequest = null
        if (companionInstance === this) companionInstance = null
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val APP_ASSET_HOST = "appassets.androidplatform.net"
        private const val APP_ASSET_ORIGIN = "https://$APP_ASSET_HOST"
        private const val REQUEST_READ_CONTACTS = 103
        private const val REQUEST_RECORD_AUDIO = 104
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

        fun showMessage(title: String, message: String, appName: String, durationMillis: Long) {
            companionInstance?.showMessage(title, message, appName, durationMillis)
        }

        fun showCall(
            visible: Boolean,
            displayName: String,
            number: String,
            photoDataUrl: String,
            state: String,
            muted: Boolean,
            speaker: Boolean,
            connectedAt: Long,
            canReplyWithText: Boolean
        ) {
            companionInstance?.showCall(
                visible,
                displayName,
                number,
                photoDataUrl,
                state,
                muted,
                speaker,
                connectedAt,
                canReplyWithText
            )
        }
    }
}
