// 搜尋引擎：每個網址的標題、描述、可索引的文字內容、結構化資料，以及 sitemap / robots
import { MAGAZINE, NIGHT_MARKETS, AREAS, THEMES } from './guides.js';
import { FACILITY_TYPES } from './facilities.js';
import { loadPlaces } from './places.js';
import { getShopRow } from './shops.js';

export const SITE = 'https://yotp.huhm.cc';
const NAME = '遊台北 YoTaipei';
const DEFAULT_DESC = '遊台北：雙北 7 萬多個店家景點、捷運公車即時到站、雨天室內備案、一鍵找公廁飲水機哺乳室、外語求助卡、夜市攤位與退稅，加上在地人的台北串文。';

const DISTRICTS = {
  zhongzheng: '中正區', datong: '大同區', zhongshan: '中山區', songshan: '松山區', daan: '大安區', wanhua: '萬華區',
  xinyi: '信義區', shilin: '士林區', beitou: '北投區', neihu: '內湖區', nangang: '南港區', wenshan: '文山區',
};

const FACILITY = {
  toilet: ['台北公廁地圖', '附近的公共廁所，含無障礙與親子廁所數量，依距離排序。'],
  water: ['台北飲水機地圖', '台北市公共飲水機位置，依距離排序。'],
  nursing: ['台北哺乳室', '台北市哺集乳室清單，依行政區整理。'],
  elevator: ['捷運無障礙電梯', '台北捷運各站有電梯的出口位置。'],
  locker: ['台北置物櫃', '捷運站與車站置物櫃資訊。'],
  pharmacy: ['台北 24 小時藥局', '附近藥局與 24 小時藥局。'],
  hospital: ['台北外語友善醫院', '可用英文或日文看診的醫院與急診。'],
  police: ['台北派出所', '台北市派出所電話與地址，依行政區整理。'],
};

const STATIC = {
  '/': [NAME + '｜台北在地旅遊與生活', DEFAULT_DESC],
  '/explore': ['探索台北店家景點', '依營業中、商圈、捷運線、預算、無障礙與親子友善篩選台北店家景點。'],
  '/posts': ['台北動態', '在地人分享的台北美食、景點、路況與天氣串文。'],
  '/transit': ['台北捷運公車即時到站', '最近捷運站到站倒數、路線狀態、公車預估到站、YouBike 空位與下車提醒。'],
  '/essentials': ['台北便利資訊', '公廁、飲水機、哺乳室、無障礙電梯、藥局、醫院、警察局與求助資訊。'],
  '/rain': ['台北下雨天去哪', '下雨時的室內、地下街與騎樓路線，以及附近的室內景點。'],
  '/themes': ['台北懶人包', '下雨天、博物館、咖啡館、平價小吃等台北主題清單。'],
  '/magazine': ['台北城市誌', '台北老街區與生活風格的散步文章，可語音朗讀。'],
  '/night-markets': ['台北夜市攤位地圖', '士林、饒河、寧夏、華西街等台北夜市的必吃攤位、排隊熱點與營業回報。'],
  '/sos': ['台北緊急求助', '緊急電話、外語友善醫院、24 小時藥局、失物招領與求助大字卡。'],
  '/help-card': ['外語求助大字卡', '中英日韓的求助句子，拿給路人或司機看。'],
  '/tax-refund': ['台北退稅與伴手禮', '外國旅客退稅商店、退稅流程與伴手禮保存期限。'],
  '/departure': ['出境規劃', '依航班時間倒推何時出發，含市區預辦登機與行李限制。'],
  '/wheel': ['台北美食轉盤', '不知道吃什麼？轉一下，從附近的店家幫你決定。'],
  '/gacha': ['台北景點抽卡', '抽一張台北的店家或景點卡。'],
  '/download': ['下載遊台北 App', '免費下載遊台北 Android APK，或把網頁版加到主畫面。台北店家、捷運到站、公廁與求助資訊一次帶著走。'],
  '/map': ['台北地圖', '附近的店家、景點、美食與住宿，在地圖上一次看。'],
  '/radio': ['UPop Radio 線上電台', '24 小時台灣新聞、科技、路況與生活頻道，還有各家電台直播，邊聽邊看即時字幕。'],
  '/nearby': ['附近商店', '打開就知道身邊有哪些店：美食、便利商店、藥局、咖啡館，每分鐘跟著你的位置更新，還能貼上地圖連結收藏店家。'],
  '/about': ['關於遊台北', '遊台北是給在台北生活和旅行的人的 App，網頁版和 Android 版都免費。'],
  '/changelog': ['遊台北更新紀錄', '遊台北各版本的新功能與修正。'],
  '/support': ['遊台北客服中心', '常見問題與聯絡遊台北團隊。'],
  '/privacy': ['隱私權政策', '遊台北如何收集、使用與刪除你的資料。'],
  '/terms': ['服務條款', '使用遊台北的規範與發文規則。'],
  '/signin': ['登入遊台北', '登入遊台北，收藏店家、發串文、接收通知。'],
  '/signup': ['註冊遊台北', '免費註冊遊台北。'],
};

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const clip = (s, n) => { const t = String(s || '').replace(/\s+/g, ' ').trim(); return t.length > n ? t.slice(0, n - 1) + '…' : t; };

