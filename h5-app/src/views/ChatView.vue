<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showToast } from 'vant'
import { followDurableTurn, streamAgentChat } from '@/api/agent'
import type { AgentEventData, StreamHandlers } from '@/api/agent'
import { uploadAttachment } from '@/api/attachment'
import type { UploadedAttachment } from '@/api/attachment'
import { listChanges } from '@/api/change'
import type { FileChange } from '@/api/change'
import { getCollaboraConfig, openCollaboraSession } from '@/api/collabora'
import type { CollaboraLaunch } from '@/api/collabora'
import { createChatGroup, listChatGroups } from '@/api/chatGroup'
import type { ChatGroup } from '@/api/chatGroup'
import { listCustomAgents } from '@/api/customAgent'
import type { CustomAgent } from '@/api/customAgent'
import { controlDurableTurn, getDurableTurn } from '@/api/durable'
import { isDigitalHumanEnabled } from '@/api/digitalHuman'
import { artifactContentPath, artifactPreviewPath, downloadArtifact } from '@/api/fs'
import { listKnowledgeBases, listKnowledgeDocumentChunks } from '@/api/knowledgeBase'
import type { KnowledgeBase, KnowledgeCitation } from '@/api/knowledgeBase'
import { getModelConfig } from '@/api/model'
import { fetchMyDocumentBlob, listMyDocuments, saveArtifactToMyDocuments } from '@/api/myDocument'
import type { MyDocument } from '@/api/myDocument'
import { extractErrorMessage, request } from '@/api/request'
import {
  createSession,
  deleteSession,
  getSessionMeta,
  listPermissions,
  updateAgent,
  updateArchived,
  updatePinned,
  updateSessionTitle,
} from '@/api/session'
import type { PermissionOption, SessionMeta } from '@/api/session'
import { getTrajectory, listSessions } from '@/api/trajectory'
import type { SessionSummary } from '@/api/trajectory'
import H5ProcessTimeline from '@/components/H5ProcessTimeline.vue'
import DigitalHumanPanel from '@/components/DigitalHumanPanel.vue'
import MarkdownContent from '@/components/MarkdownContent.vue'
import MiniCompanionAvatar from '@/components/MiniCompanionAvatar.vue'
import SessionDrawer from '@/components/SessionDrawer.vue'
import { refreshMiniCompanion, useMiniCompanion } from '@/composables/miniCompanion'
import { registerVoiceInputAdapter, useVoiceInput } from '@/composables/voiceInput'
import { useAuthStore } from '@/stores/auth'
import type {
  ArtifactViewerState,
  ChatAttachment,
  ChatMessage,
  CitationViewerState,
  PendingAttachment,
} from '@/types/chat'
import { FULLSCREEN_MESSAGE_KEY, HEIGHT_MESSAGE_KEY } from '@/utils/htmlBlock'
import {
  legacyProcessTimeline,
  normalizeProcessTimeline,
  processToolActionLabel,
} from '@/utils/processTimeline'
import type { ProcessTimelineEntry, ProcessTimelineStatus } from '@/utils/processTimeline'

type SheetName =
  | 'new-chat'
  | 'composer'
  | 'my-docs'
  | 'knowledge'
  | 'agents'
  | 'session-actions'
  | 'session-rename'
  | 'artifact-actions'
  | 'artifacts'

type StreamStarter = (context: {
  cursor?: string
  eventIds: Set<string>
  handlers: StreamHandlers
  signal: AbortSignal
}) => Promise<void>

const auth = useAuthStore()
const router = useRouter()
const { activeCompanion, setCompanionSpeaking } = useMiniCompanion()
const companionVariant = computed(() => activeCompanion.value?.variant || 'fatfish')
const companionName = computed(() => activeCompanion.value?.name || '肥鱼')
const digitalHumanEnabled = isDigitalHumanEnabled()
const digitalHumanOpen = ref(false)
const digitalHumanRef = ref<{
  speak: (text: string, interrupt?: boolean) => Promise<void>
  stop: () => Promise<void>
  connect: () => Promise<void>
  disconnect: () => void
} | null>(null)

const sessions = ref<SessionSummary[]>([])
const sessionsLoading = ref(false)
const currentSessionId = ref('')
const durableThreadId = ref('main')
const durableTurnId = ref('')
const selectedAgentId = ref<number | null>(null)
const sessionGoal = ref('')
const drawerOpen = ref(false)
const messages = ref<ChatMessage[]>([])
const changes = ref<FileChange[]>([])
const input = ref('')
const pendingAttachments = ref<PendingAttachment[]>([])
const knowledgeBases = ref<KnowledgeBase[]>([])
const selectedKnowledgeBaseId = ref(0)
const agents = ref<CustomAgent[]>([])
const modelLabel = ref('')
const collaboraEnabled = ref(false)
const collaboraExtensions = ref<Set<string>>(new Set())
const permissionOptions = ref<PermissionOption[]>([])
const chatGroups = ref<ChatGroup[]>([])
const newSessionPermission = ref('BYPASS')
const newSessionGroupId = ref('')
const newChatPicker = ref<'group' | 'permission' | null>(null)
const groupQuery = ref('')
const newGroupName = ref('')
const creatingGroup = ref(false)
const creatingSession = ref(false)

const streaming = ref(false)
const cancelRequested = ref(false)
const cancelling = ref(false)
const uploading = ref(false)
const streamText = ref('')
const streamTimeline = ref<ProcessTimelineEntry[]>([])
const streamCitations = ref<KnowledgeCitation[]>([])
const streamElapsedMs = ref(0)
const streamError = ref('')
const controller = ref<AbortController | null>(null)
let streamRevision = 0
let streamTimer: number | undefined
let activeThinkingId = ''
let toolFallbackSequence = 0
let sessionLoadRevision = 0

const activeSheet = ref<SheetName | null>(null)
const myDocuments = ref<MyDocument[]>([])
const myDocumentsLoading = ref(false)
const sessionActionTarget = ref<SessionSummary | null>(null)
const sessionRenameTarget = ref<SessionSummary | null>(null)
const renameTitle = ref('')
const artifactActionTarget = ref<FileChange | null>(null)

const viewer = ref<ArtifactViewerState | null>(null)
const viewerLoading = ref(false)
const viewerObjectUrl = ref('')
let collaboraSequence = 0

const citationViewer = ref<CitationViewerState | null>(null)
const speakingMessageId = ref('')
const showJumpButton = ref(false)
const nearBottom = ref(true)

const chatScrollRef = ref<HTMLElement | null>(null)
const chatPageRef = ref<HTMLElement | null>(null)
const floatingCompanionRef = ref<HTMLButtonElement | null>(null)
const textareaRef = ref<HTMLTextAreaElement | null>(null)
const fileInputRef = ref<HTMLInputElement | null>(null)

const floatingPosition = ref({ x: 0, y: 0 })
const floatingReady = ref(false)
const floatingDragging = ref(false)
const floatingHolding = ref(false)
const floatingHintVisible = ref(false)
const FLOATING_COMPANION_STORAGE_KEY = 'h5-floating-companion-position'
const FLOATING_COMPANION_SIZE = 54
let floatingPressTimer: number | undefined
let floatingHintTimer: number | undefined
let floatingPointerId: number | null = null
let floatingMoved = false
let floatingLongPressTriggered = false
let floatingStartX = 0
let floatingStartY = 0
let floatingStartPosition = { x: 0, y: 0 }

const previewUrls = new Set<string>()
let scrollFrame = 0
let removeVoiceAdapter: (() => void) | null = null

const {
  listening: voiceListening,
  requesting: voiceRequesting,
  transcribing: voiceTranscribing,
  error: voiceError,
  elapsedSeconds: voiceElapsedSeconds,
  inputLevel: voiceInputLevel,
  startVoiceInput,
  stopVoiceInput,
  cancelVoiceInput,
} = useVoiceInput()

const canUpload = computed(() => auth.hasPermi('chat:attachment:upload'))
const canVoice = computed(() => auth.hasPermi('chat:voice:transcribe'))
const canUseMyDocuments = computed(
  () =>
    auth.hasPermi('my:document:list') &&
    auth.hasPermi('my:document:open') &&
    auth.hasPermi('chat:attachment:upload'),
)
const canSaveArtifact = computed(
  () => auth.hasPermi('my:document:list') && auth.hasPermi('chat:file:read'),
)
const voiceBusy = computed(
  () => voiceRequesting.value || voiceListening.value || voiceTranscribing.value,
)
const canSend = computed(
  () =>
    !streaming.value &&
    !uploading.value &&
    auth.hasPermi('agent:chat:send') &&
    (!!input.value.trim() || pendingAttachments.value.length > 0),
)
const currentTitle = computed(
  () => sessions.value.find((item) => item.sessionId === currentSessionId.value)?.title || '新对话',
)
const selectedKnowledge = computed(
  () => knowledgeBases.value.find((item) => item.id === selectedKnowledgeBaseId.value) || null,
)
const selectedAgent = computed(
  () => agents.value.find((item) => item.id === selectedAgentId.value) || null,
)
const selectedGroupName = computed(
  () => chatGroups.value.find((group) => group.groupId === newSessionGroupId.value)?.name || '默认工作区',
)
const selectedPermissionLabel = computed(
  () => permissionOptions.value.find((item) => item.id === newSessionPermission.value)?.label || '完全访问',
)
const visibleChatGroups = computed(() => {
  const query = groupQuery.value.trim().toLowerCase()
  if (!query) return chatGroups.value
  return chatGroups.value.filter((group) => group.name.toLowerCase().includes(query))
})

function permissionDescription(id: string) {
  const labels: Record<string, string> = {
    BYPASS: '直接执行全部工具操作',
    ACCEPT_EDITS: '自动接受文件编辑操作',
    EXPLORE: '仅读取与分析，不修改文件',
    DEFAULT: '敏感操作执行前先询问',
  }
  return labels[id] || '创建后可在会话中调整'
}
const hasVisibleStreamProcess = computed(() =>
  streamTimeline.value.some(
    (entry) => (entry.kind === 'thinking' && !!entry.text?.trim()) || entry.kind === 'tool' || entry.kind === 'text',
  ),
)
const allArtifacts = computed(() => {
  const map = new Map<string, FileChange>()
  for (const message of messages.value) {
    for (const artifact of message.artifacts || []) map.set(artifact.path, artifact)
  }
  return [...map.values()]
})
const sheetVisible = computed(() => !!activeSheet.value || !!citationViewer.value)
const selectedDocumentTitle = computed(() => {
  const target = artifactActionTarget.value
  return target ? fileName(target.path) : ''
})
const floatingHintText = computed(() => {
  if (voiceListening.value) return '正在聆听，说出“发送”可提交'
  if (voiceRequesting.value) return '请允许使用麦克风'
  if (voiceTranscribing.value) return '正在识别语音…'
  if (floatingHintVisible.value) return '长按语音对话 · 拖动移动'
  return ''
})

function newId(prefix = 'id') {
  return prefix + '-' + (globalThis.crypto?.randomUUID?.() || Date.now() + '-' + Math.random().toString(16).slice(2))
}

function formatElapsed(ms: number) {
  const total = Math.max(0, Math.floor(ms / 1000))
  const minutes = Math.floor(total / 60)
  const seconds = total % 60
  if (minutes > 0) return minutes + '分 ' + seconds + '秒'
  return seconds + '秒'
}

function formatBytes(size: number) {
  if (size < 1024) return size + ' B'
  if (size < 1024 * 1024) return (size / 1024).toFixed(1) + ' KB'
  return (size / 1024 / 1024).toFixed(1) + ' MB'
}

function extensionOf(path: string) {
  const name = path.split(/[\\/]/).pop() || path
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : ''
}

function fileName(path: string) {
  return path.split(/[\\/]/).pop() || path
}

function artifactType(path: string) {
  const labels: Record<string, string> = {
    pptx: 'PowerPoint', ppt: 'PowerPoint', docx: 'Word', doc: 'Word',
    xlsx: 'Excel', xls: 'Excel', pdf: 'PDF', png: 'PNG 图片',
    jpg: 'JPEG 图片', jpeg: 'JPEG 图片', gif: 'GIF 图片', svg: 'SVG 图片',
    webp: 'WebP 图片', mp4: '视频', m4v: '视频', webm: '视频', mov: '视频',
    mp3: '音频', wav: '音频', zip: '压缩包', html: '网页', htm: '网页',
    md: 'Markdown', csv: 'CSV 数据', txt: '文本',
  }
  return labels[extensionOf(path)] || '文件'
}

function fileTypeLabel(name: string) {
  const ext = extensionOf(name)
  return ext ? ext.slice(0, 4).toUpperCase() : 'FILE'
}

function isImageFile(file: File) {
  return file.type.startsWith('image/') || /\.(png|jpe?g|gif|webp|bmp|svg)$/i.test(file.name)
}

function formatMessageTime(timestamp: number) {
  const date = new Date(timestamp)
  const now = new Date()
  const time = String(date.getHours()).padStart(2, '0') + ':' + String(date.getMinutes()).padStart(2, '0')
  if (date.toDateString() === now.toDateString()) return time
  return (date.getMonth() + 1) + '/' + date.getDate() + ' ' + time
}

function trackPreviewUrl(url: string) {
  previewUrls.add(url)
  return url
}

function releasePreviewUrls() {
  for (const url of previewUrls) URL.revokeObjectURL(url)
  previewUrls.clear()
}

function clearPendingAttachments(revoke = true) {
  for (const item of pendingAttachments.value) {
    if (revoke && item.preview) {
      URL.revokeObjectURL(item.preview)
      previewUrls.delete(item.preview)
    }
  }
  pendingAttachments.value = []
}

