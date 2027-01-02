// 給搜尋引擎與還沒註冊的人看的指南頁：/guide、/guide/{地方}、/guide/{地方}/{主題}
// 內容全部來自資料庫（店名、地址、營業時間、最近捷運站），不足 MIN_ITEMS 家的組合不建立頁面
import { AREAS } from './guides.js';
import { DISTRICT_CENTERS } from './geo.js';
import { DISTRICT_ZH } from './util.js';
import { loadPlaces, distanceM, mapPlace, stationsFor } from './places.js';
import { weekTable } from './hours.js';
import { edgeCached } from './transit.js';

export const MIN_ITEMS = 6;
const LIMIT = 40;

export const TOPICS = [
  { id: 'food', zh: '美食', en: 'Food', unit: '家', cats: ['restaurant', 'food', 'fastfood', 'stall'], intro: '餐廳與小吃' },
  { id: 'cafe', zh: '咖啡廳', en: 'Cafes', unit: '家', cats: ['cafe'], intro: '咖啡館' },
  { id: 'dessert', zh: '甜點', en: 'Desserts and bakeries', unit: '家', cats: ['dessert', 'bakery'], intro: '甜點、冰品與烘焙店' },
  { id: 'drinks', zh: '手搖飲', en: 'Bubble tea and drinks', unit: '家', cats: ['drink'], intro: '手搖飲與茶飲店' },
  { id: 'bar', zh: '酒吧', en: 'Bars', unit: '家', cats: ['bar'], intro: '酒吧與小酒館' },
  { id: 'sights', zh: '景點', en: 'Things to see', unit: '個', cats: ['attraction', 'landmark', 'temple', 'park', 'museum', 'gallery', 'market'], sight: true, intro: '景點、寺廟、公園與展館' },
  { id: 'museum', zh: '博物館與展覽', en: 'Museums and galleries', unit: '個', cats: ['museum', 'gallery'], intro: '博物館、美術館與藝廊' },
  { id: 'stay', zh: '住宿', en: 'Hotels and hostels', unit: '家', cats: ['hotel', 'hostel'], intro: '飯店、旅館與民宿' },
  { id: 'shopping', zh: '逛街購物', en: 'Shopping', unit: '家', cats: ['mall', 'bookstore', 'market'], intro: '百貨、書店與市場' },
];

const DISTRICT_EN = { zhongzheng: 'Zhongzheng', datong: 'Datong', zhongshan: 'Zhongshan', songshan: 'Songshan', daan: "Da'an", wanhua: 'Wanhua', xinyi: 'Xinyi', shilin: 'Shilin', beitou: 'Beitou', neihu: 'Neihu', nangang: 'Nangang', wenshan: 'Wenshan' };
const TYPE_EN = {
  restaurant: 'Restaurant', food: 'Restaurant', fastfood: 'Casual food', stall: 'Food stall', cafe: 'Cafe', dessert: 'Dessert shop', bakery: 'Bakery', drink: 'Drinks shop', bar: 'Bar',
  attraction: 'Sight', landmark: 'Landmark', temple: 'Temple', park: 'Park', museum: 'Museum', gallery: 'Gallery', market: 'Market', hotel: 'Hotel', hostel: 'Hostel', mall: 'Shopping mall', bookstore: 'Bookshop',
};

/** 所有地方：全台北、12 行政區、商圈 */
export const SPOTS = [
  { id: 'taipei', kind: 'city', zh: '台北', en: 'Taipei' },
  ...Object.entries(DISTRICT_CENTERS).map(([id, [lat, lng]]) => ({ id: `${id}-district`, kind: 'district', district: id, zh: `台北${DISTRICT_ZH[id]}`, en: `${DISTRICT_EN[id]} District`, lat, lng })),
  ...AREAS.map((a) => ({ id: a.id, kind: 'area', zh: a.nameZh, en: a.nameEn, lat: a.lat, lng: a.lng, r: a.r })),
];

