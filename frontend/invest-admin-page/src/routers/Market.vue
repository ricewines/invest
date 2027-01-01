<!-- @author 池老师 -->
<template>
  <!-- 行情页：展示沪深两市 ETF 基金列表，支持关键字与四大类筛选 -->
  <div class="market-page">
    <!-- 顶部操作栏：搜索框 + 刷新按钮 -->
    <div class="header">
      <!-- 关键字搜索：匹配代码、简称、全称、指数、基金公司、基金经理 -->
      <van-search
          v-model="keyword"
          placeholder="搜索代码 / 简称 / 指数 / 基金公司"
          style="flex: 1"
      />
      <!-- 刷新按钮：强制后端重新拉取沪深两市 ETF 列表 -->
      <van-button type="primary" :loading="refreshing" @click="loadData(true)">刷新</van-button>
    </div>

    <!-- 类型筛选标签：四大类（股票 / 债券 / 货币 / 商品），按后端归类字段过滤 -->
    <div class="filter-bar">
      <van-tag
          v-for="item in categories"
          :key="item.value"
          :type="category === item.value ? 'primary' : 'default'"
          :plain="category !== item.value"
          size="medium"
          @click="onCategoryChange(item.value)"
      >
        {{ item.label }}
      </van-tag>
    </div>

    <!-- 统计信息：总数与当前筛选结果数 -->
    <div class="summary">
      共 {{ total }} 只 ETF，当前筛选 {{ filtered.length }} 只
    </div>

    <!-- ETF 列表：懒加载，每次追加 PAGE_SIZE 条 -->
    <van-list
        v-model:loading="loading"
        :finished="finished"
        finished-text="没有更多了"
        :immediate-check="false"
        @load="onLoad"
    >
      <!-- 单只 ETF 卡片 -->
      <div class="fund-card" v-for="item in visibleList" :key="item.fundCode">
        <!-- 第一行：基金代码 + 简称 + 类型 -->
        <div class="card-title">
          <span class="fund-code">{{ item.fundCode }}</span>
          <span class="fund-abbr">{{ item.fundAbbr || '-' }}</span>
          <van-tag type="success" plain>{{ exchangeLabel(item.exchange) }}</van-tag>
          <van-tag type="primary" plain>{{ item.categoryLabel || '其他' }}</van-tag>
        </div>
        <!-- 基金全称 -->
        <div class="fund-fullname">{{ item.secNameFull || '-' }}</div>
        <!-- 跟踪指数 -->
        <div class="row">
          <span class="label">跟踪指数：</span>
          <span>{{ item.indexName || '-' }} {{ item.indexCode ? `(${item.indexCode})` : '' }}</span>
        </div>
        <!-- 基金公司 -->
        <div class="row">
          <span class="label">基金公司：</span>
          <span>{{ item.companyName || '-' }}</span>
        </div>
        <!-- 基金经理 -->
        <div class="row">
          <span class="label">基金经理：</span>
          <span>{{ item.fundManager || '-' }}</span>
        </div>
        <!-- 托管人 -->
        <div class="row">
          <span class="label">托管人：</span>
          <span>{{ item.trusteeName || '-' }}</span>
        </div>
        <!-- 基金规模（深交所提供，单位万份） -->
        <div class="row" v-if="item.fundScale">
          <span class="label">当前规模：</span>
          <span>{{ item.fundScale }} 万份</span>
        </div>
        <!-- 上市日期 -->
        <div class="row">
          <span class="label">上市日期：</span>
          <span>{{ formatDate(item.listingDate) }}</span>
        </div>
      </div>
    </van-list>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  Button as VanButton,
  List as VanList,
  Search as VanSearch,
  Tag as VanTag,
  showToast
} from 'vant'
import { MACRO_API_BASE } from '../auth'

/// 沪深两市 ETF 基金字段（仅列出页面使用到的字段）
interface SseFund {
  fundCode?: string
  fundAbbr?: string
  secNameFull?: string
  fundType?: string
  subClass?: string
  indexName?: string
  indexCode?: string
  companyName?: string
  fundManager?: string
  trusteeName?: string
  listingDate?: string
  /// 四大类分类代码（服务端归类：stock/bond/money/commodity/other）
  category?: string
  /// 四大类分类中文标签（服务端归类：股票/债券/货币/商品/其他）
  categoryLabel?: string
  /// 交易所标识：SSE 上交所 / SZSE 深交所
  exchange?: string
  /// 基金规模（深交所当前规模/万份）
  fundScale?: string
}

/// 交易所中文标签
const exchangeLabel = (exchange?: string) => exchange === 'SZSE' ? '深交所' : exchange === 'SSE' ? '上交所' : '其他'

/// 每次上拉加载的条数
const PAGE_SIZE = 20

