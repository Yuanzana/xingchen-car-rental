<template>
  <div class="home">
    <!-- Hero + booking -->
    <section class="hero">
      <div class="hero-bg" :style="{ backgroundImage: `url(${HERO_IMAGE})` }"></div>
      <div class="hero-shade"></div>
      <div class="page-shell hero-inner">
        <div class="hero-copy fade-up">
          <div class="eyebrow">自由出发 · 自在星辰</div>
          <h1>好车随行，说走就走</h1>
          <p>100+ 车型 · 信用免押 · 异地还车 · 7×24 小时道路救援</p>
          <div class="hero-chips">
            <span>上海全城送车</span>
            <span>免费取消</span>
            <span>不限里程</span>
          </div>
        </div>

        <div class="booking-card fade-up delay-2">
          <div class="booking-head">
            <b>开启你的旅程</b>
            <span>3 分钟完成预订，门店自取或送车上门</span>
          </div>
          <div class="booking-grid">
            <div class="booking-field">
              <label>取车城市</label>
              <el-select v-model="search.cityCode" size="large">
                <el-option label="上海" value="310100" />
              </el-select>
            </div>
            <div class="booking-field">
              <label>取车日期</label>
              <el-date-picker v-model="search.startDate" type="date" value-format="YYYY-MM-DD"
                              :clearable="false" size="large" style="width: 100%" />
            </div>
            <div class="booking-field short">
              <label>时间</label>
              <el-select v-model="search.startTime" size="large">
                <el-option v-for="t in times" :key="'s' + t" :label="t" :value="t" />
              </el-select>
            </div>
            <div class="booking-field">
              <label>还车日期</label>
              <el-date-picker v-model="search.endDate" type="date" value-format="YYYY-MM-DD"
                              :clearable="false" size="large" style="width: 100%" />
            </div>
            <div class="booking-field short">
              <label>时间</label>
              <el-select v-model="search.endTime" size="large">
                <el-option v-for="t in times" :key="'e' + t" :label="t" :value="t" />
              </el-select>
            </div>
            <button class="booking-btn" @click="goSearch">立即选车</button>
          </div>
        </div>
      </div>
    </section>

    <!-- Hot cars -->
    <section class="page-section">
      <div class="page-shell">
        <div class="section-head">
          <div>
            <h2 class="section-title">热门车型推荐</h2>
            <p class="section-sub">精选用户好评车型，覆盖通勤、家庭出行与商务接待</p>
          </div>
          <router-link to="/cars" class="section-link">查看全部车辆 →</router-link>
        </div>
        <div v-loading="loading" class="car-grid">
          <router-link v-for="(car, i) in hotCars" :key="car.id" :to="`/cars/${car.id}`"
                       class="car-card hover-card fade-up" :class="`delay-${Math.min(i + 1, 4)}`">
            <div class="car-cover">
              <img :src="carImage(car)" :alt="car.title" loading="lazy" />
              <span class="car-badge">{{ categoryLabel(car.category) }}</span>
            </div>
            <div class="car-body">
              <h3>{{ car.title }}</h3>
              <p class="car-meta">{{ car.seatNum }} 座 · {{ gearboxLabel(car.gearbox) }} · {{ energyLabel(car.energy) }}</p>
              <div class="car-tags">
                <span v-for="t in tags(car)" :key="t">{{ t }}</span>
              </div>
              <div class="car-foot">
                <div class="car-price"><b>¥{{ car.dayPrice }}</b><i>/天</i></div>
                <span class="car-link">立即查看 →</span>
              </div>
            </div>
          </router-link>
          <el-empty v-if="!loading && !hotCars.length" description="暂无可租车辆" />
        </div>
      </div>
    </section>

    <!-- Services -->
    <section class="page-section soft">
      <div class="page-shell">
        <div class="section-head">
          <div>
            <h2 class="section-title">服务保障</h2>
            <p class="section-sub">从预订到还车，全程为你提供所需帮助</p>
          </div>
        </div>
        <div class="service-grid">
          <div v-for="(item, i) in services" :key="item.title" class="service-item fade-up" :class="`delay-${i + 1}`">
            <div class="service-badge">{{ item.badge }}</div>
            <h3>{{ item.title }}</h3>
            <p>{{ item.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- Steps -->
    <section class="page-section">
      <div class="page-shell">
        <div class="section-head">
          <div>
            <h2 class="section-title">四步开启自驾</h2>
            <p class="section-sub">确定行程、选车、支付、取车，全程线上完成</p>
          </div>
        </div>
        <div class="step-grid">
          <div v-for="(step, i) in steps" :key="step.title" class="step">
            <span class="step-no">{{ String(i + 1).padStart(2, '0') }}</span>
            <h3>{{ step.title }}</h3>
            <p>{{ step.desc }}</p>
          </div>
        </div>
      </div>
    </section>

    <!-- Stats band -->
    <section class="stats-band">
      <div class="page-shell stats-inner">
        <div class="stat-item">
          <b>100<span>+</span></b>
          <p>可选车型</p>
        </div>
        <div class="stat-item">
          <b>3<span> 分钟</span></b>
          <p>平均下单时长</p>
        </div>
        <div class="stat-item">
          <b>0<span> 押金</span></b>
          <p>信用免押租车</p>
        </div>
        <div class="stat-item">
          <b>7×24<span> 小时</span></b>
          <p>客服与道路救援</p>
        </div>
      </div>
    </section>

    <!-- FAQ -->
    <section id="faq" class="page-section soft">
      <div class="page-shell">
        <div class="section-head">
          <div>
            <h2 class="section-title">租车 Q&A</h2>
            <p class="section-sub">每一个阶段，都值得留下美好时刻</p>
          </div>
        </div>
        <el-collapse v-model="faqOpen" accordion class="faq">
          <el-collapse-item v-for="(item, i) in faqs" :key="item.q" :title="item.q" :name="String(i)">
            <p>{{ item.a }}</p>
          </el-collapse-item>
        </el-collapse>
      </div>
    </section>

    <!-- AI CTA -->
    <section class="ai-band">
      <div class="ai-bg" :style="{ backgroundImage: `url(${CTA_IMAGE})` }"></div>
      <div class="ai-shade"></div>
      <div class="page-shell ai-inner">
        <div>
          <div class="eyebrow">AI 智能选车</div>
          <h2>不知道租什么？让助手帮你选</h2>
          <p>告诉我人数、预算和用车场景，30 秒给出车型建议与费用测算。</p>
        </div>
        <router-link to="/chat">
          <button class="ai-btn">去问 AI 助手</button>
        </router-link>
      </div>
    </section>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api'
import { carImage, HERO_IMAGE, CTA_IMAGE } from '../utils/images'

const router = useRouter()
const hotCars = ref([])
const loading = ref(false)
const faqOpen = ref('0')
const times = ['08:00', '09:00', '10:00', '11:00', '12:00', '13:00', '14:00', '15:00', '16:00', '17:00', '18:00', '19:00', '20:00']

const pad = (n) => String(n).padStart(2, '0')
const fmt = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

function defaultDates() {
  const a = new Date()
  a.setDate(a.getDate() + 1)
  const b = new Date(a)
  b.setDate(a.getDate() + 2)
  return [fmt(a), fmt(b)]
}

const search = reactive({
  cityCode: '310100',
  startDate: '',
  endDate: '',
  startTime: '10:00',
  endTime: '10:00'
})

const services = [
  { badge: '7×24', title: '全天候客服', desc: '预订、取车、用车、还车，全程提供所需帮助。' },
  { badge: '免押', title: '信用免押租车', desc: '芝麻信用达标即可申请免押金租车，出行更轻松。' },
  { badge: '自助', title: '自助取还车', desc: '手机即可完成取还车，全程无接触，高效又安全。' },
  { badge: '保障', title: '全程安全保障', desc: '多种保障方案可选，道路救援随时待命。' }
]

const steps = [
  { title: '确定行程', desc: '选择取还城市、日期与时间，系统自动匹配可租车辆。' },
  { title: '挑选车型', desc: '按人数、预算和场景筛选，查看参数、价格与真实评价。' },
  { title: '在线支付', desc: '租金在线支付，押金冻结不扣款，还车后自动解冻。' },
  { title: '取车出发', desc: '到店核验或送车上门，验车后即可开启旅程。' }
]

const faqs = [
  { q: '租车需要哪些证件？', a: '取车时需提供本人有效身份证与国内有效驾驶证（正副本），证件有效期需覆盖整个租期。' },
  { q: '押金多久能退？', a: '还车验车完成后押金即时解冻回钱包；如存在违章未处理，将暂缓解冻直至违章处理完成。' },
  { q: '可以异地还车吗？', a: '支持异地还车，下单时选择不同的还车网点即可，系统会自动计算异地还车费用。' },
  { q: '租金包含哪些费用？', a: '订单金额包含车辆租金与所选保险套餐，异地还车费单独列示；押金不参与营收，还车后解冻。' },
  { q: '如何取消或改期？', a: '待支付订单可直接改期或取消；已支付订单在取车前取消，租金原路退回、押金解冻。' }
]

const categoryLabel = (v) => ({ 1: '经济型', 2: '舒适型', 3: '豪华型', 4: 'SUV', 5: 'MPV', 6: '新能源' }[v] || '推荐')
const gearboxLabel = (v) => (v === 2 ? '手动' : '自动')
const energyLabel = (v) => ({ 1: '汽油', 2: '纯电', 3: '混动' }[v] || '汽油')
const tags = (car) => (car.tags || '').split(',').filter(Boolean).slice(0, 3)

function goSearch() {
  if (!search.startDate || !search.endDate) {
    ElMessage.warning('请选择取还车日期')
    return
  }
  router.push({
    path: '/cars',
    query: {
      cityCode: search.cityCode,
      startDate: search.startDate,
      endDate: search.endDate,
      startTime: search.startTime,
      endTime: search.endTime
    }
  })
}

async function loadHot() {
  loading.value = true
  try {
    const data = await api('/api/cars', { query: { cityCode: '310100', page: 1, size: 8 } })
    hotCars.value = data.records || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  const [a, b] = defaultDates()
  search.startDate = a
  search.endDate = b
  loadHot()
})
</script>

<style scoped>
.home {
  background: #fff;
}

/* ---------- hero ---------- */
.hero {
  position: relative;
  min-height: 640px;
  overflow: hidden;
  background: var(--dark);
}
.hero-bg {
  position: absolute;
  inset: 0;
  background-size: cover;
  background-position: center;
  transform: scale(1.02);
}
.hero-shade {
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, rgba(18, 28, 39, 0.82) 0%, rgba(18, 28, 39, 0.42) 52%, rgba(18, 28, 39, 0.18) 100%),
    linear-gradient(180deg, rgba(18, 28, 39, 0.5) 0%, transparent 42%);
}
.hero-inner {
  position: relative;
  z-index: 1;
  min-height: 640px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding-top: 128px;
  padding-bottom: 42px;
}
.hero-copy {
  color: #fff;
  max-width: 680px;
}
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--brand-strong);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 3px;
  text-transform: uppercase;
}
.eyebrow::before {
  content: '';
  width: 26px;
  height: 2px;
  background: var(--brand-strong);
}
.hero-copy h1 {
  margin-top: 18px;
  font-size: 54px;
  font-weight: 500;
  letter-spacing: 3px;
  line-height: 1.18;
  text-shadow: 0 4px 24px rgba(0, 0, 0, 0.24);
}
.hero-copy p {
  margin-top: 16px;
  color: rgba(255, 255, 255, 0.82);
  font-size: 16px;
  letter-spacing: 1px;
}
.hero-chips {
  display: flex;
  gap: 10px;
  margin-top: 22px;
  flex-wrap: wrap;
}
.hero-chips span {
  padding: 6px 12px;
  border: 1px solid rgba(255, 255, 255, 0.26);
  border-radius: 100px;
  color: rgba(255, 255, 255, 0.86);
  font-size: 12px;
  backdrop-filter: blur(4px);
}

