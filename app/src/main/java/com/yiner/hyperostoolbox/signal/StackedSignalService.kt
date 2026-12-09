package com.yiner.hyperostoolbox.signal

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import java.util.concurrent.Executors

/**
 * 无障碍服务：在状态栏原来系统信号的位置，用无障碍浮层画叠放双卡信号。
 * 服务停止、被关、出错时都会恢复系统信号。
 */
class StackedSignalService : AccessibilityService() {

    companion object {
        private const val TAG = "StackedSignal"
        @Volatile var instance: StackedSignalService? = null
            private set

        /** 小米 15 Pro 实测：系统信号右边缘在 x=1126px（宽 1440、600dpi），中心 y=89px。换成 dp。 */
        private val SHADE_TITLES = listOf("NotificationShade", "StatusBar", "ControlCenter", "控制中心", "通知")
        const val RIGHT_EDGE_FROM_RIGHT_DP = 82.9f
        private val STATUS_BAR_LAYOUT_KEYS = listOf("status_bar_show_network_speed", "status_bar_hide_icon_slot_name")
        /**
         * 测不到系统图标时的默认中心，按状态栏高度的比例。
         * 小米 15 Pro：状态栏 169px，系统图标容器 system_icons_container 在 38..146，中心 92 → 0.544。
         */
        const val DEFAULT_CENTER_RATIO = 0.544f
        const val WINDOW_WIDTH_DP = 40f
        /** 叠放信号和右侧第一个系统图标（或网速）之间留的空隙 */
        const val CLUSTER_GAP_DP = 3.5f
        private const val CLUSTER_JITTER_PX = 3
        /** 右侧图标（网速文字宽度、闹钟、蓝牙等）出现消失时的跟随间隔 */
        private const val CLUSTER_POLL_MS = 1_500L
    }

