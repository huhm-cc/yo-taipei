// 附近商店（即時抓取 OSM 並存進 Turso）、商店搜尋、貼上地圖連結建立地點
import { bad, notFound, now, readJson, tooMany, HttpError } from './util.js';
import { requireAccount } from './auth.js';
import { throttle, clientIp } from './auth.js';
import { loadPlaces, mapPlace, distanceM, stationsFor } from './places.js';
import { isOpenAt } from './hours.js';
import { edgeCached } from './transit.js';
import { overpass, overpassQuery, elementToShop, upsertStatement } from './osm-poi.js';

const CELL = 0.01; // 約 1.1 公里
const CELL_TTL = 14 * 86_400_000;
const UA = { 'user-agent': 'YoTaipei/1.0 (https://yotp.huhm.cc)', 'accept-language': 'zh-TW,zh;q=0.9' };

const cellOf = (lat, lng) => `${Math.round(lat / CELL)}:${Math.round(lng / CELL)}`;
const num = (v) => { const n = Number(v); return Number.isFinite(n) ? n : null; };

async function saveShops(db, rows) {
  for (let i = 0; i < rows.length; i += 100) await db.many(rows.slice(i, i + 100).map(upsertStatement));
}

const box = (lat, lng, radius) => {
  const dLat = radius / 111_000;
  const dLng = radius / (111_000 * Math.cos((lat * Math.PI) / 180));
  return [lat - dLat, lat + dLat, lng - dLng, lng + dLng];
};

/** 分類、關鍵字、有沒有營業時間都先在資料庫篩，才不會被筆數上限吃掉 */
async function shopsInBox(db, lat, lng, radius, { grp, q, hasHours } = {}) {
  const where = ['closed = 0', 'lat BETWEEN ? AND ?', 'lng BETWEEN ? AND ?'];
  const args = box(lat, lng, radius);
  if (grp) { where.push('grp = ?'); args.push(grp); }
  if (q) { where.push("(name LIKE ? ESCAPE '\\' OR type_label LIKE ? ESCAPE '\\')"); args.push(`%${likeEsc(q)}%`, `%${likeEsc(q)}%`); }
  if (hasHours) where.push('hours IS NOT NULL');
  return db.all(`SELECT * FROM shops WHERE ${where.join(' AND ')} ORDER BY (lat - ?) * (lat - ?) + (lng - ?) * (lng - ?) LIMIT 1500`, [...args, lat, lat, lng, lng]);
}

/** 地圖圖釘用的精簡資料（少傳三分之二） */
const litePlace = ({ id, name, nameEn, typeLabel, category, grp, address, lat, lng, distanceM: d, openNow, openUntil, closingSoon, opensInDays, opensAt }) =>
  ({ id, name, nameEn, typeLabel, category, grp, address, lat, lng, distanceM: d, openNow, openUntil, closingSoon, opensInDays, opensAt });

/** LIKE 的 % 和 _ 當成一般字元 */
export const likeEsc = (s) => String(s).replace(/[\\%_]/g, '\\$&');

function norm(s) { return String(s || '').toLowerCase().replace(/[\s·・\-()（）]/g, ''); }

/** 把商家與編輯整理的地點合併，同名且相距 60 公尺內只留一個 */
function mergeRows(curated, shops) {
  const out = [...curated];
  for (const s of shops) {
    const dup = curated.some((p) => norm(p.name) === norm(s.name) && (distanceM(p.lat, p.lng, s.lat, s.lng) ?? 1e9) < 60);
    if (!dup) out.push(s);
  }
  return out;
}

