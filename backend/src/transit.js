// 即時大眾運輸：台北捷運、台北市公車（TDX）、YouBike 2.0（台北市資料大平臺，免金鑰）
import { createDb } from './turso.js';
import { HttpError } from './util.js';

const TDX_TOKEN_URL = 'https://tdx.transportdata.tw/auth/realms/TDXConnect/protocol/openid-connect/token';
const TDX_API = 'https://tdx.transportdata.tw/api';
const NTPC_YOUBIKE_URL = 'https://data.ntpc.gov.tw/api/datasets/010e5b15-3823-4b20-b401-b1cf000550c5/json?page=0&size=2500';
const YOUBIKE_URL = 'https://tcgbusfs.blob.core.windows.net/dotapp/youbike/v2/youbike_immediate.json';

export const METRO_LINES = [
  { id: 'BR', nameZh: '文湖線', nameEn: 'Wenhu Line', color: '#B5822F' },
  { id: 'R', nameZh: '淡水信義線', nameEn: 'Tamsui-Xinyi Line', color: '#D8262F' },
  { id: 'G', nameZh: '松山新店線', nameEn: 'Songshan-Xindian Line', color: '#12895A' },
  { id: 'O', nameZh: '中和新蘆線', nameEn: 'Zhonghe-Xinlu Line', color: '#F5A623' },
  { id: 'BL', nameZh: '板南線', nameEn: 'Bannan Line', color: '#1F6FC2' },
  { id: 'Y', nameZh: '環狀線', nameEn: 'Circular Line', color: '#E8C516' },
];

const memo = new Map();
const busy = new Map();

/**
 * 即時資料共用快取。TDX 免費金鑰每分鐘只能呼叫約 5 次，所以：
 *   - 同一個機房的所有人共用一份（Cache API），ttl 內不重抓
 *   - 同時很多人要同一份時只抓一次
 *   - 抓不到就先給上一份（最多 staleSec 秒前的），並標 failed，畫面會顯示資料是幾分鐘前的
 * 回傳 { val, at, failed }
 */
export async function live(key, ttlSec, staleSec, fn) {
  const k = `live:${key}`;
  const t = Date.now();
  let hit = memo.get(k);
  const cache = globalThis.caches?.default;
  const req = new Request(`https://yotaipei.cache/${encodeURIComponent(k)}`);
  if ((!hit || t - hit.at >= ttlSec * 1000) && cache) {
    try {
      const r = await cache.match(req);
      if (r) { const c = await r.json(); if (!hit || c.at > hit.at) { hit = c; memo.set(k, c); } }
    } catch { /* ignore */ }
  }
  if (hit && t - hit.at < ttlSec * 1000) return hit;
  if (busy.has(k)) return busy.get(k);
  const job = (async () => {
    try {
      const entry = { val: await fn(), at: Date.now() };
      if (memo.size > 300) for (const x of [...memo.keys()].slice(0, 100)) memo.delete(x);
      memo.set(k, entry);
      if (cache) await cache.put(req, new Response(JSON.stringify(entry), { headers: { 'content-type': 'application/json', 'cache-control': `max-age=${staleSec}` } })).catch(() => {});
      return entry;
    } catch (e) {
      if (hit && t - hit.at < staleSec * 1000) return { ...hit, failed: true };
      throw e;
    } finally { busy.delete(k); }
  })();
  busy.set(k, job);
  return job;
}

/** 固定資料（車站、出口、首末班車…）：每週由 GitHub Actions 存進 Turso，這裡只讀資料庫；還沒有才直接問 TDX */
export const STATIC = {
  'trtc-stations': ['/v2/Rail/Metro/Station/TRTC', mapStations],
  'trtc-lines': ['/v2/Rail/Metro/StationOfLine/TRTC', mapLines],
  'trtc-elevators': ['/v2/Rail/Metro/StationExit/TRTC', mapElevators],
  'trtc-firstlast': ['/v2/Rail/Metro/FirstLastTimetable/TRTC', mapFirstLast],
  'tpe-carparks': ['/v1/Parking/OffStreet/CarPark/City/Taipei', mapCarparks],
};

