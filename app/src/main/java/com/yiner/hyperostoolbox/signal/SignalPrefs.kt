package com.yiner.hyperostoolbox.signal

import android.content.Context
import android.content.SharedPreferences

/**
 * 叠放信号的状态。用设备保护存储，开机还没解锁时也能读到，保证能及时恢复系统信号。
 */
object SignalPrefs {
    private const val NAME = "stacked_signal"
    const val KEY_ENABLED = "enabled"
    private const val KEY_HIDDEN = "hidden_by_us"
    private const val KEY_ORIGINAL = "original_blacklist"
    private const val KEY_ORIGINAL_SAVED = "original_saved"
    private const val KEY_ADDED_A11Y = "added_a11y"
    const val KEY_DX = "dx"
    const val KEY_DY = "dy"
    const val KEY_SHOW_LABEL = "show_label_v2"
    private const val KEY_LAST_ERROR = "last_error"
    private const val KEY_HIDE_ONLY = "hide_only"
    private const val KEY_HIDE_WIFI = "hide_wifi"

    /** 原值是「没有设置过」时存这个标记，恢复时删除这个设置项。 */
    const val UNSET = "\u0000unset"

    fun prefs(context: Context): SharedPreferences {
        val dp = context.applicationContext.createDeviceProtectedStorageContext()
        return dp.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    }

    fun isEnabled(c: Context) = prefs(c).getBoolean(KEY_ENABLED, false)
    fun setEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_ENABLED, v).commit()

    fun isHiddenByUs(c: Context) = prefs(c).getBoolean(KEY_HIDDEN, false)

    /** 先把原值存好（同步写盘），再去改系统设置，崩溃也不会丢原值。 */
    fun saveOriginal(c: Context, original: String?) {
        prefs(c).edit()
            .putString(KEY_ORIGINAL, original ?: UNSET)
            .putBoolean(KEY_ORIGINAL_SAVED, true)
            .putBoolean(KEY_HIDDEN, true)
            .commit()
    }

    fun hasOriginal(c: Context) = prefs(c).getBoolean(KEY_ORIGINAL_SAVED, false)
    fun original(c: Context): String? = prefs(c).getString(KEY_ORIGINAL, UNSET)

    fun clearOriginal(c: Context) {
        prefs(c).edit()
            .remove(KEY_ORIGINAL)
            .putBoolean(KEY_ORIGINAL_SAVED, false)
            .putBoolean(KEY_HIDDEN, false)
            .commit()
    }

    /** 「隐藏信号」模式：只改 icon_blacklist，不画叠放信号，也不需要无障碍服务。 */
    fun isHideOnly(c: Context) = prefs(c).getBoolean(KEY_HIDE_ONLY, false)
    fun setHideOnly(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_HIDE_ONLY, v).commit()
    fun hideWifi(c: Context) = prefs(c).getBoolean(KEY_HIDE_WIFI, false)
    fun setHideWifi(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_HIDE_WIFI, v).commit()

    fun addedA11y(c: Context) = prefs(c).getBoolean(KEY_ADDED_A11Y, false)
    fun setAddedA11y(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_ADDED_A11Y, v).commit()

    fun dx(c: Context) = prefs(c).getFloat(KEY_DX, 0f)
    fun dy(c: Context) = prefs(c).getFloat(KEY_DY, 0f)
    fun nudge(c: Context, ddx: Float, ddy: Float) {
        prefs(c).edit().putFloat(KEY_DX, dx(c) + ddx).putFloat(KEY_DY, dy(c) + ddy).apply()
    }
    fun resetOffset(c: Context) = prefs(c).edit().putFloat(KEY_DX, 0f).putFloat(KEY_DY, 0f).apply()

    fun showLabel(c: Context) = prefs(c).getBoolean(KEY_SHOW_LABEL, false)
    fun setShowLabel(c: Context, v: Boolean) = prefs(c).edit().putBoolean(KEY_SHOW_LABEL, v).apply()

    fun lastError(c: Context): String? = prefs(c).getString(KEY_LAST_ERROR, null)
    fun setLastError(c: Context, msg: String?) {
        val e = prefs(c).edit()
        if (msg == null) e.remove(KEY_LAST_ERROR) else e.putString(KEY_LAST_ERROR, msg)
        e.apply()
    }
}
