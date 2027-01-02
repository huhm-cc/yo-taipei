// 英文網頁：/en、/en/guide/…、/en/place/…、/en/routes/…、/en/night-markets、/en/stories/…、/en/help-card
// 只列有英文名稱的地點；中文店名和地址一起顯示，方便拿給司機或店員看
import { MAGAZINE, NIGHT_MARKETS, HELP_PHRASES } from './guides.js';
import { SPOTS, TOPICS, MIN_ITEMS, spotDataEn, guideIndexEn, enItem, enName, spotOf, topicOf } from './guide-pages.js';
import { loadPlaces, distanceM, stationsFor } from './places.js';
import { getShopRow } from './shops.js';

const SITE = 'https://yotp.huhm.cc';
const DESC = 'A free, Taiwan-made guide to Taipei: food, cafes, night markets, sights and hotels with addresses in Chinese to show your driver, opening hours and the nearest MRT station.';
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const clip = (s, n) => { const t = String(s || '').replace(/\s+/g, ' ').trim(); return t.length > n ? t.slice(0, n - 1) + '…' : t; };
const maps = (q) => `https://www.google.com/maps/search/?api=1&amp;query=${encodeURIComponent(q)}`;
const CREDIT = '<p class="note">Place data comes from <a href="https://www.openstreetmap.org/copyright" rel="nofollow">OpenStreetMap contributors</a>, Taiwan government open data and our users. Hours can change, so check before you go.</p>';

const MARKETS = {
  shilin: ['Jiantan Station, Exit 1', 'The biggest and best known. Go for fried chicken and games.'],
  raohe: ['Songshan Station, Exit 5', 'One straight street with a temple at the entrance, so it is hard to get lost.'],
  ningxia: ['Shuanglian Station, Exit 1, then a 10-minute walk', 'Short and almost all food. A good first night market.'],
  huaxi: ['Longshan Temple Station, Exit 1', 'An old covered street near Longshan Temple.'],
  nanjichang: ['Xiaonanmen Station, then a 15-minute walk', 'A neighbourhood market where mostly locals eat.'],
  linjiang: ['Xinyi Anhe Station, Exit 4', 'The closest one to Taipei 101.'],
  shida: ['Taipower Building Station, Exit 3', 'Student area with snacks and small clothes shops.'],
  gongguan: ['Gongguan Station, Exit 1', 'Next to National Taiwan University.'],
  yansan: ['Daqiaotou Station, Exit 1', 'Old-school food stalls along Yanping North Road.'],
  liaoning: ['Nanjing Fuxing Station, Exit 7', 'A small street of sit-down food stalls.'],
  jingmei: ['Jingmei Station, Exit 3', 'A local market in the south of the city.'],
};

