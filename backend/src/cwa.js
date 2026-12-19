// 中央氣象署（CWA）Open Data 同步：每 10 分鐘由 Cron Worker 呼叫
//   預報：F-D0047-061 臺北市鄉鎮天氣預報（未來 3 天逐 3 小時）
//   觀測：O-A0001-001 自動氣象站即時觀測
// 解析器同時支援 2024 年後的新版 JSON（Locations/Location/WeatherElement/ElementValue）
// 與舊版（locations/location/weatherElement/elementValue）格式。
import { createDb } from './turso.js';
import { DISTRICT_BY_ZH, DISTRICT_IDS, DISTRICT_ZH, now } from './util.js';
import { describeWeather } from './weather-codes.js';

const CWA_BASE = 'https://opendata.cwa.gov.tw/api/v1/rest/datastore';

const pick = (o, ...keys) => {
  if (!o || typeof o !== 'object') return undefined;
  for (const k of keys) if (o[k] !== undefined) return o[k];
  return undefined;
};
const arr = (v) => (Array.isArray(v) ? v : v ? [v] : []);

/** 解析 CWA 時間字串為 epoch ms（無時區的視為台北時間） */
export function parseCwaTime(s) {
  if (!s) return null;
  const str = String(s).trim();
  if (/[zZ]|[+-]\d{2}:?\d{2}$/.test(str)) {
    const t = Date.parse(str.replace(' ', 'T'));
    return Number.isFinite(t) ? t : null;
  }
  const t = Date.parse(str.replace(' ', 'T') + '+08:00');
  return Number.isFinite(t) ? t : null;
}

const num = (v) => {
  if (v === null || v === undefined || v === '') return null;
  const n = Number(v);
  if (!Number.isFinite(n) || n <= -90) return null; // CWA 以 -99 / -999 表示無資料
  return n;
};

// 舊版 elementName → 新版欄位
const OLD_ELEMENT_MAP = {
  T: 'Temperature', AT: 'ApparentTemperature', RH: 'RelativeHumidity', Td: 'DewPoint',
  PoP6h: 'ProbabilityOfPrecipitation', PoP12h: 'ProbabilityOfPrecipitation', PoP3h: 'ProbabilityOfPrecipitation',
  WS: 'WindSpeed', WD: 'WindDirection', CI: 'ComfortIndex', Wx: 'Weather', WeatherDescription: 'WeatherDescription',
};

function normalizeElementValues(elementName, values) {
  // 新版：[{ Temperature: "25" }] 或 [{ Weather: "多雲", WeatherCode: "04" }]
  const vs = arr(values);
  if (vs.length && vs[0] && typeof vs[0] === 'object' && !('value' in vs[0])) {
    return Object.assign({}, ...vs);
  }
  // 舊版：[{ value: "25", measures: "攝氏度" }]
  const field = OLD_ELEMENT_MAP[elementName] || elementName;
  const v0 = vs[0]?.value;
  const v1 = vs[1]?.value;
  if (field === 'Weather') return { Weather: v0, WeatherCode: v1 };
  if (field === 'ComfortIndex') return { ComfortIndex: v0, ComfortIndexDescription: v1 };
  if (field === 'WindSpeed') {
    // 舊版 WS：value[0] 為蒲福風級、value[1] 為 m/s（依 measures 判斷）
    const ms = vs.find((x) => /公尺|m\/s/.test(x?.measures || ''));
    return { WindSpeed: ms ? ms.value : v0 };
  }
  return { [field]: v0 };
}

/**
 * 將 F-D0047-061 回應整理成 { [districtId]: { locationName, series: { field: [{start,end,value}] } } }
 */
