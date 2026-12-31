// 管理後台：官方帳號 @yo.taipei 與管理員使用。串文、檢舉、會員、公告推播、客服
import { bad, notFound, forbidden, now, readJson, uid, assertClean } from './util.js';
import { requireAdmin, requireAccount, currentAccount, isOfficial } from './auth.js';
import { broadcast, notifyModeration } from './push.js';
import { invalidatePlaces } from './places.js';
import { promoteShop, likeEsc } from './shops.js';

const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,24}$/;

export async function overview({ db, env, request }) {
  await requireAdmin(request, db, env);
  const day = now() - 86_400_000;
  const r = await db.first(
    `SELECT (SELECT COUNT(*) FROM accounts) AS accounts,
            (SELECT COUNT(*) FROM accounts WHERE created_at > ?) AS newAccounts,
            (SELECT COUNT(*) FROM accounts WHERE banned_at IS NOT NULL) AS banned,
            (SELECT COUNT(*) FROM threads WHERE repost_of IS NULL) AS threads,
            (SELECT COUNT(*) FROM threads WHERE repost_of IS NULL AND created_at > ?) AS newThreads,
            (SELECT COUNT(*) FROM threads WHERE hidden = 1) AS hidden,
            (SELECT COUNT(DISTINCT thread_id) FROM thread_reports WHERE status = 'open') AS openReports,
            (SELECT COUNT(*) FROM ads WHERE status = 'pending') AS pendingAds,
            (SELECT COUNT(*) FROM support_tickets WHERE status = 'open') AS openTickets,
            (SELECT COUNT(*) FROM place_edits WHERE status = 'pending') AS pendingEdits,
            (SELECT COUNT(*) FROM push_subs) AS pushSubs,
            (SELECT COUNT(*) FROM client_errors WHERE created_at > ?) AS clientErrors`,
    [day, day, day],
  );
  return r;
}

const ADMIN_THREAD_SELECT = `SELECT t.id, t.content, t.image_url, t.hidden, t.parent_id, t.like_count, t.reply_count, t.created_at,
  a.id AS account_id, a.username, a.display_name, a.verified, a.official, a.banned_at,
  (SELECT COUNT(*) FROM thread_reports r WHERE r.thread_id = t.id AND r.status = 'open') AS open_reports,
  (SELECT GROUP_CONCAT(DISTINCT r.reason) FROM thread_reports r WHERE r.thread_id = t.id AND r.status = 'open') AS reasons
  FROM threads t JOIN accounts a ON a.id = t.account_id`;

const mapAdminThread = (r) => ({
  id: r.id,
  content: r.content,
  imageUrl: r.image_url || null,
  hidden: !!r.hidden,
  isReply: !!r.parent_id,
  likeCount: r.like_count,
  replyCount: r.reply_count,
  createdAt: r.created_at,
  author: { id: r.account_id, username: r.username, displayName: r.display_name, verified: !!r.verified || !!r.official || isOfficial(r.username), banned: !!r.banned_at },
  openReports: r.open_reports || 0,
  reasons: r.reasons ? String(r.reasons).split(',') : [],
});

export async function listThreads({ db, env, request, url }) {
  await requireAdmin(request, db, env);
  const filter = url.searchParams.get('filter') || 'reported';
  const q = (url.searchParams.get('q') || '').trim();
  const before = Number(url.searchParams.get('before')) || now() + 1;
  const where = ['t.repost_of IS NULL', 't.created_at < ?'];
  const args = [before];
  if (filter === 'reported') where.push("EXISTS (SELECT 1 FROM thread_reports r WHERE r.thread_id = t.id AND r.status = 'open')");
  if (filter === 'hidden') where.push('t.hidden = 1');
  if (q) { where.push("(t.content LIKE ? ESCAPE '\\' OR a.username LIKE ? ESCAPE '\\')"); args.push(`%${likeEsc(q)}%`, `%${likeEsc(q)}%`); }
  const rows = await db.all(`${ADMIN_THREAD_SELECT} WHERE ${where.join(' AND ')} ORDER BY t.created_at DESC LIMIT 30`, args);
  return { items: rows.map(mapAdminThread), nextBefore: rows.length === 30 ? rows[rows.length - 1].created_at : null };
}

