package io.github.ricewines.auth.model.po;

import lombok.Data;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;

import java.time.LocalDateTime;

/// 接入应用表：每个接入系统注册一条，实现多系统隔离
@Data
public class AuthClient {

    public static final Table<Record> TABLE = DSL.table(DSL.name("AUTH_CLIENT"));

    public static final Field<String> CLIENT_ID = DSL.field(DSL.name("CLIENT_ID"), String.class);
    public static final Field<String> CLIENT_SECRET = DSL.field(DSL.name("CLIENT_SECRET"), String.class);
    public static final Field<String> APP_NAME = DSL.field(DSL.name("APP_NAME"), String.class);
    public static final Field<String> REDIRECT_URIS = DSL.field(DSL.name("REDIRECT_URIS"), String.class);
    public static final Field<Integer> STATUS = DSL.field(DSL.name("STATUS"), Integer.class);
    public static final Field<LocalDateTime> CREATED_AT = DSL.field(DSL.name("CREATED_AT"), LocalDateTime.class);
    public static final Field<LocalDateTime> UPDATED_AT = DSL.field(DSL.name("UPDATED_AT"), LocalDateTime.class);

    /// 状态：启用
    public static final int STATUS_ENABLED = 1;
    /// 状态：禁用
    public static final int STATUS_DISABLED = 0;

    private String clientId;
    private String clientSecret;
    private String appName;
    private String redirectUris;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
