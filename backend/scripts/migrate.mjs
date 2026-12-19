// 對 Turso 執行 database/schema.sql（加 --seed 再匯入 database/seed.sql）
// 用法：
//   TURSO_DATABASE_URL=libsql://xxx.turso.io TURSO_AUTH_TOKEN=xxx node scripts/migrate.mjs --seed
// 也可以用官方 CLI：turso db shell <db> < database/schema.sql
import { readFileSync } from 'node:fs';
import { createDb, splitSql } from '../src/turso.js';

const env = { TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN };
if (!env.TURSO_DATABASE_URL) {
  console.error('請先設定環境變數 TURSO_DATABASE_URL（與 TURSO_AUTH_TOKEN）');
  process.exit(1);
}
const db = createDb(env);
const files = ['../../database/schema.sql'];
let seed = process.argv.includes('--seed');
if (!seed && process.argv.includes('--seed-if-empty')) {
  // 先建表，再看是否已有景點資料
  const schema = splitSql(readFileSync(new URL('../../database/schema.sql', import.meta.url), 'utf8')).filter((s) => !/^PRAGMA\s+foreign_keys/i.test(s));
  for (let i = 0; i < schema.length; i += 20) await db.many(schema.slice(i, i + 20).map((s) => ({ sql: s })));
  const row = await db.first('SELECT COUNT(*) AS n FROM spots');
  seed = (row?.n ?? 0) === 0;
  console.log(seed ? '資料庫是空的，將匯入種子資料' : `已有 ${row.n} 筆景點，略過種子資料`);
}
if (seed) files.push('../../database/seed.sql');

for (const f of files) {
  const sql = readFileSync(new URL(f, import.meta.url), 'utf8');
  const stmts = splitSql(sql).filter((s) => !/^PRAGMA\s+foreign_keys/i.test(s));
  // 分批送出，避免單一請求過大
  for (let i = 0; i < stmts.length; i += 20) {
    await db.many(stmts.slice(i, i + 20).map((s) => ({ sql: s })));
  }
  console.log(`✔ ${f.replace('../../', '')}：${stmts.length} 句 SQL 已執行`);
}
const counts = await db.first('SELECT (SELECT COUNT(*) FROM districts) AS districts, (SELECT COUNT(*) FROM spots) AS spots, (SELECT COUNT(*) FROM coupons) AS coupons');
console.log('目前資料：', counts);
