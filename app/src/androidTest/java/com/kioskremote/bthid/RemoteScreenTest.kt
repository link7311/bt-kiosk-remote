package com.kioskremote.bthid

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.kioskremote.bthid.bluetooth.HidStatus
import com.kioskremote.bthid.bluetooth.HidUiState
import com.kioskremote.bthid.bluetooth.HostInfo
import com.kioskremote.bthid.bluetooth.Key
import com.kioskremote.bthid.bluetooth.Mod
import com.kioskremote.bthid.bluetooth.RemoteInput
import com.kioskremote.bthid.data.AppSettings
import com.kioskremote.bthid.data.UpdateStatus
import com.kioskremote.bthid.ui.MainActions
import com.kioskremote.bthid.ui.MainScreen
import com.kioskremote.bthid.ui.theme.KioskRemoteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/** 以模擬接收端取代藍牙，核對整個畫面送出的操作。 */
class RemoteScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val log = mutableListOf<String>()
    private val called = mutableListOf<String>()
    private val input = object : RemoteInput {
        override fun keyDown(modifiers: Int, key: Int) { log += "D$modifiers:$key" }
        override fun keyUp(key: Int) { log += "U$key" }
        override fun tap(modifiers: Int, key: Int) { log += "T$modifiers:$key" }
        override fun releaseAllKeys() { log += "R" }
        override fun moveMouse(dx: Int, dy: Int) { log += "move" }
        override fun scroll(notches: Int) { log += "scroll" }
        override fun click(button: Int) { log += "click$button" }
        override fun mouseDown(button: Int) { log += "down$button" }
        override fun mouseUp(button: Int) { log += "up$button" }
        override fun backspace(count: Int) { log += "back$count" }
        override fun typeText(text: String): Int { log += "type:$text"; return 0 }
    }
    private var update: UpdateStatus = UpdateStatus.Unavailable
    private var state by mutableStateOf(HidUiState(HidStatus.CONNECTED, HostInfo("KIOSK-01", "00:00")))

    @Before fun show() {
        val actions = MainActions(
            requestPermissions = { called += "permission" }, openAppSettings = { called += "settings" },
            enableBluetooth = { called += "bluetooth" }, startService = { called += "start" },
            makeDiscoverable = { called += "discoverable" }, connect = { called += "connect $it" },
            disconnect = { called += "disconnect" }, bondedHosts = { listOf(HostInfo("KIOSK-02", "00:02")) },
            setSensitivity = {}, setReverseScroll = { called += "reverse $it" },
            checkUpdate = { update }, installUpdate = { u, onProgress ->
                called += "install ${u.version}"; onProgress(40)
                if (called.size == 1) throw java.io.IOException("offline")
            },
        )
        rule.runOnUiThread {
            val app = rule.activity.application as KioskRemoteApp
            rule.activity.setContent {
                KioskRemoteTheme { MainScreen(state, AppSettings(), input, app.shortcuts, actions) }
            }
        }
        rule.waitForIdle()
        log.clear()
    }

    private fun pad() = rule.onNodeWithContentDescription("觸控板：", substring = true)
    private fun key(name: String) = rule.onNodeWithContentDescription(name)
    private fun switchTo(s: HidUiState) { state = s; rule.waitForIdle() }

    private fun shot(name: String) {
        rule.waitForIdle()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(rule.activity.getExternalFilesDir(null), "$name.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun oneFingerTapIsSingleLeftClick() {
        pad().performTouchInput { down(center); advanceEventTime(50); up() }
        assertEquals(listOf("click1"), log)
    }

    @Test fun twoFingerTapIsSingleRightClick() {
        pad().performTouchInput {
            down(0, center); down(1, center + Offset(80f, 0f)); advanceEventTime(50); up(0); up(1)
        }
        assertEquals(listOf("click2"), log)
    }

    @Test fun moveAndScrollDoNotClick() {
        pad().performTouchInput { down(center); repeat(8) { moveBy(Offset(15f, 5f)) }; up() }
        assertEquals(setOf("move"), log.toSet())
        log.clear()
        pad().performTouchInput {
            down(0, center); down(1, center + Offset(80f, 0f))
            repeat(8) { updatePointerBy(0, Offset(0f, 25f)); updatePointerBy(1, Offset(0f, 25f)); move() }
            up(0); up(1)
        }
        assertEquals(setOf("scroll"), log.toSet())
    }

    @Test fun leftButtonHoldsAndAlwaysReleases() {
        val left = key("滑鼠左鍵，按住拖曳")
        left.performTouchInput { down(center); advanceEventTime(900); moveBy(Offset(5f, 60f)) }
        assertEquals(listOf("down1"), log)
        left.performTouchInput { up() }
        assertEquals(listOf("down1", "up1"), log)
        log.clear()
        left.performTouchInput { down(center); cancel() }
        rule.waitForIdle()
        assertEquals(listOf("down1", "up1"), log)
    }

    @Test fun mouseButtonReleasedWhenPanelDisappearsWhileHeld() {
        key("滑鼠左鍵，按住拖曳").performTouchInput { down(center) }
        switchTo(HidUiState(HidStatus.UNSUPPORTED))
        assertEquals(listOf("down1", "up1"), log)
    }

    @Test fun keyboardPageHasWorkingTouchpad() {
        rule.onNodeWithText("鍵盤").performClick()
        rule.waitForIdle()
        log.clear()
        pad().performTouchInput { down(center); advanceEventTime(50); up() }
        assertEquals(listOf("click1"), log)
        log.clear()
        pad().performTouchInput { down(center); repeat(8) { moveBy(Offset(10f, 3f)) }; up() }
        assertEquals(setOf("move"), log.toSet())
        log.clear()
        // 一指按住左鍵、另一指在觸控板移動 → 拖曳
        val left = key("滑鼠左鍵，按住拖曳")
        left.performTouchInput { down(0, center) }
        pad().performTouchInput { down(1, center); repeat(8) { moveBy(1, Offset(10f, 3f)) }; up(1) }
        left.performTouchInput { up(0) }
        assertEquals("down1", log.first())
        assertEquals("up1", log.last())
        assertEquals(setOf("move"), log.drop(1).dropLast(1).toSet())
        log.clear()
        key("a").performTouchInput { down(center); up() }
        assertEquals(listOf("D0:${Key.letter('a')}", "U${Key.letter('a')}"), log)
    }

    @Test fun reverseScrollTogglesFromAnywhereInTheRow() {
        key("設定").performClick()
        rule.onNodeWithText("反向捲動").performClick()
        rule.onNodeWithText("傳統滑鼠", substring = true).assertExists()
        rule.onNodeWithText("反向捲動").performClick()
        assertEquals(listOf("reverse true", "reverse false"), called)
    }

    @Test fun settingsShowVersionAndUpdate() {
        key("設定").performClick()
        rule.onNodeWithText("V${BuildConfig.VERSION_NAME}").performScrollTo().assertIsDisplayed()
        shot("update-failed")
        update = UpdateStatus.Available("9.0.0", "https://example.com/app.apk")
        key("無法檢查更新，點一下重試").performClick()
        shot("update-available")
        key("有新版本 V9.0.0，點一下更新").performClick()
        rule.onNodeWithText("下載失敗", substring = true).assertExists()
        key("有新版本 V9.0.0，點一下更新").performClick()
        rule.onNodeWithText("下載失敗", substring = true).assertDoesNotExist()
        assertEquals(listOf("install 9.0.0", "install 9.0.0"), called)
        rule.onNodeWithText("完成").performClick()
        update = UpdateStatus.UpToDate
        key("設定").performClick()
        rule.onNodeWithText("無，已是最新版").assertExists()
    }

    @Test fun typingSendsTextAndClearSendsNothing() {
        rule.onNode(hasSetTextAction()).performTextInput("Ab1!")
        assertEquals(listOf("type:Ab1!"), log)
        // 手機輸入法開啟時，編輯欄仍要看得到
        rule.onNode(hasSetTextAction()).performClick()
        Thread.sleep(2_000)
        shot("ime")
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
        key("清空手機欄位").performClick()
        assertEquals(listOf("type:Ab1!"), log)
    }

    @Test fun quickKeysSendExpectedStrokes() {
        listOf("上方向鍵", "左方向鍵", "下方向鍵", "右方向鍵", "中英切換").forEach { key(it).performScrollTo().performClick() }
        listOf("Esc", "Tab", "Win", "Enter", "Backspace").forEach { rule.onNodeWithText(it).performScrollTo().performClick() }
        val plain = { k: Int -> "T0:$k" }
        assertEquals(
            listOf(
                plain(Key.UP), plain(Key.LEFT), plain(Key.DOWN), plain(Key.RIGHT), "T${Mod.SHIFT}:0",
                plain(Key.ESC), plain(Key.TAB), "T${Mod.WIN}:0", plain(Key.ENTER), plain(Key.BACKSPACE),
            ),
            log,
        )
    }

    @Test fun comboListSendsOnlyWhenPicked() {
        mapOf(
            "Alt+F4" to "T${Mod.ALT}:${Key.f(4)}",
            "Ctrl+Shift+Q" to "T${Mod.CTRL or Mod.SHIFT}:${Key.letter('q')}",
            "Win+X" to "T${Mod.WIN}:${Key.letter('x')}",
            "Ctrl+Alt+Del" to "T${Mod.CTRL or Mod.ALT}:${Key.DELETE}",
        ).forEach { (label, stroke) ->
            log.clear()
            rule.onNodeWithText("更多組合鍵").performScrollTo().performClick()
            assertTrue(log.isEmpty())
            rule.onNodeWithText(label).performScrollTo().performClick()
            assertEquals(listOf(stroke), log)
        }
    }

    @Test fun shortcutsOnlySendWhenConnected() {
        rule.onNodeWithText("快捷").performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText("F2").assertExists() }.isSuccess }
        rule.onNodeWithText("F2").performClick()
        assertEquals(listOf("T0:${Key.f(2)}"), log)
        log.clear()
        switchTo(HidUiState(HidStatus.READY))
        rule.onNodeWithText("F2").performClick()
        assertTrue(log.isEmpty())
    }

    @Test fun connectionActionsFollowStatus() {
        shot("connected-touchpad")
        rule.onNodeWithText("KIOSK-01").assertExists()
        rule.onNodeWithText("讓電腦搜尋到我").assertDoesNotExist()
        rule.onNodeWithText("中斷連線").performClick()
        key("切換到其他電腦").performClick()
        shot("host-picker")
        rule.onNodeWithText("KIOSK-02").performClick()
        rule.onNodeWithText("鍵盤").performClick()
        shot("connected-keyboard")
        rule.onNodeWithText("觸控板").performClick()
        switchTo(HidUiState(HidStatus.READY))
        rule.onNodeWithText("讓電腦搜尋到我").performClick()
        switchTo(HidUiState(HidStatus.CONNECTING, HostInfo("KIOSK-02", "00:02")))
        shot("connecting")
        switchTo(
            HidUiState(
                HidStatus.READY,
                message = "連線逾時：請確認電腦已開機、藍牙已開啟，且電腦上仍保留與此手機的配對。",
                messageIsError = true,
            ),
        )
        shot("failed")
        switchTo(HidUiState(HidStatus.NO_PERMISSION, message = "請允許「附近的裝置」權限，才能當成藍牙鍵盤。"))
        rule.onNodeWithText("授予藍牙權限").performClick()
        rule.onNodeWithText("開啟 App 設定").performClick()
        switchTo(HidUiState(HidStatus.BLUETOOTH_OFF))
        rule.onNodeWithText("開啟藍牙").performClick()
        switchTo(HidUiState(HidStatus.ERROR, message = "測試"))
        rule.onNodeWithText("啟動藍牙鍵盤").performClick()
        assertEquals(
            listOf("disconnect", "connect 00:02", "discoverable", "permission", "settings", "bluetooth", "start"),
            called,
        )
    }
}
