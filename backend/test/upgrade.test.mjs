// 這一版的修復與新功能：歇業回報、附近商店、打卡、匯入恢復、公車站序、建議修改、裝置管理…
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { startMockTurso } from './mock-turso.mjs';
import { handleApi } from '../src/router.js';
import { createDb } from '../src/turso.js';
import { hoursStatus, isOpenAt, weekTable } from '../src/hours.js';
import { cleanAddress } from '../src/places.js';
import { elementToShop, upsertStatement } from '../src/osm-poi.js';
import { getBusEta, getBusNear, getFirstLast, getYouBike } from '../src/transit.js';

let mock; let env; let db;
const realFetch = globalThis.fetch;
const mails = [];
const resp = (o) => Promise.resolve(new Response(JSON.stringify(o), { status: 200, headers: { 'content-type': 'application/json' } }));
const N = (z, e = '') => ({ Zh_tw: z, En: e });

function fake(input, init = {}) {
  const url = typeof input === 'string' ? input : input.url;
  if (url.startsWith(mock.url)) return realFetch(input, init);
  if (url.includes('/auth/realms')) return resp({ access_token: 't', expires_in: 9999 });
  if (url.includes('api.resend.com')) { mails.push(JSON.parse(init.body)); return resp({ id: '1' }); }
  if (url.includes('/DisplayStopOfRoute/City/Taipei/307x')) return resp([{ RouteName: N('307'), Direction: 0, Stops: [{ StopUID: 'A', StopSequence: 1, StopName: N('撫遠街') }, { StopUID: 'B', StopSequence: 2, StopName: N('捷運西門站') }, { StopUID: 'C', StopSequence: 3, StopName: N('板橋') }] }]);
  if (url.includes('/EstimatedTimeOfArrival/City/Taipei/307')) return resp([
    { StopUID: 'C', StopName: N('板橋'), RouteName: N('307'), Direction: 0, EstimateTime: 900, StopStatus: 0 },
    { StopUID: 'B', StopName: N('捷運西門站'), RouteName: N('307'), Direction: 0, EstimateTime: 500, StopStatus: 0 },
    { StopUID: 'B', StopName: N('捷運西門站'), RouteName: N('307'), Direction: 0, EstimateTime: 120, StopStatus: 0 },
    { StopUID: 'A', StopName: N('撫遠街'), RouteName: N('307'), Direction: 0, EstimateTime: null, StopStatus: 1 },
    { StopUID: 'Z', StopName: N('別條'), RouteName: N('307區'), Direction: 0, EstimateTime: 10, StopStatus: 0 }]);
  if (url.includes('/EstimatedTimeOfArrival/City/Taipei/')) return resp(url.includes('/30') ? [{ RouteName: N('307'), StopName: N('x') }, { RouteName: N('304') }] : []);
  if (url.includes('/EstimatedTimeOfArrival/City/NewTaipei/')) return resp(decodeURIComponent(url).includes('/橘1?') ? [{ StopUID: 'N1', StopName: N('板橋公車站'), RouteName: N('橘1'), Direction: 1, EstimateTime: 60, StopStatus: 0 }] : []);
  if (url.includes('/DisplayStopOfRoute/')) return resp([]);
  if (url.includes('/advanced/v2/Bus/EstimatedTimeOfArrival/NearBy')) return resp([{ StopUID: 'B', RouteName: N('307'), Direction: 0, EstimateTime: 60, StopStatus: 0 }, { StopUID: 'E', RouteName: N('307'), Direction: 1, EstimateTime: null, StopStatus: 3 }]);
  if (url.includes('youbike_immediate')) return resp([{ sno: '1', sna: 'YouBike2.0_西門', sarea: '萬華區', ar: '成都路', latitude: 25.042, longitude: 121.508, sbi: 3, bemp: 4 }]);
  if (url.includes('data.ntpc.gov.tw')) return resp([{ sno: '500201001', sna: 'YouBike2.0_板橋車站', sarea: '板橋區', ar: '縣民大道', tot_quantity: '40', sbi_quantity: '7', bemp: '33', lat: '25.0140', lng: '121.4630', act: '1' }]);
  if (url.includes('/FirstLastTimetable/TRTC')) return resp([{ LineID: 'BL', StationName: N('西門'), TripHeadSign: '往頂埔', FirstTrainTime: '06:03', LastTrainTime: '00:30', ServiceDay: { Monday: 1, Tuesday: 1, Wednesday: 1, Thursday: 1, Friday: 1, Saturday: 1, Sunday: 1 } }]);
  return Promise.resolve(new Response('{}', { status: 500 }));
}

