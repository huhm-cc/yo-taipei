// 營業時間解析：支援 OSM opening_hours 常見寫法與中文「09:00–18:00（週一休）」寫法
// 回傳 true（營業中）/ false（休息中）/ null（無法判斷）

const DAYS = ['Su', 'Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa'];
const ZH_DAYS = { 日: 0, 天: 0, 一: 1, 二: 2, 三: 3, 四: 4, 五: 5, 六: 6 };

function taipeiNow(ms) {
  const d = new Date(ms + 8 * 3600_000);
  return { day: d.getUTCDay(), min: d.getUTCHours() * 60 + d.getUTCMinutes() };
}

function parseDaySpec(spec) {
  const set = new Set();
  for (const part of spec.split(',')) {
    const p = part.trim().replace(/\[.*?\]/, '');
    if (!p || p === 'PH') continue;
    const m = /^(Mo|Tu|We|Th|Fr|Sa|Su)(?:-(Mo|Tu|We|Th|Fr|Sa|Su))?$/.exec(p);
    if (!m) return null;
    const a = DAYS.indexOf(m[1]);
    const b = m[2] ? DAYS.indexOf(m[2]) : a;
    for (let i = a; ; i = (i + 1) % 7) { set.add(i); if (i === b) break; }
  }
  return set;
}

function parseRanges(text) {
  const out = [];
  const re = /(\d{1,2})[:：](\d{2})\s*[-–~～至到]\s*(\d{1,2})[:：](\d{2})/g;
  let m;
  while ((m = re.exec(text))) {
    const s = Number(m[1]) * 60 + Number(m[2]);
    let e = Number(m[3]) * 60 + Number(m[4]);
    if (e <= s) e += 24 * 60;
    out.push([s, e]);
  }
  return out;
}

/** 解析成每天的營業區段（分鐘），null = 無法解析 */
export function parseHours(raw) {
  if (!raw) return null;
  const text = String(raw).trim();
  if (/24\/7|全天|24\s*小時|Open 24h/i.test(text)) return { always: true };
  const week = Array.from({ length: 7 }, () => null); // null = 未指定
  let any = false;

  if (/(Mo|Tu|We|Th|Fr|Sa|Su)/.test(text) || (/^\d/.test(text) && !/[週周]|星期/.test(text))) {
    // OSM 格式：規則以 ; 分隔（也接受「, Fr-Sa ...」）
    const rules = text.split(/;|,\s*(?=(?:PH,)?(?:Mo|Tu|We|Th|Fr|Sa|Su)\b)/).map((s) => s.trim()).filter(Boolean);
    for (const rule of rules) {
      const m = /^((?:PH,)?(?:(?:Mo|Tu|We|Th|Fr|Sa|Su)(?:\[[^\]]*\])?(?:-(?:Mo|Tu|We|Th|Fr|Sa|Su))?,?\s*)+(?:,PH)?)\s*[;:]?\s*(.*)$/.exec(rule);
      let days; let rest;
      if (m) { days = parseDaySpec(m[1].replace(/\s+/g, '')); rest = m[2]; } else { days = new Set([0, 1, 2, 3, 4, 5, 6]); rest = rule; }
      if (!days) continue;
      if (/\[\d\]/.test(rule)) continue; // 每月第 N 週，太細不處理
      if (/^off|closed/i.test(rest.trim())) { for (const d of days) week[d] = []; any = true; continue; }
      const ranges = parseRanges(rest);
      if (!ranges.length) continue;
      for (const d of days) week[d] = (week[d] || []).concat(ranges);
      any = true;
    }
  } else {
    // 中文：時間區段套用到每天，再處理「週一休」
    const ranges = parseRanges(text);
    if (!ranges.length) return null;
    for (let d = 0; d < 7; d++) week[d] = ranges.slice();
    const off = /(?:週|星期|周)([一二三四五六日天、]+)(?:休|公休|休館|休息)/.exec(text);
    if (off) for (const ch of off[1]) if (ch in ZH_DAYS) week[ZH_DAYS[ch]] = [];
    any = true;
  }
  if (!any) return null;
  return { week };
}

export function isOpenAt(raw, ms = Date.now()) {
  const p = parseHours(raw);
  if (!p) return null;
  if (p.always) return true;
  const { day, min } = taipeiNow(ms);
  const today = p.week[day];
  const yesterday = p.week[(day + 6) % 7];
  if (today === null && yesterday === null) return null;
  if (today && today.some(([s, e]) => min >= s && min < e)) return true;
  if (yesterday && yesterday.some(([, e]) => e > 1440 && min < e - 1440)) return true;
  if (today === null) return null;
  return false;
}
