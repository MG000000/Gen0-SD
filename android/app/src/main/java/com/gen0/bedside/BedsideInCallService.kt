package com.gen0.bedside

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile

class BedsideInCallService : InCallService() {
    private var lastNonSpeakerRoute = CallAudioState.ROUTE_EARPIECE

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        serviceInstance = this
        BedsideCallController.addCall(call)
    }

    override fun onCallRemoved(call: Call) {
        BedsideCallController.removeCall(call)
        super.onCallRemoved(call)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        if (audioState.route != 0 && (audioState.route and CallAudioState.ROUTE_SPEAKER) == 0) {
            lastNonSpeakerRoute = audioState.route
        }
        BedsideCallController.publishCurrentCall()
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
            .setFullScreenIntent(
                pendingIntent.takeIf { state == "ringing" },
                state == "ringing"
            )
            .build()
        getSystemService(NotificationManager::class.java)
            .notify(CALL_NOTIFICATION_ID, notification)
    }

    fun dismissCallNotification() {
        getSystemService(NotificationManager::class.java).cancel(CALL_NOTIFICATION_ID)
    }

    fun toggleMute() {
        setMuted(!(callAudioState?.isMuted ?: false))
    }

    fun toggleSpeaker() {
        val route = callAudioState?.route ?: 0
        val targetRoute = if ((route and CallAudioState.ROUTE_SPEAKER) != 0) {
            lastNonSpeakerRoute.takeIf { it != 0 } ?: CallAudioState.ROUTE_EARPIECE
        } else {
            lastNonSpeakerRoute = route
            CallAudioState.ROUTE_SPEAKER
        }
        setAudioRoute(targetRoute)
    }

    fun contactInfoEnabled(): Boolean =
        BedsideStore.contactInfoEnabled(this) && ContactLookup.hasPermission(this)

    fun lookupContact(number: String): ContactInfo = ContactLookup.lookup(this, number)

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

        fun toggleMute() {
            serviceInstance?.toggleMute()
        }

        fun toggleSpeaker() {
            serviceInstance?.toggleSpeaker()
        }

        fun contactsEnabled(): Boolean = serviceInstance?.contactInfoEnabled() == true

        fun lookupContact(number: String): ContactInfo =
            serviceInstance?.lookupContact(number) ?: ContactInfo("", "")

        fun isMuted(): Boolean = serviceInstance?.callAudioState?.isMuted ?: false

        fun isSpeakerEnabled(): Boolean {
            val route = serviceInstance?.callAudioState?.route ?: return false
            return (route and CallAudioState.ROUTE_SPEAKER) != 0
        }

        fun recordCall(id: String, title: String, message: String, timestamp: Long, number: String) {
            serviceInstance?.let {
                BedsideStore.addHistory(it, id, "call", "الهاتف", title, message, timestamp, number)
            }
        }
    }
}

object BedsideCallController {
    private var currentCall: Call? = null
    private var callCallback: Call.Callback? = null
    private var callStartedAt = 0L
    private var connectedAt = 0L
    private var callWasIncoming = false
    private var callWasOutgoing = false
    private var callWasAnswered = false
    private var callWasRejected = false
    private var cachedNumber = ""
    private var cachedContactPermission = false
    private var cachedContact = ContactInfo("", "")

    fun addCall(call: Call) {
        callCallback?.let { currentCall?.unregisterCallback(it) }
        currentCall = call
        callStartedAt = System.currentTimeMillis()
        connectedAt = if (call.state == Call.STATE_ACTIVE) callStartedAt else 0L
        callWasIncoming = call.state == Call.STATE_RINGING
        callWasOutgoing = call.state == Call.STATE_DIALING ||
            call.state == Call.STATE_CONNECTING ||
            call.state == Call.STATE_SELECT_PHONE_ACCOUNT
        callWasAnswered = call.state == Call.STATE_ACTIVE
        callWasRejected = false
        cachedNumber = "\u0000"
        cachedContactPermission = false
        cachedContact = ContactInfo("", "")
        callCallback = object : Call.Callback() {
            override fun onDetailsChanged(call: Call, details: Call.Details) {
                publishCurrentCall()
            }

            override fun onStateChanged(call: Call, state: Int) {
                if (state == Call.STATE_RINGING) {
                    callWasIncoming = true
                }
                if (state == Call.STATE_ACTIVE && connectedAt == 0L) {
                    connectedAt = System.currentTimeMillis()
                    callWasAnswered = true
                }
                if (!callWasIncoming &&
                    (state == Call.STATE_DIALING ||
                        state == Call.STATE_CONNECTING ||
                        state == Call.STATE_SELECT_PHONE_ACCOUNT)
                ) {
                    callWasOutgoing = true
                }
                publishCurrentCall()
            }
        }.also { callback -> call.registerCallback(callback) }
        publishCurrentCall()
    }

