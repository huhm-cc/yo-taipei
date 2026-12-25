// 店家／景點資料庫：搜尋、篩選（營業中、商圈、捷運線、預算、標籤）、附近、隨機、懶人包、回報、收藏、打卡
import { bad, notFound, now, readJson, uid, tooMany, assertClean, DISTRICT_IDS } from './util.js';
import { requireAccount, currentAccount } from './auth.js';
import { isOpenAt, hoursStatus, weekTable } from './hours.js';
import { AREAS, THEMES, NIGHT_MARKETS, SHELTERS } from './guides.js';
import { getStations } from './transit.js';
import { searchShopRows, promoteShop, getShopRow, fillAddress } from './shops.js';

export const REPORT_KINDS = ['open', 'closed', 'queue_long', 'queue_short', 'cash_only', 'mobile_pay', 'queue_online', 'queue_onsite', 'closure', 'gone'];

let memo = null;
export function invalidatePlaces() { memo = null; }

export async function loadPlaces(db) {
  const t = now();
  if (memo && memo.exp > t) return memo.rows;
  const rows = await db.all('SELECT * FROM places WHERE closed = 0');
  memo = { rows, exp: t + 60_000 };
  return rows;
}

export function distanceM(aLat, aLng, bLat, bLng) {
  if (![aLat, aLng, bLat, bLng].every(Number.isFinite)) return null;
  const R = 6371000;
  const toR = (d) => (d * Math.PI) / 180;
  const dLat = toR(bLat - aLat);
  const dLng = toR(bLng - aLng);
  const x = Math.sin(dLat / 2) ** 2 + Math.cos(toR(aLat)) * Math.cos(toR(bLat)) * Math.sin(dLng / 2) ** 2;
  return Math.round(2 * R * Math.asin(Math.sqrt(x)));
}

const tagsOf = (r) => (r.tags || '').split(',').filter(Boolean);

function areaOf(r) {
  if (!Number.isFinite(r.lat)) return null;
  let best = null;
  for (const a of AREAS) {
    const d = distanceM(r.lat, r.lng, a.lat, a.lng);
    if (d !== null && d <= a.r && (!best || d < best.d)) best = { d, a };
  }
  return best ? { id: best.a.id, nameZh: best.a.nameZh, nameEn: best.a.nameEn } : null;
}

function nearestStation(r, stations) {
  if (!stations?.length || !Number.isFinite(r.lat)) return null;
  let best = null;
  for (const s of stations) {
    const d = distanceM(r.lat, r.lng, s.lat, s.lng);
    if (d !== null && (!best || d < best.distanceM)) best = { stationId: s.id, nameZh: s.nameZh, nameEn: s.nameEn, lineIds: s.lineIds, distanceM: d };
  }
  return best && best.distanceM <= 1500 ? best : null;
}

/** 資料日期：真的查到結果（checked_via）的日期，其次是來源最後一次有人更新的日期 */
function checkedAt(r) {
  try {
    const info = JSON.parse(r.info_json || '{}');
    if (info.closed_checked && info.checked_via) return Date.parse(`${info.closed_checked}T00:00:00+08:00`) || r.updated_at || null;
    if (info.edited) return Date.parse(`${info.edited}T00:00:00+08:00`) || r.updated_at || null;
  } catch { /* ignore */ }
  return r.updated_at || null;
}

/** 大台北範圍（含桃園、基隆），打卡與新增地點用 */
export const inRegion = (lat, lng) => lat >= 24.5 && lat <= 25.35 && lng >= 120.9 && lng <= 122.1;

/** 整理地址：去掉郵遞區號、重複的縣市區名 */

