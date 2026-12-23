<template>
  <div class="hg-view my-digital-human-view">
    <header class="voice-page-head">
      <div>
        <h1>我的数字人</h1>
        <p>直接说话下达任务，数字人调用完整智能体能力完成工作，并实时语音回答你。</p>
      </div>
      <div class="head-actions">
        <el-tag v-if="modelLabel" size="small" type="info" effect="plain">{{ modelLabel }}</el-tag>
        <el-button @click="newConversation">新建会话</el-button>
        <el-button v-if="sessionId" type="primary" plain @click="openFullConversation">完整对话页</el-button>
      </div>
    </header>

    <div class="voice-layout" :class="{ 'is-conversation-hidden': !conversationVisible }">
      <section ref="stageCardRef" class="stage-card" :class="{ 'is-fullscreen': stageFullscreen }">
        <div class="stage-topline">
          <div class="stage-identity">
            <span class="identity-dot" :class="dhState" />
            <div>
              <strong>{{ activeProfile?.avatarName || activeProfile?.name || '肥鱼数字人' }}</strong>
              <small>{{ activeProfile?.voiceName || activeProfile?.voiceId || '默认音色' }} · {{ activeProfile?.ttsProvider || 'edge' }}</small>
            </div>
          </div>
          <div class="stage-topline-actions">
            <el-button v-if="!conversationVisible" size="small" plain @click="toggleConversation">
              显示对话{{ messages.length ? ` (${messages.length})` : '' }}
            </el-button>
            <el-tag :type="digitalHumanTagType" size="small" effect="light">{{ digitalHumanStateLabel }}</el-tag>
            <button
              type="button"
              class="stage-fullscreen-btn"
              :class="{ active: stageFullscreen }"
              :title="stageFullscreen ? '退出全屏' : '放大全屏'"
              :aria-label="stageFullscreen ? '退出全屏' : '放大全屏'"
              @click="toggleStageFullscreen"
            >
              <svg class="fs-enter" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <path d="M7.5 3.5H3.5v4M12.5 3.5h4v4M7.5 16.5h-4v-4M12.5 16.5h4v-4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                <path d="m3.8 3.8 4.3 4.3M16.2 3.8l-4.3 4.3M3.8 16.2l4.3-4.3M16.2 16.2l-4.3-4.3" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" />
              </svg>
              <svg class="fs-exit" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <path d="M7.5 7.5h-4v-4M12.5 7.5h4v-4M7.5 12.5h-4v4M12.5 12.5h4v4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                <path d="M3.8 3.8l4.3 4.3M16.2 3.8l-4.3 4.3M3.8 16.2l4.3-4.3M16.2 16.2l-4.3-4.3" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" />
              </svg>
            </button>
          </div>
        </div>

        <div class="stage-video-wrap" @click="resumePlayback" @dblclick="toggleStageFullscreen">
          <video ref="videoRef" class="stage-video" autoplay muted playsinline />
          <div v-if="dhState === 'connecting' || dhState === 'idle'" class="stage-overlay">
            <span class="stage-spinner" />
            <span>{{ dhState === 'connecting' ? '正在连接本地数字人…' : '正在准备数字人…' }}</span>
          </div>
          <div v-else-if="dhState === 'error'" class="stage-overlay error">
            <strong>数字人连接失败</strong>
            <span>{{ dhDetail || '请确认本地 OpenTalking 服务已经启动' }}</span>
            <el-button size="small" @click.stop="reconnect">重新连接</el-button>
          </div>
          <button v-if="needsPlaybackTap" type="button" class="resume-playback" @click.stop="resumePlayback">点击开启声音</button>
          <div v-if="dhSpeaking" class="speaking-badge"><span /><span /><span /> 数字人正在回答</div>
        </div>

        <div class="voice-console">
          <div class="voice-status-line">
            <span class="voice-dot" :class="{ active: listening || transcribing || streaming || dhSpeaking }" />
            <span>{{ statusLine }}</span>
          </div>

          <div v-if="voiceError" class="voice-error-tip">{{ voiceError }}</div>

          <div v-if="voiceDraft || draft" class="live-draft">
            <div class="live-draft-label">{{ voiceDraft ? '实时识别内容' : '待发送内容' }}</div>
            <p>{{ voiceDraft || draft }}</p>
            <el-button type="primary" size="small" :disabled="streaming || !canSend" @click="sendDraft">发送</el-button>
          </div>

          <div class="voice-controls">
            <button
              type="button"
              class="mic-orb"
              :class="{ listening, requesting, transcribing, thinking: streaming || dhSpeaking }"
              :disabled="!canUseVoice || transcribing"
              :aria-label="voiceModeActive ? '停止语音对话' : '开始语音对话'"
              @click="toggleVoiceConversation"
            >
              <svg v-if="!listening && !requesting" viewBox="0 0 24 24" aria-hidden="true">
                <rect x="8" y="3" width="8" height="12" rx="4" />
                <path d="M5 11a7 7 0 0 0 14 0M12 18v3M8.5 21h7" />
              </svg>
              <span v-else class="mic-stop-square" />
              <span v-if="listening" class="mic-level-ring" :style="{ transform: `scale(${1 + inputLevel / 180})` }" />
            </button>
            <div class="mic-copy">
              <strong>{{ voiceModeActive ? (listening ? '正在聆听' : voiceBusy ? '处理中…' : '准备继续聆听') : '点击开始语音对话' }}</strong>
              <span>{{ voiceModeActive ? '说出任务，停顿片刻继续说；说“发送”立即提交' : '麦克风采集 → 实时识别 → 智能体执行 → 数字人播报' }}</span>
              <small v-if="captureDeviceLabel">麦克风：{{ captureDeviceLabel }}</small>
            </div>
          </div>

          <div class="task-progress-bar">
            <span v-if="streaming || taskHint" class="task-live-label">{{ taskHint || '正在执行任务…' }}</span>
            <div class="text-composer">
              <el-input
                v-model="draft"
                type="textarea"
                :autosize="{ minRows: 1, maxRows: 4 }"
                resize="none"
                :disabled="streaming"
                placeholder="也可以直接输入任务，按 Enter 发送"
                @keydown.enter.exact.prevent="sendTyped"
              />
              <el-button type="primary" :loading="streaming" :disabled="!draft.trim() || streaming || !canSend" @click="sendTyped">发送</el-button>
            </div>
            <small class="permission-note">当前会话使用“完全访问”能力，可调用文件、知识库、MCP 与沙箱工具；敏感操作仍需你在完整对话页确认。</small>
          </div>
        </div>
      </section>

      <section v-show="conversationVisible" class="conversation-card">
        <div class="conversation-head">
          <div>
            <strong>对话记录</strong>
            <span>{{ sessionId ? '会话已连接，可继续追问或让数字人操作' : '开始说话后自动创建新会话' }}</span>
          </div>
          <div class="conversation-head-actions">
            <el-button v-if="controller" size="small" @click="cancelCurrent">停止任务</el-button>
            <button
              type="button"
              class="conversation-collapse-btn"
              title="隐藏对话记录"
              aria-label="隐藏对话记录"
              @click="toggleConversation"
            >
              <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <path d="M3.5 5h13M3.5 10h8M3.5 15h13" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
                <path d="m14 8 3 2-3 2" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
              </svg>
            </button>
          </div>
        </div>

        <div ref="messagesRef" class="conversation-scroll">
          <div v-if="!messages.length && !streaming" class="conversation-empty">
            <button
              type="button"
              class="empty-orb"
              :class="{ listening: listening || requesting }"
              :aria-label="voiceModeActive ? '停止语音对话' : '开始语音对话'"
              :title="voiceModeActive ? '停止语音对话' : '点击直接开始语音对话'"
              @click="toggleVoiceConversation"
            >
              <MiniCompanionAvatar :variant="activeCompanionVariant" :label="activeCompanionName" :speaking="dhSpeaking || listening" />
            </button>
            <h2>说出你想让数字人完成的工作</h2>
            <p>例如整理文档、查询资料、分析数据、生成方案，数字人会直接执行并汇报结果。</p>
          </div>

          <article v-for="message in messages" :key="message.id" class="voice-message" :class="message.role">
            <div v-if="message.role === 'assistant'" class="message-mark">
              <MiniCompanionAvatar :variant="activeCompanionVariant" :label="activeCompanionName" :speaking="message.speaking" />
            </div>
            <div class="message-content">
              <div v-if="message.role === 'assistant'" class="message-body markdown-body" v-html="renderMarkdown(message.content)" />
              <p v-else>{{ message.content }}</p>
              <small>{{ formatTime(message.timestamp) }}</small>
            </div>
          </article>

          <article v-if="streaming" class="voice-message assistant live">
            <div class="message-mark">
              <MiniCompanionAvatar :variant="activeCompanionVariant" :label="activeCompanionName" :speaking="true" />
            </div>
            <div class="message-content">
              <div v-if="taskHint" class="live-task-hint"><span class="mini-spinner" />{{ taskHint }}</div>
              <div v-if="liveText" class="message-body markdown-body" v-html="renderMarkdown(liveText, { streaming: true })" />
              <p v-else-if="!taskHint" class="thinking-placeholder">正在思考…</p>
            </div>
          </article>
        </div>

        <div v-if="confirmationNeeded" class="confirmation-banner">
          <span>当前任务需要人工确认，请到完整对话页处理。</span>
          <el-button size="small" type="primary" @click="openFullConversation">去处理</el-button>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { streamAgentChat, type AgentEventData, type StreamHandlers } from '@/api/agent'
