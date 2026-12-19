// 台北玩家動態牆：貼文、按讚、留言、圖片上傳
import { requireUser, peekUserId, requireAdmin } from '../auth.js';
import { mapPost, mapComment } from '../mappers.js';
import { POST_TAGS, STICKERS } from './content.js';
import {
  HttpError, assertClean, bad, clampInt, forbidden, isHttpUrl, notFound, now, oneOf, readJson, str, tooMany, uid, DISTRICT_IDS,
} from '../util.js';

const POST_SELECT = `SELECT p.*, s.name_zh AS spot_name_zh, s.name_en AS spot_name_en,
  CASE WHEN ? IS NULL THEN 0 WHEN EXISTS (SELECT 1 FROM post_likes l WHERE l.post_id = p.id AND l.user_id = ?) THEN 1 ELSE 0 END AS liked
  FROM posts p LEFT JOIN spots s ON s.id = p.spot_id`;

export async function listPosts({ db, url, request }) {
  const p = url.searchParams;
  const userId = peekUserId(request);
  const where = ['p.hidden = 0'];
  const args = [userId, userId];
  const district = p.get('district');
  if (district) { where.push('p.district_id = ?'); args.push(district); }
  const tag = p.get('tag');
  if (tag) { where.push('p.tag = ?'); args.push(tag); }
  const spot = p.get('spot');
  if (spot) { where.push('p.spot_id = ?'); args.push(spot); }
  if (p.get('mine') === '1' && userId) { where.push('p.user_id = ?'); args.push(userId); }
  const before = Number(p.get('before'));
  if (Number.isFinite(before) && before > 0) { where.push('p.created_at < ?'); args.push(before); }
  const limit = clampInt(p.get('limit'), 1, 50, 20);
  const rows = await db.all(`${POST_SELECT} WHERE ${where.join(' AND ')} ORDER BY p.created_at DESC LIMIT ${limit}`, args);
  const items = rows.map((r) => mapPost(r, userId));
  return { items, nextCursor: items.length === limit ? String(items[items.length - 1].createdAt) : null };
}

export async function getPost({ db, params, request }) {
  const userId = peekUserId(request);
  const r = await db.first(`${POST_SELECT} WHERE p.id = ? AND p.hidden = 0`, [userId, userId, params.id]);
  if (!r) throw notFound('找不到這篇貼文');
  return mapPost(r, userId);
}

export async function createPost({ db, request }) {
  const u = await requireUser(request, db);
  const body = await readJson(request);
  const title = str(body, 'title', { required: true, min: 1, max: 60, label: '標題' });
  const content = str(body, 'content', { required: true, min: 1, max: 2000, label: '內文', trim: true });
  const districtId = oneOf(str(body, 'districtId', { required: true, label: '行政區' }), DISTRICT_IDS, '行政區');
  const tag = oneOf(str(body, 'tag', { required: true, label: '分類標籤' }), POST_TAGS, '分類標籤');
  const sticker = str(body, 'sticker', { max: 32, label: '貼紙' });
  if (sticker && !STICKERS.includes(sticker)) throw bad('貼紙不正確');
  const imageUrl = str(body, 'imageUrl', { max: 500, label: '圖片網址' });
  if (imageUrl && !isHttpUrl(imageUrl)) throw bad('圖片網址必須是 http(s) 連結');
  const spotId = str(body, 'spotId', { max: 64, label: '關聯景點' });
  if (spotId) {
    const s = await db.first('SELECT id FROM spots WHERE id = ?', [spotId]);
    if (!s) throw bad('關聯景點不存在');
  }
  assertClean(title, content);
  const t = now();
  const recent = await db.first('SELECT COUNT(*) AS n FROM posts WHERE user_id = ? AND created_at > ?', [u.id, t - 3600_000]);
  if ((recent?.n ?? 0) >= 10) throw tooMany('一小時內最多發 10 篇貼文');
  const id = uid('post');
  await db.execute(
    'INSERT INTO posts (id, user_id, nickname, title, content, district_id, tag, sticker, image_url, spot_id, like_count, comment_count, hidden, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, ?, ?)',
    [id, u.id, u.nickname, title, content, districtId, tag, sticker, imageUrl, spotId, t, t],
  );
  return getPost({ db, params: { id }, request });
}

export async function deletePost({ db, params, request }) {
  const u = await requireUser(request, db);
  const r = await db.first('SELECT user_id FROM posts WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這篇貼文');
  if (r.user_id !== u.id) throw forbidden('只能刪除自己的貼文');
  await db.batch([
    { sql: 'DELETE FROM post_likes WHERE post_id = ?', args: [params.id] },
    { sql: 'DELETE FROM post_comments WHERE post_id = ?', args: [params.id] },
    { sql: 'DELETE FROM posts WHERE id = ?', args: [params.id] },
  ]);
  return { ok: true };
}

export async function toggleLike({ db, params, request }) {
  const u = await requireUser(request, db);
  const p = await db.first('SELECT id FROM posts WHERE id = ? AND hidden = 0', [params.id]);
  if (!p) throw notFound('找不到這篇貼文');
  const existing = await db.first('SELECT 1 AS x FROM post_likes WHERE post_id = ? AND user_id = ?', [params.id, u.id]);
  const recount = { sql: 'UPDATE posts SET like_count = (SELECT COUNT(*) FROM post_likes WHERE post_id = ?) WHERE id = ?', args: [params.id, params.id] };
  if (existing) {
    await db.batch([{ sql: 'DELETE FROM post_likes WHERE post_id = ? AND user_id = ?', args: [params.id, u.id] }, recount]);
  } else {
    await db.batch([{ sql: 'INSERT OR IGNORE INTO post_likes (post_id, user_id, created_at) VALUES (?, ?, ?)', args: [params.id, u.id, now()] }, recount]);
  }
  const r = await db.first('SELECT like_count FROM posts WHERE id = ?', [params.id]);
  return { liked: !existing, likeCount: r?.like_count ?? 0 };
}

