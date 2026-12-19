# 遊台北 YoTaipei

16-bit 像素風的台北智慧城市旅遊與生活社群 App，涵蓋**台北市全區 12 個行政區**。
一份 Kotlin 程式碼同時輸出 **網頁版（Kotlin/Wasm）** 與 **Android APK**，後端跑在 **Cloudflare Pages Functions + Cron Worker**，資料存在 **Turso（libSQL）**。

| 功能 | 說明 |
|---|---|
| 探索地圖 | 原創像素台北 12 區互動地圖，點區域篩選景點／美食／住宿／活動；71 筆中英雙語圖鑑、雲端收藏夾、打卡 |
| 台北動態牆 | 像素拍立得貼文卡，依行政區與「踩點／美食／避雷／即時路況／天氣回報」篩選、按讚、留言、上傳照片或像素心情貼紙、關聯景點 |
| AI 排程 | **NVIDIA `nvidia/nemotron-3.5-lightning-30b-a3b`** 依天數、同行夥伴、興趣生成每日時間軸；只能選資料庫內的真實景點，可上下移動、替換、刪除並存到 Turso；沒有金鑰或 AI 出錯時自動改用內建規則引擎 |
| 即時交通 | 台北捷運 6 線狀態與列車到站、公車預估到站（TDX）、YouBike 2.0 即時車位（像素電力格） |
| 天氣優惠 | Cron Worker **每 10 分鐘**向中央氣象署同步 12 區預報＋自動站觀測，像素天氣動畫看板；降雨機率高時導遊「包仔」主動建議雨天室內備案；在地優惠券＋可掃描的 Code 39 像素核銷條碼；12 區 8-bit 紀念徽章 |
| 免費廣告刊登 | 在地店家自助免費刊登 7／14／30 天，管理員在 App 內審核，上架後出現在首頁輪播與動態牆，提供曝光／點擊統計 |
| 雙語 i18n | 型別安全的 `zh-TW`／`en` 字串系統，介面右上角即時切換，不用重啟 |
| 像素風 UI | 0.dp 直角＋階梯缺角像素框、硬邊陰影（按下時下沉 2.dp）、抖動紋理、像素階梯漸層；日間「台北晴空」／夜間「夜市燈火」兩套色票，**完全不使用藍紫漸層、霓虹粉紫或玻璃擬態** |

---

## 一、專案架構

```
yo-taipei/
├── composeApp/                         # Kotlin Multiplatform + Compose Multiplatform
│   ├── build.gradle.kts                # Android APK + wasmJs 目標
│   └── src/
│       ├── commonMain/
│       │   ├── composeResources/font/  # 俐方體 11 號、Press Start 2P、VT323
│       │   └── kotlin/cc/huhm/yotaipei/
│       │       ├── App.kt              # 根元件：手機底部 5 格導覽／網頁側邊欄＋手機模擬視框
│       │       ├── AppState.kt         # 導覽堆疊、共用資料、對話框、Toast
│       │       ├── Platform.kt         # expect：儲存、選圖、開網址、返回鍵…
│       │       ├── data/               # @Serializable 模型、Ktor API Client、Session
│       │       ├── i18n/               # Strings 介面（ZhStrings / EnStrings）、行政區與天氣詞彙、台北時間格式
│       │       ├── ui/                 # 主題色票、像素框 Modifier、原創像素圖示／地標、共用元件
│       │       └── screens/            # 探索、地圖、景點、動態牆、AI 排程、交通、天氣優惠、廣告、設定
│       ├── androidMain/                # MainActivity、SharedPreferences、相簿選圖、啟動圖示
│       └── wasmJsMain/                 # ComposeViewport、localStorage、檔案選擇、index.html
├── backend/                            # Cloudflare
│   ├── wrangler.toml                   # Pages 專案設定
│   ├── functions/api/[[path]].js       # Pages Functions：所有 /api/* 路由入口
│   ├── cron-worker/                    # 每 10 分鐘 CWA 同步（crons = ["*/10 * * * *"]）
│   ├── src/                            # Turso HTTP client、路由、CWA、NVIDIA AI、TDX、YouBike
│   ├── scripts/migrate.mjs             # 建表＋匯入種子資料
│   └── test/                           # node:sqlite 模擬 Turso 的整合測試
├── database/
│   ├── schema.sql                      # 14 張表
│   ├── seed.sql                        # 12 區、71 景點、優惠券、活動、示範貼文與廣告
│   └── seed/                           # 種子資料原始檔（node database/seed/build.mjs 重新產生）
└── .github/workflows/
    ├── android-apk.yml                 # 建置 APK → Artifacts + GitHub Releases
    └── web-deploy.yml                  # 後端測試 → Wasm 建置 → 部署 Pages / Cron / Turso
```

```
 Android APK ─┐                        ┌─ Pages Functions /api/*  ──┐
              ├─ HTTPS ─ Cloudflare ───┤                            ├── Turso (libSQL)
 Web (Wasm) ──┘    (同網域)             └─ Cron Worker */10 * * * * ─┘
                                             │            │
                                   中央氣象署 CWA      NVIDIA NIM / TDX / YouBike
```

