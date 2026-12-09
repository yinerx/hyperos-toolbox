package com.yiner.hyperostoolbox.signal

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import com.yiner.hyperostoolbox.assistant.ShizukuShell

/**
 * 隐藏 / 恢复系统信号图标，以及开关本应用的无障碍服务。
 * 写 Secure 设置优先用本应用自己的 WRITE_SECURE_SETTINGS（授一次永久有效，重启也不依赖 Shizuku），
 * 没有时才借 Shizuku 的 shell 身份执行 settings 命令。
 */
object SignalController {
    private const val TAG = "StackedSignal"
    private val lock = Any()

    fun component(c: Context) = ComponentName(c, StackedSignalService::class.java)
    private fun flat(c: Context) = component(c).flattenToString()
    private fun short(c: Context) = component(c).flattenToShortString()

    fun hasWriteSecure(c: Context) =
        c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun hasPhonePermission(c: Context) =
        c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    /** 读 icon_blacklist。系统不让直接读时，借 Shizuku 读。都不行时抛异常。 */
    fun readBlacklist(c: Context): String? {
        try {
            return Settings.Secure.getString(c.contentResolver, IconBlacklist.KEY)
        } catch (e: SecurityException) {
            Log.w(TAG, "direct read denied, try Shizuku", e)
        }
        val out = ShizukuShell.exec("settings get secure ${IconBlacklist.KEY}").trim()
        return if (out == "null" || out.isEmpty()) null else out
    }

    private fun writeBlacklist(c: Context, value: String?) {
        if (hasWriteSecure(c)) {
            Settings.Secure.putString(c.contentResolver, IconBlacklist.KEY, value)
            return
        }
        if (value == null) {
            ShizukuShell.exec("settings delete secure ${IconBlacklist.KEY}")
        } else {
            require(value.matches(Regex("[A-Za-z0-9_,.\\-]*"))) { "icon_blacklist 含有不认识的字符" }
            ShizukuShell.exec("settings put secure ${IconBlacklist.KEY} '$value'")
        }
    }

    /** 隐藏系统信号。第一次隐藏前先记下原值。 */
    fun hideMobile(c: Context) = synchronized(lock) {
        val current = readBlacklist(c)
        if (!SignalPrefs.hasOriginal(c)) {
            SignalPrefs.saveOriginal(c, current)
        }
        if (!IconBlacklist.hidesMobile(current)) {
            writeBlacklist(c, IconBlacklist.withMobile(current))
            Log.i(TAG, "icon_blacklist: '$current' -> '${IconBlacklist.withMobile(current)}'")
        }
    }

    /**
     * 恢复系统信号：写回隐藏前记下的原值。
     * [force] 为 true 时（「恢复系统信号」按钮），没有记录也会把 mobile 从当前值里去掉。
     * 返回 true 表示现在系统信号是显示的。
     */
    fun restore(c: Context, force: Boolean = false): Boolean = synchronized(lock) {
        try {
            if (SignalPrefs.hasOriginal(c)) {
                val original = SignalPrefs.original(c).takeUnless { it == SignalPrefs.UNSET }
                // 原值本来就隐藏了 mobile（不是我们干的），按要求原样写回；按钮强制恢复时去掉 mobile。
                val target = if (force && IconBlacklist.hidesMobile(original)) IconBlacklist.withoutMobile(original) else original
                writeBlacklist(c, target)
                Log.i(TAG, "icon_blacklist restored to '$target'")
                SignalPrefs.clearOriginal(c)
            } else if (force) {
                val current = readBlacklist(c)
                if (IconBlacklist.hidesMobile(current)) writeBlacklist(c, IconBlacklist.withoutMobile(current))
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "restore failed", e)
            SignalPrefs.setLastError(c, "恢复系统信号失败：${e.message}")
            false
        }
    }

