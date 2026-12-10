package com.yiner.hyperostoolbox.permissions

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import com.yiner.hyperostoolbox.assistant.ShizukuShell
import com.yiner.hyperostoolbox.screenshot.HyperOsKeepAlive
import com.yiner.hyperostoolbox.screenshot.ScreenshotClipService
import com.yiner.hyperostoolbox.signal.SignalController
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.FootNote
import com.yiner.hyperostoolbox.ui.NoteText
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.SettingRow
import com.yiner.hyperostoolbox.ui.ToolboxPage
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

data class PermissionsUiState(
    val status: PermissionStatus = PermissionStatus(),
    val message: String? = null,
    val error: Boolean = false,
    val busy: Boolean = false,
)

/**
 * 权限与服务：Shizuku、修改安全设置、电话、无障碍、读取图片、通知、HyperOS 后台保活。
 * 以前分散在各个工具页里，现在只在这一页出现。
 */
class PermissionsActivity : ComponentActivity() {
    private val ui = mutableStateOf(PermissionsUiState())
    private val io = Executors.newSingleThreadExecutor()
    private var imagesAsked = false
    private var notificationsAsked = false
    private var afterShizuku: (() -> Unit)? = null

    private val phoneLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (!ScreenshotClipService.hasImagePermission(this) && ScreenshotClipService.hasPartialImageAccess(this)) {
                refresh("你只给了部分照片的访问权限，新截图读不到。请到权限设置里选「始终允许所有」。", error = true)
            } else {
                refresh()
            }
        }

    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        val next = afterShizuku
        afterShizuku = null
        refresh()
        if (result == PackageManager.PERMISSION_GRANTED) next?.invoke()
    }
    private val binderListener = Shizuku.OnBinderReceivedListener { runOnUiThread { refresh(ui.value.message, ui.value.error) } }
    private val binderDeadListener = Shizuku.OnBinderDeadListener { runOnUiThread { refresh(ui.value.message, ui.value.error) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        refresh()
        setContent {
            ToolboxTheme {
                PermissionsScreen(
                    state = ui.value,
                    onBack = { finish() },
                    onShizuku = { requestShizuku(null) },
                    onWriteSecure = { grantWriteSecure() },
                    onOneTap = { requestShizuku { oneTap() } },
                    onPhone = { phoneLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
                    onA11y = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    onImages = { requestImages() },
                    onNotifications = { requestNotifications() },
                    onAutoStart = { if (!HyperOsKeepAlive.openAutoStart(this)) toast("打不开自启动设置，请到「设置 → 应用设置 → 应用管理」里手动找") },
                    onBattery = { if (!HyperOsKeepAlive.openBatteryPolicy(this)) toast("打不开省电策略设置") },
                    onInstall = { openInstallSources() },
                    onOverlay = { openOverlaySettings() },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Shizuku.addRequestPermissionResultListener(shizukuListener)
        Shizuku.addBinderReceivedListener(binderListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
    }

    override fun onStop() {
        super.onStop()
        Shizuku.removeRequestPermissionResultListener(shizukuListener)
        Shizuku.removeBinderReceivedListener(binderListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
    }

    override fun onResume() {
        super.onResume()
        refresh(ui.value.message, ui.value.error)
    }

    private fun refresh(message: String? = null, error: Boolean = false, busy: Boolean = false) {
        ui.value = PermissionsUiState(PermissionStatus.read(this), message, error, busy)
    }

    /** 已授权就直接执行 [then]；没授权先弹 Shizuku 授权，允许后再执行。 */
    private fun requestShizuku(then: (() -> Unit)?) {
        if (!ShizukuShell.isRunning()) {
            refresh("请先打开 Shizuku 并启动服务", error = true)
            return
        }
        if (ShizukuShell.hasPermission()) {
            if (then != null) then() else refresh("Shizuku 已授权")
            return
        }
        afterShizuku = then
        try {
            Shizuku.requestPermission(REQ_SHIZUKU)
        } catch (e: Exception) {
            afterShizuku = null
            refresh("无法弹出 Shizuku 授权：${e.message}", error = true)
        }
    }

    private fun grantWriteSecure() {
        if (SignalController.hasWriteSecure(this)) return
        if (!ShizukuShell.isRunning()) {
            refresh("需要先打开 Shizuku 并启动服务，工具箱才能拿到「修改安全设置」权限。也可以在电脑上执行：adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS", error = true)
            return
        }
        requestShizuku {
            refresh("正在用 Shizuku 授权…", busy = true)
            io.execute {
                val msg = try {
                    SignalController.grantWriteSecureWithShizuku(this)
                    if (SignalController.hasWriteSecure(this)) null else "授权没有生效，请确认 Shizuku 正在运行后再试"
                } catch (e: Exception) {
                    "授权失败：${e.message}"
                }
                runOnUiThread {
                    if (msg != null) refresh(msg, error = true)
                    else refresh("已获得「修改安全设置」权限，以后不依赖 Shizuku 也能恢复系统信号。")
                }
            }
        }
    }

    private fun oneTap() {
        refresh("正在用 Shizuku 设置…", busy = true)
        io.execute {
            val results = HyperOsKeepAlive.grantWithShizuku(this)
            val text = results.joinToString("\n") { r ->
                if (r.ok) "✓ ${r.label}" else "✗ ${r.label}：${r.detail.ifBlank { "失败" }}"
            }
            runOnUiThread { refresh("Shizuku 设置结果：\n$text\n自启动和省电策略建议再到系统设置里看一眼。") }
        }
    }

    private fun requestImages() {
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

    private fun openInstallSources() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            HyperOsKeepAlive.openAppDetails(this)
        }
    }

    private fun openOverlaySettings() {
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            HyperOsKeepAlive.openAppDetails(this)
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private companion object {
        const val REQ_SHIZUKU = 4001
    }
}

@Composable
internal fun PermissionsScreen(
    state: PermissionsUiState,
    onBack: () -> Unit,
    onShizuku: () -> Unit,
    onWriteSecure: () -> Unit,
    onOneTap: () -> Unit,
    onPhone: () -> Unit,
    onA11y: () -> Unit,
    onImages: () -> Unit,
    onNotifications: () -> Unit,
    onAutoStart: () -> Unit,
    onBattery: () -> Unit,
    onInstall: () -> Unit,
    onOverlay: () -> Unit,
) {
    val s = state.status
    val pending = s.pending
    ToolboxPage(
        title = "权限与服务",
        onBack = onBack,
        subtitle = if (pending == 0) "所有工具用到的权限都在这里，目前都已就绪。" else "所有工具用到的权限都在这里，还有 $pending 项待处理。",
    ) {
        if (!state.message.isNullOrBlank()) NoteText(state.message, error = state.error)

        SectionTitle("Shizuku")
        SectionCard {
            SettingRow(
                title = "Shizuku",
                subtitle = when {
                    !s.shizukuRunning -> "未运行。先在 Shizuku 里启动服务，手机重启后要重新启动"
                    !s.shizukuGranted -> "正在运行，还没给工具箱授权"
                    else -> "已授权。切换助理、授予下面的权限都靠它"
                },
                ok = s.shizukuRunning && s.shizukuGranted,
                actionLabel = if (s.shizukuRunning && !s.shizukuGranted) "授权" else null,
                onAction = onShizuku,
                tinted = true,
                enabled = !state.busy,
            )
            CardDivider()
            SettingRow(
                title = "修改安全设置",
                subtitle = when {
                    s.writeSecure -> "已获得，隐藏和恢复系统信号都不再依赖 Shizuku"
                    !s.shizukuRunning -> "需要 Shizuku 授予一次。先在 Shizuku 里启动服务"
                    !s.shizukuGranted -> "需要 Shizuku 授予一次，点授权后在弹窗里允许"
                    else -> "点授权，用 Shizuku 授予一次即可"
                },
                ok = s.writeSecure,
                actionLabel = if (s.writeSecure || !s.shizukuRunning) null else "授权",
                onAction = onWriteSecure,
                tinted = true,
                enabled = !state.busy,
            )
            CardDivider()
            SettingRow(
                title = "一键放行",
                subtitle = when {
                    !s.shizukuRunning -> "Shizuku 没在运行，先在 Shizuku 里启动服务"
                    !s.shizukuGranted -> "会先请求 Shizuku 授权，再自动授予图片和通知权限、加入电池白名单、允许后台运行和自启动、允许显示在其他应用上层"
                    else -> "自动授予图片和通知权限、加入电池白名单、允许后台运行和自启动、允许显示在其他应用上层"
                },
                actionLabel = if (s.shizukuRunning) "执行" else null,
                onAction = onOneTap,
                enabled = !state.busy,
            )
        }

        SectionTitle("状态栏信号")
        SectionCard {
            SettingRow(
                title = "电话",
                subtitle = if (s.phone) "已允许，用来读取两张卡的信号强度" else "叠放双卡信号要用它读取两张卡的信号强度",
                ok = s.phone,
                actionLabel = if (s.phone) null else "去授权",
                onAction = onPhone,
            )
            CardDivider()
            SettingRow(
                title = "无障碍服务",
                subtitle = when {
                    s.a11yRunning -> "「叠放双卡信号」正在运行"
                    s.a11yOn -> "已开启，等待系统启动服务"
                    else -> "选「叠放双卡信号」时会自动开启；也可以在系统无障碍设置里手动打开"
                },
                ok = s.a11yRunning,
                actionLabel = "设置",
                onAction = onA11y,
            )
        }

        SectionTitle("截图")
        SectionCard {
            SettingRow(
                title = "读取图片",
                subtitle = when {
                    s.images -> "已允许，能看到新截图"
                    s.partialImages -> "只允许了部分照片，要改成「始终允许所有」"
                    else -> "截图复制要用它发现新截图"
                },
                ok = s.images,
                actionLabel = if (s.images) null else "去授权",
                onAction = onImages,
            )
            CardDivider()
            SettingRow(
                title = "通知",
                subtitle = if (s.notifications) "已允许，通知栏会显示服务状态" else "建议打开，方便看到服务是否在运行",
                ok = s.notifications,
                actionLabel = if (s.notifications) null else "去打开",
                onAction = onNotifications,
            )
        }

        SectionTitle("HyperOS 后台保活")
        SectionCard {
            SettingRow(
                title = "自启动",
                subtitle = "在打开的页面里把「自启动」打开（系统不告诉 App 状态，开过就行）",
                actionLabel = "去开启",
                onAction = onAutoStart,
            )
            CardDivider()
            SettingRow(
                title = "省电策略 → 无限制",
                subtitle = if (s.ignoringBattery) "已不受电池优化限制" else "在打开的页面里选「无限制」",
                ok = s.ignoringBattery,
                actionLabel = "去设置",
                onAction = onBattery,
            )
            CardDivider()
            SettingRow(
                title = "锁住后台卡片（可选）",
                subtitle = "打开最近任务，按住「银耳的澎湃工具箱」卡片，点锁形图标",
            )
        }
        FootNote("澎湃 OS 会清理后台服务。截图复制要这两项都设好，锁屏、清后台、重启后才能一直生效；叠放信号靠无障碍服务，设好后重启能更快恢复。")

        SectionTitle("保持常亮")
        SectionCard {
            SettingRow(
                title = "显示在其他应用上层",
                subtitle = if (s.overlay) "已允许，保持常亮用一个看不见的 1 像素窗口让屏幕不熄灭" else "保持常亮需要它，只放一个看不见的 1 像素窗口，不会挡住任何内容",
                ok = s.overlay,
                actionLabel = if (s.overlay) null else "去授权",
                onAction = onOverlay,
            )
        }

        SectionTitle("更新")
        SectionCard {
            SettingRow(
                title = "安装未知应用",
                subtitle = if (s.canInstall) "已允许，检查到新版本后可以直接安装" else "应用内更新时需要，第一次安装新版本前打开",
                ok = s.canInstall,
                actionLabel = if (s.canInstall) null else "去打开",
                onAction = onInstall,
            )
        }
    }
}