所有金鑰（CWA、NVIDIA、TDX、Turso）都只放在 Cloudflare，前端拿不到。

---

## 二、需要準備的帳號與金鑰

| 名稱 | 用途 | 取得方式 | 必要 |
|---|---|---|---|
| `TURSO_DATABASE_URL`、`TURSO_AUTH_TOKEN` | 資料庫 | https://turso.tech → `turso db create yotaipei` → `turso db show yotaipei --url`、`turso db tokens create yotaipei` | ✅ |
| `CWA_API_KEY` | 中央氣象署開放資料 | https://opendata.cwa.gov.tw 註冊會員 → 取得授權碼 | 建議（沒有時顯示示範天氣） |
| `NVIDIA_API_KEY` | AI 行程（nemotron-3.5-lightning-30b-a3b） | https://build.nvidia.com → 登入 → Get API Key | 建議（沒有時用規則引擎） |
| `TDX_CLIENT_ID`、`TDX_CLIENT_SECRET` | 捷運／公車即時資料 | https://tdx.transportdata.tw 註冊 → API 金鑰 | 選用（YouBike 不需要） |
| `ADMIN_TOKEN` | 審核免費廣告、隱藏貼文、手動同步天氣 | 自己產生一串長亂碼，例如 `openssl rand -hex 24` | ✅ |
| `CLOUDFLARE_API_TOKEN`、`CLOUDFLARE_ACCOUNT_ID` | GitHub Actions 自動部署 | Cloudflare → My Profile → API Tokens → 用「Edit Cloudflare Workers」範本，再加上 *Cloudflare Pages: Edit* 權限 | 自動部署才需要 |

---

## 三、用 GitHub Actions 一鍵建置與部署（推薦）

1. 到 repo 的 **Settings → Secrets and variables → Actions**：
   - **Secrets**：填入上表所有金鑰（`TURSO_DATABASE_URL`、`TURSO_AUTH_TOKEN`、`CWA_API_KEY`、`NVIDIA_API_KEY`、`TDX_CLIENT_ID`、`TDX_CLIENT_SECRET`、`ADMIN_TOKEN`、`CLOUDFLARE_API_TOKEN`、`CLOUDFLARE_ACCOUNT_ID`）。
   - **Variables**（選用）：
     - `CF_PAGES_PROJECT`：Pages 專案名稱，預設 `yotaipei`
     - `YOTAIPEI_API_BASE`：APK 內建的 API 網址，預設 `https://yotaipei.pages.dev`（若 Cloudflare 給你的網址不同，例如 `https://yotaipei-xxx.pages.dev`，請改這裡再重跑 APK workflow）
2. 推送到 `main` 後會自動執行：
   - **Android APK**：`./gradlew :composeApp:assembleRelease`，APK 會出現在該次執行的 *Artifacts*，並自動建立 GitHub Release（`v1.0.<執行編號>`）。
   - **Web & Cloudflare**：後端測試 → 建置 Wasm 網頁 → 建表／首次匯入種子資料 → 同步 Secrets → 部署 Pages（網頁＋`/api`）→ 部署 10 分鐘 Cron Worker。
   - 尚未設定 Cloudflare 金鑰時，部署步驟會自動略過，建置與測試照常執行。
3. 想強制重新匯入種子資料：Actions → *Web & Cloudflare* → *Run workflow* → 勾選 `seed`。

### APK 正式簽章（選用）

未設定時 APK 以 debug 金鑰簽章，可以直接安裝。若要上架或固定簽章：

```bash
keytool -genkeypair -v -keystore yotaipei.jks -alias yotaipei -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 yotaipei.jks   # 複製輸出內容
```

把輸出存成 Secret `YOTAIPEI_KEYSTORE_BASE64`，並設定 `YOTAIPEI_KEYSTORE_PASSWORD`、`YOTAIPEI_KEY_ALIAS`（`yotaipei`）、`YOTAIPEI_KEY_PASSWORD`。

---

## 四、手動部署與本機開發

### 1. 初始化 Turso

```bash
turso db create yotaipei
turso db shell yotaipei < database/schema.sql
turso db shell yotaipei < database/seed.sql
# 或用專案腳本（不需要 turso CLI）：
cd backend && npm ci
TURSO_DATABASE_URL=libsql://... TURSO_AUTH_TOKEN=... npm run db:seed
```

### 2. 設定 Cloudflare Secrets

```bash
cd backend
npx wrangler login
npx wrangler pages project create yotaipei --production-branch main
for k in TURSO_DATABASE_URL TURSO_AUTH_TOKEN CWA_API_KEY NVIDIA_API_KEY TDX_CLIENT_ID TDX_CLIENT_SECRET ADMIN_TOKEN; do
  npx wrangler pages secret put $k --project-name yotaipei
done
for k in TURSO_DATABASE_URL TURSO_AUTH_TOKEN CWA_API_KEY ADMIN_TOKEN; do
  npx wrangler secret put $k --config cron-worker/wrangler.toml
done
```

### 3. 每 10 分鐘氣象排程：本機測試與部署

