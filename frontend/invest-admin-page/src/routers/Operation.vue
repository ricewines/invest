<template>
  <div class="task-page">
    <van-nav-bar title="投资比例" left-arrow fixed right-text="退出" @click-left="onBack" @click-right="onLogout" />
    <div style="padding: 60px 16px 16px">
      <van-button
          type="primary"
          block
          size="large"
          @click="getInvestRatio"
          style="margin-bottom: 12px;background:#00b42a"
      >
        投资比例
      </van-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { logout } from '../auth'
import {
  NavBar as VanNavBar,
  Button as VanButton
} from 'vant'

const router = useRouter()
const onBack = () => router.back()

// 退出登录：服务端令牌加入黑名单并清除本地令牌，返回登录页
const onLogout = async () => {
  await logout()
  showToast('已退出登录')
  router.replace('/login')
}

/// 宏业务接口前缀：本地走 Vite 代理，发布时由 VITE_MACRO_API_BASE 指向后端
const BASE_URL = import.meta.env.VITE_MACRO_API_BASE || '/invest/macro/api'

const getInvestRatio = async () => {
  try {
    const res = await fetch(`${BASE_URL}/invest-ratio/position-add-and-adjust?type=ratio`, {
      method: 'GET',
      headers: {
        'Content-Type': 'application/json'
      }
    })

    const data = await res.json()
    console.log('接口返回：', data)
    showToast('查询成功')
  } catch (err) {
    console.error('接口请求失败：', err)
    showToast('请求失败')
  }
}
</script>