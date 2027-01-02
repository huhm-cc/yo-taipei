import test from 'node:test';
import assert from 'node:assert/strict';
import { buildRuns, metroPath } from '../src/local-routing.js';

const L = (id, pre, list) => ({ id, stations: list.map(([n, name], i) => ({ id: pre + n, nameZh: name, lat: 25 + i * 0.01, lng: 121.5 })) });
test('local metro routing: transfers, branches and headsigns', () => {
  const runs = buildRuns([
    L('O', 'O', [['10', '甲'], ['11', '乙'], ['12', '大橋頭'], ['13', '台北橋'], ['21', '迴龍'], ['50', '三重國小'], ['54', '蘆洲']]),
    L('R', 'R', [['20', '丙'], ['21', '乙'], ['22', '北投'], ['23', '淡水'], ['22A', '新北投']]),
  ]);
  assert.deepEqual(runs.map((r) => r.stations.map((s) => s.nameZh).join('-')), ['甲-乙-大橋頭-台北橋-迴龍', '甲-乙-大橋頭-三重國小-蘆洲', '丙-乙-北投-淡水', '北投-新北投']);
  const p = metroPath(runs, new Map([['甲', 3]]), new Map([['新北投', 2]]));
  assert.equal(p.rides.length, 3);
  assert.deepEqual([p.source, p.target], ['甲', '新北投']);
  assert.equal(metroPath(runs, new Map([['甲', 0]]), new Map([['不存在', 0]])), null);
  const q = metroPath(runs, new Map([['甲', 0]]), new Map([['蘆洲', 0]]));
  assert.equal(q.rides.length, 1);
});
