<template>
  <div class="detail-page" v-loading="loading">
    <div class="crumb-bar">
      <div class="page-shell crumb-inner">
        <router-link to="/">首页</router-link>
        <span>/</span>
        <router-link to="/cars">租车</router-link>
        <span>/</span>
        <b>{{ car?.title || '车辆详情' }}</b>
      </div>
    </div>

    <div v-if="car" class="page-shell detail-main">
      <div class="top-card">
        <div class="gallery">
          <div class="title-row">
            <div>
              <h1>{{ car.title }}</h1>
              <div class="tag-row">
                <span v-for="t in tags" :key="t">{{ t }}</span>
              </div>
            </div>
            <div class="rating">
              <b>{{ car.score || '5.0' }}</b>
              <span>分</span>
              <i>已租 {{ car.rentCount || 0 }} 次</i>
            </div>
          </div>

          <div class="main-img">
            <img :src="mainImage" :alt="car.title" />
            <span class="img-badge">实车拍摄 · {{ car.storeName }}</span>
          </div>

          <div class="thumb-row">
            <div v-for="(f, i) in galleryFeatures" :key="f.label" class="thumb"
                 :style="{ backgroundImage: `url(${mainImage})`, backgroundPosition: f.pos }">
              <span>{{ f.label }}</span>
            </div>
          </div>

          <div class="quick-specs">
            <div><span>座位</span><b>{{ car.seatNum }} 座</b></div>
            <div><span>变速箱</span><b>{{ gearboxLabel(car.gearbox) }}</b></div>
            <div><span>能源</span><b>{{ energyLabel(car.energy) }}</b></div>
            <div><span>排量/续航</span><b>{{ car.displacement || '—' }}</b></div>
          </div>
        </div>

        <aside class="booking-side">
          <div class="side-price">
            <div class="price-line"><b>¥{{ car.dayPrice }}</b><i>/天</i></div>
            <p>押金 ¥{{ car.deposit }}，还车验车后解冻</p>
          </div>

          <div class="side-form">
            <label>取还日期</label>
            <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD"
                            start-placeholder="取车" end-placeholder="还车" style="width: 100%" />
            <label style="margin-top: 12px">保险套餐</label>
            <el-select v-model="insuranceId" clearable placeholder="不购买额外保险" style="width: 100%">
              <el-option v-for="i in insurances" :key="i.id" :value="i.id"
                         :label="`${i.name}（¥${i.price}/天）`" />
            </el-select>
          </div>

          <div v-if="quote" class="quote-box">
            <div class="quote-row"><span>{{ quote.days }} 天租金</span><b>¥{{ quote.rentAmount }}</b></div>
            <div class="quote-row"><span>保险费用</span><b>¥{{ quote.insuranceAmount }}</b></div>
            <div class="quote-row total"><span>应付合计</span><b>¥{{ quote.totalAmount }}</b></div>
            <div class="quote-tip">另需冻结押金 ¥{{ quote.depositAmount }}，还车后解冻</div>
          </div>
          <div v-else class="quote-box quote-loading">选择日期后自动试算</div>

          <el-button type="primary" size="large" style="width: 100%" @click="bookingVisible = true">
            立即预订
          </el-button>
          <div class="side-actions">
            <el-button :type="favorited ? 'warning' : 'default'" @click="toggleFavorite">
              {{ favorited ? '已收藏' : '收藏' }}
            </el-button>
            <el-button @click="appointmentVisible = true">预约看车</el-button>
          </div>

          <ul class="promise-list">
            <li>免费取消 · 取车前可退</li>
            <li>押金还车解冻，不计入消费</li>
            <li>7×24 小时客服与道路救援</li>
          </ul>
        </aside>
      </div>

      <div class="content-card">
        <el-tabs v-model="activeTab">
          <el-tab-pane label="车辆信息" name="info">
            <p class="description">{{ car.description || '车况良好，内饰整洁，支持在线预订、免费取消与异地还车。' }}</p>
            <div class="spec-grid">
              <div><span>车型分类</span><b>{{ categoryLabel(car.category) }}</b></div>
              <div><span>座位数</span><b>{{ car.seatNum }} 座</b></div>
              <div><span>变速箱</span><b>{{ gearboxLabel(car.gearbox) }}</b></div>
              <div><span>能源类型</span><b>{{ energyLabel(car.energy) }}</b></div>
              <div><span>排量 / 续航</span><b>{{ car.displacement || '—' }}</b></div>
              <div><span>表显里程</span><b>{{ car.mileage ? car.mileage + ' km' : '—' }}</b></div>
              <div><span>上牌日期</span><b>{{ car.registerDate || '—' }}</b></div>
              <div><span>车牌</span><b>{{ car.plateNo || '—' }}</b></div>
              <div><span>取车网点</span><b>{{ car.storeName }}</b></div>
              <div><span>网点地址</span><b>{{ car.storeAddress || '—' }}</b></div>
            </div>
          </el-tab-pane>

          <el-tab-pane :label="`价格日历`" name="calendar">
            <div class="calendar">
              <div v-for="d in calendar" :key="d.bizDate" :class="['day', 'st' + d.status]">
                <div class="date">{{ d.bizDate.slice(5) }}</div>
                <div class="dprice">¥{{ d.price }}</div>
                <div class="dstatus">{{ statusLabel(d.status) }}</div>
              </div>
            </div>
          </el-tab-pane>

          <el-tab-pane :label="`用户评价（${reviewTotal}）`" name="reviews">
            <el-empty v-if="!reviews.length" description="暂无评价，完成订单后可评价" />
            <div v-for="r in reviews" :key="r.id" class="review">
              <div class="review-avatar">{{ (r.nickname || '用').slice(0, 1) }}</div>
              <div class="review-main">
                <div class="review-head">
                  <span class="nick">{{ r.nickname }}</span>
                  <el-rate :model-value="r.score" disabled size="small" />
                  <span class="time">{{ short(r.createTime) }}</span>
                </div>
                <div class="review-content">{{ r.content || '用户未填写评价内容' }}</div>
              </div>
            </div>
          </el-tab-pane>
        </el-tabs>
      </div>

      <section v-if="similar.length" class="similar-section">
        <div class="section-head">
          <div>
            <h2 class="section-title">相似车辆</h2>
            <p class="section-sub">同级别、同价位车型推荐</p>
          </div>
        </div>
        <div class="similar-grid">
          <router-link v-for="s in similar" :key="s.id" :to="`/cars/${s.id}`" class="sim-card hover-card">
            <img :src="carImage(s)" :alt="s.title" loading="lazy" />
            <div class="sim-body">
              <b>{{ s.title }}</b>
              <span>{{ s.seatNum }} 座 · {{ categoryLabel(s.category) }}</span>
              <div class="sim-price">¥{{ s.dayPrice }}<i>/天</i></div>
            </div>
          </router-link>
        </div>
      </section>
    </div>

    <BookingDialog v-model="bookingVisible" :car="car" :initial-range="range"
                   :initial-insurance-id="insuranceId" @success="reload" />

    <el-dialog v-model="appointmentVisible" title="预约看车 / 试驾" width="460px">
      <el-form label-width="90px">
        <el-form-item label="车辆">{{ car?.title }}</el-form-item>
        <el-form-item label="到店时间">
          <el-date-picker v-model="appointForm.appointTime" type="datetime"
                          value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="appointForm.type">
            <el-radio :value="1">到店看车</el-radio>
            <el-radio :value="2">上门试驾</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="appointForm.remark" type="textarea" :rows="2" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="appointmentVisible = false">取消</el-button>
        <el-button type="primary" :loading="appointing" @click="submitAppointment">提交预约</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api'
