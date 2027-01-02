// 大眾運輸路線規劃（TDX MaaS）：轉乘、路線、站名、進出站口、步行距離
import { getTdxToken, edgeCached } from './transit.js';
import { bad, HttpError } from './util.js';
import { planLocal } from './local-routing.js';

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

/** 台北時間 YYYY-MM-DDTHH:MM:SS */
function taipeiTime(ms) {
  return new Date(ms + 8 * 3600_000).toISOString().slice(0, 19);
}

/** TDX 規劃服務出錯時休息一陣子（同機房共用），不要每次都去撞、把即時到站的額度用完 */
let maasDownUntil = 0;
const DOWN = new Request('https://yotaipei.cache/maas-down');
async function maasDown() {
  if (Date.now() < maasDownUntil) return true;
  try { const hit = await globalThis.caches?.default?.match(DOWN); if (hit) { maasDownUntil = Date.now() + 60_000; return true; } } catch { /* ignore */ }
  return false;
}
async function markDown(sec) {
  maasDownUntil = Date.now() + sec * 1000;
  try { await globalThis.caches?.default?.put(DOWN, new Response('1', { headers: { 'cache-control': `max-age=${sec}` } })); } catch { /* ignore */ }
}

async function maas(env, { from, to, depart }) {
  const token = await getTdxToken(env, fetch);
  if (!token) throw new HttpError(503, '交通資料服務尚未設定', 'no_tdx');
  const q = new URLSearchParams({
    origin: `${from.lat.toFixed(6)},${from.lng.toFixed(6)}`,
    destination: `${to.lat.toFixed(6)},${to.lng.toFixed(6)}`,
    gc: '1.0', top: '3', transit: '3,4,5,6,7,8,9', transfer_time: '0,60', depart,
    first_mile_mode: '0', first_mile_time: '15', last_mile_mode: '0', last_mile_time: '15',
  });
  const resp = await fetch(`${MAAS}?${q}`, { headers: { authorization: `Bearer ${token}`, accept: 'application/json', 'accept-encoding': 'gzip' }, signal: AbortSignal.timeout(8_000) });
  if (!resp.ok) { await markDown(resp.status === 429 ? 60 : 1800); throw new HttpError(503, `路線規劃服務暫時無法使用（${resp.status}）`, 'maas'); }
  return readBody(resp);
}

const MODE = {
  mrt: ['metro', '捷運'], metro: ['metro', '捷運'], subway: ['metro', '捷運'], bus: ['bus', '公車'], citybus: ['bus', '公車'], intercitybus: ['bus', '客運'],
  highwaybus: ['bus', '客運'], tra: ['train', '台鐵'], train: ['train', '台鐵'], regionaltrain: ['train', '台鐵'], intercitytrain: ['train', '台鐵'],
  thsr: ['hsr', '高鐵'], highspeedtrain: ['hsr', '高鐵'], lrt: ['lrt', '輕軌'], lightrail: ['lrt', '輕軌'], ferry: ['ferry', '渡輪'], gondola: ['gondola', '纜車'],
  aerialway: ['gondola', '纜車'], airport: ['metro', '機場捷運'], bike: ['bike', 'YouBike'], bicycle: ['bike', 'YouBike'],
};

function modeOf(t) {
  const keys = [t?.category, t?.mode, t?.type].filter(Boolean).map((x) => String(x).toLowerCase().replace(/[^a-z]/g, ''));
  for (const k of keys) if (MODE[k]) return MODE[k];
  if (/機場/.test(t?.name || '')) return ['metro', '機場捷運'];
  return ['bus', t?.mode || '大眾運輸'];
}

/** 「台北車站台北車站 M1」→「台北車站 M1」 */
function cleanName(n) {
  let s = String(n || '').trim();
  for (let len = Math.floor(s.length / 2); len >= 2; len--) {
    const a = s.slice(0, len);
    if (s.slice(len).startsWith(a)) { s = s.slice(len); break; }
  }
  return s;
}

const place = (p, time) => ({
  name: p?.name ? cleanName(p.name) : null,
  kind: p?.type || null, // place / entrance / exit / station / stop
  lat: p?.location?.lat ?? null,
  lng: p?.location?.lng ?? null,
  time: time ? String(time).slice(11, 16) : null,
});

