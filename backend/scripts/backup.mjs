// 備份 Turso 全部資料表成一個 JSON（GitHub Actions 每天跑一次，存成 artifact）
// 用法：TURSO_DATABASE_URL=… TURSO_AUTH_TOKEN=… node scripts/backup.mjs > backup.json
import { createDb } from '../src/turso.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const tables = (await db.all("SELECT name, sql FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name"));
const out = { createdAt: new Date().toISOString(), tables: {} };
for (const t of tables) {
  // 登入 session 與暫存驗證碼不需要備份
  if (['sessions', 'auth_attempts', 'auth_tokens', 'shop_cells'].includes(t.name)) continue;
  // OSM 商家可以重新匯入，只備份使用者貼連結建立的
  const where = t.name === 'shops' ? " WHERE source <> 'osm'" : '';
  const rows = [];
  for (let offset = 0; ; offset += 1000) {
    const page = await db.all(`SELECT * FROM "${t.name}"${where} LIMIT 1000 OFFSET ${offset}`);
    rows.push(...page);
    if (page.length < 1000) break;
  }
  out.tables[t.name] = { sql: t.sql, rows };
  console.error(`✔ ${t.name}: ${rows.length}`);
}
process.stdout.write(JSON.stringify(out));
