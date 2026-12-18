package com.kioskremote.bthid.bluetooth

/**
 * HID Report Descriptor：鍵盤（Report ID 1）＋ 滑鼠（Report ID 2）。
 *
 * 鍵盤輸入報告（8 bytes，不含 ID）：
 *   [0] 修飾鍵位元：bit0 LCtrl, bit1 LShift, bit2 LAlt, bit3 LGui(Win), bit4-7 右側
 *   [1] 保留
 *   [2..7] 同時按下的最多 6 個鍵（HID usage）
 * 鍵盤輸出報告（1 byte）：主機送來的 LED 狀態（NumLock / CapsLock / ScrollLock…）
 *
 * 滑鼠輸入報告（4 bytes，不含 ID）：
 *   [0] 按鍵位元：bit0 左, bit1 右, bit2 中
 *   [1] X 相對移動 (-127..127)
 *   [2] Y 相對移動 (-127..127)
 *   [3] 滾輪 (-127..127)，正值往上
 */
object HidDescriptor {
    const val ID_KEYBOARD: Byte = 1
    const val ID_MOUSE: Byte = 2
    const val KEYBOARD_REPORT_SIZE = 8
    const val MOUSE_REPORT_SIZE = 4

    val DESCRIPTOR: ByteArray = bytes(
        // ---------- 鍵盤 ----------
        0x05, 0x01,        // Usage Page (Generic Desktop)
        0x09, 0x06,        // Usage (Keyboard)
        0xA1, 0x01,        // Collection (Application)
        0x85, 0x01,        //   Report ID (1)
        0x05, 0x07,        //   Usage Page (Keyboard/Keypad)
        0x19, 0xE0,        //   Usage Minimum (Left Control)
        0x29, 0xE7,        //   Usage Maximum (Right GUI)
        0x15, 0x00,        //   Logical Minimum (0)
        0x25, 0x01,        //   Logical Maximum (1)
        0x75, 0x01,        //   Report Size (1)
        0x95, 0x08,        //   Report Count (8)
        0x81, 0x02,        //   Input (Data, Variable, Absolute)  ; 修飾鍵
        0x95, 0x01,        //   Report Count (1)
        0x75, 0x08,        //   Report Size (8)
        0x81, 0x01,        //   Input (Constant)                  ; 保留 byte
        0x95, 0x05,        //   Report Count (5)
        0x75, 0x01,        //   Report Size (1)
        0x05, 0x08,        //   Usage Page (LEDs)
        0x19, 0x01,        //   Usage Minimum (Num Lock)
        0x29, 0x05,        //   Usage Maximum (Kana)
        0x91, 0x02,        //   Output (Data, Variable, Absolute)  ; LED
        0x95, 0x01,        //   Report Count (1)
        0x75, 0x03,        //   Report Size (3)
        0x91, 0x01,        //   Output (Constant)                  ; LED 補齊
        0x95, 0x06,        //   Report Count (6)
        0x75, 0x08,        //   Report Size (8)
        0x15, 0x00,        //   Logical Minimum (0)
        0x26, 0xFF, 0x00,  //   Logical Maximum (255)
        0x05, 0x07,        //   Usage Page (Keyboard/Keypad)
        0x19, 0x00,        //   Usage Minimum (0)
        0x29, 0xFF,        //   Usage Maximum (255)
        0x81, 0x00,        //   Input (Data, Array)                ; 6 個按鍵
        0xC0,              // End Collection

        // ---------- 滑鼠 ----------
        0x05, 0x01,        // Usage Page (Generic Desktop)
        0x09, 0x02,        // Usage (Mouse)
        0xA1, 0x01,        // Collection (Application)
        0x85, 0x02,        //   Report ID (2)
        0x09, 0x01,        //   Usage (Pointer)
        0xA1, 0x00,        //   Collection (Physical)
        0x05, 0x09,        //     Usage Page (Button)
        0x19, 0x01,        //     Usage Minimum (1)
        0x29, 0x03,        //     Usage Maximum (3)
        0x15, 0x00,        //     Logical Minimum (0)
        0x25, 0x01,        //     Logical Maximum (1)
        0x95, 0x03,        //     Report Count (3)
        0x75, 0x01,        //     Report Size (1)
        0x81, 0x02,        //     Input (Data, Variable, Absolute)  ; 按鍵
        0x95, 0x01,        //     Report Count (1)
        0x75, 0x05,        //     Report Size (5)
        0x81, 0x01,        //     Input (Constant)                  ; 補齊
        0x05, 0x01,        //     Usage Page (Generic Desktop)
        0x09, 0x30,        //     Usage (X)
        0x09, 0x31,        //     Usage (Y)
        0x09, 0x38,        //     Usage (Wheel)
        0x15, 0x81,        //     Logical Minimum (-127)
        0x25, 0x7F,        //     Logical Maximum (127)
        0x75, 0x08,        //     Report Size (8)
        0x95, 0x03,        //     Report Count (3)
        0x81, 0x06,        //     Input (Data, Variable, Relative)  ; X, Y, 滾輪
        0xC0,              //   End Collection
        0xC0               // End Collection
    )

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
}