import { carImage } from '../utils/images'
import BookingDialog from '../components/BookingDialog.vue'

const route = useRoute()
// 从"相似车辆"进入另一辆车时路由参数变化但组件被复用，id 必须在参数变化时重新读取
let id = route.params.id
const loading = ref(false)
const car = ref(null)
const calendar = ref([])
const reviews = ref([])
const reviewTotal = ref(0)
const similar = ref([])
const favorited = ref(false)
const insurances = ref([])
const insuranceId = ref(null)
const range = ref([])
const quote = ref(null)
const bookingVisible = ref(false)
const appointmentVisible = ref(false)
const appointing = ref(false)
const activeTab = ref('info')
const appointForm = reactive({ appointTime: '', type: 1, remark: '' })

const mainImage = computed(() => (car.value ? carImage(car.value) : ''))
const tags = computed(() => (car.value?.tags || '').split(',').filter(Boolean))
const galleryFeatures = [
  { label: '外观', pos: '30% 50%' },
  { label: '侧面', pos: '60% 50%' },
  { label: '细节', pos: '85% 50%' }
]

const categoryLabel = (v) => ({ 1: '经济型', 2: '舒适型', 3: '豪华型', 4: 'SUV', 5: 'MPV', 6: '新能源' }[v] || '—')
const gearboxLabel = (v) => (v === 2 ? '手动' : '自动')
const energyLabel = (v) => ({ 1: '汽油', 2: '纯电', 3: '混动' }[v] || '—')
const statusLabel = (v) => ({ 0: '可租', 1: '已租', 2: '锁定', 3: '维护' }[v] || '未知')
const short = (v) => (v ? String(v).replace('T', ' ').slice(5, 16) : '')