/// 全部 ETF 基金（后端缓存返回）
const allFunds = ref<SseFund[]>([])
/// 是否正在刷新
const refreshing = ref(false)
/// 搜索关键字
const keyword = ref('')
/// 当前类型筛选值
const category = ref('all')
/// van-list 加载状态
const loading = ref(false)
/// van-list 是否加载完成
const finished = ref(false)
/// 已渲染条数
const displayCount = ref(0)
/// 总数
const total = ref(0)

/// 类型筛选选项（四大类：债券、股票、货币、商品，与后端 EtfCategory 归类一致）
const categories = [
  { label: '全部', value: 'all' },
  { label: '股票', value: 'stock' },
  { label: '债券', value: 'bond' },
  { label: '货币', value: 'money' },
  { label: '商品', value: 'commodity' }
]

/// 过滤后的 ETF 列表（按关键字与后端分类字段本地筛选）
const filtered = computed<SseFund[]>(() => {
  // 关键字转小写并去空格
  const kw = keyword.value.trim().toLowerCase()
  return allFunds.value.filter((item) => {
    // 四大类匹配（all 表示不过滤；未归类基金归入其他不显示在四个大类中）
    const groupMatch = category.value === 'all'
        || (item.category || 'other') === category.value
    if (!groupMatch) return false
    // 无关键字直接通过
    if (!kw) return true
    // 关键字在代码/简称/全称/指数/基金公司/交易所中任意命中即保留
    const haystack = [
      item.fundCode, item.fundAbbr, item.secNameFull,
      item.indexName, item.indexCode, item.companyName, item.fundManager,
      exchangeLabel(item.exchange)
    ].filter(Boolean).join(' ').toLowerCase()
    return haystack.includes(kw)
  })
})

/// 当前已渲染的 ETF 列表
const visibleList = computed<SseFund[]>(() => filtered.value.slice(0, displayCount.value))

/// 上市日期格式化：20091215 -> 2009-12-15
const formatDate = (raw?: string) => {
  if (!raw || raw.length !== 8) return raw || '-'
  return `${raw.slice(0, 4)}-${raw.slice(4, 6)}-${raw.slice(6, 8)}`
}

/// 重置列表并加载首批数据
const resetList = () => {
  displayCount.value = 0
  finished.value = false
  loading.value = false
  onLoad()
}

/// van-list 上拉加载：从筛选结果中追加下一批
const onLoad = () => {
  loading.value = true
  // 截取下一批数据并累计已渲染条数
  const next = filtered.value.slice(displayCount.value, displayCount.value + PAGE_SIZE)
  displayCount.value += next.length
  // 已渲染完则标记加载结束
  finished.value = displayCount.value >= filtered.value.length
  loading.value = false
}

/// 切换类型筛选后重置列表
const onCategoryChange = (value: string) => {
  category.value = value
  resetList()
}

/// 加载上交所 ETF 列表；refresh=true 强制后端刷新缓存
const loadData = async (refresh = false) => {
  if (refresh) {
    refreshing.value = true
  }
  try {
    const res = await fetch(`${MACRO_API_BASE}/market/etf-list?refresh=${refresh}`)
    if (!res.ok) {
      throw new Error(`HTTP error, status: ${res.status}`)
    }
    const data: SseFund[] = await res.json()
    allFunds.value = Array.isArray(data) ? data : []
    total.value = allFunds.value.length
    resetList()
    if (refresh) {
      showToast(`已更新 ${total.value} 只 ETF`)
    }
  } catch (err) {
    console.error('获取上交所 ETF 列表失败：', err)
    showToast('获取行情数据失败')
  } finally {
    refreshing.value = false
  }
}

// 搜索关键字变化时重置列表到第一批
watch(keyword, () => resetList())

// 页面初始化：先加载缓存数据
onMounted(() => loadData(false))
</script>

<style scoped>
.market-page {
  padding-bottom: 60px;
}

.header {
  display: flex;
  align-items: center;
  padding: 8px 12px 0;
  gap: 8px;
}

.filter-bar {
  display: flex;
  gap: 8px;
  padding: 8px 16px;
  flex-wrap: wrap;
}

.summary {
  padding: 0 16px 8px;
  font-size: 13px;
  color: #666;
}

.fund-card {
  margin: 8px 12px;
  padding: 12px;
  border-radius: 8px;
  background: #fff;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.fund-code {
  font-size: 16px;
  font-weight: 600;
  color: #1989fa;
}

.fund-abbr {
  font-size: 15px;
  font-weight: 500;
}

.fund-fullname {
  font-size: 13px;
  color: #333;
  margin-bottom: 6px;
}

.row {
  font-size: 13px;
  line-height: 22px;
  color: #333;
  display: flex;
}

.label {
  color: #999;
  flex-shrink: 0;
}
</style>
