package com.yiner.hyperostoolbox.screenshot

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class ShotRow(
    val id: Long,
    val displayName: String,
    val mimeType: String,
    val size: Long,
    val uri: Uri,
)

object ScreenshotRepository {
    val collection: Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    fun maxImageId(context: Context): Long {
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.Images.Media._ID),
            null,
            null,
            "${MediaStore.Images.Media._ID} DESC",
        )?.use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return 0L
    }

    /** ID 大于 afterId 的已完成截图，按 ID 升序。IS_PENDING 的文件默认不会被查出来。 */
    fun newScreenshots(context: Context, afterId: Long, limit: Int = 20): List<ShotRow> =
        query(context, "${MediaStore.Images.Media._ID} > ?", arrayOf(afterId.toString()), "ASC", limit)

    /** 最新的一张截图（用于「复制最新截图」按钮）。 */
    fun latestScreenshot(context: Context): ShotRow? =
        query(context, null, null, "DESC", 50).firstOrNull()

    private fun query(
        context: Context,
        selection: String?,
        args: Array<String>?,
        order: String,
        limit: Int,
    ): List<ShotRow> {
        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.MIME_TYPE)
            add(MediaStore.Images.Media.SIZE)
            if (Build.VERSION.SDK_INT >= 29) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
                add(MediaStore.Images.Media.IS_PENDING)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Images.Media.DATA)
            }
        }.toTypedArray()
        val out = mutableListOf<ShotRow>()
        context.contentResolver.query(
            collection,
            projection,
            selection,
            args,
            "${MediaStore.Images.Media._ID} $order",
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val relCol = if (Build.VERSION.SDK_INT >= 29) c.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH) else -1
            val pendingCol = if (Build.VERSION.SDK_INT >= 29) c.getColumnIndex(MediaStore.Images.Media.IS_PENDING) else -1
            @Suppress("DEPRECATION")
            val dataCol = if (Build.VERSION.SDK_INT < 29) c.getColumnIndex(MediaStore.Images.Media.DATA) else -1
            var scanned = 0
            while (c.moveToNext() && out.size < limit && scanned < 500) {
                scanned++
                if (pendingCol >= 0 && c.getInt(pendingCol) != 0) continue
                val name = c.getString(nameCol).orEmpty()
                val rel = if (relCol >= 0) c.getString(relCol) else null
                val data = if (dataCol >= 0) c.getString(dataCol) else null
                if (!ScreenshotMatcher.isScreenshot(rel, name, data)) continue
                val id = c.getLong(idCol)
                out += ShotRow(
                    id = id,
                    displayName = name,
                    mimeType = c.getString(mimeCol) ?: "image/png",
                    size = c.getLong(sizeCol),
                    uri = ContentUris.withAppendedId(collection, id),
                )
            }
        }
        return out
    }
}
