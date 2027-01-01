# invest-auth 统一认证集成说明

本文档说明如何将 `invest-auth` 接入后台服务与前端页面，实现「登录后才能访问」。

## 一、整体架构

```
┌─────────────────┐   验证码登录    ┌──────────────┐
│ 前端 (Vue3)      │ ────────────→  │  invest-auth │
│ admin-page 6014 │   Vite 代理     │  :6013       │
│ accounting 6015 │                │  JWT 签发    │
└────────┬────────┘                │  黑名单(Redis)│
         │ 业务请求                 └──────┬───────┘
         │ Authorization: Bearer <token>   │ 共享 secret / Redis
         ▼                                 ▼
┌─────────────────────────────────────────────────┐
│ 业务服务（本地验签，零远程调用）                    │
│  invest-macro :6012   /invest/macro/api          │
│  invest-accounting :6011 /invest/accounting      │
└─────────────────────────────────────────────────┘
```

**鉴权方式**：业务服务用 Hutool JWT 本地验签（与 auth 共享 secret），并读取 auth 写入 Redis 的黑名单 key 判断登出失效，按 clientId 做跨系统隔离。无需远程调用 auth，auth 宕机时已登录用户仍可访问（仅登出失效依赖 Redis）。

## 二、clientId 分配

| 系统 | clientId | 端口 | context-path |
|------|----------|------|--------------|
| invest-admin-page | `invest-admin` | 6014 | /invest-admin-page |
| accounting-page | `invest-accounting` | 6015 | /accounting-page |
| （保留）原 invest 前端 | `invest-page` | 6104 | — |（clientId 保留；前端工程现位于本仓库 `invest-page/` 目录）

**token 携带 clientId**，业务服务校验 token 中的 clientId 与自身配置一致——A 系统的 token 无法访问 B 系统。新 clientId 由 `V2__register_frontend_clients.sql` 自动注册（重启 auth 后 Flyway 应用）。

## 三、启动顺序

1. Redis（本机 6379）
2. `invest-auth`（:6013）
3. `invest-macro`（:6012）、`invest-accounting`（:6011）
4. 前端 `invest-admin-page`（:6014）、`accounting-page`（:6015）（前端工程位于本仓库 `invest-page/` 目录）

> ⚠️ `accounting-page` 原 dev 端口 6013 与 auth 服务冲突，已改为 **6015**，V2 注册表中的 redirectUris 与文档均已同步。

## 四、登录流程

1. 浏览器访问任意业务页 → 路由守卫检测无 token → 跳转 `/login`
2. 登录页选择邮箱/手机 → 调用 `/invest/auth/api/auth/send-code`（dev 固定码 `123456`）
3. 输入验证码 → 调用 `/invest/auth/api/auth/login` → 拿到 `accessToken`/`refreshToken` 存 localStorage
4. 跳转原目标页；后续业务请求由全局 fetch/axios 拦截器自动加 `Authorization: Bearer <token>`
5. 后端拦截器验签通过 → 放行；失败返回 **401** → 前端清 token 并跳登录页
6. 登出调用 `/auth/logout` → auth 将 jti 写入 Redis 黑名单 → 立即失效

## 五、后端接入（新增系统参考）

以 `invest-macro` 为例，共 4 个类 + 配置：

| 文件 | 作用 |
|------|------|
| `io/github/ricewines/auth/AuthProperties.java` | 配置项：enabled / client-id / jwt-secret / blacklist-prefix / exclude-paths |
| `io/github/ricewines/auth/TokenVerifier.java` | 本地验签 + 黑名单 + clientId 隔离，返回 userId |
| `io/github/ricewines/auth/AuthInterceptor.java` | HandlerInterceptor，401 响应 JSON |
| `io/github/ricewines/auth/AuthWebConfig.java` | 注册拦截器与匿名白名单 |

application.yaml 增加：

```yaml
spring:
  data:
    redis:
      host: localhost
      port: 6379
auth:
  enabled: true
  client-id: your-system-id       # 必须与 auth 注册表一致
  jwt-secret: ${INVEST_AUTH_JWT_SECRET:invest-auth-dev-secret-change-me-in-prod-2026}
  blacklist-prefix: 'auth:token:blacklist:'   # 注意：末尾冒号必须加引号，否则 YAML 解析失败
```

pom.xml 增加 `spring-boot-starter-data-redis`（Hutool、Jackson 已有）。

**匿名白名单**（`AuthWebConfig`）：`/h2-console/**`、`/actuator/**`、`/error` 默认放行；`invest-macro` 额外放行 `/sys/sms/handle-push`、`/sys/sms/forward`（短信设备回调）、`/subscribe/**`（邮件退订链接）——这些外部调用无法携带 token。其他系统按需在 `auth.exclude-paths` 追加。

## 六、前端接入（新增系统参考）

以 `invest-admin-page` 为例：

| 文件 | 作用 |
|------|------|
| `src/auth/index.ts` | clientId、token 存储、sendCode/login/logout、`installAuthFetch()` |
| `src/auth/Login.vue` | 验证码登录页（Vant） |
| `src/routers/index.ts` | 登录页 meta.public + `beforeEach` 守卫 |
| `src/main.ts` | 调用 `installAuthFetch()` 包装全局 fetch |
| `src/App.vue` | 登录页隐藏 tabbar |
| `vite.config.ts` | 代理 `/invest/auth/api` → `http://[::1]:6013` |

`accounting-page` 用 axios，对应 `installAuthInterceptors()`（请求带 token、401 跳登录）；admin-page 用原生 fetch，对应 `installAuthFetch()`。

## 七、验证结果（已完成）

用内存 H2 库启动 auth + accounting + macro 三服务实测：

| 场景 | 期望 | 实测 |
|------|------|------|
| 无 token 访问业务接口 | 401 | ✅ 401 |
| 非法 token | 401 | ✅ 401 |
| 合法 token（本系统 clientId） | 放行 | ✅ 200 |
| 跨系统 token（invest-admin 访问 accounting） | 401 | ✅ 401（隔离生效） |
| 登出后 token 访问 | 401 | ✅ 401（黑名单生效） |
| 白名单（短信回调/邮件退订/h2-console） | 不拦截 | ✅ 放行 |
| 前端构建（两个页面） | 成功 | ✅ vite build 通过 |
| 后端编译（三个模块） | 成功 | ✅ mvn compile 通过 |

## 八、安全须知

1. **生产必须改 JWT secret**：三处（auth + 两个业务服务）统一用环境变量 `INVEST_AUTH_JWT_SECRET` 注入，≥32 字节，绝不用默认值。
2. **生产关闭 dev 验证码**：`INVEST_AUTH_CODE_DEV_MODE=false`，接入真实邮件/短信通道。
3. **token 存 localStorage** 有 XSS 风险；如需更高安全等级可改 httpOnly Cookie + CSRF 防护。
4. `/auth/client/register` 无鉴权，生产必须加管理端访问控制。
5. 密钥/验证码/令牌一律不要写入日志；登录页提示「dev 固定码 123456」仅开发期可见，生产务必移除。
