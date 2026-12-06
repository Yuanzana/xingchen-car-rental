<template>
  <div class="chat-page">
    <div class="page-shell">
      <div class="chat-head">
        <div>
          <h1>AI 助手</h1>
          <p>找车、查订单、查钱包、解答押金与退改规则</p>
        </div>
        <el-button class="mobile-history" @click="sessionDrawer = true">历史会话</el-button>
      </div>

      <div class="chat-layout">
        <aside class="session-panel">
          <div class="session-head">
            <b>历史会话</b>
            <el-button size="small" text @click="newChat">＋ 新对话</el-button>
          </div>
          <div class="session-list">
            <div v-for="s in sessions" :key="s.sessionId"
                 :class="['session', { active: s.sessionId === sessionId }]"
                 @click="useSession(s)">
              <div class="session-main">
                <div class="session-title">{{ s.title || '未命名会话' }}</div>
                <div class="session-meta">{{ short(s.updateTime || s.createTime) }} · {{ s.messageCount }} 条</div>
              </div>
              <button class="session-del" title="删除会话" @click.stop="removeSession(s)">×</button>
            </div>
            <el-empty v-if="!sessions.length" description="还没有历史会话" :image-size="64" />
          </div>
        </aside>

        <section class="chat-panel">
          <div class="chat-top">
            <div class="assistant-info">
              <span class="ai-avatar">AI</span>
              <div>
                <b>星辰租车助手</b>
                <span>在线 · 可查车辆 / 订单 / 钱包 / 政策</span>
              </div>
            </div>
            <span v-if="toolStatus" class="tool-pill">{{ toolStatus }}</span>
          </div>

          <div class="messages" ref="listRef">
            <div v-for="(m, i) in messages" :key="i" :class="['msg', m.role]">
              <span v-if="m.role === 'assistant'" class="msg-avatar">AI</span>
              <div class="bubble">
                <span v-if="m.content">{{ m.content }}</span>
                <span v-else class="typing">思考中…</span>
                <div v-if="m.cards && m.cards.length" class="cards">
                  <div v-for="c in m.cards" :key="c.carId" class="card" @click="$router.push(`/cars/${c.carId}`)">
                    <div class="card-title">{{ c.title }}</div>
                    <div class="card-price">¥{{ c.price }}/天</div>
                    <span class="card-link">查看详情 →</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <div class="quick-tips">
            <button @click="fill('我有哪些订单')">我的订单</button>
            <button @click="fill('我钱包还有多少钱')">查钱包</button>
            <button @click="fill('押金多久能退')">押金规则</button>
            <button @click="fill('明天上海取车，7 座，预算 500 以内有什么推荐？')">帮我选车</button>
          </div>

          <div class="input-row">
            <el-input v-model="input" type="textarea" :rows="2" resize="none"
                      placeholder="试试：明天上海取车，7 座，预算 500 以内有什么推荐？"
                      @keydown.enter.exact.prevent="send" :disabled="sending" />
            <el-button type="primary" :loading="sending" @click="send">发送</el-button>
          </div>
          <div class="input-tip">AI 生成内容仅供参考，订单与金额以业务接口为准</div>
        </section>
      </div>
    </div>

    <el-drawer v-model="sessionDrawer" title="历史会话" direction="rtl" size="82%">
      <div class="drawer-new">
        <el-button type="primary" style="width: 100%" @click="newChat">＋ 新对话</el-button>
      </div>
      <div v-for="s in sessions" :key="s.sessionId"
           :class="['session', { active: s.sessionId === sessionId }]"
           @click="useSession(s)">
        <div class="session-main">
          <div class="session-title">{{ s.title || '未命名会话' }}</div>
          <div class="session-meta">{{ short(s.updateTime || s.createTime) }} · {{ s.messageCount }} 条</div>
        </div>
        <button class="session-del" @click.stop="removeSession(s)">×</button>
      </div>
      <el-empty v-if="!sessions.length" description="还没有历史会话" />
    </el-drawer>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { chatStream, api } from '../api'

const GREETING = { role: 'assistant', content: '你好，我是星辰租车助手。可以帮你找车、查订单、查钱包，也能解答押金和退改规则。' }
const messages = ref([{ ...GREETING }])
const input = ref('')
const sending = ref(false)
const toolStatus = ref('')
const sessionId = ref('')
const listRef = ref(null)
const sessions = ref([])
const sessionDrawer = ref(false)
let streamAbort = null

