package com.gen0.bedside

import android.app.Notification
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Base64
import android.util.Log
import java.io.ByteArrayOutputStream

class BedsideNotificationListener : NotificationListenerService() {
    private var mediaController: MediaController? = null
    private var mediaCallback: MediaController.Callback? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        serviceInstance = this
        refreshTrack()
    }

    override fun onListenerDisconnected() {
        if (serviceInstance === this) serviceInstance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(status: StatusBarNotification) {
        val packageName = status.packageName.lowercase()
        val extras = status.notification.extras

        if (packageName.contains("anghami")) {
            val token = getMediaSessionToken(status.notification)
            if (token != null) {
                attachMediaController(token)
            } else {
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val artist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                MainActivity.updateTrack(
                    title.ifBlank { "Anghami" },
                    artist.ifBlank { "يعمل الآن" },
                    true
                )
            }
            return
        }

        val messageApps = listOf(
            "com.whatsapp",
            "org.telegram",
            "com.facebook.orca",
            "com.android.mms",
            "com.google.android.apps.messaging"
        )

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val message = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        if (messageApps.any { packageName.contains(it) } && (title.isNotBlank() || message.isNotBlank())) {
            MainActivity.showMessage(
                title.ifBlank { "رسالة جديدة" },
                message
            )
        }
    }

    override fun onNotificationRemoved(status: StatusBarNotification) {
        if (status.packageName.lowercase().contains("anghami")) {
            MainActivity.updateTrack("لا توجد أغنية", "شغّل الموسيقى لعرضها هنا", false)
        }
    }

    private fun getMediaSessionToken(notification: Notification): MediaSession.Token? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) as? MediaSession.Token
        }
    }

    private fun attachMediaController(token: MediaSession.Token) {
        if (mediaController?.sessionToken == token) {
            publishTrack()
            return
        }

        mediaCallback?.let { callback ->
            mediaController?.unregisterCallback(callback)
        }

        mediaController = try {
            MediaController(this, token)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Unable to connect to media session", error)
            null
        }

        mediaCallback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                publishTrack()
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                publishTrack()
            }
        }

        mediaController?.registerCallback(mediaCallback!!)
        publishTrack()
    }

    private fun refreshTrack() {
        val current = mediaController
        if (current != null) {
            publishTrack()
            return
        }

        activeNotifications
            ?.firstOrNull { it.packageName.lowercase().contains("anghami") }
            ?.let(::onNotificationPosted)
    }

    private fun publishTrack() {
        val controller = mediaController ?: return
        val metadata = controller.metadata
        val state = controller.playbackState
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: "Anghami"
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: "Anghami"
        val bitmap = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val position = state?.position ?: 0L
        val isPlaying = state?.state == PlaybackState.STATE_PLAYING

        MainActivity.updateTrack(
            title,
            artist,
            isPlaying,
            bitmap?.toDataUrl().orEmpty(),
            duration,
            position
        )
    }

    private fun control(action: String) {
        val controls = mediaController?.transportControls ?: return
        try {
            when (action) {
                "previous" -> controls.skipToPrevious()
                "next" -> controls.skipToNext()
                "playPause" -> {
                    if (mediaController?.playbackState?.state == PlaybackState.STATE_PLAYING) {
                        controls.pause()
                    } else {
                        controls.play()
                    }
                }
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "Media control was denied", error)
        }
    }

    private fun Bitmap.toDataUrl(): String {
        val maxDimension = 480
        val scale = minOf(1f, maxDimension.toFloat() / maxOf(width, height))
        val scaledBitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(this, (width * scale).toInt(), (height * scale).toInt(), true)
        } else {
            this
        }
        val output = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 78, output)
        if (scaledBitmap !== this) scaledBitmap.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    companion object {
        private const val TAG = "BedsideMedia"
        @Volatile
        private var serviceInstance: BedsideNotificationListener? = null

        fun refreshCurrentTrack() {
            serviceInstance?.refreshTrack()
        }

        fun mediaControl(action: String) {
            serviceInstance?.control(action)
        }
    }
}
