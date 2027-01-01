// @author 池老师
// 池老师出品：短信转发独立页面 Vite 配置
import {defineConfig} from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
    plugins: [vue()],
    /// 本地开发使用 /sms-page；GitHub Pages 发布时由工作流注入 VITE_PUBLIC_BASE
    base: process.env.VITE_PUBLIC_BASE || '/sms-page',
    server: {
        port: 6016,
        proxy: {
            // 短信转发业务接口（invest-macro）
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
