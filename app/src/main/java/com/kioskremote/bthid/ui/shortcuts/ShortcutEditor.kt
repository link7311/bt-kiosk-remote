package com.kioskremote.bthid.ui.shortcuts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kioskremote.bthid.bluetooth.Key
import com.kioskremote.bthid.data.model.KeyCatalog
import com.kioskremote.bthid.data.model.ShortcutButton
import com.kioskremote.bthid.data.model.ShortcutColors
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaDimens
import com.kioskremote.bthid.ui.theme.SodaShapes
import com.kioskremote.bthid.ui.theme.SodaType

/** 新增／編輯一顆按鈕。index < 0 表示新增。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShortcutEditor(
    initial: ShortcutButton,
    index: Int,
    count: Int,
    onSave: (ShortcutButton) -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var saved by rememberSaveable(stateSaver = ButtonSaver) { mutableStateOf(initial) }
    val draft = saved ?: initial
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onCancel)

    Column(modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onCancel) { Text("取消") }
            Text(
                if (index < 0) "新增按鈕" else "編輯按鈕",
                style = SodaType.tab,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Button(enabled = draft.isValid, shape = SodaShapes.button, onClick = { onSave(draft.copy(name = draft.name.trim())) }) { Text("儲存") }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SodaDimens.contentMargin, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("送出：${draft.comboLabel}", style = SodaType.status)
            OutlinedTextField(
                value = draft.name,
                onValueChange = { saved = draft.copy(name = it) },
                label = { Text("顯示名稱（留空就顯示按鍵）") },
                singleLine = true,
                shape = SodaShapes.key,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle("顏色")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                (ShortcutColors + draft.color).distinct().forEachIndexed { i, c ->
                    val selected = c == draft.color
                    val color = Color(c)
                    Box(
                        modifier = Modifier
                            .size(SodaDimens.minTouch)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                if (selected) 3.dp else 0.dp,
                                if (selected) Soda.colors.textPrimary else Color.Transparent,
                                CircleShape,
                            )
                            .selectable(selected = selected, onClick = { saved = draft.copy(color = c) })
                            .semantics { contentDescription = "顏色 ${i + 1}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Text("✓", color = contentColorOn(color))
                    }
                }
            }

            SectionTitle("搭配按住（可複選）")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyCatalog.modifiers.forEach { (label, bit) ->
                    FilterChip(
                        selected = draft.modifiers and bit != 0,
                        onClick = { saved = draft.copy(modifiers = draft.modifiers xor bit) },
                        label = { Text(label) },
                        colors = brandChipColors(),
                    )
                }
            }

            KeyCatalog.groups.forEach { (title, keys) ->
                SectionTitle(title)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    keys.forEach { k ->
                        val selected = draft.key == k.key
                        FilterChip(
                            selected = selected,
                            // 再點一次取消，可做成「只按 Win」這類按鈕
                            onClick = { saved = draft.copy(key = if (selected) Key.NONE else k.key) },
                            label = { Text(k.label) },
                            colors = brandChipColors(),
                        )
                    }
                }
            }

            if (index >= 0) {
                SectionTitle("位置與刪除")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(shape = SodaShapes.key, enabled = index > 0, onClick = { onMove(-1) }) { Text("往前移") }
                    OutlinedButton(shape = SodaShapes.key, enabled = index < count - 1, onClick = { onMove(1) }) { Text("往後移") }
                    OutlinedButton(shape = SodaShapes.key, onClick = { confirmDelete = true }) {
                        Text("刪除按鈕", color = Soda.colors.error)
                    }
                }
                Text("目前第 ${index + 1} 顆，共 $count 顆", style = SodaType.caption)
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog("確定刪除「${initial.displayName}」？", { confirmDelete = false }, onDelete)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = SodaType.link,
        color = Soda.colors.textSecondary,
        modifier = Modifier.padding(top = 8.dp),
    )
}
