package com.yiner.hyperostoolbox

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.yiner.hyperostoolbox.assistant.AppScreen
import com.yiner.hyperostoolbox.assistant.AssistantUiState
import com.yiner.hyperostoolbox.permissions.PermissionStatus
import com.yiner.hyperostoolbox.permissions.PermissionsScreen
import com.yiner.hyperostoolbox.permissions.PermissionsUiState
import com.yiner.hyperostoolbox.screenshot.ScreenshotScreen
import com.yiner.hyperostoolbox.screenshot.ScreenshotUiState
import com.yiner.hyperostoolbox.signal.SignalMode
import com.yiner.hyperostoolbox.signal.SignalScreen
import com.yiner.hyperostoolbox.signal.SignalUiState
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 只在传了 -Pscreenshots=<目录> 时出图，平时跑单元测试会跳过。
 * 用假数据渲染页面，不碰任何系统设置。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class UiScreenshotsTest {
    @get:Rule
    val rule = createComposeRule()

    private val dir = System.getProperty("screenshots.dir").orEmpty()

    @Before
    fun needDir() = assumeTrue(dir.isNotBlank())

    private fun shot(name: String, heightDp: Int, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("+w393dp-h${heightDp}dp")
        rule.setContent { ToolboxTheme(dark = false) { content() } }
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val out = File(dir, "$name.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun home() = shot("home", 1060) {
        HomeScreen(
            state = HomeState(
                summary = HomeSummary(
                    signal = ToolStatus("叠放双卡信号", true),
                    assistant = ToolStatus("Grok", null),
                    shizukuRunning = true,
                    screenshot = ToolStatus("已开启 · 128 张", true),
                    pending = 1,
                ),
            ),
            onOpen = {}, onCheckUpdate = {}, onShowUpdate = {}, onDismissUpdate = {}, onInstall = {}, onHomepage = {},
        )
    }

    @Test
    fun signalStacked() = shot("statusbar-stacked", 1380) {
        SignalScreen(
            state = SignalUiState(
                mode = SignalMode.Stacked,
                hiddenByUs = true,
                phone = true,
                writeSecure = true,
                serviceOn = true,
                serviceRunning = true,
                showLabel = true,
                dx = 0.5f,
                dy = -1f,
            ),
            onBack = {}, onMode = {}, onRestore = {}, onNudge = { _, _ -> }, onResetOffset = {},
            onShowLabel = {}, onWifi = {}, onPermissions = {},
        )
    }

    @Test
    fun signalHidden() = shot("statusbar-hidden", 1060) {
        SignalScreen(
            state = SignalUiState(mode = SignalMode.Hidden, hiddenByUs = true, writeSecure = true, hideWifi = true, message = "已隐藏信号"),
            onBack = {}, onMode = {}, onRestore = {}, onNudge = { _, _ -> }, onResetOffset = {},
            onShowLabel = {}, onWifi = {}, onPermissions = {},
        )
    }

    @Test
    fun permissions() = shot("permissions", 1330) {
        PermissionsScreen(
            state = PermissionsUiState(
                PermissionStatus(
                    shizukuRunning = true,
                    shizukuGranted = true,
                    writeSecure = true,
                    phone = true,
                    a11yOn = true,
                    a11yRunning = true,
                    images = true,
                    notifications = true,
                    ignoringBattery = false,
                    canInstall = true,
                    stackedOn = true,
                    screenshotOn = true,
                ),
            ),
            onBack = {}, onShizuku = {}, onWriteSecure = {}, onOneTap = {}, onPhone = {}, onA11y = {},
            onImages = {}, onNotifications = {}, onAutoStart = {}, onBattery = {}, onInstall = {}, onOverlay = {},
        )
    }

    @Test
    fun assistant() = shot("assistant", 1500) {
        AppScreen(
            state = AssistantUiState(shizukuRunning = true, shizukuGranted = true),
            onMove = { _, _ -> }, onSave = {}, onRestore = {}, onPermissions = {}, onBack = {},
        )
    }

    @Test
    fun keepAwake() = shot("keep-awake", 1250) {
        com.yiner.hyperostoolbox.keepawake.KeepAwakeScreen(overlayOk = true, onBack = {}, onPermissions = {})
    }

    @Test
    fun keepAwakeActive() {
        com.yiner.hyperostoolbox.keepawake.KeepAwake.set(true, System.currentTimeMillis() + 30 * 60_000L - 1_000L, 30)
        try {
            shot("keep-awake-active", 1250) {
                com.yiner.hyperostoolbox.keepawake.KeepAwakeScreen(overlayOk = true, onBack = {}, onPermissions = {})
            }
        } finally {
            com.yiner.hyperostoolbox.keepawake.KeepAwake.set(false, 0L)
        }
    }

    @Test
    fun tile() = shot("tile", 760) {
        com.yiner.hyperostoolbox.assistant.TileScreen(order = listOf("Gemini", "Grok Bot", "ChatGPT", "小爱同学"), onBack = {}, onOpenOrder = {})
    }

    @Test
    fun screenshot() = shot("screenshot", 852) {
        ScreenshotScreen(
            state = ScreenshotUiState(enabled = true, hasImages = true, hasNotifications = true),
            onBack = {}, onToggle = {}, onPermissions = {}, onCopyLatest = {}, onCheckClipboard = {},
        )
    }
}
