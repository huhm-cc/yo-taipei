// 每天從商家資料庫挑 5 個值得收錄的新地點，補齊資料後存進 Turso 的 places
//   地址、營業時間、電話、網站、維基資料、介紹（AI 只根據查到的資料寫，不亂編）
// 用法：TURSO_DATABASE_URL=… TURSO_AUTH_TOKEN=… [NVIDIA_API_KEY=…] node scripts/daily-places.mjs
import { createDb } from '../src/turso.js';
import { overpass, elementToShop } from '../src/osm-poi.js';
import { DEFAULT_MODEL } from '../src/ai.js';
import { DISTRICT_BY_ZH } from '../src/util.js';
import { lookupAddress, looksClosed } from '../src/web-address.js';

const env = process.env;
const db = createDb({ TURSO_DATABASE_URL: env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: env.TURSO_AUTH_TOKEN });
let COUNT = Number(env.COUNT || 5);
// 每天補到 COUNT 個為止：看今天實際寫進去幾個，中途失敗的話下一次會接著補
const today = new Date(Date.now() + 8 * 3600_000).toISOString().slice(0, 10);
if (!env.FORCE) {
  const start = Date.parse(`${today}T00:00:00+08:00`);
  const done = Number((await db.first(`SELECT COUNT(*) AS n FROM places WHERE created_at >= ? AND info_json LIKE '%"daily"%'`, [start]))?.n || 0);
  const hour = new Date(Date.now() + 8 * 3600_000).getUTCHours();
  if (done >= COUNT || hour < 4) { console.log(`今天（${today}）已經有 ${done} 個，或還沒到 04:00，略過`); process.exit(0); }
  COUNT -= done;
  console.log(`今天已經有 ${done} 個，還要補 ${COUNT} 個`);
}
const UA = { 'user-agent': 'YoTaipei/1.0 (https://yotp.huhm.cc; daily places)' };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// 1) 挑選：景點、美食、住宿優先；有網站或英文名的通常比較有代表性；排除連鎖品牌
const GOOD = ['attraction', 'museum', 'gallery', 'landmark', 'park', 'temple', 'cafe', 'restaurant', 'bakery', 'dessert', 'drink', 'bar', 'hotel', 'hostel', 'bookstore', 'market', 'food'];
const rows = await db.all(
  `SELECT s.* FROM shops s LEFT JOIN places p ON p.id = s.id
   WHERE p.id IS NULL AND s.closed = 0 AND s.category IN (${GOOD.map(() => '?').join(',')})
     AND s.info_json NOT LIKE '%"brand"%' AND length(s.name) >= 2
   ORDER BY (CASE WHEN s.website IS NOT NULL THEN 2 ELSE 0 END) + (CASE WHEN s.name_en IS NOT NULL THEN 1 ELSE 0 END)
          + (CASE WHEN s.hours IS NOT NULL THEN 1 ELSE 0 END) + (CASE WHEN s.district_id IS NOT NULL THEN 1 ELSE 0 END) DESC, RANDOM()
   LIMIT ?`, [...GOOD, COUNT * 8]);
// 種類分散一點：同一類最多 2 個
const picks = [];
const perCat = {};
for (const r of rows) {
  if (picks.length >= COUNT) break;
  // OSM 超過 4 年沒人更新、也沒有確認日期的，可能已經不在了，先跳過
  const meta = await osmMeta(r.source_ref);
  if (meta?.stale) { console.log(`略過（資料太舊）：${r.name}`); continue; }
  const { evidence: ev } = await looksClosed(r.name, /(.{1,3}區)/.exec(r.address || '')?.[1]);
  if (ev) {
    console.log(`略過（網路上說已歇業）：${r.name}｜${ev}`);
    await db.execute("UPDATE shops SET closed = 1, closed_by = 'web' WHERE id = ?", [r.id]);
    continue;
  }
  if ((perCat[r.grp] || 0) >= 2) continue;
  perCat[r.grp] = (perCat[r.grp] || 0) + 1;
  picks.push(r);
}
console.log(`今天挑到 ${picks.length} 個：${picks.map((p) => p.name).join('、')}`);

