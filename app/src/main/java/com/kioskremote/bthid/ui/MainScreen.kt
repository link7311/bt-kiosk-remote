package com.kioskremote.bthid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kioskremote.bthid.bluetooth.HidStatus
import com.kioskremote.bthid.bluetooth.HidUiState
import com.kioskremote.bthid.bluetooth.HostInfo
import com.kioskremote.bthid.bluetooth.RemoteInput
import com.kioskremote.bthid.data.AppSettings
import com.kioskremote.bthid.data.ShortcutRepository
import com.kioskremote.bthid.data.UpdateStatus
import com.kioskremote.bthid.ui.keyboard.FullKeyboard
import com.kioskremote.bthid.ui.shortcuts.ShortcutsMode
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaDimens
import com.kioskremote.bthid.ui.theme.SodaShapes
import com.kioskremote.bthid.ui.theme.SodaType
import com.kioskremote.bthid.ui.touchpad.TouchpadMode
import com.kioskremote.bthid.ui.touchpad.TouchpadPanel

/** 畫面需要呼叫 Activity 處理的動作。 */
class MainActions(
    val requestPermissions: () -> Unit,
    val openAppSettings: () -> Unit,
    val enableBluetooth: () -> Unit,
    val startService: () -> Unit,
    val makeDiscoverable: () -> Unit,
    val connect: (String) -> Unit,
    val disconnect: () -> Unit,
    val bondedHosts: () -> List<HostInfo>,
    val setSensitivity: (Float) -> Unit,
    val setReverseScroll: (Boolean) -> Unit,
    val checkUpdate: suspend () -> UpdateStatus,
    val installUpdate: suspend (UpdateStatus.Available, onProgress: (Int) -> Unit) -> Unit,
)

enum class AppMode(val label: String) {
    TOUCHPAD("觸控板"),
    KEYBOARD("鍵盤"),
    SHORTCUTS("快捷"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    state: HidUiState,
    settings: AppSettings,
    input: RemoteInput,
    shortcuts: ShortcutRepository,
    actions: MainActions,
) {
    var mode by rememberSaveable { mutableStateOf(AppMode.TOUCHPAD) }
    val connected = state.status == HidStatus.CONNECTED
    val supported = state.status != HidStatus.UNSUPPORTED
    // 橫向手機：高度有限，連線區與分頁併成一列
    val compact = with(LocalDensity.current) {
        val size = LocalWindowInfo.current.containerSize
        size.height.toDp() < 480.dp && size.width.toDp() >= 600.dp
    }
    // 手機輸入法開啟時，把空間留給編輯欄
    val imeVisible = WindowInsets.isImeVisible
    val margin = Modifier.padding(horizontal = SodaDimens.contentMargin)

    Surface(modifier = Modifier.fillMaxSize(), color = Soda.colors.background, contentColor = Soda.colors.textPrimary) {
        Column(Modifier.fillMaxSize()) {
            BrandBar(settings, actions, compact)
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
            ) {
                if (compact) {
                    Row(
                        margin,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (supported) ModeTabs(mode, { mode = it }, Modifier.weight(0.8f))
                        ConnectionSection(state, actions, compact = true, modifier = Modifier.weight(1.2f))
                    }
                } else {
                    if (!imeVisible) {
                        Spacer(Modifier.height(SodaDimens.contentMargin))
                        ConnectionSection(state, actions, compact = false, modifier = margin)
                    }
                    if (supported) ModeTabs(mode, { mode = it }, margin)
                }
                if (!supported) {
                    UnsupportedCard(margin)
                    return@Column
                }
                val gap = when {
                    // 快捷頁第一列是 48dp 觸控高度的文字，本身已含上方留白
                    mode == AppMode.SHORTCUTS -> 4.dp
                    compact || imeVisible -> 8.dp
                    else -> 16.dp
                }
                Spacer(Modifier.height(gap))

                val content = Modifier.weight(1f).fillMaxWidth()
                when (mode) {
                    AppMode.TOUCHPAD -> TouchpadMode(input, settings, connected, content)
                    AppMode.KEYBOARD -> FullKeyboard(input, state.capsLock, content) { m ->
                        TouchpadPanel(
                            input,
                            settings.sensitivity,
                            settings.reverseScroll,
                            showButtons = true,
                            modifier = m,
                            compact = true,
                        )
                    }
                    AppMode.SHORTCUTS -> ShortcutsMode(input, shortcuts, connected, content)
                }
            }
        }
    }
}

@Composable
private fun ModeTabs(selected: AppMode, onSelect: (AppMode) -> Unit, modifier: Modifier = Modifier) {
    val c = Soda.colors
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                val line = 1.dp.toPx()
                drawRect(c.border, Offset(0f, size.height - line), Size(size.width, line))
            },
    ) {
        AppMode.entries.forEach { m ->
            val on = m == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SodaDimens.minTouch)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(m) })
                    .drawBehind {
                        val line = 3.dp.toPx()
                        if (on) drawRect(c.action, Offset(0f, size.height - line), Size(size.width, line))
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(m.label, style = SodaType.tab, color = if (on) c.action else c.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun UnsupportedCard(modifier: Modifier) {
    val c = Soda.colors
    Column(
        modifier
            .fillMaxWidth()
            .background(c.surface, SodaShapes.card)
            .border(1.dp, c.border, SodaShapes.card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("這支手機無法當成藍牙鍵盤滑鼠", style = SodaType.tab, color = c.textPrimary)
        Text(
            "這是手機系統（ROM）的限制，App 無法繞過。請改用其他手機（例如 Pixel、多數 Samsung 機種）。",
            style = SodaType.input,
            color = c.textSecondary,
        )
    }
}
