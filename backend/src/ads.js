// 免費廣告刊登（網頁版提供刊登入口，App 只顯示已核准的廣告）
import { requireAccount, requireAdmin } from './auth.js';
import { bad, clampInt, DAY_MS, DISTRICT_IDS, forbidden, isHttpUrl, notFound, now, oneOf, readJson, str, tooMany, uid, assertClean } from './util.js';

export const AD_CATEGORIES = ['food', 'stay', 'shop', 'experience', 'event', 'service'];
export const AD_PLANS = [7, 14, 30];
const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,24}$/;
const PHONE_RE = /^[0-9+\-() #]{6,20}$/;

const mapAd = (r, { includePrivate = false } = {}) => ({
  id: r.id,
  merchantName: r.merchant_name,
  districtId: r.district_id,
  category: r.category,
  headline: r.headline,
  description: r.description,
  imageUrl: r.image_url || null,
  linkUrl: r.link_url || null,
  phone: r.phone || null,
  address: r.address || null,
  offerText: r.offer_text || null,
  planDays: r.plan_days,
  status: r.status,
  startsAt: r.starts_at ?? null,
  endsAt: r.ends_at ?? null,
  impressions: r.impressions ?? 0,
  clicks: r.clicks ?? 0,
  createdAt: r.created_at,
  reviewNote: includePrivate ? r.reject_reason || null : null,
  contactEmail: includePrivate ? r.contact_email : null,
});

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
  const u = await requireAccount(request, db, env);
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
  const address = str(body, 'address', { max: 120, label: '地址' });
  const contactEmail = str(body, 'contactEmail', { required: true, max: 200, label: '聯絡 Email' });
  if (!EMAIL_RE.test(contactEmail)) throw bad('Email 格式不正確');
  const planDays = Number(body.planDays ?? 14);
  if (!AD_PLANS.includes(planDays)) throw bad('刊登天數只能選 7 / 14 / 30 天');
  assertClean(merchantName, headline, description, offerText);

  const t = now();
  const recent = await db.first("SELECT COUNT(*) AS n, SUM(CASE WHEN status = 'pending' THEN 1 ELSE 0 END) AS pending FROM ads WHERE account_id = ? AND created_at > ?", [u.id, t - DAY_MS]);
  if ((recent?.n ?? 0) >= 3) throw tooMany('每 24 小時最多送出 3 則免費廣告');
  const pending = await db.first("SELECT COUNT(*) AS n FROM ads WHERE account_id = ? AND status = 'pending'", [u.id]);
  if ((pending?.n ?? 0) >= 5) throw tooMany('審核中的廣告已達 5 則，請等待審核');

  const auto = env.AUTO_APPROVE_ADS === 'true';
  const id = uid('ad');
  await db.execute(
    `INSERT INTO ads (id, account_id, merchant_name, district_id, category, headline, description, image_url, link_url, phone, address, offer_text, contact_email, plan_days, status, starts_at, ends_at, impressions, clicks, created_at, reviewed_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?)`,
    [id, u.id, merchantName, districtId, category, headline, description, imageUrl, linkUrl, phone, address, offerText, contactEmail, planDays,
      auto ? 'approved' : 'pending', auto ? t : null, auto ? t + planDays * DAY_MS : null, t, auto ? t : null],
  );
  const row = await db.first('SELECT * FROM ads WHERE id = ?', [id]);
  return mapAd(row, { includePrivate: true });
}

export async function myAds({ db, env, request }) {
  const u = await requireAccount(request, db, env);
  const rows = await db.all('SELECT * FROM ads WHERE account_id = ? ORDER BY created_at DESC LIMIT 50', [u.id]);
  return { items: rows.map((r) => mapAd(r, { includePrivate: true })) };
}

export async function withdrawAd({ db, env, request, params }) {
  const u = await requireAccount(request, db, env);
  const r = await db.first('SELECT account_id FROM ads WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這則廣告');
  if (r.account_id !== u.id) throw forbidden('只能下架自己的廣告');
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
  await requireAdmin(request, db, env);
  const status = url.searchParams.get('status') || 'pending';
  const rows = await db.all('SELECT * FROM ads WHERE status = ? ORDER BY created_at ASC LIMIT 100', [status]);
  return { items: rows.map((r) => mapAd(r, { includePrivate: true })) };
}

export async function adminReviewAd({ db, env, request, params }) {
  await requireAdmin(request, db, env);
  const body = await readJson(request);
  const action = oneOf(String(body.action || ''), ['approve', 'reject'], '審核動作');
  const note = str(body, 'note', { max: 200, label: '審核備註' });
  const r = await db.first('SELECT * FROM ads WHERE id = ?', [params.id]);
  if (!r) throw notFound('找不到這則廣告');
  const t = now();
  if (action === 'approve') {
    await db.execute("UPDATE ads SET status = 'approved', starts_at = ?, ends_at = ?, reviewed_at = ?, reject_reason = ? WHERE id = ?", [t, t + r.plan_days * DAY_MS, t, note, r.id]);
  } else {
    await db.execute("UPDATE ads SET status = 'rejected', reviewed_at = ?, reject_reason = ? WHERE id = ?", [t, note || '未通過審核', r.id]);
  }
  return mapAd(await db.first('SELECT * FROM ads WHERE id = ?', [r.id]), { includePrivate: true });
}
