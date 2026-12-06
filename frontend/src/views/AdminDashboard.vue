<template>
  <div v-loading="loading">
    <div class="toolbar">
      <h3 class="page-title">平台数据看板</h3>
      <el-button size="small" @click="load">刷新</el-button>
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <div class="label">累计 GMV</div>
        <div class="value">¥{{ overview.gmv ?? '0.00' }}</div>
      </div>
      <div class="stat-card">
        <div class="label">订单总数</div>
        <div class="value">{{ overview.orderCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">今日订单</div>
        <div class="value">{{ overview.todayOrders ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">用户数</div>
        <div class="value">{{ overview.userCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">车辆数</div>
        <div class="value">{{ overview.carCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">待审车商 / 车辆</div>
        <div class="value warn">{{ overview.pendingMerchants ?? 0 }} / {{ overview.pendingCars ?? 0 }}</div>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :xs="24" :sm="24" :md="16">
        <el-card shadow="never" class="block">
          <template #header><span>近 30 天订单与收入趋势</span></template>
          <div ref="trendRef" class="chart"></div>
        </el-card>
      </el-col>
      <el-col :xs="24" :sm="24" :md="8">
        <el-card shadow="never" class="block">
          <template #header><span>车型分布</span></template>
          <div ref="categoryRef" class="chart"></div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never">
      <template #header><span>AI 工具调用（近 7 天）</span></template>
      <div class="ai-summary">
        <span>总调用：<b>{{ ai.summary?.calls ?? 0 }}</b></span>
        <span>成功：<b>{{ ai.summary?.successCalls ?? 0 }}</b></span>
        <span>失败：<b class="warn-text">{{ ai.summary?.failedCalls ?? 0 }}</b></span>
      </div>
      <el-table :data="ai.tools || []" empty-text="暂无工具调用记录">
        <el-table-column prop="toolName" label="工具" min-width="180" />
        <el-table-column prop="calls" label="调用次数" width="110" />
        <el-table-column prop="successCount" label="成功" width="100" />
        <el-table-column prop="avgCost" label="平均耗时(ms)" width="130" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { api } from '../api'

const loading = ref(false)
const overview = ref({})
const trend = ref([])
const category = ref([])
const ai = ref({})
const trendRef = ref(null)
const categoryRef = ref(null)
let trendChart = null
let categoryChart = null

const CATEGORY = { 1: '经济', 2: '舒适', 3: '豪华', 4: 'SUV', 5: 'MPV', 6: '新能源' }

async function load() {
  loading.value = true
  try {
    const [ov, tr, cat, aiData] = await Promise.all([
      api('/api/admin/dashboard/overview'),
      api('/api/admin/dashboard/trend', { query: { days: 30 } }),
      api('/api/admin/dashboard/category'),
      api('/api/admin/dashboard/ai')
    ])
    overview.value = ov || {}
    trend.value = tr || []
    category.value = cat || []
    ai.value = aiData || {}
    await nextTick()
    render()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function render() {
  if (trendRef.value) {
    trendChart = trendChart || echarts.init(trendRef.value)
    trendChart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['订单数', '收入'] },
      grid: { left: 40, right: 50, top: 40, bottom: 30 },
      xAxis: { type: 'category', data: trend.value.map((t) => String(t.bizDate).slice(5)) },
      yAxis: [
        { type: 'value', name: '订单' },
        { type: 'value', name: '收入' }
      ],
      series: [
        { name: '订单数', type: 'bar', data: trend.value.map((t) => t.orders), itemStyle: { color: '#185fa5' } },
        { name: '收入', type: 'line', yAxisIndex: 1, smooth: true, data: trend.value.map((t) => t.revenue), itemStyle: { color: '#d85a30' } }
      ]
    })
  }
  if (categoryRef.value) {
    categoryChart = categoryChart || echarts.init(categoryRef.value)
    categoryChart.setOption({
      tooltip: { trigger: 'item' },
      series: [{
        type: 'pie',
        radius: ['40%', '68%'],
        data: category.value.map((c) => ({ name: CATEGORY[c.category] || '其他', value: c.total }))
      }]
    })
  }
}

function onResize() {
  trendChart?.resize()
  categoryChart?.resize()
}

onMounted(() => {
  load()
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  trendChart?.dispose()
  categoryChart?.dispose()
})
</script>

<style scoped>
.chart {
  height: 300px;
}
.ai-summary {
  display: flex;
  gap: 24px;
  color: #606266;
  font-size: 13px;
  margin-bottom: 12px;
}
.warn-text {
  color: #d85a30;
}
</style>
