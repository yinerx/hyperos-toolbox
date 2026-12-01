package com.yiner.hyperostoolbox.screenshot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.yiner.hyperostoolbox.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 前台服务：监听 MediaStore 图片变化，发现新截图就复制到剪贴板。
 */
class ScreenshotClipService : Service() {

    private lateinit var thread: HandlerThread
    private lateinit var worker: Handler
    private var observer: ContentObserver? = null
    private val retries = HashMap<Long, Int>()

    private val scan = Runnable { scanNow() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        thread = HandlerThread("screenshot-clip").apply { start() }
        worker = Handler(thread.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ScreenshotPrefs.setEnabled(this, false)
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!goForeground(getString(R.string.screenshot_watching))) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!hasImagePermission(this)) {
            ScreenshotPrefs.recordError(this, "没有读取相册的权限，服务已停止。回到工具箱重新授权。")
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        if (observer == null) {
            worker.post {
                if (ScreenshotPrefs.lastSeenId(this) < 0) {
                    ScreenshotPrefs.setLastSeenId(this, runCatching { ScreenshotRepository.maxImageId(this) }.getOrDefault(0L))
                }
            }
            val obs = object : ContentObserver(worker) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    worker.removeCallbacks(scan)
                    worker.postDelayed(scan, DEBOUNCE_MS)
                }
            }
            contentResolver.registerContentObserver(ScreenshotRepository.collection, true, obs)
            observer = obs
            Log.i(TAG, "observer registered")
        }
        return START_STICKY
    }

    override fun onDestroy() {
        observer?.let { contentResolver.unregisterContentObserver(it) }
        observer = null
        thread.quitSafely()
        super.onDestroy()
    }

    private fun scanNow() {
        val lastSeen = ScreenshotPrefs.lastSeenId(this)
        val rows = try {
            ScreenshotRepository.newScreenshots(this, lastSeen)
        } catch (e: SecurityException) {
            ScreenshotPrefs.recordError(this, "读取相册被拒绝：${e.message}")
            return
        } catch (e: Exception) {
            Log.w(TAG, "query failed", e)
            return
        }
        if (rows.isEmpty()) return
        // 同时来了好几张，只把最新一张放进剪贴板；但游标要越过全部。
        val newest = rows.last()
        if (newest.size <= 0L && retryLater(newest.id)) return
        val uri = try {
            ClipPublisher.stage(this, newest)
        } catch (e: Exception) {
            if (retryLater(newest.id)) return
            ScreenshotPrefs.recordError(this, "复制截图失败：${e.message}")
            ScreenshotPrefs.setLastSeenId(this, newest.id)
            return
        }
        ScreenshotPrefs.setLastSeenId(this, maxOf(lastSeen, newest.id))
        retries.remove(newest.id)
        try {
            ClipPublisher.setClip(this, uri)
            ScreenshotPrefs.recordCopy(this, newest.displayName, uri.toString())
            Log.i(TAG, "clip set: ${newest.displayName} -> $uri")
            val time = SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date())
            updateNotification(getString(R.string.screenshot_copied_at, time))
        } catch (e: Exception) {
            Log.w(TAG, "setPrimaryClip failed, fallback to bridge activity", e)
            ScreenshotPrefs.recordError(this, "后台写剪贴板失败：${e.message}")
            ClipboardBridgeActivity.launch(this, uri)
        }
    }

    private fun retryLater(id: Long): Boolean {
        val n = retries.getOrDefault(id, 0)
        if (n >= MAX_RETRIES) {
            retries.remove(id)
            return false
        }
        retries[id] = n + 1
        worker.postDelayed(scan, RETRY_MS)
        return true
    }

    private fun buildNotification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.screenshot_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    description = getString(R.string.screenshot_channel_desc)
                    setShowBadge(false)
                },
            )
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, ScreenshotActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenshotClipService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile_screenshot)
            .setContentTitle(getString(R.string.screenshot_title))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(Notification.Action.Builder(null, getString(R.string.screenshot_stop), stop).build())
            .build()
    }

    private fun goForeground(text: String): Boolean = try {
        val n = buildNotification(text)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
        true
    } catch (e: Exception) {
        Log.w(TAG, "startForeground failed", e)
        ScreenshotPrefs.recordError(this, "系统不允许启动后台服务：${e.message}")
        false
    }

    private fun updateNotification(text: String) {
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
        } catch (_: SecurityException) {
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    companion object {
        private const val TAG = "ScreenshotClip"
        private const val CHANNEL = "screenshot_clip"
        private const val NOTIFICATION_ID = 2001
        private const val ACTION_STOP = "com.yiner.hyperostoolbox.screenshot.STOP"
        private const val DEBOUNCE_MS = 400L
        private const val RETRY_MS = 500L
        private const val MAX_RETRIES = 8

        fun imagePermission(): String =
            if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_IMAGES
            else android.Manifest.permission.READ_EXTERNAL_STORAGE

        fun hasImagePermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, imagePermission()) == PackageManager.PERMISSION_GRANTED

        /** Android 14+ 只给了「部分照片」时为 true。 */
        fun hasPartialImageAccess(context: Context): Boolean =
            Build.VERSION.SDK_INT >= 34 && !hasImagePermission(context) &&
                ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
                ) == PackageManager.PERMISSION_GRANTED

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ScreenshotClipService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ScreenshotClipService::class.java))
        }
    }
}
