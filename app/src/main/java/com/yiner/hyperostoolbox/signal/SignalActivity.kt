package com.yiner.hyperostoolbox.signal

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yiner.hyperostoolbox.assistant.ShizukuShell
import com.yiner.hyperostoolbox.screenshot.HyperOsKeepAlive
import com.yiner.hyperostoolbox.ui.BackIcon
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.SettingRow
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import rikka.shizuku.Shizuku
import java.util.Locale
import java.util.concurrent.Executors

data class SignalUiState(
    val enabled: Boolean = false,
    val hiddenByUs: Boolean = false,
    val phone: Boolean = false,
    val writeSecure: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val serviceOn: Boolean = false,
    val serviceRunning: Boolean = false,
    val showLabel: Boolean = false,
    val dx: Float = 0f,
    val dy: Float = 0f,
    val ignoringBattery: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val busy: Boolean = false,
)

class SignalActivity : ComponentActivity() {
    private val ui = mutableStateOf(SignalUiState())
    private val io = Executors.newSingleThreadExecutor()
    private var enableAfterPhone = false
    private var enableAfterShizuku = false

    private val phoneLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        refresh()
        if (enableAfterPhone) {
            enableAfterPhone = false
            if (ok) turnOn() else refresh("没有「电话」权限读不到信号强度，开不了。可以到应用设置里手动允许。")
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
                    onToggle = { on -> if (on) turnOn() else turnOff(force = false) },
                    onRestore = { turnOff(force = true) },
                    onPhone = { phoneLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
                    onWriteSecure = { grantWriteSecure(thenEnable = false) },
                    onA11ySettings = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    onNudge = { x, y -> SignalPrefs.nudge(this, x, y); refresh(ui.value.message) },
                    onResetOffset = { SignalPrefs.resetOffset(this); refresh(ui.value.message) },
                    onShowLabel = { SignalPrefs.setShowLabel(this, it); refresh(ui.value.message) },
                    onAutoStart = { if (!HyperOsKeepAlive.openAutoStart(this)) toast("打不开自启动设置") },
                    onBattery = { if (!HyperOsKeepAlive.openBatteryPolicy(this)) toast("打不开省电策略设置") },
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

    private fun refresh(message: String? = null, busy: Boolean = false) {
        ui.value = SignalUiState(
            enabled = SignalPrefs.isEnabled(this),
            hiddenByUs = SignalPrefs.isHiddenByUs(this),
            phone = SignalController.hasPhonePermission(this),
            writeSecure = SignalController.hasWriteSecure(this),
            shizukuRunning = ShizukuShell.isRunning(),
            shizukuGranted = ShizukuShell.hasPermission(),
            serviceOn = SignalController.isServiceEnabled(this),
            serviceRunning = StackedSignalService.instance != null,
            showLabel = SignalPrefs.showLabel(this),
            dx = SignalPrefs.dx(this),
            dy = SignalPrefs.dy(this),
            ignoringBattery = HyperOsKeepAlive.isIgnoringBatteryOptimizations(this),
            message = message,
            error = SignalPrefs.lastError(this),
            busy = busy,
        )
    }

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

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REQ_SHIZUKU = 3003
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignalScreen(
    state: SignalUiState,
    onBack: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRestore: () -> Unit,
    onPhone: () -> Unit,
    onWriteSecure: () -> Unit,
    onA11ySettings: () -> Unit,
    onNudge: (Float, Float) -> Unit,
    onResetOffset: () -> Unit,
    onShowLabel: (Boolean) -> Unit,
    onAutoStart: () -> Unit,
    onBattery: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("叠放双卡信号", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(BackIcon, contentDescription = "返回") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        ) {
            Text(
                text = if (state.enabled) "叠放双卡信号 - 已开启" else "叠放双卡信号 - 已关闭",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "开启后，状态栏里系统自带的两个信号图标会被隐藏，换成 iOS 那样上下叠放的双卡信号：上排竖条是卡 1，下排圆点是卡 2。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(16.dp))
            SectionCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("叠放双卡信号", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            text = when {
                                state.enabled && state.serviceRunning -> "正在显示叠放信号"
                                state.enabled -> "已开启，等待无障碍服务启动"
                                state.hiddenByUs -> "系统信号仍被隐藏，点下面的按钮恢复"
                                else -> "系统信号正常显示"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Switch(checked = state.enabled, onCheckedChange = onToggle, enabled = !state.busy)
                }
            }

            Button(
                onClick = onRestore,
                enabled = !state.busy,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(52.dp),
            ) { Text("恢复系统信号", style = MaterialTheme.typography.titleMedium) }

            val note = state.message ?: state.error
            if (!note.isNullOrBlank()) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.message == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            SectionTitle("权限")
            SectionCard {
                SettingRow(
                    title = "电话",
                    subtitle = if (state.phone) "已允许，用来读取两张卡的信号强度" else "用来读取两张卡的信号强度，必须允许",
                    ok = state.phone,
                    actionLabel = if (state.phone) null else "去授权",
                    onAction = onPhone,
                )
                CardDivider()
                SettingRow(
                    title = "修改安全设置",
                    subtitle = when {
                        state.writeSecure -> "已获得，隐藏和恢复系统信号都不再依赖 Shizuku"
                        !state.shizukuRunning -> "需要 Shizuku 授予一次。先在 Shizuku 里启动服务"
                        !state.shizukuGranted -> "需要 Shizuku 授予一次，点授权后在弹窗里允许"
                        else -> "点授权，用 Shizuku 授予一次即可"
                    },
                    ok = state.writeSecure,
                    actionLabel = if (state.writeSecure || !state.shizukuRunning) null else "授权",
                    onAction = onWriteSecure,
                )
                CardDivider()
                SettingRow(
                    title = "无障碍服务",
                    subtitle = when {
                        state.serviceRunning -> "「叠放双卡信号」正在运行"
                        state.serviceOn -> "已开启，等待系统启动服务"
                        else -> "打开开关时会自动开启；也可以在系统无障碍设置里手动打开"
                    },
                    ok = state.serviceRunning,
                    actionLabel = "设置",
                    onAction = onA11ySettings,
                )
            }

            SectionTitle("位置微调")
            SectionCard {
                SettingRow(
                    title = "当前偏移",
                    subtitle = String.format(Locale.CHINA, "水平 %+.1f dp，垂直 %+.1f dp。每点一次移动 0.5 dp", state.dx, state.dy),
                    actionLabel = "重置",
                    onAction = onResetOffset,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                ) {
                    NudgeButton("左移", Modifier.weight(1f)) { onNudge(-0.5f, 0f) }
                    NudgeButton("右移", Modifier.weight(1f)) { onNudge(0.5f, 0f) }
                    NudgeButton("上移", Modifier.weight(1f)) { onNudge(0f, -0.5f) }
                    NudgeButton("下移", Modifier.weight(1f)) { onNudge(0f, 0.5f) }
                }
                CardDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("显示网络类型", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "在信号左边显示数据卡的 5G、4G",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.showLabel, onCheckedChange = onShowLabel)
                }
            }

            SectionTitle("HyperOS 后台保活")
            Text(
                text = "无障碍服务一般不会被清理，但建议也设好下面两项，重启后能更快恢复。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            SectionCard {
                SettingRow(title = "1. 自启动", subtitle = "在打开的页面里把「自启动」打开", actionLabel = "去开启", onAction = onAutoStart)
                CardDivider()
                SettingRow(
                    title = "2. 省电策略 → 无限制",
                    subtitle = if (state.ignoringBattery) "已不受电池优化限制" else "在打开的页面里选「无限制」",
                    ok = state.ignoringBattery,
                    actionLabel = "去设置",
                    onAction = onBattery,
                )
            }

            SectionTitle("说明")
            Text(
                text = "横屏、全屏应用、锁屏，以及下拉通知栏或控制中心时，叠放信号会暂时隐藏。\n" +
                    "工具箱被关闭、无障碍服务被关或出错时，会自动恢复系统信号；看门狗每 15 分钟左右也会检查一次。\n" +
                    "卸载工具箱之前，请先点「恢复系统信号」，否则系统信号会一直隐藏。万一忘了，重新安装工具箱再点一次恢复即可。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NudgeButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, shape = RoundedCornerShape(14.dp), modifier = modifier) { Text(label) }
}
