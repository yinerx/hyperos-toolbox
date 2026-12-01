package com.yiner.hyperostoolbox.screenshot

import android.content.Context
import android.content.SharedPreferences

object ScreenshotPrefs {
    private const val NAME = "screenshot_clip"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LAST_SEEN_ID = "last_seen_id"
    private const val KEY_LAST_NAME = "last_name"
    private const val KEY_LAST_AT = "last_at"
    private const val KEY_LAST_URI = "last_uri"
    private const val KEY_LAST_ERROR = "last_error"
    private const val KEY_COUNT = "count"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, false)
    fun setEnabled(context: Context, value: Boolean) = prefs(context).edit().putBoolean(KEY_ENABLED, value).apply()

    fun lastSeenId(context: Context) = prefs(context).getLong(KEY_LAST_SEEN_ID, -1L)
    fun setLastSeenId(context: Context, id: Long) = prefs(context).edit().putLong(KEY_LAST_SEEN_ID, id).apply()

    fun recordCopy(context: Context, name: String, uri: String) {
        val p = prefs(context)
        p.edit()
            .putString(KEY_LAST_NAME, name)
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .putString(KEY_LAST_URI, uri)
            .putInt(KEY_COUNT, p.getInt(KEY_COUNT, 0) + 1)
            .remove(KEY_LAST_ERROR)
            .apply()
    }

    fun recordError(context: Context, message: String?) {
        val e = prefs(context).edit()
        if (message == null) e.remove(KEY_LAST_ERROR) else e.putString(KEY_LAST_ERROR, message)
        e.apply()
    }

    data class Snapshot(
        val enabled: Boolean,
        val lastName: String?,
        val lastAt: Long,
        val lastUri: String?,
        val lastError: String?,
        val count: Int,
    )

    fun snapshot(context: Context): Snapshot {
        val p = prefs(context)
        return Snapshot(
            enabled = p.getBoolean(KEY_ENABLED, false),
            lastName = p.getString(KEY_LAST_NAME, null),
            lastAt = p.getLong(KEY_LAST_AT, 0L),
            lastUri = p.getString(KEY_LAST_URI, null),
            lastError = p.getString(KEY_LAST_ERROR, null),
            count = p.getInt(KEY_COUNT, 0),
        )
    }
}
