// 防機器人（Cloudflare Turnstile）、寄信（Resend 或 Cloudflare Email 綁定）、忘記密碼與 Email 驗證
import { HttpError, bad, now, readJson, sha256Hex, uid } from './util.js';
import { throttle, clientIp, pbkdf2, validatePassword, requireAccount } from './auth.js';

const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,24}$/;

// ---------------- Turnstile ----------------
/**
 * 網頁版送出 Turnstile token 驗證；Android App 沒有網頁元件，靠頻率限制保護。
 * 沒設定 TURNSTILE_SECRET 時不檢查。
 */
export async function verifyHuman(request, env, token) {
  if (!env.TURNSTILE_SECRET) return true;
  const client = request.headers.get('x-client') || '';
  if (!token) {
    if (client === 'android') return true;
    throw bad('請重新整理頁面後再試一次', 'turnstile_required');
  }
  const form = new FormData();
  form.append('secret', env.TURNSTILE_SECRET);
  form.append('response', String(token));
  form.append('remoteip', clientIp(request));
  try {
    const res = await (env.__fetch || fetch)('https://challenges.cloudflare.com/turnstile/v0/siteverify', { method: 'POST', body: form });
    const r = await res.json();
    if (r.success) return true;
  } catch { /* fall through */ }
  throw bad('驗證沒有通過，請重新整理後再試', 'turnstile_failed');
}

// ---------------- 寄信 ----------------
export function mailEnabled(env) {
  return !!(env.RESEND_API_KEY || env.EMAIL);
}

export async function sendMail(env, { to, subject, html, text }) {
  const from = env.MAIL_FROM || '遊台北 YoTaipei <noreply@huhm.cc>';
  if (env.RESEND_API_KEY) {
    const res = await (env.__fetch || fetch)('https://api.resend.com/emails', {
      method: 'POST',
      headers: { Authorization: `Bearer ${env.RESEND_API_KEY}`, 'content-type': 'application/json' },
      body: JSON.stringify({ from, to: [to], subject, html, text }),
    });
    if (!res.ok) throw new HttpError(503, '寄信失敗，請稍後再試', 'mail_failed');
    return true;
  }
  if (env.EMAIL && typeof env.EMAIL.send === 'function') {
    await env.EMAIL.send({ from, to, subject, html, text });
    return true;
  }
  return false;
}

const mailHtml = (title, body, link, button) => `<!doctype html><html><body style="margin:0;background:#F7F3E8;font-family:-apple-system,'PingFang TC','Microsoft JhengHei',sans-serif;color:#22201E">
<div style="max-width:480px;margin:0 auto;padding:32px 24px">
<div style="font-size:22px;margin-bottom:16px">遊台北</div>
<div style="background:#FFFCF3;border:2px solid #22201E;box-shadow:4px 4px 0 #22201E;padding:24px">
<h1 style="font-size:18px;margin:0 0 12px">${title}</h1>
<p style="font-size:15px;line-height:1.6;margin:0 0 20px">${body}</p>
<a href="${link}" style="display:inline-block;background:#C85A32;color:#FFFCF3;text-decoration:none;padding:12px 20px;border:2px solid #22201E">${button}</a>
<p style="font-size:12px;color:#8C8273;margin:20px 0 0;word-break:break-all">${link}</p>
</div>
<p style="font-size:12px;color:#8C8273;margin-top:16px">如果不是你本人操作，忽略這封信就好。</p>
</div></body></html>`;

// ---------------- 一次性 token ----------------
async function issueToken(db, accountId, kind, ttlMs) {
  const raw = [...crypto.getRandomValues(new Uint8Array(32))].map((b) => b.toString(16).padStart(2, '0')).join('');
  const t = now();
  await db.execute('INSERT INTO auth_tokens (id, token_hash, account_id, kind, expires_at, created_at) VALUES (?, ?, ?, ?, ?, ?)',
    [uid('tk'), await sha256Hex(raw), accountId, kind, t + ttlMs, t]);
  return raw;
}

async function consumeToken(db, raw, kind) {
  if (!/^[0-9a-f]{64}$/.test(String(raw || ''))) throw bad('連結無效或已過期', 'token_invalid');
  const hash = await sha256Hex(raw);
  const row = await db.first('SELECT * FROM auth_tokens WHERE token_hash = ? AND kind = ?', [hash, kind]);
  if (!row || row.used_at || row.expires_at < now()) throw bad('連結無效或已過期', 'token_invalid');
  await db.execute('UPDATE auth_tokens SET used_at = ? WHERE id = ?', [now(), row.id]);
  return row;
}

