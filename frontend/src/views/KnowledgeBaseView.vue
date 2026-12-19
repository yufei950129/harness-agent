<template>
  <div class="hg-view kb-page">
    <header class="page-head">
      <div>
        <h1>知识库</h1>
        <p>上传你的文档，自动解析、切分并写入 Milvus；对话中按需引用。</p>
      </div>
      <div class="head-actions">
        <el-button :icon="Refresh" :loading="refreshing" @click="refreshAll">刷新状态</el-button>
      </div>
    </header>

    <section class="stats">
      <div class="stat">
        <div class="stat-label">知识库</div>
        <div class="stat-value primary">{{ knowledgeBases.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">文档总数</div>
        <div class="stat-value">{{ totalDocuments }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">已入库片段</div>
        <div class="stat-value">{{ formatNumber(totalChunks) }}</div>
      </div>
    </section>

    <section class="card kb-doc-panel">
      <div class="kb-toolbar">
        <ListSearchBar @search="searchDocuments" @reset="resetSearch">
          <label class="list-query-field">
            <span>知识库</span>
            <el-select
              v-model="knowledgeFilterId"
              class="list-query-select"
              placeholder="全部知识库"
            >
              <el-option :value="0" label="全部知识库" />
              <el-option
                v-for="item in knowledgeBases"
                :key="item.id"
                :value="item.id"
                :label="item.isPrivate ? item.name : `${item.name} · 共享`"
              />
            </el-select>
          </label>
          <label class="list-query-field">
            <span>文档</span>
            <el-input
              v-model="documentQuery"
              class="list-query-input"
              :prefix-icon="Search"
              clearable
              placeholder="搜索文档名称"
              @keyup.enter="searchDocuments"
            />
          </label>
        </ListSearchBar>
        <div class="kb-toolbar-actions">
          <el-button
            v-if="auth.hasPermi('knowledge:upload')"
            type="primary"
            :icon="UploadFilled"
            :loading="uploading > 0"
            @click="openUploadDialog"
          >
            {{ uploading ? `上传中 ${uploading}` : '上传文档' }}
          </el-button>
        </div>
      </div>

      <div class="documents-head">
        <div class="documents-title">文档</div>
        <div class="documents-count">{{ documentTotal }} 个</div>
      </div>

      <div v-if="documentTotal > 0" class="doc-table">
        <div class="doc-row doc-row-head">
          <span>文档名称</span>
          <span>所属知识库</span>
          <span>大小</span>
          <span>状态</span>
          <span>启用</span>
          <span>片段</span>
          <span>上传时间</span>
          <span></span>
        </div>
        <div v-for="doc in documents" :key="doc.id" class="doc-row">
          <div class="doc-name-cell">
            <span class="file-badge">{{ fileLabel(doc.name) }}</span>
            <span class="doc-name" :title="doc.name">{{ doc.name }}</span>
          </div>
          <span class="doc-kb-name" :title="doc.knowledgeBaseName">
            {{ doc.knowledgeBaseName || '未知知识库' }}
            <em
              v-if="knowledgeBaseOf(doc.knowledgeBaseId)?.isPrivate === false"
              class="shared-badge"
            >
              共享
            </em>
          </span>
          <span class="doc-muted">{{ formatBytes(doc.sizeBytes) }}</span>
          <span class="doc-status" :class="statusClass(doc)">
            <span class="status-dot"></span>
            {{ statusLabel(doc.status) }}
            <el-tooltip
              v-if="doc.status === 'FAILED' && doc.errorMessage"
              :content="doc.errorMessage"
              placement="top"
            >
              <span class="status-help">?</span>
            </el-tooltip>
          </span>
          <span class="doc-enabled">
            <el-switch
              :model-value="doc.enabled"
              :disabled="
                !auth.hasPermi('knowledge:enabled') ||
                !canManageKnowledgeBase(doc.knowledgeBaseId)
              "
              :loading="togglingDoc === doc.id"
              size="small"
              @change="onDocumentEnabledChange(doc, $event)"
            />
          </span>
          <span class="doc-muted">{{ doc.chunkCount }}</span>
          <span class="doc-muted">{{ formatDate(doc.createdAt) }}</span>
          <div class="doc-actions">
            <el-button
              v-if="auth.hasPermi('knowledge:query')"
              link
              type="primary"
              @click="openDocumentPreview(doc)"
            >
              查看
            </el-button>
            <el-button
              v-if="canEditDocument(doc)"
              link
              type="primary"
              @click="openDocumentEditor(doc)"
            >
              修改
            </el-button>
            <el-button
              v-if="auth.hasPermi('knowledge:query')"
              link
              @click="openDocumentChunks(doc)"
            >
              片段
            </el-button>
            <el-button
              v-if="
                auth.hasPermi('knowledge:reindex') &&
                canManageKnowledgeBase(doc.knowledgeBaseId)
              "
              link
              :loading="reindexingDoc === doc.id"
              :disabled="doc.status === 'PROCESSING' || doc.status === 'PENDING'"
              @click="reindexDocument(doc)"
            >
              重新索引
            </el-button>
            <el-button
              v-if="
                auth.hasPermi('knowledge:remove') &&
                canManageKnowledgeBase(doc.knowledgeBaseId)
              "
              link
              type="danger"
              :loading="deletingDoc === doc.id"
              @click="removeDocument(doc)"
            >
              删除
            </el-button>
          </div>
        </div>
        <div class="doc-pagination">
          <span class="doc-pagination-total">共 {{ documentTotal }} 条</span>
          <div class="doc-pagination-right">
            <el-select
              v-model="documentPageSize"
              class="doc-page-size"
              size="small"
              @change="onDocumentPageSizeChange"
            >
              <el-option :value="10" label="10 条/页" />
              <el-option :value="20" label="20 条/页" />
              <el-option :value="50" label="50 条/页" />
            </el-select>
            <el-pagination
              v-model:current-page="documentPage"
              :page-size="documentPageSize"
              :total="documentTotal"
              layout="prev, pager, next"
              small
              background
              @current-change="loadDocuments()"
            />
          </div>
        </div>
      </div>
      <div v-else class="documents-empty">
        <el-icon><Document /></el-icon>
        <span>
          {{
            appliedDocumentQuery || selectedId
              ? '没有符合条件的文档'
              : '还没有文档，先选择知识库并上传一份资料。'
          }}
        </span>
      </div>
    </section>

    <el-dialog
      v-model="uploadDialogVisible"
      title="上传文档"
      width="520px"
      append-to-body
      @closed="resetUploadDialog"
    >
      <div class="upload-dialog">
        <div class="upload-field">
          <label>目标知识库</label>
          <div class="upload-kb-row">
            <el-select
              v-model="uploadTargetKbId"
              placeholder="请选择知识库"
              :disabled="!ownedKnowledgeBases.length"
            >
              <el-option
                v-for="item in ownedKnowledgeBases"
                :key="item.id"
                :value="item.id"
                :label="item.name"
              />
            </el-select>
            <el-button
              v-if="auth.hasPermi('knowledge:add')"
              :icon="Plus"
              @click="openCreate"
            >
              新建知识库
            </el-button>
          </div>
        </div>

        <div v-if="!ownedKnowledgeBases.length" class="upload-no-kb">
          <el-icon><Document /></el-icon>
          <strong>还没有你创建的知识库</strong>
          <span>共享知识库只能查看，上传文档前请先创建自己的知识库。</span>
          <el-button
            v-if="auth.hasPermi('knowledge:add')"
            type="primary"
            :icon="Plus"
            @click="openCreate"
          >
            创建知识库
          </el-button>
        </div>

        <template v-else>
          <div
            class="upload-dialog-zone"
            :class="{ dragging: uploadDragActive }"
            @click="openFilePicker"
            @dragenter.prevent="uploadDragActive = true"
            @dragover.prevent
            @dragleave.self="uploadDragActive = false"
            @drop.prevent="onUploadDrop"
          >
            <el-icon class="upload-dialog-icon"><UploadFilled /></el-icon>
            <span class="upload-dialog-title">拖拽文档到这里，或点击选择文件</span>
            <span class="upload-dialog-hint">
              支持 PDF、Word、Excel、PPT、TXT、Markdown、MP4、WebM、MOV 等格式，单文件最大 50 MB
            </span>
          </div>
          <input
            ref="fileInput"
            class="file-input"
            type="file"
            multiple
            accept=".pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.md,.markdown,.csv,.html,.htm,.rtf,.odt,.odp,.ods,.mp4,.m4v,.webm,.mov,.ogv,.ogg"
            @change="onFilesPicked"
          />
          <div v-if="uploadPendingFiles.length" class="upload-file-list">
            <div v-for="(file, index) in uploadPendingFiles" :key="`${file.name}-${file.size}`" class="upload-file-row">
              <span class="file-badge">{{ fileLabel(file.name) }}</span>
              <span class="upload-file-name" :title="file.name">{{ file.name }}</span>
              <span class="upload-file-size">{{ formatBytes(file.size) }}</span>
              <button type="button" class="upload-file-remove" @click="removePendingUploadFile(index)">×</button>
            </div>
          </div>
        </template>
      </div>
      <template #footer>
        <el-button @click="uploadDialogVisible = false">取消</el-button>
        <el-button
          v-if="auth.hasPermi('knowledge:upload')"
          type="primary"
          :loading="uploading > 0"
          :disabled="!uploadTargetKbId || !uploadPendingFiles.length"
          @click="submitUpload"
        >
          {{ uploading ? `上传中 ${uploading}` : '开始上传' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="createVisible" title="新建知识库" width="440px" append-to-body>
      <div class="field">
        <div class="field-label">名称</div>
        <el-input v-model="newName" maxlength="80" show-word-limit placeholder="例如：产品手册" />
      </div>
      <div class="field">
        <div class="field-label">描述（可选）</div>
        <el-input
          v-model="newDescription"
          type="textarea"
          :rows="3"
          maxlength="500"
          placeholder="说明这个知识库包含什么内容"
        />
      </div>
      <div class="field">
        <div class="field-label">是否私有</div>
        <div class="privacy-field">
          <el-switch v-model="newPrivate" />
          <span>
            {{
              newPrivate
                ? '仅创建人可见和使用'
                : '本部门及所有下级部门人员可查看和使用，只有创建人可以维护'
            }}
          </span>
        </div>
      </div>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button
          v-if="auth.hasPermi('knowledge:add')"
          type="primary"
          :loading="creating"
          @click="submitCreate"
        >
          创建
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="documentPreviewVisible"
      :title="documentPreviewTitle"
      width="min(1000px, 92vw)"
      top="5vh"
      append-to-body
      destroy-on-close
      @closed="clearDocumentPreview"
    >
      <div v-loading="documentPreviewLoading" class="document-preview">
        <div
          v-if="documentPreviewKind === 'pdf'"
          ref="pdfContainer"
          class="document-preview-pdf"
        >
          <div v-if="documentPreviewPageCount" class="pdf-page-count">
            共 {{ documentPreviewPageCount }} 页
          </div>
          <div class="pdf-pages"></div>
        </div>
        <iframe
          v-else-if="documentPreviewKind === 'frame' && documentPreviewUrl"
          class="document-preview-frame"
          :src="documentPreviewUrl"
          title="文档预览"
        />
        <img
          v-else-if="documentPreviewKind === 'image' && documentPreviewUrl"
          class="document-preview-image"
          :src="documentPreviewUrl"
          :alt="documentPreviewTitle"
        />
        <div
          v-else-if="documentPreviewKind === 'video' && documentPreviewUrl"
          class="document-preview-video-wrap"
        >
          <video
            class="document-preview-video"
            :src="documentPreviewUrl"
            controls
            playsinline
            preload="metadata"
          >
            当前浏览器不支持播放该视频格式。
          </video>
        </div>
        <div
          v-else-if="documentPreviewKind === 'markdown'"
          class="document-preview-markdown"
          v-html="documentPreviewHtml"
        />
        <pre
          v-else-if="documentPreviewKind === 'text'"
          class="document-preview-text"
        >{{ documentPreviewText }}</pre>
        <div v-else-if="!documentPreviewLoading" class="document-preview-empty">
          <el-icon><Document /></el-icon>
          <span>{{ documentPreviewError || '该格式暂不支持页面内预览，请下载原文档查看。' }}</span>
        </div>
      </div>
      <template #footer>
        <el-button
          v-if="auth.hasPermi('knowledge:download')"
          :loading="documentDownloading"
          @click="downloadPreviewDocument"
        >
          下载原文档
        </el-button>
        <el-button type="primary" @click="documentPreviewVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="chunksVisible"
      :title="chunksTitle"
      width="min(900px, 92vw)"
      top="5vh"
      append-to-body
      destroy-on-close
    >
      <div v-loading="chunksLoading" class="chunk-content">
        <div v-if="chunks.length" class="chunk-summary">
          共 {{ chunks.length }} 个片段，以下内容为实际写入 Milvus 的检索单元。
        </div>
        <div v-if="chunks.length" class="chunk-list">
          <article v-for="chunk in chunks" :key="chunk.chunkIndex" class="chunk-card">
            <header class="chunk-card-head">
              <span>片段 {{ chunk.chunkIndex + 1 }}</span>
              <span>{{ chunk.content.length }} 字</span>
            </header>
            <pre class="chunk-text">{{ chunk.content }}</pre>
          </article>
        </div>
        <div v-else-if="!chunksLoading" class="chunk-empty">
          <el-icon><Document /></el-icon>
          <span>{{ chunksEmptyMessage }}</span>
        </div>
      </div>
    </el-dialog>

    <KnowledgeDocumentEditDialog
      v-model="documentEditorVisible"
      :document="editingDocument"
      @closed="onDocumentEditorClosed"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Document,
  Plus,
  Refresh,
  Search,
  UploadFilled,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import {
  createKnowledgeBase,
  deleteKnowledgeDocument,
  knowledgeDocumentContentPath,
  knowledgeDocumentDownloadPath,
  knowledgeDocumentPreviewPath,
  listAllKnowledgeDocuments,
  listKnowledgeBases,
  listKnowledgeDocumentChunks,
  reindexKnowledgeDocument,
  setKnowledgeDocumentEnabled,
  uploadKnowledgeDocument,
  type KnowledgeBase,
  type KnowledgeDocument,
  type KnowledgeDocumentChunk,
} from '@/api/knowledgeBase'
import { extractErrorMessage, request } from '@/api/request'
import { getCollaboraConfig } from '@/api/collabora'
import KnowledgeDocumentEditDialog from '@/components/KnowledgeDocumentEditDialog.vue'
import ListSearchBar from '@/components/ListSearchBar.vue'
import { renderMarkdown } from '@/utils/markdown'
import * as pdfjsLib from 'pdfjs-dist'
import pdfWorkerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?url'

pdfjsLib.GlobalWorkerOptions.workerSrc = `${pdfWorkerUrl}?v=2`

const auth = useAuthStore()
const knowledgeBases = ref<KnowledgeBase[]>([])
const documents = ref<KnowledgeDocument[]>([])
const documentTotal = ref(0)
const documentPage = ref(1)
const documentPageSize = ref(10)
const selectedId = ref(0)
const knowledgeFilterId = ref(0)
const documentQuery = ref('')
const appliedDocumentQuery = ref('')
const createVisible = ref(false)
const newName = ref('')
const newDescription = ref('')
const newPrivate = ref(true)
const creating = ref(false)
const refreshing = ref(false)
const uploading = ref(0)
const deletingDoc = ref<number | null>(null)
const togglingDoc = ref<number | null>(null)
const reindexingDoc = ref<number | null>(null)
const documentEditorVisible = ref(false)
const editingDocument = ref<KnowledgeDocument | null>(null)
const collaboraEnabled = ref(false)
const collaboraEditableExtensions = ref<Set<string>>(new Set())
const collaboraMaxFileBytes = ref(50 * 1024 * 1024)
const fileInput = ref<HTMLInputElement>()
const uploadDialogVisible = ref(false)
const uploadTargetKbId = ref<number | null>(null)
const uploadPendingFiles = ref<File[]>([])
const uploadDragActive = ref(false)
const documentPreviewVisible = ref(false)
const documentPreviewLoading = ref(false)
const documentPreviewTitle = ref('')
const documentPreviewKind = ref<'pdf' | 'frame' | 'image' | 'video' | 'markdown' | 'text' | 'none'>('none')
const documentPreviewUrl = ref('')
const documentPreviewHtml = ref('')
const documentPreviewText = ref('')
const documentPreviewError = ref('')
const documentPreviewDocument = ref<KnowledgeDocument | null>(null)
const documentDownloading = ref(false)
const pdfContainer = ref<HTMLElement>()
const documentPreviewPageCount = ref(0)
const chunksVisible = ref(false)
const chunksLoading = ref(false)
const chunksTitle = ref('')
const chunks = ref<KnowledgeDocumentChunk[]>([])
const chunksEmptyMessage = ref('该文档还没有可用片段')
let documentPreviewObjectUrl = ''
let pdfDocumentTask: pdfjsLib.PDFDocumentLoadingTask | null = null
let pollTimer = 0

const totalDocuments = computed(() =>
  knowledgeBases.value.reduce((sum, item) => sum + item.documentCount, 0),
)

const totalChunks = computed(() =>
  knowledgeBases.value.reduce((sum, item) => sum + item.chunkCount, 0),
)
const ownedKnowledgeBases = computed(() =>
  knowledgeBases.value.filter((item) => item.ownerName === auth.username),
)

function knowledgeBaseOf(id: number) {
  return knowledgeBases.value.find((item) => item.id === id)
}

function canManageKnowledgeBase(id: number) {
  return knowledgeBaseOf(id)?.ownerName === auth.username
}

async function loadKnowledgeBases(keepSelection = true) {
  const list = await listKnowledgeBases()
  knowledgeBases.value = list
  const previousSelectedId = selectedId.value
  if (
    !keepSelection ||
    (selectedId.value > 0 && !list.some((item) => item.id === selectedId.value))
  ) {
    if (!keepSelection) knowledgeFilterId.value = 0
    selectedId.value = 0
    knowledgeFilterId.value = 0
  }
  if (selectedId.value !== previousSelectedId) documentPage.value = 1
  await loadDocuments()
}

async function loadDocuments(id = selectedId.value) {
  const result = await listAllKnowledgeDocuments(
    documentPage.value - 1,
    documentPageSize.value,
    id > 0 ? id : undefined,
    appliedDocumentQuery.value,
  )
  documents.value = result.items
  documentTotal.value = result.total
  if (
    !result.items.length &&
    result.total > 0 &&
    documentPage.value > 1
  ) {
    documentPage.value = Math.max(
      1,
      Math.ceil(result.total / documentPageSize.value),
    )
    await loadDocuments(id)
  }
}

async function onDocumentPageSizeChange() {
  documentPage.value = 1
  await loadDocuments()
}

async function searchDocuments() {
  selectedId.value = knowledgeFilterId.value
  appliedDocumentQuery.value = documentQuery.value.trim()
  documentPage.value = 1
  await loadDocuments()
}

async function resetSearch() {
  knowledgeFilterId.value = 0
  selectedId.value = 0
  documentQuery.value = ''
  appliedDocumentQuery.value = ''
  documentPage.value = 1
  await loadDocuments()
}

async function refreshAll() {
  if (refreshing.value) return
  refreshing.value = true
  try {
    await loadKnowledgeBases()
  } finally {
    refreshing.value = false
  }
}

function openCreate() {
  newName.value = ''
  newDescription.value = ''
  newPrivate.value = true
  createVisible.value = true
}

async function submitCreate() {
  const name = newName.value.trim()
  if (!name) {
    ElMessage.warning('请输入知识库名称')
    return
  }
  creating.value = true
  try {
    const created = await createKnowledgeBase(
      name,
      newDescription.value.trim(),
      newPrivate.value,
    )
    createVisible.value = false
    selectedId.value = created.id
    knowledgeFilterId.value = created.id
    if (uploadDialogVisible.value) uploadTargetKbId.value = created.id
    await loadKnowledgeBases(true)
    ElMessage.success('知识库已创建')
  } finally {
    creating.value = false
  }
}

function openUploadDialog() {
  uploadTargetKbId.value =
    selectedId.value > 0 && canManageKnowledgeBase(selectedId.value)
      ? selectedId.value
      : null
  uploadPendingFiles.value = []
  uploadDragActive.value = false
  uploadDialogVisible.value = true
}

function resetUploadDialog() {
  uploadPendingFiles.value = []
  uploadDragActive.value = false
  uploading.value = 0
}

function openFilePicker() {
  fileInput.value?.click()
}

function onFilesPicked(event: Event) {
  const input = event.target as HTMLInputElement
  if (input.files?.length) addUploadFiles(Array.from(input.files))
  input.value = ''
}

function onUploadDrop(event: DragEvent) {
  uploadDragActive.value = false
  if (event.dataTransfer?.files?.length) {
    addUploadFiles(Array.from(event.dataTransfer.files))
  }
}

function addUploadFiles(files: File[]) {
  for (const file of files) {
    if (uploadPendingFiles.value.length >= 8) {
      ElMessage.warning('一次最多上传 8 个文档')
      break
    }
    if (file.size <= 0) {
      ElMessage.warning(`「${file.name}」是空文件，已跳过`)
      continue
    }
    if (file.size > 50 * 1024 * 1024) {
      ElMessage.warning(`「${file.name}」超过 50 MB，已跳过`)
      continue
    }
    if (
      uploadPendingFiles.value.some(
        (item) => item.name === file.name && item.size === file.size,
      )
    ) {
      continue
    }
    uploadPendingFiles.value.push(file)
  }
}

function removePendingUploadFile(index: number) {
  uploadPendingFiles.value.splice(index, 1)
}

async function submitUpload() {
  const id = uploadTargetKbId.value
  const files = [...uploadPendingFiles.value]
  if (!id || !files.length) return
  uploading.value = files.length
  let success = 0
  let failed = 0
  try {
    for (const file of files) {
      try {
        await uploadKnowledgeDocument(id, file)
        success += 1
      } catch {
        failed += 1
      } finally {
        uploading.value -= 1
      }
    }
    uploadDialogVisible.value = false
    await loadKnowledgeBases(true)
    selectedId.value = id
    knowledgeFilterId.value = id
    documentPage.value = 1
    await loadDocuments(id)
    schedulePoll()
    if (success > 0) ElMessage.success(`已上传 ${success} 个文档`)
    if (failed > 0) ElMessage.warning(`${failed} 个文档上传失败`)
  } catch {
    uploading.value = 0
  }
}

async function removeDocument(doc: KnowledgeDocument) {
  try {
    await ElMessageBox.confirm(`删除文档「${doc.name}」？`, '删除文档', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  deletingDoc.value = doc.id
  try {
    await deleteKnowledgeDocument(doc.knowledgeBaseId, doc.id)
    await Promise.all([loadKnowledgeBases(true), loadDocuments(doc.knowledgeBaseId)])
    ElMessage.success('文档已删除')
  } finally {
    deletingDoc.value = null
  }
}

async function toggleDocumentEnabled(doc: KnowledgeDocument, enabled: boolean) {
  togglingDoc.value = doc.id
  try {
    const updated = await setKnowledgeDocumentEnabled(
      doc.knowledgeBaseId,
      doc.id,
      enabled,
    )
    doc.enabled = updated.enabled
    ElMessage.success(enabled ? '文档已启用' : '文档已禁用，聊天检索将不再使用')
  } catch {
    // 拦截器已提示
  } finally {
    togglingDoc.value = null
  }
}

async function reindexDocument(doc: KnowledgeDocument) {
  try {
    await ElMessageBox.confirm(
      `重新解析并建立「${doc.name}」的索引？原片段会被新内容替换。`,
      '重新索引',
      {
        type: 'warning',
        confirmButtonText: '重新索引',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }
  reindexingDoc.value = doc.id
  try {
    const updated = await reindexKnowledgeDocument(doc.knowledgeBaseId, doc.id)
    doc.status = updated.status
    doc.chunkCount = updated.chunkCount
    doc.errorMessage = updated.errorMessage
    await Promise.all([loadKnowledgeBases(true), loadDocuments(doc.knowledgeBaseId)])
    ElMessage.success('文档已重新排队，正在解析和建立索引')
    schedulePoll()
  } finally {
    reindexingDoc.value = null
  }
}

async function loadKnowledgeEditorConfig() {
  try {
    const config = await getCollaboraConfig()
    collaboraEnabled.value = config.enabled
    collaboraEditableExtensions.value = new Set(config.editableExtensions || [])
    collaboraMaxFileBytes.value = config.maxFileBytes || 50 * 1024 * 1024
  } catch {
    collaboraEnabled.value = false
    collaboraEditableExtensions.value = new Set()
  }
}

function canEditDocument(doc: KnowledgeDocument) {
  return (
    collaboraEnabled.value &&
    auth.hasPermi('knowledge:edit') &&
    canManageKnowledgeBase(doc.knowledgeBaseId) &&
    collaboraEditableExtensions.value.has(extensionOf(doc.name)) &&
    doc.sizeBytes <= collaboraMaxFileBytes.value
  )
}

function openDocumentEditor(doc: KnowledgeDocument) {
  if (!canEditDocument(doc)) {
    ElMessage.warning('只有可在线编辑的 Office 文档并且拥有修改权限时才能修改')
    return
  }
  editingDocument.value = doc
  documentEditorVisible.value = true
}

function onDocumentEditorClosed() {
  const knowledgeBaseId = editingDocument.value?.knowledgeBaseId
  window.setTimeout(async () => {
    if (knowledgeBaseId) {
      await Promise.all([loadKnowledgeBases(true), loadDocuments(knowledgeBaseId)])
    }
    schedulePoll()
  }, 1200)
}

function onDocumentEnabledChange(
  doc: KnowledgeDocument,
  value: string | number | boolean,
) {
  void toggleDocumentEnabled(doc, Boolean(value))
}

const OFFICE_EXTENSIONS = new Set(['pptx', 'ppt', 'docx', 'doc', 'xlsx', 'xls', 'odt', 'odp', 'ods', 'rtf'])
const IMAGE_EXTENSIONS = new Set(['png', 'jpg', 'jpeg', 'gif', 'webp', 'bmp', 'svg'])
const VIDEO_EXTENSIONS = new Set(['mp4', 'm4v', 'webm', 'mov', 'ogv', 'ogg'])
const TEXT_EXTENSIONS = new Set([
  'txt', 'csv', 'json', 'xml', 'yml', 'yaml', 'ini', 'log', 'md', 'markdown',
  'html', 'htm', 'css', 'js', 'ts', 'java', 'py', 'sql', 'sh',
])

function extensionOf(name: string) {
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : ''
}

function videoMimeType(extension: string, declared?: string, blobType?: string) {
  if (declared?.startsWith('video/')) return declared
  if (blobType?.startsWith('video/')) return blobType
  if (extension === 'webm') return 'video/webm'
  if (extension === 'mov') return 'video/quicktime'
  if (extension === 'ogv' || extension === 'ogg') return 'video/ogg'
  return 'video/mp4'
}

async function openDocumentPreview(doc: KnowledgeDocument) {
  documentPreviewDocument.value = doc
  documentPreviewTitle.value = doc.name
  documentPreviewVisible.value = true
  documentPreviewLoading.value = true
  documentPreviewKind.value = 'none'
  documentPreviewHtml.value = ''
  documentPreviewText.value = ''
  documentPreviewError.value = ''
  revokeDocumentPreviewUrl()

  const extension = extensionOf(doc.name)
  try {
    if (extension === 'pdf' || OFFICE_EXTENSIONS.has(extension)) {
      const blob = await request.get<Blob>(
        knowledgeDocumentPreviewPath(doc.knowledgeBaseId, doc.id),
        { responseType: 'blob', timeout: 180000 },
      )
      documentPreviewPageCount.value = 0
      documentPreviewKind.value = 'pdf'
      await nextTick()
      try {
        await renderPdf(blob)
      } catch (renderError) {
        console.warn('PDF.js rendering failed, falling back to browser PDF viewer', renderError)
        await openBlobFrame(
          new Blob([blob], { type: 'application/pdf' }),
          extension === 'pdf',
        )
      }
    } else if (IMAGE_EXTENSIONS.has(extension)) {
      const blob = await request.get<Blob>(
        knowledgeDocumentContentPath(doc.knowledgeBaseId, doc.id),
        { responseType: 'blob', timeout: 120000 },
      )
      documentPreviewUrl.value = URL.createObjectURL(blob)
      documentPreviewObjectUrl = documentPreviewUrl.value
      documentPreviewKind.value = 'image'
    } else if (VIDEO_EXTENSIONS.has(extension)) {
      const blob = await request.get<Blob>(
        knowledgeDocumentContentPath(doc.knowledgeBaseId, doc.id),
        { responseType: 'blob', timeout: 180000 },
      )
      const playable = new Blob([blob], {
        type: videoMimeType(extension, doc.mimeType, blob.type),
      })
      documentPreviewUrl.value = URL.createObjectURL(playable)
      documentPreviewObjectUrl = documentPreviewUrl.value
      documentPreviewKind.value = 'video'
    } else if (extension === 'html' || extension === 'htm') {
      const blob = await request.get<Blob>(
        knowledgeDocumentContentPath(doc.knowledgeBaseId, doc.id),
        { responseType: 'blob', timeout: 120000 },
      )
      documentPreviewUrl.value = URL.createObjectURL(
        new Blob([blob], { type: 'text/html;charset=utf-8' }),
      )
      documentPreviewObjectUrl = documentPreviewUrl.value
      documentPreviewKind.value = 'frame'
    } else if (TEXT_EXTENSIONS.has(extension)) {
      const text = await request.get<string>(
        knowledgeDocumentContentPath(doc.knowledgeBaseId, doc.id),
        { responseType: 'text', timeout: 120000 },
      )
      if (extension === 'md' || extension === 'markdown') {
        documentPreviewHtml.value = renderMarkdown(text)
        documentPreviewKind.value = 'markdown'
      } else {
        documentPreviewText.value = text
        documentPreviewKind.value = 'text'
      }
    }
  } catch (error) {
    console.error('document preview failed', error)
    documentPreviewError.value = extractErrorMessage(error)
    documentPreviewKind.value = 'none'
  } finally {
    documentPreviewLoading.value = false
  }
}

async function openBlobFrame(blob: Blob, preferNativePdf = false) {
  revokeDocumentPreviewUrl()
  if (pdfDocumentTask) {
    await pdfDocumentTask.destroy().catch(() => {})
    pdfDocumentTask = null
  }
  documentPreviewPageCount.value = 0
  documentPreviewUrl.value = URL.createObjectURL(blob)
  documentPreviewObjectUrl = documentPreviewUrl.value
  documentPreviewKind.value = 'frame'
  if (preferNativePdf) {
    documentPreviewUrl.value = `${documentPreviewObjectUrl}#view=FitH`
  }
}

async function renderPdf(blob: Blob) {
  const pages = pdfContainer.value?.querySelector<HTMLElement>('.pdf-pages')
  if (!pages) return
  pages.innerHTML = ''
  if (pdfDocumentTask) {
    await pdfDocumentTask.destroy()
    pdfDocumentTask = null
  }

  try {
    const data = new Uint8Array(await blob.arrayBuffer())
    const loadingTask = pdfjsLib.getDocument({ data })
    pdfDocumentTask = loadingTask
    const pdf = await loadingTask.promise
    documentPreviewPageCount.value = pdf.numPages
    const ratio = Math.min(window.devicePixelRatio || 1, 2)

    for (let pageNumber = 1; pageNumber <= pdf.numPages; pageNumber += 1) {
      const page = await pdf.getPage(pageNumber)
      const viewport = page.getViewport({ scale: 1.25 })
      const canvas = document.createElement('canvas')
      canvas.width = Math.max(1, Math.floor(viewport.width * ratio))
      canvas.height = Math.max(1, Math.floor(viewport.height * ratio))
      canvas.style.width = `${viewport.width}px`
      canvas.style.height = `${viewport.height}px`
      await page.render({
        canvas,
        viewport,
        transform: ratio === 1 ? undefined : [ratio, 0, 0, ratio, 0, 0],
      }).promise
      pages.appendChild(canvas)
    }
  } catch (error) {
    pages.innerHTML = ''
    if (pdfDocumentTask) {
      await pdfDocumentTask.destroy().catch(() => {})
      pdfDocumentTask = null
    }
    documentPreviewPageCount.value = 0
    throw error
  }
}

async function downloadPreviewDocument() {
  const doc = documentPreviewDocument.value
  if (!doc) return
  documentDownloading.value = true
  try {
    const blob = await request.get<Blob>(
      knowledgeDocumentDownloadPath(doc.knowledgeBaseId, doc.id),
      { responseType: 'blob', timeout: 180000 },
    )
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = doc.name
    anchor.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 0)
  } finally {
    documentDownloading.value = false
  }
}

function revokeDocumentPreviewUrl() {
  if (documentPreviewObjectUrl) {
    URL.revokeObjectURL(documentPreviewObjectUrl)
    documentPreviewObjectUrl = ''
  }
  documentPreviewUrl.value = ''
}

function clearDocumentPreview() {
  revokeDocumentPreviewUrl()
  if (pdfDocumentTask) {
    void pdfDocumentTask.destroy()
    pdfDocumentTask = null
  }
  documentPreviewPageCount.value = 0
  documentPreviewKind.value = 'none'
  documentPreviewHtml.value = ''
  documentPreviewText.value = ''
  documentPreviewError.value = ''
  documentPreviewDocument.value = null
}

async function openDocumentChunks(doc: KnowledgeDocument) {
  chunksVisible.value = true
  chunksLoading.value = true
  chunksTitle.value = `${doc.name} · 文档片段`
  chunks.value = []
  chunksEmptyMessage.value =
    doc.status === 'READY' ? '没有找到该文档的片段' : '文档尚未完成入库，暂时没有片段'
  try {
    chunks.value = await listKnowledgeDocumentChunks(doc.knowledgeBaseId, doc.id)
    if (!chunks.value.length && doc.status === 'READY') {
      chunksEmptyMessage.value = '该文档尚未生成可查看的片段'
    }
  } catch {
    chunksEmptyMessage.value = '加载文档片段失败'
  } finally {
    chunksLoading.value = false
  }
}

function hasProcessingDocuments() {
  return documents.value.some(
    (doc) => doc.status === 'PENDING' || doc.status === 'PROCESSING',
  )
}

function schedulePoll() {
  window.clearTimeout(pollTimer)
  if (!hasProcessingDocuments()) return
  pollTimer = window.setTimeout(async () => {
    if (!selectedId.value) return
    await Promise.all([loadKnowledgeBases(true), loadDocuments(selectedId.value)])
    schedulePoll()
  }, 2500)
}

function statusLabel(status: KnowledgeDocument['status']) {
  if (status === 'PENDING') return '等待处理'
  if (status === 'PROCESSING') return '正在入库'
  if (status === 'READY') return '可用于对话'
  return '处理失败'
}

function statusClass(doc: KnowledgeDocument) {
  return `is-${doc.status.toLowerCase()}`
}

function fileLabel(name: string) {
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toUpperCase().slice(0, 4) : 'FILE'
}

function formatBytes(size: number) {
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(1)} MB`
}

function formatNumber(value: number) {
  return new Intl.NumberFormat('zh-CN').format(value || 0)
}

function formatDate(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

onMounted(async () => {
  void loadKnowledgeEditorConfig()
  await loadKnowledgeBases(false)
  schedulePoll()
})

onBeforeUnmount(() => {
  window.clearTimeout(pollTimer)
  revokeDocumentPreviewUrl()
})
</script>

<style scoped>
.kb-page {
  gap: 16px;
}

.kb-doc-panel {
  min-height: 540px;
  padding: 18px 20px 14px;
}

.kb-toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding-bottom: 15px;
  border-bottom: 1px solid var(--line-soft);
}

.kb-toolbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.kb-selection-summary {
  margin-top: 16px;
  padding: 14px 16px;
  border: 1px solid var(--line);
  border-radius: 11px;
  background: linear-gradient(180deg, #fff, #fbfcfd);
}

.kb-selection-title {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.kb-selection-title h2 {
  margin: 0;
  color: var(--text-1);
  font-size: 18px;
  font-weight: 650;
  letter-spacing: -0.01em;
}

.kb-selection-summary p {
  margin: 6px 0 0;
  color: var(--text-2);
  font-size: 12px;
  line-height: 1.55;
}

.kb-layout {
  display: grid;
  grid-template-columns: 310px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.kb-list-card {
  padding: 14px;
  min-height: 540px;
}

.kb-search {
  margin-bottom: 12px;
}

.kb-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: max(260px, calc(100vh - 380px));
  padding-right: 2px;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: rgba(31, 35, 41, 0.22) transparent;
}

.kb-list::-webkit-scrollbar {
  width: 6px;
}

.kb-list::-webkit-scrollbar-track {
  background: transparent;
}

.kb-list::-webkit-scrollbar-thumb {
  border-radius: 3px;
  background: rgba(31, 35, 41, 0.22);
}

.kb-list-item {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  color: var(--text-1);
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: background 160ms ease, border-color 160ms ease, transform 160ms ease;
}

.kb-list-item:hover {
  background: var(--bg-page);
}

.kb-list-item.active {
  background: var(--brand-tint);
  border-color: color-mix(in srgb, var(--brand) 16%, transparent);
}

.kb-list-icon {
  display: grid;
  width: 34px;
  height: 34px;
  flex: none;
  place-items: center;
  border-radius: 9px;
  background: #fff;
  color: var(--text-2);
  border: 1px solid var(--line);
}

.kb-list-item.active .kb-list-icon {
  color: var(--brand);
  border-color: transparent;
}

.kb-list-main {
  display: flex;
  flex: 1;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.kb-list-name {
  overflow: hidden;
  color: var(--text-1);
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kb-list-meta {
  color: var(--text-3);
  font-size: 11.5px;
}

.kb-list-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 58px 12px;
  color: var(--text-3);
  font-size: 12.5px;
  text-align: center;
}

.kb-list-empty .el-icon {
  font-size: 28px;
}

.kb-list-empty button {
  border: 0;
  background: transparent;
  color: var(--brand);
  font: inherit;
  cursor: pointer;
}

.kb-detail {
  padding: 20px;
  min-height: 540px;
}

.detail-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--line-soft);
}

.detail-title-wrap {
  min-width: 0;
}

.detail-title-line {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.detail-title-line h2 {
  margin: 0;
  color: var(--text-1);
  font-size: 19px;
  font-weight: 650;
  letter-spacing: -0.015em;
}

.detail-title-wrap p {
  margin: 7px 0 0;
  color: var(--text-2);
  font-size: 12.5px;
  line-height: 1.55;
}

.model-chip {
  display: inline-flex;
  height: 22px;
  align-items: center;
  padding: 0 8px;
  border-radius: 100px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 10.5px;
  font-weight: 500;
}

.detail-actions {
  display: flex;
  gap: 8px;
  flex: none;
}

.upload-zone {
  display: flex;
  width: 100%;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  margin-top: 16px;
  padding: 20px;
  border: 1px dashed #d8dde3;
  border-radius: 12px;
  background: linear-gradient(180deg, #fff, #fbfcfd);
  color: var(--text-2);
  font: inherit;
  cursor: pointer;
  transition: border-color 160ms ease, background 160ms ease, transform 160ms ease;
}

.upload-zone:hover,
.upload-zone.dragging {
  border-color: var(--brand);
  background: var(--brand-tint);
}

.upload-zone.dragging {
  transform: scale(0.995);
}

.upload-icon {
  display: grid;
  width: 36px;
  height: 36px;
  place-items: center;
  border-radius: 10px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 18px;
}

.upload-title {
  color: var(--text-1);
  font-size: 13px;
  font-weight: 500;
}

.upload-hint {
  color: var(--text-3);
  font-size: 11.5px;
}

.file-input {
  display: none;
}

.documents-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin: 20px 0 10px;
}

.documents-title {
  color: var(--text-1);
  font-size: 14px;
  font-weight: 600;
}

.documents-count {
  color: var(--text-3);
  font-size: 11.5px;
}

.doc-table {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 10px;
}

.doc-pagination {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border-top: 1px solid var(--line-soft);
  background: #fff;
}

.doc-pagination-total {
  color: var(--text-3);
  font-size: 11.5px;
}

.doc-pagination-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.doc-page-size {
  width: 92px;
}

.doc-page-size :deep(.el-select__wrapper) {
  min-height: 26px;
  font-size: 11.5px;
}

.doc-pagination :deep(.el-pagination) {
  --el-pagination-button-bg-color: var(--bg-page);
  --el-pagination-hover-color: var(--brand);
  font-size: 11.5px;
}

.doc-row {
  display: grid;
  grid-template-columns:
    minmax(260px, 400px)
    110px
    76px
    112px
    58px
    46px
    118px
    minmax(210px, 1fr);
  align-items: center;
  gap: 12px;
  min-height: 50px;
  padding: 0 14px;
  border-top: 1px solid var(--line-soft);
  color: var(--text-2);
  font-size: 12px;
}

.doc-kb-name {
  overflow: hidden;
  color: var(--brand);
  font-size: 12px;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.shared-badge {
  display: inline-flex;
  align-items: center;
  height: 16px;
  margin-left: 5px;
  padding: 0 5px;
  border-radius: 4px;
  background: rgba(20, 184, 166, 0.12);
  color: var(--brand-dark);
  font-size: 10px;
  font-style: normal;
  font-weight: 600;
  vertical-align: 1px;
}

.privacy-field {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 32px;
  color: var(--text-2);
  font-size: 12px;
  line-height: 1.5;
}

.doc-actions {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 9px;
  min-width: 0;
  white-space: nowrap;
}

.doc-actions :deep(.el-button.is-link) {
  flex: none;
  min-width: 0;
  height: auto;
  padding: 0;
  font-size: 12px;
}

.doc-actions :deep(.el-button.is-link + .el-button.is-link) {
  margin-left: 0;
}

.doc-enabled {
  display: flex;
  align-items: center;
  justify-content: flex-start;
}

.upload-dialog {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.upload-field label {
  display: block;
  margin-bottom: 7px;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
}

.upload-kb-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.upload-kb-row :deep(.el-select) {
  flex: 1;
}

.upload-no-kb {
  display: flex;
  min-height: 190px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 7px;
  border: 1px dashed var(--line);
  border-radius: 11px;
  background: var(--bg-page);
  color: var(--text-2);
  font-size: 12.5px;
  text-align: center;
}

.upload-no-kb .el-icon {
  color: var(--text-3);
  font-size: 28px;
}

.upload-no-kb strong {
  color: var(--text-1);
  font-size: 13px;
  font-weight: 550;
}

.upload-no-kb .el-button {
  margin-top: 4px;
}

.upload-dialog-zone {
  display: flex;
  min-height: 150px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 18px;
  border: 1px dashed #d8dde3;
  border-radius: 11px;
  background: linear-gradient(180deg, #fff, #fbfcfd);
  color: var(--text-2);
  cursor: pointer;
  text-align: center;
  transition: border-color 150ms ease, background 150ms ease;
}

.upload-dialog-zone:hover,
.upload-dialog-zone.dragging {
  border-color: var(--brand);
  background: var(--brand-tint);
}

.upload-dialog-icon {
  color: var(--brand);
  font-size: 28px;
}

.upload-dialog-title {
  color: var(--text-1);
  font-size: 13px;
  font-weight: 500;
}

.upload-dialog-hint {
  color: var(--text-3);
  font-size: 11.5px;
}

.upload-file-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 190px;
  overflow-y: auto;
}

.upload-file-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 8px;
  border: 1px solid var(--line-soft);
  border-radius: 8px;
  background: #fbfcfd;
}

.upload-file-name {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  color: var(--text-1);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.upload-file-size {
  color: var(--text-3);
  font-size: 10.5px;
}

.upload-file-remove {
  width: 20px;
  height: 20px;
  flex: none;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: var(--text-3);
  font-size: 16px;
  cursor: pointer;
}

.upload-file-remove:hover {
  background: #f1f3f5;
  color: #c43737;
}

.document-preview {
  position: relative;
  min-height: 360px;
  max-height: 70vh;
  overflow: auto;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #f7f8fa;
}

.document-preview-frame {
  display: block;
  width: 100%;
  height: 68vh;
  min-height: 420px;
  border: 0;
  background: #fff;
}

.document-preview-pdf {
  display: flex;
  min-height: 420px;
  flex-direction: column;
  align-items: center;
  gap: 14px;
  padding: 18px;
  background: #eef0f3;
}

.document-preview-pdf :deep(canvas) {
  display: block;
  max-width: 100%;
  height: auto !important;
  border-radius: 3px;
  background: #fff;
  box-shadow: 0 5px 20px rgba(31, 35, 41, 0.14);
}

.pdf-pages {
  display: flex;
  width: 100%;
  flex-direction: column;
  align-items: center;
  gap: 14px;
}

.pdf-page-count {
  align-self: flex-end;
  padding: 3px 8px;
  border-radius: 100px;
  background: rgba(255, 255, 255, 0.88);
  color: var(--text-2);
  font-size: 11px;
}

.document-preview-image {
  display: block;
  max-width: 100%;
  max-height: 68vh;
  margin: 0 auto;
  background: #fff;
}

.document-preview-video-wrap {
  display: flex;
  min-height: 420px;
  max-height: 68vh;
  align-items: center;
  justify-content: center;
  padding: 16px;
  background: #0f1115;
}

.document-preview-video {
  display: block;
  width: auto;
  max-width: 100%;
  max-height: calc(68vh - 32px);
  border-radius: 8px;
  background: #000;
}

.document-preview-markdown {
  min-height: 100%;
  padding: 22px 26px;
  background: #fff;
  color: var(--text-1);
  font-size: 13px;
  line-height: 1.72;
  word-break: break-word;
}

.document-preview-markdown :deep(h1),
.document-preview-markdown :deep(h2),
.document-preview-markdown :deep(h3) {
  margin: 18px 0 9px;
  line-height: 1.35;
}

.document-preview-markdown :deep(p),
.document-preview-markdown :deep(ul),
.document-preview-markdown :deep(ol) {
  margin: 9px 0;
}

.document-preview-markdown :deep(pre) {
  padding: 12px;
  overflow-x: auto;
  border-radius: 8px;
  background: #f6f8fa;
}

.document-preview-markdown :deep(table) {
  width: 100%;
  border-collapse: collapse;
}

.document-preview-markdown :deep(th),
.document-preview-markdown :deep(td) {
  padding: 5px 8px;
  border: 1px solid var(--line);
}

.document-preview-text {
  min-height: 360px;
  margin: 0;
  padding: 18px 20px;
  background: #fff;
  color: var(--text-1);
  font-family: var(--hg-mono);
  font-size: 12px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.document-preview-empty {
  display: flex;
  min-height: 360px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--text-3);
  font-size: 12.5px;
}

.document-preview-empty .el-icon {
  font-size: 30px;
}

.chunk-content {
  position: relative;
  min-height: 220px;
  max-height: 70vh;
  overflow-y: auto;
}

.chunk-summary {
  margin-bottom: 12px;
  color: var(--text-2);
  font-size: 12px;
}

.chunk-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chunk-card {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fff;
}

.chunk-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 12px;
  border-bottom: 1px solid var(--line-soft);
  background: var(--bg-page);
  color: var(--text-2);
  font-size: 11.5px;
  font-weight: 500;
}

.chunk-card-head span:last-child {
  color: var(--text-3);
  font-weight: 400;
}

.chunk-text {
  margin: 0;
  padding: 12px 14px;
  color: var(--text-1);
  font-family: var(--hg-font);
  font-size: 12.5px;
  line-height: 1.72;
  white-space: pre-wrap;
  word-break: break-word;
}

.chunk-empty {
  display: flex;
  min-height: 220px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  color: var(--text-3);
  font-size: 12.5px;
}

.chunk-empty .el-icon {
  font-size: 28px;
}

.doc-row:first-child {
  border-top: 0;
}

.doc-row-head {
  min-height: 36px;
  background: var(--bg-page);
  color: var(--text-3);
  font-size: 11px;
  font-weight: 500;
}

.doc-row:not(.doc-row-head):hover {
  background: #fbfcfd;
}

.doc-name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.file-badge {
  display: inline-flex;
  width: 34px;
  height: 24px;
  flex: none;
  align-items: center;
  justify-content: center;
  border-radius: 5px;
  background: #f1f3f5;
  color: #667085;
  font-size: 8.5px;
  font-weight: 700;
  letter-spacing: 0.02em;
}

.doc-name {
  overflow: hidden;
  color: var(--text-1);
  font-size: 12.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.doc-muted {
  color: var(--text-3);
  white-space: nowrap;
}

.doc-status {
  display: inline-flex;
  width: fit-content;
  align-items: center;
  gap: 5px;
  padding: 3px 8px;
  border-radius: 100px;
  background: #f4f5f7;
  color: #667085;
  font-size: 10.5px;
  white-space: nowrap;
}

.status-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
}

.doc-status.is-ready {
  background: #edf9f2;
  color: #16834f;
}

.doc-status.is-pending,
.doc-status.is-processing {
  background: #eef6ff;
  color: #1769aa;
}

.doc-status.is-processing .status-dot {
  animation: status-pulse 1.4s ease-in-out infinite;
}

.doc-status.is-failed {
  background: #fff1f1;
  color: #c43737;
}

.status-help {
  display: inline-grid;
  width: 13px;
  height: 13px;
  place-items: center;
  border-radius: 50%;
  background: rgba(196, 55, 55, 0.12);
  font-size: 9px;
  font-weight: 700;
}

@keyframes status-pulse {
  50% {
    opacity: 0.3;
  }
}

.documents-empty {
  display: flex;
  min-height: 170px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  color: var(--text-3);
  font-size: 12.5px;
}

.documents-empty .el-icon {
  font-size: 26px;
}

.kb-welcome {
  display: flex;
  min-height: 540px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  text-align: center;
}

.welcome-mark {
  display: grid;
  width: 58px;
  height: 58px;
  place-items: center;
  border-radius: 18px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 27px;
}

.kb-welcome h2 {
  margin: 4px 0 0;
  color: var(--text-1);
  font-size: 18px;
  font-weight: 600;
}

.kb-welcome p {
  max-width: 390px;
  margin: 0 0 8px;
  color: var(--text-2);
  font-size: 12.5px;
  line-height: 1.65;
}

@media (max-width: 1320px) {
  .doc-row {
    grid-template-columns:
      minmax(200px, 360px)
      110px
      76px
      112px
      58px
      46px
      minmax(210px, 1fr);
  }
  .doc-row > :nth-child(7) {
    display: none;
  }
}

@media (max-width: 720px) {
  .detail-head {
    flex-direction: column;
  }
  .detail-actions {
    width: 100%;
  }
  .doc-table {
    overflow-x: auto;
  }
  .doc-row {
    min-width: 1040px;
  }
}
</style>
