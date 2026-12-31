// 通知與 Web Push（RFC 8291 aes128gcm 加密＋RFC 8292 VAPID），金鑰第一次使用時產生並存在 Turso
import { bad, now, readJson, uid } from './util.js';
import { currentAccount, requireAccount, isOfficial } from './auth.js';

const te = new TextEncoder();

export function b64urlEncode(bytes) {
  const b = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let s = '';
  for (let i = 0; i < b.length; i++) s += String.fromCharCode(b[i]);
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export function b64urlDecode(str) {
  const s = String(str).replace(/-/g, '+').replace(/_/g, '/');
  const pad = s.length % 4 ? '='.repeat(4 - (s.length % 4)) : '';
  return Uint8Array.from(atob(s + pad), (c) => c.charCodeAt(0));
}

const concat = (...parts) => {
  const out = new Uint8Array(parts.reduce((n, p) => n + p.length, 0));
  let o = 0;
  for (const p of parts) { out.set(p, o); o += p.length; }
  return out;
};

async function hkdf(salt, ikm, info, length) {
  const key = await crypto.subtle.importKey('raw', ikm, 'HKDF', false, ['deriveBits']);
  return new Uint8Array(await crypto.subtle.deriveBits({ name: 'HKDF', hash: 'SHA-256', salt, info }, key, length * 8));
}

let vapidMemo = null;

/** 讀取或產生 VAPID 金鑰（ECDSA P-256） */
export async function getVapid(db) {
  if (vapidMemo) return vapidMemo;
  const read = async () => {
    const rows = await db.all("SELECT key, value FROM schema_meta WHERE key IN ('vapid_public', 'vapid_private')");
    const m = Object.fromEntries(rows.map((r) => [r.key, r.value]));
    return m.vapid_public && m.vapid_private ? m : null;
  };
  let m = await read();
  if (!m) {
    const pair = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']);
    const pub = b64urlEncode(await crypto.subtle.exportKey('raw', pair.publicKey));
    const jwk = JSON.stringify(await crypto.subtle.exportKey('jwk', pair.privateKey));
    await db.many([
      { sql: "INSERT INTO schema_meta (key, value) VALUES ('vapid_public', ?) ON CONFLICT(key) DO NOTHING", args: [pub] },
      { sql: "INSERT INTO schema_meta (key, value) VALUES ('vapid_private', ?) ON CONFLICT(key) DO NOTHING", args: [jwk] },
    ]);
    m = await read();
  }
  const privateKey = await crypto.subtle.importKey('jwk', JSON.parse(m.vapid_private), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign']);
  vapidMemo = { publicKey: m.vapid_public, privateKey };
  return vapidMemo;
}

async function vapidHeader(endpoint, vapid, subject) {
  const aud = new URL(endpoint).origin;
  const header = b64urlEncode(te.encode(JSON.stringify({ typ: 'JWT', alg: 'ES256' })));
  const claims = b64urlEncode(te.encode(JSON.stringify({ aud, exp: Math.floor(Date.now() / 1000) + 12 * 3600, sub: subject })));
  const input = `${header}.${claims}`;
  const sig = await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, vapid.privateKey, te.encode(input));
  return `vapid t=${input}.${b64urlEncode(sig)}, k=${vapid.publicKey}`;
}

/** aes128gcm 加密單一記錄 */
export async function encryptPayload(p256dh, authSecret, payload, { salt, asKeys } = {}) {
  const uaPublic = b64urlDecode(p256dh);
  const auth = b64urlDecode(authSecret);
  const as = asKeys || await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
  const asPublic = new Uint8Array(await crypto.subtle.exportKey('raw', as.publicKey));
  const uaKey = await crypto.subtle.importKey('raw', uaPublic, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  const shared = new Uint8Array(await crypto.subtle.deriveBits({ name: 'ECDH', public: uaKey }, as.privateKey, 256));
  const ikm = await hkdf(auth, shared, concat(te.encode('WebPush: info\0'), uaPublic, asPublic), 32);
  const s = salt || crypto.getRandomValues(new Uint8Array(16));
  const cek = await hkdf(s, ikm, te.encode('Content-Encoding: aes128gcm\0'), 16);
  const nonce = await hkdf(s, ikm, te.encode('Content-Encoding: nonce\0'), 12);
  const key = await crypto.subtle.importKey('raw', cek, 'AES-GCM', false, ['encrypt']);
  const plain = concat(typeof payload === 'string' ? te.encode(payload) : payload, new Uint8Array([2]));
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv: nonce }, key, plain));
  const rs = new Uint8Array([0, 0, 16, 0]);
  return concat(s, rs, new Uint8Array([asPublic.length]), asPublic, ct);
}

