import { isOpenAt } from './hours.js';
// AI 智慧行程規劃
//  1) 有 NVIDIA_API_KEY → 呼叫 NVIDIA NIM（OpenAI 相容）nvidia/nemotron-3.5-lightning-30b-a3b
//  2) 失敗或未設定 → 內建規則引擎（依行政區聚類、興趣、同行夥伴與降雨機率排程）
import { seededRandom, splitTags } from './util.js';

export const DEFAULT_MODEL = 'nvidia/nemotron-3.5-lightning-30b-a3b';
const NVIDIA_URL = 'https://integrate.api.nvidia.com/v1/chat/completions';

export const COMPANIONS = ['solo', 'couple', 'family', 'friends', 'senior'];
export const INTERESTS = ['heritage', 'nightmarket', 'trail', 'rainy', 'food', 'art', 'shopping', 'view'];

const COMPANION_ZH = { solo: '獨旅', couple: '情侶', family: '親子', friends: '朋友', senior: '長輩同行' };
const COMPANION_EN = { solo: 'solo trip', couple: 'couple', family: 'family with kids', friends: 'friends', senior: 'with seniors' };
const INTEREST_ZH = { heritage: '古蹟', nightmarket: '夜市', trail: '步道', rainy: '雨天備案', food: '美食', art: '藝文', shopping: '購物', view: '夜景' };
const INTEREST_EN = { heritage: 'heritage', nightmarket: 'night markets', trail: 'hiking trails', rainy: 'rainy-day indoor plan', food: 'food', art: 'arts', shopping: 'shopping', view: 'views' };

const CLUSTERS = [
  { ids: ['xinyi', 'daan', 'songshan'], zh: '信義・大安・松山', en: "Xinyi, Da'an & Songshan" },
  { ids: ['zhongzheng', 'wanhua', 'datong'], zh: '中正・萬華・大同', en: 'Zhongzheng, Wanhua & Datong' },
  { ids: ['zhongshan', 'datong', 'shilin'], zh: '中山・大同・士林', en: 'Zhongshan, Datong & Shilin' },
  { ids: ['shilin', 'beitou'], zh: '士林・北投', en: 'Shilin & Beitou' },
  { ids: ['wenshan', 'daan'], zh: '文山・大安', en: "Wenshan & Da'an" },
  { ids: ['neihu', 'nangang', 'songshan'], zh: '內湖・南港・松山', en: 'Neihu, Nangang & Songshan' },
];

const SLOTS = [
  { time: '09:30', kind: 'attraction', dur: 120, prefer: ['trail', 'heritage', 'view'] },
  { time: '12:00', kind: 'food', dur: 60, prefer: ['food'] },
  { time: '13:30', kind: 'attraction', dur: 120, prefer: ['heritage', 'art', 'family'] },
  { time: '16:00', kind: 'attraction', dur: 90, prefer: ['art', 'shopping', 'romantic'] },
  { time: '18:00', kind: 'food', dur: 120, prefer: ['nightmarket', 'food'] },
  { time: '20:30', kind: 'attraction', dur: 60, prefer: ['view', 'romantic', 'nightmarket'] },
];

function spotToItem(s, time, dur, noteZh, noteEn) {
  return {
    time,
    spotId: s.id,
    nameZh: s.name_zh,
    nameEn: s.name_en,
    districtId: s.district_id,
    category: s.category,
    durationMin: dur,
    indoor: !!s.indoor,
    noteZh: noteZh || '',
    noteEn: noteEn || '',
    lat: Number.isFinite(s.lat) ? s.lat : null,
    lng: Number.isFinite(s.lng) ? s.lng : null,
  };
}

function reasonFor(s, interests, rainy) {
  const tags = splitTags(s.tags);
  const hit = interests.filter((i) => i !== 'rainy' && tags.includes(i === 'view' ? 'view' : i));
  const zh = [];
  const en = [];
  if (hit.length) { zh.push(`符合「${hit.map((h) => INTEREST_ZH[h]).join('、')}」`); en.push(`Matches ${hit.map((h) => INTEREST_EN[h]).join(', ')}`); }
  if (rainy && s.indoor) { zh.push('室內不怕雨'); en.push('indoor, rain-proof'); }
  if (!zh.length) { zh.push((s.desc_zh || '').slice(0, 24)); en.push((s.desc_en || '').slice(0, 60)); }
  return [zh.join('・'), en.join(' · ')];
}

