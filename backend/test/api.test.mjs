// 後端整合測試：node --test test/
// 以 node:sqlite 模擬 Turso，並攔截 CWA / NVIDIA / TDX / YouBike 外部請求
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { startMockTurso } from './mock-turso.mjs';
import { handleApi } from '../src/router.js';
import { syncWeather, parseForecast, buildSnapshot, parseObservations } from '../src/cwa.js';
import { planWithRules, generatePlan, extractJson } from '../src/ai.js';
import { createDb, splitSql } from '../src/turso.js';
import { isOpenAt } from '../src/hours.js';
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
  if (url.includes('/Rail/Metro/Station/TRTC')) {
    return jsonResp([
      { StationID: 'BL12', StationName: { Zh_tw: '台北車站', En: 'Taipei Main Station' }, StationPosition: { PositionLat: 25.0462, PositionLon: 121.5174 } },
      { StationID: 'R10', StationName: { Zh_tw: '台北車站', En: 'Taipei Main Station' }, StationPosition: { PositionLat: 25.0463, PositionLon: 121.5176 } },
      { StationID: 'R03', StationName: { Zh_tw: '台北101/世貿', En: 'Taipei 101/World Trade Center' }, StationPosition: { PositionLat: 25.0331, PositionLon: 121.5628 } },
      { StationID: 'BL11', StationName: { Zh_tw: '西門', En: 'Ximen' }, StationPosition: { PositionLat: 25.0421, PositionLon: 121.5083 } },
    ]);
  }
  if (url.includes('/Rail/Metro/StationOfLine/TRTC')) {
    return jsonResp([{ LineID: 'BL', Stations: [{ Sequence: 1, StationID: 'BL11', StationName: { Zh_tw: '西門', En: 'Ximen' } }, { Sequence: 2, StationID: 'BL12', StationName: { Zh_tw: '台北車站', En: 'Taipei Main Station' } }] }]);
  }
  if (url.includes('/Rail/Metro/StationExit/TRTC')) {
    return jsonResp([{ StationID: 'BL11', StationName: { Zh_tw: '西門', En: 'Ximen' }, ExitID: 'BL11-6', ExitName: { Zh_tw: '6號出口', En: 'Exit 6' }, LocationDescription: '漢中街', Elevator: true, ExitPosition: { PositionLat: 25.042, PositionLon: 121.508 } }, { StationID: 'BL11', ExitID: 'BL11-1', Elevator: false, ExitPosition: { PositionLat: 25.0422, PositionLon: 121.5085 } }]);
  }
  if (url.includes('/Air/FIDS/Airport/Departure/TPE')) {
    return jsonResp([{ AirlineID: 'CI', FlightNumber: '100', ArrivalAirportID: 'NRT', Terminal: '2', ScheduleDepartureTime: '2026-12-21T15:30', DepartureRemark: '準時' }]);
  }
  if (url.includes('/Air/FIDS/Airport/Departure/TSA')) return jsonResp([]);
  if (url.includes('/Parking/OffStreet/CarPark/City/Taipei')) return jsonResp({ CarParks: [{ CarParkID: 'P1', CarParkName: { Zh_tw: '西門停車場' }, CarParkPosition: { PositionLat: 25.0425, PositionLon: 121.508 } }] });
  if (url.includes('/Parking/OffStreet/ParkingAvailability/City/Taipei')) return jsonResp({ ParkingAvailabilities: [{ CarParkID: 'P1', TotalSpaces: 100, AvailableSpaces: 5 }] });
  if (url.includes('data.taipei/api/v1/dataset/9e0e6ad4')) {
    return jsonResp({ result: { count: 2, results: [
      { 行政區: '萬華區', 公廁類別: '捷運站', 公廁名稱: '捷運西門站', 公廁地址: '臺北市萬華區寶慶路32號B1', 經度: '121.5081', 緯度: '25.0421', 管理單位: '臺北捷運', 座數: '12', 無障礙廁座數: '1', 親子廁座數: '1' },
      { 行政區: '北投區', 公廁類別: '公園', 公廁名稱: '北投公園', 公廁地址: '臺北市北投區中山路', 經度: '121.507', 緯度: '25.137', 座數: '6', 無障礙廁座數: '0', 親子廁座數: '0' },
    ] } });
  }
  if (url.includes('data.taipei/api/v1/dataset/a90ae184')) return jsonResp({ result: { count: 1, results: [{ name: '西門町派出所', content: '電話：(02)2381-4013', display_addr: '臺北市萬華區成都路1號' }] } });
  if (url.includes('data.taipei')) return jsonResp({ result: { count: 0, results: [] } });
  return jsonResp({ error: 'unexpected ' + url }, 599);
}


async function call(method, path, { body, token, admin, headers: extra } = {}) {
  const headers = { 'content-type': 'application/json', 'cf-connecting-ip': extra?.ip || '1.2.3.4', ...(extra || {}) };
  if (token) headers.authorization = `Bearer ${token}`;
  if (admin) headers.authorization = `Bearer ${admin}`;
  const req = new Request(`https://yotaipei.test${path}`, { method, headers, body: body ? JSON.stringify(body) : undefined });
  const pending = [];
  const res = await handleApi(req, env, { waitUntil: (p) => pending.push(p) });
  await Promise.allSettled(pending);
  const ct = res.headers.get('content-type') || '';
  const data = ct.includes('json') ? await res.json() : await res.text();
  return { status: res.status, data, res };
}

async function curatedSpots() {
  const rows = await createDb(env).all("SELECT id, district_id, grp, category, name, name_en, desc_zh, desc_en, tags FROM places WHERE source = 'curated' AND grp IN ('sight','food','stay') AND category <> 'stall'");
  return rows.map((p) => ({ id: p.id, district_id: p.district_id, category: p.grp === 'stay' ? 'stay' : p.grp === 'food' ? 'food' : 'attraction', name_zh: p.name, name_en: p.name_en, desc_zh: p.desc_zh, desc_en: p.desc_en, tags: (p.tags || '').replace(/^,|,$/g, ''), indoor: (p.tags || '').includes(',indoor,') ? 1 : 0, rating: 0 }));
}

const T = {};

before(async () => {
  mock = await startMockTurso();
  env = { NO_IP_LIMIT: '1', TURSO_DATABASE_URL: mock.url, TURSO_AUTH_TOKEN: 'test', ADMIN_TOKEN: 'admin-secret', ADMIN_EMAILS: 'boss@example.com', TDX_CLIENT_ID: 'id', TDX_CLIENT_SECRET: 'secret' };
  globalThis.fetch = fakeExternalFetch;
});

