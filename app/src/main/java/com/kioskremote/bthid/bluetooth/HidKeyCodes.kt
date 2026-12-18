package com.kioskremote.bthid.bluetooth

/** 修飾鍵位元（鍵盤報告第 0 byte）。 */
object Mod {
    const val NONE = 0x00
    const val CTRL = 0x01
    const val SHIFT = 0x02
    const val ALT = 0x04
    const val WIN = 0x08
}

/** 常用 HID usage code（USB HID Usage Tables, Keyboard/Keypad page 0x07）。 */
object Key {
    const val NONE = 0x00
    const val A = 0x04
    const val ENTER = 0x28
    const val ESC = 0x29
    const val BACKSPACE = 0x2A
    const val TAB = 0x2B
    const val SPACE = 0x2C
    const val CAPS_LOCK = 0x39
    const val F1 = 0x3A           // F1..F12 = 0x3A..0x45
    const val PRINT_SCREEN = 0x46
    const val INSERT = 0x49
    const val HOME = 0x4A
    const val PAGE_UP = 0x4B
    const val DELETE = 0x4C
    const val END = 0x4D
    const val PAGE_DOWN = 0x4E
    const val RIGHT = 0x4F
    const val LEFT = 0x50
    const val DOWN = 0x51
    const val UP = 0x52
    const val MENU = 0x65

    fun f(n: Int): Int = F1 + (n - 1)
    fun letter(c: Char): Int = A + (c.lowercaseChar() - 'a')
}

/** 一次按鍵動作：修飾鍵 + 主鍵（主鍵可為 0，表示只按修飾鍵，例如單按 Win）。 */
data class KeyStroke(val modifiers: Int, val key: Int)

object HidKeyCodes {
    /** 美式鍵盤配置：字元 → 按鍵（Windows 繁中的注音也使用美式實體配置）。 */
    private val charMap: Map<Char, KeyStroke> = buildMap {
        for (i in 0 until 26) {
            put('a' + i, KeyStroke(Mod.NONE, Key.A + i))
            put('A' + i, KeyStroke(Mod.SHIFT, Key.A + i))
        }
        "1234567890".forEachIndexed { i, c -> put(c, KeyStroke(Mod.NONE, 0x1E + i)) }
        "!@#\$%^&*()".forEachIndexed { i, c -> put(c, KeyStroke(Mod.SHIFT, 0x1E + i)) }

        val plain = "-=[]\\;'`,./"
        val shifted = "_+{}|:\"~<>?"
        val codes = intArrayOf(0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38)
        for (i in codes.indices) {
            put(plain[i], KeyStroke(Mod.NONE, codes[i]))
            put(shifted[i], KeyStroke(Mod.SHIFT, codes[i]))
        }
        put(' ', KeyStroke(Mod.NONE, Key.SPACE))
        put('\n', KeyStroke(Mod.NONE, Key.ENTER))
        put('\t', KeyStroke(Mod.NONE, Key.TAB))
    }

    fun forChar(c: Char): KeyStroke? = charMap[c]

    /** 這個鍵加上 Shift 會打出的字元。 */
    fun shifted(key: Int): Char? = charMap.entries.firstOrNull { it.value == KeyStroke(Mod.SHIFT, key) }?.key

    fun isSupported(c: Char): Boolean = charMap.containsKey(c)
}
