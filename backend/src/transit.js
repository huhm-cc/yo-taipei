// 即時大眾運輸：台北捷運、台北市公車（TDX）、YouBike 2.0（台北市資料大平臺，免金鑰）
const TDX_TOKEN_URL = 'https://tdx.transportdata.tw/auth/realms/TDXConnect/protocol/openid-connect/token';
const TDX_API = 'https://tdx.transportdata.tw/api/basic';
const YOUBIKE_URL = 'https://tcgbusfs.blob.core.windows.net/dotapp/youbike/v2/youbike_immediate.json';

export const METRO_LINES = [
  { id: 'BR', nameZh: '文湖線', nameEn: 'Wenhu Line', color: '#B5822F' },
  { id: 'R', nameZh: '淡水信義線', nameEn: 'Tamsui-Xinyi Line', color: '#D8262F' },
  { id: 'G', nameZh: '松山新店線', nameEn: 'Songshan-Xindian Line', color: '#12895A' },
  { id: 'O', nameZh: '中和新蘆線', nameEn: 'Zhonghe-Xinlu Line', color: '#F5A623' },
  { id: 'BL', nameZh: '板南線', nameEn: 'Bannan Line', color: '#1F6FC2' },
  { id: 'Y', nameZh: '環狀線', nameEn: 'Circular Line', color: '#E8C516' },
];

