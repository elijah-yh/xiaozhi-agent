<script setup>
import { computed, nextTick, onMounted, ref, watch } from 'vue'

const STORAGE_KEY = 'xiaozhi_ui_sessions_v1'

const quickPrompts = [
  {
    title: 'AI 分导诊',
    desc: '最近总是头晕、头痛，应该挂哪个科室？',
    text: '我最近总是头晕、头痛，应该挂哪个科室？'
  },
  {
    title: '查询号源',
    desc: '查一下神经内科明天上午有没有号源',
    text: '帮我查一下神经内科明天上午有没有号源。'
  },
  {
    title: '预约挂号',
    desc: '我想预约神经内科，需要提供哪些信息？',
    text: '我想预约神经内科门诊，需要提供哪些信息？'
  },
  {
    title: '医院信息',
    desc: '请问北京协和医院的院区地址和门诊时间？',
    text: '请问北京协和医院的院区地址和门诊时间？'
  }
]

function createMemoryId() {
  return Date.now() + Math.floor(Math.random() * 1000)
}

function createSession() {
  const memoryId = createMemoryId()
  return {
    memoryId,
    title: '新对话',
    messages: []
  }
}

function loadSessions() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) {
      const parsed = JSON.parse(raw)
      if (Array.isArray(parsed) && parsed.length > 0) {
        return parsed
      }
    }
  } catch {
    // 忽略损坏的本地缓存
  }
  return [createSession()]
}

const sessions = ref(loadSessions())
const activeMemoryId = ref(sessions.value[0].memoryId)
const inputText = ref('')
const loading = ref(false)
const messagesEl = ref(null)
const inputEl = ref(null)
let abortController = null

const currentSession = computed(
  () => sessions.value.find((s) => s.memoryId === activeMemoryId.value) || sessions.value[0]
)

watch(
  sessions,
  (val) => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(val))
    } catch {
      // 忽略存储超限
    }
  },
  { deep: true }
)

async function scrollToBottom() {
  await nextTick()
  if (messagesEl.value) {
    messagesEl.value.scrollTop = messagesEl.value.scrollHeight
  }
}

function startNewSession() {
  if (loading.value) stopStreaming()
  const session = createSession()
  sessions.value.unshift(session)
  activeMemoryId.value = session.memoryId
  inputText.value = ''
  nextTick(() => inputEl.value?.focus())
}

function selectSession(memoryId) {
  if (loading.value) stopStreaming()
  activeMemoryId.value = memoryId
  scrollToBottom()
}

function deleteSession(memoryId) {
  // 同步删后端 MongoDB 里的会话记忆（失败静默忽略，不影响本地删除）
  fetch(`/xiaozhi/memory/${memoryId}`, { method: 'DELETE' }).catch(() => {})
  if (sessions.value.length === 1) {
    const fresh = createSession()
    sessions.value = [fresh]
    activeMemoryId.value = fresh.memoryId
    return
  }
  const idx = sessions.value.findIndex((s) => s.memoryId === memoryId)
  if (idx === -1) return
  sessions.value.splice(idx, 1)
  if (activeMemoryId.value === memoryId) {
    activeMemoryId.value = sessions.value[0].memoryId
  }
}

function stopStreaming() {
  if (abortController) {
    abortController.abort()
    abortController = null
  }
  loading.value = false
}

function autoResize() {
  const el = inputEl.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = `${Math.min(el.scrollHeight, 160)}px`
}

async function sendMessage(presetText) {
  const text = (presetText ?? inputText.value).trim()
  if (!text || loading.value) return

  const session = currentSession.value
  if (session.messages.length === 0) {
    session.title = text.length > 16 ? `${text.slice(0, 16)}...` : text
  }

  session.messages.push({
    role: 'user',
    content: text
  })
  session.messages.push({
    role: 'assistant',
    content: '',
    error: false
  })
  const assistantMsg = session.messages[session.messages.length - 1]

  inputText.value = ''
  nextTick(autoResize)
  await scrollToBottom()

  loading.value = true
  abortController = new AbortController()

  try {
    const response = await fetch('/xiaozhi/chat', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        memoryId: session.memoryId,
        message: text
      }),
      signal: abortController.signal
    })

    if (!response.ok) {
      const errBody = await response.text().catch(() => '')
      throw new Error(
        errBody
          ? `后端返回状态码 ${response.status}：${errBody.slice(0, 200)}`
          : `后端返回状态码 ${response.status}（请确认后端 http://localhost:8080 已启动）`
      )
    }

    if (!response.body) {
      assistantMsg.content = await response.text()
      return
    }

    const reader = response.body.getReader()
    const decoder = new TextDecoder('utf-8')

    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      if (value) {
        assistantMsg.content += decoder.decode(value, { stream: true })
        await scrollToBottom()
      }
    }
    assistantMsg.content += decoder.decode()
    if (!assistantMsg.content.trim()) {
      assistantMsg.content = '（已收到空响应，请检查后端模型与 API Key 配置）'
    }
  } catch (err) {
    if (err.name === 'AbortError') {
      if (!assistantMsg.content) {
        assistantMsg.content = '（已停止生成）'
      }
    } else {
      assistantMsg.error = true
      assistantMsg.content = `请求失败：${err.message}\n请确认后端 Spring Boot 服务已启动（http://localhost:8080）并已配置 DASH_SCOPE_API_KEY / PINECONE_API_KEY。`
    }
  } finally {
    loading.value = false
    abortController = null
    await scrollToBottom()
  }
}

