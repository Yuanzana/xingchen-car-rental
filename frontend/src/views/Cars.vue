<template>
  <div class="cars-page">
    <!-- search band -->
    <section class="list-hero">
      <div class="page-shell">
        <div class="list-title">
          <div>
            <span class="crumb">租车 / 上海</span>
            <h1>上海租车</h1>
            <p>门店自取或送车上门 · 支持异地还车 · 免费取消</p>
          </div>
        </div>
        <div class="search-card">
          <div class="search-field">
            <label>取车城市</label>
            <el-select v-model="query.cityCode" size="large">
              <el-option label="上海" value="310100" />
            </el-select>
          </div>
          <div class="search-field wide">
            <label>取还日期</label>
            <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD"
                            start-placeholder="取车" end-placeholder="还车" size="large"
                            style="width: 100%" />
          </div>
          <div class="search-field wide">
            <label>关键词</label>
            <el-input v-model="query.keyword" placeholder="车型 / 品牌，如 宝马、GL8"
                      size="large" clearable @keyup.enter="search" />
          </div>
          <el-button type="primary" size="large" class="search-btn" @click="search">搜索车辆</el-button>
          <el-button size="large" class="filter-btn" @click="filterDrawer = true">筛选</el-button>
        </div>
      </div>
    </section>

    <div class="page-shell list-body">
      <aside class="filter-side">
        <div class="filter-card">
          <div class="filter-card-head">筛选条件</div>
          <CarFilters :query="query" :brands="brands" @apply="applyFilters" @reset="applyFilters" />
        </div>
      </aside>

      <div class="result-main">
        <div v-if="recommended.length" class="rec-strip">
          <div class="rec-head">
            <b>猜你喜欢</b>
            <span>基于你的浏览与下单行为</span>
          </div>
          <div class="rec-grid">
            <router-link v-for="car in recommended" :key="'r' + car.id" :to="`/cars/${car.id}`" class="rec-card">
              <img :src="carImage(car)" :alt="car.title" loading="lazy" />
              <div class="rec-info">
                <b>{{ car.title }}</b>
                <span>¥{{ car.dayPrice }}/天 · {{ car.seatNum }} 座</span>
              </div>
            </router-link>
          </div>
        </div>

        <div class="result-toolbar">
          <div class="result-count">
            共 <b>{{ total }}</b> 辆可租车辆
            <span v-if="range.length === 2" class="range-tip">{{ range[0] }} 至 {{ range[1] }}</span>
          </div>
          <el-select v-model="query.sort" size="small" style="width: 140px" @change="search">
            <el-option label="推荐排序" value="" />
            <el-option label="价格从低到高" value="price,asc" />
            <el-option label="价格从高到低" value="price,desc" />
            <el-option label="评分优先" value="score,desc" />
          </el-select>
        </div>

        <div v-loading="loading" class="result-list">
          <article v-for="car in cars" :key="car.id" class="result-card hover-card">
            <router-link :to="`/cars/${car.id}`" class="result-cover">
              <img :src="carImage(car)" :alt="car.title" loading="lazy" />
              <span class="cover-badge">{{ categoryLabel(car.category) }}</span>
            </router-link>
            <div class="result-info">
              <router-link :to="`/cars/${car.id}`"><h3>{{ car.title }}</h3></router-link>
              <p class="specs">{{ car.seatNum }} 座 · {{ gearboxLabel(car.gearbox) }} · {{ energyLabel(car.energy) }}<template v-if="car.displacement"> · {{ car.displacement }}</template></p>
              <div class="tag-row">
                <span v-for="t in tags(car)" :key="t">{{ t }}</span>
              </div>
              <p class="store-line">取车网点：{{ car.storeName || '上海门店' }}</p>
              <p class="rating-line">评分 {{ car.score || '5.0' }} · 已租 {{ car.rentCount || 0 }} 次</p>
            </div>
            <div class="result-price">
              <div class="price-line"><b>¥{{ car.dayPrice }}</b><i>/天</i></div>
              <p class="deposit">押金 ¥{{ car.deposit }}（还车解冻）</p>
              <el-button type="primary" style="width: 100%" @click="openBooking(car)">立即预订</el-button>
              <router-link :to="`/cars/${car.id}`" class="detail-link">查看详情 →</router-link>
            </div>
          </article>

          <el-empty v-if="!loading && !cars.length" description="该条件下暂无可租车辆，换个日期或筛选条件试试" />
        </div>

        <div class="pager" v-if="total > size">
          <el-pagination background layout="prev, pager, next" :total="total" :page-size="size"
                         :current-page="page" @current-change="changePage" />
        </div>
      </div>
    </div>

    <BookingDialog v-model="bookingVisible" :car="current" :initial-range="range" @success="load" />

    <el-drawer v-model="filterDrawer" title="筛选条件" direction="rtl" size="80%">
      <CarFilters :query="query" :brands="brands" @apply="applyFilters" @reset="applyFilters" />
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api'
import { carImage } from '../utils/images'
import BookingDialog from '../components/BookingDialog.vue'
import CarFilters from '../components/CarFilters.vue'

