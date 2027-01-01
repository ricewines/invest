-- ============================================================
-- 统一认证中心 · 时态表设计（SCD Type 2 / 拉链表）
-- 核心特性：
--   1. 邮箱、手机各自独立成表，与主表解耦；
--   2. 身份表自身保存全部历史版本（VALID_FROM / VALID_TO / IS_CURRENT），
--      改值不覆盖旧值，而是"关闭旧版本 + 插入新版本"，历史天然留存；
--   3. 当前版本全局唯一：生成列 UQ_EMAIL/UQ_PHONE 仅当 IS_CURRENT=TRUE 参与唯一约束，
--      历史版本生成 NULL 不冲突，因此旧值释放后可被其他用户重新绑定；
--   4. 支持 as-of 查询：按 VALID_FROM <= t < VALID_TO 查任意时间点的身份绑定。
-- ============================================================

-- 接入应用表：每个接入系统（invest-page、seenings、未来其他系统）注册一条记录
CREATE TABLE IF NOT EXISTS AUTH_CLIENT (
    CLIENT_ID      VARCHAR(64)  NOT NULL PRIMARY KEY COMMENT '接入系统标识',
    CLIENT_SECRET  VARCHAR(128) NOT NULL COMMENT '接入密钥（HMAC 或应用鉴权）',
    APP_NAME       VARCHAR(128) NOT NULL COMMENT '应用名称',
    REDIRECT_URIS  VARCHAR(1000)         COMMENT '允许的回调地址，逗号分隔',
    STATUS         INT          NOT NULL DEFAULT 1 COMMENT '状态：1-启用，0-禁用',
    CREATED_AT     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UPDATED_AT     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间'
);

-- 统一身份主体表：只存身份 ID 与状态，可变身份属性（邮箱/手机）拆到时态表
CREATE TABLE IF NOT EXISTS AUTH_USER (
    USER_ID     BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '用户ID',
    STATUS      INT          NOT NULL DEFAULT 1 COMMENT '状态：1-正常，0-禁用',
    CREATED_AT  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UPDATED_AT  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间'
);

-- ============================================================
-- 邮箱时态表：一个用户可有多条记录，构成版本链；当前版本 IS_CURRENT=TRUE
-- ============================================================
CREATE TABLE IF NOT EXISTS AUTH_USER_EMAIL (
    ID          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '版本记录ID',
    USER_ID     BIGINT       NOT NULL COMMENT '用户ID',
    EMAIL       VARCHAR(128) NOT NULL COMMENT '邮箱地址',
    VALID_FROM  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '版本生效时间（含）',
    VALID_TO    TIMESTAMP    NOT NULL DEFAULT '9999-12-31 23:59:59' COMMENT '版本失效时间（不含），当前版本为远期哨兵值',
    IS_CURRENT  BOOLEAN      NOT NULL DEFAULT TRUE COMMENT '是否当前版本：TRUE-当前，FALSE-历史',
    CHANGE_TYPE VARCHAR(16)  NOT NULL DEFAULT 'BIND' COMMENT '变更类型：BIND-首次绑定，MODIFY-修改，REBIND-释放后重绑',
    CREATED_AT  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    -- 生成列：仅当前版本参与唯一约束；历史版本为 NULL 不冲突（H2/MySQL 均允许多个 NULL）
    UQ_EMAIL    VARCHAR(128) GENERATED ALWAYS AS (CASE WHEN IS_CURRENT THEN EMAIL ELSE NULL END) UNIQUE,
    CONSTRAINT FK_EMAIL_USER FOREIGN KEY (USER_ID) REFERENCES AUTH_USER(USER_ID)
);
-- 用户维度：查某用户全部版本 / 历史链
CREATE INDEX IF NOT EXISTS IDX_EMAIL_USER ON AUTH_USER_EMAIL(USER_ID, VALID_FROM DESC);
-- 时间维度：as-of 查询（给定 email + 时间点定位当时生效的版本）
CREATE INDEX IF NOT EXISTS IDX_EMAIL_ASOF ON AUTH_USER_EMAIL(EMAIL, VALID_FROM, VALID_TO);

-- ============================================================
-- 手机时态表：与邮箱表同构，邮箱/手机完全独立修改互不影响
-- ============================================================
CREATE TABLE IF NOT EXISTS AUTH_USER_PHONE (
    ID          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '版本记录ID',
    USER_ID     BIGINT       NOT NULL COMMENT '用户ID',
    PHONE       VARCHAR(32)  NOT NULL COMMENT '手机号',
    VALID_FROM  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '版本生效时间（含）',
    VALID_TO    TIMESTAMP    NOT NULL DEFAULT '9999-12-31 23:59:59' COMMENT '版本失效时间（不含），当前版本为远期哨兵值',
    IS_CURRENT  BOOLEAN      NOT NULL DEFAULT TRUE COMMENT '是否当前版本：TRUE-当前，FALSE-历史',
    CHANGE_TYPE VARCHAR(16)  NOT NULL DEFAULT 'BIND' COMMENT '变更类型：BIND-首次绑定，MODIFY-修改，REBIND-释放后重绑',
    CREATED_AT  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录创建时间',
    UQ_PHONE    VARCHAR(32)  GENERATED ALWAYS AS (CASE WHEN IS_CURRENT THEN PHONE ELSE NULL END) UNIQUE,
    CONSTRAINT FK_PHONE_USER FOREIGN KEY (USER_ID) REFERENCES AUTH_USER(USER_ID)
);
CREATE INDEX IF NOT EXISTS IDX_PHONE_USER ON AUTH_USER_PHONE(USER_ID, VALID_FROM DESC);
CREATE INDEX IF NOT EXISTS IDX_PHONE_ASOF ON AUTH_USER_PHONE(PHONE, VALID_FROM, VALID_TO);

-- 内置默认应用：invest 前端（dev 环境可直接联调）
MERGE INTO AUTH_CLIENT (CLIENT_ID, CLIENT_SECRET, APP_NAME, REDIRECT_URIS, STATUS, CREATED_AT, UPDATED_AT)
    KEY (CLIENT_ID)
    VALUES ('invest-page', 'invest-page-dev-secret', 'Invest 前端', 'http://localhost:6104', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
