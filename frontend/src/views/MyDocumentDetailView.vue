<template>
  <div class="hg-view document-detail-page">
    <div class="detail-topbar">
      <el-button :icon="ArrowLeft" @click="goBack">返回我的文档</el-button>
      <div class="topbar-actions">
        <el-button :icon="Refresh" :loading="refreshing" @click="refreshInfo">刷新信息</el-button>
        <el-button
          v-if="canDownload"
          :icon="Download"
          :loading="downloading"
          :disabled="!documentInfo"
          @click="download"
        >
          下载
        </el-button>
        <el-button
          v-if="canOnlineEdit"
          type="primary"
          :icon="Edit"
          :loading="viewKind === 'loading' && openingEditor"
          @click="startOnlineEdit"
        >
          在线编辑
        </el-button>
      </div>
    </div>

    <section v-if="documentInfo" class="document-hero">
      <span class="hero-file-badge" :class="fileTone(documentInfo.name)">
        {{ fileLabel(documentInfo.name) }}
      </span>
      <div class="hero-main">
        <h1 :title="documentInfo.name">{{ documentInfo.name }}</h1>
        <div class="hero-meta">
          <span>{{ formatBytes(documentInfo.sizeBytes) }}</span>
          <span>修改于 {{ formatDate(documentInfo.updatedAt) }}</span>
          <span>来源：{{ sourceLabel(documentInfo) }}</span>
        </div>
      </div>
    </section>

    <section v-else-if="!loadingDocument" class="load-failed">
      <el-icon><Document /></el-icon>
      <strong>{{ errorMessage || '文档不存在或已被删除' }}</strong>
      <el-button @click="goBack">返回列表</el-button>
    </section>

    <section v-if="documentInfo" ref="viewerCardRef" class="viewer-card">
      <div class="viewer-head">
        <div class="viewer-head-title">
          <span class="viewer-status-dot" :class="{ active: viewKind === 'collabora' && !viewerLoading }"></span>
          <span>{{ viewerHeading }}</span>
        </div>
        <div class="viewer-head-actions">
          <span class="viewer-head-hint">{{ viewHint }}</span>
          <el-button
            v-if="canToggleFullscreen"
            class="viewer-fullscreen-btn"
            size="small"
            :icon="FullScreen"
            :title="viewerFullscreen ? '退出全屏（Esc）' : '放大到全屏'"
            @click="toggleViewerFullscreen"
          >
            {{ viewerFullscreen ? '退出全屏' : '全屏' }}
          </el-button>
        </div>
      </div>

      <div class="viewer-body">
        <iframe
          v-if="viewKind === 'collabora' && collaboraFrameName"
          class="viewer-frame"
          :name="collaboraFrameName"
          :title="`${documentInfo.name} - LibreOffice 在线编辑`"
          allow="clipboard-read; clipboard-write; fullscreen"
          allowfullscreen
          @load="onCollaboraFrameLoad"
        />
        <iframe
          v-else-if="viewKind === 'frame'"
          class="viewer-frame"
          :src="objectUrl"
          :title="documentInfo.name"
        />
        <iframe
          v-else-if="viewKind === 'srcdoc'"
          class="viewer-frame viewer-sandbox"
          :srcdoc="htmlContent"
          sandbox=""
          :title="documentInfo.name"
        />
        <div v-else-if="viewKind === 'markdown'" class="markdown-preview" v-html="markdownHtml"></div>
        <pre v-else-if="viewKind === 'text'" class="text-preview">{{ textContent }}</pre>
        <div v-else-if="viewKind === 'image'" class="image-preview">
          <img :src="objectUrl" :alt="documentInfo.name" />
        </div>
        <div v-else-if="viewKind === 'video'" class="video-preview">
          <video :src="objectUrl" controls playsinline preload="metadata">
            当前浏览器不支持播放该视频格式。
          </video>
        </div>
        <div v-else-if="viewKind === 'unsupported'" class="viewer-message">
          <el-icon><Document /></el-icon>
          <strong>{{ errorMessage || '该格式暂不支持页面内预览' }}</strong>
          <span>
            {{
              canDownload
                ? '可以下载到本地使用对应应用打开。'
                : '当前账号没有下载权限，请联系管理员开通。'
            }}
          </span>
          <el-button v-if="canDownload" :icon="Download" @click="download">下载文档</el-button>
        </div>
        <div v-else class="viewer-placeholder"></div>

        <div v-if="viewerLoading" class="viewer-loading">
          <span class="loading-spinner"></span>
          <strong>{{ loadingLabel }}</strong>
          <span>{{ openingEditor ? '首次打开需要启动文档服务，请稍候' : '正在读取文档内容' }}</span>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Document, Download, Edit, FullScreen, Refresh } from '@element-plus/icons-vue'
