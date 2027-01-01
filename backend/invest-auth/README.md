# invest-auth 统一认证微服务

## 一、模块定位

`invest-auth` 是 invest 工程的**独立统一认证中心**，负责注册、登录、认证、令牌签发与校验。支持 **邮箱 + 验证码登录**、**账号密码登录（用户名或邮箱 + 密码）** 与 **LDAP（OpenLDAP）登录** 三种方式；注册支持 **账号密码注册**（可选同时设置邮箱，邮箱必须验证码验证）与 **邮箱 + 验证码注册** 两种方式，架构上预留多系统接入能力，后续可平滑升级到 OAuth2 / SSO。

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
| 密码哈希 | OpenLDAP SSHA / Hutool BCrypt | LDAP 启用时密码以 `{SSHA}` 摘要写入 OpenLDAP `userPassword`；未启用时本地 BCrypt 兜底 |
| LDAP | OpenLDAP 2.6.15（JNDI 绑定 + 管理员读写） | 邮箱、用户名、密码以 OpenLDAP 目录为权威存储：`uid={username},ou=user,dc=ricewines,dc=github,dc=io`，条目对象类 `inetOrgPerson` |

## 三、核心流程

```
1. 发送验证码  POST /auth/send-code   {clientId, scene=EMAIL, target=邮箱}
       │  Redis 存验证码(TTL) + 频率限制 + 路由到邮箱/短信/dev 通道
       ▼
2a. 邮箱验证码注册 POST /auth/register/email   {clientId, email, code}    -> 自动登录，返回 profileCompleted=false
2b. 完善资料       POST /auth/user/set-password {username, password}（Bearer）-> 邮箱+用户名+密码写入 OpenLDAP
2c. 账号密码注册   POST /auth/register/password {clientId, username, password, email?, emailCode?}
2d. 账号密码登录   POST /auth/login/password   {clientId, account(用户名或邮箱), password} -> OpenLDAP 绑定校验
2e. LDAP 登录      POST /auth/login/ldap       {clientId, username, password} -> 目录绑定成功后映射/建档
2f. 邮箱验证码登录 POST /auth/login            {clientId, scene=EMAIL, target, code}（兼容旧版）
2g. 账号密码用户设置邮箱 POST /auth/user/bind-email {userId, email, code}（必须验证码验证）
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
| `/auth/send-code` | POST | 发送验证码（`scene=EMAIL/PHONE`） |
| `/auth/register/password` | POST | 账号密码注册（可选 `email` + `emailCode` 同时设置邮箱） |
| `/auth/register/email` | POST | 邮箱 + 验证码注册（可选 `username` + `password` 一次性设置账号密码；未设置时返回 `profileCompleted=false`，前端跳转完善资料页） |
| `/auth/login` | POST | 邮箱/手机验证码登录（兼容旧版） |
| `/auth/login/password` | POST | 账号密码登录（`account` 支持用户名或已绑定邮箱；LDAP 启用时以 OpenLDAP 目录绑定为权威校验） |
| `/auth/login/ldap` | POST | LDAP（OpenLDAP）登录 |
| `/auth/refresh` | POST | 刷新令牌 |
| `/auth/logout` | POST | 登出（令牌入黑名单） |
| `/auth/validate` | POST | 校验令牌返回身份（供其他系统调用） |
| `/auth/user/bind-email` | POST | 设置/绑定邮箱（必须邮箱验证码验证） |
| `/auth/user/set-password` | POST | 完善资料 / 设置修改账号密码（Bearer 令牌鉴权；首次设置需 `username` + `password`，同步写入 OpenLDAP 目录） |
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
| `AUTH_USER_CREDENTIAL` | 登录凭据表（V3 新增） | `USER_ID`、`USERNAME`（唯一）、`PASSWORD_HASH`（BCrypt）、`AUTH_TYPE`（PASSWORD/LDAP）、`LDAP_DN` |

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
- **dev 模式默认关闭**：`auth.code.dev-mode` 默认 `false`（走真实邮件/短信通道）；仅本地 `chixuehui` profile 的配置里显式打开 `dev-mode: true`（固定验证码 123456、不真实发信），也可用环境变量 `INVEST_AUTH_CODE_DEV_MODE=true` 临时开启。
- **短信通道**：`SmsCodeSender` 为占位实现，接入阿里云/腾讯云短信 SDK 后替换 `send()` 即可，密钥走环境变量。
- **应用注册鉴权**：`/auth/client/**` 生产必须加网关白名单或管理员鉴权。
- **验证码防刷**：已实现发送间隔（默认 60s）+ 尝试次数（默认 5 次）+ 一次性消费。
- **CORS 白名单**：内置放行 `https://ricewines.github.io` 与本地 `localhost/127.0.0.1/[::1]` 任意端口；自建服务器部署的前端站点（如 `http://47.102.222.192:7080`）通过配置项 `auth.cors.allowed-origins`（逗号分隔多个）追加，三个后端模块配置一致，未登记来源会被 CorsFilter 以 403 拒绝。
- **令牌黑名单**：登出后 jti 写入 Redis 黑名单，有效期与令牌剩余寿命一致。
- **数据库**：dev 用 H2，生产切 MySQL 时修改 datasource 并把 Flyway 脚本中 H2 语法（如 `MERGE`）调整为 MySQL `ON DUPLICATE KEY UPDATE`（生成列 `GENERATED ALWAYS AS ... UNIQUE` 两库均支持）。
- **V1 变更需重置本地库**：V1 / V2 为历史脚本，新增结构一律通过新的 Flyway 迁移（如 `V3__add_password_and_ldap_auth.sql`）落地，严禁改已应用脚本。

## 七、OpenLDAP 接入说明

- 容器：`openldap`（镜像 `osixia/openldap:2.6.15`，映射 `389:389`、`636:636`），目录后缀 `dc=ricewines,dc=github,dc=io`，演示用户 `uid=onkel,ou=user,dc=ricewines,dc=github,dc=io`。
- 配置项（`auth.ldap.*`）：

| 配置 | 默认值 | 说明 |
|------|--------|------|
| `enabled` | `true` | LDAP 登录与目录读写开关 |
| `url` | `ldap://localhost:389` | 多地址逗号分隔；docker 配置为 `ldap://openldap:389` |
| `base-dn` | `dc=ricewines,dc=github,dc=io` | 目录后缀 |
| `user-dn-pattern` | `uid={0},ou=user,dc=ricewines,dc=github,dc=io` | 用户 DN 模板，支持 `{0}` / `{username}` |
| `user-base-dn` | `ou=user,dc=ricewines,dc=github,dc=io` | 用户条目父节点（检索用） |
| `admin-dn` / `admin-password` | `cn=admin,dc=ricewines,dc=github,dc=io` / `poolpool` | 目录管理员，用于条目检索、创建、修改、删除；生产用 `INVEST_AUTH_LDAP_ADMIN_DN` / `INVEST_AUTH_LDAP_ADMIN_PASSWORD` 注入 |
| `connect-timeout-millis` / `read-timeout-millis` | `3000` / `5000` | 超时（毫秒） |

- **目录即权威存储**：注册/完善资料时在 `ou=user` 下创建 `inetOrgPerson` 条目，包含 `uid`（用户名）、`mail`（邮箱）、`userPassword`（`{SSHA}` 摘要）；本地 H2 仅保留 `userId` 映射、邮箱时态历史与令牌黑名单。
- **认证方式**：账号密码登录先按用户名或 `mail` 在目录定位条目，再用用户 DN + 密码向 OpenLDAP 绑定校验；空密码直接拒绝，防止匿名绑定误判。
- **资料闭环**：邮箱验证码注册后返回 `profileCompleted=false`，前端进入完善资料页提交用户名与密码，服务端在目录一次写入邮箱、用户名、密码；之后可用用户名或邮箱 + 密码登录，也可继续用邮箱验证码登录。若用户未完成完善资料直接退出，下次登录仍会被引导回完善资料页。
- **修改与绑定**：`/auth/user/set-password` 修改密码会更新目录 `userPassword`；`/auth/user/bind-email` 会同步更新目录 `mail`（旧条目自动补齐 `inetOrgPerson` 对象类）。
- **一致性补偿**：目录建档后若本地唯一约束失败，事务回滚并自动删除刚创建的目录条目；LDAP 启用时用户名以 `uid` 为 DN，创建后不可改名。
- 首次 LDAP 登录自动建立本地映射（`AUTH_USER` + `AUTH_USER_CREDENTIAL`，`AUTH_TYPE=LDAP`，本地不存密码）。
- **双模式打通**：LDAP 用户登录后先调 `/auth/user/bind-email`（验证码验证）绑定邮箱，再调 `/auth/user/set-password`（Bearer 令牌）追加本地密码；`AUTH_TYPE` 仍保持 `LDAP`、`LDAP_DN` 不丢失，因此同一个账号可同时用 **LDAP 登录**、**邮箱验证码登录**、**账号密码登录**（用户名或邮箱 + 密码）。
- 邮箱验证码注册时可直接带 `username` + `password` 一次性设置密码；若注册时只留邮箱，之后可用邮箱验证码登录取得令牌，再调 `/auth/user/set-password` 补设账号密码。
- 前端统一走 `/auth/login/password`：若账号没有本地 BCrypt 密码且用户名格式合法，服务端自动回退 OpenLDAP 绑定认证，因此 LDAP 用户可直接用目录用户名 + LDAP 密码登录，邮箱用户用邮箱 + 本地密码登录。

---

池老师出品
