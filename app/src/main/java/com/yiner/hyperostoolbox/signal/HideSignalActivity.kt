package com.yiner.hyperostoolbox.signal

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.yiner.hyperostoolbox.ui.BackIcon
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.SettingRow
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

data class HideSignalUiState(
    val on: Boolean = false,
    val hideWifi: Boolean = false,
    val writeSecure: Boolean = false,
    val stackedWasOn: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val busy: Boolean = false,
)

/**
 * 隐藏信号：只往 icon_blacklist 里加 mobile（可选再加 wifi），不画任何图标，也不需要无障碍服务。
 * 和「叠放双卡信号」共用同一份原值记录，两者互斥，切换时先恢复再改。
 */
class HideSignalActivity : ComponentActivity() {
    private val ui = mutableStateOf(HideSignalUiState())
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        refresh()
        setContent {
            ToolboxTheme {
                HideSignalScreen(
                    state = ui.value,
                    onBack = { finish() },
                    onToggle = { on -> if (on) turnOn() else turnOff() },
                    onWifi = { setWifi(it) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh(ui.value.message)
    }

    private fun refresh(message: String? = null, busy: Boolean = false) {
        ui.value = HideSignalUiState(
            on = SignalPrefs.isHideOnly(this),
            hideWifi = SignalPrefs.hideWifi(this),
            writeSecure = SignalController.hasWriteSecure(this),
            stackedWasOn = SignalPrefs.isEnabled(this),
            message = message,
            error = SignalPrefs.lastError(this),
            busy = busy,
        )
    }

    /** 没有「修改安全设置」权限时，试着用 Shizuku 授予一次。返回 true 表示已经有了。 */
    private fun ensureWriteSecure(): Boolean {
        if (SignalController.hasWriteSecure(this)) return true
        if (ShizukuShell.isRunning() && ShizukuShell.hasPermission()) {
            SignalController.grantWriteSecureWithShizuku(this)
            if (SignalController.hasWriteSecure(this)) return true
        } else if (ShizukuShell.isRunning()) {
            try { Shizuku.requestPermission(REQ_SHIZUKU) } catch (_: Exception) {}
        }
        return false
    }

    private fun turnOn() {
        val switching = SignalPrefs.isEnabled(this)
        refresh("正在隐藏…", busy = true)
        io.execute {
            val msg = try {
                if (!ensureWriteSecure() && !(ShizukuShell.isRunning() && ShizukuShell.hasPermission())) {
                    "需要「修改安全设置」权限：先在叠放双卡信号里授权一次，或在电脑上执行 adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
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

    private fun turnOff() {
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
        const val REQ_SHIZUKU = 3004
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HideSignalScreen(
    state: HideSignalUiState,
    onBack: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onWifi: (Boolean) -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("隐藏信号", fontWeight = FontWeight.SemiBold) },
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
                text = if (state.on) "隐藏信号 - 已开启" else "隐藏信号 - 已关闭",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "把状态栏的移动信号图标完全隐藏，不画任何替代图标，也不需要无障碍服务。和「叠放双卡信号」二选一，打开其中一个会自动关掉另一个，关闭时恢复成原来的设置。",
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
                        Text("隐藏信号", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            text = when {
                                state.on -> "移动信号已隐藏"
                                state.stackedWasOn -> "叠放双卡信号正在使用，打开后会自动关掉它"
                                else -> "系统信号正常显示"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Switch(checked = state.on, onCheckedChange = onToggle, enabled = !state.busy)
                }
                CardDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("同时隐藏 Wi-Fi", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            text = "默认关闭。打开后 Wi-Fi 图标也不再显示",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Switch(checked = state.hideWifi, onCheckedChange = onWifi, enabled = !state.busy)
                }
            }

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
                    title = "修改安全设置",
                    subtitle = if (state.writeSecure) "已获得，隐藏和恢复都不再依赖 Shizuku" else "需要授予一次，可以用 Shizuku，也可以在电脑上用 adb 授予",
                    ok = state.writeSecure,
                )
            }
        }
    }
}