import { extractErrorMessage } from '@/api/request'
import { getCollaboraConfig, openMyDocumentCollaboraSession } from '@/api/collabora'
import {
  downloadMyDocument,
  fetchMyDocumentBlob,
  getMyDocument,
  type MyDocument,
} from '@/api/myDocument'
import { renderMarkdown } from '@/utils/markdown'
import { useAuthStore } from '@/stores/auth'

type ViewKind = 'none' | 'loading' | 'collabora' | 'frame' | 'srcdoc' | 'markdown' | 'text' | 'image' | 'video' | 'unsupported'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const canOpen = computed(() => auth.hasPermi('my:document:open'))
const canDownload = computed(() => auth.hasPermi('my:document:download'))
const documentInfo = ref<MyDocument | null>(null)
const viewerCardRef = ref<HTMLElement | null>(null)
const viewerFullscreen = ref(false)
const loadingDocument = ref(true)
const refreshing = ref(false)
const downloading = ref(false)
const errorMessage = ref('')
const viewKind = ref<ViewKind>('none')
const viewerLoading = ref(false)
const openingEditor = ref(false)
const collaboraFrameName = ref('')
const collaboraFormSubmitted = ref(false)
const collaboraEnabled = ref(false)
const collaboraEditableExtensions = ref<Set<string>>(new Set())
const collaboraMaxFileBytes = ref(50 * 1024 * 1024)
const objectUrl = ref('')
const markdownHtml = ref('')
const textContent = ref('')
const htmlContent = ref('')
let activeObjectUrl = ''
let collaboraFrameSequence = 0
let viewSequence = 0

const extension = computed(() => {
  const name = documentInfo.value?.name || ''
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : ''
})

const canOnlineEdit = computed(
  () =>
    canOpen.value &&
    Boolean(documentInfo.value) &&
    collaboraEnabled.value &&
    collaboraEditableExtensions.value.has(extension.value) &&
    (documentInfo.value?.sizeBytes || 0) <= collaboraMaxFileBytes.value,
)

const canToggleFullscreen = computed(() =>
  ['collabora', 'frame', 'srcdoc', 'markdown', 'text', 'image', 'video'].includes(viewKind.value),
)

const viewerHeading = computed(() => {
  if (openingEditor.value) return 'LibreOffice 在线编辑'
  if (viewKind.value === 'collabora') return 'LibreOffice 在线编辑'
  if (viewKind.value === 'unsupported') return '该格式暂不支持预览'
  if (viewKind.value === 'none' || viewKind.value === 'loading') return '文档内容'
  return '文档预览'
})

const viewHint = computed(() => {
  if (viewKind.value === 'collabora') return '修改会自动保存到“我的文档”'
  if (viewKind.value === 'unsupported') {
    return canDownload.value ? '可下载后使用本地应用查看' : '当前账号没有下载权限'
  }
  if (viewKind.value === 'none' || viewKind.value === 'loading') return ''
  return '当前为只读查看'
})

const loadingLabel = computed(() =>
  openingEditor.value ? '正在启动 LibreOffice 在线编辑…' : '正在打开文档…',
)

function docId() {
  return String(route.params.id || '')
}

