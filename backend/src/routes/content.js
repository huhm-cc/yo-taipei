// 景點圖鑑、收藏、打卡、活動、氣象、個人資料、Meta
import { requireUser, peekUserId, requireAdmin } from '../auth.js';
import { mapSpot, mapEvent, mapWeather } from '../mappers.js';
import { syncWeather, demoWeather } from '../cwa.js';
import { DEFAULT_MODEL, COMPANIONS, INTERESTS } from '../ai.js';
import { METRO_LINES } from '../transit.js';
import { bad, notFound, now, readJson, str, taipeiDayKey, uid, DISTRICT_IDS, clampInt } from '../util.js';

export const POST_TAGS = ['checkin', 'food', 'avoid', 'traffic', 'weather'];
export const STICKERS = ['bao_happy', 'bao_love', 'bao_rain', 'bao_wow', 'bubble_tea', 'pepper_bun', 'tower101', 'lantern', 'train', 'bike', 'mountain', 'star'];
export const AD_CATEGORIES = ['food', 'stay', 'shop', 'experience', 'event', 'service'];
export const AD_PLANS = [7, 14, 30];

export async function health({ env }) {
  return { ok: true, service: 'yotaipei-api', time: now(), turso: !!env.TURSO_DATABASE_URL };
}

export async function meta({ db, env }) {
  const districts = await db.all('SELECT id, name_zh, name_en, sort_order, lat, lng FROM districts ORDER BY sort_order');
  return {
    districts: districts.map((d) => ({ id: d.id, nameZh: d.name_zh, nameEn: d.name_en, lat: d.lat, lng: d.lng })),
    postTags: POST_TAGS,
    stickers: STICKERS,
    companions: COMPANIONS,
    interests: INTERESTS,
    adCategories: AD_CATEGORIES,
    adPlans: AD_PLANS,
    metroLines: METRO_LINES,
    features: {
      ai: !!env.NVIDIA_API_KEY,
      aiModel: env.NVIDIA_MODEL || DEFAULT_MODEL,
      cwa: !!env.CWA_API_KEY,
      tdx: !!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET),
      autoApproveAds: env.AUTO_APPROVE_ADS === 'true',
      r2: !!env.IMAGES,
    },
  };
}

// ---------------- 景點 ----------------
export async function listSpots({ db, url, request }) {
  const p = url.searchParams;
  const where = [];
  const args = [];
  const district = p.get('district');
  if (district) { if (!DISTRICT_IDS.includes(district)) throw bad('行政區不正確'); where.push('district_id = ?'); args.push(district); }
  const category = p.get('category');
  if (category) { where.push('category = ?'); args.push(category); }
  if (p.get('indoor') === '1') where.push('indoor = 1');
  const tag = p.get('tag');
  if (tag) { where.push("(',' || tags || ',') LIKE ?"); args.push(`%,${tag},%`); }
  const q = (p.get('q') || '').trim().slice(0, 40);
  if (q) { where.push('(name_zh LIKE ? OR name_en LIKE ? OR desc_zh LIKE ? OR address_zh LIKE ?)'); const k = `%${q}%`; args.push(k, k, k, k); }
  const limit = clampInt(p.get('limit'), 1, 200, 200);
  const rows = await db.all(`SELECT * FROM spots ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY rating DESC, name_zh LIMIT ${limit}`, args);
  const userId = peekUserId(request);
  let favs = new Set();
  if (userId && rows.length) {
    favs = new Set((await db.all('SELECT spot_id FROM favorites WHERE user_id = ?', [userId])).map((r) => r.spot_id));
  }
  return { items: rows.map((r) => mapSpot(r, { favorite: favs.has(r.id) })) };
}

export async function getSpot({ db, params, request }) {
  const r = await db.first('SELECT * FROM spots WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這個景點');
  const userId = peekUserId(request);
  let favorite = false; let checkedIn = false;
  if (userId) {
    const [f, c] = await Promise.all([
      db.first('SELECT 1 AS x FROM favorites WHERE user_id = ? AND spot_id = ?', [userId, r.id]),
      db.first('SELECT 1 AS x FROM checkins WHERE user_id = ? AND spot_id = ? AND day_key = ?', [userId, r.id, taipeiDayKey()]),
    ]);
    favorite = !!f; checkedIn = !!c;
  }
  const stats = await db.first('SELECT (SELECT COUNT(*) FROM checkins WHERE spot_id = ?) AS checkins, (SELECT COUNT(*) FROM favorites WHERE spot_id = ?) AS favorites, (SELECT COUNT(*) FROM posts WHERE spot_id = ? AND hidden = 0) AS posts', [r.id, r.id, r.id]);
  return { ...mapSpot(r, { favorite, checkedIn }), stats: { checkins: stats?.checkins ?? 0, favorites: stats?.favorites ?? 0, posts: stats?.posts ?? 0 } };
}

// ---------------- 收藏 ----------------
export async function listFavorites({ db, request }) {
  const u = await requireUser(request, db);
  const rows = await db.all('SELECT s.* FROM favorites f JOIN spots s ON s.id = f.spot_id WHERE f.user_id = ? ORDER BY f.created_at DESC', [u.id]);
  return { items: rows.map((r) => mapSpot(r, { favorite: true })) };
}

export async function addFavorite({ db, request }) {
  const u = await requireUser(request, db);
  const body = await readJson(request);
  const spotId = str(body, 'spotId', { required: true, max: 64, label: '景點' });
  const s = await db.first('SELECT id FROM spots WHERE id = ?', [spotId]);
  if (!s) throw notFound('找不到這個景點');
  await db.execute('INSERT OR IGNORE INTO favorites (user_id, spot_id, created_at) VALUES (?, ?, ?)', [u.id, spotId, now()]);
  return { ok: true, spotId, isFavorite: true };
}

