<!-- @author 池老师：池老师出品 -->
<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-title">投资管理后台</div>
      <div class="login-subtitle">统一认证 · 邮箱验证码 / 账号密码登录 / 邮箱注册</div>

      <form @submit.prevent="onSubmit">
      <van-tabs v-model:active="activeTab" animated>
        <van-tab title="邮箱验证码登录" name="EMAIL_CODE">
          <van-field
            v-model="email"
            label="邮箱"
            type="email"
            placeholder="请输入注册邮箱"
            :disabled="loading"
          />
          <van-field
            v-model="code"
            label="验证码"
            placeholder="请输入6位验证码"
            :disabled="loading"
            maxlength="6"
          >
            <template #button>
              <van-button
                size="small"
                type="primary"
                plain
                :disabled="counting || loading || !email"
                native-type="button"
                @click="onSendCode"
              >
                {{ counting ? `${countdown}s 后重发` : '发送验证码' }}
              </van-button>
            </template>
          </van-field>
        </van-tab>
        <van-tab title="账号密码登录" name="PASSWORD">
          <van-field
            v-model="account"
            label="账号"
            placeholder="LDAP 用户名或邮箱"
            :disabled="loading"
          />
          <van-field
            v-model="password"
            label="密码"
            type="password"
            placeholder="请输入密码"
            :disabled="loading"
            clearable
          />
        </van-tab>
        <van-tab title="邮箱注册" name="REGISTER">
          <van-field
            v-model="email"
            label="邮箱"
            type="email"
            placeholder="请输入待注册邮箱"
            :disabled="loading"
          />
          <van-field
            v-model="code"
            label="验证码"
            placeholder="请输入6位验证码"
            :disabled="loading"
            maxlength="6"
          >
            <template #button>
              <van-button
                size="small"
                type="primary"
                plain
                :disabled="counting || loading || !email"
                native-type="button"
                @click="onSendCode"
              >
                {{ counting ? `${countdown}s 后重发` : '发送验证码' }}
              </van-button>
            </template>
          </van-field>
          <div class="register-hint">注册后下一步需完善用户名与密码（写入 OpenLDAP）</div>
        </van-tab>
      </van-tabs>

      <div style="padding: 16px">
        <van-button
          type="primary"
          block
          round
          :loading="loading"
          :disabled="!canSubmit"
          native-type="submit"
        >
          {{ activeTab === 'REGISTER' ? '注册并继续' : '登录' }}
        </van-button>
      </div>

      </form>

      <div v-if="errorMsg" class="login-error">{{ errorMsg }}</div>
      <div class="login-tip">账号、邮箱、密码统一由 OpenLDAP 目录存储管理；开发环境邮箱验证码固定为 123456</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { loginByEmailCode, loginByPassword, registerByEmail, saveTokens, sendEmailCode } from './index'

const router = useRouter()
const activeTab = ref<'EMAIL_CODE' | 'PASSWORD' | 'REGISTER'>('EMAIL_CODE')
const email = ref('')
const code = ref('')
const account = ref('')
const password = ref('')
const loading = ref(false)
const errorMsg = ref('')
const countdown = ref(0)
let timer: ReturnType<typeof setInterval> | null = null

const canSubmit = computed(() =>
  activeTab.value === 'PASSWORD'
    ? Boolean(account.value.trim() && password.value)
    : Boolean(email.value.trim() && code.value.trim())
)

const startCountdown = () => {
  countdown.value = 60
  timer = setInterval(() => {
    countdown.value--
    if (countdown.value <= 0 && timer) {
      clearInterval(timer)
      timer = null
    }
  }, 1000)
}

const onSendCode = async () => {
  errorMsg.value = ''
  const target = email.value.trim()
  if (!target) {
    showToast('请先输入邮箱')
    return
  }
  try {
    // 邮箱验证码数据来自邮箱身份表（LDAP 用户需先绑定邮箱）
    const r = await sendEmailCode(target)
    if (r.code === 1) {
      showToast('验证码已发送')
      startCountdown()
    } else {
      errorMsg.value = r.msg
      showToast(r.msg)
    }
  } catch (_) {
    errorMsg.value = '发送失败，请检查认证服务'
    showToast(errorMsg.value)
  }
}

const onSubmit = async () => {
  errorMsg.value = ''
  loading.value = true
  try {
    // 注册走 /auth/register/email；邮箱验证码登录走 /auth/login；账号密码登录走 /auth/login/password
    const r = activeTab.value === 'REGISTER'
      ? await registerByEmail(email.value.trim(), code.value.trim())
      : activeTab.value === 'EMAIL_CODE'
        ? await loginByEmailCode(email.value.trim(), code.value.trim())
        : await loginByPassword(account.value.trim(), password.value)
    if (r.code === 1 && r.data) {
      saveTokens(r.data)
      if (activeTab.value === 'REGISTER' || r.data.profileCompleted === false) {
        // 邮箱注册或资料未完善：进入下一步完善用户名与密码
        showToast('请完善用户名与密码')
        router.replace('/complete-profile')
      } else {
        showToast('登录成功')
        router.replace('/')
      }
    } else {
      errorMsg.value = r.msg
      showToast(r.msg)
    }
  } catch (_) {
    errorMsg.value = activeTab.value === 'REGISTER' ? '注册失败，请检查认证服务' : '登录失败，请检查认证服务'
    showToast(errorMsg.value)
  } finally {
    loading.value = false
  }
}

onUnmounted(() => {
  if (timer) clearInterval(timer)
})
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  background: linear-gradient(160deg, #eef2ff 0%, #f7f8fa 60%);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  box-sizing: border-box;
  text-align: left;
}
.login-card {
  width: 100%;
  max-width: 420px;
  background: #fff;
  border-radius: 16px;
  padding: 28px 16px 20px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.06);
}
.login-title {
  text-align: center;
  font-size: 22px;
  font-weight: 600;
  color: #1989fa;
}
.login-subtitle {
  text-align: center;
  font-size: 13px;
  color: #969799;
  margin: 6px 0 20px;
}
.login-error {
  color: #ee0a24;
  font-size: 13px;
  text-align: center;
  padding: 0 16px 8px;
}
.login-tip {
  text-align: center;
  font-size: 12px;
  color: #c8c9cc;
  margin-top: 4px;
}
.register-hint {
  font-size: 12px;
  color: #969799;
  padding: 10px 16px 0;
}
</style>
