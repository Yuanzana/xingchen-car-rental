<template>
  <div class="console">
    <aside class="sidebar">
      <router-link to="/" class="side-brand" @click.prevent="goHome">
        <span class="brand-mark">星</span>
        <span>
          <b>星辰租车</b>
          <i>{{ roleLabel }}</i>
        </span>
      </router-link>
      <nav class="side-nav">
        <router-link v-for="item in menus" :key="item.path" :to="item.path"
                     :class="['side-link', { active: isActive(item.path) }]">
          <span class="dot"></span>
          {{ item.label }}
        </router-link>
      </nav>
      <div class="side-foot">
        <div class="side-user">{{ user.nickname || user.username }}</div>
        <div class="side-role">{{ roleLabel }} · 已登录</div>
        <el-button size="small" plain style="width: 100%; margin-top: 10px" @click="logout">退出登录</el-button>
      </div>
    </aside>

    <div class="console-main">
      <header class="topbar">
        <div class="topbar-left">
          <button class="menu-btn" aria-label="打开菜单" @click="drawer = true">
            <span></span><span></span><span></span>
          </button>
          <div class="crumb">
            <span>{{ roleLabel }}</span>
            <b>{{ currentTitle }}</b>
          </div>
        </div>
        <div class="topbar-right">
          <span class="hello">你好，{{ user.nickname || user.username }}</span>
          <span class="avatar">{{ (user.nickname || user.username || 'U').slice(0, 1) }}</span>
        </div>
      </header>
      <main class="console-body">
        <router-view />
      </main>
    </div>

    <el-drawer v-model="drawer" direction="ltr" size="76%" :with-header="false">
      <div class="drawer-head">
        <span class="side-brand">
          <span class="brand-mark">星</span>
          <span><b>星辰租车</b><i>{{ roleLabel }}</i></span>
        </span>
      </div>
      <nav class="side-nav">
        <router-link v-for="item in menus" :key="item.path" :to="item.path"
                     :class="['side-link', { active: isActive(item.path) }]"
                     @click="drawer = false">
          <span class="dot"></span>
          {{ item.label }}
        </router-link>
      </nav>
      <div class="side-foot">
        <el-button size="small" plain style="width: 100%" @click="logout">退出登录</el-button>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { clearToken, clearUser, getUser, roleHome } from '../api'

const route = useRoute()
const router = useRouter()
const user = computed(() => getUser() || {})
const drawer = ref(false)

const roleLabel = computed(() => (user.value.role === 'ADMIN' ? '平台管理' : '商家中心'))

const MERCHANT_MENUS = [
  { path: '/merchant', label: '工作台' },
  { path: '/merchant/cars', label: '车辆管理' },
  { path: '/merchant/orders', label: '订单核销' },
  { path: '/merchant/appointments', label: '预约处理' }
]
const ADMIN_MENUS = [
  { path: '/admin', label: '数据看板' },
  { path: '/admin/audits', label: '审核中心' },
  { path: '/admin/users', label: '用户管理' },
  { path: '/admin/orders', label: '订单监管' },
  { path: '/admin/kb', label: '知识库' }
]
const menus = computed(() => (user.value.role === 'ADMIN' ? ADMIN_MENUS : MERCHANT_MENUS))

const currentTitle = computed(() => {
  const hit = menus.value
    .filter((m) => isActive(m.path))
    .sort((a, b) => b.path.length - a.path.length)[0]
  return hit?.label || '控制台'
})

function isActive(path) {
  if (path === '/merchant' || path === '/admin') return route.path === path
  return route.path === path || route.path.startsWith(path + '/')
}

function goHome() {
  router.push(roleHome(user.value.role))
}

function logout() {
  clearToken()
  clearUser()
  router.push('/login')
}
</script>

<style scoped>
.console {
  min-height: 100vh;
  background: var(--bg-soft);
}
.sidebar {
  position: fixed;
  top: 0;
  left: 0;
  bottom: 0;
  width: 232px;
  background: var(--dark);
  color: #fff;
  display: flex;
  flex-direction: column;
  z-index: 20;
}
.side-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 20px 20px 18px;
  color: #fff;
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
  flex-shrink: 0;
}
.side-brand b {
  display: block;
  font-size: 16px;
  letter-spacing: 1px;
}
.side-brand i {
  display: block;
  margin-top: 3px;
  color: rgba(255, 255, 255, 0.45);
  font-size: 11px;
  font-style: normal;
  letter-spacing: 0.5px;
}
.side-nav {
  flex: 1;
  padding: 12px 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.side-link {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  height: 44px;
  padding: 0 14px;
  border-radius: 6px;
  color: rgba(255, 255, 255, 0.68);
  font-size: 14px;
  transition: background 0.2s, color 0.2s;
}
.side-link:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #fff;
}
.side-link.active {
  background: rgba(255, 199, 93, 0.12);
  color: var(--brand-strong);
  font-weight: 600;
}
.side-link .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.25);
}
.side-link.active .dot {
  background: var(--brand-strong);
  box-shadow: 0 0 0 4px rgba(250, 190, 0, 0.15);
}
.side-foot {
  padding: 16px 18px 20px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}
.side-user {
  font-size: 14px;
  font-weight: 600;
}
.side-role {
  margin-top: 4px;
  color: rgba(255, 255, 255, 0.4);
  font-size: 11px;
}
.console-main {
  margin-left: 232px;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}
.topbar {
  position: sticky;
  top: 0;
  z-index: 10;
  height: 64px;
  background: #fff;
  border-bottom: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 26px;
}
.topbar-left {
  display: flex;
  align-items: center;
  gap: 14px;
}
.crumb {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--muted);
  font-size: 13px;
}
.crumb span {
  color: var(--muted-2);
}
.crumb b {
  color: var(--ink);
  font-size: 16px;
  font-weight: 600;
}
.topbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}
.hello {
  color: var(--muted);
  font-size: 13px;
}
.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: var(--brand);
  color: var(--ink);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 700;
}
.menu-btn {
  display: none;
  width: 34px;
  height: 34px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: transparent;
  padding: 8px 7px;
  flex-direction: column;
  justify-content: space-between;
  cursor: pointer;
}
.menu-btn span {
  display: block;
  height: 2px;
  border-radius: 2px;
  background: var(--ink);
}
.console-body {
  flex: 1;
  padding: 24px 26px 40px;
  max-width: 1500px;
  width: 100%;
}
.drawer-head {
  padding-bottom: 12px;
  border-bottom: 1px solid var(--line);
  margin-bottom: 12px;
}
.drawer-head .side-brand {
  padding: 0;
  color: var(--ink);
}
.drawer-head i {
  color: var(--muted);
}

@media (max-width: 992px) {
  .sidebar {
    display: none;
  }
  .console-main {
    margin-left: 0;
  }
  .menu-btn {
    display: flex;
  }
  .hello {
    display: none;
  }
  .console-body {
    padding: 18px 16px 32px;
  }
  .topbar {
    padding: 0 16px;
  }
}
</style>