import { getActiveDigitalHumanProfile, type ActiveDigitalHumanProfile } from '@/api/digitalHumanAdmin'
import { DigitalHumanClient, type DigitalHumanState } from '@/api/digitalHuman'
import { getModelConfig } from '@/api/model'
import { extractErrorMessage } from '@/api/request'
import { createSession, getSessionMeta } from '@/api/session'
import MiniCompanionAvatar from '@/components/MiniCompanionAvatar.vue'
import { registerVoiceInputAdapter, useVoiceInput } from '@/composables/voiceInput'
import { useAuthStore } from '@/stores/auth'
import { useMiniCompanion } from '@/composables/miniCompanion'
import { renderMarkdown } from '@/utils/markdown'
import { StreamingSpeechChunker } from '@/utils/streamingSpeech'

interface VoiceMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  timestamp: number
  speaking?: boolean
}

const router = useRouter()
const auth = useAuthStore()
const { activeCompanion } = useMiniCompanion()
const activeCompanionVariant = computed(() => activeCompanion.value?.variant || 'fatfish')
const activeCompanionName = computed(() => activeCompanion.value?.name || '肥鱼')

const canSend = computed(() => auth.hasPermi('agent:chat:send'))
const canUseVoice = computed(() => auth.hasPermi('chat:voice:transcribe'))

const SESSION_STORAGE_KEY = 'harness-my-digital-human-session'
const CONVERSATION_VISIBLE_KEY = 'harness-my-digital-human-conversation-visible'

function sessionStorageKey() {
  return `${SESSION_STORAGE_KEY}:${auth.username || 'anonymous'}`
}

