// 指南類 API：meta、天氣、城市誌、夜市、求助、退稅與伴手禮、出境規劃、人潮、旅程卡片
import { bad, notFound, now, readJson, uid, DISTRICT_IDS } from './util.js';
import { HttpError as _HE } from './util.js';
import { requireAccount } from './auth.js';
import { syncWeather } from './cwa.js';
import { mapWeather } from './mappers.js';
import { distanceM, loadPlaces, mapPlace, REPORT_KINDS } from './places.js';
import { isOpenAt } from './hours.js';
import { DEFAULT_MODEL } from './ai.js';
import { AD_CATEGORIES, AD_PLANS } from './ads.js';
import {
  NIGHT_MARKETS, AREAS, THEMES, MAGAZINE, EMERGENCY_NUMBERS, HOSPITALS, LOST_FOUND, HELP_PHRASES, TAX_REFUND, SOUVENIRS, AIRPORT,
} from './guides.js';
import { METRO_LINES, findFlight, getParking } from './transit.js';
import { DISTRICT_CENTERS } from './geo.js';

export async function health({ env }) {
  return { ok: true, service: 'yotaipei-api', time: now(), turso: !!env.TURSO_DATABASE_URL };
}

export async function meta({ db, env }) {
  const districts = await db.all('SELECT id, name_zh, name_en, lat, lng FROM districts ORDER BY sort_order');
  return {
    districts: districts.map((d) => ({ id: d.id, nameZh: d.name_zh, nameEn: d.name_en, lat: d.lat, lng: d.lng })),
    metroLines: METRO_LINES,
    areas: AREAS.map((a) => ({ id: a.id, nameZh: a.nameZh, nameEn: a.nameEn })),
    themes: THEMES.map((t) => ({ id: t.id, titleZh: t.titleZh, titleEn: t.titleEn })),
    reportKinds: REPORT_KINDS,
    adCategories: AD_CATEGORIES,
    adPlans: AD_PLANS,
    features: {
      ai: !!env.NVIDIA_API_KEY,
      aiModel: env.NVIDIA_MODEL || DEFAULT_MODEL,
      cwa: !!env.CWA_API_KEY,
      tdx: !!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET),
      mail: !!(env.RESEND_API_KEY || env.EMAIL),
      turnstileSiteKey: env.TURNSTILE_SECRET ? (env.TURNSTILE_SITE_KEY || '0x4AAAAAAAG4mHbLkzDfF_fed') : '',
    },
  };
}

// ---------------- 天氣（只有 CWA 真實資料，沒有就回傳空） ----------------
export async function getWeather({ db, env, url, waitUntil }) {
  const district = url.searchParams.get('district');
  const rows = await db.all('SELECT * FROM weather_cache ORDER BY district_id');
  const t = now();
  const newest = rows.length ? Math.max(...rows.map((r) => r.updated_at || 0)) : 0;
  if (env.CWA_API_KEY && t - newest > 20 * 60_000 && t - (globalThis.__yoLastLazySync || 0) > 10 * 60_000) {
    globalThis.__yoLastLazySync = t;
    const p = syncWeather(env, { db }).catch((e) => console.warn('lazy sync', e.message));
    if (!rows.length) await p; else waitUntil(p);
  }
  const fresh = rows.length ? rows : await db.all('SELECT * FROM weather_cache ORDER BY district_id');
  let items = fresh.filter((r) => r.source !== 'demo').map(mapWeather);
  if (district) items = items.filter((x) => x.districtId === district);
  const updatedAt = Math.max(0, ...items.map((x) => x.updatedAt || 0));
  return {
    items,
    updatedAt,
    stale: items.length > 0 && t - updatedAt > 60 * 60_000,
    rainAlert: items.filter((x) => (x.pop ?? 0) >= 60).map((x) => x.districtId),
  };
}

// ---------------- 城市誌 ----------------
export async function listMagazine() {
  return { items: MAGAZINE.map(({ bodyZh, bodyEn, ...rest }) => ({ ...rest, excerptZh: bodyZh.slice(0, 60), excerptEn: bodyEn.slice(0, 120) })) };
}