// isolate 層級的小型快取
const memo = new Map();
async function cached(key, ttlMs, fn) {
  const hit = memo.get(key);
  const t = Date.now();
  if (hit && hit.exp > t) return hit.val;
  const val = await fn();
  memo.set(key, { val, exp: t + ttlMs });
  if (memo.size > 200) memo.delete(memo.keys().next().value);
  return val;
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

async function tdxGet(env, path, fetchImpl) {
  const token = await getTdxToken(env, fetchImpl);
  if (!token) return null;
  const sep = path.includes('?') ? '&' : '?';
  const resp = await fetchImpl(`${TDX_API}${path}${sep}%24format=JSON`, {
    headers: { authorization: `Bearer ${token}`, accept: 'application/json', 'accept-encoding': 'gzip' },
    signal: AbortSignal.timeout(12_000),
  });
  if (!resp.ok) throw new Error(`TDX HTTP ${resp.status}`);
  return resp.json();
}

const zh = (o) => (o && typeof o === 'object' ? o.Zh_tw || o.Zh || '' : o || '');
const en = (o) => (o && typeof o === 'object' ? o.En || '' : '');

/** 捷運路線狀態＋列車即時看板 */
export async function getMetro(env, fetchImpl = fetch) {
  const hasKey = !!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET);
  const lines = METRO_LINES.map((l) => ({ ...l, status: hasKey ? 'normal' : 'unknown', messageZh: hasKey ? '營運正常' : '目前無法取得營運狀態', messageEn: hasKey ? 'Normal service' : 'Status unavailable' }));
  if (!hasKey) {
    return { lines, board: [], source: 'static', updatedAt: Date.now(), messageZh: '目前無法取得即時列車資訊', messageEn: 'Live trains unavailable' };
  }
  return cached('metro', 30_000, async () => {
    let messageZh = null; let messageEn = null;
    try {
      const alerts = await tdxGet(env, '/v2/Rail/Metro/Alert/TRTC', fetchImpl);
      const list = Array.isArray(alerts) ? alerts : alerts?.Alerts || [];
      for (const a of list) {
        const status = Number(a.Status ?? a.AlertStatus ?? 1);
        if (status === 1 && !a.Title) continue; // 1 = 正常
        const lineIds = (a.Scope?.Lines || a.Scope?.LineSections || []).map((x) => x.LineID).filter(Boolean);
        for (const l of lines) {
          if (!lineIds.length || lineIds.includes(l.id)) {
            if (status !== 1) {
              l.status = 'alert';
              l.messageZh = (a.Title || a.Description || '營運異常').slice(0, 80);
              l.messageEn = 'Service alert — see details';
            }
          }
        }
      }
    } catch (e) {
      // 取不到營運通報：不要假裝「營運正常」，改成「未知」
      messageZh = '營運狀態暫時無法取得';
      messageEn = 'Service status temporarily unavailable';
      for (const l of lines) { l.status = 'unknown'; l.messageZh = '目前無法取得營運狀態'; l.messageEn = 'Status unavailable'; }
    }
    let board = [];
    try {
      const live = await tdxGet(env, '/v2/Rail/Metro/LiveBoard/TRTC', fetchImpl);
      board = (Array.isArray(live) ? live : []).slice(0, 400).map((x) => ({
        lineId: x.LineID || '',
        stationId: x.StationID || '',
        stationZh: zh(x.StationName),
        stationEn: en(x.StationName),
        destinationZh: zh(x.DestinationStationName) || zh(x.TripHeadSign),
        destinationEn: en(x.DestinationStationName) || en(x.TripHeadSign),
        etaMin: Number.isFinite(Number(x.EstimateTime)) ? Number(x.EstimateTime) : null,
        updatedAt: x.UpdateTime || x.SrcUpdateTime || null,
      }));
    } catch (e) {
      messageZh = messageZh || `列車到站資訊暫時無法取得（${e.message}）`;
      messageEn = messageEn || 'Live train board temporarily unavailable';
    }
    return { lines, board, source: 'tdx', updatedAt: Date.now(), messageZh, messageEn };
  });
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

/** 路線的站序（到站資料本身沒有順序）：{ "方向|站牌UID": 順序 } 與每個方向的站名列表 */
async function stopOrder(env, city, route, fetchImpl) {
  return edgeCached(`bus-stops-v1:${city}:${route}`, 86400, async () => {
    const d = await tdxGet(env, `/v2/Bus/DisplayStopOfRoute/City/${city}/${encodeURIComponent(route)}`, fetchImpl);
    const seq = {};
    const ends = {};
    for (const r of (Array.isArray(d) ? d : []).filter((x) => zh(x.RouteName) === route)) {
      const dir = Number(r.Direction ?? 0);
      const stops = (r.Stops || []).slice().sort((p, q) => p.StopSequence - q.StopSequence);
      for (const st of stops) {
        seq[`${dir}|${st.StopUID}`] ??= st.StopSequence;
        seq[`${dir}|${zh(st.StopName)}`] ??= st.StopSequence;
      }
      const last = stops[stops.length - 1];
      if (last) ends[dir] ??= { zh: zh(last.StopName), en: en(last.StopName) };
    }
    if (!Object.keys(seq).length) throw new Error('empty');
    return { seq, ends };
  });
}

/** 公車預估到站：先查台北市，再查新北市 */
export async function getBusEta(env, route, fetchImpl = fetch) {
  const r = String(route || '').trim().slice(0, 20);
  if (!r) return { route: r, items: [], source: 'none', updatedAt: Date.now(), messageZh: '請輸入路線號碼', messageEn: 'Enter a route number' };
  if (!hasTdx(env)) {
    return { route: r, items: [], source: 'static', updatedAt: Date.now(), messageZh: '目前無法取得公車到站資訊', messageEn: 'Bus arrivals unavailable' };
  }
  return cached(`bus:${r}`, 20_000, async () => {
    let similar = [];
    for (const [city, cityZh, cityEn] of BUS_CITIES) {
      const data = await tdxGet(env, `/v2/Bus/EstimatedTimeOfArrival/City/${city}/${encodeURIComponent(r)}`, fetchImpl);
      const all = Array.isArray(data) ? data : [];
      const rows = all.filter((x) => zh(x.RouteName) === r);
      if (!rows.length) { similar = similar.concat(all.map((x) => zh(x.RouteName))); continue; }
      const order = await stopOrder(env, city, r, fetchImpl).catch(() => null);
      const seen = new Set();
      const items = rows.map((x) => {
        const direction = Number(x.Direction ?? 0);
        const name = zh(x.StopName);
        return {
          stopZh: name,
          stopEn: en(x.StopName),
          direction,
          sequence: Number(x.StopSequence) || order?.seq[`${direction}|${x.StopUID}`] || order?.seq[`${direction}|${name}`] || 999,
          ...mapEta(x),
        };
      })
        // 同一站有好幾班車（或好幾條副線）時留最快到的那一班
        .sort((a, b) => a.direction - b.direction || a.sequence - b.sequence || (a.etaSec ?? 1e9) - (b.etaSec ?? 1e9))
        .filter((x) => { const k = `${x.direction}|${x.sequence}|${x.stopZh}`; if (seen.has(k)) return false; seen.add(k); return true; });
      return { route: r, cityZh, cityEn, headsigns: order ? Object.entries(order.ends).map(([d, n]) => ({ direction: Number(d), zh: n.zh, en: n.en })) : [], items, similar: [], source: 'tdx', updatedAt: Date.now(), messageZh: null, messageEn: null };
    }
    similar = [...new Set(similar)].filter(Boolean).slice(0, 12);
    return {
      route: r, items: [], similar, headsigns: [], source: 'tdx', updatedAt: Date.now(),
      messageZh: similar.length ? `沒有「${r}」這條路線，你要找的是不是：` : '查無此路線或目前沒有資料',
      messageEn: similar.length ? `No route "${r}". Did you mean:` : 'Route not found or no data',
    };
  });
}

const TDX_ADV = 'https://tdx.transportdata.tw/api/advanced';
async function tdxAdvanced(env, path, fetchImpl) {
  const token = await getTdxToken(env, fetchImpl);
  const resp = await fetchImpl(`${TDX_ADV}${path}`, { headers: { authorization: `Bearer ${token}`, accept: 'application/json', 'accept-encoding': 'gzip' }, signal: AbortSignal.timeout(12_000) });
  if (!resp.ok) throw new Error(`TDX HTTP ${resp.status}`);
  return resp.json();
}

/** 各路線的起訖站（顯示「往○○」） */
async function routeEnds(env, city, fetchImpl) {
  return edgeCached(`bus-routes-v1:${city}`, 86400, async () => {
    const d = await tdxGet(env, `/v2/Bus/Route/City/${city}?%24select=RouteUID%2CDepartureStopNameZh%2CDestinationStopNameZh%2CDepartureStopNameEn%2CDestinationStopNameEn`, fetchImpl);
    const out = {};
    for (const r of Array.isArray(d) ? d : []) out[r.RouteUID] = [r.DestinationStopNameZh || '', r.DepartureStopNameZh || '', r.DestinationStopNameEn || '', r.DepartureStopNameEn || ''];
    if (!Object.keys(out).length) throw new Error('empty');
    return out;
  });
}

/** 附近站牌：350 公尺內每個站牌、每條路線還有幾分鐘到 */
export async function getBusNear(env, lat, lng, fetchImpl = fetch) {
  const t = Date.now();
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return { stops: [], source: 'none', updatedAt: t, messageZh: '需要目前位置', messageEn: 'Location needed' };
  if (!hasTdx(env)) return { stops: [], source: 'static', updatedAt: t, messageZh: '目前無法取得公車到站資訊', messageEn: 'Bus arrivals unavailable' };
  const la = lat.toFixed(3); const ln = lng.toFixed(3); // 約 100 公尺共用一份
  return cached(`busnear:${la},${ln}`, 25_000, async () => {
    const near = `nearby(${la}%2C${ln}%2C350)`;
    const stations = await edgeCached(`bus-station-v1:${la},${ln}`, 86400, async () => {
      const d = await tdxAdvanced(env, `/v2/Bus/Station/NearBy?%24spatialFilter=${near}&%24format=JSON`, fetchImpl);
      return (Array.isArray(d) ? d : []).map((s) => ({
        name: zh(s.StationName), nameEn: en(s.StationName), lat: Number(s.StationPosition?.PositionLat), lng: Number(s.StationPosition?.PositionLon), uids: (s.Stops || []).map((x) => x.StopUID),
      }));
    });
    const etas = await tdxAdvanced(env, `/v2/Bus/EstimatedTimeOfArrival/NearBy?%24spatialFilter=${near}&%24format=JSON`, fetchImpl);
    const ends = Object.assign({}, ...(await Promise.all(BUS_CITIES.map(([c]) => routeEnds(env, c, fetchImpl).catch(() => ({}))))));
    const byStop = new Map();
    for (const x of Array.isArray(etas) ? etas : []) byStop.set(x.StopUID, [...(byStop.get(x.StopUID) || []), x]);
    // 同名站牌（馬路兩側、好幾支）合成一個
    const groups = new Map();
    for (const s of stations) {
      const g = groups.get(s.name) || { name: s.name, nameEn: s.nameEn, lat: s.lat, lng: s.lng, distanceM: 1e9, rows: new Map() };
      const d = distM(lat, lng, s.lat, s.lng);
      if (d < g.distanceM) { g.distanceM = d; g.lat = s.lat; g.lng = s.lng; }
      for (const uid of s.uids) {
        for (const x of byStop.get(uid) || []) {
          const dir = Number(x.Direction ?? 0);
          const e = ends[x.RouteUID];
          const row = { route: zh(x.RouteName), direction: dir, toZh: e ? e[dir === 1 ? 1 : 0] : '', toEn: e ? e[dir === 1 ? 3 : 2] : '', ...mapEta(x) };
          const k = `${row.route}|${dir}`;
          const old = g.rows.get(k);
          if (!old || (row.etaSec ?? 1e9) < (old.etaSec ?? 1e9)) g.rows.set(k, row);
        }
      }
      groups.set(s.name, g);
    }
    const stops = [...groups.values()].filter((g) => g.rows.size).sort((a, b) => a.distanceM - b.distanceM).slice(0, 12)
      .map(({ rows, ...g }) => ({ ...g, routes: [...rows.values()].sort((a, b) => (a.etaSec ?? 1e9) - (b.etaSec ?? 1e9) || a.route.localeCompare(b.route, 'zh-Hant', { numeric: true })).slice(0, 30) }));
    return { stops, source: 'tdx', updatedAt: Date.now(), messageZh: stops.length ? null : '350 公尺內沒有公車站牌', messageEn: stops.length ? null : 'No bus stops within 350 m' };
  });
}

/** YouBike 2.0 即時車位：台北市開放資料＋新北市（TDX） */
async function youbikeTaipei(env, fetchImpl) {
  return cached('youbike', 60_000, async () => {
    const resp = await fetchImpl(env.YOUBIKE_URL || YOUBIKE_URL, { headers: { accept: 'application/json' }, signal: AbortSignal.timeout(15_000) });
    if (!resp.ok) throw new Error(`YouBike HTTP ${resp.status}`);
    const data = await resp.json();
    const list = Array.isArray(data) ? data : data.retVal ? Object.values(data.retVal) : [];
    return {
      at: Date.now(),
      list: list.map((s) => ({
        id: String(s.sno ?? ''),
        nameZh: String(s.sna ?? '').replace(/^YouBike2\.0_/, ''),
        nameEn: String(s.snaen ?? '').replace(/^YouBike2\.0_/, ''),
        districtZh: s.sarea ?? '',
        addressZh: s.ar ?? '',
        total: Number(s.total ?? s.tot ?? s.Quantity ?? 0),
        rent: Number(s.available_rent_bikes ?? s.sbi ?? 0),
        ret: Number(s.available_return_bikes ?? s.bemp ?? 0),
        lat: Number(s.latitude ?? s.lat ?? 0),
        lng: Number(s.longitude ?? s.lng ?? 0),
        active: String(s.act ?? '1') === '1',
        updatedAt: s.mday || s.updateTime || s.srcUpdateTime || null,
      })),
    };
  });
}

async function youbikeNewTaipei(env, fetchImpl) {
  if (!hasTdx(env)) return { at: Date.now(), list: [] };
  return cached('youbike-ntpc', 60_000, async () => {
    const stations = await edgeCached('youbike-ntpc-st-v1', 86400, async () => {
      const d = await tdxGet(env, '/v2/Bike/Station/City/NewTaipei', fetchImpl);
      const list = (Array.isArray(d) ? d : []).map((s) => {
        const addr = zh(s.StationAddress);
        const area = /^(.{1,3}區)/.exec(addr)?.[1] || '';
        return {
          id: s.StationUID, nameZh: zh(s.StationName).replace(/^YouBike2\.0_/, ''), nameEn: en(s.StationName).replace(/^YouBike2\.0_/, ''), districtZh: area,
          addressZh: addr ? `新北市${addr}` : '', total: Number(s.BikesCapacity) || 0, lat: Number(s.StationPosition?.PositionLat), lng: Number(s.StationPosition?.PositionLon),
        };
      }).filter((s) => Number.isFinite(s.lat));
      if (!list.length) throw new Error('empty');
      return list;
    });
    const av = await tdxGet(env, '/v2/Bike/Availability/City/NewTaipei', fetchImpl);
    const m = new Map((Array.isArray(av) ? av : []).map((x) => [x.StationUID, x]));
    return {
      at: Date.now(),
      list: stations.filter((s) => m.has(s.id)).map((s) => {
        const x = m.get(s.id);
        return { ...s, rent: Number(x.AvailableRentBikes) || 0, ret: Number(x.AvailableReturnBikes) || 0, active: Number(x.ServiceStatus ?? 1) === 1, updatedAt: x.SrcUpdateTime || x.UpdateTime || null };
      }),
    };
  });
}

export async function getYouBike(env, { districtZh, q, lat, lng } = {}, fetchImpl = fetch) {
  const [tp, nt] = await Promise.allSettled([youbikeTaipei(env, fetchImpl), youbikeNewTaipei(env, fetchImpl)]);
  if (tp.status === 'rejected' && (nt.status === 'rejected' || !nt.value.list.length)) throw tp.reason;
  const parts = [tp, nt].filter((x) => x.status === 'fulfilled').map((x) => x.value).filter((x) => x.list.length);
  let items = parts.flatMap((x) => x.list);
  if (districtZh) items = items.filter((s) => s.districtZh === districtZh);
  if (q) {
    const k = String(q).toLowerCase();
    items = items.filter((s) => s.nameZh.includes(q) || s.nameEn.toLowerCase().includes(k) || s.addressZh.includes(q));
  }
  if (Number.isFinite(lat) && lat) {
    items = items.map((s) => ({ ...s, distanceM: distM(lat, lng, s.lat, s.lng) })).sort((a, b) => a.distanceM - b.distanceM).slice(0, 30);
  }
  // 資料真正抓回來的時間（不是這次請求的時間）
  return { items: items.slice(0, 300), source: 'taipei-opendata', updatedAt: Math.min(...parts.map((x) => x.at)) };
}

/** 捷運站的首末班車 */
export async function getFirstLast(env, stationName, fetchImpl = fetch) {
  const name = String(stationName || '').trim();
  if (!name || !hasTdx(env)) return { station: name, items: [] };
  const all = await edgeCached('trtc-firstlast-v1', 86400, async () => {
    const d = await tdxGet(env, '/v2/Rail/Metro/FirstLastTimetable/TRTC', fetchImpl);
    const list = (Array.isArray(d) ? d : []).map((x) => ({
      s: zh(x.StationName), line: x.LineID || lineOf(x.StationID) || '', toZh: zh(x.TripHeadSign) || zh(x.DestinationStationName) || zh(x.DestinationStaionName), toEn: en(x.DestinationStationName) || en(x.DestinationStaionName) || '',
      first: String(x.FirstTrainTime || '').slice(0, 5), last: String(x.LastTrainTime || '').slice(0, 5),
      days: ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'].map((k) => (x.ServiceDay?.[k] ?? 1 ? 1 : 0)).join(''),
    }));
    if (!list.length) throw new Error('empty');
    return list;
  });
  const dow = new Date(Date.now() + 8 * 3600_000).getUTCDay();
  const seen = new Set();
  const items = all.filter((x) => x.s === name && x.days[dow] === '1').map(({ s, days, ...x }) => ({ ...x, toZh: x.toZh.replace(/^往/, '').replace(/站$/, '') }))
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

/** 台北捷運車站（含座標與所屬路線） */
export async function getStations(env, fetchImpl = fetch) {
  if (!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET)) return [];
  return edgeCached('trtc-stations-v2', 86400, async () => {
    const data = await tdxGet(env, '/v2/Rail/Metro/Station/TRTC', fetchImpl);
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
    if (!byName.size) throw new Error('TDX 車站資料是空的'); // 空的不要快取一整天
    return [...byName.values()];
  });
}

/** 各線車站順序（下車提醒、到站倒數用） */
export async function getLines(env, fetchImpl = fetch) {
  if (!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET)) return { lines: METRO_LINES.map((l) => ({ ...l, stations: [] })) };
  const data = await edgeCached('trtc-station-of-line-v1', 86400, async () => {
    const d = await tdxGet(env, '/v2/Rail/Metro/StationOfLine/TRTC', fetchImpl);
    if (!Array.isArray(d) || !d.length) throw new Error('TDX 路線資料是空的');
    return d;
  });
  const stations = await getStations(env, fetchImpl).catch(() => []);
  const pos = new Map();
  for (const s of stations) for (const id of s.ids) pos.set(id, s);
  const lines = METRO_LINES.map((l) => {
    const rows = (Array.isArray(data) ? data : []).filter((x) => x.LineID === l.id);
    // 有些線有多段（例如支線），取最長的一段為主線，其他接在後面
    const seen = new Set();
    const list = [];
    for (const r of rows.sort((a, b) => (b.Stations?.length || 0) - (a.Stations?.length || 0))) {
      for (const st of (r.Stations || []).slice().sort((a, b) => a.Sequence - b.Sequence)) {
        if (seen.has(st.StationID)) continue;
        seen.add(st.StationID);
        const p = pos.get(st.StationID);
        list.push({ id: st.StationID, nameZh: zh(st.StationName), nameEn: en(st.StationName), lat: p?.lat ?? null, lng: p?.lng ?? null });
      }
    }
    return { ...l, stations: list };
  }).sort((a, b) => LINE_ORDER.indexOf(a.id) - LINE_ORDER.indexOf(b.id));
  return { lines };
}

