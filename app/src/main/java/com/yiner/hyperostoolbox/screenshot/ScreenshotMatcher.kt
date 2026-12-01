package com.yiner.hyperostoolbox.screenshot

/** 判断一条图片记录是不是系统截图。纯函数，便于单元测试。 */
object ScreenshotMatcher {
    private val folderNames = listOf("screenshots", "screenshot", "截屏", "截图")

    fun isScreenshot(relativePath: String?, displayName: String?, dataPath: String?): Boolean {
        val path = (relativePath ?: dataPath?.substringBeforeLast('/', "")).orEmpty().lowercase()
        if (path.split('/').any { segment -> segment in folderNames }) return true
        val name = displayName.orEmpty().lowercase()
        return name.startsWith("screenshot") && (path.startsWith("dcim") || path.startsWith("pictures") ||
            path.contains("/dcim") || path.contains("/pictures"))
    }

    /** HyperOS 长截图、编辑后保存都会生成新文件，各自当一张新截图。旧记录（ID 不大于游标）忽略。 */
    fun isNew(id: Long, lastSeenId: Long): Boolean = id > lastSeenId
}
