// 處理 App 排進來的「附近商店」待抓格子（Cloudflare 連不到 Overpass 時由這裡補抓）
import { createDb } from '../src/turso.js';
import { overpass, overpassQuery, elementToShop, upsertStatement } from '../src/osm-poi.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const CELL = 0.01;
const cells = await db.all('SELECT cell FROM shop_cells WHERE fetched_at = 0 LIMIT 60');
console.log(`待抓 ${cells.length} 格`);
for (const { cell } of cells) {
  const [a, b] = cell.split(':').map(Number);
  const lat = (a * CELL).toFixed(5);
  const lng = (b * CELL).toFixed(5);
  try {
    const t = Date.now();
    const els = await overpass(overpassQuery(`(around:850,${lat},${lng})`, { timeout: 60 }), fetch, 120_000);
    const rows = els.map((e) => elementToShop(e, t)).filter(Boolean);
    for (let i = 0; i < rows.length; i += 150) await db.many(rows.slice(i, i + 150).map(upsertStatement));
    await db.execute('UPDATE shop_cells SET fetched_at = ?, count = ? WHERE cell = ?', [t, rows.length, cell]);
    console.log(`✔ ${cell}（${lat},${lng}）：${rows.length} 家`);
  } catch (e) {
    console.warn(`✘ ${cell}：${e.message}`);
  }
  await new Promise((r) => setTimeout(r, 1500));
}
