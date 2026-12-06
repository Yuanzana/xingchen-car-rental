import { createRouter, createWebHistory } from 'vue-router'
import { getToken, getUser, roleHome } from './api'
import PortalLayout from './layouts/PortalLayout.vue'
import ConsoleLayout from './layouts/ConsoleLayout.vue'

const routes = [
  { path: '/login', component: () => import('./views/Login.vue'), meta: { public: true } },
  {
    path: '/',
    component: PortalLayout,
    meta: { roles: ['CUSTOMER'] },
    children: [
      { path: '', component: () => import('./views/Home.vue'), meta: { title: '首页' } },
      { path: 'cars', component: () => import('./views/Cars.vue'), meta: { title: '租车' } },
      { path: 'cars/:id', component: () => import('./views/CarDetail.vue'), meta: { title: '车辆详情' } },
      { path: 'orders', component: () => import('./views/Orders.vue'), meta: { title: '我的订单' } },
      { path: 'favorites', component: () => import('./views/Favorites.vue'), meta: { title: '我的收藏' } },
      { path: 'wallet', component: () => import('./views/Wallet.vue'), meta: { title: '我的钱包' } },
      { path: 'merchant-apply', component: () => import('./views/MerchantApply.vue'), meta: { title: '车商入驻' } },
      { path: 'chat', component: () => import('./views/Chat.vue'), meta: { title: 'AI 助手' } }
    ]
  },
  {
    path: '/merchant',
    component: ConsoleLayout,
    meta: { roles: ['MERCHANT'] },
    children: [
      { path: '', component: () => import('./views/MerchantDashboard.vue'), meta: { title: '工作台' } },
      { path: 'cars', component: () => import('./views/MerchantCars.vue'), meta: { title: '车辆管理' } },
      { path: 'orders', component: () => import('./views/MerchantOrders.vue'), meta: { title: '订单核销' } },
      { path: 'appointments', component: () => import('./views/MerchantAppointments.vue'), meta: { title: '预约处理' } }
    ]
  },
  {
    path: '/admin',
    component: ConsoleLayout,
    meta: { roles: ['ADMIN'] },
    children: [
      { path: '', component: () => import('./views/AdminDashboard.vue'), meta: { title: '数据看板' } },
      { path: 'audits', component: () => import('./views/AdminAudits.vue'), meta: { title: '审核中心' } },
      { path: 'users', component: () => import('./views/AdminUsers.vue'), meta: { title: '用户管理' } },
      { path: 'orders', component: () => import('./views/AdminOrders.vue'), meta: { title: '订单监管' } },
      { path: 'kb', component: () => import('./views/AdminKb.vue'), meta: { title: '知识库' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    return { top: 0 }
  }
})

router.beforeEach((to) => {
  const token = getToken()
  const user = getUser()
  if (!to.meta.public && !token) return '/login'
  if (to.path === '/login' && token) return roleHome(user?.role)
  if (to.meta.roles && user && !to.meta.roles.includes(user.role)) return roleHome(user.role)
})

export default router
