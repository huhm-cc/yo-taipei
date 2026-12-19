package cc.huhm.yotaipei

import androidx.compose.runtime.staticCompositionLocalOf

// ======================================================================
//  型別安全雙語 i18n：繁體中文 zh-TW ＋ English en（介面內即時切換，無須重啟）
// ======================================================================

enum class Lang(val code: String, val label: String) {
    ZH("zh-TW", "繁體中文"),
    EN("en", "English"),
}

val LocalLang = staticCompositionLocalOf { Lang.ZH }
val LocalStrings = staticCompositionLocalOf<Strings> { ZhStrings }

fun stringsFor(lang: Lang): Strings = if (lang == Lang.EN) EnStrings else ZhStrings

interface Strings {
    // 導覽
    val tabExplore: String
    val tabFeed: String
    val tabPlanner: String
    val tabTransit: String
    val tabDeals: String
    val settings: String
    val spotDetail: String
    val postDetail: String
    val weatherDetail: String
    val phonePreview: String
    val exitPhonePreview: String
    val footerCredit: String

    // 共用
    val loading: String
    val loadingMore: String
    val retry: String
    val cancel: String
    val delete: String
    val deleted: String
    val save: String
    val saved: String
    val search: String
    val send: String
    val genericError: String
    val imageLoadFailed: String
    val indoor: String
    val allDistricts: String
    val allTaipei: String
    val traveler: String
    val justNow: String
    fun minutesAgo(n: Int): String
    fun hoursAgo(n: Int): String
    fun daysAgo(n: Int): String
    fun daysCount(n: Int): String
    fun minutes(n: Int): String
    fun minutesShort(n: Int): String

    // 探索
    fun greeting(hour: Int): String
    fun weatherLine(district: String, temp: Int?, desc: String, pop: Int?): String
    val weatherLoadingLine: String
    fun rainPrompt(districts: String): String
    val showIndoor: String
    val planRainyDay: String
    val noThanks: String
    val pixelMapTitle: String
    val mapHint: String
    fun category(c: String): String
    val searchSpots: String
    val rainyBackup: String
    fun resultsCount(n: Int): String
    fun spotTag(t: String): String
    val noSpots: String
    val noEvents: String
    val myFavorites: String
    val favoritesIntro: String
    val noFavorites: String
    val addedToFavorites: String
    val removedFromFavorites: String

    // 景點詳情
    val favorited: String
    val addFavorite: String
    val checkIn: String
    val checkedInToday: String
    val alreadyCheckedIn: String
    val checkInSuccess: String
    val writePost: String
    val openMap: String
    val address: String
    val openingHours: String
    val transport: String
    val hoursDisclaimer: String
    fun spotStats(checkins: Int, favorites: Int, posts: Int): String
    fun weatherNow(district: String): String
    fun popShort(pop: Int?): String
    val relatedPosts: String
    val noRelatedPosts: String

    // 廣告
    val freeAdTitle: String
    val freeAdPitch: String
    val freeAdIntro: String
    val postFreeAd: String
    val sponsored: String
    val openWebsite: String
    val adDisclaimer: String
    fun adCategory(c: String): String
    val freeAds: String
    val submitAd: String
    val submitAdFree: String
    val myAds: String
    val adminReview: String
    val liveAds: String
    val noAdsYet: String
    val adSubmitIntro: String
    val merchantName: String
    val adCategoryLabel: String
    val adHeadline: String
    val adHeadlineHint: String
    val adDescription: String
    val adDescriptionHint: String
    val adOffer: String
    val adOfferHint: String
    val adLink: String
    val adPhone: String
    val adEmail: String
    val adPlan: String
    val adTerms: String
    val fillRequired: String
    val agreeTermsFirst: String
    val adSubmittedTitle: String
    val adLiveNow: String
    val adPendingReview: String
    val noMyAds: String
    fun adStatus(status: String): String
    fun adPeriod(start: String, end: String): String
    fun adPlanDays(days: Int): String
    fun adStats(impressions: Int, clicks: Int): String
    fun reviewNote(note: String): String
    val withdrawAd: String
    val withdrawAdConfirm: String
    val adminIntro: String
    val noAdsInQueue: String
    fun submittedAt(time: String): String
    val reviewNoteHint: String
    val approve: String
    val reject: String
    val approved: String
    val rejected: String

    // 動態牆
    val feedIntro: String
    val allTags: String
    fun postTag(t: String): String
    val noPosts: String
    val newPost: String
    val deletePost: String
    val deletePostConfirm: String
    fun commentsTitle(n: Int): String
    val noComments: String
    val writeComment: String
    val composeIntro: String
    val postTitle: String
    val postTitleHint: String
    val postContent: String
    val postContentHint: String
    val chooseDistrict: String
    val chooseTag: String
    val chooseSticker: String
    val noSticker: String
    val photo: String
    val imageUrlHint: String
    val upload: String
    val uploading: String
    val uploadDone: String
    val relatedSpot: String
    val noSpot: String
    val publish: String
    val publishing: String
    val published: String
    val fillTitleAndContent: String