export function cleanAddress(a) {
  if (!a) return null;
  let s = String(a).replace(/\s+/g, '').replace(/^\d{3,6}(?=[臺台新桃基高][北中南東園竹隆雄]|.{1,3}區)/, '').replace(/(市|縣)(\d{3,6})/g, '$1');
  s = s.replace(/\d{3,6}(?=[臺台新桃基][北竹園隆])/g, '');
  const m = /^([臺台].{1,2}[市縣])?(.{1,3}區)?/.exec(s);
  const head = m ? m[0] : '';
  if (head) {
    const rest = s.slice(head.length);
    const city = (m[1] || '').replace('台', '臺');
    const i = rest.replace(/台/g, '臺').indexOf(city);
    if (city && i >= 0 && i < 6) s = rest.slice(i);
  }
  return s || null;
}

export function mapPlace(r, { stations, lat, lng, t = now(), summary, detail = false } = {}) {
  let info = {};
  try { info = JSON.parse(r.info_json || '{}'); } catch { /* ignore */ }
  const tags = tagsOf(r);
  if (summary?.tags) for (const x of summary.tags) if (!tags.includes(x)) tags.push(x);
  const hs = r.hours ? hoursStatus(r.hours, t) : { open: null, until: null, soon: false, nextDay: null, nextTime: null };
  const reportedClosed = summary?.openToday === false;
  return {
    id: r.id,
    source: r.source,
    name: r.name,
    nameEn: r.name_en || null,
    typeLabel: r.type_label || '',
    category: r.category,
    grp: r.grp,
    districtId: r.district_id || null,
    address: cleanAddress(r.address),
    phone: r.phone || null,
    hours: r.hours || null,
    website: r.website || null,
    lat: r.lat ?? null,
    lng: r.lng ?? null,
    tags,
    budget: r.budget ?? null,
    descZh: r.desc_zh || '',
    descEn: r.desc_en || '',
    info,
    marketId: r.market_id || null,
    openNow: reportedClosed ? false : hs.open,
    openUntil: reportedClosed ? null : hs.until,
    closingSoon: !reportedClosed && hs.soon,
    opensInDays: reportedClosed ? null : hs.nextDay,
    opensAt: reportedClosed ? null : hs.nextTime,
    week: detail && r.hours ? weekTable(r.hours, t) : null,
    distanceM: Number.isFinite(lat) ? distanceM(lat, lng, r.lat, r.lng) : null,
    mrt: nearestStation(r, stations),
    area: areaOf(r),
    closed: !!r.closed,
    checkedAt: checkedAt(r),
  };
}

function matchesFilter(r, f, ctx) {
  const tags = tagsOf(r);
  if (f.grp && r.grp !== f.grp) return false;
  if (f.grps && !f.grps.includes(r.grp)) return false;
  if (f.categories && !f.categories.includes(r.category) && !(f.orCategories && f.orCategories.includes(r.category))) return false;
  if (f.district && r.district_id !== f.district) return false;
  if (f.tags?.length) {
    const ok = f.tags.every((t) => tags.includes(t)) || (f.orCategories && f.orCategories.includes(r.category));
    if (!ok) return false;
  }
  if (f.indoor && !(tags.includes('indoor') || ['museum', 'gallery', 'library', 'cinema', 'mall', 'bookstore'].includes(r.category))) return false;
  if (f.budgetMax !== undefined && f.budgetMax !== null && !(r.budget !== null && r.budget !== undefined && r.budget <= f.budgetMax)) return false;
  if (f.market && r.market_id !== f.market) return false;
  if (f.q) {
    const hay = `${r.name} ${r.name_en || ''} ${r.address || ''} ${r.type_label || ''}`.toLowerCase();
    if (!f.q.split(/\s+/).every((w) => hay.includes(w))) return false;
  }
  if (f.area) {
    const a = AREAS.find((x) => x.id === f.area);
    if (!a) return false;
    const d = distanceM(r.lat, r.lng, a.lat, a.lng);
    if (d === null || d > a.r) return false;
  }
  if (f.line) {
    const st = nearestStation(r, ctx.stations);
    if (!st || !st.lineIds.includes(f.line) || st.distanceM > 800) return false;
  }
  if (f.openNow && isOpenAt(r.hours, ctx.t) !== true) return false;
  return true;
}

