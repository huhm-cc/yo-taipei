// 生活設施一鍵找：公廁、飲水機、哺集乳室、無障礙電梯、派出所、藥局、醫院、置物櫃
// 資料來源：臺北市資料大平臺（data.taipei）、TDX、店家資料庫；結果以 Cache API 快取 12 小時
import { bad, DISTRICT_BY_ZH } from './util.js';
import { edgeCached, getElevators } from './transit.js';
import { distanceM, loadPlaces } from './places.js';
import { isOpenAt } from './hours.js';
import { HOSPITALS } from './guides.js';
import { DISTRICT_CENTERS } from './geo.js';

const DATASETS = {
  toilet: { did: 'ca205b54-a06f-4d84-894c-d6ab5079ce79', rid: '9e0e6ad4-b9f9-4810-8551-0cffd1b915b3' },
  water: { did: 'f158e1bc-8400-44c2-a93a-e09361ddb7f5', rid: '52538305-ed23-490c-8f67-3efff2d777c3' },
  nursingLegal: { did: '5d1d34d8-1b81-4162-87b6-05e0896af958', rid: 'cd275e1c-f765-49a3-ac6b-9cbbef7447df' },
  nursingList: { did: '5d1d34d8-1b81-4162-87b6-05e0896af958', rid: '4350117f-8697-4903-8a49-a7a59f30eeb1' },
  police: { did: '6c41536a-3ce2-4102-bdfc-6b5f3d13ef91', rid: 'a90ae184-c39e-4242-b2d6-d7a0403c0632' },
};

export const FACILITY_TYPES = ['toilet', 'water', 'nursing', 'elevator', 'locker', 'pharmacy', 'hospital', 'police'];

function parseCsv(text) {
  const rows = [];
  let row = []; let cur = ''; let q = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (q) {
      if (c === '"') { if (text[i + 1] === '"') { cur += '"'; i++; } else q = false; } else cur += c;
    } else if (c === '"') q = true;
    else if (c === ',') { row.push(cur); cur = ''; } else if (c === '\n') { row.push(cur.replace(/\r$/, '')); rows.push(row); row = []; cur = ''; } else cur += c;
  }
  if (cur || row.length) { row.push(cur); rows.push(row); }
  const head = (rows.shift() || []).map((h) => h.replace(/^\uFEFF/, '').trim());
  return rows.filter((r) => r.length > 1).map((r) => Object.fromEntries(head.map((h, i) => [h, (r[i] || '').trim()])));
}

async function fetchTaipeiDataset({ did, rid }, fetchImpl = fetch) {
  // 先用 JSON API（分頁），失敗再下載 CSV
  try {
    const out = [];
    for (let offset = 0; offset < 10000; offset += 1000) {
      const resp = await fetchImpl(`https://data.taipei/api/v1/dataset/${rid}?scope=resourceAquire&limit=1000&offset=${offset}`, { signal: AbortSignal.timeout(15_000) });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      const d = await resp.json();
      const list = d?.result?.results || [];
      out.push(...list);
      const count = Number(d?.result?.count ?? list.length);
      if (list.length < 1000 || out.length >= count) break;
    }
    if (out.length) return out;
    throw new Error('empty');
  } catch {
    const resp = await fetchImpl(`https://data.taipei/api/dataset/${did}/resource/${rid}/download`, { signal: AbortSignal.timeout(20_000) });
    if (!resp.ok) throw new Error(`data.taipei HTTP ${resp.status}`);
    const buf = await resp.arrayBuffer();
    let text = new TextDecoder('utf-8').decode(buf);
    if (text.includes('\uFFFD')) { try { text = new TextDecoder('big5').decode(buf); } catch { /* keep utf8 */ } }
    return parseCsv(text);
  }
}

