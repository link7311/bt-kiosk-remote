package com.kioskremote.bthid.ui.shortcuts

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kioskremote.bthid.R
import com.kioskremote.bthid.bluetooth.RemoteInput
import com.kioskremote.bthid.data.ShortcutRepository
import com.kioskremote.bthid.data.model.ShortcutButton
import com.kioskremote.bthid.data.model.ShortcutColors
import com.kioskremote.bthid.data.model.ShortcutData
import com.kioskremote.bthid.data.model.ShortcutProfile
import com.kioskremote.bthid.ui.components.SodaIcon
import com.kioskremote.bthid.ui.components.TextAction
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaDimens
import com.kioskremote.bthid.ui.theme.SodaShapes
import com.kioskremote.bthid.ui.theme.SodaType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

private enum class ProfileDialog { ADD, RENAME, DELETE }

/** 編輯中的按鈕要能撐過旋轉螢幕，所以存成 JSON。 */
internal val ButtonSaver = Saver<ShortcutButton?, String>(
    save = { it?.let { b -> Json.encodeToString(ShortcutButton.serializer(), b) } ?: "" },
    restore = { if (it.isEmpty()) null else Json.decodeFromString(ShortcutButton.serializer(), it) },
)

/** 選取中的標籤。黃色保留給連線按鈕，這裡用綠色。 */
@Composable
internal fun brandChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = Soda.colors.action,
    selectedLabelColor = Soda.colors.onAction,
)

internal fun contentColorOn(background: Color): Color =
    if (background.luminance() > 0.4f) Color.Black else Color.White

@Composable
fun ShortcutsMode(
    input: RemoteInput,
    repository: ShortcutRepository,
    connected: Boolean,
    modifier: Modifier = Modifier,
) {
    // 讀完設定前不畫東西，避免先閃一下預設按鈕
    val loaded by repository.data.collectAsStateWithLifecycle(null)
    val data = loaded ?: return
    val scope = rememberCoroutineScope()
    val update: ((ShortcutData) -> ShortcutData) -> Unit = { change -> scope.launch { repository.update(change) } }

    var editing by rememberSaveable(stateSaver = ButtonSaver) { mutableStateOf(null) }

    val target = editing
    if (target != null) {
        val buttons = data.active.buttons
        ShortcutEditor(
            initial = target,
            index = buttons.indexOfFirst { it.id == target.id },
            count = buttons.size,
            onSave = { b -> update { it.saveButton(b) }; editing = null },
            onDelete = { update { it.deleteButton(target.id) }; editing = null },
            onMove = { offset -> update { it.moveButton(target.id, offset) } },
            onCancel = { editing = null },
            modifier = modifier,
        )
        return
    }

    Column(modifier.fillMaxSize()) {
        ProfileBar(data, update)
        ButtonGrid(
            buttons = data.active.buttons,
            connected = connected,
            onTap = { input.tap(it.modifiers, it.key) },
            onEdit = { editing = it },
            onAdd = { editing = ShortcutButton(color = ShortcutColors[data.active.buttons.size % ShortcutColors.size]) },
        )
    }
}

