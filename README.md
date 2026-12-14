# 訂單雷達 Android v1.0（原始碼原型）

## 目前包含
- 原生 Android / Kotlin 專案
- 多組過濾條件新增、編輯、暫停、刪除
- 出發地及目的地多關鍵字（同欄位關鍵字 OR；出發地欄與目的地欄必須同時命中）
- 乘車日期區間、每日時間範圍、價格上下限
- 缺少日期、時間或價格時不通知
- LINE Android 通知監聽及符合條件後本機推播
- 以通知文字雜湊做基本去重

## 建置
使用 Android Studio 開啟此資料夾，使用 JDK 17，安裝 Android SDK 35，Sync Gradle 後 Build APK。

## 安裝後設定
1. 開啟 App，按「開啟 LINE 通知存取權」，在 Android 設定中授權「訂單雷達」。
2. 允許訂單雷達發送通知。
3. 在 LINE 中允許相關群組通知，並開啟訊息預覽。
4. 新增至少一組條件。

## 重要限制 / 尚待加強
- Android NotificationListenerService 只能讀取 LINE 實際發佈到通知欄的內容；不等於讀取完整聊天室。靜音群組、隱藏預覽、截斷通知、LINE 通知合併都可能造成漏訊息。
- 目前 v1.0 是可供工程師接續的原型，使用關鍵字與規則式抽取，不是完整 AI 語意模型。地址方向、日期格式、價格格式等仍需以真實訂單樣本測試調整。
- 價格解析目前是簡化規則，可能把電話、航班號或其他數字誤判成價格；正式上線前應增加價格上下文判斷及人工測試集。
- 日期解析主要支援 YYYY-MM-DD / YYYY/MM/DD / YYYY.MM.DD；目前未完整支援民國年、只有月日、跨午夜時間區間、同一訊息多筆訂單及通知合併展開。
- 去重目前以訊息內容雜湊為基礎，尚非真正訂單語意去重。
- 此原型尚未提供匯出/備份、歷史訂單頁、群組白名單、電池背景執行最佳化及完整錯誤回報。
- LINE Android 套件名稱目前按常見正式版 `com.linecorp.LG` 過濾；不同地區/版本需實機確認。

## 隱私
本原型不會把訊息傳送到外部 AI 服務；符合判斷及推播均在手機本機完成。通知監聽權限可在 Android 系統設定中隨時撤銷。

## v1.1 parser update (offline-first)

- Added `OrderParser` to split one LINE notification into separate order blocks using order labels such as `A5`, `B1`, `B2`.
- Supports date lines such as `12/15`, `12 / 16`, full Gregorian dates, and ROC year dates (e.g. `115/12/16`).
- A date banner such as `==== 12 / 16 ====` is inherited by following order blocks until another date banner appears.
- Parses the time and fare inside each individual order block, including fare forms such as `現金1800$`, `現金700$`, `NT$1,800`, and `1,800元`.
- Each parsed order is matched independently; a missing date, time, or price does not pass a rule.
- Pickup/dropoff direction maps the airport endpoint to common Taoyuan Airport aliases and the listed address to the other endpoint.

Important: this update is an offline deterministic parser foundation, not a bundled neural AI model. No LINE text is sent to a cloud service. A genuine on-device language model can be added later, but it requires selecting and bundling a compatible model/runtime and testing its memory and performance on the target phone.

Build validation: the parser source was compiled and exercised with a representative multi-order sample. A full Android APK build has not yet been run in this environment; use the included GitHub Actions workflow to build the APK.