// 路線：只寫站與站之間走得通的走法；market 的攤位從資料庫讀
export const ROUTES_EN = [
  {
    id: 'first-night', title: 'Your first night market evening', time: 'About 4 hours, from 17:00',
    desc: 'A one-evening Taipei route for first-time visitors: river sunset, Ningxia Night Market, then Raohe Night Market, all by MRT and on foot.',
    intro: 'Two night markets in one evening without a taxi. Come hungry and share each dish, because there are two markets to get through.',
    stops: [
      { name: 'Dadaocheng Wharf', zh: '大稻埕碼頭', text: 'Start by the river for sunset. The walk from Beimen Station takes you up Dihua Street, past old tea and fabric shops.', next: 'Walk east for about 20 minutes.' },
      { name: 'Ningxia Night Market', zh: '寧夏夜市', market: 'ningxia', text: 'A short market that is almost all food, which makes it an easy first one. Eat light here.', next: 'Walk about 10 minutes to Zhongshan Station, then take the green line (Songshan direction) to the last stop, Songshan.' },
      { name: 'Raohe Street Night Market', zh: '饒河街觀光夜市', market: 'raohe', text: 'Leave by Exit 5. Look at Ciyou Temple next to the entrance first, then walk the market from one end to the other.', next: 'Go back to Songshan Station. Trains stop running around midnight, so aim to leave by 23:00.' },
    ],
    tips: ['Carry cash. Many stalls do not take cards.', 'An EasyCard from any MRT station works on trains and buses.', 'Allergic to something? Show the stall the card on our <a href="/en/help-card">help cards page</a>.'],
  },
  {
    id: 'rainy-day', title: 'Rainy day, mostly indoors', time: 'About 4 hours, not on Mondays',
    desc: 'What to do in Taipei when it rains: a museum, an underground shopping street and a department store, with very little time outside.',
    intro: 'Rain is part of Taipei. This route uses the MRT and the underground streets, so you are outside for only a few minutes.',
    stops: [
      { name: 'National Taiwan Museum', zh: '國立臺灣博物館', text: 'Taiwan\'s oldest museum, a short walk from NTU Hospital Station. It is closed on Mondays.', next: 'Take the red line one stop north to Taipei Main Station.' },
      { name: 'Taipei Main Station', zh: '台北車站', text: 'Have lunch inside the station, then follow the signs underground to Zhongshan Metro Mall.', next: 'Walk north underground. You do not need an umbrella.' },
      { name: 'Zhongshan Metro Mall', zh: '中山地下街', text: 'An underground street that runs from Taipei Main Station past Zhongshan to Shuanglian.', next: 'Come up at Zhongshan Station.' },
      { name: 'Zhongshan shopping area', zh: '中山站', guide: 'zhongshan', text: 'Department stores sit right by the exits. If the rain stops, the lanes around Chifeng Street are full of small cafes.', next: 'Zhongshan Station is on the red and green lines.' },
    ],
    tips: ['Convenience stores sell umbrellas and light raincoats.', 'After heavy rain, skip hiking trails and river parks.'],
  },
  {
    id: 'old-taipei', title: 'Old Taipei in an afternoon', time: 'About 5 hours, not on Mondays',
    desc: 'Temples, red brick and tea shops: an afternoon route through the oldest parts of Taipei, from Longshan Temple to Dihua Street.',
    intro: 'The city grew from the river side. This route starts in Wanhua, the oldest part, and ends with sunset at Dadaocheng.',
    stops: [
      { name: 'Longshan Temple', zh: '艋舺龍山寺', text: 'One of the city\'s oldest temples, and still busy with people praying. Exit 1 of Longshan Temple Station.', next: 'Walk about 5 minutes.' },
      { name: 'Bopiliao Historic Block', zh: '剝皮寮歷史街區', text: 'A restored lane of brick shophouses. It is closed on Mondays.', next: 'Take the blue line one stop to Ximen.' },
      { name: 'The Red House, Ximending', zh: '西門紅樓', guide: 'ximen', text: 'A brick market building from 1908, next to the Ximending shopping streets. It is closed on Mondays.', next: 'Take the green line one stop to Beimen, then walk about 10 minutes.' },
      { name: 'Dihua Street', zh: '迪化街', guide: 'dadaocheng', text: 'Tea, dried goods and fabric shops in old shophouses, with cafes between them.', next: 'Walk about 10 minutes to the river.' },
      { name: 'Dadaocheng Wharf', zh: '大稻埕碼頭', text: 'Finish with the sunset. For dinner, Ningxia Night Market is about 20 minutes away on foot.' },
    ],
    tips: ['In a temple, it is fine to look around quietly. Ask before taking photos of people praying.', 'Shops on Dihua Street often close around 18:00 to 19:00.'],
  },
];