after(async () => {
  globalThis.fetch = realFetch;
  await mock.close();
});

test('health / meta / CORS / 404', async () => {
  const h = await call('GET', '/api/health');
  assert.equal(h.data.ok, true);
  const m = await call('GET', '/api/meta');
  assert.equal(m.data.districts.length, 12);
  assert.equal(m.data.features.aiModel, 'nvidia/nemotron-3.5-lightning-30b-a3b');
  assert.ok(m.data.themes.length >= 10);
  const opt = await handleApi(new Request('https://x/api/threads', { method: 'OPTIONS' }), env);
  assert.equal(opt.status, 204);
  assert.equal((await call('GET', '/api/nope')).status, 404);
  assert.equal((await call('PATCH', '/api/threads')).status, 405);
});

test('weather: empty until CWA sync, no demo data', async () => {
  const empty = await call('GET', '/api/weather');
  assert.equal(empty.data.items.length, 0);
  const r = await syncWeather({ ...env, CWA_API_KEY: 'CWA-TEST' });
  assert.equal(r.status, 'ok', JSON.stringify(r));
  const w = await call('GET', '/api/weather');
  assert.equal(w.data.items.length, 12);
  const xinyi = w.data.items.find((x) => x.districtId === 'xinyi');
  assert.equal(xinyi.pop, 70);
  assert.deepEqual(w.data.rainAlert, ['xinyi']);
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


test('auth: register, duplicate, login, me, update, password, logout', async () => {
  const bad = await call('POST', '/api/auth/register', { body: { email: 'x', username: 'ab', password: '1' } });
  assert.equal(bad.status, 400);
  const r1 = await call('POST', '/api/auth/register', { body: { email: 'Amy@Example.com', username: 'amy_tw', password: 'password-1' } });
  assert.equal(r1.status, 200, JSON.stringify(r1.data));
  assert.equal(r1.data.token.length, 64);
  assert.equal(r1.data.account.email, 'amy@example.com');
  T.amy = r1.data.token;
  const dup = await call('POST', '/api/auth/register', { body: { email: 'amy@example.com', username: 'other', password: 'password-1' } });
  assert.equal(dup.status, 409);
  const dupName = await call('POST', '/api/auth/register', { body: { email: 'b@example.com', username: 'AMY_TW', password: 'password-1' } });
  assert.equal(dupName.status, 409);
  const r2 = await call('POST', '/api/auth/register', { body: { email: 'bob@example.com', username: 'bob', password: 'password-2' } });
  T.bob = r2.data.token;
  const boss = await call('POST', '/api/auth/register', { body: { email: 'boss@example.com', username: 'boss', password: 'password-3' } });
  assert.equal(boss.data.account.isAdmin, true);
  T.boss = boss.data.token;

  assert.equal((await call('POST', '/api/auth/login', { body: { login: 'amy_tw', password: 'wrong-pass' } })).status, 401);
  const li = await call('POST', '/api/auth/login', { body: { login: 'AMY@example.com', password: 'password-1' } });
  assert.equal(li.status, 200);
  const me = await call('GET', '/api/me', { token: li.data.token });
  assert.equal(me.data.account.username, 'amy_tw');
  assert.equal((await call('GET', '/api/me')).status, 401);
  const up = await call('PUT', '/api/me', { token: T.amy, body: { displayName: 'Amy 在台北', bio: '喜歡咖啡' } });
  assert.equal(up.data.account.displayName, 'Amy 在台北');
  const pw = await call('POST', '/api/me/password', { token: T.amy, body: { oldPassword: 'password-1', newPassword: 'password-11' } });
  assert.equal(pw.data.ok, true);
  assert.equal((await call('GET', '/api/me', { token: li.data.token })).status, 401, 'other sessions revoked');
  assert.equal((await call('GET', '/api/me', { token: T.amy })).status, 200, 'current session kept');
  const lo = await call('POST', '/api/auth/login', { body: { login: 'amy_tw', password: 'password-11' } });
  await call('POST', '/api/auth/logout', { token: lo.data.token });
  assert.equal((await call('GET', '/api/me', { token: lo.data.token })).status, 401);
});

test('hours parser', () => {
  const mon13 = Date.parse('2026-12-21T05:00:00Z');
  assert.equal(isOpenAt('Mo-Su 11:00-21:30', mon13), true);
  assert.equal(isOpenAt('Tu-Su 09:00-17:00; Mo off', mon13), false);
  assert.equal(isOpenAt('09:30–17:00（週一休館）', mon13), false);
  assert.equal(isOpenAt('24/7', mon13), true);
  assert.equal(isOpenAt(null, mon13), null);
});

test('places: search, filters, themes, detail, suggest, random, rain shelter', async () => {
  const all = await call('GET', '/api/places?limit=100');
  assert.ok(all.data.total > 550, `total ${all.data.total}`);
  assert.equal(all.data.items[0].source, 'curated');
  const q = await call('GET', '/api/places?q=' + encodeURIComponent('故宮'));
  assert.ok(q.data.items.some((p) => p.id === 'sl-npm'));
  const hotels = await call('GET', '/api/places?grp=stay&limit=100');
  assert.ok(hotels.data.items.some((p) => p.id === 'ht-grand-hyatt'));
  assert.ok(hotels.data.items.every((p) => p.grp === 'stay'));
  const acc = await call('GET', '/api/places?tags=accessible&limit=100');
  assert.ok(acc.data.items.length > 10 && acc.data.items.every((p) => p.tags.includes('accessible')));
  const near = await call('GET', '/api/places?lat=25.0421&lng=121.5083&radius=500');
  assert.ok(near.data.items.length > 0);
  assert.ok(near.data.items[0].distanceM <= near.data.items.at(-1).distanceM);
  const area = await call('GET', '/api/places?area=ximen&limit=100');
  assert.ok(area.data.items.length > 0 && area.data.items.every((p) => p.area?.id === 'ximen'));
  const line = await call('GET', '/api/places?line=BL&limit=100');
  assert.ok(line.data.items.every((p) => p.mrt?.lineIds.includes('BL')));
  const th = await call('GET', '/api/themes');
  assert.ok(th.data.items.find((x) => x.id === 'museums').count > 10);
  const rainy = await call('GET', '/api/places?theme=rainy&limit=100');
  assert.ok(rainy.data.items.length > 20);
  const d = await call('GET', '/api/places/sl-npm');
  assert.equal(d.data.place.name, '國立故宮博物院');
  assert.equal(d.data.place.info.transportZh.includes('士林'), true);
  const s = await call('GET', '/api/places/suggest?q=' + encodeURIComponent('鼎泰豐'));
  assert.ok(s.data.items.length >= 1);
  const rnd = await call('GET', '/api/places/random?count=6');
  assert.equal(rnd.data.items.length, 6);
  const rain = await call('GET', '/api/rain?lat=25.047&lng=121.517');
  assert.equal(rain.data.shelters[0].kind === 'underground' || rain.data.shelters[0].kind === 'mall', true);
  assert.ok(rain.data.places.length > 0);
});

test('reports, favorites, check-ins, trip card', async () => {
  assert.equal((await call('POST', '/api/places/dt-dihua/reports', { body: { kind: 'open' } })).status, 401);
  const r = await call('POST', '/api/places/st-raohe-pepper/reports', { token: T.amy, body: { kind: 'queue_long' } });
  assert.equal(r.status, 200, JSON.stringify(r.data));
  assert.equal(r.data.reports.queue, 'long');
  assert.equal((await call('POST', '/api/places/st-raohe-pepper/reports', { token: T.amy, body: { kind: 'queue_long' } })).status, 429);
  await call('POST', '/api/places/st-raohe-pepper/reports', { token: T.bob, body: { kind: 'cash_only' } });
  await call('POST', '/api/places/st-raohe-pepper/reports', { token: T.bob, body: { kind: 'closure', note: '本週三公休' } });
  const det = await call('GET', '/api/places/st-raohe-pepper', { token: T.amy });
  assert.ok(det.data.place.tags.includes('cash_only'));
  assert.equal(det.data.reports.closureNote.note, '本週三公休');
  const nm = await call('GET', '/api/night-markets/raohe');
  assert.deepEqual(nm.data.hotspots.map((h) => h.id), ['st-raohe-pepper']);
  const add = await call('POST', '/api/places', { token: T.bob, body: { name: '阿嬤的糖葫蘆', marketId: 'raohe', note: '番茄蜜餞' } });
  assert.equal(add.status, 200);
  const nm2 = await call('GET', '/api/night-markets/raohe');
  assert.ok(nm2.data.stalls.some((s) => s.name === '阿嬤的糖葫蘆'));

  await call('POST', '/api/places/xy-taipei101/favorite', { token: T.amy });
  const fav = await call('GET', '/api/favorites', { token: T.amy });
  assert.deepEqual(fav.data.items.map((p) => p.id), ['xy-taipei101']);
  await call('DELETE', '/api/places/xy-taipei101/favorite', { token: T.amy });
  assert.equal((await call('GET', '/api/favorites', { token: T.amy })).data.items.length, 0);

  const from = Date.now() - 1000;
  for (const id of ['wh-longshan', 'wh-red-house', 'xy-taipei101']) {
    const c = await call('POST', '/api/checkins', { token: T.amy, body: { placeId: id } });
    assert.equal(c.status, 200);
  }
  assert.equal((await call('POST', '/api/checkins', { token: T.amy, body: { placeId: 'xy-taipei101' } })).data.duplicate, true);
  const list = await call('GET', '/api/checkins', { token: T.amy });
  assert.equal(list.data.items.length, 3);
  const trip = await call('POST', '/api/trips', { token: T.amy, body: { title: '台北一日', from, to: Date.now() + 1000 } });
  assert.equal(trip.status, 200, JSON.stringify(trip.data));
  const card = await call('GET', `/api/trips/${trip.data.id}/card.svg`);
  assert.equal(card.res.headers.get('content-type').startsWith('image/svg+xml'), true);
  assert.match(card.data, /3 個地點/);
  assert.match(card.data, /龍山寺/);
  const pub = await call('GET', `/api/trips/${trip.data.id}`);
  assert.equal(pub.data.points.length, 3);
});

test('threads: post with place text, reply tree, quote, repost, like, follow, profile', async () => {
  const p = await call('POST', '/api/threads', { token: T.amy, body: { content: '今天去吃小籠包', placeText: '鼎泰豐 信義店' } });
  assert.equal(p.status, 200, JSON.stringify(p.data));
  assert.equal(p.data.thread.place.id, 'da-dintaifung');
  const byAddr = await call('POST', '/api/threads', { token: T.bob, body: { content: '路過', placeText: '台北市中正區中山南路21號' } });
  assert.equal(byAddr.data.thread.place.id, 'zz-cks-hall');
  const unknown = await call('POST', '/api/threads', { token: T.bob, body: { content: '巷口小店', placeText: '不存在的地方 XYZ' } });
  assert.equal(unknown.data.thread.place, null);
  assert.equal(unknown.data.thread.placeText, '不存在的地方 XYZ');
  assert.equal((await call('POST', '/api/threads', { token: T.amy, body: { content: '' } })).status, 400);
  assert.equal((await call('POST', '/api/threads', { body: { content: 'hi' } })).status, 401);

  const root = p.data.thread.id;
  const r1 = await call('POST', '/api/threads', { token: T.bob, body: { content: '排多久？', parentId: root } });
  const r2 = await call('POST', '/api/threads', { token: T.amy, body: { content: '大概 20 分鐘', parentId: r1.data.thread.id } });
  assert.equal(r2.data.thread.rootId, root);
  const view = await call('GET', `/api/threads/${r1.data.thread.id}`, { token: T.bob });
  assert.equal(view.data.ancestors[0].id, root);
  assert.equal(view.data.replies[0].id, r2.data.thread.id);
  const tree = await call('GET', `/api/threads/${root}`);
  assert.equal(tree.data.thread.replyCount, 1);
  assert.equal(tree.data.replies[0].firstReply.id, r2.data.thread.id);

  const q = await call('POST', '/api/threads', { token: T.bob, body: { content: '我也想去', quoteId: root } });
  assert.equal(q.data.thread.quote.id, root);
  const like = await call('POST', `/api/threads/${root}/like`, { token: T.bob });
  assert.deepEqual([like.data.liked, like.data.likeCount], [true, 1]);
  const unlike = await call('POST', `/api/threads/${root}/like`, { token: T.bob });
  assert.equal(unlike.data.likeCount, 0);
  const rp = await call('POST', `/api/threads/${root}/repost`, { token: T.bob });
  assert.equal(rp.data.repostCount, 1);

  const feed = await call('GET', '/api/threads', { token: T.bob });
  const reposted = feed.data.items.find((x) => x.repostedBy);
  assert.equal(reposted.id, root);
  assert.equal(reposted.repostedBy.username, 'bob');
  assert.equal(feed.data.items.some((x) => x.id === r1.data.thread.id), false, 'replies not in feed');

  const emptyFollowing = await call('GET', '/api/threads?feed=following', { token: T.boss });
  assert.equal(emptyFollowing.data.items.length, 0);
  const f = await call('POST', '/api/users/amy_tw/follow', { token: T.boss });
  assert.deepEqual([f.data.following, f.data.followers], [true, 1]);
  const following = await call('GET', '/api/threads?feed=following', { token: T.boss });
  assert.ok(following.data.items.length >= 1 && following.data.items.every((x) => x.author.username === 'amy_tw'));
  const prof = await call('GET', '/api/users/amy_tw?tab=replies', { token: T.boss });
  assert.equal(prof.data.profile.followedByMe, true);
  assert.equal(prof.data.items[0].id, r2.data.thread.id);

  assert.equal((await call('DELETE', `/api/threads/${root}`, { token: T.bob })).status, 403);
  const hide = await call('POST', `/api/admin/threads/${byAddr.data.thread.id}/hide`, { token: T.boss });
  assert.equal(hide.data.ok, true);
  const del = await call('DELETE', `/api/threads/${root}`, { token: T.amy });
  assert.equal(del.data.ok, true);
  // 底下還有別人的回覆：內容清空、留下空殼，回覆還看得到、也不會跑進動態
  const shell = await call('GET', `/api/threads/${root}`);
  assert.deepEqual([shell.status, shell.data.thread.hidden, shell.data.thread.content, shell.data.thread.imageUrl], [200, true, '', null]);
  assert.ok(shell.data.replies.length >= 1);
  assert.ok((await call('GET', '/api/threads')).data.items.every((x) => !x.parentId && x.id !== root));
  const users = await call('GET', '/api/users?q=amy');
  assert.equal(users.data.items[0].username, 'amy_tw');
});

test('image upload', async () => {
  const png = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
  const up = await call('POST', '/api/uploads', { token: T.amy, body: { dataUrl: png } });
  assert.equal(up.status, 200);
  const img = await handleApi(new Request(`https://yotaipei.test/api/uploads/${up.data.id}`), env);
  assert.equal(img.headers.get('content-type'), 'image/png');
});

test('itinerary: rules engine with places, save, list, delete', async () => {
  const g = await call('POST', '/api/itineraries/generate', { token: T.amy, body: { days: 2, companion: 'couple', interests: ['nightmarket', 'view'] } });
  assert.equal(g.status, 200, JSON.stringify(g.data));
  assert.equal(g.data.days.length, 2);
  const ids = g.data.days.flatMap((d) => d.items.map((i) => i.spotId));
  assert.equal(new Set(ids).size, ids.length);
  assert.equal((await call('POST', '/api/itineraries/generate', { body: { days: 1 } })).status, 401);
  const s = await call('POST', '/api/itineraries', { token: T.amy, body: { title: '兩日遊', companion: 'couple', interests: ['nightmarket'], plan: g.data } });
  assert.equal(s.status, 200, JSON.stringify(s.data));
  assert.equal((await call('GET', `/api/itineraries/${s.data.id}`, { token: T.bob })).status, 403);
  assert.equal((await call('GET', '/api/itineraries', { token: T.amy })).data.items.length, 1);
  assert.equal((await call('DELETE', `/api/itineraries/${s.data.id}`, { token: T.amy })).data.ok, true);
});

test('itinerary: NVIDIA Nemotron path, retry without template kwargs, fallback', async () => {
  const spots = await curatedSpots();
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


test('free ads: submit (web) → admin review → live → click', async () => {
  const sub = await call('POST', '/api/ads', { token: T.bob, body: { merchantName: '巷口咖啡', districtId: 'daan', category: 'food', headline: '手沖咖啡第二杯半價', description: '每天早上十點前來店的客人，手沖咖啡第二杯半價。', contactEmail: 'shop@example.com', planDays: 14 } });
  assert.equal(sub.status, 200, JSON.stringify(sub.data));
  assert.equal(sub.data.status, 'pending');
  assert.equal((await call('GET', '/api/ads')).data.items.length, 0);
  assert.equal((await call('GET', '/api/admin/ads', { token: T.bob })).status, 403);
  const pending = await call('GET', '/api/admin/ads', { token: T.boss });
  assert.equal(pending.data.items.length, 1);
  const ok = await call('POST', `/api/admin/ads/${sub.data.id}/review`, { token: T.boss, body: { action: 'approve' } });
  assert.equal(ok.data.status, 'approved');
  const live = await call('GET', '/api/ads?district=daan');
  assert.equal(live.data.items.length, 1);
  const click = await call('POST', `/api/ads/${sub.data.id}/click`);
  assert.equal(click.data.ok, true);
});

test('facilities, sos, shopping, magazine, night markets', async () => {
  const t = await call('GET', '/api/facilities?type=toilet&lat=25.0421&lng=121.5083');
  assert.equal(t.data.items[0].name, '捷運西門站');
  assert.equal(t.data.items[0].info.accessible, 1);
  const fam = await call('GET', '/api/facilities?type=toilet&family=1');
  assert.equal(fam.data.items.length, 1);
  const el = await call('GET', '/api/facilities?type=elevator&lat=25.0421&lng=121.5083');
  assert.equal(el.data.items.length, 1);
  const police = await call('GET', '/api/facilities?type=police&lat=25.0421&lng=121.5083');
  assert.equal(police.data.items[0].district, 'wanhua');
  const locker = await call('GET', '/api/facilities?type=locker');
  assert.equal(locker.data.items.length, 0);
  assert.ok(locker.data.note);
  const hos = await call('GET', '/api/facilities?type=hospital&lat=25.04&lng=121.52');
  assert.equal(hos.data.items[0].id, 'h-ntuh');
  assert.equal((await call('GET', '/api/facilities?type=bad')).status, 400);
  const sos = await call('GET', '/api/sos');
  assert.ok(sos.data.phrases.every((p) => p.zh && p.en && p.ja && p.ko));
  const shop = await call('GET', '/api/shopping');
  assert.ok(shop.data.stores.length >= 2);
  assert.ok(shop.data.souvenirs.length >= 5);
  const mag = await call('GET', '/api/magazine');
  assert.ok(mag.data.items.length >= 6);
  const art = await call('GET', '/api/magazine/dadaocheng');
  assert.equal(art.data.places[0].id, 'dt-dihua');
  const nm = await call('GET', '/api/night-markets?lat=25.05&lng=121.578');
  assert.equal(nm.data.items[0].id, 'raohe');
});

test('transit: lines, station board, flight, youbike near, departure plan, crowd', async () => {
  const lines = await call('GET', '/api/transit/lines');
  const bl = lines.data.lines.find((l) => l.id === 'BL');
  assert.deepEqual(bl.stations.map((s) => s.nameZh), ['西門', '台北車站']);
  const st = await call('GET', '/api/transit/station?name=' + encodeURIComponent('台北車站'));
  assert.equal(st.data.board[0].etaMin, 2);
  const fl = await call('GET', '/api/transit/flight?no=CI100');
  assert.equal(fl.data.flight.terminal, '2');
  const yb = await call('GET', '/api/transit/youbike?lat=25.026&lng=121.5436');
  assert.equal(yb.data.items[0].id, '500101001');
  const dep = await call('POST', '/api/departure', { body: { flight: 'CI100', lat: 25.0421, lng: 121.5083 } });
  assert.equal(dep.status, 200, JSON.stringify(dep.data));
  assert.equal(dep.data.airport, 'TPE');
  assert.match(dep.data.steps[1].zh, /預辦登機/);
  assert.equal(dep.data.steps.at(-1).time, '15:30');
  const dep2 = await call('POST', '/api/departure', { body: { departTime: '2026-12-22 02:30', airport: 'TPE', intown: true } });
  assert.ok(dep2.data.notes.some((n) => /A1/.test(n.zh)));
  const tsa = await call('POST', '/api/departure', { body: { departTime: '2026-12-21 10:00', airport: 'TSA' } });
  assert.equal(tsa.data.airport, 'TSA');
  assert.equal((await call('POST', '/api/departure', { body: {} })).status, 400);
  const cr = await call('GET', '/api/crowd?lat=25.0421&lng=121.5083');
  assert.equal(cr.data.parking[0].occupancy, 95);
  assert.ok(cr.data.tips.some((x) => x.action === 'crowd'));
});

test('delete account removes the account and its data', async () => {
  const r = await call('POST', '/api/auth/register', { body: { email: 'gone@example.com', username: 'gone', password: 'password-9' } });
  const tok = r.data.token;
  await call('POST', '/api/threads', { token: tok, body: { content: '再見台北' } });
  await call('POST', '/api/checkins', { token: tok, body: { placeId: 'dt-dihua' } });
  assert.equal((await call('POST', '/api/me/delete', { token: tok, body: { password: 'nope-nope' } })).status, 401);
  const del = await call('POST', '/api/me/delete', { token: tok, body: { password: 'password-9' } });
  assert.equal(del.data.ok, true);
  assert.equal((await call('GET', '/api/me', { token: tok })).status, 401);
  const db = createDb(env);
  assert.equal((await db.first("SELECT COUNT(*) AS n FROM accounts WHERE username = 'gone'")).n, 0);
  assert.equal((await db.first("SELECT COUNT(*) AS n FROM threads WHERE content = '再見台北'")).n, 0);
  const again = await call('POST', '/api/auth/register', { body: { email: 'gone@example.com', username: 'gone', password: 'password-9' } });
  assert.equal(again.status, 200, 'email can be reused after deletion');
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

// ---- v3：官方帳號、管理後台、通知與 Web Push ----
import { encryptPayload, b64urlEncode, b64urlDecode } from '../src/push.js';

async function decryptPayload(body, uaKeys, authSecret) {
  const te = new TextEncoder();
  const salt = body.slice(0, 16);
  const idlen = body[20];
  const asPublic = body.slice(21, 21 + idlen);
  const ct = body.slice(21 + idlen);
  const uaPublic = new Uint8Array(await crypto.subtle.exportKey('raw', uaKeys.publicKey));
  const asKey = await crypto.subtle.importKey('raw', asPublic, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  const shared = new Uint8Array(await crypto.subtle.deriveBits({ name: 'ECDH', public: asKey }, uaKeys.privateKey, 256));
  const hk = async (s, ikm, info, n) => new Uint8Array(await crypto.subtle.deriveBits({ name: 'HKDF', hash: 'SHA-256', salt: s, info }, await crypto.subtle.importKey('raw', ikm, 'HKDF', false, ['deriveBits']), n * 8));
  const info = new Uint8Array([...te.encode('WebPush: info\0'), ...uaPublic, ...asPublic]);
  const ikm = await hk(authSecret, shared, info, 32);
  const cek = await hk(salt, ikm, te.encode('Content-Encoding: aes128gcm\0'), 16);
  const nonce = await hk(salt, ikm, te.encode('Content-Encoding: nonce\0'), 12);
  const key = await crypto.subtle.importKey('raw', cek, 'AES-GCM', false, ['decrypt']);
  const plain = new Uint8Array(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: nonce }, key, ct));
  assert.equal(plain[plain.length - 1], 2);
  return new TextDecoder().decode(plain.slice(0, -1));
}

test('web push: aes128gcm payload decrypts with the subscriber keys', async () => {
  const ua = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
  const auth = crypto.getRandomValues(new Uint8Array(16));
  const p256dh = b64urlEncode(await crypto.subtle.exportKey('raw', ua.publicKey));
  const body = await encryptPayload(p256dh, b64urlEncode(auth), JSON.stringify({ title: '遊台北', body: '下雨了' }));
  assert.equal(JSON.parse(await decryptPayload(body, ua, auth)).body, '下雨了');
  assert.equal(b64urlDecode(b64urlEncode(auth)).length, 16);
});

test('official account @yo.taipei, notifications, push, reports, admin tools, support', async () => {
  env.OFFICIAL_EMAILS = 'official@example.com';
  // 保留名稱：別人不能註冊官方或相似名稱
  for (const u of ['yo.taipei', 'yo_taipei', 'YoTaipei', 'real.yotaipei']) {
    const r = await call('POST', '/api/auth/register', { body: { email: `x${u.length}${u[0]}@example.com`, username: u, password: 'password-9' } });
    assert.equal(r.status, 400, u);
  }
  const off = await call('POST', '/api/auth/register', { body: { email: 'official@example.com', username: 'yo.taipei', password: 'password-official' } });
  assert.equal(off.status, 200, JSON.stringify(off.data));
  assert.equal(off.data.account.verified, true);
  assert.equal(off.data.account.isAdmin, true);
  const O = off.data.token;

  const u1 = (await call('POST', '/api/auth/register', { body: { email: 'cat@example.com', username: 'cat_lover', password: 'password-c' } })).data.token;
  const u2 = (await call('POST', '/api/auth/register', { body: { email: 'dog@example.com', username: 'dog_lover', password: 'password-d' } })).data.token;

  // 推播訂閱（擷取送出的請求）
  const sent = [];
  env.__fetch = async (url, init) => { sent.push({ url, init }); return new Response(null, { status: 201 }); };
  const key = await call('GET', '/api/push/key');
  assert.equal(b64urlDecode(key.data.publicKey).length, 65);
  const ua = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
  const auth = crypto.getRandomValues(new Uint8Array(16));
  const sub = await call('POST', '/api/push/subscribe', { token: u1, body: { endpoint: 'https://push.example.com/abc', keys: { p256dh: b64urlEncode(await crypto.subtle.exportKey('raw', ua.publicKey)), auth: b64urlEncode(auth) }, lang: 'zh' } });
  assert.equal(sub.status, 200, JSON.stringify(sub.data));

  // 官方發文 → 作者有藍勾勾
  const post = await call('POST', '/api/threads', { token: O, body: { content: '歡迎來到遊台北' } });
  assert.equal(post.data.thread.author.verified, true);
  const mine = await call('POST', '/api/threads', { token: u1, body: { content: '今天的牛肉麵超好吃' } });
  const tid = mine.data.thread.id;

  // 回覆、按讚、追蹤 → 通知＋推播
  await call('POST', '/api/threads', { token: u2, body: { content: '哪一家？', parentId: tid } });
  await call('POST', `/api/threads/${tid}/like`, { token: u2 });
  await call('POST', '/api/users/cat_lover/follow', { token: u2 });
  const notes = await call('GET', '/api/notifications', { token: u1 });
  assert.deepEqual(notes.data.items.map((n) => n.kind).sort(), ['follow', 'like', 'reply']);
  assert.equal(notes.data.unread, 3);
  assert.equal(notes.data.items[0].actor.username, 'dog_lover');
  assert.equal(sent.length, 3);
  assert.equal(sent[0].init.headers['Content-Encoding'], 'aes128gcm');
  assert.match(sent[0].init.headers.Authorization, /^vapid t=.+, k=/);
  const payload = JSON.parse(await decryptPayload(new Uint8Array(sent[0].init.body), ua, auth));
  assert.equal(payload.title, '@dog_lover');
  await call('POST', '/api/notifications/read', { token: u1 });
  assert.equal((await call('GET', '/api/notifications', { token: u1 })).data.unread, 0);

  // 檢舉 → 一般會員不能進後台 → 官方隱藏
  const bad = await call('POST', '/api/threads', { token: u2, body: { content: '加我賴買便宜貨' } });
  assert.equal((await call('POST', `/api/threads/${bad.data.thread.id}/report`, { token: u1, body: { reason: 'spam' } })).status, 200);
  assert.equal((await call('GET', '/api/admin/threads', { token: u1 })).status, 403);
  const reported = await call('GET', '/api/admin/threads?filter=reported', { token: O });
  assert.equal(reported.data.items.length, 1);
  assert.deepEqual(reported.data.items[0].reasons, ['spam']);
  assert.equal((await call('POST', `/api/admin/threads/${bad.data.thread.id}`, { token: O, body: { action: 'hide' } })).status, 200);
  assert.equal((await call('GET', '/api/admin/threads?filter=reported', { token: O })).data.items.length, 0);
  assert.equal((await call('GET', `/api/threads/${bad.data.thread.id}`, { token: u1 })).data.thread.hidden, true);
  // 官方可以刪除任何串文
  assert.equal((await call('DELETE', `/api/threads/${bad.data.thread.id}`, { token: O })).status, 200);

  // 會員管理：藍勾勾、停權
  const users = await call('GET', '/api/admin/users?q=dog', { token: O });
  const dog = users.data.items[0];
  assert.equal((await call('POST', `/api/admin/users/${dog.id}`, { token: O, body: { verified: true } })).status, 200);
  assert.equal((await call('GET', '/api/users/dog_lover')).data.profile.verified, true);
  assert.equal((await call('POST', `/api/admin/users/${dog.id}`, { token: O, body: { banned: true } })).status, 200);
  assert.equal((await call('GET', '/api/me', { token: u2 })).status, 401);
  assert.equal((await call('POST', '/api/auth/login', { body: { login: 'dog_lover', password: 'password-d' } })).status, 403);
  assert.equal((await call('GET', '/api/users/dog_lover')).status, 404);
  const officialRow = (await call('GET', '/api/admin/users?q=yo.taipei', { token: O })).data.items[0];
  assert.equal((await call('POST', `/api/admin/users/${officialRow.id}`, { token: T.boss, body: { banned: true } })).status, 403);
  assert.equal((await call('POST', `/api/admin/users/${dog.id}`, { token: O, body: { banned: false } })).status, 200);

  // 公告推播
  sent.length = 0;
  const bc = await call('POST', '/api/admin/broadcast', { token: O, body: { zhTitle: '豪雨特報', zhBody: '午後雷陣雨，記得帶傘', url: '/rain' } });
  assert.equal(bc.data.devices, 1);
  assert.equal(sent.length, 1);
  const bcNotes = await call('GET', '/api/notifications', { token: u1 });
  assert.equal(bcNotes.data.items[0].kind, 'broadcast');
  // 長公告要完整保留，太長要說明，發出後可以修改
  const long = '新年快樂🎊'.repeat(100);
  assert.equal((await call('POST', '/api/admin/broadcast', { token: O, body: { zhTitle: '長公告', zhBody: long } })).status, 200);
  const notice = (await call('GET', '/api/admin/broadcasts', { token: O })).data.items.find((x) => x.zhTitle === '長公告');
  assert.equal(notice.zhBody, long);
  assert.equal((await call('POST', '/api/admin/broadcast', { token: O, body: { zhTitle: 'x', zhBody: '字'.repeat(2001) } })).status, 400);
  assert.equal((await call('POST', `/api/admin/broadcasts/${notice.id}`, { token: O, body: { zhTitle: '長公告', zhBody: '改好了' } })).status, 200);
  assert.equal((await call('GET', '/api/admin/broadcasts', { token: O })).data.items.find((x) => x.id === notice.id).zhBody, '改好了');
  assert.equal((await call('POST', '/api/admin/broadcasts/123', { token: O, body: { zhTitle: 'a', zhBody: 'b' } })).status, 404);
  assert.equal((await call('GET', '/api/admin/broadcasts', {})).status, 403);
  assert.equal(bcNotes.data.items[0].titleZh, '豪雨特報');

  // 客服
  const tk = await call('POST', '/api/support', { token: u1, body: { topic: 'bug', message: '地圖打不開，按了沒反應' } });
  assert.equal(tk.status, 200, JSON.stringify(tk.data));
  assert.equal((await call('POST', '/api/support', { body: { email: 'nobody', message: 'hello there' } })).status, 400);
  const open = await call('GET', '/api/admin/support', { token: O });
  assert.equal(open.data.items.length, 1);
  await call('POST', `/api/admin/support/${tk.data.id}`, { token: O, body: { reply: '已修正，請更新 App' } });
  assert.equal((await call('GET', '/api/support/mine', { token: u1 })).data.items[0].status, 'closed');
  const ov = await call('GET', '/api/admin/overview', { token: O });
  assert.ok(ov.data.accounts >= 3);
  delete env.__fetch;
});

import { seoFor, injectSeo, sitemap, robots } from '../src/seo.js';
import { buildGuides } from '../src/guide-pages.js';

test('seo: per-url titles, place structured data, sitemap, robots', async () => {
  const db = createDb(env);
  const place = await db.first("SELECT id, name FROM places WHERE source = 'curated' LIMIT 1");
  const s = await seoFor(`/place/${place.id}`, '', db);
  assert.match(s.title, new RegExp(place.name));
  assert.equal(s.jsonLd.name, place.name);
  const html = injectSeo('<html><head><title>x</title><meta name="description" content="old"></head><body><div id="boot"></div></body></html>', s, new URL(`https://yotp.huhm.cc/place/${place.id}`));
  assert.match(html, /<link rel="canonical" href="https:\/\/yotp\.huhm\.cc\/place\//);
  assert.match(html, /application\/ld\+json/);
  assert.equal((html.match(/<title>/g) || []).length, 1);
  assert.match(html, /<main id="seo"/);
  assert.equal((await seoFor('/place/nope', '', db)).status, 404);
  // 附近商店（shops 表）的分享連結也要有店名
  await db.all("INSERT OR REPLACE INTO shops (id, source, name, category, grp, address, lat, lng, created_at, updated_at) VALUES ('shop-seo1','osm','測試豆花','restaurant','food','新北市板橋區文化路一段1號',25.01,121.46,1,1)", []);
  const shop = await seoFor('/place/shop-seo1', '', db);
  assert.match(shop.title, /測試豆花｜板橋區/);
  assert.equal(shop.jsonLd.address.addressRegion, '新北市');
  assert.match((await seoFor('/toilet', '', db)).title, /公廁/);
  assert.match((await seoFor('/places', '?theme=cafes', db)).title, /咖啡/);
  assert.match((await seoFor('/night-markets/shilin', '', db)).title, /士林夜市/);
  // 指南頁與給未登入者看的網頁
  for (let i = 0; i < 8; i++) await db.all("INSERT OR REPLACE INTO shops (id, source, name, category, grp, address, hours, lat, lng, created_at, updated_at) VALUES (?,'osm',?,'cafe','food','臺北市大安區永康街1號','Mo-Fr 10:00-18:00',25.0321,121.5296,1,1)", [`shop-g${i}`, `指南咖啡${i}`]);
  for (let i = 0; i < 8; i++) await db.all("INSERT OR REPLACE INTO shops (id, source, name, name_en, category, grp, address, hours, lat, lng, created_at, updated_at) VALUES (?,'osm',?,?,'cafe','food','臺北市大安區永康街2號','Mo-Fr 10:00-18:00',25.0321,121.5296,1,1)", [`shop-e${i}`, `英文咖啡${i}`, `Yong Cafe ${i}`]);
  await buildGuides(db, env);
  const g = await seoFor('/guide/yongkang/cafe', '', db);
  assert.equal(g.status, 200); assert.match(g.title, /永康街咖啡廳/); assert.match(g.html, /指南咖啡3/); assert.match(g.html, /週一至週五 10:00–18:00、週六至週日 休息/);
  assert.equal((await seoFor('/guide/nowhere', '', db)).status, 404);
  assert.match((await seoFor('/guide', '', db)).html, /\/guide\/yongkang/);
  assert.match((await seoFor('/places', '?theme=museums', db)).html, /href="\/place\//);
  assert.equal((await seoFor('/places', '?q=abc&f=open', db)).noindex, true);
  const shell = '<html lang="x"><head><title>x</title><script type="application/javascript" src="composeApp.js"></script></head><body><div id="boot"></div></body></html>';
  const at = (p) => injectSeo(shell, g, new URL('https://yotp.huhm.cc' + p));
  assert.match(at('/place/x'), /class="read"/); assert.match(at('/place/x'), /session_token/);
  assert.doesNotMatch(at('/guide/yongkang/cafe'), /composeApp\.js/);
  assert.match(at('/signup'), /src="composeApp\.js"><\/script>/); assert.doesNotMatch(at('/signup'), /class="read"/);
  // 英文頁
  const e = await seoFor('/en/guide/yongkang/cafe', '', db, env);
  assert.equal(e.title, 'Cafes in Yongkang Street, Taipei | YoTaipei'); assert.match(e.html, /Yong Cafe 3/); assert.match(e.html, /Mon–Fri 10:00–18:00; Sat–Sun closed/);
  assert.doesNotMatch(e.html, /指南咖啡/); assert.equal(e.alt, '/guide/yongkang/cafe');
  const enHtml = injectSeo(shell, e, new URL('https://yotp.huhm.cc/en/guide/yongkang/cafe'));
  assert.match(enHtml, /<html lang="en" class="read">/); assert.match(enHtml, /hreflang="zh-Hant-TW" href="https:\/\/yotp\.huhm\.cc\/guide\/yongkang\/cafe"/); assert.doesNotMatch(enHtml, /composeApp\.js/);
  assert.equal((await seoFor('/guide/yongkang/cafe', '', db, env)).alt, '/en/guide/yongkang/cafe');
  for (const p of ['/en', '/en/guide', '/en/routes', '/en/routes/first-night', '/en/routes/rainy-day', '/en/routes/old-taipei', '/en/night-markets', '/en/stories', '/en/stories/beitou', '/en/help-card', '/en/place/shop-e1', `/en/place/${place.id}`]) assert.equal((await seoFor(p, '', db, env)).status, 200, p);
  for (const p of ['/en/nope', '/en/place/nope', '/en/routes/nope', '/en/guide/nowhere']) assert.equal((await seoFor(p, '', db, env)).status, 404, p);
  const home = await seoFor('/', '', db, env);
  const root = new URL('https://yotp.huhm.cc/');
  assert.doesNotMatch(injectSeo(shell, home, root), /replace\('\/en'\)/);
  assert.match(injectSeo(shell, { ...home, toEnglish: true }, root), /replace\('\/en'\)/);
  const map = await sitemap(db);
  assert.match(map, /\/en\/guide\/yongkang\/cafe/);
  assert.match(map, /guide\/yongkang\/cafe/);
  assert.match(map, /<loc>https:\/\/yotp\.huhm\.cc\/toilet<\/loc>/);
  assert.ok((map.match(/<url>/g) || []).length > 500);
  assert.match(robots(), /Sitemap: https:\/\/yotp\.huhm\.cc\/sitemap\.xml/);
});

test('security: turnstile, forgot/reset password via mail, email verification, client error log', async () => {
  const mails = [];
  env.RESEND_API_KEY = 're_test';
  env.TURNSTILE_SECRET = 'ts_test';
  env.__fetch = async (u, init) => {
    if (String(u).includes('turnstile')) return Response.json({ success: init.body.get('response') === 'good' });
    if (String(u).includes('resend.com')) { mails.push(JSON.parse(init.body)); return Response.json({ id: 'm1' }); }
    return new Response('x', { status: 404 });
  };
  const bad = await call('POST', '/api/auth/register', { headers: { ip: '5.5.5.5' }, body: { email: 'bot@example.com', username: 'bot_one', password: 'password-1' } });
  assert.equal(bad.status, 400);
  const fail = await call('POST', '/api/auth/register', { headers: { ip: '5.5.5.5' }, body: { email: 'bot@example.com', username: 'bot_one', password: 'password-1', turnstile: 'nope' } });
  assert.equal(fail.status, 400);
  const ok = await call('POST', '/api/auth/register', { headers: { ip: '5.5.5.5' }, body: { email: 'mail@example.com', username: 'mail_user', password: 'password-1', turnstile: 'good' } });
  assert.equal(ok.status, 200, JSON.stringify(ok.data));
  assert.equal(ok.data.account.emailVerified, false);
  await new Promise((r) => setTimeout(r, 50));
  const verifyMail = mails.find((m) => m.subject.includes('確認'));
  assert.ok(verifyMail);
  const vtoken = verifyMail.text.match(/token=([0-9a-f]{64})/)[1];
  assert.equal((await call('POST', '/api/auth/verify-email', { body: { token: vtoken } })).status, 200);
  assert.equal((await call('GET', '/api/me', { token: ok.data.token })).data.account.emailVerified, true);
  assert.equal((await call('POST', '/api/auth/verify-email', { body: { token: vtoken } })).status, 400);

  const f = await call('POST', '/api/auth/forgot', { headers: { ip: '7.7.7.7' }, body: { email: 'mail@example.com', turnstile: 'good' } });
  assert.equal(f.data.mail, true);
  const none = await call('POST', '/api/auth/forgot', { headers: { ip: '7.7.7.7' }, body: { email: 'nobody@example.com', turnstile: 'good' } });
  assert.equal(none.data.ok, true);
  const resetMail = mails.find((m) => m.subject.includes('重設'));
  const rtoken = resetMail.text.match(/token=([0-9a-f]{64})/)[1];
  assert.equal((await call('POST', '/api/auth/reset', { body: { token: rtoken, password: 'brand-new-pass' } })).status, 200);
  assert.equal((await call('GET', '/api/me', { token: ok.data.token })).status, 401);
  assert.equal((await call('POST', '/api/auth/login', { body: { login: 'mail_user', password: 'brand-new-pass' } })).status, 200);
  assert.equal((await call('POST', '/api/auth/reset', { body: { token: rtoken, password: 'another-pass-1' } })).status, 400);
  // Android 不帶 token 也能註冊（靠頻率限制）
  const android = await call('POST', '/api/auth/register', { headers: { 'x-client': 'android', ip: '6.6.6.6' }, body: { email: 'and@example.com', username: 'android_user', password: 'password-1' } });
  assert.equal(android.status, 200, JSON.stringify(android.data));
  assert.equal((await call('POST', '/api/log', { body: { platform: 'web', message: 'boom', path: '/x' } })).status, 200);
  delete env.RESEND_API_KEY; delete env.TURNSTILE_SECRET; delete env.__fetch;
});

test('profile: avatar upload is accepted, foreign or fake URLs are rejected, location and website saved', async () => {
  const a = (await call('POST', '/api/auth/register', { headers: { ip: '8.8.8.1' }, body: { email: 'pic@example.com', username: 'pic_user', password: 'password-1' } })).data.token;
  const b = (await call('POST', '/api/auth/register', { headers: { ip: '8.8.8.2' }, body: { email: 'pic2@example.com', username: 'pic_user2', password: 'password-1' } })).data.token;
  const png = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';
  const up = await call('POST', '/api/uploads', { token: a, body: { dataUrl: png } });
  assert.equal(up.status, 200, JSON.stringify(up.data));
  const ok = await call('PUT', '/api/me', { token: a, body: { avatarUrl: up.data.url, location: '大安區', website: 'example.com' } });
  assert.equal(ok.status, 200, JSON.stringify(ok.data));
  assert.equal(ok.data.account.avatarUrl, `/api/uploads/${up.data.id}`);
  assert.equal(ok.data.account.website, 'https://example.com');
  assert.equal((await call('PUT', '/api/me', { token: b, body: { avatarUrl: up.data.url } })).status, 400);
  assert.equal((await call('PUT', '/api/me', { token: a, body: { avatarUrl: 'https://evil.example/x.png' } })).status, 400);
  const prof = await call('GET', '/api/users/pic_user');
  assert.equal(prof.data.profile.avatarUrl, `/api/uploads/${up.data.id}`);
  assert.equal(prof.data.profile.location, '大安區');
  assert.equal((await call('PUT', '/api/me', { token: a, body: { avatarUrl: null } })).data.account.avatarUrl, null);
});
