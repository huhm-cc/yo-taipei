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

/** 公車預估到站 */
export async function getBusEta(env, route, fetchImpl = fetch) {
  const r = String(route || '').trim().slice(0, 20);
  if (!r) return { route: r, items: [], source: 'none', updatedAt: Date.now(), messageZh: '請輸入路線號碼', messageEn: 'Enter a route number' };
  if (!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET)) {
    return { route: r, items: [], source: 'static', updatedAt: Date.now(), messageZh: '目前無法取得公車到站資訊', messageEn: 'Bus arrivals unavailable' };
  }
  return cached(`bus:${r}`, 20_000, async () => {
    const data = await tdxGet(env, `/v2/Bus/EstimatedTimeOfArrival/City/Taipei/${encodeURIComponent(r)}`, fetchImpl);
    const rows = (Array.isArray(data) ? data : []).filter((x) => zh(x.RouteName) === r || !r);
    const items = rows.map((x) => {
      const st = Number(x.StopStatus ?? 0);
      const eta = Number.isFinite(Number(x.EstimateTime)) ? Number(x.EstimateTime) : null;
      return {
        stopZh: zh(x.StopName),
        stopEn: en(x.StopName),
        direction: Number(x.Direction ?? 0),
        sequence: Number(x.StopSequence ?? 0),
        etaSec: eta,
        statusZh: BUS_STATUS[st]?.[0] ?? '',
        statusEn: BUS_STATUS[st]?.[1] ?? '',
        plate: x.PlateNumb && x.PlateNumb !== '-1' ? x.PlateNumb : null,
      };
    }).sort((a, b) => a.direction - b.direction || a.sequence - b.sequence || a.stopZh.localeCompare(b.stopZh));
    return { route: r, items, source: 'tdx', updatedAt: Date.now(), messageZh: items.length ? null : '查無此路線或目前沒有資料', messageEn: items.length ? null : 'Route not found or no data' };
  });
}

/** YouBike 2.0 即時車位（台北市開放資料，免金鑰） */
export async function getYouBike(env, { districtZh, q, lat, lng } = {}, fetchImpl = fetch) {
  const all = await cached('youbike', 60_000, async () => {
    const resp = await fetchImpl(env.YOUBIKE_URL || YOUBIKE_URL, { headers: { accept: 'application/json' }, signal: AbortSignal.timeout(15_000) });
    if (!resp.ok) throw new Error(`YouBike HTTP ${resp.status}`);
    const data = await resp.json();
    const list = Array.isArray(data) ? data : data.retVal ? Object.values(data.retVal) : [];
    return list.map((s) => ({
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
    }));
  });
  let items = all;
  if (districtZh) items = items.filter((s) => s.districtZh === districtZh);
  if (q) {
    const k = String(q).toLowerCase();
    items = items.filter((s) => s.nameZh.includes(q) || s.nameEn.toLowerCase().includes(k) || s.addressZh.includes(q));
  }
  if (Number.isFinite(lat) && lat) {
    items = items.map((s) => ({ ...s, distanceM: distM(lat, lng, s.lat, s.lng) })).sort((a, b) => a.distanceM - b.distanceM).slice(0, 30);
  }
  return { items: items.slice(0, 300), source: 'taipei-opendata', updatedAt: Date.now() };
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
    return [...byName.values()];
  });
}

/** 各線車站順序（下車提醒、到站倒數用） */
export async function getLines(env, fetchImpl = fetch) {
  if (!(env.TDX_CLIENT_ID && env.TDX_CLIENT_SECRET)) return { lines: METRO_LINES.map((l) => ({ ...l, stations: [] })) };
  const data = await edgeCached('trtc-station-of-line-v1', 86400, async () => tdxGet(env, '/v2/Rail/Metro/StationOfLine/TRTC', fetchImpl));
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
