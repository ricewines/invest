<template>
  <!-- 页面内容 -->
  <router-view/>

  <!-- 底部导航（Vant）：登录页不显示 -->
  <van-tabbar v-if="!isLoginPage" v-model="active" route fixed>
    <van-tabbar-item to="/operation" icon="orders-o">操作</van-tabbar-item>
    <van-tabbar-item to="/market" icon="chart-trending-o">行情</van-tabbar-item>
    <van-tabbar-item to="/sms-page" icon="comment-o">短信转发</van-tabbar-item>
    <van-tabbar-item to="/config" icon="setting-o">配置</van-tabbar-item>
  </van-tabbar>
</template>

<script setup lang="ts">
import {computed, ref} from 'vue'
import {Tabbar as VanTabbar, TabbarItem as VanTabbarItem} from 'vant'
import {RouterView, useRoute} from "vue-router";

const active = ref(0)
const route = useRoute()
// 登录页与完善资料页不显示底部导航
const isLoginPage = computed(() => route.path === '/login' || route.path === '/complete-profile')
</script>

<style>
</style>