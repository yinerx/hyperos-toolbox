package com.yiner.hyperostoolbox.update

import org.json.JSONException
import org.json.JSONObject

data class RemoteUpdate(
    val versionCode: Int,
    val versionName: String,
    val changelog: String,
    val downloadUrl: String,
)

class UpdateException(message: String) : Exception(message)

object UpdateSources {
    fun asset(repo: String) = "https://github.com/$repo/releases/latest/download/latest.json"
    fun api(repo: String) = "https://api.github.com/repos/$repo/releases/latest"

    const val RATE_LIMIT = "GitHub 限制了当前网络的访问次数，换个网络或稍后再试。"
    const val NOT_PUBLISHED = "还没有发布过新版本。"
    const val NO_NETWORK = "连不上 GitHub，检查网络或代理后再试。"

    fun limitMessage(status: Int): String? = if (status == 403 || status == 429) RATE_LIMIT else null
}

/**
 * 读两种格式：
 * - Release 附件 latest.json：versionCode、versionName、changelog、downloadUrl
 * - 备用的 GitHub API（/releases/latest）：正文里写 `versionCode: 数字`，附件里有 APK
 */
object UpdateManifests {
    private val versionCodeLine = Regex("""versionCode:\s*(\d+)""")

    fun parse(body: String): RemoteUpdate {
        val root = try {
            JSONObject(body)
        } catch (_: JSONException) {
            throw UpdateException("更新信息格式不对。")
        }
        val remote = if (root.has("tag_name") || root.has("assets")) fromGitHub(root) else fromPlain(root)
        if (!remote.downloadUrl.startsWith("https://")) {
            throw UpdateException("更新包地址不是 https 链接。")
        }
        return remote
    }

    /** 只比 versionCode。 */
    fun isNewer(remote: RemoteUpdate, currentVersionCode: Int): Boolean =
        remote.versionCode > currentVersionCode

    private fun fromPlain(root: JSONObject): RemoteUpdate {
        val code = root.optInt("versionCode", -1).takeIf { it >= 0 }
            ?: throw UpdateException("更新信息缺少 versionCode。")
        val name = root.optString("versionName").ifBlank { throw UpdateException("更新信息缺少 versionName。") }
        val url = root.optString("downloadUrl").ifBlank { throw UpdateException("更新信息缺少 downloadUrl。") }
        return RemoteUpdate(
            versionCode = code,
            versionName = name.removePrefix("v"),
            changelog = root.optString("changelog").ifBlank { name },
            downloadUrl = url,
        )
    }

    private fun fromGitHub(root: JSONObject): RemoteUpdate {
        val tag = root.optString("tag_name").ifBlank { throw UpdateException("发布里没有版本号。") }
        val notes = root.optString("body")
        val code = versionCodeLine.find(notes)?.groupValues?.get(1)?.toIntOrNull()
            ?: throw UpdateException("发布说明里没有 versionCode。")
        val assets = root.optJSONArray("assets")
        var apk: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val item = assets.optJSONObject(i) ?: continue
                if (item.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apk = item.optString("browser_download_url")
                    break
                }
            }
        }
        val changelog = notes.lineSequence()
            .filterNot { versionCodeLine.containsMatchIn(it) }
            .joinToString("\n")
            .trim()
        return RemoteUpdate(
            versionCode = code,
            versionName = tag.removePrefix("v"),
            changelog = changelog.ifBlank { tag },
            downloadUrl = apk ?: throw UpdateException("发布里没有 APK 附件。"),
        )
    }
}
