<template>
  <van-sticky>
    <van-nav-bar title="资产负债表" right-text="退出" @click-right="onLogout"/>
  </van-sticky>
    <van-field
        v-model="startDate"
        label="开始日期"
        type="date"
        value-format="YYYY-MM-DD"
    />
    <van-field
        v-model="endDate"
        label="结束日期"
        type="date"
        value-format="YYYY-MM-DD"
    />

    <van-button
        type="primary"
        block
        @click="loadData">查询报表
    </van-button>

    <van-index-bar :index-list="indexList" :sticky-offset-top="stickyOffsetTop">
      <van-index-anchor index="资产">资产</van-index-anchor>
        <van-cell
            v-for="item in assets"
            :key="item.code"
            :title="item.name"
            :value="item.balance"
        />

      <van-index-anchor index="负债">负债</van-index-anchor>
        <van-cell
            v-for="item in liabilities"
            :key="item.code"
            :title="item.name"
            :value="item.balance"
        />

      <van-index-anchor index="权益">权益</van-index-anchor>
        <van-cell
            v-for="item in equity"
            :key="item.code"
            :title="item.name"
            :value="item.balance"
        />
    </van-index-bar>
</template>

<script lang="ts" setup>
import {onMounted, ref} from 'vue'
import {useRouter} from 'vue-router'
import {showToast} from 'vant'
import axios from 'axios'
import {logout} from '../auth'

const router = useRouter()

// 退出登录：服务端令牌加入黑名单并清除本地令牌，返回登录页
const onLogout = async () => {
  await logout()
  showToast('已退出登录')
  router.replace('/login')
}

// 自动获取：本月首日
const getMonthFirstDay = () => {
  // 传入 Date，返回【当前系统时区】的 toISOString 格式日期（YYYY-MM-DD）
  let now =new Date()
  let date =new Date(now.getFullYear(), now.getMonth() ,1)
  return  new Date(date.getTime() - date.getTimezoneOffset() * 60000)
      .toISOString().split('T')[0];
}

// 自动获取：今日
const getToday = () => {
  return new Date().toISOString().slice(0, 10)
}

// 默认值：本月首日 — 今日
const startDate = ref(getMonthFirstDay())
const endDate = ref(getToday())

const assets = ref<Array<{ code: string; name: string; balance: number }>>([])
const liabilities = ref<Array<{ code: string; name: string; balance: number }>>([])
const equity = ref<Array<{ code: string; name: string; balance: number }>>([])
const indexList = ['资产', '负债', '权益']
const stickyOffsetTop = Number.parseFloat(
  getComputedStyle(document.documentElement).getPropertyValue('--van-tabbar-height')
) || 0

const loadData = () => {
  axios.get('/balance-sheet', {
    params: {startDate: startDate.value, endDate: endDate.value}
  }).then(res => {
    assets.value = res.data.assets
    liabilities.value = res.data.liabilities
    equity.value = res.data.equity
  })
}

// 进入页面自动加载一次
onMounted(() => {
  loadData()
})
</script>


<style scoped>
</style>