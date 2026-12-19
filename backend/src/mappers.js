// 資料庫列 → API JSON（camelCase，與 Kotlin @Serializable 模型一一對應）
import { splitTags } from './util.js';
import { describeWeather } from './weather-codes.js';

export const mapSpot = (r, { favorite = false, checkedIn = false } = {}) => ({
  id: r.id,
  districtId: r.district_id,
  category: r.category,
  nameZh: r.name_zh,
  nameEn: r.name_en,
  descZh: r.desc_zh || '',
  descEn: r.desc_en || '',
  addressZh: r.address_zh || '',
  addressEn: r.address_en || '',
  hoursZh: r.hours_zh || '',
  hoursEn: r.hours_en || '',
  transportZh: r.transport_zh || '',
  transportEn: r.transport_en || '',
  tags: splitTags(r.tags),
  indoor: !!r.indoor,
  lat: r.lat ?? null,
  lng: r.lng ?? null,
  icon: r.icon || 'pin',
  rating: r.rating ?? 0,
  priceLevel: r.price_level ?? 0,
  isFavorite: !!favorite,
  checkedIn: !!checkedIn,
});

export const mapPost = (r, userId) => ({
  id: r.id,
  nickname: r.nickname,
  title: r.title,
  content: r.content,
  districtId: r.district_id,
  tag: r.tag,
  sticker: r.sticker || null,
  imageUrl: r.image_url || null,
  spotId: r.spot_id || null,
  spotNameZh: r.spot_name_zh || null,
  spotNameEn: r.spot_name_en || null,
  likeCount: r.like_count ?? 0,
  commentCount: r.comment_count ?? 0,
  liked: !!r.liked,
  isMine: !!userId && r.user_id === userId,
  createdAt: r.created_at,
});

export const mapComment = (r, userId) => ({
  id: r.id,
  postId: r.post_id,
  nickname: r.nickname,
  content: r.content,
  isMine: !!userId && r.user_id === userId,
  createdAt: r.created_at,
});

export const mapCoupon = (r) => ({
  id: r.id,
  merchantZh: r.merchant_zh,
  merchantEn: r.merchant_en,
  districtId: r.district_id,
  spotId: r.spot_id || null,
  titleZh: r.title_zh,
  titleEn: r.title_en,
  descZh: r.desc_zh || '',
  descEn: r.desc_en || '',
  discountLabel: r.discount_label,
  validUntil: r.valid_until,
  stock: r.stock ?? 0,
  redeemed: !!r.code,
  code: r.code || null,
  redeemedAt: r.redeemed_at ?? null,
});

export const mapAd = (r, { includePrivate = false } = {}) => ({
  id: r.id,
  merchantName: r.merchant_name,
  districtId: r.district_id,
  category: r.category,
  headline: r.headline,
  description: r.description,
  imageUrl: r.image_url || null,
  linkUrl: r.link_url || null,
  phone: r.phone || null,
  offerText: r.offer_text || null,
  planDays: r.plan_days,
  status: r.status,
  startsAt: r.starts_at ?? null,
  endsAt: r.ends_at ?? null,
  impressions: r.impressions ?? 0,
  clicks: r.clicks ?? 0,
  createdAt: r.created_at,
  reviewNote: includePrivate ? r.review_note || null : null,
  contactEmail: includePrivate ? r.contact_email : null,
});

export const mapEvent = (r) => ({
  id: r.id,
  districtId: r.district_id,
  titleZh: r.title_zh,
  titleEn: r.title_en,
  descZh: r.desc_zh || '',
  descEn: r.desc_en || '',
  venueZh: r.venue_zh || '',
  venueEn: r.venue_en || '',
  startDate: r.start_date,
  endDate: r.end_date,
  tags: splitTags(r.tags),
});

export const mapItinerary = (r) => {
  let plan = null;
  try { plan = JSON.parse(r.plan_json); } catch { plan = { days: [] }; }
  return {
    id: r.id,
    title: r.title,
    days: r.days,
    companion: r.companion,
    interests: splitTags(r.interests),
    source: r.source,
    plan,
    createdAt: r.created_at,
    updatedAt: r.updated_at,
  };
};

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
