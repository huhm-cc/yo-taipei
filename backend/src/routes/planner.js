// AI 智慧行程：產生、儲存、編輯、刪除
import { requireUser, peekUserId } from '../auth.js';
import { generatePlan, COMPANIONS, INTERESTS } from '../ai.js';
import { mapItinerary } from '../mappers.js';
import { bad, forbidden, int, notFound, now, oneOf, readJson, str, tooMany, uid } from '../util.js';

// isolate 內的簡易流量限制（每個 IP / 使用者 10 分鐘 20 次）
const hits = new Map();
function rateLimit(key, max = 20, windowMs = 600_000) {
  const t = Date.now();
  const list = (hits.get(key) || []).filter((x) => t - x < windowMs);
  if (list.length >= max) throw tooMany('AI 排程使用太頻繁，請稍後再試');
  list.push(t);
  hits.set(key, list);
  if (hits.size > 5000) hits.delete(hits.keys().next().value);
}

function parseInterests(v) {
  const list = Array.isArray(v) ? v : typeof v === 'string' ? v.split(',') : [];
  return [...new Set(list.map((x) => String(x).trim()).filter((x) => INTERESTS.includes(x)))];
}

export async function generate({ db, env, request }) {
  const body = await readJson(request);
  const days = int(body, 'days', { min: 1, max: 5, def: 1, label: '旅遊天數' });
  const companion = oneOf(String(body.companion || 'solo'), COMPANIONS, '同行夥伴');
  const interests = parseInterests(body.interests);
  rateLimit(peekUserId(request) || request.headers.get('cf-connecting-ip') || 'anon');

  const spots = await db.all('SELECT id, district_id, category, name_zh, name_en, desc_zh, desc_en, tags, indoor, rating FROM spots');
  if (!spots.length) throw bad('資料庫尚未匯入景點資料（請執行 seed.sql）');
  // 依目前氣象快取判斷是否要啟動雨天備案
  let rainy = interests.includes('rainy');
  let avgPop = null;
  try {
    const w = await db.first('SELECT AVG(pop) AS p, MAX(updated_at) AS t FROM weather_cache');
    if (w && w.p !== null && now() - (w.t || 0) < 3 * 3600_000) {
      avgPop = Math.round(w.p);
      if (avgPop >= 60) rainy = true;
    }
  } catch { /* 忽略 */ }
  const plan = await generatePlan(env, { spots, days, companion, interests, rainy });
  plan.avgPop = avgPop;
  return plan;
}

const MAX_PLAN_BYTES = 60_000;

function sanitizePlan(plan, days) {
  if (!plan || typeof plan !== 'object' || !Array.isArray(plan.days)) throw bad('行程內容不正確');
  const s = (v, n) => String(v ?? '').slice(0, n);
  const out = {
    days: plan.days.slice(0, 7).map((d, i) => ({
      day: i + 1,
      titleZh: s(d.titleZh, 40),
      titleEn: s(d.titleEn, 80),
      items: (Array.isArray(d.items) ? d.items : []).slice(0, 12).map((it) => ({
        time: /^\d{2}:\d{2}$/.test(String(it.time)) ? String(it.time) : '09:00',
        spotId: it.spotId ? s(it.spotId, 64) : null,
        nameZh: s(it.nameZh, 60),
        nameEn: s(it.nameEn, 100),
        districtId: s(it.districtId, 20),
        category: s(it.category, 20),
        durationMin: Math.max(0, Math.min(600, parseInt(it.durationMin, 10) || 0)),
        indoor: !!it.indoor,
        noteZh: s(it.noteZh, 120),
        noteEn: s(it.noteEn, 240),
      })),
    })),
    source: plan.source === 'nvidia' ? 'nvidia' : 'rules',
    model: plan.model ? s(plan.model, 80) : null,
    summaryZh: s(plan.summaryZh, 300),
    summaryEn: s(plan.summaryEn, 500),
    rainAware: !!plan.rainAware,
    generatedAt: Number(plan.generatedAt) || now(),
  };
  if (!out.days.length) throw bad('行程至少需要一天');
  if (days && out.days.length !== days) out.days = out.days.slice(0, days);
  return out;
}

export async function listItineraries({ db, request }) {
  const u = await requireUser(request, db);
  const rows = await db.all('SELECT * FROM itineraries WHERE user_id = ? ORDER BY updated_at DESC LIMIT 50', [u.id]);
  return { items: rows.map(mapItinerary) };
}

export async function getItinerary({ db, request, params }) {
  const u = await requireUser(request, db);
  const r = await db.first('SELECT * FROM itineraries WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這個行程');
  if (r.user_id !== u.id) throw forbidden();
  return mapItinerary(r);
}

export async function saveItinerary({ db, request }) {
  const u = await requireUser(request, db);
  const body = await readJson(request);
  const title = str(body, 'title', { required: true, min: 1, max: 40, label: '行程名稱' });
  const plan = sanitizePlan(body.plan);
  const days = plan.days.length;
  const companion = COMPANIONS.includes(body.companion) ? body.companion : 'solo';
  const interests = parseInterests(body.interests);
  const json = JSON.stringify(plan);
  if (json.length > MAX_PLAN_BYTES) throw bad('行程內容太大');
  const count = await db.first('SELECT COUNT(*) AS n FROM itineraries WHERE user_id = ?', [u.id]);
  if ((count?.n ?? 0) >= 50) throw bad('最多只能儲存 50 個行程，請先刪除舊的');
  const t = now();
  const id = uid('it');
  await db.execute('INSERT INTO itineraries (id, user_id, title, days, companion, interests, plan_json, source, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)',
    [id, u.id, title, days, companion, interests.join(','), json, plan.source, t, t]);
  return mapItinerary({ id, user_id: u.id, title, days, companion, interests: interests.join(','), plan_json: json, source: plan.source, created_at: t, updated_at: t });
}

export async function updateItinerary({ db, request, params }) {
  const u = await requireUser(request, db);
  const r = await db.first('SELECT * FROM itineraries WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這個行程');
  if (r.user_id !== u.id) throw forbidden();
  const body = await readJson(request);
  const title = str(body, 'title', { min: 1, max: 40, label: '行程名稱' }) || r.title;
  let json = r.plan_json;
  let days = r.days;
  let source = r.source;
  if (body.plan) {
    const plan = sanitizePlan(body.plan);
    json = JSON.stringify(plan);
    if (json.length > MAX_PLAN_BYTES) throw bad('行程內容太大');
    days = plan.days.length;
    source = plan.source;
  }
  const t = now();
  await db.execute('UPDATE itineraries SET title = ?, plan_json = ?, days = ?, source = ?, updated_at = ? WHERE id = ?', [title, json, days, source, t, r.id]);
  return mapItinerary({ ...r, title, plan_json: json, days, source, updated_at: t });
}

export async function deleteItinerary({ db, request, params }) {
  const u = await requireUser(request, db);
  const r = await db.first('SELECT user_id FROM itineraries WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這個行程');
  if (r.user_id !== u.id) throw forbidden();
  await db.execute('DELETE FROM itineraries WHERE id = ?', [params.id]);
  return { ok: true };
}
