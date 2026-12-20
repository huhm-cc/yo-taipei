// 台北捷運公司資料（經歐噴 OpenFun 轉成 REST/JSON）：全線到站、車廂擁擠度、遺失物
// 需要 OPENFUN_TOKEN（https://data.openfun.tw/user 免費申請）。來源標示：CC-BY 歐噴資料庫, Metro.Taipei
import { bad, HttpError } from './util.js';

const BASES = ['https://metro-taipei.api.openfun.app', 'https://metro-taipei.api.openfun.dev'];
const memo = new Map();

async function openfun(env, path, ttlMs) {
  if (!env.OPENFUN_TOKEN) {
    throw new HttpError(503, '尚未設定台北捷運即時資料', 'openfun_missing');
  }
  const hit = memo.get(path);
  if (hit && hit.exp > Date.now()) return hit.val;
  let res = null;
  const statuses = [];
  for (const base of BASES) {
    try {
      res = await (env.__fetch || fetch)(base + path, { headers: { Authorization: `Bearer ${String(env.OPENFUN_TOKEN).trim()}`, Accept: 'application/json', 'User-Agent': 'yotaipei (yotp.huhm.cc)' } });
      statuses.push(res.status);
      if (res.ok) break;
    } catch (e) {
      statuses.push('err');
      res = null;
    }
  }
  if (!res || !res.ok) {
    // 用 503（Cloudflare 會把 502 換成自己的錯誤頁）
    throw new HttpError(503, `台北捷運資料暫時無法取得（${statuses.join('/')}）`, 'upstream');
  }
  const val = await res.json();
  memo.set(path, { val, exp: Date.now() + ttlMs });
  return val;
}

/** 回應裡第一個物件陣列（上游包裝格式可能是 {data:[...]}、{result:{items:[...]}} 等） */
export function firstArray(v, depth = 0) {
  if (Array.isArray(v)) {
    if (v.length && v.every((x) => x && typeof x === 'object' && !Array.isArray(x))) return v;
    for (const x of v) { const a = firstArray(x, depth + 1); if (a) return a; }
    return v.length === 0 ? v : null;
  }
  if (v && typeof v === 'object' && depth < 5) {
    for (const k of Object.keys(v)) { const a = firstArray(v[k], depth + 1); if (a) return a; }
  }
  return null;
}

const norm = (k) => String(k).toLowerCase().replace(/[^a-z0-9]/g, '');
export function pick(obj, ...names) {
  const want = names.map(norm);
  for (const [k, v] of Object.entries(obj || {})) if (want.includes(norm(k)) && v != null && v !== '') return v;
  return null;
}

/** "02:30" / "2分30秒" / "列車進站" / 150 → 秒數；null = 無法判斷 */
export function countdownSeconds(v) {
  if (v == null) return null;
  if (typeof v === 'number') return v;
  const s = String(v).trim();
  if (/進站|到站|arriv/i.test(s)) return 0;
  let m = s.match(/^(\d{1,2}):(\d{2})(?::(\d{2}))?$/);
  if (m) return m[3] != null ? Number(m[1]) * 3600 + Number(m[2]) * 60 + Number(m[3]) : Number(m[1]) * 60 + Number(m[2]);
  m = s.match(/(\d+)\s*分(?:\s*(\d+)\s*秒)?/);
  if (m) return Number(m[1]) * 60 + Number(m[2] || 0);
  if (/^\d+$/.test(s)) return Number(s);
  return null;
}

export function mapArrival(r) {
  const cd = pick(r, 'CountDown', 'countdown', 'count_down', 'ArrivalTime', 'arrival');
  return {
    station: String(pick(r, 'StationName', 'station_name', 'Station', 'StationNameZh', 'stationName') ?? ''),
    stationId: pick(r, 'StationID', 'station_id', 'StationCode', 'sid'),
    destination: String(pick(r, 'DestinationName', 'destination_name', 'Destination', 'EndStation', 'to') ?? ''),
    countdown: cd == null ? '' : String(cd),
    seconds: countdownSeconds(cd),
    updatedAt: pick(r, 'NowDateTime', 'now_date_time', 'UpdateTime', 'update_time', 'time'),
  };
}

