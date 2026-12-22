# 展場遙控（BT Kiosk Remote）

把 Android 手機變成 **藍牙鍵盤＋滑鼠**，用來操作展場的 Windows 展覽機（kiosk），電腦端**不用裝任何軟體**。

- 手機需為 **Android 9 以上**，且系統支援「藍牙 HID 裝置模式」（`BluetoothHidDevice`）。
  App 開啟時會自動檢查，不支援會直接顯示提示。
- 電腦端：任何有藍牙的 Windows 10/11 電腦，會把手機當成一般藍牙鍵盤＋滑鼠。

## 目前進度

| 階段 | 內容 | 狀態 |
|---|---|---|
| 1 | 藍牙核心、模式一（觸控板＋英數輸入＋常用鍵） | ✅ 完成，已實機測試 |
| 2 | 模式三：快捷大按鈕（可自訂、多組設定） | ✅ 完成，待實機測試 |
| 3 | 模式二：完整 QWERTY 鍵盤（配合注音輸入法） | ✅ 完成，待實機測試 |

---

## 一、編譯 APK

### 方法 A：Android Studio（推薦）

1. 安裝 Android Studio，第一次開啟時選 **Standard**，並同意 SDK 授權，等它下載完 SDK。
2. **File → Open**，選這個資料夾 `bt-kiosk-remote`。
3. 等右下角 Gradle 同步完成（第一次需要幾分鐘下載套件）。
4. 選單 **Build → Build App Bundle(s) / APK(s) → Build APK(s)**。
5. 完成後按通知中的 **locate**，APK 位在：
   `app\build\outputs\apk\debug\app-debug.apk`

### 方法 B：命令列

```powershell
cd bt-kiosk-remote
.\gradlew.bat assembleDebug
```

需要先設好 `JAVA_HOME`（可用 Android Studio 內附的 `C:\Program Files\Android\Android Studio\jbr`），以及 Android SDK 位置（`local.properties` 中的 `sdk.dir`，用 Android Studio 開過一次專案就會自動產生）。

### 方法 C：GitHub Actions（備用）

把專案推到 GitHub 後，每次 push 都會自動編譯。到 repo 的 **Actions → Build APK → 最新一次執行 → Artifacts**，下載 `kiosk-remote-debug-apk`（是一個 zip，裡面是 APK）。
也可以在 Actions 頁面按 **Run workflow** 手動觸發。

---

## 二、安裝到手機

### 方法 A：直接傳 APK

1. 把 `app-debug.apk` 用 LINE / Google Drive / USB 傳到手機。
2. 在手機上點開 APK。
3. 若出現「基於安全性考量，你的手機已設為封鎖不明來源的應用程式」→ 按 **設定**，允許該來源（例如「檔案」或「LINE」）安裝 → 返回再按 **安裝**。

### 方法 B：adb install

1. 手機開啟 **開發人員選項**（設定 → 關於手機 → 連點「版本號碼」7 次）→ 開啟 **USB 偵錯**。
2. 用 USB 線接電腦，手機跳出授權時按允許。
3. 執行：

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

（`-r` 表示覆蓋安裝，更新版本時用。）

---

## 三、第一次跟展覽機配對

> 只需要做一次。之後打開 App 會自動重連上次那台電腦。

1. 手機開啟 App，允許「附近的裝置」與通知權限。
2. 狀態顯示「未連線」後，按 **讓電腦搜尋到我 ›**，在系統對話框按「允許」（手機會可被搜尋 5 分鐘）。
3. 在展覽機上：**設定 → 藍牙與裝置 → 新增裝置 → 藍牙**。
   - 如果 kiosk 程式擋住畫面，可先接一般 USB 鍵盤滑鼠完成這一次配對。
4. 清單中點選你的手機名稱。
5. 電腦與手機會顯示同一組配對碼，兩邊都按 **確認 / 配對**。
6. 配對後電腦通常會自動連上，App 上方會顯示電腦名稱和「已連線」。
   若沒有自動連上，按 **連線到電腦**，選這台電腦。

### 之後的使用

- 打開 App → 自動重連上次的電腦。
- 展覽機重啟或意外斷線時，App 會每 20 秒自動重試，持續約 5 分鐘。自己按「中斷連線」時，手機會暫停當藍牙鍵盤，電腦也連不回來；要用時按「連線到電腦」即可恢復。
- 不再使用時，請在電腦「設定 → 藍牙與裝置」移除這支手機，否則電腦會一直嘗試連線。
- 也可以隨時按 **連線到電腦** 切換到另一台。
- App 切到背景也不會斷線（通知列會顯示「展場遙控」）。通知上的 **停止** 可完全關閉。

### 連不上時

- 確認電腦藍牙有開、電腦沒有在睡眠。
- 在電腦「藍牙與裝置」裡刪除手機，手機的藍牙設定裡也「取消配對」電腦，再從第 2 步重新配對一次。
- 部分手機（某些廠牌的客製系統）關閉了 HID 裝置模式，App 會顯示「此手機不支援」，這種情況只能換手機。

---

## 四、模式一：觸控板＋英數輸入

| 操作 | 動作 |
|---|---|
| 單指滑動 | 移動游標 |
| 單指點一下 | 左鍵 |
| 雙指點一下 | 右鍵 |
| 雙指上下滑 | 捲動 |
| 下方「左鍵」按住 | 拖曳 |

