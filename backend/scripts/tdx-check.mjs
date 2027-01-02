// 檢查 TDX 路線規劃能不能用（只印狀態與回應開頭，不會印出金鑰）
import { getTdxToken } from '../src/transit.js';
const token = await getTdxToken(process.env, fetch);
const t = new Date(Date.now() + 8 * 3600_000 + 300_000).toISOString().slice(0, 19);
const base = { origin: '25.047800,121.517000', destination: '25.033900,121.564500', gc: '1.0', top: '3', transit: '3,4,5,6,7,8,9', transfer_time: '0,60', depart: t, first_mile_mode: '0', first_mile_time: '15', last_mile_mode: '0', last_mile_time: '15' };
const cases = { 現在的參數: base, 'gc=0': { ...base, gc: '0' }, 'top=1': { ...base, top: '1', transit: '5,6' }, 明早: { ...base, depart: new Date(Date.now() + 32 * 3600_000).toISOString().slice(0, 10) + 'T09:00:00' } };
for (const [name, p] of Object.entries(cases)) {
  const r = await fetch(`https://tdx.transportdata.tw/api/maas/routing?${new URLSearchParams(p)}`, { headers: { authorization: `Bearer ${token}`, accept: 'application/json' } });
  const b = await r.text();
  console.log(`${r.status} ${name}（${r.headers.get('content-type')}）\n    ${b.slice(0, 400)}`);
  await new Promise((s) => setTimeout(s, 20_000));
}
