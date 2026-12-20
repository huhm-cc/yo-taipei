// 補齊沒有地址的店家與地點：
//   1) 用 OpenStreetMap 的門牌點（addr:housenumber），40 公尺內最近的門牌就當地址
//   2) 150 公尺內只有路名的，寫成「某某路（附近）」
//   3) 其餘用 Nominatim 反查（每秒 1 次，每次最多 MAX_REVERSE 筆，排程慢慢補完）
import { createDb } from '../src/turso.js';
import { overpass } from '../src/osm-poi.js';
import { DISTRICT_BY_ZH } from '../src/util.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const MAX_REVERSE = Number(process.env.MAX_REVERSE || 2500);
const SKIP_POINTS = process.env.SKIP_POINTS === '1';
const CITIES = (process.env.CITIES || '臺北市,新北市,基隆市,桃園市').split(',');

const missing = async (table) => db.all(`SELECT id, lat, lng, district_id FROM ${table} WHERE (address IS NULL OR address = '') AND lat IS NOT NULL AND lng IS NOT NULL`);
let shops = await missing('shops');
let places = await missing('places');
console.log(`沒有地址：店家 ${shops.length}、地點 ${places.length}`);

const hn = (h) => (h ? `${h}${/號$/.test(h) ? '' : '號'}` : '');
function fmt(t, near = false) {
  const city = t['addr:city'] || '';
  const dist = t['addr:district'] || t['addr:suburb'] || '';
  const street = t['addr:street'] || t['addr:place'] || '';
  if (!street) return null;
  return near ? `${city}${dist}${street}（附近）` : `${city}${dist}${street}${hn(t['addr:housenumber'])}`;
}
const dm = (a, b, c, d) => {
  const R = 6371000, r = Math.PI / 180;
  const x = Math.sin(((c - a) * r) / 2) ** 2 + Math.cos(a * r) * Math.cos(c * r) * Math.sin(((d - b) * r) / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(x));
};

const updates = []; // [table, id, address, districtId]
if (!SKIP_POINTS && shops.length + places.length) {
  const grid = new Map();
  const key = (la, ln) => `${Math.floor(la * 500)}:${Math.floor(ln * 500)}`; // 約 220 公尺一格
  let n = 0;
  for (const city of CITIES) {
    const q = `[out:json][timeout:600][maxsize:1073741824];area["name"="${city}"]["admin_level"="4"]->.a;nwr(area.a)["addr:street"];out center tags;`;
    let els = [];
    for (let i = 1; i <= 4; i++) {
      try { els = await overpass(q, fetch, 700_000); if (els.length) break; } catch (e) { console.warn(`${city} 門牌第 ${i} 次失敗：${e.message.slice(0, 200)}`); await new Promise((r) => setTimeout(r, 30_000 * i)); }
    }
    for (const e of els) {
      const la = e.lat ?? e.center?.lat; const ln = e.lon ?? e.center?.lon;
      if (!Number.isFinite(la) || !e.tags?.['addr:street']) continue;
      const t = { ...e.tags };
      if (!t['addr:city']) t['addr:city'] = city;
      const k = key(la, ln);
      if (!grid.has(k)) grid.set(k, []);
      grid.get(k).push({ la, ln, t });
      n++;
    }
    console.log(`✔ ${city} 門牌 ${els.length} 筆`);
  }
  console.log(`門牌索引 ${n} 筆`);
  const nearest = (la, ln) => {
    const gx = Math.floor(la * 500), gy = Math.floor(ln * 500);
    let best = null, bd = 1e9, bestNo = null, bnd = 1e9;
    for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) {
      for (const p of grid.get(`${gx + i}:${gy + j}`) || []) {
        const d = dm(la, ln, p.la, p.ln);
        if (p.t['addr:housenumber'] && d < bnd) { bnd = d; bestNo = p; }
        if (d < bd) { bd = d; best = p; }
      }
    }
    if (bestNo && bnd <= 40) return { address: fmt(bestNo.t), t: bestNo.t };
    if (best && bd <= 150) return { address: fmt(best.t, true), t: best.t };
    return null;
  };
  for (const [table, rows] of [['shops', shops], ['places', places]]) {
    const left = [];
    for (const r of rows) {
      const hit = nearest(r.lat, r.lng);
      if (hit?.address) updates.push([table, r.id, hit.address, DISTRICT_BY_ZH[hit.t['addr:district']] || null]);
      else left.push(r);
    }
    if (table === 'shops') shops = left; else places = left;
  }
  console.log(`門牌比對補了 ${updates.length} 筆`);

  // 2b) 還是沒有的：用最近的有名字道路（200 公尺內）寫成「某某路（附近）」，區名取最近的門牌
  const roads = new Map();
  for (const city of CITIES) {
    const q = `[out:json][timeout:600][maxsize:1073741824];area["name"="${city}"]["admin_level"="4"]->.a;way(area.a)["highway"]["name"];out geom tags;`;
    let els = [];
    for (let i = 1; i <= 3; i++) {
      try { els = await overpass(q, fetch, 700_000); if (els.length) break; } catch (e) { console.warn(`${city} 道路第 ${i} 次失敗：${e.message.slice(0, 120)}`); await new Promise((r) => setTimeout(r, 30_000 * i)); }
    }
    for (const w of els) {
      const name = w.tags?.name;
      if (!name || !Array.isArray(w.geometry)) continue;
      for (const g of w.geometry) {
        const k = key(g.lat, g.lon);
        if (!roads.has(k)) roads.set(k, []);
        roads.get(k).push({ la: g.lat, ln: g.lon, name, city });
      }
    }
    console.log(`✔ ${city} 道路 ${els.length} 條`);
  }
  const before = updates.length;
  const areaOf = (la, ln) => {
    const gx = Math.floor(la * 500), gy = Math.floor(ln * 500);
    for (let r = 0; r <= 4; r++) for (let i = -r; i <= r; i++) for (let j = -r; j <= r; j++) {
      const p = (grid.get(`${gx + i}:${gy + j}`) || []).find((x) => x.t['addr:district']);
      if (p) return p.t;
    }
    return null;
  };
  for (const [table, rows] of [['shops', shops], ['places', places]]) {
    const left = [];
    for (const r of rows) {
      const gx = Math.floor(r.lat * 500), gy = Math.floor(r.lng * 500);
      let best = null, bd = 1e9;
      for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) for (const p of roads.get(`${gx + i}:${gy + j}`) || []) {
        const d = dm(r.lat, r.lng, p.la, p.ln);
        if (d < bd) { bd = d; best = p; }
      }
      if (best && bd <= 200) {
        const t = areaOf(r.lat, r.lng);
        const dist = t?.['addr:district'] || '';
        updates.push([table, r.id, `${t?.['addr:city'] || best.city}${dist}${best.name}（附近）`, DISTRICT_BY_ZH[dist] || null]);
      } else left.push(r);
    }
    if (table === 'shops') shops = left; else places = left;
  }
  console.log(`道路比對補了 ${updates.length - before} 筆`);
}