/** 內建規則引擎 */
export function planWithRules({ spots, days, companion, interests, rainy, accessible = false, seed = Date.now() }) {
  const rand = seededRandom(seed);
  const used = new Set();
  const scoreSpot = (s, slot, cluster) => {
    const tags = splitTags(s.tags);
    let sc = (s.rating || 4) + rand() * 1.5;
    for (const i of interests) {
      if (i === 'rainy') continue;
      if (tags.includes(i)) sc += 3;
    }
    for (const p of slot.prefer) if (tags.includes(p)) sc += 1.5;
    if (rainy) sc += s.indoor ? 4 : -6;
    if (companion === 'family' && tags.includes('family')) sc += 2;
    if ((companion === 'senior' || accessible) && tags.includes('accessible')) sc += 3;
    if ((companion === 'senior' || accessible) && tags.includes('trail')) sc -= 5;
    if (companion === 'couple' && tags.includes('romantic')) sc += 2;
    if (companion === 'friends' && (tags.includes('nightmarket') || tags.includes('food'))) sc += 1.2;
    if (companion === 'solo' && (tags.includes('art') || tags.includes('heritage'))) sc += 1.2;
    if (!cluster.ids.includes(s.district_id)) sc -= 5;
    // 夜間時段避開白天限定的步道與博物館
    if (slot.time >= '18:00' && s.category === 'attraction' && !tags.includes('view') && !tags.includes('nightmarket') && !tags.includes('romantic')) sc -= 4;
    if (slot.time === '09:30' && tags.includes('nightmarket')) sc -= 8;
    return sc;
  };

  // 依興趣選擇每天的區域群組
  const clusterScore = (c) => spots
    .filter((s) => c.ids.includes(s.district_id))
    .reduce((acc, s) => acc + splitTags(s.tags).filter((t) => interests.includes(t)).length + (rainy && s.indoor ? 0.5 : 0), 0) + rand() * 2;
  const clusters = CLUSTERS.map((c) => ({ c, sc: clusterScore(c) })).sort((a, b) => b.sc - a.sc).map((x) => x.c);

  const outDays = [];
  for (let d = 0; d < days; d++) {
    const cluster = clusters[d % clusters.length];
    const items = [];
    for (const slot of SLOTS) {
      if (slot.time === '20:30' && (companion === 'family' || companion === 'senior')) continue; // 親子、長輩行程早點休息
      const candidates = spots
        .filter((s) => !used.has(s.id) && s.category === slot.kind)
        .map((s) => ({ s, sc: scoreSpot(s, slot, cluster) }))
        .sort((a, b) => b.sc - a.sc);
      const pickOne = candidates[0]?.s;
      if (!pickOne) continue;
      used.add(pickOne.id);
      const [nz, ne] = reasonFor(pickOne, interests, rainy);
      items.push(spotToItem(pickOne, slot.time, slot.dur, nz, ne));
    }
    if (d < days - 1) {
      const stay = spots
        .filter((s) => s.category === 'stay' && cluster.ids.includes(s.district_id))
        .sort((a, b) => b.rating - a.rating)[0] || spots.filter((s) => s.category === 'stay')[0];
      if (stay) items.push(spotToItem(stay, '22:00', 0, '今晚入住，隔天出發更順路', 'Stay here tonight for an easy start tomorrow'));
    }
    outDays.push({ day: d + 1, titleZh: cluster.zh, titleEn: cluster.en, items });
  }
  const izh = interests.map((i) => INTEREST_ZH[i]).filter(Boolean).join('、') || '經典景點';
  const ien = interests.map((i) => INTEREST_EN[i]).filter(Boolean).join(', ') || 'classic sights';
  return {
    days: outDays,
    source: 'rules',
    model: null,
    summaryZh: `${days} 天${COMPANION_ZH[companion]}行程，主打${izh}${rainy ? '，已優先安排室內雨天備案' : ''}。`,
    summaryEn: `A ${days}-day ${COMPANION_EN[companion]} plan focused on ${ien}${rainy ? ', with indoor rainy-day picks first' : ''}.`,
    rainAware: rainy,
    generatedAt: Date.now(),
  };
}