const route = useRoute()
const loading = ref(false)
const cars = ref([])
const total = ref(0)
const page = ref(1)
const size = 8
const range = ref([])
const recommended = ref([])
const brands = ref([])
const filterDrawer = ref(false)
const bookingVisible = ref(false)
const current = ref(null)

const query = reactive({
  cityCode: '310100',
  category: null,
  brandId: null,
  seats: 0,
  minPrice: null,
  maxPrice: null,
  keyword: '',
  sort: ''
})

const pad = (n) => String(n).padStart(2, '0')
const fmt = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
const categoryLabel = (v) => ({ 1: '经济型', 2: '舒适型', 3: '豪华型', 4: 'SUV', 5: 'MPV', 6: '新能源' }[v] || '推荐')
const gearboxLabel = (v) => (v === 2 ? '手动' : '自动')
const energyLabel = (v) => ({ 1: '汽油', 2: '纯电', 3: '混动' }[v] || '汽油')
const tags = (car) => (car.tags || '').split(',').filter(Boolean).slice(0, 4)

function defaultRange() {
  const a = new Date()
  a.setDate(a.getDate() + 1)
  const b = new Date(a)
  b.setDate(a.getDate() + 2)
  return [fmt(a), fmt(b)]
}

function initFromRoute() {
  const q = route.query
  if (q.cityCode) query.cityCode = String(q.cityCode)
  if (q.seats) query.seats = Number(q.seats)
  if (q.startDate && q.endDate) {
    range.value = [String(q.startDate), String(q.endDate)]
  } else if (!range.value.length) {
    range.value = defaultRange()
  }
}

async function load() {
  loading.value = true
  try {
    const data = await api('/api/cars', {
      query: {
        cityCode: query.cityCode,
        category: query.category || '',
        brandId: query.brandId || '',
        seats: query.seats || '',
        minPrice: query.minPrice || '',
        maxPrice: query.maxPrice || '',
        keyword: query.keyword,
        sort: query.sort,
        startDate: range.value?.[0] || '',
        endDate: range.value?.[1] || '',
        page: page.value,
        size
      }
    })
    cars.value = data.records || []
    total.value = data.total || 0
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function loadRecommend() {
  try {
    recommended.value = await api('/api/recommend/home', { query: { cityCode: '310100', limit: 4 } })
  } catch {
    recommended.value = []
  }
}

function search() {
  page.value = 1
  filterDrawer.value = false
  load()
}

function applyFilters() {
  filterDrawer.value = false
  search()
}

function changePage(p) {
  page.value = p
  load()
}

function openBooking(car) {
  current.value = car
  bookingVisible.value = true
}

watch(() => route.query, () => {
  initFromRoute()
  page.value = 1
  load()
})

onMounted(async () => {
  initFromRoute()
  try {
    brands.value = await api('/api/public/brands')
  } catch {
    brands.value = []
  }
  load()
  loadRecommend()
})
</script>

<style scoped>
.cars-page {
  background: var(--bg-soft);
  min-height: calc(100vh - 64px);
}

/* ---------- search band ---------- */
.list-hero {
  background: var(--dark);
  padding: 34px 0 0;
  color: #fff;
}
.list-title {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  padding-bottom: 20px;
}
.crumb {
  color: rgba(255, 255, 255, 0.45);
  font-size: 12px;
  letter-spacing: 1px;
}
.list-title h1 {
  margin-top: 8px;
  font-size: 32px;
  font-weight: 500;
  letter-spacing: 1px;
}
.list-title p {
  margin-top: 8px;
  color: rgba(255, 255, 255, 0.56);
  font-size: 13px;
}
.search-card {
  display: grid;
  grid-template-columns: 0.8fr 1.5fr 1.4fr auto;
  gap: 12px;
  align-items: end;
  background: #fff;
  color: var(--ink);
  border-radius: 10px 10px 0 0;
  padding: 18px 22px;
  box-shadow: 0 -4px 24px rgba(0, 0, 0, 0.08);
}
.search-field label {
  display: block;
  margin-bottom: 6px;
  color: var(--muted-2);
  font-size: 11px;
}
.search-btn {
  height: 40px;
  padding: 0 28px;
}
.filter-btn {
  display: none;
  height: 40px;
}

/* ---------- layout ---------- */
.list-body {
  display: flex;
  gap: 22px;
  padding-top: 24px;
  padding-bottom: 56px;
  align-items: flex-start;
}
.filter-side {
  width: 236px;
  flex-shrink: 0;
  position: sticky;
  top: 84px;
}
.filter-card {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 18px 16px;
}
.filter-card-head {
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--line);
  font-size: 15px;
  font-weight: 600;
}
.result-main {
  flex: 1;
  min-width: 0;
}

/* ---------- recommend ---------- */
.rec-strip {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 14px 16px;
  margin-bottom: 18px;
}
.rec-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 12px;
}
.rec-head b {
  font-size: 15px;
}
.rec-head span {
  color: var(--muted-2);
  font-size: 12px;
}
.rec-grid {
  display: grid;
  /* minmax(0, 1fr)：列的最小宽度默认取内容宽度，不换行的长标题会把列撑开、溢出白框 */
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}
.rec-card {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 6px;
  border-radius: 6px;
  transition: background 0.2s;
}
.rec-card:hover {
  background: var(--bg-soft);
}
.rec-card img {
  width: 64px;
  height: 48px;
  border-radius: 5px;
  object-fit: cover;
  flex-shrink: 0;
}
.rec-info {
  min-width: 0;
}
.rec-info b {
  display: -webkit-box;
  font-size: 12px;
  line-height: 1.4;
  /* 最多两行，优先在空格处换行；单个词过长时才允许从中间断开 */
  word-break: keep-all;
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
}
.rec-info span {
  display: block;
  margin-top: 4px;
  color: var(--brand-deep);
  font-size: 12px;
}

