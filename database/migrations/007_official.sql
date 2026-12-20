-- v7 → v8：官方帳號欄位（0 = 一般用戶，1 = 官方帳號，顯示藍勾勾）
ALTER TABLE accounts ADD COLUMN official INTEGER NOT NULL DEFAULT 0;
