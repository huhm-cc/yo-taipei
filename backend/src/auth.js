// 會員：email + 使用者名稱 + 密碼（PBKDF2-SHA256，鹽值每人不同），登入後發 session token（只存雜湊）
import { verifyHuman, sendVerifyEmail } from './security.js';
import { HttpError, bad, unauthorized, forbidden, now, sha256Hex, tooMany, uid, readJson } from './util.js';

const ITERATIONS = 60_000;
const SESSION_DAYS = 90;
const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,24}$/;
const USERNAME_RE = /^[a-zA-Z0-9_.]{3,24}$/;
const RESERVED = new Set(['admin', 'administrator', 'support', 'official', 'root', 'system', 'help', 'api', 'about', 'changelog', 'signin', 'signup']);
/** 官方帳號：藍勾勾＋管理員；只有 OFFICIAL_EMAILS（或 ADMIN_EMAILS）內的 Email 可以註冊 */
export const OFFICIAL_USERNAME = 'yo.taipei';
const looksOfficial = (u) => u.toLowerCase().replace(/[._]/g, '').includes('yotaipei');
export const isOfficial = (username) => String(username || '').toLowerCase() === OFFICIAL_USERNAME;
function officialEmails(env) {
  return String(env.OFFICIAL_EMAILS || env.ADMIN_EMAILS || '').split(',').map((s) => s.trim().toLowerCase()).filter(Boolean);
}

const b64 = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf)));
const randomB64 = (n) => b64(crypto.getRandomValues(new Uint8Array(n)));
const randomToken = () => [...crypto.getRandomValues(new Uint8Array(32))].map((b) => b.toString(16).padStart(2, '0')).join('');

export async function pbkdf2(password, saltB64, iterations) {
  const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(password), 'PBKDF2', false, ['deriveBits']);
  const salt = Uint8Array.from(atob(saltB64), (c) => c.charCodeAt(0));
  const bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations }, key, 256);
  return b64(bits);
}

function timingSafeEqual(a, b) {
  if (a.length !== b.length) return false;
  let r = 0;
  for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return r === 0;
}

function adminEmails(env) {
  return String(env.ADMIN_EMAILS || '').split(',').map((s) => s.trim().toLowerCase()).filter(Boolean);
}

export function publicAccount(row, env) {
  if (!row) return null;
  return {
    id: row.id,
    username: row.username,
    displayName: row.display_name,
    bio: row.bio || '',
    email: row.email,
    lang: row.lang || 'zh',
    isAdmin: !!row.is_admin || isOfficial(row.username) || adminEmails(env || {}).includes(String(row.email).toLowerCase()),
    verified: !!row.verified || !!row.official || isOfficial(row.username),
    official: !!row.official || isOfficial(row.username),
    emailVerified: !!row.email_verified,
    avatarUrl: row.avatar_url || null,
    location: row.location || null,
    website: row.website || null,
    createdAt: row.created_at,
  };
}

export async function throttle(db, key, limit, windowMs) {
  const t = now();
  const row = await db.first('SELECT COUNT(*) AS n FROM auth_attempts WHERE key = ? AND created_at > ?', [key, t - windowMs]);
  if ((row?.n || 0) >= limit) throw tooMany('嘗試次數太多，請稍後再試');
  await db.execute('INSERT INTO auth_attempts (key, created_at) VALUES (?, ?)', [key, t]);
  if (Math.random() < 0.05) db.execute('DELETE FROM auth_attempts WHERE created_at < ?', [t - 86_400_000]).catch(() => {});
}

/** 只檢查不記錄（搭配 recordAttempt：只有真的註冊成功／密碼打錯才算一次） */
export async function checkThrottle(db, key, limit, windowMs) {
  const row = await db.first('SELECT COUNT(*) AS n FROM auth_attempts WHERE key = ? AND created_at > ?', [key, now() - windowMs]);
  if ((row?.n || 0) >= limit) throw tooMany('嘗試次數太多，請稍後再試');
}
export async function recordAttempt(db, key) {
  await db.execute('INSERT INTO auth_attempts (key, created_at) VALUES (?, ?)', [key, now()]).catch(() => {});
}

