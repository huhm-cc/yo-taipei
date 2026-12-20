package cc.huhm.yotaipei

/** 探索頁的篩選（放在網址 /places?area=ximen&line=BL&f=open&q=…） */
data class ExploreFilters(val q: String = "", val filters: List<String> = emptyList(), val area: String? = null, val line: String? = null) {
    val isEmpty: Boolean get() = q.isBlank() && filters.isEmpty() && area == null && line == null
    fun toQuery(): String = buildList {
        area?.let { add("area" to it) }
        line?.let { add("line" to it) }
        if (filters.isNotEmpty()) add("f" to filters.joinToString(","))
        if (q.isNotBlank()) add("q" to q.trim())
    }.let { Routes.query(it) }
}

/** 網址 ↔ 畫面。Web 會同步網址列，Android 用在通知與 yotp.huhm.cc 連結 */
data class RouteTarget(val tab: Tab, val route: Route? = null, val explore: ExploreFilters? = null)

object Routes {
    /** 不用登入也能看的頁面 */
    val PUBLIC = setOf("/download", "/about", "/changelog", "/support", "/privacy", "/terms", "/signin", "/signup")

    private val FACILITIES = setOf("toilet", "water", "nursing", "elevator", "locker", "pharmacy", "hospital", "police")

    fun normalize(path: String?): String {
        if (path.isNullOrBlank()) return "/"
        val p = path.substringBefore('?').substringBefore('#').trimEnd('/')
        return if (p.isEmpty()) "/" else p
    }

    /** 這些參數代表「清單頁」，其他（area / line / f / q）是探索頁篩選 */
    private val LIST_KEYS = setOf("theme", "tags", "district", "grp", "category", "budgetMax", "openNow", "market")

    fun queryOf(raw: String?): Map<String, String> {
        val q = raw?.substringAfter('?', "")?.substringBefore('#').orEmpty()
        if (q.isEmpty()) return emptyMap()
        return q.split('&').filter { it.isNotEmpty() }.associate {
            decode(it.substringBefore('=').replace('+', ' ')) to decode(it.substringAfter('=', "").replace('+', ' '))
        }.filterValues { it.isNotEmpty() }
    }

