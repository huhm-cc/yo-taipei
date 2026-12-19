// 後端整合測試：node --test test/
// 以 node:sqlite 模擬 Turso，並攔截 CWA / NVIDIA / TDX / YouBike 外部請求
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { startMockTurso } from './mock-turso.mjs';
import { handleApi } from '../src/router.js';
import { syncWeather, parseForecast, buildSnapshot, parseObservations } from '../src/cwa.js';
import { planWithRules, generatePlan, extractJson } from '../src/ai.js';
import { createDb, splitSql } from '../src/turso.js';
import { translateWeatherZh } from '../src/weather-codes.js';

let mock;
let env;
const realFetch = globalThis.fetch;
const external = { nvidia: null, calls: [] };

const DISTRICTS = ['中正區', '大同區', '中山區', '松山區', '大安區', '萬華區', '信義區', '士林區', '北投區', '內湖區', '南港區', '文山區'];

function cwaForecastSample(baseMs) {
  const iso = (ms) => new Date(ms + 8 * 3600_000).toISOString().replace('Z', '+08:00').replace('.000', '');
  const start = Math.floor(baseMs / (3 * 3600_000)) * 3 * 3600_000 - 3 * 3600_000;
  return {
    success: 'true',
    records: {
      Locations: [{
        LocationsName: '臺北市',
        Location: DISTRICTS.map((name, di) => ({
          LocationName: name,
          Geocode: '63000' + di,
          WeatherElement: [
            { ElementName: '溫度', Time: Array.from({ length: 10 }, (_, k) => ({ DataTime: iso(start + k * 3 * 3600_000), ElementValue: [{ Temperature: String(18 + (di % 4) + (k % 3)) }] })) },
            { ElementName: '體感溫度', Time: Array.from({ length: 10 }, (_, k) => ({ DataTime: iso(start + k * 3 * 3600_000), ElementValue: [{ ApparentTemperature: String(17 + (di % 4)) }] })) },
            { ElementName: '相對濕度', Time: Array.from({ length: 10 }, (_, k) => ({ DataTime: iso(start + k * 3 * 3600_000), ElementValue: [{ RelativeHumidity: '80' }] })) },
            { ElementName: '舒適度指數', Time: Array.from({ length: 10 }, (_, k) => ({ DataTime: iso(start + k * 3 * 3600_000), ElementValue: [{ ComfortIndex: '17', ComfortIndexDescription: '稍有寒意' }] })) },
            { ElementName: '風速', Time: Array.from({ length: 10 }, (_, k) => ({ DataTime: iso(start + k * 3 * 3600_000), ElementValue: [{ WindSpeed: '3', BeaufortScale: '2' }] })) },
            { ElementName: '3小時降雨機率', Time: Array.from({ length: 10 }, (_, k) => ({ StartTime: iso(start + k * 3 * 3600_000), EndTime: iso(start + (k + 1) * 3 * 3600_000), ElementValue: [{ ProbabilityOfPrecipitation: di === 6 ? '70' : String(10 * (k % 4)) }] })) },
            { ElementName: '天氣現象', Time: Array.from({ length: 10 }, (_, k) => ({ StartTime: iso(start + k * 3 * 3600_000), EndTime: iso(start + (k + 1) * 3 * 3600_000), ElementValue: [di === 6 ? { Weather: '多雲午後局部雷陣雨', WeatherCode: '22' } : { Weather: '多雲', WeatherCode: '04' }] })) },
          ],
        })),
      }],
    },
  };
}

function cwaObsSample() {
  return {
    success: 'true',
    records: {
      Station: [
        { StationName: '信義', StationId: 'C0AC70', ObsTime: { DateTime: '2026-12-19T21:50:00+08:00' }, GeoInfo: { CountyName: '臺北市', TownName: '信義區' }, WeatherElement: { Weather: '陰', Now: { Precipitation: 0.5 }, AirTemperature: 17.8, RelativeHumidity: 82 } },
        { StationName: '大安森林', StationId: 'C0A9E0', ObsTime: { DateTime: '2026-12-19T21:50:00+08:00' }, GeoInfo: { CountyName: '臺北市', TownName: '大安區' }, WeatherElement: { Now: { Precipitation: -99 }, AirTemperature: -99, RelativeHumidity: -99 } },
        { StationName: '板橋', StationId: '466880', ObsTime: { DateTime: '2026-12-19T21:50:00+08:00' }, GeoInfo: { CountyName: '新北市', TownName: '板橋區' }, WeatherElement: { AirTemperature: 18.1, RelativeHumidity: 80 } },
      ],
    },
  };
}

