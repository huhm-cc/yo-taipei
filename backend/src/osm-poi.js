// OSM 商家資料 → shops 資料表（附近商店即時抓取與全台北批次匯入共用）
import { DISTRICT_BY_ZH } from './util.js';

export const OVERPASS_URLS = [
  'https://overpass-api.de/api/interpreter',
  'https://overpass.osm.jp/api/interpreter',
  'https://maps.mail.ru/osm/tools/overpass/api/interpreter',
  'https://overpass.private.coffee/api/interpreter',
  'https://overpass.kumi.systems/api/interpreter',
];

const AMENITY = 'restaurant|cafe|fast_food|bar|pub|food_court|ice_cream|biergarten|pharmacy|bank|clinic|dentist|doctors|hospital|post_office|cinema|theatre|marketplace|bureau_de_change|veterinary|car_rental|bicycle_rental|internet_cafe|karaoke_box|nightclub|library|fuel|atm|arts_centre|community_centre|place_of_worship|kindergarten|driving_school|money_transfer|public_bath|spa';
const TOURISM = 'hotel|hostel|guest_house|motel|apartment|museum|gallery|attraction|viewpoint|zoo|theme_park|aquarium|information';
const LEISURE = 'fitness_centre|sports_centre|park|amusement_arcade|escape_game|bowling_alley|water_park|swimming_pool|playground|garden|stadium|dance|sauna';

/** 產生 Overpass 查詢；scope 是 `(around:R,lat,lng)` 或 `(area.a)` */
export function overpassQuery(scope, { prefix = '', timeout = 25 } = {}) {
  // 先抓範圍內有名字的物件放進 .p，再從裡面篩，比每個條件各掃一次快很多
  const pre = `nwr${scope}["name"]->.p;`;
  const sel = (k, v) => `nwr.p["${k}"${v ? `~"^(${v})$"` : ''}];`;
  return `[out:json][timeout:${timeout}];${prefix}${pre}(${sel('shop')}${sel('amenity', AMENITY)}${sel('tourism', TOURISM)}${sel('leisure', LEISURE)}${sel('craft')}${sel('office', 'travel_agent|estate_agent|insurance|telecommunication')}${sel('healthcare')});out center tags;`;
}

export async function overpass(query, fetchImpl = fetch, timeoutMs = 25_000) {
  const errs = [];
  const deadline = Date.now() + timeoutMs;
  for (const u of OVERPASS_URLS) {
    const left = deadline - Date.now();
    if (left < 2000) break;
    try {
      const resp = await fetchImpl(u, {
        method: 'POST',
        headers: { 'content-type': 'application/x-www-form-urlencoded', 'user-agent': 'YoTaipei/1.0 (https://yotp.huhm.cc)' },
        body: `data=${encodeURIComponent(query)}`,
        signal: AbortSignal.timeout(Math.min(left, Math.max(8000, timeoutMs / 2))),
      });
      const text = await resp.text();
      if (!resp.ok || !text.startsWith('{')) { errs.push(`${new URL(u).hostname} ${resp.status} ${(/<strong[^>]*>Error<\/strong>:?([^<]*)/.exec(text)?.[1] || text.replace(/<[^>]+>/g, ' ')).replace(/\s+/g, ' ').slice(0, 160)}`); continue; }
      const data = JSON.parse(text);
      if (data.remark && /error|timed out|out of memory/i.test(data.remark)) { errs.push(`${new URL(u).hostname} ${data.remark.slice(0, 120)}`); continue; }
      return Array.isArray(data.elements) ? data.elements : [];
    } catch (e) { errs.push(`${new URL(u).hostname}: ${e.message}`); }
  }
  throw new Error(`Overpass: ${errs.join(' / ')}`);
}

