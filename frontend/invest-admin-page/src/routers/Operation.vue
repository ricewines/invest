<template>
  <div class="task-page">
    <van-nav-bar title="投资比例" left-arrow fixed right-text="退出" @click-left="onBack" @click-right="onLogout" />
    <div style="padding: 60px 16px 16px">
      <!-- 月度推荐卡片：展示当月四大类资产配置比例 -->
      <div v-if="view" class="ratio-card">
        <!-- 卡片标题：所属月份 -->
        <div class="ratio-title">{{ view.month }} 投资比例推荐</div>
        <!-- 更新时间 -->
        <div class="ratio-time">更新时间：{{ view.updatedAt || '-' }}</div>
        <!-- 四大类比例逐项展示（债券/股票/货币/商品） -->
        <div v-for="item in ratioItems" :key="item.label" class="ratio-row">
          <!-- 资产类别名称 -->
          <span class="ratio-label">{{ item.label }}</span>
          <!-- 比例条：宽度按百分比渲染 -->
          <div class="ratio-bar">
            <div class="ratio-bar-inner" :style="{ width: item.percent + '%' }"></div>
          </div>
          <!-- 百分比数值 -->
          <span class="ratio-value">{{ item.percent.toFixed(2) }}%</span>
        </div>
        <!-- 操作按钮：强制重新生成本月推荐 -->
        <van-button size="small" plain type="primary" style="margin-top: 12px" :loading="loading"
                    @click="loadMonthly(true)">
          重新生成本月推荐
        </van-button>
      </div>

      <!-- 未加载时显示占位按钮 -->
      <van-button
          v-if="!view"
          type="primary"
          block
          size="large"
          :loading="loading"
          @click="loadMonthly(false)"
          style="margin-bottom: 12px;background:#00b42a"
      >
        查询本月投资比例推荐
      </van-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { NavBar as VanNavBar, Button as VanButton } from 'vant'
import { logout, authFetch, withShareCode, MACRO_API_BASE } from '../auth'

const router = useRouter()
const onBack = () => router.back()

// 退出登录：服务端令牌加入黑名单并清除本地令牌，返回登录页
const onLogout = async () => {
  await logout()
  showToast('已退出登录')
  router.replace('/login')
}

/// 月度投资比例推荐视图（与后端 InvestRatioMonthlyView 字段对应）
interface MonthlyView {
  /// 所属月份 yyyy-MM
  month: string
  /// 债券比例（0~1 小数）
  bondRatio: number
  /// 股票比例（0~1 小数）
  stockRatio: number
  /// 货币比例（0~1 小数）
  currencyRatio: number
  /// 商品比例（0~1 小数）
  commodityRatio: number
  /// 最近更新时间 yyyy-MM-dd HH:mm:ss
  updatedAt: string
}

/// 月度推荐视图（未加载时为空）
const view = ref<MonthlyView | null>(null)
/// 加载状态
const loading = ref(false)

/// 四大类比例展示项（债券/股票/货币/商品，按美林时钟顺序）
const ratioItems = computed(() => {
  if (!view.value) return []
  // 统一换算为百分比
  return [
    { label: '债券', percent: (view.value.bondRatio || 0) * 100 },
    { label: '股票', percent: (view.value.stockRatio || 0) * 100 },
    { label: '货币', percent: (view.value.currencyRatio || 0) * 100 },
    { label: '商品', percent: (view.value.commodityRatio || 0) * 100 }
  ]
})

/// 查询月度投资比例推荐；refresh=true 时强制重新生成并覆盖本月存储
const loadMonthly = async (refresh: boolean) => {
  loading.value = true
  try {
    // 走鉴权请求（自动携带 X-Auth-Token）并追加平台分享码
    const res = await authFetch(withShareCode(`${MACRO_API_BASE}/invest-ratio/monthly?refresh=${refresh}`), {
      method: 'GET',
      headers: { 'Content-Type': 'application/json' }
    })
    // 非 2xx 直接抛错提示
    if (!res.ok) {
      throw new Error(`HTTP error, status: ${res.status}`)
    }
    // 解析月度推荐视图
    const data = await res.json()
    view.value = data
    // 按操作类型提示
    showToast(refresh ? '已重新生成本月推荐' : '查询成功')
  } catch (err) {
    console.error('获取月度投资比例推荐失败：', err)
    showToast('获取投资比例推荐失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
/* 月度推荐卡片容器 */
.ratio-card {
  border: 1px solid #ebebeb;
  border-radius: 8px;
  padding: 16px;
  background: #fff;
}

/* 卡片标题 */
.ratio-title {
  font-size: 16px;
  font-weight: 600;
  margin-bottom: 4px;
}

/* 更新时间 */
.ratio-time {
  font-size: 12px;
  color: #969799;
  margin-bottom: 12px;
}

/* 比例行：名称 + 比例条 + 数值 */
.ratio-row {
  display: flex;
  align-items: center;
  margin-bottom: 8px;
}

/* 资产类别名称 */
.ratio-label {
  width: 42px;
  font-size: 13px;
  color: #323233;
}

/* 比例条外框 */
.ratio-bar {
  flex: 1;
  height: 10px;
  background: #f2f3f5;
  border-radius: 5px;
  overflow: hidden;
  margin: 0 8px;
}

/* 比例条内条 */
.ratio-bar-inner {
  height: 100%;
  background: #00b42a;
  border-radius: 5px;
}

/* 百分比数值 */
.ratio-value {
  width: 60px;
  text-align: right;
  font-size: 13px;
  color: #323233;
}
</style>
