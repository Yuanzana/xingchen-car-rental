<template>
  <div class="orders-page">
    <div class="page-shell">
      <div class="orders-head">
        <div>
          <h1>我的订单</h1>
          <p>查看租期、费用、合同与状态时间线</p>
        </div>
        <el-button @click="load">刷新订单</el-button>
      </div>

      <div class="status-tabs">
        <button v-for="tab in tabs" :key="tab.value"
                :class="['status-tab', { active: statusFilter === tab.value }]"
                @click="statusFilter = tab.value">
          {{ tab.label }}
          <span v-if="countOf(tab.value)">{{ countOf(tab.value) }}</span>
        </button>
      </div>

      <div v-loading="loading" class="order-list">
        <article v-for="row in filteredOrders" :key="row.orderNo" class="order-card">
          <div class="order-top">
            <span class="order-no">订单号 {{ row.orderNo }}</span>
            <el-tag size="small" :type="tagType(row.status)">{{ STATUS[row.status] || row.status }}</el-tag>
          </div>
          <div class="order-body">
            <router-link :to="`/cars/${row.carId}`" class="order-img">
              <img :src="carImage({ title: row.carTitle, coverImg: row.carCover, category: row.carCategory })"
                   :alt="row.carTitle" loading="lazy" />
            </router-link>
            <div class="order-info">
              <h3>{{ row.carTitle }}</h3>
              <p class="order-date">{{ fmt(row.startTime) }} 至 {{ fmt(row.endTime) }}</p>
              <p class="order-meta">共 {{ row.rentDays }} 天 · 下单时间 {{ fmt(row.createTime) }}</p>
            </div>
            <div class="order-amount">
              <b>¥{{ row.totalAmount }}</b>
              <span>押金 ¥{{ row.depositAmount }}</span>
            </div>
          </div>
          <div class="order-actions">
            <el-button size="small" @click="openDetail(row)">订单详情</el-button>
            <el-button v-if="row.status === 10" size="small" type="primary" :loading="paying === row.orderNo"
                       @click="pay(row)">立即支付</el-button>
            <el-button v-if="row.status === 10" size="small" @click="openChange(row)">改期</el-button>
            <el-button v-if="row.status === 10 || row.status === 20" size="small" @click="cancel(row)">取消</el-button>
            <el-button v-if="row.status === 20 || row.status === 30" size="small" @click="openRenew(row)">续租</el-button>
            <el-button v-if="[20, 30, 40, 50].includes(row.status)" size="small" @click="openContract(row)">合同</el-button>
            <el-button v-if="row.status === 50" size="small" type="success" @click="openReview(row)">评价</el-button>
          </div>
        </article>

        <el-empty v-if="!loading && !filteredOrders.length"
                  description="当前分类暂无订单，去首页挑选一辆车吧" />
      </div>
    </div>

    <el-drawer v-model="detailVisible" title="订单详情" size="480px">
      <template v-if="current">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="订单号">{{ current.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="车辆">{{ current.carTitle }}</el-descriptions-item>
          <el-descriptions-item label="租期">{{ fmt(current.startTime) }} ~ {{ fmt(current.endTime) }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ current.statusLabel }}</el-descriptions-item>
          <el-descriptions-item label="租金">¥{{ current.rentAmount }}</el-descriptions-item>
          <el-descriptions-item label="保险">¥{{ current.insuranceAmount }}</el-descriptions-item>
          <el-descriptions-item label="押金">¥{{ current.depositAmount }}（还车解冻）</el-descriptions-item>
          <el-descriptions-item label="应付合计">¥{{ current.totalAmount }}</el-descriptions-item>
          <el-descriptions-item v-if="current.pickupTime" label="实际取车">{{ fmt(current.pickupTime) }}</el-descriptions-item>
          <el-descriptions-item v-if="current.returnTime" label="实际还车">{{ fmt(current.returnTime) }}</el-descriptions-item>
          <el-descriptions-item v-if="current.returnMileage" label="还车里程">{{ current.returnMileage }} km</el-descriptions-item>
          <el-descriptions-item v-if="current.cancelReason" label="取消原因">{{ current.cancelReason }}</el-descriptions-item>
        </el-descriptions>
        <h4 class="timeline-title">状态时间线</h4>
        <el-timeline>
          <el-timeline-item v-for="(t, i) in current.timeline || []" :key="i"
                            :timestamp="fmt(t.createTime)" placement="top">
            {{ t.reason || (STATUS[t.toStatus] || '状态更新') }}
            <span class="muted"> · {{ t.operatorType }}</span>
          </el-timeline-item>
        </el-timeline>
      </template>
    </el-drawer>

    <el-dialog v-model="contractVisible" title="电子合同" width="640px">
      <pre class="contract">{{ contract?.content }}</pre>
      <div v-if="contract && contract.status === 0" class="sign-row">
        <el-input v-model="signName" placeholder="请输入签署人姓名" style="width: 220px" />
        <el-button type="primary" @click="sign">签署合同</el-button>
      </div>
      <el-alert v-else-if="contract?.signTime" type="success" :closable="false"
                :title="`已由 ${contract.signName} 于 ${fmt(contract.signTime)} 签署`" />
      <template #footer><el-button @click="contractVisible = false">关闭</el-button></template>
    </el-dialog>

    <el-dialog v-model="reviewVisible" title="评价本次租车" width="460px">
      <el-form label-width="70px">
        <el-form-item label="车辆">{{ reviewOrder?.carTitle }}</el-form-item>
        <el-form-item label="评分">
          <el-rate v-model="reviewForm.score" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="reviewForm.content" type="textarea" :rows="4"
                    placeholder="说说车况、取还车体验…" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" @click="submitReview">提交评价</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="renewVisible" title="续租" width="460px">
      <el-form label-width="90px">
        <el-form-item label="当前还车">{{ fmt(renewOrder?.endTime) }}</el-form-item>
        <el-form-item label="新的还车时间">
          <el-date-picker v-model="renewEnd" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss"
                          :disabled-date="(d) => d.getTime() < Date.now() - 86400000"
                          style="width: 100%" @change="previewRenew" />
        </el-form-item>
      </el-form>
      <div v-if="renewQuote" class="renew-quote">
        <div class="renew-row"><span>日租金</span><b>¥{{ renewQuote.dayPrice }}</b></div>
        <div class="renew-row"><span>新增天数</span><b>{{ renewQuote.extraDays }} 天</b></div>
        <div class="renew-row"><span>租金</span><b>¥{{ renewQuote.rentAmount }}</b></div>
        <div class="renew-row"><span>保险</span><b>¥{{ renewQuote.insuranceAmount }}</b></div>
        <div class="renew-row total"><span>应付合计</span><b>¥{{ renewQuote.payableAmount }}</b></div>
      </div>
      <el-alert v-if="renewError" type="error" :closable="false" :title="renewError" />
      <el-alert v-else-if="renewQuote && !renewQuote.available" type="warning" :closable="false" title="该时间段已被预订，请换个还车时间" />
      <el-alert v-else-if="renewQuote" type="info" :closable="false" title="确认后将立即从钱包扣除上述费用，押金不变" />
      <template #footer>
        <el-button @click="renewVisible = false">取消</el-button>
        <el-button type="primary" :loading="renewing" :disabled="!renewQuote || !renewQuote.available" @click="submitRenew">
          确认续租
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="changeVisible" title="订单改期" width="420px">
      <el-form label-width="90px">
        <el-form-item label="当前租期">{{ short(changeOrder?.startTime) }} ~ {{ short(changeOrder?.endTime) }}</el-form-item>
        <el-form-item label="新租期">
          <el-date-picker v-model="changeRange" type="daterange" value-format="YYYY-MM-DD"
                          start-placeholder="取车" end-placeholder="还车" style="width: 100%" />
        </el-form-item>
        <el-alert type="info" :closable="false" title="改期会释放原档期并重新占位，金额按当前租金重算" />
      </el-form>
      <template #footer>
        <el-button @click="changeVisible = false">取消</el-button>
        <el-button type="primary" @click="submitChange">确认改期</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'
import { carImage } from '../utils/images'

const STATUS = {
  10: '待支付', 20: '待取车', 30: '租用中', 40: '待还车',
  50: '已完成', 60: '已取消', 70: '退款中', 80: '已退款', 90: '异常'
}
const tabs = [
  { label: '全部', value: 'all' },
  { label: '待支付', value: 10 },
  { label: '待取车', value: 20 },
  { label: '租用中', value: 30 },
  { label: '已完成', value: 50 },
  { label: '已取消', value: 60 }
]

const orders = ref([])
const loading = ref(false)
const paying = ref('')
const statusFilter = ref('all')
const detailVisible = ref(false)
const current = ref(null)
const contractVisible = ref(false)
const contract = ref(null)
const contractOrderNo = ref('')
const signName = ref('')
const reviewVisible = ref(false)
const reviewOrder = ref(null)
const reviewForm = reactive({ score: 5, content: '' })
const renewVisible = ref(false)
const renewOrder = ref(null)
const renewEnd = ref('')
const renewQuote = ref(null)
const renewError = ref('')
const renewing = ref(false)
const changeVisible = ref(false)
const changeOrder = ref(null)
const changeRange = ref([])

const short = (v) => (v ? String(v).replace('T', ' ').slice(5, 16) : '')
const fmt = (v) => (v ? String(v).replace('T', ' ').slice(0, 19) : '')
const tagType = (s) => (s === 10 ? 'warning' : s === 20 ? 'primary' : s === 50 ? 'success' : s >= 60 ? 'info' : 'danger')

const filteredOrders = computed(() => {
  if (statusFilter.value === 'all') return orders.value
  return orders.value.filter((o) => o.status === statusFilter.value)
})

function countOf(value) {
  if (value === 'all') return orders.value.length
  return orders.value.filter((o) => o.status === value).length
}

async function load() {
  loading.value = true
  try {
    orders.value = await api('/api/orders/my', { query: { limit: 50 } })
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function openDetail(row) {
  try {
    current.value = await api(`/api/orders/${row.orderNo}`)
    detailVisible.value = true
  } catch (e) {
    ElMessage.error(e.message)
  }
}

/** 支付会扣租金并冻结押金，先让用户确认金额；进行中的订单按钮显示加载状态，避免重复提交 */
async function pay(row) {
  if (paying.value) return
  try {
    await ElMessageBox.confirm(
      `确认支付订单 ${row.orderNo}？应付 ¥${row.totalAmount}，另需冻结押金 ¥${row.depositAmount}（还车后解冻）。`,
      '确认支付',
      { confirmButtonText: '确认支付', cancelButtonText: '暂不支付', type: 'warning' }
    )
  } catch {
    return
  }
  paying.value = row.orderNo
  try {
    await api(`/api/orders/${row.orderNo}/pay`, { method: 'POST', body: { payType: 1 } })
    ElMessage.success('支付成功')
    load()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    paying.value = ''
  }
}

async function cancel(row) {
  try {
    await ElMessageBox.confirm(`确认取消订单 ${row.orderNo}？已支付订单将原路退款并解冻押金。`, '提示', { type: 'warning' })
  } catch {
    return
  }
  try {
    await api(`/api/orders/${row.orderNo}/cancel`, { method: 'PUT', body: { reason: '用户取消' } })
    ElMessage.success('已取消')
    load()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function openContract(row) {
  try {
    contract.value = await api(`/api/orders/${row.orderNo}/contract`)
    contractOrderNo.value = row.orderNo
    signName.value = ''
    contractVisible.value = true
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function sign() {
  if (!signName.value.trim()) {
    ElMessage.warning('请输入签署人姓名')
    return
  }
  try {
    contract.value = await api(`/api/orders/${contractOrderNo.value}/contract/sign`, {
      method: 'POST',
      body: { signName: signName.value }
    })
    ElMessage.success('签署成功')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function openReview(row) {
  reviewOrder.value = row
  reviewForm.score = 5
  reviewForm.content = ''
  reviewVisible.value = true
}

async function submitReview() {
  try {
    await api(`/api/orders/${reviewOrder.value.orderNo}/review`, {
      method: 'POST',
      body: { score: reviewForm.score, content: reviewForm.content }
    })
    ElMessage.success('评价已提交')
    reviewVisible.value = false
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function openRenew(row) {
  renewOrder.value = row
  const d = new Date(String(row.endTime).replace(' ', 'T'))
  d.setDate(d.getDate() + 1)
  const pad = (n) => String(n).padStart(2, '0')
  renewEnd.value = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T10:00:00`
  renewQuote.value = null
  renewError.value = ''
  renewVisible.value = true
  previewRenew()
}

/** 续租前先试算：展示新增天数与应付金额，用户确认后再真正扣款（R-06） */
async function previewRenew() {
  renewQuote.value = null
  renewError.value = ''
  if (!renewEnd.value || !renewOrder.value) return
  try {
    renewQuote.value = await api(`/api/orders/${renewOrder.value.orderNo}/renew/preview`, {
      method: 'POST',
      body: { endTime: renewEnd.value }
    })
  } catch (e) {
    renewError.value = e.message
  }
}

async function submitRenew() {
  if (!renewQuote.value) return
  renewing.value = true
  try {
    await api(`/api/orders/${renewOrder.value.orderNo}/renew`, {
      method: 'PUT',
      body: { endTime: renewEnd.value }
    })
    ElMessage.success('续租成功')
    renewVisible.value = false
    load()
  } catch (e) {
    ElMessage.error(e.message)
    previewRenew()
  } finally {
    renewing.value = false
  }
}

function openChange(row) {
  changeOrder.value = row
  changeRange.value = [String(row.startTime).slice(0, 10), String(row.endTime).slice(0, 10)]
  changeVisible.value = true
}

async function submitChange() {
  if (!changeRange.value || changeRange.value.length !== 2) {
    ElMessage.warning('请选择新租期')
    return
  }
  try {
    await api(`/api/orders/${changeOrder.value.orderNo}/change-time`, {
      method: 'PUT',
      body: {
        startTime: `${changeRange.value[0]}T10:00:00`,
        endTime: `${changeRange.value[1]}T10:00:00`
      }
    })
    ElMessage.success('改期成功，金额已重算')
    changeVisible.value = false
    load()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(load)
</script>

<style scoped>
.orders-page {
  background: var(--bg-soft);
  min-height: calc(100vh - 64px);
  padding-bottom: 56px;
}
.orders-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 34px 0 20px;
}
.orders-head h1 {
  font-size: 30px;
  font-weight: 500;
  letter-spacing: 0.5px;
}
.orders-head p {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
}
.status-tabs {
  display: flex;
  gap: 4px;
  padding: 0 0 2px;
  border-bottom: 1px solid var(--line);
  overflow-x: auto;
}
.status-tab {
  position: relative;
  padding: 12px 16px;
  border: none;
  background: transparent;
  color: var(--muted);
  font-size: 14px;
  cursor: pointer;
  white-space: nowrap;
}
.status-tab span {
  margin-left: 5px;
  padding: 1px 6px;
  border-radius: 100px;
  background: var(--bg-soft);
  color: var(--muted-2);
  font-size: 11px;
}
.status-tab.active {
  color: var(--ink);
  font-weight: 600;
}
.status-tab.active::after {
  content: '';
  position: absolute;
  left: 16px;
  right: 16px;
  bottom: -1px;
  height: 3px;
  border-radius: 3px 3px 0 0;
  background: var(--brand-strong);
}
.order-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  margin-top: 18px;
  min-height: 180px;
}
.order-card {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
  overflow: hidden;
  transition: box-shadow 0.25s, transform 0.25s;
}
.order-card:hover {
  box-shadow: var(--shadow-sm);
  transform: translateY(-2px);
}
.order-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 18px;
  background: #fafbfc;
  border-bottom: 1px solid var(--line);
}
.order-no {
  color: var(--muted);
  font-size: 12px;
  letter-spacing: 0.3px;
}
.order-body {
  display: grid;
  grid-template-columns: 150px 1fr auto;
  gap: 18px;
  align-items: center;
  padding: 16px 18px;
}
.order-img {
  height: 92px;
  border-radius: 6px;
  overflow: hidden;
  background: #f3f5f8;
}
.order-img img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.order-info h3 {
  font-size: 16px;
  font-weight: 600;
}
.order-date {
  margin-top: 8px;
  color: var(--text);
  font-size: 13px;
}
.order-meta {
  margin-top: 6px;
  color: var(--muted-2);
  font-size: 12px;
}
.order-amount {
  text-align: right;
  padding-left: 18px;
  border-left: 1px dashed var(--line);
}
.order-amount b {
  display: block;
  font-size: 24px;
  font-weight: 700;
}
.order-amount span {
  display: block;
  margin-top: 5px;
  color: var(--muted-2);
  font-size: 11px;
}
.order-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
  padding: 12px 18px;
  border-top: 1px solid var(--line);
}
.timeline-title {
  margin: 20px 0 12px;
  font-size: 14px;
}
.renew-quote {
  background: #fafafa;
  border-radius: 8px;
  padding: 10px 14px;
  margin-bottom: 12px;
}
.renew-row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: var(--text-2, #666);
  line-height: 26px;
}
.renew-row b {
  color: #1f2937;
}
.renew-row.total {
  border-top: 1px solid var(--line);
  margin-top: 4px;
  padding-top: 4px;
  font-size: 14px;
}
.renew-row.total b {
  color: var(--primary, #c8102e);
  font-size: 16px;
}
.contract {
  white-space: pre-wrap;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.8;
  background: #fafafa;
  padding: 14px;
  border-radius: 8px;
  max-height: 420px;
  overflow-y: auto;
}
.sign-row {
  display: flex;
  gap: 10px;
  margin-top: 12px;
}

@media (max-width: 768px) {
  .orders-head {
    align-items: flex-start;
    flex-direction: column;
    padding-top: 24px;
  }
  .order-body {
    grid-template-columns: 110px 1fr;
  }
  .order-amount {
    grid-column: 1 / -1;
    text-align: left;
    border-left: none;
    border-top: 1px dashed var(--line);
    padding: 10px 0 0;
  }
  .order-amount b {
    display: inline;
    font-size: 20px;
  }
  .order-amount span {
    display: inline;
    margin-left: 10px;
  }
  .order-actions {
    justify-content: flex-start;
  }
  .order-actions .el-button {
    margin-left: 0;
  }
}
</style>