function normalize(path) {
  const p = String(path || '/').replace(/\/+$/, '');
  return p || '/';
}

/** 回傳 { title, description, heading, html, jsonLd, status } */
export async function seoFor(rawPath, search, db) {
  const path = normalize(rawPath);
  const segs = path.split('/').filter(Boolean).map((s) => { try { return decodeURIComponent(s); } catch { return s; } });
  const params = new URLSearchParams(search || '');
  const page = (title, description, html = '', jsonLd = null, status = 200) => ({ title: `${title}｜遊台北`, description: clip(description, 160), heading: title, html, jsonLd, status });

  if (STATIC[path]) {
    const [title, desc] = STATIC[path];
    if (path === '/') return { ...page(title, desc, homeHtml(), siteJsonLd()), title };
    if (path === '/night-markets') return page(title, desc, list(NIGHT_MARKETS.map((m) => [`/night-markets/${m.id}`, m.nameZh, `${m.hours}，${m.mrt}`])));
    if (path === '/magazine') return page(title, desc, list(MAGAZINE.map((a) => [`/magazine/${a.id}`, a.titleZh, clip(a.bodyZh, 60)])));
    if (path === '/themes') return page(title, desc, list(THEMES.map((th) => [`/places?theme=${th.id}`, th.titleZh, th.titleEn])));
    if (path === '/essentials') return page(title, desc, list(FACILITY_TYPES.map((f) => [`/${f}`, FACILITY[f][0], FACILITY[f][1]])));
    return page(title, desc);
  }

  if (segs.length === 1 && FACILITY[segs[0]]) {
    const [title, desc] = FACILITY[segs[0]];
    return page(title, desc);
  }

  if (segs[0] === 'place' && segs[1] && db) {
    const p = await db.first('SELECT * FROM places WHERE id = ?', [segs[1]]).catch(() => null) || await getShopRow(db, segs[1]).catch(() => null);
    if (!p) return page('找不到這個地點', DEFAULT_DESC, '', null, 404);
    // 雙北的店家不一定有行政區代碼，從地址看是哪一區
    const at = /^(..市)(.{1,3}區)/.exec(p.address || '');
    const city = at ? at[1].replace('台', '臺') : '臺北市';
    const district = DISTRICTS[p.district_id] || (at ? at[2] : '台北市');
    const desc = p.desc_zh || `${p.name}位於${district}${p.address ? '，' + p.address : ''}。${p.type_label || ''}`;
    const facts = [
      p.address && ['地址', p.address], p.hours && ['營業時間', p.hours], p.phone && ['電話', p.phone],
      p.name_en && ['英文名', p.name_en], ['行政區', district],
    ].filter(Boolean);
    const html = `<p>${esc(desc)}</p><dl>${facts.map(([k, v]) => `<dt>${esc(k)}</dt><dd>${esc(v)}</dd>`).join('')}</dl>`;
    const ld = {
      '@context': 'https://schema.org',
      '@type': { food: 'Restaurant', stay: 'LodgingBusiness', shop: 'Store', service: 'LocalBusiness' }[p.grp] || 'TouristAttraction',
      name: p.name, alternateName: p.name_en || undefined, description: clip(desc, 300),
      address: p.address ? { '@type': 'PostalAddress', streetAddress: p.address, addressLocality: district, addressRegion: city, addressCountry: 'TW' } : undefined,
      telephone: p.phone || undefined, url: `${SITE}/place/${encodeURIComponent(p.id)}`,
      geo: p.lat != null ? { '@type': 'GeoCoordinates', latitude: p.lat, longitude: p.lng } : undefined,
    };
    return page(`${p.name}｜${district}`, desc, html, ld);
  }

  if (segs[0] === 'magazine' && segs[1]) {
    const a = MAGAZINE.find((x) => x.id === segs[1]);
    if (!a) return page('找不到這篇文章', DEFAULT_DESC, '', null, 404);
    const ld = { '@context': 'https://schema.org', '@type': 'Article', headline: a.titleZh, inLanguage: 'zh-Hant-TW', articleBody: a.bodyZh, publisher: { '@type': 'Organization', name: NAME } };
    return page(a.titleZh, a.bodyZh, `<p>${esc(a.bodyZh)}</p><p lang="en">${esc(a.bodyEn)}</p>`, ld);
  }

  if (segs[0] === 'night-markets' && segs[1]) {
    const m = NIGHT_MARKETS.find((x) => x.id === segs[1]);
    if (!m) return page('找不到這個夜市', DEFAULT_DESC, '', null, 404);
    const stalls = db ? await db.all("SELECT name, desc_zh FROM places WHERE market_id = ? ORDER BY created_at LIMIT 40", [m.id]).catch(() => []) : [];
    const desc = `${m.nameZh}（${m.nameEn}）營業時間${m.hours}，交通：${m.mrt}。必吃攤位與排隊熱點。`;
    return page(`${m.nameZh}必吃攤位`, desc, `<p>${esc(desc)}</p>${stalls.length ? `<ul>${stalls.map((s) => `<li>${esc(s.name)}${s.desc_zh ? '：' + esc(clip(s.desc_zh, 60)) : ''}</li>`).join('')}</ul>` : ''}`);
  }

  if (segs[0] === 'places') {
    const theme = THEMES.find((x) => x.id === params.get('theme'));
    const area = AREAS.find((x) => x.id === params.get('area'));
    const district = DISTRICTS[params.get('district')];
    const title = theme ? theme.titleZh : area ? `${area.nameZh}店家景點` : district ? `${district}店家景點` : '台北店家景點';
    return page(title, `${title}：營業時間、地址、捷運站與即時營業狀態。`);
  }

  if (segs[0] && segs[0].startsWith('@') && db) {
    const u = await db.first('SELECT username, display_name, bio, verified, banned_at FROM accounts WHERE username = ?', [segs[0].slice(1)]).catch(() => null);
    if (!u || u.banned_at) return page('找不到這位使用者', DEFAULT_DESC, '', null, 404);
    return page(`${u.display_name}（@${u.username}）`, u.bio || `${u.display_name} 在遊台北的串文。`);
  }

  if ((segs[0] === 't' || segs[0] === 'post') && segs[1] && db) {
    const t = await db.first(
      'SELECT t.content, t.hidden, a.username, a.display_name FROM threads t JOIN accounts a ON a.id = t.account_id WHERE t.id = ? AND a.banned_at IS NULL',
      [segs[1]],
    ).catch(() => null);
    if (!t || t.hidden) return page('找不到這則串文', DEFAULT_DESC, '', null, 404);
    return page(`${t.display_name}：「${clip(t.content, 30)}」`, t.content, `<p>${esc(t.content)}</p>`);
  }

  return page(NAME, DEFAULT_DESC);
}