async function call(method, path, { body, token, ip = '9.9.9.9', headers = {} } = {}) {
  const h = { 'content-type': 'application/json', 'cf-connecting-ip': ip, ...headers };
  if (token) h.authorization = `Bearer ${token}`;
  const pending = [];
  const r = await handleApi(new Request(`https://yo.test${path}`, { method, headers: h, body: body ? JSON.stringify(body) : undefined }), env, { waitUntil: (p) => pending.push(p) });
  await Promise.allSettled(pending);
  return { status: r.status, data: await r.json() };
}
const T = {};
const shop = (id, over = {}) => ({ type: 'node', id, lat: 25.0420, lon: 121.5080, tags: { name: `測試店${id}`, shop: 'convenience' }, ...over });

before(async () => {
  mock = await startMockTurso();
  env = { NO_IP_LIMIT: '1', TURSO_DATABASE_URL: mock.url, TURSO_AUTH_TOKEN: 'x', ADMIN_EMAILS: 'boss@x.tw', TDX_CLIENT_ID: 'a', TDX_CLIENT_SECRET: 'b', RESEND_API_KEY: 'k', MAIL_FROM: 'a@b.tw' };
  globalThis.fetch = fake;
  db = createDb(env);
  for (const u of ['boss', 'ann', 'ben', 'cat']) T[u] = (await call('POST', '/api/auth/register', { body: { email: `${u}@x.tw`, username: `${u}_x`, password: 'password-1' }, headers: { 'user-agent': 'Mozilla/5.0 (Windows NT 10.0) Chrome/140.0 Safari/537.36' } })).data.token;
  await db.many([1, 2, 3, 4, 5].map((i) => upsertStatement(elementToShop(shop(i), 1000))));
});
after(async () => { globalThis.fetch = realFetch; await mock.close(); });

test('hours: PH, weekday lists, overrides, Chinese closing days', () => {
  const tue = Date.parse('2026-12-22T12:00:00+08:00');
  assert.equal(isOpenAt('Mo-Su 10:00-22:00; PH closed', tue), true);
  assert.equal(isOpenAt('We-Mo 11:30-21:00', tue), false);
  assert.equal(isOpenAt('Mo-Su 10:00-22:00; Tu 14:00-18:00', tue), false);
  assert.equal(isOpenAt('Tu,Th,Fr 11:30-21:00; We,Sa 08:30-17:00', tue), true);
  assert.equal(isOpenAt('10:00–18:00（週一全天休館）', tue - 86400_000), false);
  assert.deepEqual(weekTable('09:30–17:30（週六至 20:30，週一休）')[5], '09:30–20:30');
  assert.deepEqual(hoursStatus('Mo-Su 11:00-13:00', tue), { open: true, until: '13:00', soon: true, nextDay: null, nextTime: null });
  assert.deepEqual([hoursStatus('We-Mo 11:30-21:00', tue).nextDay, hoursStatus('We-Mo 11:30-21:00', tue).nextTime], [1, '11:30']);
});

test('address cleaning keeps names that start with digits', () => {
  assert.equal(cleanAddress('101大樓'), '101大樓');
  assert.equal(cleanAddress('106臺北市大安區復興南路一段1號'), '臺北市大安區復興南路一段1號');
});

