# 用 GitHub 雲端編譯 APK（不需要在手機安裝編譯器）

1. 建立或登入 GitHub 帳號。
2. 建立一個新的 Private repository，名稱可用 `OrderRadar`。
3. 將本專案資料夾內的所有檔案及 `.github` 隱藏資料夾上傳到 repository 根目錄（要看得到 `settings.gradle`、`build.gradle`、`app/`、`.github/`）。
4. 開啟 repository 的 **Actions** 頁面，選擇 **Build OrderRadar APK**，按 **Run workflow**。若第一次推送到 `main`，也會自動執行。
5. 等待工作流程完成，打開該次執行紀錄，在 **Artifacts** 下載 `OrderRadar-debug-apk`。
6. 解壓縮後取得 `app-debug.apk`，傳到 Android 手機並安裝。Android 可能要求允許該來源安裝未知應用程式。

## 建置設定
- JDK 17
- Gradle 8.9
- Android SDK Platform 35 / Build Tools 35.0.0
- 建置命令：`gradle --no-daemon assembleDebug`

此流程只負責雲端編譯現有原型，不代表已完成真實 LINE 群組辨識測試。Debug APK 僅供測試，不是正式發布簽署版本。
