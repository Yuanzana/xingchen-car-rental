<template>
  <div>
    <div class="toolbar">
      <h3 class="page-title">车辆管理</h3>
      <div class="filters">
        <el-select v-model="status" clearable placeholder="全部状态" style="width: 130px" @change="search">
          <el-option label="下架" :value="0" />
          <el-option label="上架" :value="1" />
          <el-option label="维护中" :value="2" />
        </el-select>
        <el-input v-model="keyword" placeholder="车名 / 车牌" clearable style="width: 180px"
                  @keyup.enter="search" />
        <el-button @click="search">查询</el-button>
        <el-button type="primary" @click="openCreate">发布车辆</el-button>
      </div>
    </div>

    <el-card shadow="never">
      <el-table :data="cars" v-loading="loading" empty-text="还没有车辆，点击右上角发布">
        <el-table-column prop="title" label="车辆" min-width="170" show-overflow-tooltip />
        <el-table-column prop="plateNo" label="车牌" width="110" />
        <el-table-column prop="storeName" label="网点" width="130" />
        <el-table-column label="日租金" width="95">
          <template #default="{ row }">¥{{ row.dayPrice }}</template>
        </el-table-column>
        <el-table-column label="押金" width="95">
          <template #default="{ row }">¥{{ row.deposit }}</template>
        </el-table-column>
        <el-table-column label="上架状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : row.status === 2 ? 'warning' : 'info'">
              {{ STATUS[row.status] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="审核" width="110">
          <template #default="{ row }">
            <el-tooltip :content="row.auditRemark || '平台审核结果'" placement="top">
              <el-tag size="small" :type="row.auditStatus === 1 ? 'success' : row.auditStatus === 2 ? 'danger' : 'warning'">
                {{ AUDIT[row.auditStatus] }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="310">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" @click="openCalendar(row)">日历</el-button>
            <el-button size="small" @click="aiDescription(row)">AI 文案</el-button>
            <el-dropdown @command="(cmd) => changeStatus(row, cmd)" style="margin-left: 8px">
              <el-button size="small">状态 ▾</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item :command="1">上架</el-dropdown-item>
                  <el-dropdown-item :command="0">下架</el-dropdown-item>
                  <el-dropdown-item :command="2">维护中</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination layout="prev, pager, next" :total="total" :page-size="size"
                       :current-page="page" @current-change="changePage" />
      </div>
    </el-card>

    <el-dialog v-model="formVisible" :title="form.id ? '编辑车辆' : '发布车辆'" width="720px">
      <el-alert v-if="form.auditStatus === 2" type="error" :closable="false" show-icon class="audit-tip"
                :title="`审核驳回${form.auditRemark ? '：' + form.auditRemark : ''}，修改后保存将重新提交审核`" />
      <el-alert v-else-if="form.id && form.auditStatus === 1" type="info" :closable="false" show-icon class="audit-tip"
                title="编辑保存后车辆将下架并重新进入平台审核" />
      <el-form label-width="100px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="车辆名称">
              <el-input v-model="form.title" placeholder="宝马 3系 2023款 325Li" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="车牌" required>
              <el-input v-model="form.plateNo" placeholder="沪A·D8888（唯一）" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="取车网点">
              <el-select v-model="form.storeId" style="width: 100%">
                <el-option v-for="s in stores" :key="s.id" :label="s.name" :value="s.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="城市编码">
              <el-input v-model="form.cityCode" placeholder="310100" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="品牌">
              <el-select v-model="form.brandId" clearable style="width: 100%">
                <el-option v-for="b in brands" :key="b.id" :label="b.name" :value="b.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="车型分类">
              <el-select v-model="form.category" style="width: 100%">
                <el-option label="经济" :value="1" />
                <el-option label="舒适" :value="2" />
                <el-option label="豪华" :value="3" />
                <el-option label="SUV" :value="4" />
                <el-option label="MPV" :value="5" />
                <el-option label="新能源" :value="6" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="座位数">
              <el-input-number v-model="form.seatNum" :min="1" :max="9" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="变速箱">
              <el-select v-model="form.gearbox" style="width: 100%">
                <el-option label="自动" :value="1" />
                <el-option label="手动" :value="2" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="能源">
              <el-select v-model="form.energy" style="width: 100%">
                <el-option label="汽油" :value="1" />
                <el-option label="纯电" :value="2" />
                <el-option label="混动" :value="3" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="日租金">
              <el-input-number v-model="form.dayPrice" :min="1" :step="50" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="押金">
              <el-input-number v-model="form.deposit" :min="0" :step="500" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="表显里程">
              <el-input-number v-model="form.mileage" :min="0" :step="1000" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排量/续航">
              <el-input v-model="form.displacement" placeholder="2.0T / CLTC 605km" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="标签">
              <el-input v-model="form.tags" placeholder="免费取消,不限里程" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="上牌日期">
              <el-date-picker v-model="form.registerDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="保险到期">
              <el-date-picker v-model="form.insuranceExpire" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="年检到期">
              <el-date-picker v-model="form.inspectExpire" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="封面图">
              <el-input v-model="form.coverImg" placeholder="图片地址，留空则按车型使用默认图" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="车辆描述">
              <el-input v-model="form.description" type="textarea" :rows="4"
                        placeholder="可点击列表中的「AI 文案」自动生成" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <el-alert type="info" :closable="false"
                title="发布或编辑后需平台审核，审核通过并上架后才会出现在租客端" />
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="calendarVisible" title="批量设置日历" width="440px">
      <el-form label-width="90px">
        <el-form-item label="车辆">{{ calendarCar?.title }}</el-form-item>
        <el-form-item label="日期区间">
          <el-date-picker v-model="calendarRange" type="daterange" value-format="YYYY-MM-DD"
                          style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="calendarForm.status" style="width: 100%">
            <el-option label="可租" :value="0" />
            <el-option label="不可租" :value="1" />
            <el-option label="维护中" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="当日价格">
          <el-input-number v-model="calendarForm.price" :min="0" :step="50" style="width: 100%"
                           placeholder="留空则沿用原价" />
        </el-form-item>
        <el-alert type="info" :closable="false" title="已被订单占用的日期不会被覆盖" />
      </el-form>
      <template #footer>
        <el-button @click="calendarVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingCalendar" @click="submitCalendar">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'

const STATUS = { 0: '下架', 1: '上架', 2: '维护中' }
const AUDIT = { 0: '待审核', 1: '已通过', 2: '已驳回' }

const cars = ref([])
const loading = ref(false)
const status = ref(null)
const keyword = ref('')
const page = ref(1)
const size = 10
const total = ref(0)
const stores = ref([])
const brands = ref([])

const formVisible = ref(false)
const saving = ref(false)
const form = reactive({})

const calendarVisible = ref(false)
const calendarCar = ref(null)
const calendarRange = ref([])
const calendarForm = reactive({ status: 3, price: null })
const savingCalendar = ref(false)

function resetForm() {
  Object.assign(form, {
    id: null, title: '', storeId: stores.value[0]?.id || null, cityCode: '310100',
    brandId: null, seriesId: null, category: 1, plateNo: '', seatNum: 5, gearbox: 1,
    energy: 1, displacement: '', dayPrice: 199, deposit: 1000, mileage: 0,
    registerDate: null, insuranceExpire: null, inspectExpire: null,
    coverImg: '', description: '', tags: '免费取消,含基础保险'
  })
}

async function load() {
  loading.value = true
  try {
    const data = await api('/api/merchant/cars', {
      query: { page: page.value, size, status: status.value ?? '', keyword: keyword.value }
    })
    cars.value = data.records || []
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

function openCreate() {
  resetForm()
  formVisible.value = true
}

async function openEdit(row, ai = false) {
  try {
    // 车商专用详情：公开的 /api/cars/{id} 只返回已上架车且不含车牌，
    // 用它会导致下架 / 待审 / 被驳回的车打不开编辑，且每次保存都会清空车牌（R-03）
    const detail = await api(`/api/merchant/cars/${row.id}`)
    resetForm()
    Object.assign(form, {
      id: row.id,
      auditStatus: detail.auditStatus ?? row.auditStatus,
      auditRemark: detail.auditRemark ?? row.auditRemark,
      title: detail.title,
      storeId: detail.storeId,
      cityCode: detail.cityCode,
      brandId: detail.brandId || null,
      seriesId: detail.seriesId || null,
      category: detail.category || 1,
      plateNo: detail.plateNo || '',
      seatNum: detail.seatNum || 5,
      gearbox: detail.gearbox || 1,
      energy: detail.energy || 1,
      displacement: detail.displacement || '',
      dayPrice: Number(detail.dayPrice),
      deposit: Number(detail.deposit),
      mileage: detail.mileage || 0,
      registerDate: detail.registerDate ? String(detail.registerDate).slice(0, 10) : null,
      insuranceExpire: detail.insuranceExpire ? String(detail.insuranceExpire).slice(0, 10) : null,
      inspectExpire: detail.inspectExpire ? String(detail.inspectExpire).slice(0, 10) : null,
      coverImg: detail.coverImg || '',
      description: detail.description || '',
      tags: detail.tags || ''
    })
    formVisible.value = true
    if (ai) await generateDescription(row.id)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function submitForm() {
  if (!String(form.plateNo || '').trim()) {
    ElMessage.warning('请填写车牌号')
    return
  }
  saving.value = true
  try {
    const payload = {
      title: form.title,
      storeId: form.storeId,
      cityCode: form.cityCode,
      brandId: form.brandId,
      seriesId: form.seriesId,
      category: form.category,
      plateNo: form.plateNo,
      seatNum: form.seatNum,
      gearbox: form.gearbox,
      energy: form.energy,
      displacement: form.displacement,
      dayPrice: form.dayPrice,
      deposit: form.deposit,
      mileage: form.mileage,
      registerDate: form.registerDate,
      insuranceExpire: form.insuranceExpire,
      inspectExpire: form.inspectExpire,
      coverImg: form.coverImg,
      description: form.description,
      tags: form.tags
    }
    if (form.id) {
      await api(`/api/merchant/cars/${form.id}`, { method: 'PUT', body: payload })
      ElMessage.success('已保存，等待平台重新审核')
    } else {
      await api('/api/merchant/cars', { method: 'POST', body: payload })
      ElMessage.success('已提交，等待平台审核')
    }
    formVisible.value = false
    load()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function changeStatus(row, value) {
  try {
    await api(`/api/merchant/cars/${row.id}/status`, { method: 'PUT', body: { status: value } })
    ElMessage.success('状态已更新')
    load()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function openCalendar(row) {
  calendarCar.value = row
  calendarRange.value = []
  calendarForm.status = 3
  calendarForm.price = null
  calendarVisible.value = true
}

async function submitCalendar() {
  if (!calendarRange.value || calendarRange.value.length !== 2) {
    ElMessage.warning('请选择日期区间')
    return
  }
  savingCalendar.value = true
  try {
    const data = await api(`/api/merchant/cars/${calendarCar.value.id}/calendar`, {
      method: 'POST',
      body: {
        from: calendarRange.value[0],
        to: calendarRange.value[1],
        status: calendarForm.status,
        price: calendarForm.price
      }
    })
    ElMessage.success(`已更新 ${data.updated ?? 0} 天`)
    calendarVisible.value = false
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    savingCalendar.value = false
  }
}

async function aiDescription(row) {
  try {
    await openEdit(row, true)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function generateDescription(carId) {
  try {
    const data = await api('/api/merchant/ai/description', { method: 'POST', body: { carId } })
    form.description = data.text || form.description
    ElMessage.success('文案已生成，可直接修改后保存')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(async () => {
  try {
    const profile = await api('/api/merchant/profile')
    stores.value = profile.stores || []
  } catch {
    stores.value = []
  }
  try {
    brands.value = await api('/api/public/brands')
  } catch {
    brands.value = []
  }
  if (stores.value.length) form.cityCode = stores.value[0].cityCode || '310100'
  load()
})
</script>

<style scoped>
.audit-tip {
  margin-bottom: 12px;
}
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
