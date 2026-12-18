package com.kioskremote.bthid.ui.keyboard

import com.kioskremote.bthid.bluetooth.HidKeyCodes
import com.kioskremote.bthid.bluetooth.Key
import com.kioskremote.bthid.bluetooth.Mod

sealed interface KeySpec {
    val label: String
    val width: Float
}

/** 會打出字元的鍵。 */
data class CharKey(val char: Char, override val width: Float = 1f) : KeySpec {
    override val label = char.toString()
    val key: Int = requireNotNull(HidKeyCodes.forChar(char)) { "沒有對應按鍵：$char" }.key
    val shifted: String = HidKeyCodes.shifted(key)?.toString() ?: label
    val bopomofo: String? = BOPOMOFO[char]
}

/** 功能鍵，可按住。 */
data class FunctionKey(override val label: String, val key: Int, override val width: Float = 1f) : KeySpec

/** Ctrl／Shift／Alt／Win：點一下套用到下一個鍵，或按住搭配其他鍵。 */
data class ModifierKey(override val label: String, val bit: Int, override val width: Float = 1f) : KeySpec

/** 點一下就送出整組按鍵。 */
data class ComboKey(
    override val label: String,
    val modifiers: Int,
    val key: Int,
    override val width: Float = 1f,
) : KeySpec

/** Windows 注音預設的「標準」（大千）鍵盤排列。 */
private val BOPOMOFO: Map<Char, String> =
    ("1234567890-" + "qwertyuiop" + "asdfghjkl;" + "zxcvbnm,./")
        .zip("ㄅㄉˇˋㄓˊ˙ㄚㄞㄢㄦ" + "ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ" + "ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ" + "ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ")
        .associate { (c, b) -> c to b.toString() }

object KeyboardLayout {
    private fun chars(s: String) = s.map { CharKey(it) }

    private fun shift(w: Float) = ModifierKey("Shift", Mod.SHIFT, w)
    private fun ctrl(w: Float) = ModifierKey("Ctrl", Mod.CTRL, w)
    private fun win(w: Float) = ModifierKey("Win", Mod.WIN, w)
    private fun alt(w: Float) = ModifierKey("Alt", Mod.ALT, w)
    private fun caps(w: Float) = FunctionKey("Caps", Key.CAPS_LOCK, w)
    private fun toggleIme(w: Float) = ComboKey("Ctrl+Space", Mod.CTRL, Key.SPACE, w)
    private fun toggleLanguage(w: Float) = ComboKey("中/英", Mod.SHIFT, Key.NONE, w)

    /** 直向：每列 11 格，讓按鍵夠寬；注音符號仍維持原本的相對位置。 */
    val portrait: List<List<KeySpec>> = listOf(
        listOf(FunctionKey("Esc", Key.ESC, 1.7f), FunctionKey("Tab", Key.TAB, 1.6f), caps(1.7f)) + chars("`=[]\\'"),
        chars("1234567890-"),
        chars("qwertyuiop") + FunctionKey("⌫", Key.BACKSPACE),
        chars("asdfghjkl;") + FunctionKey("⏎", Key.ENTER),
        chars("zxcvbnm,./") + FunctionKey("Del", Key.DELETE),
        listOf(
            shift(2.2f), ctrl(1.6f), win(1.6f), alt(1.6f),
            FunctionKey("←", Key.LEFT), FunctionKey("↑", Key.UP),
            FunctionKey("↓", Key.DOWN), FunctionKey("→", Key.RIGHT),
        ),
        listOf(toggleIme(2.8f), FunctionKey("Space", Key.SPACE, 5.9f), toggleLanguage(2.3f)),
    )

    /** 橫向：跟實體鍵盤一樣的排列，每列 15 格。 */
    val landscape: List<List<KeySpec>> = listOf(
        chars("`1234567890-=") + FunctionKey("⌫", Key.BACKSPACE, 2f),
        listOf(FunctionKey("Tab", Key.TAB, 1.5f)) + chars("qwertyuiop[]") + CharKey('\\', 1.5f),
        listOf(caps(1.75f)) + chars("asdfghjkl;'") + FunctionKey("⏎", Key.ENTER, 2.25f),
        listOf(shift(2.25f)) + chars("zxcvbnm,./") +
            listOf(FunctionKey("Esc", Key.ESC, 0.75f), FunctionKey("↑", Key.UP), FunctionKey("Del", Key.DELETE)),
        listOf(
            ctrl(1.25f), win(1.25f), alt(1.25f), toggleIme(1.9f),
            FunctionKey("Space", Key.SPACE, 4.85f), toggleLanguage(1.5f),
            FunctionKey("←", Key.LEFT), FunctionKey("↓", Key.DOWN), FunctionKey("→", Key.RIGHT),
        ),
    )
}