test('admin "gone" report hides the shop at once; members need two', async () => {
  const one = await call('POST', '/api/places/shop-n1/reports', { token: T.ann, body: { kind: 'gone' } });
  assert.notEqual(one.data.closed, true);
  const admin = await call('POST', '/api/places/shop-n2/reports', { token: T.boss, body: { kind: 'gone' } });
  assert.equal(admin.data.closed, true);
  const near = await call('GET', '/api/shops/nearby?lat=25.042&lng=121.508&radius=200&grp=shop&limit=300');
  const ids = near.data.items.map((x) => x.id);
  assert.ok(ids.includes('shop-n1') && !ids.includes('shop-n2'));
});

test('import: OSM-closed shops reopen when they reappear, admin-closed ones stay closed, approved edits are kept', async () => {
  await db.execute("UPDATE shops SET closed = 1, closed_by = 'osm' WHERE id = 'shop-n3'");
  await call('POST', '/api/places/shop-n4/edits', { token: T.boss, body: { field: 'address', value: '臺北市萬華區成都路1號' } });
  const other = shop(4); other.tags['addr:street'] = '錯的路'; other.tags['addr:housenumber'] = '9';
  await db.many([elementToShop(shop(3), 2000), elementToShop(shop(2), 2000), elementToShop(other, 2000)].map(upsertStatement));
  const row = async (id) => db.first('SELECT closed, closed_by, address FROM shops WHERE id = ?', [id]);
  assert.deepEqual([(await row('shop-n3')).closed, (await row('shop-n3')).closed_by], [0, null]);
  assert.equal((await row('shop-n2')).closed, 1);
  assert.equal((await row('shop-n4')).address, '臺北市萬華區成都路1號');
});

test('member suggestions wait for review, then apply', async () => {
  const e = await call('POST', '/api/places/shop-n5/edits', { token: T.ann, body: { field: 'hours', value: 'Mo-Su 08:00-20:00' } });
  assert.equal(e.data.applied, false);
  assert.equal((await call('GET', '/api/admin/edits', { token: T.ann })).status, 403);
  const list = await call('GET', '/api/admin/edits', { token: T.boss });
  assert.equal(list.data.items[0].placeName, '測試店5');
  await call('POST', `/api/admin/edits/${list.data.items[0].id}`, { token: T.boss, body: { action: 'approve' } });
  const p = await call('GET', '/api/places/shop-n5');
  assert.equal(p.data.place.week[0], '08:00–20:00');
  assert.equal((await call('POST', '/api/places/shop-n5/edits', { token: T.ann, body: { field: 'closed', value: '1' } })).status, 400);
});

test('check-in works for any shop and for New Taipei', async () => {
  const a = await call('POST', '/api/checkins', { token: T.ann, body: { placeId: 'shop-n1' } });
  assert.equal(a.status, 200, JSON.stringify(a.data));
  assert.equal((await call('POST', '/api/checkins', { token: T.ann, body: { label: '淡水老街', lat: 25.17, lng: 121.44 } })).status, 200);
  assert.equal((await call('POST', '/api/checkins', { token: T.ann, body: { label: '高雄', lat: 22.6, lng: 120.3 } })).status, 400);
});

test('nearby: covered areas are never "collecting"; empty regions are queued', async () => {
  const quiet = await call('GET', '/api/shops/nearby?lat=25.050&lng=121.520&radius=100');
  assert.equal(quiet.data.pending, false);
  assert.equal((await db.first('SELECT COUNT(*) AS n FROM shop_cells')).n, 0);
  const far = await call('GET', '/api/shops/nearby?lat=23.5&lng=120.5&radius=300');
  assert.equal(far.data.pending, true);
});

test('map clusters: counts and single shops', async () => {
  await db.execute(...Object.values(upsertStatement(elementToShop(shop(9, { lat: 25.06, lon: 121.55 }), 1000))));
  const c = await call('GET', '/api/shops/clusters?s=25.0&w=121.45&n=25.1&e=121.6&zoom=13');
  assert.equal(c.status, 200);
  assert.ok(c.data.items.some((x) => x.id === 'shop-n9' && x.count === 1));
  assert.equal(c.data.total, c.data.items.reduce((a, x) => a + x.count, 0));
  assert.equal((await call('GET', '/api/shops/clusters?s=20&w=120&n=26&e=122&zoom=8')).status, 400);
});

