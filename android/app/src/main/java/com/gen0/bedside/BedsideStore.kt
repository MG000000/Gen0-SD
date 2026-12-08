package com.gen0.bedside

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.util.Base64
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalTime
import java.util.Locale

object BedsideStore {
    private const val PREFERENCES = "bedside_features"
    private const val HISTORY_KEY = "history"
    private const val MAX_HISTORY = 50
    private val notificationKeys = listOf(
        "whatsapp",
        "telegram",
        "outlook",
        "messenger",
        "sms"
    )

    fun settingsJson(context: Context): String {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val settings = JSONObject()
        notificationKeys.forEach { key ->
            settings.put("notify_$key", preferences.getBoolean("notify_$key", true))
        }
        settings.put("messageDurationSeconds", preferences.getInt("message_duration", 8))
        settings.put("quietHoursEnabled", preferences.getBoolean("quiet_enabled", false))
        settings.put("quietStart", formatTime(preferences.getInt("quiet_start", 22 * 60)))
        settings.put("quietEnd", formatTime(preferences.getInt("quiet_end", 7 * 60)))
        settings.put("hideMessageContent", preferences.getBoolean("hide_message_content", false))
        val weekdayNightStart = preferences.getInt(
            "weekday_night_start",
            preferences.getInt("night_start", 22 * 60)
        )
        val weekdayNightEnd = preferences.getInt(
            "weekday_night_end",
            preferences.getInt("night_end", 7 * 60)
        )
        settings.put("nightModeEnabled", preferences.getBoolean("night_enabled", true))
        settings.put("nightClockOnly", preferences.getBoolean("night_clock_only", true))
        settings.put("weekdayNightStart", formatTime(weekdayNightStart))
        settings.put("weekdayNightEnd", formatTime(weekdayNightEnd))
        settings.put(
            "weekendNightStart",
            formatTime(preferences.getInt("weekend_night_start", weekdayNightStart))
        )
        settings.put(
            "weekendNightEnd",
            formatTime(preferences.getInt("weekend_night_end", weekdayNightEnd))
        )
        settings.put("nightStart", formatTime(weekdayNightStart))
        settings.put("nightEnd", formatTime(weekdayNightEnd))
        settings.put("contactInfoEnabled", preferences.getBoolean("contact_info_enabled", false))
        settings.put("quickReplyEnabled", preferences.getBoolean("quick_reply_enabled", true))
        settings.put("showClock", preferences.getBoolean("show_clock", true))
        settings.put("showDate", preferences.getBoolean("show_date", true))
        settings.put("showMusic", preferences.getBoolean("show_music", true))
        settings.put("homeOrder", preferences.getString("home_order", "clock-first"))
        settings.put("temporaryQuietUntil", preferences.getLong("temporary_quiet_until", 0L))
        settings.put("nightBrightness", preferences.getFloat("night_brightness", 0.12f).toDouble())
        return settings.toString()
    }

    fun saveSettings(context: Context, json: String) {
        val settings = JSONObject(json)
        val editor = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
        notificationKeys.forEach { key ->
            editor.putBoolean("notify_$key", settings.optBoolean("notify_$key", true))
        }
        editor.putInt(
            "message_duration",
            settings.optInt("messageDurationSeconds", 8).coerceIn(3, 30)
        )
        editor.putBoolean("quiet_enabled", settings.optBoolean("quietHoursEnabled", false))
        editor.putInt("quiet_start", parseTime(settings.optString("quietStart"), 22 * 60))
        editor.putInt("quiet_end", parseTime(settings.optString("quietEnd"), 7 * 60))
        editor.putBoolean("hide_message_content", settings.optBoolean("hideMessageContent", false))
        editor.putBoolean("night_enabled", settings.optBoolean("nightModeEnabled", true))
        editor.putBoolean("night_clock_only", settings.optBoolean("nightClockOnly", true))
        val legacyNightStart = settings.optString("nightStart", "22:00")
        val legacyNightEnd = settings.optString("nightEnd", "07:00")
        val weekdayNightStart = parseTime(
            settings.optString("weekdayNightStart", legacyNightStart),
            22 * 60
        )
        val weekdayNightEnd = parseTime(
            settings.optString("weekdayNightEnd", legacyNightEnd),
            7 * 60
        )
        editor.putInt("weekday_night_start", weekdayNightStart)
        editor.putInt("weekday_night_end", weekdayNightEnd)
        editor.putInt("weekend_night_start", parseTime(
            settings.optString("weekendNightStart", legacyNightStart),
            weekdayNightStart
        ))
        editor.putInt("weekend_night_end", parseTime(
            settings.optString("weekendNightEnd", legacyNightEnd),
            weekdayNightEnd
        ))
        editor.putInt("night_start", weekdayNightStart)
        editor.putInt("night_end", weekdayNightEnd)
        editor.putBoolean("contact_info_enabled", settings.optBoolean("contactInfoEnabled", false))
        editor.putBoolean("quick_reply_enabled", settings.optBoolean("quickReplyEnabled", true))
        editor.putBoolean("show_clock", settings.optBoolean("showClock", true))
        editor.putBoolean("show_date", settings.optBoolean("showDate", true))
        editor.putBoolean("show_music", settings.optBoolean("showMusic", true))
        val homeOrder = settings.optString("homeOrder", "clock-first")
        editor.putString("home_order", if (homeOrder == "music-first") homeOrder else "clock-first")
        editor.putFloat(
            "night_brightness",
            settings.optDouble("nightBrightness", 0.12).toFloat().coerceIn(0.05f, 0.8f)
        )
        editor.apply()
    }

