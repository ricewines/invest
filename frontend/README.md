# invest-page 前端项目

> 原独立仓库 `ricewines/invest-page` 已并入 `ricewines/invest` 仓库，前端统一位于本仓库 `frontend/` 目录（原 `invest-page/`），与后端工程（`backend/` 下的 `invest-auth`、`invest-accounting`、`invest-macro`）同仓管理。

## 技术栈

Vue 3 + TypeScript + Vite

## 技术说明

1. 项目统一采用 Vue3 `<script setup>`
   单文件组件语法，参考官方文档：[script setup docs](https://v3.vuejs.org/api/sfc-script-setup.html#sfc-script-setup)
2. TS 工程化配置、IDE 推荐配置可查阅 Vue 官方 TS
   指南：[Vue Docs TypeScript Guide](https://vuejs.org/guide/typescript/overview.html#project-setup)

## 项目模块说明

1. accounting-page：账务页面子模块
2. invest-admin-page：投资管理后台页面子模块
3. sms-page：短信转发独立页面子模块

## 注册 / 登录 / 退出闭环

三个页面统一对接 `invest-auth`，邮箱、用户名、密码均以 OpenLDAP 目录为权威存储，完整闭环为：**邮箱验证码注册 → 完善资料（设置用户名与密码）→ 登录 → 退出登录**。

| 环节 | 页面 / 请求 | 说明 |
|------|-------------|------|
| 邮箱注册 | 登录页「邮箱注册」Tab → `POST /auth/send-code` + `POST /auth/register/email` | 返回 `profileCompleted=false` 与令牌，自动跳转完善资料页 |
| 完善资料 | `/complete-profile` 页 → `POST /auth/user/set-password`（Bearer） | 填写用户名、密码、确认密码；服务端把邮箱 + 用户名 + 密码一并写入 OpenLDAP |
| 邮箱验证码登录 | 登录页「邮箱验证码登录」→ `POST /auth/login` | 已注册但未完善资料的用户登录后同样被引导到完善资料页 |
| 账号密码登录 | 登录页「账号密码登录」→ `POST /auth/login/password` | 账号支持 OpenLDAP 用户名或邮箱 + 密码 |
| 退出登录 | 业务页右上角「退出」→ `POST /auth/logout` | 服务端令牌加入黑名单，清空本地令牌并返回登录页 |

- `accounting-page` 使用 `clientId=invest-accounting`，`invest-admin-page` 与 `sms-page` 共用 `clientId=invest-admin`（令牌存储亦共享，两个页面免重复登录），与账务系统按应用隔离。
- 路由守卫：无令牌跳登录页；有令牌但 `profileCompleted=false` 强制进入 `/complete-profile`；已登录禁止回退登录页。
- 登录成功后保存 access/refresh token 与 `profileCompleted` 标记，业务请求自动带 `Authorization: Bearer`，401 自动跳转登录页。

## 行情页面（invest-admin-page）

- 页面路径：`/market`，位于 `invest-admin-page` 底部导航「行情」Tab，展示沪深两市 ETF 基金列表（代码、简称、交易所、全称、四大类、跟踪指数、基金公司、基金经理、托管人、上市日期、深交所当前规模）。
- 数据接口：`GET /market/etf-list`（`invest-macro`，默认前缀 `/invest/macro/api`）；`refresh=true` 强制刷新后端缓存，合并结果默认 30 分钟内存缓存，刷新失败时降级返回旧缓存。
- 数据来源：上交所基金列表接口 `commonSoaQuery.do`（`sqlId=FUND_LIST`，`fundType=00`，分页合并）+ 深交所直连 JSON 接口 `api/report/ShowReport/data`（`CATALOGID=1945`、`TABKEY=tab1`，对应 `https://www.szse.cn/market/product/list/etfList/index.html`）。深交所基本信息缓存于 Redis（键 `invest:etf:szse:basic`，TTL 1 天），Redis 异常时降级内存缓存，直连失败时降级返回旧数据。
- 四大类分类：上交所按 `subClass` 子类别归类，深交所按基金简称与跟踪指数代码归类（排除「黄金股ETF」「现金流ETF」等股票类误判），统一输出 `category`/`categoryLabel` 与交易所标识 `exchange`（`SSE`/`SZSE`）；接口支持 `category` 参数服务端过滤（`all/stock/bond/money/commodity`）。
- 页面支持按四大类（股票 / 债券 / 货币 / 商品）与关键字（代码、简称、指数、基金公司、交易所）本地筛选，列表懒加载。

## 北交所 ETF 监测（invest-macro）

- 核查结论：北交所官网产品栏目目前只有股票与债券，尚无 ETF 产品；证监会 2026-10 表示稳步推出北证50ETF。
- 定时监测：`BseEtfMonitorService` 每日 09:00（Asia/Shanghai，可用 `invest.bse.etf.monitor-cron` 调整）检查北交所产品栏目与证券列表接口，发现 ETF 后向管理员邮箱（`invest.bse.etf.admin-email` / `INVEST_ADMIN_EMAIL`，默认同发件邮箱）发送告警邮件，并用 Redis 键 `invest:bse:etf:alerted:*` 去重（7 天），避免重复告警。
- 运维可调用 `GET /market/bse-etf-check`（需登录）手动触发一次核查与告警。

## 投资比例页面（invest-admin-page）

- 页面路径：`/operation`（底部导航「操作」Tab），展示当月 AI 投资比例推荐（债券 / 股票 / 货币 / 商品四大类占比与更新时间）。
- 数据接口：`GET /invest-ratio/monthly`（`invest-macro`）；推荐内容按「用户 + 月份」持久化存储（表 `INVEST_RATIO_MONTHLY`），同一用户同一月份查询结果一致；`refresh=true` 强制重新生成并覆盖本月记录。
- 月度邮件任务（每月 5 号）与月度推荐共用同一 AI 生成逻辑（`/invest-ratio/position-add-and-adjust`）。

## 短信转发页面（sms-page）

- 独立前端工程，本地开发端口 6016，部署路径 `/sms-page/`（GitHub Pages 为 `/invest/sms-page/`）；顶部导航提供返回「投资管理」与「退出」操作。
- 功能：按发送号码筛选、短信分页列表、未读数铃铛红点、详情弹窗（未读自动标记已读）、SSE 实时订阅 `GET /sys/sms/subscribe`（`new-sms` 事件自动刷新并触发浏览器通知）。
- 接口统一走 `invest-macro` 的 `/sys/sms/*`，复用 `invest-admin` 的认证客户端与令牌，登录状态与投资管理后台共享；SSE 令牌通过 `access_token` 查询参数传递。

## 发布规范

1. 版本统一读取根目录 `version.txt` 文件，全页面共用同一版本号 `INVEST_VERSION`
2. 代码提交、版本标签、npm 包发布统一流程，操作步骤详见 HELP.md
3. npm 发布支持两条路径：推送 `v*` 标签（或手动触发）由 invest 仓库根 `.github/workflows/publish-npm.yml` 自动发布三个子包（需 invest 仓库 Secret `NPM_TOKEN`）；也可本地 `npm login` 后分模块 `npm publish`，操作步骤详见 HELP.md

## GitHub Pages 工作流发布

工作流文件位于 invest 仓库根 `.github/workflows/publish-pages.yml`，在推送 `v*` 标签或手动触发时，自动安装依赖、构建三个前端子项目、合并站点并发布到 GitHub Pages：

| 站点路径 | 对应子模块 | 说明 |
|----------|------------|------|
| `/invest/` | invest 仓库根 `.github/scripts/assemble-pages.mjs` 生成 | 三个前端入口导航页 |
| `/invest/accounting-page/` | `frontend/accounting-page` | 账务页面 |
| `/invest/invest-admin-page/` | `frontend/invest-admin-page` | 投资管理后台 |
| `/invest/sms-page/` | `frontend/sms-page` | 短信转发独立页面 |

- 构建时通过 `VITE_PUBLIC_BASE` 自动注入仓库子路径，路由与静态资源均适配 GitHub Pages。
- 通过 `404.html` + 入口 HTML 恢复脚本支持 Vue Router history 模式深链接访问。
- 后端接口地址通过 invest 仓库 Variables 注入：`VITE_AUTH_API_BASE`、`VITE_ACCOUNTING_API_BASE`、`VITE_MACRO_API_BASE`，当前统一指向已发布的 HTTPS 网关 `https://invest-accounting.app.workbuddy.host/invest/*/api`；未配置时保持本地相对路径。
- 该发布域名带平台分享码门禁，invest 仓库变量 `VITE_SHARECODE`（当前 `YUQ7GXZGQL`）在构建时注入，前端会为所有接口请求自动追加 `?sharecode=` 查询参数。
- 发布平台会覆盖 `Authorization` 头，业务令牌同时通过白名单头 `X-Auth-Token` 透传，后端由 `BusinessTokenHeaderFilter` 映射为 `Authorization`。

## 开发环境依赖

Node.js 26.15.1（IDE内置Node版本）

池老师出品