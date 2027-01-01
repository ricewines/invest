# invest-page Frontend Project

> The former standalone repository `ricewines/invest-page` has been merged into the `ricewines/invest` repository. The frontend now lives under `frontend/` in the same repository (formerly `invest-page/`), alongside the backend project (`invest-auth`, `invest-accounting`, `invest-macro` under `backend/`).

## Tech Stack

Vue 3 + TypeScript + Vite

## Technical Notes

1. All pages use Vue 3 `<script setup>` single-file components; see [script setup docs](https://v3.vuejs.org/api/sfc-script-setup.html#sfc-script-setup).
2. TypeScript engineering setup and IDE recommendations: [Vue Docs TypeScript Guide](https://vuejs.org/guide/typescript/overview.html#project-setup).

## Modules

1. accounting-page: accounting frontend module
2. invest-admin-page: investment admin frontend module
3. sms-page: standalone SMS forwarding frontend module

## Register / Login / Logout Closed Loop

All three pages integrate with `invest-auth`. Email, username and password are all stored and managed in the OpenLDAP directory. The full loop is: **email code registration -> complete profile (username + password) -> login -> logout**.

| Step | Page / Requests | Notes |
|------|-----------------|-------|
| Email registration | Login page "邮箱注册" tab -> `POST /auth/send-code` + `POST /auth/register/email` | Returns `profileCompleted=false` and tokens, then routes to the profile completion page |
| Complete profile | `/complete-profile` page -> `POST /auth/user/set-password` (Bearer) | Enter username, password and confirmation; the server writes email + username + password to OpenLDAP |
| Email code login | Login page "邮箱验证码登录" -> `POST /auth/login` | Registered users who have not completed their profile are also routed to the profile completion page |
| Account password login | Login page "账号密码登录" -> `POST /auth/login/password` | Account supports OpenLDAP username or email + password |
| Logout | Top-right "退出" on business pages -> `POST /auth/logout` | Server blacklists the token, clears local tokens and returns to the login page |

- `accounting-page` uses `clientId=invest-accounting`; `invest-admin-page` and `sms-page` share `clientId=invest-admin` (and the same local token storage, so login state is shared) and are isolated from the accounting app.
- Route guard: no token -> login page; token present but `profileCompleted=false` -> forced to `/complete-profile`; logged-in users cannot go back to the login page.
- After login, access/refresh tokens and the `profileCompleted` flag are stored locally; business requests carry `Authorization: Bearer` automatically and redirect to login on HTTP 401.

## Market Page (invest-admin-page)

- Route: `/market`, the "行情" tab in the bottom navigation of `invest-admin-page`; lists SSE + SZSE ETF funds (code, abbreviation, exchange, full name, category, tracked index, fund company, fund manager, trustee, listing date, SZSE current scale).
- API: `GET /market/etf-list` (`invest-macro`, default prefix `/invest/macro/api`); `refresh=true` forces refreshing the backend cache, which defaults to a 30-minute in-memory cache and falls back to the old cache when a refresh fails.
- Data sources: SSE fund list API `commonSoaQuery.do` (`sqlId=FUND_LIST`, `fundType=00`, merged across pages) plus the SZSE direct JSON API `api/report/ShowReport/data` (`CATALOGID=1945`, `TABKEY=tab1`, backing `https://www.szse.cn/market/product/list/etfList/index.html`). SZSE basic info is cached in Redis (`invest:etf:szse:basic`, TTL 1 day), falling back to an in-memory cache when Redis is unavailable and to stale data when the API fails.
- Four-category classification: SSE ETFs are classified by `subClass`, SZSE ETFs by fund abbreviation and tracked index code (excluding equity names such as "黄金股ETF" / "现金流ETF"); responses carry `category` / `categoryLabel` and `exchange` (`SSE` / `SZSE`); the API supports server-side filtering via `category` (`all/stock/bond/money/commodity`).
- The page supports local filtering by the four categories and keyword (code, abbreviation, index, fund company, exchange), with lazy loading.

## BSE ETF Monitoring (invest-macro)

- Verification result: the BSE official product catalog currently lists only stocks and bonds, with no ETF products; the CSRC announced in Oct 2026 to steadily launch a BSE 50 ETF.
- Scheduled check: `BseEtfMonitorService` checks the BSE product catalog and securities list daily at 09:00 Asia/Shanghai (configurable via `invest.bse.etf.monitor-cron`). When an ETF appears, it emails the administrator (`invest.bse.etf.admin-email` / `INVEST_ADMIN_EMAIL`, defaulting to the sender mailbox) and records a Redis dedupe key `invest:bse:etf:alerted:*` for 7 days to avoid repeated alerts.
- Operators can call `GET /market/bse-etf-check` (authenticated) to trigger a manual check and alert.

## Investment Ratio Page (invest-admin-page)

- Route: `/operation` (the "操作" tab in the bottom navigation), showing the current month's AI investment-ratio recommendation (bond / stock / money / commodity weights and the update time).
- API: `GET /invest-ratio/monthly` (`invest-macro`); the recommendation is persisted per "user + month" (table `INVEST_RATIO_MONTHLY`), so the same user gets the same content within one month; `refresh=true` forces regeneration and overwrites the current month's record.
- The monthly email job (on the 5th day of each month) shares the same AI generation logic with the monthly recommendation (`/invest-ratio/position-add-and-adjust`).

## SMS Forwarding Page (sms-page)

- Standalone frontend project, local dev port 6016, deployed at `/sms-page/` (`/invest/sms-page/` on GitHub Pages); the top navigation bar provides "Back to Admin" and "Logout" actions.
- Features: filter by sender number, paginated SMS list, unread badge on the bell icon, detail popup (automatically marks unread items as read), and SSE live subscription `GET /sys/sms/subscribe` (`new-sms` event refreshes the list and triggers a browser notification).
- All APIs call `invest-macro` `/sys/sms/*` and reuse the `invest-admin` auth client and token, so login state is shared with the investment admin page; the SSE token is passed via the `access_token` query parameter.

## Release Conventions

1. All pages share one version number `INVEST_VERSION` read from the root `version.txt`.
2. Code commits, version tags and npm publishing follow one workflow; see HELP.md.
3. npm publishing has two paths: pushing a `v*` tag (or manual dispatch) triggers `invest/.github/workflows/publish-npm.yml` (repository root) to publish all three packages automatically (requires the `NPM_TOKEN` Secret in the `invest` repository); alternatively run `npm login` and `npm publish` per module locally; see HELP.md.

## GitHub Pages Workflow Publishing

The workflow lives at the invest repository root `.github/workflows/publish-pages.yml`. It runs on `v*` tags or manual dispatch, installs dependencies, builds all three frontend modules, assembles the site and deploys it to GitHub Pages:

| Site Path | Source Module | Description |
|-----------|---------------|-------------|
| `/invest/` | Generated by the repository-root `.github/scripts/assemble-pages.mjs` | Navigation index for all apps |
| `/invest/accounting-page/` | `frontend/accounting-page` | Accounting frontend |
| `/invest/invest-admin-page/` | `frontend/invest-admin-page` | Investment admin frontend |
| `/invest/sms-page/` | `frontend/sms-page` | Standalone SMS forwarding frontend |

- `VITE_PUBLIC_BASE` injects the repository sub-path at build time so assets and Vue Router history mode work on GitHub Pages.
- A root `404.html` plus a restore script injected into each `index.html` supports deep links.
- Backend API prefixes are configured via repository Variables in the `invest` repository: `VITE_AUTH_API_BASE`, `VITE_ACCOUNTING_API_BASE`, `VITE_MACRO_API_BASE`. They currently point to the published HTTPS gateway `https://invest-accounting.app.workbuddy.host/invest/*/api`; when unset, local relative proxy paths are kept.
- That published domain is gated by a platform share code. Repository Variable `VITE_SHARECODE` in the `invest` repository (currently `YUQ7GXZGQL`) is injected at build time and the frontend appends `?sharecode=` to every API request automatically.
- The publishing platform overwrites the `Authorization` header, so the business token is also sent via the whitelisted `X-Auth-Token` header and mapped back to `Authorization` by the backend `BusinessTokenHeaderFilter`.

## Development Environment Dependency

Node.js 26.15.1 (IDE built-in Node version)

Made by 池老师 (池老师出品)