function filterFromUrl(url) {
  const sp = url.searchParams;
  const list = (k) => (sp.get(k) ? sp.get(k).split(',').map((s) => s.trim()).filter(Boolean) : null);
  const f = {
    q: (sp.get('q') || '').trim().toLowerCase().slice(0, 60) || null,
    grp: sp.get('grp') || null,
    categories: list('category'),
    district: sp.get('district') || null,
    tags: list('tags'),
    budgetMax: sp.get('budgetMax') !== null && sp.get('budgetMax') !== '' ? Number(sp.get('budgetMax')) : undefined,
    openNow: sp.get('openNow') === '1',
    area: sp.get('area') || null,
    line: sp.get('line') || null,
    market: sp.get('market') || null,
  };
  const theme = sp.get('theme');
  if (theme) {
    const th = THEMES.find((x) => x.id === theme);
    if (!th) throw bad('懶人包不存在');
    Object.assign(f, th.filter);
  }
  return f;
}

export async function stationsFor(env) { return stationsMaybe(env, true); }

async function stationsMaybe(env, need) {
  if (!need) return null;
  try { return await getStations(env); } catch { return null; }
}

/** 給網頁版清單（/places?theme=…）：和 App 用同一套篩選 */
export async function placesForUrl(db, env, url) {
  const f = filterFromUrl(url);
  const stations = await stationsMaybe(env, true);
  const rows = (await loadPlaces(db)).filter((r) => matchesFilter(r, f, { stations, t: now() }));
  return rows.sort((a, b) => (b.desc_zh ? 1 : 0) - (a.desc_zh ? 1 : 0) || (a.id < b.id ? -1 : 1)).map((r) => mapPlace(r, { stations }));
}

export async function listPlaces({ db, env, url }) {
  const f = filterFromUrl(url);
  const lat = Number(url.searchParams.get('lat'));
  const lng = Number(url.searchParams.get('lng'));
  const hasLoc = Number.isFinite(lat) && Number.isFinite(lng) && lat !== 0;
  const radius = Number(url.searchParams.get('radius')) || null;
  const limit = Math.min(Number(url.searchParams.get('limit')) || 40, 100);
  const offset = Math.max(Number(url.searchParams.get('offset')) || 0, 0);
  const t = now();
  const stations = await stationsMaybe(env, true);
  const ctx = { stations, t };
  let rows = (await loadPlaces(db)).filter((r) => matchesFilter(r, f, ctx));
  if (f.q) {
    // 搜尋時也找全台北商家資料庫（每一頁都用同一份結果，翻頁才不會少）
    const near = (r) => rows.some((p) => p.name === r.name && (distanceM(p.lat, p.lng, r.lat, r.lng) ?? 1e9) < 60);
    const extra = (await searchShopRows(db, f.q, 200, hasLoc ? { lat, lng } : null).catch(() => [])).filter((r) => matchesFilter(r, f, ctx) && !near(r));
    rows = rows.concat(extra);
  }
  if (hasLoc) {
    rows = rows.map((r) => ({ r, d: distanceM(lat, lng, r.lat, r.lng) }));
    if (radius) rows = rows.filter((x) => x.d !== null && x.d <= radius);
    rows.sort((a, b) => (a.d ?? 1e9) - (b.d ?? 1e9));
    rows = rows.map((x) => x.r);
  } else {
    // 編輯整理的放前面，其次有描述／座標的
    const score = (r) => (r.source === 'curated' ? 0 : 1) + (Number.isFinite(r.lat) ? 0 : 1);
    rows.sort((a, b) => score(a) - score(b) || a.name.localeCompare(b.name, 'zh-Hant') || (a.id < b.id ? -1 : 1));
  }
  const total = rows.length;
  const items = rows.slice(offset, offset + limit).map((r) => mapPlace(r, { stations, lat: hasLoc ? lat : NaN, lng, t }));
  return { items, total, offset, limit };
}

