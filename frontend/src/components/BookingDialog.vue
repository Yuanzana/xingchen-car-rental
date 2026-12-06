<template>
  <el-dialog :model-value="modelValue" title="确认租期与费用" width="580px"
             @update:model-value="(v) => emit('update:modelValue', v)">
    <div v-if="car" class="book-wrap">
      <div class="book-car">
        <img :src="carImage(car)" :alt="car.title" />
        <div class="book-car-info">
          <h3>{{ car.title }}</h3>
          <p>{{ car.seatNum }} 座 · {{ car.storeName || '上海门店' }}</p>
          <div class="book-car-price">¥{{ car.dayPrice }}<i>/天</i></div>
        </div>
      </div>

      <el-form label-position="top" class="book-form">
        <el-form-item label="取还时间">
          <el-date-picker v-model="form.range" type="daterange" value-format="YYYY-MM-DD"
                          start-placeholder="取车" end-placeholder="还车" style="width: 100%" />
        </el-form-item>
        <el-form-item label="保险套餐">
          <el-select v-model="form.insuranceId" clearable placeholder="不购买额外保险" style="width: 100%">
            <el-option v-for="i in insurances" :key="i.id" :value="i.id"
                       :label="`${i.name}（¥${i.price}/天）`" />
          </el-select>
        </el-form-item>
        <el-button size="small" :loading="quoting" @click="preview">重新试算</el-button>
      </el-form>

      <div v-if="quote" class="quote-grid">
        <div class="quote-cell">
          <span>租期</span>
          <b>{{ quote.days }} 天</b>
        </div>
        <div class="quote-cell">
          <span>租金</span>
          <b>¥{{ quote.rentAmount }}</b>
        </div>
        <div class="quote-cell">
          <span>保险</span>
          <b>¥{{ quote.insuranceAmount }}</b>
        </div>
        <div class="quote-cell total">
          <span>应付合计</span>
          <b>¥{{ quote.totalAmount }}</b>
        </div>
      </div>
      <div v-if="quote" class="quote-foot">
        <span>另需冻结押金 ¥{{ quote.depositAmount }}</span>
        <span>还车验车后自动解冻，不计入消费</span>
      </div>
      <el-alert v-if="quote" type="info" :closable="false" show-icon
                :title="`支付时钱包可用余额需 ≥ ¥${needBalance}（租金 + 押金冻结），押金在还车后解冻`" />
    </div>
    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">确认下单并支付</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'
import { carImage } from '../utils/images'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  car: { type: Object, default: null },
  initialRange: { type: Array, default: () => [] },
  initialInsuranceId: { type: [Number, String], default: null }
})
const emit = defineEmits(['update:modelValue', 'success'])

const form = reactive({ range: [], insuranceId: null })
const quote = ref(null)
const quoting = ref(false)
const submitting = ref(false)
const insurances = ref([])

/** 支付要求：先扣租金再冻结押金，所以余额必须 ≥ 应付 + 押金（R-18） */
const needBalance = computed(() => {
  if (!quote.value) return 0
  const total = Number(quote.value.totalAmount) || 0
  const deposit = Number(quote.value.depositAmount) || 0
  return (total + deposit).toFixed(2)
})

const pad = (n) => String(n).padStart(2, '0')
const fmt = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

function defaultRange() {
  const a = new Date()
  a.setDate(a.getDate() + 1)
  const b = new Date(a)
  b.setDate(a.getDate() + 2)
  return [fmt(a), fmt(b)]
}

function reset() {
  form.range = props.initialRange?.length === 2 ? [...props.initialRange] : defaultRange()
  form.insuranceId = props.initialInsuranceId || null
  quote.value = null
}

function payload() {
  return {
    carId: props.car.id,
    startTime: `${form.range[0]}T10:00:00`,
    endTime: `${form.range[1]}T10:00:00`,
    insuranceId: form.insuranceId || null
  }
}

async function preview() {
  if (!form.range || form.range.length !== 2) {
    ElMessage.warning('请选择租期')
    return
  }
  quoting.value = true
  try {
    quote.value = await api('/api/orders/preview', { method: 'POST', body: payload() })
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    quoting.value = false
  }
}

async function submit() {
  if (!form.range || form.range.length !== 2) {
    ElMessage.warning('请选择租期')
    return
  }
  submitting.value = true
  try {
    const order = await api('/api/orders', { method: 'POST', body: payload() })
    emit('update:modelValue', false)
    emit('success')
    try {
      await ElMessageBox.confirm(
        `订单 ${order.orderNo} 已创建，应付 ¥${order.totalAmount}，是否立即支付？`,
        '下单成功',
        { confirmButtonText: '立即支付', cancelButtonText: '稍后支付', type: 'success' }
      )
    } catch {
      ElMessage.info('订单已保留 30 分钟，可在订单页支付')
      return
    }
    await api(`/api/orders/${order.orderNo}/pay`, { method: 'POST', body: { payType: 1 } })
    ElMessage.success('支付成功，可在订单页查看取车凭证')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    submitting.value = false
  }
}

watch(() => props.modelValue, (v) => {
  if (v) {
    reset()
    preview()
  }
})

onMounted(async () => {
  try {
    insurances.value = await api('/api/public/insurance')
  } catch {
    insurances.value = []
  }
})
</script>

<style scoped>
.book-wrap {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.book-car {
  display: flex;
  gap: 14px;
  align-items: center;
  padding: 12px;
  border-radius: 8px;
  background: var(--bg-soft);
}
.book-car img {
  width: 112px;
  height: 74px;
  border-radius: 6px;
  object-fit: cover;
  flex-shrink: 0;
}
.book-car-info h3 {
  font-size: 15px;
  font-weight: 600;
}
.book-car-info p {
  margin-top: 4px;
  color: var(--muted);
  font-size: 12px;
}
.book-car-price {
  margin-top: 6px;
  font-size: 20px;
  font-weight: 700;
}
.book-car-price i {
  color: var(--muted-2);
  font-size: 11px;
  font-style: normal;
}
.book-form :deep(.el-form-item) {
  margin-bottom: 10px;
}
.quote-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 1px;
  background: var(--line);
  border: 1px solid var(--line);
  border-radius: 6px;
  overflow: hidden;
}
.quote-cell {
  background: #fff;
  padding: 12px;
}
.quote-cell span {
  display: block;
  color: var(--muted-2);
  font-size: 11px;
}
.quote-cell b {
  display: block;
  margin-top: 5px;
  font-size: 15px;
  font-weight: 600;
}
.quote-cell.total {
  background: var(--bg-warm);
}
.quote-cell.total b {
  color: var(--brand-deep);
  font-size: 20px;
}
.quote-foot {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  color: var(--muted-2);
  font-size: 11px;
}
@media (max-width: 640px) {
  .quote-grid {
    grid-template-columns: repeat(2, 1fr);
  }
  .book-car img {
    width: 90px;
    height: 62px;
  }
}
</style>
