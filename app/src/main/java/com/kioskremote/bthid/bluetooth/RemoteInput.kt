package com.kioskremote.bthid.bluetooth

/** 畫面對電腦能做的所有操作。畫面只依賴這個介面，測試時可換成模擬接收端。 */
interface RemoteInput : KeySink {
    fun moveMouse(dx: Int, dy: Int)
    /** @param notches 正值 = 往上捲。 */
    fun scroll(notches: Int)
    fun click(button: Int)
    fun mouseDown(button: Int)
    fun mouseUp(button: Int)
    fun backspace(count: Int)
    /** @return 被略過（無法用美式鍵盤打出）的字元數 */
    fun typeText(text: String): Int
}