function fakeExternalFetch(input, init = {}) {
  const url = typeof input === 'string' ? input : input.url;
  if (url.startsWith(mock.url)) return realFetch(input, init);
  external.calls.push(url);
  const jsonResp = (o, status = 200) => Promise.resolve(new Response(JSON.stringify(o), { status, headers: { 'content-type': 'application/json' } }));
  if (url.includes('opendata.cwa.gov.tw') && url.includes('F-D0047-061')) return jsonResp(cwaForecastSample(Date.now()));
  if (url.includes('opendata.cwa.gov.tw') && url.includes('O-A0001-001')) return jsonResp(cwaObsSample());
  if (url.includes('integrate.api.nvidia.com')) return external.nvidia ? external.nvidia(url, init) : jsonResp({ error: 'no mock' }, 500);
  if (url.includes('youbike_immediate.json')) {
    return jsonResp([
      { sno: '500101001', sna: 'YouBike2.0_捷運科技大樓站', sarea: '大安區', ar: '復興南路二段235號前', snaen: 'YouBike2.0_MRT Technology Bldg. Sta.', total: 28, available_rent_bikes: 10, available_return_bikes: 18, latitude: 25.02605, longitude: 121.5436, act: '1', mday: '2026-12-19 21:59:00' },
      { sno: '500107001', sna: 'YouBike2.0_捷運市政府站(3號出口)', sarea: '信義區', ar: '忠孝東路五段', snaen: 'YouBike2.0_MRT Taipei City Hall Stataion(Exit 3)', tot: 60, sbi: 3, bemp: 57, lat: 25.0408, lng: 121.5674, act: '1' },
    ]);
  }
  if (url.includes('tdx.transportdata.tw/auth')) return jsonResp({ access_token: 'tok', expires_in: 86400 });
  if (url.includes('/Rail/Metro/Alert/TRTC')) return jsonResp({ Alerts: [{ Title: '板南線列車延誤', Status: 2, Scope: { Lines: [{ LineID: 'BL' }] } }] });
  if (url.includes('/Rail/Metro/LiveBoard/TRTC')) return jsonResp([{ LineID: 'R', StationID: 'R10', StationName: { Zh_tw: '台北車站', En: 'Taipei Main Station' }, TripHeadSign: '往淡水', DestinationStationName: { Zh_tw: '淡水', En: 'Tamsui' }, EstimateTime: 2 }]);
  if (url.includes('/Bus/EstimatedTimeOfArrival/City/Taipei/307')) {
    return jsonResp([
      { StopName: { Zh_tw: '捷運西門站', En: 'MRT Ximen Sta.' }, RouteName: { Zh_tw: '307' }, Direction: 0, StopSequence: 5, EstimateTime: 180, StopStatus: 0, PlateNumb: 'EAL-1234' },
      { StopName: { Zh_tw: '撫遠街', En: 'Fuyuan St.' }, RouteName: { Zh_tw: '307' }, Direction: 0, StopSequence: 1, StopStatus: 1 },
    ]);
  }
  return jsonResp({ error: 'unexpected ' + url }, 599);
}

const user = (n) => ({ id: `testuser-${n}-0000`, key: `secret-key-for-user-${n}-xxxxxxxx` });
const U1 = user(1);
const U2 = user(2);

async function call(method, path, { body, as, admin } = {}) {
  const headers = { 'content-type': 'application/json' };
  if (as) { headers['x-user-id'] = as.id; headers['x-user-key'] = as.key; }
  if (admin) headers.authorization = `Bearer ${admin}`;
  const req = new Request(`https://yotaipei.test${path}`, { method, headers, body: body ? JSON.stringify(body) : undefined });
  const pending = [];
  const res = await handleApi(req, env, { waitUntil: (p) => pending.push(p) });
  await Promise.allSettled(pending);
  const ct = res.headers.get('content-type') || '';
  const data = ct.includes('json') ? await res.json() : await res.arrayBuffer();
  return { status: res.status, data, res };
}

before(async () => {
  mock = await startMockTurso();
  env = { TURSO_DATABASE_URL: mock.url, TURSO_AUTH_TOKEN: 'test', ADMIN_TOKEN: 'admin-secret', AUTO_APPROVE_ADS: 'false' };
  globalThis.fetch = fakeExternalFetch;
});

after(async () => {
  globalThis.fetch = realFetch;
  await mock.close();
});

