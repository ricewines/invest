# invest-auth 统一认证微服务

## 一、模块定位

`invest-auth` 是 invest 工程的**独立统一认证中心**，负责登录、认证、令牌签发与校验。初期支持**邮箱验证码**和**手机验证码**登录，架构上预留多系统接入能力，后续可平滑升级到 OAuth2 / SSO。

- **独立部署**：不改 `invest-macro` / `invest-accounting` 现有登录代码，新服务独立运行（端口 6013）。
- **多系统隔离**：token 携带 `clientId`，每个接入系统在 `AUTH_CLIENT` 表注册，校验时可校验令牌与系统是否匹配，防止 token 跨系统使用。
- **可移植**：核心代码不依赖 invest 私有公共库（JWT 用工程已有的 Hutool），可整体复制到 seenings 工程适配。

## 二、技术栈

| 能力 | 选型 | 说明 |
|------|------|------|
| 框架 | Spring Boot 4.2.0 / Java 25 | 与父工程一致 |
| Web | spring-boot-starter-webmvc | 声明式 `@HttpExchange` 接口 |
| 存储 | H2 + Flyway + jOOQ | 与工程其他模块一致，生产可切 MySQL |
| 验证码 | Redis (StringRedisTemplate) | TTL、频率限制、尝试次数、一次性消费 |
| 邮件 | Spring JavaMailSender | 163 SMTP，密钥走环境变量 |
| JWT | Hutool JWT (HMAC-SHA256) | 免新增依赖，access/refresh 双令牌 |

## 三、核心流程

```
1. 发送验证码  POST /auth/send-code   {clientId, scene, target}
       │  Redis 存验证码(TTL) + 频率限制 + 路由到邮箱/短信/dev 通道
       ▼
2. 验证码登录  POST /auth/login        {clientId, scene, target, code}
       │  校验验证码 -> 查/建用户(自动注册) -> 签发 access + refresh token
       ▼
3. 业务调用    Authorization: Bearer <accessToken>
       │  各系统通过 POST /auth/validate 校验令牌、获取 {userId, clientId}
       ▼
4. 令牌续期    POST /auth/refresh      {refreshToken}
5. 登出        POST /auth/logout       Authorization: Bearer <accessToken>（jti 加入黑名单）
```

## 四、API 一览

基路径：`http://localhost:6013/invest/auth/api`

| 接口 | 方法 | 说明 |
|------|------|------|
| `/auth/send-code` | POST | 发送验证码 |
| `/auth/login` | POST | 验证码登录 |
| `/auth/refresh` | POST | 刷新令牌 |
| `/auth/logout` | POST | 登出（令牌入黑名单） |
| `/auth/validate` | POST | 校验令牌返回身份（供其他系统调用） |
| `/auth/user/modify-email` | POST | 修改邮箱（关闭旧版本 + 插入新版本） |
| `/auth/user/modify-phone` | POST | 修改手机（关闭旧版本 + 插入新版本） |
| `/auth/user/identity-history` | GET | 查询身份全部版本（邮箱+手机历史链） |
| `/auth/user/identity-as-of?userId=&point=` | GET | as-of 查询：某时间点生效的身份（point 省略=当前） |
| `/auth/client/register` | POST | 注册接入应用（⚠️生产需鉴权） |
| `/auth/client/status` | POST | 启用/禁用应用 |
| `/auth/client/list` | GET | 应用列表 |

## 五、数据库设计（时态表 / SCD Type 2）

身份数据采用**拉链时态表**设计，表自身即保存全部历史版本，无需额外历史表：

| 表 | 作用 | 关键字段 |
|----|------|----------|
| `AUTH_CLIENT` | 接入应用注册表 | `CLIENT_ID` 主键、状态 |
| `AUTH_USER` | 身份主体表（只存 ID + 状态） | `USER_ID` 主键 |
| `AUTH_USER_EMAIL` | 邮箱时态表 | `EMAIL`、`VALID_FROM`、`VALID_TO`、`IS_CURRENT`、`CHANGE_TYPE` |
| `AUTH_USER_PHONE` | 手机时态表 | `PHONE`、`VALID_FROM`、`VALID_TO`、`IS_CURRENT`、`CHANGE_TYPE` |

