# 照顧看得見（家庭照顧者 App）— 第二組

依「USR 場域需求探索報告」與「家庭照顧者 App 需求規格書」實作的 Android App（Kotlin，minSdk 24）。
核心理念：**讓照顧被看見**。照顧者一鍵記錄，紀錄自動變成家人看得到的週報與班表；長照資訊放在只有照顧者看得到的私人區。

## 功能對照

| 模組 | 內容 | 程式 |
|---|---|---|
| M01 一鍵照顧紀錄 | 半夜起來固定最上方（白天顯示昨晚幾次）、10 秒撤銷、震動回饋、「其他」選單＋語音備註（錄音檔同步到雲端）、今日時間軸（改時間／刪除） | `HomeActivity`、`TodayActivity` |
| M01 今日進度 | 定時項目進度格（綠＝完成顯示時間、橘＝該做了、灰＝還沒到）、換尿布／翻身計時卡（超過間隔變橘）、每日例行設定（勾選項目與時段）；家人端唯讀、不顯示橘色 | `TodayProgress`、`Routine`、`RoutineActivity` |
| M01 夜間模式 | 22:00–06:00（可調）自動切換深色放大畫面，按鈕集中在拇指區，不顯示次數（FR-01-14） | `HomeActivity.renderNight()` |
| M02 週報 | 預設上週、各項次數長條圖（點開看每日）、每晚半夜起來折線圖、與前週比較、朗讀、中／越切換、分享 LINE 圖片、過去 8 週；不比較家人誰做得多 | `WeeklyActivity`、`WeekStats` |
| M03 家人群組 | 6 碼邀請碼（7 天到期、重新產生舊碼失效）、LINE 分享、成員移除；家人只需選稱呼 | `GroupActivity`、`RoleActivity` |
| M04 班表 | 週／月檢視、發布需要人手（多日期＋時段、每週重複）、一鍵認領、前一天 20:00 提醒、3 天內無人認領可再提醒一次、24 小時前可取消、加入手機行事曆 | `ScheduleActivity`、`PublishSlotActivity`、`SlotDetailActivity` |
| M05 疲勞提醒 | 連續 7 晚 ≥2 次半夜起來，或單一項目單日超過該項目的自訂上限（不加總）；只對照顧者顯示、推播內容只寫「你有一則新提醒」、知道了 3 天不再提醒 | `Fatigue`、`HomeActivity.fatigueCard()` |
| M06 私人長照小幫手 | 四大類服務白話說明＋逐段朗讀、「我適合哪些服務？」問答、術語小辭典、一鍵撥 1966、4 位數密碼／指紋上鎖 | `HelperActivity`、`ServiceDetailActivity`、`PrivateLock` |
| M07 多語與語音 | 中文／越南文（每人各自選）、手機內建 TTS 朗讀、圖示＋短字按鈕 | `res/values`、`res/values-vi`、`Tts` |
| M08 喘息服務說明卡（Should） | 以 LINE 圖卡或 App 群組分享給家人 | `RespiteCard` |
| M09 交接筆記（Should） | 習慣／用藥／注意事項，範本句勾選；家人唯讀 | `HandoverActivity` |
| M12、M13 | 首次語言選擇、角色選擇、設定（語言、字級、夜間時段、上限、通知、上鎖、長輩稱呼） | `LanguageActivity`、`RoleActivity`、`SettingsActivity` |

未實作：M10 用藥提醒、M11 匿名交流區（Could），以及規格書第 10 節的 Won't 項目。

## 兩種模式

App 會依 `app/google-services.json` 是否存在，自動切換模式：

| | 單機示範版（沒有該檔） | 雲端同步版（有該檔） |
|---|---|---|
| 資料 | 只存在這支手機（SQLite） | 存在本機，同時同步到 Firebase Firestore |
| 家人加入 | 同一支手機模擬多位使用者（設定 › 切換使用者） | 家人在**自己的手機**輸入 6 碼邀請碼 |
| 通知 | 標題加「給〇〇」方便展示 | 寫進對方的通知佇列，對方手機跳出（App 開著即時；關著約 15 分鐘內） |

- 「設定 › 產生兩週範例紀錄」可快速產生資料，展示週報與疲勞提醒。
- 私人區設定（`private_local`）和語音備忘錄**永遠只存本機**，不會上傳（NFR-09）。
- 沒網路時照樣可記錄，連上後自動補傳；「認領時段」需要網路（用交易避免兩人同時認領）。

## 串接 Firebase（雲端同步）

免費的 Spark 方案就夠用，不需要 Cloud Functions。

1. 到 <https://console.firebase.google.com> 建立專案（Google Analytics 可關閉）。
2. 專案首頁 › 新增應用程式 › Android，套件名稱填 `com.example.applicationfinal`，下載 `google-services.json`，放到 `app/` 資料夾。
3. Build › Authentication › 開始使用 › Sign-in method › 啟用 **匿名（Anonymous）**。
4. Build › Firestore Database › 建立資料庫（位置建議 `asia-east1` 台灣），以**正式版模式**啟動。
5. Firestore › 規則（Rules）› 貼上專案根目錄 `firestore.rules` 的全部內容 › 發布。
6. 重新建置 App。設定頁最上方顯示「雲端同步中」就成功了。

資料結構：`invites/{6碼}` 對應群組；`groups/{gid}` 底下有 `members`（登入身分）、`users`、`records`、`slots`、`notes`、`shared`、`series_skip`、`notifs`。
安全規則確保只有群組成員能讀寫，外人只能用正確且未過期的邀請碼加入。

### 在電腦上用 Firebase 模擬器測試（選用）

```
firebase emulators:start --only auth,firestore      # 需先放一份 google-services.json
adb reverse tcp:8080 tcp:8080 && adb reverse tcp:9099 tcp:9099
./gradlew installDebug -PuseEmulator=true
```

## 待小組確認

- 長照四大類與白話文案（`res/values/arrays.xml`）需以衛福部與嘉義縣市長照管理中心最新資料核對，並請照管專員審閱。
- 越南文翻譯（`res/values-vi`）建議請越南語母語者（新住民家庭服務中心）校對。
- 家人接手時是否能幫忙記錄（規格書第 2 節補充說明）目前未開放。

## 建置

用 Android Studio 開啟專案後執行，或：

```
./gradlew assembleDebug        # APK 在 app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # 單元測試
```
