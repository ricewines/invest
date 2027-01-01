import {createRouter, createWebHistory} from 'vue-router'
import Operation from './Operation.vue'
import Config from './Config.vue'
import SmsPage from "./SmsPage.vue";
import Market from "./Market.vue";
import Login from '../auth/Login.vue'
import CompleteProfile from '../auth/CompleteProfile.vue'
import {getToken, isProfileCompleted} from '../auth'

const routes = [
    {path: '/', redirect: '/operation'},
    {path: '/login', component: Login, meta: {public: true}},
    {path: '/complete-profile', component: CompleteProfile},
    {path: '/operation', component: Operation},
    {path: '/market', component: Market},
    {path: '/config', component: Config},
    {path: '/sms-page', component: SmsPage},
]

const routers = createRouter({
    /// 路由基路径与 Vite base 保持一致，自动适配本地与 GitHub Pages 子路径
    history: createWebHistory(import.meta.env.BASE_URL),
    routes
})

// 路由守卫：未登录跳转登录页；已登录但资料未完善强制进入完善资料页；已登录不允许回退到登录页
routers.beforeEach((to, from, next) => {
    const token = getToken()
    if (!token) {
        if (to.meta.public) {
            next()
        } else {
            next({path: '/login', query: {redirect: to.fullPath}})
        }
        return
    }
    // 邮箱注册或资料未完善：统一引导到完善资料页
    if (!isProfileCompleted() && to.path !== '/complete-profile') {
        next('/complete-profile')
        return
    }
    if (to.meta.public && to.path === '/login') {
        next('/')
        return
    }
    next()
})

export default routers
