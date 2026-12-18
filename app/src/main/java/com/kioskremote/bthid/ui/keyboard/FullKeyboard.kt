package com.kioskremote.bthid.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.kioskremote.bthid.R
import com.kioskremote.bthid.bluetooth.KeySink
import com.kioskremote.bthid.bluetooth.Mod
import com.kioskremote.bthid.ui.components.SodaIcon
import com.kioskremote.bthid.ui.components.holdGesture
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaShapes

private val PAD_GAP = 8.dp
private val PAD_TARGET = 170.dp
private val PAD_MIN = 104.dp

/** 修飾鍵狀態：點一下＝套用到下一個鍵；按住＝同時按的鍵都套用。 */
private class ModifierState(private val sink: KeySink) {
    var latched by mutableIntStateOf(Mod.NONE)
        private set
    var held by mutableIntStateOf(Mod.NONE)
        private set
    private var usedWhileHeld = false

    val active: Int get() = latched or held

    /** 主鍵按下時取用目前的修飾鍵，一次性的隨即清掉。 */
    fun consume(): Int {
        val mods = active
        latched = Mod.NONE
        usedWhileHeld = true
        return mods
    }

    fun down(bit: Int) {
        if (held == Mod.NONE) usedWhileHeld = false
        held = held or bit
    }

    fun up(bit: Int) {
        held = held and bit.inv()
        if (!usedWhileHeld) toggle(bit)
    }

    fun toggle(bit: Int) {
        val wasLatched = latched and bit != 0
        latched = latched xor bit
        // 連點兩下 Win＝單按 Win（開始功能表）
        if (wasLatched && bit == Mod.WIN) sink.tap(Mod.WIN, 0)
    }
}

/**
 * @param touchpad 鍵盤上方的觸控板；高度放不下時（例如橫向手機）不顯示，鍵盤用滿整區。
 */
@Composable
fun FullKeyboard(
    sink: KeySink,
    capsLock: Boolean?,
    modifier: Modifier = Modifier,
    touchpad: (@Composable (Modifier) -> Unit)? = null,
) {
    val mods = remember(sink) { ModifierState(sink) }
    // 離開畫面時保證沒有鍵卡在按住狀態
    DisposableEffect(sink) { onDispose { sink.releaseAllKeys() } }

    Column(modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            val wide = maxWidth >= 560.dp
            val rows = if (wide) KeyboardLayout.landscape else KeyboardLayout.portrait
            // 先滿足觸控板的理想高度，再把列高限制在好按的範圍，剩下的都給觸控板
            val compactRow = ((maxHeight - PAD_GAP - PAD_TARGET) / rows.size).coerceIn(44.dp, 56.dp)
            val padHeight = maxHeight - PAD_GAP - compactRow * rows.size
            val showPad = touchpad != null && padHeight >= PAD_MIN
            val rowHeight = if (showPad) compactRow else (maxHeight / rows.size).coerceAtMost(68.dp)
            Column {
                if (showPad) {
                    // 左右內縮與鍵帽外緣對齊
                    touchpad(Modifier.fillMaxWidth().height(padHeight).padding(horizontal = 1.5.dp))
                    Spacer(Modifier.height(PAD_GAP))
                }
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth().height(rowHeight)) {
                        row.forEach { spec ->
                            KeyCap(spec, mods, sink, capsLock == true, rowHeight, Modifier.weight(spec.width))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCap(
    spec: KeySpec,
    mods: ModifierState,
    sink: KeySink,
    capsLock: Boolean,
    rowHeight: Dp,
    modifier: Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val highlighted = when (spec) {
        is ModifierKey -> mods.active and spec.bit != 0
        is FunctionKey -> capsLock && spec.label == "Caps"
        else -> false
    }

    val onDown by rememberUpdatedState {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (spec) {
            is CharKey -> sink.keyDown(mods.consume(), spec.key)
            is FunctionKey -> sink.keyDown(mods.consume(), spec.key)
            is ModifierKey -> mods.down(spec.bit)
            is ComboKey -> {
                mods.consume()
                sink.tap(spec.modifiers, spec.key)
            }
        }
    }
    val onUp by rememberUpdatedState {
        when (spec) {
            is CharKey -> sink.keyUp(spec.key)
            is FunctionKey -> sink.keyUp(spec.key)
            is ModifierKey -> mods.up(spec.bit)
            is ComboKey -> Unit
        }
    }

    val c = Soda.colors
    val background = if (highlighted) c.action else if (pressed) c.pressed else c.surface
    val content = if (highlighted) c.onAction else c.textPrimary

    Box(
        modifier = modifier
            .fillMaxHeight()
            // 觸控範圍涵蓋整格，按鍵之間不留死角
            .holdGesture(
                onDown = { pressed = true; onDown() },
                onUp = { pressed = false; onUp() },
            )
            .clearAndSetSemantics {
                contentDescription = SPOKEN[spec.label] ?: spec.label
                role = Role.Button
                selected = highlighted
                onClick {
                    if (spec is ModifierKey) mods.toggle(spec.bit) else { onDown(); onUp() }
                    true
                }
            }
            .padding(1.5.dp)
            .clip(SodaShapes.smallKey)
            .background(background)
            .border(1.dp, if (highlighted) c.action else c.border, SodaShapes.smallKey),
        contentAlignment = Alignment.Center,
    ) {
        KeyLabel(spec, shift = mods.active and Mod.SHIFT != 0, content, rowHeight)
    }
}

@Composable
private fun KeyLabel(spec: KeySpec, shift: Boolean, color: Color, rowHeight: Dp) {
    // 鍵帽大小固定，文字用 dp 換算，不受系統字型大小影響而被切掉
    val density = LocalDensity.current
    fun size(dp: Float) = with(density) { dp.dp.toSp() }

    if (spec !is CharKey) {
        val icon = ICONS[spec.label]
        if (icon != null) SodaIcon(icon, color, 20)
        else Text(spec.label, color = color, fontSize = size(12f), fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
        return
    }
    val main = if (shift) spec.shifted else spec.label
    val sub = spec.bopomofo ?: if (shift) spec.label else spec.shifted
    val subColor = Soda.colors.action
    val mainText = @Composable {
        Text(main, color = color, fontSize = size(16f), lineHeight = size(18f), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    val subText = @Composable {
        Text(sub, color = subColor, fontSize = size(if (sub in TONES) 22f else 14f), lineHeight = size(17f), fontWeight = FontWeight.Medium, maxLines = 1)
    }
    if (rowHeight < 44.dp) {
        // 橫向高度不足時左右並排
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) { mainText(); subText() }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { mainText(); subText() }
    }
}

/** 聲調符號本身很小，放大才看得清楚。 */
private val TONES = setOf("ˇ", "ˋ", "ˊ", "˙")
private val ICONS = mapOf(
    "⌫" to R.drawable.ic_backspace,
    "⏎" to R.drawable.ic_enter,
    "←" to R.drawable.ic_arrow_left,
    "↑" to R.drawable.ic_arrow_up,
    "↓" to R.drawable.ic_arrow_down,
    "→" to R.drawable.ic_arrow_right,
)
private val SPOKEN = mapOf(
    "⌫" to "Backspace", "⏎" to "Enter", "←" to "左方向鍵", "↑" to "上方向鍵", "↓" to "下方向鍵", "→" to "右方向鍵",
)