/** 管理員處理串文：hide／unhide／dismiss（檢舉不成立），可選擇通知作者 */
export async function moderateThread({ db, env, request, params, waitUntil }) {
  await requireAdmin(request, db, env);
  const body = await readJson(request, 3000);
  const row = await db.first('SELECT id, account_id, content FROM threads WHERE id = ?', [params.id]);
  if (!row) throw notFound('找不到這則串文');
  const action = String(body.action || '');
  if (action === 'hide' || action === 'unhide') {
    await db.batch([
      { sql: 'UPDATE threads SET hidden = ? WHERE id = ?', args: [action === 'hide' ? 1 : 0, row.id] },
      { sql: "UPDATE thread_reports SET status = 'resolved' WHERE thread_id = ? AND status = 'open'", args: [row.id] },
    ]);
    if (action === 'hide' && body.notify !== false) {
      await notifyModeration(db, env, waitUntil, row.account_id,
        `你的一則串文因違反社群規範已被隱藏：「${String(row.content).slice(0, 30)}」`,
        `One of your threads was hidden for breaking the community rules: "${String(row.content).slice(0, 30)}"`);
    }
  } else if (action === 'dismiss') {
    await db.execute("UPDATE thread_reports SET status = 'dismissed' WHERE thread_id = ? AND status = 'open'", [row.id]);
  } else {
    throw bad('不支援的操作');
  }
  return { ok: true };
}

export async function listUsers({ db, env, request, url }) {
  await requireAdmin(request, db, env);
  const q = (url.searchParams.get('q') || '').trim();
  const filter = url.searchParams.get('filter') || 'all';
  const where = [];
  const args = [];
  if (q) { where.push("(username LIKE ? ESCAPE '\\' OR display_name LIKE ? ESCAPE '\\' OR email LIKE ? ESCAPE '\\')"); args.push(...Array(3).fill(`%${likeEsc(q)}%`)); }
  if (filter === 'banned') where.push('banned_at IS NOT NULL');
  if (filter === 'verified') where.push('verified = 1');
  if (filter === 'admin') where.push('is_admin = 1');
  const rows = await db.all(
    `SELECT id, email, username, display_name, verified, official, is_admin, banned_at, created_at, last_seen,
       (SELECT COUNT(*) FROM threads WHERE account_id = accounts.id AND repost_of IS NULL) AS posts
     FROM accounts ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY created_at DESC LIMIT 50`,
    args,
  );
  return {
    items: rows.map((r) => ({
      id: r.id, email: r.email, username: r.username, displayName: r.display_name,
      verified: !!r.verified || !!r.official || isOfficial(r.username), isAdmin: !!r.is_admin || isOfficial(r.username),
      banned: !!r.banned_at, official: isOfficial(r.username), posts: r.posts, createdAt: r.created_at, lastSeen: r.last_seen,
    })),
  };
}

/** 停權／解除、藍勾勾、管理員。官方帳號不能被修改 */
export async function updateUser({ db, env, request, params, waitUntil }) {
  const me = await requireAdmin(request, db, env);
  const body = await readJson(request, 2000);
  const row = await db.first('SELECT id, username FROM accounts WHERE id = ?', [params.id]);
  if (!row) throw notFound('找不到這位會員');
  if (isOfficial(row.username)) throw forbidden('官方帳號不能被修改');
  if (row.id === me.id) throw bad('不能修改自己的權限');
  const stmts = [];
  if (typeof body.banned === 'boolean') {
    stmts.push({ sql: 'UPDATE accounts SET banned_at = ? WHERE id = ?', args: [body.banned ? now() : null, row.id] });
    if (body.banned) stmts.push({ sql: 'DELETE FROM sessions WHERE account_id = ?', args: [row.id] });
  }
  if (typeof body.verified === 'boolean') stmts.push({ sql: 'UPDATE accounts SET verified = ? WHERE id = ?', args: [body.verified ? 1 : 0, row.id] });
  if (typeof body.admin === 'boolean') {
    if (!isOfficial(me.username) && me.id !== 'admin-token') throw forbidden('只有官方帳號可以設定管理員');
    stmts.push({ sql: 'UPDATE accounts SET is_admin = ? WHERE id = ?', args: [body.admin ? 1 : 0, row.id] });
  }
  if (!stmts.length) throw bad('沒有要修改的項目');
  await db.batch(stmts);
  if (body.verified === true) await notifyModeration(db, env, waitUntil, row.id, '你的帳號已獲得藍勾勾認證', 'Your account is now verified');
  return { ok: true };
}

