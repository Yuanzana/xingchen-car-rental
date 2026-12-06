<template>
  <div class="apply-page">
    <div class="page-shell">
      <div class="apply-head">
        <div>
          <h1>车商入驻</h1>
          <p>提交资质信息，平台审核通过后即可发布车辆、处理订单</p>
        </div>
      </div>

      <el-card v-if="status" shadow="never" class="status-card">
        <div class="status-row">
          <div>
            <div class="status-title">{{ status.name }}</div>
            <div class="status-desc">提交时间 {{ short(status.createTime) }}</div>
          </div>
          <el-tag :type="statusType">{{ AUDIT[status.auditStatus] || '待审核' }}</el-tag>
        </div>
        <!-- 审核通过分支是兜底：后端在审核通过时已让旧 token 失效，正常情况下本页请求会 401 并跳到登录页；
             只有旧 token 仍然有效时才会走到这里，此时角色还是租客，必须重新登录才能进入车商端 -->
        <el-alert v-if="status.auditStatus === 2" type="error" :closable="false" show-icon
                  :title="`驳回原因：${status.auditRemark || '资质信息不完整'}，可在下方修改后重新提交`" />
        <el-alert v-else-if="status.auditStatus === 1" type="success" :closable="false" show-icon
                  title="资质已通过。当前登录仍是无车商权限的旧会话，请重新登录后进入车商工作台">
          <el-button size="small" type="primary" @click="relogin">重新登录</el-button>
        </el-alert>
        <el-alert v-else type="info" :closable="false" show-icon title="资料审核中，通常 1 个工作日内完成" />
      </el-card>

      <el-card v-if="!status || status.auditStatus === 2" shadow="never" class="form-card">
        <template #header><span>{{ status ? '修改并重新提交' : '入驻资料' }}</span></template>
        <el-form label-width="110px" class="apply-form">
          <el-form-item label="车商名称" required>
            <el-input v-model="form.name" maxlength="50" placeholder="如：星辰汽车服务（上海）有限公司" />
          </el-form-item>
          <el-form-item label="营业执照号" required>
            <el-input v-model="form.licenseNo" maxlength="50" placeholder="统一社会信用代码" />
          </el-form-item>
          <el-form-item label="法人姓名" required>
            <el-input v-model="form.legalPerson" maxlength="30" placeholder="法定代表人" />
          </el-form-item>
          <el-form-item label="联系电话" required>
            <el-input v-model="form.contactPhone" maxlength="20" placeholder="用于审核联络" />
          </el-form-item>
          <el-form-item label="所在城市">
            <el-input v-model="form.cityCode" maxlength="20" placeholder="城市编码，上海 310100" />
          </el-form-item>
          <el-form-item label="办公地址">
            <el-input v-model="form.address" maxlength="255" placeholder="门店 / 办公地址" />
          </el-form-item>
          <el-form-item label="车商简介">
            <el-input v-model="form.intro" type="textarea" :rows="3" maxlength="1000" show-word-limit
                      placeholder="车队规模、服务范围、特色等" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="submitting" @click="submit">
              {{ status ? '重新提交审核' : '提交入驻申请' }}
            </el-button>
          </el-form-item>
        </el-form>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api, clearToken, clearUser } from '../api'

const router = useRouter()

const AUDIT = { 0: '待审核', 1: '已通过', 2: '已驳回' }
const status = ref(null)
const submitting = ref(false)
const form = reactive({
  name: '', licenseNo: '', legalPerson: '', contactPhone: '',
  cityCode: '310100', address: '', intro: ''
})

const short = (v) => (v ? String(v).replace('T', ' ').slice(0, 19) : '')
const statusType = ref('warning')

async function load() {
  try {
    const data = await api('/api/merchant/profile')
    const merchant = data?.merchant
    if (merchant && merchant.auditStatus != null) {
      status.value = merchant
      statusType.value = merchant.auditStatus === 1 ? 'success' : merchant.auditStatus === 2 ? 'danger' : 'warning'
      // 被驳回时把原资料带回表单，便于修改
      if (merchant.auditStatus === 2) {
        Object.assign(form, {
          name: merchant.name || '',
          licenseNo: merchant.licenseNo || '',
          legalPerson: merchant.legalPerson || '',
          contactPhone: merchant.contactPhone || '',
          cityCode: merchant.cityCode || '310100',
          address: merchant.address || '',
          intro: merchant.intro || ''
        })
      }
    }
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function submit() {
  if (!form.name.trim()) return ElMessage.warning('请填写车商名称')
  if (!form.licenseNo.trim()) return ElMessage.warning('请填写营业执照号')
  if (!form.legalPerson.trim()) return ElMessage.warning('请填写法人姓名')
  if (!form.contactPhone.trim()) return ElMessage.warning('请填写联系电话')
  submitting.value = true
  try {
    await api('/api/merchant/apply', { method: 'POST', body: { ...form } })
    ElMessage.success('已提交，等待平台审核')
    await load()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    submitting.value = false
  }
}

/** 审核通过后角色已变为车商，但当前 token 里还是旧角色（后端已让其失效），重新登录后才能进入车商端 */
function relogin() {
  clearToken()
  clearUser()
  router.push('/login')
}

onMounted(load)
</script>

<style scoped>
.apply-page {
  background: var(--bg-soft);
  min-height: calc(100vh - 64px);
  padding-bottom: 56px;
}
.apply-head {
  padding: 34px 0 20px;
}
.apply-head h1 {
  font-size: 30px;
  font-weight: 500;
}
.apply-head p {
  margin-top: 8px;
  color: var(--text-2, #666);
  font-size: 14px;
}
.status-card {
  margin-bottom: 16px;
}
.status-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.status-title {
  font-size: 18px;
  font-weight: 500;
}
.status-desc {
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-2, #888);
}
.form-card {
  max-width: 720px;
}
.apply-form {
  max-width: 640px;
}
</style>
