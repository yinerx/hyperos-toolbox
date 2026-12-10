package com.yiner.hyperostoolbox.screenshot

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
import androidx.core.content.ContextCompat
import com.yiner.hyperostoolbox.permissions.PermissionsActivity
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.GlassButton
import com.yiner.hyperostoolbox.ui.ListRow
import com.yiner.hyperostoolbox.ui.NoteText
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.SwitchRow
import com.yiner.hyperostoolbox.ui.Tone
import com.yiner.hyperostoolbox.ui.ToolboxPage
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

data class ScreenshotUiState(
    val enabled: Boolean = false,
    val hasImages: Boolean = false,
    val partialImages: Boolean = false,
    val hasNotifications: Boolean = false,
    val snapshot: ScreenshotPrefs.Snapshot? = null,
    val message: String? = null,
    val busy: Boolean = false,
)

class ScreenshotActivity : ComponentActivity() {
    private val ui = mutableStateOf(ScreenshotUiState())
    private val io = Executors.newSingleThreadExecutor()
    private var enableAfterGrant = false
    private var imagesAsked = false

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
                        "没有读取图片的权限，开不了。可以到「权限与服务」里手动打开。"
                    }
                    refresh(msg)
                }
            }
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
                    onPermissions = { startActivity(Intent(this, PermissionsActivity::class.java)) },
                    onCopyLatest = { copyLatest() },
                    onCheckClipboard = { checkClipboard() },
                )
            }
        }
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

}

@Composable
internal fun ScreenshotScreen(
    state: ScreenshotUiState,
    onBack: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onPermissions: () -> Unit,
    onCopyLatest: () -> Unit,
    onCheckClipboard: () -> Unit,
) {
    ToolboxPage(
        title = "截图",
        onBack = onBack,
        subtitle = "开启后，每截一张图，截图就会放进剪贴板。到微信、QQ、浏览器的输入框里长按「粘贴」就能直接发出去。",
    ) {
        SectionTitle("截图复制")
        SectionCard {
            val snap = state.snapshot
            val last = if (snap?.lastName != null && snap.lastAt > 0) {
                val t = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(snap.lastAt))
                "上次：$t · 共复制 ${snap.count} 张"
            } else {
                "还没有复制过截图"
            }
            SwitchRow(
                title = "截图后复制到剪贴板",
                subtitle = last,
                checked = state.enabled,
                onCheckedChange = onToggle,
                enabled = !state.busy,
            )
            CardDivider()
            val ready = state.hasImages && state.hasNotifications
            ListRow(
                title = "所需权限",
                subtitle = "读取图片、通知、后台保活",
                ok = ready,
                value = when {
                    !state.hasImages && state.partialImages -> "只允许了部分照片"
                    !state.hasImages -> "缺读取图片"
                    !state.hasNotifications -> "缺通知"
                    else -> "已就绪"
                },
                valueTone = if (ready) Tone.Normal else Tone.Warn,
                onClick = onPermissions,
            )
        }

        val error = state.snapshot?.lastError
        if (!state.message.isNullOrBlank() || !error.isNullOrBlank()) {
            NoteText(state.message ?: error.orEmpty(), error = state.message == null)
        }

        SectionTitle("手动操作")
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
        ) {
            GlassButton("复制最新截图", onCopyLatest, Modifier.weight(1f), tinted = true, enabled = !state.busy, height = 46.dp)
            GlassButton("检查剪贴板", onCheckClipboard, Modifier.weight(1f), enabled = !state.busy, height = 46.dp)
        }
    }
}