@Composable
private fun ProfileBar(data: ShortcutData, update: ((ShortcutData) -> ShortcutData) -> Unit) {
    var groupsOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<ProfileDialog?>(null) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = SodaDimens.contentMargin),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .heightIn(min = SodaDimens.minTouch)
                    .clip(SodaShapes.smallKey)
                    .clickable(role = Role.Button) { groupsOpen = true }
                    .semantics { contentDescription = "目前群組 ${data.active.name}，點一下切換" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    data.active.name,
                    style = SodaType.tab,
                    color = Soda.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                SodaIcon(R.drawable.ic_chevron_down, Soda.colors.textPrimary, 16)
            }
            DropdownMenu(expanded = groupsOpen, onDismissRequest = { groupsOpen = false }) {
                data.profiles.forEach { p ->
                    val on = p.id == data.active.id
                    DropdownMenuItem(
                        text = { Text(p.name, color = if (on) Soda.colors.action else Soda.colors.textPrimary) },
                        onClick = { groupsOpen = false; update { it.copy(activeId = p.id) } },
                        modifier = Modifier.semantics { selected = on },
                    )
                }
            }
        }
        Box {
            TextAction("管理", { menuOpen = true })
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                fun pick(action: () -> Unit) { menuOpen = false; action() }
                DropdownMenuItem(text = { Text("新增一組") }, onClick = { pick { dialog = ProfileDialog.ADD } })
                DropdownMenuItem(text = { Text("複製這組") }, onClick = { pick { update { it.duplicateActive() } } })
                DropdownMenuItem(text = { Text("重新命名") }, onClick = { pick { dialog = ProfileDialog.RENAME } })
                DropdownMenuItem(
                    text = { Text("刪除這組") },
                    enabled = data.profiles.size > 1,
                    onClick = { pick { dialog = ProfileDialog.DELETE } },
                )
            }
        }
    }

    val close = { dialog = null }
    when (dialog) {
        ProfileDialog.ADD -> NameDialog("新增一組按鈕", "", close) { name ->
            update { it.addProfile(ShortcutProfile(name = name)) }
        }
        ProfileDialog.RENAME -> NameDialog("重新命名", data.active.name, close) { name ->
            update { d -> d.updateActive { it.copy(name = name) } }
        }
        ProfileDialog.DELETE -> ConfirmDialog(
            text = "確定刪除「${data.active.name}」和裡面的 ${data.active.buttons.size} 顆按鈕？",
            onDismiss = close,
            onConfirm = { update { it.deleteActive() } },
        )
        null -> Unit
    }
}

@Composable
private fun ButtonGrid(
    buttons: List<ShortcutButton>,
    connected: Boolean,
    onTap: (ShortcutButton) -> Unit,
    onEdit: (ShortcutButton) -> Unit,
    onAdd: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = if (maxWidth >= 560.dp) GridCells.Adaptive(minSize = 156.dp) else GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SodaDimens.contentMargin,
                end = SodaDimens.contentMargin,
                bottom = SodaDimens.contentMargin,
            ),
            horizontalArrangement = Arrangement.spacedBy(SodaDimens.cardGap),
            verticalArrangement = Arrangement.spacedBy(SodaDimens.cardGap),
        ) {
            items(buttons, key = { it.id }) { b -> ShortcutCard(b, connected, { onTap(b) }, { onEdit(b) }) }
            item(key = "add") { AddCard(onAdd) }
        }
    }
}

@Composable
private fun AddCard(onAdd: () -> Unit) {
    val c = Soda.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SodaDimens.cardHeight)
            .clip(SodaShapes.card)
            .clickable(role = Role.Button, onClick = onAdd)
            .drawBehind {
                val w = 1.5.dp.toPx()
                drawRoundRect(
                    c.dashedBorder,
                    topLeft = Offset(w / 2, w / 2),
                    size = Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius(17.dp.toPx() - w / 2),
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            },
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SodaIcon(R.drawable.ic_add, c.action, 24)
        Text("新增按鈕", style = SodaType.key, color = c.action)
    }
}

/** 白色鍵帽：左上彩色短條、左下鍵名。長按編輯。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutCard(button: ShortcutButton, connected: Boolean, onTap: () -> Unit, onLongPress: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val c = Soda.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SodaDimens.cardHeight)
            .clip(SodaShapes.card)
            .background(if (pressed) c.pressed else c.surface)
            .border(if (focused) 2.dp else 1.dp, if (focused) c.action else c.border, SodaShapes.card)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onLongClickLabel = "編輯",
                onLongClick = onLongPress,
                onClick = {
                    if (connected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTap()
                    } else {
                        Toast.makeText(context, "尚未連線到電腦", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier
                .size(width = 29.dp, height = 6.dp)
                .background(Color(button.color), CircleShape)
                // 墨黑色條在深色模式也看得到
                .border(0.5.dp, c.border, CircleShape),
        )
        Column {
            BasicText(
                button.displayName,
                style = SodaType.shortcut.copy(color = c.textPrimary),
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = SodaType.shortcut.fontSize),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (button.displayName != button.comboLabel) {
                Text(
                    button.comboLabel,
                    style = SodaType.caption,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text("名稱") }, singleLine = true)
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name.trim()); onDismiss() }) { Text("確定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
internal fun ConfirmDialog(text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text("刪除") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
