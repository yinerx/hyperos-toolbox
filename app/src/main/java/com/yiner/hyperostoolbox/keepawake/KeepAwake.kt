package com.yiner.hyperostoolbox.keepawake

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 可选的常亮时长。minutes = 0 表示不限时。 */
enum class KeepAwakeOption(val label: String, val minutes: Int) {
    Min10("10 分钟", 10),
    Min30("30 分钟", 30),
    Hour1("1 小时", 60),
    Forever("不限时", 0),
}

/**
 * 「保持常亮」的当前状态，磁贴、首页和设置页都读这里。
 * 只存在内存里：常亮靠前台服务持有一把屏幕唤醒锁，进程被杀、重启后锁自动释放，
 * 状态也同时归零，不会留下改过的系统设置。
 */
object KeepAwake {
    var active by mutableStateOf(false)
        private set

    /** 到期的时间（System.currentTimeMillis），0 表示不限时。 */
    var endsAt by mutableLongStateOf(0L)
        private set

    /** 当前选中的时长（分钟，0 = 不限时）。没开时为 -1，表示都不选中。 */
    var activeMinutes by mutableIntStateOf(-1)
        private set

    internal fun set(active: Boolean, endsAt: Long, minutes: Int = -1) {
        this.active = active
        this.endsAt = if (active) endsAt else 0L
        this.activeMinutes = if (active) minutes else -1
    }

    fun remainingMs(now: Long = System.currentTimeMillis()): Long =
        if (!active || endsAt == 0L) Long.MAX_VALUE else (endsAt - now).coerceAtLeast(0L)

    /** 磁贴副标题和设置页状态：不限时 / 剩余 28 分钟 / 剩余不到 1 分钟。 */
    fun statusText(now: Long = System.currentTimeMillis()): String {
        if (!active) return "已关闭"
        if (endsAt == 0L) return "不限时"
        return "剩余 " + durationText(remainingMs(now))
    }

    fun durationText(ms: Long): String {
        val minutes = ((ms + 59_999L) / 60_000L).toInt()
        return when {
            ms < 60_000L -> "不到 1 分钟"
            minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60} 小时"
            minutes > 60 -> "${minutes / 60} 小时 ${minutes % 60} 分钟"
            else -> "$minutes 分钟"
        }
    }

    /** 没有「显示在其他应用上层」权限时返回 false，调用方带用户去授权。 */
    fun start(context: Context, option: KeepAwakeOption): Boolean {
        if (!canKeepAwake(context)) return false
        KeepAwakeService.start(context, option.minutes)
        return true
    }

    fun canKeepAwake(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun stop(context: Context) = KeepAwakeService.stop(context)

    /** 让系统重新读一遍磁贴。 */
    internal fun refreshTile(context: Context) {
        KeepAwakeTileService.current?.refreshNow()
        try {
            TileService.requestListeningState(context, ComponentName(context, KeepAwakeTileService::class.java))
        } catch (_: Exception) {
        }
    }
}
