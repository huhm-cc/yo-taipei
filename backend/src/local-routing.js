// 自己算的大眾運輸路線：只用資料庫裡的捷運車站與公車站序，不呼叫 TDX。
// 時間是估計值（站距、平均候車），不是時刻表。輸出格式和 routing.js 的 mapRoute 一樣。
import { createDb } from './turso.js';
import { getLines, METRO_LINES } from './transit.js';

const WALK = 75; // 公尺／分
const DETOUR = 1.3; // 直線距離換算實際步行
const BUS_STOP_MIN = 1.7; // 公車每站平均分鐘
const BUS_WAIT = 7;
const MRT_WAIT = 4;
const CHANGE = 4; // 站內轉乘走路
const BUS_R = 500;
const MRT_R = 1500;

const norm = (s) => String(s || '').replace(/臺/g, '台').replace(/^捷運/, '').replace(/[（(].*$/, '').replace(/站$/, '').trim();
const dist = (a, b) => {
  const r = Math.PI / 180;
  const x = (b.lng - a.lng) * r * Math.cos(((a.lat + b.lat) / 2) * r);
  const y = (b.lat - a.lat) * r;
  return Math.sqrt(x * x + y * y) * 6371000;
};
const walkM = (a, b) => Math.round(dist(a, b) * DETOUR);
const walkMin = (m) => Math.max(1, Math.round(m / WALK));

/** 捷運營運走法：支線（新北投、小碧潭）自成一線，中和新蘆線拆成迴龍、蘆洲兩種 */
export function buildRuns(lines) {
  const runs = [];
  for (const l of lines) {
    const st = l.stations.filter((s) => Number.isFinite(s.lat) && Number.isFinite(s.lng));
    const num = (s) => Number(/\d+/.exec(s.id)?.[0]);
    const branch = st.filter((s) => /[A-Z]$/.test(s.id));
    const main = st.filter((s) => !branch.includes(s)).sort((a, b) => num(a) - num(b));
    if (l.id === 'O') {
      const trunk = main.filter((s) => num(s) <= 12);
      runs.push({ line: 'O', stations: main.filter((s) => num(s) < 50) });
      const lu = main.filter((s) => num(s) >= 50);
      if (lu.length) runs.push({ line: 'O', stations: [...trunk, ...lu] });
    } else if (main.length > 1) runs.push({ line: l.id, stations: main });
    for (const b of branch) {
      const at = main.find((s) => `${s.id}A` === b.id);
      if (at) runs.push({ line: l.id, stations: [at, b] });
    }
  }
  return runs;
}

/** 多起點最短路徑：sources / targets 是 Map(站名 → 分鐘)；回傳 { min, source, target, rides:[{run,from,to}] } */
export function metroPath(runs, sources, targets) {
  const best = new Map(); // key 'run:idx'
  const queue = [];
  const push = (key, min, prev) => { if (min < (best.get(key)?.min ?? 1e9) - 1e-9) { best.set(key, { min, prev }); queue.push([min, key]); } };
  const byName = new Map();
  runs.forEach((r, ri) => r.stations.forEach((s, i) => { const k = norm(s.nameZh); if (!byName.has(k)) byName.set(k, []); byName.get(k).push(`${ri}:${i}`); }));
  for (const [name, min] of sources) for (const key of byName.get(name) || []) push(key, min + MRT_WAIT, null);
  const done = new Set();
  let end = null;
  while (queue.length) {
    let bi = 0;
    for (let i = 1; i < queue.length; i++) if (queue[i][0] < queue[bi][0]) bi = i;
    const [min, key] = queue.splice(bi, 1)[0];
    if (done.has(key)) continue;
    done.add(key);
    if (end && min >= end.min) break;
    const [ri, i] = key.split(':').map(Number);
    const st = runs[ri].stations[i];
    const name = norm(st.nameZh);
    const last = targets.get(name);
    if (last !== undefined && best.get(key).prev && (!end || min + last < end.min)) end = { min: min + last, key };
    for (const j of [i - 1, i + 1]) {
      const to = runs[ri].stations[j];
      if (to) push(`${ri}:${j}`, min + 0.5 + (dist(st, to) * 1.15) / 560, key); // 約 34 km/h 加停靠
    }
    for (const other of byName.get(name)) if (other !== key) push(other, min + CHANGE + MRT_WAIT, key);
  }
  if (!end) return null;
  const path = [];
  for (let k = end.key; k; k = best.get(k).prev) path.unshift(k.split(':').map(Number));
  const rides = [];
  for (const [ri, i] of path) {
    const r = rides[rides.length - 1];
    if (r && r.run === ri) r.to = i; else rides.push({ run: ri, from: i, to: i });
  }
  const used = rides.filter((r) => r.from !== r.to);
  if (!used.length) return null;
  const nameAt = (r, i) => norm(runs[r.run].stations[i].nameZh);
  return { min: end.min, source: nameAt(used[0], used[0].from), target: nameAt(used[used.length - 1], used[used.length - 1].to), rides: used };
}

/** 只在特定日子、時段開或要另外購票的車，不拿來規劃 */
const SPECIAL = /觀光巴士|通勤|跳蛙|預約|假日|夜間|先導/;

/** 附近站牌經過的公車：每條路線方向取最近的一站 */
async function busAround(db, p) {
  const dLat = BUS_R / 111_000; const dLng = BUS_R / 100_600;
  const rows = await db.all('SELECT uid, route, dir, city, name, lat, lng, to_zh FROM bus_stops WHERE lat BETWEEN ? AND ? AND lng BETWEEN ? AND ? LIMIT 2000', [p.lat - dLat, p.lat + dLat, p.lng - dLng, p.lng + dLng]);
  const m = new Map();
  for (const r of rows) {
    if (SPECIAL.test(r.route)) continue;
    const d = dist(p, r);
    const k = `${r.city}|${r.route}|${r.dir}`;
    if (d <= BUS_R && (!m.has(k) || d < m.get(k).d)) m.set(k, { ...r, d });
  }
  return [...m.values()].sort((a, b) => a.d - b.d).slice(0, 45);
}

const hhmm = (min) => { const x = Math.round(min) % 1440; return `${String(Math.floor(x / 60)).padStart(2, '0')}:${String(x % 60).padStart(2, '0')}`; };

/** 把一段段行程組成前端要的路線；t 是出發時的「當天第幾分鐘」 */
function assemble(legs, t0, from, to) {
  let t = t0;
  let walk = 0;
  const steps = [];
  const pt = (p, at) => ({ name: p.name, kind: p.kind || null, lat: p.lat ?? null, lng: p.lng ?? null, time: hhmm(at) });
  for (const l of legs) {
    if (l.kind === 'walk') {
      if (l.m < 30) continue;
      const min = walkMin(l.m);
      walk += l.m;
      const km = l.m >= 1000 ? `${(l.m / 1000).toFixed(1)} 公里` : `${l.m} 公尺`;
      steps.push({ kind: 'walk', mode: 'walk', from: pt(l.from, t), to: pt(l.to, t + min), minutes: min, meters: l.m, text: `步行約 ${km}（約 ${min} 分）到「${l.to.name}」` });
      t += min;
    } else if (l.kind === 'change') {
      steps.push({ kind: 'station', sub: 'transfer', exit: null, from: pt(l.at, t), to: pt(l.at, t + CHANGE), minutes: CHANGE, meters: null, text: `在「${l.at.name}」站內轉乘` });
      t += CHANGE;
    } else {
      t += l.wait;
      const min = Math.max(1, Math.round(l.min));
      steps.push({
        kind: 'ride', mode: l.mode, modeZh: l.modeZh, line: l.line, lineLong: null, color: l.color || null, headsign: l.headsign || null,
        from: pt(l.from, t), to: pt(l.to, t + min), stops: l.stops.map((s) => ({ name: s, kind: 'stop', lat: null, lng: null, time: null })), stopCount: l.stops.length + 1,
        minutes: min, meters: null, text: `搭${l.modeZh} ${l.line}${l.headsign ? `（往${l.headsign}）` : ''}，坐 ${l.stops.length + 1} 站到「${l.to.name}」`,
      });
      t += min;
    }
  }
  const rides = steps.filter((s) => s.kind === 'ride');
  return {
    minutes: Math.max(1, Math.round(t - t0)), start: hhmm(t0), end: hhmm(t), transfers: Math.max(0, rides.length - 1), walkMeters: walk, fare: rides.length ? null : 0,
    summary: rides.length ? rides.map((r) => r.line).join(' → ') : '步行', modes: rides.length ? [...new Set(rides.map((r) => r.mode))] : ['walk'], steps, estimated: true,
  };
}

/** 回傳路線陣列（可能是空的） */
export async function planLocal(env, { from, to, fromName, toName, minuteOfDay }) {
  const db = createDb(env);
  const A = { ...from, name: fromName };
  const B = { ...to, name: toName };
  const direct = walkM(A, B);
  const found = [];
  if (direct <= 2500) found.push([{ kind: 'walk', from: A, to: B, m: direct }]);

  const mrtOpen = minuteOfDay >= 355 || minuteOfDay <= 10;
  const busOpen = minuteOfDay >= 330 && minuteOfDay <= 1380;
  const [{ lines }, nearA, nearB] = await Promise.all([
    getLines(env).catch(() => ({ lines: [] })),
    busOpen ? busAround(db, A).catch(() => []) : [], busOpen ? busAround(db, B).catch(() => []) : [],
  ]);
  const runs = mrtOpen ? buildRuns(lines) : [];
  const station = new Map();
  for (const r of runs) for (const s of r.stations) station.set(norm(s.nameZh), { name: `${s.nameZh.replace(/站$/, '')}站`, lat: s.lat, lng: s.lng, kind: 'station' });

  // 公車站序
  const keys = [...new Map([...nearA, ...nearB].map((r) => [`${r.city}|${r.route}`, r])).values()];
  const seqs = new Map();
  for (let i = 0; i < keys.length; i += 40) {
    const part = keys.slice(i, i + 40);
    const rows = await db.all(`SELECT city, route, json FROM bus_routes WHERE ${part.map(() => '(city = ? AND route = ?)').join(' OR ')}`, part.flatMap((r) => [r.city, r.route])).catch(() => []);
    for (const r of rows) { try { seqs.set(`${r.city}|${r.route}`, JSON.parse(r.json)); } catch { /* 略過壞資料 */ } }
  }
  const ride = (r, i, j, on, off) => { // 同一條路線第 i 站坐到第 j 站
    const dir = seqs.get(`${r.city}|${r.route}`)[r.dir];
    return { kind: 'ride', mode: 'bus', modeZh: '公車', line: r.route, headsign: dir.to || r.to_zh, wait: BUS_WAIT, min: (j - i) * BUS_STOP_MIN, from: on || { name: dir.stops[i][1], kind: 'stop' }, to: off || { name: dir.stops[j][1], kind: 'stop' }, stops: dir.stops.slice(i + 1, j).map((s) => s[1]) };
  };
  const stopsOf = (r) => seqs.get(`${r.city}|${r.route}`)?.[r.dir]?.stops || [];
  const at = (r) => stopsOf(r).findIndex((s) => s[0] === r.uid);
  const pos = (r) => ({ name: r.name, lat: r.lat, lng: r.lng, kind: 'stop' });

  // 從起點搭一班公車能到的站、搭一班公車能到終點的站（同名只留最快的）
  const out = new Map(); const into = new Map();
  for (const r of nearA) {
    const i = at(r); if (i < 0) continue;
    const s = stopsOf(r);
    for (let j = i + 1; j < s.length; j++) {
      const min = walkMin(walkM(A, r)) + BUS_WAIT + (j - i) * BUS_STOP_MIN;
      if (min < (out.get(s[j][1])?.min ?? 1e9)) out.set(s[j][1], { r, i, j, min });
    }
  }
  for (const r of nearB) {
    const j = at(r); if (j < 0) continue;
    const s = stopsOf(r);
    for (let i = 0; i < j; i++) {
      const min = BUS_WAIT + (j - i) * BUS_STOP_MIN + walkMin(walkM(r, B));
      if (min < (into.get(s[i][1])?.min ?? 1e9)) into.set(s[i][1], { r, i, j, min });
    }
  }

  // 直達公車
  const byKey = new Map(nearA.map((r) => [`${r.city}|${r.route}|${r.dir}`, r]));
  const directs = [];
  for (const b of nearB) {
    const a = byKey.get(`${b.city}|${b.route}|${b.dir}`);
    if (!a) continue;
    const i = at(a); const j = at(b);
    if (i < 0 || j <= i) continue;
    directs.push({ min: walkMin(walkM(A, a)) + (j - i) * BUS_STOP_MIN + walkMin(walkM(b, B)), legs: [{ kind: 'walk', from: A, to: pos(a), m: walkM(A, a) }, ride(a, i, j, pos(a), pos(b)), { kind: 'walk', from: pos(b), to: B, m: walkM(b, B) }] });
  }
  directs.sort((a, b) => a.min - b.min).slice(0, 3).forEach((d) => found.push(d.legs));

  // 公車轉公車（同一個站名換車）
  let bb = null;
  for (const [name, a] of out) {
    const b = into.get(name);
    if (b && b.r.route !== a.r.route && a.j - a.i > 1 && b.j - b.i > 1 && a.min + b.min < (bb?.min ?? 1e9)) bb = { min: a.min + b.min, a, b };
  }
  if (bb && (!directs.length || bb.min + 8 < directs[0].min + BUS_WAIT)) found.push([{ kind: 'walk', from: A, to: pos(bb.a.r), m: walkM(A, bb.a.r) }, ride(bb.a.r, bb.a.i, bb.a.j, pos(bb.a.r)), ride(bb.b.r, bb.b.i, bb.b.j, null, pos(bb.b.r)), { kind: 'walk', from: pos(bb.b.r), to: B, m: walkM(bb.b.r, B) }]);

  // 捷運：先算走路到站的，再算用公車接駁的
  if (runs.length) {
    const walkTo = (p) => {
      const m = new Map();
      const all = [...station].map(([k, s]) => [k, walkM(p, s)]).sort((a, b) => a[1] - b[1]);
      all.filter((x, i) => x[1] <= MRT_R * DETOUR || i === 0 && x[1] <= 3000).slice(0, 6).forEach(([k, m2]) => m.set(k, { min: walkMin(m2), m: m2 }));
      return m;
    };
    const wa = walkTo(A); const wb = walkTo(B);
    const feeder = (walks, buses) => { // 站名帶「捷運○○站」的公車站當接駁
      const m = new Map(walks);
      for (const [name, x] of buses) {
        const k = norm(/捷運([^(（]+?)站/.exec(name)?.[1] || '');
        if (station.has(k) && x.min + 2 < (m.get(k)?.min ?? 1e9)) m.set(k, { min: x.min + 2, bus: x });
      }
      return m;
    };
    const mins = (m) => new Map([...m].map(([k, v]) => [k, v.min]));
    for (const [src, dst] of [[wa, wb], [feeder(wa, out), feeder(wb, into)]]) {
      const p = metroPath(runs, mins(src), mins(dst));
      if (!p) continue;
      const legs = [];
      const s = src.get(p.source); const d = dst.get(p.target);
      const S = station.get(p.source); const D = station.get(p.target);
      if (s.bus) legs.push({ kind: 'walk', from: A, to: pos(s.bus.r), m: walkM(A, s.bus.r) }, ride(s.bus.r, s.bus.i, s.bus.j, pos(s.bus.r))); else legs.push({ kind: 'walk', from: A, to: S, m: s.m });
      p.rides.forEach((x, n) => {
        const run = runs[x.run]; const st = run.stations; const step = x.to > x.from ? 1 : -1;
        const mid = []; let min = 0;
        for (let i = x.from; i !== x.to; i += step) { min += 0.5 + (dist(st[i], st[i + step]) * 1.15) / 560; if (i !== x.from) mid.push(st[i].nameZh); }
        const line = METRO_LINES.find((l) => l.id === run.line);
        // 同一條線有兩種終點、兩種都到得了就都寫
        const heads = runs.filter((o) => { if (o.line !== run.line) return false; const a = o.stations.indexOf(st[x.from]); const b = o.stations.indexOf(st[x.to]); return a >= 0 && b >= 0 && (b - a) * step > 0; })
          .map((o) => (step > 0 ? o.stations[o.stations.length - 1] : o.stations[0]).nameZh);
        const f = station.get(norm(st[x.from].nameZh)); const g = station.get(norm(st[x.to].nameZh));
        if (n) legs.push({ kind: 'change', at: f });
        legs.push({ kind: 'ride', mode: 'metro', modeZh: '捷運', line: line?.nameZh || run.line, color: line?.color, headsign: [...new Set(heads)].join('／'), wait: MRT_WAIT, min, from: f, to: g, stops: mid });
      });
      if (d.bus) legs.push(ride(d.bus.r, d.bus.i, d.bus.j, null, pos(d.bus.r)), { kind: 'walk', from: pos(d.bus.r), to: B, m: walkM(d.bus.r, B) }); else legs.push({ kind: 'walk', from: D, to: B, m: d.m });
      found.push(legs);
    }
  }

  const seen = new Set();
  return found.map((legs) => assemble(legs, minuteOfDay, A, B))
    .sort((a, b) => a.minutes + a.transfers * 5 - (b.minutes + b.transfers * 5))
    .filter((r, _, all) => {
      const k = r.summary + r.steps.filter((s) => s.kind === 'ride').map((s) => s.from.name + s.to.name).join();
      if (seen.has(k) || r.minutes > all[0].minutes * 2 + 15) return false;
      seen.add(k);
      return true;
    }).slice(0, 4);
}