const crumbs = (items) => ({ '@context': 'https://schema.org', '@type': 'BreadcrumbList', itemListElement: items.map(([name, href], i) => ({ '@type': 'ListItem', position: i + 1, name, item: SITE + href })) });
const trailHtml = (items) => `<nav class="crumbs">${items.map(([n, h], i) => (i < items.length - 1 ? `<a href="${esc(h)}">${esc(n)}</a> / ` : esc(n))).join('')}</nav>`;
const station = (n) => (/station$/i.test(n) ? n : `${n} Station`);
const row = (items) => `<ul class="chips">${items.map(([h, n]) => `<li><a href="${esc(h)}">${esc(n)}</a></li>`).join('')}</ul>`;
const list = (rows) => `<ul>${rows.map(([h, n, note]) => `<li><a href="${esc(h)}">${esc(n)}</a>${note ? '. ' + esc(note) : ''}</li>`).join('')}</ul>`;
const cards = (items) => `<ol class="cards">${items.map((p) => `<li><h3><a href="/en/place/${encodeURIComponent(p.id)}">${esc(p.name)}</a></h3>`
  + `<p class="meta">${esc([p.type, p.mrt && `${p.mrt.m} m from ${station(p.mrt.name)}`].filter(Boolean).join(' · '))}</p>`
  + (p.desc ? `<p>${esc(clip(p.desc, 160))}</p>` : '')
  + `<p class="meta" lang="zh-Hant-TW">${esc([p.zh !== p.name && p.zh, p.address].filter(Boolean).join('　'))}</p>`
  + (p.hours ? `<p class="meta">${esc(p.hours)}</p>` : '') + '</li>').join('')}</ol>`;
const itemList = (items) => ({ '@context': 'https://schema.org', '@type': 'ItemList', numberOfItems: items.length, itemListElement: items.map((p, i) => ({ '@type': 'ListItem', position: i + 1, name: p.name, url: `${SITE}/en/place/${encodeURIComponent(p.id)}` })) });
const at = (spot) => (spot.kind === 'city' ? 'Taipei' : `${spot.en}, Taipei`);

function spotLinks(index, topic) {
  const part = (kind, title) => {
    const l = SPOTS.filter((s) => s.kind === kind && index[s.id]?.length && (!topic || index[s.id].includes(topic.id)));
    return l.length ? `<h2>${title}</h2>${row(l.map((s) => [`/en/guide/${s.id}${topic ? '/' + topic.id : ''}`, s.en]))}` : '';
  };
  return part('area', 'By neighbourhood') + part('district', 'By district');
}
const topicRow = (spot, ids) => row(ids.map((t) => [`/en/guide/${spot}/${t}`, TOPICS.find((x) => x.id === t).en]));

