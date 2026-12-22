// 串文（類 Threads）：發文、回覆樹、引用、轉發、按讚、追蹤、個人頁、圖片上傳
import { bad, notFound, forbidden, now, readJson, uid, tooMany, assertClean, HttpError } from './util.js';
import { requireAccount, currentAccount, requireAdmin, isOfficial } from './auth.js';
import { notify } from './push.js';
import { throttle } from './auth.js';
import { matchPlace, invalidatePlaces } from './places.js';
import { promoteShop, likeEsc } from './shops.js';

const MAX_LEN = 500;
const DATA_URL_RE = /^data:(image\/(?:png|jpe?g|gif|webp));base64,([A-Za-z0-9+/=\s]+)$/;

const SELECT = `SELECT t.*, a.username, a.display_name, a.verified, a.official, a.avatar_url, p.name AS place_name, p.address AS place_address
  FROM threads t JOIN accounts a ON a.id = t.account_id AND a.banned_at IS NULL LEFT JOIN places p ON p.id = t.place_id`;

async function decorate(db, rows, viewerId) {
  if (!rows.length) return [];
  // 轉發：顯示原文
  const originIds = [...new Set(rows.map((r) => r.repost_of).filter(Boolean))];
  const quoteIds = [...new Set(rows.map((r) => r.quote_id).filter(Boolean))];
  const extraIds = [...new Set([...originIds, ...quoteIds])];
  const extra = extraIds.length ? await db.all(`${SELECT} WHERE t.id IN (${extraIds.map(() => '?').join(',')})`, extraIds) : [];
  const byId = new Map(extra.map((r) => [r.id, r]));
  // 轉發原文的引用
  const nestedQuoteIds = [...new Set(extra.map((r) => r.quote_id).filter((x) => x && !byId.has(x)))];
  if (nestedQuoteIds.length) for (const r of await db.all(`${SELECT} WHERE t.id IN (${nestedQuoteIds.map(() => '?').join(',')})`, nestedQuoteIds)) byId.set(r.id, r);
  const contentRows = rows.map((r) => (r.repost_of ? byId.get(r.repost_of) : r)).filter(Boolean);
  const ids = [...new Set(contentRows.map((r) => r.id))];
  let liked = new Set(); let reposted = new Set();
  if (viewerId && ids.length) {
    const ph = ids.map(() => '?').join(',');
    liked = new Set((await db.all(`SELECT thread_id FROM thread_likes WHERE account_id = ? AND thread_id IN (${ph})`, [viewerId, ...ids])).map((r) => r.thread_id));
    reposted = new Set((await db.all(`SELECT repost_of FROM threads WHERE account_id = ? AND repost_of IN (${ph})`, [viewerId, ...ids])).map((r) => r.repost_of));
  }
  const mapOne = (r, withQuote = true) => ({
    id: r.id,
    author: { id: r.account_id, username: r.username, displayName: r.display_name, verified: !!r.verified || !!r.official || isOfficial(r.username), avatarUrl: r.avatar_url || null },
    content: r.hidden ? '' : r.content,
    hidden: !!r.hidden,
    deleted: !!r.hidden && !r.content && !r.image_url,
    imageUrl: r.hidden ? null : r.image_url || null,
    place: r.place_id ? { id: r.place_id, name: r.place_name, address: r.place_address } : null,
    placeText: r.place_id ? null : r.place_text || null,
    parentId: r.parent_id || null,
    rootId: r.root_id || null,
    likeCount: r.like_count,
    replyCount: r.reply_count,
    repostCount: r.repost_count,
    likedByMe: liked.has(r.id),
    repostedByMe: reposted.has(r.id),
    mine: !!viewerId && viewerId === r.account_id,
    createdAt: r.created_at,
    quote: withQuote && r.quote_id && byId.get(r.quote_id) ? mapOne(byId.get(r.quote_id), false) : null,
  });
  return rows.map((r) => {
    if (r.repost_of) {
      const o = byId.get(r.repost_of);
      if (!o) return null;
      return { ...mapOne(o), repostedBy: { username: r.username, displayName: r.display_name, verified: !!r.verified || !!r.official || isOfficial(r.username), at: r.created_at }, feedId: r.id };
    }
    return { ...mapOne(r), feedId: r.id };
  }).filter(Boolean);
}

