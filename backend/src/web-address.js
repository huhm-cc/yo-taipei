// 免費查門牌：店家官網 → Wikidata → Nominatim → DuckDuckGo 搜尋結果（不需要任何付費 API）
const UA = { 'user-agent': 'Mozilla/5.0 (compatible; YoTaipei/1.0; +https://yotp.huhm.cc)', 'accept-language': 'zh-TW,zh;q=0.9' };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// 台灣地址：（郵遞區號）縣市 區 路街（段）（巷）（弄）號（樓）
const ADDR_RE = /(?:\d{3,6})?\s*((?:臺|台)(?:北|中|南|東)[市縣]|新北市|桃園市|基隆市|高雄市|新竹[市縣]|[\u4e00-\u9fa5]{2}[縣市])\s*([\u4e00-\u9fa5]{1,3}[區鄉鎮市])\s*([\u4e00-\u9fa5\d０-９]{1,12}?(?:路|街|大道)(?:[一二三四五六七八九十\d]+段)?(?:\d+巷)?(?:\d+弄)?(?:\d+(?:之\d+)?號)(?:\d+樓(?:之\d+)?)?)/g;

const toHalf = (s) => s.replace(/[０-９]/g, (c) => String.fromCharCode(c.charCodeAt(0) - 0xfee0));
export function findAddresses(text) {
  const out = [];
  const t = toHalf(String(text || '').replace(/<[^>]+>/g, ' ').replace(/&nbsp;|\s+/g, ' '));
  for (const m of t.matchAll(ADDR_RE)) out.push(`${m[1]}${m[2]}${m[3]}`.replace(/\s/g, ''));
  return [...new Set(out)];
}

/** 地址要跟已知的區或路對得上才採用，避免抓到別家的地址 */
function plausible(addr, hint) {
  if (!hint) return true;
  const norm = (s) => s.replace(/臺/g, '台');
  const a = norm(addr);
  if (hint.district && !a.includes(norm(hint.district))) return false;
  if (hint.road && !a.includes(norm(hint.road).replace(/（附近）/, ''))) return false;
  return true;
}

async function get(url, ms = 12000) {
  const r = await fetch(url, { headers: UA, redirect: 'follow', signal: AbortSignal.timeout(ms) });
  if (!r.ok) return '';
  return (await r.text()).slice(0, 400_000);
}

export async function fromWebsite(url, hint) {
  if (!/^https?:\/\//.test(url || '') || /facebook\.com|instagram\.com/.test(url)) return null;
  try { return findAddresses(await get(url)).find((a) => plausible(a, hint)) || null; } catch { return null; }
}

export async function fromWikidata(qid) {
  if (!/^Q\d+$/.test(qid || '')) return null;
  try {
    const j = JSON.parse(await get(`https://www.wikidata.org/wiki/Special:EntityData/${qid}.json`));
    const claims = j.entities?.[qid]?.claims?.P6375 || [];
    const v = claims.map((c) => c.mainsnak?.datavalue?.value).find((x) => x?.language?.startsWith('zh')) || claims[0]?.mainsnak?.datavalue?.value;
    return v?.text ? findAddresses(v.text)[0] || v.text : null;
  } catch { return null; }
}

let lastDdg = 0;
export async function fromSearch(name, hint) {
  const wait = lastDdg + 4000 - Date.now();
  if (wait > 0) await sleep(wait);
  lastDdg = Date.now();
  const q = `${name} ${hint?.district || hint?.city || '台北'} 地址`;
  try {
    const html = await get(`https://html.duckduckgo.com/html/?q=${encodeURIComponent(q)}&kl=tw-tzh`);
    // 只看搜尋結果的標題與摘要
    const snippets = [...html.matchAll(/class="result__(?:snippet|title)"[^>]*>([\s\S]*?)<\/a>/g)].map((m) => m[1]).join(' ');
    const list = findAddresses(snippets).filter((a) => plausible(a, hint));
    if (!list.length) return null;
    // 出現最多次的那個
    const count = new Map();
    for (const a of findAddresses(snippets)) count.set(a, (count.get(a) || 0) + 1);
    return list.sort((a, b) => (count.get(b) || 0) - (count.get(a) || 0))[0];
  } catch { return null; }
}

/** 依序嘗試各來源，回傳 { address, via } 或 null */
export async function lookupAddress({ name, website, wikidata, hint }) {
  let a = await fromWebsite(website, hint);
  if (a) return { address: a, via: 'website' };
  a = await fromWikidata(wikidata);
  if (a) return { address: a, via: 'wikidata' };
  a = await fromSearch(name, hint);
  if (a) return { address: a, via: 'search' };
  return null;
}

/** 上網查是不是已經歇業：搜尋結果裡同一段同時出現店名和「永久停業／已歇業…」才算 */
export async function looksClosed(name, area) {
  const wait = lastDdg + 4000 - Date.now();
  if (wait > 0) await sleep(wait);
  lastDdg = Date.now();
  try {
    const html = await get(`https://html.duckduckgo.com/html/?q=${encodeURIComponent(`"${name}" ${area || '台北'} 歇業`)}&kl=tw-tzh`);
    const parts = [...html.matchAll(/class="result__(?:snippet|title)"[^>]*>([\s\S]*?)<\/a>/g)].map((m) => m[1].replace(/<[^>]+>/g, ''));
    const key = name.replace(/\s+/g, '');
    const hit = parts.find((p) => p.replace(/\s+/g, '').includes(key) && /永久停業|已歇業|結束營業|熄燈|停止營業|歇業了|已關閉|吹熄燈號/.test(p) && !/暫停營業|暫時|整修|搬遷|遷移|新址/.test(p));
    return hit ? hit.slice(0, 200) : null;
  } catch { return null; }
}