export function clientIp(request) {
  return request.headers.get('cf-connecting-ip') || request.headers.get('x-forwarded-for') || 'local';
}

async function createSession(db, accountId, request) {
  const token = randomToken();
  const t = now();
  const app = request.headers.get('x-client') === 'android' ? 'app:android ' : '';
  await db.execute('INSERT INTO sessions (token_hash, account_id, created_at, expires_at, client, last_seen) VALUES (?, ?, ?, ?, ?, ?)', [
    await sha256Hex(token), accountId, t, t + SESSION_DAYS * 86_400_000, `${app}${request.headers.get('user-agent') || ''}`.slice(0, 200), t,
  ]);
  return token;
}

export function validatePassword(pw) {
  if (typeof pw !== 'string' || pw.length < 8) throw bad('密碼至少 8 個字元', 'weak_password');
  if (pw.length > 128) throw bad('密碼太長', 'weak_password');
}

export async function register({ request, db, env }) {
  const body = await readJson(request, 10_000);
  const email = String(body.email || '').trim().toLowerCase();
  const username = String(body.username || '').trim();
  const password = body.password;
  if (!EMAIL_RE.test(email)) throw bad('Email 格式不正確', 'invalid_email');
  if (!USERNAME_RE.test(username)) throw bad('使用者名稱需為 3–24 個英文字母、數字、底線或句點', 'invalid_username');
  if (RESERVED.has(username.toLowerCase())) throw bad('這個使用者名稱無法使用', 'username_taken');
  const official = isOfficial(username);
  if (looksOfficial(username) && !(official && officialEmails(env).includes(email))) throw bad('這個使用者名稱保留給官方帳號', 'username_taken');
  validatePassword(password);
  // 只算成功註冊的帳號數（打錯、驗證失敗都不算），避免同一個 IP 大量開帳號
  await checkThrottle(db, `reg2:${clientIp(request)}`, 20, 3600_000);
  await verifyHuman(request, env, body.turnstile);
  const exists = await db.first('SELECT email, username FROM accounts WHERE email = ? OR username = ?', [email, username]);
  if (exists) {
    if (exists.email.toLowerCase() === email) throw new HttpError(409, '這個 Email 已經註冊過，請直接登入', 'email_taken');
    throw new HttpError(409, '這個使用者名稱已被使用', 'username_taken');
  }
  const salt = randomB64(16);
  const hash = await pbkdf2(password, salt, ITERATIONS);
  const id = uid('u');
  const t = now();
  const lang = body.lang === 'en' ? 'en' : 'zh';
  await db.execute(
    'INSERT INTO accounts (id, email, username, display_name, bio, pass_hash, pass_salt, pass_iter, lang, is_admin, verified, created_at, last_seen) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)',
    [id, email, username, official ? '遊台北 YoTaipei' : username, '', hash, salt, ITERATIONS, lang, official ? 1 : 0, official ? 1 : 0, t, t],
  );
  const token = await createSession(db, id, request);
  await recordAttempt(db, `reg2:${clientIp(request)}`);
  const row = await db.first('SELECT * FROM accounts WHERE id = ?', [id]);
  sendVerifyEmail(db, env, row, new URL(request.url).origin).catch(() => {});
  return { token, account: publicAccount(row, env) };
}

export async function login({ request, db, env }) {
  const body = await readJson(request, 10_000);
  const ident = String(body.login || body.email || '').trim();
  const password = String(body.password || '');
  if (!ident || !password) throw bad('請輸入帳號與密碼');
  // 只有密碼打錯才算一次，正常登入不受限制
  const ipKey = `loginfail:${clientIp(request)}`;
  const idKey = `loginfail:${ident.toLowerCase()}`;
  await checkThrottle(db, ipKey, 50, 900_000);
  await checkThrottle(db, idKey, 15, 900_000);
  const row = await db.first('SELECT * FROM accounts WHERE email = ? OR username = ?', [ident.toLowerCase(), ident]);
  const fail = async () => { await recordAttempt(db, ipKey); await recordAttempt(db, idKey); throw unauthorized('帳號或密碼不正確'); };
  if (!row) await fail();
  const hash = await pbkdf2(password, row.pass_salt, row.pass_iter);
  if (!timingSafeEqual(hash, row.pass_hash)) await fail();
  if (row.banned_at) throw forbidden('這個帳號已被停權');
  const token = await createSession(db, row.id, request);
  db.execute('UPDATE accounts SET last_seen = ? WHERE id = ?', [now(), row.id]).catch(() => {});
  return { token, account: publicAccount(row, env) };
}

