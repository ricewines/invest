<!-- @author 池老师：池老师出品 -->
<template>
  <!-- 页面内容 -->
  <router-view/>

  <!-- 顶部导航栏：登录页与完善资料页不显示 -->
  <van-nav-bar
      v-if="!isLoginPage"
      title="短信转发"
      left-text="投资管理"
      left-arrow
      right-text="退出"
      @click-left="goAdmin"
      @click-right="onLogout"
      fixed
      placeholder
  />
</template>

<script setup lang="ts">
import {computed} from 'vue'
import {NavBar as VanNavBar, showToast} from 'vant'
import {RouterView, useRoute, useRouter} from 'vue-router'
import {logout} from './auth'

// 路由实例与当前路由
const router = useRouter()
const route = useRoute()
// 登录页与完善资料页不显示顶部导航
const isLoginPage = computed(() => route.path === '/login' || route.path === '/complete-profile')

/// 返回投资管理后台页面（同域部署时按同级路径跳转）
function goAdmin() {
  location.href = '/invest-admin-page/'
}

/// 退出登录：服务端令牌入黑名单并跳登录页
async function onLogout() {
  await logout()
  showToast('已退出登录')
  await router.push('/login')
}
</script>

<style>
body {
  margin: 0;
}
</style>
