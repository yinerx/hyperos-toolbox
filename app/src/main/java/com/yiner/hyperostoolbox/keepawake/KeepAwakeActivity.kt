package com.yiner.hyperostoolbox.keepawake

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import com.yiner.hyperostoolbox.permissions.PermissionsActivity
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.FootNote
import com.yiner.hyperostoolbox.ui.GroupColors
import com.yiner.hyperostoolbox.ui.ListRow
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.TileIcon
import com.yiner.hyperostoolbox.ui.Tone
import com.yiner.hyperostoolbox.ui.ToolboxPage
import com.yiner.hyperostoolbox.ui.ToolboxTheme

/** 保持常亮：只放这一件事的设置。时长、开关、剩余时间、加磁贴的提示。 */
class KeepAwakeActivity : ComponentActivity() {
    private val overlayOk = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        overlayOk.value = KeepAwake.canKeepAwake(this)
        setContent {
            ToolboxTheme {
                KeepAwakeScreen(
                    overlayOk = overlayOk.value,
                    onBack = { finish() },
                    onPermissions = { startActivity(Intent(this, PermissionsActivity::class.java)) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        overlayOk.value = KeepAwake.canKeepAwake(this)
    }
}

@Composable
internal fun KeepAwakeScreen(
    overlayOk: Boolean,
    onBack: () -> Unit,
    onPermissions: () -> Unit,
) {
    ToolboxPage(
        title = "保持常亮",
        onBack = onBack,
        subtitle = "让屏幕暂时不自动熄灭，到时间自动关闭。",
    ) {
        KeepAwakeSectionHost(needsPermission = !overlayOk)

        SectionTitle("权限")
        SectionCard {
            ListRow(
                title = "显示在其他应用上层",
                subtitle = "保持常亮需要它，只放一个看不见的 1 像素窗口，不会挡住任何内容",
                ok = overlayOk,
                value = if (overlayOk) "已允许" else "去授权",
                valueTone = if (overlayOk) Tone.Normal else Tone.Warn,
                onClick = onPermissions,
            )
        }

        SectionTitle("控制中心磁贴")
        SectionCard {
            ListRow(
                title = "添加「保持常亮」磁贴",
                subtitle = "从屏幕顶部下拉，点编辑（铅笔），找到「保持常亮」并拖上去。关着时点一下选时长，开着时点一下关闭，磁贴上会显示剩余时间。",
                icon = TileIcon,
                iconColor = GroupColors.assistant,
            )
        }
    }
}