async function reportSummary(db, placeId) {
  const t = now();
  const rows = await db.all('SELECT kind, note, created_at FROM place_reports WHERE place_id = ? AND created_at > ? ORDER BY created_at DESC LIMIT 200', [placeId, t - 90 * 86_400_000]);
  const day = rows.filter((r) => r.created_at > t - 12 * 3600_000);
  const count = (arr, k) => arr.filter((r) => r.kind === k).length;
  const open = count(day, 'open');
  const closed = count(day, 'closed');
  const qLong = rows.filter((r) => r.kind === 'queue_long' && r.created_at > t - 2 * 3600_000).length;
  const qShort = rows.filter((r) => r.kind === 'queue_short' && r.created_at > t - 2 * 3600_000).length;
  const tags = [];
  for (const k of ['cash_only', 'mobile_pay', 'queue_online', 'queue_onsite']) if (count(rows, k) >= 1) tags.push(k);
  const closure = rows.find((r) => r.kind === 'closure' && r.created_at > t - 30 * 86_400_000);
  return {
    openToday: open || closed ? open >= closed : null,
    openReports: open,
    closedReports: closed,
    queue: qLong || qShort ? (qLong >= qShort ? 'long' : 'short') : null,
    queueReports: qLong + qShort,
    closureNote: closure ? { note: closure.note, at: closure.created_at } : null,
    lastReportAt: rows[0]?.created_at || null,
    tags,
  };
}

export async function getPlace({ db, env, params, request, url }) {
  const r = (await loadPlaces(db)).find((x) => x.id === params.id) || (await db.first('SELECT * FROM places WHERE id = ?', [params.id])) || (await getShopRow(db, params.id));
  if (!r) throw notFound('找不到這個地點');
  // 沒有地址就當場反查補上
  if (!r.address) { const address = await fillAddress(db, r); if (address) r.address = address; }
  const lat = Number(url.searchParams.get('lat'));
  const lng = Number(url.searchParams.get('lng'));
  const [stations, summary, acc] = await Promise.all([stationsMaybe(env, true), reportSummary(db, r.id), currentAccount(request, db, env)]);
  const place = mapPlace(r, { stations, lat, lng, summary, detail: true });
  let favorite = false;
  if (acc) favorite = !!(await db.first('SELECT 1 AS x FROM favorites WHERE account_id = ? AND place_id = ?', [acc.id, r.id]));
  const threads = await db.all(
    `SELECT t.id, t.content, t.created_at, a.username, a.display_name FROM threads t JOIN accounts a ON a.id = t.account_id
     WHERE t.place_id = ? AND t.hidden = 0 AND t.repost_of IS NULL ORDER BY t.created_at DESC LIMIT 10`, [r.id]);
  return {
    place,
    reports: summary,
    favorite,
    threads: threads.map((x) => ({ id: x.id, content: x.content, createdAt: x.created_at, username: x.username, displayName: x.display_name })),
  };
}

export async function randomPlaces({ db, env, url }) {
  const f = filterFromUrl(url);
  const count = Math.min(Number(url.searchParams.get('count')) || 8, 12);
  const lat = Number(url.searchParams.get('lat'));
  const lng = Number(url.searchParams.get('lng'));
  const radius = Number(url.searchParams.get('radius')) || 2500;
  const t = now();
  const stations = await stationsMaybe(env, true);
  let rows = (await loadPlaces(db)).filter((r) => r.grp === 'sight' || r.grp === 'food' || f.grp);
  rows = rows.filter((r) => matchesFilter(r, f, { stations, t }));
  if (Number.isFinite(lat) && lat !== 0) {
    const near = rows.filter((r) => { const d = distanceM(lat, lng, r.lat, r.lng); return d !== null && d <= radius; });
    if (near.length >= 3) rows = near;
  }
  // 營業中的優先，其次是未知
  const open = rows.filter((r) => isOpenAt(r.hours, t) !== false);
  if (open.length >= 3) rows = open;
  const picked = [];
  const pool = rows.slice();
  while (pool.length && picked.length < count) picked.push(pool.splice(Math.floor(Math.random() * pool.length), 1)[0]);
  return { items: picked.map((r) => mapPlace(r, { stations, lat, lng, t })) };
}

