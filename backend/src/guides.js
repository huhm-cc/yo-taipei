// 編輯整理的靜態內容：夜市、商圈、雨天室內動線、城市誌、懶人包、求助、退稅、伴手禮、機場
// 這些內容由人工整理，資料會變動，畫面上都會提醒以現場與官方公告為準。

export const NIGHT_MARKETS = [
  { id: 'shilin', district: 'shilin', nameZh: '士林夜市', nameEn: 'Shilin Night Market', lat: 25.088, lng: 121.5241, hours: '約 16:00–24:00', mrt: '劍潭站 1 號出口', spotId: 'sl-night-market' },
  { id: 'raohe', district: 'songshan', nameZh: '饒河街觀光夜市', nameEn: 'Raohe Street Night Market', lat: 25.0507, lng: 121.5775, hours: '約 17:00–24:00', mrt: '松山站 5 號出口', spotId: 'ss-raohe' },
  { id: 'ningxia', district: 'datong', nameZh: '寧夏夜市', nameEn: 'Ningxia Night Market', lat: 25.0559, lng: 121.5155, hours: '約 17:00–01:00', mrt: '雙連站 1 號出口步行 10 分鐘', spotId: 'dt-ningxia' },
  { id: 'huaxi', district: 'wanhua', nameZh: '華西街觀光夜市', nameEn: 'Huaxi Street Night Market', lat: 25.0381, lng: 121.4988, hours: '約 16:00–24:00', mrt: '龍山寺站 1 號出口', spotId: 'wh-huaxi' },
  { id: 'nanjichang', district: 'zhongzheng', nameZh: '南機場夜市', nameEn: 'Nanjichang Night Market', lat: 25.0283, lng: 121.5066, hours: '約 16:30–24:00', mrt: '小南門站步行 15 分鐘', spotId: null },
  { id: 'linjiang', district: 'daan', nameZh: '臨江街觀光夜市', nameEn: 'Linjiang Street Night Market', lat: 25.03, lng: 121.5543, hours: '約 18:00–24:00', mrt: '信義安和站 4 號出口', spotId: 'da-linjiang' },
  { id: 'shida', district: 'daan', nameZh: '師大夜市', nameEn: 'Shida Night Market', lat: 25.0244, lng: 121.5288, hours: '約 16:00–24:00', mrt: '台電大樓站 3 號出口', spotId: 'da-shida' },
  { id: 'gongguan', district: 'zhongzheng', nameZh: '公館夜市', nameEn: 'Gongguan Night Market', lat: 25.0145, lng: 121.5335, hours: '約 16:00–24:00', mrt: '公館站 1 號出口', spotId: null },
  { id: 'yansan', district: 'datong', nameZh: '延三夜市', nameEn: 'Yansan Night Market', lat: 25.066, lng: 121.5112, hours: '約 17:00–24:00', mrt: '大橋頭站 1 號出口', spotId: null },
  { id: 'liaoning', district: 'zhongshan', nameZh: '遼寧街夜市', nameEn: 'Liaoning Street Night Market', lat: 25.0493, lng: 121.542, hours: '約 17:00–01:00', mrt: '南京復興站 7 號出口', spotId: 'zs-liaoning' },
  { id: 'jingmei', district: 'wenshan', nameZh: '景美夜市', nameEn: 'Jingmei Night Market', lat: 24.993, lng: 121.541, hours: '約 15:00–24:00', mrt: '景美站 3 號出口', spotId: 'ws-jingmei' },
];

