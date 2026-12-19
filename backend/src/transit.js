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
async function getTdxToken(env, fetchImpl) {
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
  const lines = METRO_LINES.map((l) => ({ ...l, status: hasKey ? 'normal' : 'unknown', messageZh: hasKey ? '營運正常' : '尚未設定 TDX 金鑰，無法取得即時營運狀態', messageEn: hasKey ? 'Normal service' : 'TDX key not configured — live status unavailable' }));
  if (!hasKey) {
    return { lines, board: [], source: 'static', updatedAt: Date.now(), messageZh: '在 Cloudflare 設定 TDX_CLIENT_ID / TDX_CLIENT_SECRET 後即可顯示即時列車資訊。', messageEn: 'Set TDX_CLIENT_ID / TDX_CLIENT_SECRET on Cloudflare to enable live trains.' };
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
      messageZh = `營運狀態暫時無法取得（${e.message}）`;
      messageEn = 'Service status temporarily unavailable';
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
    return { route: r, items: [], source: 'static', updatedAt: Date.now(), messageZh: '尚未設定 TDX 金鑰，無法查詢公車即時到站。', messageEn: 'TDX key not configured — live bus ETA unavailable.' };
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
export async function getYouBike(env, { districtZh, q } = {}, fetchImpl = fetch) {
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
  return { items: items.slice(0, 300), source: 'taipei-opendata', updatedAt: Date.now() };
}
