// 本機開發時若還沒建置 Compose Web，先放一個簡單首頁讓 wrangler pages dev 可以啟動
import { existsSync, mkdirSync, writeFileSync } from 'node:fs';
const dir = new URL('../dist/', import.meta.url);
if (!existsSync(new URL('index.html', dir))) {
  mkdirSync(dir, { recursive: true });
  writeFileSync(new URL('index.html', dir), '<!doctype html><meta charset="utf-8"><title>YoTaipei API</title><p>遊台北 YoTaipei API 已啟動。請執行 <code>./gradlew :composeApp:wasmJsBrowserDistribution</code> 並把產物複製到 backend/dist。</p>');
  console.log('已建立 backend/dist/index.html 佔位頁');
}
