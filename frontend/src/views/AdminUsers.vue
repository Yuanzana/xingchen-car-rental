<template>
  <div>
    <div class="toolbar">
      <h3 class="page-title">用户管理</h3>
      <div class="filters">
        <el-select v-model="role" clearable placeholder="全部角色" style="width: 130px" @change="search">
          <el-option label="租客" value="CUSTOMER" />
          <el-option label="车商" value="MERCHANT" />
          <el-option label="管理员" value="ADMIN" />
        </el-select>
        <el-input v-model="keyword" placeholder="用户名 / 昵称" clearable style="width: 180px"
                  @keyup.enter="search" />
        <el-button @click="search">查询</el-button>
      </div>
    </div>

    <el-card shadow="never">
      <el-table :data="users" v-loading="loading">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="username" label="用户名" width="130" />
        <el-table-column prop="nickname" label="昵称" width="130" />
        <el-table-column prop="phone" label="手机号" width="130" />
        <el-table-column label="角色" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.role === 'ADMIN' ? 'danger' : row.role === 'MERCHANT' ? 'warning' : 'primary'">
              {{ ROLE[row.role] || row.role }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="实名" width="90">
          <template #default="{ row }">{{ AUTH[row.authStatus] || '未提交' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">
              {{ row.status === 1 ? '正常' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="170">
          <template #default="{ row }">{{ short(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="200">
          <template #default="{ row }">
            <el-button v-if="row.role !== 'ADMIN'" size="small"
                       :type="row.status === 1 ? 'danger' : 'success'"
                       @click="toggle(row)">{{ row.status === 1 ? '禁用' : '启用' }}</el-button>
            <el-button size="small" @click="resetPwd(row)">重置密码</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination layout="prev, pager, next" :total="total" :page-size="size"
                       :current-page="page" @current-change="changePage" />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'

const ROLE = { CUSTOMER: '租客', MERCHANT: '车商', ADMIN: '管理员' }
const AUTH = { 0: '未提交', 1: '待审核', 2: '已通过', 3: '已驳回' }
const users = ref([])
const loading = ref(false)
const role = ref(null)
const keyword = ref('')
const page = ref(1)
const size = 10
const total = ref(0)

const short = (v) => (v ? String(v).replace('T', ' ').slice(0, 19) : '')

async function load() {
  loading.value = true
  try {
    const data = await api('/api/admin/users', {
      query: { page: page.value, size, role: role.value || '', keyword: keyword.value }
    })
    users.value = data.records || []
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

async function toggle(row) {
  const next = row.status === 1 ? 0 : 1
  try {
    await ElMessageBox.confirm(
      `确认${next === 1 ? '启用' : '禁用'}用户 ${row.username}？`,
      '提示', { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await api(`/api/admin/users/${row.id}/status`, { method: 'PUT', body: { status: next } })
    ElMessage.success('已更新')
    load()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function resetPwd(row) {
  let password = ''
  try {
    const res = await ElMessageBox.prompt(
      `为用户 ${row.username} 设置新密码（留空则由系统生成随机密码）`, '重置密码', {
        inputPattern: /^$|^.{6,32}$/,
        inputErrorMessage: '密码长度 6-32 位，或留空由系统生成'
      })
    password = res.value || ''
  } catch {
    return
  }
  try {
    const data = await api(`/api/admin/users/${row.id}/password`, { method: 'PUT', body: { password } })
    if (data?.generated) {
      await ElMessageBox.alert(`新密码：${data.password}\n仅显示这一次，请立即复制并告知用户。`,
        '密码已重置', { confirmButtonText: '我已复制', type: 'success' })
    } else {
      ElMessage.success('密码已重置')
    }
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(load)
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