// 商圈（中心點＋半徑，公尺）
export const AREAS = [
  { id: 'ximen', nameZh: '西門町', nameEn: 'Ximending', lat: 25.0421, lng: 121.5078, r: 500 },
  { id: 'east', nameZh: '東區', nameEn: 'East District', lat: 25.0415, lng: 121.548, r: 700 },
  { id: 'xinyi', nameZh: '信義商圈', nameEn: 'Xinyi Shopping District', lat: 25.0378, lng: 121.5665, r: 700 },
  { id: 'zhongshan', nameZh: '中山南西', nameEn: 'Zhongshan / Nanxi', lat: 25.053, lng: 121.521, r: 500 },
  { id: 'mainstation', nameZh: '台北車站', nameEn: 'Taipei Main Station', lat: 25.0478, lng: 121.517, r: 450 },
  { id: 'yongkang', nameZh: '永康街', nameEn: 'Yongkang Street', lat: 25.032, lng: 121.5295, r: 350 },
  { id: 'shida', nameZh: '師大商圈', nameEn: 'Shida', lat: 25.0245, lng: 121.529, r: 400 },
  { id: 'gongguan', nameZh: '公館', nameEn: 'Gongguan', lat: 25.0145, lng: 121.534, r: 500 },
  { id: 'dadaocheng', nameZh: '大稻埕', nameEn: 'Dadaocheng', lat: 25.056, lng: 121.51, r: 500 },
  { id: 'nanjing', nameZh: '南京復興', nameEn: 'Nanjing Fuxing', lat: 25.052, lng: 121.544, r: 500 },
  { id: 'minsheng', nameZh: '民生社區', nameEn: 'Minsheng Community', lat: 25.059, lng: 121.558, r: 600 },
  { id: 'tianmu', nameZh: '天母', nameEn: 'Tianmu', lat: 25.117, lng: 121.53, r: 700 },
  { id: 'shilin', nameZh: '士林', nameEn: 'Shilin', lat: 25.0905, lng: 121.5245, r: 600 },
  { id: 'beitou', nameZh: '北投溫泉區', nameEn: 'Beitou Hot Springs', lat: 25.137, lng: 121.507, r: 600 },
  { id: 'neihu', nameZh: '內湖美麗華', nameEn: 'Neihu / Miramar', lat: 25.0835, lng: 121.5575, r: 600 },
  { id: 'jingmei', nameZh: '景美', nameEn: 'Jingmei', lat: 24.993, lng: 121.541, r: 500 },
];

// 雨天不淋雨的地下街、空橋與大型室內空間
export const SHELTERS = [
  { id: 'sh-taipei-mall', kind: 'underground', nameZh: '台北地下街', nameEn: 'Taipei City Mall (underground)', lat: 25.0496, lng: 121.517, noteZh: '台北車站往北門、市民大道方向的地下商店街，接 Y 區出口', noteEn: 'Underground arcade from Taipei Main Station toward Beimen, Y exits' },
  { id: 'sh-station-front', kind: 'underground', nameZh: '站前地下街', nameEn: 'Station Front Metro Mall', lat: 25.046, lng: 121.515, noteZh: '台北車站南側 K 區，連到館前路、新光三越站前店', noteEn: 'South side K zone, links to Guanqian Rd. and Shin Kong Mitsukoshi' },
  { id: 'sh-zhongshan-mall', kind: 'underground', nameZh: '中山地下街', nameEn: 'Zhongshan Metro Mall', lat: 25.05, lng: 121.5205, noteZh: '台北車站到中山站的地下書街（R 區），整段不用出地面', noteEn: 'R zone from Taipei Main to Zhongshan Station, fully underground' },
  { id: 'sh-east-mall', kind: 'underground', nameZh: '東區地下街', nameEn: 'East Metro Mall', lat: 25.0416, lng: 121.548, noteZh: '忠孝復興站到忠孝敦化站之間的地下商店街', noteEn: 'Between Zhongxiao Fuxing and Zhongxiao Dunhua stations' },
  { id: 'sh-xinyi-skywalk', kind: 'skywalk', nameZh: '信義空橋', nameEn: 'Xinyi Skywalk', lat: 25.039, lng: 121.566, noteZh: '市政府站一路以空橋串起百貨與台北 101，下雨也能逛', noteEn: 'Skybridges linking City Hall Station, department stores and Taipei 101' },
  { id: 'sh-qsquare', kind: 'mall', nameZh: '京站時尚廣場', nameEn: 'Q Square', lat: 25.049, lng: 121.5175, noteZh: '直通台北車站與機場捷運 A1，轉乘不淋雨', noteEn: 'Directly connected to Taipei Main and Airport MRT A1' },
];