    fun query(pairs: List<Pair<String, String>>): String = pairs.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }

    fun parse(raw: String?): RouteTarget? {
        val path = normalize(raw)
        val qs = queryOf(raw)
        val seg = path.trim('/').split('/').filter { it.isNotEmpty() }.map { decode(it) }
        if (seg.isEmpty()) return RouteTarget(Tab.Explore)
        val a = seg[0]
        val b = seg.getOrNull(1)
        if (a.startsWith("@") && a.length > 1) return RouteTarget(Tab.Threads, Route.Profile(a.drop(1)))
        if (a in FACILITIES && b == null) return RouteTarget(Tab.Essentials, Route.Facility(a))
        return when (a) {
            "explore" -> RouteTarget(Tab.Explore)
            "posts", "threads" -> RouteTarget(Tab.Threads)
            "transit" -> RouteTarget(Tab.Transit)
            "essentials" -> RouteTarget(Tab.Essentials)
            "me" -> RouteTarget(Tab.Me)
            "post", "t" -> b?.let { RouteTarget(Tab.Threads, Route.ThreadDetail(it)) }
            "compose" -> RouteTarget(Tab.Threads, Route.Compose(parentId = qs["reply"], quoteId = qs["quote"]))
            "places" -> if (qs.keys.any { it in LIST_KEYS }) {
                RouteTarget(Tab.Explore, Route.PlaceList("", "", qs.filterKeys { it in LIST_KEYS || it == "q" }))
            } else {
                RouteTarget(Tab.Explore, null, ExploreFilters(
                    q = qs["q"].orEmpty(),
                    filters = qs["f"]?.split(',')?.filter { it.isNotBlank() }.orEmpty(),
                    area = qs["area"], line = qs["line"],
                ))
            }
            "place" -> b?.let { RouteTarget(Tab.Explore, Route.PlaceDetail(it)) }
            "themes" -> RouteTarget(Tab.Explore, Route.Themes)
            "wheel" -> RouteTarget(Tab.Explore, Route.Wheel)
            "gacha" -> RouteTarget(Tab.Explore, Route.Gacha)
            "magazine" -> RouteTarget(Tab.Explore, if (b != null) Route.Article(b) else Route.Magazine)
            "night-markets" -> RouteTarget(Tab.Explore, if (b != null) Route.NightMarket(b) else Route.NightMarkets)
            "rain" -> RouteTarget(Tab.Explore, Route.Rain)
            "planner" -> RouteTarget(Tab.Me, Route.Planner)
            "sos" -> RouteTarget(Tab.Essentials, Route.Sos)
            "help-card" -> RouteTarget(Tab.Essentials, Route.HelpCard)
            "tax-refund" -> RouteTarget(Tab.Essentials, Route.Shopping)
            "departure" -> RouteTarget(Tab.Transit, Route.Departure)
            "alarm" -> RouteTarget(Tab.Transit, Route.Alarm)
            "favorites" -> RouteTarget(Tab.Me, Route.Favorites)
            "trips" -> RouteTarget(Tab.Me, Route.TripMap)
            "itineraries" -> RouteTarget(Tab.Me, Route.Itineraries)
            "settings" -> RouteTarget(Tab.Me, Route.Settings)
            "profile" -> RouteTarget(Tab.Me, Route.EditProfile)
            "privacy" -> RouteTarget(Tab.Me, Route.Legal(true))
            "terms" -> RouteTarget(Tab.Me, Route.Legal(false))
            "about" -> RouteTarget(Tab.Me, Route.About)
            "download" -> RouteTarget(Tab.Me, Route.Download)
            "map" -> RouteTarget(Tab.Explore, Route.MapView)
            "nearby" -> RouteTarget(Tab.Explore, Route.Nearby)
            "radio" -> RouteTarget(Tab.Explore, Route.Radio)
            "plan" -> when {
                qs["to"] != null -> RouteTarget(Tab.Transit, Route.Plan(qs["to"]))
                qs["lat"]?.toDoubleOrNull() != null && qs["lng"]?.toDoubleOrNull() != null -> RouteTarget(Tab.Transit, Route.Plan(null, qs["name"], qs["lat"]!!.toDouble(), qs["lng"]!!.toDouble()))
                else -> null
            }
            "changelog" -> RouteTarget(Tab.Me, Route.Changelog)
            "support" -> RouteTarget(Tab.Me, Route.Support)
            "notifications" -> RouteTarget(Tab.Me, Route.Notifications)
            "admin" -> RouteTarget(Tab.Me, Route.Admin(b ?: "overview"))
            "ads" -> when (b) {
                "new" -> RouteTarget(Tab.Me, Route.AdSubmit)
                "mine" -> RouteTarget(Tab.Me, Route.MyAds)
                "review" -> RouteTarget(Tab.Me, Route.AdAdmin)
                else -> null
            }
            "signin", "signup" -> RouteTarget(Tab.Explore)
            else -> null
        }
    }

    fun pathOf(tab: Tab, route: Route?, explore: ExploreFilters = ExploreFilters()): String = when (route) {
        null -> when (tab) {
            Tab.Explore -> if (explore.isEmpty) "/" else "/places?" + explore.toQuery()
            Tab.Threads -> "/posts"
            Tab.Transit -> "/transit"
            Tab.Essentials -> "/essentials"
            Tab.Me -> "/me"
        }
        is Route.PlaceDetail -> "/place/${encode(route.id)}"
        is Route.PlaceList -> "/places?" + query(route.params.entries.sortedBy { it.key }.map { it.key to it.value })
        Route.Themes -> "/themes"
        Route.Wheel -> "/wheel"
        Route.Gacha -> "/gacha"
        Route.Magazine -> "/magazine"
        is Route.Article -> "/magazine/${encode(route.id)}"
        Route.NightMarkets -> "/night-markets"
        is Route.NightMarket -> "/night-markets/${encode(route.id)}"
        Route.Rain -> "/rain"
        Route.Planner -> "/planner"
        is Route.ThreadDetail -> "/post/${encode(route.id)}"
        is Route.Compose -> when {
            route.parentId != null -> "/compose?reply=${encode(route.parentId)}"
            route.quoteId != null -> "/compose?quote=${encode(route.quoteId)}"
            else -> "/compose"
        }
        is Route.Profile -> "/@${encode(route.username)}"
        is Route.Facility -> "/${route.type}"
        Route.Sos -> "/sos"
        Route.HelpCard -> "/help-card"
        Route.Shopping -> "/tax-refund"
        Route.Departure -> "/departure"
        Route.Alarm -> "/alarm"
        Route.Favorites -> "/favorites"
        Route.TripMap -> "/trips"
        Route.Itineraries -> "/itineraries"
        Route.Settings -> "/settings"
        Route.EditProfile -> "/profile"
        is Route.Legal -> if (route.privacy) "/privacy" else "/terms"
        Route.AdSubmit -> "/ads/new"
        Route.MyAds -> "/ads/mine"
        Route.AdAdmin -> "/ads/review"
        Route.About -> "/about"
        Route.Download -> "/download"
        Route.MapView -> "/map"
        Route.Nearby -> "/nearby"
        Route.Radio -> "/radio"
        is Route.Plan -> if (route.placeId != null) "/plan?to=${encode(route.placeId)}" else "/plan?" + query(listOfNotNull(route.name?.let { "name" to it }, "lat" to route.lat.toString(), "lng" to route.lng.toString()))
        Route.Changelog -> "/changelog"
        Route.Support -> "/support"
        Route.Notifications -> "/notifications"
        is Route.Admin -> if (route.section == "overview") "/admin" else "/admin/${route.section}"
    }

    fun encode(s: String): String = buildString {
        for (ch in s) {
            if (ch.isLetterOrDigit() || ch in "-_.~") append(ch)
            else ch.toString().encodeToByteArray().forEach { b -> append('%'); append(((b.toInt() and 0xFF) or 0x100).toString(16).substring(1).uppercase()) }
        }
    }

    fun decode(s: String): String {
        if ('%' !in s) return s
        val bytes = ArrayList<Byte>()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '%' && i + 2 < s.length + 0 && i + 2 <= s.length - 1) {
                val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (v != null) { bytes.add(v.toByte()); i += 3; continue }
            }
            ch.toString().encodeToByteArray().forEach { bytes.add(it) }
            i++
        }
        return bytes.toByteArray().decodeToString()
    }
}