export async function getMagazine({ db, params }) {
  const a = MAGAZINE.find((x) => x.id === params.id);
  if (!a) throw notFound('找不到這篇文章');
  const rows = await loadPlaces(db);
  const places = a.placeIds.map((id) => rows.find((r) => r.id === id)).filter(Boolean).map((r) => mapPlace(r));
  return { ...a, places };
}

// ---------------- 夜市 ----------------
async function stallSummaries(db, ids) {
  if (!ids.length) return new Map();
  const t = now();
  const rows = await db.all(
    `SELECT place_id, kind, COUNT(*) AS n, MAX(created_at) AS last FROM place_reports
     WHERE place_id IN (${ids.map(() => '?').join(',')}) AND created_at > ? GROUP BY place_id, kind`, [...ids, t - 12 * 3600_000]);
  const m = new Map();
  for (const r of rows) {
    const s = m.get(r.place_id) || { open: 0, closed: 0, queueLong: 0, queueShort: 0, last: 0 };
    if (r.kind === 'open') s.open = r.n;
    if (r.kind === 'closed') s.closed = r.n;
    if (r.kind === 'queue_long') s.queueLong = r.n;
    if (r.kind === 'queue_short') s.queueShort = r.n;
    s.last = Math.max(s.last, r.last);
    m.set(r.place_id, s);
  }
  return m;
}

export async function listNightMarkets({ db, url }) {
  const lat = Number(url.searchParams.get('lat'));
  const lng = Number(url.searchParams.get('lng'));
  const rows = await loadPlaces(db);
  const items = NIGHT_MARKETS.map((m) => ({
    ...m,
    stallCount: rows.filter((r) => r.market_id === m.id).length,
    distanceM: Number.isFinite(lat) && lat ? distanceM(lat, lng, m.lat, m.lng) : null,
  }));
  if (Number.isFinite(lat) && lat) items.sort((a, b) => a.distanceM - b.distanceM);
  return { items };
}

export async function getNightMarket({ db, params }) {
  const m = NIGHT_MARKETS.find((x) => x.id === params.id);
  if (!m) throw notFound('找不到這個夜市');
  const stalls = (await loadPlaces(db)).filter((r) => r.market_id === m.id);
  const sums = await stallSummaries(db, stalls.map((s) => s.id));
  const items = stalls.map((r) => {
    const s = sums.get(r.id) || null;
    return {
      ...mapPlace(r),
      status: s ? {
        openToday: s.open || s.closed ? s.open >= s.closed : null,
        queue: s.queueLong || s.queueShort ? (s.queueLong >= s.queueShort ? 'long' : 'short') : null,
        reports: s.open + s.closed + s.queueLong + s.queueShort,
        lastAt: s.last,
      } : null,
    };
  });
  // 排隊熱區：近 12 小時回報排很長的攤位
  const hot = items.filter((x) => x.status?.queue === 'long').map((x) => ({ id: x.id, name: x.name }));
  items.sort((a, b) => (b.status?.reports || 0) - (a.status?.reports || 0) || a.name.localeCompare(b.name, 'zh-Hant'));
  return { market: m, stalls: items, hotspots: hot };
}

// ---------------- 求助 ----------------
export async function sos() {
  return { numbers: EMERGENCY_NUMBERS, hospitals: HOSPITALS, lostFound: LOST_FOUND, phrases: HELP_PHRASES };
}

// ---------------- 退稅與伴手禮 ----------------
export async function shopping({ db }) {
  const rows = await loadPlaces(db);
  const stores = rows.filter((r) => (r.tags || '').includes(',tax_refund,')).map((r) => mapPlace(r));
  const souvenirShops = rows.filter((r) => ['bakery'].includes(r.category) && /微熱山丘|伊藤|聖瑪麗|一之軒|法蘭司|Boîte/.test(r.name)).map((r) => mapPlace(r));
  return { taxRefund: TAX_REFUND, stores, souvenirs: SOUVENIRS, souvenirShops };
}

