// 解析 database/source/taipei_500_places.md（OpenStreetMap / Wikidata 開放資料）成 places 列
// 補齊：行政區（地址 → 郵遞區號 → 座標就近）、分類、群組、標籤、24 小時、旅館房數等
import { readFileSync } from 'node:fs';

const DISTRICT_BY_ZH = {
  中正: 'zhongzheng', 大同: 'datong', 中山: 'zhongshan', 松山: 'songshan', 大安: 'daan', 萬華: 'wanhua',
  信義: 'xinyi', 士林: 'shilin', 北投: 'beitou', 內湖: 'neihu', 南港: 'nangang', 文山: 'wenshan',
};
const DISTRICT_BY_ZIP = {
  100: 'zhongzheng', 103: 'datong', 104: 'zhongshan', 105: 'songshan', 106: 'daan', 108: 'wanhua',
  110: 'xinyi', 111: 'shilin', 112: 'beitou', 114: 'neihu', 115: 'nangang', 116: 'wenshan',
};
// 街道 → 行政區（地址沒寫行政區、也沒有座標時使用，只收唯一對應的道路）
const STREET_DISTRICT = [
  [/承德路七段/, 'beitou'], [/八德路二段/, 'zhongshan'], [/八德路三段|八德路四段/, 'songshan'], [/伊通街/, 'zhongshan'],
  [/忠孝西路一段/, 'zhongzheng'], [/新生南路三段/, 'daan'], [/永康街/, 'daan'], [/復興北路/, 'songshan'], [/長安東路二段/, 'zhongshan'],
  [/復興南路一段/, 'daan'], [/仁愛路4段|仁愛路四段/, 'daan'], [/鎮江街/, 'zhongzheng'], [/濟南路2段|濟南路二段/, 'zhongzheng'],
  [/景後街/, 'wenshan'], [/東園街/, 'wanhua'], [/興寧街/, 'wanhua'], [/辛亥路三段/, 'daan'], [/吳興街/, 'xinyi'],
  [/延平北路五段/, 'shilin'], [/成功路三段/, 'neihu'], [/中山北路二段/, 'zhongshan'], [/民生東路一段/, 'zhongshan'],
  [/民生東路五段/, 'songshan'], [/民權東路3段|民權東路三段/, 'zhongshan'], [/南京西路/, 'datong'], [/忠孝東路四段216巷/, 'daan'],
  [/中山北路二段/, 'zhongshan'],
];

export const DISTRICT_CENTERS = {
  zhongzheng: [25.0324, 121.5199], datong: [25.0632, 121.513], zhongshan: [25.0685, 121.5266], songshan: [25.05, 121.5776],
  daan: [25.0264, 121.5435], wanhua: [25.0286, 121.4979], xinyi: [25.033, 121.5654], shilin: [25.095, 121.5246],
  beitou: [25.1321, 121.4987], neihu: [25.0838, 121.5923], nangang: [25.0547, 121.6066], wenshan: [24.9897, 121.5703],
};

function nearestDistrict(lat, lng) {
  let best = null; let bd = Infinity;
  for (const [id, [a, b]] of Object.entries(DISTRICT_CENTERS)) {
    const d = (a - lat) ** 2 + ((b - lng) * 0.9) ** 2;
    if (d < bd) { bd = d; best = id; }
  }
  return best;
}

export function districtOf(address, lat, lng) {
  const m = /(中正|大同|中山|松山|大安|萬華|信義|士林|北投|內湖|南港|文山)區/.exec(address || '');
  if (m) return DISTRICT_BY_ZH[m[1]];
  const z = /^\s*(\d{3})/.exec(address || '');
  if (z && DISTRICT_BY_ZIP[z[1]]) return DISTRICT_BY_ZIP[z[1]];
  for (const [re, id] of STREET_DISTRICT) if (re.test(address || '')) return id;
  if (Number.isFinite(lat) && Number.isFinite(lng)) return nearestDistrict(lat, lng);
  return null;
}

