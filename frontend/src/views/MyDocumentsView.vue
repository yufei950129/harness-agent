<template>
  <div class="hg-view my-documents-page">
    <header class="page-head">
      <div>
        <h1>我的文档</h1>
        <p>上传本地文档或保存智能体产物，统一查看、下载和在线编辑。</p>
      </div>
      <div class="head-actions">
        <input
          ref="uploadInput"
          class="docs-upload-input"
          type="file"
          :accept="UPLOAD_ACCEPT"
          @change="onUploadPicked"
        />
        <el-button
          v-if="canUpload"
          type="primary"
          :icon="UploadFilled"
          :loading="uploading"
          title="上传可在线编辑的 Word、Excel、PowerPoint、OpenDocument、RTF、CSV/TSV 文档"
          @click="openUploadPicker"
        >
          {{ uploading ? '上传中…' : '上传文档' }}
        </el-button>
        <el-button :icon="Refresh" :loading="loading" @click="loadDocuments">刷新</el-button>
      </div>
    </header>

    <section class="docs-card">
      <div class="docs-toolbar">
        <ListSearchBar :loading="loading" @search="searchDocuments" @reset="resetSearch">
          <label class="list-query-field">
            <span>来源</span>
            <el-select v-model="sourceFilter" class="list-query-select">
              <el-option label="全部来源" value="" />
              <el-option label="本地上传" value="LOCAL_UPLOAD" />
              <el-option label="智能体" value="AGENT" />
            </el-select>
          </label>
          <label class="list-query-field">
            <span>文档</span>
            <el-input
              v-model="keyword"
              class="list-query-input"
              clearable
              :prefix-icon="Search"
              placeholder="搜索文档名称"
              @keyup.enter="searchDocuments"
            />
          </label>
        </ListSearchBar>
      </div>

      <div class="docs-list-head">
        <div class="docs-title-block">
          <span class="docs-title">全部文档</span>
          <span class="docs-count">{{ total }} 份</span>
        </div>
      </div>

      <div v-if="items.length" class="docs-table" :class="{ 'is-loading': loading }">
        <div class="docs-row docs-row-head">
          <span>文档名称</span>
          <span class="docs-source-col">来源</span>
          <span class="docs-size-col">大小</span>
          <span class="docs-time-col">最近修改</span>
          <span class="docs-actions-col">操作</span>
        </div>
        <div
          v-for="doc in items"
          :key="doc.id"
          class="docs-row"
          @dblclick="openDetail(doc)"
        >
          <div class="docs-name-cell">
            <span class="file-badge" :class="fileTone(doc.name)">{{ fileLabel(doc.name) }}</span>
            <div class="docs-name-info">
              <button
                type="button"
                class="docs-name"
                :disabled="!canOpen"
                :title="doc.name"
                @click="openDetail(doc)"
              >
                {{ doc.name }}
              </button>
              <span class="docs-source">{{ fileDescription(doc.name) }}</span>
            </div>
          </div>
          <span class="docs-source-col">
            <span class="docs-source-tag" :class="sourceTone(doc)">{{ sourceLabel(doc) }}</span>
          </span>
          <span class="docs-size-col docs-muted">{{ formatBytes(doc.sizeBytes) }}</span>
          <span class="docs-time-col docs-muted">{{ formatDate(doc.updatedAt) }}</span>
          <div class="docs-actions-col docs-actions">
            <el-button
              v-if="canOpen"
              link
              type="primary"
              :icon="Edit"
              @click="openDetail(doc)"
            >
              打开
            </el-button>
            <el-button
              v-if="canDownload"
              link
              :icon="Download"
              :loading="downloadingId === doc.id"
              @click="download(doc)"
            >
              下载
            </el-button>
            <el-button
              v-if="canRemove"
              link
              type="danger"
              :icon="Delete"
              :loading="deletingId === doc.id"
              @click="remove(doc)"
            >
              删除
            </el-button>
          </div>
        </div>
      </div>

      <div v-else-if="!loading" class="docs-empty">
        <el-icon><Document /></el-icon>
        <strong>
          {{ appliedKeyword || appliedSourceFilter ? '没有找到匹配的文档' : '还没有保存文档' }}
        </strong>
        <span>
          {{
            appliedKeyword || appliedSourceFilter
              ? '调整搜索词或来源筛选后再试。'
              : '点击右上角“上传文档”，或在对话产物中点击“保存至我的文档”。'
          }}
        </span>
      </div>
      <div v-else class="docs-empty">
        <el-icon class="is-loading-icon"><Refresh /></el-icon>
        <span>正在加载文档…</span>
      </div>

      <ListPager
        v-if="total > 0"
        v-model:page="page"
        v-model:limit="pageSize"
        :total="total"
      />
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Document, Download, Edit, Refresh, Search, UploadFilled } from '@element-plus/icons-vue'
import {
  deleteMyDocument,
  downloadMyDocument,
  listMyDocuments,
  uploadMyDocument,
  type MyDocument,
} from '@/api/myDocument'
import ListPager from '@/components/ListPager.vue'
import ListSearchBar from '@/components/ListSearchBar.vue'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const canOpen = computed(() => auth.hasPermi('my:document:open'))
const canDownload = computed(() => auth.hasPermi('my:document:download'))
const canRemove = computed(() => auth.hasPermi('my:document:remove'))
const canUpload = computed(() => auth.hasPermi('my:document:upload'))
const EDITABLE_EXTENSIONS = [
  'doc', 'docx', 'rtf', 'odt',
  'xls', 'xlsx', 'ods',
  'ppt', 'pptx', 'odp',
  'csv', 'tsv',
]
const EDITABLE_EXTENSION_SET = new Set(EDITABLE_EXTENSIONS)
const UPLOAD_ACCEPT = EDITABLE_EXTENSIONS.map((ext) => `.${ext}`).join(',')
const MAX_UPLOAD_BYTES = 50 * 1024 * 1024
const uploadInput = ref<HTMLInputElement>()
const items = ref<MyDocument[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const appliedKeyword = ref('')
const sourceFilter = ref('')
const appliedSourceFilter = ref('')
const loading = ref(false)
const uploading = ref(false)
const downloadingId = ref('')
const deletingId = ref('')
let requestSequence = 0

async function loadDocuments() {
  const sequence = ++requestSequence
  loading.value = true
  try {
    const result = await listMyDocuments(
      page.value,
      pageSize.value,
      appliedKeyword.value,
      appliedSourceFilter.value,
    )
    if (sequence !== requestSequence) return
    if (result.total > 0 && page.value > Math.max(1, result.totalPages)) {
      page.value = Math.max(1, result.totalPages)
      return
    }
    items.value = result.items || []
    total.value = result.total || 0
  } catch {
    if (sequence === requestSequence) {
      items.value = []
      total.value = 0
    }
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

function searchDocuments() {
  appliedKeyword.value = keyword.value.trim()
  appliedSourceFilter.value = sourceFilter.value
  page.value = 1
  void loadDocuments()
}

function resetSearch() {
  keyword.value = ''
  sourceFilter.value = ''
  appliedKeyword.value = ''
  appliedSourceFilter.value = ''
  page.value = 1
  void loadDocuments()
}

function openUploadPicker() {
  if (!canUpload.value) {
    ElMessage.warning('当前账号没有上传文档权限')
    return
  }
  uploadInput.value?.click()
}

async function onUploadPicked(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || uploading.value) return
  const ext = extensionOf(file.name)
  if (!EDITABLE_EXTENSION_SET.has(ext)) {
    ElMessage.warning('仅支持上传可在线编辑的 Word、Excel、PowerPoint、OpenDocument、RTF、CSV/TSV 文档')
    return
  }
  if (file.size <= 0) {
    ElMessage.warning('不能上传空文件')
    return
  }
  if (file.size > MAX_UPLOAD_BYTES) {
    ElMessage.warning('上传文档不能超过 50 MB')
    return
  }
  uploading.value = true
  try {
    await uploadMyDocument(file)
    ElMessage.success(`“${file.name}”已上传，可直接在线编辑`)
    keyword.value = ''
    appliedKeyword.value = ''
    sourceFilter.value = ''
    appliedSourceFilter.value = ''
    const pageChanged = page.value !== 1
    page.value = 1
    if (!pageChanged) await loadDocuments()
  } finally {
    uploading.value = false
  }
}

function openDetail(doc: MyDocument) {
  if (!canOpen.value) return
  void router.push(`/my-documents/${encodeURIComponent(doc.id)}`)
}

async function download(doc: MyDocument) {
  if (!canDownload.value || downloadingId.value) return
  downloadingId.value = doc.id
  try {
    await downloadMyDocument(doc.id, doc.name)
    ElMessage.success('已开始下载')
  } finally {
    downloadingId.value = ''
  }
}

async function remove(doc: MyDocument) {
  if (!canRemove.value) return
  try {
    await ElMessageBox.confirm(
      `确定删除“${doc.name}”吗？删除后无法恢复。`,
      '删除文档',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  deletingId.value = doc.id
  try {
    await deleteMyDocument(doc.id)
    ElMessage.success('文档已删除')
    if (items.value.length === 1 && page.value > 1) {
      page.value -= 1
    } else {
      await loadDocuments()
    }
  } finally {
    deletingId.value = ''
  }
}

function extensionOf(name: string) {
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : ''
}

function fileLabel(name: string) {
  const ext = extensionOf(name)
  return ext ? ext.slice(0, 4).toUpperCase() : 'FILE'
}

function fileTone(name: string) {
  const ext = extensionOf(name)
  if (['doc', 'docx', 'rtf', 'odt'].includes(ext)) return 'word'
  if (['xls', 'xlsx', 'csv', 'ods'].includes(ext)) return 'excel'
  if (['ppt', 'pptx', 'odp'].includes(ext)) return 'ppt'
  if (ext === 'pdf') return 'pdf'
  if (['png', 'jpg', 'jpeg', 'gif', 'svg', 'webp'].includes(ext)) return 'image'
  if (['mp4', 'm4v', 'webm', 'mov', 'ogv', 'ogg'].includes(ext)) return 'video'
  return 'other'
}

function fileDescription(name: string) {
  const ext = extensionOf(name)
  if (['doc', 'docx', 'rtf', 'odt'].includes(ext)) return 'Word 文档'
  if (['xls', 'xlsx', 'csv', 'tsv', 'ods'].includes(ext)) return 'Excel 表格'
  if (['ppt', 'pptx', 'odp'].includes(ext)) return 'PowerPoint 演示文稿'
  if (ext === 'pdf') return 'PDF 文档'
  if (['png', 'jpg', 'jpeg', 'gif', 'svg', 'webp'].includes(ext)) return '图片'
  if (['mp4', 'm4v', 'webm', 'mov', 'ogv', 'ogg'].includes(ext)) return '视频'
  return '在线文档'
}

function sourceLabel(doc: MyDocument) {
  const source = doc.source || (doc.sourceArtifactId ? 'AGENT' : 'LOCAL_UPLOAD')
  return source === 'AGENT' ? '智能体' : '本地上传'
}

function sourceTone(doc: MyDocument) {
  const source = doc.source || (doc.sourceArtifactId ? 'AGENT' : 'LOCAL_UPLOAD')
  return source === 'AGENT' ? 'agent' : 'local'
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

onMounted(loadDocuments)
watch([page, pageSize], () => {
  void loadDocuments()
})
</script>

<style scoped>
.my-documents-page {
  gap: 16px;
}

.docs-card {
  min-height: 550px;
  padding: 18px 20px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 14px;
  background: var(--bg-card);
  box-shadow: 0 10px 30px rgba(15, 23, 42, 0.05);
}

.docs-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 15px;
  border-bottom: 1px solid var(--line-soft);
}

.docs-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 14px;
}

.docs-title-block {
  display: flex;
  align-items: baseline;
  gap: 9px;
}

.docs-title {
  color: var(--text-1);
  font-size: 15px;
  font-weight: 650;
}

.docs-count {
  color: var(--text-3);
  font-size: 12px;
}

.docs-upload-input {
  display: none;
}

.docs-table {
  transition: opacity 0.15s ease;
}

.docs-table.is-loading {
  opacity: 0.55;
  pointer-events: none;
}

.docs-row {
  display: grid;
  grid-template-columns: minmax(240px, 1fr) 105px 105px 170px 210px;
  align-items: center;
  gap: 14px;
  min-height: 64px;
  padding: 0 8px;
  border-bottom: 1px solid var(--line-soft);
  color: var(--text-2);
  font-size: 12.5px;
}

.docs-row:not(.docs-row-head):hover {
  border-radius: 9px;
  background: color-mix(in srgb, var(--brand) 5%, transparent);
}

.docs-row-head {
  min-height: 42px;
  color: var(--text-3);
  font-size: 11.5px;
  font-weight: 600;
}

.docs-name-cell {
  display: flex;
  align-items: center;
  gap: 11px;
  min-width: 0;
}

.file-badge {
  display: inline-flex;
  flex: 0 0 38px;
  align-items: center;
  justify-content: center;
  height: 38px;
  border-radius: 9px;
  background: #eef2ff;
  color: #4f46e5;
  font-size: 9px;
  font-weight: 750;
  letter-spacing: 0.03em;
}

.file-badge.word {
  background: #e8f2ff;
  color: #2563eb;
}

.file-badge.excel {
  background: #e7f8ef;
  color: #15803d;
}

.file-badge.ppt {
  background: #fff0e8;
  color: #c2410c;
}

.file-badge.pdf {
  background: #feecec;
  color: #dc2626;
}

.file-badge.image {
  background: #f3e8ff;
  color: #7e22ce;
}

.file-badge.video {
  background: #111827;
  color: #f9fafb;
}

.docs-name-info {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.docs-name {
  overflow: hidden;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--text-1);
  font: inherit;
  font-weight: 600;
  text-align: left;
  text-overflow: ellipsis;
  white-space: nowrap;
  cursor: pointer;
}

.docs-name:not(:disabled):hover {
  color: var(--brand);
}

.docs-name:disabled {
  cursor: default;
}

.docs-source {
  color: var(--text-3);
  font-size: 11px;
}

.docs-source-tag {
  display: inline-flex;
  align-items: center;
  padding: 3px 8px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 550;
  white-space: nowrap;
}

.docs-source-tag.agent {
  background: #eef2ff;
  color: #4f46e5;
}

.docs-source-tag.local {
  background: #e7f8ef;
  color: #15803d;
}

.docs-muted {
  color: var(--text-3);
}

.docs-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
}

.docs-actions :deep(.el-button + .el-button) {
  margin-left: 6px;
}

.docs-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 360px;
  color: var(--text-3);
  font-size: 12.5px;
  text-align: center;
}

.docs-empty .el-icon {
  font-size: 34px;
  opacity: 0.55;
}

.docs-empty strong {
  color: var(--text-2);
  font-size: 14px;
  font-weight: 600;
}

.is-loading-icon {
  animation: spin 1s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 1020px) {
  .docs-row {
    grid-template-columns: minmax(210px, 1fr) 95px 90px 160px;
  }

  .docs-actions-col {
    display: none;
  }
}

@media (max-width: 680px) {
  .docs-toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .docs-row {
    grid-template-columns: minmax(0, 1fr) 90px;
  }

  .docs-time-col,
  .docs-source-col {
    display: none;
  }
}
</style>
