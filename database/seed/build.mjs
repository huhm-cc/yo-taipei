// 產生 database/seed.sql：行政區 + 店家景點資料庫（編輯整理 + OSM/Wikidata 500 筆 + 補充旅館與夜市攤位）
// 用法：node database/seed/build.mjs
import { writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import { districts, spots } from './data.mjs';
import { parsePlacesMarkdown, districtOf } from './places-md.mjs';
import { extraHotels, stalls } from './curated.mjs';
import { NIGHT_MARKETS } from '../../backend/src/guides.js';

const here = dirname(fileURLToPath(import.meta.url));
const BASE = Date.parse('2026-12-20T00:00:00Z');

const q = (v) => {
  if (v === null || v === undefined) return 'NULL';
  if (typeof v === 'number') return String(v);
  return `'${String(v).replace(/'/g, "''")}'`;
};
const row = (vals) => `(${vals.map(q).join(', ')})`;
const tagStr = (arr) => (arr.length ? `,${[...new Set(arr)].join(',')},` : '');

// 編輯景點的 c/tags 轉成新分類
function curatedCategory(s) {
  const t = s.tags || '';
  if (s.c === 'stay') return ['hotel', 'stay'];
  if (s.c === 'food') return [t.includes('nightmarket') ? 'nightmarket' : 'restaurant', 'food'];
  if (/museum|art/.test(s.icon) || /美術館|博物館|藝術館/.test(s.zh)) return ['museum', 'sight'];
  if (/trail|mountain|park/.test(s.icon) || t.includes('trail')) return ['park', 'sight'];
  if (/temple/.test(s.icon) || /宮|寺|廟/.test(s.zh)) return ['temple', 'sight'];
  return ['attraction', 'sight'];
}

const places = [];
for (const s of spots) {
  const [category, grp] = curatedCategory(s);
  const tags = (s.tags || '').split(',').filter(Boolean);
  if (tags.includes('family')) tags.push('kids');
  if (s.indoor) tags.push('indoor');
  places.push({
    id: s.id, source: 'curated', sourceRef: null, name: s.zh, nameEn: s.en, typeLabel: '', category, grp,
    district: s.d, address: s.azh, phone: null, hours: s.hzh, website: null, lat: s.lat, lng: s.lng,
    tags, budget: s.p, descZh: s.dzh, descEn: s.den,
    info: { addressEn: s.aen, hoursEn: s.hen, transportZh: s.tzh, transportEn: s.ten },
  });
}

const norm = (x) => (x || '').replace(/[（(].*?[）)]/g, '').replace(/\s/g, '').replace(/臺/g, '台');
const curatedNames = places.map((p) => norm(p.name));
let dup = 0;
for (const r of parsePlacesMarkdown(join(here, '..', 'source', 'taipei_500_places.md'))) {
  const n = norm(r.name);
  if (n.length >= 3 && curatedNames.some((c) => c === n || (c.length >= 4 && (c.includes(n) || n.includes(c))))) { dup++; continue; }
  places.push({ ...r, grp: r.group, descZh: '', descEn: '' });
}

for (const [id, d, name, nameEn, address, phone, lat, lng, budget, tags] of extraHotels) {
  if (curatedNames.includes(norm(name))) continue;
  places.push({ id, source: 'curated', sourceRef: null, name, nameEn, typeLabel: '飯店／旅館', category: 'hotel', grp: 'stay', district: d || districtOf(address, lat, lng), address, phone, hours: null, website: null, lat, lng, tags: tags.split(','), budget, descZh: '', descEn: '', info: {} });
}

const marketById = Object.fromEntries(NIGHT_MARKETS.map((m) => [m.id, m]));
for (const [id, marketId, name, nameEn, note] of stalls) {
  const m = marketById[marketId];
  places.push({ id, source: 'curated', sourceRef: null, name, nameEn, typeLabel: '夜市攤位', category: 'stall', grp: 'food', district: m.district, address: m.nameZh, phone: null, hours: null, website: null, lat: m.lat, lng: m.lng, tags: ['takeaway'], budget: 1, descZh: note, descEn: '', info: {}, marketId });
}

const out = [];
out.push('-- 遊台北 YoTaipei 種子資料（由 database/seed/build.mjs 產生，請勿手動編輯）');
out.push('-- 可重複執行：全部使用 INSERT OR IGNORE');
out.push('');
out.push('INSERT OR IGNORE INTO districts (id, name_zh, name_en, sort_order, lat, lng) VALUES');
out.push(districts.map((d) => row([d.id, d.nameZh, d.nameEn, d.sort, d.lat, d.lng])).join(',\n') + ';');
out.push('');
const cols = 'id, source, source_ref, name, name_en, type_label, category, grp, district_id, address, phone, hours, website, lat, lng, tags, budget, desc_zh, desc_en, info_json, market_id, created_at, updated_at';
for (let i = 0; i < places.length; i += 50) {
  const chunk = places.slice(i, i + 50);
  out.push(`INSERT OR IGNORE INTO places (${cols}) VALUES`);
  out.push(chunk.map((p, j) => row([
    p.id, p.source, p.sourceRef, p.name, p.nameEn || null, p.typeLabel || '', p.category, p.grp, p.district || null,
    p.address || null, p.phone || null, p.hours || null, p.website || null, p.lat ?? null, p.lng ?? null, tagStr(p.tags || []),
    p.budget ?? null, p.descZh || '', p.descEn || '', JSON.stringify(p.info || {}), p.marketId || null, BASE + (i + j) * 1000, BASE + (i + j) * 1000,
  ])).join(',\n') + ';');
}
out.push('');
writeFileSync(join(here, '..', 'seed.sql'), out.join('\n'), 'utf8');
const noDistrict = places.filter((p) => !p.district).length;
console.log(`seed.sql: ${districts.length} districts, ${places.length} places（略過重複 ${dup}、未知行政區 ${noDistrict}）`);
