package cc.huhm.yotaipei

/** 網址 ↔ 畫面。Web 會同步網址列，Android 用在通知與 yotaipei.pages.dev 連結 */
data class RouteTarget(val tab: Tab, val route: Route? = null)

object Routes {
    /** 不用登入也能看的頁面 */
    val PUBLIC = setOf("/about", "/changelog", "/support", "/privacy", "/terms", "/signin", "/signup")

    private val FACILITIES = setOf("toilet", "water", "nursing", "elevator", "locker", "pharmacy", "hospital", "police")

    fun normalize(path: String?): String {
        if (path.isNullOrBlank()) return "/"
        val p = path.substringBefore('?').substringBefore('#').trimEnd('/')
        return if (p.isEmpty()) "/" else p
    }

    fun parse(raw: String?): RouteTarget? {
        val path = normalize(raw)
        val seg = path.trim('/').split('/').filter { it.isNotEmpty() }.map { decode(it) }
        if (seg.isEmpty()) return RouteTarget(Tab.Explore)
        val a = seg[0]
        val b = seg.getOrNull(1)
        if (a.startsWith("@") && a.length > 1) return RouteTarget(Tab.Threads, Route.Profile(a.drop(1)))
        if (a in FACILITIES && b == null) return RouteTarget(Tab.Essentials, Route.Facility(a))
        return when (a) {
            "explore" -> RouteTarget(Tab.Explore)
            "threads" -> RouteTarget(Tab.Threads)
            "transit" -> RouteTarget(Tab.Transit)
            "essentials" -> RouteTarget(Tab.Essentials)
            "me" -> RouteTarget(Tab.Me)
            "t" -> b?.let { RouteTarget(Tab.Threads, Route.ThreadDetail(it)) }
            "compose" -> RouteTarget(Tab.Threads, Route.Compose())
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

    fun pathOf(tab: Tab, route: Route?): String = when (route) {
        null -> when (tab) {
            Tab.Explore -> "/"
            Tab.Threads -> "/threads"
            Tab.Transit -> "/transit"
            Tab.Essentials -> "/essentials"
            Tab.Me -> "/me"
        }
        is Route.PlaceDetail -> "/place/${encode(route.id)}"
        is Route.PlaceList -> pathOf(tab, null)
        Route.Themes -> "/themes"
        Route.Wheel -> "/wheel"
        Route.Gacha -> "/gacha"
        Route.Magazine -> "/magazine"
        is Route.Article -> "/magazine/${encode(route.id)}"
        Route.NightMarkets -> "/night-markets"
        is Route.NightMarket -> "/night-markets/${encode(route.id)}"
        Route.Rain -> "/rain"
        Route.Planner -> "/planner"
        is Route.ThreadDetail -> "/t/${encode(route.id)}"
        is Route.Compose -> "/compose"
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
        Route.Changelog -> "/changelog"
        Route.Support -> "/support"
        Route.Notifications -> "/notifications"
        is Route.Admin -> if (route.section == "overview") "/admin" else "/admin/${route.section}"
    }

    private fun encode(s: String): String = buildString {
        for (ch in s) {
            if (ch.isLetterOrDigit() || ch in "-_.~") append(ch)
            else ch.toString().encodeToByteArray().forEach { b -> append('%'); append(((b.toInt() and 0xFF) or 0x100).toString(16).substring(1).uppercase()) }
        }
    }

    private fun decode(s: String): String {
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
