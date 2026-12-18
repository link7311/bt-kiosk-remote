package com.kioskremote.bthid

import com.kioskremote.bthid.bluetooth.HeldKeys
import com.kioskremote.bthid.bluetooth.HidKeyCodes
import com.kioskremote.bthid.bluetooth.KeyReport
import com.kioskremote.bthid.bluetooth.Mod
import com.kioskremote.bthid.ui.keyboard.CharKey
import com.kioskremote.bthid.ui.keyboard.KeyboardLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeldKeysTest {
    private val a = 0x04
    private val b = 0x05
    private val none = KeyReport()

    @Test fun plainKeyDownAndUp() {
        val k = HeldKeys()
        assertEquals(listOf(KeyReport(0, listOf(a))), k.press(0, a))
        assertEquals(listOf(none), k.release(a))
        assertTrue(k.release(a).isEmpty())
    }

    @Test fun modifierWrapsKey() {
        val k = HeldKeys()
        assertEquals(listOf(KeyReport(Mod.SHIFT), KeyReport(Mod.SHIFT, listOf(a))), k.press(Mod.SHIFT, a))
        assertEquals(listOf(KeyReport(Mod.SHIFT), none), k.release(a))
    }

    @Test fun rolloverKeepsBothKeys() {
        val k = HeldKeys()
        k.press(0, a)
        assertEquals(listOf(KeyReport(0, listOf(a, b))), k.press(0, b))
        assertEquals(listOf(KeyReport(0, listOf(b))), k.release(a))
        assertEquals(listOf(none), k.release(b))
    }

    @Test fun nextKeyDoesNotInheritShift() {
        val k = HeldKeys()
        k.press(Mod.SHIFT, a)
        assertEquals(listOf(KeyReport(Mod.SHIFT), none, KeyReport(0, listOf(b))), k.press(0, b))
        assertTrue(k.release(a).isEmpty())
        assertEquals(listOf(none), k.release(b))
    }

    @Test fun neverMoreThanSixKeys() {
        val k = HeldKeys()
        (10..17).forEach { k.press(0, it) }
        assertEquals(KeyReport(0, (13..18).toList()), k.press(0, 18).last())
    }

    @Test fun clearReleasesEverything() {
        val k = HeldKeys()
        assertTrue(k.clear().isEmpty())
        k.press(Mod.CTRL, a)
        assertEquals(none, k.clear().last())
        assertTrue(k.release(a).isEmpty())
    }

    @Test fun layoutsCoverEveryPrintableKeyOnce() {
        val expected = (' '..'~').filter { it != ' ' }.mapNotNull { HidKeyCodes.forChar(it)?.key }.toSet()
        for ((rows, units) in listOf(KeyboardLayout.portrait to 11f, KeyboardLayout.landscape to 15f)) {
            val keys = rows.flatten().filterIsInstance<CharKey>()
            assertEquals(expected, keys.map { it.key }.toSet())
            assertEquals(expected.size, keys.size)
            rows.forEach { row -> assertEquals(units, row.sumOf { it.width.toDouble() }.toFloat(), 0.01f) }
        }
    }

    @Test fun legendsAreCorrect() {
        val expected = mapOf('1' to "ㄅ", '6' to "ˊ", '-' to "ㄦ", 'j' to "ㄨ", ';' to "ㄤ", 'm' to "ㄩ", '/' to "ㄥ", 'p' to "ㄣ")
        expected.forEach { (c, z) -> assertEquals(z, CharKey(c).bopomofo) }
        assertNull(CharKey('[').bopomofo)
        assertEquals("!", CharKey('1').shifted)
        assertEquals("?", CharKey('/').shifted)
        assertEquals("A", CharKey('a').shifted)
    }
}