// [category, grp, 中文類型]
const SHOP_MAP = {
  convenience: ['convenience', 'shop', '便利商店'], supermarket: ['supermarket', 'shop', '超市'], mall: ['mall', 'shop', '百貨商場'],
  department_store: ['mall', 'shop', '百貨公司'], bakery: ['bakery', 'food', '麵包烘焙'], pastry: ['dessert', 'food', '甜點'],
  confectionery: ['dessert', 'food', '糖果甜點'], beverages: ['drink', 'food', '飲料'], tea: ['drink', 'food', '茶飲'], coffee: ['cafe', 'food', '咖啡豆'],
  books: ['bookstore', 'shop', '書店'], chemist: ['drugstore', 'shop', '藥妝'], cosmetics: ['drugstore', 'shop', '美妝'],
  clothes: ['shop', 'shop', '服飾'], shoes: ['shop', 'shop', '鞋店'], bag: ['shop', 'shop', '包包'], jewelry: ['shop', 'shop', '珠寶'],
  optician: ['shop', 'shop', '眼鏡'], hairdresser: ['shop', 'service', '美髮'], beauty: ['shop', 'service', '美容'], massage: ['shop', 'service', '按摩'],
  mobile_phone: ['shop', 'shop', '手機通訊'], electronics: ['shop', 'shop', '3C 電器'], computer: ['shop', 'shop', '電腦'],
  stationery: ['shop', 'shop', '文具'], gift: ['shop', 'shop', '禮品'], toys: ['shop', 'shop', '玩具'], sports: ['shop', 'shop', '運動用品'],
  bicycle: ['shop', 'shop', '自行車'], car: ['shop', 'shop', '汽車'], car_repair: ['shop', 'service', '汽車維修'], motorcycle: ['shop', 'shop', '機車'],
  hardware: ['shop', 'shop', '五金'], furniture: ['shop', 'shop', '家具'], florist: ['shop', 'shop', '花店'], greengrocer: ['market', 'shop', '蔬果'],
  butcher: ['market', 'shop', '肉舖'], seafood: ['market', 'shop', '海鮮'], alcohol: ['shop', 'shop', '酒類'], laundry: ['shop', 'service', '洗衣'],
  dry_cleaning: ['shop', 'service', '乾洗'], pet: ['shop', 'shop', '寵物用品'], variety_store: ['shop', 'shop', '生活百貨'], kiosk: ['shop', 'shop', '小賣店'],
  second_hand: ['shop', 'shop', '二手'], music: ['shop', 'shop', '唱片'], musical_instrument: ['shop', 'shop', '樂器'], photo: ['shop', 'shop', '相機攝影'],
  tattoo: ['shop', 'service', '刺青'], nutrition_supplements: ['drugstore', 'shop', '保健食品'], medical_supply: ['pharmacy', 'shop', '醫療用品'],
  copyshop: ['shop', 'service', '影印'], travel_agency: ['shop', 'service', '旅行社'], ticket: ['shop', 'service', '售票'], deli: ['food', 'food', '熟食'],
  frozen_food: ['supermarket', 'shop', '冷凍食品'], houseware: ['shop', 'shop', '家用品'], interior_decoration: ['shop', 'shop', '居家佈置'],
};
const AMENITY_MAP = {
  restaurant: ['restaurant', 'food', '餐廳'], cafe: ['cafe', 'food', '咖啡館'], fast_food: ['fastfood', 'food', '速食小吃'], food_court: ['food', 'food', '美食街'],
  bar: ['bar', 'food', '酒吧'], pub: ['bar', 'food', '酒館'], biergarten: ['bar', 'food', '啤酒屋'], ice_cream: ['dessert', 'food', '冰品'],
  pharmacy: ['pharmacy', 'service', '藥局'], bank: ['bank', 'service', '銀行'], atm: ['bank', 'service', 'ATM'], clinic: ['clinic', 'service', '診所'],
  doctors: ['clinic', 'service', '診所'], dentist: ['clinic', 'service', '牙醫'], hospital: ['clinic', 'service', '醫院'], post_office: ['shop', 'service', '郵局'],
  cinema: ['cinema', 'sight', '電影院'], theatre: ['attraction', 'sight', '劇場'], marketplace: ['market', 'shop', '市場'], library: ['library', 'sight', '圖書館'],
  bureau_de_change: ['bank', 'service', '外幣兌換'], veterinary: ['clinic', 'service', '動物醫院'], car_rental: ['shop', 'service', '租車'],
  bicycle_rental: ['shop', 'service', '單車租借'], internet_cafe: ['shop', 'service', '網咖'], karaoke_box: ['shop', 'sight', 'KTV'], nightclub: ['bar', 'food', '夜店'],
  fuel: ['shop', 'service', '加油站'], arts_centre: ['gallery', 'sight', '藝文中心'], community_centre: ['shop', 'service', '活動中心'],
  place_of_worship: ['temple', 'sight', '宗教場所'], kindergarten: ['shop', 'service', '幼兒園'], driving_school: ['shop', 'service', '駕訓班'],
  money_transfer: ['bank', 'service', '匯款'], public_bath: ['attraction', 'sight', '澡堂'], spa: ['shop', 'service', 'SPA'],
};
const TOURISM_MAP = {
  hotel: ['hotel', 'stay', '飯店'], motel: ['hotel', 'stay', '汽車旅館'], guest_house: ['hostel', 'stay', '民宿'], hostel: ['hostel', 'stay', '青年旅舍'],
  apartment: ['hotel', 'stay', '公寓式住宿'], museum: ['museum', 'sight', '博物館'], gallery: ['gallery', 'sight', '藝廊'], attraction: ['attraction', 'sight', '景點'],
  viewpoint: ['landmark', 'sight', '觀景點'], zoo: ['attraction', 'sight', '動物園'], theme_park: ['attraction', 'sight', '主題樂園'], aquarium: ['attraction', 'sight', '水族館'],
  information: ['shop', 'service', '旅遊服務'],
};
const LEISURE_MAP = {
  fitness_centre: ['shop', 'service', '健身房'], sports_centre: ['attraction', 'sight', '運動中心'], park: ['park', 'sight', '公園'], garden: ['park', 'sight', '花園'],
  amusement_arcade: ['attraction', 'sight', '遊樂場'], escape_game: ['attraction', 'sight', '密室逃脫'], bowling_alley: ['attraction', 'sight', '保齡球館'],
  water_park: ['attraction', 'sight', '水上樂園'], swimming_pool: ['attraction', 'sight', '游泳池'], playground: ['park', 'sight', '遊戲場'],
  stadium: ['attraction', 'sight', '體育場'], dance: ['shop', 'service', '舞蹈教室'], sauna: ['shop', 'service', '三溫暖'],
};
const CUISINE = { coffee_shop: ['cafe', 'food', '咖啡館'], bubble_tea: ['drink', 'food', '手搖飲'], tea: ['drink', 'food', '茶飲'], juice: ['drink', 'food', '果汁'], dessert: ['dessert', 'food', '甜點'], bakery: ['bakery', 'food', '烘焙'] };

