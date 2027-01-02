package cc.huhm.yotaipei.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class ErrorBody(val error: String? = null, val code: String? = null)

@Serializable
data class OkResponse(val ok: Boolean = true)

// ---------------- 會員 ----------------
@Serializable
data class Account(
    val id: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val email: String = "",
    val lang: String = "zh",
    val isAdmin: Boolean = false,
    val verified: Boolean = false,
    val emailVerified: Boolean = false,
    val avatarUrl: String? = null,
    val location: String? = null,
    val website: String? = null,
    val createdAt: Long = 0,
)

@Serializable
data class AuthResponse(val token: String, val account: Account)

@Serializable
data class AccountStats(val posts: Int = 0, val followers: Int = 0, val following: Int = 0, val checkins: Int = 0, val favorites: Int = 0)

@Serializable
data class MeResponse(val account: Account, val stats: AccountStats = AccountStats())

// ---------------- Meta ----------------
@Serializable
data class District(val id: String, val nameZh: String, val nameEn: String, val lat: Double? = null, val lng: Double? = null)

@Serializable
data class MetroLine(
    val id: String,
    val nameZh: String,
    val nameEn: String,
    val color: String = "",
    val status: String = "unknown",
    val messageZh: String? = null,
    val messageEn: String? = null,
)

@Serializable
data class AreaRef(val id: String, val nameZh: String, val nameEn: String)

@Serializable
data class ThemeRef(val id: String, val titleZh: String, val titleEn: String, val count: Int = 0)

@Serializable
data class Features(val ai: Boolean = false, val aiModel: String = "", val cwa: Boolean = false, val tdx: Boolean = false, val mail: Boolean = false, val turnstileSiteKey: String = "")

@Serializable
data class Meta(
    val districts: List<District> = emptyList(),
    val metroLines: List<MetroLine> = emptyList(),
    val areas: List<AreaRef> = emptyList(),
    val themes: List<ThemeRef> = emptyList(),
    val adCategories: List<String> = emptyList(),
    val adPlans: List<Int> = emptyList(),
    val features: Features = Features(),
)

// ---------------- 天氣 ----------------
@Serializable
data class ForecastSlot(
    val start: String = "",
    val end: String? = null,
    val temperature: Double? = null,
    val pop: Int? = null,
    val weatherCode: String? = null,
    val weatherDesc: String? = null,
)

@Serializable
data class Weather(
    val districtId: String,
    val locationName: String = "",
    val temperature: Double? = null,
    val apparentTemperature: Double? = null,
    val pop: Int? = null,
    val humidity: Int? = null,
    val comfortDesc: String? = null,
    val weatherCode: String? = null,
    val weatherDesc: String? = null,
    val weatherDescEn: String? = null,
    val category: String? = null,
    val windSpeed: Double? = null,
    val obsTemperature: Double? = null,
    val obsRainMm: Double? = null,
    val forecast: List<ForecastSlot> = emptyList(),
    val updatedAt: Long = 0,
)

@Serializable
data class WeatherResponse(val items: List<Weather> = emptyList(), val updatedAt: Long = 0, val stale: Boolean = false, val rainAlert: List<String> = emptyList())

// ---------------- 店家 ----------------
@Serializable
data class MrtRef(val stationId: String = "", val nameZh: String = "", val nameEn: String = "", val lineIds: List<String> = emptyList(), val distanceM: Int = 0)

@Serializable
data class StallStatus(val openToday: Boolean? = null, val queue: String? = null, val reports: Int = 0, val lastAt: Long? = null)

