<template>
  <div class="wallet-page">
    <div class="page-shell">
      <div class="wallet-head">
        <div>
          <h1>我的钱包</h1>
          <p>余额、押金冻结与每一笔流水都清晰可查</p>
        </div>
        <el-button @click="load">刷新</el-button>
      </div>

      <div class="wallet-grid">
        <div class="balance-card">
          <div class="balance-label">可用余额</div>
          <div class="balance-value">¥{{ balance.balance ?? '0.00' }}</div>
          <div class="balance-frozen">冻结押金 ¥{{ balance.frozen ?? '0.00' }} · 还车后自动解冻</div>
          <div class="balance-tip">押金冻结不参与消费，取消/还车后原路解冻</div>
        </div>

        <div class="wallet-side">
          <div class="side-item">
            <span>累计充值</span>
            <b>¥{{ rechargeTotal }}</b>
          </div>
          <div class="side-item">
            <span>累计提现</span>
            <b>¥{{ withdrawTotal }}</b>
          </div>
          <div class="side-item">
            <span>流水笔数</span>
            <b>{{ flows.length }}</b>
          </div>
        </div>
      </div>

      <el-card shadow="never" class="operation-card">
        <template #header><span>模拟充值 / 提现</span></template>
        <div class="operation-row">
          <div class="quick-amounts">
            <button v-for="amount in [500, 1000, 3000, 5000]" :key="amount" @click="quick(amount)">
              + ¥{{ amount }}
            </button>
          </div>
          <div class="custom-row">
            <el-input-number v-model="custom" :min="1" :step="100" style="width: 160px" />
            <el-button type="primary" :loading="loading" @click="recharge(custom)">充值</el-button>
            <el-button :loading="loading" @click="withdraw(custom)">提现</el-button>
          </div>
          <span class="muted">演示环境直接入账 / 出账，不接真实支付</span>
        </div>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="toolbar" style="margin: 0">
            <span>钱包流水</span>
            <span class="muted">最近 30 条</span>
          </div>
        </template>
        <el-table :data="flows" v-loading="loading" empty-text="暂无流水">
          <el-table-column label="时间" width="170">
            <template #default="{ row }">{{ short(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="类型" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.amount >= 0 ? 'success' : 'warning'">{{ typeLabel(row.type) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="金额" width="120">
            <template #default="{ row }">
              <span :class="row.amount >= 0 ? 'in' : 'out'">{{ row.amount >= 0 ? '+' : '' }}{{ row.amount }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="balanceAfter" label="余额" width="120" />
          <el-table-column prop="remark" label="说明" min-width="180" />
        </el-table>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api } from '../api'

const balance = ref({})
const flows = ref([])
const custom = ref(1000)
const loading = ref(false)

const TYPES = { 1: '充值', 2: '支付', 3: '退款', 4: '冻结', 5: '解冻', 6: '提现' }
const typeLabel = (t) => TYPES[t] || '其他'
const short = (v) => (v ? String(v).replace('T', ' ').slice(0, 19) : '')

const rechargeTotal = computed(() => sumByType(1))
const withdrawTotal = computed(() => Math.abs(sumByType(6)))

function sumByType(type) {
  return flows.value
    .filter((f) => f.type === type)
    .reduce((acc, f) => acc + Number(f.amount || 0), 0)
    .toFixed(2)
}

async function load() {
  loading.value = true
  try {
    const [b, f] = await Promise.all([
      api('/api/wallet'),
      api('/api/wallet/flows', { query: { limit: 30 } })
    ])
    balance.value = b || {}
    flows.value = f || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function quick(amount) {
  custom.value = amount
  recharge(amount)
}

async function recharge(amount) {
  if (!amount || amount <= 0) {
    ElMessage.warning('充值金额必须大于 0')
    return
  }
  loading.value = true
  try {
    balance.value = await api('/api/wallet/recharge', { method: 'POST', body: { amount } })
    ElMessage.success(`充值 ¥${amount} 成功`)
    load()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function withdraw(amount) {
  if (!amount || amount <= 0) {
    ElMessage.warning('提现金额必须大于 0')
    return
  }
  loading.value = true
  try {
    balance.value = await api('/api/wallet/withdraw', { method: 'POST', body: { amount } })
    ElMessage.success(`提现 ¥${amount} 成功（演示）`)
    load()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.wallet-page {
  background: var(--bg-soft);
  min-height: calc(100vh - 64px);
  padding-bottom: 56px;
}
.wallet-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 34px 0 20px;
}
.wallet-head h1 {
  font-size: 30px;
  font-weight: 500;
}
.wallet-head p {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
}
.wallet-grid {
  display: grid;
  grid-template-columns: 1.6fr 1fr;
  gap: 16px;
  margin-bottom: 16px;
}
.balance-card {
  position: relative;
  overflow: hidden;
  border-radius: 10px;
  padding: 26px 28px;
  background: linear-gradient(120deg, #121c27 0%, #1c2a3a 62%, #2b3a4d 100%);
  color: #fff;
}
.balance-card::after {
  content: '';
  position: absolute;
  right: -40px;
  top: -50px;
  width: 200px;
  height: 200px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(250, 190, 0, 0.26), transparent 65%);
}
.balance-label {
  color: rgba(255, 255, 255, 0.6);
  font-size: 13px;
}
.balance-value {
  margin-top: 8px;
  font-size: 42px;
  font-weight: 600;
  letter-spacing: 1px;
}
.balance-frozen {
  margin-top: 10px;
  color: var(--brand-strong);
  font-size: 13px;
}
.balance-tip {
  margin-top: 18px;
  color: rgba(255, 255, 255, 0.42);
  font-size: 12px;
}
.wallet-side {
  display: grid;
  grid-template-rows: repeat(3, 1fr);
  gap: 10px;
}
.side-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 20px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
}
.side-item span {
  color: var(--muted);
  font-size: 13px;
}
.side-item b {
  font-size: 20px;
  font-weight: 600;
}
.operation-card {
  margin-bottom: 16px;
}
.operation-row {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}
.quick-amounts {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.quick-amounts button {
  height: 34px;
  padding: 0 14px;
  border: 1px solid var(--line);
  border-radius: 4px;
  background: #fff;
  color: var(--text);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.quick-amounts button:hover {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-deep);
}
.custom-row {
  display: flex;
  gap: 8px;
  align-items: center;
}
.in {
  color: var(--success);
  font-weight: 600;
}
.out {
  color: var(--brand-deep);
  font-weight: 600;
}

@media (max-width: 900px) {
  .wallet-grid {
    grid-template-columns: 1fr;
  }
  .wallet-side {
    grid-template-columns: repeat(3, 1fr);
    grid-template-rows: none;
  }
  .side-item {
    flex-direction: column;
    align-items: flex-start;
    gap: 6px;
    padding: 14px 16px;
  }
}

@media (max-width: 640px) {
  .wallet-head {
    align-items: flex-start;
    flex-direction: column;
    padding-top: 24px;
  }
  .balance-card {
    padding: 22px;
  }
  .balance-value {
    font-size: 34px;
  }
  .wallet-side {
    grid-template-columns: 1fr;
  }
  .custom-row {
    flex-wrap: wrap;
  }
}
</style>
