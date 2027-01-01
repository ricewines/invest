package io.github.ricewines.auth.repository;

import io.github.ricewines.auth.model.po.AuthClient;
import lombok.AllArgsConstructor;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/// 接入应用 Repository（jOOQ）
@Repository
@AllArgsConstructor
public class AuthClientRepository {

    private final DSLContext dsl;

    /// 按 clientId 查询应用
    public Optional<AuthClient> findByClientId(String clientId) {
        return dsl.selectFrom(AuthClient.TABLE)
                .where(AuthClient.CLIENT_ID.eq(clientId))
                .fetchOptionalInto(AuthClient.class);
    }

    /// 查询启用状态的应用
    public Optional<AuthClient> findEnabledByClientId(String clientId) {
        return dsl.selectFrom(AuthClient.TABLE)
                .where(AuthClient.CLIENT_ID.eq(clientId))
                .and(AuthClient.STATUS.eq(AuthClient.STATUS_ENABLED))
                .fetchOptionalInto(AuthClient.class);
    }

    /// 注册应用
    public int insert(AuthClient client) {
        return dsl.insertInto(AuthClient.TABLE)
                .set(AuthClient.CLIENT_ID, client.getClientId())
                .set(AuthClient.CLIENT_SECRET, client.getClientSecret())
                .set(AuthClient.APP_NAME, client.getAppName())
                .set(AuthClient.REDIRECT_URIS, client.getRedirectUris())
                .set(AuthClient.STATUS, client.getStatus())
                .set(AuthClient.CREATED_AT, client.getCreatedAt())
                .set(AuthClient.UPDATED_AT, client.getUpdatedAt())
                .execute();
    }

    /// 更新应用状态
    public int updateStatus(String clientId, int status) {
        return dsl.update(AuthClient.TABLE)
                .set(AuthClient.STATUS, status)
                .where(AuthClient.CLIENT_ID.eq(clientId))
                .execute();
    }

    /// 应用列表
    public List<AuthClient> list() {
        return dsl.selectFrom(AuthClient.TABLE)
                .orderBy(AuthClient.CREATED_AT.desc())
                .fetchInto(AuthClient.class);
    }
}
