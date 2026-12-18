package com.kioskremote.bthid.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kioskremote.bthid.BuildConfig
import com.kioskremote.bthid.R
import com.kioskremote.bthid.bluetooth.HidStatus
import com.kioskremote.bthid.bluetooth.HidUiState
import com.kioskremote.bthid.bluetooth.HostInfo
import com.kioskremote.bthid.data.AppSettings
import com.kioskremote.bthid.data.UpdateStatus
import com.kioskremote.bthid.ui.components.PrimaryButton
import com.kioskremote.bthid.ui.components.SodaIcon
import com.kioskremote.bthid.ui.components.TextAction
import com.kioskremote.bthid.ui.theme.Soda
import com.kioskremote.bthid.ui.theme.SodaDimens
import com.kioskremote.bthid.ui.theme.SodaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 品牌列：字標＋設定，底色延伸到系統狀態列後面。 */
@Composable
fun BrandBar(settings: AppSettings, actions: MainActions, compact: Boolean) {
    var showSettings by remember { mutableStateOf(false) }
    val c = Soda.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.header)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .height(if (compact) SodaDimens.minTouch else SodaDimens.headerHeight)
            // 齒輪觸控範圍 48dp、圖示約 21dp，右側少留一點才能跟內容對齊
            .padding(start = SodaDimens.contentMargin, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Image(painterResource(R.drawable.ic_soda_wordmark), contentDescription = "Sweeet Soda Play", modifier = Modifier.width(182.dp))
        Box(
            modifier = Modifier
                .size(SodaDimens.minTouch)
                .clip(CircleShape)
                .clickable(role = Role.Button) { showSettings = true }
                .semantics { contentDescription = "設定" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(34.dp).background(c.headerIcon, CircleShape), contentAlignment = Alignment.Center) {
                SodaIcon(R.drawable.ic_settings, c.onHeader, 21)
            }
        }
    }
    if (showSettings) SettingsDialog(settings, actions) { showSettings = false }
}

/**
 * 連線區。黃色主按鈕永遠只有一顆；已連線時收起提示，把空間還給操作區。
 * @param compact 橫向高度有限時，所有動作排成一列。
 */
@Composable
fun ConnectionSection(state: HidUiState, actions: MainActions, compact: Boolean, modifier: Modifier = Modifier) {
    var showHosts by remember { mutableStateOf(false) }
    val c = Soda.colors
    val pickHost = { showHosts = true }

    val connected = state.status == HidStatus.CONNECTED
    val title = if (connected) state.host?.name.orEmpty().ifEmpty { "電腦" } else state.status.label
    val detail = when (state.status) {
        HidStatus.CONNECTED -> if (state.capsLock == true) "已連線・CapsLock 開啟" else "已連線"
        HidStatus.CONNECTING -> state.message ?: state.host?.name.orEmpty()
        HidStatus.READY -> state.message ?: "連線後即可控制電腦"
        else -> state.message.orEmpty()
    }

    val secondary: (@Composable () -> Unit)? = when (state.status) {
        HidStatus.READY, HidStatus.REGISTERING ->
            ({ TextAction("讓電腦搜尋到我", actions.makeDiscoverable, chevron = true) })
        HidStatus.CONNECTING -> ({ TextAction("選擇其他電腦", pickHost, chevron = true) })
        HidStatus.NO_PERMISSION -> ({ TextAction("開啟 App 設定", actions.openAppSettings, chevron = true) })
        else -> null
    }

    Column(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(title, style = SodaType.status, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotEmpty()) {
                    Text(
                        detail,
                        style = SodaType.caption,
                        color = if (state.messageIsError) c.error else c.textSecondary,
                        maxLines = if (compact) 2 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (compact) secondary?.invoke()
            when (state.status) {
                HidStatus.CONNECTED -> {
                    TextAction("切換", pickHost, description = "切換到其他電腦")
                    TextAction("中斷連線", actions.disconnect)
                }
                HidStatus.CONNECTING -> PrimaryButton("連線中…", {}, enabled = false)
                HidStatus.NO_PERMISSION -> PrimaryButton("授予藍牙權限", actions.requestPermissions)
                HidStatus.BLUETOOTH_OFF -> PrimaryButton("開啟藍牙", actions.enableBluetooth)
                HidStatus.STOPPED, HidStatus.ERROR, HidStatus.CHECKING ->
                    PrimaryButton("啟動藍牙鍵盤", actions.startService)
                HidStatus.UNSUPPORTED -> Unit
                HidStatus.READY, HidStatus.REGISTERING -> PrimaryButton("連線到電腦", pickHost)
            }
        }
        if (!compact) {
            if (secondary != null) secondary() else Spacer(Modifier.height(10.dp))
        }
    }

    if (showHosts) {
        HostPickerDialog(
            hosts = remember { actions.bondedHosts() },
            onPick = { actions.connect(it.address); showHosts = false },
            onDiscoverable = { showHosts = false; actions.makeDiscoverable() },
            onDismiss = { showHosts = false },
        )
    }
}

@Composable
private fun HostPickerDialog(
    hosts: List<HostInfo>,
    onPick: (HostInfo) -> Unit,
    onDiscoverable: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Soda.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("選擇要連線的電腦", style = SodaType.status) },
        text = {
            if (hosts.isEmpty()) {
                Text("手機還沒有配對過任何裝置。\n請先按「讓電腦搜尋到我」，再到電腦的「設定 → 藍牙與裝置 → 新增裝置」配對。")
            } else {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(hosts, key = { it.address }) { h ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { onPick(h) }
                                .padding(vertical = 12.dp),
                        ) {
                            Text(h.name, style = SodaType.tab, color = c.textPrimary)
                            Text(
                                (if (h.isComputer) "電腦・" else "") + h.address,
                                style = SodaType.caption,
                                color = c.textSecondary,
                            )
                        }
                        HorizontalDivider(color = c.border)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("關閉") } },
        dismissButton = { TextButton(onClick = onDiscoverable) { Text("讓電腦搜尋到我") } },
    )
}

