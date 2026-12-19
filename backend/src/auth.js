// 匿名裝置身分：用戶端產生 X-User-Id + X-User-Key，伺服器第一次看到時註冊（只存 key 的雜湊）
import { sha256Hex, unauthorized, forbidden, now } from './util.js';

const ID_RE = /^[a-z0-9][a-z0-9-]{7,63}$/;

export function readIdentity(request) {
  const id = (request.headers.get('x-user-id') || '').trim().toLowerCase();
  const key = (request.headers.get('x-user-key') || '').trim();
  if (!ID_RE.test(id) || key.length < 16 || key.length > 128) return null;
  return { id, key };
}

/** 未驗證地讀取使用者 id（只用來標示「我按過讚 / 我的貼文」等顯示用途） */
export function peekUserId(request) {
  return readIdentity(request)?.id || null;
}

/** 需要寫入權限的請求：驗證或自動註冊匿名使用者 */
export async function requireUser(request, db) {
  const ident = readIdentity(request);
  if (!ident) throw unauthorized('缺少裝置身分（X-User-Id / X-User-Key）');
  const hash = await sha256Hex(`yotaipei:${ident.key}`);
  const row = await db.first('SELECT id, key_hash, nickname FROM users WHERE id = ?', [ident.id]);
  const t = now();
  if (!row) {
    const nickname = `旅人${ident.id.replace(/[^a-z0-9]/g, '').slice(-4).toUpperCase()}`;
    await db.execute('INSERT OR IGNORE INTO users (id, key_hash, nickname, created_at, last_seen) VALUES (?, ?, ?, ?, ?)', [ident.id, hash, nickname, t, t]);
    const again = await db.first('SELECT id, key_hash, nickname FROM users WHERE id = ?', [ident.id]);
    if (!again || again.key_hash !== hash) throw unauthorized('裝置身分驗證失敗');
    return { id: again.id, nickname: again.nickname };
  }
  if (row.key_hash !== hash) throw unauthorized('裝置身分驗證失敗');
  // 每小時最多更新一次 last_seen，減少寫入
  db.execute('UPDATE users SET last_seen = ? WHERE id = ? AND last_seen < ?', [t, ident.id, t - 3600_000]).catch(() => {});
  return { id: row.id, nickname: row.nickname };
}

export function requireAdmin(request, env) {
  const expected = env.ADMIN_TOKEN;
  if (!expected) throw forbidden('伺服器未設定 ADMIN_TOKEN');
  const auth = request.headers.get('authorization') || '';
  const token = auth.startsWith('Bearer ') ? auth.slice(7).trim() : '';
  if (!token || token !== expected) throw forbidden('管理員權杖不正確');
}