function handleKeydown(e) {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault()
    sendMessage()
  }
}

onMounted(() => {
  scrollToBottom()
})
</script>

<template>
  <div class="app-shell">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-icon">智</div>
        <div>
          <div class="brand-title">小辉辉智医云诊</div>
          <div class="brand-sub">北京协和医院 · 医疗版</div>
        </div>
      </div>

      <button class="new-chat-btn" @click="startNewSession">+ 新建问诊对话</button>

      <div class="session-list">
        <div
          v-for="session in sessions"
          :key="session.memoryId"
          class="session-item"
          :class="{ active: session.memoryId === activeMemoryId }"
          @click="selectSession(session.memoryId)"
        >
          <div class="session-meta">
            <div class="session-title">{{ session.title }}</div>
            <div class="session-id">会话 ID：{{ session.memoryId }}</div>
          </div>
          <button
            class="session-delete"
            title="删除会话"
            @click.stop="deleteSession(session.memoryId)"
          >
            ×
          </button>
        </div>
      </div>

      <div class="sidebar-footer">
        接口代理：<code>/xiaozhi/chat</code><br />
        后端地址：<code>http://localhost:8080</code>
      </div>
    </aside>

    <main class="chat-main">
      <header class="chat-header">
        <div>
          <h1>{{ currentSession.title }}</h1>
        </div>
        <div class="header-meta">
          <span class="status-dot"></span>
          <span>流式对话 · memoryId={{ currentSession.memoryId }}</span>
        </div>
      </header>

      <section ref="messagesEl" class="messages">
        <div v-if="currentSession.messages.length === 0" class="welcome">
          <div class="welcome-badge">AI 分导诊 · 挂号助手 · 健康咨询</div>
          <h2>你好，我是小辉辉智医云诊</h2>
          <p>
            我可以为你提供健康咨询、智能分导诊、号源查询以及预约/取消挂号服务。
            请选择下方快捷问题开始对话，或直接输入你的症状与需求。
          </p>
          <div class="quick-grid">
            <button
              v-for="item in quickPrompts"
              :key="item.title"
              class="quick-card"
              @click="sendMessage(item.text)"
            >
              <strong>{{ item.title }}</strong>
              <span>{{ item.desc }}</span>
            </button>
          </div>
        </div>

        <div
          v-for="(msg, index) in currentSession.messages"
          :key="index"
          class="msg-row"
          :class="[msg.role, { error: msg.error }]"
        >
          <div class="avatar">{{ msg.role === 'user' ? '我' : '智' }}</div>
          <div class="bubble">
            {{ msg.content }}<span
              v-if="
                loading &&
                msg.role === 'assistant' &&
                index === currentSession.messages.length - 1
              "
              class="cursor"
            ></span>
          </div>
        </div>
      </section>

      <footer class="composer-wrap">
        <div class="composer">
          <textarea
            ref="inputEl"
            v-model="inputText"
            rows="1"
            placeholder="请输入你的健康问题或挂号需求...（Enter 发送，Shift + Enter 换行）"
            @input="autoResize"
            @keydown="handleKeydown"
          ></textarea>
          <button v-if="loading" class="send-btn stop-btn" @click="stopStreaming">停止</button>
          <button
            v-else
            class="send-btn"
            :disabled="!inputText.trim()"
            @click="sendMessage()"
          >
            发送
          </button>
        </div>
        <div class="composer-hint">
          <span>医疗建议仅供参考，急危重症请及时就医或拨打 120。</span>
          <span>Vue 3 + Vite + Spring Boot 流式输出</span>
        </div>
      </footer>
    </main>
  </div>
</template>
