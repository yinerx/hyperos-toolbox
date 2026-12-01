package com.yiner.hyperostoolbox.screenshot

import android.Manifest
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.core.content.ContextCompat
import com.yiner.hyperostoolbox.R
import com.yiner.hyperostoolbox.assistant.ShizukuShell
import com.yiner.hyperostoolbox.ui.BackIcon
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.SettingRow
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

data class ScreenshotUiState(
    val enabled: Boolean = false,
    val hasImages: Boolean = false,
    val partialImages: Boolean = false,
    val hasNotifications: Boolean = false,
    val ignoringBattery: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val snapshot: ScreenshotPrefs.Snapshot? = null,
    val message: String? = null,
    val busy: Boolean = false,
)

class ScreenshotActivity : ComponentActivity() {
    private val ui = mutableStateOf(ScreenshotUiState())
    private val io = Executors.newSingleThreadExecutor()
    private var enableAfterGrant = false
    private var imagesAsked = false
    private var notificationsAsked = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refresh()
            if (enableAfterGrant) {
                enableAfterGrant = false
                if (ScreenshotClipService.hasImagePermission(this)) {
                    enableService()
                } else {
                    val msg = if (ScreenshotClipService.hasPartialImageAccess(this)) {
                        "你只给了部分照片的访问权限，新截图读不到。请到权限设置里选「始终允许所有」。"
                    } else {
                        "没有读取图片的权限，开不了。可以点下面的「去设置」手动打开。"
                    }
                    refresh(msg)
                }
            }
        }

    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        refresh()
        if (result == PackageManager.PERMISSION_GRANTED) grantWithShizuku()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        refresh()
        setContent {
            ToolboxTheme {
                ScreenshotScreen(
                    state = ui.value,
                    onBack = { finish() },
                    onToggle = { on -> if (on) turnOn() else turnOff() },
                    onGrantImages = { requestImagePermission() },
                    onNotifications = { requestNotifications() },
                    onAutoStart = { if (!HyperOsKeepAlive.openAutoStart(this)) toast("打不开自启动设置，请到「设置 → 应用设置 → 应用管理」里手动找") },
                    onBattery = { if (!HyperOsKeepAlive.openBatteryPolicy(this)) toast("打不开省电策略设置") },
                    onShizuku = { onShizukuClick() },
                    onCopyLatest = { copyLatest() },
                    onCheckClipboard = { checkClipboard() },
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
        // 设置里改过权限后回来：开关是开的就确保服务在跑。
        if (ScreenshotPrefs.isEnabled(this) && ScreenshotClipService.hasImagePermission(this)) {
            runCatching { ScreenshotClipService.start(this) }
        }
    }

    private fun refresh(message: String? = null, busy: Boolean = false) {
        ui.value = ScreenshotUiState(
            enabled = ScreenshotPrefs.isEnabled(this),
            hasImages = ScreenshotClipService.hasImagePermission(this),
            partialImages = ScreenshotClipService.hasPartialImageAccess(this),
            hasNotifications = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            ignoringBattery = HyperOsKeepAlive.isIgnoringBatteryOptimizations(this),
            shizukuRunning = ShizukuShell.isRunning(),
            shizukuGranted = ShizukuShell.hasPermission(),
            snapshot = ScreenshotPrefs.snapshot(this),
            message = message,
            busy = busy,
        )
    }

    private fun turnOn() {
        val needed = buildList {
            if (!ScreenshotClipService.hasImagePermission(this@ScreenshotActivity)) {
                add(ScreenshotClipService.imagePermission())
                if (Build.VERSION.SDK_INT >= 34) add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this@ScreenshotActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isEmpty()) {
            enableService()
        } else {
            enableAfterGrant = true
            imagesAsked = true
            notificationsAsked = true
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun enableService() {
        // 从现在开始算「新截图」，不会把以前的截图翻出来。
        io.execute {
            val maxId = runCatching { ScreenshotRepository.maxImageId(this) }.getOrDefault(0L)
            ScreenshotPrefs.setLastSeenId(this, maxId)
            ScreenshotPrefs.setEnabled(this, true)
            ScreenshotPrefs.recordError(this, null)
            runOnUiThread {
                try {
                    ScreenshotClipService.start(this)
                    refresh("已开启。截一张图试试，然后去聊天框长按粘贴。")
                } catch (e: Exception) {
                    ScreenshotPrefs.setEnabled(this, false)
                    refresh("启动失败：${e.message}")
                }
            }
        }
    }

    private fun turnOff() {
        ScreenshotPrefs.setEnabled(this, false)
        ScreenshotClipService.stop(this)
        refresh("已关闭")
    }

    private fun requestImagePermission() {
        if (ScreenshotClipService.hasImagePermission(this)) return
        // 第一次弹系统授权框；之后（或只给了部分照片时）直接去应用设置页改。
        if (imagesAsked || ScreenshotClipService.hasPartialImageAccess(this)) {
            HyperOsKeepAlive.openAppDetails(this)
            return
        }
        imagesAsked = true
        val perms = buildList {
            add(ScreenshotClipService.imagePermission())
            if (Build.VERSION.SDK_INT >= 34) add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !notificationsAsked) {
            notificationsAsked = true
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            HyperOsKeepAlive.openNotificationSettings(this)
        }
    }

    private fun onShizukuClick() {
        if (!ShizukuShell.isRunning()) {
            toast("请先打开 Shizuku 并启动服务")
            return
        }
        if (!ShizukuShell.hasPermission()) {
            try {
                Shizuku.requestPermission(REQ_SHIZUKU)
            } catch (e: Exception) {
                toast(e.message ?: "无法弹出 Shizuku 授权")
            }
            return
        }
        grantWithShizuku()
    }

    private fun grantWithShizuku() {
        refresh("正在用 Shizuku 设置…", busy = true)
        io.execute {
            val results = HyperOsKeepAlive.grantWithShizuku(this)
            val text = results.joinToString("\n") { r ->
                if (r.ok) "✓ ${r.label}" else "✗ ${r.label}：${r.detail.ifBlank { "失败" }}"
            }
            runOnUiThread { refresh("Shizuku 设置结果：\n$text\n自启动和省电策略建议再到系统设置里看一眼。") }
        }
    }

    private fun copyLatest() {
        if (!ScreenshotClipService.hasImagePermission(this)) {
            requestImagePermission()
            return
        }
        refresh(busy = true)
        io.execute {
            val msg = try {
                val row = ScreenshotRepository.latestScreenshot(this)
                if (row == null) {
                    "相册里没找到截图"
                } else {
                    val uri = ClipPublisher.stage(this, row)
                    runOnUiThread { ClipPublisher.setClip(this, uri) }
                    ScreenshotPrefs.recordCopy(this, row.displayName, uri.toString())
                    "已复制最新截图：${row.displayName}"
                }
            } catch (e: Exception) {
                "复制失败：${e.message}"
            }
            runOnUiThread { refresh(msg) }
        }
    }

    private fun checkClipboard() {
        val cm = getSystemService(ClipboardManager::class.java)
        val clip = cm.primaryClip
        val last = ScreenshotPrefs.snapshot(this).lastUri
        val uri = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri?.toString()
        val msg = when {
            clip == null -> "剪贴板是空的（或系统不让读）。"
            uri != null && uri == last -> "剪贴板里就是最近一次复制的截图 ✓"
            uri != null -> "剪贴板里是一张图片，但不是工具箱最近复制的那张。"
            else -> "剪贴板里现在是文字，不是截图。"
        }
        refresh(msg)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REQ_SHIZUKU = 2002
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScreenshotScreen(
    state: ScreenshotUiState,
    onBack: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onGrantImages: () -> Unit,
    onNotifications: () -> Unit,
    onAutoStart: () -> Unit,
    onBattery: () -> Unit,
    onShizuku: () -> Unit,
    onCopyLatest: () -> Unit,
    onCheckClipboard: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("截图复制", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(BackIcon, contentDescription = "返回") }
                },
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
                text = if (state.enabled) "截图后自动复制 - 已开启" else "截图后自动复制 - 已关闭",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "开启后，每截一张图，截图就会放进剪贴板。到微信、QQ、浏览器的输入框里长按「粘贴」就能直接发出去。",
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
                        Text("截图后复制到剪贴板", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        val snap = state.snapshot
                        val last = if (snap?.lastName != null && snap.lastAt > 0) {
                            val t = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(snap.lastAt))
                            "上次：$t · 共复制 ${snap.count} 张"
                        } else {
                            "还没有复制过截图"
                        }
                        Text(
                            last,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Switch(checked = state.enabled, onCheckedChange = onToggle, enabled = !state.busy)
                }
            }

            val error = state.snapshot?.lastError
            if (!state.message.isNullOrBlank() || !error.isNullOrBlank()) {
                Text(
                    text = state.message ?: error.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.message == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            SectionTitle("权限")
            SectionCard {
                SettingRow(
                    title = "读取图片",
                    subtitle = when {
                        state.hasImages -> "已允许，能看到新截图"
                        state.partialImages -> "只允许了部分照片，要改成「始终允许所有」"
                        else -> "用来发现新截图，必须打开"
                    },
                    ok = state.hasImages,
                    actionLabel = if (state.hasImages) null else "去授权",
                    onAction = onGrantImages,
                )
                CardDivider()
                SettingRow(
                    title = "通知",
                    subtitle = if (state.hasNotifications) "已允许，通知栏会显示服务状态" else "建议打开，方便看到服务是否在运行",
                    ok = state.hasNotifications,
                    actionLabel = if (state.hasNotifications) null else "去打开",
                    onAction = onNotifications,
                )
            }

            SectionTitle("HyperOS 后台保活")
            Text(
                text = "澎湃 OS 会清理后台服务。下面两项都设好，锁屏、清后台、重启后才能一直生效。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            SectionCard {
                SettingRow(
                    title = "1. 自启动",
                    subtitle = "在打开的页面里把「自启动」打开（系统不告诉 App 状态，开过就行）",
                    actionLabel = "去开启",
                    onAction = onAutoStart,
                )
                CardDivider()
                SettingRow(
                    title = "2. 省电策略 → 无限制",
                    subtitle = if (state.ignoringBattery) "已不受电池优化限制" else "在打开的页面里选「无限制」",
                    ok = state.ignoringBattery,
                    actionLabel = "去设置",
                    onAction = onBattery,
                )
                CardDivider()
                SettingRow(
                    title = "3. 锁住后台卡片（可选）",
                    subtitle = "打开最近任务，按住「银耳的澎湃工具箱」卡片，点锁形图标",
                )
            }

            SectionTitle("用 Shizuku 一键放行")
            SectionCard {
                SettingRow(
                    title = "一键授权和加白名单",
                    subtitle = when {
                        !state.shizukuRunning -> "Shizuku 没在运行，先在 Shizuku 里启动服务"
                        !state.shizukuGranted -> "会先请求 Shizuku 授权，再自动授予图片和通知权限、加入电池白名单、允许后台运行和自启动"
                        else -> "自动授予图片和通知权限、加入电池白名单、允许后台运行和自启动"
                    },
                    ok = if (state.shizukuRunning) state.shizukuGranted else false,
                    actionLabel = if (state.shizukuRunning) "执行" else null,
                    onAction = onShizuku,
                )
            }

            SectionTitle("手动操作")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = onCopyLatest,
                    enabled = !state.busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) { Text("复制最新截图") }
                OutlinedButton(
                    onClick = onCheckClipboard,
                    enabled = !state.busy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) { Text("检查剪贴板") }
            }
            Spacer(Modifier.width(0.dp))
        }
    }
}