// 懶人包：以資料庫條件組成
export const THEMES = [
  { id: 'rainy', titleZh: '下雨天也好逛', titleEn: 'Good on rainy days', filter: { indoor: true } },
  { id: 'museums', titleZh: '博物館與美術館', titleEn: 'Museums and galleries', filter: { categories: ['museum', 'gallery'] } },
  { id: 'cafes', titleZh: '咖啡館巡禮', titleEn: 'Café hopping', filter: { categories: ['cafe'] } },
  { id: 'cheap-eats', titleZh: '平價小吃', titleEn: 'Budget eats', filter: { grp: 'food', budgetMax: 1 } },
  { id: 'late-night', titleZh: '深夜還開', titleEn: 'Open late', filter: { tags: ['24h'], orCategories: ['bar'] } },
  { id: 'veggie', titleZh: '素食友善', titleEn: 'Vegetarian friendly', filter: { tags: ['vegetarian'] } },
  { id: 'family', titleZh: '帶小孩去', titleEn: 'With kids', filter: { tags: ['kids'] } },
  { id: 'accessible', titleZh: '輪椅友善', titleEn: 'Wheelchair friendly', filter: { tags: ['accessible'] } },
  { id: 'heritage', titleZh: '老台北', titleEn: 'Old Taipei', filter: { tags: ['heritage'] } },
  { id: 'views', titleZh: '看夜景看風景', titleEn: 'Views', filter: { tags: ['view'] } },
  { id: 'books', titleZh: '書店與圖書館', titleEn: 'Bookshops and libraries', filter: { categories: ['bookstore', 'library'] } },
  { id: 'hotsprings', titleZh: '北投泡湯', titleEn: 'Beitou hot springs', filter: { district: 'beitou', grps: ['sight', 'stay'] } },
  { id: 'stay', titleZh: '住哪裡', titleEn: 'Where to stay', filter: { grp: 'stay' } },
];

