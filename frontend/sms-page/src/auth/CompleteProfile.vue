<!-- @author 池老师：池老师出品 -->
<template>
  <div class="profile-page">
    <div class="profile-card">
      <div class="profile-title">完善资料</div>
      <div class="profile-subtitle">设置登录用户名与密码，邮箱、用户名、密码均写入 OpenLDAP 目录</div>

      <form @submit.prevent="onComplete">
      <van-field
        v-model="username"
        label="用户名"
        placeholder="3-32 位字母、数字、下划线、点或短横线"
        :disabled="loading"
        clearable
      />
      <van-field
        v-model="password"
        label="密码"
        type="password"
        placeholder="8-64 位密码"
        :disabled="loading"
        clearable
      />
      <van-field
        v-model="confirmPassword"
        label="确认密码"
        type="password"
        placeholder="请再次输入密码"
        :disabled="loading"
        clearable
      />

      <div style="padding: 16px">
        <van-button
          type="primary"
          block
          round
          :loading="loading"
          :disabled="!canSubmit"
          native-type="submit"
        >
          完成并进入系统
        </van-button>
      </div>

      </form>

      <div v-if="errorMsg" class="profile-error">{{ errorMsg }}</div>
      <div class="profile-actions">
        <van-button size="small" plain @click="onLogout">退出登录</van-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { completeProfile, logout, markProfileCompleted } from './index'

const router = useRouter()
const username = ref('')
const password = ref('')
const confirmPassword = ref('')
const loading = ref(false)
const errorMsg = ref('')

const canSubmit = computed(() =>
  Boolean(username.value.trim() && password.value && confirmPassword.value)
)

const onComplete = async () => {
  errorMsg.value = ''
  const name = username.value.trim()
  if (!/^[A-Za-z0-9_.-]{3,32}$/.test(name)) {
    errorMsg.value = '用户名需为 3-32 位字母、数字、下划线、点或短横线'
    showToast(errorMsg.value)
    return
  }
  if (password.value.length < 8 || password.value.length > 64) {
    errorMsg.value = '密码长度需为 8-64 位'
    showToast(errorMsg.value)
    return
  }
  if (password.value !== confirmPassword.value) {
    errorMsg.value = '两次输入的密码不一致'
    showToast(errorMsg.value)
    return
  }
  loading.value = true
  try {
    // 设置用户名与密码：服务端写入 OpenLDAP 目录
    const r = await completeProfile(name, password.value)
    if (r.code === 1) {
      markProfileCompleted()
      showToast('资料完善成功')
      router.replace('/')
    } else {
      errorMsg.value = r.msg
      showToast(r.msg)
    }
  } catch (_) {
    errorMsg.value = '提交失败，请检查认证服务'
    showToast(errorMsg.value)
  } finally {
    loading.value = false
  }
}

const onLogout = async () => {
  await logout()
  router.replace('/login')
}
</script>

<style scoped>
.profile-page {
  min-height: 100vh;
  background: linear-gradient(160deg, #eef2ff 0%, #f7f8fa 60%);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  box-sizing: border-box;
  text-align: left;
}
.profile-card {
  width: 100%;
  max-width: 420px;
  background: #fff;
  border-radius: 16px;
  padding: 28px 16px 20px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.06);
}
.profile-title {
  text-align: center;
  font-size: 22px;
  font-weight: 600;
  color: #1989fa;
}
.profile-subtitle {
  text-align: center;
  font-size: 13px;
  color: #969799;
  margin: 6px 0 20px;
}
.profile-error {
  color: #ee0a24;
  font-size: 13px;
  text-align: center;
  padding: 0 16px 8px;
}
.profile-actions {
  text-align: center;
  padding-bottom: 4px;
}
</style>