function list(rows) {
  return `<ul>${rows.map(([href, name, note]) => `<li><a href="${esc(href)}">${esc(name)}</a>${note ? ' — ' + esc(note) : ''}</li>`).join('')}</ul>`;
}

function homeHtml() {
  const links = [
    ['/transit', '捷運公車即時到站'], ['/toilet', '附近公廁'], ['/rain', '下雨天去哪'], ['/night-markets', '夜市攤位'],
    ['/themes', '主題懶人包'], ['/magazine', '城市誌'], ['/sos', '緊急求助'], ['/tax-refund', '退稅與伴手禮'], ['/posts', '台北動態'],
  ];
  return `<p>${esc(DEFAULT_DESC)}</p><nav><ul>${links.map(([h, n]) => `<li><a href="${h}">${esc(n)}</a></li>`).join('')}</ul></nav>`
    + `<h2>熱門商圈</h2>${list(AREAS.map((a) => [`/places?area=${a.id}`, a.nameZh, a.nameEn]))}`;
}

function siteJsonLd() {
  return [
    { '@context': 'https://schema.org', '@type': 'Organization', name: NAME, url: SITE + '/', logo: SITE + '/icon-512.png' },
    { '@context': 'https://schema.org', '@type': 'WebSite', name: NAME, alternateName: ['遊台北', 'YoTaipei'], url: SITE + '/', inLanguage: 'zh-Hant-TW' },
    { '@context': 'https://schema.org', '@type': 'MobileApplication', name: NAME, operatingSystem: 'Android, Web', applicationCategory: 'TravelApplication', offers: { '@type': 'Offer', price: '0', priceCurrency: 'TWD' }, url: SITE + '/' },
  ];
}