    // AI 排程
    val plannerIntro: String
    val ruleEngine: String
    fun plannerRainNotice(pop: Int): String
    val tripDays: String
    val companionLabel: String
    fun companion(c: String): String
    val interestsLabel: String
    fun interest(i: String): String
    val generatePlan: String
    val generating: String
    val aiThinking: String
    val aiThinkingHint: String
    val yourPlan: String
    fun dayN(n: Int): String
    val itineraryName: String
    val saveItinerary: String
    val updateItinerary: String
    val itinerarySaved: String
    val myItineraries: String
    val noItineraries: String
    val deleteItinerary: String
    fun deleteItineraryConfirm(title: String): String
    fun defaultTripTitle(days: Int, companionLabel: String): String
    val replaceSpot: String
    val replaceSpotHint: String

    // 交通
    val metro: String
    val bus: String
    val youbike: String
    val autoRefresh: String
    val metroLines: String
    fun lineStatus(status: String): String
    val liveTrains: String
    val noLiveTrains: String
    val toward: String
    val arriving: String
    val busEta: String
    val busRouteHint: String
    fun direction(d: Int): String
    val youbikeTitle: String
    val searchStation: String
    val sortByBikes: String
    val youbikeLegend: String
    val noStations: String
    fun bikesAvailable(n: Int): String
    fun docksAvailable(n: Int): String

    // 天氣優惠
    val weatherBoard: String
    val coupons: String
    val badges: String
    val cwaTitle: String
    val demoWeather: String
    fun staleWeather(time: String): String
    fun updatedAt(time: String): String
    val cwaCredit: String
    val precipitation: String
    val feelsLike: String
    val humidity: String
    val comfort: String
    val wind: String
    val observation: String
    val forecast3h: String
    val couponIntro: String
    val noCoupons: String
    fun validUntil(date: String): String
    fun stockLeft(n: Int): String
    val showBarcode: String
    val redeem: String
    val redeeming: String
    fun redeemConfirm(title: String): String
    val redeemBarcode: String
    val showToStaff: String
    fun redeemedAt(time: String): String
    val badgeIntro: String
    fun badgeProgress(unlocked: Int, total: Int): String
    fun badgeSource(source: String?): String
    val locked: String
    val badgeHint: String
    val badgeUnlockedTitle: String
    fun badgeUnlockedToast(district: String): String
    val viewBadges: String

    // 設定
    val nickname: String
    fun profileStats(posts: Int, favorites: Int, badges: Int, itineraries: Int): String
    val language: String
    val theme: String
    val dayMode: String
    val nightMode: String
    val server: String
    fun serverHint(default: String): String
    val resetDefault: String
    val adminToken: String
    val about: String
    fun featureStatus(ai: Boolean, cwa: Boolean, tdx: Boolean): String
    val credits: String
}

// ----------------------------------------------------------------------
//  繁體中文
// ----------------------------------------------------------------------
object ZhStrings : Strings {
    override val tabExplore = "探索地圖"
    override val tabFeed = "台北動態牆"
    override val tabPlanner = "AI 排程"
    override val tabTransit = "即時交通"
    override val tabDeals = "天氣優惠"
    override val settings = "設定"
    override val spotDetail = "圖鑑詳情"
    override val postDetail = "貼文"
    override val weatherDetail = "行政區天氣"
    override val phonePreview = "手機模擬視框"
    override val exitPhonePreview = "離開手機預覽"
    override val footerCredit = "氣象資料：交通部中央氣象署"

    override val loading = "包仔讀取中"
    override val loadingMore = "載入更多"
    override val retry = "重試"
    override val cancel = "取消"
    override val delete = "刪除"
    override val deleted = "已刪除"
    override val save = "儲存"
    override val saved = "已儲存"
    override val search = "查詢"
    override val send = "送出"
    override val genericError = "發生錯誤，請稍後再試"
    override val imageLoadFailed = "圖片無法載入"
    override val indoor = "室內"
    override val allDistricts = "全部行政區"
    override val allTaipei = "全台北"
    override val traveler = "旅人"
    override val justNow = "剛剛"
    override fun minutesAgo(n: Int) = "$n 分鐘前"
    override fun hoursAgo(n: Int) = "$n 小時前"
    override fun daysAgo(n: Int) = "$n 天前"
    override fun daysCount(n: Int) = "$n 天"
    override fun minutes(n: Int) = "$n 分鐘"
    override fun minutesShort(n: Int) = "$n 分"