**版本链机制**（邮箱/手机完全独立）：
- 首次绑定插入一个 `IS_CURRENT=TRUE` 版本（`CHANGE_TYPE=BIND`）。
- 修改身份 = **关闭旧版本**（`IS_CURRENT=FALSE`、`VALID_TO=修改时刻`）+ **插入新版本**（`CHANGE_TYPE=MODIFY`），同一事务完成。旧值不删除，历史自然留存。
- 被释放的旧值再次绑定他人时，新版本标记为 `REBIND`。
- `AUTH_USER_EMAIL.UQ_EMAIL` / `AUTH_USER_PHONE.UQ_PHONE` 是生成列：`CASE WHEN IS_CURRENT THEN 值 ELSE NULL END`，**仅当前版本参与唯一约束**，历史版本为 NULL 不冲突。因此"当前值全局唯一"由 DB 兜底（并发抢绑抛唯一约束异常 → 转业务错误），而旧值可被复用。
- 时间区间为左闭右开 `[VALID_FROM, VALID_TO)`，当前版本 `VALID_TO=9999-12-31`。

**查询能力**：
- 登录：按值查 `IS_CURRENT=TRUE` 版本。
- 历史：`GET /auth/user/identity-history` 返回该用户邮箱+手机的全部版本（含已关闭版本）。
- 时点回溯：`GET /auth/user/identity-as-of?userId=&point=`，按 `VALID_FROM <= t < VALID_TO` 还原任意时间点的身份。

### 身份修改与历史

- 修改邮箱 / 手机为**分开的两个接口**（`modify-email` / `modify-phone`），互不影响，各自独立成版本链。
- 历史不再是外挂表，而是时态表中的 `IS_CURRENT=FALSE` 版本，通过 `identity-history` 查询。
- ⚠️ 当前修改接口按 `userId` 直接生效，生产环境接入时应叠加校验：本人修改需验证码确认新身份，管理员修改需管理端鉴权。

1. 调用 `/auth/client/register` 注册应用，获得 `clientId` / `clientSecret`。
2. 前端登录时携带 `clientId` 调用 `/auth/login`。
3. 业务系统服务端用 `RemoteAuthClient`（声明式 HTTP Client）调用 `/auth/validate` 校验令牌：
   ```java
   @ImportHttpServices(group = "auth", basePackageClasses = RemoteAuthClient.class)
   ```
   ```yaml
   spring:
     http:
       serviceclient:
         auth:
           base-url: http://localhost:6013/invest/auth/api
   ```
4. 校验时传入 `X-Auth-Client-Id`，令牌中 clientId 不一致将被拒绝，实现隔离。

## 六、安全与生产建议

- **JWT 密钥**：生产必须通过环境变量 `INVEST_AUTH_JWT_SECRET` 注入（长度 >= 32 字节），切勿使用默认值。
- **关闭 dev 模式**：生产设 `INVEST_AUTH_CODE_DEV_MODE=false`，启用真实邮件/短信通道。
- **短信通道**：`SmsCodeSender` 为占位实现，接入阿里云/腾讯云短信 SDK 后替换 `send()` 即可，密钥走环境变量。
- **应用注册鉴权**：`/auth/client/**` 生产必须加网关白名单或管理员鉴权。
- **验证码防刷**：已实现发送间隔（默认 60s）+ 尝试次数（默认 5 次）+ 一次性消费。
- **令牌黑名单**：登出后 jti 写入 Redis 黑名单，有效期与令牌剩余寿命一致。
- **数据库**：dev 用 H2，生产切 MySQL 时修改 datasource 并把 Flyway 脚本中 H2 语法（如 `MERGE`）调整为 MySQL `ON DUPLICATE KEY UPDATE`（生成列 `GENERATED ALWAYS AS ... UNIQUE` 两库均支持）。
- **V1 变更需重置本地库**：本次表结构重构改写了已应用的 V1，本地 H2 库需删除/重命名 `invest-auth.mv.db` 后重启（详见 HELP.md 第 5 节）。生产严禁改已应用脚本，应新增 V3 迁移。