/* ---------- booking ---------- */
.booking-card {
  background: #fff;
  border-radius: 10px;
  box-shadow: var(--shadow-lg);
  padding: 18px 22px 20px;
}
.booking-head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 14px;
}
.booking-head b {
  font-size: 17px;
  font-weight: 600;
}
.booking-head span {
  color: var(--muted);
  font-size: 12px;
}
.booking-grid {
  display: grid;
  grid-template-columns: 1fr 1.15fr 0.7fr 1.15fr 0.7fr auto;
  gap: 10px;
  align-items: end;
}
.booking-field label {
  display: block;
  margin-bottom: 6px;
  color: var(--muted-2);
  font-size: 11px;
  letter-spacing: 0.5px;
}
.booking-btn {
  height: 44px;
  padding: 0 30px;
  border: none;
  border-radius: 6px;
  background: var(--brand);
  color: var(--ink);
  font-size: 16px;
  font-weight: 700;
  cursor: pointer;
  transition: background 0.2s, transform 0.2s;
  white-space: nowrap;
}
.booking-btn:hover {
  background: var(--brand-strong);
  transform: translateY(-1px);
}

/* ---------- cars ---------- */
.car-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 22px;
  min-height: 120px;
}
.car-card {
  display: flex;
  flex-direction: column;
  background: #fff;
  border-radius: 8px;
  overflow: hidden;
}
.car-cover {
  position: relative;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  background: #f3f5f8;
  border-radius: 8px;
}
.car-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.5s ease;
}
.car-card:hover .car-cover img {
  transform: scale(1.05);
}
.car-badge {
  position: absolute;
  left: 10px;
  top: 10px;
  padding: 3px 8px;
  border-radius: 3px;
  background: rgba(18, 28, 39, 0.72);
  color: #fff;
  font-size: 11px;
  backdrop-filter: blur(4px);
}
.car-body {
  padding: 14px 4px 4px;
}
.car-body h3 {
  font-size: 16px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.car-meta {
  margin-top: 6px;
  color: var(--muted);
  font-size: 12px;
}
.car-tags {
  display: flex;
  gap: 5px;
  flex-wrap: wrap;
  margin-top: 10px;
  min-height: 20px;
}
.car-tags span {
  padding: 2px 6px;
  border-radius: 2px;
  background: var(--bg-soft);
  color: var(--muted);
  font-size: 11px;
}
.car-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}
.car-price b {
  color: var(--ink);
  font-size: 22px;
  font-weight: 700;
}
.car-price i {
  color: var(--muted-2);
  font-size: 12px;
  font-style: normal;
}
.car-link {
  color: var(--muted);
  font-size: 12px;
  transition: color 0.2s;
}
.car-card:hover .car-link {
  color: var(--brand-deep);
}