export async function listThemes({ db, env }) {
  const t = now();
  const rows = await loadPlaces(db);
  return {
    items: THEMES.map((th) => ({
      id: th.id, titleZh: th.titleZh, titleEn: th.titleEn,
      count: rows.filter((r) => matchesFilter(r, th.filter, { stations: null, t })).length,
    })),
  };
}

/** 依名稱或地址在資料庫裡找最接近的店家（發文時自動對應） */
export async function matchPlace(db, text) {
  const raw = String(text || '').trim();
  if (raw.length < 2) return null;
  const n = (s) => String(s || '').toLowerCase().replace(/[（(].*?[）)]/g, '').replace(/\s/g, '').replace(/臺/g, '台');
  const q = n(raw);
  const rows = await loadPlaces(db);
  let best = null; let score = 0;
  for (const r of rows) {
    const name = n(r.name);
    const en = n(r.name_en);
    const addr = n(r.address);
    let s = 0;
    if (name === q || (en && en === q)) s = 100;
    else if (name.length >= 2 && (q.includes(name) || name.includes(q))) s = 60 + Math.min(name.length, q.length);
    else if (en && en.length >= 4 && (q.includes(en) || en.includes(q))) s = 50;
    else if (addr && q.length >= 6 && (addr.includes(q) || q.includes(addr))) s = 40;
    if (s > score) { score = s; best = r; }
  }
  return score >= 40 ? best : null;
}

export async function suggestPlaces({ db, url }) {
  const q = (url.searchParams.get('q') || '').trim().toLowerCase();
  if (q.length < 1) return { items: [] };
  let rows = (await loadPlaces(db)).filter((r) => `${r.name} ${r.name_en || ''} ${r.address || ''}`.toLowerCase().includes(q)).slice(0, 8);
  if (rows.length < 12 && q.length >= 2) {
    // 全部商家也能選（近的排前面）
    const lat = Number(url.searchParams.get('lat'));
    const lng = Number(url.searchParams.get('lng'));
    const ids = new Set(rows.map((r) => r.id));
    const more = await searchShopRows(db, q, 16, lat && Number.isFinite(lat) ? { lat, lng } : null).catch(() => []);
    rows = rows.concat(more.filter((r) => !ids.has(r.id) && !rows.some((p) => p.name === r.name && (distanceM(p.lat, p.lng, r.lat, r.lng) ?? 1e9) < 60)));
  }
  rows = rows.slice(0, 12);
  return { items: rows.map((r) => ({ id: r.id, name: r.name, address: cleanAddress(r.address), category: r.category })) };
}

export async function reportPlace({ db, env, request, params }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 10_000);
  const kind = String(body.kind || '');
  if (!REPORT_KINDS.includes(kind)) throw bad('回報類型不正確');
  const note = body.note ? String(body.note).trim().slice(0, 120) : null;
  if (kind === 'closure' && !note) throw bad('請說明公休或營業時間的變動');
  assertClean(note);
  await promoteShop(db, params.id);
  const place = await db.first('SELECT id FROM places WHERE id = ?', [params.id]);
  if (!place) throw notFound('找不到這個地點');
  const t = now();
  const dup = await db.first('SELECT id FROM place_reports WHERE place_id = ? AND account_id = ? AND kind = ? AND created_at > ?', [params.id, acc.id, kind, t - 3 * 3600_000]);
  if (dup) throw tooMany('剛剛已經回報過了');
  await db.execute('INSERT INTO place_reports (id, place_id, account_id, kind, note, created_at) VALUES (?, ?, ?, ?, ?, ?)', [uid('rp'), params.id, acc.id, kind, note, t]);
  if (kind === 'gone') {
    // 管理員回報，或 2 個不同的人回報「這家店不在了」→ 從清單和地圖拿掉
    const n = (await db.first("SELECT COUNT(DISTINCT account_id) AS n FROM place_reports WHERE place_id = ? AND kind = 'gone' AND created_at > ?", [params.id, t - 90 * 86_400_000]))?.n || 0;
    if (acc.isAdmin || n >= 2) {
      const by = acc.isAdmin ? 'admin' : 'user';
      await db.execute('UPDATE places SET closed = 1, closed_by = ? WHERE id = ?', [by, params.id]);
      await db.execute('UPDATE shops SET closed = 1, closed_by = ? WHERE id = ?', [by, params.id]);
      invalidatePlaces();
      return { ok: true, closed: true, reports: await reportSummary(db, params.id) };
    }
  }
  return { ok: true, reports: await reportSummary(db, params.id) };
}

