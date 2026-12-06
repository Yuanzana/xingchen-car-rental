<template>
  <div>
    <div class="toolbar">
      <h3 class="page-title">审核中心</h3>
      <div class="filters">
        <el-select v-model="auditStatus" clearable placeholder="全部审核状态" style="width: 150px" @change="reload">
          <el-option label="待审核" :value="0" />
          <el-option label="已通过" :value="1" />
          <el-option label="已驳回" :value="2" />
        </el-select>
        <el-button @click="reload">刷新</el-button>
      </div>
    </div>

    <el-tabs v-model="tab" @tab-change="reload">
      <el-tab-pane label="车商审核" name="merchants">
        <el-card shadow="never">
          <el-table :data="merchants" v-loading="loading">
            <el-table-column prop="name" label="车商名称" min-width="160" />
            <el-table-column prop="licenseNo" label="营业执照" width="180" />
            <el-table-column prop="legalPerson" label="法人" width="100" />
            <el-table-column prop="contactPhone" label="联系电话" width="130" />
            <el-table-column prop="cityCode" label="城市" width="90" />
            <el-table-column label="审核状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="tagType(row.auditStatus)">{{ AUDIT[row.auditStatus] }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="auditRemark" label="审核备注" min-width="140" show-overflow-tooltip />
            <el-table-column label="操作" width="150">
              <template #default="{ row }">
                <el-button size="small" type="success" @click="auditMerchant(row, 1)">通过</el-button>
                <el-button size="small" type="danger" @click="auditMerchant(row, 2)">驳回</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pager">
            <el-pagination layout="prev, pager, next" :total="merchantTotal" :page-size="size"
                           :current-page="merchantPage" @current-change="(p) => { merchantPage = p; loadMerchants() }" />
          </div>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="车辆审核" name="cars">
        <el-card shadow="never">
          <div class="toolbar" style="margin-bottom: 12px">
            <el-input v-model="keyword" placeholder="车名 / 车商" clearable style="width: 200px"
                      @keyup.enter="loadCars" />
            <el-button @click="loadCars">搜索</el-button>
          </div>
          <el-table :data="cars" v-loading="loading">
            <el-table-column prop="title" label="车辆" min-width="170" show-overflow-tooltip />
            <el-table-column prop="merchantName" label="车商" width="150" />
            <el-table-column prop="cityCode" label="城市" width="90" />
            <el-table-column label="日租金" width="95">
              <template #default="{ row }">¥{{ row.dayPrice }}</template>
            </el-table-column>
            <el-table-column label="上架状态" width="100">
              <template #default="{ row }">{{ row.status === 1 ? '上架' : row.status === 2 ? '维护' : '下架' }}</template>
            </el-table-column>
            <el-table-column label="审核状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="tagType(row.auditStatus)">{{ AUDIT[row.auditStatus] }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="auditRemark" label="审核备注" min-width="140" show-overflow-tooltip />
            <el-table-column label="操作" width="150">
              <template #default="{ row }">
                <el-button size="small" type="success" @click="auditCar(row, 1)">通过</el-button>
                <el-button size="small" type="danger" @click="auditCar(row, 2)">驳回</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="pager">
            <el-pagination layout="prev, pager, next" :total="carTotal" :page-size="size"
                           :current-page="carPage" @current-change="(p) => { carPage = p; loadCars() }" />
          </div>
        </el-card>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'

const AUDIT = { 0: '待审核', 1: '已通过', 2: '已驳回' }
const tab = ref('merchants')
const auditStatus = ref(null)
const keyword = ref('')
const size = 10
const loading = ref(false)

const merchants = ref([])
const merchantPage = ref(1)
const merchantTotal = ref(0)
const cars = ref([])
const carPage = ref(1)
const carTotal = ref(0)

const tagType = (s) => (s === 1 ? 'success' : s === 2 ? 'danger' : 'warning')

async function loadMerchants() {
  loading.value = true
  try {
    const data = await api('/api/admin/merchants', {
      query: { page: merchantPage.value, size, auditStatus: auditStatus.value ?? '' }
    })
    merchants.value = data.records || []
    merchantTotal.value = data.total || 0
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function loadCars() {
  loading.value = true
  try {
    const data = await api('/api/admin/cars', {
      query: {
        page: carPage.value, size, keyword: keyword.value,
        auditStatus: auditStatus.value ?? ''
      }
    })
    cars.value = data.records || []
    carTotal.value = data.total || 0
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function reload() {
  if (tab.value === 'merchants') loadMerchants()
  else loadCars()
}

async function auditMerchant(row, status) {
  let remark = ''
  try {
    const res = await ElMessageBox.prompt(
      status === 1 ? '通过车商入驻审核？可填写备注' : '请填写驳回原因',
      status === 1 ? '审核通过' : '审核驳回',
      { inputPlaceholder: '备注（可留空）', type: status === 1 ? 'success' : 'warning' }
    )
    remark = res.value || ''
  } catch {
    return
  }
  try {
    await api(`/api/admin/merchants/${row.id}/audit`, { method: 'PUT', body: { status, remark } })
    ElMessage.success('审核完成')
    loadMerchants()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function auditCar(row, status) {
  let remark = ''
  try {
    const res = await ElMessageBox.prompt(
      status === 1 ? '通过车辆审核并上架？' : '请填写驳回原因',
      status === 1 ? '审核通过' : '审核驳回',
      { inputPlaceholder: '备注（可留空）', type: status === 1 ? 'success' : 'warning' }
    )
    remark = res.value || ''
  } catch {
    return
  }
  try {
    await api(`/api/admin/cars/${row.id}/audit`, { method: 'PUT', body: { status, remark } })
    ElMessage.success('审核完成')
    loadCars()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(loadMerchants)
</script>

<style scoped>
.filters {
  display: flex;
  gap: 8px;
}
.pager {
  display: flex;
  justify-content: center;
  margin-top: 10px;
}
</style>