/** 單一車站的列車到站倒數 */
export async function getStationBoard(env, stationName, fetchImpl = fetch) {
  const all = await getMetro(env, fetchImpl);
  const name = String(stationName || '').trim();
  const board = (all.board || []).filter((b) => b.stationZh === name || b.stationEn.toLowerCase() === name.toLowerCase());
  return { station: name, board, lines: all.lines, updatedAt: all.updatedAt || Date.now() };
}

/** 捷運出入口無障礙電梯（TDX StationExit） */
export async function getElevators(env, fetchImpl = fetch) {
  if (!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET)) return [];
  return edgeCached('trtc-elevators-v1', 86400, async () => {
    const data = await tdxGet(env, '/v2/Rail/Metro/StationExit/TRTC', fetchImpl);
    return (Array.isArray(data) ? data : []).filter((x) => x.Elevator === true || x.Elevator === 1).map((x) => ({
      id: `${x.StationID}-${x.ExitID}`,
      nameZh: `${zh(x.StationName)}站 ${x.ExitName ? zh(x.ExitName) : x.ExitID}`.replace(/站站/, '站'),
      nameEn: `${en(x.StationName)} Stn ${x.ExitName ? en(x.ExitName) || x.ExitID : x.ExitID}`,
      address: x.LocationDescription || '',
      lat: Number(x.ExitPosition?.PositionLat) || null,
      lng: Number(x.ExitPosition?.PositionLon) || null,
    })).filter((x) => x.lat);
  });
}

/** 路外停車場剩餘車位（人潮參考） */
export async function getParking(env, fetchImpl = fetch) {
  if (!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET)) return [];
  const parks = await edgeCached('tpe-carparks-v1', 86400, async () => {
    const d = await tdxGet(env, '/v1/Parking/OffStreet/CarPark/City/Taipei', fetchImpl);
    const list = Array.isArray(d) ? d : d?.CarParks || [];
    return list.map((p) => ({
      id: p.CarParkID,
      nameZh: zh(p.CarParkName),
      nameEn: en(p.CarParkName),
      lat: Number(p.CarParkPosition?.PositionLat) || null,
      lng: Number(p.CarParkPosition?.PositionLon) || null,
      address: p.Address || '',
    })).filter((p) => p.lat);
  });
  const avail = await cached('tpe-parking-avail', 120_000, async () => {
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
    const list = await cached(`fids:${airport}`, 120_000, async () => {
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