const pick = (o, keys) => { for (const k of keys) if (o[k] !== undefined && o[k] !== null && String(o[k]).trim() !== '') return String(o[k]).trim(); return ''; };
const num = (v) => { const n = Number(v); return Number.isFinite(n) && n !== 0 ? n : null; };
function districtFrom(text) {
  const m = /(中正|大同|中山|松山|大安|萬華|信義|士林|北投|內湖|南港|文山)區/.exec(text || '');
  return m ? DISTRICT_BY_ZH[`${m[1]}區`] : null;
}

async function loadToilets() {
  return edgeCached('fac-toilet-v1', 43200, async () => {
    const rows = await fetchTaipeiDataset(DATASETS.toilet);
    return rows.map((r, i) => {
      const address = pick(r, ['公廁地址', '地址']);
      return {
        id: `toilet-${i}`,
        name: pick(r, ['公廁名稱', '名稱']),
        address,
        district: districtFrom(pick(r, ['行政區']) + address),
        lat: num(pick(r, ['緯度', 'Latitude', 'lat'])),
        lng: num(pick(r, ['經度', 'Longitude', 'lng'])),
        hours: null,
        info: {
          kind: pick(r, ['公廁類別']),
          seats: Number(pick(r, ['座數'])) || null,
          accessible: Number(pick(r, ['無障礙廁座數'])) || 0,
          family: Number(pick(r, ['親子廁座數'])) || 0,
          manager: pick(r, ['管理單位']),
        },
      };
    }).filter((x) => x.name);
  });
}

async function loadWater() {
  return edgeCached('fac-water-v1', 43200, async () => {
    const rows = await fetchTaipeiDataset(DATASETS.water);
    return rows.map((r, i) => {
      const address = pick(r, ['場所地址', '地址']);
      return {
        id: `water-${i}`,
        name: pick(r, ['場所名稱', '名稱']),
        address,
        district: districtFrom(pick(r, ['行政區']) + address),
        lat: num(pick(r, ['緯度'])),
        lng: num(pick(r, ['經度'])),
        hours: pick(r, ['場所開放時間', '開放時間']) || null,
        info: { spot: pick(r, ['設置地點']), count: Number(pick(r, ['飲水台數'])) || null, phone: pick(r, ['連絡電話']) },
      };
    }).filter((x) => x.name);
  });
}

async function loadNursing() {
  return edgeCached('fac-nursing-v1', 43200, async () => {
    const out = [];
    for (const key of ['nursingList', 'nursingLegal']) {
      try {
        const rows = await fetchTaipeiDataset(DATASETS[key]);
        rows.forEach((r, i) => {
          const address = pick(r, ['地址', '場所地址']);
          const name = pick(r, ['機關名稱', '場所名稱', '名稱']);
          if (!name || out.some((x) => x.name === name)) return;
          const tel = pick(r, ['電話']);
          const ext = pick(r, ['分機']);
          out.push({
            id: `nursing-${key}-${i}`,
            name,
            address,
            district: districtFrom(address),
            lat: num(pick(r, ['緯度'])),
            lng: num(pick(r, ['經度'])),
            hours: pick(r, ['開放時間']) || null,
            info: { phone: tel ? (ext ? `${tel}#${ext}` : tel) : '' },
          });
        });
      } catch { /* 其中一份失敗不影響另一份 */ }
    }
    return out;
  });
}