/** GET /api/shops/nearby?lat&lng&radius&grp&q —— 開著 App 時每分鐘呼叫 */
export async function nearby({ db, env, url, waitUntil }) {
  const lat = num(url.searchParams.get('lat'));
  const lng = num(url.searchParams.get('lng'));
  if (lat === null || lng === null || Math.abs(lat) > 90 || Math.abs(lng) > 180) throw bad('需要目前位置');
  const radius = Math.min(Math.max(num(url.searchParams.get('radius')) || 500, 100), 4000);
  const grp = url.searchParams.get('grp') || null;
  const qRaw = String(url.searchParams.get('q') || '').trim().slice(0, 40);
  const q = norm(qRaw);
  const openOnly = url.searchParams.get('open') === '1';
  const limit = Math.min(num(url.searchParams.get('limit')) || 60, 500);

  // 需要的格子：自己這格＋半徑碰到的鄰格
  const cells = new Set();
  const span = Math.min(Math.ceil(radius / 1100), 1);
  for (let i = -span; i <= span; i++) for (let j = -span; j <= span; j++) cells.add(cellOf(lat + i * CELL, lng + j * CELL));
  const list = [...cells];
  const known = await db.all(`SELECT cell, fetched_at FROM shop_cells WHERE cell IN (${list.map(() => '?').join(',')})`, list);
  const state = new Map(known.map((k) => [k.cell, k.fetched_at]));
  const t = now();
  const own = cellOf(lat, lng);
  const unseen = list.filter((c) => !state.has(c));
  const queued = list.filter((c) => state.get(c) === 0);
  const stale = list.filter((c) => state.get(c) > 0 && t - state.get(c) > CELL_TTL);
  const shopRows = await shopsInBox(db, lat, lng, radius, { grp, q: qRaw, hasHours: openOnly });
  // 每週匯入已經涵蓋的區域（3 公里內有店）不用再抓；真的沒資料的地方才排進待抓清單
  const covered = shopRows.length > 0
    || !!(await db.first('SELECT 1 AS x FROM shops WHERE lat BETWEEN ? AND ? AND lng BETWEEN ? AND ? LIMIT 1', box(lat, lng, 3000)));
  if (!covered) {
    if (unseen.length) await db.many(unseen.map((c) => ({ sql: 'INSERT OR IGNORE INTO shop_cells (cell, fetched_at, count) VALUES (?, 0, 0)', args: [c] })));
    if (stale.length) await db.many(stale.slice(0, 4).map((c) => ({ sql: 'UPDATE shop_cells SET fetched_at = 0 WHERE cell = ?', args: [c] })));
  }
  const [places, stations] = await Promise.all([loadPlaces(db), stationsFor(env)]);
  const curated = places.filter((p) => Number.isFinite(p.lat) && (distanceM(lat, lng, p.lat, p.lng) ?? 1e9) <= radius);
  let rows = mergeRows(curated, shopRows)
    .map((r) => ({ r, d: distanceM(lat, lng, r.lat, r.lng) }))
    .filter((x) => x.d !== null && x.d <= radius)
    .filter((x) => !grp || x.r.grp === grp)
    .filter((x) => !q || norm(x.r.name).includes(q) || norm(x.r.type_label).includes(q))
    .filter((x) => !openOnly || isOpenAt(x.r.hours, t) === true);
  rows.sort((a, b) => a.d - b.d);
  const total = rows.length;
  rows = rows.slice(0, limit);
  // 畫面上沒有地址的，背景補最近的幾家（下次就有）
  const noAddr = rows.filter(({ r }) => !r.address).slice(0, 3).map(({ r }) => r);
  if (noAddr.length && waitUntil) waitUntil((async () => { for (const r of noAddr) await fillAddress(db, r); })());
  return {
    items: rows.map(({ r }) => (url.searchParams.get('lite') === '1' ? litePlace(mapPlace(r, { lat, lng, t })) : mapPlace(r, { stations, lat, lng, t }))),
    total,
    radius,
    // 超過 1500 家時只算到最近的 1500 家
    more: shopRows.length >= 1500,
    pending: !covered && (unseen.includes(own) || queued.includes(own)),
    updatedAt: t,
  };
}

/**
 * GET /api/shops/clusters?s&w&n&e&zoom&grp —— 地圖縮小時用：把畫面切成小格，每格回傳家數
 * 只有一家的格子直接回傳那家店，點了就能打開
 */