// ---------------- 出境規劃 ----------------
const pad = (n) => String(n).padStart(2, '0');
const hhmm = (ms) => { const d = new Date(ms + 8 * 3600_000); return `${pad(d.getUTCHours())}:${pad(d.getUTCMinutes())}`; };
const minOfDay = (ms) => { const d = new Date(ms + 8 * 3600_000); return d.getUTCHours() * 60 + d.getUTCMinutes(); };
const toMin = (s) => { const [h, m] = s.split(':').map(Number); return h * 60 + m; };

function parseTaipeiTime(s) {
  // "2026-12-20T15:30" 或 "2026-12-20 15:30"（台北時間）
  const m = /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/.exec(String(s || ''));
  if (!m) return null;
  return Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4] - 8, +m[5]);
}

export async function planDeparture({ env, request }) {
  const body = await readJson(request, 10_000);
  let flight = null;
  if (body.flight) flight = await findFlight(env, body.flight).catch(() => null);
  let departAt = Number(body.departAt) || parseTaipeiTime(body.departTime);
  if (flight) {
    const f = parseTaipeiTime(flight.estimated || flight.scheduled);
    if (f) departAt = f;
  }
  if (!departAt) throw bad(flight === null && body.flight ? '查不到這個航班，請直接輸入起飛時間' : '請輸入航班或起飛時間');
  const airport = flight?.airport || (body.airport === 'TSA' ? 'TSA' : 'TPE');
  const lat = Number(body.lat); const lng = Number(body.lng);
  const hasLoc = Number.isFinite(lat) && lat !== 0;
  const steps = [];
  const notes = [];
  let leaveBy;
  if (airport === 'TPE') {
    const a = AIRPORT.tpe;
    const terminal2 = /2/.test(String(flight?.terminal || body.terminal || ''));
    const ride = terminal2 ? a.expressMinT2 : a.expressMinT1;
    const toA1 = hasLoc ? Math.round(distanceM(lat, lng, 25.0490, 121.5170) / 1000 * 3 + 12) : 30;
    const useIntown = body.intown !== false;
    const checkinDeadline = departAt - 180 * 60_000;
    const a1 = AIRPORT.intownCheckin.stations[0];
    const a1Open = minOfDay(checkinDeadline - 30 * 60_000) >= toMin(a1.open) && minOfDay(checkinDeadline - 30 * 60_000) <= toMin(a1.close);
    if (useIntown && a1Open) {
      const atA1 = checkinDeadline - 30 * 60_000;
      leaveBy = atA1 - toA1 * 60_000;
      steps.push({ time: hhmm(leaveBy), zh: '出發前往機場捷運 A1 台北車站', en: 'Leave for Airport MRT A1 Taipei Main Station' });
      steps.push({ time: hhmm(atA1), zh: '在 A1 預辦登機、託運行李（最晚起飛前 3 小時完成）', en: 'In-town check-in and bag drop at A1 (finish 3 h before departure)' });
      const airportBy = departAt - 90 * 60_000;
      const train = airportBy - (ride + 5) * 60_000;
      steps.push({ time: hhmm(train), zh: `最晚搭上直達車（約 ${ride} 分鐘到${terminal2 ? '第二' : '第一'}航廈）`, en: `Latest express train (about ${ride} min to Terminal ${terminal2 ? 2 : 1})` });
      steps.push({ time: hhmm(airportBy), zh: '抵達機場，直接安檢出境', en: 'Arrive at the airport and go through security' });
      notes.push({ zh: '預辦登機後到搭車前的空檔，可以在台北車站周邊逛街吃飯', en: 'Between check-in and your train you have free time around Taipei Main Station' });
    } else {
      const airportBy = departAt - a.arriveBeforeMin * 60_000;
      const train = airportBy - (ride + 5) * 60_000;
      leaveBy = train - toA1 * 60_000;
      steps.push({ time: hhmm(leaveBy), zh: '出發前往機場捷運 A1 台北車站', en: 'Leave for Airport MRT A1 Taipei Main Station' });
      steps.push({ time: hhmm(train), zh: `搭直達車（約 ${ride} 分鐘，約每 ${a.headwayMin} 分鐘一班）`, en: `Take the express (about ${ride} min, every ~${a.headwayMin} min)` });
      steps.push({ time: hhmm(airportBy), zh: '抵達機場報到（起飛前 3 小時）', en: 'Arrive and check in (3 h before departure)' });
      if (useIntown && !a1Open) notes.push({ zh: '這個時間 A1 預辦登機櫃台沒有開放（06:00–21:30）', en: 'A1 in-town check-in is closed at that time (06:00–21:30)' });
    }
    if (minOfDay(leaveBy) < 6 * 60 && minOfDay(leaveBy) > 60) notes.push({ zh: `${a.firstTrainZh}，太早的班機請改搭計程車或機場巴士`, en: `${a.firstTrainEn}; take a taxi or airport bus for very early flights` });
  } else {
    const a = AIRPORT.tsa;
    const airportBy = departAt - a.arriveBeforeMin * 60_000;
    const travel = hasLoc ? Math.round(distanceM(lat, lng, 25.0630, 121.5520) / 1000 * 3 + 12) : 30;
    leaveBy = airportBy - travel * 60_000;
    steps.push({ time: hhmm(leaveBy), zh: `出發前往松山機場（${a.mrtZh}）`, en: `Leave for Songshan Airport (${a.mrtEn})` });
    steps.push({ time: hhmm(airportBy), zh: '抵達機場報到', en: 'Arrive and check in' });
  }
  steps.push({ time: hhmm(departAt), zh: '起飛', en: 'Departure' });
  if (hasLoc) notes.push({ zh: '交通時間依你目前位置估算，尖峰時段請再提早', en: 'Travel time is estimated from your location — leave earlier at rush hour' });
  return {
    airport,
    flight,
    departAt,
    leaveBy,
    leaveByText: hhmm(leaveBy),
    steps,
    notes,
    intown: AIRPORT.intownCheckin,
  };
}