test('health / meta / CORS', async () => {
  const h = await call('GET', '/api/health');
  assert.equal(h.status, 200);
  assert.equal(h.data.ok, true);
  const m = await call('GET', '/api/meta');
  assert.equal(m.data.districts.length, 12);
  assert.equal(m.data.districts[6].nameEn, 'Xinyi Dist.');
  assert.equal(m.data.features.aiModel, 'nvidia/nemotron-3.5-lightning-30b-a3b');
  const opt = await handleApi(new Request('https://x/api/posts', { method: 'OPTIONS' }), env);
  assert.equal(opt.status, 204);
  assert.equal(opt.headers.get('access-control-allow-origin'), '*');
  const nf = await call('GET', '/api/nope');
  assert.equal(nf.status, 404);
  const mm = await call('PATCH', '/api/posts');
  assert.equal(mm.status, 405);
});

test('weather: demo before sync, CWA sync every 10 min writes 12 districts', async () => {
  const demo = await call('GET', '/api/weather');
  assert.equal(demo.data.source, 'demo');
  assert.equal(demo.data.items.length, 12);

  const r1 = await syncWeather({ ...env }, {});
  assert.equal(r1.ok, false, 'no key → error');

  const r = await syncWeather({ ...env, CWA_API_KEY: 'CWA-TEST' });
  assert.equal(r.status, 'ok', JSON.stringify(r));
  assert.equal(r.forecastDistricts, 12);
  assert.equal(r.observedDistricts, 1);

  const w = await call('GET', '/api/weather');
  assert.equal(w.data.source, 'cwa');
  assert.equal(w.data.items.length, 12);
  const xinyi = w.data.items.find((x) => x.districtId === 'xinyi');
  assert.equal(xinyi.pop, 70);
  assert.equal(xinyi.weatherCode, '22');
  assert.equal(xinyi.weatherDescEn, 'Cloudy with Afternoon Thundershower');
  assert.equal(xinyi.category, 'thunder');
  assert.equal(xinyi.obsTemperature, 17.8);
  assert.equal(xinyi.comfortDesc, '稍有寒意');
  assert.ok(xinyi.forecast.length >= 6);
  assert.deepEqual(w.data.rainAlert, ['xinyi']);
  const one = await call('GET', '/api/weather?district=daan');
  assert.equal(one.data.items.length, 1);
  assert.equal(one.data.items[0].obsTemperature, null, '-99 → null');

  const log = await call('GET', '/api/weather/log', { admin: 'admin-secret' });
  assert.ok(log.data.items.length >= 2);
  const denied = await call('POST', '/api/weather/refresh', { admin: 'wrong' });
  assert.equal(denied.status, 403);
});

test('CWA parser supports legacy JSON format and translations', () => {
  const legacy = {
    records: {
      locations: [{
        location: [{
          locationName: '信義區',
          weatherElement: [
            { elementName: 'Wx', time: [{ startTime: '2026-12-19 18:00:00', endTime: '2026-12-20 06:00:00', elementValue: [{ value: '晴午後局部雷陣雨', measures: '自定義 Wx 文字' }, { value: '21', measures: '自定義 Wx 單位' }] }] },
            { elementName: 'PoP6h', time: [{ startTime: '2026-12-19 18:00:00', endTime: '2026-12-20 00:00:00', elementValue: [{ value: '40', measures: '百分比' }] }] },
            { elementName: 'T', time: [{ dataTime: '2026-12-19 21:00:00', elementValue: [{ value: '19', measures: '攝氏度' }] }] },
          ],
        }],
      }],
    },
  };
  const parsed = parseForecast(legacy);
  const snap = buildSnapshot(parsed.xinyi, Date.parse('2026-12-19T22:00:00+08:00'));
  assert.equal(snap.temperature, 19);
  assert.equal(snap.pop, 40);
  assert.equal(snap.weatherCode, '21');
  assert.equal(snap.weatherDesc, '晴午後局部雷陣雨');
  assert.equal(translateWeatherZh('午後雷陣雨'), 'Afternoon Thundershower');
  const obs = parseObservations(cwaObsSample());
  assert.deepEqual(Object.keys(obs), ['xinyi']);
});