export async function removeFavorite({ db, request, params }) {
  const u = await requireUser(request, db);
  await db.execute('DELETE FROM favorites WHERE user_id = ? AND spot_id = ?', [u.id, params.spotId]);
  return { ok: true, spotId: params.spotId, isFavorite: false };
}

// ---------------- 打卡 → 解鎖行政區徽章 ----------------
export async function checkin({ db, request }) {
  const u = await requireUser(request, db);
  const body = await readJson(request);
  const spotId = str(body, 'spotId', { required: true, max: 64, label: '景點' });
  const s = await db.first('SELECT id, district_id FROM spots WHERE id = ?', [spotId]);
  if (!s) throw notFound('找不到這個景點');
  const t = now();
  const [ins, badge] = await db.batch([
    { sql: 'INSERT OR IGNORE INTO checkins (id, user_id, spot_id, district_id, day_key, created_at) VALUES (?, ?, ?, ?, ?, ?)', args: [uid('ck'), u.id, s.id, s.district_id, taipeiDayKey(t), t] },
    { sql: "INSERT OR IGNORE INTO user_badges (user_id, district_id, source, unlocked_at) VALUES (?, ?, 'checkin', ?)", args: [u.id, s.district_id, t] },
  ]);
  return { ok: true, alreadyToday: ins.rowsAffected === 0, districtId: s.district_id, badgeUnlocked: badge.rowsAffected === 1 ? s.district_id : null };
}

// ---------------- 活動 ----------------
export async function listEvents({ db, url }) {
  const district = url.searchParams.get('district');
  const args = [taipeiDayKey()];
  let sql = 'SELECT * FROM events WHERE end_date >= ?';
  if (district) { sql += ' AND district_id = ?'; args.push(district); }
  sql += ' ORDER BY start_date LIMIT 50';
  return { items: (await db.all(sql, args)).map(mapEvent) };
}

// ---------------- 個人 ----------------
export async function getMe({ db, request }) {
  const u = await requireUser(request, db);
  const s = await db.first(`SELECT
      (SELECT COUNT(*) FROM posts WHERE user_id = ?) AS posts,
      (SELECT COUNT(*) FROM favorites WHERE user_id = ?) AS favorites,
      (SELECT COUNT(*) FROM user_badges WHERE user_id = ?) AS badges,
      (SELECT COUNT(*) FROM itineraries WHERE user_id = ?) AS itineraries,
      (SELECT COUNT(*) FROM checkins WHERE user_id = ?) AS checkins,
      (SELECT COUNT(*) FROM ads WHERE user_id = ?) AS ads`, [u.id, u.id, u.id, u.id, u.id, u.id]);
  return { userId: u.id, nickname: u.nickname, stats: { posts: s.posts, favorites: s.favorites, badges: s.badges, itineraries: s.itineraries, checkins: s.checkins, ads: s.ads } };
}

export async function updateMe({ db, request }) {
  const u = await requireUser(request, db);
  const body = await readJson(request);
  const nickname = str(body, 'nickname', { required: true, min: 1, max: 20, label: '暱稱' });
  await db.batch([
    { sql: 'UPDATE users SET nickname = ? WHERE id = ?', args: [nickname, u.id] },
    { sql: 'UPDATE posts SET nickname = ? WHERE user_id = ?', args: [nickname, u.id] },
    { sql: 'UPDATE post_comments SET nickname = ? WHERE user_id = ?', args: [nickname, u.id] },
  ]);
  return { userId: u.id, nickname };
}

// ---------------- 氣象 ----------------
const STALE_MS = 30 * 60_000;

export async function getWeather({ db, env, url, waitUntil }) {
  const district = url.searchParams.get('district');
  let rows = await db.all('SELECT * FROM weather_cache ORDER BY district_id');
  let source = 'cwa';
  const t = now();
  if (!rows.length) {
    rows = demoWeather(t);
    source = 'demo';
    if (env.CWA_API_KEY) waitUntil(syncWeather(env, { db }).catch((e) => console.warn('lazy sync', e.message)));
  } else {
    const newest = Math.max(...rows.map((r) => r.updated_at || 0));
    // Cron 若未部署，讀取時順便補同步（每個 isolate 最多 20 分鐘一次）
    if (env.CWA_API_KEY && t - newest > 20 * 60_000 && t - (globalThis.__yoLastLazySync || 0) > 20 * 60_000) {
      globalThis.__yoLastLazySync = t;
      waitUntil(syncWeather(env, { db }).catch((e) => console.warn('lazy sync', e.message)));
    }
    source = rows[0].source || 'cwa';
  }
  let items = rows.map(mapWeather);
  if (district) items = items.filter((x) => x.districtId === district);
  const updatedAt = Math.max(0, ...items.map((x) => x.updatedAt || 0));
  return {
    items,
    updatedAt,
    source,
    stale: source !== 'demo' && t - updatedAt > STALE_MS,
    rainAlert: items.filter((x) => (x.pop ?? 0) >= 60).map((x) => x.districtId),
  };
}

export async function refreshWeather({ db, env, request }) {
  requireAdmin(request, env);
  return syncWeather(env, { db });
}

export async function weatherLog({ db, env, request }) {
  requireAdmin(request, env);
  return { items: await db.all('SELECT * FROM weather_sync_log ORDER BY id DESC LIMIT 30') };
}