const pad = (n) => String(n).padStart(2, '0')
const fmt = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

function defaultRange() {
  const a = new Date()
  a.setDate(a.getDate() + 1)
  const b = new Date(a)
  b.setDate(a.getDate() + 2)
  return [fmt(a), fmt(b)]
}

async function preview() {
  if (!range.value || range.value.length !== 2) {
    quote.value = null
    return
  }
  try {
    quote.value = await api('/api/orders/preview', {
      method: 'POST',
      body: {
        carId: Number(id),
        startTime: `${range.value[0]}T10:00:00`,
        endTime: `${range.value[1]}T10:00:00`,
        insuranceId: insuranceId.value || null
      }
    })
  } catch {
    quote.value = null
  }
}

async function loadCar() {
  car.value = await api(`/api/cars/${id}`)
}

async function loadCalendar() {
  calendar.value = await api(`/api/cars/${id}/calendar`)
  if (!range.value.length) {
    const free = calendar.value.find((d) => d.status === 0)
    if (free) {
      const start = new Date(free.bizDate)
      const end = new Date(start)
      end.setDate(start.getDate() + 1)
      range.value = [fmt(start), fmt(end)]
    } else {
      range.value = defaultRange()
    }
  }
}

async function loadReviews() {
  const data = await api(`/api/cars/${id}/reviews`, { query: { page: 1, size: 10 } })
  reviews.value = data.records || []
  reviewTotal.value = data.total || 0
}

async function loadSimilar() {
  try {
    similar.value = await api(`/api/cars/${id}/similar`, { query: { limit: 4 } })
  } catch {
    similar.value = []
  }
}

async function loadFavorite() {
  try {
    const data = await api(`/api/favorites/${id}/status`)
    favorited.value = !!data?.favorited
  } catch {
    favorited.value = false
  }
}

async function loadInsurances() {
  try {
    insurances.value = await api('/api/public/insurance')
  } catch {
    insurances.value = []
  }
}

