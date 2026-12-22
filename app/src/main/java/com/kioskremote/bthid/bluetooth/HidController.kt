package com.kioskremote.bthid.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.kioskremote.bthid.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

enum class HidStatus(val label: String) {
    CHECKING("檢查中…"),
    UNSUPPORTED("此手機不支援"),
    NO_PERMISSION("需要藍牙權限"),
    BLUETOOTH_OFF("藍牙未開啟"),
    STOPPED("服務已停止"),
    REGISTERING("準備 HID 中…"),
    READY("未連線"),
    CONNECTING("連線中…"),
    CONNECTED("已連線"),
    ERROR("發生錯誤"),
}

data class HostInfo(val name: String, val address: String, val isComputer: Boolean = true)

data class HidUiState(
    val status: HidStatus = HidStatus.CHECKING,
    val host: HostInfo? = null,
    val message: String? = null,
    /** message 是否為真正的錯誤（連線失敗、逾時等），而不是一般提示。 */
    val messageIsError: Boolean = false,
    /** 主機回報的 CapsLock 狀態；null = 尚未得知。 */
    val capsLock: Boolean? = null,
)

object MouseButton {
    const val LEFT = 0x01
    const val RIGHT = 0x02
    const val MIDDLE = 0x04
}

/**
 * 包裝 BluetoothHidDevice：註冊 HID、連線/重連、送出鍵盤與滑鼠報告。
 *
 * - 鍵盤與點擊動作排入單一佇列依序送出，保證組合鍵按下/放開的順序。
 * - 滑鼠移動先累加，再由獨立迴圈以約 125Hz 送出，避免塞爆藍牙。
 */
