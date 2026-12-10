package com.yiner.hyperostoolbox.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** 变体 7「玻璃单选与透镜开关」的薄荷配色。内容区都是实色，只有控件用玻璃。 */
@Immutable
data class ToolboxColors(
    val dark: Boolean,
    val background: Color,
    val card: Color,
    val text: Color,
    val sub: Color,
    val line: Color,
    val accent: Color,
    val onAccentGlass: Color,
    val ok: Color,
    val warn: Color,
    val error: Color,
)

val MintLight = ToolboxColors(
    dark = false,
    background = Color(0xFFEEF5F1),
    card = Color(0xFFFFFFFF),
    text = Color(0xFF10201A),
    sub = Color(0xFF76867F),
    line = Color(0xFFE3ECE7),
    accent = Color(0xFF12A37F),
    onAccentGlass = Color(0xFF0C3B2E),
    ok = Color(0xFF25B45E),
    warn = Color(0xFFF59A23),
    error = Color(0xFFD93A3A),
)

val MintDark = ToolboxColors(
    dark = true,
    background = Color(0xFF0D1412),
    card = Color(0xFF17201C),
    text = Color(0xFFE6F0EB),
    sub = Color(0xFF8DA198),
    line = Color(0xFF26312C),
    accent = Color(0xFF2FC59C),
    onAccentGlass = Color(0xFFDDF7EE),
    ok = Color(0xFF3CCB74),
    warn = Color(0xFFF7A945),
    error = Color(0xFFFF6B6B),
)

val LocalToolboxColors = staticCompositionLocalOf { MintLight }

object Toolbox {
    val colors: ToolboxColors
        @Composable @ReadOnlyComposable get() = LocalToolboxColors.current
}

/** 分组的识别色（方形图标底色）。 */
object GroupColors {
    val statusBar = Color(0xFF7C3AED)
    val assistant = Color(0xFF2563EB)
    val screenshot = Color(0xFF0E9F6E)
    val permissions = Color(0xFFF59A23)
    val about = Color(0xFF64748B)
}

@Composable
fun ToolboxTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) MintDark else MintLight
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.accent,
        onPrimary = Color.White,
        primaryContainer = c.accent.copy(alpha = 0.16f),
        onPrimaryContainer = c.onAccentGlass,
        secondaryContainer = c.accent.copy(alpha = 0.14f),
        onSecondaryContainer = c.onAccentGlass,
        background = c.background,
        onBackground = c.text,
        surface = c.background,
        onSurface = c.text,
        surfaceContainerLow = c.card,
        surfaceContainer = c.card,
        surfaceContainerHigh = c.card,
        surfaceContainerHighest = if (dark) Color(0xFF1F2A25) else Color(0xFFF4F8F6),
        onSurfaceVariant = c.sub,
        outline = c.line,
        outlineVariant = c.line,
        error = c.error,
    )
    CompositionLocalProvider(LocalToolboxColors provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

private fun strokeIcon(name: String, width: Float = 2f, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

val BackIcon: ImageVector by lazy {
    strokeIcon("Back") {
        moveTo(15f, 5f)
        lineTo(8f, 12f)
        lineTo(15f, 19f)
    }
}

val ChevronIcon: ImageVector by lazy {
    strokeIcon("Chevron") {
        moveTo(9f, 5f)
        lineTo(16f, 12f)
        lineTo(9f, 19f)
    }
}

/** 电源键：助理切换。 */
val PowerIcon: ImageVector by lazy {
    strokeIcon("Power") {
        moveTo(12f, 3f)
        lineTo(12f, 11f)
        moveTo(7f, 7.2f)
        arcTo(7f, 7f, 0f, true, false, 17f, 7.2f)
    }
}

/** 取景框：截图复制。 */
val ScreenshotIcon: ImageVector by lazy {
    strokeIcon("Screenshot") {
        moveTo(4f, 8f); lineTo(4f, 5.5f); arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 4f); lineTo(8f, 4f)
        moveTo(16f, 4f); lineTo(18.5f, 4f); arcTo(1.5f, 1.5f, 0f, false, true, 20f, 5.5f); lineTo(20f, 8f)
        moveTo(20f, 16f); lineTo(20f, 18.5f); arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 20f); lineTo(16f, 20f)
        moveTo(8f, 20f); lineTo(5.5f, 20f); arcTo(1.5f, 1.5f, 0f, false, true, 4f, 18.5f); lineTo(4f, 16f)
        moveTo(9f, 10f); lineTo(9f, 15f); lineTo(15f, 15f)
        moveTo(11f, 9f); lineTo(15f, 9f); lineTo(15f, 13f)
    }
}