test('spots: filters, detail, search', async () => {
  const all = await call('GET', '/api/spots');
  assert.ok(all.data.items.length >= 60);
  const xinyi = await call('GET', '/api/spots?district=xinyi&category=attraction');
  assert.ok(xinyi.data.items.every((s) => s.districtId === 'xinyi' && s.category === 'attraction'));
  const q = await call('GET', '/api/spots?q=101');
  assert.ok(q.data.items.some((s) => s.id === 'xy-taipei101'));
  const indoor = await call('GET', '/api/spots?indoor=1');
  assert.ok(indoor.data.items.every((s) => s.indoor));
  const tag = await call('GET', '/api/spots?tag=nightmarket');
  assert.ok(tag.data.items.length >= 8 && tag.data.items.every((s) => s.tags.includes('nightmarket')));
  const d = await call('GET', '/api/spots/xy-taipei101');
  assert.equal(d.data.nameEn, 'Taipei 101 Observatory');
  assert.deepEqual(d.data.stats, { checkins: 0, favorites: 0, posts: 1 });
  const bad = await call('GET', '/api/spots?district=tokyo');
  assert.equal(bad.status, 400);
  const missing = await call('GET', '/api/spots/nope');
  assert.equal(missing.status, 404);
});

test('identity: auto-register, wrong key rejected', async () => {
  const me = await call('GET', '/api/me', { as: U1 });
  assert.equal(me.status, 200);
  assert.equal(me.data.userId, U1.id);
  assert.match(me.data.nickname, /^旅人/);
  const wrong = await call('GET', '/api/me', { as: { id: U1.id, key: 'another-key-that-is-long-enough' } });
  assert.equal(wrong.status, 401);
  const none = await call('GET', '/api/me');
  assert.equal(none.status, 401);
  const upd = await call('PUT', '/api/me', { as: U1, body: { nickname: '台北小籠包' } });
  assert.equal(upd.data.nickname, '台北小籠包');
});

test('favorites + check-in unlocks district badge', async () => {
  await call('POST', '/api/favorites', { as: U1, body: { spotId: 'xy-elephant' } });
  await call('POST', '/api/favorites', { as: U1, body: { spotId: 'xy-elephant' } });
  const favs = await call('GET', '/api/favorites', { as: U1 });
  assert.equal(favs.data.items.length, 1);
  assert.equal(favs.data.items[0].isFavorite, true);
  const list = await call('GET', '/api/spots?district=xinyi', { as: U1 });
  assert.equal(list.data.items.find((s) => s.id === 'xy-elephant').isFavorite, true);
  const rm = await call('DELETE', '/api/favorites/xy-elephant', { as: U1 });
  assert.equal(rm.data.isFavorite, false);

  const c1 = await call('POST', '/api/checkins', { as: U1, body: { spotId: 'xy-taipei101' } });
  assert.equal(c1.data.badgeUnlocked, 'xinyi');
  assert.equal(c1.data.alreadyToday, false);
  const c2 = await call('POST', '/api/checkins', { as: U1, body: { spotId: 'xy-taipei101' } });
  assert.equal(c2.data.alreadyToday, true);
  assert.equal(c2.data.badgeUnlocked, null);
  const detail = await call('GET', '/api/spots/xy-taipei101', { as: U1 });
  assert.equal(detail.data.checkedIn, true);
});

