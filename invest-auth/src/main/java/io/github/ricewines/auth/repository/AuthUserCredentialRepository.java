package io.github.ricewines.auth.repository;

import io.github.ricewines.auth.constant.enums.CredentialType;
import io.github.ricewines.auth.model.po.AuthUserCredential;
import lombok.AllArgsConstructor;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectConditionStep;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/// 用户凭据 Repository（jOOQ）：用户名 / 密码 / LDAP 映射（池老师出品）
@Repository
@AllArgsConstructor
public class AuthUserCredentialRepository {

    /// jOOQ 上下文
    private final DSLContext dsl;

    /// 显式查询列
    private static final org.jooq.Field<?>[] COLS = {
            AuthUserCredential.USER_ID,
            AuthUserCredential.USERNAME,
            AuthUserCredential.PASSWORD_HASH,
            AuthUserCredential.AUTH_TYPE,
            AuthUserCredential.LDAP_DN,
            AuthUserCredential.CREATED_AT,
            AuthUserCredential.UPDATED_AT
    };

    /// 构造基础查询
    private SelectConditionStep<Record> baseSelect() {
        return dsl.select(COLS).from(AuthUserCredential.TABLE).where(DSL.trueCondition());
    }

    /// 按用户名查询凭据（登录 / 唯一性校验）
    public Optional<AuthUserCredential> findByUsername(String username) {
        return baseSelect()
                .and(AuthUserCredential.USERNAME.eq(username))
                .fetchOptional()
                .map(r -> r.into(AuthUserCredential.class));
    }

    /// 按用户ID查询凭据（邮箱登录后定位密码）
    public Optional<AuthUserCredential> findByUserId(Long userId) {
        return baseSelect()
                .and(AuthUserCredential.USER_ID.eq(userId))
                .fetchOptional()
                .map(r -> r.into(AuthUserCredential.class));
    }

    /// 按 LDAP DN 查询凭据
    public Optional<AuthUserCredential> findByLdapDn(String ldapDn) {
        return baseSelect()
                .and(AuthUserCredential.LDAP_DN.eq(ldapDn))
                .fetchOptional()
                .map(r -> r.into(AuthUserCredential.class));
    }

    /// 新增凭据记录
    public int insert(Long userId, String username, String passwordHash,
                      CredentialType authType, String ldapDn, LocalDateTime now) {
        // 写入用户ID、用户名、密码哈希、认证类型、LDAP DN 与时间戳
        return dsl.insertInto(AuthUserCredential.TABLE)
                .set(AuthUserCredential.USER_ID, userId)
                .set(AuthUserCredential.USERNAME, username)
                .set(AuthUserCredential.PASSWORD_HASH, passwordHash)
                .set(AuthUserCredential.AUTH_TYPE, authType.getCode())
                .set(AuthUserCredential.LDAP_DN, ldapDn)
                .set(AuthUserCredential.CREATED_AT, now)
                .set(AuthUserCredential.UPDATED_AT, now)
                .execute();
    }

    /// 回填 LDAP DN（首次 LDAP 登录建档时使用）
    public int updateLdapDn(Long userId, String ldapDn, LocalDateTime now) {
        // 仅更新 LDAP DN 与更新时间
        return dsl.update(AuthUserCredential.TABLE)
                .set(AuthUserCredential.LDAP_DN, ldapDn)
                .set(AuthUserCredential.UPDATED_AT, now)
                .where(AuthUserCredential.USER_ID.eq(userId))
                .execute();
    }

    /// 更新用户名与密码哈希（保留原有认证类型与 LDAP DN，使 LDAP 用户也能追加本地密码）
    public int updatePasswordAndUsername(Long userId, String username, String passwordHash, LocalDateTime now) {
        // 更新用户名、密码哈希与更新时间
        return dsl.update(AuthUserCredential.TABLE)
                .set(AuthUserCredential.USERNAME, username)
                .set(AuthUserCredential.PASSWORD_HASH, passwordHash)
                .set(AuthUserCredential.UPDATED_AT, now)
                .where(AuthUserCredential.USER_ID.eq(userId))
                .execute();
    }
}