/** 把 SEO 資訊寫進 index.html（HTMLRewriter 不能用時的字串版本，測試也用這個） */
export function injectSeo(html, seo, url) {
  const canonical = SITE + normalize(url.pathname) + (normalize(url.pathname) === '/places' ? url.search : '');
  const head = [
    `<title>${esc(seo.title)}</title>`,
    `<meta name="description" content="${esc(seo.description)}">`,
    `<link rel="canonical" href="${esc(canonical)}">`,
    `<meta property="og:type" content="website">`,
    `<meta property="og:site_name" content="${NAME}">`,
    `<meta property="og:title" content="${esc(seo.title)}">`,
    `<meta property="og:description" content="${esc(seo.description)}">`,
    `<meta property="og:url" content="${esc(canonical)}">`,
    `<meta property="og:image" content="${SITE}/og.png">`,
    `<meta property="og:image:width" content="1200">`,
    `<meta property="og:image:height" content="630">`,
    `<meta property="og:locale" content="zh_TW">`,
    `<meta name="twitter:card" content="summary_large_image">`,
    seo.status === 404 ? '<meta name="robots" content="noindex">' : '',
    seo.jsonLd ? `<script type="application/ld+json">${JSON.stringify(seo.jsonLd).replace(/</g, '\\u003c')}</script>` : '',
  ].join('\n    ');
  const body = `<main id="seo" class="seo"><h1>${esc(seo.heading)}</h1>${seo.html}<p><a href="/">遊台北首頁</a> · <a href="/about">關於</a> · <a href="/support">客服</a></p></main>`;
  return html
    .replace(/<title>[\s\S]*?<\/title>/i, '')
    .replace(/<meta name="description"[^>]*>/i, '')
    .replace(/<\/head>/i, `    ${head}\n</head>`)
    .replace(/<body([^>]*)>/i, `<body$1>\n${body}`);
}

export async function sitemap(db) {
  const urls = [
    '/', '/explore', '/posts', '/transit', '/essentials', '/rain', '/themes', '/magazine', '/night-markets', '/sos', '/help-card',
    '/tax-refund', '/departure', '/wheel', '/gacha', '/download', '/map', '/nearby', '/radio', '/about', '/changelog', '/support', '/privacy', '/terms',
    ...FACILITY_TYPES.map((f) => `/${f}`),
    ...MAGAZINE.map((a) => `/magazine/${a.id}`),
    ...NIGHT_MARKETS.map((m) => `/night-markets/${m.id}`),
    ...THEMES.map((th) => `/places?theme=${th.id}`),
    ...AREAS.map((a) => `/places?area=${a.id}`),
    ...Object.keys(DISTRICTS).map((d) => `/places?district=${d}`),
  ];
  const places = db ? (await loadPlaces(db).catch(() => [])).filter((p) => p.category !== 'stall' && !p.market_id) : [];
  // lastmod 只寫真的知道的日期；每天都寫「今天」的話 Google 會整份忽略
  const row = (loc, lastmod, priority) => `<url><loc>${esc(SITE + loc)}</loc>${lastmod ? `<lastmod>${lastmod}</lastmod>` : ''}<priority>${priority}</priority></url>`;
  const body = [
    ...urls.map((u) => row(u, null, u === '/' ? '1.0' : '0.7')),
    ...places.map((p) => row(`/place/${encodeURIComponent(p.id)}`, isoDay(p.updated_at), '0.6')),
  ];
  return `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${body.join('\n')}\n</urlset>\n`;
}

function isoDay(v) {
  const d = new Date(typeof v === 'number' || /^\d+$/.test(String(v)) ? Number(v) : String(v || ''));
  return Number.isNaN(d.getTime()) ? null : d.toISOString().slice(0, 10);
}

export function robots() {
  return `User-agent: *\nAllow: /\nDisallow: /api/\nDisallow: /admin\nDisallow: /settings\nDisallow: /notifications\nDisallow: /compose\n\nSitemap: ${SITE}/sitemap.xml\n`;
}
