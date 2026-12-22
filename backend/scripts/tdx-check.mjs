// 檢查 TDX 各個 API 能不能用（只印狀態與一筆範例，不會印出金鑰）
import { getTdxToken } from '../src/transit.js';
const env = process.env;
const token = await getTdxToken(env, fetch);
const near = 'nearby(25.0418%2C121.5440%2C350)';
const paths = [
  ['basic', `/v2/Bus/EstimatedTimeOfArrival/City/Taipei/${encodeURIComponent('藍38')}`],
  ['basic', `/v2/Bus/EstimatedTimeOfArrival/City/NewTaipei/${encodeURIComponent('藍38')}`],
  ['basic', '/v2/Bus/Route/City/Taipei?%24select=RouteUID%2CDepartureStopNameZh%2CDestinationStopNameZh&%24top=2'],
  ['basic', '/v2/Bus/Route/City/NewTaipei?%24top=1'],
  ['advanced', `/v2/Bus/Station/NearBy?%24spatialFilter=${near}`],
  ['advanced', `/v2/Bus/Stop/NearBy?%24spatialFilter=${near}`],
  ['advanced', `/v2/Bus/EstimatedTimeOfArrival/NearBy?%24spatialFilter=${near}`],
  ['basic', '/v2/Bus/Station/City/Taipei?%24top=1'],
  ['basic', `/v2/Bus/Station/City/Taipei?%24spatialFilter=${near}`],
  ['basic', '/v2/Rail/Metro/FirstLastTimetable/TRTC?%24top=2'],
  ['basic', '/v2/Bike/Station/City/NewTaipei?%24top=1'],
  ['basic', '/v2/Bike/Availability/City/NewTaipei?%24top=1'],
];
for (const [kind, p] of paths) {
  const u = `https://tdx.transportdata.tw/api/${kind}${p}${p.includes('?') ? '&' : '?'}%24format=JSON`;
  const r = await fetch(u, { headers: { authorization: `Bearer ${token}`, accept: 'application/json' } });
  const t = await r.text();
  let n = '';
  try { const j = JSON.parse(t); n = Array.isArray(j) ? `${j.length} 筆 ${JSON.stringify(j[0] || null).slice(0, 700)}` : t.slice(0, 300); } catch { n = t.slice(0, 200); }
  console.log(`${r.status} ${kind}${decodeURIComponent(p)}\n    ${n}`);
  await new Promise((s) => setTimeout(s, 1500));
}