function readStoredSessionId() {
  try {
    return localStorage.getItem(sessionStorageKey()) || ''
  } catch {
    return ''
  }
}

function storeSessionId(value: string) {
  try {
    localStorage.setItem(sessionStorageKey(), value)
    localStorage.removeItem(SESSION_STORAGE_KEY)
  } catch {
    // 本地存储不可用时仅保留当前会话。
  }
}

function clearStoredSessionId() {
  try {
    localStorage.removeItem(sessionStorageKey())
    localStorage.removeItem(SESSION_STORAGE_KEY)
  } catch {
    // ignore
  }
}

function readConversationVisible() {
  try {
    return localStorage.getItem(CONVERSATION_VISIBLE_KEY) !== '0'
  } catch {
    return true
  }
}

const activeProfile = ref<ActiveDigitalHumanProfile | null>(null)
const modelLabel = ref('')
const conversationVisible = ref(readConversationVisible())
const messages = ref<VoiceMessage[]>([])
const draft = ref('')
const voiceDraft = ref('')
const streaming = ref(false)
const liveText = ref('')
const taskHint = ref('')
const sessionId = ref(readStoredSessionId())
const validatedSessionId = ref('')
const confirmationNeeded = ref(false)
const controller = ref<AbortController | null>(null)
const messagesRef = ref<HTMLDivElement | null>(null)
const stageCardRef = ref<HTMLElement | null>(null)
const videoRef = ref<HTMLVideoElement | null>(null)
const stageFullscreen = ref(false)
const dhState = ref<DigitalHumanState>('idle')
const dhDetail = ref('')
const dhSpeaking = ref(false)
const needsPlaybackTap = ref(false)
const voiceModeActive = ref(false)
const fallbackSpeaking = ref(false)

const {
  listening,
  requesting,
  transcribing,
  error: voiceError,
  elapsedSeconds,
  inputLevel,
  captureDeviceLabel,
  startVoiceInput,
  stopVoiceInput,
  cancelVoiceInput,
} = useVoiceInput()

const voiceBusy = computed(
  () => listening.value || requesting.value || transcribing.value || streaming.value || dhSpeaking.value || fallbackSpeaking.value,
)

const digitalHumanStateLabel = computed(() => {
  if (dhState.value === 'speaking' || dhSpeaking.value) return '正在播报'
  if (dhState.value === 'connected') return '已连接'
  if (dhState.value === 'connecting') return '连接中'
  if (dhState.value === 'error') return '连接异常'
  return '准备中'
})

const digitalHumanTagType = computed<'success' | 'warning' | 'danger' | 'info'>(() => {
  if (dhState.value === 'error') return 'danger'
  if (dhState.value === 'connecting' || dhState.value === 'idle') return 'warning'
  if (dhState.value === 'speaking' || dhSpeaking.value) return 'success'
  return 'success'
})

const statusLine = computed(() => {
  if (requesting.value) return '正在请求麦克风权限…'
  if (listening.value) return `正在实时聆听 · ${elapsedSeconds.value} 秒`
  if (transcribing.value) return '正在识别语音内容…'
  if (streaming.value) return taskHint.value || '数字人正在执行任务…'
  if (dhSpeaking.value || fallbackSpeaking.value) return '数字人正在语音回答…'
  if (voiceModeActive.value) return '语音对话已开启，请继续说话'
  return '点击麦克风开始和数字人语音对话'
})

let unregisterAdapter: (() => void) | null = null
let resumeVoiceTimer: number | undefined
let idSeq = 0
let conversationRevision = 0
let speechGeneration = 0
let speechChunker: StreamingSpeechChunker | null = null
let ttsSending = false
let ttsInterruptNext = true
let ttsEverEnqueued = false
let ttsSpokenChars = 0
let ttsTruncationNotified = false
let fallbackSpeechQueueCount = 0
const ttsOutboundQueue: Array<{ text: string; generation: number }> = []
const MAX_TTS_CHARS = 2400

function newId(prefix: string) {
  idSeq += 1
  return `${prefix}-${Date.now()}-${idSeq}`
}

function formatTime(value: number) {
  return new Date(value).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}

function toggleConversation() {
  conversationVisible.value = !conversationVisible.value
  try {
    localStorage.setItem(CONVERSATION_VISIBLE_KEY, conversationVisible.value ? '1' : '0')
  } catch {
    // 本地存储不可用时仍保留当前页面的显隐选择。
  }
}

function syncStageFullscreen() {
  stageFullscreen.value = document.fullscreenElement === stageCardRef.value
}

async function toggleStageFullscreen() {
  const stage = stageCardRef.value
  if (!stage) return
  if (document.fullscreenElement === stage) {
    await document.exitFullscreen().catch(() => undefined)
    return
  }
  if (typeof stage.requestFullscreen === 'function') {
    try {
      await stage.requestFullscreen()
      return
    } catch {
      // 浏览器不允许全屏时使用页面内全屏样式兜底。
    }
  }
  stageFullscreen.value = !stageFullscreen.value
}

function onFullscreenKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && stageFullscreen.value && document.fullscreenElement !== stageCardRef.value) {
    stageFullscreen.value = false
  }
}

function toolLabel(name: string) {
  if (!name) return '工具'
  const labels: Record<string, string> = {
    execute_shell_command: '执行命令',
    run_shell: '执行命令',
    read_file: '读取文件',
    write_file: '写入文件',
    edit_file: '编辑文件',
    str_replace_editor: '编辑文件',
    web_search: '查询资料',
    web_fetch: '读取网页',
    knowledge_search: '检索知识库',
  }
  return labels[name] || name
}

