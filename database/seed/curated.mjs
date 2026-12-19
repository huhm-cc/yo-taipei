// 編輯補充資料：開放資料名錄缺的大型旅館、夜市知名攤位
// 營業資訊會變動，App 內以「使用者回報」即時修正

// [id, district, name, nameEn, address, phone, lat, lng, budget, tags]
export const extraHotels = [
  ['ht-grand-hyatt', 'xinyi', '台北君悅酒店', 'Grand Hyatt Taipei', '台北市信義區松壽路2號', '+886-2-2720-1234', 25.0355, 121.5631, 4, 'accessible,wifi'],
  ['ht-sheraton', 'zhongzheng', '台北喜來登大飯店', 'Sheraton Grand Taipei Hotel', '台北市中正區忠孝東路一段12號', '+886-2-2321-5511', 25.0446, 121.5245, 4, 'accessible,wifi'],
  ['ht-mandarin', 'songshan', '台北文華東方酒店', 'Mandarin Oriental, Taipei', '台北市松山區敦化北路158號', '+886-2-2715-6888', 25.0578, 121.5489, 4, 'accessible,wifi'],
  ['ht-marriott', 'zhongshan', '台北萬豪酒店', 'Taipei Marriott Hotel', '台北市中山區樂群二路199號', '+886-2-8502-9999', 25.0846, 121.559, 4, 'accessible,wifi'],
  ['ht-le-meridien', 'xinyi', '台北寒舍艾美酒店', 'Le Méridien Taipei', '台北市信義區松仁路38號', null, 25.0382, 121.5682, 4, 'accessible,wifi'],
  ['ht-shangrila', 'daan', '台北遠東香格里拉', 'Shangri-La Far Eastern, Taipei', '台北市大安區敦化南路二段201號', '+886-2-2378-8888', 25.0263, 121.5498, 4, 'accessible,wifi'],
  ['ht-royal', 'zhongshan', '老爺大酒店', 'Hotel Royal Taipei', '台北市中山區中山北路二段37之1號', null, 25.0539, 121.5226, 3, 'wifi'],
  ['ht-palais', 'datong', '君品酒店', 'Palais de Chine Hotel', '台北市大同區承德路一段3號', null, 25.0491, 121.5169, 3, 'accessible,wifi'],
];

// 夜市（id 對應 backend/src/guides.js 的 NIGHT_MARKETS）
// [id, marketId, name, nameEn, note]
export const stalls = [
  ['st-raohe-pepper', 'raohe', '福州世祖胡椒餅', 'Fuzhou Black Pepper Bun', '夜市入口慈祐宮旁，炭爐現烤'],
  ['st-raohe-paigu', 'raohe', '陳董藥燉排骨', 'Chen Dong Herbal Pork Ribs', '藥燉排骨湯'],
  ['st-ningxia-taro', 'ningxia', '劉芋仔', 'Liu Yu Zai Taro Balls', '蛋黃芋餅、香酥芋丸'],
  ['st-ningxia-chicken', 'ningxia', '方家雞肉飯', 'Fang Family Chicken Rice', '雞肉飯'],
  ['st-shilin-chicken', 'shilin', '豪大大雞排', 'Hot-Star Large Fried Chicken', '大片炸雞排'],
  ['st-nanjichang-sesame', 'nanjichang', '阿男麻油雞', 'A-Nan Sesame Oil Chicken', '麻油雞、麻油腰子'],
  ['st-nanjichang-shannei', 'nanjichang', '山內雞肉', 'Shan Nei Chicken', '白斬雞'],
  ['st-shida-lantern', 'shida', '燈籠滷味', 'Lantern Lu Wei', '自選滷味'],
  ['st-gongguan-frog', 'gongguan', '陳三鼎黑糖青蛙鮮奶', 'Chen San Ding Brown Sugar Boba Milk', '黑糖青蛙撞奶'],
  ['st-huaxi-danzai', 'huaxi', '台南擔仔麵', 'Tainan Tan-Tsu-Mien', '老字號擔仔麵海鮮餐廳'],
  ['st-yansan-yan', 'yansan', '賣麵炎仔', 'Mai Mian Yan Zai', '切仔麵與黑白切'],
];
