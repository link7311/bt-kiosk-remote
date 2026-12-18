package com.kioskremote.bthid.bluetooth

/** 可以按住不放的鍵盤介面。 */
interface KeySink {
    fun keyDown(modifiers: Int, key: Int)
    fun keyUp(key: Int)
    /** 按一下就放開。 */
    fun tap(modifiers: Int, key: Int)
    fun releaseAllKeys()
}

data class KeyReport(val modifiers: Int = Mod.NONE, val keys: List<Int> = emptyList())

/**
 * 記錄目前按住的鍵，並算出每次按下／放開要依序送出的報告。
 *
 * 修飾鍵永遠包在主鍵外面（先按 Shift 再按 A；先放 A 再放 Shift），
 * 因此不會出現「單獨按一下 Shift」而誤觸 Windows 注音的中英切換。
 */
class HeldKeys {
    private val keys = LinkedHashSet<Int>()
    private var modifiers = Mod.NONE

    fun press(mods: Int, key: Int): List<KeyReport> = buildList {
        if (mods != modifiers) {
            // 修飾鍵不同時先放開前面的鍵，避免快打時下一個字沾到 Shift
            if (keys.isNotEmpty()) {
                keys.clear()
                add(KeyReport(modifiers))
            }
            modifiers = mods
            add(KeyReport(mods))
        }
        if (key !in keys && keys.size >= MAX_KEYS) keys.remove(keys.first())
        keys.add(key)
        add(snapshot())
    }

    fun release(key: Int): List<KeyReport> {
        if (!keys.remove(key)) return emptyList()
        val first = snapshot()
        if (keys.isNotEmpty() || modifiers == Mod.NONE) return listOf(first)
        modifiers = Mod.NONE
        return listOf(first, KeyReport())
    }

    /** 放開全部；本來就沒有按住任何鍵時不需要送報告。 */
    fun clear(): List<KeyReport> {
        if (keys.isEmpty()) return emptyList()
        val first = KeyReport(modifiers)
        keys.clear()
        val hadModifiers = modifiers != Mod.NONE
        modifiers = Mod.NONE
        return if (hadModifiers) listOf(first, KeyReport()) else listOf(first)
    }

    private fun snapshot() = KeyReport(modifiers, keys.toList())

    private companion object {
        const val MAX_KEYS = 6
    }
}