val UpdateIcon: ImageVector by lazy {
    strokeIcon("Update") {
        moveTo(12f, 4f); lineTo(12f, 15f)
        moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
        moveTo(5f, 19f); lineTo(19f, 19f)
    }
}

/** 上下两排信号格：叠放双卡信号。 */
val SignalIcon: ImageVector by lazy {
    strokeIcon("Signal") {
        moveTo(5f, 10f); lineTo(5f, 9f)
        moveTo(9.5f, 10f); lineTo(9.5f, 7.5f)
        moveTo(14f, 10f); lineTo(14f, 6f)
        moveTo(18.5f, 10f); lineTo(18.5f, 4.5f)
        moveTo(5f, 19.5f); lineTo(5f, 18.5f)
        moveTo(9.5f, 19.5f); lineTo(9.5f, 17f)
        moveTo(14f, 19.5f); lineTo(14f, 15.5f)
        moveTo(18.5f, 19.5f); lineTo(18.5f, 14f)
    }
}

val HideSignalIcon: ImageVector by lazy {
    strokeIcon("HideSignal") {
        moveTo(5f, 19f); lineTo(5f, 17f)
        moveTo(9.5f, 19f); lineTo(9.5f, 14f)
        moveTo(14f, 19f); lineTo(14f, 10f)
        moveTo(18.5f, 19f); lineTo(18.5f, 6f)
        moveTo(3.5f, 3.5f); lineTo(20.5f, 20.5f)
    }
}

/** 盾牌：权限与服务。 */
val ShieldIcon: ImageVector by lazy {
    strokeIcon("Shield") {
        moveTo(12f, 3f); lineTo(19f, 6f); lineTo(19f, 11.5f)
        curveTo(19f, 16f, 16f, 19.3f, 12f, 21f)
        curveTo(8f, 19.3f, 5f, 16f, 5f, 11.5f)
        lineTo(5f, 6f); close()
        moveTo(9f, 12f); lineTo(11.2f, 14.2f); lineTo(15.5f, 9.8f)
    }
}

/** 圆圈里的 i：关于。 */
val InfoIcon: ImageVector by lazy {
    strokeIcon("Info") {
        moveTo(12f, 3.5f)
        arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
        moveTo(12f, 11f); lineTo(12f, 16.5f)
        moveTo(12f, 7.8f); lineTo(12f, 7.9f)
    }
}

/** 三个点：更多。 */
val MoreIcon: ImageVector by lazy {
    strokeIcon("More", width = 3.4f) {
        moveTo(6f, 12f); lineTo(6.01f, 12f)
        moveTo(12f, 12f); lineTo(12.01f, 12f)
        moveTo(18f, 12f); lineTo(18.01f, 12f)
    }
}

/** 方块：控制中心磁贴。 */
val TileIcon: ImageVector by lazy {
    strokeIcon("Tile") {
        moveTo(5f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); lineTo(4f, 5f); close()
        moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
        moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
        moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
    }
}

/** 太阳：保持常亮。 */
val SunIcon: ImageVector by lazy {
    strokeIcon("Sun") {
        moveTo(12f, 8f)
        arcTo(4f, 4f, 0f, true, true, 11.99f, 8f)
        moveTo(12f, 2.5f); lineTo(12f, 4.5f)
        moveTo(12f, 19.5f); lineTo(12f, 21.5f)
        moveTo(2.5f, 12f); lineTo(4.5f, 12f)
        moveTo(19.5f, 12f); lineTo(21.5f, 12f)
        moveTo(5.3f, 5.3f); lineTo(6.7f, 6.7f)
        moveTo(17.3f, 17.3f); lineTo(18.7f, 18.7f)
        moveTo(5.3f, 18.7f); lineTo(6.7f, 17.3f)
        moveTo(17.3f, 6.7f); lineTo(18.7f, 5.3f)
    }
}
