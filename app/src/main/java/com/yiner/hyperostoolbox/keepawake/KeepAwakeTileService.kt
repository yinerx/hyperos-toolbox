package com.yiner.hyperostoolbox.keepawake

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.widget.Toast
import com.yiner.hyperostoolbox.permissions.PermissionsActivity
import android.view.ContextThemeWrapper
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.yiner.hyperostoolbox.R

/**
 * 控制中心磁贴「保持常亮」。关着时点一下弹出时长选择；开着时点一下关掉。
 * 开着时磁贴是亮的，副标题显示剩余时间或「不限时」。
 */
class KeepAwakeTileService : TileService() {

    private val main = Handler(Looper.getMainLooper())
    private var listening = false
    private val tick = object : Runnable {
        override fun run() {
            if (!listening) return
            render()
            main.postDelayed(this, 15_000L)
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        listening = true
        current = this
        main.removeCallbacks(tick)
        tick.run()
    }

    override fun onStopListening() {
        listening = false
        if (current === this) current = null
        main.removeCallbacks(tick)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (KeepAwake.active) {
            KeepAwake.stop(applicationContext)
            // 服务销毁后会再刷新一次；这里先让磁贴立刻变灰。
            render(forceOff = true)
            return
        }
        if (isLocked) {
            unlockAndRun { showChooser() }
        } else {
            showChooser()
        }
    }

    private fun showChooser() {
        val options = KeepAwakeOption.entries
        val themed = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_DayNight)
        val dialog = AlertDialog.Builder(themed)
            .setTitle(getString(R.string.keep_awake_title))
            .setItems(options.map { it.label }.toTypedArray()) { _, which ->
                if (!KeepAwake.start(applicationContext, options[which])) {
                    Toast.makeText(applicationContext, "先在工具箱里允许「显示在其他应用上层」", Toast.LENGTH_LONG).show()
                    openPermissions()
                }
            }
            .setNegativeButton("取消", null)
            .create()
        showDialog(dialog)
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openPermissions() {
        val intent = Intent(this, PermissionsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    /** 控制中心正开着时，服务状态一变就立刻刷新磁贴。 */
    fun refreshNow() = main.post { if (listening) render() }

    private fun render(forceOff: Boolean = false) {
        val tile = qsTile ?: return
        val on = KeepAwake.active && !forceOff
        tile.label = getString(R.string.keep_awake_title)
        tile.subtitle = if (on) KeepAwake.statusText() else null
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    companion object {
        @Volatile
        var current: KeepAwakeTileService? = null
    }
}