const exitLabel = (n) => {
  const m = /(出口|入口|M)\s*([0-9A-Za-z\-]+)/.exec(n || '');
  return m ? `${m[1] === 'M' ? 'M' : ''}${m[2]}` : null;
};

function mapRoute(r, { fromName, toName }) {
  const secs = Array.isArray(r.sections) ? r.sections : [];
  const steps = [];
  let walkM = 0;
  let fare = 0;
  let fareKnown = false;
  secs.forEach((s, i) => {
    const dur = Math.max(1, Math.round((s.travelSummary?.duration || 0) / 60));
    const dist = Math.round(s.travelSummary?.length || 0);
    const from = place(s.departure?.place, s.departure?.time);
    const to = place(s.arrival?.place, s.arrival?.time);
    if (i === 0 && !from.name) from.name = fromName || '出發地';
    if (i === secs.length - 1 && !to.name) to.name = toName || '目的地';
    if (s.type === 'transit') {
      const t = s.transport || {};
      const [mode, modeZh] = modeOf(t);
      const stops = (s.intermediateStops || []).map((x) => place(x.departure?.place || x.arrival?.place, x.departure?.time || x.arrival?.time));
      if (Number.isFinite(t.fareTW) && t.fareTW > 0) { fare += t.fareTW; fareKnown = true; }
      steps.push({
        kind: 'ride', mode, modeZh,
        line: t.shortName || t.name || t.number || modeZh,
        lineLong: t.longName || null,
        color: t.route_color ? `#${String(t.route_color).replace('#', '')}` : null,
        headsign: t.headsign || null,
        from, to, stops, stopCount: stops.length + 1,
        minutes: dur, meters: dist || null,
        text: `搭${modeZh}${t.shortName || t.name ? ` ${t.shortName || t.name}` : ''}${t.headsign ? `（往${t.headsign}）` : ''}，坐 ${stops.length + 1} 站到「${to.name}」`,
      });
    } else if (s.type === 'pedestrian-station') {
      // 進站、出站、站內轉乘
      let text;
      let sub;
      if (to.kind === 'exit') { sub = 'exit'; text = `從「${to.name}」出站`; }
      else if (from.kind === 'entrance') { sub = 'enter'; text = `從「${from.name}」進站`; }
      else { sub = 'transfer'; text = `在「${from.name || to.name}」站內轉乘`; }
      steps.push({ kind: 'station', sub, exit: exitLabel(to.kind === 'exit' ? to.name : from.name), from, to, minutes: dur, meters: null, text });
    } else {
      walkM += dist;
      const target = to.kind === 'entrance' ? `「${to.name}」入口` : to.kind === 'exit' ? `「${to.name}」` : `「${to.name}」`;
      const lead = from.kind === 'exit' ? `出站後從「${from.name}」` : '';
      const km = dist >= 1000 ? `${(dist / 1000).toFixed(1)} 公里` : `${dist} 公尺`;
      steps.push({ kind: 'walk', mode: s.transport?.mode === 'bicycle' ? 'bike' : 'walk', from, to, minutes: dur, meters: dist, text: `${lead}步行 ${km}（約 ${dur} 分）到${target}` });
    }
  });
  // 合併相鄰的步行
  const merged = [];
  for (const st of steps) {
    const prev = merged[merged.length - 1];
    if (prev && prev.kind === 'walk' && st.kind === 'walk') { prev.minutes += st.minutes; prev.meters += st.meters; prev.to = st.to; prev.text = `步行 ${prev.meters} 公尺（約 ${prev.minutes} 分）到「${st.to.name}」`; } else merged.push(st);
  }
  const rides = merged.filter((x) => x.kind === 'ride');
  return {
    minutes: Math.round((r.travel_time || 0) / 60),
    start: String(r.start_time || '').slice(11, 16),
    end: String(r.end_time || '').slice(11, 16),
    transfers: r.transfers ?? Math.max(0, rides.length - 1),
    walkMeters: walkM,
    fare: fareKnown ? fare : null,
    summary: rides.length ? rides.map((x) => x.line).join(' → ') : '步行',
    modes: [...new Set(rides.map((x) => x.mode))],
    steps: merged,
  };
}

const n = (v) => { const x = Number(v); return Number.isFinite(x) ? x : null; };