// 城市誌：風格聚落
export const MAGAZINE = [
  {
    id: 'dadaocheng', titleZh: '大稻埕：河港、茶行與布街', titleEn: 'Dadaocheng: river port, tea and fabric',
    district: 'datong', lat: 25.056, lng: 121.51,
    bodyZh: '大稻埕曾是淡水河畔最熱鬧的貿易港口，茶葉、布匹與南北貨從這裡進出。沿著迪化街走，可以看到閩南紅磚、洋樓與巴洛克立面並排，老字號中藥行、乾貨行旁邊開著選物店與咖啡館。永樂市場二樓是布料批發聚集地，適合挑手作材料。傍晚往大稻埕碼頭走，淡水河的夕陽和貨櫃市集是一天最好的收尾。年節前的年貨大街人潮最多，平日上午最好逛。',
    bodyEn: 'Dadaocheng was once the busiest trading port on the Tamsui River, moving tea, fabric and dried goods. Along Dihua Street, southern Fujian red brick, western-style shophouses and baroque facades stand side by side; old herbal and dried-goods stores sit next to design shops and cafés. The second floor of Yongle Market is the city\'s fabric hub. In the evening, walk to Dadaocheng Wharf for river sunsets and container stalls. It is busiest before Lunar New Year and calmest on weekday mornings.',
    placeIds: ['dt-dihua', 'dt-dadaocheng-wharf'],
  },
  {
    id: 'chifeng', titleZh: '赤峰街：從打鐵街到小店聚落', titleEn: 'Chifeng Street: from workshops to small shops',
    district: 'datong', lat: 25.0548, lng: 121.5205,
    bodyZh: '赤峰街過去以汽機車零件、五金與打鐵工坊聞名，近年老屋陸續改成咖啡館、古著店與小酒館，形成和中山站商圈截然不同的巷弄氣氛。白天還能聽到修車行的敲打聲，晚上則是小店亮燈的時間。旁邊的中山北路林蔭道和心中山線形公園，適合散步串連。',
    bodyEn: 'Chifeng Street was known for auto parts, hardware and metal workshops. Old buildings have turned into cafés, vintage stores and small bars, giving it a mood very different from the Zhongshan mall area nearby. Workshops still clank by day; small shops light up at night. The tree-lined Zhongshan North Road and the linear park make an easy walk.',
    placeIds: ['zs-chifeng'],
  },
  {
    id: 'fujin', titleZh: '富錦街：林蔭下的民生社區', titleEn: 'Fujin Street: Minsheng\'s tree-lined blocks',
    district: 'songshan', lat: 25.0605, lng: 121.5585,
    bodyZh: '民生社區是台北早期規劃的住宅區，街道寬、綠樹多，富錦街兩側的楓香樹把整條街包成綠色隧道。一樓店面多是選物店、花店、甜點和咖啡館，步調比東區慢很多。附近的民生公園和新中街市場，能看到在地人的日常。',
    bodyEn: 'Minsheng Community was one of Taipei\'s early planned neighborhoods, with wide, leafy streets. Sweetgum trees turn Fujin Street into a green tunnel, and ground floors hold concept stores, florists, dessert shops and cafés — a slower pace than the East District. Minsheng Park and the Xinzhong Street market show everyday local life.',
    placeIds: ['ss-minsheng'],
  },
  {
    id: 'yongkang', titleZh: '永康街與青田街：老宿舍與小吃', titleEn: 'Yongkang and Qingtian: old houses and snacks',
    district: 'daan', lat: 25.031, lng: 121.53,
    bodyZh: '永康街以小吃、甜點和茶行聞名，轉角就是排隊名店。往南走進青田街、溫州街一帶，日式宿舍和老樹藏在巷弄裡，有些修復成茶館與展覽空間。建議先在永康公園附近吃，再慢慢散步到青田街，避開正餐時段的人潮。',
    bodyEn: 'Yongkang Street is famous for snacks, desserts and tea shops. Walk south into Qingtian and Wenzhou Streets, where Japanese-era houses and old trees hide in the lanes; some are restored as teahouses and exhibition spaces. Eat near Yongkang Park first, then stroll to Qingtian Street outside meal-time rush.',
    placeIds: ['da-yongkang'],
  },
  {
    id: 'treasure-hill', titleZh: '寶藏巖：山坡上的藝術村', titleEn: 'Treasure Hill: an artist village on the slope',
    district: 'zhongzheng', lat: 25.0103, lng: 121.5325,
    bodyZh: '寶藏巖是新店溪畔依山而建的老聚落，房舍層層疊疊，現在以國際藝術村的形式保存，居民、駐村藝術家和展覽空間共存。從公館站步行約 15 分鐘，沿著階梯和窄巷往上走，頂端可以看到河岸和福和橋。部分空間有開放時間，請留意現場公告，參觀時放輕腳步。',
    bodyEn: 'Treasure Hill is an old hillside settlement by the Xindian River, preserved as an international artist village where residents, artists in residence and galleries coexist. It is about a 15-minute walk from Gongguan Station; climb the stairs and lanes for river views. Some spaces have set hours — check notices and keep noise down.',
    placeIds: [],
  },
  {
    id: 'beitou', titleZh: '北投：溫泉、硫磺谷與圖書館', titleEn: 'Beitou: hot springs, thermal valley and a library',
    district: 'beitou', lat: 25.137, lng: 121.507,
    bodyZh: '新北投支線一出站就是溫泉區。北投溫泉博物館是日治時期的公共浴場，木造二樓和彩繪玻璃很值得看；地熱谷冒著白煙，走近就聞得到硫磺味。北投圖書館是木造綠建築，坐在陽台看書很舒服。想泡湯可以選公共浴池或飯店湯屋，記得多喝水、別泡太久。',
    bodyEn: 'Step off the Xinbeitou branch line into the hot spring district. Beitou Hot Spring Museum was a public bathhouse with a wooden upper floor and stained glass; Thermal Valley steams with sulfur. The Beitou Library is a timber green building with lovely balconies. Choose a public bath or a hotel private bath — drink water and don\'t soak too long.',
    placeIds: ['bt-hotspring-museum', 'bt-thermal-valley', 'bt-library'],
  },
  {
    id: 'mengjia', titleZh: '艋舺：龍山寺與剝皮寮', titleEn: 'Monga: Longshan Temple and Bopiliao',
    district: 'wanhua', lat: 25.0368, lng: 121.4999,
    bodyZh: '萬華舊稱艋舺，是台北最早發展的地區之一。龍山寺香火從早到晚不斷，屋頂剪黏和石雕非常細緻；剝皮寮保留了清代到日治時期的街屋，常有展覽。周邊的青草巷、廣州街和華西街一路連到夜市，適合傍晚開始逛。',
    bodyEn: 'Wanhua, once called Monga, is one of Taipei\'s earliest districts. Longshan Temple is busy from dawn to night, with fine cut-tile and stone carving. Bopiliao preserves Qing and Japanese-era shophouses and often hosts exhibitions. Herb Alley, Guangzhou Street and Huaxi Street lead into the night markets — start in the late afternoon.',
    placeIds: ['wh-longshan', 'wh-bopiliao', 'wh-huaxi'],
  },
  {
    id: 'songshan-huashan', titleZh: '松菸與華山：老工廠的新日常', titleEn: 'Songshan and Huashan: old factories, new use',
    district: 'xinyi', lat: 25.0437, lng: 121.5606,
    bodyZh: '松山文創園區原是菸廠，華山 1914 原是酒廠，兩處都把廠房改成展覽、市集與設計小店。松菸的生態池和巴洛克花園很適合坐著休息；華山假日常有市集與快閃展。兩地搭捷運板南線就能串連，雨天時室內展館是好選擇。',
    bodyEn: 'Songshan Cultural Park was a tobacco factory and Huashan 1914 a winery; both now host exhibitions, markets and design shops. Songshan\'s pond and baroque garden are good for a break; Huashan often has weekend markets and pop-ups. Link them on the Bannan Line — the indoor halls are a good rainy-day plan.',
    placeIds: ['xy-songshan-park', 'zz-huashan'],
  },
];

