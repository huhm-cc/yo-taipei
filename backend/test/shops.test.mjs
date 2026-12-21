import test from 'node:test';
import assert from 'node:assert/strict';
import { parseMapUrl } from '../src/shops.js';
import { elementToShop } from '../src/osm-poi.js';
import { _test } from '../src/routing.js';

test('parse google place url', () => {
  const r = parseMapUrl('https://www.google.com/maps/place/%E9%BC%8E%E6%B3%B0%E8%B1%90+%E4%BF%A1%E7%BE%A9%E5%BA%97/@25.0335,121.5300,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x1!8m2!3d25.033611!4d121.530000!16s');
  assert.equal(r.name, '鼎泰豐 信義店');
  assert.equal(r.lat, 25.033611);
  assert.equal(r.lng, 121.53);
});
test('parse google q coords and apple', () => {
  assert.deepEqual([parseMapUrl('https://maps.google.com/?q=25.04,121.51').lat, parseMapUrl('https://maps.google.com/?q=25.04,121.51').name], [25.04, null]);
  const a = parseMapUrl('https://maps.apple.com/?address=%E5%8F%B0%E5%8C%97&ll=25.1,121.5&q=%E5%92%96%E5%95%A1');
  assert.equal(a.name, '咖啡'); assert.equal(a.lat, 25.1);
  assert.deepEqual(parseMapUrl('https://www.openstreetmap.org/node/123#map=19/25.0/121.5').osm, { type: 'node', id: 123 });
});
test('osm element to shop', () => {
  const s = elementToShop({ type: 'node', id: 9, lat: 25, lon: 121.5, tags: { name: '全家', shop: 'convenience', 'addr:district': '大安區', opening_hours: '24/7' } });
  assert.equal(s.category, 'convenience'); assert.equal(s.district_id, 'daan'); assert.ok(s.tags.includes('24h')); assert.equal(s.id, 'shop-n9');
  assert.equal(elementToShop({ type: 'node', id: 1, lat: 1, lon: 1, tags: { shop: 'x' } }), null);
});
test('route mapping', () => {
  const r = _test.mapRoute({ travel_time: 1770, start_time: '2026-12-21T09:56:51', end_time: '2026-12-21T10:26:21', transfers: 0, sections: [
    { type: 'pedestrian', travelSummary: { duration: 131, length: 182.5 }, departure: { time: 'x', place: { type: 'place', location: { lat: 1, lng: 2 } } }, arrival: { time: '2026-12-21T09:59:02', place: { name: '台北車站台北車站 M1', type: 'entrance', location: { lat: 1, lng: 2 } } }, transport: { mode: 'pedestrian' } },
    { type: 'transit', travelSummary: { duration: 611 }, departure: { place: { name: '台北車站', type: 'station' } }, arrival: { place: { name: '市政府', type: 'station' } }, transport: { mode: 'MRT', category: 'MRT', shortName: '板南線', headsign: '南港展覽館', route_color: '0a59ae' }, intermediateStops: [{ departure: { place: { name: '善導寺' } } }] },
    { type: 'pedestrian-station', travelSummary: { duration: 60 }, departure: { place: { name: '市政府', type: 'station' } }, arrival: { place: { name: '市政府站 出口2', type: 'exit' } } },
    { type: 'pedestrian', travelSummary: { duration: 788, length: 1094.7 }, departure: { place: { name: '市政府站 出口2', type: 'exit' } }, arrival: { place: { type: 'place' } } },
  ] }, { fromName: '我', toName: '101' });
  assert.equal(r.minutes, 30);
  assert.equal(r.steps[0].to.name, '台北車站 M1');
  assert.equal(r.steps[1].mode, 'metro'); assert.equal(r.steps[1].stopCount, 2); assert.equal(r.steps[1].color, '#0a59ae');
  assert.equal(r.steps[2].sub, 'exit'); assert.equal(r.steps[2].exit, '2');
  assert.match(r.steps[3].text, /出站後從「市政府站 出口2」步行 1.1 公里/);
  assert.equal(r.steps[3].to.name, '101');
});

test('image sniffing rejects fake images', async () => {
  const { sniffImage } = await import('../src/threads.js');
  assert.equal(sniffImage(Uint8Array.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])), 'image/png');
  assert.equal(sniffImage(Uint8Array.from([0xff, 0xd8, 0xff, 0xe0])), 'image/jpeg');
  assert.equal(sniffImage(new TextEncoder().encode('<svg onload=alert(1)>')), null);
});

test('itinerary refine: travel legs, closed-hours swap, walk limit', async () => {
  const { refinePlan, estimateLeg } = await import('../src/ai.js');
  assert.equal(estimateLeg({ lat: 25.04, lng: 121.5 }, { lat: 25.041, lng: 121.5 }).mode, 'walk');
  assert.equal(estimateLeg({ lat: 25.04, lng: 121.5 }, { lat: 25.08, lng: 121.55 }).mode, 'transit');
  const spots = [
    { id: 'a', category: 'attraction', lat: 25.04, lng: 121.5, hours: '09:00-18:00' },
    { id: 'b', category: 'food', lat: 25.041, lng: 121.501, hours: 'Mo-Su 17:00-23:00' },
    { id: 'c', category: 'food', lat: 25.042, lng: 121.5, hours: 'Mo-Su 11:00-15:00' },
  ];
  const item = (id, time, dur, category) => ({ spotId: id, time, durationMin: dur, category });
  const plan = { days: [{ day: 1, items: [item('a', '09:30', 120, 'attraction'), item('b', '12:00', 60, 'food')] }] };
  const out = refinePlan(plan, spots, { startDate: '2026-12-22', companion: 'solo' });
  const lunch = out.days[0].items[1];
  assert.equal(lunch.spotId, 'c'); // b 中午沒開 → 換成附近有開的 c
  assert.equal(lunch.travelMode, 'walk');
  assert.ok(out.disclaimerZh);
});
