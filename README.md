# 九巴到站通 (KmbEtaApp)

原生 Android 應用程式（Kotlin + Jetpack Compose / Material 3，無 WebView），提供香港九巴及聯營路線實時到站時間、方向及特別班次切換、班次時間表、分段車資與 GPS 最近車站查詢。介面採用繁體中文（`zh-HK`）並支援深色模式。

## 系統需求

- Android 8.0 或以上（`minSdk 26`，`targetSdk 34`）
- 網絡連線（查詢公開開放數據 API）

## 主要功能

1. **實時到站時間**：輸入九巴路線編號（如 `307`、`74X`、`E41`、`73X`、`271`），顯示所有車站及最多下 3 班車到站時間（分鐘＋鐘點），每 30 秒自動更新，並提供手動更新掣及「最後更新」時間。
2. **方向與特別班次切換**：清楚標示「常規班次／特別班次」，支援同一路線多個方向及 `service_type`（例如 `307` 往 `上環（永吉街）` 特別班次）。
3. **聯營路線合併城巴班次**：透過座標配對（200 米內最近），自動合併九巴與城巴 ETA 並排序顯示，略過城巴「九巴時段」空白佔位記錄；城巴 API 無法連線時自動退回只顯示九巴。
4. **班次時間表與車資**：按平日／星期六／星期日及公眾假期分組顯示頭班、尾班與班距，並標示今日適用及現時時段；顯示全程車資及各上車站分段收費。聯營路線特別班次支援自動由九巴＋城巴合併記錄讀取時間表及車資。
5. **GPS 最近車站**：僅在點擊「📍 最近車站」時才請求定位權限，以 Haversine 距離找出最近車站並自動捲動及標示距離。
6. **Google Maps 步行導航**：點擊車站名稱即開啟 Google Maps 步行路線至該車站。
7. **收藏與最近搜尋**：本機儲存收藏路線及最近搜尋紀錄，並設快速路線掣（`307`、`74X`、`E41`、`73X`、`271`）。
8. **巴士站牌風格介面**：頂部為白底紅邊圓角站牌、粗宋體標題、黃色分隔線；提供浮動「↑ 回到頂部」掣快速返回並選取路線輸入框。

## 數據來源（公開 API，無需 API Key）

- 九巴開放數據：`https://data.etabus.gov.hk/v1/transport/kmb/`
- 城巴開放數據：`https://rt.data.gov.hk/v2/transport/citybus/`
- 班次時間表與車資：`https://data.hkbus.app/routeFareList.min.json`

## 下載與安裝（Xiaomi 手機）

1. 直接下載 [KmbEtaTracker-v1.0.0-debug.apk](https://github.com/jasonfungfung/KmbEtaApp/raw/apk-releases/KmbEtaTracker-v1.0.0-debug.apk)（亦可在 **Releases** 頁面找到）。
2. 在 Xiaomi 手機的「檔案管理」開啟 APK 並允許安裝未知來源應用即可安裝。
3. 或透過 USB 使用 `adb install -r KmbEtaTracker-v1.0.0-debug.apk` 安裝。

## 本地編譯

使用 Android Studio 開啟此資料夾，或在終端機執行：

```bash
./gradlew assembleDebug
```

Debug APK 輸出位置：`app/build/outputs/apk/debug/app-debug.apk`
