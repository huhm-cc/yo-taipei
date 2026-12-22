// 把大台北所有商家（OSM）匯入 Turso 的 shops 資料表；可重複執行（會更新既有資料）
// 用法：TURSO_DATABASE_URL=… TURSO_AUTH_TOKEN=… node scripts/import-shops.mjs
import { createDb } from '../src/turso.js';
import { overpass, elementToShop, elementsByRef, upsertStatement } from '../src/osm-poi.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const CITIES = (process.env.CITIES || '臺北市,新北市,基隆市,桃園市').split(',');
const GROUPS = {
  shop: 'nwr(area.a)["name"]["shop"];',
  food: 'nwr(area.a)["name"]["amenity"~"^(restaurant|cafe|fast_food|bar|pub|food_court|ice_cream|biergarten|nightclub|karaoke_box)$"];',
  service: 'nwr(area.a)["name"]["amenity"~"^(pharmacy|bank|clinic|dentist|doctors|hospital|post_office|cinema|theatre|marketplace|bureau_de_change|veterinary|car_rental|bicycle_rental|internet_cafe|library|fuel|arts_centre|community_centre|place_of_worship|kindergarten|driving_school|money_transfer|public_bath|spa)$"];nwr(area.a)["name"]["healthcare"];nwr(area.a)["name"]["office"~"^(travel_agent|estate_agent|insurance|telecommunication)$"];',
  leisure: 'nwr(area.a)["name"]["tourism"~"^(hotel|hostel|guest_house|motel|apartment|museum|gallery|attraction|viewpoint|zoo|theme_park|aquarium|information)$"];nwr(area.a)["name"]["leisure"~"^(fitness_centre|sports_centre|park|amusement_arcade|escape_game|bowling_alley|water_park|swimming_pool|playground|garden|stadium|dance|sauna)$"];nwr(area.a)["name"]["craft"];',
};

const t = Date.now();
let total = 0;
let allOk = true;
for (const city of CITIES) {
  for (const [g, sel] of Object.entries(GROUPS)) {
    const q = `[out:json][timeout:300][maxsize:536870912];area["name"="${city}"]["admin_level"="4"]->.a;(${sel});out center meta;`;
    let els = [];
    let ok = false;
    for (let attempt = 1; attempt <= 5 && !ok; attempt++) {
      try {
        els = await overpass(q, fetch, 600_000);
        ok = els.length > 0;
        if (!ok) throw new Error('沒有資料（可能是伺服器忙碌）');
      } catch (e) { console.warn(`${city}/${g} 第 ${attempt} 次失敗：${e.message}`); await new Promise((r) => setTimeout(r, 30_000 * attempt)); }
    }
    if (!ok) { allOk = false; console.warn(`✘ ${city} ${g}：放棄，下次再補`); continue; }
    const rows = els.map((e) => elementToShop(e, t)).filter(Boolean);
    for (let i = 0; i < rows.length; i += 150) await db.many(rows.slice(i, i + 150).map(upsertStatement));
    total += rows.length;
    console.log(`✔ ${city} ${g}：${rows.length} 筆`);
  }
}
// 這次匯入沒看到的店，一家一家用編號確認：真的被刪掉或標成停用才算歇業；還在的就恢復（例如在四個縣市外面的）
if (allOk && !process.env.CITIES) {
  const cands = await db.all("SELECT id, name, source_ref FROM shops WHERE source = 'osm' AND updated_at < ? AND (closed = 0 OR closed_by = 'osm') ORDER BY updated_at LIMIT 6000", [t]);
  let gone = 0; let kept = 0; let skipped = 0;
  for (let i = 0; i < cands.length; i += 400) {
    const part = cands.slice(i, i + 400);
    let map;
    try { map = await elementsByRef(part.map((c) => c.source_ref)); } catch (e) { skipped += part.length; console.warn(`確認失敗，這批不動：${e.message.slice(0, 160)}`); continue; }
    if (!map.size && part.length > 20) { skipped += part.length; console.warn('回來的資料是空的，這批不動'); continue; }
    const stmts = [];
    for (const c of part) {
      const el = map.get(c.source_ref);
      const row = el && elementToShop(el, t);
      if (row && !row.closed) { kept++; stmts.push(upsertStatement(row)); } else { gone++; stmts.push({ sql: "UPDATE shops SET closed = 1, closed_by = 'osm', updated_at = ? WHERE id = ?", args: [t, c.id] }); }
    }
    for (let j = 0; j < stmts.length; j += 150) await db.many(stmts.slice(j, j + 150));
    await new Promise((r) => setTimeout(r, 2000));
  }
  console.log(`這次沒看到的 ${cands.length} 家：確認還在 ${kept}、已移除 ${gone}、沒辦法確認 ${skipped}`);
  await db.execute("UPDATE places SET closed = 1, closed_by = 'osm' WHERE source = 'osm' AND closed = 0 AND id IN (SELECT id FROM shops WHERE closed = 1 AND closed_by = 'osm')");
  await db.execute("UPDATE places SET closed = 0, closed_by = NULL WHERE closed_by = 'osm' AND id IN (SELECT id FROM shops WHERE closed = 0)");
}
const n = (await db.first('SELECT COUNT(*) AS n FROM shops WHERE closed = 0'))?.n;
console.log(`本次寫入 ${total} 筆，資料庫共 ${n} 筆商家`);
