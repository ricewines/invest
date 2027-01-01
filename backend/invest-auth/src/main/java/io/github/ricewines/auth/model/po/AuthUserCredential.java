package io.github.ricewines.auth.model.po;

import lombok.Data;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;

import java.time.LocalDateTime;

/// 用户凭据表：保存登录用户名、密码哈希或 LDAP 映射（池老师出品）
@Data
public class AuthUserCredential {

    /// 表定义
    public static final Table<Record> TABLE = DSL.table(DSL.name("AUTH_USER_CREDENTIAL"));

    /// 用户ID（主键，关联 AUTH_USER）
    public static final Field<Long> USER_ID = DSL.field(DSL.name("USER_ID"), Long.class);
    /// 登录用户名（全局唯一）
    public static final Field<String> USERNAME = DSL.field(DSL.name("USERNAME"), String.class);
    /// BCrypt 密码哈希（LDAP 账号为空）
    public static final Field<String> PASSWORD_HASH = DSL.field(DSL.name("PASSWORD_HASH"), String.class);
    /// 认证类型：PASSWORD / LDAP
    public static final Field<String> AUTH_TYPE = DSL.field(DSL.name("AUTH_TYPE"), String.class);
    /// LDAP 用户 DN
    public static final Field<String> LDAP_DN = DSL.field(DSL.name("LDAP_DN"), String.class);
    /// 创建时间
    public static final Field<LocalDateTime> CREATED_AT = DSL.field(DSL.name("CREATED_AT"), LocalDateTime.class);
    /// 更新时间
    public static final Field<LocalDateTime> UPDATED_AT = DSL.field(DSL.name("UPDATED_AT"), LocalDateTime.class);

    /// 用户ID
    private Long userId;
    /// 登录用户名
    private String username;
    /// 密码哈希
    private String passwordHash;
    /// 认证类型
    private String authType;
    /// LDAP DN
    private String ldapDn;
    /// 创建时间
    private LocalDateTime createdAt;
    /// 更新时间
    private LocalDateTime updatedAt;
}
