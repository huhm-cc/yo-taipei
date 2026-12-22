// 營業時間解析：支援 OSM opening_hours 常見寫法與中文「09:00–18:00（週一休）」寫法
// isOpenAt：true（營業中）/ false（休息中）/ null（無法判斷）
// hoursStatus：再加上幾點打烊、下次什麼時候開
// weekTable：週一到週日每天的營業時間，給地點頁顯示

const DAYS = ['Su', 'Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa'];
const ZH_DAYS = { 日: 0, 天: 0, 一: 1, 二: 2, 三: 3, 四: 4, 五: 5, 六: 6 };
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const ALL = [0, 1, 2, 3, 4, 5, 6];
const DAY_MIN = 1440;

function taipei(ms) {
  const d = new Date(ms + 8 * 3600_000);
  return { day: d.getUTCDay(), min: d.getUTCHours() * 60 + d.getUTCMinutes(), month: d.getUTCMonth() };
}

function parseRanges(text) {
  const out = [];
  const re = /(\d{1,2})[:：](\d{2})\s*[-–—~～〜至到]\s*(\d{1,2})[:：](\d{2})/g;
  let m;
  while ((m = re.exec(text))) {
    const s = Number(m[1]) * 60 + Number(m[2]);
    let e = Number(m[3]) * 60 + Number(m[4]);
    if (e <= s) e += DAY_MIN;
    out.push([s, e]);
  }
  return out;
}

const overlaps = (a, b) => a.some(([s, e]) => b.some(([x, y]) => s < y && x < e));
const sortRanges = (r) => r.slice().sort((a, b) => a[0] - b[0]);

// ---------- OSM ----------
const DAY = '(?:Mo|Tu|We|Th|Fr|Sa|Su)';
const SEL_RE = new RegExp(`^((?:(?:PH|SH|${DAY})(?:\\[[^\\]]*\\])?(?:\\s*-\\s*${DAY})?\\s*(?:,\\s*|(?=[\\s:;\\d]|$|off|closed)))+)\\s*:?\\s*`);
const SPLIT_RE = new RegExp(`(?<=\\d|off|closed|\\+)\\s*,\\s*(?=(?:PH|SH|${DAY})(?![a-z]))`);
const MONTH_RE = new RegExp(`^(${MONTHS.join('|')})(?:\\s*\\d{0,2})?(?:\\s*-\\s*(${MONTHS.join('|')})(?:\\s*\\d{0,2})?)?\\s*:?\\s*`);

