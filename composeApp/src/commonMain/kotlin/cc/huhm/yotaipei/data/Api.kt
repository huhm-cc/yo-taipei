package cc.huhm.yotaipei.data

import cc.huhm.yotaipei.Lang
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.coroutines.cancellation.CancellationException

class ApiException(message: String, val status: Int = 0, val code: String? = null) : Exception(message)

/** 遊台北 API 用戶端（Web 與 Android 共用） */
const val UPOP = "https://upop.clipy.dev"
const val UP_OP_HOME = "https://upop.clipy.dev"

class Api(private val session: Session) {
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
        encodeDefaults = true
    }

    /** 收到 401 時通知 AppState 登出 */
    var onUnauthorized: ((token: String) -> Unit)? = null

    private val client = HttpClient {
        expectSuccess = false
        install(HttpTimeout) { requestTimeoutMillis = 75_000 }
    }

    private fun url(path: String): String = if (path.startsWith("http")) path else session.apiBase + path

    private suspend fun <T> send(
        method: HttpMethod,
        path: String,
        deserializer: DeserializationStrategy<T>,
        query: Map<String, String?> = emptyMap(),
        body: JsonElement? = null,
    ): T {
        val token = session.token
        val response: HttpResponse = try {
            client.request(url(path)) {
                this.method = method
                query.forEach { (k, v) -> if (!v.isNullOrBlank()) parameter(k, v) }
                header("X-Lang", session.lang.code)
                header("X-Client", if (cc.huhm.yotaipei.platformIsWeb()) "web" else "android")
                if (token.isNotBlank()) header(HttpHeaders.Authorization, "Bearer $token")
                if (body != null) setBody(TextContent(json.encodeToString(JsonElement.serializer(), body), ContentType.Application.Json))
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
            if (response.status.value == 401 && token.isNotBlank() && path != "/api/me/delete" && path != "/api/me/password") onUnauthorized?.invoke(token)
            val msg = err?.error?.takeIf { it.isNotBlank() } ?: "HTTP ${response.status.value}"
            throw ApiException(if (session.lang == Lang.EN) englishError(response.status.value, msg) else msg, response.status.value, err?.code)
        }
        return try {
            json.decodeFromString(deserializer, text)
        } catch (e: Throwable) {
            throw ApiException(if (session.lang == Lang.EN) "Unexpected server response" else "伺服器回應格式不正確", response.status.value, "decode")
        }
    }

    private fun networkMessage() = if (session.lang == Lang.EN) "Can't reach the server. Check your connection." else "連不上伺服器，請檢查網路"

    private fun englishError(status: Int, zh: String): String = when (status) {
        401 -> if (zh.contains("密碼")) "Wrong email/username or password" else "Please sign in"
        403 -> "Not allowed"
        404 -> "Not found"
        409 -> if (zh.contains("Email")) "This email is already registered" else "This username is taken"
        429 -> "Too many attempts. Try again later"
        else -> zh
    }

    private fun obj(vararg pairs: Pair<String, Any?>): JsonObject = buildJsonObject {
        for ((k, v) in pairs) when (v) {
            null -> {}
            is String -> put(k, v)
            is Number -> put(k, v)
            is Boolean -> put(k, v)
            is JsonElement -> put(k, v)
            is List<*> -> put(k, buildJsonArray { v.forEach { add(JsonPrimitive(it.toString())) } })
            else -> put(k, v.toString())
        }
    }

    suspend fun imageBytes(url: String): ByteArray {
        val r = client.get(url(url))
        if (!r.status.isSuccess()) throw ApiException("HTTP ${r.status.value}", r.status.value)
        return r.readRawBytes()
    }

    // ---------------- UPop Radio（外部 API，不帶本站的登入資訊） ----------------
    private suspend fun <T> external(url: String, de: DeserializationStrategy<T>): T {
        val r = try { client.get(url) } catch (e: CancellationException) { throw e } catch (e: Throwable) { throw ApiException(networkMessage(), 0, "network") }
        if (!r.status.isSuccess()) throw ApiException(if (session.lang == Lang.EN) "Radio is unavailable right now" else "電台暫時連不上，請稍後再試", r.status.value)
        return json.decodeFromString(de, r.bodyAsText())
    }
    /** 音樂時段沒有請求 HLS，定期碰一下讓頻道知道有人在聽 */
    suspend fun upopPing(id: String) { runCatching { client.get("$UPOP/hls/${id.enc()}/live.m3u8").bodyAsText() } }
    suspend fun upopNow() = external("$UPOP/api/v1/now", UpNowAll.serializer())
    suspend fun upopChannelNow(id: String) = external("$UPOP/api/v1/channels/${id.enc()}/now", UpNowOne.serializer())

    // ---------------- 會員 ----------------
    suspend fun register(email: String, username: String, password: String, turnstile: String? = null) =
        send(HttpMethod.Post, "/api/auth/register", AuthResponse.serializer(), body = obj("email" to email, "username" to username, "password" to password, "lang" to session.lang.code, "turnstile" to turnstile))

    suspend fun forgotPassword(email: String, turnstile: String?) = send(HttpMethod.Post, "/api/auth/forgot", MailResult.serializer(), body = obj("email" to email, "turnstile" to turnstile))
    suspend fun resetPassword(token: String, password: String) = send(HttpMethod.Post, "/api/auth/reset", OkResponse.serializer(), body = obj("token" to token, "password" to password))
    suspend fun verifyEmail(token: String) = send(HttpMethod.Post, "/api/auth/verify-email", OkResponse.serializer(), body = obj("token" to token))
    suspend fun resendVerify() = send(HttpMethod.Post, "/api/auth/resend-verify", MailResult.serializer())
    suspend fun logError(platform: String, version: String, path: String, message: String) =
        send(HttpMethod.Post, "/api/log", OkResponse.serializer(), body = obj("platform" to platform, "version" to version, "path" to path, "message" to message))

    suspend fun login(login: String, password: String) =
        send(HttpMethod.Post, "/api/auth/login", AuthResponse.serializer(), body = obj("login" to login, "password" to password))

    suspend fun logout() = send(HttpMethod.Post, "/api/auth/logout", OkResponse.serializer())
    suspend fun me() = send(HttpMethod.Get, "/api/me", MeResponse.serializer())
    suspend fun updateMe(displayName: String?, bio: String?, lang: String?) =
        send(HttpMethod.Put, "/api/me", MeResponse.serializer(), body = obj("displayName" to displayName, "bio" to bio, "lang" to lang))
    suspend fun updateProfile(displayName: String, bio: String, location: String, website: String, avatarUrl: String?) =
        send(
            HttpMethod.Put, "/api/me", MeResponse.serializer(),
            body = JsonObject(
                mapOf(
                    "displayName" to JsonPrimitive(displayName), "bio" to JsonPrimitive(bio),
                    "location" to JsonPrimitive(location), "website" to JsonPrimitive(website),
                    "avatarUrl" to if (avatarUrl == null) kotlinx.serialization.json.JsonNull else JsonPrimitive(avatarUrl),
                ),
            ),
        )
    suspend fun changePassword(old: String, new: String) =
        send(HttpMethod.Post, "/api/me/password", OkResponse.serializer(), body = obj("oldPassword" to old, "newPassword" to new))
    suspend fun sessions() = send(HttpMethod.Get, "/api/me/sessions", DeviceSessionList.serializer())
    suspend fun endSession(id: String) = send(HttpMethod.Delete, "/api/me/sessions/${id.enc()}", OkResponse.serializer())
    suspend fun deleteAccount(password: String) = send(HttpMethod.Post, "/api/me/delete", OkResponse.serializer(), body = obj("password" to password))

    // ---------------- 基本資料 ----------------
    suspend fun appLatest() = send(HttpMethod.Get, "/api/app/latest", AppRelease.serializer())

    suspend fun meta() = send(HttpMethod.Get, "/api/meta", Meta.serializer())
    suspend fun weather() = send(HttpMethod.Get, "/api/weather", WeatherResponse.serializer())

    // ---------------- 店家 ----------------
    suspend fun places(params: Map<String, String?>) = send(HttpMethod.Get, "/api/places", PlaceList.serializer(), params)
    suspend fun place(id: String, lat: Double?, lng: Double?) =
        send(HttpMethod.Get, "/api/places/${id.enc()}", PlaceDetail.serializer(), mapOf("lat" to lat?.toString(), "lng" to lng?.toString()))
    suspend fun randomPlaces(params: Map<String, String?>) = send(HttpMethod.Get, "/api/places/random", PlaceList.serializer(), params)
    suspend fun suggest(q: String, lat: Double? = null, lng: Double? = null) =
        send(HttpMethod.Get, "/api/places/suggest", SuggestList.serializer(), mapOf("q" to q, "lat" to lat?.toString(), "lng" to lng?.toString()))
    suspend fun themes() = send(HttpMethod.Get, "/api/themes", ThemeList.serializer())
    suspend fun report(id: String, kind: String, note: String?) =
        send(HttpMethod.Post, "/api/places/${id.enc()}/reports", ReportResponse.serializer(), body = obj("kind" to kind, "note" to note))
    suspend fun addPlace(name: String, marketId: String?, note: String?) =
        send(HttpMethod.Post, "/api/places", IdResponse.serializer(), body = obj("name" to name, "marketId" to marketId, "note" to note))
    suspend fun favorite(id: String, on: Boolean) =
        send(if (on) HttpMethod.Post else HttpMethod.Delete, "/api/places/${id.enc()}/favorite", FavoriteResponse.serializer())
    suspend fun nearbyShops(lat: Double, lng: Double, radius: Int = 500, grp: String? = null, q: String? = null, limit: Int = 120, open: Boolean = false, lite: Boolean = false) =
        send(HttpMethod.Get, "/api/shops/nearby", NearbyShops.serializer(), mapOf("lat" to lat.toString(), "lng" to lng.toString(), "radius" to radius.toString(), "grp" to grp, "q" to q, "limit" to limit.toString(), "open" to if (open) "1" else null, "lite" to if (lite) "1" else null))
    suspend fun shopClusters(s: Double, w: Double, n: Double, e: Double, zoom: Int, grp: String?) =
        send(HttpMethod.Get, "/api/shops/clusters", ShopClusters.serializer(), mapOf("s" to s.toString(), "w" to w.toString(), "n" to n.toString(), "e" to e.toString(), "zoom" to zoom.toString(), "grp" to grp))
    suspend fun suggestEdit(id: String, field: String, value: String) =
        send(HttpMethod.Post, "/api/places/${id.enc()}/edits", EditResult.serializer(), body = obj("field" to field, "value" to value))
    suspend fun searchShops(q: String, lat: Double?, lng: Double?) =
        send(HttpMethod.Get, "/api/shops/search", PlaceList.serializer(), mapOf("q" to q, "lat" to lat?.toString(), "lng" to lng?.toString()))
    suspend fun placeFromLink(text: String) = send(HttpMethod.Post, "/api/shops/from-link", LinkPlace.serializer(), body = obj("url" to text))
    suspend fun planRoute(fromLat: Double, fromLng: Double, fromName: String, toLat: Double, toLng: Double, toName: String, depart: String?) =
        send(HttpMethod.Get, "/api/route", RoutePlan.serializer(), mapOf(
            "flat" to fromLat.toString(), "flng" to fromLng.toString(), "fromName" to fromName,
            "tlat" to toLat.toString(), "tlng" to toLng.toString(), "toName" to toName, "depart" to depart,
        ))
    suspend fun favorites(lat: Double? = null, lng: Double? = null) = send(HttpMethod.Get, "/api/favorites", PlaceList.serializer(), mapOf("lat" to lat?.toString(), "lng" to lng?.toString()))
    suspend fun rain(lat: Double?, lng: Double?) = send(HttpMethod.Get, "/api/rain", RainResponse.serializer(), mapOf("lat" to lat?.toString(), "lng" to lng?.toString()))
    suspend fun crowd(lat: Double?, lng: Double?) = send(HttpMethod.Get, "/api/crowd", CrowdResponse.serializer(), mapOf("lat" to lat?.toString(), "lng" to lng?.toString()))

    suspend fun checkin(placeId: String?, label: String?, lat: Double?, lng: Double?) =
        send(HttpMethod.Post, "/api/checkins", IdResponse.serializer(), body = obj("placeId" to placeId, "label" to label, "lat" to lat, "lng" to lng))
    suspend fun checkins(from: Long?, to: Long?) =
        send(HttpMethod.Get, "/api/checkins", CheckinList.serializer(), mapOf("from" to from?.toString(), "to" to to?.toString()))
    suspend fun deleteCheckin(id: String) = send(HttpMethod.Delete, "/api/checkins/${id.enc()}", OkResponse.serializer())
    suspend fun createTrip(title: String, from: Long, to: Long) =
        send(HttpMethod.Post, "/api/trips", Trip.serializer(), body = obj("title" to title, "from" to from, "to" to to))
    suspend fun trips() = send(HttpMethod.Get, "/api/trips", TripList.serializer())
    suspend fun trip(id: String) = send(HttpMethod.Get, "/api/trips/${id.enc()}", TripPublic.serializer())
    suspend fun deleteTrip(id: String) = send(HttpMethod.Delete, "/api/trips/${id.enc()}", OkResponse.serializer())

    // ---------------- 串文 ----------------
    suspend fun threads(feed: String, before: Long?) =
        send(HttpMethod.Get, "/api/threads", ThreadList.serializer(), mapOf("feed" to feed, "before" to before?.toString()))
    suspend fun thread(id: String) = send(HttpMethod.Get, "/api/threads/${id.enc()}", ThreadDetail.serializer())
    suspend fun postThread(content: String, imageUrl: String?, placeText: String?, parentId: String?, quoteId: String?, placeId: String? = null) =
        send(HttpMethod.Post, "/api/threads", CreateThreadResponse.serializer(), body = obj("content" to content, "imageUrl" to imageUrl, "placeText" to placeText, "parentId" to parentId, "quoteId" to quoteId, "placeId" to placeId))
    suspend fun deleteThread(id: String) = send(HttpMethod.Delete, "/api/threads/${id.enc()}", OkResponse.serializer())
    suspend fun like(id: String) = send(HttpMethod.Post, "/api/threads/${id.enc()}/like", LikeResponse.serializer())
    suspend fun repost(id: String) = send(HttpMethod.Post, "/api/threads/${id.enc()}/repost", RepostResponse.serializer())
    suspend fun profile(username: String, tab: String, before: Long? = null) =
        send(HttpMethod.Get, "/api/users/${username.enc()}", ProfileResponse.serializer(), mapOf("tab" to tab, "before" to before?.toString()))
    suspend fun follow(username: String) = send(HttpMethod.Post, "/api/users/${username.enc()}/follow", FollowResponse.serializer())
    suspend fun searchUsers(q: String) = send(HttpMethod.Get, "/api/users", UserList.serializer(), mapOf("q" to q))
    suspend fun upload(dataUrl: String) = send(HttpMethod.Post, "/api/uploads", UploadResponse.serializer(), body = obj("dataUrl" to dataUrl))
    suspend fun reportThread(id: String, reason: String, note: String?) =
        send(HttpMethod.Post, "/api/threads/${id.enc()}/report", OkResponse.serializer(), body = obj("reason" to reason, "note" to note))

    // ---------------- 通知與推播 ----------------
    suspend fun notifications(since: Long? = null) = send(HttpMethod.Get, "/api/notifications", NotificationList.serializer(), mapOf("since" to since?.toString()))
    suspend fun markNotificationsRead() = send(HttpMethod.Post, "/api/notifications/read", OkResponse.serializer())
    suspend fun pushKey() = send(HttpMethod.Get, "/api/push/key", PushKey.serializer())
    suspend fun pushSubscribe(subscriptionJson: String) {
        val sub = json.parseToJsonElement(subscriptionJson) as JsonObject
        send(HttpMethod.Post, "/api/push/subscribe", OkResponse.serializer(), body = JsonObject(sub + ("lang" to JsonPrimitive(session.lang.code))))
    }
    suspend fun pushUnsubscribe(endpoint: String) = send(HttpMethod.Post, "/api/push/unsubscribe", OkResponse.serializer(), body = obj("endpoint" to endpoint))

    // ---------------- 客服 ----------------
    suspend fun createTicket(email: String, topic: String, message: String) =
        send(HttpMethod.Post, "/api/support", TicketCreated.serializer(), body = obj("email" to email, "topic" to topic, "message" to message))
    suspend fun myTickets() = send(HttpMethod.Get, "/api/support/mine", TicketList.serializer())

    // ---------------- 管理後台 ----------------
    suspend fun adminQuality() = send(HttpMethod.Get, "/api/admin/quality", DataQuality.serializer())
    suspend fun adminLocate(text: String) = send(HttpMethod.Post, "/api/admin/places/locate", LocatedPoint.serializer(), body = obj("text" to text))
    suspend fun adminCreatePlace(fields: Map<String, String>, lat: Double, lng: Double, force: Boolean) =
        send(HttpMethod.Post, "/api/admin/places", NewPlaceResult.serializer(),
            body = obj(*fields.map { it.key to it.value }.toTypedArray(), "lat" to lat, "lng" to lng, "force" to force))
    suspend fun adminSetClosed(id: String, closed: Boolean) = send(HttpMethod.Post, "/api/admin/places/${id.enc()}/closed", OkResponse.serializer(), body = obj("closed" to closed))
    suspend fun adminAudit() = send(HttpMethod.Get, "/api/admin/audit", AuditList.serializer())
    suspend fun adminEdits() = send(HttpMethod.Get, "/api/admin/edits", PlaceEditList.serializer())
    suspend fun adminReviewEdit(id: String, approve: Boolean) = send(HttpMethod.Post, "/api/admin/edits/${id.enc()}", OkResponse.serializer(), body = obj("action" to if (approve) "approve" else "reject"))
    suspend fun adminOverview() = send(HttpMethod.Get, "/api/admin/overview", AdminOverview.serializer())
    suspend fun adminThreads(filter: String, q: String?, before: Long? = null) =
        send(HttpMethod.Get, "/api/admin/threads", AdminThreadList.serializer(), mapOf("filter" to filter, "q" to q, "before" to before?.toString()))
    suspend fun adminModerate(id: String, action: String) =
        send(HttpMethod.Post, "/api/admin/threads/${id.enc()}", OkResponse.serializer(), body = obj("action" to action))
    suspend fun adminUsers(q: String?, filter: String) = send(HttpMethod.Get, "/api/admin/users", AdminUserList.serializer(), mapOf("q" to q, "filter" to filter))
    suspend fun adminUpdateUser(id: String, banned: Boolean? = null, verified: Boolean? = null, admin: Boolean? = null) =
        send(HttpMethod.Post, "/api/admin/users/${id.enc()}", OkResponse.serializer(), body = obj("banned" to banned, "verified" to verified, "admin" to admin))
    suspend fun adminBroadcast(zhTitle: String, zhBody: String, enTitle: String?, enBody: String?, url: String?) =
        send(HttpMethod.Post, "/api/admin/broadcast", BroadcastResult.serializer(), body = obj("zhTitle" to zhTitle, "zhBody" to zhBody, "enTitle" to enTitle, "enBody" to enBody, "url" to url))
    suspend fun adminBroadcasts() = send(HttpMethod.Get, "/api/admin/broadcasts", SentBroadcastList.serializer())
    suspend fun adminEditBroadcast(id: String, zhTitle: String, zhBody: String, enTitle: String?, enBody: String?, url: String?) =
        send(HttpMethod.Post, "/api/admin/broadcasts/$id", BroadcastResult.serializer(), body = obj("zhTitle" to zhTitle, "zhBody" to zhBody, "enTitle" to enTitle, "enBody" to enBody, "url" to url))
    suspend fun adminTickets(status: String) = send(HttpMethod.Get, "/api/admin/support", TicketList.serializer(), mapOf("status" to status))
    suspend fun adminAnswerTicket(id: String, reply: String?, status: String) =
        send(HttpMethod.Post, "/api/admin/support/${id.enc()}", OkResponse.serializer(), body = obj("reply" to reply, "status" to status))

    suspend fun hideThread(id: String) = send(HttpMethod.Post, "/api/admin/threads/${id.enc()}/hide", OkResponse.serializer(), body = obj("hidden" to true))

    // ---------------- 指南 ----------------
    suspend fun magazine() = send(HttpMethod.Get, "/api/magazine", ArticleList.serializer())
    suspend fun article(id: String) = send(HttpMethod.Get, "/api/magazine/${id.enc()}", Article.serializer())
    suspend fun nightMarkets(lat: Double?, lng: Double?) =
        send(HttpMethod.Get, "/api/night-markets", NightMarketList.serializer(), mapOf("lat" to lat?.toString(), "lng" to lng?.toString()))
    suspend fun nightMarket(id: String) = send(HttpMethod.Get, "/api/night-markets/${id.enc()}", NightMarketDetail.serializer())
    suspend fun facilities(type: String, lat: Double?, lng: Double?, extra: Map<String, String?> = emptyMap()) =
        send(HttpMethod.Get, "/api/facilities", FacilityResponse.serializer(), mapOf("type" to type, "lat" to lat?.toString(), "lng" to lng?.toString()) + extra)
    suspend fun sos() = send(HttpMethod.Get, "/api/sos", SosResponse.serializer())
    suspend fun shopping() = send(HttpMethod.Get, "/api/shopping", ShoppingResponse.serializer())
    suspend fun departure(flight: String?, departTime: String?, airport: String, intown: Boolean, lat: Double?, lng: Double?) =
        send(HttpMethod.Post, "/api/departure", DeparturePlan.serializer(), body = obj("flight" to flight, "departTime" to departTime, "airport" to airport, "intown" to intown, "lat" to lat, "lng" to lng))

    // ---------------- 交通 ----------------
    suspend fun metro() = send(HttpMethod.Get, "/api/transit/metro", MetroResponse.serializer())
    suspend fun lines() = send(HttpMethod.Get, "/api/transit/lines", LinesResponse.serializer())
    suspend fun station(name: String) = send(HttpMethod.Get, "/api/transit/station", StationBoard.serializer(), mapOf("name" to name))
    suspend fun bus(route: String) = send(HttpMethod.Get, "/api/transit/bus", BusEta.serializer(), mapOf("route" to route))
    suspend fun busNear(lat: Double, lng: Double) = send(HttpMethod.Get, "/api/transit/bus/near", BusNear.serializer(), mapOf("lat" to lat.toString(), "lng" to lng.toString()))
    suspend fun firstLast(name: String) = send(HttpMethod.Get, "/api/transit/firstlast", FirstLastList.serializer(), mapOf("name" to name))
    suspend fun youbike(lat: Double?, lng: Double?, q: String?) =
        send(HttpMethod.Get, "/api/transit/youbike", YouBikeResponse.serializer(), mapOf("lat" to lat?.toString(), "lng" to lng?.toString(), "q" to q))

    // ---------------- AI 行程 ----------------
    suspend fun generatePlan(days: Int, companion: String, interests: List<String>, accessible: Boolean = false, startDate: String? = null) =
        send(HttpMethod.Post, "/api/itineraries/generate", Plan.serializer(), body = obj("days" to days, "companion" to companion, "interests" to interests, "accessible" to accessible, "startDate" to startDate))
    suspend fun saveItinerary(title: String, companion: String, interests: List<String>, plan: Plan) =
        send(HttpMethod.Post, "/api/itineraries", SavedItinerary.serializer(), body = obj("title" to title, "companion" to companion, "interests" to interests, "plan" to json.encodeToJsonElement(Plan.serializer(), plan)))
    suspend fun itineraries() = send(HttpMethod.Get, "/api/itineraries", ItineraryList.serializer())
    suspend fun deleteItinerary(id: String) = send(HttpMethod.Delete, "/api/itineraries/${id.enc()}", OkResponse.serializer())

    // ---------------- 廣告 ----------------
    suspend fun ads(district: String?) = send(HttpMethod.Get, "/api/ads", AdList.serializer(), mapOf("district" to district, "limit" to "4"))
    suspend fun clickAd(id: String) = send(HttpMethod.Post, "/api/ads/${id.enc()}/click", OkResponse.serializer())
    suspend fun submitAd(fields: Map<String, Any?>) =
        send(HttpMethod.Post, "/api/ads", Ad.serializer(), body = obj(*fields.map { it.key to it.value }.toTypedArray()))
    suspend fun myAds() = send(HttpMethod.Get, "/api/ads/mine", AdList.serializer())
    suspend fun withdrawAd(id: String) = send(HttpMethod.Delete, "/api/ads/${id.enc()}", OkResponse.serializer())
    suspend fun adminAds(status: String) = send(HttpMethod.Get, "/api/admin/ads", AdList.serializer(), mapOf("status" to status))
    suspend fun reviewAd(id: String, approve: Boolean, note: String?) =
        send(HttpMethod.Post, "/api/admin/ads/${id.enc()}/review", Ad.serializer(), body = obj("action" to if (approve) "approve" else "reject", "note" to note))
}

private fun String.enc(): String = buildString {
    for (b in this@enc.encodeToByteArray()) {
        val c = b.toInt() and 0xFF
        val ch = c.toChar()
        if (ch.isLetterOrDigit() && c < 128 || ch == '-' || ch == '_' || ch == '.' || ch == '~') append(ch)
        else { append('%'); append("0123456789ABCDEF"[c shr 4]); append("0123456789ABCDEF"[c and 15]) }
    }
}
