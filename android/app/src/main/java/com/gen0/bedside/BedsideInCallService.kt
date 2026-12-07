package com.gen0.bedside

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService
import android.telecom.VideoProfile

class BedsideInCallService : InCallService() {
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        serviceInstance = this
        BedsideCallController.addCall(call)
    }

    override fun onCallRemoved(call: Call) {
        BedsideCallController.removeCall(call)
        super.onCallRemoved(call)
    }

    fun showCallNotification(number: String, state: String) {
        createCallNotificationChannel()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            CALL_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (state == "ringing") "مكالمة واردة" else "مكالمة جارية"
        val notification = Notification.Builder(this, CALL_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentTitle(title)
            .setContentText(number.ifBlank { "رقم غير معروف" })
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()
        getSystemService(NotificationManager::class.java)
            .notify(CALL_NOTIFICATION_ID, notification)
    }

    fun dismissCallNotification() {
        getSystemService(NotificationManager::class.java).cancel(CALL_NOTIFICATION_ID)
    }

    private fun createCallNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CALL_CHANNEL_ID,
            "مكالمات الهاتف",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val CALL_CHANNEL_ID = "incoming_calls"
        private const val CALL_NOTIFICATION_ID = 101
        private var serviceInstance: BedsideInCallService? = null

        fun showNotification(number: String, state: String) {
            serviceInstance?.showCallNotification(number, state)
        }

        fun dismissNotification() {
            serviceInstance?.dismissCallNotification()
        }
    }
}

object BedsideCallController {
    private var currentCall: Call? = null
    private var callCallback: Call.Callback? = null

    fun addCall(call: Call) {
        callCallback?.let { currentCall?.unregisterCallback(it) }
        currentCall = call
        callCallback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                publishCurrentCall()
            }
        }.also(call::registerCallback)
        publishCurrentCall()
    }

    fun removeCall(call: Call) {
        if (currentCall !== call) return
        callCallback?.let(call::unregisterCallback)
        callCallback = null
        currentCall = null
        MainActivity.showCall(false, "", "")
        BedsideInCallService.dismissNotification()
    }

    fun answer() {
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun reject() {
        currentCall?.reject(false, null)
    }

    fun hangUp() {
        currentCall?.disconnect()
    }

    fun publishCurrentCall() {
        val call = currentCall ?: return
        if (call.state == Call.STATE_DISCONNECTED) {
            MainActivity.showCall(false, "", "")
            BedsideInCallService.dismissNotification()
            return
        }

        val number = call.details.callerDisplayName?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: call.details.handle?.schemeSpecificPart.orEmpty()
        val state = when (call.state) {
            Call.STATE_RINGING -> "ringing"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "dialing"
            else -> "active"
        }

        if (MainActivity.isVisible) {
            BedsideInCallService.dismissNotification()
            MainActivity.showCall(true, number, state)
        } else {
            BedsideInCallService.showNotification(number, state)
        }
    }
}
