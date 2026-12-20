// 大眾運輸路線規劃（TDX MaaS routing）＋捷運出口
import { getTdxToken, edgeCached } from './transit.js';
import { bad, HttpError } from './util.js';

const MAAS = 'https://tdx.transportdata.tw/api/maas/routing';

async function readBody(resp) {
  const buf = new Uint8Array(await resp.arrayBuffer());
  let bytes = buf;
  if (buf[0] === 0x1f && buf[1] === 0x8b) {
    const ds = new DecompressionStream('gzip');
    bytes = new Uint8Array(await new Response(new Blob([buf]).stream().pipeThrough(ds)).arrayBuffer());
  }
  return JSON.parse(new TextDecoder().decode(bytes));
}

export async function maasRaw(env, { from, to, depart }, fetchImpl = fetch) {
  const token = await getTdxToken(env, fetchImpl);
  if (!token) throw new HttpError(503, '交通資料服務尚未設定');
  const q = new URLSearchParams({
    origin: `${from.lat},${from.lng}`,
    destination: `${to.lat},${to.lng}`,
    gc: '1.0', top: '5', transit: '3,4,5,6,7,8,9', transfer_time: '0,60',
    depart: depart || new Date(Date.now() + 8 * 3600_000).toISOString().slice(0, 19),
    first_mile_mode: '0', first_mile_time: '15', last_mile_mode: '0', last_mile_time: '15',
  });
  const resp = await fetchImpl(`${MAAS}?${q}`, { headers: { authorization: `Bearer ${token}`, accept: 'application/json', 'accept-encoding': 'gzip' }, signal: AbortSignal.timeout(20_000) });
  if (!resp.ok) throw new HttpError(503, `路線規劃服務暫時無法使用（${resp.status}）`);
  return readBody(resp);
}

function shape(v, depth = 0) {
  if (depth > 7) return '…';
  if (Array.isArray(v)) return v.length ? [shape(v[0], depth + 1), `len=${v.length}`] : [];
  if (v && typeof v === 'object') return Object.fromEntries(Object.entries(v).map(([k, x]) => [k, shape(x, depth + 1)]));
  return typeof v === 'string' ? v.slice(0, 60) : v;
}

export async function probe({ env, url }) {
  const token = await getTdxToken(env, fetch);
  const q = url.searchParams.get('q') || '';
  const resp = await fetch(`${MAAS}?${q}`, { headers: { authorization: `Bearer ${token}`, accept: 'application/json', 'accept-encoding': 'gzip' }, signal: AbortSignal.timeout(20_000) });
  if (!resp.ok) return { status: resp.status, body: (await resp.text()).slice(0, 3000) };
  const d = await readBody(resp);
  if (url.searchParams.get('full')) return d?.data?.routes?.[Number(url.searchParams.get('full')) - 1] ?? d;
  return shape(d);
}
