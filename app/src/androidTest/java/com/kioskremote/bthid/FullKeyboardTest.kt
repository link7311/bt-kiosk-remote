package com.kioskremote.bthid

import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import com.kioskremote.bthid.bluetooth.HidKeyCodes
import com.kioskremote.bthid.bluetooth.Key
import com.kioskremote.bthid.bluetooth.KeySink
import com.kioskremote.bthid.bluetooth.Mod
import com.kioskremote.bthid.ui.keyboard.FullKeyboard
import com.kioskremote.bthid.ui.theme.KioskRemoteTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** 用真實觸控事件操作鍵盤畫面，檢查送出的按鍵。 */
class FullKeyboardTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val log = mutableListOf<String>()
    private val sink = object : KeySink {
        override fun keyDown(modifiers: Int, key: Int) { log += "D$modifiers:$key" }
        override fun keyUp(key: Int) { log += "U$key" }
        override fun tap(modifiers: Int, key: Int) { log += "T$modifiers:$key" }
        override fun releaseAllKeys() { log += "R" }
    }

    @Before fun show() {
        rule.runOnUiThread {
            rule.activity.setContent { KioskRemoteTheme { FullKeyboard(sink, capsLock = false) } }
        }
        rule.waitForIdle()
        log.clear()
    }

    private fun code(c: Char) = HidKeyCodes.forChar(c)!!.key
    private fun down(k: String) = rule.onNodeWithContentDescription(k).performTouchInput { down(center) }
    private fun up(k: String) = rule.onNodeWithContentDescription(k).performTouchInput { up() }
    private fun press(k: String) { down(k); up(k); rule.waitForIdle() }

    @Test fun keyIsHeldUntilFingerLifts() {
        down("a")
        assertEquals(listOf("D0:${code('a')}"), log)
        up("a")
        assertEquals(listOf("D0:${code('a')}", "U${code('a')}"), log)
    }

    @Test fun shiftAppliesToNextKeyOnly() {
        press("Shift"); press("a"); press("a")
        val a = code('a')
        assertEquals(listOf("D${Mod.SHIFT}:$a", "U$a", "D0:$a", "U$a"), log)
    }

    @Test fun secondShiftTapCancelsSilently() {
        press("Shift"); press("Shift"); press("a")
        assertEquals(listOf("D0:${code('a')}", "U${code('a')}"), log)
    }

    @Test fun modifiersStack() {
        press("Ctrl"); press("Alt"); press("Del")
        assertEquals(listOf("D${Mod.CTRL or Mod.ALT}:${Key.DELETE}", "U${Key.DELETE}"), log)
    }

    @Test fun doubleWinSendsWinAlone() {
        press("Win"); press("Win")
        assertEquals(listOf("T${Mod.WIN}:0"), log)
    }

    @Test fun imeToggles() {
        press("Ctrl+Space"); press("中/英")
        assertEquals(listOf("T${Mod.CTRL}:${Key.SPACE}", "T${Mod.SHIFT}:0"), log)
    }

    @Test fun leavingScreenReleasesKeys() {
        rule.runOnUiThread { rule.activity.setContent { } }
        rule.waitForIdle()
        assertEquals(listOf("R"), log)
    }
}
