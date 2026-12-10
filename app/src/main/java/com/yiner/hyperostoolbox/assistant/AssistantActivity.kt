package com.yiner.hyperostoolbox.assistant

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.vector.DefaultFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import rikka.shizuku.Shizuku
import com.yiner.hyperostoolbox.R
import com.yiner.hyperostoolbox.ui.ToolboxTheme
import com.yiner.hyperostoolbox.ui.CardDivider
import com.yiner.hyperostoolbox.ui.FootNote
import com.yiner.hyperostoolbox.ui.GlassButton
import com.yiner.hyperostoolbox.ui.GroupColors
import com.yiner.hyperostoolbox.ui.ListRow
import com.yiner.hyperostoolbox.ui.NoteText
import com.yiner.hyperostoolbox.ui.PowerIcon
import com.yiner.hyperostoolbox.ui.SectionCard
import com.yiner.hyperostoolbox.ui.SectionTitle
import com.yiner.hyperostoolbox.ui.TileIcon
import com.yiner.hyperostoolbox.ui.Tone
import com.yiner.hyperostoolbox.ui.Toolbox
import com.yiner.hyperostoolbox.ui.ToolboxPage
import com.yiner.hyperostoolbox.permissions.PermissionsActivity
import android.content.Intent
import com.yiner.hyperostoolbox.ui.BackIcon
import androidx.compose.material3.IconButton
import kotlin.math.roundToInt

class AssistantActivity : ComponentActivity() {