/** 公告內容：超過長度就退回，不能偷偷切掉 */
async function readAnnouncement(request) {
  const body = await readJson(request, 30_000);
  const text = (k, max, label) => {
    const v = String(body[k] || '').trim();
    if ([...v].length > max) throw bad(`${label}最多 ${max} 個字，目前 ${[...v].length} 個字`);
    return v || null;
  };
  const zhTitle = text('zhTitle', 80, '中文標題');
  const zhBody = text('zhBody', 2000, '中文內容');
  if (!zhTitle || !zhBody) throw bad('請輸入標題與內容');
  const url = body.url && /^\/(?!\/)/.test(String(body.url)) ? String(body.url).slice(0, 200) : null;
  return { zhTitle, zhBody, enTitle: text('enTitle', 120, '英文標題'), enBody: text('enBody', 4000, '英文內容'), url };
}

export async function sendBroadcast({ db, env, request, waitUntil }) {
  await requireAdmin(request, db, env);
  return { ok: true, devices: await broadcast(db, env, waitUntil, await readAnnouncement(request)) };
}

/** 最近發過的公告（同一則公告每位會員各有一列，用發送時間歸在一起） */
export async function listBroadcasts({ db, env, request }) {
  await requireAdmin(request, db, env);
  const rows = await db.all("SELECT created_at, MIN(title) AS title, MIN(body) AS body, MIN(url) AS url, COUNT(*) AS n, COUNT(read_at) AS seen FROM notifications WHERE kind = 'broadcast' GROUP BY created_at ORDER BY created_at DESC LIMIT 20");
  const parse = (v) => { try { return JSON.parse(v) || {}; } catch { return { zh: v || '' }; } };
  return {
    items: rows.map((r) => {
      const t = parse(r.title); const b = parse(r.body);
      return { id: String(r.created_at), createdAt: r.created_at, zhTitle: t.zh || '', zhBody: b.zh || '', enTitle: t.en && t.en !== t.zh ? t.en : '', enBody: b.en && b.en !== b.zh ? b.en : '', url: r.url || '', members: r.n, seen: r.seen };
    }),
  };
}

/** 修改已發出的公告：直接換掉每位會員通知裡的內容，不會再推播一次 */
export async function editBroadcast({ db, env, request, params }) {
  await requireAdmin(request, db, env);
  const a = await readAnnouncement(request);
  const at = Number(params.id);
  if (!Number.isSafeInteger(at) || !(await db.first("SELECT id FROM notifications WHERE kind = 'broadcast' AND created_at = ? LIMIT 1", [at]))) throw notFound('找不到這則公告');
  await db.execute("UPDATE notifications SET title = ?, body = ?, url = ? WHERE kind = 'broadcast' AND created_at = ?",
    [JSON.stringify({ zh: a.zhTitle, en: a.enTitle || a.zhTitle }), JSON.stringify({ zh: a.zhBody, en: a.enBody || a.zhBody }), a.url, at]);
  return { ok: true, devices: 0 };
}

// ---- 客服 ----
const TOPICS = new Set(['account', 'bug', 'place', 'ads', 'privacy', 'other']);

