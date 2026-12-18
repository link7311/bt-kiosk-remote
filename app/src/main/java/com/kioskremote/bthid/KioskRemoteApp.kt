package com.kioskremote.bthid

import android.app.Application
import com.kioskremote.bthid.bluetooth.HidController
import com.kioskremote.bthid.data.SettingsRepository
import com.kioskremote.bthid.data.ShortcutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 全 App 共用一個 HidController：Service 讓它在背景活著，畫面只負責觀察與送指令。 */
class KioskRemoteApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var settings: SettingsRepository
        private set
    lateinit var shortcuts: ShortcutRepository
        private set
    lateinit var hid: HidController
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        shortcuts = ShortcutRepository(this)
        hid = HidController(this, settings, appScope)
    }
}
