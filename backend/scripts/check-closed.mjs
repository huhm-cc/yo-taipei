// 每天抽查已收錄的地點有沒有歇業（免費：DuckDuckGo 搜尋結果），歇業就從清單和地圖拿掉
import { createDb } from '../src/turso.js';
import { looksClosed } from '../src/web-address.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const MAX = Number(process.env.MAX_CHECK || 150);
const today = new Date().toISOString().slice(0, 10);
// 最久沒檢查的優先；夜市攤位不查
const rows = await db.all(
  `SELECT id, name, address, info_json FROM places WHERE closed = 0 AND category <> 'stall' AND grp IN ('food','shop','stay','service','sight')
   ORDER BY COALESCE(json_extract(info_json, '$.closed_checked'), '') ASC, RANDOM() LIMIT ?`, [MAX]);
console.log(`今天檢查 ${rows.length} 個地點`);
let closed = 0;
for (const r of rows) {
  let info = {};
  try { info = JSON.parse(r.info_json || '{}'); } catch { /* ignore */ }
  const area = /(.{1,3}區)/.exec(r.address || '')?.[1];
  const ev = await looksClosed(r.name, area);
  info.closed_checked = today;
  if (ev) {
    closed++;
    info.closed_evidence = ev;
    await db.execute('UPDATE places SET closed = 1, info_json = ? WHERE id = ?', [JSON.stringify(info), r.id]);
    await db.execute('UPDATE shops SET closed = 1 WHERE id = ?', [r.id]);
    console.log(`✘ 歇業：${r.name}｜${ev}`);
  } else {
    await db.execute('UPDATE places SET info_json = ? WHERE id = ?', [JSON.stringify(info), r.id]);
  }
}
console.log(`檢查完成，${closed} 個標記為歇業`);