export async function createTicket({ db, env, request }) {
  const acc = await currentAccount(request, db, env);
  const body = await readJson(request, 6000);
  const email = String(body.email || acc?.email || '').trim().toLowerCase();
  const message = String(body.message || '').trim();
  if (!EMAIL_RE.test(email)) throw bad('Email 格式不正確');
  if (message.length < 5) throw bad('請描述你遇到的問題');
  if (message.length > 2000) throw bad('內容最多 2000 字');
  assertClean(message);
  const recent = await db.first('SELECT COUNT(*) AS n FROM support_tickets WHERE email = ? AND created_at > ?', [email, now() - 3600_000]);
  if ((recent?.n || 0) >= 5) throw bad('送出太頻繁，請稍後再試');
  const id = uid('tk');
  await db.execute('INSERT INTO support_tickets (id, account_id, email, topic, message, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)',
    [id, acc?.id || null, email, TOPICS.has(body.topic) ? body.topic : 'other', message, 'open', now()]);
  return { ok: true, id };
}

export async function myTickets({ db, env, request }) {
  const acc = await currentAccount(request, db, env);
  if (!acc) return { items: [] };
  const rows = await db.all('SELECT * FROM support_tickets WHERE account_id = ? ORDER BY created_at DESC LIMIT 20', [acc.id]);
  return { items: rows.map(mapTicket) };
}

const mapTicket = (r) => ({ id: r.id, email: r.email, topic: r.topic, message: r.message, status: r.status, reply: r.reply || null, createdAt: r.created_at });

export async function listTickets({ db, env, request, url }) {
  await requireAdmin(request, db, env);
  const status = url.searchParams.get('status') || 'open';
  const rows = await db.all('SELECT * FROM support_tickets WHERE status = ? ORDER BY created_at DESC LIMIT 50', [status]);
  return { items: rows.map(mapTicket) };
}

export async function answerTicket({ db, env, request, params, waitUntil }) {
  await requireAdmin(request, db, env);
  const body = await readJson(request, 4000);
  const row = await db.first('SELECT * FROM support_tickets WHERE id = ?', [params.id]);
  if (!row) throw notFound('找不到這筆客服單');
  const reply = body.reply ? String(body.reply).trim().slice(0, 2000) : row.reply;
  const status = body.status === 'open' ? 'open' : 'closed';
  await db.execute('UPDATE support_tickets SET reply = ?, status = ? WHERE id = ?', [reply, status, row.id]);
  if (row.account_id && body.reply) await notifyModeration(db, env, waitUntil, row.account_id, `客服回覆：${reply.slice(0, 80)}`, `Support replied: ${reply.slice(0, 80)}`);
  return { ok: true };
}

export async function listErrors({ db, env, request }) {
  await requireAdmin(request, db, env);
  const rows = await db.all('SELECT * FROM client_errors ORDER BY created_at DESC LIMIT 50');
  return { items: rows.map((r) => ({ id: r.id, platform: r.platform, version: r.version, path: r.path, message: r.message, createdAt: r.created_at })) };
}

/** 管理動作紀錄（最近 200 筆） */
export async function listAudit({ db, env, request }) {
  await requireAdmin(request, db, env);
  const rows = await db.all(
    `SELECT l.id, l.action, l.target, l.created_at, a.username FROM admin_log l LEFT JOIN accounts a ON a.id = l.account_id ORDER BY l.created_at DESC LIMIT 200`);
  return { items: rows.map((r) => ({ id: r.id, action: r.action, target: r.target, at: r.created_at, username: r.username || '管理權杖' })) };
}