function extractJson(text) {
  if (!text) return null;
  let t = text.replace(/<think>[\s\S]*?<\/think>/gi, '').replace(/```json|```/gi, '').trim();
  const a = t.indexOf('{');
  const b = t.lastIndexOf('}');
  if (a < 0 || b <= a) return null;
  t = t.slice(a, b + 1);
  try { return JSON.parse(t); } catch { return null; }
}

function buildPrompt({ spots, days, companion, interests, rainy }) {
  const list = spots.map((s) => `${s.id}|${s.name_zh}|${s.name_en}|${s.district_id}|${s.category}|${s.tags}|${s.indoor ? 1 : 0}`).join('\n');
  const sys = 'You are YoTaipei, an expert local travel planner for Taipei City, Taiwan. You reply with ONE minified JSON object only — no markdown, no commentary.';
  const user = `Plan a ${days}-day trip in Taipei City.
Traveler: ${COMPANION_EN[companion]}.
Interests: ${interests.map((i) => INTEREST_EN[i]).join(', ') || 'classic sights'}.
Weather: ${rainy ? 'HIGH chance of rain — strongly prefer indoor spots (indoor=1).' : 'normal.'}

Rules:
- Use ONLY spot ids from the CANDIDATES list. Never invent places. Never repeat a spot.
- 5 to 6 stops per day between 09:00 and 22:00, times as "HH:MM", in chronological order.
- Include one lunch (~12:00) and one dinner (~18:00) from category "food"; use night markets for dinner if the traveler likes night markets.
- Keep each day within neighboring districts to minimise travel.
- For multi-day trips you MAY end a day (except the last) with one "stay" spot at "22:00".
- noteZh: Traditional Chinese (Taiwan) tip, max 30 characters. noteEn: English tip, max 80 characters.

Output schema:
{"summaryZh":"...","summaryEn":"...","days":[{"day":1,"titleZh":"...","titleEn":"...","items":[{"time":"09:30","spotId":"...","durationMin":90,"noteZh":"...","noteEn":"..."}]}]}

CANDIDATES (id|中文名|English name|district|category|tags|indoor):
${list}`;
  return { sys, user };
}

async function callNvidia(env, messages, { withTemplateKwargs = true, fetchImpl = fetch } = {}) {
  const body = {
    model: env.NVIDIA_MODEL || DEFAULT_MODEL,
    messages,
    temperature: 0.6,
    top_p: 0.95,
    max_tokens: 3000,
    stream: false,
  };
  if (withTemplateKwargs) body.chat_template_kwargs = { enable_thinking: false };
  const resp = await fetchImpl(NVIDIA_URL, {
    method: 'POST',
    headers: { authorization: `Bearer ${env.NVIDIA_API_KEY}`, 'content-type': 'application/json', accept: 'application/json' },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(Number(env.NVIDIA_TIMEOUT_MS || 45_000)),
  });
  const text = await resp.text();
  if (!resp.ok) {
    const err = new Error(`NVIDIA HTTP ${resp.status}: ${text.slice(0, 200)}`);
    err.status = resp.status;
    throw err;
  }
  const data = JSON.parse(text);
  return data.choices?.[0]?.message?.content || '';
}

function validateAiPlan(raw, spotsById, days) {
  if (!raw || !Array.isArray(raw.days)) return null;
  const used = new Set();
  const outDays = [];
  for (let d = 0; d < days; d++) {
    const rd = raw.days[d];
    if (!rd || !Array.isArray(rd.items)) return null;
    const items = [];
    for (const it of rd.items) {
      const s = spotsById.get(String(it.spotId || '').trim());
      if (!s || used.has(s.id)) continue;
      const time = /^\d{1,2}:\d{2}$/.test(String(it.time || '')) ? String(it.time).padStart(5, '0') : null;
      if (!time) continue;
      used.add(s.id);
      const dur = Math.max(0, Math.min(300, parseInt(it.durationMin, 10) || 90));
      items.push(spotToItem(s, time, dur, String(it.noteZh || '').slice(0, 60), String(it.noteEn || '').slice(0, 140)));
    }
    if (items.length < 3) return null;
    items.sort((a, b) => a.time.localeCompare(b.time));
    outDays.push({ day: d + 1, titleZh: String(rd.titleZh || `第 ${d + 1} 天`).slice(0, 30), titleEn: String(rd.titleEn || `Day ${d + 1}`).slice(0, 60), items });
  }
  return { days: outDays, summaryZh: String(raw.summaryZh || '').slice(0, 200), summaryEn: String(raw.summaryEn || '').slice(0, 400) };
}

