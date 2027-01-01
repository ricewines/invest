# invest-auth 本地操作手册

## 前置条件

1. Redis 运行在本机 `localhost:6379`（验证码/黑名单存储）。
2. JDK 25+（工程用 GraalVM 25 / OpenJDK 27 均可）。
3. 邮件密钥（生产发信时需要）：环境变量 `QAZCXH_163_COM_MAIL_PASSWORD`。
4. OpenLDAP 容器 `openldap`（镜像 `osixia/openldap:2.6.15`，映射 `389:389`、`636:636`，目录后缀 `dc=ricewines,dc=github,dc=io`，演示账号 `onkel/poolpool`）。

> **⚠️ PowerShell 5.1 有两个坑，本文档命令已按此写好，请整段复制，不要手动改引号**
>
> 1. `curl` 是 `Invoke-WebRequest` 的别名，用 `-H`/`-d` 会报 `无法绑定参数"Headers"` → 必须用 **`curl.exe`**。
> 2. `curl.exe -d '{"k":"v"}'` 中**双引号会被 PowerShell 吞掉**，服务端收到 `{k:v}`，报
>    `JSON parse error: Unexpected character ('c' ...) was expecting double-quote to start property name`
>    → 必须把每个双引号写成 `\"`，即 `-d '{\"k\":\"v\"}'`。
>
> 想永久消除别名可在 profile 中执行 `Remove-Alias curl`。
>
> **更稳的原生写法（推荐，无需转义双引号）**：
> ```powershell
> [Console]::OutputEncoding = [Text.Encoding]::UTF8
> $body = @{clientId='invest-page'; scene='EMAIL'; target='test@example.com'} | ConvertTo-Json
> Invoke-RestMethod -Uri 'http://localhost:6013/invest/auth/api/auth/send-code' `
>   -Method Post -ContentType 'application/json' `
>   -Body ([Text.Encoding]::UTF8.GetBytes($body))
> ```
> 中文响应乱码只需在会话中执行首行的 `[Console]::OutputEncoding = ...`（仅显示问题，不影响接口）。

## 1. 加载环境变量与 JDK（Windows PowerShell）

```shell
Get-Content D:\Users\CXH\data\secret\.env.secret.txt | ForEach-Object {$l=$_.Trim();if($l -and !$l.StartsWith("#")){$i=$l.IndexOf('=');$k=$l.Substring(0,$i).Trim();$v=$l.Substring($i+1).Trim();[Environment]::SetEnvironmentVariable($k,$v,"Process")}} ;
$env:JAVA_HOME = "C:\Users\chixu\.jdks\graalvm-ce-25.0.2" ;
```

## 2. 切换目录并编译

```shell
cd ~/IdeaProjects/ricewines/invest/ ;
./mvnw clean install -pl invest-auth -am ;
```

## 3. 启动服务

```shell
./mvnw spring-boot:run -pl invest-auth ;
```

启动后服务地址：`http://localhost:6013/invest/auth/api`
H2 控制台：`http://localhost:6013/invest/auth/api/h2-console`

## 4. 本地联调流程（本地 chixuehui profile 已开 dev 模式，固定验证码 123456）

### 4.1 注册接入应用（首次）

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/client/register `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"clientSecret\":\"invest-page-dev-secret\",\"appName\":\"Invest前端\",\"redirectUris\":\"http://localhost:6104\",\"status\":1}'
```

> 注：Flyway 迁移已内置 `invest-page` 应用，**此步通常可跳过**；对已存在的 clientId 重复注册会报"系统繁忙"（主键冲突，可忽略）。只有接入新系统时才需要执行本步。若命令返回 `JSON parse error`，说明双引号未转义，请整段复制上面的命令。

### 4.2 发送验证码

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/send-code `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"scene\":\"EMAIL\",\"target\":\"test@example.com\"}'
```

### 4.3 验证码登录（dev 固定码 123456）

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/login `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"scene\":\"EMAIL\",\"target\":\"test@example.com\",\"code\":\"123456\"}'
```

响应中的 `accessToken` 用于后续接口，`refreshToken` 用于续期。

### 4.4 校验令牌（其他系统服务端调用）

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/validate `
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VySWQiOiIxIiwiY2xpZW50SWQiOiJpbnZlc3QtcGFnZSIsInRva2VuVHlwZSI6IkFDQ0VTUyIsImp0aSI6IjIxMjcwNDQ1MDg2ODQ3MjIxNzYiLCJpYXQiOjE3OTU5NjE5MDQsImV4cCI6MTc5NTk2OTEwNH0.6zaXdUyXhlSXoKEMIB5tJV3wS3w-unjf9FLI5JbEvdg" `
  -H "X-Auth-Client-Id: invest-page"
