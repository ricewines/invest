# sms-page: Standalone SMS Forwarding Page

> @author 池老师 · Made by 池老师 (池老师出品)

## Overview

Standalone Vue 3 + TypeScript + Vite frontend split out from `invest-admin-page` for viewing SMS records pushed by the SMS hardware device or forwarded via the legacy channel.

- Local dev port: `6016`, base path `/sms-page`; self-hosted deployment path `/sms-page/`; GitHub Pages path `/invest/sms-page/`.
- Auth: reuses the `invest-admin` clientId and local token storage, sharing login state with `invest-admin-page`.
- Features: filter by sender number, paginated list, unread badge on the bell icon, detail popup (automatically marks unread items as read), SSE live subscription and browser notifications.

## APIs

All endpoints belong to `invest-macro` (local proxy prefix `/invest/macro/api`):

| Method | Path | Description |
|--------|------|-------------|
| GET | `/sys/sms/list` | Paginated SMS query (sender / pageNum / pageSize) |
| GET | `/sys/sms/unread-count` | Number of unread messages |
| POST | `/sys/sms/read?id=` | Mark as read |
| GET | `/sys/sms/subscribe?clientId=&access_token=` | SSE live subscription (`new-sms` event) |

## Build

```bash
npm install
npm run build
# GitHub Pages sub-path build example
MSYS_NO_PATHCONV=1 VITE_PUBLIC_BASE=/invest/sms-page/ npm run build
```

Made by 池老师 (池老师出品)
