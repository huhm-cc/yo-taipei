-- ============================================================
--  遊台北 YoTaipei — Turso (libSQL) Schema v2
--  可重複執行（全部使用 IF NOT EXISTS）
--  時間欄位一律存 Unix epoch 毫秒（INTEGER）
--  v1 → v2 的舊資料表由 database/migrations/002_reset.sql 先行移除
-- ============================================================

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS schema_meta (
  key   TEXT PRIMARY KEY,
  value TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS districts (
  id          TEXT PRIMARY KEY,
  name_zh     TEXT NOT NULL,
  name_en     TEXT NOT NULL,
  sort_order  INTEGER NOT NULL DEFAULT 0,
  lat         REAL,
  lng         REAL
);

-- 會員（email + 使用者名稱 + 密碼，PBKDF2-SHA256）
CREATE TABLE IF NOT EXISTS accounts (
  id            TEXT PRIMARY KEY,
  email         TEXT NOT NULL UNIQUE COLLATE NOCASE,
  username      TEXT NOT NULL UNIQUE COLLATE NOCASE,
  display_name  TEXT NOT NULL,
  bio           TEXT NOT NULL DEFAULT '',
  pass_hash     TEXT NOT NULL,
  pass_salt     TEXT NOT NULL,
  pass_iter     INTEGER NOT NULL,
  lang          TEXT NOT NULL DEFAULT 'zh',
  is_admin      INTEGER NOT NULL DEFAULT 0,
  verified      INTEGER NOT NULL DEFAULT 0,
  banned_at     INTEGER,
  email_verified INTEGER NOT NULL DEFAULT 0,
  avatar_url    TEXT,
  location      TEXT,
  website       TEXT,
  created_at    INTEGER NOT NULL,
  last_seen     INTEGER NOT NULL,
  official      INTEGER NOT NULL DEFAULT 0       -- 1 = 官方帳號（藍勾勾），0 = 一般用戶
);

CREATE TABLE IF NOT EXISTS sessions (
  token_hash  TEXT PRIMARY KEY,
  account_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  created_at  INTEGER NOT NULL,
  expires_at  INTEGER NOT NULL,
  client      TEXT,
  last_seen   INTEGER
);
CREATE INDEX IF NOT EXISTS idx_sessions_account ON sessions(account_id);

-- 登入／註冊節流
CREATE TABLE IF NOT EXISTS auth_attempts (
  key         TEXT NOT NULL,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_auth_attempts ON auth_attempts(key, created_at);

-- CWA 氣象快取（Cron Worker 每 10 分鐘同步）
CREATE TABLE IF NOT EXISTS weather_cache (
  district_id          TEXT PRIMARY KEY REFERENCES districts(id),
  location_name        TEXT NOT NULL,
  temperature          REAL,
  apparent_temperature REAL,
  pop                  INTEGER,
  humidity             INTEGER,
  comfort_index        INTEGER,
  comfort_desc         TEXT,
  weather_code         TEXT,
  weather_desc         TEXT,
  wind_speed           REAL,
  forecast_start       TEXT,
  forecast_end         TEXT,
  obs_temperature      REAL,
  obs_humidity         INTEGER,
  obs_rain_mm          REAL,
  obs_station          TEXT,
  obs_time             TEXT,
  forecast_json        TEXT NOT NULL DEFAULT '[]',
  source               TEXT NOT NULL DEFAULT 'cwa',
  updated_at           INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS weather_sync_log (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  ran_at      INTEGER NOT NULL,
  status      TEXT NOT NULL,
  districts   INTEGER NOT NULL DEFAULT 0,
  message     TEXT
);

-- 店家／景點資料庫（OSM、Wikidata 開放資料 + 編輯整理）
CREATE TABLE IF NOT EXISTS places (
  id            TEXT PRIMARY KEY,
  source        TEXT NOT NULL,                  -- osm / wikidata / curated / community
  source_ref    TEXT,
  name          TEXT NOT NULL,
  name_en       TEXT,
  type_label    TEXT NOT NULL DEFAULT '',
  category      TEXT NOT NULL,                  -- museum, cafe, hotel, restaurant ...
  grp           TEXT NOT NULL,                  -- sight / food / stay / shop / service
  district_id   TEXT REFERENCES districts(id),
  address       TEXT,
  phone         TEXT,
  hours         TEXT,                           -- OSM opening_hours 格式或文字
  website       TEXT,
  lat           REAL,
  lng           REAL,
  tags          TEXT NOT NULL DEFAULT '',       -- ,wifi,takeaway,accessible,kids,indoor,24h,tax_refund,cash_only,mobile_pay,queue_online,queue_onsite,
  budget        INTEGER,                        -- 0 免費 1 平價 2 中價 3 偏高 4 高價；NULL = 未知
  desc_zh       TEXT NOT NULL DEFAULT '',
  desc_en       TEXT NOT NULL DEFAULT '',
  info_json     TEXT NOT NULL DEFAULT '{}',
  market_id     TEXT,                           -- 夜市攤位所屬夜市
  closed        INTEGER NOT NULL DEFAULT 0,     -- 1 = 已歇業（不再出現在清單與地圖）
  closed_by     TEXT,                           -- 誰說歇業：osm / web / user / admin
  created_by    TEXT,
  created_at    INTEGER NOT NULL,
  updated_at    INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_places_grp ON places(grp, category);
CREATE INDEX IF NOT EXISTS idx_places_district ON places(district_id);
CREATE INDEX IF NOT EXISTS idx_places_market ON places(market_id);

-- 使用者回報：今日營業、排隊、付款方式、公休異動、候位方式
CREATE TABLE IF NOT EXISTS place_reports (
  id          TEXT PRIMARY KEY,
  place_id    TEXT NOT NULL REFERENCES places(id) ON DELETE CASCADE,
  account_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  kind        TEXT NOT NULL,
  note        TEXT,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_reports_place ON place_reports(place_id, created_at DESC);

CREATE TABLE IF NOT EXISTS favorites (
  account_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  place_id    TEXT NOT NULL REFERENCES places(id) ON DELETE CASCADE,
  created_at  INTEGER NOT NULL,
  PRIMARY KEY (account_id, place_id)
);

-- 打卡（移動軌跡）
CREATE TABLE IF NOT EXISTS checkins (
  id          TEXT PRIMARY KEY,
  account_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  place_id    TEXT REFERENCES places(id) ON DELETE SET NULL,
  label       TEXT NOT NULL,
  lat         REAL,
  lng         REAL,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_checkins_account ON checkins(account_id, created_at);

-- 旅程卡片（可分享）
CREATE TABLE IF NOT EXISTS trips (
  id          TEXT PRIMARY KEY,
  account_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  title       TEXT NOT NULL,
  start_at    INTEGER NOT NULL,
  end_at      INTEGER NOT NULL,
  created_at  INTEGER NOT NULL
);

-- 串文（類 Threads）：回覆以 parent_id 串起、引用以 quote_id、轉發以 repost_of
CREATE TABLE IF NOT EXISTS threads (
  id            TEXT PRIMARY KEY,
  account_id    TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  parent_id     TEXT REFERENCES threads(id) ON DELETE CASCADE,
  root_id       TEXT,
  quote_id      TEXT REFERENCES threads(id) ON DELETE SET NULL,
  repost_of     TEXT REFERENCES threads(id) ON DELETE CASCADE,
  content       TEXT NOT NULL DEFAULT '',
  image_url     TEXT,
  place_id      TEXT REFERENCES places(id) ON DELETE SET NULL,
  place_text    TEXT,
  like_count    INTEGER NOT NULL DEFAULT 0,
  reply_count   INTEGER NOT NULL DEFAULT 0,
  repost_count  INTEGER NOT NULL DEFAULT 0,
  hidden        INTEGER NOT NULL DEFAULT 0,
  created_at    INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_threads_feed ON threads(hidden, parent_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_threads_parent ON threads(parent_id, created_at);
CREATE INDEX IF NOT EXISTS idx_threads_account ON threads(account_id, created_at DESC);

CREATE TABLE IF NOT EXISTS thread_likes (
  thread_id   TEXT NOT NULL REFERENCES threads(id) ON DELETE CASCADE,
  account_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  created_at  INTEGER NOT NULL,
  PRIMARY KEY (thread_id, account_id)
);

CREATE TABLE IF NOT EXISTS follows (
  follower_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  followee_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  created_at   INTEGER NOT NULL,
  PRIMARY KEY (follower_id, followee_id)
);
CREATE INDEX IF NOT EXISTS idx_follows_followee ON follows(followee_id);

CREATE TABLE IF NOT EXISTS uploads (
  id          TEXT PRIMARY KEY,
  account_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  mime        TEXT NOT NULL,
  size        INTEGER NOT NULL,
  data_b64    TEXT,
  r2_key      TEXT,
  created_at  INTEGER NOT NULL
);

-- AI 行程
CREATE TABLE IF NOT EXISTS itineraries (
  id          TEXT PRIMARY KEY,
  account_id  TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  title       TEXT NOT NULL,
  params_json TEXT NOT NULL,
  items_json  TEXT NOT NULL,
  source      TEXT NOT NULL,
  created_at  INTEGER NOT NULL,
  updated_at  INTEGER NOT NULL
);

-- 免費廣告刊登（只在網頁版提供刊登入口）
CREATE TABLE IF NOT EXISTS ads (
  id             TEXT PRIMARY KEY,
  account_id     TEXT NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  merchant_name  TEXT NOT NULL,
  district_id    TEXT NOT NULL REFERENCES districts(id),
  category       TEXT NOT NULL,
  headline       TEXT NOT NULL,
  description    TEXT NOT NULL,
  offer_text     TEXT,
  image_url      TEXT,
  link_url       TEXT,
  contact_email  TEXT NOT NULL,
  phone          TEXT,
  address        TEXT,
  plan_days      INTEGER NOT NULL,
  status         TEXT NOT NULL DEFAULT 'pending',
  reject_reason  TEXT,
  starts_at      INTEGER,
  ends_at        INTEGER,
  impressions    INTEGER NOT NULL DEFAULT 0,
  clicks         INTEGER NOT NULL DEFAULT 0,
  created_at     INTEGER NOT NULL,
  reviewed_at    INTEGER
);
CREATE INDEX IF NOT EXISTS idx_ads_status ON ads(status, district_id, ends_at);

-- v3：串文檢舉、通知、推播訂閱、客服
CREATE TABLE IF NOT EXISTS thread_reports (
  id          TEXT PRIMARY KEY,
  thread_id   TEXT NOT NULL,
  account_id  TEXT NOT NULL,
  reason      TEXT NOT NULL,
  note        TEXT,
  status      TEXT NOT NULL DEFAULT 'open',
  created_at  INTEGER NOT NULL,
  UNIQUE (thread_id, account_id)
);
CREATE INDEX IF NOT EXISTS idx_thread_reports_status ON thread_reports(status, created_at);

CREATE TABLE IF NOT EXISTS notifications (
  id          TEXT PRIMARY KEY,
  account_id  TEXT NOT NULL,
  kind        TEXT NOT NULL,
  actor_id    TEXT,
  thread_id   TEXT,
  title       TEXT,
  body        TEXT,
  url         TEXT,
  read_at     INTEGER,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_notifications_account ON notifications(account_id, created_at);

CREATE TABLE IF NOT EXISTS push_subs (
  endpoint    TEXT PRIMARY KEY,
  account_id  TEXT,
  p256dh      TEXT NOT NULL,
  auth        TEXT NOT NULL,
  lang        TEXT NOT NULL DEFAULT 'zh',
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_push_subs_account ON push_subs(account_id);

CREATE TABLE IF NOT EXISTS support_tickets (
  id          TEXT PRIMARY KEY,
  account_id  TEXT,
  email       TEXT NOT NULL,
  topic       TEXT NOT NULL,
  message     TEXT NOT NULL,
  status      TEXT NOT NULL DEFAULT 'open',
  reply       TEXT,
  created_at  INTEGER NOT NULL
);

-- v4：重設密碼／Email 驗證 token、前端錯誤記錄
CREATE TABLE IF NOT EXISTS auth_tokens (
  id          TEXT PRIMARY KEY,
  token_hash  TEXT NOT NULL UNIQUE,
  account_id  TEXT NOT NULL,
  kind        TEXT NOT NULL,
  expires_at  INTEGER NOT NULL,
  used_at     INTEGER,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_auth_tokens_account ON auth_tokens(account_id, kind);

CREATE TABLE IF NOT EXISTS client_errors (
  id          TEXT PRIMARY KEY,
  platform    TEXT,
  version     TEXT,
  path        TEXT,
  message     TEXT NOT NULL,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_client_errors_time ON client_errors(created_at);

-- 全台北商家（OSM 匯入、附近即時抓取、使用者貼上地圖連結）
CREATE TABLE IF NOT EXISTS shops (
  id            TEXT PRIMARY KEY,
  source        TEXT NOT NULL,                  -- osm / link / community / admin
  source_ref    TEXT,
  name          TEXT NOT NULL,
  name_en       TEXT,
  type_label    TEXT NOT NULL DEFAULT '',
  category      TEXT NOT NULL,
  grp           TEXT NOT NULL,
  district_id   TEXT,
  address       TEXT,
  phone         TEXT,
  hours         TEXT,
  website       TEXT,
  lat           REAL NOT NULL,
  lng           REAL NOT NULL,
  tags          TEXT NOT NULL DEFAULT '',
  info_json     TEXT NOT NULL DEFAULT '{}',
  closed        INTEGER NOT NULL DEFAULT 0,
  closed_by     TEXT,                           -- osm / web / user / admin；只有 osm 的會在資料又出現時自動恢復
  locked        TEXT,                           -- 管理員核准過的欄位（,address,hours,），每週匯入不覆蓋
  created_by    TEXT,
  created_at    INTEGER NOT NULL,
  updated_at    INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_shops_lat ON shops(lat, lng);
CREATE INDEX IF NOT EXISTS idx_shops_name ON shops(name);

-- 附近商店抓取紀錄（約 1 公里一格）
CREATE TABLE IF NOT EXISTS shop_cells (
  cell        TEXT PRIMARY KEY,
  fetched_at  INTEGER NOT NULL,
  count       INTEGER NOT NULL DEFAULT 0
);

-- 官方帳號（每次部署都確保這兩個是 1）
UPDATE accounts SET official = 1, verified = 1 WHERE username IN ('yo.taipei', 'founder') AND official = 0;
-- @founder 也是管理員
UPDATE accounts SET is_admin = 1 WHERE username = 'founder' AND is_admin = 0;

-- 管理動作紀錄
CREATE TABLE IF NOT EXISTS admin_log (
  id          TEXT PRIMARY KEY,
  account_id  TEXT,
  action      TEXT NOT NULL,
  target      TEXT,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_admin_log_time ON admin_log(created_at);

-- 會員建議的修改（管理員核准後生效）
CREATE TABLE IF NOT EXISTS place_edits (
  id           TEXT PRIMARY KEY,
  place_id     TEXT NOT NULL,
  account_id   TEXT,
  field        TEXT NOT NULL,
  old_value    TEXT,
  value        TEXT NOT NULL,
  status       TEXT NOT NULL DEFAULT 'pending',
  created_at   INTEGER NOT NULL,
  reviewed_at  INTEGER
);
CREATE INDEX IF NOT EXISTS idx_place_edits_status ON place_edits(status, created_at);

-- 交通固定資料（車站、首末班車、公車路線與站牌），每週由 GitHub Actions 從 TDX 更新
CREATE TABLE IF NOT EXISTS tdx_static (
  key         TEXT PRIMARY KEY,
  json        TEXT NOT NULL,
  updated_at  INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS bus_routes (
  city        TEXT NOT NULL,                    -- Taipei / NewTaipei
  route       TEXT NOT NULL,
  json        TEXT NOT NULL,                    -- { "0": { to, toEn, stops: [[uid, 站名, 英文], …] }, "1": … }
  updated_at  INTEGER NOT NULL,
  PRIMARY KEY (city, route)
);
CREATE TABLE IF NOT EXISTS bus_stops (
  uid         TEXT NOT NULL,
  route       TEXT NOT NULL,
  dir         INTEGER NOT NULL,
  city        TEXT NOT NULL,
  name        TEXT NOT NULL,
  name_en     TEXT,
  lat         REAL NOT NULL,
  lng         REAL NOT NULL,
  to_zh       TEXT,
  to_en       TEXT,
  updated_at  INTEGER NOT NULL,
  PRIMARY KEY (uid, route, dir)
);
CREATE INDEX IF NOT EXISTS idx_bus_stops_pos ON bus_stops(lat, lng);

-- 指南頁（/guide/…）預先算好的清單，由 backend/scripts/build-guides.mjs 每天更新
CREATE TABLE IF NOT EXISTS guides (
  id          TEXT PRIMARY KEY,               -- 地方代號；index = 哪些頁面有足夠內容
  data_json   TEXT NOT NULL,
  updated_at  INTEGER NOT NULL
);
