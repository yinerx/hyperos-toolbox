package com.yiner.hyperostoolbox.signal

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yiner.hyperostoolbox.assistant.ShizukuShell
import com.yiner.hyperostoolbox.permissions.PermissionsActivity
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.FootNote
import com.yiner.hyperostoolbox.ui.GlassButton
import com.yiner.hyperostoolbox.ui.ListRow
import com.yiner.hyperostoolbox.ui.NoteText
import com.yiner.hyperostoolbox.ui.RadioRow
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.SettingRow
import com.yiner.hyperostoolbox.ui.SwitchRow
import com.yiner.hyperostoolbox.ui.Tone
import com.yiner.hyperostoolbox.ui.ToolboxPage
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import rikka.shizuku.Shizuku
import java.util.Locale
import java.util.concurrent.Executors

/** 状态栏信号的三种显示方式，三选一。 */
enum class SignalMode { System, Stacked, Hidden }

data class SignalUiState(
    val mode: SignalMode = SignalMode.System,
    val hiddenByUs: Boolean = false,
    val phone: Boolean = false,
    val writeSecure: Boolean = false,
    val serviceOn: Boolean = false,
    val serviceRunning: Boolean = false,
    val showLabel: Boolean = false,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val hideWifi: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val busy: Boolean = false,
)

/**
 * 状态栏信号：显示系统信号 / 叠放双卡信号 / 隐藏信号。
 * 叠放和隐藏共用同一份 icon_blacklist 原值记录，切换时先恢复再改，逻辑都在 [SignalController] 里。
 */
class SignalActivity : ComponentActivity() {
    private val ui = mutableStateOf(SignalUiState())
    private val io = Executors.newSingleThreadExecutor()
    private var enableAfterPhone = false
    private var enableAfterShizuku = false