export function mapCrowd(r) {
  const cars = [];
  const arr = pick(r, 'Cars', 'car_weights', 'weights', 'CarWeights');
  if (Array.isArray(arr)) arr.forEach((x) => cars.push(Number(typeof x === 'object' ? pick(x, 'weight', 'level', 'value', 'Car') : x)));
  else {
    Object.entries(r).filter(([k]) => /^car_?\d+$/i.test(k)).sort((a, b) => Number(a[0].replace(/\D/g, '')) - Number(b[0].replace(/\D/g, '')))
      .forEach(([, v]) => cars.push(Number(v)));
  }
  return {
    train: String(pick(r, 'TrainNumber', 'train_number', 'TrainNo', 'CID', 'car_id', 'TrainID') ?? ''),
    station: String(pick(r, 'StationName', 'station_name', 'Station', 'StationID', 'station_id') ?? ''),
    direction: String(pick(r, 'Direction', 'direction', 'DestinationName', 'destination') ?? ''),
    cars: cars.filter((n) => Number.isFinite(n)),
    updatedAt: pick(r, 'UpdateTime', 'update_time', 'NowDateTime', 'time'),
  };
}

const CROWD_LINES = { bannan: 'bannan', wenhu: 'wenhu', heavy: 'heavy' };

/** 只回傳上游欄位名稱（不含資料值），方便確認格式 */
function shape(raw) {
  const arr = firstArray(raw) || [];
  return { topKeys: raw && typeof raw === 'object' && !Array.isArray(raw) ? Object.keys(raw) : ['(array)'], count: arr.length, itemKeys: arr[0] ? Object.keys(arr[0]) : [] };
}

export async function arrivals({ env, url }) {
  if (url.searchParams.get('shape') === '1') return shape(await openfun(env, '/trains/arrival', 15_000));
  const q = (url.searchParams.get('station') || '').trim().replace(/站$/, '');
  const raw = await openfun(env, '/trains/arrival', 15_000);
  let items = (firstArray(raw) || []).map(mapArrival).filter((a) => a.station);
  if (q) items = items.filter((a) => a.station.replace(/站$/, '') === q || String(a.stationId || '').toUpperCase() === q.toUpperCase() || a.station.includes(q));
  items.sort((a, b) => (a.seconds ?? 1e9) - (b.seconds ?? 1e9));
  return { source: 'Metro.Taipei／歐噴資料庫', items: items.slice(0, q ? 30 : 400) };
}

export async function crowding({ env, url }) {
  const line = CROWD_LINES[url.searchParams.get('line') || 'bannan'];
  if (!line) throw bad('路線只支援 bannan、wenhu、heavy');
  const raw = await openfun(env, `/car-weight/${line}`, 30_000);
  if (url.searchParams.get('shape') === '1') return shape(raw);
  return { source: 'Metro.Taipei／歐噴資料庫', line, items: (firstArray(raw) || []).map(mapCrowd).filter((c) => c.cars.length) };
}

export async function lostItems({ env, url }) {
  const q = (url.searchParams.get('q') || '').trim();
  const raw = await openfun(env, '/lost-items', 600_000);
  if (url.searchParams.get('shape') === '1') return shape(raw);
  let items = (firstArray(raw) || []).map((r) => ({
    name: String(pick(r, 'ItemName', 'item_name', 'Name', 'Item', 'name') ?? ''),
    station: String(pick(r, 'StationName', 'station_name', 'Location', 'Place', 'location') ?? ''),
    date: String(pick(r, 'Date', 'LostDate', 'lost_date', 'FoundDate', 'date', 'ReceiveDate') ?? ''),
    note: String(pick(r, 'Description', 'Remark', 'note', 'Feature') ?? ''),
  })).filter((x) => x.name);
  if (q) items = items.filter((x) => `${x.name} ${x.station} ${x.note}`.includes(q));
  return { source: 'Metro.Taipei／歐噴資料庫', items: items.slice(0, 100) };
}
