-- v3 → v4：Email 驗證狀態（新資料表由 schema.sql 建立）
ALTER TABLE accounts ADD COLUMN email_verified INTEGER NOT NULL DEFAULT 0;
