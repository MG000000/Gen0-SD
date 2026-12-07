package com.gen0.bedside

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class BedsideNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(status: StatusBarNotification) {
        val packageName = status.packageName.lowercase()
        val extras = status.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        if (packageName.contains("anghami")) {
            val artist = when {
                text.isNotBlank() -> text
                title.isBlank() -> "Anghami"
                else -> "يعمل الآن"
            }
            MainActivity.updateTrack(
                title.ifBlank { "Anghami" },
                artist,
                true
            )
            return
        }

        val messageApps = listOf(
            "com.whatsapp",
            "org.telegram",
            "com.facebook.orca",
            "com.android.mms",
            "com.google.android.apps.messaging"
        )

        if (messageApps.any { packageName.contains(it) } && (title.isNotBlank() || text.isNotBlank())) {
            MainActivity.showMessage(
                title.ifBlank { "رسالة جديدة" },
                text
            )
        }
    }

    override fun onNotificationRemoved(status: StatusBarNotification) {
        if (status.packageName.lowercase().contains("anghami")) {
            MainActivity.updateTrack("Anghami", "متوقف", false)
        }
    }
}