    override fun greeting(hour: Int) = when (hour) {
        in 5..10 -> "早安！"
        in 11..13 -> "午安！"
        in 14..17 -> "午後好！"
        in 18..22 -> "晚安，夜市時間到了！"
        else -> "夜深了，早點休息！"
    }
    override fun weatherLine(district: String, temp: Int?, desc: String, pop: Int?) =
        "${district}現在 ${temp?.let { "$it°C" } ?: "--"}・$desc，降雨機率 ${pop?.let { "$it%" } ?: "--"}。我是導遊包仔，點地圖選一區開始探索吧！"
    override val weatherLoadingLine = "我是導遊包仔，正在幫你看中央氣象署的最新天氣…"
    override fun rainPrompt(districts: String) = "包仔偵測到 $districts 降雨機率偏高，要不要改走「台北雨天室內備案」？"
    override val showIndoor = "看室內景點"
    override val planRainyDay = "AI 排雨天行程"
    override val noThanks = "不用了"
    override val pixelMapTitle = "像素台北 12 行政區"
    override val mapHint = "點地圖上的區塊即可篩選該區景點、夜市美食與住宿，再點一次取消。"
    override fun category(c: String) = when (c) {
        "all" -> "全部"
        "attraction" -> "景點"
        "food" -> "美食"
        "stay" -> "住宿"
        "event" -> "活動"
        else -> c
    }
    override val searchSpots = "搜尋景點、美食、地址…"
    override val rainyBackup = "雨天備案"
    override fun resultsCount(n: Int) = "共 $n 筆"
    override fun spotTag(t: String) = when (t) {
        "heritage" -> "古蹟"
        "nightmarket" -> "夜市"
        "trail" -> "步道"
        "family" -> "親子"
        "romantic" -> "約會"
        "art" -> "藝文"
        "view" -> "景觀"
        "shopping" -> "逛街"
        "food" -> "美食"
        "indoor" -> "室內"
        else -> t
    }
    override val noSpots = "這裡還沒有資料，換個條件試試看！"
    override val noEvents = "近期沒有活動"
    override val myFavorites = "我的收藏夾"
    override val favoritesIntro = "收藏會同步到雲端（Turso），換裝置也不會不見喔！"
    override val noFavorites = "還沒有收藏，去圖鑑點愛心吧！"
    override val addedToFavorites = "已加入收藏夾"
    override val removedFromFavorites = "已從收藏夾移除"

    override val favorited = "已收藏"
    override val addFavorite = "收藏"
    override val checkIn = "打卡"
    override val checkedInToday = "今日已打卡"
    override val alreadyCheckedIn = "今天已經在這裡打過卡囉"
    override val checkInSuccess = "打卡成功！"
    override val writePost = "寫遊記"
    override val openMap = "開啟地圖"
    override val address = "地址"
    override val openingHours = "營業時間"
    override val transport = "交通方式"
    override val hoursDisclaimer = "＊營業時間僅供參考，請以官方公告為準。"
    override fun spotStats(checkins: Int, favorites: Int, posts: Int) = "打卡 $checkins・收藏 $favorites・遊記 $posts"
    override fun weatherNow(district: String) = "$district 現在天氣"
    override fun popShort(pop: Int?) = "降雨 ${pop?.let { "$it%" } ?: "--"}"
    override val relatedPosts = "相關遊記"
    override val noRelatedPosts = "還沒有人寫這裡的遊記，搶頭香吧！"

    override val freeAdTitle = "免費廣告刊登"
    override val freeAdPitch = "在地店家免費曝光，點我立即刊登！"
    override val freeAdIntro = "台北在地店家、小農、工作室都可以免費刊登 7／14／30 天，審核通過後會出現在探索首頁輪播與動態牆，還能看到曝光與點擊數。"
    override val postFreeAd = "我也要免費刊登"
    override val sponsored = "在地推薦"
    override val openWebsite = "前往網站"
    override val adDisclaimer = "＊廣告內容由店家自行提供，遊台北不負擔保責任。"
    override fun adCategory(c: String) = when (c) {
        "food" -> "餐飲"
        "stay" -> "住宿"
        "shop" -> "購物"
        "experience" -> "體驗"
        "event" -> "活動"
        "service" -> "服務"
        else -> c
    }
    override val freeAds = "免費刊登"
    override val submitAd = "刊登免費廣告"
    override val submitAdFree = "免費送出刊登"
    override val myAds = "我的刊登"
    override val adminReview = "審核後台"
    override val liveAds = "目前上架中的在地廣告"
    override val noAdsYet = "目前沒有上架的廣告，快來搶第一個位置！"
    override val adSubmitIntro = "填好下面的資料就能免費刊登，送出後由管理員審核（通常 1 個工作天內）。"
    override val merchantName = "店家名稱"
    override val adCategoryLabel = "店家類別"
    override val adHeadline = "廣告標題"
    override val adHeadlineHint = "例：手工小籠包限時 9 折"
    override val adDescription = "廣告內容"
    override val adDescriptionHint = "介紹你的店家特色、營業時間與地點（10～300 字）"
    override val adOffer = "優惠內容（選填）"
    override val adOfferHint = "例：出示 App 畫面送飲料"
    override val adLink = "店家網址（選填）"
    override val adPhone = "電話（選填）"
    override val adEmail = "聯絡 Email（不公開）"
    override val adPlan = "刊登天數"
    override val adTerms = "我確認刊登內容真實合法，不含博弈、色情、詐騙等違規資訊，並同意遊台北可下架不當內容。"
    override val fillRequired = "請填寫所有必填欄位（＊）"
    override val agreeTermsFirst = "請先勾選同意刊登規範"
    override val adSubmittedTitle = "刊登已送出"
    override val adLiveNow = "太棒了！你的廣告已經上架，馬上就會出現在首頁輪播。"
    override val adPendingReview = "收到！管理員審核通過後就會上架，可以在「我的刊登」查看進度。"
    override val noMyAds = "你還沒有刊登過廣告"
    override fun adStatus(status: String) = when (status) {
        "pending" -> "審核中"
        "approved" -> "已上架"
        "rejected" -> "未通過"
        "withdrawn" -> "已下架"
        else -> status
    }
    override fun adPeriod(start: String, end: String) = "刊登期間：$start ～ $end"
    override fun adPlanDays(days: Int) = "方案：$days 天"
    override fun adStats(impressions: Int, clicks: Int) = "曝光 $impressions 次・點擊 $clicks 次"
    override fun reviewNote(note: String) = "審核備註：$note"
    override val withdrawAd = "下架廣告"
    override val withdrawAdConfirm = "確定要下架這則廣告嗎？下架後無法復原。"
    override val adminIntro = "管理員審核後台：通過後廣告會依方案天數自動上架與到期。"
    override val noAdsInQueue = "沒有待處理的廣告"
    override fun submittedAt(time: String) = "送出時間：$time"
    override val reviewNoteHint = "審核備註（選填，會顯示給店家）"
    override val approve = "通過"
    override val reject = "退回"
    override val approved = "已通過並上架"
    override val rejected = "已退回"

