// 共用工具：JSON 回應、錯誤、驗證、時間、雜湊
export const CORS_HEADERS = {
  'access-control-allow-origin': '*',
  'access-control-allow-methods': 'GET,POST,PUT,PATCH,DELETE,OPTIONS',
  'access-control-allow-headers': 'content-type,authorization,x-user-id,x-user-key,x-lang',
  'access-control-max-age': '86400',
};

export class HttpError extends Error {
  constructor(status, message, code) {
    super(message);
    this.status = status;
    this.code = code || 'error';
  }
}

export const bad = (msg, code = 'bad_request') => new HttpError(400, msg, code);
export const unauthorized = (msg = '需要身分驗證') => new HttpError(401, msg, 'unauthorized');
export const forbidden = (msg = '沒有權限') => new HttpError(403, msg, 'forbidden');
export const notFound = (msg = '找不到資料') => new HttpError(404, msg, 'not_found');
export const tooMany = (msg = '操作太頻繁，請稍後再試') => new HttpError(429, msg, 'rate_limited');

export function json(data, status = 200, extra = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', ...CORS_HEADERS, ...extra },
  });
}

export function errorResponse(err) {
  if (err instanceof HttpError) return json({ error: err.message, code: err.code }, err.status);
  console.error('[yotaipei] unhandled', err?.stack || err);
  return json({ error: '伺服器發生錯誤，請稍後再試', code: 'server_error', detail: String(err?.message || err).slice(0, 300) }, 500);
}

export async function readJson(request, maxBytes = 2_000_000) {
  const len = Number(request.headers.get('content-length') || 0);
  if (len > maxBytes) throw new HttpError(413, '資料太大', 'too_large');
  const text = await request.text();
  if (text.length > maxBytes) throw new HttpError(413, '資料太大', 'too_large');
  if (!text) return {};
  try {
    const v = JSON.parse(text);
    if (v === null || typeof v !== 'object' || Array.isArray(v)) throw new Error('not object');
    return v;
  } catch {
    throw bad('請求內容不是合法的 JSON 物件');
  }
}

export const now = () => Date.now();
export const DAY_MS = 86_400_000;

/** 台北時間 YYYY-MM-DD */
export function taipeiDayKey(ms = Date.now()) {
  return new Date(ms + 8 * 3600_000).toISOString().slice(0, 10);
}

export function uid(prefix = '') {
  const id = crypto.randomUUID().replace(/-/g, '').slice(0, 16);
  return prefix ? `${prefix}-${id}` : id;
}

export async function sha256Hex(text) {
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

/** 驗證字串欄位 */
export function str(body, key, { min = 0, max = 500, required = false, label = key, trim = true } = {}) {
  let v = body[key];
  if (v === undefined || v === null || v === '') {
    if (required) throw bad(`請填寫「${label}」`);
    return null;
  }
  if (typeof v !== 'string') v = String(v);
  if (trim) v = v.trim();
  if (required && !v) throw bad(`請填寫「${label}」`);
  if (v.length < min) throw bad(`「${label}」至少要 ${min} 個字`);
  if (v.length > max) throw bad(`「${label}」最多 ${max} 個字`);
  return v;
}

export function int(body, key, { min = -Infinity, max = Infinity, def = null, label = key } = {}) {
  const v = body[key];
  if (v === undefined || v === null || v === '') return def;
  const n = Number(v);
  if (!Number.isFinite(n) || !Number.isInteger(n)) throw bad(`「${label}」必須是整數`);
  if (n < min || n > max) throw bad(`「${label}」需介於 ${min}～${max}`);
  return n;
}

export function oneOf(value, allowed, label) {
  if (!allowed.includes(value)) throw bad(`「${label}」不正確`);
  return value;
}

export function isHttpUrl(u) {
  if (!u) return false;
  try {
    const x = new URL(u);
    return x.protocol === 'https:' || x.protocol === 'http:';
  } catch {
    return false;
  }
}

export const splitTags = (s) => (s ? String(s).split(',').map((t) => t.trim()).filter(Boolean) : []);

// 很簡單的垃圾內容過濾（可依需求擴充）
const BLOCKED = ['博弈', '娛樂城', '代辦貸款', '借錢免審', 'casino', 'viagra', '色情', '成人直播'];
export function assertClean(...texts) {
  const t = texts.filter(Boolean).join(' ').toLowerCase();
  for (const w of BLOCKED) {
    if (t.includes(w.toLowerCase())) throw bad('內容包含不允許的字詞', 'blocked_content');
  }
}

export function clampInt(v, min, max, def) {
  const n = parseInt(v, 10);
  if (!Number.isFinite(n)) return def;
  return Math.max(min, Math.min(max, n));
}

export function shuffle(arr, rand = Math.random) {
  const a = arr.slice();
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(rand() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

/** 可重現的亂數（mulberry32） */
export function seededRandom(seed) {
  let t = seed >>> 0;
  return () => {
    t += 0x6d2b79f5;
    let r = Math.imul(t ^ (t >>> 15), 1 | t);
    r ^= r + Math.imul(r ^ (r >>> 7), 61 | r);
    return ((r ^ (r >>> 14)) >>> 0) / 4294967296;
  };
}

export const DISTRICT_IDS = ['zhongzheng', 'datong', 'zhongshan', 'songshan', 'daan', 'wanhua', 'xinyi', 'shilin', 'beitou', 'neihu', 'nangang', 'wenshan'];

/** CWA 鄉鎮名稱 → district id */
export const DISTRICT_BY_ZH = {
  中正區: 'zhongzheng', 大同區: 'datong', 中山區: 'zhongshan', 松山區: 'songshan',
  大安區: 'daan', 萬華區: 'wanhua', 信義區: 'xinyi', 士林區: 'shilin',
  北投區: 'beitou', 內湖區: 'neihu', 南港區: 'nangang', 文山區: 'wenshan',
};
export const DISTRICT_ZH = Object.fromEntries(Object.entries(DISTRICT_BY_ZH).map(([k, v]) => [v, k]));