async function flush() {
  for (let i = 0; i < updates.length; i += 200) {
    await db.many(updates.slice(i, i + 200).map(([table, id, address, d]) => ({
      sql: `UPDATE ${table} SET address = ?, district_id = COALESCE(district_id, ?) WHERE id = ? AND (address IS NULL OR address = '')`,
      args: [address.slice(0, 160), d, id],
    })));
  }
  updates.length = 0;
}
await flush();

// 3) Nominatim 反查（地點優先）
const queue = [...places.map((r) => ['places', r]), ...shops.map((r) => ['shops', r])].slice(0, MAX_REVERSE);
console.log(`反查 ${queue.length} 筆（剩 ${places.length + shops.length - queue.length} 筆下次再補）`);
let done = 0;
for (const [table, r] of queue) {
  try {
    const resp = await fetch(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${r.lat}&lon=${r.lng}&zoom=18&addressdetails=1&accept-language=zh-TW`, {
      headers: { 'user-agent': 'YoTaipei/1.0 (https://yotp.huhm.cc; address backfill)' }, signal: AbortSignal.timeout(15_000),
    });
    if (resp.status === 429 || resp.status === 403) { console.warn(`Nominatim ${resp.status}，先停下`); break; }
    const j = await resp.json();
    const a = j.address || {};
    const city = a.city || a.county || a.state || '';
    const dist = a.suburb || a.city_district || a.town || '';
    const road = a.road || a.pedestrian || a.footway || a.neighbourhood || '';
    const addr = road ? `${city}${dist}${road}${a.house_number ? hn(a.house_number) : '（附近）'}` : (j.display_name ? j.display_name.split(',').slice(0, 4).reverse().join('').replace(/\s/g, '') : '');
    if (addr) updates.push([table, r.id, addr, DISTRICT_BY_ZH[dist] || null]);
    done++;
  } catch (e) { /* 單筆失敗略過 */ }
  if (updates.length >= 100) await flush();
  await new Promise((res) => setTimeout(res, 1100));
}
await flush();
const left = await db.first("SELECT (SELECT COUNT(*) FROM shops WHERE address IS NULL OR address = '') AS s, (SELECT COUNT(*) FROM places WHERE address IS NULL OR address = '') AS p");
console.log(`反查完成 ${done} 筆；還沒有地址：店家 ${left.s}、地點 ${left.p}`);
