package com.yiner.hyperostoolbox.signal

import kotlin.math.abs

/**
 * 从状态栏右侧（Wi-Fi、电池那一段）的截图里，找出系统图标的上下边界。
 * 小米 15 Pro 上系统图标会整体在两个高度之间切换（相差约 4px），所以叠放信号要跟着实测位置走。
 */
object StatusBarIconBand {
    data class Band(val top: Int, val bottom: Int) {
        val center: Float get() = (top + bottom + 1) / 2f
    }

    /**
     * @param px 区域内的像素（按行排列），宽 w，高 h
     * @param minHeight 合理的图标最小高度（px）
     * @param maxHeight 合理的图标最大高度（px）
     */
    fun detect(px: IntArray, w: Int, h: Int, minHeight: Int, maxHeight: Int): Band? {
        if (w <= 0 || h <= 0 || px.size < w * h) return null
        // 背景亮度：区域内出现最多的亮度档
        val hist = IntArray(32)
        for (c in px) hist[(IconTint.lum(c) * 31.99f).toInt()]++
        val bgLum = (hist.indices.maxByOrNull { hist[it] } ?: 0) / 31f
        val rows = IntArray(h)
        for (y in 0 until h) {
            var n = 0
            val base = y * w
            for (x in 0 until w) {
                if (abs(IconTint.lum(px[base + x]) - bgLum) > 0.14f) n++
            }
            rows[y] = n
        }
        val max = rows.maxOrNull() ?: 0
        if (max < 3) return null
        val thr = maxOf(3, (max * 0.04f).toInt())
        // 从上往下找第一段连续的图标行
        var start = -1
        var y = 0
        while (y < h) {
            if (rows[y] >= thr) {
                start = y
                break
            }
            y++
        }
        if (start < 0) return null
        var end = start
        var gap = 0
        y = start
        while (y < h) {
            if (rows[y] >= thr) {
                end = y
                gap = 0
            } else {
                gap++
                if (gap > 2) break
            }
            y++
        }
        val height = end - start + 1
        if (height < minHeight || height > maxHeight) return null
        return Band(start, end)
    }
}
