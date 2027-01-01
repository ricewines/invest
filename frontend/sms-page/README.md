# sms-page：短信转发独立页面

> @author 池老师 · 池老师出品

## 业务说明

短信转发页面从 `invest-admin-page` 拆分出来的独立 Vue 3 + TypeScript + Vite 前端工程，用于实时查看硬件设备推送与旧版转发的短信记录。

- 本地开发端口：`6016`，基路径 `/sms-page`；自建服务器部署路径 `/sms-page/`；GitHub Pages 路径 `/invest/sms-page/`。
- 认证：复用 `invest-admin` 的 clientId 与本地令牌存储，与 `invest-admin-page` 共享登录状态，无需重复登录。
- 功能：按发送号码筛选、分页列表、未读数铃铛红点、短信详情弹窗（未读自动标记已读）、SSE 实时订阅与浏览器通知。

## 接口

后端均为 `invest-macro`（本地代理前缀 `/invest/macro/api`）：

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/sys/sms/list` | 短信分页查询（sender / pageNum / pageSize） |
| GET | `/sys/sms/unread-count` | 未读条数 |
| POST | `/sys/sms/read?id=` | 标记已读 |
| GET | `/sys/sms/subscribe?clientId=&access_token=` | SSE 实时订阅（`new-sms` 事件） |

## 构建

```bash
npm install
npm run build
# GitHub Pages 子路径构建示例
MSYS_NO_PATHCONV=1 VITE_PUBLIC_BASE=/invest/sms-page/ npm run build
```

池老师出品
