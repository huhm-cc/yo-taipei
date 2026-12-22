// 對 Turso 執行資料庫遷移：
//   1. schema 版本 < 2 時先執行 database/migrations/002_reset.sql（移除 v1 資料表）
//   2. 執行 database/schema.sql
//   3. 種子資料：--seed 一定匯入；--seed-if-empty 在資料庫沒有店家或種子內容有變動時匯入（INSERT OR IGNORE）
// 用法：TURSO_DATABASE_URL=libsql://xxx.turso.io TURSO_AUTH_TOKEN=xxx node scripts/migrate.mjs --seed-if-empty
import { readFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { createDb, splitSql } from '../src/turso.js';

const SCHEMA_VERSION = '9';
const env = { TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN };
if (!env.TURSO_DATABASE_URL) {
  console.error('請先設定環境變數 TURSO_DATABASE_URL（與 TURSO_AUTH_TOKEN）');
  process.exit(1);
}
const db = createDb(env);
const read = (p) => readFileSync(new URL(p, import.meta.url), 'utf8');

async function runSql(label, sql) {
  const stmts = splitSql(sql).filter((s) => !/^PRAGMA\s+foreign_keys/i.test(s));
  // 加欄位的一句一句跑：上次跑到一半失敗的話，已經有的欄位直接跳過
  const alters = stmts.filter((s) => /^(?:--[^\n]*\n|\s)*ALTER TABLE/i.test(s));
  for (const s of alters) await db.execute(s).catch((e) => { if (!/duplicate column/i.test(e.message)) throw e; });
  const rest = stmts.filter((s) => !alters.includes(s));
  for (let i = 0; i < rest.length; i += 20) await db.many(rest.slice(i, i + 20).map((s) => ({ sql: s })));
  console.log(`✔ ${label}：${stmts.length} 句 SQL`);
}

let version = '0';
try {
  version = (await db.first("SELECT value FROM schema_meta WHERE key = 'schema_version'"))?.value || '0';
} catch { version = '0'; }

if (Number(version) < 2) await runSql('migrations/002_reset.sql', read('../../database/migrations/002_reset.sql'));
if (Number(version) === 2) await runSql('migrations/003_accounts.sql', read('../../database/migrations/003_accounts.sql'));
if (Number(version) === 2 || Number(version) === 3) await runSql('migrations/004_email.sql', read('../../database/migrations/004_email.sql'));
if (Number(version) >= 2 && Number(version) <= 4) await runSql('migrations/005_profile.sql', read('../../database/migrations/005_profile.sql'));
if (Number(version) >= 2 && Number(version) <= 6) await runSql('migrations/006_closed.sql', read('../../database/migrations/006_closed.sql'));
if (Number(version) === 6) await runSql('shops.closed', 'ALTER TABLE shops ADD COLUMN closed INTEGER NOT NULL DEFAULT 0;');
if (Number(version) >= 2 && Number(version) <= 7) await runSql('migrations/007_official.sql', read('../../database/migrations/007_official.sql'));
if (Number(version) >= 2 && Number(version) <= 8) await runSql('migrations/008_edits.sql', read('../../database/migrations/008_edits.sql'));
await runSql('schema.sql', read('../../database/schema.sql'));
await db.execute("INSERT INTO schema_meta (key, value) VALUES ('schema_version', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value", [SCHEMA_VERSION]);

const seedSql = read('../../database/seed.sql');
const seedHash = createHash('sha256').update(seedSql).digest('hex').slice(0, 16);
let seed = process.argv.includes('--seed');
if (!seed && process.argv.includes('--seed-if-empty')) {
  const n = (await db.first('SELECT COUNT(*) AS n FROM places'))?.n ?? 0;
  const last = (await db.first("SELECT value FROM schema_meta WHERE key = 'seed_hash'"))?.value;
  seed = n === 0 || last !== seedHash;
  console.log(seed ? `匯入種子資料（目前 ${n} 筆店家）` : `種子資料未變動，略過（${n} 筆店家）`);
}
if (seed) {
  await runSql('seed.sql', seedSql);
  await db.execute("INSERT INTO schema_meta (key, value) VALUES ('seed_hash', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value", [seedHash]);
}
const counts = await db.first('SELECT (SELECT COUNT(*) FROM districts) AS districts, (SELECT COUNT(*) FROM places) AS places, (SELECT COUNT(*) FROM accounts) AS accounts');
console.log('目前資料：', counts);