/** 使用者新增地點（夜市攤位、資料庫沒有的小店） */
export async function createPlace({ db, env, request }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 20_000);
  const name = String(body.name || '').trim();
  if (name.length < 2 || name.length > 60) throw bad('店名需為 2–60 個字');
  const marketId = body.marketId ? String(body.marketId) : null;
  const market = marketId ? NIGHT_MARKETS.find((m) => m.id === marketId) : null;
  if (marketId && !market) throw bad('夜市不存在');
  const address = body.address ? String(body.address).trim().slice(0, 120) : market?.nameZh || null;
  const district = market?.district || (DISTRICT_IDS.includes(body.districtId) ? body.districtId : null);
  const note = body.note ? String(body.note).trim().slice(0, 120) : '';
  assertClean(name, address, note);
  const t = now();
  const recent = await db.first('SELECT COUNT(*) AS n FROM places WHERE created_by = ? AND created_at > ?', [acc.id, t - 86_400_000]);
  if ((recent?.n || 0) >= 10) throw tooMany('今天新增的地點已達上限');
  const id = uid('cm');
  await db.execute(
    `INSERT INTO places (id, source, name, type_label, category, grp, district_id, address, lat, lng, tags, budget, desc_zh, info_json, market_id, created_by, created_at, updated_at)
     VALUES (?, 'community', ?, ?, ?, 'food', ?, ?, ?, ?, '', ?, ?, '{}', ?, ?, ?, ?)`,
    [id, name, market ? '夜市攤位' : '使用者新增', market ? 'stall' : 'food', district, address, market?.lat ?? null, market?.lng ?? null, market ? 1 : null, note, marketId, acc.id, t, t],
  );
  invalidatePlaces();
  return { id };
}

export async function listFavorites({ db, env, request, url }) {
  const acc = await requireAccount(request, db, env);
  const ids = (await db.all('SELECT place_id FROM favorites WHERE account_id = ? ORDER BY created_at DESC', [acc.id])).map((r) => r.place_id);
  // 已歇業的也要列出來（標示歇業），不能默默消失
  const rows = [];
  for (let i = 0; i < ids.length; i += 200) {
    const part = ids.slice(i, i + 200);
    rows.push(...(await db.all(`SELECT * FROM places WHERE id IN (${part.map(() => '?').join(',')})`, part)));
  }
  const lat = url ? Number(url.searchParams.get('lat')) : NaN;
  const lng = url ? Number(url.searchParams.get('lng')) : NaN;
  const stations = await stationsMaybe(env, true);
  const byId = new Map(rows.map((r) => [r.id, r]));
  return { items: ids.map((id) => byId.get(id)).filter(Boolean).map((r) => mapPlace(r, { stations, lat: lat || NaN, lng })) };
}

export async function addFavorite({ db, env, request, params }) {
  const acc = await requireAccount(request, db, env);
  if (await promoteShop(db, params.id)) invalidatePlaces();
  const p = await db.first('SELECT id FROM places WHERE id = ?', [params.id]);
  if (!p) throw notFound('找不到這個地點');
  await db.execute('INSERT OR IGNORE INTO favorites (account_id, place_id, created_at) VALUES (?, ?, ?)', [acc.id, params.id, now()]);
  return { favorite: true };
}