- **靈敏度、捲動方向**：右上角齒輪。
- **英數輸入框**：手機輸入法打的英數符號會即時送到電腦（適合打 Wi-Fi 密碼）。
  - 送出時一律用美式鍵盤按鍵碼，中文、emoji 會被略過。
  - ⚠️ 如果電腦停在 **注音「中」模式**，打出的會是注音符號。請先按 **中 / 英** 切到英文模式。
  - 電腦的 CapsLock 開著時，App 會自動校正大小寫。
- **常用鍵**：Esc、Tab、方向鍵、Win、中 / 英（單按 Shift）。
- **更多組合鍵 ›**：Alt+F4、Ctrl+Shift+Q、Win+X、Ctrl+Alt+Del。

---

## 五、模式三：快捷按鈕

畫面只有大按鈕，預設一組 F2、F4、F5。

| 操作 | 動作 |
|---|---|
| 點一下按鈕 | 送出按鍵 |
| 長按按鈕 | 編輯名稱、顏色、按鍵、位置，或刪除 |
| 「＋ 新增按鈕」 | 加一顆新按鈕 |
| 點左上的組名 | 選擇另一組 |
| 上方「管理」 | 新增、複製、重新命名、刪除一組 |

- 按鍵可以是 Ctrl／Shift／Alt／Win 加任意鍵，也可以只選修飾鍵（例如只按 Win）。
- 還沒連線時也可以先編輯；點按鈕不會送出。
- 設定存在手機裡。更新 APK 會保留，解除安裝則會清掉。

---

## 六、模式二：實體鍵盤

畫面上是完整鍵盤，每個鍵同時標出英文和注音。送出的是實體按鍵碼，中文由**電腦的注音輸入法**組字，所以選字視窗會出現在電腦螢幕上。

| 操作 | 動作 |
|---|---|
| 按住一個鍵 | 連續輸入，跟實體鍵盤一樣 |
| 點一下 Shift／Ctrl／Alt／Win | 變綠色，套用到下一個鍵；再點一次取消 |
| 按住 Shift 等鍵，另一指按其他鍵 | 組合鍵 |
| 連點兩下 Win | 打開開始功能表 |
| 中/英 | 單按 Shift，切換注音的中文／英文 |
| Ctrl+Space | 開關輸入法 |

- 打中文：先切到注音「中」模式，依鍵面上的注音輸入，一聲按 Space，選字用 ↓ 和方向鍵，最後按 ⏎。
- 注音排列需使用 Windows 預設的「標準」鍵盤配置。
- 直拿時鍵盤上方有一塊觸控板，手勢和左右鍵與「觸控板」分頁相同；橫放時高度不足，不顯示觸控板。
- 手機橫放時會改成跟實體鍵盤一樣的排列，按鍵比較寬。

---

## 專案結構

```
app/src/main/java/com/kioskremote/bthid/
├─ KioskRemoteApp.kt          全域 HidController / 設定
├─ MainActivity.kt            權限、開藍牙、可被搜尋、啟動服務
├─ bluetooth/
│  ├─ HidDescriptor.kt        HID 報告描述（鍵盤 ID 1、滑鼠 ID 2）
│  ├─ HidKeyCodes.kt          HID 按鍵碼與字元對照
│  ├─ HeldKeys.kt             按住中的鍵與送出順序
│  ├─ HidController.kt        註冊/連線/重連/送報告
│  ├─ HidService.kt           前景服務（背景不斷線）
│  └─ BtPermissions.kt        權限清單
├─ data/
│  ├─ SettingsRepository.kt   靈敏度、捲動方向、上次電腦（DataStore）
│  ├─ ShortcutRepository.kt   快捷按鈕（JSON，存在 DataStore）
│  └─ model/Shortcuts.kt      按鈕、按鈕組、可選按鍵清單
└─ ui/
   ├─ theme/Theme.kt          Design System：色票、尺寸、圓角、字級（深淺色）
   ├─ components/             共用元件：黃色主按鈕、文字動作、鍵帽
   └─ touchpad, textinput, keyboard, shortcuts
```

## 更新 App

設定（右上角齒輪）會顯示「目前版本」，並到本專案的 GitHub Releases 查有沒有新版。有新版時點「更新到 V…」，App 會下載並開啟系統安裝畫面。第一次更新時，Android 會要求允許本 App「安裝不明應用程式」。

發布新版：

1. 調高 `app/build.gradle.kts` 的 `versionCode` 和 `versionName`。
2. 用**同一台電腦**執行 `.\gradlew.bat assembleRelease`，APK 在 `app/build/outputs/apk/release/`。簽章金鑰是這台電腦的 debug 金鑰，換電腦或用 GitHub Actions 編譯的 APK 無法覆蓋安裝。
3. 在 GitHub 建立 Release，標籤用 `v1.1.0` 這種格式，並附上 APK。

## 測試

```powershell
.\gradlew.bat testDebugUnitTest            # 按鍵順序與鍵盤配置
.\gradlew.bat connectedDebugAndroidTest    # 需接手機或模擬器：手勢、按鍵、連線狀態
```

`connectedDebugAndroidTest` 結束後會移除 App，請勿在已設定好快捷鍵的手機上執行。

介面依甜蜜蘇打 UI 規範實作，與設計稿的比對圖在 [docs/ui](docs/ui)。

APK 使用 debug 金鑰簽章，適合自行側載安裝。