function osmDays(sel) {
  const set = new Set();
  let nth = false;
  for (const p of sel.split(/[,\s]+/).map((x) => x.trim()).filter(Boolean)) {
    if (/^(PH|SH)/.test(p)) continue;
    if (/\[/.test(p)) { nth = true; continue; }
    const m = new RegExp(`^(${DAY})(?:-(${DAY}))?$`).exec(p);
    if (!m) return null;
    const a = DAYS.indexOf(m[1]);
    const b = m[2] ? DAYS.indexOf(m[2]) : a;
    for (let i = a; ; i = (i + 1) % 7) { set.add(i); if (i === b) break; }
  }
  return { days: [...set], nth };
}

function parseOsm(text, month) {
  const week = Array.from({ length: 7 }, () => null); // null = 沒提到
  let any = false;
  let named = false; // 有指定星期：沒提到的就是休息
  let last = null;
  for (const block of text.split(';')) {
    for (let rule of block.split(SPLIT_RE).map((s) => s.trim()).filter(Boolean)) {
      const mm = MONTH_RE.exec(rule);
      if (mm) {
        const a = MONTHS.indexOf(mm[1]);
        const b = mm[2] ? MONTHS.indexOf(mm[2]) : a;
        const inside = a <= b ? month >= a && month <= b : month >= a || month <= b;
        if (!inside) continue;
        rule = rule.slice(mm[0].length);
      }
      const m = SEL_RE.exec(rule);
      let days;
      let rest = rule;
      if (m) {
        const d = osmDays(m[1].replace(/\s*-\s*/g, '-'));
        if (!d) continue;
        if (!d.days.length) continue; // 只有國定假日或「每月第幾個星期幾」：不影響平常的日子
        days = d.days;
        rest = rule.slice(m[0].length);
      } else days = last || ALL;
      if (/^(off|closed)/i.test(rest.trim())) { for (const d of days) week[d] = []; any = true; if (m) named = true; continue; }
      const ranges = /^(24\/7|00:00-24:00)$/.test(rest.trim()) ? [[0, DAY_MIN]] : parseRanges(rest);
      if (m) { last = days; if (days.length < 7) named = true; }
      if (!ranges.length) continue;
      for (const d of days) {
        // 後面的規則取代前面的；不重疊的時段（中午＋晚上分兩條寫）視為同一天的兩段
        const cur = week[d];
        week[d] = cur && cur.length && !overlaps(cur, ranges) ? cur.concat(ranges) : ranges.slice();
      }
      any = true;
    }
  }
  if (!any) return null;
  if (named) for (let d = 0; d < 7; d++) if (week[d] === null) week[d] = [];
  return { week: week.map((x) => (x ? sortRanges(x) : x)) };
}

// ---------- 中文 ----------
const ZD = '[一二三四五六日天末]';
const ZW = '(?:週|周|星期|禮拜)';
const ZH_SEL = `(?:每日|每天|平日|假日|例假日|每?${ZW}${ZD}(?:\\s*(?:[、,，及和與~～至到–-]|${ZW}|${ZD}))*)`;

function zhDays(s) {
  if (/每日|每天/.test(s)) return ALL.slice();
  const set = new Set();
  if (/平日/.test(s)) [1, 2, 3, 4, 5].forEach((d) => set.add(d));
  if (/假日/.test(s)) [0, 6].forEach((d) => set.add(d));
  const t = s.replace(/[週周]|星期|禮拜|每|\s|平日|例?假日/g, '').replace(/末/g, '六日');
  for (let i = 0; i < t.length; i++) {
    if (!(t[i] in ZH_DAYS)) continue;
    const a = ZH_DAYS[t[i]];
    if (/[~～至到–-]/.test(t[i + 1] || '') && t[i + 2] in ZH_DAYS) {
      const b = ZH_DAYS[t[i + 2]];
      for (let d = a; ; d = (d + 1) % 7) { set.add(d); if (d === b) break; }
      i += 2;
    } else set.add(a);
  }
  return [...set];
}

function parseZh(text) {
  if (/^(約\s*)?(全天|24\s*小時)(?!\s*(公休|休))/.test(text)) return { always: true };
  const week = Array.from({ length: 7 }, () => null);
  const outside = text.replace(/[（(][^）)]*[）)]/g, ' ');
  const RANGE = '\\d{1,2}[:：]\\d{2}\\s*[-–—~～〜至到]\\s*\\d{1,2}[:：]\\d{2}';
  const re = new RegExp(`(${ZH_SEL})?\\s*[:：]?\\s*(?:約\\s*)?(${RANGE}(?:\\s*[、,，及和;；/／]\\s*${RANGE})*)`, 'g');
  let any = false;
  let named = false;
  for (const m of outside.matchAll(re)) {
    const days = m[1] ? zhDays(m[1]) : ALL;
    const ranges = parseRanges(m[2]);
    if (!ranges.length || !days.length) continue;
    if (m[1] && days.length < 7) named = true;
    for (const d of days) {
      const cur = week[d];
      week[d] = cur && !overlaps(cur, ranges) ? cur.concat(ranges) : ranges.slice();
    }
    any = true;
  }
  if (!any) return /24\s*小時|全天開放/.test(outside) ? { always: true } : null;
  if (named) for (let d = 0; d < 7; d++) if (week[d] === null) week[d] = [];
  // 「週六至 20:30」：那幾天的打烊時間不同
  for (const m of text.matchAll(new RegExp(`(${ZW}${ZD}(?:\\s*[、,，及和]?\\s*(?:${ZW})?${ZD})*)\\s*(?:延長)?至\\s*(\\d{1,2})[:：](\\d{2})`, 'g'))) {
    const end = Number(m[2]) * 60 + Number(m[3]);
    for (const d of zhDays(m[1])) {
      const r = week[d];
      if (!r?.length) continue;
      const [s] = r[r.length - 1];
      week[d] = [...r.slice(0, -1), [s, end <= s ? end + DAY_MIN : end]];
    }
  }
  // 「週一休」「週一、三公休」「週一全天休館」
  for (const m of text.matchAll(new RegExp(`(每?${ZW}${ZD}(?:\\s*(?:[、,，及和與~～至到–-]|${ZW}|${ZD}))*)\\s*(?:全天|整天|全日|固定|例行|維修)?\\s*(?:公休|店休|休館|休園|休息|休市|不營業|暫停|休)`, 'g'))) {
    for (const d of zhDays(m[1])) week[d] = [];
  }
  return { week: week.map((x) => (x ? sortRanges(x) : x)) };
}