export async function sendVerifyEmail(db, env, account, origin) {
  if (!mailEnabled(env) || account.email_verified) return false;
  const raw = await issueToken(db, account.id, 'verify', 7 * 86_400_000);
  const link = `${origin}/verify-email?token=${raw}`;
  return sendMail(env, {
    to: account.email,
    subject: '確認你的遊台北 Email',
    html: mailHtml('確認你的 Email', `嗨 @${account.username}，按下面的按鈕確認這是你的 Email，之後忘記密碼才能用它重設。`, link, '確認 Email'),
    text: `確認你的遊台北 Email：${link}`,
  });
}

// ---------------- 路由 ----------------
export async function forgotPassword({ db, env, request }) {
  const body = await readJson(request, 3000);
  const email = String(body.email || '').trim().toLowerCase();
  if (!EMAIL_RE.test(email)) throw bad('Email 格式不正確');
  await throttle(db, `forgot:${clientIp(request)}`, 5, 3600_000);
  await verifyHuman(request, env, body.turnstile);
  if (!mailEnabled(env)) return { ok: true, mail: false };
  const acc = await db.first('SELECT id, email, username, banned_at FROM accounts WHERE email = ?', [email]);
  // 不論帳號是否存在都回一樣的結果，避免被拿來查誰有註冊
  // 同一個帳號一小時最多寄 3 封；超過就不寄，但回應一樣（不透露帳號是否存在）
  const allowed = acc && !acc.banned_at && (await throttle(db, `forgot:${acc.id}`, 3, 3600_000).then(() => true, () => false));
  if (allowed) {
    const raw = await issueToken(db, acc.id, 'reset', 30 * 60_000);
    const link = `${new URL(request.url).origin}/reset-password?token=${raw}`;
    await sendMail(env, {
      to: acc.email,
      subject: '重設你的遊台北密碼',
      html: mailHtml('重設密碼', `嗨 @${acc.username}，按下面的按鈕設定新密碼。連結 30 分鐘內有效，只能用一次。`, link, '設定新密碼'),
      text: `重設遊台北密碼（30 分鐘內有效）：${link}`,
    });
  }
  return { ok: true, mail: true };
}

export async function resetPassword({ db, request }) {
  const body = await readJson(request, 3000);
  validatePassword(body.password);
  await throttle(db, `reset:${clientIp(request)}`, 10, 3600_000);
  const row = await consumeToken(db, body.token, 'reset');
  const salt = btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(16))));
  const iter = 60_000;
  const hash = await pbkdf2(String(body.password), salt, iter);
  await db.batch([
    { sql: 'UPDATE accounts SET pass_hash = ?, pass_salt = ?, pass_iter = ?, email_verified = 1 WHERE id = ?', args: [hash, salt, iter, row.account_id] },
    { sql: 'DELETE FROM sessions WHERE account_id = ?', args: [row.account_id] },
    { sql: "UPDATE auth_tokens SET used_at = ? WHERE account_id = ? AND kind = 'reset' AND used_at IS NULL", args: [now(), row.account_id] },
  ]);
  return { ok: true };
}

export async function verifyEmail({ db, request }) {
  const body = await readJson(request, 2000);
  const row = await consumeToken(db, body.token, 'verify');
  await db.execute('UPDATE accounts SET email_verified = 1 WHERE id = ?', [row.account_id]);
  return { ok: true };
}

export async function resendVerify({ db, env, request }) {
  const acc = await requireAccount(request, db, env);
  await throttle(db, `verify:${acc.id}`, 3, 3600_000);
  const row = await db.first('SELECT * FROM accounts WHERE id = ?', [acc.id]);
  if (row.email_verified) return { ok: true, already: true };
  if (!mailEnabled(env)) return { ok: false, mail: false };
  await sendVerifyEmail(db, env, row, new URL(request.url).origin);
  return { ok: true, mail: true };
}

// ---------------- 前端錯誤回報 ----------------
export async function logClientError({ db, request }) {
  const body = await readJson(request, 8000).catch(() => ({}));
  await throttle(db, `log:${clientIp(request)}`, 30, 3600_000);
  await db.execute('INSERT INTO client_errors (id, platform, version, path, message, created_at) VALUES (?, ?, ?, ?, ?, ?)', [
    uid('err'), String(body.platform || '').slice(0, 20), String(body.version || '').slice(0, 40),
    String(body.path || '').slice(0, 200), String(body.message || '').slice(0, 2000), now(),
  ]);
  if (Math.random() < 0.05) db.execute('DELETE FROM client_errors WHERE created_at < ?', [now() - 30 * 86_400_000]).catch(() => {});
  return { ok: true };
}
