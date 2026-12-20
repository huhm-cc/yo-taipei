-- v4 → v5：個人資料（頭像、所在地、網站）
ALTER TABLE accounts ADD COLUMN avatar_url TEXT;
ALTER TABLE accounts ADD COLUMN location TEXT;
ALTER TABLE accounts ADD COLUMN website TEXT;