/* ---------- services ---------- */
.service-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 18px;
}
.service-item {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 26px 24px;
  transition: box-shadow 0.25s, transform 0.25s;
}
.service-item:hover {
  box-shadow: var(--shadow-sm);
  transform: translateY(-3px);
}
.service-badge {
  width: 46px;
  height: 46px;
  border-radius: 8px;
  background: var(--brand-soft);
  color: var(--brand-deep);
  font-size: 12px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
}
.service-item h3 {
  font-size: 16px;
  font-weight: 600;
}
.service-item p {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
  line-height: 1.8;
}

/* ---------- steps ---------- */
.step-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 24px;
}
.step {
  position: relative;
  padding-top: 18px;
  border-top: 2px solid var(--line);
}
.step::before {
  content: '';
  position: absolute;
  top: -2px;
  left: 0;
  width: 46px;
  height: 2px;
  background: var(--brand-strong);
}
.step-no {
  color: var(--brand-deep);
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 2px;
}
.step h3 {
  margin-top: 12px;
  font-size: 17px;
  font-weight: 600;
}
.step p {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
  line-height: 1.8;
}

/* ---------- stats ---------- */
.stats-band {
  background: var(--dark);
  color: #fff;
  padding: 46px 0;
}
.stats-inner {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;
  text-align: center;
}
.stat-item b {
  font-size: 40px;
  font-weight: 600;
  letter-spacing: 1px;
}
.stat-item b span {
  color: var(--brand-strong);
  font-size: 18px;
  font-weight: 500;
}
.stat-item p {
  margin-top: 8px;
  color: rgba(255, 255, 255, 0.55);
  font-size: 13px;
}