// ---------------- 人潮與改道 ----------------
export async function crowd({ db, env, url }) {
  const lat = Number(url.searchParams.get('lat'));
  const lng = Number(url.searchParams.get('lng'));
  const has = Number.isFinite(lat) && lat !== 0;
  let district = url.searchParams.get('district');
  if (!district && has) {
    let bd = Infinity;
    for (const [id, [a, b]] of Object.entries(DISTRICT_CENTERS)) { const d = (a - lat) ** 2 + (b - lng) ** 2; if (d < bd) { bd = d; district = id; } }
  }
  const w = district ? await db.first('SELECT * FROM weather_cache WHERE district_id = ?', [district]) : null;
  let parking = [];
  try {
    parking = (await getParking(env)).map((p) => ({ ...p, distanceM: has ? distanceM(lat, lng, p.lat, p.lng) : null }));
    if (has) parking = parking.filter((p) => p.distanceM <= 2000).sort((a, b) => a.distanceM - b.distanceM);
    parking = parking.slice(0, 8).map((p) => ({ ...p, occupancy: Math.round((1 - p.free / p.total) * 100) }));
  } catch { parking = []; }
  const busy = parking.length ? Math.round(parking.reduce((s, p) => s + p.occupancy, 0) / parking.length) : null;
  const t = now();
  const hour = new Date(t + 8 * 3600_000).getUTCHours();
  const peak = (hour >= 7 && hour < 9) || (hour >= 17 && hour < 19);
  const weather = w ? mapWeather(w) : null;
  const rainy = (weather?.pop ?? 0) >= 60 || (weather?.obsRainMm ?? 0) > 0;
  const tips = [];
  if (rainy) tips.push({ zh: '降雨機率偏高，改走地下街、空橋或室內景點', en: 'Rain is likely — use underground malls, skywalks or indoor spots', action: 'rain' });
  if (peak) tips.push({ zh: '現在是通勤尖峰，捷運較擠，可以晚 30 分鐘再出發或改騎 YouBike', en: 'Commute rush hour — the MRT is crowded; wait 30 min or take a YouBike', action: 'youbike' });
  if (busy !== null && busy >= 85) tips.push({ zh: '附近停車場快滿了，周邊人潮多', en: 'Nearby car parks are nearly full — expect crowds', action: 'crowd' });
  return { district, weather, parking, busyIndex: busy, peak, rainy, tips };
}

