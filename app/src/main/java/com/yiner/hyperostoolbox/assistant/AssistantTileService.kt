package com.yiner.hyperostoolbox.assistant

import com.yiner.hyperostoolbox.R

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

class AssistantTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onClick() {
        super.onClick()
        if (!canSwitchNow()) {
            openApp()
            return
        }
        qsTile?.apply {
            state = Tile.STATE_UNAVAILABLE
            subtitle = "切换中…"
            updateTile()
        }
        AssistantController.cycleAsync(applicationContext) { result ->
            when (result) {
                is SwitchResult.Success -> {
                    render(result.assistant)
                    Toast.makeText(
                        applicationContext,
                        "已切换为 ${result.assistant.displayName}",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                is SwitchResult.Failure -> {
                    render()
                    Toast.makeText(applicationContext, result.message, Toast.LENGTH_SHORT).show()
                    openApp()
                }
            }
        }
    }

    private fun canSwitchNow(): Boolean {
        val next = AssistantController.nextInCycle(applicationContext) ?: return false
        if (next.needsAssistantRole) {
            return ShizukuShell.hasPermission()
        }
        return AssistantController.hasDirectWritePermission(applicationContext) ||
            ShizukuShell.hasPermission()
    }

    private fun render(override: Assistant? = null) {
        val tile = qsTile ?: return
        val assistant = override ?: AssistantController.readCurrent(applicationContext).assistant
        tile.label = getString(R.string.tile_label)
        if (assistant != null) {
            tile.subtitle = assistant.displayName
            tile.state = if (assistant == Assistant.XIAOAI) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        } else {
            tile.subtitle = getString(R.string.tile_unknown)
            tile.state = Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, AssistantActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