function classify(t) {
  if (t.amenity && AMENITY_MAP[t.amenity]) {
    const c = t.cuisine && CUISINE[t.cuisine.split(';')[0]];
    if (c && ['cafe', 'fast_food', 'restaurant'].includes(t.amenity)) return c;
    return AMENITY_MAP[t.amenity];
  }
  if (t.tourism && TOURISM_MAP[t.tourism]) return TOURISM_MAP[t.tourism];
  if (t.shop) return SHOP_MAP[t.shop] || ['shop', 'shop', '商店'];
  if (t.leisure && LEISURE_MAP[t.leisure]) return LEISURE_MAP[t.leisure];
  if (t.healthcare) return ['clinic', 'service', '醫療'];
  if (t.craft) return ['shop', 'service', '工作室'];
  if (t.office) return ['shop', 'service', t.office === 'travel_agent' ? '旅行社' : t.office === 'telecommunication' ? '電信門市' : '服務據點'];
  return null;
}

function addressOf(t) {
  if (t['addr:full']) return t['addr:full'];
  const parts = [t['addr:city'], t['addr:district'], t['addr:street'] || t['addr:place'], t['addr:housenumber'] ? `${t['addr:housenumber']}${/號$/.test(t['addr:housenumber']) ? '' : '號'}` : '', t['addr:floor'] ? `${t['addr:floor']}樓` : ''];
  const s = parts.filter(Boolean).join('');
  return s || null;
}

function tagsFor(t) {
  const out = [];
  if (t.internet_access === 'wlan' || t.internet_access === 'yes') out.push('wifi');
  if (t.takeaway === 'yes' || t.takeaway === 'only') out.push('takeaway');
  if (t.delivery === 'yes') out.push('delivery');
  if (t.wheelchair === 'yes') out.push('accessible');
  if (t.opening_hours === '24/7') out.push('24h');
  if (t['diet:vegetarian'] === 'yes' || t['diet:vegetarian'] === 'only' || t['diet:vegan'] === 'yes') out.push('vegetarian');
  if (t['payment:cash'] === 'only') out.push('cash_only');
  if (['payment:line_pay', 'payment:jkopay', 'payment:apple_pay', 'payment:google_pay', 'payment:easycard'].some((k) => t[k] === 'yes')) out.push('mobile_pay');
  if (t.indoor === 'yes' || t.shop === 'mall' || t.amenity === 'cinema') out.push('indoor');
  return out.length ? `,${out.join(',')},` : '';
}

