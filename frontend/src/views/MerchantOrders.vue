<template>
  <div>
    <div class="toolbar">
      <h3 class="page-title">订单核销</h3>
      <div class="filters">
        <el-select v-model="status" clearable placeholder="全部状态" style="width: 130px" @change="search">
          <el-option v-for="(label, code) in STATUS" :key="code" :label="label" :value="Number(code)" />
        </el-select>
        <el-input v-model="keyword" placeholder="订单号 / 车辆 / 租客" clearable style="width: 200px"
                  @keyup.enter="search" />
        <el-button type="primary" @click="search">查询</el-button>
      </div>
    </div>

    <el-card shadow="never">
      <el-table :data="orders" v-loading="loading" empty-text="暂无订单">
        <el-table-column prop="orderNo" label="订单号" width="190" />
        <el-table-column prop="carTitle" label="车辆" min-width="150" show-overflow-tooltip />
        <el-table-column label="租客" width="120">
          <template #default="{ row }">{{ row.userName }}<br /><span class="muted">{{ row.userPhone }}</span></template>
        </el-table-column>
        <el-table-column label="租期" width="200">
          <template #default="{ row }">{{ short(row.startTime) }} ~ {{ short(row.endTime) }}</template>
        </el-table-column>
        <el-table-column label="金额" width="95">
          <template #default="{ row }">¥{{ row.totalAmount }}</template>
        </el-table-column>
        <el-table-column label="状态" width="95">
          <template #default="{ row }">
            <el-tag size="small" :type="tagType(row.status)">{{ STATUS[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170">
          <template #default="{ row }">
            <el-button v-if="row.status === 20" size="small" type="primary" @click="openAction(row, 'pickup')">取车核销</el-button>
            <el-button v-if="row.status === 30 || row.status === 40" size="small" type="success"
                       @click="openAction(row, 'return')">还车验车</el-button>
            <span v-if="![20, 30, 40].includes(row.status)" class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination layout="prev, pager, next" :total="total" :page-size="size"
                       :current-page="page" @current-change="changePage" />
      </div>
    </el-card>

    <el-dialog v-model="actionVisible" :title="mode === 'pickup' ? '取车核销' : '还车验车'" width="420px">
      <el-form label-width="90px">
        <el-form-item label="订单号">{{ actionRow?.orderNo }}</el-form-item>
        <el-form-item label="车辆">{{ actionRow?.carTitle }}</el-form-item>
        <el-form-item :label="mode === 'pickup' ? '取车里程' : '还车里程'">
          <el-input-number v-model="actionForm.mileage" :min="0" :step="100" style="width: 100%" />
          <span class="muted">km</span>
        </el-form-item>
        <el-form-item v-if="mode === 'return'" label="验车备注">
          <el-input v-model="actionForm.remark" type="textarea" :rows="2" placeholder="车况、油量、违章等" />
        </el-form-item>
        <el-alert v-if="mode === 'return'" type="info" :closable="false"
                  title="确认还车后订单完成，押金自动解冻退回租客钱包" />
      </el-form>
      <template #footer>
        <el-button @click="actionVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAction">确认</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'

const STATUS = { 10: '待支付', 20: '待取车', 30: '租用中', 40: '待还车', 50: '已完成', 60: '已取消', 70: '退款中', 80: '已退款', 90: '异常' }
const orders = ref([])
const loading = ref(false)
const status = ref(null)
const keyword = ref('')
const page = ref(1)
const size = 10
const total = ref(0)

const actionVisible = ref(false)
const actionRow = ref(null)
const mode = ref('pickup')
const submitting = ref(false)
const actionForm = reactive({ mileage: null, remark: '' })

const short = (v) => (v ? String(v).replace('T', ' ').slice(5, 16) : '')
const tagType = (s) => (s === 10 ? 'warning' : s === 20 ? 'primary' : s === 50 ? 'success' : s >= 60 ? 'info' : 'danger')

async function load() {
  loading.value = true
  try {
    const data = await api('/api/merchant/orders', {
      query: { page: page.value, size, status: status.value ?? '', keyword: keyword.value }
    })
    orders.value = data.records || []
    total.value = data.total || 0
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function changePage(p) {
  page.value = p
  load()
}

function openAction(row, m) {
  actionRow.value = row
  mode.value = m
  actionForm.mileage = null
  actionForm.remark = ''
  actionVisible.value = true
}

async function submitAction() {
  submitting.value = true
  try {
    if (mode.value === 'pickup') {
      await api(`/api/merchant/orders/${actionRow.value.orderNo}/pickup`, {
        method: 'PUT',
        body: { mileage: actionForm.mileage }
      })
      ElMessage.success('取车核销完成，订单进入租用中')
    } else {
      await api(`/api/merchant/orders/${actionRow.value.orderNo}/return`, {
        method: 'PUT',
        body: { returnMileage: actionForm.mileage, remark: actionForm.remark }
      })
      ElMessage.success('还车验车完成，押金已解冻')
    }
    actionVisible.value = false
    load()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.filters {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 10px;
}
</style>