function scrollConversation() {
  void nextTick(() => {
    const el = messagesRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

function scheduleResumeVoice(delay = 650) {
  window.clearTimeout(resumeVoiceTimer)
  if (!voiceModeActive.value || !canUseVoice.value || voiceError.value) return
  resumeVoiceTimer = window.setTimeout(() => {
    if (
      voiceModeActive.value &&
      !streaming.value &&
      !dhSpeaking.value &&
      !fallbackSpeaking.value &&
      !listening.value &&
      !requesting.value &&
      !transcribing.value &&
      !voiceError.value
    ) {
      startVoiceInput()
    }
  }, delay)
}

const dhClient = new DigitalHumanClient({
  onState(state, detail) {
    dhState.value = state
    dhDetail.value = detail || ''
  },
  onStream(stream) {
    const video = videoRef.value
    if (!video) return
    video.srcObject = stream
    void startMutedStreamPlayback()
  },
  onSpeakingChange(speaking) {
    dhSpeaking.value = speaking
    if (!speaking && fallbackSpeechQueueCount === 0) {
      const last = messages.value[messages.value.length - 1]
      if (last?.speaking) last.speaking = false
      scheduleResumeVoice()
    }
  },
})

async function startMutedStreamPlayback() {
  const video = videoRef.value
  if (!video) return
  video.muted = true
  try {
    await video.play()
    needsPlaybackTap.value = false
  } catch {
    needsPlaybackTap.value = true
  }
}

async function resumePlayback() {
  const video = videoRef.value
  if (!video) return
  video.muted = false
  try {
    await video.play()
    needsPlaybackTap.value = false
  } catch {
    video.muted = true
    try {
      await video.play()
    } catch {
      // The explicit sound button remains available.
    }
    needsPlaybackTap.value = true
  }
}

async function reconnect() {
  dhClient.close(false)
  try {
    await dhClient.connect()
  } catch {
    // 状态回调会展示错误。
  }
}

function toggleVoiceConversation() {
  if (!canUseVoice.value) {
    ElMessage.warning('当前账号没有语音识别权限')
    return
  }
  if (!canSend.value) {
    ElMessage.warning('当前账号没有发送消息权限')
    return
  }
  if (listening.value || requesting.value) {
    voiceModeActive.value = false
    stopVoiceInput()
    return
  }
  if (transcribing.value) return
  voiceModeActive.value = true
  void resumePlayback()
  if (!dhClient.connected) void dhClient.connect().catch(() => undefined)
  const started = startVoiceInput()
  if (started) ElMessage.success('语音对话已开启，说出任务后说“发送”即可提交')
}

async function ensureSession() {
  if (sessionId.value && validatedSessionId.value === sessionId.value) return sessionId.value
  if (sessionId.value) {
    try {
      await getSessionMeta(sessionId.value, { silent: true })
      validatedSessionId.value = sessionId.value
      return sessionId.value
    } catch {
      // 浏览器里残留了其他账号或已失效的会话 ID 时，自动丢弃并新建。
      sessionId.value = ''
      validatedSessionId.value = ''
      clearStoredSessionId()
    }
  }
  const created = await createSession('BYPASS')
  sessionId.value = created.sessionId
  validatedSessionId.value = sessionId.value
  storeSessionId(sessionId.value)
  return created.sessionId
}

function resetSpeechQueue() {
  speechGeneration += 1
  speechChunker = null
  ttsOutboundQueue.length = 0
  ttsInterruptNext = true
  ttsEverEnqueued = false
  ttsSpokenChars = 0
  ttsTruncationNotified = false
  fallbackSpeechQueueCount = 0
  fallbackSpeaking.value = false
  window.speechSynthesis?.cancel()
}

function enqueueSpeechChunk(text: string) {
  const normalized = text.trim()
  if (!normalized) return
  let chunk = normalized
  const remaining = MAX_TTS_CHARS - ttsSpokenChars
  if (remaining <= 0) {
    if (ttsTruncationNotified) return
    chunk = '其余详细内容请查看右侧对话记录。'
    ttsTruncationNotified = true
  } else if (chunk.length > remaining) {
    chunk = chunk.slice(0, remaining)
    if (!ttsTruncationNotified) {
      chunk += '。其余详细内容请查看右侧对话记录。'
      ttsTruncationNotified = true
    }
  }
  ttsSpokenChars += chunk.length
  ttsEverEnqueued = true
  ttsOutboundQueue.push({ text: chunk, generation: speechGeneration })
  void pumpSpeechQueue()
}

async function pumpSpeechQueue(): Promise<void> {
  if (ttsSending) return
  const item = ttsOutboundQueue.shift()
  if (!item) return
  if (item.generation !== speechGeneration) {
    if (ttsOutboundQueue.length) void pumpSpeechQueue()
    return
  }
  ttsSending = true
  const interrupt = ttsInterruptNext
  ttsInterruptNext = false
  try {
    await dhClient.speak(item.text, interrupt)
  } catch {
    if (item.generation === speechGeneration) fallbackSpeak(item.text)
  } finally {
    ttsSending = false
    if (ttsOutboundQueue.length) void pumpSpeechQueue()
  }
}

function fallbackSpeak(text: string) {
  if (!('speechSynthesis' in window)) {
    scheduleResumeVoice()
    return
  }
  fallbackSpeechQueueCount += 1
  fallbackSpeaking.value = true
  const utterance = new SpeechSynthesisUtterance(text)
  utterance.lang = 'zh-CN'
  const complete = () => {
    fallbackSpeechQueueCount = Math.max(0, fallbackSpeechQueueCount - 1)
    if (fallbackSpeechQueueCount === 0) {
      fallbackSpeaking.value = false
      const last = messages.value[messages.value.length - 1]
      if (last?.speaking) last.speaking = false
      scheduleResumeVoice()
    }
  }
  utterance.onend = complete
  utterance.onerror = complete
  window.speechSynthesis.speak(utterance)
}

function handleStreamEvent(data: AgentEventData) {
  if (data.type === 'TURN_WAITING' || data.type === 'REQUIRE_USER_CONFIRM' || data.type === 'INTERACTION.REQUESTED') {
    confirmationNeeded.value = true
    taskHint.value = '需要人工确认'
  } else if (data.type === 'TURN_FAILED') {
    taskHint.value = String(data.error || data.message || '任务执行失败')
  }
}

async function sendMessage(rawText: string) {
  const text = rawText.trim()
  if (!text || streaming.value) return
  if (!canSend.value) {
    ElMessage.warning('当前账号没有发送消息权限')
    return
  }
  if (listening.value || requesting.value || transcribing.value) {
    voiceModeActive.value = false
    cancelVoiceInput()
  }
  voiceDraft.value = ''
  draft.value = ''
  void resumePlayback()
  window.clearTimeout(resumeVoiceTimer)
  if (dhSpeaking.value || dhState.value === 'speaking') void dhClient.interrupt()
  resetSpeechQueue()
  const speechRunId = speechGeneration
  speechChunker = new StreamingSpeechChunker((chunk) => {
    if (speechRunId !== speechGeneration) return
    enqueueSpeechChunk(chunk)
  })

  messages.value.push({
    id: newId('user'),
    role: 'user',
    content: text,
    timestamp: Date.now(),
  })
  scrollConversation()

  streaming.value = true
  confirmationNeeded.value = false
  liveText.value = ''
  taskHint.value = '正在理解任务…'
  let responseText = ''
  let errorText = ''
  let finalized = false
  const ctrl = new AbortController()
  controller.value = ctrl
  const runRevision = conversationRevision

  const finalize = () => {
    if (finalized) return
    finalized = true
    streaming.value = false
    taskHint.value = ''
    liveText.value = ''
    controller.value = null
    if (runRevision !== conversationRevision) {
      speechChunker = null
      return
    }
    if (ctrl.signal.aborted) {
      resetSpeechQueue()
      void dhClient.interrupt()
      messages.value.push({
        id: newId('cancelled'),
        role: 'assistant',
        content: '任务已取消。',
        timestamp: Date.now(),
      })
      scrollConversation()
      scheduleResumeVoice(900)
      return
    }
    speechChunker?.finish()
    speechChunker = null
    const finalContent = responseText.trim()
    if (finalContent) {
      const assistantMessage: VoiceMessage = {
        id: newId('assistant'),
        role: 'assistant',
        content: finalContent,
        timestamp: Date.now(),
        speaking: ttsEverEnqueued || dhSpeaking.value || fallbackSpeaking.value,
      }
      messages.value.push(assistantMessage)
      scrollConversation()
      if (!ttsEverEnqueued) scheduleResumeVoice(700)
    } else if (errorText) {
      messages.value.push({
        id: newId('error'),
        role: 'assistant',
        content: `执行失败：${errorText}`,
        timestamp: Date.now(),
      })
      scrollConversation()
      scheduleResumeVoice(1100)
    } else {
      messages.value.push({
        id: newId('empty'),
        role: 'assistant',
        content: confirmationNeeded.value ? '这个操作需要你在完整对话页确认后才能继续。' : '任务已执行，模型没有返回可展示的文字。',
        timestamp: Date.now(),
      })
      scrollConversation()
      scheduleResumeVoice(900)
    }
  }

  try {
    const sid = await ensureSession()
    const handlers: StreamHandlers = {
      onEvent(_event, data) {
        handleStreamEvent(data)
      },
      onThinkingStart() {
        taskHint.value = '正在思考…'
      },
      onThinkingEnd() {
        if (streaming.value) taskHint.value = '正在整理结果…'
      },
      onDelta(delta) {
        responseText += delta
        liveText.value = responseText
        speechChunker?.feed(delta)
        scrollConversation()
      },
      onToolCall(name) {
        taskHint.value = `正在执行：${toolLabel(name)}`
      },
      onToolEnd() {
        if (streaming.value) taskHint.value = '工具执行完成，正在继续…'
      },
      onConfirm() {
        confirmationNeeded.value = true
        taskHint.value = '等待人工确认'
      },
      onMessageCompleted(data) {
        if (typeof data.text === 'string' && data.text.trim()) {
          const completed = data.text
          if (!responseText) {
            responseText = completed
            liveText.value = completed
            speechChunker?.feed(completed)
          } else if (completed.length > responseText.length && completed.startsWith(responseText)) {
            const suffix = completed.slice(responseText.length)
            responseText = completed
            liveText.value = completed
            speechChunker?.feed(suffix)
          }
        }
        taskHint.value = '回答已生成'
      },
      onDone() {
        finalize()
      },
      onError(error) {
        errorText = error instanceof Error ? error.message : String(error)
      },
    }
    await streamAgentChat({
      message: text,
      displayText: text,
      sessionId: sid,
      requestId: newId('voice-request'),
      signal: ctrl.signal,
      handlers,
    })
    finalize()
  } catch (error) {
    if (!ctrl.signal.aborted) errorText = extractErrorMessage(error)
    finalize()
  }
}

function sendDraft() {
  const text = (voiceDraft.value || draft.value).trim()
  if (!text) return
  voiceDraft.value = ''
  draft.value = ''
  void sendMessage(text)
}

function sendTyped() {
  const text = draft.value.trim()
  if (!text) return
  draft.value = ''
  void sendMessage(text)
}

function cancelCurrent() {
  resetSpeechQueue()
  void dhClient.interrupt()
  controller.value?.abort()
  controller.value = null
  streaming.value = false
  taskHint.value = ''
  liveText.value = ''
  window.clearTimeout(resumeVoiceTimer)
}

function newConversation() {
  conversationRevision += 1
  cancelCurrent()
  voiceModeActive.value = false
  cancelVoiceInput()
  voiceDraft.value = ''
  draft.value = ''
  messages.value = []
  sessionId.value = ''
  validatedSessionId.value = ''
  clearStoredSessionId()
  confirmationNeeded.value = false
  dhDetail.value = ''
}

function openFullConversation() {
  if (sessionId.value) router.push({ path: '/', query: { sessionId: sessionId.value } })
  else router.push('/')
}

async function loadInitialData() {
  void dhClient.connect().catch(() => undefined)
  const [profileResult, modelResult] = await Promise.allSettled([
    getActiveDigitalHumanProfile(),
    getModelConfig(),
  ])
  if (profileResult.status === 'fulfilled') activeProfile.value = profileResult.value
  if (modelResult.status === 'fulfilled') {
    modelLabel.value = `统一模型 · ${modelResult.value.modelName || modelResult.value.provider}`
  }
}

onMounted(() => {
  document.addEventListener('fullscreenchange', syncStageFullscreen)
  document.addEventListener('keydown', onFullscreenKeydown)
  unregisterAdapter = registerVoiceInputAdapter({
    getText: () => voiceDraft.value,
    setText: (text) => {
      voiceDraft.value = text
    },
    onSendCommand: (text) => {
      voiceDraft.value = ''
      if (streaming.value) return false
      void sendMessage(text)
      return true
    },
  })
  void loadInitialData()
})

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', syncStageFullscreen)
  document.removeEventListener('keydown', onFullscreenKeydown)
  if (document.fullscreenElement === stageCardRef.value) void document.exitFullscreen().catch(() => undefined)
  voiceModeActive.value = false
  window.clearTimeout(resumeVoiceTimer)
  unregisterAdapter?.()
  unregisterAdapter = null
  cancelVoiceInput()
  controller.value?.abort()
  window.speechSynthesis?.cancel()
  resetSpeechQueue()
  speechGeneration += 1
  dhClient.close(false)
})
</script>

<style scoped>
.my-digital-human-view {
  display: flex;
  height: calc(100% + 40px);
  min-height: 0;
  max-height: calc(100% + 40px);
  flex: none;
  flex-direction: column;
  gap: 14px;
  overflow: hidden;
}

.voice-page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
}