    private val main = Handler(Looper.getMainLooper())
    private val shotExecutor = Executors.newSingleThreadExecutor()
    private lateinit var wm: WindowManager
    private var view: StackedSignalView? = null
    private var params: WindowManager.LayoutParams? = null
    private var monitor: SignalMonitor? = null
    private var statusBarVisibleByInsets = true
    private var shadeOrFullscreenByWindows = false
    private var lastShot = 0L
    private var destroyed = false

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            SignalPrefs.KEY_ENABLED -> main.post { applyEnabled() }
            SignalPrefs.KEY_DX, SignalPrefs.KEY_DY, SignalPrefs.KEY_SHOW_LABEL -> main.post { relayout() }
        }
    }

    private val airplaneObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = updateVisibility()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            updateVisibility()
            if (intent.action == Intent.ACTION_USER_PRESENT || intent.action == Intent.ACTION_SCREEN_ON) scheduleSample(600)
        }
    }

    private val clusterTick = object : Runnable {
        override fun run() {
            if (view != null) updateHorizontal()
            main.postDelayed(this, CLUSTER_POLL_MS)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (view != null) checkWindows()
            updateHorizontal()
            updateVisibility()
            // 系统图标高度会切换，定期重新测一次位置
            scheduleSample(0)
            main.postDelayed(this, 5_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        destroyed = false
        wm = getSystemService(WindowManager::class.java)
        SignalPrefs.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
        contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.AIRPLANE_MODE_ON), false, airplaneObserver)
        for (k in STATUS_BAR_LAYOUT_KEYS) runCatching { contentResolver.registerContentObserver(Settings.System.getUriFor(k), false, statusBarLayoutObserver) }
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        applyEnabled()
        SignalWatchdog.schedule(this)
        Log.i(TAG, "service connected")
    }

    fun requestRefresh() = main.post { applyEnabled() }

    private fun applyEnabled() {
        if (destroyed) return
        if (SignalPrefs.isEnabled(this)) {
            ensureOverlay()
            if (monitor == null) {
                monitor = SignalMonitor(this) { s -> view?.state = s }.also { it.start() }
            }
            shotExecutor.execute {
                try {
                    SignalController.hideMobile(this)
                    SignalPrefs.setLastError(this, null)
                } catch (e: Exception) {
                    Log.e(TAG, "hide failed", e)
                    SignalPrefs.setLastError(this, "隐藏系统信号失败：${e.message}")
                    main.post { removeOverlay() }
                }
            }
            main.removeCallbacks(tick)
            main.post(tick)
            main.removeCallbacks(clusterTick)
            main.post(clusterTick)
            scheduleSample(800)
        } else {
            main.removeCallbacks(tick)
            main.removeCallbacks(clusterTick)
            monitor?.stop()
            monitor = null
            removeOverlay()
            shotExecutor.execute { if (!SignalPrefs.isHideOnly(this)) SignalController.restore(this) }
        }
    }

    private fun ensureOverlay() {
        if (view != null) return
        val v = StackedSignalView(this)
        v.setOnApplyWindowInsetsListener { _, insets ->
            // 无障碍浮层窗口收到的 insets 在 HyperOS 上不可靠（一直报状态栏不可见），只记日志，不参与判断。
            statusBarVisibleByInsets = insets.isVisible(WindowInsets.Type.statusBars())
            insets
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "StackedSignal"
        }
        view = v
        params = p
        layoutParams(p, v)
        try {
            wm.addView(v, p)
        } catch (e: Exception) {
            Log.e(TAG, "addView failed", e)
            view = null
            SignalPrefs.setLastError(this, "画不出叠放信号：${e.message}")
            return
        }
        updateVisibility()
    }

    private fun layoutParams(p: WindowManager.LayoutParams, v: StackedSignalView) {
        val d = resources.displayMetrics.density
        val screenW = wm.currentWindowMetrics.bounds.width()
        val sbH = statusBarHeight()
        val w = (WINDOW_WIDTH_DP * d).toInt()
        p.width = w
        p.height = sbH
        // 横向：贴在右侧图标（网速、闹钟、Wi-Fi 等）最左边那个的左边；找不到就用原来系统信号的右边缘。
        val defaultRight = screenW - RIGHT_EDGE_FROM_RIGHT_DP * d
        val cluster = clusterLeft
        var contentRight = defaultRight
        if (cluster != null) {
            // 右侧图标位置会随充电闪电等变化，所以左右两个方向都跟着走；只防止跑出合理范围
            val beforeCluster = cluster - CLUSTER_GAP_DP * d
            if (beforeCluster > screenW * 0.5f && beforeCluster < screenW - 20 * d) contentRight = beforeCluster
        }
        // 窗口里内容右边缘距窗口右边 0.5dp
        p.x = (contentRight + 0.5f * d - w + SignalPrefs.dx(this) * d).toInt()
        p.y = 0
        // 垂直位置：优先用截图实测的系统图标中心；测不到时按状态栏高度的比例放。
        val base = detectedCenterY ?: (sbH * DEFAULT_CENTER_RATIO)
        v.centerY = base + SignalPrefs.dy(this) * d
        v.showLabel = SignalPrefs.showLabel(this)
    }

    private fun relayout() {
        val v = view ?: return
        val p = params ?: return
        layoutParams(p, v)
        runCatching { wm.updateViewLayout(v, p) }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        val h = if (id > 0) resources.getDimensionPixelSize(id) else 0
        return if (h > 0) h else (45 * resources.displayMetrics.density).toInt()
    }

    private fun removeOverlay() {
        view?.let { runCatching { wm.removeViewImmediate(it) } }
        view = null
        params = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (view == null) return
        main.removeCallbacks(windowCheck)
        main.postDelayed(windowCheck, 120)
        scheduleSample(450)
    }



    /**
     * 从状态栏的无障碍节点里，找右侧系统图标（含网速文字）里最左边那个的左边缘。
     * 小米 15 Pro 实测：网速 LinearLayout 1060..1133，Wi-Fi 1133..1208，电池 1208..1343，左边时钟 100..240。
     */
    private fun findRightClusterLeft(): Int? {
        val sbH = statusBarHeight()
        val screenW = wm.currentWindowMetrics.bounds.width()
        val ws = try { windows } catch (_: Exception) { emptyList() }
        var best: Int? = null
        for (w in ws) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            val wb = android.graphics.Rect()
            w.getBoundsInScreen(wb)
            if (wb.top != 0 || wb.height() !in (sbH * 8 / 10)..(sbH * 3 / 2)) continue
            val root = runCatching { w.root }.getOrNull() ?: continue
            val found = leftmostLeaf(root, 0, sbH, screenW, intArrayOf(0))
            if (found != null && (best == null || found < best)) best = found
        }
        return best
    }

    private fun leftmostLeaf(
        n: android.view.accessibility.AccessibilityNodeInfo, depth: Int, sbH: Int, screenW: Int, count: IntArray,
    ): Int? {
        if (count[0] > 150 || depth > 14) return null
        count[0]++
        var best: Int? = null
        var hasChild = false
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            hasChild = true
            val r = leftmostLeaf(c, depth + 1, sbH, screenW, count)
            if (r != null && (best == null || r < best)) best = r
        }
        if (!hasChild && n.isVisibleToUser) {
            val b = android.graphics.Rect()
            n.getBoundsInScreen(b)
            // 右侧、在状态栏里、不是整条状态栏那么宽
            if (b.width() > 0 && b.height() > 0 && b.left > screenW * 0.55f && b.width() < screenW * 0.3f &&
                b.top < sbH && b.bottom > 0
            ) {
                best = b.left
            }
        }
        return best
    }

    private val windowCheck = Runnable { checkWindows(); updateVisibility(); updateHorizontal() }

    /** 通知栏 / 控制中心拉下来、锁屏界面：系统界面的大窗口出现时隐藏。 */
    private var lastWindowsLog = ""

    private fun checkWindows() {
        val sbH = statusBarHeight()
        var shade = false
        var statusBar = false
        val ws = try { windows } catch (_: Exception) { emptyList<AccessibilityWindowInfo>() }
        for (w in ws) {
            if (w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val b = android.graphics.Rect()
            w.getBoundsInScreen(b)
            val title = w.title?.toString().orEmpty()
            val pkg = runCatching { w.root?.packageName?.toString() }.getOrNull().orEmpty()
            val systemUi = pkg == "com.android.systemui" || pkg == "miui.systemui.plugin" ||
                SHADE_TITLES.any { title.contains(it, ignoreCase = true) }
            if (w.type == AccessibilityWindowInfo.TYPE_SYSTEM && systemUi && b.top <= sbH && b.height() > sbH * 3) {
                shade = true
            }
            // 状态栏窗口本身：顶部、和状态栏差不多高。全屏应用隐藏状态栏时它会从列表里消失。
            if (w.type == AccessibilityWindowInfo.TYPE_SYSTEM && b.top == 0 && b.height() in (sbH * 8 / 10)..(sbH * 3 / 2)) {
                statusBar = true
            }
        }
        val line = "shade=$shade bar=$statusBar n=${ws.size}"
        if (line != lastWindowsLog) {
            lastWindowsLog = line
            Log.d(TAG, "windows: $line")
        }
        // 列表为空（偶尔拿不到）时不隐藏，免得误判。
        shadeOrFullscreenByWindows = shade || (ws.isNotEmpty() && !statusBar)
    }

    private fun shouldShow(): Boolean {
        if (!SignalPrefs.isEnabled(this)) return false
        if (Settings.Global.getInt(contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1) return false
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return false
        if (!getSystemService(PowerManager::class.java).isInteractive) return false
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return false
        if (shadeOrFullscreenByWindows) return false
        return true
    }

    /**
     * 用透明度隐藏而不是 View.INVISIBLE：窗口不可见时系统不再给它发 insets 变化，
     * 就再也收不到「状态栏重新出现」的通知了。
     */
    private fun updateVisibility() {
        val v = view ?: return
        val show = shouldShow()
        val target = if (show) 1f else 0f
        if (v.alpha != target) {
            Log.d(TAG, "visible=$show insets=$statusBarVisibleByInsets windows=$shadeOrFullscreenByWindows")
            v.alpha = target
            if (show) scheduleSample(300)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        relayout()
        updateVisibility()
    }

    // ---- 图标颜色：截一张屏，看右边 Wi-Fi / 电池图标是白的还是黑的 ----

    private val sampleRunnable = Runnable { sampleNow() }

    private fun scheduleSample(delay: Long) {
        main.removeCallbacks(sampleRunnable)
        main.postDelayed(sampleRunnable, delay)
    }

    private var detectedCenterY: Float? = null

    private fun sampleNow() {
        val v = view ?: return
        if (v.alpha < 1f) return
        val now = System.currentTimeMillis()
        if (now - lastShot < 400) return
        lastShot = now
        val p = params ?: return
        val sbH = statusBarHeight()
        val d = resources.displayMetrics.density
        val screenW = wm.currentWindowMetrics.bounds.width()
        val x0 = (p.x + p.width + 6 * d).toInt()
        // 只看到充电闪电左边，避开屏幕最右边可能出现的别的东西
        val x1 = (screenW - 24 * d).toInt()
        if (x1 - x0 < 20) return
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, shotExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    var color: Int? = null
                    var band: StatusBarIconBand.Band? = null
                    try {
                        val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        val sw = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        hw?.recycle()
                        result.hardwareBuffer.close()
                        if (sw != null) {
                            color = IconTint.estimate(sw, x0, (sbH * 0.3f).toInt(), x1, (sbH * 0.78f).toInt())
                            val l = x0.coerceIn(0, sw.width - 1)
                            val r = x1.coerceIn(l + 1, sw.width)
                            val h = sbH.coerceAtMost(sw.height)
                            val px = IntArray((r - l) * h)
                            sw.getPixels(px, 0, r - l, l, 0, r - l, h)
                            // 系统图标高度约占状态栏的 0.28（小米 15 Pro：47/169）
                            band = StatusBarIconBand.detect(px, r - l, h, (sbH * 0.15f).toInt(), (sbH * 0.6f).toInt())
                            sw.recycle()
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "sample failed", e)
                    }
                    main.post {
                        if (color != null) view?.tint = color
                        applyDetectedCenter(band)
                    }
                }

                override fun onFailure(errorCode: Int) {
                    Log.d(TAG, "screenshot failed $errorCode")
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "takeScreenshot", e)
        }
    }

    /** 网速显示、状态栏图标隐藏设置变化时，右侧图标位置可能变 */
    private val statusBarLayoutObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            main.postDelayed({ updateHorizontal() }, 500)
            main.postDelayed({ updateHorizontal() }, 2000)
        }
    }

    private var clusterLeft: Int? = null
    private var lastClusterLog = ""

    private fun updateHorizontal() {
        if (view == null) return
        val found = findRightClusterLeft()
        if (found == null) return
        val old = clusterLeft
        // 网速文字宽度会随数值变化 1~2px，小于 3px 的抖动不动，免得图标来回抖
        if (old == null || kotlin.math.abs(found - old) >= CLUSTER_JITTER_PX) {
            clusterLeft = found
            val msg = "right cluster left=$found"
            if (msg != lastClusterLog) { lastClusterLog = msg; Log.i(TAG, msg) }
            relayout()
        }
    }

    private var lastBandLog = ""

    private fun applyDetectedCenter(band: StatusBarIconBand.Band?) {
        if (band == null) return
        val c = band.center
        val prev = detectedCenterY
        if (prev != null && kotlin.math.abs(prev - c) < 0.75f) return
        detectedCenterY = c
        val msg = "icon band ${band.top}..${band.bottom} center=$c"
        if (msg != lastBandLog) {
            lastBandLog = msg
            Log.i(TAG, msg)
        }
        relayout()
    }

    override fun onInterrupt() {}

    private fun teardown() {
        if (destroyed) return
        destroyed = true
        main.removeCallbacksAndMessages(null)
        runCatching { SignalPrefs.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener) }
        runCatching { contentResolver.unregisterContentObserver(airplaneObserver) }
        runCatching { contentResolver.unregisterContentObserver(statusBarLayoutObserver) }
        runCatching { unregisterReceiver(screenReceiver) }
        monitor?.stop()
        monitor = null
        removeOverlay()
        // 服务停了就恢复系统信号。只用自己的权限同步写，不等 Shizuku。
        if (SignalController.hasWriteSecure(this)) {
            SignalController.restoreDirectOnly(this)
        } else {
            // 「隐藏信号」模式下无障碍服务被关掉是正常的，不要把信号恢复出来
            Thread { if (!SignalPrefs.isHideOnly(applicationContext)) SignalController.restore(applicationContext) }.start()
        }
        instance = null
        Log.i(TAG, "service torn down, signal restored")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        shotExecutor.shutdown()
        super.onDestroy()
    }
}

