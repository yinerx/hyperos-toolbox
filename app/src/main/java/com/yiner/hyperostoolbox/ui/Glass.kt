package com.yiner.hyperostoolbox.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 液态玻璃只用在可操作的控件上：单选圆点、开关、按钮、顶栏按钮。
 * 分组卡片、行、文字和背景一律实色，不盖玻璃。
 *
 * 实现上不做背后模糊（Compose 的 blur 只能模糊控件自己，控件又都放在实色卡片上，
 * 背后没有可透的内容），用半透明填充 + 顶部高光 + 渐变描边 + 彩色投影做出玻璃感，
 * 全部是普通绘制，不开离屏缓冲，滚动和动画不额外耗电。
 */

/** 玻璃的几种着色。 */
enum class GlassTint { Neutral, Accent, AccentSolid }

/** 给控件铺一层玻璃：投影、半透明填充、顶部高光、上亮下暗的描边。 */
@Composable
fun Modifier.glass(shape: Shape, tint: GlassTint = GlassTint.Neutral, elevation: Dp = 4.dp): Modifier {
    val c = Toolbox.colors
    val accent = c.accent
    val fill: Brush = when (tint) {
        GlassTint.Neutral -> if (c.dark) {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.06f)))
        } else {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.92f), accent.copy(alpha = 0.07f)))
        }
        GlassTint.Accent -> Brush.verticalGradient(
            listOf(accent.copy(alpha = if (c.dark) 0.34f else 0.20f), accent.copy(alpha = if (c.dark) 0.22f else 0.12f)),
        )
        GlassTint.AccentSolid -> Brush.verticalGradient(listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.78f)))
    }
    val rim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (c.dark) 0.45f else 0.95f),
            Color.White.copy(alpha = if (c.dark) 0.08f else 0.35f),
            accent.copy(alpha = if (tint == GlassTint.Neutral) 0.18f else 0.35f),
        ),
    )
    val shadowColor = accent.copy(alpha = 0.30f)
    return this
        .shadow(elevation, shape, clip = false, ambientColor = shadowColor, spotColor = shadowColor)
        .clip(shape)
        .background(fill)
        .drawBehind {
            // 上半部的镜面高光
            val h = size.height * 0.52f
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = if (c.dark) 0.18f else 0.55f), Color.Transparent),
                    startY = 0f,
                    endY = h,
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, h),
            )
        }
        .border(1.dp, rim, shape)
}

/** 透镜开关：开时轨道染成主色，透镜形的拇指略大于轨道。 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = Toolbox.colors
    val trackW = 52.dp
    val trackH = 30.dp
    val thumbW = 36.dp
    val thumbH = 34.dp
    val travel = trackW - thumbW + 2.dp
    val x by animateDpAsState(if (checked) travel else (-2).dp, spring(dampingRatio = 0.68f, stiffness = 520f), label = "thumb")
    val track by animateColorAsState(
        if (checked) c.accent.copy(alpha = 0.88f) else if (c.dark) Color.White.copy(alpha = 0.16f) else Color(0xFFD2DDD7),
        label = "track",
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val base = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            interactionSource = interaction,
            indication = null,
            onValueChange = onCheckedChange,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .then(base)
            .alpha(if (enabled) 1f else 0.6f)
            .width(trackW + 4.dp)
            .height(thumbH),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(start = 2.dp)
                .width(trackW)
                .height(trackH)
                .clip(RoundedCornerShape(50))
                .background(track)
                .drawBehind {
                    // 轨道内侧的一点玻璃高光
                    drawRect(
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent), endY = size.height * 0.5f),
                    )
                }
                .border(1.dp, Color.White.copy(alpha = if (checked) 0.45f else 0.7f), RoundedCornerShape(50)),
        )
        Box(
            Modifier
                .offset(x = x + 2.dp)
                .scale(if (pressed) 1.08f else 1f)
                .width(thumbW)
                .height(thumbH)
                .glass(RoundedCornerShape(50), GlassTint.Neutral, elevation = if (enabled) 5.dp else 0.dp),
        )
    }
}

/** 玻璃单选圆点：选中时染主色，中间一个白点。 */
@Composable
fun GlassRadio(selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Toolbox.colors
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .size(26.dp)
            .then(
                if (selected) {
                    Modifier.glass(CircleShape, GlassTint.AccentSolid, elevation = 4.dp)
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(if (c.dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.6f))
                        .border(1.5.dp, if (c.dark) Color.White.copy(alpha = 0.22f) else Color(0xFFCAD8D1), CircleShape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                Modifier
                    .size(10.dp)
                    .shadow(1.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

/** 玻璃按钮。tinted 用于主操作（例如「检查更新」）。 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tinted: Boolean = false,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    height: Dp = 36.dp,
) {
    val c = Toolbox.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .scale(if (pressed) 0.96f else 1f)
            .height(height)
            .glass(RoundedCornerShape(50), if (tinted) GlassTint.Accent else GlassTint.Neutral, elevation = 3.dp)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (tinted) c.onAccentGlass else c.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** 顶栏的圆形玻璃按钮。 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Toolbox.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .scale(if (pressed) 0.94f else 1f)
            .size(40.dp)
            .glass(CircleShape, GlassTint.Neutral, elevation = 4.dp)
            .clickable(role = Role.Button, interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = c.text, modifier = Modifier.size(20.dp))
    }
}

/** 单选行用的 selectable 修饰，整行可点。 */
fun Modifier.radioRow(selected: Boolean, enabled: Boolean, onClick: () -> Unit): Modifier =
    selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