// 求助
export const EMERGENCY_NUMBERS = [
  { number: '110', labelZh: '報案（警察）', labelEn: 'Police' },
  { number: '119', labelZh: '救護車、火警', labelEn: 'Ambulance / fire' },
  { number: '1999', labelZh: '台北市民當家熱線（市外請撥 02-2720-8889）', labelEn: 'Taipei citizen hotline (02-2720-8889 from outside Taipei)' },
  { number: '0800011765', labelZh: '觀光署旅遊諮詢熱線（24 小時，中英日韓）', labelEn: 'Tourism hotline (24h, multilingual)' },
  { number: '0221812345', labelZh: '台北捷運客服（含遺失物）', labelEn: 'Taipei Metro customer service (lost & found)' },
];

export const HOSPITALS = [
  { id: 'h-ntuh', nameZh: '臺大醫院', nameEn: 'National Taiwan University Hospital', address: '台北市中正區中山南路7號', phone: '+886-2-2312-3456', lat: 25.0405, lng: 121.5191, district: 'zhongzheng' },
  { id: 'h-vgh', nameZh: '臺北榮民總醫院', nameEn: 'Taipei Veterans General Hospital', address: '台北市北投區石牌路二段201號', phone: '+886-2-2871-2121', lat: 25.1203, lng: 121.5203, district: 'beitou' },
  { id: 'h-tsgh', nameZh: '三軍總醫院', nameEn: 'Tri-Service General Hospital', address: '台北市內湖區成功路二段325號', phone: '+886-2-8792-3311', lat: 25.0717, lng: 121.5899, district: 'neihu' },
  { id: 'h-mackay', nameZh: '馬偕紀念醫院台北院區', nameEn: 'MacKay Memorial Hospital (Taipei)', address: '台北市中山區中山北路二段92號', phone: '+886-2-2543-3535', lat: 25.0583, lng: 121.5225, district: 'zhongshan' },
  { id: 'h-tah', nameZh: '臺安醫院', nameEn: 'Taiwan Adventist Hospital', address: '台北市松山區八德路二段424號', phone: '+886-2-2771-8151', lat: 25.0481, lng: 121.5468, district: 'songshan' },
  { id: 'h-cathay', nameZh: '國泰綜合醫院', nameEn: 'Cathay General Hospital', address: '台北市大安區仁愛路四段280號', phone: '+886-2-2708-2121', lat: 25.0372, lng: 121.5536, district: 'daan' },
  { id: 'h-skh', nameZh: '新光醫院', nameEn: 'Shin Kong Wu Ho-Su Memorial Hospital', address: '台北市士林區文昌路95號', phone: '+886-2-2833-2211', lat: 25.0965, lng: 121.5208, district: 'shilin' },
  { id: 'h-tmuh', nameZh: '臺北醫學大學附設醫院', nameEn: 'Taipei Medical University Hospital', address: '台北市信義區吳興街252號', phone: '+886-2-2737-2181', lat: 25.0268, lng: 121.5627, district: 'xinyi' },
];

export const LOST_FOUND = [
  { titleZh: '捷運上遺失物品', titleEn: 'Lost on the MRT', bodyZh: '撥台北捷運客服 02-2181-2345，或到任一車站詢問處登記。', bodyEn: 'Call Taipei Metro at 02-2181-2345 or report at any station information counter.', phone: '+886-2-2181-2345' },
  { titleZh: '計程車上遺失物品', titleEn: 'Lost in a taxi', bodyZh: '保留乘車收據上的車號，撥 1999 或就近到派出所報案。', bodyEn: 'Keep the receipt with the plate number, call 1999 or report at a police station.', phone: '1999' },
  { titleZh: '證件或錢包遺失', titleEn: 'ID or wallet lost', bodyZh: '到最近的派出所報案並取得報案證明；護照遺失再聯繫所屬國家駐台辦事處。', bodyEn: 'Report at the nearest police station and get a report certificate; for a lost passport, contact your country\'s office in Taiwan.', phone: '110' },
];