test('posts: create / validate / like / comment / delete', async () => {
  const invalid = await call('POST', '/api/posts', { as: U1, body: { content: 'x', districtId: 'xinyi', tag: 'food' } });
  assert.equal(invalid.status, 400);
  assert.match(invalid.data.error, /標題/);
  const badTag = await call('POST', '/api/posts', { as: U1, body: { title: 't', content: 'x', districtId: 'xinyi', tag: 'gossip' } });
  assert.equal(badTag.status, 400);
  const spam = await call('POST', '/api/posts', { as: U1, body: { title: '線上娛樂城', content: '快來', districtId: 'xinyi', tag: 'food' } });
  assert.equal(spam.status, 400);

  const p = await call('POST', '/api/posts', { as: U1, body: { title: '象山夜景超美', content: '傍晚爬上去剛好看到 101 點燈！', districtId: 'xinyi', tag: 'checkin', sticker: 'tower101', spotId: 'xy-elephant' } });
  assert.equal(p.status, 200, JSON.stringify(p.data));
  assert.equal(p.data.isMine, true);
  assert.equal(p.data.nickname, '台北小籠包');
  assert.equal(p.data.spotNameZh, '象山步道');

  const feed = await call('GET', '/api/posts?district=xinyi', { as: U2 });
  assert.ok(feed.data.items.length >= 2);
  assert.equal(feed.data.items[0].id, p.data.id);
  assert.equal(feed.data.items[0].isMine, false);
  const byTag = await call('GET', '/api/posts?tag=weather');
  assert.ok(byTag.data.items.every((x) => x.tag === 'weather'));

  const l1 = await call('POST', `/api/posts/${p.data.id}/like`, { as: U2 });
  assert.deepEqual(l1.data, { liked: true, likeCount: 1 });
  const l2 = await call('POST', `/api/posts/${p.data.id}/like`, { as: U1 });
  assert.equal(l2.data.likeCount, 2);
  const l3 = await call('POST', `/api/posts/${p.data.id}/like`, { as: U2 });
  assert.deepEqual(l3.data, { liked: false, likeCount: 1 });

  const cm = await call('POST', `/api/posts/${p.data.id}/comments`, { as: U2, body: { content: '好想去！' } });
  assert.equal(cm.data.isMine, true);
  const cms = await call('GET', `/api/posts/${p.data.id}/comments`, { as: U1 });
  assert.equal(cms.data.items.length, 1);
  assert.equal(cms.data.items[0].isMine, false);
  const pd = await call('GET', `/api/posts/${p.data.id}`, { as: U1 });
  assert.equal(pd.data.commentCount, 1);
  assert.equal(pd.data.liked, true);

  const forbidden = await call('DELETE', `/api/posts/${p.data.id}`, { as: U2 });
  assert.equal(forbidden.status, 403);
  const delC = await call('DELETE', `/api/comments/${cm.data.id}`, { as: U2 });
  assert.equal(delC.data.ok, true);
  const del = await call('DELETE', `/api/posts/${p.data.id}`, { as: U1 });
  assert.equal(del.data.ok, true);
  const gone = await call('GET', `/api/posts/${p.data.id}`);
  assert.equal(gone.status, 404);

  // 分頁
  const page = await call('GET', '/api/posts?limit=2');
  assert.equal(page.data.items.length, 2);
  assert.ok(page.data.nextCursor);
  const page2 = await call('GET', `/api/posts?limit=2&before=${page.data.nextCursor}`);
  assert.ok(page2.data.items.length >= 1);
  assert.ok(page2.data.items.every((x) => x.createdAt < Number(page.data.nextCursor)));

  // 管理員隱藏
  const p2 = await call('POST', '/api/posts', { as: U2, body: { title: '測試', content: '內容', districtId: 'daan', tag: 'avoid' } });
  const hide = await call('POST', `/api/admin/posts/${p2.data.id}/hide`, { admin: 'admin-secret', body: {} });
  assert.equal(hide.data.hidden, true);
  const hiddenGet = await call('GET', `/api/posts/${p2.data.id}`);
  assert.equal(hiddenGet.status, 404);
});

test('image upload stored in Turso and served back', async () => {
  const png = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8/5+hHgAHggJ/PchI7wAAAABJRU5ErkJggg==';
  const up = await call('POST', '/api/uploads', { as: U1, body: { dataUrl: `data:image/png;base64,${png}` } });
  assert.equal(up.status, 200, JSON.stringify(up.data));
  assert.match(up.data.url, /^https:\/\/yotaipei\.test\/api\/uploads\/img-/);
  const path = new URL(up.data.url).pathname;
  const img = await call('GET', path);
  assert.equal(img.status, 200);
  assert.equal(img.res.headers.get('content-type'), 'image/png');
  assert.equal(Buffer.from(img.data).toString('base64'), png);
  const bad = await call('POST', '/api/uploads', { as: U1, body: { dataUrl: 'data:text/html;base64,PGgxPg==' } });
  assert.equal(bad.status, 400);
});