    private val phoneLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        refresh()
        if (enableAfterPhone) {
            enableAfterPhone = false
            if (ok) turnOn() else refresh("没有「电话」权限读不到信号强度，开不了。可以到「权限与服务」里手动允许。")
        }
    }

    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        refresh()
        if (enableAfterShizuku) {
            enableAfterShizuku = false
            if (result == PackageManager.PERMISSION_GRANTED) turnOn() else refresh("Shizuku 没有授权，开不了。")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        refresh()
        setContent {
            ToolboxTheme {
                SignalScreen(
                    state = ui.value,
                    onBack = { finish() },
                    onMode = { selectMode(it) },
                    onRestore = { turnOff(force = true) },
                    onNudge = { x, y -> SignalPrefs.nudge(this, x, y); refresh(ui.value.message) },
                    onResetOffset = { SignalPrefs.resetOffset(this); refresh(ui.value.message) },
                    onShowLabel = { SignalPrefs.setShowLabel(this, it); refresh(ui.value.message) },
                    onWifi = { setWifi(it) },
                    onPermissions = { startActivity(Intent(this, PermissionsActivity::class.java)) },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Shizuku.addRequestPermissionResultListener(shizukuListener)
    }

    override fun onStop() {
        super.onStop()
        Shizuku.removeRequestPermissionResultListener(shizukuListener)
    }

    override fun onResume() {
        super.onResume()
        refresh(ui.value.message)
        SignalWatchdog.check(this) { runOnUiThread { refresh(ui.value.message) } }
    }

    private fun currentMode(): SignalMode = when {
        SignalPrefs.isEnabled(this) -> SignalMode.Stacked
        SignalPrefs.isHideOnly(this) -> SignalMode.Hidden
        else -> SignalMode.System
    }

    private fun refresh(message: String? = null, busy: Boolean = false) {
        ui.value = SignalUiState(
            mode = currentMode(),
            hiddenByUs = SignalPrefs.isHiddenByUs(this),
            phone = SignalController.hasPhonePermission(this),
            writeSecure = SignalController.hasWriteSecure(this),
            serviceOn = SignalController.isServiceEnabled(this),
            serviceRunning = StackedSignalService.instance != null,
            showLabel = SignalPrefs.showLabel(this),
            dx = SignalPrefs.dx(this),
            dy = SignalPrefs.dy(this),
            hideWifi = SignalPrefs.hideWifi(this),
            message = message,
            error = SignalPrefs.lastError(this),
            busy = busy,
        )
    }

    private fun selectMode(target: SignalMode) {
        if (ui.value.busy) return
        val now = currentMode()
        when (target) {
            SignalMode.Stacked -> if (now != SignalMode.Stacked) turnOn()
            SignalMode.Hidden -> if (now != SignalMode.Hidden) hideOn()
            SignalMode.System -> when {
                now == SignalMode.Hidden -> hideOff()
                now == SignalMode.Stacked || SignalPrefs.isHiddenByUs(this) -> turnOff(force = false)
            }
        }
    }

    // ---- 叠放双卡信号（原「叠放双卡信号」页的开关逻辑，未改动） ----

    /** 让 Shizuku 授予 WRITE_SECURE_SETTINGS。返回 true 表示已经有了。 */
    private fun grantWriteSecure(thenEnable: Boolean): Boolean {
        if (SignalController.hasWriteSecure(this)) return true
        if (!ShizukuShell.isRunning()) {
            refresh("需要先打开 Shizuku 并启动服务，工具箱才能拿到「修改安全设置」权限。也可以在电脑上执行：adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS")
            return false
        }
        if (!ShizukuShell.hasPermission()) {
            enableAfterShizuku = thenEnable
            try {
                Shizuku.requestPermission(REQ_SHIZUKU)
            } catch (e: Exception) {
                refresh("无法弹出 Shizuku 授权：${e.message}")
            }
            return false
        }
        refresh("正在用 Shizuku 授权…", busy = true)
        io.execute {
            val msg = try {
                SignalController.grantWriteSecureWithShizuku(this)
                if (SignalController.hasWriteSecure(this)) null else "授权没有生效，请确认 Shizuku 正在运行后再试"
            } catch (e: Exception) {
                "授权失败：${e.message}"
            }
            runOnUiThread {
                if (msg != null) refresh(msg)
                else if (thenEnable) turnOn() else refresh("已获得「修改安全设置」权限，以后不依赖 Shizuku 也能恢复系统信号。")
            }
        }
        return false
    }

    private fun turnOn() {
        if (!SignalController.hasPhonePermission(this)) {
            enableAfterPhone = true
            phoneLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            return
        }
        if (!grantWriteSecure(thenEnable = true)) return
        refresh("正在开启…", busy = true)
        io.execute {
            val msg = try {
                SignalController.readBlacklist(this)
                // 「隐藏信号」模式开着时先关掉并恢复原值，两种模式不会抢着改
                if (SignalPrefs.isHideOnly(this)) SignalController.disableHideOnly(this)
                SignalPrefs.setLastError(this, null)
                SignalPrefs.setEnabled(this, true)
                val running = StackedSignalService.instance
                if (running != null) running.requestRefresh()
                if (!SignalController.enableService(this)) {
                    "请在系统的无障碍设置里打开「叠放双卡信号」。"
                } else {
                    SignalWatchdog.schedule(this)
                    "已开启。系统信号已换成叠放样式，位置不准可以在下面微调。"
                }
            } catch (e: Exception) {
                SignalPrefs.setEnabled(this, false)
                "开启失败：${e.message}"
            }
            runOnUiThread {
                refresh(msg)
                // 无障碍服务是系统异步拉起的，稍后再读一次状态，不然会一直写「等待启动」
                window.decorView.postDelayed({ if (!isDestroyed) refresh(ui.value.message) }, 1500L)
                if (msg.startsWith("请在系统")) startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
    }

    private fun turnOff(force: Boolean) {
        refresh("正在恢复…", busy = true)
        io.execute {
            val ok = SignalController.turnOff(this, force)
            SignalWatchdog.schedule(this)
            runOnUiThread { refresh(if (ok) "已恢复系统信号" else "恢复失败，请看上面的错误提示") }
        }
    }

    // ---- 隐藏信号（原「隐藏信号」页的开关逻辑，未改动） ----

    /** 没有「修改安全设置」权限时，试着用 Shizuku 授予一次。返回 true 表示已经有了。 */
    private fun ensureWriteSecure(): Boolean {
        if (SignalController.hasWriteSecure(this)) return true
        if (ShizukuShell.isRunning() && ShizukuShell.hasPermission()) {
            SignalController.grantWriteSecureWithShizuku(this)
            if (SignalController.hasWriteSecure(this)) return true
        } else if (ShizukuShell.isRunning()) {
            try { Shizuku.requestPermission(REQ_SHIZUKU_HIDE) } catch (_: Exception) {}
        }
        return false
    }

    private fun hideOn() {
        val switching = SignalPrefs.isEnabled(this)
        refresh("正在隐藏…", busy = true)
        io.execute {
            val msg = try {
                if (!ensureWriteSecure() && !(ShizukuShell.isRunning() && ShizukuShell.hasPermission())) {
                    "需要「修改安全设置」权限：先到「权限与服务」里授权一次，或在电脑上执行 adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
                } else {
                    SignalPrefs.setLastError(this, null)
                    SignalController.enableHideOnly(this)
                    SignalWatchdog.schedule(this)
                    if (switching) "已隐藏信号，并关闭了叠放双卡信号" else "已隐藏信号"
                }
            } catch (e: Exception) {
                SignalPrefs.setHideOnly(this, false)
                "隐藏失败：${e.message}"
            }
            runOnUiThread { refresh(msg) }
        }
    }

    private fun hideOff() {
        refresh("正在恢复…", busy = true)
        io.execute {
            val ok = SignalController.disableHideOnly(this)
            SignalWatchdog.schedule(this)
            runOnUiThread { refresh(if (ok) "已恢复系统信号" else "恢复失败，请看上面的错误提示") }
        }
    }

    private fun setWifi(v: Boolean) {
        SignalPrefs.setHideWifi(this, v)
        if (!SignalPrefs.isHideOnly(this)) {
            refresh(ui.value.message)
            return
        }
        refresh("正在应用…", busy = true)
        io.execute {
            val msg = try {
                SignalController.applyHideOnly(this)
                if (v) "已同时隐藏 Wi-Fi" else "已显示 Wi-Fi"
            } catch (e: Exception) {
                "应用失败：${e.message}"
            }
            runOnUiThread { refresh(msg) }
        }
    }

    private companion object {
        const val REQ_SHIZUKU = 3003
        const val REQ_SHIZUKU_HIDE = 3004
    }
}

@Composable
internal fun SignalScreen(
    state: SignalUiState,
    onBack: () -> Unit,
    onMode: (SignalMode) -> Unit,
    onRestore: () -> Unit,
    onNudge: (Float, Float) -> Unit,
    onResetOffset: () -> Unit,
    onShowLabel: (Boolean) -> Unit,
    onWifi: (Boolean) -> Unit,
    onPermissions: () -> Unit,
) {
    val stacked = state.mode == SignalMode.Stacked
    val hidden = state.mode == SignalMode.Hidden
    ToolboxPage(
        title = "状态栏",
        onBack = onBack,
        subtitle = "选择状态栏移动信号的显示方式，三种方式只能选一种。",
    ) {
        SectionTitle("信号显示")
        SectionCard {
            RadioRow(
                title = "显示系统信号",
                subtitle = when {
                    state.mode == SignalMode.System && state.hiddenByUs -> "系统信号仍被隐藏，点这里恢复"
                    else -> "恢复系统原样，什么都不改"
                },
                selected = state.mode == SignalMode.System,
                enabled = !state.busy,
                onClick = { onMode(SignalMode.System) },
            )
            CardDivider(indent = true)
            RadioRow(
                title = "叠放双卡信号",
                subtitle = when {
                    stacked && state.serviceRunning -> "正在显示：上排竖条是卡 1，下排圆点是卡 2"
                    stacked -> "已选择，等待无障碍服务启动"
                    else -> "iOS 那样上下叠放：上排竖条是卡 1，下排圆点是卡 2"
                },
                selected = stacked,
                enabled = !state.busy,
                onClick = { onMode(SignalMode.Stacked) },
            )
            CardDivider(indent = true)
            RadioRow(
                title = "隐藏信号",
                subtitle = "完全隐藏移动信号，不画任何图标，也不需要无障碍服务",
                selected = hidden,
                enabled = !state.busy,
                onClick = { onMode(SignalMode.Hidden) },
            )
        }

        val note = state.message ?: state.error
        if (!note.isNullOrBlank()) NoteText(note, error = state.message == null)

        if (stacked) {
            SectionTitle("叠放双卡信号")
            SectionCard {
                SwitchRow(
                    title = "显示网络类型",
                    subtitle = "在信号左边显示数据卡的 5G、4G",
                    checked = state.showLabel,
                    onCheckedChange = onShowLabel,
                )
                CardDivider()
                ListRow(
                    title = "位置微调",
                    subtitle = String.format(Locale.CHINA, "水平 %+.1f dp，垂直 %+.1f dp。每点一次移动 0.5 dp", state.dx, state.dy),
                    trailing = { GlassButton("重置", onResetOffset) },
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                ) {
                    GlassButton("左移", { onNudge(-0.5f, 0f) }, Modifier.weight(1f))
                    GlassButton("右移", { onNudge(0.5f, 0f) }, Modifier.weight(1f))
                    GlassButton("上移", { onNudge(0f, -0.5f) }, Modifier.weight(1f))
                    GlassButton("下移", { onNudge(0f, 0.5f) }, Modifier.weight(1f))
                }
                CardDivider()
                ListRow(
                    title = "电话权限",
                    subtitle = "读取两张卡的信号强度",
                    ok = state.phone,
                    value = if (state.phone) "已允许" else "去处理",
                    valueTone = if (state.phone) Tone.Normal else Tone.Warn,
                    onClick = onPermissions,
                )
                CardDivider()
                ListRow(
                    title = "无障碍服务",
                    subtitle = "在原来系统信号的位置画叠放信号",
                    ok = state.serviceRunning,
                    value = when {
                        state.serviceRunning -> "运行中"
                        state.serviceOn -> "等待启动"
                        else -> "去处理"
                    },
                    valueTone = if (state.serviceRunning) Tone.Normal else Tone.Warn,
                    onClick = onPermissions,
                )
            }
        }

        SectionTitle(if (hidden) "隐藏信号" else "隐藏信号时可用")
        SectionCard(enabled = hidden) {
            SwitchRow(
                title = "同时隐藏 Wi-Fi",
                subtitle = "Wi-Fi 图标也一起藏起来，Wi-Fi 本身照常工作",
                checked = state.hideWifi,
                onCheckedChange = onWifi,
                enabled = hidden && !state.busy,
            )
        }

        SectionTitle("出问题时")
        SectionCard {
            SettingRow(
                title = "恢复系统信号",
                subtitle = "强制把系统信号放回来。卸载工具箱之前先点一次",
                actionLabel = "恢复",
                onAction = onRestore,
                enabled = !state.busy,
            )
        }
        FootNote(
            "横屏、全屏应用、锁屏，以及下拉通知栏或控制中心时，叠放信号会暂时隐藏。\n" +
                "工具箱被关闭、无障碍服务被关或出错时，会自动恢复系统信号；看门狗每 15 分钟左右也会检查一次。\n" +
                "卸载工具箱之前，请先点「恢复系统信号」，否则系统信号会一直隐藏。万一忘了，重新安装工具箱再点一次恢复即可。",
        )
    }
}
