// 資料庫列 → API JSON
import { describeWeather } from './weather-codes.js';

export const mapWeather = (r) => {
  const d = describeWeather(r.weather_code, r.weather_desc);
  let forecast = [];
  try { forecast = JSON.parse(r.forecast_json || '[]'); } catch { forecast = []; }
  return {
    districtId: r.district_id,
    locationName: r.location_name,
    temperature: r.temperature ?? null,
    apparentTemperature: r.apparent_temperature ?? null,
    pop: r.pop ?? null,
    humidity: r.humidity ?? null,
    comfortIndex: r.comfort_index ?? null,
    comfortDesc: r.comfort_desc || null,
    weatherCode: d.code,
    weatherDesc: d.zh || null,
    weatherDescEn: d.en || null,
    category: d.category,
    windSpeed: r.wind_speed ?? null,
    obsTemperature: r.obs_temperature ?? null,
    obsHumidity: r.obs_humidity ?? null,
    obsRainMm: r.obs_rain_mm ?? null,
    obsStation: r.obs_station || null,
    obsTime: r.obs_time || null,
    forecast,
    source: r.source,
    updatedAt: r.updated_at,
  };
};