async function loadCollabora() {
  try {
    const config = await getCollaboraConfig()
    collaboraEnabled.value = config.enabled
    collaboraEditableExtensions.value = new Set(config.editableExtensions || [])
    if (config.maxFileBytes) collaboraMaxFileBytes.value = config.maxFileBytes
  } catch {
    collaboraEnabled.value = false
    collaboraEditableExtensions.value = new Set()
  }
}

function resetViewer() {
  exitViewerFullscreenIfNeeded()
  viewSequence += 1
  clearObjectUrl()
  viewKind.value = 'none'
  viewerLoading.value = false
  openingEditor.value = false
  collaboraFrameName.value = ''
  collaboraFormSubmitted.value = false
  markdownHtml.value = ''
  textContent.value = ''
  htmlContent.value = ''
}

function onFullscreenChange() {
  viewerFullscreen.value =
    Boolean(viewerCardRef.value) && document.fullscreenElement === viewerCardRef.value
}

function exitViewerFullscreenIfNeeded() {
  if (viewerCardRef.value && document.fullscreenElement === viewerCardRef.value) {
    void document.exitFullscreen().catch(() => {})
  }
}

function toggleViewerFullscreen() {
  const element = viewerCardRef.value
  if (!element) return
  if (document.fullscreenElement) {
    void document.exitFullscreen().catch(() => {})
    return
  }
  if (!element.requestFullscreen) {
    ElMessage.warning('当前浏览器不支持全屏')
    return
  }
  void element.requestFullscreen().catch(() => {
    ElMessage.warning('当前环境不允许进入全屏')
  })
}

async function loadDocument(openDefault = true) {
  const id = docId()
  if (!id) return
  if (!canOpen.value) {
    documentInfo.value = null
    loadingDocument.value = false
    errorMessage.value = '当前账号没有打开文档权限'
    return
  }
  loadingDocument.value = true
  errorMessage.value = ''
  try {
    documentInfo.value = await getMyDocument(id)
  } catch (error) {
    documentInfo.value = null
    errorMessage.value = extractErrorMessage(error)
    return
  } finally {
    loadingDocument.value = false
  }
  if (openDefault) {
    resetViewer()
    if (canOnlineEdit.value) {
      await startOnlineEdit()
    } else {
      await startLocalPreview()
    }
  }
}

async function refreshInfo() {
  if (!canOpen.value || refreshing.value) return
  refreshing.value = true
  try {
    const wasViewing = viewKind.value === 'collabora'
    documentInfo.value = await getMyDocument(docId())
    if (wasViewing) ElMessage.success('文档信息已刷新，在线编辑内容会自动保存')
  } finally {
    refreshing.value = false
  }
}

async function startOnlineEdit() {
  if (!documentInfo.value || !canOnlineEdit.value) return
  const sequence = ++viewSequence
  clearObjectUrl()
  errorMessage.value = ''
  viewKind.value = 'loading'
  viewerLoading.value = true
  openingEditor.value = true
  collaboraFormSubmitted.value = false
  try {
    const launch = await openMyDocumentCollaboraSession(documentInfo.value.id)
    if (sequence !== viewSequence) return
    if (!launch.enabled) throw new Error('在线 Office 编辑未启用')
    collaboraFrameName.value = `my-document-editor-${++collaboraFrameSequence}`
    viewKind.value = 'collabora'
    await nextTick()
    if (sequence !== viewSequence) return
    submitCollaboraLaunch(launch)
  } catch (error) {
    if (sequence !== viewSequence) return
    openingEditor.value = false
    viewerLoading.value = false
    errorMessage.value = extractErrorMessage(error)
    viewKind.value = 'unsupported'
  }
}