```

### 4.5 刷新令牌 / 登出

```shell
# 刷新
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/refresh `
  -H "Content-Type: application/json" `
  -d '{\"refreshToken\":\"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VySWQiOiIxIiwiY2xpZW50SWQiOiJpbnZlc3QtcGFnZSIsInRva2VuVHlwZSI6IlJFRlJFU0giLCJqdGkiOiIyMTI3MDQ0NTA4Nzg5NTc5Nzc2IiwiaWF0IjoxNzk1OTYxOTA0LCJleHAiOjE3OTY1NjY3MDR9.kBZd66q15aW8tPb_pL5gD-Mg7pEf8AvYC_Zg7teH0L4\"}'

# 登出
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/logout `
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VySWQiOiIxIiwiY2xpZW50SWQiOiJpbnZlc3QtcGFnZSIsInRva2VuVHlwZSI6IkFDQ0VTUyIsImp0aSI6IjIxMjcwNDQ1MDg2ODQ3MjIxNzYiLCJpYXQiOjE3OTU5NjE5MDQsImV4cCI6MTc5NTk2OTEwNH0.6zaXdUyXhlSXoKEMIB5tJV3wS3w-unjf9FLI5JbEvdg"
```

## 4.6 账号密码 / LDAP / 绑定邮箱联调

### 4.6.1 账号密码注册（不设邮箱）

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/register/password `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"username\":\"chixu_demo\",\"password\":\"Passw0rd!2026\"}'
```

### 4.6.2 账号密码注册（同时设置邮箱，需先发验证码）

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/send-code `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"scene\":\"EMAIL\",\"target\":\"demo1@example.com\"}'

curl.exe -X POST http://localhost:6013/invest/auth/api/auth/register/password `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"username\":\"chixu_demo2\",\"password\":\"Passw0rd!2026\",\"email\":\"demo1@example.com\",\"emailCode\":\"123456\"}'
```

### 4.6.3 邮箱 + 验证码注册

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/send-code `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"scene\":\"EMAIL\",\"target\":\"demo2@example.com\"}'

curl.exe -X POST http://localhost:6013/invest/auth/api/auth/register/email `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"email\":\"demo2@example.com\",\"code\":\"123456\"}'
```

### 4.6.4 账号密码登录（account 支持用户名或已绑定邮箱）

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/login/password `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"account\":\"chixu_demo\",\"password\":\"Passw0rd!2026\"}'
```

### 4.6.4.1 账号密码登录自动兼容 LDAP 目录账号

`/auth/login/password` 在账号没有本地 BCrypt 密码时，会自动回退 OpenLDAP 绑定认证：直接用 LDAP 用户名（如 `onkel`）+ LDAP 密码登录并自动建立本地映射，因此前端只需一个「账号密码登录」入口即可覆盖 LDAP 与邮箱两类账号。

### 4.6.5 LDAP（OpenLDAP）登录

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/login/ldap `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"username\":\"onkel\",\"password\":\"poolpool\"}'
```

首次 LDAP 登录会自动建立本地映射（`AUTH_TYPE=LDAP`，本地不存密码）；后续同用户名走本地映射签发令牌。

### 4.6.6 账号密码用户设置邮箱（验证码验证）

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/send-code `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"scene\":\"EMAIL\",\"target\":\"bind1@example.com\"}'

curl.exe -X POST http://localhost:6013/invest/auth/api/auth/user/bind-email `
  -H "Content-Type: application/json" `
  -d '{\"userId\":66,\"email\":\"bind1@example.com\",\"code\":\"123456\"}'
```

> 数据库变更见 `V3__add_password_and_ldap_auth.sql`（新增 `AUTH_USER_CREDENTIAL`），启动时 Flyway 自动迁移。

### 4.7 邮箱验证码注册 + 设置账号密码 / LDAP 用户双模式

#### 4.7.1 邮箱验证码注册时直接设置账号密码

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/send-code `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"scene\":\"EMAIL\",\"target\":\"hybrid@example.com\"}'

curl.exe -X POST http://localhost:6013/invest/auth/api/auth/register/email `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"email\":\"hybrid@example.com\",\"code\":\"123456\",\"username\":\"hybrid_user\",\"password\":\"Passw0rd!2026\"}'
```

注册后既可用邮箱验证码登录，也可用 `hybrid@example.com` 或 `hybrid_user` + `Passw0rd!2026` 密码登录。

#### 4.7.2 邮箱验证码注册后补设账号密码

先用 `/auth/login`（scene=EMAIL）取得 `accessToken`，然后调用：

```shell
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/user/set-password `
  -H "Content-Type: application/json" `
  -H "Authorization: Bearer <accessToken>" `
  -d '{\"username\":\"emailonly_user\",\"password\":\"Passw0rd!2026\"}'
```