export async function listThreads({ db, env, request, url }) {
  const viewer = await currentAccount(request, db, env);
  const feed = url.searchParams.get('feed') || 'foryou';
  const before = Number(url.searchParams.get('before')) || now() + 1;
  const limit = Math.min(Number(url.searchParams.get('limit')) || 20, 40);
  let rows;
  if (feed === 'following') {
    if (!viewer) return { items: [], nextBefore: null };
    rows = await db.all(
      `${SELECT} WHERE t.parent_id IS NULL AND t.hidden = 0 AND t.created_at < ?
       AND (t.account_id = ? OR t.account_id IN (SELECT followee_id FROM follows WHERE follower_id = ?))
       ORDER BY t.created_at DESC LIMIT ?`, [before, viewer.id, viewer.id, limit]);
  } else if (feed === 'place') {
    const placeId = url.searchParams.get('placeId');
    rows = await db.all(`${SELECT} WHERE t.place_id = ? AND t.hidden = 0 AND t.repost_of IS NULL AND t.created_at < ? ORDER BY t.created_at DESC LIMIT ?`, [placeId, before, limit]);
  } else {
    rows = await db.all(`${SELECT} WHERE t.parent_id IS NULL AND t.hidden = 0 AND t.created_at < ? ORDER BY t.created_at DESC LIMIT ?`, [before, limit]);
  }
  const items = await decorate(db, rows, viewer?.id);
  return { items, nextBefore: rows.length === limit ? rows[rows.length - 1].created_at : null };
}

export async function getThread({ db, env, request, params }) {
  const viewer = await currentAccount(request, db, env);
  const row = await db.first(`${SELECT} WHERE t.id = ?`, [params.id]);
  if (!row || row.repost_of) throw notFound('找不到這則串文');
  // 往上找祖先（最多 10 層）
  const ancestors = [];
  let cur = row;
  for (let i = 0; i < 10 && cur.parent_id; i++) {
    cur = await db.first(`${SELECT} WHERE t.id = ?`, [cur.parent_id]);
    if (!cur) break;
    ancestors.unshift(cur);
  }
  const replies = await db.all(`${SELECT} WHERE t.parent_id = ? ORDER BY t.created_at ASC LIMIT 100`, [row.id]);
  // 每則回覆附上第一則子回覆，呈現樹狀
  const childIds = replies.map((r) => r.id);
  const nested = childIds.length
    ? await db.all(`${SELECT} WHERE t.parent_id IN (${childIds.map(() => '?').join(',')}) ORDER BY t.created_at ASC`, childIds)
    : [];
  const firstChild = new Map();
  for (const n of nested) if (!firstChild.has(n.parent_id)) firstChild.set(n.parent_id, n);
  const [main] = await decorate(db, [row], viewer?.id);
  const anc = await decorate(db, ancestors, viewer?.id);
  const reps = await decorate(db, replies, viewer?.id);
  const kids = await decorate(db, [...firstChild.values()], viewer?.id);
  const kidByParent = new Map(kids.map((k) => [k.parentId, k]));
  return { thread: main, ancestors: anc, replies: reps.map((r) => ({ ...r, firstReply: kidByParent.get(r.id) || null })) };
}

