// 在地優惠券、像素集章徽章、免費廣告刊登（含管理員審核）
import { requireUser, peekUserId, requireAdmin } from '../auth.js';
import { mapCoupon, mapAd } from '../mappers.js';
import { AD_CATEGORIES, AD_PLANS } from './content.js';
import {
  assertClean, bad, clampInt, DAY_MS, DISTRICT_IDS, forbidden, isHttpUrl, notFound, now, oneOf, readJson, str, taipeiDayKey, tooMany, uid,
} from '../util.js';

// ---------------- 優惠券 ----------------
const CODE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
function makeCode() {
  const bytes = crypto.getRandomValues(new Uint8Array(8));
  let s = '';
  for (const b of bytes) s += CODE_ALPHABET[b % CODE_ALPHABET.length];
  return `YT-${s.slice(0, 4)}-${s.slice(4)}`;
}

export async function listCoupons({ db, url, request }) {
  const userId = peekUserId(request);
  const district = url.searchParams.get('district');
  const args = [userId || '', taipeiDayKey()];
  let sql = `SELECT c.*, r.code, r.redeemed_at FROM coupons c
    LEFT JOIN coupon_redemptions r ON r.coupon_id = c.id AND r.user_id = ?
    WHERE c.active = 1 AND c.valid_until >= ?`;
  if (district) { sql += ' AND c.district_id = ?'; args.push(district); }
  sql += ' ORDER BY (r.code IS NOT NULL), c.valid_until LIMIT 100';
  return { items: (await db.all(sql, args)).map(mapCoupon) };
}

export async function redeemCoupon({ db, request, params }) {
  const u = await requireUser(request, db);
  const c = await db.first('SELECT * FROM coupons WHERE id = ?', [params.id]);
  if (!c || !c.active) throw notFound('找不到這張優惠券');
  if (c.valid_until < taipeiDayKey()) throw bad('優惠券已過期');
  const existing = await db.first('SELECT code, redeemed_at FROM coupon_redemptions WHERE coupon_id = ? AND user_id = ?', [c.id, u.id]);
  if (existing) return { couponId: c.id, code: existing.code, redeemedAt: existing.redeemed_at, alreadyRedeemed: true, badgeUnlocked: null };
  const t = now();
  const rid = uid('rd');
  const code = makeCode();
  const [ins, , badge] = await db.batch([
    // 只有庫存 > 0 時才寫入
    { sql: 'INSERT INTO coupon_redemptions (id, coupon_id, user_id, code, redeemed_at) SELECT ?, ?, ?, ?, ? WHERE EXISTS (SELECT 1 FROM coupons WHERE id = ? AND stock > 0 AND active = 1)', args: [rid, c.id, u.id, code, t, c.id] },
    { sql: 'UPDATE coupons SET stock = stock - 1 WHERE id = ? AND EXISTS (SELECT 1 FROM coupon_redemptions WHERE id = ?)', args: [c.id, rid] },
    { sql: "INSERT OR IGNORE INTO user_badges (user_id, district_id, source, unlocked_at) SELECT ?, ?, 'coupon', ? WHERE EXISTS (SELECT 1 FROM coupon_redemptions WHERE id = ?)", args: [u.id, c.district_id, t, rid] },
  ]);
  if (ins.rowsAffected !== 1) throw bad('優惠券已被兌換完畢', 'sold_out');
  return { couponId: c.id, code, redeemedAt: t, alreadyRedeemed: false, badgeUnlocked: badge.rowsAffected === 1 ? c.district_id : null };
}

export async function myRedemptions({ db, request }) {
  const u = await requireUser(request, db);
  const rows = await db.all('SELECT c.*, r.code, r.redeemed_at FROM coupon_redemptions r JOIN coupons c ON c.id = r.coupon_id WHERE r.user_id = ? ORDER BY r.redeemed_at DESC', [u.id]);
  return { items: rows.map(mapCoupon) };
}

// ---------------- 徽章 ----------------
export async function listBadges({ db, request }) {
  const u = await requireUser(request, db);
  const rows = await db.all('SELECT district_id, source, unlocked_at FROM user_badges WHERE user_id = ?', [u.id]);
  const map = new Map(rows.map((r) => [r.district_id, r]));
  const items = DISTRICT_IDS.map((id) => ({
    districtId: id,
    unlocked: map.has(id),
    source: map.get(id)?.source || null,
    unlockedAt: map.get(id)?.unlocked_at ?? null,
  }));
  return { items, unlockedCount: rows.length, total: DISTRICT_IDS.length };
}