/* ---------- faq ---------- */
.faq {
  max-width: 920px;
  border: none;
  background: transparent;
}
.faq :deep(.el-collapse-item) {
  margin-bottom: 10px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 6px;
  overflow: hidden;
}
.faq :deep(.el-collapse-item__header) {
  height: auto;
  min-height: 54px;
  padding: 14px 20px;
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
  background: #fff;
  border: none;
}
.faq :deep(.el-collapse-item__wrap) {
  border: none;
  background: #fff;
}
.faq :deep(.el-collapse-item__content) {
  padding: 0 20px 18px;
  color: var(--muted);
  font-size: 13px;
  line-height: 1.9;
}

/* ---------- AI band ---------- */
.ai-band {
  position: relative;
  min-height: 280px;
  display: flex;
  align-items: center;
  overflow: hidden;
  background: var(--dark);
}
.ai-bg {
  position: absolute;
  inset: 0;
  background-size: cover;
  background-position: center;
}
.ai-shade {
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, rgba(18, 28, 39, 0.92) 0%, rgba(18, 28, 39, 0.56) 55%, rgba(18, 28, 39, 0.3) 100%);
}
.ai-inner {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 30px;
  color: #fff;
  padding-top: 54px;
  padding-bottom: 54px;
}
.ai-inner h2 {
  margin-top: 12px;
  font-size: 32px;
  font-weight: 500;
  letter-spacing: 1px;
}
.ai-inner p {
  margin-top: 12px;
  color: rgba(255, 255, 255, 0.68);
  font-size: 14px;
}
.ai-btn {
  height: 48px;
  padding: 0 32px;
  border: none;
  border-radius: 6px;
  background: var(--brand);
  color: var(--ink);
  font-size: 16px;
  font-weight: 700;
  cursor: pointer;
  transition: background 0.2s, transform 0.2s;
  white-space: nowrap;
}
.ai-btn:hover {
  background: var(--brand-strong);
  transform: translateY(-1px);
}

