package com.yiner.hyperostoolbox.screenshot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** 开机或应用更新后：检查叠放信号的看门狗；如果之前开着「截图复制」，就把服务拉起来。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                com.yiner.hyperostoolbox.signal.SignalWatchdog.schedule(context)
                val pending = goAsync()
                com.yiner.hyperostoolbox.signal.SignalWatchdog.check(context) { pending.finish() }
                if (!ScreenshotPrefs.isEnabled(context)) return
                try {
                    ScreenshotClipService.start(context)
                } catch (e: Exception) {
                    Log.w("ScreenshotClip", "boot start failed", e)
                    ScreenshotPrefs.recordError(context, "开机自启失败：${e.message}。去「自启动」里允许工具箱。")
                }
            }
        }
    }
}