    override val feedIntro = "台北玩家動態牆：分享踩點、美食心得、避雷提醒、即時路況與天氣回報！"
    override val allTags = "全部"
    override fun postTag(t: String) = when (t) {
        "checkin" -> "踩點"
        "food" -> "美食"
        "avoid" -> "避雷"
        "traffic" -> "即時路況"
        "weather" -> "天氣回報"
        else -> t
    }
    override val noPosts = "還沒有貼文，來當第一個分享的人吧！"
    override val newPost = "發布貼文"
    override val deletePost = "刪除貼文"
    override val deletePostConfirm = "確定要刪除這篇貼文嗎？留言與按讚也會一併刪除。"
    override fun commentsTitle(n: Int) = "留言（$n）"
    override val noComments = "還沒有留言"
    override val writeComment = "寫下你的留言…"
    override val composeIntro = "寫下你的台北遊記！選一張像素心情貼紙或上傳照片，就能做成拍立得卡片。"
    override val postTitle = "標題"
    override val postTitleHint = "例：象山夜景超美"
    override val postContent = "內文"
    override val postContentHint = "分享你的體驗、小撇步或即時狀況…"
    override val chooseDistrict = "選擇行政區"
    override val chooseTag = "分類標籤"
    override val chooseSticker = "像素心情貼紙"
    override val noSticker = "不使用"
    override val photo = "圖片"
    override val imageUrlHint = "貼上圖片網址或按右側上傳"
    override val upload = "上傳"
    override val uploading = "上傳中"
    override val uploadDone = "圖片上傳完成"
    override val relatedSpot = "關聯景點"
    override val noSpot = "不指定"
    override val publish = "發布"
    override val publishing = "送出中…"
    override val published = "發布成功！"
    override val fillTitleAndContent = "請填寫標題與內文"

    override val plannerIntro = "告訴包仔天數、同行夥伴與興趣，AI 會用台北真實景點幫你排好每日行程，排完還能拖拉調整、替換景點並存到雲端。"
    override val ruleEngine = "內建規則引擎"
    override fun plannerRainNotice(pop: Int) = "目前台北平均降雨機率 $pop%，AI 會優先安排室內雨天備案。"
    override val tripDays = "旅遊天數"
    override val companionLabel = "同行夥伴"
    override fun companion(c: String) = when (c) {
        "solo" -> "獨旅"
        "couple" -> "情侶"
        "family" -> "親子"
        "friends" -> "朋友"
        else -> c
    }
    override val interestsLabel = "興趣偏好（可複選）"
    override fun interest(i: String) = when (i) {
        "heritage" -> "古蹟"
        "nightmarket" -> "夜市"
        "trail" -> "步道"
        "rainy" -> "雨天備案"
        "food" -> "美食"
        "art" -> "藝文"
        "shopping" -> "購物"
        "view" -> "夜景"
        else -> i
    }
    override val generatePlan = "AI 生成行程"
    override val generating = "生成中…"
    override val aiThinking = "包仔正在請 AI 排行程"
    override val aiThinkingHint = "NVIDIA Nemotron 運算中，通常 5～20 秒"
    override val yourPlan = "你的台北行程"
    override fun dayN(n: Int) = "第 $n 天"
    override val itineraryName = "行程名稱"
    override val saveItinerary = "儲存到雲端"
    override val updateItinerary = "更新行程"
    override val itinerarySaved = "行程已儲存到 Turso 雲端"
    override val myItineraries = "我的行程"
    override val noItineraries = "還沒有儲存的行程"
    override val deleteItinerary = "刪除行程"
    override fun deleteItineraryConfirm(title: String) = "確定要刪除「$title」嗎？"
    override fun defaultTripTitle(days: Int, companionLabel: String) = "台北 $days 日${companionLabel}行"
    override val replaceSpot = "替換景點"
    override val replaceSpotHint = "選一個同類型的景點取代目前這一站（同區優先）。"

