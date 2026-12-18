package com.kioskremote.bthid.ui.touchpad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kioskremote.bthid.bluetooth.RemoteInput
import com.kioskremote.bthid.data.AppSettings
import com.kioskremote.bthid.ui.textinput.QuickKeys
import com.kioskremote.bthid.ui.textinput.TextInputPanel
import com.kioskremote.bthid.ui.theme.SodaDimens

/** 模式一：觸控板、英數輸入與常用鍵。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TouchpadMode(
    input: RemoteInput,
    settings: AppSettings,
    connected: Boolean,
    modifier: Modifier = Modifier,
) {
    // 手機輸入法開啟時先收起滑鼠鍵
    val imeVisible = WindowInsets.isImeVisible
    val panel = @Composable { m: Modifier ->
        TouchpadPanel(input, settings.sensitivity, settings.reverseScroll, showButtons = !imeVisible, modifier = m)
    }
    val controls = @Composable { m: Modifier ->
        Column(m) {
            TextInputPanel(input, connected)
            QuickKeys(input)
        }
    }
    // 鍵帽觸控範圍比外觀多半個鍵距，所以這一區的左右邊距扣掉它
    val keyMargin = SodaDimens.contentMargin - SodaDimens.keyGap / 2

    // 放大字體時說明文字變高，最小高度跟著增加
    val extraForFont = 90.dp * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)

    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= 560.dp) {
            // 橫向：左邊觸控板、右邊輸入與常用鍵
            Row(
                Modifier.fillMaxSize().padding(start = SodaDimens.contentMargin, end = keyMargin, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                panel(Modifier.weight(1f).fillMaxHeight())
                controls(Modifier.weight(1f).verticalScroll(rememberScrollState()))
            }
        } else {
            PanelAboveControls(
                viewport = maxHeight,
                minPanel = if (imeVisible) 130.dp else 218.dp + extraForFont,
                gap = 14.dp,
                modifier = Modifier.verticalScroll(rememberScrollState()),
                panel = { panel(Modifier.padding(horizontal = SodaDimens.contentMargin)) },
                controls = { controls(Modifier.padding(horizontal = keyMargin)) },
            )
        }
    }
}

/** 觸控板吃掉剩餘高度；空間不夠時維持最小高度，由外層捲動。 */
@Composable
private fun PanelAboveControls(
    viewport: Dp,
    minPanel: Dp,
    gap: Dp,
    modifier: Modifier,
    panel: @Composable () -> Unit,
    controls: @Composable () -> Unit,
) {
    Layout(contents = listOf(panel, controls), modifier = modifier) { (panelNodes, controlNodes), constraints ->
        val width = constraints.maxWidth
        val lower = controlNodes.first().measure(constraints.copy(minWidth = width, minHeight = 0))
        val panelHeight = (viewport.roundToPx() - gap.roundToPx() - lower.height).coerceAtLeast(minPanel.roundToPx())
        val upper = panelNodes.first().measure(
            constraints.copy(minWidth = width, minHeight = panelHeight, maxHeight = panelHeight),
        )
        layout(width, panelHeight + gap.roundToPx() + lower.height) {
            upper.place(0, 0)
            lower.place(0, panelHeight + gap.roundToPx())
        }
    }
}