export async function createThread({ db, env, request, url, waitUntil }) {
  const acc = await requireAccount(request, db, env);
  await throttle(db, `post:${acc.id}`, 15, 600_000);
  const body = await readJson(request, 20_000);
  const content = String(body.content || '').trim();
  let imageUrl = body.imageUrl ? String(body.imageUrl) : null;
  if (!content && !imageUrl) throw bad('請輸入內容');
  if (content.length > MAX_LEN) throw bad(`內容最多 ${MAX_LEN} 個字`);
  if (imageUrl) {
    // 只接受自己上傳到遊台北的圖片（外站圖片會讓對方網站知道誰看過貼文）
    const m = /\/api\/uploads\/(img[-_][A-Za-z0-9_-]+)$/.exec(imageUrl);
    const up = m && (await db.first('SELECT id FROM uploads WHERE id = ? AND account_id = ?', [m[1], acc.id]));
    if (!up) throw bad('圖片不正確，請重新選一張');
    imageUrl = `${url.origin}/api/uploads/${up.id}`;
  }
  const placeText = body.placeText ? String(body.placeText).trim().slice(0, 120) : null;
  assertClean(content, placeText);
  const t = now();
  const recent = await db.first('SELECT COUNT(*) AS n FROM threads WHERE account_id = ? AND created_at > ? AND repost_of IS NULL', [acc.id, t - 600_000]);
  if ((recent?.n || 0) >= 15) throw tooMany('發文太頻繁，請稍後再試');
  let parent = null;
  if (body.parentId) {
    parent = await db.first('SELECT id, root_id, hidden, account_id FROM threads WHERE id = ? AND repost_of IS NULL', [String(body.parentId)]);
    if (!parent) throw notFound('要回覆的串文不存在');
  }
  let quoteId = null;
  let quoteOwner = null;
  if (body.quoteId) {
    const q = await db.first('SELECT id, account_id FROM threads WHERE id = ? AND repost_of IS NULL', [String(body.quoteId)]);
    if (!q) throw notFound('要引用的串文不存在');
    quoteId = q.id;
    quoteOwner = q.account_id;
  }
  // 從清單選的地點直接用 id（全部商家都能標）；手打的才用名稱比對
  let place = null;
  if (body.placeId) {
    if (await promoteShop(db, String(body.placeId))) invalidatePlaces();
    place = await db.first('SELECT id, name FROM places WHERE id = ?', [String(body.placeId)]);
  }
  if (!place && placeText) place = await matchPlace(db, placeText);
  const id = uid('th');
  const stmts = [{
    sql: `INSERT INTO threads (id, account_id, parent_id, root_id, quote_id, repost_of, content, image_url, place_id, place_text, like_count, reply_count, repost_count, hidden, created_at)
          VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, 0, 0, 0, 0, ?)`,
    args: [id, acc.id, parent?.id || null, parent ? parent.root_id || parent.id : null, quoteId, content, imageUrl, place?.id || null, placeText, t],
  }];
  if (parent) stmts.push({ sql: 'UPDATE threads SET reply_count = reply_count + 1 WHERE id = ?', args: [parent.id] });
  await db.batch(stmts);
  const wu = waitUntil || ((p) => p?.catch?.(() => {}));
  if (parent) await notify(db, env, wu, { accountId: parent.account_id, kind: 'reply', actorId: acc.id, threadId: id }).catch(() => {});
  if (quoteId) await notify(db, env, wu, { accountId: quoteOwner, kind: 'quote', actorId: acc.id, threadId: id }).catch(() => {});
  const [item] = await decorate(db, [await db.first(`${SELECT} WHERE t.id = ?`, [id])], acc.id);
  return { thread: item, matchedPlace: place ? { id: place.id, name: place.name } : null };
}

export async function deleteThread({ db, env, request, params }) {
  const acc = await requireAccount(request, db, env);
  const row = await db.first('SELECT id, account_id, parent_id, repost_of FROM threads WHERE id = ?', [params.id]);
  if (!row) throw notFound('找不到這則串文');
  if (row.account_id !== acc.id && !acc.isAdmin) throw forbidden('只能刪除自己的串文');
  const hasReplies = !row.repost_of && (await db.first('SELECT 1 AS x FROM threads WHERE parent_id = ? LIMIT 1', [row.id]));
  if (hasReplies) {
    // 底下還有別人的回覆：內容全部清掉，只留空殼，回覆才不會變成單獨的貼文跑到動態裡
    await db.batch([
      { sql: 'DELETE FROM thread_likes WHERE thread_id = ?', args: [row.id] },
      { sql: 'DELETE FROM threads WHERE repost_of = ?', args: [row.id] },
      { sql: "UPDATE thread_reports SET status = 'resolved' WHERE thread_id = ? AND status = 'open'", args: [row.id] },
      { sql: "UPDATE threads SET content = '', image_url = NULL, place_id = NULL, place_text = NULL, quote_id = NULL, hidden = 1, like_count = 0, repost_count = 0 WHERE id = ?", args: [row.id] },
    ]);
    return { ok: true };
  }
  const stmts = [
    { sql: 'DELETE FROM thread_likes WHERE thread_id = ?', args: [row.id] },
    { sql: 'DELETE FROM threads WHERE repost_of = ?', args: [row.id] },
    { sql: 'UPDATE threads SET quote_id = NULL WHERE quote_id = ?', args: [row.id] },
    { sql: 'DELETE FROM thread_reports WHERE thread_id = ?', args: [row.id] },
    { sql: 'DELETE FROM threads WHERE id = ?', args: [row.id] },
  ];
  if (row.parent_id) stmts.push({ sql: 'UPDATE threads SET reply_count = MAX(reply_count - 1, 0) WHERE id = ?', args: [row.parent_id] });
  if (row.repost_of) stmts.push({ sql: 'UPDATE threads SET repost_count = MAX(repost_count - 1, 0) WHERE id = ?', args: [row.repost_of] });
  await db.batch(stmts);
  return { ok: true };
}

