package com.yiner.hyperostoolbox.screenshot

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import com.yiner.hyperostoolbox.assistant.ShizukuShell

/** HyperOS 保活相关的设置页跳转，以及用 Shizuku 一键放行。 */
object HyperOsKeepAlive {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** 自启动：优先打开本应用的「应用详情」（HyperOS 上有自启动开关），再退到自启动管理列表。 */
    fun openAutoStart(context: Context): Boolean {
        val pkg = context.packageName
        val label = context.applicationInfo.loadLabel(context.packageManager).toString()
        return tryStart(
            context,
            Intent().setClassName("com.miui.securitycenter", "com.miui.appmanager.ApplicationsDetailsActivity")
                .putExtra("package_name", pkg)
                .putExtra("package_label", label),
            Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
            appDetails(pkg),
        )
    }

    /** 省电策略：小米「省电策略」页选「无限制」；不是小米系统时退到标准的电池优化白名单。 */
    @SuppressLint("BatteryLife")
    fun openBatteryPolicy(context: Context): Boolean {
        val pkg = context.packageName
        val label = context.applicationInfo.loadLabel(context.packageManager).toString()
        return tryStart(
            context,
            Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
                .setClassName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                .putExtra("package_name", pkg)
                .putExtra("package_label", label),
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")),
            appDetails(pkg),
        )
    }

    fun openAppDetails(context: Context): Boolean = tryStart(context, appDetails(context.packageName))

    fun openNotificationSettings(context: Context): Boolean = tryStart(
        context,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        appDetails(context.packageName),
    )

    private fun appDetails(pkg: String) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))

    private fun tryStart(context: Context, vararg intents: Intent): Boolean {
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }

    data class StepResult(val label: String, val ok: Boolean, val detail: String)

    /**
     * 用 Shizuku 的 shell 身份放行：相册和通知权限、电池优化白名单、后台运行、写剪贴板，
     * 以及小米私有的自启动权限（appops 10008）。每条单独执行，失败不影响其他条。
     * 必须在后台线程调用。
     */
    fun grantWithShizuku(context: Context): List<StepResult> {
        val pkg = context.packageName
        val steps = buildList {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                add("读取图片权限" to "pm grant $pkg android.permission.READ_MEDIA_IMAGES")
                add("通知权限" to "pm grant $pkg android.permission.POST_NOTIFICATIONS")
            } else {
                add("读取图片权限" to "pm grant $pkg android.permission.READ_EXTERNAL_STORAGE")
            }
            add("电池优化白名单" to "cmd deviceidle whitelist +$pkg")
            add("允许后台运行" to "appops set $pkg RUN_ANY_IN_BACKGROUND allow")
            add("允许写剪贴板" to "appops set $pkg WRITE_CLIPBOARD allow")
            add("小米自启动" to "appops set $pkg 10008 allow")
            add("显示在其他应用上层" to "appops set $pkg SYSTEM_ALERT_WINDOW allow")
        }
        return steps.map { (label, cmd) ->
            try {
                ShizukuShell.exec(cmd)
                StepResult(label, true, "")
            } catch (e: Exception) {
                StepResult(label, false, e.message.orEmpty().take(120))
            }
        }
    }
}
