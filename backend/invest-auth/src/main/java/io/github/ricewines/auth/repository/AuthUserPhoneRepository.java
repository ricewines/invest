package io.github.ricewines.auth.repository;

import io.github.ricewines.auth.constant.enums.ChangeType;
import io.github.ricewines.auth.model.po.AuthUserPhone;
import lombok.AllArgsConstructor;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SelectConditionStep;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static io.github.ricewines.auth.model.po.AuthUserPhone.*;

/// 手机时态表 Repository（jOOQ）
/// 全部查询显式指定列，避免生成列 UQ_PHONE 进入结果集导致 POJO 映射失败
@Repository
@AllArgsConstructor
public class AuthUserPhoneRepository {

    private final DSLContext dsl;

    private static final Field<?>[] COLS = {
            ID, USER_ID, PHONE, VALID_FROM, VALID_TO, IS_CURRENT, CHANGE_TYPE, CREATED_AT
    };

    private SelectConditionStep<Record> baseSelect() {
        return dsl.select(COLS).from(TABLE).where(DSL.trueCondition());
    }

    /// 按手机号查当前版本（登录用）
    public Optional<AuthUserPhone> findCurrentByPhone(String phone) {
        return baseSelect()
                .and(PHONE.eq(phone))
                .and(IS_CURRENT.isTrue())
                .fetchOptional()
                .map(r -> r.into(AuthUserPhone.class));
    }

    /// 按用户查当前手机
    public Optional<AuthUserPhone> findCurrentByUserId(Long userId) {
        return baseSelect()
                .and(USER_ID.eq(userId))
                .and(IS_CURRENT.isTrue())
                .fetchOptional()
                .map(r -> r.into(AuthUserPhone.class));
    }

    /// as-of 查询：给定时间点，查该手机号当时生效的版本
    public Optional<AuthUserPhone> findAsOf(String phone, LocalDateTime point) {
        return baseSelect()
                .and(PHONE.eq(phone))
                .and(VALID_FROM.le(point))
                .and(VALID_TO.gt(point))
                .fetchOptional()
                .map(r -> r.into(AuthUserPhone.class));
    }

    /// 查用户全部版本（时间倒序）
    public List<AuthUserPhone> listVersions(Long userId) {
        return dsl.select(COLS)
                .from(TABLE)
                .where(USER_ID.eq(userId))
                .orderBy(VALID_FROM.desc(), ID.desc())
                .fetchInto(AuthUserPhone.class);
    }

    /// 关闭用户当前手机版本
    public int closeCurrent(Long userId, LocalDateTime at) {
        return dsl.update(TABLE)
                .set(IS_CURRENT, false)
                .set(VALID_TO, at)
                .where(USER_ID.eq(userId))
                .and(IS_CURRENT.isTrue())
                .execute();
    }

    /// 插入一个新版本
    public Long insertVersion(Long userId, String phone, ChangeType changeType, LocalDateTime from) {
        return dsl.insertInto(TABLE)
                .set(USER_ID, userId)
                .set(PHONE, phone)
                .set(VALID_FROM, from)
                .set(VALID_TO, FOREVER)
                .set(IS_CURRENT, true)
                .set(CHANGE_TYPE, changeType.name())
                .set(CREATED_AT, from)
                .returning(ID)
                .fetchOne()
                .get(ID);
    }

    /// 该手机号是否存在历史版本（被释放过）——用于判定 REBIND 语义
    public boolean hasHistory(String phone) {
        return dsl.fetchExists(
                dsl.selectOne().from(TABLE)
                        .where(PHONE.eq(phone))
                        .and(IS_CURRENT.isFalse()));
    }

    public Long bind(Long userId, String phone, LocalDateTime from) {
        return insertVersion(userId, phone, ChangeType.BIND, from);
    }
}