function bearer(request) {
  const auth = request.headers.get('authorization') || '';
  return auth.startsWith('Bearer ') ? auth.slice(7).trim() : '';
}

/** 讀取登入者；未登入回傳 null */
export async function currentAccount(request, db, env) {
  const token = bearer(request);
  if (!token || token.length !== 64) return null;
  const hash = await sha256Hex(token);
  const row = await db.first(
    'SELECT a.*, s.last_seen AS session_seen FROM sessions s JOIN accounts a ON a.id = s.account_id WHERE s.token_hash = ? AND s.expires_at > ?',
    [hash, now()],
  );
  if (!row || row.banned_at) return null;
  const t = now();
  if (t - (row.session_seen || 0) > 3600_000) db.execute('UPDATE sessions SET last_seen = ? WHERE token_hash = ?', [t, hash]).catch(() => {});
  if (t - row.last_seen > 3600_000) db.execute('UPDATE accounts SET last_seen = ? WHERE id = ?', [t, row.id]).catch(() => {});
  return publicAccount(row, env);
}

export async function requireAccount(request, db, env) {
  const acc = await currentAccount(request, db, env);
  if (!acc) throw unauthorized('請先登入');
  return acc;
}

/** 管理員：會員 is_admin、ADMIN_EMAILS，或 Authorization: Bearer ADMIN_TOKEN（給腳本用） */
export async function requireAdmin(request, db, env) {
  const token = bearer(request);
  if (env.ADMIN_TOKEN && token && token === env.ADMIN_TOKEN) return { id: 'admin-token', username: 'admin', isAdmin: true };
  const acc = await currentAccount(request, db, env);
  if (!acc?.isAdmin) throw forbidden('需要管理員權限');
  return acc;
}

export async function logout({ request, db }) {
  const token = bearer(request);
  if (token) await db.execute('DELETE FROM sessions WHERE token_hash = ?', [await sha256Hex(token)]);
  return { ok: true };
}

/** 把 User-Agent 變成看得懂的裝置名稱 */
export function deviceName(client) {
  const s = String(client || '');
  if (s.startsWith('app:android') || /ktor|okhttp/i.test(s)) return 'Android App';
  const os = /iPhone/.test(s) ? 'iPhone' : /iPad/.test(s) ? 'iPad' : /Android/.test(s) ? 'Android' : /Windows/.test(s) ? 'Windows' : /Mac OS X|Macintosh/.test(s) ? 'Mac' : /CrOS/.test(s) ? 'ChromeOS' : /Linux/.test(s) ? 'Linux' : '';
  const br = /Edg\//.test(s) ? 'Edge' : /OPR\//.test(s) ? 'Opera' : /SamsungBrowser/.test(s) ? 'Samsung Internet' : /Firefox\//.test(s) ? 'Firefox' : /Chrome\//.test(s) ? 'Chrome' : /Safari\//.test(s) ? 'Safari' : '';
  return [br, os].filter(Boolean).join(' · ') || '其他裝置';
}

/** GET /api/me/sessions —— 目前登入中的裝置 */
export async function listSessions({ request, db, env }) {
  const acc = await requireAccount(request, db, env);
  const mine = await sha256Hex(bearer(request));
  const rows = await db.all('SELECT token_hash, created_at, last_seen, client FROM sessions WHERE account_id = ? AND expires_at > ? ORDER BY COALESCE(last_seen, created_at) DESC LIMIT 50', [acc.id, now()]);
  return { items: rows.map((r) => ({ id: r.token_hash.slice(0, 20), device: deviceName(r.client), createdAt: r.created_at, lastSeen: r.last_seen || r.created_at, current: r.token_hash === mine })) };
}