test('search paging keeps the same total; wildcards are literal', async () => {
  const q = encodeURIComponent('測試店');
  const p1 = await call('GET', `/api/places?q=${q}&limit=2`);
  const p2 = await call('GET', `/api/places?q=${q}&limit=2&offset=2`);
  assert.equal(p1.data.total, p2.data.total);
  assert.ok(p2.data.items.length === 2 && !p1.data.items.some((x) => p2.data.items.some((y) => y.id === x.id)));
  assert.equal((await call('GET', '/api/users?q=%25')).data.items.length, 0);
});

test('threads: tag any shop by id, only own uploads as images', async () => {
  const t = await call('POST', '/api/threads', { token: T.ben, body: { content: '買咖啡', placeId: 'shop-n1', placeText: '隨便' } });
  assert.equal(t.data.thread.place.id, 'shop-n1');
  assert.equal((await call('POST', '/api/threads', { token: T.ben, body: { content: 'x', imageUrl: 'https://evil.example/t.gif' } })).status, 400);
  const s = await call('GET', `/api/places/suggest?q=${encodeURIComponent('測試店')}`);
  assert.ok(s.data.items.some((x) => x.id === 'shop-n1'));
});

test('forgot password: at most 3 mails per account per hour, same answer every time', async () => {
  for (let i = 0; i < 5; i++) assert.equal((await call('POST', '/api/auth/forgot', { ip: `8.8.8.${i}`, body: { email: 'cat@x.tw' } })).data.ok, true);
  assert.equal(mails.filter((m) => /重設/.test(m.subject)).length, 3);
});

test('sessions: list devices and sign out the others', async () => {
  await call('POST', '/api/auth/login', { body: { login: 'cat_x', password: 'password-1' }, headers: { 'x-client': 'android' } });
  const l = await call('GET', '/api/me/sessions', { token: T.cat });
  assert.equal(l.data.items.length, 2);
  assert.ok(l.data.items.some((x) => x.current && x.device === 'Chrome · Windows') && l.data.items.some((x) => x.device === 'Android App'));
  await call('DELETE', '/api/me/sessions/others', { token: T.cat });
  assert.equal((await call('GET', '/api/me/sessions', { token: T.cat })).data.items.length, 1);
});

test('favorites keep closed places; deleting an account fixes other people\'s counters', async () => {
  await call('POST', '/api/places/shop-n1/favorite', { token: T.ben });
  await call('POST', '/api/admin/places/shop-n1/closed', { token: T.boss, body: { closed: true } });
  const f = await call('GET', '/api/favorites', { token: T.ben });
  assert.deepEqual(f.data.items.map((x) => [x.id, x.closed]), [['shop-n1', true]]);
  const post = (await call('POST', '/api/threads', { token: T.ann, body: { content: '大家好' } })).data.thread.id;
  await call('POST', `/api/threads/${post}/like`, { token: T.cat });
  await call('POST', `/api/threads/${post}/repost`, { token: T.cat });
  await call('POST', '/api/threads', { token: T.cat, body: { content: '嗨', parentId: post } });
  await call('POST', '/api/me/delete', { token: T.cat, body: { password: 'password-1' } });
  const t = (await call('GET', `/api/threads/${post}`)).data.thread;
  assert.deepEqual([t.likeCount, t.replyCount, t.repostCount], [0, 0, 0]);
});