function submitCollaboraLaunch(launch: Awaited<ReturnType<typeof openMyDocumentCollaboraSession>>) {
  if (!collaboraFrameName.value) return
  const form = document.createElement('form')
  form.method = 'POST'
  const action = new URL(launch.actionUrl, window.location.origin)
  action.searchParams.set('WOPISrc', launch.wopiSrc)
  form.action = action.toString()
  form.target = collaboraFrameName.value
  form.style.display = 'none'
  const fields: Record<string, string> = {
    access_token: launch.accessToken,
    access_token_ttl: String(launch.accessTokenTtl),
    WOPISrc: launch.wopiSrc,
    ui: launch.ui || '{}',
  }
  for (const [name, value] of Object.entries(fields)) {
    const input = document.createElement('input')
    input.type = 'hidden'
    input.name = name
    input.value = value
    form.appendChild(input)
  }
  document.body.appendChild(form)
  collaboraFormSubmitted.value = true
  form.submit()
  form.remove()
}

function onCollaboraFrameLoad() {
  if (collaboraFormSubmitted.value) {
    collaboraFormSubmitted.value = false
    openingEditor.value = false
    viewerLoading.value = false
  }
}

function previewKindOf(ext: string) {
  if (ext === 'pdf') return 'frame' as const
  if (['html', 'htm'].includes(ext)) return 'srcdoc' as const
  if (['md', 'markdown'].includes(ext)) return 'markdown' as const
  if (['png', 'jpg', 'jpeg', 'gif', 'svg', 'webp', 'bmp', 'ico'].includes(ext)) {
    return 'image' as const
  }
  if (['mp4', 'm4v', 'webm', 'mov', 'ogv', 'ogg'].includes(ext)) return 'video' as const
  if (
    [
      'txt', 'csv', 'json', 'log', 'xml', 'yml', 'yaml', 'ini',
      'css', 'js', 'ts', 'java', 'py', 'sql', 'sh', 'tsv',
    ].includes(ext)
  ) {
    return 'text' as const
  }
  return 'unsupported' as const
}

async function startLocalPreview() {
  if (!documentInfo.value) return
  const sequence = ++viewSequence
  clearObjectUrl()
  errorMessage.value = ''
  openingEditor.value = false
  const kind = previewKindOf(extension.value)
  if (kind === 'unsupported') {
    viewKind.value = 'unsupported'
    viewerLoading.value = false
    return
  }
  viewKind.value = 'loading'
  viewerLoading.value = true
  try {
    const blob = await fetchMyDocumentBlob(documentInfo.value.id)
    if (sequence !== viewSequence) return
    if (kind === 'markdown' || kind === 'text' || kind === 'srcdoc') {
      const text = await blob.text()
      if (sequence !== viewSequence) return
      if (kind === 'markdown') markdownHtml.value = renderMarkdown(text)
      else if (kind === 'srcdoc') htmlContent.value = text
      else textContent.value = text
    } else {
      const playable =
        kind === 'video'
          ? new Blob([blob], {
              type: videoMimeType(
                extension.value,
                documentInfo.value.contentType,
                blob.type,
              ),
            })
          : blob
      activeObjectUrl = URL.createObjectURL(playable)
      objectUrl.value = activeObjectUrl
    }
    viewKind.value = kind
  } catch (error) {
    if (sequence !== viewSequence) return
    errorMessage.value = extractErrorMessage(error)
    viewKind.value = 'unsupported'
  } finally {
    if (sequence === viewSequence) viewerLoading.value = false
  }
}

function videoMimeType(ext: string, declared?: string, blobType?: string) {
  if (declared?.startsWith('video/')) return declared
  if (blobType?.startsWith('video/')) return blobType
  if (ext === 'webm') return 'video/webm'
  if (ext === 'mov') return 'video/quicktime'
  if (ext === 'ogv' || ext === 'ogg') return 'video/ogg'
  return 'video/mp4'
}

async function download() {
  if (!canDownload.value || !documentInfo.value || downloading.value) return
  downloading.value = true
  try {
    await downloadMyDocument(documentInfo.value.id, documentInfo.value.name)
    ElMessage.success('已开始下载')
  } finally {
    downloading.value = false
  }
}

function goBack() {
  void router.push('/my-documents')
}