function addFiles(files: Iterable<File>) {
  const maxAttachments = 8
  const maxBytes = 50 * 1024 * 1024
  const maxImageBytes = 20 * 1024 * 1024
  const maxTotalImageBytes = 24 * 1024 * 1024
  let added = 0
  for (const file of Array.from(files)) {
    if (pendingAttachments.value.length >= maxAttachments) {
      showToast('一次最多添加 ' + maxAttachments + ' 个附件')
      break
    }
    if (file.size <= 0) {
      showToast('「' + file.name + '」是空文件')
      continue
    }
    if (file.size > maxBytes) {
      showToast('「' + file.name + '」超过 50 MB')
      continue
    }
    if (isImageFile(file) && file.size > maxImageBytes) {
      showToast('图片「' + file.name + '」超过 20 MB')
      continue
    }
    if (isImageFile(file)) {
      const total = pendingAttachments.value.reduce(
        (sum, item) => sum + (isImageFile(item.file) ? item.file.size : 0),
        0,
      )
      if (total + file.size > maxTotalImageBytes) {
        showToast('待发送图片总大小不能超过 24 MB')
        continue
      }
    }
    if (pendingAttachments.value.some((item) => item.file.name === file.name && item.file.size === file.size)) {
      continue
    }
    const preview = isImageFile(file) ? trackPreviewUrl(URL.createObjectURL(file)) : ''
    pendingAttachments.value.push({ key: newId('attachment'), file, preview })
    added += 1
  }
  if (added > 0) {
    activeSheet.value = null
    showToast('已添加 ' + added + ' 个附件')
  }
}

function removePendingAttachment(key: string) {
  const index = pendingAttachments.value.findIndex((item) => item.key === key)
  if (index < 0) return
  const [removed] = pendingAttachments.value.splice(index, 1)
  if (removed.preview) {
    URL.revokeObjectURL(removed.preview)
    previewUrls.delete(removed.preview)
  }
}

function readFileAsDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(reader.error || new Error('读取图片失败'))
    reader.readAsDataURL(file)
  })
}

function normalizeImageDataUrl(raw: string, mimeType: string) {
  const comma = raw.indexOf(',')
  if (comma < 0) return raw
  return 'data:' + (mimeType || 'image/png') + ';base64,' + raw.slice(comma + 1)
}

function buildAttachmentPrompt(text: string, uploaded: UploadedAttachment[]) {
  if (!uploaded.length) return text
  const lines = uploaded.map((file, index) => {
    return (index + 1) + '. ' + file.name + '（' + file.mimeType + '，' + formatBytes(file.size) + '）\n   工作区路径：' + file.relativePath
  })
  return text + '\n\n[用户上传的附件]\n' + lines.join('\n') + '\n\n图片已作为多模态输入直接提供；其他文件请使用文件读取工具打开上述工作区路径后再回答。'
}

function resizeTextarea() {
  nextTick(() => {
    const element = textareaRef.value
    if (!element) return
    element.style.height = 'auto'
    element.style.height = Math.min(element.scrollHeight, 104) + 'px'
  })
}

function floatingBounds() {
  const element = chatPageRef.value
  const width = element?.clientWidth || window.innerWidth
  const height = element?.clientHeight || (window.visualViewport?.height || window.innerHeight)
  return {
    maxX: Math.max(8, width - FLOATING_COMPANION_SIZE - 8),
    maxY: Math.max(8, height - FLOATING_COMPANION_SIZE - 8),
    width,
    height,
  }
}

function setFloatingPosition(x: number, y: number) {
  const bounds = floatingBounds()
  floatingPosition.value = {
    x: Math.min(Math.max(8, x), bounds.maxX),
    y: Math.min(Math.max(8, y), bounds.maxY),
  }
}

function initializeFloatingPosition() {
  const bounds = floatingBounds()
  try {
    const parsed = JSON.parse(localStorage.getItem(FLOATING_COMPANION_STORAGE_KEY) || 'null') as
      | { x?: number; y?: number }
      | null
    if (parsed && Number.isFinite(parsed.x) && Number.isFinite(parsed.y)) {
      setFloatingPosition(Number(parsed.x), Number(parsed.y))
      floatingReady.value = true
      return
    }
  } catch {
    // ignore invalid saved position
  }
  setFloatingPosition(bounds.maxX - 8, bounds.maxY - 126)
  floatingReady.value = true
}

function persistFloatingPosition() {
  try {
    localStorage.setItem(FLOATING_COMPANION_STORAGE_KEY, JSON.stringify(floatingPosition.value))
  } catch {
    // ignore storage failures
  }
}

function showFloatingHint() {
  floatingHintVisible.value = true
  window.clearTimeout(floatingHintTimer)
  floatingHintTimer = window.setTimeout(() => {
    floatingHintVisible.value = false
  }, 1800)
}

function clearFloatingGesture() {
  window.clearTimeout(floatingPressTimer)
  floatingPressTimer = undefined
  floatingPointerId = null
  floatingMoved = false
  floatingLongPressTriggered = false
  floatingHolding.value = false
  floatingDragging.value = false
}

function onFloatingPointerDown(event: PointerEvent) {
  if (event.pointerType === 'mouse' && event.button !== 0) return
  if (!floatingReady.value) initializeFloatingPosition()
  const element = event.currentTarget as HTMLElement
  element.setPointerCapture?.(event.pointerId)
  floatingPointerId = event.pointerId
  floatingStartX = event.clientX
  floatingStartY = event.clientY
  floatingStartPosition = { ...floatingPosition.value }
  floatingMoved = false
  floatingLongPressTriggered = false
  floatingDragging.value = false
  floatingHolding.value = false
  window.clearTimeout(floatingPressTimer)
  if (voiceListening.value || voiceRequesting.value) return
  floatingHolding.value = true
  floatingPressTimer = window.setTimeout(() => {
    if (floatingMoved || floatingPointerId !== event.pointerId) return
    floatingHolding.value = false
    floatingLongPressTriggered = true
    beginVoiceConversation()
  }, 480)
}

function onFloatingPointerMove(event: PointerEvent) {
  if (floatingPointerId !== event.pointerId) return
  const dx = event.clientX - floatingStartX
  const dy = event.clientY - floatingStartY
  if (!floatingMoved && Math.hypot(dx, dy) > 8) {
    floatingMoved = true
    floatingHolding.value = false
    floatingDragging.value = true
    window.clearTimeout(floatingPressTimer)
  }
  if (!floatingMoved) return
  event.preventDefault()
  setFloatingPosition(floatingStartPosition.x + dx, floatingStartPosition.y + dy)
}

function onFloatingPointerUp(event: PointerEvent) {
  if (floatingPointerId !== event.pointerId) return
  const element = event.currentTarget as HTMLElement
  if (element.hasPointerCapture?.(event.pointerId)) element.releasePointerCapture(event.pointerId)
  window.clearTimeout(floatingPressTimer)
  floatingPressTimer = undefined
  floatingPointerId = null
  floatingHolding.value = false
  floatingDragging.value = false
  if (floatingMoved) {
    floatingMoved = false
    floatingLongPressTriggered = false
    persistFloatingPosition()
    return
  }
  if (floatingLongPressTriggered) {
    floatingLongPressTriggered = false
    return
  }
  if (voiceListening.value || voiceRequesting.value) {
    stopVoiceInput()
    showToast('语音对话已停止')
    return
  }
  if (voiceTranscribing.value) return
  showFloatingHint()
}

function onFloatingPointerCancel(event: PointerEvent) {
  if (floatingPointerId !== event.pointerId) return
  if (floatingMoved) persistFloatingPosition()
  clearFloatingGesture()
}

function syncViewportHeight() {
  const height = window.visualViewport?.height || window.innerHeight
  document.documentElement.style.setProperty('--h5-viewport-height', Math.round(height) + 'px')
  window.requestAnimationFrame(() => {
    if (!floatingReady.value) initializeFloatingPosition()
    else setFloatingPosition(floatingPosition.value.x, floatingPosition.value.y)
  })
}

function onScroll() {
  const element = chatScrollRef.value
  if (!element) return
  const distance = element.scrollHeight - element.scrollTop - element.clientHeight
  nearBottom.value = distance < 110
  showJumpButton.value = !nearBottom.value && streaming.value
}

function scrollToBottom(force = false) {
  if (!force && !nearBottom.value) return
  window.cancelAnimationFrame(scrollFrame)
  scrollFrame = window.requestAnimationFrame(() => {
    nextTick(() => {
      const element = chatScrollRef.value
      if (element && (force || nearBottom.value)) element.scrollTop = element.scrollHeight
    })
  })
}

function closeSheet() {
  activeSheet.value = null
  citationViewer.value = null
}

async function refreshSessions() {
  sessionsLoading.value = true
  try {
    const list = await listSessions()
    sessions.value = list.filter((item) => !item.archived)
  } catch {
    // request layer displays error
  } finally {
    sessionsLoading.value = false
  }
}

async function loadModelConfig() {
  try {
    const config = await getModelConfig()
    modelLabel.value = config.modelName ? '统一模型 · ' + config.modelName : '统一模型'
  } catch {
    modelLabel.value = '统一模型'
  }
}

async function loadKnowledgeBases() {
  try {
    knowledgeBases.value = await listKnowledgeBases()
  } catch {
    knowledgeBases.value = []
  }
}

async function loadAgents() {
  try {
    agents.value = await listCustomAgents()
  } catch {
    agents.value = []
  }
}

async function loadCollaboraConfig() {
  try {
    const config = await getCollaboraConfig()
    collaboraEnabled.value = config.enabled
    collaboraExtensions.value = new Set(config.editableExtensions || [])
  } catch {
    collaboraEnabled.value = false
  }
}

function resetChatState() {
  streamRevision += 1
  controller.value?.abort()
  controller.value = null
  window.clearInterval(streamTimer)
  streaming.value = false
  cancelRequested.value = false
  streamText.value = ''
  streamTimeline.value = []
  streamCitations.value = []
  streamError.value = ''
  streamElapsedMs.value = 0
  activeThinkingId = ''
  releasePreviewUrls()
  clearPendingAttachments(false)
}

async function resetToEmptyChat(focusComposer = true) {
  if (streaming.value || uploading.value) {
    showToast('当前任务正在处理，请先等待完成或取消任务')
    return
  }
  resetChatState()
  sessionLoadRevision += 1
  currentSessionId.value = ''
  durableThreadId.value = 'main'
  durableTurnId.value = ''
  selectedAgentId.value = null
  selectedKnowledgeBaseId.value = 0
  sessionGoal.value = ''
  messages.value = []
  changes.value = []
  input.value = ''
  localStorage.removeItem('h5_last_session')
  drawerOpen.value = false
  activeSheet.value = null
  if (focusComposer) nextTick(() => textareaRef.value?.focus())
}

async function loadNewChatOptions() {
  const tasks: Promise<unknown>[] = [
    listPermissions().then((items) => {
      permissionOptions.value = items
      if (!items.some((item) => item.id === newSessionPermission.value)) {
        newSessionPermission.value = items[0]?.id || 'BYPASS'
      }
    }),
  ]
  if (auth.hasPermi('chat:group:manage')) {
    tasks.push(
      listChatGroups().then((items) => {
        chatGroups.value = items
      }),
    )
  } else {
    chatGroups.value = []
  }
  await Promise.allSettled(tasks)
}

async function openNewChatDialog() {
  if (streaming.value || uploading.value) {
    showToast('当前任务正在处理，请先等待完成或取消任务')
    return
  }
  newSessionPermission.value = 'BYPASS'
  newSessionGroupId.value = ''
  newChatPicker.value = null
  groupQuery.value = ''
  newGroupName.value = ''
  drawerOpen.value = false
  activeSheet.value = 'new-chat'
  await loadNewChatOptions()
}

function toggleNewChatPicker(picker: 'group' | 'permission') {
  newChatPicker.value = newChatPicker.value === picker ? null : picker
  if (picker === 'group') groupQuery.value = ''
}

function selectNewSessionGroup(groupId: string) {
  newSessionGroupId.value = groupId
  newChatPicker.value = null
  groupQuery.value = ''
}

function selectNewSessionPermission(permission: string) {
  newSessionPermission.value = permission
  newChatPicker.value = null
}

async function createNewGroup() {
  const name = newGroupName.value.trim()
  if (!name) {
    showToast('请输入分组名称')
    return
  }
  if (creatingGroup.value) return
  creatingGroup.value = true
  try {
    const group = await createChatGroup(name)
    chatGroups.value = await listChatGroups()
    newSessionGroupId.value = group.groupId
    newGroupName.value = ''
    newChatPicker.value = null
    showToast({ type: 'success', message: '分组已创建' })
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  } finally {
    creatingGroup.value = false
  }
}

async function confirmNewChat() {
  if (creatingSession.value) return
  creatingSession.value = true
  try {
    const result = await createSession(
      newSessionPermission.value || 'BYPASS',
      newSessionGroupId.value || undefined,
    )
    activeSheet.value = null
    await refreshSessions()
    await selectSession(result.sessionId, true)
    showToast({ type: 'success', message: '会话已创建' })
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  } finally {
    creatingSession.value = false
  }
}

async function ensureSession() {
  if (currentSessionId.value) return currentSessionId.value
  // H5 的默认新会话：默认工作区 + 完全访问。
  const result = await createSession('BYPASS', undefined)
  currentSessionId.value = result.sessionId
  durableThreadId.value = 'main'
  durableTurnId.value = ''
  localStorage.setItem('h5_last_session', result.sessionId)
  await refreshSessions()
  return result.sessionId
}