    override val metro = "捷運"
    override val bus = "公車"
    override val youbike = "YouBike"
    override val autoRefresh = "每 30 秒自動更新"
    override val metroLines = "台北捷運路線狀態"
    override fun lineStatus(status: String) = when (status) {
        "normal" -> "營運正常"
        "alert" -> "營運異常"
        else -> "狀態未知"
    }
    override val liveTrains = "列車即時到站"
    override val noLiveTrains = "目前沒有列車資料"
    override val toward = "往"
    override val arriving = "進站中"
    override val busEta = "公車預估到站"
    override val busRouteHint = "輸入路線，例如 307"
    override fun direction(d: Int) = if (d == 0) "去程" else "返程"
    override val youbikeTitle = "YouBike 2.0 即時車位"
    override val searchStation = "搜尋站點名稱"
    override val sortByBikes = "可借多優先"
    override val youbikeLegend = "像素電力格 = 可借車輛 / 總車位，綠色充足、黃色偏少、紅色快沒車。點站點可開地圖。"
    override val noStations = "這區沒有符合的站點"
    override fun bikesAvailable(n: Int) = "可借 $n"
    override fun docksAvailable(n: Int) = "可還 $n"

    override val weatherBoard = "氣象看板"
    override val coupons = "優惠券"
    override val badges = "集章"
    override val cwaTitle = "台北 12 區即時天氣"
    override val demoWeather = "示範資料（尚未設定 CWA 金鑰或尚未同步）"
    override fun staleWeather(time: String) = "資料可能過期（最後更新 $time）"
    override fun updatedAt(time: String) = "每 10 分鐘自動同步・更新於 $time"
    override val cwaCredit = "資料來源：交通部中央氣象署開放資料（F-D0047-061、O-A0001-001）"
    override val precipitation = "降雨機率"
    override val feelsLike = "體感溫度"
    override val humidity = "相對濕度"
    override val comfort = "舒適度"
    override val wind = "風速"
    override val observation = "即時觀測"
    override val forecast3h = "未來逐 3 小時預報"
    override val couponIntro = "在地合作店家優惠！兌換後出示像素核銷條碼，還能解鎖該區的 8-bit 紀念徽章。"
    override val noCoupons = "目前沒有優惠券"
    override fun validUntil(date: String) = "至 $date"
    override fun stockLeft(n: Int) = "剩 $n 張"
    override val showBarcode = "出示條碼"
    override val redeem = "兌換"
    override val redeeming = "兌換中…"
    override fun redeemConfirm(title: String) = "要兌換「$title」嗎？每張優惠券每人限兌換一次。"
    override val redeemBarcode = "像素核銷條碼"
    override val showToStaff = "請將此畫面出示給店員掃描核銷。"
    override fun redeemedAt(time: String) = "兌換時間：$time"
    override val badgeIntro = "在各行政區打卡或使用優惠券，就能解鎖 12 區的 8-bit 台北紀念徽章！"
    override fun badgeProgress(unlocked: Int, total: Int) = if (unlocked >= total) "全台北制霸！" else "已收集 $unlocked 枚徽章"
    override fun badgeSource(source: String?) = when (source) {
        "checkin" -> "打卡解鎖"
        "coupon" -> "優惠解鎖"
        else -> "已解鎖"
    }
    override val locked = "未解鎖"
    override val badgeHint = "小提示：到景點詳情按「打卡」，或在優惠券頁兌換，就能解鎖該區徽章。"
    override val badgeUnlockedTitle = "解鎖新徽章！"
    override fun badgeUnlockedToast(district: String) = "恭喜解鎖「$district」8-bit 紀念徽章！"
    override val viewBadges = "查看我的徽章"

    override val nickname = "暱稱"
    override fun profileStats(posts: Int, favorites: Int, badges: Int, itineraries: Int) = "貼文 $posts・收藏 $favorites・徽章 $badges・行程 $itineraries"
    override val language = "語言 Language"
    override val theme = "外觀"
    override val dayMode = "日間・台北晴空"
    override val nightMode = "夜間・夜市燈火"
    override val server = "API 伺服器"
    override fun serverHint(default: String) = "留空則使用預設：$default（Cloudflare Pages）"
    override val resetDefault = "恢復預設"
    override val adminToken = "管理員權杖（審核免費廣告用）"
    override val about = "關於遊台北"
    override fun featureStatus(ai: Boolean, cwa: Boolean, tdx: Boolean) =
        "AI 行程：${if (ai) "NVIDIA Nemotron 已啟用" else "規則引擎"}・CWA 氣象：${if (cwa) "已連線" else "示範資料"}・TDX 交通：${if (tdx) "已連線" else "未設定"}"
    override val credits = "字型：俐方體 11 號（Cubic 11）、Press Start 2P、VT323（SIL OFL）。像素圖示與地標皆為原創。資料：中央氣象署、TDX 運輸資料流通服務、臺北市資料大平臺。"
}

// ----------------------------------------------------------------------
//  English
// ----------------------------------------------------------------------
object EnStrings : Strings {
    override val tabExplore = "Explore"
    override val tabFeed = "Feed"
    override val tabPlanner = "AI Plan"
    override val tabTransit = "Transit"
    override val tabDeals = "Weather+Deals"
    override val settings = "Settings"
    override val spotDetail = "Spot details"
    override val postDetail = "Post"
    override val weatherDetail = "District weather"
    override val phonePreview = "Phone preview"
    override val exitPhonePreview = "Exit phone preview"
    override val footerCredit = "Weather data: Central Weather Administration"

