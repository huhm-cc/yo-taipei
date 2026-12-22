// 用政府開放資料的門牌坐標，把「某某路（附近）」補成「某某路○號附近」
//   臺北市門牌位置數值資料（臺北市民政局）、新北市門牌位置數值資料（新北市民政局），都是免費的開放資料
//   只在同一條路 40 公尺內、或任何路 12 公尺內有門牌時才採用；寫成「…號附近」，因為是用位置推出來的
// 用法：TURSO_DATABASE_URL=… TURSO_AUTH_TOKEN=… node scripts/house-numbers.mjs   （DRY=1 只試跑不寫入）
import { createWriteStream, createReadStream, openSync, readSync, closeSync, statSync } from 'node:fs';
import { pipeline } from 'node:stream/promises';
import { Readable } from 'node:stream';
import { createDb } from '../src/turso.js';
import { DISTRICT_BY_ZH } from '../src/util.js';

const NTPC = '板橋三重中和永和新莊新店樹林鶯歌三峽淡水汐止瑞芳土城蘆洲五股泰山林口深坑石碇坪林三芝石門八里平溪雙溪貢寮金山萬里烏來'.match(/../g);
export const AREA = {
  ...Object.fromEntries(['松山', '信義', '大安', '中山', '中正', '大同', '萬華', '文山', '南港', '內湖', '士林', '北投'].map((n, i) => [`63000${String((i + 1) * 10).padStart(3, '0')}`, ['臺北市', `${n}區`]])),
  ...Object.fromEntries(NTPC.map((n, i) => [`65000${String((i + 1) * 10).padStart(3, '0')}`, ['新北市', `${n}區`]])),
};
const SOURCES = [
  { city: '臺北市', url: 'https://data.taipei/api/dataset/b7c8e724-1e98-45ee-a0bd-f3840623ed97/resource/ce76ca0c-7f94-4935-ab47-1d2a41ca2abb/download' },
  { city: '新北市', url: 'https://data.ntpc.gov.tw/api/datasets/d7b568ab-3819-40c8-a6e7-a6b199443101/csv/file' },
];

const half = (s) => String(s || '').replace(/[０-９]/g, (c) => String.fromCharCode(c.charCodeAt(0) - 0xfee0)).replace(/[－—–]/g, '-').replace(/\s+/g, '');
const ZHN = ['', '一', '二', '三', '四', '五', '六', '七', '八', '九', '十'];
/** 路名統一寫法：台→臺不分、數字段→國字段 */
export const roadKey = (s) => half(s).replace(/臺/g, '台').replace(/(\d+)段/g, (m, n) => `${ZHN[n] || n}段`);
const prettyRoad = (s) => half(s).replace(/(\d+)段/g, (m, n) => `${ZHN[n] || n}段`);

/** WGS84 → TWD97 二度分帶（公尺） */
export function toTm2(lat, lng) {
  const a = 6378137; const f = 1 / 298.257222101; const k0 = 0.9999; const lon0 = (121 * Math.PI) / 180;
  const e2 = f * (2 - f); const ep2 = e2 / (1 - e2);
  const p = (lat * Math.PI) / 180; const l = (lng * Math.PI) / 180;
  const N = a / Math.sqrt(1 - e2 * Math.sin(p) ** 2); const T = Math.tan(p) ** 2; const C = ep2 * Math.cos(p) ** 2; const A = (l - lon0) * Math.cos(p);
  const M = a * ((1 - e2 / 4 - (3 * e2 ** 2) / 64 - (5 * e2 ** 3) / 256) * p - ((3 * e2) / 8 + (3 * e2 ** 2) / 32 + (45 * e2 ** 3) / 1024) * Math.sin(2 * p)
    + ((15 * e2 ** 2) / 256 + (45 * e2 ** 3) / 1024) * Math.sin(4 * p) - ((35 * e2 ** 3) / 3072) * Math.sin(6 * p));
  return [
    250000 + k0 * N * (A + ((1 - T + C) * A ** 3) / 6 + ((5 - 18 * T + T * T + 72 * C - 58 * ep2) * A ** 5) / 120),
    k0 * (M + N * Math.tan(p) * ((A * A) / 2 + ((5 - T + 9 * C + 4 * C * C) * A ** 4) / 24 + ((61 - 58 * T + T * T + 600 * C - 330 * ep2) * A ** 6) / 720)),
  ];
}