.head-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
}

.voice-layout {
  display: grid;
  min-height: 0;
  flex: 1;
  grid-template-columns: minmax(330px, 0.84fr) minmax(400px, 1.16fr);
  gap: 14px;
}

.voice-layout.is-conversation-hidden {
  grid-template-columns: minmax(0, 1fr);
}

.voice-layout.is-conversation-hidden .stage-card {
  width: min(100%, 820px);
  margin: 0 auto;
}

.voice-layout.is-conversation-hidden .stage-video-wrap {
  min-height: 420px;
}

.stage-card,
.conversation-card {
  display: flex;
  min-height: 0;
  flex-direction: column;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--bg-card);
  box-shadow: var(--hg-shadow);
}

.stage-card {
  background:
    radial-gradient(circle at 50% 0, rgba(54, 170, 184, 0.16), transparent 43%),
    var(--bg-card);
}

.stage-topline {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 13px 15px;
  border-bottom: 1px solid var(--line-soft);
}

.stage-topline-actions,
.conversation-head-actions {
  display: flex;
  align-items: center;
  gap: 7px;
}

.stage-fullscreen-btn {
  display: grid;
  width: 28px;
  height: 28px;
  padding: 4px;
  place-items: center;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-3);
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}

.stage-fullscreen-btn:hover {
  background: var(--brand-tint);
  color: var(--brand);
}