test('itinerary: rules engine, save, update, delete', async () => {
  const g = await call('POST', '/api/itineraries/generate', { as: U1, body: { days: 2, companion: 'couple', interests: ['nightmarket', 'view'] } });
  assert.equal(g.status, 200, JSON.stringify(g.data));
  assert.equal(g.data.source, 'rules');
  assert.equal(g.data.days.length, 2);
  for (const d of g.data.days) {
    assert.ok(d.items.length >= 5, 'at least 5 stops');
    const foods = d.items.filter((i) => i.category === 'food');
    assert.ok(foods.length >= 2, 'lunch + dinner');
  }
  const ids = g.data.days.flatMap((d) => d.items.map((i) => i.spotId));
  assert.equal(new Set(ids).size, ids.length, 'no duplicates');
  assert.equal(g.data.days[0].items.at(-1).category, 'stay', 'multi-day → hotel on day 1');

  const rainy = planWithRules({ spots: (await mock.db.prepare('SELECT * FROM spots').all()), days: 1, companion: 'family', interests: ['rainy'], rainy: true, seed: 42 });
  const indoorRatio = rainy.days[0].items.filter((i) => i.indoor).length / rainy.days[0].items.length;
  assert.ok(indoorRatio >= 0.6, `rainy plan should be mostly indoor (${indoorRatio})`);

  const bad = await call('POST', '/api/itineraries/generate', { body: { days: 9 } });
  assert.equal(bad.status, 400);

  const s = await call('POST', '/api/itineraries', { as: U1, body: { title: '情侶兩日遊', companion: 'couple', interests: ['nightmarket'], plan: g.data } });
  assert.equal(s.status, 200, JSON.stringify(s.data));
  assert.equal(s.data.days, 2);
  const list = await call('GET', '/api/itineraries', { as: U1 });
  assert.equal(list.data.items.length, 1);
  const plan = list.data.items[0].plan;
  plan.days[0].items.reverse();
  const up = await call('PUT', `/api/itineraries/${s.data.id}`, { as: U1, body: { title: '改名了', plan } });
  assert.equal(up.data.title, '改名了');
  assert.equal(up.data.plan.days[0].items[0].spotId, plan.days[0].items[0].spotId);
  const other = await call('GET', `/api/itineraries/${s.data.id}`, { as: U2 });
  assert.equal(other.status, 403);
  const del = await call('DELETE', `/api/itineraries/${s.data.id}`, { as: U1 });
  assert.equal(del.data.ok, true);
});

test('itinerary: NVIDIA Nemotron path, retry without template kwargs, fallback', async () => {
  const spots = await createDb(env).all('SELECT id, district_id, category, name_zh, name_en, desc_zh, desc_en, tags, indoor, rating FROM spots');
  const seen = [];
  external.nvidia = async (url, init) => {
    const body = JSON.parse(init.body);
    seen.push(body);
    assert.equal(body.model, 'nvidia/nemotron-3.5-lightning-30b-a3b');
    assert.equal(init.headers.authorization, 'Bearer nv-test');
    if (body.chat_template_kwargs) return new Response('{"error":"unknown field chat_template_kwargs"}', { status: 400 });
    const content = '<think>planning...</think>```json\n' + JSON.stringify({
      summaryZh: '信義區一日遊', summaryEn: 'A day in Xinyi',
      days: [{ day: 1, titleZh: '信義', titleEn: 'Xinyi', items: [
        { time: '9:30', spotId: 'xy-elephant', durationMin: 90, noteZh: '早上人少', noteEn: 'Fewer people in the morning' },
        { time: '12:00', spotId: 'da-dintaifung', durationMin: 60, noteZh: '小籠包', noteEn: 'Dumplings' },
        { time: '14:00', spotId: 'xy-taipei101', durationMin: 120, noteZh: '觀景台', noteEn: 'Observatory' },
        { time: '15:00', spotId: 'made-up-place', durationMin: 60, noteZh: 'x', noteEn: 'x' },
        { time: '18:00', spotId: 'ss-raohe', durationMin: 120, noteZh: '夜市', noteEn: 'Night market' },
      ] }],
    }) + '\n```';
    return new Response(JSON.stringify({ choices: [{ message: { content } }] }), { status: 200 });
  };
  const plan = await generatePlan({ NVIDIA_API_KEY: 'nv-test' }, { spots, days: 1, companion: 'solo', interests: ['view'], rainy: false });
  assert.equal(plan.source, 'nvidia');
  assert.equal(plan.model, 'nvidia/nemotron-3.5-lightning-30b-a3b');
  assert.equal(seen.length, 2, 'retried without chat_template_kwargs');
  assert.equal(plan.days[0].items.length, 4, 'hallucinated spot dropped');
  assert.equal(plan.days[0].items[0].time, '09:30');
  assert.equal(plan.days[0].items[0].nameZh, '象山步道');

  external.nvidia = async () => new Response(JSON.stringify({ choices: [{ message: { content: 'sorry I cannot' } }] }), { status: 200 });
  const fb = await generatePlan({ NVIDIA_API_KEY: 'nv-test' }, { spots, days: 1, companion: 'solo', interests: [], rainy: false });
  assert.equal(fb.source, 'rules');
  assert.match(fb.fallbackReason, /規則引擎/);

  external.nvidia = async () => new Response('busy', { status: 503 });
  const fb2 = await generatePlan({ NVIDIA_API_KEY: 'nv-test' }, { spots, days: 1, companion: 'solo', interests: [], rainy: false });
  assert.equal(fb2.source, 'rules');
  assert.equal(extractJson('noise {"a":1} tail').a, 1);
});

