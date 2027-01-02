// 遊台北 service worker：離線快取（先網路、失敗再用快取）＋推播通知
const CACHE = 'yotaipei-v6';
const API_CACHE = 'yotaipei-api-v1';
// 離線時仍可查看：求助卡、緊急資訊、退稅、城市誌、夜市、設施、收藏、店家清單與地圖圖磚
const OFFLINE_API = /^\/api\/(meta|sos|shopping|magazine|night-markets|themes|facilities|favorites|places|weather|tiles)\b/;
const SHELL = ['/', '/index.html', '/styles.css', '/manifest.webmanifest', '/icon-192.png', '/icon-512.png', '/favicon.png'];

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL)).catch(() => {}));
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== CACHE && k !== API_CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()),
  );
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith('/api/')) {
    if (!OFFLINE_API.test(url.pathname)) return;
    // 先網路、失敗用快取（地圖圖磚先用快取）
    const tileFirst = url.pathname.startsWith('/api/tiles/');
    event.respondWith((async () => {
      const cache = await caches.open(API_CACHE);
      if (tileFirst) { const hit = await cache.match(req); if (hit) return hit; }
      try {
        const res = await fetch(req);
        if (res.ok) cache.put(req, res.clone()).catch(() => {});
        return res;
      } catch (e) {
        const hit = await cache.match(req, { ignoreVary: true });
        if (hit) return hit;
        throw e;
      }
    })());
    return;
  }
  const isPage = req.mode === 'navigate';
  // 檔名有雜湊（xxxxxxxx.wasm）的可以用快取；其他（頁面、composeApp.js）每次都向伺服器確認，避免跑到舊版
  const hashed = /[0-9a-f]{16,}\.(wasm|js)$/.test(url.pathname);
  event.respondWith(
    fetch(req, hashed ? undefined : { cache: 'no-cache' })
      .then((res) => {
        if (res.ok && !(isPage && /^\/(en|guide)(\/|$)/.test(url.pathname)) && (isPage || /\.(js|wasm|css|png|ttf|otf|json|webmanifest|cvr|xml)$/.test(url.pathname))) {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put(isPage ? '/index.html' : req, copy)).catch(() => {});
        }
        return res;
      })
      .catch(() => caches.match(isPage ? '/index.html' : req).then((r) => r || caches.match('/index.html'))),
  );
});

self.addEventListener('push', (event) => {
  let data = {};
  try { data = event.data ? event.data.json() : {}; } catch (e) { data = { title: '遊台北', body: event.data ? event.data.text() : '' }; }
  event.waitUntil(
    self.registration.showNotification(data.title || '遊台北', {
      body: data.body || '',
      icon: '/icon-192.png',
      badge: '/favicon.png',
      tag: data.tag || undefined,
      data: { url: data.url || '/notifications' },
    }),
  );
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const target = (event.notification.data && event.notification.data.url) || '/';
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((list) => {
      for (const c of list) {
        if (new URL(c.url).origin === self.location.origin && 'focus' in c) {
          c.focus();
          if ('navigate' in c) return c.navigate(target);
          return undefined;
        }
      }
      return self.clients.openWindow(target);
    }),
  );
});
