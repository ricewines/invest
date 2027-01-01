import { createApp } from 'vue'
import './style.css'
import App from './App.vue'

const app = createApp(App)

import Vant from 'vant'
import 'vant/lib/index.css'
import axios from 'axios'
import {installAuthInterceptors} from './auth'

app.use(Vant)

// 配置后端接口地址（本地走 Vite 代理；发布时由 VITE_ACCOUNTING_API_BASE 指向后端）
axios.defaults.baseURL = import.meta.env.VITE_ACCOUNTING_API_BASE || '/invest/accounting/api'
app.config.globalProperties.$axios = axios

// 安装鉴权拦截器：业务请求自动携带 token，401 跳登录
installAuthInterceptors()

import router from './router'
app.use(router)
app.mount('#app')
