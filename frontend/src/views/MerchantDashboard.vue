<template>
  <div v-loading="loading">
    <div class="toolbar">
      <h3 class="page-title">{{ data.merchantName || '车商工作台' }}</h3>
      <div>
        <el-button size="small" @click="load">刷新</el-button>
        <el-button size="small" type="primary" @click="$router.push('/merchant/cars')">发布车辆</el-button>
      </div>
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <div class="label">车辆总数</div>
        <div class="value">{{ data.cars?.carCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">上架中</div>
        <div class="value">{{ data.cars?.onlineCarCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">待取车订单</div>
        <div class="value warn">{{ data.orders?.pendingPickupCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">租用中</div>
        <div class="value">{{ data.orders?.rentingCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">累计订单</div>
        <div class="value">{{ data.orders?.orderCount ?? 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="label">累计收入</div>
        <div class="value">¥{{ data.orders?.revenue ?? '0.00' }}</div>
      </div>
    </div>

    <el-card shadow="never">
      <template #header>
        <div class="toolbar" style="margin: 0">
          <span>最近订单</span>
          <el-button size="small" @click="$router.push('/merchant/orders')">查看全部</el-button>
        </div>
      </template>
      <el-table :data="data.recentOrders || []" empty-text="暂无订单">
        <el-table-column prop="orderNo" label="订单号" width="190" />
        <el-table-column prop="carTitle" label="车辆" min-width="160" show-overflow-tooltip />
        <el-table-column prop="userName" label="租客" width="100" />
        <el-table-column label="租期" width="200">
          <template #default="{ row }">{{ short(row.startTime) }} ~ {{ short(row.endTime) }}</template>
        </el-table-column>
        <el-table-column label="金额" width="100">
          <template #default="{ row }">¥{{ row.totalAmount }}</template>
        </el-table-column>
        <el-table-column label="状态" width="95">
          <template #default="{ row }">
            <el-tag size="small" :type="tagType(row.status)">{{ STATUS[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'

const data = ref({})
const loading = ref(false)

const STATUS = { 10: '待支付', 20: '待取车', 30: '租用中', 40: '待还车', 50: '已完成', 60: '已取消', 70: '退款中', 80: '已退款', 90: '异常' }
const short = (v) => (v ? String(v).replace('T', ' ').slice(5, 16) : '')
const tagType = (s) => (s === 10 ? 'warning' : s === 20 ? 'primary' : s === 50 ? 'success' : s >= 60 ? 'info' : 'danger')

async function load() {
  loading.value = true
  try {
    data.value = await api('/api/merchant/dashboard')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>
