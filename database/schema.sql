-- ============================================================
--  遊台北 YoTaipei — Turso (libSQL) Schema
--  可重複執行（全部使用 IF NOT EXISTS）
--  時間欄位一律存 Unix epoch 毫秒（INTEGER），前端轉台北時間顯示
-- ============================================================

PRAGMA foreign_keys = ON;

-- 台北市 12 行政區
CREATE TABLE IF NOT EXISTS districts (
  id          TEXT PRIMARY KEY,           -- xinyi / daan ...
  name_zh     TEXT NOT NULL,              -- 信義區
  name_en     TEXT NOT NULL,              -- Xinyi Dist.
  sort_order  INTEGER NOT NULL DEFAULT 0,
  lat         REAL,
  lng         REAL
);

-- 匿名使用者（裝置產生 id + key，伺服器只存 key 的 SHA-256）
CREATE TABLE IF NOT EXISTS users (
  id          TEXT PRIMARY KEY,
  key_hash    TEXT NOT NULL,
  nickname    TEXT NOT NULL,
  created_at  INTEGER NOT NULL,
  last_seen   INTEGER NOT NULL
);

-- 每 10 分鐘由 Cron Worker 自 CWA 同步的氣象快取
CREATE TABLE IF NOT EXISTS weather_cache (
  district_id          TEXT PRIMARY KEY REFERENCES districts(id),
  location_name        TEXT NOT NULL,     -- CWA 鄉鎮名稱（信義區）
  temperature          REAL,
  apparent_temperature REAL,
  pop                  INTEGER,           -- 降雨機率 %
  humidity             INTEGER,
  comfort_index        INTEGER,
  comfort_desc         TEXT,
  weather_code         TEXT,              -- CWA 天氣現象代碼 01~42
  weather_desc         TEXT,
  wind_speed           REAL,
  forecast_start       TEXT,
  forecast_end         TEXT,
  obs_temperature      REAL,              -- 自動站即時觀測
  obs_humidity         INTEGER,
  obs_rain_mm          REAL,
  obs_station          TEXT,
  obs_time             TEXT,
  forecast_json        TEXT NOT NULL DEFAULT '[]', -- 未來時段 [{start,end,temperature,pop,weatherCode,weatherDesc}]
  source               TEXT NOT NULL DEFAULT 'cwa',
  updated_at           INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS weather_sync_log (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  ran_at      INTEGER NOT NULL,
  status      TEXT NOT NULL,              -- ok / partial / error
  districts   INTEGER NOT NULL DEFAULT 0,
  message     TEXT
);

-- 景點 / 美食 / 住宿圖鑑
CREATE TABLE IF NOT EXISTS spots (
  id            TEXT PRIMARY KEY,
  district_id   TEXT NOT NULL REFERENCES districts(id),
  category      TEXT NOT NULL CHECK (category IN ('attraction','food','stay')),
  name_zh       TEXT NOT NULL,
  name_en       TEXT NOT NULL,
  desc_zh       TEXT NOT NULL DEFAULT '',
  desc_en       TEXT NOT NULL DEFAULT '',
  address_zh    TEXT NOT NULL DEFAULT '',
  address_en    TEXT NOT NULL DEFAULT '',
  hours_zh      TEXT NOT NULL DEFAULT '',
  hours_en      TEXT NOT NULL DEFAULT '',
  transport_zh  TEXT NOT NULL DEFAULT '',
  transport_en  TEXT NOT NULL DEFAULT '',
  tags          TEXT NOT NULL DEFAULT '',  -- 逗號分隔：heritage,nightmarket,trail,indoor,family,romantic,art,view,shopping
  indoor        INTEGER NOT NULL DEFAULT 0,
  lat           REAL,
  lng           REAL,
  icon          TEXT NOT NULL DEFAULT 'pin',
  rating        REAL NOT NULL DEFAULT 4.5,
  price_level   INTEGER NOT NULL DEFAULT 1,
  created_at    INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_spots_district ON spots(district_id, category);

-- 雲端收藏夾
CREATE TABLE IF NOT EXISTS favorites (
  user_id     TEXT NOT NULL,
  spot_id     TEXT NOT NULL REFERENCES spots(id) ON DELETE CASCADE,
  created_at  INTEGER NOT NULL,
  PRIMARY KEY (user_id, spot_id)
);

-- 打卡紀錄
CREATE TABLE IF NOT EXISTS checkins (
  id          TEXT PRIMARY KEY,
  user_id     TEXT NOT NULL,
  spot_id     TEXT NOT NULL REFERENCES spots(id) ON DELETE CASCADE,
  district_id TEXT NOT NULL,
  day_key     TEXT NOT NULL,              -- YYYY-MM-DD（台北時間），同景點每日一次
  created_at  INTEGER NOT NULL,
  UNIQUE (user_id, spot_id, day_key)
);

-- 台北玩家動態牆
CREATE TABLE IF NOT EXISTS posts (
  id             TEXT PRIMARY KEY,
  user_id        TEXT NOT NULL,
  nickname       TEXT NOT NULL,
  title          TEXT NOT NULL,
  content        TEXT NOT NULL,
  district_id    TEXT NOT NULL REFERENCES districts(id),
  tag            TEXT NOT NULL CHECK (tag IN ('checkin','food','avoid','traffic','weather')),
  sticker        TEXT,
  image_url      TEXT,
  spot_id        TEXT,
  like_count     INTEGER NOT NULL DEFAULT 0,
  comment_count  INTEGER NOT NULL DEFAULT 0,
  hidden         INTEGER NOT NULL DEFAULT 0,
  created_at     INTEGER NOT NULL,
  updated_at     INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_posts_created ON posts(hidden, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_posts_district ON posts(district_id, tag, created_at DESC);

CREATE TABLE IF NOT EXISTS post_likes (
  post_id     TEXT NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  user_id     TEXT NOT NULL,
  created_at  INTEGER NOT NULL,
  PRIMARY KEY (post_id, user_id)
);

CREATE TABLE IF NOT EXISTS post_comments (
  id          TEXT PRIMARY KEY,
  post_id     TEXT NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
  user_id     TEXT NOT NULL,
  nickname    TEXT NOT NULL,
  content     TEXT NOT NULL,
  created_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_comments_post ON post_comments(post_id, created_at);

-- 使用者上傳的圖片（未綁定 R2 時存在此表）
CREATE TABLE IF NOT EXISTS uploads (
  id          TEXT PRIMARY KEY,
  user_id     TEXT NOT NULL,
  mime        TEXT NOT NULL,
  size        INTEGER NOT NULL,
  data_b64    TEXT,                      -- R2 模式時為 NULL
  storage     TEXT NOT NULL DEFAULT 'turso',
  created_at  INTEGER NOT NULL
);

-- AI 行程
CREATE TABLE IF NOT EXISTS itineraries (
  id          TEXT PRIMARY KEY,
  user_id     TEXT NOT NULL,
  title       TEXT NOT NULL,
  days        INTEGER NOT NULL,
  companion   TEXT NOT NULL,
  interests   TEXT NOT NULL DEFAULT '',
  plan_json   TEXT NOT NULL,
  source      TEXT NOT NULL DEFAULT 'rules',  -- nvidia / rules
  created_at  INTEGER NOT NULL,
  updated_at  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_itineraries_user ON itineraries(user_id, updated_at DESC);

-- 在地商家優惠券
CREATE TABLE IF NOT EXISTS coupons (
  id              TEXT PRIMARY KEY,
  merchant_zh     TEXT NOT NULL,
  merchant_en     TEXT NOT NULL,
  district_id     TEXT NOT NULL REFERENCES districts(id),
  spot_id         TEXT,
  title_zh        TEXT NOT NULL,
  title_en        TEXT NOT NULL,
  desc_zh         TEXT NOT NULL DEFAULT '',
  desc_en         TEXT NOT NULL DEFAULT '',
  discount_label  TEXT NOT NULL,
  valid_until     TEXT NOT NULL,          -- YYYY-MM-DD
  stock           INTEGER NOT NULL DEFAULT 100,
  active          INTEGER NOT NULL DEFAULT 1,
  created_at      INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS coupon_redemptions (
  id          TEXT PRIMARY KEY,
  coupon_id   TEXT NOT NULL REFERENCES coupons(id) ON DELETE CASCADE,
  user_id     TEXT NOT NULL,
  code        TEXT NOT NULL UNIQUE,
  redeemed_at INTEGER NOT NULL,
  UNIQUE (coupon_id, user_id)
);

-- 8-bit 行政區紀念徽章
CREATE TABLE IF NOT EXISTS user_badges (
  user_id      TEXT NOT NULL,
  district_id  TEXT NOT NULL REFERENCES districts(id),
  source       TEXT NOT NULL,             -- checkin / coupon
  unlocked_at  INTEGER NOT NULL,
  PRIMARY KEY (user_id, district_id)
);

-- 免費廣告刊登（商家自助送出，管理員審核或自動上架）
CREATE TABLE IF NOT EXISTS ads (
  id             TEXT PRIMARY KEY,
  user_id        TEXT NOT NULL,
  merchant_name  TEXT NOT NULL,
  district_id    TEXT NOT NULL REFERENCES districts(id),
  category       TEXT NOT NULL CHECK (category IN ('food','stay','shop','experience','event','service')),
  headline       TEXT NOT NULL,
  description    TEXT NOT NULL,
  image_url      TEXT,
  link_url       TEXT,
  phone          TEXT,
  offer_text     TEXT,
  contact_email  TEXT NOT NULL,
  plan_days      INTEGER NOT NULL DEFAULT 14,
  status         TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','approved','rejected','withdrawn')),
  review_note    TEXT,
  starts_at      INTEGER,
  ends_at        INTEGER,
  impressions    INTEGER NOT NULL DEFAULT 0,
  clicks         INTEGER NOT NULL DEFAULT 0,
  created_at     INTEGER NOT NULL,
  reviewed_at    INTEGER
);
CREATE INDEX IF NOT EXISTS idx_ads_active ON ads(status, ends_at);
CREATE INDEX IF NOT EXISTS idx_ads_user ON ads(user_id, created_at DESC);

-- 台北近期活動／節慶
CREATE TABLE IF NOT EXISTS events (
  id           TEXT PRIMARY KEY,
  district_id  TEXT NOT NULL REFERENCES districts(id),
  title_zh     TEXT NOT NULL,
  title_en     TEXT NOT NULL,
  desc_zh      TEXT NOT NULL DEFAULT '',
  desc_en      TEXT NOT NULL DEFAULT '',
  venue_zh     TEXT NOT NULL DEFAULT '',
  venue_en     TEXT NOT NULL DEFAULT '',
  start_date   TEXT NOT NULL,             -- YYYY-MM-DD
  end_date     TEXT NOT NULL,
  tags         TEXT NOT NULL DEFAULT '',
  created_at   INTEGER NOT NULL
);
