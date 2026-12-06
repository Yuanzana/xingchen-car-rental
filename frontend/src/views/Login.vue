<template>
  <div class="login-page">
    <div class="login-visual" :style="{ backgroundImage: `url(${LOGIN_IMAGE})` }">
      <div class="visual-shade"></div>
      <router-link to="/" class="visual-brand">
        <span class="brand-mark">星</span>
        <span>星辰租车</span>
      </router-link>
      <div class="visual-copy fade-up">
        <div class="eyebrow">自由出发 · 自在星辰</div>
        <h1>好车随行<br />说走就走</h1>
        <p>100+ 车型 · 信用免押 · 异地还车 · 7×24 小时道路救援</p>
        <div class="visual-points">
          <span>上海全城送车</span>
          <span>免费取消</span>
          <span>不限里程</span>
        </div>
      </div>
      <div class="visual-foot">© 2026 星辰租车 · AI 智能汽车租赁系统</div>
    </div>

    <div class="login-panel">
      <div class="login-box fade-up delay-1">
        <div class="login-head">
          <h2>欢迎回来</h2>
          <p>登录后即可找车、下单、管理订单与咨询 AI 助手</p>
        </div>

        <el-alert v-if="expired" class="login-expired" type="info" :closable="false" show-icon
                  title="登录状态已失效，请重新登录"
                  description="账号被禁用、密码被重置或角色变更（例如车商资质审核通过）都会让之前的登录立即失效。" />

        <el-tabs v-model="tab" class="login-tabs">
          <el-tab-pane label="登录" name="login">
            <el-form :model="form" label-position="top" @submit.prevent="doLogin">
              <el-form-item label="用户名">
                <el-input v-model="form.username" size="large" placeholder="请输入用户名" />
              </el-form-item>
              <el-form-item label="密码">
                <el-input v-model="form.password" type="password" show-password size="large"
                          placeholder="请输入密码" @keyup.enter="doLogin" />
              </el-form-item>
              <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="doLogin">
                登录
              </el-button>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="注册" name="register">
            <el-form :model="reg" label-position="top">
              <el-form-item label="用户名（4-20 位）">
                <el-input v-model="reg.username" size="large" placeholder="设置登录用户名" />
              </el-form-item>
              <el-form-item label="密码（至少 6 位）">
                <el-input v-model="reg.password" type="password" show-password size="large" placeholder="设置密码" />
              </el-form-item>
              <el-form-item label="昵称">
                <el-input v-model="reg.nickname" size="large" placeholder="选填" />
              </el-form-item>
              <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="doRegister">
                注册并登录
              </el-button>
            </el-form>
          </el-tab-pane>
        </el-tabs>

        <div class="demo-block">
          <div class="demo-title">演示账号（密码均为 123456）</div>
          <div class="demo-tags">
            <button @click="fill('user')">租客 user</button>
            <button @click="fill('merchant')">车商 merchant</button>
            <button @click="fill('admin')">管理员 admin</button>
          </div>
        </div>

        <router-link to="/" class="back-home">← 返回首页</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api, roleHome, setToken, setUser } from '../api'
import { LOGIN_IMAGE } from '../utils/images'

const router = useRouter()
const route = useRoute()
// 因登录态失效被跳转过来时（见 api.js redirectToLogin）说明原因
const expired = ref(route.query.expired === '1')
const tab = ref('login')
const loading = ref(false)
const form = reactive({ username: 'user', password: '123456' })
const reg = reactive({ username: '', password: '', nickname: '' })

function fill(username) {
  form.username = username
  form.password = '123456'
  tab.value = 'login'
}

async function afterLogin(data) {
  setToken(data.token)
  setUser({
    userId: data.userId,
    username: data.username,
    nickname: data.nickname,
    role: data.role
  })
}

async function doLogin() {
  loading.value = true
  try {
    const data = await api('/api/auth/login', { method: 'POST', body: form })
    await afterLogin(data)
    ElMessage.success(`欢迎，${data.nickname || data.username}`)
    router.push(roleHome(data.role))
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function doRegister() {
  loading.value = true
  try {
    const data = await api('/api/auth/register', { method: 'POST', body: reg })
    await afterLogin(data)
    ElMessage.success('注册成功')
    router.push(roleHome(data.role))
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  background: #fff;
}
.login-visual {
  position: relative;
  background-size: cover;
  background-position: center;
  color: #fff;
  padding: 36px 46px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.visual-shade {
  position: absolute;
  inset: 0;
  background: linear-gradient(180deg, rgba(18, 28, 39, 0.7) 0%, rgba(18, 28, 39, 0.28) 45%, rgba(18, 28, 39, 0.78) 100%);
}
.visual-brand {
  position: relative;
  z-index: 1;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 1px;
  width: fit-content;
}
.brand-mark {
  width: 32px;
  height: 32px;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--brand);
  color: var(--ink);
  font-size: 17px;
  font-weight: 700;
}
.visual-copy {
  position: relative;
  z-index: 1;
  margin-top: auto;
  margin-bottom: auto;
  max-width: 520px;
}
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--brand-strong);
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 3px;
}
.eyebrow::before {
  content: '';
  width: 24px;
  height: 2px;
  background: var(--brand-strong);
}
.visual-copy h1 {
  margin-top: 18px;
  font-size: 52px;
  font-weight: 500;
  line-height: 1.18;
  letter-spacing: 3px;
}
.visual-copy p {
  margin-top: 18px;
  color: rgba(255, 255, 255, 0.78);
  font-size: 14px;
  letter-spacing: 0.5px;
}
.visual-points {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 24px;
}
.visual-points span {
  padding: 6px 12px;
  border: 1px solid rgba(255, 255, 255, 0.24);
  border-radius: 100px;
  color: rgba(255, 255, 255, 0.86);
  font-size: 12px;
}
.visual-foot {
  position: relative;
  z-index: 1;
  color: rgba(255, 255, 255, 0.45);
  font-size: 11px;
}
.login-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px;
  background: #fff;
}
.login-box {
  width: 100%;
  max-width: 400px;
}
.login-head h2 {
  font-size: 30px;
  font-weight: 500;
  letter-spacing: 1px;
}
.login-head p {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
}
.login-expired {
  margin-top: 18px;
}
.login-tabs {
  margin-top: 22px;
}
.login-tabs :deep(.el-tabs__header) {
  margin-bottom: 20px;
}
.login-tabs :deep(.el-tabs__item) {
  font-size: 15px;
  height: 42px;
}
.demo-block {
  margin-top: 24px;
  padding: 14px 16px;
  border-radius: 8px;
  background: var(--bg-soft);
  border: 1px solid var(--line);
}
.demo-title {
  color: var(--muted);
  font-size: 12px;
  margin-bottom: 10px;
}
.demo-tags {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.demo-tags button {
  padding: 5px 10px;
  border: 1px solid var(--line);
  border-radius: 4px;
  background: #fff;
  color: var(--text);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.demo-tags button:hover {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-deep);
}
.back-home {
  display: inline-block;
  margin-top: 22px;
  color: var(--muted);
  font-size: 13px;
}
.back-home:hover {
  color: var(--ink);
}

@media (max-width: 992px) {
  .login-page {
    grid-template-columns: 1fr;
  }
  .login-visual {
    display: none;
  }
  .login-panel {
    min-height: 100vh;
    padding: 28px 20px;
  }
}

@media (max-width: 480px) {
  .login-head h2 {
    font-size: 26px;
  }
}
</style>