@SuppressLint("MissingPermission")
class HidController(
    private val context: Context,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
) : RemoteInput {
    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    private val _state = MutableStateFlow(HidUiState())
    val state: StateFlow<HidUiState> = _state.asStateFlow()

    @Volatile private var hid: BluetoothHidDevice? = null
    @Volatile private var host: BluetoothDevice? = null
    @Volatile private var registered = false
    @Volatile private var mouseButtons = 0
    private var started = false
    /** 已向系統要求 HID profile / 已送出註冊，避免重複要求（系統會拒絕第二次）。 */
    @Volatile private var proxyRequested = false
    @Volatile private var registering = false
    private var receiverRegistered = false
    private var timeoutJob: Job? = null
    private var reconnectJob: Job? = null
    private var reregisterAttempts = 0
    /** 使用者主動中斷的電腦，不要自動重連。 */
    @Volatile private var userDisconnected: String? = null
    /**
     * 使用者按了「中斷連線」：暫時取消 HID 註冊，手機不再是藍牙鍵盤，
     * 電腦就無法自己連回來。按「連線到電腦」或「讓電腦搜尋到我」才恢復。
     */
    @Volatile private var paused = false
    /** 恢復註冊後要連線的電腦。 */
    @Volatile private var pendingConnect: String? = null

    private val callbackExecutor = Executors.newSingleThreadExecutor()
    private val sendDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val actions = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val mouseSignal = Channel<Unit>(Channel.CONFLATED)
    private val pendingDx = AtomicInteger()
    private val pendingDy = AtomicInteger()
    private val pendingWheel = AtomicInteger()
    private val connectionSession = AtomicInteger()
    /** 只在 actions 佇列裡存取。 */
    private val heldKeys = HeldKeys()

    val isConnected: Boolean get() = host != null && hid != null

    init {
        scope.launch(sendDispatcher) {
            for (action in actions) {
                runCatching { action() }.onFailure { Log.w(TAG, "send failed", it) }
            }
        }
        scope.launch(sendDispatcher) { mouseLoop() }
        evaluate()
    }

    // ------------------------------------------------------------------
    // 生命週期
    // ------------------------------------------------------------------

    /** 在沒有啟動服務的情況下，先判斷基本狀態（給畫面顯示用）。 */
    fun evaluate() {
        when {
            adapter == null -> setStatus(HidStatus.UNSUPPORTED, "這支手機沒有藍牙功能。")
            !hasPermissions() -> setStatus(HidStatus.NO_PERMISSION, "請允許「附近的裝置」權限，才能當成藍牙鍵盤。")
            !adapter.isEnabled -> setStatus(HidStatus.BLUETOOTH_OFF, "請先開啟手機藍牙。")
            !started && _state.value.status != HidStatus.STOPPED -> setStatus(HidStatus.CHECKING)
        }
    }

    /** 由 HidService 呼叫：開始註冊 HID 並自動重連。 */
    fun start() {
        if (!started) {
            started = true
            registerBluetoothReceiver()
        }
        initProfile()
    }

    /** 停止：取消註冊並釋放 profile。 */
    fun stop() {
        started = false
        reconnectJob?.cancel()
        timeoutJob?.cancel()
        unregisterBluetoothReceiver()
        releaseProfile()
        setStatus(HidStatus.STOPPED, "藍牙鍵盤服務已停止。")
    }

    private fun initProfile() {
        val a = adapter ?: return setStatus(HidStatus.UNSUPPORTED, "這支手機沒有藍牙功能。")
        if (!hasPermissions()) return setStatus(HidStatus.NO_PERMISSION, "請允許「附近的裝置」權限。")
        if (!a.isEnabled) return setStatus(HidStatus.BLUETOOTH_OFF, "請先開啟手機藍牙。")

        val proxy = hid
        if (proxy != null) {
            if (paused) setStatus(HidStatus.READY, PAUSED_MESSAGE) else if (!registered) registerApp(proxy)
            return
        }
        if (proxyRequested) return
        proxyRequested = true
        setStatus(HidStatus.REGISTERING)
        // 部分不支援的手機不會回報失敗，只是永遠不回應
        startTimeout(REGISTER_TIMEOUT_MS) {
            if (hid == null && started) {
                proxyRequested = false
                setStatus(HidStatus.UNSUPPORTED, "系統沒有提供藍牙 HID 裝置服務，此手機不支援模擬鍵盤滑鼠。")
            }
        }
        val ok = a.getProfileProxy(context, profileListener, BluetoothProfile.HID_DEVICE)
        if (!ok) {
            timeoutJob?.cancel()
            proxyRequested = false
            setStatus(
                HidStatus.UNSUPPORTED,
                "此手機不支援藍牙 HID 裝置模式（BluetoothHidDevice），無法模擬鍵盤滑鼠。"
            )
        }
    }

    private fun releaseProfile() {
        val proxy = hid
        val h = host
        if (proxy != null) {
            runCatching { if (h != null) proxy.disconnect(h) }
            runCatching { proxy.unregisterApp() }
            runCatching { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy) }
        }
        hid = null
        host = null
        registered = false
        registering = false
        proxyRequested = false
        mouseButtons = 0
        dropPendingInput()
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            val device = proxy as BluetoothHidDevice
            hid = device
            if (started && paused) setStatus(HidStatus.READY, PAUSED_MESSAGE) else if (started) registerApp(device)
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            hid = null
            host = null
            registered = false
            registering = false
            proxyRequested = false
            if (started && adapter?.isEnabled == true) {
                setStatus(HidStatus.ERROR, "藍牙 HID 服務中斷，請重新開啟 App。")
            }
        }
    }

    private fun registerApp(proxy: BluetoothHidDevice) {
        if (registered || registering) return
        registering = true
        val sdp = BluetoothHidDeviceAppSdpSettings(
            SDP_NAME,
            SDP_DESCRIPTION,
            SDP_PROVIDER,
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidDescriptor.DESCRIPTOR,
        )
        setStatus(HidStatus.REGISTERING)
        val ok = runCatching { proxy.registerApp(sdp, null, null, callbackExecutor, hidCallback) }
            .getOrDefault(false)
        if (!ok) {
            registering = false
            setStatus(
                HidStatus.ERROR,
                "註冊藍牙鍵盤失敗：可能有其他 App 正在使用 HID 功能，或此手機的系統停用了 HID 裝置模式。"
            )
            return
        }
        startTimeout(REGISTER_TIMEOUT_MS) {
            if (!registered && _state.value.status == HidStatus.REGISTERING) {
                registering = false
                setStatus(
                    HidStatus.ERROR,
                    "系統沒有回應 HID 註冊，此手機可能不支援藍牙 HID 裝置模式。"
                )
            }
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            this@HidController.registered = registered
            registering = false
            if (registered) {
                reregisterAttempts = 0
                if (host == null) setStatus(HidStatus.READY)
                val wanted = pendingConnect?.let { address -> adapter?.bondedDevices?.firstOrNull { it.address == address } }
                pendingConnect = null
                if (wanted != null) {
                    connectDevice(wanted)
                } else if (pluggedDevice != null) {
                    connectDevice(pluggedDevice)
                } else {
                    autoConnect()
                }
            } else if (paused) {
                host = null
                setStatus(HidStatus.READY, PAUSED_MESSAGE)
            } else if (started && hid != null) {
                host = null
                setStatus(HidStatus.REGISTERING, "HID 已被系統取消註冊，重新註冊中…")
                scheduleReregister()
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    host = device
                    userDisconnected = null
                    timeoutJob?.cancel()
                    reconnectJob?.cancel()
                    _state.update {
                        it.copy(status = HidStatus.CONNECTED, host = device.toHostInfo(), message = null, messageIsError = false)
                    }
                    scope.launch { settings.setLastHost(device.address) }
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    _state.update {
                        it.copy(status = HidStatus.CONNECTING, host = device.toHostInfo(), message = null, messageIsError = false)
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    val current = host
                    if (current == null || current.address == device.address) {
                        host = null
                        mouseButtons = 0
                        dropPendingInput()
                        _state.update {
                            it.copy(
                                status = if (registered || paused) HidStatus.READY else it.status,
                                host = null,
                                capsLock = null,
                                message = when {
                                    paused -> PAUSED_MESSAGE
                                    current != null -> "已與 ${device.safeName()} 中斷連線。"
                                    else -> it.message
                                },
                                messageIsError = current == null && it.messageIsError,
                            )
                        }
                        // 非使用者主動中斷（例如電腦重啟）才自動重連
                        if (current != null && started && userDisconnected != device.address) {
                            scheduleReconnect(device)
                        }
                    }
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            val proxy = hid ?: return
            when (id) {
                HidDescriptor.ID_MOUSE ->
                    proxy.replyReport(device, type, id, ByteArray(HidDescriptor.MOUSE_REPORT_SIZE))
                else ->
                    proxy.replyReport(device, type, HidDescriptor.ID_KEYBOARD, ByteArray(HidDescriptor.KEYBOARD_REPORT_SIZE))
            }
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
            if (type == BluetoothHidDevice.REPORT_TYPE_OUTPUT && (id == HidDescriptor.ID_KEYBOARD || id.toInt() == 0)) {
                parseLeds(data)
            }
            hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
        }

        override fun onInterruptData(device: BluetoothDevice, reportId: Byte, data: ByteArray) {
            if (reportId == HidDescriptor.ID_KEYBOARD) parseLeds(data)
        }
    }

    /** 主機送來的 LED 輸出報告：bit1 = CapsLock。 */
    private fun parseLeds(data: ByteArray) {
        val leds = when {
            data.isEmpty() -> return
            data.size >= 2 && data[0] == HidDescriptor.ID_KEYBOARD -> data[1].toInt()
            else -> data[0].toInt()
        }
        _state.update { it.copy(capsLock = (leds and 0x02) != 0) }
    }

    // ------------------------------------------------------------------
    // 連線
    // ------------------------------------------------------------------

    /** 已配對的裝置清單，電腦類排前面。 */
    fun bondedHosts(): List<HostInfo> {
        val a = adapter ?: return emptyList()
        if (!hasPermissions()) return emptyList()
        return a.bondedDevices.orEmpty()
            .map { it.toHostInfo() }
            .sortedWith(compareByDescending<HostInfo> { it.isComputer }.thenBy { it.name })
    }

    fun connect(address: String) {
        val a = adapter ?: return
        val device = runCatching { a.getRemoteDevice(address) }.getOrNull() ?: return
        reconnectJob?.cancel()
        if (resumeFor(address)) return
        // 切換電腦時，舊電腦的斷線不算意外
        userDisconnected = host?.address?.takeIf { it != address }
        connectDevice(device)
    }

    /** 意外斷線後，每隔一段時間重試，給電腦重新開機的時間。 */
    private fun scheduleReconnect(device: BluetoothDevice) {
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            repeat(RECONNECT_ATTEMPTS) {
                delay(RECONNECT_INTERVAL_MS)
                if (host != null || !started || !registered) return@launch
                connectDevice(device, auto = true)
            }
        }
    }

    private fun scheduleReregister() {
        if (reregisterAttempts >= MAX_REREGISTER) {
            setStatus(HidStatus.ERROR, "系統取消了藍牙鍵盤註冊，請按「啟動藍牙鍵盤」重試。")
            reregisterAttempts = 0
            return
        }
        reregisterAttempts++
        scope.launch {
            delay(1_000)
            val proxy = hid
            if (started && !registered && proxy != null) registerApp(proxy)
        }
    }

    fun disconnect() {
        val proxy = hid ?: return
        val h = host ?: return
        userDisconnected = h.address
        reconnectJob?.cancel()
        paused = true
        pendingConnect = null
        runCatching { proxy.disconnect(h) }
        // 只斷線的話，電腦會把手機當成自己的鍵盤一直連回來
        if (registered || registering) runCatching { proxy.unregisterApp() }
        registered = false
        registering = false
    }

    /** 恢復當藍牙鍵盤，讓電腦能搜尋、配對或連線。 */
    fun resume() {
        if (!paused) return
        paused = false
        val proxy = hid
        if (started && proxy != null) registerApp(proxy)
    }

    /** 從暫停恢復時，等註冊完成再連線。@return 是否已交給恢復流程處理 */
    private fun resumeFor(address: String): Boolean {
        if (!paused) return false
        userDisconnected = null
        pendingConnect = address
        resume()
        return true
    }

    private fun autoConnect() {
        scope.launch {
            val address = settings.lastHostAddress() ?: return@launch
            val device = adapter?.bondedDevices?.firstOrNull { it.address == address } ?: return@launch
            if (host == null) connectDevice(device, auto = true)
        }
    }

    private fun connectDevice(device: BluetoothDevice, auto: Boolean = false) {
        val proxy = hid
        if (proxy == null || !registered) {
            setStatus(_state.value.status, "藍牙鍵盤尚未就緒，請稍候再試。")
            return
        }
        val current = host
        if (current != null && current.address != device.address) proxy.disconnect(current)
        _state.update {
            it.copy(
                status = HidStatus.CONNECTING,
                host = device.toHostInfo(),
                message = if (auto) "自動重連上次的電腦…" else null,
                messageIsError = false,
            )
        }
        val ok = runCatching { proxy.connect(device) }.getOrDefault(false)
        if (!ok) {
            setStatus(HidStatus.READY, "無法連線到 ${device.safeName()}。")
            return
        }
        startTimeout(CONNECT_TIMEOUT_MS) {
            if (_state.value.status == HidStatus.CONNECTING) {
                _state.update {
                    it.copy(
                        status = HidStatus.READY,
                        host = null,
                        message = "連線逾時：請確認電腦已開機、藍牙已開啟，且電腦上仍保留與此手機的配對。",
                        messageIsError = true,
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 鍵盤
    // ------------------------------------------------------------------

    /** 只在排入時的同一次連線內執行；斷線後殘留的操作直接丟棄，重新連線也不補送。 */
    private fun enqueue(action: suspend () -> Unit) {
        val session = connectionSession.get()
        actions.trySend { if (session == connectionSession.get()) action() }
    }

    private fun dropPendingInput() {
        connectionSession.incrementAndGet()
        pendingDx.set(0)
        pendingDy.set(0)
        pendingWheel.set(0)
        actions.trySend { heldKeys.clear() }
    }

    /** 按一下（含組合鍵）。 */
    fun tap(stroke: KeyStroke) = tap(stroke.modifiers, stroke.key)

    override fun tap(modifiers: Int, key: Int) {
        if (!isConnected) return
        enqueue { pressRelease(modifiers, key) }
    }

    /** 按住一個鍵，直到 keyUp。連續輸入由電腦端處理，跟實體鍵盤一樣。 */
    override fun keyDown(modifiers: Int, key: Int) {
        if (!isConnected) return
        enqueue { sendAll(heldKeys.press(modifiers, key)) }
    }

    override fun keyUp(key: Int) {
        enqueue { sendAll(heldKeys.release(key)) }
    }

    override fun releaseAllKeys() {
        enqueue { sendAll(heldKeys.clear()) }
    }

    private suspend fun sendAll(reports: List<KeyReport>) {
        for (r in reports) {
            sendKeyboard(r.modifiers, *r.keys.toIntArray())
            delay(KEY_STEP_MS)
        }
    }

    /** 連按 Backspace。 */
    override fun backspace(count: Int) {
        repeat(count) { tap(Mod.NONE, Key.BACKSPACE) }
    }

    /**
     * 逐字送出英數符號。主機 CapsLock 開啟時會自動補償大小寫。
     * @return 被略過（無法用美式鍵盤打出）的字元數
     */
    override fun typeText(text: String): Int {
        var skipped = 0
        for (c in text) {
            val stroke = HidKeyCodes.forChar(c)
            if (stroke == null) {
                skipped++
                continue
            }
            if (!isConnected) continue
            enqueue {
                var mods = stroke.modifiers
                if (c.isLetter() && _state.value.capsLock == true) mods = mods xor Mod.SHIFT
                pressRelease(mods, stroke.key)
            }
        }
        return skipped
    }

    private suspend fun pressRelease(modifiers: Int, key: Int) {
        sendAll(heldKeys.clear())
        if (modifiers != 0 && key != 0) {
            // 先按住修飾鍵，再按主鍵：Ctrl+Alt+Del 等組合更穩定
            sendKeyboard(modifiers, 0)
            delay(KEY_STEP_MS)
        }
        sendKeyboard(modifiers, key)
        delay(KEY_HOLD_MS)
        if (modifiers != 0 && key != 0) {
            sendKeyboard(modifiers, 0)
            delay(KEY_STEP_MS)
        }
        sendKeyboard(0, 0)
        delay(KEY_GAP_MS)
    }

    /** 藍牙忙碌時會送失敗；漏掉「放開」會讓電腦一直重複輸入，所以要重試。 */
    private suspend fun sendKeyboard(modifiers: Int, vararg keys: Int) {
        val report = ByteArray(HidDescriptor.KEYBOARD_REPORT_SIZE)
        report[0] = modifiers.toByte()
        keys.forEachIndexed { i, key -> report[2 + i] = key.toByte() }
        repeat(SEND_ATTEMPTS) {
            val proxy = hid ?: return
            val h = host ?: return
            if (proxy.sendReport(h, HidDescriptor.ID_KEYBOARD.toInt(), report)) return
            delay(KEY_STEP_MS)
        }
        Log.w(TAG, "keyboard report dropped")
    }

    // ------------------------------------------------------------------
    // 滑鼠
    // ------------------------------------------------------------------

    override fun moveMouse(dx: Int, dy: Int) {
        if (!isConnected || (dx == 0 && dy == 0)) return
        pendingDx.addAndGet(dx)
        pendingDy.addAndGet(dy)
        mouseSignal.trySend(Unit)
    }

    /** @param notches 正值 = 往上捲。 */
    override fun scroll(notches: Int) {
        if (!isConnected || notches == 0) return
        pendingWheel.addAndGet(notches)
        mouseSignal.trySend(Unit)
    }

    override fun click(button: Int) {
        if (!isConnected) return
        enqueue {
            mouseButtons = mouseButtons or button
            sendMouseButtons()
            delay(CLICK_HOLD_MS)
            mouseButtons = mouseButtons and button.inv()
            sendMouseButtons()
            delay(KEY_GAP_MS)
        }
    }

    override fun mouseDown(button: Int) {
        if (!isConnected) return
        enqueue {
            mouseButtons = mouseButtons or button
            sendMouseButtons()
        }
    }

    override fun mouseUp(button: Int) {
        enqueue {
            mouseButtons = mouseButtons and button.inv()
            sendMouseButtons()
        }
    }

    /** 漏送「放開」會讓電腦卡在拖曳，所以忙碌時重試。 */
    private suspend fun sendMouseButtons() {
        repeat(SEND_ATTEMPTS) {
            if (!isConnected || sendMouse(0, 0, 0)) return
            delay(KEY_STEP_MS)
        }
    }

    private suspend fun mouseLoop() {
        for (signal in mouseSignal) {
            while (true) {
                val dx = pendingDx.getAndSet(0)
                val dy = pendingDy.getAndSet(0)
                val wheel = pendingWheel.getAndSet(0)
                if (dx == 0 && dy == 0 && wheel == 0) break
                val cx = dx.coerceIn(-127, 127)
                val cy = dy.coerceIn(-127, 127)
                val cw = wheel.coerceIn(-127, 127)
                // 超過單次上限的部分留到下一輪
                if (dx != cx) pendingDx.addAndGet(dx - cx)
                if (dy != cy) pendingDy.addAndGet(dy - cy)
                if (wheel != cw) pendingWheel.addAndGet(wheel - cw)
                runCatching { sendMouse(cx, cy, cw) }
                delay(MOUSE_INTERVAL_MS)
            }
        }
    }

    private fun sendMouse(dx: Int, dy: Int, wheel: Int): Boolean {
        val proxy = hid ?: return false
        val h = host ?: return false
        val report = byteArrayOf(mouseButtons.toByte(), dx.toByte(), dy.toByte(), wheel.toByte())
        return proxy.sendReport(h, HidDescriptor.ID_MOUSE.toInt(), report)
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    fun hasPermissions(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return listOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        ).all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

    private fun setStatus(status: HidStatus, message: String? = null) {
        _state.update {
            it.copy(
                status = status,
                message = message,
                messageIsError = message != null &&
                    status in listOf(HidStatus.READY, HidStatus.ERROR, HidStatus.UNSUPPORTED),
                host = if (status == HidStatus.CONNECTED || status == HidStatus.CONNECTING) it.host else null,
            )
        }
    }

    private fun startTimeout(ms: Long, block: () -> Unit) {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(ms)
            block()
        }
    }

    private fun BluetoothDevice.safeName(): String =
        runCatching { name }.getOrNull()?.takeIf { it.isNotBlank() } ?: address

    private fun BluetoothDevice.toHostInfo(): HostInfo {
        val major = runCatching { bluetoothClass?.majorDeviceClass }.getOrNull()
        return HostInfo(
            name = safeName(),
            address = address,
            isComputer = major == BluetoothClass.Device.Major.COMPUTER,
        )
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                    releaseProfile()
                    setStatus(HidStatus.BLUETOOTH_OFF, "手機藍牙已關閉。")
                }
                BluetoothAdapter.STATE_ON -> if (started) initProfile()
            }
        }
    }

    private fun registerBluetoothReceiver() {
        if (receiverRegistered) return
        ContextCompat.registerReceiver(
            context,
            bluetoothReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    private fun unregisterBluetoothReceiver() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(bluetoothReceiver) }
        receiverRegistered = false
    }

    companion object {
        private const val TAG = "HidController"
        private const val PAUSED_MESSAGE = "已中斷連線，電腦不會自動連回。要用時再按「連線到電腦」。"
        private const val SDP_NAME = "Kiosk Remote Keyboard+Mouse"
        private const val SDP_DESCRIPTION = "Android HID keyboard and mouse"
        private const val SDP_PROVIDER = "KioskRemote"

        private const val KEY_HOLD_MS = 20L
        private const val KEY_STEP_MS = 15L
        private const val SEND_ATTEMPTS = 5
        private const val KEY_GAP_MS = 10L
        private const val CLICK_HOLD_MS = 25L
        private const val MOUSE_INTERVAL_MS = 8L
        private const val RECONNECT_INTERVAL_MS = 20_000L
        private const val RECONNECT_ATTEMPTS = 15
        private const val MAX_REREGISTER = 3
        private const val REGISTER_TIMEOUT_MS = 8_000L
        private const val CONNECT_TIMEOUT_MS = 15_000L
    }
}