export async function toggleLike({ db, env, request, params, waitUntil }) {
  const acc = await requireAccount(request, db, env);
  const row = await db.first('SELECT id, account_id FROM threads WHERE id = ? AND repost_of IS NULL', [params.id]);
  if (!row) throw notFound('找不到這則串文');
  const had = await db.first('SELECT 1 AS x FROM thread_likes WHERE thread_id = ? AND account_id = ?', [params.id, acc.id]);
  if (had) {
    await db.batch([
      { sql: 'DELETE FROM thread_likes WHERE thread_id = ? AND account_id = ?', args: [params.id, acc.id] },
      { sql: 'UPDATE threads SET like_count = MAX(like_count - 1, 0) WHERE id = ?', args: [params.id] },
    ]);
  } else {
    await db.batch([
      { sql: 'INSERT OR IGNORE INTO thread_likes (thread_id, account_id, created_at) VALUES (?, ?, ?)', args: [params.id, acc.id, now()] },
      { sql: 'UPDATE threads SET like_count = like_count + 1 WHERE id = ?', args: [params.id] },
    ]);
    await notify(db, env, waitUntil || (() => {}), { accountId: row.account_id, kind: 'like', actorId: acc.id, threadId: row.id }).catch(() => {});
  }
  const r = await db.first('SELECT like_count FROM threads WHERE id = ?', [params.id]);
  return { liked: !had, likeCount: r?.like_count ?? 0 };
}

export async function toggleRepost({ db, env, request, params, waitUntil }) {
  const acc = await requireAccount(request, db, env);
  const row = await db.first('SELECT id, account_id FROM threads WHERE id = ? AND repost_of IS NULL AND hidden = 0', [params.id]);
  if (!row) throw notFound('找不到這則串文');
  const had = await db.first('SELECT id FROM threads WHERE repost_of = ? AND account_id = ?', [params.id, acc.id]);
  if (had) {
    await db.batch([
      { sql: 'DELETE FROM threads WHERE id = ?', args: [had.id] },
      { sql: 'UPDATE threads SET repost_count = MAX(repost_count - 1, 0) WHERE id = ?', args: [params.id] },
    ]);
  } else {
    await db.batch([
      { sql: "INSERT INTO threads (id, account_id, repost_of, content, created_at) VALUES (?, ?, ?, '', ?)", args: [uid('rt'), acc.id, params.id, now()] },
      { sql: 'UPDATE threads SET repost_count = repost_count + 1 WHERE id = ?', args: [params.id] },
    ]);
    await notify(db, env, waitUntil || (() => {}), { accountId: row.account_id, kind: 'repost', actorId: acc.id, threadId: row.id }).catch(() => {});
  }
  const r = await db.first('SELECT repost_count FROM threads WHERE id = ?', [params.id]);
  return { reposted: !had, repostCount: r?.repost_count ?? 0 };
}

export async function getProfile({ db, env, request, params, url }) {
  const viewer = await currentAccount(request, db, env);
  const acc = await db.first('SELECT id, username, display_name, bio, verified, official, banned_at, avatar_url, location, website, created_at FROM accounts WHERE username = ?', [params.username]);
  if (!acc || (acc.banned_at && !viewer?.isAdmin)) throw notFound('找不到這位使用者');
  const tab = url.searchParams.get('tab') || 'threads';
  const before = Number(url.searchParams.get('before')) || now() + 1;
  const where = tab === 'replies' ? 't.parent_id IS NOT NULL' : 't.parent_id IS NULL';
  const rows = await db.all(`${SELECT} WHERE t.account_id = ? AND ${where} AND t.hidden = 0 AND t.created_at < ? ORDER BY t.created_at DESC LIMIT 20`, [acc.id, before]);
  const stats = await db.first(
    `SELECT (SELECT COUNT(*) FROM follows WHERE followee_id = ?) AS followers, (SELECT COUNT(*) FROM follows WHERE follower_id = ?) AS following`, [acc.id, acc.id]);
  const following = viewer ? !!(await db.first('SELECT 1 AS x FROM follows WHERE follower_id = ? AND followee_id = ?', [viewer.id, acc.id])) : false;
  return {
    profile: { id: acc.id, username: acc.username, displayName: acc.display_name, bio: acc.bio || '', verified: !!acc.verified || !!acc.official || isOfficial(acc.username), banned: !!acc.banned_at, avatarUrl: acc.avatar_url || null, location: acc.location || null, website: acc.website || null, createdAt: acc.created_at, followers: stats.followers, following: stats.following, followedByMe: following, isMe: viewer?.id === acc.id },
    items: await decorate(db, rows, viewer?.id),
    nextBefore: rows.length === 20 ? rows[rows.length - 1].created_at : null,
  };
}