/** OSM element → shops 資料列；不是商家或沒名字時回傳 null */
export function elementToShop(el, t = Date.now()) {
  const tags = el.tags || {};
  const name = tags['name:zh-Hant'] || tags['name:zh_hant'] || tags.name || tags['name:zh'];
  if (!name) return null;
  const lat = el.lat ?? el.center?.lat;
  const lng = el.lon ?? el.center?.lon;
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  const cls = classify(tags);
  if (!cls) return null;
  const [category, grp, typeLabel] = cls;
  // OSM 上已標記歇業／停用的
  const closed = /^(closed|off)$/i.test(tags.opening_hours || '') || /歇業|停業|結束營業|已關閉|永久關閉/.test(name)
    || (tags.end_date && Date.parse(tags.end_date) < t) || tags.disused === 'yes' || tags.abandoned === 'yes' ? 1 : 0;
  const ref = `${el.type}/${el.id}`;
  const info = {};
  if (tags.brand) info.brand = tags.brand;
  if (tags.cuisine) info.cuisine = tags.cuisine;
  if (tags.branch) info.branch = tags.branch;
  if (tags.level) info.level = tags.level;
  // 這筆資料最後一次有人更新的日期（顯示在地點頁，讓人知道資料多新）
  const edited = String(tags.check_date || tags['survey:date'] || el.timestamp || '').slice(0, 10);
  if (/^\d{4}-\d{2}-\d{2}$/.test(edited)) info.edited = edited;
  return {
    id: `shop-${el.type[0]}${el.id}`,
    source: 'osm',
    source_ref: ref,
    name: tags.branch && !name.includes(tags.branch) ? `${name} ${tags.branch}` : name,
    name_en: tags['name:en'] || null,
    type_label: typeLabel,
    category,
    grp,
    district_id: DISTRICT_BY_ZH[tags['addr:district']] || null,
    address: addressOf(tags),
    phone: tags.phone || tags['contact:phone'] || null,
    hours: tags.opening_hours || null,
    website: tags.website || tags['contact:website'] || tags['contact:facebook'] || null,
    lat,
    lng,
    tags: tagsFor(tags),
    info_json: JSON.stringify(info),
    closed,
    updated_at: t,
  };
}

/** 用 source_ref（node/123）查這些物件現在的樣子；查不到（連線失敗）會丟錯，不會當成「不存在」 */
export async function elementsByRef(refs, timeoutMs = 180_000) {
  const ids = { node: [], way: [], relation: [] };
  for (const r of refs) { const [t, id] = String(r || '').split('/'); if (ids[t] && /^\d+$/.test(id)) ids[t].push(id); }
  const sel = Object.entries(ids).filter(([, v]) => v.length).map(([t, v]) => `${t}(id:${v.join(',')});`).join('');
  if (!sel) return new Map();
  let els;
  for (let i = 1; ; i++) {
    try { els = await overpass(`[out:json][timeout:150];(${sel});out center meta;`, fetch, timeoutMs); break; } catch (e) {
      if (i >= 4) throw e;
      await new Promise((r) => setTimeout(r, 45_000 * i)); // 伺服器滿了，等一下再試
    }
  }
  return new Map(els.map((e) => [`${e.type}/${e.id}`, e]));
}

export const SHOP_COLS = ['id', 'source', 'source_ref', 'name', 'name_en', 'type_label', 'category', 'grp', 'district_id', 'address', 'phone', 'hours', 'website', 'lat', 'lng', 'tags', 'info_json', 'closed', 'created_at', 'updated_at'];

/** 管理員核准過的修改（locked）不會被每週匯入蓋掉；OSM 沒寫的欄位保留原本的 */
const keep = (c) => `CASE WHEN COALESCE(shops.locked, '') LIKE '%,${c},%' THEN shops.${c} ELSE COALESCE(excluded.${c}, shops.${c}) END`;

/**
 * 寫入或更新商家（以 source_ref 為準，不覆蓋使用者建立的資料）
 * closed_by = 'osm' 的是資料來源說歇業的：又出現就恢復；管理員、使用者或網路查到的歇業不會自己恢復
 */
export function upsertStatement(row) {
  const r = { created_at: row.updated_at, ...row };
  const cols = SHOP_COLS;
  return {
    sql: `INSERT INTO shops (${cols.join(', ')}) VALUES (${cols.map(() => '?').join(', ')})
      ON CONFLICT(id) DO UPDATE SET name = ${keep('name')}, name_en = excluded.name_en, type_label = excluded.type_label, category = excluded.category, grp = excluded.grp,
        district_id = COALESCE(excluded.district_id, shops.district_id), address = ${keep('address')}, phone = ${keep('phone')},
        hours = ${keep('hours')}, website = ${keep('website')}, lat = excluded.lat, lng = excluded.lng, tags = excluded.tags,
        info_json = excluded.info_json, updated_at = excluded.updated_at,
        closed = CASE WHEN excluded.closed = 1 THEN 1 WHEN shops.closed_by = 'osm' THEN 0 ELSE shops.closed END,
        closed_by = CASE WHEN excluded.closed = 1 THEN COALESCE(shops.closed_by, 'osm') WHEN shops.closed_by = 'osm' THEN NULL ELSE shops.closed_by END
      WHERE shops.source = 'osm'`,
    args: cols.map((c) => r[c] ?? null),
  };
}