export async function clusters({ db, url }) {
  const [s, w, n, e] = ['s', 'w', 'n', 'e'].map((k) => num(url.searchParams.get(k)));
  if ([s, w, n, e].some((x) => x === null) || n <= s || e <= w) throw bad('需要地圖範圍');
  if (n - s > 1.2 || e - w > 1.6) throw bad('範圍太大，請放大地圖');
  const zoom = Math.min(Math.max(Math.round(num(url.searchParams.get('zoom')) || 14), 9), 18);
  const grp = ['food', 'sight', 'shop', 'stay', 'service'].includes(url.searchParams.get('grp')) ? url.searchParams.get('grp') : null;
  // 一格約 56 個畫面點；格線固定在經緯度上，平移時分組不會跳動
  const cw = (360 / 2 ** zoom / 256) * 56;
  const ch = cw * Math.cos((25.05 * Math.PI) / 180);
  const snap = (v, c, f) => f(v / c) * c;
  const b = [snap(s, ch, Math.floor), snap(n, ch, Math.ceil), snap(w, cw, Math.floor), snap(e, cw, Math.ceil)];
  const key = `clu1:${zoom}:${grp || ''}:${b.map((x) => x.toFixed(5)).join(',')}`;
  return edgeCached(key, 900, async () => {
    const rows = await db.all(
      `SELECT CAST(lat / ? AS INTEGER) AS gy, CAST(lng / ? AS INTEGER) AS gx, COUNT(*) AS n, AVG(lat) AS lat, AVG(lng) AS lng, MIN(id) AS id, MIN(name) AS name
       FROM shops WHERE closed = 0 AND lat BETWEEN ? AND ? AND lng BETWEEN ? AND ?${grp ? ' AND grp = ?' : ''} GROUP BY gy, gx LIMIT 1200`,
      [ch, cw, ...b, ...(grp ? [grp] : [])]);
    return {
      items: rows.map((r) => ({ lat: r.lat, lng: r.lng, count: r.n, id: r.n === 1 ? r.id : null, name: r.n === 1 ? r.name : null })),
      total: rows.reduce((a, r) => a + r.n, 0),
    };
  });
}

// ---------- 搜尋：先查資料庫，不夠再問 Nominatim（並收進資料庫） ----------
let lastNominatim = 0;
async function nominatim(path) {
  const wait = lastNominatim + 1100 - Date.now();
  if (wait > 0) await new Promise((r) => setTimeout(r, wait));
  lastNominatim = Date.now();
  const resp = await fetch(`https://nominatim.openstreetmap.org/${path}`, { headers: UA, signal: AbortSignal.timeout(10_000) });
  if (!resp.ok) throw new Error(`Nominatim HTTP ${resp.status}`);
  return resp.json();
}

function nominatimToShop(x, t) {
  const el = {
    type: x.osm_type, id: x.osm_id, lat: Number(x.lat), lon: Number(x.lon),
    tags: { ...(x.extratags || {}), name: x.namedetails?.['name:zh-Hant'] || x.namedetails?.name || x.name, [x.class]: x.type },
  };
  if (!el.type || !el.id) return null;
  const row = elementToShop(el, t);
  if (!row) return null;
  if (!row.address && x.address) {
    const a = x.address;
    row.address = [a.city || a.county, a.suburb || a.city_district, a.road, a.house_number ? `${a.house_number}號` : ''].filter(Boolean).join('') || null;
    if (!row.district_id && a.suburb) row.district_id = null;
  }
  return row;
}

export async function searchShopRows(db, q, limit = 40, near = null) {
  const s = String(q || '').trim().slice(0, 60);
  if (!s) return [];
  const like = `%${likeEsc(s)}%`;
  if (near && Number.isFinite(near.lat) && Number.isFinite(near.lng)) {
    return db.all("SELECT * FROM shops WHERE closed = 0 AND (name LIKE ? ESCAPE '\\' OR name_en LIKE ? ESCAPE '\\' OR type_label = ?) ORDER BY (lat - ?) * (lat - ?) + (lng - ?) * (lng - ?) LIMIT ?",
      [like, like, s, near.lat, near.lat, near.lng, near.lng, limit]);
  }
  return db.all("SELECT * FROM shops WHERE closed = 0 AND (name LIKE ? ESCAPE '\\' OR name_en LIKE ? ESCAPE '\\' OR type_label = ?) ORDER BY length(name), id LIMIT ?", [like, like, s, limit]);
}