/* ---------- results ---------- */
.result-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}
.result-count {
  color: var(--muted);
  font-size: 13px;
}
.result-count b {
  color: var(--ink);
  font-size: 16px;
}
.range-tip {
  margin-left: 10px;
  padding: 3px 8px;
  border-radius: 3px;
  background: #fff;
  border: 1px solid var(--line);
  color: var(--muted);
  font-size: 11px;
}
.result-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-height: 160px;
}
.result-card {
  display: grid;
  grid-template-columns: 250px 1fr 180px;
  gap: 18px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 14px;
}
.result-cover {
  position: relative;
  height: 158px;
  border-radius: 6px;
  overflow: hidden;
  background: #f3f5f8;
}
.result-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.45s;
}
.result-card:hover .result-cover img {
  transform: scale(1.04);
}
.cover-badge {
  position: absolute;
  left: 8px;
  top: 8px;
  padding: 3px 8px;
  border-radius: 3px;
  background: rgba(18, 28, 39, 0.72);
  color: #fff;
  font-size: 11px;
}
.result-info {
  min-width: 0;
  padding: 4px 0;
}
.result-info h3 {
  font-size: 19px;
  font-weight: 600;
  transition: color 0.2s;
}
.result-info h3:hover {
  color: var(--brand-deep);
}
.specs {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
}
.tag-row {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  margin-top: 12px;
}
.tag-row span {
  padding: 3px 8px;
  border-radius: 2px;
  background: var(--bg-soft);
  color: var(--muted);
  font-size: 11px;
}
.store-line {
  margin-top: 14px;
  color: var(--muted-2);
  font-size: 12px;
}
.rating-line {
  margin-top: 6px;
  color: var(--brand-deep);
  font-size: 12px;
}
.result-price {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  justify-content: center;
  gap: 6px;
  border-left: 1px dashed var(--line);
  padding-left: 18px;
}
.price-line b {
  color: var(--ink);
  font-size: 28px;
  font-weight: 700;
}
.price-line i {
  color: var(--muted-2);
  font-size: 12px;
  font-style: normal;
}
.deposit {
  color: var(--muted-2);
  font-size: 11px;
}
.detail-link {
  color: var(--muted);
  font-size: 12px;
}
.detail-link:hover {
  color: var(--brand-deep);
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 24px;
}

/* 4 列放不下完整标题（每列约 200px 以下）时改为两列 */
@media (max-width: 1279px) {
  .rec-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 1100px) {
  .result-card {
    grid-template-columns: 210px 1fr 160px;
  }
  .result-cover {
    height: 140px;
  }
}

@media (max-width: 992px) {
  .search-card {
    grid-template-columns: 1fr 1fr;
  }
  .search-btn,
  .filter-btn {
    display: block;
    width: 100%;
  }
  .filter-btn {
    display: inline-flex;
  }
  .filter-side {
    display: none;
  }
  .list-body {
    display: block;
  }
}

@media (max-width: 640px) {
  .list-hero {
    padding-top: 22px;
  }
  .list-title h1 {
    font-size: 25px;
  }
  .search-card {
    grid-template-columns: 1fr;
    padding: 14px;
    border-radius: 8px 8px 0 0;
  }
  .result-card {
    grid-template-columns: 1fr;
    gap: 12px;
  }
  .result-cover {
    height: 190px;
  }
  .result-price {
    align-items: stretch;
    border-left: none;
    border-top: 1px dashed var(--line);
    padding-left: 0;
    padding-top: 12px;
  }
  .price-line {
    text-align: right;
  }
  .deposit {
    text-align: right;
  }
  .detail-link {
    text-align: right;
  }
  .rec-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
