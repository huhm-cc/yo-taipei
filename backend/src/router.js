// 遊台北 YoTaipei REST API 路由（Cloudflare Pages Functions 與本機測試共用）
import { createDb } from './turso.js';
import { CORS_HEADERS, errorResponse, json, notFound, DISTRICT_ZH } from './util.js';
import * as auth from './auth.js';
import * as places from './places.js';
import * as threads from './threads.js';
import * as planner from './planner.js';
import * as ads from './ads.js';
import * as guide from './guide-routes.js';
import * as routing from './routing.js';
import * as shops from './shops.js';
import * as push from './push.js';
import * as admin from './admin.js';
import * as security from './security.js';
import { listFacilities } from './facilities.js';
import { getMetro, getBusEta, getYouBike, getLines, getStationBoard, findFlight } from './transit.js';

const num = (v) => (v === null || v === '' ? NaN : Number(v));

const routes = [
  ['GET', '/api/health', guide.health],
  ['GET', '/api/meta', guide.meta],

  ['POST', '/api/auth/register', auth.register],
  ['POST', '/api/auth/login', auth.login],
  ['POST', '/api/auth/logout', auth.logout],
  ['GET', '/api/me', auth.me],
  ['PUT', '/api/me', auth.updateMe],
  ['POST', '/api/me/password', auth.changePassword],
  ['POST', '/api/me/delete', auth.deleteAccount],

  ['GET', '/api/weather', guide.getWeather],

  ['GET', '/api/places', places.listPlaces],
  ['POST', '/api/places', places.createPlace],
  ['GET', '/api/places/random', places.randomPlaces],
  ['GET', '/api/places/suggest', places.suggestPlaces],
  ['GET', '/api/places/:id', places.getPlace],
  ['POST', '/api/places/:id/reports', places.reportPlace],
  ['POST', '/api/places/:id/favorite', places.addFavorite],
  ['DELETE', '/api/places/:id/favorite', places.removeFavorite],
  ['GET', '/api/favorites', places.listFavorites],
  ['GET', '/api/themes', places.listThemes],
  ['GET', '/api/rain', places.rainShelter],

  ['POST', '/api/checkins', places.checkin],
  ['GET', '/api/checkins', places.listCheckins],
  ['DELETE', '/api/checkins/:id', places.deleteCheckin],
  ['POST', '/api/trips', guide.createTrip],
  ['GET', '/api/trips', guide.listTrips],
  ['GET', '/api/trips/:id', guide.getTrip],
  ['DELETE', '/api/trips/:id', guide.deleteTrip],
  ['GET', '/api/trips/:id/card.svg', guide.tripCard],

  ['GET', '/api/threads', threads.listThreads],
  ['POST', '/api/threads', threads.createThread],
  ['GET', '/api/threads/:id', threads.getThread],
  ['DELETE', '/api/threads/:id', threads.deleteThread],
  ['POST', '/api/threads/:id/like', threads.toggleLike],
  ['POST', '/api/threads/:id/repost', threads.toggleRepost],
  ['POST', '/api/admin/threads/:id/hide', threads.hideThread],
  ['POST', '/api/threads/:id/report', threads.reportThread],

  ['GET', '/api/app/latest', guide.appLatest],
  ['GET', '/api/tiles/:z/:x/:y', guide.tile],
  ['POST', '/api/auth/forgot', security.forgotPassword],
  ['POST', '/api/auth/reset', security.resetPassword],
  ['POST', '/api/auth/verify-email', security.verifyEmail],
  ['POST', '/api/auth/resend-verify', security.resendVerify],
  ['POST', '/api/log', security.logClientError],

  ['GET', '/api/push/key', push.pushKey],
  ['POST', '/api/push/subscribe', push.subscribe],
  ['POST', '/api/push/unsubscribe', push.unsubscribe],
  ['GET', '/api/notifications', push.listNotifications],
  ['POST', '/api/notifications/read', push.markRead],

  ['POST', '/api/support', admin.createTicket],
  ['GET', '/api/support/mine', admin.myTickets],
  ['GET', '/api/admin/overview', admin.overview],
  ['GET', '/api/admin/threads', admin.listThreads],
  ['POST', '/api/admin/threads/:id', admin.moderateThread],
  ['GET', '/api/admin/users', admin.listUsers],
  ['POST', '/api/admin/users/:id', admin.updateUser],
  ['POST', '/api/admin/broadcast', admin.sendBroadcast],
  ['GET', '/api/admin/support', admin.listTickets],
  ['GET', '/api/admin/errors', admin.listErrors],
  ['POST', '/api/admin/support/:id', admin.answerTicket],
  ['GET', '/api/users', threads.searchUsers],
  ['GET', '/api/users/:username', threads.getProfile],
  ['POST', '/api/users/:username/follow', threads.toggleFollow],
  ['POST', '/api/uploads', threads.uploadImage],
  ['GET', '/api/uploads/:id', threads.getImage],

  ['POST', '/api/itineraries/generate', planner.generate],
  ['GET', '/api/itineraries', planner.listItineraries],
  ['POST', '/api/itineraries', planner.saveItinerary],
  ['GET', '/api/itineraries/:id', planner.getItinerary],
  ['PUT', '/api/itineraries/:id', planner.updateItinerary],
  ['DELETE', '/api/itineraries/:id', planner.deleteItinerary],

  ['GET', '/api/ads', ads.listActiveAds],
  ['POST', '/api/ads', ads.submitAd],
  ['GET', '/api/ads/mine', ads.myAds],
  ['DELETE', '/api/ads/:id', ads.withdrawAd],
  ['POST', '/api/ads/:id/click', ads.clickAd],
  ['GET', '/api/admin/ads', ads.adminListAds],
  ['POST', '/api/admin/ads/:id/review', ads.adminReviewAd],

  ['GET', '/api/magazine', guide.listMagazine],
  ['GET', '/api/magazine/:id', guide.getMagazine],
  ['GET', '/api/night-markets', guide.listNightMarkets],
  ['GET', '/api/night-markets/:id', guide.getNightMarket],
  ['GET', '/api/facilities', listFacilities],
  ['GET', '/api/sos', guide.sos],
  ['GET', '/api/shopping', guide.shopping],
  ['POST', '/api/departure', guide.planDeparture],
  ['GET', '/api/crowd', guide.crowd],

  ['GET', '/api/route', routing.planRoute],
  ['GET', '/api/shops/nearby', shops.nearby],
  ['GET', '/api/shops/search', shops.search],
  ['POST', '/api/shops/from-link', shops.fromLink],
  ['GET', '/api/transit/metro', async ({ env }) => getMetro(env)],
  ['GET', '/api/transit/lines', async ({ env }) => getLines(env)],
  ['GET', '/api/transit/station', async ({ env, url }) => getStationBoard(env, url.searchParams.get('name'))],
  ['GET', '/api/transit/bus', async ({ env, url }) => getBusEta(env, url.searchParams.get('route'))],
  ['GET', '/api/transit/flight', async ({ env, url }) => ({ flight: await findFlight(env, url.searchParams.get('no')) })],
  ['GET', '/api/transit/youbike', async ({ env, url }) => {
    const d = url.searchParams.get('district');
    return getYouBike(env, { districtZh: d ? DISTRICT_ZH[d] || d : null, q: url.searchParams.get('q'), lat: num(url.searchParams.get('lat')), lng: num(url.searchParams.get('lng')) });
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
 * @param {object} env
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
    // 公開讀取的資料可以給瀏覽器短暫快取
    const cacheable = request.method === 'GET' && /^\/api\/(meta|magazine|themes|night-markets$|sos|shopping|transit\/lines)/.test(url.pathname);
    return json(result, 200, cacheable ? { 'cache-control': 'public, max-age=300' } : {});
  } catch (err) {
    return errorResponse(err);
  }
}
