// 中央氣象署天氣現象代碼（Wx / WeatherCode）中英對照與像素動畫分類
export const WEATHER_CODES = {
  '01': ['晴', 'Sunny', 'sunny'],
  '02': ['晴時多雲', 'Sunny with Some Clouds', 'partly'],
  '03': ['多雲時晴', 'Partly Cloudy', 'partly'],
  '04': ['多雲', 'Cloudy', 'cloudy'],
  '05': ['多雲時陰', 'Cloudy to Overcast', 'cloudy'],
  '06': ['陰時多雲', 'Overcast with Clouds', 'cloudy'],
  '07': ['陰', 'Overcast', 'cloudy'],
  '08': ['多雲短暫雨', 'Cloudy with Brief Rain', 'rain'],
  '09': ['多雲時陰短暫雨', 'Cloudy to Overcast with Brief Rain', 'rain'],
  '10': ['陰時多雲短暫雨', 'Overcast with Brief Rain', 'rain'],
  '11': ['短暫雨', 'Brief Rain', 'rain'],
  '12': ['多雲時陰有雨', 'Cloudy to Overcast with Rain', 'rain'],
  '13': ['陰時多雲有雨', 'Overcast with Rain', 'rain'],
  '14': ['陰有雨', 'Overcast and Rainy', 'rain'],
  '15': ['多雲陣雨或雷雨', 'Cloudy with Showers or Thunderstorms', 'thunder'],
  '16': ['多雲時陰陣雨或雷雨', 'Cloudy to Overcast with Thunderstorms', 'thunder'],
  '17': ['陰時多雲陣雨或雷雨', 'Overcast with Showers or Thunderstorms', 'thunder'],
  '18': ['陰有陣雨或雷雨', 'Overcast with Thunderstorms', 'thunder'],
  '19': ['晴午後多雲局部雨', 'Sunny, Local Afternoon Rain', 'rain'],
  '20': ['多雲午後局部雨', 'Cloudy, Local Afternoon Rain', 'rain'],
  '21': ['晴午後局部雷陣雨', 'Sunny with Afternoon Thundershower', 'thunder'],
  '22': ['多雲午後局部雷陣雨', 'Cloudy with Afternoon Thundershower', 'thunder'],
  '23': ['多雲局部陣雨或霰', 'Cloudy with Local Showers or Graupel', 'snow'],
  '24': ['晴有霧', 'Sunny with Fog', 'fog'],
  '25': ['晴時多雲有霧', 'Partly Sunny with Fog', 'fog'],
  '26': ['多雲時晴有霧', 'Partly Cloudy with Fog', 'fog'],
  '27': ['多雲有霧', 'Cloudy with Fog', 'fog'],
  '28': ['陰有霧', 'Overcast with Fog', 'fog'],
  '29': ['多雲局部雨', 'Cloudy with Local Rain', 'rain'],
  '30': ['多雲時陰局部雨', 'Cloudy to Overcast with Local Rain', 'rain'],
  '31': ['多雲有霧有局部雨', 'Cloudy, Fog and Local Rain', 'rain'],
  '32': ['多雲時陰有霧有局部雨', 'Overcast, Fog and Local Rain', 'rain'],
  '33': ['多雲局部陣雨或雷雨', 'Cloudy with Local Thunderstorms', 'thunder'],
  '34': ['多雲時陰局部陣雨或雷雨', 'Overcast with Local Thunderstorms', 'thunder'],
  '35': ['多雲有陣雨或雷雨有霧', 'Cloudy, Thunderstorms and Fog', 'thunder'],
  '36': ['多雲時陰有陣雨或雷雨有霧', 'Overcast, Thunderstorms and Fog', 'thunder'],
  '37': ['多雲局部雨或雪有霧', 'Cloudy, Local Rain or Snow, Fog', 'snow'],
  '38': ['短暫陣雨有霧', 'Brief Showers with Fog', 'rain'],
  '39': ['有雨有霧', 'Rain with Fog', 'rain'],
  '41': ['有雷雨有霧', 'Thunderstorms with Fog', 'thunder'],
  '42': ['下雪', 'Snow', 'snow'],
};

// 片語翻譯（處理 CWA 綜合描述或未知代碼）。長詞優先。
const PHRASES = [
  ['午後雷陣雨', 'Afternoon Thundershower'],
  ['午後短暫雷陣雨', 'Brief Afternoon Thundershower'],
  ['雷陣雨', 'Thundershower'],
  ['陣雨或雷雨', 'Showers or Thunderstorms'],
  ['雷雨', 'Thunderstorms'],
  ['短暫陣雨', 'Brief Showers'],
  ['短暫雨', 'Brief Rain'],
  ['陣雨', 'Showers'],
  ['局部', 'Local '],
  ['午後', 'Afternoon '],
  ['晴時多雲', 'Sunny with Some Clouds'],
  ['多雲時晴', 'Partly Cloudy'],
  ['多雲時陰', 'Cloudy to Overcast'],
  ['陰時多雲', 'Overcast with Clouds'],
  ['多雲', 'Cloudy'],
  ['晴', 'Sunny'],
  ['陰', 'Overcast'],
  ['有霧', ' with Fog'],
  ['霧', 'Fog'],
  ['有雨', ' with Rain'],
  ['雨', 'Rain'],
  ['霰', 'Graupel'],
  ['雪', 'Snow'],
  ['或', ' or '],
  ['有', ' with '],
  ['時', ' to '],
];

export function translateWeatherZh(zh) {
  if (!zh) return '';
  let s = zh;
  let out = '';
  while (s.length) {
    const hit = PHRASES.find(([k]) => s.startsWith(k));
    if (hit) {
      out += (out && !out.endsWith(' ') && !hit[1].startsWith(' ') ? ' ' : '') + hit[1];
      s = s.slice(hit[0].length);
    } else {
      s = s.slice(1);
    }
  }
  return out.replace(/\s+/g, ' ').trim();
}

export function normalizeCode(code) {
  if (code === null || code === undefined || code === '') return null;
  const n = parseInt(String(code), 10);
  if (!Number.isFinite(n)) return null;
  return String(n).padStart(2, '0');
}

export function describeWeather(code, zhDesc) {
  const c = normalizeCode(code);
  const entry = c ? WEATHER_CODES[c] : null;
  const zh = zhDesc || entry?.[0] || '';
  const en = entry?.[1] || translateWeatherZh(zh) || 'Unknown';
  const category = entry?.[2] || guessCategory(zh);
  return { code: c, zh, en, category };
}

export function guessCategory(zh = '') {
  if (zh.includes('雷')) return 'thunder';
  if (zh.includes('雪') || zh.includes('霰')) return 'snow';
  if (zh.includes('雨')) return 'rain';
  if (zh.includes('霧')) return 'fog';
  if (zh.includes('陰') || zh === '多雲') return 'cloudy';
  if (zh.includes('多雲')) return 'partly';
  if (zh.includes('晴')) return 'sunny';
  return 'cloudy';
}
