# 車機桌面 CarLauncher（ZQ9109 / Android 10 / 1920x720）

極輕量 Android Launcher：純 Kotlin + XML、零第三方函式庫、純黑底、GPS 車速、音樂控制、導航+測速一鍵雙開、離開桌面停 GPS 與刷新。

## 用平板 + GitHub Actions 編譯 APK（不用電腦）
1. 登入你自己的 GitHub 帳號（不要用 Muse 的信箱註冊，驗證碼與帳號要掌握在你手上），建一個新的 repository，例如 `car-launcher`。
2. 把這個資料夾裡的**所有檔案與資料夾**上傳到 repo 根目錄（GitHub 網頁版：Add file → Upload files；`.github` 資料夾也要一起上傳，workflow 才會跑）。注意：不要只上傳 zip，GitHub 不會自動解壓。
3. 上傳完成後到 repo 的 **Actions** 頁籤，點 **Build APK** → **Run workflow**（push 時也會自動跑）。
4. 等綠色勾勾完成，點進該次執行，在下方 **Artifacts** 下載 `car-launcher-apk`，解壓得到 `app-debug.apk`。
5. 把 APK 傳到車機安裝；按 Home 鍵選「車機桌面」並設為一律使用。想切回原廠桌面：設定 → 應用程式 → 預設應用程式 → 主畫面 App。

## 首次使用
- 長按【導航＋測速】：分別綁定導航 App 與測速 App；點擊時先開測速、1 秒後開導航。
- 長按【前車影像】：綁定前車影像 App。
- 長按音樂區：跳到通知存取權設定，開啟後才會顯示曲目名稱；沒開只顯示「音樂控制」，不影響播放控制。
- 首次回到桌面會要求定位權限，允許後才顯示 GPS 車速（無網路也可）。

## 已修正
- `onPause` 只移除時鐘刷新，不再清掉一鍵雙開的 1 秒延遲任務（否則測速一開、導航就被取消）。

## 說明
- debug APK 自帶簽名、自用足夠；之後改程式 push 就會自動重編。
- 常駐 RAM 是否低於 30MB 取決於車機 ROM，裝好後可用 `adb shell dumpsys meminfo com.example.carlauncher` 實測。
