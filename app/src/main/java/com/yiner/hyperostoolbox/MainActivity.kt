package com.yiner.hyperostoolbox

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.SettingRow
import com.yiner.hyperostoolbox.ui.ToolCard
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import com.yiner.hyperostoolbox.update.RemoteUpdate
import com.yiner.hyperostoolbox.update.UpdateChecker
import com.yiner.hyperostoolbox.update.UpdateException
import com.yiner.hyperostoolbox.update.UpdateResult
import java.io.File
import java.util.concurrent.Executors

data class HomeState(
    val statuses: Map<String, ToolStatus?> = emptyMap(),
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
                    onOpen = { tool -> startActivity(Intent(this, tool.activity)) },
                    onCheckUpdate = { checkUpdate(manual = true) },
                    onShowUpdate = { ui.value = ui.value.copy(showDialog = true) },
                    onDismissUpdate = { ui.value = ui.value.copy(showDialog = false) },
                    onInstall = { downloadAndInstall() },
                )
            }
        }
        if (savedInstanceState == null && shouldAutoCheck()) checkUpdate(manual = false)
    }

    override fun onResume() {
        super.onResume()
        ui.value = ui.value.copy(statuses = Tools.all.associate { it.id to runCatching { it.status(this) }.getOrNull() })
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

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    state: HomeState,
    onOpen: (Tool) -> Unit,
    onCheckUpdate: () -> Unit,
    onShowUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onInstall: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("银耳的澎湃工具箱", fontWeight = FontWeight.SemiBold) },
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
                text = "工具",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "给小米 15 Pro 准备的小工具，点进去设置。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )

            if (state.available != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                ) {
                    Button(
                        onClick = onShowUpdate,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text("有新版本 ${state.available.versionName}，点击更新")
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Tools.all.forEach { tool ->
                    val status = state.statuses[tool.id]
                    ToolCard(
                        icon = tool.icon,
                        iconTint = tool.tint,
                        iconBackground = tool.background,
                        title = tool.title,
                        description = tool.description,
                        status = status?.text,
                        statusOk = status?.ok,
                        onClick = { onOpen(tool) },
                    )
                }
            }

            SectionTitle("关于")
            SectionCard {
                SettingRow(
                    title = "版本 ${BuildConfig.VERSION_NAME}",
                    subtitle = state.updateLine ?: "github.com/${BuildConfig.GITHUB_REPO}",
                    actionLabel = if (state.checking) "检查中" else "检查更新",
                    onAction = if (state.checking) ({}) else onCheckUpdate,
                )
                if (state.downloading) {
                    CardDivider()
                    Column(Modifier.padding(16.dp)) {
                        Text("正在下载新版本…", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        val p = state.progress
                        if (p == null) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        }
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
                    Text("当前版本 ${BuildConfig.VERSION_NAME}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(update.changelog)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDismissUpdate()
                    onInstall()
                }) { Text(if (state.downloaded != null) "安装" else "下载并安装") }
            },
            dismissButton = { TextButton(onClick = onDismissUpdate) { Text("稍后") } },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}