function clearObjectUrl() {
  if (activeObjectUrl) {
    URL.revokeObjectURL(activeObjectUrl)
    activeObjectUrl = ''
  }
  objectUrl.value = ''
}

function fileTone(name: string) {
  const ext = extensionOfName(name)
  if (['doc', 'docx', 'rtf', 'odt'].includes(ext)) return 'word'
  if (['xls', 'xlsx', 'csv', 'ods'].includes(ext)) return 'excel'
  if (['ppt', 'pptx', 'odp'].includes(ext)) return 'ppt'
  if (ext === 'pdf') return 'pdf'
  if (['png', 'jpg', 'jpeg', 'gif', 'svg', 'webp'].includes(ext)) return 'image'
  if (['mp4', 'm4v', 'webm', 'mov', 'ogv', 'ogg'].includes(ext)) return 'video'
  return 'other'
}

function extensionOfName(name: string) {
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : ''
}

function fileLabel(name: string) {
  const ext = extensionOfName(name)
  return ext ? ext.slice(0, 4).toUpperCase() : 'FILE'
}

function sourceLabel(doc: MyDocument) {
  const source = doc.source || (doc.sourceArtifactId ? 'AGENT' : 'LOCAL_UPLOAD')
  return source === 'AGENT' ? '智能体' : '本地上传'
}

function formatBytes(value: number) {
  const bytes = Number(value) || 0
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
}

function formatDate(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '-'
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}

watch(
  () => route.params.id,
  () => {
    void loadDocument(true)
  },
)

watch(canOpen, (allowed) => {
  if (allowed && route.params.id) {
    void loadDocument(true)
  } else if (!allowed) {
    resetViewer()
    documentInfo.value = null
    loadingDocument.value = false
    errorMessage.value = '当前账号没有打开文档权限'
  }
})

onMounted(async () => {
  document.addEventListener('fullscreenchange', onFullscreenChange)
  await loadCollabora()
  await loadDocument(true)
})

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', onFullscreenChange)
  exitViewerFullscreenIfNeeded()
  viewSequence += 1
  clearObjectUrl()
})
</script>

<style scoped>
.document-detail-page {
  gap: 14px;
}

.detail-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.topbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.document-hero {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 18px;
  border: 1px solid var(--line-soft);
  border-radius: 13px;
  background: var(--bg-card);
}

.hero-file-badge {
  display: inline-flex;
  flex: 0 0 48px;
  align-items: center;
  justify-content: center;
  height: 48px;
  border-radius: 11px;
  background: #eef2ff;
  color: #4f46e5;
  font-size: 10px;
  font-weight: 750;
  letter-spacing: 0.03em;
}

.hero-file-badge.word {
  background: #e8f2ff;
  color: #2563eb;
}

.hero-file-badge.excel {
  background: #e7f8ef;
  color: #15803d;
}

.hero-file-badge.ppt {
  background: #fff0e8;
  color: #c2410c;
}

.hero-file-badge.pdf {
  background: #feecec;
  color: #dc2626;
}

.hero-file-badge.image {
  background: #f3e8ff;
  color: #7e22ce;
}

.hero-file-badge.video {
  background: #111827;
  color: #f9fafb;
}

.hero-main {
  min-width: 0;
}

.hero-main h1 {
  overflow: hidden;
  margin: 0;
  color: var(--text-1);
  font-size: 18px;
  font-weight: 650;
  letter-spacing: -0.01em;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.hero-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 7px 16px;
  margin-top: 5px;
  color: var(--text-3);
  font-size: 11.5px;
}

.viewer-card {
  display: flex;
  flex-direction: column;
  min-height: calc(100vh - 260px);
  overflow: hidden;
  border: 1px solid var(--line-soft);
  border-radius: 14px;
  background: var(--bg-card);
  box-shadow: 0 10px 30px rgba(15, 23, 42, 0.05);
}

.viewer-card:fullscreen {
  width: 100vw;
  height: 100vh;
  min-height: 0;
  border: 0;
  border-radius: 0;
  background: #fff;
  box-shadow: none;
}

