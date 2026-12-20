-- v2 → v3：會員加上藍勾勾與停權欄位（新資料表由 schema.sql 建立）
ALTER TABLE accounts ADD COLUMN verified INTEGER NOT NULL DEFAULT 0;
ALTER TABLE accounts ADD COLUMN banned_at INTEGER;