/** 資料品質：缺座標、缺地址、疑似歇業、待處理回報、重複地點、資料新鮮度 */
export async function dataQuality({ db, env, request }) {
  await requireAdmin(request, db, env);
  const t = Date.now();
  const year = t - 365 * 86_400_000;
  const [p, s, cells, gone, places] = await Promise.all([
    db.first(`SELECT COUNT(*) AS total,
        SUM(CASE WHEN lat IS NULL OR lng IS NULL THEN 1 ELSE 0 END) AS no_coords,
        SUM(CASE WHEN address IS NULL OR address = '' THEN 1 ELSE 0 END) AS no_address,
        SUM(CASE WHEN address LIKE '%（附近）%' THEN 1 ELSE 0 END) AS approx_address,
        SUM(CASE WHEN hours IS NULL OR hours = '' THEN 1 ELSE 0 END) AS no_hours,
        SUM(CASE WHEN closed = 1 THEN 1 ELSE 0 END) AS closed,
        SUM(CASE WHEN closed = 0 AND updated_at < ? THEN 1 ELSE 0 END) AS stale
      FROM places`, [year]),
    db.first(`SELECT COUNT(*) AS total,
        SUM(CASE WHEN closed = 1 THEN 1 ELSE 0 END) AS closed,
        SUM(CASE WHEN closed = 0 AND (address IS NULL OR address = '') THEN 1 ELSE 0 END) AS no_address,
        SUM(CASE WHEN closed = 0 AND address LIKE '%（附近）%' THEN 1 ELSE 0 END) AS approx_address,
        MAX(updated_at) AS last_update
      FROM shops`),
    db.first('SELECT SUM(CASE WHEN fetched_at = 0 THEN 1 ELSE 0 END) AS queued, COUNT(*) AS total FROM shop_cells'),
    db.all(`SELECT r.place_id, COUNT(DISTINCT r.account_id) AS n, MAX(r.created_at) AS at, COALESCE(p.name, s.name) AS name
      FROM place_reports r LEFT JOIN places p ON p.id = r.place_id LEFT JOIN shops s ON s.id = r.place_id
      WHERE r.kind = 'gone' AND COALESCE(p.closed, s.closed, 0) = 0 GROUP BY r.place_id ORDER BY at DESC LIMIT 30`),
    db.all('SELECT id, name, lat, lng, address, closed FROM places'),
  ]);
  // 重複地點：同名（去空白）且相距 60 公尺內
  const norm = (x) => String(x || '').replace(/\s+/g, '').toLowerCase();
  const dist = (a, b) => {
    const r = Math.PI / 180;
    const x = Math.sin(((b.lat - a.lat) * r) / 2) ** 2 + Math.cos(a.lat * r) * Math.cos(b.lat * r) * Math.sin(((b.lng - a.lng) * r) / 2) ** 2;
    return 12742000 * Math.asin(Math.sqrt(x));
  };
  const byName = new Map();
  for (const x of places) if (!x.closed && Number.isFinite(x.lat)) { const k = norm(x.name); byName.set(k, [...(byName.get(k) || []), x]); }
  const duplicates = [];
  for (const list of byName.values()) {
    for (let i = 0; i < list.length; i++) for (let j = i + 1; j < list.length; j++) {
      if (dist(list[i], list[j]) < 60) duplicates.push({ a: list[i].id, b: list[j].id, name: list[i].name });
    }
  }
  const sample = (f) => places.filter(f).slice(0, 20).map((x) => ({ id: x.id, name: x.name }));
  return {
    places: { total: p.total, noCoords: p.no_coords || 0, noAddress: p.no_address || 0, approxAddress: p.approx_address || 0, noHours: p.no_hours || 0, closed: p.closed || 0, stale: p.stale || 0 },
    shops: { total: s.total, closed: s.closed || 0, noAddress: s.no_address || 0, approxAddress: s.approx_address || 0, lastUpdate: s.last_update || 0 },
    cells: { total: cells?.total || 0, queued: cells?.queued || 0 },
    goneReports: gone.map((g) => ({ id: g.place_id, name: g.name || g.place_id, reporters: g.n, at: g.at })),
    duplicates: duplicates.slice(0, 30),
    missingCoords: sample((x) => !x.closed && !Number.isFinite(x.lat)),
    missingAddress: sample((x) => !x.closed && !x.address),
  };
}

/** 管理員把地點標成歇業／恢復營業 */
export async function setClosed({ db, env, request, params }) {
  await requireAdmin(request, db, env);
  const body = await request.json().catch(() => ({}));
  const v = body.closed ? 1 : 0;
  await db.execute('UPDATE places SET closed = ?, closed_by = ? WHERE id = ?', [v, v ? 'admin' : null, params.id]);
  await db.execute('UPDATE shops SET closed = ?, closed_by = ? WHERE id = ?', [v, v ? 'admin' : null, params.id]);
  invalidatePlaces();
  return { ok: true, closed: !!v };
}