export function parseForecast(data) {
  const records = pick(data, 'records', 'Records') || {};
  const groups = arr(pick(records, 'Locations', 'locations'));
  const out = {};
  for (const g of groups) {
    for (const loc of arr(pick(g, 'Location', 'location'))) {
      const name = pick(loc, 'LocationName', 'locationName');
      const id = DISTRICT_BY_ZH[name];
      if (!id) continue;
      const series = {};
      for (const el of arr(pick(loc, 'WeatherElement', 'weatherElement'))) {
        const elName = pick(el, 'ElementName', 'elementName');
        for (const t of arr(pick(el, 'Time', 'time'))) {
          const startStr = pick(t, 'StartTime', 'startTime', 'DataTime', 'dataTime');
          const endStr = pick(t, 'EndTime', 'endTime');
          const start = parseCwaTime(startStr);
          const end = parseCwaTime(endStr);
          if (start === null) continue;
          const vals = normalizeElementValues(elName, pick(t, 'ElementValue', 'elementValue'));
          for (const [field, value] of Object.entries(vals)) {
            if (value === undefined || value === null || value === '' || value === ' ') continue;
            (series[field] ||= []).push({ start, end, startStr, endStr, value });
          }
        }
      }
      for (const k of Object.keys(series)) series[k].sort((a, b) => a.start - b.start);
      out[id] = { locationName: name, series };
    }
  }
  return out;
}

/** 取某欄位在時間 t 的值：優先找涵蓋 t 的區間，否則取最接近（不晚於 t 優先）的資料點 */
function valueAt(list, t) {
  if (!list || !list.length) return null;
  const covering = list.find((x) => x.end !== null && x.start <= t && t < x.end);
  if (covering) return covering;
  let best = null;
  for (const x of list) {
    if (x.start <= t) best = x;
    else { if (!best) best = x; break; }
  }
  return best;
}

export function buildSnapshot(entry, t = now()) {
  const s = entry.series;
  const weather = valueAt(s.Weather, t) || valueAt(s.WeatherCode, t);
  const codeEntry = valueAt(s.WeatherCode, t);
  const desc = describeWeather(codeEntry?.value, valueAt(s.Weather, t)?.value || null);
  const pop = valueAt(s.ProbabilityOfPrecipitation, t);
  const temp = valueAt(s.Temperature, t);
  const at = valueAt(s.ApparentTemperature, t);
  const rh = valueAt(s.RelativeHumidity, t);
  const ci = valueAt(s.ComfortIndex, t);
  const cid = valueAt(s.ComfortIndexDescription, t);
  const ws = valueAt(s.WindSpeed, t);

  // 未來時段：以天氣現象（或降雨機率）的區間當作時段
  const slots = (s.Weather || s.ProbabilityOfPrecipitation || s.Temperature || [])
    .filter((x) => (x.end ?? x.start + 3 * 3600_000) > t)
    .slice(0, 8);
  const forecast = slots.map((slot) => {
    const st = slot.start;
    const code = valueAt(s.WeatherCode, st)?.value;
    const wzh = valueAt(s.Weather, st)?.value;
    const d = describeWeather(code, wzh);
    return {
      start: new Date(st).toISOString(),
      end: slot.end ? new Date(slot.end).toISOString() : null,
      temperature: num(valueAt(s.Temperature, st)?.value),
      pop: num(valueAt(s.ProbabilityOfPrecipitation, st)?.value),
      weatherCode: d.code,
      weatherDesc: d.zh,
      weatherDescEn: d.en,
      category: d.category,
    };
  });

  return {
    temperature: num(temp?.value),
    apparentTemperature: num(at?.value),
    pop: num(pop?.value),
    humidity: num(rh?.value),
    comfortIndex: num(ci?.value),
    comfortDesc: cid?.value || null,
    weatherCode: desc.code,
    weatherDesc: desc.zh || null,
    windSpeed: num(ws?.value),
    forecastStart: weather?.startStr || pop?.startStr || null,
    forecastEnd: weather?.endStr || pop?.endStr || null,
    forecast,
  };
}