.stage-fullscreen-btn svg {
  width: 18px;
  height: 18px;
  display: block;
}

.stage-fullscreen-btn .fs-exit {
  display: none;
}

.stage-fullscreen-btn.active .fs-enter {
  display: none;
}

.stage-fullscreen-btn.active .fs-exit {
  display: block;
}

.stage-card:fullscreen,
.stage-card.is-fullscreen {
  position: fixed;
  inset: 0;
  z-index: 3000;
  width: 100vw !important;
  height: 100vh !important;
  max-width: none;
  max-height: none;
  margin: 0;
  border: 0;
  border-radius: 0;
  background: var(--bg-page);
  box-shadow: none;
}

.stage-card:fullscreen .stage-topline,
.stage-card.is-fullscreen .stage-topline {
  flex: none;
  padding: 13px 22px;
}

.stage-card:fullscreen .stage-video-wrap,
.stage-card.is-fullscreen .stage-video-wrap {
  width: 100%;
  max-width: none;
  min-height: 0;
  max-height: none;
  flex: 1;
  margin: 0;
  border-radius: 0;
}

.stage-card:fullscreen .stage-video,
.stage-card.is-fullscreen .stage-video {
  min-height: 0;
  object-fit: cover;
  object-position: 50% 16%;
}

.stage-card:fullscreen .voice-console,
.stage-card.is-fullscreen .voice-console {
  width: 100%;
  max-width: 940px;
  margin: 0 auto;
  flex: none;
  padding: 11px 20px 13px;
}

.stage-card:fullscreen .permission-note,
.stage-card.is-fullscreen .permission-note {
  display: none;
}

.stage-identity {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
}

