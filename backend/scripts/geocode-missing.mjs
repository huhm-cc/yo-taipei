// 補齊沒有座標的店家：用 OpenStreetMap Nominatim 依「地址」或「名稱＋台北」查座標（每秒 1 筆，遵守使用規範）
import { createDb } from '../src/turso.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const rows = await db.all('SELECT id, name, address FROM places WHERE lat IS NULL OR lng IS NULL');
console.log(`缺座標：${rows.length} 筆`);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
let fixed = 0;
for (const p of rows) {
  for (const q of [p.address, `${p.name} 台北市`].filter(Boolean)) {
    const url = `https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=tw&viewbox=121.45,25.21,121.67,24.96&bounded=1&q=${encodeURIComponent(q)}`;
    const res = await fetch(url, { headers: { 'User-Agent': 'yotaipei/1.0 (https://yotp.huhm.cc/support)', 'Accept-Language': 'zh-TW' } });
    await sleep(1100);
    if (!res.ok) continue;
    const [hit] = await res.json();
    if (hit) {
      await db.execute('UPDATE places SET lat = ?, lng = ?, updated_at = ? WHERE id = ?', [Number(hit.lat), Number(hit.lon), Date.now(), p.id]);
      console.log(`✔ ${p.name} ← ${q}`);
      fixed++;
      break;
    }
  }
}
console.log(`補上 ${fixed} 筆`);
