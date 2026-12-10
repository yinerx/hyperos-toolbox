package com.yiner.hyperostoolbox

import android.content.Context
import com.yiner.hyperostoolbox.assistant.AssistantController
import com.yiner.hyperostoolbox.assistant.ShizukuShell
import com.yiner.hyperostoolbox.permissions.PermissionStatus
import com.yiner.hyperostoolbox.screenshot.ScreenshotClipService
import com.yiner.hyperostoolbox.screenshot.ScreenshotPrefs
import com.yiner.hyperostoolbox.signal.SignalPrefs
import com.yiner.hyperostoolbox.signal.StackedSignalService

/** ok = null 表示中性，true 正常，false 需要处理。 */
data class ToolStatus(val text: String, val ok: Boolean?)

/** 首页各行右侧显示的状态。 */
data class HomeSummary(
    val signal: ToolStatus = ToolStatus("", null),
    val assistant: ToolStatus = ToolStatus("", null),
    val shizukuRunning: Boolean = true,
    val screenshot: ToolStatus = ToolStatus("", null),
    val pending: Int = 0,
) {
    companion object {
        fun read(c: Context): HomeSummary = HomeSummary(
            signal = runCatching { signal(c) }.getOrDefault(ToolStatus("", null)),
            assistant = runCatching {
                ToolStatus(AssistantController.readCurrent(c).assistant?.displayName ?: "未知", null)
            }.getOrDefault(ToolStatus("未知", null)),
            shizukuRunning = runCatching { ShizukuShell.isRunning() }.getOrDefault(false),
            screenshot = runCatching { screenshot(c) }.getOrDefault(ToolStatus("", null)),
            pending = runCatching { PermissionStatus.read(c).pending }.getOrDefault(0),
        )

        private fun signal(c: Context): ToolStatus = when {
            SignalPrefs.isEnabled(c) && StackedSignalService.instance != null -> ToolStatus("叠放双卡信号", true)
            SignalPrefs.isEnabled(c) -> ToolStatus("叠放 · 无障碍未运行", false)
            SignalPrefs.isHideOnly(c) -> ToolStatus(if (SignalPrefs.hideWifi(c)) "隐藏信号和 Wi-Fi" else "隐藏信号", true)
            SignalPrefs.isHiddenByUs(c) -> ToolStatus("系统信号仍被隐藏", false)
            else -> ToolStatus("系统信号", null)
        }

        private fun screenshot(c: Context): ToolStatus {
            val snap = ScreenshotPrefs.snapshot(c)
            return when {
                !snap.enabled -> ToolStatus("已关闭", null)
                !ScreenshotClipService.hasImagePermission(c) -> ToolStatus("缺读取图片权限", false)
                snap.lastError != null -> ToolStatus("出错了", false)
                else -> ToolStatus("已开启 · ${snap.count} 张", true)
            }
        }
    }
}