// ---------------- 旅程卡片（移動軌跡與打卡地圖） ----------------
async function tripPoints(db, trip) {
  return db.all('SELECT label, lat, lng, created_at FROM checkins WHERE account_id = ? AND created_at >= ? AND created_at < ? ORDER BY created_at ASC LIMIT 200', [trip.account_id, trip.start_at, trip.end_at]);
}

export async function createTrip({ db, env, request, url }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 5000);
  const from = Number(body.from); const to = Number(body.to);
  if (!from || !to || to <= from) throw bad('請選擇旅程的開始與結束時間');
  const title = String(body.title || '我的台北旅程').trim().slice(0, 30);
  const n = await db.first('SELECT COUNT(*) AS n FROM checkins WHERE account_id = ? AND created_at >= ? AND created_at < ?', [acc.id, from, to]);
  if (!n?.n) throw bad('這段時間沒有打卡紀錄');
  const id = uid('trip');
  await db.execute('INSERT INTO trips (id, account_id, title, start_at, end_at, created_at) VALUES (?, ?, ?, ?, ?, ?)', [id, acc.id, title, from, to, now()]);
  return { id, title, cardUrl: `${url.origin}/api/trips/${id}/card.svg`, shareUrl: `${url.origin}/?trip=${id}` };
}

export async function listTrips({ db, env, request, url }) {
  const acc = await requireAccount(request, db, env);
  const rows = await db.all('SELECT * FROM trips WHERE account_id = ? ORDER BY created_at DESC LIMIT 30', [acc.id]);
  return { items: rows.map((r) => ({ id: r.id, title: r.title, from: r.start_at, to: r.end_at, cardUrl: `${url.origin}/api/trips/${r.id}/card.svg`, shareUrl: `${url.origin}/?trip=${r.id}` })) };
}

export async function deleteTrip({ db, env, request, params }) {
  const acc = await requireAccount(request, db, env);
  await db.execute('DELETE FROM trips WHERE id = ? AND account_id = ?', [params.id, acc.id]);
  return { ok: true };
}

export async function getTrip({ db, params }) {
  const trip = await db.first('SELECT t.*, a.display_name, a.username FROM trips t JOIN accounts a ON a.id = t.account_id WHERE t.id = ?', [params.id]);
  if (!trip) throw notFound('找不到這趟旅程');
  const pts = await tripPoints(db, trip);
  return { id: trip.id, title: trip.title, author: trip.display_name, username: trip.username, from: trip.start_at, to: trip.end_at, points: pts.map((p) => ({ label: p.label, lat: p.lat, lng: p.lng, at: p.created_at })) };
}

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