/** 營業類別 → [category, group, budget] */
export function classify(type) {
  const t = type || '';
  const rules = [
    [/^藝廊/, 'gallery', 'sight', 0], [/^博物館/, 'museum', 'sight', 1], [/紀念建築物|建築結構|摩天大樓/, 'landmark', 'sight', 0],
    [/^公園/, 'park', 'sight', 0], [/飯店|旅館/, 'hotel', 'stay', 3], [/青年旅舍/, 'hostel', 'stay', 1],
    [/^速食/, 'fastfood', 'food', 1], [/烘焙|麵包/, 'bakery', 'food', 1], [/冰品甜點/, 'dessert', 'food', 1],
    [/飲料|手搖飲/, 'drink', 'food', 1], [/咖啡廳（手搖飲）|咖啡廳（茶飲）/, 'drink', 'food', 1],
    [/^咖啡|咖啡豆/, 'cafe', 'food', 1], [/酒吧|餐酒館/, 'bar', 'food', 2], [/美食廣場|熟食店/, 'food', 'food', 1],
    [/^餐廳/, 'restaurant', 'food', null], [/便利商店/, 'convenience', 'shop', 1], [/超級市場|蔬果店|肉舖/, 'supermarket', 'shop', 1],
    [/^藥局/, 'pharmacy', 'service', null], [/藥妝/, 'drugstore', 'shop', 1], [/^銀行/, 'bank', 'service', null],
    [/圖書館/, 'library', 'sight', 0], [/^書店/, 'bookstore', 'shop', null], [/^診所/, 'clinic', 'service', null],
    [/電影院/, 'cinema', 'sight', 2], [/百貨公司|購物中心/, 'mall', 'shop', null], [/市場|市集/, 'market', 'shop', 1],
  ];
  // 「咖啡廳（手搖飲）」要先於一般咖啡廳判斷
  if (/咖啡廳（手搖飲）|咖啡廳（茶飲）/.test(t)) return ['drink', 'food', 1];
  for (const [re, c, g, b] of rules) if (re.test(t)) return [c, g, b];
  return ['shop', 'shop', null];
}

/** 從「其他資訊」欄位拆出英文名、座標、標籤等 */
function parseExtra(text) {
  const out = { tags: new Set(), nameEn: null, lat: null, lng: null, rooms: null, operator: null, note: null, osm: null, wikidata: null };
  for (const raw of (text || '').split('；')) {
    const s = raw.trim();
    if (!s || s === '—') continue;
    let m;
    if ((m = /^英文名:\s*(.+)$/.exec(s))) out.nameEn = m[1].trim();
    else if ((m = /^座標:\s*([\d.]+),\s*([\d.]+)/.exec(s))) { out.lat = Number(m[1]); out.lng = Number(m[2]); }
    else if ((m = /^房間數:\s*(\d+)/.exec(s))) out.rooms = Number(m[1]);
    else if ((m = /^經營者:\s*(.+)$/.exec(s))) out.operator = m[1].trim();
    else if ((m = /^OSM:\s*(.+)$/.exec(s))) out.osm = m[1].trim();
    else if ((m = /^Wikidata:\s*(\S+)/.exec(s))) out.wikidata = m[1].trim();
    else if (s === '提供外帶') out.tags.add('takeaway');
    else if (s === '提供外送') out.tags.add('delivery');
    else if (s === '提供Wi-Fi') out.tags.add('wifi');
    else if (s === '無障礙友善') out.tags.add('accessible');
    else if (/^品牌:|^英文名|^http/.test(s)) { /* 略 */ } else if (s.length < 60 && !/登錄字號|招牌起火/.test(s)) out.note = out.note ? `${out.note}；${s}` : s;
  }
  return out;
}

const cuisineOf = (type) => {
  const m = /（(.+)）/.exec(type || '');
  return m ? m[1] : null;
};

function cleanPhone(p) {
  if (!p || p === '—') return null;
  return p.split(';')[0].replace(/\s+-\s+/g, '-').trim();
}

function cleanUrl(u) {
  if (!u || u === '—') return null;
  let s = u.trim();
  if (!/^https?:\/\//i.test(s)) s = `https://${s}`;
  return s;
}

export function parsePlacesMarkdown(path) {
  const md = readFileSync(path, 'utf8');
  const rows = [];
  for (const line of md.split('\n')) {
    if (!/^\| \d+ \|/.test(line)) continue;
    const cells = line.split('|').slice(1, -1).map((c) => c.trim());
    const [no, name, type, address, phone, hours, website, extraText] = cells;
    const extra = parseExtra(extraText);
    const [category, group, budget] = classify(type);
    const district = districtOf(address, extra.lat, extra.lng);
    const h = hours && hours !== '—' ? hours : null;
    if (h && /24\/7/.test(h)) extra.tags.add('24h');
    if (/素食|蔬食/.test(name + type)) extra.tags.add('vegetarian');
    if (['museum', 'gallery', 'library', 'cinema', 'mall'].includes(category)) extra.tags.add('indoor');
    if (category === 'mall' || /百貨|微風|統一時代|新光三越/.test(name)) extra.tags.add('tax_refund');
    const info = {};
    if (extra.rooms) info.rooms = extra.rooms;
    if (extra.operator && !/Individual/.test(extra.operator)) info.operator = extra.operator;
    if (extra.note) info.note = extra.note;
    if (cuisineOf(type)) info.cuisine = cuisineOf(type);
    rows.push({
      id: `osm-${String(no).padStart(3, '0')}`,
      source: extra.osm ? 'osm' : 'wikidata',
      sourceRef: extra.osm || extra.wikidata || null,
      name,
      nameEn: extra.nameEn,
      typeLabel: type,
      category,
      group,
      district,
      address: address && address !== '—' ? address : null,
      phone: cleanPhone(phone),
      hours: h,
      website: cleanUrl(website),
      lat: extra.lat,
      lng: extra.lng,
      tags: [...extra.tags],
      budget,
      info,
    });
  }
  return rows;
}
