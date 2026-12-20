# 遊台北 YoTaipei

台北在地旅遊與生活 App。一份 Kotlin 程式碼同時輸出網頁版（Kotlin/Wasm，https://yotp.huhm.cc）與 Android APK；後端是 Cloudflare Pages Functions + Cron Worker，資料存在 Turso。

## 功能

| 類別 | 內容 |
|---|---|
| 帳號 | Email＋使用者名稱＋密碼註冊登入（PBKDF2）、修改密碼、刪除帳號（含所有資料）、隱私權政策與服務條款 |
| 探索 | 585 筆店家景點（`database/source/taipei_500_places.md` 解析＋補齊飯店、夜市攤位）；營業中、商圈、捷運線、預算、無障礙、親子、素食、24 小時等篩選；自動定位排序 |
| 店家 | 營業時間解析、即時營業狀態、回報（營業中／歇業／排隊長短／只收現金／行動支付／線上或現場候位）、收藏、打卡、分享、語音導覽 |
| 串文 | 類 Threads：首頁／追蹤動態、回覆串、引用、轉發、按讚、追蹤、圖片；輸入地址或店名自動比對店家資料庫 |
| 交通 | 最近捷運站到站倒數（30 秒更新）、路線狀態、公車預估到站、YouBike、下車提醒鬧鐘、停車場空位作為人潮參考 |
| 天氣 | 中央氣象署每 10 分鐘同步，逐時降雨機率；下雨時主動推薦室內、地下街與騎樓路線 |
| 主題玩法 | 主題懶人包、轉盤、抽卡、城市誌文章（可朗讀）、風格街區 |
| 夜市 | 11 座夜市攤位清單、排隊熱點、營業回報、自行新增攤位 |
| 生活設施 | 一鍵找公廁、飲水機、哺乳室、無障礙電梯、藥局、醫院、警察局 |
| 求助 | 緊急電話、外語友善醫院、24 小時藥局、失物招領、中英日韓求助大字卡 |
| 購物 | 退稅商店與流程、伴手禮保存期限 |
| 行程 | AI 排程（NVIDIA nemotron）、打卡軌跡地圖與分享卡、依航班或車次倒推出發時間（含市區預辦登機與行李限制） |
| 刊登 | 店家免費刊登只在網頁版提供，管理員審核 |
| 官方與管理 | 官方帳號 @yo.taipei（藍勾勾＋管理員）、串文檢舉、隱藏／刪除、會員認證與停權、公告推播、客服單 |
| 通知 | 回覆、按讚、轉發、引用、追蹤、官方公告；網頁版 PWA＋Web Push（VAPID 金鑰自動產生存在 Turso），Android 背景每 15 分鐘檢查 |
| 網址 | 每頁都有網址：`/toilet` `/support` `/about` `/changelog` `/notifications` `/admin` `/t/{id}` `/@{username}` `/place/{id}` 等 |

## 資料限制

- 置物櫃即時空位、捷運車廂擁擠度、市府路口影像目前沒有可公開使用的 API，App 不顯示假資料
- MD 檔中 19 筆沒有座標，只能用文字搜尋，不會出現在距離排序

## 架構

```
composeApp/      Kotlin Multiplatform + Compose（commonMain / androidMain / wasmJsMain）
backend/         Cloudflare Pages Functions（src/*.js）、Cron Worker、測試
database/        schema.sql、migrations、seed（MD 解析器與補充資料）
scripts/         fetch-fonts.py：CI 下載並子集化思源黑體（網頁版字型）
.github/workflows/ android-apk.yml、web-deploy.yml
```

## 部署

推到 `main` 會自動：

1. `web-deploy.yml`：跑後端測試、建置 Wasm、套用 Turso schema（資料變動時重新匯入店家）、部署 Pages 與 Cron Worker
2. `android-apk.yml`：建置簽章 APK 並發布到 GitHub Releases

選用：`OPENFUN_TOKEN`（歐噴資料庫 https://data.openfun.tw/user 免費申請，啟用 /metro 捷運全線到站、車廂擁擠度、遺失物）。

需要的 GitHub Secrets：`CLOUDFLARE_ACCOUNT_ID`、`CLOUDFLARE_API_TOKEN`、`TURSO_DATABASE_URL`、`TURSO_AUTH_TOKEN`、`ADMIN_TOKEN`、`CWA_API_KEY`、`TDX_CLIENT_ID`、`TDX_CLIENT_SECRET`、`NVIDIA_API_KEY`。

官方帳號：在 Repository variables 設 `OFFICIAL_EMAILS`（官方信箱），只有這個 Email 能註冊使用者名稱 `yo.taipei`，註冊後自動有藍勾勾與管理員權限；其他人不能註冊 `yo.taipei` 或相似名稱。
其他管理員：`ADMIN_EMAILS`（逗號分隔），或由 @yo.taipei 在管理後台指定。

## 本機開發

```bash
cd backend && npm ci && npm test
node database/seed/build.mjs          # 重新產生 seed.sql
python3 scripts/fetch-fonts.py        # 網頁版字型
./gradlew :composeApp:wasmJsBrowserDevelopmentRun
./gradlew :composeApp:assembleDebug
```

## 授權

程式碼 MIT。店家資料來自 OpenStreetMap（ODbL）與 Wikidata（CC0）。字型 Noto Sans TC / KR（SIL OFL 1.1）。