    fun removeCall(call: Call) {
        if (currentCall !== call) return
        if (callWasIncoming || callWasOutgoing) {
            val status = when {
                callWasRejected -> "مكالمة مرفوضة"
                callWasAnswered && callWasIncoming -> "تم الرد على المكالمة"
                callWasIncoming -> "مكالمة فائتة"
                else -> "مكالمة صادرة"
            }
            val number = call.details.handle?.schemeSpecificPart.orEmpty()
            val contactName = if (BedsideInCallService.contactsEnabled()) {
                BedsideInCallService.lookupContact(number).name
            } else {
                ""
            }
            val displayName = contactName.takeIf { it.isNotBlank() }
                ?: call.details.callerDisplayName?.toString()?.takeIf { it.isNotBlank() }
                ?: number.ifBlank { "رقم غير معروف" }
            BedsideInCallService.recordCall(
                "call:$callStartedAt:$number",
                displayName,
                status,
                callStartedAt,
                number
            )
        }
        callCallback?.let(call::unregisterCallback)
        callCallback = null
        currentCall = null
        callStartedAt = 0L
        connectedAt = 0L
        callWasIncoming = false
        callWasOutgoing = false
        callWasAnswered = false
        callWasRejected = false
        MainActivity.showCall(false, "", "", "", "", false, false, 0, false)
        BedsideInCallService.dismissNotification()
    }

    fun answer() {
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun reject() {
        callWasRejected = true
        currentCall?.reject(false, null)
    }

    fun rejectWithMessage(message: String) {
        if (message.isBlank()) return
        callWasRejected = true
        currentCall?.reject(true, message)
    }

    fun hangUp() {
        currentCall?.disconnect()
    }

    fun toggleMute() {
        BedsideInCallService.toggleMute()
    }

    fun toggleSpeaker() {
        BedsideInCallService.toggleSpeaker()
    }

    fun refreshContactInfo() {
        cachedNumber = "\u0000"
        publishCurrentCall()
    }

    fun publishCurrentCall() {
        val call = currentCall ?: return
        if (call.state == Call.STATE_DISCONNECTED) {
            MainActivity.showCall(false, "", "", "", "", false, false, 0, false)
            BedsideInCallService.dismissNotification()
            return
        }

        val number = call.details.handle?.schemeSpecificPart.orEmpty()
        val contactsEnabled = BedsideInCallService.contactsEnabled()
        if (number != cachedNumber || contactsEnabled != cachedContactPermission) {
            cachedNumber = number
            cachedContactPermission = contactsEnabled
            cachedContact = if (contactsEnabled) {
                BedsideInCallService.lookupContact(number)
            } else {
                ContactInfo("", "")
            }
        }
        val displayName = cachedContact.name.takeIf { it.isNotBlank() }
            ?: call.details.callerDisplayName?.toString()?.takeIf { it.isNotBlank() }
            ?: number.ifBlank { "رقم غير معروف" }
        val state = when (call.state) {
            Call.STATE_RINGING -> "ringing"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "dialing"
            else -> "active"
        }

        if (MainActivity.isVisible) {
            BedsideInCallService.dismissNotification()
            MainActivity.showCall(
                true,
                displayName,
                number,
                cachedContact.photoDataUrl,
                state,
                BedsideInCallService.isMuted(),
                BedsideInCallService.isSpeakerEnabled(),
                connectedAt,
                call.details.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT)
            )
        } else {
            BedsideInCallService.showNotification(displayName, state)
        }
    }
}
