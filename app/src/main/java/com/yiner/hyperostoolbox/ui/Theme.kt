package com.yiner.hyperostoolbox.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun ToolboxTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private fun strokeIcon(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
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
            strokeLineWidth = 2f,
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
