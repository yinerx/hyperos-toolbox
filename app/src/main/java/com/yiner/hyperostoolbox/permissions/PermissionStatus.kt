package com.yiner.hyperostoolbox.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.yiner.hyperostoolbox.assistant.ShizukuShell
import com.yiner.hyperostoolbox.screenshot.HyperOsKeepAlive
import com.yiner.hyperostoolbox.screenshot.ScreenshotClipService
import com.yiner.hyperostoolbox.screenshot.ScreenshotPrefs
import com.yiner.hyperostoolbox.signal.SignalController
import com.yiner.hyperostoolbox.signal.SignalPrefs
import com.yiner.hyperostoolbox.signal.StackedSignalService

/** 所有工具用到的权限和服务状态，只读，集中在「权限与服务」页展示。 */
data class PermissionStatus(
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val writeSecure: Boolean = false,
    val phone: Boolean = false,
    val a11yOn: Boolean = false,
    val a11yRunning: Boolean = false,
    val images: Boolean = false,
    val partialImages: Boolean = false,
    val notifications: Boolean = false,
    val ignoringBattery: Boolean = false,
    val canInstall: Boolean = false,
    val overlay: Boolean = false,
    val stackedOn: Boolean = false,
    val screenshotOn: Boolean = false,
) {
    /** 正在使用的功能缺的权限数，首页「权限与服务」右侧显示。 */
    val pending: Int
        get() = listOf(
            !writeSecure,
            stackedOn && !phone,
            stackedOn && !a11yRunning,
            screenshotOn && !images,
            screenshotOn && !notifications,
            (stackedOn || screenshotOn) && !ignoringBattery,
        ).count { it }

    companion object {
        fun read(c: Context): PermissionStatus = PermissionStatus(
            shizukuRunning = ShizukuShell.isRunning(),
            shizukuGranted = ShizukuShell.hasPermission(),
            writeSecure = SignalController.hasWriteSecure(c),
            phone = SignalController.hasPhonePermission(c),
            a11yOn = SignalController.isServiceEnabled(c),
            a11yRunning = StackedSignalService.instance != null,
            images = ScreenshotClipService.hasImagePermission(c),
            partialImages = ScreenshotClipService.hasPartialImageAccess(c),
            notifications = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            ignoringBattery = HyperOsKeepAlive.isIgnoringBatteryOptimizations(c),
            canInstall = c.packageManager.canRequestPackageInstalls(),
            overlay = android.provider.Settings.canDrawOverlays(c),
            stackedOn = SignalPrefs.isEnabled(c),
            screenshotOn = ScreenshotPrefs.isEnabled(c),
        )
    }
}