    /** 只用本应用自己的权限恢复，给崩溃处理用：不碰 Shizuku，不会卡住。 */
    fun restoreDirectOnly(c: Context) {
        // 「隐藏信号」模式没有叠放图标，应用崩溃也不需要把信号放回来。
        if (SignalPrefs.isHideOnly(c)) return
        if (!SignalPrefs.hasOriginal(c) || !hasWriteSecure(c)) return
        try {
            val original = SignalPrefs.original(c).takeUnless { it == SignalPrefs.UNSET }
            Settings.Secure.putString(c.contentResolver, IconBlacklist.KEY, original)
            SignalPrefs.clearOriginal(c)
        } catch (_: Throwable) {
        }
    }

    fun isServiceEnabled(c: Context): Boolean {
        val v = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return A11yServices.contains(v, flat(c), short(c))
    }

    /** 用 WRITE_SECURE_SETTINGS 把本应用的无障碍服务加进列表，不动其它已开启的服务。 */
    fun enableService(c: Context): Boolean {
        if (isServiceEnabled(c)) return true
        if (!hasWriteSecure(c)) return false
        val cr = c.contentResolver
        val before = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, A11yServices.add(before, flat(c), short(c)))
        Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        SignalPrefs.setAddedA11y(c, true)
        Log.i(TAG, "a11y services: '$before' + ours")
        return true
    }

    /** 只把本应用自己那一项去掉。 */
    fun disableService(c: Context) {
        if (!hasWriteSecure(c) || !isServiceEnabled(c)) return
        val cr = c.contentResolver
        val before = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, A11yServices.remove(before, flat(c), short(c)))
        SignalPrefs.setAddedA11y(c, false)
    }

    /** 借 Shizuku 给自己授予 WRITE_SECURE_SETTINGS。在后台线程调用。 */
    fun grantWriteSecureWithShizuku(c: Context) {
        ShizukuShell.exec("pm grant ${c.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}")
    }

    fun grantPhoneWithShizuku(c: Context) {
        ShizukuShell.exec("pm grant ${c.packageName} ${Manifest.permission.READ_PHONE_STATE}")
    }

    /** 关闭功能：先恢复信号，再关掉本应用的无障碍服务。在后台线程调用。 */
    fun turnOff(c: Context, force: Boolean = false, keepHideOnly: Boolean = false): Boolean {
        if (!keepHideOnly) SignalPrefs.setHideOnly(c, false)
        SignalPrefs.setEnabled(c, false)
        StackedSignalService.instance?.requestRefresh()
        val ok = restore(c, force)
        try {
            disableService(c)
        } catch (e: Exception) {
            Log.w(TAG, "disable a11y failed", e)
        }
        return ok
    }

    // ---- 隐藏信号模式：显示系统信号 / 叠放双卡信号 / 隐藏信号 三选一 ----

    private fun hideTokens(c: Context): List<String> =
        if (SignalPrefs.hideWifi(c)) listOf(IconBlacklist.MOBILE, IconBlacklist.WIFI) else listOf(IconBlacklist.MOBILE)

    /**
     * 开启「隐藏信号」：先关掉叠放双卡信号（恢复原值、关无障碍服务），再在原值上补 mobile（可选 wifi）。
     * 原值和叠放信号共用同一份记录，所以两种模式互相切换不会丢原值。
     */
    fun enableHideOnly(c: Context) = synchronized(lock) {
        SignalPrefs.setHideOnly(c, true)
        if (SignalPrefs.isEnabled(c)) turnOff(c, keepHideOnly = true)
        applyHideOnly(c)
    }

    /** 按当前子开关把 icon_blacklist 写成「原值 + 要隐藏的图标」。 */
    fun applyHideOnly(c: Context) = synchronized(lock) {
        val current = readBlacklist(c)
        if (!SignalPrefs.hasOriginal(c)) SignalPrefs.saveOriginal(c, current)
        val original = SignalPrefs.original(c).takeUnless { it == SignalPrefs.UNSET }
        val target = IconBlacklist.withTokens(original, hideTokens(c))
        if (target != current.orEmpty()) {
            writeBlacklist(c, target)
            Log.i(TAG, "hide-only icon_blacklist: '$current' -> '$target'")
        }
    }

    /** 关闭「隐藏信号」：写回原值。返回 true 表示已恢复。 */
    fun disableHideOnly(c: Context): Boolean = synchronized(lock) {
        SignalPrefs.setHideOnly(c, false)
        restore(c)
    }
}
