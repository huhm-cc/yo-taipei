// 網頁請求：固定網域、robots / sitemap，以及每個網址的 SEO 標題、描述與可索引內容
import { createDb } from '../src/turso.js';
import { seoFor, injectSeo, sitemap, robots, SITE } from '../src/seo.js';

const CANONICAL_HOST = new URL(SITE).hostname;

export async function onRequest(context) {
  const { request, env } = context;
  const url = new URL(request.url);
  if (url.pathname.startsWith('/api/')) return context.next();

  // yotaipei.pages.dev 的網頁導到正式網域（API 不轉，Android App 仍可使用）
  if (url.hostname === 'yotaipei.pages.dev' && (request.method === 'GET' || request.method === 'HEAD')) {
    return Response.redirect(`https://${CANONICAL_HOST}${url.pathname}${url.search}`, 301);
  }

  // Google Search Console 驗證檔（Pages 會把 .html 轉址，這裡直接回傳原網址）
  if (url.pathname === '/google842af7fdfe7c840c.html' || url.pathname === '/google842af7fdfe7c840c') {
    return new Response('google-site-verification: google842af7fdfe7c840c.html', { headers: { 'content-type': 'text/html; charset=utf-8' } });
  }
  // 舊網址轉到新網址
  if (url.pathname === '/threads' || url.pathname === '/threads/') return Response.redirect(`https://${CANONICAL_HOST}/posts${url.search}`, 301);
  if (url.pathname.startsWith('/t/')) return Response.redirect(`https://${CANONICAL_HOST}/post/${url.pathname.slice(3)}${url.search}`, 301);

  if (url.pathname === '/robots.txt') {
    return new Response(robots(), { headers: { 'content-type': 'text/plain; charset=utf-8', 'cache-control': 'public, max-age=3600' } });
  }
  if (url.pathname === '/sitemap.xml') {
    const db = env.TURSO_DATABASE_URL ? createDb(env) : null;
    return new Response(await sitemap(db, env), { headers: { 'content-type': 'application/xml; charset=utf-8', 'cache-control': 'public, max-age=3600' } });
  }

  // 靜態檔案（js / wasm / 圖片 / google 驗證檔）直接回傳
  if (/\.[a-z0-9]+$/i.test(url.pathname) || request.method !== 'GET') return context.next();

  const res = await context.next();
  if (!(res.headers.get('content-type') || '').includes('text/html')) return res;
  try {
    const db = env.TURSO_DATABASE_URL ? createDb(env) : null;
    const seo = await seoFor(url.pathname, url.search, db, env);
    // 搜尋引擎不送 Accept-Language，會看到原本的中文首頁
    const accept = request.headers.get('accept-language');
    if (url.pathname === '/' && accept && !/zh/i.test(accept)) seo.toEnglish = true;
    const headers = new Headers(res.headers);
    if (url.pathname === '/') headers.append('vary', 'Accept-Language');
    headers.set('cache-control', 'public, max-age=0, must-revalidate');
    headers.delete('content-length');
    return new Response(injectSeo(await res.text(), seo, url), { status: seo.status === 404 ? 404 : res.status, headers });
  } catch {
    return res;
  }
}
