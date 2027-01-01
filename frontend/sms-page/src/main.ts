// @author 池老师
// 池老师出品：短信转发独立页面入口
import { createApp } from 'vue'
import './style.css'
import App from './App.vue'

import Vant from 'vant'
import 'vant/lib/index.css'
import routers from './routers'
import {installAuthFetch} from './auth'

// 全局包装 fetch，使现有页面的 fetch 调用自动携带 token、401 自动跳登录
installAuthFetch()

const app = createApp(App)
app.use(Vant)
app.use(routers)
app.mount('#app')
