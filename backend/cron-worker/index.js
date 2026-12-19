// 遊台北 YoTaipei — 每 10 分鐘同步 CWA 氣象到 Turso 的 Cron Worker
// 觸發器設定見同目錄 wrangler.toml：crons = ["*/10 * * * *"]
import { syncWeather } from '../src/cwa.js';

export default {
  async scheduled(event, env, ctx) {
    ctx.waitUntil(
      syncWeather(env)
        .then((r) => console.log('[cron] weather sync', JSON.stringify(r)))
        .catch((e) => console.error('[cron] weather sync failed', e?.stack || e)),
    );
  },

  // 手動觸發：curl -X POST https://<worker>.workers.dev/run -H "authorization: Bearer $ADMIN_TOKEN"
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === '/run' && request.method === 'POST') {
      const auth = request.headers.get('authorization') || '';
      if (!env.ADMIN_TOKEN || auth !== `Bearer ${env.ADMIN_TOKEN}`) {
        return new Response(JSON.stringify({ error: 'forbidden' }), { status: 403, headers: { 'content-type': 'application/json' } });
      }
      const result = await syncWeather(env);
      return new Response(JSON.stringify(result), { headers: { 'content-type': 'application/json; charset=utf-8' } });
    }
    return new Response('YoTaipei weather cron worker: runs every 10 minutes. POST /run with ADMIN_TOKEN to trigger manually.\n', {
      headers: { 'content-type': 'text/plain; charset=utf-8' },
    });
  },
};