.identity-dot {
  width: 9px;
  height: 9px;
  flex: none;
  border-radius: 50%;
  background: #9ba9b1;
}

.identity-dot.connected,
.identity-dot.speaking {
  background: #1fb586;
  box-shadow: 0 0 0 4px rgba(31, 181, 134, 0.13);
}

.identity-dot.speaking {
  animation: voice-pulse 1.1s ease-in-out infinite;
}

.identity-dot.connecting {
  background: #e7a23c;
}

.identity-dot.error {
  background: #db5060;
}

.stage-identity div {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.stage-identity strong {
  overflow: hidden;
  color: var(--text-1);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.stage-identity small {
  overflow: hidden;
  color: var(--text-3);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.stage-video-wrap {
  position: relative;
  min-height: 280px;
  flex: 1;
  margin: 12px 15px 0;
  overflow: hidden;
  border-radius: 13px;
  background: radial-gradient(circle at 50% 28%, #1d5264, #0a1f31 75%);
  cursor: pointer;
}

.stage-video {
  width: 100%;
  height: 100%;
  min-height: 280px;
  display: block;
  object-fit: cover;
  object-position: 50% 18%;
}

.stage-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  padding: 20px;
  background: rgba(6, 23, 37, 0.64);
  color: #e4f6fb;
  font-size: 12px;
  text-align: center;
}

.stage-overlay.error {
  color: #ffd7dc;
}

.stage-overlay strong {
  font-size: 14px;
}

.stage-spinner {
  width: 24px;
  height: 24px;
  border: 2px solid rgba(195, 239, 250, 0.25);
  border-top-color: #7de3f5;
  border-radius: 50%;
  animation: voice-spin 0.8s linear infinite;
}

.resume-playback {
  position: absolute;
  left: 50%;
  top: 50%;
  z-index: 2;
  padding: 8px 14px;
  border: 1px solid rgba(161, 232, 249, 0.54);
  border-radius: 999px;
  background: rgba(11, 70, 93, 0.9);
  color: #fff;
  transform: translate(-50%, -50%);
  cursor: pointer;
}

.speaking-badge {
  position: absolute;
  left: 12px;
  bottom: 12px;
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 5px 10px;
  border-radius: 999px;
  background: rgba(7, 32, 48, 0.78);
  color: #fff;
  font-size: 11px;
  backdrop-filter: blur(8px);
}

.speaking-badge span {
  width: 2px;
  height: 9px;
  border-radius: 2px;
  background: #78e7c3;
  animation: voice-wave 0.9s ease-in-out infinite;
}

.speaking-badge span:nth-child(2) {
  animation-delay: 0.14s;
}

.speaking-badge span:nth-child(3) {
  animation-delay: 0.28s;
  margin-right: 4px;
}

.voice-console {
  padding: 12px 15px 15px;
}

.voice-status-line {
  display: flex;
  align-items: center;
  gap: 7px;
  min-height: 19px;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
}

.voice-dot {
  width: 7px;
  height: 7px;
  flex: none;
  border-radius: 50%;
  background: #a7b6bf;
}

.voice-dot.active {
  background: var(--brand);
  box-shadow: 0 0 0 4px rgba(35, 140, 148, 0.12);
}

.voice-error-tip {
  margin-top: 7px;
  padding: 7px 9px;
  border-radius: 8px;
  background: #fff1f2;
  color: #c53948;
  font-size: 11px;
  line-height: 1.5;
}

.live-draft {
  position: relative;
  margin-top: 9px;
  padding: 9px 58px 9px 11px;
  border: 1px solid rgba(64, 166, 176, 0.25);
  border-radius: 10px;
  background: rgba(231, 247, 248, 0.78);
}

.live-draft-label {
  color: var(--brand);
  font-size: 10px;
  font-weight: 650;
}

.live-draft p {
  margin: 3px 0 0;
  color: var(--text-1);
  font-size: 12px;
  line-height: 1.55;
  white-space: pre-wrap;
}

.live-draft .el-button {
  position: absolute;
  right: 8px;
  top: 50%;
  transform: translateY(-50%);
}

.voice-controls {
  display: flex;
  align-items: center;
  gap: 13px;
  margin-top: 12px;
  padding: 11px 12px;
  border: 1px solid var(--line-soft);
  border-radius: 13px;
  background: var(--bg-soft);
}

.mic-orb {
  position: relative;
  display: grid;
  width: 56px;
  height: 56px;
  flex: none;
  place-items: center;
  border: 0;
  border-radius: 50%;
  background: linear-gradient(145deg, #237f8c, #145b70);
  color: #fff;
  box-shadow: 0 8px 20px rgba(18, 98, 118, 0.24);
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.mic-orb:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 10px 24px rgba(18, 98, 118, 0.3);
}

.mic-orb:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.mic-orb svg {
  width: 25px;
  height: 25px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
}

.mic-orb.listening {
  background: linear-gradient(145deg, #dc5161, #ac3346);
  box-shadow: 0 0 0 5px rgba(220, 81, 97, 0.12), 0 9px 22px rgba(172, 51, 70, 0.25);
}

.mic-orb.thinking {
  background: linear-gradient(145deg, #2c7a69, #1c584d);
}

.mic-stop-square {
  width: 17px;
  height: 17px;
  border-radius: 4px;
  background: #fff;
}

.mic-level-ring {
  position: absolute;
  inset: -4px;
  border: 1px solid rgba(220, 81, 97, 0.7);
  border-radius: 50%;
  transition: transform 0.08s linear;
}

.mic-copy {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.mic-copy strong {
  color: var(--text-1);
  font-size: 13px;
}

.mic-copy span,
.mic-copy small {
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.45;
}

.mic-copy small {
  overflow: hidden;
  color: var(--brand);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.task-progress-bar {
  margin-top: 10px;
}

.task-live-label {
  display: block;
  margin-bottom: 6px;
  color: var(--brand);
  font-size: 11px;
}

.text-composer {
  display: flex;
  align-items: flex-end;
  gap: 8px;
}

.text-composer :deep(.el-textarea) {
  flex: 1;
}

.permission-note {
  display: block;
  margin-top: 7px;
  color: var(--text-3);
  font-size: 10px;
  line-height: 1.5;
}

.conversation-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 17px 12px;
  border-bottom: 1px solid var(--line-soft);
}

.conversation-collapse-btn {
  display: grid;
  width: 27px;
  height: 27px;
  padding: 4px;
  place-items: center;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-3);
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}

.conversation-collapse-btn:hover {
  background: var(--brand-tint);
  color: var(--brand);
}

.conversation-collapse-btn svg {
  width: 18px;
  height: 18px;
  display: block;
}

.conversation-head div {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.conversation-head strong {
  color: var(--text-1);
  font-size: 14px;
}

.conversation-head span {
  color: var(--text-3);
  font-size: 11px;
}

.conversation-scroll {
  min-height: 0;
  flex: 1;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-gutter: stable;
  padding: 16px;
  background: linear-gradient(180deg, rgba(248, 251, 251, 0.7), rgba(255, 255, 255, 0.25));
}

.conversation-empty {
  display: flex;
  min-height: 100%;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 25px 12px;
  text-align: center;
}

.empty-orb {
  display: grid;
  width: 84px;
  height: 84px;
  margin-bottom: 13px;
  padding: 8px;
  place-items: center;
  border: 0;
  border-radius: 50%;
  background: rgba(232, 246, 247, 0.9);
  box-shadow: 0 0 0 8px rgba(227, 244, 245, 0.5);
  cursor: pointer;
  transition: transform 0.16s ease, box-shadow 0.16s ease, background 0.16s ease;
}

.empty-orb:hover {
  background: rgba(221, 243, 245, 0.96);
  box-shadow: 0 0 0 10px rgba(227, 244, 245, 0.62), 0 8px 20px rgba(29, 109, 119, 0.12);
  transform: translateY(-2px);
}

.empty-orb.listening {
  background: rgba(255, 232, 235, 0.96);
  box-shadow: 0 0 0 10px rgba(246, 215, 220, 0.5), 0 8px 20px rgba(172, 51, 70, 0.12);
}

.empty-orb:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 3px;
}

.conversation-empty h2 {
  margin: 0;
  color: var(--text-1);
  font-size: 16px;
}

.conversation-empty p {
  max-width: 390px;
  margin: 7px 0 15px;
  color: var(--text-3);
  font-size: 12px;
  line-height: 1.65;
}

.voice-message {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  margin-bottom: 15px;
}

.voice-message.user {
  justify-content: flex-end;
}

.message-mark {
  width: 30px;
  height: 30px;
  flex: none;
  overflow: hidden;
  border-radius: 50%;
  background: #e7f4f5;
}

.message-content {
  max-width: min(86%, 680px);
  padding: 10px 12px;
  border: 1px solid var(--line-soft);
  border-radius: 4px 13px 13px 13px;
  background: var(--bg-card);
  box-shadow: 0 2px 8px rgba(31, 68, 76, 0.04);
}

.voice-message.user .message-content {
  border-color: #196e79;
  border-radius: 13px 4px 13px 13px;
  background: #1d7f8b;
  color: #fff;
}

.message-content p {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.message-content small {
  display: block;
  margin-top: 6px;
  color: var(--text-3);
  font-size: 10px;
  text-align: right;
}

.voice-message.user small {
  color: rgba(255, 255, 255, 0.72);
}

.message-body {
  font-size: 13px;
  line-height: 1.65;
  word-break: break-word;
}

.live-task-hint {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 7px;
  color: var(--brand);
  font-size: 11px;
}

.mini-spinner {
  width: 13px;
  height: 13px;
  border: 2px solid rgba(37, 133, 144, 0.2);
  border-top-color: var(--brand);
  border-radius: 50%;
  animation: voice-spin 0.8s linear infinite;
}

.thinking-placeholder {
  color: var(--text-3);
  font-size: 12px;
  animation: thinking-blink 1.1s ease-in-out infinite;
}

.confirmation-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 15px;
  border-top: 1px solid #f0d8a7;
  background: #fff8e8;
  color: #9a6211;
  font-size: 12px;
}

@keyframes voice-spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes voice-wave {
  0%,
  100% {
    height: 6px;
  }
  50% {
    height: 13px;
  }
}

@keyframes voice-pulse {
  50% {
    box-shadow: 0 0 0 7px rgba(31, 181, 134, 0.05);
  }
}

@keyframes thinking-blink {
  0%,
  100% {
    opacity: 0.42;
  }
  50% {
    opacity: 1;
  }
}

@media (max-width: 1080px) {
  .my-digital-human-view {
    overflow: auto;
  }

  .voice-layout {
    grid-template-columns: 1fr;
  }

  .voice-layout.is-conversation-hidden .stage-card {
    width: 100%;
  }

  .stage-video-wrap {
    min-height: 360px;
    max-height: 58vh;
  }

  .conversation-card {
    min-height: 440px;
  }
}

@media (max-width: 680px) {
  .voice-page-head {
    flex-direction: column;
  }

  .head-actions {
    justify-content: flex-start;
  }

  .stage-video-wrap {
    min-height: 310px;
  }
}
</style>