/** 解析 O-A0001-001 / O-A0003-001 觀測資料，回傳 { [districtId]: obs } */
export function parseObservations(data) {
  const records = pick(data, 'records', 'Records') || {};
  const stations = arr(pick(records, 'Station', 'station', 'location'));
  const byDistrict = {};
  for (const st of stations) {
    const geo = pick(st, 'GeoInfo', 'geoInfo') || {};
    let county = pick(geo, 'CountyName', 'countyName');
    let town = pick(geo, 'TownName', 'townName');
    if (!county) {
      // 舊版 parameter 陣列
      for (const p of arr(pick(st, 'parameter'))) {
        if (p.parameterName === 'CITY') county = p.parameterValue;
        if (p.parameterName === 'TOWN') town = p.parameterValue;
      }
    }
    if (county !== '臺北市' && county !== '台北市') continue;
    const id = DISTRICT_BY_ZH[town];
    if (!id) continue;
    const we = pick(st, 'WeatherElement', 'weatherElement') || {};
    let temp; let rh; let rain;
    if (Array.isArray(we)) {
      const get = (n) => we.find((x) => x.elementName === n)?.elementValue;
      temp = num(get('TEMP')); rh = num(get('HUMD')); rain = num(get('24R'));
      if (rh !== null && rh <= 1) rh = Math.round(rh * 100);
    } else {
      temp = num(pick(we, 'AirTemperature'));
      rh = num(pick(we, 'RelativeHumidity'));
      rain = num(pick(pick(we, 'Now') || {}, 'Precipitation'));
    }
    if (temp === null) continue;
    const obsTime = pick(pick(st, 'ObsTime', 'obsTime') || {}, 'DateTime', 'obsTime') || pick(st, 'time')?.obsTime || null;
    (byDistrict[id] ||= []).push({ station: pick(st, 'StationName', 'locationName'), temp, rh, rain, obsTime });
  }
  const out = {};
  for (const [id, list] of Object.entries(byDistrict)) {
    const avg = (xs) => (xs.length ? Math.round((xs.reduce((a, b) => a + b, 0) / xs.length) * 10) / 10 : null);
    out[id] = {
      temperature: avg(list.map((x) => x.temp)),
      humidity: avg(list.map((x) => x.rh).filter((x) => x !== null)),
      rainMm: list.map((x) => x.rain).filter((x) => x !== null).reduce((a, b) => Math.max(a, b), 0),
      station: list.map((x) => x.station).filter(Boolean).slice(0, 3).join('、'),
      obsTime: list[0].obsTime,
    };
  }
  return out;
}

async function fetchCwa(env, dataset, fetchImpl) {
  const url = `${CWA_BASE}/${dataset}?Authorization=${encodeURIComponent(env.CWA_API_KEY)}&format=JSON`;
  const resp = await fetchImpl(url, { headers: { accept: 'application/json' }, signal: AbortSignal.timeout(25_000) });
  if (!resp.ok) throw new Error(`CWA ${dataset} HTTP ${resp.status}`);
  const data = await resp.json();
  if (data.success === 'false' || data.success === false) throw new Error(`CWA ${dataset} 回應失敗`);
  return data;
}

/**
 * 主要同步流程：抓預報＋觀測 → UPSERT weather_cache → 寫同步紀錄
 */