function cleanUserHistoryText(value: string) {
  const marker = value.indexOf('[用户上传的附件]')
  let visible = marker >= 0 ? value.slice(0, marker) : value
  visible = visible.split('\n图片已作为多模态输入')[0]
  return visible.trim() || value.trim()
}

function normalizeHistoryAttachments(raw: unknown): ChatAttachment[] | undefined {
  if (!Array.isArray(raw)) return undefined
  const list = raw
    .map((item) => item as Record<string, unknown>)
    .map((item) => ({
      attachmentId: String(item.attachmentId || ''),
      name: String(item.name || '附件'),
      size: Number(item.size || 0),
      mimeType: String(item.mimeType || ''),
      relativePath: String(item.relativePath || ''),
    }))
    .filter((item) => !!item.name)
  return list.length ? list : undefined
}

function normalizeKnowledgeCitations(raw: unknown): KnowledgeCitation[] {
  if (!Array.isArray(raw)) return []
  const result: KnowledgeCitation[] = []
  const seen = new Set<string>()
  for (const value of raw) {
    if (!value || typeof value !== 'object') continue
    const item = value as Record<string, unknown>
    const knowledgeBaseId = Number(item.knowledgeBaseId)
    const documentId = Number(item.documentId)
    const documentName = String(item.documentName || '').trim()
    if (!knowledgeBaseId || !documentId || !documentName) continue
    const key = knowledgeBaseId + ':' + documentId
    if (seen.has(key)) continue
    seen.add(key)
    result.push({
      index: Number(item.index) || result.length + 1,
      knowledgeBaseId,
      documentId,
      documentName,
      chunkIndex: Number(item.chunkIndex) || 0,
      excerpt: String(item.excerpt || ''),
      score: Number(item.score) || 0,
    })
  }
  return result
}

function timelineFromAssistantData(data: Record<string, unknown>) {
  const timeline = normalizeProcessTimeline(data.timeline)
  if (timeline.length) return timeline
  const thinking = String(data.thinking || '')
  const rawSteps = Array.isArray(data.steps) ? data.steps : []
  return legacyProcessTimeline(thinking, rawSteps as Array<Record<string, unknown>>)
}

async function loadHistory(sessionId: string): Promise<ChatMessage[]> {
  const records = await getTrajectory(sessionId)
  const ordered = records
    .filter(
      (record) =>
        (record.type === 'message' || record.type === 'steps' || record.type === 'turn' || record.type === 'citations') &&
        (record.source === 'user' || record.source === 'assistant'),
    )
    .sort((a, b) => a.timestamp - b.timestamp || a.seq - b.seq)
  const canonicalTurns = new Set(
    ordered
      .filter((record) => record.type === 'turn' && record.data?.turnId)
      .map((record) => String(record.data.turnId)),
  )
  const citationsByTurn = new Map<string, KnowledgeCitation[]>()
  const timelineByTurn = new Map<string, ProcessTimelineEntry[]>()
  const assistantByTurn = new Map<string, ChatMessage>()
  const history: ChatMessage[] = []
  let lastUserAt = 0
  let currentAssistant: ChatMessage | undefined
  let currentTurn = ''

  for (const record of ordered) {
    const data = record.data || {}
    if (record.source === 'user') {
      lastUserAt = record.timestamp
      history.push({
        id: 'history-user-' + record.seq,
        role: 'user',
        content: cleanUserHistoryText(String(data.text || '')),
        attachments: normalizeHistoryAttachments(data.attachments),
        timestamp: record.timestamp,
      })
      currentAssistant = undefined
      currentTurn = ''
      continue
    }

    const turnId = String(data.turnId || '')
    if (record.type === 'citations') {
      const list = normalizeKnowledgeCitations(data.citations)
      if (list.length && turnId) citationsByTurn.set(turnId, list)
      continue
    }
    if (record.type === 'steps') {
      if (canonicalTurns.has(turnId)) continue
      const timeline = timelineFromAssistantData(data)
      if (timeline.length && turnId) timelineByTurn.set(turnId, timeline)
      continue
    }
    if (record.type === 'message' && canonicalTurns.has(turnId)) continue

    const timeline = timelineFromAssistantData(data)
    const citations = (turnId ? citationsByTurn.get(turnId) : undefined) || []
    if (currentAssistant && (turnId ? turnId === currentTurn : currentTurn === '')) {
      const text = String(data.text || '')
      if (text.trim()) currentAssistant.content = text
      if (timeline.length) currentAssistant.timeline = timeline
      if (citations.length) currentAssistant.citations = citations
      currentAssistant.timestamp = record.timestamp
      currentAssistant.durationMs = lastUserAt ? Math.max(0, record.timestamp - lastUserAt) : undefined
      continue
    }

    currentTurn = turnId
    currentAssistant = {
      id: 'history-assistant-' + record.seq,
      role: 'assistant',
      content: String(data.text || ''),
      timestamp: record.timestamp,
      durationMs: lastUserAt ? Math.max(0, record.timestamp - lastUserAt) : undefined,
      thinkingExpanded: false,
      timeline: timeline.length ? timeline : undefined,
      citations: citations.length ? citations : undefined,
    }
    history.push(currentAssistant)
    if (turnId) assistantByTurn.set(turnId, currentAssistant)
  }

  for (const [turnId, citations] of citationsByTurn) {
    const assistant = assistantByTurn.get(turnId)
    if (assistant) assistant.citations = citations
  }
  for (const [turnId, timeline] of timelineByTurn) {
    const assistant = assistantByTurn.get(turnId)
    if (assistant && !assistant.timeline?.length) assistant.timeline = timeline
  }
  return history
}

const artifactExtensions = new Set([
  'pptx', 'ppt', 'docx', 'doc', 'xlsx', 'xls', 'odt', 'ods', 'odp', 'rtf',
  'pdf', 'png', 'jpg', 'jpeg', 'gif', 'svg', 'webp', 'mp4', 'm4v', 'webm',
  'mov', 'ogv', 'ogg', 'mp3', 'wav', 'zip', 'html', 'htm', 'md', 'markdown', 'csv', 'txt',
])

function isArtifactPath(path: string) {
  const name = fileName(path)
  if (name.startsWith('~$')) return false
  return artifactExtensions.has(extensionOf(path))
}

function isNoisePath(path: string) {
  const normalized = path.replace(/\\/g, '/')
  const name = normalized.split('/').pop() || normalized
  if (name.startsWith('~$')) return true
  if (normalized.includes('/.index/') || normalized.includes('/sessions/')) return true
  return /\.(jsonl|log)$/i.test(name)
}

function dedupeArtifacts(list: FileChange[]) {
  const map = new Map<string, FileChange>()
  for (const item of list) {
    const key = fileName(item.path).toLowerCase()
    const current = map.get(key)
    if (!current || (!current.artifactId && item.artifactId) || item.path.length < current.path.length) {
      map.set(key, item)
    }
  }
  return [...map.values()].sort((a, b) => a.seq - b.seq)
}

function aggregateByPath(list: FileChange[]) {
  const map = new Map<string, FileChange>()
  for (const item of list) {
    const current = map.get(item.path)
    if (!current) {
      map.set(item.path, { ...item })
      continue
    }
    map.set(item.path, {
      ...current,
      seq: Math.max(current.seq, item.seq),
      timestamp: Math.max(current.timestamp, item.timestamp),
      added: current.added + item.added,
      removed: current.removed + item.removed,
      diff: item.diff || current.diff,
    })
  }
  return [...map.values()].sort((a, b) => a.seq - b.seq)
}

function nextUserTimestamp(list: ChatMessage[], index: number) {
  for (let i = index + 1; i < list.length; i += 1) {
    if (list[i].role === 'user') return list[i].timestamp
  }
  return Number.POSITIVE_INFINITY
}

function assignResultCards() {
  const list = messages.value
  if (!list.length || !changes.value.length) return
  let taskStart = 0
  for (let index = 0; index < list.length; index += 1) {
    const message = list[index]
    if (message.role === 'user') {
      taskStart = message.timestamp
      continue
    }
    const taskEnd = nextUserTimestamp(list, index)
    const taskChanges = taskStart
      ? changes.value.filter(
          (change) => change.timestamp >= taskStart - 1000 && change.timestamp <= taskEnd,
        )
      : []
    message.artifacts = dedupeArtifacts(taskChanges.filter((change) => isArtifactPath(change.path) && !isNoisePath(change.path)))
    message.editedFiles = aggregateByPath(
      taskChanges.filter(
        (change) =>
          !isArtifactPath(change.path) &&
          !!change.diff &&
          (change.added > 0 || change.removed > 0),
      ),
    )
  }
}

async function loadChangesForSession() {
  if (!currentSessionId.value) return
  try {
    changes.value = await listChanges(currentSessionId.value)
    assignResultCards()
  } catch {
    // ignore refresh errors
  }
}

async function refreshAfterTurn() {
  await refreshSessions()
  await loadChangesForSession()
  window.setTimeout(loadChangesForSession, 1200)
  window.setTimeout(loadChangesForSession, 3200)
}