test('coupons: redeem, idempotent, stock, sold out, badges', async () => {
  const list = await call('GET', '/api/coupons', { as: U2 });
  assert.equal(list.data.items.length, 8);
  const c = list.data.items.find((x) => x.id === 'cp-bao-tea');
  const r = await call('POST', '/api/coupons/cp-bao-tea/redeem', { as: U2 });
  assert.equal(r.status, 200, JSON.stringify(r.data));
  assert.match(r.data.code, /^YT-[A-Z0-9]{4}-[A-Z0-9]{4}$/);
  assert.equal(r.data.badgeUnlocked, 'wenshan');
  const again = await call('POST', '/api/coupons/cp-bao-tea/redeem', { as: U2 });
  assert.equal(again.data.alreadyRedeemed, true);
  assert.equal(again.data.code, r.data.code);
  const after = await call('GET', '/api/coupons', { as: U2 });
  const c2 = after.data.items.find((x) => x.id === 'cp-bao-tea');
  assert.equal(c2.stock, c.stock - 1);
  assert.equal(c2.redeemed, true);

  mock.db.exec("UPDATE coupons SET stock = 0 WHERE id = 'cp-101-cafe'");
  const sold = await call('POST', '/api/coupons/cp-101-cafe/redeem', { as: U2 });
  assert.equal(sold.status, 400);
  assert.equal(sold.data.code, 'sold_out');
  const stockRow = mock.db.prepare("SELECT stock FROM coupons WHERE id = 'cp-101-cafe'").get();
  assert.equal(stockRow.stock, 0);

  const mine = await call('GET', '/api/me/redemptions', { as: U2 });
  assert.equal(mine.data.items.length, 1);
  const badges = await call('GET', '/api/badges', { as: U2 });
  assert.equal(badges.data.total, 12);
  assert.equal(badges.data.unlockedCount, 1);
  assert.equal(badges.data.items.find((b) => b.districtId === 'wenshan').source, 'coupon');
});

test('free ad listing: submit → admin review → live → click → withdraw', async () => {
  const live0 = await call('GET', '/api/ads?track=0');
  assert.equal(live0.data.items.length, 2, 'seeded demo ads');
  const invalid = await call('POST', '/api/ads', { as: U1, body: { merchantName: 'A', districtId: 'daan', category: 'food', headline: 'hi', description: 'short', contactEmail: 'bad', planDays: 3 } });
  assert.equal(invalid.status, 400);
  const body = { merchantName: '永康小包子', districtId: 'daan', category: 'food', headline: '手工小籠包限時9折', description: '每天現包的鮮肉小籠包，出示 App 畫面即享 9 折優惠，歡迎來永康街找我們！', contactEmail: 'shop@example.com', phone: '02-2345-6789', linkUrl: 'https://example.com/shop', offerText: '出示 App 9 折', planDays: 14 };
  const sub = await call('POST', '/api/ads', { as: U1, body });
  assert.equal(sub.status, 200, JSON.stringify(sub.data));
  assert.equal(sub.data.status, 'pending');
  assert.equal(sub.data.contactEmail, 'shop@example.com');
  const live1 = await call('GET', '/api/ads?track=0');
  assert.ok(!live1.data.items.some((a) => a.id === sub.data.id), 'pending ad not public');
  assert.ok(live1.data.items.every((a) => a.contactEmail === null), 'email never public');

  const noAdmin = await call('GET', '/api/admin/ads');
  assert.equal(noAdmin.status, 403);
  const queue = await call('GET', '/api/admin/ads?status=pending', { admin: 'admin-secret' });
  assert.equal(queue.data.items.length, 1);
  const ok = await call('POST', `/api/admin/ads/${sub.data.id}/review`, { admin: 'admin-secret', body: { action: 'approve', note: '歡迎刊登' } });
  assert.equal(ok.data.status, 'approved');
  assert.equal(ok.data.endsAt - ok.data.startsAt, 14 * 86400000);

  const live2 = await call('GET', '/api/ads?district=daan');
  assert.equal(live2.data.items.length, 2, 'demo ad + new ad');
  assert.ok(live2.data.items.some((a) => a.id === sub.data.id));
  const click = await call('POST', `/api/ads/${sub.data.id}/click`);
  assert.equal(click.data.linkUrl, 'https://example.com/shop');
  const mine = await call('GET', '/api/ads/mine', { as: U1 });
  assert.equal(mine.data.items[0].impressions, 1, 'impression tracked once (other queries used track=0)');
  assert.equal(mine.data.items[0].clicks, 1);
  assert.equal(mine.data.items[0].reviewNote, '歡迎刊登');

  const steal = await call('DELETE', `/api/ads/${sub.data.id}`, { as: U2 });
  assert.equal(steal.status, 403);
  const wd = await call('DELETE', `/api/ads/${sub.data.id}`, { as: U1 });
  assert.equal(wd.data.ok, true);
  const live3 = await call('GET', '/api/ads?district=daan&track=0');
  assert.ok(!live3.data.items.some((a) => a.id === sub.data.id), 'withdrawn ad hidden');

  // 自動上架模式 + 速率限制
  const autoEnv = { ...env, AUTO_APPROVE_ADS: 'true' };
  const req = (b) => handleApi(new Request('https://yotaipei.test/api/ads', { method: 'POST', headers: { 'x-user-id': U2.id, 'x-user-key': U2.key, 'content-type': 'application/json' }, body: JSON.stringify(b) }), autoEnv);
  const a1 = await (await req({ ...body, merchantName: '店家一號' })).json();
  assert.equal(a1.status, 'approved');
  await req({ ...body, merchantName: '店家二號' });
  await req({ ...body, merchantName: '店家三號' });
  const fourth = await req({ ...body, merchantName: '店家四號' });
  assert.equal(fourth.status, 429);
});

