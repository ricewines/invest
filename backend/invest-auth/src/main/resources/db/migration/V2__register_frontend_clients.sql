-- ============================================================
-- 前端接入应用注册：两个后台管理页面各自独立 clientId
-- 用于 token 携带 clientId 做跨系统隔离（A 系统的 token 不能访问 B 系统）
-- 使用 MERGE 保证幂等：重复执行不会报错、不会覆盖已有配置
-- ============================================================

-- 投资管理后台（invest-admin-page，dev 端口 6014，代理 /invest/macro/api）
MERGE INTO AUTH_CLIENT (CLIENT_ID, CLIENT_SECRET, APP_NAME, REDIRECT_URIS, STATUS, CREATED_AT, UPDATED_AT)
    KEY (CLIENT_ID)
    VALUES ('invest-admin', 'invest-admin-dev-secret', '投资管理后台', 'http://localhost:6014/invest-admin-page', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

-- 记账页面（accounting-page，dev 端口 6015，代理 /invest/accounting/api）
MERGE INTO AUTH_CLIENT (CLIENT_ID, CLIENT_SECRET, APP_NAME, REDIRECT_URIS, STATUS, CREATED_AT, UPDATED_AT)
    KEY (CLIENT_ID)
    VALUES ('invest-accounting', 'invest-accounting-dev-secret', '记账前端', 'http://localhost:6015/accounting-page', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