    override val loading = "Bao is loading"
    override val loadingMore = "Loading more"
    override val retry = "Retry"
    override val cancel = "Cancel"
    override val delete = "Delete"
    override val deleted = "Deleted"
    override val save = "Save"
    override val saved = "Saved"
    override val search = "Search"
    override val send = "Send"
    override val genericError = "Something went wrong. Please try again."
    override val imageLoadFailed = "Image unavailable"
    override val indoor = "Indoor"
    override val allDistricts = "All districts"
    override val allTaipei = "All of Taipei"
    override val traveler = "Traveler"
    override val justNow = "just now"
    override fun minutesAgo(n: Int) = "${n}m ago"
    override fun hoursAgo(n: Int) = "${n}h ago"
    override fun daysAgo(n: Int) = "${n}d ago"
    override fun daysCount(n: Int) = if (n == 1) "1 day" else "$n days"
    override fun minutes(n: Int) = "$n min"
    override fun minutesShort(n: Int) = "$n min"

    override fun greeting(hour: Int) = when (hour) {
        in 5..10 -> "Good morning!"
        in 11..13 -> "Good afternoon!"
        in 14..17 -> "Hello there!"
        in 18..22 -> "Good evening — night market time!"
        else -> "It's late — get some rest!"
    }
    override fun weatherLine(district: String, temp: Int?, desc: String, pop: Int?) =
        "$district is ${temp?.let { "$it°C" } ?: "--"}, $desc, ${pop?.let { "$it%" } ?: "--"} chance of rain. I'm Bao, your guide — tap a district on the map to explore!"
    override val weatherLoadingLine = "I'm Bao, your guide. Fetching the latest CWA weather for you…"
    override fun rainPrompt(districts: String) = "Bao spotted a high chance of rain in $districts. Switch to the Taipei rainy-day indoor plan?"
    override val showIndoor = "Indoor spots"
    override val planRainyDay = "AI rainy-day plan"
    override val noThanks = "No thanks"
    override val pixelMapTitle = "Pixel Taipei · 12 districts"
    override val mapHint = "Tap a district to filter sights, night-market food and stays. Tap again to clear."
    override fun category(c: String) = when (c) {
        "all" -> "All"
        "attraction" -> "Sights"
        "food" -> "Food"
        "stay" -> "Stays"
        "event" -> "Events"
        else -> c
    }
    override val searchSpots = "Search sights, food, addresses…"
    override val rainyBackup = "Rainy-day"
    override fun resultsCount(n: Int) = "$n results"
    override fun spotTag(t: String) = when (t) {
        "heritage" -> "Heritage"
        "nightmarket" -> "Night market"
        "trail" -> "Trail"
        "family" -> "Family"
        "romantic" -> "Date"
        "art" -> "Arts"
        "view" -> "Views"
        "shopping" -> "Shopping"
        "food" -> "Food"
        "indoor" -> "Indoor"
        else -> t
    }
    override val noSpots = "Nothing here yet — try other filters!"
    override val noEvents = "No upcoming events"
    override val myFavorites = "My favorites"
    override val favoritesIntro = "Favorites sync to the cloud (Turso), so they follow you across devices!"
    override val noFavorites = "No favorites yet. Tap a heart in the guide!"
    override val addedToFavorites = "Added to favorites"
    override val removedFromFavorites = "Removed from favorites"

    override val favorited = "Saved"
    override val addFavorite = "Save"
    override val checkIn = "Check in"
    override val checkedInToday = "Checked in today"
    override val alreadyCheckedIn = "You already checked in here today"
    override val checkInSuccess = "Checked in!"
    override val writePost = "Write a post"
    override val openMap = "Open map"
    override val address = "Address"
    override val openingHours = "Opening hours"
    override val transport = "Getting there"
    override val hoursDisclaimer = "* Hours are for reference only; please check official sources."
    override fun spotStats(checkins: Int, favorites: Int, posts: Int) = "$checkins check-ins · $favorites saves · $posts posts"
    override fun weatherNow(district: String) = "Weather in $district now"
    override fun popShort(pop: Int?) = "Rain ${pop?.let { "$it%" } ?: "--"}"
    override val relatedPosts = "Related posts"
    override val noRelatedPosts = "No posts about this place yet — be the first!"