const stop = (uid, seq, name, lat, lng) => ({ StopUID: uid, StopSequence: seq, StopName: N(name), StopPosition: { PositionLat: lat, PositionLon: lng } });
test('bus: stop order from the database, soonest bus per stop, suggestions, New Taipei, near stops', async () => {
  const { buildBus, saveBus } = await import('../scripts/sync-tdx.mjs');
  await saveBus(db, 'Taipei', buildBus([
    { RouteName: N('307'), Direction: 0, Stops: [stop('A', 1, '撫遠街', 25.06, 121.56), stop('B', 2, '捷運西門站', 25.0425, 121.5075), stop('C', 3, '板橋', 25.01, 121.46)] },
    { RouteName: N('307'), Direction: 0, Stops: [stop('A', 1, '撫遠街', 25.06, 121.56), stop('A2', 2, '區間站', 25.055, 121.55)] },
    { RouteName: N('307'), Direction: 1, Stops: [stop('D', 1, '板橋', 25.01, 121.46), stop('E', 2, '捷運西門站', 25.0423, 121.508), stop('F', 3, '莒光', 25.06, 121.56)] },
    { RouteName: N('304'), Direction: 0, Stops: [stop('G', 1, 'x', 25.1, 121.5)] },
  ]), 1);
  await saveBus(db, 'NewTaipei', buildBus([{ RouteName: N('橘1'), Direction: 1, Stops: [stop('N1', 1, '板橋公車站', 25.014, 121.463)] }]), 1);
  const b = await getBusEta(env, '307', fake);
  assert.deepEqual(b.items.filter((x) => x.direction === 0).map((x) => [x.stopZh, x.etaSec, x.statusZh]), [['撫遠街', null, '尚未發車'], ['區間站', null, '無資料'], ['捷運西門站', 120, ''], ['板橋', 900, '']]);
  assert.deepEqual(b.headsigns.map((x) => x.zh), ['板橋', '莒光']);
  assert.deepEqual((await getBusEta(env, '30', fake)).similar, ['304', '307']);
  const n = await getBusEta(env, '橘1', fake);
  assert.deepEqual([n.cityZh, n.items[0].stopZh, n.items[0].etaSec], ['新北市', '板橋公車站', 60]);
  const near = await getBusNear(env, 25.0424, 121.5078, fake);
  assert.deepEqual(near.stops.map((x) => x.name), ['捷運西門站']);
  assert.deepEqual(near.stops[0].routes.map((r) => [r.route, r.toZh, r.etaSec, r.statusZh]), [['307', '板橋', 60, ''], ['307', '莒光', null, '末班車已過']]);
});

test('transit keeps the last good data when TDX says "too many requests"', async () => {
  const { live, tdxGet } = await import('../src/transit.js');
  let n = 0;
  const f = async () => { n++; if (n > 1) throw new Error('429'); return [1]; };
  const a = await live('t1', 0, 600, f);
  const b = await live('t1', 0, 600, f);
  assert.deepEqual([a.failed, b.failed, b.val, b.at === a.at], [undefined, true, [1], true]);
  await assert.rejects(live('t2', 0, 600, async () => { throw new Error('x'); }));
  let calls = 0;
  const limited = (u) => (String(u).includes('/auth/') ? resp({ access_token: 't', expires_in: 9999 }) : (calls++, Promise.resolve(new Response('{}', { status: 429 }))));
  await assert.rejects(tdxGet(env, '/x', limited), (e) => e.status === 503 && e.code === 'tdx_busy');
  await assert.rejects(tdxGet(env, '/x', limited), (e) => e.code === 'tdx_busy');
  assert.equal(calls, 1, 'does not keep hammering');
});

test('youbike covers New Taipei; first and last trains', async () => {
  const y = await getYouBike(env, { lat: 25.0136, lng: 121.4625 }, fake);
  assert.deepEqual([y.items[0].nameZh, y.items[0].rent, y.items[0].addressZh], ['板橋車站', 7, '新北市板橋區縣民大道']);
  const at = y.updatedAt; await new Promise((r) => setTimeout(r, 15));
  assert.equal((await getYouBike(env, {}, fake)).updatedAt, at);
  await db.execute('INSERT INTO tdx_static (key, json, updated_at) VALUES (?, ?, 1)', ['trtc-firstlast', JSON.stringify([{ s: '西門', line: 'BL', toZh: '往頂埔', toEn: '', first: '06:03', last: '00:30', days: '1111111' }])]);
  assert.deepEqual((await getFirstLast(env, '西門', fake)).items, [{ line: 'BL', toZh: '頂埔', toEn: '', first: '06:03', last: '00:30' }]);
});

