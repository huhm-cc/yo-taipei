// 由 data.mjs 產生 database/seed.sql
// 用法：node database/seed/build.mjs
import { writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import { districts, spots, coupons, events, ads, posts } from './data.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const BASE = Date.parse('2026-12-19T00:00:00Z');

const q = (v) => {
  if (v === null || v === undefined) return 'NULL';
  if (typeof v === 'number') return String(v);
  return `'${String(v).replace(/'/g, "''")}'`;
};
const row = (vals) => `(${vals.map(q).join(', ')})`;

const out = [];
out.push('-- 遊台北 YoTaipei 種子資料（由 database/seed/build.mjs 產生，請勿手動編輯）');
out.push('-- 可重複執行：全部使用 INSERT OR IGNORE');
out.push('');

out.push('INSERT OR IGNORE INTO districts (id, name_zh, name_en, sort_order, lat, lng) VALUES');
out.push(districts.map((d) => row([d.id, d.nameZh, d.nameEn, d.sort, d.lat, d.lng])).join(',\n') + ';');
out.push('');

out.push('INSERT OR IGNORE INTO spots (id, district_id, category, name_zh, name_en, desc_zh, desc_en, address_zh, address_en, hours_zh, hours_en, transport_zh, transport_en, tags, indoor, lat, lng, icon, rating, price_level, created_at) VALUES');
out.push(spots.map((s, i) => row([s.id, s.d, s.c, s.zh, s.en, s.dzh, s.den, s.azh, s.aen, s.hzh, s.hen, s.tzh, s.ten, s.tags, s.indoor, s.lat, s.lng, s.icon, s.r, s.p, BASE + i * 1000])).join(',\n') + ';');
out.push('');

out.push('INSERT OR IGNORE INTO coupons (id, merchant_zh, merchant_en, district_id, spot_id, title_zh, title_en, desc_zh, desc_en, discount_label, valid_until, stock, active, created_at) VALUES');
out.push(coupons.map((c, i) => row([...c, 1, BASE + i * 1000])).join(',\n') + ';');
out.push('');

out.push('INSERT OR IGNORE INTO events (id, district_id, title_zh, title_en, desc_zh, desc_en, venue_zh, venue_en, start_date, end_date, tags, created_at) VALUES');
out.push(events.map((e, i) => row([...e, BASE + i * 1000])).join(',\n') + ';');
out.push('');

// 官方帳號（key_hash 為隨機值，無法被登入，只用來擁有示範內容）
out.push("INSERT OR IGNORE INTO users (id, key_hash, nickname, created_at, last_seen) VALUES");
out.push(row(['yotaipei-official', 'locked-official-account-0000000000000000000000000000000000000000', '包仔官方', BASE, BASE]) + ';');
out.push('');

out.push('INSERT OR IGNORE INTO posts (id, user_id, nickname, title, content, district_id, tag, sticker, image_url, spot_id, like_count, comment_count, hidden, created_at, updated_at) VALUES');
out.push(posts.map((p, i) => row([...p, 0, 0, 0, BASE + i * 60000, BASE + i * 60000])).join(',\n') + ';');
out.push('');

const DAY = 86400000;
out.push('INSERT OR IGNORE INTO ads (id, user_id, merchant_name, district_id, category, headline, description, offer_text, contact_email, plan_days, status, starts_at, ends_at, impressions, clicks, created_at, reviewed_at) VALUES');
out.push(ads.map((a, i) => row([a[0], 'yotaipei-official', a[1], a[2], a[3], a[4], a[5], a[6], a[7], 30, 'approved', BASE, BASE + 365 * DAY, 0, 0, BASE + i * 1000, BASE])).join(',\n') + ';');
out.push('');

writeFileSync(join(here, '..', 'seed.sql'), out.join('\n'), 'utf8');
console.log(`seed.sql: ${districts.length} districts, ${spots.length} spots, ${coupons.length} coupons, ${events.length} events, ${posts.length} posts, ${ads.length} ads`);