@Serializable
data class Place(
    val id: String,
    val source: String = "",
    val name: String,
    val nameEn: String? = null,
    val typeLabel: String = "",
    val category: String = "",
    val grp: String = "",
    val districtId: String? = null,
    val address: String? = null,
    val phone: String? = null,
    val hours: String? = null,
    val website: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val tags: List<String> = emptyList(),
    val budget: Int? = null,
    val descZh: String = "",
    val descEn: String = "",
    val info: JsonObject = JsonObject(emptyMap()),
    val marketId: String? = null,
    val openNow: Boolean? = null,
    val distanceM: Int? = null,
    val mrt: MrtRef? = null,
    val area: AreaRef? = null,
    val status: StallStatus? = null,
    val closed: Boolean = false,
    val checkedAt: Long? = null,
    /** 營業中：今天幾點打烊；closingSoon = 一小時內 */
    val openUntil: String? = null,
    val closingSoon: Boolean = false,
    /** 休息中：幾天後（0 = 今天）幾點開門 */
    val opensInDays: Int? = null,
    val opensAt: String? = null,
    /** 週一到週日的營業時間；空字串 = 公休、null = 不知道 */
    val week: List<String?>? = null,
) {
    fun infoText(key: String): String? = (info[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}

@Serializable
data class PlaceList(val items: List<Place> = emptyList(), val total: Int = 0)

@Serializable
data class ClosureNote(val note: String? = null, val at: Long = 0)

@Serializable
data class ReportSummary(
    val openToday: Boolean? = null,
    val openReports: Int = 0,
    val closedReports: Int = 0,
    val queue: String? = null,
    val queueReports: Int = 0,
    val closureNote: ClosureNote? = null,
    val lastReportAt: Long? = null,
    val tags: List<String> = emptyList(),
)

@Serializable
data class MiniThread(val id: String, val content: String = "", val createdAt: Long = 0, val username: String = "", val displayName: String = "")

@Serializable
data class PlaceDetail(val place: Place, val reports: ReportSummary = ReportSummary(), val favorite: Boolean = false, val threads: List<MiniThread> = emptyList())

@Serializable
data class ReportResponse(val ok: Boolean = true, val reports: ReportSummary = ReportSummary(), val closed: Boolean = false)

@Serializable
data class FavoriteResponse(val favorite: Boolean = false)

@Serializable
data class IdResponse(val id: String = "", val duplicate: Boolean = false)

@Serializable
data class ThemeList(val items: List<ThemeRef> = emptyList())

@Serializable
data class PlaceSuggestion(val id: String, val name: String, val address: String? = null, val category: String = "")

@Serializable
data class SuggestList(val items: List<PlaceSuggestion> = emptyList())

@Serializable
data class Shelter(
    val id: String,
    val kind: String = "",
    val nameZh: String,
    val nameEn: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val noteZh: String = "",
    val noteEn: String = "",
    val distanceM: Int? = null,
)

@Serializable
data class RainResponse(val shelters: List<Shelter> = emptyList(), val places: List<Place> = emptyList())

// ---------------- 串文 ----------------
@Serializable
data class Author(val id: String = "", val username: String = "", val displayName: String = "", val verified: Boolean = false, val avatarUrl: String? = null)

@Serializable
data class PlaceRef(val id: String, val name: String = "", val address: String? = null)

@Serializable
data class RepostInfo(val username: String = "", val displayName: String = "", val verified: Boolean = false, val at: Long = 0)

@Serializable
data class ThreadPost(
    val id: String,
    val author: Author = Author(),
    val content: String = "",
    val hidden: Boolean = false,
    /** 作者刪除了，但底下還有回覆，留一個空殼 */
    val deleted: Boolean = false,
    val imageUrl: String? = null,
    val place: PlaceRef? = null,
    val placeText: String? = null,
    val parentId: String? = null,
    val rootId: String? = null,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val repostCount: Int = 0,
    val likedByMe: Boolean = false,
    val repostedByMe: Boolean = false,
    val mine: Boolean = false,
    val createdAt: Long = 0,
    val quote: ThreadPost? = null,
    val repostedBy: RepostInfo? = null,
    val feedId: String? = null,
    val firstReply: ThreadPost? = null,
)

@Serializable
data class ThreadList(val items: List<ThreadPost> = emptyList(), val nextBefore: Long? = null)

@Serializable
data class ThreadDetail(val thread: ThreadPost, val ancestors: List<ThreadPost> = emptyList(), val replies: List<ThreadPost> = emptyList())

@Serializable
data class MatchedPlace(val id: String, val name: String)

@Serializable
data class CreateThreadResponse(val thread: ThreadPost, val matchedPlace: MatchedPlace? = null)

@Serializable
data class LikeResponse(val liked: Boolean = false, val likeCount: Int = 0)

@Serializable
data class RepostResponse(val reposted: Boolean = false, val repostCount: Int = 0)

@Serializable
data class FollowResponse(val following: Boolean = false, val followers: Int = 0)

@Serializable
data class Profile(
    val id: String = "",
    val username: String,
    val displayName: String,
    val bio: String = "",
    val verified: Boolean = false,
    val banned: Boolean = false,
    val avatarUrl: String? = null,
    val location: String? = null,
    val website: String? = null,
    val createdAt: Long = 0,
    val followers: Int = 0,
    val following: Int = 0,
    val followedByMe: Boolean = false,
    val isMe: Boolean = false,
)

@Serializable
data class ProfileResponse(val profile: Profile, val items: List<ThreadPost> = emptyList(), val nextBefore: Long? = null)

@Serializable
data class UserRef(val username: String, val displayName: String = "", val bio: String = "", val verified: Boolean = false, val avatarUrl: String? = null)

@Serializable
data class UserList(val items: List<UserRef> = emptyList())

@Serializable
data class UploadResponse(val id: String, val url: String)

// ---------------- 指南 ----------------
@Serializable
data class Article(
    val id: String,
    val titleZh: String,
    val titleEn: String,
    val district: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val excerptZh: String = "",
    val excerptEn: String = "",
    val bodyZh: String = "",
    val bodyEn: String = "",
    val places: List<Place> = emptyList(),
)

@Serializable
data class ArticleList(val items: List<Article> = emptyList())

@Serializable
data class NightMarket(
    val id: String,
    val district: String = "",
    val nameZh: String,
    val nameEn: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val hours: String = "",
    val mrt: String = "",
    val stallCount: Int = 0,
    val distanceM: Int? = null,
)

@Serializable
data class NightMarketList(val items: List<NightMarket> = emptyList())

@Serializable
data class Hotspot(val id: String, val name: String)

@Serializable
data class NightMarketDetail(val market: NightMarket, val stalls: List<Place> = emptyList(), val hotspots: List<Hotspot> = emptyList())

@Serializable
data class Facility(
    val id: String,
    val name: String,
    val nameEn: String? = null,
    val address: String? = null,
    val district: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val hours: String? = null,
    val info: JsonObject = JsonObject(emptyMap()),
    val distanceM: Int? = null,
    val openNow: Boolean? = null,
) {
    fun infoText(key: String): String? = (info[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "0" && it != "false" }
}

@Serializable
data class FacilityResponse(
    val type: String = "",
    val items: List<Facility> = emptyList(),
    val total: Int = 0,
    val note: String? = null,
    val source: String? = null,
    val error: String? = null,
)

@Serializable
data class EmergencyNumber(val number: String, val labelZh: String, val labelEn: String)

@Serializable
data class Hospital(val id: String, val nameZh: String, val nameEn: String, val address: String = "", val phone: String = "", val lat: Double? = null, val lng: Double? = null)

@Serializable
data class LostFound(val titleZh: String, val titleEn: String, val bodyZh: String, val bodyEn: String, val phone: String = "")

@Serializable
data class HelpPhrase(val id: String, val zh: String, val en: String, val ja: String, val ko: String)

@Serializable
data class SosResponse(
    val numbers: List<EmergencyNumber> = emptyList(),
    val hospitals: List<Hospital> = emptyList(),
    val lostFound: List<LostFound> = emptyList(),
    val phrases: List<HelpPhrase> = emptyList(),
)

@Serializable
data class TaxRefund(val stepsZh: List<String> = emptyList(), val stepsEn: List<String> = emptyList(), val noteZh: String = "", val noteEn: String = "", val link: String = "")

@Serializable
data class Souvenir(
    val id: String,
    val nameZh: String,
    val nameEn: String,
    val storageZh: String = "",
    val storageEn: String = "",
    val shelfZh: String = "",
    val shelfEn: String = "",
    val tipZh: String = "",
    val tipEn: String = "",
)

@Serializable
data class ShoppingResponse(
    val taxRefund: TaxRefund = TaxRefund(),
    val stores: List<Place> = emptyList(),
    val souvenirs: List<Souvenir> = emptyList(),
    val souvenirShops: List<Place> = emptyList(),
)

@Serializable
data class Flight(
    val airport: String = "",
    val flight: String = "",
    val airlineId: String = "",
    val destination: String = "",
    val terminal: String? = null,
    val gate: String? = null,
    val scheduled: String? = null,
    val estimated: String? = null,
    val remark: String = "",
)

@Serializable
data class StepText(val time: String = "", val zh: String = "", val en: String = "")

@Serializable
data class NoteText(val zh: String = "", val en: String = "")

@Serializable
data class IntownStation(val id: String, val nameZh: String, val nameEn: String, val open: String, val close: String)

@Serializable
data class Intown(val stations: List<IntownStation> = emptyList(), val rulesZh: List<String> = emptyList(), val rulesEn: List<String> = emptyList())

@Serializable
data class DeparturePlan(
    val airport: String = "TPE",
    val flight: Flight? = null,
    val departAt: Long = 0,
    val leaveBy: Long = 0,
    val leaveByText: String = "",
    val steps: List<StepText> = emptyList(),
    val notes: List<NoteText> = emptyList(),
    val intown: Intown = Intown(),
)

@Serializable
data class Parking(
    val id: String,
    val nameZh: String = "",
    val nameEn: String = "",
    val total: Int = 0,
    val free: Int = 0,
    val occupancy: Int = 0,
    val distanceM: Int? = null,
)

@Serializable
data class CrowdTip(val zh: String, val en: String, val action: String = "")

@Serializable
data class CrowdResponse(
    val district: String? = null,
    val weather: Weather? = null,
    val parking: List<Parking> = emptyList(),
    val busyIndex: Int? = null,
    val peak: Boolean = false,
    val rainy: Boolean = false,
    val tips: List<CrowdTip> = emptyList(),
)

// ---------------- 交通 ----------------
@Serializable
data class TrainEta(
    val lineId: String = "",
    val stationId: String = "",
    val stationZh: String = "",
    val stationEn: String = "",
    val destinationZh: String = "",
    val destinationEn: String = "",
    val etaMin: Int? = null,
)

@Serializable
data class MetroResponse(val lines: List<MetroLine> = emptyList(), val board: List<TrainEta> = emptyList(), val messageZh: String? = null, val messageEn: String? = null, val updatedAt: Long = 0, val source: String = "")

@Serializable
data class LineStation(val id: String, val nameZh: String, val nameEn: String = "", val lat: Double? = null, val lng: Double? = null)

@Serializable
data class LineWithStations(val id: String, val nameZh: String, val nameEn: String, val color: String = "", val stations: List<LineStation> = emptyList())

@Serializable
data class LinesResponse(val lines: List<LineWithStations> = emptyList())

@Serializable
data class StationBoard(
    val station: String = "", val board: List<TrainEta> = emptyList(), val lines: List<MetroLine> = emptyList(), val updatedAt: Long = 0,
    val source: String = "tdx", val failed: Boolean = false, val messageZh: String? = null, val messageEn: String? = null,
)

@Serializable
data class BusStop(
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
data class BusEta(
    val route: String = "", val items: List<BusStop> = emptyList(), val messageZh: String? = null, val messageEn: String? = null, val source: String = "", val updatedAt: Long = 0,
    val failed: Boolean = false, val cityZh: String? = null, val cityEn: String? = null, val headsigns: List<BusHeadsign> = emptyList(), val similar: List<String> = emptyList(),
)

@Serializable
data class BusHeadsign(val direction: Int = 0, val zh: String = "", val en: String = "")

@Serializable
data class BusNearRoute(val route: String = "", val direction: Int = 0, val toZh: String = "", val toEn: String = "", val etaSec: Int? = null, val statusZh: String = "", val statusEn: String = "")

@Serializable
data class BusNearStop(val name: String = "", val nameEn: String = "", val lat: Double = 0.0, val lng: Double = 0.0, val distanceM: Int = 0, val routes: List<BusNearRoute> = emptyList())

@Serializable
data class BusNear(val stops: List<BusNearStop> = emptyList(), val source: String = "", val failed: Boolean = false, val updatedAt: Long = 0, val messageZh: String? = null, val messageEn: String? = null)

@Serializable
data class FirstLast(val line: String = "", val toZh: String = "", val toEn: String = "", val first: String = "", val last: String = "")

@Serializable
data class FirstLastList(val station: String = "", val items: List<FirstLast> = emptyList())

@Serializable
data class YouBikeStation(
    val id: String,
    val nameZh: String = "",
    val nameEn: String = "",
    val addressZh: String = "",
    val total: Int = 0,
    val rent: Int = 0,
    val ret: Int = 0,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val distanceM: Int? = null,
)

@Serializable
data class YouBikeResponse(val items: List<YouBikeStation> = emptyList(), val source: String = "", val failed: Boolean = false, val updatedAt: Long = 0)

// ---------------- 打卡與旅程 ----------------
@Serializable
data class Checkin(val id: String, val placeId: String? = null, val label: String, val lat: Double? = null, val lng: Double? = null, val createdAt: Long = 0)

@Serializable
data class CheckinList(val items: List<Checkin> = emptyList())

@Serializable
data class Trip(val id: String, val title: String, val from: Long = 0, val to: Long = 0, val cardUrl: String = "", val shareUrl: String = "")

@Serializable
data class TripList(val items: List<Trip> = emptyList())

@Serializable
data class TripPoint(val label: String, val lat: Double? = null, val lng: Double? = null, val at: Long = 0)

@Serializable
data class TripPublic(val id: String, val title: String, val author: String = "", val username: String = "", val from: Long = 0, val to: Long = 0, val points: List<TripPoint> = emptyList())

// ---------------- AI 行程 ----------------
@Serializable
data class PlanItem(
    val time: String = "09:00",
    val spotId: String? = null,
    val nameZh: String = "",
    val nameEn: String = "",
    val districtId: String = "",
    val category: String = "",
    val durationMin: Int = 0,
    val indoor: Boolean = false,
    val noteZh: String = "",
    val noteEn: String = "",
    val travelMode: String? = null,
    val travelMin: Int? = null,
    val travelMeters: Int? = null,
    val warnZh: String? = null,
    val warnEn: String? = null,
    val hoursUnknown: Boolean = false,
    val lat: Double? = null,
    val lng: Double? = null,
)

@Serializable
data class PlanDay(val day: Int = 1, val titleZh: String = "", val titleEn: String = "", val items: List<PlanItem> = emptyList(), val walkMeters: Int? = null, val walkLimit: Int? = null)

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
    val disclaimerZh: String = "",
    val disclaimerEn: String = "",
)

@Serializable
data class SavedItinerary(
    val id: String,
    val title: String,
    val days: Int = 0,
    val companion: String = "solo",
    val interests: List<String> = emptyList(),
    val plan: Plan = Plan(),
    val source: String = "rules",
    val updatedAt: Long = 0,
)

@Serializable
data class ItineraryList(val items: List<SavedItinerary> = emptyList())

// ---------------- 廣告 ----------------
@Serializable
data class Ad(
    val id: String,
    val merchantName: String,
    val districtId: String = "",
    val category: String = "",
    val headline: String = "",
    val description: String = "",
    val imageUrl: String? = null,
    val linkUrl: String? = null,
    val phone: String? = null,
    val address: String? = null,
    val offerText: String? = null,
    val planDays: Int = 0,
    val status: String = "",
    val endsAt: Long? = null,
    val impressions: Int = 0,
    val clicks: Int = 0,
    val createdAt: Long = 0,
    val reviewNote: String? = null,
    val contactEmail: String? = null,
)

@Serializable
data class AdList(val items: List<Ad> = emptyList())

// ---------------- 通知與推播 ----------------
@Serializable
data class NotificationActor(val username: String = "", val displayName: String = "", val verified: Boolean = false, val avatarUrl: String? = null)

@Serializable
data class AppNotification(
    val id: String,
    val kind: String,
    val actor: NotificationActor? = null,
    val threadId: String? = null,
    val snippet: String? = null,
    val titleZh: String = "",
    val bodyZh: String = "",
    val titleEn: String = "",
    val bodyEn: String = "",
    val url: String? = null,
    val read: Boolean = false,
    val createdAt: Long = 0,
)

@Serializable
data class NotificationList(val unread: Int = 0, val items: List<AppNotification> = emptyList())

@Serializable
data class PushKey(val publicKey: String)

// ---------------- 管理後台 ----------------
@Serializable
data class AdminOverview(
    val accounts: Int = 0, val newAccounts: Int = 0, val banned: Int = 0, val threads: Int = 0, val newThreads: Int = 0,
    val hidden: Int = 0, val openReports: Int = 0, val pendingAds: Int = 0, val openTickets: Int = 0, val pushSubs: Int = 0,
    val pendingEdits: Int = 0,
)

@Serializable
data class AdminAuthor(val id: String = "", val username: String = "", val displayName: String = "", val verified: Boolean = false, val banned: Boolean = false)

@Serializable
data class AdminThread(
    val id: String,
    val content: String = "",
    val imageUrl: String? = null,
    val hidden: Boolean = false,
    val isReply: Boolean = false,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val createdAt: Long = 0,
    val author: AdminAuthor = AdminAuthor(),
    val openReports: Int = 0,
    val reasons: List<String> = emptyList(),
)

@Serializable
data class AdminThreadList(val items: List<AdminThread> = emptyList(), val nextBefore: Long? = null)

@Serializable
data class AdminUser(
    val id: String, val email: String = "", val username: String = "", val displayName: String = "",
    val verified: Boolean = false, val isAdmin: Boolean = false, val banned: Boolean = false, val official: Boolean = false,
    val posts: Int = 0, val createdAt: Long = 0, val lastSeen: Long = 0,
)

@Serializable
data class AdminUserList(val items: List<AdminUser> = emptyList())

@Serializable
data class BroadcastResult(val ok: Boolean = true, val devices: Int = 0)

@Serializable
data class SentBroadcast(
    val id: String, val createdAt: Long = 0, val zhTitle: String = "", val zhBody: String = "", val enTitle: String = "", val enBody: String = "",
    val url: String = "", val members: Int = 0, val seen: Int = 0,
)

@Serializable
data class SentBroadcastList(val items: List<SentBroadcast> = emptyList())

@Serializable
data class SupportTicket(val id: String, val email: String = "", val topic: String = "", val message: String = "", val status: String = "open", val reply: String? = null, val createdAt: Long = 0)

@Serializable
data class TicketList(val items: List<SupportTicket> = emptyList())

@Serializable
data class TicketCreated(val ok: Boolean = true, val id: String = "")

// ---------------- 下載 ----------------
@Serializable
data class AppRelease(val version: String = "", val publishedAt: Long = 0, val apkUrl: String? = null, val apkSize: Long = 0, val downloads: Int = 0, val releaseUrl: String = "", val notes: String = "")

@Serializable
data class MailResult(val ok: Boolean = true, val mail: Boolean = false, val already: Boolean = false)

// ---------------- 附近商店／地圖連結 ----------------
@Serializable
data class NearbyShops(val items: List<Place> = emptyList(), val total: Int = 0, val radius: Int = 500, val more: Boolean = false, val pending: Boolean = false, val updatedAt: Long = 0)

/** 地圖縮小時每一格的家數；count = 1 時 id 是那家店 */
@Serializable
data class ShopCluster(val lat: Double, val lng: Double, val count: Int = 1, val id: String? = null, val name: String? = null)

@Serializable
data class ShopClusters(val items: List<ShopCluster> = emptyList(), val total: Int = 0)

/** 只存在這台裝置：最近看過的地點、常用地點 */
@Serializable
data class RecentPlace(val id: String, val name: String, val sub: String = "")

@Serializable
data class NamedSpot(val label: String, val name: String, val lat: Double, val lng: Double)

@Serializable
data class DeviceSession(val id: String, val device: String = "", val createdAt: Long = 0, val lastSeen: Long = 0, val current: Boolean = false)

@Serializable
data class DeviceSessionList(val items: List<DeviceSession> = emptyList())

@Serializable
data class EditResult(val ok: Boolean = true, val applied: Boolean = false)

@Serializable
data class PlaceEdit(val id: String, val placeId: String, val placeName: String = "", val field: String = "", val oldValue: String? = null, val value: String = "", val username: String = "", val createdAt: Long = 0)

@Serializable
data class LocatedPoint(val lat: Double, val lng: Double, val name: String? = null, val address: String? = null, val approx: Boolean = false)

@Serializable
data class DuplicatePlace(val id: String, val name: String = "", val address: String? = null)

@Serializable
data class NewPlaceResult(val id: String? = null, val duplicate: DuplicatePlace? = null, val hoursUnreadable: Boolean = false)

@Serializable
data class PlaceEditList(val items: List<PlaceEdit> = emptyList())

@Serializable
data class LinkPlace(val place: Place, val matched: String = "")

// ---------------- 交通規劃 ----------------
@Serializable
data class RoutePoint(val name: String? = null, val kind: String? = null, val lat: Double? = null, val lng: Double? = null, val time: String? = null)

@Serializable
data class RouteStep(
    val kind: String,
    val mode: String? = null,
    val modeZh: String? = null,
    val sub: String? = null,
    val exit: String? = null,
    val line: String? = null,
    val lineLong: String? = null,
    val color: String? = null,
    val headsign: String? = null,
    val from: RoutePoint = RoutePoint(),
    val to: RoutePoint = RoutePoint(),
    val stops: List<RoutePoint> = emptyList(),
    val stopCount: Int = 0,
    val minutes: Int = 0,
    val meters: Int? = null,
    val text: String = "",
)

@Serializable
data class TransitRoute(
    val minutes: Int = 0,
    val start: String = "",
    val end: String = "",
    val transfers: Int = 0,
    val walkMeters: Int = 0,
    val fare: Int? = null,
    val summary: String = "",
    val modes: List<String> = emptyList(),
    val steps: List<RouteStep> = emptyList(),
)

@Serializable
data class RoutePlan(val from: RoutePoint = RoutePoint(), val to: RoutePoint = RoutePoint(), val depart: String = "", val estimated: Boolean = false, val routes: List<TransitRoute> = emptyList())

// ---------------- UPop Radio ----------------
@Serializable
data class UpCue(@SerialName("start_ms") val startMs: Long = 0, @SerialName("end_ms") val endMs: Long = 0, val text: String = "")

@Serializable
data class UpSource(val name: String = "", val url: String = "")

@Serializable
data class UpSegment(
    val id: String = "",
    val kind: String = "",
    val title: String = "",
    @SerialName("display_text") val displayText: String = "",
    @SerialName("start_at") val startAt: String = "",
    @SerialName("duration_ms") val durationMs: Long = 0,
    val cues: List<UpCue> = emptyList(),
    val sources: List<UpSource> = emptyList(),
)

@Serializable
data class UpChannel(
    val id: String,
    val name: String = "",
    val lang: String = "",
    val type: String = "",
    val stream: String = "",
    @SerialName("stream_format") val streamFormat: String = "hls",
    @SerialName("official_stream") val officialStream: Boolean = false,
    val link: String? = null,
    val segment: UpSegment? = null,
    val next: UpSegment? = null,
)

@Serializable
data class UpNowAll(@SerialName("server_time") val serverTime: Long = 0, val channels: List<UpChannel> = emptyList())

@Serializable
data class UpNowOne(@SerialName("server_time") val serverTime: Long = 0, val segment: UpSegment? = null, val next: UpSegment? = null)

@Serializable
data class AuditItem(val id: String = "", val action: String = "", val target: String? = null, val at: Long = 0, val username: String = "")

@Serializable
data class AuditList(val items: List<AuditItem> = emptyList())

@Serializable
data class QPlaces(val total: Int = 0, val noCoords: Int = 0, val noAddress: Int = 0, val approxAddress: Int = 0, val noHours: Int = 0, val closed: Int = 0, val stale: Int = 0)
@Serializable
data class QShops(val total: Int = 0, val closed: Int = 0, val noAddress: Int = 0, val approxAddress: Int = 0, val lastUpdate: Long = 0)
@Serializable
data class QCells(val total: Int = 0, val queued: Int = 0)
@Serializable
data class QGone(val id: String = "", val name: String = "", val reporters: Int = 0, val at: Long = 0)
@Serializable
data class QDup(val a: String = "", val b: String = "", val name: String = "")
@Serializable
data class QRef(val id: String = "", val name: String = "")
@Serializable
data class DataQuality(
    val places: QPlaces = QPlaces(), val shops: QShops = QShops(), val cells: QCells = QCells(),
    val goneReports: List<QGone> = emptyList(), val duplicates: List<QDup> = emptyList(),
    val missingCoords: List<QRef> = emptyList(), val missingAddress: List<QRef> = emptyList(),
)
