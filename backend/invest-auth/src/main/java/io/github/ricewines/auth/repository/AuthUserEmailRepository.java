package io.github.ricewines.auth.repository;

import io.github.ricewines.auth.constant.enums.ChangeType;
import io.github.ricewines.auth.model.po.AuthUserEmail;
import lombok.AllArgsConstructor;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectConditionStep;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static io.github.ricewines.auth.model.po.AuthUserEmail.*;

/// 邮箱时态表 Repository（jOOQ）
/// 全部查询显式指定列，避免生成列 UQ_EMAIL 进入结果集导致 POJO 映射失败
@Repository
@AllArgsConstructor
public class AuthUserEmailRepository {

    private final DSLContext dsl;

    /// 显式列集合（不含生成列）
    private static final org.jooq.Field<?>[] COLS = {
            ID, USER_ID, EMAIL, VALID_FROM, VALID_TO, IS_CURRENT, CHANGE_TYPE, CREATED_AT
    };

    private SelectConditionStep<Record> baseSelect() {
        return dsl.select(COLS).from(TABLE).where(DSL.trueCondition());
    }

    /// 按邮箱查当前版本（登录用；全局唯一的当前值）
    public Optional<AuthUserEmail> findCurrentByEmail(String email) {
        return baseSelect()
                .and(EMAIL.eq(email))
                .and(IS_CURRENT.isTrue())
                .fetchOptional()
                .map(r -> r.into(AuthUserEmail.class));
    }

    /// 按用户查当前邮箱
    public Optional<AuthUserEmail> findCurrentByUserId(Long userId) {
        return baseSelect()
                .and(USER_ID.eq(userId))
                .and(IS_CURRENT.isTrue())
                .fetchOptional()
                .map(r -> r.into(AuthUserEmail.class));
    }

    /// as-of 查询：给定时间点，查该邮箱当时生效的版本
    public Optional<AuthUserEmail> findAsOf(String email, LocalDateTime point) {
        return baseSelect()
                .and(EMAIL.eq(email))
                .and(VALID_FROM.le(point))
                .and(VALID_TO.gt(point))
                .fetchOptional()
                .map(r -> r.into(AuthUserEmail.class));
    }

    /// 查用户全部版本（时间倒序）—— 历史即版本链，无需额外历史表
    public List<AuthUserEmail> listVersions(Long userId) {
        return dsl.select(COLS)
                .from(TABLE)
                .where(USER_ID.eq(userId))
                .orderBy(VALID_FROM.desc(), ID.desc())
                .fetchInto(AuthUserEmail.class);
    }

    /// 关闭用户当前邮箱版本（事务内调用，配合 insertVersion 完成版本切换）
    public int closeCurrent(Long userId, LocalDateTime at) {
        return dsl.update(TABLE)
                .set(IS_CURRENT, false)
                .set(VALID_TO, at)
                .where(USER_ID.eq(userId))
                .and(IS_CURRENT.isTrue())
                .execute();
    }

    /// 插入一个新版本；changeType 由调用方按场景传入
    public Long insertVersion(Long userId, String email, ChangeType changeType, LocalDateTime from) {
        return dsl.insertInto(TABLE)
                .set(USER_ID, userId)
                .set(EMAIL, email)
                .set(VALID_FROM, from)
                .set(VALID_TO, FOREVER)
                .set(IS_CURRENT, true)
                .set(CHANGE_TYPE, changeType.name())
                .set(CREATED_AT, from)
                .returning(ID)
                .fetchOne()
                .get(ID);
    }

    /// 该邮箱是否存在历史版本（被释放过）——用于判定 REBIND 语义
    public boolean hasHistory(String email) {
        return dsl.fetchExists(
                dsl.selectOne().from(TABLE)
                        .where(EMAIL.eq(email))
                        .and(IS_CURRENT.isFalse()));
    }

    /// 首次绑定（注册时）
    public Long bind(Long userId, String email, LocalDateTime from) {
        return insertVersion(userId, email, ChangeType.BIND, from);
    }
}
