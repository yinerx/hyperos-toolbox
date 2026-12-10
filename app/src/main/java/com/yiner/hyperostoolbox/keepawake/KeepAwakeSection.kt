package com.yiner.hyperostoolbox.keepawake

import android.content.Intent
import android.widget.Toast
import com.yiner.hyperostoolbox.permissions.PermissionsActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.FootNote
import com.yiner.hyperostoolbox.ui.GlassButton
import com.yiner.hyperostoolbox.ui.SegmentedChoice
import com.yiner.hyperostoolbox.ui.GroupColors
import com.yiner.hyperostoolbox.ui.ListRow
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.SunIcon
import com.yiner.hyperostoolbox.ui.Tone
import kotlinx.coroutines.delay

/** 助理与快捷页里的「保持常亮」：状态加四个时长按钮，开着时多一个「关闭」。 */
@Composable
fun KeepAwakeSection(
    active: Boolean = KeepAwake.active,
    status: String? = null,
    needsPermission: Boolean = false,
    onPick: (KeepAwakeOption) -> Unit = {},
    onStop: () -> Unit = {},
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, KeepAwake.endsAt) {
        while (active) {
            now = System.currentTimeMillis()
            delay(10_000L)
        }
        now = System.currentTimeMillis()
    }
    SectionTitle("选择时长")
    SectionCard {
        ListRow(
            title = "保持常亮",
            subtitle = "屏幕不自动熄灭，到时自动关闭",
            icon = SunIcon,
            iconColor = GroupColors.assistant,
            value = status ?: if (active) KeepAwake.statusText(now) else if (needsPermission) "需要授权" else "已关闭",
            valueTone = if (active) Tone.Accent else Tone.Normal,
        )
        CardDivider(indent = true)
        SegmentedChoice(
            options = KeepAwakeOption.entries.map { it.label },
            selectedIndex = if (active) KeepAwakeOption.entries.indexOfFirst { it.minutes == KeepAwake.activeMinutes } else -1,
            onSelect = { onPick(KeepAwakeOption.entries[it]) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = if (active) 12.dp else 14.dp),
        )
        if (active) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            ) {
                GlassButton("关闭常亮", onStop, Modifier.weight(1f), tinted = true)
            }
        }
    }
    FootNote("靠一个看不见的 1 像素窗口保持，不改系统的休眠时间；需要「显示在其他应用上层」权限。手动按电源键锁屏照常有效；手机重启或工具箱被清理后自动关闭。")
}

/** 预览和截图测试用：不碰服务。 */
@Composable
fun KeepAwakeSectionHost(needsPermission: Boolean = false) {
    val context = LocalContext.current
    KeepAwakeSection(
        needsPermission = needsPermission,
        onPick = {
            if (!KeepAwake.start(context, it)) {
                Toast.makeText(context, "先允许「显示在其他应用上层」", Toast.LENGTH_LONG).show()
                context.startActivity(Intent(context, PermissionsActivity::class.java))
            }
        },
        onStop = { KeepAwake.stop(context) },
    )
}