// 一鍵求助大字卡（zh / en / ja / ko）
export const HELP_PHRASES = [
  { id: 'hospital', zh: '請帶我到最近的醫院', en: 'Please take me to the nearest hospital', ja: '一番近い病院に連れて行ってください', ko: '가장 가까운 병원으로 데려다 주세요' },
  { id: 'ambulance', zh: '請幫我叫救護車', en: 'Please call an ambulance', ja: '救急車を呼んでください', ko: '구급차를 불러 주세요' },
  { id: 'police', zh: '請幫我報警', en: 'Please call the police', ja: '警察を呼んでください', ko: '경찰을 불러 주세요' },
  { id: 'lost', zh: '我迷路了，請帶我到這個地址', en: 'I am lost. Please help me get to this address', ja: '道に迷いました。この住所まで連れて行ってください', ko: '길을 잃었어요. 이 주소로 데려다 주세요' },
  { id: 'taxi', zh: '請載我到這裡', en: 'Please take me here', ja: 'ここまでお願いします', ko: '여기로 가 주세요' },
  { id: 'lostitem', zh: '我的東西遺失了', en: 'I lost my belongings', ja: '落とし物をしました', ko: '물건을 잃어버렸어요' },
  { id: 'allergy', zh: '我對這個過敏', en: 'I am allergic to this', ja: 'これにアレルギーがあります', ko: '이것에 알레르기가 있어요' },
  { id: 'toilet', zh: '請問廁所在哪裡？', en: 'Where is the restroom?', ja: 'トイレはどこですか？', ko: '화장실이 어디예요?' },
  { id: 'nochinese', zh: '我不會說中文，請慢慢說或寫下來', en: 'I don\'t speak Chinese. Please speak slowly or write it down', ja: '中国語が話せません。ゆっくり話すか書いてください', ko: '중국어를 못해요. 천천히 말하거나 적어 주세요' },
];

// 退稅流程（依財政部外籍旅客購物出境退稅規定整理）
export const TAX_REFUND = {
  stepsZh: [
    '同一天在同一家貼有退稅標誌的商店，含稅消費滿新臺幣 2,000 元，結帳時出示護照，請店家開立退稅明細申請表。',
    '小額退稅：同店同日累計消費在規定上限內，可在店內直接領取退稅款（需預刷信用卡擔保）。',
    '市區退稅：在特約市區退稅櫃台先領退稅款，需在 20 天內出境。',
    '機場退稅：出境辦理登機前，到機場退稅櫃台或自動退稅機掃描明細與護照；需查驗的商品要先給海關看。',
    '從桃園機場出境且累計消費在規定額度內、無須查驗者，可在出境當天到機場捷運台北車站 A1 的退稅櫃台辦理。',
    '購物後 90 天內必須把商品帶出境。',
  ],
  stepsEn: [
    'Spend at least NT$2,000 (tax included) at the same store with the tax refund sign on the same day, show your passport and ask for the refund form.',
    'On-site small refund: within the cumulative limit, get the refund in store (a credit card pre-authorization is required).',
    'Downtown refund: collect the refund at a designated downtown counter and leave Taiwan within 20 days.',
    'Airport refund: before check-in, scan your forms and passport at the refund counter or kiosk; show items to customs if selected.',
    'Departing from Taoyuan within the cumulative limit and not selected for inspection: refund at the Airport MRT A1 Taipei Main Station counter on your departure day.',
    'Take the goods out of Taiwan within 90 days of purchase.',
  ],
  noteZh: '門檻與上限以財政部最新公告為準。',
  noteEn: 'Thresholds and limits follow the latest Ministry of Finance rules.',
  link: 'https://www.taxrefund.net.tw/',
};