/** GET /api/shops/search?q&lat&lng */
export async function search({ db, env, url, request }) {
  const q = String(url.searchParams.get('q') || '').trim().slice(0, 60);
  if (!q) throw bad('請輸入要找的店名');
  const lat = num(url.searchParams.get('lat'));
  const lng = num(url.searchParams.get('lng'));
  const t = now();
  const places = (await loadPlaces(db)).filter((p) => norm(p.name).includes(norm(q)) || norm(p.name_en).includes(norm(q)));
  let shops = await searchShopRows(db, q, 80, lat !== null && lng !== null ? { lat, lng } : null);
  let extErr;
  let external = 0;
  if (places.length + shops.length < 8) {
    // 資料庫不夠多：問 Nominatim，限定大台北範圍
    await throttle(db, `nomi:${clientIp(request)}`, 30, 600_000);
    try {
      const vb = lat !== null && lng !== null ? `${lng - 0.08},${lat + 0.08},${lng + 0.08},${lat - 0.08}` : '121.28,25.30,121.82,24.85';
      const list = await nominatim(`search?format=jsonv2&q=${encodeURIComponent(q)}&countrycodes=tw&viewbox=${vb}&bounded=1&limit=15&extratags=1&namedetails=1&addressdetails=1&accept-language=zh-TW`);
      const rows = (Array.isArray(list) ? list : []).map((x) => nominatimToShop(x, t)).filter(Boolean);
      if (rows.length) {
        await saveShops(db, rows);
        external = rows.length;
        const ids = new Set(shops.map((s) => s.id));
        shops = shops.concat(rows.filter((r) => !ids.has(r.id)).map((r) => ({ ...r, created_at: t })));
      }
    } catch (e) { extErr = e.message; /* 外部服務失敗就只回資料庫結果 */ }
  }
  const stations = await stationsFor(env);
  let rows = mergeRows(places, shops).map((r) => ({ r, d: lat !== null ? distanceM(lat, lng, r.lat, r.lng) : null }));
  const exact = (r) => (norm(r.name) === norm(q) ? 0 : norm(r.name).startsWith(norm(q)) ? 1 : 2);
  rows.sort((a, b) => exact(a.r) - exact(b.r) || (a.d ?? 1e9) - (b.d ?? 1e9));
  return { items: rows.slice(0, 60).map(({ r }) => mapPlace(r, { stations, lat: lat ?? NaN, lng, t })), external, externalError: extErr };
}

// ---------- 貼上地圖連結 ----------
const SHORT_HOSTS = /^(maps\.app\.goo\.gl|goo\.gl|g\.co|g\.page|share\.google|maps\.google\.com|www\.google\.com|google\.com|maps\.apple\.com|map\.baidu\.com|www\.openstreetmap\.org|osm\.org|openstreetmap\.org)$/i;

