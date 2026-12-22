package com.kioskremote.bthid

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.kioskremote.bthid.bluetooth.BtPermissions
import com.kioskremote.bthid.bluetooth.HidService
import com.kioskremote.bthid.bluetooth.HidStatus
import com.kioskremote.bthid.data.AppSettings
import com.kioskremote.bthid.data.UpdateChecker
import com.kioskremote.bthid.data.UpdateInstaller
import com.kioskremote.bthid.ui.MainActions
import com.kioskremote.bthid.ui.MainScreen
import com.kioskremote.bthid.ui.theme.KioskRemoteTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app get() = application as KioskRemoteApp

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            startIfReady()
        }

    private val enableBluetoothLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            startIfReady()
        }

    private val discoverableLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_CANCELED) {
                Toast.makeText(this, "已取消可被搜尋", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    this,
                    "手機可被搜尋 ${result.resultCode} 秒，請在電腦「新增藍牙裝置」中選擇此手機",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 頂端是品牌綠，狀態列圖示固定用白色
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))

        val actions = MainActions(
            requestPermissions = ::requestPermissions,
            openAppSettings = ::openAppSettings,
            enableBluetooth = ::enableBluetooth,
            startService = ::startIfReady,
            makeDiscoverable = ::makeDiscoverable,
            connect = { app.hid.connect(it) },
            disconnect = { app.hid.disconnect() },
            bondedHosts = { app.hid.bondedHosts() },
            setSensitivity = { v -> lifecycleScope.launch { app.settings.setSensitivity(v) } },
            setReverseScroll = { v -> lifecycleScope.launch { app.settings.setReverseScroll(v) } },
            checkUpdate = { UpdateChecker.check(BuildConfig.VERSION_NAME) },
            installUpdate = UpdateInstaller(this)::downloadAndInstall,
        )

        setContent {
            val state by app.hid.state.collectAsStateWithLifecycle()
            val settings by app.settings.settings.collectAsStateWithLifecycle(AppSettings())
            KioskRemoteTheme {
                MainScreen(
                    state = state,
                    settings = settings,
                    input = app.hid,
                    shortcuts = app.shortcuts,
                    actions = actions,
                )
            }
        }

        requestPermissions()
    }

    override fun onResume() {
        super.onResume()
        // 從系統設定回來時重新檢查權限/藍牙狀態
        if (app.hid.state.value.status in listOf(HidStatus.NO_PERMISSION, HidStatus.BLUETOOTH_OFF, HidStatus.CHECKING)) {
            startIfReady()
        }
    }

    private fun requestPermissions() {
        val missing = BtPermissions.missing(this, BtPermissions.required() + BtPermissions.optional())
        if (missing.isEmpty()) startIfReady() else permissionLauncher.launch(missing.toTypedArray())
    }

    /** 權限與藍牙都 OK 才啟動前景服務（Android 14 起前景服務需要藍牙權限）。 */
    private fun startIfReady() {
        val hid = app.hid
        hid.evaluate()
        val status = hid.state.value.status
        if (status == HidStatus.UNSUPPORTED || status == HidStatus.NO_PERMISSION || status == HidStatus.BLUETOOTH_OFF) {
            return
        }
        HidService.start(this)
    }

    private fun enableBluetooth() {
        runCatching {
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }.onFailure {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    private fun makeDiscoverable() {
        // 中斷後手機不是藍牙鍵盤，要先恢復，電腦才認得出來
        app.hid.resume()
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
        runCatching { discoverableLauncher.launch(intent) }
            .onFailure { Toast.makeText(this, "無法開啟可被搜尋模式", Toast.LENGTH_SHORT).show() }
    }

    private fun openAppSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        )
    }
}