/** 送一則推播；訂閱失效（404／410）時刪除 */
export async function sendPush(db, env, sub, message) {
  try {
    const vapid = await getVapid(db);
    const body = await encryptPayload(sub.p256dh, sub.auth, JSON.stringify(message));
    const res = await (env.__fetch || fetch)(sub.endpoint, {
      method: 'POST',
      headers: {
        TTL: '86400',
        Urgency: 'normal',
        'Content-Encoding': 'aes128gcm',
        'Content-Type': 'application/octet-stream',
        Authorization: await vapidHeader(sub.endpoint, vapid, env.PUSH_SUBJECT || 'https://yotp.huhm.cc/support'),
      },
      body,
    });
    if (res.status === 404 || res.status === 410) await db.execute('DELETE FROM push_subs WHERE endpoint = ?', [sub.endpoint]);
    return res.status;
  } catch {
    return 0;
  }
}

// ---- 通知文字 ----
const KIND_TEXT = {
  reply: ['回覆了你的串文', 'replied to your thread'],
  like: ['說你的串文讚', 'liked your thread'],
  repost: ['轉發了你的串文', 'reposted your thread'],
  quote: ['引用了你的串文', 'quoted your thread'],
  follow: ['開始追蹤你', 'started following you'],
  mod: ['', ''],
  broadcast: ['', ''],
};

function textFor(n, lang) {
  const en = lang === 'en';
  if (n.kind === 'broadcast' || n.kind === 'mod') {
    const t = safeJson(n.title); const b = safeJson(n.body);
    return { title: (en ? t.en : t.zh) || t.zh || '遊台北', body: (en ? b.en : b.zh) || b.zh || '' };
  }
  const [zh, enText] = KIND_TEXT[n.kind] || ['有新動態', 'New activity'];
  return { title: `@${n.actor_username || 'someone'}`, body: en ? enText : zh };
}

function safeJson(s) {
  try { const v = JSON.parse(s || '{}'); return typeof v === 'object' && v ? v : { zh: String(s || '') }; } catch { return { zh: String(s || '') }; }
}

/** 建立通知並推播給對方所有裝置（自己對自己不通知；同一動作 1 小時內不重複） */
export async function notify(db, env, waitUntil, { accountId, kind, actorId, threadId = null, url = null }) {
  if (!accountId || accountId === actorId) return;
  const t = now();
  const dup = await db.first(
    'SELECT id FROM notifications WHERE account_id = ? AND kind = ? AND actor_id IS ? AND thread_id IS ? AND created_at > ?',
    [accountId, kind, actorId, threadId, t - 3600_000],
  );
  if (dup) return;
  await db.execute('INSERT INTO notifications (id, account_id, kind, actor_id, thread_id, url, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)',
    [uid('n'), accountId, kind, actorId, threadId, url, t]);
  const actor = actorId ? await db.first('SELECT username FROM accounts WHERE id = ?', [actorId]) : null;
  const subs = await db.all('SELECT * FROM push_subs WHERE account_id = ?', [accountId]);
  if (!subs.length) return;
  waitUntil(Promise.all(subs.map((s) => {
    const txt = textFor({ kind, actor_username: actor?.username }, s.lang);
    return sendPush(db, env, s, { ...txt, url: url || (threadId ? `/post/${threadId}` : '/notifications'), tag: `${kind}:${threadId || actorId}` });
  })));
}

/** 管理員公告：寫入每位會員的通知，並推播給所有訂閱（含未登入的訂閱） */
export async function broadcast(db, env, waitUntil, { zhTitle, zhBody, enTitle, enBody, url }) {
  const t = now();
  const title = JSON.stringify({ zh: zhTitle, en: enTitle || zhTitle });
  const body = JSON.stringify({ zh: zhBody, en: enBody || zhBody });
  await db.execute(
    `INSERT INTO notifications (id, account_id, kind, title, body, url, created_at)
     SELECT 'n_' || lower(hex(randomblob(8))), id, 'broadcast', ?, ?, ?, ? FROM accounts WHERE banned_at IS NULL`,
    [title, body, url || null, t],
  );
  const subs = await db.all('SELECT * FROM push_subs');
  const send = async () => {
    for (let i = 0; i < subs.length; i += 20) {
      await Promise.all(subs.slice(i, i + 20).map((s) => {
        const txt = textFor({ kind: 'broadcast', title, body }, s.lang);
        // 推播一則最多 4KB，長公告只帶開頭，全文在 App 的通知裡看
        const chars = [...txt.body];
        if (chars.length > 180) txt.body = chars.slice(0, 179).join('') + '…';
        return sendPush(db, env, s, { ...txt, url: url || '/notifications', tag: `broadcast:${t}` });
      }));
    }
  };
  waitUntil(send());
  return subs.length;
}

