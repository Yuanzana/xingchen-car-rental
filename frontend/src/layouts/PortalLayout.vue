<template>
  <div class="portal">
    <header :class="['portal-header', { overlay: isHome && !scrolled, solid: !isHome || scrolled }]">
      <div class="page-shell header-inner">
        <router-link to="/" class="brand">
          <span class="brand-mark">星</span>
          <span class="brand-text">星辰租车</span>
        </router-link>

        <nav class="nav">
          <router-link v-for="item in navs" :key="item.path" :to="item.path"
                       :class="['nav-link', { active: isActive(item.path) }]">
            {{ item.label }}
          </router-link>
        </nav>

        <div class="actions">
          <span class="city">上海</span>
          <el-dropdown v-if="user" @command="onCommand">
            <span class="user-chip">
              <span class="avatar">{{ (user.nickname || user.username || 'U').slice(0, 1) }}</span>
              <span class="user-name">{{ user.nickname || user.username }}</span>
              <span class="caret">▾</span>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="/orders">我的订单</el-dropdown-item>
                <el-dropdown-item command="/wallet">我的钱包</el-dropdown-item>
                <el-dropdown-item v-if="user.role === 'CUSTOMER'" command="/merchant-apply">车商入驻</el-dropdown-item>
                <el-dropdown-item command="/chat">AI 助手</el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <router-link v-else to="/login" class="login-link">登录 / 注册</router-link>
          <span class="phone">400-000-2026</span>
          <button class="menu-btn" aria-label="打开菜单" @click="mobileOpen = true">
            <span></span><span></span><span></span>
          </button>
        </div>
      </div>
    </header>

    <main :class="['portal-main', { home: isHome }]">
      <router-view />
    </main>

    <footer class="portal-footer">
      <div class="page-shell footer-top">
        <div class="footer-brand">
          <div class="footer-logo"><span class="brand-mark">星</span> 星辰租车</div>
          <p>自由出发，自在星辰。覆盖上海核心商圈与交通枢纽，支持异地还车、信用免押与 7×24 小时道路救援。</p>
          <div class="footer-phone">400-000-2026</div>
          <div class="footer-phone-tip">7×24 小时客服 · 预订 / 取车 / 用车 / 还车</div>
        </div>
        <div class="footer-col">
          <h4>租车服务</h4>
          <router-link to="/cars">短租自驾</router-link>
          <router-link to="/cars">热门车型</router-link>
          <router-link to="/cars">异地还车</router-link>
          <router-link to="/chat">租车规则</router-link>
        </div>
        <div class="footer-col">
          <h4>我的账户</h4>
          <router-link to="/orders">我的订单</router-link>
          <router-link to="/wallet">钱包与押金</router-link>
          <router-link to="/favorites">我的收藏</router-link>
          <router-link to="/chat">AI 助手</router-link>
        </div>
        <div class="footer-col">
          <h4>帮助中心</h4>
          <a href="#faq">租车需要哪些证件</a>
          <a href="#faq">押金多久能退</a>
          <a href="#faq">保险与违章处理</a>
          <a href="#faq">取还车注意事项</a>
        </div>
      </div>
      <div class="footer-bottom">
        <div class="page-shell footer-bottom-inner">
          <span>© 2026 星辰租车 · AI 智能汽车租赁系统</span>
          <span>上海 · 营业时间 08:00-20:00</span>
        </div>
      </div>
    </footer>

    <el-drawer v-model="mobileOpen" direction="rtl" size="78%" :with-header="false">
      <div class="mobile-head">
        <span class="brand-text dark">星辰租车</span>
        <button class="menu-btn dark" aria-label="关闭菜单" @click="mobileOpen = false">
          <span></span><span></span><span></span>
        </button>
      </div>
      <nav class="mobile-nav">
        <router-link v-for="item in navs" :key="item.path" :to="item.path"
                     :class="['mobile-link', { active: isActive(item.path) }]"
                     @click="mobileOpen = false">
          {{ item.label }}
        </router-link>
      </nav>
      <div class="mobile-account">
        <template v-if="user">
          <div class="mobile-user">{{ user.nickname || user.username }}</div>
          <el-button plain style="width: 100%" @click="onCommand('logout')">退出登录</el-button>
        </template>
        <el-button v-else type="primary" style="width: 100%" @click="goLogin">登录 / 注册</el-button>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { clearToken, clearUser, getUser } from '../api'

const route = useRoute()
const router = useRouter()
const user = computed(() => getUser())
const scrolled = ref(false)
const mobileOpen = ref(false)
const isHome = computed(() => route.path === '/')

const navs = [
  { path: '/', label: '首页' },
  { path: '/cars', label: '租车' },
  { path: '/orders', label: '我的订单' },
  { path: '/favorites', label: '收藏' },
  { path: '/wallet', label: '钱包' },
  { path: '/chat', label: 'AI 助手' }
]

function isActive(path) {
  if (path === '/') return route.path === '/'
  return route.path === path || route.path.startsWith(path + '/')
}

function onScroll() {
  scrolled.value = window.scrollY > 24
}

function onCommand(cmd) {
  if (cmd === 'logout') {
    clearToken()
    clearUser()
    mobileOpen.value = false
    router.push('/login')
    return
  }
  mobileOpen.value = false
  router.push(cmd)
}

function goLogin() {
  mobileOpen.value = false
  router.push('/login')
}

onMounted(() => {
  onScroll()
  window.addEventListener('scroll', onScroll, { passive: true })
})

onBeforeUnmount(() => window.removeEventListener('scroll', onScroll))
</script>