async function selectSession(sessionId: string, keepDrawer = false) {
  if ((streaming.value || uploading.value) && sessionId !== currentSessionId.value) {
    showToast('当前任务正在处理，请先等待完成或取消任务')
    return
  }
  const revision = ++sessionLoadRevision
  resetChatState()
  releasePreviewUrls()
  currentSessionId.value = sessionId
  localStorage.setItem('h5_last_session', sessionId)
  drawerOpen.value = false
  if (!keepDrawer) closeSheet()
  try {
    const meta = await getSessionMeta(sessionId)
    if (revision !== sessionLoadRevision) return
    applySessionMeta(meta)
    const history = await loadHistory(sessionId)
    if (revision !== sessionLoadRevision) return
    messages.value = history
    const list = await listChanges(sessionId)
    if (revision !== sessionLoadRevision) return
    changes.value = list
    assignResultCards()
    await scrollToBottom(true)
    if (meta.durableTurnId) await resumeIfRunning(sessionId, meta)
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

function applySessionMeta(meta: SessionMeta) {
  durableThreadId.value = meta.durableThreadId || 'main'
  durableTurnId.value = meta.durableTurnId || ''
  selectedAgentId.value = meta.agentId ?? null
  sessionGoal.value = meta.goal || ''
}

async function resumeIfRunning(sessionId: string, meta: SessionMeta) {
  if (!meta.durableTurnId) return
  const threadId = meta.durableThreadId || 'main'
  try {
    const turn = await getDurableTurn(sessionId, threadId, meta.durableTurnId)
    const status = String(turn.status || '').toUpperCase()
    if (['SUCCEEDED', 'FAILED', 'CANCELLED', 'COMPLETED', 'TERMINATED'].includes(status)) return
    await runChatStream(sessionId, (context) =>
      followDurableTurn({
        sessionId,
        threadId,
        turnId: meta.durableTurnId as string,
        cursor: context.cursor,
        seenEventIds: context.eventIds,
        handlers: context.handlers,
        signal: context.signal,
      }),
    )
  } catch {
    // resume is best effort
  }
}

function resetStreamBuffers() {
  streamText.value = ''
  streamTimeline.value = []
  streamCitations.value = []
  streamError.value = ''
  streamElapsedMs.value = 0
  activeThinkingId = ''
  cancelRequested.value = false
  nearBottom.value = true
}

function startThinking() {
  finishThinking()
  const entry: ProcessTimelineEntry = {
    id: newId('thinking'),
    kind: 'thinking',
    text: '',
    status: 'running',
  }
  streamTimeline.value.push(entry)
  activeThinkingId = String(entry.id)
}

function appendThinking(delta: string) {
  if (!delta) return
  if (!activeThinkingId) startThinking()
  const entry = streamTimeline.value.find((item) => String(item.id) === activeThinkingId)
  if (!entry) return
  entry.text = (entry.text || '') + delta
  scrollToBottom()
}

function finishThinking() {
  if (!activeThinkingId) return
  const entry = streamTimeline.value.find((item) => String(item.id) === activeThinkingId)
  if (entry) entry.status = 'done'
  activeThinkingId = ''
}

function promoteStreamTextToTimeline() {
  const text = streamText.value.trim()
  if (!text) return
  finishThinking()
  streamTimeline.value.push({
    id: newId('commentary'),
    kind: 'text',
    text,
    status: 'done',
  })
  streamText.value = ''
  scrollToBottom()
}

function upsertTool(data: AgentEventData, forcedStatus?: ProcessTimelineStatus) {
  const rawCallId = data.toolCallId ?? data.callId
  const callId = typeof rawCallId === 'string' ? rawCallId : ''
  const toolName = String(data.toolName ?? data.toolCallName ?? data.name ?? '工具')
  let entry: ProcessTimelineEntry | undefined
  if (callId) entry = streamTimeline.value.find((item) => item.kind === 'tool' && item.toolCallId === callId)
  if (!entry) {
    entry = {
      id: callId || newId('tool-' + ++toolFallbackSequence),
      kind: 'tool',
      toolCallId: callId || undefined,
      toolName,
      title: processToolActionLabel(toolName),
      args: '',
      result: '',
      status: 'running',
    }
    streamTimeline.value.push(entry)
  }
  if (toolName && toolName !== '工具') {
    entry.toolName = toolName
    entry.title = processToolActionLabel(toolName)
  }
  if (data.arguments !== undefined && data.arguments !== null) {
    entry.args = typeof data.arguments === 'string' ? data.arguments : JSON.stringify(data.arguments)
  }
  if (data.content !== undefined && data.content !== null) {
    entry.result = typeof data.content === 'string' ? data.content : JSON.stringify(data.content)
  }
  const type = String(data.type || '')
  if (type === 'TOOL_CALL_DELTA' && data.delta) entry.args = (entry.args || '') + String(data.delta)
  if (type === 'TOOL_RESULT_TEXT_DELTA' && data.delta) entry.result = (entry.result || '') + String(data.delta)

  let nextStatus = forcedStatus
  const rawStatus = String(data.status || data.state || '').toUpperCase()
  if (!nextStatus && rawStatus) {
    if (rawStatus.includes('SUCCESS') || rawStatus === 'COMPLETED' || rawStatus === 'DONE') nextStatus = 'done'
    else if (['FAILED', 'DENIED', 'CANCELLED', 'CANCELED', 'ERROR', 'UNKNOWN'].some((value) => rawStatus.includes(value))) nextStatus = 'error'
    else if (['REQUESTED', 'RUNNING', 'WAITING', 'STARTED'].some((value) => rawStatus.includes(value))) nextStatus = 'running'
  }
  if (nextStatus) entry.status = nextStatus
  scrollToBottom()
}

function reconcileStreamText(text: string) {
  if (!text.trim()) return
  if (!streamText.value.trim()) {
    streamText.value = text
    return
  }
  if (text === streamText.value) return
  if (text.startsWith(streamText.value)) {
    streamText.value += text.slice(streamText.value.length)
    return
  }
  streamText.value = text
}

function processStreamEvent(event: string, data: AgentEventData) {
  const type = String(data.type || event)
  if (typeof data.threadId === 'string' && data.threadId) durableThreadId.value = data.threadId
  if (typeof data.turnId === 'string' && data.turnId) durableTurnId.value = data.turnId
  if (type === 'THINKING_DELTA' || type === 'THINKING_BLOCK_DELTA' || type === 'MESSAGE_DELTA') return
  if (type === 'TURN_STARTED' || type === 'TURN_QUEUED') cancelRequested.value = false
  if (type === 'MESSAGE_STARTED') {
    promoteStreamTextToTimeline()
    scrollToBottom()
    return
  }
  if (type === 'MESSAGE_COMPLETED') {
    finishThinking()
    reconcileStreamText(String(data.text || ''))
    scrollToBottom()
    return
  }
  if (type === 'KNOWLEDGE_CITATIONS') {
    streamCitations.value = normalizeKnowledgeCitations(data.content ?? data.citations)
    scrollToBottom()
    return
  }
  if (type === 'TOOL_UPDATED') {
    promoteStreamTextToTimeline()
    upsertTool(data)
    return
  }
  if (type === 'TOOL_CALL_START' || event === 'toolCallStartEvent') {
    promoteStreamTextToTimeline()
    upsertTool(data, 'running')
    return
  }
  if (type === 'TOOL_CALL_DELTA' || type === 'TOOL_CALL_END') {
    upsertTool(data)
    return
  }
  if (type === 'TOOL_RESULT_START' || type === 'TOOL_RESULT_TEXT_DELTA') {
    upsertTool(data, 'running')
    return
  }
  if (type === 'TOOL_RESULT_END' || event === 'toolResultEndEvent') {
    const state = String(data.state || data.status || '').toUpperCase()
    upsertTool(data, state.includes('SUCCESS') ? 'done' : 'error')
    return
  }
  if (type === 'REQUIRE_USER_CONFIRM' || type === 'INTERACTION.REQUESTED' || type === 'TURN.WAITING') {
    finishThinking()
    streamTimeline.value.push({
      id: newId('confirm'),
      kind: 'tool',
      title: '等待人工确认',
      toolName: 'request_human_action',
      status: 'running',
    })
    scrollToBottom()
    return
  }
  if (type === 'TURN_FAILED' || event === 'streamErrorEvent') {
    streamError.value = String(data.error || data.message || '模型服务调用失败')
  }
}

async function runChatStream(sessionId: string, start: StreamStarter) {
  resetStreamBuffers()
  const revision = ++streamRevision
  const startedAt = Date.now()
  const abortController = new AbortController()
  controller.value = abortController
  streaming.value = true
  window.clearInterval(streamTimer)
  streamTimer = window.setInterval(() => {
    if (revision === streamRevision && streaming.value) streamElapsedMs.value = Date.now() - startedAt
  }, 500)
  const cursorKey = 'h5_durable_cursor:' + sessionId
  const cursorState = { value: localStorage.getItem(cursorKey) || undefined }
  const eventIds = new Set<string>()
  let finalized = false
  let errorMessage = ''

  const current = () => revision === streamRevision && currentSessionId.value === sessionId

  const finalize = () => {
    if (finalized || !current()) return
    finalized = true
    finishThinking()
    const content = streamText.value.trim()
    const timeline = streamTimeline.value.length
      ? streamTimeline.value.map((entry) => ({ ...entry }))
      : undefined
    const citations = streamCitations.value.length ? [...streamCitations.value] : undefined
    const finalContent = content || (streamError.value && timeline ? '本轮执行未正常完成，请查看执行过程后重试。' : '')
    if (finalContent || timeline?.length || citations?.length) {
      messages.value.push({
        id: newId('assistant'),
        role: 'assistant',
        content: finalContent,
        timestamp: Date.now(),
        durationMs: Date.now() - startedAt,
        thinkingExpanded: false,
        timeline,
        citations,
      })
    } else if (errorMessage || streamError.value) {
      messages.value.push({
        id: newId('error'),
        role: 'assistant',
        content: '执行失败：' + (errorMessage || streamError.value),
        timestamp: Date.now(),
        durationMs: Date.now() - startedAt,
        error: true,
      })
    }
    streaming.value = false
    cancelRequested.value = false
    streamText.value = ''
    streamTimeline.value = []
    streamCitations.value = []
    streamElapsedMs.value = 0
    streamError.value = ''
    activeThinkingId = ''
    if (streamRevision === revision) streamRevision += 1
    void scrollToBottom(true)
    void refreshAfterTurn()
  }

  const handlers: StreamHandlers = {
    onEvent(event, data) {
      if (!current() || finalized) return
      processStreamEvent(event, data)
    },
    onThinkingStart() {
      if (!current()) return
      startThinking()
    },
    onThinkingDelta(delta) {
      if (!current()) return
      appendThinking(delta)
    },
    onThinkingEnd() {
      if (!current()) return
      finishThinking()
    },
    onDelta(delta) {
      if (!current()) return
      streamText.value += delta
      scrollToBottom()
    },
    onMessageCompleted(data) {
      if (!current()) return
      finishThinking()
      reconcileStreamText(String(data.text || ''))
    },
    onCursor(value) {
      if (!value) return
      cursorState.value = value
      localStorage.setItem(cursorKey, value)
    },
    onDone() {
      if (!current()) return
      finalize()
    },
    onError(error) {
      if (!current()) return
      errorMessage = error instanceof Error ? error.message : String(error)
    },
  }

  let retries = 0
  try {
    while (true) {
      try {
        await start({ cursor: cursorState.value, eventIds, handlers, signal: abortController.signal })
        break
      } catch (error) {
        if (abortController.signal.aborted || retries >= 1) {
          errorMessage = error instanceof Error ? error.message : String(error)
          break
        }
        retries += 1
        errorMessage = ''
        await new Promise((resolve) => window.setTimeout(resolve, 600))
      }
    }
    finalize()
  } finally {
    window.clearInterval(streamTimer)
    if (controller.value === abortController) controller.value = null
    if (current()) {
      streaming.value = false
      cancelRequested.value = false
    }
  }
}

async function cancelCurrentTurn() {
  if (!currentSessionId.value || !durableTurnId.value || cancelling.value) return
  try {
    await showConfirmDialog({
      title: '取消当前任务',
      message: '已发出的外部工具操作会等待安全结清。',
      confirmButtonText: '取消任务',
      cancelButtonText: '继续等待',
    })
  } catch {
    return
  }
  cancelling.value = true
  try {
    await controlDurableTurn(
      currentSessionId.value,
      durableThreadId.value || 'main',
      durableTurnId.value,
      'cancel',
      {},
      newId('cancel'),
    )
    cancelRequested.value = true
    showToast('取消请求已受理')
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  } finally {
    cancelling.value = false
  }
}

async function sendMessage(preset?: string) {
  if (preset !== undefined) {
    input.value = preset
    resizeTextarea()
  }
  const text = input.value.trim()
  const selected = [...pendingAttachments.value]
  if ((!text && !selected.length) || streaming.value || uploading.value) return
  if (!auth.hasPermi('agent:chat:send')) {
    showToast('当前账号没有发送消息权限')
    return
  }
  uploading.value = true
  let sessionId = ''
  try {
    sessionId = await ensureSession()
    const uploaded: UploadedAttachment[] = []
    for (const item of selected) uploaded.push(await uploadAttachment(item.file, sessionId))
    const images: string[] = []
    for (let index = 0; index < selected.length; index += 1) {
      const item = selected[index]
      const meta = uploaded[index]
      if (!meta?.image || !['image/png', 'image/jpeg', 'image/jpg', 'image/webp', 'image/gif'].includes(meta.mimeType.toLowerCase())) continue
      if (item.file.size <= 20 * 1024 * 1024) {
        const raw = await readFileAsDataUrl(item.file)
        images.push(normalizeImageDataUrl(raw, meta.mimeType))
      }
    }
    const displayText = text || (selected.length ? '请分析我上传的内容。' : '')
    const promptText = buildAttachmentPrompt(displayText, uploaded)
    messages.value.push({
      id: newId('user'),
      role: 'user',
      content: displayText,
      attachments: selected.map((item, index) => ({
        attachmentId: uploaded[index]?.attachmentId,
        name: item.file.name,
        size: item.file.size,
        mimeType: item.file.type,
        relativePath: uploaded[index]?.relativePath,
        preview: item.preview || undefined,
      })),
      timestamp: Date.now(),
    })
    input.value = ''
    pendingAttachments.value = []
    resizeTextarea()
    uploading.value = false
    await scrollToBottom(true)
    await runPrompt(promptText, displayText, uploaded, images, selectedKnowledgeBaseId.value || undefined, sessionId)
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  } finally {
    uploading.value = false
  }
}

async function runPrompt(
  promptText: string,
  displayText: string,
  uploaded: UploadedAttachment[],
  images: string[],
  knowledgeBaseId: number | undefined,
  sessionId?: string,
) {
  const sid = sessionId || (await ensureSession())
  const requestId = newId('request')
  await runChatStream(sid, (context) =>
    streamAgentChat({
      message: promptText,
      displayText,
      sessionId: sid,
      images: images.length ? images : undefined,
      attachments: uploaded.map((item) => ({
        attachmentId: item.attachmentId,
        name: item.name,
        mimeType: item.mimeType,
        size: item.size,
        relativePath: item.relativePath,
      })),
      knowledgeBaseId,
      requestId,
      cursor: context.cursor,
      seenEventIds: context.eventIds,
      handlers: context.handlers,
      signal: context.signal,
    }),
  )
}

async function regenerateMessage(index: number) {
  if (streaming.value) return
  const message = messages.value[index]
  if (!message || message.role !== 'assistant') return
  let previousUser: ChatMessage | undefined
  for (let i = index - 1; i >= 0; i -= 1) {
    if (messages.value[i].role === 'user') {
      previousUser = messages.value[i]
      break
    }
  }
  if (!previousUser?.content.trim()) {
    showToast('找不到对应的用户问题')
    return
  }
  messages.value.splice(index, 1)
  await runPrompt(previousUser.content, previousUser.content, [], [], selectedKnowledgeBaseId.value || undefined)
}

async function copyMessage(message: ChatMessage) {
  const text = message.content.trim()
  if (!text) {
    showToast('没有可复制的内容')
    return
  }
  try {
    if (navigator.clipboard?.writeText) await navigator.clipboard.writeText(text)
    else {
      const textarea = document.createElement('textarea')
      textarea.value = text
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.select()
      document.execCommand('copy')
      textarea.remove()
    }
    showToast({ type: 'success', message: '回答已复制' })
  } catch {
    showToast('复制失败，请长按文字选择复制')
  }
}

function setMessageFeedback(message: ChatMessage, feedback: 'up' | 'down') {
  message.feedback = message.feedback === feedback ? undefined : feedback
  if (!message.feedback) return
  showToast({ type: 'success', message: feedback === 'up' ? '感谢反馈' : '已记录反馈' })
}

function speechText(markdown: string) {
  return markdown
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/[#>*_\x60~|]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

function speakMessageWithBrowser(message: ChatMessage, text = speechText(message.content)) {
  if (!('speechSynthesis' in window)) {
    showToast('当前浏览器不支持语音朗读')
    return
  }
  window.speechSynthesis.cancel()
  if (!text) {
    showToast('没有可朗读的文字')
    return
  }
  const utterance = new SpeechSynthesisUtterance(text)
  utterance.lang = 'zh-CN'
  utterance.rate = 1
  utterance.onend = () => {
    if (speakingMessageId.value === message.id) {
      speakingMessageId.value = ''
      setCompanionSpeaking(false)
    }
  }
  utterance.onerror = () => {
    if (speakingMessageId.value === message.id) {
      speakingMessageId.value = ''
      setCompanionSpeaking(false)
    }
  }
  speakingMessageId.value = message.id
  setCompanionSpeaking(true)
  window.speechSynthesis.speak(utterance)
}

async function speakMessage(message: ChatMessage) {
  const wasSpeaking = speakingMessageId.value === message.id
  window.speechSynthesis?.cancel()
  if (wasSpeaking) {
    speakingMessageId.value = ''
    setCompanionSpeaking(false)
    if (digitalHumanEnabled) await digitalHumanRef.value?.stop()
    return
  }

  const text = speechText(message.content)
  if (!text) {
    showToast('没有可朗读的文字')
    return
  }

  if (digitalHumanEnabled) {
    digitalHumanOpen.value = true
    await nextTick()
    speakingMessageId.value = message.id
    setCompanionSpeaking(true)
    try {
      await digitalHumanRef.value?.speak(text)
      return
    } catch {
      speakingMessageId.value = ''
      setCompanionSpeaking(false)
      showToast('本地数字人暂不可用，已切换浏览器朗读')
    }
  }

  speakingMessageId.value = ''
  setCompanionSpeaking(false)
  speakMessageWithBrowser(message, text)
}

function toggleDigitalHuman() {
  if (!digitalHumanEnabled) return
  if (digitalHumanOpen.value) {
    void digitalHumanRef.value?.stop()
    digitalHumanOpen.value = false
    speakingMessageId.value = ''
    setCompanionSpeaking(false)
  } else {
    digitalHumanOpen.value = true
  }
}

function closeDigitalHuman() {
  void digitalHumanRef.value?.stop()
  digitalHumanOpen.value = false
  speakingMessageId.value = ''
  setCompanionSpeaking(false)
}

function onDigitalHumanSpeaking(speaking: boolean) {
  if (speaking) return
  speakingMessageId.value = ''
  setCompanionSpeaking(false)
}

function beginVoiceConversation() {
  if (!canVoice.value) {
    showToast('当前账号没有语音识别权限')
    return false
  }
  if (streaming.value || uploading.value) {
    showToast('当前任务正在处理，完成后可开启语音对话')
    return false
  }
  if (voiceBusy.value) return true
  const started = startVoiceInput()
  if (started) showToast('语音对话已开启，说出“发送”可自动提交')
  return started
}

function toggleVoice() {
  if (voiceRequesting.value || voiceListening.value) {
    stopVoiceInput()
    return
  }
  if (voiceTranscribing.value) return
  beginVoiceConversation()
}

function activeVoiceLabel() {
  if (voiceTranscribing.value) return '正在识别语音…'
  if (voiceRequesting.value) return '正在请求麦克风权限…'
  if (voiceListening.value) return '正在聆听 · ' + voiceElapsedSeconds.value + ' 秒 · 说“发送”可自动提交'
  return ''
}

function openComposerSheet() {
  if (streaming.value) {
    showToast('当前任务运行中，请等待完成或取消后添加功能')
    return
  }
  textareaRef.value?.blur()
  activeSheet.value = 'composer'
}

function chooseLocalFile() {
  if (!canUpload.value) {
    showToast('当前账号没有附件上传权限')
    return
  }
  activeSheet.value = null
  nextTick(() => fileInputRef.value?.click())
}

function onFilePicked(event: Event) {
  const target = event.target as HTMLInputElement
  if (target.files?.length) addFiles(target.files)
  target.value = ''
}

async function openMyDocumentsPicker() {
  if (!canUseMyDocuments.value) {
    showToast('当前账号缺少我的文档或附件上传权限')
    return
  }
  activeSheet.value = 'my-docs'
  myDocumentsLoading.value = true
  try {
    const page = await listMyDocuments(0, 40)
    myDocuments.value = page.items || []
  } catch {
    myDocuments.value = []
  } finally {
    myDocumentsLoading.value = false
  }
}

async function chooseMyDocument(document: MyDocument) {
  try {
    const blob = await fetchMyDocumentBlob(document.id)
    const type = document.contentType && document.contentType !== 'application/octet-stream'
      ? document.contentType
      : blob.type || 'application/octet-stream'
    const file = new File([blob], document.name, {
      type,
      lastModified: new Date(document.updatedAt).getTime() || Date.now(),
    })
    addFiles([file])
    activeSheet.value = null
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

function openKnowledgeSheet() {
  activeSheet.value = 'knowledge'
}

function selectKnowledge(id: number) {
  selectedKnowledgeBaseId.value = id
  activeSheet.value = null
  showToast(id ? '已启用知识库：' + (selectedKnowledge.value?.name || '') : '已关闭知识库检索')
}

function openAgentSheet() {
  activeSheet.value = 'agents'
}

async function chooseAgent(id: number | null) {
  try {
    const sid = await ensureSession()
    const meta = await updateAgent(sid, id)
    selectedAgentId.value = meta.agentId ?? null
    activeSheet.value = null
    showToast(id ? '已切换智能体' : '已恢复默认肥鱼智能体')
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

function openSessionActions(session: SessionSummary) {
  sessionActionTarget.value = session
  activeSheet.value = 'session-actions'
}

async function pinSelectedSession() {
  const target = sessionActionTarget.value
  if (!target) return
  try {
    await updatePinned(target.sessionId, !target.pinned)
    activeSheet.value = null
    await refreshSessions()
    showToast({ type: 'success', message: target.pinned ? '已取消置顶' : '会话已置顶' })
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

function openRenameSheet() {
  const target = sessionActionTarget.value
  if (!target) return
  sessionRenameTarget.value = target
  renameTitle.value = target.title || ''
  activeSheet.value = 'session-rename'
}

async function saveSessionRename() {
  const target = sessionRenameTarget.value
  const title = renameTitle.value.trim()
  if (!target || !title) {
    showToast('请输入会话名称')
    return
  }
  try {
    await updateSessionTitle(target.sessionId, title)
    activeSheet.value = null
    await refreshSessions()
    showToast({ type: 'success', message: '会话已重命名' })
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

async function archiveSelectedSession() {
  const target = sessionActionTarget.value
  if (!target) return
  try {
    await updateArchived(target.sessionId, true)
    activeSheet.value = null
    if (currentSessionId.value === target.sessionId) await resetToEmptyChat()
    await refreshSessions()
    showToast('会话已归档')
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

async function deleteSelectedSession() {
  const target = sessionActionTarget.value
  if (!target) return
  try {
    await showConfirmDialog({
      title: '删除会话',
      message: '删除后该会话的聊天记录将从列表移除，此操作不可恢复。',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      confirmButtonColor: '#cf4545',
    })
  } catch {
    return
  }
  try {
    await deleteSession(target.sessionId)
    activeSheet.value = null
    if (currentSessionId.value === target.sessionId) await resetToEmptyChat()
    await refreshSessions()
    showToast('会话已删除')
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

async function logout() {
  try {
    cancelVoiceInput()
    controller.value?.abort()
    localStorage.removeItem('h5_last_session')
    await auth.logout()
    await router.replace('/login')
  } catch {
    await router.replace('/login')
  }
}

async function openCitation(citation: KnowledgeCitation) {
  activeSheet.value = null
  citationViewer.value = {
    citation,
    loading: true,
    error: '',
    chunks: [],
  }
  try {
    const chunks = await listKnowledgeDocumentChunks(citation.knowledgeBaseId, citation.documentId)
    if (citationViewer.value) citationViewer.value.chunks = chunks
  } catch (error) {
    if (citationViewer.value) citationViewer.value.error = extractErrorMessage(error)
  } finally {
    if (citationViewer.value) citationViewer.value.loading = false
  }
}

function canOnlineEdit(artifact: FileChange) {
  return collaboraEnabled.value && !!artifact.artifactId && collaboraExtensions.value.has(extensionOf(artifact.path))
}

function previewKindOf(path: string): ArtifactViewerState['kind'] {
  const ext = extensionOf(path)
  if (ext === 'pdf') return 'pdf'
  if (['pptx', 'ppt', 'docx', 'doc', 'xlsx', 'xls', 'odt', 'odp', 'ods', 'rtf'].includes(ext)) return 'pdf'
  if (ext === 'html' || ext === 'htm') return 'html'
  if (ext === 'md' || ext === 'markdown') return 'markdown'
  if (['png', 'jpg', 'jpeg', 'gif', 'svg', 'webp', 'bmp', 'ico'].includes(ext)) return 'image'
  if (['mp4', 'm4v', 'webm', 'mov', 'ogv', 'ogg'].includes(ext)) return 'video'
  if (['txt', 'csv', 'json', 'log', 'xml', 'yml', 'yaml', 'ini', 'css', 'js', 'ts', 'java', 'py', 'sql', 'sh'].includes(ext)) return 'text'
  return 'none'
}

function videoMimeType(path: string) {
  const ext = extensionOf(path)
  if (ext === 'webm') return 'video/webm'
  if (ext === 'mov') return 'video/quicktime'
  if (ext === 'ogv' || ext === 'ogg') return 'video/ogg'
  return 'video/mp4'
}

function revokeViewerObjectUrl() {
  if (viewerObjectUrl.value) {
    URL.revokeObjectURL(viewerObjectUrl.value)
    viewerObjectUrl.value = ''
  }
}

function closeViewer() {
  revokeViewerObjectUrl()
  viewer.value = null
  viewerLoading.value = false
}

function setViewerObjectUrl(blob: Blob, mimeType?: string) {
  revokeViewerObjectUrl()
  const value = URL.createObjectURL(mimeType ? new Blob([blob], { type: mimeType }) : blob)
  viewerObjectUrl.value = value
  return value
}

async function openArtifactPreview(artifact: FileChange) {
  if (!artifact.artifactId) {
    viewer.value = { artifact, title: fileName(artifact.path), kind: 'none', error: '该文件尚未生成可预览的对象' }
    return
  }
  const kind = previewKindOf(artifact.path)
  viewer.value = { artifact, title: fileName(artifact.path), kind: 'loading' }
  viewerLoading.value = true
  try {
    if (kind === 'pdf') {
      const blob = await request.get<Blob>(artifactPreviewPath(currentSessionId.value, artifact.artifactId), {
        responseType: 'blob',
        timeout: 180000,
      })
      viewer.value.kind = 'pdf'
      viewer.value.url = setViewerObjectUrl(blob, 'application/pdf')
    } else if (kind === 'image' || kind === 'video') {
      const blob = await request.get<Blob>(artifactContentPath(currentSessionId.value, artifact.artifactId), {
        responseType: 'blob',
        timeout: 180000,
      })
      viewer.value.kind = kind
      viewer.value.url = setViewerObjectUrl(blob, kind === 'video' ? videoMimeType(artifact.path) : undefined)
    } else if (kind === 'html' || kind === 'markdown' || kind === 'text') {
      const text = await request.get<string>(artifactContentPath(currentSessionId.value, artifact.artifactId), {
        responseType: 'text',
        timeout: 180000,
      })
      viewer.value.kind = kind
      if (kind === 'html') viewer.value.html = text
      else viewer.value.text = text
    } else {
      viewer.value.kind = 'none'
      viewer.value.error = '当前格式暂不支持在手机端直接预览，可下载后查看'
    }
  } catch (error) {
    viewer.value.kind = 'none'
    viewer.value.error = extractErrorMessage(error)
  } finally {
    viewerLoading.value = false
  }
}

function submitCollaboraLaunch(state: ArtifactViewerState, launch: CollaboraLaunch) {
  if (!state.frameName) return
  const form = document.createElement('form')
  form.method = 'POST'
  const action = new URL(launch.actionUrl, window.location.origin)
  action.searchParams.set('WOPISrc', launch.wopiSrc)
  form.action = action.toString()
  form.target = state.frameName
  form.style.display = 'none'
  const fields: Record<string, string> = {
    access_token: launch.accessToken,
    access_token_ttl: String(launch.accessTokenTtl),
    WOPISrc: launch.wopiSrc,
    ui: launch.ui || '{}',
  }
  for (const [name, value] of Object.entries(fields)) {
    const inputElement = document.createElement('input')
    inputElement.type = 'hidden'
    inputElement.name = name
    inputElement.value = value
    form.appendChild(inputElement)
  }
  document.body.appendChild(form)
  state.submitted = true
  form.submit()
  form.remove()
}

async function openCollaboraEditor(artifact: FileChange) {
  if (!canOnlineEdit(artifact) || !artifact.artifactId) {
    await openArtifactPreview(artifact)
    return
  }
  revokeViewerObjectUrl()
  const state: ArtifactViewerState = {
    artifact,
    title: fileName(artifact.path),
    kind: 'collabora',
    frameName: 'h5-collabora-' + ++collaboraSequence,
  }
  viewer.value = state
  viewerLoading.value = true
  try {
    const launch = await openCollaboraSession(artifact.artifactId, currentSessionId.value)
    if (!launch.enabled) throw new Error('在线 Office 编辑未启用')
    await nextTick()
    submitCollaboraLaunch(state, launch)
  } catch (error) {
    state.kind = 'none'
    state.error = extractErrorMessage(error)
    viewerLoading.value = false
  }
}

function onViewerFrameLoad() {
  if (viewer.value?.kind === 'collabora' && viewer.value.submitted) viewerLoading.value = false
}

async function openArtifactDefault(artifact: FileChange) {
  activeSheet.value = null
  if (canOnlineEdit(artifact)) await openCollaboraEditor(artifact)
  else await openArtifactPreview(artifact)
}

function openArtifactActions(artifact: FileChange) {
  if (viewer.value) closeViewer()
  artifactActionTarget.value = artifact
  activeSheet.value = 'artifact-actions'
}

async function previewSelectedArtifact() {
  const target = artifactActionTarget.value
  activeSheet.value = null
  if (target) await openArtifactPreview(target)
}

async function editSelectedArtifact() {
  const target = artifactActionTarget.value
  activeSheet.value = null
  if (target) await openCollaboraEditor(target)
}

async function downloadArtifactFile(target?: FileChange | null) {
  if (!target?.artifactId) {
    showToast('该文件缺少可下载的对象')
    return
  }
  try {
    await downloadArtifact(currentSessionId.value, target.artifactId, fileName(target.path))
    showToast({ type: 'success', message: '已开始下载' })
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

async function downloadSelectedArtifact() {
  await downloadArtifactFile(artifactActionTarget.value)
  activeSheet.value = null
}

async function downloadViewerArtifact() {
  await downloadArtifactFile(viewer.value?.artifact)
}

async function saveSelectedArtifact() {
  const target = artifactActionTarget.value
  if (!target?.artifactId) {
    showToast('该文件缺少保存所需的标识')
    return
  }
  if (!canSaveArtifact.value) {
    showToast('当前账号没有保存我的文档权限')
    return
  }
  try {
    await saveArtifactToMyDocuments(currentSessionId.value, target.artifactId)
    activeSheet.value = null
    showToast({ type: 'success', message: '已保存至我的文档' })
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  }
}

function openEditReview(change: FileChange) {
  revokeViewerObjectUrl()
  viewer.value = {
    artifact: change,
    title: fileName(change.path) + ' · 修改记录',
    kind: 'text',
    text: change.diff,
  }
  viewerLoading.value = false
}

function openArtifactsSheet() {
  activeSheet.value = 'artifacts'
}

function typeForBlock(block: HTMLElement) {
  return block.dataset.blockKind === 'svg' ? 'image/svg+xml;charset=utf-8' : 'text/html;charset=utf-8'
}

function sourceForBlock(block: HTMLElement) {
  const source = block.querySelector<HTMLTemplateElement>('.block-source')
  return source?.content.textContent || ''
}

function nameForBlock(block: HTMLElement) {
  const raw = block.dataset.blockTitle || 'html-content'
  const extension = block.dataset.blockKind === 'svg' ? 'svg' : 'html'
  return raw.replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_').trim().slice(0, 70) + '.' + extension
}

function onSandboxClick(event: MouseEvent) {
  const target = event.target as HTMLElement | null
  if (!target || !chatScrollRef.value?.contains(target)) return
  const block = target.closest<HTMLElement>('.sandbox-block')
  if (!block) return
  if (target.closest('[data-block-fullscreen]')) {
    if (document.fullscreenElement === block) document.exitFullscreen().catch(() => {})
    else block.requestFullscreen?.().catch(() => showToast('当前浏览器未允许全屏'))
  } else if (target.closest('[data-block-download]')) {
    const source = sourceForBlock(block)
    if (!source.trim()) return
    const url = URL.createObjectURL(new Blob([source], { type: typeForBlock(block) }))
    const link = document.createElement('a')
    link.href = url
    link.download = nameForBlock(block)
    link.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 0)
  } else if (target.closest('[data-block-add]')) {
    const source = sourceForBlock(block)
    if (!source.trim()) return
    addFiles([new File([source], nameForBlock(block), { type: typeForBlock(block) })])
  } else if (target.closest('[data-widget-reload]')) {
    const frame = block.querySelector<HTMLIFrameElement>('iframe')
    if (frame) frame.srcdoc = frame.srcdoc
  }
}

function onSandboxMessage(event: MessageEvent) {
  const data = event.data as Record<string, unknown> | null
  if (!data || typeof data !== 'object') return
  const id = data[HEIGHT_MESSAGE_KEY]
  if (typeof id !== 'string') return
  const height = Number(data.height)
  if (!(height > 0) || height > 8000) return
  const frames = document.querySelectorAll<HTMLIFrameElement>('iframe[data-wb-id]')
  for (const frame of frames) {
    if (frame.dataset.wbId !== id || frame.contentWindow !== event.source) continue
    if (frame.closest('.sandbox-block')?.classList.contains('is-fullscreen')) return
    frame.style.height = Math.max(180, Math.min(height, 760)) + 'px'
    return
  }
}

function onFullscreenChange() {
  for (const block of document.querySelectorAll<HTMLElement>('.sandbox-block')) {
    const frame = block.querySelector<HTMLIFrameElement>('iframe')
    const active = document.fullscreenElement === block
    block.classList.toggle('is-fullscreen', active)
    if (frame) {
      frame.style.width = '100%'
      frame.style.height = active ? '100dvh' : ''
      frame.contentWindow?.postMessage({ [FULLSCREEN_MESSAGE_KEY]: active }, '*')
    }
  }
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && viewer.value) closeViewer()
}

watch(input, resizeTextarea)
watch(
  () => sheetVisible.value || !!viewer.value || drawerOpen.value,
  (covered) => {
    if (!covered) return
    clearFloatingGesture()
    floatingHintVisible.value = false
  },
)

onMounted(async () => {
  refreshMiniCompanion()
  document.addEventListener('fullscreenchange', onFullscreenChange)
  document.addEventListener('keydown', onKeydown)
  document.addEventListener('click', onSandboxClick)
  window.addEventListener('message', onSandboxMessage)
  window.addEventListener('resize', syncViewportHeight)
  window.visualViewport?.addEventListener('resize', syncViewportHeight)
  syncViewportHeight()
  initializeFloatingPosition()

  removeVoiceAdapter = registerVoiceInputAdapter({
    getText: () => input.value,
    setText: (text) => {
      input.value = text
      resizeTextarea()
    },
    onSendCommand: (text) => {
      if (streaming.value) return false
      input.value = text
      void sendMessage()
      return true
    },
  })

  await Promise.allSettled([
    auth.loadProfile(),
    loadModelConfig(),
    refreshSessions(),
    loadKnowledgeBases(),
    loadAgents(),
    loadCollaboraConfig(),
  ])
  await loadNewChatOptions()
  // 登录成功时已清空上次会话，因此登录后进入空白新对话；
  // 已登录用户刷新页面时仍可恢复上次会话。
  const last = localStorage.getItem('h5_last_session')
  if (last && sessions.value.some((item) => item.sessionId === last)) {
    await selectSession(last, true)
  } else {
    await resetToEmptyChat(false)
  }
})

onBeforeUnmount(() => {
  streamRevision += 1
  controller.value?.abort()
  cancelVoiceInput()
  removeVoiceAdapter?.()
  window.clearInterval(streamTimer)
  window.cancelAnimationFrame(scrollFrame)
  document.removeEventListener('fullscreenchange', onFullscreenChange)
  document.removeEventListener('keydown', onKeydown)
  document.removeEventListener('click', onSandboxClick)
  window.removeEventListener('message', onSandboxMessage)
  window.removeEventListener('resize', syncViewportHeight)
  window.visualViewport?.removeEventListener('resize', syncViewportHeight)
  window.speechSynthesis?.cancel()
  setCompanionSpeaking(false)
  clearFloatingGesture()
  window.clearTimeout(floatingHintTimer)
  releasePreviewUrls()
  revokeViewerObjectUrl()
})
</script>

<template>
  <div ref="chatPageRef" class="chat-page">
    <header class="chat-header safe-top">
      <button class="icon-btn header-btn" type="button" aria-label="打开会话列表" @click="drawerOpen = true">
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h16M4 12h16M4 17h11" /></svg>
      </button>
      <div class="header-center">
        <strong>{{ currentTitle }}</strong>
        <span :class="{ live: streaming }">{{ streaming ? '正在执行任务…' : modelLabel }}</span>
      </div>
      <div class="header-actions">
        <button
          v-if="digitalHumanEnabled"
          class="icon-btn header-btn digital-human-btn"
          :class="{ active: digitalHumanOpen }"
          type="button"
          aria-label="打开数字人"
          :title="digitalHumanOpen ? '收起数字人' : '打开数字人'"
          @click="toggleDigitalHuman"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <rect x="4" y="5.5" width="16" height="12" rx="3" />
            <circle cx="12" cy="10.5" r="2.2" />
            <path d="M8.4 15.2c.8-1.4 2-2.1 3.6-2.1s2.8.7 3.6 2.1M9 20h6" />
          </svg>
        </button>
        <button class="icon-btn header-btn new-btn" type="button" aria-label="新建聊天" @click="openNewChatDialog">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg>
        </button>
      </div>
    </header>

    <SessionDrawer
      :open="drawerOpen"
      :sessions="sessions"
      :current-session-id="currentSessionId"
      :username="auth.username"
      :loading="sessionsLoading"
      :companion-variant="companionVariant"
      :companion-label="companionName"
      @close="drawerOpen = false"
      @new-chat="openNewChatDialog"
      @select="selectSession"
      @more="openSessionActions"
      @logout="logout"
    />

    <main ref="chatScrollRef" class="chat-scroll" @scroll.passive="onScroll">
      <section v-if="!messages.length && !streaming" class="welcome-panel">
        <div class="welcome-aura">
          <span class="aura-ring ring-one" />
          <span class="aura-ring ring-two" />
          <span class="welcome-avatar thinking">
            <MiniCompanionAvatar :variant="companionVariant" :label="companionName" />
          </span>
        </div>
        <p class="welcome-eyebrow">FAT FISH · AI COMPANION</p>
        <h1>今天想让肥鱼帮你做什么？</h1>
        <p class="welcome-copy">可以直接提问，也可以上传文档、启用知识库或选择自定义智能体。</p>
      </section>

      <div v-else class="message-list">
        <article
          v-for="(message, index) in messages"
          :key="message.id"
          class="message-row"
          :class="message.role"
        >
          <template v-if="message.role === 'user'">
            <div class="user-bubble">
              <img v-if="message.image" :src="message.image" class="user-image" alt="用户图片" />
              <p v-if="message.content">{{ message.content }}</p>
              <div v-if="message.attachments?.length" class="message-attachments">
                <div v-for="file in message.attachments" :key="file.name + file.size" class="attachment-chip">
                  <img v-if="file.preview" :src="file.preview" alt="" />
                  <span v-else class="file-badge">{{ fileTypeLabel(file.name) }}</span>
                  <span>{{ file.name }}</span>
                </div>
              </div>
            </div>
            <time class="message-time">{{ formatMessageTime(message.timestamp) }}</time>
          </template>

          <template v-else>
            <div class="assistant-header">
              <span class="message-avatar">
                <MiniCompanionAvatar
                  :variant="companionVariant"
                  :label="companionName"
                  :speaking="speakingMessageId === message.id"
                />
              </span>
              <strong class="companion-label">{{ companionName }}</strong>
            </div>
            <div class="assistant-content">
              <button
                v-if="message.timeline?.length"
                class="process-toggle"
                type="button"
                @click="message.thinkingExpanded = !message.thinkingExpanded"
              >
                <span v-if="message.durationMs" class="process-time">用时 {{ formatElapsed(message.durationMs) }}</span>
                <span class="process-steps">{{ message.timeline.length }} 项</span>
                <svg :class="{ open: message.thinkingExpanded }" viewBox="0 0 16 16" aria-hidden="true">
                  <path d="m3.5 6 4.5 4.5L12.5 6" />
                </svg>
              </button>

              <div v-if="message.thinkingExpanded && message.timeline?.length" class="history-process">
                <H5ProcessTimeline :entries="message.timeline" />
              </div>

              <div v-if="message.content" class="assistant-bubble markdown-message" :class="{ error: message.error }">
                <MarkdownContent :content="message.content" />
              </div>

              <div v-if="message.citations?.length" class="citation-zone">
                <span class="citation-title">引用文档</span>
                <div class="citation-list">
                  <button
                    v-for="citation in message.citations"
                    :key="citation.knowledgeBaseId + '-' + citation.documentId"
                    type="button"
                    class="citation-chip"
                    @click="openCitation(citation)"
                  >
                    <svg viewBox="0 0 18 18" aria-hidden="true"><path d="M5 3.5h6l2 2V15H5zM11 3.5V6h2M7 8.5h4M7 11h4" /></svg>
                    <span>{{ citation.documentName }}</span>
                  </button>
                </div>
              </div>

              <div v-if="message.artifacts?.length" class="artifact-cards">
                <div v-for="artifact in message.artifacts.slice(0, 3)" :key="artifact.path" class="artifact-card">
                  <button class="artifact-main" type="button" @click="openArtifactDefault(artifact)">
                    <span class="artifact-icon">{{ fileTypeLabel(fileName(artifact.path)) }}</span>
                    <span class="artifact-copy">
                      <strong>{{ fileName(artifact.path) }}</strong>
                      <small>{{ artifactType(artifact.path) }}<template v-if="artifact.sizeBytes"> · {{ formatBytes(artifact.sizeBytes) }}</template></small>
                    </span>
                  </button>
                  <button class="artifact-more" type="button" aria-label="产物操作" @click="openArtifactActions(artifact)">
                    <svg viewBox="0 0 20 20" aria-hidden="true"><circle cx="4" cy="10" r="1.2" /><circle cx="10" cy="10" r="1.2" /><circle cx="16" cy="10" r="1.2" /></svg>
                  </button>
                </div>
                <button
                  v-if="message.artifacts.length > 3"
                  class="show-all-artifacts"
                  type="button"
                  @click="openArtifactsSheet"
                >
                  查看全部产物（{{ message.artifacts.length }}）
                </button>
              </div>

              <div v-if="message.editedFiles?.length" class="edit-card">
                <div class="edit-card-head">
                  <strong>已编辑 {{ message.editedFiles.length }} 个文件</strong>
                  <span class="add-count">+{{ message.editedFiles.reduce((sum, item) => sum + item.added, 0) }}</span>
                  <span class="del-count">-{{ message.editedFiles.reduce((sum, item) => sum + item.removed, 0) }}</span>
                </div>
                <button
                  v-for="change in message.editedFiles.slice(0, 3)"
                  :key="change.seq"
                  type="button"
                  class="edit-row"
                  @click="openEditReview(change)"
                >
                  <span>{{ fileName(change.path) }}</span>
                  <small>+{{ change.added }} / -{{ change.removed }}</small>
                </button>
              </div>

              <div v-if="message.content || message.timeline?.length" class="message-actions">
                <button type="button" title="复制回答" aria-label="复制回答" @click="copyMessage(message)">
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <rect x="8" y="8" width="11" height="11" rx="2" />
                    <path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2" />
                  </svg>
                </button>
                <button
                  type="button"
                  title="回答有帮助"
                  aria-label="回答有帮助"
                  :class="{ active: message.feedback === 'up' }"
                  @click="setMessageFeedback(message, 'up')"
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <path d="M7 10.5 11.2 4c.4-.7 1.4-.4 1.7.3l.2.6-.9 4.1h6.1a2 2 0 0 1 1.9 2.5l-1.6 6.1a2.4 2.4 0 0 1-2.3 1.8H8.5a1.5 1.5 0 0 1-1.5-1.5v-7.4Z" />
                    <path d="M7 10.5H4.5v7.9H7" />
                  </svg>
                </button>
                <button
                  type="button"
                  title="回答没有帮助"
                  aria-label="回答没有帮助"
                  :class="{ active: message.feedback === 'down' }"
                  @click="setMessageFeedback(message, 'down')"
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <path d="m7 13.5 4.2 6.5c.4.7 1.4.4 1.7-.3l.2-.6-.9-4.1h6.1a2 2 0 0 0 1.9-2.5l-1.6-6.1a2.4 2.4 0 0 0-2.3-1.8H8.5A1.5 1.5 0 0 0 7 6.1v7.4Z" />
                    <path d="M7 13.5H4.5V5.6H7" />
                  </svg>
                </button>
                <button
                  type="button"
                  title="朗读回答"
                  aria-label="朗读回答"
                  :class="{ active: speakingMessageId === message.id }"
                  @click="speakMessage(message)"
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <path d="M4 9.5v5h3l4.5 3.5v-12L7 9.5H4Z" />
                    <path d="M15 9a4.2 4.2 0 0 1 0 6M17.8 6.2a8 8 0 0 1 0 11.6" />
                  </svg>
                </button>
                <button
                  type="button"
                  title="重新生成"
                  aria-label="重新生成"
                  :disabled="streaming"
                  @click="regenerateMessage(index)"
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <path d="M19 8a8 8 0 1 0 1 6" />
                    <path d="M19 3.8V8h-4.2" />
                  </svg>
                </button>
              </div>
            </div>
          </template>
        </article>

        <article v-if="streaming" class="message-row assistant streaming-row">
          <div class="assistant-header">
            <span class="message-avatar thinking">
              <MiniCompanionAvatar :variant="companionVariant" :label="companionName" />
            </span>
            <strong class="companion-label">{{ companionName }}</strong>
          </div>
          <div class="assistant-content">
            <div class="stream-meta">
              <span v-if="cancelRequested" class="cancel-text">正在取消，等待当前操作安全结束…</span>
              <template v-else>
                <span class="stream-spinner" aria-hidden="true" />
                <span>用时 {{ formatElapsed(streamElapsedMs) }}</span>
              </template>
            </div>

            <div v-if="streamTimeline.length" class="live-process">
              <H5ProcessTimeline
                :entries="streamTimeline"
                :active="streaming"
                :has-visible-text="!!streamText.trim()"
              />
            </div>

            <div v-if="streamText" class="assistant-bubble markdown-message">
              <MarkdownContent :content="streamText" streaming />
            </div>

            <div v-if="streamCitations.length" class="citation-zone">
              <span class="citation-title">引用文档</span>
              <div class="citation-list">
                <button
                  v-for="citation in streamCitations"
                  :key="citation.knowledgeBaseId + '-' + citation.documentId"
                  type="button"
                  class="citation-chip"
                  @click="openCitation(citation)"
                >
                  <span>{{ citation.documentName }}</span>
                </button>
              </div>
            </div>

            <div v-if="!streamText.trim() && !hasVisibleStreamProcess" class="thinking-wait">
              <span class="thinking-shimmer">正在思考</span>
              <i /><i /><i />
            </div>
          </div>
        </article>
      </div>
    </main>

    <button v-if="showJumpButton" class="jump-bottom" type="button" aria-label="回到底部" @click="scrollToBottom(true)">
      <svg viewBox="0 0 20 20" aria-hidden="true"><path d="m5 8 5 5 5-5" /></svg>
    </button>

    <footer class="composer-area safe-bottom">
      <div v-if="pendingAttachments.length" class="pending-strip">
        <div v-for="item in pendingAttachments" :key="item.key" class="pending-item">
          <img v-if="item.preview" :src="item.preview" alt="" />
          <span v-else class="pending-file-badge">{{ fileTypeLabel(item.file.name) }}</span>
          <div>
            <strong>{{ item.file.name }}</strong>
            <small>{{ formatBytes(item.file.size) }}</small>
          </div>
          <button type="button" aria-label="移除附件" @click="removePendingAttachment(item.key)">×</button>
        </div>
      </div>

      <div v-if="voiceBusy || voiceError" class="voice-status" :class="{ error: !!voiceError && !voiceBusy }">
        <span v-if="voiceBusy" class="voice-wave"><i /><i /><i /></span>
        <span>{{ voiceError && !voiceBusy ? voiceError : activeVoiceLabel() }}</span>
        <button v-if="voiceBusy" type="button" @click="stopVoiceInput">停止</button>
      </div>

      <div v-if="selectedKnowledge || selectedAgent" class="context-chips">
        <button v-if="selectedKnowledge" type="button" @click="selectKnowledge(0)">
          知识库 · {{ selectedKnowledge.name }} ×
        </button>
        <button v-if="selectedAgent" type="button" @click="chooseAgent(null)">
          智能体 · {{ selectedAgent.name }} ×
        </button>
      </div>

      <div class="composer-box" :class="{ streaming, uploading }">
        <button class="composer-plus" type="button" aria-label="添加功能" @click="openComposerSheet">
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5v14M5 12h14" /></svg>
        </button>
        <textarea
          ref="textareaRef"
          v-model="input"
          rows="1"
          enterkeyhint="enter"
          placeholder="给肥鱼发消息…"
          aria-label="消息输入框"
          @keydown.ctrl.enter.prevent="sendMessage()"
          @keydown.meta.enter.prevent="sendMessage()"
        />
        <button
          v-if="canVoice"
          class="composer-mic"
          type="button"
          :class="{ active: voiceListening, busy: voiceBusy }"
          :disabled="voiceTranscribing"
          :aria-label="voiceListening ? '停止语音输入' : '语音输入'"
          @click="toggleVoice"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <rect x="9" y="4" width="6" height="11" rx="3" />
            <path d="M6 11.5a6 6 0 0 0 12 0M12 17.5V21M8.5 21h7" />
          </svg>
          <span v-if="voiceListening" class="level-ring" :style="{ transform: 'scale(' + (1 + voiceInputLevel / 140) + ')' }" />
        </button>
        <button
          v-if="streaming"
          class="composer-stop"
          type="button"
          :disabled="cancelling || cancelRequested"
          aria-label="取消当前任务"
          @click="cancelCurrentTurn"
        >
          <span />
        </button>
        <button
          v-else
          class="composer-send"
          type="button"
          :disabled="!canSend"
          aria-label="发送消息"
          @click="sendMessage()"
        >
          <span v-if="uploading" class="send-spinner" />
          <svg v-else viewBox="0 0 24 24" aria-hidden="true"><path d="M12 19V5M6 11l6-6 6 6" /></svg>
        </button>
      </div>
      <input ref="fileInputRef" class="hidden-file-input" type="file" multiple @change="onFilePicked" />
    </footer>

    <button
      v-if="floatingReady && !sheetVisible && !viewer && !drawerOpen"
      ref="floatingCompanionRef"
      class="floating-companion"
      :class="{
        dragging: floatingDragging,
        holding: floatingHolding,
        listening: voiceListening || voiceRequesting,
        transcribing: voiceTranscribing,
        thinking: streaming,
      }"
      :style="{ left: floatingPosition.x + 'px', top: floatingPosition.y + 'px' }"
      type="button"
      :aria-label="voiceListening ? '停止语音对话' : '长按开启语音对话，拖动移动'"
      @pointerdown="onFloatingPointerDown"
      @pointermove="onFloatingPointerMove"
      @pointerup="onFloatingPointerUp"
      @pointercancel="onFloatingPointerCancel"
      @contextmenu.prevent
      @keydown.enter.prevent="beginVoiceConversation"
      @keydown.space.prevent="toggleVoice"
    >
      <svg v-if="floatingHolding" class="floating-hold-ring" viewBox="0 0 64 64" aria-hidden="true">
        <circle cx="32" cy="32" r="29" pathLength="100" />
      </svg>
      <span v-if="voiceListening || voiceRequesting" class="floating-pulse-ring" aria-hidden="true" />
      <span class="floating-avatar-shell">
        <MiniCompanionAvatar
          :variant="companionVariant"
          :label="companionName"
          :speaking="!!speakingMessageId || voiceListening"
        />
      </span>
      <span v-if="floatingHintText" class="floating-hint">{{ floatingHintText }}</span>
    </button>

    <DigitalHumanPanel
      v-if="digitalHumanEnabled"
      ref="digitalHumanRef"
      :visible="digitalHumanOpen && !drawerOpen"
      :label="companionName + '数字人'"
      @close="closeDigitalHuman"
      @speaking="onDigitalHumanSpeaking"
    />

    <Transition name="sheet-fade">
      <div v-if="sheetVisible" class="sheet-backdrop" @click="closeSheet" />
    </Transition>
    <Transition name="sheet-slide">
      <section v-if="sheetVisible" class="mobile-sheet safe-bottom" role="dialog" aria-modal="true">
        <div class="sheet-grip" />

        <template v-if="citationViewer">
          <div class="sheet-head">
            <div>
              <h3 class="sheet-title">{{ citationViewer.citation.documentName }}</h3>
              <p class="sheet-subtitle">引用片段 · 第 {{ citationViewer.citation.chunkIndex + 1 }} 段</p>
            </div>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body citation-sheet-body">
            <blockquote v-if="citationViewer.citation.excerpt" class="citation-excerpt">
              {{ citationViewer.citation.excerpt }}
            </blockquote>
            <p class="citation-position">
              文档片段：第 {{ citationViewer.citation.chunkIndex + 1 }} 段 · 相似度
              {{ Math.round((citationViewer.citation.score || 0) * 100) }}%
            </p>
            <div v-if="citationViewer.loading" class="sheet-loading"><span class="mini-spinner" />正在读取文档内容…</div>
            <p v-else-if="citationViewer.error" class="sheet-error">{{ citationViewer.error }}</p>
            <div v-else-if="citationViewer.chunks.length" class="chunk-list">
              <article
                v-for="chunk in citationViewer.chunks"
                :key="chunk.chunkIndex"
                class="chunk-card"
                :class="{ current: chunk.chunkIndex === citationViewer.citation.chunkIndex }"
              >
                <header>
                  <strong>{{ chunk.sourceName }}</strong>
                  <span>第 {{ chunk.chunkIndex + 1 }} 段</span>
                </header>
                <p>{{ chunk.content }}</p>
              </article>
            </div>
            <div v-else class="empty-state"><strong>暂无文档片段</strong></div>
          </div>
        </template>

        <template v-else-if="activeSheet === 'new-chat'">
          <div class="sheet-head">
            <div>
              <h3 class="sheet-title">新建会话</h3>
              <p class="sheet-subtitle">选择会话分组和工具访问权限</p>
            </div>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body new-chat-sheet">
            <div class="new-chat-field">
              <span class="new-chat-label">分组</span>
              <button class="new-chat-picker" type="button" @click="toggleNewChatPicker('group')">
                <svg viewBox="0 0 20 20" aria-hidden="true"><path d="M3.5 5.5h5l1.2 1.7h6.8v7.8h-13z" /></svg>
                <span>{{ selectedGroupName }}</span>
                <svg class="picker-arrow" :class="{ open: newChatPicker === 'group' }" viewBox="0 0 16 16" aria-hidden="true"><path d="m3.5 6 4.5 4.5L12.5 6" /></svg>
              </button>
            </div>

            <div v-if="newChatPicker === 'group'" class="new-chat-picker-panel">
              <input v-model="groupQuery" class="group-search" placeholder="搜索分组" />
              <div class="group-pick-list">
                <button
                  type="button"
                  :class="{ selected: !newSessionGroupId }"
                  @click="selectNewSessionGroup('')"
                >
                  <svg viewBox="0 0 20 20" aria-hidden="true"><path d="M3.5 5.5h5l1.2 1.7h6.8v7.8h-13z" /></svg>
                  <span>默认工作区</span>
                  <small>默认</small>
                  <i v-if="!newSessionGroupId">✓</i>
                </button>
                <button
                  v-for="group in visibleChatGroups"
                  :key="group.groupId"
                  type="button"
                  :class="{ selected: newSessionGroupId === group.groupId }"
                  @click="selectNewSessionGroup(group.groupId)"
                >
                  <svg viewBox="0 0 20 20" aria-hidden="true"><path d="M3.5 5.5h5l1.2 1.7h6.8v7.8h-13z" /></svg>
                  <span>{{ group.name }}</span>
                  <i v-if="newSessionGroupId === group.groupId">✓</i>
                </button>
                <p v-if="!visibleChatGroups.length" class="group-pick-empty">没有匹配的分组</p>
              </div>
              <div v-if="auth.hasPermi('chat:group:manage')" class="new-group-row">
                <input
                  v-model="newGroupName"
                  maxlength="40"
                  placeholder="输入新分组名称"
                  @keydown.enter.prevent="createNewGroup"
                />
                <button type="button" :disabled="creatingGroup" @click="createNewGroup">
                  {{ creatingGroup ? '创建中' : '新建分组' }}
                </button>
              </div>
            </div>

            <div class="new-chat-field">
              <span class="new-chat-label">权限</span>
              <button class="new-chat-picker" type="button" @click="toggleNewChatPicker('permission')">
                <svg viewBox="0 0 20 20" aria-hidden="true"><path d="M10 2.8 16 5v4.5c0 3.8-2.2 6.2-6 7.7-3.8-1.5-6-3.9-6-7.7V5z" /></svg>
                <span>{{ selectedPermissionLabel }}</span>
                <svg class="picker-arrow" :class="{ open: newChatPicker === 'permission' }" viewBox="0 0 16 16" aria-hidden="true"><path d="m3.5 6 4.5 4.5L12.5 6" /></svg>
              </button>
            </div>

            <div v-if="newChatPicker === 'permission'" class="new-chat-picker-panel permission-list">
              <button
                v-for="option in permissionOptions"
                :key="option.id"
                type="button"
                :class="{ selected: newSessionPermission === option.id }"
                @click="selectNewSessionPermission(option.id)"
              >
                <span>
                  <strong>{{ option.label }}</strong>
                  <small>{{ permissionDescription(option.id) }}</small>
                </span>
                <i v-if="newSessionPermission === option.id">✓</i>
              </button>
              <p v-if="!permissionOptions.length" class="group-pick-empty">正在读取权限选项…</p>
            </div>

            <div class="new-chat-actions">
              <button class="secondary-btn" type="button" :disabled="creatingSession" @click="closeSheet">取消</button>
              <button class="primary-btn" type="button" :disabled="creatingSession" @click="confirmNewChat">
                {{ creatingSession ? '创建中…' : '创建' }}
              </button>
            </div>
          </div>
        </template>

        <template v-else-if="activeSheet === 'composer'">
          <div class="sheet-head">
            <h3 class="sheet-title">添加到对话</h3>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body action-list">
            <button type="button" :disabled="!canUpload" @click="chooseLocalFile">
              <span class="action-icon teal">＋</span>
              <span><strong>本地文件</strong><small>上传图片、PDF、Office 或代码文件</small></span>
            </button>
            <button type="button" :disabled="!canUseMyDocuments" @click="openMyDocumentsPicker">
              <span class="action-icon orange">文</span>
              <span><strong>我的文档</strong><small>从已保存的文档中选择附件</small></span>
            </button>
            <button type="button" @click="openKnowledgeSheet">
              <span class="action-icon blue">知</span>
              <span><strong>知识库</strong><small>{{ selectedKnowledge ? '当前：' + selectedKnowledge.name : '为本次对话启用知识检索' }}</small></span>
            </button>
            <button type="button" @click="openAgentSheet">
              <span class="action-icon coral">鱼</span>
              <span><strong>智能体</strong><small>{{ selectedAgent ? '当前：' + selectedAgent.name : '默认：肥鱼智能体' }}</small></span>
            </button>
          </div>
        </template>

        <template v-else-if="activeSheet === 'my-docs' || activeSheet === 'artifacts'">
          <div class="sheet-head">
            <div>
              <h3 class="sheet-title">{{ activeSheet === 'my-docs' ? '选择我的文档' : '全部产物' }}</h3>
              <p class="sheet-subtitle">{{ activeSheet === 'my-docs' ? '点击文档添加到当前消息' : allArtifacts.length + ' 个文件' }}</p>
            </div>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body">
            <template v-if="activeSheet === 'my-docs'">
              <div v-if="myDocumentsLoading" class="sheet-loading"><span class="mini-spinner" />正在加载…</div>
              <div v-else-if="!myDocuments.length" class="empty-state"><strong>还没有我的文档</strong></div>
              <button
                v-for="document in myDocuments"
                :key="document.id"
                class="document-row"
                type="button"
                @click="chooseMyDocument(document)"
              >
                <span class="document-badge">{{ fileTypeLabel(document.name) }}</span>
                <span><strong>{{ document.name }}</strong><small>{{ formatBytes(document.sizeBytes) }} · {{ formatMessageTime(new Date(document.updatedAt).getTime()) }}</small></span>
              </button>
            </template>
            <template v-else>
              <div v-if="!allArtifacts.length" class="empty-state"><strong>当前会话还没有产物</strong></div>
              <div v-for="artifact in allArtifacts" :key="artifact.path" class="artifact-card">
                <button class="artifact-main" type="button" @click="openArtifactDefault(artifact)">
                  <span class="artifact-icon">{{ fileTypeLabel(fileName(artifact.path)) }}</span>
                  <span class="artifact-copy"><strong>{{ fileName(artifact.path) }}</strong><small>{{ artifactType(artifact.path) }}</small></span>
                </button>
                <button class="artifact-more" type="button" @click="openArtifactActions(artifact)">⋯</button>
              </div>
            </template>
          </div>
        </template>

        <template v-else-if="activeSheet === 'knowledge'">
          <div class="sheet-head">
            <h3 class="sheet-title">选择知识库</h3>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body action-list">
            <button type="button" :class="{ selected: !selectedKnowledgeBaseId }" @click="selectKnowledge(0)">
              <span class="action-icon neutral">无</span>
              <span><strong>不使用知识库</strong><small>仅根据当前消息与附件回答</small></span>
              <span v-if="!selectedKnowledgeBaseId" class="selected-check">✓</span>
            </button>
            <button
              v-for="base in knowledgeBases"
              :key="base.id"
              type="button"
              :class="{ selected: selectedKnowledgeBaseId === base.id }"
              @click="selectKnowledge(base.id)"
            >
              <span class="action-icon blue">知</span>
              <span><strong>{{ base.name }}</strong><small>{{ base.description || base.documentCount + ' 份文档 · ' + base.chunkCount + ' 个片段' }}</small></span>
              <span v-if="selectedKnowledgeBaseId === base.id" class="selected-check">✓</span>
            </button>
            <div v-if="!knowledgeBases.length" class="empty-state"><strong>暂无可选知识库</strong></div>
          </div>
        </template>

        <template v-else-if="activeSheet === 'agents'">
          <div class="sheet-head">
            <h3 class="sheet-title">选择智能体</h3>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body action-list">
            <button type="button" :class="{ selected: selectedAgentId === null }" @click="chooseAgent(null)">
              <span class="action-icon coral">鱼</span>
              <span><strong>肥鱼智能体</strong><small>默认通用助手</small></span>
              <span v-if="selectedAgentId === null" class="selected-check">✓</span>
            </button>
            <button
              v-for="agent in agents"
              :key="agent.id"
              type="button"
              :class="{ selected: selectedAgentId === agent.id }"
              @click="chooseAgent(agent.id)"
            >
              <span class="action-icon teal">智</span>
              <span><strong>{{ agent.name }}</strong><small>{{ agent.outputMode || 'MARKDOWN' }} · 自定义智能体</small></span>
              <span v-if="selectedAgentId === agent.id" class="selected-check">✓</span>
            </button>
          </div>
        </template>

        <template v-else-if="activeSheet === 'session-actions' && sessionActionTarget">
          <div class="sheet-head">
            <div>
              <h3 class="sheet-title">会话操作</h3>
              <p class="sheet-subtitle">{{ sessionActionTarget.title || '新对话' }}</p>
            </div>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body action-list compact-actions">
            <button v-if="auth.hasPermi('agent:chat:pin')" type="button" @click="pinSelectedSession">
              <span class="action-icon orange">顶</span><span><strong>{{ sessionActionTarget.pinned ? '取消置顶' : '置顶会话' }}</strong></span>
            </button>
            <button v-if="auth.hasPermi('agent:chat:rename')" type="button" @click="openRenameSheet">
              <span class="action-icon teal">改</span><span><strong>重命名会话</strong></span>
            </button>
            <button v-if="auth.hasPermi('agent:chat:archive')" type="button" @click="archiveSelectedSession">
              <span class="action-icon blue">归</span><span><strong>归档会话</strong></span>
            </button>
            <button v-if="auth.hasPermi('agent:chat:remove')" type="button" class="danger-action" @click="deleteSelectedSession">
              <span class="action-icon red">删</span><span><strong>删除会话</strong></span>
            </button>
          </div>
        </template>

        <template v-else-if="activeSheet === 'session-rename'">
          <div class="sheet-head">
            <h3 class="sheet-title">重命名会话</h3>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body rename-body">
            <input v-model="renameTitle" maxlength="80" autofocus placeholder="输入新的会话名称" />
            <button class="primary-btn" type="button" @click="saveSessionRename">保存名称</button>
          </div>
        </template>

        <template v-else-if="activeSheet === 'artifact-actions' && artifactActionTarget">
          <div class="sheet-head">
            <div>
              <h3 class="sheet-title">{{ selectedDocumentTitle }}</h3>
              <p class="sheet-subtitle">{{ artifactType(artifactActionTarget.path) }}</p>
            </div>
            <button class="sheet-close" type="button" aria-label="关闭" @click="closeSheet">×</button>
          </div>
          <div class="sheet-body action-list compact-actions">
            <button v-if="canOnlineEdit(artifactActionTarget)" type="button" @click="editSelectedArtifact">
              <span class="action-icon orange">编</span><span><strong>LibreOffice 在线编辑</strong><small>全屏编辑并保存回原文件</small></span>
            </button>
            <button type="button" @click="previewSelectedArtifact">
              <span class="action-icon teal">看</span><span><strong>打开预览</strong></span>
            </button>
            <button type="button" @click="downloadSelectedArtifact">
              <span class="action-icon blue">下</span><span><strong>下载文件</strong></span>
            </button>
            <button v-if="canSaveArtifact" type="button" @click="saveSelectedArtifact">
              <span class="action-icon orange">存</span><span><strong>保存至我的文档</strong></span>
            </button>
          </div>
        </template>
      </section>
    </Transition>

    <Transition name="viewer">
      <section v-if="viewer" class="viewer-overlay safe-top safe-bottom" role="dialog" aria-modal="true">
        <header class="viewer-header">
          <button class="viewer-icon-btn" type="button" aria-label="关闭查看页" @click="closeViewer">
            <svg viewBox="0 0 24 24"><path d="m15 5-7 7 7 7" /></svg>
          </button>
          <div class="viewer-title">
            <strong>{{ viewer.title }}</strong>
            <small>{{ artifactType(viewer.artifact.path) }}</small>
          </div>
          <div class="viewer-actions">
            <button
              v-if="canOnlineEdit(viewer.artifact) && viewer.kind !== 'collabora'"
              type="button"
              @click="openCollaboraEditor(viewer.artifact)"
            >
              编辑
            </button>
            <button v-if="viewer.artifact.artifactId" type="button" @click="openArtifactActions(viewer.artifact)">更多</button>
          </div>
        </header>

        <div class="viewer-body">
          <iframe
            v-if="viewer.kind === 'collabora' && viewer.frameName"
            class="viewer-frame"
            :name="viewer.frameName"
            :title="viewer.title"
            allow="clipboard-read; clipboard-write; fullscreen"
            allowfullscreen
            @load="onViewerFrameLoad"
          />
          <div v-if="viewerLoading" class="viewer-loading" :class="{ overlay: viewer.kind === 'collabora' }">
            <span class="large-spinner" />
            <strong>{{ viewer.kind === 'collabora' ? '正在启动在线编辑…' : '正在加载预览…' }}</strong>
            <small v-if="viewer.artifact.path">首次打开 Office 文件可能需要几秒</small>
          </div>
          <template v-else-if="viewer.kind !== 'collabora'">
            <iframe v-if="viewer.kind === 'pdf'" class="viewer-frame" :src="viewer.url" :title="viewer.title" />
            <iframe
              v-else-if="viewer.kind === 'html'"
              class="viewer-frame"
              :srcdoc="viewer.html"
              sandbox=""
              :title="viewer.title"
            />
            <img v-else-if="viewer.kind === 'image'" class="viewer-media" :src="viewer.url" :alt="viewer.title" />
            <video
              v-else-if="viewer.kind === 'video'"
              class="viewer-media"
              :src="viewer.url"
              controls
              playsinline
              preload="metadata"
            />
            <div v-else-if="viewer.kind === 'markdown'" class="viewer-document">
              <MarkdownContent :content="viewer.text || ''" />
            </div>
            <pre v-else-if="viewer.kind === 'text'" class="viewer-text">{{ viewer.text }}</pre>
            <div v-else class="viewer-empty">
              <strong>暂时无法预览</strong>
              <p>{{ viewer.error || '可以下载文件后使用对应应用打开。' }}</p>
              <button
                v-if="viewer.artifact.artifactId"
                class="primary-btn"
                type="button"
                @click="downloadViewerArtifact"
              >
                下载文件
              </button>
            </div>
          </template>
        </div>
      </section>
    </Transition>
  </div>
</template>

<style scoped src="./ChatView.css"></style>