test('house numbers: projection, columns, road matching', async () => {
  const { toTm2, columns, addressOf, roadKey, splitCsv } = await import('../scripts/house-numbers.mjs');
  const [x, y] = toTm2(25.0339, 121.5645); // 台北 101：TWD97 約 (306963, 2769623)
  assert.ok(Math.abs(x - 306963) < 40 && Math.abs(y - 2769623) < 40, `${x},${y}`);
  const c = columns('省市縣市代碼,鄉鎮市區代碼,村里,鄰,街路段,地區,巷,弄,號,橫座標,縱座標'.split(','));
  assert.deepEqual(addressOf(splitCsv('63000,63000030,仁慈里,001,忠孝東路４段,,２１６巷,,１２號,304000,2770000'), c, '臺北市'), { city: '臺北市', dist: '大安區', road: '忠孝東路四段', tail: '216巷12號' });
  assert.equal(addressOf('63000,63000120,x,1,中山路,,,,30之10號二樓,1,1'.split(','), c, '臺北市').tail, '30之10號');
  const n = columns('countycode,areacode,village,neighbor,street、road、section,area,lane,alley,number,x_3826,y_3826'.split(','));
  assert.deepEqual([n.area, n.road, n.zone, n.lane, n.alley, n.no, n.x, n.y], [1, 4, 5, 6, 7, 8, 9, 10]);
  assert.equal(addressOf('65000,65000010,x,1,縣民大道二段,,,,7,1,1'.split(','), n, '新北市').dist, '板橋區');
  assert.equal(roadKey('臺灣大道3段'), roadKey('台灣大道三段'));
});

test('admin adds a place by hand: saved to the database at once, shown nearby and in search, duplicates asked first', async () => {
  const body = { name: '手動新增麵店', type: 'restaurant', address: '臺北市大安區測試路1號', hours: '週一公休 11:00-20:00', website: 'example.com/noodle', desc: '老闆自己擀麵', lat: 25.0331, lng: 121.5437 };
  assert.equal((await call('POST', '/api/admin/places', { body })).status, 403);
  assert.equal((await call('POST', '/api/admin/places', { token: T.ann, body })).status, 403);
  assert.equal((await call('POST', '/api/admin/places/locate', { token: T.ann, body: { text: 'x' } })).status, 403);
  for (const bad of [{ name: ' ' }, { type: 'constructor' }, { lat: null }, { lat: 22.6, lng: 120.3 }, { website: 'javascript:alert(1)' }]) {
    assert.equal((await call('POST', '/api/admin/places', { token: T.boss, body: { ...body, ...bad } })).status, 400, JSON.stringify(bad));
  }
  const r = await call('POST', '/api/admin/places', { token: T.boss, body });
  assert.equal(r.status, 200, JSON.stringify(r.data));
  assert.equal(r.data.hoursUnreadable, false);
  const row = await db.first('SELECT * FROM places WHERE id = ?', [r.data.id]);
  assert.equal(row.district_id, 'daan'); assert.equal(row.desc_zh, '老闆自己擀麵'); assert.equal(row.website, 'https://example.com/noodle');
  assert.equal((await call('GET', `/api/places/${r.data.id}`)).data.name ?? (await call('GET', `/api/places/${r.data.id}`)).data.place?.name, body.name);
  const near = await call('GET', '/api/shops/nearby?lat=25.0331&lng=121.5437&radius=300');
  assert.equal(near.data.items.filter((x) => x.name === body.name).length, 1);
  const dup = await call('POST', '/api/admin/places', { token: T.boss, body });
  assert.equal(dup.data.id, null); assert.equal(dup.data.duplicate.id, r.data.id);
  assert.ok((await call('POST', '/api/admin/places', { token: T.boss, body: { ...body, force: true } })).data.id);
  assert.equal((await db.first("SELECT target FROM admin_log WHERE target = ?", [r.data.id]))?.target, r.data.id);
  const loc = await call('POST', '/api/admin/places/locate', { token: T.boss, body: { text: 'https://www.google.com/maps/place/%E9%BC%8E%E6%B3%B0%E8%B1%90/@25.03,121.53,17z/data=!3d25.0334!4d121.5300' } });
  assert.deepEqual([loc.data.name, loc.data.lat, loc.data.lng], ['鼎泰豐', 25.0334, 121.53]);
});
