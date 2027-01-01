-- ============================================================
-- V3：账号密码 / LDAP 认证扩展（池老师出品）
-- 说明：
--   1. 新增 AUTH_USER_CREDENTIAL 表，保存用户名 + 密码哈希 / LDAP 映射；
--   2. 邮箱注册、邮箱验证码登录仍走 AUTH_USER_EMAIL 时态表，无需改动；
--   3. AUTH_TYPE 取值：PASSWORD-本地账号密码，LDAP-OpenLDAP 目录认证；
--   4. 仅新增表，不改动已应用的 V1 / V2，避免 Flyway checksum 冲突。
-- ============================================================

-- 用户凭据表：一个用户最多一条凭据记录（用户名全局唯一）
CREATE TABLE IF NOT EXISTS AUTH_USER_CREDENTIAL (
    USER_ID        BIGINT       NOT NULL PRIMARY KEY COMMENT '用户ID（关联 AUTH_USER）',
    USERNAME       VARCHAR(64)  NOT NULL COMMENT '登录用户名（全局唯一）',
    PASSWORD_HASH  VARCHAR(128)          COMMENT 'BCrypt 密码哈希；LDAP 账号为空',
    AUTH_TYPE      VARCHAR(16)  NOT NULL DEFAULT 'PASSWORD' COMMENT '认证类型：PASSWORD-本地密码，LDAP-目录认证',
    LDAP_DN        VARCHAR(255)          COMMENT 'LDAP 用户 DN（LDAP 登录成功后回填）',
    CREATED_AT     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UPDATED_AT     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    CONSTRAINT UQ_CRED_USERNAME UNIQUE (USERNAME),
    CONSTRAINT FK_CRED_USER FOREIGN KEY (USER_ID) REFERENCES AUTH_USER(USER_ID)
);

-- 按 LDAP DN 反查用户（LDAP 账号迁移或改名时使用）
CREATE INDEX IF NOT EXISTS IDX_CRED_LDAP_DN ON AUTH_USER_CREDENTIAL(LDAP_DN);