/** GET /api/route?flat&flng&tlat&tlng&fromName&toName&depart(HH:MM，選填) */
export async function planRoute({ env, url }) {
  const sp = url.searchParams;
  const from = { lat: n(sp.get('flat')), lng: n(sp.get('flng')) };
  const to = { lat: n(sp.get('tlat')), lng: n(sp.get('tlng')) };
  if ([from.lat, from.lng, to.lat, to.lng].some((x) => x === null)) throw bad('缺少起點或終點位置');
  if (Math.abs(from.lat - to.lat) < 0.0004 && Math.abs(from.lng - to.lng) < 0.0004) throw bad('你已經在目的地附近了');
  const fromName = String(sp.get('fromName') || '目前位置').slice(0, 60);
  const toName = String(sp.get('toName') || '目的地').slice(0, 60);
  let departMs = Date.now();
  const hm = /^(\d{1,2}):(\d{2})$/.exec(sp.get('depart') || '');
  if (hm) {
    const today = taipeiTime(Date.now()).slice(0, 10);
    departMs = Date.parse(`${today}T${hm[1].padStart(2, '0')}:${hm[2]}:00+08:00`);
    if (departMs < Date.now() - 3600_000) departMs += 86_400_000;
  }
  const depart = taipeiTime(Math.ceil(departMs / 120_000) * 120_000);
  const key = `route:${from.lat.toFixed(4)},${from.lng.toFixed(4)}>${to.lat.toFixed(4)},${to.lng.toFixed(4)}@${depart}`;
  const raw = await maasDown() ? null : await edgeCached(key, 240, () => maas(env, { from, to, depart })).catch(() => null);
  const seen = new Set();
  const routes = (raw?.data?.routes || raw?.routes || []).map((r) => mapRoute(r, { fromName, toName })).filter((r) => {
    if (!r.steps.length) return false;
    // 只差在終點站方向（例如往北投／往淡水）的視為同一種走法
    const key = r.steps.map((s) => `${s.kind}:${s.line || ''}:${s.from.name || ''}>${s.to.name || ''}`).join('|');
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
  let estimated = false;
  if (!routes.length) {
    // 交通部的規劃服務沒有結果或故障：用資料庫裡的捷運與公車站序自己算
    const minuteOfDay = Number(depart.slice(11, 13)) * 60 + Number(depart.slice(14, 16));
    const own = await planLocal(env, { from, to, fromName, toName, minuteOfDay }).catch((e) => { console.error('planLocal', e?.message); return []; });
    routes.push(...own);
    estimated = own.length > 0;
  }
  if (!routes.length) {
    // 很近的地方：直接給步行路線
    const R = 6371000;
    const toR = (d) => (d * Math.PI) / 180;
    const a = Math.sin(toR(to.lat - from.lat) / 2) ** 2 + Math.cos(toR(from.lat)) * Math.cos(toR(to.lat)) * Math.sin(toR(to.lng - from.lng) / 2) ** 2;
    const straight = 2 * R * Math.asin(Math.sqrt(a));
    if (straight > 2500) throw new HttpError(404, '找不到大眾運輸路線。如果是深夜，捷運和公車可能已經收班，請換個出發時間再試', 'no_route');
    const meters = Math.round(straight * 1.3);
    const minutes = Math.max(1, Math.round(meters / 75));
    const startMs = Date.parse(`${depart}+08:00`);
    const hhmm = (ms) => taipeiTime(ms).slice(11, 16);
    const km = meters >= 1000 ? `${(meters / 1000).toFixed(1)} 公里` : `${meters} 公尺`;
    routes.push({
      minutes, start: hhmm(startMs), end: hhmm(startMs + minutes * 60_000), transfers: 0, walkMeters: meters, fare: 0, summary: '步行', modes: ['walk'],
      steps: [{ kind: 'walk', mode: 'walk', from: { name: fromName, lat: from.lat, lng: from.lng, time: hhmm(startMs) }, to: { name: toName, lat: to.lat, lng: to.lng, time: hhmm(startMs + minutes * 60_000) }, minutes, meters, text: `距離很近，步行約 ${km}（約 ${minutes} 分）就到「${toName}」` }],
    });
  }
  return { from: { ...from, name: fromName }, to: { ...to, name: toName }, depart: depart.slice(11, 16), estimated, routes };
}

export const _test = { mapRoute, cleanName };
