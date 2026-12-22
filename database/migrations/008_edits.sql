-- v8 → v9：歇業來源、核准過的欄位、裝置最後使用時間、清掉沒有真的查過的紀錄
ALTER TABLE places ADD COLUMN closed_by TEXT;
ALTER TABLE shops ADD COLUMN closed_by TEXT;
ALTER TABLE shops ADD COLUMN locked TEXT;
ALTER TABLE sessions ADD COLUMN last_seen INTEGER;
-- 之前的歇業：管理員處理過的、使用者回報的分開記，其餘是資料來源（OSM）標的
UPDATE shops SET closed_by = 'admin' WHERE closed = 1 AND id IN (SELECT target FROM admin_log WHERE action LIKE '%/api/admin/places/%');
UPDATE shops SET closed_by = 'user' WHERE closed = 1 AND closed_by IS NULL AND id IN (SELECT place_id FROM place_reports WHERE kind = 'gone');
UPDATE shops SET closed_by = 'osm' WHERE closed = 1 AND closed_by IS NULL;
UPDATE places SET closed_by = COALESCE((SELECT closed_by FROM shops WHERE shops.id = places.id), 'admin') WHERE closed = 1;
-- 之前上網查歇業時連不到搜尋網站，卻寫了「已檢查」的日期，全部清掉
UPDATE places SET info_json = json_remove(info_json, '$.closed_checked') WHERE info_json LIKE '%closed_checked%' AND info_json NOT LIKE '%checked_via%';
UPDATE places SET info_json = json_remove(info_json, '$.web_tried') WHERE info_json LIKE '%web_tried%';
UPDATE shops SET info_json = json_remove(info_json, '$.web_tried') WHERE info_json LIKE '%web_tried%';
