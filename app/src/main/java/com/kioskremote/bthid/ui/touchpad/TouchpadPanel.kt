package com.kioskremote.bthid.ui.touchpad

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kioskremote.bthid.R
import com.kioskremote.bthid.bluetooth.MouseButton
import com.kioskremote.bthid.bluetooth.RemoteInput
import com.kioskremote.bthid.ui.components.SodaIcon
import com.kioskremote.bthid.ui.components.holdGesture
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaDimens
import com.kioskremote.bthid.ui.theme.SodaShapes
import com.kioskremote.bthid.ui.theme.SodaType
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/** 每捲動一格滾輪需要的手指位移（dp）。 */
private const val SCROLL_STEP_DP = 16f
/** 點擊判定的最長按壓時間。 */
private const val TAP_MAX_MS = 280L

/**
 * 手勢區與左右鍵共用一個外框。
 * @param compact 滑鼠鍵列縮到 48dp 並省略附註，把高度留給手勢區。
 */
@Composable
fun TouchpadPanel(
    input: RemoteInput,
    sensitivity: Float,
    reverseScroll: Boolean,
    showButtons: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val c = Soda.colors
    Column(
        modifier
            .clip(SodaShapes.panel)
            .background(c.surface)
            .border(1.dp, c.border, SodaShapes.panel),
    ) {
        GestureArea(input, sensitivity, reverseScroll, Modifier.weight(1f).fillMaxWidth())
        if (showButtons) {
            HorizontalDivider(color = c.border)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MouseHoldButton("左鍵", "按住拖曳", MouseButton.LEFT, input, compact, Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(20.dp).background(c.border))
                MouseHoldButton("右鍵", null, MouseButton.RIGHT, input, compact, Modifier.weight(1f))
            }
        }
    }
}

/**
 * - 單指移動 → 滑鼠移動（含簡單加速度）
 * - 單指點一下 → 左鍵
 * - 雙指點一下 → 右鍵
 * - 雙指上下滑 → 滾輪
 */
@Composable
private fun GestureArea(input: RemoteInput, sensitivity: Float, reverseScroll: Boolean, modifier: Modifier) {
    val density = LocalDensity.current.density
    val hintHeight = 52.dp * LocalDensity.current.fontScale + 16.dp
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val sens by rememberUpdatedState(sensitivity)
    val reverse by rememberUpdatedState(reverseScroll)
    val c = Soda.colors

    BoxWithConstraints(
        modifier = modifier
            .drawBehind {
                // 點陣：間距 16、半徑 0.85
                val step = 16.dp.toPx()
                val radius = 0.85.dp.toPx()
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2
                    while (x < size.width) {
                        drawCircle(c.border, radius, Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
            .clearAndSetSemantics { contentDescription = "觸控板：單指移動、輕點左鍵，雙指捲動、輕點右鍵" }
            .pointerInput(input) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTime = down.uptimeMillis
                    var upTime = downTime
                    var maxPointers = 1
                    var travel = 0f
                    var moving = false
                    var accX = 0f
                    var accY = 0f
                    var scrollAcc = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        maxPointers = maxOf(maxPointers, pressed.size)

                        if (pressed.size == 1 && maxPointers == 1) {
                            // 單指：移動游標
                            val d = pressed[0].positionChange()
                            travel += d.getDistance()
                            if (!moving && travel > touchSlop) moving = true
                            if (moving) {
                                val dxDp = d.x / density
                                val dyDp = d.y / density
                                val speed = sqrt(dxDp * dxDp + dyDp * dyDp)
                                val gain = sens * (1f + min(speed / 12f, 2f))
                                accX += dxDp * gain
                                accY += dyDp * gain
                                val ix = accX.toInt()
                                val iy = accY.toInt()
                                if (ix != 0 || iy != 0) {
                                    input.moveMouse(ix, iy)
                                    accX -= ix
                                    accY -= iy
                                }
                            }
                        } else if (pressed.size >= 2) {
                            // 雙指：上下滑捲動
                            val dy = pressed.map { it.positionChange().y }.average().toFloat()
                            travel += abs(dy)
                            if (!moving && travel > touchSlop) moving = true
                            if (moving) {
                                scrollAcc += dy / density
                                val notches = (scrollAcc / SCROLL_STEP_DP).toInt()
                                if (notches != 0) {
                                    // 預設手機式：手指往上(dy<0) → 滾輪負值(往下捲)
                                    input.scroll(if (reverse) -notches else notches)
                                    scrollAcc -= notches * SCROLL_STEP_DP
                                }
                            }
                        }

                        event.changes.forEach { it.consume() }
                        if (event.changes.none { it.pressed }) {
                            upTime = event.changes.maxOf { it.uptimeMillis }
                            break
                        }
                    }

                    if (!moving && upTime - downTime <= TAP_MAX_MS) {
                        input.click(if (maxPointers >= 2) MouseButton.RIGHT else MouseButton.LEFT)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 高度不夠時先省略圖示，再省略說明
        val showIcon = maxHeight >= hintHeight + 52.dp
        if (maxHeight >= hintHeight) Column(
            Modifier.background(c.surface, RoundedCornerShape(30.dp)).padding(horizontal = 13.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showIcon) SodaIcon(R.drawable.ic_cursor, c.action, 42, Modifier.padding(bottom = 10.dp))
            Text(
                "單指移動・輕點左鍵\n雙指捲動・輕點右鍵",
                textAlign = TextAlign.Center,
                style = SodaType.hint,
                color = c.textSecondary,
            )
        }
    }
}

@Composable
private fun MouseHoldButton(
    label: String,
    note: String?,
    button: Int,
    input: RemoteInput,
    compact: Boolean,
    modifier: Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val c = Soda.colors
    Column(
        modifier = modifier
            .heightIn(min = if (compact) SodaDimens.minTouch else SodaDimens.mouseRowHeight)
            .background(if (pressed) c.pressed else c.surface)
            .holdGesture(
                onDown = { pressed = true; input.mouseDown(button) },
                onUp = { pressed = false; input.mouseUp(button) },
            )
            .clearAndSetSemantics {
                contentDescription = if (note != null) "滑鼠$label，$note" else "滑鼠$label"
                role = Role.Button
                onClick { input.click(button); true }
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = SodaType.tab, color = c.textPrimary)
        if (note != null && !compact) Text(note, modifier = Modifier.padding(top = 3.dp), style = SodaType.caption, color = c.textSecondary)
    }
}
