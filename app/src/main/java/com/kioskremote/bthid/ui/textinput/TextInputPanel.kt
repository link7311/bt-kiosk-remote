package com.kioskremote.bthid.ui.textinput

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kioskremote.bthid.R
import com.kioskremote.bthid.bluetooth.HidKeyCodes
import com.kioskremote.bthid.bluetooth.Key
import com.kioskremote.bthid.bluetooth.Mod
import com.kioskremote.bthid.bluetooth.RemoteInput
import com.kioskremote.bthid.ui.components.SodaKey
import com.kioskremote.bthid.ui.components.TextAction
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaDimens
import com.kioskremote.bthid.ui.theme.SodaShapes
import com.kioskremote.bthid.ui.theme.SodaType

/**
 * 英數模式：手機輸入法打的字即時送到電腦。
 *
 * 以「共同前綴」比對前後文字：刪掉的部分送 Backspace，新增的部分逐字送出。
 * 因電腦端游標永遠在尾端，這個做法即使在中間插入/修改也會得到正確結果。
 */
@Composable
fun TextInputPanel(input: RemoteInput, connected: Boolean) {
    val context = LocalContext.current
    var field by remember { mutableStateOf(TextFieldValue("")) }

    fun applyChange(newValue: TextFieldValue) {
        val old = field.text
        // 過濾無法用美式鍵盤打出的字元（例如中文、emoji）
        val filtered = newValue.text.filter { HidKeyCodes.isSupported(it) }
        if (filtered.length != newValue.text.length) {
            Toast.makeText(context, "已略過無法傳送的字元（請用英數符號）", Toast.LENGTH_SHORT).show()
        }
        val prefix = old.commonPrefixWith(filtered).length
        val deleted = old.length - prefix
        if (deleted > 0) input.backspace(deleted)
        val added = filtered.substring(prefix)
        if (added.isNotEmpty()) input.typeText(added)

        field = if (filtered.length == newValue.text.length) newValue
        else TextFieldValue(filtered, TextRange(filtered.length))
    }

    val c = Soda.colors
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val half = SodaDimens.keyGap / 2

    // 鍵帽的觸控範圍往外多半個鍵距，輸入框內縮同樣距離才會對齊
    Column {
        Row(
            modifier = Modifier
                .padding(horizontal = half)
                .heightIn(min = SodaDimens.minTouch)
                .background(c.surface, SodaShapes.key)
                .border(if (focused) 2.dp else 1.dp, if (focused) c.action else c.border, SodaShapes.key)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = field,
                onValueChange = ::applyChange,
                enabled = connected,
                singleLine = true,
                textStyle = SodaType.input.copy(color = c.textPrimary),
                cursorBrush = SolidColor(c.action),
                interactionSource = source,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = {
                    input.tap(Mod.NONE, Key.ENTER)
                    field = TextFieldValue("")
                }),
                modifier = Modifier.weight(1f).semantics { contentDescription = "輸入英數字即時傳送" },
                decorationBox = { inner ->
                    Box(Modifier.heightIn(min = SodaDimens.minTouch), contentAlignment = Alignment.CenterStart) {
                        if (field.text.isEmpty()) {
                            Text(
                                "輸入英數字即時傳送",
                                style = SodaType.input,
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            TextAction(
                "清空",
                { field = TextFieldValue("") },
                description = "清空手機欄位",
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Row(Modifier.padding(top = 9.dp - half)) {
            SodaKey(
                "Backspace",
                onClick = {
                    if (field.text.isNotEmpty()) {
                        val rest = field.text.dropLast(1)
                        applyChange(TextFieldValue(rest, TextRange(rest.length)))
                    } else {
                        input.tap(Mod.NONE, Key.BACKSPACE)
                    }
                },
                icon = R.drawable.ic_backspace,
                modifier = Modifier.weight(1f),
            )
            SodaKey(
                "Enter",
                onClick = {
                    input.tap(Mod.NONE, Key.ENTER)
                    field = TextFieldValue("")
                },
                icon = R.drawable.ic_enter,
                iconAtEnd = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
