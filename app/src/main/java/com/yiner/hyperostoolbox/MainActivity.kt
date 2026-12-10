package com.yiner.hyperostoolbox

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yiner.hyperostoolbox.assistant.AssistantActivity
import com.yiner.hyperostoolbox.assistant.TileActivity
import com.yiner.hyperostoolbox.keepawake.KeepAwakeActivity
import com.yiner.hyperostoolbox.permissions.PermissionsActivity
import com.yiner.hyperostoolbox.screenshot.ScreenshotActivity
import com.yiner.hyperostoolbox.signal.SignalActivity
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.GlassButton
import com.yiner.hyperostoolbox.ui.GlassIconButton
import com.yiner.hyperostoolbox.ui.GroupColors
import com.yiner.hyperostoolbox.ui.InfoIcon
import com.yiner.hyperostoolbox.ui.ListRow
import com.yiner.hyperostoolbox.ui.MoreIcon
import com.yiner.hyperostoolbox.ui.PowerIcon
import com.yiner.hyperostoolbox.ui.ScreenshotIcon
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.ShieldIcon
import com.yiner.hyperostoolbox.ui.SignalIcon
import com.yiner.hyperostoolbox.ui.TileIcon
import com.yiner.hyperostoolbox.ui.SunIcon
import com.yiner.hyperostoolbox.keepawake.KeepAwake
import com.yiner.hyperostoolbox.ui.Tone
import com.yiner.hyperostoolbox.ui.Toolbox
import com.yiner.hyperostoolbox.ui.ToolboxPage
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import com.yiner.hyperostoolbox.ui.UpdateIcon
import com.yiner.hyperostoolbox.update.RemoteUpdate
import com.yiner.hyperostoolbox.update.UpdateChecker
import com.yiner.hyperostoolbox.update.UpdateException
import com.yiner.hyperostoolbox.update.UpdateResult
import java.io.File
import java.util.concurrent.Executors

data class HomeState(
    val summary: HomeSummary = HomeSummary(),
    val checking: Boolean = false,
    val updateLine: String? = null,
    val available: RemoteUpdate? = null,
    val showDialog: Boolean = false,
    val progress: Float? = null,
    val downloading: Boolean = false,
    val downloaded: File? = null,
)

