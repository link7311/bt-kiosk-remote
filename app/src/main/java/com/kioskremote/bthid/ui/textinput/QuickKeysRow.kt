package com.kioskremote.bthid.ui.textinput

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.kioskremote.bthid.R
import com.kioskremote.bthid.bluetooth.Key
import com.kioskremote.bthid.bluetooth.Mod
import com.kioskremote.bthid.bluetooth.RemoteInput
import com.kioskremote.bthid.ui.components.SodaKey
import com.kioskremote.bthid.ui.components.TextAction
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaDimens
import com.kioskremote.bthid.ui.theme.SodaType

private class QuickKey(
    val label: String?,
    val modifiers: Int,
    val key: Int,
    @param:DrawableRes val icon: Int? = null,
    val description: String? = null,
)

private val keyRows = listOf(
    listOf(
        QuickKey("Esc", Mod.NONE, Key.ESC),
        QuickKey("Tab", Mod.NONE, Key.TAB),
        QuickKey(null, Mod.NONE, Key.UP, R.drawable.ic_arrow_up, "上方向鍵"),
        QuickKey("Win", Mod.WIN, Key.NONE),
    ),
    listOf(
        QuickKey("中 / 英", Mod.SHIFT, Key.NONE, description = "中英切換"),
        QuickKey(null, Mod.NONE, Key.LEFT, R.drawable.ic_arrow_left, "左方向鍵"),
        QuickKey(null, Mod.NONE, Key.DOWN, R.drawable.ic_arrow_down, "下方向鍵"),
        QuickKey(null, Mod.NONE, Key.RIGHT, R.drawable.ic_arrow_right, "右方向鍵"),
    ),
)

private val combos = listOf(
    QuickKey("Alt+F4", Mod.ALT, Key.f(4)),
    QuickKey("Ctrl+Shift+Q", Mod.CTRL or Mod.SHIFT, Key.letter('q')),
    QuickKey("Win+X", Mod.WIN, Key.letter('x')),
    QuickKey("Ctrl+Alt+Del", Mod.CTRL or Mod.ALT, Key.DELETE),
)

/** 四欄常用鍵，以及收納低頻功能的兩個文字入口。 */
@Composable
fun QuickKeys(input: RemoteInput) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showCombos by rememberSaveable { mutableStateOf(false) }

    Column {
        keyRows.forEach { row ->
            Row {
                row.forEach { k ->
                    SodaKey(
                        k.label,
                        onClick = { input.tap(k.modifiers, k.key) },
                        icon = k.icon,
                        description = k.description,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SodaDimens.keyGap / 2),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextAction("輸入說明", { showHelp = true })
            TextAction("更多組合鍵", { showCombos = true }, chevron = true)
        }
    }

    if (showHelp) InputHelpDialog { showHelp = false }
    if (showCombos) {
        AlertDialog(
            onDismissRequest = { showCombos = false },
            title = { Text("更多組合鍵", style = SodaType.status) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    combos.forEach { k ->
                        SodaKey(
                            k.label,
                            onClick = { input.tap(k.modifiers, k.key); showCombos = false },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCombos = false }) { Text("關閉") } },
        )
    }
}

@Composable
private fun InputHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("輸入說明", style = SodaType.status) },
        text = {
            Text(
                "• 打的英數字會即時送到電腦。\n" +
                    "• 電腦若停在注音「中」模式，請先按「中 / 英」切到英文。\n" +
                    "• 「清空」只清手機欄位，不會刪電腦上的字。\n" +
                    "• 電腦 CapsLock 開啟時，大小寫會自動校正。\n" +
                    "• 要打中文，請用「鍵盤」分頁。",
                modifier = Modifier.verticalScroll(rememberScrollState()),
                color = Soda.colors.textPrimary,
                style = SodaType.input.copy(lineHeight = SodaType.hint.lineHeight),
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } },
    )
}
