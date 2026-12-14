<template>
  <div class="login-page">
    <div class="card">
      <div class="brand">
        <p class="sub">三 国 杀 · 账 号</p>
        <p class="desc">登录后才能进入斗地主（欢乐豆对局）</p>
      </div>

      <el-radio-group v-model="mode" class="tabs" size="large">
        <el-radio-button value="LOGIN">登录</el-radio-button>
        <el-radio-button value="REGISTER">注册</el-radio-button>
      </el-radio-group>

      <el-input v-model="username" placeholder="用户名（3-20 位中文 / 字母 / 数字）" size="large" class="input" />
      <el-input
        v-if="mode === 'REGISTER'"
        v-model="nickname"
        placeholder="昵称（可省略，默认同用户名）"
        maxlength="12"
        size="large"
        class="input"
      />
      <el-input
        v-model="password"
        type="password"
        show-password
        placeholder="密码（至少 6 位）"
        size="large"
        class="input"
        @keyup.enter="submit"
      />

      <el-button type="primary" size="large" class="block" :loading="busy" @click="submit">
        {{ mode === 'LOGIN' ? '登录' : '注册并登录' }}
      </el-button>

      <p class="tip">注册即送 10000 欢乐豆；每局底注 1000，叫分即倍数。</p>

      <div class="foot">
        <el-button link type="primary" @click="goLobby">返回大厅</el-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login, register } from '../api/auth'
import { saveAuth } from '../utils/auth'

const route = useRoute()
const router = useRouter()

const mode = ref('LOGIN')
const username = ref('')
const nickname = ref('')
const password = ref('')
const busy = ref(false)

function goLobby() {
  router.push('/')
}

async function submit() {
  const name = (username.value || '').trim()
  if (!name) return ElMessage.warning('请输入用户名')
  if (!password.value || password.value.length < 6) return ElMessage.warning('密码至少 6 位')
  busy.value = true
  try {
    const res = mode.value === 'LOGIN'
      ? await login({ username: name, password: password.value })
      : await register({ username: name, password: password.value, nickname: nickname.value })
    const data = res.data.data
    saveAuth(data.token, data.user)
    ElMessage.success(mode.value === 'LOGIN' ? '登录成功' : '注册成功，已赠送 10000 欢乐豆')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.replace(redirect)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    busy.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #ffffff;
  padding: 24px 16px;
}

.card {
  width: 100%;
  max-width: 420px;
  padding: 26px 24px 20px;
  border-radius: 16px;
  border: 1px solid #e6e6e6;
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.08);
}

.brand { text-align: center; margin-bottom: 18px; }
.sub { margin: 0; font-size: 19px; font-weight: 700; letter-spacing: 4px; color: #1a1a1a; }
.desc { margin: 6px 0 0; font-size: 12px; color: #666; }

.tabs { width: 100%; margin-bottom: 14px; }
.tabs :deep(.el-radio-button) { flex: 1; }
.tabs :deep(.el-radio-button__inner) { width: 100%; }

.input { margin-bottom: 12px; }
.block { width: 100%; margin-top: 4px; }
.tip { margin: 14px 0 0; font-size: 12px; color: #8a8a8a; line-height: 1.7; }
.foot { margin-top: 10px; text-align: center; }
</style>