```bash
cd backend
cp .dev.vars.example .dev.vars        # 填入金鑰
npm run cron:dev                      # wrangler dev --test-scheduled
curl "http://localhost:8787/__scheduled?cron=*/10+*+*+*+*"   # 手動觸發一次排程
npm run cron:deploy                   # 部署，Cloudflare 會每 10 分鐘自動執行
# 部署後也可以手動觸發：
curl -X POST https://yotaipei-weather-cron.<你的子網域>.workers.dev/run -H "authorization: Bearer $ADMIN_TOKEN"
```

同步紀錄可用 `GET /api/weather/log`（帶 `Authorization: Bearer <ADMIN_TOKEN>`）查看。就算 Cron 還沒部署，`/api/weather` 發現快取超過 20 分鐘也會自動補同步一次。

### 4. 網頁版（Kotlin/Wasm）

```bash
./gradlew :composeApp:wasmJsBrowserDistribution
rm -rf backend/dist && cp -r composeApp/build/dist/wasmJs/productionExecutable backend/dist
cd backend && npm run deploy          # wrangler pages deploy ./dist
```

本機開發：`cd backend && npm run dev`（API 在 http://localhost:8788），另開終端機 `./gradlew :composeApp:wasmJsBrowserDevelopmentRun`，用 `http://localhost:8080/?api=http://localhost:8788` 開啟即可連到本機 API。

### 5. Android APK

```bash
./gradlew :composeApp:assembleDebug                     # 開發版
./gradlew :composeApp:assembleRelease -Pyotaipei.apiBase=https://yotaipei.pages.dev
# 產物：composeApp/build/outputs/apk/release/composeApp-release.apk
```

App 內「設定 → API 伺服器」也可以隨時改連其他後端。

### 6. 後端測試

```bash
cd backend && npm test    # 以 node:sqlite 模擬 Turso，涵蓋所有 API、CWA 解析、NVIDIA 回退、交通與廣告審核流程
```

---

## 五、REST API

| 方法 | 路徑 | 說明 |
|---|---|---|
| GET | `/api/meta` | 行政區、標籤、貼紙、功能開關 |
| GET | `/api/weather` | 12 區天氣快取（`?district=`），含 `rainAlert` |
| POST | `/api/weather/refresh` | 立即同步 CWA（管理員） |
| GET | `/api/spots` | 圖鑑（`district`、`category`、`q`、`tag`、`indoor=1`） |
| GET | `/api/spots/:id` | 景點詳情與統計 |
| GET/POST/DELETE | `/api/favorites` | 雲端收藏夾 |
| POST | `/api/checkins` | 打卡（解鎖行政區徽章） |
| GET | `/api/events` | 近期活動 |
| GET/POST | `/api/posts` | 動態牆（`district`、`tag`、`before` 分頁） |
| GET/DELETE | `/api/posts/:id` | 貼文詳情／刪除自己的貼文 |
| POST | `/api/posts/:id/like` | 按讚切換 |
| GET/POST | `/api/posts/:id/comments` | 留言 |
| POST | `/api/uploads` | 上傳圖片（data URL，未綁 R2 時存 Turso） |
| POST | `/api/itineraries/generate` | AI 生成行程（NVIDIA Nemotron／規則引擎） |
| GET/POST/PUT/DELETE | `/api/itineraries` | 儲存與管理行程 |
| GET | `/api/coupons`、POST `/api/coupons/:id/redeem` | 優惠券與核銷碼 |
| GET | `/api/badges` | 12 區徽章 |
| GET/POST | `/api/ads` | 上架中廣告／免費送出刊登 |
| GET | `/api/ads/mine`、DELETE `/api/ads/:id` | 我的刊登／下架 |
| GET/POST | `/api/admin/ads`、`/api/admin/ads/:id/review` | 廣告審核（管理員） |
| GET | `/api/transit/metro`、`/bus?route=`、`/youbike?district=` | 即時交通 |

使用者身分：App 第一次開啟時在本機產生 `X-User-Id` 與 `X-User-Key`，伺服器只保存 key 的 SHA-256，寫入操作都需要比對。

---

## 六、技術版本

Kotlin 2.2.20 · Compose Multiplatform 1.9.0 · AGP 8.11.1 · Gradle 8.14.3 · Ktor 3.2.3 · kotlinx.serialization 1.9.0 · Wrangler 4 · Node 22

## 七、授權與致謝

- 字型：[俐方體 11 號 Cubic 11](https://github.com/ACh-K/Cubic-11)、[Press Start 2P](https://fonts.google.com/specimen/Press+Start+2P)、[VT323](https://fonts.google.com/specimen/VT323)，皆為 SIL Open Font License 1.1（授權全文見 `licenses/`）。
- 像素圖示、台北地標與導遊小夥伴「包仔」皆為本專案原創。
- 資料來源：交通部中央氣象署開放資料、TDX 運輸資料流通服務、臺北市資料大平臺（YouBike 2.0）。
- 種子資料中的優惠券與廣告店家為**示範用虛構店家**，正式上線前請替換為真實合作商家；景點營業時間僅供參考。