async function osmMeta(ref) {
  const [type, id] = String(ref || '').split('/');
  if (!type || !id) return null;
  try {
    const els = await overpass(`[out:json][timeout:30];${type}(${id});out meta tags;`, fetch, 60_000);
    const e = els[0];
    if (!e) return { stale: true };
    const check = Date.parse(e.tags?.check_date || e.tags?.['survey:date'] || '') || 0;
    const last = Math.max(Date.parse(e.timestamp || '') || 0, check);
    return { stale: Date.now() - last > 4 * 365 * 86_400_000 };
  } catch { return null; }
}

async function osmTags(ref) {
  const [type, id] = String(ref || '').split('/');
  if (!type || !id) return {};
  try {
    const els = await overpass(`[out:json][timeout:30];${type}(${id});out center tags;`, fetch, 60_000);
    return els[0]?.tags || {};
  } catch { return {}; }
}

async function reverse(lat, lng) {
  try {
    const r = await fetch(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${lat}&lon=${lng}&zoom=18&addressdetails=1&accept-language=zh-TW`, { headers: UA });
    const a = (await r.json()).address || {};
    const city = a.city || a.county || ''; const dist = a.suburb || a.city_district || '';
    const road = a.road || a.pedestrian || '';
    return { address: road ? `${city}${dist}${road}${a.house_number ? `${a.house_number}號` : '（附近）'}` : null, district: dist };
  } catch { return {}; } finally { await sleep(1100); }
}

async function wikidata(qid) {
  if (!/^Q\d+$/.test(qid || '')) return null;
  try {
    const r = await fetch(`https://www.wikidata.org/wiki/Special:EntityData/${qid}.json`, { headers: UA });
    const e = (await r.json()).entities?.[qid];
    const pick = (o) => o?.['zh-tw']?.value || o?.['zh-hant']?.value || o?.zh?.value || null;
    return { labelZh: pick(e?.labels), labelEn: e?.labels?.en?.value || null, descZh: pick(e?.descriptions), descEn: e?.descriptions?.en?.value || null };
  } catch { return null; }
}

async function wikiSummary(tag) {
  // wikipedia=zh:頁面名稱
  const m = /^(zh|en):(.+)$/.exec(tag || '');
  if (!m) return null;
  try {
    const r = await fetch(`https://${m[1]}.wikipedia.org/api/rest_v1/page/summary/${encodeURIComponent(m[2])}`, { headers: UA });
    if (!r.ok) return null;
    return (await r.json()).extract?.slice(0, 600) || null;
  } catch { return null; }
}

async function aiDescribe(facts) {
  if (!env.NVIDIA_API_KEY) return null;
  const prompt = `你是台北旅遊 App「遊台北」的編輯。根據下面「已查證的資料」寫這個地點的介紹。
規則：只能使用資料裡有的事實，不可以編造歷史、招牌菜、價格、評價或得獎；資料不足就寫得短一點、只描述類型與位置。
回傳 JSON：{"desc_zh":"繁體中文 40～90 字","desc_en":"English, 1-2 sentences","tags":["從 wifi,takeaway,accessible,kids,indoor,vegetarian,heritage,view,art,shopping,family,romantic 選 0～4 個，只選資料能支持的"],"budget":null 或 0-4（只有資料明確時才填）}
已查證的資料：
${JSON.stringify(facts, null, 1)}`;
  for (let i = 0; i < 2; i++) {
    try {
      const r = await fetch('https://integrate.api.nvidia.com/v1/chat/completions', {
        method: 'POST',
        headers: { authorization: `Bearer ${env.NVIDIA_API_KEY}`, 'content-type': 'application/json' },
        body: JSON.stringify({ model: env.NVIDIA_MODEL || DEFAULT_MODEL, messages: [{ role: 'user', content: prompt }], temperature: 0.3, max_tokens: 800, chat_template_kwargs: { enable_thinking: false } }),
        signal: AbortSignal.timeout(60_000),
      });
      const text = (await r.json()).choices?.[0]?.message?.content || '';
      const j = JSON.parse(/\{[\s\S]*\}/.exec(text)?.[0] || '{}');
      if (j.desc_zh) return j;
    } catch (e) { console.warn('AI 失敗：', e.message); }
  }
  return null;
}

const ALLOWED_TAGS = new Set(['wifi', 'takeaway', 'accessible', 'kids', 'indoor', 'vegetarian', 'heritage', 'view', 'art', 'shopping', 'family', 'romantic', '24h', 'cash_only', 'mobile_pay', 'delivery']);
let saved = 0;
for (const s of picks) {
  const t = Date.now();
  const tags = await osmTags(s.source_ref);
  const fresh = Object.keys(tags).length ? elementToShop({ type: s.source_ref.split('/')[0], id: Number(s.source_ref.split('/')[1]), lat: s.lat, lon: s.lng, tags }, t) : null;
  const row = { ...s, ...(fresh || {}) };
  if (!row.address) {
    const rv = await reverse(row.lat, row.lng);
    if (rv.address) row.address = rv.address;
    if (!row.district_id && rv.district) row.district_id = DISTRICT_BY_ZH[rv.district] || null;
  }
  // 沒有門牌就上網查（官網、Wikidata、搜尋結果）
  if (!row.address || !/號/.test(row.address)) {
    const dz = Object.entries(DISTRICT_BY_ZH).find(([, v]) => v === row.district_id)?.[0] || /(.{1,3}區)/.exec(row.address || '')?.[1];
    const hit = await lookupAddress({ name: row.name, website: row.website, wikidata: tags.wikidata, hint: { district: dz } });
    if (hit) row.address = hit.address;
  }
  const wd = await wikidata(tags.wikidata);
  const wp = await wikiSummary(tags.wikipedia);
  const facts = {
    名稱: row.name, 英文名: row.name_en || wd?.labelEn || null, 類型: row.type_label, 地址: row.address, 營業時間: row.hours,
    電話: row.phone, 網站: row.website, 料理: tags.cuisine || null, 無障礙: tags.wheelchair || null, 維基數據說明: wd?.descZh || wd?.descEn || null, 維基百科摘要: wp,
    其他: Object.fromEntries(Object.entries(tags).filter(([k]) => /^(diet:|internet_access|outdoor_seating|takeaway|delivery|payment:|description|heritage|start_date|architect|operator)/.test(k)).slice(0, 15)),
  };
  const ai = await aiDescribe(facts);
  const descZh = ai?.desc_zh || `${row.name}是位於${row.address || '台北'}的${row.type_label || '地點'}。`;
  const descEn = ai?.desc_en || `${row.name_en || row.name} — ${row.type_label || 'a spot'} in Taipei.`;
  const tagSet = new Set(String(row.tags || '').split(',').filter(Boolean));
  for (const x of ai?.tags || []) if (ALLOWED_TAGS.has(x)) tagSet.add(x);
  const info = { ...JSON.parse(row.info_json || '{}'), daily: today, ...(tags.wikidata ? { wikidata: tags.wikidata } : {}), ...(tags.wikipedia ? { wikipedia: tags.wikipedia } : {}) };
  await db.execute(
    `INSERT OR IGNORE INTO places (id, source, source_ref, name, name_en, type_label, category, grp, district_id, address, phone, hours, website, lat, lng, tags, budget, desc_zh, desc_en, info_json, created_at, updated_at)
     VALUES (?, 'osm', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
    [row.id, row.source_ref, row.name, row.name_en || wd?.labelEn || null, row.type_label, row.category, row.grp, row.district_id || null, row.address || null, row.phone || null, row.hours || null, row.website || null,
      row.lat, row.lng, tagSet.size ? `,${[...tagSet].join(',')},` : '', Number.isInteger(ai?.budget) && ai.budget >= 0 && ai.budget <= 4 ? ai.budget : null, descZh.slice(0, 300), descEn.slice(0, 400), JSON.stringify(info), t, t]);
  if (row.address) await db.execute("UPDATE shops SET address = COALESCE(NULLIF(address, ''), ?) WHERE id = ?", [row.address, row.id]);
  saved++;
  console.log(`✔ ${row.name}｜${row.address || '（無地址）'}｜${row.hours || '營業時間未知'}\n   ${descZh}`);
}
const n = (await db.first('SELECT COUNT(*) AS n FROM places'))?.n;
console.log(`今天新增 ${saved} 個地點，現在共有 ${n} 個地點`);