async function reload() {
  loading.value = true
  try {
    await Promise.all([loadCar(), loadCalendar(), loadReviews(), loadSimilar(), loadFavorite()])
    preview()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function toggleFavorite() {
  try {
    const data = await api(`/api/favorites/${id}`, { method: 'POST' })
    favorited.value = data.favorited
    ElMessage.success(data.favorited ? '已加入收藏' : '已取消收藏')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function submitAppointment() {
  if (!appointForm.appointTime) {
    ElMessage.warning('请选择到店时间')
    return
  }
  appointing.value = true
  try {
    await api('/api/appointments', {
      method: 'POST',
      body: {
        carId: Number(id),
        storeId: car.value?.storeId || null,
        appointTime: appointForm.appointTime,
        type: appointForm.type,
        remark: appointForm.remark
      }
    })
    ElMessage.success('预约已提交，车商确认后会通知你')
    appointmentVisible.value = false
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    appointing.value = false
  }
}

watch(range, preview, { deep: true })
watch(insuranceId, preview)

watch(() => route.params.id, (newId) => {
  if (!newId || newId === id) return
  id = newId
  quote.value = null
  range.value = []
  activeTab.value = 'info'
  reload()
})

onMounted(async () => {
  loading.value = true
  try {
    await loadInsurances()
    await Promise.all([loadCar(), loadCalendar(), loadReviews(), loadSimilar(), loadFavorite()])
    preview()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.detail-page {
  background: var(--bg-soft);
  min-height: calc(100vh - 64px);
  padding-bottom: 56px;
}
.crumb-bar {
  background: #fff;
  border-bottom: 1px solid var(--line);
}
.crumb-inner {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 48px;
  color: var(--muted-2);
  font-size: 12px;
}
.crumb-inner a:hover {
  color: var(--brand-deep);
}
.crumb-inner b {
  color: var(--ink);
  font-weight: 500;
}
.detail-main {
  padding-top: 22px;
}
.top-card {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) 360px;
  gap: 22px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 20px;
}
.gallery {
  min-width: 0;
}
.title-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}
.title-row h1 {
  font-size: 26px;
  font-weight: 600;
  letter-spacing: 0.3px;
}
.tag-row {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  margin-top: 10px;
}
.tag-row span {
  padding: 3px 8px;
  border-radius: 3px;
  background: var(--bg-soft);
  color: var(--muted);
  font-size: 11px;
}
.rating {
  text-align: right;
  flex-shrink: 0;
}
.rating b {
  color: var(--brand-deep);
  font-size: 28px;
  font-weight: 700;
}
.rating span {
  color: var(--brand-deep);
  font-size: 12px;
}
.rating i {
  display: block;
  margin-top: 2px;
  color: var(--muted-2);
  font-size: 11px;
  font-style: normal;
}
.main-img {
  position: relative;
  aspect-ratio: 16 / 9;
  border-radius: 8px;
  overflow: hidden;
  background: #f3f5f8;
}
.main-img img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.img-badge {
  position: absolute;
  left: 12px;
  bottom: 12px;
  padding: 5px 10px;
  border-radius: 3px;
  background: rgba(18, 28, 39, 0.72);
  color: #fff;
  font-size: 11px;
  backdrop-filter: blur(4px);
}
.thumb-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-top: 10px;
}
.thumb {
  position: relative;
  height: 66px;
  border-radius: 6px;
  background-size: 300% auto;
  background-repeat: no-repeat;
  overflow: hidden;
  cursor: pointer;
}
.thumb::after {
  content: '';
  position: absolute;
  inset: 0;
  background: rgba(18, 28, 39, 0.34);
}
.thumb span {
  position: absolute;
  left: 10px;
  bottom: 8px;
  z-index: 1;
  color: #fff;
  font-size: 11px;
}
.quick-specs {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}
.quick-specs div {
  text-align: center;
}
.quick-specs span {
  display: block;
  color: var(--muted-2);
  font-size: 11px;
}
.quick-specs b {
  display: block;
  margin-top: 5px;
  font-size: 13px;
  font-weight: 600;
}
.booking-side {
  border-left: 1px solid var(--line);
  padding-left: 22px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.side-price {
  padding-bottom: 14px;
  border-bottom: 1px dashed var(--line);
}
.side-price .price-line b {
  font-size: 34px;
  font-weight: 700;
}
.side-price .price-line i {
  color: var(--muted-2);
  font-size: 13px;
  font-style: normal;
}
.side-price p {
  margin-top: 6px;
  color: var(--muted);
  font-size: 12px;
}
.side-form label {
  display: block;
  margin-bottom: 6px;
  color: var(--muted);
  font-size: 12px;
}
.quote-box {
  background: var(--bg-warm);
  border: 1px solid #ffedc2;
  border-radius: 6px;
  padding: 12px 14px;
}
.quote-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
  color: var(--muted);
  font-size: 12px;
}
.quote-row b {
  color: var(--ink);
  font-weight: 600;
}
.quote-row.total {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed #ffdf9e;
}
.quote-row.total b {
  color: var(--brand-deep);
  font-size: 20px;
}
.quote-tip {
  color: var(--muted-2);
  font-size: 11px;
}
.quote-loading {
  color: var(--muted-2);
  font-size: 12px;
  text-align: center;
}
.side-actions {
  display: flex;
  gap: 8px;
}
.side-actions .el-button {
  flex: 1;
}
.promise-list {
  margin: 0;
  padding: 12px 0 0;
  border-top: 1px solid var(--line);
  list-style: none;
}
.promise-list li {
  position: relative;
  padding-left: 14px;
  margin-bottom: 7px;
  color: var(--muted);
  font-size: 12px;
}
.promise-list li::before {
  content: '';
  position: absolute;
  left: 0;
  top: 6px;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--brand-strong);
}
.content-card {
  margin-top: 20px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 8px 22px 24px;
}
.description {
  color: var(--text);
  font-size: 14px;
  line-height: 1.9;
  margin-bottom: 20px;
}
.spec-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 1px;
  background: var(--line);
  border: 1px solid var(--line);
  border-radius: 6px;
  overflow: hidden;
}
.spec-grid div {
  background: #fff;
  padding: 14px 16px;
}
.spec-grid span {
  display: block;
  color: var(--muted-2);
  font-size: 11px;
}
.spec-grid b {
  display: block;
  margin-top: 6px;
  font-size: 13px;
  font-weight: 500;
}
.calendar {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(92px, 1fr));
  gap: 8px;
}
.day {
  border: 1px solid var(--line);
  border-radius: 6px;
  padding: 9px;
  text-align: center;
  font-size: 12px;
}
.day .date {
  font-weight: 600;
}
.day .dprice {
  color: var(--brand-deep);
  margin: 4px 0;
}
.day.st0 {
  background: #f4fbf3;
}
.day.st1 {
  background: #f4f4f5;
  color: var(--muted-2);
}
.day.st2 {
  background: #fff8e6;
}
.day.st3 {
  background: #fef0f0;
  color: #f56c6c;
}
.review {
  display: flex;
  gap: 12px;
  padding: 16px 0;
  border-bottom: 1px solid #f2f4f7;
}
.review:last-child {
  border-bottom: none;
}
.review-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand-deep);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  flex-shrink: 0;
}
.review-main {
  flex: 1;
}
.review-head {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
}
.nick {
  font-weight: 600;
}
.time {
  color: var(--muted-2);
  font-size: 11px;
}
.review-content {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
  line-height: 1.7;
}
.similar-section {
  margin-top: 28px;
}
.similar-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.sim-card {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  overflow: hidden;
}
.sim-card img {
  width: 100%;
  aspect-ratio: 16 / 10;
  object-fit: cover;
}
.sim-body {
  padding: 12px 14px 14px;
}
.sim-body b {
  display: block;
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sim-body span {
  display: block;
  margin-top: 5px;
  color: var(--muted-2);
  font-size: 11px;
}
.sim-price {
  margin-top: 8px;
  color: var(--ink);
  font-size: 19px;
  font-weight: 700;
}
.sim-price i {
  color: var(--muted-2);
  font-size: 11px;
  font-style: normal;
}

@media (max-width: 1100px) {
  .top-card {
    grid-template-columns: minmax(0, 1fr) 320px;
  }
}

@media (max-width: 992px) {
  .top-card {
    grid-template-columns: 1fr;
  }
  .booking-side {
    border-left: none;
    border-top: 1px solid var(--line);
    padding-left: 0;
    padding-top: 18px;
  }
  .similar-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .spec-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 640px) {
  .title-row {
    flex-direction: column;
  }
  .rating {
    text-align: left;
  }
  .quick-specs {
    grid-template-columns: repeat(2, 1fr);
    gap: 14px;
  }
  .similar-grid {
    grid-template-columns: 1fr;
  }
  .spec-grid {
    grid-template-columns: 1fr;
  }
  .content-card {
    padding: 6px 14px 18px;
  }
}
</style>