// ---------------- 免費廣告刊登 ----------------
const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,255}\.[^\s@]{2,}$/;
const PHONE_RE = /^[0-9+\-() #]{6,20}$/;

export async function listActiveAds({ db, url, waitUntil }) {
  const district = url.searchParams.get('district');
  const limit = clampInt(url.searchParams.get('limit'), 1, 30, 8);
  const t = now();
  const args = [t];
  let sql = "SELECT * FROM ads WHERE status = 'approved' AND ends_at > ?";
  if (district) { sql += ' AND district_id = ?'; args.push(district); }
  sql += ` ORDER BY RANDOM() LIMIT ${limit}`;
  const rows = await db.all(sql, args);
  if (rows.length && url.searchParams.get('track') !== '0') {
    const ids = rows.map((r) => r.id);
    waitUntil(db.execute(`UPDATE ads SET impressions = impressions + 1 WHERE id IN (${ids.map(() => '?').join(',')})`, ids).catch(() => {}));
  }
  return { items: rows.map((r) => mapAd(r)) };
}

export async function submitAd({ db, env, request }) {
  const u = await requireUser(request, db);
  const body = await readJson(request);
  const merchantName = str(body, 'merchantName', { required: true, min: 2, max: 40, label: '店家名稱' });
  const districtId = oneOf(str(body, 'districtId', { required: true, label: '行政區' }), DISTRICT_IDS, '行政區');
  const category = oneOf(str(body, 'category', { required: true, label: '類別' }), AD_CATEGORIES, '類別');
  const headline = str(body, 'headline', { required: true, min: 4, max: 40, label: '廣告標題' });
  const description = str(body, 'description', { required: true, min: 10, max: 300, label: '廣告內容' });
  const imageUrl = str(body, 'imageUrl', { max: 500, label: '圖片網址' });
  if (imageUrl && !isHttpUrl(imageUrl)) throw bad('圖片網址必須是 http(s) 連結');
  const linkUrl = str(body, 'linkUrl', { max: 500, label: '店家連結' });
  if (linkUrl && !isHttpUrl(linkUrl)) throw bad('店家連結必須是 http(s) 連結');
  const phone = str(body, 'phone', { max: 20, label: '電話' });
  if (phone && !PHONE_RE.test(phone)) throw bad('電話格式不正確');
  const offerText = str(body, 'offerText', { max: 60, label: '優惠內容' });
  const contactEmail = str(body, 'contactEmail', { required: true, max: 200, label: '聯絡 Email' });
  if (!EMAIL_RE.test(contactEmail)) throw bad('Email 格式不正確');
  const planDays = Number(body.planDays ?? 14);
  if (!AD_PLANS.includes(planDays)) throw bad('刊登天數只能選 7 / 14 / 30 天');
  assertClean(merchantName, headline, description, offerText);

  const t = now();
  const recent = await db.first("SELECT COUNT(*) AS n, SUM(CASE WHEN status = 'pending' THEN 1 ELSE 0 END) AS pending FROM ads WHERE user_id = ? AND created_at > ?", [u.id, t - DAY_MS]);
  if ((recent?.n ?? 0) >= 3) throw tooMany('每 24 小時最多送出 3 則免費廣告');
  const pending = await db.first("SELECT COUNT(*) AS n FROM ads WHERE user_id = ? AND status = 'pending'", [u.id]);
  if ((pending?.n ?? 0) >= 5) throw tooMany('審核中的廣告已達 5 則，請等待審核');

  const auto = env.AUTO_APPROVE_ADS === 'true';
  const id = uid('ad');
  await db.execute(
    `INSERT INTO ads (id, user_id, merchant_name, district_id, category, headline, description, image_url, link_url, phone, offer_text, contact_email, plan_days, status, starts_at, ends_at, impressions, clicks, created_at, reviewed_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?)`,
    [id, u.id, merchantName, districtId, category, headline, description, imageUrl, linkUrl, phone, offerText, contactEmail, planDays,
      auto ? 'approved' : 'pending', auto ? t : null, auto ? t + planDays * DAY_MS : null, t, auto ? t : null],
  );
  const row = await db.first('SELECT * FROM ads WHERE id = ?', [id]);
  return mapAd(row, { includePrivate: true });
}

export async function myAds({ db, request }) {
  const u = await requireUser(request, db);
  const rows = await db.all('SELECT * FROM ads WHERE user_id = ? ORDER BY created_at DESC LIMIT 50', [u.id]);
  return { items: rows.map((r) => mapAd(r, { includePrivate: true })) };
}

export async function withdrawAd({ db, request, params }) {
  const u = await requireUser(request, db);
  const r = await db.first('SELECT user_id FROM ads WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這則廣告');
  if (r.user_id !== u.id) throw forbidden('只能下架自己的廣告');
  await db.execute("UPDATE ads SET status = 'withdrawn' WHERE id = ?", [params.id]);
  return { ok: true };
}

export async function clickAd({ db, params }) {
  const r = await db.first("SELECT id, link_url FROM ads WHERE id = ? AND status = 'approved'", [params.id]);
  if (!r) throw notFound('找不到這則廣告');
  await db.execute('UPDATE ads SET clicks = clicks + 1 WHERE id = ?', [params.id]);
  return { ok: true, linkUrl: r.link_url || null };
}

export async function adminListAds({ db, env, request, url }) {
  requireAdmin(request, env);
  const status = url.searchParams.get('status') || 'pending';
  const rows = await db.all('SELECT * FROM ads WHERE status = ? ORDER BY created_at ASC LIMIT 100', [status]);
  return { items: rows.map((r) => mapAd(r, { includePrivate: true })) };
}

export async function adminReviewAd({ db, env, request, params }) {
  requireAdmin(request, env);
  const body = await readJson(request);
  const action = oneOf(String(body.action || ''), ['approve', 'reject'], '審核動作');
  const note = str(body, 'note', { max: 200, label: '審核備註' });
  const r = await db.first('SELECT * FROM ads WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這則廣告');
  const t = now();
  if (action === 'approve') {
    await db.execute("UPDATE ads SET status = 'approved', starts_at = ?, ends_at = ?, reviewed_at = ?, review_note = ? WHERE id = ?", [t, t + r.plan_days * DAY_MS, t, note, r.id]);
  } else {
    await db.execute("UPDATE ads SET status = 'rejected', reviewed_at = ?, review_note = ? WHERE id = ?", [t, note || '未通過審核', r.id]);
  }
  return mapAd(await db.first('SELECT * FROM ads WHERE id = ?', [r.id]), { includePrivate: true });
}
