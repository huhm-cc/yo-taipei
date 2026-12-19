package cc.huhm.yotaipei

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

class ApiException(message: String, val status: Int = 0, val code: String? = null) : Exception(message)

/** 遊台北 Cloudflare API 用戶端（Web 與 Android 共用） */
class YoApi(private val session: Session) {
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
        encodeDefaults = true
    }

    private val client = HttpClient {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 75_000
        }
    }

    private fun url(path: String): String =
        if (path.startsWith("http://") || path.startsWith("https://")) path else session.apiBase + path

    private suspend fun <T> send(
        method: HttpMethod,
        path: String,
        deserializer: DeserializationStrategy<T>,
        query: Map<String, String?> = emptyMap(),
        body: String? = null,
        admin: Boolean = false,
    ): T {
        val response: HttpResponse = try {
            client.request(url(path)) {
                this.method = method
                query.forEach { (k, v) -> if (!v.isNullOrBlank()) parameter(k, v) }
                header("X-User-Id", session.userId)
                header("X-User-Key", session.userKey)
                header("X-Lang", session.lang.code)
                if (admin) header(HttpHeaders.Authorization, "Bearer ${session.adminToken}")
                if (body != null) setBody(TextContent(body, ContentType.Application.Json))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw ApiException(networkMessage(), 0, "network")
        }
        val text = try {
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw ApiException(networkMessage(), 0, "network")
        }
        if (!response.status.isSuccess()) {
            val err = runCatching { json.decodeFromString(ErrorBody.serializer(), text) }.getOrNull()
            val msg = err?.error?.takeIf { it.isNotBlank() } ?: "HTTP ${response.status.value}"
            throw ApiException(msg, response.status.value, err?.code)
        }
        return try {
            json.decodeFromString(deserializer, text)
        } catch (e: Throwable) {
            throw ApiException(if (session.lang == Lang.ZH) "伺服器回應格式不正確" else "Unexpected server response", response.status.value, "parse")
        }
    }

    private fun <B> encode(serializer: SerializationStrategy<B>, value: B): String = json.encodeToString(serializer, value)

    private fun networkMessage(): String =
        if (session.lang == Lang.ZH) "無法連線到伺服器（${session.apiBase}），請檢查網路或在設定中更換 API 位址"
        else "Cannot reach the server (${session.apiBase}). Check your connection or change the API address in Settings."

    private fun enc(s: String): String = s.encodeURLPathPart()

    // ---------- Meta / 天氣 ----------
    suspend fun meta(): Meta = send(HttpMethod.Get, "/api/meta", Meta.serializer())
    suspend fun weather(): WeatherResponse = send(HttpMethod.Get, "/api/weather", WeatherResponse.serializer())

    // ---------- 景點 ----------
    suspend fun spots(district: String? = null, category: String? = null, q: String? = null, indoor: Boolean = false, tag: String? = null): SpotList =
        send(
            HttpMethod.Get, "/api/spots", SpotList.serializer(),
            mapOf("district" to district, "category" to category, "q" to q, "indoor" to if (indoor) "1" else null, "tag" to tag),
        )

    suspend fun spot(id: String): Spot = send(HttpMethod.Get, "/api/spots/${enc(id)}", Spot.serializer())
    suspend fun favorites(): SpotList = send(HttpMethod.Get, "/api/favorites", SpotList.serializer())
    suspend fun addFavorite(spotId: String): FavoriteResult =
        send(HttpMethod.Post, "/api/favorites", FavoriteResult.serializer(), body = encode(FavoriteBody.serializer(), FavoriteBody(spotId)))
    suspend fun removeFavorite(spotId: String): FavoriteResult =
        send(HttpMethod.Delete, "/api/favorites/${enc(spotId)}", FavoriteResult.serializer())
    suspend fun checkin(spotId: String): CheckinResult =
        send(HttpMethod.Post, "/api/checkins", CheckinResult.serializer(), body = encode(CheckinBody.serializer(), CheckinBody(spotId)))
    suspend fun events(district: String? = null): EventList =
        send(HttpMethod.Get, "/api/events", EventList.serializer(), mapOf("district" to district))

    // ---------- 個人 ----------
    suspend fun me(): Me = send(HttpMethod.Get, "/api/me", Me.serializer())
    suspend fun updateNickname(nickname: String): NicknameResult =
        send(HttpMethod.Put, "/api/me", NicknameResult.serializer(), body = encode(NicknameBody.serializer(), NicknameBody(nickname)))

    // ---------- 動態牆 ----------
    suspend fun posts(district: String? = null, tag: String? = null, before: String? = null, spot: String? = null, mine: Boolean = false): PostPage =
        send(
            HttpMethod.Get, "/api/posts", PostPage.serializer(),
            mapOf("district" to district, "tag" to tag, "before" to before, "spot" to spot, "mine" to if (mine) "1" else null),
        )

    suspend fun post(id: String): Post = send(HttpMethod.Get, "/api/posts/${enc(id)}", Post.serializer())
    suspend fun createPost(p: NewPost): Post = send(HttpMethod.Post, "/api/posts", Post.serializer(), body = encode(NewPost.serializer(), p))
    suspend fun deletePost(id: String): OkResult = send(HttpMethod.Delete, "/api/posts/${enc(id)}", OkResult.serializer())
    suspend fun toggleLike(id: String): LikeResult = send(HttpMethod.Post, "/api/posts/${enc(id)}/like", LikeResult.serializer())
    suspend fun comments(postId: String): CommentList = send(HttpMethod.Get, "/api/posts/${enc(postId)}/comments", CommentList.serializer())
    suspend fun addComment(postId: String, content: String): Comment =
        send(HttpMethod.Post, "/api/posts/${enc(postId)}/comments", Comment.serializer(), body = encode(NewComment.serializer(), NewComment(content)))
    suspend fun deleteComment(id: String): OkResult = send(HttpMethod.Delete, "/api/comments/${enc(id)}", OkResult.serializer())
    suspend fun upload(dataUrl: String): UploadResult =
        send(HttpMethod.Post, "/api/uploads", UploadResult.serializer(), body = encode(UploadBody.serializer(), UploadBody(dataUrl)))

    // ---------- AI 行程 ----------
    suspend fun generatePlan(req: PlanRequest): Plan =
        send(HttpMethod.Post, "/api/itineraries/generate", Plan.serializer(), body = encode(PlanRequest.serializer(), req))
    suspend fun itineraries(): ItineraryList = send(HttpMethod.Get, "/api/itineraries", ItineraryList.serializer())
    suspend fun saveItinerary(body: SaveItinerary): Itinerary =
        send(HttpMethod.Post, "/api/itineraries", Itinerary.serializer(), body = encode(SaveItinerary.serializer(), body))
    suspend fun updateItinerary(id: String, body: UpdateItinerary): Itinerary =
        send(HttpMethod.Put, "/api/itineraries/${enc(id)}", Itinerary.serializer(), body = encode(UpdateItinerary.serializer(), body))
    suspend fun deleteItinerary(id: String): OkResult = send(HttpMethod.Delete, "/api/itineraries/${enc(id)}", OkResult.serializer())

    // ---------- 優惠 / 徽章 ----------
    suspend fun coupons(): CouponList = send(HttpMethod.Get, "/api/coupons", CouponList.serializer())
    suspend fun redeem(id: String): RedeemResult = send(HttpMethod.Post, "/api/coupons/${enc(id)}/redeem", RedeemResult.serializer())
    suspend fun badges(): BadgeList = send(HttpMethod.Get, "/api/badges", BadgeList.serializer())

    // ---------- 免費廣告刊登 ----------
    suspend fun ads(district: String? = null, limit: Int = 8, track: Boolean = true): AdList =
        send(HttpMethod.Get, "/api/ads", AdList.serializer(), mapOf("district" to district, "limit" to limit.toString(), "track" to if (track) null else "0"))
    suspend fun submitAd(ad: NewAd): Ad = send(HttpMethod.Post, "/api/ads", Ad.serializer(), body = encode(NewAd.serializer(), ad))
    suspend fun myAds(): AdList = send(HttpMethod.Get, "/api/ads/mine", AdList.serializer())
    suspend fun withdrawAd(id: String): OkResult = send(HttpMethod.Delete, "/api/ads/${enc(id)}", OkResult.serializer())
    suspend fun clickAd(id: String): AdClick = send(HttpMethod.Post, "/api/ads/${enc(id)}/click", AdClick.serializer())
    suspend fun adminAds(status: String): AdList =
        send(HttpMethod.Get, "/api/admin/ads", AdList.serializer(), mapOf("status" to status), admin = true)
    suspend fun reviewAd(id: String, action: String, note: String?): Ad =
        send(HttpMethod.Post, "/api/admin/ads/${enc(id)}/review", Ad.serializer(), body = encode(ReviewBody.serializer(), ReviewBody(action, note)), admin = true)

    // ---------- 交通 ----------
    suspend fun metro(): MetroResponse = send(HttpMethod.Get, "/api/transit/metro", MetroResponse.serializer())
    suspend fun bus(route: String): BusResponse = send(HttpMethod.Get, "/api/transit/bus", BusResponse.serializer(), mapOf("route" to route))
    suspend fun youbike(district: String?, q: String?): YouBikeResponse =
        send(HttpMethod.Get, "/api/transit/youbike", YouBikeResponse.serializer(), mapOf("district" to district, "q" to q))

    // ---------- 圖片 ----------
    suspend fun imageBytes(path: String): ByteArray {
        val resp = client.get(url(path))
        if (!resp.status.isSuccess()) throw ApiException("HTTP ${resp.status.value}", resp.status.value)
        return resp.body()
    }
}

/** URL path 片段編碼（避免額外依賴） */
fun String.encodeURLPathPart(): String = buildString {
    for (ch in this@encodeURLPathPart) {
        if (ch.isLetterOrDigit() && ch.code < 128 || ch == '-' || ch == '_' || ch == '.' || ch == '~') append(ch)
        else ch.toString().encodeToByteArray().forEach { b ->
            append('%')
            val v = b.toInt() and 0xFF
            append("0123456789ABCDEF"[v shr 4])
            append("0123456789ABCDEF"[v and 0x0F])
        }
    }
}