<style scoped>
.portal {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--bg);
}
.portal-header {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  z-index: 100;
  height: 64px;
  transition: background 0.25s ease, box-shadow 0.25s ease;
}
.portal-header.overlay {
  background: linear-gradient(180deg, rgba(18, 28, 39, 0.78) 0%, rgba(18, 28, 39, 0.12) 72%, transparent 100%);
}
.portal-header.solid {
  background: var(--dark);
  box-shadow: 0 2px 18px rgba(0, 0, 0, 0.16);
}
.header-inner {
  height: 64px;
  display: flex;
  align-items: center;
  gap: 34px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}
.brand-mark {
  width: 30px;
  height: 30px;
  border-radius: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--brand);
  color: var(--ink);
  font-size: 16px;
  font-weight: 700;
}
.brand-text {
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 1px;
}
.brand-text.dark {
  color: var(--ink);
}
.nav {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 4px;
}
.nav-link {
  position: relative;
  height: 64px;
  display: inline-flex;
  align-items: center;
  padding: 0 14px;
  color: rgba(255, 255, 255, 0.86);
  font-size: 15px;
  font-weight: 500;
  transition: color 0.2s;
}
.nav-link:hover {
  color: #fff;
}
.nav-link.active {
  color: var(--brand-strong);
  font-weight: 600;
}
.nav-link.active::after {
  content: '';
  position: absolute;
  left: 14px;
  right: 14px;
  bottom: 0;
  height: 3px;
  border-radius: 3px 3px 0 0;
  background: var(--brand-strong);
}
.actions {
  display: flex;
  align-items: center;
  gap: 18px;
  flex-shrink: 0;
}
.city {
  color: rgba(255, 255, 255, 0.82);
  font-size: 13px;
}
.login-link {
  color: var(--brand-strong);
  font-size: 14px;
  font-weight: 600;
}
.user-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: #fff;
  cursor: pointer;
  font-size: 13px;
}
.avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--brand);
  color: var(--ink);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 700;
}
.user-name {
  max-width: 90px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.caret {
  font-size: 10px;
  color: rgba(255, 255, 255, 0.6);
}
.phone {
  color: rgba(255, 255, 255, 0.7);
  font-size: 13px;
  letter-spacing: 0.4px;
}
.menu-btn {
  display: none;
  width: 34px;
  height: 34px;
  border: 1px solid rgba(255, 255, 255, 0.3);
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
  background: #fff;
}
.menu-btn.dark {
  border-color: var(--line);
}
.menu-btn.dark span {
  background: var(--ink);
}
.portal-main {
  flex: 1;
  padding-top: 64px;
  background: var(--bg-soft);
}
.portal-main.home {
  padding-top: 0;
  background: var(--bg);
}

/* ---------- footer ---------- */
.portal-footer {
  background: var(--dark);
  color: #fff;
  padding-top: 54px;
}
.footer-top {
  display: grid;
  grid-template-columns: 1.6fr 1fr 1fr 1fr;
  gap: 40px;
  padding-bottom: 46px;
}
.footer-logo {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 20px;
  font-weight: 600;
  letter-spacing: 1px;
}
.footer-brand p {
  margin-top: 16px;
  max-width: 340px;
  color: rgba(255, 255, 255, 0.6);
  font-size: 13px;
  line-height: 1.9;
}
.footer-phone {
  margin-top: 18px;
  font-size: 26px;
  font-weight: 600;
  letter-spacing: 1px;
}
.footer-phone-tip {
  margin-top: 6px;
  color: rgba(255, 255, 255, 0.5);
  font-size: 12px;
}
.footer-col h4 {
  margin-bottom: 16px;
  color: rgba(255, 255, 255, 0.5);
  font-size: 13px;
  font-weight: 500;
}
.footer-col a {
  display: block;
  margin-bottom: 12px;
  color: rgba(255, 255, 255, 0.86);
  font-size: 13px;
  transition: color 0.2s;
}
.footer-col a:hover {
  color: var(--brand-strong);
}
.footer-bottom {
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  padding: 18px 0;
}
.footer-bottom-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: rgba(255, 255, 255, 0.45);
  font-size: 12px;
  gap: 12px;
  flex-wrap: wrap;
}

/* ---------- mobile drawer ---------- */
.mobile-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--line);
}
.mobile-nav {
  display: flex;
  flex-direction: column;
  padding: 12px 0;
}
.mobile-link {
  padding: 14px 4px;
  font-size: 16px;
  color: var(--text);
  border-bottom: 1px solid #f3f4f6;
}
.mobile-link.active {
  color: var(--brand-deep);
  font-weight: 600;
}
.mobile-account {
  margin-top: 18px;
}
.mobile-user {
  margin-bottom: 12px;
  color: var(--muted);
  font-size: 13px;
}

@media (max-width: 1080px) {
  .nav-link {
    padding: 0 9px;
    font-size: 14px;
  }
  .phone {
    display: none;
  }
}

@media (max-width: 992px) {
  .nav {
    display: none;
  }
  .menu-btn {
    display: flex;
  }
  .header-inner {
    gap: 16px;
    justify-content: space-between;
  }
  .city {
    display: none;
  }
  .footer-top {
    grid-template-columns: 1fr 1fr;
    gap: 30px;
  }
}

@media (max-width: 560px) {
  .brand-text {
    font-size: 16px;
  }
  .actions {
    gap: 12px;
  }
  .user-name {
    display: none;
  }
  .footer-top {
    grid-template-columns: 1fr;
    gap: 26px;
  }
  .footer-phone {
    font-size: 22px;
  }
  .footer-bottom-inner {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