async function staticData(env, key, fetchImpl) {
  return edgeCached(`static2:${key}`, 21_600, async () => {
    if (env.TURSO_DATABASE_URL) {
      try {
        const row = await createDb(env).first('SELECT json FROM tdx_static WHERE key = ?', [key]);
        if (row) return JSON.parse(row.json);
      } catch { /* 資料庫讀不到就直接問 TDX */ }
    }
    const [path, map] = STATIC[key];
    const out = map(await tdxGet(env, path, fetchImpl));
    if (!out.length) throw new Error('TDX 回傳空資料'); // 空的不要快取
    return out;
  });
}

let tdxToken = null;
export async function getTdxToken(env, fetchImpl) {
  if (!env.TDX_CLIENT_ID || !env.TDX_CLIENT_SECRET) return null;
  if (tdxToken && tdxToken.exp > Date.now() + 60_000) return tdxToken.value;
  const body = new URLSearchParams({ grant_type: 'client_credentials', client_id: env.TDX_CLIENT_ID, client_secret: env.TDX_CLIENT_SECRET });
  const resp = await fetchImpl(TDX_TOKEN_URL, { method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' }, body, signal: AbortSignal.timeout(10_000) });
  if (!resp.ok) throw new Error(`TDX token HTTP ${resp.status}`);
  const data = await resp.json();
  tdxToken = { value: data.access_token, exp: Date.now() + (data.expires_in || 3600) * 1000 };
  return tdxToken.value;
}

const TDX_BUSY = () => new HttpError(503, '交通部即時資料的使用量滿了，請過一分鐘再試', 'tdx_busy');
let tdxPausedUntil = 0;

export async function tdxGet(env, path, fetchImpl, kind = 'basic', timeoutMs = 12_000) {
  // 剛被擋過就先休息 15 秒，不要一直撞
  if (Date.now() < tdxPausedUntil) throw TDX_BUSY();
  const token = await getTdxToken(env, fetchImpl);
  if (!token) return null;
  const sep = path.includes('?') ? '&' : '?';
  const resp = await fetchImpl(`${TDX_API}/${kind}${path}${sep}%24format=JSON`, {
    headers: { authorization: `Bearer ${token}`, accept: 'application/json', 'accept-encoding': 'gzip' },
    signal: AbortSignal.timeout(timeoutMs),
  });
  if (resp.status === 429) { tdxPausedUntil = Date.now() + 15_000; throw TDX_BUSY(); }
  if (!resp.ok) throw new HttpError(503, `交通部資料暫時無法使用（${resp.status}）`, 'tdx');
  return resp.json();
}

const zh = (o) => (o && typeof o === 'object' ? o.Zh_tw || o.Zh || '' : o || '');
const en = (o) => (o && typeof o === 'object' ? o.En || '' : '');

/** 捷運路線狀態＋列車即時看板 */
export async function getMetro(env, fetchImpl = fetch) {
  const hasKey = hasTdx(env);
  const lines = METRO_LINES.map((l) => ({ ...l, status: hasKey ? 'normal' : 'unknown', messageZh: hasKey ? '營運正常' : '目前無法取得營運狀態', messageEn: hasKey ? 'Normal service' : 'Status unavailable' }));
  if (!hasKey) {
    return { lines, board: [], source: 'static', updatedAt: Date.now(), messageZh: '目前無法取得即時列車資訊', messageEn: 'Live trains unavailable' };
  }
  let messageZh = null; let messageEn = null;
  const [alerts, board] = await Promise.allSettled([
    live('metro-alerts', 300, 1800, async () => {
      const d = await tdxGet(env, '/v2/Rail/Metro/Alert/TRTC', fetchImpl);
      return (Array.isArray(d) ? d : d?.Alerts || []).map((a) => ({
        status: Number(a.Status ?? a.AlertStatus ?? 1), title: String(a.Title || a.Description || '營運異常').slice(0, 80),
        lineIds: (a.Scope?.Lines || a.Scope?.LineSections || []).map((x) => x.LineID).filter(Boolean),
      })).filter((a) => a.status !== 1); // 1 = 正常
    }),
    live('metro-board', 30, 600, async () => {
      const d = await tdxGet(env, '/v2/Rail/Metro/LiveBoard/TRTC', fetchImpl);
      return (Array.isArray(d) ? d : []).slice(0, 400).map((x) => ({
        lineId: x.LineID || '',
        stationId: x.StationID || '',
        stationZh: zh(x.StationName),
        stationEn: en(x.StationName),
        destinationZh: zh(x.DestinationStationName) || zh(x.TripHeadSign),
        destinationEn: en(x.DestinationStationName) || en(x.TripHeadSign),
        etaMin: x.EstimateTime !== null && x.EstimateTime !== undefined && Number.isFinite(Number(x.EstimateTime)) ? Number(x.EstimateTime) : null,
        updatedAt: x.UpdateTime || x.SrcUpdateTime || null,
      }));
    }),
  ]);
  if (alerts.status === 'fulfilled') {
    for (const a of alerts.value.val) for (const l of lines) {
      if (!a.lineIds.length || a.lineIds.includes(l.id)) { l.status = 'alert'; l.messageZh = a.title; l.messageEn = 'Service alert — see details'; }
    }
  } else {
    // 取不到營運通報：不要假裝「營運正常」，改成「未知」
    messageZh = '營運狀態暫時無法取得';
    messageEn = 'Service status temporarily unavailable';
    for (const l of lines) { l.status = 'unknown'; l.messageZh = '目前無法取得營運狀態'; l.messageEn = 'Status unavailable'; }
  }
  if (board.status === 'rejected') {
    return { lines, board: [], source: 'static', updatedAt: Date.now(), messageZh: messageZh || '列車到站資訊暫時無法取得', messageEn: messageEn || 'Live train board temporarily unavailable' };
  }
  return { lines, board: board.value.val, source: 'tdx', failed: !!board.value.failed, updatedAt: board.value.at, messageZh, messageEn };
}

const BUS_STATUS = {
  0: ['', ''],
  1: ['尚未發車', 'Not departed'],
  2: ['交管不停靠', 'Skipped (traffic control)'],
  3: ['末班車已過', 'Last bus passed'],
  4: ['今日未營運', 'Not in service today'],
};

const BUS_CITIES = [['Taipei', '台北市', 'Taipei'], ['NewTaipei', '新北市', 'New Taipei']];
const hasTdx = (env) => !!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET);

function mapEta(x) {
  const st = Number(x.StopStatus ?? 0);
  // EstimateTime 沒有值時 Number(null) 會變成 0，要當成「不知道」而不是「進站中」
  const eta = x.EstimateTime === null || x.EstimateTime === undefined || !Number.isFinite(Number(x.EstimateTime)) ? null : Number(x.EstimateTime);
  return {
    etaSec: eta,
    statusZh: BUS_STATUS[st]?.[0] ?? '',
    statusEn: BUS_STATUS[st]?.[1] ?? '',
    plate: x.PlateNumb && x.PlateNumb !== '-1' ? x.PlateNumb : null,
  };
}

/** 公車預估到站：路線、站序來自資料庫（每週更新），即時到站只問 TDX 一次 */
export async function getBusEta(env, route, fetchImpl = fetch) {
  const r = String(route || '').trim().slice(0, 20);
  const none = (extra) => ({ route: r, items: [], similar: [], headsigns: [], source: 'none', updatedAt: Date.now(), messageZh: null, messageEn: null, ...extra });
  if (!r) return none({ messageZh: '請輸入路線號碼', messageEn: 'Enter a route number' });
  if (!hasTdx(env)) return none({ source: 'static', messageZh: '目前無法取得公車到站資訊', messageEn: 'Bus arrivals unavailable' });
  const db = createDb(env);
  const known = await db.all('SELECT city, route, json FROM bus_routes WHERE route = ? COLLATE NOCASE ORDER BY city DESC', [r]).catch(() => []);
  const any = known.length || !!(await db.first('SELECT 1 AS x FROM bus_routes LIMIT 1').catch(() => null));
  if (!known.length && any) {
    const like = await db.all("SELECT DISTINCT route FROM bus_routes WHERE route LIKE ? ESCAPE '\\' ORDER BY length(route), route LIMIT 12", [`%${r.replace(/[\\%_]/g, '\\$&')}%`]);
    const similar = like.map((x) => x.route);
    return none({
      similar, source: 'tdx',
      messageZh: similar.length ? `沒有「${r}」這條路線，你要找的是不是：` : '查無此路線（目前支援台北市與新北市公車）',
      messageEn: similar.length ? `No route "${r}". Did you mean:` : 'Route not found (Taipei and New Taipei buses only)',
    });
  }
  // 同一個路線號碼兩個縣市都有時（例如不同業者），台北市優先；資料庫還沒建好時才兩邊都問
  const targets = known.length ? [known[0]] : BUS_CITIES.map(([city]) => ({ city, route: r, json: null }));
  for (const k of targets) {
    const [, cityZh, cityEn] = BUS_CITIES.find(([c]) => c === k.city);
    let e;
    try {
      e = await live(`bus:${k.city}:${k.route}`, 25, 600, async () => {
        const d = await tdxGet(env, `/v2/Bus/EstimatedTimeOfArrival/City/${k.city}/${encodeURIComponent(k.route)}`, fetchImpl);
        return (Array.isArray(d) ? d : []).filter((x) => zh(x.RouteName) === k.route)
          .map((x) => ({ uid: x.StopUID || '', zh: zh(x.StopName), en: en(x.StopName), direction: Number(x.Direction ?? 0), seq: Number(x.StopSequence) || 0, ...mapEta(x) }));
      });
    } catch (err) {
      if (!k.json) throw err;
      e = { val: [], at: Date.now(), failed: true };
    }
    if (!k.json && !e.val.length) continue;
    const dirs = k.json ? JSON.parse(k.json) : {};
    const items = [];
    const best = new Map(); // 同一站有好幾班車時留最快到的
    for (const x of e.val) for (const key of [`${x.direction}|${x.uid}`, `${x.direction}|${x.zh}`]) {
      const o = best.get(key);
      if (!o || (x.etaSec ?? 1e9) < (o.etaSec ?? 1e9)) best.set(key, x);
    }
    const pub = ({ etaSec, statusZh, statusEn, plate }) => ({ etaSec, statusZh, statusEn, plate });
    if (k.json) {
      for (const [d, v] of Object.entries(dirs)) {
        v.stops.forEach(([uid, name, nameEn], i) => {
          const x = best.get(`${d}|${uid}`) || best.get(`${d}|${name}`);
          items.push({ stopZh: name, stopEn: nameEn, direction: Number(d), sequence: i + 1, ...(x ? pub(x) : { etaSec: null, statusZh: '無資料', statusEn: 'No data', plate: null }) });
        });
      }
    } else {
      const seen = new Set();
      for (const x of e.val.slice().sort((p, q) => p.direction - q.direction || p.seq - q.seq || (p.etaSec ?? 1e9) - (q.etaSec ?? 1e9))) {
        const key = `${x.direction}|${x.seq}|${x.zh}`;
        if (seen.has(key)) continue;
        seen.add(key);
        items.push({ stopZh: x.zh, stopEn: x.en, direction: x.direction, sequence: x.seq, ...pub(x) });
      }
    }
    return {
      route: k.route, cityZh, cityEn, headsigns: Object.entries(dirs).map(([d, v]) => ({ direction: Number(d), zh: v.to, en: v.toEn })),
      items, similar: [], source: e.failed && !e.val.length ? 'static' : 'tdx', failed: !!e.failed, updatedAt: e.at,
      messageZh: null, messageEn: null,
    };
  }
  return none({ source: 'tdx', messageZh: '查無此路線或目前沒有資料', messageEn: 'Route not found or no data' });
}

/** 附近站牌：350 公尺內每個站牌、每條路線還有幾分鐘到（站牌在資料庫，只有到站時間問 TDX） */
export async function getBusNear(env, lat, lng, fetchImpl = fetch) {
  const none = (messageZh, messageEn, source = 'none') => ({ stops: [], source, updatedAt: Date.now(), messageZh, messageEn });
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return none('需要目前位置', 'Location needed');
  const R = 350;
  const dLat = R / 111_000; const dLng = R / (111_000 * Math.cos((lat * Math.PI) / 180));
  const rows = (await createDb(env).all('SELECT * FROM bus_stops WHERE lat BETWEEN ? AND ? AND lng BETWEEN ? AND ? LIMIT 1500', [lat - dLat, lat + dLat, lng - dLng, lng + dLng]))
    .map((s) => ({ ...s, d: distM(lat, lng, s.lat, s.lng) })).filter((s) => s.d <= R);
  if (!rows.length) return none(`${R} 公尺內沒有公車站牌（目前支援台北市與新北市）`, `No bus stops within ${R} m`);
  // 位置取到約 200 公尺一格，附近的人共用同一次查詢；範圍放大一點才蓋得住
  const la = (Math.round(lat * 500) / 500).toFixed(3); const ln = (Math.round(lng * 500) / 500).toFixed(3);
  let e = null;
  if (hasTdx(env)) {
    e = await live(`busnear:${la},${ln}`, 30, 300, async () => {
      const d = await tdxGet(env, `/v2/Bus/EstimatedTimeOfArrival/NearBy?%24spatialFilter=nearby(${la}%2C${ln}%2C550)`, fetchImpl, 'advanced');
      return (Array.isArray(d) ? d : []).map((x) => ({ uid: x.StopUID, ...mapEta(x) }));
    }).catch(() => null);
  }
  const eta = new Map();
  for (const x of e?.val || []) { const o = eta.get(x.uid); if (!o || (x.etaSec ?? 1e9) < (o.etaSec ?? 1e9)) eta.set(x.uid, x); }
  // 同名站牌（馬路兩側、好幾支）合成一個
  const groups = new Map();
  for (const s of rows) {
    const g = groups.get(s.name) || { name: s.name, nameEn: s.name_en || '', lat: s.lat, lng: s.lng, distanceM: 1e9, rows: new Map() };
    if (s.d < g.distanceM) { g.distanceM = s.d; g.lat = s.lat; g.lng = s.lng; }
    const x = eta.get(s.uid);
    const row = { route: s.route, direction: s.dir, toZh: s.to_zh || '', toEn: s.to_en || '', etaSec: x?.etaSec ?? null, statusZh: x ? x.statusZh : '', statusEn: x ? x.statusEn : '' };
    const k = `${row.route}|${row.direction}`;
    const old = g.rows.get(k);
    if (!old || (row.etaSec ?? 1e9) < (old.etaSec ?? 1e9)) g.rows.set(k, row);
    groups.set(s.name, g);
  }
  const stops = [...groups.values()].sort((a, b) => a.distanceM - b.distanceM).slice(0, 12)
    .map(({ rows: m, ...g }) => ({ ...g, routes: [...m.values()].sort((a, b) => (a.etaSec ?? 1e9) - (b.etaSec ?? 1e9) || a.route.localeCompare(b.route, 'zh-Hant', { numeric: true })).slice(0, 40) }));
  return { stops, source: e ? 'tdx' : 'static', failed: !e || !!e.failed, updatedAt: e?.at || Date.now(), messageZh: e ? null : '到站時間暫時取不到，先列出經過的路線', messageEn: e ? null : 'Arrival times unavailable — showing routes only' };
}

const bike = (s) => ({
  id: String(s.sno ?? ''),
  nameZh: String(s.sna ?? '').replace(/^YouBike2\.0_/, ''),
  nameEn: String(s.snaen ?? '').replace(/^YouBike2\.0_/, ''),
  districtZh: s.sarea ?? '',
  addressZh: s.ar ?? '',
  total: Number(s.total ?? s.tot ?? s.tot_quantity ?? s.Quantity ?? 0),
  rent: Number(s.available_rent_bikes ?? s.sbi ?? s.sbi_quantity ?? 0),
  ret: Number(s.available_return_bikes ?? s.bemp ?? 0),
  lat: Number(s.latitude ?? s.lat ?? 0),
  lng: Number(s.longitude ?? s.lng ?? 0),
  active: String(s.act ?? '1') === '1',
  updatedAt: s.mday || s.updateTime || s.srcUpdateTime || null,
});

async function bikeList(url, fetchImpl) {
  const resp = await fetchImpl(url, { headers: { accept: 'application/json' }, signal: AbortSignal.timeout(15_000) });
  if (!resp.ok) throw new HttpError(503, `YouBike 資料暫時無法使用（${resp.status}）`, 'youbike');
  const data = await resp.json();
  const list = (Array.isArray(data) ? data : data.retVal ? Object.values(data.retVal) : []).map(bike);
  if (!list.length) throw new HttpError(503, 'YouBike 資料暫時是空的', 'youbike');
  return list;
}

/** YouBike 2.0 即時車位：台北市（每分鐘）＋新北市（每 5 分鐘），都是市政府開放資料、免金鑰 */
export async function getYouBike(env, { districtZh, q, lat, lng } = {}, fetchImpl = fetch) {
  const res = await Promise.allSettled([
    live('youbike-tpe', 60, 1800, () => bikeList(env.YOUBIKE_URL || YOUBIKE_URL, fetchImpl)),
    live('youbike-ntpc', 240, 3600, async () => (await bikeList(NTPC_YOUBIKE_URL, fetchImpl)).map((s) => ({ ...s, addressZh: s.addressZh ? `新北市${s.districtZh}${s.addressZh}` : '' }))),
  ]);
  const parts = res.filter((x) => x.status === 'fulfilled').map((x) => x.value);
  if (!parts.length) throw res[0].reason;
  let items = parts.flatMap((x) => x.val);
  if (districtZh) items = items.filter((s) => s.districtZh === districtZh);
  if (q) {
    const k = String(q).toLowerCase();
    items = items.filter((s) => s.nameZh.includes(q) || s.nameEn.toLowerCase().includes(k) || s.addressZh.includes(q));
  }
  if (Number.isFinite(lat) && lat) {
    items = items.map((s) => ({ ...s, distanceM: distM(lat, lng, s.lat, s.lng) })).sort((a, b) => a.distanceM - b.distanceM).slice(0, 30);
  }
  // 資料真正抓回來的時間（不是這次請求的時間）；兩邊不同時用比較舊的
  return { items: items.slice(0, 300), source: 'opendata', failed: res.some((x) => x.status === 'rejected' || x.value.failed), updatedAt: Math.min(...parts.map((x) => x.at)) };
}

function mapFirstLast(d) {
  return (Array.isArray(d) ? d : []).map((x) => ({
    s: zh(x.StationName), line: x.LineID || lineOf(x.StationID) || '', toZh: zh(x.TripHeadSign) || zh(x.DestinationStationName) || zh(x.DestinationStaionName), toEn: en(x.DestinationStationName) || en(x.DestinationStaionName) || '',
    first: String(x.FirstTrainTime || '').slice(0, 5), last: String(x.LastTrainTime || '').slice(0, 5),
    days: ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'].map((k) => (x.ServiceDay?.[k] ?? 1 ? 1 : 0)).join(''),
  }));
}

/** 捷運站的首末班車 */
export async function getFirstLast(env, stationName, fetchImpl = fetch) {
  const name = String(stationName || '').trim();
  if (!name || !hasTdx(env)) return { station: name, items: [] };
  const all = await staticData(env, 'trtc-firstlast', fetchImpl);
  const dow = new Date(Date.now() + 8 * 3600_000).getUTCDay();
  const seen = new Set();
  const items = all.filter((x) => x.s === name && x.days[dow] === '1').map(({ s: _s, days: _d, ...x }) => ({ ...x, toZh: x.toZh.replace(/^往/, '').replace(/站$/, '') }))
    .filter((x) => { const k = `${x.line}|${x.toZh}|${x.first}|${x.last}`; if (seen.has(k)) return false; seen.add(k); return true; });
  return { station: name, items };
}

function distM(aLat, aLng, bLat, bLng) {
  const R = 6371000; const r = (d) => (d * Math.PI) / 180;
  const x = Math.sin(r(bLat - aLat) / 2) ** 2 + Math.cos(r(aLat)) * Math.cos(r(bLat)) * Math.sin(r(bLng - aLng) / 2) ** 2;
  return Math.round(2 * R * Math.asin(Math.sqrt(x)));
}

/** 用 Cache API 存較大的靜態資料（例如車站清單），不同 isolate 共用 */
export async function edgeCached(key, ttlSec, fn) {
  const memoKey = `edge:${key}`;
  const hit = memo.get(memoKey);
  if (hit && hit.exp > Date.now()) return hit.val;
  const cache = globalThis.caches?.default;
  const req = new Request(`https://yotaipei.cache/${encodeURIComponent(key)}`);
  if (cache) {
    try {
      const r = await cache.match(req);
      if (r) { const val = await r.json(); memo.set(memoKey, { val, exp: Date.now() + 300_000 }); return val; }
    } catch { /* ignore */ }
  }
  const val = await fn();
  if (memo.size > 300) for (const k of [...memo.keys()].slice(0, 100)) memo.delete(k);
  memo.set(memoKey, { val, exp: Date.now() + Math.min(ttlSec * 1000, 3600_000) });
  if (cache) {
    try { await cache.put(req, new Response(JSON.stringify(val), { headers: { 'content-type': 'application/json', 'cache-control': `max-age=${ttlSec}` } })); } catch { /* ignore */ }
  }
  return val;
}

const LINE_ORDER = ['BR', 'R', 'G', 'O', 'BL', 'Y'];
const lineOf = (stationId) => (/^(BR|BL|R|G|O|Y)/.exec(stationId || '') || [])[1] || null;

function mapStations(data) {
  const byName = new Map();
  for (const s of Array.isArray(data) ? data : []) {
    const nameZh = zh(s.StationName);
    const lat = Number(s.StationPosition?.PositionLat);
    const lng = Number(s.StationPosition?.PositionLon);
    const line = lineOf(s.StationID);
    if (!nameZh || !Number.isFinite(lat) || !line) continue;
    const cur = byName.get(nameZh);
    if (cur) { if (!cur.lineIds.includes(line)) cur.lineIds.push(line); cur.ids.push(s.StationID); continue; }
    byName.set(nameZh, { id: s.StationID, ids: [s.StationID], nameZh, nameEn: en(s.StationName), lat, lng, lineIds: [line] });
  }
  return [...byName.values()];
}

/** 台北捷運車站（含座標與所屬路線） */
export async function getStations(env, fetchImpl = fetch) {
  if (!hasTdx(env)) return [];
  return staticData(env, 'trtc-stations', fetchImpl);
}

function mapLines(data) {
  return METRO_LINES.map((l) => {
    const rows = (Array.isArray(data) ? data : []).filter((x) => x.LineID === l.id);
    // 有些線有多段（例如支線），取最長的一段為主線，其他接在後面
    const seen = new Set();
    const list = [];
    for (const r of rows.sort((a, b) => (b.Stations?.length || 0) - (a.Stations?.length || 0))) {
      for (const st of (r.Stations || []).slice().sort((a, b) => a.Sequence - b.Sequence)) {
        if (seen.has(st.StationID)) continue;
        seen.add(st.StationID);
        list.push({ id: st.StationID, nameZh: zh(st.StationName), nameEn: en(st.StationName) });
      }
    }
    return { id: l.id, stations: list };
  }).filter((l) => l.stations.length);
}

/** 各線車站順序（下車提醒、到站倒數用） */
export async function getLines(env, fetchImpl = fetch) {
  if (!hasTdx(env)) return { lines: METRO_LINES.map((l) => ({ ...l, stations: [] })) };
  const [data, stations] = await Promise.all([staticData(env, 'trtc-lines', fetchImpl), getStations(env, fetchImpl).catch(() => [])]);
  const pos = new Map();
  for (const s of stations) for (const id of s.ids) pos.set(id, s);
  const lines = METRO_LINES.map((l) => ({
    ...l, stations: (data.find((x) => x.id === l.id)?.stations || []).map((st) => ({ ...st, lat: pos.get(st.id)?.lat ?? null, lng: pos.get(st.id)?.lng ?? null })),
  })).sort((a, b) => LINE_ORDER.indexOf(a.id) - LINE_ORDER.indexOf(b.id));
  return { lines };
}

/** 單一車站的列車到站倒數 */
export async function getStationBoard(env, stationName, fetchImpl = fetch) {
  const all = await getMetro(env, fetchImpl);
  const name = String(stationName || '').trim();
  const board = (all.board || []).filter((b) => b.stationZh === name || b.stationEn.toLowerCase() === name.toLowerCase());
  return { station: name, board, lines: all.lines, source: all.source, failed: !!all.failed, messageZh: all.messageZh, messageEn: all.messageEn, updatedAt: all.updatedAt || Date.now() };
}

function mapElevators(data) {
  return (Array.isArray(data) ? data : []).filter((x) => x.Elevator === true || x.Elevator === 1).map((x) => ({
    id: `${x.StationID}-${x.ExitID}`,
    nameZh: `${zh(x.StationName)}站 ${x.ExitName ? zh(x.ExitName) : x.ExitID}`.replace(/站站/, '站'),
    nameEn: `${en(x.StationName)} Stn ${x.ExitName ? en(x.ExitName) || x.ExitID : x.ExitID}`,
    address: x.LocationDescription || '',
    lat: Number(x.ExitPosition?.PositionLat) || null,
    lng: Number(x.ExitPosition?.PositionLon) || null,
  })).filter((x) => x.lat);
}

/** 捷運出入口無障礙電梯 */
export async function getElevators(env, fetchImpl = fetch) {
  if (!hasTdx(env)) return [];
  return staticData(env, 'trtc-elevators', fetchImpl);
}

function mapCarparks(d) {
  return (Array.isArray(d) ? d : d?.CarParks || []).map((p) => ({
    id: p.CarParkID,
    nameZh: zh(p.CarParkName),
    nameEn: en(p.CarParkName),
    lat: Number(p.CarParkPosition?.PositionLat) || null,
    lng: Number(p.CarParkPosition?.PositionLon) || null,
    address: p.Address || '',
  })).filter((p) => p.lat);
}

/** 路外停車場剩餘車位（人潮參考） */
export async function getParking(env, fetchImpl = fetch) {
  if (!hasTdx(env)) return [];
  const parks = await staticData(env, 'tpe-carparks', fetchImpl);
  const { val: avail } = await live('tpe-parking', 300, 1800, async () => {
    const d = await tdxGet(env, '/v1/Parking/OffStreet/ParkingAvailability/City/Taipei', fetchImpl);
    const list = Array.isArray(d) ? d : d?.ParkingAvailabilities || [];
    const m = {};
    for (const a of list) m[a.CarParkID] = { total: Number(a.TotalSpaces ?? a.NumberOfSpaces ?? 0), free: Number(a.AvailableSpaces ?? -1), at: a.DataCollectTime || a.UpdateTime || null };
    return m;
  });
  return parks.map((p) => ({ ...p, ...(avail[p.id] || { total: 0, free: -1, at: null }) })).filter((p) => p.free >= 0 && p.total > 0);
}

/** 桃園／松山機場航班（TDX FIDS） */
export async function findFlight(env, flightNo, fetchImpl = fetch) {
  const code = String(flightNo || '').toUpperCase().replace(/\s+/g, '');
  if (!/^[A-Z0-9]{2}\d{1,4}[A-Z]?$/.test(code)) return null;
  if (!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET)) return null;
  for (const airport of ['TPE', 'TSA']) {
    const { val: list } = await live(`fids:${airport}`, 300, 1800, async () => {
      const d = await tdxGet(env, `/v2/Air/FIDS/Airport/Departure/${airport}`, fetchImpl);
      return Array.isArray(d) ? d : d?.FIDSDeparture || [];
    });
    const hit = list.find((f) => `${f.AirlineID || ''}${f.FlightNumber || ''}`.toUpperCase() === code || String(f.FlightNumber || '').toUpperCase() === code);
    if (hit) {
      return {
        airport,
        flight: code,
        airlineId: hit.AirlineID || '',
        destination: hit.ArrivalAirportID || '',
        terminal: hit.Terminal || null,
        gate: hit.Gate || null,
        scheduled: hit.ScheduleDepartureTime || null,
        estimated: hit.EstimatedDepartureTime || hit.ActualDepartureTime || null,
        remark: hit.DepartureRemark || '',
      };
    }
  }
  return null;
}
