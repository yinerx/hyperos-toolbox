package com.yiner.hyperostoolbox.screenshot

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * 把截图复制一份到本应用的私有目录，再通过 FileProvider 的 content:// 地址放进剪贴板。
 * 用自己的 Provider 而不是 MediaStore 地址，是因为剪贴板要以「数据所有者」身份给粘贴方授权读取，
 * 只有本应用拥有的 Provider 能稳定授权；粘贴方读取时系统会自动授予临时读权限。
 */
object ClipPublisher {
    private const val KEEP_FILES = 20

    fun authority(context: Context) = "${context.packageName}.files"

    /** 复制到 files/clips/，返回 FileProvider 地址。在后台线程调用。 */
    fun stage(context: Context, row: ShotRow): Uri {
        val dir = File(context.filesDir, "clips").apply { mkdirs() }
        val ext = when {
            row.displayName.contains('.') -> row.displayName.substringAfterLast('.').lowercase()
            row.mimeType == "image/jpeg" -> "jpg"
            row.mimeType == "image/webp" -> "webp"
            else -> "png"
        }
        val target = File(dir, "screenshot_${row.id}.$ext")
        if (!target.exists() || target.length() == 0L) {
            val tmp = File(dir, "${target.name}.part")
            context.contentResolver.openInputStream(row.uri).use { input ->
                requireNotNull(input) { "打不开截图文件" }
                tmp.outputStream().use { input.copyTo(it) }
            }
            if (tmp.length() == 0L) {
                tmp.delete()
                throw IllegalStateException("截图文件还是空的")
            }
            tmp.renameTo(target)
        }
        prune(dir)
        return FileProvider.getUriForFile(context, authority(context), target)
    }

    /** 写剪贴板。后台写剪贴板在 Android 10+ 是允许的（受限的是后台读取）。 */
    fun setClip(context: Context, uri: Uri) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newUri(context.contentResolver, "截图", uri)
        cm.setPrimaryClip(clip)
    }

    private fun prune(dir: File) {
        val files = dir.listFiles { f -> !f.name.endsWith(".part") }?.sortedByDescending { it.lastModified() } ?: return
        files.drop(KEEP_FILES).forEach { it.delete() }
    }
}