async function guide(segs, db, page) {
  const index = await guideIndexEn(db).catch(() => ({}));
  if (segs.length === 1) {
    return page('Taipei travel guide: food, cafes, sights and hotels', 'Taipei by neighbourhood and district: restaurants, cafes, desserts, sights and hotels with Chinese addresses, opening hours and the nearest MRT station.',
      `<p>Pick a topic or a neighbourhood. Every place has its Chinese name and address, so you can show it to a taxi driver.</p><h2>All of Taipei</h2>${topicRow('taipei', index.taipei || [])}${spotLinks(index)}<h2>Ready-made routes</h2>${list(ROUTES_EN.map((r) => [`/en/routes/${r.id}`, r.title, r.time]))}`, null, { alt: '/guide' });
  }
  const spot = SPOTS.find((s) => s.id === segs[1]);
  const ids = spot ? index[spot.id] || [] : [];
  const topic = segs[2] ? TOPICS.find((t) => t.id === segs[2]) : null;
  if (!ids.length || segs.length > 3 || (segs[2] && !(topic && ids.includes(topic.id)))) return page('We could not find this page', DESC, '<p><a href="/en/guide">See the Taipei guide</a></p>', null, { status: 404 });
  const data = await spotDataEn(db, spot);
  const topics = TOPICS.filter((t) => ids.includes(t.id));
  if (!topic) {
    const trail = [['Taipei guide', '/en/guide'], [spot.en, `/en/guide/${spot.id}`]];
    const html = trailHtml(trail) + topicRow(spot.id, ids) + topics.slice(0, 6).map((t) => `<h2>${esc(t.en)}</h2>${cards(data[t.id].slice(0, 5))}<p><a href="/en/guide/${spot.id}/${t.id}">See all: ${esc(t.en.toLowerCase())}</a></p>`).join('') + CREDIT;
    const names = topics.slice(0, 4).map((t) => t.en.toLowerCase()).join(', ');
    return page(`${at(spot)}: what to eat, see and do`, `What to do in ${at(spot)}: ${names}, with Chinese addresses, opening hours and the nearest MRT station.`, html, crumbs(trail), { alt: `/guide/${spot.id}` });
  }
  const items = data[topic.id];
  const trail = [['Taipei guide', '/en/guide'], [spot.en, `/en/guide/${spot.id}`], [topic.en, `/en/guide/${spot.id}/${topic.id}`]];
  const near = {};
  for (const p of items) if (p.mrt) near[p.mrt.name] = (near[p.mrt.name] || 0) + 1;
  const top = Object.entries(near).sort((a, b) => b[1] - a[1]).slice(0, 2).map(([n]) => station(n));
  const intro = `${items.length} places with an English name, such as ${items.slice(0, 3).map((p) => p.name).join(', ')}.${top.length ? ` The nearest MRT ${top.length > 1 ? 'stations are mostly' : 'station is mostly'} ${top.join(' and ')}.` : ''}`;
  const rest = ids.filter((t) => t !== topic.id);
  const html = trailHtml(trail) + `<p>${esc(intro)}</p>${cards(items)}${rest.length ? `<h2>More in ${esc(spot.en)}</h2>${topicRow(spot.id, rest)}` : ''}${spotLinks(index, topic)}${CREDIT}`;
  return page(`${topic.en} in ${at(spot)}`, `${topic.en} in ${at(spot)}: ${intro}`, html, [itemList(items), crumbs(trail)], { alt: `/guide/${spot.id}/${topic.id}` });
}

const stallsOf = async (db, id) => (db ? db.all("SELECT name, name_en FROM places WHERE market_id = ? AND closed = 0 AND name_en <> '' ORDER BY created_at LIMIT 20", [id]).catch(() => []) : []);
const stallHtml = (stalls) => (stalls.length ? `<p>Try: ${stalls.map((s) => `${esc(s.name_en)} <span lang="zh-Hant-TW">（${esc(s.name)}）</span>`).join(', ')}</p>` : '');

async function route(id, db, page) {
  const r = ROUTES_EN.find((x) => x.id === id);
  if (!r) return null;
  const index = db ? await guideIndexEn(db).catch(() => ({})) : {};
  const stops = [];
  for (const s of r.stops) {
    stops.push(`<li><h3>${esc(s.name)}</h3><p class="meta" lang="zh-Hant-TW">${esc(s.zh)}</p><p>${esc(s.text)}</p>${s.market ? stallHtml(await stallsOf(db, s.market)) : ''}`
      + (s.guide && index[s.guide]?.length ? `<p><a href="/en/guide/${s.guide}">Food and shops nearby</a></p>` : '')
      + `<p><a href="${maps(s.zh + ' 台北')}" rel="nofollow noopener">Open in Google Maps</a></p>${s.next ? `<p class="meta">Next: ${esc(s.next)}</p>` : ''}</li>`);
  }
  const trail = [['Taipei guide', '/en/guide'], ['Routes', '/en/routes'], [r.title, `/en/routes/${r.id}`]];
  return page(r.title, r.desc, `${trailHtml(trail)}<p>${esc(r.intro)}</p><p class="meta">${esc(r.time)}</p><ol class="cards">${stops.join('')}</ol><h2>Good to know</h2><ul>${r.tips.map((t) => `<li>${t}</li>`).join('')}</ul>`, crumbs(trail));
}

