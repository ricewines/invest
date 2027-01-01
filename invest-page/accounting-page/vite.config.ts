import {defineConfig} from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
    plugins: [vue()],
    /// 本地开发使用 /accounting-page；GitHub Pages 发布时由工作流注入 VITE_PUBLIC_BASE
    base: process.env.VITE_PUBLIC_BASE || "/accounting-page",
    server: {
        // 原 6013 与 invest-auth 服务端口冲突，改为 6015
        port: 6015,
        proxy: {
            "/invest/accounting/api": {
                target: "http://[::1]:6011",
            },
            // 统一认证中心：验证码登录/登出
            "/invest/auth/api": {
                target: "http://[::1]:6013",
            },
        }
    },
})
