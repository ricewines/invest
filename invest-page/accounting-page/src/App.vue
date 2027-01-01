<script setup lang="ts">
import {computed, ref} from 'vue'
import {Tabbar as VanTabbar, TabbarItem as VanTabbarItem} from 'vant'
import {RouterView, useRoute} from "vue-router";

const active = ref(0)
const route = useRoute()
// 登录页与完善资料页不显示底部导航
const isLoginPage = computed(() => route.path === '/login' || route.path === '/complete-profile')
</script>

<template>
    <router-view />

    <div v-if="!isLoginPage">
        <van-tabbar v-model="active" route placeholder>
            <van-tabbar-item icon="balance" to="/balance-sheet">资产负债表</van-tabbar-item>
            <van-tabbar-item icon="orders" to="/voucher">凭证记账</van-tabbar-item>
        </van-tabbar>
    </div>
</template>

<style>
</style>