async function place(id, db, env, page) {
  const p = await db.first('SELECT * FROM places WHERE id = ?', [id]).catch(() => null) || await getShopRow(db, id).catch(() => null);
  if (!p) return null;
  const x = enItem(p, await stationsFor(env));
  const spot = spotOf(p);
  const topic = topicOf(p);
  const ids = spot ? (await guideIndexEn(db).catch(() => ({})))[spot.id] || [] : [];
  const facts = [['Chinese', x.zh], p.address && ['Address', p.address], x.hours && ['Hours', x.hours], p.phone && ['Phone', p.phone], x.mrt && ['MRT', `${station(x.mrt.name)}, ${x.mrt.m} m`]].filter(Boolean);
  const near = p.lat == null ? [] : (await loadPlaces(db).catch(() => [])).filter((o) => o.id !== p.id && !o.market_id && o.grp !== 'service' && enName(o))
    .map((o) => ({ o, d: distanceM(p.lat, p.lng, o.lat, o.lng) })).filter((o) => o.d !== null && o.d <= 600).sort((a, b) => a.d - b.d).slice(0, 8);
  const where = spot ? at(spot) : 'Taipei';
  const desc = x.desc || `${x.name} (${x.zh}) is a ${x.type.toLowerCase()} in ${where}.`;
  const html = `<p>${esc(desc)}</p><dl>${facts.map(([k, v]) => `<dt>${k}</dt><dd>${esc(v)}</dd>`).join('')}</dl>`
    + `<p><a class="btn" href="${maps(`${p.name} ${p.address || '台北'}`)}" rel="nofollow noopener">Open in Google Maps</a></p>`
    + (ids.length ? `<p><a href="/en/guide/${spot.id}${topic && ids.includes(topic.id) ? '/' + topic.id : ''}">More in ${esc(spot.en)}</a></p>` : '')
    + (near.length ? `<h2>Nearby</h2>${list(near.map(({ o, d }) => [`/en/place/${encodeURIComponent(o.id)}`, enName(o), `${d} m`]))}` : '') + CREDIT;
  return page(`${x.name}, ${where}`, desc, html, null, { alt: `/place/${encodeURIComponent(p.id)}`, noindex: !!p.closed || !enName(p) || !(x.desc || p.hours || p.website) });
}

