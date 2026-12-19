package cc.huhm.yotaipei

import kotlinx.serialization.Serializable

// ============ 與 Cloudflare API 對應的資料模型（欄位名稱需與 backend/src/mappers.js 一致） ============

@Serializable
data class ErrorBody(val error: String = "", val code: String? = null)

@Serializable
data class District(
    val id: String,
    val nameZh: String,
    val nameEn: String,
    val lat: Double? = null,
    val lng: Double? = null,
)

@Serializable
data class MetroLineInfo(val id: String, val nameZh: String, val nameEn: String, val color: String)

@Serializable
data class Features(
    val ai: Boolean = false,
    val aiModel: String = "",
    val cwa: Boolean = false,
    val tdx: Boolean = false,
    val autoApproveAds: Boolean = false,
    val r2: Boolean = false,
)

@Serializable
data class Meta(
    val districts: List<District> = emptyList(),
    val postTags: List<String> = emptyList(),
    val stickers: List<String> = emptyList(),
    val companions: List<String> = emptyList(),
    val interests: List<String> = emptyList(),
    val adCategories: List<String> = emptyList(),
    val adPlans: List<Int> = listOf(7, 14, 30),
    val metroLines: List<MetroLineInfo> = emptyList(),
    val features: Features = Features(),
)

// ---------------- 氣象 ----------------
@Serializable
data class WeatherPeriod(
    val start: String = "",
    val end: String? = null,
    val temperature: Double? = null,
    val pop: Int? = null,
    val weatherCode: String? = null,
    val weatherDesc: String? = null,
    val weatherDescEn: String? = null,
    val category: String? = null,
)

@Serializable
data class DistrictWeather(
    val districtId: String,
    val locationName: String = "",
    val temperature: Double? = null,
    val apparentTemperature: Double? = null,
    val pop: Int? = null,
    val humidity: Int? = null,
    val comfortIndex: Int? = null,
    val comfortDesc: String? = null,
    val weatherCode: String? = null,
    val weatherDesc: String? = null,
    val weatherDescEn: String? = null,
    val category: String = "cloudy",
    val windSpeed: Double? = null,
    val obsTemperature: Double? = null,
    val obsHumidity: Int? = null,
    val obsRainMm: Double? = null,
    val obsStation: String? = null,
    val obsTime: String? = null,
    val forecast: List<WeatherPeriod> = emptyList(),
    val source: String = "cwa",
    val updatedAt: Long = 0,
)

@Serializable
data class WeatherResponse(
    val items: List<DistrictWeather> = emptyList(),
    val updatedAt: Long = 0,
    val source: String = "cwa",
    val stale: Boolean = false,
    val rainAlert: List<String> = emptyList(),
)

// ---------------- 景點 ----------------
@Serializable
data class SpotStats(val checkins: Int = 0, val favorites: Int = 0, val posts: Int = 0)

@Serializable
data class Spot(
    val id: String,
    val districtId: String,
    val category: String,
    val nameZh: String,
    val nameEn: String,
    val descZh: String = "",
    val descEn: String = "",
    val addressZh: String = "",
    val addressEn: String = "",
    val hoursZh: String = "",
    val hoursEn: String = "",
    val transportZh: String = "",
    val transportEn: String = "",
    val tags: List<String> = emptyList(),
    val indoor: Boolean = false,
    val lat: Double? = null,
    val lng: Double? = null,
    val icon: String = "pin",
    val rating: Double = 0.0,
    val priceLevel: Int = 0,
    val isFavorite: Boolean = false,
    val checkedIn: Boolean = false,
    val stats: SpotStats? = null,
)

@Serializable
data class SpotList(val items: List<Spot> = emptyList())

@Serializable
data class FavoriteBody(val spotId: String)

@Serializable
data class FavoriteResult(val ok: Boolean = true, val spotId: String = "", val isFavorite: Boolean = false)

@Serializable
data class CheckinBody(val spotId: String)

@Serializable
data class CheckinResult(
    val ok: Boolean = true,
    val alreadyToday: Boolean = false,
    val districtId: String = "",
    val badgeUnlocked: String? = null,
)