export async function removeFavorite({ db, env, request, params }) {
  const acc = await requireAccount(request, db, env);
  await db.execute('DELETE FROM favorites WHERE account_id = ? AND place_id = ?', [acc.id, params.id]);
  return { favorite: false };
}

export async function checkin({ db, env, request }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 10_000);
  let place = null;
  if (body.placeId) {
    // 附近商店（shops）也能打卡：先複製進 places
    if (await promoteShop(db, String(body.placeId))) invalidatePlaces();
    place = await db.first('SELECT id, name, lat, lng FROM places WHERE id = ?', [String(body.placeId)]);
    if (!place) throw notFound('找不到這個地點');
  }
  const lat = Number.isFinite(Number(body.lat)) ? Number(body.lat) : place?.lat ?? null;
  const lng = Number.isFinite(Number(body.lng)) ? Number(body.lng) : place?.lng ?? null;
  const label = String(body.label || place?.name || '').trim().slice(0, 60);
  if (!label) throw bad('請選擇打卡地點');
  if (lat !== null && !inRegion(lat, lng)) throw bad('這個位置不在大台北範圍內');
  const t = now();
  if (place) {
    const dup = await db.first('SELECT id FROM checkins WHERE account_id = ? AND place_id = ? AND created_at > ?', [acc.id, place.id, t - 3600_000]);
    if (dup) return { id: dup.id, duplicate: true };
  }
  const id = uid('ck');
  await db.execute('INSERT INTO checkins (id, account_id, place_id, label, lat, lng, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)', [id, acc.id, place?.id || null, label, lat, lng, t]);
  return { id, duplicate: false };
}

export async function listCheckins({ db, env, request, url }) {
  const acc = await requireAccount(request, db, env);
  const from = Number(url.searchParams.get('from')) || 0;
  const to = Number(url.searchParams.get('to')) || now() + 1;
  const rows = await db.all('SELECT * FROM checkins WHERE account_id = ? AND created_at >= ? AND created_at < ? ORDER BY created_at ASC LIMIT 500', [acc.id, from, to]);
  return { items: rows.map((r) => ({ id: r.id, placeId: r.place_id, label: r.label, lat: r.lat, lng: r.lng, createdAt: r.created_at })) };
}

export async function deleteCheckin({ db, env, request, params }) {
  const acc = await requireAccount(request, db, env);
  await db.execute('DELETE FROM checkins WHERE id = ? AND account_id = ?', [params.id, acc.id]);
  return { ok: true };
}

/** 下雨時的室內推薦：地下街／空橋＋附近室內景點與商場 */
export async function rainShelter({ db, env, url }) {
  const lat = Number(url.searchParams.get('lat'));
  const lng = Number(url.searchParams.get('lng'));
  const has = Number.isFinite(lat) && lat !== 0;
  const t = now();
  const shelters = SHELTERS.map((s) => ({ ...s, distanceM: has ? distanceM(lat, lng, s.lat, s.lng) : null }))
    .sort((a, b) => (a.distanceM ?? 0) - (b.distanceM ?? 0));
  const stations = await stationsMaybe(env, true);
  let rows = (await loadPlaces(db)).filter((r) => matchesFilter(r, { indoor: true }, { stations, t }) && r.grp !== 'service');
  rows = rows.filter((r) => isOpenAt(r.hours, t) !== false);
  if (has) rows = rows.map((r) => ({ r, d: distanceM(lat, lng, r.lat, r.lng) })).filter((x) => x.d !== null).sort((a, b) => a.d - b.d).slice(0, 12).map((x) => x.r);
  else rows = rows.slice(0, 12);
  return { shelters: shelters.slice(0, 6), places: rows.map((r) => mapPlace(r, { stations, lat, lng, t })) };
}