/** 中断进行中的回复（切换会话 / 离开页面时调用） */
function stopStream() {
  sending.value = false
  if (streamAbort) streamAbort.abort()
}

function fill(text) {
  input.value = text
  send()
}

async function scrollBottom() {
  await nextTick()
  if (listRef.value) listRef.value.scrollTop = listRef.value.scrollHeight
}

async function loadSessions() {
  try {
    sessions.value = await api('/api/ai/sessions')
  } catch {
    sessions.value = []
  }
}

async function useSession(s) {
  stopStream()
  try {
    const history = await api(`/api/ai/sessions/${s.sessionId}/messages`)
    sessionId.value = s.sessionId
    const mapped = (history || [])
      .filter((m) => m.role === 'user' || m.role === 'assistant')
      .map((m) => ({ role: m.role, content: m.content }))
    messages.value = mapped.length ? mapped : [{ ...GREETING }]
    sessionDrawer.value = false
    scrollBottom()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function removeSession(s) {
  try {
    await ElMessageBox.confirm('确认删除该会话及全部消息？', '提示', { type: 'warning' })
  } catch {
    return
  }
  try {
    await api(`/api/ai/sessions/${s.sessionId}`, { method: 'DELETE' })
    if (sessionId.value === s.sessionId) newChat()
    loadSessions()
    ElMessage.success('已删除')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function newChat() {
  stopStream()
  sessionId.value = ''
  messages.value = [{ ...GREETING }]
  sessionDrawer.value = false
}

async function send() {
  const text = input.value.trim()
  if (!text || sending.value) return
  input.value = ''
  messages.value.push({ role: 'user', content: text })
  // 直接持有这条回复的对象：流式过程中可能切换会话，messages 会被整体替换，按下标访问会失效
  const reply = reactive({ role: 'assistant', content: '', cards: [] })
  messages.value.push(reply)
  const controller = new AbortController()
  streamAbort = controller
  sending.value = true
  scrollBottom()

  try {
    await chatStream({ sessionId: sessionId.value, message: text, cityCode: '310100' }, (event, data) => {
      if (event === 'meta') {
        sessionId.value = data.sessionId
      } else if (event === 'message') {
        reply.content += data.delta || ''
      } else if (event === 'tool') {
        toolStatus.value = data.status === 'running' ? `正在查询：${data.name}` : ''
      } else if (event === 'cards') {
        reply.cards = data
      } else if (event === 'error') {
        reply.content += `\n[${data.msg || '服务异常'}] 你可以稍后重试。`
      } else if (event === 'done') {
        toolStatus.value = ''
      }
      scrollBottom()
    }, { signal: controller.signal })
  } catch (e) {
    reply.content = `连接失败：${e.message}（可重试）`
  } finally {
    // 只在自己的请求上收尾：若中途切换了会话并已开始新的对话，sending 由新的请求管理
    if (streamAbort === controller) {
      streamAbort = null
      sending.value = false
    }
    // 被中断且没有收到内容：移除这条空回复，不留下"没有返回内容"
    if (controller.signal.aborted && !reply.content) {
      const index = messages.value.indexOf(reply)
      if (index >= 0) messages.value.splice(index, 1)
    } else if (!reply.content) {
      reply.content = '（没有返回内容）'
    }
    toolStatus.value = ''
    loadSessions()
  }
}

const short = (v) => (v ? String(v).replace('T', ' ').slice(0, 16) : '')

onMounted(loadSessions)
onBeforeUnmount(stopStream)
</script>

<style scoped>
.chat-page {
  background: var(--bg-soft);
  min-height: calc(100vh - 64px);
  padding-bottom: 32px;
}
.chat-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 30px 0 18px;
}
.chat-head h1 {
  font-size: 30px;
  font-weight: 500;
}
.chat-head p {
  margin-top: 8px;
  color: var(--muted);
  font-size: 13px;
}
.mobile-history {
  display: none;
}
.chat-layout {
  display: grid;
  grid-template-columns: 280px 1fr;
  gap: 16px;
  height: calc(100vh - 220px);
  min-height: 520px;
}
.session-panel,
.chat-panel {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 10px;
  overflow: hidden;
}
.session-panel {
  display: flex;
  flex-direction: column;
}
.session-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 16px 12px;
  border-bottom: 1px solid var(--line);
}
.session-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}
.session {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 11px 10px;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.2s;
}
.session:hover {
  background: var(--bg-soft);
}
.session.active {
  background: var(--brand-soft);
}
.session-main {
  flex: 1;
  min-width: 0;
}
.session-title {
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.session-meta {
  margin-top: 4px;
  color: var(--muted-2);
  font-size: 11px;
}
.session-del {
  border: none;
  background: transparent;
  color: var(--muted-2);
  font-size: 18px;
  line-height: 1;
  cursor: pointer;
  padding: 2px 5px;
  border-radius: 4px;
}
.session-del:hover {
  background: #fee;
  color: var(--danger);
}
.chat-panel {
  display: flex;
  flex-direction: column;
}
.chat-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
  border-bottom: 1px solid var(--line);
}
.assistant-info {
  display: flex;
  align-items: center;
  gap: 10px;
}
.ai-avatar,
.msg-avatar {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: var(--brand);
  color: var(--ink);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 700;
  flex-shrink: 0;
}
.assistant-info b {
  display: block;
  font-size: 14px;
}
.assistant-info span {
  display: block;
  margin-top: 2px;
  color: var(--muted-2);
  font-size: 11px;
}
.tool-pill {
  padding: 5px 10px;
  border-radius: 100px;
  background: var(--brand-soft);
  color: var(--brand-deep);
  font-size: 11px;
}
.messages {
  flex: 1;
  overflow-y: auto;
  padding: 18px;
  background: #fcfcfd;
}
.msg {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}
.msg.user {
  justify-content: flex-end;
}
.msg.user .bubble {
  background: var(--brand-soft);
  border-color: #ffe9b8;
  border-bottom-right-radius: 3px;
}
.bubble {
  max-width: 74%;
  padding: 11px 14px;
  border: 1px solid var(--line);
  border-radius: 8px;
  border-bottom-left-radius: 3px;
  background: #fff;
  color: var(--text);
  white-space: pre-wrap;
  line-height: 1.75;
  font-size: 14px;
}
.typing {
  color: var(--muted-2);
}
.cards {
  display: flex;
  gap: 8px;
  margin-top: 10px;
  flex-wrap: wrap;
}
.card {
  min-width: 150px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: var(--bg-warm);
  cursor: pointer;
  transition: border-color 0.2s, transform 0.2s;
}
.card:hover {
  border-color: var(--brand);
  transform: translateY(-2px);
}
.card-title {
  font-size: 13px;
  font-weight: 600;
}
.card-price {
  margin-top: 5px;
  color: var(--brand-deep);
  font-size: 13px;
  font-weight: 600;
}
.card-link {
  display: inline-block;
  margin-top: 6px;
  color: var(--muted-2);
  font-size: 11px;
}
.quick-tips {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  padding: 10px 18px 0;
}
.quick-tips button {
  padding: 5px 10px;
  border: 1px solid var(--line);
  border-radius: 100px;
  background: #fff;
  color: var(--muted);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.quick-tips button:hover {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand-deep);
}
.input-row {
  display: flex;
  gap: 10px;
  align-items: flex-end;
  padding: 12px 18px 6px;
}
.input-row :deep(.el-textarea__inner) {
  font-family: var(--font);
  font-size: 14px;
}
.input-row .el-button {
  height: 54px;
  width: 86px;
}
.input-tip {
  padding: 0 18px 12px;
  color: var(--muted-2);
  font-size: 11px;
}
.drawer-new {
  margin-bottom: 12px;
}

@media (max-width: 900px) {
  .mobile-history {
    display: inline-flex;
  }
  .chat-layout {
    grid-template-columns: 1fr;
    height: calc(100vh - 240px);
  }
  .session-panel {
    display: none;
  }
  .bubble {
    max-width: 86%;
  }
}
@media (max-width: 640px) {
  .chat-head {
    align-items: flex-start;
    flex-direction: column;
    padding-top: 22px;
  }
  .chat-layout {
    height: calc(100vh - 250px);
    min-height: 480px;
  }
  .input-row .el-button {
    width: 72px;
  }
}
</style>
