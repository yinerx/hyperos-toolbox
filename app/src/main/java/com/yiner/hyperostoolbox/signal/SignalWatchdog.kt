package com.yiner.hyperostoolbox.signal

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log

/**
 * 看门狗：系统信号被我们隐藏了，但叠放信号没在画（功能关了、无障碍被关、服务起不来），就把系统信号恢复。
 * 每 15 分钟左右、开机、应用更新后、打开工具箱时各检查一次。
 */
object SignalWatchdog {
    private const val TAG = "StackedSignal"
    private const val WAIT_FOR_SERVICE_MS = 15_000L

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = pending(c)
        if (!SignalPrefs.isEnabled(c) && !SignalPrefs.isHiddenByUs(c)) {
            am.cancel(pi)
            return
        }
        am.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            pi,
        )
    }

    private fun pending(c: Context) = PendingIntent.getBroadcast(
        c,
        31,
        Intent(c, SignalWatchdogReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** 立即能判断的情况直接处理；需要等服务起来的，返回 true 表示要稍后再查。 */
    private fun checkNow(c: Context, final: Boolean): Boolean {
        if (!SignalPrefs.isHiddenByUs(c)) return false
        // 「隐藏信号」模式本来就不画叠放信号，不能当成异常去恢复
        if (SignalPrefs.isHideOnly(c)) return false
        val reason = when {
            !SignalPrefs.isEnabled(c) -> "功能已关闭"
            !SignalController.isServiceEnabled(c) -> "无障碍服务没开"
            StackedSignalService.instance == null -> if (final) "叠放信号服务没在运行" else return true
            else -> null
        } ?: return false
        Log.w(TAG, "watchdog restore: $reason")
        SignalController.restore(c)
        SignalPrefs.setLastError(c, "已自动恢复系统信号（$reason）")
        return false
    }

    fun check(c: Context, onDone: () -> Unit = {}) {
        val app = c.applicationContext
        Thread {
            val again = try { checkNow(app, final = false) } catch (e: Exception) { Log.w(TAG, "watchdog", e); false }
            if (again) {
                Handler(Looper.getMainLooper()).postDelayed({
                    Thread {
                        try { checkNow(app, final = true) } catch (e: Exception) { Log.w(TAG, "watchdog", e) }
                        onDone()
                    }.start()
                }, WAIT_FOR_SERVICE_MS)
            } else {
                onDone()
            }
        }.start()
    }
}

class SignalWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        SignalWatchdog.check(context) { pending.finish() }
    }
}