@Serializable
data class EventItem(
    val id: String,
    val districtId: String,
    val titleZh: String,
    val titleEn: String,
    val descZh: String = "",
    val descEn: String = "",
    val venueZh: String = "",
    val venueEn: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class EventList(val items: List<EventItem> = emptyList())

// ---------------- 個人 ----------------
@Serializable
data class MeStats(
    val posts: Int = 0,
    val favorites: Int = 0,
    val badges: Int = 0,
    val itineraries: Int = 0,
    val checkins: Int = 0,
    val ads: Int = 0,
)

@Serializable
data class Me(val userId: String = "", val nickname: String = "", val stats: MeStats = MeStats())

@Serializable
data class NicknameBody(val nickname: String)

@Serializable
data class NicknameResult(val userId: String = "", val nickname: String = "")

// ---------------- 動態牆 ----------------
@Serializable
data class Post(
    val id: String,
    val nickname: String = "",
    val title: String = "",
    val content: String = "",
    val districtId: String = "",
    val tag: String = "checkin",
    val sticker: String? = null,
    val imageUrl: String? = null,
    val spotId: String? = null,
    val spotNameZh: String? = null,
    val spotNameEn: String? = null,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val liked: Boolean = false,
    val isMine: Boolean = false,
    val createdAt: Long = 0,
)

@Serializable
data class PostPage(val items: List<Post> = emptyList(), val nextCursor: String? = null)

@Serializable
data class NewPost(
    val title: String,
    val content: String,
    val districtId: String,
    val tag: String,
    val sticker: String? = null,
    val imageUrl: String? = null,
    val spotId: String? = null,
)

@Serializable
data class LikeResult(val liked: Boolean = false, val likeCount: Int = 0)

@Serializable
data class Comment(
    val id: String,
    val postId: String = "",
    val nickname: String = "",
    val content: String = "",
    val isMine: Boolean = false,
    val createdAt: Long = 0,
)

@Serializable
data class CommentList(val items: List<Comment> = emptyList())

@Serializable
data class NewComment(val content: String)

@Serializable
data class OkResult(val ok: Boolean = true)

@Serializable
data class UploadBody(val dataUrl: String)

@Serializable
data class UploadResult(val id: String = "", val url: String = "", val size: Int = 0, val mime: String = "")

// ---------------- AI 行程 ----------------
@Serializable
data class PlanRequest(val days: Int, val companion: String, val interests: List<String>, val lang: String)

@Serializable
data class PlanItem(
    val time: String = "09:00",
    val spotId: String? = null,
    val nameZh: String = "",
    val nameEn: String = "",
    val districtId: String = "",
    val category: String = "attraction",
    val durationMin: Int = 60,
    val indoor: Boolean = false,
    val noteZh: String = "",
    val noteEn: String = "",
)

@Serializable
data class PlanDay(
    val day: Int = 1,
    val titleZh: String = "",
    val titleEn: String = "",
    val items: List<PlanItem> = emptyList(),
)

@Serializable
data class Plan(
    val days: List<PlanDay> = emptyList(),
    val source: String = "rules",
    val model: String? = null,
    val summaryZh: String = "",
    val summaryEn: String = "",
    val rainAware: Boolean = false,
    val generatedAt: Long = 0,
    val fallbackReason: String? = null,
    val avgPop: Int? = null,
)

@Serializable
data class Itinerary(
    val id: String,
    val title: String = "",
    val days: Int = 1,
    val companion: String = "solo",
    val interests: List<String> = emptyList(),
    val source: String = "rules",
    val plan: Plan = Plan(),
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Serializable
data class ItineraryList(val items: List<Itinerary> = emptyList())

@Serializable
data class SaveItinerary(
    val title: String,
    val companion: String,
    val interests: List<String>,
    val plan: Plan,
)

@Serializable
data class UpdateItinerary(val title: String, val plan: Plan)

// ---------------- 優惠券 / 徽章 ----------------
@Serializable
data class Coupon(
    val id: String,
    val merchantZh: String = "",
    val merchantEn: String = "",
    val districtId: String = "",
    val spotId: String? = null,
    val titleZh: String = "",
    val titleEn: String = "",
    val descZh: String = "",
    val descEn: String = "",
    val discountLabel: String = "",
    val validUntil: String = "",
    val stock: Int = 0,
    val redeemed: Boolean = false,
    val code: String? = null,
    val redeemedAt: Long? = null,
)

@Serializable
data class CouponList(val items: List<Coupon> = emptyList())

@Serializable
data class RedeemResult(
    val couponId: String = "",
    val code: String = "",
    val redeemedAt: Long = 0,
    val alreadyRedeemed: Boolean = false,
    val badgeUnlocked: String? = null,
)

@Serializable
data class Badge(
    val districtId: String,
    val unlocked: Boolean = false,
    val source: String? = null,
    val unlockedAt: Long? = null,
)

@Serializable
data class BadgeList(val items: List<Badge> = emptyList(), val unlockedCount: Int = 0, val total: Int = 12)

// ---------------- 免費廣告刊登 ----------------
@Serializable
data class Ad(
    val id: String,
    val merchantName: String = "",
    val districtId: String = "",
    val category: String = "food",
    val headline: String = "",
    val description: String = "",
    val imageUrl: String? = null,
    val linkUrl: String? = null,
    val phone: String? = null,
    val offerText: String? = null,
    val planDays: Int = 14,
    val status: String = "pending",
    val startsAt: Long? = null,
    val endsAt: Long? = null,
    val impressions: Int = 0,
    val clicks: Int = 0,
    val createdAt: Long = 0,
    val reviewNote: String? = null,
    val contactEmail: String? = null,
)

@Serializable
data class AdList(val items: List<Ad> = emptyList())

@Serializable
data class NewAd(
    val merchantName: String,
    val districtId: String,
    val category: String,
    val headline: String,
    val description: String,
    val imageUrl: String? = null,
    val linkUrl: String? = null,
    val phone: String? = null,
    val offerText: String? = null,
    val contactEmail: String,
    val planDays: Int,
)

@Serializable
data class AdClick(val ok: Boolean = true, val linkUrl: String? = null)

@Serializable
data class ReviewBody(val action: String, val note: String? = null)

// ---------------- 交通 ----------------
@Serializable
data class MetroLine(
    val id: String,
    val nameZh: String = "",
    val nameEn: String = "",
    val color: String = "#888888",
    val status: String = "unknown",
    val messageZh: String? = null,
    val messageEn: String? = null,
)

@Serializable
data class MetroBoardItem(
    val lineId: String = "",
    val stationId: String = "",
    val stationZh: String = "",
    val stationEn: String = "",
    val destinationZh: String = "",
    val destinationEn: String = "",
    val etaMin: Int? = null,
    val updatedAt: String? = null,
)

@Serializable
data class MetroResponse(
    val lines: List<MetroLine> = emptyList(),
    val board: List<MetroBoardItem> = emptyList(),
    val source: String = "static",
    val updatedAt: Long = 0,
    val messageZh: String? = null,
    val messageEn: String? = null,
)

@Serializable
data class BusEta(
    val stopZh: String = "",
    val stopEn: String = "",
    val direction: Int = 0,
    val sequence: Int = 0,
    val etaSec: Int? = null,
    val statusZh: String = "",
    val statusEn: String = "",
    val plate: String? = null,
)

@Serializable
data class BusResponse(
    val route: String = "",
    val items: List<BusEta> = emptyList(),
    val source: String = "",
    val updatedAt: Long = 0,
    val messageZh: String? = null,
    val messageEn: String? = null,
)

@Serializable
data class YouBikeStation(
    val id: String = "",
    val nameZh: String = "",
    val nameEn: String = "",
    val districtZh: String = "",
    val addressZh: String = "",
    val total: Int = 0,
    val rent: Int = 0,
    val ret: Int = 0,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val active: Boolean = true,
    val updatedAt: String? = null,
)

@Serializable
data class YouBikeResponse(val items: List<YouBikeStation> = emptyList(), val source: String = "", val updatedAt: Long = 0)