#### 4.7.3 LDAP 用户打通邮箱验证码登录与密码登录

```shell
# 1) LDAP 登录取得 accessToken 与 userId
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/login/ldap `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"username\":\"onkel\",\"password\":\"poolpool\"}'

# 2) 绑定邮箱（验证码验证）
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/send-code `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-page\",\"scene\":\"EMAIL\",\"target\":\"onkel_ldap@example.com\"}'
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/user/bind-email `
  -H "Content-Type: application/json" `
  -d '{\"userId\":65,\"email\":\"onkel_ldap@example.com\",\"code\":\"123456\"}'

# 3) 追加本地账号密码（Bearer 令牌，username 可省略表示沿用 LDAP uid）
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/user/set-password `
  -H "Content-Type: application/json" `
  -H "Authorization: Bearer <accessToken>" `
  -d '{\"password\":\"LdapPassw0rd!2026\"}'
```

完成后同一个账号支持三种登录：`/auth/login/ldap`、`/auth/login`（邮箱验证码）、`/auth/login/password`（`account` 可填 LDAP 用户名或绑定邮箱）。LDAP 用户的 `AUTH_TYPE=LDAP` 与 `LDAP_DN` 保留不变。

> 注意：验证码为一次性消费，绑定邮箱 / 注册消耗后，再次用邮箱验证码登录需重新调用 `/auth/send-code`。

### 4.8 注册 → 完善资料 → 登录 → 退出登录闭环（OpenLDAP 存储管理）

> 需要 `auth.ldap.*` 管理员配置指向本机 OpenLDAP 容器（默认 `cn=admin,dc=ricewines,dc=github,dc=io` / `poolpool`，可用 `INVEST_AUTH_LDAP_ADMIN_DN` / `INVEST_AUTH_LDAP_ADMIN_PASSWORD` 覆盖）。

```shell
# 1) 发送邮箱验证码
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/send-code `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-accounting\",\"scene\":\"EMAIL\",\"target\":\"newuser@example.com\"}'

# 2) 邮箱注册（仅邮箱 + 验证码）：返回 profileCompleted=false 与令牌
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/register/email `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-accounting\",\"email\":\"newuser@example.com\",\"code\":\"123456\"}'

# 3) 完善资料：用注册返回的 accessToken 设置用户名与密码（写入 OpenLDAP）
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/user/set-password `
  -H "Content-Type: application/json" `
  -H "Authorization: Bearer <accessToken>" `
  -d '{\"username\":\"newuser\",\"password\":\"Passw0rd!2026\"}'

# 4) 校验目录条目：uid / mail / userPassword({SSHA}) 已写入
docker exec openldap ldapsearch -x -H ldap://localhost:389 `
  -D "cn=admin,dc=ricewines,dc=github,dc=io" -w poolpool `
  -b "uid=newuser,ou=user,dc=ricewines,dc=github,dc=io" -s base

# 5) 账号密码登录：用户名或邮箱均可，走 OpenLDAP 绑定校验
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/login/password `
  -H "Content-Type: application/json" `
  -d '{\"clientId\":\"invest-accounting\",\"account\":\"newuser\",\"password\":\"Passw0rd!2026\"}'

# 6) 退出登录：令牌入黑名单
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/logout `
  -H "Authorization: Bearer <accessToken>"

# 7) 退出后校验令牌应失败：令牌已登出
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/validate `
  -H "Authorization: Bearer <accessToken>"
```

> 说明：注册接口返回的 `profileCompleted=false` 时，前端路由守卫会强制进入完善资料页；完善资料成功后再次登录 `profileCompleted=true`。修改密码同样更新目录 `userPassword`；绑定邮箱同步更新目录 `mail`。

## 5. 身份时态表联调

```shell
# 修改邮箱（关闭旧版本 + 插入新版本，邮箱/手机互不影响）
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/user/modify-email `
  -H "Content-Type: application/json" `
  -d '{\"userId\":1,\"email\":\"new@example.com\"}'

# 修改手机
curl.exe -X POST http://localhost:6013/invest/auth/api/auth/user/modify-phone `
  -H "Content-Type: application/json" `
  -d '{\"userId\":1,\"phone\":\"13800002222\"}'

# 查询全部版本（含已关闭的历史版本）
curl.exe "http://localhost:6013/invest/auth/api/auth/user/identity-history?userId=1"

# as-of 查询：某时间点的生效身份（point 省略=当前）
curl.exe "http://localhost:6013/invest/auth/api/auth/user/identity-as-of?userId=1&point=2026-11-29T21:00:00"
```