export async function syncWeather(env, { fetchImpl = fetch, db = createDb(env) } = {}) {
  const started = now();
  if (!env.CWA_API_KEY) {
    await db.execute('INSERT INTO weather_sync_log (ran_at, status, districts, message) VALUES (?, ?, ?, ?)', [started, 'error', 0, 'CWA_API_KEY 未設定']);
    return { ok: false, message: 'CWA_API_KEY 未設定' };
  }
  const forecastDataset = env.CWA_FORECAST_DATASET || 'F-D0047-061';
  const obsDataset = env.CWA_OBS_DATASET || 'O-A0001-001';
  const messages = [];

  const [fRes, oRes] = await Promise.allSettled([
    fetchCwa(env, forecastDataset, fetchImpl),
    fetchCwa(env, obsDataset, fetchImpl),
  ]);

  const stmts = [];
  let forecastCount = 0;
  if (fRes.status === 'fulfilled') {
    const parsed = parseForecast(fRes.value);
    for (const [id, entry] of Object.entries(parsed)) {
      const s = buildSnapshot(entry, started);
      forecastCount++;
      stmts.push({
        sql: `INSERT INTO weather_cache (district_id, location_name, temperature, apparent_temperature, pop, humidity, comfort_index, comfort_desc, weather_code, weather_desc, wind_speed, forecast_start, forecast_end, forecast_json, source, updated_at)
              VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'cwa', ?)
              ON CONFLICT(district_id) DO UPDATE SET
                location_name = excluded.location_name, temperature = excluded.temperature,
                apparent_temperature = excluded.apparent_temperature, pop = excluded.pop, humidity = excluded.humidity,
                comfort_index = excluded.comfort_index, comfort_desc = excluded.comfort_desc,
                weather_code = excluded.weather_code, weather_desc = excluded.weather_desc, wind_speed = excluded.wind_speed,
                forecast_start = excluded.forecast_start, forecast_end = excluded.forecast_end,
                forecast_json = excluded.forecast_json, source = 'cwa', updated_at = excluded.updated_at`,
        args: [id, entry.locationName, s.temperature, s.apparentTemperature, s.pop, s.humidity, s.comfortIndex, s.comfortDesc, s.weatherCode, s.weatherDesc, s.windSpeed, s.forecastStart, s.forecastEnd, JSON.stringify(s.forecast), started],
      });
    }
    if (forecastCount < 12) messages.push(`預報只解析到 ${forecastCount} 區`);
  } else {
    messages.push(`預報失敗：${fRes.reason?.message || fRes.reason}`);
  }

  let obsCount = 0;
  if (oRes.status === 'fulfilled') {
    const obs = parseObservations(oRes.value);
    for (const [id, o] of Object.entries(obs)) {
      obsCount++;
      stmts.push({
        sql: 'UPDATE weather_cache SET obs_temperature = ?, obs_humidity = ?, obs_rain_mm = ?, obs_station = ?, obs_time = ? WHERE district_id = ?',
        args: [o.temperature, o.humidity === null ? null : Math.round(o.humidity), o.rainMm, o.station, o.obsTime, id],
      });
    }
  } else {
    messages.push(`觀測失敗：${oRes.reason?.message || oRes.reason}`);
  }

  const status = forecastCount === 12 && obsCount > 0 ? 'ok' : forecastCount > 0 ? 'partial' : 'error';
  stmts.push({
    sql: 'INSERT INTO weather_sync_log (ran_at, status, districts, message) VALUES (?, ?, ?, ?)',
    args: [started, status, forecastCount, messages.join('；') || `預報 ${forecastCount} 區、觀測 ${obsCount} 區`],
  });
  stmts.push({ sql: 'DELETE FROM weather_sync_log WHERE id <= (SELECT MAX(id) - 500 FROM weather_sync_log)' });

  await db.batch(stmts);
  return { ok: status !== 'error', status, forecastDistricts: forecastCount, observedDistricts: obsCount, messages, tookMs: now() - started };
}

/** 尚未設定 CWA 金鑰或尚未同步時，給前端的示範資料（source = demo） */
export function demoWeather(t = now()) {
  const hour = new Date(t + 8 * 3600_000).getUTCHours();
  const codes = ['01', '02', '04', '08', '22', '27', '03', '07'];
  return DISTRICT_IDS.map((id, i) => {
    const seed = (i * 37 + Math.floor(t / 3600_000)) % codes.length;
    const code = codes[seed];
    const d = describeWeather(code);
    const base = 18 + ((i * 7) % 6) + Math.round(4 * Math.sin(((hour - 8) / 24) * Math.PI * 2));
    const pop = d.category === 'rain' || d.category === 'thunder' ? 60 + (i % 4) * 10 : (i * 13) % 40;
    const forecast = Array.from({ length: 8 }, (_, k) => {
      const c = codes[(seed + k) % codes.length];
      const dd = describeWeather(c);
      const st = Math.floor(t / (3 * 3600_000)) * 3 * 3600_000 + k * 3 * 3600_000;
      return { start: new Date(st).toISOString(), end: new Date(st + 3 * 3600_000).toISOString(), temperature: base + ((k % 3) - 1), pop: dd.category === 'rain' || dd.category === 'thunder' ? 70 : 10 + k * 5, weatherCode: dd.code, weatherDesc: dd.zh, weatherDescEn: dd.en, category: dd.category };
    });
    return {
      district_id: id, location_name: DISTRICT_ZH[id], temperature: base, apparent_temperature: base + 1, pop, humidity: 70 + (i % 5) * 4,
      comfort_index: 22, comfort_desc: '舒適', weather_code: code, weather_desc: d.zh, wind_speed: 2 + (i % 3),
      forecast_start: null, forecast_end: null, obs_temperature: null, obs_humidity: null, obs_rain_mm: null, obs_station: null, obs_time: null,
      forecast_json: JSON.stringify(forecast), source: 'demo', updated_at: t,
    };
  });
}
