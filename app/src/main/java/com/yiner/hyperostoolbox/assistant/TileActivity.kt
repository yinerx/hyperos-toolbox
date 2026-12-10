package com.yiner.hyperostoolbox.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import com.yiner.hyperostoolbox.R
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.FootNote
import com.yiner.hyperostoolbox.ui.GroupColors
import com.yiner.hyperostoolbox.ui.ListRow
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.TileIcon
import com.yiner.hyperostoolbox.ui.ToolboxPage
import com.yiner.hyperostoolbox.ui.ToolboxTheme

/** 控制中心磁贴「长按电源」：只放磁贴自己的设置。轮换顺序在「长按电源键助理」里改。 */
class TileActivity : ComponentActivity() {
    private val order = mutableStateOf<List<String>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        order.value = loadOrder()
        setContent {
            ToolboxTheme {
                TileScreen(
                    order = order.value,
                    onBack = { finish() },
                    onOpenOrder = { startActivity(Intent(this, AssistantActivity::class.java)) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        order.value = loadOrder()
    }

    private fun loadOrder(): List<String> =
        runCatching { AssistantOrderStore.resolvedAvailability(this).filter { it.selectable }.map { it.assistant.displayName } }
            .getOrDefault(emptyList())
}

@Composable
internal fun TileScreen(
    order: List<String>,
    onBack: () -> Unit,
    onOpenOrder: () -> Unit,
) {
    ToolboxPage(
        title = "控制中心磁贴",
        onBack = onBack,
        subtitle = "「长按电源」磁贴：点一下，按保存的顺序切换到下一个助理。",
    ) {
        SectionTitle("长按电源")
        SectionCard {
            ListRow(
                title = "添加磁贴",
                subtitle = stringResource(R.string.tile_help),
                icon = TileIcon,
                iconColor = GroupColors.assistant,
            )
            CardDivider(indent = true)
            ListRow(
                title = "轮换顺序",
                subtitle = if (order.isEmpty()) "还没有可用的助理" else order.joinToString(" → "),
                value = "去调整",
                onClick = onOpenOrder,
            )
        }
        FootNote("没安装的助理会被自动跳过。磁贴切换助理需要 Shizuku，授权在「权限与服务」里。")
    }
}