/** DELETE /api/me/sessions/:id —— 登出某個裝置；id = others 時登出其他所有裝置 */
export async function endSession({ request, db, env, params }) {
  const acc = await requireAccount(request, db, env);
  const mine = await sha256Hex(bearer(request));
  if (params.id === 'others') await db.execute('DELETE FROM sessions WHERE account_id = ? AND token_hash <> ?', [acc.id, mine]);
  else {
    if (!/^[0-9a-f]{20}$/.test(params.id)) throw bad('找不到這個裝置');
    await db.execute('DELETE FROM sessions WHERE account_id = ? AND substr(token_hash, 1, 20) = ?', [acc.id, params.id]);
  }
  return { ok: true };
}

export async function me({ request, db, env }) {
  const acc = await requireAccount(request, db, env);
  const stats = await db.first(
    `SELECT (SELECT COUNT(*) FROM threads WHERE account_id = ? AND parent_id IS NULL AND repost_of IS NULL) AS posts,
            (SELECT COUNT(*) FROM follows WHERE followee_id = ?) AS followers,
            (SELECT COUNT(*) FROM follows WHERE follower_id = ?) AS following,
            (SELECT COUNT(*) FROM checkins WHERE account_id = ?) AS checkins,
            (SELECT COUNT(*) FROM favorites WHERE account_id = ?) AS favorites`,
    [acc.id, acc.id, acc.id, acc.id, acc.id],
  );
  return { account: acc, stats };
}

