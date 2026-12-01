package com.yiner.hyperostoolbox

import android.app.Activity
import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.yiner.hyperostoolbox.assistant.AssistantActivity
import com.yiner.hyperostoolbox.assistant.AssistantController
import com.yiner.hyperostoolbox.assistant.ShizukuShell
import com.yiner.hyperostoolbox.screenshot.ScreenshotActivity
import com.yiner.hyperostoolbox.screenshot.ScreenshotClipService
import com.yiner.hyperostoolbox.screenshot.ScreenshotPrefs
import com.yiner.hyperostoolbox.ui.PowerIcon
import com.yiner.hyperostoolbox.ui.ScreenshotIcon

data class ToolStatus(val text: String, val ok: Boolean?)

/**
 * 首页上的一个工具。加新工具：写好它的 Activity，在 [Tools.all] 里加一项即可。
 */
data class Tool(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val tint: Color,
    val background: Color,
    val activity: Class<out Activity>,
    val status: (Context) -> ToolStatus?,
)

object Tools {
    val all: List<Tool> = listOf(
        Tool(
            id = "assistant",
            title = "助理切换",
            description = "切换长按电源键唤起的数字助理，附带控制中心磁贴",
            icon = PowerIcon,
            tint = Color.White,
            background = Color(0xFF1B4FD8),
            activity = AssistantActivity::class.java,
            status = { ctx ->
                val name = AssistantController.readCurrent(ctx).assistant?.displayName
                when {
                    !ShizukuShell.isRunning() -> ToolStatus("当前：${name ?: "未知"} · Shizuku 未运行", null)
                    else -> ToolStatus("当前：${name ?: "未知"}", null)
                }
            },
        ),
        Tool(
            id = "screenshot",
            title = "截图复制",
            description = "截图后自动放进剪贴板，聊天框里直接粘贴",
            icon = ScreenshotIcon,
            tint = Color.White,
            background = Color(0xFF0E9F6E),
            activity = ScreenshotActivity::class.java,
            status = { ctx ->
                val snap = ScreenshotPrefs.snapshot(ctx)
                when {
                    !snap.enabled -> ToolStatus("已关闭", false)
                    !ScreenshotClipService.hasImagePermission(ctx) -> ToolStatus("已开启，但缺少读取图片权限", false)
                    snap.lastError != null -> ToolStatus("已开启 · ${snap.lastError}", false)
                    else -> ToolStatus("已开启 · 共复制 ${snap.count} 张", true)
                }
            },
        ),
    )
}
