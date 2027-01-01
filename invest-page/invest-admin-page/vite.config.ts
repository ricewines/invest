import {defineConfig} from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
    plugins: [vue()],
    /// 本地开发使用 /invest-admin-page；GitHub Pages 发布时由工作流注入 VITE_PUBLIC_BASE
    base: process.env.VITE_PUBLIC_BASE || '/invest-admin-page',
    server: {
        port: 6014,
        proxy: {
            "/invest/macro/api": {
                target: "http://[::1]:6012",
            },
            // 统一认证中心：验证码登录/登出
            "/invest/auth/api": {
                target: "http://[::1]:6013",
            },
        }
    },
})