/** 从截图里估计状态栏图标颜色：找和背景反差大、颜色不鲜艳的像素（图标是白或黑）。 */
object IconTint {
    fun estimate(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Int? {
        val l = x0.coerceIn(0, bmp.width - 1)
        val r = x1.coerceIn(l + 1, bmp.width)
        val t = y0.coerceIn(0, bmp.height - 1)
        val b = y1.coerceIn(t + 1, bmp.height)
        val w = r - l
        val h = b - t
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, l, t, w, h)
        return estimate(px)
    }

    fun lum(c: Int) = (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)) / 255f

    private fun sat(c: Int): Float {
        val mx = maxOf(Color.red(c), Color.green(c), Color.blue(c))
        val mn = minOf(Color.red(c), Color.green(c), Color.blue(c))
        return if (mx == 0) 0f else (mx - mn).toFloat() / mx
    }

    fun estimate(px: IntArray): Int? {
        if (px.isEmpty()) return null
        val hist = IntArray(16)
        px.forEach { hist[(lum(it) * 15.99f).toInt()]++ }
        val bgLum = (hist.indices.maxByOrNull { hist[it] } ?: 0) / 15f + 1f / 32f
        var n = 0
        var sum = 0f
        for (c in px) {
            val lu = lum(c)
            if (sat(c) < 0.25f && kotlin.math.abs(lu - bgLum) > 0.3f) {
                n++
                sum += lu
            }
        }
        if (n < 25) return null
        val avg = sum / n
        return if (avg > bgLum) Color.WHITE else Color.argb(255, 0x1A, 0x1A, 0x1A)
    }
}