.viewer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 44px;
  padding: 0 15px;
  border-bottom: 1px solid var(--line-soft);
  color: var(--text-2);
  font-size: 12px;
}

.viewer-head-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.viewer-status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #94a3b8;
}

.viewer-status-dot.active {
  background: #22c55e;
  box-shadow: 0 0 0 3px rgba(34, 197, 94, 0.14);
}

.viewer-head-hint {
  color: var(--text-3);
  font-size: 11.5px;
}

.viewer-head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.viewer-fullscreen-btn {
  flex: none;
}

.viewer-body {
  position: relative;
  flex: 1;
  min-height: 500px;
  background: #f7f8fa;
}

.viewer-card:fullscreen .viewer-body {
  min-height: 0;
}

.viewer-frame {
  width: 100%;
  height: 100%;
  min-height: calc(100vh - 310px);
  border: 0;
  background: #fff;
}

.viewer-card:fullscreen .viewer-frame {
  height: 100%;
  min-height: 0;
}

.viewer-sandbox {
  background: #fff;
}

.image-preview {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 500px;
  padding: 28px;
  background:
    linear-gradient(45deg, #f1f3f5 25%, transparent 25%),
    linear-gradient(-45deg, #f1f3f5 25%, transparent 25%),
    linear-gradient(45deg, transparent 75%, #f1f3f5 75%),
    linear-gradient(-45deg, transparent 75%, #f1f3f5 75%);
  background-position: 0 0, 0 8px, 8px -8px, -8px 0;
  background-size: 16px 16px;
}

.image-preview img {
  max-width: 100%;
  max-height: calc(100vh - 340px);
  object-fit: contain;
  border-radius: 6px;
  box-shadow: 0 6px 24px rgba(15, 23, 42, 0.12);
}

.viewer-card:fullscreen .image-preview {
  height: 100%;
  min-height: 0;
}

.viewer-card:fullscreen .image-preview img {
  max-height: calc(100vh - 100px);
}

.video-preview {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 500px;
  padding: 20px;
  background: #0f1115;
}

.video-preview video {
  display: block;
  width: auto;
  max-width: 100%;
  max-height: calc(100vh - 340px);
  border-radius: 8px;
  background: #000;
}

.viewer-card:fullscreen .video-preview {
  height: 100%;
  min-height: 0;
}

.viewer-card:fullscreen .video-preview video {
  max-height: calc(100vh - 100px);
}

.markdown-preview,
.text-preview {
  height: 100%;
  min-height: calc(100vh - 310px);
  overflow: auto;
  box-sizing: border-box;
  margin: 0;
  padding: 28px 34px;
  background: #fff;
  color: var(--text-1);
}

.viewer-card:fullscreen .markdown-preview,
.viewer-card:fullscreen .text-preview {
  height: 100%;
  min-height: 0;
}

.text-preview {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.viewer-message,
.load-failed {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  min-height: 420px;
  color: var(--text-3);
  font-size: 12.5px;
  text-align: center;
}

.viewer-message .el-icon,
.load-failed .el-icon {
  font-size: 38px;
  opacity: 0.55;
}

.viewer-message strong,
.load-failed strong {
  color: var(--text-2);
  font-size: 14px;
}

.load-failed {
  min-height: 460px;
  border: 1px solid var(--line-soft);
  border-radius: 14px;
  background: var(--bg-card);
}

.viewer-loading {
  position: absolute;
  inset: 0;
  z-index: 2;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  background: rgba(248, 250, 252, 0.94);
  color: var(--text-2);
  backdrop-filter: blur(3px);
}

.viewer-loading span:last-child {
  color: var(--text-3);
  font-size: 12px;
}

.loading-spinner {
  width: 24px;
  height: 24px;
  border: 2px solid rgba(99, 102, 241, 0.2);
  border-top-color: var(--brand);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 720px) {
  .viewer-head-hint {
    display: none;
  }

  .markdown-preview,
  .text-preview {
    padding: 20px;
  }
}
</style>
