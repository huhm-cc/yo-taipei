// 抽查已收錄的地點有沒有歇業
//   1) 來自 OpenStreetMap 的：直接查那個物件還在不在、是不是改標成停用
//   2) 編輯收錄的：查搜尋結果；搜尋網站擋住時就不檢查，也不會寫「已檢查」
import { createDb } from '../src/turso.js';
import { looksClosed, searchBlocked } from '../src/web-address.js';
import { elementsByRef, elementToShop } from '../src/osm-poi.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const MAX = Number(process.env.MAX_CHECK || 60);
const today = new Date(Date.now() + 8 * 3600_000).toISOString().slice(0, 10);
const infoOf = (r) => { try { return JSON.parse(r.info_json || '{}'); } catch { return {}; } };

const osm = await db.all("SELECT id, name, source_ref, info_json FROM places WHERE closed = 0 AND source = 'osm' AND source_ref LIKE '%/%'");
let gone = 0; let seen = 0;
for (let i = 0; i < osm.length; i += 400) {
  const part = osm.slice(i, i + 400);
  let map;
  try { map = await elementsByRef(part.map((r) => r.source_ref)); } catch (e) { console.warn(`查不到資料來源，這批跳過：${e.message.slice(0, 160)}`); continue; }
  if (map.size < part.length * 0.5) { console.warn(`只回來 ${map.size}/${part.length} 筆，可能不完整，這批跳過`); continue; }
  const stmts = [];
  for (const r of part) {
    const el = map.get(r.source_ref);
    const row = el && elementToShop(el);
    if (!row || row.closed) {
      gone++;
      console.log(`✘ 資料來源已移除或標示歇業：${r.name}`);
      stmts.push({ sql: "UPDATE places SET closed = 1, closed_by = 'osm' WHERE id = ?", args: [r.id] }, { sql: "UPDATE shops SET closed = 1, closed_by = 'osm' WHERE id = ?", args: [r.id] });
    } else {
      seen++;
      const edited = JSON.parse(row.info_json).edited;
      if (edited && edited !== infoOf(r).edited) stmts.push({ sql: 'UPDATE places SET info_json = ? WHERE id = ?', args: [JSON.stringify({ ...infoOf(r), edited }), r.id] });
    }
  }
  if (stmts.length) await db.many(stmts);
}
console.log(`OpenStreetMap：${seen} 個還在、${gone} 個已移除`);

const rows = await db.all(
  `SELECT id, name, address, info_json FROM places WHERE closed = 0 AND source <> 'osm' AND category <> 'stall'
   ORDER BY COALESCE(json_extract(info_json, '$.closed_checked'), '') ASC, RANDOM() LIMIT ?`, [MAX]);
let closed = 0; let checked = 0;
for (const r of rows) {
  if (searchBlocked()) break;
  const res = await looksClosed(r.name, /(.{1,3}區)/.exec(r.address || '')?.[1]);
  if (!res.checked) continue;
  checked++;
  const info = { ...infoOf(r), closed_checked: today, checked_via: 'search' };
  if (res.evidence) {
    closed++;
    info.closed_evidence = res.evidence;
    await db.execute("UPDATE places SET closed = 1, closed_by = 'web', info_json = ? WHERE id = ?", [JSON.stringify(info), r.id]);
    await db.execute("UPDATE shops SET closed = 1, closed_by = 'web' WHERE id = ?", [r.id]);
    console.log(`✘ 歇業：${r.name}｜${res.evidence}`);
  } else await db.execute('UPDATE places SET info_json = ? WHERE id = ?', [JSON.stringify(info), r.id]);
}
console.log(`搜尋檢查：真的查到 ${checked} / ${rows.length} 個，${closed} 個標記為歇業`);