export async function listComments({ db, params, request }) {
  const userId = peekUserId(request);
  const rows = await db.all('SELECT * FROM post_comments WHERE post_id = ? ORDER BY created_at ASC LIMIT 300', [params.id]);
  return { items: rows.map((r) => mapComment(r, userId)) };
}

export async function createComment({ db, params, request }) {
  const u = await requireUser(request, db);
  const body = await readJson(request);
  const content = str(body, 'content', { required: true, min: 1, max: 500, label: '留言' });
  assertClean(content);
  const p = await db.first('SELECT id FROM posts WHERE id = ? AND hidden = 0', [params.id]);
  if (!p) throw notFound('找不到這篇貼文');
  const t = now();
  const recent = await db.first('SELECT COUNT(*) AS n FROM post_comments WHERE user_id = ? AND created_at > ?', [u.id, t - 3600_000]);
  if ((recent?.n ?? 0) >= 60) throw tooMany('留言太頻繁，請稍後再試');
  const id = uid('cm');
  await db.batch([
    { sql: 'INSERT INTO post_comments (id, post_id, user_id, nickname, content, created_at) VALUES (?, ?, ?, ?, ?, ?)', args: [id, params.id, u.id, u.nickname, content, t] },
    { sql: 'UPDATE posts SET comment_count = (SELECT COUNT(*) FROM post_comments WHERE post_id = ?) WHERE id = ?', args: [params.id, params.id] },
  ]);
  return mapComment({ id, post_id: params.id, user_id: u.id, nickname: u.nickname, content, created_at: t }, u.id);
}

export async function deleteComment({ db, params, request }) {
  const u = await requireUser(request, db);
  const c = await db.first('SELECT user_id, post_id FROM post_comments WHERE id = ?', [params.id]);
  if (!c) throw notFound('找不到這則留言');
  if (c.user_id !== u.id) throw forbidden('只能刪除自己的留言');
  await db.batch([
    { sql: 'DELETE FROM post_comments WHERE id = ?', args: [params.id] },
    { sql: 'UPDATE posts SET comment_count = (SELECT COUNT(*) FROM post_comments WHERE post_id = ?) WHERE id = ?', args: [c.post_id, c.post_id] },
  ]);
  return { ok: true };
}

export async function hidePost({ db, env, params, request }) {
  requireAdmin(request, env);
  const body = await readJson(request);
  const hidden = body.hidden === false ? 0 : 1;
  await db.execute('UPDATE posts SET hidden = ? WHERE id = ?', [hidden, params.id]);
  return { ok: true, hidden: !!hidden };
}

// ---------------- 圖片上傳 ----------------
const DATA_URL_RE = /^data:(image\/(?:png|jpeg|jpg|gif|webp));base64,([A-Za-z0-9+/=\s]+)$/;

function b64ToBytes(b64) {
  const bin = atob(b64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return bytes;
}

export async function uploadImage({ db, env, request, url }) {
  const u = await requireUser(request, db);
  const body = await readJson(request, 8_000_000);
  const dataUrl = String(body.dataUrl || '');
  const m = DATA_URL_RE.exec(dataUrl);
  if (!m) throw bad('只接受 PNG / JPEG / GIF / WebP 圖片');
  const mime = m[1] === 'image/jpg' ? 'image/jpeg' : m[1];
  const b64 = m[2].replace(/\s+/g, '');
  const size = Math.floor((b64.length * 3) / 4) - (b64.endsWith('==') ? 2 : b64.endsWith('=') ? 1 : 0);
  const useR2 = !!env.IMAGES;
  const maxBytes = useR2 ? 5_000_000 : 750_000;
  if (size > maxBytes) throw new HttpError(413, `圖片太大（上限 ${Math.round(maxBytes / 1000)} KB）`, 'too_large');
  const t = now();
  const recent = await db.first('SELECT COUNT(*) AS n FROM uploads WHERE user_id = ? AND created_at > ?', [u.id, t - 3600_000]);
  if ((recent?.n ?? 0) >= 20) throw tooMany('一小時內最多上傳 20 張圖片');
  const id = uid('img');
  if (useR2) {
    await env.IMAGES.put(id, b64ToBytes(b64), { httpMetadata: { contentType: mime } });
    await db.execute("INSERT INTO uploads (id, user_id, mime, size, data_b64, storage, created_at) VALUES (?, ?, ?, ?, NULL, 'r2', ?)", [id, u.id, mime, size, t]);
  } else {
    await db.execute("INSERT INTO uploads (id, user_id, mime, size, data_b64, storage, created_at) VALUES (?, ?, ?, ?, ?, 'turso', ?)", [id, u.id, mime, size, b64, t]);
  }
  return { id, url: `${url.origin}/api/uploads/${id}`, size, mime };
}

export async function getImage({ db, env, params }) {
  const row = await db.first('SELECT mime, data_b64, storage FROM uploads WHERE id = ?', [params.id]);
  if (!row) throw notFound('找不到圖片');
  let bytes;
  if (row.storage === 'r2') {
    if (!env.IMAGES) throw notFound('圖片儲存空間未設定');
    const obj = await env.IMAGES.get(params.id);
    if (!obj) throw notFound('找不到圖片');
    bytes = await obj.arrayBuffer();
  } else {
    bytes = b64ToBytes(row.data_b64 || '');
  }
  return new Response(bytes, {
    headers: {
      'content-type': row.mime,
      'cache-control': 'public, max-age=31536000, immutable',
      'access-control-allow-origin': '*',
    },
  });
}