export async function tripCard({ db, params }) {
  const trip = await db.first('SELECT t.*, a.display_name FROM trips t JOIN accounts a ON a.id = t.account_id WHERE t.id = ?', [params.id]);
  if (!trip) throw notFound('找不到這趟旅程');
  const pts = (await tripPoints(db, trip)).filter((p) => Number.isFinite(p.lat));
  const W = 1080; const H = 1350; const pad = 120; const mapTop = 260; const mapH = 760;
  // 以台北市範圍為底，若點很集中就放大
  let minLat = Math.min(...pts.map((p) => p.lat), 25.0); let maxLat = Math.max(...pts.map((p) => p.lat), 25.0);
  let minLng = Math.min(...pts.map((p) => p.lng), 121.5); let maxLng = Math.max(...pts.map((p) => p.lng), 121.5);
  if (pts.length) { minLat = Math.min(...pts.map((p) => p.lat)); maxLat = Math.max(...pts.map((p) => p.lat)); minLng = Math.min(...pts.map((p) => p.lng)); maxLng = Math.max(...pts.map((p) => p.lng)); }
  const spanLat = Math.max(maxLat - minLat, 0.01); const spanLng = Math.max(maxLng - minLng, 0.01);
  const cLat = (minLat + maxLat) / 2; const cLng = (minLng + maxLng) / 2;
  const scale = Math.min((W - pad * 2) / (spanLng * 0.906), mapH / spanLat) * 0.85;
  const px = (p) => [W / 2 + (p.lng - cLng) * 0.906 * scale, mapTop + mapH / 2 - (p.lat - cLat) * scale];
  let dist = 0;
  for (let i = 1; i < pts.length; i++) dist += distanceM(pts[i - 1].lat, pts[i - 1].lng, pts[i].lat, pts[i].lng) || 0;
  const xy = pts.map(px);
  const path = xy.map(([x, y], i) => `${i ? 'L' : 'M'}${x.toFixed(1)} ${y.toFixed(1)}`).join(' ');
  const dateFmt = (ms) => { const d = new Date(ms + 8 * 3600_000); return `${d.getUTCFullYear()}.${pad2(d.getUTCMonth() + 1)}.${pad2(d.getUTCDate())}`; };
  const districtsHit = new Set();
  for (const p of pts) {
    let bd = Infinity; let best = null;
    for (const [id, [a, b]] of Object.entries(DISTRICT_CENTERS)) { const d = (a - p.lat) ** 2 + (b - p.lng) ** 2; if (d < bd) { bd = d; best = id; } }
    if (best) districtsHit.add(best);
  }
  const dots = xy.map(([x, y], i) => `<circle cx="${x.toFixed(1)}" cy="${y.toFixed(1)}" r="${i === 0 || i === xy.length - 1 ? 16 : 11}" fill="${i === xy.length - 1 ? '#C2410C' : '#1F2937'}" stroke="#FAF7F2" stroke-width="5"/>`).join('');
  const labels = pts.slice(0, 14).map((p, i) => {
    const [x, y] = xy[i];
    return `<text x="${(x + 22).toFixed(1)}" y="${(y + 8).toFixed(1)}" font-size="24" fill="#374151">${esc(p.label.slice(0, 12))}</text>`;
  }).join('');
  const list = pts.slice(0, 6).map((p, i) => `<text x="${pad}" y="${1110 + i * 34}" font-size="26" fill="#4B5563">${i + 1}. ${esc(p.label.slice(0, 26))}</text>`).join('');
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" font-family="'Noto Sans TC','PingFang TC','Microsoft JhengHei',sans-serif">
<rect width="${W}" height="${H}" fill="#FAF7F2"/>
<text x="${pad}" y="150" font-size="56" font-weight="600" fill="#111827">${esc(trip.title)}</text>
<text x="${pad}" y="205" font-size="28" fill="#6B7280">${esc(trip.display_name)} · ${dateFmt(trip.start_at)} – ${dateFmt(trip.end_at - 1)}</text>
<rect x="${pad - 20}" y="${mapTop - 20}" width="${W - (pad - 20) * 2}" height="${mapH + 40}" rx="28" fill="#F1ECE4"/>
<path d="${path}" fill="none" stroke="#C2410C" stroke-width="7" stroke-linecap="round" stroke-linejoin="round" stroke-dasharray="2 14" opacity="0.9"/>
${dots}${labels}
<text x="${pad}" y="1070" font-size="30" font-weight="600" fill="#111827">${pts.length} 個地點 · ${(dist / 1000).toFixed(1)} 公里 · ${districtsHit.size} 個行政區</text>
${list}
<text x="${W - pad}" y="${H - 70}" font-size="26" text-anchor="end" fill="#9CA3AF">遊台北 YoTaipei</text>
</svg>`;
  return new Response(svg, { headers: { 'content-type': 'image/svg+xml; charset=utf-8', 'cache-control': 'public, max-age=300', 'access-control-allow-origin': '*' } });
}
const pad2 = (n) => String(n).padStart(2, '0');

export const DISTRICTS = DISTRICT_IDS;
export { isOpenAt };

// ---------------- 下載頁：最新 APK（GitHub Releases，快取 10 分鐘） ----------------
let releaseMemo = null;
const RELEASES = 'https://github.com/huhm-cc/yo-taipei/releases';
export async function appLatest({ env }) {
  if (releaseMemo && releaseMemo.exp > Date.now()) return releaseMemo.val;
  const f = env.__fetch || fetch;
  let val = null;
  // 1) GitHub API（有檔案大小、日期）；Cloudflare 共用 IP 常被限流，失敗就改用 2)
  try {
    const res = await f('https://api.github.com/repos/huhm-cc/yo-taipei/releases/latest', { headers: { 'User-Agent': 'yotaipei', Accept: 'application/vnd.github+json' } });
    if (res.ok) {
      const r = await res.json();
      const apk = (r.assets || []).find((x) => /\.apk$/i.test(x.name));
      val = {
        version: String(r.tag_name || '').replace(/^v/, ''),
        publishedAt: r.published_at ? Date.parse(r.published_at) : 0,
        apkUrl: apk?.browser_download_url || null,
        apkSize: apk?.size || 0,
        downloads: apk?.download_count || 0,
        releaseUrl: r.html_url || RELEASES,
        notes: String(r.body || '').replace(/\r/g, '').slice(0, 1500),
      };
    }
  } catch { /* fall through */ }
  // 2) releases/latest 轉址帶有版本標籤，APK 檔名固定為 YoTaipei-v{版本}.apk
  if (!val) {
    try {
      const res = await f(`${RELEASES}/latest`, { method: 'HEAD', redirect: 'manual', headers: { 'User-Agent': 'yotaipei' } });
      const tag = (res.headers.get('location') || '').match(/\/tag\/(v?[\w.\-]+)/)?.[1];
      if (tag) {
        const v = tag.replace(/^v/, '');
        val = { version: v, publishedAt: 0, apkUrl: `${RELEASES}/download/${tag}/YoTaipei-${tag}.apk`, apkSize: 0, downloads: 0, releaseUrl: `${RELEASES}/tag/${tag}` };
      }
    } catch { /* fall through */ }
  }
  val = val || { version: '', publishedAt: 0, apkUrl: null, apkSize: 0, downloads: 0, releaseUrl: `${RELEASES}/latest` };
  releaseMemo = { val, exp: Date.now() + (val.version ? 600_000 : 60_000) };
  return val;
}

// ---------------- 地圖圖磚代理（OpenStreetMap，Cloudflare 快取 7 天） ----------------
export async function tile({ env, params }) {
  const z = Number(params.z);
  const x = Number(params.x);
  const y = Number(String(params.y).replace(/\.png$/, ''));
  const max = 2 ** z;
  if (!Number.isInteger(z) || z < 3 || z > 19 || !Number.isInteger(x) || !Number.isInteger(y) || x < 0 || y < 0 || x >= max || y >= max) {
    return new Response('bad tile', { status: 400 });
  }
  const key = new Request(`https://yotaipei.tiles/${z}/${x}/${y}.png`);
  const cache = globalThis.caches?.default;
  if (cache) {
    const hit = await cache.match(key).catch(() => null);
    if (hit) return hit;
  }
  const res = await (env.__fetch || fetch)(`https://tile.openstreetmap.org/${z}/${x}/${y}.png`, {
    headers: { 'User-Agent': 'YoTaipei/2.5 (+https://yotp.huhm.cc/about)', Referer: 'https://yotp.huhm.cc/' },
  });
  if (!res.ok) return new Response('tile unavailable', { status: 503 });
  const out = new Response(res.body, {
    headers: { 'content-type': 'image/png', 'cache-control': 'public, max-age=604800', 'access-control-allow-origin': '*' },
  });
  if (cache) await cache.put(key, out.clone()).catch(() => {});
  return out;
}