export function splitCsv(line) {
  if (!line.includes('"')) return line.split(',');
  const out = []; let cur = ''; let q = false;
  for (let i = 0; i < line.length; i++) {
    const c = line[i];
    if (q) { if (c === '"') { if (line[i + 1] === '"') { cur += '"'; i++; } else q = false; } else cur += c; } else if (c === '"') q = true; else if (c === ',') { out.push(cur); cur = ''; } else cur += c;
  }
  out.push(cur);
  return out;
}

/** 欄位位置：兩個市的欄名不一樣，用關鍵字認 */
export function columns(header) {
  const h = header.map((x) => x.replace(/^\uFEFF/, '').trim().toLowerCase());
  const at = (...keys) => h.findIndex((x) => keys.some((k) => x === k || x.startsWith(k)));
  const c = {
    area: at('鄉鎮市區代碼', 'areacode', 'towncode'), road: at('街路段', '街、路段', 'street'), zone: at('地區', 'area '), lane: at('巷', 'lane'),
    alley: at('弄', 'alley'), no: at('號', 'number'), x: at('橫座標', '橫坐標', 'x_', 'x'), y: at('縱座標', '縱坐標', 'y_', 'y'),
  };
  if (c.zone < 0) c.zone = h.indexOf('area');
  return c;
}

export function addressOf(r, c, city) {
  const [ct, dist] = AREA[String(r[c.area] || '').trim().slice(0, 8)] || [city, ''];
  const withUnit = (v, u) => { const s = half(v); return s ? (s.endsWith(u) ? s : `${s}${u}`) : ''; };
  const road = prettyRoad(r[c.road]);
  // 「30之10號二樓」只取到「號」
  const no = withUnit(half(r[c.no]).replace(/號.*$/, ''), '號');
  if (!road || !no) return null;
  return { city: ct, dist, road, tail: `${withUnit(c.lane >= 0 ? r[c.lane] : '', '巷')}${withUnit(c.alley >= 0 ? r[c.alley] : '', '弄')}${no}` };
}

