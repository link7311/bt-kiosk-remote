package com.kioskremote.bthid.data.model

import com.kioskremote.bthid.bluetooth.Key
import com.kioskremote.bthid.bluetooth.Mod
import kotlinx.serialization.Serializable
import java.util.UUID

private fun newId() = UUID.randomUUID().toString()

/** 一顆快捷按鈕。name 留空時顯示組合鍵名稱。 */
@Serializable
data class ShortcutButton(
    val id: String = newId(),
    val name: String = "",
    val modifiers: Int = Mod.NONE,
    val key: Int = Key.NONE,
    /** ARGB */
    val color: Long = ShortcutColors.first(),
) {
    val comboLabel: String get() = KeyCatalog.comboLabel(modifiers, key)
    val displayName: String get() = name.ifBlank { comboLabel }
    val isValid: Boolean get() = modifiers != Mod.NONE || key != Key.NONE
}

@Serializable
data class ShortcutProfile(
    val id: String = newId(),
    val name: String,
    val buttons: List<ShortcutButton> = emptyList(),
)

@Serializable
data class ShortcutData(
    val profiles: List<ShortcutProfile>,
    val activeId: String,
) {
    val active: ShortcutProfile get() = profiles.firstOrNull { it.id == activeId } ?: profiles.first()

    fun updateActive(change: (ShortcutProfile) -> ShortcutProfile): ShortcutData {
        val id = active.id
        return copy(profiles = profiles.map { if (it.id == id) change(it) else it })
    }

    /** 已存在就更新，否則加到最後。 */
    fun saveButton(button: ShortcutButton) = updateActive { p ->
        if (p.buttons.any { it.id == button.id }) {
            p.copy(buttons = p.buttons.map { if (it.id == button.id) button else it })
        } else {
            p.copy(buttons = p.buttons + button)
        }
    }

    fun deleteButton(id: String) = updateActive { p -> p.copy(buttons = p.buttons.filterNot { it.id == id }) }

    fun moveButton(id: String, offset: Int) = updateActive { p ->
        val from = p.buttons.indexOfFirst { it.id == id }
        val to = from + offset
        if (from < 0 || to !in p.buttons.indices) return@updateActive p
        p.copy(buttons = p.buttons.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun addProfile(profile: ShortcutProfile) = copy(profiles = profiles + profile, activeId = profile.id)

    fun duplicateActive(): ShortcutData = addProfile(
        ShortcutProfile(name = active.name + " 複本", buttons = active.buttons.map { it.copy(id = newId()) }),
    )

    /** 至少保留一組。 */
    fun deleteActive(): ShortcutData {
        if (profiles.size <= 1) return this
        val rest = profiles.filterNot { it.id == active.id }
        return ShortcutData(rest, rest.first().id)
    }

    companion object {
        fun default(): ShortcutData {
            val profile = ShortcutProfile(
                id = "default",
                name = "預設",
                buttons = listOf(2, 4, 5).mapIndexed { i, n ->
                    ShortcutButton(id = "default-f$n", key = Key.f(n), color = ShortcutColors[i])
                },
            )
            return ShortcutData(listOf(profile), profile.id)
        }
    }
}

val ShortcutColors: List<Long> = listOf(
    // 品牌綠、品牌黃、橘、品牌紅
    0xFF03AD4F, 0xFFFFE600, 0xFFFF9658, 0xFFC92735,
    // 墨黑、棕、藍、紫
    0xFF080808, 0xFF8A4B32, 0xFF1E6FB8, 0xFF7A3E9D,
)

data class KeyOption(val label: String, val key: Int)

/** 編輯畫面可選的按鍵清單，也負責把按鍵碼轉回文字。 */
object KeyCatalog {
    val groups: List<Pair<String, List<KeyOption>>> = listOf(
        "功能鍵" to (1..12).map { KeyOption("F$it", Key.f(it)) },
        "控制鍵" to listOf(
            KeyOption("Enter", Key.ENTER),
            KeyOption("Esc", Key.ESC),
            KeyOption("Tab", Key.TAB),
            KeyOption("Space", Key.SPACE),
            KeyOption("Backspace", Key.BACKSPACE),
            KeyOption("Delete", Key.DELETE),
            KeyOption("Insert", Key.INSERT),
            KeyOption("↑", Key.UP),
            KeyOption("↓", Key.DOWN),
            KeyOption("←", Key.LEFT),
            KeyOption("→", Key.RIGHT),
            KeyOption("Home", Key.HOME),
            KeyOption("End", Key.END),
            KeyOption("PageUp", Key.PAGE_UP),
            KeyOption("PageDown", Key.PAGE_DOWN),
            KeyOption("PrtSc", Key.PRINT_SCREEN),
            KeyOption("CapsLock", Key.CAPS_LOCK),
            KeyOption("選單鍵", Key.MENU),
        ),
        "英文字母" to ('A'..'Z').map { KeyOption(it.toString(), Key.letter(it)) },
        "數字" to "1234567890".mapIndexed { i, c -> KeyOption(c.toString(), 0x1E + i) },
        "符號" to listOf(
            KeyOption("-", 0x2D), KeyOption("=", 0x2E), KeyOption("[", 0x2F), KeyOption("]", 0x30),
            KeyOption("\\", 0x31), KeyOption(";", 0x33), KeyOption("'", 0x34), KeyOption("`", 0x35),
            KeyOption(",", 0x36), KeyOption(".", 0x37), KeyOption("/", 0x38),
        ),
    )

    val modifiers: List<Pair<String, Int>> =
        listOf("Ctrl" to Mod.CTRL, "Shift" to Mod.SHIFT, "Alt" to Mod.ALT, "Win" to Mod.WIN)

    private val labels = groups.flatMap { it.second }.associate { it.key to it.label }

    fun comboLabel(mods: Int, key: Int): String {
        val parts = modifiers.filter { mods and it.second != 0 }.map { it.first } + listOfNotNull(labels[key])
        return parts.joinToString("+").ifEmpty { "未設定" }
    }
}
