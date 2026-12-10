package com.yiner.hyperostoolbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 设置列表式的页面骨架（方案 3）。背景、分组卡片、行和文字全部实色；
 * 玻璃只出现在 Glass.kt 里的控件上。
 */

/** 页面骨架：顶栏（返回文字 + 右侧玻璃按钮）、大标题、可滚动内容、可选底栏。 */
@Composable
fun ToolboxPage(
    title: String,
    onBack: (() -> Unit)? = null,
    backLabel: String = "杏菜的口袋",
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Toolbox.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 16.dp, top = 6.dp)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Text(
                    text = "‹ $backLabel",
                    color = c.accent,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onBack)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .then(if (bottomBar == null) Modifier.navigationBarsPadding() else Modifier)
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            Text(
                text = title,
                color = c.text,
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp, top = 2.dp),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = c.sub,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                )
            }
            content()
        }
        if (bottomBar != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(c.background)
                    .navigationBarsPadding(),
            ) { bottomBar() }
        }
    }
}

/** 分组标题。 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Toolbox.colors.sub,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(start = 14.dp, top = 22.dp, bottom = 8.dp),
    )
}

/** 分组卡片：实色白底圆角，不盖玻璃。 */
@Composable
fun SectionCard(modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.6f)
            .clip(RoundedCornerShape(20.dp))
            .background(Toolbox.colors.card),
        content = content,
    )
}

@Composable
fun CardDivider(indent: Boolean = false) {
    HorizontalDivider(
        modifier = Modifier.padding(start = if (indent) 58.dp else 14.dp, end = 14.dp),
        thickness = 0.8.dp,
        color = Toolbox.colors.line,
    )
}

/** 行首的实色方形图标。 */
@Composable
fun IconSquare(icon: ImageVector, color: Color) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

enum class Tone { Normal, Ok, Warn, Error, Accent }

@Composable
fun toneColor(tone: Tone): Color {
    val c = Toolbox.colors
    return when (tone) {
        Tone.Normal -> c.sub
        Tone.Ok -> c.ok
        Tone.Warn -> c.warn
        Tone.Error -> c.error
        Tone.Accent -> c.accent
    }
}

/**
 * 设置列表的一行。实色，可整行点击（带 ›），或在右侧放一个控件（开关、按钮）。
 */
@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconColor: Color = GroupColors.about,
    value: String? = null,
    valueTone: Tone = Tone.Normal,
    ok: Boolean? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Toolbox.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .heightIn(min = 54.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconSquare(icon, iconColor)
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ok != null) {
                    StatusDot(ok)
                    Spacer(Modifier.width(8.dp))
                }
                Text(title, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = c.sub,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                color = toneColor(valueTone),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(ChevronIcon, contentDescription = null, tint = c.sub.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
        }
    }
}

/** 卡片里的一行：标题、说明、状态点、右侧玻璃按钮。 */
@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    ok: Boolean? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    tinted: Boolean = false,
    enabled: Boolean = true,
) {
    ListRow(
        title = title,
        subtitle = subtitle,
        ok = ok,
        trailing = if (actionLabel != null && onAction != null) {
            { GlassButton(actionLabel, onAction, tinted = tinted, enabled = enabled) }
        } else {
            null
        },
    )
}

/** 卡片里带开关的一行。 */
@Composable
fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    ListRow(
        title = title,
        subtitle = subtitle,
        trailing = { GlassSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled) },
    )
}

/** 单选列表的一行：左边玻璃圆点，整行可点。 */
@Composable
fun RadioRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = Toolbox.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .radioRow(selected = selected, enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassRadio(selected = selected, enabled = enabled)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = c.text,
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = c.sub, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** 页面里的提示文字（成功用主色，出错用红色）。 */
@Composable
fun NoteText(text: String, error: Boolean = false, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = if (error) Toolbox.colors.error else Toolbox.colors.accent,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        modifier = modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp),
    )
}

/** 分组下方的小字说明。 */
@Composable
fun FootNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Toolbox.colors.sub,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        modifier = modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp),
    )
}

@Composable
fun StatusDot(ok: Boolean) {
    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (ok) Toolbox.colors.ok else Toolbox.colors.warn),
    )
}

/**
 * 实色单选：一排等宽的选项，选中的填主色、文字反白，其它是中性底。不用玻璃。
 * selectedIndex = -1 表示都不选中。
 */
@Composable
fun SegmentedChoice(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = Toolbox.colors
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            val selected = i == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) c.accent else if (c.dark) Color(0xFF26312C) else Color(0xFFEEF3F0))
                    .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) (if (c.dark) Color(0xFF05241B) else Color.White) else c.text,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
