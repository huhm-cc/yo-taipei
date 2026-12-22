// 沒有門牌（空白或只有「某某路（附近）」）的店家／地點，上網找真正的地址
import { createDb } from '../src/turso.js';
import { lookupAddress, searchBlocked } from '../src/web-address.js';
import { DISTRICT_BY_ZH } from '../src/util.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const MAX = Number(process.env.MAX_WEB || 300);
const DZ = Object.fromEntries(Object.entries(DISTRICT_BY_ZH).map(([k, v]) => [v, k]));
const need = "(address IS NULL OR address = '' OR address LIKE '%（附近）%' OR address NOT LIKE '%號%')";
// 編輯收錄的地點優先，再來是有網站的店家
const rows = [
  ...(await db.all(`SELECT 'places' AS tbl, id, name, website, address, district_id, info_json FROM places WHERE ${need} LIMIT ?`, [MAX])),
  ...(await db.all(`SELECT 'shops' AS tbl, id, name, website, address, district_id, info_json FROM shops WHERE ${need} AND (info_json NOT LIKE '%web_tried%') ORDER BY website IS NULL, RANDOM() LIMIT ?`, [MAX])),
].slice(0, MAX);
console.log(`這次上網查 ${rows.length} 筆`);
let found = 0;
let skipped = 0;
for (const r of rows) {
  let info = {};
  try { info = JSON.parse(r.info_json || '{}'); } catch { /* ignore */ }
  const road = /^(?:[臺台].{1,2}[市縣])?(?:.{1,3}區)?(.+?(?:路|街|大道)(?:.段)?)（附近）$/.exec(r.address || '')?.[1];
  const district = DZ[r.district_id] || /(.{1,3}區)/.exec(r.address || '')?.[1] || null;
  const hit = await lookupAddress({ name: r.name, website: r.website, wikidata: info.wikidata, hint: { district, road } });
  // 搜尋網站擋住、又沒有官網和維基資料可以看：等於沒查，不要記成查過
  if (!hit && searchBlocked() && !r.website && !info.wikidata) { skipped++; if (skipped > 20) break; continue; }
  info.web_tried = new Date().toISOString().slice(0, 10);
  if (hit) {
    found++;
    const d = /(.{1,3}區)/.exec(hit.address)?.[1];
    await db.execute(`UPDATE ${r.tbl} SET address = ?, district_id = COALESCE(district_id, ?), info_json = ? WHERE id = ?`, [hit.address.slice(0, 160), DISTRICT_BY_ZH[d] || null, JSON.stringify({ ...info, address_via: hit.via }), r.id]);
    if (r.tbl === 'shops') await db.execute('UPDATE places SET address = ? WHERE id = ?', [hit.address.slice(0, 160), r.id]);
    console.log(`✔ ${r.name}：${hit.address}（${hit.via}）`);
  } else {
    await db.execute(`UPDATE ${r.tbl} SET info_json = ? WHERE id = ?`, [JSON.stringify(info), r.id]);
  }
}
console.log(`找到 ${found} / ${rows.length} 筆門牌${skipped ? `，${skipped} 筆這次沒辦法查` : ''}`);