    override val freeAdTitle = "Free local ads"
    override val freeAdPitch = "Local shops get free exposure — list yours now!"
    override val freeAdIntro = "Taipei shops, farmers and studios can list a free ad for 7 / 14 / 30 days. Approved ads appear in the Explore carousel and the Feed, with impression and click stats."
    override val postFreeAd = "List my free ad"
    override val sponsored = "Local pick"
    override val openWebsite = "Website"
    override val adDisclaimer = "* Ads are provided by merchants; YoTaipei makes no guarantees."
    override fun adCategory(c: String) = when (c) {
        "food" -> "Food & drink"
        "stay" -> "Stay"
        "shop" -> "Shopping"
        "experience" -> "Experience"
        "event" -> "Event"
        "service" -> "Service"
        else -> c
    }
    override val freeAds = "Free ads"
    override val submitAd = "List a free ad"
    override val submitAdFree = "Submit for free"
    override val myAds = "My ads"
    override val adminReview = "Review queue"
    override val liveAds = "Live local ads"
    override val noAdsYet = "No live ads yet — grab the first spot!"
    override val adSubmitIntro = "Fill in the form to list for free. An admin reviews submissions (usually within 1 business day)."
    override val merchantName = "Business name"
    override val adCategoryLabel = "Category"
    override val adHeadline = "Headline"
    override val adHeadlineHint = "e.g. Handmade dumplings 10% off"
    override val adDescription = "Description"
    override val adDescriptionHint = "What makes you special, opening hours, location (10–300 chars)"
    override val adOffer = "Offer (optional)"
    override val adOfferHint = "e.g. Free drink with the app"
    override val adLink = "Website (optional)"
    override val adPhone = "Phone (optional)"
    override val adEmail = "Contact email (private)"
    override val adPlan = "Duration"
    override val adTerms = "I confirm this listing is truthful and legal (no gambling, adult content or scams) and agree YoTaipei may remove inappropriate content."
    override val fillRequired = "Please fill in all required fields (*)"
    override val agreeTermsFirst = "Please agree to the listing rules first"
    override val adSubmittedTitle = "Ad submitted"
    override val adLiveNow = "Great! Your ad is live and will show in the home carousel."
    override val adPendingReview = "Got it! It goes live once approved. Track it in \"My ads\"."
    override val noMyAds = "You haven't listed any ads yet"
    override fun adStatus(status: String) = when (status) {
        "pending" -> "In review"
        "approved" -> "Live"
        "rejected" -> "Rejected"
        "withdrawn" -> "Withdrawn"
        else -> status
    }
    override fun adPeriod(start: String, end: String) = "Running $start – $end"
    override fun adPlanDays(days: Int) = "Plan: $days days"
    override fun adStats(impressions: Int, clicks: Int) = "$impressions impressions · $clicks clicks"
    override fun reviewNote(note: String) = "Reviewer note: $note"
    override val withdrawAd = "Withdraw ad"
    override val withdrawAdConfirm = "Withdraw this ad? This can't be undone."
    override val adminIntro = "Admin review: approved ads go live and expire automatically based on their plan."
    override val noAdsInQueue = "Nothing to review"
    override fun submittedAt(time: String) = "Submitted $time"
    override val reviewNoteHint = "Note (optional, visible to the merchant)"
    override val approve = "Approve"
    override val reject = "Reject"
    override val approved = "Approved and live"
    override val rejected = "Rejected"

    override val feedIntro = "Taipei Player Feed: share check-ins, food reviews, places to avoid, live traffic and weather reports!"
    override val allTags = "All"
    override fun postTag(t: String) = when (t) {
        "checkin" -> "Check-in"
        "food" -> "Food"
        "avoid" -> "Avoid"
        "traffic" -> "Live traffic"
        "weather" -> "Weather"
        else -> t
    }
    override val noPosts = "No posts yet. Be the first to share!"
    override val newPost = "New post"
    override val deletePost = "Delete post"
    override val deletePostConfirm = "Delete this post? Its comments and likes will be removed too."
    override fun commentsTitle(n: Int) = "Comments ($n)"
    override val noComments = "No comments yet"
    override val writeComment = "Write a comment…"
    override val composeIntro = "Write your Taipei story! Pick a pixel mood sticker or upload a photo to make a polaroid card."
    override val postTitle = "Title"
    override val postTitleHint = "e.g. Elephant Mountain night view"
    override val postContent = "Content"
    override val postContentHint = "Share your experience, tips or live updates…"
    override val chooseDistrict = "District"
    override val chooseTag = "Tag"
    override val chooseSticker = "Pixel mood sticker"
    override val noSticker = "None"
    override val photo = "Image"
    override val imageUrlHint = "Paste an image URL or upload"
    override val upload = "Upload"
    override val uploading = "Uploading"
    override val uploadDone = "Image uploaded"
    override val relatedSpot = "Related spot"
    override val noSpot = "None"
    override val publish = "Publish"
    override val publishing = "Publishing…"
    override val published = "Published!"
    override val fillTitleAndContent = "Please add a title and content"

    override val plannerIntro = "Tell Bao your days, travel buddies and interests. The AI builds a daily timeline from real Taipei spots — then reorder, swap stops and save it to the cloud."
    override val ruleEngine = "Built-in rule engine"
    override fun plannerRainNotice(pop: Int) = "Average chance of rain in Taipei is $pop%. The AI will prioritise indoor rainy-day options."
    override val tripDays = "Trip length"
    override val companionLabel = "Travelling with"
    override fun companion(c: String) = when (c) {
        "solo" -> "Solo"
        "couple" -> "Couple"
        "family" -> "Family"
        "friends" -> "Friends"
        else -> c
    }
    override val interestsLabel = "Interests (pick any)"
    override fun interest(i: String) = when (i) {
        "heritage" -> "Heritage"
        "nightmarket" -> "Night markets"
        "trail" -> "Trails"
        "rainy" -> "Rainy-day"
        "food" -> "Food"
        "art" -> "Arts"
        "shopping" -> "Shopping"
        "view" -> "Night views"
        else -> i
    }
    override val generatePlan = "Generate with AI"
    override val generating = "Generating…"
    override val aiThinking = "Bao is asking the AI"
    override val aiThinkingHint = "NVIDIA Nemotron is thinking, usually 5–20 s"
    override val yourPlan = "Your Taipei plan"
    override fun dayN(n: Int) = "Day $n"
    override val itineraryName = "Itinerary name"
    override val saveItinerary = "Save to cloud"
    override val updateItinerary = "Update itinerary"
    override val itinerarySaved = "Itinerary saved to Turso"
    override val myItineraries = "My itineraries"
    override val noItineraries = "No saved itineraries yet"
    override val deleteItinerary = "Delete itinerary"
    override fun deleteItineraryConfirm(title: String) = "Delete \"$title\"?"
    override fun defaultTripTitle(days: Int, companionLabel: String) = "$days-day Taipei trip ($companionLabel)"
    override val replaceSpot = "Swap stop"
    override val replaceSpotHint = "Pick a spot of the same type to replace this stop (same district first)."