export async function toggleFollow({ db, env, request, params, waitUntil }) {
  const acc = await requireAccount(request, db, env);
  const target = await db.first('SELECT id FROM accounts WHERE username = ?', [params.username]);
  if (!target) throw notFound('找不到這位使用者');
  if (target.id === acc.id) throw bad('不能追蹤自己');
  const had = await db.first('SELECT 1 AS x FROM follows WHERE follower_id = ? AND followee_id = ?', [acc.id, target.id]);
  if (had) await db.execute('DELETE FROM follows WHERE follower_id = ? AND followee_id = ?', [acc.id, target.id]);
  else {
    await db.execute('INSERT OR IGNORE INTO follows (follower_id, followee_id, created_at) VALUES (?, ?, ?)', [acc.id, target.id, now()]);
    await notify(db, env, waitUntil || (() => {}), { accountId: target.id, kind: 'follow', actorId: acc.id, url: `/@${acc.username}` }).catch(() => {});
  }
  const n = await db.first('SELECT COUNT(*) AS n FROM follows WHERE followee_id = ?', [target.id]);
  return { following: !had, followers: n?.n ?? 0 };
}

export async function searchUsers({ db, url }) {
  const q = (url.searchParams.get('q') || '').trim();
  if (!q) return { items: [] };
  const rows = await db.all("SELECT username, display_name, bio, verified, official, avatar_url FROM accounts WHERE banned_at IS NULL AND (username LIKE ? ESCAPE '\\' OR display_name LIKE ? ESCAPE '\\') ORDER BY official DESC, verified DESC, created_at DESC LIMIT 20", [`%${likeEsc(q)}%`, `%${likeEsc(q)}%`]);
  return { items: rows.map((r) => ({ username: r.username, displayName: r.display_name, bio: r.bio, verified: !!r.verified || !!r.official || isOfficial(r.username), avatarUrl: r.avatar_url || null })) };
}

const REPORT_REASONS = new Set(['spam', 'harassment', 'false', 'illegal', 'other']);

export async function reportThread({ db, env, request, params }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 3000);
  const reason = REPORT_REASONS.has(body.reason) ? body.reason : 'other';
  const row = await db.first('SELECT id FROM threads WHERE id = ?', [params.id]);
  if (!row) throw notFound('找不到這則串文');
  await db.execute(
    `INSERT INTO thread_reports (id, thread_id, account_id, reason, note, status, created_at) VALUES (?, ?, ?, ?, ?, 'open', ?)
     ON CONFLICT(thread_id, account_id) DO UPDATE SET reason = excluded.reason, note = excluded.note, status = 'open'`,
    [uid('rp'), row.id, acc.id, reason, body.note ? String(body.note).slice(0, 300) : null, now()],
  );
  return { ok: true };
}

export async function hideThread({ db, env, request, params }) {
  await requireAdmin(request, db, env);
  const body = await readJson(request, 1000).catch(() => ({}));
  const hidden = body.hidden === false ? 0 : 1;
  await db.batch([
    { sql: 'UPDATE threads SET hidden = ? WHERE id = ?', args: [hidden, params.id] },
    { sql: "UPDATE thread_reports SET status = 'resolved' WHERE thread_id = ? AND status = 'open'", args: [params.id] },
  ]);
  return { ok: true, hidden: !!hidden };
}

const b64ToBytes = (b64) => Uint8Array.from(atob(b64), (c) => c.charCodeAt(0));

