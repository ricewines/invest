<template>
  <div class="config-page">
    <van-nav-bar title="系统配置" left-arrow fixed @click-left="onBack"/>

    <div style="padding: 60px 16px 16px">
      <!-- 短信转发已拆分为独立前端页面，此处提供跳转入口 -->
      <van-cell-group inset style="margin-bottom: 16px">
        <van-cell
            title="短信转发"
            label="独立页面 sms-page（短信列表 / 实时推送）"
            is-link
            @click="goSmsPage"
        />
      </van-cell-group>

      <van-cell-group inset>
        <van-field
            v-model="config.systemName"
            label="系统名称"
            placeholder="请输入"
        />
      </van-cell-group>

      <van-cell-group inset style="margin-top: 16px">
        <van-cell title="邮件订阅管理" :label="'投资比例推送邮件'"/>

        <van-field
            v-model="subscribeForm.email"
            label="邮箱"
            type="email"
            placeholder="请输入邮箱"
        />

        <div style="padding: 0 16px 12px">
          <van-button type="primary" block @click="subscribeEmail">
            订阅
          </van-button>
        </div>
      </van-cell-group>

      <van-cell-group inset style="margin-top: 16px" id="unsubscribe-section">
        <van-cell title="取消订阅" :label="'按邮箱取消邮件推送'"/>

        <van-field
            v-model="unsubscribeForm.email"
            label="邮箱"
            type="email"
            placeholder="请输入邮箱"
        />

        <van-field
            v-model="unsubscribeForm.token"
            label="令牌"
            placeholder="可选：填写取消订阅令牌"
        />

        <div style="padding: 0 16px 12px">
          <van-button plain block @click="unsubscribeEmail">
            取消订阅
          </van-button>
        </div>
      </van-cell-group>

      <div style="margin-top: 20px; display: flex; gap: 12px">
        <van-button type="primary" block @click="saveConfig">
          保存配置
        </van-button>
        <van-button block @click="resetConfig">
          重置
        </van-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import {onMounted, ref} from 'vue'
import {useRoute, useRouter} from 'vue-router'
import {
  Button as VanButton,
  NavBar as VanNavBar,
  CellGroup as VanCellGroup,
  Cell as VanCell,
  Field as VanField,
  showToast
} from 'vant'

/// 订阅接口前缀：本地走 Vite 代理，发布时由 VITE_MACRO_API_BASE 指向后端
const MACRO_API_BASE = import.meta.env.VITE_MACRO_API_BASE || '/invest/macro/api'

const router = useRouter()
const route = useRoute()
const onBack = () => router.back()

/// 跳转短信转发独立页面：按当前站点基路径自动定位同级 sms-page 目录
function goSmsPage() {
  // 本地 /invest-admin-page/ 或 Pages /invest/invest-admin-page/ 均替换为同级 sms-page/
  const target = import.meta.env.BASE_URL.replace(/invest-admin-page\/?$/, 'sms-page/')
  location.href = target
}

const config = ref({
  systemName: '投资系统',
})

const subscribeForm = ref({
  email: '',
})

const unsubscribeForm = ref({
  email: '',
  token: '',
})

onMounted(() => {
  const token = route.query.token
  if (typeof token === 'string' && token.trim()) {
    unsubscribeForm.value.token = token.trim()
  }
  unSubscribeTokenToEmail();


  if (typeof token === 'string' && token.trim()) {
    const el = document.getElementById('unsubscribe-section')
    el?.scrollIntoView({behavior: 'smooth', block: 'start'})
  }
})

const unSubscribeTokenToEmail = () => {
  if (!unsubscribeForm.value.token) {
    return Promise.resolve();
  }
  /// 退订链接使用可配置后端前缀
  const url = `${MACRO_API_BASE}/subscribe/un-subscribe-token-to-email?token=${unsubscribeForm.value.token}`
  const res = fetch(url, {
    method: 'GET'
  })
  return res.then(response => {
    if (!response.ok) {
      throw new Error('获取邮箱失败')
    }
    return response.text().then(data => {
      unsubscribeForm.value.email = data;
    })
  });
}

const saveConfig = () => {
  showToast('保存成功 ✅')
}

const resetConfig = () => {
  config.value = {
    systemName: '投资系统',
  }
  showToast('已重置')
}

const subscribeEmail = async () => {
  const email = subscribeForm.value.email.trim()
  if (!email) {
    showToast('请输入邮箱')
    return
  }

  try {
    const params = new URLSearchParams()
    params.append('email', email)

    /// 新增订阅使用可配置后端前缀
    const res = await fetch(`${MACRO_API_BASE}/subscribe/add`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8',
      },
      body: params.toString(),
    })

    const text = await res.text()
    if (!res.ok) {
      let e: Error = new Error(text || '订阅失败')
      throw e;
    }

    showToast(text || '订阅成功 ✅')
    subscribeForm.value.email = ''
  } catch (error: any) {
    console.error('订阅失败:', error)
    showToast(error?.message || '订阅失败')
  }
}

const unsubscribeEmail = async () => {
  if (!unsubscribeForm.value.email.trim()) {
    showToast('请输入邮箱')
    return
  }

  const token = unsubscribeForm.value.token.trim()
  if (!token) {
    showToast('请输入取消订阅令牌')
    return
  }

  try {
    const params = new URLSearchParams()
    params.append('token', token)

    /// 确认退订使用可配置后端前缀
    const res = await fetch(`${MACRO_API_BASE}/subscribe/unsubscribe/confirm`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8',
      },
      body: params.toString(),
    })

    const text = await res.text()
    if (!res.ok) {
      throw new Error(text || '取消订阅失败')
    }

    showToast(text || '已取消订阅')
    unsubscribeForm.value.token = ''
  } catch (error: any) {
    console.error('取消订阅失败:', error)
    showToast(error?.message || '取消订阅失败')
  }
}
</script>