@Composable
private fun InfoRow(label: String, value: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = SodaDimens.minTouch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), color = Soda.colors.textPrimary)
        value()
    }
}

@Composable
private fun SettingsDialog(settings: AppSettings, actions: MainActions, onDismiss: () -> Unit) {
    var sensitivity by remember { mutableFloatStateOf(settings.sensitivity) }
    var reverse by remember { mutableStateOf(settings.reverseScroll) }
    var attempt by remember { mutableIntStateOf(0) }
    var update by remember { mutableStateOf<UpdateStatus>(UpdateStatus.Checking) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(attempt) {
        update = UpdateStatus.Checking
        update = actions.checkUpdate()
    }
    val c = Soda.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設定", style = SodaType.status) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("觸控板靈敏度：${"%.1f".format(sensitivity)}", color = c.textPrimary)
                Slider(
                    value = sensitivity,
                    onValueChange = { sensitivity = it },
                    onValueChangeFinished = { actions.setSensitivity(sensitivity) },
                    valueRange = 0.3f..5f,
                    modifier = Modifier.semantics { contentDescription = "觸控板靈敏度" },
                )
                Row(
                    Modifier
                        .heightIn(min = SodaDimens.minTouch)
                        .toggleable(value = reverse, role = Role.Switch) { reverse = it; actions.setReverseScroll(it) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("反向捲動", color = c.textPrimary)
                        Text(
                            if (reverse) "手指往上 → 畫面往上（傳統滑鼠）" else "手指往上 → 畫面往下（手機式）",
                            style = SodaType.caption,
                        )
                    }
                    Switch(
                        checked = reverse,
                        onCheckedChange = null,
                    )
                }
                HorizontalDivider(color = c.border)
                Column {
                    InfoRow("更新版本") {
                        when (val u = update) {
                            UpdateStatus.Checking -> Text("檢查中…", style = SodaType.input, color = c.textSecondary)
                            UpdateStatus.UpToDate -> Text("無，已是最新版", style = SodaType.input, color = c.textSecondary)
                            UpdateStatus.Unavailable ->
                                TextAction("無法檢查，重試", { attempt++ }, description = "無法檢查更新，點一下重試")
                            is UpdateStatus.Available -> {
                                val percent = progress
                                if (percent != null) {
                                    Text("下載中 $percent%", style = SodaType.input, color = c.textSecondary)
                                } else {
                                    TextAction(
                                        "有，更新到 V${u.version}",
                                        {
                                            progress = 0
                                            scope.launch {
                                                failed = false
                                                try {
                                                    actions.installUpdate(u) { progress = it }
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (_: Exception) {
                                                    failed = true
                                                } finally {
                                                    progress = null
                                                }
                                            }
                                        },
                                        chevron = true,
                                        description = "有新版本 V${u.version}，點一下更新",
                                    )
                                }
                            }
                        }
                    }
                    if (failed) Text("下載失敗，請檢查網路後再試一次。", style = SodaType.caption, color = c.error)
                    InfoRow("目前版本") {
                        Text("V${BuildConfig.VERSION_NAME}", style = SodaType.input, color = c.textSecondary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}