export const SOUVENIRS = [
  { id: 'pineapple', nameZh: '鳳梨酥', nameEn: 'Pineapple cake', storageZh: '常溫', storageEn: 'Room temp', shelfZh: '多數約 2 週至 1 個月，依包裝標示', shelfEn: 'Usually 2 weeks to 1 month — check the label', tipZh: '避免高溫曝曬', tipEn: 'Keep away from heat' },
  { id: 'nougat', nameZh: '牛軋糖', nameEn: 'Nougat', storageZh: '常溫、避熱', storageEn: 'Cool, dry place', shelfZh: '約 1–3 個月，依包裝標示', shelfEn: 'About 1–3 months — check the label', tipZh: '夏天容易軟化', tipEn: 'Softens in summer heat' },
  { id: 'tea', nameZh: '茶葉（烏龍、包種、鐵觀音）', nameEn: 'Tea leaves (oolong, pouchong, tieguanyin)', storageZh: '密封、避光', storageEn: 'Sealed, away from light', shelfZh: '真空包裝約 1–2 年', shelfEn: 'About 1–2 years vacuum-packed', tipZh: '開封後盡快喝完', tipEn: 'Finish soon after opening' },
  { id: 'mullet', nameZh: '烏魚子', nameEn: 'Mullet roe', storageZh: '冷藏或冷凍', storageEn: 'Refrigerate or freeze', shelfZh: '冷藏約 1 個月、冷凍更久，依店家說明', shelfEn: 'About a month chilled, longer frozen — ask the shop', tipZh: '多國限制攜帶水產品入境，出發前查詢目的地規定', tipEn: 'Many countries restrict seafood imports — check before you fly' },
  { id: 'jerky', nameZh: '肉乾、肉鬆', nameEn: 'Pork jerky, meat floss', storageZh: '常溫', storageEn: 'Room temp', shelfZh: '依包裝標示', shelfEn: 'Check the label', tipZh: '多數國家禁止旅客攜帶肉製品入境', tipEn: 'Most countries ban meat products in passenger luggage' },
  { id: 'sun-cake', nameZh: '太陽餅、老婆餅', nameEn: 'Sun cake, wife cake', storageZh: '常溫', storageEn: 'Room temp', shelfZh: '約 1–2 週', shelfEn: 'About 1–2 weeks', tipZh: '易碎，放手提行李', tipEn: 'Fragile — carry on' },
  { id: 'dried-fruit', nameZh: '果乾', nameEn: 'Dried fruit', storageZh: '常溫、密封', storageEn: 'Sealed, room temp', shelfZh: '約 3–6 個月，依包裝標示', shelfEn: 'About 3–6 months — check the label', tipZh: '新鮮水果多數國家不能帶', tipEn: 'Fresh fruit is banned by most countries' },
];

// 機場與出境規劃
export const AIRPORT = {
  tpe: {
    nameZh: '桃園國際機場', nameEn: 'Taoyuan International Airport',
    expressMinT1: 35, expressMinT2: 39, commuterMin: 52, headwayMin: 15,
    firstTrainZh: '機場捷運台北車站首班約 05:30–06:00', firstTrainEn: 'First Airport MRT train from Taipei Main around 05:30–06:00',
    arriveBeforeMin: 180,
  },
  tsa: { nameZh: '台北松山機場', nameEn: 'Taipei Songshan Airport', mrtZh: '文湖線松山機場站', mrtEn: 'Wenhu Line, Songshan Airport Stn', arriveBeforeMin: 120 },
  intownCheckin: {
    stations: [
      { id: 'A1', nameZh: 'A1 台北車站（B1 預辦登機區）', nameEn: 'A1 Taipei Main Station (B1)', open: '06:00', close: '21:30' },
      { id: 'A3', nameZh: 'A3 新北產業園區站', nameEn: 'A3 New Taipei Industrial Park', open: '09:00', close: '16:00' },
    ],
    rulesZh: [
      '只限當天從桃園機場起飛的航班，且部分航空公司提供。',
      '最晚須在班機起飛前 3 小時完成報到與行李託運。',
      '行李長、寬、高總和超過 158 公分或超長行李無法託運。',
      '行動電源、藍牙耳機（含充電盒）等鋰電池產品不可託運，要隨身帶。',
      '單獨旅行的 12 歲以下兒童、購買座位放行李的旅客等不適用。',
    ],
    rulesEn: [
      'Same-day departures from Taoyuan Airport only, with participating airlines.',
      'Finish check-in and bag drop at least 3 hours before departure.',
      'Bags over 158 cm (L+W+H) or extra-long items are not accepted.',
      'Power banks and Bluetooth earbuds (incl. cases) must be carried, not checked.',
      'Not available for unaccompanied children under 12 or passengers with a seat for cabin baggage.',
    ],
  },
};