// ---- 建議修改（地址、營業時間、電話…） ----
const EDIT_FIELDS = { name: 60, address: 160, hours: 200, phone: 40, website: 300 };

/** POST /api/places/:id/edits {field, value} —— 會員送出，管理員核准後才生效 */
export async function suggestEdit({ db, env, request, params }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 4000);
  const field = String(body.field || '');
  if (!(field in EDIT_FIELDS)) throw bad('不支援修改這個欄位');
  const value = String(body.value || '').trim();
  if (!value) throw bad('請填寫正確的內容');
  if (value.length > EDIT_FIELDS[field]) throw bad(`最多 ${EDIT_FIELDS[field]} 個字`);
  if (field === 'website' && !/^https?:\/\/\S+$/i.test(value)) throw bad('網站網址要以 http:// 或 https:// 開頭');
  assertClean(value);
  await promoteShop(db, params.id);
  const place = await db.first('SELECT * FROM places WHERE id = ?', [params.id]);
  if (!place) throw notFound('找不到這個地點');
  if (String(place[field] || '') === value) throw bad('和目前的資料一樣，不用修改');
  const recent = await db.first('SELECT COUNT(*) AS n FROM place_edits WHERE account_id = ? AND created_at > ?', [acc.id, now() - 86_400_000]);
  if ((recent?.n || 0) >= 30) throw bad('今天送出的修改已達上限');
  const id = uid('ed');
  await db.execute('INSERT INTO place_edits (id, place_id, account_id, field, old_value, value, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)',
    [id, params.id, acc.id, field, place[field] || null, value, 'pending', now()]);
  if (acc.isAdmin) { await applyEdit(db, { place_id: params.id, field, value }); await db.execute("UPDATE place_edits SET status = 'approved', reviewed_at = ? WHERE id = ?", [now(), id]); }
  return { ok: true, id, applied: !!acc.isAdmin };
}

async function applyEdit(db, { place_id: id, field, value }) {
  if (!(field in EDIT_FIELDS)) throw bad('不支援修改這個欄位');
  await db.batch([
    { sql: `UPDATE places SET ${field} = ?, updated_at = ? WHERE id = ?`, args: [value, now(), id] },
    // 記在 locked，每週匯入才不會把核准過的內容蓋掉
    { sql: `UPDATE shops SET ${field} = ?, locked = CASE WHEN COALESCE(locked, '') LIKE ? THEN locked ELSE COALESCE(locked, ',') || ? END WHERE id = ?`, args: [value, `%,${field},%`, `${field},`, id] },
  ]);
  invalidatePlaces();
}

export async function listEdits({ db, env, request }) {
  await requireAdmin(request, db, env);
  const rows = await db.all(
    `SELECT e.*, p.name AS place_name, a.username FROM place_edits e LEFT JOIN places p ON p.id = e.place_id LEFT JOIN accounts a ON a.id = e.account_id
     WHERE e.status = 'pending' ORDER BY e.created_at ASC LIMIT 100`);
  return { items: rows.map((r) => ({ id: r.id, placeId: r.place_id, placeName: r.place_name || r.place_id, field: r.field, oldValue: r.old_value, value: r.value, username: r.username || '', createdAt: r.created_at })) };
}

export async function reviewEdit({ db, env, request, params, waitUntil }) {
  await requireAdmin(request, db, env);
  const body = await readJson(request, 1000);
  const e = await db.first("SELECT * FROM place_edits WHERE id = ? AND status = 'pending'", [params.id]);
  if (!e) throw notFound('這筆建議已經處理過了');
  const ok = body.action === 'approve';
  if (ok) await applyEdit(db, e);
  await db.execute('UPDATE place_edits SET status = ?, reviewed_at = ? WHERE id = ?', [ok ? 'approved' : 'rejected', now(), e.id]);
  if (ok && e.account_id) {
    const p = await db.first('SELECT name FROM places WHERE id = ?', [e.place_id]);
    await notifyModeration(db, env, waitUntil, e.account_id, `你建議的修改已採用：${p?.name || ''}`, `Your suggested edit was accepted: ${p?.name || ''}`);
  }
  return { ok: true };
}