export async function seoForEn(segs, db, env = {}) {
  const page = (title, description, html = '', jsonLd = null, more = {}) => ({ title: `${title} | YoTaipei`, description: clip(description, 160), heading: title, html, jsonLd, status: 200, lang: 'en', ...more });
  const [a, b] = segs;
  const missing = page('We could not find this page', DESC, '<p><a href="/en">Go to the home page</a></p>', null, { status: 404 });
  if (!a) {
    const index = db ? await guideIndexEn(db).catch(() => ({})) : {};
    const html = `<p>${esc(DESC)}</p>`
      + `<h2>Start with a route</h2>${list(ROUTES_EN.map((r) => [`/en/routes/${r.id}`, r.title, r.time]))}`
      + (index.taipei?.length ? `<h2>Find a place</h2>${topicRow('taipei', index.taipei)}` : '')
      + `<h2>Good to have</h2>${list([['/en/night-markets', 'Night markets', 'Hours and the MRT exit for 11 markets'], ['/en/help-card', 'Help cards', 'Show these to a driver, a clerk or a doctor'], ['/en/stories', 'Neighbourhood walks', 'Short reads about old streets and hot springs']])}`
      + spotLinks(index);
    return page('Taipei, made easy by people who live here', DESC, html, [{ '@context': 'https://schema.org', '@type': 'WebPage', name: 'YoTaipei', url: `${SITE}/en`, inLanguage: 'en', description: DESC }], { alt: '/' });
  }
  if (a === 'guide' && db) return guide(segs, db, page);
  if (a === 'place' && b && db && segs.length === 2) return (await place(b, db, env, page)) || missing;
  if (a === 'routes' && !b) return page('Taipei routes for a first visit', 'Ready-made Taipei routes by MRT and on foot: night markets, a rainy day and the old town.', list(ROUTES_EN.map((r) => [`/en/routes/${r.id}`, r.title, r.time])));
  if (a === 'routes' && segs.length === 2) return (await route(b, db, page)) || missing;
  if (a === 'night-markets' && !b) {
    const html = `<p>Most stalls open from late afternoon and close around midnight. Not sure where to start? Follow <a href="/en/routes/first-night">our first night market evening</a>.</p><ol class="cards">${NIGHT_MARKETS.map((m) => `<li><h3>${esc(m.nameEn)}</h3><p class="meta" lang="zh-Hant-TW">${esc(m.nameZh)}</p><p>${esc(MARKETS[m.id][1])}</p><p class="meta">${esc(m.hours.replace('約 ', 'About '))} · ${esc(MARKETS[m.id][0])}</p><p><a href="${maps(`${m.nameZh} 台北`)}" rel="nofollow noopener">Open in Google Maps</a></p></li>`).join('')}</ol>`;
    return page('Taipei night markets: hours and MRT exits', 'Eleven Taipei night markets with opening hours, the nearest MRT exit and what each one is good for.', html, null, { alt: '/night-markets' });
  }
  if (a === 'stories' && !b) return page('Neighbourhood walks in Taipei', 'Short reads about Taipei neighbourhoods, from Dihua Street to the Beitou hot springs.', list(MAGAZINE.map((m) => [`/en/stories/${m.id}`, m.titleEn])), null, { alt: '/magazine' });
  if (a === 'stories' && segs.length === 2) {
    const m = MAGAZINE.find((x) => x.id === b);
    if (!m) return missing;
    return page(m.titleEn, m.bodyEn, `<p>${esc(m.bodyEn)}</p><p><a href="/en/stories">More walks</a></p>`, { '@context': 'https://schema.org', '@type': 'Article', headline: m.titleEn, inLanguage: 'en', articleBody: m.bodyEn, publisher: { '@type': 'Organization', name: 'YoTaipei' } }, { alt: `/magazine/${m.id}` });
  }
  if (a === 'help-card' && !b) {
    const html = `<p>Show the Chinese line to a driver, a shop clerk or a nurse. In an emergency, call 119 for an ambulance or fire, and 110 for the police.</p><ol class="cards">${HELP_PHRASES.map((h) => `<li><h2 lang="zh-Hant-TW">${esc(h.zh)}</h2><p>${esc(h.en)}</p></li>`).join('')}</ol>`;
    return page('Help cards: Chinese phrases to show people', 'Chinese phrases for taxis, hospitals, allergies and getting lost in Taipei. Open the page and show your screen.', html, null, { alt: '/help-card' });
  }
  return missing;
}

/** sitemap 用的英文網址 */
export async function enUrls(db) {
  const index = db ? await guideIndexEn(db).catch(() => ({})) : {};
  return ['/en', '/en/guide', '/en/routes', '/en/night-markets', '/en/stories', '/en/help-card',
    ...ROUTES_EN.map((r) => `/en/routes/${r.id}`), ...MAGAZINE.map((m) => `/en/stories/${m.id}`),
    ...Object.entries(index).filter(([, t]) => t.length).flatMap(([s, t]) => [`/en/guide/${s}`, ...t.map((x) => `/en/guide/${s}/${x}`)])];
}

/** 中文頁有沒有對應的英文頁；沒有就回傳 null */
export async function enAlt(path, db) {
  if (['/', '/night-markets', '/help-card', '/guide', '/magazine'].includes(path)) return { '/': '/en', '/magazine': '/en/stories' }[path] || `/en${path}`;
  const s = path.split('/').filter(Boolean);
  if (s[0] === 'magazine' && MAGAZINE.some((m) => m.id === s[1])) return `/en/stories/${s[1]}`;
  if (s[0] !== 'guide' || !db) return null;
  const ids = (await guideIndexEn(db).catch(() => ({})))[s[1]] || [];
  return ids.length && (!s[2] || ids.includes(s[2])) ? `/en${path}` : null;
}
