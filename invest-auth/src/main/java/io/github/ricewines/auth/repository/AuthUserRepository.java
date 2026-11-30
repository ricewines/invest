package io.github.ricewines.auth.repository;

import io.github.ricewines.auth.model.po.AuthUser;
import lombok.AllArgsConstructor;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/// 统一身份主体 Repository（jOOQ）
/// 只负责主体表；邮箱/手机的可变属性由各自时态表 Repository 管理
@Repository
@AllArgsConstructor
public class AuthUserRepository {

    private final DSLContext dsl;

    /// 按ID查询
    public Optional<AuthUser> findByUserId(Long userId) {
        return dsl.select(
                        AuthUser.USER_ID, AuthUser.STATUS,
                        AuthUser.CREATED_AT, AuthUser.UPDATED_AT)
                .from(AuthUser.TABLE)
                .where(AuthUser.USER_ID.eq(userId))
                .fetchOptional()
                .map(r -> r.into(AuthUser.class));
    }

    /// 新增用户，返回自增主键
    public Long insert(LocalDateTime now) {
        return dsl.insertInto(AuthUser.TABLE)
                .set(AuthUser.STATUS, AuthUser.STATUS_NORMAL)
                .set(AuthUser.CREATED_AT, now)
                .set(AuthUser.UPDATED_AT, now)
                .returning(AuthUser.USER_ID)
                .fetchOne()
                .get(AuthUser.USER_ID);
    }

    /// 用户是否存在
    public boolean exists(Long userId) {
        return dsl.fetchExists(
                dsl.selectOne().from(AuthUser.TABLE).where(AuthUser.USER_ID.eq(userId)));
    }
}
