<template>
  <div>
    <div class="toolbar">
      <h3 class="page-title">AI 知识库</h3>
      <div class="filters">
        <el-button @click="load">刷新</el-button>
        <el-button type="primary" @click="openCreate">新增文档</el-button>
      </div>
    </div>

    <el-card shadow="never" class="block">
      <el-table :data="docs" v-loading="loading" empty-text="还没有知识库文档">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
        <el-table-column prop="category" label="分类" width="100" />
        <el-table-column prop="version" label="版本" width="80" />
        <el-table-column prop="chunkCount" label="分块数" width="90" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : row.status === 2 ? 'danger' : 'warning'">
              {{ STATUS[row.status] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170">
          <template #default="{ row }">{{ short(row.updateTime || row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190">
          <template #default="{ row }">
            <el-button size="small" @click="rebuild(row)">重建向量</el-button>
            <el-button size="small" type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card shadow="never">
      <template #header><span>召回测试</span></template>
      <div class="search-row">
        <el-input v-model="question" placeholder="例如：押金多久能退？" style="width: 420px"
                  @keyup.enter="searchTest" />
        <el-input-number v-model="topK" :min="1" :max="10" style="width: 120px" />
        <el-button type="primary" :loading="searching" @click="searchTest">检索</el-button>
        <span class="muted">需要配置 DASHSCOPE_API_KEY 并安装 chromadb</span>
      </div>
      <el-empty v-if="searchDone && !hits.length" description="没有命中片段" />
      <div v-for="(h, i) in hits" :key="i" class="hit">
        <div class="hit-head">
          <el-tag size="small">资料 {{ i + 1 }}</el-tag>
          <span class="source">{{ h.source }}</span>
          <span class="muted">距离 {{ h.distance }}</span>
        </div>
        <div class="hit-content">{{ h.content }}</div>
      </div>
    </el-card>

    <el-dialog v-model="createVisible" title="新增知识库文档" width="640px">
      <el-form label-width="80px">
        <el-form-item label="标题">
          <el-input v-model="form.title" placeholder="押金与退改规则" />
        </el-form-item>
        <el-row :gutter="10">
          <el-col :span="12">
            <el-form-item label="分类">
              <el-select v-model="form.category" style="width: 100%">
                <el-option label="流程" value="流程" />
                <el-option label="押金" value="押金" />
                <el-option label="保险" value="保险" />
                <el-option label="违章" value="违章" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="版本">
              <el-input v-model="form.version" placeholder="v1" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="正文">
          <el-input v-model="form.content" type="textarea" :rows="12"
                    placeholder="支持 Markdown 纯文本，系统会自动切分为 500 字左右的分块" />
        </el-form-item>
      </el-form>
      <el-alert type="info" :closable="false"
                title="保存后会自动重建整个向量索引；未配置 Embedding Key 时仅保存原文，可稍后重建" />
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitCreate">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api'

const STATUS = { 0: '待处理', 1: '已入库', 2: '失败' }
const docs = ref([])
const loading = ref(false)
const createVisible = ref(false)
const saving = ref(false)
const form = reactive({ title: '', category: '押金', version: 'v1', content: '' })

const question = ref('')
const topK = ref(4)
const hits = ref([])
const searching = ref(false)
const searchDone = ref(false)

const short = (v) => (v ? String(v).replace('T', ' ').slice(0, 19) : '')

async function load() {
  loading.value = true
  try {
    const data = await api('/api/admin/kb/docs', { query: { page: 1, size: 100 } })
    docs.value = data.records || []
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.title = ''
  form.category = '押金'
  form.version = 'v1'
  form.content = ''
  createVisible.value = true
}

async function submitCreate() {
  if (!form.title.trim() || !form.content.trim()) {
    ElMessage.warning('标题与正文不能为空')
    return
  }
  saving.value = true
  try {
    const data = await api('/api/admin/kb/docs', { method: 'POST', body: form })
    if (data.warning) {
      ElMessage.warning(data.warning)
    } else {
      ElMessage.success(`已保存并入库，共 ${data.chunks} 个分块`)
    }
    createVisible.value = false
    load()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function rebuild(row) {
  try {
    await ElMessageBox.confirm(`确认重建《${row.title}》的分块与向量？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  try {
    const data = await api(`/api/admin/kb/${row.id}/rebuild`, { method: 'POST' })
    ElMessage.success(`重建完成，共 ${data.chunks} 个分块`)
    load()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确认删除《${row.title}》？向量库将同步清理。`, '危险操作', { type: 'warning' })
  } catch {
    return
  }
  try {
    const data = await api(`/api/admin/kb/${row.id}`, { method: 'DELETE' })
    ElMessage.success(data.vectorDeleted ? '已删除' : (data.warning || '数据库已删除'))
    load()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function searchTest() {
  if (!question.value.trim()) {
    ElMessage.warning('请输入测试问题')
    return
  }
  searching.value = true
  searchDone.value = false
  try {
    const data = await api('/api/admin/kb/search-test', {
      method: 'POST',
      body: { question: question.value, topK: topK.value }
    })
    hits.value = data.hits || []
    searchDone.value = true
  } catch (e) {
    ElMessage.error(e.message)
    hits.value = []
    searchDone.value = true
  } finally {
    searching.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.filters {
  display: flex;
  gap: 8px;
}
.block {
  margin-bottom: 16px;
}
.search-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}
.hit {
  border-top: 1px solid #f2f6fc;
  padding: 10px 0;
}
.hit-head {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
}
.source {
  font-weight: 600;
}
.hit-content {
  color: #606266;
  font-size: 13px;
  line-height: 1.7;
  margin-top: 6px;
}
</style>