响应中每个版本含 `fieldType`/`value`/`validFrom`/`validTo`/`isCurrent`/`changeType`（BIND/MODIFY/REBIND）。

### ⚠️ 变更 V1 后必须重置本地库

本次把 `AUTH_USER` 单表重构为时态表（新增 `AUTH_USER_EMAIL`/`AUTH_USER_PHONE`、删除 V2 历史表），**修改了已应用的 V1**，Flyway 会因 checksum 不一致拒绝启动。本地 H2 库需重置一次（会清空该库数据，请先备份）：

1. 停止所有占用该库的服务（确认 `invest-auth` 未运行）。
2. 删除/重命名库文件：`D:\Users\CXH\chixuehui-data\database\invest\invest-auth.mv.db`（建议重命名为 `.bak` 保留）。
3. 重新启动服务，Flyway 会自动用新 V1 建表。

> 生产环境（MySQL）严禁改已应用脚本：正确做法是新增 V3 迁移做结构演化。本模块处于开发期，故直接重写 V1。

## 6. 常见问题

| 现象 | 原因 / 处理 |
|------|-------------|
| 报 `无法绑定参数"Headers"` | 用了 `curl` 别名，改 `curl.exe` |
| 报 `JSON parse error: Unexpected character` | PowerShell 吞了双引号，`-d` 中每个 `"` 改写成 `\"`；或改用 `Invoke-RestMethod` |
| 启动报 Redis 连接失败 | 确认本机 Redis 已启动（6379） |
| 发送验证码报"发送过于频繁" | 默认 60s 间隔，调小 `auth.code.send-interval-seconds` 或等待 |
| 登录报"接入系统未注册" | 先调用 `/auth/client/register` 注册 clientId |
| 报 553 Mail from must equal authorized user | 163/QQ SMTP 要求发件人等于登录账号；代码已用 `spring.mail.username` 作为 From，检查该配置不要写成其他邮箱、且无前后空格 |
| 邮件发不出去 | 默认 `auth.code.dev-mode=false` 走真实发信，需配置 `QAZCXH_163_COM_MAIL_PASSWORD`；仅本地 `chixuehui` profile 默认开 dev 模式（固定 123456，不真实发信） |
| 令牌校验失败 | 检查 Bearer 前缀、令牌是否过期、clientId 是否匹配 |
| LDAP 登录报"LDAP 服务暂不可用" | 确认 `openldap` 容器已启动且 389 端口可访问；docker 环境配置 `ldap://openldap:389` |
| LDAP 登录报"用户名或密码错误" | 用 `docker exec openldap ldapwhoami -x -H ldap://localhost:389 -D "uid=onkel,ou=user,dc=ricewines,dc=github,dc=io" -w poolpool` 验证目录账号 |
| 设置邮箱报验证码错误 | 先调 `/auth/send-code`（scene=EMAIL）获取验证码，本地 `chixuehui` profile 的 dev 模式固定 123456，且需等待 60s 发送间隔 |
| 完善资料/注册报"LDAP 服务暂不可用" | 检查 `openldap` 容器 389 端口与 `auth.ldap.url`、`auth.ldap.admin-dn` / `admin-password`（容器环境变量 `LDAP_ADMIN_PASSWORD`）是否一致 |
| 完善资料报"用户名已被注册/邮箱已被其他用户绑定" | 用户名 `uid` 与邮箱 `mail` 在 OpenLDAP `ou=user` 下全局唯一，先用 `ldapsearch` 确认是否已存在 |
| 完善资料后改用户名报"用户名创建后不可修改" | LDAP 以 `uid` 作为 DN，用户名创建即固定 |

## 7. 移植到 seenings

1. 复制 `invest-auth/src/main/java/io/github/ricewines/auth` 整个包。
2. 包名 `io.github.ricewines.auth` → seenings 的包名（如 `io.github.seenings.auth`）。
3. 响应类 `R` 可直接替换为 seenings 的 `io.github.seenings.common.model.R`。
4. 依赖：seenings 已有 `seen-extra`（含 Hutool），JWT 部分可改用其 `JwtUtil` 或保留 Hutool JWT。
5. Flyway 脚本迁移到 seenings 的 `schema/init.sql`（注意 seenings 用 MyBatis-Plus，需把 jOOQ Repository 改为 Mapper）。

---

池老师出品
