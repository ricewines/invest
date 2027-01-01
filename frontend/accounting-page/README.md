# accounting-page（记账前端）

Vue3 + Vite + Vant。dev 端口 **6015**（原 6013 与 invest-auth 服务冲突，已改），代理 `/invest/accounting/api` → 6011。

## 登录认证

已集成 `invest-auth` 统一认证，**未登录无法访问任何页面**：

- clientId：`invest-accounting`（由 auth 的 V2 迁移注册）
- 登录页 `/login`：邮箱/手机验证码登录，dev 固定验证码 `123456`
- token 存 localStorage，axios 请求拦截器自动携带 `Authorization: Bearer <token>`
- 401 自动清除 token 并跳登录页
- 认证服务地址由 Vite 代理 `/invest/auth/api` → `http://[::1]:6013`

## 启动

```bash
npm install
npm run dev
```

需先启动 Redis(6379)、invest-auth(6013)、invest-accounting(6011)。

完整集成说明见 `../../invest/INTEGRATION.md`。