async function expandUrl(raw) {
  let u = raw;
  for (let i = 0; i < 6; i++) {
    const host = new URL(u).hostname;
    if (!/goo\.gl$|g\.co$|g\.page$|share\.google$/.test(host)) break;
    const resp = await fetch(u, { redirect: 'manual', headers: UA, signal: AbortSignal.timeout(8000) });
    const loc = resp.headers.get('location');
    if (!loc) {
      // 有些短網址回 200 並用 meta refresh／JS 轉址
      const html = await resp.text().catch(() => '');
      const m = /(https:\/\/(?:www\.)?google\.[^"'\s<>]+\/maps[^"'\s<>]*)/.exec(html);
      if (m) { u = m[1].replace(/\\u0026/g, '&').replace(/&amp;/g, '&'); continue; }
      break;
    }
    u = new URL(loc, u).toString();
  }
  return u;
}

/** 從各家地圖連結取出名稱與座標 */
export function parseMapUrl(u) {
  const url = new URL(u);
  const out = { name: null, lat: null, lng: null, address: null, osm: null };
  const dec = (s) => { try { return decodeURIComponent(s.replace(/\+/g, ' ')); } catch { return s; } };
  const host = url.hostname;
  const full = decodeURIComponent(url.href);
  if (/openstreetmap\.org|osm\.org/.test(host)) {
    const m = /\/(node|way|relation)\/(\d+)/.exec(url.pathname);
    if (m) out.osm = { type: m[1], id: Number(m[2]) };
    const h = /map=\d+\/(-?[\d.]+)\/(-?[\d.]+)/.exec(url.hash);
    if (h) { out.lat = Number(h[1]); out.lng = Number(h[2]); }
    out.lat ??= num(url.searchParams.get('mlat'));
    out.lng ??= num(url.searchParams.get('mlon'));
    return out;
  }
  if (/apple\.com/.test(host)) {
    out.name = url.searchParams.get('q') || url.searchParams.get('name');
    out.address = url.searchParams.get('address');
    const ll = (url.searchParams.get('ll') || url.searchParams.get('sll') || url.searchParams.get('coordinate') || '').split(',');
    if (ll.length === 2) { out.lat = num(ll[0]); out.lng = num(ll[1]); }
    return out;
  }
  // Google
  const place = /\/maps\/place\/([^/@]+)/.exec(url.pathname);
  if (place) out.name = dec(place[1]);
  const d3 = /!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)/.exec(full);
  const at = /@(-?\d+\.\d+),(-?\d+\.\d+)/.exec(full);
  if (d3) { out.lat = Number(d3[1]); out.lng = Number(d3[2]); } else if (at) { out.lat = Number(at[1]); out.lng = Number(at[2]); }
  const q = url.searchParams.get('q') || url.searchParams.get('query') || url.searchParams.get('destination') || url.searchParams.get('daddr');
  if (q) {
    const ll = /^\s*(-?\d+\.\d+)\s*,\s*(-?\d+\.\d+)\s*$/.exec(q);
    if (ll) { out.lat ??= Number(ll[1]); out.lng ??= Number(ll[2]); } else out.name ??= q;
  }
  const llp = (url.searchParams.get('ll') || '').split(',');
  if (out.lat === null && llp.length === 2) { out.lat = num(llp[0]); out.lng = num(llp[1]); }
  if (out.name && /^-?\d+\.\d+,\s*-?\d+\.\d+$/.test(out.name)) out.name = null;
  // Google 地名常是「店名, 地址」或「店名 地址」
  if (out.name && out.name.includes(',')) {
    const [n, ...rest] = out.name.split(',');
    out.address = rest.join(',').trim() || null;
    out.name = n.trim();
  }
  return out;
}

/** POST /api/shops/from-link {url} → 解析並收進資料庫，回傳地點 */
export async function fromLink({ db, env, request }) {
  const acc = await requireAccount(request, db, env);
  await throttle(db, `link:${acc.id}`, 30, 3600_000);
  const body = await readJson(request, 10_000);
  const text = String(body.url || '').trim();
  const m = /https?:\/\/[^\s]+/.exec(text);
  if (!m) throw bad('請貼上 Google 地圖、Apple 地圖或 OpenStreetMap 的分享連結');
  let href;
  try { href = new URL(m[0]).toString(); } catch { throw bad('連結格式不正確'); }
  if (!SHORT_HOSTS.test(new URL(href).hostname)) throw bad('目前支援 Google 地圖、Apple 地圖和 OpenStreetMap 的連結');
  let finalUrl = href;
  try { finalUrl = await expandUrl(href); } catch { throw new HttpError(503, '暫時無法開啟這個連結，請稍後再試'); }
  const info = parseMapUrl(finalUrl);
  // 分享文字裡常附店名（例如「店名 https://maps.app.goo.gl/…」）
  const before = text.slice(0, m.index).trim().split('\n').pop()?.trim();
  if (!info.name && before && before.length <= 60) info.name = before;
  const t = now();
  const stations = await stationsFor(env);

  // 1) OSM 連結直接查該物件
  if (info.osm) {
    const els = await overpass(`[out:json][timeout:15];${info.osm.type}(${info.osm.id});out center tags;`).catch(() => []);
    const row = els[0] && elementToShop(els[0], t);
    if (row) { await saveShops(db, [row]); return { place: mapPlace({ ...row, created_at: t }, { stations, t }), matched: 'osm' }; }
  }
  // 2) 沒座標但有名字：用 Nominatim 找
  if ((info.lat === null || info.lng === null) && info.name) {
    try {
      const list = await nominatim(`search?format=jsonv2&q=${encodeURIComponent(info.address ? `${info.name} ${info.address}` : info.name)}&countrycodes=tw&limit=1&extratags=1&namedetails=1&addressdetails=1&accept-language=zh-TW`);
      if (list[0]) { info.lat = Number(list[0].lat); info.lng = Number(list[0].lon); }
    } catch { /* ignore */ }
  }
  if (info.lat === null || info.lng === null || !Number.isFinite(info.lat)) throw bad('這個連結裡找不到位置，請在地圖 App 裡按「分享」再複製一次');

  // 3) 附近已有同名店家 → 直接用
  const near = mergeRows(
    (await loadPlaces(db)).filter((p) => (distanceM(info.lat, info.lng, p.lat, p.lng) ?? 1e9) < 150),
    await shopsInBox(db, info.lat, info.lng, 150),
  );
  const nameN = norm(info.name);
  const hit = nameN && near.find((r) => norm(r.name).includes(nameN) || nameN.includes(norm(r.name)));
  if (hit) return { place: mapPlace(hit, { stations, t }), matched: 'existing' };

  // 4) 問 OSM 這個點附近同名的店
  if (nameN) {
    const els = await overpass(overpassQuery(`(around:120,${info.lat},${info.lng})`, { timeout: 15 }), fetch, 16_000).catch(() => []);
    const rows = els.map((e) => elementToShop(e, t)).filter(Boolean);
    if (rows.length) await saveShops(db, rows);
    const r = rows.find((x) => norm(x.name).includes(nameN) || nameN.includes(norm(x.name)));
    if (r) return { place: mapPlace({ ...r, created_at: t }, { stations, t }), matched: 'osm' };
  }

  // 5) 都沒有 → 建立新的地點（反查地址）
  if (!info.name) throw bad('這個連結只有座標、沒有店名，請改貼店家的分享連結');
  let address = info.address;
  if (!address) {
    try {
      const rv = await nominatim(`reverse?format=jsonv2&lat=${info.lat}&lon=${info.lng}&zoom=18&addressdetails=1&accept-language=zh-TW`);
      const a = rv.address || {};
      address = [a.city || a.county, a.suburb || a.city_district, a.road, a.house_number ? `${a.house_number}號` : ''].filter(Boolean).join('') || rv.display_name || null;
    } catch { /* ignore */ }
  }
  const id = `shop-l${(await sha1(`${info.name}|${info.lat.toFixed(5)}|${info.lng.toFixed(5)}`)).slice(0, 14)}`;
  const row = {
    id, source: 'link', source_ref: finalUrl.slice(0, 500), name: info.name.slice(0, 80), name_en: null, type_label: '店家', category: 'shop', grp: 'shop',
    district_id: null, address: address ? address.slice(0, 160) : null, phone: null, hours: null, website: null, lat: info.lat, lng: info.lng, tags: '', info_json: '{}',
    created_at: t, updated_at: t,
  };
  await db.execute(
    `INSERT OR IGNORE INTO shops (id, source, source_ref, name, name_en, type_label, category, grp, district_id, address, phone, hours, website, lat, lng, tags, info_json, created_by, created_at, updated_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    [row.id, row.source, row.source_ref, row.name, null, row.type_label, row.category, row.grp, null, row.address, null, null, null, row.lat, row.lng, '', '{}', acc.id, t, t]);
  return { place: mapPlace(row, { stations, t }), matched: 'created' };
}

async function sha1(s) {
  const buf = await crypto.subtle.digest('SHA-1', new TextEncoder().encode(s));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/** 收藏／回報商家時，把商家複製進 places 讓外鍵成立 */
export async function promoteShop(db, id) {
  if (!String(id).startsWith('shop-')) return false;
  const exists = await db.first('SELECT id FROM places WHERE id = ?', [id]);
  if (exists) return true;
  const s = await db.first('SELECT * FROM shops WHERE id = ?', [id]);
  if (!s) return false;
  await db.execute(
    `INSERT OR IGNORE INTO places (id, source, source_ref, name, name_en, type_label, category, grp, district_id, address, phone, hours, website, lat, lng, tags, desc_zh, desc_en, info_json, created_by, created_at, updated_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, '', '', ?, ?, ?, ?)`,
    [s.id, s.source === 'link' ? 'community' : 'osm', s.source_ref, s.name, s.name_en, s.type_label, s.category, s.grp, s.district_id, s.address, s.phone, s.hours, s.website, s.lat, s.lng, s.tags, s.info_json, s.created_by, s.created_at, now()]);
  return true;
}

export async function getShopRow(db, id) {
  if (!String(id).startsWith('shop-')) return null;
  return db.first('SELECT * FROM shops WHERE id = ?', [id]);
}

export const _test = { cellOf, notFound, tooMany };

/** 反查地址並寫回（店家或地點）；失敗就回 null */
export async function fillAddress(db, row) {
  if (!row || row.address || !Number.isFinite(row.lat)) return row?.address || null;
  try {
    const j = await nominatim(`reverse?format=jsonv2&lat=${row.lat}&lon=${row.lng}&zoom=18&addressdetails=1&accept-language=zh-TW`);
    const a = j.address || {};
    const city = a.city || a.county || a.state || '';
    const dist = a.suburb || a.city_district || a.town || '';
    const road = a.road || a.pedestrian || a.footway || a.neighbourhood || '';
    if (!road) return null;
    const address = `${city}${dist}${road}${a.house_number ? `${a.house_number}${/號$/.test(a.house_number) ? '' : '號'}` : '（附近）'}`.slice(0, 160);
    const table = String(row.id).startsWith('shop-') && row.source !== 'curated' ? 'shops' : 'places';
    await db.execute(`UPDATE ${table} SET address = ? WHERE id = ? AND (address IS NULL OR address = '')`, [address, row.id]);
    if (table === 'shops') await db.execute("UPDATE places SET address = ? WHERE id = ? AND (address IS NULL OR address = '')", [address, row.id]);
    return address;
  } catch { return null; }
}