export async function updateMe({ request, db, env }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 10_000);
  const sets = [];
  const args = [];
  if (body.displayName !== undefined) {
    const v = String(body.displayName).trim();
    if (v.length < 1 || v.length > 30) throw bad('顯示名稱需為 1–30 個字');
    sets.push('display_name = ?'); args.push(v);
  }
  if (body.bio !== undefined) {
    const v = String(body.bio).trim();
    if (v.length > 160) throw bad('自我介紹最多 160 個字');
    sets.push('bio = ?'); args.push(v);
  }
  if (body.lang !== undefined) { sets.push('lang = ?'); args.push(body.lang === 'en' ? 'en' : 'zh'); }
  if (body.avatarUrl !== undefined) {
    const v = body.avatarUrl ? String(body.avatarUrl) : '';
    // 只接受自己上傳到遊台北的圖片
    const m = v.match(/\/api\/uploads\/(img[-_][A-Za-z0-9_-]+)$/);
    if (v && !m) throw bad('頭像圖片不正確');
    if (m) {
      const up = await db.first('SELECT id FROM uploads WHERE id = ? AND account_id = ?', [m[1], acc.id]);
      if (!up) throw bad('頭像圖片不正確');
    }
    sets.push('avatar_url = ?'); args.push(m ? `/api/uploads/${m[1]}` : null);
  }
  if (body.location !== undefined) {
    const v = String(body.location || '').trim();
    if (v.length > 30) throw bad('所在地最多 30 個字');
    sets.push('location = ?'); args.push(v || null);
  }
  if (body.website !== undefined) {
    let v = String(body.website || '').trim();
    if (v && !/^https?:\/\//i.test(v)) v = `https://${v}`;
    if (v && (v.length > 200 || !/^https?:\/\/[^\s/$.?#].[^\s]*$/i.test(v))) throw bad('網站網址不正確');
    sets.push('website = ?'); args.push(v || null);
  }
  if (sets.length) await db.execute(`UPDATE accounts SET ${sets.join(', ')} WHERE id = ?`, [...args, acc.id]);
  return me({ request, db, env });
}

export async function changePassword({ request, db, env }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 10_000);
  const row = await db.first('SELECT * FROM accounts WHERE id = ?', [acc.id]);
  const old = await pbkdf2(String(body.oldPassword || ''), row.pass_salt, row.pass_iter);
  if (!timingSafeEqual(old, row.pass_hash)) throw unauthorized('目前的密碼不正確');
  validatePassword(body.newPassword);
  const salt = randomB64(16);
  const hash = await pbkdf2(body.newPassword, salt, ITERATIONS);
  const keep = await sha256Hex(bearer(request));
  await db.batch([
    { sql: 'UPDATE accounts SET pass_hash = ?, pass_salt = ?, pass_iter = ? WHERE id = ?', args: [hash, salt, ITERATIONS, acc.id] },
    { sql: 'DELETE FROM sessions WHERE account_id = ? AND token_hash <> ?', args: [acc.id, keep] },
  ]);
  return { ok: true };
}

/** 刪除帳號：需再次輸入密碼，刪除會員與其所有資料（外鍵 CASCADE） */
export async function deleteAccount({ request, db, env }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 10_000);
  const row = await db.first('SELECT * FROM accounts WHERE id = ?', [acc.id]);
  const hash = await pbkdf2(String(body.password || ''), row.pass_salt, row.pass_iter);
  if (!timingSafeEqual(hash, row.pass_hash)) throw unauthorized('密碼不正確');
  const id = acc.id;
  // 上傳的圖片檔（KV／R2）一併刪除
  const files = await db.all('SELECT r2_key FROM uploads WHERE account_id = ? AND r2_key IS NOT NULL', [id]).catch(() => []);
  await Promise.all(files.map((f) => (f.r2_key.startsWith('kv:') ? env.IMAGES_KV?.delete(f.r2_key.slice(3)) : env.IMAGES?.delete(f.r2_key))).filter(Boolean)).catch(() => {});
  // Turso 的 PRAGMA foreign_keys 不一定開啟，逐表刪除確保乾淨
  await db.batch([
    // 先把別人貼文上的讚數、回覆數、轉發數扣掉，再刪資料
    { sql: 'UPDATE threads SET like_count = MAX(like_count - 1, 0) WHERE id IN (SELECT thread_id FROM thread_likes WHERE account_id = ?)', args: [id] },
    { sql: 'UPDATE threads SET reply_count = MAX(reply_count - (SELECT COUNT(*) FROM threads c WHERE c.parent_id = threads.id AND c.account_id = ?), 0) WHERE id IN (SELECT parent_id FROM threads WHERE account_id = ? AND parent_id IS NOT NULL)', args: [id, id] },
    { sql: 'UPDATE threads SET repost_count = MAX(repost_count - 1, 0) WHERE id IN (SELECT repost_of FROM threads WHERE account_id = ? AND repost_of IS NOT NULL)', args: [id] },
    { sql: 'DELETE FROM thread_likes WHERE account_id = ? OR thread_id IN (SELECT id FROM threads WHERE account_id = ?)', args: [id, id] },
    { sql: 'DELETE FROM thread_reports WHERE thread_id IN (SELECT id FROM threads WHERE account_id = ?)', args: [id] },
    { sql: 'DELETE FROM threads WHERE repost_of IN (SELECT id FROM threads WHERE account_id = ?)', args: [id] },
    { sql: 'DELETE FROM threads WHERE parent_id IN (SELECT id FROM threads WHERE account_id = ?)', args: [id] },
    { sql: 'UPDATE threads SET quote_id = NULL WHERE quote_id IN (SELECT id FROM threads WHERE account_id = ?)', args: [id] },
    { sql: 'DELETE FROM threads WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM follows WHERE follower_id = ? OR followee_id = ?', args: [id, id] },
    { sql: 'DELETE FROM favorites WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM checkins WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM trips WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM place_reports WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM itineraries WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM ads WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM uploads WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM notifications WHERE account_id = ? OR actor_id = ?', args: [id, id] },
    { sql: 'DELETE FROM push_subs WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM auth_tokens WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM thread_reports WHERE account_id = ?', args: [id] },
    { sql: 'UPDATE support_tickets SET account_id = NULL WHERE account_id = ?', args: [id] },
    { sql: 'UPDATE places SET created_by = NULL WHERE created_by = ?', args: [id] },
    { sql: 'UPDATE shops SET created_by = NULL WHERE created_by = ?', args: [id] },
    { sql: 'UPDATE place_edits SET account_id = NULL WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM sessions WHERE account_id = ?', args: [id] },
    { sql: 'DELETE FROM accounts WHERE id = ?', args: [id] },
  ]);
  return { ok: true };
}