class MainActivity : ComponentActivity() {
    private val ui = mutableStateOf(HomeState())
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ToolboxTheme {
                HomeScreen(
                    state = ui.value,
                    onOpen = { cls -> startActivity(Intent(this, cls)) },
                    onCheckUpdate = { checkUpdate(manual = true) },
                    onShowUpdate = { ui.value = ui.value.copy(showDialog = true) },
                    onDismissUpdate = { ui.value = ui.value.copy(showDialog = false) },
                    onInstall = { downloadAndInstall() },
                    onHomepage = { openHomepage() },
                )
            }
        }
        if (savedInstanceState == null && shouldAutoCheck()) checkUpdate(manual = false)
    }

    override fun onResume() {
        super.onResume()
        ui.value = ui.value.copy(summary = HomeSummary.read(this))
    }

    private fun shouldAutoCheck(): Boolean {
        val prefs = getSharedPreferences("update", MODE_PRIVATE)
        val last = prefs.getLong("last_auto_check", 0L)
        val now = System.currentTimeMillis()
        if (now - last < 6 * 60 * 60 * 1000L) return false
        prefs.edit().putLong("last_auto_check", now).apply()
        return true
    }

    private fun checkUpdate(manual: Boolean) {
        if (ui.value.checking) return
        ui.value = ui.value.copy(checking = true, updateLine = if (manual) "正在检查…" else ui.value.updateLine)
        io.execute {
            val result = UpdateChecker.check()
            runOnUiThread {
                ui.value = when (result) {
                    is UpdateResult.Available -> ui.value.copy(
                        checking = false,
                        available = result.update,
                        updateLine = "有新版本 ${result.update.versionName}",
                        showDialog = manual,
                    )
                    UpdateResult.UpToDate -> ui.value.copy(
                        checking = false,
                        updateLine = if (manual) "已经是最新版" else null,
                    )
                    is UpdateResult.Failed -> ui.value.copy(
                        checking = false,
                        updateLine = if (manual) result.message else null,
                    )
                }
            }
        }
    }

    private fun downloadAndInstall() {
        val update = ui.value.available ?: return
        ui.value.downloaded?.takeIf { it.exists() }?.let {
            UpdateChecker.install(this, it)
            return
        }
        if (ui.value.downloading) return
        ui.value = ui.value.copy(downloading = true, progress = null)
        io.execute {
            try {
                val file = UpdateChecker.download(this, update.downloadUrl) { p ->
                    runOnUiThread { ui.value = ui.value.copy(progress = p) }
                }
                runOnUiThread {
                    ui.value = ui.value.copy(downloading = false, downloaded = file)
                    if (!UpdateChecker.install(this, file)) {
                        toast("先允许「安装未知应用」，回来再点一次安装")
                    }
                }
            } catch (e: UpdateException) {
                runOnUiThread {
                    ui.value = ui.value.copy(downloading = false, updateLine = e.message)
                    toast(e.message ?: "下载失败")
                }
            }
        }
    }

    private fun openHomepage() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}")))
        } catch (_: Exception) {
            toast("没有可以打开网页的应用")
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun HomeScreen(
    state: HomeState,
    onOpen: (Class<out Activity>) -> Unit,
    onCheckUpdate: () -> Unit,
    onShowUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onInstall: () -> Unit,
    onHomepage: () -> Unit,
) {
    val c = Toolbox.colors
    val sum = state.summary
    var menu by remember { mutableStateOf(false) }
    ToolboxPage(
        title = "工具箱",
        subtitle = "银耳的澎湃工具箱，给小米 15 Pro 准备的小工具。",
        actions = {
            Box {
                GlassIconButton(MoreIcon, contentDescription = "更多", onClick = { menu = true })
                DropdownMenu(
                    expanded = menu,
                    onDismissRequest = { menu = false },
                    containerColor = c.card,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    DropdownMenuItem(text = { Text("检查更新") }, onClick = { menu = false; onCheckUpdate() })
                    DropdownMenuItem(text = { Text("权限与服务") }, onClick = { menu = false; onOpen(PermissionsActivity::class.java) })
                    DropdownMenuItem(text = { Text("项目主页") }, onClick = { menu = false; onHomepage() })
                }
            }
        },
    ) {
        if (state.available != null) {
            Spacer(Modifier.height(16.dp))
            SectionCard {
                ListRow(
                    title = "有新版本 ${state.available.versionName}",
                    subtitle = "当前版本 ${BuildConfig.VERSION_NAME}",
                    icon = UpdateIcon,
                    iconColor = c.accent,
                    trailing = { GlassButton("更新", onShowUpdate, tinted = true) },
                )
            }
        }

        SectionTitle("状态栏")
        SectionCard {
            ListRow(
                title = "信号显示",
                subtitle = "系统信号、叠放双卡信号、隐藏信号三选一",
                icon = SignalIcon,
                iconColor = GroupColors.statusBar,
                value = sum.signal.text,
                valueTone = toneOf(sum.signal.ok),
                onClick = { onOpen(SignalActivity::class.java) },
            )
        }

        SectionTitle("助理与快捷")
        SectionCard {
            ListRow(
                title = "长按电源键助理",
                subtitle = if (sum.shizukuRunning) null else "Shizuku 未运行，切换不了",
                icon = PowerIcon,
                iconColor = GroupColors.assistant,
                value = sum.assistant.text,
                onClick = { onOpen(AssistantActivity::class.java) },
            )
            CardDivider(indent = true)
            ListRow(
                title = "保持常亮",
                icon = SunIcon,
                iconColor = GroupColors.assistant,
                value = if (KeepAwake.active) KeepAwake.statusText() else "已关闭",
                valueTone = if (KeepAwake.active) Tone.Accent else Tone.Normal,
                onClick = { onOpen(KeepAwakeActivity::class.java) },
            )
            CardDivider(indent = true)
            ListRow(
                title = "控制中心磁贴",
                subtitle = "「长按电源」按保存的顺序轮换助理",
                icon = TileIcon,
                iconColor = GroupColors.assistant,
                onClick = { onOpen(TileActivity::class.java) },
            )
        }

        SectionTitle("截图")
        SectionCard {
            ListRow(
                title = "截图后复制",
                subtitle = "截完直接去聊天框粘贴",
                icon = ScreenshotIcon,
                iconColor = GroupColors.screenshot,
                value = sum.screenshot.text,
                valueTone = toneOf(sum.screenshot.ok),
                onClick = { onOpen(ScreenshotActivity::class.java) },
            )
        }

        SectionTitle("权限与服务")
        SectionCard {
            ListRow(
                title = "权限与服务",
                subtitle = "Shizuku、无障碍、读取图片、后台保活",
                icon = ShieldIcon,
                iconColor = GroupColors.permissions,
                value = if (sum.pending == 0) "已就绪" else "${sum.pending} 项待处理",
                valueTone = if (sum.pending == 0) Tone.Normal else Tone.Warn,
                onClick = { onOpen(PermissionsActivity::class.java) },
            )
        }

        SectionTitle("关于与更新")
        SectionCard {
            ListRow(
                title = "版本 ${BuildConfig.VERSION_NAME}",
                subtitle = state.updateLine ?: "github.com/${BuildConfig.GITHUB_REPO}",
                icon = InfoIcon,
                iconColor = GroupColors.about,
                trailing = {
                    GlassButton(
                        if (state.checking) "检查中" else "检查更新",
                        onClick = { if (!state.checking) onCheckUpdate() },
                        tinted = true,
                    )
                },
            )
            if (state.downloading) {
                CardDivider()
                Column(Modifier.padding(16.dp)) {
                    Text("正在下载新版本…", color = c.sub, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    val p = state.progress
                    if (p == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.line)
                    } else {
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.line)
                    }
                }
            }
        }
    }

    val update = state.available
    if (state.showDialog && update != null) {
        AlertDialog(
            onDismissRequest = onDismissUpdate,
            title = { Text("新版本 ${update.versionName}") },
            text = {
                Column(horizontalAlignment = Alignment.Start) {
                    Text("当前版本 ${BuildConfig.VERSION_NAME}", color = c.sub)
                    Spacer(Modifier.height(8.dp))
                    Text(update.changelog)
                }
            },
            confirmButton = {
                GlassButton(
                    if (state.downloaded != null) "安装" else "下载并安装",
                    onClick = {
                        onDismissUpdate()
                        onInstall()
                    },
                    tinted = true,
                )
            },
            dismissButton = { GlassButton("稍后", onDismissUpdate) },
            containerColor = c.card,
            shape = RoundedCornerShape(24.dp),
        )
    }
}

private fun toneOf(ok: Boolean?): Tone = when (ok) {
    false -> Tone.Warn
    else -> Tone.Normal
}