    override val metro = "Metro"
    override val bus = "Bus"
    override val youbike = "YouBike"
    override val autoRefresh = "Auto-refreshes every 30 s"
    override val metroLines = "Taipei Metro line status"
    override fun lineStatus(status: String) = when (status) {
        "normal" -> "Normal service"
        "alert" -> "Service alert"
        else -> "Status unknown"
    }
    override val liveTrains = "Live train board"
    override val noLiveTrains = "No live train data"
    override val toward = "To"
    override val arriving = "Arriving"
    override val busEta = "Bus arrivals"
    override val busRouteHint = "Route, e.g. 307"
    override fun direction(d: Int) = if (d == 0) "Outbound" else "Inbound"
    override val youbikeTitle = "YouBike 2.0 live docks"
    override val searchStation = "Search stations"
    override val sortByBikes = "Most bikes first"
    override val youbikeLegend = "Pixel battery = bikes available / total docks. Green plenty, yellow low, red almost empty. Tap a station for the map."
    override val noStations = "No matching stations here"
    override fun bikesAvailable(n: Int) = "$n bikes"
    override fun docksAvailable(n: Int) = "$n docks"

    override val weatherBoard = "Weather"
    override val coupons = "Coupons"
    override val badges = "Badges"
    override val cwaTitle = "Live weather · 12 districts"
    override val demoWeather = "Demo data (CWA key not set or not synced yet)"
    override fun staleWeather(time: String) = "Data may be stale (last update $time)"
    override fun updatedAt(time: String) = "Synced every 10 min · updated $time"
    override val cwaCredit = "Source: Central Weather Administration open data (F-D0047-061, O-A0001-001)"
    override val precipitation = "Chance of rain"
    override val feelsLike = "Feels like"
    override val humidity = "Humidity"
    override val comfort = "Comfort"
    override val wind = "Wind"
    override val observation = "Live observation"
    override val forecast3h = "3-hourly forecast"
    override val couponIntro = "Deals from local partners! Show the pixel barcode after redeeming and unlock that district's 8-bit badge."
    override val noCoupons = "No coupons right now"
    override fun validUntil(date: String) = "Until $date"
    override fun stockLeft(n: Int) = "$n left"
    override val showBarcode = "Show barcode"
    override val redeem = "Redeem"
    override val redeeming = "Redeeming…"
    override fun redeemConfirm(title: String) = "Redeem \"$title\"? Each coupon can be redeemed once per person."
    override val redeemBarcode = "Pixel redemption barcode"
    override val showToStaff = "Show this screen to the staff to scan."
    override fun redeemedAt(time: String) = "Redeemed $time"
    override val badgeIntro = "Check in or use coupons in each district to unlock all 12 8-bit Taipei badges!"
    override fun badgeProgress(unlocked: Int, total: Int) = if (unlocked >= total) "Taipei conquered!" else "$unlocked badges collected"
    override fun badgeSource(source: String?) = when (source) {
        "checkin" -> "Check-in"
        "coupon" -> "Coupon"
        else -> "Unlocked"
    }
    override val locked = "Locked"
    override val badgeHint = "Tip: tap \"Check in\" on a spot, or redeem a coupon, to unlock that district's badge."
    override val badgeUnlockedTitle = "New badge unlocked!"
    override fun badgeUnlockedToast(district: String) = "You unlocked the $district 8-bit badge!"
    override val viewBadges = "View my badges"

    override val nickname = "Nickname"
    override fun profileStats(posts: Int, favorites: Int, badges: Int, itineraries: Int) = "$posts posts · $favorites saves · $badges badges · $itineraries plans"
    override val language = "Language 語言"
    override val theme = "Theme"
    override val dayMode = "Day · Taipei sky"
    override val nightMode = "Night · Night-market lights"
    override val server = "API server"
    override fun serverHint(default: String) = "Leave empty to use the default: $default (Cloudflare Pages)"
    override val resetDefault = "Reset"
    override val adminToken = "Admin token (for reviewing free ads)"
    override val about = "About YoTaipei"
    override fun featureStatus(ai: Boolean, cwa: Boolean, tdx: Boolean) =
        "AI plans: ${if (ai) "NVIDIA Nemotron on" else "rule engine"} · CWA weather: ${if (cwa) "connected" else "demo"} · TDX transit: ${if (tdx) "connected" else "not set"}"
    override val credits = "Fonts: Cubic 11, Press Start 2P, VT323 (SIL OFL). All pixel icons and landmarks are original. Data: CWA, TDX, Taipei Open Data."
}
