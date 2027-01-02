// 重算 /guide 指南頁的清單並存進 Turso（不打包 APK、不部署網站）
// 用法：TURSO_DATABASE_URL=… TURSO_AUTH_TOKEN=… node scripts/build-guides.mjs
import { createDb } from '../src/turso.js';
import { buildGuides, SPOTS } from '../src/guide-pages.js';

const db = createDb({ TURSO_DATABASE_URL: process.env.TURSO_DATABASE_URL, TURSO_AUTH_TOKEN: process.env.TURSO_AUTH_TOKEN });
const { index, indexEn, stations } = await buildGuides(db, process.env);
for (const s of SPOTS) console.log(`${s.zh}：${index[s.id].join(' ') || '（資料不足，不建立頁面）'}`);
console.log(`指南頁 ${Object.values(index).flat().length} 個，英文 ${Object.values(indexEn).flat().length} 個，捷運站 ${stations} 個`);