/* ---------- responsive ---------- */
@media (max-width: 1100px) {
  .car-grid {
    grid-template-columns: repeat(3, 1fr);
  }
  .booking-grid {
    grid-template-columns: 1fr 1fr 0.7fr 1fr 0.7fr;
  }
  .booking-btn {
    grid-column: 1 / -1;
    height: 46px;
  }
}

@media (max-width: 992px) {
  .hero,
  .hero-inner {
    min-height: auto;
  }
  .hero-inner {
    padding-top: 110px;
    padding-bottom: 34px;
    gap: 42px;
  }
  .hero-copy h1 {
    font-size: 40px;
  }
  .car-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .service-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .step-grid {
    grid-template-columns: repeat(2, 1fr);
    gap: 30px;
  }
  .stats-inner {
    grid-template-columns: repeat(2, 1fr);
    gap: 30px;
  }
  .ai-inner {
    flex-direction: column;
    align-items: flex-start;
    gap: 20px;
  }
}

@media (max-width: 640px) {
  .hero-inner {
    padding-top: 96px;
  }
  .hero-copy h1 {
    font-size: 30px;
    letter-spacing: 1px;
  }
  .hero-copy p {
    font-size: 13px;
    line-height: 1.8;
  }
  .hero-chips {
    margin-top: 16px;
  }
  .booking-card {
    padding: 16px;
  }
  .booking-head {
    flex-direction: column;
    gap: 4px;
  }
  .booking-grid {
    grid-template-columns: 1fr;
  }
  .booking-field.short {
    max-width: 100%;
  }
  .car-grid {
    grid-template-columns: 1fr;
  }
  .service-grid {
    grid-template-columns: 1fr;
  }
  .step-grid {
    grid-template-columns: 1fr;
  }
  .stats-inner {
    grid-template-columns: 1fr 1fr;
    gap: 24px;
  }
  .stat-item b {
    font-size: 30px;
  }
  .ai-inner h2 {
    font-size: 24px;
  }
}
</style>
