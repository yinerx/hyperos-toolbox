package com.yiner.hyperostoolbox.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.yiner.hyperostoolbox.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateResult {
    data class Available(val update: RemoteUpdate) : UpdateResult()
    data object UpToDate : UpdateResult()
    data class Failed(val message: String) : UpdateResult()
}

object UpdateChecker {
    private const val USER_AGENT = "HyperOSToolbox/${BuildConfig.VERSION_NAME} (Android)"

    /** 先读 Release 附件 latest.json，失败再用 GitHub API 兜底。必须在后台线程调用。 */
    fun check(repo: String = BuildConfig.GITHUB_REPO): UpdateResult {
        val primary = read(UpdateSources.asset(repo))
        if (primary !is UpdateResult.Failed) return primary
        val fallback = read(UpdateSources.api(repo))
        return if (fallback is UpdateResult.Failed) primary else fallback
    }

    private fun read(url: String): UpdateResult {
        val conn = try {
            open(url, "application/json, application/octet-stream;q=0.9, */*;q=0.8")
        } catch (_: IOException) {
            return UpdateResult.Failed(UpdateSources.NO_NETWORK)
        }
        try {
            val code = conn.responseCode
            if (code == 404) return UpdateResult.Failed(UpdateSources.NOT_PUBLISHED)
            UpdateSources.limitMessage(code)?.let { return UpdateResult.Failed(it) }
            if (code !in 200..299) return UpdateResult.Failed("检查更新失败（HTTP $code），稍后再试。")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val remote = UpdateManifests.parse(body)
            return if (UpdateManifests.isNewer(remote, BuildConfig.VERSION_CODE)) {
                UpdateResult.Available(remote)
            } else {
                UpdateResult.UpToDate
            }
        } catch (e: UpdateException) {
            return UpdateResult.Failed(e.message ?: "更新信息格式不对。")
        } catch (_: IOException) {
            return UpdateResult.Failed(UpdateSources.NO_NETWORK)
        } finally {
            conn.disconnect()
        }
    }

    /** 下载安装包到缓存目录。必须在后台线程调用。 */
    fun download(context: Context, url: String, onProgress: (Float?) -> Unit): File {
        val conn = try {
            open(url, "application/vnd.android.package-archive, application/octet-stream, */*")
        } catch (_: IOException) {
            throw UpdateException(UpdateSources.NO_NETWORK)
        }
        try {
            val code = conn.responseCode
            UpdateSources.limitMessage(code)?.let { throw UpdateException(it) }
            if (code !in 200..299) throw UpdateException("下载更新包失败（HTTP $code）。")
            if (conn.contentType.orEmpty().contains("text/html")) {
                throw UpdateException("下载到的不是安装包，稍后再试。")
            }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "hyperos-toolbox-update.apk")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        onProgress(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null)
                    }
                }
            }
            val head = file.inputStream().use { ByteArray(2).also { b -> it.read(b) } }
            if (file.length() < 16 * 1024 || head[0] != 'P'.code.toByte() || head[1] != 'K'.code.toByte()) {
                file.delete()
                throw UpdateException("下载的安装包不完整，再试一次。")
            }
            return file
        } catch (e: IOException) {
            throw UpdateException("下载中断了：${e.message ?: "网络错误"}")
        } finally {
            conn.disconnect()
        }
    }

    /** 没有「安装未知应用」权限时返回 false，并打开对应设置页。 */
    fun install(context: Context, apk: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }

    private fun open(url: String, accept: String): HttpURLConnection {
        var current = URL(url)
        repeat(6) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", accept)
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location") ?: return conn
                conn.disconnect()
                current = URL(current, location)
            } else {
                return conn
            }
        }
        throw IOException("跳转次数太多")
    }
}