async function loadPolice() {
  return edgeCached('fac-police-v1', 86400, async () => {
    const rows = await fetchTaipeiDataset(DATASETS.police);
    return rows.map((r, i) => {
      const address = pick(r, ['display_addr', 'poi_addr', '地址']);
      return {
        id: `police-${i}`,
        name: pick(r, ['name', '名稱']),
        address,
        district: districtFrom(address),
        lat: null,
        lng: null,
        hours: '24/7',
        info: { phone: (/(\(?0\d[\d\-() ]{6,})/.exec(pick(r, ['content'])) || [])[1] || '' },
      };
    }).filter((x) => x.name);
  });
}

function nearestDistrict(lat, lng) {
  let best = null; let bd = Infinity;
  for (const [id, [a, b]] of Object.entries(DISTRICT_CENTERS)) {
    const d = (a - lat) ** 2 + (b - lng) ** 2;
    if (d < bd) { bd = d; best = id; }
  }
  return best;
}

export async function listFacilities({ db, env, url }) {
  const type = url.searchParams.get('type');
  if (!FACILITY_TYPES.includes(type)) throw bad('設施類型不正確');
  const lat = Number(url.searchParams.get('lat'));
  const lng = Number(url.searchParams.get('lng'));
  const hasLoc = Number.isFinite(lat) && lat !== 0;
  const district = url.searchParams.get('district') || (hasLoc ? nearestDistrict(lat, lng) : null);
  const limit = Math.min(Number(url.searchParams.get('limit')) || 30, 100);
  const t = Date.now();
  let items = [];
  let note = null;
  let source = '';
  try {
    if (type === 'toilet') {
      items = await loadToilets(); source = '臺北市公廁點位資訊（臺北市政府環保局）';
      if (url.searchParams.get('accessible') === '1') items = items.filter((x) => x.info.accessible > 0);
      if (url.searchParams.get('family') === '1') items = items.filter((x) => x.info.family > 0);
    } else if (type === 'water') {
      items = await loadWater(); source = '臺北市公共場所飲水機資訊（臺北市政府環保局）';
    } else if (type === 'nursing') {
      items = await loadNursing(); source = '臺北市哺集乳室（臺北市政府衛生局）';
    } else if (type === 'police') {
      items = await loadPolice(); source = '臺北市政府警察局名稱及地址';
    } else if (type === 'elevator') {
      items = (await getElevators(env)).map((x) => ({ id: x.id, name: x.nameZh, nameEn: x.nameEn, address: x.address, district: null, lat: x.lat, lng: x.lng, hours: null, info: {} }));
      source = 'TDX 臺北捷運車站出入口';
    } else if (type === 'pharmacy') {
      items = (await loadPlaces(db)).filter((r) => ['pharmacy', 'drugstore'].includes(r.category)).map((r) => ({
        id: r.id, name: r.name, address: r.address, district: r.district_id, lat: r.lat, lng: r.lng, hours: r.hours, info: { phone: r.phone || '', h24: (r.tags || '').includes(',24h,') },
      }));
      if (url.searchParams.get('h24') === '1') items = items.filter((x) => x.info.h24);
      source = 'OpenStreetMap';
    } else if (type === 'hospital') {
      items = HOSPITALS.map((h) => ({ id: h.id, name: h.nameZh, nameEn: h.nameEn, address: h.address, district: h.district, lat: h.lat, lng: h.lng, hours: '24/7', info: { phone: h.phone, international: true } }));
      note = '設有急診與國際醫療服務，外語門診時段請先來電確認';
    } else if (type === 'locker') {
      items = [];
      note = '目前沒有公開的置物櫃即時空位資料，請在捷運站詢問處或車站置物櫃現場確認';
    }
  } catch (e) {
    return { type, items: [], note: '資料來源暫時無法連線，請稍後再試', error: String(e.message || e).slice(0, 120), source };
  }
  let list = items.map((x) => ({
    ...x,
    distanceM: hasLoc ? distanceM(lat, lng, x.lat, x.lng) : null,
    openNow: x.hours ? isOpenAt(x.hours, t) : null,
  }));
  if (hasLoc && list.some((x) => x.distanceM !== null)) {
    list = list.filter((x) => x.distanceM !== null).sort((a, b) => a.distanceM - b.distanceM);
  } else if (district) {
    list.sort((a, b) => (a.district === district ? 0 : 1) - (b.district === district ? 0 : 1));
  }
  if (url.searchParams.get('openNow') === '1') list = list.filter((x) => x.openNow !== false);
  return { type, items: list.slice(0, limit), total: list.length, note, source, district };
}
