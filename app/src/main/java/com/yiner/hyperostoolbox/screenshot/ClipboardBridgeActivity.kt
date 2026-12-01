package com.yiner.hyperostoolbox.screenshot

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log

/**
 * 透明的一次性界面：在前台把指定图片写进剪贴板后立刻关闭。
 * 只在后台直接写剪贴板失败时兜底使用；也用于「复制最新截图」这种用户主动触发的操作。
 */
class ClipboardBridgeActivity : Activity() {
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || done) return
        done = true
        val uri = intent.getStringExtra(EXTRA_URI)?.let(Uri::parse)
        if (uri != null) {
            try {
                ClipPublisher.setClip(this, uri)
                ScreenshotPrefs.recordError(this, null)
            } catch (e: Exception) {
                Log.w("ScreenshotClip", "bridge setClip failed", e)
                ScreenshotPrefs.recordError(this, "写剪贴板失败：${e.message}")
            }
        }
        finish()
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        private const val EXTRA_URI = "uri"

        fun launch(context: Context, uri: Uri) {
            val intent = Intent(context, ClipboardBridgeActivity::class.java)
                .putExtra(EXTRA_URI, uri.toString())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            try {
                // 前台服务发起的界面启动在新系统上会被拦，借 PendingIntent 发送，成功与否取决于系统策略。
                val pi = PendingIntent.getActivity(context, 7, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                pi.send()
            } catch (e: Exception) {
                Log.w("ScreenshotClip", "bridge launch failed", e)
            }
        }
    }
}