/** 管理員處理串文時通知作者 */
export async function notifyModeration(db, env, waitUntil, accountId, zh, en) {
  await db.execute('INSERT INTO notifications (id, account_id, kind, title, body, created_at) VALUES (?, ?, ?, ?, ?, ?)',
    [uid('n'), accountId, 'mod', JSON.stringify({ zh: '遊台北', en: 'YoTaipei' }), JSON.stringify({ zh, en }), now()]);
  const subs = await db.all('SELECT * FROM push_subs WHERE account_id = ?', [accountId]);
  waitUntil(Promise.all(subs.map((s) => sendPush(db, env, s, { title: s.lang === 'en' ? 'YoTaipei' : '遊台北', body: s.lang === 'en' ? en : zh, url: '/notifications' }))));
}

// ---- 路由 ----
export async function pushKey({ db }) {
  return { publicKey: (await getVapid(db)).publicKey };
}

export async function subscribe({ db, env, request }) {
  const acc = await currentAccount(request, db, env);
  const body = await readJson(request, 5000);
  const endpoint = String(body.endpoint || '');
  const p256dh = String(body.keys?.p256dh || '');
  const auth = String(body.keys?.auth || '');
  if (!/^https:\/\//.test(endpoint) || endpoint.length > 1000) throw bad('推播訂閱不正確');
  if (b64urlDecode(p256dh).length !== 65 || b64urlDecode(auth).length !== 16) throw bad('推播金鑰不正確');
  await db.execute(
    `INSERT INTO push_subs (endpoint, account_id, p256dh, auth, lang, created_at) VALUES (?, ?, ?, ?, ?, ?)
     ON CONFLICT(endpoint) DO UPDATE SET account_id = excluded.account_id, p256dh = excluded.p256dh, auth = excluded.auth, lang = excluded.lang`,
    [endpoint, acc?.id || null, p256dh, auth, body.lang === 'en' ? 'en' : 'zh', now()],
  );
  return { ok: true };
}

export async function unsubscribe({ db, request }) {
  const body = await readJson(request, 3000);
  await db.execute('DELETE FROM push_subs WHERE endpoint = ?', [String(body.endpoint || '')]);
  return { ok: true };
}

export async function listNotifications({ db, env, request, url }) {
  const acc = await requireAccount(request, db, env);
  const since = Number(url.searchParams.get('since')) || 0;
  const rows = await db.all(
    `SELECT n.*, a.username AS actor_username, a.display_name AS actor_name, a.verified AS actor_verified, a.avatar_url AS actor_avatar, t.content AS thread_content
     FROM notifications n LEFT JOIN accounts a ON a.id = n.actor_id LEFT JOIN threads t ON t.id = n.thread_id
     WHERE n.account_id = ? AND n.created_at > ? ORDER BY n.created_at DESC LIMIT 50`,
    [acc.id, since],
  );
  const unread = await db.first('SELECT COUNT(*) AS n FROM notifications WHERE account_id = ? AND read_at IS NULL', [acc.id]);
  return {
    unread: unread?.n || 0,
    items: rows.map((r) => {
      const zh = textFor(r, 'zh');
      const en = textFor(r, 'en');
      return {
        id: r.id,
        kind: r.kind,
        actor: r.actor_username ? { username: r.actor_username, displayName: r.actor_name, verified: !!r.actor_verified || isOfficial(r.actor_username), avatarUrl: r.actor_avatar || null } : null,
        threadId: r.thread_id || null,
        snippet: r.thread_content ? String(r.thread_content).slice(0, 80) : null,
        titleZh: zh.title, bodyZh: zh.body, titleEn: en.title, bodyEn: en.body,
        url: r.url || null,
        read: !!r.read_at,
        createdAt: r.created_at,
      };
    }),
  };
}

export async function markRead({ db, env, request }) {
  const acc = await requireAccount(request, db, env);
  await db.execute('UPDATE notifications SET read_at = ? WHERE account_id = ? AND read_at IS NULL', [now(), acc.id]);
  return { ok: true };
}