const cache = new Map();
/** 解析成每天的營業區段（分鐘），null = 無法解析 */
export function parseHours(raw, ms = Date.now()) {
  if (!raw) return null;
  const text = String(raw).trim();
  const { month } = taipei(ms);
  const key = `${month}|${text}`;
  if (cache.has(key)) return cache.get(key);
  let out;
  if (/^(24\/7|Open 24h)/i.test(text)) out = { always: true };
  else if (/[\u4e00-\u9fa5]/.test(text)) out = parseZh(text);
  else out = parseOsm(text, month);
  if (cache.size > 5000) cache.clear();
  cache.set(key, out);
  return out;
}

export function isOpenAt(raw, ms = Date.now()) {
  const p = parseHours(raw, ms);
  if (!p) return null;
  if (p.always) return true;
  const { day, min } = taipei(ms);
  const today = p.week[day];
  const yesterday = p.week[(day + 6) % 7];
  if (today && today.some(([s, e]) => min >= s && min < e)) return true;
  if (yesterday && yesterday.some(([, e]) => e > DAY_MIN && min < e - DAY_MIN)) return true;
  return today === null ? null : false;
}

const hhmm = (m) => `${String(Math.floor((m % DAY_MIN) / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;

/**
 * 現在的狀態：{ open, until, soon, nextDay, nextTime }
 *   until：營業中時，今天幾點打烊；soon：一小時內打烊
 *   nextDay／nextTime：休息中時，下次開門是幾天後（0 = 今天）幾點
 */
export function hoursStatus(raw, ms = Date.now()) {
  const open = isOpenAt(raw, ms);
  const out = { open, until: null, soon: false, nextDay: null, nextTime: null };
  const p = parseHours(raw, ms);
  if (!p || p.always || open === null) return out;
  const { day, min } = taipei(ms);
  if (open) {
    const spans = [
      ...(p.week[day] || []),
      ...(p.week[(day + 6) % 7] || []).map(([s, e]) => [s - DAY_MIN, e - DAY_MIN]),
      ...(p.week[(day + 1) % 7] || []).map(([s, e]) => [s + DAY_MIN, e + DAY_MIN]),
    ].sort((a, b) => a[0] - b[0]);
    let end = min;
    for (let grown = true; grown;) { // 接續的時段（例如跨午夜）連起來算
      grown = false;
      for (const [s, e] of spans) if (s <= end && e > end) { end = e; grown = true; }
    }
    if (end - min < DAY_MIN) { out.until = end % DAY_MIN === 0 ? '24:00' : hhmm((end + DAY_MIN) % DAY_MIN); out.soon = end - min <= 60; }
    return out;
  }
  for (let i = 0; i < 7; i++) {
    const r = (p.week[(day + i) % 7] || []).find(([s]) => i > 0 || s > min);
    if (r) { out.nextDay = i; out.nextTime = hhmm(r[0]); break; }
  }
  return out;
}

/** 週一到週日的營業時間文字；'' = 公休、null = 沒有資料；整個無法解析回傳 null */
export function weekTable(raw, ms = Date.now()) {
  const p = parseHours(raw, ms);
  if (!p) return null;
  if (p.always) return Array.from({ length: 7 }, () => '24h');
  return [1, 2, 3, 4, 5, 6, 0].map((d) => {
    const r = p.week[d];
    if (r === null) return null;
    return r.map(([s, e]) => (s === 0 && e === DAY_MIN ? '24h' : `${hhmm(s)}–${e === DAY_MIN ? '24:00' : hhmm(e)}`)).join('、');
  });
}