test('events', async () => {
  const ev = await call('GET', '/api/events');
  assert.ok(ev.data.items.length >= 5);
  assert.ok(ev.data.items[0].startDate <= ev.data.items[1].startDate);
});

test('transit: static without TDX, live with TDX, YouBike open data', async () => {
  const m0 = await call('GET', '/api/transit/metro');
  assert.equal(m0.data.source, 'static');
  assert.equal(m0.data.lines.length, 6);
  const b0 = await call('GET', '/api/transit/bus?route=307');
  assert.equal(b0.data.items.length, 0);
  assert.match(b0.data.messageZh, /TDX/);

  const tdxEnv = { ...env, TDX_CLIENT_ID: 'id', TDX_CLIENT_SECRET: 'secret' };
  const mReq = await handleApi(new Request('https://yotaipei.test/api/transit/metro'), tdxEnv);
  const m = await mReq.json();
  assert.equal(m.source, 'tdx');
  assert.equal(m.lines.find((l) => l.id === 'BL').status, 'alert');
  assert.equal(m.lines.find((l) => l.id === 'R').status, 'normal');
  assert.equal(m.board[0].destinationZh, '淡水');
  assert.equal(m.board[0].etaMin, 2);
  const bReq = await handleApi(new Request('https://yotaipei.test/api/transit/bus?route=307'), tdxEnv);
  const b = await bReq.json();
  assert.equal(b.items.length, 2);
  assert.equal(b.items[0].stopZh, '撫遠街', 'sorted by sequence');
  assert.equal(b.items[0].statusZh, '尚未發車');
  assert.equal(b.items[1].etaSec, 180);

  const yb = await call('GET', '/api/transit/youbike?district=daan');
  assert.equal(yb.data.items.length, 1);
  assert.equal(yb.data.items[0].nameZh, '捷運科技大樓站');
  assert.equal(yb.data.items[0].rent, 10);
  const yb2 = await call('GET', '/api/transit/youbike?district=xinyi');
  assert.equal(yb2.data.items[0].total, 60, 'legacy tot/sbi fields');
  assert.equal(yb2.data.items[0].rent, 3);
});

test('turso client: transaction rolls back on error, splitSql handles quotes', async () => {
  const db = createDb(env);
  await assert.rejects(() => db.batch([
    { sql: "INSERT INTO districts (id, name_zh, name_en) VALUES ('tmp', '暫', 'Tmp')" },
    { sql: 'INSERT INTO not_a_table VALUES (1)' },
  ]));
  const row = await db.first("SELECT id FROM districts WHERE id = 'tmp'");
  assert.equal(row, null, 'rolled back');
  const parts = splitSql("INSERT INTO t VALUES ('a;b', 'it''s'); -- comment; here\nSELECT 1;");
  assert.equal(parts.length, 2);
  assert.ok(parts[0].includes("'a;b'"));
});