    private val ui = mutableStateOf(AssistantUiState())

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { refresh() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        ui.value = buildState()
        setContent {
            ToolboxTheme {
                val state = ui.value
                AppScreen(
                    state = state,
                    onMove = { from, to -> moveDraft(from, to) },
                    onSave = { saveOrder() },
                    onRestore = { restoreOrder() },
                    onPermissions = { startActivity(Intent(this, PermissionsActivity::class.java)) },
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Shizuku.addBinderReceivedListener(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onStop() {
        super.onStop()
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
    }

    private fun buildState(draft: List<AssistantAvailability>? = null, message: String? = null, error: Boolean = false): AssistantUiState {
        val saved = AssistantOrderStore.resolvedAvailability(this)
        return AssistantUiState(
            current = AssistantController.readCurrent(this),
            draft = draft ?: saved,
            savedIds = AssistantOrderStore.resolved(this).map { it.id },
            shizukuRunning = ShizukuShell.isRunning(),
            shizukuGranted = ShizukuShell.hasPermission(),
            hasWrite = AssistantController.hasDirectWritePermission(this),
            busy = false,
            message = message,
            messageIsError = error,
        )
    }

    private fun refresh() {
        val previous = ui.value
        val fresh = buildState()
        ui.value = if (previous.dirty) {
            val byId = fresh.draft.associateBy { it.assistant.id }
            val kept = previous.draft.mapNotNull { byId[it.assistant.id] }
            val added = fresh.draft.filter { avail -> kept.none { it.assistant.id == avail.assistant.id } }
            fresh.copy(draft = kept + added, message = previous.message, messageIsError = previous.messageIsError)
        } else {
            fresh
        }
    }

    private fun moveDraft(from: Int, to: Int) {
        val list = ui.value.draft.toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return
        val item = list.removeAt(from)
        list.add(to, item)
        ui.value = ui.value.copy(draft = list, message = null)
    }

    private fun restoreOrder() {
        ui.value = buildState(message = "已还原为上次保存的顺序")
    }

    private fun saveOrder() {
        val draft = ui.value.draft
        AssistantOrderStore.save(this, draft.map { it.assistant.id })
        val top = draft.firstOrNull { it.selectable }?.assistant
        val current = AssistantController.readCurrent(this).assistant
        if (top == null || top == current) {
            ui.value = buildState(message = "轮换顺序已保存")
            toast("轮换顺序已保存")
            return
        }
        ui.value = buildState().copy(
            busy = true,
            message = "正在切换为 ${top.displayName}…",
            messageIsError = false,
        )
        AssistantController.switchToAsync(this, top) { result ->
            when (result) {
                is SwitchResult.Success -> {
                    toast("已保存，并切换为 ${result.assistant.displayName}")
                    ui.value = buildState(message = "已保存，当前为 ${result.assistant.displayName}")
                }
                is SwitchResult.Failure -> {
                    toast("顺序已保存，但切换失败：${result.message}")
                    ui.value = buildState(
                        message = "顺序已保存，但未能切换为 ${top.displayName}：${result.message}",
                        error = true,
                    )
                }
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

data class AssistantUiState(
    val current: CurrentState = CurrentState(null, null, null, "unknown"),
    val draft: List<AssistantAvailability> = emptyList(),
    val savedIds: List<String> = emptyList(),
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val hasWrite: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val messageIsError: Boolean = false,
) {
    val dirty: Boolean
        get() = draft.map { it.assistant.id } != savedIds
}


@Composable
internal fun AppScreen(
    state: AssistantUiState,
    onMove: (Int, Int) -> Unit,
    onSave: () -> Unit,
    onRestore: () -> Unit,
    onPermissions: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Toolbox.colors
    val currentName = state.current.assistant?.displayName ?: stringResource(R.string.current_unknown)
    val hint = when {
        state.current.assistant != null -> null
        else -> "还读不到当前助理，授权 Shizuku 后会自动刷新"
    }
    val writeText = if (state.hasWrite) {
        "系统写入权限已授予，但仍改不了这个小米设置，切换仍需 Shizuku。重启后请重新激活 Shizuku。"
    } else {
        "切换助理需要 Shizuku。重启后请重新激活 Shizuku。"
    }

    ToolboxPage(
        title = "助理与快捷",
        onBack = onBack,
        subtitle = hint,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                if (state.dirty) {
                    Text(
                        text = "顺序尚未保存，磁贴仍会按上次保存的顺序轮换。",
                        color = c.sub,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassButton("还原", onRestore, Modifier.weight(1f), enabled = state.dirty && !state.busy, height = 48.dp)
                    GlassButton(
                        if (state.dirty) "保存" else "已保存",
                        onSave,
                        Modifier.weight(1f),
                        tinted = true,
                        enabled = state.dirty && !state.busy,
                        height = 48.dp,
                    )
                }
            }
        },
    ) {
        SectionTitle("长按电源键")
        SectionCard {
            ListRow(
                title = "当前助理",
                icon = PowerIcon,
                iconColor = GroupColors.assistant,
                value = currentName,
            )
            CardDivider(indent = true)
            ListRow(
                title = "Shizuku",
                subtitle = writeText,
                ok = state.shizukuRunning && state.shizukuGranted,
                value = when {
                    !state.shizukuRunning -> "未运行"
                    !state.shizukuGranted -> "未授权"
                    else -> "已授权"
                },
                valueTone = if (state.shizukuRunning && state.shizukuGranted) Tone.Normal else Tone.Warn,
                onClick = onPermissions,
            )
        }

        if (!state.message.isNullOrBlank()) NoteText(state.message, error = state.messageIsError)

        SectionTitle("轮换顺序")
        SectionCard {
            if (state.draft.isEmpty()) {
                Text(
                    text = "没有检测到可用的助理应用",
                    color = c.text,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                ReorderableAssistantList(
                    items = state.draft,
                    enabled = !state.busy,
                    onMove = onMove,
                )
            }
        }
        FootNote("按住右侧手柄拖动，把更优先的助理放到最上面。点保存后，会立刻切到最上面的助理，控制中心磁贴也会按这个顺序轮换。不想改的话，点还原即可。")

        SectionTitle("控制中心磁贴")
        SectionCard {
            ListRow(
                title = "长按电源",
                subtitle = stringResource(R.string.tile_help),
                icon = TileIcon,
                iconColor = GroupColors.assistant,
            )
        }
    }
}

@Composable
private fun ReorderableAssistantList(
    items: List<AssistantAvailability>,
    enabled: Boolean,
    onMove: (Int, Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val itemHeight = 64.dp
    val itemHeightPx = with(LocalDensity.current) { itemHeight.toPx() }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    Column {
        items.forEachIndexed { index, availability ->
            val dragging = draggingIndex == index
            val elevation by animateDpAsState(if (dragging) 6.dp else 0.dp, label = "elev")
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .zIndex(if (dragging) 1f else 0f)
                    .offset { IntOffset(0, if (dragging) dragOffset.roundToInt() else 0) }
                    .shadow(elevation, RoundedCornerShape(16.dp), clip = false)
                    .background(
                        if (dragging) Toolbox.colors.card
                        else Color.Transparent,
                    ),
            ) {
                if (index != 0 && !dragging) {
                    HorizontalDivider(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(start = 60.dp, end = 14.dp),
                        thickness = 0.8.dp,
                        color = Toolbox.colors.line,
                    )
                }
                val indexState = rememberUpdatedState(index)
                val lastIndexState = rememberUpdatedState(items.lastIndex)
                val onMoveState = rememberUpdatedState(onMove)
                AssistantRow(
                    index = index,
                    availability = availability,
                    handleModifier = Modifier.pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        detectDragGestures(
                            onDragStart = {
                                draggingIndex = indexState.value
                                dragOffset = 0f
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = {
                                draggingIndex = -1
                                dragOffset = 0f
                            },
                            onDragCancel = {
                                draggingIndex = -1
                                dragOffset = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                val from = draggingIndex
                                if (from < 0) return@detectDragGestures
                                dragOffset += amount.y
                                val shift = (dragOffset / itemHeightPx).roundToInt()
                                val to = (from + shift).coerceIn(0, lastIndexState.value)
                                if (to != from) {
                                    onMoveState.value(from, to)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draggingIndex = to
                                    dragOffset -= (to - from) * itemHeightPx
                                }
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun AssistantRow(
    index: Int,
    availability: AssistantAvailability,
    handleModifier: Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InstalledAppIcon(
            packageName = availability.assistant.packageName,
            index = index + 1,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = availability.assistant.displayName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = handleModifier
                .size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = DragHandleIcon,
                contentDescription = "拖动调整顺序",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InstalledAppIcon(packageName: String, index: Int) {
    val context = LocalContext.current
    val bitmap = remember(packageName) {
        try {
            context.packageManager.getApplicationIcon(packageName)
                .toBitmap()
                .asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
    Box(modifier = Modifier.size(40.dp)) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp)),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$index",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

private val DragHandleIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DragHandle",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            stroke = null,
            strokeLineWidth = 1f,
            pathFillType = DefaultFillType,
        ) {
            moveTo(4f, 9f)
            horizontalLineTo(20f)
            verticalLineTo(11f)
            horizontalLineTo(4f)
            close()
            moveTo(4f, 13f)
            horizontalLineTo(20f)
            verticalLineTo(15f)
            horizontalLineTo(4f)
            close()
        }
    }.build()
}