/**
 * 產生行程。回傳 plan 物件（未儲存）
 */
export async function generatePlan(env, { spots, days, companion, interests, rainy, accessible = false, fetchImpl = fetch }) {
  const fallback = (reason) => {
    const p = planWithRules({ spots, days, companion, interests, rainy, accessible });
    if (reason) p.fallbackReason = reason;
    return p;
  };
  if (!env.NVIDIA_API_KEY) return fallback(null);

  const { sys, user } = buildPrompt({ spots, days, companion, interests, rainy });
  const messages = [{ role: 'system', content: sys }, { role: 'user', content: user }];
  let content;
  try {
    try {
      content = await callNvidia(env, messages, { withTemplateKwargs: true, fetchImpl });
    } catch (e) {
      // 若端點不接受 chat_template_kwargs，改用不帶參數的請求重試一次
      if (e.status === 400 || e.status === 422) content = await callNvidia(env, messages, { withTemplateKwargs: false, fetchImpl });
      else throw e;
    }
  } catch (e) {
    console.warn('[ai] nvidia failed', e.message);
    return fallback(`AI 服務暫時無法使用（${String(e.message).slice(0, 80)}），已改用規則引擎`);
  }
  const raw = extractJson(content);
  const spotsById = new Map(spots.map((s) => [s.id, s]));
  const valid = validateAiPlan(raw, spotsById, days);
  if (!valid) return fallback('AI 回傳格式不正確，已改用規則引擎');
  return {
    days: valid.days,
    source: 'nvidia',
    model: env.NVIDIA_MODEL || DEFAULT_MODEL,
    summaryZh: valid.summaryZh || `${days} 天 AI 客製行程`,
    summaryEn: valid.summaryEn || `${days}-day AI itinerary`,
    rainAware: rainy,
    generatedAt: Date.now(),
  };
}

export { extractJson, validateAiPlan, buildPrompt };

// ---------------- 行程後處理：營業時間、交通時間、每日步行上限 ----------------

const WALK_LIMIT = { default: 6000, family: 3000, senior: 2500, accessible: 1200 };

function distM(a, b) {
  if (!Number.isFinite(a?.lat) || !Number.isFinite(b?.lat)) return null;
  const r = Math.PI / 180;
  const x = Math.sin(((b.lat - a.lat) * r) / 2) ** 2 + Math.cos(a.lat * r) * Math.cos(b.lat * r) * Math.sin(((b.lng - a.lng) * r) / 2) ** 2;
  return 12742000 * Math.asin(Math.sqrt(x));
}

/** 估算兩點交通：近的走路，遠的搭捷運／公車（含等車與進出站） */
export function estimateLeg(a, b, walkMax = 1000) {
  const d = distM(a, b);
  if (d === null) return { mode: 'transit', minutes: 25, meters: null, walkMeters: 300 };
  const road = d * 1.35;
  if (road <= walkMax) return { mode: 'walk', minutes: Math.max(3, Math.round(road / 75)), meters: Math.round(road), walkMeters: Math.round(road) };
  return { mode: 'transit', minutes: Math.round(12 + road / 420), meters: Math.round(road), walkMeters: 500 };
}

