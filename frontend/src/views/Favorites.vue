<template>
  <div class="favorites-page">
    <div class="page-shell">
      <div class="favorites-head">
        <div>
          <h1>我的收藏</h1>
          <p>收藏心仪车型，随时回来继续预订</p>
        </div>
        <el-button @click="load">刷新</el-button>
      </div>

      <div v-loading="loading" class="fav-grid">
        <article v-for="f in list" :key="f.carId" class="fav-card hover-card">
          <router-link :to="`/cars/${f.carId}`" class="fav-cover">
            <img :src="carImage({ title: f.title, category: f.category, coverImg: f.coverImg })"
                 :alt="f.title" loading="lazy" />
            <span class="fav-badge">{{ categoryLabel(f.category) }}</span>
          </router-link>
          <div class="fav-body">
            <router-link :to="`/cars/${f.carId}`"><h3>{{ f.title }}</h3></router-link>
            <p class="fav-meta">{{ f.seatNum }} 座 · {{ f.cityCode }} · 评分 {{ f.score || '5.0' }}</p>
            <div class="fav-tags">
              <span v-for="t in tags(f)" :key="t">{{ t }}</span>
            </div>
            <div class="fav-foot">
              <div class="fav-price">¥{{ f.dayPrice }}<i>/天</i></div>
              <div class="fav-actions">
                <el-button size="small" @click="detail(f.carId)">查看详情</el-button>
                <el-button size="small" type="danger" plain @click="remove(f)">取消收藏</el-button>
              </div>
            </div>
          </div>
        </article>
        <el-empty v-if="!loading && !list.length" description="还没有收藏，去首页看看热门车型" />
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api'
import { carImage } from '../utils/images'

const router = useRouter()
const list = ref([])
const loading = ref(false)

const categoryLabel = (v) => ({ 1: '经济型', 2: '舒适型', 3: '豪华型', 4: 'SUV', 5: 'MPV', 6: '新能源' }[v] || '推荐')
const tags = (f) => (f.tags || '').split(',').filter(Boolean).slice(0, 3)

async function load() {
  loading.value = true
  try {
    list.value = await api('/api/favorites')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function remove(f) {
  try {
    await api(`/api/favorites/${f.carId}`, { method: 'POST' })
    ElMessage.success('已取消收藏')
    load()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function detail(id) {
  router.push(`/cars/${id}`)
}

onMounted(load)
</script>

<style scoped>
.favorites-page {
  background: var(--bg-soft);
  min-height: calc(100vh - 64px);
  padding-bottom: 56px;
}
.favorites-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 34px 0 20px;
}
.favorites-head h1 {
  font-size: 30px;
  font-weight: 500;
}
.favorites-head p {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
}
.fav-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 18px;
  min-height: 180px;
}
.fav-card {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  overflow: hidden;
}
.fav-cover {
  position: relative;
  display: block;
  aspect-ratio: 16 / 10;
  background: #f3f5f8;
  overflow: hidden;
}
.fav-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.45s;
}
.fav-card:hover .fav-cover img {
  transform: scale(1.04);
}
.fav-badge {
  position: absolute;
  left: 10px;
  top: 10px;
  padding: 3px 8px;
  border-radius: 3px;
  background: rgba(18, 28, 39, 0.72);
  color: #fff;
  font-size: 11px;
}
.fav-body {
  padding: 14px 16px 16px;
}
.fav-body h3 {
  font-size: 16px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.fav-meta {
  margin-top: 7px;
  color: var(--muted);
  font-size: 12px;
}
.fav-tags {
  display: flex;
  gap: 5px;
  flex-wrap: wrap;
  margin-top: 10px;
  min-height: 20px;
}
.fav-tags span {
  padding: 2px 7px;
  border-radius: 2px;
  background: var(--bg-soft);
  color: var(--muted);
  font-size: 11px;
}
.fav-foot {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 10px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
}
.fav-price {
  font-size: 22px;
  font-weight: 700;
}
.fav-price i {
  color: var(--muted-2);
  font-size: 12px;
  font-style: normal;
}
.fav-actions {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
@media (max-width: 992px) {
  .fav-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
@media (max-width: 640px) {
  .favorites-head {
    align-items: flex-start;
    flex-direction: column;
    padding-top: 24px;
  }
  .fav-grid {
    grid-template-columns: 1fr;
  }
  .fav-foot {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
