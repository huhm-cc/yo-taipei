import { createDb } from '../src/turso.js';
const db = createDb(process.env);
const q = async (s) => console.log(s.slice(0, 90), JSON.stringify(await db.all(s)).slice(0, 1500));
await q("SELECT COUNT(*) n, SUM(name_en IS NOT NULL AND name_en<>'') en, SUM(desc_en<>'') den, SUM(desc_zh<>'') dzh, SUM(market_id IS NOT NULL) stalls FROM places WHERE closed=0");
await q("SELECT COUNT(*) n, SUM(name_en IS NOT NULL AND name_en<>'') en FROM shops WHERE closed=0 AND grp IN ('food','sight','stay')");
await q("SELECT market_id, name, name_en, desc_zh, desc_en FROM places WHERE market_id IN ('raohe','ningxia','shilin') AND closed=0 ORDER BY market_id, created_at LIMIT 12");
await q("SELECT market_id, COUNT(*) n, SUM(name_en<>'') en, SUM(desc_en<>'') d FROM places WHERE market_id IS NOT NULL GROUP BY market_id");
await q("SELECT id,name,name_en,desc_zh,desc_en FROM places WHERE desc_zh<>'' AND market_id IS NULL ORDER BY RANDOM() LIMIT 5");
