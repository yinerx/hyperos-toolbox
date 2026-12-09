package com.yiner.hyperostoolbox.signal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/**
 * 画 iOS 风格的叠放双卡信号：上排 4 根竖条是卡 1，下排 4 个圆点是卡 2。可选在左边显示数据卡的网络类型。
 * 尺寸按小米 15 Pro 状态栏实测换算成 dp（系统信号图标高 48px、密度 600dpi）。
 */
@SuppressLint("ViewConstructor")
class StackedSignalView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density

    var state: SignalState = SignalState()
        set(value) { field = value; invalidate() }
    var tint: Int = Color.WHITE
        set(value) { field = value; invalidate() }
    var showLabel: Boolean = false
        set(value) { field = value; invalidate() }
    /** 内容垂直中心，距窗口顶部的 px。 */
    var centerY: Float = 0f
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.RIGHT
    }
    private val rect = RectF()

    // 比例：柱宽 w；柱高 1、1.5、2、2.6 倍 w，底部对齐；下排圆点直径等于 w，每根柱子下面一个。
    private val w get() = 2.7f * d
    private val colGap get() = 0.65f * w
    private val rowGap get() = 0.35f * w
    private val heights = floatArrayOf(1f, 1.5f, 2f, 2.6f)
    private val barsH get() = 2.6f * w
    private val totalW get() = 4 * w + 3 * colGap

    override fun onDraw(canvas: Canvas) {
        val right = width.toFloat() - 0.5f * d
        val cy = centerY
        val dim = Color.argb((Color.alpha(tint) * 0.3f).toInt(), Color.red(tint), Color.green(tint), Color.blue(tint))
        val sims = state.sims
        if (state.permissionMissing || sims.isEmpty()) {
            textPaint.color = tint
            textPaint.textSize = 7.2f * d
            val label = if (state.permissionMissing) "无权限" else "无 SIM"
            canvas.drawText(label, right, cy + textPaint.textSize * 0.36f, textPaint)
            return
        }
        val left = right - totalW
        val sim1 = sims.firstOrNull { it.slot == 0 } ?: sims[0]
        val sim2 = sims.firstOrNull { it !== sim1 }
        if (sim2 == null) {
            // 只有一张卡：只画一排柱子，垂直居中。
            drawBars(canvas, left, cy + barsH / 2, sim1, tint, dim)
        } else {
            val total = barsH + rowGap + w
            val barsBottom = cy - total / 2 + barsH
            drawBars(canvas, left, barsBottom, sim1, tint, dim)
            drawDots(canvas, left, barsBottom + rowGap + w / 2, sim2, tint, dim)
        }
        val label = state.dataLabel
        if (showLabel && label != null) {
            textPaint.color = tint
            textPaint.textSize = 7.4f * d
            canvas.drawText(label, left - 1.4f * d, cy + textPaint.textSize * 0.36f, textPaint)
        }
    }

    private fun levelOf(sim: SimSignal) = if (sim.inService) sim.level else 0

    /** 上排：4 根两端全圆的竖条，底部对齐。 */
    private fun drawBars(canvas: Canvas, left: Float, bottom: Float, sim: SimSignal, on: Int, off: Int) {
        val level = levelOf(sim)
        var x = left
        for (i in 0 until 4) {
            paint.color = if (i < level) on else off
            rect.set(x, bottom - heights[i] * w, x + w, bottom)
            canvas.drawRoundRect(rect, w / 2, w / 2, paint)
            x += w + colGap
        }
    }

    /** 下排：4 个圆点，直径等于柱宽。 */
    private fun drawDots(canvas: Canvas, left: Float, cy: Float, sim: SimSignal, on: Int, off: Int) {
        val level = levelOf(sim)
        var x = left
        for (i in 0 until 4) {
            paint.color = if (i < level) on else off
            canvas.drawCircle(x + w / 2, cy, w / 2, paint)
            x += w + colGap
        }
    }
}