const norm = (s) => String(s || '').toLowerCase().replace(/[\s·・\-()（）]/g, '');
const inSpot = (spot, r) => {
  if (spot.kind === 'city') return true;
  if (spot.kind === 'area') return (distanceM(spot.lat, spot.lng, r.lat, r.lng) ?? 1e9) <= spot.r;
  const at = /^(?:\d{3,6})?([臺台]北市|新北市|基隆市|桃園市)?(.{1,3}區)/.exec(String(r.address || '').replace(/\s+/g, ''));
  if (at) return at[2] === DISTRICT_ZH[spot.district] && (!at[1] || /北市$/.test(at[1]) && at[1] !== '新北市');
  return r.district_id === spot.district;
};

/** 店家資料列：只抓這個地方附近、會用到的類型（走 lat 索引） */
function shopSql(spot) {
  const m = spot.kind === 'area' ? spot.r : spot.district === 'shilin' || spot.district === 'beitou' ? 6500 : 4500;
  const dLat = m / 111_000;
  const dLng = m / 100_600;
  const cats = [...new Set(TOPICS.flatMap((t) => t.cats))];
  return {
    sql: `SELECT id, source, name, name_en, type_label, category, grp, district_id, address, phone, hours, website, lat, lng, tags, info_json, updated_at FROM shops
      WHERE closed = 0 AND lat BETWEEN ? AND ? AND lng BETWEEN ? AND ? AND category IN (${cats.map(() => '?').join(',')})
        AND (hours IS NOT NULL OR website IS NOT NULL OR phone IS NOT NULL)`,
    args: [spot.lat - dLat, spot.lat + dLat, spot.lng - dLng, spot.lng + dLng, ...cats],
  };
}

const isChain = (r) => /"brand"/.test(r.info_json || '');
/** 資料越完整排越前面：編輯寫過介紹 > 有營業時間／網站／電話；連鎖店往後 */
const score = (r) => (r.desc_zh ? 8 : 0) + (r.hours ? 3 : 0) + (r.website ? 2 : 0) + (r.phone ? 1 : 0) + (r.address && !/附近/.test(r.address) ? 1 : 0) - (isChain(r) ? 5 : 0);

/** 把「Mo-Fr 11:00-20:00」寫成「週一至週五 11:00–20:00、週六 休息」 */
export function hoursZh(raw) {
  const w = raw ? weekTable(raw) : null;
  if (!w || w.length !== 7 || !w.some(Boolean)) return null;
  const say = (x) => (x === '24h' ? '24 小時' : x || '休息');
  if (w.every((x) => x === w[0])) return `每天 ${say(w[0])}`;
  const d = ['一', '二', '三', '四', '五', '六', '日'];
  const out = [];
  for (let i = 0; i < 7;) {
    let j = i;
    while (j < 6 && w[j + 1] === w[i]) j++;
    out.push(`週${d[i]}${j > i ? `至週${d[j]}` : ''} ${say(w[i])}`);
    i = j + 1;
  }
  return out.join('、');
}

export function hoursEn(raw) {
  const w = raw ? weekTable(raw) : null;
  if (!w || w.length !== 7 || !w.some(Boolean)) return null;
  const say = (x) => (x === '24h' ? 'open 24 hours' : x ? x.replace(/、/g, ', ') : 'closed');
  if (w.every((x) => x === w[0])) return w[0] === '24h' ? 'Open 24 hours' : `Daily ${say(w[0])}`;
  const d = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  const out = [];
  for (let i = 0; i < 7;) {
    let j = i;
    while (j < 6 && w[j + 1] === w[i]) j++;
    out.push(`${d[i]}${j > i ? `–${d[j]}` : ''} ${say(w[i])}`);
    i = j + 1;
  }
  return out.join('; ');
}

const CJK = /[\u3040-\u30ff\u3400-\u9fff\uac00-\ud7af]/;
/** 英文名稱；店名本身就是英文的直接用，沒有就回傳 null */
export function enName(r) {
  const n = String(r.name_en || '').trim();
  if (n && !CJK.test(n)) return n;
  return /[A-Za-z]{2}/.test(r.name || '') && !CJK.test(r.name) ? r.name : null;
}
/** 英文頁用的一筆地點 */
export function enItem(r, stations) {
  const p = mapPlace(r, { stations });
  return {
    id: p.id, name: enName(r) || p.name, zh: p.name, type: TYPE_EN[r.category] || 'Place', address: p.address, hours: hoursEn(p.hours),
    desc: CJK.test(p.descEn) ? '' : p.descEn, mrt: p.mrt?.nameEn && p.mrt.distanceM <= 1200 ? { name: p.mrt.nameEn, m: p.mrt.distanceM } : null,
  };
}

