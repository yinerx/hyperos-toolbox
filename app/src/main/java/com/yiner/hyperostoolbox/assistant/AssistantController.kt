package com.yiner.hyperostoolbox.assistant

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.TileService
import java.util.concurrent.Executors

sealed class SwitchResult {
    data class Success(val assistant: Assistant, val path: WritePath) : SwitchResult()
    data class Failure(val message: String) : SwitchResult()
}

enum class WritePath { DIRECT, SHIZUKU, MIXED }

data class CurrentState(
    val assistant: Assistant?,
    val powerKeyValue: String?,
    val roleHolder: String?,
    val source: String,
)

object AssistantController {
    private const val PREFS = "assistant_toggle"
    private const val PREF_LAST = "last_assistant"
    private const val ROLE_ASSISTANT = "android.app.role.ASSISTANT"

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun hasDirectWritePermission(context: Context): Boolean {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED ||
            Settings.System.canWrite(context)
    }

    fun readPowerKey(context: Context): String? {
        return try {
            Settings.System.getString(context.contentResolver, PowerKey.KEY)
        } catch (_: Throwable) {
            null
        }
    }

    fun readSecureAssistantPackage(context: Context): String? {
        val keys = listOf("assistant", "voice_interaction_service")
        for (key in keys) {
            val raw = try {
                Settings.Secure.getString(context.contentResolver, key)
            } catch (_: Throwable) {
                null
            }
            val pkg = raw?.substringBefore("/")?.trim().orEmpty()
            if (pkg.isNotEmpty() && pkg != "null") return pkg
        }
        return null
    }

    fun readCurrent(context: Context): CurrentState {
        val powerKey = readPowerKey(context)
        val cached = Assistant.fromId(prefs(context).getString(PREF_LAST, null))
        // Never call Shizuku here: this is used from the UI/tile thread.
        // Settings.Secure already reflects the current assistant after a successful switch.
        if (powerKey == PowerKey.LAUNCH_VOICE_ASSISTANT) {
            return CurrentState(Assistant.XIAOAI, powerKey, readSecureAssistantPackage(context), "power_key")
        }
        val holder = readSecureAssistantPackage(context)
        val fromRole = Assistant.fromRoleHolder(holder)
        val assistant = fromRole ?: cached
        val source = when {
            fromRole != null -> "secure"
            cached != null -> "cached"
            else -> "unknown"
        }
        return CurrentState(assistant, powerKey, holder, source)
    }

    fun switchTo(context: Context, target: Assistant): SwitchResult {
        val availability = AssistantDetector.inspect(context.packageManager, target)
        if (!availability.installed) {
            return SwitchResult.Failure("${target.displayName} 未安装")
        }
        if (!availability.selectable) {
            return SwitchResult.Failure(availability.disabledReason ?: "无法切换到 ${target.displayName}")
        }

        var usedShizuku = false
        var usedDirect = false
        try {
            if (target.needsAssistantRole) {
                usedShizuku = true
                setRoleHolder(target.packageName)
                val holder = readRoleHolderViaShizuku()
                if (holder != target.packageName) {
                    return SwitchResult.Failure("未能把默认助理改成 ${target.displayName}（当前：$holder）")
                }
            }
            when (val keyResult = setPowerKey(context, target.powerKeyValue)) {
                is PowerKeyWrite.Ok -> {
                    if (keyResult.path == WritePath.DIRECT) usedDirect = true
                    if (keyResult.path == WritePath.SHIZUKU) usedShizuku = true
                }
                is PowerKeyWrite.Failed -> return SwitchResult.Failure(keyResult.message)
            }
        } catch (e: Exception) {
            return SwitchResult.Failure(e.message?.ifBlank { null } ?: "切换失败")
        }

        prefs(context).edit().putString(PREF_LAST, target.id).apply()
        refreshTile(context)
        val path = when {
            usedShizuku && usedDirect -> WritePath.MIXED
            usedDirect && !usedShizuku -> WritePath.DIRECT
            else -> WritePath.SHIZUKU
        }
        return SwitchResult.Success(target, path)
    }

    fun nextInCycle(context: Context): Assistant? {
        val selectable = AssistantOrderStore.selectable(context)
        if (selectable.isEmpty()) return null
        val current = readCurrent(context).assistant
        val index = selectable.indexOf(current)
        return if (index < 0) selectable.first() else selectable[(index + 1) % selectable.size]
    }

    fun switchToAsync(context: Context, target: Assistant, callback: (SwitchResult) -> Unit) {
        val app = context.applicationContext
        io.execute {
            val result = switchTo(app, target)
            main.post { callback(result) }
        }
    }

    fun cycleAsync(context: Context, callback: (SwitchResult) -> Unit) {
        val app = context.applicationContext
        io.execute {
            val next = nextInCycle(app)
            val result = if (next == null) {
                SwitchResult.Failure("没有可切换的助理")
            } else {
                switchTo(app, next)
            }
            main.post { callback(result) }
        }
    }

    private fun setRoleHolder(packageName: String) {
        ShizukuShell.exec("cmd role add-role-holder $ROLE_ASSISTANT $packageName")
    }

    private fun readRoleHolderViaShizuku(): String? {
        val raw = ShizukuShell.exec("cmd role get-role-holders $ROLE_ASSISTANT").trim()
        if (raw.isEmpty() || raw == "null") return null
        return raw.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
    }

    private fun roleHolderOrNull(): String? {
        return if (ShizukuShell.hasPermission()) {
            try {
                readRoleHolderViaShizuku()
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    private fun setPowerKey(context: Context, value: String): PowerKeyWrite {
        try {
            val ok = Settings.System.putString(context.contentResolver, PowerKey.KEY, value)
            if (ok && readPowerKey(context) == value) {
                return PowerKeyWrite.Ok(WritePath.DIRECT)
            }
        } catch (_: Throwable) {
        }
        if (!ShizukuShell.isRunning()) {
            return PowerKeyWrite.Failed(directFailMessage(context, "Shizuku 未运行，请先在 Shizuku 里启动"))
        }
        if (!ShizukuShell.hasPermission()) {
            return PowerKeyWrite.Failed(directFailMessage(context, "尚未授权 Shizuku"))
        }
        try {
            ShizukuShell.exec("settings put system ${PowerKey.KEY} $value")
        } catch (e: Exception) {
            return PowerKeyWrite.Failed(e.message ?: "写入系统设置失败")
        }
        return if (readPowerKey(context) == value) {
            PowerKeyWrite.Ok(WritePath.SHIZUKU)
        } else {
            PowerKeyWrite.Failed("写入后校验失败，当前值：${readPowerKey(context)}")
        }
    }

    private fun directFailMessage(context: Context, shizukuReason: String): String {
        return if (hasDirectWritePermission(context)) {
            "无法直接改系统设置，$shizukuReason"
        } else {
            shizukuReason
        }
    }

    private fun refreshTile(context: Context) {
        try {
            TileService.requestListeningState(
                context,
                ComponentName(context, AssistantTileService::class.java),
            )
        } catch (_: Throwable) {
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

private sealed class PowerKeyWrite {
    data class Ok(val path: WritePath) : PowerKeyWrite()
    data class Failed(val message: String) : PowerKeyWrite()
}