    fun shouldShowMessage(context: Context, appKey: String): Boolean {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (!preferences.getBoolean("notify_$appKey", true)) return false
        if (preferences.getLong("temporary_quiet_until", 0L) > System.currentTimeMillis()) return false
        if (!preferences.getBoolean("quiet_enabled", false)) return true

        val now = LocalTime.now().toSecondOfDay() / 60
        val start = preferences.getInt("quiet_start", 22 * 60)
        val end = preferences.getInt("quiet_end", 7 * 60)
        return !isWithinHours(now, start, end)
    }

    fun messageDurationMillis(context: Context): Long =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getInt("message_duration", 8)
            .coerceIn(3, 30) * 1000L

    fun hideMessageContent(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean("hide_message_content", false)

    fun setTemporaryQuiet(context: Context, minutes: Int) {
        val until = if (minutes <= 0) {
            0L
        } else {
            System.currentTimeMillis() + minutes.coerceIn(1, 60) * 60_000L
        }
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putLong("temporary_quiet_until", until)
            .apply()
    }

    fun contactInfoEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean("contact_info_enabled", false)

    @Synchronized
    fun addHistory(
        context: Context,
        id: String,
        type: String,
        app: String,
        title: String,
        message: String,
        timestamp: Long = System.currentTimeMillis(),
        number: String = ""
    ) {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val current = JSONArray(preferences.getString(HISTORY_KEY, "[]"))
        val updated = JSONArray().put(
            JSONObject()
                .put("id", id)
                .put("type", type)
                .put("app", app)
                .put("title", title)
                .put("message", message)
                .put("number", number)
                .put("timestamp", timestamp)
        )
        for (index in 0 until current.length()) {
            val entry = current.getJSONObject(index)
            if (entry.optString("id") != id && updated.length() < MAX_HISTORY) {
                updated.put(entry)
            }
        }
        preferences.edit().putString(HISTORY_KEY, updated.toString()).apply()
    }

    fun historyJson(context: Context): String =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(HISTORY_KEY, "[]")
            .orEmpty()

    @Synchronized
    fun clearHistory(context: Context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .remove(HISTORY_KEY)
            .apply()
    }

    private fun isWithinHours(now: Int, start: Int, end: Int): Boolean = when {
        start == end -> false
        start < end -> now in start until end
        else -> now >= start || now < end
    }

    private fun parseTime(value: String, fallback: Int): Int {
        val parts = value.split(':')
        if (parts.size != 2) return fallback
        val hour = parts[0].toIntOrNull() ?: return fallback
        val minute = parts[1].toIntOrNull() ?: return fallback
        if (hour !in 0..23 || minute !in 0..59) return fallback
        return hour * 60 + minute
    }

    private fun formatTime(minutes: Int): String =
        String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60)
}

data class ContactInfo(val name: String, val photoDataUrl: String)

object ContactLookup {
    private const val TAG = "BedsideContacts"

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun lookup(context: Context, number: String): ContactInfo {
        if (number.isBlank() || !hasPermission(context)) return ContactInfo("", "")
        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )
        val columns = arrayOf(
            ContactsContract.PhoneLookup.DISPLAY_NAME,
            ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI
        )
        val cursor = try {
            context.contentResolver.query(lookupUri, columns, null, null, null)
        } catch (error: SecurityException) {
            Log.w(TAG, "Contact lookup access was denied", error)
            null
        } ?: return ContactInfo("", "")
        cursor.use {
            if (!it.moveToFirst()) return ContactInfo("", "")
            val name = it.getString(0).orEmpty()
            val photoUri = it.getString(1).orEmpty()
            return ContactInfo(name, photoUri.takeIf { it.isNotBlank() }?.let {
                photoDataUrl(context, Uri.parse(it))
            }.orEmpty())
        }
    }

    private fun photoDataUrl(context: Context, uri: Uri): String {
        val input = try {
            context.contentResolver.openInputStream(uri)
        } catch (error: IOException) {
            Log.w(TAG, "Unable to open contact photo", error)
            null
        } catch (error: SecurityException) {
            Log.w(TAG, "Contact photo access was denied", error)
            null
        } ?: return ""
        val bitmap = input.use { BitmapFactory.decodeStream(it) } ?: return ""
        val scale = minOf(1f, 160f / maxOf(bitmap.width, bitmap.height))
        val resized = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val bytes = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 80, bytes)
        if (resized !== bitmap) bitmap.recycle()
        resized.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
    }
}