async function main() {
  const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
  const need = "closed = 0 AND lat IS NOT NULL AND (address IS NULL OR address = '' OR address LIKE '%（附近）%' OR address NOT LIKE '%號%')";
  const targets = [];
  const grid = new Map();
  const G = 40; // 公尺
  for (const tbl of ['places', 'shops']) {
    // 編輯手寫的地點（夜市、步道這種一整片的地方）不動
    for (const r of await db.all(`SELECT id, lat, lng, address FROM ${tbl} WHERE ${need}${tbl === 'places' ? " AND source <> 'curated'" : ''}`)) {
      const [x, y] = toTm2(r.lat, r.lng);
      const road = /^(?:[臺台新基桃].{1,2}[市縣])?(?:[^路街道]{1,3}區)?(.+?)(?:（附近）)?$/.exec(r.address || '')?.[1];
      const t = { tbl, id: r.id, x, y, road: road ? roadKey(road) : null, best: null, bd: 1e9, near: null, nd: 1e9 };
      targets.push(t);
      const k = `${Math.floor(x / G)}:${Math.floor(y / G)}`;
      if (!grid.has(k)) grid.set(k, []);
      grid.get(k).push(t);
    }
  }
  console.log(`需要門牌的店家與地點：${targets.length}`);
  if (!targets.length) return;

  for (const s of SOURCES) {
    const file = `/tmp/${s.city}.csv`;
    try {
      const resp = await fetch(s.url, { redirect: 'follow', headers: { 'user-agent': 'YoTaipei/1.0 (https://yotp.huhm.cc)' }, signal: AbortSignal.timeout(900_000) });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      await pipeline(Readable.fromWeb(resp.body), createWriteStream(file));
    } catch (e) { console.warn(`✘ ${s.city} 門牌下載失敗：${e.message}${e.cause ? `（${e.cause.message || e.cause.code}）` : ''}`); continue; }
    // 編碼：先看開頭 64KB 是不是合法的 UTF-8
    const fd = openSync(file, 'r'); const head = Buffer.alloc(65536); const len = readSync(fd, head, 0, 65536, 0); closeSync(fd);
    const enc = new TextDecoder('utf-8').decode(head.subarray(0, len - 4)).slice(0, -2).includes('\uFFFD') ? 'big5' : 'utf-8';
    const dec = new TextDecoder(enc);
    let c = null; let rest = ''; let n = 0; let used = 0; let sample = null;
    const onLine = (line) => {
      const l = line.replace(/\r$/, '');
      if (!l) return;
      const r = splitCsv(l);
      if (!c) { c = columns(r); console.log(`${s.city}：${Math.round(statSync(file).size / 1e6)} MB、${enc}、欄位 ${JSON.stringify(c)}｜${l.slice(0, 160)}`); return; }
      sample ??= l.slice(0, 160);
      n++;
      let x = Number(r[c.x]); let y = Number(r[c.y]);
      if (x > 119 && x < 123) [x, y] = toTm2(y, x);
      if (!(x > 200000 && x < 400000 && y > 2600000 && y < 2900000)) return;
      const gx = Math.floor(x / G); const gy = Math.floor(y / G);
      for (let i = -1; i <= 1; i++) for (let j = -1; j <= 1; j++) {
        const cell = grid.get(`${gx + i}:${gy + j}`);
        if (!cell) continue;
        for (const t of cell) {
          const d = Math.hypot(t.x - x, t.y - y);
          if (d > 40 || (d >= t.nd && d >= t.bd)) continue;
          const a = addressOf(r, c, s.city);
          if (!a) continue;
          if (d < t.nd) { t.nd = d; t.near = a; }
          // 同一條路：OSM 的路名可能是「忠孝東路四段216巷」，所以巷也一起比
          const rk = roadKey(a.road);
          if (t.road && d < t.bd && (t.road === rk || (t.road.startsWith(rk) && `${rk}${a.tail}`.startsWith(t.road)))) { t.bd = d; t.best = a; }
          used++;
        }
      }
    };
    for await (const chunk of createReadStream(file, { highWaterMark: 1 << 20 })) {
      const lines = (rest + dec.decode(chunk, { stream: true })).split('\n');
      rest = lines.pop();
      lines.forEach(onLine);
    }
    onLine(rest);
    console.log(`✔ ${s.city}：讀了 ${n} 個門牌，${used} 次比對｜例：${sample}`);
  }

  const stmts = []; let same = 0; let close = 0; const show = [];
  for (const t of targets) {
    const a = t.best && t.bd <= 40 ? t.best : t.near && t.nd <= 12 ? t.near : null;
    if (!a) continue;
    if (a === t.best) same++; else close++;
    const address = `${a.city}${a.dist}${a.road}${a.tail}附近`;
    if (show.length < 25) show.push(`${t.id}（${Math.round(a === t.best ? t.bd : t.nd)} 公尺）：${address}`);
    stmts.push({ sql: `UPDATE ${t.tbl} SET address = ?, district_id = COALESCE(district_id, ?) WHERE id = ?`, args: [address, DISTRICT_BY_ZH[a.dist] && a.city === '臺北市' ? DISTRICT_BY_ZH[a.dist] : null, t.id] });
  }
  console.log(`找到門牌 ${stmts.length} / ${targets.length}（同一條路 ${same}、12 公尺內 ${close}）\n${show.join('\n')}`);
  if (process.env.DRY) { console.log('試跑，不寫入'); return; }
  for (let i = 0; i < stmts.length; i += 200) await db.many(stmts.slice(i, i + 200));
  console.log('已寫入資料庫');
}
if (process.argv[1]?.endsWith('house-numbers.mjs')) await main();