/** 算出一個地方所有主題的清單（背景工作用，見 scripts/build-guides.mjs） */
async function buildSpot(db, spot, stations) {
    const curated = (await loadPlaces(db)).filter((r) => Number.isFinite(r.lat) && inSpot(spot, r));
    let shops = [];
    if (spot.kind !== 'city') {
      const q = shopSql(spot);
      shops = (await db.all(q.sql, q.args)).filter((r) => inSpot(spot, r));
    }
    const topics = {};
    const english = {};
    for (const t of TOPICS) {
      const names = new Set();
      const rows = [];
      for (const r of [...curated, ...shops].filter((x) => t.cats.includes(x.category) || (t.sight && x.grp === 'sight' && x.desc_zh)).sort((a, b) => score(b) - score(a) || (a.id < b.id ? -1 : 1))) {
        const k = norm(r.name);
        if (names.has(k)) continue;
        names.add(k);
        rows.push(r);
      }
      const en = rows.filter(enName);
      if (en.length >= MIN_ITEMS) english[t.id] = en.sort((a, b) => (b.desc_en ? 1 : 0) - (a.desc_en ? 1 : 0)).slice(0, LIMIT).map((r) => enItem(r, stations));
      topics[t.id] = {
        total: rows.length,
        items: rows.slice(0, LIMIT).map((r) => {
          const p = mapPlace(r, { stations });
          return { id: p.id, name: p.name, type: p.typeLabel, address: p.address, hours: hoursZh(p.hours), desc: p.descZh, mrt: p.mrt && p.mrt.distanceM <= 1200 ? { name: p.mrt.nameZh, m: p.mrt.distanceM } : null };
        }),
      };
    }
    return { topics, english };
}

const save = (id, data) => ({ sql: 'INSERT INTO guides (id, data_json, updated_at) VALUES (?, ?, ?) ON CONFLICT(id) DO UPDATE SET data_json = excluded.data_json, updated_at = excluded.updated_at', args: [id, JSON.stringify(data), Date.now()] });

/** 重算所有指南頁並存進 guides 表；index 記錄哪些頁面內容夠多 */
export async function buildGuides(db, env) {
  const stations = await stationsFor(env || {});
  const index = {};
  const indexEn = {};
  for (const spot of SPOTS) {
    const { topics, english } = await buildSpot(db, spot, stations);
    index[spot.id] = TOPICS.filter((t) => topics[t.id].total >= MIN_ITEMS).map((t) => t.id);
    indexEn[spot.id] = Object.keys(english);
    await db.many([save(spot.id, topics), save(`en:${spot.id}`, english)]);
  }
  await db.many([save('index', index), save('en:index', indexEn)]);
  return { index, indexEn, stations: stations?.length || 0 };
}

const read = (db, id) => edgeCached(`guide3:${id}`, 3600, async () => {
  const r = await db.first('SELECT data_json FROM guides WHERE id = ?', [id]);
  if (!r) throw new Error(`指南資料還沒建立：${id}`);
  return JSON.parse(r.data_json);
});
/** 一個地方所有主題的清單：{ 主題: { total, items } } */
export const spotData = (db, spot) => read(db, spot.id);
/** { 地方: [內容足夠的主題…] }；首頁連結與 sitemap 都用這份 */
export const guideIndex = (db) => read(db, 'index');

/** 英文頁：{ 主題: [地點…] }（只有數量足夠的主題）與索引 */
export const spotDataEn = (db, spot) => read(db, `en:${spot.id}`);
export const guideIndexEn = (db) => read(db, 'en:index');

/** 地址或座標落在哪個商圈／行政區 → 麵包屑與「附近還有」連結 */
export function spotOf(r) {
  if (!Number.isFinite(r.lat)) return null;
  return SPOTS.filter((s) => s.kind === 'area' && inSpot(s, r))[0] || SPOTS.find((s) => s.kind === 'district' && inSpot(s, r)) || null;
}
export const topicOf = (r) => TOPICS.find((t) => t.cats.includes(r.category)) || null;
