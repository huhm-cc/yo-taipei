// Cloudflare Pages Functions 入口：所有 /api/* 請求都交給共用路由
import { handleApi } from '../../src/router.js';

export const onRequest = (context) => handleApi(context.request, context.env, {
  waitUntil: (p) => context.waitUntil(p),
});