const toMin = (t) => { const [h, m] = t.split(':').map(Number); return h * 60 + m; };
const toTime = (m) => `${String(Math.floor(m / 60) % 24).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;

/**
 * 依營業時間與實際移動時間調整行程：
 *  - 每一站之間加上交通方式與時間，後面的時間往後推
 *  - 到的時候沒營業：換同類型、附近、那時有營業的地點；換不到就標示提醒
 *  - 每日步行超過上限：長距離步行改搭車
 */
export function refinePlan(plan, spots, { startDate, companion, accessible = false } = {}) {
  const byId = new Map(spots.map((s) => [s.id, s]));
  const used = new Set(plan.days.flatMap((d) => d.items.map((i) => i.spotId)));
  const profile = accessible ? 'accessible' : companion === 'senior' ? 'senior' : companion === 'family' ? 'family' : 'default';
  const walkLimit = WALK_LIMIT[profile];
  const walkMax = profile === 'default' ? 1000 : profile === 'accessible' ? 400 : 700;
  const base = /^\d{4}-\d{2}-\d{2}$/.test(startDate || '') ? Date.parse(`${startDate}T00:00:00+08:00`) : Date.parse(`${new Date(Date.now() + 8 * 3600_000 + 86_400_000).toISOString().slice(0, 10)}T00:00:00+08:00`);
  let warnings = 0;
  for (const day of plan.days) {
    const dayStart = base + (day.day - 1) * 86_400_000;
    const openAt = (s, min) => (s?.hours ? isOpenAt(s.hours, dayStart + min * 60_000) : null);
    const items = day.items.filter((i) => i.durationMin > 0 || i.category !== 'stay');
    const stays = day.items.filter((i) => !items.includes(i));
    let clock = null;
    let prev = null;
    let walked = 0;
    for (let k = 0; k < items.length; k++) {
      let it = items[k];
      let s = byId.get(it.spotId);
      let leg = prev ? estimateLeg(prev, s, walkMax) : null;
      let start = Math.max(toMin(it.time), clock === null ? 0 : clock + (leg?.minutes || 0));
      // 營業時間檢查（到達與離開都要有營業）
      const open = openAt(s, start + 5);
      if (open === false || (open && openAt(s, start + it.durationMin - 5) === false)) {
        const alt = spots
          .filter((x) => !used.has(x.id) && x.category === s.category && x.hours && openAt(x, start + 5) && openAt(x, start + it.durationMin - 5))
          .map((x) => ({ x, d: distM(prev || s, x) ?? 1e9 }))
          .filter((o) => o.d < 4000)
          .sort((a, b) => a.d - b.d)[0]?.x;
        if (alt) {
          used.delete(s.id); used.add(alt.id);
          it = items[k] = { ...spotToItem(alt, it.time, it.durationMin, '原本的地點這個時間沒營業，換成附近有開的', 'Swapped in: the original spot is closed at this time'), noteZh: '原本的地點這個時間沒營業，換成附近有開的' };
          s = alt;
          leg = prev ? estimateLeg(prev, s, walkMax) : null;
          start = Math.max(toMin(it.time), clock === null ? 0 : clock + (leg?.minutes || 0));
        } else {
          it.warnZh = '這個時間可能沒營業，出發前請先確認';
          it.warnEn = 'May be closed at this time — check before you go';
          warnings++;
        }
      } else if (open === null && s?.category !== 'stay') {
        it.hoursUnknown = true;
      }
      // 每日步行上限：超過就改搭車
      if (leg && leg.mode === 'walk' && walked + leg.walkMeters > walkLimit) leg = { mode: 'transit', minutes: Math.max(leg.minutes, 10), meters: leg.meters, walkMeters: 200 };
      if (leg) walked += leg.walkMeters;
      it.time = toTime(start);
      if (leg) { it.travelMode = leg.mode; it.travelMin = leg.minutes; it.travelMeters = leg.meters; }
      clock = start + it.durationMin;
      prev = s;
    }
    day.items = [...items, ...stays.map((st) => ({ ...st, time: clock !== null && toMin(st.time) < clock ? toTime(Math.min(clock + 20, 23 * 60 + 30)) : st.time }))];
    day.walkMeters = walked;
    day.walkLimit = walkLimit;
  }
  plan.checkedHours = true;
  plan.warnings = warnings;
  plan.disclaimerZh = '時間與交通是估算的，出發前請再確認營業時間、公休日與即時交通。';
  plan.disclaimerEn = 'Times and travel are estimates — check opening hours and live transit before you go.';
  return plan;
}
