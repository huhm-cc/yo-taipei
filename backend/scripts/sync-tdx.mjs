// 每週把 TDX 的固定資料存進 Turso：捷運車站、首末班車、電梯、停車場、台北與新北公車的路線和站牌
// 即時查詢就只需要問「還有幾分鐘到」，不會把每分鐘的免費額度用在不常變的資料上
import { createDb } from '../src/turso.js';
import { STATIC, tdxGet } from '../src/transit.js';

const zh = (o) => (o && typeof o === 'object' ? o.Zh_tw || '' : o || '');
const en = (o) => (o && typeof o === 'object' ? o.En || '' : '');

/** 同一條路線有主線、區間車等好幾種走法：以站數最多的為主，其他走法多出來的站插在前一站後面 */
export function mergeStops(variants) {
  const sorted = variants.map((v) => v.slice().sort((a, b) => a.StopSequence - b.StopSequence)).sort((a, b) => b.length - a.length);
  const main = (sorted[0] || []).slice();
  const has = new Set(main.map((s) => s.StopUID));
  const names = new Set(main.map((s) => zh(s.StopName)));
  for (const v of sorted.slice(1)) {
    let at = -1;
    for (const s of v) {
      const i = main.findIndex((m) => m.StopUID === s.StopUID || zh(m.StopName) === zh(s.StopName));
      if (i >= 0) { at = i; continue; }
      if (has.has(s.StopUID) || names.has(zh(s.StopName))) continue;
      main.splice(at + 1, 0, s);
      at += 1;
      has.add(s.StopUID); names.add(zh(s.StopName));
    }
  }
  return main;
}

/** TDX DisplayStopOfRoute → { routes: [[route, json]], stops: [[…]] } */
export function buildBus(list) {
  const byRoute = new Map();
  for (const r of list) {
    const name = zh(r.RouteName);
    if (!name || !Array.isArray(r.Stops) || !r.Stops.length) continue;
    const dirs = byRoute.get(name) || {};
    (dirs[Number(r.Direction ?? 0)] ??= []).push(r.Stops);
    byRoute.set(name, dirs);
  }
  const routes = []; const stops = [];
  for (const [route, dirs] of byRoute) {
    const out = {};
    for (const [d, variants] of Object.entries(dirs)) {
      const merged = mergeStops(variants);
      const last = merged[merged.length - 1];
      out[d] = { to: zh(last.StopName), toEn: en(last.StopName), stops: merged.map((s) => [s.StopUID, zh(s.StopName), en(s.StopName)]) };
      for (const s of merged) {
        const lat = Number(s.StopPosition?.PositionLat); const lng = Number(s.StopPosition?.PositionLon);
        if (Number.isFinite(lat) && lat) stops.push([s.StopUID, route, Number(d), zh(s.StopName), en(s.StopName), lat, lng, out[d].to, out[d].toEn]);
      }
    }
    routes.push([route, JSON.stringify(out)]);
  }
  return { routes, stops };
}

export async function saveBus(db, city, { routes, stops }, t) {
  const old = (await db.first('SELECT COUNT(*) AS n FROM bus_routes WHERE city = ?', [city]))?.n || 0;
  if (routes.length < old * 0.6) throw new Error(`${city} 只有 ${routes.length} 條路線（原本 ${old}），資料可能不完整，這次不更新`);
  const put = async (rows, f) => { for (let i = 0; i < rows.length; i += 200) await db.many(rows.slice(i, i + 200).map(f)); };
  await put(routes, ([route, json]) => ({ sql: 'INSERT OR REPLACE INTO bus_routes (city, route, json, updated_at) VALUES (?, ?, ?, ?)', args: [city, route, json, t] }));
  await put(stops, ([uid, route, dir, name, nameEn, lat, lng, to, toEn]) => ({
    sql: 'INSERT OR REPLACE INTO bus_stops (uid, route, dir, city, name, name_en, lat, lng, to_zh, to_en, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)',
    args: [uid, route, dir, city, name, nameEn, lat, lng, to, toEn, t],
  }));
  await db.execute('DELETE FROM bus_routes WHERE city = ? AND updated_at < ?', [city, t]);
  await db.execute('DELETE FROM bus_stops WHERE city = ? AND updated_at < ?', [city, t]);
}

async function main() {
  const env = process.env;
  const db = createDb({ TURSO_DATABASE_URL: env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: env.TURSO_AUTH_TOKEN });
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const t = Date.now();
  let failed = 0;
  const get = async (path) => {
    for (let i = 1; ; i++) {
      await sleep(16_000); // 每分鐘不超過 4 次，留一點給正在用 App 的人
      try { return await tdxGet(env, path, fetch, 'basic', 240_000); } catch (e) { if (i >= 4) throw e; console.warn(`${path.slice(0, 60)} 第 ${i} 次：${e.message}`); await sleep(60_000); }
    }
  };
  for (const [key, [path, map]] of Object.entries(STATIC)) {
    try {
      const out = map(await get(path));
      if (!out.length) throw new Error('空資料');
      await db.execute('INSERT INTO tdx_static (key, json, updated_at) VALUES (?, ?, ?) ON CONFLICT(key) DO UPDATE SET json = excluded.json, updated_at = excluded.updated_at', [key, JSON.stringify(out), t]);
      console.log(`✔ ${key}：${out.length} 筆`);
    } catch (e) { failed++; console.warn(`✘ ${key}：${e.message}`); }
  }
  for (const city of ['Taipei', 'NewTaipei']) {
    try {
      const built = buildBus(await get(`/v2/Bus/DisplayStopOfRoute/City/${city}`));
      await saveBus(db, city, built, t);
      console.log(`✔ ${city} 公車：${built.routes.length} 條路線、${built.stops.length} 個站牌`);
    } catch (e) { failed++; console.warn(`✘ ${city} 公車：${e.message}`); }
  }
  if (failed) process.exit(1);
}
if (process.argv[1]?.endsWith('sync-tdx.mjs')) await main();
