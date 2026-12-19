// 遊台北 YoTaipei REST API 路由（Cloudflare Pages Functions 與本機測試共用）
import { createDb } from './turso.js';
import { CORS_HEADERS, errorResponse, json, notFound } from './util.js';
import * as content from './routes/content.js';
import * as social from './routes/social.js';
import * as planner from './routes/planner.js';
import * as deals from './routes/deals.js';
import { getMetro, getBusEta, getYouBike } from './transit.js';
import { DISTRICT_ZH } from './util.js';

const routes = [
  ['GET', '/api/health', content.health],
  ['GET', '/api/meta', content.meta],

  ['GET', '/api/weather', content.getWeather],
  ['POST', '/api/weather/refresh', content.refreshWeather],
  ['GET', '/api/weather/log', content.weatherLog],

  ['GET', '/api/spots', content.listSpots],
  ['GET', '/api/spots/:id', content.getSpot],
  ['GET', '/api/favorites', content.listFavorites],
  ['POST', '/api/favorites', content.addFavorite],
  ['DELETE', '/api/favorites/:spotId', content.removeFavorite],
  ['POST', '/api/checkins', content.checkin],
  ['GET', '/api/events', content.listEvents],
  ['GET', '/api/me', content.getMe],
  ['PUT', '/api/me', content.updateMe],

  ['GET', '/api/posts', social.listPosts],
  ['POST', '/api/posts', social.createPost],
  ['GET', '/api/posts/:id', social.getPost],
  ['DELETE', '/api/posts/:id', social.deletePost],
  ['POST', '/api/posts/:id/like', social.toggleLike],
  ['GET', '/api/posts/:id/comments', social.listComments],
  ['POST', '/api/posts/:id/comments', social.createComment],
  ['DELETE', '/api/comments/:id', social.deleteComment],
  ['POST', '/api/uploads', social.uploadImage],
  ['GET', '/api/uploads/:id', social.getImage],

  ['POST', '/api/itineraries/generate', planner.generate],
  ['GET', '/api/itineraries', planner.listItineraries],
  ['POST', '/api/itineraries', planner.saveItinerary],
  ['GET', '/api/itineraries/:id', planner.getItinerary],
  ['PUT', '/api/itineraries/:id', planner.updateItinerary],
  ['DELETE', '/api/itineraries/:id', planner.deleteItinerary],

  ['GET', '/api/coupons', deals.listCoupons],
  ['POST', '/api/coupons/:id/redeem', deals.redeemCoupon],
  ['GET', '/api/me/redemptions', deals.myRedemptions],
  ['GET', '/api/badges', deals.listBadges],

  ['GET', '/api/ads', deals.listActiveAds],
  ['POST', '/api/ads', deals.submitAd],
  ['GET', '/api/ads/mine', deals.myAds],
  ['DELETE', '/api/ads/:id', deals.withdrawAd],
  ['POST', '/api/ads/:id/click', deals.clickAd],
  ['GET', '/api/admin/ads', deals.adminListAds],
  ['POST', '/api/admin/ads/:id/review', deals.adminReviewAd],
  ['POST', '/api/admin/posts/:id/hide', social.hidePost],

  ['GET', '/api/transit/metro', async ({ env }) => getMetro(env)],
  ['GET', '/api/transit/bus', async ({ env, url }) => getBusEta(env, url.searchParams.get('route'))],
  ['GET', '/api/transit/youbike', async ({ env, url }) => {
    const d = url.searchParams.get('district');
    return getYouBike(env, { districtZh: d ? DISTRICT_ZH[d] || d : null, q: url.searchParams.get('q') });
  }],
].map(([method, pattern, handler]) => ({ method, parts: pattern.split('/').filter(Boolean), handler }));

function match(method, pathname) {
  const segs = pathname.replace(/\/+$/, '').split('/').filter(Boolean);
  let methodMismatch = false;
  for (const r of routes) {
    if (r.parts.length !== segs.length) continue;
    const params = {};
    let ok = true;
    for (let i = 0; i < segs.length; i++) {
      const p = r.parts[i];
      if (p.startsWith(':')) params[p.slice(1)] = decodeURIComponent(segs[i]);
      else if (p !== segs[i]) { ok = false; break; }
    }
    if (!ok) continue;
    if (r.method !== method) { methodMismatch = true; continue; }
    return { route: r, params };
  }
  return { route: null, methodMismatch };
}

/**
 * @param {Request} request
 * @param {object} env Cloudflare 環境變數 / bindings
 * @param {{waitUntil?: (p: Promise<any>) => void, db?: any}} ctx
 */
export async function handleApi(request, env, ctx = {}) {
  if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: CORS_HEADERS });
  const url = new URL(request.url);
  try {
    const { route, params, methodMismatch } = match(request.method, url.pathname);
    if (!route) {
      if (methodMismatch) return json({ error: '不支援的 HTTP 方法', code: 'method_not_allowed' }, 405);
      throw notFound('找不到 API 路徑');
    }
    const db = ctx.db || createDb(env);
    const waitUntil = ctx.waitUntil ? (p) => ctx.waitUntil(p) : (p) => { p?.catch?.(() => {}); };
    const result = await route.handler({ request, env, db, url, params, waitUntil });
    if (result instanceof Response) return result;
    return json(result);
  } catch (err) {
    return errorResponse(err);
  }
}
