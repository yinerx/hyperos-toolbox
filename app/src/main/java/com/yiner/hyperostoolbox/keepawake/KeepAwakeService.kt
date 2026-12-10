package com.yiner.hyperostoolbox.keepawake

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.yiner.hyperostoolbox.MainActivity
import com.yiner.hyperostoolbox.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 保持常亮：前台服务在屏幕上放一个 1 像素、不可见、不挡触摸的悬浮窗，窗口带 FLAG_KEEP_SCREEN_ON。
 * 不改任何系统设置。窗口属于这个进程：进程被杀、手机重启，窗口立刻消失，屏幕休眠恢复正常。
 * （旧的屏幕唤醒锁在这台 Android 17 的机器上不起作用，所以不用。）
 */
class KeepAwakeService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private var overlay: View? = null
    private val expire = Runnable {
        Log.i(TAG, "timer finished")
        shutDown()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutDown()
            return START_NOT_STICKY
        }
        val minutes = intent?.getIntExtra(EXTRA_MINUTES, 0) ?: 0
        val endsAt = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
        if (!goForeground(endsAt)) {
            shutDown()
            return START_NOT_STICKY
        }
        main.removeCallbacks(expire)
        if (!showOverlay()) {
            shutDown()
            return START_NOT_STICKY
        }
        if (minutes > 0) main.postDelayed(expire, minutes * 60_000L)
        KeepAwake.set(true, endsAt, minutes)
        KeepAwake.refreshTile(this)
        Log.i(TAG, "keep awake on, minutes=$minutes")
        // 被系统杀掉后不自动重启：重启后常亮就该是关的。
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        main.removeCallbacks(expire)
        removeOverlay()
        KeepAwake.set(false, 0L)
        KeepAwake.refreshTile(this)
        super.onDestroy()
    }

    private fun showOverlay(): Boolean {
        if (overlay != null) return true
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "no overlay permission")
            return false
        }
        return try {
            val v = View(this)
            val lp = WindowManager.LayoutParams(
                1,
                1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                title = "keep_awake"
            }
            getSystemService(WindowManager::class.java).addView(v, lp)
            overlay = v
            true
        } catch (e: Exception) {
            Log.w(TAG, "add overlay failed", e)
            false
        }
    }

    private fun removeOverlay() {
        val v = overlay ?: return
        overlay = null
        try {
            getSystemService(WindowManager::class.java).removeView(v)
        } catch (_: Exception) {
        }
    }

    private fun shutDown() {
        main.removeCallbacks(expire)
        removeOverlay()
        KeepAwake.set(false, 0L)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun goForeground(endsAt: Long): Boolean = try {
        val n = buildNotification(endsAt)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
        true
    } catch (e: Exception) {
        Log.w(TAG, "startForeground failed", e)
        false
    }

    private fun buildNotification(endsAt: Long): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.keep_awake_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    description = getString(R.string.keep_awake_channel_desc)
                    setShowBadge(false)
                },
            )
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, KeepAwakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = if (endsAt == 0L) {
            "屏幕会一直亮着，直到你关闭"
        } else {
            "屏幕会亮到 " + SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(endsAt))
        }
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile_keep_awake)
            .setContentTitle(getString(R.string.keep_awake_title))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(Notification.Action.Builder(null, getString(R.string.keep_awake_stop), stop).build())
            .build()
    }

    companion object {
        private const val TAG = "KeepAwake"
        private const val CHANNEL = "keep_awake"
        private const val NOTIFICATION_ID = 2002
        private const val ACTION_STOP = "com.yiner.hyperostoolbox.keepawake.STOP"
        private const val EXTRA_MINUTES = "minutes"

        fun start(context: Context, minutes: Int) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, KeepAwakeService::class.java).putExtra(EXTRA_MINUTES, minutes),
            )
        }

        fun stop(context: Context) {
            // 用 stopService 即可：onDestroy 里会释放唤醒锁并刷新磁贴。
            context.stopService(Intent(context, KeepAwakeService::class.java))
        }
    }
}