/** 用檔頭判斷圖片格式；不是圖片回傳 null */
export function sniffImage(b) {
  if (b.length >= 8 && b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47) return 'image/png';
  if (b.length >= 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return 'image/jpeg';
  if (b.length >= 6 && b[0] === 0x47 && b[1] === 0x49 && b[2] === 0x46 && b[3] === 0x38) return 'image/gif';
  if (b.length >= 12 && b[0] === 0x52 && b[1] === 0x49 && b[2] === 0x46 && b[3] === 0x46 && b[8] === 0x57 && b[9] === 0x45 && b[10] === 0x42 && b[11] === 0x50) return 'image/webp';
  return null;
}

export async function uploadImage({ db, env, request, url }) {
  const acc = await requireAccount(request, db, env);
  const body = await readJson(request, 8_000_000);
  const m = DATA_URL_RE.exec(String(body.dataUrl || ''));
  if (!m) throw bad('只接受 PNG / JPEG / GIF / WebP 圖片');
  const mime = m[1] === 'image/jpg' ? 'image/jpeg' : m[1];
  const b64 = m[2].replace(/\s+/g, '');
  const size = Math.floor((b64.length * 3) / 4);
  // 依檔案內容判斷真正格式，不只相信宣告的 MIME
  const head = b64ToBytes(b64.slice(0, 24));
  const real = sniffImage(head);
  if (!real) throw bad('檔案不是有效的圖片');
  if (real !== mime) throw bad('圖片格式和檔案內容不符');
  const useR2 = !!env.IMAGES;
  const useKv = !useR2 && !!env.IMAGES_KV;
  const maxBytes = useR2 || useKv ? 5_000_000 : 750_000;
  if (size > maxBytes) throw new HttpError(413, `圖片太大（上限 ${Math.round(maxBytes / 1000)} KB）`, 'too_large');
  const t = now();
  const recent = await db.first('SELECT COUNT(*) AS n FROM uploads WHERE account_id = ? AND created_at > ?', [acc.id, t - 3600_000]);
  if ((recent?.n ?? 0) >= 20) throw tooMany('一小時內最多上傳 20 張圖片');
  const id = uid('img');
  if (useR2) {
    await env.IMAGES.put(id, b64ToBytes(b64), { httpMetadata: { contentType: mime } });
    await db.execute('INSERT INTO uploads (id, account_id, mime, size, data_b64, r2_key, created_at) VALUES (?, ?, ?, ?, NULL, ?, ?)', [id, acc.id, mime, size, id, t]);
  } else if (useKv) {
    // Workers KV（免費方案即可使用，單檔上限 25MB）
    await env.IMAGES_KV.put(id, b64ToBytes(b64), { metadata: { mime } });
    await db.execute('INSERT INTO uploads (id, account_id, mime, size, data_b64, r2_key, created_at) VALUES (?, ?, ?, ?, NULL, ?, ?)', [id, acc.id, mime, size, `kv:${id}`, t]);
  } else {
    await db.execute('INSERT INTO uploads (id, account_id, mime, size, data_b64, r2_key, created_at) VALUES (?, ?, ?, ?, ?, NULL, ?)', [id, acc.id, mime, size, b64, t]);
  }
  return { id, url: `${url.origin}/api/uploads/${id}`, size, mime };
}

export async function getImage({ db, env, params }) {
  const row = await db.first('SELECT mime, data_b64, r2_key FROM uploads WHERE id = ?', [params.id]);
  if (!row) throw notFound('找不到圖片');
  let bytes;
  if (row.r2_key && row.r2_key.startsWith('kv:')) {
    const buf = env.IMAGES_KV ? await env.IMAGES_KV.get(row.r2_key.slice(3), 'arrayBuffer') : null;
    if (!buf) throw notFound('找不到圖片');
    bytes = buf;
  } else if (row.r2_key) {
    const obj = env.IMAGES ? await env.IMAGES.get(row.r2_key) : null;
    if (!obj) throw notFound('找不到圖片');
    bytes = await obj.arrayBuffer();
  } else bytes = b64ToBytes(row.data_b64 || '');
  const safe = ['image/png', 'image/jpeg', 'image/gif', 'image/webp'].includes(row.mime) ? row.mime : 'application/octet-stream';
  return new Response(bytes, { headers: { 'content-type': safe, 'cache-control': 'public, max-age=31536000, immutable', 'access-control-allow-origin': '*', 'x-content-type-options': 'nosniff', 'content-security-policy': "default-src 'none'; img-src 'self'; style-src 'unsafe-inline'", 'content-disposition': 'inline' } });
}
